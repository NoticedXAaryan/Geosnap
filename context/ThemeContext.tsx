import React, { createContext, useContext, useMemo } from 'react';
import { StyleSheet, useColorScheme } from 'react-native';

import { dark, light, type Palette, typography, type Typography } from '@/lib/theme';
import { usePreferences } from './PreferencesContext';

type ThemeValue = { c: Palette; t: Typography };

const ThemeContext = createContext<ThemeValue>({ c: light, t: typography(light) });

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const system = useColorScheme();
  const { preferences } = usePreferences();
  const mode = preferences.appearance === 'system' ? (system === 'dark' ? 'dark' : 'light') : preferences.appearance;
  const value = useMemo(() => {
    const c = mode === 'dark' ? dark : light;
    return { c, t: typography(c) };
  }, [mode]);
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme(): ThemeValue {
  return useContext(ThemeContext);
}

/** Build a StyleSheet from the active palette; memoised per palette. */
export function useStyles<T extends Record<string, object>>(factory: (c: Palette) => T): T {
  const { c } = useTheme();
  // eslint-disable-next-line react-hooks/exhaustive-deps
  return useMemo(() => StyleSheet.create(factory(c)) as T, [c]);
}
