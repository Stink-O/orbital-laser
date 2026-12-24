#!/usr/bin/env python3
"""load-table.py PROBE...   The table of tools/sweep/load-driver.sh's runs (client/LoadProbe's file): for each stage how long it
took, its frames' median, p95 and longest, how much of it frames over 50 ms took, what the render thread was in during the longest,
the cores busy (all, the builder's, the background pool's most), the pool's longest queue and the least memory free."""
import re, sys

def load(path):
    f, s, m = [], [], []
    for line in open(path):
        p = line.rstrip("\n").split("\t")
        if p[0] == "F" and len(p) > 3: f.append((float(p[1]), float(p[2]), p[3]))
        elif p[0] == "S" and len(p) > 4: s.append((float(p[1]), p[2], p[3], int(p[4])))
        elif p[0] == "M": m.append((float(p[1]), p[2]))
    return f, s, m

def cores(text, name):
    r = re.search(r"(?:^| )" + name + r"=([\d.]+)", text)
    return float(r.group(1)) if r else 0.0

for path in sys.argv[1:]:
    f, s, m = load(path)
    print(f"\n{path}\n{'stage':18}{'s':>6}{'frames':>7}{'p50':>6}{'p95':>7}{'longest':>8}{'>50ms s':>8} |{'cores':>6}{'builder':>8}{'pool':>6}{'queue':>6}{'free GB':>8} | in the longest frame")
    for (t0, name), (t1, _) in zip(m, m[1:]):
        fr = [x for x in f if t0 < x[0] <= t1]
        sa = [x for x in s if t0 < x[0] <= t1]
        if not fr: continue
        n = sorted(x[1] for x in fr); top = max(fr, key=lambda x: x[1])
        mean = lambda k: sum(cores(x[1], k) for x in sa) / max(1, len(sa))
        act = max((int(re.search(r"act (\d+)", x[2]).group(1)) for x in sa if "act" in x[2]), default=0)
        q = max((sum(map(int, re.search(r"queued (\d+) sub (\d+)", x[2]).groups())) for x in sa if "queued" in x[2]), default=0)
        print(f"{name:18}{(t1-t0)/1e3:6.1f}{len(n):7}{n[len(n)//2]:6.1f}{n[int(len(n)*.95)]:7.1f}{n[-1]:8.0f}{sum(x for x in n if x > 50)/1e3:8.2f} |"
              f"{mean('all'):6.1f}{mean('builder'):8.1f}{act:6}{q:6}{min((x[3] for x in sa), default=0)/1024:8.1f} | {top[2][:110]}")
        for x in sorted(fr, key=lambda x: -x[1])[1:4]:
            if x[1] > 100: print(f"{'':18}{'':34}{x[1]:8.0f}   {'':44} {x[2][:110]}")
