import { Image } from 'expo-image';
import { type ComponentRef, forwardRef } from 'react';
import { StyleSheet, View } from 'react-native';

import type { StampContent } from '@/lib/stamp';
import type { OverlayPosition, OverlayStyle } from '@/lib/types';
import { GeotagStamp } from './GeotagStamp';

/** Reference width the stamp is designed at; it scales with the photo box. */
const STAMP_BASE_WIDTH = 360;

/**
 * A photo at its true aspect ratio with the stamp on top. The same view is
 * captured to produce the stamped file, so preview and output always match.
 */
export type StampedPhotoRef = ComponentRef<typeof View>;

export const StampedPhoto = forwardRef<
  StampedPhotoRef,
  {
    uri: string;
    aspectRatio: number;
    boxWidth: number;
    maxHeight?: number;
    stamp: StampContent | null;
    styleName: OverlayStyle;
    position: OverlayPosition;
    showMap?: boolean;
    onLoad?: () => void;
  }
>(function StampedPhoto({ uri, aspectRatio, boxWidth, maxHeight, stamp, styleName, position, showMap = true, onLoad }, ref) {
  let width = boxWidth;
  let height = boxWidth / aspectRatio;
  if (maxHeight && height > maxHeight) {
    height = maxHeight;
    width = maxHeight * aspectRatio;
  }
  return (
    <View ref={ref} collapsable={false} style={[styles.box, { width, height }]}>
      <Image source={{ uri }} style={StyleSheet.absoluteFill} contentFit="cover" onLoad={onLoad} accessibilityLabel="Photo" />
      {stamp ? (
        <GeotagStamp
          content={stamp}
          styleName={styleName}
          showMap={showMap}
          position={position}
          scale={width / STAMP_BASE_WIDTH}
        />
      ) : null}
    </View>
  );
});

const styles = StyleSheet.create({
  box: { backgroundColor: '#1C1213', overflow: 'hidden', alignSelf: 'center' },
});
