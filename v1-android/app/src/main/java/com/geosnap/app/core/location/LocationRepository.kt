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
        _error.value = if (servicesOn()) null else "Location is off"
        // Seed only from a recent, precise fix; an old coarse one is what made places look far off.
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null && System.currentTimeMillis() - loc.time < 10_000 && loc.hasAccuracy() && loc.accuracy <= 50f) handle(loc.toFix(), force = false)
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000)
            .setMinUpdateIntervalMillis(500)
            .setWaitForAccurateLocation(true)
            .build()
        runCatching { fused.requestLocationUpdates(request, callback, Looper.getMainLooper()).addOnFailureListener { startPlatformFallback() } }
            .onFailure { startPlatformFallback() }
    }

    private fun stop() {
        if (!watching) return
        watching = false
        latest.next()
        _fix.value = null
        _place.value = null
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
        // Drop a place looked up for somewhere else.
        if (!FixRules.placeMatchesFix(_place.value, next)) _place.value = null
        val now = System.currentTimeMillis()
        if (!onlineLookup && !lookup.hasDeviceGeocoder) return
        if (!force && !gate.shouldLookup(next.latitude, next.longitude, now)) return
        gate.markStarted(next.latitude, next.longitude, now)
        val ticket = latest.next()
        scope.launch {
            val p = lookup.resolve(next.latitude, next.longitude, online = onlineLookup)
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

    /** Re-resolve the place for given coordinates (viewer "find address" / pending stamps). */
    suspend fun resolve(latitude: Double, longitude: Double): ResolvedPlace? = lookup.resolve(latitude, longitude, online = onlineLookup)
}

fun Location.toFix() = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracy = if (hasAccuracy()) accuracy.toDouble() else null,
    altitude = if (hasAltitude()) altitude else null,
    timestamp = Instant.ofEpochMilli(time).toString(),
)
