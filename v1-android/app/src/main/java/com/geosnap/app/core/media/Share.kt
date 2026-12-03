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

    /**
     * UPI support. The receiver address comes from the build (local.properties → BuildConfig) and is
     * never shown as text in the app; the UPI app shows it on its own confirm screen, as UPI requires.
     */
    fun supportUpi(context: Context, amountInr: Int?): Boolean {
        val vpa = BuildConfig.SUPPORT_UPI.trim()
        if (vpa.isBlank()) return false
        val uri = Uri.Builder().scheme("upi").authority("pay")
            .appendQueryParameter("pa", vpa)
            .appendQueryParameter("pn", "GeoSnap")
            .appendQueryParameter("tn", "Support GeoSnap")
            .appendQueryParameter("cu", "INR")
            .apply { if (amountInr != null) appendQueryParameter("am", "$amountInr.00") }
            .build()
        val payment = Intent(Intent.ACTION_VIEW, uri)
        if (payment.resolveActivity(context.packageManager) == null) return false
        return try {
            context.startActivity(Intent.createChooser(payment, "Pay with"))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    val supportAvailable: Boolean get() = BuildConfig.SUPPORT_UPI.trim().matches(Regex("[A-Za-z0-9._+-]+@[A-Za-z0-9._-]+"))
}
