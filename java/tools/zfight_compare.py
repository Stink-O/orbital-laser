#!/usr/bin/env python3
"""zfight_compare.py BEFORE_DIR AFTER_DIR OUT.jpg [NAME-PREFIX...]: two `tools/ctest.sh zfight` runs side by side, pair by pair.

For each pair NAME-a.png / NAME-b.png both runs have (the same garden from two eyes a hair apart: ZFightRun), one row: a crop of the
first picture at 3x from the BEFORE run and from the AFTER run, then the mask of the pixels that differ between the pair's two pictures in
each (white; the share of the window under it). A pair that z-fights has blotches as big as the plants' texels flipping between its two
pictures; one that does not has the thin lines of edges a sub-pixel move shifts. Names starting with a PREFIX only, if any are given.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

WIN = (0.10, 0.35, 0.90, 0.95)
CROP = (0.30, 0.55, 0.70, 0.95)


def box(im, b):
    w, h = im.size
    return im.crop((int(w * b[0]), int(h * b[1]), int(w * b[2]), int(h * b[3])))


def pair(d, name):
    a = Image.open(d / (name + "-a.png")).convert("RGB")
    b = Image.open(d / (name + "-b.png")).convert("RGB")
    win = np.abs(np.asarray(box(a, WIN), dtype=np.int16) - np.asarray(box(b, WIN), dtype=np.int16)).sum(axis=2) > 24
    ca = box(a, CROP)
    mask = np.abs(np.asarray(ca, dtype=np.int16) - np.asarray(box(b, CROP), dtype=np.int16)).sum(axis=2) > 24
    return ca, Image.fromarray((mask * 255).astype(np.uint8)).convert("RGB"), 100.0 * win.mean()


def main():
    before, after, out = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
    prefixes = sys.argv[4:]
    names = sorted({p.name[:-6] for p in before.glob("*-a.png")} & {p.name[:-6] for p in after.glob("*-a.png")})
    names = [n for n in names if (before / (n + "-b.png")).exists() and (after / (n + "-b.png")).exists() and (not prefixes or n.startswith(tuple(prefixes)))]
    rows = []
    for n in names:
        tiles = []
        shares = []
        for d in (before, after):
            ca, mi, share = pair(d, n)
            tiles.append((ca, mi))
            shares.append(share)
        s = 2
        w, h = tiles[0][0].width * s, tiles[0][0].height * s
        row = Image.new("RGB", (w * 4, h + 14), (16, 16, 20))
        row.paste(tiles[0][0].resize((w, h), Image.NEAREST), (0, 14))
        row.paste(tiles[1][0].resize((w, h), Image.NEAREST), (w, 14))
        row.paste(tiles[0][1].resize((w, h), Image.NEAREST), (2 * w, 14))
        row.paste(tiles[1][1].resize((w, h), Image.NEAREST), (3 * w, 14))
        d = ImageDraw.Draw(row)
        d.text((4, 1), f"{n}: before {shares[0]:.1f}% | after {shares[1]:.1f}%   (pictures: before, after; masks of what differs between the pair: before, after)", fill=(255, 230, 120))
        rows.append(row)
    if not rows:
        sys.exit("no pair in both runs")
    sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height
    sheet.save(out, quality=88)
    print(len(rows), "pairs ->", out)


if __name__ == "__main__":
    main()
