package com.geosnap.app.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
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
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GlassWeight
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LocalHaze
import com.geosnap.app.core.design.geoGlass
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import kotlinx.coroutines.launch
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class HomeTab(val label: String, val icon: GeoIcon, val tag: String) {
    Photos("Photos", Icons.gallery, "tab-index"),
    Places("Places", Icons.map, "tab-map"),
}

private val BAR_H = 64.dp
private val RISE = 20.dp     // how far the glass rises above the bar around the camera button
private val HALO = 84.dp     // the glass bulge holding the camera button (= bar + rise, so it never pokes out below)
private val LENS = 72.dp
private val SLOT_W = 108.dp
private val GAP = 98.dp
private val SignalYellow = Color(0xFFFFE33B)
private val Ink = Color(0xFF171914)

/**
 * Floating navigation: Photos · [camera] · Places on one liquid-glass bar. The camera button is the
 * biggest thing on it, sitting in a glass bulge that rises out of the bar. The highlight under the
 * active tab slides with [position] (0 = Photos, 1 = Places) and stretches mid-way, like a drop of liquid.
 */
@Composable
fun GeoTabBar(position: Float, onTab: (HomeTab) -> Unit, onCamera: (centre: Offset) -> Unit, modifier: Modifier = Modifier) {
    val c = Geo.c
    val feedback = LocalHapticFeedback.current
    var lensCentre by remember { mutableStateOf(Offset.Zero) }
    val pressed = remember { Animatable(0f) }
    val pill = RoundedCornerShape(50)
    val active = if (position < 0.5f) HomeTab.Photos else HomeTab.Places
    val barW = SLOT_W * 2 + GAP + 16.dp
    Box(modifier.width(barW).height(BAR_H + RISE).testTag("tab-bar")) {
        // The bulge: a glass disc behind the bar, so its top rises out of the bar's edge.
        Box(
            Modifier.align(Alignment.TopCenter).size(HALO)
                .graphicsLayer { val s = 1f + 0.06f * pressed.value; scaleX = s; scaleY = s }
                .shadow(16.dp, CircleShape, ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
                .rimlessGlass(pill),
        )
        // The bar.
        Box(
            Modifier.align(Alignment.BottomCenter).width(barW).height(BAR_H)
                .graphicsLayer { scaleY = 1f - 0.04f * pressed.value; transformOrigin = TransformOrigin(0.5f, 1f) }
                .shadow(16.dp, pill, ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
                .rimlessGlass(pill),
        )
        // One rim around bar + bulge together, so they read as a single piece of glass.
        val rim = Geo.c.glassRim
        Box(
            Modifier.matchParentSize().drawBehind {
                val barTop = RISE.toPx()
                val bar = Path().apply { addRoundRect(RoundRect(0f, barTop, size.width, size.height, CornerRadius((size.height - barTop) / 2))) }
                val r = HALO.toPx() / 2
                val halo = Path().apply { addOval(Rect(Offset(size.width / 2, r), r)) }
                val merged = Path().apply { op(bar, halo, PathOperation.Union) }
                drawPath(merged, Brush.verticalGradient(listOf(Color(0x66FFFFFF), rim, rim)), style = Stroke(1.dp.toPx()))
            },
        )
        // Liquid highlight under the active tab: stretches while it travels.
        val p = position.coerceIn(0f, 1f)
        val stretch = sin(PI * p).toFloat()
        val w = SLOT_W * (1f + 0.38f * stretch)
        val centreX = 8.dp + SLOT_W / 2 + (SLOT_W + GAP) * p
        Box(
            Modifier.offset(x = centreX - w / 2, y = RISE + 7.dp).size(w, BAR_H - 14.dp)
                .graphicsLayer { scaleY = 1f - 0.14f * stretch }
                .clip(pill)
                .drawBehind { drawRect(if (c.dark) Color(0x24FFFFFF) else Color(0x14000000)) },
        )
        Row(Modifier.offset(y = RISE).height(BAR_H).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Slot(HomeTab.Photos, 1f - abs(position - 0f).coerceIn(0f, 1f), active == HomeTab.Photos) { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onTab(HomeTab.Photos) }
            Spacer(Modifier.width(GAP))
            Slot(HomeTab.Places, 1f - abs(position - 1f).coerceIn(0f, 1f), active == HomeTab.Places) { feedback.performHapticFeedback(HapticFeedbackType.SegmentTick); onTab(HomeTab.Places) }
        }
        Lens(
            Modifier.align(Alignment.TopCenter).offset(y = (HALO - LENS) / 2),
            pressed = pressed,
            onPress = { feedback.performHapticFeedback(HapticFeedbackType.LongPress) },
            onClick = { onCamera(lensCentre) },
            onCentre = { lensCentre = it },
        )
    }
}

/** The app's glass (blurred backdrop when available) without its own outline. */
@Composable
private fun Modifier.rimlessGlass(shape: RoundedCornerShape): Modifier {
    val haze = LocalHaze.current
    return if (haze != null) this.geoGlass(haze, shape, GlassWeight.Regular)
    else this.clip(shape).background(Geo.c.surfaceVariant.copy(alpha = 0.85f))
}

/** A circle that wobbles like a drop (by [phase]) and morphs towards a rounded square as [morph] → 1. */
private fun liquidPath(radius: Float, c: Offset, phase: Float, morph: Float): Path {
    val path = Path()
    val steps = 96
    val n = 2f + 2f * morph
    val wobble = 0.012f * (1f - morph.coerceIn(0f, 1f))
    for (i in 0..steps) {
        val t = (2 * PI * i / steps).toFloat()
        val ct = kotlin.math.cos(t); val st = sin(t)
        val square = 1f / Math.pow((Math.pow(abs(ct).toDouble(), n.toDouble()) + Math.pow(abs(st).toDouble(), n.toDouble())), 1.0 / n).toFloat()
        val r = radius * (0.94f + 0.06f * (1f - morph.coerceIn(0f, 1f))) * (1f + (square - 1f) * morph.coerceIn(0f, 1f) * 0.9f) *
            (1f + wobble * sin(3 * t + phase) + wobble * 0.7f * sin(2 * t - phase * 1.4f))
        val x = c.x + r * ct; val y = c.y + r * st
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** A tab: icon + label, blending from muted to full colour as the highlight arrives ([lit] 0..1). */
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

/**
 * The camera button: a brand-yellow core inside a thin glass rim. Press squashes it and swells the
 * glass around it; release springs back past full size and a ring ripples out as the camera opens.
 */
@Composable
private fun Lens(modifier: Modifier, pressed: Animatable<Float, *>, onPress: () -> Unit, onClick: () -> Unit, onCentre: (Offset) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    val ripple = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val idle = rememberInfiniteTransition(label = "lens-idle")
    val phase by idle.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "lens-phase")
    LaunchedEffect(src) {
        src.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    onPress()
                    scope.launch { scale.animateTo(0.86f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)) }
                    scope.launch { pressed.animateTo(1f, tween(140)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMediumLow)) }
                    scope.launch { pressed.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow)) }
                    if (i is PressInteraction.Release) scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(560)) }
                }
            }
        }
    }
    Box(modifier.size(LENS), contentAlignment = Alignment.Center) {
        // Ripple ring.
        Box(
            Modifier.size(LENS).graphicsLayer {
                val r = ripple.value
                scaleX = 1f + 0.6f * r; scaleY = 1f + 0.6f * r; alpha = if (r == 0f || r == 1f) 0f else (1f - r)
            }.drawBehind { drawCircle(SignalYellow, style = Stroke(3.dp.toPx())) },
        )
        Box(
            Modifier.size(LENS)
                .onGloballyPositioned { coords -> onCentre(coords.localToRoot(Offset(coords.size.width / 2f, coords.size.height / 2f))) }
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .drawBehind {
                    // Morphing liquid core: a slowly wobbling drop at rest that melts into a soft rounded
                    // square while pressed (superellipse n: 2 → 4), then springs back.
                    val m = pressed.value.coerceIn(0f, 1.2f)
                    val blob = liquidPath(size.minDimension / 2 - 1.dp.toPx(), center, phase, m)
                    drawPath(blob, Color(0x55000000), style = Stroke(6.dp.toPx())) // soft contact shadow
                    drawPath(blob, SignalYellow)
                    clipPath(blob) {
                        drawCircle(Brush.radialGradient(listOf(Color(0x73FFFFFF), Color.Transparent), center = Offset(size.width * 0.32f, size.height * 0.26f), radius = size.minDimension * 0.55f))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x22806A00)), startY = size.height * 0.55f, endY = size.height))
                    }
                    drawPath(blob, Brush.linearGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFFFFF), Color(0x66FFFFFF)), start = Offset.Zero, end = Offset(size.width, size.height)), style = Stroke(1.5.dp.toPx()))
                }
                .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
                .testTag("open-camera")
                .semantics { contentDescription = "Open camera" },
            contentAlignment = Alignment.Center,
        ) {
            GeoIconView(Icons.camera, 30.dp, Ink, filled = true)
        }
    }
}
