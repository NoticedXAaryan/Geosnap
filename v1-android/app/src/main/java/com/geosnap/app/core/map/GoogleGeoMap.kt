package com.geosnap.app.core.map

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import com.geosnap.app.core.media.CaptureSaver
import com.geosnap.app.core.model.MapStyle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private fun mapType(style: MapStyle) = when (style) {
    MapStyle.Standard -> MapType.NORMAL
    MapStyle.Topo -> MapType.TERRAIN
    MapStyle.Satellite -> MapType.HYBRID
}

/** Google Maps basemap with the same thumbnail pins, clusters and accuracy circle as [OsmMap]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun GoogleGeoMap(
    pins: List<MapPin>,
    modifier: Modifier,
    style: MapStyle,
    selectedId: String?,
    accuracyMeters: Double?,
    interactive: Boolean,
    fitKey: Any?,
    singleZoom: Double,
    state: GeoMapState,
    onSelect: (List<String>) -> Unit,
    onTapEmpty: () -> Unit,
    onLoadingChange: (Boolean) -> Unit,
) {
    val density = LocalDensity.current.density
    val camera = rememberCameraPositionState()
    var loaded by remember { mutableStateOf(false) }
    val loadingCb by rememberUpdatedState(onLoadingChange)
    val thumbs = remember { mutableStateMapOf<String, Bitmap>() }
    val icons = remember { HashMap<String, BitmapDescriptor>() }

    LaunchedEffect(pins) {
        withContext(Dispatchers.IO) {
            pins.filter { it.thumbPath != null && it.id !in thumbs }.forEach { p ->
                CaptureSaver.decodeUpright(p.thumbPath!!, 160)?.let { bmp -> withContext(Dispatchers.Main) { thumbs[p.id] = bmp } }
            }
        }
    }
    LaunchedEffect(state) {
        state.commands.collect { cmd ->
            when (cmd) {
                MapCommand.ZoomIn -> camera.animate(CameraUpdateFactory.zoomIn(), 250)
                MapCommand.ZoomOut -> camera.animate(CameraUpdateFactory.zoomOut(), 250)
            }
        }
    }
    LaunchedEffect(fitKey, loaded) {
        if (!loaded || pins.isEmpty()) return@LaunchedEffect
        val first = LatLng(pins[0].latitude, pins[0].longitude)
        if (pins.all { it.latitude == first.latitude && it.longitude == first.longitude }) {
            camera.move(CameraUpdateFactory.newLatLngZoom(first, singleZoom.toFloat()))
        } else {
            val bounds = LatLngBounds.builder().apply { pins.forEach { include(LatLng(it.latitude, it.longitude)) } }.build()
            camera.move(CameraUpdateFactory.newLatLngBounds(bounds, (48 * density).roundToInt()))
            if (camera.position.zoom > 16.5f) camera.move(CameraUpdateFactory.zoomTo(16.5f))
        }
    }

    // Recluster on half-zoom steps so pins merge and split as the user zooms.
    val zoomStep = (camera.position.zoom * 2).roundToInt() / 2.0
    val clusters = remember(pins, zoomStep, density) { PinClustering.cluster(pins, zoomStep, density) }
    val single = pins.size == 1 && pins[0].thumbPath == null

    val disallow = remember { RequestDisallowInterceptTouchEvent() }
    Box(
        modifier.pointerInteropFilter(disallow) { e ->
            // Keep the surrounding scroll from stealing pans and pinches.
            if (e.actionMasked == MotionEvent.ACTION_DOWN && interactive) disallow(true)
            false
        },
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            properties = MapProperties(mapType = mapType(style)),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                indoorLevelPickerEnabled = false,
                tiltGesturesEnabled = false,
                rotationGesturesEnabled = interactive,
                scrollGesturesEnabled = interactive,
                zoomGesturesEnabled = interactive,
                compassEnabled = interactive,
            ),
            onMapLoaded = { loaded = true; loadingCb(false) },
            onMapClick = { onTapEmpty() },
        ) {
            if (loaded) {
                val focus = pins.find { it.id == selectedId } ?: pins.singleOrNull()
                if (focus != null && accuracyMeters != null && accuracyMeters > 0) {
                    Circle(
                        center = LatLng(focus.latitude, focus.longitude),
                        radius = accuracyMeters,
                        fillColor = Color(0x332F80ED),
                        strokeColor = Color(0x992F80ED),
                        strokeWidth = 1.5f * density,
                    )
                }
                for (cluster in clusters) {
                    val lead = cluster.lead
                    val isSel = cluster.pins.any { it.id == selectedId }
                    val thumb = thumbs[lead.id]
                    val iconKey = "${lead.id}|${cluster.pins.size}|$isSel|${thumb != null}|$single"
                    val icon = icons.getOrPut(iconKey) {
                        BitmapDescriptorFactory.fromBitmap(PinBitmaps.render(thumb, cluster.pins.size, isSel, single, density))
                    }
                    key(lead.id, cluster.pins.size) {
                        Marker(
                            state = remember { MarkerState(LatLng(lead.latitude, lead.longitude)) },
                            icon = icon,
                            anchor = Offset(0.5f, 0.5f),
                            zIndex = if (isSel) 2f else 1f,
                            onClick = { onSelect(cluster.pins.map { it.id }); true },
                        )
                    }
                }
            }
        }
    }
}

/** Round photo pins with a white ring, gold when selected, and a count badge for clusters. */
internal object PinBitmaps {
    fun render(thumb: Bitmap?, count: Int, selected: Boolean, plainDot: Boolean, density: Float): Bitmap {
        if (plainDot) {
            val size = (20 * density).roundToInt()
            return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b)
                c.drawCircle(size / 2f, size / 2f, 9f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
                c.drawCircle(size / 2f, size / 2f, 6.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE53935.toInt() })
            }
        }
        val r = (if (selected) 23.6f else 20f) * density
        val ring = 2.5f * density
        val badgeR = 10f * density
        val pad = badgeR
        val size = ((r + ring) * 2 + pad * 2).roundToInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        c.drawCircle(cx, cy + 2 * density, r + ring, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000 })
        c.drawCircle(cx, cy, r + ring, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (selected) 0xFFF5C451.toInt() else android.graphics.Color.WHITE })
        if (thumb != null) {
            val shader = BitmapShader(thumb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = (2 * r) / minOf(thumb.width, thumb.height)
            shader.setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(cx - thumb.width * scale / 2, cy - thumb.height * scale / 2) })
            c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
        } else {
            c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A30.toInt() })
        }
        if (count > 1) {
            val bx = cx + r * 0.75f
            val by = cy - r * 0.75f
            c.drawCircle(bx, by, badgeR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0C0C0E.toInt() })
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 11f * density; typeface = Typeface.DEFAULT_BOLD }
            c.drawText("$count", bx, by + 4f * density, text)
        }
        return bmp
    }
}
