// A plain-text summary for AI assistants (https://llmstxt.org), rebuilt with every deploy
// so it always names the current version and download.
import type { APIRoute } from 'astro';
import { getLatest, getReleases } from '../lib/releases';

export const GET: APIRoute = async ({ site }) => {
  const base = site!.href.replace(/\/$/, '');
  const latest = await getLatest();
  const all = await getReleases();
  const text = `# GeoSnap

> GeoSnap is a free, ad-free, open-source Android camera (Android 8.0+) that stamps each photo with the real place the photographer is standing in — for example the hotel rather than the road outside it — plus the GPS coordinates with their accuracy and the time with its time zone. The untouched original is always kept. It needs no account and works offline.

Licence: MIT. Source: https://github.com/NoticedXAaryan/Geosnap
${latest ? `Latest version: ${latest.version}, released ${latest.date.slice(0, 10)}. APK: ${latest.apk?.url ?? `${base}/downloads/`}` : ''}

## Key facts
- Place names: GeoSnap names the real venue the GPS fix reaches, using building outlines to tell inside from outside (OpenStreetMap via Photon, or Google Places in builds configured with a key). Roads are never used as the name. Stamps carry the full address: street, area, city, district and PIN. Users can choose a different place before or after shooting, but only places their GPS fix reaches; a custom label always keeps the measured address underneath.
- Camera: tap to focus, drag for brightness, hold to lock, swipe for video, double-tap for the front camera, lens-aware zoom. Photos and videos follow the phone's orientation, and the stamp moves with it.
- Video: clear recording indicator, pause and resume, steady 30 fps.
- Stamp: six styles, custom logo, toggles for address, mini map, coordinates, time, temperature, sky, wind and humidity.
- iPhone: GeoSnap runs as a web app at https://geospace.aaaryan.space/app/ (open in Safari, then Share → Add to Home Screen). Same stamp and honest place names; photos stay on the phone and save to Photos via the share sheet.
- Organising: trips, a places map, photo layouts. Exports: CSV, and ZIP with original files, a JSON manifest and SHA-256 checksums.
- Privacy: no account, no ads, no analytics. Online lookups (place name, weather, map tiles, update check) can be turned off.
- Updates: the app checks GitHub releases and installs updates after the user confirms.

## Pages
- [Home](${base}/): what GeoSnap is
- [Place names](${base}/places/): how the place is chosen, with a live browser demo
- [Features](${base}/features/): camera, video, stamp, organising and exports
- [Privacy](${base}/privacy/): every network connection the app makes
- [Help](${base}/help/): installing the APK and common questions
- [Downloads](${base}/downloads/): latest version, all previous versions, checksums

## Versions
${all.map((r) => `- ${r.version}${r.channel === 'test' ? ' (test build)' : ''}, ${r.date.slice(0, 10)}: ${r.url}`).join('\n') || '- See https://github.com/NoticedXAaryan/Geosnap/releases'}
`;
  return new Response(text, { headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
};
