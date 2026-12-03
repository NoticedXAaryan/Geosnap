# GeoSnap release audit — 2026-11-29

The [Android release plan](docs/ANDROID-RELEASE-PLAN.md) tracks the current native Android product. The Expo milestone snapshot below is historical.

## Automated checks (all run on this machine today)

| Check | Result |
| --- | --- |
| `npx expo-doctor` | 20/20 passed (after `npx expo install --fix`: expo 58.0.26 → ~58.1.0 plus 7 patch bumps) |
| `npm run typecheck` | Clean, 0 errors |
| `npm test` | 3 suites, 59/59 tests passed (Jest haste warning from `.expo/` fixed in `jest.config.js`) |
| `npx expo export` (android + web) | Both production bundles compile (Android Hermes 4.1 MB, web SPA) |
| Web run in the browser | Onboarding, Camera permission screen, Photos, Places, Settings, Capture detail: all render, 0 console errors |
| Seeded 2 captures (local storage) | Gallery grouping ("Today · Pune · 2 items"), filters, detail view with stamp, map list fallback all work; test data removed |

## Feature status

| Area | Status | Verified how |
| --- | --- | --- |
| Onboarding + permissions | Built | Web run |
| Camera (photo/video, flash, flip, timer, grid, zoom) | Built | Needs a real device: the browser pane has no camera |
| Frozen GPS fix at shutter, fresh/stale/none labels | Built | Unit tests (`fix.test.ts`) |
| Reverse geocoding (OSM / Google), place editor | Built | Unit tests (`place-stamp.test.ts`); live lookup needs a device |
| Stamped copy + untouched original | Built | Needs a device (`react-native-view-shot`) |
| EXIF GPS on the original | Built, **unverified** | Needs a device |
| Gallery: day groups, search, filters, multi-select | Built | Web run |
| CSV export with formula-injection escaping | Built | Unit tests (`data.test.ts`) |
| Detail: share, place edit, notes, category, delete | Built | Web run (render); share and delete need a device |
| Map (native) / list (web) | Built | Web list verified; native map needs an API key |
| Settings: appearance, stamp, save mode, privacy, units | Built | Web run |
| v1 → v2 data migration | Built | Unit tests |
| Optional support link (no paywall) | Built | Web run |
| Trips / projects (milestone 3) | **Not built** | — |
| Template editor: postcard, strip, field record… (milestone 4) | **Not built** | Spec only in `assets/brand-v2/templates.json` |
| ZIP work package export (milestone 5) | **Not built** | — |
| Multi-candidate nearby-venue ranking | **Not built** | Geocoder returns one result |

## Matt Pocock skills

`mattpocock-skills@claude-plugins-official` v1.2.3 is installed at user scope (all projects). The setup skill has been applied to this repo: GitHub Issues tracker, default triage labels, single-context domain docs (`docs/agents/*.md`, plus the `## Agent skills` block in `AGENTS.md`).

## Release blockers

1. **No `.env`, so `GOOGLE_MAPS_ANDROID_API_KEY` is unset.** The Places map is blank in a release APK. Create the key, restrict it to `com.geosnap.app` + signing SHA-1, and set it as an EAS secret.
2. **Nothing has been tested on a physical phone.** The camera, GPS, stamping, EXIF, album save and sharing can only be confirmed on a device (EAS `preview` APK + Maestro flows).
3. **The repo has no commits.** Every file is untracked, so there is no rollback point. Make an initial commit before more changes.

## Recommended order

1. Initial commit → EAS `preview` APK → on-device smoke test (Maestro + manual capture).
2. Milestone 3: trips/projects.
3. Milestone 4: templates.
4. Milestone 5: ZIP export.
5. Re-run this audit, then a production build.
