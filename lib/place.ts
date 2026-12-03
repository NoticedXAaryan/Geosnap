import { PRECISE_ACCURACY_M, type PermissionState, classifyFix } from './fix';
import { formatAccuracy, formatLatLng } from './geo';
import type { Capture, DistanceUnit, LocationFix, ResolvedPlace } from './types';

export type PlaceKind = 'edited' | 'matched' | 'near' | 'coordinates' | 'hidden' | 'none';

export type PlaceDisplay = {
  kind: PlaceKind;
  /** Main line: place name or coordinates. */
  primary: string;
  /** Detail line: full address or explanation; may be empty. */
  secondary: string;
  /** Whether coordinates may be shown anywhere for this capture. */
  locationVisible: boolean;
};

/** Is the place label specific enough to state without "Near"? */
function isPrecise(fix: LocationFix | null, fresh: boolean): boolean {
  return !!fix && fresh && fix.accuracy != null && fix.accuracy <= PRECISE_ACCURACY_M;
}

export function describePlace(
  capture: Pick<Capture, 'fix' | 'fixStatus' | 'place' | 'override'>,
): PlaceDisplay {
  const { fix, place, override, fixStatus } = capture;

  if (override?.kind === 'hidden') {
    return { kind: 'hidden', primary: 'Location hidden', secondary: '', locationVisible: false };
  }
  if (override?.kind === 'custom') {
    return {
      kind: 'edited',
      primary: override.label,
      secondary: fix ? formatLatLng(fix) : '',
      locationVisible: true,
    };
  }
  if (!fix) {
    const why =
      fixStatus === 'denied' ? 'Location permission was off' : 'No GPS fix at capture time';
    return { kind: 'none', primary: 'No location', secondary: why, locationVisible: false };
  }
  if (override?.kind === 'coordinates' || !place) {
    return {
      kind: 'coordinates',
      primary: formatLatLng(fix),
      secondary: place && override?.kind !== 'coordinates' ? place.address : '',
      locationVisible: true,
    };
  }
  const precise = isPrecise(fix, fixStatus === 'fresh');
  return {
    kind: precise ? 'matched' : 'near',
    primary: precise ? place.label : `Near ${place.label}`,
    secondary: place.address,
    locationVisible: true,
  };
}

/** One-line description of the measurement quality, for details screens. */
export function describeFix(
  capture: Pick<Capture, 'fix' | 'fixStatus' | 'fixAgeMs'>,
  units: DistanceUnit,
): string {
  const { fix, fixStatus, fixAgeMs } = capture;
  if (!fix) return fixStatus === 'denied' ? 'Permission off' : 'No fix';
  const parts: string[] = [];
  parts.push(formatAccuracy(fix.accuracy, units) ?? 'Accuracy unknown');
  if (fixStatus === 'stale') {
    parts.push(fixAgeMs != null ? `fix ${formatAge(fixAgeMs)} old` : 'fix age unknown');
  } else {
    parts.push('fresh fix');
  }
  return parts.join(' · ');
}

export function formatAge(ms: number): string {
  const s = Math.round(ms / 1000);
  if (s < 60) return `${s}s`;
  const m = Math.round(s / 60);
  return `${m} min`;
}

export type ChipStatus = 'getting' | 'ready' | 'near' | 'coords' | 'stale' | 'off' | 'unavailable';

/** Short status shown on the camera. Never blocks capture. */
export function buildCameraChip(input: {
  permission: PermissionState;
  fix: LocationFix | null;
  place: ResolvedPlace | null;
  error: string | null;
  units: DistanceUnit;
  now: number;
}): { status: ChipStatus; label: string } {
  const { permission, fix, place, error, units, now } = input;
  if (permission === 'denied') return { status: 'off', label: 'Location off' };
  const cls = classifyFix(fix, now);
  if (cls === 'none') {
    if (error) return { status: 'unavailable', label: 'Location unavailable' };
    return { status: 'getting', label: 'Getting location…' };
  }
  if (cls === 'expired') return { status: 'unavailable', label: 'Waiting for GPS…' };
  const acc = formatAccuracy(fix?.accuracy, units);
  const accSuffix = acc ? ` · ${acc}` : '';
  if (cls === 'stale') {
    return { status: 'stale', label: `GPS updated ${formatAge(now - Date.parse(fix!.timestamp))} ago` };
  }
  if (!place) return { status: 'coords', label: `Finding address…${accSuffix}` };
  const precise = fix?.accuracy != null && fix.accuracy <= PRECISE_ACCURACY_M;
  return precise
    ? { status: 'ready', label: `${place.label}${accSuffix}` }
    : { status: 'near', label: `Near ${place.label}${accSuffix}` };
}

/** Format capture time in the zone it was captured in. */
export function formatCaptureTime(
  iso: string,
  tzOffsetMinutes?: number,
  opts: { date?: boolean; time?: boolean; hour12?: boolean } = { date: true, time: true },
): string {
  const t = Date.parse(iso);
  if (Number.isNaN(t)) return iso;
  // Shift into capture-local wall time, then format as UTC so device zone is ignored.
  const offset = typeof tzOffsetMinutes === 'number' ? tzOffsetMinutes : -new Date(t).getTimezoneOffset();
  const local = new Date(t + offset * 60_000);
  const fmt: Intl.DateTimeFormatOptions = { timeZone: 'UTC' };
  if (opts.date !== false) {
    fmt.year = 'numeric';
    fmt.month = 'short';
    fmt.day = 'numeric';
  }
  if (opts.time !== false) {
    fmt.hour = '2-digit';
    fmt.minute = '2-digit';
    if (typeof opts.hour12 === 'boolean') fmt.hour12 = opts.hour12;
  }
  return local.toLocaleString(undefined, fmt);
}

/** "2026-11-23T14:05:00+05:30" — the local wall time with its offset. */
export function toLocalIso(iso: string, tzOffsetMinutes: number): string {
  const t = Date.parse(iso);
  if (Number.isNaN(t)) return iso;
  const local = new Date(t + tzOffsetMinutes * 60_000).toISOString().slice(0, 19);
  const sign = tzOffsetMinutes >= 0 ? '+' : '-';
  const abs = Math.abs(tzOffsetMinutes);
  const hh = String(Math.floor(abs / 60)).padStart(2, '0');
  const mm = String(abs % 60).padStart(2, '0');
  return `${local}${sign}${hh}:${mm}`;
}

/** Day key in capture-local time, for grouping: "2026-11-23". */
export function captureDayKey(iso: string, tzOffsetMinutes: number): string {
  return toLocalIso(iso, tzOffsetMinutes).slice(0, 10);
}
