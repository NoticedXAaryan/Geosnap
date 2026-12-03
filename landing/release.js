const download = document.querySelector('#download');
const status = document.querySelector('#release-status');

async function showDownload() {
  const response = await fetch('./geosnap-update.json', { cache: 'no-cache' }).catch(() => null);
  if (response?.ok) {
    const release = await response.json();
    const url = new URL(release.downloadUrl);
    if (release.appId === 'com.geosnap.app' && typeof release.versionName === 'string' && url.protocol === 'https:' &&
        (url.origin === location.origin || url.hostname === 'github.com')) {
      applyDownload(url.href, release.versionName);
      return;
    }
  }

  const github = await fetch('https://api.github.com/repos/NoticedXAaryan/Geosnap/releases/latest');
  if (!github.ok) return;
  const release = await github.json();
  const asset = release.assets?.find(asset => asset.name === 'geosnap.apk');
  if (asset && /^android-v\d+\.\d+\.\d+$/.test(release.tag_name)) {
    applyDownload(asset.browser_download_url, release.tag_name.slice('android-v'.length));
  }
}

function applyDownload(url, version) {
  download.href = url;
  download.textContent = 'Download Android APK ↓';
  status.textContent = 'Version ' + version + ' · Android will ask you to confirm installation.';
}

showDownload().catch(() => {
  // The releases link remains available if the feed is unreachable.
});
