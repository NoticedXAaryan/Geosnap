# Releasing GeoSnap

One GitHub workflow, **Android release**, publishes every version. Run it twice per version: first as a preview for testers, then as stable for everyone. Each run tests, builds, signs, publishes a GitHub release with the APK, update feed and SHA-256, and then redeploys the website.

| Channel | Tag | Installs as | Who gets it |
| --- | --- | --- | --- |
| `preview` | `android-preview-v1.2.0` (pre-release) | GeoSnap Preview | Testers. Preview installs see an update banner. |
| `stable` | `android-v1.2.0` (latest release) | GeoSnap | Everyone. Stable installs see an update banner, and the website's main button switches to it. |

## Ship an update

1. Merge the change into `main`.
2. In GitHub, open **Actions → Android release → Run workflow**. Choose `preview`, a version name such as `1.2.0`, a version code higher than every earlier release (the workflow checks), and a few highlights separated by `;`.
3. Install the preview on real phones, or wait for the in-app banner. Test it.
4. When it's ready, run **Android release** again with `stable`, the same version name and a higher version code.

Nothing else is needed. Within minutes, [the Downloads page](https://geospace.aaaryan.space/downloads/) lists the new version with its notes and checksum, every download button points to it, and installed apps offer the update.

## Website

The site in `site/` deploys to Cloudflare (Workers static assets) at `geospace.aaaryan.space` on every push to `main` that changes it, and after every release. The old `noticedxaaryan.github.io/Geosnap` pages redirect there. To deploy by hand: `cd site`, then `npx wrangler login` once, then `npm run deploy`.

## One-time setup

Add these in **GitHub → Settings → Secrets and variables → Actions**. Secrets for releases go in the `android-release` environment.

| Name | Where | What it is |
| --- | --- | --- |
| `CLOUDFLARE_API_TOKEN` | Repository secret | Cloudflare API token from the "Edit Cloudflare Workers" template, limited to this account and the `aaaryan.space` zone. Lets CI deploy the website. |
| `GEOSNAP_PREVIEW_KEYSTORE_B64` | `android-release` secret | Base64 of the keystore that signed Preview 1.0 and 1.1 (the release machine's `~/.android/debug.keystore`). Previews must keep this key, or testers can't update in place. |
| `GEOSNAP_PREVIEW_CERT_SHA256` | `android-release` variable | `93426ef17f443340406a77afa0029fffee3f276becca7009dede2c963c94e3ed`. CI refuses a preview signed with any other key. |
| `GEOSNAP_KEYSTORE_B64`, `GEOSNAP_STORE_PASSWORD`, `GEOSNAP_KEY_ALIAS`, `GEOSNAP_KEY_PASSWORD` | `android-release` secrets | The stable release key. Create it once and back it up offline: every future stable update must be signed with it. |
| `GEOSNAP_RELEASE_CERT_SHA256` | `android-release` variable | The stable key's certificate SHA-256, so CI refuses a mismatched signature. |
| `GEOSNAP_SUPPORT_UPI`, `GOOGLE_MAPS_ANDROID_API_KEY` | `android-release` secrets | Optional. |

## Google Maps and venue names (optional, recommended)

GeoSnap works without Google using OpenStreetMap. With one Google Maps Platform key it switches to Google's basemap (Standard, Terrain and Satellite), and it names each photo after the venue you are standing in, such as a hotel or shop, instead of the road outside. It finds that venue with Places API (New) nearby search, ranked by distance inside the GPS accuracy circle.

1. In Google Cloud Console, create a project with billing enabled. Enable **Maps SDK for Android** and **Places API (New)**.
2. Create an API key. Restrict it to Android apps `com.geosnap.app` (and `com.geosnap.app.preview` for previews) with your signing SHA-1. Limit its APIs to the two above.
3. For local builds, add `maps.apiKey=...` to `v1-android/local.properties`. For releases, add the repository secret `GOOGLE_MAPS_ANDROID_API_KEY`.

Without a key, the app keeps using OpenStreetMap tiles plus OSM venue names, and you can still pick a nearby place by hand under **Place**.

