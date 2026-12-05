package com.geosnap.app.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.geo.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.util.concurrent.TimeUnit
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
    val notes: List<String> = emptyList(),
    val sizeBytes: Long = 0,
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

/** The update, step by step: download (with a counter) → ready → Android's installer. */
sealed interface UpdateProgress {
    data object Idle : UpdateProgress
    data class Downloading(val doneBytes: Long, val totalBytes: Long) : UpdateProgress {
        val fraction: Float? get() = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
    }
    /** Downloaded and checked; waiting for the user to tap Install. */
    data class Ready(val versionName: String) : UpdateProgress
    /** Android must allow GeoSnap to install apps first; Install continues once it does. */
    data object NeedsPermission : UpdateProgress
    data class Failed(val message: String, val browserFallback: Boolean = true) : UpdateProgress
}

class AndroidUpdates(private val http: Http) {
    private val update = MutableStateFlow<AndroidRelease?>(null)
    val available = update.asStateFlow()
    private val _progress = MutableStateFlow<UpdateProgress>(UpdateProgress.Idle)
    val progress = _progress.asStateFlow()
    private val lock = Mutex()
    /** Downloads outlive the screen that started them. */
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)
    private var readyFile: File? = null
    /** Step 1: download. Safe to call again; does nothing while a download runs or one is ready. */
    fun start(context: Context, release: AndroidRelease) {
        val p = _progress.value
        if (p is UpdateProgress.Downloading || (p is UpdateProgress.Ready && p.versionName == release.versionName && readyFile?.exists() == true)) return
        clearError()
        scope.launch { download(context.applicationContext, release) }
    }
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
            val body = o["body"]?.jsonPrimitive?.content.orEmpty()
            val sha = Regex("SHA-256:\\s*([A-Fa-f0-9]{64})").find(body)?.groupValues?.get(1)?.lowercase()
            // "What's new": the bullet points of the release notes, without markdown.
            val notes = body.lines().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
                .map { it.drop(2).replace("**", "").replace("`", "").trim() }
                // First sentence only: the pop-up is a summary, the full notes are on GitHub.
                .map { n -> Regex("^(.+?[.!?])(\\s|$)").find(n)?.groupValues?.get(1) ?: n }
                .filter { it.isNotEmpty() }.take(6)
            best = AndroidRelease(
                appId = BuildConfig.APPLICATION_ID, versionName = version, versionCode = 0, downloadUrl = url,
                releaseUrl = o["html_url"]?.jsonPrimitive?.content ?: "https://github.com/NoticedXAaryan/Geosnap/releases",
                sha256 = sha, notes = notes, sizeBytes = asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            )
        }
        update.value = best?.takeIf { semverNewer(it.versionName, BuildConfig.VERSION_NAME) }
        return true
    }

    /**
     * Downloads the APK inside the app (not through the system download manager, which some phones
     * leave "pending" forever) with a byte counter, and checks its SHA-256. A download that stops
     * moving for 30 s fails with a clear message and a browser fallback.
     */
    private suspend fun download(app: Context, release: AndroidRelease) {
        _progress.value = UpdateProgress.Downloading(0, release.sizeBytes)
        val dir = File(app.getExternalFilesDir(null) ?: app.filesDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "geosnap-${release.versionName}.apk")
        val digest = withContext(Dispatchers.IO) {
            runCatching {
                val client = http.client.newBuilder().cache(null).readTimeout(30, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES).build()
                client.newCall(Request.Builder().url(release.downloadUrl).build()).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    val total = res.body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
                    val md = MessageDigest.getInstance("SHA-256")
                    var done = 0L
                    var lastShown = 0L
                    res.body.byteStream().use { input ->
                        target.outputStream().use { out ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n); md.update(buf, 0, n); done += n
                                if (done - lastShown >= 64 * 1024) { lastShown = done; _progress.value = UpdateProgress.Downloading(done, total) }
                            }
                        }
                    }
                    if (total > 0 && done != total) error("incomplete")
                    _progress.value = UpdateProgress.Downloading(done, total)
                    md.digest().joinToString("") { "%02x".format(it) }
                }
            }.getOrNull()
        }
        if (digest == null) {
            target.delete()
            _progress.value = UpdateProgress.Failed("The download stopped. Check your connection and try again, or get it in your browser.")
            return
        }
        val expected = release.sha256?.lowercase()
        if (expected != null && digest != expected) {
            target.delete()
            _progress.value = UpdateProgress.Failed("The download didn't match the published checksum, so it wasn't installed.")
            return
        }
        readyFile = target
        _progress.value = UpdateProgress.Ready(release.versionName)
    }

    /** Step 2: hand the downloaded APK to Android's installer (asking for install permission once). */
    fun install(context: Context) {
        val file = readyFile?.takeIf { it.exists() } ?: run { _progress.value = UpdateProgress.Failed("The download is gone. Tap Try again."); return }
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            _progress.value = UpdateProgress.NeedsPermission
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { _progress.value = UpdateProgress.Failed("Android couldn't open the installer. Get the update in your browser instead."); return }
        // Stays "Ready": if the person cancels Android's prompt, Install still works.
        _progress.value = UpdateProgress.Ready(file.name.removePrefix("geosnap-").removeSuffix(".apk"))
    }

    /** Back from Android's "Install unknown apps" screen: carry on if it's now allowed. */
    fun onResume(context: Context) {
        if (_progress.value != UpdateProgress.NeedsPermission) return
        if (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()) install(context)
        else readyFile?.let { _progress.value = UpdateProgress.Ready(it.name.removePrefix("geosnap-").removeSuffix(".apk")) }
    }

    /** Fallback: open the APK link in the browser, which downloads it with the phone's own tools. */
    fun openInBrowser(context: Context, release: AndroidRelease) {
        clearError()
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun clearError() { if (_progress.value is UpdateProgress.Failed) _progress.value = UpdateProgress.Idle }
}
