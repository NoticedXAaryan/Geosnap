package com.geosnap.app.core.geo

import kotlinx.coroutines.async
import com.geosnap.app.core.logic.AddressFormat
import com.geosnap.app.core.model.PlaceSource

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.geosnap.app.core.logic.GeocodeParse
import com.geosnap.app.core.logic.Tiles
import com.geosnap.app.core.logic.WeatherLogic
import com.geosnap.app.core.model.ResolvedPlace
import com.geosnap.app.core.model.Weather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** One HTTP client for the app. Every request identifies GeoSnap, as OSM's policies require. */
class Http(context: Context) {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .cache(Cache(File(context.cacheDir, "http"), 40L * 1024 * 1024))
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", Tiles.USER_AGENT).build()) }
        .build()

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
            client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null }
        }.getOrNull()
    }

    suspend fun getBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { client.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body.bytes() else null } }.getOrNull()
    }
}

/** Reverse geocoding: Nominatim (rate-limited, identified) first, then the phone's own geocoder. */
class PlaceLookup(private val context: Context, private val http: Http) {
    val places = GooglePlaces(context, http)
    private val nominatimLock = Mutex()
    private var lastNominatimAt = 0L
    val hasDeviceGeocoder: Boolean get() = Geocoder.isPresent()

    /**
     * Address from OSM / the phone's geocoder, then — when a Google key is configured — the venue the
     * photographer is standing in (nearest real place inside the GPS accuracy) replaces the road name.
     */
    suspend fun resolve(latitude: Double, longitude: Double, online: Boolean, accuracyM: Double? = null): ResolvedPlace? = kotlinx.coroutines.coroutineScope {
        // Venue candidates: Google Places when keyed, otherwise OpenStreetMap's named places (Overpass).
        val venues = if (!online) null else async { if (places.available) places.nearby(latitude, longitude, accuracyM) else OsmVenues.nearby(http, latitude, longitude, accuracyM) }
        val nearby = venues?.await()
        // Nominatim refuses requests when its strict rate limit is hit; Photon's address fields fill in.
        val base = (if (online) nominatim(latitude, longitude) else null) ?: device(latitude, longitude)
            ?: (if (online) photonAddress(latitude, longitude, nearby) else null)
        val venue = nearby?.let { VenuePick.choose(it, latitude, longitude, accuracyM) }
        if (venue == null) return@coroutineScope base
        venuePlace(venue, base, latitude, longitude, if (places.available) PlaceSource.Google else PlaceSource.Nominatim)
    }

    /** Street address from Photon: the nearest result's address parts (venues already fetched are reused). */
    private suspend fun photonAddress(latitude: Double, longitude: Double, nearby: List<Venue>?): ResolvedPlace? {
        val list = nearby?.takeIf { it.isNotEmpty() } ?: OsmVenues.nearby(http, latitude, longitude, 30.0)
        val parts = list.mapNotNull { it.parts }.fold(null as com.geosnap.app.core.model.AddressParts?) { acc, p -> AddressFormat.merge(acc, p) } ?: return null
        val address = AddressFormat.full(null, parts).ifEmpty { return null }
        return ResolvedPlace(
            label = AddressFormat.label(null, parts).ifEmpty { address }, address = address,
            city = parts.city, region = parts.state, country = parts.country, source = PlaceSource.Nominatim,
            resolvedAt = java.time.Instant.now().toString(), forLatitude = latitude, forLongitude = longitude, parts = parts,
        )
    }

    /** A venue as a place: its own address parts first, gaps filled from the street lookup. */
    fun venuePlace(venue: Venue, base: ResolvedPlace?, latitude: Double, longitude: Double, source: PlaceSource): ResolvedPlace {
        val parts = AddressFormat.merge(venue.parts, base?.parts)
        return ResolvedPlace(
            label = AddressFormat.label(venue.name, parts),
            address = AddressFormat.full(venue.name, parts).ifEmpty { listOfNotNull(venue.name, venue.address ?: base?.address).joinToString(", ") },
            city = parts?.city ?: base?.city, region = parts?.state ?: base?.region, country = parts?.country ?: base?.country,
            source = source, resolvedAt = java.time.Instant.now().toString(),
            forLatitude = latitude, forLongitude = longitude,
            parts = parts, venue = venue.name, venueDistanceM = venue.distanceM,
        )
    }

    /** Candidates for "Change place": nearby venues, nearest first. Empty without a Google key. */
    suspend fun nearbyVenues(latitude: Double, longitude: Double, accuracyM: Double?): List<Venue> =
        if (places.available) places.nearby(latitude, longitude, accuracyM) else OsmVenues.nearby(http, latitude, longitude, accuracyM)

    private suspend fun nominatim(latitude: Double, longitude: Double): ResolvedPlace? = nominatimLock.withLock {
        val wait = lastNominatimAt + GeocodeParse.NOMINATIM_MIN_INTERVAL_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastNominatimAt = System.currentTimeMillis()
        val lang = Locale.getDefault().toLanguageTag()
        val body = http.getText(GeocodeParse.nominatimUrl(latitude, longitude), mapOf("Accept" to "application/json", "Accept-Language" to "$lang,en;q=0.8")) ?: return@withLock null
        runCatching { GeocodeParse.parseNominatim(Json.parseToJsonElement(body), latitude, longitude) }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private suspend fun device(latitude: Double, longitude: Double): ResolvedPlace? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val address: Address? = withTimeoutOrNull(6_000) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses.firstOrNull()) }
                        override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                    })
                }
            } else withContext(Dispatchers.IO) { runCatching { geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull() }.getOrNull() }
        }
        address ?: return null
        val line = (0..address.maxAddressLineIndex).mapNotNull { address.getAddressLine(it) }.joinToString(", ").ifEmpty { null }
        return GeocodeParse.parseDevice(
            GeocodeParse.DeviceAddress(
                name = address.featureName,
                street = listOfNotNull(address.subThoroughfare, address.thoroughfare).joinToString(" ").ifEmpty { null },
                district = address.subLocality,
                city = address.locality,
                subregion = address.subAdminArea,
                region = address.adminArea,
                country = address.countryName,
                formattedAddress = line,
                postcode = address.postalCode,
            ),
            latitude, longitude,
        )
    }
}

class WeatherClient(private val http: Http) {
    suspend fun fetch(latitude: Double, longitude: Double): Weather? {
        val body = http.getText(WeatherLogic.url(latitude, longitude)) ?: return null
        return runCatching { WeatherLogic.parseOpenMeteo(Json.parseToJsonElement(body)) }.getOrNull()
    }
}
