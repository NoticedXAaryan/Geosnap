package com.geosnap.app.feature.viewer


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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import com.geosnap.app.core.design.Motion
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
    val all by app.captures.captures.collectAsStateWithLifecycle()
    // Swipe through the list this was opened from (an album, a search), not the whole library.
    val order = remember { app.viewerScope?.takeIf { id in it } }
    val captures = remember(all, order) { if (order == null) all else { val byId = all.associateBy { it.id }; order.mapNotNull { byId[it] } } }
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val start = remember { captures.indexOfFirst { it.id == id }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = start) { captures.size }
    var chrome by remember { mutableStateOf(true) }
    var pulled by remember { mutableFloatStateOf(0f) }
    var showStamped by remember { mutableStateOf(true) }
    var infoOpen by remember { mutableStateOf(false) }
    var placeOpen by remember { mutableStateOf(false) }
    var confirmOriginal by remember { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf(false) }
    var trimming by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val back: () -> Unit = { if (!nav.popBackStack()) nav.navigate(Routes.HOME) }
    LaunchedEffect(message) { if (message != null) { delay(3000); message = null } }

    // After swiping to another photo there's no tile to shrink back into.
    LaunchedEffect(pager.currentPage) { if (pager.currentPage != start) app.viewerOrigin = androidx.compose.ui.graphics.TransformOrigin.Center }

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
                            app.captures.add(x.copy(id = newId, uri = "file://${out.absolutePath}", stampedUri = null, thumbUri = null, durationMs = e - s, albumAssetId = null, albumStamped = null, restored = false, pendingStamp = true))
                            app.saver.restamp(newId)
                            message = "Trimmed copy saved"
                        } else message = "Couldn't trim this video."
                    }
                })
            } else {
                ZoomableImage(CaptureRepository.fileOf(if (showStamped) x.stampedUri ?: x.uri else x.uri), describePlace(x).primary, onPull = { pulled = it }, onDismiss = back) { chrome = !chrome }
            }
        }

        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
        }
        AnimatedVisibility(chrome && pulled == 0f, enter = fadeIn(), exit = fadeOut()) {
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
                    // The arrow says the place can be changed; tapping opens the list of places nearby.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(place.primary, style = Geo.t.heading.copy(fontFamily = Sora, fontSize = 16.sp, letterSpacing = (-0.2).sp, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        GeoIconView(Icons.chevronDown, 14.dp, Color(0xB8FFFFFF))
                    }
                    Text(formatCaptureTime(item.capturedAt, item.tzOffsetMinutes), style = Geo.t.caption.copy(fontSize = 12.sp, color = Color(0xB8FFFFFF)), maxLines = 1)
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
            chrome && pulled == 0f && !(item.kind == MediaKind.Video && trimming),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            com.geosnap.app.core.design.BarText(1f) { Row(
                Modifier.navigationBarsPadding().padding(horizontal = Space.lg).padding(bottom = Space.md).widthIn(max = 480.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp)).background(CameraColors.glass).border(0.5.dp, CameraColors.glassBorder, RoundedCornerShape(28.dp)).padding(vertical = 6.dp),
            ) {
                Action(Icons.share, "Share", "media-share") {
                    if (Share.mayLeakLocation(item, showStamped)) confirmOriginal = true
                    else Share.captures(context, listOf(item), stamped = showStamped)
                }
                Action(if (item.favorite) Icons.heartFilled else Icons.heart, "Favourite", "media-favorite", filled = item.favorite) { app.captures.update(item.id) { it.copy(favorite = !it.favorite) } }
                Action(Icons.pin, "Place", "media-place") { placeOpen = true }
                Action(Icons.map, "Details", "media-info") { infoOpen = true }
                Action(Icons.trash, "Delete", "media-delete") {
                    val last = captures.size <= 1
                    app.delete(setOf(item.id))
                    if (last) back()
                }
            } }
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
private fun androidx.compose.foundation.layout.RowScope.Action(icon: GeoIcon, label: String, tag: String, filled: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).heightIn(min = 52.dp).springPress(onClick = onClick, scaleTo = 0.92f, label = label).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        GeoIconView(icon, 21.dp, if (filled) CameraColors.selected else Color.White, filled = filled)
        Text(label, style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White), maxLines = 1)
    }
}

/**
 * Pinch to zoom, double-tap to zoom into that spot, pan while zoomed; a single tap toggles the chrome and
 * dragging down puts the photo away. The drag is reported through [onPull] (0..1) so the screen can dim with it.
 */
@Composable
private fun ZoomableImage(file: java.io.File?, description: String, onPull: (Float) -> Unit, onDismiss: () -> Unit, onTap: () -> Unit) {
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(Offset.Zero) }
    var pull by remember(file) { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val dismiss by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    val report by androidx.compose.runtime.rememberUpdatedState(onPull)
    Box(
        Modifier.fillMaxSize()
            .pointerInput(file) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { at ->
                    val fromScale = scale; val fromOffset = offset
                    val toScale = if (fromScale > 1.01f) 1f else 2.5f
                    // Keep the tapped spot under the finger.
                    val toOffset = if (toScale == 1f) Offset.Zero else Offset((size.width / 2f - at.x) * (toScale - 1f), (size.height / 2f - at.y) * (toScale - 1f))
                    scope.launch {
                        androidx.compose.animation.core.animate(0f, 1f, animationSpec = Motion.sheet()) { k, _ ->
                            scale = fromScale + (toScale - fromScale) * k
                            offset = androidx.compose.ui.geometry.lerp(fromOffset, toOffset, k)
                        }
                    }
                })
            }
            .pointerInput(file) {
                // Only claim the gesture for pinches, panning while zoomed in, or a drag that starts out downwards.
                // A sideways swipe at normal size is left unconsumed so the pager can move to the next photo.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = Offset.Zero
                    var pulling = false
                    var decided = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.count { it.pressed }
                        if (pressed == 0) break
                        val zoom = ev.calculateZoom()
                        val pan = ev.calculatePan()
                        if (pressed >= 2 || scale > 1.01f) {
                            decided = true
                            if (pulling) { pulling = false; pull = Offset.Zero; report(0f) }
                            val next = (scale * zoom).coerceIn(1f, 6f)
                            scale = next
                            // Keep the image covering the screen edge while panning.
                            val maxX = size.width * (next - 1f) / 2f
                            val maxY = size.height * (next - 1f) / 2f
                            offset = if (next <= 1.01f) Offset.Zero else Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                            // At the edge of a zoomed photo, let a horizontal swipe through to the pager.
                            val atEdge = pressed == 1 && ((pan.x > 0 && offset.x >= maxX) || (pan.x < 0 && offset.x <= -maxX))
                            if (!atEdge) ev.changes.forEach { it.consume() }
                        } else {
                            moved += pan
                            if (!decided && moved.getDistance() > viewConfiguration.touchSlop) {
                                decided = true
                                pulling = moved.y > 0 && moved.y > kotlin.math.abs(moved.x) * 1.5f
                            }
                            if (pulling) {
                                pull = moved.copy(y = moved.y.coerceAtLeast(0f))
                                report((pull.y / (size.height * 0.4f)).coerceIn(0f, 1f))
                                ev.changes.forEach { it.consume() }
                            }
                        }
                    }
                    if (pulling) {
                        if (pull.y > size.height * 0.14f) dismiss()
                        else {
                            val from = pull
                            scope.launch {
                                androidx.compose.animation.core.animate(1f, 0f, animationSpec = Motion.snappy()) { k, _ -> pull = from * k; report((pull.y / (size.height * 0.4f)).coerceIn(0f, 1f)) }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) AsyncImage(
            file, "Photo at $description", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val k = scale * (1f - 0.35f * (pull.y / size.height).coerceIn(0f, 1f))
                scaleX = k; scaleY = k; translationX = offset.x + pull.x; translationY = offset.y + pull.y
            },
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
    var choosingTrip by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(380); mapReady = true }
    val saveNote = { if (note.trim() != item.note) app.captures.update(item.id) { it.copy(note = note.trim()) } }

    GeoSheet("Details", onClose = { saveNote(); onClose() }, testTag = "media-info-sheet") {
        val fix = item.fix
        if (fix != null && place.locationVisible) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.testTag("media-location-card")) {
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(Radius.lg)).background(Color(0x1F7F7F7F))) {
                    if (mapReady) GeoMap(listOf(MapPin(item.id, fix.latitude, fix.longitude)), Modifier.fillMaxSize().testTag("media-map"), style = p.mapStyle, accuracyMeters = fix.accuracy)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    val confirmed = item.placeConfirmedAt != null
                    GeoButton(if (confirmed) "Confirmed" else "Looks right", {
                        app.captures.update(item.id) { it.copy(placeConfirmedAt = if (it.placeConfirmedAt != null) null else Instant.now().toString()) }
                    }, Modifier.weight(1f), icon = if (confirmed) Icons.checkCircle else Icons.check, compact = true, variant = if (confirmed) ButtonVariant.Highlight else ButtonVariant.Tonal, testTag = "media-confirm-place")
                    GeoButton("Open in Maps", { Share.openUrl(context, GeoMath.mapsUrl(fix.latitude, fix.longitude)) }, Modifier.weight(1f), icon = Icons.external, compact = true, variant = ButtonVariant.Tonal, testTag = "media-open-maps")
                }
            }
        } else if (place.kind == PlaceKind.Hidden) Banner("Location is hidden for this capture, so no map is shown.", BannerTone.Info)
        else if (fix == null) Banner("No GPS location was recorded for this capture. Use Change place to name it.", BannerTone.Info)

        Section {
            ListRow(place.primary, listOfNotNull(if (place.kind == PlaceKind.Edited) "Edited by you" else null, place.secondary.ifEmpty { null }).joinToString(" · ").ifEmpty { null },
                icon = when (place.kind) { PlaceKind.Hidden -> Icons.eyeOff; PlaceKind.None -> Icons.pinOff; else -> Icons.pin }, onClick = onChangePlace, testTag = "media-change-place", right = { Text("Change", style = Geo.t.label.copy(fontSize = 13.sp, color = Geo.c.highlight)) })
            val pl = item.place
            val source = if (pl != null && place.kind != PlaceKind.Hidden) "Address from ${sourceLabel(pl.source)}" else null
            if (fix != null) ListRow(GeoMath.formatLatLng(fix.latitude, fix.longitude), listOfNotNull(describeFix(fix, item.fixStatus, item.fixAgeMs, p.units), source).joinToString("\n"), icon = Icons.globe, last = source != null, right = { Text("Copy", style = Geo.t.label.copy(fontSize = 13.sp, color = Geo.c.highlight)) }, onClick = {
                (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Coordinates", java.lang.String.format(java.util.Locale.US, "%.6f, %.6f", fix.latitude, fix.longitude)))
                if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Coordinates copied", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (source == null && fix != null) ListRow(if (lookingUp) "Looking up…" else "Look up address", icon = Icons.refresh, onClick = if (lookingUp) null else onLookup, last = true)
        }
        GeoTextField(note, { if (it.length <= 500) note = it }, label = "Note", placeholder = "Add a note", multiline = true, testTag = "media-note")
        Text("Category", style = Geo.t.overline)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Category.entries.forEach { cat ->
                GeoChip(cat.label, selected = item.category == cat.key, onClick = { app.captures.update(item.id) { it.copy(category = if (it.category == cat.key) null else cat.key) } }, testTag = "category-${cat.key}")
            }
        }
        Spacer(Modifier.height(Space.xs))
        Section("Trip") {
            ListRow(p.trips.find { it.id == item.tripId }?.title ?: "Not in a trip", icon = Icons.folder, onClick = { choosingTrip = true }, last = true, testTag = "media-trip")
        }
        if (choosingTrip) com.geosnap.app.feature.settings.TripPicker(p.trips, item.tripId, "Move to trip", { choosingTrip = false }) { trip ->
            if (trip != null) app.prefs.update { it.copy(trips = (it.trips + trip).distinctBy { t -> t.id }) }
            app.captures.fileUnder(setOf(item.id), trip?.id)
            choosingTrip = false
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
    val now = { Instant.now().toString() }
    val fix = capture.fix
    val o = capture.override
    val selected = when (o?.kind) {
        PlaceOverride.VENUE -> com.geosnap.app.feature.place.PickerSelected.Venue
        PlaceOverride.STREET -> com.geosnap.app.feature.place.PickerSelected.Street
        PlaceOverride.COORDINATES -> com.geosnap.app.feature.place.PickerSelected.Coordinates
        PlaceOverride.HIDDEN -> com.geosnap.app.feature.place.PickerSelected.Hidden
        PlaceOverride.CUSTOM -> com.geosnap.app.feature.place.PickerSelected.Custom
        else -> com.geosnap.app.feature.place.PickerSelected.Automatic
    }
    GeoSheet("Where was this?", onClose, testTag = "place-editor") {
        if (fix == null) {
            Text("No GPS fix was recorded for this photo, so no place can be confirmed. You can add your own label or hide the location.", style = Geo.t.caption)
            var name by remember(capture.id) { mutableStateOf(if (o?.kind == PlaceOverride.CUSTOM) o.label.orEmpty() else "") }
            GeoTextField(name, { if (it.length <= 60) name = it }, label = "Your label", placeholder = "e.g. Site B, north gate", testTag = "place-custom-input")
            GeoButton("Use my label", { onApply(PlaceOverride(PlaceOverride.CUSTOM, name.trim(), now())) }, icon = Icons.check, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), testTag = "place-custom-save")
            Option(Icons.eyeOff, "Hide location", "Not shown on the stamp, map or exports", o?.kind == PlaceOverride.HIDDEN, "place-option-hidden") { onApply(PlaceOverride(PlaceOverride.HIDDEN, null, now())) }
            return@GeoSheet
        }
        if (capture.place == null) GeoButton(if (lookingUp) "Looking up…" else "Look up the address", onLookup, icon = Icons.refresh, variant = ButtonVariant.Tonal, loading = lookingUp, modifier = Modifier.fillMaxWidth(), testTag = "place-lookup")
        com.geosnap.app.feature.place.PlacePicker(
            latitude = fix.latitude, longitude = fix.longitude, accuracyM = fix.accuracy,
            base = capture.place, selected = selected, selectedVenue = o?.place?.venue,
            live = false, allowHideAndCoordinates = true,
            currentLabel = if (o?.kind == PlaceOverride.CUSTOM) o.label else null,
        ) { choice ->
            when (choice) {
                is com.geosnap.app.feature.place.PlaceChoice.AtVenue -> onApply(PlaceOverride(PlaceOverride.VENUE, choice.place.label, now(), choice.place))
                is com.geosnap.app.feature.place.PlaceChoice.Street -> onApply(PlaceOverride(PlaceOverride.STREET, choice.place.label, now(), choice.place))
                com.geosnap.app.feature.place.PlaceChoice.Automatic -> onApply(null)
                com.geosnap.app.feature.place.PlaceChoice.CoordinatesOnly -> onApply(PlaceOverride(PlaceOverride.COORDINATES, null, now()))
                com.geosnap.app.feature.place.PlaceChoice.Hidden -> onApply(PlaceOverride(PlaceOverride.HIDDEN, null, now()))
                is com.geosnap.app.feature.place.PlaceChoice.OwnLabel -> onApply(PlaceOverride(PlaceOverride.CUSTOM, choice.label, now()))
            }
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
