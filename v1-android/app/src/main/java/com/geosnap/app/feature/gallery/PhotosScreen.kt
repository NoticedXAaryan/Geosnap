package com.geosnap.app.feature.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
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
import androidx.compose.runtime.derivedStateOf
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
import com.geosnap.app.core.design.GlassWeight
import com.geosnap.app.core.design.IconButtonVariant
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LocalHaze
import com.geosnap.app.core.design.Motion
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.TabBarSpace
import com.geosnap.app.core.design.glass
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.MediaKind
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlin.random.Random
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import android.widget.Toast

private val GAP = 6.dp
private val SIDE = 12.dp

private sealed interface FilterKey {
    val key: String
    data object All : FilterKey { override val key = "all" }
    data class Kind(val kind: MediaKind) : FilterKey { override val key = kind.name.lowercase() }
    data class Cat(val cat: Category) : FilterKey { override val key = cat.key }
}

/** Photos home: distinctive title, glass actions, day groups of rounded portrait tiles. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotosScreen(nav: NavHostController, dayFilter: String?, placeFilter: String?) {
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
    var tripFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var day by remember(dayFilter) { mutableStateOf(dayFilter) }
    var place by remember(placeFilter) { mutableStateOf(placeFilter) }
    val selecting = selectMode || selected.isNotEmpty()
    val gridState = rememberLazyGridState()
    val haze = LocalHaze.current

    val filter = remember(filterKey, query, day, place) {
        Captures.Filter(
            query = query, day = day, place = place,
            kind = (filterKey as? FilterKey.Kind)?.kind,
            category = (filterKey as? FilterKey.Cat)?.let { Captures.CategoryFilter.Only(it.cat) } ?: Captures.CategoryFilter.All,
        )
    }
    val visible = remember(captures, filter, tripFilter) {
        val items = Captures.filter(captures, filter)
        if (tripFilter == null) items else items.filter { it.tripId.orEmpty() == tripFilter }
    }
    val sections = remember(visible) { Captures.groupByDay(visible) }
    val counts = remember(captures) {
        val m = mutableMapOf("all" to captures.size, "photo" to 0, "video" to 0)
        for (x in captures) {
            m[x.kind.name.lowercase()] = (m[x.kind.name.lowercase()] ?: 0) + 1
            x.category?.let { m[it] = (m[it] ?: 0) + 1 }
        }
        m
    }
    val filters = remember(counts) {
        (listOf<Pair<FilterKey, String>>(FilterKey.All to "All", FilterKey.Kind(MediaKind.Photo) to "Photos", FilterKey.Kind(MediaKind.Video) to "Videos") +
            Category.entries.map { FilterKey.Cat(it) to it.label }).filter { (k, _) -> k is FilterKey.All || (counts[k.key] ?: 0) > 0 }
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

    fun endSelection() { selected = emptySet(); selectMode = false }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).testTag("gallery-screen")) {
        val columns = when { maxWidth >= 700.dp -> 6; maxWidth >= 520.dp -> 5; maxWidth >= 370.dp -> 4; else -> 3 }
        val statusTop = WindowInsets.statusBars
        val headerH = 76.dp

        when {
            !loaded -> SkeletonGrid(columns)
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
                modifier = Modifier.fillMaxSize().then(if (haze != null) Modifier.hazeSource(haze) else Modifier),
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
                        if (selecting && selected.size in 1..6 && captures.none { it.id in selected && it.kind != MediaKind.Photo }) {
                            GeoChip("Create photo layout", icon = Icons.layers, onClick = { layoutItems = captures.filter { it.id in selected } })
                        }
                        if (selecting && selected.isNotEmpty()) GeoChip("Move to trip", icon = Icons.layers, onClick = { filing = true })
                        if (prefs.trips.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            item { GeoChip("All trips", selected = tripFilter == null, onClick = { tripFilter = null }) }
                            item { GeoChip("Unfiled", selected = tripFilter == "", onClick = { tripFilter = "" }) }
                            items(prefs.trips, key = { it.id }) { trip ->
                                GeoChip(trip.title, selected = tripFilter == trip.id, onClick = { tripFilter = trip.id })
                            }
                        }
                        if (place != null) Row { GeoChip("$place · clear", selected = true, icon = Icons.pin, onClick = { place = null }, testTag = "gallery-place-filter") }
                        if (day != null) Row { GeoChip("Day $day · clear", selected = true, icon = Icons.calendar, onClick = { day = null }, testTag = "gallery-day-filter") }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(horizontal = 0.dp)) {
                            items(filters, key = { it.first.key }) { (k, label) ->
                                GeoChip(label, selected = filterKey == k, count = counts[k.key] ?: 0, onClick = { filterKey = k }, testTag = "gallery-filter-${k.key}")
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
                        if (visible.isEmpty()) Text("Nothing matches. Try another search or filter.", style = t.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = Space.xxl))
                    }
                }
                sections.forEach { s ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-${s.key}") {
                        Column(Modifier.padding(top = Space.lg, bottom = Space.xs).animateItem(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(s.title, style = t.heading, modifier = Modifier.semantics { heading() })
                            Text(s.subtitle, style = t.caption)
                        }
                    }
                    items(s.items, key = { it.id }) { item ->
                        Tile(
                            item = item,
                            selecting = selecting,
                            selected = item.id in selected,
                            onClick = { if (selecting) toggle(item.id) else nav.navigate(Routes.viewer(item.id)) },
                            onLongClick = { feedback.performHapticFeedback(HapticFeedbackType.LongPress); toggle(item.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        if (loaded && captures.isNotEmpty()) {
            // Header floats over the grid; content fades out under it.
            Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(0f to c.background, 0.55f to c.background.copy(alpha = 0.78f), 1f to Color.Transparent)))
            Column(Modifier.statusBarsPadding()) {
                Header(
                    selecting = selecting, selectedCount = selected.size, hasCaptures = true, searchOpen = searchOpen,
                    onSearch = { searchOpen = !searchOpen },
                    onCalendar = { nav.navigate(Routes.CALENDAR) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onEndSelect = { endSelection() },
                    allSelected = visible.isNotEmpty() && visible.all { it.id in selected },
                    onSelectAll = { selected = if (visible.all { it.id in selected }) selected - visible.map { it.id }.toSet() else selected + visible.map { it.id } },
                    onExport = { exportItems = captures.filter { it.id in selected } },
                    onDelete = { confirmDelete = true },
                    busy = exporting,
                )
            }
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
            title = { Text("Export ${exportItems.size} captures") },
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
            } },
            confirmButton = {
                TextButton(onClick = {
                    val items = exportRecords()
                    exportItems = emptyList()
                    exporting = true
                    scope.launch {
                        try {
                            Share.workPackage(context, items)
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
                Share.csv(context, items)
            }) { Text("Share CSV") } },
        )
    }
    if (exporting) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().statusBarsPadding())
    if (confirmDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete?", style = Geo.t.title) },
            text = { Text("$n ${if (n == 1) "item" else "items"} will be removed from GeoSnap. Copies already in your phone's album are kept.", style = Geo.t.body) },
            confirmButton = { TextButton(onClick = { app.captures.delete(selected); confirmDelete = false; endSelection() }) { Text("Delete", color = c.danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = c.text) } },
            containerColor = c.surface,
        )
    }
}

@Composable
private fun Header(
    selecting: Boolean, selectedCount: Int, hasCaptures: Boolean, searchOpen: Boolean,
    onSearch: () -> Unit, onCalendar: () -> Unit, onSettings: () -> Unit,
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
                GeoIconButton(Icons.close, "Done selecting", onEndSelect, variant = IconButtonVariant.Glass, testTag = "gallery-clear-selection")
                Text(if (selectedCount > 0) "$selectedCount selected" else "Select", style = Geo.t.title)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GeoButton(if (allSelected) "None" else "All", onSelectAll, variant = ButtonVariant.Tonal, compact = true, testTag = "gallery-select-all")
                GeoIconButton(Icons.export, "Export selected captures", onExport, variant = IconButtonVariant.Glass, enabled = !busy && selectedCount > 0, testTag = "gallery-export-selected")
                GeoIconButton(Icons.trash, "Delete selected", onDelete, variant = IconButtonVariant.Glass, color = c.danger, enabled = !busy && selectedCount > 0, testTag = "gallery-delete-selected")
            }
        } else {
            PhotosTitle()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (hasCaptures) GeoIconButton(Icons.search, "Search", onSearch, variant = IconButtonVariant.Glass, active = searchOpen, testTag = "gallery-search-toggle")
                GeoIconButton(Icons.calendar, "Calendar", onCalendar, variant = IconButtonVariant.Glass, testTag = "open-calendar")
                GeoIconButton(Icons.settings, "Settings", onSettings, variant = IconButtonVariant.Glass, testTag = "open-settings")
            }
        }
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
        style = Geo.t.hero.copy(fontSize = 36.sp, letterSpacing = (-1.4).sp),
        modifier = Modifier.semantics { heading(); contentDescription = "Photos" },
    )
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, autoFocus: Boolean) {
    val c = Geo.c
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).glass(RoundedCornerShape(50), GlassWeight.Thin).padding(horizontal = Space.lg),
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
                Box { if (query.isEmpty()) Text("Search places, notes, addresses", style = Geo.t.body.copy(fontSize = 16.sp, color = c.textFaint)); inner() }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(item: Capture, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Geo.c
    val place = describePlace(item)
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.97f else 1f, if (pressed) Motion.press() else Motion.release(), label = "tile")
    Box(
        modifier
            .aspectRatio(1f / 1.28f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(Radius.thumb))
            .background(c.surfaceVariant)
            .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLongClick)
            .alpha(if (selected) 0.75f else 1f)
            .testTag("gallery-item-${item.id}")
            .semantics {
                this.selected = selected
                contentDescription = "${item.kind.name.lowercase()}, ${place.primary}, ${formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)}"
            },
    ) {
        val file = (item.thumbUri ?: if (item.kind == MediaKind.Photo) item.uri else null)?.let { CaptureRepository.fileOf(it) }
        if (file != null) {
            AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (item.kind == MediaKind.Video) {
            Box(Modifier.fillMaxSize().background(Color(0xFF1D1D21)), contentAlignment = Alignment.Center) { GeoIconView(Icons.video, 24.dp, Color.White) }
        }
        if (item.kind == MediaKind.Video) Badge(Modifier.align(Alignment.TopEnd)) {
            GeoIconView(Icons.play, 10.dp, Color.White, filled = true)
            Text(formatDuration(item.durationMs), style = Geo.t.label.copy(fontSize = 10.5.sp, color = Color.White))
        }
        if (item.pendingStamp) Badge(Modifier.align(Alignment.BottomStart)) { SavingDot(); Text("Saving", style = Geo.t.label.copy(fontSize = 10.5.sp, color = Color.White)) }
        if (selecting) Box(Modifier.align(Alignment.TopStart).padding(6.dp)) {
            GeoIconView(if (selected) Icons.checkCircle else Icons.circle, 22.dp, if (selected) c.highlight else Color.White, filled = selected)
        }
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

