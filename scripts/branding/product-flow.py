"""Create a portable image of the GeoSnap product flow."""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parents[2]
fonts = root / 'assets' / 'brand' / 'fonts'
image = Image.new('RGB', (920, 900), '#F8F7F2')
draw = ImageDraw.Draw(image)
title = ImageFont.truetype(str(fonts / 'Sora-600.ttf'), 46)
heading = ImageFont.truetype(str(fonts / 'Sora-600.ttf'), 27)
body = ImageFont.truetype(str(fonts / 'Manrope-400.ttf'), 23)
label = ImageFont.truetype(str(fonts / 'SpaceMono-Regular.ttf'), 17)
ink, muted, blue = '#202824', '#52605B', '#2448D9'

draw.text((54, 38), 'GEOSNAP / PRODUCT FLOW', font=label, fill=blue)
draw.text((51, 68), 'From capture to export', font=title, fill=ink)

def card(box, name, lines, fill='#FFFFFF'):
    x, y, _, _ = box
    draw.rounded_rectangle(box, radius=20, fill=fill, outline='#CBCDDC', width=2)
    draw.text((x + 25, y + 16), name, font=heading, fill=ink)
    draw.multiline_text((x + 25, y + 56), '\n'.join(lines), font=body, fill=muted, spacing=4)

def arrow(x, top, bottom):
    draw.line((x, top, x, bottom - 9), fill=blue, width=3)
    draw.polygon([(x - 6, bottom - 10), (x + 6, bottom - 10), (x, bottom)], fill=blue)

card((151, 154, 769, 275), 'Capture', ['Save the photo, timestamp, and available GPS fix.'])
arrow(460, 275, 310)
card((151, 310, 769, 432), 'Review the place', ['Confirm or edit the suggested name.', 'Show uncertainty when GPS is imprecise.'])
arrow(460, 432, 467)
card((151, 467, 769, 590), 'Organize', ['Keep the original locally.', 'Optionally file it in a trip or project.'])
draw.line((460, 590, 460, 620), fill=blue, width=3)
draw.line((242, 620, 678, 620), fill=blue, width=3)
arrow(242, 620, 655)
arrow(678, 620, 655)
card((49, 655, 435, 824), 'Share a photo strip', ['Choose a postcard or strip.', 'Edit the crop, captions,', 'and visible location.'], '#FFF8DC')
card((485, 655, 871, 824), 'Export a work record', ['Choose a field record.', 'Include originals and the', 'metadata you approve.'])
draw.text((53, 853), 'The same capture can be used for both exports.', font=body, fill=muted)
image.save(root / 'assets' / 'brand-v2' / 'product-flow.png', optimize=True)
