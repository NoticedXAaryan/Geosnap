import { tileFor, tileGrid } from '../lib/tiles';
import { describeWeather, parseOpenMeteo } from '../lib/weather';

describe('map tiles', () => {
  it('puts lat/lng 0,0 at the centre of the world tile grid', () => {
    const t = tileFor(0, 0, 1);
    expect(t.x).toBe(1);
    expect(t.y).toBe(1);
    expect(t.fx).toBeCloseTo(0, 6);
    expect(t.fy).toBeCloseTo(0, 6);
  });
  it('finds the right zoom-15 tile for Pune', () => {
    const t = tileFor(18.5913, 73.7389, 15);
    expect(t.x).toBe(23095);
    expect(t.y).toBe(14661);
    expect(t.fx).toBeGreaterThanOrEqual(0);
    expect(t.fx).toBeLessThan(1);
  });
  it('builds a 3x3 grid centred on the point with the pin offset in pixels', () => {
    const g = tileGrid(18.5913, 73.7389, 15, 96);
    expect(g.tiles).toHaveLength(9);
    expect(g.tiles[4].url).toBe('https://tile.openstreetmap.org/15/23095/14661.png');
    // The grid is shifted so the point lands at the middle of the 96 px box.
    const centre = tileFor(18.5913, 73.7389, 15);
    expect(g.offsetX).toBeCloseTo(48 - (1 + centre.fx) * 96, 6);
    expect(g.offsetY).toBeCloseTo(48 - (1 + centre.fy) * 96, 6);
  });
});

describe('weather', () => {
  it('parses an Open-Meteo current response', () => {
    const w = parseOpenMeteo({ current: { time: '2026-11-29T10:00', temperature_2m: 27.6, relative_humidity_2m: 61, wind_speed_10m: 9.4, weather_code: 2 } });
    expect(w).toEqual({ tempC: 28, humidity: 61, windKmh: 9, code: 2 });
  });
  it('rejects responses without current values', () => {
    expect(parseOpenMeteo({})).toBeNull();
    expect(parseOpenMeteo({ current: { temperature_2m: 'x' } })).toBeNull();
  });
  it('describes WMO weather codes', () => {
    expect(describeWeather(0).label).toBe('Clear');
    expect(describeWeather(2).icon).toBe('partlySunny');
    expect(describeWeather(63).icon).toBe('rain');
    expect(describeWeather(95).label).toBe('Thunderstorm');
    expect(describeWeather(999).label).toBe('Weather');
  });
});

describe('map card stamp content', () => {
  const { buildStamp, formatGmtOffset } = jest.requireActual('../lib/stamp') as typeof import('../lib/stamp');
  const base = {
    fix: { latitude: 18.5913, longitude: 73.7389, accuracy: 9, altitude: null, timestamp: '2026-11-29T05:12:00.000Z' },
    fixStatus: 'fresh' as const,
    place: { label: 'Hinjewadi Phase 1, Pune', address: 'Hinjewadi Phase 1, Pune, Maharashtra, India', source: 'nominatim' as const, resolvedAt: '2026-11-29T05:12:00.000Z', forLatitude: 18.5913, forLongitude: 73.7389 },
    override: null,
    capturedAt: '2026-11-29T05:12:00.000Z',
    tzOffsetMinutes: 330,
    weather: { tempC: 28, humidity: 61, windKmh: 9, code: 2 },
  };
  const opts = { style: 'map' as const, units: 'metric' as const, showCoordinates: true, showTime: true };

  it('formats GMT offsets', () => {
    expect(formatGmtOffset(330)).toBe('GMT +05:30');
    expect(formatGmtOffset(-240)).toBe('GMT -04:00');
    expect(formatGmtOffset(0)).toBe('GMT +00:00');
  });
  it('uses the full address, lat/long line, time with zone, map point and weather', () => {
    const s = buildStamp(base, opts);
    expect(s.title).toBe('Hinjewadi Phase 1, Pune, Maharashtra, India');
    expect(s.lines[0]).toBe('Lat 18.591300° Long 73.738900°');
    expect(s.lines[1]).toMatch(/10:42.*GMT \+05:30$/);
    expect(s.map).toEqual({ latitude: 18.5913, longitude: 73.7389 });
    expect(s.weather).toEqual(base.weather);
  });
  it('drops the map and coordinates when the location is hidden', () => {
    const s = buildStamp({ ...base, override: { kind: 'hidden', editedAt: base.capturedAt } }, opts);
    expect(s.map).toBeUndefined();
    expect(s.lines.join(' ')).not.toMatch(/18\.59/);
    expect(s.title).not.toMatch(/Hinjewadi/);
  });
});

describe('map card without an address yet', () => {
  const { buildStamp } = jest.requireActual('../lib/stamp') as typeof import('../lib/stamp');
  it('shows the coordinates once', () => {
    const s = buildStamp(
      { fix: { latitude: 18.5913, longitude: 73.7389, accuracy: 9, altitude: null, timestamp: '2026-11-29T05:12:00.000Z' }, fixStatus: 'fresh', place: null, override: null, capturedAt: '2026-11-29T05:12:00.000Z', tzOffsetMinutes: 330 },
      { style: 'map', units: 'metric', showCoordinates: true, showTime: true },
    );
    const all = [s.title, ...s.lines].join(' | ');
    expect(all.match(/18\.59/g)).toHaveLength(1);
    expect(s.map).toEqual({ latitude: 18.5913, longitude: 73.7389 });
  });
});

describe('centre crop', () => {
  jest.mock('expo-image-manipulator', () => ({ ImageManipulator: {}, SaveFormat: { JPEG: 'jpeg' } }), { virtual: true });
  jest.mock('react-native', () => ({ Platform: { OS: 'ios' } }), { virtual: true });
  jest.mock('../lib/media', () => ({ persistFile: jest.fn() }));
  const { centreCrop } = jest.requireActual('../lib/imaging') as typeof import('../lib/imaging');
  it('crops a 3:4 portrait photo to a centred square', () => {
    expect(centreCrop(3000, 4000, 1)).toEqual({ originX: 0, originY: 500, width: 3000, height: 3000 });
  });
  it('crops a wide photo to a centred square', () => {
    expect(centreCrop(4000, 3000, 1)).toEqual({ originX: 500, originY: 0, width: 3000, height: 3000 });
  });
  it('leaves an already-matching photo whole', () => {
    expect(centreCrop(3000, 3000, 1)).toEqual({ originX: 0, originY: 0, width: 3000, height: 3000 });
  });
});

describe('tile styles', () => {
  const { tileUrl } = jest.requireActual('../lib/tiles') as typeof import('../lib/tiles');
  it('builds standard, topographic, and falls back from satellite to standard for raster tiles', () => {
    expect(tileUrl(15, 23095, 14661)).toBe('https://tile.openstreetmap.org/15/23095/14661.png');
    expect(tileUrl(15, 23095, 14661, 'topo')).toBe('https://tile.opentopomap.org/15/23095/14661.png');
    expect(tileUrl(15, 23095, 14661, 'satellite')).toBe('https://tile.openstreetmap.org/15/23095/14661.png');
  });
  it('caps topographic zoom at 17', () => {
    expect(tileUrl(19, 1, 1, 'topo')).toBe('https://tile.opentopomap.org/17/0/0.png');
  });
});

describe('stamp customisation', () => {
  const { formatLatLngDms } = jest.requireActual('../lib/geo') as typeof import('../lib/geo');
  const { buildStamp } = jest.requireActual('../lib/stamp') as typeof import('../lib/stamp');
  const base = {
    fix: { latitude: 18.5913, longitude: 73.7389, accuracy: 9, altitude: null, timestamp: '2026-11-29T15:12:00.000Z' },
    fixStatus: 'fresh' as const,
    place: { label: 'Hinjewadi', address: 'Hinjewadi, Pune', source: 'nominatim' as const, resolvedAt: '2026-11-29T15:12:00.000Z', forLatitude: 18.5913, forLongitude: 73.7389 },
    override: null,
    capturedAt: '2026-11-29T15:12:00.000Z',
    tzOffsetMinutes: 330,
  };
  it('formats degrees, minutes and seconds with hemispheres', () => {
    expect(formatLatLngDms({ latitude: 18.5913, longitude: 73.7389 })).toBe(`18°35'28.7" N  73°44'20.0" E`);
    expect(formatLatLngDms({ latitude: -33.8688, longitude: -151.2093 })).toBe(`33°52'7.7" S  151°12'33.5" W`);
  });
  it('uses DMS, a 24-hour clock and the size multiplier when chosen', () => {
    const s = buildStamp(base, { style: 'map', units: 'metric', showCoordinates: true, showTime: true, coordFormat: 'dms', timeFormat: '24h', stampSize: 'large' });
    expect(s.lines[0]).toBe(`18°35'28.7" N  73°44'20.0" E`);
    expect(s.lines[1]).toMatch(/20:42/);
    expect(s.scale).toBeGreaterThan(1);
  });
  it('defaults to decimal coordinates and medium size', () => {
    const s = buildStamp(base, { style: 'map', units: 'metric', showCoordinates: true, showTime: true });
    expect(s.lines[0]).toBe('Lat 18.591300° Long 73.738900°');
    expect(s.scale ?? 1).toBe(1);
  });
});
