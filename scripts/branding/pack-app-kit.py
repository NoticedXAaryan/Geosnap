"""Render the template examples and verify/package the design handoff."""
import json
from pathlib import Path
import xml.etree.ElementTree as ET
import zipfile

from PIL import Image, ImageDraw, ImageFont, ImageOps

root = Path(__file__).resolve().parents[2]
kit = root / 'assets' / 'brand-v2'
fonts = root / 'assets' / 'brand' / 'fonts'
tokens = json.loads((kit / 'tokens.json').read_text(encoding='utf-8'))
presets = json.loads((kit / 'templates.json').read_text(encoding='utf-8'))['presets']
sample_names = ['arrival', 'meeting-room', 'site-walk']
samples = [Image.open(kit / 'samples' / f'{name}.png').convert('RGB') for name in sample_names]

for photo in samples:
    assert min(photo.size) >= 640

for name in ['capture-intro', 'gallery-empty', 'map-empty', 'location-access']:
    with Image.open(kit / 'illustrations' / f'{name}.png') as artwork:
        assert 'A' in artwork.getbands(), name
        assert artwork.getchannel('A').getextrema() == (0, 255), name

def font(name, size):
    return ImageFont.truetype(str(fonts / f'{name}.ttf'), size)

def render_examples(theme):
    t = tokens[theme]
    board = Image.new('RGB', (1440, 1040), t['canvas'])
    draw = ImageDraw.Draw(board)
    title = font('Sora-600', 46)
    heading = font('Sora-600', 32)
    label = font('Manrope-600', 21)
    metadata = font('SpaceMono-Regular', 17)
    draw.text((48, 33), 'One trip, two ways to keep it.', font=title, fill=t['ink'])
    draw.text((51, 99), 'GEOSNAP  /  FICTIONAL DEMO CAPTURES', font=metadata, fill=t['muted'])
    draw.rounded_rectangle((48, 153, 573, 992), 24, fill=t['surface'], outline=t['border'], width=2)
    draw.rounded_rectangle((599, 153, 1392, 992), 24, fill=t['surface'], outline=t['border'], width=2)
    draw.text((78, 181), 'A day in the field', font=heading, fill=t['ink'])
    draw.text((80, 228), 'PHOTO STRIP', font=metadata, fill=t['primary'])
    for index, (photo, name) in enumerate(zip(samples, ['Arrival', 'Project meeting', 'Site walk'])):
        y = 270 + index * 229
        board.paste(ImageOps.fit(photo, (463, 177)), (79, y))
        draw.text((80, y + 182), name, font=label, fill=t['ink'])
        draw.text((482, y + 186), f'0{index + 1}', font=metadata, fill=t['muted'])

    draw.text((631, 181), 'Workshop walkthrough', font=heading, fill=t['ink'])
    draw.text((633, 228), 'FIELD RECORD', font=metadata, fill=t['primary'])
    board.paste(ImageOps.fit(samples[2], (729, 450)), (631, 270))
    draw.line((632, 746, 1359, 746), fill=t['border'], width=2)
    for y, caption, value in [
        (765, 'PROJECT', 'Workshop visit'),
        (808, 'PLACE', 'Sample workshop • Demo location'),
        (851, 'CAPTURED', '18 Nov 2026, 10:42 • UTC+05:30'),
        (894, 'NOTES', 'Main aisle and marked walk path.'),
    ]:
        draw.text((632, y + 3), caption, font=metadata, fill=t['muted'])
        draw.text((796, y), value, font=label, fill=t['ink'])
    board.save(kit / theme / 'examples.jpg', quality=90, optimize=True)

for theme in ['light', 'dark']:
    paths = sorted((kit / theme).rglob('*.svg'))
    assert len(paths) == 36
    assert [p.relative_to(kit / theme) for p in paths] == sorted(
        p.relative_to(kit / 'light') for p in (kit / 'light').rglob('*.svg'))
    for path in paths:
        ET.parse(path)
        with Image.open(path.with_suffix('.png')) as raster:
            raster.verify()
    for preset in presets:
        xml = ET.parse(kit / theme / 'templates' / f"{preset['id']}.svg")
        slots = [e for e in xml.iter() if e.get('id', '').startswith('photo-slot-')]
        assert len(slots) == preset['photoSlots'], preset['id']
    render_examples(theme)

target = kit / 'geosnap-app-kit.zip'
with zipfile.ZipFile(target, 'w', zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(kit.rglob('*')):
        if path.is_file() and path != target:
            archive.write(path, path.relative_to(root))
    for name in ['Sora-600.ttf', 'Manrope-400.ttf', 'Manrope-600.ttf', 'SpaceMono-Regular.ttf',
                 'sora-OFL.txt', 'manrope-OFL.txt', 'spacemono-OFL.txt']:
        archive.write(fonts / name, (fonts / name).relative_to(root))
    archive.write(root / 'GEOSNAP-PRODUCT-PLAN.md', 'GEOSNAP-PRODUCT-PLAN.md')
    archive.write(root / 'LICENSE', 'LICENSE')
with zipfile.ZipFile(target) as archive:
    assert archive.testzip() is None
print('Validated 36 matched SVG/PNG items per theme, 4 transparent illustrations and 3 sample photos.')
