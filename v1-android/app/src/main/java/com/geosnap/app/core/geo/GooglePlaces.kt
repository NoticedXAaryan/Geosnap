package com.geosnap.app.core.geo

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.logic.Geo
import com.geosnap.app.core.model.AddressParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest

/** A named place near the shutter (hotel, shop, office, landmark). */
data class Venue(
    val name: String,
    val address: String?,
    val latitude: Double,
    val longitude: Double,
    val types: List<String>,
    val distanceM: Double = 0.0,
    /** The venue's address split into parts, when the source gives them. */
    val parts: AddressParts? = null,
    /** Footprint bounding box (south, west, north, east), when the map has the building outline. */
    val bbox: DoubleArray? = null,
)

/**
 * Picks, and limits, the venues a photo can be named after. Reverse geocoders return the nearest
 * *address* (often the road outside); this ranks real venues by how close the GPS fix is to them.
 *
 * Genuine by design: a venue counts only if the GPS accuracy circle reaches it — its footprint when
 * the map has one, otherwise its map point plus a small margin. Standing outside a mall's door with
 * a tight fix does not reach the mall's interior, so it cannot be chosen.
 */
object VenuePick {
    /** Types that describe a road or an area, never the place you're standing in. */
    private val NOT_A_VENUE = setOf(
        "route", "street_address", "intersection", "political", "locality", "sublocality", "sublocality_level_1",
        "sublocality_level_2", "neighborhood", "administrative_area_level_1", "administrative_area_level_2",
        "administrative_area_level_3", "country", "postal_code", "plus_code", "geocode", "premise_address",
    )
    /** Big footprints whose single map point can sit far from the walls (used only without a footprint). */
    private val LARGE = setOf(
        "lodging", "hotel", "resort_hotel", "shopping_mall", "university", "hospital", "airport", "stadium",
        "park", "tourist_attraction", "museum", "amusement_park", "train_station", "zoo", "campground",
    )
    /** Beyond this accuracy a fix can't tell one building from the next. */
    const val MAX_ACCURACY_FOR_VENUE_M = 60.0

    fun searchRadius(accuracyM: Double?): Double = ((accuracyM ?: 30.0) * 1.5 + 15.0).coerceIn(30.0, 150.0)

    fun isVenue(v: Venue) = v.name.isNotBlank() && (v.types.isEmpty() || v.types.none { it in NOT_A_VENUE })

    /** Metres from the fix to the venue: to its footprint edge (0 when inside), else to its map point. */
    fun gap(v: Venue, latitude: Double, longitude: Double): Double {
        val b = v.bbox
        if (b != null && b.size == 4) {
            val lat = latitude.coerceIn(b[0], b[2])
            val lon = longitude.coerceIn(b[1], b[3])
            return Geo.haversineMeters(latitude, longitude, lat, lon)
        }
        return Geo.haversineMeters(latitude, longitude, v.latitude, v.longitude)
    }

    /** How far beyond the accuracy circle a venue may sit and still count. */
    private fun margin(v: Venue) = when {
        v.bbox != null -> 5.0
        v.types.any { it in LARGE } -> 35.0
        else -> 12.0
    }

    /** True when the GPS circle reaches the venue, so choosing it is honest. */
    fun reachable(v: Venue, latitude: Double, longitude: Double, accuracyM: Double?): Boolean {
        val acc = (accuracyM ?: 30.0).coerceAtLeast(5.0)
        if (acc > MAX_ACCURACY_FOR_VENUE_M) return false
        return isVenue(v) && gap(v, latitude, longitude) <= acc + margin(v)
    }

    /** Venues around the fix, nearest first, each marked reachable or not. */
    fun rank(venues: List<Venue>, latitude: Double, longitude: Double, accuracyM: Double?): List<Pair<Venue, Boolean>> =
        venues.filter(::isVenue)
            .map { it.copy(distanceM = gap(it, latitude, longitude)) }
            .sortedWith(compareBy({ it.distanceM }, { area(it) }))
            .map { it to reachable(it, latitude, longitude, accuracyM) }

    /** Footprint size, so when the fix is inside two outlines the smaller (more specific) one wins. */
    private fun area(v: Venue): Double = v.bbox?.let { (it[2] - it[0]) * (it[3] - it[1]) } ?: 0.0

    /** The venue to name a photo after automatically, or null to fall back to the street. */
    fun choose(venues: List<Venue>, latitude: Double, longitude: Double, accuracyM: Double?): Venue? =
        venues.filter { reachable(it, latitude, longitude, accuracyM) }
            .map { it.copy(distanceM = gap(it, latitude, longitude)) }
            .minWithOrNull(compareBy<Venue>({ it.distanceM - if (it.bbox == null && it.types.any { t -> t in LARGE }) 25.0 else 0.0 }, { area(it) }))

    /** Parse a Places API (New) searchNearby response. */
    fun parse(json: JsonElement): List<Venue> {
        val places = (json as? JsonObject)?.get("places") as? JsonArray ?: return emptyList()
        return places.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                val name = o["displayName"]?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return@runCatching null
                val loc = o["location"]!!.jsonObject
                val vp = o["viewport"]?.jsonObject
                val bbox = vp?.let {
                    val lo = it["low"]!!.jsonObject; val hi = it["high"]!!.jsonObject
                    doubleArrayOf(lo["latitude"]!!.jsonPrimitive.double, lo["longitude"]!!.jsonPrimitive.double, hi["latitude"]!!.jsonPrimitive.double, hi["longitude"]!!.jsonPrimitive.double)
                }
                Venue(
                    name = name,
                    address = (o["shortFormattedAddress"] ?: o["formattedAddress"])?.jsonPrimitive?.content,
                    latitude = loc["latitude"]!!.jsonPrimitive.double,
                    longitude = loc["longitude"]!!.jsonPrimitive.double,
                    types = o["types"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                    bbox = bbox,
                )
            }.getOrNull()
        }
    }
}

/** Google Places API (New) nearby search. Active only when the build has a Google Maps Platform key. */
class GooglePlaces(private val context: Context, private val http: Http) {
    val available: Boolean get() = BuildConfig.MAPS_API_KEY.isNotBlank()

    suspend fun nearby(latitude: Double, longitude: Double, accuracyM: Double?): List<Venue> {
        if (!available) return emptyList()
        val body = buildJsonObject {
            put("maxResultCount", 12)
            put("rankPreference", "DISTANCE")
            put("languageCode", java.util.Locale.getDefault().toLanguageTag())
            putJsonObject("locationRestriction") {
                putJsonObject("circle") {
                    putJsonObject("center") { put("latitude", latitude); put("longitude", longitude) }
                    put("radius", VenuePick.searchRadius(accuracyM))
                }
            }
        }.toString()
        val text = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://places.googleapis.com/v1/places:searchNearby")
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .header("X-Goog-Api-Key", BuildConfig.MAPS_API_KEY)
                    .header("X-Goog-FieldMask", "places.displayName,places.shortFormattedAddress,places.formattedAddress,places.location,places.types,places.viewport")
                    // Lets a key restricted to this Android app authorize the call.
                    .header("X-Android-Package", context.packageName)
                    .apply { signingSha1()?.let { header("X-Android-Cert", it) } }
                    .build()
                http.client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null }
            }.getOrNull()
        } ?: return emptyList()
        return runCatching { VenuePick.parse(Json.parseToJsonElement(text)) }.getOrDefault(emptyList())
            .map { it.copy(distanceM = VenuePick.gap(it, latitude, longitude)) }
            .sortedBy { it.distanceM }
    }

    private var cert: String? = null

    @Suppress("DEPRECATION")
    private fun signingSha1(): String? = cert ?: runCatching {
        val pm = context.packageManager
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
        } else pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        sig?.toByteArray()?.let { MessageDigest.getInstance("SHA-1").digest(it).joinToString("") { b -> "%02X".format(b) } }
    }.getOrNull().also { cert = it }
}
