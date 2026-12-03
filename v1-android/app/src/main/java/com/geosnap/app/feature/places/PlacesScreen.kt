package com.geosnap.app.feature.places

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.R
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GlassWeight
import com.geosnap.app.core.design.IconButtonVariant
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Sora
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.TabBarSpace
import com.geosnap.app.core.design.glass
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.Geo as GeoMath
import com.geosnap.app.core.media.Share
import androidx.compose.ui.platform.LocalContext
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.map.MapPin
import com.geosnap.app.core.map.OsmMap
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind

private fun dateRange(a: Captures.PlaceAlbum): String {
    val from = formatCaptureTime(a.from, a.items.last().tzOffsetMinutes, time = false)
    val to = formatCaptureTime(a.to, a.items.first().tzOffsetMinutes, time = false)
    return if (from == to) to else "$from – $to"
}

/** Places: a big map of everywhere you shot (tap a pin to see it) and an album per place below. */
@Composable
fun PlacesScreen(nav: NavHostController) {
    val app = LocalApp.current
    val c = Geo.c
    val t = Geo.t
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var mapExpanded by rememberSaveable { mutableStateOf(false) }
    var fitRevision by rememberSaveable { mutableStateOf(0) }
    var selectedIds by remember { mutableStateOf<List<String>?>(null) }

    val albumsAll = remember(captures) { Captures.groupByPlace(captures) }
    val q = query.trim().lowercase()
    val albums = remember(albumsAll, q) {
        if (q.isEmpty()) albumsAll else albumsAll.filter { a -> a.name.lowercase().contains(q) || a.items.any { (it.place?.address ?: "").lowercase().contains(q) } }
    }
    val pinned = remember(albums) { albums.flatMap { it.items }.filter { it.fix != null && describePlace(it).locationVisible } }
    val pins = remember(pinned) {
        pinned.map { x -> MapPin(x.id, x.fix!!.latitude, x.fix.longitude, (x.thumbUri ?: if (x.kind == MediaKind.Photo) x.uri else null)?.let { CaptureRepository.fileOf(it)?.absolutePath }, x.kind == MediaKind.Video) }
    }
    val selected = selectedIds?.let { ids -> pinned.filter { it.id in ids } }.orEmpty()

    val header: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { side ->
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
            Text("Places", style = t.display, modifier = Modifier.weight(1f).semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (albumsAll.isNotEmpty()) GeoIconButton(Icons.search, "Search places", { searchOpen = !searchOpen }, variant = IconButtonVariant.Glass, active = searchOpen, testTag = "places-search-toggle")
                GeoIconButton(Icons.settings, "Settings", { nav.navigate(Routes.SETTINGS) }, variant = IconButtonVariant.Glass, testTag = "places-settings")
            }
        }
    }

    if (albumsAll.isEmpty()) {
        Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().testTag("map-screen")) {
            header(Space.lg)
            EmptyState(
                title = "No places yet",
                body = "Every photo with a location becomes a pin here, grouped into an album per place.",
                modifier = Modifier.weight(1f).padding(bottom = TabBarSpace).testTag("map-empty"),
                image = { Image(painterResource(R.drawable.ill_map_empty), "Map illustration", Modifier.size(200.dp)) },
                action = { GeoButton("Open camera", { nav.navigate(Routes.CAMERA) }, icon = Icons.camera, arrow = true, testTag = "places-open-camera") },
            )
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).testTag("map-screen")) {
        val mapH = if (mapExpanded) maxHeight * 0.72f else (maxHeight * 0.43f).coerceAtMost(380.dp)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (maxWidth >= 600.dp) 3 else 2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = TabBarSpace),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                Column(Modifier.statusBarsPadding(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    header(0.dp)
                    AnimatedVisibility(searchOpen || query.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        PlaceSearch(query) { query = it }
                    }
                    Box(Modifier.fillMaxWidth().height(mapH).clip(RoundedCornerShape(Radius.xl)).background(c.surfaceVariant).testTag("places-map")) {
                        if (pins.isNotEmpty()) {
                            OsmMap(
                                pins = pins,
                                modifier = Modifier.fillMaxSize(),
                                style = prefs.mapStyle,
                                selectedId = selected.singleOrNull()?.id,
                                accuracyMeters = selected.singleOrNull()?.fix?.accuracy ?: pinned.singleOrNull()?.fix?.accuracy,
                                fitKey = pins.map { it.id } to fitRevision,
                                onSelect = { selectedIds = it },
                                onTapEmpty = { selectedIds = null },
                            )
                        } else Text("No pins match.", style = t.caption, modifier = Modifier.align(Alignment.Center))
                        Row(Modifier.align(Alignment.TopStart).padding(Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            if (pins.isNotEmpty()) GeoIconButton(Icons.pin, "Fit map to captures", { fitRevision++ }, variant = IconButtonVariant.Glass, testTag = "map-fit")
                            GeoIconButton(Icons.map, if (mapExpanded) "Collapse map" else "Expand map", { mapExpanded = !mapExpanded }, variant = IconButtonVariant.Glass, testTag = "map-resize")
                        }
                        // Required credit, kept tiny.
                        Text("© OpenStreetMap", style = t.caption.copy(fontSize = 9.sp, color = Color(0x99000000)), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x99FFFFFF)).padding(horizontal = 4.dp))
                        androidx.compose.animation.AnimatedVisibility(visible = selected.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter).padding(Space.sm), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                            if (selected.size > 1) ClusterStrip(selected) { nav.navigate(Routes.viewer(it)) }
                            else if (selected.size == 1) PinPreview(selected[0]) { nav.navigate(Routes.viewer(selected[0].id)) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = Space.sm), verticalAlignment = Alignment.Bottom) {
                        Text("Albums", style = t.heading, modifier = Modifier.weight(1f))
                        Text("${albums.size} ${if (albums.size == 1) "place" else "places"}", style = t.caption)
                    }
                }
            }
            items(albums, key = { it.name }) { a ->
                AlbumCard(a, dateRange(a), Modifier.animateItem()) { nav.navigate(Routes.home(place = a.name)) { launchSingleTop = true } }
            }
        }
    }
}

@Composable
private fun PlaceSearch(query: String, onChange: (String) -> Unit) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).glass(RoundedCornerShape(50), GlassWeight.Thin).padding(horizontal = Space.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        GeoIconView(Icons.search, 19.dp, c.textMuted)
        BasicTextField(
            query, onChange, singleLine = true,
            textStyle = Geo.t.body.copy(fontSize = 16.sp, color = c.text),
            cursorBrush = SolidColor(c.highlight),
            modifier = Modifier.weight(1f).testTag("places-search").semantics { contentDescription = "Search places" },
            decorationBox = { inner -> Box { if (query.isEmpty()) Text("Search a city, street or place", style = Geo.t.body.copy(fontSize = 16.sp, color = c.textFaint)); inner() } },
        )
        if (query.isNotEmpty()) GeoIconButton(Icons.close, "Clear search", { onChange("") }, size = 32.dp, color = c.textMuted)
    }
}

@Composable
private fun AlbumCard(album: Captures.PlaceAlbum, range: String, modifier: Modifier, onClick: () -> Unit) {
    val cover = album.cover
    Box(
        modifier.fillMaxWidth().aspectRatio(1f / 1.18f).springPress(onClick = onClick, scaleTo = 0.97f, label = album.name).clip(RoundedCornerShape(22.dp)).background(Color(0xFF24242A))
            .testTag("place-album-${album.name}")
            .semantics { contentDescription = "${album.name}, ${album.items.size} captures" },
    ) {
        val f = cover?.let { (it.thumbUri ?: if (it.kind == MediaKind.Photo) it.uri else null) }?.let { CaptureRepository.fileOf(it) }
        if (f != null) AsyncImage(f, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xB3000000))))
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).heightIn(min = 26.dp).widthIn(min = 30.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x66000000)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text("${album.items.size}", style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(Space.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(album.name, style = Geo.t.heading.copy(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.3).sp, color = Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(range, style = Geo.t.caption.copy(fontSize = 12.sp, color = Color(0xD1FFFFFF)), maxLines = 1)
        }
    }
}

@Composable
private fun PinPreview(item: Capture, onOpen: () -> Unit) {
    val context = LocalContext.current
    val place = describePlace(item)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Geo.c.surface.copy(alpha = 0.94f)).padding(Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Thumb(item, Modifier.size(56.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(place.primary, style = Geo.t.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val accuracy = item.fix?.accuracy?.let { GeoMath.formatAccuracy(it, com.geosnap.app.core.model.DistanceUnit.Metric) }
            Text(accuracy ?: "GPS accuracy unavailable", style = Geo.t.caption)
        }
        item.fix?.let { fix ->
            GeoIconButton(Icons.external, "Open pin in Google Maps", { Share.openUrl(context, GeoMath.mapsUrl(fix.latitude, fix.longitude)) }, testTag = "map-open-google")
        }
        GeoButton("Open", onOpen, compact = true, testTag = "map-pin-open-${item.id}")
    }
}

@Composable
private fun ClusterStrip(items: List<Capture>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Geo.c.surface.copy(alpha = 0.94f)).padding(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("${items.size} photos at ${describePlace(items[0]).primary}", style = Geo.t.label, modifier = Modifier.padding(horizontal = Space.xs), maxLines = 1, overflow = TextOverflow.Ellipsis)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { x ->
                Thumb(x, Modifier.size(72.dp, 88.dp).springPress(onClick = { onOpen(x.id) }, scaleTo = 0.97f).testTag("cluster-${x.id}"))
            }
        }
    }
}

@Composable
private fun Thumb(item: Capture, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(Radius.md)).background(Geo.c.surfaceVariant), contentAlignment = Alignment.Center) {
        val f = (item.thumbUri ?: if (item.kind == MediaKind.Photo) item.uri else null)?.let { CaptureRepository.fileOf(it) }
        if (f != null) AsyncImage(f, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (item.kind == MediaKind.Video) GeoIconView(Icons.play, 18.dp, Color.White, filled = true)
    }
}
