package com.geosnap.app.core.logic

import com.geosnap.app.core.model.CoordFormat
import com.geosnap.app.core.model.DistanceUnit
import com.geosnap.app.core.model.FixStatus
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.OverlayPosition
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.PlaceOverride
import com.geosnap.app.core.model.Preferences
import com.geosnap.app.core.model.ResolvedPlace
import com.geosnap.app.core.model.StampSize
import com.geosnap.app.core.model.TimeFormat
import com.geosnap.app.core.model.Weather
import java.util.Locale
import kotlin.math.abs

/** Port of v0 lib/stamp.ts. */
data class StampPoint(val latitude: Double, val longitude: Double)

data class StampContent(
    val title: String,
    val lines: List<String>,
    val map: StampPoint? = null,
    val weather: Weather? = null,
    /** Size multiplier chosen in Settings; null means 1. */
    val scale: Float? = null,
) {
    val isEmpty get() = title.isEmpty() && lines.isEmpty()
}

data class StampInput(
    val fix: LocationFix?,
    val fixStatus: FixStatus,
    val place: ResolvedPlace?,
    val override: PlaceOverride?,
    val capturedAt: String,
    val tzOffsetMinutes: Int,
    val weather: Weather? = null,
)

data class StampOptions(
    val style: OverlayStyle,
    val units: DistanceUnit,
    val showCoordinates: Boolean,
    val showTime: Boolean,
    val coordFormat: CoordFormat = CoordFormat.Decimal,
    val timeFormat: TimeFormat = TimeFormat.Auto,
    val stampSize: StampSize = StampSize.Medium,
    val locale: Locale = Locale.getDefault(),
) {
    companion object {
        fun from(p: Preferences) = StampOptions(p.overlayStyle, p.units, p.stampShowCoordinates, p.stampShowTime, p.coordFormat, p.timeFormat, p.stampSize)
    }
}

private fun sizeScale(s: StampSize) = when (s) { StampSize.Small -> 0.85f; StampSize.Medium -> 1f; StampSize.Large -> 1.2f }

fun formatGmtOffset(minutes: Int): String {
    val sign = if (minutes < 0) "-" else "+"
    val m = abs(minutes)
    return "GMT $sign${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
}

private fun hour12(f: TimeFormat): Boolean? = when (f) { TimeFormat.H12 -> true; TimeFormat.H24 -> false; TimeFormat.Auto -> null }

private fun StampInput.time(o: StampOptions) = formatCaptureTime(capturedAt, tzOffsetMinutes, hour12 = hour12(o.timeFormat), locale = o.locale)

/** Build the structured stamp. Respects "hidden" and "coordinates only" so private data never ends up in the image. */
fun buildStamp(c: StampInput, o: StampOptions): StampContent {
    val place = describePlace(PlaceInput(c.fix, c.fixStatus, c.place, c.override))
    if (o.style == OverlayStyle.Map) return withScale(buildMapStamp(c, place, o), o)
    val lines = mutableListOf<String>()
    var title = if (place.kind == PlaceKind.Hidden) "" else place.primary
    val fix = c.fix
    if (o.showCoordinates && place.locationVisible && fix != null && place.kind != PlaceKind.Coordinates) {
        val acc = Geo.formatAccuracy(fix.accuracy, o.units)
        val ll = if (o.coordFormat == CoordFormat.Dms) Geo.formatLatLngDms(fix.latitude, fix.longitude) else Geo.formatLatLng(fix.latitude, fix.longitude)
        lines += if (acc != null) "$ll  $acc" else ll
    }
    if (o.showTime) lines += c.time(o)
    if (o.style == OverlayStyle.Bold) title = title.uppercase(o.locale)
    if (o.style == OverlayStyle.Compact) {
        return withScale(StampContent((listOf(title) + lines).filter { it.isNotEmpty() }.joinToString(" · "), emptyList()), o)
    }
    if (title.isEmpty() && lines.isNotEmpty()) return withScale(StampContent(lines[0], lines.drop(1)), o)
    return withScale(StampContent(title, lines), o)
}

private fun withScale(content: StampContent, o: StampOptions): StampContent {
    val k = sizeScale(o.stampSize)
    return if (k == 1f) content else content.copy(scale = k)
}

enum class StampAlign { Start, Center, End }

fun overlayAlign(position: OverlayPosition) = when (position) {
    OverlayPosition.Left -> StampAlign.Start
    OverlayPosition.Right -> StampAlign.End
    OverlayPosition.Center -> StampAlign.Center
}

/** GPS map card: full address, "Lat … Long …", time with GMT offset, map point, weather. */
private fun buildMapStamp(c: StampInput, place: PlaceDisplay, o: StampOptions): StampContent {
    val lines = mutableListOf<String>()
    val visible = place.kind != PlaceKind.Hidden && place.locationVisible
    var title = when (place.kind) {
        PlaceKind.Edited -> place.primary
        PlaceKind.Hidden -> ""
        else -> c.place?.address?.takeIf { it.isNotEmpty() } ?: place.primary
    }
    // Without an address the title already is the coordinates; don't repeat them.
    val titleIsCoords = c.place == null && place.kind != PlaceKind.Edited
    val fix = c.fix
    if (o.showCoordinates && visible && fix != null && !titleIsCoords) {
        lines += if (o.coordFormat == CoordFormat.Dms) Geo.formatLatLngDms(fix.latitude, fix.longitude)
        else "Lat ${String.format(Locale.US, "%.6f", fix.latitude)}° Long ${String.format(Locale.US, "%.6f", fix.longitude)}°"
    }
    if (o.showTime) lines += "${c.time(o)} ${formatGmtOffset(c.tzOffsetMinutes)}"
    if (title.isEmpty() && lines.isNotEmpty()) title = lines.removeAt(0)
    return StampContent(
        title = title,
        lines = lines,
        map = if (visible && fix != null) StampPoint(fix.latitude, fix.longitude) else null,
        weather = c.weather,
    )
}
