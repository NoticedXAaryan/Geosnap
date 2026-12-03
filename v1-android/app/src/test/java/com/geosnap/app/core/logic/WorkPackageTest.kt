package com.geosnap.app.core.logic

import com.geosnap.app.core.media.WorkPackage
import com.geosnap.app.core.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class WorkPackageTest {
    private val oldRecord = """{"id":"old","kind":"photo","uri":"file:///p.jpg","capturedAt":"2026-11-23T08:30:00Z","tzOffsetMinutes":330}"""
    private val capture = Json.decodeFromString<Capture>(oldRecord)

    @Test fun preservesBytesAndRespectsLocationOverrides() {
        val original = File.createTempFile("geosnap-test", ".jpg")
        try {
            val bytes = "abc".toByteArray()
            original.writeBytes(bytes)
            val out = ByteArrayOutputStream()
            val captures = listOf(capture.copy(id = "../../example"), capture.copy(id = "hidden", override = PlaceOverride("hidden", null, "x")), capture.copy(id = "coordinates", override = PlaceOverride("coordinates", null, "x")))
            WorkPackage.write(out, captures) {
                assertEquals("../../example", it.id)
                original
            }
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(out.toByteArray().inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                }
            }
            assertEquals(setOf("records.csv", "manifest.json", "originals/1.jpg"), entries.keys)
            assertArrayEquals(bytes, entries["originals/1.jpg"])
            val manifest = entries.getValue("manifest.json").decodeToString()
            assertTrue(manifest.contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
            assertFalse(manifest.contains("file://"))
        } finally { original.delete() }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingOriginal() {
        WorkPackage.write(ByteArrayOutputStream(), listOf(capture)) { null }
    }

    @Test fun oldPreferencesAndCapturesAreUnfiled() {
        val prefs = Json.decodeFromString<Preferences>("{}")
        assertTrue(prefs.trips.isEmpty())
        assertNull(prefs.activeTripId)
        assertNull(capture.tripId)
    }
}
