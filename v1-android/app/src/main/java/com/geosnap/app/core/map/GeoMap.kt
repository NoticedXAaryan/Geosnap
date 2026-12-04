package com.geosnap.app.core.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.model.MapStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** Which basemap this build uses. Google needs a Maps SDK key at build time; otherwise OpenStreetMap. */
object MapProvider {
    val google: Boolean get() = BuildConfig.MAPS_API_KEY.isNotBlank()

    /** Styles the current provider can draw. Satellite imagery is only available through Google. */
    fun styles(): List<MapStyle> = if (google) MapStyle.entries else listOf(MapStyle.Standard, MapStyle.Topo)

    fun supported(style: MapStyle) = style in styles()
}

sealed interface MapCommand {
    data object ZoomIn : MapCommand
    data object ZoomOut : MapCommand
}

/** Lets UI outside the map (zoom buttons) drive whichever provider is showing. */
class GeoMapState {
    private val _commands = MutableSharedFlow<MapCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<MapCommand> = _commands
    fun zoomIn() { _commands.tryEmit(MapCommand.ZoomIn) }
    fun zoomOut() { _commands.tryEmit(MapCommand.ZoomOut) }
}

/** Pins grouped for drawing: [leadIndex] picks the thumbnail; the group's size becomes a badge. */
data class PinCluster(val pins: List<MapPin>) {
    val lead: MapPin get() = pins.first()
}

object PinClustering {
    /**
     * Greedy clustering in Web-Mercator "world" pixels at [zoom] (256 px tiles scaled by [density]).
     * Pins closer than [mergeDp] on screen merge, matching how the OSM overlay groups them.
     */
    fun cluster(pins: List<MapPin>, zoom: Double, density: Float, mergeDp: Float = 32f): List<PinCluster> {
        val world = 256.0 * density * 2.0.pow(zoom)
        val out = mutableListOf<Triple<Double, Double, MutableList<MapPin>>>()
        val limit = mergeDp * density
        for (p in pins) {
            val x = (p.longitude + 180.0) / 360.0 * world
            val lat = p.latitude.coerceIn(-85.0511, 85.0511) * PI / 180.0
            val y = (1.0 - ln(tan(lat) + 1.0 / kotlin.math.cos(lat)) / PI) / 2.0 * world
            val hit = out.firstOrNull { hypot(it.first - x, it.second - y) < limit }
            if (hit != null) hit.third.add(p) else out.add(Triple(x, y, mutableListOf(p)))
        }
        return out.map { PinCluster(it.third) }
    }
}

/**
 * The app's map: Google Maps when the build has a Maps key, otherwise the OpenStreetMap view.
 * Adds zoom buttons, a loading bar while tiles arrive, and an offline notice when they never do.
 */
@Composable
fun GeoMap(
    pins: List<MapPin>,
    modifier: Modifier = Modifier,
    style: MapStyle = MapStyle.Standard,
    selectedId: String? = null,
    accuracyMeters: Double? = null,
    interactive: Boolean = true,
    controls: Boolean = interactive,
    fitKey: Any? = pins.size,
    singleZoom: Double = 16.5,
    onSelect: (List<String>) -> Unit = {},
    onTapEmpty: () -> Unit = {},
) {
    val state = remember { GeoMapState() }
    var loading by remember { mutableStateOf(true) }
    var stalled by remember { mutableStateOf(false) }
    val effective = if (MapProvider.supported(style)) style else MapStyle.Standard
    LaunchedEffect(loading) {
        stalled = false
        if (loading) { delay(9_000); stalled = true }
    }
    Box(modifier.background(Geo.c.surfaceVariant)) {
        if (MapProvider.google) {
            GoogleGeoMap(pins, Modifier.fillMaxSize(), effective, selectedId, accuracyMeters, interactive, fitKey, singleZoom, state, onSelect, onTapEmpty) { loading = it }
        } else {
            OsmMap(pins, Modifier.fillMaxSize(), effective, selectedId, accuracyMeters, interactive, fitKey, singleZoom, state, onSelect, onTapEmpty) { loading = it }
        }

        // First paint: a centered spinner over the placeholder. Later refreshes: a thin bar on top.
        var everLoaded by remember { mutableStateOf(false) }
        LaunchedEffect(loading) { if (!loading) everLoaded = true }
        AnimatedVisibility(loading && !stalled && !everLoaded, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            CircularProgressIndicator(Modifier.size(28.dp).testTag("map-loading"), color = Geo.c.highlight, strokeWidth = 2.5.dp)
        }
        AnimatedVisibility(loading && !stalled && everLoaded, Modifier.align(Alignment.TopCenter).fillMaxWidth(), enter = fadeIn(), exit = fadeOut()) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = Geo.c.highlight, trackColor = Color.Transparent)
        }
        AnimatedVisibility(loading && stalled, Modifier.align(Alignment.BottomStart).padding(Space.sm), enter = fadeIn(), exit = fadeOut()) {
            Text(
                "Map tiles unavailable offline. Pins still work.",
                style = Geo.t.caption.copy(fontSize = 11.sp, color = Color.White),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xB3000000)).padding(horizontal = 8.dp, vertical = 4.dp).testTag("map-offline"),
            )
        }

        if (controls) {
            MapControlPill(Modifier.align(Alignment.CenterEnd).padding(Space.sm), vertical = true) {
                MapControlButton(Icons.zoomIn, "Zoom in", "map-zoom-in") { state.zoomIn() }
                MapControlButton(Icons.zoomOut, "Zoom out", "map-zoom-out") { state.zoomOut() }
            }
        }
        if (!MapProvider.google) {
            // OpenStreetMap's licence requires visible credit; Google draws its own.
            Row(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Text(
                    if (effective == MapStyle.Topo) "© OpenStreetMap · OpenTopoMap" else "© OpenStreetMap",
                    style = Geo.t.caption.copy(fontSize = 9.sp, color = Color(0x99000000)),
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0x99FFFFFF)).padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/** Solid, shadowed container so map buttons stay legible over any basemap or satellite imagery. */
@Composable
fun MapControlPill(modifier: Modifier = Modifier, vertical: Boolean = false, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(50)
    val inner = Modifier.shadow(4.dp, shape).clip(shape).background(Geo.c.surface.copy(alpha = 0.95f)).padding(2.dp)
    if (vertical) Column(modifier.then(inner)) { content() } else Row(modifier.then(inner)) { content() }
}

@Composable
fun MapControlButton(icon: com.geosnap.app.core.design.GeoIcon, label: String, testTag: String, active: Boolean = false, onClick: () -> Unit) {
    GeoIconButton(icon, label, onClick, size = 40.dp, color = Geo.c.text, active = active, testTag = testTag)
}
