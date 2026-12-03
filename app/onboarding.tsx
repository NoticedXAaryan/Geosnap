import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useRef, useState } from 'react';
import {
  type NativeScrollEvent,
  type NativeSyntheticEvent,
  type ScrollViewInstance,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import Animated, { FadeInRight, FadeOutLeft, useAnimatedStyle, withSpring } from 'react-native-reanimated';
import { SafeAreaView } from 'react-native-safe-area-context';

import { spring } from '@/lib/motion';

import { Icon } from '@/components/Icon';
import { MapStamp } from '@/components/MapStamp';
import { Button, LogoMark } from '@/components/ui';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { brandImages } from '@/lib/assets';
import { missingCritical, PERMISSIONS, requestAllPermissions } from '@/lib/permissions';
import { BONE, CORAL, fonts, INK, radius, spacing, SURVEY_YELLOW } from '@/lib/theme';

const hero = require('../assets/images/onboarding-hero.jpg');

type Page = { key: string; title: string; body: string };
const PAGES: Page[] = [
  { key: 'stamp', title: 'Every photo knows where it was taken.', body: 'Address, coordinates, time and a map, stamped the moment you press the shutter.' },
  { key: 'shoot', title: 'Shoot first. Sort it out later.', body: 'Shots save instantly, so you can take three and keep the best one. Notes are optional.' },
  { key: 'access', title: 'One tap to get set up.', body: 'Your phone will ask for a few things. Everything stays on your phone unless you share it.' },
];

/** Fictional example; the hero is labelled “Example”. */
const EXAMPLE = {
  address: 'Hinjewadi Phase 1, Pune, Maharashtra, India',
  coords: 'Lat 18.591300° Long 73.738900°',
  time: 'Today 10:42 AM GMT +05:30',
  latitude: 18.5913,
  longitude: 73.7389,
};

export default function OnboardingScreen() {
  const router = useRouter();
  const { width, height } = useWindowDimensions();
  const { completeOnboarding, preferences } = usePreferences();
  const { refreshPermission } = useAppLocation();
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(false);
  const scroller = useRef<ScrollViewInstance>(null);

  const last = page === PAGES.length - 1;
  const artH = Math.max(220, height * 0.42);

  const goTo = (i: number) => {
    setPage(i);
    scroller.current?.scrollTo({ x: i * width, animated: true });
  };
  const onScrollEnd = (e: NativeSyntheticEvent<NativeScrollEvent>) => setPage(Math.round(e.nativeEvent.contentOffset.x / width));

  const getStarted = async () => {
    setBusy(true);
    try {
      const statuses = await requestAllPermissions();
      await refreshPermission();
      await completeOnboarding();
      if (missingCritical(statuses).length) router.replace({ pathname: '/permissions', params: { from: 'onboarding' } });
      else router.replace(preferences.openCameraOnLaunch ? '/camera' : '/(tabs)');
    } finally {
      setBusy(false);
    }
  };

  const skip = async () => {
    await completeOnboarding();
    router.replace('/(tabs)');
  };

  return (
    <SafeAreaView style={styles.safe} testID="onboarding-screen">
      <StatusBar style="light" />
      <View style={styles.top}>
        <View style={styles.brandRow}>
          <LogoMark size={30} />
          <Text style={styles.brand} testID="onboarding-brand">
            GeoSnap
          </Text>
        </View>
        <Pressable onPress={skip} disabled={busy} hitSlop={12} accessibilityRole="button" accessibilityLabel="Not now" testID="onboarding-skip">
          <Text style={styles.skip}>Skip</Text>
        </Pressable>
      </View>

      <ScrollView
        ref={scroller}
        horizontal
        pagingEnabled
        showsHorizontalScrollIndicator={false}
        onMomentumScrollEnd={onScrollEnd}
        scrollEventThrottle={16}
        style={{ flexGrow: 0, height: artH }}>
        {PAGES.map((p) => (
          <View key={p.key} style={{ width, height: artH, alignItems: 'center', justifyContent: 'center', paddingHorizontal: spacing.xl }}>
            {p.key === 'stamp' ? (
              <View style={[styles.photo, { width: Math.min(width - 48, 360), height: artH - 24 }]}>
                <Image source={hero} style={StyleSheet.absoluteFill} contentFit="cover" accessibilityLabel="Example photo of a workshop" />
                <View style={styles.exampleTag}>
                  <Text style={styles.exampleText}>Example</Text>
                </View>
                <MapStamp {...EXAMPLE} width={Math.min(width - 48, 360)} weather={{ tempC: 28, humidity: 62, windKmh: 9, code: 1 }} testID="onboarding-stamp" />
              </View>
            ) : (
              <Image
                source={p.key === 'shoot' ? brandImages.captureIntro : brandImages.locationAccess}
                style={{ width: artH - 20, height: artH - 20 }}
                contentFit="contain"
                accessibilityLabel={p.key === 'shoot' ? 'Stack of instant photos' : 'Phone with a map pin'}
              />
            )}
          </View>
        ))}
      </ScrollView>

      <View style={styles.card}>
        <Animated.View key={PAGES[page].key} entering={FadeInRight.springify().damping(22).stiffness(220)} exiting={FadeOutLeft.duration(140)} style={{ gap: spacing.md }}>
          <Text style={styles.title} accessibilityRole="header">
            {PAGES[page].title}
          </Text>
          <Text style={styles.body}>{PAGES[page].body}</Text>
        </Animated.View>

        {last ? (
          <View style={styles.chips}>
            {PERMISSIONS.map((p) => (
              <View key={p.key} style={styles.chip}>
                <Icon name={p.icon} size={15} color={p.critical ? SURVEY_YELLOW : 'rgba(242,239,233,0.7)'} />
                <Text style={styles.chipText}>{p.title}</Text>
              </View>
            ))}
          </View>
        ) : null}

        <View style={styles.footer}>
          <View style={styles.dots} accessibilityLabel={`Page ${page + 1} of ${PAGES.length}`}>
            {PAGES.map((p, i) => (
              <Pressable key={p.key} onPress={() => goTo(i)} hitSlop={8} accessibilityRole="button" accessibilityLabel={`Go to page ${i + 1}`}>
                <Dot on={i === page} />
              </Pressable>
            ))}
          </View>
          {last ? (
            <Button label="Get started" arrow loading={busy} onPress={getStarted} testID="onboarding-enable-location" style={styles.cta} />
          ) : (
            <Button label="Next" arrow onPress={() => goTo(page + 1)} testID="onboarding-next" style={styles.cta} />
          )}
        </View>
      </View>
    </SafeAreaView>
  );
}

/** Page dot that stretches into the active pill with a spring. */
function Dot({ on }: { on: boolean }) {
  const style = useAnimatedStyle(() => ({
    width: withSpring(on ? 24 : 8, spring.snappy),
    backgroundColor: on ? CORAL : '#3A3A41',
  }));
  return <Animated.View style={[styles.dot, style]} />;
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: INK },
  top: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: spacing.xl, paddingTop: spacing.md, paddingBottom: spacing.sm },
  brandRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  brand: { fontFamily: fonts.heading, fontSize: 20, color: BONE, letterSpacing: -0.4 },
  skip: { fontFamily: fonts.label, fontSize: 15, color: 'rgba(242,239,233,0.7)' },
  photo: { borderRadius: radius.xl, overflow: 'hidden', backgroundColor: '#1d1d21', justifyContent: 'flex-end' },
  exampleTag: { position: 'absolute', top: 12, left: 12, backgroundColor: 'rgba(0,0,0,0.55)', borderRadius: radius.pill, paddingHorizontal: 10, paddingVertical: 4 },
  exampleText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 11 },
  card: {
    flex: 1,
    marginHorizontal: spacing.md,
    marginBottom: spacing.md,
    marginTop: spacing.md,
    borderRadius: 36,
    backgroundColor: '#18181B',
    padding: spacing.xl,
    gap: spacing.md,
    justifyContent: 'flex-end',
  },
  title: { fontFamily: fonts.heading, fontSize: 34, lineHeight: 40, letterSpacing: -1.1, color: BONE },
  body: { fontFamily: fonts.body, fontSize: 16, lineHeight: 23, color: 'rgba(242,239,233,0.66)' },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, borderRadius: radius.pill, backgroundColor: '#232327', paddingHorizontal: 12, paddingVertical: 7 },
  chipText: { fontFamily: fonts.label, fontSize: 13, color: BONE },
  footer: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: spacing.md },
  dots: { flexDirection: 'row', gap: 6, alignItems: 'center' },
  dot: { width: 8, height: 8, borderRadius: 4, backgroundColor: '#3A3A41' },
  dotOn: { width: 24, backgroundColor: CORAL },
  cta: { minWidth: 160 },
});
