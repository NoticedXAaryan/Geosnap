import type { DistanceUnit, GeoCoordinates } from './types';

const EARTH_RADIUS_M = 6_371_008.8;

export function isValidCoordinates(
  coords: Partial<GeoCoordinates> | null | undefined,
): coords is GeoCoordinates {
  if (!coords) return false;
  const { latitude, longitude } = coords;
  if (typeof latitude !== 'number' || typeof longitude !== 'number') return false;
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return false;
  if (latitude < -90 || latitude > 90) return false;
  if (longitude < -180 || longitude > 180) return false;
  return true;
}

/** Great-circle distance in metres. */
export function haversineMeters(
  a: { latitude: number; longitude: number },
  b: { latitude: number; longitude: number },
): number {
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(b.latitude - a.latitude);
  const dLng = toRad(b.longitude - a.longitude);
  const h =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(a.latitude)) * Math.cos(toRad(b.latitude)) * Math.sin(dLng / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(h)));
}

export function formatLatLng(
  coords: { latitude: number; longitude: number },
  precision = 5,
): string {
  const lat = `${Math.abs(coords.latitude).toFixed(precision)}° ${coords.latitude >= 0 ? 'N' : 'S'}`;
  const lng = `${Math.abs(coords.longitude).toFixed(precision)}° ${coords.longitude >= 0 ? 'E' : 'W'}`;
  return `${lat}, ${lng}`;
}

export function formatDistance(meters: number, units: DistanceUnit = 'metric'): string {
  if (units === 'imperial') {
    const feet = meters * 3.28084;
    return feet < 1000 ? `${Math.round(feet)} ft` : `${(meters / 1609.344).toFixed(1)} mi`;
  }
  return meters < 1000 ? `${Math.round(meters)} m` : `${(meters / 1000).toFixed(1)} km`;
}

export function formatAccuracy(
  accuracy: number | null | undefined,
  units: DistanceUnit = 'metric',
): string | null {
  if (typeof accuracy !== 'number' || !Number.isFinite(accuracy) || accuracy < 0) return null;
  return `±${formatDistance(accuracy, units)}`;
}

/** Back-compat helper used by older UI: "18.52000° N, 73.85000° E ±18 m". */
export function formatCoordinates(
  coords: GeoCoordinates,
  units: DistanceUnit = 'metric',
  precision = 5,
): string {
  const acc = formatAccuracy(coords.accuracy, units);
  return acc ? `${formatLatLng(coords, precision)} ${acc}` : formatLatLng(coords, precision);
}

/** EXIF GPS tags for expo-camera's `additionalExif`. */
export function buildGpsExif(fix: {
  latitude: number;
  longitude: number;
  altitude?: number | null;
}): Record<string, string | number> {
  const exif: Record<string, string | number> = {
    GPSLatitude: Math.abs(fix.latitude),
    GPSLatitudeRef: fix.latitude >= 0 ? 'N' : 'S',
    GPSLongitude: Math.abs(fix.longitude),
    GPSLongitudeRef: fix.longitude >= 0 ? 'E' : 'W',
  };
  if (typeof fix.altitude === 'number' && Number.isFinite(fix.altitude)) {
    exif.GPSAltitude = Math.abs(fix.altitude);
    exif.GPSAltitudeRef = fix.altitude >= 0 ? 0 : 1;
  }
  return exif;
}

export function mapsUrl(coords: { latitude: number; longitude: number }): string {
  return `https://www.google.com/maps/search/?api=1&query=${coords.latitude},${coords.longitude}`;
}

/** 18°35'28.7" N  73°44'20.0" E */
export function formatLatLngDms(coords: { latitude: number; longitude: number }): string {
  const part = (v: number, pos: string, neg: string) => {
    const a = Math.abs(v);
    let d = Math.floor(a);
    let m = Math.floor((a - d) * 60);
    let sec = Math.round(((a - d) * 60 - m) * 600) / 10;
    if (sec >= 60) {
      sec = 0;
      m += 1;
    }
    if (m >= 60) {
      m = 0;
      d += 1;
    }
    return `${d}°${m}'${sec.toFixed(1)}" ${v >= 0 ? pos : neg}`;
  };
  return `${part(coords.latitude, 'N', 'S')}  ${part(coords.longitude, 'E', 'W')}`;
}
