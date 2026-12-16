#!/usr/bin/env python3
"""A picture of a laser's measured land, top down (+y, towards the player, down the picture): each column's class, the
measured footprint's shapes over it, the target's cross and the player's spot.

    maps.py MAPS_DIR FOOTPRINTS OUT_DIR [LASER...]     (MAPS_DIR: measure.py --maps)
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

COL = np.array([[34, 36, 40], [176, 140, 70], [70, 150, 80], [190, 80, 190], [70, 130, 240]], np.uint8)
NAMES = ["untouched", "changed surface", "flattened", "raised", "crater"]


def read_fp(path):
    out, key, cur = {}, None, None
    for line in open(path, encoding="utf-8"):
        w = line.split()
        if not w or w[0].startswith("#"):
            continue
        if w[0] == "laser":
            key = w[1]
            cur = out[key] = {"fills": [], "loops": [], "lines": [], "pieces": [], "rings": []}
        elif w[0] in ("flattens", "reach", "you", "ext"):
            cur[w[0]] = float(w[1])
        elif w[0] == "shaft":
            cur["shaft"] = w[1] == "1"
        elif w[0] == "rim":
            cur["rim"] = [float(v) for v in w[1:]]
        elif w[0] == "fill":
            v = [float(x) for x in w[1:]]
            cur["fills"].append(list(zip(v[::2], v[1::2])))
        elif w[0] == "piece":
            v = [float(x) for x in w[1:]]
            cur["pieces"].append(list(zip(v[::2], v[1::2])))
        elif w[0] == "loop":
            v = [float(x) for x in w[1:]]
            cur["loops"].append(list(zip(v[::2], v[1::2])))
        elif w[0] == "line":
            v = [float(x) for x in w[2:]]
            cur["lines"].append((list(zip(v[::2], v[1::2])), w[1] == "1"))
        elif w[0] == "ring":
            cur["rings"].append((float(w[1]), float(w[2]), float(w[3])))
    return out


def draw(cls, x0, y0, fp, path, scale=None, title=""):
    d, w = cls.shape
    if scale is None:
        scale = max(1, min(4, 900 // max(w, d)))
    img = Image.fromarray(COL[cls]).resize((w * scale, d * scale), Image.NEAREST).convert("RGB")
    g = ImageDraw.Draw(img)

    def P(x, y):
        return ((x - x0 + 0.5) * scale, (y - y0 + 0.5) * scale)

    if fp:
        rim = fp.get("rim", [])
        if rim and max(rim) > 0:
            pts = [P(r * math.cos(k * 2 * math.pi / len(rim)), r * math.sin(k * 2 * math.pi / len(rim))) for k, r in enumerate(rim)]
            g.line(pts + [pts[0]], fill=(255, 255, 255), width=2)
        for f in fp["fills"]:
            pts = [P(*p) for p in f]
            g.line(pts + [pts[0]], fill=(255, 230, 80), width=2)
        for f in fp["pieces"]:
            pts = [P(*p) for p in f]
            g.line(pts + [pts[0]], fill=(90, 90, 90), width=1)
        for f in fp["loops"]:
            pts = [P(*p) for p in f]
            g.line(pts + [pts[0]], fill=(255, 230, 80), width=2)
        for f, closed in fp["lines"]:
            pts = [P(*p) for p in f]
            g.line(pts + ([pts[0]] if closed else []), fill=(120, 255, 255), width=2)
        for r, colr in ((fp.get("flattens", 0), (90, 220, 110)), (fp.get("reach", 0), (200, 200, 200))):
            if r > 0:
                cx, cy = P(0, 0)
                g.ellipse([cx - r * scale, cy - r * scale, cx + r * scale, cy + r * scale], outline=colr, width=1)
        you = fp.get("you", 0)
        px, py = P(0, you)
        if 0 <= py <= d * scale:
            g.ellipse([px - 5, py - 5, px + 5, py + 5], fill=(255, 255, 255))
    cx, cy = P(0, 0)
    g.line([cx - 8, cy, cx + 8, cy], fill=(255, 255, 255))
    g.line([cx, cy - 8, cx, cy + 8], fill=(255, 255, 255))
    if title:
        g.rectangle([0, 0, 8 * len(title) + 8, 16], fill=(0, 0, 0))
        g.text((4, 2), title, fill=(255, 255, 255))
    img.save(path)


def main():
    maps, fpf, out = sys.argv[1:4]
    only = sys.argv[4:]
    fps = read_fp(fpf)
    os.makedirs(out, exist_ok=True)
    for f in sorted(os.listdir(maps)):
        if not (f.startswith("cls-") and f.endswith(".npy")):
            continue
        k = f[4:-4]
        if only and k not in only:
            continue
        cls = np.load(os.path.join(maps, f))
        meta = json.load(open(os.path.join(maps, f"cls-{k}.json")))
        draw(cls, meta["x0"], meta["y0"], fps.get(k), os.path.join(out, f"land-{k}.png"), title=k)


if __name__ == "__main__":
    main()
