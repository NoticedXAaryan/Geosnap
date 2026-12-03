package com.geosnap.app.feature.viewer

import android.content.Context
import android.net.Uri
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.geosnap.app.core.design.CameraColors
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.SpaceMono
import com.geosnap.app.core.design.springPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * GeoSnap's own video player: tap to show/hide controls, big play button, scrubber with times,
 * mute, playback speed, and trim (pick a range, save a trimmed copy).
 */
@Composable
fun VideoPlayer(file: File, active: Boolean, onTrim: (startMs: Long, endMs: Long) -> Unit, modifier: Modifier = Modifier, trimming: Boolean = false) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
        }
    }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var aspect by remember { mutableFloatStateOf(9f / 16f) }
    var muted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var controls by remember { mutableStateOf(true) }
    var trimMode by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(0f..1f) }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: VideoSize) { if (size.width > 0 && size.height > 0) aspect = size.width * size.pixelWidthHeightRatio / size.height }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) duration = player.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED) { player.seekTo(if (trimMode) (range.start * duration).toLong() else 0); player.pause(); controls = true }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(active) { if (!active) player.pause() }
    LaunchedEffect(playing) {
        while (playing) {
            position = player.currentPosition
            if (trimMode && duration > 0 && position >= (range.endInclusive * duration).toLong()) { player.pause(); player.seekTo((range.start * duration).toLong()) }
            delay(100)
        }
    }
    LaunchedEffect(controls, playing) { if (controls && playing && !trimMode) { delay(2600); controls = false } }

    Box(modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { controls = !controls }.testTag("video-player"), contentAlignment = Alignment.Center) {
        AndroidView(factory = { SurfaceView(it).also { v -> player.setVideoSurfaceView(v) } }, modifier = Modifier.fillMaxWidth().aspectRatio(aspect))

        AnimatedVisibility(controls || !playing, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.align(Alignment.Center).size(72.dp).springPress(onClick = { if (playing) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() } }, scaleTo = 0.9f, label = if (playing) "Pause" else "Play")
                        .clip(CircleShape).background(Color(0x8C000000)).border(0.5.dp, Color(0x33FFFFFF), CircleShape).testTag("video-play"),
                    contentAlignment = Alignment.Center,
                ) { GeoIconView(if (playing) PauseGlyph else Icons.play, 30.dp, Color.White, filled = true) }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 104.dp)
                        .clip(RoundedCornerShape(22.dp)).background(Color(0xB3101012)).padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    if (trimMode) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmt((range.start * duration).toLong()), style = Geo.t.meta.copy(fontFamily = SpaceMono, color = CameraColors.selected))
                            Text("Trim · ${fmt(((range.endInclusive - range.start) * duration).toLong())}", style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
                            Text(fmt((range.endInclusive * duration).toLong()), style = Geo.t.meta.copy(fontFamily = SpaceMono, color = CameraColors.selected))
                        }
                        RangeSlider(
                            value = range,
                            onValueChange = { r -> val start = r.start != range.start; range = r; player.seekTo(((if (start) r.start else r.endInclusive) * duration).toLong()) },
                            colors = SliderDefaults.colors(thumbColor = CameraColors.selected, activeTrackColor = CameraColors.selected, inactiveTrackColor = Color(0x33FFFFFF)),
                            modifier = Modifier.testTag("trim-range"),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Pill("Cancel", Modifier.weight(1f)) { trimMode = false; range = 0f..1f }
                            Pill(if (trimming) "Saving…" else "Save trimmed copy", Modifier.weight(2f), highlight = true, enabled = !trimming && range.endInclusive - range.start > 0.02f) {
                                onTrim((range.start * duration).toLong(), (range.endInclusive * duration).toLong())
                                trimMode = false
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(fmt(position), style = Geo.t.meta.copy(fontFamily = SpaceMono, color = Color.White))
                            Slider(
                                value = if (duration > 0) position.toFloat() / duration else 0f,
                                onValueChange = { v -> position = (v * duration).toLong(); player.seekTo(position); controls = true },
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color(0x40FFFFFF)),
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(32.dp).testTag("video-scrubber"),
                            )
                            Text(fmt(duration), style = Geo.t.meta.copy(fontFamily = SpaceMono, color = Color(0xB3FFFFFF)))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SmallBtn(if (muted) Icons.mic else Icons.mic, if (muted) "Unmute" else "Mute", active = !muted) { muted = !muted; player.volume = if (muted) 0f else 1f }
                            SmallText("${if (speed % 1f == 0f) speed.toInt() else speed}×", "Playback speed") {
                                speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
                                player.playbackParameters = PlaybackParameters(speed)
                            }
                            SmallBtn(Icons.tune, "Trim", active = false, testTag = "video-trim") { trimMode = true; controls = true; player.pause() }
                        }
                    }
                }
            }
        }
    }
}

private val PauseGlyph = com.geosnap.app.core.design.GeoIcon(String(Character.toChars(0xF478)), String(Character.toChars(0xF478)))

@Composable
private fun Pill(label: String, modifier: Modifier, highlight: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).springPress(onClick = onClick, enabled = enabled, label = label).clip(RoundedCornerShape(50))
            .background(if (highlight) CameraColors.selected else Color(0x26FFFFFF)),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Geo.t.label.copy(fontSize = 13.sp, color = if (highlight) Color(0xFF0C0C0E) else Color.White)) }
}

@Composable
private fun SmallBtn(icon: com.geosnap.app.core.design.GeoIcon, label: String, active: Boolean, testTag: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).springPress(onClick = onClick, scaleTo = 0.9f, label = label).padding(horizontal = 10.dp).then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GeoIconView(icon, 18.dp, if (active) Color.White else Color(0x80FFFFFF))
        Text(label, style = Geo.t.label.copy(fontSize = 12.sp, color = Color.White))
    }
}

@Composable
private fun SmallText(text: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).springPress(onClick = onClick, scaleTo = 0.9f, label = label).clip(RoundedCornerShape(50)).background(Color(0x1FFFFFFF)).padding(horizontal = 14.dp)
            .semantics { contentDescription = "$label $text" },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Geo.t.label.copy(fontSize = 13.sp, color = Color.White)) }
}

/** Cut [input] to [startMs, endMs] into [output] (no re-encode when possible). */
@OptIn(UnstableApi::class)
suspend fun trimVideo(context: Context, input: File, output: File, startMs: Long, endMs: Long): Boolean = suspendCancellableCoroutine { cont ->
    val item = MediaItem.Builder().setUri(Uri.fromFile(input))
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build())
        .build()
    val t = Transformer.Builder(context)
        .experimentalSetTrimOptimizationEnabled(true)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(true) }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if (cont.isActive) cont.resume(false) }
        })
        .build()
    t.start(EditedMediaItem.Builder(item).build(), output.absolutePath)
    cont.invokeOnCancellation { t.cancel() }
}
