package com.geosnap.app.core.geo

import com.geosnap.app.core.logic.Geo
import kotlinx.serialization.json.Json
import com.geosnap.app.core.model.AddressParts
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * Named places around a point from OpenStreetMap, via Photon's reverse geocoder (komoot).
 * Used when there's no Google key. (Public Overpass servers refuse app traffic when busy.)
 */
object OsmVenues {
    fun url(latitude: Double, longitude: Double, radiusM: Double): String =
        "https://photon.komoot.io/reverse?lat=${"%.6f".format(Locale.US, latitude)}&lon=${"%.6f".format(Locale.US, longitude)}" +
            "&limit=15&radius=${"%.3f".format(Locale.US, (radiusM / 1000.0).coerceIn(0.03, 0.2))}"

    /** OSM key/value → Google-style types so [VenuePick] treats both sources alike. */
    internal fun typesOf(key: String?, value: String?): List<String> = when (key) {
        "tourism" -> when (value) {
            "hotel", "hostel", "guest_house", "motel", "resort", "apartment" -> listOf("lodging", "hotel")
            "museum" -> listOf("museum")
            "information" -> listOf("route") // signboards, never a venue
            else -> listOf("tourist_attraction")
        }
        "amenity" -> when (value) {
            "hospital" -> listOf("hospital"); "university", "college" -> listOf("university"); else -> listOf(value ?: "point_of_interest")
        }
        "shop" -> listOf("store")
        "leisure" -> if (value == "park") listOf("park") else listOf("point_of_interest")
        "office", "craft", "healthcare", "historic", "building", "man_made" -> listOf("establishment")
        "highway", "junction", "railway" -> listOf("route")
        "place", "boundary", "landuse" -> listOf("locality")
        else -> listOf("point_of_interest")
    }

    fun parse(json: JsonElement, latitude: Double, longitude: Double): List<Venue> {
        val features = (json as? JsonObject)?.get("features") as? JsonArray ?: return emptyList()
        return features.mapNotNull { f ->
            runCatching {
                val o = f.jsonObject
                val p = o["properties"]!!.jsonObject
                fun str(k: String) = p[k]?.jsonPrimitive?.content
                val name = str("name") ?: return@runCatching null
                val c = o["geometry"]!!.jsonObject["coordinates"]!!.jsonArray
                val lon = c[0].jsonPrimitive.double
                val lat = c[1].jsonPrimitive.double
                val street = listOfNotNull(str("housenumber"), str("street")).joinToString(" ").ifEmpty { null }
                val parts = AddressParts(
                    street = street, area = str("locality") ?: str("district"), city = str("city") ?: str("county"),
                    district = str("county"), state = str("state"), postcode = str("postcode"), country = str("country"),
                )
                // Photon "extent" is [west, north, east, south] for ways and relations: the footprint.
                val bbox = (p["extent"] as? JsonArray)?.takeIf { it.size == 4 }?.map { it.jsonPrimitive.double }?.let { e ->
                    doubleArrayOf(minOf(e[1], e[3]), minOf(e[0], e[2]), maxOf(e[1], e[3]), maxOf(e[0], e[2]))
                }
                val v = Venue(name, street, lat, lon, typesOf(str("osm_key"), str("osm_value")), parts = parts, bbox = bbox)
                v.copy(distanceM = VenuePick.gap(v, latitude, longitude))
            }.getOrNull()
        }
            // The same name often comes back twice (e.g. the hotel and its landuse area): keep the venue.
            .sortedWith(compareBy({ !VenuePick.isVenue(it) }, { it.distanceM }))
            .distinctBy { it.name.lowercase().removePrefix("the ") }
            .sortedBy { it.distanceM }
    }

    suspend fun nearby(http: Http, latitude: Double, longitude: Double, accuracyM: Double?): List<Venue> {
        val body = http.getText(url(latitude, longitude, VenuePick.searchRadius(accuracyM))) ?: return emptyList()
        return runCatching { parse(Json.parseToJsonElement(body), latitude, longitude) }.getOrDefault(emptyList())
    }
}
