package com.geosnap.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data model, field-for-field with v0 lib/types.ts so v0 records import unchanged.
 * Times are ISO-8601 UTC strings, exactly as v0 stored them.
 */

@Serializable
enum class MediaKind { @SerialName("photo") Photo, @SerialName("video") Video }

@Serializable
enum class FixStatus { @SerialName("fresh") Fresh, @SerialName("stale") Stale, @SerialName("none") None, @SerialName("denied") Denied }

@Serializable
enum class PlaceSource { @SerialName("google") Google, @SerialName("nominatim") Nominatim, @SerialName("device") Device }

/** A measured GPS fix. Never edited after capture. */
@Serializable
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    /** Reported horizontal accuracy in metres; null when the platform did not report it. */
    val accuracy: Double? = null,
    val altitude: Double? = null,
    /** ISO time the fix was measured by the device. */
    val timestamp: String,
)

/** Reverse-geocoded place for a specific set of coordinates. */
@Serializable
data class ResolvedPlace(
    val label: String,
    val address: String,
    val city: String? = null,
    val region: String? = null,
    val country: String? = null,
    val source: PlaceSource,
    val resolvedAt: String,
    /** Coordinates this lookup was made for, used to reject mismatched results. */
    val forLatitude: Double,
    val forLongitude: Double,
    /** Structured address, so nothing (district, PIN…) is lost when the line is shortened. Null on old records. */
    val parts: AddressParts? = null,
    /** The named venue, when the place is one (hotel, shop, office). */
    val venue: String? = null,
    /** Metres from the GPS fix to the venue's map point, when known. */
    val venueDistanceM: Double? = null,
)

/** An address split into its parts. Every field is optional; formatting skips the blanks. */
@Serializable
data class AddressParts(
    val street: String? = null,
    val area: String? = null,
    val city: String? = null,
    val district: String? = null,
    val state: String? = null,
    val postcode: String? = null,
    val country: String? = null,
)

/** A user decision about what place to show; stored separately from the measured fix. */
@Serializable
data class PlaceOverride(
    /** "venue" | "street" | "custom" | "coordinates" | "hidden" */
    val kind: String,
    val label: String? = null,
    val editedAt: String,
    /** For "venue" and "street": the place the user chose, verified against the fix when chosen. */
    val place: ResolvedPlace? = null,
) {
    companion object {
        /** A real venue inside the GPS accuracy, chosen by the user ("I'm inside this"). */
        const val VENUE = "venue"
        /** The measured street address, without a venue name. */
        const val STREET = "street"
        /** The user's own label. Shown as theirs, with the measured address kept underneath. */
        const val CUSTOM = "custom"
        const val COORDINATES = "coordinates"
        const val HIDDEN = "hidden"
    }
}

@Serializable
data class Weather(val tempC: Int, val humidity: Int, val windKmh: Int, val code: Int)

enum class Category(val key: String, val label: String) {
    Site("site", "Site"), Meeting("meeting", "Meeting"), Receipt("receipt", "Receipt"), Travel("travel", "Travel"), Personal("personal", "Personal");

    companion object {
        fun of(key: String?): Category? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
data class Capture(
    val schema: Int = 2,
    val id: String,
    val kind: MediaKind,
    /** Durable original (app storage). Never modified after save. */
    val uri: String,
    /** Photo/video with the stamp burned in, if rendered. */
    val stampedUri: String? = null,
    /** Small JPEG for grids (made in the background). */
    val thumbUri: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    /** UTC ISO shutter time. */
    val capturedAt: String,
    /** Local offset at capture (minutes east of UTC), so times display as they were taken. */
    val tzOffsetMinutes: Int,
    val fix: LocationFix? = null,
    val fixStatus: FixStatus = FixStatus.None,
    /** Age of the fix at shutter, ms. */
    val fixAgeMs: Long? = null,
    val place: ResolvedPlace? = null,
    val override: PlaceOverride? = null,
    val tripId: String? = null,
    val note: String = "",
    /** Category key ("site", "meeting", …) or null. */
    val category: String? = null,
    val albumAssetId: String? = null,
    val legacyOverlayText: String? = null,
    /** Saved straight from the camera; the place lookup and stamped copy are still being made. */
    val pendingStamp: Boolean = false,
    /** When the user confirmed the location on the map is right. */
    val placeConfirmedAt: String? = null,
    /** Weather at capture time (Open-Meteo), only when online lookup is on. */
    val weather: Weather? = null,
    val favorite: Boolean = false,
    /** When the user deleted it (ISO). It stays in Recently deleted for [com.geosnap.app.core.logic.Captures.TRASH_DAYS] days. */
    val deletedAt: String? = null,
    /** True when the album copy is the stamped one, so it can be refreshed after the place changes. Null on old records. */
    val albumStamped: Boolean? = null,
    /** Brought back from a backup: never add a second copy to the phone album. */
    val restored: Boolean = false,
)

/* ---------- Preferences (v0 Preferences, same keys and defaults, plus v1 additions) ---------- */

@Serializable enum class Appearance { @SerialName("system") System, @SerialName("light") Light, @SerialName("dark") Dark }
@Serializable enum class OverlayStyle { @SerialName("map") Map, @SerialName("pill") Pill, @SerialName("card") Card, @SerialName("bold") Bold, @SerialName("compact") Compact, @SerialName("minimal") Minimal }
@Serializable enum class OverlayPosition { @SerialName("bottom-left") Left, @SerialName("bottom-center") Center, @SerialName("bottom-right") Right }
@Serializable enum class DistanceUnit { @SerialName("metric") Metric, @SerialName("imperial") Imperial }
@Serializable enum class LibrarySaveMode { @SerialName("stamped") Stamped, @SerialName("original") Original, @SerialName("off") Off }
@Serializable enum class CameraAspect { @SerialName("4:3") Full, @SerialName("16:9") Wide, @SerialName("1:1") Square }
@Serializable enum class PhotoQuality { @SerialName("max") Max, @SerialName("balanced") Balanced }
@Serializable enum class FlashMode { @SerialName("off") Off, @SerialName("auto") Auto, @SerialName("on") On, @SerialName("torch") Torch }
@Serializable enum class MapStyle { @SerialName("standard") Standard, @SerialName("topo") Topo, @SerialName("satellite") Satellite }
@Serializable enum class CoordFormat { @SerialName("decimal") Decimal, @SerialName("dms") Dms }
@Serializable enum class TimeFormat { @SerialName("auto") Auto, @SerialName("12h") H12, @SerialName("24h") H24 }
@Serializable enum class StampSize { @SerialName("small") Small, @SerialName("medium") Medium, @SerialName("large") Large }
@Serializable enum class CaptureMode { @SerialName("photo") Photo, @SerialName("video") Video }
@Serializable enum class VideoQuality { @SerialName("720p") HD, @SerialName("1080p") FHD, @SerialName("2160p") UHD }
@Serializable enum class Stabilization { @SerialName("off") Off, @SerialName("standard") Standard, @SerialName("cinematic") Cinematic, @SerialName("auto") Auto }
@Serializable enum class StartScreen { @SerialName("photos") Photos, @SerialName("camera") Camera }

@Serializable
data class Trip(val id: String, val title: String)

@Serializable
data class Preferences(
    val trips: List<Trip> = emptyList(),
    val layoutDraft: com.geosnap.app.core.media.PhotoLayoutDraft? = null,
    val activeTripId: String? = null,
    val onboardingComplete: Boolean = false,
    val appearance: Appearance = Appearance.Dark,
    val cameraGrid: Boolean = false,
    val cameraTimer: Int = 0,
    val cameraShowStamp: Boolean = true,
    val overlayStyle: OverlayStyle = OverlayStyle.Map,
    val overlayPosition: OverlayPosition = OverlayPosition.Left,
    val units: DistanceUnit = DistanceUnit.Metric,
    /** One flash control: off, auto, on, or torch (always-on light). */
    val flashMode: FlashMode = FlashMode.Off,
    val stampShowCoordinates: Boolean = true,
    val stampShowTime: Boolean = true,
    val stampShowAddress: Boolean = true,
    val stampShowMap: Boolean = true,
    val stampShowWeather: Boolean = true,
    val stampShowTemperature: Boolean = true,
    val stampShowCondition: Boolean = true,
    val stampShowWind: Boolean = true,
    val stampShowHumidity: Boolean = true,
    /** Show the user's own logo (stored by LogoStore) inside the stamp. */
    val stampShowLogo: Boolean = false,
    /** The camera's one-time gesture tips were dismissed. */
    val cameraHintsSeen: Boolean = false,
    val librarySave: LibrarySaveMode = LibrarySaveMode.Stamped,
    val onlineLookup: Boolean = true,
    val reviewAfterCapture: Boolean = false,
    val cameraAspect: CameraAspect = CameraAspect.Full,
    /** v0 "openCameraOnLaunch", read on import; v1 uses startScreen. */
    val openCameraOnLaunch: Boolean = false,
    val startScreen: StartScreen = StartScreen.Photos,
    val photoProcessing: String = "Standard",
    val photoQuality: PhotoQuality = PhotoQuality.Max,
    val mapStyle: MapStyle = MapStyle.Standard,
    val coordFormat: CoordFormat = CoordFormat.Decimal,
    val timeFormat: TimeFormat = TimeFormat.Auto,
    val stampSize: StampSize = StampSize.Medium,
    val haptics: Boolean = true,
    /** Photos shows many small tiles instead of large ones (pinch, or Look & feel). */
    val compactGrid: Boolean = false,
    val shutterSound: Boolean = true,
    val mirrorFront: Boolean = true,
    val defaultMode: CaptureMode = CaptureMode.Photo,
    val videoQuality: VideoQuality = VideoQuality.FHD,
    val stabilization: Stabilization = Stabilization.Auto,
    val recordAudio: Boolean = true,
    /** Burn the stamp into videos too (v1). */
    val stampVideos: Boolean = true,
    /** When the low-key support card was last dismissed (ISO), so it shows very rarely. */
    val supportCardDismissedAt: String? = null,
)
