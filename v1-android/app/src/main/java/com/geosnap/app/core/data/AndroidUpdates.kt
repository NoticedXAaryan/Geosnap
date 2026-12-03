package com.geosnap.app.core.data

import com.geosnap.app.BuildConfig
import com.geosnap.app.core.geo.Http
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.net.URI

@Serializable
data class AndroidRelease(
    val appId: String,
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val releaseUrl: String,
) {
    fun isNewerFor(feed: URI, installed: Int): Boolean {
        if (appId != BuildConfig.APPLICATION_ID || versionCode <= installed) return false
        if (!versionName.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) return false
        val asset = runCatching { URI(downloadUrl) }.getOrNull() ?: return false
        if (asset.scheme != "https" || asset.userInfo != null || asset.host.isNullOrEmpty()) return false
        return asset.host.equals(feed.host, ignoreCase = true) ||
            (asset.host.equals("github.com", ignoreCase = true) &&
                asset.path.startsWith("/NoticedXAaryan/Geosnap/releases/download/", ignoreCase = true))
    }
}

class AndroidUpdates(private val http: Http) {
    private val update = MutableStateFlow<AndroidRelease?>(null)
    val available = update.asStateFlow()
    private val lock = Mutex()
    private val feed = runCatching { URI(BuildConfig.UPDATE_FEED_URL) }.getOrNull()
        ?.takeIf { it.scheme == "https" && it.userInfo == null && !it.host.isNullOrEmpty() }
    val configured: Boolean get() = feed != null

    suspend fun check(): Boolean = lock.withLock {
        val source = feed ?: return@withLock false
        val body = http.getText(source.toString(), mapOf("Cache-Control" to "no-cache")) ?: return@withLock false
        val release = runCatching { AppJson.decodeFromString<AndroidRelease>(body) }.getOrNull() ?: return@withLock false
        if (release.appId != BuildConfig.APPLICATION_ID) return@withLock false
        if (release.versionCode > BuildConfig.VERSION_CODE && !release.isNewerFor(source, BuildConfig.VERSION_CODE)) return@withLock false
        update.value = release.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
        true
    }
}
