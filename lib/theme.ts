/**
 * GeoSnap palette, rebuilt from docs/ui-reference: ink canvas, graphite cards, bone text.
 * Accents carry meaning: survey yellow = selected / active value, coral = chips and badges, fern = good GPS fix.
 */

export type Palette = {
  scheme: 'light' | 'dark';
  background: string;
  surface: string;
  surfaceVariant: string;
  surfacePressed: string;
  border: string;
  borderStrong: string;
  text: string;
  textMuted: string;
  textFaint: string;
  /** Main pill buttons: bone on dark, black on light. */
  primary: string;
  onPrimary: string;
  /** Quiet raised fill for selected chips, tab pills, tonal buttons. */
  primaryContainer: string;
  onPrimaryContainer: string;
  /** Coral: chips, badges, recording. */
  accent: string;
  /** Survey yellow: selection, active camera values. */
  highlight: string;
  onHighlight: string;
  cream: string;
  success: string;
  warning: string;
  danger: string;
  dangerContainer: string;
  scrim: string;
  tabBar: string;
  /** Translucent fill for glass buttons and bars (sits on a blur). */
  glass: string;
  glassBorder: string;
};

/** Brand ink, kept under the old name for splash/status colours. */
export const MAROON = '#0C0C0E';
export const INK = '#0C0C0E';
export const BONE = '#F2EFE9';
export const SURVEY_YELLOW = '#F5C451';
export const CORAL = '#F28C6B';
export const FERN = '#8FCB8F';

export const light: Palette = {
  scheme: 'light',
  background: '#F6F6F4',
  surface: '#FFFFFF',
  surfaceVariant: '#ECECE8',
  surfacePressed: '#E2E2DD',
  border: '#E4E4DF',
  borderStrong: '#C9C9C2',
  text: '#111113',
  textMuted: '#5F5F66',
  textFaint: '#94949A',
  primary: '#111113',
  onPrimary: '#FFFFFF',
  primaryContainer: '#E9E8E3',
  onPrimaryContainer: '#111113',
  accent: '#D9694A',
  highlight: '#B7860F',
  onHighlight: '#FFFFFF',
  cream: '#F2E6B8',
  success: '#2F7A45',
  warning: '#9A6400',
  danger: '#B3261E',
  dangerContainer: '#FBE4E2',
  scrim: 'rgba(10, 10, 12, 0.5)',
  tabBar: 'rgba(255,255,255,0.86)',
  glass: 'rgba(255,255,255,0.72)',
  glassBorder: 'rgba(0,0,0,0.08)',
};

export const dark: Palette = {
  scheme: 'dark',
  background: INK,
  surface: '#18181B',
  surfaceVariant: '#232327',
  surfacePressed: '#2D2D32',
  border: '#26262B',
  borderStrong: '#3A3A41',
  text: BONE,
  textMuted: '#A7A6AE',
  textFaint: '#6E6D75',
  primary: BONE,
  onPrimary: INK,
  primaryContainer: '#2A2A30',
  onPrimaryContainer: BONE,
  accent: CORAL,
  highlight: SURVEY_YELLOW,
  onHighlight: INK,
  cream: '#F2E6B8',
  success: FERN,
  warning: SURVEY_YELLOW,
  danger: '#FF8A80',
  dangerContainer: '#3D1A19',
  scrim: 'rgba(0, 0, 0, 0.62)',
  tabBar: 'rgba(28,28,32,0.78)',
  glass: 'rgba(40,40,46,0.62)',
  glassBorder: 'rgba(255,255,255,0.10)',
};

/** Camera UI is always dark, like a pro camera. */
export const camera = {
  bg: '#000000',
  text: '#FFFFFF',
  textMuted: 'rgba(255,255,255,0.62)',
  scrim: 'rgba(0,0,0,0.42)',
  scrimStrong: 'rgba(0,0,0,0.72)',
  glass: 'rgba(30,30,34,0.58)',
  glassBorder: 'rgba(255,255,255,0.14)',
  selected: SURVEY_YELLOW,
  record: '#FF3B30',
  maroon: INK,
} as const;

export const spacing = {
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 24,
  xxl: 32,
  xxxl: 48,
} as const;

export const radius = {
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 28,
  thumb: 16,
  pill: 999,
} as const;

export const fonts = {
  heading: 'Sora_600SemiBold',
  body: 'Manrope_400Regular',
  label: 'Manrope_600SemiBold',
  metadata: 'SpaceMono',
} as const;

export const TOUCH = 48;

/** Space tab screens leave at the bottom so content clears the floating tab bar. */
export const TAB_BAR_SPACE = 120;

export function typography(c: Palette) {
  return {
    hero: { fontFamily: fonts.heading, fontSize: 38, lineHeight: 44, letterSpacing: -1.2, color: c.text },
    display: { fontFamily: fonts.heading, fontSize: 32, lineHeight: 38, letterSpacing: -1.1, color: c.text },
    title: { fontFamily: fonts.heading, fontSize: 24, letterSpacing: -0.5, color: c.text },
    heading: { fontFamily: fonts.heading, fontSize: 17, color: c.text },
    body: { fontFamily: fonts.body, fontSize: 15, lineHeight: 22, color: c.text },
    label: { fontFamily: fonts.label, fontSize: 15, color: c.text },
    caption: { fontFamily: fonts.body, fontSize: 13, lineHeight: 18, color: c.textMuted },
    meta: { fontFamily: fonts.metadata, fontSize: 12, color: c.textMuted },
    overline: { fontFamily: fonts.label, fontSize: 12, letterSpacing: 0.4, color: c.textMuted },
  } as const;
}

export type Typography = ReturnType<typeof typography>;
