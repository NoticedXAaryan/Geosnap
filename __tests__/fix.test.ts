import { classifyFix, LatestOnly, LookupGate, placeMatchesFix, snapshotAtShutter } from '../lib/fix';
import type { LocationFix, ResolvedPlace } from '../lib/types';

const NOW = new Date('2026-11-23T10:00:00.000Z');
const fixAt = (msAgo: number, extra: Partial<LocationFix> = {}): LocationFix => ({
  latitude: 18.5204,
  longitude: 73.8567,
  accuracy: 12,
  altitude: 560,
  timestamp: new Date(NOW.getTime() - msAgo).toISOString(),
  ...extra,
});
const placeFor = (lat: number, lng: number): ResolvedPlace => ({
  label: 'MG Road, Pune',
  address: 'MG Road, Camp, Pune, Maharashtra, India',
  source: 'nominatim',
  resolvedAt: NOW.toISOString(),
  forLatitude: lat,
  forLongitude: lng,
});

describe('classifyFix', () => {
  it('treats a fix within 15 s as fresh', () => {
    expect(classifyFix(fixAt(14_000), NOW.getTime())).toBe('fresh');
  });
  it('treats an older fix as stale, and very old as expired', () => {
    expect(classifyFix(fixAt(60_000), NOW.getTime())).toBe('stale');
    expect(classifyFix(fixAt(10 * 60_000), NOW.getTime())).toBe('expired');
  });
  it('rejects null and invalid coordinates', () => {
    expect(classifyFix(null, NOW.getTime())).toBe('none');
    expect(classifyFix(fixAt(0, { latitude: 200 }), NOW.getTime())).toBe('none');
  });
});

describe('snapshotAtShutter', () => {
  it('freezes a fresh fix and matching place', () => {
    const snap = snapshotAtShutter({ fix: fixAt(3_000), place: placeFor(18.5204, 73.8567), permission: 'granted', now: NOW });
    expect(snap.fixStatus).toBe('fresh');
    expect(snap.fixAgeMs).toBe(3_000);
    expect(snap.place?.label).toBe('MG Road, Pune');
    expect(snap.capturedAt).toBe(NOW.toISOString());
  });

  it('labels an old fix as stale rather than pretending it is current', () => {
    const snap = snapshotAtShutter({ fix: fixAt(90_000), place: null, permission: 'granted', now: NOW });
    expect(snap.fixStatus).toBe('stale');
    expect(snap.fixAgeMs).toBe(90_000);
  });

  it('never stores 0,0 when there is no fix', () => {
    const snap = snapshotAtShutter({ fix: null, place: null, permission: 'granted', now: NOW });
    expect(snap.fix).toBeNull();
    expect(snap.fixStatus).toBe('none');
  });

  it('drops an expired fix', () => {
    const snap = snapshotAtShutter({ fix: fixAt(20 * 60_000), place: null, permission: 'granted', now: NOW });
    expect(snap.fix).toBeNull();
  });

  it('records denied permission', () => {
    const snap = snapshotAtShutter({ fix: fixAt(0), place: null, permission: 'denied', now: NOW });
    expect(snap.fixStatus).toBe('denied');
    expect(snap.fix).toBeNull();
  });

  it('does not attach a place looked up for a distant point', () => {
    // ~1.1 km north
    const snap = snapshotAtShutter({ fix: fixAt(0), place: placeFor(18.5304, 73.8567), permission: 'granted', now: NOW });
    expect(snap.fix).not.toBeNull();
    expect(snap.place).toBeNull();
  });

  it('stays bound to the capture when the device moves after shutter', () => {
    const live = fixAt(1_000);
    const snap = snapshotAtShutter({ fix: live, place: null, permission: 'granted', now: NOW });
    // Simulate the live object mutating as the phone moves.
    live.latitude = 19.076;
    live.longitude = 72.8777;
    expect(snap.fix?.latitude).toBe(18.5204);
    expect(snap.fix?.longitude).toBe(73.8567);
    expect(snap.capturedAt).toBe(NOW.toISOString());
  });

  it('keeps unknown accuracy as null', () => {
    const snap = snapshotAtShutter({ fix: fixAt(0, { accuracy: null }), place: null, permission: 'granted', now: NOW });
    expect(snap.fix?.accuracy).toBeNull();
  });
});

describe('placeMatchesFix', () => {
  it('accepts lookups within the uncertainty radius', () => {
    expect(placeMatchesFix(placeFor(18.5206, 73.8567), fixAt(0))).toBe(true); // ~22 m
  });
  it('widens the radius for poor accuracy', () => {
    const coarse = fixAt(0, { accuracy: 300 });
    expect(placeMatchesFix(placeFor(18.5224, 73.8567), coarse)).toBe(true); // ~220 m
    expect(placeMatchesFix(placeFor(18.5224, 73.8567), fixAt(0))).toBe(false);
  });
});

describe('LookupGate', () => {
  const a = { latitude: 18.5204, longitude: 73.8567 };
  const near = { latitude: 18.52045, longitude: 73.8567 }; // ~5 m
  const far = { latitude: 18.522, longitude: 73.8567 }; // ~180 m

  it('throttles by time and distance', () => {
    const gate = new LookupGate(4_000, 30);
    expect(gate.shouldLookup(a, 0)).toBe(false); // interval not elapsed from t=0
    expect(gate.shouldLookup(a, 5_000)).toBe(true);
    gate.markStarted(a, 5_000);
    gate.markResult(true);
    expect(gate.shouldLookup(far, 6_000)).toBe(false); // too soon
    expect(gate.shouldLookup(near, 20_000)).toBe(false); // barely moved
    expect(gate.shouldLookup(far, 20_000)).toBe(true);
  });

  it('backs off after failures', () => {
    const gate = new LookupGate(4_000, 30);
    gate.markStarted(a, 10_000);
    gate.markResult(false);
    gate.markResult(false); // 16 s backoff
    expect(gate.shouldLookup(a, 20_000)).toBe(false);
    expect(gate.shouldLookup(a, 27_000)).toBe(true); // retries same spot after failure
  });
});

describe('LatestOnly', () => {
  it('discards responses that arrive out of order', () => {
    const seq = new LatestOnly();
    const first = seq.next();
    const second = seq.next();
    // second resolves first, then the slow first one arrives
    expect(seq.isCurrent(second)).toBe(true);
    expect(seq.isCurrent(first)).toBe(false);
  });
});

describe('keeping the better fix', () => {
  const { isBetterFix } = jest.requireActual('../lib/fix') as typeof import('../lib/fix');
  const at = (s: number, acc: number | null) => ({ latitude: 18.59, longitude: 73.73, accuracy: acc, altitude: null, timestamp: new Date(1_800_000_000_000 + s * 1000).toISOString() });
  it('takes the first fix and any clearly better one', () => {
    expect(isBetterFix(null, at(0, 40))).toBe(true);
    expect(isBetterFix(at(0, 40), at(1, 8))).toBe(true);
  });
  it('ignores a much worse reading while the good one is fresh', () => {
    expect(isBetterFix(at(0, 8), at(2, 900))).toBe(false);
  });
  it('moves on once the good fix is older than 8 s', () => {
    expect(isBetterFix(at(0, 8), at(9, 60))).toBe(true);
  });
});
