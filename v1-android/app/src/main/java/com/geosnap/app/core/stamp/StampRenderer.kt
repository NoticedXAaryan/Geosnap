package com.geosnap.app.core.stamp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.geosnap.app.R
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.geo.Http
import com.geosnap.app.core.logic.StampContent
import com.geosnap.app.core.logic.Tiles
import com.geosnap.app.core.logic.WeatherLogic
import com.geosnap.app.core.model.MapStyle
import com.geosnap.app.core.model.OverlayPosition
import com.geosnap.app.core.model.OverlayStyle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the geotag stamp onto any Canvas: the live camera preview, the viewer, and the full-resolution
 * saved file all use this, so what you see is exactly what is saved. Port of v0 GeotagStamp + MapStamp,
 * laid out in the same 360-unit design space and scaled to the photo, so it stays sharp at 12 MP.
 */
class StampRenderer(context: Context) {
    /** The user's logo (see LogoStore); drawn inside the stamp when the content asks for it. */
    @Volatile var logo: Bitmap? = null

    private fun logoFor(content: StampContent): Bitmap? = if (content.logo) logo?.takeUnless { it.isRecycled } else null

    /** Draws [bmp] fitted inside [box] (aspect kept), vertically centred, right- or left-aligned. */
    private fun drawLogo(c: Canvas, bmp: Bitmap, box: RectF, alignRight: Boolean): Float {
        val k = min(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * k
        val h = bmp.height * k
        val left = if (alignRight) box.right - w else box.left
        val top = box.top + (box.height() - h) / 2
        c.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return w
    }
    private val label: Typeface = ResourcesCompat.getFont(context, R.font.manrope_semibold) ?: Typeface.DEFAULT_BOLD
    private val meta: Typeface = ResourcesCompat.getFont(context, R.font.spacemono_regular) ?: Typeface.MONOSPACE
    private val body: Typeface = ResourcesCompat.getFont(context, R.font.manrope_regular) ?: Typeface.DEFAULT
    private val icons: Typeface = ResourcesCompat.getFont(context, R.font.ionicons) ?: Typeface.DEFAULT

    companion object {
        const val BASE_WIDTH = 360f
        const val MAP_ZOOM = 15
        private const val CORAL = 0xFFFF8A6E.toInt()
        private const val PIN_RED = 0xFFE53935.toInt()
        private const val YELLOW = 0xFFF5C451.toInt()
    }

    /** Stamp size unit for a frame: proportional to the photo, so preview and saved file match. */
    fun unitFor(width: Float, height: Float) = min(width, height * 0.75f) / BASE_WIDTH

    /**
     * @param tiles 3×3 tile mosaic for the map card (see [loadTiles]); null draws a plain map backdrop.
     */
    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        content: StampContent,
        style: OverlayStyle,
        position: OverlayPosition,
        tiles: Bitmap? = null,
        mapStyle: MapStyle = MapStyle.Standard,
    ) {
        if (content.isEmpty) return
        val s = unitFor(width, height) * (content.scale ?: 1f)
        if (style == OverlayStyle.Map) drawMapCard(canvas, width, height, s, content, tiles, mapStyle)
        else drawPanel(canvas, width, height, s, content, style, position)
    }

    private fun text(tf: Typeface, sizePx: Float, color: Int, shadow: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = tf
        textSize = sizePx
        this.color = color
        if (shadow) setShadowLayer(sizePx * 0.35f, 0f, sizePx * 0.08f, 0xE6000000.toInt())
    }

    private fun layout(t: String, p: TextPaint, width: Int, maxLines: Int, lineHeight: Float): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, max(1, width))
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineHeight / p.fontSpacing)
            .setIncludePad(false)
            .build()

    private fun StaticLayout.contentWidth(): Float = (0 until lineCount).maxOfOrNull { getLineWidth(it) } ?: 0f

    /* ---------- pill / card / bold / compact / minimal ---------- */

    private fun drawPanel(c: Canvas, w: Float, h: Float, s: Float, content: StampContent, style: OverlayStyle, position: OverlayPosition) {
        val titleSize = when (style) { OverlayStyle.Compact -> 11f; OverlayStyle.Bold -> 15f; else -> 13f } * s
        val lineSize = 10.5f * s
        val pad = 10f * s
        val padH = pad * 1.2f
        val padV = pad * 0.75f
        val margin = 12f * s
        val shadow = style == OverlayStyle.Minimal
        val bar = if (style == OverlayStyle.Card) 3f * s + 8f * s else 0f
        val maxBox = (w - margin * 2) * 0.94f
        val logoBmp = logoFor(content)
        val logoH = (titleSize * 1.3f + lineSize * 1.45f * content.lines.size.coerceAtMost(2)).coerceAtLeast(titleSize * 1.6f)
        val logoW = logoBmp?.let { min(logoH * it.width / it.height.toFloat(), logoH * 2.2f) + 8f * s } ?: 0f
        val inner = (maxBox - padH * 2 - bar - logoW).toInt()

        val titlePaint = text(label, titleSize, Color.WHITE, shadow).apply { if (style == OverlayStyle.Bold) letterSpacing = 0.6f / 15f }
        val linePaint = text(meta, lineSize, 0xDBFFFFFF.toInt(), shadow)
        val titleLayout = content.title.takeIf { it.isNotEmpty() }?.let { layout(it, titlePaint, inner, if (style == OverlayStyle.Compact) 2 else 3, titleSize * 1.3f) }
        val lineLayouts = content.lines.map { layout(it, linePaint, inner, 1, lineSize * 1.45f) }

        val textW = max(titleLayout?.contentWidth() ?: 0f, lineLayouts.maxOfOrNull { it.contentWidth() } ?: 0f)
        val textH = (titleLayout?.height ?: 0) + lineLayouts.sumOf { it.height }
        val boxW = min(maxBox, ceil(textW) + padH * 2 + bar + logoW)
        val boxH = textH + padV * 2
        val left = when (position) {
            OverlayPosition.Left -> margin
            OverlayPosition.Right -> w - margin - boxW
            OverlayPosition.Center -> (w - boxW) / 2
        }
        val top = h - margin - boxH
        val rect = RectF(left, top, left + boxW, top + boxH)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            OverlayStyle.Minimal -> Unit
            OverlayStyle.Bold -> {
                bg.color = 0xD9000000.toInt(); c.drawRoundRect(rect, 6 * s, 6 * s, bg)
                c.save(); c.clipPath(Path().apply { addRoundRect(rect, 6 * s, 6 * s, Path.Direction.CW) })
                bg.color = CORAL; c.drawRect(left, top, left + 3 * s, top + boxH, bg); c.restore()
            }
            OverlayStyle.Compact -> { bg.color = 0xCC140A0C.toInt(); c.drawRoundRect(rect, 6 * s, 6 * s, bg) }
            OverlayStyle.Card -> {
                bg.color = 0xEB6E1A28.toInt(); c.drawRoundRect(rect, 12 * s, 12 * s, bg)
                bg.color = CORAL; c.drawRoundRect(RectF(left + padH, top + padV, left + padH + 3 * s, top + boxH - padV), 2 * s, 2 * s, bg)
            }
            else -> { bg.color = 0xA8140A0C.toInt(); c.drawRoundRect(rect, 18 * s, 18 * s, bg) }
        }
        var y = top + padV
        if (logoBmp != null) drawLogo(c, logoBmp, RectF(left + padH + bar, top + padV, left + padH + bar + logoW - 8f * s, top + boxH - padV), alignRight = false)
        val x = left + padH + bar + logoW
        titleLayout?.let { c.save(); c.translate(x, y); it.draw(c); c.restore(); y += it.height }
        for (l in lineLayouts) { c.save(); c.translate(x, y); l.draw(c); c.restore(); y += l.height }
    }

    /* ---------- GPS map card ---------- */

    private fun drawMapCard(c: Canvas, w: Float, h: Float, s: Float, content: StampContent, tiles: Bitmap?, mapStyle: MapStyle) {
        val coords = content.lines.firstOrNull { it.contains('°') }
        val time = content.lines.firstOrNull { it != coords }
        val gap = 6f * s
        val mapSize = 74f * s
        val hasMap = content.map != null
        val bottom = h - gap
        var panelLeft = gap

        if (hasMap) {
            val r = RectF(gap, bottom - mapSize, gap + mapSize, bottom)
            val clip = Path().apply { addRoundRect(r, 8 * s, 8 * s, Path.Direction.CW) }
            c.save(); c.clipPath(clip)
            c.drawColor(if (tiles != null) 0xFFE8E4DA.toInt() else 0xFFDCD8CC.toInt())
            if (tiles != null && content.map != null) {
                // Mosaic is 3×3 tiles; put the point at the centre of the square.
                val p = Tiles.tileFor(content.map.latitude, content.map.longitude, MAP_ZOOM)
                val tile = mapSize
                val ox = r.left + tile / 2 - (1 + p.fx.toFloat()) * tile
                val oy = r.top + tile / 2 - (1 + p.fy.toFloat()) * tile
                c.drawBitmap(tiles, null, RectF(ox, oy, ox + tile * 3, oy + tile * 3), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                val attr = text(body, 5.5f * s, 0x99000000.toInt())
                val a = Tiles.attribution(mapStyle)
                c.drawText(a, r.right - 2 * s - attr.measureText(a), r.bottom - 1.5f * s, attr)
            }
            val pin = text(icons, 16f * s, PIN_RED)
            c.drawText(Icons.pin.filled, r.left + mapSize / 2 - 7 * s, r.top + mapSize / 2, pin)
            c.restore()
            c.drawRoundRect(r, 8 * s, 8 * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * s * 0.8f; color = 0xE6FFFFFF.toInt() })
            panelLeft = r.right + gap
        }

        val padH = 9f * s
        val padV = 7f * s
        // On landscape frames keep the card the size it would be on a portrait photo instead of a full-width bar.
        val panelRight = min(w - gap, panelLeft + (BASE_WIDTH - 92f) * s)
        val logoBmp = logoFor(content)
        val logoBox = 40f * s
        val logoW = logoBmp?.let { min(logoBox * it.width / it.height.toFloat(), logoBox * 2.2f) + 8f * s } ?: 0f
        val inner = (panelRight - panelLeft - padH * 2 - logoW).toInt()
        // Three lines: full addresses (street, area, city, district, PIN) need the room.
        val addr = layout(content.title, text(label, 11f * s, Color.WHITE), inner, 3, 14f * s)
        val metaPaint = text(meta, 8.6f * s, 0xE0FFFFFF.toInt())
        val metaLines = listOfNotNull(coords, time).map { layout(it, metaPaint, inner, 1, 12f * s) }
        val weather = content.weather
        val weatherH = if (weather != null) 2f * s + 14f * s else 0f
        val contentH = addr.height + metaLines.sumOf { it.height } + weatherH
        val panelH = max(contentH + padV * 2, if (hasMap) mapSize else 0f)
        val panel = RectF(panelLeft, bottom - panelH, panelRight, bottom)
        c.drawRoundRect(panel, 10 * s, 10 * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x9E000000.toInt() })

        if (logoBmp != null) drawLogo(c, logoBmp, RectF(panel.right - padH - logoW + 8f * s, panel.top + padV, panel.right - padH, panel.bottom - padV), alignRight = true)
        var y = panel.top + (panelH - contentH) / 2
        val x = panel.left + padH
        c.save(); c.translate(x, y); addr.draw(c); c.restore(); y += addr.height
        for (l in metaLines) { c.save(); c.translate(x, y); l.draw(c); c.restore(); y += l.height }
        if (weather != null) {
            y += 2f * s
            val base = y + 11f * s
            val ic = text(icons, 9f * s, Color.WHITE)
            val small = text(meta, 8.4f * s, 0xE0FFFFFF.toInt())
            val f = content.weatherFields
            var cx = x
            if (f.wind) {
                c.drawText(Icons.wind.outline, cx, base, ic); cx += 10f * s
                val wind = " ${weather.windKmh}km/h"; c.drawText(wind, cx, base, small); cx += small.measureText(wind) + 8f * s
            }
            if (f.humidity) {
                c.drawText(Icons.water.outline, cx, base, ic); cx += 10f * s
                c.drawText(" ${weather.humidity}%", cx, base, small)
            }
            val d = WeatherLogic.describe(weather.code)
            val tempPaint = text(label, 11f * s, Color.WHITE)
            val temp = if (f.temperature) " ${weather.tempC}°C" else ""
            val tw = tempPaint.measureText(temp)
            val wi = text(icons, 12f * s, YELLOW)
            val right = panel.right - padH - logoW
            if (f.temperature) c.drawText(temp, right - tw, base, tempPaint)
            if (f.condition) c.drawText(d.icon.outline, right - tw - 13f * s, base + 1f * s, wi)
        }
    }

    /** Fetch the 3×3 OSM tiles around a point (identified requests, disk-cached) and stitch them. */
    suspend fun loadTiles(http: Http, latitude: Double, longitude: Double, style: MapStyle, tilePx: Int = 256): Bitmap? = coroutineScope {
        val g = Tiles.tileGrid(latitude, longitude, MAP_ZOOM, 1.0, style)
        val parts = g.tiles.map { t -> async { http.getBytes(t.url)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } } }.awaitAll()
        if (parts.all { it == null }) return@coroutineScope null
        val out = Bitmap.createBitmap(tilePx * 3, tilePx * 3, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawColor(0xFFE8E4DA.toInt())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        g.tiles.forEachIndexed { i, t ->
            parts[i]?.let { b ->
                val l = (t.left * tilePx).toFloat(); val tp = (t.top * tilePx).toFloat()
                cv.drawBitmap(b, null, RectF(l, tp, l + tilePx, tp + tilePx), paint)
                b.recycle()
            }
        }
        out
    }
}
