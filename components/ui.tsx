import { Image } from 'expo-image';
import type { ReactNode } from 'react';
import {
  ActivityIndicator,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  type TextInputProps,
  View,
  type ViewStyle,
} from 'react-native';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';

import { useStyles, useTheme } from '@/context/ThemeContext';
import { fonts, type Palette, radius, spacing, TOUCH } from '@/lib/theme';
import { Glass } from './Glass';
import { Icon, type IconName } from './Icon';
import { PressableScale } from './Pressable3D';
import { useEffect, useState } from 'react';
import Animated, { FadeIn, FadeInDown, LinearTransition, runOnJS, useAnimatedStyle, useSharedValue, withSpring, withTiming } from 'react-native-reanimated';
import { GestureDetector, usePanGesture } from 'react-native-gesture-handler';
import { pressScale, spring, timing } from '@/lib/motion';
import { haptic } from '@/lib/haptics';

const logoMark = require('../assets/images/logo-mark.png');

/* ---------- Brand ---------- */

export function LogoMark({ size = 28 }: { size?: number }) {
  return (
    <View
      style={{ width: size, height: size, borderRadius: size * 0.32, backgroundColor: '#6E1A28', alignItems: 'center', justifyContent: 'center' }}
      accessibilityElementsHidden>
      <Image source={logoMark} style={{ width: size * 0.62, height: size * 0.52 }} contentFit="contain" accessibilityLabel="GeoSnap logo" />
    </View>
  );
}

/* ---------- Glass ---------- */

export { Glass } from './Glass';

/* ---------- Screen ---------- */

export function Screen({
  children,
  title,
  subtitle,
  brand,
  right,
  testID,
  padded = true,
}: {
  children: ReactNode;
  title?: string;
  subtitle?: string;
  /** Show the logo mark next to the title (top-level screens). */
  brand?: boolean;
  right?: ReactNode;
  testID?: string;
  padded?: boolean;
}) {
  const s = useStyles(makeStyles);
  const { t } = useTheme();
  return (
    <SafeAreaView style={s.safe} edges={['top', 'left', 'right']} testID={testID}>
      {title ? (
        <View style={s.header}>
          <View style={s.headerTitle}>
            {brand ? <LogoMark size={32} /> : null}
            <View style={{ flexShrink: 1 }}>
              <Text style={t.display} accessibilityRole="header" numberOfLines={1}>
                {title}
              </Text>
              {subtitle ? <Text style={t.caption}>{subtitle}</Text> : null}
            </View>
          </View>
          <View style={s.headerRight}>{right}</View>
        </View>
      ) : null}
      <View style={[s.flex, padded && s.padded]}>{children}</View>
    </SafeAreaView>
  );
}

export function Loading({ label = 'Loading…' }: { label?: string }) {
  const { c, t } = useTheme();
  return (
    <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', gap: spacing.sm }}>
      <ActivityIndicator color={c.text} size="large" />
      <Text style={t.caption}>{label}</Text>
    </View>
  );
}

/* ---------- Buttons ---------- */

type ButtonVariant = 'filled' | 'tonal' | 'outlined' | 'text' | 'danger' | 'highlight';

/** Pill button. `arrow` adds the round arrow chip on the right (docs/ui-reference #01). */
export function Button({
  label,
  onPress,
  variant = 'filled',
  icon,
  arrow,
  loading,
  disabled,
  testID,
  style,
  compact,
}: {
  label: string;
  onPress?: () => void;
  variant?: ButtonVariant;
  icon?: IconName;
  arrow?: boolean;
  loading?: boolean;
  disabled?: boolean;
  testID?: string;
  style?: ViewStyle;
  compact?: boolean;
}) {
  const { c } = useTheme();
  const s = useStyles(makeStyles);
  const look: Record<ButtonVariant, { bg: string; fg: string; border?: string }> = {
    filled: { bg: c.primary, fg: c.onPrimary },
    tonal: { bg: c.primaryContainer, fg: c.onPrimaryContainer },
    outlined: { bg: 'transparent', fg: c.text, border: c.borderStrong },
    text: { bg: 'transparent', fg: c.text },
    danger: { bg: c.dangerContainer, fg: c.danger },
    highlight: { bg: c.highlight, fg: c.onHighlight },
  };
  const v = look[variant];
  return (
    <PressableScale
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled: !!(disabled || loading), busy: !!loading }}
      onPress={onPress}
      disabled={disabled || loading}
      testID={testID}
      haptic={variant === 'filled' || variant === 'highlight' ? 'light' : undefined}
      style={[
        s.button,
        compact && s.buttonCompact,
        arrow && s.buttonArrow,
        { backgroundColor: v.bg },
        v.border ? { borderWidth: 1, borderColor: v.border } : null,
        (disabled || loading) && s.disabled,
        style,
      ]}>
      {loading ? (
        <ActivityIndicator color={v.fg} />
      ) : (
        <>
          {icon ? <Icon name={icon} size={18} color={v.fg} /> : null}
          <Text style={[s.buttonText, compact && { fontSize: 14 }, { color: v.fg }, arrow && { flex: 1 }]} numberOfLines={1}>
            {label}
          </Text>
          {arrow ? (
            <View style={[s.arrowChip, { backgroundColor: v.fg }]}>
              <Icon name="arrow" size={18} color={v.bg === 'transparent' ? c.background : v.bg} />
            </View>
          ) : null}
        </>
      )}
    </PressableScale>
  );
}

export function IconButton({
  icon,
  label,
  onPress,
  testID,
  variant = 'standard',
  size = 44,
  disabled,
  color,
  active,
}: {
  icon: IconName;
  label: string;
  onPress?: () => void;
  testID?: string;
  /** standard: bare · tonal: filled circle · glass: blurred circle · camera: outline circle on black */
  variant?: 'standard' | 'tonal' | 'camera' | 'glass';
  size?: number;
  disabled?: boolean;
  color?: string;
  active?: boolean;
}) {
  const { c } = useTheme();
  const light = useSharedValue(0);
  const fg = color ?? (variant === 'camera' ? '#FFFFFF' : c.text);
  const inner = <Icon name={icon} size={Math.round(size * 0.46)} color={fg} filled={active} />;
  const base: ViewStyle = { width: size, height: size, borderRadius: size / 2, alignItems: 'center', justifyContent: 'center' };
  return (
    <PressableScale
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled, selected: active }}
      onPress={onPress}
      disabled={disabled}
      hitSlop={4}
      testID={testID}
      scaleTo={pressScale.icon}
      haptic="selection"
      light={light}
      style={[{ borderRadius: size / 2 }, disabled && { opacity: 0.4 }]}>
      {variant === 'glass' ? (
        <Glass style={base} material="thin" interactive light={light}>
          {inner}
        </Glass>
      ) : (
        <View
          style={[
            base,
            variant === 'tonal' && { backgroundColor: c.surfaceVariant },
            variant === 'camera' && { borderWidth: 1, borderColor: active ? c.highlight : 'rgba(255,255,255,0.28)', backgroundColor: 'rgba(0,0,0,0.25)' },
          ]}>
          {inner}
        </View>
      )}
    </PressableScale>
  );
}

/* ---------- Chips & segmented ---------- */

/** Pill chip; selected chips fill coral-free bone/ink with an optional count badge (docs/ui-reference #01). */
export function Chip({
  label,
  selected,
  onPress,
  icon,
  count,
  testID,
}: {
  label: string;
  selected?: boolean;
  onPress?: () => void;
  icon?: IconName;
  count?: number;
  testID?: string;
}) {
  const { c } = useTheme();
  const s = useStyles(makeStyles);
  return (
    <PressableScale
      accessibilityRole="button"
      accessibilityState={{ selected: !!selected }}
      accessibilityLabel={count != null ? `${label}, ${count}` : label}
      onPress={onPress}
      testID={testID}
      haptic="selection"
      style={[s.chip, selected && s.chipSelected]}>
      {icon ? <Icon name={icon} size={15} color={selected ? c.onPrimary : c.textMuted} /> : null}
      <Text style={[s.chipText, selected && s.chipTextSelected]}>{label}</Text>
      {count != null ? (
        <View style={[s.chipCount, selected && { backgroundColor: c.onPrimary }]}>
          <Text style={[s.chipCountText, selected && { color: c.primary }]}>{count}</Text>
        </View>
      ) : null}
    </PressableScale>
  );
}

export function Segmented<T extends string>({
  value,
  options,
  onChange,
  testIDPrefix,
}: {
  value: T;
  options: { value: T; label: string }[];
  onChange: (v: T) => void;
  testIDPrefix?: string;
}) {
  const s = useStyles(makeStyles);
  return (
    <View style={s.segmented} accessibilityRole="radiogroup">
      {options.map((o) => {
        const selected = o.value === value;
        return (
          <Pressable
            key={o.value}
            accessibilityRole="radio"
            accessibilityState={{ checked: selected }}
            aria-checked={selected}
            accessibilityLabel={o.label}
            onPress={() => onChange(o.value)}
            testID={testIDPrefix ? `${testIDPrefix}-${o.value}` : undefined}
            style={[s.segment, selected && s.segmentSelected]}>
            <Text style={[s.segmentText, selected && s.segmentTextSelected]} numberOfLines={1}>
              {o.label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

/* ---------- Cards & lists ---------- */

export function Card({ children, style, testID }: { children: ReactNode; style?: ViewStyle; testID?: string }) {
  const s = useStyles(makeStyles);
  return (
    <View style={[s.card, style]} testID={testID}>
      {children}
    </View>
  );
}

export function Section({
  title,
  children,
  footer,
  collapsible,
  defaultOpen = false,
  summary,
  icon,
  testID,
}: {
  title?: string;
  children: ReactNode;
  footer?: string;
  /** Tap the title to expand or collapse; shows `summary` while closed. */
  collapsible?: boolean;
  defaultOpen?: boolean;
  summary?: string;
  icon?: IconName;
  testID?: string;
}) {
  const s = useStyles(makeStyles);
  const { c, t } = useTheme();
  const [open, setOpen] = useState(!collapsible || defaultOpen);
  const turn = useSharedValue(open ? 1 : 0);
  const chevron = useAnimatedStyle(() => ({ transform: [{ rotate: `${turn.value * 90}deg` }] }));
  if (!collapsible) {
    return (
      <View style={s.section}>
        {title ? <Text style={[t.heading, s.sectionTitle]}>{title}</Text> : null}
        <View style={s.sectionBody}>{children}</View>
        {footer ? <Text style={[t.caption, s.sectionFooter]}>{footer}</Text> : null}
      </View>
    );
  }
  const toggle = () => {
    haptic('selection');
    turn.value = withSpring(open ? 0 : 1, spring.snappy);
    setOpen((v) => !v);
  };
  return (
    <Animated.View layout={LinearTransition.springify().damping(22).stiffness(240)} style={s.sectionCollapsible} testID={testID}>
      <Pressable
        onPress={toggle}
        accessibilityRole="button"
        accessibilityState={{ expanded: open }}
        accessibilityLabel={`${title}${summary && !open ? `, ${summary}` : ''}`}
        style={({ pressed }) => [s.sectionHeadRow, pressed && { backgroundColor: c.surfacePressed }]}
        testID={testID ? `${testID}-toggle` : undefined}>
        {icon ? (
          <View style={s.rowIcon}>
            <Icon name={icon} size={19} color={c.text} />
          </View>
        ) : null}
        <View style={{ flex: 1 }}>
          <Text style={t.label}>{title}</Text>
          {summary && !open ? (
            <Text style={t.caption} numberOfLines={1}>
              {summary}
            </Text>
          ) : null}
        </View>
        <Animated.View style={chevron}>
          <Icon name="chevronRight" size={18} color={c.textMuted} />
        </Animated.View>
      </Pressable>
      {open ? (
        <Animated.View entering={FadeIn.duration(200)} style={s.sectionInner}>
          {children}
          {footer ? <Text style={[t.caption, { padding: spacing.lg, paddingTop: spacing.sm }]}>{footer}</Text> : null}
        </Animated.View>
      ) : null}
    </Animated.View>
  );
}

export function Row({
  label,
  value,
  icon,
  onPress,
  right,
  testID,
  danger,
  last,
}: {
  label: string;
  value?: string;
  icon?: IconName;
  onPress?: () => void;
  right?: ReactNode;
  testID?: string;
  danger?: boolean;
  last?: boolean;
}) {
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);
  const content = (
    <>
      {icon ? (
        <View style={s.rowIcon}>
          <Icon name={icon} size={19} color={danger ? c.danger : c.text} />
        </View>
      ) : null}
      <View style={s.flex}>
        <Text style={[t.label, danger && { color: c.danger }]}>{label}</Text>
        {value ? (
          <Text style={t.caption} numberOfLines={3}>
            {value}
          </Text>
        ) : null}
      </View>
      {right ?? (onPress ? <Icon name="chevronRight" size={18} color={c.textFaint} /> : null)}
    </>
  );
  const style = [s.row, last && { borderBottomWidth: 0 }];
  if (!onPress) {
    return (
      <View style={style} testID={testID}>
        {content}
      </View>
    );
  }
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={value ? `${label}, ${value}` : label}
      onPress={onPress}
      testID={testID}
      style={({ pressed }) => [...style, pressed && { backgroundColor: c.surfacePressed }]}>
      {content}
    </Pressable>
  );
}

/** Label + switch. The Switch alone carries the role so there is no nested control. */
export function ToggleRow({
  label,
  value,
  onChange,
  description,
  testID,
  icon,
  last,
}: {
  label: string;
  value: boolean;
  onChange: (v: boolean) => void;
  description?: string;
  testID?: string;
  icon?: IconName;
  last?: boolean;
}) {
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);
  return (
    <Pressable style={[s.row, last && { borderBottomWidth: 0 }]} onPress={() => onChange(!value)} accessible={false} focusable={false}>
      {icon ? (
        <View style={s.rowIcon}>
          <Icon name={icon} size={19} color={c.text} />
        </View>
      ) : null}
      <View style={s.flex}>
        <Text style={t.label}>{label}</Text>
        {description ? <Text style={t.caption}>{description}</Text> : null}
      </View>
      <Switch
        value={value}
        onValueChange={onChange}
        testID={testID}
        accessibilityLabel={label}
        aria-label={label}
        trackColor={{ false: c.borderStrong, true: c.highlight }}
        thumbColor="#FFFFFF"
        {...({ activeThumbColor: '#FFFFFF', activeTrackColor: c.highlight } as object)}
      />
    </Pressable>
  );
}

/* ---------- Inputs ---------- */

export function TextField({ label, style, ...props }: TextInputProps & { label?: string }) {
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);
  return (
    <View style={{ gap: spacing.xs }}>
      {label ? <Text style={t.overline}>{label}</Text> : null}
      <TextInput
        placeholderTextColor={c.textFaint}
        accessibilityLabel={label}
        selectionColor={c.highlight}
        {...props}
        style={[s.input, props.multiline && s.inputMultiline, style]}
      />
    </View>
  );
}

/* ---------- Bottom sheet ---------- */

export function Sheet({
  visible,
  onClose,
  title,
  children,
  testID,
}: {
  visible: boolean;
  onClose: () => void;
  title: string;
  children: ReactNode;
  testID?: string;
}) {
  const insets = useSafeAreaInsets();
  const { t } = useTheme();
  const s = useStyles(makeStyles);
  const [mounted, setMounted] = useState(visible);
  const y = useSharedValue(800);
  const fade = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      setMounted(true);
      y.value = 800;
      y.value = withSpring(0, spring.sheet);
      fade.value = withTiming(1, timing.component);
    } else if (mounted) {
      fade.value = withTiming(0, timing.exit);
      y.value = withTiming(800, timing.screen, (done) => {
        if (done) runOnJS(setMounted)(false);
      });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [visible]);

  const pan = usePanGesture({
    activeOffsetY: [-12, 12],
    onUpdate: (e) => {
      'worklet';
      y.value = Math.max(-24, e.translationY * (e.translationY < 0 ? 0.25 : 1));
    },
    onDeactivate: (e) => {
      'worklet';
      if (e.translationY > 120 || e.velocityY > 900) {
        runOnJS(haptic)('light');
        runOnJS(onClose)();
      } else {
        y.value = withSpring(0, spring.sheet);
      }
    },
  });

  const sheetStyle = useAnimatedStyle(() => ({ transform: [{ translateY: y.value }] }));
  const backdropStyle = useAnimatedStyle(() => ({ opacity: fade.value }));

  if (!mounted) return null;
  return (
    <Modal visible transparent animationType="none" onRequestClose={onClose} statusBarTranslucent>
      <View style={s.sheetRoot}>
        <Animated.View style={[StyleSheet.absoluteFill, s.sheetBackdrop, backdropStyle]}>
          <Pressable style={StyleSheet.absoluteFill} onPress={onClose} accessibilityRole="button" accessibilityLabel="Close" />
        </Animated.View>
        <Animated.View style={[s.sheetWrap, sheetStyle]}>
          <Glass style={[s.sheet, { paddingBottom: insets.bottom + spacing.lg }]} material="thick" testID={testID}>
            <GestureDetector gesture={pan}>
              <View>
                <View style={s.grabber} />
                <View style={s.sheetHeader}>
                  <Text style={t.title} accessibilityRole="header">
                    {title}
                  </Text>
                  <IconButton icon="close" label="Close" variant="tonal" size={40} onPress={onClose} />
                </View>
              </View>
            </GestureDetector>
            <ScrollView
              style={{ flexShrink: 1 }}
              keyboardShouldPersistTaps="handled"
              showsVerticalScrollIndicator
              persistentScrollbar
              contentContainerStyle={{ gap: spacing.md, paddingBottom: spacing.lg }}>
              {children}
            </ScrollView>
          </Glass>
        </Animated.View>
      </View>
    </Modal>
  );
}

/* ---------- Banners & empty ---------- */

export function Banner({ tone = 'warning', text, testID }: { tone?: 'warning' | 'danger' | 'info'; text: string; testID?: string }) {
  const { c, t } = useTheme();
  const color = tone === 'danger' ? c.danger : tone === 'info' ? c.text : c.warning;
  const bg = tone === 'danger' ? c.dangerContainer : c.surfaceVariant;
  return (
    <Animated.View
      entering={FadeIn.duration(220)}
      style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm, borderRadius: radius.lg, backgroundColor: bg, padding: spacing.md }}
      testID={testID}
      accessibilityRole="alert">
      <Icon name="info" size={18} color={color} />
      <Text style={[t.caption, { color: c.text, flex: 1 }]}>{text}</Text>
    </Animated.View>
  );
}

export function EmptyState({
  image,
  title,
  body,
  action,
  testID,
}: {
  image?: ReactNode;
  title: string;
  body: string;
  action?: ReactNode;
  testID?: string;
}) {
  const { t } = useTheme();
  return (
    <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', gap: spacing.md, padding: spacing.xl }} testID={testID}>
      <Animated.View entering={FadeInDown.springify().damping(20).stiffness(180)}>{image}</Animated.View>
      <Animated.Text entering={FadeInDown.delay(70).springify().damping(20).stiffness(180)} style={[t.display, { textAlign: 'center' }]}>
        {title}
      </Animated.Text>
      <Animated.Text entering={FadeInDown.delay(130).springify().damping(20).stiffness(180)} style={[t.body, { textAlign: 'center', maxWidth: 300, color: t.caption.color }]}>
        {body}
      </Animated.Text>
      {action ? (
        <Animated.View entering={FadeInDown.delay(190).springify().damping(20).stiffness(180)} style={{ marginTop: spacing.sm }}>
          {action}
        </Animated.View>
      ) : null}
    </View>
  );
}

/* ---------- Styles ---------- */

const makeStyles = (c: Palette) => ({
  safe: { flex: 1, backgroundColor: c.background },
  flex: { flex: 1 },
  padded: { paddingHorizontal: spacing.lg },
  header: {
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    justifyContent: 'space-between' as const,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.md,
    paddingBottom: spacing.md,
    minHeight: 64,
    gap: spacing.md,
  },
  headerTitle: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.md, flexShrink: 1 },
  headerRight: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.sm },
  pressed: { opacity: 0.8 },
  disabled: { opacity: 0.4 },
  button: {
    minHeight: 52,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.xl,
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    justifyContent: 'center' as const,
    gap: spacing.sm,
  },
  buttonCompact: { minHeight: 40, paddingHorizontal: spacing.lg },
  buttonArrow: { paddingLeft: spacing.xl, paddingRight: 6, minWidth: 150 },
  buttonText: { fontFamily: fonts.label, fontSize: 16 },
  arrowChip: { width: 40, height: 40, borderRadius: 20, alignItems: 'center' as const, justifyContent: 'center' as const },
  chip: {
    minHeight: 40,
    paddingHorizontal: spacing.lg,
    borderRadius: radius.pill,
    backgroundColor: c.surface,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: c.border,
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: 8,
  },
  chipSelected: { backgroundColor: c.primary, borderColor: c.primary },
  chipText: { fontFamily: fonts.label, fontSize: 14, color: c.textMuted },
  chipTextSelected: { color: c.onPrimary },
  chipCount: { minWidth: 22, height: 22, borderRadius: 11, paddingHorizontal: 6, backgroundColor: c.surfaceVariant, alignItems: 'center' as const, justifyContent: 'center' as const },
  chipCountText: { fontFamily: fonts.label, fontSize: 11, color: c.textMuted },
  segmented: { flexDirection: 'row' as const, borderRadius: radius.pill, backgroundColor: c.surfaceVariant, padding: 4, gap: 4 },
  segment: { flex: 1, minHeight: 40, borderRadius: radius.pill, alignItems: 'center' as const, justifyContent: 'center' as const, paddingHorizontal: spacing.sm },
  segmentSelected: { backgroundColor: c.primary },
  segmentText: { fontFamily: fonts.label, fontSize: 13, color: c.textMuted },
  segmentTextSelected: { color: c.onPrimary },
  card: { backgroundColor: c.surface, borderRadius: radius.xl, padding: spacing.lg, borderWidth: StyleSheet.hairlineWidth, borderColor: c.border },
  section: { marginBottom: spacing.xl },
  sectionTitle: { marginBottom: spacing.sm, marginLeft: spacing.xs },
  sectionBody: { backgroundColor: c.surface, borderRadius: radius.xl, overflow: 'hidden' as const, borderWidth: StyleSheet.hairlineWidth, borderColor: c.border },
  sectionFooter: { marginTop: spacing.sm, marginHorizontal: spacing.xs },
  sectionCollapsible: { marginBottom: spacing.md, backgroundColor: c.surface, borderRadius: radius.xl, overflow: 'hidden' as const, borderWidth: StyleSheet.hairlineWidth, borderColor: c.border },
  sectionHeadRow: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.md, paddingHorizontal: spacing.lg, minHeight: 64, paddingVertical: spacing.md },
  sectionInner: { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: c.border },
  row: {
    minHeight: 60,
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: spacing.md,
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: c.border,
  },
  rowIcon: { width: 38, height: 38, borderRadius: 19, backgroundColor: c.surfaceVariant, alignItems: 'center' as const, justifyContent: 'center' as const },
  input: {
    minHeight: 52,
    borderRadius: radius.lg,
    backgroundColor: c.surfaceVariant,
    color: c.text,
    paddingHorizontal: spacing.lg,
    fontFamily: fonts.body,
    fontSize: 15,
    ...(Platform.OS === 'web' ? { outlineColor: c.highlight } : {}),
  },
  inputMultiline: { minHeight: 96, paddingTop: spacing.md, textAlignVertical: 'top' as const },
  sheetRoot: { flex: 1, justifyContent: 'flex-end' as const },
  sheetBackdrop: { backgroundColor: c.scrim },
  sheetWrap: { maxHeight: '90%' as const },
  sheet: {
    borderTopLeftRadius: radius.xl,
    borderTopRightRadius: radius.xl,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    maxHeight: '100%' as const,
  },
  grabber: { alignSelf: 'center' as const, width: 40, height: 5, borderRadius: 3, backgroundColor: c.borderStrong, marginVertical: spacing.sm },
  sheetHeader: { flexDirection: 'row' as const, alignItems: 'center' as const, justifyContent: 'space-between' as const, marginBottom: spacing.md },
});
