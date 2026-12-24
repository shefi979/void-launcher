package com.personal.voidlauncher.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ColorMatrix

/**
 * Produces a crisp monochrome high-contrast filter for apps that don't have
 * a custom SVG/vector drawable mapped in CustomIconConfig.kt.
 */
fun monochromeColorMatrix(): ColorMatrix {
    return ColorMatrix().apply {
        setToSaturation(0f)
    }
}

fun Drawable.toBitmapOrNull(sizePx: Int = 128): Bitmap? {
    return runCatching {
        val w = if (intrinsicWidth > 0) intrinsicWidth.coerceAtMost(sizePx) else sizePx
        val h = if (intrinsicHeight > 0) intrinsicHeight.coerceAtMost(sizePx) else sizePx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, w, h)
        draw(canvas)
        bitmap
    }.getOrNull()
}
