"""Generate AutoLedger vector masters and matching launcher raster assets (Pillow)."""
from pathlib import Path
from PIL import Image, ImageDraw
import re

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
BRAND = ROOT / "docs/brand"
BRAND.mkdir(parents=True, exist_ok=True)
BLUE = "#4055B5"
MINT = "#8CE8C6"
CARD = "M37,39L65,31Q70,29 72,35L76,49L36,58L32,46Q30,41 37,39Z"
WALLET = "M37,43H71Q79,43 79,51V68Q79,76 71,76H37Q29,76 29,68V51Q29,43 37,43Z"
FLAP = "M68,53H80V66H68Q62,66 62,60V59Q62,53 68,53Z"
DOT = "M73,59.5Q73,62 70.5,62Q68,62 68,59.5Q68,57 70.5,57Q73,57 73,59.5Z"
PATHS = [(CARD, MINT), (WALLET, "#F5F3FF"), (FLAP, BLUE), (DOT, MINT)]

def vector(monochrome=False):
    if monochrome:
        # A transparent slot preserves the wallet clasp in themed icons.
        # Use union-friendly silhouettes: card is a separate exposed top piece.
        top = "M37,39L65,31Q70,29 72,35L73,40H37Z"
        slot = "M68,53H79V66H68Q62,66 62,60V59Q62,53 68,53Z"
        body = f'    <path android:fillColor="#FFFFFF" android:pathData="{top}" />\n    <path android:fillColor="#FFFFFF" android:fillType="evenOdd" android:pathData="{WALLET}{slot}" />\n    <path android:fillColor="#FFFFFF" android:pathData="{DOT}" />'
    else:
        body = "\n".join(f'    <path android:fillColor="{color}" android:pathData="{path}" />' for path, color in PATHS)
    return f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n{body}\n</vector>\n'

(RES / "drawable/ic_launcher_foreground.xml").write_text(vector(), encoding="utf-8")
(RES / "drawable/ic_launcher_monochrome.xml").write_text(vector(True), encoding="utf-8")
(RES / "drawable/ic_launcher_background.xml").write_text(f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n    <path android:fillColor="{BLUE}" android:pathData="M0,0H108V108H0Z" />\n</vector>\n', encoding="utf-8")
for filename in ("ic_launcher.xml", "ic_launcher_round.xml"):
    (RES / "mipmap-anydpi" / filename).write_text('''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
''', encoding="utf-8")

def svg(background=True):
    backdrop = f'<rect width="108" height="108" rx="24" fill="{BLUE}"/>' if background else ""
    paths = "\n".join(f'<path d="{path}" fill="{color}"/>' for path,color in PATHS)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">\n<title>AutoLedger — personal finance wallet</title>\n{backdrop}\n{paths}\n</svg>\n'
(BRAND / "autoledger-icon.svg").write_text(svg(), encoding="utf-8")
(BRAND / "autoledger-mark.svg").write_text(svg(False), encoding="utf-8")

def raster(size, circular=False, transparent=False):
    scale = 12
    canvas = Image.new("RGBA", (108*scale, 108*scale))
    draw = ImageDraw.Draw(canvas)
    def box(values): return tuple(round(v*scale) for v in values)
    def fill_path(path, color):
        tokens = iter(re.findall(r'[MLHVQZ]|-?\d+(?:\.\d+)?', path))
        points = []
        x = y = 0
        for command in tokens:
            if command in ('M','L'):
                x,y = float(next(tokens)),float(next(tokens))
                points.append((x,y))
            elif command == 'H':
                x = float(next(tokens)); points.append((x,y))
            elif command == 'V':
                y = float(next(tokens)); points.append((x,y))
            elif command == 'Q':
                cx,cy,ex,ey = [float(next(tokens)) for _ in range(4)]
                for step in range(1,33):
                    t = step/32
                    points.append(((1-t)**2*x+2*(1-t)*t*cx+t*t*ex,(1-t)**2*y+2*(1-t)*t*cy+t*t*ey))
                x,y = ex,ey
        draw.polygon([(round(x*scale),round(y*scale)) for x,y in points],fill=color)
    if not transparent:
        if circular: draw.ellipse(box((0,0,108,108)),fill=BLUE)
        else: draw.rounded_rectangle(box((0,0,108,108)), radius=24*scale,fill=BLUE)
    for path,color in PATHS:
        fill_path(path,color)
    return canvas.resize((size,size),Image.Resampling.LANCZOS)

for density,size in (("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)):
    raster(size).save(RES / f"mipmap-{density}/ic_launcher_install.png")
    for circular,name in ((False,"ic_launcher"),(True,"ic_launcher_round")):
        raster(size,circular).save(RES / f"mipmap-{density}/{name}.webp",lossless=True)
raster(1024).save(BRAND / "autoledger-icon-1024.png")
raster(1024,transparent=True).save(BRAND / "autoledger-mark-1024.png")
raster(512).save(BRAND / "preview.png")
print("Generated vector masters, PNG exports and 10 launcher icons.")
