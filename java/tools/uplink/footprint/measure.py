#!/usr/bin/env python3
"""The wheel's target views measured from the strikes' real land (README.md beside this).

    measure.py LANDS_DIR [--old FOOTPRINTS] [--out FOOTPRINTS] [--stats STATS.json] [--maps DIR] [LASER...]

LANDS_DIR holds footprint-LASER.bin.gz from `./gradlew runGameTest -Pfootprint=1` (the game test's Footprint.java). Each
laser's columns are classed (fpdata.classify) and turned into the target view's vocabulary (Diagram.java):

- `rim`: the main crater (the crater around the target) as its radius at 96 bearings, when 96 straight steps along the
  rays trace it to within RIM_FIT of its area; else no rim, and the crater as a `region` (pieces and its real outline).
- `fill`: every other crater, and every heap (a wreck, a statue, a pane) standing RAISE or more over the land and
  outside the main crater's rim; as a `region` when the wheel's fan from its middle would fold.
- `line 1`: a hole in the main crater (the Unloading's last chunk, the Rod's rod), its real outline.
- `shaft`: the ground near the target reaches the bottom of the world.
- `flattens`: the median over bearings of how far the land's trees and tall things are gone (half or more of them).
- `reach`: the furthest ring where the land is marked at all (REACH_SHARE of its columns, at least 3).
- `you`: where the player stood (the wheel's YOU: the test puts them there, due south).
- `ext`: the old view's reach, or the next bigger view if the measured land needs it.
"""
import argparse
import json
import math
import os
import sys

import numpy as np
from scipy import ndimage

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fpdata  # noqa: E402
import geom  # noqa: E402

RIM = 96
RIM_FIT = 0.2  # how far the 96-bearing rim may miss the crater (share of its area) before it is drawn as its outline
MIN_CRATER = 24  # columns: a smaller second crater is not drawn
MIN_HEAP = 60  # columns: a smaller heap is not drawn
SHAPES_MIN = 24  # the fewest shapes a laser's measured marks may make (see shape_count)
RIM_BERM = 1.4  # a heap mostly within this many times the main crater's rim is its berm, not drawn
SWATH_ROUND = 0.6  # the marked land is drawn as a swath when it fills less than this share of the circle round it
HEAP_RISE = 3
HEAP_NECK = 5  # blocks: heaps joined by a berm thinner than twice this are cut apart  # blocks: a heap's middle stands at least this high (its median rise)
MIN_HOLE = 30  # columns: a smaller hole in a crater or heap is not drawn
HOLE_SHARE = 0.002  # nor one smaller than this share of the shape
REACH_SHARE = 0.003
TOLS = (0.002, 0.003, 0.0045, 0.007, 0.01)  # how far a drawn outline may stray from the measured one, on the view (share of its radius)
SEEN_DETAIL = 0.004  # the finest detail of a second crater's or a heap's outline kept, a share of the view's radius
MIN_SEEN = 0.025  # a shape smaller across than this share of the view's radius is not drawn
EXTENTS = [400.0, 500.0, 600.0, 800.0, 1200.0]


def read_old(path):
    """The old footprints.txt, laser by laser: its lines and its numbers."""
    out, key, lines = {}, None, []
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        w = line.split(" ")
        if w[0] == "laser":
            key, lines = w[1], [line]
        elif w[0] == "end" and key:
            lines.append(line)
            out[key] = lines
            key = None
        elif key:
            lines.append(line)
    return out


def old_value(lines, name, default=0.0):
    for line in lines:
        w = line.split(" ")
        if w[0] == name:
            return float(w[1])
    return default


def closing(mask, r):
    if r <= 0:
        return mask
    st = ndimage.iterate_structure(ndimage.generate_binary_structure(2, 1), r)
    return ndimage.binary_closing(np.pad(mask, r + 1), structure=st)[r + 1 : -r - 1, r + 1 : -r - 1]


def ray_rim(mask, x0, y0, n=RIM, step=0.25):
    """The furthest a ray from the target runs over the mask, at each of n bearings (index 0 at +x, towards +y)."""
    d, w = mask.shape
    rmax = math.hypot(max(abs(x0), abs(x0 + w)), max(abs(y0), abs(y0 + d)))
    rs = np.arange(0.0, rmax, step)
    out = np.zeros(n)
    for k in range(n):
        a = k * 2 * math.pi / n
        xs = np.rint(rs * math.cos(a)).astype(int) - x0
        ys = np.rint(rs * math.sin(a)).astype(int) - y0
        ok = (xs >= 0) & (xs < w) & (ys >= 0) & (ys < d)
        hit = np.zeros(len(rs), bool)
        hit[ok] = mask[ys[ok], xs[ok]]
        idx = np.nonzero(hit)[0]
        out[k] = rs[idx[-1]] + 0.5 if len(idx) else 0.0
    return out


def rim_poly(rim):
    return [(r * math.cos(k * 2 * math.pi / len(rim)), r * math.sin(k * 2 * math.pi / len(rim))) for k, r in enumerate(rim)]


def raster(poly, shape, x0, y0):
    """The blocks whose middles lie inside the polygon."""
    d, w = shape
    ys, xs = np.mgrid[0:d, 0:w]
    px = xs + x0
    py = ys + y0
    inside = np.zeros(shape, bool)
    n = len(poly)
    for k in range(n):
        (ax, ay), (bx, by) = poly[k - 1], poly[k]
        cond = (ay > py) != (by > py)
        with np.errstate(divide="ignore", invalid="ignore"):
            xint = ax + (py - ay) * (bx - ax) / (by - ay)
        inside ^= cond & (px < xint)
    return inside


def smooth(mask, x0, y0, ext, detail=None):
    """A component as the view can show it: closed and opened by what SEEN_DETAIL of the view's radius is in blocks where
    it lies (a block near the target, ten or more far out on a big view)."""
    jj, ii = np.nonzero(mask)
    dist = float(np.median(np.hypot(ii + x0, jj + y0)))
    r = int(round((detail or SEEN_DETAIL) * math.sqrt(max(dist, 1.0) * ext) / 0.46))
    if r < 1:
        return mask
    st = ndimage.iterate_structure(ndimage.generate_binary_structure(2, 1), r)
    m = np.pad(mask, 2 * r + 2)
    m = ndimage.binary_closing(m, structure=st)
    m2 = ndimage.binary_opening(m, structure=st)
    if m2.sum() > 0.5 * mask.sum():
        m = m2
    return m[2 * r + 2 : -2 * r - 2, 2 * r + 2 : -2 * r - 2] if m.shape != mask.shape else m


def component_loops(mask, x0, y0, ext=None, cls=None, detail=None):
    """A component's outer outline and its holes of MIN_HOLE columns or more (smaller ones filled), along the blocks' edges."""
    if ext:
        mask = smooth(mask, x0, y0, ext, detail)
        if not mask.any():
            return None, []
        # (smoothing may split it: its biggest part)
        lab, n = geom.components(mask, 1)
        if n > 1:
            sz = ndimage.sum(np.ones_like(lab), lab, index=range(1, n + 1))
            mask = lab == (int(np.argmax(sz)) + 1)
    filled = ndimage.binary_fill_holes(mask)
    holes = filled & ~mask
    hl, hn = geom.components(holes, 1)
    m = mask.copy()
    # (a hole is drawn when it is a thing of its own: MIN_HOLE columns and HOLE_SHARE of the whole)
    least = max(MIN_HOLE, HOLE_SHARE * filled.sum())
    for h in range(1, hn + 1):
        hm = hl == h
        # (and only something standing in it: land left as it was, or heaped; not land struck a little less)
        standing = cls is None or np.isin(cls[hm], (fpdata.UNTOUCHED, fpdata.RAISED)).mean() >= 0.6
        if hm.sum() < least or not standing:
            m |= hm
    lps = [geom.thin(lp) for lp in geom.loops(geom.no_pinches(m), x0, y0)]
    outer = [lp for lp in lps if geom.area(lp) < 0]
    outer.sort(key=geom.area)
    inner = [lp for lp in lps if geom.area(lp) > 0]
    return outer[0], inner


def grid_shaped(lp):
    """True when most of an outline runs straight along the block grid in long steps (the chunk grid), not as a ragged edge."""
    s = geom.simplify(lp, 1.0)
    tot = straight = 0.0
    for k in range(len(s)):
        (ax, ay), (bx, by) = s[k - 1], s[k]
        ln = math.hypot(bx - ax, by - ay)
        tot += ln
        if (abs(ax - bx) < 1e-6 or abs(ay - by) < 1e-6) and ln >= 8:
            straight += ln
    return tot > 0 and straight / tot > 0.6


def loops_cross(lps):
    for a in range(len(lps)):
        for b in range(a + 1, len(lps)):
            A, B = lps[a], lps[b]
            for i in range(len(A)):
                for j in range(len(B)):
                    if geom._segx(A[i - 1], A[i], B[j - 1], B[j]):
                        return True
    return False


def bisect_pieces(mask, x0, y0, ext, tol, grid=False, depth=0):
    """A region's pieces: the mask's outline when it fans cleanly from its middle on the wheel's scale (and has no hole),
    else the mask cut in two across its longer side by a straight line along the block grid (on a chunk edge for a shape
    on the chunk grid), through its middle, and each half likewise. Few pieces, and short cuts between them."""
    if not mask.any():
        return []
    out = []
    lab, n = geom.components(mask, 1)
    for c in range(1, n + 1):
        comp = lab == c
        if comp.sum() < 4:
            continue
        lps = [geom.thin(lp) for lp in geom.loops(geom.no_pinches(comp), x0, y0)]
        outer = [lp for lp in lps if geom.area(lp) < 0]
        if not outer:
            continue
        outer.sort(key=geom.area)
        holes = [lp for lp in lps if geom.area(lp) > 0]
        o = geom.simplify_seen(outer[0], ext, tol)
        if not holes and geom.fans_cleanly(o, ext) and geom.cost(o, True, ext) <= geom.MAX_PIECE:
            out.append(o)
            continue
        if depth > 10:
            # (a sliver a few blocks across: its hull, which fans)
            h = geom.hull(o)
            if len(h) >= 3 and geom.fans_cleanly(h, ext):
                out.append(h)
            continue
        jj, ii = np.nonzero(comp)
        wx, wy = ii.max() - ii.min(), jj.max() - jj.min()
        if wx >= wy:
            cut = int(round(ii.mean()))
            if grid:
                cut = int(round((cut + x0 + 8) / 16.0)) * 16 - 8 - x0
            cut = min(max(cut, ii.min() + 1), ii.max())
            a, b = comp.copy(), comp.copy()
            a[:, cut:] = False
            b[:, :cut] = False
        else:
            cut = int(round(jj.mean()))
            if grid:
                cut = int(round((cut + y0 + 8) / 16.0)) * 16 - 8 - y0
            cut = min(max(cut, jj.min() + 1), jj.max())
            a, b = comp.copy(), comp.copy()
            a[cut:, :] = False
            b[:cut, :] = False
        out += bisect_pieces(a, x0, y0, ext, tol, grid, depth + 1)
        out += bisect_pieces(b, x0, y0, ext, tol, grid, depth + 1)
    return out


def chunk_region(mask, x0, y0, ext, res):
    """A crater on the chunk grid as whole chunks: chunk (i, j) the blocks 16 i - 8 to 16 i + 8 across from the target
    (the target in its chunk's middle, as diagram.rs draws the Unloading), in when half or more of its columns are
    crater; its outline along the chunk edges (a chunk touching the rest only at a corner joined to it through one
    more, so the outline never touches itself), the chunks left standing in it as its holes, and its fill a row of
    chunks at a time (at most 4 across and 0.4 radians seen from the target)."""
    d, w = mask.shape
    i0 = int(math.ceil((x0 + 8) / 16.0))
    j0 = int(math.ceil((y0 + 8) / 16.0))
    i1 = (x0 + w + 8) // 16
    j1 = (y0 + d + 8) // 16
    grid = np.zeros((j1 - j0, i1 - i0), bool)
    for j in range(j0, j1):
        for i in range(i0, i1):
            bx, by = 16 * i - 8 - x0, 16 * j - 8 - y0
            grid[j - j0, i - i0] = mask[by : by + 16, bx : bx + 16].mean() >= 0.5
    lab, n = geom.components(grid, 1)
    hit = lab[-j0, -i0] if lab[-j0, -i0] else 0
    if not hit:
        sizes = ndimage.sum(np.ones_like(lab), lab, index=range(1, n + 1))
        hit = int(np.argmax(sizes)) + 1
    grid = geom.no_pinches(lab == hit)
    lps = geom.loops(grid, i0, j0)
    # (corner c of the chunk grid, as loops gives it (chunk index - 0.5), is block 16 c from the target)
    lps = [[(16.0 * (cx), 16.0 * (cy)) for cx, cy in lp] for lp in lps]
    outer = [lp for lp in lps if geom.area(lp) < 0]
    outer.sort(key=geom.area)
    holes = [lp for lp in lps if geom.area(lp) > 0]
    res["chunks"] = sorted((int(i + i0), int(j + j0)) for j, i in zip(*np.nonzero(grid)))
    # (runs of a row, then runs the rows below repeat taken into the same rectangle while it stays within the span)
    def span(a, b, ja, jb):
        return geom._span(16 * (a + i0) - 8, 16 * (b + i0) - 8, 16 * (ja + j0) - 8, 16 * (jb + j0) - 8)
    rects, open_ = [], {}
    for j in range(grid.shape[0] + 1):
        runs = []
        if j < grid.shape[0]:
            i = 0
            while i < grid.shape[1]:
                if not grid[j, i]:
                    i += 1
                    continue
                a = i
                while i + 1 < grid.shape[1] and grid[j, i + 1] and i + 1 - a < 4 and span(a, i + 2, j, j + 1) <= 0.4:
                    i += 1
                runs.append((a, i + 1))
                i += 1
        nxt = {}
        for r in runs:
            if r in open_ and span(r[0], r[1], open_[r], j + 1) <= 0.4 and j + 1 - open_[r] <= 4:
                nxt[r] = open_.pop(r)
            else:
                nxt[r] = j
        for r, ja in open_.items():
            rects.append((r[0], r[1], ja, j))
        open_ = nxt
    pieces = []
    for a, b2, ja, jb in rects:
        xa, xb, ya, yb = 16 * (a + i0) - 8.0, 16 * (b2 + i0) - 8.0, 16 * (ja + j0) - 8.0, 16 * (jb + j0) - 8.0
        pieces += geom.split_to_fan([(xa, ya), (xb, ya), (xb, yb), (xa, yb)], ext)
    return ("chunks", outer[0], pieces, [outer[0]] + holes, "crater")


def make(raw, ext, tol):
    """A shape from its raw outlines: ("fill", outline) when it has no holes and fans cleanly from its middle, else
    ("region", pieces, outlines); ("line", outline) for a hole standing in the rim."""
    kind, what = raw[0], raw[-1]
    if kind == "chunks":
        return ("region", raw[2], raw[3], what)
    if kind == "line":
        return ("line", geom.simplify_seen(raw[1], ext, tol), what)
    outer, holes = raw[1], raw[2]
    t = tol
    while True:
        o = geom.simplify_seen(outer, ext, t)
        hs = [geom.simplify_seen(h, ext, t) for h in holes]
        if not hs or not loops_cross([o] + hs) or t < 1e-4:
            break
        t /= 2
    if not hs and geom.fans_cleanly(o, ext):
        return ("fill", o, what)
    # (filled piece by piece: chunk squares for a shape on the chunk grid, as Horizon's Unloading has it; else the
    # outlines' own polygon cut into quadrants and pieces)
    mask = raster_loops([o] + hs, raw[4], raw[5], raw[6])
    parts = bisect_pieces(mask, raw[5], raw[6], ext, tol, raw[3])
    return ("region", parts, [o] + hs, what)


def raster_loops(lps, shape, x0, y0):
    """The blocks inside an outer outline and outside its holes."""
    m = raster(lps[0], shape, x0, y0)
    for h in lps[1:]:
        m &= ~raster(h, shape, x0, y0)
    return m


def shape_count(s):
    """Shapes the wheel makes for it (Horizon's meter charges each): a fill's fan and outline, a region's pieces and
    outlines, a line."""
    if s[0] == "fill":
        return 2
    if s[0] == "line":
        return 1
    return len(s[1]) + len(s[2])


def old_shapes(lines):
    """The same for the old entry's extras (rings one, bands and words none)."""
    n = 0
    for line in lines:
        w = line.split(" ")[0]
        n += 2 if w == "fill" else 1 if w in ("line", "ring") else 0
    return n


def shape_cost(s, ext):
    """Points the wheel draws for a shape: a fill's fan and outline, a region's pieces' fans and its outlines, a line."""
    if s[0] == "fill":
        return 2 * geom.cost(s[1], True, ext)
    if s[0] == "line":
        return geom.cost(s[1], True, ext)
    return sum(geom.cost(p, True, ext) for p in s[1]) + sum(geom.cost(lp, True, ext) for lp in s[2])


def old_cost(lines, ext):
    """The same for the old entry's extras (its rings 48 points each, its bands and words none)."""
    c = 0
    for line in lines:
        w = line.split(" ")
        if w[0] == "fill":
            v = [float(x) for x in w[1:]]
            c += 2 * geom.cost(list(zip(v[::2], v[1::2])), True, ext)
        elif w[0] == "line":
            v = [float(x) for x in w[2:]]
            c += geom.cost(list(zip(v[::2], v[1::2])), w[1] == "1", ext)
        elif w[0] == "ring":
            c += 48
    return c


def analyse(land, ext, budget, t=None, shape_budget=10**9):
    t = t or {}
    cls, info = fpdata.classify(land)
    x0, y0 = land.x0, land.z0
    d, w = cls.shape
    X, Y, R = land.grid()
    res = {"key": land.key, "you": float(math.hypot(*land.player)), "player": list(land.player), "seed": land.seed,
           "land": [x0, y0, x0 + w, y0 + d], "counts": {fpdata.NAMES[c]: int((cls == c).sum()) for c in range(5)}}
    raws = []
    # ---- craters
    crater_cls = cls == fpdata.CRATER
    if t.get("level"):
        # (a strike that levels the land round its crater (the Godly's terrace at the target's height): only ground left
        # under the target's own height is crater, not hills cut down to it)
        crater_cls &= land.after[..., 0] <= land.gy - 3
    crater = closing(crater_cls, t.get("close", 2))
    lab, n = geom.components(crater, 2)
    sizes = ndimage.sum(np.ones_like(lab), lab, index=range(1, n + 1)) if n else []
    main = None
    best = 0
    for c in range(1, n + 1):
        if sizes[c - 1] < MIN_CRATER:
            continue
        comp = lab == c
        # (the target in it, or something standing at the target in it, or its edge within 6 of the target)
        holds = ndimage.binary_fill_holes(comp)[np.clip(-y0, 0, d - 1), np.clip(-x0, 0, w - 1)]
        if (holds or R[comp].min() <= 6) and sizes[c - 1] > best:
            main, best = c, sizes[c - 1]
    rim = np.zeros(RIM)
    main_mask = lab == main if main else np.zeros_like(crater)
    res["main"] = "none"
    if main:
        outer, holes = component_loops(main_mask, x0, y0, cls=cls)
        filled = ndimage.binary_fill_holes(main_mask)
        rim = ray_rim(filled, x0, y0)
        rim = smooth_rim(rim, t.get("rim_smooth", 3))
        miss = (raster(rim_poly(rim), filled.shape, x0, y0) ^ filled).sum() / max(filled.sum(), 1)
        res["rim_miss"] = float(miss)
        res["grid"] = grid_shaped(outer)
        if (miss > RIM_FIT or rim.min() <= 0 or t.get("rim_core")) and not res["grid"]:
            # (a chain of craters run together, the Carpet Bomb's: cut at its necks, the target's own crater kept as the
            # rim when that makes it one, the rest left as craters of their own)
            for r in ([t["rim_core"]] if t.get("rim_core") else (2, 3, 4, 6, 8)):
                st = ndimage.iterate_structure(ndimage.generate_binary_structure(2, 1), r)
                op = ndimage.binary_opening(np.pad(main_mask, r + 1), structure=st)[r + 1 : -r - 1, r + 1 : -r - 1]
                ol, on = geom.components(op, 1)
                hit = ol[np.clip(-y0, 0, d - 1), np.clip(-x0, 0, w - 1)]
                if not hit:
                    continue
                core = ndimage.binary_dilation(ol == hit, structure=st) & main_mask
                cf = ndimage.binary_fill_holes(core)
                crim = ray_rim(cf, x0, y0)
                crim = smooth_rim(crim, t.get("rim_smooth", 3))
                cmiss = (raster(rim_poly(crim), cf.shape, x0, y0) ^ cf).sum() / max(cf.sum(), 1)
                if cmiss <= RIM_FIT and crim.min() > 0 and core.sum() >= 0.1 * main_mask.sum():
                    rest = main_mask & ~ndimage.binary_dilation(core, iterations=1)
                    rl2, rn2 = geom.components(rest, 2)
                    for c2 in range(1, rn2 + 1):
                        if (rl2 == c2).sum() >= MIN_CRATER and not t.get("no_craters"):
                            o2, h2 = component_loops(rl2 == c2, x0, y0, ext, cls)
                            if o2:
                                raws.append(("area", o2, h2, False, cls.shape, x0, y0, "crater"))
                    main_mask, filled, rim, miss = core, cf, crim, cmiss
                    outer, holes = component_loops(core, x0, y0, cls=cls)
                    res["necks_cut"] = r
                    res["rim_miss"] = float(miss)
                    break
        if res["grid"]:
            # (a hole on the chunk grid, the Unloading's: whole chunks, a chunk in when half its columns are crater,
            # outlined exactly along the chunk edges, so the wheel can square its steps and fill it with rectangles)
            rim = np.zeros(RIM)
            raws.append(chunk_region(main_mask, x0, y0, ext, res))
            res["main"] = "chunks"
        elif miss > RIM_FIT or rim.min() <= 0 or res["grid"]:
            rim = np.zeros(RIM)
            if not res["grid"]:
                # (a ragged one smoothed as the view can show it; one on the chunk grid kept to the block)
                outer, holes = component_loops(main_mask, x0, y0, ext, cls)
            raws.append(("area", outer, holes, res["grid"], cls.shape, x0, y0, "crater"))
            res["main"] = "outline"
        else:
            # (what stands in the crater, the last chunk or the rod: its own outline)
            for h in holes:
                raws.append(("line", h, "standing in the crater"))
            res["main"] = "rim"
    detail = SEEN_DETAIL * t.get("detail", 1)
    for c in range(1, n + 1):
        if c == main or sizes[c - 1] < MIN_CRATER or t.get("no_craters"):
            continue
        outer, holes = component_loops(lab == c, x0, y0, ext, cls, detail)
        if outer:
            raws.append(("area", outer, holes, False, cls.shape, x0, y0, "crater"))
    # ---- heaps outside the main crater (wrecks, statues, panes, berms): not the main crater's own rim heaped round it
    rimmed = raster(rim_poly(rim), cls.shape, x0, y0) if rim.max() > 0 else ndimage.binary_fill_holes(main_mask)
    rise = -info["drop"]
    raised = closing(cls == fpdata.RAISED, 3) & ~rimmed
    if rim.max() > 0:
        # (the main crater's berm, heaped round its rim, is the crater's own: taken off first, so what stands past it comes apart)
        k = np.rint(np.mod(np.arctan2(Y, X), 2 * math.pi) / (2 * math.pi) * RIM).astype(int) % RIM
        raised &= R > np.maximum(rim[k] * RIM_BERM, rim[k] + 40)
    # (heaps joined by a thin berm, the Colossi's statues round their crater, cut apart at the necks)
    st = ndimage.iterate_structure(ndimage.generate_binary_structure(2, 1), HEAP_NECK)
    cores = ndimage.binary_opening(np.pad(raised, HEAP_NECK + 1), structure=st)[HEAP_NECK + 1 : -HEAP_NECK - 1, HEAP_NECK + 1 : -HEAP_NECK - 1]
    raised = ndimage.binary_dilation(cores, structure=st) & raised
    rl, rn = geom.components(raised, 1)
    for c in range(1, rn + 1):
        comp = rl == c
        if t.get("no_heaps") or comp.sum() < MIN_HEAP or np.median(rise[comp & (cls == fpdata.RAISED)]) < HEAP_RISE:
            continue
        cf = ndimage.binary_fill_holes(comp)
        if cf[np.clip(-y0, 0, d - 1), np.clip(-x0, 0, w - 1)]:
            continue
        # (nor the berm ringing another crater: what it rings is mostly crater)
        inner = cf & ~comp
        if inner.sum() >= MIN_CRATER and (cls[inner] == fpdata.CRATER).mean() >= 0.3:
            continue
        # (nor a piece of that berm, broken: mostly within RIM_BERM of the main crater's rim at its bearing)
        if rim.max() > 0:
            jj, ii = np.nonzero(comp)
            bx, by = ii + x0, jj + y0
            k = np.rint(np.mod(np.arctan2(by, bx), 2 * math.pi) / (2 * math.pi) * RIM).astype(int) % RIM
            if (np.hypot(bx, by) <= rim[k] * RIM_BERM).mean() >= 0.5:
                continue
        outer, holes = component_loops(comp, x0, y0, ext, cls, detail)
        if outer:
            raws.append(("area", outer, holes, False, cls.shape, x0, y0, "heap"))
    # ---- the swath: the land marked thickly, outlined by a thin line when it is far from round and the craters drawn
    # do not cover most of it (the Tsunami's swept land)
    dense = ndimage.uniform_filter((cls != fpdata.UNTOUCHED).astype(float), 9) >= 0.5
    dl, dn = geom.components(dense, 1)
    if dn:
        sz = ndimage.sum(np.ones_like(dl), dl, index=range(1, dn + 1))
        sw = dl == (int(np.argmax(sz)) + 1)
        area = sw.sum()
        far = float(np.percentile(R[sw], 99))
        covered = (sw & ndimage.binary_fill_holes(closing(cls == fpdata.CRATER, 2))).sum() / max(area, 1)
        res["swath"] = {"area": int(area), "round_share": float(area / (math.pi * far * far)), "craters_cover": float(covered)}
        if area / (math.pi * far * far) < SWATH_ROUND and covered < 0.5 and not t.get("no_swath"):
            outer, _ = component_loops(sw, x0, y0, ext, cls, 3 * detail)
            if outer:
                raws.append(("line", outer, "swath"))
    # ---- a shape the land's edge cuts off is not known whole: left out (and said)
    def cut(r):
        xs = [p[0] for p in r[1]]
        ys = [p[1] for p in r[1]]
        return min(xs) <= x0 + 0.5 or min(ys) <= y0 + 0.5 or max(xs) >= x0 + w - 1.5 or max(ys) >= y0 + d - 1.5
    res["cut_by_edge"] = sum(1 for r in raws if cut(r))
    raws = [r for r in raws if not cut(r)]
    # ---- what the view can show: a shape under MIN_SEEN of the view's radius across is left out
    def seen(r):
        pr = [geom.proj_pt(p, ext) for p in r[1]]
        return math.sqrt(abs(geom.area(pr)))
    raws = [r for r in raws if seen(r) >= t.get("min_seen", MIN_SEEN)]
    raws.sort(key=seen, reverse=True)
    if t.get("max_shapes"):
        res["over_max"] = max(0, len(raws) - t["max_shapes"])
        raws = raws[: t["max_shapes"]]
    # ---- simplified as far as the old entry's drawing cost allows, the smallest shapes left out first if it must
    for tol in TOLS:
        shapes, cost, count = [], 0, 0
        for r in raws:
            sh = make(r, ext, tol)
            c, n = shape_cost(sh, ext), shape_count(sh)
            if (cost + c > budget or count + n > shape_budget) and shapes:
                continue
            shapes.append(sh)
            cost += c
            count += n
        if len(shapes) == len(raws):
            break
    res["dropped"] = len(raws) - len(shapes)
    res["shapes_made"] = count
    res["tol"] = tol
    res["cost"] = cost
    res["budget"] = budget
    # ---- the shaft
    near = R <= 6
    res["shaft"] = bool((land.after[..., 0][near] <= land.min_y + 5).any())
    # ---- flattened: per bearing, how far half or more of the tall things are gone
    tall = info["tall_b"]
    gone = tall & (info["low_a"] | (cls == fpdata.CRATER))
    ang = np.mod(np.arctan2(Y, X), 2 * math.pi)
    sec = (ang / (2 * math.pi) * 24).astype(int) % 24
    rb = (R / 4).astype(int)
    nb = int(rb.max()) + 1
    tally = np.zeros((24, nb))
    gtally = np.zeros((24, nb))
    np.add.at(tally, (sec[tall], rb[tall]), 1)
    np.add.at(gtally, (sec[gone], rb[gone]), 1)
    per = []
    for s in range(24):
        last, miss = 0.0, 0
        for b in range(nb):
            if tally[s, b] < 3:
                continue
            if gtally[s, b] / tally[s, b] >= 0.5:
                last, miss = (b + 1) * 4.0, 0
            else:
                miss += 1
                if miss >= 2:
                    break
        per.append(last)
    res["flattens_by_bearing"] = per
    res["flattens"] = float(np.median(per))
    # ---- reach: the furthest ring (4 wide) where the land is marked at all
    marked = cls != fpdata.UNTOUCHED
    rb2 = (R / 4).astype(int)
    cnt = np.bincount(rb2.ravel(), minlength=nb)
    mk = np.bincount(rb2[marked].ravel(), minlength=nb)
    reach = 0.0
    for b in range(nb):
        if mk[b] >= 3 and mk[b] / max(cnt[b], 1) >= REACH_SHARE:
            reach = (b + 1) * 4.0
    res["reach"] = reach
    # (marks on the land's edge: it may reach further than measured)
    edge = np.zeros_like(marked)
    edge[[0, -1], :] = True
    edge[:, [0, -1]] = True
    res["edge_marked"] = int((marked & edge).sum())
    res["rim"] = [float(r) for r in rim]
    res["shapes"] = shapes
    res["cls"] = cls
    return res


def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def pts(p):
    return " ".join(fmt(c) for xy in p for c in xy)


LINE_POINTS = 480  # the most points one drawn line may have (the wheel's Pen draws none past 512)


def split_line(lp, ext):
    """A closed outline too long for one drawn line as open lines of at most LINE_POINTS points, each starting where the
    last ended, so together they run once round it."""
    if geom.cost(lp, True, ext) <= LINE_POINTS:
        return [(lp, True)]
    out, cur, n = [], [lp[0]], 1
    ring = lp + [lp[0]]
    for k in range(1, len(ring)):
        c = geom.cost([ring[k - 1], ring[k]], False, ext) - 1
        if n + c > LINE_POINTS and len(cur) >= 2:
            out.append((cur, False))
            cur, n = [ring[k - 1]], 1
        cur.append(ring[k])
        n += c
    if len(cur) >= 2:
        out.append((cur, False))
    return out


def entry(res, ext, extra=()):
    out = [f"laser {res['key']}", f"ext {fmt(ext)}.0" if float(ext).is_integer() else f"ext {fmt(ext)}",
           f"flattens {fmt(res['flattens'])}", f"reach {fmt(max(res['reach'], res['flattens']))}", f"you {fmt(res['you'])}",
           f"shaft {1 if res['shaft'] else 0}", "rim " + " ".join(fmt(r) for r in res["rim"])]
    for s in res["shapes"]:
        if s[0] == "fill":
            out.append("fill " + pts(s[1]))
        elif s[0] == "region":
            out.append("region")
            for p in s[1]:
                out.append("piece " + pts(p))
            for lp in s[2]:
                out.append("loop " + pts(lp))
        elif s[0] == "line":
            for piece, closed in split_line(s[1], ext):
                out.append(f"line {1 if closed else 0} " + pts(piece))
    out += list(extra)
    out.append("end")
    return out


def word_on_longest(res, word, ext):
    """A word on the longest crater shape drawn (the World Eater's trench), as the old view labelled it: on its part
    furthest from YOU as the wheel draws them (its square-root scale), a quarter of the way back to its middle, so the
    label stays clear of YOU's."""
    best, at = 0.0, None
    you = geom.proj_pt((0.0, res["you"]), ext)
    for s in res["shapes"]:
        if s[-1] != "crater":
            continue
        lp = s[1] if s[0] == "fill" else s[2][0]
        xs, ys = [p[0] for p in lp], [p[1] for p in lp]
        span = math.hypot(max(xs) - min(xs), max(ys) - min(ys))
        if span > best:
            cx, cy = sum(xs) / len(xs), sum(ys) / len(ys)
            fx, fy = max(lp, key=lambda p: math.dist(geom.proj_pt(p, ext), you))
            best, at = span, (fx + 0.25 * (cx - fx), fy + 0.25 * (cy - fy))
    return [f"word {fmt(at[0])} {fmt(at[1])} {word}"] if at else []


def smooth_rim(rim, n):
    """A rim's radii, each the median of the n bearings round it (n odd)."""
    h = n // 2
    return np.array([np.median(np.take(rim, range(k - h, k + h + 1), mode="wrap")) for k in range(RIM)])


def keep_old(old_lines, specs):
    """The old entry's own marks to draw over the measured shapes (tune.json's keep_old): its lines, rings, words,
    fills or bands, as they were, optionally only rings smaller than max_r."""
    out = []
    for line in old_lines:
        w = line.split(" ")
        for sp in specs:
            if w[0] != sp["kind"]:
                continue
            if sp["kind"] == "ring" and "max_r" in sp and float(w[3]) > sp["max_r"]:
                continue
            out.append(line)
            break
    return out


def old_extent(lines):
    """How far out the old marks reach."""
    m = 0.0
    for line in lines:
        w = line.split(" ")
        if w[0] in ("fill", "line"):
            v = [float(x) for x in w[(1 if w[0] == "fill" else 2):]]
            m = max([m] + [math.hypot(v[i], v[i + 1]) for i in range(0, len(v) - 1, 2)])
        elif w[0] == "ring":
            m = max(m, math.hypot(float(w[1]), float(w[2])) + float(w[3]))
        elif w[0] == "band":
            m = max(m, float(w[2]))
        elif w[0] == "word":
            m = max(m, math.hypot(float(w[1]), float(w[2])))
    return m


def furthest(res):
    m = max(max(res["rim"]), res["reach"], res["flattens"])
    for s in res["shapes"]:
        for lp in ([s[1]] if s[0] in ("fill", "line") else s[2]):
            for x, y in lp:
                m = max(m, math.hypot(x, y))
    return m


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("lands")
    ap.add_argument("lasers", nargs="*")
    here = os.path.dirname(os.path.abspath(__file__))
    res_dir = os.path.join(here, "..", "..", "..", "common", "src", "main", "resources", "assets", "orbitallaser", "uplink")
    ap.add_argument("--old", default=os.path.join(res_dir, "footprints.txt"))
    ap.add_argument("--out", default=os.path.join(res_dir, "footprints-measured.txt"))
    ap.add_argument("--stats")
    ap.add_argument("--maps")
    ap.add_argument("--tune", default=os.path.join(here, "tune.json"))
    a = ap.parse_args()
    old = read_old(a.old)
    tune = {k: v for k, v in json.load(open(a.tune)).items() if not k.startswith("_")} if os.path.exists(a.tune) else {}
    order = list(old.keys())
    found = {f[len("footprint-") : -len(".bin.gz")] for f in os.listdir(a.lands) if f.startswith("footprint-") and f.endswith(".bin.gz")}
    keys = [k for k in order if k in found and (not a.lasers or k in a.lasers)]
    lines = ["# The wheel's target views measured from each strike's real land (tools/uplink/footprint/README.md): not hand-made.",
             "# Written by tools/uplink/footprint/measure.py; regenerate with tools/uplink/footprint/regen.sh."]
    stats = {}
    for k in keys:
        land = fpdata.read(os.path.join(a.lands, f"footprint-{k}.bin.gz"), k)
        ext = old_value(old[k], "ext", 400.0)
        t = tune.get(k, {})
        extra = keep_old(old[k], t.get("keep_old", []))
        budget = max(1.5 * old_cost(old[k], ext), 1200) - old_cost(extra, ext)
        # (and as many shapes, Horizon's meter charging each, as the old entry made, half again, at least SHAPES_MIN)
        shape_budget = max(1.5 * old_shapes(old[k]), SHAPES_MIN) - old_shapes(extra)
        res = analyse(land, ext, budget, t, shape_budget)
        if t.get("word_on_longest"):
            extra += word_on_longest(res, t["word_on_longest"], ext)
        if t.get("reach_in_view"):
            # (the view kept at its old reach: a reach just past it drawn at its rim, said in the notes)
            res["reach_measured"] = res["reach"]
            res["reach"] = min(res["reach"], ext)
        far = max(furthest(res), old_extent(extra))
        if far > ext:
            ext = next((e for e in EXTENTS if e >= far), EXTENTS[-1])
        res["ext"] = ext
        res["kept_old"] = [x.split(" ")[0] for x in extra]
        lines += entry(res, ext, extra)
        cls = res.pop("cls")
        if a.maps:
            os.makedirs(a.maps, exist_ok=True)
            np.save(os.path.join(a.maps, f"cls-{k}.npy"), cls)
            with open(os.path.join(a.maps, f"cls-{k}.json"), "w") as f:
                json.dump({"x0": land.x0, "y0": land.z0}, f)
        shapes = res.pop("shapes")
        res["shapes"] = [{"kind": s[0], "what": s[-1], "points": len(s[1]) if s[0] != "region" else sum(len(p) for p in s[1])} for s in shapes]
        stats[k] = res
        print(f"{k:13s} rim {max(res['rim']):6.1f} (miss {res.get('rim_miss', 0):.3f}) flattens {res['flattens']:6.1f} reach {res['reach']:6.1f} "
              f"shaft {int(res['shaft'])} main {res['main']} shapes {len(shapes)} cost {res['cost']}/{res['budget']:.0f} dropped {res['dropped']} tol {res['tol']} edge {res['edge_marked']}", file=sys.stderr)
    # (lasers not measured this time keep what the file had: one laser can be measured again on its own)
    if os.path.exists(a.out):
        kept = read_old(a.out)
        body, done = [], set(keys)
        blocks = {}
        cur = []
        for line in lines[2:]:
            cur.append(line)
            if line == "end":
                blocks[cur[0].split(" ")[1]] = cur
                cur = []
        for k in order:
            if k in blocks:
                body += blocks[k]
            elif k in kept and k not in done:
                body += kept[k]
        lines = lines[:2] + body
    with open(a.out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    if a.stats:
        with open(a.stats, "w") as f:
            json.dump(stats, f, indent=1)


if __name__ == "__main__":
    main()
