package com.geosnap.app.core.data

import android.content.Context
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.io.FileOutputStream

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/**
 * A JSON file that survives crashes and damage. Each write goes to a temp file that is flushed to disk,
 * the previous version is kept as `.bak`, and only then does the new one take its place. A file that
 * can't be read is set aside as `.damaged` (never overwritten) and the `.bak` copy is used instead.
 */
class JsonFile<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    /** Returns the value and whether something in the file had to be skipped. */
    private val decode: (String) -> Pair<T, Boolean> = { AppJson.decodeFromString(serializer, it) to false },
) {
    private val backup get() = File(file.parentFile, "${file.name}.bak")
    private val damaged get() = File(file.parentFile, "${file.name}.damaged")

    fun read(): T? {
        if (file.exists()) {
            val result = runCatching { decode(file.readText()) }.getOrNull()
            if (result != null) {
                if (result.second) runCatching { file.copyTo(damaged, overwrite = true) }
                return result.first
            }
            runCatching { move(file, damaged) }
        }
        return if (backup.exists()) runCatching { decode(backup.readText()).first }.getOrNull() else null
    }

    fun write(value: T) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tmp).use {
            it.write(AppJson.encodeToString(serializer, value).toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
        if (file.exists()) move(file, backup)
        move(tmp, file)
    }

    private fun move(from: File, to: File) {
        java.nio.file.Files.move(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }
}

/** Decodes record by record, so one unreadable capture can't hide all the others. */
internal fun decodeCaptures(text: String): Pair<List<Capture>, Boolean> {
    val items = AppJson.parseToJsonElement(text).jsonArray
    val good = items.mapNotNull { runCatching { AppJson.decodeFromJsonElement(Capture.serializer(), it) }.getOrNull() }
    return good to (good.size < items.size)
}

/** All captures, newest first. Every change is saved straight away on a background thread. */
class CaptureRepository(context: Context, private val scope: CoroutineScope) {
    val mediaDir: File = File(context.filesDir, "media").apply { mkdirs() }
    val thumbDir: File = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val store = JsonFile(File(context.filesDir, "captures.json"), ListSerializer(Capture.serializer()), ::decodeCaptures)
    private val lock = Any()
    /** Everything, including Recently deleted. This is what is saved. */
    private var all: List<Capture> = emptyList()
    private val _captures = MutableStateFlow<List<Capture>>(emptyList())
    val captures: StateFlow<List<Capture>> = _captures.asStateFlow()
    private val _trash = MutableStateFlow<List<Capture>>(emptyList())
    /** Recently deleted, most recently deleted first. */
    val trash: StateFlow<List<Capture>> = _trash.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val _saveFailed = MutableStateFlow(false)
    /** True while the last save didn't reach storage (almost always: the phone is full). */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()
    /** Changes made in quick succession collapse into one write of the latest list. */
    private val dirty = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch(Dispatchers.IO) {
            val stored = store.read().orEmpty()
            // Merge rather than replace: a photo may already have been taken while this was loading.
            mutate { it + stored }
            _loaded.value = true
            Captures.expiredTrash(_trash.value).takeIf { it.isNotEmpty() }?.let(::purge)
            // Saving starts only after loading, so a half-loaded list can never replace the stored one.
            for (signal in dirty) {
                val snapshot = synchronized(lock) { all }
                _saveFailed.value = runCatching { store.write(snapshot) }.isFailure
            }
        }
    }

    private inline fun mutate(change: (List<Capture>) -> List<Capture>) {
        synchronized(lock) {
            all = Captures.normalize(change(all))
            _captures.value = all.filter { it.deletedAt == null }
            _trash.value = all.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt }
        }
        dirty.trySend(Unit)
    }

    fun get(id: String): Capture? = synchronized(lock) { all.firstOrNull { it.id == id } }

    fun add(c: Capture) = mutate { listOf(c) + it }

    fun update(id: String, change: (Capture) -> Capture) = update(setOf(id), change)

    fun update(ids: Set<String>, change: (Capture) -> Capture) = mutate { list -> list.map { if (it.id in ids) change(it) else it } }

    fun fileUnder(ids: Set<String>, tripId: String?) = update(ids) { it.copy(tripId = tripId) }

    /** Deleting a trip never touches its photos; they become unfiled. */
    fun unfileTrip(tripId: String) = mutate { list -> list.map { if (it.tripId == tripId) it.copy(tripId = null) else it } }

    /** Move to Recently deleted. Files stay until [purge]. */
    fun trash(ids: Set<String>) {
        val now = java.time.Instant.now().toString()
        update(ids) { it.copy(deletedAt = now) }
    }

    fun restore(ids: Set<String>) = update(ids) { it.copy(deletedAt = null) }

    /** Remove for good, files included. */
    fun purge(ids: Set<String>) {
        val gone = synchronized(lock) { all.filter { it.id in ids } }
        mutate { list -> list.filterNot { it.id in ids } }
        scope.launch(Dispatchers.IO) {
            for (c in gone) listOfNotNull(c.uri, c.stampedUri, c.thumbUri).forEach { uri -> fileOf(uri)?.delete() }
        }
    }

    /** Merge records from a backup, skipping ids we already have. */
    fun importAll(list: List<Capture>) = mutate { it + list }

    companion object {
        fun fileOf(uri: String): File? = if (uri.startsWith("file://")) File(uri.removePrefix("file://")) else if (uri.startsWith("/")) File(uri) else null
    }
}

class PreferencesRepository(context: Context, private val scope: CoroutineScope) {
    private val store = JsonFile(File(context.filesDir, "preferences.json"), Preferences.serializer())
    private val writeLock = Mutex()
    private val _prefs = MutableStateFlow(store.read() ?: Preferences())
    val prefs: StateFlow<Preferences> = _prefs.asStateFlow()

    fun update(change: (Preferences) -> Preferences) {
        _prefs.update(change)
        scope.launch(Dispatchers.IO) { writeLock.withLock { runCatching { store.write(_prefs.value) } } }
    }
}
