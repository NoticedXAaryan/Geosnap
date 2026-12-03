import { formatLatLng } from './geo';
import type { ResolvedPlace } from './types';

type Coords = { latitude: number; longitude: number };

function joinLabel(...parts: (string | undefined | null)[]): string {
  const seen = new Set<string>();
  const out: string[] = [];
  for (const p of parts) {
    const v = p?.trim();
    if (!v || seen.has(v.toLowerCase())) continue;
    seen.add(v.toLowerCase());
    out.push(v);
  }
  return out.slice(0, 2).join(', ');
}

/* ---------- Nominatim ---------- */

type NominatimAddressKey =
  | 'road'
  | 'pedestrian'
  | 'neighbourhood'
  | 'suburb'
  | 'quarter'
  | 'city_district'
  | 'city'
  | 'town'
  | 'village'
  | 'hamlet'
  | 'county'
  | 'state'
  | 'country';

export type NominatimResponse = {
  display_name?: string;
  error?: string;
  address?: Partial<Record<NominatimAddressKey, string>>;
};

export function parseNominatim(
  data: NominatimResponse,
  coords: Coords,
  now = new Date(),
): ResolvedPlace | null {
  if (!data || data.error || !data.display_name) return null;
  const a = data.address ?? {};
  const city = a.city ?? a.town ?? a.village ?? a.hamlet ?? a.county;
  const area = a.neighbourhood ?? a.suburb ?? a.quarter ?? a.city_district;
  const street = a.road ?? a.pedestrian;
  // Street + locality: specific enough to be useful without guessing a venue.
  const label =
    joinLabel(street ?? area, city ?? a.state) ||
    data.display_name.split(',').slice(0, 2).join(',').trim();
  return {
    label,
    address: data.display_name,
    city,
    region: a.state,
    country: a.country,
    source: 'nominatim',
    resolvedAt: now.toISOString(),
    forLatitude: coords.latitude,
    forLongitude: coords.longitude,
  };
}

/* ---------- Google ---------- */

export type GoogleGeocodeResponse = {
  status: string;
  results?: Array<{
    formatted_address?: string;
    types?: string[];
    address_components?: Array<{ long_name: string; types: string[] }>;
  }>;
};

export function parseGoogle(
  data: GoogleGeocodeResponse,
  coords: Coords,
  now = new Date(),
): ResolvedPlace | null {
  if (data?.status !== 'OK' || !data.results?.length) return null;
  const result = data.results.find((r) => !r.types?.includes('plus_code')) ?? data.results[0];
  const comps = result.address_components ?? [];
  const find = (type: string) => comps.find((c) => c.types.includes(type))?.long_name;
  const city = find('locality') ?? find('postal_town') ?? find('administrative_area_level_2');
  const area = find('sublocality_level_1') ?? find('sublocality') ?? find('neighborhood');
  const street = find('route');
  const label =
    joinLabel(street ?? area, city ?? find('administrative_area_level_1')) ||
    (result.formatted_address ?? '').split(',').slice(0, 2).join(',').trim();
  return {
    label: label || formatLatLng(coords),
    address: result.formatted_address ?? formatLatLng(coords),
    city,
    region: find('administrative_area_level_1'),
    country: find('country'),
    source: 'google',
    resolvedAt: now.toISOString(),
    forLatitude: coords.latitude,
    forLongitude: coords.longitude,
  };
}

/* ---------- Device geocoder (expo-location) ---------- */

export type DeviceAddress = {
  name?: string | null;
  street?: string | null;
  district?: string | null;
  city?: string | null;
  subregion?: string | null;
  region?: string | null;
  country?: string | null;
  formattedAddress?: string | null;
};

export function parseDeviceAddress(
  place: DeviceAddress | undefined,
  coords: Coords,
  now = new Date(),
): ResolvedPlace | null {
  if (!place) return null;
  const city = place.city ?? place.subregion ?? undefined;
  const label = joinLabel(place.street ?? place.district ?? place.name, city ?? place.region);
  if (!label) return null;
  const address =
    place.formattedAddress ??
    [place.name, place.street, place.district, place.city, place.region, place.country]
      .filter(Boolean)
      .join(', ');
  return {
    label,
    address,
    city,
    region: place.region ?? undefined,
    country: place.country ?? undefined,
    source: 'device',
    resolvedAt: now.toISOString(),
    forLatitude: coords.latitude,
    forLongitude: coords.longitude,
  };
}

/* ---------- Network ---------- */

const NOMINATIM_MIN_INTERVAL_MS = 1_100; // OSM usage policy: max 1 request/second
let lastNominatimAt = 0;

async function withTimeout<T>(p: Promise<T>, ms: number): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error('Lookup timed out')), ms);
  });
  try {
    return await Promise.race([p, timeout]);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

export async function reverseGeocodeOnline(
  coords: Coords,
  opts: { googleKey?: string; fetchFn?: typeof fetch; timeoutMs?: number } = {},
): Promise<ResolvedPlace | null> {
  const fetchFn = opts.fetchFn ?? fetch;
  const timeoutMs = opts.timeoutMs ?? 8_000;
  const lat = coords.latitude.toFixed(6);
  const lng = coords.longitude.toFixed(6);

  if (opts.googleKey) {
    try {
      const res = await withTimeout(
        fetchFn(
          `https://maps.googleapis.com/maps/api/geocode/json?latlng=${lat},${lng}&key=${opts.googleKey}`,
        ),
        timeoutMs,
      );
      const parsed = parseGoogle((await res.json()) as GoogleGeocodeResponse, coords);
      if (parsed) return parsed;
    } catch {
      // fall through to Nominatim
    }
  }

  const wait = lastNominatimAt + NOMINATIM_MIN_INTERVAL_MS - Date.now();
  if (wait > 0) await new Promise((r) => setTimeout(r, wait));
  lastNominatimAt = Date.now();
  const res = await withTimeout(
    fetchFn(
      `https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&lat=${lat}&lon=${lng}`,
      { headers: { Accept: 'application/json', 'Accept-Language': 'en', 'User-Agent': 'GeoSnap/1.0 (geotag camera app; Android)' } },
    ),
    timeoutMs,
  );
  if (!res.ok) throw new Error(`Lookup failed (${res.status})`);
  return parseNominatim((await res.json()) as NominatimResponse, coords);
}
