package com.geosnap.app.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.core.view.doOnLayout
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.geosnap.app.core.media.CaptureSaver
import com.geosnap.app.core.model.MapStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import kotlin.math.hypot

/** A point on the map: a capture (thumbnail pin) or the single location being shown. */
data class MapPin(val id: String, val latitude: Double, val longitude: Double, val thumbPath: String? = null, val isVideo: Boolean = false)

private val TOPO = XYTileSource("OpenTopoMap", 0, 17, 256, ".png", arrayOf("https://a.tile.opentopomap.org/", "https://b.tile.opentopomap.org/", "https://c.tile.opentopomap.org/"), "© OpenStreetMap · OpenTopoMap")

fun tileSourceFor(style: MapStyle): OnlineTileSourceBase = if (style == MapStyle.Topo) TOPO else TileSourceFactory.MAPNIK

/**
 * Native OpenStreetMap view (osmdroid): smooth pan and pinch, disk tile cache, identified requests.
 * Pins are round photo thumbnails; pins that overlap at the current zoom merge into a numbered cluster.
 */
@Composable
fun OsmMap(
    pins: List<MapPin>,
    modifier: Modifier = Modifier,
    style: MapStyle = MapStyle.Standard,
    selectedId: String? = null,
    accuracyMeters: Double? = null,
    interactive: Boolean = true,
    fitKey: Any? = pins.size,
    singleZoom: Double = 16.5,
    state: GeoMapState? = null,
    onSelect: (List<String>) -> Unit = {},
    onTapEmpty: () -> Unit = {},
    onLoadingChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val overlay = remember { PinOverlay(context, density) }
    val map = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            setUseDataConnection(true)
            minZoomLevel = 2.0
            maxZoomLevel = 19.0
            isVerticalMapRepetitionEnabled = false
            // Calm placeholder while tiles download, instead of osmdroid's grey checkerboard.
            overlayManager.tilesOverlay.loadingBackgroundColor = 0xFFE9E6DF.toInt()
            overlayManager.tilesOverlay.loadingLineColor = 0xFFE9E6DF.toInt()
            overlays.add(overlay)
        }
    }
    val loadingCallback = androidx.compose.runtime.rememberUpdatedState(onLoadingChange)
    DisposableEffect(map) {
        val states = map.overlayManager.tilesOverlay.tileStates
        var last: Boolean? = null
        val check = Runnable {
            // After each draw pass: still loading while any visible tile has no image yet.
            val loading = states.total == 0 || states.notFound > 0
            if (loading != last) { last = loading; loadingCallback.value(loading) }
        }
        states.runAfters.add(check)
        onDispose { states.runAfters.remove(check) }
    }
    LaunchedEffect(state) {
        state?.commands?.collect { cmd ->
            when (cmd) {
                MapCommand.ZoomIn -> map.controller.zoomIn()
                MapCommand.ZoomOut -> map.controller.zoomOut()
            }
        }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        map.onResume()
        onDispose { lifecycle.removeObserver(obs); map.onPause(); map.onDetach(); overlay.thumbs.clear() }
    }
    LaunchedEffect(style) { map.setTileSource(tileSourceFor(style)) }
    LaunchedEffect(pins, selectedId) {
        overlay.pins = pins
        overlay.selectedId = selectedId
        map.invalidate()
        // Load thumbnails off the main thread, then redraw.
        withContext(Dispatchers.IO) {
            pins.filter { it.thumbPath != null && overlay.thumbs[it.id] == null }.forEach { p ->
                CaptureSaver.decodeUpright(p.thumbPath!!, 160)?.let { overlay.thumbs[p.id] = it }
            }
        }
        map.postInvalidate()
    }
    LaunchedEffect(accuracyMeters, selectedId, pins) {
        map.overlays.removeAll { it is Polygon }
        val p = pins.find { it.id == selectedId } ?: pins.singleOrNull()
        if (p != null && accuracyMeters != null && accuracyMeters > 0) {
            map.overlays.add(0, Polygon(map).apply {
                points = Polygon.pointsAsCircle(GeoPoint(p.latitude, p.longitude), accuracyMeters)
                fillPaint.color = 0x332F80ED
                outlinePaint.color = 0x992F80ED.toInt()
                outlinePaint.strokeWidth = 1.5f * density
                setOnClickListener { _, _, _ -> false }
            })
        }
        map.invalidate()
    }
    overlay.onSelect = onSelect
    overlay.onTapEmpty = onTapEmpty

    AndroidView(
        factory = {
            @SuppressLint("ClickableViewAccessibility")
            map.setOnTouchListener { v, e ->
                // Keep the surrounding scroll from stealing pans and pinches.
                if (e.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true)
                !interactive
            }
            map
        },
        modifier = modifier,
    )

    LaunchedEffect(fitKey) {
        val pts = pins
        if (pts.isEmpty()) return@LaunchedEffect
        map.doOnLayout {
            if (pts.all { it.latitude == pts[0].latitude && it.longitude == pts[0].longitude }) {
                map.controller.setZoom(singleZoom)
                map.controller.setCenter(GeoPoint(pts[0].latitude, pts[0].longitude))
            } else {
                val box = BoundingBox.fromGeoPointsSafe(pts.map { GeoPoint(it.latitude, it.longitude) })
                map.zoomToBoundingBox(box.increaseByScale(1.35f), false, (32 * density).toInt().coerceAtMost(minOf(map.width, map.height) / 4))
                if (map.zoomLevelDouble > 16.5) map.controller.setZoom(16.5)
            }
        }
    }
}

/** Draws thumbnail pins and clusters; handles taps. */
private class PinOverlay(context: Context, private val density: Float) : Overlay() {
    var pins: List<MapPin> = emptyList()
    var selectedId: String? = null
    val thumbs = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    var onSelect: (List<String>) -> Unit = {}
    var onTapEmpty: () -> Unit = {}
    private var clusters: List<Pair<Point, List<MapPin>>> = emptyList()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5C451.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A30.toInt() }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000 }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE53935.toInt() }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0C0C0E.toInt() }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 11f * density; typeface = Typeface.DEFAULT_BOLD }
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun draw(c: Canvas, map: MapView, shadowPass: Boolean) {
        if (shadowPass) return
        val proj = map.projection
        val radius = 20f * density
        // Group pins whose circles would overlap at this zoom.
        val out = mutableListOf<Pair<Point, MutableList<MapPin>>>()
        for (p in pins) {
            val pt = proj.toPixels(GeoPoint(p.latitude, p.longitude), null)
            val hit = out.firstOrNull { hypot((it.first.x - pt.x).toFloat(), (it.first.y - pt.y).toFloat()) < radius * 1.6f }
            if (hit != null) hit.second.add(p) else out.add(pt to mutableListOf(p))
        }
        clusters = out
        val single = pins.size == 1 && pins[0].thumbPath == null
        for ((pt, group) in out) {
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            if (single) {
                c.drawCircle(x, y, 9f * density, ring)
                c.drawCircle(x, y, 6.5f * density, dot)
                continue
            }
            val isSel = group.any { it.id == selectedId }
            val r = if (isSel) radius * 1.18f else radius
            c.drawCircle(x, y + 2 * density, r + 2.5f * density, shadow)
            c.drawCircle(x, y, r + 2.5f * density, if (isSel) sel else ring)
            val lead = group.first()
            val bmp = thumbs[lead.id]
            if (bmp != null) {
                val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val scale = (2 * r) / minOf(bmp.width, bmp.height)
                shader.setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(x - bmp.width * scale / 2, y - bmp.height * scale / 2) })
                img.shader = shader
                c.drawCircle(x, y, r, img)
            } else c.drawCircle(x, y, r, fill)
            if (group.size > 1) {
                val bx = x + r * 0.75f; val by = y - r * 0.75f
                c.drawCircle(bx, by, 10f * density, badge)
                c.drawText("${group.size}", bx, by + 4f * density, badgeText)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, map: MapView): Boolean {
        val r = 26f * density
        val hit = clusters.firstOrNull { hypot(it.first.x - e.x, it.first.y - e.y) < r }
        if (hit != null) { onSelect(hit.second.map { it.id }); return true }
        onTapEmpty()
        return false
    }
}
