import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { usePreferences } from '@/context/PreferencesContext';
import { radius } from '@/lib/theme';
import { TileMap } from './TileMap';

export function deltaForAccuracy(accuracy: number | null): number {
  const metres = Math.max(200, (accuracy ?? 50) * 4);
  return metres / 111_000;
}

/** Web: our own tile map (no embedded page, no long credit line), pin + accuracy circle, retrying tiles. */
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
  const { preferences } = usePreferences();
  const [w, setW] = useState(0);
  return (
    <View style={[styles.box, { height }]} testID={testID} onLayout={(e) => setW(e.nativeEvent.layout.width)}>
      {w ? <TileMap points={[{ id: 'here', latitude, longitude }]} accuracy={accuracy} width={w} height={height} style={preferences.mapStyle} /> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.lg, overflow: 'hidden', backgroundColor: '#DCD8CC' },
});
