import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { useMemo, useRef, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, TextInput, useWindowDimensions, View } from 'react-native';
import Animated, { FadeIn, FadeInDown, FadeOutDown } from 'react-native-reanimated';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';

import { Glass } from '@/components/Glass';
import { Icon } from '@/components/Icon';
import { PressableScale } from '@/components/Pressable3D';
import { TileMap } from '@/components/TileMap';
import { Button, EmptyState, IconButton } from '@/components/ui';
import { useCaptures } from '@/context/CapturesContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useStyles, useTheme } from '@/context/ThemeContext';
import { brandImages } from '@/lib/assets';
import { groupByPlace, type PlaceAlbum } from '@/lib/captures';
import { isNativeMapsSupported } from '@/lib/media';
import { pressScale, stagger } from '@/lib/motion';
import { describePlace, formatCaptureTime } from '@/lib/place';
import { fonts, type Palette, radius, spacing, TAB_BAR_SPACE } from '@/lib/theme';
import type { Capture } from '@/lib/types';

type MapsModule = typeof import('react-native-maps');
let Maps: MapsModule | null = null;
if (isNativeMapsSupported()) {
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  Maps = require('react-native-maps') as MapsModule;
}

const GAP = 12;

function dateRange(a: PlaceAlbum): string {
  const opts = { date: true, time: false } as const;
  const from = formatCaptureTime(a.from, a.items[a.items.length - 1].tzOffsetMinutes, opts);
  const to = formatCaptureTime(a.to, a.items[0].tzOffsetMinutes, opts);
  return from === to ? to : `${from} – ${to}`;
}

/** Places: a map of everywhere you shot (tap a pin to see the photo) and an album per place. */
export default function PlacesScreen() {
  const { captures, loading } = useCaptures();
  const { preferences: p } = usePreferences();
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();
  const MAP_H = Math.round(Math.max(340, height * 0.5));
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);
  const [query, setQuery] = useState('');
  const [mapDragging, setMapDragging] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[] | null>(null);
  const selectedId = selectedIds?.[0] ?? null;
  const setSelectedId = (id: string | null) => setSelectedIds(id ? [id] : null);
  const mapRef = useRef<InstanceType<MapsModule['default']>>(null);

  const albumsAll = useMemo(() => groupByPlace(captures), [captures]);
  const q = query.trim().toLowerCase();
  const albums = useMemo(() => (q ? albumsAll.filter((a) => a.name.toLowerCase().includes(q) || a.items.some((x) => (x.place?.address ?? '').toLowerCase().includes(q))) : albumsAll), [albumsAll, q]);
  const pinned = useMemo(() => albums.flatMap((a) => a.items).filter((x) => x.fix && describePlace(x).locationVisible), [albums]);
  const selected = pinned.find((x) => x.id === selectedId) ?? null;
  const selectedGroup = selectedIds && selectedIds.length > 1 ? pinned.filter((x) => selectedIds.includes(x.id)) : null;
  const contentW = width - spacing.lg * 2;
  const cardW = (contentW - GAP) / 2;

  const header = (
    <View style={s.header}>
      <Text style={t.display} accessibilityRole="header">
        Places
      </Text>
      <View style={{ flexDirection: 'row', gap: spacing.sm }}>
        <IconButton icon="search" label="Search places" variant="glass" active={searchOpen} onPress={() => setSearchOpen((v) => !v)} testID="places-search-toggle" />
        <IconButton icon="settings" label="Settings" variant="glass" onPress={() => router.push('/settings')} testID="places-settings" />
      </View>
    </View>
  );

  if (!loading && !albumsAll.length) {
    return (
      <SafeAreaView style={s.safe} edges={['top', 'left', 'right']} testID="map-screen">
        {header}
        <EmptyState
          testID="map-empty"
          image={<Image source={brandImages.mapEmpty} style={{ width: 200, height: 200 }} contentFit="contain" accessibilityLabel="Map illustration" />}
          title="No places yet"
          body="Every photo with a location becomes a pin here, grouped into an album per place."
          action={<Button label="Open camera" icon="camera" arrow onPress={() => router.push('/camera')} testID="places-open-camera" />}
        />
      </SafeAreaView>
    );
  }

  const map = Maps ? (
    <NativePlacesMap mapRef={mapRef} points={pinned} selectedId={selectedId} onSelect={setSelectedId} mapStyle={p.mapStyle} />
  ) : (
    <TileMap
      points={pinned.map((x) => ({ id: x.id, latitude: x.fix!.latitude, longitude: x.fix!.longitude, thumb: x.kind === 'photo' ? x.thumbUri ?? x.uri : null }))}
      width={contentW}
      height={MAP_H}
      style={p.mapStyle}
      selectedId={selectedId}
      onSelect={setSelectedIds}
      onDragChange={setMapDragging}
      testID="map-web-fallback"
    />
  );

  return (
    <SafeAreaView style={s.safe} edges={['left', 'right']} testID="map-screen">
      <FlatList
        data={albums}
        keyExtractor={(a) => a.name}
        numColumns={2}
        scrollEnabled={!mapDragging}
        columnWrapperStyle={{ gap: GAP, paddingHorizontal: spacing.lg }}
        contentContainerStyle={{ paddingTop: insets.top, paddingBottom: TAB_BAR_SPACE, gap: GAP }}
        showsVerticalScrollIndicator={false}
        bounces={false}
        overScrollMode="never"
        ListHeaderComponent={
          <View style={{ gap: spacing.md, marginBottom: spacing.xs }}>
            {header}
            {searchOpen || query ? (
              <Animated.View entering={FadeIn.duration(180)} style={{ paddingHorizontal: spacing.lg }}>
                <Glass style={s.search}>
                  <Icon name="search" size={19} color={c.textMuted} />
                  <TextInput
                    value={query}
                    onChangeText={setQuery}
                    placeholder="Search a city, street or place"
                    placeholderTextColor={c.textFaint}
                    selectionColor={c.highlight}
                    style={s.searchInput}
                    accessibilityLabel="Search places"
                    autoFocus={searchOpen && !query}
                    testID="places-search"
                  />
                  {query ? (
                    <Pressable onPress={() => setQuery('')} accessibilityRole="button" accessibilityLabel="Clear search" hitSlop={10}>
                      <Icon name="close" size={18} color={c.textMuted} />
                    </Pressable>
                  ) : null}
                </Glass>
              </Animated.View>
            ) : null}
            <View style={[s.mapCard, { marginHorizontal: spacing.lg, height: MAP_H }]}>
              {pinned.length ? map : <View style={[StyleSheet.absoluteFill, { alignItems: 'center', justifyContent: 'center' }]}><Text style={t.caption}>No pins match.</Text></View>}
              {selectedGroup ? (
                <Animated.View entering={FadeInDown.springify().damping(20).stiffness(240)} exiting={FadeOutDown.duration(140)} style={s.dock}>
                  <ClusterStrip items={selectedGroup} onOpen={(id) => router.push(`/media/${id}`)} />
                </Animated.View>
              ) : selected ? (
                <Animated.View entering={FadeInDown.springify().damping(20).stiffness(240)} exiting={FadeOutDown.duration(140)} style={s.dock}>
                  <PinPreview item={selected} onOpen={() => router.push(`/media/${selected.id}`)} />
                </Animated.View>
              ) : null}
            </View>
            <View style={s.sectionHead}>
              <Text style={t.heading}>Albums</Text>
              <Text style={t.caption}>{albums.length} {albums.length === 1 ? 'place' : 'places'}</Text>
            </View>
          </View>
        }
        renderItem={({ item, index }) => (
          <Animated.View entering={FadeIn.duration(220).delay(stagger(index, 40, 8))}>
            <AlbumCard album={item} w={cardW} onPress={() => router.navigate({ pathname: '/(tabs)', params: { place: item.name } })} range={dateRange(item)} />
          </Animated.View>
        )}
      />
    </SafeAreaView>
  );
}

function AlbumCard({ album, w, onPress, range }: { album: PlaceAlbum; w: number; onPress: () => void; range: string }) {
  const s = useStyles(makeStyles);
  const cover = album.cover;
  return (
    <PressableScale scaleTo={pressScale.tile} onPress={onPress} accessibilityRole="button" accessibilityLabel={`${album.name}, ${album.items.length} captures`} testID={`place-album-${album.name}`} style={[s.album, { width: w, height: w * 1.18 }]}>
      {cover && cover.kind === 'photo' ? (
        <Image source={{ uri: cover.thumbUri ?? cover.uri }} style={StyleSheet.absoluteFill} contentFit="cover" recyclingKey={album.name} transition={150} accessibilityLabel={`Photo from ${album.name}`} />
      ) : (
        <View style={[StyleSheet.absoluteFill, { backgroundColor: '#24242A' }]} />
      )}
      <View style={s.albumShade} />
      <Glass style={s.albumCount} material="thin" tint="dark" shadow={false}>
        <Text style={s.albumCountText}>{album.items.length}</Text>
      </Glass>
      <View style={s.albumText}>
        <Text style={s.albumName} numberOfLines={2}>
          {album.name}
        </Text>
        <Text style={s.albumMeta} numberOfLines={1}>
          {range}
        </Text>
      </View>
    </PressableScale>
  );
}

function PinPreview({ item, onOpen }: { item: Capture; onOpen: () => void }) {
  const { t } = useTheme();
  const s = useStyles(makeStyles);
  const place = describePlace(item);
  return (
    <Glass style={s.preview} material="thick">
      {item.kind === 'photo' ? (
        <Image source={{ uri: item.thumbUri ?? item.uri }} style={s.previewImg} contentFit="cover" accessibilityLabel={`Photo at ${place.primary}`} />
      ) : (
        <View style={[s.previewImg, { alignItems: 'center', justifyContent: 'center' }]}>
          <Icon name="play" />
        </View>
      )}
      <View style={{ flex: 1, gap: 2 }}>
        <Text style={t.label} numberOfLines={2}>
          {place.primary}
        </Text>
        <Text style={t.caption}>{formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)}</Text>
      </View>
      <Button label="Open" compact onPress={onOpen} testID={`map-pin-open-${item.id}`} />
    </Glass>
  );
}

/** Several photos under one pin: a scrollable strip, tap one to open it. */
function ClusterStrip({ items, onOpen }: { items: Capture[]; onOpen: (id: string) => void }) {
  const { t } = useTheme();
  const s = useStyles(makeStyles);
  return (
    <Glass style={[s.preview, { flexDirection: 'column', alignItems: 'stretch' }]} material="thick">
      <Text style={[t.label, { paddingHorizontal: spacing.xs }]}>
        {items.length} photos at {describePlace(items[0]).primary}
      </Text>
      <FlatList
        horizontal
        data={items}
        keyExtractor={(x) => x.id}
        showsHorizontalScrollIndicator={false}
        contentContainerStyle={{ gap: 8 }}
        renderItem={({ item }) => (
          <PressableScale scaleTo={pressScale.tile} onPress={() => onOpen(item.id)} accessibilityRole="button" accessibilityLabel={`Open photo from ${formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)}`} testID={`cluster-${item.id}`}>
            <Image source={{ uri: item.thumbUri ?? item.uri }} style={{ width: 72, height: 88, borderRadius: radius.md, backgroundColor: '#222' }} contentFit="cover" />
          </PressableScale>
        )}
      />
    </Glass>
  );
}

function NativePlacesMap({
  mapRef,
  points,
  selectedId,
  onSelect,
  mapStyle,
}: {
  mapRef: React.RefObject<InstanceType<MapsModule['default']> | null>;
  points: Capture[];
  selectedId: string | null;
  onSelect: (id: string | null) => void;
  mapStyle: 'standard' | 'topo' | 'satellite';
}) {
  const { c } = useTheme();
  const s = useStyles(makeStyles);
  if (!Maps) return null;
  const { default: MapView, Marker } = Maps;
  const first = points[0].fix!;
  const fit = () =>
    mapRef.current?.fitToCoordinates(
      points.map((x) => ({ latitude: x.fix!.latitude, longitude: x.fix!.longitude })),
      { edgePadding: { top: 60, right: 50, bottom: 110, left: 50 }, animated: true },
    );
  return (
    <MapView
      ref={mapRef}
      style={StyleSheet.absoluteFill}
      initialRegion={{ latitude: first.latitude, longitude: first.longitude, latitudeDelta: 0.05, longitudeDelta: 0.05 }}
      onMapReady={fit}
      onPress={() => onSelect(null)}
      mapType={mapStyle === 'satellite' ? 'hybrid' : mapStyle === 'topo' ? 'terrain' : 'standard'}
      userInterfaceStyle={c.scheme}>
      {points.map((x) => (
        <Marker
          key={x.id}
          coordinate={{ latitude: x.fix!.latitude, longitude: x.fix!.longitude }}
          onPress={(e) => {
            e.stopPropagation();
            onSelect(x.id);
          }}
          accessibilityLabel={describePlace(x).primary}>
          <View style={[s.marker, x.id === selectedId && s.markerSelected]}>
            {x.kind === 'photo' ? <Image source={{ uri: x.thumbUri ?? x.uri }} style={s.markerImg} contentFit="cover" /> : <Icon name="play" size={14} color="#FFFFFF" />}
          </View>
        </Marker>
      ))}
    </MapView>
  );
}

const makeStyles = (c: Palette) => ({
  safe: { flex: 1, backgroundColor: c.background },
  header: { flexDirection: 'row' as const, alignItems: 'center' as const, justifyContent: 'space-between' as const, paddingHorizontal: spacing.lg, minHeight: 72 },
  search: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.md, paddingHorizontal: spacing.lg, minHeight: 50, borderRadius: radius.pill },
  searchInput: { flex: 1, color: c.text, fontFamily: fonts.body, fontSize: 16, paddingVertical: spacing.sm },
  mapCard: { borderRadius: radius.xl, overflow: 'hidden' as const, backgroundColor: c.surfaceVariant },
  dock: { position: 'absolute' as const, left: spacing.sm, right: spacing.sm, bottom: spacing.sm },
  preview: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.md, padding: spacing.sm, borderRadius: radius.lg },
  previewImg: { width: 56, height: 56, borderRadius: radius.md, backgroundColor: c.surfaceVariant },
  sectionHead: { flexDirection: 'row' as const, alignItems: 'baseline' as const, justifyContent: 'space-between' as const, paddingHorizontal: spacing.lg, marginTop: spacing.sm },
  album: { borderRadius: 22, overflow: 'hidden' as const, backgroundColor: c.surfaceVariant, justifyContent: 'flex-end' as const },
  albumShade: { ...StyleSheet.absoluteFill, backgroundColor: 'rgba(0,0,0,0.22)' },
  albumCount: { position: 'absolute' as const, top: 10, right: 10, minWidth: 30, height: 26, borderRadius: 13, paddingHorizontal: 8, alignItems: 'center' as const, justifyContent: 'center' as const },
  albumCountText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 12 },
  albumText: { padding: spacing.md, gap: 2 },
  albumName: { color: '#FFFFFF', fontFamily: fonts.heading, fontSize: 17, letterSpacing: -0.3, textShadowColor: 'rgba(0,0,0,0.5)', textShadowRadius: 6 },
  albumMeta: { color: 'rgba(255,255,255,0.82)', fontFamily: fonts.body, fontSize: 12 },
  marker: { width: 40, height: 40, borderRadius: 20, borderWidth: 2.5, borderColor: '#FFFFFF', backgroundColor: c.surfaceVariant, overflow: 'hidden' as const, alignItems: 'center' as const, justifyContent: 'center' as const },
  markerSelected: { borderColor: c.highlight, transform: [{ scale: 1.2 }] },
  markerImg: { width: '100%' as const, height: '100%' as const },
});
