"""Outlines of block masks, their simplification, and the checks the wheel's drawing needs.

A mask is a boolean array (rows = y, columns = x); `x0`, `y0` are the block offsets of its [0, 0] from the target. Column
(i, j) is the block whose middle is (x0 + i, y0 + j), so it spans x0 + i - 0.5 .. x0 + i + 0.5: outlines run along the
blocks' edges, at half-block coordinates.
"""
import math

import numpy as np
from scipy import ndimage

# ---- masks -----------------------------------------------------------------------------------------------------------


def no_pinches(mask):
    """Fill one block of every 2 x 2 whose inside blocks touch only at a corner, so every outline is a simple loop."""
    m = mask.copy()
    for _ in range(8):
        a, b, c, d = m[:-1, :-1], m[:-1, 1:], m[1:, :-1], m[1:, 1:]
        p1 = a & d & ~b & ~c
        p2 = b & c & ~a & ~d
        if not p1.any() and not p2.any():
            break
        jj, ii = np.nonzero(p1)
        m[jj, ii + 1] = True  # (a and d inside: fill b, the top right)
        jj, ii = np.nonzero(p2)
        m[jj, ii] = True  # (b and c inside: fill a, the top left)
    return m


def components(mask, connectivity=1):
    st = ndimage.generate_binary_structure(2, connectivity)
    lab, n = ndimage.label(mask, structure=st)
    return lab, n


# ---- outlines ----------------------------------------------------------------------------------------------------------

_DIRS = {(1, 0): 0, (0, 1): 1, (-1, 0): 2, (0, -1): 3}


def loops(mask, x0, y0):
    """Every closed outline of the mask along the blocks' edges, as lists of corners (x, y) from the target (only the
    corners where it turns). Outer outlines run one way round, holes' the other (signed area > 0 for an outer one)."""
    m = np.pad(mask, 1)
    edges = {}
    # each inside block's four edges, interior kept on the same side; an edge two inside blocks share is not an outline
    jj, ii = np.nonzero(m)
    for j, i in zip(jj.tolist(), ii.tolist()):
        # corners as (i, j) of the padded grid's block edges: block (i, j) spans corners (i, j) .. (i + 1, j + 1)
        if not m[j - 1, i]:
            edges.setdefault((i + 1, j), []).append((i, j))  # top edge, running -x
        if not m[j + 1, i]:
            edges.setdefault((i, j + 1), []).append((i + 1, j + 1))  # bottom, +x
        if not m[j, i - 1]:
            edges.setdefault((i, j), []).append((i, j + 1))  # left, +y
        if not m[j, i + 1]:
            edges.setdefault((i + 1, j + 1), []).append((i + 1, j))  # right, -y
    out = []
    while edges:
        start = min(edges)
        lp = [start]
        prev = start
        at = edges[start].pop()
        if not edges[start]:
            del edges[start]
        while at != start:
            lp.append(at)
            outs = edges.get(at)
            if not outs:
                break
            if len(outs) > 1:
                # (a pinch: turn the same way every time, so the loops never cross)
                din = (at[0] - prev[0], at[1] - prev[1])
                def turn(nx):
                    d = (nx[0] - at[0], nx[1] - at[1])
                    return din[0] * d[1] - din[1] * d[0]
                outs.sort(key=turn)
            nxt = outs.pop()
            if not outs:
                del edges[at]
            prev, at = at, nxt
        # only the turning corners, in blocks from the target
        n = len(lp)
        pts = []
        for k in range(n):
            p, c, q = lp[k - 1], lp[k], lp[(k + 1) % n]
            if (c[0] - p[0]) * (q[1] - c[1]) - (c[1] - p[1]) * (q[0] - c[0]) != 0:
                pts.append((c[0] - 1 + x0 - 0.5, c[1] - 1 + y0 - 0.5))
        if len(pts) >= 3:
            out.append(pts)
    return out


def area(lp):
    s = 0.0
    for k in range(len(lp)):
        x1, y1 = lp[k - 1]
        x2, y2 = lp[k]
        s += x1 * y2 - x2 * y1
    return s / 2


def _dp(pts, tol):
    if len(pts) < 3:
        return pts
    (ax, ay), (bx, by) = pts[0], pts[-1]
    dx, dy = bx - ax, by - ay
    ln = math.hypot(dx, dy)
    best, bi = -1.0, 0
    for k in range(1, len(pts) - 1):
        px, py = pts[k]
        d = abs(dy * (px - ax) - dx * (py - ay)) / ln if ln > 0 else math.hypot(px - ax, py - ay)
        if d > best:
            best, bi = d, k
    if best <= tol:
        return [pts[0], pts[-1]]
    return _dp(pts[: bi + 1], tol)[:-1] + _dp(pts[bi:], tol)


def simplify(lp, tol):
    """Douglas-Peucker on a closed loop (split at its two points furthest apart); kept simple: the tolerance halved until
    the result does not cross itself."""
    if len(lp) <= 4 or tol <= 0:
        return lp
    a = 0
    b = max(range(len(lp)), key=lambda k: (lp[k][0] - lp[a][0]) ** 2 + (lp[k][1] - lp[a][1]) ** 2)
    a = max(range(len(lp)), key=lambda k: (lp[k][0] - lp[b][0]) ** 2 + (lp[k][1] - lp[b][1]) ** 2)
    i, j = sorted((a, b))
    t = tol
    while t > 0.05:
        one = _dp(lp[i : j + 1], t)
        two = _dp(lp[j:] + lp[: i + 1], t)
        out = one[:-1] + two[:-1]
        if len(out) >= 3 and simple(out):
            return out
        t /= 2
    return lp


def _cross(o, a, b):
    return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])


def _segx(p1, p2, p3, p4):
    d1, d2, d3, d4 = _cross(p3, p4, p1), _cross(p3, p4, p2), _cross(p1, p2, p3), _cross(p1, p2, p4)
    if ((d1 > 0 > d2) or (d1 < 0 < d2)) and ((d3 > 0 > d4) or (d3 < 0 < d4)):
        return True

    def on(p, q, r):
        return min(p[0], q[0]) - 1e-9 <= r[0] <= max(p[0], q[0]) + 1e-9 and min(p[1], q[1]) - 1e-9 <= r[1] <= max(p[1], q[1]) + 1e-9

    return (abs(d1) < 1e-9 and on(p3, p4, p1)) or (abs(d2) < 1e-9 and on(p3, p4, p2)) or (abs(d3) < 1e-9 and on(p1, p2, p3)) or (
        abs(d4) < 1e-9 and on(p1, p2, p4))


def simple(lp, closed=True):
    """True when the outline never crosses or touches itself and has no point twice."""
    n = len(lp)
    if n < 3 or len(set(lp)) != n:
        return False
    P = np.asarray(lp, float)
    A = P
    B = np.roll(P, -1, axis=0)
    if not closed:
        A, B = A[:-1], B[:-1]
    m = len(A)
    # (in blocks of rows, so a long loop never needs n x n at once)
    for r0 in range(0, m, 512):
        a1, b1 = A[r0 : r0 + 512, None, :], B[r0 : r0 + 512, None, :]
        a2, b2 = A[None, :, :], B[None, :, :]

        def cr(o, p, q):
            return (p[..., 0] - o[..., 0]) * (q[..., 1] - o[..., 1]) - (p[..., 1] - o[..., 1]) * (q[..., 0] - o[..., 0])

        d1, d2 = cr(a2, b2, a1), cr(a2, b2, b1)
        d3, d4 = cr(a1, b1, a2), cr(a1, b1, b2)
        proper = (((d1 > 1e-9) & (d2 < -1e-9)) | ((d1 < -1e-9) & (d2 > 1e-9))) & (((d3 > 1e-9) & (d4 < -1e-9)) | ((d3 < -1e-9) & (d4 > 1e-9)))

        def on(o, p, q, d):
            return (np.abs(d) <= 1e-9) & (np.minimum(o[..., 0], p[..., 0]) - 1e-9 <= q[..., 0]) & (q[..., 0] <= np.maximum(o[..., 0], p[..., 0]) + 1e-9) & (
                np.minimum(o[..., 1], p[..., 1]) - 1e-9 <= q[..., 1]) & (q[..., 1] <= np.maximum(o[..., 1], p[..., 1]) + 1e-9)

        touch = on(a2, b2, a1, d1) | on(a2, b2, b1, d2) | on(a1, b1, a2, d3) | on(a1, b1, b2, d4)
        hit = proper | touch
        i = np.arange(r0, min(r0 + 512, m))[:, None]
        j = np.arange(m)[None, :]
        adj = (j == i) | (j == i + 1) | (j == i - 1)
        if closed:
            adj |= ((i == 0) & (j == m - 1)) | ((i == m - 1) & (j == 0))
        if (hit & ~adj).any():
            return False
    return True


def thin(lp, tol=0.5):
    """Douglas-Peucker without the self-crossing check: a block-edge staircase made into its runs (for speed only)."""
    if len(lp) <= 8:
        return lp
    n = len(lp)
    a = 0
    b = max(range(n), key=lambda k: (lp[k][0] - lp[a][0]) ** 2 + (lp[k][1] - lp[a][1]) ** 2)
    i, j = sorted((a, b))
    import sys
    sys.setrecursionlimit(100000)
    out = _dp(lp[i : j + 1], tol)[:-1] + _dp(lp[j:] + lp[: i + 1], tol)[:-1]
    return out if len(out) >= 3 and simple(out) else lp


# ---- the wheel's projection (UplinkState.projectLine, Uplink's fan from the mean) --------------------------------------


def scale_in(d, ext):
    return 0.92 * math.sqrt(max(d, 0.0) / max(ext, 1.0))


def project(pts, closed, ext):
    """As the wheel projects a line: cut every 8 blocks (1 to 64 steps an edge), each point onto the square-root scale."""
    n = len(pts)
    out = []
    segs = n if closed else n - 1
    for k in range(segs):
        (ax, ay), (bx, by) = pts[k], pts[(k + 1) % n]
        steps = int(min(max(math.ceil(math.hypot(bx - ax, by - ay) / 8), 1), 64))
        for s in range(steps):
            t = s / steps
            out.append((ax + (bx - ax) * t, ay + (by - ay) * t))
    if not closed and n:
        out.append(pts[-1])
    res = []
    for x, y in out:
        d = math.hypot(x, y)
        if d < 1e-4:
            res.append((0.0, 0.0))
        else:
            k = scale_in(d, ext) / d
            res.append((x * k, y * k))
    return res


def fans_cleanly(pts, ext):
    """True when the wheel's fan from the shape's middle (the mean of its projected points) covers it without folding:
    every triangle turns the same way."""
    pr = project(pts, True, ext)
    pr = [(x / max(1.0, math.hypot(x, y)), y / max(1.0, math.hypot(x, y))) for x, y in pr]
    cx = sum(p[0] for p in pr) / len(pr)
    cy = sum(p[1] for p in pr) / len(pr)
    sgn = 0
    for k in range(len(pr)):
        a, b = pr[k], pr[(k + 1) % len(pr)]
        c = (a[0] - cx) * (b[1] - cy) - (a[1] - cy) * (b[0] - cx)
        if abs(c) < 1e-9:
            continue
        s = 1 if c > 0 else -1
        if sgn == 0:
            sgn = s
        elif s != sgn:
            return False
    return True


def cost(pts, closed, ext):
    """Points the wheel draws for this outline."""
    return len(project(pts, closed, ext))


# ---- pieces of a region (filled piece by piece, each fanned from its own middle) ---------------------------------------


def pieces(mask, x0, y0, ext, cell=4, run=16, span=0.4):
    """A mask cut into rectangles of whole cells (a cell inside when at least half its blocks are), a row of cells at a
    time, runs of at most `run` cells spanning at most `span` radians seen from the target, merged downwards while the
    same run continues; each must fan cleanly (else it is halved)."""
    d, w = mask.shape
    # cells aligned to the chunk grid's quarter (the target in its chunk's middle: chunk edges at -8 + 16 k)
    ox = (x0 + 8) % cell
    oy = (y0 + 8) % cell
    pad = np.pad(mask, ((oy, (cell - (d + oy) % cell) % cell), (ox, (cell - (w + ox) % cell) % cell)))
    cx0, cy0 = x0 - ox, y0 - oy
    g = pad.reshape(pad.shape[0] // cell, cell, pad.shape[1] // cell, cell).mean(axis=(1, 3)) >= 0.5
    rects = []
    open_runs = {}
    for j in range(g.shape[0]):
        row = g[j]
        runs = []
        i = 0
        while i < g.shape[1]:
            if not row[i]:
                i += 1
                continue
            a = i
            while i < g.shape[1] and row[i]:
                i += 1
            b = i  # [a, b)
            # cut into runs of at most `run` cells and `span` radians
            s = a
            while s < b:
                e = s + 1
                while e < b and e - s < run and _span(cx0 + s * cell - 0.5, cx0 + (e + 1) * cell - 0.5, cy0 + j * cell - 0.5, cy0 + (j + 1) * cell - 0.5) <= span:
                    e += 1
                runs.append((s, e))
                s = e
        nxt = {}
        for r in runs:
            if r in open_runs:
                j0 = open_runs.pop(r)
                # (no taller than wide by much, and within the span, or it is closed and a new one begun)
                if _span(cx0 + r[0] * cell - 0.5, cx0 + r[1] * cell - 0.5, cy0 + j0 * cell - 0.5, cy0 + (j + 1) * cell - 0.5) <= span and (j + 1 - j0) <= run:
                    nxt[r] = j0
                    continue
                rects.append((r[0], r[1], j0, j))
            nxt[r] = j
        for r, j0 in open_runs.items():
            rects.append((r[0], r[1], j0, j))
        open_runs = nxt
    for r, j0 in open_runs.items():
        rects.append((r[0], r[1], j0, g.shape[0]))
    out = []
    for a, b, j0, j1 in rects:
        xa, xb = cx0 + a * cell - 0.5, cx0 + b * cell - 0.5
        ya, yb = cy0 + j0 * cell - 0.5, cy0 + j1 * cell - 0.5
        out.append([(xa, ya), (xb, ya), (xb, yb), (xa, yb)])
    return out


def _span(xa, xb, ya, yb):
    c = [(xa, ya), (xb, ya), (xb, yb), (xa, yb)]
    if xa <= 0 <= xb and ya <= 0 <= yb:
        return math.pi * 2
    most = 0.0
    for p in c:
        for q in c:
            dp, dq = math.hypot(*p), math.hypot(*q)
            if dp < 1e-6 or dq < 1e-6:
                return math.pi * 2
            cs = (p[0] * q[0] + p[1] * q[1]) / (dp * dq)
            most = max(most, math.acos(max(-1.0, min(1.0, cs))))
    return most


# ---- simplifying as the wheel sees it ----------------------------------------------------------------------------------


def proj_pt(p, ext):
    d = math.hypot(*p)
    if d < 1e-4:
        return (0.0, 0.0)
    k = scale_in(d, ext) / d
    return (p[0] * k, p[1] * k)


def simplify_seen(lp, ext, tol):
    """Douglas-Peucker on a closed loop measured on the wheel's square-root scale (tol a share of the view's radius), the
    loop's own corners kept; halved until it does not cross itself."""
    if len(lp) <= 4:
        return lp
    pr = [proj_pt(p, ext) for p in lp]
    n = len(lp)
    a = 0
    b = max(range(n), key=lambda k: (pr[k][0] - pr[a][0]) ** 2 + (pr[k][1] - pr[a][1]) ** 2)
    a = max(range(n), key=lambda k: (pr[k][0] - pr[b][0]) ** 2 + (pr[k][1] - pr[b][1]) ** 2)
    i, j = sorted((a, b))
    idx = list(range(n))

    def dp(ids, t):
        if len(ids) < 3:
            return ids
        (ax, ay), (bx, by) = pr[ids[0]], pr[ids[-1]]
        dx, dy = bx - ax, by - ay
        ln = math.hypot(dx, dy)
        best, bi = -1.0, 0
        for q in range(1, len(ids) - 1):
            px, py = pr[ids[q]]
            dd = abs(dy * (px - ax) - dx * (py - ay)) / ln if ln > 0 else math.hypot(px - ax, py - ay)
            if dd > best:
                best, bi = dd, q
        if best <= t:
            return [ids[0], ids[-1]]
        return dp(ids[: bi + 1], t)[:-1] + dp(ids[bi:], t)

    t = tol
    while t > 1e-5:
        keep = dp(idx[i : j + 1], t)[:-1] + dp(idx[j:] + idx[: i + 1], t)[:-1]
        out = [lp[k] for k in keep]
        if len(out) >= 3 and simple(out):
            return out
        t /= 2
    return lp


# ---- convex pieces of a polygon with holes (ear clipping, then Hertel-Mehlhorn) -----------------------------------------


def _ccw(lp):
    return lp if area(lp) > 0 else lp[::-1]


def _cw(lp):
    return lp if area(lp) < 0 else lp[::-1]


def _seg_hits(a, b, polys, skip=()):
    for poly in polys:
        n = len(poly)
        for k in range(n):
            p, q = poly[k], poly[(k + 1) % n]
            if p in (a, b) or q in (a, b):
                continue
            if _segx(a, b, p, q):
                return True
    return False


def bridge(outer, holes):
    """One loop from an outer loop (anticlockwise) and its holes (clockwise), each hole joined to it by a cut both ways."""
    poly = _ccw(list(outer))
    hs = sorted((_cw(list(h)) for h in holes), key=lambda h: -max(p[0] for p in h))
    for h in hs:
        mi = max(range(len(h)), key=lambda k: (h[k][0], h[k][1]))
        m = h[mi]
        others = [poly] + [x for x in hs if x is not h]
        best = None
        for k, p in enumerate(poly):
            d = (p[0] - m[0]) ** 2 + (p[1] - m[1]) ** 2
            if best is not None and d >= best[0]:
                continue
            if _seg_hits(m, p, others + [h]):
                continue
            best = (d, k)
        if best is None:
            raise ValueError("no bridge for a hole")
        k = best[1]
        hole_seq = h[mi:] + h[: mi + 1]
        poly = poly[: k + 1] + hole_seq + poly[k:]
    return poly


def _in_tri(p, a, b, c):
    d1, d2, d3 = _cross(a, b, p), _cross(b, c, p), _cross(c, a, p)
    return d1 >= -1e-9 and d2 >= -1e-9 and d3 >= -1e-9


def triangulate(poly):
    """Ear clipping of a simple anticlockwise loop (repeated points allowed where it was bridged)."""
    v = list(range(len(poly)))
    tris = []
    guard = 0
    while len(v) > 3 and guard < 100000:
        guard += 1
        found = False
        n = len(v)
        for k in range(n):
            i0, i1, i2 = v[k - 1], v[k], v[(k + 1) % n]
            a, b, c = poly[i0], poly[i1], poly[i2]
            if _cross(a, b, c) <= 1e-9:
                continue
            ok = True
            for j in v:
                if j in (i0, i1, i2):
                    continue
                p = poly[j]
                if p in (a, b, c):
                    continue
                if _in_tri(p, a, b, c):
                    ok = False
                    break
            if ok:
                tris.append((i0, i1, i2))
                v.pop(k)
                found = True
                break
        if not found:
            # (only straight runs left: drop a point that turns nowhere)
            for k in range(len(v)):
                if abs(_cross(poly[v[k - 1]], poly[v[k]], poly[v[(k + 1) % len(v)]])) <= 1e-9:
                    v.pop(k)
                    found = True
                    break
            if not found:
                break
    if len(v) == 3 and _cross(poly[v[0]], poly[v[1]], poly[v[2]]) > 1e-9:
        tris.append(tuple(v))
    return [[poly[i] for i in t] for t in tris]


def _convex(lp):
    n = len(lp)
    for k in range(n):
        if _cross(lp[k - 1], lp[k], lp[(k + 1) % n]) < -1e-9:
            return False
    return True


MAX_PIECE = 400  # points: the most one drawn shape may have (the wheel's Pen takes 512)


def split_to_fan(p, ext, depth=0):
    """A piece as pieces that each fan cleanly on the wheel's scale: halved across its longest edge until they do."""
    if fans_cleanly(p, ext) or depth > 8:
        return [p]
    tris = triangulate(_ccw(list(p))) if len(p) > 3 else [list(p)]
    if len(tris) > 1:
        return [q for t in tris for q in split_to_fan(t, ext, depth + 1)]
    a, b, c = tris[0]
    # (the longest edge's middle to the corner across)
    e = max(((a, b, c), (b, c, a), (c, a, b)), key=lambda t: (t[0][0] - t[1][0]) ** 2 + (t[0][1] - t[1][1]) ** 2)
    m = ((e[0][0] + e[1][0]) / 2, (e[0][1] + e[1][1]) / 2)
    return split_to_fan([e[0], m, e[2]], ext, depth + 1) + split_to_fan([m, e[1], e[2]], ext, depth + 1)


def convex_pieces(outer, holes, ext):
    """The polygon cut into few pieces (an ear clipping merged while each stays simple and fans cleanly on the wheel's
    scale); a triangle that would not fan cleanly is split until it does."""
    tris = triangulate(bridge(outer, holes))
    tris = [q for t in tris for q in split_to_fan(t, ext)]
    pieces = {i: list(t) for i, t in enumerate(tris)}
    owner = {}
    for i, p in pieces.items():
        for k in range(len(p)):
            owner[(p[k], p[(k + 1) % len(p)])] = i
    for _ in range(6):
        before = len(pieces)
        _merge(pieces, owner, ext)
        if len(pieces) == before:
            break
    return list(pieces.values())


def _merge(pieces, owner, ext):
    """One pass of merging pieces over the edges they share, longest shared edge first, while the merged piece stays
    simple and fans cleanly from its middle on the wheel's scale (star-shaped there, not necessarily convex)."""
    diags = [e for e in owner if (e[1], e[0]) in owner and e < (e[1], e[0])]
    diags.sort(key=lambda e: -math.hypot(e[0][0] - e[1][0], e[0][1] - e[1][1]))
    for u, w in diags:
        a, b = owner.get((u, w)), owner.get((w, u))
        if a is None or b is None or a == b or a not in pieces or b not in pieces:
            continue
        pa, pb = pieces[a], pieces[b]
        ia = next((k for k in range(len(pa)) if pa[k] == u and pa[(k + 1) % len(pa)] == w), None)
        jb = next((q for q in range(len(pb)) if pb[q] == w and pb[(q + 1) % len(pb)] == u), None)
        if ia is None or jb is None:
            continue
        rest = [pb[(jb + 2 + t) % len(pb)] for t in range(len(pb) - 2)]
        cand = pa[: ia + 1] + rest + pa[ia + 1 :]
        cand = [cand[k] for k in range(len(cand)) if abs(_cross(cand[k - 1], cand[k], cand[(k + 1) % len(cand)])) > 1e-9]
        if len(cand) >= 3 and len(set(cand)) == len(cand) and cost(cand, True, ext) <= MAX_PIECE and fans_cleanly(cand, ext) and simple(cand):
            pieces[a] = cand
            del pieces[b]
            for k in range(len(cand)):
                owner[(cand[k], cand[(k + 1) % len(cand)])] = a


def hull(pts):
    """The convex hull, anticlockwise (Andrew's monotone chain)."""
    p = sorted(set(pts))
    if len(p) < 3:
        return p
    lo, hi = [], []
    for q in p:
        while len(lo) >= 2 and _cross(lo[-2], lo[-1], q) <= 0:
            lo.pop()
        lo.append(q)
    for q in reversed(p):
        while len(hi) >= 2 and _cross(hi[-2], hi[-1], q) <= 0:
            hi.pop()
        hi.append(q)
    return lo[:-1] + hi[:-1]
