# Android map, brand and Maestro QA

3 December 2026. Target: native Android package `com.geosnap.app` on the API 34 emulator. Use a disposable test emulator because these flows reset GeoSnap's local data.

## Map and location

- Places has compact and expanded map sizes, a fit-to-captures control, a reported-accuracy circle, and a Google Maps shortcut for a selected pin. Map fitting waits until the native view has a measured size. Browsing a map leaves the original shutter coordinates intact.
- The camera uses Google Play services' Fused Location Provider and can fall back to Android's location providers. The app records fix age and reported accuracy and rejects out-of-order measurements. Late address lookups must still describe the current coordinates. A wide accuracy radius no longer makes an address lookup from far away eligible for reuse.
- The basemap is OpenStreetMap or OpenTopoMap, with device geocoding and Nominatim for labels. Test the same recorded coordinates against Google Maps before choosing a paid integration. Compare known entrances in dense streets, indoor/outdoor transitions and rural areas. Record time to first fix, distance to the reference, the reported accuracy, and how often the address or venue is correct. Compare Google reverse geocoding and Places for labels separately from the map itself.
- A native Google basemap requires an enabled Google Cloud billing project and an Android Maps SDK key restricted to the package and signing certificate. For a provider pilot, keep an offline fallback and compare location-label quality and map rendering before switching defaults. [Android Maps SDK key setup](https://developers.google.com/maps/documentation/android-sdk/get-api-key)

## Branding and support

The launcher and in-app logo use an open camera viewfinder, a location pin and the existing gold and coral palette. Two compressed onboarding illustrations cover capture and permissions. The support illustration is separate from the logo. The final onboarding page explains the Photos/Camera choice before requesting permissions.

Support is optional. The gallery reminder is inline, randomized and limited to one impression in 30 days after six captures. It appears outside selection and capture. UPI validates the configured address, can leave the amount open, and checks for a payment app before handing off. End-to-end payment handoff requires an Android handset with a UPI app and the owner's receiving account.

## Build and test

- Stack: Kotlin and Jetpack Compose for the UI, CameraX and the Android camera stack for capture, Media3 for video playback and processing, Play Services Location for the GPS fix, osmdroid for the map, Coil for images, OkHttp for networking, and local files plus JSON for records.
- Run `maestro --device emulator-5580 test maestro/flows --format junit` against the visible test emulator. To review feel, inspect the camera flow recording for viewfinder startup, button feedback, pro panel, shutter flash, thumbnail update and the Recent sheet. Use a handset for haptics, camera timing, multi-touch and image-quality comparisons.
- Measure compressed APK bytes separately from installed code, app data and caches. A physical gallery accumulates originals, thumbnails, stamped media, downloads and cached map tiles over time.

### Measured Android footprint

| Measurement | Bytes or typical fresh-test footprint |
| --- | --- |
| Optimized release APK | 4,868,156 bytes (4.87 MB) |
| Debug APK | 25,832,991 bytes (25.83 MB) |
| Installed debug package directory on API 34 | 25,256 KiB (24.66 MiB) |
| App data during clean debug test | 432 KiB |

Compressed DEX accounts for about 3.25 MB of the optimized build and Android resources for about 0.86 MB. The three new WebP images total 70,222 bytes before APK packaging. Release install size, Play download size and the growth of a working photo library depend on the installed build and usage.

## Public preview and website

- [Live product page](https://noticedxaaryan.github.io/Geosnap/) · [Android preview release](https://github.com/NoticedXAaryan/Geosnap/releases/tag/android-preview-v1.0.0)
- The published APK is 4,884,520 bytes and installs as `com.geosnap.app.preview`. The verified SHA-256 is `1A1FD1ABE622A2227CF0EF8A025A522D32111A3901EB8710B51B95C7CD269A49`. It installed and launched alongside the debug app on API 34. The site APK was downloaded anonymously and matched the tested APK byte for byte.
- The site uses screenshots of the native app with sample records. Its three screenshot cards follow the staggered composition of a photography reference board. The final hosted page passed checks at 360 px, 768 px and 1440 px.
- The connected Vercel team returned `402 resource_creation_blocked` for project creation. GitHub Pages handles the public deployment from `landing/`. The requested hostname `geospace.aaaryan.space` has an external Cloudflare zone that the connected account cannot manage. Keep the live Pages URL until DNS can point the subdomain to `noticedxaaryan.github.io` and Pages verifies it.

## Final emulator pass

The new camera control groups, one-tap Auto, lens changes, capture animation, thumbnail, Recent sheet and gallery passed on the API 34 emulator. Video start, stop, save and playback passed. A separate flow denied microphone access and verified muted recording still saved to Photos and opened in the video viewer. Native navigation passed after testing the real permission prompt. Earlier Maestro runs verified onboarding, optional support, trip filing, map resize and refit, privacy, image layouts, CSV and ZIP sharing. Physical-device haptics, stock-camera quality, real GPS and UPI handoff remain field checks.
