import { Platform } from 'react-native';

/**
 * Glass material tokens. One optical recipe, three thicknesses, two themes.
 * iOS 26+ renders Apple's Liquid Glass natively (real refraction of the content behind).
 * Elsewhere the recipe approximates it with layers: backdrop blur, tint, a directional specular
 * highlight, edge illumination (inset light top, inset shade bottom), a faint chromatic rim
 * (cool left edge, warm right edge) and an ambient shadow for depth.
 */
export type GlassMaterial = 'thin' | 'regular' | 'thick';
export type GlassTone = 'dark' | 'light';

type Recipe = {
  /** expo-blur intensity (0–100). */
  blur: number;
  /** Fill over the blur. */
  tint: string;
  /** Fill when blur is unavailable (old Android): must stay readable on its own. */
  solid: string;
  /** Specular highlight start colour (fades to transparent). */
  specular: string;
  /** Inset light along the top edge, inset shade along the bottom. */
  edgeLight: string;
  edgeShade: string;
  /** Chromatic rim: cool (left) and warm (right). */
  rimCool: string;
  rimWarm: string;
  /** Outer hairline. */
  border: string;
  /** Ambient shadow under the surface. */
  shadow: string;
};

const DARK: Record<GlassMaterial, Recipe> = {
  thin: {
    blur: 28,
    tint: 'rgba(30,30,36,0.38)',
    solid: 'rgba(28,28,32,0.9)',
    specular: 'rgba(255,255,255,0.10)',
    edgeLight: 'rgba(255,255,255,0.16)',
    edgeShade: 'rgba(0,0,0,0.30)',
    rimCool: 'rgba(140,200,255,0.16)',
    rimWarm: 'rgba(255,170,130,0.12)',
    border: 'rgba(255,255,255,0.10)',
    shadow: '0px 6px 18px rgba(0,0,0,0.28)',
  },
  regular: {
    blur: 48,
    tint: 'rgba(34,34,40,0.52)',
    solid: 'rgba(30,30,35,0.94)',
    specular: 'rgba(255,255,255,0.14)',
    edgeLight: 'rgba(255,255,255,0.20)',
    edgeShade: 'rgba(0,0,0,0.35)',
    rimCool: 'rgba(140,200,255,0.20)',
    rimWarm: 'rgba(255,170,130,0.15)',
    border: 'rgba(255,255,255,0.12)',
    shadow: '0px 10px 30px rgba(0,0,0,0.36)',
  },
  thick: {
    blur: 72,
    tint: 'rgba(38,38,44,0.66)',
    solid: 'rgba(32,32,37,0.97)',
    specular: 'rgba(255,255,255,0.18)',
    edgeLight: 'rgba(255,255,255,0.24)',
    edgeShade: 'rgba(0,0,0,0.40)',
    rimCool: 'rgba(140,200,255,0.22)',
    rimWarm: 'rgba(255,170,130,0.17)',
    border: 'rgba(255,255,255,0.14)',
    shadow: '0px 16px 44px rgba(0,0,0,0.45)',
  },
};

const LIGHT: Record<GlassMaterial, Recipe> = {
  thin: {
    blur: 28,
    tint: 'rgba(255,255,255,0.45)',
    solid: 'rgba(250,250,248,0.92)',
    specular: 'rgba(255,255,255,0.55)',
    edgeLight: 'rgba(255,255,255,0.85)',
    edgeShade: 'rgba(0,0,0,0.06)',
    rimCool: 'rgba(90,160,255,0.14)',
    rimWarm: 'rgba(255,140,90,0.10)',
    border: 'rgba(0,0,0,0.06)',
    shadow: '0px 6px 18px rgba(0,0,0,0.08)',
  },
  regular: {
    blur: 48,
    tint: 'rgba(255,255,255,0.58)',
    solid: 'rgba(250,250,248,0.95)',
    specular: 'rgba(255,255,255,0.65)',
    edgeLight: 'rgba(255,255,255,0.95)',
    edgeShade: 'rgba(0,0,0,0.07)',
    rimCool: 'rgba(90,160,255,0.16)',
    rimWarm: 'rgba(255,140,90,0.12)',
    border: 'rgba(0,0,0,0.07)',
    shadow: '0px 10px 28px rgba(0,0,0,0.12)',
  },
  thick: {
    blur: 72,
    tint: 'rgba(255,255,255,0.7)',
    solid: 'rgba(252,252,250,0.97)',
    specular: 'rgba(255,255,255,0.75)',
    edgeLight: 'rgba(255,255,255,1)',
    edgeShade: 'rgba(0,0,0,0.08)',
    rimCool: 'rgba(90,160,255,0.18)',
    rimWarm: 'rgba(255,140,90,0.13)',
    border: 'rgba(0,0,0,0.08)',
    shadow: '0px 16px 40px rgba(0,0,0,0.16)',
  },
};

export function glassRecipe(material: GlassMaterial, tone: GlassTone): Recipe {
  return (tone === 'dark' ? DARK : LIGHT)[material];
}

/** Inset light/shade and chromatic rim as one boxShadow string (RN 0.76+ supports inset shadows). */
export function glassInsetShadow(r: Recipe): string {
  return [
    `inset 0px 1px 0px ${r.edgeLight}`,
    `inset 0px -1px 0px ${r.edgeShade}`,
    `inset 1px 0px 0px ${r.rimCool}`,
    `inset -1px 0px 0px ${r.rimWarm}`,
  ].join(', ');
}

/** Real backdrop blur is cheap enough on iOS, web and Android 12+; older Android gets the solid fill. */
export const BLUR_SUPPORTED = Platform.OS !== 'android' || Number(Platform.Version) >= 31;

/** Z layers. */
export const z = { base: 0, raised: 10, nav: 50, orb: 60, sheet: 100, toast: 200, overlay: 300 } as const;
