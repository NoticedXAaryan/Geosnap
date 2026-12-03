package com.geosnap.app.feature.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.geosnap.app.core.media.*
import com.geosnap.app.core.model.Capture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun PhotoLayoutEditor(items: List<Capture>, saved: PhotoLayoutDraft?, save: (PhotoLayoutDraft) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val ids = remember(items) { items.map { it.id } }
    val options = Layout.entries.filter { ids.size in it.slots }
    var draft by remember(ids) { mutableStateOf(saved?.takeIf {
        it.version == 1 && it.ids.size == ids.size && it.ids.toSet() == ids.toSet() && options.any { layout -> layout.name == it.layout }
    } ?: PhotoLayoutDraft(ids, options.first().name)) }
    var previous by remember { mutableStateOf<PhotoLayoutDraft?>(null) }
    fun adjust(next: PhotoLayoutDraft) {
        previous = draft
        draft = next
    }
    var result by remember(draft) { mutableStateOf<File?>(null) }
    var error by remember(draft) { mutableStateOf<String?>(null) }
    LaunchedEffect(draft, items) {
        delay(250)
        var preview: File? = null
        try {
            result = withContext(Dispatchers.IO) {
                renderLayout(File(context.cacheDir, "exports"), draft, items.associateBy { it.id }).also { preview = it }
            }
        } catch (e: CancellationException) { preview?.delete(); throw e }
        catch (e: Exception) { error = e.message ?: "Could not prepare the preview." }
    }
    val shared = remember(result) { AtomicBoolean(false) }
    DisposableEffect(result) {
        val preview = result
        onDispose { if (!shared.get()) preview?.delete() }
    }
    AlertDialog(onDismissRequest = { save(draft); dismiss() }, title = { Text("Photo layout") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            result?.let { AsyncImage(it, "Export preview", Modifier.fillMaxWidth().height(210.dp)) }
                ?: Text(error ?: "Preparing preview…")
            options.forEach { layout ->
                TextButton(onClick = { draft = draft.copy(layout = layout.name) }) { Text((if (draft.layout == layout.name) "✓ " else "") + layout.title) }
            }
            OutlinedTextField(draft.title, { draft = draft.copy(title = it.take(140)) }, label = { Text("Title") }, singleLine = true)
            @Composable fun option(label: String, checked: Boolean, change: (Boolean) -> Unit) {
                Row { Checkbox(checked, change); Text(label, Modifier.padding(top = 12.dp)) }
            }
            option("Dark paper", draft.dark) { draft = draft.copy(dark = it) }
            option("Crop to fill frames", draft.fill) { draft = draft.copy(fill = it) }
            if (draft.fill) draft.ids.forEachIndexed { index, id ->
                Text("Frame ${index + 1} crop position")
                Row {
                    listOf("Start" to 0f, "Center" to .5f, "End" to 1f).forEach { (label, value) ->
                        TextButton(onClick = { adjust(draft.copy(cropPosition = draft.cropPosition + (id to value))) }) {
                            Text(if ((draft.cropPosition[id] ?: .5f) == value) "✓ $label" else label)
                        }
                    }
                }
            }
            option("Include place", draft.showPlace) { draft = draft.copy(showPlace = it) }
            option("Include date", draft.showDate) { draft = draft.copy(showDate = it) }
            option("Include notes", draft.showNote) { draft = draft.copy(showNote = it) }
            if (ids.size > 1) draft.ids.forEachIndexed { index, id ->
                if (index > 0) TextButton(onClick = {
                    val order = draft.ids.toMutableList()
                    order.removeAt(index)
                    order.add(index - 1, id)
                    adjust(draft.copy(ids = order))
                }) { Text("Move photo ${index + 1} up") }
            }
            previous?.let { old ->
                TextButton(onClick = { draft = old; previous = null }) { Text("Undo adjustment") }
            }
            TextButton(onClick = { adjust(PhotoLayoutDraft(ids, options.first().name)) }) { Text("Reset layout") }
        }
    }, confirmButton = {
        TextButton(enabled = result != null, onClick = { result?.let { save(draft); shared.set(true); Share.image(context, it) } }) { Text("Share JPEG") }
    }, dismissButton = { TextButton(onClick = { save(draft); dismiss() }) { Text("Save draft") } })
}
