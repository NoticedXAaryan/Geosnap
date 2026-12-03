# GeoSnap product and implementation plan

The [Android release plan](docs/ANDROID-RELEASE-PLAN.md) tracks the current native Android product. The Expo milestone snapshot below is historical.

GeoSnap captures a photo or short video, records where and when it was taken, and helps the user turn it into either a visual keepsake or an organized work record. The same original can power an attractive photo strip for a trip recap and a plain field record for a client. Neither requires an account, a subscription, or a connection at the moment of capture.

**Progress (2026-11-19):** Milestone 1 (foundation — tokens, fonts, icons, empty-state art, docs) is implemented in-app. Milestone 2 is partially done (frozen shutter geotag snapshot + camera location status chip). Milestones 3–5 (trips, templates, work ZIP) are not started. Optional donations remain sandbox-ready and ungated. See `README.md` for the live status table.

This document is the Cursor implementation handoff. The current delivery consists of this plan, art, theme tokens, and editable template specifications. Implement the milestones in order. Keep each phase reviewable and retain the current camera, gallery, map, preview, permissions, donation, and overlay preferences through the migration.

![GeoSnap flow from capture and place review to a photo strip or work record](assets/brand-v2/product-flow.png)

1. Capture a photo or video and save the time and available GPS fix with it.
2. Review the suggested place. Confirm it, correct the name, or show only the available location detail.
3. Save the original locally and optionally file it under a trip or project.
4. Use the same capture in an editable postcard or photo strip, or export it as a work record with selected metadata.

## What users should be able to do

- **Everyday capture.** Open the camera, take a picture, see the place label and how certain it is, then save. Use the default template without entering a title or opening an editor.
- **Business trip.** Create a trip called “Pune site visits,” set it active, and capture arrivals, meetings, site conditions, and receipts. See a date-ordered timeline, add quick categories, locate a capture by place or note, and share only the selected records. A trip is an optional container, so the regular camera stays fast.
- **Field documentation.** Capture before and after images, record an observation, verify or correct the place name, and export originals plus a record describing the capture. A recipient can distinguish measured location, a suggested label, and a user edit.
- **Editorial sharing.** Select one to six captures, pick a postcard, photo strip, or contact sheet, adjust the crops and labels, and export without exposing a private address if the user chooses to hide it.

## Existing app and where to work

- Expo SDK 58 with Expo Router. Existing routes are in `app/`. Read the pinned Expo SDK documentation and relevant package API docs before coding. Use **npm** for the app (`package-lock.json`); branding scripts under `scripts/branding/` keep their own pnpm lockfile.
- `app/(tabs)/index.tsx` is the camera. `app/preview.tsx` currently reads live location state and saves a capture. Introduce a frozen capture snapshot at shutter time and pass an ID or temporary draft, rather than relying on a changing context when the user confirms.
- `context/LocationContext.tsx` owns the live fix and reverse lookup. It uses a balanced accuracy request and multiple fallbacks. Introduce explicit fix/lookup status and candidate ranking there or in small testable modules. A reverse lookup response is tied to its capture or fix ID.
- `components/GeotagOverlay.tsx` and `lib/geotag.ts` implement the existing pill, minimal, bold, compact, and card styles. Preserve saved preference values. Refactor the renderer to consume semantic theme tokens and structured fields. Keep existing formatting available for imported legacy records.
- `context/MediaContext.tsx` stores the gallery index in AsyncStorage. Move record and trip queries to transactional local storage when the trip feature lands. `lib/media.ts` has the photo preparation and platform album save path. Test actual outputs before promising burned-in, EXIF, or archival behavior.
- `app/(tabs)/gallery.tsx`, `app/(tabs)/map.tsx`, and `app/media/[id].tsx` provide browsing and review. Keep the native map and its web fallback. Add trips as an entry in the Gallery, and add a quick active-trip picker in the camera when trip support is ready.
- Avoid touching the donation flow. Run existing tests, typecheck, and lint. The baseline previously reported a route type error in `components/ExternalLink.tsx` and lacked ESLint setup. Confirm baseline and keep unrelated fixes separately reviewable.

## Capture and location

The camera shows one quiet line such as “Getting location…”, “Near MG Road, Pune · ±35 m”, “Place pending”, or “Location off.” Put the full source and freshness details in the preview. A missing fix must never block the shutter or save.

1. While the camera is open, request foreground location if the user enables tagging. Keep the latest fix with its sampling time. Stop watching when the screen is inactive. Use a sensible balanced mode while framing, and attempt a higher accuracy fix when appropriate on devices and permissions that support it. Avoid holding the capture or keeping the screen busy for more than a brief bounded attempt.
2. On shutter, freeze a fix sampled within 15 seconds as an initial product default. Compare capture time and fix time, store reported accuracy in meters, and keep unknown accuracy null. A stale, denied, timed-out, or unavailable fix must be labeled accordingly. Do not infer a location from the phone subsequently moving. A late fix may attach only if its measurement timestamp falls within the capture window and meets acceptance criteria. Otherwise invite the user to add a place manually.
3. Resolve the frozen coordinates asynchronously. Store a stable provider ID when present, returned coordinates or geometry, candidate type, distance to fix, structured address, lookup time, provider, and attribution if required. Use cached candidates offline only when the candidate still covers the new fix and at the same appropriate precision. Otherwise retain the coordinates and queue a lookup with user permission. Debounce live lookups, back off failures, honor provider/cache limits, and discard stale responses.
4. Rank candidates by geographic containment or distance, reported horizontal uncertainty, and specificity. Prefer a mapped entrance or building that contains the fix, then a plausible nearby named venue, then street, locality, or coordinates. Do not choose a distant named venue just because it has a name. Use haversine distance on point candidates, geometry checks for supported provider footprints, and never treat a centroid as proof of a storefront. Reverse geocoders may return postal addresses without nearby venue data. Use nearby-place candidates only through a provider feature configured for this purpose and consistent with its terms.
5. Initial review thresholds: consider “Matched place” only with a fresh fix of 25 m or better and an unambiguous match with appropriate provider detail, such as a containing building with one named venue. If the fix is uncertain, multiple nearby candidates plausibly fit, or only a coarse place is returned, display “Near [name]” or the district/city. Prefer a coarser label above 75 m accuracy, and show reported accuracy where it informs decisions. Treat thresholds as starting values to validate in dense streets, indoors, and rural areas. Never promise precise venue detection, building floor, or attendance. The word “matched” describes the lookup, not verification of presence.
6. In Preview and Capture Details, tap the place to open a picker with suggested place, nearby candidates and distances, “Name this place”, “Coordinates only”, and “Hide location”. Preserve the original measured fix and lookup separately. Store correction reason optionally, edited time, and whether the chosen text was user-entered or selected. Do not turn a manually positioned pin into a measured fix. Show “Edited place” in the field record, and never silently rewrite names already reviewed by a user when the provider refreshes.

Save capture time as UTC ISO 8601 with original time zone ID or local offset when available. Keep the captured timestamp stable if the user travels or changes device time zone. Do not claim device timestamps prove an event.

## Design system and reusable components

Use `assets/brand-v2/tokens.json` as the semantic source. Light uses warm paper and cobalt. Dark uses midnight and periwinkle. Tangerine marks selection or decorative details, with labels or shape changes for state. Include System, Light, and Dark settings for app chrome. Export theme is chosen per draft and is independent of app appearance. An overlay on live camera imagery uses a sufficiently opaque backing for readability. Keep 48-unit touch targets, visible focus on web, Dynamic Type, screen reader names, labeled icons, reduced motion, and no sideways-only gesture for primary actions.

- **Capture controls.** Thumb reachable shutter, photo/video selector, flash and flip controls, and one location status chip. Move infrequently used controls into a sheet. Use accessibility names and state for all icon-only buttons.
- **Geotag stamp.** Typography, spacing, and optional contrasting plate are real UI. Compose with measured or edited location fields, never an image containing sample data. The blank plates in the kit are graphics references or assets for controlled fixed layout exports. Use runtime shapes for labels of varying length. Wrap names or move long details to a record panel. Keep a photo’s main subject visible with editable alignment and scale.
- **Capture card.** Thumbnail, one place line, local date, and optional work category. In business views add project and review marker as text, avoid piling badges onto the image. Offer list and photo grid; map and timeline share the underlying selection.
- **Empty and permission states.** Artwork comes from the kit. Gallery offers “Open camera.” Map explains that geotagged captures appear when saved. Location permission screen explains the benefit and offers a clear skip. The original photo library and camera permissions are requested only when the user uses the relevant action.
- **Typeface roles.** Sora 600 for headings and brand, Manrope 400/600 for labels and body, Space Mono for coordinates and capture metadata. Bundle local licensed files from `assets/brand/fonts/`. Support system and Unicode fallbacks for local place names, including Indic scripts. Test wrapping without needing English transliteration. Essential metadata text must pass 4.5:1 contrast on its selected surface.

## Template editor and exports

Use `assets/brand-v2/templates.json` as the initial product contract. Ship all six presets in both themes. Every new export starts with a beautiful usable default. Allow three editing layers in one bottom sheet: “Layout” for theme, ratio, and order, “Photo” for crop, and “Details” for caption, stamp, fields, and privacy. Offer reset, undo for crop/reorder, a preview at actual proportions, and a prior export that can be reopened. Include a no-template original export. Default to simple single-photo editing unless the user selects multiple captures.

| Preset | Layout and editable elements |
| --- | --- |
| Place caption | One immersive photo, opaque location pill or plate, movable anchor, optional date |
| Postcard | One paper-framed photo, adjustable crop, editable short title, photo-credit space if supplied |
| Photo strip | Up to three stacked frames, adjustable order and crop, optional caption per frame and date heading |
| Field record | Photo plus separate readable record panel, project and notes fields, original or edited location labels, fit image without forced crop by default |
| Before and after | Two numbered positions with editable labels; each photo retains independent time and place |
| Trip contact sheet | Up to six tiles with real place and local time below cell, reorderable, compact trip title |

Keep originals immutable and rendering settings versioned. Store crop as normalized bounds with image orientation interpreted correctly, stamp anchor and opacity, visible fields order, ratio, theme, and templates by ID plus version. Use shared layout logic for preview and export. Ensure selection is reversible, preserve user edits while switching theme, and prevent field-data overlap at actual output resolution. Provide accessible reorder buttons alongside drag if drag is available. Existing video preview and original export stay supported. Ship image composition first; treat burned-in video overlays as separate later work with real native codec/export verification.

Export a styled copy as JPEG or PNG, a plain original, or a work package. Work package minimum is original file(s) plus CSV and JSON manifest, delivered as a shareable ZIP where supported. Include capture ID, filename, original timestamp/offset, displayed label, source, coordinates/accuracy when enabled, field status, project/category/notes, and export time. Consider optional SHA-256 for original files to detect byte changes after export; hashing does not authenticate the capture. PDF contact sheet is a follow-up. Let the user preview exactly which location and note fields leave the device. If hiding coordinates, omit them from visible artwork, EXIF/GPS tags, CSV/JSON, filenames, and other included attachments. An original containing location can only be shared unchanged when the UI clearly indicates it includes that data. Validate date/CSV escaping, spreadsheet formula injection, and a recipient’s ability to open the package.

## Organizing work

Add optional trips/projects with title, date range, client or site nickname, notes, and an active/archived state. A capture can be added during capture or moved later. Start with one optional project per capture and short categories such as Site, Meeting, Receipt, and Travel. Include an Unfiled view, search by label/date/project/note, filter by category and kind, and map/timeline views. Batch-select, add to trip, export, and remove from trip without deleting originals. Provide deliberate confirmation for deleting stored originals and predictable handling when an external album copy exists.

Use local-first structured storage. Keep originals and thumbnails under app-managed durable storage, not temporary camera URIs. Migrate existing records idempotently, preserving original IDs, preferences, and overlay text. Record incomplete imports and handle recovery after interrupted disk writes. Keep thumbnails bounded, list rendering virtualized, and indexing incremental on modest devices. Store exact locations locally unless the user requests online lookup or export and disclose configured lookup transmission. Avoid account and cloud requirements in the first release. Offline capture, organization, manual labels, basic templates, and original exports must work at zero cost to the user. Donation stays optional. Place-provider keys and privileged quotas belong server-side if introduced, never embedded in client code.

## Data contract

- **Capture:** ID, media kind, durable URI/thumbnail, byte size, dimensions, capture time and zone, optional trip ID, category, notes, original legacy text.
- **Location measurement:** capture ID, measured lat/lng, reported accuracy in meters, measured timestamp, permission precision, source, and fix status. Never overwrite this row with presentation edits.
- **Resolved place:** capture ID, lookup provider and result ID, candidate type and precision, point/footprint reference where allowed, structured and display address, distance, confidence status, time, and optional user override separate from provider result.
- **Trip:** ID, title, optional client/site, dates, notes, archived date, created/updated times. **Draft:** template ID/version, ordered references, crop frames, field settings, export privacy and theme. **Export:** its ID, draft and capture IDs, created time and a snapshot of exported fields.

## Implementation order and acceptance checks

1. **Foundation.** Audit current behavior and baseline. Add themed semantic tokens and reusable image registry, lock editable preset schema, and wire onboarding/empty assets. Check both themes at 360 px width, large text, keyboard focus on web, and contrast. No new dependencies for basic artwork.
2. **Correctness first.** Implement frozen snapshot, stale/denied/offline states, candidate ranking, correction flow, and durable originals. Tests must cover two venues within the uncertainty radius, an exact building hit, stale fix, delayed responses arriving in the wrong order, offline save/reconnect, a manual correction, and unknown accuracy. Simulate moving the device after shutter. The saved position and timestamp must stay bound to the capture.
3. **Personal and business organization.** Add safe migration, active trip, gallery filters, timeline, notes, and batch selection. Test app restart, a failed migration retry, a deleted trip, older media, and 1,000 captures. Saving an unfiled image should remain a short flow.
4. **Editable templates.** Implement the six presets and photo composition/export. Check preview/export agreement, crops, long and non-Latin place names, low-light photos, 1–6 slots, original preservation, and reopening saved drafts. Review representative results on a small Android device and iOS.
5. **Work export.** Produce ZIP with files and structured manifest. Verify byte equality of original outputs, optional hash, CSV escaping, date round trips, privacy scrubbing including EXIF, and graceful platform fallback. Export with no subscription or account. Test a sample Field record in a second app on device.

Use the generated workplace sample photos for visual QA. They are fictional and must never be presented as evidence of a real site, coordinates, or trip. The supplied design system covers the art and implementation behavior. Real field accuracy and export compatibility require on-device validation before release.
