package com.geosnap.app.core.logic

import com.geosnap.app.core.model.DistanceUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Port of v0 lib/geo.ts. */
object Geo {
    private const val EARTH_RADIUS_M = 6_371_008.8

    fun isValidCoordinates(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    /** Great-circle distance in metres. */
    fun haversineMeters(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        fun rad(d: Double) = d * Math.PI / 180
        val dLat = rad(bLat - aLat)
        val dLng = rad(bLng - aLng)
        val h = sin(dLat / 2).let { it * it } + cos(rad(aLat)) * cos(rad(bLat)) * sin(dLng / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
    }

    private fun fixed(v: Double, digits: Int) = String.format(Locale.US, "%.${digits}f", v)

    fun formatLatLng(latitude: Double, longitude: Double, precision: Int = 5): String {
        val lat = "${fixed(abs(latitude), precision)}° ${if (latitude >= 0) "N" else "S"}"
        val lng = "${fixed(abs(longitude), precision)}° ${if (longitude >= 0) "E" else "W"}"
        return "$lat, $lng"
    }

    fun formatDistance(meters: Double, units: DistanceUnit = DistanceUnit.Metric): String {
        if (units == DistanceUnit.Imperial) {
            val feet = meters * 3.28084
            return if (feet < 1000) "${feet.roundToInt()} ft" else "${fixed(meters / 1609.344, 1)} mi"
        }
        return if (meters < 1000) "${meters.roundToInt()} m" else "${fixed(meters / 1000, 1)} km"
    }

    fun formatAccuracy(accuracy: Double?, units: DistanceUnit = DistanceUnit.Metric): String? {
        if (accuracy == null || !accuracy.isFinite() || accuracy < 0) return null
        return "±${formatDistance(accuracy, units)}"
    }

    /** 18°35'28.7" N  73°44'20.0" E */
    fun formatLatLngDms(latitude: Double, longitude: Double): String {
        fun part(v: Double, pos: String, neg: String): String {
            val a = abs(v)
            var d = floor(a).toInt()
            var m = floor((a - d) * 60).toInt()
            var sec = Math.round(((a - d) * 60 - m) * 600) / 10.0
            if (sec >= 60) { sec = 0.0; m += 1 }
            if (m >= 60) { m = 0; d += 1 }
            return "$d°$m'${fixed(sec, 1)}\" ${if (v >= 0) pos else neg}"
        }
        return "${part(latitude, "N", "S")}  ${part(longitude, "E", "W")}"
    }

    fun mapsUrl(latitude: Double, longitude: Double) = "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude"
}
