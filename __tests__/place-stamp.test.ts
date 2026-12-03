import { buildGpsExif, formatAccuracy, formatLatLng, haversineMeters, isValidCoordinates } from '../lib/geo';
import { buildCameraChip, captureDayKey, describePlace, toLocalIso } from '../lib/place';
import { buildStamp } from '../lib/stamp';
import type { Capture, LocationFix, ResolvedPlace } from '../lib/types';

const NOW = Date.parse('2026-11-23T10:00:00.000Z');
const fix: LocationFix = { latitude: 18.5204, longitude: 73.8567, accuracy: 12, altitude: null, timestamp: new Date(NOW - 2000).toISOString() };
const place: ResolvedPlace = {
  label: 'MG Road, Pune',
  address: 'MG Road, Camp, Pune, Maharashtra, India',
  source: 'nominatim',
  resolvedAt: new Date(NOW).toISOString(),
  forLatitude: 18.5204,
  forLongitude: 73.8567,
};
const base: Pick<Capture, 'fix' | 'fixStatus' | 'place' | 'override' | 'capturedAt' | 'tzOffsetMinutes'> = {
  fix,
  fixStatus: 'fresh',
  place,
  override: null,
  capturedAt: '2026-11-23T08:30:00.000Z',
  tzOffsetMinutes: 330,
};
const opts = { style: 'pill' as const, units: 'metric' as const, showCoordinates: true, showTime: true };

describe('geo', () => {
  it('validates coordinates', () => {
    expect(isValidCoordinates({ latitude: 18.5, longitude: 73.8 })).toBe(true);
    expect(isValidCoordinates({ latitude: 91, longitude: 0 })).toBe(false);
    expect(isValidCoordinates({ latitude: NaN, longitude: 0 })).toBe(false);
  });
  it('computes haversine distance', () => {
    // Pune → Mumbai ≈ 120 km
    const d = haversineMeters({ latitude: 18.5204, longitude: 73.8567 }, { latitude: 19.076, longitude: 72.8777 });
    expect(d).toBeGreaterThan(115_000);
    expect(d).toBeLessThan(125_000);
  });
  it('formats hemispheres and accuracy', () => {
    expect(formatLatLng({ latitude: -33.8688, longitude: -151.2093 }, 2)).toBe('33.87° S, 151.21° W');
    expect(formatAccuracy(12)).toBe('±12 m');
    expect(formatAccuracy(30, 'imperial')).toBe('±98 ft');
    expect(formatAccuracy(null)).toBeNull();
  });
  it('builds GPS EXIF with refs', () => {
    expect(buildGpsExif({ latitude: -1.5, longitude: -2.5, altitude: -3 })).toEqual({
      GPSLatitude: 1.5,
      GPSLatitudeRef: 'S',
      GPSLongitude: 2.5,
      GPSLongitudeRef: 'W',
      GPSAltitude: 3,
      GPSAltitudeRef: 1,
    });
  });
});

describe('describePlace', () => {
  it('states the place for a fresh, precise fix', () => {
    expect(describePlace(base)).toMatchObject({ kind: 'matched', primary: 'MG Road, Pune' });
  });
  it('says "Near" when accuracy is poor', () => {
    expect(describePlace({ ...base, fix: { ...fix, accuracy: 80 } }).primary).toBe('Near MG Road, Pune');
  });
  it('says "Near" when accuracy is unknown', () => {
    expect(describePlace({ ...base, fix: { ...fix, accuracy: null } }).kind).toBe('near');
  });
  it('says "Near" for a stale fix even if accurate', () => {
    expect(describePlace({ ...base, fixStatus: 'stale' }).kind).toBe('near');
  });
  it('prefers a manual correction and keeps the measured fix', () => {
    const d = describePlace({ ...base, override: { kind: 'custom', label: 'Site B gate', editedAt: 'x' } });
    expect(d).toMatchObject({ kind: 'edited', primary: 'Site B gate' });
    expect(d.secondary).toContain('18.52040');
  });
  it('supports coordinates-only and hidden', () => {
    expect(describePlace({ ...base, override: { kind: 'coordinates', editedAt: 'x' } }).primary).toBe('18.52040° N, 73.85670° E');
    expect(describePlace({ ...base, override: { kind: 'hidden', editedAt: 'x' } })).toMatchObject({ kind: 'hidden', locationVisible: false });
  });
  it('falls back to coordinates while the place is pending (offline)', () => {
    expect(describePlace({ ...base, place: null }).kind).toBe('coordinates');
  });
  it('explains missing location', () => {
    expect(describePlace({ ...base, fix: null, place: null, fixStatus: 'denied' }).secondary).toMatch(/permission/i);
  });
});

describe('buildStamp', () => {
  it('includes place, coordinates and capture-local time', () => {
    const s = buildStamp(base, opts);
    expect(s.title).toBe('MG Road, Pune');
    expect(s.lines[0]).toContain('±12 m');
    expect(s.lines[1]).toMatch(/14:00|2:00/); // 08:30Z + 5:30
  });
  it('never puts coordinates on the image when location is hidden', () => {
    const s = buildStamp({ ...base, override: { kind: 'hidden', editedAt: 'x' } }, opts);
    expect([s.title, ...s.lines].join(' ')).not.toMatch(/18\.52|73\.85|MG Road/);
  });
  it('respects field toggles', () => {
    const s = buildStamp(base, { ...opts, showCoordinates: false, showTime: false });
    expect(s).toEqual({ title: 'MG Road, Pune', lines: [] });
  });
  it('compacts into one line', () => {
    const s = buildStamp(base, { ...opts, style: 'compact' });
    expect(s.lines).toEqual([]);
    expect(s.title.split(' · ').length).toBe(3);
  });
});

describe('camera chip', () => {
  const input = { permission: 'granted' as const, fix, place, error: null, units: 'metric' as const, now: NOW };
  it('shows the place with accuracy', () => {
    expect(buildCameraChip(input)).toEqual({ status: 'ready', label: 'MG Road, Pune · ±12 m' });
  });
  it('reports getting / off / stale / pending', () => {
    expect(buildCameraChip({ ...input, fix: null }).status).toBe('getting');
    expect(buildCameraChip({ ...input, permission: 'denied' }).label).toBe('Location off');
    expect(buildCameraChip({ ...input, fix: { ...fix, timestamp: new Date(NOW - 60_000).toISOString() } }).status).toBe('stale');
    expect(buildCameraChip({ ...input, place: null }).label).toBe('Finding address… · ±12 m');
  });
});

describe('time zones', () => {
  it('keeps the capture-local wall time with offset', () => {
    expect(toLocalIso('2026-11-23T20:00:00.000Z', 330)).toBe('2026-11-24T01:30:00+05:30');
    expect(toLocalIso('2026-11-23T02:00:00.000Z', -300)).toBe('2026-11-22T21:00:00-05:00');
    expect(captureDayKey('2026-11-23T20:00:00.000Z', 330)).toBe('2026-11-24');
  });
});

describe('describeFix', () => {
  const { describeFix } = jest.requireActual('../lib/place') as typeof import('../lib/place');
  it('never calls a fix of unknown age fresh', () => {
    expect(describeFix({ fix, fixStatus: 'stale', fixAgeMs: null }, 'metric')).toBe('±12 m · fix age unknown');
    expect(describeFix({ fix, fixStatus: 'stale', fixAgeMs: 90_000 }, 'metric')).toBe('±12 m · fix 2 min old');
    expect(describeFix({ fix, fixStatus: 'fresh', fixAgeMs: 1000 }, 'metric')).toBe('±12 m · fresh fix');
  });
});
