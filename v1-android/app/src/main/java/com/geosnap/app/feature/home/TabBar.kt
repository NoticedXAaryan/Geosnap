package com.geosnap.app.feature.home

import androidx.compose.ui.draw.shadow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GlassWeight
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LocalHaze
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.design.glass
import dev.chrisbanes.haze.glass.hazeGlassContainer
import kotlinx.coroutines.launch

enum class HomeTab(val label: String, val icon: GeoIcon, val tag: String) {
    Photos("Photos", Icons.gallery, "tab-index"),
    Places("Places", Icons.map, "tab-map"),
}

private val BAR_H = 64.dp
private val LENS = 72.dp
private val SLOT_W = 112.dp
private val GAP = 84.dp

/**
 * Floating navigation: one glass bar, Photos · [camera] · Places. The camera lens sits raised in the
 * middle. A lit pill marks the active tab and slides continuously with [position] (0 = Photos,
 * 1 = Places), so it follows the finger while swiping between the two screens.
 */
@Composable
fun GeoTabBar(position: Float, onTab: (HomeTab) -> Unit, onCamera: (centre: Offset) -> Unit, modifier: Modifier = Modifier) {
    val c = Geo.c
    val feedback = LocalHapticFeedback.current
    var lensCentre by remember { mutableStateOf(Offset.Zero) }
    val barShape = RoundedCornerShape(50)
    val active = if (position < 0.5f) HomeTab.Photos else HomeTab.Places
    Box(modifier.testTag("tab-bar"), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(SLOT_W * 2 + GAP + 12.dp).height(BAR_H)
                .shadow(14.dp, barShape, ambientColor = Color(0x66000000), spotColor = Color(0x66000000))
                .glass(barShape, GlassWeight.Regular),
        ) {
            // Sliding indicator.
            val x = 6.dp + (SLOT_W + GAP) * position.coerceIn(0f, 1f)
            Box(
                Modifier.offset(x = x, y = 6.dp).size(SLOT_W, BAR_H - 12.dp).clip(barShape)
                    .background(if (c.dark) Color(0x1FFFFFFF) else Color(0x12000000))
                    .border(0.5.dp, if (c.dark) Color(0x24FFFFFF) else Color(0x14000000), barShape),
            )
            Row(Modifier.fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Slot(HomeTab.Photos, 1f - kotlin.math.abs(position - 0f).coerceIn(0f, 1f), active == HomeTab.Photos) { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onTab(HomeTab.Photos) }
                Spacer(Modifier.width(GAP))
                Slot(HomeTab.Places, 1f - kotlin.math.abs(position - 1f).coerceIn(0f, 1f), active == HomeTab.Places) { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onTab(HomeTab.Places) }
            }
        }
        Lens(
            onPressedChange = { if (it) feedback.performHapticFeedback(HapticFeedbackType.LongPress) },
            onClick = { onCamera(lensCentre) },
            onCentre = { lensCentre = it },
        )
    }
}

/** A tab: icon + label, blending from muted to full colour as the indicator arrives ([lit] 0..1). */
@Composable
private fun Slot(tab: HomeTab, lit: Float, selectedNow: Boolean, onClick: () -> Unit) {
    val c = Geo.c
    val tint = androidx.compose.ui.graphics.lerp(c.textMuted, c.text, lit)
    Row(
        Modifier.width(SLOT_W).fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { if (!selectedNow) onClick() }
            .testTag(tab.tag)
            .semantics { selected = selectedNow; contentDescription = tab.label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        GeoIconView(tab.icon, 21.dp, tint, filled = lit > 0.5f)
        Text(tab.label, style = Geo.t.label.copy(fontSize = 13.sp, color = tint))
    }
}

/** The camera lens: a lit yellow core, sculpted with light top / shade bottom. No ring. */
@Composable
private fun Lens(onPressedChange: (Boolean) -> Unit, onClick: () -> Unit, onCentre: (Offset) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(src) {
        src.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> { onPressedChange(true); scope.launch { scale.animateTo(Motion.SCALE_ORB, Motion.press()) } }
                is PressInteraction.Release, is PressInteraction.Cancel -> { onPressedChange(false); scope.launch { scale.animateTo(1f, Motion.release()) } }
            }
        }
    }
    Box(
        Modifier.size(LENS)
            .offset(y = (-10).dp)
            .onGloballyPositioned { coords -> onCentre(coords.localToRoot(Offset(coords.size.width / 2f, coords.size.height / 2f))) }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; shadowElevation = 18f; shape = CircleShape; clip = true }
            .drawBehind {
                drawCircle(Brush.linearGradient(listOf(Color(0xFFFFDC7A), Brand.SurveyYellow, Color(0xFFE2A626)), start = Offset(size.width * 0.3f, 0f), end = Offset(size.width * 0.7f, size.height)))
                // Inner light and shade so it reads as a lit glass lens, not a flat disc.
                drawCircle(Color(0x8CFFFFFF), radius = size.minDimension / 2 - 1.5f, style = Stroke(2f), center = center.copy(y = center.y + 1f))
                drawCircle(Brush.verticalGradient(listOf(Color.Transparent, Color(0x33784600)), startY = size.height * 0.55f, endY = size.height))
            }
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .testTag("open-camera")
            .semantics { contentDescription = "Open camera" },
        contentAlignment = Alignment.Center,
    ) {
        GeoIconView(Icons.camera, 30.dp, Color(0xFF1A1406), filled = true)
    }
}
