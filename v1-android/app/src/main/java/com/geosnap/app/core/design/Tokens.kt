package com.geosnap.app.core.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Design tokens, ported from the v0 prototype (lib/theme.ts, lib/glass.ts, lib/motion.ts)
 * and docs/ui-reference. Accents carry meaning: yellow = selected / active value,
 * coral = chips and badges, fern = good GPS fix.
 */
object Brand {
    val Ink = Color(0xFF0C0C0E)
    val Bone = Color(0xFFF2EFE9)
    val SurveyYellow = Color(0xFFF5C451)
    val Coral = Color(0xFFF28C6B)
    val Fern = Color(0xFF8FCB8F)
    val Record = Color(0xFFFF3B30)
}

@Immutable
data class Palette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val textFaint: Color,
    val primary: Color,
    val onPrimary: Color,
    val highlight: Color,
    val onHighlight: Color,
    val accent: Color,
    val success: Color,
    val danger: Color,
    val glassTint: Color,
    val glassRim: Color,
    val surfacePressed: Color,
    val borderStrong: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val warning: Color,
    val dangerContainer: Color,
    val scrim: Color,
    val cream: Color,
)

val DarkPalette = Palette(
    dark = true,
    background = Brand.Ink,
    surface = Color(0xFF18181B),
    surfaceVariant = Color(0xFF232327),
    border = Color(0xFF26262B),
    text = Brand.Bone,
    textMuted = Color(0xFFA7A6AE),
    textFaint = Color(0xFF6E6D75),
    primary = Brand.Bone,
    onPrimary = Brand.Ink,
    highlight = Brand.SurveyYellow,
    onHighlight = Brand.Ink,
    accent = Brand.Coral,
    success = Brand.Fern,
    danger = Color(0xFFFF8A80),
    glassTint = Color(0x8C22222A),
    glassRim = Color(0x24FFFFFF),
    surfacePressed = Color(0xFF2D2D32),
    borderStrong = Color(0xFF3A3A41),
    primaryContainer = Color(0xFF2A2A30),
    onPrimaryContainer = Brand.Bone,
    warning = Brand.SurveyYellow,
    dangerContainer = Color(0xFF3D1A19),
    scrim = Color(0x9E000000),
    cream = Color(0xFFF2E6B8),
)

val LightPalette = Palette(
    dark = false,
    background = Color(0xFFF6F6F4),
    surface = Color.White,
    surfaceVariant = Color(0xFFECECE8),
    border = Color(0xFFE4E4DF),
    text = Color(0xFF111113),
    textMuted = Color(0xFF5F5F66),
    textFaint = Color(0xFF94949A),
    primary = Color(0xFF111113),
    onPrimary = Color.White,
    highlight = Color(0xFFB7860F),
    onHighlight = Color.White,
    accent = Color(0xFFD9694A),
    success = Color(0xFF2F7A45),
    danger = Color(0xFFB3261E),
    glassTint = Color(0x99FFFFFF),
    glassRim = Color(0x1A000000),
    surfacePressed = Color(0xFFE2E2DD),
    borderStrong = Color(0xFFC9C9C2),
    primaryContainer = Color(0xFFE9E8E3),
    onPrimaryContainer = Color(0xFF111113),
    warning = Color(0xFF9A6400),
    dangerContainer = Color(0xFFFBE4E2),
    scrim = Color(0x800A0A0C),
    cream = Color(0xFFF2E6B8),
)

/** Camera UI is always dark, like a pro camera. */
object CameraColors {
    val bg = Color.Black
    val text = Color.White
    val textMuted = Color(0x9EFFFFFF)
    val scrim = Color(0x6B000000)
    val scrimStrong = Color(0xB8000000)
    val glass = Color(0x941E1E22)
    val glassBorder = Color(0x24FFFFFF)
    val selected = Brand.SurveyYellow
    val record = Brand.Record
}

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Radius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val thumb = 16.dp
    val card = 28.dp
    val xl = 28.dp
    val pill = 999.dp
}

/** Space tab screens leave at the bottom so content clears the floating tab bar. */
val TabBarSpace = 120.dp

/** Motion tokens: springs first (interruptible), durations for the rest. */
object Motion {
    const val MICRO = 120
    const val PRESS = 160
    const val COMPONENT = 240
    const val SCREEN = 380
    const val ORGANIC = 560

    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseInOut = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    fun <T> press() = spring<T>(dampingRatio = 0.9f, stiffness = 900f)
    fun <T> release() = spring<T>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
    fun <T> snappy() = spring<T>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
    fun <T> sheet() = spring<T>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
    fun <T> component() = tween<T>(COMPONENT, easing = EaseOut)

    const val SCALE_BUTTON = 0.96f
    const val SCALE_ICON = 0.9f
    const val SCALE_ORB = 0.88f
}
