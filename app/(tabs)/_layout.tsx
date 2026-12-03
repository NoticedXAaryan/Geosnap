import { Tabs, useFocusEffect, useRouter } from 'expo-router';
import type { BottomTabBarProps } from 'expo-router/build/layouts/Tabs';
import { useCallback, useEffect, useState } from 'react';
import { type LayoutChangeEvent, Pressable, useWindowDimensions, View } from 'react-native';
import Animated, {
  FadeIn,
  FadeOut,
  runOnJS,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { CaptureOrb, fireRipple, type OrbState, OrbRipple } from '@/components/CaptureOrb';
import { Glass } from '@/components/Glass';
import { Icon, type IconName } from '@/components/Icon';
import { useTheme } from '@/context/ThemeContext';
import { z } from '@/lib/glass';
import { haptic } from '@/lib/haptics';
import { spring, timing } from '@/lib/motion';
import { fonts } from '@/lib/theme';

const TABS: Record<string, { label: string; icon: IconName }> = {
  index: { label: 'Photos', icon: 'gallery' },
  map: { label: 'Places', icon: 'map' },
};
const BAR_H = 56;
const ORB = 64;
const SLOT = 76;
/** Both sides are the same width so the camera orb is always dead centre. */
const SIDE_W = 104;
const PAD = 5;

/**
 * Floating glass navigation: Photos · [camera orb] · Places.
 * Compact: inactive tabs show only their icon; the tapped tab grows its label and the glass pill
 * flows into it (gliding under the orb). Both sides are equal, so the orb never moves.
 * Pressing the orb sends a ripple through the bar's glass; tapping it grows a dark disc from the orb
 * that fills the screen, and the camera fades in from it.
 */
function GeoTabBar({ state, navigateToTab }: BottomTabBarProps) {
  const { c } = useTheme();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: W, height: H } = useWindowDimensions();
  const reduced = useReducedMotion();
  const [orbState, setOrbState] = useState<OrbState>('idle');
  const [orbCentreY, setOrbCentreY] = useState(0);
  const [screenFocused, setScreenFocused] = useState(true);

  const activeName = state.routes[state.index]?.name ?? 'index';
  const indicatorX = useSharedValue(activeName === 'map' ? SIDE_W + SLOT : 0);
  const stretch = useSharedValue(1);
  const ripple = useSharedValue(0);
  const disc = useSharedValue(0);

  useEffect(() => {
    indicatorX.value = withSpring(activeName === 'map' ? SIDE_W + SLOT : 0, spring.snappy);
    stretch.value = withSequence(withTiming(1.18, timing.micro), withSpring(1, spring.snappy));
  }, [activeName, indicatorX, stretch]);

  // The bar stays mounted; reset the camera transition whenever Photos/Places are shown again.
  useFocusEffect(
    useCallback(() => {
      setScreenFocused(true);
      setOrbState('idle');
      disc.value = 0;
      return () => setScreenFocused(false);
    }, [disc]),
  );

  const indicatorStyle = useAnimatedStyle(() => ({ transform: [{ translateX: indicatorX.value }, { scaleX: stretch.value }] }));

  const D = Math.hypot(W, H) * 2.1;
  const discStyle = useAnimatedStyle(() => ({ opacity: disc.value === 0 ? 0 : 1, transform: [{ scale: Math.max(0.0001, disc.value) }] }));

  const goCamera = () => router.push('/camera');
  const openCamera = () => {
    if (orbState === 'opening') return;
    if (reduced) {
      goCamera();
      return;
    }
    setOrbState('opening');
    disc.value = ORB / D;
    disc.value = withTiming(1, timing.screen, (done) => {
      if (done) runOnJS(goCamera)();
    });
  };

  const onOrbLayout = (e: LayoutChangeEvent) => {
    const { y, height } = e.nativeEvent.layout;
    setOrbCentreY(y + height / 2);
  };

  const tab = (name: string) => {
    const i = state.routes.findIndex((r) => r.name === name);
    const route = state.routes[i];
    if (!route) return null;
    const meta = TABS[name];
    const focused = state.index === i;
    return (
      <Pressable
        key={route.key}
        onPress={() => {
          if (!focused) {
            haptic('selection');
            navigateToTab(route.key);
          }
        }}
        accessibilityRole="button"
        accessibilityState={{ selected: focused }}
        aria-current={focused ? 'page' : undefined}
        accessibilityLabel={meta.label}
        testID={`tab-${name}`}
        style={{ height: BAR_H - PAD * 2 }}>
        <Animated.View style={{ width: SIDE_W, height: BAR_H - PAD * 2, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 7 }}>
          <Icon name={meta.icon} size={21} color={focused ? c.text : c.textMuted} filled={focused} />
          {focused ? (
            <Animated.Text entering={FadeIn.duration(160)} exiting={FadeOut.duration(100)} style={{ fontFamily: fonts.label, fontSize: 13, color: c.text }}>
              {meta.label}
            </Animated.Text>
          ) : null}
        </Animated.View>
      </Pressable>
    );
  };

  const bottom = Math.max(insets.bottom, 12) + 6;
  const rowW = SIDE_W * 2 + SLOT + PAD * 2;

  return (
    <View pointerEvents="box-none" style={{ position: 'absolute', left: 0, right: 0, bottom, alignItems: 'center', zIndex: z.nav }}>
      <View style={{ width: rowW, height: BAR_H + 18, justifyContent: 'flex-end' }} pointerEvents="box-none">
        <Glass style={{ height: BAR_H, borderRadius: BAR_H / 2, flexDirection: 'row', alignItems: 'center', paddingHorizontal: PAD }} material="regular">
          {/* Sliding glass pill */}
          <Animated.View pointerEvents="none" style={[{ position: 'absolute', left: PAD, top: PAD, width: SIDE_W, height: BAR_H - PAD * 2 }, indicatorStyle]}>
            <Glass style={{ flex: 1, borderRadius: (BAR_H - PAD * 2) / 2 }} material="thin" shadow={false}>
              <View style={{ flex: 1, backgroundColor: c.scheme === 'dark' ? 'rgba(255,255,255,0.07)' : 'rgba(0,0,0,0.04)' }} />
            </Glass>
          </Animated.View>
          <OrbRipple trigger={ripple} size={ORB} x={PAD + SIDE_W + SLOT / 2} y={BAR_H / 2} />
          {tab('index')}
          <View style={{ width: SLOT }} />
          {tab('map')}
        </Glass>
        <View onLayout={onOrbLayout} style={{ position: 'absolute', left: rowW / 2 - ORB / 2, bottom: (BAR_H - ORB) / 2 + 8, zIndex: z.orb }}>
          <CaptureOrb size={ORB} state={orbState} active={screenFocused} onPressIn={() => fireRipple(ripple)} onPress={openCamera} />
        </View>
        {/* Transition disc: grows from the orb to fill the screen, then the camera fades in. */}
        <Animated.View
          pointerEvents="none"
          style={[
            { position: 'absolute', width: D, height: D, borderRadius: D / 2, backgroundColor: '#000', left: rowW / 2 - D / 2, top: orbCentreY - D / 2, zIndex: z.overlay },
            discStyle,
          ]}
        />
      </View>
    </View>
  );
}

export default function TabLayout() {
  return (
    <Tabs tabBar={(props) => <GeoTabBar {...props} />} screenOptions={{ headerShown: false, animation: 'fade' }}>
      <Tabs.Screen name="index" options={{ title: 'Photos' }} />
      <Tabs.Screen name="map" options={{ title: 'Places' }} />
    </Tabs>
  );
}
