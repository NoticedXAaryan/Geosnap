package com.geosnap.app.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/**
 * Physical press: compresses on touch with a firm spring, recovers with an elastic overshoot.
 * Interruptible (a new press retargets the running spring). Optional haptic tick.
 */
@Composable
fun Modifier.springPress(
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scaleTo: Float = Motion.SCALE_BUTTON,
    haptic: Boolean = true,
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
): Modifier {
    val scale = remember { Animatable(1f) }
    val feedback = LocalHapticFeedback.current
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    if (haptic) feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                    scale.animateTo(scaleTo, Motion.press())
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> scale.animateTo(1f, Motion.release())
            }
        }
    }
    return this
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, role = role, onClickLabel = label, onClick = onClick)
}
