#!/usr/bin/env python3
"""Writes the synthetic land both parity sides read: land.txt.gz.

Rolling ground with grass and dirt, oak and spruce trees with leaves, a pond, a patch of lava, a few loose plants.
Format, one column a line:  x z top y:block y:block ...
`top` is the column's WORLD_SURFACE height (one above its highest block that is not air). Each `y:block` starts a run
of that block, going up to the next run's start (and, for the last one, to top - 1). Under the first run it is stone,
from `top` up it is air. Columns not in the file are not loaded. Deterministic: no random module.
"""
import gzip, math, os, sys

X0, X1, Z0, Z1 = -118, 138, -130, 124   # the small land: around the target (10, -3), a little past the Payload's 120-block read
BIG = (-492, 512, -505, 499)             # the big land (--big): square 502 round the target, past the Nuke's 480-block flash reads
# the village land (--village): the Hurricane's read (180 round the target) less its west edge (x < -150 is not loaded: its late reads), with
# six houses (the Rust tests' village, moved to the target) among the trees
VILLAGE = (-150, 200, -185, 180)
HOUSES = [  # (x0, z0, width, depth, wall)
    (58, 3, 7, 9, "minecraft:oak_planks"), (-20, 59, 9, 7, "minecraft:cobblestone"), (90, -69, 7, 7, "minecraft:spruce_planks"),
    (-94, -39, 11, 7, "minecraft:oak_planks"), (24, -127, 7, 9, "minecraft:cobblestone"), (128, 53, 9, 9, "minecraft:birch_planks"),
]


def h(x, z, salt):
    v = (x * 73856093) ^ (z * 19349663) ^ (salt * 83492791)
    v &= 0xFFFFFFFF
    v ^= v >> 15
    v = (v * 0x2C1B3C6D) & 0xFFFFFFFF
    v ^= v >> 12
    v = (v * 0x297A2D39) & 0xFFFFFFFF
    v ^= v >> 15
    return v / 4294967296.0


def ground(x, z):
    return round(64 + 5.0 * math.sin(x * 0.03) * math.cos(z * 0.025) + 3.0 * math.sin((x + z) * 0.07))


POND = (-40, 30, 7)
LAVA = (52, -38, 4)


def in_disc(x, z, d):
    return (x - d[0]) ** 2 + (z - d[1]) ** 2 <= d[2] ** 2


def house_stack(i, j, w, d, wall):
    """The blocks of a house's column (i, j) from the floor up (the Rust tests' village): a floor, walls with corner logs, a door, glass
    panes, a roof of stairs round its edge and slabs over it, a chest and torches inside."""
    edge = i == 0 or j == 0 or i == w - 1 or j == d - 1
    corner = (i == 0 or i == w - 1) and (j == 0 or j == d - 1)
    roof = "minecraft:oak_stairs" if edge else "minecraft:oak_slab"
    air = "minecraft:air"
    if not edge:
        v = ["minecraft:oak_planks", air, air, air, air, roof]
        if (i, j) == (1, 1):
            v[1] = "minecraft:chest"
        elif (i, j) == (w - 2, d - 2):
            v[1] = "minecraft:torch"
        elif (i, j) == (1, d // 2):
            v[3] = "minecraft:wall_torch"
        return v
    if corner:
        return ["minecraft:cobblestone"] + ["minecraft:oak_log"] * 4 + [roof]
    if j == 0 and i == w // 2:
        return ["minecraft:cobblestone", "minecraft:oak_door", "minecraft:oak_door", wall, wall, roof]
    if (i + j) % 2 == 0:
        return ["minecraft:cobblestone", wall, "minecraft:glass_pane", wall, wall, roof]
    return ["minecraft:cobblestone", wall, wall, wall, wall, roof]


def main(out, bounds=None, village=False):
    global X0, X1, Z0, Z1
    if bounds:
        X0, X1, Z0, Z1 = bounds
    blocks = {}  # (x, y, z) -> name; only what stands over the ground column's own layers
    g = {}
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            g[(x, z)] = ground(x, z)

    foot = set()
    houses = []
    if village:
        for x0, z0, w, d, wall in HOUSES:
            base = g[(x0 + w // 2, z0 + d // 2)]
            houses.append((x0, z0, w, d, wall, base))
            for x in range(x0 - 3, x0 + w + 3):
                for z in range(z0 - 3, z0 + d + 3):
                    foot.add((x, z))
                    if x0 <= x < x0 + w and z0 <= z < z0 + d:
                        g[(x, z)] = base  # (flat under the house)

    def put(x, y, z, name, keep=False):
        if (x, z) in g and (keep or (x, y, z) not in blocks):
            blocks[(x, y, z)] = name

    trees = []
    for x in range(X0 + 4, X1 - 3):
        for z in range(Z0 + 4, Z1 - 3):
            if in_disc(x, z, (POND[0], POND[1], POND[2] + 3)) or in_disc(x, z, (LAVA[0], LAVA[1], LAVA[2] + 3)) or (x, z) in foot:
                continue
            r = h(x, z, 5)
            if r < 0.012:
                trees.append((x, z, "oak", 4 + int(h(x, z, 6) * 3)))
            elif r < 0.020:
                trees.append((x, z, "spruce", 6 + int(h(x, z, 7) * 5)))
    # (trees no closer than 3 apart, so crowns overlap only a little)
    kept = []
    for t in trees:
        if all(abs(t[0] - k[0]) + abs(t[1] - k[1]) > 4 for k in kept):
            kept.append(t)
    for x, z, kind, hgt in kept:
        y0 = g[(x, z)] + 1
        for y in range(y0, y0 + hgt):
            put(x, y, z, f"minecraft:{kind}_log", True)
        if kind == "oak":
            for dy in range(-2, 2):
                rr = 2 if dy < 1 else 1
                for dx in range(-rr, rr + 1):
                    for dz in range(-rr, rr + 1):
                        if abs(dx) == rr and abs(dz) == rr and h(x + dx, z + dz, 8) < 0.5:
                            continue
                        if dx == 0 and dz == 0 and dy < 0:
                            continue
                        put(x + dx, y0 + hgt - 1 + dy, z + dz, "minecraft:oak_leaves")
            put(x, y0 + hgt, z, "minecraft:oak_leaves")
        else:
            for k in range(0, hgt - 1):
                rr = min(3, 1 + (hgt - 2 - k) // 2)
                y = y0 + 2 + k
                for dx in range(-rr, rr + 1):
                    for dz in range(-rr, rr + 1):
                        if (dx or dz) and abs(dx) + abs(dz) <= rr + 1:
                            put(x + dx, y, z + dz, "minecraft:spruce_leaves")
            put(x, y0 + hgt, z, "minecraft:spruce_leaves")
            put(x, y0 + hgt + 1, z, "minecraft:spruce_leaves")
    treecol = {(x, z) for x, z, _, _ in kept}
    for x0, z0, w, d, wall, base in houses:
        for i in range(w):
            for j in range(d):
                for k, n in enumerate(house_stack(i, j, w, d, wall)):
                    if n != "minecraft:air":
                        put(x0 + i, base + 1 + k, z0 + j, n, True)

    lines = []
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            gg = g[(x, z)]
            col = {}
            for y in range(gg - 4, gg):
                col[y] = "minecraft:dirt" if y >= gg - 3 else "minecraft:stone"
            top_block = "minecraft:grass_block"
            r = h(x, z, 1)
            if in_disc(x, z, (POND[0], POND[1], POND[2] + 2)):
                top_block = "minecraft:sand"
            elif (x // 9 + z // 11) % 5 == 0 and r < 0.5:
                top_block = "minecraft:gravel"
            elif village and any(x0 <= x < x0 + w and z0 <= z < z0 + d for x0, z0, w, d, _, _ in houses):
                top_block = "minecraft:dirt"
            elif (x, z) in treecol and h(x, z, 2) < 0.5:
                top_block = "minecraft:podzol"
            elif r > 0.97:
                top_block = "minecraft:dirt"
            col[gg] = top_block
            if in_disc(x, z, POND):
                # water to the ground's own height, the bed 3 down
                for y in range(gg - 3, gg + 1):
                    col[y] = "minecraft:water" if y >= gg - 2 else "minecraft:sand"
                col[gg - 3] = "minecraft:sand"
            elif in_disc(x, z, LAVA):
                for y in range(gg - 2, gg + 1):
                    col[y] = "minecraft:lava"
            else:
                p = h(x, z, 3)
                if (x, z) not in treecol and top_block != "minecraft:gravel" and (x, z) not in foot:
                    if p < 0.05:
                        col[gg + 1] = "minecraft:short_grass"
                    elif p < 0.065:
                        col[gg + 1] = "minecraft:poppy"
                    elif p < 0.075:
                        col[gg + 1] = "minecraft:fern"
                    elif p < 0.082:
                        col[gg + 1] = "minecraft:tall_grass"
                        col[gg + 2] = "minecraft:tall_grass"
                    elif p < 0.085:
                        col[gg + 1] = "minecraft:dead_bush"
            lines.append((x, z, col))
    # (trees and leaves over the columns)
    by_col = {}
    for (x, y, z), n in blocks.items():
        by_col.setdefault((x, z), {})[y] = n
    rows = []
    for x, z, col in lines:
        for y, n in by_col.get((x, z), {}).items():
            col[y] = n
        top = max(y for y, n in col.items() if n != "minecraft:air") + 1
        runs = []
        prev = None
        for y in range(min(col), top):
            n = col.get(y, "minecraft:air")
            if n != prev:
                runs.append(f"{y}:{n}")
                prev = n
        rows.append(f"{x} {z} {top} " + " ".join(runs))
    with gzip.GzipFile(out, "wb", mtime=0) as f:
        f.write(("\n".join(rows) + "\n").encode())
    print(f"{len(rows)} columns, {len(kept)} trees -> {out}")


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    if "--village" in sys.argv:
        main(os.path.join(here, "land-village.txt.gz"), VILLAGE, True)
    elif "--big" in sys.argv:
        main(os.path.join(here, "land-big.txt.gz"), BIG)
    else:
        main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(here, "land.txt.gz"))
