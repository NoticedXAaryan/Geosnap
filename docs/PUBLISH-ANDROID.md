# Releasing GeoSnap

One GitHub workflow, **Android release**, publishes every version. Run it twice per version: first as a **test** build, then as a **release** for everyone. Each run publishes a GitHub release with the APK, update feed and SHA-256, then redeploys the website.

| Channel | Tag | Who gets it |
| --- | --- | --- |
| `test` | `android-test-v1.2.0` (pre-release, "GeoSnap 1.2.0 (test)") | Testers who install it from the Downloads page, where it's marked **Test build**. Installed apps don't update to it. |
| `release` | `android-preview-v1.2.0` (latest, "GeoSnap 1.2.0") | Everyone. Installed apps offer the update, and the website's download buttons switch to it. |

There is one app, `com.geosnap.app.preview`, called **GeoSnap**. The `preview` in the package name and release tag is historical: apps up to 1.1.0 only look for `android-preview-v*` releases with a `geosnap-preview.apk` file, so every release keeps that tag and attaches the APK under both `geosnap.apk` and `geosnap-preview.apk`. Users never see the word.

## Ship an update

1. Merge the change into `main`.
2. In GitHub, open **Actions → Android release → Run workflow**. Choose `test`, a version name such as `1.2.0`, a version code higher than every earlier release (the workflow checks), and a few highlights separated by `;`.
3. Install the test build from [the Downloads page](https://geospace.aaaryan.space/downloads/) on real phones, over the current app. Test it.
4. When it's ready, run **Android release** again with `release`, the same version name and **promote_test** ticked. It ships the exact APK you tested; no rebuild, no new version code.

Found a problem in the test build? Fix it on `main` and run `test` again with the next patch version (for example `1.2.1`).

Within minutes of a release, the Downloads page lists the new version with its notes and checksum, every download button points to it, and installed apps offer the update. The test build drops off the website once its version is released.

Every run checks the signing certificate, the package name and the version before publishing, so a release can never break in-place updates.

## Website

The site in `site/` deploys to Cloudflare (Workers static assets) at `geospace.aaaryan.space` on every push to `main` that changes it, and after every release. The old `noticedxaaryan.github.io/Geosnap` pages redirect there. To deploy by hand: `cd site`, then `npx wrangler login` once, then `npm run deploy`.

## One-time setup

Add these in **GitHub → Settings → Secrets and variables → Actions**. Secrets for releases go in the `android-release` environment.

| Name | Where | What it is |
| --- | --- | --- |
| `CLOUDFLARE_API_TOKEN` | Repository secret | Cloudflare API token from the "Edit Cloudflare Workers" template, limited to this account and the `aaaryan.space` zone. Lets CI deploy the website. |
| `GEOSNAP_PREVIEW_KEYSTORE_B64` | `android-release` secret | Base64 of the keystore that signs GeoSnap (the release machine's `~/.android/debug.keystore`, which signed 1.0.0 to 1.1.1). Every release must keep this key, or installed apps can't update in place. Back it up offline. |
| `GEOSNAP_CERT_SHA256` | `android-release` variable | `93426ef17f443340406a77afa0029fffee3f276becca7009dede2c963c94e3ed`. CI refuses an APK signed with any other key. (`GEOSNAP_PREVIEW_CERT_SHA256` also works.) |
| `GEOSNAP_SUPPORT_URL` | `android-release` variable | Optional. A hosted payment page (for example a Razorpay Payment Page) opened by Settings → Support GeoSnap. The app never contains a UPI ID; without this, it shows only the free ways to help. |
| `GOOGLE_MAPS_ANDROID_API_KEY` | `android-release` secret | Optional. See below. |

## Google Maps and venue names (optional, recommended)

GeoSnap works without Google using OpenStreetMap. With one Google Maps Platform key it switches to Google's basemap (Standard, Terrain and Satellite), and it names each photo after the venue you are standing in, such as a hotel or shop, instead of the road outside. It finds that venue with Places API (New) nearby search, ranked by distance inside the GPS accuracy circle.

1. In Google Cloud Console, create a project with billing enabled. Enable **Maps SDK for Android** and **Places API (New)**.
2. Create an API key. Restrict it to the Android app `com.geosnap.app.preview` (and `com.geosnap.app` for local debug builds) with your signing SHA-1. Limit its APIs to the two above.
3. For local builds, add `maps.apiKey=...` to `v1-android/local.properties`. For releases, add the repository secret `GOOGLE_MAPS_ANDROID_API_KEY`.

Without a key, the app keeps using OpenStreetMap tiles plus OSM venue names, and you can still pick a nearby place by hand under **Place**.

