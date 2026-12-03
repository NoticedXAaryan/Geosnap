import { filterCaptures, migrateLegacy, normalizeStored } from '../lib/captures';
import { capturesToCsv, csvCell } from '../lib/csv';
import { parseDeviceAddress, parseGoogle, parseNominatim } from '../lib/geocode';
import type { Capture, LegacyCapturedMedia } from '../lib/types';

const coords = { latitude: 18.5204, longitude: 73.8567 };

const legacy = (over: Partial<LegacyCapturedMedia> = {}): LegacyCapturedMedia => ({
  id: 'media_1',
  uri: 'file:///cache/a.jpg',
  kind: 'photo',
  createdAt: '2026-11-19T10:00:00.000Z',
  overlayText: 'MG Road, Pune',
  geotag: {
    coordinates: { latitude: 18.52, longitude: 73.85, accuracy: 18 },
    address: 'MG Road, Pune, Maharashtra, India',
    city: 'Pune',
    region: 'Maharashtra',
    capturedAt: '2026-11-19T10:00:00.000Z',
    source: 'nominatim',
  },
  ...over,
});

const cap = (over: Partial<Capture>): Capture => ({
  schema: 2,
  id: 'c1',
  kind: 'photo',
  uri: 'file:///doc/c1.jpg',
  stampedUri: null,
  capturedAt: '2026-11-23T08:30:00.000Z',
  tzOffsetMinutes: 330,
  fix: { latitude: 18.5204, longitude: 73.8567, accuracy: 10, altitude: null, timestamp: '2026-11-23T08:30:00.000Z' },
  fixStatus: 'fresh',
  fixAgeMs: 1000,
  place: {
    label: 'MG Road, Pune',
    address: 'MG Road, Camp, Pune',
    source: 'nominatim',
    resolvedAt: '2026-11-23T08:30:01.000Z',
    forLatitude: 18.5204,
    forLongitude: 73.8567,
  },
  override: null,
  note: '',
  category: null,
  albumAssetId: null,
  ...over,
});

describe('migration', () => {
  it('preserves id, uri and overlay text', () => {
    const m = migrateLegacy(legacy());
    expect(m).toMatchObject({ schema: 2, id: 'media_1', uri: 'file:///cache/a.jpg', legacyOverlayText: 'MG Road, Pune' });
    expect(m.fix?.accuracy).toBe(18);
    expect(m.fixStatus).toBe('stale'); // age unknown → never over-claim
    expect(m.place?.label).toBe('Pune, Maharashtra');
  });

  it('turns the v1 0,0 placeholder into "no location"', () => {
    const m = migrateLegacy(
      legacy({ geotag: { coordinates: { latitude: 0, longitude: 0, accuracy: null }, address: 'Location unavailable', capturedAt: 'x', source: 'offline' } }),
    );
    expect(m.fix).toBeNull();
    expect(m.place).toBeNull();
    expect(m.fixStatus).toBe('none');
  });

  it('is idempotent and de-duplicates', () => {
    const first = normalizeStored([legacy(), legacy()]);
    expect(first).toMatchObject({ migrated: 2, dropped: 1 });
    const second = normalizeStored(JSON.parse(JSON.stringify(first.captures)));
    expect(second.migrated).toBe(0);
    expect(second.captures).toEqual(first.captures);
  });

  it('survives garbage', () => {
    expect(normalizeStored('nope').captures).toEqual([]);
    expect(normalizeStored([null, 42, { foo: 1 }]).dropped).toBe(3);
  });
});

describe('filterCaptures', () => {
  const list = [
    cap({ id: 'a', note: 'Broken pipe near gate', category: 'site' }),
    cap({ id: 'b', kind: 'video', category: 'meeting' }),
    cap({ id: 'c', override: { kind: 'custom', label: 'Hotel lobby', editedAt: 'x' }, category: 'travel' }),
  ];
  it('searches notes and edited place names, all terms', () => {
    expect(filterCaptures(list, { query: 'pipe gate' }).map((c) => c.id)).toEqual(['a']);
    expect(filterCaptures(list, { query: 'hotel' }).map((c) => c.id)).toEqual(['c']);
  });
  it('filters by kind and category', () => {
    expect(filterCaptures(list, { kind: 'video' }).map((c) => c.id)).toEqual(['b']);
    expect(filterCaptures(list, { category: 'travel' }).map((c) => c.id)).toEqual(['c']);
  });
  it('handles 1,000 captures quickly', () => {
    const many = Array.from({ length: 1000 }, (_, i) => cap({ id: `x${i}`, note: i % 10 === 0 ? 'receipt lunch' : '' }));
    const t = Date.now();
    expect(filterCaptures(many, { query: 'lunch' })).toHaveLength(100);
    expect(Date.now() - t).toBeLessThan(500);
  });
});

describe('csv', () => {
  it('escapes quotes, commas and newlines', () => {
    expect(csvCell('a,b')).toBe('"a,b"');
    expect(csvCell('say "hi"')).toBe('"say ""hi"""');
    expect(csvCell('line1\nline2')).toBe('"line1\nline2"');
  });
  it('neutralises spreadsheet formulas', () => {
    expect(csvCell('=HYPERLINK("http://x")')).toBe(`"'=HYPERLINK(""http://x"")"`);
    expect(csvCell('+1')).toBe("'+1");
    expect(csvCell('@SUM(A1)')).toBe("'@SUM(A1)");
    expect(csvCell(-5)).toBe('-5'); // numbers untouched
  });
  it('omits location for hidden captures', () => {
    const csv = capturesToCsv([cap({ override: { kind: 'hidden', editedAt: 'x' }, note: 'private' })]);
    const row = csv.split('\r\n')[1];
    expect(row).not.toMatch(/18\.52|73\.85|MG Road/);
    expect(row).toContain('private');
  });
  it('writes local time with offset and coordinates', () => {
    const row = capturesToCsv([cap({ category: 'site' })]).split('\r\n')[1];
    expect(row).toContain('2026-11-23T14:00:00+05:30');
    expect(row).toContain('18.520400');
    expect(row).toContain('Site');
  });
});

describe('geocode parsers', () => {
  it('parses Nominatim into street + city', () => {
    const p = parseNominatim(
      {
        display_name: 'MG Road, Camp, Pune, Maharashtra, 411001, India',
        address: { road: 'MG Road', suburb: 'Camp', city: 'Pune', state: 'Maharashtra', country: 'India' },
      },
      coords,
    );
    expect(p).toMatchObject({ label: 'MG Road, Pune', city: 'Pune', source: 'nominatim', forLatitude: 18.5204 });
  });
  it('handles non-Latin names', () => {
    const p = parseNominatim({ display_name: 'शिवाजी नगर, पुणे', address: { suburb: 'शिवाजी नगर', city: 'पुणे' } }, coords);
    expect(p?.label).toBe('शिवाजी नगर, पुणे');
  });
  it('returns null on Nominatim errors', () => {
    expect(parseNominatim({ error: 'Unable to geocode' }, coords)).toBeNull();
  });
  it('parses Google and skips plus codes', () => {
    const p = parseGoogle(
      {
        status: 'OK',
        results: [
          { types: ['plus_code'], formatted_address: 'GV5H+4M Pune' },
          {
            formatted_address: 'MG Rd, Camp, Pune, Maharashtra 411001, India',
            address_components: [
              { long_name: 'MG Road', types: ['route'] },
              { long_name: 'Pune', types: ['locality'] },
              { long_name: 'Maharashtra', types: ['administrative_area_level_1'] },
            ],
          },
        ],
      },
      coords,
    );
    expect(p).toMatchObject({ label: 'MG Road, Pune', region: 'Maharashtra', source: 'google' });
    expect(parseGoogle({ status: 'ZERO_RESULTS' }, coords)).toBeNull();
  });
  it('parses device addresses', () => {
    expect(parseDeviceAddress({ street: 'FC Road', city: 'Pune', region: 'MH' }, coords)?.label).toBe('FC Road, Pune');
    expect(parseDeviceAddress({}, coords)).toBeNull();
  });
});

describe('groupByDay', () => {
  const { groupByDay, chunk } = jest.requireActual('../lib/captures') as typeof import('../lib/captures');
  const now = new Date('2026-11-23T12:00:00.000Z');
  it('groups in capture-local time with friendly titles and top place', () => {
    const list = [
      cap({ id: 'a', capturedAt: '2026-11-23T08:00:00.000Z' }),
      cap({ id: 'b', capturedAt: '2026-11-23T07:00:00.000Z', override: { kind: 'hidden', editedAt: 'x' } }),
      cap({ id: 'c', capturedAt: '2026-11-20T08:00:00.000Z', place: null }),
    ];
    const sections = groupByDay(list, now);
    expect(sections.map((s) => s.items.map((i) => i.id))).toEqual([['a', 'b'], ['c']]);
    expect(sections[0].subtitle).toBe('MG Road, Pune · 2 items');
    expect(sections[1].subtitle).toBe('1 item');
  });
  it('uses the capture time zone, not the device one', () => {
    // 20:00Z on the 22nd is 01:30 on the 23rd in +05:30
    const [s] = groupByDay([cap({ capturedAt: '2026-11-22T20:00:00.000Z', tzOffsetMinutes: 330 })], now);
    expect(s.key).toBe('2026-11-23');
  });
  it('chunks rows', () => {
    expect(chunk([1, 2, 3, 4, 5], 3)).toEqual([[1, 2, 3], [4, 5]]);
  });
});

describe('camera quality', () => {
  const { pickBestPictureSize, pinchZoom } = jest.requireActual('../lib/cameraQuality') as typeof import('../lib/cameraQuality');
  it('prefers the iOS Photo preset', () => {
    expect(pickBestPictureSize(['High', 'Photo', '3840x2160'])).toBe('Photo');
  });
  it('prefers the largest 4:3 size on Android', () => {
    expect(pickBestPictureSize(['1920x1080', '4000x3000', '3264x2448', '4608x2592'])).toBe('4000x3000');
  });
  it('falls back to the largest size or undefined', () => {
    expect(pickBestPictureSize(['1920x1080', '1280x720'])).toBe('1920x1080');
    expect(pickBestPictureSize([])).toBeUndefined();
    expect(pickBestPictureSize(['Medium'])).toBeUndefined();
  });
  it('clamps pinch zoom', () => {
    expect(pinchZoom(0, 100, 400)).toBe(0.5);
    expect(pinchZoom(0.9, 100, 1000)).toBe(1);
    expect(pinchZoom(0.2, 300, 0)).toBe(0);
  });
  it('prefers the largest 16:9 size when the 16:9 frame is chosen', () => {
    const { pickBestPictureSize: pick } = jest.requireActual('../lib/cameraQuality') as typeof import('../lib/cameraQuality');
    expect(pick(['1920x1080', '4000x3000', '4608x2592'], '16:9')).toBe('4608x2592');
    expect(pick(['4000x3000'], '16:9')).toBe('4000x3000');
    expect(pick(['High', 'Photo'], '16:9')).toBe('Photo');
  });
});

describe('zoom presets', () => {
  const { zoomForRatio, ratioForZoom, formatZoom, MAX_ZOOM_RATIO } = jest.requireActual('../lib/cameraQuality') as typeof import('../lib/cameraQuality');
  it('maps 1x to no zoom and the maximum ratio to 1', () => {
    expect(zoomForRatio(1)).toBe(0);
    expect(zoomForRatio(MAX_ZOOM_RATIO)).toBe(1);
  });
  it('maps 2x and 5x between and clamps out-of-range ratios', () => {
    expect(zoomForRatio(2)).toBeCloseTo(1 / (MAX_ZOOM_RATIO - 1), 3);
    expect(zoomForRatio(5)).toBeCloseTo(4 / (MAX_ZOOM_RATIO - 1), 3);
    expect(zoomForRatio(0.5)).toBe(0);
    expect(zoomForRatio(50)).toBe(1);
  });
  it('round-trips and formats the live ratio', () => {
    expect(ratioForZoom(zoomForRatio(2))).toBeCloseTo(2, 5);
    expect(formatZoom(ratioForZoom(0))).toBe('1×');
    expect(formatZoom(1.74)).toBe('1.7×');
    expect(formatZoom(5)).toBe('5×');
  });
});
