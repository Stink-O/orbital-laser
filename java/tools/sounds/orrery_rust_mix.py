#!/usr/bin/env python3
"""The Orrery's strike as Horizon's mixer model plays it, from one of the Rust plan dumps (tools/parity/rust-orrery-*.txt.gz): the
Rust side's own `mix` (mod/tools/sounds_orrery.py of the Horizon checkout: every file decoded to mono, a sound that follows the
player dead centre at 0.596 a side, a placed one faded in a straight line to nothing at its attenuation distance, a voice capped at
volume 1, the limiter only above full scale) over the dump's cues, written as a 48 kHz stereo float WAV that tools/sounds/loudness.py
reads like a game recording.

    tools/sounds/orrery_rust_mix.py tools/parity/rust-orrery-close.txt.gz out.wav [--horizon HORIZON_CHECKOUT/mod]

The listener stands where the dump says (head 1.6 up) and faces the target (its right is +x on a plan that looks toward -z). A placed
sound that runs along a line (a rolling gear) is placed at its first end. It is a model of the game's mix, not a recording of it: the
real game (OpenAL Soft) pans and fades a little differently.
"""
import argparse
import gzip
import importlib.util
import os
import re
import sys

import numpy as np
from pathlib import Path

sys.dont_write_bytecode = True


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("dump")
    ap.add_argument("out")
    ap.add_argument("--sky", help="the sky's own sound (tools/parity/rust-orrery-skysound.txt) added: its cues name their points in the world")
    ap.add_argument("--day", default="6000", help="which of the sky dump's day times (default 6000: noon)")
    ap.add_argument("--horizon", default=os.environ.get("HORIZON_CHECKOUT", "../mod"))
    ap.add_argument("--sounds", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "common", "src", "main", "resources",
                                                     "assets", "orbitallaser", "sounds", "orrery"))
    a = ap.parse_args()
    spec = importlib.util.spec_from_file_location("sounds_orrery", os.path.join(a.horizon, "tools", "sounds_orrery.py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    op = gzip.open if a.dump.endswith(".gz") else open
    me = None
    cues = []
    with op(a.dump, "rt") as f:
        for line in f:
            m = re.match(r"# orrery \S+: .* player (\S+) (\S+) (\S+) target", line)
            if m:
                me = tuple(float(v) for v in m.groups())
            t = line.split()
            if not t:
                continue
            if t[0] == "sound":
                cues.append(f"{t[1]} {t[2]} {t[3]} {t[4]}")
            elif t[0] == "soundfrom" and me is not None:
                x, y, z = (float(v) for v in t[3].split(","))
                r, u, fw = x - me[0], y - (me[1] + 1.6), -(z - me[2])
                cues.append(f"{t[1]} {t[2]} {t[5]} {t[6]} {r:.3f} {u:.3f} {fw:.3f}")
    if a.sky and me is not None:
        day = None
        for line in open(a.sky):
            t = line.split()
            if t and t[0] == "day":
                day = t[1]
            if day == a.day and len(t) >= 6 and t[0] == "sound" and "," in t[5]:
                x, y, z = (float(v) for v in t[5].split(","))
                cues.append(f"{t[1]} {t[2]} {t[3]} {t[4]} {x - me[0]:.3f} {y - (me[1] + 1.6):.3f} {-(z - me[2]):.3f}")
    out, worst, raw = mod.mix(cues, Path(os.path.abspath(a.sounds)))
    print(f"{len(cues)} cues; the limiter's worst {worst:.2f} dB; the sum before it peaks at {np.abs(raw).max():.3f}")
    with open(a.out, "wb") as fh:
        import subprocess
        p = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(mod.SR), "-ac", "2", "-i", "-", "-c:a", "pcm_f32le", a.out],
                           input=out.astype("<f4").tobytes(), check=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
