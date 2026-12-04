package com.geosnap.app.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** The user's stamp logo: copied from the picker, downscaled to 512 px and kept as PNG (transparency survives). */
class LogoStore(private val context: Context) {
    private val file get() = File(context.filesDir, "stamp_logo.png")

    val exists: Boolean get() = file.exists()

    suspend fun load(): Bitmap? = withContext(Dispatchers.IO) { if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null }

    suspend fun save(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
            val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching null
            val k = 512f / maxOf(raw.width, raw.height)
            val bmp = if (k < 1f) Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true) else raw
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp
        }.getOrNull()
    }

    fun clear() { file.delete() }
}
