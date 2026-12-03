import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import { Platform } from 'react-native';

import { persistFile } from './media';

const isWeb = Platform.OS === 'web';
export const THUMB_WIDTH = 480;

/** Centre crop that turns a w×h image into the target aspect (width / height). Pure, for tests. */
export function centreCrop(w: number, h: number, aspect: number): { originX: number; originY: number; width: number; height: number } {
  if (w <= 0 || h <= 0 || aspect <= 0) return { originX: 0, originY: 0, width: Math.max(0, w), height: Math.max(0, h) };
  if (w / h > aspect) {
    const width = Math.round(h * aspect);
    return { originX: Math.round((w - width) / 2), originY: 0, width, height: h };
  }
  const height = Math.round(w / aspect);
  return { originX: 0, originY: Math.round((h - height) / 2), width: w, height };
}

/**
 * Small JPEG for grids and the calendar, so low-end phones never decode 12 MP originals while scrolling.
 * Returns null on web (no file system) or if the image can't be read.
 */
export async function makeThumbnail(uri: string, id: string): Promise<string | null> {
  if (isWeb) return null;
  try {
    const rendered = await ImageManipulator.manipulate(uri).resize({ width: THUMB_WIDTH }).renderAsync();
    const out = await rendered.saveAsync({ compress: 0.78, format: SaveFormat.JPEG });
    return await persistFile(out.uri, `${id}_thumb`, 'jpg');
  } catch {
    return null;
  }
}

/** Crop a just-taken photo to a frame the sensor can't shoot natively (1:1). Keeps full quality. */
export async function cropToAspect(uri: string, w: number, h: number, aspect: number): Promise<{ uri: string; width: number; height: number }> {
  if (isWeb) return { uri, width: w, height: h };
  const rect = centreCrop(w, h, aspect);
  const rendered = await ImageManipulator.manipulate(uri).crop(rect).renderAsync();
  const out = await rendered.saveAsync({ compress: 1, format: SaveFormat.JPEG });
  return { uri: out.uri, width: out.width, height: out.height };
}
