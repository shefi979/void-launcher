package com.personal.voidlauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voidlauncher.data.AppInfo
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.util.monochromeColorMatrix

/**
 * Individual app icon rendering with a delicate thin border matching the active theme accent.
 * - "floating"   : transparent interior + thin theme-matched accent outline (default)
 * - "original"   : full original colors inside a soft subtle backdrop + thin accent outline
 * - "soft_tint"  : gentle desaturated blend matching your active theme + thin accent outline
 * - "mono_box"   : framed monochrome minimal badge + thin accent outline
 */
@Composable
fun AppIconView(
    app: AppInfo,
    iconStyle: String = "floating",
    size: Dp = 52.dp,
    modifier: Modifier = Modifier,
) {
    val individualAccent = remember(app.packageName, VoidColors.Accent) {
        when (app.packageName) {
            "com.whatsapp", "com.whatsapp.w4b" -> Color(0xFF4CD97B)
            "org.telegram.messenger" -> Color(0xFF56B4E9)
            "com.spotify.music" -> Color(0xFF4BD16F)
            "com.github.android" -> VoidColors.TextPrimary
            "com.instagram.android" -> Color(0xFFE87EA1)
            "com.google.android.gm" -> Color(0xFFEA6D63)
            else -> VoidColors.Accent
        }
    }

    val isMini = size <= 24.dp
    val cornerRadius = when {
        isMini -> 6.dp
        VoidColors.IsRelaxed -> 18.dp
        else -> 14.dp
    }
    val shape = RoundedCornerShape(cornerRadius)
    val useBox = iconStyle == "mono_box" || iconStyle == "original"
    val borderWidth = if (isMini) 0.5.dp else 1.dp
    val borderColor = VoidColors.Accent.copy(alpha = if (isMini) 0.35f else 0.65f)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(
                if (useBox) {
                    Modifier.background(
                        if (iconStyle == "mono_box") VoidColors.Card
                        else VoidColors.Card.copy(alpha = 0.42f),
                    )
                } else {
                    Modifier
                },
            )
            .border(width = borderWidth, color = borderColor, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        if (app.customIconRes != null && (iconStyle == "mono_box" || iconStyle == "soft_tint")) {
            Icon(
                painter = painterResource(id = app.customIconRes),
                contentDescription = app.label,
                tint = if (iconStyle == "mono_box") VoidColors.TextPrimary else individualAccent,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isMini) 3.dp else 12.dp),
            )
        } else {
            val imageBitmap = remember(app.packageName, app.iconBitmap) {
                app.iconBitmap?.asImageBitmap()
            }
            if (imageBitmap != null) {
                val filter = remember(iconStyle) {
                    when (iconStyle) {
                        "mono_box" -> ColorFilter.colorMatrix(monochromeColorMatrix())
                        "soft_tint" -> ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0.35f) },
                        )
                        else -> null
                    }
                }
                val pad = when {
                    isMini -> 2.dp
                    useBox -> 8.dp
                    else -> 5.dp
                }
                val innerRadius = if (isMini) 4.dp else (cornerRadius - 4.dp).coerceAtLeast(6.dp)
                Image(
                    bitmap = imageBitmap,
                    contentDescription = app.label,
                    colorFilter = filter,
                    alpha = if (iconStyle == "mono_box") 0.88f else 1f,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .clip(RoundedCornerShape(innerRadius)),
                )
            } else if (app.customIconRes != null) {
                Icon(
                    painter = painterResource(id = app.customIconRes),
                    contentDescription = app.label,
                    tint = individualAccent,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isMini) 3.dp else 10.dp),
                )
            } else {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = individualAccent,
                    fontSize = if (isMini) 9.sp else 19.sp,
                )
            }
        }
    }
}
