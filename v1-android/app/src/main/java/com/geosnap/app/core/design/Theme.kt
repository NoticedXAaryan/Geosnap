package com.geosnap.app.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.geosnap.app.R

val Sora = FontFamily(Font(R.font.sora_semibold, FontWeight.SemiBold))
val Manrope = FontFamily(Font(R.font.manrope_regular, FontWeight.Normal), Font(R.font.manrope_semibold, FontWeight.SemiBold))
val SpaceMono = FontFamily(Font(R.font.spacemono_regular, FontWeight.Normal))

/** Type scale: Sora for headlines, Manrope for body and labels, Space Mono for coordinates and camera values. */
data class GeoType(
    val hero: TextStyle,
    val display: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    val meta: TextStyle,
    val overline: TextStyle,
)

fun geoType(p: Palette) = GeoType(
    hero = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.2).sp, color = p.text),
    display = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-1.1).sp, color = p.text),
    title = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, letterSpacing = (-0.5).sp, color = p.text),
    heading = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = p.text),
    body = TextStyle(fontFamily = Manrope, fontSize = 15.sp, lineHeight = 22.sp, color = p.text),
    label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.text),
    caption = TextStyle(fontFamily = Manrope, fontSize = 13.sp, lineHeight = 18.sp, color = p.textMuted),
    meta = TextStyle(fontFamily = SpaceMono, fontSize = 12.sp, color = p.textMuted),
    overline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.4.sp, color = p.textMuted),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val LocalType = staticCompositionLocalOf { geoType(DarkPalette) }

object Geo {
    val c: Palette @Composable get() = LocalPalette.current
    val t: GeoType @Composable get() = LocalType.current
}

/**
 * Text inside bars of a fixed height (tab bar, action bars) grows with the system font size only up to
 * [max], like Android's own navigation bar; beyond that the labels would be cut off.
 */
@Composable
fun BarText(max: Float = 1.15f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(max)), content = content)
}

enum class Appearance { System, Light, Dark }

@Composable
fun GeoSnapTheme(appearance: Appearance = Appearance.Dark, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        Appearance.System -> isSystemInDarkTheme()
        Appearance.Dark -> true
        Appearance.Light -> false
    }
    val palette = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = palette.primary, onPrimary = palette.onPrimary, background = palette.background, surface = palette.surface, onSurface = palette.text, onBackground = palette.text)
    } else {
        lightColorScheme(primary = palette.primary, onPrimary = palette.onPrimary, background = palette.background, surface = palette.surface, onSurface = palette.text, onBackground = palette.text)
    }
    CompositionLocalProvider(LocalPalette provides palette, LocalType provides geoType(palette)) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
