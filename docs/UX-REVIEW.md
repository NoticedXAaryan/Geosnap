# GeoSnap day-to-day UX review

December 2026. Reviewed on the API 34 emulator from the point of view of someone who uses GeoSnap every day: a site engineer, a traveller, or a parent photographing a family trip.

## What GeoSnap promises

1. **Look up, not down.** Open the app, shoot, and the place and time are saved. Nothing gets in the way.
2. **The stamp is right.** The place name has to match where you actually stood. A wrong name is worse than no name, because the photo becomes evidence of something false.
3. **Your originals are safe.** The untouched file is always kept. Stamping, layouts and exports are copies.
4. **Anyone can use it.** That includes a first-time smartphone user and someone with weaker eyesight.

The review measures each screen against these four promises.

## P0: breaks a promise

| # | What a user hits | Why it matters | Status |
|---|---|---|---|
| 1 | **The landscape preview shows the stamp on the wrong edge.** With the phone held sideways for a group photo, the live stamp still sits on the portrait bottom edge and runs up the side of the frame. The saved photo is now correct, but the preview doesn't show it. | People frame the shot around what they see. If the preview disagrees with the saved photo, they stop trusting it. | Fixed in this pass |
| 2 | **The map card stretches across landscape photos.** On a 4:3 landscape photo, the card becomes a long thin bar the full width of the frame. | It covers the bottom of a group photo, usually where people's faces and feet are. | Fixed in this pass |
| 3 | **Without a Google key, the venue name was a guess.** OSM reverse geocoding returns the nearest mapped object, which can be a small shop next to the hotel you're in. | This is the core-purpose problem. | Fixed: venues come from OpenStreetMap through Photon. The nearest real venue inside the GPS accuracy wins, large venues get a head start, and roads, signboards and areas are excluded. At the Taj test point the stamp now reads "Taj Mahal Palace", not the arcade shop. "Places nearby" is one tap from the photo title. A Google key still improves coverage in less-mapped areas. Public Overpass refuses app traffic when busy, so it isn't used. |
| 4 | **The stamp address is too long.** "…A Ward, Mumbai Zone 1, Mumbai, Mumbai City District, Maharashtra, 400001, India" wraps and truncates. | It's unreadable on the photo, and the useful part (venue and street) gets cut off. | Fixed: short form is venue, street, area, city, PIN |

## P1: daily friction

| # | What a user hits | Suggested fix | Status |
|---|---|---|---|
| 5 | **The camera settings panel opens at the top and covers the viewfinder.** Most of it is pro controls (ISO, shutter, white balance). The everyday choices, such as stamp style, which trip and photo quality, live in a separate Settings screen. | Dock the panel at the bottom where the thumb is. The first tab is **Basics**: stamp on/off, stamp style, file under trip, quality and resolution. Pro controls go in the other tabs. | Fixed in this pass |
| 6 | **Gestures can't be discovered.** Tap to focus, hold to lock, drag for brightness, swipe for video and double-tap to flip have no hints. | Show a one-time hint card the first time the camera opens. | Fixed in this pass |
| 7 | **"Wrong place?" is buried.** Correcting a place takes Details → Change place. | Tapping the place name on the photo opens the place picker directly. | Fixed in this pass |
| 8 | **Gallery thumbnails show a crushed stamp.** Thumbnails are cut from the stamped copy. | Make thumbnails from the original; the stamp is visible in the viewer. | Fixed in this pass |
| 9 | **"Saved" overlaps the GPS chip.** The confirmation draws on top of the chip text and both become unreadable. | Give the confirmation an opaque background the same size as the chip. | Fixed in this pass |
| 10 | **Video stamping re-encodes the whole clip afterwards.** A long clip costs minutes and battery before the stamped copy appears. | Longer term: burn the overlay during recording with a CameraX effect. Short term: show progress and keep the original playable right away (it already is). | Open |
| 11 | **Storage doubles.** Every photo keeps the original, a stamped copy and an album copy. | Add a storage summary in Settings and an option to keep only one copy in the album. | Partly: **Settings → Storage & backup** shows where space goes and clears the cache. Each photo still keeps an original and a stamped copy. |

## P2: polish

- **Large fonts.** Icons and action bars no longer clip (1.2). The camera's quick-settings row still needs a check at 200%.
- **The empty Places tab** explains itself, but a first-time user doesn't know location must be on. Link straight to the location prompt.
- **Album names are city-level** ("Pune"). A trip to two places in one city merges them. Consider grouping by venue when one is known.
- **Undo after delete** (done): deleting shows Undo, and items stay in Recently deleted for 30 days.
- **Haptics** fire on many small actions. On a real phone, check that they still feel meaningful rather than buzzy.

## 1.2 polish pass

What changed, and the reason, so it isn't undone by accident:

- **Photos lead.** Each day fills its rows edge to edge (`Captures.mosaicSpans`): one photo gets the full width, a pair shares it, longer days settle into thirds. Large tiles say where and when. Pinch, or Settings → Look & feel, switches to a compact grid.
- **One filter row.** Only filters that would change what's on screen are offered.
- **The title follows you.** While scrolling, it shows the day you're looking at; tap it to go back to the top.
- **Selecting.** Tap a day's name to take the whole day.
- **Viewer.** Opens from the tapped photo, drag down to close, double-tap zooms into that spot. The arrow beside the place name replaces the constant "Wrong place?" line.
- **Calendar** runs from the first photo to this month; it no longer shows empty future months.
- **Solid controls, no glass shader.** Photos showing through the tab bar made its labels hard to read, and the effect re-rendered on every frame. Controls use `Modifier.raised`.
- **Nothing animates at rest.** The camera button used to wobble slightly, which redrew the home screen about 60 times a second while idle.
- **Large fonts.** Icons ignore the system font size, and labels in fixed-height bars stop growing before they're cut off.

## Needs a real phone

Shutter-to-save time, ultra-wide and telephoto stops, GPS accuracy indoors versus outdoors, landscape video playback in other apps, and venue accuracy at the Taj Hotel test case (with and without the Google key).
