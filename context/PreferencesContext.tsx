import AsyncStorage from '@react-native-async-storage/async-storage';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';

import { setHapticsEnabled } from '@/lib/haptics';
import type { Preferences } from '@/lib/types';

const STORAGE_KEY = 'geosnap.preferences.v1';

export const DEFAULT_PREFERENCES: Preferences = {
  onboardingComplete: false,
  appearance: 'dark',
  cameraGrid: false,
  cameraTimer: 0,
  cameraShowStamp: true,
  overlayStyle: 'map',
  overlayPosition: 'bottom-left',
  units: 'metric',
  flashMode: 'off',
  stampShowCoordinates: true,
  stampShowTime: true,
  librarySave: 'stamped',
  onlineLookup: true,
  reviewAfterCapture: false,
  cameraAspect: '4:3',
  openCameraOnLaunch: false,
  photoQuality: 'max',
  mapStyle: 'standard',
  coordFormat: 'decimal',
  timeFormat: 'auto',
  stampSize: 'medium',
  haptics: true,
  shutterSound: true,
  mirrorFront: true,
  defaultMode: 'photo',
  videoQuality: '1080p',
  stabilization: 'auto',
  recordAudio: true,
};

type PreferencesContextValue = {
  preferences: Preferences;
  loading: boolean;
  update: (patch: Partial<Preferences>) => Promise<void>;
  completeOnboarding: () => Promise<void>;
  resetOnboarding: () => Promise<void>;
};

const PreferencesContext = createContext<PreferencesContextValue | null>(null);

async function readPreferences(): Promise<Preferences> {
  try {
    const raw = await AsyncStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_PREFERENCES;
    const parsed = JSON.parse(raw) as Partial<Preferences>;
    return { ...DEFAULT_PREFERENCES, ...parsed };
  } catch {
    return DEFAULT_PREFERENCES;
  }
}

export function PreferencesProvider({ children }: { children: React.ReactNode }) {
  const [preferences, setPreferences] = useState<Preferences>(DEFAULT_PREFERENCES);
  const [loading, setLoading] = useState(true);
  const ref = useRef(preferences);
  useEffect(() => setHapticsEnabled(preferences.haptics), [preferences.haptics]);

  useEffect(() => {
    let mounted = true;
    const timeout = setTimeout(() => mounted && setLoading(false), 2500);
    readPreferences()
      .then((stored) => {
        if (!mounted) return;
        ref.current = stored;
        setPreferences(stored);
      })
      .finally(() => mounted && setLoading(false));
    return () => {
      mounted = false;
      clearTimeout(timeout);
    };
  }, []);

  const update = useCallback(async (patch: Partial<Preferences>) => {
    const next = { ...ref.current, ...patch };
    ref.current = next;
    setPreferences(next);
    await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  }, []);

  const value = useMemo<PreferencesContextValue>(
    () => ({
      preferences,
      loading,
      update,
      completeOnboarding: () => update({ onboardingComplete: true }),
      resetOnboarding: () => update({ onboardingComplete: false }),
    }),
    [loading, preferences, update],
  );

  return <PreferencesContext.Provider value={value}>{children}</PreferencesContext.Provider>;
}

export function usePreferences(): PreferencesContextValue {
  const ctx = useContext(PreferencesContext);
  if (!ctx) throw new Error('usePreferences must be used within PreferencesProvider');
  return ctx;
}
