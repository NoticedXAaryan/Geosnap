import { Image } from 'expo-image';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { useEffect, useMemo, useState } from 'react';
import { Alert, Platform, Pressable, ScrollView, SectionList, Text, TextInput, useWindowDimensions, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import Animated, { FadeIn, FadeInDown, useAnimatedStyle, useSharedValue, withRepeat, withTiming } from 'react-native-reanimated';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';

import { Glass } from '@/components/Glass';
import { PressableScale } from '@/components/Pressable3D';
import { pressScale, stagger, timing } from '@/lib/motion';

import { Icon } from '@/components/Icon';
import { Banner, Button, Chip, EmptyState, IconButton } from '@/components/ui';
import { useCaptures } from '@/context/CapturesContext';
import { useStyles, useTheme } from '@/context/ThemeContext';
import { brandImages } from '@/lib/assets';
import { CATEGORY_LABELS, type CaptureFilter, chunk, filterCaptures, groupByDay } from '@/lib/captures';
import { exportCapturesCsv } from '@/lib/exportCsv';
import { notify } from '@/lib/notify';
import { describePlace, formatCaptureTime } from '@/lib/place';
import { fonts, type Palette, radius, spacing, TAB_BAR_SPACE } from '@/lib/theme';
import { CATEGORIES, type Capture } from '@/lib/types';

const GAP = 6;
const SIDE = 12;

type FilterKey = 'all' | 'photo' | 'video' | (typeof CATEGORIES)[number];

function toFilter(key: FilterKey, query: string, day?: string, place?: string): CaptureFilter {
  const base: CaptureFilter = { query, day, place };
  if (key === 'photo' || key === 'video') return { ...base, kind: key };
  if (key === 'all') return base;
  return { ...base, category: key };
}

function formatDuration(ms?: number): string {
  if (!ms) return '';
  const s = Math.round(ms / 1000);
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

/** Photos home (docs/ui-reference #03): big title, glass circle actions, day groups of rounded portrait tiles. */
export default function PhotosScreen() {
  const { captures, loading, storageError, remove } = useCaptures();
  const router = useRouter();
  const params = useLocalSearchParams<{ day?: string; place?: string }>();
  const day = typeof params.day === 'string' && params.day ? params.day : undefined;
  const placeFilter = typeof params.place === 'string' && params.place ? params.place : undefined;
  const { width } = useWindowDimensions();
  const { c, t } = useTheme();
  const s = useStyles(makeStyles);
  const [query, setQuery] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [filterKey, setFilterKey] = useState<FilterKey>('all');
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [selectMode, setSelectMode] = useState(false);
  const [busy, setBusy] = useState(false);
  const insets = useSafeAreaInsets();
  const HEADER_H = 76;

  const columns = width >= 700 ? 6 : width >= 520 ? 5 : width >= 370 ? 4 : 3;
  const tileW = (width - SIDE * 2 - GAP * (columns - 1)) / columns;
  const tileH = tileW * 1.28;
  const selecting = selectMode || selected.size > 0;

  const visible = useMemo(() => filterCaptures(captures, toFilter(filterKey, query, day, placeFilter)), [captures, filterKey, query, day, placeFilter]);
  const sections = useMemo(() => groupByDay(visible).map((d) => ({ ...d, data: chunk(d.items, columns) })), [visible, columns]);
  const counts = useMemo(() => {
    const m: Record<string, number> = { all: captures.length, photo: 0, video: 0 };
    for (const x of captures) {
      m[x.kind] += 1;
      if (x.category) m[x.category] = (m[x.category] ?? 0) + 1;
    }
    return m;
  }, [captures]);

  const endSelection = () => {
    setSelected(new Set());
    setSelectMode(false);
  };
  const toggle = (id: string) =>
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  const exportList = async (list: Capture[]) => {
    if (!list.length) return;
    setBusy(true);
    try {
      await exportCapturesCsv(list);
    } catch (e) {
      notify('Export failed', e instanceof Error ? e.message : 'Could not export records.');
    } finally {
      setBusy(false);
    }
  };

  const deleteSelected = () => {
    const ids = [...selected];
    const run = async () => {
      setBusy(true);
      try {
        for (const id of ids) await remove(id);
        endSelection();
      } finally {
        setBusy(false);
      }
    };
    const msg = `${ids.length} ${ids.length === 1 ? 'item' : 'items'} will be removed from GeoSnap. Copies already in your phone’s album are kept.`;
    if (Platform.OS === 'web') {
      if (window.confirm(`Delete?\n\n${msg}`)) void run();
      return;
    }
    Alert.alert('Delete?', msg, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete', style: 'destructive', onPress: () => void run() },
    ]);
  };

  const filters: { key: FilterKey; label: string }[] = [
    { key: 'all' as FilterKey, label: 'All' },
    { key: 'photo' as FilterKey, label: 'Photos' },
    { key: 'video' as FilterKey, label: 'Videos' },
    ...CATEGORIES.map((k) => ({ key: k as FilterKey, label: CATEGORY_LABELS[k] })),
  ].filter((f) => f.key === 'all' || (counts[f.key] ?? 0) > 0);

  const header = selecting ? (
    <View style={s.header}>
      <View style={s.row}>
        <IconButton icon="close" label="Done selecting" variant="glass" onPress={endSelection} testID="gallery-clear-selection" />
        <Text style={t.title}>{selected.size ? `${selected.size} selected` : 'Select'}</Text>
      </View>
      <View style={s.row}>
        <Button
          label={selected.size === visible.length && visible.length ? 'None' : 'All'}
          variant="tonal"
          compact
          onPress={() => setSelected(selected.size === visible.length ? new Set() : new Set(visible.map((x) => x.id)))}
          testID="gallery-select-all"
        />
        <IconButton icon="export" label="Export selected as CSV" variant="glass" onPress={() => void exportList(captures.filter((x) => selected.has(x.id)))} disabled={busy || !selected.size} testID="gallery-export-selected" />
        <IconButton icon="trash" label="Delete selected" variant="glass" color={c.danger} onPress={deleteSelected} disabled={busy || !selected.size} testID="gallery-delete-selected" />
      </View>
    </View>
  ) : (
    <View style={s.header}>
      <Text style={t.display} accessibilityRole="header">
        Photos
      </Text>
      <View style={s.row}>
        {captures.length ? (
          <>
            <IconButton icon="search" label="Search" variant="glass" onPress={() => setSearchOpen((v) => !v)} active={searchOpen} testID="gallery-search-toggle" />
          </>
        ) : null}
        <IconButton icon="calendar" label="Calendar" variant="glass" onPress={() => router.push('/calendar')} testID="open-calendar" />
        <IconButton icon="settings" label="Settings" variant="glass" onPress={() => router.push('/settings')} testID="open-settings" />
      </View>
    </View>
  );

  return (
    <SafeAreaView style={s.safe} edges={['left', 'right']} testID="gallery-screen">
      {selecting ? <View style={[s.pinned, { paddingTop: insets.top, backgroundColor: c.background }]}>{header}</View> : null}
      {!loading && captures.length === 0 ? <View style={{ paddingTop: insets.top }}>{header}</View> : null}
      {loading ? (
        <SkeletonGrid top={HEADER_H + insets.top} cols={columns} w={tileW} h={tileH} />
      ) : captures.length === 0 ? (
        <EmptyState
          testID="gallery-empty"
          image={<Image source={brandImages.galleryEmpty} style={{ width: 210, height: 210 }} contentFit="contain" accessibilityLabel="Envelope with a photo and a map pin" />}
          title="Your photos will show up here"
          body="Every capture keeps where and when it was taken. Take your first one."
          action={<Button label="Open camera" icon="camera" arrow onPress={() => router.push('/camera')} testID="gallery-open-camera" />}
        />
      ) : (
        <AnimatedSectionList
          sections={sections}
          keyExtractor={(row) => row.map((x) => x.id).join('|')}
          stickySectionHeadersEnabled={false}
          bounces={false}
          overScrollMode="never"
          initialNumToRender={8}
          windowSize={9}
          contentContainerStyle={{ paddingTop: selecting ? HEADER_H + insets.top : insets.top, paddingBottom: TAB_BAR_SPACE }}
          ListHeaderComponent={
            <View style={{ gap: spacing.md, paddingBottom: spacing.xs }}>
              {selecting ? null : header}
              {storageError ? (
                <View style={{ paddingHorizontal: spacing.lg }}>
                  <Banner tone="danger" text={`Storage problem: ${storageError}`} />
                </View>
              ) : null}
              {searchOpen || query ? (
                <Glass style={s.search}>
                  <Icon name="search" size={19} color={c.textMuted} />
                  <TextInput
                    value={query}
                    onChangeText={setQuery}
                    placeholder="Search places, notes, addresses"
                    placeholderTextColor={c.textFaint}
                    selectionColor={c.highlight}
                    style={s.searchInput}
                    accessibilityLabel="Search captures"
                    returnKeyType="search"
                    autoFocus={searchOpen && !query}
                    testID="gallery-search"
                  />
                  {query ? (
                    <Pressable onPress={() => setQuery('')} accessibilityRole="button" accessibilityLabel="Clear search" hitSlop={10}>
                      <Icon name="close" size={18} color={c.textMuted} />
                    </Pressable>
                  ) : null}
                </Glass>
              ) : null}
              {placeFilter ? (
                <View style={{ paddingHorizontal: spacing.lg, flexDirection: 'row' }}>
                  <Chip label={`${placeFilter} · clear`} selected icon="pin" onPress={() => router.setParams({ place: '' })} testID="gallery-place-filter" />
                </View>
              ) : null}
              {day ? (
                <View style={{ paddingHorizontal: spacing.lg, flexDirection: 'row' }}>
                  <Chip label={`Day ${day} · clear`} selected icon="calendar" onPress={() => router.setParams({ day: '' })} testID="gallery-day-filter" />
                </View>
              ) : null}
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={s.filters}>
                {filters.map((f) => (
                  <Chip key={f.key} label={f.label} count={counts[f.key] ?? 0} selected={filterKey === f.key} onPress={() => setFilterKey(f.key)} testID={`gallery-filter-${f.key}`} />
                ))}
              </ScrollView>
              {visible.length === 0 ? <Text style={[t.caption, { textAlign: 'center', marginTop: spacing.xxl }]}>Nothing matches. Try another search or filter.</Text> : null}
            </View>
          }
          renderSectionHeader={({ section }) => (
            <Animated.View entering={FadeInDown.duration(240)} style={s.sectionHeader}>
              <Text style={t.heading}>{section.title}</Text>
              <Text style={t.caption}>{section.subtitle}</Text>
            </Animated.View>
          )}
          renderItem={({ item: row, index }) => (
            <Animated.View entering={FadeIn.duration(220).delay(stagger(index, 40, 6))} style={{ flexDirection: 'row', gap: GAP, marginBottom: GAP, paddingHorizontal: SIDE }}>
              {row.map((item) => (
                <Tile
                  key={item.id}
                  item={item}
                  w={tileW}
                  h={tileH}
                  selecting={selecting}
                  selected={selected.has(item.id)}
                  onPress={() => (selecting ? toggle(item.id) : router.push(`/media/${item.id}`))}
                  onLongPress={() => toggle(item.id)}
                />
              ))}
            </Animated.View>
          )}
        />
      )}
      <LinearGradient
        pointerEvents="none"
        colors={[c.background, c.scheme === 'dark' ? 'rgba(12,12,14,0.72)' : 'rgba(246,246,244,0.72)', 'transparent']}
        locations={[0, 0.55, 1]}
        style={[s.topFade, { height: insets.top + 28 }]}
      />
    </SafeAreaView>
  );
}

function Tile({ item, w, h, selecting, selected, onPress, onLongPress }: { item: Capture; w: number; h: number; selecting: boolean; selected: boolean; onPress: () => void; onLongPress: () => void }) {
  const { c } = useTheme();
  const s = useStyles(makeStyles);
  const place = describePlace(item);
  return (
    <PressableScale
      scaleTo={pressScale.tile}
      style={[{ width: w, height: h, borderRadius: radius.thumb, overflow: 'hidden', backgroundColor: c.surfaceVariant }, selected && { opacity: 0.75 }]}
      onPress={onPress}
      onLongPress={onLongPress}
      delayLongPress={300}
      accessibilityRole="button"
      accessibilityState={{ selected }}
      accessibilityLabel={`${item.kind}, ${place.primary}, ${formatCaptureTime(item.capturedAt, item.tzOffsetMinutes)}`}
      accessibilityHint={selecting ? 'Toggles selection' : 'Opens the capture. Long press to select.'}
      testID={`gallery-item-${item.id}`}>
      {item.kind === 'photo' ? (
        <Image source={{ uri: item.thumbUri ?? item.uri }} style={{ width: '100%', height: '100%' }} contentFit="cover" recyclingKey={item.id} transition={150} accessibilityLabel={`Photo at ${place.primary}`} />
      ) : (
        <View style={{ flex: 1, backgroundColor: '#1d1d21', alignItems: 'center', justifyContent: 'center' }}>
          <Icon name="video" size={24} color="#FFFFFF" />
        </View>
      )}
      {item.kind === 'video' ? (
        <View style={s.badge} pointerEvents="none">
          <Icon name="play" size={10} color="#FFFFFF" />
          <Text style={s.badgeText}>{formatDuration(item.durationMs)}</Text>
        </View>
      ) : null}
      {item.pendingStamp ? (
        <View style={[s.badge, { top: undefined, bottom: 6, right: undefined, left: 6 }]} pointerEvents="none">
          <Text style={s.badgeText}>Saving…</Text>
        </View>
      ) : null}
      {selecting ? (
        <View style={s.check} pointerEvents="none">
          <Icon name={selected ? 'checkCircle' : 'circle'} size={22} color={selected ? c.highlight : '#FFFFFF'} />
        </View>
      ) : null}
    </PressableScale>
  );
}

const AnimatedSectionList = Animated.createAnimatedComponent(SectionList<Capture[], { key: string; title: string; subtitle: string; items: Capture[] }>);

/** Loading state: the grid's shape, gently breathing, so the layout never jumps when photos arrive. */
function SkeletonGrid({ top, cols, w, h }: { top: number; cols: number; w: number; h: number }) {
  const { c } = useTheme();
  const pulse = useSharedValue(0.5);
  useEffect(() => {
    pulse.value = withRepeat(withTiming(1, { ...timing.screen, duration: 900 }), -1, true);
  }, [pulse]);
  const style = useAnimatedStyle(() => ({ opacity: pulse.value }));
  return (
    <Animated.View style={[{ paddingTop: top + 64, paddingHorizontal: SIDE, flexDirection: 'row', flexWrap: 'wrap', gap: GAP }, style]} accessibilityLabel="Loading photos" testID="gallery-loading">
      {Array.from({ length: cols * 4 }).map((_, i) => (
        <View key={i} style={{ width: w, height: h, borderRadius: radius.thumb, backgroundColor: c.surfaceVariant }} />
      ))}
    </Animated.View>
  );
}

const makeStyles = (c: Palette) => ({
  safe: { flex: 1, backgroundColor: c.background },
  pinned: { position: 'absolute' as const, top: 0, left: 0, right: 0, zIndex: 20 },
  topFade: { position: 'absolute' as const, top: 0, left: 0, right: 0, zIndex: 15 },
  header: {
    minHeight: 72,
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    justifyContent: 'space-between' as const,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.sm,
  },
  row: { flexDirection: 'row' as const, alignItems: 'center' as const, gap: spacing.sm },
  search: {
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: spacing.md,
    marginHorizontal: spacing.lg,
    paddingHorizontal: spacing.lg,
    minHeight: 50,
    borderRadius: radius.pill,
  },
  searchInput: { flex: 1, color: c.text, fontFamily: fonts.body, fontSize: 16, paddingVertical: spacing.sm },
  filters: { gap: spacing.sm, paddingHorizontal: spacing.lg },
  sectionHeader: { paddingHorizontal: spacing.lg, paddingTop: spacing.lg, paddingBottom: spacing.sm, gap: 2 },
  badge: {
    position: 'absolute' as const,
    top: 6,
    right: 6,
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: 3,
    backgroundColor: 'rgba(0,0,0,0.55)',
    borderRadius: radius.pill,
    paddingHorizontal: 7,
    paddingVertical: 3,
  },
  badgeText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 10.5 },
  check: { position: 'absolute' as const, top: 6, left: 6 },
});
