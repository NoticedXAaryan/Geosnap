package com.geosnap.app.feature.viewer

import kotlin.math.roundToInt

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.Banner
import com.geosnap.app.core.design.BannerTone
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.CameraColors
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoChip
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GeoSheet
import com.geosnap.app.core.design.GeoTextField
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.ListRow
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Section
import com.geosnap.app.core.design.Sora
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.logic.Geo as GeoMath
import com.geosnap.app.core.logic.PlaceKind
import com.geosnap.app.core.logic.describeFix
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.map.MapPin
import com.geosnap.app.core.map.GeoMap
import com.geosnap.app.core.media.CaptureSaver
import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.PlaceOverride
import com.geosnap.app.core.model.PlaceSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun ViewerScreen(nav: NavHostController, id: String) {
    val app = LocalApp.current
    val context = LocalContext.current
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val start = remember { captures.indexOfFirst { it.id == id }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = start) { captures.size }
    var chrome by remember { mutableStateOf(true) }
    var showStamped by remember { mutableStateOf(true) }
    var infoOpen by remember { mutableStateOf(false) }
    var placeOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmOriginal by remember { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf(false) }
    var trimming by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val back: () -> Unit = { if (!nav.popBackStack()) nav.navigate(Routes.HOME) }
    LaunchedEffect(message) { if (message != null) { delay(3000); message = null } }

    val item = captures.getOrNull(pager.currentPage)
    if (item == null) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("media-detail-screen")) {
            EmptyState("Capture not found", "It may have been deleted.", Modifier.align(Alignment.Center), action = { GeoButton("Back to Photos", back) })
        }
        return
    }
    val place = describePlace(item)

    fun lookup() {
        val f = item.fix ?: return
        lookingUp = true
        scope.launch {
            val r = app.location.resolve(f.latitude, f.longitude, f.accuracy)
            lookingUp = false
            if (r != null) { app.captures.update(item.id) { it.copy(place = r) }; app.saver.restamp(item.id) }
            else message = "No address found. Check your connection and try again."
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).testTag("media-detail-screen")) {
        HorizontalPager(pager, key = { captures.getOrNull(it)?.id ?: it }, beyondViewportPageCount = 1) { page ->
            val x = captures.getOrNull(page) ?: return@HorizontalPager
            val current = page == pager.currentPage
            if (x.kind == MediaKind.Video) {
                val f = CaptureRepository.fileOf(if (showStamped) x.stampedUri ?: x.uri else x.uri)
                if (f != null && current) VideoPlayer(f, active = current, trimming = trimming, onTrim = { s, e ->
                    trimming = true
                    scope.launch {
                        val newId = CaptureSaver.newCaptureId()
                        val out = app.saver.newFile(newId, MediaKind.Video)
                        val src = CaptureRepository.fileOf(x.uri)
                        val ok = src != null && trimVideo(context, src, out, s, e)
                        trimming = false
                        if (ok) {
                            app.captures.add(x.copy(id = newId, uri = "file://${out.absolutePath}", stampedUri = null, thumbUri = null, durationMs = e - s, albumAssetId = null, pendingStamp = true))
                            app.saver.restamp(newId)
                            message = "Trimmed copy saved"
                        } else message = "Couldn't trim this video."
                    }
                })
            } else {
                ZoomableImage(CaptureRepository.fileOf(if (showStamped) x.stampedUri ?: x.uri else x.uri), describePlace(x).primary) { chrome = !chrome }
            }
        }

        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.md, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Box(Modifier.size(46.dp).springPress(onClick = back, scaleTo = 0.9f, label = "Back").clip(RoundedCornerShape(16.dp)).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(16.dp)).testTag("media-back"), contentAlignment = Alignment.Center) {
                    GeoIconView(Icons.back, 22.dp, Color.White)
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Change place") { placeOpen = true }.padding(vertical = 2.dp).testTag("media-title"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(place.primary, style = Geo.t.heading.copy(fontFamily = Sora, fontSize = 16.sp, letterSpacing = (-0.2).sp, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatCaptureTime(item.capturedAt, item.tzOffsetMinutes), style = Geo.t.caption.copy(fontSize = 12.sp, color = Color(0xB8FFFFFF)), maxLines = 1)
                    Text("Wrong place? Tap to change", style = Geo.t.caption.copy(fontSize = 11.sp, color = Color(0xFFF5C451)), maxLines = 1)
                }
                if (item.stampedUri != null || item.kind == MediaKind.Photo) {
                    Box(
                        Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(50)).background(if (showStamped) Color(0xFFF5C451) else Color(0x59000000))
                            .border(1.dp, if (showStamped) Color(0xFFF5C451) else Color(0x66FFFFFF), RoundedCornerShape(50))
                            .clickable(role = Role.Switch) { showStamped = !showStamped }.padding(horizontal = Space.md)
                            .testTag("media-view-toggle").semantics { contentDescription = "Show stamp"; stateDescription = if (showStamped) "On" else "Off" },
                        contentAlignment = Alignment.Center,
                    ) { Text("Stamp", style = Geo.t.label.copy(fontSize = 12.sp, color = if (showStamped) Color(0xFF0C0C0E) else Color.White)) }
                } else Box(Modifier.width(48.dp))
            }
        }

        if (item.pendingStamp) {
            Row(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) { Text(if (item.kind == MediaKind.Video) "Adding the geotag to the video…" else "Finishing the stamp…", style = Geo.t.caption.copy(color = Color.White)) }
        }

        AnimatedVisibility(
            chrome && !(item.kind == MediaKind.Video && trimming),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Row(
                Modifier.navigationBarsPadding().padding(horizontal = Space.lg).padding(bottom = Space.md).fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp)).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(28.dp)).padding(vertical = 6.dp),
            ) {
                Action(Icons.share, "Share", "media-share") {
                    if (place.kind == PlaceKind.Hidden) confirmOriginal = true
                    else Share.captures(context, listOf(item), stamped = showStamped)
                }
                Action(Icons.pin, "Place", "media-place") { placeOpen = true }
                Action(Icons.map, "Details", "media-info") { infoOpen = true }
                Action(Icons.trash, "Delete", "media-delete") { confirmDelete = true }
            }
        }

        message?.let {
            Text(it, style = Geo.t.caption.copy(color = Color.White), modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp).clip(RoundedCornerShape(50)).background(Color(0xCC000000)).padding(horizontal = 14.dp, vertical = 8.dp))
        }
        if (CaptureRepository.fileOf(item.uri)?.exists() == false) {
            Text("The file for this capture is missing from device storage.", style = Geo.t.caption.copy(color = Color.White), modifier = Modifier.statusBarsPadding().padding(top = 70.dp, start = Space.lg, end = Space.lg).fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(Color(0xE6B3261E)).padding(Space.md))
        }
    }

    if (infoOpen) DetailsSheet(
        item = item,
        lookingUp = lookingUp,
        onClose = { infoOpen = false },
        onChangePlace = { infoOpen = false; placeOpen = true },
        onLookup = ::lookup,
        onShareOriginal = { if (place.kind == PlaceKind.Hidden) confirmOriginal = true else Share.captures(context, listOf(item), stamped = false) },
    )
    if (placeOpen) PlaceEditorSheet(
        capture = item,
        lookingUp = lookingUp,
        onClose = { placeOpen = false },
        onApply = { o -> app.captures.update(item.id) { it.copy(override = o) }; app.saver.restamp(item.id); placeOpen = false },
        onLookup = ::lookup,
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete?", style = Geo.t.title) },
        text = { Text(if (item.albumAssetId != null) "Removes it from GeoSnap. The copy in your phone's GeoSnap album is kept." else "Permanently removes it from GeoSnap.", style = Geo.t.body) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                val last = captures.size <= 1
                app.captures.delete(setOf(item.id))
                if (last) back()
            }) { Text("Delete", color = Geo.c.danger) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Geo.c.text) } },
        containerColor = Geo.c.surface,
    )
    if (confirmOriginal) AlertDialog(
        onDismissRequest = { confirmOriginal = false },
        title = { Text("Share original file?", style = Geo.t.title) },
        text = { Text("The original may contain embedded GPS data. For a location-free photo, select it in Photos and create a photo layout with place and notes turned off.", style = Geo.t.body) },
        confirmButton = { TextButton(onClick = { confirmOriginal = false; Share.captures(context, listOf(item), stamped = false) }) { Text("Share anyway", color = Geo.c.text) } },
        dismissButton = { TextButton(onClick = { confirmOriginal = false }) { Text("Cancel", color = Geo.c.text) } },
        containerColor = Geo.c.surface,
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Action(icon: GeoIcon, label: String, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).heightIn(min = 52.dp).springPress(onClick = onClick, scaleTo = 0.92f, label = label).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        GeoIconView(icon, 21.dp, Color.White)
        Text(label, style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
    }
}

/** Pinch to zoom, double-tap to zoom in/out, pan while zoomed; single tap toggles the chrome. */
@Composable
private fun ZoomableImage(file: java.io.File?, description: String, onTap: () -> Unit) {
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(file) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f })
            }
            .pointerInput(file) {
                // Only claim the gesture for pinches, or for panning while zoomed in. A one-finger swipe
                // at normal size is left unconsumed so the pager can move to the next photo.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.count { it.pressed }
                        if (pressed == 0) break
                        val zoom = ev.calculateZoom()
                        val pan = ev.calculatePan()
                        if (pressed >= 2 || scale > 1.01f) {
                            val next = (scale * zoom).coerceIn(1f, 6f)
                            scale = next
                            // Keep the image covering the screen edge while panning.
                            val maxX = size.width * (next - 1f) / 2f
                            val maxY = size.height * (next - 1f) / 2f
                            offset = if (next <= 1.01f) Offset.Zero else Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                            // At the edge of a zoomed photo, let a horizontal swipe through to the pager.
                            val atEdge = pressed == 1 && ((pan.x > 0 && offset.x >= maxX) || (pan.x < 0 && offset.x <= -maxX))
                            if (!atEdge) ev.changes.forEach { it.consume() }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) AsyncImage(
            file, "Photo at $description", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
        )
    }
}

private fun sourceLabel(s: PlaceSource) = when (s) { PlaceSource.Google -> "Google"; PlaceSource.Nominatim -> "OpenStreetMap"; PlaceSource.Device -> "Device geocoder" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsSheet(item: Capture, lookingUp: Boolean, onClose: () -> Unit, onChangePlace: () -> Unit, onLookup: () -> Unit, onShareOriginal: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val place = describePlace(item)
    var note by remember(item.id) { mutableStateOf(item.note) }
    var mapReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(380); mapReady = true }
    val saveNote = { if (note.trim() != item.note) app.captures.update(item.id) { it.copy(note = note.trim()) } }

    GeoSheet("Details", onClose = { saveNote(); onClose() }, testTag = "media-info-sheet") {
        val fix = item.fix
        if (fix != null && place.locationVisible) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.testTag("media-location-card")) {
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(Radius.lg)).background(Color(0x1F7F7F7F))) {
                    if (mapReady) GeoMap(listOf(MapPin(item.id, fix.latitude, fix.longitude)), Modifier.fillMaxSize().testTag("media-map"), style = p.mapStyle, accuracyMeters = fix.accuracy)
                }
                Text(place.primary, style = Geo.t.label)
                Text(describeFix(fix, item.fixStatus, item.fixAgeMs, p.units) + if (item.placeConfirmedAt != null) " · Confirmed by you" else "", style = Geo.t.caption)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    GeoButton(if (item.placeConfirmedAt != null) "Confirmed" else "Looks right", {
                        app.captures.update(item.id) { it.copy(placeConfirmedAt = if (it.placeConfirmedAt != null) null else Instant.now().toString()) }
                    }, icon = Icons.check, compact = true, variant = if (item.placeConfirmedAt != null) ButtonVariant.Tonal else ButtonVariant.Filled, testTag = "media-confirm-place")
                    GeoButton("Change place", onChangePlace, icon = Icons.edit, compact = true, variant = ButtonVariant.Outlined, testTag = "media-change-place")
                    GeoButton("Open in Maps", { Share.openUrl(context, GeoMath.mapsUrl(fix.latitude, fix.longitude)) }, icon = Icons.external, compact = true, variant = ButtonVariant.Text, testTag = "media-open-maps")
                }
            }
        } else if (place.kind == PlaceKind.Hidden) Banner("Location is hidden for this capture, so no map is shown.", BannerTone.Info)
        else if (fix == null) Banner("No GPS location was recorded for this capture. Use Change place to name it.", BannerTone.Info)

        Section {
            ListRow(place.primary, listOfNotNull(if (place.kind == PlaceKind.Edited) "Edited by you" else null, place.secondary.ifEmpty { null }).joinToString(" · ").ifEmpty { null },
                icon = when (place.kind) { PlaceKind.Hidden -> Icons.eyeOff; PlaceKind.None -> Icons.pinOff; else -> Icons.pin }, onClick = onChangePlace)
            if (fix != null) ListRow("Measured location", "${GeoMath.formatLatLng(fix.latitude, fix.longitude)}\n${describeFix(fix, item.fixStatus, item.fixAgeMs, p.units)}", icon = Icons.globe)
            val pl = item.place
            if (pl != null && place.kind != PlaceKind.Hidden) ListRow("Address source", "${sourceLabel(pl.source)} · ${formatCaptureTime(pl.resolvedAt, null)}", icon = Icons.info, last = true)
            else if (fix != null) ListRow(if (lookingUp) "Looking up…" else "Look up address", icon = Icons.refresh, onClick = if (lookingUp) null else onLookup, last = true)
        }
        GeoTextField(note, { if (it.length <= 500) note = it }, label = "Note", placeholder = "Add a note", multiline = true, testTag = "media-note")
        Text("Category", style = Geo.t.overline)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Category.entries.forEach { cat ->
                GeoChip(cat.label, selected = item.category == cat.key, onClick = { app.captures.update(item.id) { it.copy(category = if (it.category == cat.key) null else cat.key) } }, testTag = "category-${cat.key}")
            }
        }
        Section("File") {
            ListRow("Captured", formatCaptureTime(item.capturedAt, item.tzOffsetMinutes))
            if (item.width != null && item.height != null) ListRow("Resolution", "${item.width} × ${item.height} · ${"%.1f".format(item.width * item.height / 1e6)} MP")
            ListRow("In phone album", if (item.albumAssetId != null) "Yes · GeoSnap album" else "No", last = true)
        }
        if (item.stampedUri != null) GeoButton("Share original (no stamp)", onShareOriginal, variant = ButtonVariant.Outlined, icon = Icons.share, modifier = Modifier.fillMaxWidth(), testTag = "media-share-original")
    }
}

@Composable
private fun PlaceEditorSheet(capture: Capture, lookingUp: Boolean, onClose: () -> Unit, onApply: (PlaceOverride?) -> Unit, onLookup: () -> Unit) {
    val p by LocalApp.current.prefs.prefs.collectAsStateWithLifecycle()
    var name by remember(capture.id) { mutableStateOf(if (capture.override?.kind == PlaceOverride.CUSTOM) capture.override.label.orEmpty() else capture.place?.label.orEmpty()) }
    val current = describePlace(capture).kind
    val now = { Instant.now().toString() }
    val fix = capture.fix
    GeoSheet("Place", onClose, testTag = "place-editor") {
        if (fix != null) {
            val acc = GeoMath.formatAccuracy(fix.accuracy, p.units)
            Text("Measured: ${GeoMath.formatLatLng(fix.latitude, fix.longitude)}${acc?.let { "  $it" } ?: ""}${if (capture.fixStatus == com.geosnap.app.core.model.FixStatus.Stale) "  (stale fix)" else ""}", style = Geo.t.meta)
        } else Text("No GPS fix was recorded for this capture. You can still name the place.", style = Geo.t.caption)
        val pl = capture.place
        if (pl != null) Option(Icons.pin, pl.label, "Suggested · ${pl.address}", current == PlaceKind.Matched || current == PlaceKind.Near, "place-option-suggested") { onApply(null) }
        else if (fix != null) GeoButton(if (lookingUp) "Looking up…" else "Look up address", onLookup, icon = Icons.refresh, variant = ButtonVariant.Tonal, loading = lookingUp, modifier = Modifier.fillMaxWidth(), testTag = "place-lookup")
        // Real venues around the shutter point, nearest first: one tap names the photo after the right place.
        val app = LocalApp.current
        var venues by remember(capture.id) { mutableStateOf<List<com.geosnap.app.core.geo.Venue>>(emptyList()) }
        LaunchedEffect(capture.id) { if (fix != null) venues = app.location.nearbyVenues(fix.latitude, fix.longitude, fix.accuracy).take(6) }
        if (venues.isNotEmpty()) {
            Text("Places nearby", style = Geo.t.label, modifier = Modifier.padding(top = Space.sm))
            venues.forEach { v ->
                val chosen = capture.override?.kind == PlaceOverride.CUSTOM && capture.override.label == v.name
                Option(Icons.pin, v.name, "${v.distanceM.roundToInt()} m away${v.address?.let { " · $it" } ?: ""}", chosen, "place-venue-${v.name.hashCode()}") {
                    onApply(PlaceOverride(PlaceOverride.CUSTOM, v.name, now()))
                }
            }
        }
        if (fix != null) Option(Icons.globe, "Coordinates only", GeoMath.formatLatLng(fix.latitude, fix.longitude), current == PlaceKind.Coordinates, "place-option-coordinates") { onApply(PlaceOverride(PlaceOverride.COORDINATES, null, now())) }
        Option(Icons.eyeOff, "Hide location", "Not shown on the stamp, map, or exports", current == PlaceKind.Hidden, "place-option-hidden") { onApply(PlaceOverride(PlaceOverride.HIDDEN, null, now())) }
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.padding(top = Space.sm)) {
            GeoTextField(name, { if (it.length <= 80) name = it }, label = "Name this place", placeholder = "e.g. Site B, north gate", testTag = "place-custom-input")
            GeoButton("Use this name", { onApply(PlaceOverride(PlaceOverride.CUSTOM, name.trim(), now())) }, icon = Icons.check, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), testTag = "place-custom-save")
        }
    }
}

@Composable
private fun Option(icon: GeoIcon, title: String, subtitle: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(Radius.lg)).background(if (selected) c.primaryContainer else c.surface)
            .border(1.5.dp, if (selected) c.primary else c.surface, RoundedCornerShape(Radius.lg)).clickable(role = Role.RadioButton, onClick = onClick).padding(Space.lg)
            .testTag(tag).semantics { contentDescription = "$title. $subtitle"; stateDescription = if (selected) "Selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        GeoIconView(icon, 20.dp, if (selected) c.primary else c.textMuted)
        Column(Modifier.weight(1f)) {
            Text(title, style = Geo.t.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = Geo.t.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected) GeoIconView(Icons.checkCircle, 20.dp, c.primary, filled = true)
    }
}
