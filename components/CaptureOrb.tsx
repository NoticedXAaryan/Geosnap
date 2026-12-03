import { LinearGradient } from 'expo-linear-gradient';
import { useEffect } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import Animated, {
  Easing,
  type SharedValue,
  useAnimatedStyle,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

import { duration, pressScale, spring, timing } from '@/lib/motion';
import { haptic } from '@/lib/haptics';
import { SURVEY_YELLOW } from '@/lib/theme';
import { Glass } from './Glass';
import { Icon } from './Icon';

export type OrbState = 'idle' | 'opening';

const CORE_TOP = '#FFDC7A';
const CORE_BOTTOM = '#E9AE2C';

/**
 * The camera button: a sculpted glass ring around a lit lens.
 * - Press: compresses firmly; release recovers with an elastic overshoot. Interruptible.
 * - Open: the lens swells while the parent grows the transition disc from this point.
 */
export function CaptureOrb({
  size = 72,
  state,
  active,
  onPress,
  onPressIn,
  testID = 'open-camera',
}: {
  size?: number;
  state: OrbState;
  /** False while the screen is hidden: ambient motion stops. */
  active: boolean;
  onPress: () => void;
  onPressIn?: () => void;
  testID?: string;
}) {
  const scale = useSharedValue(1);
  const core = useSharedValue(1);
  const light = useSharedValue(0);
  const coreSize = size * 0.74;

  useEffect(() => {
    if (state === 'opening') {
      core.value = withTiming(1.12, timing.component);
    } else {
      core.value = withSpring(1, spring.gentle);
    }
  }, [state, core]);

  const bodyStyle = useAnimatedStyle(() => ({ transform: [{ scale: scale.value }] }));
  const coreStyle = useAnimatedStyle(() => ({ transform: [{ scale: core.value }] }));

  return (
    <Pressable
      onPressIn={() => {
        scale.value = withSpring(pressScale.orb, spring.press);
        light.value = withSpring(0.8, spring.press);
        haptic('medium');
        onPressIn?.();
      }}
      onPressOut={() => {
        scale.value = withSpring(1, spring.release);
        light.value = withSpring(0, spring.release);
      }}
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel="Open camera"
      accessibilityState={{ busy: state === 'opening' }}
      hitSlop={6}
      testID={testID}>
      <Animated.View style={[{ width: size, height: size }, bodyStyle]}>
        <Glass style={{ width: size, height: size, borderRadius: size / 2, alignItems: 'center', justifyContent: 'center' }} material="thick" interactive light={light}>
          <Animated.View style={[styles.core, { width: coreSize, height: coreSize, borderRadius: coreSize / 2 }, coreStyle]}>
            <LinearGradient colors={[CORE_TOP, CORE_BOTTOM]} start={{ x: 0.3, y: 0 }} end={{ x: 0.7, y: 1 }} style={StyleSheet.absoluteFill} />
            <View pointerEvents="none" style={[StyleSheet.absoluteFill, styles.coreEdge, { borderRadius: coreSize / 2 }]} />
            <Icon name="camera" filled size={size * 0.36} color="#1A1406" />
          </Animated.View>
        </Glass>
      </Animated.View>
    </Pressable>
  );
}

/** Ring of light that travels outward through the surrounding glass when the orb is pressed. */
export function OrbRipple({ trigger, size, x, y }: { trigger: SharedValue<number>; size: number; x: number; y: number }) {
  const style = useAnimatedStyle(() => ({
    opacity: trigger.value === 0 ? 0 : 0.42 * (1 - trigger.value),
    transform: [{ scale: 0.6 + trigger.value * 2.6 }],
  }));
  return <Animated.View pointerEvents="none" style={[styles.ripple, { width: size, height: size, borderRadius: size / 2, left: x - size / 2, top: y - size / 2 }, style]} />;
}

export function fireRipple(trigger: SharedValue<number>): void {
  'worklet';
  trigger.value = 0.001;
  trigger.value = withTiming(1, { duration: duration.organic, easing: Easing.out(Easing.cubic) }, () => {
    trigger.value = 0;
  });
}

const styles = StyleSheet.create({
  core: { overflow: 'hidden', alignItems: 'center', justifyContent: 'center', backgroundColor: SURVEY_YELLOW },
  coreEdge: { boxShadow: 'inset 0px 2px 2px rgba(255,255,255,0.55), inset 0px -3px 6px rgba(120,70,0,0.35)' },
  ripple: { position: 'absolute', borderWidth: 1.5, borderColor: 'rgba(245,196,81,0.9)', backgroundColor: 'rgba(245,196,81,0.10)' },
});
