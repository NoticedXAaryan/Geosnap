// Clear View config for GeoSnap (Expo Router web build on Metro). Docs: https://github.com/NoticedXAaryan/ClearView/blob/main/docs/configuration.md
// Run `npm run web` first (port 8081), then `npx clearview up`.
// Expo Router routes are not auto-discovered, so every screen and state is listed below.

const BASE = 'http://localhost:8081';
const CAPTURES_KEY = 'geosnap.captures.v2';
const PREFS_KEY = 'geosnap.preferences.v1';
const sample = (name) => `/assets/?unstable_path=.%2Fassets%2Fbrand-v2%2Fsamples/${name}.png`;

/** Five fictional captures across three days (sample photos are illustrative, not real sites). */
function demoCaptures() {
  const day = 86400000;
  const now = Date.now();
  const mk = (id, ageMs, img, category, note, loc) => {
    const at = new Date(now - ageMs).toISOString();
    const c = { schema: 2, id, kind: 'photo', uri: sample(img), stampedUri: null, width: 1536, height: 1152, capturedAt: at, tzOffsetMinutes: 330, fix: null, fixStatus: 'none', fixAgeMs: null, place: null, override: null, note, category, albumAssetId: null };
    if (loc) {
      c.fix = { latitude: loc.lat, longitude: loc.lng, accuracy: loc.acc, altitude: null, timestamp: at };
      c.fixStatus = loc.status ?? 'fresh';
      c.fixAgeMs = 2000;
      c.place = { label: loc.label, address: `${loc.label}, Maharashtra, India`, city: 'Pune', source: 'nominatim', resolvedAt: at, forLatitude: loc.lat, forLongitude: loc.lng };
      c.weather = { tempC: 28, humidity: 61, windKmh: 9, code: 2 };
      if (loc.hidden) c.override = { kind: 'hidden', editedAt: at };
    }
    return c;
  };
  return [
    mk('demo-1', 10 * 60000, 'site-walk', 'site', 'North wall crack', { lat: 18.5913, lng: 73.7389, acc: 9, label: 'Hinjewadi Phase 1, Pune' }),
    mk('demo-2', 40 * 60000, 'meeting-room', 'meeting', '', { lat: 18.559, lng: 73.7868, acc: 22, label: 'Baner Road, Pune' }),
    mk('demo-3', day + 3600000, 'arrival', 'travel', '', { lat: 18.5074, lng: 73.8077, acc: 64, label: 'Kothrud, Pune', status: 'stale' }),
    mk('demo-4', day + 7200000, 'site-walk', null, 'Indoor, no GPS', null),
    mk('demo-5', 3 * day, 'meeting-room', 'personal', '', { lat: 18.52, lng: 73.85, acc: 12, label: 'Home street, Pune', hidden: true }),
  ];
}

/** Seed local storage (and optionally grant camera/GPS) before any screen loads. */
const seed = ({ onboarded = true, captures = [], grant = true, online = false } = {}) => ({
  type: 'script',
  run: async ({ page, context }) => {
    if (grant) {
      await context.grantPermissions(['camera', 'microphone', 'geolocation'], { origin: BASE });
      await context.setGeolocation({ latitude: 18.5913, longitude: 73.7389, accuracy: 9 });
    }
    await page.goto(BASE, { waitUntil: 'domcontentloaded' });
    await page.evaluate(
      ([pk, ck, prefs, caps]) => {
        localStorage.clear();
        localStorage.setItem(pk, JSON.stringify(prefs));
        localStorage.setItem(ck, JSON.stringify(caps));
      },
      [PREFS_KEY, CAPTURES_KEY, { onboardingComplete: onboarded, onlineLookup: online }, captures],
    );
    return true;
  },
});

const tap = (id) => async ({ page }) => {
  await page.locator(`[data-testid="${id}"]`).first().click();
  await page.waitForTimeout(900);
};
const camReady = '[data-testid="shutter-button"]';

export default {
  name: 'GeoSnap',
  devices: {
    phone: { viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true },
    'tall-phone': { viewport: { width: 412, height: 915 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true },
    'small-phone': { viewport: { width: 360, height: 740 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true },
  },
  // Fake camera and microphone so the live viewfinder can be captured in headless Chromium.
  browser: { args: ['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream'] },
  capture: { settleMs: 2500, timeoutMs: 90000, fullPage: false },
  checks: { ignoreConsole: [/React DevTools/, /Download the React DevTools/], ignoreRequests: ['openstreetmap.org', 'tile.openstreetmap.org'] },
  auth: {
    firstRun: seed({ onboarded: false, grant: false }),
    noAccess: seed({ onboarded: true, grant: false }),
    empty: seed({ onboarded: true }),
    demo: seed({ onboarded: true, captures: demoCaptures(), online: true }),
  },
  apps: [
    {
      name: 'GeoSnap web',
      id: 'web',
      baseUrl: BASE,
      auth: 'demo',
      screens: [
        { name: 'Onboarding', path: '/onboarding', auth: 'firstRun', waitFor: '[data-testid="onboarding-screen"]' },
        { name: 'Permissions · second chance', path: '/permissions?from=onboarding', auth: 'noAccess', waitFor: '[data-testid="permissions-screen"]' },
        { name: 'Photos · empty', path: '/', auth: 'empty', waitFor: '[data-testid="gallery-empty"]' },
        { name: 'Photos · home', path: '/', waitFor: '[data-testid="gallery-item-demo-1"]' },
        { name: 'Photos · select mode', path: '/', waitFor: '[data-testid="gallery-item-demo-1"]', prepare: async ({ page }) => { const el = page.locator('[data-testid="gallery-item-demo-1"]'); const b = await el.boundingBox(); await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2); await page.mouse.down(); await page.waitForTimeout(700); await page.mouse.up(); await page.waitForTimeout(600); } },
        { name: 'Photos · one day', path: `/?day=${new Date(Date.now() + 330 * 60000).toISOString().slice(0, 10)}`, waitFor: '[data-testid="gallery-day-filter"]' },
        { name: 'Calendar', path: '/calendar', waitFor: '[data-testid="calendar-screen"]' },
        { name: 'Calendar · empty', path: '/calendar', auth: 'empty', waitFor: '[data-testid="calendar-screen"]' },
        { name: 'Onboarding · page 3 (permissions)', path: '/onboarding', auth: 'firstRun', waitFor: '[data-testid="onboarding-next"]', prepare: async ({ page }) => { await page.locator('[data-testid="onboarding-next"]').click(); await page.waitForTimeout(600); await page.locator('[data-testid="onboarding-next"]').click(); await page.waitForTimeout(900); } },
        { name: 'Camera · photo', path: '/camera', waitFor: camReady },
        { name: 'Camera · video', path: '/camera', waitFor: camReady, prepare: tap('mode-video') },
        { name: 'Camera · 2x zoom', path: '/camera', waitFor: camReady, prepare: tap('zoom-2') },
        { name: 'Camera · square 1:1', path: '/camera', waitFor: camReady, prepare: async ({ page }) => { await page.locator('[data-testid="pro-ratio"]').click(); await page.waitForTimeout(500); await page.locator('[data-testid="pro-ratio"]').click(); await page.waitForTimeout(1200); } },
        { name: 'Camera · pro panel', path: '/camera', waitFor: camReady, prepare: tap('camera-settings') },
        { name: 'Camera · recent drawer', path: '/camera', waitFor: camReady, prepare: tap('camera-back-tab') },
        { name: 'Camera · no permission', path: '/camera', auth: 'noAccess', waitFor: '[data-testid="camera-permission-button"]' },
        { name: 'Photo viewer', path: '/media/demo-1', waitFor: '[data-testid="media-detail-screen"]' },
        { name: 'Photo · map and details', path: '/media/demo-1', waitFor: '[data-testid="media-info"]', prepare: tap('media-info') },
        { name: 'Photo · change place', path: '/media/demo-1', waitFor: '[data-testid="media-place"]', prepare: tap('media-place') },
        { name: 'Photo · no GPS', path: '/media/demo-4', waitFor: '[data-testid="media-info"]', prepare: tap('media-info') },
        { name: 'Places', path: '/map', waitFor: '[data-testid="map-screen"]' },
        { name: 'Settings', path: '/settings', waitFor: '[data-testid="settings-screen"]' },
        { name: 'Permissions', path: '/permissions', waitFor: '[data-testid="permissions-screen"]' },
        { name: 'Support', path: '/support', waitFor: '[data-testid="support-screen"]' },
      ],
    },
  ],
  flows: [
    {
      name: 'Burst capture: three shots, no forms',
      app: 'web',
      device: 'phone',
      auth: 'empty',
      startPath: '/',
      description: 'Open the camera from Photos, take three photos in a row, open the recent-shots tray, then a photo with its map.',
      run: async ({ page, step }) => {
        const t = (id) => page.locator(`[data-testid="${id}"]`).first();
        await t('gallery-empty').waitFor();
        await step('Photos home (empty)');
        await t('open-camera').click();
        await t('shutter-button').waitFor();
        await page.waitForTimeout(2500);
        await step('Camera open');
        for (let i = 0; i < 3; i += 1) {
          await t('shutter-button').click();
          await page.waitForTimeout(1200);
        }
        await step('After three shots (thumbnail updated, no forms)');
        await t('camera-back-tab').click();
        await t('recent-drawer').waitFor();
        await step('Recent photos drawer (pull tab)');
        await t('recent-open-photos').click();
        await page.locator('[data-testid="gallery-screen"]:visible').first().waitFor();
        await page.waitForTimeout(1500);
        await step('Back in Photos with the three shots');
      },
    },
    {
      name: 'First run: onboarding to Photos',
      app: 'web',
      device: 'phone',
      auth: 'firstRun',
      startPath: '/onboarding',
      run: async ({ page, step }) => {
        const t = (id) => page.locator(`[data-testid="${id}"]`).first();
        await t('onboarding-screen').waitFor();
        await step('Onboarding');
        await t('onboarding-skip').click();
        // The stack keeps earlier screens mounted, so wait for the visible Photos screen.
        await page.locator('[data-testid="gallery-screen"]:visible').first().waitFor();
        await step('Photos home after skipping');
      },
    },
  ],
  map: { databases: [], infra: {} },
  agents: {},
};
