const root = document.documentElement;
const chapters = [...document.querySelectorAll('[data-scene]')];
const noise = document.querySelector('.interruption');
const cards = [...document.querySelectorAll('.ad')];
const spread = document.querySelector('.app-spread');
const motionButton = document.querySelector('.motion-toggle');
const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
const clamp = (value, min = 0, max = 1) => Math.max(min, Math.min(max, value));
const smooth = value => value * value * (3 - 2 * value);
let paused = false;
let queued = false;
let active = false;
const reveals = new IntersectionObserver(entries => {
  entries.forEach(({ isIntersecting, target }) => {
    if (isIntersecting) {
      target.classList.add('is-visible');
      reveals.unobserve(target);
    }
  });
}, { threshold: .12 });
document.querySelectorAll('[data-reveal]').forEach(node => reveals.observe(node));

function draw() {
  queued = false;
  if (!active) return;
  const vh = window.innerHeight;
  const vw = window.innerWidth;
  for (const chapter of chapters) {
    const box = chapter.getBoundingClientRect();
    if (box.bottom > 0 && box.top < vh) {
      const travel = clamp((vh / 2 - box.top - box.height / 2) / vh, -1, 1);
      chapter.style.setProperty('--scene-shift', (travel * 34).toFixed(2) + 'px');
    }
  }
  if (spread) {
    const box = spread.getBoundingClientRect();
    const travel = clamp((vh / 2 - box.top - box.height / 2) / vh, -1, 1);
    spread.style.setProperty('--phone-shift', (travel * 32).toFixed(2) + 'px');
  }
  if (!noise) return;
  const box = noise.getBoundingClientRect();
  const progress = clamp((vh * .18 - box.top) / (box.height - vh * .73));
  noise.style.setProperty('--tunnel-scale', (1.02 + .17 * smooth(progress)).toFixed(3));
  noise.style.setProperty('--tunnel-opacity', (1 - .64 * smooth(clamp((progress - .87) / .13))).toFixed(3));

  cards.forEach((card, index) => {
    const drop = clamp((progress - .025 - index * .045) / .55);
    const spin = progress * (Math.PI * 2.7) + index * 1.06;
    const distance = 1.21 - .38 * smooth(drop);
    const x = Math.cos(spin) * Math.min(vw * .47, 740) * distance;
    const fall = -vh * .98 * (1 - smooth(drop));
    const y = Math.sin(spin) * Math.min(vh * .4, 375) * distance + fall;
    const depth = (Math.sin(spin + .75) + 1) / 2;
    const opacity = smooth(clamp(drop * 3.5)) * (1 - smooth(clamp((progress - .88) / .12)));
    card.style.setProperty('--x', x.toFixed(1) + 'px');
    card.style.setProperty('--y', y.toFixed(1) + 'px');
    card.style.setProperty('--roll', (Math.cos(spin) * 26 + index * 3 - 8).toFixed(1) + 'deg');
    card.style.setProperty('--yaw', (Math.sin(spin) * 42).toFixed(1) + 'deg');
    card.style.setProperty('--scale', (.39 + depth * .8).toFixed(3));
    card.style.setProperty('--ad-opacity', opacity.toFixed(3));
    card.style.zIndex = String(Math.round(depth * 30));
  });
}

function schedule() {
  if (!queued && active) {
    queued = true;
    requestAnimationFrame(draw);
  }
}

function setMotion() {
  active = !reducedMotion.matches && !paused;
  root.classList.toggle('motion-ready', active);
  root.classList.toggle('motion-off', !active);
  motionButton.hidden = reducedMotion.matches;
  motionButton.setAttribute('aria-pressed', String(paused));
  motionButton.textContent = paused ? 'Resume motion' : 'Pause motion';
  schedule();
}

motionButton.addEventListener('click', () => { paused = !paused; setMotion(); });
reducedMotion.addEventListener('change', setMotion);
window.addEventListener('scroll', schedule, { passive: true });
window.addEventListener('resize', schedule, { passive: true });
setMotion();
