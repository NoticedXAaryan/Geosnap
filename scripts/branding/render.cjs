// Run after generate.py. Raster exports use the exact SVG masters, not redraws.
const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');
const root = path.resolve(__dirname, '../../assets/brand');
const manifest = JSON.parse(fs.readFileSync(path.join(root, 'manifest.json'), 'utf8'));
function render(svg, output, width) {
  const result = new Resvg(fs.readFileSync(svg), { fitTo: { mode: 'width', value: width } }).render();
  fs.mkdirSync(path.dirname(output), { recursive: true });
  fs.writeFileSync(output, result.asPng());
  if (result.width !== width || result.height < 1) throw new Error(`Invalid raster ${output}`);
}
for (const asset of manifest.assets) {
  render(path.join(root, asset.svg), path.join(root, 'png', asset.svg.replace(/\.svg$/, '.png')), asset.group === 'icons' ? 96 : asset.width);
}
for (const size of [16, 32, 48]) render(path.join(root, 'app/favicon.svg'), path.join(root, `png/app/favicon-${size}.png`), size);
console.log(`Rendered ${manifest.assetCount} masters + 3 favicon sizes.`);
