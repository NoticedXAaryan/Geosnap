package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.DistanceUnit
import com.geosnap.app.core.model.FixStatus
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.PlaceOverride
import com.geosnap.app.core.model.ResolvedPlace
import java.time.Instant
import java.time.ZoneOffset
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

/** Port of v0 lib/place.ts. */
enum class PlaceKind(val key: String) { Edited("edited"), Matched("matched"), Near("near"), Coordinates("coordinates"), Hidden("hidden"), None("none") }

data class PlaceDisplay(val kind: PlaceKind, val primary: String, val secondary: String, val locationVisible: Boolean)

/** The location-relevant part of a capture (v0 `Pick<Capture, ...>`). */
data class PlaceInput(
    val fix: LocationFix?,
    val fixStatus: FixStatus,
    val place: ResolvedPlace?,
    val override: PlaceOverride?,
)

fun Capture.placeInput() = PlaceInput(fix, fixStatus, place, override)

private fun LocationFix.latLng() = Geo.formatLatLng(latitude, longitude)

private fun isPrecise(fix: LocationFix?, fresh: Boolean) =
    fix != null && fresh && fix.accuracy != null && fix.accuracy <= FixRules.PRECISE_ACCURACY_M

fun describePlace(c: PlaceInput): PlaceDisplay {
    val (fix, fixStatus, place, override) = c
    if (override?.kind == PlaceOverride.HIDDEN) return PlaceDisplay(PlaceKind.Hidden, "Location hidden", "", false)
    // A venue or street the user chose; both were checked against the GPS fix when chosen.
    if ((override?.kind == PlaceOverride.VENUE || override?.kind == PlaceOverride.STREET) && override.place != null && fix != null) {
        return PlaceDisplay(PlaceKind.Matched, override.place.label, override.place.address, true)
    }
    if (override?.kind == PlaceOverride.CUSTOM) {
        // The user's own words. The measured address stays underneath so a label can't pass for a verified place.
        return PlaceDisplay(PlaceKind.Edited, override.label.orEmpty(), place?.address ?: fix?.latLng() ?: "", true)
    }
    if (fix == null) {
        val why = if (fixStatus == FixStatus.Denied) "Location permission was off" else "No GPS fix at capture time"
        return PlaceDisplay(PlaceKind.None, "No location", why, false)
    }
    if (override?.kind == PlaceOverride.COORDINATES || place == null) {
        return PlaceDisplay(
            PlaceKind.Coordinates,
            fix.latLng(),
            if (place != null && override?.kind != PlaceOverride.COORDINATES) place.address else "",
            true,
        )
    }
    val precise = isPrecise(fix, fixStatus == FixStatus.Fresh)
    return PlaceDisplay(
        if (precise) PlaceKind.Matched else PlaceKind.Near,
        if (precise) place.label else "Near ${place.label}",
        place.address,
        true,
    )
}

fun describePlace(c: Capture) = describePlace(c.placeInput())

/** One-line description of the measurement quality, for details screens. */
fun describeFix(fix: LocationFix?, fixStatus: FixStatus, fixAgeMs: Long?, units: DistanceUnit): String {
    if (fix == null) return if (fixStatus == FixStatus.Denied) "Permission off" else "No fix"
    val parts = mutableListOf(Geo.formatAccuracy(fix.accuracy, units) ?: "Accuracy unknown")
    if (fixStatus == FixStatus.Stale) {
        parts += if (fixAgeMs != null) "fix ${formatAge(fixAgeMs)} old" else "fix age unknown"
    } else {
        parts += "fresh fix"
    }
    return parts.joinToString(" · ")
}

/** JS Math.round: halves round up (towards +infinity). */
internal fun jsRound(v: Double): Long = kotlin.math.floor(v + 0.5).toLong()

fun formatAge(ms: Long): String {
    val s = jsRound(ms / 1000.0)
    if (s < 60) return "${s}s"
    return "${jsRound(s / 60.0)} min"
}

enum class ChipStatus { Getting, Ready, Near, Coords, Stale, Off, Unavailable }

data class CameraChip(val status: ChipStatus, val label: String)

/** Short status shown on the camera. Never blocks capture. */
fun buildCameraChip(permission: PermissionState, fix: LocationFix?, place: ResolvedPlace?, error: String?, units: DistanceUnit, now: Long, servicesOn: Boolean = true, precise: Boolean = true): CameraChip {
    if (permission == PermissionState.Denied) return CameraChip(ChipStatus.Off, "Location off · Tap to allow")
    if (permission == PermissionState.Granted && !servicesOn) return CameraChip(ChipStatus.Off, "Location is off · Tap to turn on")
    if (permission == PermissionState.Granted && !precise && fix == null) return CameraChip(ChipStatus.Getting, "Approximate only · Tap for precise")
    val cls = FixRules.classifyFix(fix, now)
    if (cls == FixRules.FixClass.None || fix == null) {
        if (error != null) return CameraChip(ChipStatus.Unavailable, "Location unavailable")
        return CameraChip(ChipStatus.Getting, "Getting location…")
    }
    if (cls == FixRules.FixClass.Expired) return CameraChip(ChipStatus.Unavailable, "Waiting for GPS…")
    val acc = Geo.formatAccuracy(fix.accuracy, units)
    val accSuffix = if (acc != null) " · $acc" else ""
    if (cls == FixRules.FixClass.Stale) {
        return CameraChip(ChipStatus.Stale, "GPS updated ${formatAge(FixRules.fixAgeMs(fix, now))} ago")
    }
    if (place == null) return CameraChip(ChipStatus.Coords, "Finding address…$accSuffix")
    val precise = fix.accuracy != null && fix.accuracy <= FixRules.PRECISE_ACCURACY_M
    return if (precise) CameraChip(ChipStatus.Ready, "${place.label}$accSuffix")
    else CameraChip(ChipStatus.Near, "Near ${place.label}$accSuffix")
}

/** Whether the locale's default clock is 24-hour. */
fun localeUses24h(locale: Locale = Locale.getDefault()): Boolean =
    DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, locale).contains('H')

/**
 * Format capture time in the zone it was captured in (device zone ignored).
 * hour12 = null follows the locale. Output like "Nov 23, 2026, 02:00 PM".
 */
fun formatCaptureTime(
    iso: String,
    tzOffsetMinutes: Int?,
    date: Boolean = true,
    time: Boolean = true,
    hour12: Boolean? = null,
    locale: Locale = Locale.getDefault(),
): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso
    val offset = ZoneOffset.ofTotalSeconds((tzOffsetMinutes ?: (java.util.TimeZone.getDefault().getOffset(instant.toEpochMilli()) / 60_000)) * 60)
    val local = instant.atOffset(offset)
    val h12 = hour12 ?: !localeUses24h(locale)
    val pattern = buildList {
        if (date) add("MMM d, yyyy")
        if (time) add(if (h12) "hh:mm a" else "HH:mm")
    }.joinToString(", ")
    return DateTimeFormatter.ofPattern(pattern, locale).format(local)
}

/** "2026-11-23T14:05:00+05:30" — the local wall time with its offset. */
fun toLocalIso(iso: String, tzOffsetMinutes: Int): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso
    val local = instant.plusSeconds(tzOffsetMinutes * 60L).toString().substring(0, 19)
    val sign = if (tzOffsetMinutes >= 0) "+" else "-"
    val a = abs(tzOffsetMinutes)
    return "$local$sign${(a / 60).toString().padStart(2, '0')}:${(a % 60).toString().padStart(2, '0')}"
}

/** Day key in capture-local time, for grouping: "2026-11-23". */
fun captureDayKey(iso: String, tzOffsetMinutes: Int) = toLocalIso(iso, tzOffsetMinutes).take(10)
