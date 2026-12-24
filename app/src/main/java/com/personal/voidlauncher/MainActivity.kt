package com.personal.voidlauncher

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.voidlauncher.service.VolumeAccessibilityService
import com.personal.voidlauncher.ui.screens.LauncherRoot
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.VoidLauncherTheme
import com.personal.voidlauncher.ui.viewmodel.LauncherViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var audioManager: AudioManager

    private var showVolumeBar by mutableStateOf(false)
    private var volumeLevel by mutableIntStateOf(0)
    private var maxVolume by mutableIntStateOf(15)
    private var volumeTriggerId by mutableIntStateOf(0)
    private var currentVolumeStyle: String = "vertical_pill"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.ime())
        }

        setContent {
            val paletteId by viewModel.themePaletteId.collectAsStateWithLifecycle()
            val uiStyle by viewModel.uiStyle.collectAsStateWithLifecycle()
            val volumeStyle by viewModel.volumeBarStyle.collectAsStateWithLifecycle()
            currentVolumeStyle = volumeStyle
            VolumeAccessibilityService.currentStyle = volumeStyle
            VolumeAccessibilityService.currentPaletteId = paletteId

            VoidLauncherTheme(paletteId = paletteId, uiStyle = uiStyle) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LauncherRoot(viewModel = viewModel)

                    LaunchedEffect(volumeTriggerId) {
                        if (volumeTriggerId > 0) {
                            showVolumeBar = true
                            delay(2000L)
                            showVolumeBar = false
                        }
                    }

                    when (volumeStyle) {
                        "vertical_pill" -> AnimatedVisibility(
                            visible = showVolumeBar,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp),
                        ) {
                            VerticalEdgeVolumePill(
                                level = volumeLevel,
                                maxLevel = maxVolume,
                                onChange = { setMusicVolume(it) },
                            )
                        }
                        "top_bar" -> AnimatedVisibility(
                            visible = showVolumeBar,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                        ) {
                            TopStripVolumeBar(level = volumeLevel, maxLevel = maxVolume)
                        }
                        "compact_badge" -> AnimatedVisibility(
                            visible = showVolumeBar,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp),
                        ) {
                            CompactVolumeBadge(level = volumeLevel, maxLevel = maxVolume)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        forceHideKeyboard()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) forceHideKeyboard()
    }

    private fun forceHideKeyboard() {
        window.decorView.clearFocus()
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentVolumeStyle == "system") return super.onKeyDown(keyCode, event)
        // If global Accessibility volume service is active, let it render everywhere without duplicating.
        if (VolumeAccessibilityService.isRunning) return super.onKeyDown(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                adjustMusicVolume(1)
                true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                adjustMusicVolume(-1)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun adjustMusicVolume(delta: Int) {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        setMusicVolume((current + delta).coerceIn(0, maxVolume))
    }

    private fun setMusicVolume(next: Int) {
        val clamped = next.coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        volumeLevel = clamped
        volumeTriggerId += 1
    }
}

@Composable
private fun VerticalEdgeVolumePill(
    level: Int,
    maxLevel: Int,
    onChange: (Int) -> Unit,
) {
    val fraction = (level.toFloat() / maxLevel.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .width(36.dp)
            .height(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(VoidColors.Surface.copy(alpha = 0.94f))
            .border(1.dp, VoidColors.Border, RoundedCornerShape(18.dp))
            .pointerInput(maxLevel) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val y = (1f - (change.position.y / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                    onChange((y * maxLevel).toInt())
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fraction)
                    .background(VoidColors.Accent),
            )
            Icon(
                imageVector = if (level == 0) Icons.AutoMirrored.Outlined.VolumeMute else Icons.AutoMirrored.Outlined.VolumeUp,
                contentDescription = "Volume",
                tint = if (fraction > 0.25f) VoidColors.Background else VoidColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .size(18.dp),
            )
        }
    }
}

@Composable
private fun TopStripVolumeBar(level: Int, maxLevel: Int) {
    val fraction = (level.toFloat() / maxLevel.coerceAtLeast(1)).coerceIn(0f, 1f)
    val pct = (fraction * 100).toInt()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(VoidColors.Surface.copy(alpha = 0.95f))
            .border(1.dp, VoidColors.Border, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (level == 0) Icons.AutoMirrored.Outlined.VolumeMute else Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = "Volume",
            tint = VoidColors.Accent,
            modifier = Modifier.size(16.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(VoidColors.CardElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(RoundedCornerShape(50))
                    .background(VoidColors.Accent),
            )
        }
        Text("$pct%", color = VoidColors.TextPrimary, fontSize = 12.sp)
    }
}

@Composable
private fun CompactVolumeBadge(level: Int, maxLevel: Int) {
    val pct = ((level.toFloat() / maxLevel.coerceAtLeast(1)) * 100).toInt()
    Column(
        modifier = Modifier
            .width(44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(VoidColors.Surface.copy(alpha = 0.94f))
            .border(1.dp, VoidColors.Border, RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = if (level == 0) Icons.AutoMirrored.Outlined.VolumeMute else Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = "Volume",
            tint = VoidColors.Accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text("$pct%", color = VoidColors.TextPrimary, fontSize = 11.sp)
    }
}
