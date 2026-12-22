package com.geosnap.app.feature.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.Routes
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.DetailScreen
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GeoSheet
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.ListRow
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Section
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.Geo as GeoMath
import com.geosnap.app.core.logic.GeoExport
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.DistanceUnit
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.Trip
import java.util.UUID

private const val MAX_TITLE = 100

/** Every trip with its cover, dates and distance; rename, delete, export, and choose where new photos go. */
@Composable
fun TripsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val trips = remember(prefs.trips, captures) { Captures.summarizeTrips(prefs.trips, captures) }
    var naming by remember { mutableStateOf<Trip?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Trip?>(null) }
    val newTrip = { naming = Trip(UUID.randomUUID().toString(), "") }
    val open = { id: String -> nav.navigate(Routes.home(trip = id)) { popUpTo(Routes.HOME_PATTERN) { inclusive = true } } }

    DetailScreen(
        "Trips", onBack = { nav.popBackStack() }, testTag = "trips-screen",
        right = { if (trips.isNotEmpty()) GeoButton("New trip", newTrip, compact = true, variant = ButtonVariant.Tonal, testTag = "trips-new") },
    ) {
        if (trips.isEmpty()) {
            EmptyState(
                "No trips yet", "Group photos from a journey, a project or a site visit, then share or export them together.",
                action = { GeoButton("Create a trip", newTrip, testTag = "trips-new") },
            )
        }
        trips.forEach { s ->
            TripCard(s, active = s.trip.id == prefs.activeTripId, units = prefs.units, onOpen = { open(s.trip.id) }, onMenu = { menuFor = s.trip.id })
        }
    }

    trips.firstOrNull { it.trip.id == menuFor }?.let { s ->
        val active = s.trip.id == prefs.activeTripId
        GeoSheet(s.trip.title, onClose = { menuFor = null }, testTag = "trip-menu") {
            Section {
                ListRow(
                    if (active) "Stop adding new photos here" else "Add new photos here",
                    if (active) "New photos will not go into any trip" else "Everything you shoot goes into this trip until you change it",
                    icon = Icons.camera, testTag = "trip-active",
                    onClick = { app.prefs.update { it.copy(activeTripId = if (active) null else s.trip.id) }; menuFor = null },
                )
                ListRow("Rename", icon = Icons.edit, onClick = { menuFor = null; naming = s.trip }, testTag = "trip-rename")
                ListRow(
                    "Export map file", "KML, for Google Earth and My Maps", icon = Icons.map, testTag = "trip-export",
                    onClick = {
                        menuFor = null
                        if (!Share.mapFile(context, s.items, GeoExport.Format.Kml)) android.widget.Toast.makeText(context, "This trip has no locations to export yet", android.widget.Toast.LENGTH_LONG).show()
                    },
                )
                ListRow("Delete trip", "Photos stay in your library", icon = Icons.trash, danger = true, last = true, onClick = { menuFor = null; deleting = s.trip }, testTag = "trip-delete")
            }
        }
    }

    naming?.let { trip ->
        // Cursor after the existing name, ready to add to or delete from.
        var title by remember(trip.id) { mutableStateOf(TextFieldValue(trip.title, TextRange(trip.title.length))) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(trip.id) { focus.requestFocus() }
        val clean = title.text.trim()
        val taken = prefs.trips.any { it.id != trip.id && it.title.equals(clean, ignoreCase = true) }
        val isNew = prefs.trips.none { it.id == trip.id }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (isNew) "New trip" else "Rename trip", style = Geo.t.title) },
            text = {
                OutlinedTextField(
                    title, { if (it.text.length <= MAX_TITLE) title = it }, singleLine = true, label = { Text("Trip name") }, isError = taken,
                    supportingText = if (taken) ({ Text("You already have a trip with this name.") }) else null,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("trip-name"),
                )
            },
            confirmButton = {
                TextButton(enabled = clean.isNotEmpty() && !taken, onClick = {
                    app.prefs.update { p ->
                        val named = trip.copy(title = clean)
                        p.copy(trips = if (p.trips.any { it.id == trip.id }) p.trips.map { if (it.id == trip.id) named else it } else p.trips + named)
                    }
                    naming = null
                }) { Text("Save", color = Geo.c.text) }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel", color = Geo.c.text) } },
            containerColor = Geo.c.surface,
        )
    }

    deleting?.let { trip ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${trip.title}”?", style = Geo.t.title) },
            text = { Text("Only the trip is removed. Its photos and videos stay in your library.", style = Geo.t.body) },
            confirmButton = {
                TextButton(onClick = {
                    app.captures.unfileTrip(trip.id)
                    app.prefs.update { p -> p.copy(trips = p.trips.filterNot { it.id == trip.id }, activeTripId = p.activeTripId.takeIf { it != trip.id }) }
                    deleting = null
                }) { Text("Delete trip", color = Geo.c.danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel", color = Geo.c.text) } },
            containerColor = Geo.c.surface,
        )
    }
}

@Composable
private fun TripCard(s: Captures.TripSummary, active: Boolean, units: DistanceUnit, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = Geo.c
    val shape = RoundedCornerShape(Radius.xl)
    Row(
        Modifier.fillMaxWidth().padding(bottom = Space.md).clip(shape).background(c.surface).border(if (active) 1.5.dp else 0.5.dp, if (active) c.highlight else c.border, shape)
            .clickable(onClickLabel = "Open ${s.trip.title}", onClick = onOpen).padding(Space.md).testTag("trip-${s.trip.title}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(Radius.lg)).background(c.surfaceVariant), contentAlignment = Alignment.Center) {
            val file = s.cover?.let { it.thumbUri ?: if (it.kind == MediaKind.Photo) it.uri else null }?.let { CaptureRepository.fileOf(it) }
            if (file != null) AsyncImage(file, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else GeoIconView(Icons.folder, 26.dp, c.textMuted)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(s.trip.title, style = Geo.t.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (s.items.isEmpty()) "No photos yet" else dates(s), style = Geo.t.caption)
            if (s.items.isNotEmpty()) Text(facts(s, units), style = Geo.t.caption, maxLines = 2)
            if (active) Text("New photos go here", style = Geo.t.caption.copy(color = c.text))
        }
        GeoIconButton(Icons.tune, "Options for ${s.trip.title}", onMenu, testTag = "trip-options-${s.trip.title}")
    }
}

private fun dates(s: Captures.TripSummary): String {
    val last = s.items.first().let { formatCaptureTime(it.capturedAt, it.tzOffsetMinutes, time = false) }
    val first = s.items.last().let { formatCaptureTime(it.capturedAt, it.tzOffsetMinutes, time = false) }
    return if (first == last) last else "$first – $last"
}

private fun facts(s: Captures.TripSummary, units: DistanceUnit): String = listOfNotNull(
    "${s.items.size} ${if (s.items.size == 1) "item" else "items"}",
    if (s.places > 0) "${s.places} ${if (s.places == 1) "place" else "places"}" else null,
    // Below this it's GPS noise, not travel.
    if (s.distanceM >= 100) "${GeoMath.formatDistance(s.distanceM, units)} between stops" else null,
).joinToString(" · ")
