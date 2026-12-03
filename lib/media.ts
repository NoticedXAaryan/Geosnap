import { Directory, File, Paths } from 'expo-file-system';
import { Album, Asset, getPermissionsAsync, requestPermissionsAsync } from 'expo-media-library';
import * as Sharing from 'expo-sharing';
import { Platform } from 'react-native';

const ALBUM_NAME = 'GeoSnap';
const isWeb = Platform.OS === 'web';

function capturesDir(): Directory {
  const dir = new Directory(Paths.document, 'captures');
  dir.create({ idempotent: true, intermediates: true });
  return dir;
}

function extensionOf(uri: string, fallback: string): string {
  const m = /\.([a-z0-9]{2,5})(?:\?|#|$)/i.exec(uri);
  return (m?.[1] ?? fallback).toLowerCase();
}

/**
 * Copy a temporary camera/cache file into app-managed durable storage.
 * The camera cache can be purged by the OS; captures must not live there.
 * On web there is no file system — the original URI is returned.
 */
export async function persistFile(tempUri: string, name: string, fallbackExt: string): Promise<string> {
  if (isWeb) return tempUri;
  const src = new File(tempUri);
  const dest = new File(capturesDir(), `${name}.${extensionOf(tempUri, fallbackExt)}`);
  if (dest.exists) dest.delete();
  await src.copy(dest);
  if (!dest.exists) throw new Error('Could not store the capture on this device.');
  return dest.uri;
}

/** Delete files owned by the app. Ignores files outside app storage. */
export function deleteOwnedFiles(uris: (string | null | undefined)[]): void {
  if (isWeb) return;
  const root = capturesDir().uri;
  for (const uri of uris) {
    if (!uri || !uri.startsWith(root)) continue;
    try {
      const f = new File(uri);
      if (f.exists) f.delete();
    } catch {
      // Best effort; a leftover file is harmless.
    }
  }
}

export function fileExists(uri: string): boolean {
  if (isWeb || !uri.startsWith('file:')) return true;
  try {
    return new File(uri).exists;
  } catch {
    return false;
  }
}

export async function writeTextFile(name: string, content: string): Promise<string> {
  const file = new File(Paths.cache, name);
  if (file.exists) file.delete();
  file.create();
  await file.write(content);
  return file.uri;
}

export async function ensureMediaLibraryPermission(): Promise<boolean> {
  const current = await getPermissionsAsync(true);
  if (current.granted) return true;
  const requested = await requestPermissionsAsync(true);
  return requested.granted;
}

/** Save a copy into the system photo library under the GeoSnap album. */
export async function saveToGeoSnapAlbum(localUri: string): Promise<string | null> {
  if (isWeb) return null;
  const granted = await ensureMediaLibraryPermission();
  if (!granted) throw new Error('Photo library access was not granted.');
  try {
    const existing = await Album.get(ALBUM_NAME);
    if (existing) {
      const asset = await Asset.create(localUri, existing);
      return asset.id;
    }
    const asset = await Asset.create(localUri);
    await Album.create(ALBUM_NAME, [asset]);
    return asset.id;
  } catch {
    const legacy = await import('expo-media-library/legacy');
    const asset = await legacy.createAssetAsync(localUri);
    const album = await legacy.getAlbumAsync(ALBUM_NAME);
    if (album) await legacy.addAssetsToAlbumAsync([asset], album, false);
    else await legacy.createAlbumAsync(ALBUM_NAME, asset, false);
    return asset.id;
  }
}

export async function shareFile(uri: string, opts: { mimeType?: string; title?: string } = {}): Promise<void> {
  if (isWeb) {
    // Browsers: open/download the file.
    window.open(uri, '_blank');
    return;
  }
  if (!(await Sharing.isAvailableAsync())) {
    throw new Error('Sharing is not available on this device.');
  }
  await Sharing.shareAsync(uri, { mimeType: opts.mimeType, dialogTitle: opts.title ?? 'Share' });
}

/** iOS always has Apple Maps; Android needs a Google Maps key baked into the build. */
export function isNativeMapsSupported(): boolean {
  if (Platform.OS === 'ios') return true;
  if (Platform.OS !== 'android') return false;
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  const Constants = require('expo-constants').default as { expoConfig?: { extra?: { hasAndroidMapsKey?: boolean } } };
  return !!Constants.expoConfig?.extra?.hasAndroidMapsKey;
}
