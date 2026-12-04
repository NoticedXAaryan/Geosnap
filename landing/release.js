// Resolves the newest GeoSnap APK and exposes it to the page.
// Order: a same-origin update feed (when the release workflow publishes one), then GitHub releases.
// Stable "android-v*" releases win; otherwise the newest "android-preview-v*" prerelease is used.
const REPO = 'NoticedXAaryan/Geosnap';
const FALLBACK = {
  url: 'https://github.com/NoticedXAaryan/Geosnap/releases/download/android-preview-v1.1.0/geosnap-preview.apk',
  version: '1.1.0',
  preview: true,
  size: 4934379,
};

const isHttpsApk = href => {
  try {
    const url = new URL(href);
    return url.protocol === 'https:' && (url.origin === location.origin || url.hostname === 'github.com');
  } catch { return false; }
};

async function fromFeed() {
  const response = await fetch('./geosnap-update.json', { cache: 'no-cache' }).catch(() => null);
  if (!response?.ok) return null;
  const feed = await response.json().catch(() => null);
  if (feed?.appId !== 'com.geosnap.app' || typeof feed.versionName !== 'string' || !isHttpsApk(feed.downloadUrl)) return null;
  return { url: new URL(feed.downloadUrl).href, version: feed.versionName, preview: false, sha256: feed.sha256 };
}

async function fromGitHub() {
  const response = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=20`, { headers: { Accept: 'application/vnd.github+json' } });
  if (!response.ok) return null;
  const releases = (await response.json()).filter(r => !r.draft);
  const pick = (prefix, asset) => {
    for (const release of releases) {
      if (!release.tag_name.startsWith(prefix)) continue;
      const file = release.assets?.find(a => a.name === asset);
      if (file) return { url: file.browser_download_url, version: release.tag_name.slice(prefix.length), size: file.size, date: release.published_at };
    }
    return null;
  };
  const stable = pick('android-v', 'geosnap.apk');
  if (stable) return { ...stable, preview: false };
  const preview = pick('android-preview-v', 'geosnap-preview.apk');
  return preview ? { ...preview, preview: true } : null;
}

const cacheKey = `geosnap-release-${FALLBACK.version}`;
function cached() {
  try {
    const hit = JSON.parse(sessionStorage.getItem(cacheKey));
    return hit && Date.now() - hit.at < 10 * 60 * 1000 ? hit.release : null;
  } catch { return null; }
}

/** Resolves to the best available release; never rejects. */
window.geosnapRelease = (async () => {
  const hit = cached();
  if (hit) return hit;
  let release = null;
  try { release = (await fromFeed()) ?? (await fromGitHub()); } catch { /* network or rate limit */ }
  if (!release) return { ...FALLBACK, fallback: true };
  try { sessionStorage.setItem(cacheKey, JSON.stringify({ at: Date.now(), release })); } catch { /* private mode */ }
  return release;
})();

const mb = bytes => (bytes / 1e6).toFixed(1) + ' MB';

window.geosnapRelease.then(release => {
  const label = release.preview ? 'Download Android preview' : 'Download for Android';
  document.querySelectorAll('[data-download]').forEach(link => {
    link.href = release.url;
    const text = link.querySelector('[data-download-label]');
    if (text) text.textContent = label;
  });
  const meta = [
    `Version ${release.version}${release.preview ? ' (preview)' : ''}`,
    release.size ? mb(release.size) : null,
    'Android 8.0+',
  ].filter(Boolean).join(' · ');
  document.querySelectorAll('[data-release-meta]').forEach(node => { node.textContent = meta; });
  document.querySelectorAll('[data-preview-note]').forEach(node => { node.hidden = !release.preview; });
});

document.addEventListener('click', event => {
  if (event.target.closest('[data-download]')) {
    document.querySelectorAll('[data-download-guide]').forEach(node => { node.hidden = false; });
  }
});
