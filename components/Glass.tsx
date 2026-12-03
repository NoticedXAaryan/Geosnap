import { BlurView } from 'expo-blur';
import { GlassView, isLiquidGlassAvailable } from 'expo-glass-effect';
import { LinearGradient } from 'expo-linear-gradient';
import type { ReactNode } from 'react';
import { StyleSheet, View, type ViewStyle } from 'react-native';
import Animated, { type SharedValue, useAnimatedStyle } from 'react-native-reanimated';

import { useTheme } from '@/context/ThemeContext';
import { BLUR_SUPPORTED, type GlassMaterial, glassInsetShadow, glassRecipe, type GlassTone } from '@/lib/glass';

const LIQUID = isLiquidGlassAvailable();

export type GlassProps = {
  children?: ReactNode;
  style?: ViewStyle | (ViewStyle | false | null | undefined)[];
  material?: GlassMaterial;
  /** Force a tone (camera chrome is always dark); defaults to the app theme. */
  tint?: GlassTone;
  /** Liquid Glass reacts to touch (iOS 26). */
  interactive?: boolean;
  /** Outer ambient shadow. Off for glass that sits flush inside another surface. */
  shadow?: boolean;
  /** -1…1: shifts the specular highlight sideways (press, drag, light following the finger). */
  light?: SharedValue<number>;
  /** @deprecated kept for older call sites; use `material`. */
  intensity?: number;
  testID?: string;
  pointerEvents?: 'auto' | 'none' | 'box-none' | 'box-only';
};

/**
 * The glass material. One component for every glass surface so the optics stay consistent.
 * Layers (fallback path), bottom to top: backdrop blur → tint → directional specular highlight →
 * edge illumination + chromatic rim (inset shadows) → content. Ambient shadow sits outside.
 */
export function Glass({ children, style, material = 'regular', tint, interactive, shadow = true, light, testID, pointerEvents }: GlassProps) {
  const { c } = useTheme();
  const tone: GlassTone = tint ?? (c.scheme === 'dark' ? 'dark' : 'light');
  const flat = (StyleSheet.flatten(style as ViewStyle) ?? {}) as ViewStyle;
  const r = glassRecipe(material, tone);
  const radius = flat.borderRadius;

  const lightStyle = useAnimatedStyle(() => ({
    transform: [{ translateX: (light?.value ?? 0) * 18 }],
    opacity: 1 - Math.abs(light?.value ?? 0) * 0.25,
  }));

  if (LIQUID) {
    return (
      <GlassView
        style={[{ overflow: 'hidden' }, flat]}
        glassEffectStyle={material === 'thin' ? 'clear' : 'regular'}
        colorScheme={tone}
        isInteractive={interactive}
        testID={testID}
        pointerEvents={pointerEvents}>
        {children}
      </GlassView>
    );
  }

  return (
    <View
      style={[flat, { overflow: 'hidden', borderWidth: StyleSheet.hairlineWidth, borderColor: r.border }, shadow ? { boxShadow: r.shadow } : null]}
      testID={testID}
      pointerEvents={pointerEvents}>
      {BLUR_SUPPORTED ? (
        <BlurView intensity={r.blur} tint={tone} style={StyleSheet.absoluteFill} experimentalBlurMethod="dimezisBlurView" />
      ) : null}
      <View style={[StyleSheet.absoluteFill, { backgroundColor: BLUR_SUPPORTED ? r.tint : r.solid }]} pointerEvents="none" />
      <Animated.View style={[StyleSheet.absoluteFill, lightStyle]} pointerEvents="none">
        <LinearGradient
          colors={[r.specular, 'transparent']}
          locations={[0, 0.55]}
          start={{ x: 0.1, y: 0 }}
          end={{ x: 0.75, y: 0.9 }}
          style={StyleSheet.absoluteFill}
        />
      </Animated.View>
      <View style={[StyleSheet.absoluteFill, { borderRadius: radius, boxShadow: glassInsetShadow(r) }]} pointerEvents="none" />
      {children}
    </View>
  );
}
