package com.geosnap.app.core.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.logic.Csv
import com.geosnap.app.core.logic.GeoExport
import com.geosnap.app.core.logic.PlaceKind
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind
import java.io.File
import java.time.LocalDate

/** Share sheets and outside links. */
object Share {
    private fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file)

    /**
     * Whether the file that would be shared could give away a location the user has hidden. A stamped photo is
     * re-rendered without GPS; originals and videos still carry it.
     */
    fun mayLeakLocation(c: Capture, stamped: Boolean = true): Boolean =
        describePlace(c).kind == PlaceKind.Hidden && !(stamped && c.kind == MediaKind.Photo && c.stampedUri != null && !c.pendingStamp)

    fun captures(context: Context, list: List<Capture>, stamped: Boolean = true) {
        val uris = ArrayList(list.mapNotNull { c ->
            val f = CaptureRepository.fileOf(if (stamped) c.stampedUri ?: c.uri else c.uri) ?: return@mapNotNull null
            if (f.exists()) uriFor(context, f) else null
        })
        if (uris.isEmpty()) return
        val video = list.all { it.kind == MediaKind.Video }
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        intent.type = if (video) "video/mp4" else if (list.any { it.kind == MediaKind.Video }) "*/*" else "image/jpeg"
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    /** Shared files are copies in the cache; ones from earlier days are no longer being read by anyone. */
    fun clearOldExports(context: Context) {
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        File(context.cacheDir, "exports").listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    /** A route file other map apps open. Returns false when no capture has a location that may be shared. */
    fun mapFile(context: Context, list: List<Capture>, format: GeoExport.Format): Boolean {
        val points = GeoExport.points(list)
        if (points.isEmpty()) return false
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "geosnap-${LocalDate.now()}.${format.extension}")
        file.writeText(GeoExport.write(points, format))
        val intent = Intent(Intent.ACTION_SEND).setType(format.mime)
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Export map file"))
        return true
    }

    fun csv(context: Context, list: List<Capture>, tripTitles: Map<String, String> = emptyMap()) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "geosnap-records-${LocalDate.now()}.csv")
        file.writeText(Csv.export(list, tripTitles))
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .putExtra(Intent.EXTRA_SUBJECT, "GeoSnap records")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Export records"))
    }

    suspend fun workPackage(context: Context, list: List<Capture>, tripTitles: Map<String, String> = emptyMap()) {
        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val out = File.createTempFile("geosnap-" + LocalDate.now() + "-", ".zip", dir)
            try {
                out.outputStream().use { stream -> WorkPackage.write(stream, list, tripTitles) { CaptureRepository.fileOf(it.uri) } }
                out
            } catch (e: Exception) {
                out.delete()
                throw e
            }
        }
        val intent = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Export work package"))
    }

    fun image(context: Context, file: File) {
        val intent = Intent(Intent.ACTION_SEND).setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share layout"))
    }

    fun openUrl(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
        }
    }

    /** Support page (a hosted payment page). The receiving account is never in the app. */
    fun openSupport(context: Context) { if (supportAvailable) openUrl(context, BuildConfig.SUPPORT_URL.trim()) }

    val supportAvailable: Boolean get() = BuildConfig.SUPPORT_URL.trim().startsWith("https://")
}
