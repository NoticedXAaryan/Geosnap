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
    .to('[data-hero-card], [data-hero-hint]', { opacity: 0, y: 20, ease: 'none', duration: .25 }, 0);
}

function interlude() {
  const root = $('[data-interlude]');
  if (!root) return;
  const lines = $$<SVGGeometryElement>('[data-draw]', root);
  lines.forEach((p) => { const len = p.getTotalLength(); gsap.set(p, { strokeDasharray: len, strokeDashoffset: len }); });
  const tl = gsap.timeline({ scrollTrigger: { trigger: root, start: 'top top', end: 'bottom bottom', scrub: 1 } });
  tl.to(lines, { strokeDashoffset: 0, ease: 'none', stagger: .12, duration: 1 })
    .to($('.glow-yellow', root), { opacity: .45, ease: 'none', duration: .6 }, .6)
    .to($('svg', root), { scale: .86, opacity: .0, ease: 'none', duration: .5 }, '+=.2');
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
