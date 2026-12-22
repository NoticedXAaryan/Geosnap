package com.geosnap.app.core.data

import android.content.Context
import com.geosnap.app.core.model.Capture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Where GeoSnap's space goes, in bytes. */
data class StorageUsage(val originals: Long, val stamped: Long, val trash: Long, val cache: Long) {
    val total get() = originals + stamped + trash + cache

    companion object {
        private fun size(uri: String?) = uri?.let { CaptureRepository.fileOf(it) }?.length() ?: 0L

        suspend fun measure(context: Context, live: List<Capture>, trash: List<Capture>): StorageUsage = withContext(Dispatchers.IO) {
            StorageUsage(
                originals = live.sumOf { size(it.uri) + size(it.thumbUri) },
                stamped = live.sumOf { size(it.stampedUri) },
                trash = trash.sumOf { size(it.uri) + size(it.stampedUri) + size(it.thumbUri) },
                cache = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } + updates(context).sumOf { it.length() },
            )
        }

        private fun updates(context: Context) = File(context.getExternalFilesDir(null), "updates").listFiles().orEmpty()

        /** Map tiles, looked-up addresses, shared copies and old installers. All of it comes back when needed. */
        suspend fun clearCache(context: Context, http: com.geosnap.app.core.geo.Http) = withContext(Dispatchers.IO) {
            runCatching { http.client.cache?.evictAll() }
            runCatching { org.osmdroid.tileprovider.modules.SqlTileWriter().purgeCache() }
            runCatching { coil3.SingletonImageLoader.get(context).run { diskCache?.clear(); memoryCache?.clear() } }
            File(context.cacheDir, "exports").listFiles()?.forEach { it.delete() }
            updates(context).forEach { it.delete() }
        }

        fun format(bytes: Long): String = when {
            bytes < 1_000_000 -> "${(bytes + 999) / 1000} KB"
            bytes < 1_000_000_000 -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1e6)
            else -> String.format(java.util.Locale.getDefault(), "%.2f GB", bytes / 1e9)
        }
    }
}
