# Android releases and updates

GitHub's **Android release** workflow builds a signed APK on demand from `main`. It runs Android tests and lint, requires an increasing numeric version code, and publishes the APK with a JSON manifest and SHA-256. Choose a semantic version name and a code higher than the last GitHub release. The first code must exceed the local baseline of 10.

In the repository's `android-release` environment, configure the established Android signing material as `GEOSNAP_KEYSTORE_B64`, `GEOSNAP_STORE_PASSWORD`, `GEOSNAP_KEY_ALIAS` and `GEOSNAP_KEY_PASSWORD`. The optional `GEOSNAP_SUPPORT_UPI` environment secret configures the receiver shown by a user's UPI app. Use a signing key whose certificate matches any APK already distributed to users. Verify the install as an in-place update before announcing a release.

The public GitHub release asset `geosnap-update.json` is the Android app's default feed. GeoSnap checks it when the app starts and offers a download in **Settings → About**. Android confirms APK installation and verifies the signing certificate. The landing page links to the latest GitHub APK as soon as the workflow publishes it.

The `landing/` directory can also be served as a static site. When a domain is chosen, keep GitHub as the update feed or set `GEOSNAP_UPDATE_FEED_URL` to that domain's HTTPS `geosnap-update.json` location. The workflow can prepare the corresponding static-site artifact. It does not deploy a website automatically.

## Preview build

The public test APK uses `-PgeosnapPreview=true`, a separate application ID, Android's debug signing key and a blank UPI receiver. Publish it only as a GitHub prerelease. The stable update feed skips prereleases. Keep a consistent preview signing certificate if offering in-place preview upgrades.

## Google Maps and venue names (optional, recommended)

GeoSnap works without Google using OpenStreetMap. With one Google Maps Platform key it switches to Google's basemap (Standard, Terrain and Satellite), and it names each photo after the venue you are standing in, such as a hotel or shop, instead of the road outside. It finds that venue with Places API (New) nearby search, ranked by distance inside the GPS accuracy circle.

1. In Google Cloud Console, create a project with billing enabled. Enable **Maps SDK for Android** and **Places API (New)**.
2. Create an API key. Restrict it to Android apps `com.geosnap.app` (and `com.geosnap.app.preview` for previews) with your signing SHA-1. Limit its APIs to the two above.
3. For local builds, add `maps.apiKey=...` to `v1-android/local.properties`. For releases, add the repository secret `GOOGLE_MAPS_ANDROID_API_KEY`.

Without a key, the app keeps using OpenStreetMap tiles plus OSM venue names, and you can still pick a nearby place by hand under **Place**.

## Website and download link

`landing/` deploys to GitHub Pages on every push to `main`. `https://<domain>/download/` always resolves to the newest APK: stable `android-v*` releases first, then `android-preview-v*`. To serve the site at `geospace.aaaryan.space`, add a DNS record in Cloudflare: `CNAME geospace → noticedxaaryan.github.io` with **DNS only** (grey cloud). Then set the Pages custom domain to that name and enable **Enforce HTTPS**.
