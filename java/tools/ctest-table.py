#!/usr/bin/env python3
"""ctest-table.py PREFIX [LASER...]   The client strike tests' numbers as one Markdown table (the foundations report's columns).

Reads build/ctest/PREFIX-LASER/{frames.csv,ticks.csv,report.md,run.log (capped.sh's peak memory)},
as tools/ctest-sweep.sh leaves them. With no lasers, every PREFIX-* folder there. Columns: frame GPU p50/p95, strike passes GPU
p95, frame CPU p95, server tick p50/p95/p99/max (and mean), ticks over 20 ms, ticks over 50 ms, the first five strike ticks
(their sum and the longest: the strike's start), peak memory, PASS/FAIL, and the 1-minute load average before and after the run
(from PREFIX.sweep.txt). `--window A-B`: also the ticks over 20 ms from A to B s into the strike (the Nuke's wave: 11-15).
"""
import csv
import math
import os
import re
import sys

here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
base = os.path.join(here, "build", "ctest")


def q(s, f):
    # (the client test's own quantile: nearest rank on the sorted values)
    return s[min(len(s) - 1, int(math.floor(f * (len(s) - 1) + 0.5)))] if s else float("nan")


def col(path, name):
    try:
        with open(path) as f:
            return sorted(float(r[name]) for r in csv.DictReader(f) if r[name] not in ("", "NaN", "nan"))
    except (OSError, KeyError):
        return []


def ordered(path):
    try:
        with open(path) as f:
            return [float(r["ms"]) for r in csv.DictReader(f)]
    except (OSError, KeyError, ValueError):
        return []


def load(pre, laser):
    # (ctest.sh's own: as the game started and ended; else the sweep's, before it waited for its slot)
    try:
        lines = open(os.path.join(base, f"{pre}-{laser}", "load.txt")).read().split("\n")
        return " / ".join(l.split()[1] for l in lines if l.strip())
    except (OSError, IndexError):
        pass
    try:
        for line in open(os.path.join(base, f"{pre}.sweep.txt")):
            m = re.search(rf"sweep: {re.escape(pre)}-{re.escape(laser)} exit .*load average before: ([0-9.]+).*after: ([0-9.]+)", line)
            if m:
                found = f"{m.group(1)} / {m.group(2)}"
        return found
    except (OSError, UnboundLocalError):
        return ""


WINDOW = None


def row(pre, laser):
    d = os.path.join(base, f"{pre}-{laser}")
    seq = ordered(os.path.join(d, "ticks.csv"))
    first = seq[:5]
    start = f"{sum(first):.0f} / {max(first):.0f}" if first else ""
    win = ""
    if WINDOW:
        a, b = WINDOW
        w = seq[int(a * 20):int(b * 20)]
        win = f" {sum(1 for t in w if t > 20)} |"
    fr = os.path.join(d, "frames.csv")
    gpu, cpu, pas = col(fr, "gpu_ms"), col(fr, "cpu_ms"), col(fr, "pass_gpu_ms")
    ticks = col(os.path.join(d, "ticks.csv"), "ms")
    peak = ""
    try:
        m = re.findall(r"peak memory (\d+) MiB", open(os.path.join(d, "run.log"), errors="replace").read())
        peak = f"{int(m[-1]) / 1024:.1f} GB" if m else ""
    except OSError:
        pass
    verdict = "no report"
    try:
        rep = open(os.path.join(d, "report.md")).read()
        verdict = "PASS" if re.search(r"^PASS$", rep, re.M) else "FAIL"
    except OSError:
        pass
    if not ticks:
        return f"| {laser} | | | | | | | |{win} | {peak} | {verdict} | {load(pre, laser)} |"
    mean = sum(ticks) / len(ticks)
    over20 = sum(1 for t in ticks if t > 20)
    over50 = sum(1 for t in ticks if t > 50)
    return (f"| {laser} | {q(gpu, .5):.2f} / {q(gpu, .95):.2f} | {q(pas, .95):.2f} | {q(cpu, .95):.2f} | "
            f"{q(ticks, .5):.1f} / {q(ticks, .95):.1f} / {q(ticks, .99):.1f} / {ticks[-1]:.1f} | {mean:.1f} | {over20} | {over50} |{win} "
            f"{start} | {peak} | {verdict} | {load(pre, laser)} |")


def main():
    global WINDOW
    args = sys.argv[1:]
    if args and args[0] == "--window":
        a, b = args[1].split("-")
        WINDOW = (float(a), float(b))
        args = args[2:]
    pre = args[0]
    lasers = args[1:] or sorted(n[len(pre) + 1:] for n in os.listdir(base) if n.startswith(pre + "-") and os.path.isdir(os.path.join(base, n)))
    wh = f" ticks > 20 ms, {WINDOW[0]:g}-{WINDOW[1]:g} s |" if WINDOW else ""
    print("| | frame GPU p50/p95 ms | strike passes GPU p95 | frame CPU p95 | server tick p50/p95/p99/max | tick mean | ticks > 20 ms | ticks > 50 ms |"
          + wh + " first 5 ticks sum / max | peak memory | result | load before / after |")
    print("|---|---|---|---|---|---|---|---|" + ("---|" if WINDOW else "") + "---|---|---|---|")
    for l in lasers:
        print(row(pre, l))


if __name__ == "__main__":
    main()
