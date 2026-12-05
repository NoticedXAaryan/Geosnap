// Finds the newest GeoSnap APK on GitHub and wires every [data-download] link to it.
// Stable "android-v*" releases win; otherwise the newest "android-preview-v*" prerelease.
const REPO = 'NoticedXAaryan/Geosnap';
const FALLBACK: Release = {
  url: 'https://github.com/NoticedXAaryan/Geosnap/releases/download/android-preview-v1.1.0/geosnap-preview.apk',
  version: '1.1.0',
  preview: true,
  size: 4934379,
};

interface Release { url: string; version: string; preview: boolean; size?: number }
interface GhAsset { name: string; browser_download_url: string; size: number }
interface GhRelease { tag_name: string; draft: boolean; assets?: GhAsset[] }

async function fromGitHub(): Promise<Release | null> {
  const res = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=20`, { headers: { Accept: 'application/vnd.github+json' } });
  if (!res.ok) return null;
  const releases = ((await res.json()) as GhRelease[]).filter((r) => !r.draft);
  const pick = (prefix: string, asset: string): Release | null => {
    for (const r of releases) {
      if (!r.tag_name.startsWith(prefix)) continue;
      const file = r.assets?.find((a) => a.name === asset);
      if (file) return { url: file.browser_download_url, version: r.tag_name.slice(prefix.length), size: file.size, preview: prefix.includes('preview') };
    }
    return null;
  };
  return pick('android-v', 'geosnap.apk') ?? pick('android-preview-v', 'geosnap-preview.apk');
}

const KEY = 'gs-release-v2';
async function resolve(): Promise<Release> {
  try {
    const hit = JSON.parse(sessionStorage.getItem(KEY) ?? 'null');
    if (hit && Date.now() - hit.at < 10 * 60_000) return hit.release;
  } catch { /* private mode */ }
  try {
    const r = await fromGitHub();
    if (r) {
      try { sessionStorage.setItem(KEY, JSON.stringify({ at: Date.now(), release: r })); } catch { /* ignore */ }
      return r;
    }
  } catch { /* offline or rate-limited */ }
  return FALLBACK;
}

export const release = resolve();
(window as unknown as { geosnapRelease: Promise<Release> }).geosnapRelease = release;

release.then((r) => {
  document.querySelectorAll<HTMLAnchorElement>('a[data-download]').forEach((a) => { a.href = r.url; });
  document.querySelectorAll('[data-download-label]').forEach((n) => { n.textContent = r.preview ? 'Download Android preview' : 'Download for Android'; });
  const meta = [`Version ${r.version}${r.preview ? ' preview' : ''}`, r.size ? `${(r.size / 1e6).toFixed(1)} MB` : null, 'Android 8.0+'].filter(Boolean).join(' · ');
  document.querySelectorAll('[data-release-meta]').forEach((n) => { n.textContent = meta; });
  document.querySelectorAll<HTMLElement>('[data-preview-note]').forEach((n) => { n.hidden = !r.preview; });
});

document.addEventListener('click', (e) => {
  if ((e.target as Element).closest('a[data-download]')) document.querySelectorAll<HTMLElement>('[data-download-guide]').forEach((n) => { n.hidden = false; });
});
