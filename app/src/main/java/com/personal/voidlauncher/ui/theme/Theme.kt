package com.personal.voidlauncher.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class VoidPalette(
    val id: String,
    val name: String,
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val highlight: Color,
    val tagBg: Color,
)

object VoidPalettes {
    // New calm, cushioned default designed to feel relaxed & low-strain
    val SoftClay = VoidPalette(
        id = "soft_clay",
        name = "Soft Clay",
        background = Color(0xFF171514),
        surface = Color(0xFF1F1C1A),
        card = Color(0xFF282421),
        cardElevated = Color(0xFF332E2A),
        border = Color(0xFF423B36),
        textPrimary = Color(0xFFF4EDE6),
        textSecondary = Color(0xFFCBBFB4),
        textMuted = Color(0xFF968A7F),
        accent = Color(0xFFD99E72),
        highlight = Color(0xFF7CB89B),
        tagBg = Color(0xFF312B27),
    )

    val WalnutAmber = VoidPalette(
        id = "walnut_amber",
        name = "Walnut & Amber",
        background = Color(0xFF130F0C),
        surface = Color(0xFF1A1410),
        card = Color(0xFF221A15),
        cardElevated = Color(0xFF2D221B),
        border = Color(0xFF3C2E24),
        textPrimary = Color(0xFFF6EFE6),
        textSecondary = Color(0xFFCBBBA9),
        textMuted = Color(0xFF938273),
        accent = Color(0xFFE09A43),
        highlight = Color(0xFF4FB882),
        tagBg = Color(0xFF2F241C),
    )

    val ForestSage = VoidPalette(
        id = "forest_sage",
        name = "Forest Sage",
        background = Color(0xFF0E1411),
        surface = Color(0xFF141B17),
        card = Color(0xFF1B241F),
        cardElevated = Color(0xFF243029),
        border = Color(0xFF314238),
        textPrimary = Color(0xFFEFF5F1),
        textSecondary = Color(0xFFB5C7BC),
        textMuted = Color(0xFF7D9185),
        accent = Color(0xFF7BB892),
        highlight = Color(0xFF7BB892),
        tagBg = Color(0xFF25322B),
    )

    val SlateCopper = VoidPalette(
        id = "slate_copper",
        name = "Slate Copper",
        background = Color(0xFF101318),
        surface = Color(0xFF161A21),
        card = Color(0xFF1E232C),
        cardElevated = Color(0xFF272E3A),
        border = Color(0xFF343D4D),
        textPrimary = Color(0xFFF2ECE7),
        textSecondary = Color(0xFFB6BAC4),
        textMuted = Color(0xFF818896),
        accent = Color(0xFFD18259),
        highlight = Color(0xFF60B298),
        tagBg = Color(0xFF282E3A),
    )

    val MidnightInk = VoidPalette(
        id = "midnight_ink",
        name = "Midnight Ink",
        background = Color(0xFF0C0F16),
        surface = Color(0xFF121621),
        card = Color(0xFF191F2E),
        cardElevated = Color(0xFF222A3D),
        border = Color(0xFF2E3952),
        textPrimary = Color(0xFFF1F3F9),
        textSecondary = Color(0xFFB0B8CC),
        textMuted = Color(0xFF7A849D),
        accent = Color(0xFF8CA8E6),
        highlight = Color(0xFF5DC49B),
        tagBg = Color(0xFF232C42),
    )

    val FullDark = VoidPalette(
        id = "full_dark",
        name = "Full Dark",
        background = Color(0xFF000000),
        surface = Color(0xFF090909),
        card = Color(0xFF121212),
        cardElevated = Color(0xFF1C1C1C),
        border = Color(0xFF262626),
        textPrimary = Color(0xFFF2F2F2),
        textSecondary = Color(0xFFB5B5B5),
        textMuted = Color(0xFF7A7A7A),
        accent = Color(0xFFE0E0E0),
        highlight = Color(0xFF64C28E),
        tagBg = Color(0xFF1E1E1E),
    )


    val ElectricViolet = VoidPalette(
        id = "electric_violet",
        name = "Electric Violet",
        background = Color(0xFF100B1C),
        surface = Color(0xFF18102A),
        card = Color(0xFF211638),
        cardElevated = Color(0xFF2D1E4D),
        border = Color(0xFF442E73),
        textPrimary = Color(0xFFF5F0FF),
        textSecondary = Color(0xFFCBBCE8),
        textMuted = Color(0xFF8E7BB8),
        accent = Color(0xFFB47CFF),
        highlight = Color(0xFF56E3D5),
        tagBg = Color(0xFF2B1D4A),
    )

    val CyberMint = VoidPalette(
        id = "cyber_mint",
        name = "Cyber Mint",
        background = Color(0xFF071314),
        surface = Color(0xFF0C1D1F),
        card = Color(0xFF12272A),
        cardElevated = Color(0xFF19363A),
        border = Color(0xFF244E54),
        textPrimary = Color(0xFFECFFFC),
        textSecondary = Color(0xFFA7DCD4),
        textMuted = Color(0xFF66A39B),
        accent = Color(0xFF3BF0C5),
        highlight = Color(0xFF5CC8FF),
        tagBg = Color(0xFF163236),
    )

    val SunsetVapor = VoidPalette(
        id = "sunset_vapor",
        name = "Sunset Vapor",
        background = Color(0xFF1A0E17),
        surface = Color(0xFF241320),
        card = Color(0xFF2F1A2A),
        cardElevated = Color(0xFF3E2237),
        border = Color(0xFF5A314F),
        textPrimary = Color(0xFFFFF1F4),
        textSecondary = Color(0xFFE0B8C7),
        textMuted = Color(0xFFA8788B),
        accent = Color(0xFFFF6F91),
        highlight = Color(0xFFFFC16B),
        tagBg = Color(0xFF3A1F33),
    )

    val MatchaCream = VoidPalette(
        id = "matcha_cream",
        name = "Matcha Cream",
        background = Color(0xFF11150E),
        surface = Color(0xFF181E14),
        card = Color(0xFF20281B),
        cardElevated = Color(0xFF2B3524),
        border = Color(0xFF3D4B33),
        textPrimary = Color(0xFFF3F6EC),
        textSecondary = Color(0xFFC5CEB5),
        textMuted = Color(0xFF889477),
        accent = Color(0xFFA3D977),
        highlight = Color(0xFFE8D174),
        tagBg = Color(0xFF283221),
    )

    val ArcticGlass = VoidPalette(
        id = "arctic_glass",
        name = "Arctic Glass",
        background = Color(0xFF0A111A),
        surface = Color(0xFF101B28),
        card = Color(0xFF162435),
        cardElevated = Color(0xFF1E3147),
        border = Color(0xFF2C4866),
        textPrimary = Color(0xFFF0F8FF),
        textSecondary = Color(0xFFB5CCE0),
        textMuted = Color(0xFF7291AD),
        accent = Color(0xFF6AD1FF),
        highlight = Color(0xFF7EF2C9),
        tagBg = Color(0xFF1B2E42),
    )

    val RosewoodGold = VoidPalette(
        id = "rosewood_gold",
        name = "Rosewood Gold",
        background = Color(0xFF180F12),
        surface = Color(0xFF221519),
        card = Color(0xFF2C1B20),
        cardElevated = Color(0xFF3A242B),
        border = Color(0xFF52333D),
        textPrimary = Color(0xFFF8F0EC),
        textSecondary = Color(0xFFD6BCB8),
        textMuted = Color(0xFF9C7B7D),
        accent = Color(0xFFE8C47C),
        highlight = Color(0xFFE08D9D),
        tagBg = Color(0xFF352026),
    )

    val all: List<VoidPalette> = listOf(
        SoftClay, WalnutAmber, ForestSage, SlateCopper, MidnightInk, FullDark,
        ElectricViolet, CyberMint, SunsetVapor, MatchaCream, ArcticGlass, RosewoodGold,
    )

    fun byId(id: String): VoidPalette = all.firstOrNull { it.id == id } ?: SoftClay
}

object VoidColors {
    private var current by mutableStateOf(VoidPalettes.SoftClay)
    private var currentUiStyle by mutableStateOf("relaxed")

    fun apply(palette: VoidPalette, uiStyle: String = "relaxed") {
        current = palette
        currentUiStyle = uiStyle
    }

    val Background: Color get() = current.background
    val Surface: Color get() = current.surface
    val Card: Color get() = current.card
    val CardElevated: Color get() = current.cardElevated
    val Border: Color get() = current.border
    val TextPrimary: Color get() = current.textPrimary
    val TextSecondary: Color get() = current.textSecondary
    val TextMuted: Color get() = current.textMuted
    val Accent: Color get() = current.accent
    val Danger: Color get() = Color(0xFFE05D5D)
    val StealthActive: Color get() = current.highlight
    val TagBg: Color get() = current.tagBg

    val UiStyle: String get() = currentUiStyle
    val IsRelaxed: Boolean get() = currentUiStyle == "relaxed"
    val CardRadius: Dp get() = if (IsRelaxed) 26.dp else 16.dp
    val TileRadius: Dp get() = if (IsRelaxed) 24.dp else 16.dp
    val SheetRadius: Dp get() = if (IsRelaxed) 32.dp else 24.dp
}

/**
 * Tactile cushioned press feel: gentle spring shrink + optional subtle haptic tick.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.relaxedPressable(
    enabled: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val targetScale = if (pressed && VoidColors.IsRelaxed) 0.93f else if (pressed) 0.97f else 1f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (VoidColors.IsRelaxed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            onLongClick = onLongClick?.let { longAction ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    longAction()
                }
            },
        )
}

@Composable
fun VoidLauncherTheme(
    paletteId: String = VoidPalettes.SoftClay.id,
    uiStyle: String = "relaxed",
    content: @Composable () -> Unit,
) {
    val palette = VoidPalettes.byId(paletteId)
    VoidColors.apply(palette, uiStyle)

    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.background,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.card,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = VoidColors.Danger,
    )

    val typography = Typography(
        displayLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = if (uiStyle == "relaxed") 62.sp else 58.sp,
            letterSpacing = (-2).sp,
            color = palette.textPrimary,
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp,
            letterSpacing = (-0.2).sp,
            color = palette.textPrimary,
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = palette.textPrimary,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = palette.textSecondary,
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.2.sp,
            color = palette.textMuted,
        ),
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content,
    )
}
