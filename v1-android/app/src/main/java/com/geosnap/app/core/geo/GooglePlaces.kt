package com.geosnap.app.core.geo

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.logic.Geo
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
)

/**
 * Picks the venue the photographer is most likely standing in. Reverse geocoders return the nearest
 * *address* (often the road outside); this ranks real venues by distance within the GPS accuracy.
 */
object VenuePick {
    /** Types that describe a road or an area, never the place you're standing in. */
    private val NOT_A_VENUE = setOf(
        "route", "street_address", "intersection", "political", "locality", "sublocality", "sublocality_level_1",
        "sublocality_level_2", "neighborhood", "administrative_area_level_1", "administrative_area_level_2",
        "administrative_area_level_3", "country", "postal_code", "plus_code", "geocode", "premise_address",
    )
    /** Big footprints: their pin can sit far from the entrance, so allow a wider match radius. */
    private val LARGE = setOf(
        "lodging", "hotel", "resort_hotel", "shopping_mall", "university", "hospital", "airport", "stadium",
        "park", "tourist_attraction", "museum", "amusement_park", "train_station", "zoo", "campground",
    )

    fun searchRadius(accuracyM: Double?): Double = ((accuracyM ?: 30.0) * 1.5 + 15.0).coerceIn(30.0, 150.0)

    fun choose(venues: List<Venue>, latitude: Double, longitude: Double, accuracyM: Double?): Venue? {
        val acc = (accuracyM ?: 30.0).coerceAtLeast(5.0)
        return venues
            .filter { v -> v.name.isNotBlank() && v.types.none { it in NOT_A_VENUE } || v.types.isEmpty() && v.name.isNotBlank() }
            .map { it.copy(distanceM = Geo.haversineMeters(latitude, longitude, it.latitude, it.longitude)) }
            .filter { v ->
                val allowance = acc + if (v.types.any { it in LARGE }) 80.0 else 20.0
                v.distanceM <= allowance
            }
            // Nearest wins; a large venue gets a head start because its pin is its centre, not its walls.
            .minByOrNull { v -> v.distanceM - if (v.types.any { it in LARGE }) 35.0 else 0.0 }
    }

    /** Parse a Places API (New) searchNearby response. */
    fun parse(json: JsonElement): List<Venue> {
        val places = (json as? JsonObject)?.get("places") as? JsonArray ?: return emptyList()
        return places.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                val name = o["displayName"]?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return@runCatching null
                val loc = o["location"]!!.jsonObject
                Venue(
                    name = name,
                    address = (o["shortFormattedAddress"] ?: o["formattedAddress"])?.jsonPrimitive?.content,
                    latitude = loc["latitude"]!!.jsonPrimitive.double,
                    longitude = loc["longitude"]!!.jsonPrimitive.double,
                    types = o["types"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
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
                    .header("X-Goog-FieldMask", "places.displayName,places.shortFormattedAddress,places.formattedAddress,places.location,places.types")
                    // Lets a key restricted to this Android app authorize the call.
                    .header("X-Android-Package", context.packageName)
                    .apply { signingSha1()?.let { header("X-Android-Cert", it) } }
                    .build()
                http.client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null }
            }.getOrNull()
        } ?: return emptyList()
        return runCatching { VenuePick.parse(Json.parseToJsonElement(text)) }.getOrDefault(emptyList())
            .map { it.copy(distanceM = Geo.haversineMeters(latitude, longitude, it.latitude, it.longitude)) }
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
