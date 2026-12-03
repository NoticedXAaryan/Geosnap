import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { useMemo, useRef } from 'react';
import { FlatList, Pressable, Text, useWindowDimensions, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { Button, IconButton } from '@/components/ui';
import { useCaptures } from '@/context/CapturesContext';
import { useTheme } from '@/context/ThemeContext';
import { buildCalendar, type CalendarDay, type CalendarMonth, monthRange } from '@/lib/captures';
import { fonts, radius, spacing } from '@/lib/theme';

const WEEKDAYS = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
const GAP = 6;
const TITLE_H = 30;
const MONTH_GAP = 28;

/** Calendar (docs/ui-reference #03): scroll through past and upcoming months; days with captures show their photo. */
export default function CalendarScreen() {
  const { captures } = useCaptures();
  const router = useRouter();
  const { width } = useWindowDimensions();
  const { c, t } = useTheme();
  const list = useRef<FlatList<CalendarMonth>>(null);

  const now = new Date();
  const currentKey = now.toISOString().slice(0, 7);
  const todayKey = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  const months = useMemo(() => buildCalendar(captures, monthRange(captures)), [captures]);
  const contentW = Math.min(width, 640) - spacing.lg * 2;
  const cell = (contentW - GAP * 6) / 7;

  // Exact heights so the list can open on the current month without measuring.
  const layout = useMemo(() => {
    let offset = 0;
    return months.map((m) => {
      const rows = Math.ceil((m.leading + m.days.length) / 7);
      const length = TITLE_H + spacing.sm + rows * cell + (rows - 1) * GAP + MONTH_GAP;
      const item = { length, offset };
      offset += length;
      return item;
    });
  }, [months, cell]);
  const startIndex = Math.max(0, months.findIndex((m) => m.key === currentKey));

  const open = (d: CalendarDay) => router.navigate({ pathname: '/(tabs)', params: { day: d.key } });
  const close = () => (router.canGoBack() ? router.back() : router.replace('/(tabs)'));
  const total = captures.length;

  return (
    <SafeAreaView style={{ flex: 1, backgroundColor: c.background }} edges={['top', 'left', 'right', 'bottom']} testID="calendar-screen">
      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: spacing.lg, paddingVertical: spacing.sm, minHeight: 72 }}>
        <View style={{ flexShrink: 1 }}>
          <Text style={t.display} accessibilityRole="header">
            Calendar
          </Text>
          <Text style={t.caption}>{total ? 'Tap a day with a photo to open it' : 'Days you shoot on light up here'}</Text>
        </View>
        <View style={{ flexDirection: 'row', gap: spacing.sm }}>
          <Button label="Today" variant="tonal" compact onPress={() => list.current?.scrollToIndex({ index: startIndex, animated: true })} testID="calendar-today" />
          <IconButton icon="close" label="Close calendar" variant="glass" onPress={close} testID="calendar-close" />
        </View>
      </View>
      <View style={{ flexDirection: 'row', gap: GAP, paddingHorizontal: spacing.lg, paddingBottom: spacing.sm, alignSelf: 'center', width: contentW + spacing.lg * 2 }}>
        {WEEKDAYS.map((w, i) => (
          <Text key={`${w}${i}`} style={[t.overline, { width: cell, textAlign: 'center', color: i >= 5 ? c.textFaint : c.textMuted }]}>
            {w}
          </Text>
        ))}
      </View>
      <FlatList
        ref={list}
        data={months}
        keyExtractor={(m) => m.key}
        initialScrollIndex={startIndex}
        getItemLayout={(_, index) => ({ ...layout[index], index })}
        initialNumToRender={4}
        windowSize={5}
        showsVerticalScrollIndicator={false}
        bounces={false}
        overScrollMode="never"
        contentContainerStyle={{ paddingHorizontal: spacing.lg, paddingBottom: spacing.xxl, alignSelf: 'center', width: contentW + spacing.lg * 2 }}
        renderItem={({ item: m, index }) => (
          <View style={{ height: layout[index].length }} testID={`calendar-month-${m.key}`}>
            <Text style={[t.heading, { height: TITLE_H, color: m.key === currentKey ? c.highlight : c.text }]}>{m.title}</Text>
            <View style={{ height: spacing.sm }} />
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: GAP }}>
              {Array.from({ length: m.leading }).map((_, i) => (
                <View key={`pad${i}`} style={{ width: cell, height: cell }} />
              ))}
              {m.days.map((d) => {
                const isToday = d.key === todayKey;
                const future = d.key > todayKey;
                return (
                  <Pressable
                    key={d.key}
                    disabled={!d.count}
                    onPress={() => open(d)}
                    accessibilityRole="button"
                    accessibilityState={{ disabled: !d.count }}
                    accessibilityLabel={`${m.title} ${d.day}: ${d.count ? `${d.count} ${d.count === 1 ? 'capture' : 'captures'}` : 'nothing'}`}
                    testID={`calendar-day-${d.key}`}
                    style={({ pressed }) => ({
                      width: cell,
                      height: cell,
                      borderRadius: radius.md,
                      overflow: 'hidden',
                      backgroundColor: d.count ? c.surfaceVariant : future ? 'transparent' : c.surface,
                      borderWidth: isToday ? 2 : future ? 1 : 0,
                      borderColor: isToday ? c.highlight : c.border,
                      opacity: pressed ? 0.8 : 1,
                      alignItems: 'center',
                      justifyContent: d.count ? 'flex-end' : 'center',
                    })}>
                    {d.cover && d.cover.kind === 'photo' ? (
                      <Image
                        source={{ uri: d.cover.thumbUri ?? d.cover.uri }}
                        style={{ position: 'absolute', width: '100%', height: '100%' }}
                        contentFit="cover"
                        recyclingKey={d.key}
                        accessibilityLabel={`Photo from ${m.title} ${d.day}`}
                      />
                    ) : null}
                    <Text
                      style={{
                        fontFamily: d.count || isToday ? fonts.label : fonts.body,
                        fontSize: 12.5,
                        marginBottom: d.count ? 3 : 0,
                        color: d.count ? '#FFFFFF' : isToday ? c.highlight : c.textFaint,
                        textShadowColor: d.count ? 'rgba(0,0,0,0.85)' : 'transparent',
                        textShadowRadius: 3,
                      }}>
                      {d.day}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </View>
        )}
      />
    </SafeAreaView>
  );
}
