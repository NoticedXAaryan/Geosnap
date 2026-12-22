package com.geosnap.app.feature.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.geosnap.app.BuildConfig
import com.geosnap.app.LocalApp
import com.geosnap.app.Routes
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.DetailScreen
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoChip
import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.ListRow
import com.geosnap.app.core.design.LogoMark
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Section
import com.geosnap.app.core.design.SegOption
import com.geosnap.app.core.design.Segmented
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.ToggleRow
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.logic.PermissionState
import com.geosnap.app.core.logic.StampInput
import com.geosnap.app.core.logic.StampOptions
import com.geosnap.app.core.logic.buildStamp
import com.geosnap.app.core.data.StorageUsage
import com.geosnap.app.core.media.BackupRunner
import com.geosnap.app.core.media.Share
import com.geosnap.app.core.model.Appearance
import com.geosnap.app.core.model.CameraAspect
import com.geosnap.app.core.model.CaptureMode
import com.geosnap.app.core.model.CoordFormat
import com.geosnap.app.core.model.DistanceUnit
import com.geosnap.app.core.model.FixStatus
import com.geosnap.app.core.model.LibrarySaveMode
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.MapStyle
import com.geosnap.app.core.model.OverlayPosition
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.PhotoQuality
import com.geosnap.app.core.model.PlaceSource
import com.geosnap.app.core.model.ResolvedPlace
import com.geosnap.app.core.model.StampSize
import com.geosnap.app.core.model.StartScreen
import com.geosnap.app.core.model.TimeFormat
import com.geosnap.app.core.model.Weather
import com.geosnap.app.core.map.MapProvider
import com.geosnap.app.feature.home.UpdateDialog
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

private val STYLES = listOf(OverlayStyle.Map to "Map card", OverlayStyle.Pill to "Pill", OverlayStyle.Card to "Card", OverlayStyle.Bold to "Bold", OverlayStyle.Compact to "Compact", OverlayStyle.Minimal to "Minimal")

/** Settings pages, one per topic. The home page lists them with a one-line summary each. */
enum class SettingsPage(val route: String, val title: String) {
    Camera("camera", "Camera"),
    Stamp("stamp", "Stamp"),
    Saving("saving", "Saving & trips"),
    Storage("storage", "Storage & backup"),
    Location("location", "Location & privacy"),
    Maps("maps", "Maps & units"),
    General("general", "Look & feel"),
    About("about", "About GeoSnap");
    companion object { fun of(route: String?) = entries.firstOrNull { it.route == route } }
}

private val TileYellow = Color(0xFFFFE33B)
private val TileCoral = Color(0xFFF7A58A)
private val TileGreen = Color(0xFF9DD59A)
private val TileBlue = Color(0xFF9CC3F5)
private val TileLilac = Color(0xFFC6B5F2)
private val TileSand = Color(0xFFE9DFC8)

/** Settings home: who you are on (version + updates), support, then topics grouped the way people think about them. */
@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val permission by app.location.permission.collectAsStateWithLifecycle()
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val open = { page: SettingsPage -> nav.navigate("${Routes.SETTINGS}/${page.route}") }

    DetailScreen("Settings", onBack = { nav.popBackStack() }, testTag = "settings-screen") {
        AppCard()
        SupportCard { nav.navigate(Routes.SUPPORT) }

        Group("Taking photos") {
            NavRow(Icons.camera, TileYellow, "Camera", "${aspectLabel(p.cameraAspect)} · ${if (p.photoQuality == PhotoQuality.Max) "best quality" else "space-saving"} · opens in ${p.defaultMode.name.lowercase()}", "settings-camera") { open(SettingsPage.Camera) }
            NavRow(Icons.stamp, TileCoral, "Stamp", "${STYLES.first { it.first == p.overlayStyle }.second} · ${p.stampSize.name.lowercase()} · ${p.overlayPosition.name.lowercase()}", "settings-stamp") { open(SettingsPage.Stamp) }
            NavRow(Icons.folder, TileSand, "Saving & trips", "${when (p.librarySave) { LibrarySaveMode.Stamped -> "Album gets the stamped copy"; LibrarySaveMode.Original -> "Album gets the original"; LibrarySaveMode.Off -> "Kept in GeoSnap only" }} · ${p.trips.find { it.id == p.activeTripId }?.title ?: "no trip"}", "settings-saving") { open(SettingsPage.Saving) }
            NavRow(Icons.download, TileBlue, "Storage & backup", "Back up, restore and recently deleted", "settings-storage", last = true) { open(SettingsPage.Storage) }
        }
        Group("Location") {
            NavRow(Icons.shield, TileGreen, "Location & privacy", "${if (permission == PermissionState.Granted) "Location on" else "Location off"} · ${if (p.onlineLookup) "addresses looked up online" else "offline only"}", "settings-privacy") { open(SettingsPage.Location) }
            NavRow(Icons.map, TileBlue, "Maps & units", "${mapLabel(p.mapStyle)} · ${if (p.units == DistanceUnit.Metric) "metres" else "feet"}", "settings-maps", last = true) { open(SettingsPage.Maps) }
        }
        Group("App") {
            NavRow(Icons.palette, TileLilac, "Look & feel", "${when (p.appearance) { Appearance.System -> "Match phone"; Appearance.Dark -> "Dark"; Appearance.Light -> "Light" }} · opens ${if (p.startScreen == StartScreen.Camera) "camera" else "Photos"} · haptics ${if (p.haptics) "on" else "off"}", "settings-general") { open(SettingsPage.General) }
            NavRow(Icons.lock, TileSand, "Permissions", "Camera, location, microphone", "settings-permissions") { nav.navigate(Routes.PERMISSIONS) }
            NavRow(Icons.info, TileYellow, "About GeoSnap", "Version ${BuildConfig.VERSION_NAME} · ${captures.size} captures", "settings-about", last = true) { open(SettingsPage.About) }
        }
    }
}

/** A topic page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPageScreen(nav: NavHostController, page: SettingsPage) {
    val app = LocalApp.current
    val context = LocalContext.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val permission by app.location.permission.collectAsStateWithLifecycle()
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val up = app.prefs::update
    val scope = rememberCoroutineScope()
    var choosingTrip by remember { mutableStateOf(false) }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> app.location.onPermissionResult(r.values.any { it }) }
    LaunchedEffect(p.onlineLookup) { app.location.onlineLookup = p.onlineLookup }
    var logo by remember { mutableStateOf(app.saver.renderer.logo) }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bmp = app.logos.save(uri)
            if (bmp != null) { app.saver.renderer.logo = bmp; logo = bmp; up { it.copy(stampShowLogo = true) } }
        }
    }

    DetailScreen(page.title, onBack = { nav.popBackStack() }, testTag = "settings-page-${page.route}") {
        when (page) {
            SettingsPage.Camera -> {
                Group("Photos", footer = "Best quality keeps every detail; space-saving files are about half the size.") {
                    Choice("Shape") { Segmented(p.cameraAspect, listOf(SegOption(CameraAspect.Full, "3:4"), SegOption(CameraAspect.Wide, "9:16"), SegOption(CameraAspect.Square, "1:1")), { v -> up { it.copy(cameraAspect = v) } }, testTagPrefix = "camera-aspect") }
                    Choice("Quality", last = true) { Segmented(p.photoQuality, listOf(SegOption(PhotoQuality.Max, "Best"), SegOption(PhotoQuality.Balanced, "Space-saving")), { v -> up { it.copy(photoQuality = v) } }, testTagPrefix = "photo-quality") }
                }
                Group("When the camera opens") {
                    Choice("Start in", last = true) { Segmented(p.defaultMode, listOf(SegOption(CaptureMode.Photo, "Photo"), SegOption(CaptureMode.Video, "Video")), { v -> up { it.copy(defaultMode = v) } }, testTagPrefix = "default-mode") }
                }
                Group("Viewfinder") {
                    ToggleRow("Grid lines", p.cameraGrid, { v -> up { it.copy(cameraGrid = v) } }, description = "Rule-of-thirds guide for straight horizons", icon = Icons.grid)
                    ToggleRow("Show the stamp while framing", p.cameraShowStamp, { v -> up { it.copy(cameraShowStamp = v) } }, description = "See exactly what will be on the photo", icon = Icons.stamp)
                    ToggleRow("Mirror selfies", p.mirrorFront, { v -> up { it.copy(mirrorFront = v) } }, description = "Front-camera photos look like a mirror", icon = Icons.flip, testTag = "settings-mirror", last = true)
                }
                Group("Sound") {
                    ToggleRow("Shutter sound", p.shutterSound, { v -> up { it.copy(shutterSound = v) } }, description = "Some countries always play it", icon = Icons.camera, testTag = "settings-shutter-sound")
                    ToggleRow("Record sound with video", p.recordAudio, { v -> up { it.copy(recordAudio = v) } }, icon = Icons.mic, last = true)
                }
            }

            SettingsPage.Stamp -> {
                Box(Modifier.padding(bottom = Space.lg)) { StampPreview() }
                Group("Style") {
                    FlowRow(Modifier.padding(Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        STYLES.forEach { (v, l) -> GeoChip(l, selected = p.overlayStyle == v, onClick = { up { it.copy(overlayStyle = v) } }, testTag = "overlay-style-${v.name.lowercase()}") }
                    }
                }
                Group("Layout") {
                    Choice("Position") { Segmented(p.overlayPosition, listOf(SegOption(OverlayPosition.Left, "Left"), SegOption(OverlayPosition.Center, "Centre"), SegOption(OverlayPosition.Right, "Right")), { v -> up { it.copy(overlayPosition = v) } }, testTagPrefix = "overlay-position") }
                    Choice("Size", last = true) { Segmented(p.stampSize, listOf(SegOption(StampSize.Small, "Small"), SegOption(StampSize.Medium, "Medium"), SegOption(StampSize.Large, "Large")), { v -> up { it.copy(stampSize = v) } }, testTagPrefix = "stamp-size") }
                }
                Group("What's on it") {
                    ToggleRow("Address", p.stampShowAddress, { v -> up { it.copy(stampShowAddress = v) } }, icon = Icons.pin, testTag = "stamp-address")
                    if (p.overlayStyle == OverlayStyle.Map) ToggleRow("Mini map", p.stampShowMap, { v -> up { it.copy(stampShowMap = v) } }, icon = Icons.map, testTag = "stamp-map")
                    ToggleRow("Coordinates", p.stampShowCoordinates, { v -> up { it.copy(stampShowCoordinates = v) } }, icon = Icons.locate, testTag = "stamp-coordinates")
                    ToggleRow("Date and time", p.stampShowTime, { v -> up { it.copy(stampShowTime = v) } }, icon = Icons.calendar, testTag = "stamp-time")
                    ToggleRow("Weather", p.stampShowWeather, { v -> up { it.copy(stampShowWeather = v) } }, description = if (p.onlineLookup) "From Open-Meteo at the moment you shoot" else "Needs online lookup (Location & privacy)", icon = Icons.partlySunny, testTag = "stamp-weather", last = !p.stampShowWeather)
                    if (p.stampShowWeather) {
                        FlowRow(Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            GeoChip("Temperature", selected = p.stampShowTemperature, onClick = { up { it.copy(stampShowTemperature = !it.stampShowTemperature) } }, icon = Icons.thermometer, testTag = "stamp-weather-temp")
                            GeoChip("Sky", selected = p.stampShowCondition, onClick = { up { it.copy(stampShowCondition = !it.stampShowCondition) } }, icon = Icons.sunny, testTag = "stamp-weather-sky")
                            GeoChip("Wind", selected = p.stampShowWind, onClick = { up { it.copy(stampShowWind = !it.stampShowWind) } }, icon = Icons.wind, testTag = "stamp-weather-wind")
                            GeoChip("Humidity", selected = p.stampShowHumidity, onClick = { up { it.copy(stampShowHumidity = !it.stampShowHumidity) } }, icon = Icons.water, testTag = "stamp-weather-humidity")
                        }
                    }
                }
                Group("Format") {
                    Choice("Coordinates") { Segmented(p.coordFormat, listOf(SegOption(CoordFormat.Decimal, "18.5204°"), SegOption(CoordFormat.Dms, "18°31'13\"")), { v -> up { it.copy(coordFormat = v) } }, testTagPrefix = "coord-format") }
                    Choice("Clock", last = true) { Segmented(p.timeFormat, listOf(SegOption(TimeFormat.Auto, "Like phone"), SegOption(TimeFormat.H12, "12-hour"), SegOption(TimeFormat.H24, "24-hour")), { v -> up { it.copy(timeFormat = v) } }, testTagPrefix = "time-format") }
                }
                Group("Your logo", footer = "A company or personal logo, shown inside the stamp on photos and videos.") {
                    Row(Modifier.fillMaxWidth().padding(Space.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(Radius.md)).background(Geo.c.surfaceVariant), contentAlignment = Alignment.Center) {
                            val l = logo
                            if (l != null) androidx.compose.foundation.Image(l.asImageBitmap(), "Your logo", Modifier.fillMaxSize().padding(6.dp))
                            else GeoIconView(Icons.photo, 22.dp, Geo.c.textMuted)
                        }
                        Text(if (logo != null) "Logo added" else "No logo yet", style = Geo.t.label, modifier = Modifier.weight(1f))
                        GeoButton(if (logo != null) "Change" else "Add logo", { logoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, compact = true, variant = ButtonVariant.Tonal, testTag = "stamp-logo-pick")
                    }
                    if (logo != null) {
                        ToggleRow("Show logo on the stamp", p.stampShowLogo, { v -> up { it.copy(stampShowLogo = v) } }, testTag = "stamp-logo")
                        ListRow("Remove logo", danger = true, icon = Icons.trash, onClick = { app.logos.clear(); app.saver.renderer.logo = null; logo = null; up { it.copy(stampShowLogo = false) } }, last = true, testTag = "stamp-logo-remove")
                    }
                }
                Group("Videos") {
                    ToggleRow("Stamp videos too", p.stampVideos, { v -> up { it.copy(stampVideos = v) } }, description = "Adds the stamp to each video after you stop recording", icon = Icons.video, testTag = "stamp-videos", last = true)
                }
            }

            SettingsPage.Saving -> {
                Group("Phone album", footer = "GeoSnap always keeps the untouched original inside the app. This decides what also goes to your phone's GeoSnap album. Files are named after the place, like Colaba_2026-12-06_14-05.jpg.") {
                    Choice("Save to album", last = true) { Segmented(p.librarySave, listOf(SegOption(LibrarySaveMode.Stamped, "With stamp"), SegOption(LibrarySaveMode.Original, "Original"), SegOption(LibrarySaveMode.Off, "Don't save")), { v -> up { it.copy(librarySave = v) } }, testTagPrefix = "library-save") }
                }
                Group("Trips", footer = "New photos and videos go into this trip until you change it.") {
                    ListRow("File new captures under", p.trips.find { it.id == p.activeTripId }?.title ?: "No trip", icon = Icons.layers, onClick = { choosingTrip = true }, testTag = "settings-active-trip")
                    ListRow("Manage trips", if (p.trips.isEmpty()) "Create your first trip" else "Rename, export or delete ${p.trips.size} ${if (p.trips.size == 1) "trip" else "trips"}", icon = Icons.folder, onClick = { nav.navigate(Routes.TRIPS) }, last = true, testTag = "settings-manage-trips")
                }
                Group("Your records") {
                    ListRow("Export all records", if (captures.isEmpty()) "Nothing to export yet" else "CSV of ${captures.size} captures: place, coordinates, time, notes", icon = Icons.export, onClick = { if (captures.isNotEmpty()) Share.csv(context, captures, p.trips.associate { it.id to it.title }) }, last = true, testTag = "settings-export")
                }
                if (choosingTrip) TripPicker(p.trips, p.activeTripId, "Trip for new captures", { choosingTrip = false }) { trip ->
                    up { old -> old.copy(trips = (old.trips + listOfNotNull(trip)).distinctBy { it.id }, activeTripId = trip?.id) }
                    choosingTrip = false
                }
            }

            SettingsPage.Storage -> StoragePage(nav)

            SettingsPage.Location -> {
                Group("Location access") {
                    ListRow(
                        "Location",
                        when (permission) { PermissionState.Granted -> "Allowed while using GeoSnap"; PermissionState.Denied -> "Off. Tap to open Android settings"; else -> "Not set. Tap to allow" },
                        icon = Icons.pin,
                        onClick = {
                            if (permission == PermissionState.Denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                            else locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        last = true, testTag = "settings-location",
                    )
                }
                Group(
                    "Online lookups",
                    footer = if (p.onlineLookup) "Only coordinates are sent: to OpenStreetMap for the address and nearby places, Open-Meteo for weather, and map servers for tiles. Photos never leave your phone."
                    else "Nothing is sent. Addresses come from your phone's built-in geocoder; no weather, place names or map tiles.",
                ) {
                    ToggleRow("Look up addresses and places", p.onlineLookup, { v -> up { it.copy(onlineLookup = v) } }, icon = Icons.globe, testTag = "settings-online-lookup", last = true)
                }
                Group("What GeoSnap never does") {
                    Fact(Icons.shield, "No account, no ads, no analytics")
                    Fact(Icons.photo, "Photos are never uploaded")
                    Fact(Icons.locate, "Location is used only while the camera is open", last = true)
                }
            }

            SettingsPage.Maps -> {
                Group("Map") {
                    Choice("Style", last = true) {
                        Segmented(if (MapProvider.supported(p.mapStyle)) p.mapStyle else MapStyle.Standard, MapProvider.styles().map { SegOption(it, mapLabel(it)) }, { v -> up { it.copy(mapStyle = v) } }, testTagPrefix = "map-style")
                    }
                }
                Group("Units", footer = "Used for GPS accuracy and distances.") {
                    Choice("Distance", last = true) { Segmented(p.units, listOf(SegOption(DistanceUnit.Metric, "Metres"), SegOption(DistanceUnit.Imperial, "Feet")), { v -> up { it.copy(units = v) } }, testTagPrefix = "units") }
                }
            }

            SettingsPage.General -> {
                Group("Appearance") {
                    Choice("Theme", last = true) { Segmented(p.appearance, listOf(SegOption(Appearance.System, "Like phone"), SegOption(Appearance.Light, "Light"), SegOption(Appearance.Dark, "Dark")), { v -> up { it.copy(appearance = v) } }, testTagPrefix = "appearance") }
                }
                Group("Photos", footer = "You can also pinch the photo grid to switch.") {
                    Choice("Grid", last = true) { Segmented(p.compactGrid, listOf(SegOption(false, "Large"), SegOption(true, "Compact")), { v -> up { it.copy(compactGrid = v) } }, testTagPrefix = "grid") }
                }
                Group("Opening GeoSnap", footer = "Opening straight into the camera is quickest for site work.") {
                    Choice("Open to", last = true) { Segmented(p.startScreen, listOf(SegOption(StartScreen.Photos, "Photos"), SegOption(StartScreen.Camera, "Camera")), { v -> up { it.copy(startScreen = v, openCameraOnLaunch = v == StartScreen.Camera) } }, testTagPrefix = "start-screen") }
                }
                Group("Feel") {
                    ToggleRow("Haptics", p.haptics, { v -> up { it.copy(haptics = v) } }, description = "Gentle taps when you press buttons and take photos", icon = Icons.hand, testTag = "settings-haptics", last = true)
                }
            }

            SettingsPage.About -> {
                Column(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    LogoMark(72.dp)
                    Text("GeoSnap", style = Geo.t.title)
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = Geo.t.caption)
                }
                Group("Updates") { UpdateRow(last = true) }
                Group("Project") {
                    ListRow("Website", "geospace.aaaryan.space", icon = Icons.globe, onClick = { Share.openUrl(context, "https://geospace.aaaryan.space") }, testTag = "settings-website")
                    ListRow("Source code", "Open source on GitHub", icon = Icons.github, onClick = { Share.openUrl(context, "https://github.com/NoticedXAaryan/Geosnap") }, testTag = "settings-repository")
                    ListRow("Report a problem", "Opens GitHub issues", icon = Icons.help, onClick = { Share.openUrl(context, "https://github.com/NoticedXAaryan/Geosnap/issues/new") })
                    ListRow("Share GeoSnap", "Send the download link", icon = Icons.share, onClick = { shareApp(context) }, last = true)
                }
                Group("On this phone") {
                    ListRow("Captures stored", "${captures.size}", icon = Icons.gallery, last = true)
                }
            }
        }
    }
}

/* ---------- Storage & backup ---------- */

@Composable
private fun StoragePage(nav: NavHostController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    val trash by app.captures.trash.collectAsStateWithLifecycle()
    val state by app.backups.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var measured by remember { mutableStateOf(0) }
    LaunchedEffect(captures, trash, measured) { usage = StorageUsage.measure(context, captures, trash) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) app.backups.backUp(uri) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) app.backups.restore(uri) }
    val working = state as? BackupRunner.State.Working

    Group("Backup", footer = "One ZIP with every original, stamped copy, place, note and trip. GeoSnap has no account, so this file is how you move everything to a new phone. It contains exact locations: keep it somewhere private.") {
        ListRow(
            "Back up everything", if (captures.isEmpty()) "Nothing to back up yet" else "${captures.size} ${if (captures.size == 1) "capture" else "captures"}${usage?.let { " · about ${StorageUsage.format(it.originals + it.stamped)}" } ?: ""}",
            icon = Icons.export, testTag = "storage-backup",
            onClick = if (working == null && captures.isNotEmpty()) ({ save.launch("geosnap-backup-${java.time.LocalDate.now()}.zip") }) else null,
        )
        ListRow(
            "Restore from a backup", "Adds what's missing. Nothing on this phone is replaced.", icon = Icons.download, last = true, testTag = "storage-restore",
            onClick = if (working == null) ({ pick.launch(arrayOf("application/zip", "application/octet-stream")) }) else null,
        )
        if (working != null) Column(Modifier.fillMaxWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("${working.label} Keep GeoSnap open.", style = Geo.t.caption)
            val f = working.fraction
            if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth(), color = Geo.c.highlight, trackColor = Geo.c.surfaceVariant)
            else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Geo.c.highlight, trackColor = Geo.c.surfaceVariant)
        }
        (state as? BackupRunner.State.Finished)?.let { done ->
            Row(Modifier.fillMaxWidth().padding(Space.lg).testTag("backup-result"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                GeoIconView(if (done.ok) Icons.checkCircle else Icons.info, 20.dp, if (done.ok) Geo.c.success else Geo.c.danger)
                Text(done.message, style = Geo.t.body, modifier = Modifier.weight(1f))
                GeoButton("OK", app.backups::dismiss, compact = true, variant = ButtonVariant.Text)
            }
        }
    }
    Group("On this phone") {
        val u = usage
        val size = { bytes: Long? -> if (bytes == null) "Measuring…" else StorageUsage.format(bytes) }
        ListRow("Originals", size(u?.originals), icon = Icons.photo)
        ListRow("Stamped copies", size(u?.stamped), icon = Icons.stamp)
        ListRow(
            "Recently deleted", if (trash.isEmpty()) "Empty" else "${trash.size} ${if (trash.size == 1) "item" else "items"} · ${size(u?.trash)}", icon = Icons.trash,
            onClick = { nav.navigate(Routes.TRASH) }, testTag = "storage-trash",
        )
        ListRow(
            "Clear cache", "${size(u?.cache)} · map tiles and temporary files", icon = Icons.refresh, last = true, testTag = "storage-clear-cache",
            onClick = { scope.launch { StorageUsage.clearCache(context, app.http); measured++ } },
        )
    }
}

/* ---------- Building blocks ---------- */

@Composable
private fun Group(title: String, footer: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Section(title = title, footer = footer, content = content)

/** A labelled control inside a group. */
@Composable
private fun Choice(label: String, last: Boolean = false, control: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(label, style = Geo.t.label)
        control()
    }
    if (!last) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Geo.c.border))
}

@Composable
private fun Fact(icon: GeoIcon, text: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        GeoIconView(icon, 18.dp, Geo.c.success)
        Text(text, style = Geo.t.body)
    }
    if (!last) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Geo.c.border))
}

/** Topic row: coloured icon tile, title, what it's set to now, chevron. */
@Composable
private fun NavRow(icon: GeoIcon, tile: Color, title: String, summary: String, tag: String, last: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).heightIn(min = 68.dp).padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tile), contentAlignment = Alignment.Center) { GeoIconView(icon, 20.dp, Ink) }
        Column(Modifier.weight(1f)) {
            Text(title, style = Geo.t.label)
            Text(summary, style = Geo.t.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        GeoIconView(Icons.chevronRight, 18.dp, Geo.c.textFaint)
    }
    if (!last) Box(Modifier.fillMaxWidth().padding(start = 72.dp).height(0.5.dp).background(Geo.c.border))
}

/** Top card: the app, its version, and updates in one place. */
@Composable
private fun AppCard() {
    Column(
        Modifier.fillMaxWidth().padding(top = Space.sm, bottom = Space.md).clip(RoundedCornerShape(Radius.xl)).background(Geo.c.surface)
            .border(0.5.dp, Geo.c.border, RoundedCornerShape(Radius.xl)),
    ) {
        Row(Modifier.fillMaxWidth().padding(Space.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            LogoMark(52.dp)
            Column(Modifier.weight(1f)) {
                Text("GeoSnap", style = Geo.t.heading)
                Text("Version ${BuildConfig.VERSION_NAME}", style = Geo.t.caption)
            }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Geo.c.border))
        UpdateRow(last = true)
    }
}

/** Check for updates; when one is out, open the update pop-up. */
@Composable
private fun UpdateRow(last: Boolean) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release by app.updates.available.collectAsStateWithLifecycle()
    var status by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    val r = release
    ListRow(
        label = if (r != null) "GeoSnap ${r.versionName} is available" else "Check for updates",
        value = when { r != null -> "Tap to see what's new and update"; checking -> "Checking…"; else -> status ?: "Updates are checked each time you open GeoSnap" },
        icon = if (r != null) Icons.upgrade else Icons.refresh,
        onClick = {
            when {
                r != null -> showDialog = true
                !app.updates.configured -> Share.openUrl(context, "https://geospace.aaaryan.space/downloads/")
                !checking -> scope.launch {
                    checking = true
                    val reached = app.updates.check()
                    checking = false
                    status = if (!reached) "Couldn't reach GitHub. Check your connection and tap to retry." else if (app.updates.available.value == null) "You're on the latest version" else null
                    if (app.updates.available.value != null) showDialog = true
                }
            }
        },
        last = last,
        testTag = "settings-updates",
        right = if (checking) ({ CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Geo.c.highlight) }) else if (r != null) ({
            Box(Modifier.clip(RoundedCornerShape(50)).background(TileYellow).padding(horizontal = 12.dp, vertical = 6.dp)) { Text("Update", style = Geo.t.label.copy(color = Ink)) }
        }) else null,
    )
    if (showDialog) UpdateDialog(forceShow = true, onClosed = { showDialog = false })
}

/** Support entry: brand yellow, the GeoSnap mark with a heart. */
@Composable
private fun SupportCard(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = Space.xl).springPress(onClick = onClick, scaleTo = 0.98f, label = "Support GeoSnap").clip(RoundedCornerShape(Radius.xl))
            .background(SignalYellow).padding(Space.lg).testTag("support-link"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        SupportMark(44.dp)
        Column(Modifier.weight(1f)) {
            Text("Support GeoSnap", style = Geo.t.label.copy(color = Ink))
            Text("Free, no ads. Chip in or spread the word.", style = Geo.t.caption.copy(color = Ink.copy(alpha = .72f)))
        }
        GeoIconView(Icons.chevronRight, 18.dp, Ink)
    }
}

private fun aspectLabel(a: CameraAspect) = when (a) { CameraAspect.Full -> "3:4"; CameraAspect.Wide -> "9:16"; CameraAspect.Square -> "1:1" }

private fun mapLabel(m: MapStyle) = when (m) { MapStyle.Standard -> "Standard"; MapStyle.Topo -> if (MapProvider.google) "Terrain" else "Topographic"; MapStyle.Satellite -> "Satellite" }

/** Live stamp preview on a sample scene, drawn by the same renderer as the photos. */
@Composable
private fun StampPreview() {
    val app = LocalApp.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val now = remember { Instant.now() }
    val sample = remember(p) {
        val fix = LocationFix(18.9217, 72.8331, 6.0, null, now.toString())
        val place = ResolvedPlace("Taj Mahal Palace, Mumbai", "Taj Mahal Palace, Apollo Bandar, Mumbai, Mumbai City District, Maharashtra 400001", "Mumbai", null, null, PlaceSource.Device, now.toString(), 18.9217, 72.8331)
        val tz = ZoneId.systemDefault().rules.getOffset(now).totalSeconds / 60
        buildStamp(StampInput(fix, FixStatus.Fresh, place, null, now.toString(), tz, Weather(27, 58, 8, 1)), StampOptions.from(p))
    }
    var tiles by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(p.mapStyle, p.onlineLookup, p.overlayStyle) {
        tiles = if (p.onlineLookup && p.overlayStyle == OverlayStyle.Map) app.saver.renderer.loadTiles(app.http, 18.9217, 72.8331, p.mapStyle) else null
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        // A portrait photo, as most shots are, so the stamp shows at its real proportions.
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.xl)).background(Geo.c.surface).padding(Space.lg), contentAlignment = Alignment.Center) {
        Box(Modifier.height(340.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(Radius.md)).semantics { contentDescription = "Preview of your stamp with example data" }) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(0f to Color(0xFF8DA9C4), 0.62f to Color(0xFFB9C9D6), 0.62f to Color(0xFF5E6B4E), 1f to Color(0xFF4A563D)))
                drawIntoCanvas { app.saver.renderer.draw(it.nativeCanvas, size.width, size.height, sample, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle) }
            }
            Text("Preview", style = Geo.t.caption.copy(color = Color.White), modifier = Modifier.align(Alignment.TopStart).padding(Space.sm).clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        }
    }
}
