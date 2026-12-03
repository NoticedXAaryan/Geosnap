const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');

const root = path.resolve(__dirname, '../../assets/brand-v2');
const original = path.resolve(root, '../brand');
const tokens = JSON.parse(fs.readFileSync(path.join(root, 'tokens.json')));
const templates = JSON.parse(fs.readFileSync(path.join(root, 'templates.json'))).presets;
const icons = [
  'camera', 'video', 'location', 'gallery', 'map', 'compass', 'crosshair', 'shutter',
  'flash', 'flip-camera', 'timer', 'grid', 'layers', 'coordinates', 'timestamp',
  'save', 'share', 'settings', 'delete',
];

const stampStyles = {
  pill: { radius: 35, width: 296 },
  minimal: { radius: 8, width: 262 },
  bold: { radius: 9, width: 296, stripe: true },
  compact: { radius: 9, width: 230 },
  card: { radius: 17, width: 316, divider: true },
};

function svg(width, height, body) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">${body}</svg>`;
}

const route = 'M52 13H31C19 13 10 23 10 34s7 17 18 17h18c4 0 7-2 8-6H29c-7 0-11-4-10-11 1-7 6-12 13-12h20zm-36 47h24c14 0 25-10 25-23 0-8-6-14-15-14H34c-4 0-7 3-8 7h24c5 0 8 3 8 8 0 9-8 15-17 15H20z';

function logo(color, accent) {
  return `<path d="${route}" fill="${color}"/><circle cx="63" cy="16" r="6" fill="${accent}"/>`;
}

function build(theme) {
  const t = tokens[theme];
  const names = [];
  function write(name, markup, width, aspect) {
    const target = path.join(root, theme, name);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target + '.svg', markup);
    const image = new Resvg(markup, { fitTo: { mode: 'width', value: width } }).render();
    if (image.width !== width || image.height !== Math.round(width / aspect)) {
      throw new Error(`Unexpected output size for ${theme}/${name}`);
    }
    fs.writeFileSync(target + '.png', image.asPng());
    names.push(name);
  }

  for (const name of icons) {
    const source = fs.readFileSync(path.join(original, 'icons', name + '.svg'), 'utf8');
    const themed = source.replaceAll('#F4F7FB', t.ink);
    write('icons/' + name, themed, 96, 1);
  }
  for (const [name, style] of Object.entries(stampStyles)) {
    const { radius, width, stripe, divider } = style;
    const edge = name === 'bold' ? t.primary : t.border;
    const body = `<rect x="1" y="1" width="${width - 2}" height="68" rx="${radius}" fill="${t.tagBackground}" stroke="${edge}" stroke-width="2"/>`
      + (stripe ? `<rect x="12" y="16" width="4" height="38" rx="2" fill="${t.accent}"/>` : '')
      + (divider ? `<path d="M54 48h246" stroke="${t.border}"/>` : '')
      + `<path d="M44 28c0 7-9 15-9 15s-9-8-9-15a9 9 0 0 1 18 0Z" fill="${t.primary}"/><circle cx="35" cy="28" r="3" fill="${t.tagBackground}"/>`;
    write('stamps/' + name, svg(width, 70, body), width * 3, width / 70);
  }
  for (const name of ['photo', 'video', 'selected']) {
    const fill = name === 'selected' ? t.accent : t.primary;
    const content = name === 'video'
      ? '<path d="M18 12l11 7-11 7Z"/>'
      : '<path d="M14 15h5l2-3h6l2 3h4v11H14Z"/><circle cx="23.5" cy="20" r="3" fill="none" stroke-width="1.5"/>';
    const glyphColor = name === 'selected' ? tokens.dark.canvas : t.onPrimary;
    const mark = `<path d="M24 2a18 18 0 0 0-18 18c0 13 18 28 18 28S42 33 42 20A18 18 0 0 0 24 2Z" fill="${fill}" stroke="${t.surface}" stroke-width="2"/><g fill="${glyphColor}" stroke="${fill}">${content}</g>`;
    write('markers/' + name, svg(48, 50, mark), 144, 48 / 50);
  }
  write('identity/route-mark', svg(76, 76, logo(t.primary, t.accent)), 304, 1);
  write('identity/favicon', svg(76, 76, logo(t.primary, t.accent)), 32, 1);
  write('identity/app-icon', svg(1024, 1024,
    `<rect width="1024" height="1024" fill="${theme === 'light' ? t.primary : t.canvas}"/><g transform="translate(208 208) scale(8)">${logo('#F3E8B5', t.accent)}</g>`), 1024, 1);
  const slots = {
    'place-caption': [[0, 0, 1200, 1500]],
    postcard: [[80, 80, 1040, 1070]],
    'photo-strip': [[80, 150, 1040, 455], [80, 655, 1040, 455], [80, 1160, 1040, 455]],
    'field-record': [[80, 150, 1040, 800]],
    'inspection-pair': [[70, 170, 710, 770], [820, 170, 710, 770]],
    'trip-contact-sheet': [[70, 170, 710, 380], [820, 170, 710, 380], [70, 630, 710, 380],
      [820, 630, 710, 380], [70, 1090, 710, 380], [820, 1090, 710, 380]],
  };
  for (const preset of templates) {
    const { id, width, height, photoSlots } = preset;
    if (slots[id].length !== photoSlots) throw new Error('Incorrect slot count for ' + id);
    const frames = slots[id].map(([x, y, w, h], index) =>
      `<rect id="photo-slot-${index + 1}" x="${x}" y="${y}" width="${w}" height="${h}" fill="${t.border}"/>`).join('');
    const plate = id === 'place-caption'
      ? `<rect id="caption-plate" x="64" y="1290" width="680" height="136" rx="28" fill="${t.tagBackground}"/>`
      : '';
    const base = `<rect id="paper" width="${width}" height="${height}" fill="${t.canvas}"/>`;
    write('templates/' + id, svg(width, height, base + frames + plate), 480, width / height);
  }
  return names;
}

const light = build('light');
const dark = build('dark');
if (JSON.stringify(light) !== JSON.stringify(dark)) throw new Error('Theme assets must match');
fs.writeFileSync(path.join(root, 'assets.js'),
  `const geoSnapAssets = ${JSON.stringify(light, null, 2)};\nconst themes = ${JSON.stringify({ light: tokens.light, dark: tokens.dark }, null, 2)};\n`);
console.log(`Built ${light.length} matched asset pairs.`);
