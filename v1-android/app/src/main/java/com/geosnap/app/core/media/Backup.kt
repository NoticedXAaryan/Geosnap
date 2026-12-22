package com.geosnap.app.core.media

import com.geosnap.app.core.data.AppJson
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Trip
import kotlinx.serialization.Serializable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One ZIP holding every capture: `backup.json` first (records and trips, with file names in place of
 * phone-specific paths), then the untouched originals and stamped copies under `media/`.
 */
object Backup {
    const val VERSION = 1
    private const val INDEX = "backup.json"
    private const val MAX_INDEX_BYTES = 64 * 1024 * 1024
    /** Only names GeoSnap writes itself; anything with a path in it is refused. */
    private val safeName = Regex("[A-Za-z0-9_-]+\\.(jpg|mp4)")

    @Serializable
    data class Index(val version: Int, val createdAt: String, val captures: List<Capture>, val trips: List<Trip>)

    data class Written(val captures: Int, val missing: Int)
    data class Restored(val captures: List<Capture>, val trips: List<Trip>, val alreadyHere: Int, val unreadable: Int)

    class InvalidBackup(message: String) : Exception(message)

    private fun nameOf(uri: String?) = uri?.let { CaptureRepository.fileOf(it) }?.name

    fun write(output: OutputStream, captures: List<Capture>, trips: List<Trip>, now: String, onProgress: (Float) -> Unit = {}): Written {
        fun usable(uri: String?) = uri?.let { CaptureRepository.fileOf(it) }?.takeIf { it.isFile && it.length() > 0 && safeName.matches(it.name) }
        val present = captures.filter { usable(it.uri) != null }
        val records = present.map { c ->
            c.copy(uri = nameOf(c.uri)!!, stampedUri = usable(c.stampedUri)?.name, thumbUri = null, albumAssetId = null, albumStamped = null)
        }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(1) // Photos and videos are already compressed.
            zip.putNextEntry(ZipEntry(INDEX))
            zip.write(AppJson.encodeToString(Index.serializer(), Index(VERSION, now, records, trips)).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            present.forEachIndexed { i, c ->
                listOfNotNull(usable(c.uri), usable(c.stampedUri)).forEach { file ->
                    zip.putNextEntry(ZipEntry("media/${file.name}"))
                    file.inputStream().use { it.copyTo(zip, 1 shl 16) }
                    zip.closeEntry()
                }
                onProgress((i + 1f) / present.size)
            }
        }
        return Written(present.size, captures.size - present.size)
    }

    /**
     * Adds what the backup has and this phone doesn't. Existing captures are never changed or replaced.
     * Files are unpacked into [staging] and moved into [mediaDir] only after the whole ZIP was read, so a
     * damaged or interrupted backup leaves nothing behind.
     */
    fun read(input: InputStream, existing: Set<String>, mediaDir: File, staging: File, onFile: (done: Int, total: Int) -> Unit = { _, _ -> }): Restored {
        staging.deleteRecursively()
        check(staging.mkdirs()) { "Couldn't create a temporary folder." }
        try {
            ZipInputStream(input.buffered()).use { zip ->
                val first = zip.nextEntry
                if (first == null || first.name != INDEX) throw InvalidBackup("This isn't a GeoSnap backup.")
                val text = readLimited(zip)
                val index = runCatching { AppJson.decodeFromString(Index.serializer(), text) }.getOrNull() ?: throw InvalidBackup("This backup is damaged and can't be read.")
                if (index.version > VERSION) throw InvalidBackup("This backup was made by a newer GeoSnap. Update the app first.")
                val fresh = index.captures.filter { it.id !in existing }
                val wanted = fresh.flatMap { listOfNotNull(it.uri, it.stampedUri) }.filter { safeName.matches(it) }.toSet()
                var done = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.removePrefix("media/")
                    if (name !in wanted) continue
                    File(staging, name).outputStream().use { zip.copyTo(it, 1 shl 16) }
                    onFile(++done, wanted.size)
                }
                // A record is only as good as its original.
                fun arrived(name: String?) = name != null && name in wanted && File(staging, name).length() > 0
                val usable = Captures.normalize(fresh.filter { arrived(it.uri) })
                val restored = usable.map { c ->
                    fun place(name: String): String {
                        val target = File(mediaDir, name)
                        val from = File(staging, name)
                        if (!from.renameTo(target)) from.copyTo(target, overwrite = true)
                        return "file://${target.absolutePath}"
                    }
                    val stamped = c.stampedUri?.takeIf(::arrived)?.let(::place)
                    c.copy(uri = place(c.uri), stampedUri = stamped, thumbUri = null, albumAssetId = null, albumStamped = null, restored = true, pendingStamp = stamped == null)
                }
                return Restored(restored, index.trips, index.captures.size - fresh.size, fresh.size - restored.size)
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun readLimited(zip: ZipInputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val n = zip.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_INDEX_BYTES) throw InvalidBackup("This backup is damaged and can't be read.")
        }
        return out.toString("UTF-8")
    }
}
