import { Image } from 'expo-image';
import { useEffect, useMemo, useRef, useState } from 'react';
import { PanResponder, Pressable, StyleSheet, Text, View } from 'react-native';

import { TILE_HEADERS, tileUrl, type MapStyle } from '@/lib/tiles';
import { fonts } from '@/lib/theme';
import { Glass } from './Glass';
import { Icon } from './Icon';

const TILE = 256;
const MIN_Z = 3;

export type MapPoint = { id: string; latitude: number; longitude: number; thumb?: string | null };

function world(lat: number, lng: number, z: number): { x: number; y: number } {
  const n = TILE * 2 ** z;
  const la = Math.max(-85.05112878, Math.min(85.05112878, lat));
  const r = (la * Math.PI) / 180;
  return { x: ((lng + 180) / 360) * n, y: ((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2) * n };
}

/** Highest zoom (≤ maxZ) at which every point fits inside the box with some padding. */
export function fitZoom(points: { latitude: number; longitude: number }[], w: number, h: number, maxZ: number): number {
  if (points.length <= 1) return maxZ;
  for (let z = maxZ; z > MIN_Z; z -= 1) {
    const ps = points.map((p) => world(p.latitude, p.longitude, z));
    const spanX = Math.max(...ps.map((p) => p.x)) - Math.min(...ps.map((p) => p.x));
    const spanY = Math.max(...ps.map((p) => p.y)) - Math.min(...ps.map((p) => p.y));
    if (spanX <= w - 80 && spanY <= h - 90) return z;
  }
  return MIN_Z;
}

/** One map tile that retries twice before giving up (flaky networks, rate limits). */
function Tile({ url, left, top }: { url: string; left: number; top: number }) {
  const [attempt, setAttempt] = useState(0);
  return (
    <Image
      source={{ uri: attempt ? `${url}?r=${attempt}` : url, headers: TILE_HEADERS }}
      style={{ position: 'absolute', left, top, width: TILE, height: TILE }}
      cachePolicy="memory-disk"
      recyclingKey={url}
      onError={() => attempt < 2 && setTimeout(() => setAttempt((a) => a + 1), 600 * (attempt + 1))}
    />
  );
}

/**
 * Lightweight raster map (web and anywhere a native map isn't available): fits all points,
 * shows each as a photo pin, tap a pin to select it. +/− zoom. Credit is a single small mark.
 */
export function TileMap({
  points,
  height,
  width,
  style = 'standard',
  selectedId,
  onSelect,
  accuracy,
  onDragChange,
  testID = 'tile-map',
}: {
  points: MapPoint[];
  height: number;
  width: number;
  style?: MapStyle;
  selectedId?: string | null;
  /** Called with the ids under the tapped pin (one photo, or every photo in a cluster); null when the map is tapped. */
  onSelect?: (ids: string[] | null) => void;
  /** Single-point maps: draw the accuracy circle (metres). */
  accuracy?: number | null;
  /** True while the user drags the map (parents pause their own scrolling). */
  onDragChange?: (dragging: boolean) => void;
  testID?: string;
}) {
  const maxZ = style === 'topo' ? 16 : 17;
  const baseZ = useMemo(() => fitZoom(points, width, height, points.length === 1 ? 16 : maxZ), [points, width, height, maxZ]);
  const [delta, setDelta] = useState(0);
  const z = Math.max(MIN_Z, Math.min(maxZ, baseZ + delta));
  // Drag to explore: the pan offset is kept in pixels at the current zoom.
  const [pan, setPan] = useState({ x: 0, y: 0 });
  const panStart = useRef({ x: 0, y: 0 });
  const panRef = useRef(pan);
  panRef.current = pan;
  const selectRef = useRef(onSelect);
  selectRef.current = onSelect;
  const dragRef = useRef(onDragChange);
  dragRef.current = onDragChange;
  useEffect(() => setPan({ x: 0, y: 0 }), [points.length]);
  const responder = useMemo(
    () =>
      PanResponder.create({
        onStartShouldSetPanResponder: () => true,
        onMoveShouldSetPanResponder: (_, g) => Math.abs(g.dx) + Math.abs(g.dy) > 4,
        onPanResponderGrant: () => {
          panStart.current = panRef.current;
          dragRef.current?.(true);
        },
        onPanResponderMove: (_, g) => setPan({ x: panStart.current.x - g.dx, y: panStart.current.y - g.dy }),
        // A tap (no real movement) on the map closes the preview.
        onPanResponderRelease: (_, g) => {
          dragRef.current?.(false);
          if (Math.abs(g.dx) + Math.abs(g.dy) < 6) selectRef.current?.(null);
        },
        onPanResponderTerminate: () => dragRef.current?.(false),
        onPanResponderTerminationRequest: () => false,
      }),
    [],
  );
  const zoomBy = (step: number) => {
    const next = Math.max(MIN_Z, Math.min(maxZ, baseZ + delta + step)) - baseZ;
    if (next === delta) return;
    const k = 2 ** (next - delta);
    setPan((pp) => ({ x: pp.x * k, y: pp.y * k }));
    setDelta(next);
  };

  const view = useMemo(() => {
    const ps = points.map((p) => ({ ...p, ...world(p.latitude, p.longitude, z) }));
    const minX = Math.min(...ps.map((p) => p.x));
    const maxX = Math.max(...ps.map((p) => p.x));
    const minY = Math.min(...ps.map((p) => p.y));
    const maxY = Math.max(...ps.map((p) => p.y));
    const cx = (minX + maxX) / 2 + pan.x;
    const cy = (minY + maxY) / 2 + 10 + pan.y;
    const ox = cx - width / 2;
    const oy = cy - height / 2;
    const tiles: { url: string; left: number; top: number }[] = [];
    for (let tx = Math.floor(ox / TILE); tx <= Math.floor((ox + width) / TILE); tx += 1) {
      for (let ty = Math.floor(oy / TILE); ty <= Math.floor((oy + height) / TILE); ty += 1) {
        if (ty < 0 || ty >= 2 ** z) continue;
        tiles.push({ url: tileUrl(z, tx, ty, style), left: tx * TILE - ox, top: ty * TILE - oy });
      }
    }
    const metresPerPx = (156543.03392 * Math.cos(((points[0]?.latitude ?? 0) * Math.PI) / 180)) / 2 ** z;
    const pins = ps.map((p) => ({ ...p, left: p.x - ox, top: p.y - oy }));
    // Cluster pins that would overlap at this zoom; the newest photo is the cluster's face.
    const clusters: { id: string; ids: string[]; left: number; top: number; thumb?: string | null }[] = [];
    for (const pin of pins) {
      const hit = clusters.find((c) => Math.hypot(c.left - pin.left, c.top - pin.top) < 46);
      if (hit) hit.ids.push(pin.id);
      else clusters.push({ id: pin.id, ids: [pin.id], left: pin.left, top: pin.top, thumb: pin.thumb });
    }
    return { tiles, pins, clusters, metresPerPx };
  }, [points, z, width, height, style, pan]);

  if (!points.length) return null;
  const single = points.length === 1;
  const circle = single && accuracy ? Math.max(14, accuracy / view.metresPerPx) : 0;

  return (
    <View style={[styles.box, { width, height }]} testID={testID}>
      <View style={StyleSheet.absoluteFill} {...responder.panHandlers}>
        <View aria-hidden accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={StyleSheet.absoluteFill}>
          {view.tiles.map((t) => (
            <Tile key={t.url} {...t} />
          ))}
        </View>
      </View>
      {circle ? (
        <View pointerEvents="none" style={[styles.accuracy, { width: circle * 2, height: circle * 2, borderRadius: circle, left: view.pins[0].left - circle, top: view.pins[0].top - circle }]} />
      ) : null}
      {single ? (
        <View pointerEvents="none" style={[styles.dotPin, { left: view.pins[0].left - 11, top: view.pins[0].top - 26 }]}>
          <Icon name="pin" filled size={26} color="#E53935" />
        </View>
      ) : (
        view.clusters.map((cl) => {
          const sel = !!selectedId && cl.ids.includes(selectedId);
          const size = sel ? 54 : cl.ids.length > 1 ? 48 : 42;
          return (
            <Pressable
              key={cl.id}
              onPress={() => onSelect?.(cl.ids)}
              accessibilityRole="button"
              accessibilityLabel={cl.ids.length > 1 ? `${cl.ids.length} photos here` : 'Show photo from this spot'}
              testID={`map-pin-${cl.id}`}
              style={[styles.photoPin, { width: size, height: size, borderRadius: size / 2, left: cl.left - size / 2, top: cl.top - size - 6, zIndex: sel ? 5 : 1 }, sel && styles.photoPinSel]}>
              {/* Clip the photo to a circle separately so the count badge can overhang the edge. */}
              <View style={[StyleSheet.absoluteFill, { borderRadius: size / 2, overflow: 'hidden', alignItems: 'center', justifyContent: 'center' }]}>
                {cl.thumb ? <Image source={{ uri: cl.thumb }} style={StyleSheet.absoluteFill} contentFit="cover" recyclingKey={cl.id} /> : <Icon name="pin" filled size={20} color="#E53935" />}
              </View>
              {cl.ids.length > 1 ? (
                <View style={styles.count}>
                  <Text style={styles.countText}>{cl.ids.length}</Text>
                </View>
              ) : null}
            </Pressable>
          );
        })
      )}
      <View style={styles.zoom}>
        <Pressable onPress={() => zoomBy(1)} accessibilityRole="button" accessibilityLabel="Zoom in" testID="map-zoom-in">
          <Glass style={styles.zoomBtn} material="thin" tint="dark">
            <Text style={styles.zoomText}>+</Text>
          </Glass>
        </Pressable>
        <Pressable onPress={() => zoomBy(-1)} accessibilityRole="button" accessibilityLabel="Zoom out" testID="map-zoom-out">
          <Glass style={styles.zoomBtn} material="thin" tint="dark">
            <Text style={styles.zoomText}>−</Text>
          </Glass>
        </Pressable>
      </View>
      <Text style={styles.credit} pointerEvents="none">
        © OpenStreetMap
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  box: { overflow: 'hidden', backgroundColor: '#DCD8CC' },
  accuracy: { position: 'absolute', backgroundColor: 'rgba(229,57,53,0.14)', borderWidth: 1, borderColor: 'rgba(229,57,53,0.55)' },
  dotPin: { position: 'absolute' },
  photoPin: { position: 'absolute', overflow: 'visible', borderWidth: 2.5, borderColor: '#FFFFFF', backgroundColor: '#333', boxShadow: '0px 4px 10px rgba(0,0,0,0.35)' },
  photoPinSel: { borderColor: '#F5C451' },
  count: { position: 'absolute', right: -2, top: -2, minWidth: 20, height: 20, borderRadius: 10, paddingHorizontal: 5, backgroundColor: '#F5C451', alignItems: 'center', justifyContent: 'center', borderWidth: 1.5, borderColor: '#FFFFFF' },
  countText: { color: '#0C0C0E', fontFamily: fonts.label, fontSize: 10.5 },
  zoom: { position: 'absolute', right: 10, top: 10, gap: 6 },
  zoomBtn: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center' },
  zoomText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 18, lineHeight: 20 },
  credit: { position: 'absolute', right: 6, bottom: 4, fontFamily: fonts.body, fontSize: 9, color: 'rgba(0,0,0,0.45)' },
});
