#!/usr/bin/env python3
"""zfight_sheet.py OUTDIR [SHEET.jpg]: the pictures of a `tools/ctest.sh zfight` run as one contact sheet, and the flicker of each pair.

For each NAME-a.png / NAME-b.png pair (the same garden from two eyes a hair apart; ZFightRun) it takes the garden's window (the middle of
the picture, lower part), counts the pixels that differ by more than 24 summed over the channels (the flicker: z-fighting is a pattern of
depth rounding, which a still eye repeats picture for picture and a moving one does not), and lays out a crop of `a` at 3x next to the
mask of what differs (white). One row a pair, the name and the share on the left. Prints the table (also written into OUTDIR as
flicker.txt).
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

WIN = (0.10, 0.35, 0.90, 0.95)   # the window, as shares of the picture
CROP = (0.30, 0.55, 0.70, 0.95)  # the part shown at 3x


def window(im, box):
    w, h = im.size
    return im.crop((int(w * box[0]), int(h * box[1]), int(w * box[2]), int(h * box[3])))


def main():
    out = Path(sys.argv[1])
    sheet = Path(sys.argv[2]) if len(sys.argv) > 2 else out / "zfight-sheet.jpg"
    pairs = sorted(p for p in out.glob("*-a.png") if p.with_name(p.name[:-6] + "-b.png").exists())
    rows, lines = [], []
    for a in pairs:
        b = a.with_name(a.name[:-6] + "-b.png")
        ia, ib = Image.open(a).convert("RGB"), Image.open(b).convert("RGB")
        x = np.asarray(window(ia, WIN), dtype=np.int16)
        y = np.asarray(window(ib, WIN), dtype=np.int16)
        d = np.abs(x - y).sum(axis=2)
        n, tot = int((d > 24).sum()), d.size
        name = a.name[:-6]
        lines.append(f"{name:44s} flicker {n:7d} of {tot} ({100.0 * n / tot:5.2f}%)")
        ca = window(ia, CROP)
        cb = np.asarray(window(ib, CROP), dtype=np.int16)
        mask = (np.abs(np.asarray(ca, dtype=np.int16) - cb).sum(axis=2) > 24)
        mi = Image.fromarray((mask * 255).astype(np.uint8)).convert("RGB")
        scale = 3
        ca = ca.resize((ca.width * scale, ca.height * scale), Image.NEAREST)
        mi = mi.resize(ca.size, Image.NEAREST)
        row = Image.new("RGB", (ca.width * 2 + 320, ca.height), (20, 20, 24))
        row.paste(ca, (320, 0))
        row.paste(mi, (320 + ca.width, 0))
        dr = ImageDraw.Draw(row)
        dr.text((8, 8), name, fill=(255, 255, 255))
        dr.text((8, 28), f"flicker {100.0 * n / tot:.2f}% of the window", fill=(255, 220, 120))
        rows.append(row)
    if not rows:
        sys.exit("no -a/-b pairs in " + str(out))
    h = sum(r.height for r in rows)
    sh = Image.new("RGB", (rows[0].width, h))
    y0 = 0
    for r in rows:
        sh.paste(r, (0, y0))
        y0 += r.height
    sh.save(sheet, quality=88)
    (out / "flicker.txt").write_text("\n".join(lines) + "\n")
    print("\n".join(lines))
    print("sheet:", sheet)


if __name__ == "__main__":
    main()
