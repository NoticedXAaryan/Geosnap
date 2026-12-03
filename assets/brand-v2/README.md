# GeoSnap in-app asset kit

Open `index.html` to compare the light and dark collections. Read `GEOSNAP-PRODUCT-PLAN.md` at the repository root for implementation. The ZIP includes the plan, catalog, assets and licensed fonts.

Each theme contains 36 matched items in PNG and editable SVG: 19 feature icons, five blank geotag plates, three map markers, three identity exports, and six template layouts. Four shared illustrations use transparent PNG and work on both themes. Three fictional business-trip photos are available for preview and QA. Each theme includes a composed preview showing a photo strip beside a field record.

- Start with `tokens.json` for color roles, spacing, typography and icon sizing. Reuse the fonts in `../brand/fonts/`.
- Use `templates.json` to build the editor and the SVGs as editable starting frames. Gray rectangles in those frames are slots for user photos. Populate text, photos and metadata at runtime. Use each design’s field list and let the user choose what to show.
- Map and icon PNGs have transparency. Use 24 logical pixels for feature icons inside 48 pixel touch targets. For markers, anchor the pin at its bottom center and verify scale on both mobile platforms. The identity files are clean redraws informed by the approved logo board.
- The five geotag plates contain no fake coordinate text. Use a native rendered stamp for arbitrary text lengths. Keep stored location and editable label separate.
- Put the capture intro in onboarding, archive envelope in the empty Gallery, the folded map in the empty Map, and the compass by location permission copy.
- Business samples and preview metadata are fictional. Use them in mockups and test fixtures.

Artwork and sample photos were generated using the built-in ImageGen tool. The illustration prompt requested a centered transparent cobalt, tangerine and butter paper cutout with subtle analog grain, legible at 140 pixels. Subjects were instant geotag photos, an archive envelope, a folded map with a pin, and a compass on a topographic card. The photo prompt requested fictional editorial 35 mm travel photography without text or logos. Subjects were a railway arrival, a meeting room, and a workshop site walk.

Regenerate the SVGs and PNGs from the project root with `node scripts/branding/app-kit.cjs`. Then build the composed previews and ZIP with `python scripts/branding/pack-app-kit.py` (requires Pillow). The scripts build design artifacts only.
