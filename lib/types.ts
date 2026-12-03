export type OverlayStyle = 'map' | 'pill' | 'minimal' | 'bold' | 'compact' | 'card';
export type OverlayPosition = 'bottom-left' | 'bottom-center' | 'bottom-right';
export type DistanceUnit = 'metric' | 'imperial';
export type CaptureMode = 'photo' | 'video';
export type MediaKind = 'photo' | 'video';

export type GeoCoordinates = {
  latitude: number;
  longitude: number;
  accuracy?: number | null;
  altitude?: number | null;
};

/** A measured GPS fix. Never edited after capture. */
export type LocationFix = {
  latitude: number;
  longitude: number;
  /** Reported horizontal accuracy in metres; null when the platform did not report it. */
  accuracy: number | null;
  altitude: number | null;
  /** ISO time the fix was measured by the device. */
  timestamp: string;
};

/**
 * How the location bound to a capture relates to the shutter moment.
 * - fresh: fix measured within FRESH_FIX_MS of the shutter
 * - stale: older fix, kept but labelled
 * - none: no usable fix (timeout, unavailable, too old)
 * - denied: location permission not granted
 */
export type FixStatus = 'fresh' | 'stale' | 'none' | 'denied';

export type PlaceSource = 'google' | 'nominatim' | 'device';

/** Reverse-geocoded place for a specific set of coordinates. */
export type ResolvedPlace = {
  /** Short, human label: "MG Road, Pune". */
  label: string;
  /** Full postal-style address. */
  address: string;
  city?: string;
  region?: string;
  country?: string;
  source: PlaceSource;
  resolvedAt: string;
  /** Coordinates this lookup was made for — used to reject mismatched results. */
  forLatitude: number;
  forLongitude: number;
};

/** A user decision about what place to show; stored separately from the measured fix. */
export type PlaceOverride =
  | { kind: 'custom'; label: string; editedAt: string }
  | { kind: 'coordinates'; editedAt: string }
  | { kind: 'hidden'; editedAt: string };

export const CATEGORIES = ['site', 'meeting', 'receipt', 'travel', 'personal'] as const;
export type Category = (typeof CATEGORIES)[number];

export type Capture = {
  schema: 2;
  id: string;
  kind: MediaKind;
  /** Durable original (app storage). Never modified after save. */
  uri: string;
  /** Photo with the stamp burned in, if rendered. */
  stampedUri: string | null;
  /** Small JPEG for grids (made in the background). */
  thumbUri?: string | null;
  width?: number;
  height?: number;
  durationMs?: number;
  /** UTC ISO shutter time. */
  capturedAt: string;
  /** Local offset at capture (minutes east of UTC), so times display as they were taken. */
  tzOffsetMinutes: number;
  fix: LocationFix | null;
  fixStatus: FixStatus;
  /** Age of the fix at shutter, ms. */
  fixAgeMs: number | null;
  place: ResolvedPlace | null;
  override: PlaceOverride | null;
  note: string;
  category: Category | null;
  albumAssetId: string | null;
  /** Overlay text from v1 records, kept for reference. */
  legacyOverlayText?: string;
  /** Saved straight from the camera; the place lookup and stamped copy are still being made in the background. */
  pendingStamp?: boolean;
  /** When the user confirmed the location on the map is right. */
  placeConfirmedAt?: string;
  /** Weather at capture time (Open-Meteo), only when online lookup is on. */
  weather?: { tempC: number; humidity: number; windKmh: number; code: number } | null;
};

export type LibrarySaveMode = 'stamped' | 'original' | 'off';

export type Appearance = 'system' | 'light' | 'dark';
export type CameraTimer = 0 | 3 | 10;
/** Sensor-relative frame: 4:3 (full sensor, shown as 3:4 in portrait), 16:9 (shown as 9:16), 1:1 (square crop of the 4:3 frame). */
export type CameraAspect = '4:3' | '16:9' | '1:1';
export type PhotoQuality = 'max' | 'balanced';

export type Preferences = {
  onboardingComplete: boolean;
  appearance: Appearance;
  cameraGrid: boolean;
  cameraTimer: CameraTimer;
  /** Show the place stamp over the live viewfinder. */
  cameraShowStamp: boolean;
  overlayStyle: OverlayStyle;
  overlayPosition: OverlayPosition;
  units: DistanceUnit;
  flashMode: 'off' | 'on' | 'auto';
  stampShowCoordinates: boolean;
  stampShowTime: boolean;
  librarySave: LibrarySaveMode;
  /** Send coordinates to an online geocoder to get an address. */
  onlineLookup: boolean;
  /** Show the review screen (place, note, category) after every shot. Off = save instantly. */
  reviewAfterCapture: boolean;
  /** Photo frame shape. */
  cameraAspect: CameraAspect;
  /** Start on the camera instead of Photos. */
  openCameraOnLaunch: boolean;
  /** max: largest picture size, JPEG quality 1. balanced: smaller files. */
  photoQuality: PhotoQuality;
  /** Map look for in-app maps and the stamp's mini map. */
  mapStyle: 'standard' | 'topo' | 'satellite';
  /** Coordinates on the stamp: 18.591300° or 18°35'28.7". */
  coordFormat: 'decimal' | 'dms';
  /** Clock on the stamp. */
  timeFormat: 'auto' | '12h' | '24h';
  stampSize: 'small' | 'medium' | 'large';
  haptics: boolean;
  shutterSound: boolean;
  /** Mirror selfies like a mirror (off = as others see you). */
  mirrorFront: boolean;
  defaultMode: CaptureMode;
  videoQuality: '720p' | '1080p' | '2160p';
  stabilization: 'off' | 'standard' | 'cinematic' | 'auto';
  /** Record sound with video. */
  recordAudio: boolean;
};

/* ---------- Legacy (v1) shapes, used only for migration ---------- */

export type LegacyGeotagInfo = {
  coordinates: GeoCoordinates;
  address: string;
  city?: string;
  region?: string;
  country?: string;
  capturedAt: string;
  source: 'google' | 'nominatim' | 'offline';
};

export type LegacyCapturedMedia = {
  id: string;
  uri: string;
  kind: MediaKind;
  createdAt: string;
  geotag: LegacyGeotagInfo;
  overlayText: string;
  albumAssetId?: string | null;
  width?: number;
  height?: number;
  durationMs?: number;
};

/* ---------- Donations ---------- */

export const DONATION_AMOUNTS_INR = [49, 99, 199, 499] as const;
export type DonationAmountInr = (typeof DONATION_AMOUNTS_INR)[number];

export type DonationStatus = 'created' | 'pending' | 'succeeded' | 'failed';

export type DonationRecord = {
  id: string;
  amountInr: number;
  currency: 'INR';
  status: DonationStatus;
  idempotencyKey: string;
  provider: 'sandbox' | 'razorpay' | 'stripe';
  createdAt: string;
  updatedAt: string;
  checkoutUrl?: string;
  failureReason?: string;
};
