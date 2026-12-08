#!/usr/bin/env python3
"""The moulds of the systems other apps play, drawn from code like the
PICO-8's and the 3DS's: the DS game card, the N64 cartridge, the PSP's UMD
and the Dreamcast's jewel case. For each: the neutral front shell the
colour is blended onto, the back shell, the board with and without its
battery, and the chip.

    python3 tools/console-moulds/make.py

writes assets/home/{nds,n64,umd,dccase,app}_*. Each mould's geometry is its row
in crates/slot-ui/src/home_art.rs; change both together.
"""
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets" / "home"
FONT = ROOT / "crates" / "slot-ui" / "assets" / "label.ttf"
W, K, NEUTRAL = 312, 3, 128

# name: height, label well (x, y, w, h), window around it, footprints, title chip, mark
MOULDS = {
    # The DS card: near square, ridged grip, a notch in its top-left corner.
    "nds": dict(h=320, label=(22, 58, 268, 246), window=(16, 52, 280, 258),
                fp=[(36.0, 168.0, 104.0, 52.0), (172.0, 168.0, 104.0, 52.0)],
                title=(100.0, 96.0, 112.0, 31.0), mark="DS"),
    # The N64 cartridge: wide, its top shoulders stepped in, the label in a
    # recess across its middle.
    "n64": dict(h=232, label=(46, 46, 220, 150), window=(38, 38, 236, 166),
                fp=[(36.0, 120.0, 104.0, 52.0), (172.0, 120.0, 104.0, 52.0)],
                title=(100.0, 60.0, 112.0, 31.0), mark="NINTENDO64"),
    # The UMD: a round-bottomed shell, the label in a window over the disc.
    "umd": dict(h=322, label=(80, 34, 152, 240), window=(74, 28, 164, 252),
                fp=[(36.0, 150.0, 104.0, 52.0), (172.0, 150.0, 104.0, 52.0)],
                title=(100.0, 80.0, 112.0, 31.0), mark="UMD"),
    # The Dreamcast jewel case: the hinge down its left, the insert behind
    # the clear front.
    "dccase": dict(h=300, label=(34, 12, 266, 276), window=(28, 6, 278, 288),
                   fp=[(56.0, 130.0, 104.0, 52.0), (176.0, 130.0, 104.0, 52.0)],
                   title=(116.0, 60.0, 112.0, 31.0), mark=""),
    # An app: a rounded tile like its launcher icon, the icon in a square
    # well over most of it.
    "app": dict(h=312, label=(36, 36, 240, 240), window=(30, 30, 252, 252),
                fp=[(36.0, 130.0, 104.0, 52.0), (172.0, 130.0, 104.0, 52.0)],
                title=(100.0, 60.0, 112.0, 31.0), mark=""),
}


def outline(name, k):
    m = MOULDS[name]
    h = m["h"]
    s = k * 4
    img = Image.new("L", (W * s, h * s), 0)
    d = ImageDraw.Draw(img)
    if name == "nds":
        d.rounded_rectangle([0, 0, W * s - 1, h * s - 1], radius=16 * s, fill=255)
        d.rectangle([0, 0, 22 * s, 30 * s], fill=0)          # the corner notch
        d.rounded_rectangle([0, 30 * s, 40 * s, 60 * s], radius=6 * s, fill=255)
        d.rounded_rectangle([22 * s, 0, 60 * s, 40 * s], radius=6 * s, fill=255)
    elif name == "n64":
        d.rounded_rectangle([0, 26 * s, W * s - 1, h * s - 1], radius=12 * s, fill=255)
        d.rounded_rectangle([20 * s, 0, (W - 20) * s - 1, 60 * s], radius=12 * s, fill=255)
    elif name == "umd":
        r = W * s // 2
        d.rounded_rectangle([0, 0, W * s - 1, (h - r // s) * s], radius=14 * s, fill=255)
        d.ellipse([0, (h * s - 2 * r), W * s - 1, h * s - 1], fill=255)
    elif name == "app":
        d.rounded_rectangle([0, 0, W * s - 1, h * s - 1], radius=64 * s, fill=255)
    else:
        d.rounded_rectangle([0, 0, W * s - 1, h * s - 1], radius=6 * s, fill=255)
    return img.resize((W * k, h * k), Image.LANCZOS)


def grain(size, amount, seed):
    rnd = random.Random(seed)
    g = Image.new("L", size)
    g.putdata([128 + rnd.randint(-amount, amount) for _ in range(size[0] * size[1])])
    return g.filter(ImageFilter.GaussianBlur(0.7))


def neutral(name):
    m, k = MOULDS[name], K
    h = m["h"]
    w, hh = W * k, h * k
    mask = outline(name, k)
    body = Image.new("L", (w, hh))
    bd = ImageDraw.Draw(body)
    for y in range(hh):
        bd.line([(0, y), (w, y)], fill=int(NEUTRAL + 12 - 22 * y / hh))
    body = ImageChops.add(body, grain((w, hh), 4, len(name)), 1.0, -128)
    d = ImageDraw.Draw(body)
    edge = ImageChops.subtract(mask, mask.filter(ImageFilter.MinFilter(2 * k + 1)))
    lit = Image.linear_gradient("L").rotate(180).resize((w, hh))
    body.paste(172, (0, 0), ImageChops.multiply(edge, lit))
    body.paste(84, (0, 0), ImageChops.multiply(edge, lit.rotate(180)))
    x, y, ww, wh = m["window"]
    if name == "nds":
        for i in range(5):
            yy = (12 + i * 6) * k
            d.line([(110 * k, yy), ((W - 22) * k, yy)], fill=96, width=2 * k)
            d.line([(110 * k, yy + 2 * k), ((W - 22) * k, yy + 2 * k)], fill=150, width=k)
    elif name == "n64":
        for xx in list(range(10, 34, 6)) + list(range(W - 32, W - 8, 6)):
            d.line([(xx * k, 90 * k), (xx * k, (h - 30) * k)], fill=96, width=2 * k)
    elif name == "umd":
        # the disc behind its window, seen around the label
        cx, cy, r = W / 2, y + wh / 2, wh / 2 + 4
        d.ellipse([(cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k], fill=150, outline=96, width=2 * k)
        d.ellipse([(cx - 18) * k, (h - 34) * k, (cx + 18) * k, (h - 10) * k], fill=90)
    elif name == "app":
        pass
    else:
        # the hinge: a strip down the left, knuckles at top and bottom
        d.rectangle([0, 0, 24 * k, hh], fill=112)
        for yy in (20, h - 40):
            d.rounded_rectangle([4 * k, yy * k, 20 * k, (yy + 20) * k], radius=3 * k, fill=150)
    radius = {"dccase": 6, "app": 40}.get(name, 8)
    d.rounded_rectangle([x * k, y * k, (x + ww) * k, (y + wh) * k], radius=radius * k, fill=104)
    d.rounded_rectangle([x * k, y * k, (x + ww) * k, (y + wh) * k], radius=radius * k, outline=84, width=2 * k)
    lx, ly, lw, lh = m["label"]
    if name == "app":
        d.rounded_rectangle([lx * k, ly * k, (lx + lw) * k - 1, (ly + lh) * k - 1], radius=36 * k, fill=NEUTRAL)
    else:
        d.rectangle([lx * k, ly * k, (lx + lw) * k - 1, (ly + lh) * k - 1], fill=NEUTRAL)
    if m["mark"]:
        f = ImageFont.truetype(str(FONT), (20 if len(m["mark"]) < 4 else 13) * k)
        if name == "nds":
            pos = (66 * k, 24 * k)
        elif name == "n64":
            pos = (W / 2 * k, (h - 16) * k)
        else:
            pos = (W / 2 * k, 18 * k)
        anchor = "lm" if name == "nds" else "mm"
        d.text((pos[0], pos[1] + k), m["mark"], font=f, fill=156, anchor=anchor)
        d.text(pos, m["mark"], font=f, fill=100, anchor=anchor)
    Image.merge("RGBA", [body, body, body, mask]).save(OUT / f"{name}_neutral.png", optimize=True)


def board(name, battery):
    m, k = MOULDS[name], K
    h = m["h"]
    img = Image.new("RGBA", (W * k, h * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    green, dark, trace = (40, 120, 70), (24, 84, 48), (62, 150, 92)
    gold, silk = (226, 174, 40), (236, 238, 230)
    d.rounded_rectangle([12 * k, 30 * k, (W - 12) * k, (h - 8) * k], radius=8 * k,
                        fill=green, outline=dark, width=2 * k)
    rnd = random.Random(len(name) * 7)
    n = 17
    for i in range(n):
        x = (40 + i * 13.8) * k
        d.line([(x, (h - 70 + rnd.randint(0, 20)) * k), (x, (h - 36) * k)], fill=trace, width=k + 1)
        d.rounded_rectangle([x - 4 * k, (h - 34) * k, x + 4 * k, (h - 12) * k], radius=k, fill=gold)
    for fx, fy, fw, fh in m["fp"]:
        for i in range(14):
            px = (fx + 6 + i * (fw - 12) / 13) * k
            for py in (fy - 6, fy + fh + 1):
                d.rectangle([px - 2 * k, py * k, px + 2 * k, (py + 5) * k], fill=silk)
        d.rectangle([fx * k, fy * k, (fx + fw) * k, (fy + fh) * k], outline=silk, width=k)
    tx, ty, tw, th = m["title"]
    for i in range(8):
        px = (tx + 8 + i * (tw - 16) / 7) * k
        for py in (ty - 5, ty + th + 1):
            d.rectangle([px - 2 * k, py * k, px + 2 * k, (py + 4) * k], fill=silk)
    f = ImageFont.truetype(str(FONT), 9 * k)
    d.text((24 * k, 40 * k), name.upper() + "-SLOT", font=f, fill=silk)
    bx, by = W - 50, 60
    if battery:
        d.ellipse([(bx - 18) * k, (by - 18) * k, (bx + 18) * k, (by + 18) * k],
                  fill=(186, 188, 192), outline=(120, 122, 126), width=2 * k)
    else:
        for dx in (-12, 12):
            d.rectangle([(bx + dx - 4) * k, (by - 6) * k, (bx + dx + 4) * k, (by + 6) * k], fill=silk)
    img.save(OUT / (f"{name}_board_battery.png" if battery else f"{name}_board.png"), optimize=True)


def shell_svg(name):
    h = MOULDS[name]["h"]
    mask = outline(name, 1).point(lambda v: 255 if v > 127 else 0)
    # The back shell as the outline's pixels in magenta (as an image in the
    # SVG), its floor inset 8 in purple.
    inner = mask.filter(ImageFilter.MinFilter(17))
    import base64, io
    def data(img, rgb):
        rgba = Image.new("RGBA", img.size, rgb + (0,))
        rgba.putalpha(img)
        buf = io.BytesIO()
        rgba.save(buf, "PNG")
        return base64.b64encode(buf.getvalue()).decode()
    svg = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 {W} {h}" width="{W}" height="{h}">
  <image width="{W}" height="{h}" xlink:href="data:image/png;base64,{data(mask, (255, 0, 255))}"/>
  <image width="{W}" height="{h}" xlink:href="data:image/png;base64,{data(inner, (128, 0, 128))}"/>
</svg>
'''
    (OUT / f"{name}_shell.svg").write_text(svg)


if __name__ == "__main__":
    for name in MOULDS:
        neutral(name)
        board(name, False)
        board(name, True)
        shell_svg(name)
        (OUT / f"{name}_chip.svg").write_text((OUT / "md_chip.svg").read_text())
    print("wrote", ", ".join(sorted(p.name for n in MOULDS for p in OUT.glob(f"{n}_*"))))
