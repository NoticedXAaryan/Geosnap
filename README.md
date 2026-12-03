# GeoSnap

GeoSnap is an Android camera for geotagged photos and videos. The current Android application uses Kotlin, Jetpack Compose and CameraX in `v1-android/`. See the [Android product and release plan](docs/ANDROID-RELEASE-PLAN.md) for feature status, camera benchmarks, export behavior and release gates.

## Build the Android app

From `v1-android/`, run `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` on Windows, or `./gradlew` with the same tasks on Linux/macOS. Configure the Android SDK first. Install `app/build/outputs/apk/debug/app-debug.apk` with `adb install -r`. Use the established release signing key for distribution.

## Expo SDK 58 app

The remainder of this README describes the earlier Expo implementation.

Free, local-first geotag camera. No account, no subscriptions. Support is an optional link to the developer's website.

## Design

Rebuilt from the owner's UI references (`docs/ui-reference/README.md`). Dark first: ink canvas `#0C0C0E`, graphite cards, bone text. Survey yellow `#F5C451` marks selection and active camera values, coral marks chips and badges, and fern marks a good GPS fix. Headlines use Sora, body text Manrope, coordinates Space Mono. Icons are Ionicons (`@expo/vector-icons`) and glass surfaces use `expo-blur`. Tokens live in `lib/theme.ts`; components are in `components/ui.tsx` (pill `Button` with an arrow chip, glass `IconButton`, `Chip` with a count badge, `Card`, `Sheet`).

- **Onboarding:** three swipeable pages with a big rounded card, page dots and a Next pill. The last page asks for every permission.
- **Navigation:** a floating glass pill bar with exactly three buttons: Photos · [big camera] · Places. Calendar, Select, Search and Settings sit in the Photos header.
- **Photos:** a big title, glass circle actions, chips with counts, and day groups of rounded portrait tiles. **Calendar** scrolls through 12 months back (or your first capture) to 3 months ahead, opens on today, and each day shows its photo; tap a day to filter Photos.
- **Camera:** circular top buttons and a yellow mode pill, a rounded viewfinder card (16:9 and video go full-bleed), zoom chips, a pro strip (**A · ZOOM · RATIO/QUALITY · TIMER · GRID** plus settings), a glass PHOTO/VIDEO switch and a white shutter.
- **Frames and quality:** 3:4 (full sensor), 9:16 and 1:1 (centre crop at full quality). Photo quality is Best (largest picture size, JPEG quality 1) or Space-saving. The viewfinder shows the photo exactly as it will be saved, stamp included.
- **Glass:** native Liquid Glass on iOS 26 (`expo-glass-effect`). Elsewhere it's a blur with a translucent fill and sheen. Android 11 and older get a plain translucent fill so low-end phones stay smooth.
- **Performance:** a 480 px thumbnail is made for each photo in the background, so grids, the calendar and map markers never decode full-size originals.
- **Stamp:** the default is the **Map card**: a mini OpenStreetMap tile with a pin, the full address, Lat/Long, time with GMT offset, and weather from Open-Meteo. Map tiles and weather load only when Online address lookup is on.

**Pro controls:** `expo-camera` exposes zoom, flash, torch, lens, video quality, stabilisation and shutter sound on phones. Manual exposure, ISO and white balance are not available through it. Adding them means switching the capture engine to `react-native-vision-camera` (development build), which needs on-device testing.

## Features

- **Onboarding and permissions:** one Get started button asks for camera, location, microphone and photo library in turn. If camera or location is refused, a second-chance screen lists each permission with Allow (system prompt again) or Open settings (when the phone blocks re-asking). Also at Settings → Permissions.
- **Camera:** photo/video, flash, flashlight, flip, zoom presets, a live stamp preview, and one location chip (accuracy, place, stale/off states). GPS runs only while the camera is open.
- **Shoot fast:** shots save instantly (no form), so you can take several in a row; a toast confirms each save and the thumbnail opens this session's shots. The place lookup, stamped copy and album save finish in the background (`components/CaptureProcessor.tsx`). Turn on Review after each shot to get the old review screen.
- **Frozen at the shutter:** fixes up to 15 s old are *fresh*, up to 5 min are *stale* (labelled), and anything older is dropped (never a 0,0 placeholder). GPS is written to the original photo's EXIF via `additionalExif` (unverified on a device).
- **Review before save (optional):** the photo at its true aspect ratio with the stamp; place editor (suggested / custom name / coordinates only / hidden); note; category.
- **Saving:** the original is copied to durable app storage and never modified. A stamped copy is rendered from the exact preview view (`react-native-view-shot`). The phone album gets the stamped copy, the original, or nothing (Settings).
- **Gallery:** search (place, address, note), filters (kind and category), and CSV export with formula-injection escaping. Hidden locations are left out.
- **Detail:** map of where it was taken (native map on phones, OpenStreetMap embed on web) with confirm, stamped/original toggle, video playback, place edit plus re-render of the stamped copy, notes, categories, share, Open in Maps, delete (removes files).
- **Map:** pins for captures with visible locations, fit to bounds. Web shows a list.
- **Settings:** stamp style/position/fields, album save mode, online lookup toggle (privacy), units, location permission, support link.
- **Migration:** v1 gallery records are migrated idempotently (IDs preserved; 0,0 placeholders become "No location").

Not yet: trips/projects, template editor (postcard/strip), ZIP work package, burned-in video stamps, light theme.

## Distribution (website APK)

```bash
npx eas-cli@latest build --platform android --profile website   # installable APK
```

Set `GOOGLE_MAPS_ANDROID_API_KEY` (EAS secret or `.env`) or the Map tab is blank in release builds. Keep the signing keystore; updates must use the same key.

## Setup

```bash
cp .env.example .env
npm install
```

| Key | Purpose |
| --- | --- |
| `EXPO_PUBLIC_GOOGLE_MAPS_API_KEY` | Optional Google reverse geocoding |
| `EXPO_PUBLIC_SUPPORT_URL` | Support page (default `https://aaaryan.space`) |
| `GOOGLE_MAPS_ANDROID_API_KEY` | Android Maps SDK key (build time) |

## Run

```bash
npm start              # Expo (scan QR / press w for web)
npm run web            # Web SPA on Metro
npm run android        # Android
npm run server:dev     # Donation API (sandbox without keys)
```

Web uses `"output": "single"` (SPA). Static SSR hid the client bundle and left a stuck spinner — do not switch back to `"static"` without hydration checks.

## Clear View (visual review)

[Clear View](https://github.com/NoticedXAaryan/ClearView) 0.2.1 is a dev dependency. `clearview.config.mjs` lists every screen and state (Expo Router routes are not auto-discovered), seeds demo data from `assets/brand-v2/samples/`, and uses a fake camera and GPS so the live viewfinder is captured.

```bash
npm run web            # app on :8081
npx clearview up       # capture 3 phone sizes, journeys, checks, health; serves the gallery on :6450
```

## Tests

```bash
npm test               # Jest unit tests
npm run typecheck      # tsc --noEmit
```

### Maestro E2E ([mobile-dev-inc/Maestro](https://github.com/mobile-dev-inc/Maestro))

Flows: `maestro/flows/` (`onboarding`, `navigate_tabs`, `donate_optional` → support link).

1. CLI on this machine: `C:\maestro\maestro\bin` (v2.12.1) — or install from [GitHub releases](https://github.com/mobile-dev-inc/Maestro/releases) (`maestro.zip`).
2. Install a **development/preview build** of `com.geosnap.app` (Expo Go alone will not match the Maestro `appId`).
3. `adb devices` then `npm run maestro:test`.

## Brand kits

| Path | Purpose |
| --- | --- |
| `assets/brand/` | Full marketing / platform identity kit |
| `assets/brand-v2/` | In-app icons, empty states, template frames, `tokens.json` |
| `scripts/branding/` | Regenerators (isolated pnpm tooling) |

Browse kits via each folder’s `index.html`.

## Project layout

```
app/           Expo Router screens
context/       Media, Preferences, Location
lib/           geotag, locationStatus, media, donations, theme, assets
server/        Express donation API (idempotent, sandbox-capable)
maestro/       E2E flows
__tests__/     Jest unit tests
```

## Implementation status vs product plan

| Milestone | Status |
| --- | --- |
| 1. Foundation (tokens, fonts, empty art, icon wiring) | **Done** |
| 2. Correctness (snapshot, freshness, place picker, durable originals) | **Mostly done** — multi-candidate nearby-venue ranking not implemented (reverse geocoder returns one result) |
| 3. Trips / organization | **Partial** — notes, categories, search, filters, CSV; trips not started |
| 4. Editable templates / exports | Spec in `templates.json` only |
| 5. Work package ZIP export | Not started |
| Support | Link to developer site; no in-app payments (`server/` donation API unused) |
| Subscriptions / paywalls | None |

## Scripts

| Script | Description |
| --- | --- |
| `start` / `android` / `web` | Expo |
| `test` / `test:unit` | Jest |
| `typecheck` | TypeScript |
| `server:dev` | Donation API |
| `maestro:test` | Maestro flows |
