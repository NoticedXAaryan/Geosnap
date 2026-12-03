"""Build GeoSnap's original vector identity. Requires fontTools (pip install fonttools).
All generated artwork stays in assets/brand; no runtime app changes.
"""
from pathlib import Path
import hashlib
import html
import json
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'assets' / 'brand'
NAVY, MINT, BLUE, WHITE, MUTED = '#0B0F1A', '#3DDC97', '#588CFF', '#F4F7FB', '#9AA6BF'
records = []
fonts = {}

def load_fonts():
    for family, weight in [('Sora', 600), ('Manrope', 400), ('Manrope', 600)]:
        font = TTFont(OUT / 'fonts' / f'{family}-Variable.ttf')
        fonts[(family, weight)] = instantiateVariableFont(font, {'wght': weight})
    fonts[('SpaceMono', 400)] = TTFont(OUT / 'fonts' / 'SpaceMono-Regular.ttf')
    # Static, unmodified instances are convenient for mobile font loading.
    for (family, weight), font in fonts.items():
        if family != 'SpaceMono':
            font.save(OUT / 'fonts' / f'{family}-{weight}.ttf')

def text(value, x, y, size, color=WHITE, family='Sora', weight=600, spacing=0):
    font = fonts[(family, weight)]
    glyphs, cmap = font.getGlyphSet(), font.getBestCmap()
    scale = size / font['head'].unitsPerEm
    cursor, paths = 0, []
    for char in value:
        name = cmap[ord(char)]
        pen = SVGPathPen(glyphs)
        glyphs[name].draw(pen)
        paths.append(f'<path transform="translate({cursor:g} 0)" d="{pen.getCommands()}"/>')
        cursor += glyphs[name].width + spacing / scale
    return f'<g fill="{color}" transform="translate({x} {y}) scale({scale} {-scale})">{"".join(paths)}</g>'

def rect(x, y, w, h, fill, radius=0):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="{fill}"/>'

def line(d, color=MINT, width=2):
    return f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>'

def mark(x=0, y=0, size=96, color=MINT, frame=BLUE, compact=False):
    pin = f'<path fill="{color}" fill-rule="evenodd" d="M48 19C33.64 19 23 30.1 23 44c0 17 25 38 25 38s25-21 25-38C73 30.1 62.36 19 48 19ZM48 32a12 12 0 1 1 0 24 12 12 0 0 1 0-24Z"/>'
    crop = '' if compact else line('M12 31V16a4 4 0 0 1 4-4h15 M65 12h15a4 4 0 0 1 4 4v15 M84 65v15a4 4 0 0 1-4 4H65 M31 84H16a4 4 0 0 1-4-4V65', frame, 4)
    return f'<g transform="translate({x} {y}) scale({size / 96})">{crop}{pin}</g>'

def asset(name, group, w, h, body, bg=None, note=''):
    relative = f'{group}/{name}.svg'
    path = OUT / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    title = name.replace('-', ' ').title()
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-labelledby="title"><title id="title">GeoSnap {title}</title>{rect(0,0,w,h,bg) if bg else ""}{body}</svg>'
    path.write_text(svg, encoding='utf-8')
    records.append(dict(name=name, group=group, width=w, height=h, svg=relative, background=bg, note=note))

def route_art(w=600, h=400):
    body = ''.join(line(f'M{x} 0V{h}', '#243047', 1) for x in range(0,w,40))
    body += ''.join(line(f'M0 {y}H{w}', '#243047', 1) for y in range(0,h,40))
    body += line(f'M0 {h*.8}C{w*.3} {h*.8} {w*.2} {h*.2} {w*.5} {h*.3}S{w*.7} {h*.7} {w} {h*.15}', BLUE, 18)
    body += f'<path d="M{w*.14} {h*.7}L{w*.34} {h*.7}L{w*.34} {h*.47}L{w*.64} {h*.47}L{w*.64} {h*.25}" fill="none" stroke="{MINT}" stroke-width="3" stroke-dasharray="6 8"/>'
    return body

def build():
    load_fonts()
    asset('symbol', 'logos', 96,96,mark(), note='Primary symbol; minimum 24 px; use compact pin below 24 px.')
    asset('symbol-ink', 'logos',96,96,mark(color=NAVY,frame=NAVY))
    asset('symbol-white', 'logos',96,96,mark(color=WHITE,frame=WHITE))
    asset('wordmark', 'logos',420,100,text('GeoSnap',10,76,77,NAVY))
    asset('lockup-light', 'logos',560,144,mark(16,24,96)+text('GeoSnap',134,96,72,NAVY))
    asset('lockup-dark', 'logos',560,144,mark(16,24,96)+text('GeoSnap',134,96,72),NAVY)
    asset('lockup-stacked', 'logos',320,280,mark(100,16,120)+text('GeoSnap',24,220,56)+text('EVERY MOMENT. A PLACE.',37,254,13,MUTED,'SpaceMono',400),NAVY)
    # Mobile artwork is supplied as a separate kit, ready for an explicit app rollout.
    asset('app-icon', 'app',1024,1024,mark(192,192,640),NAVY,note='Square opaque store artwork; platform applies the corner mask.')
    asset('adaptive-foreground', 'app',1080,1080,mark(270,270,540),note='Central 54/108 dp artwork stays inside the circular 66 dp safe area.')
    asset('adaptive-background', 'app',1080,1080,'',NAVY)
    asset('adaptive-monochrome', 'app',1080,1080,mark(270,270,540,color='#000000',frame='#000000'))
    asset('splash-symbol', 'app',288,288,mark(48,48,192),note='Transparent symbol; pair with navy splash background.')
    asset('apple-touch-icon', 'app',180,180,mark(30,30,120),NAVY)
    asset('favicon', 'app',32,32,mark(-4,-4,40,compact=True),NAVY,note='Simplified pin for small browser tabs.')
    asset('pwa-icon', 'app',512,512,mark(128,128,256),NAVY,note='Maskable artwork inside central 80% safe circle.')
    icons = {
      'camera':'<path d="M3 7h4l2-3h6l2 3h4v13H3Z"/><circle cx="12" cy="13" r="4"/>',
      'video':'<rect x="3" y="6" width="12" height="12" rx="2"/><path d="m15 10 6-3v10l-6-3Z"/>',
      'location':'<path d="M19 10c0 5-7 11-7 11S5 15 5 10a7 7 0 0 1 14 0Z"/><circle cx="12" cy="10" r="2.5"/>',
      'gallery':'<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8" cy="8" r="1.5"/><path d="m3 17 5-5 4 4 4-6 5 7"/>',
      'map':'<path d="m3 5 6-2 6 2 6-2v16l-6 2-6-2-6 2ZM9 3v16M15 5v16"/>',
      'compass':'<circle cx="12" cy="12" r="9"/><path d="m16 8-2 6-6 2 2-6Z"/>',
      'crosshair':'<circle cx="12" cy="12" r="6"/><circle cx="12" cy="12" r="1"/><path d="M12 2v4m0 12v4M2 12h4m12 0h4"/>',
      'shutter':'<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="6"/>',
      'flash':'<path d="m13 2-9 12h7l-1 8L20 9h-7Z"/>',
      'flip-camera':'<path d="M4 8a8 8 0 0 1 14-3l2 3M20 3v5h-5M20 16a8 8 0 0 1-14 3l-2-3M4 21v-5h5"/>',
      'timer':'<circle cx="12" cy="14" r="7"/><path d="M9 2h6m-3 0v5m0 4v4l3 2m3-11 2-2"/>',
      'grid':'<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M9 3v18m6-18v18M3 9h18M3 15h18"/>',
      'layers':'<path d="m12 3 10 6-10 6L2 9Zm-10 12 10 6 10-6M2 12l10 6 10-6"/>',
      'coordinates':'<path d="M8 3H3v5m13-5h5v5M3 16v5h5m8 0h5v-5M12 7v10M7 12h10"/>',
      'route':'<circle cx="5" cy="5" r="2"/><circle cx="19" cy="19" r="2"/><path d="M5 7v7a5 5 0 0 0 10 0V10a2 2 0 0 1 4 0v7"/>',
      'altitude':'<path d="m2 20 8-14 5 8 3-5 4 11ZM7 11l3 2 3-2M5 4h8"/>',
      'timestamp':'<circle cx="12" cy="12" r="9"/><path d="M12 6v6l4 2"/>',
      'save':'<path d="M12 3v12m-5-5 5 5 5-5M4 15v6h16v-6"/>',
      'share':'<circle cx="5" cy="12" r="3"/><circle cx="19" cy="5" r="3"/><circle cx="19" cy="19" r="3"/><path d="m8 10 8-4m-8 8 8 4"/>',
      'settings':'<path d="M3 6h8m4 0h6M3 12h2m4 0h12M3 18h12m4 0h2"/><circle cx="13" cy="6" r="2"/><circle cx="7" cy="12" r="2"/><circle cx="17" cy="18" r="2"/>',
      'support':'<path d="M20 5c-3-3-6-1-8 1-2-2-5-4-8-1s-1 6 0 7l8 8 8-8c1-1 3-4 0-7Z"/>',
      'shield':'<path d="m12 2 8 3v6c0 5-8 11-8 11S4 16 4 11V5Zm-4 9 3 3 5-6"/>',
      'search':'<circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/>',
      'delete':'<path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7"/>',
    }
    for name, paths in icons.items():
        asset(name,'icons',24,24,f'<g fill="none" stroke="{WHITE}" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">{paths}</g>',note='24 px grid, 1.75 px stroke; recolor stroke for light surfaces. Use a 44 pt / 48 dp touch target.')
    asset('map-pin','graphics',96,120,mark(0,0,96)+f'<ellipse cx="48" cy="110" rx="15" ry="4" fill="{BLUE}"/>')
    asset('capture-stamp','graphics',440,140,line('M18 42V18h24M398 18h24v24M422 98v24h-24M42 122H18V98',MINT,3)+text('GEOSNAP / CAPTURED',44,55,19,WHITE,'SpaceMono',400)+text('28.6139 N  77.2090 E',44,93,19,MINT,'SpaceMono',400),NAVY,note='Sample coordinates are decorative; replace with actual capture data.')
    asset('map-route','graphics',600,400,route_art(),NAVY)
    scene = route_art(400,240)+mark(222,26,96)+text('A place for every moment.',22,288,23)
    asset('first-capture','graphics',400,320,scene,NAVY)
    scene = rect(110,45,180,145,'#1C2438',16)+line('M140 145l35-35 25 25 30-45 34 55',BLUE,3)+mark(146,78,108)+text('Your next memory starts here.',23,252,20)
    asset('empty-gallery','graphics',400,300,scene,NAVY)
    pattern = ''.join(line(f'M{-180+i*55} 0Q{100+i*25} 180 {-140+i*55} 360T{40+i*55} 720', '#2A9F6E',1.5) for i in range(16))
    asset('contour-pattern','patterns',720,720,pattern,NAVY)
    pattern = ''.join(line(f'M{x-4} {y}h8M{x} {y-4}v8','#2A3348',1) for x in range(24,720,48) for y in range(24,480,48))
    asset('survey-grid','patterns',720,480,pattern,NAVY)
    asset('social-avatar','social',800,800,mark(160,160,480),NAVY)
    hero = route_art(1200,630)+rect(0,0,700,630,NAVY)+mark(60,50,72)+text('GeoSnap',150,102,44)+text('Keep the moment.',64,300,60)+text('Remember the place.',64,377,51)+text('GEOTAGGED PHOTOS + VIDEO',68,538,18,MINT,'SpaceMono',400)+mark(815,220,220)
    asset('social-link-card','social',1200,630,hero,NAVY)
    square = mark(60,60,96)+text('GeoSnap',175,128,54)+text('Every moment.',70,470,92)+text('A place.',70,590,92,MINT)+line('M76 780H1000',BLUE,3)+text('CAPTURE / LOCATE / REMEMBER',76,849,25,WHITE,'SpaceMono',400)+text('GEOTAGGED PHOTOS + VIDEO',76,914,21,MUTED,'SpaceMono',400)
    asset('social-square','social',1080,1080,square,NAVY)
    story = mark(80,260,110)+text('GeoSnap',215,340,62)+text('Take it all in.',80,820,94)+text('Keep where.',80,950,94,MINT)+line('M80 1150H1000',BLUE,3)+text('PHOTOS. VIDEO. COORDINATES.',80,1260,30,WHITE,'SpaceMono',400)+text('Every moment. A place.',80,1560,42)
    asset('social-story','social',1080,1920,story,NAVY,note='Keep essential content within y=250..1670 for platform overlays.')
    tokens = {'name':'GeoSnap / Field Capture','colors':{'navy':NAVY,'surface':'#141A29','mint':MINT,'blue':BLUE,'white':WHITE,'muted':MUTED,'danger':'#FF6B6B'},'fonts':{'display':'Sora-600','body':'Manrope-400','bodyStrong':'Manrope-600','coordinates':'SpaceMono-Regular'},'typeScale':{'display':48,'title':32,'heading':24,'body':16,'caption':12},'spacing':[4,8,12,16,24,32,48,64],'icon':{'grid':24,'stroke':1.75,'minTouchIOS':44,'minTouchAndroid':48}}
    (OUT/'tokens.json').write_text(json.dumps(tokens,indent=2)+'\n')
    (OUT/'tokens.css').write_text(':root {\n'+''.join(f'  --geo-{k}: {v};\n' for k,v in tokens['colors'].items())+'}\n'+''.join(f'@font-face {{ font-family: "{family}"; src: url("fonts/{file}") format("truetype"); font-weight: {weight}; font-display: swap; }}\n' for family,file,weight in [('Sora','Sora-600.ttf',600),('Manrope','Manrope-400.ttf',400),('Manrope','Manrope-600.ttf',600),('Space Mono','SpaceMono-Regular.ttf',400)]))
    manifest = {'brand':'GeoSnap','version':1,'assetCount':len(records),'assets':records,'fonts':[{'file':p.name,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()} for p in sorted((OUT/'fonts').glob('*.ttf'))]}
    (OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
    catalog()
    print(f'Generated {len(records)} SVG masters, tokens, fonts, and visual catalog.')

def catalog():
    sections = []
    for group in ['logos','app','icons','graphics','patterns','social']:
        cards = []
        for r in records:
            if r['group'] != group: continue
            light = r['name'] in ['symbol-ink','wordmark','lockup-light']
            cards.append(f'<article><div class="art {"paper" if light else ""}"><img src="{r["svg"]}" alt="{html.escape(r["name"])}" loading="lazy"></div><h3>{r["name"].replace("-"," ")}</h3><p>{r["width"]} × {r["height"]} · <a href="{r["svg"]}" download>SVG</a> / <a href="png/{group}/{r["name"]}.png" download>PNG</a></p></article>')
        sections.append(f'<section id="{group}"><header><h2>{group.title()}</h2><span>{len(cards)} assets</span></header><div class="grid {group}">{"".join(cards)}</div></section>')
    palette = ''.join(f'<div><i style="background:{color}"></i><strong>{name}</strong><code>{color}</code></div>' for name,color in [('Midnight',NAVY),('Capture mint',MINT),('Survey blue',BLUE),('Paper',WHITE),('Coordinate gray',MUTED)])
    page = '''<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>GeoSnap — Brand library</title><link rel="stylesheet" href="tokens.css"><style>
*{box-sizing:border-box}body{margin:0;background:#eef2f7;color:#0B0F1A;font-family:Manrope,Arial,sans-serif}a{color:inherit;text-underline-offset:4px}a:focus-visible{outline:3px solid #588CFF;outline-offset:4px}nav{padding:22px 5%;display:flex;gap:24px;flex-wrap:wrap;border-bottom:1px solid #ced7e5}nav strong{margin-right:auto;font-family:Sora}main{max-width:1440px;padding:0 5% 80px;margin:auto}.hero{display:grid;grid-template-columns:1fr 260px;align-items:center;gap:32px;padding:80px 0}.hero img{width:240px;background:#0B0F1A;padding:32px;border-radius:48px}.eyebrow,code,header span{font:12px 'Space Mono',monospace;letter-spacing:1px}.hero h1{font:600 clamp(38px,5vw,72px)/1.13 Sora;margin:20px 0;letter-spacing:-3px}.hero p{max-width:570px;line-height:1.7;font-size:18px}section{padding:36px 0;border-top:1px solid #ced7e5}header{display:flex;align-items:center;justify-content:space-between}h2{font:600 28px Sora;margin:0 0 24px}h3{font-size:14px;text-transform:capitalize;margin:14px 0 8px}article p{font-size:12px;color:#4b5870;margin:0}.grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:28px 20px}.art{height:210px;display:flex;align-items:center;justify-content:center;background:#0B0F1A;overflow:hidden;border-radius:12px}.art.paper{background:white}.art img{max-width:90%;max-height:85%;object-fit:contain}.icons{grid-template-columns:repeat(6,minmax(0,1fr))}.icons .art{height:110px}.icons img{width:34px;height:34px}.social .art{height:300px}.palette{display:grid;grid-template-columns:repeat(5,1fr);gap:12px}.palette i{height:90px;display:block;border:1px solid #ced7e5;border-radius:8px;margin-bottom:12px}.palette strong,.palette code{display:block;font-size:12px;margin-bottom:6px}.type{display:grid;grid-template-columns:1fr 1fr;gap:24px}.type div{padding:24px;background:white;border-radius:12px}.type p{line-height:1.7}.type .sample{font:600 40px Sora;margin:8px 0}.type .mono{font:16px 'Space Mono',monospace}.notes{font-size:14px;line-height:1.8;max-width:850px}footer{font-size:12px;color:#4b5870;margin-top:36px}@media(max-width:760px){.hero{grid-template-columns:1fr;padding:48px 0}.hero img{width:160px;grid-row:1}.hero h1{letter-spacing:-1.5px}.grid{grid-template-columns:repeat(2,minmax(0,1fr))}.icons{grid-template-columns:repeat(3,minmax(0,1fr))}.type{grid-template-columns:1fr}.palette{grid-template-columns:repeat(3,1fr)}.art{height:160px}nav{gap:16px}}
</style><nav><strong>GeoSnap / Brand library</strong><a href="#logos">Identity</a><a href="#icons">Icons</a><a href="#foundations">Foundations</a><a href="README.md">Usage guide</a></nav><main><div class="hero"><div><div class="eyebrow">FIELD CAPTURE / IDENTITY SYSTEM V1</div><h1>Every moment.<br>A place.</h1><p>A camera-first identity built around the meeting of a viewfinder and a map pin. Made for the moments you want to remember — and the places that made them.</p><a href="geosnap-brand-kit.zip" download>Download the complete kit ↗</a></div><img src="logos/symbol.svg" alt="GeoSnap viewfinder and map pin symbol"></div>'''
    page += f'<section id="foundations"><header><h2>Color & type</h2><span>THE FOUNDATIONS</span></header><div class="palette">{palette}</div><div class="type"><div><small>DISPLAY / SORA SEMIBOLD</small><p class="sample">Find your frame.</p><p>Manrope for clear, comfortable interface text. Use 16 px as the body baseline, and keep labels short.</p></div><div><small>UTILITY / SPACE MONO</small><p class="mono">28.6139 N<br>77.2090 E<br>PHOTO / 16:9 / 12 MP</p><p>Coordinates, timestamps and capture metadata. Sample coordinates shown here are decorative.</p></div></div></section>'
    page += ''.join(sections)+f'<section class="notes"><h2>Designed to travel.</h2><p>{len(records)} original SVG masters, matching PNG exports, 16 / 32 / 48 px favicons, an ICO file, licensed local fonts and shared design tokens. Wordmarks and template copy are outlined so their appearance stays consistent across design tools.</p><p>Keep one-quarter of the symbol width clear around standalone logos. Use the simplified favicon below 24 px. Mint and white work on midnight; use the ink mark on pale surfaces. Give every interactive icon a text label or accessible name.</p><p>This library is a proposed branding pack. App configuration and screens have not been changed.</p></section><footer>GeoSnap / Every moment. A place. · Original vector artwork, open-source typefaces.</footer></main></html>'
    (OUT/'index.html').write_text(page,encoding='utf-8')

if __name__ == '__main__':
    build()
