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
import com.geosnap.app.core.model.Capture
import com.geosnap.app.core.model.MediaKind
import java.io.File
import java.time.LocalDate

/** Share sheets and outside links. */
object Share {
    private fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file)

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

    fun csv(context: Context, list: List<Capture>) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "geosnap-records-${LocalDate.now()}.csv")
        file.writeText(Csv.export(list))
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .putExtra(Intent.EXTRA_SUBJECT, "GeoSnap records")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Export records"))
    }

    suspend fun workPackage(context: Context, list: List<Capture>) {
        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val out = File.createTempFile("geosnap-" + LocalDate.now() + "-", ".zip", dir)
            try {
                out.outputStream().use { stream -> WorkPackage.write(stream, list) { CaptureRepository.fileOf(it.uri) } }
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
