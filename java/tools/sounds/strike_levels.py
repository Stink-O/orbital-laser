#!/usr/bin/env python3
"""Loudness and peaks of every strike in a recording, one after another: for comparing a laser with others fired the same way.

    tools/sounds/strike_levels.py RUNDIR [--lead 1] [--tail 12] [--limit orrery=52]

RUNDIR is build/playtest/NAME (logs/latest.log with `-Dorbital.sounds.log=true`, sound.wav, sync.txt). Each strike in the log (a new one
where a laser's clock goes back, or another laser's first sound comes) is placed in the recording through the monotonic clock
(`ns` in its sound lines, sync.txt: tools/sounds/orrery_q4.py), and tools/sounds/loudness.py reads from LEAD s before its clock 0 to
its last handed-over sound plus TAIL s (or LIMIT seconds from the clock 0, `--limit orrery=52`: nothing after the Orrery's own end),
not past the next strike's start. For each: integrated LUFS, the loudest momentary and short-term loudness, true and sample peak,
the samples at or over -0.1 dBFS and a line of the momentary loudness's maximum for each second.
"""
import argparse
import os
import re
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import loudness  # noqa: E402
import orrery_q4 as q  # noqa: E402


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("run")
    ap.add_argument("--lead", type=float, default=1.0)
    ap.add_argument("--tail", type=float, default=12.0)
    ap.add_argument("--limit", action="append", default=[], help="LASER=SECONDS: read at most this long from the strike's clock 0")
    ap.add_argument("--min", type=int, default=20, help="strikes with fewer sounds than this are left out (a strike stopped at once)")
    a = ap.parse_args()
    limits = {kv.split("=")[0]: float(kv.split("=")[1]) for kv in a.limit}
    played, _ = q.parse_log(os.path.join(a.run, "logs", "latest.log"))
    wav = os.path.join(a.run, "sound.wav")
    k, _, _, _ = q.recording_offset(os.path.join(a.run, "sync.txt"), wav)
    # (strikes: a laser's sounds in order; a new one where its clock goes back, as orrery_q4.split_strikes does for one laser)
    lasers = {}
    for p in played:
        m = re.match(r"orbitallaser:([a-z0-9]+)\.", p["event"])
        if m and p["ns"] is not None and p["clock"] is not None:
            lasers.setdefault(m.group(1), []).append(p)
    strikes = []
    for name, ps in lasers.items():
        for s in q.split_strikes(ps):
            if len(s) >= a.min:
                t0 = s[0]["ns"] * 1e-9 - k - s[0]["clock"]
                strikes.append((t0, name, s))
    strikes.sort(key=lambda x: x[0])
    for i, (t0, name, s) in enumerate(strikes):
        last = max(p["clock"] for p in s)
        end = t0 + (limits[name] if name in limits else last + a.tail)
        if i + 1 < len(strikes):
            end = min(end, strikes[i + 1][0] - a.lead - 0.5)
        r = loudness.analyse(wav, t0 - a.lead, end)
        print(f"{name}: clock 0 at {t0:.2f} s of the recording, {len(s)} sounds, the last handed over at clock {last:.2f}; read {t0 - a.lead:.1f} to {end:.1f} s")
        print(f"   integrated {r['I']:.1f} LUFS, loudest momentary {r['Mmax']:.1f}, short-term {r['Smax']:.1f}, true peak {r['tpeak']:.1f} dBFS, "
              f"sample peak {r['peak']:.2f} dBFS, {r['hot']} samples at or over -0.1 dBFS, {r['over']} over full scale")
        print("   momentary max per second from the clock 0 (LUFS): " + " ".join(f"{m:.0f}" for _, m, _, _, _ in r["rows"][int(a.lead):]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
