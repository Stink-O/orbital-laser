"""Reading a measured land (footprint-LASER.bin.gz, written by the game test's Footprint.java) and classing its columns.

Coordinates: the target at (0, 0), x east, y south (the world's z), the player due south: the target view's own frame
(diagram.rs: +y towards the player, +x to their right as they face the target).
"""
import gzip
import struct
from dataclasses import dataclass

import numpy as np

# column classes, in order of precedence
UNTOUCHED, CHANGED, FLATTENED, RAISED, CRATER = 0, 1, 2, 3, 4
NAMES = ["untouched", "changed", "flattened", "raised", "crater"]

# thresholds (blocks)
CRATER_DROP = 3  # the ground lowered this much or more
RAISE = 2  # the ground raised this much or more
TALL = 4  # something standing this high over the ground (a tree, its crown)
LOW = 2  # what stands no higher than this after the strike counts as flattened (a felled trunk lying, a stump)


@dataclass
class Land:
    key: str
    w: int
    d: int
    x0: int  # the land's corner from the target
    z0: int
    gy: int  # the target's ground y
    min_y: int
    player: tuple
    seed: int
    before: np.ndarray  # (d, w, 5): ground, stand, fluid, block id, flags
    after: np.ndarray
    palette: list

    def xs(self):
        return np.arange(self.w) + self.x0

    def zs(self):
        return np.arange(self.d) + self.z0

    def grid(self):
        """Each column's (x, y) from the target, and its distance."""
        x, y = np.meshgrid(self.xs(), self.zs())
        return x, y, np.hypot(x, y)


def read(path, key):
    with gzip.open(path, "rb") as f:
        data = f.read()
    if data[:4] != b"OFP1":
        raise ValueError(f"{path}: not a footprint file")
    w, d, x0, z0, gy, min_y, pdx, pdz, seed = struct.unpack(">9i", data[4:40])
    n = w * d * 5
    off = 40
    before = np.frombuffer(data, dtype=">i4", count=n, offset=off).astype(np.int32).reshape(d, w, 5)
    off += 4 * n
    after = np.frombuffer(data, dtype=">i4", count=n, offset=off).astype(np.int32).reshape(d, w, 5)
    off += 4 * n
    (count,) = struct.unpack(">i", data[off : off + 4])
    off += 4
    palette = []
    for _ in range(count):
        (ln,) = struct.unpack(">H", data[off : off + 2])
        off += 2
        palette.append(data[off : off + ln].decode("utf-8"))
        off += ln
    return Land(key, w, d, x0, z0, gy, min_y, (pdx, pdz), seed, before, after, palette)


def classify(land):
    """Each column's class (CRATER, RAISED, FLATTENED, CHANGED, UNTOUCHED), and the arrays it was decided from."""
    b, a = land.before, land.after
    gb, ga = b[..., 0], a[..., 0]
    drop = gb - ga
    tall_b = (b[..., 1] - gb) >= TALL
    low_a = (a[..., 1] - ga) <= LOW
    crater = drop >= CRATER_DROP
    raised = (-drop) >= RAISE
    flattened = tall_b & low_a
    changed = (b[..., 3] != a[..., 3]) | (b[..., 4] != a[..., 4]) | (b[..., 1] != a[..., 1]) | (b[..., 2] != a[..., 2]) | (drop != 0)
    # (grass dying to dirt under a tree's crown while the land settles is the game's own doing, not the strike's: a column
    # where that is all that changed is left untouched)
    pal = land.palette
    grass, dirt = (pal.index(n) if n in pal else -1 for n in ("minecraft:grass_block", "minecraft:dirt"))
    decay = (b[..., 3] == grass) & (a[..., 3] == dirt) & (b[..., 4] == a[..., 4]) & (b[..., 1] == a[..., 1]) & (b[..., 2] == a[..., 2]) & (drop == 0)
    changed &= ~decay
    cls = np.full(gb.shape, UNTOUCHED, np.int8)
    cls[changed] = CHANGED
    cls[flattened] = FLATTENED
    cls[raised] = RAISED
    cls[crater] = CRATER
    return cls, dict(drop=drop, tall_b=tall_b, low_a=low_a, changed=changed)
