package com.geosnap.app.core.media

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.data.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant

/** Runs one backup or restore at a time, independent of the screen that started it. */
class BackupRunner(
    private val context: Context,
    private val scope: CoroutineScope,
    private val captures: CaptureRepository,
    private val prefs: PreferencesRepository,
    private val saver: CaptureSaver,
) {
    sealed interface State {
        data object Idle : State
        data class Working(val label: String, val fraction: Float?) : State
        data class Finished(val message: String, val ok: Boolean) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    fun backUp(target: Uri) = run("Backing up…") {
        val result = try {
            val out = context.contentResolver.openOutputStream(target, "wt") ?: error("Couldn't open that location.")
            out.use { Backup.write(it, captures.captures.value, prefs.prefs.value.trips, Instant.now().toString()) { f -> progress("Backing up…", f) } }
        } catch (e: Throwable) {
            // Half a backup looks like a whole one in a file list. Remove it.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            throw e
        }
        "Backed up ${count(result.captures)}." + if (result.missing > 0) " ${count(result.missing)} had no file on this phone and couldn't be included." else ""
    }

    fun restore(source: Uri) = run("Restoring…") {
        val existing = (captures.captures.value + captures.trash.value).map { it.id }.toSet()
        val input = context.contentResolver.openInputStream(source) ?: error("Couldn't open that file.")
        val result = input.use { Backup.read(it, existing, captures.mediaDir, File(context.filesDir, "restore-tmp")) { done, total -> progress("Restoring…", if (total > 0) done.toFloat() / total else null) } }
        prefs.update { p -> p.copy(trips = (p.trips + result.trips).distinctBy { it.id }) }
        captures.importAll(result.captures)
        saver.onRestored(result.captures)
        listOfNotNull(
            if (result.captures.isEmpty()) "Nothing new to restore." else "Restored ${count(result.captures.size)}.",
            if (result.alreadyHere > 0) "${count(result.alreadyHere)} already on this phone." else null,
            if (result.unreadable > 0) "${count(result.unreadable)} had no file in the backup." else null,
        ).joinToString(" ")
    }

    fun dismiss() { if (_state.value is State.Finished) _state.value = State.Idle }

    private fun count(n: Int) = "$n ${if (n == 1) "capture" else "captures"}"

    private fun progress(label: String, fraction: Float?) { _state.value = State.Working(label, fraction) }

    private fun run(label: String, block: () -> String) {
        if (_state.value is State.Working) return
        progress(label, null)
        scope.launch(Dispatchers.IO) {
            _state.value = try {
                State.Finished(block(), ok = true)
            } catch (e: Backup.InvalidBackup) {
                State.Finished(e.message.orEmpty(), ok = false)
            } catch (_: Exception) {
                State.Finished("That didn't finish. Check there's enough free space and try again. Your photos on this phone are unchanged.", ok = false)
            }
        }
    }
}
