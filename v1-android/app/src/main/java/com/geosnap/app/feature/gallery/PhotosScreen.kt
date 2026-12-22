package com.geosnap.app.feature.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.R
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoChip
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.IconButtonVariant
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.TabBarSpace
import com.geosnap.app.core.design.raised
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.GeoExport
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.MediaKind
import java.time.Duration
import java.time.Instant
import kotlin.random.Random
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import android.widget.Toast

private val GAP = 4.dp
private val SIDE = 12.dp

private sealed interface FilterKey {
    val key: String
    data object All : FilterKey { override val key = "all" }
    data object Favorites : FilterKey { override val key = "favorites" }
    data class Kind(val kind: MediaKind) : FilterKey { override val key = kind.name.lowercase() }
    data class Cat(val cat: Category) : FilterKey { override val key = cat.key }
}

/** Photos home: distinctive title, glass actions, day groups of rounded portrait tiles. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotosScreen(nav: NavHostController, dayFilter: String?, placeFilter: String?, tripArg: String? = null, onSelecting: (Boolean) -> Unit = {}) {
    val app = LocalApp.current
    val context = LocalContext.current
    val c = Geo.c
    val t = Geo.t
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val loaded by app.captures.loaded.collectAsStateWithLifecycle()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val feedback = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var filterKey by remember { mutableStateOf<FilterKey>(FilterKey.All) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var selectMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var exportItems by remember { mutableStateOf(emptyList<Capture>()) }
    var exporting by remember { mutableStateOf(false) }
    var layoutItems by remember { mutableStateOf(emptyList<Capture>()) }
    var filing by remember { mutableStateOf(false) }
    var tripChoice by rememberSaveable(tripArg) { mutableStateOf(tripArg) }
    val tripTitles = remember(prefs.trips) { prefs.trips.associate { it.id to it.title } }
    // A trip that was just deleted can't stay selected.
    val tripFilter = tripChoice?.takeIf { it.isEmpty() || it in tripTitles }
    var confirmShare by remember { mutableStateOf(false) }
    val saveFailed by app.captures.saveFailed.collectAsStateWithLifecycle()
    var day by remember(dayFilter) { mutableStateOf(dayFilter) }
    var place by remember(placeFilter) { mutableStateOf(placeFilter) }
    val selecting = selectMode || selected.isNotEmpty()
    val gridState = rememberLazyGridState()

    val filter = remember(filterKey, query, day, place, tripFilter) {
        Captures.Filter(
            query = query, day = day, place = place, trip = tripFilter, favorites = filterKey == FilterKey.Favorites,
            kind = (filterKey as? FilterKey.Kind)?.kind,
            category = (filterKey as? FilterKey.Cat)?.let { Captures.CategoryFilter.Only(it.cat) } ?: Captures.CategoryFilter.All,
        )
    }
    val visible = remember(captures, filter, tripTitles) { Captures.filter(captures, filter, tripTitles) }
    val sections = remember(visible) { Captures.groupByDay(visible) }
    val counts = remember(captures) {
        val m = mutableMapOf("all" to captures.size, "photo" to 0, "video" to 0, "favorites" to captures.count { it.favorite })
        for (x in captures) {
            m[x.kind.name.lowercase()] = (m[x.kind.name.lowercase()] ?: 0) + 1
            x.category?.let { m[it] = (m[it] ?: 0) + 1 }
        }
        m
    }
    // A filter that would show nothing, or exactly what's already there, isn't offered.
    val filters = remember(counts) {
        (listOf<Pair<FilterKey, String>>(FilterKey.All to "All", FilterKey.Favorites to "Favourites", FilterKey.Kind(MediaKind.Photo) to "Photos", FilterKey.Kind(MediaKind.Video) to "Videos") +
            Category.entries.map { FilterKey.Cat(it) to it.label }).filter { (k, _) -> k is FilterKey.All || (counts[k.key] ?: 0).let { it > 0 && (it < captures.size || k == FilterKey.Favorites) } }
    }
    // Low-key support card: rarely, and never again for a month after it's dismissed.
    val showSupport = remember(captures.size >= 6) {
        val last = prefs.supportCardDismissedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        Share.supportAvailable && captures.size >= 6 && (last == null || Duration.between(last, Instant.now()).toDays() >= 30) && Random.nextInt(5) == 0
    }
    var supportVisible by remember(showSupport) { mutableStateOf(showSupport) }

    androidx.compose.runtime.LaunchedEffect(supportVisible, selecting) {
        if (supportVisible && !selecting) app.prefs.update { it.copy(supportCardDismissedAt = Instant.now().toString()) }
    }

    fun clearFilters() { query = ""; searchOpen = false; filterKey = FilterKey.All; day = null; place = null; tripChoice = null }
    fun endSelection() { selected = emptySet(); selectMode = false }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
    val chosen = remember(captures, selected) { captures.filter { it.id in selected } }
    val canLayout = chosen.size in 1..6 && chosen.all { it.kind == MediaKind.Photo }

    androidx.compose.runtime.LaunchedEffect(selecting) { onSelecting(selecting) }
    // Back undoes what's on screen (selection, then search, then filters) before it leaves the app.
    val filtered = searchOpen || query.isNotEmpty() || filterKey != FilterKey.All || day != null || place != null || tripFilter != null
    androidx.activity.compose.BackHandler(enabled = selecting || filtered) {
        when {
            selecting -> endSelection()
            searchOpen || query.isNotEmpty() -> { query = ""; searchOpen = false }
            else -> clearFilters()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).testTag("gallery-screen")) {
        // Phones: each day fills its rows edge to edge (six cells wide). Compact, or a wide screen: a plain even grid.
        val wide = maxWidth >= 600.dp
        val mosaic = !prefs.compactGrid && !wide
        val columns = when { mosaic -> 6; wide -> if (prefs.compactGrid) 8 else 5; else -> 5 }
        val statusTop = WindowInsets.statusBars
        val headerH = 86.dp

        when {
            !loaded -> SkeletonGrid(if (mosaic) 3 else columns)
            captures.isEmpty() -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Header(selecting = false, selectedCount = 0, hasCaptures = false, searchOpen = false, onSearch = {}, onCalendar = { nav.navigate(Routes.CALENDAR) }, onSettings = { nav.navigate(Routes.SETTINGS) }, onEndSelect = {}, onSelectAll = {}, allSelected = false, onExport = {}, onDelete = {}, busy = false)
                com.geosnap.app.feature.home.UpdateCard(Modifier.padding(horizontal = SIDE))
                EmptyState(
                    title = "Your photos will show up here",
                    body = "Every capture keeps where and when it was taken. Take your first one.",
                    modifier = Modifier.weight(1f).padding(bottom = TabBarSpace).testTag("gallery-empty"),
                    image = { Image(painterResource(R.drawable.ill_gallery_empty), "Envelope with a photo and a map pin", Modifier.size(210.dp)) },
                    action = { GeoButton("Open camera", { nav.navigate(Routes.CAMERA) }, icon = Icons.camera, arrow = true, testTag = "gallery-open-camera") },
                )
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize().pinchDensity { compact ->
                    if (compact != app.prefs.prefs.value.compactGrid) {
                        feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        app.prefs.update { it.copy(compactGrid = compact) }
                    }
                },
                contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = TabBarSpace),
                horizontalArrangement = Arrangement.spacedBy(GAP),
                verticalArrangement = Arrangement.spacedBy(GAP),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "top") {
                    Column(Modifier.statusBarsPadding().padding(top = headerH)) {}
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "controls") {
                    Column(Modifier.padding(horizontal = 0.dp).padding(bottom = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        if (!selecting) com.geosnap.app.feature.home.UpdateCard()
                        AnimatedVisibility(searchOpen || query.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                            SearchField(query, { query = it }, autoFocus = searchOpen && query.isEmpty())
                        }
                        if (saveFailed) com.geosnap.app.core.design.Banner("Your latest changes couldn't be saved. The phone may be out of storage; free some space and GeoSnap will save again with the next change.", com.geosnap.app.core.design.BannerTone.Danger)
                        if (place != null) Row { GeoChip("$place", selected = true, icon = Icons.close, onClick = { place = null }, testTag = "gallery-place-filter") }
                        if (day != null) Row { GeoChip(dayTitle(day!!), selected = true, icon = Icons.close, onClick = { day = null }, testTag = "gallery-day-filter") }
                        // One row for everything that narrows the grid. Only what this library has is offered.
                        if (filters.size > 1 || prefs.trips.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.testTag("gallery-filters")) {
                            items(filters, key = { it.first.key }) { (k, label) ->
                                val on = if (k == FilterKey.All) filterKey == FilterKey.All && tripFilter == null else filterKey == k
                                GeoChip(label, selected = on, testTag = "gallery-filter-${k.key}", onClick = {
                                    if (k == FilterKey.All) { filterKey = FilterKey.All; tripChoice = null } else filterKey = if (on) FilterKey.All else k
                                })
                            }
                            if (prefs.trips.isNotEmpty()) {
                                items(prefs.trips, key = { "trip-${it.id}" }) { trip ->
                                    val on = tripFilter == trip.id
                                    GeoChip(trip.title, selected = on, icon = Icons.folder, onClick = { tripChoice = if (on) null else trip.id })
                                }
                                item(key = "unfiled") { GeoChip("Unfiled", selected = tripFilter == "", onClick = { tripChoice = if (tripFilter == "") null else "" }) }
                                item(key = "manage") { GeoChip("Manage", icon = Icons.tune, onClick = { nav.navigate(Routes.TRIPS) }, testTag = "gallery-manage-trips") }
                            }
                        }
                        AnimatedVisibility(supportVisible && !selecting, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                            SupportNudge(
                                onSupport = { nav.navigate(Routes.SUPPORT) },
                                onDismiss = {
                                    supportVisible = false
                                    app.prefs.update { it.copy(supportCardDismissedAt = Instant.now().toString()) }
                                },
                            )
                        }
                        if (visible.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 72.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Text("Nothing matches", style = t.heading)
                            Text("Try a different word, or show everything again.", style = t.caption, textAlign = TextAlign.Center)
                            GeoButton("Show all photos", { clearFilters() }, Modifier.padding(top = Space.sm), variant = ButtonVariant.Tonal, compact = true, testTag = "gallery-clear-filters")
                        }
                    }
                }
                sections.forEach { s ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-${s.key}", contentType = "day") {
                        DayHeader(
                            s, selecting, allSelected = selecting && s.items.all { it.id in selected },
                            onToggle = { val ids = s.items.map { it.id }.toSet(); selected = if (ids.all { it in selected }) selected - ids else selected + ids },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    val spans = if (mosaic) Captures.mosaicSpans(s.items.size) else null
                    itemsIndexed(s.items, key = { _, it -> it.id }, span = { i, _ -> GridItemSpan(spans?.get(i) ?: 1) }, contentType = { _, _ -> "tile" }) { i, item ->
                        Tile(
                            item = item,
                            sixths = spans?.get(i) ?: 0,
                            selecting = selecting,
                            selected = item.id in selected,
                            onClick = { if (selecting) toggle(item.id) else { 
                                app.viewerScope = visible.map { it.id }
                                val info = gridState.layoutInfo
                                app.viewerOrigin = info.visibleItemsInfo.find { it.key == item.id }?.let {
                                    androidx.compose.ui.graphics.TransformOrigin(((it.offset.x + it.size.width / 2f) / info.viewportSize.width).coerceIn(0f, 1f), ((it.offset.y + it.size.height / 2f) / info.viewportSize.height).coerceIn(0f, 1f))
                                } ?: androidx.compose.ui.graphics.TransformOrigin.Center
                                nav.navigate(Routes.viewer(item.id))
                             } },
                            onLongClick = { feedback.performHapticFeedback(HapticFeedbackType.LongPress); toggle(item.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        if (loaded && captures.isNotEmpty()) {
            // Header floats over the grid: solid behind the title, with a short soft edge so the filters below stay crisp.
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().background(c.background).statusBarsPadding().height(72.dp))
                Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.verticalGradient(listOf(c.background, c.background.copy(alpha = 0f)))))
            }
            // Once the first day has scrolled away, the title says which day you're looking at.
            val sectionOf = remember(sections) { buildMap { sections.forEach { s -> put("h-${s.key}", s); s.items.forEach { put(it.id, s) } } } }
            val under = with(LocalDensity.current) { (statusTop.getTop(this) + 72.dp.roundToPx()) }
            val current by remember(sectionOf, under) {
                derivedStateOf {
                    if (gridState.firstVisibleItemIndex < 2) null
                    else gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.offset.y + it.size.height > under }?.let { sectionOf[it.key] }
                }
            }
            Column(Modifier.statusBarsPadding()) {
                Header(
                    selecting = selecting, selectedCount = selected.size, hasCaptures = true, searchOpen = searchOpen, section = current,
                    onTop = { scope.launch { if (gridState.firstVisibleItemIndex > 60) gridState.scrollToItem(60); gridState.animateScrollToItem(0) } },
                    onSearch = { if (searchOpen) { searchOpen = false; query = "" } else { searchOpen = true; scope.launch { gridState.animateScrollToItem(0) } } },
                    onCalendar = { nav.navigate(Routes.CALENDAR) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onEndSelect = { endSelection() },
                    allSelected = visible.isNotEmpty() && visible.all { it.id in selected },
                    onSelectAll = { selected = if (visible.all { it.id in selected }) selected - visible.map { it.id }.toSet() else selected + visible.map { it.id } },
                    onExport = { exportItems = captures.filter { it.id in selected } },
                    onDelete = { app.delete(selected); endSelection() },
                    busy = exporting,
                )
            }
        }

        AnimatedVisibility(
            selecting, Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.slideInVertically { it } + fadeIn(), exit = androidx.compose.animation.slideOutVertically { it } + fadeOut(),
        ) {
            val allFavorite = chosen.isNotEmpty() && chosen.all { it.favorite }
            SelectionBar(
                enabled = chosen.isNotEmpty(), canLayout = canLayout, allFavorite = allFavorite,
                onShare = { if (chosen.any { Share.mayLeakLocation(it) }) confirmShare = true else Share.captures(context, chosen) },
                onFavorite = { app.captures.update(selected) { it.copy(favorite = !allFavorite) }; endSelection() },
                onTrip = { filing = true },
                onLayout = { layoutItems = chosen },
                onRestamp = {
                    app.saver.restamp(selected)
                    Toast.makeText(context, "Updating ${chosen.size} ${if (chosen.size == 1) "stamp" else "stamps"} to your current style", Toast.LENGTH_SHORT).show()
                    endSelection()
                },
            )
        }
    }

    if (layoutItems.isNotEmpty()) PhotoLayoutEditor(layoutItems, prefs.layoutDraft, { draft -> app.prefs.update { it.copy(layoutDraft = draft) } }, { layoutItems = emptyList() })
    if (filing) com.geosnap.app.feature.settings.TripPicker(prefs.trips, null, "Move selected captures", { filing = false }) { trip ->
        if (trip != null) app.prefs.update { it.copy(trips = (it.trips + trip).distinctBy { t -> t.id }) }
        app.captures.fileUnder(selected, trip?.id)
        filing = false
        endSelection()
    }
    if (exportItems.isNotEmpty()) {
        var includeLocation by remember { mutableStateOf(true) }
        var includeNotes by remember { mutableStateOf(true) }
        fun exportRecords() = exportItems.map { item ->
            item.copy(
                override = if (includeLocation) item.override else com.geosnap.app.core.model.PlaceOverride("hidden", editedAt = Instant.now().toString()),
                note = if (includeNotes) item.note else "",
            )
        }
        AlertDialog(
            onDismissRequest = { exportItems = emptyList() },
            title = { Text("Export ${exportItems.size} ${if (exportItems.size == 1) "capture" else "captures"}") },
            text = { Column {
                Text("ZIP includes original media with embedded metadata and checksums. Hidden and coordinates-only locations export as records only.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(includeLocation, { includeLocation = it })
                    Text("Include location and eligible originals")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(includeNotes, { includeNotes = it })
                    Text("Include notes")
                }
                Text("Or open them on a map in another app:", modifier = Modifier.padding(top = Space.sm))
                Row {
                    for ((format, label) in listOf(GeoExport.Format.Kml to "Google Earth (KML)", GeoExport.Format.Gpx to "GPS apps (GPX)")) {
                        TextButton(enabled = includeLocation, onClick = {
                            val items = exportRecords()
                            exportItems = emptyList()
                            if (!Share.mapFile(context, items, format)) Toast.makeText(context, "None of these have a location to export", Toast.LENGTH_LONG).show()
                        }) { Text(label) }
                    }
                }
            } },
            confirmButton = {
                TextButton(onClick = {
                    val items = exportRecords()
                    exportItems = emptyList()
                    exporting = true
                    scope.launch {
                        try {
                            Share.workPackage(context, items, tripTitles)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Export failed", Toast.LENGTH_LONG).show()
                        } finally {
                            exporting = false
                        }
                    }
                }) { Text("Create ZIP") }
            },
            dismissButton = { TextButton(onClick = {
                val items = exportRecords()
                exportItems = emptyList()
                Share.csv(context, items, tripTitles)
            }) { Text("Share CSV") } },
        )
    }
    if (exporting) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().statusBarsPadding())
    if (confirmShare) {
        val safe = chosen.filterNot { Share.mayLeakLocation(it) }
        val risky = chosen.size - safe.size
        AlertDialog(
            onDismissRequest = { confirmShare = false },
            title = { Text("Share hidden locations?", style = Geo.t.title) },
            text = { Text("You hid the location of $risky ${if (risky == 1) "item" else "items"}, but the ${if (risky == 1) "file still contains" else "files still contain"} GPS data.", style = Geo.t.body) },
            confirmButton = {
                if (safe.isNotEmpty()) TextButton(onClick = { confirmShare = false; Share.captures(context, safe) }) { Text("Share the other ${safe.size}", color = c.text) }
                TextButton(onClick = { confirmShare = false; Share.captures(context, chosen) }) { Text("Share anyway", color = c.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmShare = false }) { Text("Cancel", color = c.text) } },
            containerColor = c.surface,
        )
    }
}

@Composable
private fun Header(
    selecting: Boolean, selectedCount: Int, hasCaptures: Boolean, searchOpen: Boolean,
    onSearch: () -> Unit, onCalendar: () -> Unit, onSettings: () -> Unit, section: Captures.DaySection? = null, onTop: () -> Unit = {},
    onEndSelect: () -> Unit, allSelected: Boolean, onSelectAll: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit, busy: Boolean,
) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (selecting) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GeoIconButton(Icons.close, "Done selecting", onEndSelect, variant = IconButtonVariant.Raised, testTag = "gallery-clear-selection")
                Text(if (selectedCount > 0) "$selectedCount selected" else "Select", style = Geo.t.title)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GeoButton(if (allSelected) "None" else "All", onSelectAll, variant = ButtonVariant.Tonal, compact = true, testTag = "gallery-select-all")
                GeoIconButton(Icons.export, "Export selected captures", onExport, variant = IconButtonVariant.Raised, enabled = !busy && selectedCount > 0, testTag = "gallery-export-selected")
                GeoIconButton(Icons.trash, "Delete selected", onDelete, variant = IconButtonVariant.Raised, color = c.danger, enabled = !busy && selectedCount > 0, testTag = "gallery-delete-selected")
            }
        } else {
            AnimatedContent(
                section, Modifier.weight(1f), contentKey = { it != null },
                transitionSpec = {
                    val up = if (targetState != null) 1 else -1
                    (slideInVertically { up * it / 2 } + fadeIn(tween(Motion.COMPONENT))) togetherWith (slideOutVertically { -up * it / 2 } + fadeOut(tween(Motion.MICRO)))
                },
                label = "title",
            ) { s ->
                if (s == null) PhotosTitle()
                else Column(Modifier.clickable(interactionSource = null, indication = null, onClickLabel = "Back to top", onClick = onTop).padding(end = Space.sm).testTag("gallery-current-day")) {
                    Text(s.title, style = Geo.t.title.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.subtitle, style = Geo.t.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (hasCaptures) GeoIconButton(Icons.search, "Search", onSearch, variant = IconButtonVariant.Raised, active = searchOpen, testTag = "gallery-search-toggle")
                GeoIconButton(Icons.calendar, "Calendar", onCalendar, variant = IconButtonVariant.Raised, testTag = "open-calendar")
                GeoIconButton(Icons.settings, "Settings", onSettings, variant = IconButtonVariant.Raised, testTag = "open-settings")
            }
        }
    }
}

/** What can be done with the selected captures; sits where the tab bar was, within thumb reach. */
@Composable
private fun SelectionBar(
    enabled: Boolean, canLayout: Boolean, allFavorite: Boolean,
    onShare: () -> Unit, onFavorite: () -> Unit, onTrip: () -> Unit, onLayout: () -> Unit, onRestamp: () -> Unit,
) {
    com.geosnap.app.core.design.BarText(1f) { Row(
        Modifier.navigationBarsPadding().padding(horizontal = Space.lg).padding(bottom = 14.dp).widthIn(max = 480.dp).fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(28.dp)).raised(RoundedCornerShape(28.dp)).padding(vertical = 6.dp, horizontal = 4.dp).testTag("selection-bar"),
    ) {
        SelectionAction(Icons.share, "Share", "Share selected", enabled, "gallery-share-selected", onShare)
        SelectionAction(if (allFavorite) Icons.heartFilled else Icons.heart, "Favourite", if (allFavorite) "Remove from favourites" else "Add to favourites", enabled, "gallery-favorite-selected", onFavorite, filled = allFavorite)
        SelectionAction(Icons.folder, "Trip", "Move to trip", enabled, "gallery-trip-selected", onTrip)
        SelectionAction(Icons.layers, "Layout", "Create photo layout", canLayout, "gallery-layout-selected", onLayout)
        SelectionAction(Icons.stamp, "Restamp", "Update stamps to the current style", enabled, "gallery-restamp-selected", onRestamp)
    } }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SelectionAction(icon: com.geosnap.app.core.design.GeoIcon, label: String, description: String, enabled: Boolean, tag: String, onClick: () -> Unit, filled: Boolean = false) {
    Column(
        Modifier.weight(1f).heightIn(min = 54.dp).testTag(tag).springPress(onClick = onClick, enabled = enabled, scaleTo = 0.92f, label = description)
            .alpha(if (enabled) 1f else 0.35f).semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        GeoIconView(icon, 21.dp, Geo.c.text, filled = filled)
        Text(label, style = Geo.t.label.copy(fontSize = 11.5.sp), maxLines = 1)
    }
}

/** "Photos" with the brand's coral dot: the same mark as the logo, so the title is ours, not generic. */
@Composable
private fun PhotosTitle() {
    Text(
        buildAnnotatedString {
            append("Photos")
            withStyle(SpanStyle(color = Brand.Coral)) { append(".") }
        },
        style = Geo.t.hero.copy(fontSize = 34.sp, letterSpacing = (-1.4).sp),
        maxLines = 1,
        modifier = Modifier.semantics { heading(); contentDescription = "Photos" },
    )
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, autoFocus: Boolean) {
    val c = Geo.c
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).raised(RoundedCornerShape(50)).padding(horizontal = Space.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        GeoIconView(Icons.search, 19.dp, c.textMuted)
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = Geo.t.body.copy(fontSize = 16.sp, color = c.text),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.highlight),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).focusRequester(focus).testTag("gallery-search").semantics { contentDescription = "Search captures" },
            decorationBox = { inner ->
                Box { if (query.isEmpty()) Text("Search places, trips, dates, notes", style = Geo.t.body.copy(fontSize = 16.sp, color = c.textFaint)); inner() }
            },
        )
        if (query.isNotEmpty()) GeoIconButton(Icons.close, "Clear search", { onChange("") }, size = 32.dp, color = c.textMuted)
    }
    androidx.compose.runtime.LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }
}

@Composable
private fun SupportNudge(onSupport: () -> Unit, onDismiss: () -> Unit) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(c.surface).padding(start = Space.lg, end = Space.xs, top = Space.sm, bottom = Space.sm).testTag("support-nudge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        GeoIconView(Icons.heart, 18.dp, Brand.Coral, filled = true)
        Column(Modifier.weight(1f)) {
            Text("GeoSnap is free", style = Geo.t.label.copy(fontSize = 14.sp))
            Text("If it helps you, you can chip in.", style = Geo.t.caption)
        }
        GeoButton("Support", onSupport, variant = ButtonVariant.Tonal, compact = true, testTag = "support-nudge-open")
        GeoIconButton(Icons.close, "Not now", onDismiss, size = 36.dp, color = c.textMuted, testTag = "support-nudge-dismiss")
    }
}

private fun formatDuration(ms: Long?): String {
    if (ms == null || ms <= 0) return ""
    val s = (ms + 500) / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** A day: its name, then where and how many on the same line. While selecting, a tap takes the whole day. */
@Composable
private fun DayHeader(s: Captures.DaySection, selecting: Boolean, allSelected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth()
            .then(if (selecting) Modifier.clickable(interactionSource = null, indication = null, role = Role.Checkbox, onClickLabel = "Select ${s.title}", onClick = onToggle) else Modifier)
            .padding(start = Space.xs, end = Space.xs, top = Space.lg, bottom = Space.sm).testTag("gallery-day-${s.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(s.title, style = Geo.t.heading, maxLines = 1, modifier = Modifier.semantics { heading() })
        Text(s.subtitle, style = Geo.t.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (selecting) SelectMark(allSelected, onPhoto = false)
    }
}

/** The round tick: solid yellow when on, readable on any photo when off. */
@Composable
private fun SelectMark(on: Boolean, onPhoto: Boolean, modifier: Modifier = Modifier) {
    val c = Geo.c
    val fill by animateColorAsState(if (on) Brand.SurveyYellow else if (onPhoto) Color(0x40000000) else Color.Transparent, label = "mark")
    Box(
        modifier.size(24.dp).clip(CircleShape).background(fill).border(if (on) 0.dp else 1.5.dp, if (on) Color.Transparent else if (onPhoto) Color.White else c.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) GeoIconView(Icons.check, 17.dp, Brand.Ink) }
}

private fun dayTitle(key: String): String = runCatching {
    java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.getDefault()).format(java.time.LocalDate.parse(key))
}.getOrDefault(key)

/** Pinch in for many small tiles, out for large ones. Watches before the grid does, so a pinch never scrolls or opens a photo. */
private fun Modifier.pinchDensity(onChange: (compact: Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        do {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.changes.count { it.pressed } >= 2) {
                zoom *= e.calculateZoom()
                e.changes.forEach { it.consume() }
                if (zoom < 0.8f) { onChange(true); zoom = 1f } else if (zoom > 1.25f) { onChange(false); zoom = 1f }
            }
        } while (e.changes.any { it.pressed })
    }
}

/** One photo. [sixths] is its share of the row (6 = whole width, 0 = the plain even grid); large tiles say where and when. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(item: Capture, sixths: Int, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Geo.c
    val place = remember(item) { describePlace(item) }
    val time = remember(item) { formatCaptureTime(item.capturedAt, item.tzOffsetMinutes) }
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, if (pressed) Motion.press() else Motion.release(), label = "tile")
    // A selected photo steps back from the page, like a print picked out of a stack.
    val inset by animateFloatAsState(if (selected) 1f else 0f, Motion.snappy(), label = "inset")
    val shape = RoundedCornerShape(if (sixths == 0) 8.dp else 14.dp)
    val wideTile = sixths >= 3
    Box(
        modifier
            .aspectRatio(when (sixths) { 6 -> 1.5f; 3 -> 1f; 2 -> 0.86f; else -> 1f })
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLongClick)
            .testTag("gallery-item-${item.id}")
            .semantics {
                this.selected = selected
                contentDescription = "${if (item.favorite) "favourite " else ""}${item.kind.name.lowercase()}, ${place.primary}, $time"
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { val k = 1f - 0.1f * inset; scaleX = k; scaleY = k }
                .clip(shape).background(c.surfaceVariant)
                // A hairline edge, so pale skies don't melt into the page.
                .drawWithContent { drawContent(); drawOutline(shape.createOutline(size, layoutDirection, this), if (c.dark) Color(0x1FFFFFFF) else Color(0x14000000), style = Stroke(1.dp.toPx())) },
        ) {
            // The 480 px thumbnail is plenty except at full width.
            val source = if (sixths == 6 && item.kind == MediaKind.Photo) item.uri else item.thumbUri ?: if (item.kind == MediaKind.Photo) item.uri else null
            val file = remember(source) { source?.let { CaptureRepository.fileOf(it) } }
            if (file != null) {
                AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (item.kind == MediaKind.Video) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1D1D21)), contentAlignment = Alignment.Center) { GeoIconView(Icons.video, 24.dp, Color.White) }
            }
            if (wideTile) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.58f to Color.Transparent, 1f to Color(0xA6000000))))
                if (!item.pendingStamp) Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp, end = if (item.favorite) 34.dp else 12.dp)) {
                    Text(place.primary, style = Geo.t.label.copy(fontSize = if (sixths == 6) 15.sp else 13.sp, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sixths == 6) Text(time, style = Geo.t.caption.copy(fontSize = 12.sp, lineHeight = 16.sp, color = Color(0xCCFFFFFF)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (item.kind == MediaKind.Video) Badge(Modifier.align(Alignment.TopEnd)) {
                GeoIconView(Icons.play, 10.dp, Color.White, filled = true)
                Text(formatDuration(item.durationMs), style = Geo.t.label.copy(fontSize = 10.5.sp, color = Color.White))
            }
            if (item.pendingStamp) Badge(Modifier.align(Alignment.BottomStart)) { SavingDot(); Text("Saving", style = Geo.t.label.copy(fontSize = 10.5.sp, color = Color.White)) }
            if (item.favorite && !selecting) Box(Modifier.align(Alignment.BottomEnd).padding(9.dp)) { GeoIconView(Icons.heartFilled, 15.dp, Color.White, filled = true) }
        }
        if (selecting) SelectMark(selected, onPhoto = true, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}

@Composable
private fun Badge(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.padding(6.dp).clip(RoundedCornerShape(50)).background(Color(0x8C000000)).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}

@Composable
private fun SavingDot() {
    val a by rememberInfiniteTransition(label = "saving").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(6.dp).alpha(a).clip(CircleShape).background(Brand.SurveyYellow))
}

/** Loading: the grid's shape, gently breathing, so nothing jumps when photos arrive. */
@Composable
private fun SkeletonGrid(columns: Int) {
    val c = Geo.c
    val a by rememberInfiniteTransition(label = "sk").animateFloat(0.5f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 140.dp, start = SIDE, end = SIDE).alpha(a).testTag("gallery-loading"), verticalArrangement = Arrangement.spacedBy(GAP)) {
        repeat(4) {
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                repeat(columns) { Box(Modifier.weight(1f).aspectRatio(1f / 1.28f).clip(RoundedCornerShape(Radius.thumb)).background(c.surfaceVariant)) }
            }
        }
    }
}

