// GeoSnap for iPhone (and any browser): camera + GPS + honest place name + the map-card stamp,
// drawn into the photo. Photos stay on the phone (IndexedDB); "Save" goes through the share sheet.

type Fix = { lat: number; lon: number; acc: number; at: number };
type Parts = { street?: string; area?: string; city?: string; district?: string; state?: string; postcode?: string };
type Place = { title: string; venue?: string };
type Weather = { temp: number; wind: number; humidity: number; code: number };
type Shot = { id: string; blob: Blob; title: string; at: number };

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;
const pad = (n: number) => String(n).padStart(2, '0');

/* ---------- Place: same rules as the Android app ---------- */

const NOT_A_VENUE = new Set(['highway', 'junction', 'railway', 'place', 'boundary', 'landuse']);
const LARGE = new Set(['hotel', 'hostel', 'resort', 'mall', 'university', 'college', 'hospital', 'aerodrome', 'stadium', 'park', 'museum', 'attraction', 'station', 'zoo']);
const MAX_ACC_FOR_VENUE = 60;

function metres(aLat: number, aLon: number, bLat: number, bLon: number) {
  const r = 6371000, rad = (x: number) => (x * Math.PI) / 180;
  const h = Math.sin(rad(bLat - aLat) / 2) ** 2 + Math.cos(rad(aLat)) * Math.cos(rad(bLat)) * Math.sin(rad(bLon - aLon) / 2) ** 2;
  return 2 * r * Math.asin(Math.sqrt(h));
}

interface PhotonFeature { properties: Record<string, any>; geometry: { coordinates: [number, number] } }

/** Distance from the fix to a venue: 0 inside its outline (Photon `extent`), else to its edge or point. */
function gap(f: PhotonFeature, lat: number, lon: number) {
  const e = f.properties.extent as number[] | undefined;
  if (e && e.length === 4) {
    const [w, n, east, s] = e;
    const cLat = Math.min(Math.max(lat, Math.min(s, n)), Math.max(s, n));
    const cLon = Math.min(Math.max(lon, Math.min(w, east)), Math.max(w, east));
    return metres(lat, lon, cLat, cLon);
  }
  const [fLon, fLat] = f.geometry.coordinates;
  return metres(lat, lon, fLat, fLon);
}

/** The venue you're actually at, or none. Standing outside a building can't claim it. */
function chooseVenue(features: PhotonFeature[], lat: number, lon: number, acc: number) {
  if (acc > MAX_ACC_FOR_VENUE) return undefined;
  let best: { name: string; d: number } | undefined;
  for (const f of features) {
    const p = f.properties;
    if (!p.name || NOT_A_VENUE.has(p.osm_key) || (p.osm_key === 'tourism' && p.osm_value === 'information')) continue;
    const d = gap(f, lat, lon);
    const margin = p.extent ? 5 : LARGE.has(p.osm_value) ? 35 : 12;
    if (d > acc + margin) continue;
    if (!best || d < best.d) best = { name: p.name, d };
  }
  return best?.name;
}

function partsFromNominatim(a: Record<string, string> = {}): Parts {
  return {
    street: [a.house_number, a.road].filter(Boolean).join(' ') || undefined,
    area: a.suburb ?? a.neighbourhood ?? a.quarter,
    city: a.city ?? a.town ?? a.village ?? a.municipality,
    district: a.state_district ?? a.county,
    state: a.state, postcode: a.postcode,
  };
}
function partsFromPhoton(p: Record<string, any> = {}): Parts {
  return { street: [p.housenumber, p.street].filter(Boolean).join(' ') || undefined, area: p.locality ?? p.district, city: p.city ?? p.county, district: p.county, state: p.state, postcode: p.postcode };
}
const merge = (a: Parts, b: Parts): Parts => Object.fromEntries(Object.keys({ ...a, ...b }).map((k) => [k, (a as any)[k] ?? (b as any)[k]])) as Parts;

/** "Venue, street, area, city, district, state PIN" — nothing dropped. */
function fullAddress(venue: string | undefined, p: Parts) {
  const district = p.district && p.district !== p.city ? p.district : undefined;
  const statePin = [p.state, p.postcode].filter(Boolean).join(' ');
  return [venue, p.street, p.area, p.city, district, statePin].filter((x, i, all) => x && all.indexOf(x) === i).join(', ');
}

async function getJson(url: string) {
  const r = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!r.ok) throw new Error(String(r.status));
  return r.json();
}

async function lookup(fix: Fix): Promise<Place | null> {
  const { lat, lon, acc } = fix;
  const radius = Math.min(0.2, Math.max(0.03, (acc * 1.5 + 15) / 1000));
  const [nom, pho] = await Promise.allSettled([
    getJson(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&lat=${lat.toFixed(6)}&lon=${lon.toFixed(6)}`),
    getJson(`https://photon.komoot.io/reverse?lat=${lat.toFixed(6)}&lon=${lon.toFixed(6)}&limit=15&radius=${radius.toFixed(3)}`),
  ]);
  const features: PhotonFeature[] = pho.status === 'fulfilled' ? pho.value.features ?? [] : [];
  let parts: Parts = nom.status === 'fulfilled' ? partsFromNominatim(nom.value.address) : {};
  // Fill gaps (or replace a refused Nominatim) with Photon's address fields, nearest first.
  for (const f of features) parts = merge(parts, partsFromPhoton(f.properties));
  const venue = chooseVenue(features, lat, lon, acc);
  const title = fullAddress(venue, parts);
  return title ? { title, venue } : null;
}

async function weatherAt(lat: number, lon: number): Promise<Weather | null> {
  try {
    const j = await getJson(`https://api.open-meteo.com/v1/forecast?latitude=${lat.toFixed(3)}&longitude=${lon.toFixed(3)}&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code`);
    const c = j.current;
    return { temp: Math.round(c.temperature_2m), humidity: Math.round(c.relative_humidity_2m), wind: Math.round(c.wind_speed_10m), code: c.weather_code };
  } catch { return null; }
}

/* ---------- Map thumbnail ---------- */

async function mapTile(lat: number, lon: number): Promise<HTMLCanvasElement | null> {
  const z = 16, n = 2 ** z;
  const x = ((lon + 180) / 360) * n;
  const y = ((1 - Math.asinh(Math.tan((lat * Math.PI) / 180)) / Math.PI) / 2) * n;
  const tx = Math.floor(x), ty = Math.floor(y);
  const c = document.createElement('canvas');
  c.width = c.height = 256;
  const g = c.getContext('2d')!;
  const load = (src: string) => new Promise<HTMLImageElement>((ok, no) => { const i = new Image(); i.crossOrigin = 'anonymous'; i.onload = () => ok(i); i.onerror = no; i.src = src; });
  try {
    const jobs: Promise<void>[] = [];
    for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
      jobs.push(load(`https://tile.openstreetmap.org/${z}/${tx + dx}/${ty + dy}.png`).then((img) => {
        g.drawImage(img, 128 - (x - tx) * 256 + dx * 256, 128 - (y - ty) * 256 + dy * 256);
      }));
    }
    await Promise.all(jobs);
    return c;
  } catch { return null; }
}

/* ---------- Stamp renderer (matches the Android map card) ---------- */

function stampTime(d: Date) {
  const date = d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
  const time = d.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  const off = -d.getTimezoneOffset();
  return `${date}, ${time} GMT ${off < 0 ? '-' : '+'}${pad(Math.floor(Math.abs(off) / 60))}:${pad(Math.abs(off) % 60)}`;
}

function wrap(g: CanvasRenderingContext2D, text: string, width: number, maxLines: number) {
  const words = text.split(' ');
  const lines: string[] = [];
  let line = '';
  for (const w of words) {
    const t = line ? `${line} ${w}` : w;
    if (g.measureText(t).width <= width) { line = t; continue; }
    if (line) lines.push(line);
    line = w;
    if (lines.length === maxLines) break;
  }
  if (lines.length < maxLines && line) lines.push(line);
  if (lines.length === maxLines && lines.join(' ').length < text.length) {
    let last = lines[maxLines - 1];
    while (last && g.measureText(`${last}…`).width > width) last = last.slice(0, -1);
    lines[maxLines - 1] = `${last}…`;
  }
  return lines;
}

function roundRect(g: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath();
}

type StampData = { title: string; coords: string; time: string; weather: Weather | null };

function drawStamp(g: CanvasRenderingContext2D, w: number, h: number, d: StampData, map: HTMLCanvasElement | null) {
  const s = Math.min(w, h * 0.75) / 360;
  const m = 8 * s, mapSize = 78 * s, gap = 6 * s;
  const left = m, bottom = h - m;
  // Text panel first, so the map matches its height.
  const panelLeft = left + mapSize + gap;
  const panelW = Math.min(w - m - panelLeft, 270 * s);
  const padH = 9 * s, padV = 7 * s, inner = panelW - padH * 2;
  g.font = `600 ${11 * s}px "Manrope Variable", system-ui, sans-serif`;
  const titleLines = wrap(g, d.title, inner, 3);
  const meta = [d.coords, d.time];
  const weatherH = d.weather ? 16 * s : 0;
  const contentH = titleLines.length * 14 * s + meta.length * 12 * s + weatherH;
  const panelH = Math.max(contentH + padV * 2, mapSize);
  const top = bottom - panelH;
  // Map card.
  g.save();
  roundRect(g, left, bottom - mapSize, mapSize, mapSize, 8 * s); g.clip();
  g.fillStyle = '#dcd8cc'; g.fillRect(left, bottom - mapSize, mapSize, mapSize);
  if (map) g.drawImage(map, 128 - 64, 128 - 64, 128, 128, left, bottom - mapSize, mapSize, mapSize);
  g.restore();
  g.strokeStyle = 'rgba(255,255,255,.9)'; g.lineWidth = 1.2 * s; roundRect(g, left, bottom - mapSize, mapSize, mapSize, 8 * s); g.stroke();
  // Pin.
  const px = left + mapSize / 2, py = bottom - mapSize / 2;
  g.fillStyle = '#e5322d'; g.beginPath(); g.arc(px, py - 6 * s, 5.5 * s, Math.PI, 0); g.lineTo(px, py + 3 * s); g.closePath(); g.fill();
  g.fillStyle = '#fff'; g.beginPath(); g.arc(px, py - 6 * s, 2.2 * s, 0, Math.PI * 2); g.fill();
  // Panel.
  g.fillStyle = 'rgba(23,25,20,.74)'; roundRect(g, panelLeft, top, panelW, panelH, 10 * s); g.fill();
  let y = top + padV;
  g.fillStyle = '#fff'; g.textBaseline = 'top';
  g.font = `600 ${11 * s}px "Manrope Variable", system-ui, sans-serif`;
  for (const l of titleLines) { g.fillText(l, panelLeft + padH, y); y += 14 * s; }
  g.font = `${8.6 * s}px "Space Mono", ui-monospace, monospace`; g.fillStyle = 'rgba(255,255,255,.88)';
  for (const l of meta) { g.fillText(l, panelLeft + padH, y + 1.5 * s); y += 12 * s; }
  if (d.weather) {
    const wx = d.weather;
    g.fillText(`Wind ${wx.wind} km/h · Humidity ${wx.humidity}%`, panelLeft + padH, y + 3 * s);
    g.font = `700 ${11 * s}px "Manrope Variable", system-ui, sans-serif`; g.fillStyle = '#fff';
    const t = `${wx.temp}°C`;
    g.fillText(t, panelLeft + panelW - padH - g.measureText(t).width, y + 2 * s);
  }
}

/* ---------- Storage ---------- */

function db(): Promise<IDBDatabase> {
  return new Promise((ok, no) => {
    const r = indexedDB.open('geosnap', 1);
    r.onupgradeneeded = () => r.result.createObjectStore('shots', { keyPath: 'id' });
    r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error);
  });
}
async function saveShot(s: Shot) { const d = await db(); await new Promise((ok, no) => { const t = d.transaction('shots', 'readwrite'); t.objectStore('shots').put(s); t.oncomplete = ok; t.onerror = no; }); }
async function allShots(): Promise<Shot[]> { const d = await db(); return new Promise((ok) => { const r = d.transaction('shots').objectStore('shots').getAll(); r.onsuccess = () => ok((r.result as Shot[]).sort((a, b) => b.at - a.at)); r.onerror = () => ok([]); }); }
async function deleteShot(id: string) { const d = await db(); await new Promise((ok) => { const t = d.transaction('shots', 'readwrite'); t.objectStore('shots').delete(id); t.oncomplete = ok; }); }

/* ---------- App ---------- */

export function initWebCam() {
  const video = $<HTMLVideoElement>('#cam');
  const overlay = $<HTMLCanvasElement>('#stamp');
  const frame = $<HTMLElement>('.frame');
  const chip = $<HTMLElement>('[data-chip]');
  const shutter = $<HTMLButtonElement>('[data-shutter]');
  const thumb = $<HTMLButtonElement>('[data-thumb]');
  const notice = $<HTMLElement>('[data-notice]');
  let facing: 'environment' | 'user' = 'environment';
  let stream: MediaStream | null = null;
  let fix: Fix | null = null;
  let place: Place | null = null;
  let weather: Weather | null = null;
  let map: HTMLCanvasElement | null = null;
  let lookedUpAt: Fix | null = null;

  const say = (text: string | null) => { notice.textContent = text ?? ''; notice.hidden = !text; };

  async function startCamera() {
    stream?.getTracks().forEach((t) => t.stop());
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: facing, width: { ideal: 4032 }, height: { ideal: 3024 } } });
      video.srcObject = stream;
      video.classList.toggle('mirror', facing === 'user');
      await video.play().catch(() => {});
      say(null);
    } catch (e) {
      const denied = (e as DOMException)?.name === 'NotAllowedError';
      say(denied ? 'Camera access is off. On iPhone: Settings → Safari → Camera → Allow, then reload.' : 'This browser can’t open the camera. Try Safari or Chrome.');
    }
  }

  function stampData(): StampData {
    const coords = fix ? `Lat ${fix.lat.toFixed(6)}° Long ${fix.lon.toFixed(6)}°` : 'Waiting for GPS…';
    return { title: place?.title ?? (fix ? `${fix.lat.toFixed(5)}°, ${fix.lon.toFixed(5)}°` : 'Finding your location…'), coords, time: stampTime(new Date()), weather };
  }

  function drawOverlay() {
    const r = frame.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    overlay.width = Math.round(r.width * dpr); overlay.height = Math.round(r.height * dpr);
    const g = overlay.getContext('2d')!;
    g.clearRect(0, 0, overlay.width, overlay.height);
    drawStamp(g, overlay.width, overlay.height, stampData(), map);
  }

  async function refreshPlace() {
    if (!fix) return;
    if (lookedUpAt && metres(lookedUpAt.lat, lookedUpAt.lon, fix.lat, fix.lon) < 25 && Math.abs(lookedUpAt.acc - fix.acc) < 20) return;
    lookedUpAt = fix;
    const f = fix;
    const [p, w, m] = await Promise.all([lookup(f).catch(() => null), weatherAt(f.lat, f.lon), mapTile(f.lat, f.lon)]);
    if (p) place = p;
    weather = w; map = m;
    if (fix) chip.textContent = place?.venue ? `${place.venue} · ±${fix.acc} m` : `GPS ±${fix.acc} m`;
    drawOverlay();
  }

  function startGps() {
    if (!('geolocation' in navigator)) { chip.textContent = 'No GPS in this browser'; return; }
    navigator.geolocation.watchPosition(
      (pos) => {
        fix = { lat: pos.coords.latitude, lon: pos.coords.longitude, acc: Math.round(pos.coords.accuracy), at: pos.timestamp };
        chip.textContent = place?.venue ? `${place.venue} · ±${fix.acc} m` : `GPS ±${fix.acc} m`;
        chip.dataset.state = fix.acc <= 30 ? 'good' : 'loose';
        refreshPlace();
        drawOverlay();
      },
      (err) => { chip.textContent = err.code === 1 ? 'Location off · tap to allow' : 'Waiting for GPS…'; chip.dataset.state = 'off'; },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 20000 },
    );
  }

  async function capture() {
    if (!video.videoWidth) return;
    shutter.disabled = true;
    frame.classList.add('flash');
    setTimeout(() => frame.classList.remove('flash'), 160);
    // Crop the centre of the camera frame to the viewfinder's 3:4 shape, exactly what you saw.
    const vw = video.videoWidth, vh = video.videoHeight;
    const target = 3 / 4;
    let sw = vw, sh = vh;
    if (vw / vh > target) sw = Math.round(vh * target); else sh = Math.round(vw / target);
    const c = document.createElement('canvas');
    c.width = sw; c.height = sh;
    const g = c.getContext('2d')!;
    if (facing === 'user') { g.translate(sw, 0); g.scale(-1, 1); }
    g.drawImage(video, (vw - sw) / 2, (vh - sh) / 2, sw, sh, 0, 0, sw, sh);
    g.setTransform(1, 0, 0, 1, 0, 0);
    const data = stampData();
    drawStamp(g, sw, sh, data, map);
    const blob = await new Promise<Blob>((ok) => c.toBlob((b) => ok(b!), 'image/jpeg', 0.92));
    const shot: Shot = { id: `${Date.now()}`, blob, title: place?.venue ?? place?.title ?? 'GeoSnap photo', at: Date.now() };
    await saveShot(shot);
    setThumb(shot);
    shutter.disabled = false;
    openReview(shot);
  }

  function fileName(s: Shot) {
    const d = new Date(s.at);
    const where = (s.title.split(',')[0] || 'GeoSnap').replace(/[^\p{L}\p{N}]+/gu, '');
    return `${where || 'GeoSnap'}_${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}_${pad(d.getHours())}-${pad(d.getMinutes())}-${pad(d.getSeconds())}.jpg`;
  }

  async function shareShot(s: Shot) {
    const file = new File([s.blob], fileName(s), { type: 'image/jpeg' });
    if (navigator.canShare?.({ files: [file] })) {
      try { await navigator.share({ files: [file] }); return; } catch (e) { if ((e as DOMException).name === 'AbortError') return; }
    }
    const a = document.createElement('a');
    a.href = URL.createObjectURL(s.blob); a.download = file.name; a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 4000);
  }

  function setThumb(s: Shot | undefined) {
    const img = thumb.querySelector('img')!;
    if (!s) { thumb.hidden = true; return; }
    thumb.hidden = false;
    img.src = URL.createObjectURL(s.blob);
  }

  const review = $<HTMLDialogElement>('#review');
  let current: Shot | null = null;
  function openReview(s: Shot) {
    current = s;
    review.querySelector('img')!.src = URL.createObjectURL(s.blob);
    review.querySelector('[data-title]')!.textContent = s.title;
    review.showModal();
  }
  review.querySelector('[data-save]')!.addEventListener('click', () => current && shareShot(current));
  review.querySelector('[data-close]')!.addEventListener('click', () => review.close());
  review.querySelector('[data-delete]')!.addEventListener('click', async () => {
    if (!current) return;
    await deleteShot(current.id); review.close();
    setThumb((await allShots())[0]);
  });

  const gallery = $<HTMLDialogElement>('#gallery');
  async function openGallery() {
    const grid = gallery.querySelector('[data-grid]')!;
    grid.innerHTML = '';
    const shots = await allShots();
    for (const s of shots) {
      const b = document.createElement('button');
      b.className = 'cell'; b.ariaLabel = s.title;
      const img = document.createElement('img'); img.src = URL.createObjectURL(s.blob); img.alt = '';
      b.append(img);
      b.addEventListener('click', () => { gallery.close(); openReview(s); });
      grid.append(b);
    }
    gallery.querySelector('[data-empty]')!.toggleAttribute('hidden', shots.length > 0);
    gallery.showModal();
  }
  gallery.querySelector('[data-close]')!.addEventListener('click', () => gallery.close());

  shutter.addEventListener('click', capture);
  thumb.addEventListener('click', openGallery);
  $('[data-flip]').addEventListener('click', () => { facing = facing === 'environment' ? 'user' : 'environment'; startCamera(); });
  chip.addEventListener('click', () => { lookedUpAt = null; refreshPlace(); });
  window.addEventListener('resize', drawOverlay);
  setInterval(drawOverlay, 15000); // keep the clock current
  document.fonts?.ready.then(drawOverlay);

  // iPhone Safari: show how to add it to the Home Screen (once it's there, it opens full-screen like an app).
  const standalone = matchMedia('(display-mode: standalone)').matches || (navigator as any).standalone === true;
  const ios = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const hint = $<HTMLElement>('[data-install]');
  if (ios && !standalone && !localStorage.getItem('gs-install-hint')) hint.hidden = false;
  hint.querySelector('button')!.addEventListener('click', () => { hint.hidden = true; localStorage.setItem('gs-install-hint', '1'); });

  if ('serviceWorker' in navigator) navigator.serviceWorker.register('/app/sw.js', { scope: '/app/' }).catch(() => {});

  allShots().then((s) => setThumb(s[0]));
  drawOverlay();
  startCamera();
  startGps();
}
