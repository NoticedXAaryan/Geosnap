package com.geosnap.app.core.logic

import com.geosnap.app.core.model.MapStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Port of v0 lib/tiles.ts. Web-Mercator tile maths. Tiles: © OpenStreetMap contributors. */
object Tiles {
    /** OSM's tile and Nominatim policies block clients that don't identify themselves ("Access blocked"). */
    const val USER_AGENT = "GeoSnap/1.1 (geotag camera app; Android; +https://geospace.aaaryan.space)"

    data class TilePoint(val x: Int, val y: Int, val fx: Double, val fy: Double, val z: Int)

    fun tileFor(latitude: Double, longitude: Double, z: Int): TilePoint {
        val n = (1 shl z).toDouble()
        val lat = latitude.coerceIn(-85.05112878, 85.05112878)
        val xf = (longitude + 180) / 360 * n
        val r = lat * PI / 180
        val yf = (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * n
        val x = floor(xf).toInt()
        val y = floor(yf).toInt()
        return TilePoint(x, y, xf - x, yf - y, z)
    }

    fun tileUrl(z: Int, x: Int, y: Int, style: MapStyle = MapStyle.Standard): String {
        if (style == MapStyle.Topo && z > 17) {
            val shift = z - 17
            return tileUrl(17, Math.floorDiv(x, 1 shl shift), Math.floorDiv(y, 1 shl shift), MapStyle.Topo)
        }
        val n = 1 shl z
        val wx = ((x % n) + n) % n
        return if (style == MapStyle.Topo) "https://tile.opentopomap.org/$z/$wx/$y.png"
        else "https://tile.openstreetmap.org/$z/$wx/$y.png"
    }

    fun attribution(style: MapStyle) = if (style == MapStyle.Topo) "© OpenStreetMap · OpenTopoMap" else "© OpenStreetMap"

    data class GridTile(val url: String, val left: Double, val top: Double)
    data class Grid(val tiles: List<GridTile>, val offsetX: Double, val offsetY: Double)

    /** 3×3 tiles around the point plus the offset that centres the point in a tileSize-wide box. */
    fun tileGrid(latitude: Double, longitude: Double, z: Int, tileSize: Double, style: MapStyle = MapStyle.Standard): Grid {
        val p = tileFor(latitude, longitude, z)
        val tiles = buildList {
            for (dy in -1..1) for (dx in -1..1) add(GridTile(tileUrl(z, p.x + dx, p.y + dy, style), (dx + 1) * tileSize, (dy + 1) * tileSize))
        }
        return Grid(tiles, tileSize / 2 - (1 + p.fx) * tileSize, tileSize / 2 - (1 + p.fy) * tileSize)
    }
}
