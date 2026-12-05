// GeoSnap releases from GitHub, read at build time (and refreshed in the browser by release.ts).
// Every site deploy, including the one a new release triggers, bakes the current list into the HTML,
// so search engines, AI assistants and visitors without JavaScript see the real versions.

export interface Release {
  tag: string;
  version: string;
  /** 'release' for published versions, 'test' for GitHub pre-releases (test builds). */
  channel: 'release' | 'test';
  name: string;
  date: string;
  url: string;
  apk?: { name: string; url: string; size: number };
  sha256?: string;
  notes: string[];
}

const REPO = 'NoticedXAaryan/Geosnap';

interface GhRelease {
  tag_name: string; name: string | null; draft: boolean; prerelease: boolean; published_at: string; html_url: string; body: string | null;
  assets: { name: string; browser_download_url: string; size: number }[];
}

function parse(r: GhRelease): Release | null {
  // android-preview-vX = release (prefix kept for apps up to 1.1.0), android-test-vX = test build.
  if (!/^android-(preview-|test-)?v\d/.test(r.tag_name)) return null;
  const version = r.tag_name.replace(/^android-(preview-|test-)?v/, '');
  const apk = r.assets.find((a) => a.name === 'geosnap.apk') ?? r.assets.find((a) => a.name.endsWith('.apk'));
  const body = r.body ?? '';
  const sha256 = body.match(/SHA-256:\s*([A-Fa-f0-9]{64})/)?.[1]?.toLowerCase();
  // Release notes: the bullet list in the body.
  const notes = body.split('\n').map((l) => l.trim()).filter((l) => /^[-*] /.test(l)).map((l) => l.slice(2).replace(/\*\*/g, ''));
  return {
    tag: r.tag_name, version, channel: r.prerelease ? 'test' : 'release',
    name: `GeoSnap ${version}`, date: r.published_at, url: r.html_url,
    apk: apk ? { name: apk.name, url: apk.browser_download_url, size: apk.size } : undefined,
    sha256, notes,
  };
}

let cache: Promise<Release[]> | null = null;

export function getReleases(): Promise<Release[]> {
  cache ??= (async () => {
    try {
      const headers: Record<string, string> = { Accept: 'application/vnd.github+json', 'User-Agent': 'geosnap-site-build' };
      const token = process.env.GITHUB_TOKEN;
      if (token) headers.Authorization = `Bearer ${token}`;
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=50`, { headers });
      if (!res.ok) { console.warn(`[releases] GitHub API ${res.status}; building without release data. Set GITHUB_TOKEN.`); return []; }
      const all = ((await res.json()) as GhRelease[]).filter((r) => !r.draft).map(parse).filter((r): r is Release => r !== null);
      // Once a version is released, its test build is no longer worth listing.
      const released = new Set(all.filter((r) => r.channel === 'release').map((r) => r.version));
      return all.filter((r) => r.channel === 'release' || !released.has(r.version));
    } catch {
      return [];
    }
  })();
  return cache;
}

/** Newest published (non-test) release. */
export async function getLatest(): Promise<Release | undefined> {
  const all = await getReleases();
  return all.find((r) => r.channel === 'release' && r.apk);
}

export const formatSize = (bytes: number) => `${(bytes / 1e6).toFixed(1)} MB`;
export const formatDate = (iso: string) => new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
