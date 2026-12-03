import { haversineMeters, isValidCoordinates } from './geo';
import type { FixStatus, LocationFix, ResolvedPlace } from './types';

/** A fix measured within this window of the shutter counts as "fresh". */
export const FRESH_FIX_MS = 15_000;
/** Older than this, a fix is discarded rather than attached. */
export const MAX_STALE_FIX_MS = 5 * 60_000;
/** Accuracy at or better than this, on a fresh fix, may be shown without "Near". */
export const PRECISE_ACCURACY_M = 25;
/** A place lookup is reused for a fix only if made within this distance (or the fix accuracy). */
export const PLACE_REUSE_RADIUS_M = 50;

export type PermissionState = 'unknown' | 'granted' | 'denied';

export function fixAgeMs(fix: LocationFix, now: number): number {
  const t = Date.parse(fix.timestamp);
  if (Number.isNaN(t)) return Number.POSITIVE_INFINITY;
  return Math.max(0, now - t);
}

export function classifyFix(fix: LocationFix | null, now: number): 'fresh' | 'stale' | 'expired' | 'none' {
  if (!fix || !isValidCoordinates(fix)) return 'none';
  const age = fixAgeMs(fix, now);
  if (age <= FRESH_FIX_MS) return 'fresh';
  if (age <= MAX_STALE_FIX_MS) return 'stale';
  return 'expired';
}

/** True when a place lookup was made close enough to this fix to describe it. */
export function placeMatchesFix(place: ResolvedPlace | null, fix: LocationFix | null): boolean {
  if (!place || !fix) return false;
  const radius = Math.max(PLACE_REUSE_RADIUS_M, fix.accuracy ?? 0);
  return (
    haversineMeters(
      { latitude: place.forLatitude, longitude: place.forLongitude },
      { latitude: fix.latitude, longitude: fix.longitude },
    ) <= radius
  );
}

export type ShutterSnapshot = {
  capturedAt: string;
  tzOffsetMinutes: number;
  fix: LocationFix | null;
  fixStatus: FixStatus;
  fixAgeMs: number | null;
  place: ResolvedPlace | null;
};

/**
 * Freeze what we know about location at the shutter moment.
 * The result is copied, so later live updates can never change it.
 */
export function snapshotAtShutter(input: {
  fix: LocationFix | null;
  place: ResolvedPlace | null;
  permission: PermissionState;
  now?: Date;
}): ShutterSnapshot {
  const now = input.now ?? new Date();
  const base = {
    capturedAt: now.toISOString(),
    tzOffsetMinutes: -now.getTimezoneOffset(),
  };

  if (input.permission === 'denied') {
    return { ...base, fix: null, fixStatus: 'denied', fixAgeMs: null, place: null };
  }

  const cls = classifyFix(input.fix, now.getTime());
  if (cls === 'none' || cls === 'expired' || !input.fix) {
    return { ...base, fix: null, fixStatus: 'none', fixAgeMs: null, place: null };
  }

  const fix = { ...input.fix };
  return {
    ...base,
    fix,
    fixStatus: cls,
    fixAgeMs: fixAgeMs(fix, now.getTime()),
    place: placeMatchesFix(input.place, fix) && input.place ? { ...input.place } : null,
  };
}

/**
 * Decides when a new live fix deserves a fresh reverse lookup, so we do not
 * hammer geocoders on every GPS tick. Pure — caller supplies time.
 */
export class LookupGate {
  private lastAt = 0;
  private lastCoords: { latitude: number; longitude: number } | null = null;
  private failures = 0;

  constructor(
    private readonly minIntervalMs = 4_000,
    private readonly minDistanceM = 30,
    private readonly maxBackoffMs = 60_000,
  ) {}

  shouldLookup(coords: { latitude: number; longitude: number }, now: number): boolean {
    const interval = Math.min(this.maxBackoffMs, this.minIntervalMs * 2 ** this.failures);
    if (now - this.lastAt < interval) return false;
    if (this.lastCoords && this.failures === 0) {
      if (haversineMeters(this.lastCoords, coords) < this.minDistanceM) return false;
    }
    return true;
  }

  markStarted(coords: { latitude: number; longitude: number }, now: number): void {
    this.lastAt = now;
    this.lastCoords = { latitude: coords.latitude, longitude: coords.longitude };
  }

  markResult(ok: boolean): void {
    this.failures = ok ? 0 : Math.min(this.failures + 1, 6);
  }
}

/** Hands out tickets; only the most recent ticket's result is accepted. */
export class LatestOnly {
  private seq = 0;
  next(): number {
    this.seq += 1;
    return this.seq;
  }
  isCurrent(ticket: number): boolean {
    return ticket === this.seq;
  }
}

/** A newer reading replaces the current one unless it is much worse and the current one is still fresh. */
export function isBetterFix(current: LocationFix | null, next: LocationFix): boolean {
  if (!current) return true;
  const age = Date.parse(next.timestamp) - Date.parse(current.timestamp);
  if (age > 8_000) return true;
  if (current.accuracy == null) return true;
  if (next.accuracy == null) return false;
  return next.accuracy <= current.accuracy * 1.5 + 5;
}

