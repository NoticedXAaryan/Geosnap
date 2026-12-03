import { formatAccuracy, formatLatLng, formatLatLngDms } from './geo';
import { describePlace, formatCaptureTime } from './place';
import type { Capture, DistanceUnit, OverlayPosition, OverlayStyle } from './types';

export type StampContent = {
  /** Place line (may be empty when location is hidden and time is off). */
  title: string;
  /** Extra lines: coordinates, time. */
  lines: string[];
  /** Map card only: the point for the mini map (absent when the location is hidden or coordinates-only). */
  map?: { latitude: number; longitude: number };
  /** Map card only. */
  weather?: { tempC: number; humidity: number; windKmh: number; code: number };
  /** Size multiplier chosen in Settings (renderers multiply their scale by it). */
  scale?: number;
};

const SIZE_SCALE = { small: 0.85, medium: 1, large: 1.2 } as const;

export function formatGmtOffset(minutes: number): string {
  const sign = minutes < 0 ? '-' : '+';
  const m = Math.abs(minutes);
  return `GMT ${sign}${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
}

export type StampOptions = {
  style: OverlayStyle;
  units: DistanceUnit;
  showCoordinates: boolean;
  showTime: boolean;
  coordFormat?: 'decimal' | 'dms';
  timeFormat?: 'auto' | '12h' | '24h';
  stampSize?: 'small' | 'medium' | 'large';
};

function timeOpts(f?: StampOptions['timeFormat']) {
  return f === '12h' ? { hour12: true } : f === '24h' ? { hour12: false } : {};
}

/**
 * Build the structured stamp from a capture. Respects "hidden" and
 * "coordinates only" choices so private data never ends up in the image.
 */
export function buildStamp(
  capture: Pick<Capture, 'fix' | 'fixStatus' | 'place' | 'override' | 'capturedAt' | 'tzOffsetMinutes'> & Partial<Pick<Capture, 'weather'>>,
  opts: StampOptions,
): StampContent {
  const place = describePlace(capture);
  if (opts.style === 'map') return withScale(buildMapStamp(capture, place, opts), opts);
  const lines: string[] = [];

  let title = place.primary;
  if (place.kind === 'hidden') title = '';

  if (opts.showCoordinates && place.locationVisible && capture.fix && place.kind !== 'coordinates') {
    const acc = formatAccuracy(capture.fix.accuracy, opts.units);
    const ll = opts.coordFormat === 'dms' ? formatLatLngDms(capture.fix) : formatLatLng(capture.fix);
    lines.push(acc ? `${ll}  ${acc}` : ll);
  }
  if (opts.showTime) {
    lines.push(formatCaptureTime(capture.capturedAt, capture.tzOffsetMinutes, { date: true, time: true, ...timeOpts(opts.timeFormat) }));
  }

  if (opts.style === 'bold') title = title.toUpperCase();
  if (opts.style === 'compact') {
    return withScale({ title: [title, ...lines].filter(Boolean).join(' · '), lines: [] }, opts);
  }
  if (!title && lines.length) {
    return withScale({ title: lines[0], lines: lines.slice(1) }, opts);
  }
  return withScale({ title, lines }, opts);
}

function withScale(content: StampContent, opts: StampOptions): StampContent {
  const k = SIZE_SCALE[opts.stampSize ?? 'medium'];
  return k === 1 ? content : { ...content, scale: k };
}

export function stampIsEmpty(stamp: StampContent): boolean {
  return !stamp.title && stamp.lines.length === 0;
}

export function overlayAlign(position: OverlayPosition): 'flex-start' | 'center' | 'flex-end' {
  switch (position) {
    case 'bottom-left':
      return 'flex-start';
    case 'bottom-right':
      return 'flex-end';
    default:
      return 'center';
  }
}

/** GPS map card (docs/ui-reference #07): full address, "Lat … Long …", time with GMT offset, map point, weather. */
function buildMapStamp(
  capture: Pick<Capture, 'fix' | 'capturedAt' | 'tzOffsetMinutes' | 'place'> & Partial<Pick<Capture, 'weather'>>,
  place: ReturnType<typeof describePlace>,
  opts: StampOptions,
): StampContent {
  const lines: string[] = [];
  const visible = place.kind !== 'hidden' && place.locationVisible;
  let title = '';
  if (place.kind === 'edited') title = place.primary;
  else if (place.kind !== 'hidden') title = capture.place?.address || place.primary;
  // Without an address the title already is the coordinates; don't repeat them.
  const titleIsCoords = !capture.place && place.kind !== 'edited';
  if (opts.showCoordinates && visible && capture.fix && !titleIsCoords) {
    lines.push(opts.coordFormat === 'dms' ? formatLatLngDms(capture.fix) : `Lat ${capture.fix.latitude.toFixed(6)}° Long ${capture.fix.longitude.toFixed(6)}°`);
  }
  if (opts.showTime) {
    const offset = typeof capture.tzOffsetMinutes === 'number' ? capture.tzOffsetMinutes : 0;
    lines.push(`${formatCaptureTime(capture.capturedAt, capture.tzOffsetMinutes, { date: true, time: true, ...timeOpts(opts.timeFormat) })} ${formatGmtOffset(offset)}`);
  }
  if (!title && lines.length) {
    title = lines[0];
    lines.shift();
  }
  const content: StampContent = { title, lines };
  if (visible && capture.fix) content.map = { latitude: capture.fix.latitude, longitude: capture.fix.longitude };
  if (capture.weather) content.weather = capture.weather;
  return content;
}
