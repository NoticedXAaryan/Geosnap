import { useEffect, useState } from 'react';
import { Pressable, Text, View } from 'react-native';

import { CATEGORY_LABELS } from '@/lib/captures';
import { formatAccuracy, formatLatLng } from '@/lib/geo';
import { describePlace } from '@/lib/place';
import { useStyles, useTheme } from '@/context/ThemeContext';
import { type Palette, radius, spacing } from '@/lib/theme';
import { CATEGORIES, type Capture, type Category, type DistanceUnit, type PlaceOverride } from '@/lib/types';
import { Icon, type IconName } from './Icon';
import { Button, Chip, Sheet, TextField } from './ui';

type PlaceFields = Pick<Capture, 'fix' | 'fixStatus' | 'place' | 'override'>;

/**
 * Place picker: suggested lookup, custom name, coordinates only, or hidden.
 * The measured fix and the provider result are never modified — only the override.
 */
export function PlaceEditorSheet({
  visible,
  onClose,
  capture,
  units,
  onApply,
  onLookup,
  lookingUp,
}: {
  visible: boolean;
  onClose: () => void;
  capture: PlaceFields;
  units: DistanceUnit;
  onApply: (override: PlaceOverride | null) => void;
  onLookup?: () => void;
  lookingUp?: boolean;
}) {
  const { t: type } = useTheme();
  const styles = useStyles(makeStyles);
  const [name, setName] = useState('');
  useEffect(() => {
    if (visible) setName(capture.override?.kind === 'custom' ? capture.override.label : capture.place?.label ?? '');
  }, [visible, capture.override, capture.place]);

  const current = describePlace(capture).kind;
  const now = () => new Date().toISOString();
  const apply = (o: PlaceOverride | null) => {
    onApply(o);
    onClose();
  };
  const acc = formatAccuracy(capture.fix?.accuracy, units);

  return (
    <Sheet visible={visible} onClose={onClose} title="Place" testID="place-editor">
      {capture.fix ? (
        <Text style={type.meta}>
          Measured: {formatLatLng(capture.fix)}
          {acc ? `  ${acc}` : ''}
          {capture.fixStatus === 'stale' ? '  (stale fix)' : ''}
        </Text>
      ) : (
        <Text style={type.caption}>No GPS fix was recorded for this capture. You can still name the place.</Text>
      )}

      {capture.place ? (
        <Option
          icon="pin"
          title={capture.place.label}
          subtitle={`Suggested · ${capture.place.address}`}
          selected={current === 'matched' || current === 'near'}
          onPress={() => apply(null)}
          testID="place-option-suggested"
        />
      ) : capture.fix && onLookup ? (
        <Button
          label={lookingUp ? 'Looking up…' : 'Look up address'}
          icon="refresh"
          variant="tonal"
          loading={lookingUp}
          onPress={onLookup}
          testID="place-lookup"
        />
      ) : null}

      {capture.fix ? (
        <Option
          icon="globe"
          title="Coordinates only"
          subtitle={formatLatLng(capture.fix)}
          selected={current === 'coordinates'}
          onPress={() => apply({ kind: 'coordinates', editedAt: now() })}
          testID="place-option-coordinates"
        />
      ) : null}

      <Option
        icon="eyeOff"
        title="Hide location"
        subtitle="Not shown on the stamp, map, or exports"
        selected={current === 'hidden'}
        onPress={() => apply({ kind: 'hidden', editedAt: now() })}
        testID="place-option-hidden"
      />

      <View style={styles.custom}>
        <TextField
          label="Name this place"
          value={name}
          onChangeText={setName}
          placeholder="e.g. Site B, north gate"
          maxLength={80}
          returnKeyType="done"
          testID="place-custom-input"
        />
        <Button
          label="Use this name"
          icon="check"
          disabled={!name.trim()}
          onPress={() => apply({ kind: 'custom', label: name.trim(), editedAt: now() })}
          testID="place-custom-save"
        />
      </View>
    </Sheet>
  );
}

function Option({
  icon,
  title,
  subtitle,
  selected,
  onPress,
  testID,
}: {
  icon: IconName;
  title: string;
  subtitle: string;
  selected: boolean;
  onPress: () => void;
  testID?: string;
}) {
  const { c: colors, t: type } = useTheme();
  const styles = useStyles(makeStyles);
  return (
    <Pressable
      accessibilityRole="radio"
      accessibilityState={{ checked: selected }}
      aria-checked={selected}
      accessibilityLabel={`${title}. ${subtitle}`}
      onPress={onPress}
      testID={testID}
      style={({ pressed }) => [styles.option, selected && styles.optionSelected, pressed && { opacity: 0.8 }]}>
      <Icon name={icon} size={20} color={selected ? colors.primary : colors.textMuted} />
      <View style={{ flex: 1 }}>
        <Text style={type.label} numberOfLines={2}>
          {title}
        </Text>
        <Text style={type.caption} numberOfLines={2}>
          {subtitle}
        </Text>
      </View>
      {selected ? <Icon name="checkCircle" size={20} color={colors.primary} /> : null}
    </Pressable>
  );
}

export function CategoryPicker({
  value,
  onChange,
}: {
  value: Category | null;
  onChange: (c: Category | null) => void;
}) {
  const styles = useStyles(makeStyles);
  return (
    <View style={styles.chips}>
      {CATEGORIES.map((c) => (
        <Chip
          key={c}
          label={CATEGORY_LABELS[c]}
          selected={value === c}
          onPress={() => onChange(value === c ? null : c)}
          testID={`category-${c}`}
        />
      ))}
    </View>
  );
}

const makeStyles = (c: Palette) => ({
  option: {
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: spacing.md,
    padding: spacing.lg,
    borderRadius: radius.lg,
    borderWidth: 1.5,
    borderColor: c.surface,
    backgroundColor: c.surface,
    minHeight: 60,
  },
  optionSelected: { borderColor: c.primary, backgroundColor: c.primaryContainer },
  custom: { gap: spacing.sm, marginTop: spacing.sm },
  chips: { flexDirection: 'row' as const, flexWrap: 'wrap' as const, gap: spacing.sm },
});
