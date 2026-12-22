package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import java.util.Locale

/** Captures as map files: KML opens in Google Earth and My Maps, GPX in most hiking and GIS apps. */
object GeoExport {
    enum class Format(val extension: String, val mime: String) {
        Kml("kml", "application/vnd.google-earth.kml+xml"),
        Gpx("gpx", "application/gpx+xml"),
    }

    data class Point(val latitude: Double, val longitude: Double, val altitude: Double?, val time: String, val name: String, val description: String)

    /** Oldest first. Hidden locations and captures without a fix are left out entirely. */
    fun points(captures: List<Capture>): List<Point> = captures.mapNotNull { c ->
        val fix = c.fix ?: return@mapNotNull null
        val place = describePlace(c)
        if (!place.locationVisible || !Geo.isValidCoordinates(fix.latitude, fix.longitude)) return@mapNotNull null
        Point(
            fix.latitude, fix.longitude, fix.altitude, c.capturedAt, place.primary,
            listOf(formatCaptureTime(c.capturedAt, c.tzOffsetMinutes, locale = Locale.ENGLISH), c.note).filter { it.isNotBlank() }.joinToString("\n"),
        )
    }.sortedBy { it.time }

    fun write(points: List<Point>, format: Format): String = when (format) {
        Format.Kml -> kml(points)
        Format.Gpx -> gpx(points)
    }

    /** Escapes markup and drops control characters, which XML does not allow at all. */
    internal fun xml(s: String) = buildString {
        for (ch in s) when {
            ch == '&' -> append("&amp;")
            ch == '<' -> append("&lt;")
            ch == '>' -> append("&gt;")
            ch == '"' -> append("&quot;")
            ch < ' ' && ch != '\n' && ch != '\t' -> Unit
            else -> append(ch)
        }
    }

    private fun n(v: Double, digits: Int = 6) = String.format(Locale.US, "%.${digits}f", v)

    private fun gpx(points: List<Point>) = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"GeoSnap\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (p in points) {
            append("  <wpt lat=\"${n(p.latitude)}\" lon=\"${n(p.longitude)}\">")
            p.altitude?.let { append("<ele>${n(it, 1)}</ele>") }
            append("<time>${xml(p.time)}</time><name>${xml(p.name)}</name><desc>${xml(p.description)}</desc></wpt>\n")
        }
        append("</gpx>\n")
    }

    private fun kml(points: List<Point>) = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>GeoSnap</name>\n")
        for (p in points) {
            append("  <Placemark><name>${xml(p.name)}</name><description>${xml(p.description)}</description>")
            append("<TimeStamp><when>${xml(p.time)}</when></TimeStamp>")
            append("<Point><coordinates>${n(p.longitude)},${n(p.latitude)}</coordinates></Point></Placemark>\n")
        }
        append("</Document></kml>\n")
    }
}
