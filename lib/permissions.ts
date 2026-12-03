import { Camera } from 'expo-camera';
import * as Location from 'expo-location';
import { getPermissionsAsync as getMediaPermissions, requestPermissionsAsync as requestMediaPermissions } from 'expo-media-library';
import { Linking, Platform } from 'react-native';

import type { IconName } from '@/components/Icon';

export type PermissionKey = 'camera' | 'location' | 'microphone' | 'photos';

/** granted · ask (can show the system prompt) · blocked (only Settings can change it) · unsupported (web) */
export type PermissionStatus = 'granted' | 'ask' | 'blocked' | 'unsupported';

export type PermissionInfo = {
  key: PermissionKey;
  title: string;
  why: string;
  icon: IconName;
  /** Critical permissions get a second chance screen when refused. */
  critical: boolean;
};

export const PERMISSIONS: PermissionInfo[] = [
  { key: 'camera', title: 'Camera', why: 'Take photos and videos.', icon: 'camera', critical: true },
  { key: 'location', title: 'Location', why: 'Stamp each shot with where it was taken. Used only while the camera is open.', icon: 'pin', critical: true },
  { key: 'microphone', title: 'Microphone', why: 'Record sound with videos.', icon: 'mic', critical: false },
  { key: 'photos', title: 'Photo library', why: 'Save a copy to your phone’s GeoSnap album.', icon: 'gallery', critical: false },
];

type Response = { granted: boolean; canAskAgain: boolean };

function toStatus(r: Response): PermissionStatus {
  if (r.granted) return 'granted';
  return r.canAskAgain ? 'ask' : 'blocked';
}

const isWeb = Platform.OS === 'web';

const get: Record<PermissionKey, () => Promise<Response>> = {
  camera: () => Camera.getCameraPermissionsAsync(),
  microphone: () => Camera.getMicrophonePermissionsAsync(),
  location: () => Location.getForegroundPermissionsAsync(),
  photos: () => getMediaPermissions(true),
};

const request: Record<PermissionKey, () => Promise<Response>> = {
  camera: () => Camera.requestCameraPermissionsAsync(),
  microphone: () => Camera.requestMicrophonePermissionsAsync(),
  location: () => Location.requestForegroundPermissionsAsync(),
  photos: () => requestMediaPermissions(true),
};

export async function getPermissionStatus(key: PermissionKey): Promise<PermissionStatus> {
  if (isWeb && key === 'photos') return 'unsupported';
  try {
    return toStatus(await get[key]());
  } catch {
    return isWeb ? 'unsupported' : 'ask';
  }
}

/** Shows the system prompt when it still can; otherwise opens Settings. Returns the new status. */
export async function askPermission(key: PermissionKey): Promise<PermissionStatus> {
  const current = await getPermissionStatus(key);
  if (current === 'granted' || current === 'unsupported') return current;
  if (current === 'blocked') {
    await openAppSettings();
    return current;
  }
  try {
    return toStatus(await request[key]());
  } catch {
    return getPermissionStatus(key);
  }
}

export async function getAllPermissions(): Promise<Record<PermissionKey, PermissionStatus>> {
  const entries = await Promise.all(PERMISSIONS.map(async (p) => [p.key, await getPermissionStatus(p.key)] as const));
  return Object.fromEntries(entries) as Record<PermissionKey, PermissionStatus>;
}

/** One system prompt after another, in the order a first-time user expects. */
export async function requestAllPermissions(): Promise<Record<PermissionKey, PermissionStatus>> {
  const out = {} as Record<PermissionKey, PermissionStatus>;
  for (const p of PERMISSIONS) {
    const current = await getPermissionStatus(p.key);
    out[p.key] = current === 'ask' ? await askPermission(p.key) : current;
  }
  return out;
}

/** Critical permissions the user has not granted (unsupported counts as fine). */
export function missingCritical(statuses: Record<PermissionKey, PermissionStatus>): PermissionKey[] {
  return PERMISSIONS.filter((p) => p.critical && statuses[p.key] !== 'granted' && statuses[p.key] !== 'unsupported').map((p) => p.key);
}

export async function openAppSettings(): Promise<void> {
  await Linking.openSettings().catch(() => undefined);
}
