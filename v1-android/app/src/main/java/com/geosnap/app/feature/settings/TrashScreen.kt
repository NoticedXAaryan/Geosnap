package com.geosnap.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.geosnap.app.LocalApp
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.EmptyState
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind

/** Recently deleted: tap to choose, then bring back or remove for good. With nothing chosen the buttons act on everything. */
@Composable
fun TrashScreen(nav: NavHostController) {
    val app = LocalApp.current
    val trash by app.captures.trash.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var confirming by remember { mutableStateOf<Set<String>?>(null) }
    val chosen = trash.map { it.id }.filter { it in picked }.toSet()
    val target = chosen.ifEmpty { trash.map { it.id }.toSet() }

    Column(Modifier.fillMaxSize().background(Geo.c.background).statusBarsPadding().navigationBarsPadding().testTag("trash-screen")) {
        Row(Modifier.fillMaxWidth().padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            GeoIconButton(Icons.back, "Back", { nav.popBackStack() }, testTag = "back")
            Text("Recently deleted", style = Geo.t.title, modifier = Modifier.weight(1f).padding(start = Space.xs).semantics { heading() })
        }
        if (trash.isEmpty()) {
            EmptyState("Nothing here", "Deleted photos and videos stay here for ${Captures.TRASH_DAYS} days before they're removed for good.", Modifier.weight(1f))
            return@Column
        }
        Text(
            "Items are removed for good after ${Captures.TRASH_DAYS} days. Until then they still take up space.",
            style = Geo.t.caption, modifier = Modifier.padding(horizontal = Space.lg).padding(bottom = Space.md),
        )
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(trash, key = { it.id }) { item ->
                TrashTile(item, item.id in chosen, Modifier.animateItem()) { picked = if (item.id in picked) picked - item.id else picked + item.id }
            }
        }
        Row(Modifier.fillMaxWidth().padding(Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            GeoButton(if (chosen.isEmpty()) "Delete all" else "Delete ${chosen.size}", { confirming = target }, Modifier.weight(1f), ButtonVariant.Danger, testTag = "trash-delete")
            GeoButton(if (chosen.isEmpty()) "Restore all" else "Restore ${chosen.size}", { app.saver.restoreDeleted(target); picked = emptySet() }, Modifier.weight(1f), testTag = "trash-restore")
        }
    }

    confirming?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text("Delete for good?", style = Geo.t.title) },
            text = { Text("${ids.size} ${if (ids.size == 1) "item" else "items"} and the untouched ${if (ids.size == 1) "original" else "originals"} will be erased. This can't be undone. Copies in your phone's album are kept.", style = Geo.t.body) },
            confirmButton = { TextButton(onClick = { app.captures.purge(ids); picked = emptySet(); confirming = null }) { Text("Delete for good", color = Geo.c.danger) } },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text("Cancel", color = Geo.c.text) } },
            containerColor = Geo.c.surface,
        )
    }
}

@Composable
private fun TrashTile(item: Capture, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val days = Captures.trashDaysLeft(item)
    val left = if (days == 1L) "1 day left" else "$days days left"
    Box(
        modifier.aspectRatio(1f / 1.2f).clip(RoundedCornerShape(Radius.thumb)).background(Geo.c.surfaceVariant)
            .clickable(role = Role.Checkbox, onClick = onClick).testTag("trash-item-${item.id}")
            .semantics { selected = picked; contentDescription = "${item.kind.name.lowercase()}, ${describePlace(item).primary}, $left" },
        contentAlignment = Alignment.Center,
    ) {
        val file = (item.thumbUri ?: if (item.kind == MediaKind.Photo) item.uri else null)?.let { CaptureRepository.fileOf(it) }
        if (file != null) AsyncImage(file, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(if (picked) 0.6f else 1f))
        else GeoIconView(Icons.video, 24.dp, Geo.c.textMuted)
        Text(
            left, style = Geo.t.label.copy(fontSize = 10.5.sp, color = Color.White),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 3.dp),
        )
        Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { GeoIconView(if (picked) Icons.checkCircle else Icons.circle, 22.dp, if (picked) Geo.c.highlight else Color.White, filled = picked) }
    }
}
