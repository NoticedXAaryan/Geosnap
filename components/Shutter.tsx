import { useEffect } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import Animated, { interpolateColor, useAnimatedStyle, useSharedValue, withSequence, withSpring, withTiming } from 'react-native-reanimated';

import { haptic } from '@/lib/haptics';
import { duration, easing, pressScale, spring } from '@/lib/motion';
import { camera as cam } from '@/lib/theme';

export type ShutterState = 'photo' | 'video' | 'recording' | 'countdown';

const SIZE = 80;
const CORE = 64;

/**
 * Shutter that morphs between states with springs instead of swapping styles:
 * photo (white disc) → video (red disc) → recording (red rounded square) → countdown (yellow disc).
 * Compresses under the thumb, recovers elastically, and a ring of light pulses outward on each capture.
 */
export function Shutter({
  state,
  busy,
  disabled,
  captureKey,
  onPress,
  accessibilityLabel,
  testID = 'shutter-button',
}: {
  state: ShutterState;
  busy: boolean;
  disabled?: boolean;
  /** Changes on every capture: triggers the pulse. */
  captureKey: number;
  onPress: () => void;
  accessibilityLabel: string;
  testID?: string;
}) {
  const press = useSharedValue(1);
  const core = useSharedValue(1);
  const radius = useSharedValue(CORE / 2);
  const tone = useSharedValue(0); // 0 white · 1 red · 2 yellow
  const pulse = useSharedValue(0);

  useEffect(() => {
    const recording = state === 'recording';
    core.value = withSpring(recording ? 0.48 : 1, spring.snappy);
    radius.value = withSpring(recording ? 8 : CORE / 2, spring.snappy);
    tone.value = withTiming(state === 'photo' ? 0 : state === 'countdown' ? 2 : 1, { duration: duration.component, easing: easing.out });
  }, [state, core, radius, tone]);

  useEffect(() => {
    if (busy) core.value = withSpring(0.86, spring.press);
    else if (state !== 'recording') core.value = withSpring(1, spring.release);
  }, [busy, state, core]);

  useEffect(() => {
    if (!captureKey) return;
    pulse.value = 0;
    pulse.value = withSequence(withTiming(1, { duration: duration.organic, easing: easing.out }), withTiming(0, { duration: 0 }));
  }, [captureKey, pulse]);

  const outerStyle = useAnimatedStyle(() => ({ transform: [{ scale: press.value }] }));
  const coreStyle = useAnimatedStyle(() => ({
    transform: [{ scale: core.value }],
    borderRadius: radius.value,
    backgroundColor: interpolateColor(tone.value, [0, 1, 2], ['#FFFFFF', cam.record, cam.selected]),
  }));
  const pulseStyle = useAnimatedStyle(() => ({
    opacity: pulse.value === 0 ? 0 : 0.6 * (1 - pulse.value),
    transform: [{ scale: 1 + pulse.value * 0.55 }],
  }));

  return (
    <Pressable
      onPressIn={() => {
        press.value = withSpring(pressScale.orb, spring.press);
        haptic(state === 'photo' ? 'medium' : 'heavy');
      }}
      onPressOut={() => {
        press.value = withSpring(1, spring.release);
      }}
      onPress={onPress}
      disabled={disabled}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      accessibilityState={{ disabled, busy }}
      hitSlop={8}
      testID={testID}>
      <View style={styles.box}>
        <Animated.View pointerEvents="none" style={[styles.pulse, pulseStyle]} />
        <Animated.View style={[styles.ring, disabled && { opacity: 0.5 }, outerStyle]}>
          <Animated.View style={[styles.core, coreStyle]} />
        </Animated.View>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  box: { width: SIZE, height: SIZE, alignItems: 'center', justifyContent: 'center' },
  ring: {
    width: SIZE,
    height: SIZE,
    borderRadius: SIZE / 2,
    borderWidth: 4,
    borderColor: 'rgba(255,255,255,0.92)',
    alignItems: 'center',
    justifyContent: 'center',
    boxShadow: '0px 6px 20px rgba(0,0,0,0.45), inset 0px 1px 0px rgba(255,255,255,0.35)',
  },
  core: { width: CORE, height: CORE, boxShadow: 'inset 0px -3px 6px rgba(0,0,0,0.18), inset 0px 2px 2px rgba(255,255,255,0.6)' },
  pulse: { position: 'absolute', width: SIZE, height: SIZE, borderRadius: SIZE / 2, borderWidth: 2, borderColor: 'rgba(255,255,255,0.9)' },
});
