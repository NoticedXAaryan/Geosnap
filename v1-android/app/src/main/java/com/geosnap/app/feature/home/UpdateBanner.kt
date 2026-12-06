package com.geosnap.app.feature.home

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geosnap.app.BuildConfig
import com.geosnap.app.LocalApp
import com.geosnap.app.core.data.AndroidRelease
import com.geosnap.app.core.data.UpdateProgress
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LogoMark
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import java.util.Locale

private const val PREFS = "updates"
private const val KEY_SEEN = "popup_seen_version"
private val Yellow = Color(0xFFFFE33B)
private val Ink = Color(0xFF171914)

private fun seenVersion(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SEEN, null)
private fun markSeen(context: Context, version: String) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SEEN, version).apply()

private fun mb(bytes: Long) = String.format(Locale.US, "%.1f MB", bytes / 1e6)

/** "2.1 of 5.0 MB · 42%" */
private fun counter(p: UpdateProgress.Downloading) =
    if (p.totalBytes > 0) "${mb(p.doneBytes)} of ${mb(p.totalBytes)} · ${((p.fraction ?: 0f) * 100).toInt()}%" else "${mb(p.doneBytes)} downloaded"

/**
 * Pops up once per new version. However it's closed, it won't pop up again for that version;
 * the update stays one tap away on the card at the top of Photos ([UpdateCard]).
 */
@Composable
fun UpdateDialog(forceShow: Boolean = false, onClosed: () -> Unit = {}) {
    val app = LocalApp.current
    val context = LocalContext.current
    val release by app.updates.available.collectAsStateWithLifecycle()
    var seen by remember { mutableStateOf(seenVersion(context)) }
    val r = release ?: return
    if (!forceShow && seen == r.versionName) return
    val close = { markSeen(context, r.versionName); seen = r.versionName; onClosed() }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Full-window box: the card is centred and never clipped, whatever its height.
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
                .systemBarsPadding().padding(Space.xl),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(Radius.xl)).background(Geo.c.surface)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(rememberScrollState()).padding(Space.xl).testTag("update-dialog"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                LogoMark(64.dp)
                Text("GeoSnap ${r.versionName} is here", style = Geo.t.title, textAlign = TextAlign.Center)
                Text(
                    listOfNotNull("You have ${BuildConfig.VERSION_NAME}", r.sizeBytes.takeIf { it > 0 }?.let(::mb)).joinToString(" · "),
                    style = Geo.t.caption, textAlign = TextAlign.Center,
                )
                if (r.notes.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Geo.c.surfaceVariant).padding(Space.md),
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Text("What's new", style = Geo.t.overline)
                        r.notes.forEach { n ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                GeoIconView(Icons.check, 16.dp, Geo.c.success, modifier = Modifier.padding(top = 2.dp))
                                Text(n, style = Geo.t.caption.copy(color = Geo.c.text))
                            }
                        }
                    }
                }
                UpdateSteps(r)
                GeoButton(
                    if (app.updates.progress.collectAsStateWithLifecycle().value is UpdateProgress.Downloading) "Hide (keeps downloading)" else "Later",
                    close, variant = ButtonVariant.Text, modifier = Modifier.fillMaxWidth(), testTag = "update-later",
                )
            }
        }
    }
}

/** The three steps, shared by the pop-up and the Photos card: download → install → done. */
@Composable
private fun UpdateSteps(r: AndroidRelease) {
    val app = LocalApp.current
    val context = LocalContext.current
    val progress by app.updates.progress.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.updates.onResume(context) }
    AnimatedContent(progress, contentKey = { it::class }, label = "update-steps") { p ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            when (p) {
                UpdateProgress.Idle -> {
                    Text("Your photos, trips and settings stay as they are.", style = Geo.t.caption, textAlign = TextAlign.Center)
                    GeoButton("Download update", { app.updates.start(context, r) }, icon = Icons.download, modifier = Modifier.fillMaxWidth(), testTag = "update-now")
                }
                is UpdateProgress.Downloading -> {
                    val live by app.updates.progress.collectAsStateWithLifecycle()
                    val d = live as? UpdateProgress.Downloading ?: p
                    val f = d.fraction
                    if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Yellow, trackColor = Geo.c.surfaceVariant, drawStopIndicator = {})
                    else LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Yellow, trackColor = Geo.c.surfaceVariant)
                    Text("Downloading… ${counter(d)}", style = Geo.t.label, modifier = Modifier.testTag("update-counter"))
                }
                is UpdateProgress.Ready -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        GeoIconView(Icons.checkCircle, 18.dp, Geo.c.success)
                        Text("Downloaded and checked. Ready to install.", style = Geo.t.label)
                    }
                    GeoButton("Install update", { app.updates.install(context) }, icon = Icons.upgrade, modifier = Modifier.fillMaxWidth(), testTag = "update-install")
                    Text("Android asks you to confirm. GeoSnap reopens updated.", style = Geo.t.caption, textAlign = TextAlign.Center)
                }
                UpdateProgress.NeedsPermission -> {
                    Text("Allow GeoSnap to install updates in the screen that opened, then come back. It continues by itself.", style = Geo.t.caption, textAlign = TextAlign.Center)
                    GeoButton("Install update", { app.updates.install(context) }, icon = Icons.upgrade, modifier = Modifier.fillMaxWidth(), testTag = "update-install")
                }
                is UpdateProgress.Failed -> {
                    Text(p.message, style = Geo.t.caption.copy(color = Geo.c.warning), textAlign = TextAlign.Center)
                    GeoButton("Try again", { app.updates.start(context, r) }, icon = Icons.refresh, modifier = Modifier.fillMaxWidth(), testTag = "update-retry")
                    if (p.browserFallback) GeoButton("Download in browser", { app.updates.openInBrowser(context, r) }, icon = Icons.external, variant = ButtonVariant.Tonal, modifier = Modifier.fillMaxWidth(), testTag = "update-browser")
                }
            }
        }
    }
}

/**
 * Card at the top of Photos while a newer version is out: always there, never in the way.
 * Shows the download counter and the Install button too, so the pop-up is never needed again.
 */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val context = LocalContext.current
    val release by app.updates.available.collectAsStateWithLifecycle()
    val progress by app.updates.progress.collectAsStateWithLifecycle()
    var details by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.updates.onResume(context) }
    val r = release
    AnimatedVisibility(r != null, modifier, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        if (r == null) return@AnimatedVisibility
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Geo.c.surface).border(1.dp, Yellow.copy(alpha = .55f), RoundedCornerShape(Radius.lg))
                .clickable { details = true }.padding(start = Space.md, end = Space.sm, top = Space.sm, bottom = Space.sm).testTag("update-card"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                LogoMark(36.dp)
                Column(Modifier.weight(1f)) {
                    Text("GeoSnap ${r.versionName} is available", style = Geo.t.label)
                    Text(
                        when (val p = progress) {
                            is UpdateProgress.Downloading -> counter(p)
                            is UpdateProgress.Ready -> "Downloaded · ready to install"
                            UpdateProgress.NeedsPermission -> "Allow installs, then tap Install"
                            is UpdateProgress.Failed -> "Download stopped · tap to retry"
                            UpdateProgress.Idle -> "See what's new"
                        },
                        style = Geo.t.caption,
                    )
                }
                when (progress) {
                    is UpdateProgress.Downloading -> {}
                    is UpdateProgress.Ready, UpdateProgress.NeedsPermission -> Pill("Install") { app.updates.install(context) }
                    else -> Pill("Update") { details = true }
                }
            }
            val p = progress
            if (p is UpdateProgress.Downloading) {
                val f = p.fraction
                if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth().padding(end = Space.sm).height(4.dp).clip(RoundedCornerShape(2.dp)), color = Yellow, trackColor = Geo.c.surfaceVariant, drawStopIndicator = {})
                else LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = Space.sm).height(4.dp).clip(RoundedCornerShape(2.dp)), color = Yellow, trackColor = Geo.c.surfaceVariant)
            }
        }
    }
    if (details) UpdateDialog(forceShow = true, onClosed = { details = false })
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(Yellow).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp).testTag("update-card-action")) {
        Text(text, style = Geo.t.label.copy(color = Ink))
    }
}
