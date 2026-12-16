#!/usr/bin/env python3
"""jfr_strikes.py REC.jfr|SAMPLES.txt LOG [TOPN] [laser...]: where the server thread's time went during each strike of a server game
test run, from a Java Flight Recorder recording. Run the test with the strike windows printed and a recording:

    ./gradlew runGameTest -Porbital.test.tickprint=45 -Pjfr=NAME      (build/NAME.jfr; LOG = the run's console output)

For each laser's RUN window (the test's "phase RUN/SETTLE from epoch ms" lines) it counts the server thread's execution samples by
the first matching bucket (the save probe, the leftover sweep, the chunk finishes, the edits, the strike's commands and stages, the
vanilla entity and chunk ticks...) and lists the top frames. A text dump (`jfr print --events jdk.ExecutionSample --stack-depth 96
REC > SAMPLES.txt`) can be passed instead of the recording to read it once. The default sampling (20 ms) gives ~50 samples a second
of server work: enough for a strike's whole time, not for one tick (`-Pgamejvm=-XX:StartFlightRecording=...,jdk.ExecutionSample#period=1ms`
gives more, and slows every tick). docs/round-2026-12-05-prerelease/ticks.md.
"""
import subprocess, sys, re, datetime, collections

rec, log = sys.argv[1], sys.argv[2]
topn = int(sys.argv[3]) if len(sys.argv) > 3 else 25
only = set(sys.argv[4:])
BUCKETS = [
    ("save", "ServerLevel.save"),
    ("leftovers", "dev.orbital.world.Leftovers"),
    ("finish flush", "FinishBatch.flush"),
    ("edits (other)", "dev.orbital.world.BlockEdits.tick"),
    ("debris", "dev.orbital.debris"),
    ("strike commands", "dev.orbital.Strike.run"),
    ("strike stages/other", "dev.orbital.Strike.tickAll"),
    ("cmdlight", "CmdLight"),
    ("test harness", "dev.orbital.test."),
    ("entities", "ServerLevel.tickNonPassenger"),
    ("chunk tick", "ServerChunkCache.tickChunks"),
    ("chunkmap/load", "ServerChunkCache.tick"),
    ("connection", "tickConnection"),
    ("other level tick", "ServerLevel.tick"),
    ("server other", "MinecraftServer"),
]
win = {}
for line in open(log, errors="replace"):
    m = re.search(r'\] (\w+): phase (RUN|SETTLE) from epoch ms (\d+)', line)
    if m:
        win.setdefault(m.group(1), {})[m.group(2)] = int(m.group(3))
wins = [(k, v["RUN"], v.get("SETTLE", 10**15)) for k, v in win.items() if "RUN" in v and (not only or k in only)]
out = open(rec).read() if rec.endswith(".txt") else subprocess.run(["jfr", "print", "--events", "jdk.ExecutionSample", "--stack-depth", "96", rec], capture_output=True, text=True).stdout
res = {k: (collections.Counter(), collections.Counter(), [0]) for k, _, _ in wins}
for block in out.split("\njdk.")[1:]:
    if '"Server thread"' not in block:
        continue
    m = re.search(r'startTime = (\d+):(\d+):(\d+)\.(\d+) \((\d+)-(\d+)-(\d+)\)', block)
    h, mi, s, ms, y, mo, d = map(int, m.groups())
    t = datetime.datetime(y, mo, d, h, mi, s, ms * 1000).timestamp() * 1000
    hit = None
    for k, a, b in wins:
        if a <= t <= b:
            hit = k
            break
    if hit is None:
        continue
    bk, inc, n = res[hit]
    n[0] += 1
    frames = [re.sub(r'\(.*', '', f) for f in re.findall(r'^\s+(\S.*?)\s+line:', block, re.M)]
    stack = "\n".join(frames)
    for name, pat in BUCKETS:
        if pat in stack:
            bk[name] += 1
            break
    else:
        bk["(none)"] += 1
    seen = set()
    for f in frames:
        if f not in seen and (f.startswith("dev.orbital") or f.startswith("net.minecraft")):
            seen.add(f)
            inc[f] += 1
for k, a, b in wins:
    bk, inc, n = res[k]
    print(f"=== {k}: {n[0]} samples over {(b - a) / 1000:.1f} s wall")
    for name, v in bk.most_common():
        print(f"  {v:6d} {100 * v / max(n[0], 1):5.1f}% {name}")
    print("  -- inclusive")
    for f, c in inc.most_common(topn):
        print(f"  {c:6d} {f}")
