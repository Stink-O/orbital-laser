#!/usr/bin/env python3
"""land-diff.py A.bin B.bin : how two server game test runs' land differ, column by column.

The server game test writes build/tests/land-LASER.bin (StrikeRun.writeLand): each column's hash of its blocks before and after
the strike. This prints how many columns differ after the strike between two runs (and before it, which should be none: the
same test land), in rings of 20 blocks round the target. Copy a run's build/tests aside before the next run deletes it.
    tools/land-diff.py /tmp/before/land-nuke.bin build/tests/land-nuke.bin
"""
import math
import struct
import sys


def load(path):
    data = open(path, "rb").read()
    w, d, x0, z0, cx, cz = struct.unpack_from("<6i", data, 0)
    n = w * d
    before = struct.unpack_from("<%di" % n, data, 24)
    after = struct.unpack_from("<%di" % n, data, 24 + 4 * n)
    return (w, d, x0, z0, cx, cz), before, after


def main():
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(2)
    ha, ba, aa = load(sys.argv[1])
    hb, bb, ab = load(sys.argv[2])
    if ha != hb:
        print("different lands:", ha, hb)
        sys.exit(1)
    w, d, x0, z0, cx, cz = ha
    pre = sum(1 for i in range(w * d) if ba[i] != bb[i])
    rings = {}
    changed = 0
    for j in range(d):
        for i in range(w):
            k = i + j * w
            if aa[k] != ab[k]:
                r = int(math.hypot(x0 + i - cx, z0 + j - cz) // 20) * 20
                rings[r] = rings.get(r, 0) + 1
            if ab[k] != bb[k]:
                changed += 1
    diff = sum(rings.values())
    print(f"columns: {w * d}; changed by the strike (B): {changed}; differing before the strike: {pre}; differing after: {diff}")
    for r in sorted(rings):
        print(f"  {r:4d}-{r + 20:<4d} {rings[r]}")
    sys.exit(0 if diff == 0 and pre == 0 else 1)


if __name__ == "__main__":
    main()
