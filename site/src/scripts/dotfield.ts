// Halftone dot gradients: a grid of dots whose size and colour follow a soft field, drawn on canvas.
//   wave → a ribbon of dots rippling across (the "signal" before the GPS lock)
//   mesh → drifting colour blobs rendered as dithered dots (a grainy gradient)
// Animates only while on screen; draws one still frame when reduced motion is preferred.

type Variant = 'wave' | 'mesh';
const COLORS: [number, number, number][] = [[255, 227, 59], [241, 161, 128], [168, 207, 162]]; // yellow, clay, fern

function mix(t: number): [number, number, number] {
  const x = Math.min(Math.max(t, 0), 1) * (COLORS.length - 1);
  const i = Math.min(Math.floor(x), COLORS.length - 2);
  const f = x - i;
  const a = COLORS[i], b = COLORS[i + 1];
  return [a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f];
}

function setup(canvas: HTMLCanvasElement, reduced: boolean) {
  const variant = (canvas.dataset.dotfield as Variant) || 'mesh';
  const narrow = window.innerWidth < 700;
  const gap = Number(canvas.dataset.gap || (variant === 'wave' ? (narrow ? 9 : 13) : (narrow ? 9 : 11)));
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  let w = 0, h = 0, dpr = 1, raf = 0, visible = false;
  const seed = Math.random() * 100;

  const resize = () => {
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    w = canvas.clientWidth; h = canvas.clientHeight;
    canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  };

  const draw = (t: number) => {
    ctx.clearRect(0, 0, w, h);
    const time = t / 1000;
    const max = gap * 0.42;
    for (let y = gap / 2; y < h; y += gap) {
      for (let x = gap / 2; x < w; x += gap) {
        const u = x / w, v = y / h;
        let k: number;
        if (variant === 'wave') {
          // Two interfering sine ribbons; dots swell near them, like a signal sweeping across.
          const c1 = 0.5 + Math.sin(u * 6.2 + time * 0.9 + seed) * 0.16 + Math.sin(u * 2.1 - time * 0.4) * 0.08;
          const c2 = 0.5 + Math.sin(u * 4.3 - time * 0.7 + seed * 2) * 0.22;
          const d = Math.min(Math.abs(v - c1), Math.abs(v - c2) * 1.4);
          k = Math.max(0, 1 - d / 0.22) ** 1.6;
        } else {
          // Three soft blobs drifting slowly, summed into one field.
          const bx1 = 0.3 + Math.sin(time * 0.13 + seed) * 0.2, by1 = 0.4 + Math.cos(time * 0.11) * 0.2;
          const bx2 = 0.72 + Math.cos(time * 0.09 + seed) * 0.18, by2 = 0.62 + Math.sin(time * 0.12) * 0.2;
          const bx3 = 0.5 + Math.sin(time * 0.07 + 2) * 0.3, by3 = 0.15 + Math.cos(time * 0.1 + 1) * 0.1;
          const f = (cx: number, cy: number, r: number) => Math.exp(-(((u - cx) * (w / h)) ** 2 + (v - cy) ** 2) / r);
          k = Math.min(1, f(bx1, by1, 0.05) + f(bx2, by2, 0.06) * 0.85 + f(bx3, by3, 0.03) * 0.6);
        }
        // Ordered dither: tiny per-dot jitter breaks banding into grain.
        const jitter = ((Math.sin(x * 12.9898 + y * 78.233) * 43758.5453) % 1 + 1) % 1;
        const r = max * k + (jitter - 0.5) * 0.6;
        if (r < 0.35) continue;
        const [cr, cg, cb] = mix(variant === 'wave' ? u : (u * 0.6 + v * 0.4));
        ctx.fillStyle = `rgba(${cr | 0},${cg | 0},${cb | 0},${(0.25 + k * 0.75).toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(x, y, r, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  };

  const loop = (t: number) => { draw(t); if (visible) raf = requestAnimationFrame(loop); };
  resize();
  draw(performance.now());
  new ResizeObserver(() => { resize(); draw(performance.now()); }).observe(canvas);
  if (reduced) return;
  new IntersectionObserver(([e]) => {
    visible = e.isIntersecting;
    cancelAnimationFrame(raf);
    if (visible) raf = requestAnimationFrame(loop);
  }).observe(canvas);
}

export function initDotFields() {
  const reduced = document.documentElement.classList.contains('no-motion');
  document.querySelectorAll<HTMLCanvasElement>('canvas[data-dotfield]').forEach((c) => setup(c, reduced));
}
