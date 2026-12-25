"""Erzeugt docs/teilen.png: Kopfbild mit QR-Code zum neuesten Release (für README und zum Teilen).
Aufruf: python3 tools/teilen-png.py   (braucht Pillow und qrcode)"""
import qrcode
from PIL import Image, ImageDraw, ImageFont

URL = "https://github.com/AndreIBUS/bauchgefuehl/releases/latest"
W, H = 1200, 480
BG, FG, SUB, ACC = (62, 31, 54), (251, 238, 228), (231, 207, 195), (240, 138, 60)
F = "/usr/share/fonts/truetype/dejavu/DejaVuSans"

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
icon = Image.open("docs/icon.png").convert("RGBA")
# nur das orange Gefäß mit Herz ausschneiden (ohne Beschriftung darunter)
px = icon.load()
pts = [(x, y) for y in range(icon.height) for x in range(icon.width) if px[x, y][3] > 0 and px[x, y][0] > 200 and 90 < px[x, y][1] < 190 and px[x, y][2] < 110]
icon = icon.crop((min(p[0] for p in pts), min(p[1] for p in pts), max(p[0] for p in pts) + 1, max(p[1] for p in pts) + 1))
icon = icon.resize((round(icon.width * 170 / icon.height), 170), Image.LANCZOS)
img.paste(icon, (60, 60), icon)
big, mid, small = ImageFont.truetype(F + "-Bold.ttf", 64), ImageFont.truetype(F + ".ttf", 30), ImageFont.truetype(F + ".ttf", 24)
x = 60 + icon.width + 36
d.text((x, 80), "Bauchgefühl", font=big, fill=FG)
d.text((x, 165), "Verdauungstagebuch für Android", font=mid, fill=SUB)
lines = ["Mahlzeiten, Stuhlgang, Befinden und FODMAP", "Auswertung möglicher Auslöser", "Arztbericht als PDF · kostenlos, Daten bleiben am Handy"]
for i, t in enumerate(lines):
    d.ellipse((64, 288 + i * 46, 78, 302 + i * 46), fill=ACC)
    d.text((94, 278 + i * 46), t, font=small, fill=FG)

qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=10, border=2)
qr.add_data(URL); qr.make(fit=True)
q = qr.make_image(fill_color="black", back_color="white").convert("RGB")
size = 300
q = q.resize((size, size), Image.NEAREST)
qx, qy = W - size - 70, 50
d.rounded_rectangle((qx - 14, qy - 14, qx + size + 14, qy + size + 14), 22, fill=(255, 255, 255))
img.paste(q, (qx, qy))
cap = "Scannen und App laden"
tw = d.textlength(cap, font=small)
d.text((qx + (size - tw) / 2, qy + size + 30), cap, font=small, fill=FG)
img.save("docs/teilen.png", optimize=True)
print("docs/teilen.png geschrieben")
