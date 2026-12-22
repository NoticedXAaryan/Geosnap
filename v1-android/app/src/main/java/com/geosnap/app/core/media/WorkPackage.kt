package com.geosnap.app.core.media

import com.geosnap.app.core.logic.Csv
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.PlaceOverride
import kotlinx.serialization.json.*
import java.io.File
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Archive names are generated locally. Capture IDs and user labels only occur in records. */
object WorkPackage {
    fun write(output: OutputStream, captures: List<Capture>, tripTitles: Map<String, String> = emptyMap(), original: (Capture) -> File?) {
        require(captures.isNotEmpty()) { "Select at least one capture." }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(0) // Media is already compressed.
            val items = buildJsonArray {
                captures.forEachIndexed { index, capture ->
                    add(buildJsonObject {
                        put("id", capture.id)
                        put("capturedUtc", capture.capturedAt)
                        put("offsetMinutes", capture.tzOffsetMinutes)
                        val place = com.geosnap.app.core.logic.describePlace(capture)
                        put("kind", capture.kind.name.lowercase())
                        put("placeStatus", place.kind.key)
                        if (place.locationVisible) {
                            put("placeLabel", place.primary)
                            capture.fix?.let { fix ->
                                put("latitude", fix.latitude)
                                put("longitude", fix.longitude)
                                fix.accuracy?.let { put("accuracyMeters", it) }
                            }
                            capture.place?.source?.let { put("lookupSource", it.name.lowercase()) }
                        }
                        capture.category?.let { put("category", it) }
                        if (capture.note.isNotBlank()) put("note", capture.note)
                        capture.tripId?.let { id -> put("tripId", id); tripTitles[id]?.let { put("trip", it) } }
                        if (capture.override?.kind == PlaceOverride.HIDDEN || capture.override?.kind == PlaceOverride.COORDINATES) {
                            put("mediaOmitted", "location-privacy")
                        } else {
                            val file = original(capture)
                            require(file != null && file.isFile && file.length() > 0) { "An original is missing. Export CSV or select the available captures." }
                            val ext = if (capture.kind == MediaKind.Video) "mp4" else "jpg"
                            val path = "originals/${index + 1}.$ext"
                            val digest = MessageDigest.getInstance("SHA-256")
                            zip.putNextEntry(ZipEntry(path))
                            val size = DigestInputStream(file.inputStream(), digest).use { it.copyTo(zip) }
                            zip.closeEntry()
                            put("path", path)
                            put("bytes", size)
                            put("sha256", digest.digest().joinToString("") { "%02x".format(it) })
                        }
                    })
                }
            }
            zip.putNextEntry(ZipEntry("records.csv"))
            zip.write(Csv.export(captures, tripTitles).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(buildJsonObject { put("version", 1); put("exportedUtc", java.time.Instant.now().toString()); put("captures", items) }.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
}
