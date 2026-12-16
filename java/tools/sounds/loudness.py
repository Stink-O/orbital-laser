#!/usr/bin/env python3
"""Loudness and peaks of a stretch of a recording (tools/playtest.sh ... sound=wav), second by second.

    tools/sounds/loudness.py sound.wav --from 12.3 --to 64.3 [--label orrery] [--csv out.csv]

For the stretch FROM..TO (seconds of the recording; default all): the integrated loudness (LUFS, EBU R128: gated), the loudest
momentary (400 ms) and short-term (3 s) loudness, the true peak and sample peak (dBFS), how many samples sit at or over -0.1 dBFS
(OpenAL Soft's output limiter holds the mix under full scale, so a flat top there is the limiter working: a run of such samples is
what a card would be driven into), and a table of every second: the momentary loudness's maximum and mean, the short-term at its
end, the sample peak. The game's own default volumes are what the recording was made at (options.txt: every sound category 1.0).
"""
import argparse
import math
import re
import subprocess
import sys

import numpy as np


def read(path, start, end):
    """The stretch as float32 stereo at 48 kHz (what the recording is)."""
    cmd = ["ffmpeg", "-v", "error", "-i", path]
    if start:
        cmd[3:3] = ["-ss", f"{start:.3f}"]
    if end:
        cmd += ["-t", f"{end - (start or 0.0):.3f}"]
    cmd += ["-f", "f32le", "-ac", "2", "-ar", "48000", "-"]
    out = subprocess.run(cmd, capture_output=True, check=True).stdout
    return np.frombuffer(out, dtype=np.float32).reshape(-1, 2)


def ebur(path, start, end):
    """(times, M, S, I) every 100 ms and the true peaks, from ffmpeg's ebur128."""
    cmd = ["ffmpeg", "-v", "error", "-nostats"]
    if start:
        cmd += ["-ss", f"{start:.3f}"]
    cmd += ["-i", path]
    if end:
        cmd += ["-t", f"{end - (start or 0.0):.3f}"]
    cmd += ["-af", "ebur128=metadata=1:peak=true,ametadata=mode=print:file=-", "-f", "null", "-"]
    txt = subprocess.run(cmd, capture_output=True, text=True, check=True).stdout
    t, M, S, I, tp = [], [], [], [], []
    cur = None
    for line in txt.splitlines():
        m = re.match(r"frame:\d+\s+pts:\d+\s+pts_time:(\S+)", line)
        if m:
            cur = float(m.group(1))
            t.append(cur)
            M.append(float("nan"))
            S.append(float("nan"))
            I.append(float("nan"))
            tp.append(-120.0)
            continue
        m = re.match(r"lavfi\.r128\.(M|S|I)=(\S+)", line)
        if m and t:
            v = float(m.group(2))
            {"M": M, "S": S, "I": I}[m.group(1)][-1] = v
        m = re.match(r"lavfi\.r128\.true_peaks_ch\d=(\S+)", line)
        if m and t:
            v = float(m.group(1))
            v = 20 * math.log10(v) if v > 0 else -120.0
            tp[-1] = max(tp[-1], v)
    return np.array(t), np.array(M), np.array(S), np.array(I), tp


def db(x):
    return 20 * math.log10(x) if x > 0 else -120.0


def analyse(path, start=0.0, end=None):
    x = read(path, start, end)
    t, M, S, I, tp = ebur(path, start, end)
    rate = 48000
    peak = float(np.abs(x).max()) if len(x) else 0.0
    hot = int((np.abs(x) >= 10 ** (-0.1 / 20)).sum())
    over = int((np.abs(x) > 1.0).sum())
    rows = []
    for s in range(int(len(x) / rate)):
        seg = x[s * rate:(s + 1) * rate]
        sel = (t >= s) & (t < s + 1)
        m = M[sel]
        m = m[np.isfinite(m)]
        ss = S[sel]
        ss = ss[np.isfinite(ss)]
        rows.append((s + (start or 0.0), float(m.max()) if len(m) else float("nan"), float(m.mean()) if len(m) else float("nan"),
                     float(ss[-1]) if len(ss) else float("nan"), db(float(np.abs(seg).max()))))
    i_end = I[np.isfinite(I)]
    return {
        "I": float(i_end[-1]) if len(i_end) else float("nan"),
        "Mmax": float(np.nanmax(M)) if len(M) else float("nan"),
        "Smax": float(np.nanmax(S)) if len(S) else float("nan"),
        "tpeak": max(tp) if tp else -120.0,
        "peak": db(peak),
        "hot": hot,
        "over": over,
        "seconds": len(x) / rate,
        "rows": rows,
    }


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("wav")
    ap.add_argument("--from", dest="start", type=float, default=0.0)
    ap.add_argument("--to", dest="end", type=float, default=None)
    ap.add_argument("--label", default="")
    ap.add_argument("--csv")
    ap.add_argument("--quiet", action="store_true", help="no per-second table")
    a = ap.parse_args()
    r = analyse(a.wav, a.start, a.end)
    print(f"{a.label or a.wav}: {r['seconds']:.1f} s from {a.start:.1f}: integrated {r['I']:.1f} LUFS, loudest momentary {r['Mmax']:.1f}, "
          f"short-term {r['Smax']:.1f}, true peak {r['tpeak']:.1f} dBFS, sample peak {r['peak']:.2f} dBFS, "
          f"{r['hot']} samples at or over -0.1 dBFS, {r['over']} over full scale")
    if not a.quiet:
        print(f"{'second':>7} {'M max':>7} {'M mean':>7} {'S':>7} {'peak dBFS':>10}")
        for s, mx, mean, st, pk in r["rows"]:
            print(f"{s:7.0f} {mx:7.1f} {mean:7.1f} {st:7.1f} {pk:10.2f}")
    if a.csv:
        with open(a.csv, "w") as f:
            f.write("second,M_max,M_mean,S,peak_dbfs\n")
            for row in r["rows"]:
                f.write(",".join(f"{v:.2f}" for v in row) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
