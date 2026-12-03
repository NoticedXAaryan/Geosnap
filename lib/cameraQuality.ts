/**
 * Pick the best still-photo size from expo-camera's getAvailablePictureSizesAsync().
 * - iOS returns session presets ("Photo", "High", "3840x2160", …); "Photo" is the
 *   full-resolution still preset.
 * - Android returns "WxH" strings. Prefer the largest 4:3 size (the sensor's
 *   native shape, so nothing is cropped), else the largest overall.
 */
export function pickBestPictureSize(sizes: string[] | null | undefined, aspect: '4:3' | '16:9' = '4:3'): string | undefined {
  if (!sizes?.length) return undefined;
  if (sizes.includes('Photo')) return 'Photo';

  const parsed = sizes
    .map((s) => {
      const m = /^(\d+)\s*x\s*(\d+)$/i.exec(s.trim());
      if (!m) return null;
      const w = Number(m[1]);
      const h = Number(m[2]);
      return { s, w, h, area: w * h, ratio: Math.max(w, h) / Math.min(w, h) };
    })
    .filter((x): x is NonNullable<typeof x> => !!x && x.area > 0);

  if (!parsed.length) return undefined;
  const target = aspect === '16:9' ? 16 / 9 : 4 / 3;
  const matching = parsed.filter((p) => Math.abs(p.ratio - target) < 0.02);
  const pool = matching.length ? matching : parsed;
  return pool.reduce((best, p) => (p.area > best.area ? p : best)).s;
}

export const ULTRA_WIDE_LENS = 'AVCaptureDeviceTypeBuiltInUltraWideCamera';

/** Map a pinch distance change to a new zoom value in [0, 1]. */
export function pinchZoom(baseZoom: number, startDistance: number, distance: number): number {
  if (startDistance <= 0) return baseZoom;
  const next = baseZoom + (distance - startDistance) / 600;
  return Math.min(1, Math.max(0, Math.round(next * 100) / 100));
}

/**
 * expo-camera's `zoom` is a 0–1 fraction of the device's maximum zoom, and there is no API for the real ratio.
 * Zoom buttons assume a typical 10× digital maximum, so “2×” is close on most phones but not exact.
 */
export const MAX_ZOOM_RATIO = 10;
export const ZOOM_PRESETS = [1, 2, 5] as const;

export function zoomForRatio(ratio: number): number {
  const z = (ratio - 1) / (MAX_ZOOM_RATIO - 1);
  return Math.min(1, Math.max(0, z));
}

export function ratioForZoom(zoom: number): number {
  return 1 + Math.min(1, Math.max(0, zoom)) * (MAX_ZOOM_RATIO - 1);
}

export function formatZoom(ratio: number): string {
  const r = Math.round(ratio * 10) / 10;
  return `${Number.isInteger(r) ? r.toFixed(0) : r.toFixed(1)}×`;
}
