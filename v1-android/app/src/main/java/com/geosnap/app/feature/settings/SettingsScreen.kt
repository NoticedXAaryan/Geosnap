package com.geosnap.app.feature.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.geosnap.app.BuildConfig
import com.geosnap.app.LocalApp
import com.geosnap.app.Routes
import com.geosnap.app.core.design.Brand
import com.geosnap.app.core.design.DetailScreen
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoChip
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.ListRow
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
import java.time.Instant
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.GeoButton
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import java.time.ZoneId

private val STYLES = listOf(OverlayStyle.Map to "Map card", OverlayStyle.Pill to "Pill", OverlayStyle.Card to "Card", OverlayStyle.Bold to "Bold", OverlayStyle.Compact to "Compact", OverlayStyle.Minimal to "Minimal")

/** Settings: Support at the top, then sections that collapse to a one-line summary of what they're set to. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val permission by app.location.permission.collectAsStateWithLifecycle()
    val captures by app.captures.captures.collectAsStateWithLifecycle()
    var choosingTrip by remember { mutableStateOf(false) }
    val up = app.prefs::update
    val release by app.updates.available.collectAsStateWithLifecycle()
    val updateScope = androidx.compose.runtime.rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf("v${BuildConfig.VERSION_NAME}") }
    var checkingUpdate by remember { mutableStateOf(false) }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> app.location.onPermissionResult(r.values.any { it }) }
    LaunchedEffect(p.onlineLookup) { app.location.onlineLookup = p.onlineLookup }
    var logo by remember { mutableStateOf(app.saver.renderer.logo) }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) updateScope.launch {
            val bmp = app.logos.save(uri)
            if (bmp != null) { app.saver.renderer.logo = bmp; logo = bmp; up { it.copy(stampShowLogo = true) } }
        }
    }

    DetailScreen("Settings", onBack = { nav.popBackStack() }, testTag = "settings-screen") {
        Box(Modifier.padding(top = Space.sm, bottom = Space.lg)) { SupportCard { nav.navigate(Routes.SUPPORT) } }

        ListRow("File new captures under", p.trips.find { it.id == p.activeTripId }?.title ?: "Unfiled", icon = Icons.layers, onClick = { choosingTrip = true }, testTag = "settings-active-trip")
        if (choosingTrip) TripPicker(p.trips, p.activeTripId, "Trip for new captures", { choosingTrip = false }) { trip ->
            up { old -> old.copy(trips = (old.trips + listOfNotNull(trip)).distinctBy { it.id }, activeTripId = trip?.id) }
            choosingTrip = false
        }

        Section(collapsible = true, defaultOpen = false, icon = Icons.layers, title = "Start screen", summary = if (p.startScreen == StartScreen.Camera) "Opens the camera" else "Opens Photos", testTag = "settings-start") {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Segmented(p.startScreen, listOf(SegOption(StartScreen.Photos, "Photos"), SegOption(StartScreen.Camera, "Camera")), { v -> up { it.copy(startScreen = v, openCameraOnLaunch = v == StartScreen.Camera) } }, testTagPrefix = "start-screen")
                Text("What GeoSnap shows when you open it.", style = Geo.t.caption)
            }
        }

        Section(collapsible = true, icon = Icons.palette, title = "Appearance", summary = when (p.appearance) { Appearance.System -> "Match phone"; Appearance.Dark -> "Dark"; Appearance.Light -> "Light" }, testTag = "settings-appearance") {
            Box(Modifier.padding(Space.lg)) {
                Segmented(p.appearance, listOf(SegOption(Appearance.System, "System"), SegOption(Appearance.Light, "Light"), SegOption(Appearance.Dark, "Dark")), { v -> up { it.copy(appearance = v) } }, testTagPrefix = "appearance")
            }
        }

        Section(
            collapsible = true, icon = Icons.stamp, title = "Stamp",
            summary = "${STYLES.first { it.first == p.overlayStyle }.second} · ${p.stampSize.name.lowercase()} · ${if (p.coordFormat == CoordFormat.Dms) "DMS" else "decimal"}",
            testTag = "settings-stamp",
        ) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                StampPreview()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    STYLES.forEach { (v, l) -> GeoChip(l, selected = p.overlayStyle == v, onClick = { up { it.copy(overlayStyle = v) } }, testTag = "overlay-style-${v.name.lowercase()}") }
                }
                Label("Position")
                Segmented(p.overlayPosition, listOf(SegOption(OverlayPosition.Left, "Left"), SegOption(OverlayPosition.Center, "Center"), SegOption(OverlayPosition.Right, "Right")), { v -> up { it.copy(overlayPosition = v) } }, testTagPrefix = "overlay-position")
                Label("Size")
                Segmented(p.stampSize, listOf(SegOption(StampSize.Small, "Small"), SegOption(StampSize.Medium, "Medium"), SegOption(StampSize.Large, "Large")), { v -> up { it.copy(stampSize = v) } }, testTagPrefix = "stamp-size")
                Label("Coordinates")
                Segmented(p.coordFormat, listOf(SegOption(CoordFormat.Decimal, "18.5204°"), SegOption(CoordFormat.Dms, "18°31'13\"")), { v -> up { it.copy(coordFormat = v) } }, testTagPrefix = "coord-format")
                Label("Clock")
                Segmented(p.timeFormat, listOf(SegOption(TimeFormat.Auto, "Phone"), SegOption(TimeFormat.H12, "12-hour"), SegOption(TimeFormat.H24, "24-hour")), { v -> up { it.copy(timeFormat = v) } }, testTagPrefix = "time-format")
            }
            // Your logo, inside the stamp.
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(Radius.md)).background(Geo.c.surfaceVariant), contentAlignment = Alignment.Center) {
                    val l = logo
                    if (l != null) androidx.compose.foundation.Image(l.asImageBitmap(), "Your logo", Modifier.fillMaxSize().padding(6.dp))
                    else GeoIconView(Icons.photo, 22.dp, Geo.c.textMuted)
                }
                Column(Modifier.weight(1f)) {
                    Text("Your logo", style = Geo.t.label)
                    Text(if (logo != null) "Shown inside the stamp on photos and videos" else "Add a company or personal logo to every stamp", style = Geo.t.caption)
                }
                GeoButton(if (logo != null) "Change" else "Add", { logoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, compact = true, variant = ButtonVariant.Tonal, testTag = "stamp-logo-pick")
            }
            if (logo != null) {
                ToggleRow("Show logo", p.stampShowLogo, { v -> up { it.copy(stampShowLogo = v) } }, testTag = "stamp-logo")
                GeoButton("Remove logo", { app.logos.clear(); app.saver.renderer.logo = null; logo = null; up { it.copy(stampShowLogo = false) } }, variant = ButtonVariant.Text, compact = true, modifier = Modifier.padding(start = Space.md), testTag = "stamp-logo-remove")
            }
            ToggleRow("Show address", p.stampShowAddress, { v -> up { it.copy(stampShowAddress = v) } }, testTag = "stamp-address")
            if (p.overlayStyle == OverlayStyle.Map) ToggleRow("Show mini map", p.stampShowMap, { v -> up { it.copy(stampShowMap = v) } }, testTag = "stamp-map")
            ToggleRow("Show coordinates", p.stampShowCoordinates, { v -> up { it.copy(stampShowCoordinates = v) } }, testTag = "stamp-coordinates")
            ToggleRow("Show date and time", p.stampShowTime, { v -> up { it.copy(stampShowTime = v) } }, testTag = "stamp-time")
            ToggleRow("Show weather", p.stampShowWeather, { v -> up { it.copy(stampShowWeather = v) } }, description = "Needs online lookup", testTag = "stamp-weather")
            if (p.stampShowWeather) {
                ToggleRow("   Temperature", p.stampShowTemperature, { v -> up { it.copy(stampShowTemperature = v) } }, testTag = "stamp-weather-temp")
                ToggleRow("   Sky (sunny, rain…)", p.stampShowCondition, { v -> up { it.copy(stampShowCondition = v) } }, testTag = "stamp-weather-sky")
                ToggleRow("   Wind speed", p.stampShowWind, { v -> up { it.copy(stampShowWind = v) } }, testTag = "stamp-weather-wind")
                ToggleRow("   Humidity", p.stampShowHumidity, { v -> up { it.copy(stampShowHumidity = v) } }, testTag = "stamp-weather-humidity")
            }
            ToggleRow("Stamp videos too", p.stampVideos, { v -> up { it.copy(stampVideos = v) } }, description = "Burns the geotag into each video after you record it", testTag = "stamp-videos", last = true)
        }

        Section(
            collapsible = true, icon = Icons.camera, title = "Camera",
            summary = "${when (p.cameraAspect) { CameraAspect.Full -> "3:4"; CameraAspect.Wide -> "9:16"; CameraAspect.Square -> "1:1" }} · ${if (p.photoQuality == PhotoQuality.Max) "Best quality" else "Space-saving"} · opens in ${p.defaultMode.name.lowercase()}",
            testTag = "settings-camera",
        ) {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Label("Photo shape")
                Segmented(p.cameraAspect, listOf(SegOption(CameraAspect.Full, "3:4"), SegOption(CameraAspect.Wide, "9:16"), SegOption(CameraAspect.Square, "1:1")), { v -> up { it.copy(cameraAspect = v) } }, testTagPrefix = "camera-aspect")
                Label("Photo quality")
                Segmented(p.photoQuality, listOf(SegOption(PhotoQuality.Max, "Best (largest size)"), SegOption(PhotoQuality.Balanced, "Space-saving")), { v -> up { it.copy(photoQuality = v) } }, testTagPrefix = "photo-quality")
                Label("Camera opens in")
                Segmented(p.defaultMode, listOf(SegOption(CaptureMode.Photo, "Photo"), SegOption(CaptureMode.Video, "Video")), { v -> up { it.copy(defaultMode = v) } }, testTagPrefix = "default-mode")
            }
            ToggleRow("Grid lines", p.cameraGrid, { v -> up { it.copy(cameraGrid = v) } }, description = "Rule-of-thirds guide", icon = Icons.grid)
            ToggleRow("Stamp preview in viewfinder", p.cameraShowStamp, { v -> up { it.copy(cameraShowStamp = v) } }, icon = Icons.stamp)
            ToggleRow("Mirror selfies", p.mirrorFront, { v -> up { it.copy(mirrorFront = v) } }, description = "Front camera photos look like a mirror", icon = Icons.flip, testTag = "settings-mirror")
            ToggleRow("Shutter sound", p.shutterSound, { v -> up { it.copy(shutterSound = v) } }, description = "Some regions always play it", icon = Icons.mic, testTag = "settings-shutter-sound")
            ToggleRow("Record sound with video", p.recordAudio, { v -> up { it.copy(recordAudio = v) } }, icon = Icons.mic, last = true)
        }

        Section(collapsible = true, icon = Icons.map, title = "Maps", summary = "${when (p.mapStyle) { MapStyle.Standard -> "Standard"; MapStyle.Topo -> "Topographic"; MapStyle.Satellite -> "Satellite" }} · ${if (p.units == DistanceUnit.Metric) "metres" else "feet"}", testTag = "settings-maps") {
            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Label("Map style")
                Segmented(if (com.geosnap.app.core.map.MapProvider.supported(p.mapStyle)) p.mapStyle else MapStyle.Standard, com.geosnap.app.core.map.MapProvider.styles().map { SegOption(it, when (it) { MapStyle.Standard -> "Standard"; MapStyle.Topo -> if (com.geosnap.app.core.map.MapProvider.google) "Terrain" else "Topographic"; MapStyle.Satellite -> "Satellite" }) }, { v -> up { it.copy(mapStyle = v) } }, testTagPrefix = "map-style")
                Label("Units")
                Segmented(p.units, listOf(SegOption(DistanceUnit.Metric, "Metres"), SegOption(DistanceUnit.Imperial, "Feet")), { v -> up { it.copy(units = v) } }, testTagPrefix = "units")
            }
        }

        Section(
            collapsible = true, icon = Icons.gallery, title = "Saving",
            summary = when (p.librarySave) { LibrarySaveMode.Stamped -> "Album gets the stamped copy"; LibrarySaveMode.Original -> "Album gets the original"; LibrarySaveMode.Off -> "Kept in GeoSnap only" },
            footer = "GeoSnap always keeps the untouched original in the app. This controls the copy added to your phone's GeoSnap album. Files are named after the place, like Hinjewadi_2026-11-29_16-05-12.jpg.",
            testTag = "settings-saving",
        ) {
            Box(Modifier.padding(Space.lg)) {
                Segmented(p.librarySave, listOf(SegOption(LibrarySaveMode.Stamped, "With stamp"), SegOption(LibrarySaveMode.Original, "Original"), SegOption(LibrarySaveMode.Off, "Don't save")), { v -> up { it.copy(librarySave = v) } }, testTagPrefix = "library-save")
            }
        }

        Section(
            collapsible = true, icon = Icons.lock, title = "Location & privacy",
            summary = "${if (permission == PermissionState.Granted) "Location on" else "Location off"} · ${if (p.onlineLookup) "online lookup on" else "offline only"}",
            footer = if (p.onlineLookup) "Coordinates are sent to OpenStreetMap to find an address, and to Open-Meteo for weather. Photos are never uploaded." else "Addresses come from your phone's built-in geocoder only. No map tiles or weather.",
            testTag = "settings-privacy",
        ) {
            ListRow("Permissions", "Camera, location, microphone", icon = Icons.lock, onClick = { nav.navigate(Routes.PERMISSIONS) }, testTag = "settings-permissions")
            ListRow(
                "Location access",
                when (permission) { PermissionState.Granted -> "Allowed while using the app"; PermissionState.Denied -> "Off · tap to open system settings"; else -> "Not set · tap to allow" },
                icon = Icons.pin,
                onClick = {
                    if (permission == PermissionState.Denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    else locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                testTag = "settings-location",
            )
            ToggleRow("Online address lookup", p.onlineLookup, { v -> up { it.copy(onlineLookup = v) } }, icon = Icons.globe, testTag = "settings-online-lookup", last = true)
        }

        Section(collapsible = true, icon = Icons.tune, title = "Feel", summary = if (p.haptics) "Haptics on" else "Haptics off", testTag = "settings-feel") {
            ToggleRow("Haptics", p.haptics, { v -> up { it.copy(haptics = v) } }, description = "Gentle taps when you press buttons and take photos", icon = Icons.sparkles, testTag = "settings-haptics", last = true)
        }

        Section(collapsible = true, icon = Icons.info, title = "About", summary = "${captures.size} captures · v${BuildConfig.VERSION_NAME}", testTag = "settings-about") {
            ListRow("Source repository", "noticedxaaryan/geosnap · GitHub", icon = Icons.info, onClick = { Share.openUrl(context, "https://github.com/noticedxaaryan/geosnap") }, testTag = "settings-repository")
            ListRow("Export all records", "CSV with places, coordinates, notes", icon = Icons.export, onClick = { if (captures.isNotEmpty()) Share.csv(context, captures) }, testTag = "settings-export")
            ListRow(
                label = if (release == null) "Check for updates" else "Download GeoSnap ${release?.versionName}",
                value = if (release == null) updateStatus else "Downloads and installs in the app",
                icon = Icons.refresh,
                onClick = {
                    val latest = release
                    when {
                        latest != null -> updateScope.launch { app.updates.downloadAndInstall(context, latest) }
                        !app.updates.configured -> Share.openUrl(context, "https://github.com/NoticedXAaryan/Geosnap/releases")
                        !checkingUpdate -> updateScope.launch {
                            checkingUpdate = true
                            updateStatus = "Checking…"
                            val reached = app.updates.check()
                            updateStatus = if (reached) "You’re up to date" else "Could not check. Tap to retry."
                            checkingUpdate = false
                        }
                    }
                },
                testTag = "settings-updates",
            )
            ListRow("Captures stored", "${captures.size}")
            ListRow("Version", BuildConfig.VERSION_NAME, last = true)
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = Geo.t.overline)

/** Low-key support entry at the top of Settings. */
@Composable
private fun SupportCard(onClick: () -> Unit) {
    val c = Geo.c
    Row(
        Modifier.fillMaxWidth().springPress(onClick = onClick, scaleTo = 0.98f, label = "Support GeoSnap").clip(RoundedCornerShape(Radius.xl))
            .background(Brush.linearGradient(listOf(c.surface, c.surfaceVariant))).padding(Space.lg).testTag("support-link"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Coral.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.geosnap.app.R.drawable.support_geo), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text("Support GeoSnap", style = Geo.t.label)
            Text("Free, no ads. Chip in if it helps you.", style = Geo.t.caption)
        }
        GeoIconView(Icons.chevronRight, 18.dp, c.textFaint)
    }
}

/** Live stamp preview on a sample scene, drawn by the same renderer as the photos. */
@Composable
private fun StampPreview() {
    val app = LocalApp.current
    val p by app.prefs.prefs.collectAsStateWithLifecycle()
    val now = remember { Instant.now() }
    val sample = remember(p) {
        val fix = LocationFix(18.5204, 73.8567, 12.0, null, now.toString())
        val place = ResolvedPlace("Sample Street, Pune", "Sample Street, Shivajinagar, Pune, Maharashtra, India", "Pune", null, null, PlaceSource.Device, now.toString(), 18.5204, 73.8567)
        val tz = ZoneId.systemDefault().rules.getOffset(now).totalSeconds / 60
        buildStamp(StampInput(fix, FixStatus.Fresh, place, null, now.toString(), tz, Weather(27, 58, 8, 1)), StampOptions.from(p))
    }
    var tiles by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(p.mapStyle, p.onlineLookup, p.overlayStyle) {
        tiles = if (p.onlineLookup && p.overlayStyle == OverlayStyle.Map) app.saver.renderer.loadTiles(app.http, 18.5204, 73.8567, p.mapStyle) else null
    }
    Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(Radius.md)).semantics { contentDescription = "Stamp preview with sample data" }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(0f to Color(0xFF8DA9C4), 0.62f to Color(0xFFB9C9D6), 0.62f to Color(0xFF5E6B4E), 1f to Color(0xFF4A563D)))
            drawIntoCanvas { app.saver.renderer.draw(it.nativeCanvas, size.width, size.height, sample, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle) }
        }
    }
}

