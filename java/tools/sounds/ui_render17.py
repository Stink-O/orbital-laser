#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 17 (2026-12-06): the laser pick from physical models only.

Kyle on round 16: "the riser and synth soundns just sound cheap"; then: "no i want you to make synthetic audio just not
using those synth notes". So still synthesised, but no oscillator notes, no risers or pitch sweeps, no tonal pads:
everything is made the way round 4's Objects were (his "best so far"): noise and impulses through Faust modal banks
(pm.modeFilter: ui_render4's modal, strike) of physical things, the texture coming from the models themselves
(inharmonic partials, uneven decays, small irregularities).

  - the low impact and the deep swell he asked for: a big membrane (a circular membrane's modes on ~44 Hz), struck by
    a broad soft mallet (the impact), and set going by slowly swelling air pressure (the swell): a physical thump and
    rumble with body, not a sine sub
  - electrical parts made physically: a transformer's buzz as a jittered train of tiny impulses (~100 Hz, its period and
    strength wandering) through the housing; discharge crackle as irregular clusters of impulses, each ringing the
    chamber; never a rising tone
  - mechanical parts: a heavy relay's armature closing, a bolt sliding (friction) and seating in a steel block

  P1  relay      a heavy relay in a charged housing: the housing's buzz swelling unevenly as it charges, then the relay
                 slams shut (armature and contacts, the housing answering) over the membrane's deep swell
  P2  arc        an arc discharging into a metal chamber: crackle clusters thickening irregularly, each ringing the
                 chamber, then one heavy discharge with the membrane's thump; the chamber rings out
  P3  mass lock  a mechanism locking a large mass: a heavy bolt slides (friction through a big steel bar), seats in a
                 thick block with a catch, the mass's body (the membrane) answering; a little air moved, a little room
The membrane's soft impact opens all three (the "low impact at start"). Each in five takes (reseeded, modes +-2%, pitch
+-1%, level +-0.5 dB: the load's variance rule), at the wheel's level (-30.9 dBA, the beacon's in the wheel today).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render17.py          # into review17/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np

import ui_render as r2
import ui_render8 as r8
import ui_render9 as r9
import ui_render10 as r10
from ui_render import SR, eq, fade, loud50, noise, peak1, place
from ui_render4 import FREE_BAR, modal, strike
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review17"
LEVEL = -30.9
TAKES = 5

MEMBRANE = [1.0, 1.594, 2.136, 2.296, 2.653, 2.918, 3.156, 3.501, 3.600, 3.652]     # circular membrane (Bessel zeros)
SHELL = [1.0, 1.47, 1.92, 2.61, 3.05, 3.81, 4.40, 5.13]                             # a thin cylindrical shell, inharmonic


def plate_ratios(aspect=1.31, k=14):
    """A simply supported rectangular plate's modes (m^2 + (n/aspect)^2), the first k, over the first."""
    v = sorted({m * m + (n / aspect) ** 2 for m in range(1, 6) for n in range(1, 6)})[:k]
    return [x / v[0] for x in v]


PLATE = plate_ratios()


def bank(f0, ratios, t60_0, loss, gains, jit, rng):
    """Modes on f0 x ratio (each moved up to +-jit), t60 falling as (1/ratio)**loss, uneven: each decay x 0.8-1.25."""
    out = []
    for r, g in zip(ratios, gains):
        f = f0 * r * (1 + rng.uniform(-jit, jit))
        out.append((f, t60_0 * (1 / r) ** loss * rng.uniform(0.8, 1.25), g))
    return out


def soft_mallet(seed, dur=0.025, lp=180.0):
    """A broad soft mallet's contact: low-passed noise under a raised-cosine pulse ~dur long (no click)."""
    n = int(dur * SR)
    x = eq(noise(dur + 0.01, seed)[:n + int(0.01 * SR)], ("lp", lp), ("lp", lp))[:n]
    return x * np.hanning(n)


def membrane(seed, rng, length, impact=True, swell=None):
    """The big membrane on ~44 Hz: struck by the soft mallet at 0 (impact), and/or set going by swelling air pressure
    (swell = (start, peak, end) seconds)."""
    n = int(length * SR)
    exc = np.zeros(n)
    if impact:
        m = soft_mallet(seed)
        exc[:len(m)] += m
    if swell is not None:
        t = np.arange(n) / SR
        a, p, e = swell
        env = np.clip((t - a) / (p - a), 0, 1) ** 2 * np.where(t > p, np.exp(-(t - p) / max(e - p, 1e-3) * 3), 1.0)
        exc += eq(noise(length, seed + 1)[:n], ("lp", 140), ("lp", 140)) * env * 0.25
    modes = bank(44.0, MEMBRANE, 0.7, 0.9, [1.0, 0.7, 0.5, 0.45, 0.35, 0.3, 0.22, 0.18, 0.15, 0.12], 0.02, rng)
    return peak1(eq(modal(exc, modes, length), ("hp", 25)))


def buzz_train(seed, length, f=100.0, jitter=0.05):
    """A transformer's buzz made physically: tiny impulses at ~f per second (magnetostriction), each period and
    strength wandering (jitter), not a tone: the housing it rings gives it its colour."""
    rng = np.random.default_rng(seed)
    n = int(length * SR)
    x = np.zeros(n)
    t = 0.0
    k = int(0.0006 * SR)
    pulse = np.hanning(k)
    while t < length:
        i = int(t * SR)
        if i + k < n:
            x[i:i + k] += pulse * rng.uniform(0.5, 1.0) * (1 if rng.random() > 0.08 else 0.2)   # an uneven contact
        t += (1 / f) * (1 + rng.normal(0, jitter))
    return x


def crackle(seed, length, density, start=0.0):
    """Discharge crackle: irregular clusters of impulses (cluster times Poisson at `density(t)` a second; 2-9 impulses a
    cluster within ~6 ms, random strengths)."""
    rng = np.random.default_rng(seed)
    n = int(length * SR)
    x = np.zeros(n)
    t = start
    while t < length:
        t += rng.exponential(1 / max(density(t), 1e-3))
        for _ in range(rng.integers(2, 10)):
            i = int((t + rng.uniform(0, 0.006)) * SR)
            if i < n:
                x[i] += rng.uniform(0.2, 1.0) * rng.choice([-1, 1])
    return x


def p1(v):
    rng = np.random.default_rng(1700 + v)
    s = 17000 + 97 * v
    L = 1.6
    n = int(L * SR)
    t = np.arange(n) / SR
    lock = 0.78 + rng.uniform(-0.02, 0.02)
    # the housing: a charged steel box (plate modes on ~120 Hz), its buzz swelling unevenly as it charges
    housing = bank(120, PLATE, 0.35, 0.7, [1.0, 0.8, 0.7, 0.6, 0.55, 0.5, 0.4, 0.35, 0.3, 0.25, 0.2, 0.18, 0.15, 0.12], 0.02, rng)
    steps = np.sort(rng.uniform(0.05, lock - 0.05, 4))
    charge = sum(0.25 / (1 + np.exp(-(t - st) / 0.02)) for st in steps) * (t < lock + 0.01)
    buzz = buzz_train(s + 1, L) * charge
    hum = peak1(modal(buzz, housing, L))
    # the relay slams: the armature (a small steel bar, struck hard) and the housing answering, its contacts chattering once
    arm = bank(1150, FREE_BAR, 0.05, 0.6, [1.0, 0.5, 0.2, 0.08], 0.02, rng) + [(420 * (1 + rng.uniform(-0.02, 0.02)), 0.06, 0.8)]
    slam = place(0.03, [(0, strike(s + 2, 4200, sharp=0.6, dur=0.008), 0), (0.009, strike(s + 3, 3500, sharp=0.5, dur=0.006), -9)])
    relay = peak1(modal(slam, arm, 0.3))
    answer = peak1(modal(strike(s + 4, 1500, sharp=0.9, dur=0.015), housing, 0.6))
    mem = membrane(s + 5, rng, L, impact=True, swell=(0.05, lock, lock + 0.4))
    x = place(L, [(0, mem, -4), (0, hum, -4), (lock, relay, -1), (lock + 0.001, answer, -4)])
    return x, lock


def p2(v):
    rng = np.random.default_rng(1710 + v)
    s = 17100 + 97 * v
    L = 1.6
    lock = 0.82 + rng.uniform(-0.02, 0.02)
    chamber = bank(270, SHELL, 0.32, 0.8, [1.0, 0.8, 0.7, 0.55, 0.45, 0.35, 0.25, 0.18], 0.02, rng)
    dens = lambda t: 8 + 70 * (np.clip(t / lock, 0, 1) ** 2.2) * (1 + 0.6 * np.sin(17 * t + 3 * v)) if t < lock else 0   # noqa: E731
    cr = crackle(s + 1, L, dens)
    cr = eq(cr, ("hp", 300), ("lp", 5500))
    ring = peak1(modal(cr, chamber, L))
    # the heavy discharge: one dense cluster, the chamber struck hard, with the membrane's thump
    big = crackle(s + 2, 0.02, lambda t: 2000.0) * 3
    big = place(0.03, [(0, eq(big, ("hp", 200), ("lp", 5000)), 0)])
    boom = peak1(modal(big, chamber, 0.8))
    mem = membrane(s + 3, rng, L, impact=True, swell=(0.1, lock, lock + 0.3))
    mem2 = membrane(s + 4, rng, L - lock, impact=True)
    raw = place(L, [(0, eq(cr, ("lp", 3500)), 0)])
    x = place(L, [(0, mem, -4), (0, ring, -3), (0, raw, -22), (lock, boom, 0), (lock, mem2, -6)])
    return x, lock


def p3(v):
    rng = np.random.default_rng(1720 + v)
    s = 17200 + 97 * v
    L = 1.6
    lock = 0.74 + rng.uniform(-0.02, 0.02)
    # the bolt slides: friction (noise, its strength wavering) through a big steel bar
    n = int(L * SR)
    t = np.arange(n) / SR
    slide_env = np.clip((t - 0.12) / 0.15, 0, 1) * (t < lock) * (0.7 + 0.3 * np.sin(2 * np.pi * rng.uniform(5, 8) * t))
    fr = eq(noise(L, s + 1)[:n], ("hp", 200), ("lp", 2500)) * slide_env
    bar = bank(210, FREE_BAR, 0.25, 0.8, [1.0, 0.6, 0.35, 0.2], 0.02, rng) + bank(530, PLATE[:6], 0.12, 0.8, [0.5, 0.4, 0.3, 0.25, 0.2, 0.15], 0.02, rng)
    slide = peak1(modal(fr, bar, L))
    # it seats: a thick steel block struck by the bolt, a catch 12 ms later, the mass's body answering
    block = bank(640, FREE_BAR, 0.09, 0.7, [1.0, 0.45, 0.2, 0.08], 0.02, rng) + [(260 * (1 + rng.uniform(-0.02, 0.02)), 0.12, 0.9)]
    hit = place(0.04, [(0, strike(s + 2, 3000, sharp=0.8, dur=0.01), 0), (0.012, strike(s + 3, 3800, sharp=0.5, dur=0.006), -8)])
    seat = peak1(modal(hit, block, 0.5))
    mem = membrane(s + 4, rng, L, impact=True, swell=(0.05, lock, lock + 0.35))
    mass = membrane(s + 5, rng, L - lock, impact=True)
    air = eq(noise(0.3, s + 6), ("lp", 400), ("lp", 400), ("hp", 60)) * np.hanning(int(0.3 * SR))[:int(0.3 * SR)]
    x = place(L, [(0, mem, -4), (0.1, slide, -7), (lock, seat, 0), (lock, mass, -6), (lock - 0.05, air, -16)])
    return x, lock


def take(kind, v):
    x, lock = {"p1": p1, "p2": p2, "p3": p3}[kind](v)
    x = eq(x, ("hp", 28), ("hs", 4500, -4), ("lp", 9000))
    st = np.vstack([x, x])
    st = plate2(st, 0.14 if kind != "p3" else 0.18, decay=0.6, damp=0.72, bw=0.45, pre_ms=12, tail=0.6)
    st = trim2(st, -55, 80)
    st = level2(st, LEVEL)
    if v:                                                              # the variance rule: pitch +-1%, level +-0.5 dB
        rng = np.random.default_rng(1790 + v)
        p = 1 + rng.uniform(-0.01, 0.01)
        st = np.vstack([r9.shifted(st[0], p), r9.shifted(st[1], p)]) * r2.db(rng.uniform(-0.5, 0.5))
    return st


def build():
    out = {}
    for kind in ("p1", "p2", "p3"):
        takes = [take(kind, v) for v in range(TAKES)]
        out[f"{kind}_load"] = takes[0]
        gap = int(0.35 * SR)
        row = np.zeros((2, sum(t.shape[1] for t in takes) + gap * TAKES))
        i = 0
        for t in takes:
            row[:, i:i + t.shape[1]] += t
            i += t.shape[1] + gap
        out[f"{kind}_takes"] = trim2(row, -60, 40)
    return out


def tonal_sweep(x):
    """A riser's signature: the longest run of 50 ms frames over which the strongest peak (60-2000 Hz) keeps moving the
    same way by 0.15-2 semitones a frame (frames under a tenth of the loudest ignored), in semitones covered. Fixed modes
    and buzzes hold still (a peak hopping between two of them is no run); a sweep shows as a long one."""
    import librosa
    S = np.abs(librosa.stft(x.astype(np.float32), n_fft=8192, hop_length=2400))
    f = librosa.fft_frequencies(sr=SR, n_fft=8192)
    band = (f > 60) & (f < 2000)
    pk = 12 * np.log2(f[band][np.argmax(S[band], axis=0)])
    lv = S[band].max(axis=0)
    best = run = 0.0
    last = 0
    for i in range(1, len(pk)):
        d = pk[i] - pk[i - 1]
        ok = lv[i] > lv.max() * 0.1 and lv[i - 1] > lv.max() * 0.1 and 0.15 <= abs(d) <= 2.0
        s_ = int(np.sign(d))
        if ok and (run == 0 or s_ == last):
            run += abs(d)
            last = s_
        else:
            run = abs(d) if ok else 0.0
            last = s_ if ok else 0
        best = max(best, run)
    return float(best)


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
        sh, fall = r10.depth(v)
        peak = 20 * np.log10(np.abs(v).max())
        sweep = tonal_sweep(mono) if k.endswith("_load") else 0.0
        flags = []
        if peak > -3:
            flags.append("hot")
        if m["hi4k"] > 0.03:
            flags.append("hiss")
        if sweep > 4:
            flags.append("sweep")
        print(f"  {k:10s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(mono):6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  >2k {m['hi2k'] * 100:4.1f}%  >4k {m['hi4k'] * 100:4.2f}%  shares {sh}  longest glide {sweep:4.1f} st  {' '.join(flags)}")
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
