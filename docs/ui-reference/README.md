# GeoSnap UI reference

These are the references the owner supplied on 2026-11-29 for the rebuild. Put the original image files next to this document as `01-eduwave.jpg` … `07-gps-stamp-output.jpg`. They were shared in chat, and an agent can't write them to disk. Each entry below records what to take from the image so the rules stay usable without the files.

| # | Reference | What GeoSnap takes from it |
|---|---|---|
| 01 | **EduWave**, three dark course-app screens | Near-black canvas. A big rounded card holds the onboarding text, with a large two-line headline and a short grey subline. Page dots sit on the left; a **pill "Next" button with a round arrow chip** sits on the right. Category chips carry count badges. Stat pills (icon in a dark circle plus label). Rows are dark rounded cards with a round play-style action on the right. |
| 02 | **Quiz**, three light screens | One confident illustration per onboarding page, with a bold title and centred short copy. A **solid black pill CTA**. A **floating pill tab bar** where the active tab expands into a dark pill with its label. Inactive tabs are icons only. |
| 03 | **Gallery app**, two dark screens | A "Gallery" title with **two circular glass buttons** top right. Day headers (Today, Yesterday, Friday), then a **4-column grid of rounded thumbnails** (radius ≈ 16, gap ≈ 6, portrait tiles). A **calendar view**: month headers and a 7-column grid of rounded day cells, each showing that day's photo and its date. A floating glass pill tab bar with three icons. |
| 04 | **Fuji album** | A two-column **masonry** of large rounded photos (radius ≈ 22). A centred title with a count subline. **Glass rounded-square back and more buttons**. **Glass pill buttons** with icon and count floating over photos. |
| 05 | **Pro camera, bracketing mode** | A top row of **circular outline buttons** (flash, RAW) with a centred mode pill (BKT ±2 EV · 5 shots) in yellow text. The viewfinder is a **rounded card**. A pro strip shows **A · ISO · SS · EV** values over small labels, with a sliders button. A big **white shutter**, the last photo thumbnail on the left, and the mode badge on the right in a **yellow outline**. Yellow means "active value". |
| 06 | **iOS-style camera, video** | Small circular glass buttons in the corners. A **glass mode tray** at the bottom (Depth, Spatial, Slo-mo, Timelapse) over a **PHOTO ⌄ VIDEO** switch with the active mode in yellow. A red record button, a thumbnail on the left and a glass flip button on the right. |
| 07 | **Geotag output (GPS Map Camera style)** | A stamp across the bottom of the photo: a **mini map tile with a pin** on the left, and a dark translucent panel on the right holding a **bold full address**, latitude and longitude, date and time with zone, and a **weather row** (wind, humidity, condition icon, temperature). |

## Rules derived for GeoSnap

- **Palette (dark first):**
  - Canvas Ink `#0C0C0E`, cards Graphite `#18181B`, raised and glass `#232327`, text Bone `#F2EFE9`.
  - Accents carry meaning. Survey yellow `#F5C451` marks selection and active camera values. Coral `#F28C6B` is for chips and badges. Fern `#8FCB8F` means a good GPS fix.
  - Light mode is neutral paper `#F6F6F4` with ink text and black pill buttons (Quiz).
- **Type:** Sora for headlines (tight letter-spacing, two-line headlines on onboarding), Manrope for body text and labels, Space Mono for coordinates and camera values.
- **Shapes:** cards 28, thumbnails 16, buttons are pills, icon buttons are 44 px circles. Glass is a blur plus a translucent fill with a hairline border.
- **Icons:** Ionicons (outline; filled for the active tab) from `@expo/vector-icons`. No mixed icon sets.
- **Navigation:** a floating glass pill tab bar with **Photos · Calendar · Camera · Places**. The camera button is the raised bone circle. The active tab expands to show its label.
- **Camera:** circular top buttons, a rounded viewfinder card, a pro strip showing only values the hardware API really controls, a white shutter and a glass PHOTO / VIDEO switch.
- **Stamp:** the default is the "Map card" template from reference 07. The other stamp styles stay available.
