import { isValidCoordinates } from './geo';
import { describePlace } from './place';
import type {
  Capture,
  Category,
  LegacyCapturedMedia,
  MediaKind,
  ResolvedPlace,
} from './types';
import { CATEGORIES } from './types';

export function createCaptureId(): string {
  return `cap_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`;
}

function isLegacy(x: unknown): x is LegacyCapturedMedia {
  return !!x && typeof x === 'object' && 'geotag' in x && !('schema' in x);
}

function isCapture(x: unknown): x is Capture {
  return !!x && typeof x === 'object' && (x as Capture).schema === 2 && typeof (x as Capture).id === 'string';
}

/**
 * Convert a v1 record. Preserves ID, URI and overlay text. v1 wrote 0,0 with
 * source "offline" when there was no fix — that becomes "no location".
 */
export function migrateLegacy(item: LegacyCapturedMedia): Capture {
  const g = item.geotag;
  const c = g?.coordinates;
  const noFix =
    !isValidCoordinates(c) ||
    (c.latitude === 0 && c.longitude === 0) ||
    g.address === 'Location unavailable';
  const capturedAt = item.createdAt || g?.capturedAt || new Date(0).toISOString();

  const place: ResolvedPlace | null =
    !noFix && g.source !== 'offline' && g.address
      ? {
          label: [g.city, g.region].filter(Boolean).join(', ') || g.address.split(',').slice(0, 2).join(','),
          address: g.address,
          city: g.city,
          region: g.region,
          country: g.country,
          source: g.source,
          resolvedAt: g.capturedAt ?? capturedAt,
          forLatitude: c.latitude,
          forLongitude: c.longitude,
        }
      : null;

  return {
    schema: 2,
    id: item.id,
    kind: item.kind === 'video' ? 'video' : 'photo',
    uri: item.uri,
    stampedUri: null,
    width: item.width || undefined,
    height: item.height || undefined,
    durationMs: item.durationMs,
    capturedAt,
    tzOffsetMinutes: -new Date(capturedAt).getTimezoneOffset(),
    fix: noFix
      ? null
      : {
          latitude: c.latitude,
          longitude: c.longitude,
          accuracy: typeof c.accuracy === 'number' ? c.accuracy : null,
          altitude: typeof c.altitude === 'number' ? c.altitude : null,
          timestamp: g.capturedAt ?? capturedAt,
        },
    // v1 did not record fix age; treat as stale so we never over-claim precision.
    fixStatus: noFix ? 'none' : 'stale',
    fixAgeMs: null,
    place,
    override: null,
    note: '',
    category: null,
    albumAssetId: item.albumAssetId ?? null,
    legacyOverlayText: item.overlayText,
  };
}

/** Parse whatever is in storage into valid v2 captures. Idempotent. */
export function normalizeStored(raw: unknown): { captures: Capture[]; migrated: number; dropped: number } {
  if (!Array.isArray(raw)) return { captures: [], migrated: 0, dropped: 0 };
  const seen = new Set<string>();
  const captures: Capture[] = [];
  let migrated = 0;
  let dropped = 0;
  for (const item of raw) {
    let cap: Capture | null = null;
    try {
      if (isCapture(item)) cap = item;
      else if (isLegacy(item)) {
        cap = migrateLegacy(item);
        migrated += 1;
      }
    } catch {
      cap = null;
    }
    if (!cap || !cap.uri || seen.has(cap.id)) {
      dropped += 1;
      continue;
    }
    seen.add(cap.id);
    captures.push(cap);
  }
  captures.sort((a, b) => b.capturedAt.localeCompare(a.capturedAt));
  return { captures, migrated, dropped };
}

export type CaptureFilter = {
  query?: string;
  /** Capture-local day, YYYY-MM-DD. */
  day?: string;
  /** Place album name (see groupByPlace). */
  place?: string;
  category?: Category | 'all' | 'uncategorized';
  kind?: MediaKind | 'all';
};

export function searchableText(c: Capture): string {
  const place = describePlace(c);
  return [place.primary, place.secondary, c.note, c.category ?? '', c.place?.address ?? '']
    .join(' ')
    .toLowerCase();
}

export function filterCaptures(captures: Capture[], filter: CaptureFilter): Capture[] {
  const q = filter.query?.trim().toLowerCase();
  const terms = q ? q.split(/\s+/) : [];
  return captures.filter((c) => {
    if (filter.day && captureDayKey(c) !== filter.day) return false;
    if (filter.place && placeAlbumName(c) !== filter.place) return false;
    if (filter.kind && filter.kind !== 'all' && c.kind !== filter.kind) return false;
    if (filter.category === 'uncategorized' && c.category) return false;
    if (filter.category && filter.category !== 'all' && filter.category !== 'uncategorized' && c.category !== filter.category)
      return false;
    if (terms.length) {
      const text = searchableText(c);
      return terms.every((t) => text.includes(t));
    }
    return true;
  });
}

export function isCategory(x: unknown): x is Category {
  return typeof x === 'string' && (CATEGORIES as readonly string[]).includes(x);
}

export const CATEGORY_LABELS: Record<Category, string> = {
  site: 'Site',
  meeting: 'Meeting',
  receipt: 'Receipt',
  travel: 'Travel',
  personal: 'Personal',
};

/* ---------- Day grouping (gallery sections) ---------- */

export type DaySection = {
  key: string;
  title: string;
  /** Most common place in the day, for the subtitle ("Pune · 4 items"). */
  subtitle: string;
  items: Capture[];
};

/** Day the capture was taken, in the time zone it was taken in (YYYY-MM-DD). */
export function captureDayKey(c: Capture): string {
  const t = Date.parse(c.capturedAt) + c.tzOffsetMinutes * 60_000;
  return new Date(t).toISOString().slice(0, 10);
}
const dayKey = captureDayKey;

function deviceDayKey(d: Date): string {
  const t = d.getTime() - d.getTimezoneOffset() * 60_000;
  return new Date(t).toISOString().slice(0, 10);
}

function placeWord(c: Capture): string | null {
  const p = describePlace(c);
  if (p.kind === 'hidden' || p.kind === 'none' || p.kind === 'coordinates') return null;
  if (p.kind === 'edited') return p.primary;
  return c.place?.city ?? c.place?.label ?? null;
}

/** Group captures (already newest-first) into day sections in capture-local time. */
export function groupByDay(captures: Capture[], now = new Date()): DaySection[] {
  const today = deviceDayKey(now);
  const yesterday = deviceDayKey(new Date(now.getTime() - 86_400_000));
  const map = new Map<string, Capture[]>();
  for (const c of captures) {
    const k = dayKey(c);
    const list = map.get(k);
    if (list) list.push(c);
    else map.set(k, [c]);
  }
  return [...map.entries()].map(([key, items]) => {
    const date = new Date(`${key}T12:00:00Z`);
    const sameYear = key.slice(0, 4) === today.slice(0, 4);
    const title =
      key === today
        ? 'Today'
        : key === yesterday
          ? 'Yesterday'
          : date.toLocaleDateString(undefined, {
              timeZone: 'UTC',
              weekday: 'short',
              day: 'numeric',
              month: 'short',
              ...(sameYear ? {} : { year: 'numeric' }),
            });
    const counts = new Map<string, number>();
    for (const c of items) {
      const w = placeWord(c);
      if (w) counts.set(w, (counts.get(w) ?? 0) + 1);
    }
    const top = [...counts.entries()].sort((a, b) => b[1] - a[1])[0]?.[0];
    const n = `${items.length} ${items.length === 1 ? 'item' : 'items'}`;
    return { key, title, subtitle: top ? `${top} · ${n}` : n, items };
  });
}

/** Split a list into rows of `n` for grid rendering inside a SectionList. */
export function chunk<T>(list: T[], n: number): T[][] {
  const rows: T[][] = [];
  for (let i = 0; i < list.length; i += n) rows.push(list.slice(i, i + n));
  return rows;
}

/* ---------- Calendar (month grid) ---------- */

export type CalendarDay = { key: string; day: number; count: number; cover: Capture | null };
export type CalendarMonth = { key: string; title: string; leading: number; days: CalendarDay[] };

function addMonths(key: string, n: number): string {
  const [y, m] = key.split('-').map(Number);
  const d = new Date(Date.UTC(y, m - 1 + n, 1));
  return d.toISOString().slice(0, 7);
}

/** Calendar span: 12 months back (or the first capture, if older) to 3 months ahead. */
export function monthRange(captures: Pick<Capture, 'capturedAt' | 'tzOffsetMinutes'>[], now = new Date()): { from: string; to: string } {
  const current = now.toISOString().slice(0, 7);
  let from = addMonths(current, -12);
  for (const c of captures) {
    const k = captureDayKey(c as Capture).slice(0, 7);
    if (k < from) from = k;
  }
  return { from, to: addMonths(current, 3) };
}

/**
 * Month grids. Without a range: only months that contain captures, newest first.
 * With a range: every month from `from` to `to` (YYYY-MM), oldest first.
 * Weeks start on Monday; `leading` is the blank cells before day 1.
 */
export function buildCalendar(captures: Capture[], range?: { from: string; to: string }): CalendarMonth[] {
  const byDay = new Map<string, Capture[]>();
  for (const c of captures) {
    const k = captureDayKey(c);
    const list = byDay.get(k);
    if (list) list.push(c);
    else byDay.set(k, [c]);
  }
  let months: string[];
  if (range) {
    months = [];
    for (let k = range.from; k <= range.to && months.length < 600; k = addMonths(k, 1)) months.push(k);
  } else {
    months = [...new Set([...byDay.keys()].map((k) => k.slice(0, 7)))].sort().reverse();
  }
  return months.map((mk) => {
    const [y, m] = mk.split('-').map(Number);
    const first = new Date(Date.UTC(y, m - 1, 1));
    const count = new Date(Date.UTC(y, m, 0)).getUTCDate();
    const leading = (first.getUTCDay() + 6) % 7;
    const days: CalendarDay[] = [];
    for (let d = 1; d <= count; d += 1) {
      const key = `${mk}-${String(d).padStart(2, '0')}`;
      const items = byDay.get(key) ?? [];
      const sorted = [...items].sort((a, b) => b.capturedAt.localeCompare(a.capturedAt));
      days.push({ key, day: d, count: items.length, cover: sorted.find((x) => x.kind === 'photo') ?? sorted[0] ?? null });
    }
    const title = first.toLocaleDateString(undefined, { timeZone: 'UTC', month: 'long', year: 'numeric' });
    return { key: mk, title, leading, days };
  });
}

/* ---------- Places as albums ---------- */

export type PlaceAlbum = { name: string; items: Capture[]; cover: Capture | null; from: string; to: string };

/** Album a capture belongs to: the name the user gave, else the city, else the place label. */
export function placeAlbumName(c: Capture): string {
  const d = describePlace(c);
  if (d.kind === 'edited') return d.primary;
  return c.place?.city ?? c.place?.label ?? 'Unnamed spot';
}

/** Albums of captures with a visible location, biggest first; cover is the newest photo. */
export function groupByPlace(captures: Capture[]): PlaceAlbum[] {
  const map = new Map<string, Capture[]>();
  for (const c of captures) {
    if (!describePlace(c).locationVisible && describePlace(c).kind !== 'none') continue;
    const name = placeAlbumName(c);
    const list = map.get(name);
    if (list) list.push(c);
    else map.set(name, [c]);
  }
  return [...map.entries()]
    .map(([name, items]) => {
      const sorted = [...items].sort((a, b) => b.capturedAt.localeCompare(a.capturedAt));
      return {
        name,
        items: sorted,
        cover: sorted.find((x) => x.kind === 'photo') ?? sorted[0] ?? null,
        from: sorted[sorted.length - 1].capturedAt,
        to: sorted[0].capturedAt,
      };
    })
    .sort((a, b) => b.items.length - a.items.length || b.to.localeCompare(a.to));
}
