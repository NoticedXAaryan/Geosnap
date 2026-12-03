import Ionicons from '@expo/vector-icons/Ionicons';
import type { ComponentProps } from 'react';
import type { ColorValue } from 'react-native';

import { useTheme } from '@/context/ThemeContext';

type Glyph = ComponentProps<typeof Ionicons>['name'];

/**
 * One icon family across the app: Ionicons (outline, with a filled form for active states).
 * See docs/ui-reference: no mixed icon sets.
 */
const ICONS = {
  camera: ['camera-outline', 'camera'],
  gallery: ['images-outline', 'images'],
  calendar: ['calendar-outline', 'calendar'],
  map: ['map-outline', 'map'],
  settings: ['settings-outline', 'settings'],
  flashOff: ['flash-off-outline', 'flash-off-outline'],
  flashOn: ['flash', 'flash'],
  flashAuto: ['flash-outline', 'flash-outline'],
  flip: ['camera-reverse-outline', 'camera-reverse-outline'],
  pin: ['location-outline', 'location'],
  pinOff: ['navigate-outline', 'navigate-outline'],
  search: ['search-outline', 'search-outline'],
  close: ['close', 'close'],
  check: ['checkmark', 'checkmark'],
  edit: ['create-outline', 'create-outline'],
  share: ['share-outline', 'share-outline'],
  trash: ['trash-outline', 'trash-outline'],
  play: ['play', 'play'],
  video: ['videocam-outline', 'videocam'],
  chevronRight: ['chevron-forward', 'chevron-forward'],
  chevronDown: ['chevron-down', 'chevron-down'],
  chevronUp: ['chevron-up', 'chevron-up'],
  back: ['chevron-back', 'chevron-back'],
  arrow: ['arrow-forward', 'arrow-forward'],
  export: ['document-text-outline', 'document-text-outline'],
  external: ['open-outline', 'open-outline'],
  heart: ['heart-outline', 'heart-outline'],
  info: ['information-circle-outline', 'information-circle-outline'],
  note: ['document-text-outline', 'document-text-outline'],
  eyeOff: ['eye-off-outline', 'eye-off-outline'],
  globe: ['globe-outline', 'globe-outline'],
  refresh: ['refresh-outline', 'refresh-outline'],
  timer: ['timer-outline', 'timer-outline'],
  timerOff: ['timer-outline', 'timer-outline'],
  grid: ['grid-outline', 'grid-outline'],
  gridOff: ['square-outline', 'square-outline'],
  stamp: ['pricetag-outline', 'pricetag'],
  stampOff: ['pricetag-outline', 'pricetag-outline'],
  checkCircle: ['checkmark-circle', 'checkmark-circle'],
  circle: ['ellipse-outline', 'ellipse-outline'],
  palette: ['color-palette-outline', 'color-palette-outline'],
  photo: ['image-outline', 'image'],
  more: ['ellipsis-horizontal', 'ellipsis-horizontal'],
  torchOn: ['flashlight', 'flashlight'],
  torchOff: ['flashlight-outline', 'flashlight-outline'],
  tune: ['options-outline', 'options-outline'],
  mic: ['mic-outline', 'mic-outline'],
  lock: ['lock-closed-outline', 'lock-closed-outline'],
  aspect: ['crop-outline', 'crop-outline'],
  sparkles: ['sparkles-outline', 'sparkles-outline'],
  layers: ['layers-outline', 'layers-outline'],
  aperture: ['aperture-outline', 'aperture-outline'],
  contrast: ['contrast-outline', 'contrast-outline'],
  scan: ['scan-outline', 'scan-outline'],
  albums: ['albums-outline', 'albums-outline'],
  sunny: ['sunny-outline', 'sunny-outline'],
  partlySunny: ['partly-sunny-outline', 'partly-sunny-outline'],
  cloud: ['cloud-outline', 'cloud-outline'],
  rain: ['rainy-outline', 'rainy-outline'],
  storm: ['thunderstorm-outline', 'thunderstorm-outline'],
  snow: ['snow-outline', 'snow-outline'],
  water: ['water-outline', 'water-outline'],
  wind: ['speedometer-outline', 'speedometer-outline'],
  thermometer: ['thermometer-outline', 'thermometer-outline'],
} as const satisfies Record<string, readonly [Glyph, Glyph]>;

export type IconName = keyof typeof ICONS;

export function Icon({
  name,
  size = 22,
  color,
  filled = false,
}: {
  name: IconName;
  size?: number;
  color?: ColorValue;
  /** Use the solid form (active tab, selected state). */
  filled?: boolean;
}) {
  const { c } = useTheme();
  return <Ionicons name={ICONS[name][filled ? 1 : 0]} size={size} color={(color ?? c.text) as string} />;
}
