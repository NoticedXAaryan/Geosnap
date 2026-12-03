package com.geosnap.app.core.logic

import com.geosnap.app.core.model.FixStatus
import com.geosnap.app.core.model.LocationFix
import com.geosnap.app.core.model.ResolvedPlace
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/** Port of v0 lib/fix.ts: freshness, snapshot at the shutter, lookup throttling, better-fix rule. */
object FixRules {
    /** A fix measured within this window of the shutter counts as "fresh". */
    const val FRESH_FIX_MS = 15_000L
    /** Older than this, a fix is discarded rather than attached. */
    const val MAX_STALE_FIX_MS = 5 * 60_000L
    /** Accuracy at or better than this, on a fresh fix, may be shown without "Near". */
    const val PRECISE_ACCURACY_M = 25.0
    /** A place lookup is reused for a fix only if made within this distance (or the fix accuracy). */
    const val PLACE_REUSE_RADIUS_M = 50.0

    fun parseMillis(iso: String): Long? = runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()

    fun fixAgeMs(fix: LocationFix, now: Long): Long {
        val t = parseMillis(fix.timestamp) ?: return Long.MAX_VALUE
        return max(0, now - t)
    }

    enum class FixClass { Fresh, Stale, Expired, None }

    fun classifyFix(fix: LocationFix?, now: Long): FixClass {
        if (fix == null || !Geo.isValidCoordinates(fix.latitude, fix.longitude)) return FixClass.None
        val age = fixAgeMs(fix, now)
        return when {
            age <= FRESH_FIX_MS -> FixClass.Fresh
            age <= MAX_STALE_FIX_MS -> FixClass.Stale
            else -> FixClass.Expired
        }
    }

    /** True when a place lookup was made close enough to this fix to describe it. */
    fun placeMatchesFix(place: ResolvedPlace?, fix: LocationFix?): Boolean {
        if (place == null || fix == null) return false
        val radius = max(PLACE_REUSE_RADIUS_M, fix.accuracy ?: 0.0)
        return Geo.haversineMeters(place.forLatitude, place.forLongitude, fix.latitude, fix.longitude) <= radius
    }

    /** A newer reading replaces the current one unless it is much worse and the current one is still fresh. */
    fun isBetterFix(current: LocationFix?, next: LocationFix): Boolean {
        if (current == null) return true
        val age = (parseMillis(next.timestamp) ?: 0) - (parseMillis(current.timestamp) ?: 0)
        if (age > 8_000) return true
        val cur = current.accuracy ?: return true
        val nxt = next.accuracy ?: return false
        return nxt <= cur * 1.5 + 5
    }
}

enum class PermissionState { Unknown, Granted, Denied }

data class ShutterSnapshot(
    val capturedAt: String,
    val tzOffsetMinutes: Int,
    val fix: LocationFix?,
    val fixStatus: FixStatus,
    val fixAgeMs: Long?,
    val place: ResolvedPlace?,
)

/** Freeze what we know about location at the shutter moment; later live updates can never change it. */
fun snapshotAtShutter(fix: LocationFix?, place: ResolvedPlace?, permission: PermissionState, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): ShutterSnapshot {
    val capturedAt = now.toString()
    val tz = zone.rules.getOffset(now).totalSeconds / 60
    if (permission == PermissionState.Denied) return ShutterSnapshot(capturedAt, tz, null, FixStatus.Denied, null, null)
    val cls = FixRules.classifyFix(fix, now.toEpochMilli())
    if (cls == FixRules.FixClass.None || cls == FixRules.FixClass.Expired || fix == null) {
        return ShutterSnapshot(capturedAt, tz, null, FixStatus.None, null, null)
    }
    return ShutterSnapshot(
        capturedAt = capturedAt,
        tzOffsetMinutes = tz,
        fix = fix.copy(),
        fixStatus = if (cls == FixRules.FixClass.Fresh) FixStatus.Fresh else FixStatus.Stale,
        fixAgeMs = FixRules.fixAgeMs(fix, now.toEpochMilli()),
        place = if (FixRules.placeMatchesFix(place, fix)) place?.copy() else null,
    )
}

/** Decides when a new live fix deserves a fresh reverse lookup. Pure: caller supplies time. */
class LookupGate(private val minIntervalMs: Long = 4_000, private val minDistanceM: Double = 30.0, private val maxBackoffMs: Long = 60_000) {
    private var lastAt = 0L
    private var lastLat: Double? = null
    private var lastLng: Double? = null
    private var failures = 0

    fun shouldLookup(latitude: Double, longitude: Double, now: Long): Boolean {
        val interval = min(maxBackoffMs, minIntervalMs * (1L shl failures))
        if (now - lastAt < interval) return false
        val la = lastLat
        val lo = lastLng
        if (la != null && lo != null && failures == 0 && Geo.haversineMeters(la, lo, latitude, longitude) < minDistanceM) return false
        return true
    }

    fun markStarted(latitude: Double, longitude: Double, now: Long) {
        lastAt = now
        lastLat = latitude
        lastLng = longitude
    }

    fun markResult(ok: Boolean) {
        failures = if (ok) 0 else min(failures + 1, 6)
    }
}

/** Hands out tickets; only the most recent ticket's result is accepted. */
class LatestOnly {
    private var seq = 0
    fun next(): Int = ++seq
    fun isCurrent(ticket: Int) = ticket == seq
}
