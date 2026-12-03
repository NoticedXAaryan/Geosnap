import { useFonts } from 'expo-font';
import { DarkTheme, DefaultTheme, Stack, ThemeProvider as NavThemeProvider, useRouter, useSegments } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo, useRef } from 'react';
import { ActivityIndicator, Platform, View } from 'react-native';
import 'react-native-reanimated';
import { GestureHandlerRootView } from 'react-native-gesture-handler';

import { CaptureProcessor } from '@/components/CaptureProcessor';
import { CapturesProvider } from '@/context/CapturesContext';
import { LocationProvider } from '@/context/LocationContext';
import { PreferencesProvider, usePreferences } from '@/context/PreferencesContext';
import { ThemeProvider, useTheme } from '@/context/ThemeContext';
import { fonts, MAROON } from '@/lib/theme';

export { ErrorBoundary } from 'expo-router';

export const unstable_settings = {
  anchor: '(tabs)',
};

SplashScreen.preventAutoHideAsync();

/** Web: behave like an app, not a page: no rubber-band overscroll, no page scroll or pinch-zoom of the shell. */
if (Platform.OS === 'web' && typeof document !== 'undefined') {
  const css = document.createElement('style');
  css.textContent = 'html,body{overscroll-behavior:none;overflow:hidden;height:100%;background:#0C0C0E;touch-action:pan-x pan-y}#root{height:100%}*{scrollbar-width:none}*::-webkit-scrollbar{display:none;width:0;height:0}';
  document.head.appendChild(css);
  const vp = document.querySelector('meta[name=viewport]');
  vp?.setAttribute('content', 'width=device-width, initial-scale=1, maximum-scale=1, viewport-fit=cover');
}

function Splash() {
  return (
    <View style={{ flex: 1, backgroundColor: MAROON, alignItems: 'center', justifyContent: 'center' }}>
      <ActivityIndicator color="#F2E6B8" size="large" />
    </View>
  );
}

function OnboardingGate({ children }: { children: React.ReactNode }) {
  const { preferences, loading } = usePreferences();
  const segments = useSegments();
  const router = useRouter();
  const launched = useRef(false);

  useEffect(() => {
    if (loading) return;
    // "Open camera on launch": once per app start, only from the home screen.
    if (!launched.current) {
      launched.current = true;
      if (preferences.onboardingComplete && preferences.openCameraOnLaunch && segments[0] === '(tabs)') {
        router.push('/camera');
        return;
      }
    }
    const onOnboarding = segments[0] === 'onboarding';
    if (!preferences.onboardingComplete && !onOnboarding) {
      router.replace('/onboarding');
    } else if (preferences.onboardingComplete && onOnboarding) {
      router.replace('/(tabs)');
    }
  }, [loading, preferences.onboardingComplete, preferences.openCameraOnLaunch, router, segments]);

  if (loading) return <Splash />;
  return <>{children}</>;
}

function ThemedApp() {
  const { c } = useTheme();
  const navTheme = useMemo(() => {
    const base = c.scheme === 'dark' ? DarkTheme : DefaultTheme;
    return {
      ...base,
      colors: {
        ...base.colors,
        primary: c.primary,
        background: c.background,
        card: c.background,
        text: c.text,
        border: c.border,
        notification: c.accent,
      },
    };
  }, [c]);

  return (
    <NavThemeProvider value={navTheme}>
      <StatusBar style={c.scheme === 'dark' ? 'light' : 'dark'} />
      <OnboardingGate>
        <Stack
          screenOptions={{
            headerStyle: { backgroundColor: c.background },
            headerTintColor: c.text,
            headerTitleStyle: { fontFamily: fonts.label },
            headerShadowVisible: false,
            contentStyle: { backgroundColor: c.background },
            animation: 'ios_from_right',
            animationDuration: 380,
          }}>
          <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
          <Stack.Screen name="onboarding" options={{ headerShown: false, animation: 'fade' }} />
          <Stack.Screen name="permissions" options={{ headerShown: false }} />
          <Stack.Screen name="camera" options={{ headerShown: false, presentation: 'fullScreenModal', animation: 'fade', animationDuration: 260 }} />
          <Stack.Screen name="settings" options={{ title: 'Settings' }} />
          <Stack.Screen name="calendar" options={{ headerShown: false, animation: 'slide_from_bottom' }} />
          <Stack.Screen name="preview" options={{ headerShown: false, presentation: 'fullScreenModal', gestureEnabled: false }} />
          <Stack.Screen name="support" options={{ title: 'Support GeoSnap', presentation: 'modal' }} />
          <Stack.Screen name="media/[id]" options={{ headerShown: false, animation: 'fade' }} />
        </Stack>
        <CaptureProcessor />
      </OnboardingGate>
    </NavThemeProvider>
  );
}

export default function RootLayout() {
  const [loaded, error] = useFonts({
    SpaceMono: require('../assets/fonts/SpaceMono-Regular.ttf'),
    Sora_600SemiBold: require('../assets/fonts/Sora-600.ttf'),
    Manrope_400Regular: require('../assets/fonts/Manrope-400.ttf'),
    Manrope_600SemiBold: require('../assets/fonts/Manrope-600.ttf'),
  });

  useEffect(() => {
    if (error) console.warn('Font load warning', error);
  }, [error]);

  useEffect(() => {
    if (loaded || error) SplashScreen.hideAsync();
  }, [loaded, error]);

  // A missing font must not block the app — system fallbacks are fine.
  if (!loaded && !error) return <Splash />;

  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
    <PreferencesProvider>
      <ThemeProvider>
        <CapturesProvider>
          <LocationProvider>
            <ThemedApp />
          </LocationProvider>
        </CapturesProvider>
      </ThemeProvider>
    </PreferencesProvider>
    </GestureHandlerRootView>
  );
}
