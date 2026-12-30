package com.personal.voidlauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.personal.voidlauncher.data.LauncherPreferences
import com.personal.voidlauncher.shef.ShefStepRunner
import com.personal.voidlauncher.shef.ShefVolumeLimiter
import com.personal.voidlauncher.ui.theme.VoidPalettes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Replaces the volume bar inside other apps when enabled in Android Accessibility Settings.
 * Uses TYPE_ACCESSIBILITY_OVERLAY so it requires no extra "Display over other apps" permission.
 * Also drives Shef's AI-app step runner and Bluetooth earbuds volume limiter.
 */
class VolumeAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var currentStyle: String = "vertical_pill"

        @Volatile
        var currentPaletteId: String = "soft_clay"

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${VolumeAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                if (splitter.next().equals(expected, ignoreCase = true)) return true
            }
            return false
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var audioManager: AudioManager? = null
    private var overlayView: View? = null
    private var fillView: View? = null
    private var percentText: TextView? = null
    private var renderedStyle: String = ""
    private var renderedPaletteId: String = ""
    private var volumeLimiter: ShefVolumeLimiter? = null

    private val hideRunnable = Runnable { removeOverlay() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        ShefStepRunner.attach(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val prefs = LauncherPreferences(applicationContext)
        scope.launch {
            prefs.volumeBarStyle.collectLatest { style ->
                currentStyle = style
                if (style == "system") removeOverlay()
            }
        }
        scope.launch {
            prefs.themePaletteId.collectLatest { paletteId ->
                currentPaletteId = paletteId
            }
        }

        val limiter = ShefVolumeLimiter(applicationContext).also { it.start() }
        volumeLimiter = limiter
        scope.launch {
            combine(
                prefs.shefEarbudsLimitEnabled,
                prefs.shefEarbudsName,
                prefs.shefEarbudsMaxPercent,
            ) { enabled, name, pct -> Triple(enabled, name, pct) }
                .collectLatest { (enabled, name, pct) ->
                    limiter.updateConfig(enabled, name, pct)
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        ShefStepRunner.onEvent(this, event)
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (currentStyle == "system") return super.onKeyEvent(event)
        val isVol = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (!isVol) return super.onKeyEvent(event)

        if (event.action == KeyEvent.ACTION_DOWN) {
            val delta = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1 else -1
            adjustVolume(delta)
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            return true
        }
        return super.onKeyEvent(event)
    }

    private fun adjustVolume(delta: Int) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        setVolume((current + delta).coerceIn(0, max), max)
    }

    private fun setVolume(next: Int, max: Int) {
        val am = audioManager ?: return
        val clamped = next.coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        volumeLimiter?.let { lim ->
            if (lim.enabled && lim.isTargetConnected) lim.enforceCap()
        }
        val actual = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        mainHandler.post { showOrUpdateOverlay(actual, max) }
    }

    private fun showOrUpdateOverlay(level: Int, max: Int) {
        val wm = windowManager ?: return
        val style = currentStyle
        if (style == "system") {
            removeOverlay()
            return
        }
        val palId = currentPaletteId
        val pal = VoidPalettes.byId(palId)
        val bgArgb = pal.surface.toArgb()
        val borderArgb = pal.border.toArgb()
        val accentArgb = pal.accent.toArgb()
        val textArgb = pal.textPrimary.toArgb()
        val trackArgb = pal.cardElevated.toArgb()

        if (overlayView == null || renderedStyle != style || renderedPaletteId != palId) {
            removeOverlay()
            renderedStyle = style
            renderedPaletteId = palId

            val (view, params) = when (style) {
                "top_bar" -> buildTopBar(bgArgb, borderArgb, accentArgb, trackArgb, textArgb)
                "compact_badge" -> buildCompactBadge(bgArgb, borderArgb, accentArgb, textArgb)
                else -> buildVerticalPill(bgArgb, borderArgb, accentArgb, textArgb, max)
            }
            overlayView = view
            runCatching { wm.addView(view, params) }
        }

        val fraction = (level.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
        val pct = (fraction * 100).toInt()

        when (style) {
            "top_bar" -> {
                fillView?.let { fv ->
                    fv.post {
                        val parentW = (fv.parent as? View)?.width ?: dp(180)
                        val lp = fv.layoutParams
                        lp.width = (parentW * fraction).toInt().coerceAtLeast(if (level > 0) dp(8) else 0)
                        fv.layoutParams = lp
                    }
                }
                percentText?.text = "$pct%"
            }
            "compact_badge" -> {
                percentText?.text = "$pct%"
            }
            else -> {
                fillView?.let { fv ->
                    val lp = fv.layoutParams
                    lp.height = (dp(148) * fraction).toInt()
                    fv.layoutParams = lp
                }
                percentText?.text = "$pct%"
            }
        }

        mainHandler.removeCallbacks(hideRunnable)
        mainHandler.postDelayed(hideRunnable, 2000L)
    }

    private fun buildVerticalPill(
        bgArgb: Int,
        borderArgb: Int,
        accentArgb: Int,
        textArgb: Int,
        max: Int,
    ): Pair<View, WindowManager.LayoutParams> {
        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(withAlpha(bgArgb, 240))
                setStroke(dp(1), borderArgb)
            }
            clipToOutline = true
            elevation = dp(8).toFloat()
        }

        val fill = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(accentArgb)
            }
        }
        val fillLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            dp(60),
            Gravity.BOTTOM,
        )
        container.addView(fill, fillLp)
        fillView = fill

        val label = TextView(this).apply {
            setTextColor(textArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
            text = "0%"
        }
        val labelLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM,
        ).apply { bottomMargin = dp(10) }
        container.addView(label, labelLp)
        percentText = label

        container.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val h = v.height.coerceAtLeast(1)
                    val y = (1f - (ev.y / h)).coerceIn(0f, 1f)
                    setVolume((y * max).toInt(), max)
                    true
                }
                else -> false
            }
        }

        val params = WindowManager.LayoutParams(
            dp(36),
            dp(148),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(10)
        }
        return container to params
    }

    private fun buildTopBar(
        bgArgb: Int,
        borderArgb: Int,
        accentArgb: Int,
        trackArgb: Int,
        textArgb: Int,
    ): Pair<View, WindowManager.LayoutParams> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
                setColor(withAlpha(bgArgb, 242))
                setStroke(dp(1), borderArgb)
            }
            elevation = dp(8).toFloat()
        }

        val track = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
                setColor(trackArgb)
            }
        }
        val trackLp = LinearLayout.LayoutParams(0, dp(8), 1f).apply {
            marginEnd = dp(12)
        }
        val fill = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
                setColor(accentArgb)
            }
        }
        track.addView(fill, FrameLayout.LayoutParams(dp(40), FrameLayout.LayoutParams.MATCH_PARENT))
        fillView = fill
        row.addView(track, trackLp)

        val label = TextView(this).apply {
            setTextColor(textArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = "0%"
        }
        percentText = label
        row.addView(label)

        val params = WindowManager.LayoutParams(
            dp(260),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44)
        }
        return row to params
    }

    private fun buildCompactBadge(
        bgArgb: Int,
        borderArgb: Int,
        accentArgb: Int,
        textArgb: Int,
    ): Pair<View, WindowManager.LayoutParams> {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(withAlpha(bgArgb, 240))
                setStroke(dp(1), borderArgb)
            }
            elevation = dp(8).toFloat()
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentArgb)
            }
        }
        col.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { bottomMargin = dp(6) })

        val label = TextView(this).apply {
            setTextColor(textArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            text = "0%"
        }
        percentText = label
        col.addView(label)
        fillView = null

        val params = WindowManager.LayoutParams(
            dp(48),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(10)
        }
        return col to params
    }

    private fun removeOverlay() {
        mainHandler.removeCallbacks(hideRunnable)
        overlayView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        overlayView = null
        fillView = null
        percentText = null
    }

    override fun onDestroy() {
        isRunning = false
        volumeLimiter?.stop()
        volumeLimiter = null
        ShefStepRunner.detach()
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun withAlpha(argb: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))

    private fun androidx.compose.ui.graphics.Color.toArgb(): Int =
        Color.argb(
            (alpha * 255f).toInt().coerceIn(0, 255),
            (red * 255f).toInt().coerceIn(0, 255),
            (green * 255f).toInt().coerceIn(0, 255),
            (blue * 255f).toInt().coerceIn(0, 255),
        )
}
