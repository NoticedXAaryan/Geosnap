# Android product and release plan

Updated 3 December 2026. The delivery target is the native Android application under `v1-android`, package `com.geosnap.app`, minimum Android 8.0 (API 26). The root Expo project is retained for compatibility. Product development and release validation prioritize Android.

## Current position

GeoSnap has a working local capture loop. A shutter press saves the original, time and available location. A background worker prepares a separate stamped copy and thumbnail. The gallery supports date groups, search, place editing, categories, maps and selection. The camera exposes lens-dependent focus, exposure, zoom and white balance controls. Support remains optional.

The Android build now supports active trips, batch filing, editable photo layouts, original-file work packages and a link to the source repository in Settings. These features are ready for hands-on testing. Stock-camera parity has yet to be measured.

| Workstream | Delivered | How to use it |
| --- | --- | --- |
| Capture | Best requests high-resolution stills and quality-priority processing. Preview negotiates its own resolution. Supported lenses expose HDR and Night through CameraX Extensions, with standard capture as fallback. | Open Camera. For vendor processing, expand the camera controls and choose an available mode. |
| Organization | Named trips, an active trip for new captures, unfiled captures, per-trip gallery timelines, batch move and removal from a trip. Older records open as unfiled. | Choose **Settings → Saving & trips → File new captures under**. Long-press photos for **Move to trip**. Choose Unfiled to remove the association. |
| Photo layouts | Place caption, postcard, field record, photo strip, before and after, and contact sheet. Available layouts depend on selection size. Dark/light paper, title, fit/fill, per-frame crop anchor, order and field controls. | Select 1–6 photos and choose **Create photo layout**. Share the preview JPEG. Reopen the same selection to resume the last saved draft. |
| Work exports | CSV, or ZIP with CSV, JSON manifest and eligible original files. The manifest maps IDs to numbered files and includes byte counts and SHA-256. ZIP construction streams files on a background thread. | Long-press a gallery item, select the records and tap Export. Choose location and notes, then **Share CSV** or **Create ZIP**. |
| Trip management | Trips have a cover, dates, places and straight-line distance. Rename, export to KML, choose the active trip, or delete without losing photos. | Tap **Manage** in the trip row on Photos, or **Settings → Saving & trips → Manage trips**. |
| Safety | Deletes can be undone and stay in Recently deleted for 30 days. Records survive a damaged index. A ZIP backup restores originals, stamped copies, notes and trips without replacing anything. | **Settings → Storage & backup**. |
| Map exports | KML and GPX of the selected captures. Hidden locations are left out. | Select photos, tap Export, choose a map format. |
| Transparency | Settings exposes the source repository and retains optional support. | Open **Settings → About → Source repository**. |

## Verification on 3 December 2026

- The debug APK built and installed on an API 34 emulator. With permissions already granted, the camera opened and saved a simulated photo, a stamped JPEG and a gallery record. The record survived a cold restart.
- Android opened its share sheet for a postcard JPEG and a work ZIP. The archived original matched the saved camera file byte for byte and its SHA-256 matched the manifest. A second ZIP with location and notes disabled contained only the CSV and manifest. Address, place label, coordinates and notes were empty in the CSV.
- All 33 Android unit tests passed. Android lint reported 0 errors and 29 warnings. The Expo compatibility project passed its typecheck and all 91 unit tests.
- No physical handset participated. Lens-specific HDR/Night behavior, real low-light detail, sustained capture speed and stock-camera comparisons remain field-test gates.
- The GitHub repository is public. Settings links to the source and release updates.

## Image quality acceptance

The immutable original is the reference for optical quality. Stamped images use a separate JPEG pipeline with a 4096-pixel long-edge cap. Photo layouts are 1440 pixels wide. The original in a work package retains its source bytes.

1. On a recent Pixel, a Samsung device and a modest Android phone, take three paired sets with GeoSnap and the stock camera. Use the same lens, framing, 1× zoom, subject distance and lighting. Include daylight texture, backlit faces, indoor movement, a close-focus subject and a static low-light scene.
2. Compare full-resolution originals at the same display scale. Record dimensions, file size, shutter-to-save time, focus misses, clipped highlights, skin tone, noise and motion blur. Compare Standard with each supported vendor extension separately.
3. Repeat in portrait and landscape, with front and rear cameras, flash and each frame shape. Switch lenses, background the app, resume, deny location and repeat offline. Acceptance requires a readable original after restart for every successful shutter confirmation.
4. Investigate reproducible losses with the original, camera model, OS and selected mode. Promote a mode to the default only after paired tests show a repeatable benefit without unacceptable delay or motion blur.

## Export acceptance

- **Archival handoff.** Unzip on Android and a desktop. For each attached file, compare SHA-256 and byte length with the original. Join its manifest ID to the CSV. Test missing originals, a large video, multiple captures and a full cache. A failed package must never open the share sheet.
- **Privacy.** Hidden and coordinates-only records omit original media in ZIP. Turning location off omits all originals and structured location values. Notes are independent free text and may name a place. Test with GPS-tagged images, video, and a unique address in a note. Inspect attachments, filenames, CSV and JSON. For sanitized image sharing, use a layout with place and notes off and inspect the rendered text and EXIF.
- **Layout review.** Open each preset with its permitted selection counts. Check fit/fill, crop position, title, ordering, both themes, font scaling and Marathi place names. Compare the shared JPEG to the preview and verify that originals survive edits, reset and deletion of a draft.
- **Recipient compatibility.** Open an exported JPEG, CSV and ZIP in a second Android app. Verify trip filters before batch export, dates across time zones, negative coordinates, commas, quotation marks and formula-like notes.

## Release sequence

| Gate | Owner | Exit evidence |
| --- | --- | --- |
| Engineering build | Android engineer | Debug APK assembles. Unit tests and Android lint run. Install on an API 34 emulator and exercise capture, gallery, layout and ZIP through the Android share sheet. |
| Field validation | Product and QA | Attach the paired camera results, test a real GPS fix and verify denial/offline handling, restart, video audio/sync, album copies and an original-file export. |
| Distribution | Release owner | Use the established private signing key. Verify signature continuity and an upgrade over the last distributed APK retaining photos and trips. Publish a signed release only after these checks. |

## Follow-up product work

| Priority | Scope | Completion criterion |
| --- | --- | --- |
| P1 | Place confidence and provider coverage | Evaluate two adjacent venues, uncertain fixes and offline lookup. Only describe an unambiguous venue as matched when the available provider evidence supports it. |
| P1 | Recovery under storage pressure | Interrupt capture processing and large exports on a low-storage phone. Verify pending work resumes, old records survive, and failures are visible with an actionable retry. |
| P2 | Trip details | Add editable site/client, trip dates, archive and project-scoped maps. Validate archive/reassignment against a 1,000-capture library. |
| P2 | Editorial workflow | Add multiple named drafts, editable per-frame captions, finer crop controls and export history. Reopen after restart and handle source deletion gracefully. |
| P2 | Distribution hardening | Exercise API 26 and a current Android release, smoke-test a minified signed build, and review remaining Android lint warnings before public release. |
