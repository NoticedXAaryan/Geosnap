import { Image } from 'expo-image';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo, useRef, useState } from 'react';
import {
  Alert,
  FlatList,
  Linking,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
  type ListViewToken,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Animated, { FadeIn, FadeInDown, FadeOut, FadeOutDown } from 'react-native-reanimated';
import { captureRef } from 'react-native-view-shot';

import { CategoryPicker, PlaceEditorSheet } from '@/components/CaptureEditors';
import { Icon, type IconName } from '@/components/Icon';
import { StampedPhoto, type StampedPhotoRef } from '@/components/StampedPhoto';
import { LocationMap } from '@/components/LocationMap';
import { Banner, Button, EmptyState, Glass, Row, Section, Sheet, TextField } from '@/components/ui';
import { VideoPlayer } from '@/components/VideoPlayer';
import { useCaptures } from '@/context/CapturesContext';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useTheme } from '@/context/ThemeContext';
import { formatLatLng, mapsUrl } from '@/lib/geo';
import { deleteOwnedFiles, fileExists, persistFile, shareFile } from '@/lib/media';
import { notify } from '@/lib/notify';
import { describeFix, describePlace, formatCaptureTime } from '@/lib/place';
import { buildStamp } from '@/lib/stamp';
import { fonts, radius, spacing } from '@/lib/theme';
import type { Capture } from '@/lib/types';

const SOURCE_LABEL = { google: 'Google', nominatim: 'OpenStreetMap', device: 'Device geocoder' } as const;

export default function ViewerScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: W, height: H } = useWindowDimensions();
  const { captures, update, remove } = useCaptures();
  const { resolvePlace } = useAppLocation();
  const { preferences: p } = usePreferences();
  const { t } = useTheme();

  const startIndex = Math.max(0, captures.findIndex((x) => x.id === id));
  const [index, setIndex] = useState(startIndex);
  const [chrome, setChrome] = useState(true);
  const [showStamped, setShowStamped] = useState(true);
  const [infoOpen, setInfoOpen] = useState(false);
  const [placeOpen, setPlaceOpen] = useState(false);
  // Mount the map only after the sheet has landed, so opening stays smooth.
  const [mapReady, setMapReady] = useState(false);
  useEffect(() => {
    if (!infoOpen) {
      setMapReady(false);
      return;
    }
    const t = setTimeout(() => setMapReady(true), 420);
    return () => clearTimeout(t);
  }, [infoOpen]);
  const [outdated, setOutdated] = useState<Set<string>>(new Set());
  const [restamping, setRestamping] = useState(false);
  const [lookingUp, setLookingUp] = useState(false);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const liveRef = useRef<StampedPhotoRef>(null);

  const item: Capture | undefined = captures[index] ?? captures[startIndex];

  useEffect(() => {
    setNote(item?.note ?? '');
    // Reset when the visible item changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [item?.id]);

  const onViewable = useRef(({ viewableItems }: { viewableItems: ListViewToken[] }) => {
    const first = viewableItems[0];
    if (first?.index != null) setIndex(first.index);
  }).current;

  const stamp = useMemo(
    () =>
      item
        ? buildStamp(item, {
            style: p.overlayStyle,
            units: p.units,
            showCoordinates: p.stampShowCoordinates,
            showTime: p.stampShowTime, coordFormat: p.coordFormat, timeFormat: p.timeFormat, stampSize: p.stampSize,
          })
        : null,
    [item, p],
  );

  if (!item) {
    return (
      <View style={{ flex: 1, backgroundColor: '#000' }} testID="media-detail-screen">
        <EmptyState
          title="Capture not found"
          body="It may have been deleted."
          action={<Button label="Back to Photos" onPress={() => router.replace('/(tabs)')} />}
        />
      </View>
    );
  }

  const place = describePlace(item);
  const needsStamp = item.kind === 'photo' && (!item.stampedUri || outdated.has(item.id));

  const markEdited = () => {
    if (item.kind !== 'photo') return;
    setOutdated((s) => new Set(s).add(item.id));
    setShowStamped(true);
  };

  const restamp = async () => {
    if (!liveRef.current) return;
    setRestamping(true);
    try {
      const tmp = await captureRef(liveRef, { format: 'jpg', quality: 0.92, result: 'tmpfile' });
      const next = await persistFile(tmp, `${item.id}_stamped_${Date.now().toString(36)}`, 'jpg');
      const old = item.stampedUri;
      await update(item.id, { stampedUri: next });
      deleteOwnedFiles([old]);
      setOutdated((s) => {
        const n = new Set(s);
        n.delete(item.id);
        return n;
      });
    } catch (e) {
      notify('Could not update', e instanceof Error ? e.message : 'Rendering failed.');
    } finally {
      setRestamping(false);
    }
  };

  const lookup = async () => {
    if (!item.fix) return;
    setLookingUp(true);
    try {
      const resolved = await resolvePlace(item.fix);
      if (resolved) {
        await update(item.id, { place: resolved });
        markEdited();
      } else notify('No address found', 'Check your connection and try again.');
    } finally {
      setLookingUp(false);
    }
  };

  const share = async (which: 'stamped' | 'original') => {
    setBusy(true);
    try {
      const uri = which === 'stamped' && item.stampedUri ? item.stampedUri : item.uri;
      await shareFile(uri, { mimeType: item.kind === 'video' ? 'video/mp4' : 'image/jpeg', title: 'Share' });
    } catch (e) {
      notify('Share failed', e instanceof Error ? e.message : 'Unable to share');
    } finally {
      setBusy(false);
    }
  };

  const shareOriginal = () => {
    if (item.kind === 'photo' && item.fix && place.kind === 'hidden') {
      const msg = 'You hid this location, but the original file still has GPS data in it. Share the stamped copy to keep it private.';
      if (Platform.OS === 'web') {
        if (window.confirm(`${msg}\n\nShare original anyway?`)) void share('original');
        return;
      }
      Alert.alert('Original contains location', msg, [
        { text: 'Cancel', style: 'cancel' },
        { text: 'Share anyway', onPress: () => void share('original') },
      ]);
    } else void share('original');
  };

  const onDelete = () => {
    const run = async () => {
      const hasOther = captures.length > 1;
      await remove(item.id);
      if (hasOther) setIndex(Math.min(index, captures.length - 2));
      else router.back();
    };
    const msg = item.albumAssetId
      ? 'Removes it from GeoSnap. The copy in your phone’s GeoSnap album is kept.'
      : 'Permanently removes it from GeoSnap.';
    if (Platform.OS === 'web') {
      if (window.confirm(`Delete?\n\n${msg}`)) void run();
      return;
    }
    Alert.alert('Delete?', msg, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete', style: 'destructive', onPress: () => void run() },
    ]);
  };

  const saveNote = () => {
    if (note.trim() !== item.note) void update(item.id, { note: note.trim() });
  };

  return (
    <View style={styles.root} testID="media-detail-screen">
      <StatusBar style="light" hidden={!chrome} />
      <FlatList
        data={captures}
        keyExtractor={(x) => x.id}
        horizontal
        pagingEnabled
        initialScrollIndex={startIndex}
        getItemLayout={(_, i) => ({ length: W, offset: W * i, index: i })}
        showsHorizontalScrollIndicator={false}
        onViewableItemsChanged={onViewable}
        viewabilityConfig={{ itemVisiblePercentThreshold: 60 }}
        windowSize={3}
        initialNumToRender={1}
        extraData={[index, showStamped, outdated, stamp]}
        renderItem={({ item: x, index: i }) => {
          const current = i === index;
          const aspect = x.width && x.height ? x.width / x.height : 3 / 4;
          const live = current && x.kind === 'photo' && showStamped && (outdated.has(x.id) || !x.stampedUri);
          const uri = showStamped && x.stampedUri ? x.stampedUri : x.uri;
          return (
            <Pressable style={{ width: W, height: H, justifyContent: 'center' }} onPress={() => setChrome((v) => !v)}>
              {x.kind === 'video' ? (
                current ? <VideoPlayer uri={x.uri} style={{ width: W, height: H * 0.7, aspectRatio: undefined }} /> : null
              ) : live && stamp ? (
                <StampedPhoto
                  ref={liveRef}
                  uri={x.uri}
                  aspectRatio={aspect}
                  boxWidth={W}
                  maxHeight={H - 220}
                  stamp={stamp}
                  styleName={p.overlayStyle}
                  showMap={p.onlineLookup}
                  position={p.overlayPosition}
                />
              ) : (
                <Image
                  source={{ uri }}
                  style={{ width: W, height: H }}
                  contentFit="contain"
                  accessibilityLabel={`Photo at ${describePlace(x).primary}`}
                />
              )}
            </Pressable>
          );
        }}
      />

      {chrome ? (
        <>
          <Animated.View entering={FadeIn.duration(180)} exiting={FadeOut.duration(140)} style={[styles.top, { paddingTop: insets.top + 4 }]}>
            <ViewerButton icon="back" label="Back" onPress={() => (router.canGoBack() ? router.back() : router.replace('/(tabs)'))} />
            <View style={{ flex: 1, alignItems: 'center' }}>
              <Text style={styles.topTitle} numberOfLines={1}>
                {place.primary}
              </Text>
              <Text style={styles.topSub} numberOfLines={1}>
                {formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)}
              </Text>
            </View>
            {item.kind === 'photo' ? (
              <Pressable
                onPress={() => setShowStamped((v) => !v)}
                style={[styles.toggle, showStamped && styles.toggleOn]}
                accessibilityRole="switch"
                accessibilityState={{ checked: showStamped }}
                accessibilityLabel="Show stamp"
                testID="media-view-toggle">
                <Text style={[styles.toggleText, showStamped && { color: '#0C0C0E' }]}>Stamp</Text>
              </Pressable>
            ) : (
              <View style={{ width: 48 }} />
            )}
          </Animated.View>

          {needsStamp && showStamped ? (
            <View style={[styles.restamp, { bottom: insets.bottom + 90 }]}>
              <Button
                label={item.stampedUri ? 'Update stamped copy' : 'Create stamped copy'}
                icon="refresh"
                variant="tonal"
                compact
                loading={restamping}
                onPress={restamp}
                testID="media-restamp"
              />
            </View>
          ) : null}

          <Animated.View entering={FadeInDown.springify().damping(20).stiffness(220)} exiting={FadeOutDown.duration(140)} style={[styles.bottomWrap, { bottom: insets.bottom + spacing.md }]}>
          <Glass style={styles.bottom} tint="dark">
            <ViewerAction icon="share" label="Share" onPress={() => void share('stamped')} disabled={busy} testID="media-share" />
            <ViewerAction icon="pin" label="Place" onPress={() => setPlaceOpen(true)} testID="media-place" />
            <ViewerAction icon="map" label="Map" onPress={() => setInfoOpen(true)} testID="media-info" />
            <ViewerAction icon="trash" label="Delete" onPress={onDelete} testID="media-delete" />
          </Glass>
          </Animated.View>
        </>
      ) : null}

      {!fileExists(item.uri) ? (
        <View style={[styles.missing, { top: insets.top + 70 }]}>
          <Text style={styles.missingText}>The file for this capture is missing from device storage.</Text>
        </View>
      ) : null}

      <Sheet
        visible={infoOpen}
        onClose={() => {
          saveNote();
          setInfoOpen(false);
        }}
        title="Details"
        testID="media-info-sheet">
        {item.fix && place.locationVisible ? (
          <View style={{ gap: spacing.sm }} testID="media-location-card">
            {mapReady ? (
              <Animated.View entering={FadeIn.duration(240)}>
                <LocationMap latitude={item.fix.latitude} longitude={item.fix.longitude} accuracy={item.fix.accuracy} />
              </Animated.View>
            ) : (
              <View style={{ height: 180, borderRadius: radius.lg, backgroundColor: 'rgba(127,127,127,0.12)' }} />
            )}
            <Text style={t.label}>{place.primary}</Text>
            <Text style={t.caption}>
              {describeFix(item, p.units)}
              {item.placeConfirmedAt ? ' · Confirmed by you' : ''}
            </Text>
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}>
              <Button
                label={item.placeConfirmedAt ? 'Confirmed' : 'Looks right'}
                icon="check"
                compact
                variant={item.placeConfirmedAt ? 'tonal' : 'filled'}
                onPress={() => void update(item.id, { placeConfirmedAt: item.placeConfirmedAt ? undefined : new Date().toISOString() })}
                testID="media-confirm-place"
              />
              <Button
                label="Change place"
                icon="edit"
                compact
                variant="outlined"
                onPress={() => {
                  setInfoOpen(false);
                  setPlaceOpen(true);
                }}
                testID="media-change-place"
              />
              <Button label="Open in Maps" icon="external" compact variant="text" onPress={() => void Linking.openURL(mapsUrl(item.fix!))} testID="media-open-maps" />
            </View>
          </View>
        ) : place.kind === 'hidden' ? (
          <Banner tone="info" text="Location is hidden for this capture, so no map is shown." />
        ) : !item.fix ? (
          <Banner tone="info" text="No GPS location was recorded for this capture. Use Change place to name it." />
        ) : null}
        <Section>
          <Row
            icon={place.kind === 'hidden' ? 'eyeOff' : place.kind === 'none' ? 'pinOff' : 'pin'}
            label={place.primary}
            value={[place.kind === 'edited' ? 'Edited by you' : '', place.secondary].filter(Boolean).join(' · ')}
            onPress={() => {
              setInfoOpen(false);
              setPlaceOpen(true);
            }}
          />
          {item.fix ? (
            <Row icon="globe" label="Measured location" value={`${formatLatLng(item.fix)}\n${describeFix(item, p.units)}`} />
          ) : null}
          {item.place && place.kind !== 'hidden' ? (
            <Row
              icon="info"
              label="Address source"
              value={`${SOURCE_LABEL[item.place.source]} · ${formatCaptureTime(item.place.resolvedAt)}`}
              last
            />
          ) : item.fix ? (
            <Row icon="refresh" label={lookingUp ? 'Looking up…' : 'Look up address'} onPress={lookingUp ? undefined : lookup} last />
          ) : null}
        </Section>

        <TextField
          label="Note"
          value={note}
          onChangeText={setNote}
          onBlur={saveNote}
          placeholder="Add a note"
          multiline
          maxLength={500}
          testID="media-note"
        />
        <Text style={t.overline}>Category</Text>
        <CategoryPicker value={item.category} onChange={(category) => void update(item.id, { category })} />

        <Section title="File">
          <Row label="Captured" value={formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)} />
          {item.width && item.height ? (
            <Row
              label="Resolution"
              value={`${item.width} × ${item.height} · ${((item.width * item.height) / 1e6).toFixed(1)} MP`}
            />
          ) : null}
          <Row label="In phone album" value={item.albumAssetId ? 'Yes · GeoSnap album' : 'No'} last />
        </Section>

        {item.kind === 'photo' && item.stampedUri ? (
          <Button label="Share original (no stamp)" variant="outlined" icon="share" onPress={shareOriginal} testID="media-share-original" />
        ) : null}
      </Sheet>

      <PlaceEditorSheet
        visible={placeOpen}
        onClose={() => setPlaceOpen(false)}
        capture={item}
        units={p.units}
        onApply={(override) => {
          void update(item.id, { override });
          markEdited();
        }}
        onLookup={lookup}
        lookingUp={lookingUp}
      />
    </View>
  );
}

/** Glass rounded-square header button (docs/ui-reference #04). */
function ViewerButton({ icon, label, onPress }: { icon: IconName; label: string; onPress: () => void }) {
  return (
    <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={label} hitSlop={6} style={({ pressed }) => pressed && { opacity: 0.7 }} testID="media-back">
      <Glass style={styles.vbtn} tint="dark">
        <Icon name={icon} size={22} color="#FFFFFF" />
      </Glass>
    </Pressable>
  );
}

function ViewerAction({
  icon,
  label,
  onPress,
  disabled,
  testID,
}: {
  icon: IconName;
  label: string;
  onPress: () => void;
  disabled?: boolean;
  testID?: string;
}) {
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [{ flex: 1 }, pressed && { opacity: 0.6 }, disabled && { opacity: 0.4 }]}
      accessibilityRole="button"
      accessibilityLabel={label}
      testID={testID}>
      <View style={styles.action}>
        <Icon name={icon} size={21} color="#FFFFFF" />
        <Text style={styles.actionText}>{label}</Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: '#000' },
  top: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
    paddingBottom: spacing.sm,
  },
  vbtn: { width: 46, height: 46, borderRadius: 16, alignItems: 'center', justifyContent: 'center' },
  topTitle: { color: '#FFFFFF', fontFamily: fonts.heading, fontSize: 16, letterSpacing: -0.2 },
  topSub: { color: 'rgba(255,255,255,0.72)', fontFamily: fonts.body, fontSize: 12 },
  toggle: {
    minHeight: 32,
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.4)',
    backgroundColor: 'rgba(0,0,0,0.35)',
    justifyContent: 'center',
  },
  toggleOn: { backgroundColor: '#F5C451', borderColor: '#F5C451' },
  toggleText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 12 },
  restamp: { position: 'absolute', alignSelf: 'center' },
  bottomWrap: { position: 'absolute', left: spacing.lg, right: spacing.lg },
  bottom: {
    flexDirection: 'row',
    borderRadius: 28,
    paddingVertical: 6,
  },
  action: { alignItems: 'center', justifyContent: 'center', gap: 3, minHeight: 52 },
  actionText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 12 },
  missing: {
    position: 'absolute',
    left: spacing.lg,
    right: spacing.lg,
    backgroundColor: 'rgba(179,38,30,0.9)',
    borderRadius: radius.md,
    padding: spacing.md,
  },
  missingText: { color: '#FFFFFF', fontFamily: fonts.body, fontSize: 13, textAlign: 'center' },
});
