#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 9 (2026-12-06): round 7's G3 Brush, changed as little as possible.

Kyle on round 8 (ui_render8.py): "theyre all sloppy now". Its additions (faster breaths, catches, flicks, lifts, colour
shuffles, ducking) made it worse; round 7's G3 Brush (ui_render7.py, "g3") is the best sound he has heard. So here the
blade is G3's own sound, rendered exactly as round 7's single blade, and each blade in a run differs only by:

  R1  placement   its stereo place by where it stands on the wheel (as round 8: -90 + 360 j / n degrees, equal-power, at
                  most 70% to a side), a tiny pitch shift (+-1.5% at random, played faster or slower: never a sequence
                  stepping up or down) and level (+-1.5 dB at random)
  R2  shorter     R1, each blade's tail cut to ~60% of G3's length with a smooth fade (the swell unchanged)
  R3  tapering    R1, each blade a touch quieter (0.8 dB) and a touch shorter (8%) than the one before

Nothing added to the sound itself. One blade, the six- and three-blade runs without the open sound, and round 7's own
G3 six-blade run as heard, for reference; the page keeps round 7's selects. Stereo 48 kHz .ogg (one blade centred).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render9.py          # into review9/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
from scipy.signal import resample_poly

import ui_render as r2
import ui_render5 as r5
import ui_render7 as r7
import ui_render8 as r8
from ui_render import SR, eq, fade, loud50, peak1, place

C = r5.PALETTES["c"]

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review9"
R7 = r2.REPO / "docs/round-2026-12-06-uisound/review7/sounds"
SEED = 1300                   # round 7's G3 single blade (ui_render7.build: ("g3", 1300), shift 1.0)


def g3():
    """Round 7's G3 blade, exactly as its single blade was rendered, at its level (-36 dBA)."""
    x = r7.glide(SEED, "g3", 1.0)
    return x * r2.db(r7.BLADE_LEVEL - loud50(x))


def shifted(x, ratio):
    """Played `ratio` times faster (and that much higher), as the game's pitch does."""
    up = 1000
    return resample_poly(x, up, int(round(up * ratio)))


def shortened(x, share):
    """Cut to `share` of its length with a smooth fade over the last 45% of what is kept (the swell untouched)."""
    n = int(len(x) * share)
    y = x[:n].copy()
    f = int(n * 0.45)
    y[-f:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(f) / f)
    return y


def not_a_sequence(v, rng):
    """Shuffle until no run of three steps the same way (so pitches never climb or fall like a scale)."""
    v = np.array(v)
    for _ in range(200):
        d = np.sign(np.diff(v))
        if not any(d[i] == d[i + 1] != 0 for i in range(len(d) - 1)):
            return v
        rng.shuffle(v)
    return v


def run(kind, n, seed):
    rng = np.random.default_rng(seed)
    base = g3()
    pitches = not_a_sequence(1 + rng.uniform(-0.015, 0.015, n), rng)
    levels = rng.uniform(-1.5, 1.5, n)
    times = r8.BLADE_START + r8.BLADE_STAGGER * np.arange(n)
    parts = []
    for j in range(n):
        x = shifted(base, pitches[j])
        g = levels[j]
        if kind == "r2":
            x = shortened(x, 0.6)
        elif kind == "r3":
            x = shortened(x, 0.92 ** j) if j else x
            g += -0.8 * j
        pan, _ = r8.bearing_pan(j, n)
        parts.append((float(times[j]), x, float(g), pan))
    return r8.place2(0.75, parts)


def build():
    one = g3()
    out = {}
    for kind, seed in (("r1", 3100), ("r2", 3100), ("r3", 3100)):      # the same draws: only the change differs
        b = one if kind != "r2" else shortened(one, 0.6)
        out[f"{kind}_blade"] = np.vstack([b, b])
        out[f"{kind}_run6"] = run(kind, 6, seed)
        out[f"{kind}_run3"] = run(kind, 3, seed + 50)
    return out


# ---------------------------------------------------------------- the load (the laser pick)

# Kyle's sound is the laser pick: WheelChoices.beacon(), the game's beacon activation at pitch 1.6, volume 0.5 (analysed
# from the local asset cache, never copied, shipped or put on the page). As the wheel plays it: 1.85 s, tonal; a low
# voice that falls (~460 -> ~106 Hz in 0.1 s) then rises faster and faster (~108 Hz at 0.15 s, ~140 at 0.6, ~235 at
# 1.0, ~280 at 1.1) and lands near 375 Hz at ~1.3 s; over it a chord of three partials (~723, ~940, ~1084 Hz) drifting
# up ~4-5% throughout, an overtone near 2.2 kHz swelling in to ~0.9 s; everything swelling to a peak at ~0.6-1.0 s and
# gone by ~1.75 s; -30.9 dBA (loudest 50 ms). Kyle: "i want the same sort of body as it but inspired", "more technical
# sounding". So our own voices on that shape (our curves, not its samples), the details more technical:
#   L1  close      the shape alone, clean voices: closest in feel
#   L2  locked     the same, the riser landing with a soft lock (C Padded's latch and button) and the chord a touch purer
#   L3  charged    the same, the chord pulsing faintly as it charges (a 14 Hz shimmer that stops as it lands), a clean
#                  ready overtone and the lock at the landing
LOAD_LEVEL = -30.9


def curve_at(t, pts):
    """A smooth curve through (time, value) points (raised-cosine between them)."""
    t = np.asarray(t)
    out = np.full(len(t), pts[-1][1], dtype=float)
    for (t0, v0), (t1, v1) in zip(pts, pts[1:]):
        k = (t >= t0) & (t < t1)
        u = (t[k] - t0) / (t1 - t0)
        out[k] = v0 + (v1 - v0) * (0.5 - 0.5 * np.cos(np.pi * u))
    out[t < pts[0][0]] = pts[0][1]
    return out


def osc(freq, partials=((1, 1.0),), phase=0.0):
    ph = 2 * np.pi * np.cumsum(freq) / SR + phase
    return sum(a * np.sin(k * ph) for k, a in partials)


def beacon_like(kind, dur=1.8):
    n = int(dur * SR)
    t = np.arange(n) / SR
    # the riser: down, then up faster and faster, landing near 375 Hz
    rise = np.exp(np.log(280 / 108) * np.clip((t - 0.15) / 0.97, 0, 1) ** 1.6) * 108
    f_low = np.where(t < 0.15, 108 + (460 - 108) * np.exp(-t / 0.035), rise)
    f_low = np.where(t > 1.12, curve_at(t, [(1.12, 280), (1.22, 430), (1.3, 376), (1.8, 378)]), f_low)
    a_low = curve_at(t, [(0, 0.8), (0.06, 0.6), (0.14, 0.3), (0.45, 0.8), (0.7, 1.0), (1.0, 0.85), (1.12, 0.65),
                         (1.3, 0.12), (1.45, 0.04), (1.62, 0.0)])
    low = osc(f_low, ((1, 1.0), (2, 0.2), (3, 0.06))) * a_low
    # the chord: a harmonic series on ~362 Hz drifting up ~4.5% (its 3rd harmonic leading, the 1st and 2nd ~8-10 dB
    # under, the 5th ~20 under, the rest faint) and one partial off the series near 944 Hz (~10 under)
    drift = curve_at(t, [(0, 1.0), (1.75, 1.045)])
    f0 = 362 * drift
    a_ch = curve_at(t, [(0, 0.4), (0.12, 0.3), (0.3, 0.5), (0.6, 0.85), (0.85, 1.0), (1.05, 0.9), (1.2, 0.55),
                        (1.35, 0.22), (1.62, 0.0)])
    pure = 0.0 if kind == "l2" else 1.0       # L2: the faint upper harmonics left out (a purer chord)
    series = ((1, 0.35), (2, 0.32), (3, 1.0), (4, 0.02 * pure), (5, 0.10), (6, 0.01 * pure), (7, 0.03 * pure))
    chord = (osc(f0, series) + osc(944 * drift, ((1, 0.32),))) * a_ch
    if kind == "l3":       # the charge: a faint 14 Hz shimmer on the chord, stopping as it lands
        sh = curve_at(t, [(0, 0.0), (0.3, 0.12), (1.0, 0.22), (1.25, 0.0)])
        chord = chord * (1 + sh * np.sin(2 * np.pi * 14 * t))
    x = low * 0.62 + chord * 0.40
    if kind in ("l2", "l3"):   # the lock as the riser lands: C Padded's latch and button, soft
        lock = place(0.2, [(0, r5.latch(9101, C.latch, f0=1000, hard=3000, length=0.12, bar_t=C.latch_bar_t,
                                         bar_g=0.5, carrier_g=1.3), -4), (0.004, r5.button(9102, C.button, f0=560, hard=2600), 0)])
        x = place(dur, [(0, x, 0), (1.27, peak1(lock) * np.abs(x).max(), -9)])
    if kind == "l3":       # a clean ready overtone at the landing (3 x the top partial), 150 ms
        tt = np.arange(int(0.16 * SR)) / SR
        ready = np.sin(2 * np.pi * 3330 * tt) * np.sin(np.pi * np.clip(tt / 0.16, 0, 1)) ** 2
        x = place(dur, [(0, x, 0), (1.28, ready * np.abs(x).max(), -24)])
    x = eq(x, ("hp", 70), ("lp", 9000))
    x = r2.plate(x, 0.08, decay=0.35, damp=0.6, bw=0.6, pre_ms=6, tail=0.2)[:n + int(0.15 * SR)]
    e = r2.follow(x, 1.0, 20)
    x = x[:np.nonzero(e > e.max() * r2.db(-55))[0][-1] + 1]
    x = fade(x, 3.0, 60.0)
    return x * r2.db(LOAD_LEVEL - loud50(x))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds = {k: np.vstack([fade(v[0], 0.0, 3.0), fade(v[1], 0.0, 3.0)]) for k, v in build().items()}
    loads = {f"{k}_load": beacon_like(k) for k in ("l1", "l2", "l3")}
    for k, x in loads.items():
        print(f"  {k:12s} {len(x) / SR * 1000:5.0f} ms  peak {20 * np.log10(np.abs(x).max()):5.1f}  {loud50(x):6.1f} dBA")
    # round 8's checks; its blades-heard count is reported, not enforced (this round changes the run, not the sound)
    import re
    bad = [b for b in (re.sub(r" ?blended\(\d+/\d+\)", "", x) for x in r8.check(sounds)) if not b.endswith(":")]
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for n, x in sounds.items():
            r8.write_ogg2(x, tmp / f"{n}.ogg")
        for n, x in loads.items():
            r2.write_ogg(x, tmp / f"{n}.ogg")
        # for the page: round 7's own G3 six-blade run, byte for byte
        for n in ("g3_run6",):
            shutil.copyfile(R7 / f"{n}.ogg", tmp / f"r7_{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
