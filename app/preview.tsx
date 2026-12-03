import { useLocalSearchParams, useRouter } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo, useRef, useState } from 'react';
import {
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { captureRef } from 'react-native-view-shot';

import { CategoryPicker, PlaceEditorSheet } from '@/components/CaptureEditors';
import { Icon } from '@/components/Icon';
import { StampedPhoto, type StampedPhotoRef } from '@/components/StampedPhoto';
import { Banner, Button, EmptyState, TextField } from '@/components/ui';
import { VideoPlayer } from '@/components/VideoPlayer';
import { useCaptures } from '@/context/CapturesContext';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useStyles, useTheme } from '@/context/ThemeContext';
import { dropDraft, getDraft } from '@/lib/drafts';
import { persistFile, saveToGeoSnapAlbum } from '@/lib/media';
import { describeFix, describePlace } from '@/lib/place';
import { buildStamp } from '@/lib/stamp';
import { fonts, type Palette, radius, spacing } from '@/lib/theme';
import type { Capture, Category, PlaceOverride, ResolvedPlace } from '@/lib/types';

export default function PreviewScreen() {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: W, height: H } = useWindowDimensions();
  const params = useLocalSearchParams<{ draft?: string }>();
  const draft = getDraft(typeof params.draft === 'string' ? params.draft : undefined);
  const { preferences } = usePreferences();
  const { add } = useCaptures();
  const { resolvePlace } = useAppLocation();
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);

  const [place, setPlace] = useState<ResolvedPlace | null>(draft?.snapshot.place ?? null);
  const [lookingUp, setLookingUp] = useState(false);
  const [override, setOverride] = useState<PlaceOverride | null>(null);
  const [note, setNote] = useState('');
  const [category, setCategory] = useState<Category | null>(null);
  const [editingPlace, setEditingPlace] = useState(false);
  const [imageReady, setImageReady] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const stampRef = useRef<StampedPhotoRef>(null);

  const fix = draft?.snapshot.fix ?? null;

  const lookup = async () => {
    if (!fix) return;
    setLookingUp(true);
    try {
      // Resolve the *frozen* coordinates — never the live position.
      const resolved = await resolvePlace(fix);
      if (resolved) setPlace(resolved);
    } finally {
      setLookingUp(false);
    }
  };

  useEffect(() => {
    if (fix && !place) void lookup();
    // Only once per draft.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [draft?.id]);

  const fields = useMemo(
    () => ({
      fix,
      fixStatus: draft?.snapshot.fixStatus ?? 'none',
      fixAgeMs: draft?.snapshot.fixAgeMs ?? null,
      place,
      override,
      capturedAt: draft?.snapshot.capturedAt ?? new Date().toISOString(),
      tzOffsetMinutes: draft?.snapshot.tzOffsetMinutes ?? 0,
    }),
    [draft, fix, place, override],
  );

  const stamp = useMemo(
    () =>
      buildStamp(fields, {
        style: preferences.overlayStyle,
        units: preferences.units,
        showCoordinates: preferences.stampShowCoordinates,
        showTime: preferences.stampShowTime, coordFormat: preferences.coordFormat, timeFormat: preferences.timeFormat, stampSize: preferences.stampSize,
      }),
    [fields, preferences],
  );

  if (!draft) {
    return (
      <View style={[s.root, { paddingTop: insets.top, backgroundColor: c.background }]}>
        <EmptyState
          title="Nothing to review"
          body="This capture is no longer available. Take a new one from the camera."
          action={<Button label="Back to camera" onPress={() => router.back()} />}
        />
      </View>
    );
  }

  const placeInfo = describePlace(fields);
  const aspect = draft.width && draft.height ? draft.width / draft.height : 3 / 4;

  const discard = () => {
    dropDraft(draft.id);
    router.back();
  };

  const save = async () => {
    setSaving(true);
    setError(null);
    const warnings: string[] = [];
    try {
      const uri = await persistFile(draft.tempUri, draft.id, draft.kind === 'photo' ? 'jpg' : 'mp4');

      let stampedUri: string | null = null;
      if (draft.kind === 'photo' && stampRef.current) {
        try {
          const tmp = await captureRef(stampRef, { format: 'jpg', quality: 0.95, result: 'tmpfile' });
          stampedUri = await persistFile(tmp, `${draft.id}_stamped`, 'jpg');
        } catch {
          warnings.push('Could not render the stamped copy; the original was saved.');
        }
      }

      let albumAssetId: string | null = null;
      const mode = preferences.librarySave;
      if (mode !== 'off' && Platform.OS !== 'web') {
        const target = mode === 'stamped' ? stampedUri ?? uri : uri;
        try {
          albumAssetId = await saveToGeoSnapAlbum(target);
        } catch (e) {
          warnings.push(`${e instanceof Error ? e.message : 'Photo library save failed.'} Saved in GeoSnap only.`);
        }
      }

      const capture: Capture = {
        schema: 2,
        id: draft.id,
        kind: draft.kind,
        uri,
        stampedUri,
        width: draft.width,
        height: draft.height,
        durationMs: draft.durationMs,
        capturedAt: draft.snapshot.capturedAt,
        tzOffsetMinutes: draft.snapshot.tzOffsetMinutes,
        fix: draft.snapshot.fix,
        fixStatus: draft.snapshot.fixStatus,
        fixAgeMs: draft.snapshot.fixAgeMs,
        place,
        override,
        note: note.trim(),
        category,
        albumAssetId,
      };
      await add(capture);
      dropDraft(draft.id);

      if (warnings.length) {
        setError(warnings.join(' '));
        setTimeout(() => router.back(), 2200);
      } else {
        router.back();
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save this capture.');
      setSaving(false);
    }
  };

  const mediaMaxH = H * 0.52;

  return (
    <KeyboardAvoidingView style={s.root} behavior={Platform.OS === 'ios' ? 'padding' : undefined} testID="preview-screen">
      <StatusBar style="light" />
      {/* Media on black, like a camera review */}
      <View style={[s.mediaArea, { paddingTop: insets.top + 52 }]}>
        <Pressable
          onPress={discard}
          style={[s.close, { top: insets.top + 6 }]}
          accessibilityRole="button"
          accessibilityLabel="Discard and retake"
          testID="preview-retake">
          <Icon name="close" size={22} color="#FFFFFF" />
        </Pressable>
        {draft.kind === 'photo' ? (
          <StampedPhoto
            ref={stampRef}
            uri={draft.tempUri}
            aspectRatio={aspect}
            boxWidth={W}
            maxHeight={mediaMaxH}
            stamp={stamp}
            styleName={preferences.overlayStyle}
            showMap={preferences.onlineLookup}
            position={preferences.overlayPosition}
            onLoad={() => setImageReady(true)}
          />
        ) : (
          <VideoPlayer uri={draft.tempUri} style={{ width: W, height: mediaMaxH, aspectRatio: undefined }} />
        )}
      </View>

      {/* Details panel */}
      <View style={s.panel}>
        <ScrollView contentContainerStyle={s.panelContent} keyboardShouldPersistTaps="handled">
          {draft.kind === 'video' ? (
            <Text style={t.caption}>The stamp isn’t burned into videos. Place and time are saved with the capture.</Text>
          ) : null}
          {error ? <Banner tone="warning" text={error} testID="preview-warning" /> : null}

          <Pressable
            style={({ pressed }) => [s.placeCard, pressed && { backgroundColor: c.surfacePressed }]}
            onPress={() => setEditingPlace(true)}
            accessibilityRole="button"
            accessibilityLabel={`Place: ${placeInfo.primary}. Tap to change.`}
            testID="preview-place">
            <View style={s.placeIcon}>
              <Icon
                name={placeInfo.kind === 'hidden' ? 'eyeOff' : placeInfo.kind === 'none' ? 'pinOff' : 'pin'}
                color={c.onPrimaryContainer}
              />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={t.label} numberOfLines={2}>
                {lookingUp && !place && fix ? 'Finding place…' : placeInfo.primary}
              </Text>
              <Text style={t.caption} numberOfLines={2}>
                {placeInfo.kind === 'edited' ? 'Edited · ' : ''}
                {describeFix(fields, preferences.units)}
              </Text>
            </View>
            <Text style={s.editLink}>Edit</Text>
          </Pressable>

          <TextField
            value={note}
            onChangeText={setNote}
            placeholder="Add a note (optional)"
            multiline
            maxLength={500}
            testID="preview-note"
          />
          <CategoryPicker value={category} onChange={setCategory} />
        </ScrollView>

        <View style={[s.footer, { paddingBottom: insets.bottom + spacing.md }]}>
          <Button label="Retake" variant="text" onPress={discard} disabled={saving} />
          <Button
            label="Save"
            icon="check"
            onPress={save}
            loading={saving}
            disabled={draft.kind === 'photo' && !imageReady && Platform.OS !== 'web'}
            testID="preview-save"
            style={{ flex: 1 }}
          />
        </View>
      </View>

      <PlaceEditorSheet
        visible={editingPlace}
        onClose={() => setEditingPlace(false)}
        capture={fields}
        units={preferences.units}
        onApply={setOverride}
        onLookup={lookup}
        lookingUp={lookingUp}
      />
    </KeyboardAvoidingView>
  );
}

const makeStyles = (c: Palette) => ({
  root: { flex: 1, backgroundColor: '#000' },
  mediaArea: { backgroundColor: '#000', alignItems: 'center' as const, paddingBottom: spacing.lg },
  close: {
    position: 'absolute' as const,
    left: spacing.md,
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center' as const,
    justifyContent: 'center' as const,
    backgroundColor: 'rgba(255,255,255,0.14)',
    zIndex: 2,
  },
  panel: {
    flex: 1,
    backgroundColor: c.background,
    borderTopLeftRadius: radius.xl,
    borderTopRightRadius: radius.xl,
    marginTop: -radius.xl,
  },
  panelContent: { padding: spacing.lg, gap: spacing.md },
  placeCard: {
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: c.surface,
    minHeight: 64,
  },
  placeIcon: {
    width: 40,
    height: 40,
    borderRadius: 20,
    backgroundColor: c.primaryContainer,
    alignItems: 'center' as const,
    justifyContent: 'center' as const,
  },
  editLink: { fontFamily: fonts.label, fontSize: 14, color: c.primary, paddingHorizontal: spacing.xs },
  footer: {
    flexDirection: 'row' as const,
    gap: spacing.sm,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    borderTopWidth: 1,
    borderTopColor: c.border,
  },
});
