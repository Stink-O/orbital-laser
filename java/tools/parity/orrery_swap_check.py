#!/usr/bin/env python3
"""The Orrery's swap against Horizon's dump, beyond what compare.py's counted lines say (job A2; run after `compare.py orrery --java`).

    python3 tools/parity/orrery_swap_check.py [scenario ...]        # near far close rider core by default

What the landing simulation (OrSim, job A3) does changes the swap's edits only at the columns it edited, and what it bites out of an
island is missing from the stamp. It is ported (OrLanding), and these checks are how that was held beyond compare.py's counted lines (they
also tell, should the walk go wrong, whether the damage is only where it works): per scenario,
  - every run of the old land's removal, the craters and the burnt ring (35.27 to 35.745 s) that differs is in a column the Rust's walk edited
    (a run of an edit between 4.2 s and the swap);
  - each island's stamp in Horizon's dump (the edits at 35.73 + 0.004 k s, island k // 6) is a subset of Java's (same block at the same
    place), island 0's equal; a difference would be what the simulation bit off (at most ~1,200 blocks an island);
  - the star's and the wreck's edits (36.2 to 37.2 s) are equal run for run.
With the landing simulation in, all of these differences are 0 (measured: near far close rider core) and the first two lines say so. Exit status 1 when a differing run lies
outside the walk's columns, or a stamp of Horizon's holds a block Java's does not.
"""
import collections, gzip, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.dirname(os.path.dirname(HERE))
T0 = 35.28  # OR_T_SWAP - SWAP_LEAD


def rd(path):
    for p in (path, path + ".gz"):
        if os.path.exists(p):
            return [l for l in (gzip.open if p.endswith(".gz") else open)(p, "rt").read().splitlines() if not l.startswith("#")]
    sys.exit(f"missing {path}")


def runs(lines):
    out = collections.defaultdict(list)
    for l in lines:
        if l.startswith("run "):
            p = l.split(" ")
            out[p[1]].append((int(p[2]), int(p[3]), int(p[4]), int(p[5]), p[6], p[7], p[8]))
    return out


def stamp_blocks(lines):
    out = {}
    for l in lines:
        if not l.startswith("run "):
            continue
        p = l.split(" ")
        t = float(p[1])
        k = round((t - (T0 + 0.45)) / 0.004)
        if abs(t - (T0 + 0.45 + 0.004 * k)) > 0.0003 or not 0 <= k < 108:
            continue
        x, z, y0, y1 = int(p[2]), int(p[3]), int(p[4]), int(p[5])
        d = out.setdefault(k // 6, {})
        for y in range(y0, y1 + 1):
            d[(x, z, y)] = p[7]
    return out


def check(sc):
    r = rd(os.path.join(HERE, f"rust-orrery-{sc}.txt"))
    j = rd(os.path.join(JAVA, "build", "parity", f"java-orrery-{sc}.txt"))
    R, J = runs(r), runs(j)
    walk = {(x, z) for t, v in R.items() if 4.2 <= float(t) < T0 - 0.01 for x, z, *_ in v}
    bad = 0
    print(f"== {sc}: the Rust's walk edited {len(walk)} columns")
    for name, a, b in (("old land out, craters, burnt ring", T0 - 0.01, 35.745), ("star and wreck", 36.2, 37.2)):
        only_r, only_j = collections.Counter(), collections.Counter()
        for t in set(R) | set(J):
            if a <= float(t) < b:
                cr, cj = collections.Counter(R.get(t, [])), collections.Counter(J.get(t, []))
                for k, v in (cr - cj).items():
                    only_r[(t,) + k] += v
                for k, v in (cj - cr).items():
                    only_j[(t,) + k] += v
        out_r = sum(v for k, v in only_r.items() if (k[1], k[2]) not in walk)
        out_j = sum(v for k, v in only_j.items() if (k[1], k[2]) not in walk)
        print(f"  {name}: only in rust {sum(only_r.values())}, only in java {sum(only_j.values())}; outside the walk's columns: {out_r} / {out_j}")
        bad += out_r + out_j if name.startswith("old") else sum(only_r.values()) + sum(only_j.values())
    SR, SJ = stamp_blocks(r), stamp_blocks(j)
    for i in range(18):
        a, b = SR.get(i, {}), SJ.get(i, {})
        missing = sum(1 for k, v in a.items() if b.get(k) != v)
        extra = len(b) - len(a) + missing
        print(f"  island {i:2}: rust {len(a):6} blocks, java {len(b):6}; rust's not in java's {missing}; java's extra {extra}")
        bad += missing
    return bad


if __name__ == "__main__":
    scens = sys.argv[1:] or ["near", "far", "close", "rider", "core"]
    sys.exit(1 if sum(check(s) for s in scens) else 0)
