import type { ReactNode } from 'react';
import { type GestureResponderEvent, Pressable, type PressableProps, type StyleProp, type ViewStyle } from 'react-native';
import Animated, { type SharedValue, useAnimatedStyle, useSharedValue, withSpring } from 'react-native-reanimated';

import { haptic, type HapticKind } from '@/lib/haptics';
import { pressScale, spring } from '@/lib/motion';

const APressable = Animated.createAnimatedComponent(Pressable);

/**
 * A pressable that behaves like a physical object: it compresses on touch (fast, firm spring)
 * and recovers with an elastic overshoot. Interruptible: rapid taps retarget the spring.
 * Optionally shifts a glass highlight (`light`) and fires a haptic.
 */
export function PressableScale({
  children,
  style,
  scaleTo = pressScale.button,
  haptic: hapticKind,
  light,
  onPressIn,
  onPressOut,
  ...rest
}: Omit<PressableProps, 'style' | 'children'> & {
  children?: ReactNode;
  style?: StyleProp<ViewStyle>;
  scaleTo?: number;
  haptic?: HapticKind;
  light?: SharedValue<number>;
}) {
  const s = useSharedValue(1);
  const anim = useAnimatedStyle(() => ({ transform: [{ scale: s.value }] }));
  return (
    <APressable
      {...rest}
      style={[style, anim]}
      onPressIn={(e: GestureResponderEvent) => {
        s.value = withSpring(scaleTo, spring.press);
        if (light) light.value = withSpring(0.6, spring.press);
        if (hapticKind) haptic(hapticKind);
        onPressIn?.(e);
      }}
      onPressOut={(e: GestureResponderEvent) => {
        s.value = withSpring(1, spring.release);
        if (light) light.value = withSpring(0, spring.release);
        onPressOut?.(e);
      }}>
      {children}
    </APressable>
  );
}
