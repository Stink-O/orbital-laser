#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 16 (2026-12-06): the laser pick with texture, and K1's clicks harmonised.

Kyle on round 15's laser pick (ui_render15.py, Q1-Q3): "dont like the picking lasers, too clean sounding". That is the
opposite of his round 3 note ("too rought sounding, and not very subtle"), so these aim between: texture and
imperfection, not loudness or noise. The beacon reference (local only) shows where its life is: not noise (it has
less between its partials than round 15's Q1) but motion: its level wobbles ~1.7 dB from moment to moment where Q1's
moves ~1.0. So, three ways to give the body motion and grain, each over round 15's G3 base (ui_render12's G3 without
its ending, the low impact and the sub swell kept):
  T1  grain      the body with grain: light tape-style saturation in parallel, slow wow and faint flutter, its
                 partials doubled a few cents apart so they beat (a chorus), and a smooth fast wobble in level (the
                 beacon's kind of life, ~10-40 Hz); round 15's soft charge
  T2  arc        a real-feeling electrical charge: a mains-like hum (50 Hz and its harmonics) rising unevenly (in small
                 jumps, hesitating), sputtering (irregular bursts, not a steady hiss) with arc crackle clumped in its
                 bursts, a few last sputters dying after the lock; a lighter level wobble
  T3  housing    physical: the lock catches (a small stutter: the body dips and comes back over ~35 ms), a short metal
                 housing ring answers it, a little room around it, the partials beating a little, a light wobble
Each in five takes (its random parts reseeded, pitch +-1%, level +-0.5 dB: the load's variance rule), at the wheel's level.

K1 HARMONISED: Kyle picked K1 Soft precise: "k1 is good. still slight harmonisation?". Each open picks a consonant
set at random (round 13's palette: a different root and voicing every time) and repitches each blade's K1 click to one
of its notes within a few semitones of the click's own pitch (-4 .. +5: pitch 0.79-1.33), dealt so no three climb or
fall in a row: slight, a click not a melody. In the game this is play-time pitch (the game's pitch parameter, chosen
per open), so no new files. Five example opens of the six-click run, beside K1's plain run.

The page keeps K1-K3 from round 15 (copied byte for byte).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render16.py          # into review16/
"""
import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
import pedalboard as pb

import ui_render as r2
import ui_render5 as r5
import ui_render8 as r8
import ui_render9 as r9
import ui_render13 as r13
import ui_render15 as r15
from ui_render import SR, eq, fade, loud50, noise, peak1, place
from ui_render4 import modal, strike
from ui_render9 import curve_at, osc
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review16"
C = r5.PALETTES["c"]
BODY_AT = 0.30                     # where round 15's G3 body starts (after its charge slot)
LOCK_AT = BODY_AT + r15.LOCK_T["g3"]
TAKES = 5


# ---------------------------------------------------------------- the laser pick, with texture

def body_only(seed):
    """Round 15's fixed G3 with its charge left out (silence in its slot): the body starts at BODY_AT."""
    saved = r15.charge
    r15.charge = lambda dur, texture, seed: np.zeros(int(dur * SR))
    try:
        return r15.fixed_load("g3", 0.0, seed)
    finally:
        r15.charge = saved


def wow(x, seed, depth=0.0025, rate=0.55, flutter=0.0007, frate=6.5):
    """Slow wow and faint flutter: the signal read at a speed wandering by +-depth (and a little faster flutter)."""
    rng = np.random.default_rng(seed)
    n = x.shape[1]
    t = np.arange(n) / SR
    speed = 1 + depth * np.sin(2 * np.pi * rate * t + rng.uniform(0, 6.28)) + flutter * np.sin(2 * np.pi * frate * t + rng.uniform(0, 6.28))
    pos = np.cumsum(speed) - speed[0]
    pos = np.clip(pos, 0, n - 1)
    return np.vstack([np.interp(pos, np.arange(n), x[0]), np.interp(pos, np.arange(n), x[1])])


def beat(x, mix=0.35, rate=0.7, depth=0.18):
    """The partials doubled a few cents apart so they beat and shimmer (Pedalboard's chorus, a short centre delay)."""
    ch = pb.Pedalboard([pb.Chorus(rate_hz=rate, depth=depth, centre_delay_ms=8.0, feedback=0.0, mix=mix)])
    return ch(np.asarray(x, np.float32), SR).astype(np.float64)


def shimmer(x, seed, depth):
    """The beacon's kind of life: a smooth, fast (~10-40 Hz) random wobble in level, +-depth, the same on both sides."""
    n = x.shape[1]
    w = eq(np.random.default_rng(seed).standard_normal(n), ("hp", 8), ("lp", 40), ("lp", 40))
    g = 1 + depth * w / (np.abs(w).max() + 1e-12)
    return x * g


def tape(x, mix=0.3, drive=7.0):
    """Light tape-style saturation in parallel, its fizz rounded off."""
    sat = pb.Pedalboard([pb.Distortion(drive_db=drive), pb.LowpassFilter(5000)])(np.asarray(x, np.float32) * 0.5, SR)
    sat = sat / (np.abs(sat).max() + 1e-12) * np.abs(x).max()
    return x * (1 - mix) + sat.astype(np.float64) * mix


def arc_charge(dur, seed, lock_tail=0.0):
    """A mains-like hum (50 Hz and its harmonics, odd ones strong) rising unevenly (small jumps, hesitations) and
    sputtering (irregular bursts with smooth edges), arc crackle clumped in its bursts."""
    rng = np.random.default_rng(seed)
    n = int(dur * SR)
    t = np.arange(n) / SR
    # the uneven rise: a staircase of small jumps, each smoothed over ~15 ms
    steps = np.sort(rng.uniform(0.05, dur * 0.95, 6))
    f = np.full(n, 50.0)
    for s in steps:
        f += rng.uniform(10, 22) / (1 + np.exp(-(t - s) / 0.006))
    f = np.convolve(f, np.ones(int(0.015 * SR)) / int(0.015 * SR), "same")
    f[:int(0.01 * SR)] = f[int(0.01 * SR)]
    hum = osc(f, tuple((h, (1.0 if h % 2 else 0.45) / h ** 0.9) for h in range(1, 22)))
    hum = eq(hum, ("lp", 1400), ("hp", 45))
    # the sputter: irregular bursts, denser as it charges
    gate = np.zeros(n)
    tt = 0.0
    while tt < dur:
        on = rng.uniform(0.008, 0.04)
        a, b = int(tt * SR), int(min(tt + on, dur) * SR)
        gate[a:b] = rng.uniform(0.5, 1.0)
        tt += on + rng.uniform(0.004, 0.03) * (1.2 - tt / dur)
    gate = np.convolve(gate, np.hanning(int(0.004 * SR)) / np.hanning(int(0.004 * SR)).sum(), "same")
    rise = (t / dur) ** 1.6
    crack = np.zeros(n)
    for i in np.nonzero((np.diff(gate, prepend=0) > 0.05))[0]:
        for _ in range(rng.integers(2, 6)):
            j = i + int(rng.uniform(0, 0.012) * SR)
            k = int(0.0007 * SR)
            if j + k < n:
                crack[j:j + k] += rng.standard_normal(k) * np.hanning(k) * rng.uniform(0.3, 1.0)
    crack = eq(crack, ("hp", 1200), ("lp", 4500), ("lp", 4500))
    x = peak1(hum) * gate * rise + peak1(crack) * r2.db(-12) * rise
    return fade(x, 10.0, 15.0)


def catch(body, at):
    """The lock catches: a small stutter, the body dipping ~7 dB over ~12 ms and coming back by ~35 ms."""
    n = body.shape[1]
    t = np.arange(n) / SR
    g = 1 - (1 - r2.db(-7)) * np.exp(-((t - at - 0.016) / 0.009) ** 2)
    return body * g


def housing_ring(seed):
    """A short metal housing ring: a few damped plate modes, struck softly."""
    modes = [(700, 0.16, 1.0), (1130, 0.12, 0.6), (1590, 0.10, 0.45), (2210, 0.07, 0.3), (2870, 0.05, 0.18)]
    return peak1(eq(modal(strike(seed, 3000, sharp=0.6, dur=0.01), modes, 0.3), ("hp", 300), ("lp", 6000)))


def room2(x, mix=0.12, rt60=0.28):
    return np.vstack([r2.room(x[0], mix, rt60, 21)[:x.shape[1]], r2.room(x[1], mix, rt60, 22)[:x.shape[1]]])


def textured(kind, v):
    """Take v of a kind (v = 0 the main take)."""
    rng = np.random.default_rng(1600 + 10 * ["t1", "t2", "t3"].index(kind) + v)
    seed = 16000 + 97 * v + 1000 * ["t1", "t2", "t3"].index(kind)
    body = body_only(seed)
    peak = np.abs(body).max()
    if kind == "t1":
        ch = r15.charge(0.32, 0.0, seed + 1) * peak * r2.db(-11)
        x = body.copy()
        x[:, :len(ch)] += np.vstack([ch, ch])
        x = shimmer(beat(tape(wow(x, seed + 2))), seed + 6, 0.45)
    elif kind == "t2":
        ch = arc_charge(0.34, seed + 3) * peak * r2.db(-9)
        tail = arc_charge(0.22, seed + 4) * peak * r2.db(-19)              # a few last sputters after the lock
        tail = tail * np.linspace(1, 0, len(tail)) ** 2
        x = body.copy()
        x[:, :len(ch)] += np.vstack([ch, ch])
        i = int((LOCK_AT + 0.05) * SR)
        k = min(len(tail), x.shape[1] - i)
        x[:, i:i + k] += np.vstack([tail[:k], tail[:k]])
        x = shimmer(beat(x, mix=0.2, depth=0.12), seed + 6, 0.3)
    else:
        ch = r15.charge(0.32, 0.0, seed + 1) * peak * r2.db(-12)
        x = catch(body, LOCK_AT)
        x[:, :len(ch)] += np.vstack([ch, ch])
        ring = housing_ring(seed + 5) * peak * r2.db(-13)
        i = int((LOCK_AT + 0.004) * SR)
        k = min(len(ring), x.shape[1] - i)
        x[:, i:i + k] += np.vstack([ring[:k], ring[:k]])
        x = room2(shimmer(beat(x, mix=0.2, depth=0.12), seed + 6, 0.35))
    x = trim2(x, -55, 40)
    x = level2(x, r9.LOAD_LEVEL)
    if v:                                                                   # the variance rule: pitch +-1%, level +-0.5 dB
        p = 1 + rng.uniform(-0.01, 0.01)
        x = np.vstack([r9.shifted(x[0], p), r9.shifted(x[1], p)])
        x = x * r2.db(rng.uniform(-0.5, 0.5))
    return x


# ---------------------------------------------------------------- K1, harmonised per open

def k1_harmony(n, rng):
    """A random consonant set from round 13's palette with a random root; its notes within -4 .. +5 semitones of the
    click's own pitch, n of them dealt so no three climb or fall. Returns (name, semitone offsets in blade order)."""
    name, ints = r13.CHORDS[rng.integers(len(r13.CHORDS))]
    root = int(rng.integers(12))
    pcs = {(root + i) % 12 for i in ints}
    window = [s for s in range(-4, 6) if s % 12 in pcs]
    picks = [window[int(rng.integers(len(window)))] for _ in range(n)]
    picks = r9.not_a_sequence(np.array(picks, dtype=float), rng).astype(int).tolist()
    return f"{r13.NOTE[root]} {name}", picks


def k1_run(n, seed, offsets=None):
    """Round 15's K1 run (its five takes, the seat timing, placed by bearing); offsets: each blade's semitones."""
    takes = [r15.click("k1", v) for v in range(r15.TAKES)]
    rng = np.random.default_rng(seed)
    parts = []
    for j in range(n):
        x = takes[int(rng.integers(len(takes)))]
        p = 1 + rng.uniform(-0.02, 0.02) if offsets is None else 2 ** (offsets[j] / 12)
        x = r9.shifted(x, p)
        t = r8.BLADE_START + r8.BLADE_STAGGER * j + r15.SEAT + rng.uniform(-0.002, 0.002)
        parts.append((t, x, float(rng.uniform(-1, 1)), r8.bearing_pan(j, n)[0]))
    total = r8.BLADE_START + r8.BLADE_STAGGER * (n - 1) + r15.SEAT + 0.25
    return trim2(plate2(r8.place2(total, parts), 0.1, decay=0.35, damp=0.7, bw=0.5, pre_ms=6, tail=0.25), -55, 60)


def build():
    out, meta = {}, {}
    for kind in ("t1", "t2", "t3"):
        takes = [textured(kind, v) for v in range(TAKES)]
        out[f"{kind}_load"] = takes[0]
        gap = 0.35
        L = sum(t.shape[1] for t in takes) + int(gap * SR) * TAKES
        row = np.zeros((2, L))
        i = 0
        for t in takes:
            row[:, i:i + t.shape[1]] += t
            i += t.shape[1] + int(gap * SR)
        out[f"{kind}_takes"] = trim2(row, -60, 40)
    out["k1_plain6"] = k1_run(6, 1516)
    rng = np.random.default_rng(16016)
    used = set()
    for e in range(1, 6):
        for _ in range(100):                                   # a different kind of set for each example
            name, offs = k1_harmony(6, rng)
            if name.split(" ", 1)[1] not in used:
                break
        used.add(name.split(" ", 1)[1])
        out[f"k1_harm{e}"] = k1_run(6, 1516 + e, offs)
        meta[f"k1_harm{e}"] = {"set": name, "semitones_in_blade_order": offs}
    return out, meta


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds, meta = build()
    bad = []
    for k, v in sounds.items():
        mono = v.mean(axis=0)
        m = r2.measure(mono)
        peak = 20 * np.log10(np.abs(v).max())
        flags = []
        if peak > -3:
            flags.append("hot")
        if m["hi8k"] > 0.01:
            flags.append("hi8k")
        if m["hi4k"] > 0.03 and k.endswith("_load"):
            flags.append("hiss")
        print(f"  {k:12s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(mono):6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  >2k {m['hi2k'] * 100:4.1f}%  >4k {m['hi4k'] * 100:4.2f}%  {meta.get(k, {}).get('set', '')} {' '.join(flags)}")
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
        for n in ("k1_takes", "k1_run6", "k1_run3", "k2_takes", "k2_run6", "k2_run3", "k3_takes", "k3_run6", "k3_run3"):
            shutil.copyfile(r2.REPO / "docs/round-2026-12-06-uisound/review15/sounds" / f"{n}.ogg", tmp / f"r15_{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    (args.out / "harmonies.json").write_text(json.dumps(meta, indent=1) + "\n")
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
