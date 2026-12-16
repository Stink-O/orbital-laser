#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 11 (2026-12-06): an energy sweep for the blades, a load with an impact.

Kyle, asked what he wants (after ui_render10.py):
  slides  feel "Energy / digital" (something powering on or materialising, a soft energy/data swish, not an object);
          as a group "One flowing sweep" (one smooth sound for the whole opening, sweeping round with the blades);
          no reference. Subtle, not gamey: no bright hiss band, no zaps, no chimes or scale steps; depth (low warmth, a
          smooth top, room).
  load    "deep sub swell and low impact at start. our final version needs to differentiate from the original sound so
          look at adding more depth to it in some places".

SLIDES: one sound per opening. Its length follows the class (n blades: the last starts at 0.04 + 0.026 (n - 1) s and
settles over ~0.2 s), its stereo place follows the fan-out round the wheel (the bearing -90 + 360 j / n degrees swept
continuously from the first blade's to the last's, then held as it settles), a soft low warmth under it, its top kept
smooth (nothing over ~5 kHz to speak of), a dark stereo room.
  E1  charge    a tonal-noise hybrid: soft noise through a few smooth resonances that glide up a little as it charges
                round the wheel, then settle; a warm low hum (~80-140 Hz) under it
  E2  shimmer   granular: hundreds of tiny soft tonal grains (Hann-windowed, 12-30 ms, each at its own frequency drawn
                from a continuous 600-2400 Hz range: a diffuse cloud, no pitch lines) streaming round with the fan,
                their density swelling and thinning, smoothed into one sweep; a low pad under it
  E3  pass      a soft energy source passing round the stereo field: Doppler-like (a little higher as it comes towards
                the front, lower as it goes), louder in front, a warm low body under it
Each as the six- and three-blade openings, with and without C's open sound.

LOAD: round 10's deep takes with a soft, heavy low impact at the start (power engaging: a low thump falling ~55 -> 38
Hz with an eased front, its body under 200 Hz, no click) and a deep sub swell (~36-44 Hz) under the beginning; and
more our own than the beacon in places: our rising voice follows a smooth S-curve (not the beacon's accelerating
climb) with a rounder, odd-harmonic timbre and a shadow an octave under it; an extra slow low layer breathing under the
chord. The same sort of body (the dip, the rise, the landing, the chord, the swell and the long dark tail).
  F1  from D1 (close)   F2  from D2 (the heavy lock)   F3  from D3 (charged)

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render11.py          # into review11/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
import pedalboard as pb

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
import ui_render8 as r8
import ui_render9 as r9
import ui_render10 as r10
from ui_render import SR, eq, fade, follow, loud50, moving, noise, peak1, place
from ui_render9 import curve_at, osc
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review11"
C = r5.PALETTES["c"]
SWEEP_LEVEL = -32.0


# ---------------------------------------------------------------- slides: one sweep

def timing(n):
    """(start of the first blade, start of the last, when it has settled)."""
    t0 = r8.BLADE_START
    t1 = t0 + r8.BLADE_STAGGER * (n - 1)
    return t0, t1, t1 + 0.21


def fan(t, n):
    """The bearing (radians) the sweep stands at: the first blade's, swept to the last's over the stagger, then held."""
    t0, t1, _ = timing(n)
    a0 = np.radians(-90.0)
    a1 = np.radians(-90.0 + 360.0 * (n - 1) / n)
    k = np.clip((t - t0) / max(t1 - t0 + 0.06, 1e-3), 0, 1)
    k = 0.5 - 0.5 * np.cos(np.pi * k)
    return a0 + (a1 - a0) * k


def sweep_env(t, n, rise=0.04):
    t0, t1, t2 = timing(n)
    return curve_at(t, [(0, 0.0), (t0 - 0.01, 0.0), (t0 + rise, 0.75), (t1 + 0.03, 1.0), (t2, 0.35), (t2 + 0.25, 0.0)])


def to_stereo(x, ang, front_gain=0.0):
    """Mono x placed left-right by cos(bearing) (equal power, 70% at most), and front_gain dB louder at the bottom of
    the wheel (towards the player) than at the top."""
    pan = r8.PAN_MAX * np.cos(ang)
    a = (pan + 1) * np.pi / 4
    g = r2.db(front_gain * (np.sin(ang) + 1) / 2)
    return np.vstack([x * np.cos(a) * np.sqrt(2) * g, x * np.sin(a) * np.sqrt(2) * g])


def warmth(t, n, f_from=80.0, f_to=120.0, seed=0):
    """A soft low warmth under the sweep: two gentle partials gliding a little, rounded off over ~250 Hz."""
    t0, t1, t2 = timing(n)
    f = curve_at(t, [(0, f_from), (t1 + 0.05, f_to), (t2 + 0.3, f_to * 0.97)])
    a = curve_at(t, [(0, 0.0), (t0 + 0.06, 0.6), (t1 + 0.05, 1.0), (t2 + 0.1, 0.5), (t2 + 0.4, 0.0)])
    return eq(osc(f, ((1, 1.0), (2, 0.35)), phase=seed) * a, ("lp", 260), ("lp", 260))


def smooth_top(x):
    return eq(x, ("hp", 45), ("hs", 3500, -6), ("lp", 5200), ("lp", 6500))


def e1(n, seed, dur):
    """charge: soft noise through a few smooth resonances gliding up a little as it charges, then settling."""
    t = np.arange(int(dur * SR)) / SR
    t0, t1, t2 = timing(n)
    src = noise(dur, seed)[:len(t)]
    rise = curve_at(t, [(0, 0.88), (t1 + 0.05, 1.12), (t2 + 0.3, 1.06)])
    y = np.zeros(len(t))
    for fc, q, g in ((520, 6, 1.0), (880, 7, 0.75), (1340, 8, 0.5), (2050, 9, 0.28)):
        b = moving(src, pb.PeakFilter(cutoff_frequency_hz=fc, gain_db=24, q=q), "cutoff_frequency_hz", fc * rise)
        b = eq(b, ("hp", fc * 0.6), ("lp", fc * 1.6))
        y += peak1(b) * g
    x = smooth_top(y * sweep_env(t, n))
    w = warmth(t, n, 82, 128, seed % 7)
    return x, w


def e2(n, seed, dur):
    """shimmer: tiny soft tonal grains streaming round with the fan, smoothed into one sweep."""
    rng = np.random.default_rng(seed)
    m = int(dur * SR)
    t = np.arange(m) / SR
    t0, t1, t2 = timing(n)
    env = sweep_env(t, n)
    L = np.zeros(m)
    R = np.zeros(m)
    gt = t0 - 0.005
    while gt < t2 + 0.15:
        dens = np.interp(gt, t, env)
        step = 0.0025 + 0.012 * (1 - dens)
        gl = rng.uniform(0.012, 0.03)
        k = int(gl * SR)
        f = np.exp(rng.uniform(np.log(600), np.log(2400))) * \
            np.interp(gt, t, curve_at(t, [(0, 0.92), (t1 + 0.05, 1.08), (t2 + 0.3, 1.04)]))
        tt = np.arange(k) / SR
        g = np.sin(2 * np.pi * f * tt + rng.uniform(0, 6.28)) * np.hanning(k) * dens * rng.uniform(0.5, 1.0)
        i = int(gt * SR)
        if i + k < m:
            ang = fan(np.array([gt]), n)[0] + rng.normal(0, 0.25)
            pan = r8.PAN_MAX * np.cos(ang)
            a = (pan + 1) * np.pi / 4
            L[i:i + k] += g * np.cos(a)
            R[i:i + k] += g * np.sin(a)
        gt += step
    x = np.vstack([eq(L, ("hp", 45), ("hs", 4000, -4), ("lp", 6000)), eq(R, ("hp", 45), ("hs", 4000, -4), ("lp", 6000))])
    w = warmth(t, n, 74, 110, seed % 5)
    return x, w


def e3(n, seed, dur):
    """pass: a soft energy source passing round the stereo field, a little higher as it comes to the front."""
    t = np.arange(int(dur * SR)) / SR
    ang = fan(t, n)
    towards = np.gradient(np.sin(ang)) * SR                     # moving towards the bottom (the player) or away
    shift = 1 + 0.025 * np.tanh(towards / 6)
    f = 640 * shift * curve_at(t, [(0, 0.95), (timing(n)[1] + 0.05, 1.05), (timing(n)[2] + 0.3, 1.02)])
    tone = osc(f, ((1, 1.0), (2, 0.4), (3, 0.18)))
    air = noise(len(t) / SR, seed)[:len(t)]
    air = eq(air, ("hp", 500), ("hp", 500), ("lp", 2600), ("lp", 2600))
    src = peak1(tone) * 0.55 + peak1(air) * 0.45
    src = moving(src, pb.LowpassFilter(1200), "cutoff_frequency_hz", 1400 + 1600 * (np.sin(ang) + 1) / 2)
    x = smooth_top(src * sweep_env(t, n))
    w = warmth(t, n, 86, 118, seed % 3)
    return x, w, ang


def sweep(kind, n, seed):
    _, _, t2 = timing(n)
    dur = t2 + 0.5
    t = np.arange(int(dur * SR)) / SR
    if kind == "e1":
        x, w = e1(n, seed, dur)
        st = to_stereo(x, fan(t, n))
    elif kind == "e2":
        st, w = e2(n, seed, dur)
    else:
        x, w, ang = e3(n, seed, dur)
        st = to_stereo(x, ang, front_gain=3.0)
    st = st / (np.abs(st).max() + 1e-12)
    w = w / (np.abs(w).max() + 1e-12) * r2.db(-21 if kind == "e2" else -14)    # (E2's grains are sparse: less under them)
    y = st + np.vstack([w, w])
    y = plate2(y, 0.2, decay=0.6, damp=0.72, bw=0.45, pre_ms=12, tail=0.6)
    return level2(trim2(y, -50, 120), SWEEP_LEVEL)


# ---------------------------------------------------------------- load: an impact at the start, more our own

def impact(dur=0.6):
    """Power engaging: a low thump falling ~55 -> 38 Hz, its front eased over ~10 ms (no click), its body under 200 Hz
    (a soft low noise thud with it), dying over ~0.4 s."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    f = 38 + 17 * np.exp(-t / 0.06)
    a = np.minimum(t / 0.010, 1.0) ** 2 * np.exp(-t / 0.16)
    thump = osc(f, ((1, 1.0), (2, 0.25), (3, 0.08))) * a
    thud = eq(noise(dur, 9301)[:n], ("lp", 200), ("lp", 200)) * np.minimum(t / 0.012, 1.0) ** 2 * np.exp(-t / 0.05)
    return peak1(thump + peak1(thud) * 0.35)


def our_load(kind, dur=1.8):
    n = int(dur * SR)
    t = np.arange(n) / SR
    # our rising voice: down at the start as the beacon's, then a smooth S-curve up (not its accelerating climb), a
    # rounder odd-harmonic timbre, a shadow an octave under it
    s = np.clip((t - 0.15) / 1.05, 0, 1)
    s = 0.5 - 0.5 * np.cos(np.pi * s)
    rise = 104 * (376 / 104) ** s
    f_low = np.where(t < 0.15, 104 + (420 - 104) * np.exp(-t / 0.035), rise)
    a_low = curve_at(t, [(0, 0.6), (0.06, 0.5), (0.14, 0.3), (0.45, 0.8), (0.75, 1.0), (1.05, 0.85), (1.2, 0.55),
                         (1.35, 0.15), (1.55, 0.04), (1.7, 0.0)])
    low = osc(f_low, ((1, 1.0), (3, 0.22), (5, 0.07))) * a_low
    shadow = eq(osc(f_low * 0.5, ((1, 1.0), (3, 0.15))) * a_low * 0.6, ("lp", 300))
    # round 10's deep layers: the sub swelling to the landing, the chord over more octaves, wider
    f_sub = curve_at(t, [(0, 47), (1.2, 50), (1.32, 55), (1.8, 55)])
    a_sub = curve_at(t, [(0, 0.0), (0.4, 0.15), (1.0, 0.45), (1.3, 1.0), (1.55, 0.55), (1.8, 0.2)])
    sub = osc(f_sub, ((1, 1.0), (2, 0.15))) * a_sub
    # new: a deep sub swell under the beginning (~36 -> 44 Hz), after the impact
    f_deep = curve_at(t, [(0, 36), (0.7, 44), (1.8, 44)])
    a_deep = curve_at(t, [(0, 0.0), (0.08, 0.4), (0.3, 0.9), (0.6, 0.7), (0.9, 0.25), (1.2, 0.0)])
    deep = osc(f_deep, ((1, 1.0), (2, 0.1))) * a_deep
    # new: a slow low layer breathing under the chord (its fifth an octave down, ~271 Hz, a 0.7 Hz swell)
    drift = curve_at(t, [(0, 1.0), (1.75, 1.045)])
    breathe = osc(271 * drift, ((1, 1.0), (2, 0.25))) * curve_at(t, [(0, 0.0), (0.3, 0.3), (0.9, 0.55), (1.4, 0.2), (1.8, 0.0)]) \
        * (0.8 + 0.2 * np.sin(2 * np.pi * 0.7 * t))
    a_ch = curve_at(t, [(0, 0.35), (0.12, 0.3), (0.3, 0.5), (0.6, 0.85), (0.85, 1.0), (1.05, 0.9), (1.2, 0.55),
                        (1.35, 0.3), (1.7, 0.08), (1.8, 0.0)])
    pure = 0.0 if kind == "f2" else 1.0
    series = ((1, 0.35), (2, 0.32), (3, 1.0), (4, 0.05 * pure), (5, 0.18), (6, 0.06 * pure), (7, 0.04 * pure))
    chords = []
    for cents, ph in ((-4, 0.0), (4, 1.3)):
        d = drift * 2 ** (cents / 1200)
        c = osc(362 * d, series, ph) + osc(944 * d, ((1, 0.32),), ph) + osc(181 * d, ((1, 0.45), (2, 0.2)), ph)
        chords.append(c * a_ch)
    if kind == "f3":
        sh = curve_at(t, [(0, 0.0), (0.3, 0.12), (1.0, 0.22), (1.25, 0.0)])
        chords = [c * (1 + sh * np.sin(2 * np.pi * 14 * t)) for c in chords]
    mono = low * 0.55 + shadow * 0.35 + sub * 0.3 + deep * 0.35 + breathe * 0.12
    x = np.vstack([mono + chords[0] * 0.75, mono + chords[1] * 0.75])
    if kind in ("f2", "f3"):
        lock = place(0.25, [(0, r5.latch(9101, C.latch, f0=1000, hard=3000, length=0.12, bar_t=C.latch_bar_t, bar_g=0.5,
                                         carrier_g=1.3), -4), (0.004, r5.button(9102, C.button, f0=560, hard=2600), 0)])
        lock = peak1(lock) * np.abs(x).max()
        g = -9.0
        if kind == "f2":
            seat = r5.housing(9103, C.housing, 120, 1500, 0.3, 0.12)
            lock = place(0.3, [(0, lock, 0), (0.002, peak1(seat) * np.abs(x).max(), -2)])
            g = -7.0
        x = x + np.vstack([place(dur, [(1.27, lock, g)])] * 2)
    if kind == "f3":
        tt = np.arange(int(0.16 * SR)) / SR
        ready = np.sin(2 * np.pi * 3330 * tt) * np.sin(np.pi * np.clip(tt / 0.16, 0, 1)) ** 2
        x = x + np.vstack([place(dur, [(1.28, ready * np.abs(x).max(), -24)])] * 2)
    x = np.vstack([eq(x[0], ("hp", 28), ("lp", 9000)), eq(x[1], ("hp", 28), ("lp", 9000))])
    x = level2(x, r9.LOAD_LEVEL)                     # the body at the wheel's level, then the impact on top
    hit = impact() * np.abs(x).max() * r2.db(1.5)
    x = x + np.vstack([place(dur, [(0, hit, 0)])] * 2)
    x = plate2(x, 0.24, decay=0.78, damp=0.72, bw=0.45, pre_ms=14, tail=1.0)
    return trim2(x, -55, 120)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    out = {}
    for kind, seed in (("e1", 6100), ("e2", 6200), ("e3", 6300)):
        for nb in (6, 3):
            x = sweep(kind, nb, seed + nb)
            out[f"{kind}_run{nb}"] = x
            o = np.zeros_like(x)
            k = min(len(c_open), x.shape[1])
            o[:, :k] = c_open[:k]
            out[f"{kind}_run{nb}_open"] = trim2(x + o, -50, 100)
    for k in ("f1", "f2", "f3"):
        out[f"{k}_load"] = our_load(k)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds = build()
    bad = []
    for k, v in sounds.items():
        m = r2.measure(v.mean(axis=0))
        sh, fall = r10.depth(v)
        peak = 20 * np.log10(np.abs(v).max())
        flags = []
        if peak > -3:
            flags.append("hot")
        if m["hi8k"] > 0.004:
            flags.append("hi8k")
        if "open" not in k and m["top_rise_ms"] < 4 and m["hi2k"] > 0.005:
            flags.append("snap")
        print(f"  {k:12s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(v.mean(axis=0)):6.1f} dBA  >2k {m['hi2k'] * 100:4.1f}%"
              f"  >4k {m['hi4k'] * 100:4.2f}%  top rise {m['top_rise_ms']:5.1f}  shares {sh}  40 dB in {fall:.2f} s  {' '.join(flags)}")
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
