import sys, os
from PIL import Image, ImageDraw, ImageOps, ImageFilter
src, repo, out = sys.argv[1], sys.argv[2], sys.argv[3]
im = ImageOps.exif_transpose(Image.open(src)).convert("L")
# white art on black: brightness becomes the shape (clean up the near-black and near-white)
alpha = im.point(lambda v: 0 if v < 40 else 255 if v > 215 else int((v - 40) * 255 / 175))
bbox = alpha.point(lambda v: 255 if v > 60 else 0).getbbox()
alpha = alpha.crop(bbox)
w, h = alpha.size; s = max(w, h)
sq = Image.new("L", (s, s), 0); sq.paste(alpha, ((s - w) // 2, (s - h) // 2))
def mark(size, fill, color=(255, 255, 255)):
    """The emblem, `fill` = share of the canvas it takes, on a transparent canvas."""
    c = Image.new("RGBA", (size, size), color + (0,))
    k = int(size * fill); m = sq.resize((k, k), Image.LANCZOS)
    layer = Image.new("RGBA", (k, k), color + (255,)); layer.putalpha(m)
    c.alpha_composite(layer, ((size - k) // 2, (size - k) // 2)); return c
BG = (16, 17, 19)
def tile(size, fill=.80, radius=.22):
    t = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(t).rounded_rectangle([size * .02, size * .02, size * .98, size * .98], radius=size * radius, fill=BG + (255,), outline=(44, 48, 58, 255), width=max(1, int(size * .008)))
    t.alpha_composite(mark(size, fill)); return t
res = repo + "/app/src/main/res"
def save(im, p): os.makedirs(os.path.dirname(p), exist_ok=True); im.save(p)
for dpi, s in (("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)):
    save(mark(s, .60), f"{res}/mipmap-{dpi}/ic_launcher_foreground.png")      # inside the round safe zone
    save(mark(s, .60), f"{res}/mipmap-{dpi}/ic_launcher_monochrome.png")
for dpi, s in (("mdpi", 24), ("hdpi", 36), ("xhdpi", 48), ("xxhdpi", 72), ("xxxhdpi", 96)):
    save(mark(s, .98), f"{res}/drawable-{dpi}/ic_notif.png")
save(mark(192, .98), f"{res}/drawable-nodpi/mark.png")
save(mark(192, .98), repo + "/desktop/src/main/resources/img/mark.png")
big = tile(256); save(big, repo + "/desktop/src/main/resources/img/icon.png")
big.save(repo + "/desktop/icon/swallow.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
# preview: round launcher (as most Android phones show it), Windows tile, small sizes
sheet = Image.new("RGB", (900, 330), (28, 30, 34)); d = ImageDraw.Draw(sheet)
fg = mark(432, .60); rnd = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
disk = Image.new("L", (432, 432), 0); ImageDraw.Draw(disk).ellipse([432 * .167, 432 * .167, 432 * .833, 432 * .833], fill=255)
base = Image.new("RGBA", (432, 432), BG + (255,)); base.alpha_composite(fg); rnd.paste(base, (0, 0), disk)
rnd = rnd.crop((72, 72, 360, 360)).resize((240, 240), Image.LANCZOS); sheet.paste(rnd, (30, 45), rnd)
t = tile(240); sheet.paste(t, (300, 45), t)
x = 580
for s in (96, 56, 36):
    r = rnd.resize((s, s), Image.LANCZOS); sheet.paste(r, (x, 165 - s // 2), r); x += s + 24
n = mark(48, .98); sheet.paste((255, 255, 255), (800, 141), n.split()[3])
sheet.save(out)
