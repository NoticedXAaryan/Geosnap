import * as Location from 'expo-location';
import { AppState } from 'react-native';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';

import { isBetterFix, LatestOnly, LookupGate, type PermissionState, placeMatchesFix } from '@/lib/fix';
import { parseDeviceAddress, reverseGeocodeOnline } from '@/lib/geocode';
import { isValidCoordinates } from '@/lib/geo';
import type { LocationFix, ResolvedPlace } from '@/lib/types';
import { usePreferences } from './PreferencesContext';

type LocationContextValue = {
  permission: PermissionState;
  /** Latest measured fix (live, only updated while a screen is watching). */
  fix: LocationFix | null;
  /** Place for the latest fix, or null if not resolved yet / not matching. */
  place: ResolvedPlace | null;
  error: string | null;
  requestPermission: () => Promise<boolean>;
  /** Re-read the OS permission (after onboarding prompts or a trip to Settings). */
  refreshPermission: () => Promise<void>;
  /** Reverse-geocode specific coordinates (e.g. a frozen capture fix). */
  resolvePlace: (coords: { latitude: number; longitude: number }) => Promise<ResolvedPlace | null>;
  /** Internal: screens call useLiveLocation instead. */
  setWatching: (key: string, on: boolean) => void;
  /** Android 12+: false when the user granted only approximate location. */
  precise: boolean;
  /** Take a fresh high-accuracy fix right now and look the place up again. */
  refresh: () => Promise<void>;
  refreshing: boolean;
};

const LocationContext = createContext<LocationContextValue | null>(null);

const GOOGLE_KEY = process.env.EXPO_PUBLIC_GOOGLE_MAPS_API_KEY?.trim() || undefined;

function toFix(p: Location.LocationObject): LocationFix | null {
  const fix: LocationFix = {
    latitude: p.coords.latitude,
    longitude: p.coords.longitude,
    accuracy: typeof p.coords.accuracy === 'number' ? p.coords.accuracy : null,
    altitude: typeof p.coords.altitude === 'number' ? p.coords.altitude : null,
    timestamp: new Date(p.timestamp || Date.now()).toISOString(),
  };
  return isValidCoordinates(fix) ? fix : null;
}

function mapPermission(status: Location.PermissionStatus | string): PermissionState {
  if (status === 'granted') return 'granted';
  if (status === 'denied') return 'denied';
  return 'unknown';
}

export function LocationProvider({ children }: { children: React.ReactNode }) {
  const { preferences } = usePreferences();
  const [permission, setPermission] = useState<PermissionState>('unknown');
  const [fix, setFix] = useState<LocationFix | null>(null);
  const [place, setPlace] = useState<ResolvedPlace | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [watchers, setWatchers] = useState<Set<string>>(new Set());
  const [precise, setPrecise] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const fixRef = useRef<LocationFix | null>(null);

  const gate = useRef(new LookupGate());
  const latest = useRef(new LatestOnly());
  const onlineRef = useRef(preferences.onlineLookup);
  onlineRef.current = preferences.onlineLookup;

  const refreshPermission = useCallback(async () => {
    try {
      const r = await Location.getForegroundPermissionsAsync();
      setPermission(mapPermission(r.status));
      setPrecise(r.android?.accuracy !== 'coarse');
    } catch {
      /* keep the last known state */
    }
  }, []);

  useEffect(() => {
    void refreshPermission();
    // Coming back from system Settings may have changed the answer.
    const sub = AppState.addEventListener('change', (s) => s === 'active' && void refreshPermission());
    return () => sub.remove();
  }, [refreshPermission]);

  const requestPermission = useCallback(async () => {
    try {
      const current = await Location.getForegroundPermissionsAsync();
      if (current.granted) {
        setPermission('granted');
        return true;
      }
      const res = await Location.requestForegroundPermissionsAsync();
      setPermission(mapPermission(res.status));
      setPrecise(res.android?.accuracy !== 'coarse');
      return res.granted;
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Location unavailable');
      return false;
    }
  }, []);

  const resolvePlace = useCallback(async (coords: { latitude: number; longitude: number }) => {
    if (onlineRef.current) {
      try {
        const online = await reverseGeocodeOnline(coords, { googleKey: GOOGLE_KEY });
        if (online) return online;
      } catch {
        // fall back to device geocoder
      }
    }
    try {
      const results = await Location.reverseGeocodeAsync(coords);
      return parseDeviceAddress(results[0], coords);
    } catch {
      return null;
    }
  }, []);

  const handleFix = useCallback(
    (next: LocationFix, force = false) => {
      if (!force && !isBetterFix(fixRef.current, next)) return;
      fixRef.current = next;
      setFix(next);
      setError(null);
      // Drop a place that no longer describes where we are.
      setPlace((p) => (placeMatchesFix(p, next) ? p : null));
      const now = Date.now();
      if (!force && !gate.current.shouldLookup(next, now)) return;
      gate.current.markStarted(next, now);
      const ticket = latest.current.next();
      resolvePlace(next)
        .then((resolved) => {
          gate.current.markResult(!!resolved);
          // Ignore responses that arrive after a newer lookup started.
          if (latest.current.isCurrent(ticket) && resolved) setPlace(resolved);
        })
        .catch(() => gate.current.markResult(false));
    },
    [resolvePlace],
  );

  const active = watchers.size > 0;

  useEffect(() => {
    if (!active || permission !== 'granted') return;
    let sub: Location.LocationSubscription | null = null;
    let cancelled = false;

    (async () => {
      try {
        // Only seed from a recent, precise fix; an old coarse one is what made the place look far off.
        const last = await Location.getLastKnownPositionAsync({ maxAge: 10_000, requiredAccuracy: 50 });
        const seeded = last ? toFix(last) : null;
        if (seeded && !cancelled) handleFix(seeded);
      } catch {
        // no last known position
      }
      try {
        sub = await Location.watchPositionAsync(
          { accuracy: Location.Accuracy.BestForNavigation, timeInterval: 1_000, distanceInterval: 0, mayShowUserSettingsDialog: true },
          (p) => {
            const f = toFix(p);
            if (f) handleFix(f);
          },
          () => undefined,
        );
        if (cancelled) sub.remove();
      } catch (e) {
        if (!cancelled) setError(e instanceof Error ? e.message : 'Location unavailable');
      }
    })();

    return () => {
      cancelled = true;
      sub?.remove();
    };
  }, [active, permission, handleFix]);

  const refresh = useCallback(async () => {
    if (permission !== 'granted') {
      await requestPermission();
      return;
    }
    if (!precise) {
      // Ask again: Android offers "Precise" in the same dialog.
      await requestPermission();
    }
    setRefreshing(true);
    try {
      const p = await Promise.race([
        Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.BestForNavigation, mayShowUserSettingsDialog: true }),
        new Promise<null>((r) => setTimeout(() => r(null), 9_000)),
      ]);
      const f = p ? toFix(p) : null;
      if (f) handleFix(f, true);
    } catch {
      /* keep the current fix */
    } finally {
      setRefreshing(false);
    }
  }, [permission, precise, requestPermission, handleFix]);

  const setWatching = useCallback((key: string, on: boolean) => {
    setWatchers((prev) => {
      if (on === prev.has(key)) return prev;
      const next = new Set(prev);
      if (on) next.add(key);
      else next.delete(key);
      return next;
    });
  }, []);

  const value = useMemo(
    () => ({ permission, fix, place, error, requestPermission, refreshPermission, resolvePlace, setWatching, precise, refresh, refreshing }),
    [permission, fix, place, error, requestPermission, refreshPermission, resolvePlace, setWatching, precise, refresh, refreshing],
  );

  return <LocationContext.Provider value={value}>{children}</LocationContext.Provider>;
}

export function useAppLocation(): LocationContextValue {
  const ctx = useContext(LocationContext);
  if (!ctx) throw new Error('useAppLocation must be used within LocationProvider');
  return ctx;
}

/** Keep GPS running only while the calling screen is active. */
export function useLiveLocation(key: string, active: boolean): LocationContextValue {
  const ctx = useAppLocation();
  const { setWatching } = ctx;
  useEffect(() => {
    setWatching(key, active);
    return () => setWatching(key, false);
  }, [key, active, setWatching]);
  return ctx;
}
