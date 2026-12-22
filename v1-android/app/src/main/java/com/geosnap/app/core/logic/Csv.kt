package com.geosnap.app.core.logic

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Category
import com.geosnap.app.core.model.PlaceOverride
import java.util.Locale

/** Port of v0 lib/csv.ts. */
object Csv {
    private val formulaStart = Regex("^[=+\\-@\\t\\r]")
    private val needsQuote = Regex("[\",\\r\\n]")

    /** Escape a cell (RFC 4180) and neutralise spreadsheet formula injection. Numbers are passed as Number and never prefixed. */
    fun cell(value: Any?): String {
        if (value == null) return ""
        var s = value.toString()
        if (value is String && formulaStart.containsMatchIn(s)) s = "'$s"
        if (needsQuote.containsMatchIn(s)) s = "\"${s.replace("\"", "\"\"")}\""
        return s
    }

    val HEADER = listOf(
        "id", "kind", "captured_local", "captured_utc", "place_label", "place_status", "address",
        "latitude", "longitude", "accuracy_m", "fix_status", "lookup_source", "category", "note", "trip",
    )

    private fun f6(v: Double) = String.format(Locale.US, "%.6f", v)

    /** Hidden locations are omitted entirely so a shared file never leaks them. */
    fun export(captures: List<Capture>, tripTitles: Map<String, String> = emptyMap()): String {
        val rows = mutableListOf(HEADER.joinToString(","))
        for (c in captures) {
            val place = describePlace(c)
            val hidden = place.kind == PlaceKind.Hidden
            val fix = if (hidden) null else c.fix
            rows += listOf<Any?>(
                c.id,
                c.kind.name.lowercase(),
                toLocalIso(c.capturedAt, c.tzOffsetMinutes),
                c.capturedAt,
                if (hidden) "" else place.primary,
                place.kind.key,
                if (hidden || c.override?.kind == PlaceOverride.COORDINATES) "" else c.place?.address ?: "",
                fix?.let { f6(it.latitude) } ?: "",
                fix?.let { f6(it.longitude) } ?: "",
                fix?.accuracy?.let { jsRound(it) } ?: "",
                if (hidden) "" else c.fixStatus.name.lowercase(),
                if (hidden) "" else c.place?.source?.name?.lowercase() ?: "",
                Category.of(c.category)?.label ?: "",
                c.note,
                c.tripId?.let { tripTitles[it] } ?: "",
            ).joinToString(",") { cell(it) }
        }
        return rows.joinToString("\r\n") + "\r\n"
    }
}
