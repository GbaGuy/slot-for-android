#!/usr/bin/env python3
"""The Nintendo 3DS game card mould, drawn from code like the PICO-8's: the
neutral front shell the colour is blended onto, the back shell, the board
with and without its battery, and the chip.

    python3 tools/n3ds-mould/make.py

writes assets/home/n3ds_*. The geometry is the mould's row in
crates/slot-ui/src/home_art.rs; change both together.

A 3DS card is a near-square grey card: a ridged grip along its top, the
label over most of its face, and a small tab on its right edge (the one
that keeps it out of a DS).
"""
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets" / "home"
FONT = ROOT / "crates" / "slot-ui" / "assets" / "label.ttf"

W, H = 312, 330          # logical size (HOME_CART_W, the mould's h)
K = 3                    # FRONT_K and BOARD_K
R = 18                   # corner radius
BODY_W = W - 14          # the card; the tab sticks out past it
TAB = (BODY_W - 2, 58, 14, 40)      # x, y, w, h of the right-edge tab
LABEL = (20, 56, 258, 258)          # the label well
WINDOW = (14, 50, 270, 270)         # the recess around it
FOOTPRINTS = [(36.0, 170.0, 104.0, 52.0), (158.0, 170.0, 104.0, 52.0)]
TITLE = (93.0, 96.0, 112.0, 31.0)
NEUTRAL = 128


def outline(k):
    """The card's silhouette at scale k, antialiased."""
    big = 4
    s = k * big
    m = Image.new("L", (W * s, H * s), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, BODY_W * s - 1, H * s - 1], radius=R * s, fill=255)
    tx, ty, tw, th = TAB
    d.rounded_rectangle([tx * s, ty * s, (tx + tw) * s - 1, (ty + th) * s - 1], radius=4 * s, fill=255)
    return m.resize((W * k, H * k), Image.LANCZOS)


def grain(size, amount, seed):
    rnd = random.Random(seed)
    g = Image.new("L", size)
    g.putdata([128 + rnd.randint(-amount, amount) for _ in range(size[0] * size[1])])
    return g.filter(ImageFilter.GaussianBlur(0.7))


def neutral():
    k = K
    w, h = W * k, H * k
    mask = outline(k)
    body = Image.new("L", (w, h))
    bd = ImageDraw.Draw(body)
    for y in range(h):
        bd.line([(0, y), (w, y)], fill=int(NEUTRAL + 12 - 20 * y / h))
    body = ImageChops.add(body, grain((w, h), 4, 11), 1.0, -128)
    d = ImageDraw.Draw(body)
    edge = ImageChops.subtract(mask, mask.filter(ImageFilter.MinFilter(2 * k + 1)))
    lit = Image.linear_gradient("L").rotate(180).resize((w, h))
    body.paste(172, (0, 0), ImageChops.multiply(edge, lit))
    body.paste(84, (0, 0), ImageChops.multiply(edge, lit.rotate(180)))
    # The grip: fine ridges across the top band, "3DS" moulded at its left.
    for i in range(6):
        y = (10 + i * 5.5) * k
        d.line([(92 * k, y), ((BODY_W - 20) * k, y)], fill=96, width=2 * k)
        d.line([(92 * k, y + 2 * k), ((BODY_W - 20) * k, y + 2 * k)], fill=150, width=k)
    f = ImageFont.truetype(str(FONT), 22 * k)
    d.text((22 * k, 25 * k + k), "3DS", font=f, fill=156, anchor="lm")
    d.text((22 * k, 25 * k), "3DS", font=f, fill=100, anchor="lm")
    # The shallow recess the label sits in.
    x, y, ww, wh = WINDOW
    d.rounded_rectangle([x * k, y * k, (x + ww) * k, (y + wh) * k], radius=8 * k, fill=104)
    d.rounded_rectangle([x * k, y * k, (x + ww) * k, (y + wh) * k], radius=8 * k,
                        outline=84, width=2 * k)
    d.line([((x + 8) * k, (y + wh) * k), ((x + ww - 8) * k, (y + wh) * k)], fill=156, width=k)
    lx, ly, lw, lh = LABEL
    d.rectangle([lx * k, ly * k, (lx + lw) * k - 1, (ly + lh) * k - 1], fill=NEUTRAL)
    rgba = Image.merge("RGBA", [body, body, body, mask])
    rgba.save(OUT / "n3ds_neutral.png", optimize=True)


def board(battery):
    k = K
    w, h = W * k, H * k
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    green, dark, trace = (40, 120, 70), (24, 84, 48), (62, 150, 92)
    gold, silk = (226, 174, 40), (236, 238, 230)
    d.rounded_rectangle([12 * k, 44 * k, (BODY_W - 12) * k, (H - 8) * k], radius=8 * k,
                        fill=green, outline=dark, width=2 * k)
    rnd = random.Random(5)
    for i in range(17):
        x = (42 + i * 13.2) * k
        top = (232 + rnd.randint(0, 30)) * k
        d.line([(x, top), (x, 290 * k)], fill=trace, width=k + 1)
    for _ in range(30):
        vx, vy = rnd.randint(28, 270) * k, rnd.randint(60, 280) * k
        d.ellipse([vx - 2 * k, vy - 2 * k, vx + 2 * k, vy + 2 * k], fill=dark)
    # The card's 17 contacts along its edge.
    for i in range(17):
        x = (42 + i * 13.2) * k
        d.rounded_rectangle([x - 4 * k, 292 * k, x + 4 * k, 318 * k], radius=k, fill=gold)
    for fx, fy, fw, fh in FOOTPRINTS:
        for i in range(14):
            px = (fx + 6 + i * (fw - 12) / 13) * k
            for py in (fy - 6, fy + fh + 1):
                d.rectangle([px - 2 * k, py * k, px + 2 * k, (py + 5) * k], fill=silk)
        d.rectangle([fx * k, fy * k, (fx + fw) * k, (fy + fh) * k], outline=silk, width=k)
    tx, ty, tw, th = TITLE
    for i in range(8):
        px = (tx + 8 + i * (tw - 16) / 7) * k
        for py in (ty - 5, ty + th + 1):
            d.rectangle([px - 2 * k, py * k, px + 2 * k, (py + 4) * k], fill=silk)
    f = ImageFont.truetype(str(FONT), 9 * k)
    d.text((24 * k, 60 * k), "CTR-SLOT", font=f, fill=silk)
    d.text((24 * k, 72 * k), "REV 1", font=f, fill=silk)
    bx, by = 250, 120
    if battery:
        br = 20
        d.ellipse([(bx - br) * k, (by - br) * k, (bx + br) * k, (by + br) * k],
                  fill=(186, 188, 192), outline=(120, 122, 126), width=2 * k)
        d.text((bx * k, by * k), "+", font=f, fill=(90, 90, 96), anchor="mm")
    else:
        for dx in (-12, 12):
            d.rectangle([(bx + dx - 4) * k, (by - 6) * k, (bx + dx + 4) * k, (by + 6) * k], fill=silk)
    img.save(OUT / ("n3ds_board_battery.png" if battery else "n3ds_board.png"), optimize=True)


def shell_svg():
    """The back shell: plastic, a floor inset 8 and the wall's shade."""
    def card(i):
        r = max(R - i / 2, 4)
        return (f'<rect x="{i}" y="{i}" width="{BODY_W - 2 * i}" height="{H - 2 * i}" '
                f'rx="{r}" ry="{r}"')
    tx, ty, tw, th = TAB
    svg = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">
  <defs><linearGradient id="wallShade" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity=".6"/><stop offset=".06" stop-color="#000" stop-opacity="0"/></linearGradient></defs>
  {card(0)} fill="#ff00ff"/>
  <rect x="{tx}" y="{ty}" width="{tw}" height="{th}" rx="4" ry="4" fill="#ff00ff"/>
  {card(8)} fill="#800080"/>
  {card(8)} fill="url(#wallShade)"/>
</svg>
'''
    (OUT / "n3ds_shell.svg").write_text(svg)


def chip_svg():
    (OUT / "n3ds_chip.svg").write_text((OUT / "md_chip.svg").read_text())


if __name__ == "__main__":
    neutral()
    board(False)
    board(True)
    shell_svg()
    chip_svg()
    print("wrote", ", ".join(sorted(p.name for p in OUT.glob("n3ds_*"))))
