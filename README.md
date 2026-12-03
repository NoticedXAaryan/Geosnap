# GeoSnap

GeoSnap is an open-source Android field camera. Capture photos and video with GPS and time, keep original files, organize captures by trip, and share photo layouts or ZIP work packages. Capture and organization work offline. Donations are optional.

- [Android releases](https://github.com/NoticedXAaryan/Geosnap/releases)
- [Product and release plan](docs/ANDROID-RELEASE-PLAN.md)
- [Map, branding, size and QA report](docs/ANDROID-MAP-AND-QA.md)
- [Publishing Android updates](docs/PUBLISH-ANDROID.md)
- [Contributor guide](CONTRIBUTING.md)
- [GitHub Discussions](https://github.com/NoticedXAaryan/Geosnap/discussions)

## Build and test

The current application is in `v1-android/`. It uses Kotlin, Jetpack Compose, CameraX and Android 8.0 or later. Install JDK 21 and Android SDK Platform 37.2, then run from `v1-android/`.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run Maestro from the repository root on an isolated Android emulator.

```powershell
maestro --device emulator-5580 test maestro/flows
```

The flows reset GeoSnap app data. Use a throwaway emulator. The root Expo project is retained as a [legacy reference](docs/EXPO-LEGACY.md). The static product landing page lives in [landing](landing/).

## License

[MIT](LICENSE).
