package com.geosnap.app.core.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.data.PreferencesRepository
import com.geosnap.app.core.geo.Http
import com.geosnap.app.core.geo.WeatherClient
import com.geosnap.app.core.location.LocationRepository
import com.geosnap.app.core.logic.Captures
import com.geosnap.app.core.logic.FileNames
import com.geosnap.app.core.logic.PlaceKind
import com.geosnap.app.core.logic.ShutterSnapshot
import com.geosnap.app.core.logic.StampInput
import com.geosnap.app.core.logic.StampOptions
import com.geosnap.app.core.logic.buildStamp
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.LibrarySaveMode
import com.geosnap.app.core.model.MediaKind
import com.geosnap.app.core.model.OverlayStyle
import com.geosnap.app.core.model.Preferences
import com.geosnap.app.core.stamp.StampRenderer
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * Saves captures the moment the shutter fires, then finishes them one at a time in the background:
 * place + weather lookup → full-resolution stamped copy (photos) or burned-in geotag (videos) →
 * thumbnail → album copy named after the place. Survives restarts: pending captures resume at launch.
 */
class CaptureSaver(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repo: CaptureRepository,
    private val prefs: PreferencesRepository,
    private val location: LocationRepository,
    private val weather: WeatherClient,
    private val http: Http,
) {
    val renderer = StampRenderer(context)
    private data class Job(val id: String, val thumbOnly: Boolean = false)
    private val queue = Channel<Job>(Channel.UNLIMITED)
    private val _saved = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Emits a capture id when its file is safely stored (drives the green "saved" blink). */
    val saved: SharedFlow<String> = _saved

    init {
        scope.launch(Dispatchers.Default) {
            // Off the main thread: decoding, thumbnails and album copies must never stall the viewfinder.
            for (job in queue) try { if (job.thumbOnly) remakeThumb(job.id) else finish(job.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    fun newFile(id: String, kind: MediaKind): File = File(repo.mediaDir, "$id.${if (kind == MediaKind.Video) "mp4" else "jpg"}")

    /** Re-queue anything left half-done by a previous run. */
    fun resumePending() {
        scope.launch {
            repo.loaded.collect { loaded ->
                if (!loaded) return@collect
                val live = repo.captures.value
                live.filter { it.pendingStamp }.reversed().forEach { queue.trySend(Job(it.id)) }
                // Up to 1.1.2, hiding a location could leave the old stamp, address and all, in place. Replace those.
                val stale = live.filter { !it.pendingStamp && describePlace(it).kind == PlaceKind.Hidden && it.stampedUri?.substringBeforeLast('.')?.endsWith("_stamped") == true }
                if (stale.isNotEmpty()) restamp(stale.map { it.id }.toSet())
            }
        }
    }

    /** Record a capture whose original file is already written. */
    fun onCaptured(id: String, kind: MediaKind, file: File, snap: ShutterSnapshot, durationMs: Long? = null, tripId: String? = null): Capture {
        val (w, h) = dimensions(file, kind)
        val c = Capture(
            id = id,
            kind = kind,
            uri = "file://${file.absolutePath}",
            width = w,
            height = h,
            durationMs = durationMs,
            capturedAt = snap.capturedAt,
            tripId = tripId,
            tzOffsetMinutes = snap.tzOffsetMinutes,
            fix = snap.fix,
            fixStatus = snap.fixStatus,
            fixAgeMs = snap.fixAgeMs,
            place = snap.place,
            pendingStamp = true,
        )
        repo.add(c)
        _saved.tryEmit(id)
        queue.trySend(Job(id))
        return c
    }

    /** Re-render the stamped copy after the place, note or stamp settings change. */
    fun restamp(id: String) = restamp(setOf(id))

    fun restamp(ids: Set<String>) {
        repo.update(ids) { it.copy(pendingStamp = true) }
        ids.forEach { queue.trySend(Job(it)) }
    }

    /** Bring captures back from Recently deleted, finishing any that were deleted before their stamp was ready. */
    fun restoreDeleted(ids: Set<String>) {
        repo.restore(ids)
        ids.filter { repo.get(it)?.pendingStamp == true }.forEach { queue.trySend(Job(it)) }
    }

    /** Captures that came out of a backup: make thumbnails, and stamps only where the backup had none. */
    fun onRestored(list: List<Capture>) = list.forEach { queue.trySend(Job(it.id, thumbOnly = !it.pendingStamp)) }

    private fun remakeThumb(id: String) {
        val c = repo.get(id) ?: return
        val file = CaptureRepository.fileOf(c.uri)?.let { makeThumb(c, it) } ?: return
        repo.update(id) { it.copy(thumbUri = "file://${file.absolutePath}") }
    }

    private sealed interface Stamped {
        data class Done(val file: File) : Stamped
        /** Nothing to draw, or stamping is switched off. */
        data object None : Stamped
        data object Failed : Stamped
    }

    private fun dimensions(file: File, kind: MediaKind): Pair<Int?, Int?> = runCatching {
        if (kind == MediaKind.Photo) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, o)
            val rot = ExifInterface(file.absolutePath).rotationDegrees
            if (rot == 90 || rot == 270) o.outHeight to o.outWidth else o.outWidth to o.outHeight
        } else videoSize(file).let { it.first to it.second }
    }.getOrDefault(null to null)

    private suspend fun finish(id: String) {
        var c = repo.get(id) ?: return
        val p = prefs.prefs.value
        val fix = c.fix
        if (fix != null && p.onlineLookup && c.weather == null) {
            weather.fetch(fix.latitude, fix.longitude)?.let { w -> c = c.copy(weather = w); repo.update(id) { it.copy(weather = w) } }
        }
        if (fix != null && c.place == null) {
            location.resolve(fix.latitude, fix.longitude, fix.accuracy)?.let { pl -> c = c.copy(place = pl); repo.update(id) { it.copy(place = pl) } }
        }
        val original = CaptureRepository.fileOf(c.uri) ?: return
        val result: Stamped = try {
            when (c.kind) {
                MediaKind.Photo -> renderPhoto(c, original, p)
                MediaKind.Video -> if (p.stampVideos) burnVideo(c, original, p) else Stamped.None
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) { // includes running out of memory on a very large photo
            Stamped.Failed
        }
        val stamped = (result as? Stamped.Done)?.file
        // An outdated stamped copy may show a place the user has since changed or hidden. Keep it only when
        // re-rendering failed and there is nothing to hide.
        val keepOld = result == Stamped.Failed && describePlace(c).kind != PlaceKind.Hidden
        // Thumbnails come from the original: a stamp shrunk to tile size is just noise.
        val thumb = if (c.thumbUri?.let { CaptureRepository.fileOf(it)?.exists() } == true) null else runCatching { makeThumb(c, original) }.getOrNull()
        val name = FileNames.forCapture(describePlace(c).primary.takeIf { describePlace(c).locationVisible }, c.capturedAt, c.tzOffsetMinutes, c.kind)
        val existingAlbum = c.albumAssetId
        var albumStamped = c.albumStamped
        val albumId = when {
            existingAlbum != null -> {
                if (albumStamped == true && stamped != null) withContext(Dispatchers.IO) { runCatching { replaceInAlbum(existingAlbum, stamped) } }
                existingAlbum
            }
            c.restored -> null
            else -> withContext(Dispatchers.IO) { runCatching { saveToAlbum(c, p, original, stamped, name) }.getOrNull() }
                ?.also { albumStamped = p.librarySave == LibrarySaveMode.Stamped && stamped != null }
        }
        val oldStamp = c.stampedUri?.let { CaptureRepository.fileOf(it) }
        repo.update(id) {
            it.copy(
                // The place changed again while this was rendering: the next run, already queued, finishes it.
                pendingStamp = it.override != c.override || it.place != c.place,
                stampedUri = stamped?.let { f -> "file://${f.absolutePath}" } ?: it.stampedUri.takeIf { keepOld },
                thumbUri = thumb?.let { f -> "file://${f.absolutePath}" } ?: it.thumbUri,
                albumAssetId = albumId,
                albumStamped = albumStamped,
            )
        }
        if (!keepOld && oldStamp != null && oldStamp != stamped) oldStamp.delete()
        // Deleted for good while it was being processed: don't leave files behind.
        if (repo.get(id) == null) listOfNotNull(stamped, thumb).forEach { it.delete() }
    }

    /** A new name each time, so image caches never show the previous version. */
    private fun stampedFile(c: Capture, ext: String) = File(repo.mediaDir, "${c.id}_stamped_${System.currentTimeMillis().toString(36)}.$ext")

    private fun stampFor(c: Capture, p: Preferences) = buildStamp(
        StampInput(c.fix, c.fixStatus, c.place, c.override, c.capturedAt, c.tzOffsetMinutes, c.weather),
        StampOptions.from(p),
    )

    private suspend fun tilesFor(c: Capture, p: Preferences): Bitmap? {
        val fix = c.fix ?: return null
        if (!describePlace(c).locationVisible || p.overlayStyle != OverlayStyle.Map || !p.onlineLookup) return null
        return renderer.loadTiles(http, fix.latitude, fix.longitude, p.mapStyle)
    }

    private suspend fun renderPhoto(c: Capture, original: File, p: Preferences): Stamped = withContext(Dispatchers.Default) {
        val content = stampFor(c, p)
        // A hidden location still needs a copy without embedded GPS, even when there is no text to draw.
        if (content.isEmpty && describePlace(c).kind != PlaceKind.Hidden) return@withContext Stamped.None
        val tiles = tilesFor(c, p)
        val src = decodeUpright(original.absolutePath, 4096) ?: return@withContext Stamped.Failed
        val bmp = if (src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true).also { src.recycle() }
        if (!content.isEmpty) renderer.draw(Canvas(bmp), bmp.width.toFloat(), bmp.height.toFloat(), content, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle)
        tiles?.recycle()
        val out = stampedFile(c, "jpg")
        try {
            FileOutputStream(out).use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } catch (e: Exception) {
            out.delete() // a full disk leaves half a photo
            throw e
        } finally { bmp.recycle() }
        copyExif(original, out, describePlace(c).locationVisible)
        Stamped.Done(out)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun burnVideo(c: Capture, original: File, p: Preferences): Stamped {
        val content = stampFor(c, p)
        if (content.isEmpty) return Stamped.None
        val (w, h) = videoSize(original)
        if (w == null || h == null) return Stamped.Failed
        val tiles = tilesFor(c, p)
        val overlayBmp = withContext(Dispatchers.Default) {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                renderer.draw(Canvas(it), w.toFloat(), h.toFloat(), content, p.overlayStyle, p.overlayPosition, tiles, p.mapStyle)
            }
        }
        tiles?.recycle()
        val out = stampedFile(c, "mp4")
        val ok = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val overlay = BitmapOverlay.createStaticBitmapOverlay(overlayBmp)
                val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(original)))
                    .setEffects(Effects(ImmutableList.of(), ImmutableList.of<androidx.media3.common.Effect>(OverlayEffect(ImmutableList.of<androidx.media3.effect.TextureOverlay>(overlay)))))
                    .build()
                // Keep the original's bitrate: the encoder default is noticeably softer than CameraX's recording.
                val srcBitrate = runCatching {
                    MediaMetadataRetriever().let { r -> try { r.setDataSource(original.absolutePath); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() } finally { r.release() } }
                }.getOrNull()
                val t = Transformer.Builder(context)
                    .apply {
                        if (srcBitrate != null && srcBitrate > 0) setEncoderFactory(
                            androidx.media3.transformer.DefaultEncoderFactory.Builder(context)
                                .setRequestedVideoEncoderSettings(androidx.media3.transformer.VideoEncoderSettings.Builder().setBitrate(srcBitrate).build())
                                .build(),
                        )
                    }
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(true) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if (cont.isActive) cont.resume(false) }
                    })
                    .build()
                t.start(edited, out.absolutePath)
                cont.invokeOnCancellation { t.cancel() }
            }
        }
        overlayBmp.recycle()
        return if (ok && out.length() > 0) Stamped.Done(out) else { out.delete(); Stamped.Failed }
    }

    /** Display size of a video (rotation applied). */
    private fun videoSize(file: File): Pair<Int?, Int?> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) h to w else w to h
        } catch (_: Exception) { null to null } finally { r.release() }
    }

    private fun makeThumb(c: Capture, file: File): File? {
        val bmp: Bitmap = if (c.kind == MediaKind.Photo) decodeUpright(file.absolutePath, 480) ?: return null
        else {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480) ?: return null
                else return null // API 26 cannot decode a bounded video thumbnail.
            } finally { r.release() }
        }
        val out = File(repo.thumbDir, "${c.id}.jpg")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bmp.recycle()
        return out
    }

    private fun saveToAlbum(c: Capture, p: Preferences, original: File, stamped: File?, name: String): String? {
        if (p.librarySave == LibrarySaveMode.Off) return null
        val src = if (p.librarySave == LibrarySaveMode.Stamped) stamped ?: original else original
        val video = c.kind == MediaKind.Video
        val mime = if (video) "video/mp4" else "image/jpeg"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/GeoSnap")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), "GeoSnap").apply { mkdirs() }
                @Suppress("DEPRECATION")
                put(MediaStore.MediaColumns.DATA, File(dir, name).absolutePath)
            }
        }
        val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: return null
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { out -> src.inputStream().use { it.copyTo(out) } }
            if (Build.VERSION.SDK_INT >= 29) resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri.toString()
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Refresh our own album copy after the place or stamp changed. Does nothing if the user removed it. */
    private fun replaceInAlbum(uri: String, file: File) {
        context.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    companion object {
        /** Decode with EXIF rotation applied, long edge at most [maxEdge]. */
        fun decodeUpright(path: String, maxEdge: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true }
            val raw = try { BitmapFactory.decodeFile(path, opts) } catch (_: OutOfMemoryError) {
                BitmapFactory.decodeFile(path, opts.apply { inSampleSize = sample * 2 })
            } ?: return null
            val scaled = if (max(raw.width, raw.height) > maxEdge) {
                val k = maxEdge.toFloat() / max(raw.width, raw.height)
                Bitmap.createScaledBitmap(raw, (raw.width * k).toInt(), (raw.height * k).toInt(), true).also { if (it !== raw) raw.recycle() }
            } else raw
            val rot = runCatching { ExifInterface(path).rotationDegrees }.getOrDefault(0)
            if (rot == 0) return scaled
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, m, true).also { if (it !== scaled) scaled.recycle() }
        }

        private val EXIF_TAGS = listOf(
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
        )

        /** The stamped copy keeps the original's GPS and time tags (it is already upright). */
        fun copyExif(from: File, to: File, locationVisible: Boolean) = runCatching {
            val src = ExifInterface(from.absolutePath)
            val dst = ExifInterface(to.absolutePath)
            EXIF_TAGS.filter { locationVisible || !it.startsWith("GPS") }.forEach { tag -> src.getAttribute(tag)?.let { dst.setAttribute(tag, it) } }
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.saveAttributes()
        }

        fun newCaptureId() = Captures.newId()
    }
}
