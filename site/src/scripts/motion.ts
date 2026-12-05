// Site choreography: preloader, smooth scroll, the hero tableau, line-art interlude,
// kinetic statement, sticky steps, reveals and parallax. Everything degrades to static
// content when the visitor prefers reduced motion.
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import Lenis from 'lenis';

gsap.registerPlugin(ScrollTrigger);

const $ = <T extends Element = HTMLElement>(s: string, root: ParentNode = document) => root.querySelector<T>(s);
const $$ = <T extends Element = HTMLElement>(s: string, root: ParentNode = document) => Array.from(root.querySelectorAll<T>(s));

function splitWords(el: HTMLElement) {
  // Wrap each word in a span, keeping inline chips (icons) as they are.
  const nodes = Array.from(el.childNodes);
  el.textContent = '';
  for (const node of nodes) {
    if (node.nodeType === Node.TEXT_NODE) {
      for (const part of (node.textContent ?? '').split(/(\s+)/)) {
        if (!part) continue;
        if (/^\s+$/.test(part)) { el.append(' '); continue; }
        const s = document.createElement('span');
        s.className = 'w';
        s.textContent = part;
        el.append(s);
      }
    } else {
      const s = document.createElement('span');
      s.className = 'w';
      s.append(node);
      el.append(s);
    }
  }
  return $$('.w', el);
}

if ('scrollRestoration' in history) history.scrollRestoration = 'manual';

function nav() {
  // Header: full logo top-left at the top of the page; tucked into the pill once you scroll.
  const root = document.documentElement;
  const onScroll = () => root.classList.toggle('at-top', window.scrollY < 40);
  onScroll();
  window.addEventListener('scroll', onScroll, { passive: true });
  const button = $('[data-menu]');
  const sheet = $('[data-sheet]');
  if (!button || !sheet) return;
  button.addEventListener('click', () => {
    const open = button.getAttribute('aria-expanded') !== 'true';
    button.setAttribute('aria-expanded', String(open));
    sheet.hidden = !open;
    document.body.style.overflow = open ? 'hidden' : '';
  });
}

function preloader(reduced: boolean) {
  const el = $('[data-preloader]');
  if (!el) return Promise.resolve();
  const seen = document.documentElement.classList.contains('seen');
  try { sessionStorage.setItem('gs-seen', '1'); } catch { /* ignore */ }
  if (seen || reduced) { el.remove(); return Promise.resolve(); }
  return new Promise<void>((done) => {
    const tl = gsap.timeline({ onComplete: () => { el.remove(); done(); } });
    tl.fromTo('[data-corner="a"]', { x: -40, y: -40, opacity: 0 }, { x: 0, y: 0, opacity: 1, duration: .55, ease: 'power3.out' })
      .fromTo('[data-corner="b"]', { x: 40, y: 40, opacity: 0 }, { x: 0, y: 0, opacity: 1, duration: .55, ease: 'power3.out' }, '<')
      .to('[data-bar]', { width: '100%', duration: .7, ease: 'power2.inOut' }, 0)
      .to(el, { yPercent: -100, duration: .7, ease: 'power3.inOut' }, '+=.1');
  });
}

function hero() {
  const root = $('[data-hero]');
  if (!root) return;
  const phone = $('[data-hero-phone]', root);
  const word = $('[data-hero-word]', root);
  const contours = $$('[data-ring]', root);
  // Entrance: wordmark rises, phone swings up from below, rings ripple out.
  gsap.from(word, { y: 60, opacity: 0, duration: 1.1, ease: 'power3.out', delay: .1 });
  gsap.from($('.hero-phone', root), { y: 260, opacity: 0, duration: 1.4, ease: 'power3.out', delay: .2 });
  gsap.from(contours, { scale: .6, opacity: 0, transformOrigin: '50% 50%', duration: 1.6, ease: 'power2.out', stagger: .04 });
  gsap.from('[data-hero-card], [data-hero-hint]', { y: 30, opacity: 0, duration: .9, delay: .7, ease: 'power3.out' });
  // Idle: the rings breathe like a GPS fix settling.
  gsap.to(contours, { scale: 1.035, transformOrigin: '50% 50%', duration: 3, ease: 'sine.inOut', yoyo: true, repeat: -1, stagger: { each: .12, from: 'start' } });
  // Scroll: the phone straightens and comes forward; the wordmark lifts away.
  const tl = gsap.timeline({ scrollTrigger: { trigger: root, start: 'top top', end: 'bottom bottom', scrub: 1, invalidateOnRefresh: true } });
  tl.fromTo(phone, { rotateX: 24, rotateZ: -16, rotateY: 12, y: 0, scale: .96 }, { rotateX: 0, rotateZ: 0, rotateY: 0, y: () => -window.innerHeight * 0.3, scale: 1.08, ease: 'none' }, 0)
    .to(word, { y: () => -window.innerHeight * 0.16, opacity: 0, scale: .94, ease: 'none', duration: .6 }, 0)
    .to('[data-hero] .contours', { scale: 1.35, opacity: .35, ease: 'none' }, 0)
    .to('[data-hero-card], [data-hero-hint]', { opacity: 0, y: 20, ease: 'none', duration: .25 }, 0)
    // Leave before the stage scrolls away, so nothing is cut off at its edge.
    .to($('.hero-phone', root), { opacity: 0, y: () => -window.innerHeight * 0.08, ease: 'none', duration: .22 }, .78)
    .to($('.contours', root), { opacity: 0, ease: 'none', duration: .22 }, .78);
}

function interlude() {
  const root = $('[data-interlude]');
  if (!root) return;
  const acc = $('[data-acc]', root)!;
  const hud = $('.lock-hud', root)!;
  const shown = { n: 48 };
  gsap.set($$('.ring', root), { transformOrigin: '200px 192px' });
  gsap.set($$('[data-corner]', root), { transformOrigin: '128px 128px' });
  const tl = gsap.timeline({
    scrollTrigger: { trigger: root, start: 'top top', end: 'bottom bottom', scrub: .8 },
    defaults: { ease: 'none' },
  });
  // 1. Searching: wide, faint rings converge as the accuracy tightens.
  tl.fromTo($$('.ring', root), { scale: 2.1, opacity: .08 }, { scale: 1, opacity: .55, duration: 3.5, stagger: .25, ease: 'power2.out' }, 0)
    .fromTo(shown, { n: 48 }, { n: 5, duration: 3.5, ease: 'power2.out', onUpdate: () => { acc.textContent = `GPS ±${Math.round(shown.n)} m`; } }, 0)
    .fromTo(hud, { opacity: 0, y: 10 }, { opacity: 1, y: 0, duration: .6 }, 0)
    // 2. The pin drops onto the fix.
    .fromTo($('[data-pin]', root), { y: -260, opacity: 0 }, { y: 0, opacity: 1, duration: 1.6, ease: 'bounce.out' }, 2.6)
    .fromTo($('[data-shadow]', root), { scaleX: .2, opacity: 0, transformOrigin: '200px 254px' }, { scaleX: 1, opacity: .5, duration: 1.6, ease: 'bounce.out' }, 2.6)
    // 3. The viewfinder closes: the pieces become the GeoSnap mark.
    .fromTo($$('[data-corner]', root), { scale: 2.4, opacity: 0 }, { scale: 1, opacity: 1, duration: 1.4, ease: 'power3.out' }, 4)
    .to($$('.ring', root), { opacity: .18, duration: 1 }, 4.4)
    // 4. The place appears.
    .fromTo($('[data-coords]', root), { opacity: 0, y: 14, clipPath: 'inset(0 100% 0 0)' }, { opacity: 1, y: 0, clipPath: 'inset(0 0% 0 0)', duration: 1.2 }, 5.3)
    .fromTo($('[data-venue]', root), { opacity: 0, y: 18 }, { opacity: 1, y: 0, duration: 1 }, 5.9)
    .fromTo($('.glow-yellow', root), { opacity: .1, scale: .7 }, { opacity: .55, scale: 1, duration: 2.4 }, 4.6)
    .to({}, { duration: 1.4 });
  // The readout turns green once the mark has formed.
  ScrollTrigger.create({ trigger: root, start: 'top top', end: 'bottom bottom', onUpdate: (self) => hud.classList.toggle('locked', self.progress > .6) });
}

function kinetic() {
  $$('[data-kinetic]').forEach((el) => {
    const words = splitWords(el);
    gsap.to(words, { opacity: 1, ease: 'none', stagger: .1, scrollTrigger: { trigger: el, start: 'top 80%', end: 'bottom 45%', scrub: true } });
  });
  $$('[data-blur]').forEach((el) => {
    const words = splitWords(el);
    gsap.to(words, { opacity: 1, filter: 'blur(0px)', ease: 'none', stagger: .05, scrollTrigger: { trigger: el, start: 'top 85%', end: 'bottom 60%', scrub: true } });
  });
}

function steps() {
  const items = $$('[data-step]');
  const screens = $$('[data-screen]');
  if (!items.length) return;
  items.forEach((item, i) => {
    ScrollTrigger.create({
      trigger: item, start: 'top 55%', end: 'bottom 55%',
      onToggle: (self) => {
        if (!self.isActive) return;
        items.forEach((n, j) => n.classList.toggle('on', j === i));
        screens.forEach((s, j) => s.classList.toggle('on', j === i));
      },
    });
  });
  items[0].classList.add('on');
}

function reveals() {
  $$('[data-reveal]').forEach((el) => {
    gsap.to(el, { opacity: 1, y: 0, duration: 1, ease: 'power3.out', delay: Number(el.dataset.delay ?? 0), scrollTrigger: { trigger: el, start: 'top 88%' } });
  });
  $$('[data-parallax]').forEach((img) => {
    gsap.fromTo(img, { yPercent: -8 }, { yPercent: 8, ease: 'none', scrollTrigger: { trigger: img.parentElement, start: 'top bottom', end: 'bottom top', scrub: true } });
  });
}

export function initMotion() {
  nav();
  const reduced = document.documentElement.classList.contains('no-motion');
  if (reduced) { $$('[data-preloader]').forEach((n) => n.remove()); return; }

  const lenis = new Lenis({ lerp: .1, smoothWheel: true });
  lenis.on('scroll', ScrollTrigger.update);
  gsap.ticker.add((t) => lenis.raf(t * 1000));
  gsap.ticker.lagSmoothing(0);
  // In-page links glide instead of jumping.
  $$<HTMLAnchorElement>('a[href^="#"]').forEach((a) => a.addEventListener('click', (e) => {
    const target = $(a.getAttribute('href') ?? '');
    if (target) { e.preventDefault(); lenis.scrollTo(target, { offset: -90 }); }
  }));

  preloader(reduced).then(() => {
    hero();
    interlude();
    kinetic();
    steps();
    reveals();
    ScrollTrigger.refresh();
  });
}
