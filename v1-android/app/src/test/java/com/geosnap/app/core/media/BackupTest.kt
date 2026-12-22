package com.geosnap.app.core.media

import com.geosnap.app.core.data.AppJson
import com.geosnap.app.core.model.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var from: File
    private lateinit var to: File
    private val staging get() = File(tmp.root, "staging")
    private val trips = listOf(Trip("t1", "Pune visit"))

    @Before fun setUp() { from = tmp.newFolder("from"); to = tmp.newFolder("to") }

    // CaptureRepository.fileOf strips "file://", so this also works with Windows drive paths.
    private fun file(name: String, body: String) = File(from, name).apply { writeText(body) }.let { "file://${it.absolutePath}" }
    private fun cap(id: String, uri: String, stamped: String? = null) = Capture(
        id = id, kind = MediaKind.Photo, uri = uri, stampedUri = stamped, capturedAt = "2026-12-01T10:00:00Z", tzOffsetMinutes = 330,
        note = "gate", tripId = "t1", favorite = true, albumAssetId = "content://media/7", albumStamped = true,
    )

    private fun backup(list: List<Capture>) = ByteArrayOutputStream().also { Backup.write(it, list, trips, "2026-12-02T00:00:00Z") }.toByteArray()
    private fun restore(bytes: ByteArray, existing: Set<String> = emptySet()) = Backup.read(bytes.inputStream(), existing, to, staging)

    private fun zip(index: String?, vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            if (index != null) { z.putNextEntry(ZipEntry("backup.json")); z.write(index.toByteArray()); z.closeEntry() }
            files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b.toByteArray()); z.closeEntry() }
        }
    }.toByteArray()
    private fun index(vararg c: Capture, version: Int = 1) = AppJson.encodeToString(Backup.Index.serializer(), Backup.Index(version, "x", c.toList(), emptyList()))

    @Test fun roundTripKeepsFilesAndDetails() {
        val r = restore(backup(listOf(cap("cap_a", file("cap_a.jpg", "original"), file("cap_a_stamped_x.jpg", "stamped")), cap("cap_b", file("cap_b.jpg", "second")))))
        assertEquals(trips, r.trips)
        val a = r.captures.first { it.id == "cap_a" }
        assertEquals("original", File(to, "cap_a.jpg").readText())
        assertEquals("stamped", File(to, "cap_a_stamped_x.jpg").readText())
        assertEquals("file://${File(to, "cap_a.jpg").absolutePath}", a.uri)
        assertEquals("gate", a.note); assertTrue(a.favorite); assertEquals("t1", a.tripId)
        // Another phone's album entry means nothing here.
        assertNull(a.albumAssetId); assertTrue(a.restored)
        assertFalse("already has its stamp", a.pendingStamp)
        assertTrue("needs a stamp", r.captures.first { it.id == "cap_b" }.pendingStamp)
        assertFalse(staging.exists())
    }

    @Test fun backupHoldsNoPhonePaths() {
        val bytes = backup(listOf(cap("cap_a", file("cap_a.jpg", "x"))))
        ZipInputStream(bytes.inputStream()).use { z ->
            assertEquals("backup.json", z.nextEntry!!.name)
            val text = z.readBytes().decodeToString()
            assertFalse(text.contains("file://")); assertFalse(text.contains("content://"))
        }
    }

    @Test fun existingCapturesAreLeftAlone() {
        File(to, "cap_a.jpg").writeText("mine")
        val r = restore(backup(listOf(cap("cap_a", file("cap_a.jpg", "theirs")))), setOf("cap_a"))
        assertTrue(r.captures.isEmpty()); assertEquals(1, r.alreadyHere)
        assertEquals("mine", File(to, "cap_a.jpg").readText())
    }

    @Test fun capturesWithoutAFileAreReportedNotBackedUp() {
        val w = Backup.write(ByteArrayOutputStream(), listOf(cap("cap_a", file("cap_a.jpg", "x")), cap("gone", "file:///nowhere/gone.jpg")), trips, "now")
        assertEquals(Backup.Written(1, 1), w)
    }

    @Test fun recordWhoseOriginalIsNotInTheZipIsSkipped() {
        val r = restore(zip(index(cap("cap_a", "cap_a.jpg"))))
        assertTrue(r.captures.isEmpty()); assertEquals(1, r.unreadable)
    }

    @Test fun pathsCannotEscapeTheMediaFolder() {
        val r = restore(zip(index(cap("evil", "../../evil.jpg"), cap("evil2", "/etc/evil.jpg")), "media/../../evil.jpg" to "x", "../../evil.jpg" to "x"))
        assertTrue(r.captures.isEmpty())
        assertTrue(to.list()!!.isEmpty())
        assertFalse(File(tmp.root.parentFile, "evil.jpg").exists())
    }

    @Test fun otherZipsAndNewerVersionsAreRefusedClearly() {
        assertThrows(Backup.InvalidBackup::class.java) { restore("not a zip".toByteArray()) }
        assertThrows(Backup.InvalidBackup::class.java) { restore(zip(null, "photo.jpg" to "x")) }
        assertThrows(Backup.InvalidBackup::class.java) { restore(zip("{}")) }
        assertThrows(Backup.InvalidBackup::class.java) { restore(zip(index(version = 99))) }
    }

    @Test fun cutOffBackupLeavesNothingBehind() {
        val bytes = backup(listOf(cap("cap_a", file("cap_a.jpg", "a".repeat(50_000).map { ('a'..'z').random() }.joinToString("")))))
        assertThrows(Exception::class.java) { restore(bytes.copyOf(bytes.size / 2)) }
        assertTrue(to.list()!!.isEmpty()); assertFalse(staging.exists())
    }
}
