// "Stamp where I am": the app's naming rules, run in the browser.
// GPS fix → nearest real venue inside the accuracy circle (Photon / OpenStreetMap) → map card.

interface Feature { properties: Record<string, string | undefined>; geometry: { coordinates: [number, number] } }

const NOT_A_VENUE = new Set(['highway', 'junction', 'railway', 'place', 'boundary', 'landuse']);
const LARGE = new Set(['hotel', 'hostel', 'resort', 'mall', 'university', 'college', 'hospital', 'aerodrome', 'stadium', 'park', 'museum', 'attraction', 'station', 'zoo']);

const pad = (n: number) => String(n).padStart(2, '0');
export function stampTime(d = new Date()) {
  const date = d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
  const time = d.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  const off = -d.getTimezoneOffset();
  return `${date}, ${time} GMT ${off < 0 ? '-' : '+'}${pad(Math.floor(Math.abs(off) / 60))}:${pad(Math.abs(off) % 60)}`;
}

function metres(aLat: number, aLon: number, bLat: number, bLon: number) {
  const r = 6371000, rad = (x: number) => (x * Math.PI) / 180;
  const h = Math.sin(rad(bLat - aLat) / 2) ** 2 + Math.cos(rad(aLat)) * Math.cos(rad(bLat)) * Math.sin(rad(bLon - aLon) / 2) ** 2;
  return 2 * r * Math.asin(Math.sqrt(h));
}

function chooseVenue(features: Feature[], lat: number, lon: number, accuracy: number) {
  const acc = Math.max(accuracy || 30, 5);
  let best: { name: string; street?: string; city?: string; d: number } | null = null;
  let bestScore = Infinity;
  for (const f of features) {
    const p = f.properties;
    if (!p.name || NOT_A_VENUE.has(p.osm_key ?? '') || (p.osm_key === 'tourism' && p.osm_value === 'information')) continue;
    const [fLon, fLat] = f.geometry.coordinates;
    const d = metres(lat, lon, fLat, fLon);
    const large = LARGE.has(p.osm_value ?? '');
    if (d > acc + (large ? 80 : 20)) continue;
    const score = d - (large ? 35 : 0);
    if (score < bestScore) { bestScore = score; best = { name: p.name, street: p.street, city: p.city ?? p.district, d }; }
  }
  return best;
}

function streetLabel(features: Feature[]) {
  const p = features.find((f) => f.properties.street || f.properties.name)?.properties ?? {};
  const street = p.street ?? (p.osm_key === 'highway' ? p.name : undefined);
  return [street, p.district ?? p.locality, [p.city, p.postcode].filter(Boolean).join(' ')].filter(Boolean).join(', ');
}

function drawMap(box: HTMLElement, lat: number, lon: number) {
  const z = 16, n = 2 ** z;
  const x = ((lon + 180) / 360) * n;
  const y = ((1 - Math.asinh(Math.tan((lat * Math.PI) / 180)) / Math.PI) / 2) * n;
  const tx = Math.floor(x), ty = Math.floor(y);
  const grid = document.createElement('div');
  grid.className = 'maptiles';
  for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
    const img = new Image(256, 256);
    img.alt = '';
    img.src = `https://tile.openstreetmap.org/${z}/${tx + dx}/${ty + dy}.png`;
    grid.append(img);
  }
  const scale = (box.clientWidth || 80) / 200;
  grid.style.transform = `scale(${scale}) translate(${100 - (x - tx + 1) * 256}px, ${100 - (y - ty + 1) * 256}px)`;
  box.querySelector('img, .maptiles')?.remove();
  box.prepend(grid);
}

export function initStampDemo(root: HTMLElement) {
  const button = root.querySelector<HTMLButtonElement>('[data-try]')!;
  const status = root.querySelector<HTMLElement>('[data-try-status]')!;
  const stamp = root.querySelector<HTMLElement>('.stamp')!;
  const q = <T extends HTMLElement>(s: string) => root.querySelector<T>(s)!;
  const say = (t: string) => { status.textContent = t; };

  const clock = q('[data-stamp-time]');
  const tick = () => { if (!root.dataset.live) clock.textContent = stampTime(); };
  tick();
  setInterval(tick, 15000);

  button.addEventListener('click', async () => {
    if (!('geolocation' in navigator)) { say('This browser can’t share a location.'); return; }
    button.disabled = true;
    say('Waiting for your location…');
    stamp.classList.add('updating');
    let pos: GeolocationPosition;
    try {
      pos = await new Promise((ok, fail) => navigator.geolocation.getCurrentPosition(ok, fail, { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }));
    } catch (e) {
      stamp.classList.remove('updating');
      button.disabled = false;
      say((e as GeolocationPositionError).code === 1 ? 'Location is blocked for this site. Allow it in your browser’s site settings and try again.' : 'Couldn’t get a fix. Try again near a window or outdoors.');
      return;
    }
    const { latitude: lat, longitude: lon, accuracy } = pos.coords;
    root.dataset.live = '1';
    q('[data-stamp-coords]').textContent = `Lat ${lat.toFixed(6)}° Long ${lon.toFixed(6)}°`;
    clock.textContent = stampTime();
    q('[data-gps]').textContent = `GPS ±${Math.round(accuracy)} m`;
    root.querySelector<HTMLElement>('[data-stamp-wx]')?.remove();
    q('[data-sample]').textContent = 'You';
    drawMap(q('[data-stamp-map]'), lat, lon);
    say('Finding the place you’re in…');

    let title = `${lat.toFixed(5)}°, ${lon.toFixed(5)}°`;
    try {
      const radius = Math.min(Math.max((accuracy * 1.5 + 15) / 1000, 0.03), 0.2).toFixed(3);
      const res = await fetch(`https://photon.komoot.io/reverse?lat=${lat}&lon=${lon}&limit=15&radius=${radius}`);
      const features = ((await res.json()).features ?? []) as Feature[];
      const venue = chooseVenue(features, lat, lon, accuracy);
      if (venue) {
        title = [venue.name, venue.street, venue.city].filter(Boolean).join(', ');
        say(`Named after ${venue.name}, ${Math.round(venue.d)} m from your fix — what GeoSnap would stamp.`);
      } else {
        const street = streetLabel(features);
        if (street) title = street;
        say(accuracy > 60
          ? `Your fix is ±${Math.round(accuracy)} m — too loose to name a building, so the street is used. Phones outdoors do better.`
          : 'No named place inside your fix, so the street is used. GeoSnap does the same.');
      }
    } catch {
      say('Couldn’t reach the place lookup, so coordinates are shown — exactly what GeoSnap does offline.');
    }
    q('[data-stamp-title]').textContent = title;
    stamp.classList.remove('updating');
    button.disabled = false;
  });
}
