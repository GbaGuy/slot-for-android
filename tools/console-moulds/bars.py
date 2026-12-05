#!/usr/bin/env python3
"""The slot bars of the systems other apps play (DS, 3DS, N64, PSP,
Dreamcast), drawn by the PICO-8 bar's code (tools/pico8-mould/bar.py) with
each console's plastic and an opening shaped like its card, cartridge, UMD
or case. Their moulds are 312 wide, seated at 240 like the PICO-8's, so the
opening is the same 232..488.

    python3 tools/console-moulds/bars.py

writes assets/home/slot_{back,front}_{nds,n3ds,n64,umd,dc}{,_dark,_light}.png,
bitmaps.rs families 17..21.
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "pico8-mould"))
import bar  # noqa: E402

DARK = bar.THEMES["_dark"]
LIGHT_FLOOR = bar.THEMES["_light"]["floor"]

# name: (own plastic, its light version, corner radius of the opening, grip ridges)
BARS = {
    "nds": ((186, 188, 194), (236, 237, 240), 8, True),
    "n3ds": ((46, 48, 56), (226, 228, 234), 8, True),
    "n64": ((60, 60, 66), (222, 222, 224), 4, True),
    "umd": ((24, 24, 28), (232, 232, 236), 20, False),
    "dc": ((226, 226, 222), (244, 244, 240), 3, False),
    "app": ((232, 232, 236), (246, 246, 248), 22, False),
}


def theme(plastic):
    light = sum(plastic) > 400
    return dict(plastic=plastic, floor=LIGHT_FLOOR if light else (22, 22, 25),
                ink_hi=250 if light else min(255, plastic[0] + 40), ink_lo=170 if light else 20)


def rounded_hole(radius):
    def hole_path(variant, s):
        x0, x1, d, r = bar.HOLE[0] * s, bar.HOLE[1] * s, bar.DEPTH * s, radius * s
        pts = [(x0, -s), (x1, -s)]
        for corner, (cx, start) in enumerate(((x1 - r, 0.0), (x0 + r, math.pi / 2))):
            for i in range(17):
                a = start + i * (math.pi / 2) / 16
                pts.append((cx + r * math.cos(a), d - r + r * math.sin(a)))
        return pts
    return hole_path


def main():
    out = bar.ROOT / "assets" / "home"
    plain_ridges = bar.ridges
    for name, (own, light, radius, grip) in BARS.items():
        bar.hole_path = rounded_hole(radius)
        bar.ridges = plain_ridges if grip else (lambda img, t: None)
        for suffix, t in (("", theme(own)), ("_dark", DARK), ("_light", theme(light))):
            bar.THEMES[suffix] = t
            back, front = bar.build("round", suffix)
            back.save(out / f"slot_back_{name}{suffix}.png", optimize=True)
            front.save(out / f"slot_front_{name}{suffix}.png", optimize=True)
    print("wrote", ", ".join(BARS))


if __name__ == "__main__":
    main()
