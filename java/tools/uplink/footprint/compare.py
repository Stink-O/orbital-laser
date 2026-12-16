#!/usr/bin/env python3
"""Old against measured target views, laser by laser, and one seed's measured land against another's.

    compare.py tables OLD.txt NEW.txt [--json OUT]      what each view marks, and how far the two agree
    compare.py seeds STATS_A.json STATS_B.json MAPS_A MAPS_B [--json OUT]   what changes with the strike's seed

"Marked" is what the view fills (the rim's crater, the fills, the regions less their holes), on a 2-block grid in the
view's own reach; the agreement is its overlap (intersection over union). A laser changed noticeably when that overlap is
under 0.7, or its flattened or reached radius moved by more than a fifth (and 15 blocks).
"""
import argparse
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from measure import raster  # noqa: E402


def read(path):
    out, cur, region = {}, None, None
    for line in open(path, encoding="utf-8"):
        w = line.split()
        if not w or w[0].startswith("#"):
            continue
        t = w[0]
        if t == "laser":
            cur = out[w[1]] = {"ext": 400.0, "flattens": 0.0, "reach": 0.0, "you": 200.0, "shaft": False, "rim": [0.0] * 96, "fills": [],
                               "regions": [], "lines": [], "rings": [], "bands": [], "words": []}
            region = None
        elif t in ("ext", "flattens", "reach", "you"):
            cur[t] = float(w[1])
        elif t == "shaft":
            cur["shaft"] = w[1] == "1"
        elif t == "rim":
            cur["rim"] = [float(v) for v in w[1:]]
        elif t in ("fill", "piece", "loop"):
            v = [float(x) for x in w[1:]]
            pts = list(zip(v[::2], v[1::2]))
            if t == "fill":
                cur["fills"].append(pts)
            elif t == "piece" and region is not None:
                region["pieces"].append(pts)
            elif region is not None:
                region["loops"].append(pts)
        elif t == "region":
            region = {"pieces": [], "loops": []}
            cur["regions"].append(region)
        elif t == "line":
            v = [float(x) for x in w[2:]]
            cur["lines"].append((list(zip(v[::2], v[1::2])), w[1] == "1"))
        elif t == "ring":
            cur["rings"].append(tuple(float(x) for x in w[1:4]))
        elif t == "band":
            cur["bands"].append((float(w[1]), float(w[2])))
        elif t == "word":
            cur["words"].append(" ".join(w[3:]))
    return out


def marked(fp, ext, cell=2.0):
    n = int(2 * ext / cell)
    shape = (n, n)
    x0 = y0 = -ext / cell
    def sc(poly):
        return [(x / cell, y / cell) for x, y in poly]
    m = np.zeros(shape, bool)
    rim = fp["rim"]
    if max(rim) > 0:
        m |= raster(sc([(r * math.cos(k * 2 * math.pi / len(rim)), r * math.sin(k * 2 * math.pi / len(rim))) for k, r in enumerate(rim)]), shape, x0, y0)
    for f in fp["fills"]:
        m |= raster(sc(f), shape, x0, y0)
    for rg in fp["regions"]:
        if rg["loops"]:
            a = raster(sc(rg["loops"][0]), shape, x0, y0)
            for h in rg["loops"][1:]:
                a &= ~raster(sc(h), shape, x0, y0)
            m |= a
    return m


def rim_mean(fp):
    r = [v for v in fp["rim"] if v > 0]
    return sum(r) / len(r) if r else 0.0


def tables(a):
    old, new = read(a.old), read(a.new)
    rows = {}
    for k in new:
        if k not in old:
            continue
        o, n = old[k], new[k]
        ext = max(o["ext"], n["ext"])
        mo, mn = marked(o, ext), marked(n, ext)
        inter, union = (mo & mn).sum(), (mo | mn).sum()
        iou = float(inter / union) if union else 1.0
        def moved(x, y):
            return abs(x - y) > max(15.0, 0.2 * max(x, y))
        changed = []
        if iou < 0.7:
            changed.append(f"marked area overlaps {iou:.0%}")
        if moved(o["flattens"], n["flattens"]):
            changed.append(f"flattens {o['flattens']:.0f} -> {n['flattens']:.0f}")
        if moved(o["reach"], n["reach"]):
            changed.append(f"reach {o['reach']:.0f} -> {n['reach']:.0f}")
        if o["shaft"] != n["shaft"]:
            changed.append(f"shaft {'yes' if o['shaft'] else 'no'} -> {'yes' if n['shaft'] else 'no'}")
        rows[k] = {"iou": iou, "old_area": int(mo.sum()) * 4, "new_area": int(mn.sum()) * 4, "rim_old": rim_mean(o), "rim_new": rim_mean(n),
                   "flattens": [o["flattens"], n["flattens"]], "reach": [o["reach"], n["reach"]], "shaft": [o["shaft"], n["shaft"]],
                   "you": [o["you"], n["you"]], "ext": [o["ext"], n["ext"]],
                   "old_extras": {"fills": len(o["fills"]), "lines": len(o["lines"]), "rings": len(o["rings"]), "bands": len(o["bands"]), "words": o["words"]},
                   "new_extras": {"fills": len(n["fills"]), "regions": len(n["regions"]), "lines": len(n["lines"])},
                   "changed": changed}
        print(f"{k:13s} overlap {iou:4.0%}  rim {rim_mean(o):6.1f} -> {rim_mean(n):6.1f}  flattens {o['flattens']:5.0f} -> {n['flattens']:5.0f}  "
              f"reach {o['reach']:5.0f} -> {n['reach']:5.0f}  {'CHANGED: ' + '; '.join(changed) if changed else ''}")
    if a.json:
        json.dump(rows, open(a.json, "w"), indent=1)


def seeds(a):
    sa, sb = json.load(open(a.a)), json.load(open(a.b))
    rows = {}
    for k in sa:
        if k not in sb:
            continue
        ca = np.load(os.path.join(a.maps_a, f"cls-{k}.npy"))
        cb = np.load(os.path.join(a.maps_b, f"cls-{k}.npy"))
        if ca.shape != cb.shape:
            continue
        r = {}
        for c, name in ((4, "crater"), (3, "raised"), (2, "flattened")):
            x, y = ca == c, cb == c
            u = (x | y).sum()
            r[name] = float((x & y).sum() / u) if u else 1.0
        x, y = ca != 0, cb != 0
        r["marked"] = float((x & y).sum() / max((x | y).sum(), 1))
        for f in ("flattens", "reach"):
            r[f] = [sa[k][f], sb[k][f]]
        r["rim"] = [float(np.mean(sa[k]["rim"])), float(np.mean(sb[k]["rim"]))]
        rows[k] = r
        print(f"{k:13s} crater {r['crater']:4.0%} raised {r['raised']:4.0%} flattened {r['flattened']:4.0%} marked {r['marked']:4.0%}  "
              f"rim {r['rim'][0]:6.1f}/{r['rim'][1]:6.1f} flattens {r['flattens'][0]:5.0f}/{r['flattens'][1]:5.0f} reach {r['reach'][0]:5.0f}/{r['reach'][1]:5.0f}")
    if a.json:
        json.dump(rows, open(a.json, "w"), indent=1)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    t = sub.add_parser("tables")
    t.add_argument("old")
    t.add_argument("new")
    t.add_argument("--json")
    s = sub.add_parser("seeds")
    s.add_argument("a")
    s.add_argument("b")
    s.add_argument("maps_a")
    s.add_argument("maps_b")
    s.add_argument("--json")
    a = ap.parse_args()
    tables(a) if a.cmd == "tables" else seeds(a)


if __name__ == "__main__":
    main()
