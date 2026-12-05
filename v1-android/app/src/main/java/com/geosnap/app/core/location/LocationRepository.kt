package com.geosnap.app.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.geosnap.app.core.geo.PlaceLookup
import com.geosnap.app.core.logic.FixRules
import com.geosnap.app.core.logic.LatestOnly
import com.geosnap.app.core.logic.LookupGate
import com.geosnap.app.core.logic.PermissionState
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.ResolvedPlace
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import kotlin.coroutines.resume

/**
 * Live location for the camera and capture. Port of v0 context/LocationContext.tsx, improved:
 * Fused provider at high accuracy every second, keeps the better fix, reverse lookups are throttled
 * and only the latest result is used. Errors are never pushed at the user; the chip shows the state.
 */
class LocationRepository(private val context: Context, private val scope: CoroutineScope, private val lookup: PlaceLookup) {
    private val fused = LocationServices.getFusedLocationProviderClient(context)
    private val gate = LookupGate()
    private val latest = LatestOnly()

    private val _permission = MutableStateFlow(PermissionState.Unknown)
    val permission: StateFlow<PermissionState> = _permission.asStateFlow()
    /** False when the user granted only approximate location (Android 12+). */
    private val _precise = MutableStateFlow(true)
    val precise: StateFlow<Boolean> = _precise.asStateFlow()
    private val _fix = MutableStateFlow<LocationFix?>(null)
    val fix: StateFlow<LocationFix?> = _fix.asStateFlow()
    private val _place = MutableStateFlow<ResolvedPlace?>(null)
    val place: StateFlow<ResolvedPlace?> = _place.asStateFlow()
    /** Set only when location services are switched off on the device. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    /** Device-wide location switch (quick settings). Tracked live while the camera watches. */
    private val _servicesOn = MutableStateFlow(true)
    val servicesOn: StateFlow<Boolean> = _servicesOn.asStateFlow()

    private val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000)
        .setMinUpdateIntervalMillis(500)
        .setGranularity(com.google.android.gms.location.Granularity.GRANULARITY_FINE)
        // Deliver the first reading straight away; better ones replace it as they arrive.
        .setWaitForAccurateLocation(false)
        .build()

    private val providersReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context?, i: android.content.Intent?) {
            val on = servicesOn()
            if (on == _servicesOn.value) return
            _servicesOn.value = on
            _error.value = if (on) null else "Location is off"
            // Restart so the provider picks up GPS immediately after the user switches it on.
            if (on && watching) { stop(keepFix = true); start() }
        }
    }
    private var receiverRegistered = false

    /**
     * A place chosen in the camera before shooting. It applies to new photos only while the live fix
     * still reaches it, and clears itself when you walk away — so it can't be used to fake a place.
     */
    data class PinnedPlace(val venue: com.geosnap.app.core.geo.Venue?, val place: ResolvedPlace, val anchorLat: Double, val anchorLon: Double)
    private val _pinned = MutableStateFlow<PinnedPlace?>(null)
    val pinned: StateFlow<PinnedPlace?> = _pinned.asStateFlow()
    fun pin(p: PinnedPlace?) { _pinned.value = p }

    /** The pinned place for this fix, or null when the fix no longer reaches it. */
    fun pinnedFor(fix: LocationFix?): ResolvedPlace? {
        val pp = _pinned.value ?: return null
        val f = fix ?: return null
        val ok = if (pp.venue != null) com.geosnap.app.core.geo.VenuePick.reachable(pp.venue, f.latitude, f.longitude, f.accuracy)
        else com.geosnap.app.core.logic.Geo.haversineMeters(pp.anchorLat, pp.anchorLon, f.latitude, f.longitude) <= 60.0
        if (!ok) return null
        return pp.place.copy(
            forLatitude = f.latitude, forLongitude = f.longitude,
            venueDistanceM = pp.venue?.let { com.geosnap.app.core.geo.VenuePick.gap(it, f.latitude, f.longitude) },
        )
    }

    private val watchers = mutableSetOf<String>()
    private var watching = false
    var onlineLookup = true

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { handle(it.toFix(), force = false) }
        }
    }

    fun refreshPermission(): PermissionState {
        val fine = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        _precise.value = fine
        _servicesOn.value = servicesOn()
        val state = if (fine || coarse) PermissionState.Granted else if (_permission.value == PermissionState.Unknown) PermissionState.Unknown else PermissionState.Denied
        _permission.value = state
        if (state == PermissionState.Granted && watchers.isNotEmpty()) start() else stop()
        return state
    }

    /** Called by the permission flow after the system dialog answers. */
    fun onPermissionResult(grantedAny: Boolean) {
        _permission.value = if (grantedAny) PermissionState.Granted else PermissionState.Denied
        refreshPermission()
        if (!grantedAny) _permission.value = PermissionState.Denied
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    /** Screens that need live location (camera) register while visible. */
    fun setWatching(key: String, on: Boolean) {
        if (on) watchers += key else watchers -= key
        if (watchers.isEmpty()) stop() else refreshPermission()
    }

    @SuppressLint("MissingPermission")
    private fun start() {
        if (watching || _permission.value != PermissionState.Granted) return
        watching = true
        _servicesOn.value = servicesOn()
        _error.value = if (_servicesOn.value) null else "Location is off"
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(context, providersReceiver, android.content.IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        // Seed from a reasonably recent, reasonably tight fix so the chip isn't empty; it shows as
        // "updated Xs ago" until a live reading replaces it moments later.
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null && loc.ageMs() < 120_000 && loc.hasAccuracy() && loc.accuracy <= 100f) handle(loc.toFix(), force = false)
        }
        runCatching { fused.requestLocationUpdates(request, callback, Looper.getMainLooper()).addOnFailureListener { startPlatformFallback() } }
            .onFailure { startPlatformFallback() }
    }

    private fun stop(keepFix: Boolean = false) {
        if (!watching) return
        watching = false
        latest.next()
        if (!keepFix) {
            _fix.value = null
            _place.value = null
            _pinned.value = null
            if (receiverRegistered) { runCatching { context.unregisterReceiver(providersReceiver) }; receiverRegistered = false }
        }
        fused.removeLocationUpdates(callback)
        platformListener?.let { (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(it) }
        platformListener = null
    }

    private var platformListener: android.location.LocationListener? = null

    @SuppressLint("MissingPermission")
    private fun startPlatformFallback() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!watching || platformListener != null) return
        val l = android.location.LocationListener { handle(it.toFix(), force = false) }
        platformListener = l
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { lm.isProviderEnabled(it) }.forEach {
            runCatching { lm.requestLocationUpdates(it, 1_000L, 0f, l, Looper.getMainLooper()) }
        }
    }

    private fun servicesOn(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching { androidx.core.location.LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(true)
    }

    private fun handle(next: LocationFix, force: Boolean) {
        if (!watching || !FixRules.isBetterFix(_fix.value, next)) return
        _fix.value = next
        _error.value = null
        // Walked out of reach of the place chosen in the camera: drop it.
        if (_pinned.value != null && pinnedFor(next) == null) _pinned.value = null
        // Drop a place looked up for somewhere else.
        if (!FixRules.placeMatchesFix(_place.value, next)) _place.value = null
        val now = System.currentTimeMillis()
        if (!onlineLookup && !lookup.hasDeviceGeocoder) return
        if (!force && !gate.shouldLookup(next.latitude, next.longitude, now)) return
        gate.markStarted(next.latitude, next.longitude, now)
        val ticket = latest.next()
        scope.launch {
            val p = lookup.resolve(next.latitude, next.longitude, online = onlineLookup, accuracyM = next.accuracy)
            gate.markResult(p != null)
            if (p != null && latest.isCurrent(ticket) && FixRules.placeMatchesFix(p, _fix.value)) _place.value = p
        }
    }

    /** Tap the location chip: take a fresh high-accuracy fix right now and look the place up again. */
    @SuppressLint("MissingPermission")
    fun refresh() {
        if (_refreshing.value) return
        if (refreshPermission() != PermissionState.Granted) return
        _refreshing.value = true
        scope.launch {
            val loc = withTimeoutOrNull(9_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cts = CancellationTokenSource()
                    val req = CurrentLocationRequest.Builder()
                        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                        .setMaxUpdateAgeMillis(0)
                        .setDurationMillis(9_000)
                        .build()
                    fused.getCurrentLocation(req, cts.token)
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    cont.invokeOnCancellation { cts.cancel() }
                }
            }
            loc?.let { handle(it.toFix(), force = true) }
            _refreshing.value = false
        }
    }

    /**
     * When location is switched off: Google Play's in-app "turn on location" dialog, if available.
     * Returns null when location is already on or the dialog can't be shown (caller opens Settings).
     */
    suspend fun enableServicesPrompt(): android.app.PendingIntent? = suspendCancellableCoroutine { cont ->
        val settings = com.google.android.gms.location.LocationSettingsRequest.Builder().addLocationRequest(request).setAlwaysShow(true).build()
        LocationServices.getSettingsClient(context).checkLocationSettings(settings)
            .addOnSuccessListener { if (cont.isActive) cont.resume(null) }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume((e as? com.google.android.gms.common.api.ResolvableApiException)?.resolution)
            }
    }

    /** Re-resolve the place for given coordinates (viewer "find address" / pending stamps). */
    suspend fun resolve(latitude: Double, longitude: Double, accuracyM: Double? = null): ResolvedPlace? = lookup.resolve(latitude, longitude, online = onlineLookup, accuracyM = accuracyM)

    suspend fun nearbyVenues(latitude: Double, longitude: Double, accuracyM: Double?) = if (onlineLookup) lookup.nearbyVenues(latitude, longitude, accuracyM) else emptyList()
}

fun Location.toFix() = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracy = if (hasAccuracy()) accuracy.toDouble() else null,
    altitude = if (hasAltitude()) altitude else null,
    timestamp = Instant.ofEpochMilli(System.currentTimeMillis() - ageMs()).toString(),
)

/** Age from the monotonic clock: GPS time can disagree with the phone's wall clock by seconds or more. */
fun Location.ageMs(): Long =
    (android.os.SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos).coerceAtLeast(0L) / 1_000_000L
