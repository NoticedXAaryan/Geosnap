import { StyleSheet, Text, View, type ViewStyle } from 'react-native';

import { overlayAlign, stampIsEmpty, type StampContent } from '@/lib/stamp';
import { fonts } from '@/lib/theme';
import { MapStamp } from './MapStamp';
import type { OverlayPosition, OverlayStyle } from '@/lib/types';

const CORAL = '#FF8A6E';
const WHITE = '#FFFFFF';

/**
 * The geotag stamp. Rendered from structured content (never a picture of text),
 * with an opaque backing so it stays readable on any photo.
 * `scale` lets the same stamp size proportionally to the photo it sits on.
 */
export function GeotagStamp({
  content,
  styleName = 'pill',
  position = 'bottom-left',
  scale = 1,
  showMap = true,
  testID = 'geotag-stamp',
}: {
  content: StampContent;
  styleName?: OverlayStyle;
  position?: OverlayPosition;
  scale?: number;
  /** Map card: load OpenStreetMap tiles (off when online lookups are off). */
  showMap?: boolean;
  testID?: string;
}) {
  if (stampIsEmpty(content)) return null;
  if (styleName === 'map') {
    const coords = content.lines.find((l) => l.includes('°'));
    const time = content.lines.find((l) => l !== coords);
    return (
      <MapStamp
        address={content.title}
        coords={coords}
        time={time}
        latitude={content.map?.latitude}
        longitude={content.map?.longitude}
        weather={content.weather}
        width={360 * scale * (content.scale ?? 1)}
        showMap={showMap}
        testID={testID}
      />
    );
  }
  const s = Math.max(0.6, Math.min(scale * (content.scale ?? 1), 3.4));
  const titleSize = (styleName === 'compact' ? 11 : styleName === 'bold' ? 15 : 13) * s;
  const lineSize = 10.5 * s;
  const pad = 10 * s;

  return (
    <View
      pointerEvents="none"
      style={[styles.wrap, { alignItems: overlayAlign(position), left: 12 * s, right: 12 * s, bottom: 12 * s }]}
      testID={testID}
      accessibilityRole="image"
      accessibilityLabel={[content.title, ...content.lines].join(', ')}>
      <View
        style={[
          styles.base,
          variant(styleName, s),
          { paddingHorizontal: pad * 1.2, paddingVertical: pad * 0.75 },
        ]}>
        {styleName === 'card' ? <View style={[styles.cardBar, { width: 3 * s, marginRight: 8 * s }]} /> : null}
        <View style={{ flexShrink: 1 }}>
          {content.title ? (
            <Text
              style={[
                styles.title,
                { fontSize: titleSize, lineHeight: titleSize * 1.3 },
                styleName === 'bold' && { letterSpacing: 0.6 * s },
                styleName === 'minimal' && styles.shadow,
              ]}
              numberOfLines={styleName === 'compact' ? 2 : 3}>
              {content.title}
            </Text>
          ) : null}
          {content.lines.map((line) => (
            <Text
              key={line}
              style={[
                styles.line,
                { fontSize: lineSize, lineHeight: lineSize * 1.45 },
                styleName === 'minimal' && styles.shadow,
              ]}
              numberOfLines={1}>
              {line}
            </Text>
          ))}
        </View>
      </View>
    </View>
  );
}

function variant(styleName: OverlayStyle, s: number): ViewStyle {
  switch (styleName) {
    case 'minimal':
      return { backgroundColor: 'transparent' };
    case 'bold':
      return {
        backgroundColor: 'rgba(0,0,0,0.85)',
        borderRadius: 6 * s,
        borderLeftWidth: 3 * s,
        borderLeftColor: CORAL,
      };
    case 'compact':
      return { backgroundColor: 'rgba(20,10,12,0.8)', borderRadius: 6 * s };
    case 'card':
      return {
        backgroundColor: 'rgba(110,26,40,0.92)',
        borderRadius: 12 * s,
      };
    case 'pill':
    default:
      return { backgroundColor: 'rgba(20,10,12,0.66)', borderRadius: 18 * s };
  }
}

const styles = StyleSheet.create({
  wrap: { position: 'absolute' },
  base: { maxWidth: '94%', flexDirection: 'row', alignItems: 'stretch' },
  cardBar: { backgroundColor: CORAL, borderRadius: 2 },
  title: { color: WHITE, fontFamily: fonts.label },
  line: { color: 'rgba(255,255,255,0.86)', fontFamily: fonts.metadata },
  shadow: { textShadowColor: 'rgba(0,0,0,0.9)', textShadowRadius: 4, textShadowOffset: { width: 0, height: 1 } },
});
