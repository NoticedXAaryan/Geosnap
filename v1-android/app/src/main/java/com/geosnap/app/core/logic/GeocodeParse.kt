package com.geosnap.app.core.logic

import com.geosnap.app.core.model.AddressParts

import com.geosnap.app.core.model.PlaceSource
import com.geosnap.app.core.model.ResolvedPlace
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.util.Locale

/** Port of v0 lib/geocode.ts parsers (Nominatim + device geocoder). */
object GeocodeParse {
    const val NOMINATIM_MIN_INTERVAL_MS = 1_100L

    fun nominatimUrl(latitude: Double, longitude: Double) =
        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1" +
            "&lat=${String.format(Locale.US, "%.6f", latitude)}&lon=${String.format(Locale.US, "%.6f", longitude)}"

    fun joinLabel(vararg parts: String?): String {
        val seen = HashSet<String>()
        val out = mutableListOf<String>()
        for (p in parts) {
            val v = p?.trim()
            if (v.isNullOrEmpty() || !seen.add(v.lowercase())) continue
            out += v
        }
        return out.take(2).joinToString(", ")
    }

    private fun firstTwo(s: String) = s.split(",").take(2).joinToString(",").trim()

    fun parseNominatim(json: JsonElement?, latitude: Double, longitude: Double, now: Instant = Instant.now()): ResolvedPlace? {
        val o = json as? JsonObject ?: return null
        fun str(obj: JsonObject?, k: String) = (obj?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        if (o["error"] != null) return null
        val display = str(o, "display_name")?.takeIf { it.isNotEmpty() } ?: return null
        val a = o["address"] as? JsonObject
        fun pick(vararg ks: String) = ks.firstNotNullOfOrNull { str(a, it) }
        val city = pick("city", "town", "village", "hamlet")
        val area = pick("neighbourhood", "suburb", "quarter", "city_district")
        val district = pick("state_district", "county")
        val street = pick("road", "pedestrian")
        // When OSM resolved to a named feature (hotel, shop, building), name it rather than the road outside.
        val category = str(o, "category")
        val venue = str(o, "name")?.takeIf { it.isNotBlank() && category !in setOf("highway", "place", "boundary", "landuse") && it != street }
        val label = (if (venue != null) joinLabel(venue, city ?: area) else joinLabel(street ?: area, city ?: str(a, "state"))).ifEmpty { firstTwo(display) }
        val streetLine = listOfNotNull(str(a, "house_number"), street).joinToString(" ").ifEmpty { null }
        val parts = AddressParts(street = streetLine, area = area, city = city ?: district, district = district, state = str(a, "state"), postcode = str(a, "postcode"), country = str(a, "country"))
        val full = AddressFormat.full(venue, parts).ifEmpty { display }
        return ResolvedPlace(label, full, parts.city, parts.state, parts.country, PlaceSource.Nominatim, now.toString(), latitude, longitude, parts = parts, venue = venue)
    }

    /** Fields of android.location.Address that v0's device parser used. */
    data class DeviceAddress(
        val name: String? = null,
        val street: String? = null,
        val district: String? = null,
        val city: String? = null,
        val subregion: String? = null,
        val region: String? = null,
        val country: String? = null,
        val formattedAddress: String? = null,
        val postcode: String? = null,
    )

    fun parseDevice(p: DeviceAddress?, latitude: Double, longitude: Double, now: Instant = Instant.now()): ResolvedPlace? {
        if (p == null) return null
        val city = p.city ?: p.subregion
        val label = joinLabel(p.street ?: p.district ?: p.name, city ?: p.region)
        if (label.isEmpty()) return null
        val parts = AddressParts(street = p.street, area = p.district, city = city, district = p.subregion, state = p.region, postcode = p.postcode, country = p.country)
        val address = AddressFormat.full(null, parts).ifEmpty { p.formattedAddress ?: label }
        return ResolvedPlace(label, address, city, p.region, p.country, PlaceSource.Device, now.toString(), latitude, longitude, parts = parts)
    }
}
