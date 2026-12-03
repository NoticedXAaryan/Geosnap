import { Easing, ReduceMotion, type WithSpringConfig, type WithTimingConfig } from 'react-native-reanimated';

/**
 * Motion tokens. Every animation in the app takes its timing from here; nothing hardcodes values.
 * Springs are preferred: they are interruptible and pick up the current velocity when retargeted.
 * All configs follow the OS "reduce motion" setting (ReduceMotion.System): animations jump to their end.
 */

/** Durations in ms (timing-based animations only). */
export const duration = {
  /** Micro-interactions: highlight, check, colour change. */
  micro: 120,
  /** Button feedback. */
  press: 160,
  /** Component transitions: chips, toasts, sheet content. */
  component: 240,
  /** Screen transitions. */
  screen: 380,
  /** Large organic transformations (camera orb morph). */
  organic: 560,
  /** Ambient light drifting across glass: slow, barely noticeable. */
  ambient: 7000,
} as const;

export const easing = {
  /** Fast start, soft landing: things arriving. */
  out: Easing.bezier(0.22, 1, 0.36, 1),
  /** Symmetric: things moving between two places. */
  inOut: Easing.bezier(0.65, 0, 0.35, 1),
  /** Things leaving. */
  in: Easing.bezier(0.55, 0, 1, 0.45),
  linear: Easing.linear,
} as const;

const rm = { reduceMotion: ReduceMotion.System } as const;

export const spring = {
  /** Finger down: quick, firm compression. */
  press: { damping: 20, stiffness: 520, mass: 0.5, ...rm },
  /** Finger up: elastic recovery with one soft overshoot. */
  release: { damping: 11, stiffness: 260, mass: 0.7, ...rm },
  /** Indicators and small layout moves. */
  snappy: { damping: 22, stiffness: 320, mass: 0.8, ...rm },
  /** Sheets and larger surfaces. */
  sheet: { damping: 28, stiffness: 280, mass: 0.9, ...rm },
  /** Gentle settle for content and ambient shape changes. */
  gentle: { damping: 24, stiffness: 150, mass: 1, ...rm },
} as const satisfies Record<string, WithSpringConfig>;

export const timing = {
  micro: { duration: duration.micro, easing: easing.out, ...rm },
  press: { duration: duration.press, easing: easing.out, ...rm },
  component: { duration: duration.component, easing: easing.out, ...rm },
  screen: { duration: duration.screen, easing: easing.inOut, ...rm },
  organic: { duration: duration.organic, easing: easing.out, ...rm },
  exit: { duration: duration.press, easing: easing.in, ...rm },
} as const satisfies Record<string, WithTimingConfig>;

/** How far a pressed control compresses. */
export const pressScale = { button: 0.96, icon: 0.9, orb: 0.88, tile: 0.97 } as const;

/** Stagger for lists entering: capped so long lists never wait. */
export function stagger(index: number, step = 32, cap = 10): number {
  return Math.min(Math.max(0, index), cap) * step;
}
