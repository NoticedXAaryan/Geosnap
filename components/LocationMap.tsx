import { Platform, StyleSheet, View } from 'react-native';

import { usePreferences } from '@/context/PreferencesContext';
import { useTheme } from '@/context/ThemeContext';
import { isNativeMapsSupported } from '@/lib/media';
import { radius } from '@/lib/theme';
import { TileMap } from './TileMap';
import { useState } from 'react';

type MapsModule = typeof import('react-native-maps');
let Maps: MapsModule | null = null;
if (isNativeMapsSupported()) {
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  Maps = require('react-native-maps') as MapsModule;
}

/** Span that keeps the accuracy circle visible: at least ~400 m across. */
export function deltaForAccuracy(accuracy: number | null): number {
  const metres = Math.max(200, (accuracy ?? 50) * 4);
  return metres / 111_000;
}

/** A small, non-interactive map with a pin (and accuracy circle) where a capture was taken. */
export function LocationMap({
  latitude,
  longitude,
  accuracy,
  height = 180,
  testID = 'location-map',
}: {
  latitude: number;
  longitude: number;
  accuracy: number | null;
  height?: number;
  testID?: string;
}) {
  const { c } = useTheme();
  const { preferences } = usePreferences();
  const mapType = preferences.mapStyle === 'satellite' ? 'hybrid' : preferences.mapStyle === 'topo' ? 'terrain' : 'standard';
  const [w, setW] = useState(0);
  if (!Maps) {
    return (
      <View style={[styles.box, { height, backgroundColor: c.surfaceVariant }]} testID={testID} onLayout={(e) => setW(e.nativeEvent.layout.width)}>
        {w ? <TileMap points={[{ id: 'here', latitude, longitude }]} accuracy={accuracy} width={w} height={height} style={preferences.mapStyle} /> : null}
      </View>
    );
  }
  const { default: MapView, Marker, Circle } = Maps;
  const d = deltaForAccuracy(accuracy);
  return (
    <View style={[styles.box, { height }]} testID={testID}>
      <MapView
        style={StyleSheet.absoluteFill}
        region={{ latitude, longitude, latitudeDelta: d, longitudeDelta: d }}
        liteMode={Platform.OS === 'android'}
        scrollEnabled={false}
        zoomEnabled={false}
        rotateEnabled={false}
        pitchEnabled={false}
        toolbarEnabled={false}
        mapType={mapType}
        userInterfaceStyle={c.scheme}>
        {accuracy ? (
          <Circle center={{ latitude, longitude }} radius={accuracy} strokeColor={c.primary} fillColor={`${c.primary}22`} strokeWidth={1} />
        ) : null}
        <Marker coordinate={{ latitude, longitude }} pinColor={c.primary} />
      </MapView>
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.lg, overflow: 'hidden' },
});
