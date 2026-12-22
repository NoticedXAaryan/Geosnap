package com.geosnap.app.core.data

import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JsonFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun cap(id: String) = Capture(id = id, kind = MediaKind.Photo, uri = "file:///$id.jpg", capturedAt = "2026-12-01T10:00:00Z", tzOffsetMinutes = 0)
    private val file get() = File(tmp.root, "captures.json")
    private fun store() = JsonFile(file, ListSerializer(Capture.serializer()), ::decodeCaptures)

    @Test fun missingFileReadsAsNothing() = assertNull(store().read())

    @Test fun roundTrips() {
        store().write(listOf(cap("a")))
        assertEquals(listOf(cap("a")), store().read())
        assertFalse(File(tmp.root, "captures.json.tmp").exists())
    }

    @Test fun damagedFileFallsBackToPreviousVersionAndIsKept() {
        store().write(listOf(cap("a")))
        store().write(listOf(cap("b"), cap("a")))
        file.writeText("[{\"id\":\"b\",\"ki")
        assertEquals(listOf(cap("a")), store().read())
        assertEquals("[{\"id\":\"b\",\"ki", File(tmp.root, "captures.json.damaged").readText())
        // The next save must not push the damaged file over the good backup.
        store().write(listOf(cap("c"), cap("a")))
        file.writeText("")
        assertEquals(listOf(cap("a")), store().read())
    }

    @Test fun crashBetweenBackupAndReplaceLosesOnlyTheLastChange() {
        store().write(listOf(cap("a")))
        file.renameTo(File(tmp.root, "captures.json.bak"))
        assertEquals(listOf(cap("a")), store().read())
    }

    @Test fun oneBadRecordDoesNotHideTheOthers() {
        store().write(listOf(cap("a"), cap("b")))
        file.writeText(file.readText().replaceFirst("\"tzOffsetMinutes\":0", "\"tzOffsetMinutes\":\"soon\""))
        assertEquals(listOf("b"), store().read()!!.map { it.id })
        assertTrue(File(tmp.root, "captures.json.damaged").exists())
    }
}
