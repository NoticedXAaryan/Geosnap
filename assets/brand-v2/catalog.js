const groups = [
  ['templates', 'Editable template layouts'],
  ['stamps', 'Geotag stamps'],
  ['illustrations', 'Screen illustrations'],
  ['markers', 'Map markers'],
  ['icons', 'Feature icons'],
  ['identity', 'App identity'],
  ['samples', 'Fictional work-trip photos'],
];
const artwork = ['capture-intro', 'gallery-empty', 'map-empty', 'location-access'];
const samples = ['arrival', 'meeting-room', 'site-walk'];

function card(name, theme) {
  const [group, label] = name.split('/');
  const isArtwork = group === 'illustrations' || group === 'samples';
  const src = isArtwork ? name : theme + '/' + name;
  const display = label.replaceAll('-', ' ');
  const preview = group === 'stamps'
    ? `<div class="stamp"><img src="${src}.png" alt=""><div><strong>Coastal overlook</strong><code>38.72 N · 9.14 W</code></div></div>`
    : `<img loading="lazy" src="${src}.png" alt="">`;
  return `<article><div class="asset ${isArtwork ? 'art' : ''}">${preview}</div><h3>${display}</h3>
    <a href="${src}.png" download aria-label="Download ${display} PNG">PNG</a>
    ${isArtwork ? '' : ` · <a href="${src}.svg" download aria-label="Download ${display} SVG">SVG</a>`}</article>`;
}

function render(theme) {
  document.documentElement.dataset.theme = theme;
  for (const [token, value] of Object.entries(themes[theme])) {
    document.documentElement.style.setProperty('--' + token, value);
  }
  document.getElementById('brand-mark').src = theme + '/identity/route-mark.png';
  document.getElementById('examples').src = theme + '/examples.jpg';
  for (const button of document.querySelectorAll('[data-mode]')) {
    button.setAttribute('aria-pressed', String(button.dataset.mode === theme));
  }
  const assets = [...geoSnapAssets, ...artwork.map((name) => 'illustrations/' + name),
    ...samples.map((name) => 'samples/' + name)];
  const sections = groups.map(([id, title]) => {
    const cards = assets.filter((name) => name.startsWith(id + '/')).map((name) => card(name, theme));
    return `<section><header class="section-header"><h2>${title}</h2></header><div class="grid ${id}">${cards.join('')}</div></section>`;
  });
  const swatches = ['canvas','surface','ink','primary','accent','tagBackground'].map((name) => {
    const color = themes[theme][name];
    return `<div class="swatch"><span style="background:${color}"></span>${name}<code>${color}</code></div>`;
  });
  document.getElementById('collection').innerHTML = sections.join('') +
    `<section><header class="section-header"><h2>Color and type</h2></header><div class="swatches">${swatches.join('')}</div>
     <p>Sora for headings, Manrope for interface text, and Space Mono for timestamps and coordinates.</p></section>`;
}

for (const button of document.querySelectorAll('[data-mode]')) {
  button.addEventListener('click', () => render(button.dataset.mode));
}
render('light');
