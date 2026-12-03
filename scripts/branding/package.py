"""Validate, create a visual contact sheet and package the deliverables."""
from pathlib import Path
import json
import re
import zipfile
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'assets' / 'brand'
manifest = json.loads((OUT / 'manifest.json').read_text())
assets = manifest['assets']
assert len(assets) == 50 and len({a['svg'] for a in assets}) == 50
for asset in assets:
    svg = ET.parse(OUT / asset['svg']).getroot()
    assert svg.attrib['viewBox'] == f'0 0 {asset["width"]} {asset["height"]}'
    assert svg.find('{http://www.w3.org/2000/svg}title') is not None
    with Image.open(OUT / 'png' / asset['svg'].replace('.svg', '.png')) as im:
        factor = 4 if asset['group'] == 'icons' else 1
        assert im.size == (asset['width'] * factor, asset['height'] * factor), asset['name']
        if asset['background']:
            assert im.convert('RGBA').getextrema()[3] == (255,255), asset['name']
for font in manifest['fonts']:
    assert (OUT / 'fonts' / font['file']).stat().st_size > 10000
for family in ['sora','manrope','spacemono']:
    assert 'SIL OPEN FONT LICENSE' in (OUT/'fonts'/f'{family}-OFL.txt').read_text()

def luminance(color):
    rgb = [int(color[i:i+2],16)/255 for i in [1,3,5]]
    rgb = [v/12.92 if v <= .04045 else ((v+.055)/1.055)**2.4 for v in rgb]
    return sum(v*w for v,w in zip(rgb,[.2126,.7152,.0722]))

contrasts = {}
for name, foreground in [('mint','#3DDC97'),('blue','#588CFF'),('paper','#F4F7FB'),('muted','#9AA6BF')]:
    ratio = (luminance(foreground)+.05)/(luminance('#0B0F1A')+.05)
    assert ratio >= 4.5, (name,ratio)
    contrasts[f'{name} on midnight'] = round(ratio,2)

Image.open(OUT/'png/app/favicon-48.png').save(OUT/'app/favicon.ico',sizes=[(16,16),(32,32),(48,48)])
W,H = 1600,1500
board = Image.new('RGB',(W,H),'#eef2f7')
draw = ImageDraw.Draw(board)
title = ImageFont.truetype(str(OUT/'fonts/Sora-600.ttf'),52)
heading = ImageFont.truetype(str(OUT/'fonts/Sora-600.ttf'),23)
body = ImageFont.truetype(str(OUT/'fonts/Manrope-400.ttf'),18)
mono = ImageFont.truetype(str(OUT/'fonts/SpaceMono-Regular.ttf'),15)
draw.text((65,50),'GeoSnap / Brand foundations',font=title,fill='#0B0F1A')
draw.text((68,126),'Every moment. A place.     /     50 original assets + local fonts',font=body,fill='#4b5870')

def place(relative, box, background='#0B0F1A'):
    x,y,w,h=box
    draw.rounded_rectangle((x,y,x+w,y+h),radius=16,fill=background)
    im=Image.open(OUT/relative).convert('RGBA')
    im.thumbnail((w-36,h-36),Image.Resampling.LANCZOS)
    board.paste(im,(int(x+(w-im.width)/2),int(y+(h-im.height)/2)),im)

place('png/logos/lockup-dark.png',(65,184,930,225))
place('png/app/app-icon.png',(1020,184,225,225))
place('png/social/social-avatar.png',(1270,184,265,225))
for i,(name,color) in enumerate([('MIDNIGHT','#0B0F1A'),('CAPTURE MINT','#3DDC97'),('SURVEY BLUE','#588CFF'),('PAPER','#F4F7FB'),('COORDINATE GRAY','#9AA6BF')]):
    x=65+i*298
    draw.rounded_rectangle((x,448,x+273,510),radius=8,fill=color,outline='#cbd5e1')
    draw.text((x,526),name,font=mono,fill='#0B0F1A')
    draw.text((x,550),color,font=mono,fill='#4b5870')
draw.text((65,605),'A custom icon for every capture tool',font=heading,fill='#0B0F1A')
for i,a in enumerate(a for a in assets if a['group']=='icons'):
    x,y=65+(i%12)*124,661+(i//12)*114
    place('png/'+a['svg'].replace('.svg','.png'),(x,y,103,76))
    label=a['name'] if len(a['name'])<13 else 'flip camera'
    draw.text((x,y+82),label,font=ImageFont.truetype(str(OUT/'fonts/Manrope-400.ttf'),13),fill='#4b5870')
draw.text((65,914),'Capture language, from map to memory',font=heading,fill='#0B0F1A')
place('png/social/social-link-card.png',(65,960,720,378))
place('png/graphics/map-route.png',(811,960,354,239))
place('png/patterns/contour-pattern.png',(1190,960,345,239))
draw.text((814,1230),'Sora / Manrope',font=heading,fill='#0B0F1A')
draw.text((814,1278),'28.6139 N  77.2090 E',font=mono,fill='#4b5870')
draw.text((65,1410),'SVG + PNG / app icons / favicons / social templates / licensed fonts / shared tokens',font=body,fill='#4b5870')
board.save(OUT/'brand-overview.png')

archive = OUT/'geosnap-brand-kit.zip'
archive_name = archive.name
(OUT/'LICENSE.txt').write_bytes((ROOT/'LICENSE').read_bytes())
for link in re.findall(r'(?:src|href)="([^"]+)"',(OUT/'index.html').read_text(encoding='utf-8')):
    if link.startswith('#') or link == archive_name: continue
    assert (OUT/link).is_file(), f'Missing catalog link {link}'
report = {'svgMasters':len(assets),'pngExports':len(list((OUT/'png').rglob('*.png'))),'contrastRatios':contrasts,'validation':'passed','appTypecheck':'Blocked by existing components/ExternalLink.tsx:11 typed route mismatch.','appLint':'No existing ESLint configuration or installed ESLint; Expo lint requires setup.'}
(OUT/'validation.json').write_text(json.dumps(report,indent=2)+'\n')
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for path in sorted(OUT.rglob('*')):
        if path.is_file() and path != archive:
            z.write(path,'geosnap-brand-kit/'+path.relative_to(OUT).as_posix())
print(json.dumps(report,indent=2))
print(f'Archive: {archive.stat().st_size:,} bytes')
