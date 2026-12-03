package com.geosnap.app.core.data

import android.content.Context
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.io.File

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/** A JSON file written atomically (temp file + rename), so a crash mid-write never loses data. */
class JsonFile<T>(private val file: File, private val serializer: KSerializer<T>) {
    fun read(): T? = runCatching {
        if (!file.exists()) null else AppJson.decodeFromString(serializer, file.readText())
    }.getOrNull()

    fun write(value: T) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(AppJson.encodeToString(serializer, value))
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }
}

/** All captures, newest first. Every change is saved straight away on a background thread. */
class CaptureRepository(context: Context, private val scope: CoroutineScope) {
    val mediaDir: File = File(context.filesDir, "media").apply { mkdirs() }
    val thumbDir: File = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val store = JsonFile(File(context.filesDir, "captures.json"), ListSerializer(Capture.serializer()))
    private val writeLock = Mutex()
    private val _captures = MutableStateFlow<List<Capture>>(emptyList())
    val captures: StateFlow<List<Capture>> = _captures.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            _captures.value = Captures.normalize(store.read().orEmpty())
            _loaded.value = true
        }
    }

    fun get(id: String) = _captures.value.firstOrNull { it.id == id }

    private fun persist() {
        scope.launch(Dispatchers.IO) { writeLock.withLock { store.write(_captures.value) } }
    }

    fun add(c: Capture) {
        _captures.update { Captures.normalize(listOf(c) + it) }
        persist()
    }

    fun update(id: String, change: (Capture) -> Capture) {
        _captures.update { list -> list.map { if (it.id == id) change(it) else it } }
        persist()
    }

    fun fileUnder(ids: Set<String>, tripId: String?) {
        _captures.update { list -> list.map { if (it.id in ids) it.copy(tripId = tripId) else it } }
        persist()
    }

    fun delete(ids: Set<String>) {
        val gone = _captures.value.filter { it.id in ids }
        _captures.update { list -> list.filterNot { it.id in ids } }
        persist()
        scope.launch(Dispatchers.IO) {
            for (c in gone) listOfNotNull(c.uri, c.stampedUri, c.thumbUri).forEach { uri -> fileOf(uri)?.delete() }
        }
    }

    /** Merge records imported from elsewhere (v0), skipping ids we already have. */
    fun importAll(list: List<Capture>) {
        _captures.update { Captures.normalize(it + list) }
        persist()
    }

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
        scope.launch(Dispatchers.IO) { writeLock.withLock { store.write(_prefs.value) } }
    }
}
