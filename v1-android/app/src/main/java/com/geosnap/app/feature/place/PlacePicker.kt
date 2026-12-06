package com.geosnap.app.feature.place

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.geosnap.app.LocalApp
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.GeoTextField
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.geo.Venue
import com.geosnap.app.core.geo.VenuePick
import com.geosnap.app.core.logic.AddressFormat
import com.geosnap.app.core.model.PlaceSource
import com.geosnap.app.core.model.ResolvedPlace
import kotlin.math.roundToInt

/** What the picker can hand back. Venue and street choices carry a full, fix-checked place. */
sealed interface PlaceChoice {
    data class AtVenue(val venue: Venue, val place: ResolvedPlace) : PlaceChoice
    data class Street(val place: ResolvedPlace) : PlaceChoice
    data object Automatic : PlaceChoice
    data object CoordinatesOnly : PlaceChoice
    data object Hidden : PlaceChoice
    data class OwnLabel(val label: String) : PlaceChoice
}

enum class PickerSelected { Automatic, Venue, Street, Coordinates, Hidden, Custom }

/**
 * Choose where a photo was taken — honestly. Only venues the GPS accuracy circle reaches can be chosen;
 * farther ones are listed with their distance but can't be picked. Every choice keeps the full address.
 */
@Composable
fun PlacePicker(
    latitude: Double,
    longitude: Double,
    accuracyM: Double?,
    base: ResolvedPlace?,
    selected: PickerSelected,
    selectedVenue: String?,
    live: Boolean,
    allowHideAndCoordinates: Boolean,
    allowOwnLabel: Boolean = true,
    currentLabel: String?,
    onChoice: (PlaceChoice) -> Unit,
) {
    val app = LocalApp.current
    var venues by remember(latitude, longitude) { mutableStateOf<List<Pair<Venue, Boolean>>?>(null) }
    var showFar by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(currentLabel.orEmpty()) }
    LaunchedEffect(latitude, longitude, accuracyM) {
        venues = VenuePick.rank(app.location.nearbyVenues(latitude, longitude, accuracyM), latitude, longitude, accuracyM)
    }
    val acc = accuracyM?.roundToInt()
    val tooLoose = accuracyM == null || accuracyM > VenuePick.MAX_ACCURACY_FOR_VENUE_M
    val reachable = venues.orEmpty().filter { it.second }.map { it.first }
    val far = venues.orEmpty().filterNot { it.second }.map { it.first }.take(8)
    val source = if (app.placeLookup.places.available) PlaceSource.Google else PlaceSource.Nominatim

    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        // The fix decides what can be chosen; say so up front.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Geo.c.surfaceVariant).padding(Space.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            GeoIconView(Icons.locate, 22.dp, if (tooLoose) Geo.c.warning else Geo.c.success)
            Column(Modifier.weight(1f)) {
                Text(if (acc != null) "GPS fix ±$acc m" else "GPS accuracy unknown", style = Geo.t.label)
                Text(
                    when {
                        tooLoose && live -> "Too loose to confirm a building. Step outside or wait a few seconds."
                        tooLoose -> "This photo's fix was too loose to confirm a building. Use the street, or your own label."
                        else -> "You can choose places your fix reaches."
                    },
                    style = Geo.t.caption,
                )
            }
        }

        Section("You're here")
        when {
            venues == null -> Row(Modifier.padding(Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Geo.c.highlight)
                Text("Looking for places around you…", style = Geo.t.caption)
            }
            reachable.isEmpty() -> Text(if (tooLoose) "No building can be confirmed with this fix." else "No named place inside your fix.", style = Geo.t.caption, modifier = Modifier.padding(horizontal = Space.sm))
            else -> reachable.take(6).forEach { v ->
                val place = app.placeLookup.venuePlace(v, base, latitude, longitude, source)
                Choice(
                    icon = Icons.pin,
                    title = v.name,
                    badge = if (v.distanceM < 1) "Inside" else "${v.distanceM.roundToInt()} m",
                    subtitle = place.address,
                    selected = selected == PickerSelected.Venue && selectedVenue == v.name || selected == PickerSelected.Automatic && base?.venue == v.name,
                    tag = "place-venue-${v.name.hashCode()}",
                ) { onChoice(PlaceChoice.AtVenue(v, place)) }
            }
        }

        if (base != null) {
            val parts = base.parts
            val streetPlace = base.copy(
                label = AddressFormat.label(null, parts).ifEmpty { base.label },
                address = AddressFormat.full(null, parts).ifEmpty { base.address },
                venue = null, venueDistanceM = null,
            )
            Choice(Icons.map, "Street address", null, streetPlace.address, selected == PickerSelected.Street, "place-option-street") { onChoice(PlaceChoice.Street(streetPlace)) }
        }

        if (far.isNotEmpty()) {
            Text(
                if (showFar) "Hide places out of reach" else "Places out of reach (${far.size})",
                style = Geo.t.label.copy(color = Geo.c.textMuted),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showFar = !showFar }.padding(Space.sm).testTag("place-far-toggle"),
            )
            AnimatedVisibility(showFar) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    far.forEach { v ->
                        Row(Modifier.fillMaxWidth().alpha(.55f).padding(horizontal = Space.sm, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
                            GeoIconView(Icons.pin, 18.dp, Geo.c.textFaint)
                            Column(Modifier.weight(1f)) {
                                Text(v.name, style = Geo.t.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${v.distanceM.roundToInt()} m away — your fix doesn't reach it", style = Geo.t.caption)
                            }
                        }
                    }
                }
            }
        }

        if (allowHideAndCoordinates) {
            Section("Other")
            Choice(Icons.globe, "Coordinates only", null, "No place name on the stamp", selected == PickerSelected.Coordinates, "place-option-coordinates") { onChoice(PlaceChoice.CoordinatesOnly) }
            Choice(Icons.eyeOff, "Hide location", null, "Not shown on the stamp, map or exports", selected == PickerSelected.Hidden, "place-option-hidden") { onChoice(PlaceChoice.Hidden) }
        } else if (selected != PickerSelected.Automatic) {
            GeoButton("Let GeoSnap choose", { onChoice(PlaceChoice.Automatic) }, variant = ButtonVariant.Text, modifier = Modifier.fillMaxWidth(), testTag = "place-automatic")
        }

        if (!allowOwnLabel) return@Column
        Section("Your own label")
        GeoTextField(label, { if (it.length <= 60) label = it }, label = "Label", placeholder = "e.g. Site B, north gate", testTag = "place-custom-input")
        Text("Shown as your label. The measured address stays underneath.", style = Geo.t.caption, modifier = Modifier.padding(horizontal = Space.xs))
        GeoButton("Use my label", { onChoice(PlaceChoice.OwnLabel(label.trim())) }, icon = Icons.check, enabled = label.isNotBlank(), variant = ButtonVariant.Tonal, modifier = Modifier.fillMaxWidth(), testTag = "place-custom-save")
    }
}

@Composable
private fun Section(text: String) {
    Text(text, style = Geo.t.overline, modifier = Modifier.padding(top = Space.md, start = Space.xs))
}

@Composable
private fun Choice(icon: GeoIcon, title: String, badge: String?, subtitle: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(Radius.lg)).background(if (selected) c.primaryContainer else c.surface)
            .border(1.5.dp, if (selected) c.primary else c.border, RoundedCornerShape(Radius.lg)).clickable(role = Role.RadioButton, onClick = onClick).padding(Space.md)
            .testTag(tag).semantics { contentDescription = "$title. $subtitle"; stateDescription = if (selected) "Selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        GeoIconView(icon, 20.dp, if (selected) c.primary else c.textMuted)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(title, style = Geo.t.label, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (badge != null) Box(Modifier.clip(RoundedCornerShape(50)).background(if (badge == "Inside") Color(0xFF34643D) else c.surfaceVariant).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text(badge, style = Geo.t.caption.copy(color = if (badge == "Inside") Color.White else c.text))
                }
            }
            Text(subtitle, style = Geo.t.caption, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (selected) GeoIconView(Icons.checkCircle, 20.dp, c.primary, filled = true)
    }
}
