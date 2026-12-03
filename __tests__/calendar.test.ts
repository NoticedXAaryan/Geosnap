import { buildCalendar, captureDayKey, filterCaptures } from '../lib/captures';
import type { Capture } from '../lib/types';

const cap = (id: string, iso: string, tz = 330): Capture => ({
  schema: 2, id, kind: 'photo', uri: `u-${id}`, stampedUri: null, capturedAt: iso, tzOffsetMinutes: tz,
  fix: null, fixStatus: 'none', fixAgeMs: null, place: null, override: null, note: '', category: null, albumAssetId: null,
});

describe('calendar', () => {
  const list = [
    cap('a', '2026-11-29T04:00:00.000Z'),
    cap('b', '2026-11-29T02:00:00.000Z'),
    cap('c', '2026-11-03T10:00:00.000Z'),
    cap('d', '2026-10-31T20:00:00.000Z'), // 01:30 on Nov 1 in +05:30
  ];

  it('keys days in capture-local time', () => {
    expect(captureDayKey(list[3])).toBe('2026-11-01');
  });
  it('builds months newest first with Monday-start padding and covers', () => {
    const months = buildCalendar(list);
    expect(months.map((m) => m.key)).toEqual(['2026-11']);
    const nov = months[0];
    expect(nov.leading).toBe(6); // 1 Nov 2026 is a Sunday
    expect(nov.days).toHaveLength(30);
    expect(nov.days[28]).toMatchObject({ day: 29, count: 2, cover: list[0] });
    expect(nov.days[0]).toMatchObject({ day: 1, count: 1 });
    expect(nov.days[1]).toMatchObject({ day: 2, count: 0, cover: null });
  });
  it('filters captures to one day', () => {
    expect(filterCaptures(list, { day: '2026-11-29' }).map((c) => c.id)).toEqual(['a', 'b']);
  });
});

describe('calendar range', () => {
  const { buildCalendar: build, monthRange } = jest.requireActual('../lib/captures') as typeof import('../lib/captures');
  it('lists every month in the range, oldest first, including empty ones', () => {
    const months = build([], { from: '2026-10', to: '2027-01' });
    expect(months.map((m) => m.key)).toEqual(['2026-10', '2026-11', '2026-12', '2027-01']);
    expect(months[2].days.every((d) => d.count === 0)).toBe(true);
  });
  it('spans 12 months back (or the first capture) to 3 months ahead', () => {
    const now = new Date('2026-11-29T10:00:00Z');
    expect(monthRange([], now)).toEqual({ from: '2025-11', to: '2027-02' });
    const old = [{ capturedAt: '2024-03-02T10:00:00.000Z', tzOffsetMinutes: 0 }] as never[];
    expect(monthRange(old, now).from).toBe('2024-03');
  });
});

describe('places as albums', () => {
  const { groupByPlace, filterCaptures: filter } = jest.requireActual('../lib/captures') as typeof import('../lib/captures');
  const mk = (id: string, iso: string, city: string | null, label = city ?? 'x'): Capture => ({
    ...cap(id, iso),
    fix: { latitude: 18.5, longitude: 73.8, accuracy: 10, altitude: null, timestamp: iso },
    fixStatus: 'fresh',
    place: city ? { label, address: `${label}, India`, city, source: 'nominatim', resolvedAt: iso, forLatitude: 18.5, forLongitude: 73.8 } : null,
  });
  const list = [mk('a', '2026-11-29T04:00:00.000Z', 'Pune'), mk('b', '2026-11-20T04:00:00.000Z', 'Pune'), mk('c', '2026-10-02T04:00:00.000Z', 'Mumbai'), mk('d', '2026-10-01T04:00:00.000Z', null)];
  it('groups by city, biggest first, with cover, count and date range', () => {
    const albums = groupByPlace(list);
    expect(albums.map((a) => [a.name, a.items.length])).toEqual([['Pune', 2], ['Mumbai', 1], ['Unnamed spot', 1]]);
    expect(albums[0].cover?.id).toBe('a');
    expect(albums[0].from).toBe('2026-11-20T04:00:00.000Z');
    expect(albums[0].to).toBe('2026-11-29T04:00:00.000Z');
  });
  it('filters captures to one place album', () => {
    expect(filter(list, { place: 'Pune' }).map((x) => x.id)).toEqual(['a', 'b']);
  });
});
