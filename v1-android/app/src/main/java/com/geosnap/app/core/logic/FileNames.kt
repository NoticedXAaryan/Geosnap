package com.geosnap.app.core.logic

import com.geosnap.app.core.model.MediaKind
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * v1: file names that say where a capture was taken, e.g. "Hinjewadi_2026-11-29_16-05-12.jpg".
 * Short place word (first part of the label), ASCII-safe; falls back to "GeoSnap".
 */
object FileNames {
    private val stampFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    fun shortPlace(label: String?): String {
        if (label.isNullOrBlank()) return "GeoSnap"
        val first = label.removePrefix("Near ").split(',').first().trim()
        val ascii = Normalizer.normalize(first, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val words = ascii.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.take(3)
        val joined = words.joinToString("") { w -> w.replaceFirstChar { it.uppercase() } }.take(24)
        return joined.ifEmpty { "GeoSnap" }
    }

    fun forCapture(placeLabel: String?, capturedAt: String, tzOffsetMinutes: Int, kind: MediaKind): String {
        val t = runCatching { Instant.parse(capturedAt) }.getOrDefault(Instant.EPOCH)
        val local = t.atOffset(ZoneOffset.ofTotalSeconds(tzOffsetMinutes * 60))
        val ext = if (kind == MediaKind.Video) "mp4" else "jpg"
        return "${shortPlace(placeLabel)}_${stampFmt.format(local)}.$ext"
    }
}
