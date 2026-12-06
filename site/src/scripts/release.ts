// Wires every [data-download] link to the newest GeoSnap APK.
// The release baked into the page at build time is authoritative (each new release redeploys the
// site); a live GitHub check refreshes it in between, and failing that check changes nothing.

export interface Release { url: string; version: string; size?: number }

const REPO = 'NoticedXAaryan/Geosnap';
const baked: Release | null = (() => {
  try { return JSON.parse(document.getElementById('gs-release')?.textContent ?? 'null'); } catch { return null; }
})();

interface GhAsset { name: string; browser_download_url: string; size: number }
interface GhRelease { tag_name: string; draft: boolean; prerelease: boolean; assets?: GhAsset[] }

async function fromGitHub(): Promise<Release | null> {
  const res = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=20`, { headers: { Accept: 'application/vnd.github+json' } });
  if (!res.ok) return null;
  // Newest published release (test builds are GitHub pre-releases and are skipped).
  for (const r of ((await res.json()) as GhRelease[])) {
    if (r.draft || r.prerelease || !/^android-(preview-)?v\d/.test(r.tag_name)) continue;
    const file = r.assets?.find((a) => a.name === 'geosnap.apk') ?? r.assets?.find((a) => a.name.endsWith('.apk'));
    if (file) return { url: file.browser_download_url, version: r.tag_name.replace(/^android-(preview-)?v/, ''), size: file.size };
  }
  return null;
}

const KEY = 'gs-release-v4';
async function resolve(): Promise<Release | null> {
  try {
    const hit = JSON.parse(sessionStorage.getItem(KEY) ?? 'null');
    if (hit && Date.now() - hit.at < 30 * 60_000) return hit.release;
  } catch { /* private mode */ }
  try {
    const r = await fromGitHub();
    if (r) { try { sessionStorage.setItem(KEY, JSON.stringify({ at: Date.now(), release: r })); } catch { /* ignore */ } }
    return r ?? baked;
  } catch {
    return baked;
  }
}

/** iPhone and iPad can't install Android apps: their download buttons open the web app instead. */
const IOS = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

function apply(r: Release) {
  if (IOS) {
    document.querySelectorAll<HTMLAnchorElement>('a[data-download]').forEach((a) => { a.href = '/app/'; a.removeAttribute('download'); });
    document.querySelectorAll('[data-download-label]').forEach((n) => { n.textContent = 'Open GeoSnap on iPhone'; });
    document.querySelectorAll('[data-release-meta]').forEach((n) => { n.textContent = 'Runs in Safari · add it to your Home Screen'; });
    return;
  }
  document.querySelectorAll<HTMLAnchorElement>('a[data-download]').forEach((a) => { a.href = r.url; });
  document.querySelectorAll('[data-download-label]').forEach((n) => { n.textContent = 'Download for Android'; });
  const meta = [`Version ${r.version}`, r.size ? `${(r.size / 1e6).toFixed(1)} MB` : null, 'Android 8.0+'].filter(Boolean).join(' · ');
  document.querySelectorAll('[data-release-meta]').forEach((n) => { n.textContent = meta; });
}

if (baked) apply(baked);
export const release: Promise<Release | null> = resolve().then((r) => { if (r && (!baked || r.version !== baked.version || r.url !== baked.url)) apply(r); return r ?? baked; });

document.addEventListener('click', (e) => {
  if (!IOS && (e.target as Element).closest('a[data-download]')) document.querySelectorAll<HTMLElement>('[data-download-guide]').forEach((n) => { n.hidden = false; });
});
