import { Image } from 'expo-image';
import { StyleSheet, Text, View } from 'react-native';

import { usePreferences } from '@/context/PreferencesContext';
import { TILE_HEADERS, tileAttribution, tileGrid } from '@/lib/tiles';
import { fonts } from '@/lib/theme';
import { type CaptureWeather, describeWeather } from '@/lib/weather';
import { Icon } from './Icon';

const MAP_ZOOM = 15;

/**
 * The GPS map card stamp (docs/ui-reference #07): mini map with a pin on the left,
 * a dark translucent panel with address, coordinates, time and weather on the right.
 * Everything scales with `width` (the photo's width) so preview and saved file match.
 */
export function MapStamp({
  address,
  coords,
  time,
  latitude,
  longitude,
  weather,
  width,
  showMap = true,
  testID = 'map-stamp',
}: {
  address: string;
  coords?: string;
  time?: string;
  latitude?: number;
  longitude?: number;
  weather?: CaptureWeather | null;
  width: number;
  /** Mini map tiles come from openstreetmap.org; off when online lookups are off. */
  showMap?: boolean;
  testID?: string;
}) {
  const { preferences } = usePreferences();
  const style = preferences.mapStyle;
  const s = Math.max(0.6, Math.min(width / 360, 3.2));
  const gap = 6 * s;
  const mapSize = 74 * s;
  const hasMap = latitude != null && longitude != null;
  const grid = hasMap && showMap ? tileGrid(latitude, longitude, MAP_ZOOM, mapSize, style) : null;
  const w = weather ? describeWeather(weather.code) : null;

  return (
    <View
      pointerEvents="none"
      style={[styles.wrap, { left: gap, right: gap, bottom: gap, gap }]}
      testID={testID}
      accessibilityRole="image"
      accessibilityLabel={[address, coords, time, w ? `${w.label} ${weather?.tempC}°C` : ''].filter(Boolean).join(', ')}>
      {hasMap ? (
        <View style={[styles.map, { width: mapSize, height: mapSize, borderRadius: 8 * s }]}>
          {grid ? (
            <View aria-hidden accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ position: 'absolute', left: grid.offsetX, top: grid.offsetY, width: mapSize * 3, height: mapSize * 3 }}>
              {grid.tiles.map((t) => (
                <Image key={t.url} source={{ uri: t.url, headers: TILE_HEADERS }} style={{ position: 'absolute', left: t.left, top: t.top, width: mapSize, height: mapSize }}  cachePolicy="disk" />
              ))}
            </View>
          ) : (
            <View style={[StyleSheet.absoluteFill, styles.mapGrid]} />
          )}
          <View style={[styles.pin, { left: mapSize / 2 - 7 * s, top: mapSize / 2 - 16 * s }]}>
            <Icon name="pin" filled size={16 * s} color="#E53935" />
          </View>
          {grid ? <Text style={[styles.attr, { fontSize: 5.5 * s }]}>{tileAttribution(style)}</Text> : null}
        </View>
      ) : null}
      <View style={[styles.panel, { borderRadius: 10 * s, paddingHorizontal: 9 * s, paddingVertical: 7 * s, minHeight: hasMap ? mapSize : undefined }]}>
        <Text style={[styles.address, { fontSize: 11 * s, lineHeight: 14 * s }]} numberOfLines={2}>
          {address}
        </Text>
        {coords ? <Text style={[styles.meta, { fontSize: 8.6 * s, lineHeight: 12 * s }]} numberOfLines={1}>{coords}</Text> : null}
        {time ? <Text style={[styles.meta, { fontSize: 8.6 * s, lineHeight: 12 * s }]} numberOfLines={1}>{time}</Text> : null}
        {weather && w ? (
          <View style={[styles.weather, { gap: 8 * s, marginTop: 2 * s }]}>
            <View style={styles.wItem}>
              <Icon name="wind" size={9 * s} color="#FFFFFF" />
              <Text style={[styles.meta, { fontSize: 8.4 * s }]}> {weather.windKmh}km/h</Text>
            </View>
            <View style={styles.wItem}>
              <Icon name="water" size={9 * s} color="#FFFFFF" />
              <Text style={[styles.meta, { fontSize: 8.4 * s }]}> {weather.humidity}%</Text>
            </View>
            <View style={[styles.wItem, { marginLeft: 'auto' }]}>
              <Icon name={w.icon} size={12 * s} color="#F5C451" />
              <Text style={[styles.temp, { fontSize: 11 * s }]}> {weather.tempC}°C</Text>
            </View>
          </View>
        ) : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { position: 'absolute', flexDirection: 'row', alignItems: 'flex-end' },
  map: { overflow: 'hidden', backgroundColor: '#E8E4DA', borderWidth: 1.5, borderColor: 'rgba(255,255,255,0.9)' },
  mapGrid: { backgroundColor: '#DCD8CC' },
  pin: { position: 'absolute' },
  attr: { position: 'absolute', right: 2, bottom: 1, color: 'rgba(0,0,0,0.6)', fontFamily: fonts.body },
  panel: { flex: 1, backgroundColor: 'rgba(0,0,0,0.62)', justifyContent: 'center' },
  address: { color: '#FFFFFF', fontFamily: fonts.label },
  meta: { color: 'rgba(255,255,255,0.88)', fontFamily: fonts.metadata },
  weather: { flexDirection: 'row', alignItems: 'center' },
  wItem: { flexDirection: 'row', alignItems: 'center' },
  temp: { color: '#FFFFFF', fontFamily: fonts.label },
});
