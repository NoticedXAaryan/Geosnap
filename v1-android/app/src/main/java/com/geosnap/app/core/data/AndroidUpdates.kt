package com.geosnap.app.core.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.geo.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.net.URI
import java.security.MessageDigest

@Serializable
data class AndroidRelease(
    val appId: String,
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val releaseUrl: String,
    val sha256: String? = null,
) {
    fun isNewerFor(feed: URI, installed: Int): Boolean {
        if (appId != BuildConfig.APPLICATION_ID || versionCode <= installed) return false
        if (!versionName.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) return false
        return trustedAsset(downloadUrl, feed.host)
    }
}

/** Only HTTPS downloads from the feed's own host or this project's GitHub releases. */
internal fun trustedAsset(url: String, feedHost: String?): Boolean {
    val asset = runCatching { URI(url) }.getOrNull() ?: return false
    if (asset.scheme != "https" || asset.userInfo != null || asset.host.isNullOrEmpty()) return false
    return (feedHost != null && asset.host.equals(feedHost, ignoreCase = true)) ||
        (asset.host.equals("github.com", ignoreCase = true) && asset.path.startsWith("/NoticedXAaryan/Geosnap/releases/download/", ignoreCase = true))
}

/** "1.2.10" > "1.2.9". Non-numeric parts count as 0. */
internal fun semverNewer(candidate: String, installed: String): Boolean {
    val a = candidate.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val b = installed.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

sealed interface UpdateProgress {
    data object Idle : UpdateProgress
    data class Downloading(val fraction: Float?) : UpdateProgress
    data object Installing : UpdateProgress
    data class Failed(val message: String) : UpdateProgress
}

class AndroidUpdates(private val http: Http) {
    private val update = MutableStateFlow<AndroidRelease?>(null)
    val available = update.asStateFlow()
    private val _progress = MutableStateFlow<UpdateProgress>(UpdateProgress.Idle)
    val progress = _progress.asStateFlow()
    private val lock = Mutex()
    private val feed = runCatching { URI(BuildConfig.UPDATE_FEED_URL) }.getOrNull()
        ?.takeIf { it.scheme == "https" && it.userInfo == null && !it.host.isNullOrEmpty() }
    private val preview = BuildConfig.APPLICATION_ID.endsWith(".preview")
    val configured: Boolean get() = feed != null || preview

    suspend fun check(): Boolean = lock.withLock {
        // Preview builds follow GitHub prereleases; stable builds read the signed feed.
        if (preview) return@withLock checkGitHubPreview()
        val source = feed ?: return@withLock false
        val body = http.getText(source.toString(), mapOf("Cache-Control" to "no-cache")) ?: return@withLock false
        val release = runCatching { AppJson.decodeFromString<AndroidRelease>(body) }.getOrNull() ?: return@withLock false
        if (release.appId != BuildConfig.APPLICATION_ID) return@withLock false
        if (release.versionCode > BuildConfig.VERSION_CODE && !release.isNewerFor(source, BuildConfig.VERSION_CODE)) return@withLock false
        update.value = release.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
        true
    }

    private suspend fun checkGitHubPreview(): Boolean {
        val body = http.getText("https://api.github.com/repos/NoticedXAaryan/Geosnap/releases?per_page=20", mapOf("Accept" to "application/vnd.github+json")) ?: return false
        val releases = runCatching { Json.parseToJsonElement(body) as JsonArray }.getOrNull() ?: return false
        // The highest released version wins, whatever order GitHub lists releases in.
        var best: AndroidRelease? = null
        for (r in releases) {
            val o = r.jsonObject
            // Test builds are GitHub pre-releases: only people who install them by hand get them.
            if (o["draft"]?.jsonPrimitive?.content == "true" || o["prerelease"]?.jsonPrimitive?.content == "true") continue
            val tag = o["tag_name"]?.jsonPrimitive?.content ?: continue
            val version = Regex("^android-(?:preview-)?v(\\d+\\.\\d+\\.\\d+)$").find(tag)?.groupValues?.get(1) ?: continue
            val assets = o["assets"]?.jsonArray?.map { it.jsonObject }.orEmpty()
            val asset = assets.firstOrNull { it["name"]?.jsonPrimitive?.content == "geosnap.apk" }
                ?: assets.firstOrNull { it["name"]?.jsonPrimitive?.content == "geosnap-preview.apk" } ?: continue
            val url = asset["browser_download_url"]?.jsonPrimitive?.content ?: continue
            if (!trustedAsset(url, null)) continue
            if (best != null && !semverNewer(version, best.versionName)) continue
            val sha = Regex("SHA-256:\\s*([A-Fa-f0-9]{64})").find(o["body"]?.jsonPrimitive?.content.orEmpty())?.groupValues?.get(1)?.lowercase()
            best = AndroidRelease(
                appId = BuildConfig.APPLICATION_ID, versionName = version, versionCode = 0, downloadUrl = url,
                releaseUrl = o["html_url"]?.jsonPrimitive?.content ?: "https://github.com/NoticedXAaryan/Geosnap/releases",
                sha256 = sha,
            )
        }
        update.value = best?.takeIf { semverNewer(it.versionName, BuildConfig.VERSION_NAME) }
        return true
    }

    /**
     * Downloads the APK with the system download manager (survives the app being backgrounded),
     * checks its SHA-256 when the feed published one, then hands it to Android's package installer.
     */
    suspend fun downloadAndInstall(context: Context, release: AndroidRelease) {
        if (_progress.value is UpdateProgress.Downloading) return
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            // Android asks once: allow GeoSnap to install updates.
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            _progress.value = UpdateProgress.Failed("Allow GeoSnap to install updates, then tap Update again.")
            return
        }
        _progress.value = UpdateProgress.Downloading(null)
        val dir = File(app.getExternalFilesDir(null), "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "geosnap-${release.versionName}.apk")
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(release.downloadUrl))
                .setTitle("GeoSnap ${release.versionName}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(target)),
        )
        // Poll progress (DownloadManager has no progress callback).
        var ok = false
        while (true) {
            val (status, done, total) = withContext(Dispatchers.IO) {
                dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
                    if (!c.moveToFirst()) Triple(DownloadManager.STATUS_FAILED, 0L, 0L)
                    else Triple(
                        c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                        c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    )
                }
            }
            if (status == DownloadManager.STATUS_SUCCESSFUL) { ok = true; break }
            if (status == DownloadManager.STATUS_FAILED) break
            _progress.value = UpdateProgress.Downloading(if (total > 0) done.toFloat() / total else null)
            delay(400)
        }
        if (!ok || !target.exists()) { _progress.value = UpdateProgress.Failed("Download failed. Check your connection and try again."); return }
        val expected = release.sha256?.lowercase()
        if (expected != null) {
            val actual = withContext(Dispatchers.IO) {
                val md = MessageDigest.getInstance("SHA-256")
                target.inputStream().use { s -> val buf = ByteArray(1 shl 16); while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
                md.digest().joinToString("") { "%02x".format(it) }
            }
            if (actual != expected) { target.delete(); _progress.value = UpdateProgress.Failed("The download didn't match the published checksum, so it wasn't installed."); return }
        }
        _progress.value = UpdateProgress.Installing
        val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", target)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        _progress.value = UpdateProgress.Idle
    }

    fun clearError() { if (_progress.value is UpdateProgress.Failed) _progress.value = UpdateProgress.Idle }
}
