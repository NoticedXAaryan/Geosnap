import type { IconName } from '@/components/Icon';

/** Weather at the capture moment, from Open-Meteo (free, no key). Stored with the capture; never required. */
export type CaptureWeather = { tempC: number; humidity: number; windKmh: number; code: number };

export function parseOpenMeteo(json: unknown): CaptureWeather | null {
  const cur = (json as { current?: Record<string, unknown> } | null)?.current;
  if (!cur) return null;
  const t = cur.temperature_2m;
  const h = cur.relative_humidity_2m;
  const w = cur.wind_speed_10m;
  const c = cur.weather_code;
  if (![t, h, w, c].every((v) => typeof v === 'number' && Number.isFinite(v))) return null;
  return { tempC: Math.round(t as number), humidity: Math.round(h as number), windKmh: Math.round(w as number), code: c as number };
}

export async function fetchWeather(latitude: number, longitude: number, signal?: AbortSignal): Promise<CaptureWeather | null> {
  const url =
    `https://api.open-meteo.com/v1/forecast?latitude=${latitude.toFixed(4)}&longitude=${longitude.toFixed(4)}` +
    '&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code&wind_speed_unit=kmh';
  try {
    const res = await fetch(url, { signal });
    if (!res.ok) return null;
    return parseOpenMeteo(await res.json());
  } catch {
    return null;
  }
}

/** WMO weather interpretation codes → short label and icon. */
export function describeWeather(code: number): { label: string; icon: IconName } {
  if (code === 0) return { label: 'Clear', icon: 'sunny' };
  if (code <= 2) return { label: 'Partly cloudy', icon: 'partlySunny' };
  if (code === 3) return { label: 'Overcast', icon: 'cloud' };
  if (code === 45 || code === 48) return { label: 'Fog', icon: 'cloud' };
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return { label: 'Rain', icon: 'rain' };
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) return { label: 'Snow', icon: 'snow' };
  if (code >= 95 && code <= 99) return { label: 'Thunderstorm', icon: 'storm' };
  return { label: 'Weather', icon: 'cloud' };
}
