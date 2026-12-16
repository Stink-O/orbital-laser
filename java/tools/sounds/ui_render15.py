#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 15 (2026-12-06): the blade opening as clicks, by round 4's Objects method.

Kyle on round 14 (ui_render14.py): "dont like how synth-y the blade openings got", "could you make it clicky?". So no
synth voices or chords: each blade is a small real object clicking as it seats, made the way round 4's Objects were
(his favourite so far: Faust pm.modeFilter banks struck by a pm.strikeModel-style excitation; ui_render4's modal and
strike), short, defined, satisfying; its top eased over ~2 ms so a click keeps its definition without a sharp
"snare" spike.

When: blade j starts at 0.04 + 0.026 j s and eases into place (90% there after ~0.21 s); its click lands as it seats,
0.18 s after it starts, so the clicks keep the 26 ms stagger. Each blade: one of several takes at random (new strike
seeds, its modes moved up to +-2%), a pitch of +-2% and a level of +-1 dB at random, placed left-right by where it
stands on the wheel (as round 8). One click ~-34 dBA, a six-blade run ~-30.

  K1  soft precise   a small, damped composite click: fine and quiet, a little body under it
  K2  detent         a mechanical detent: a steel ball over a notch, a tiny double click (in, then seat ~5 ms later),
                     a bit more body from the housing
  K3  crisp switch   a stiff switch snapping into place: the cleanest and most defined, little body

Each as one click (five takes back to back) and as the six- and three-blade openings, with and without C's open sound.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render15.py          # into review15/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
import ui_render8 as r8
import ui_render9 as r9
import ui_render10 as r10
from ui_render import SR, eq, fade, loud50, peak1, place
from ui_render4 import CLAMPED_PLATE, FREE_BAR, THICK_PLATE, damped, modal, strike
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review15"
C = r5.PALETTES["c"]
CLICK_LEVEL = -34.0
SEAT = 0.18
TAKES = 5


def click(kind, v):
    """Click take v of a kind: new strike seeds, modes moved up to +-2%."""
    rng = np.random.default_rng(1500 + 100 * ["k1", "k2", "k3"].index(kind) + v)
    j = lambda: 1 + rng.uniform(-0.02, 0.02)                                       # noqa: E731
    seed = 15000 + 37 * v + 1000 * ["k1", "k2", "k3"].index(kind)
    if kind == "k1":     # small damped composite: a cap's plate modes, heavily damped, a little body
        modes = damped(1150 * j(), CLAMPED_PLATE, 0.018, [1.0, 0.6, 0.4, 0.3, 0.2, 0.12], 1.0) + [(420 * j(), 0.03, 0.5)]
        x = modal(strike(seed, 4200, sharp=0.35, dur=0.006), modes, 0.08)
    elif kind == "k2":   # detent: a steel ball over a notch, in then seat, the housing's body
        steel = damped(1500 * j(), FREE_BAR, 0.016, [0.7, 0.3, 0.1, 0.04], 0.7)
        body = damped(300 * j(), CLAMPED_PLATE, 0.045, [1.0, 0.6, 0.35, 0.25, 0.15, 0.1], 0.8)
        gap = rng.uniform(0.004, 0.006)
        exc = place(0.02, [(0, strike(seed, 3800, sharp=0.35, dur=0.006), -5), (gap, strike(seed + 1, 4600, sharp=0.3, dur=0.006), 0)])
        x = modal(exc, steel + body, 0.1)
    else:                # crisp switch: a stiff plastic leaf snapping onto its stop, little body
        modes = damped(1850 * j(), THICK_PLATE, 0.012, [1.0, 0.55, 0.35, 0.2, 0.1], 1.0) + [(620 * j(), 0.02, 0.35)]
        x = modal(strike(seed, 6000, sharp=0.25, dur=0.005), modes, 0.07)
    x = eq(peak1(x), ("hp", 120), ("hs", 5000, -3), ("lp", 9000))
    x = r2.ease_top(x, 2.0)                       # definition kept, no sharp spike
    e = r2.follow(x, 0.3, 5)
    x = x[:np.nonzero(e > e.max() * r2.db(-50))[0][-1] + 1]
    x = fade(x, 0.0, 8.0)
    return x * r2.db(CLICK_LEVEL - loud50(x))


def run(kind, n, seed, takes):
    rng = np.random.default_rng(seed)
    parts = []
    for j in range(n):
        x = takes[int(rng.integers(len(takes)))]
        x = r9.shifted(x, 1 + rng.uniform(-0.02, 0.02))
        t = r8.BLADE_START + r8.BLADE_STAGGER * j + SEAT + rng.uniform(-0.002, 0.002)
        parts.append((t, x, float(rng.uniform(-1, 1)), r8.bearing_pan(j, n)[0]))
    total = r8.BLADE_START + r8.BLADE_STAGGER * (n - 1) + SEAT + 0.25
    y = r8.place2(total, parts)
    return trim2(plate2(y, 0.1, decay=0.35, damp=0.7, bw=0.5, pre_ms=6, tail=0.25), -55, 60)


# ---------------------------------------------------------------- the laser pick: G3 fixed, with an electrical charge

# Kyle: "maybe a electrical charge sound at the start of the picking laser, more maybe as an addition for more depth,
# also the G3 picking laser one is sloppy at the end". So round 12's G3 Ours (ui_render12.our_load) without its
# ending (the gliding tonal exhale after the lock, the sloppy part): it ends on the lock, its tail faded out cleanly
# from 0.35 s after it; and before it an electrical charge, a short subtle charge-up (a capacitor or coil energising):
# a soft hum rising ~55 -> ~165 Hz (odd harmonics, rounded off), a faint fine crackle thickening as it charges (sparse
# grains of a millisecond, 1.5-5 kHz, smooth), leading into the low impact.
#   Q1  G3 fixed + a soft charge        Q2  G3 fixed + a fuller charge, more texture
#   Q3  G1 Related fixed the same way + the soft charge (G1: the beacon's dip and the same FM voice family as G3)
import ui_render12 as r12  # noqa: E402
from ui_render9 import curve_at, osc  # noqa: E402

LOCK_T = {"g1": 1.05, "g3": 0.78}


def charge(dur, texture, seed):
    n = int(dur * SR)
    t = np.arange(n) / SR
    f = 55 * 3 ** (t / dur) ** 1.4
    env = (t / dur) ** 2.2
    hum = osc(f, ((1, 1.0), (3, 0.35 + 0.25 * texture), (5, 0.12 + 0.15 * texture), (2, 0.2)))
    hum = eq(hum * env, ("lp", 900 + 700 * texture), ("hp", 40))
    rng = np.random.default_rng(seed)
    crack = np.zeros(n)
    tt = 0.0
    while tt < dur:
        rate = 30 + (160 + 220 * texture) * (tt / dur) ** 1.5     # grains a second, thickening as it charges
        tt += rng.exponential(1 / rate)
        i = int(tt * SR)
        k = int(0.0008 * SR)
        if i + k < n:
            g = rng.standard_normal(k) * np.hanning(k) * rng.uniform(0.3, 1.0) * (0.3 + 0.7 * tt / dur)
            crack[i:i + k] += g
    crack = eq(crack, ("hp", 1500), ("lp", 5000), ("lp", 5000))
    x = peak1(hum) + peak1(crack) * r2.db(-16 + 6 * texture)
    return fade(x, 15.0, 0.0)


def fixed_load(kind, texture, seed):
    """Round 12's take, its release taken out (G3), its tail faded cleanly from 0.35 s after the lock, the charge
    leading into its impact."""
    saved, saved_plate = r12.release, r12.plate2
    r12.release = lambda dur=0.35, seed=0: np.zeros(int(dur * SR))
    # (round 12 cuts its dry signal off where its plate tail begins, a step its filters leave non-zero: a faint click;
    # fade that edge here, so round 12's own files stay as they were)
    r12.plate2 = lambda x, *a, **k: saved_plate(np.vstack([fade(x[0], 0.0, 40.0), fade(x[1], 0.0, 40.0)]), *a, **k)
    try:
        body = r12.our_load(kind)
    finally:
        r12.release, r12.plate2 = saved, saved_plate
    lt = LOCK_T[kind]
    a, b = int((lt + 0.35) * SR), int((lt + 0.75) * SR)
    g = np.ones(body.shape[1])
    if a < len(g):
        g[a:min(b, len(g))] = 0.5 + 0.5 * np.cos(np.pi * np.arange(min(b, len(g)) - a) / (b - a))
        g[min(b, len(g)):] = 0.0
    body = body * g
    body = body[:, :min(b, body.shape[1])]
    cdur = 0.32 if texture < 0.5 else 0.38
    ch = charge(cdur, texture, seed) * np.abs(body).max() * r2.db(-11 + 3 * texture)
    total = cdur - 0.02 + body.shape[1] / SR
    out = np.zeros((2, int(total * SR) + 1))
    out[:, :len(ch)] += np.vstack([ch, ch])
    i = int((cdur - 0.02) * SR)
    out[:, i:i + body.shape[1]] += body
    return trim2(out, -55, 40)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    out = {}
    for kind, seed in (("k1", 1510), ("k2", 1520), ("k3", 1530)):
        takes = [click(kind, v) for v in range(TAKES)]
        row = r2.place(0.3 * TAKES + 0.1, [(0.3 * v, x, 0.0) for v, x in enumerate(takes)])
        out[f"{kind}_takes"] = np.vstack([row, row])
        for nb in (6, 3):
            x = run(kind, nb, seed + nb, takes)
            out[f"{kind}_run{nb}"] = x
            o = np.zeros((2, max(x.shape[1], len(c_open))))
            o[:, :len(c_open)] = c_open
            o[:, :x.shape[1]] += x
            out[f"{kind}_run{nb}_open"] = trim2(o, -55, 60)
    out["q1_load"] = fixed_load("g3", 0.0, 1601)
    out["q2_load"] = fixed_load("g3", 1.0, 1602)
    out["q3_load"] = fixed_load("g1", 0.0, 1603)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds = build()
    bad = []
    for k, v in sounds.items():
        mono = v.mean(axis=0)
        m = r2.measure(mono)
        E = np.abs(np.fft.rfft(mono)) ** 2
        f = np.fft.rfftfreq(len(mono), 1 / SR)
        harsh = E[(f > 2000) & (f < 5000)].sum() / (E[(f > 150) & (f < 2000)].sum() + 1e-20)
        peak = 20 * np.log10(np.abs(v).max())
        flags = []
        if peak > -3:
            flags.append("hot")
        if m["hi8k"] > 0.01:
            flags.append("hi8k")
        if "open" not in k and "load" not in k and m["top_rise_ms"] < 0.8:
            flags.append("snap")
        if "open" not in k and "load" not in k and harsh > 0.6:
            flags.append("harsh")
        print(f"  {k:12s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(mono):6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  >2k {m['hi2k'] * 100:4.1f}%  >4k {m['hi4k'] * 100:4.2f}%  harsh {harsh:4.2f}  top rise {m['top_rise_ms']:4.1f}  {' '.join(flags)}")
        if flags:
            bad.append(f"{k}: {' '.join(flags)}")
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for n, x in sounds.items():
            r8.write_ogg2(x, tmp / f"{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
