package com.geosnap.app.feature.home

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

private val BAR_H = 58.dp
private val LENS = 76.dp
private val SIDE_W = 118.dp
private val HUG = 7.dp

/**
 * Floating navigation: Photos · [camera] · Places. Two glass capsules hug a bigger camera lens
 * (no ring around it). Their inner ends curve towards the lens; pressing the lens squeezes them in
 * and the glass flows together (haze glass container), then the camera opens from the lens.
 * Both sides are equal width, so the lens is always dead centre.
 */
@Composable
fun GeoTabBar(active: HomeTab, onTab: (HomeTab) -> Unit, onCamera: (centre: Offset) -> Unit, modifier: Modifier = Modifier) {
    val feedback = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val squeeze by animateDpAsState(if (pressed) 0.dp else HUG, if (pressed) Motion.press() else Motion.release(), label = "squeeze")
    var lensCentre by remember { mutableStateOf(Offset.Zero) }
    val haze = LocalHaze.current

    Row(
        modifier.testTag("tab-bar").then(if (haze != null) Modifier.hazeGlassContainer(14.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Capsule(active, HomeTab.Photos, onTab, leftSide = true)
        Spacer(Modifier.width(squeeze))
        Lens(
            onPressedChange = { pressed = it; if (it) feedback.performHapticFeedback(HapticFeedbackType.LongPress) },
            onClick = { onCamera(lensCentre) },
            onCentre = { lensCentre = it },
        )
        Spacer(Modifier.width(squeeze))
        Capsule(active, HomeTab.Places, onTab, leftSide = false)
    }
}

@Composable
private fun Capsule(active: HomeTab, tab: HomeTab, onTab: (HomeTab) -> Unit, leftSide: Boolean) {
    val c = Geo.c
    val focused = active == tab
    val feedback = LocalHapticFeedback.current
    // Outer end is a full capsule; the end facing the lens is softer, so the bar reads as wrapping the lens.
    val shape = if (leftSide) RoundedCornerShape(topStart = 29.dp, bottomStart = 29.dp, topEnd = 20.dp, bottomEnd = 20.dp)
    else RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 29.dp, bottomEnd = 29.dp)
    val fill by animateFloatAsState(if (focused) 1f else 0f, Motion.snappy(), label = "pill")
    Box(
        Modifier.width(SIDE_W).height(BAR_H).glass(shape, GlassWeight.Regular)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                if (!focused) {
                    feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onTab(tab)
                }
            }
            .testTag(tab.tag)
            .semantics { selected = focused; contentDescription = tab.label },
        contentAlignment = Alignment.Center,
    ) {
        // Inner lit pill for the active tab.
        Box(
            Modifier.padding(5.dp).fillMaxHeight().width(SIDE_W - 10.dp)
                .graphicsLayer { alpha = fill; scaleX = 0.86f + 0.14f * fill; scaleY = 0.86f + 0.14f * fill }
                .clip(shape)
                .background(if (c.dark) Color(0x17FFFFFF) else Color(0x0F000000))
                .border(0.5.dp, if (c.dark) Color(0x1FFFFFFF) else Color(0x14000000), shape),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            GeoIconView(tab.icon, 21.dp, if (focused) c.text else c.textMuted, filled = focused)
            AnimatedVisibility(focused, enter = fadeIn(tween(160)) + expandHorizontally(), exit = fadeOut(tween(100)) + shrinkHorizontally()) {
                Text(tab.label, style = Geo.t.label.copy(fontSize = 13.sp, color = c.text))
            }
        }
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
            .offset(y = (-6).dp)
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
