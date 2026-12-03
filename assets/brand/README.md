# GeoSnap / Field Capture

50 original vector assets for a mobile camera that remembers places. Open `index.html` to browse the complete library, and use `geosnap-brand-kit.zip` to move the kit into another design tool.

## What's included

- **7 identity assets:** primary, ink and white symbols; outlined wordmark; light, dark and stacked lockups.
- **8 platform masters:** app icon, adaptive foreground/background/monochrome, splash symbol, Apple touch icon, compact favicon and maskable PWA icon.
- **24 custom feature icons:** camera, video, location, gallery, map, compass, crosshair, shutter, flash, flip camera, timer, grid, layers, coordinates, route, altitude, timestamp, save, share, settings, support, shield, search and delete.
- **5 graphics:** map pin, coordinate capture stamp, route map, first-capture illustration and empty-gallery illustration.
- **2 backgrounds:** contour lines and survey grid.
- **4 social assets:** avatar, 1200 × 630 link card, 1080 × 1080 square and 1080 × 1920 story.
- Matching PNGs, additional 16/32/48 px favicons and multi-size ICO, local fonts, color/type tokens and a visual overview.

## Identity

The mark combines a camera viewfinder with a map pin. The open center of the pin is the lens. Keep at least 1/4 of the symbol width clear on every side; use the primary symbol at 24 px or larger and the compact favicon below that. Do not stretch, add shadows, rotate or substitute colors arbitrarily. Wordmarks and template copy are outlined paths, so they do not require installed fonts. Edit wording in the generator to rebuild outlines.

Use Midnight `#0B0F1A` for main surfaces, Capture Mint `#3DDC97` for the central brand accent, Survey Blue `#588CFF` for map routes and secondary graphics, Paper `#F4F7FB` for primary text and Coordinate Gray `#9AA6BF` for secondary text. Use navy text on mint and blue. Do not use mint or blue for small text on white. An ink logo is included for light backgrounds. Never convey status by color alone.

## Typography

- **Sora 600:** logos, headings and campaign headlines. Keep display use restrained.
- **Manrope 400 / 600:** interface text and labels; 16 px body baseline.
- **Space Mono Regular:** coordinates, timestamps, capture metadata.

Variable source files and mobile-friendly static Sora/Manrope instances are included. The fonts are third-party open-source typefaces, not custom typefaces created for GeoSnap. Each family's SIL Open Font License is included alongside its font files. Sources: [Sora](https://github.com/google/fonts/tree/main/ofl/sora), [Manrope](https://github.com/google/fonts/tree/main/ofl/manrope), [Space Mono](https://github.com/google/fonts/tree/main/ofl/spacemono). `manifest.json` records font SHA-256 hashes.

## Platform use

The kit is separate from the current app configuration. Review platform exports on real devices before releasing a new app identity. No runtime screens or app icon references have been changed.

- Store icon: `png/app/app-icon.png` is opaque, square, 1024 × 1024; let the platform apply its mask.
- Android: separate 1080 × 1080 layers. Foreground stays within the central circular safe zone. Monochrome uses black artwork over transparency so the OS can tint its alpha mask.
- Splash: transparent 288 × 288 artwork for a navy background.
- Web: `app/favicon.svg`, `png/app/favicon-16.png`, `favicon-32.png`, `favicon-48.png`, and `app/favicon.ico`.
- PWA: `png/app/pwa-icon.png`, 512 × 512, central artwork suitable for a maskable purpose.
- Feature icons: 24-unit viewBox, 1.75-unit stroke. SVGs use explicit paper-colored strokes for portability. Change the stroke to navy for light backgrounds or use the 96 px transparent PNGs on dark surfaces. These SVGs are design source files; native React Native rendering needs a supported image/SVG pipeline. Each interactive icon needs an accessible label and at least a 44 pt iOS / 48 dp Android touch target.
- Social templates: outlined copy is editable through `scripts/branding/generate.py`. No claims about payment, feature gates or service availability are included. Coordinates in examples are decorative; replace them with real capture metadata in the product.

## Rebuild and verify

From the project root, with Python and `fonttools` available:

```powershell
python scripts/branding/generate.py
pnpm --dir scripts/branding install --frozen-lockfile
pnpm --dir scripts/branding run render
python scripts/branding/package.py
```

The isolated tooling package is pinned to pnpm and does not change the application's dependency lockfile. `package.py` validates SVGs, output sizes, local catalog links, font presence and important color pairings; builds the overview and ICO; and packages distributable files. The archive includes this guide, all artwork, fonts and licenses, tokens, manifest and catalog. Regeneration source scripts stay in the repository.

The original artwork in this pack follows the repository's root LICENSE, included as `LICENSE.txt`. Third-party fonts retain their included licenses.
