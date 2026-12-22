<p align="center">
  <img src="landing/assets/geosnap-mark.png" width="104" alt="GeoSnap logo, a location pin framed by a camera viewfinder">
</p>

<h1 align="center">GeoSnap</h1>

<p align="center">An open-source Android camera for keeping track of where and when you took a photo or video.</p>

<p align="center">
  <a href="https://geospace.aaaryan.space/downloads/"><strong>Download for Android</strong></a>
  · <a href="https://geospace.aaaryan.space/">Product website</a>
  · <a href="https://github.com/NoticedXAaryan/Geosnap/releases">GitHub releases</a>
</p>

## See GeoSnap in action

| Photos | Places | Photo viewer |
| :---: | :---: | :---: |
| <img src="landing/assets/app-gallery.webp" width="230" alt="GeoSnap Photos tab showing a grid of captures and trip controls"> | <img src="landing/assets/app-places.webp" width="230" alt="GeoSnap Places tab showing capture pins on a map"> | <img src="landing/assets/app-photo.webp" width="230" alt="GeoSnap photo viewer with Share, Place, Details, and Delete controls"> |
| Browse captures and organize them into trips. | Find captures by location. | Review the capture, edit its place, or share it. |

Screenshots show the native Android app with sample captures. The [branding kit](assets/brand-v2/) contains the project’s visual assets and design tokens.

## What you can do

- **Capture with context.** Save photos and short videos with the time and available GPS fix. Keep the original and create a stamped copy with the details you choose to show.
- **Review where you were.** Browse captures on a map and confirm or edit a place name while preserving the original GPS coordinates.
- **Organize on the device.** Group captures into trips for travel, site visits, or field documentation. Capture and organization work offline. Fresh map tiles and online place lookups need a connection.
- **Share the right details.** Export a photo layout, a ZIP work package, or a KML/GPX map file. Choose what location details to include. Photos with a hidden location are shared without embedded GPS.
- **Keep it safe.** Undo a delete, recover items for 30 days, and back up everything to one ZIP you can restore on another phone.

GeoSnap works without an account. Donations are optional.

## Install on Android

GeoSnap requires **Android 8.0 or later**. The [download page](https://geospace.aaaryan.space/downloads/) offers the latest published APK. [GitHub releases](https://github.com/NoticedXAaryan/Geosnap/releases) lists version details and provides an alternate download source.

1. Download the APK on your Android device and open it.
2. If Android prompts you, allow installations from the browser or file manager you used, then confirm the install.
3. Open GeoSnap. Allow camera access to capture media, location access to add GPS tags, and microphone access to record video audio.

GeoSnap checks for updates itself and offers each new version. To update by hand, download and open the latest APK while the current app is still installed, so Android upgrades it in place and keeps your photos.

## Build and test

The native app is in [`v1-android/`](v1-android/). It uses Kotlin, Jetpack Compose, and CameraX. The website is in [`site/`](site/) (Astro, deployed to Cloudflare). The root Expo project is kept as a [legacy reference](docs/EXPO-LEGACY.md).

Install JDK 21 and Android SDK Platform 37.2. From the repository root on Windows, run the following commands. On Linux or macOS, use `./gradlew` in place of `./gradlew.bat`.

```powershell
cd v1-android
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run the end-to-end flows from the repository root with Maestro and a disposable Android emulator. These flows reset GeoSnap’s local app data.

```powershell
maestro --device emulator-5580 test maestro/flows
```

## Project links

| Topic | Where to go |
| --- | --- |
| Roadmap and release milestones | [Android product and release plan](docs/ANDROID-RELEASE-PLAN.md) |
| Maps, emulator testing, and APK size | [Android map and QA notes](docs/ANDROID-MAP-AND-QA.md) |
| APK signing, update feed, and Pages setup | [Android and website publishing guide](docs/PUBLISH-ANDROID.md) |
| Contributing and reporting problems | [Contributor guide](CONTRIBUTING.md) · [GitHub Issues](https://github.com/NoticedXAaryan/Geosnap/issues) · [Discussions](https://github.com/NoticedXAaryan/Geosnap/discussions) |
| License | [MIT](LICENSE) |
