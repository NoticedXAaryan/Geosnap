package com.geosnap.app.core.design

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass

/**
 * GeoSnap's glass material: real backdrop refraction, rim light and chromatic edge (haze-glass,
 * RuntimeShader on API 33+, blur fallback below), lit from the top-left like the v0 recipe.
 * Content behind it must be marked with Modifier.hazeSource(state).
 */
enum class GlassWeight { Thin, Regular, Thick }

fun glassStyle(shape: RoundedCornerShape, palette: Palette, weight: GlassWeight, tint: Color? = null) = GlassStyle {
    shape(shape)
    tint(tint ?: palette.glassTint.copy(alpha = when (weight) { GlassWeight.Thin -> 0.28f; GlassWeight.Regular -> 0.42f; GlassWeight.Thick -> 0.58f }))
    lightPosition(Alignment.TopStart)
    specularIntensity(if (palette.dark) 0.55f else 0.75f)
    chromaticAberrationStrength(0.35f)
    pressed {
        // Brighter, tighter light where the finger is.
    }
}

@Composable
fun Modifier.geoGlass(
    state: HazeState,
    shape: RoundedCornerShape,
    weight: GlassWeight = GlassWeight.Regular,
    tint: Color? = null,
    interactionSource: MutableInteractionSource? = null,
): Modifier {
    val palette = Geo.c
    val style = remember(shape, palette, weight, tint) { glassStyle(shape, palette, weight, tint) }
    return this.hazeGlass(
        input = HazeInput.Backdrop(state),
        style = style,
        interactionSource = interactionSource,
    )
}
