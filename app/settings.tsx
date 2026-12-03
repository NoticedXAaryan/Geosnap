import Constants from 'expo-constants';
import { useRouter } from 'expo-router';
import { useMemo } from 'react';
import { Linking, ScrollView, Text, View } from 'react-native';

import { GeotagStamp } from '@/components/GeotagStamp';
import { Chip, Row, Section, Segmented, ToggleRow } from '@/components/ui';
import { useCaptures } from '@/context/CapturesContext';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useStyles, useTheme } from '@/context/ThemeContext';
import { notify } from '@/lib/notify';
import { buildStamp } from '@/lib/stamp';
import { type Palette, radius, spacing } from '@/lib/theme';
import type { Appearance, CameraAspect, CaptureMode, LibrarySaveMode, OverlayPosition, OverlayStyle, PhotoQuality, Preferences } from '@/lib/types';

const STYLES: { value: OverlayStyle; label: string }[] = [
  { value: 'map', label: 'Map card' },
  { value: 'pill', label: 'Pill' },
  { value: 'card', label: 'Card' },
  { value: 'bold', label: 'Bold' },
  { value: 'compact', label: 'Compact' },
  { value: 'minimal', label: 'Minimal' },
];
const STYLE_LABEL = Object.fromEntries(STYLES.map((x) => [x.value, x.label])) as Record<OverlayStyle, string>;
const ASPECT_LABEL: Record<CameraAspect, string> = { '4:3': '3:4', '16:9': '9:16', '1:1': '1:1' };
const MAP_LABEL: Record<Preferences['mapStyle'], string> = { standard: 'Standard', topo: 'Topographic', satellite: 'Satellite' };

const SAMPLE = {
  fix: { latitude: 18.5204, longitude: 73.8567, accuracy: 12, altitude: null, timestamp: new Date().toISOString() },
  fixStatus: 'fresh' as const,
  place: {
    label: 'Sample Street, Pune',
    address: 'Sample Street, Shivajinagar, Pune, Maharashtra, India',
    source: 'device' as const,
    resolvedAt: new Date().toISOString(),
    forLatitude: 18.5204,
    forLongitude: 73.8567,
  },
  override: null,
  capturedAt: new Date().toISOString(),
  tzOffsetMinutes: -new Date().getTimezoneOffset(),
  weather: { tempC: 27, humidity: 58, windKmh: 8, code: 1 },
};

/** Settings: every section collapses to a one-line summary of what it's set to. */
export default function SettingsScreen() {
  const router = useRouter();
  const { preferences: p, update } = usePreferences();
  const { permission, requestPermission } = useAppLocation();
  const { captures } = useCaptures();
  const { t } = useTheme();
  const s = useStyles(makeStyles);

  const sample = useMemo(
    () =>
      buildStamp(SAMPLE, {
        style: p.overlayStyle,
        units: p.units,
        showCoordinates: p.stampShowCoordinates,
        showTime: p.stampShowTime,
        coordFormat: p.coordFormat,
        timeFormat: p.timeFormat,
        stampSize: p.stampSize,
      }),
    [p],
  );

  const locationValue =
    permission === 'granted' ? 'Allowed while using the app' : permission === 'denied' ? 'Off · tap to open system settings' : 'Not set · tap to allow';
  const set = <K extends keyof Preferences>(k: K) => (v: Preferences[K]) => void update({ [k]: v } as Partial<Preferences>);

  return (
    <View style={{ flex: 1 }} testID="settings-screen">
      <ScrollView contentContainerStyle={s.content} bounces={false} overScrollMode="never">
        <Section collapsible defaultOpen icon="palette" title="Appearance" summary={p.appearance === 'system' ? 'Match phone' : p.appearance === 'dark' ? 'Dark' : 'Light'} testID="settings-appearance">
          <View style={s.inner}>
            <Segmented<Appearance>
              value={p.appearance}
              onChange={set('appearance')}
              options={[
                { value: 'system', label: 'System' },
                { value: 'light', label: 'Light' },
                { value: 'dark', label: 'Dark' },
              ]}
              testIDPrefix="appearance"
            />
          </View>
        </Section>

        <Section
          collapsible
          icon="stamp"
          title="Stamp"
          summary={`${STYLE_LABEL[p.overlayStyle]} · ${p.stampSize} · ${p.coordFormat === 'dms' ? 'DMS' : 'decimal'}`}
          testID="settings-stamp">
          <View style={s.inner}>
            <View style={s.previewPhoto} accessibilityLabel="Stamp preview with sample data">
              <View style={s.sky} />
              <View style={s.ground} />
              <GeotagStamp content={sample} styleName={p.overlayStyle} position={p.overlayPosition} showMap={p.onlineLookup} />
            </View>
            <View style={s.chips}>
              {STYLES.map((x) => (
                <Chip key={x.value} label={x.label} selected={p.overlayStyle === x.value} onPress={() => void update({ overlayStyle: x.value })} testID={`overlay-style-${x.value}`} />
              ))}
            </View>
            <Text style={t.overline}>Position</Text>
            <Segmented<OverlayPosition>
              value={p.overlayPosition}
              onChange={set('overlayPosition')}
              options={[
                { value: 'bottom-left', label: 'Left' },
                { value: 'bottom-center', label: 'Center' },
                { value: 'bottom-right', label: 'Right' },
              ]}
              testIDPrefix="overlay-position"
            />
            <Text style={t.overline}>Size</Text>
            <Segmented<Preferences['stampSize']>
              value={p.stampSize}
              onChange={set('stampSize')}
              options={[
                { value: 'small', label: 'Small' },
                { value: 'medium', label: 'Medium' },
                { value: 'large', label: 'Large' },
              ]}
              testIDPrefix="stamp-size"
            />
            <Text style={t.overline}>Coordinates</Text>
            <Segmented<Preferences['coordFormat']>
              value={p.coordFormat}
              onChange={set('coordFormat')}
              options={[
                { value: 'decimal', label: '18.5204°' },
                { value: 'dms', label: `18°31'13"` },
              ]}
              testIDPrefix="coord-format"
            />
            <Text style={t.overline}>Clock</Text>
            <Segmented<Preferences['timeFormat']>
              value={p.timeFormat}
              onChange={set('timeFormat')}
              options={[
                { value: 'auto', label: 'Phone' },
                { value: '12h', label: '12-hour' },
                { value: '24h', label: '24-hour' },
              ]}
              testIDPrefix="time-format"
            />
          </View>
          <ToggleRow label="Show coordinates" value={p.stampShowCoordinates} onChange={set('stampShowCoordinates')} testID="stamp-coordinates" />
          <ToggleRow label="Show date and time" value={p.stampShowTime} onChange={set('stampShowTime')} testID="stamp-time" last />
        </Section>

        <Section
          collapsible
          icon="camera"
          title="Camera"
          summary={`${ASPECT_LABEL[p.cameraAspect]} · ${p.photoQuality === 'max' ? 'Best quality' : 'Space-saving'} · opens in ${p.defaultMode}`}
          testID="settings-camera">
          <View style={s.inner}>
            <Text style={t.overline}>Photo shape</Text>
            <Segmented<CameraAspect>
              value={p.cameraAspect}
              onChange={set('cameraAspect')}
              options={[
                { value: '4:3', label: '3:4' },
                { value: '16:9', label: '9:16' },
                { value: '1:1', label: '1:1' },
              ]}
              testIDPrefix="camera-aspect"
            />
            <Text style={t.overline}>Photo quality</Text>
            <Segmented<PhotoQuality>
              value={p.photoQuality}
              onChange={set('photoQuality')}
              options={[
                { value: 'max', label: 'Best (largest size)' },
                { value: 'balanced', label: 'Space-saving' },
              ]}
              testIDPrefix="photo-quality"
            />
            <Text style={t.overline}>Camera opens in</Text>
            <Segmented<CaptureMode>
              value={p.defaultMode}
              onChange={set('defaultMode')}
              options={[
                { value: 'photo', label: 'Photo' },
                { value: 'video', label: 'Video' },
              ]}
              testIDPrefix="default-mode"
            />
          </View>
          <ToggleRow icon="grid" label="Grid lines" description="Rule-of-thirds guide" value={p.cameraGrid} onChange={set('cameraGrid')} />
          <ToggleRow icon="stamp" label="Stamp preview in viewfinder" value={p.cameraShowStamp} onChange={set('cameraShowStamp')} />
          <ToggleRow
            icon="check"
            label="Review after each shot"
            description="Off: every shot saves instantly. On: check the place and add a note first."
            value={p.reviewAfterCapture}
            onChange={set('reviewAfterCapture')}
            testID="settings-review-after-capture"
          />
          <ToggleRow icon="flip" label="Mirror selfies" description="Front camera photos look like a mirror" value={p.mirrorFront} onChange={set('mirrorFront')} testID="settings-mirror" />
          <ToggleRow icon="mic" label="Shutter sound" description="Some regions always play it" value={p.shutterSound} onChange={set('shutterSound')} testID="settings-shutter-sound" />
          <ToggleRow icon="camera" label="Open camera on launch" value={p.openCameraOnLaunch} onChange={set('openCameraOnLaunch')} testID="settings-open-camera" last />
        </Section>

        <Section collapsible icon="map" title="Maps" summary={`${MAP_LABEL[p.mapStyle]} · ${p.units === 'metric' ? 'metres' : 'feet'}`} testID="settings-maps">
          <View style={s.inner}>
            <Text style={t.overline}>Map style</Text>
            <Segmented<Preferences['mapStyle']>
              value={p.mapStyle}
              onChange={set('mapStyle')}
              options={[
                { value: 'standard', label: 'Standard' },
                { value: 'topo', label: 'Topographic' },
                { value: 'satellite', label: 'Satellite' },
              ]}
              testIDPrefix="map-style"
            />
            <Text style={t.caption}>Satellite shows on phone maps. The stamp’s mini map and web maps use Standard instead.</Text>
            <Text style={t.overline}>Units</Text>
            <Segmented
              value={p.units}
              onChange={set('units')}
              options={[
                { value: 'metric', label: 'Metres' },
                { value: 'imperial', label: 'Feet' },
              ]}
              testIDPrefix="units"
            />
          </View>
        </Section>

        <Section
          collapsible
          icon="gallery"
          title="Saving"
          summary={p.librarySave === 'stamped' ? 'Album gets the stamped copy' : p.librarySave === 'original' ? 'Album gets the original' : 'Kept in GeoSnap only'}
          footer="GeoSnap always keeps the untouched original in the app. This controls the copy added to your phone’s GeoSnap album."
          testID="settings-saving">
          <View style={s.inner}>
            <Segmented<LibrarySaveMode>
              value={p.librarySave}
              onChange={set('librarySave')}
              options={[
                { value: 'stamped', label: 'With stamp' },
                { value: 'original', label: 'Original' },
                { value: 'off', label: 'Don’t save' },
              ]}
              testIDPrefix="library-save"
            />
          </View>
        </Section>

        <Section
          collapsible
          icon="lock"
          title="Location & privacy"
          summary={`${permission === 'granted' ? 'Location on' : 'Location off'} · ${p.onlineLookup ? 'online lookup on' : 'offline only'}`}
          footer={
            p.onlineLookup
              ? 'Coordinates are sent to OpenStreetMap (or Google, if configured) to find an address, and to Open-Meteo for weather. Photos are never uploaded.'
              : 'Addresses come from your phone’s built-in geocoder only. No map tiles or weather.'
          }
          testID="settings-privacy">
          <Row icon="lock" label="Permissions" value="Camera, location, microphone, photo library" onPress={() => router.push('/permissions')} testID="settings-permissions" />
          <Row
            icon="pin"
            label="Location access"
            value={locationValue}
            onPress={() => (permission === 'denied' ? void Linking.openSettings() : void requestPermission())}
            testID="settings-location"
          />
          <ToggleRow icon="globe" label="Online address lookup" value={p.onlineLookup} onChange={set('onlineLookup')} testID="settings-online-lookup" last />
        </Section>

        <Section collapsible icon="tune" title="Feel" summary={p.haptics ? 'Haptics on' : 'Haptics off'} testID="settings-feel">
          <ToggleRow icon="sparkles" label="Haptics" description="Gentle taps when you press buttons and take photos" value={p.haptics} onChange={set('haptics')} testID="settings-haptics" last />
        </Section>

        <Section collapsible icon="info" title="About" summary={`${captures.length} captures · v${Constants.expoConfig?.version ?? '1.0.0'}`} testID="settings-about">
          <Row icon="external" label="Source repository" value="noticedxaaryan/geosnap · GitHub" onPress={() => void Linking.openURL('https://github.com/noticedxaaryan/geosnap').catch(() => notify('Could not open GitHub', 'Visit github.com/noticedxaaryan/geosnap in your browser.'))} testID="settings-repository" />
          <Row icon="heart" label="Support GeoSnap" value="Optional · GeoSnap is free" onPress={() => router.push('/support')} testID="support-link" />
          <Row label="Captures stored" value={String(captures.length)} />
          <Row label="Version" value={Constants.expoConfig?.version ?? '1.0.0'} last />
        </Section>
      </ScrollView>
    </View>
  );
}

const makeStyles = (c: Palette) => ({
  content: { paddingHorizontal: spacing.lg, paddingBottom: spacing.xxxl, paddingTop: spacing.md },
  inner: { padding: spacing.lg, gap: spacing.md },
  chips: { flexDirection: 'row' as const, flexWrap: 'wrap' as const, gap: spacing.sm },
  previewPhoto: { height: 170, borderRadius: radius.md, overflow: 'hidden' as const, backgroundColor: c.surfaceVariant },
  sky: { position: 'absolute' as const, top: 0, left: 0, right: 0, height: '62%' as const, backgroundColor: '#8DA9C4' },
  ground: { position: 'absolute' as const, bottom: 0, left: 0, right: 0, height: '38%' as const, backgroundColor: '#5E6B4E' },
});
