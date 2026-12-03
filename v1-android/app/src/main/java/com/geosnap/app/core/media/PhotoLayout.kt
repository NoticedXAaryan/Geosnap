package com.geosnap.app.core.media

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import com.geosnap.app.core.data.CaptureRepository
import com.geosnap.app.core.logic.describePlace
import com.geosnap.app.core.logic.formatCaptureTime
import com.geosnap.app.core.model.Capture
import kotlinx.serialization.Serializable
import java.io.File

enum class Layout(val title: String, val slots: IntRange) {
    Caption("Place caption", 1..1), Postcard("Postcard", 1..1), Field("Field record", 1..1),
    Strip("Photo strip", 1..3), Pair("Before and after", 2..2), Contact("Contact sheet", 1..6)
}

@Serializable
data class PhotoLayoutDraft(
    val ids: List<String>, val layout: String, val title: String = "", val dark: Boolean = false,
    val fill: Boolean = false, val showPlace: Boolean = false, val showDate: Boolean = true,
    val showNote: Boolean = false, val version: Int = 1,
    val cropPosition: Map<String, Float> = emptyMap(),
)

/** Render upright source pixels into a new JPEG. Only the fields enabled in the editor are drawn. */
fun renderLayout(dir: File, draft: PhotoLayoutDraft, captures: Map<String, Capture>): File {
    val layout = Layout.valueOf(draft.layout)
    require(draft.ids.size in layout.slots)
    val columns = if (layout == Layout.Pair || layout == Layout.Contact) 2 else 1
    val rows = (draft.ids.size + columns - 1) / columns
    val width = 1440
    val margin = if (layout == Layout.Caption) 0 else 48
    val gap = 24
    val cellW = (width - 2 * margin - (columns - 1) * gap) / columns
    val imageH = when (layout) {
        Layout.Caption -> 1700
        Layout.Postcard -> 940
        Layout.Field -> 1000
        Layout.Strip -> 620
        Layout.Pair -> 820
        Layout.Contact -> 500
    }
    val labelH = 36
    val lines = listOf(draft.showPlace, draft.showDate, draft.showNote, layout == Layout.Pair).count { it }
    val cellH = imageH + lines * labelH + gap
    val header = if (draft.title.isBlank()) margin else margin + 96
    val bitmap = Bitmap.createBitmap(width, header + rows * cellH + margin, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (draft.dark) Color.rgb(25, 26, 28) else Color.rgb(249, 246, 239))
        val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (draft.dark) Color.WHITE else Color.BLACK }
        val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        fun line(value: String, x: Int, baseline: Int, size: Int, maxWidth: Int) {
            ink.textSize = size.toFloat()
            val text = TextUtils.ellipsize(value.replace('\n', ' '), ink, maxWidth.toFloat(), TextUtils.TruncateAt.END)
            canvas.drawText(text.toString(), x.toFloat(), baseline.toFloat(), ink)
        }
        if (draft.title.isNotBlank()) line(draft.title, margin, header - 26, 56, width - 2 * margin)
        draft.ids.forEachIndexed { index, id ->
            val c = requireNotNull(captures[id]) { "A selected capture is unavailable." }
            val file = requireNotNull(CaptureRepository.fileOf(c.uri)) { "Cannot open this original." }
            val photo = requireNotNull(CaptureSaver.decodeUpright(file.path, 1800)) { "Cannot read a selected photo." }
            val x = margin + index % columns * (cellW + gap)
            val y = header + index / columns * cellH
            try {
                val sx = cellW.toFloat() / photo.width
                val sy = imageH.toFloat() / photo.height
                val scale = if (draft.fill) maxOf(sx, sy) else minOf(sx, sy)
                val w = photo.width * scale
                val h = photo.height * scale
                val anchor = if (draft.fill) (draft.cropPosition[id] ?: 0.5f).coerceIn(0f, 1f) else 0.5f
                val left = x + (cellW - w) * anchor
                val top = y + (imageH - h) * anchor
                canvas.save()
                canvas.clipRect(x, y, x + cellW, y + imageH)
                canvas.drawBitmap(photo, null, RectF(left, top, left + w, top + h), photoPaint)
                canvas.restore()
            } finally { photo.recycle() }
            val place = describePlace(c)
            val labels = buildList {
                if (layout == Layout.Pair) add(if (index == 0) "Before" else "After")
                if (draft.showPlace && place.locationVisible) add(place.primary)
                if (draft.showDate) add(formatCaptureTime(c.capturedAt, c.tzOffsetMinutes))
                if (draft.showNote) add(c.note)
            }
            labels.forEachIndexed { i, label -> line(label, x + 8, y + imageH + (i + 1) * labelH, 29, cellW - 16) }
        }
        dir.mkdirs()
        val out = File.createTempFile("geosnap-layout-", ".jpg", dir)
        try {
            out.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 96, it)) }
            return out
        } catch (e: Exception) { out.delete(); throw e }
    } finally { bitmap.recycle() }
}
