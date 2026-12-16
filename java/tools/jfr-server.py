#!/usr/bin/env python3
"""jfr-server.py RUN_DIR... : where the server thread's time went, from a client test's JFR profile (ctest.sh ... jfr=1).

For each run folder (build/ctest/NAME), reads recording.jfr (through `jfr print --stack-depth 64`) and prints the share of the
"Server thread" samples under: vanilla simulating chunks (ServerChunkCache.tickChunks: random ticks, fluid and block ticks,
spawning), entities (EntityTickList), the mod's tick (Strike.tickAll), and inside it the plans' commands (Strike.run), the block
edits (BlockEdits.tick) and the column reads (Columns.tick), the chunk system (DistanceManager, ChunkMap.tick), and saving.
    tools/jfr-server.py build/ctest/sweep-nuke build/ctest/after-nuke
    tools/jfr-server.py --top 12 build/ctest/sweep-nuke       # also the commonest leaf frames
"""
import re
import subprocess
import sys
from collections import Counter

PARTS = [
    ("chunks sim", "ServerChunkCache.tickChunks"),
    ("entities", "EntityTickList.forEach"),
    ("mod", "Strike.tickAll"),
    ("  commands", "Strike.run"),
    ("  stages", "Strike.add"),
    ("  edits", "BlockEdits.tick"),
    ("  reads", "Columns.tick"),
    ("tickets", "DistanceManager.runAllUpdates"),
    ("chunk map", "ChunkMap.tick"),
    ("saving", "ChunkMap.saveAllChunks"),
]


def short(f):
    f = re.sub(r"\(.*", "", f)
    p = f.split(".")
    return p[-2] + "." + p[-1] if len(p) > 1 else f


def samples(path):
    out = subprocess.run(["jfr", "print", "--stack-depth", "64", "--events", "jdk.ExecutionSample", path],
                         capture_output=True, text=True).stdout
    cur, frames = None, []
    for line in out.splitlines():
        if line.startswith("jdk.ExecutionSample"):
            if cur == "Server thread":
                yield frames
            cur, frames = None, []
            continue
        m = re.match(r'\s*sampledThread = "([^"]+)"', line)
        if m:
            cur = m.group(1)
        elif re.match(r"\s+[\w$.<>]+\(.*line:", line):
            frames.append(short(re.sub(r"\s+line:.*", "", line.strip())))
    if cur == "Server thread":
        yield frames


def main():
    args = sys.argv[1:]
    top = 0
    if args and args[0] == "--top":
        top, args = int(args[1]), args[2:]
    print("| run | samples | " + " | ".join(n.strip() for n, _ in PARTS) + " |")
    print("|---|---|" + "---|" * len(PARTS))
    leaves = {}
    for d in args:
        n, c, lf = 0, Counter(), Counter()
        for fr in samples(d.rstrip("/") + "/recording.jfr"):
            n += 1
            if fr:
                lf[fr[0]] += 1
            for name, key in PARTS:
                if any(key in f for f in fr):
                    c[name] += 1
        leaves[d] = (n, lf)
        print(f"| {d.rstrip('/').split('/')[-1]} | {n} | " + " | ".join(f"{100 * c[k] / max(n, 1):.0f}%" for k, _ in PARTS) + " |")
    for d, (n, lf) in leaves.items():
        if top:
            print(f"\n{d}: top frames")
            for f, k in lf.most_common(top):
                print(f"  {100 * k / max(n, 1):5.1f}% {f}")


if __name__ == "__main__":
    main()
