#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 12 (2026-12-06): a load of our own, and three new blade openings.

Kyle on round 11 (ui_render11.py): "now make the load more unique, i also dont like theblade sounds. different enough
where someone might notice the difference".

LOAD: the sort of body stays (a dip, a rise, a landing, the low impact and sub swell he asked for), the identity
markers change, so a player who knows the beacon hears it is not the beacon:
  - the contour: a two-stage charge (a first climb to a held step, a breath, a second faster climb) then a lock, shorter
  - the voice: not the beacon's glassy partials but a darker energy voice of our own (FM-coloured, or a formant voice
    whose vowel opens as it climbs)
  - the voicing: stacked fifths (a root, its fifth and the fifth above that) instead of the beacon's harmonic series
  - one small signature element per take: a sub lock-in pulse, a reversed swell into the lock, or a short energy
    release after it
Kyle then: "the laser needs to sound intentionally different but subtle": the same level and calm, the identity changed
through those few details, not more layers; the impact and sub pulled back to felt, not booming.
  G1 related   the two-stage charge, an FM-coloured voice, the fifths, the sub lock-in pulse; the beacon's opening dip
  G2 between   the formant voice, the fifths, a reversed swell drawn into the lock
  G3 ours      the shortest: impact and sub swell, a dark FM voice climbing in two stages, and a short energy release
               after the lock; only a small dip left
Each at the wheel's level (the body at -30.9 dBA, the impact on top), clean (no grit, no snap on the front).

BLADE OPENING: one flowing sweep following the fan-out (as round 11: its length from the class, its stereo place from
the fan's bearing), three new directions, none of them noise:
  O1 online    a warm low power-up: a soft, deep two-voice tone (~65 Hz and its fifth, detuned left and right) under a
               lowpass that opens as the blades fan (~200 Hz -> ~1.8 kHz) and eases back as they settle
  O2 pad       a soft cinematic pad: one pitch (no chord) in many slightly detuned voices and its octave, wide, a little
               breath, blooming and settling, very smooth
  O3 pressure  a low sub pressure rising with the fan (~42 -> ~66 Hz) with a faint clean edge on top (one soft partial
               gliding with it near 2 kHz, 30 dB down): felt more than heard
Each as the six- and three-blade openings, with and without C's open sound.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render12.py          # into review12/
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
import ui_render11 as r11
from ui_render import SR, eq, fade, loud50, moving, noise, peak1, place
from ui_render9 import curve_at, osc
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review12"
C = r5.PALETTES["c"]


# ---------------------------------------------------------------- the load, ours

def fm(f, index, ratio=2.0, partials=((1, 1.0),)):
    """A sine at f phase-modulated by one at ratio x f with the given index (a darker, rounder FM voice)."""
    ph_m = 2 * np.pi * np.cumsum(f * ratio) / SR
    ph = 2 * np.pi * np.cumsum(f) / SR
    return sum(a * np.sin(k * ph + index * np.sin(ph_m)) for k, a in partials)


def formant_voice(f, vowel, seed):
    """A soft buzz on f (band-limited) through two formants moving with `vowel` (0 'oo' -> 1 'ah')."""
    src = osc(f, tuple((k, 1.0 / k) for k in range(1, 14)))
    src = eq(src, ("lp", 5000))
    y = np.zeros(len(src))
    for (lo, hi), g in (((320, 750), 1.0), ((800, 1250), 0.6)):
        fc = lo + (hi - lo) * vowel
        b = moving(src, pb.PeakFilter(cutoff_frequency_hz=lo, gain_db=18, q=4), "cutoff_frequency_hz", fc)
        y += eq(b, ("hp", lo * 0.6), ("lp", hi * 2.0)) * g
    return y


def two_stage(t, f_from, f_mid, f_to, t_start, t_step, t_breath, t_lock):
    """Our contour: a first climb to a held step, a breath, a second, faster climb to the lock."""
    s1 = np.clip((t - t_start) / (t_step - t_start), 0, 1)
    s1 = 0.5 - 0.5 * np.cos(np.pi * s1)
    s2 = np.clip((t - t_breath) / (t_lock - t_breath), 0, 1) ** 1.4
    f = f_from * (f_mid / f_from) ** s1
    return np.where(t < t_breath, f, f_mid * (f_to / f_mid) ** s2)


def lock_pulse(t_at, dur):
    """The sub lock-in: two soft sub pulses (~46 Hz) 90 ms apart, the second softer."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for dt, g in ((0.0, 1.0), (0.09, 0.6)):
        tt = t - t_at - dt
        a = np.where(tt > 0, np.minimum(tt / 0.012, 1) ** 2 * np.exp(-np.clip(tt, 0, None) / 0.07), 0)
        out += np.sin(2 * np.pi * 46 * np.clip(tt, 0, None)) * a * g
    return out


def release(dur=0.35, seed=0):
    """A short energy release after the lock: a soft tonal exhale (a gliding partial pair falling ~1.6 kHz -> 500 Hz
    under a closing lowpass), smooth, not a hiss."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    f = 500 + 1100 * np.exp(-t / 0.09)
    x = osc(f, ((1, 1.0), (2, 0.3))) + osc(f * 1.5, ((1, 0.4),))
    a = np.minimum(t / 0.02, 1) ** 2 * np.exp(-t / 0.11)
    return eq(x * a, ("lp", 2500), ("hp", 200))


def reverse_swell(dur=0.3, seed=0):
    """A reversed swell drawn into the lock: a short dark plate tail of a soft tone, played backwards."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    x = osc(np.full(n, 290.0), ((1, 1.0), (1.5, 0.5), (2.25, 0.25))) * np.exp(-t / 0.08)
    y = r2.plate(x * 0.5, 0.9, decay=0.5, damp=0.7, bw=0.5, pre_ms=0, tail=0.0)[:n]
    return peak1(y[::-1]) * np.linspace(0, 1, n) ** 1.5


def our_load(kind):
    dur = {"g1": 1.55, "g2": 1.45, "g3": 1.2}[kind]
    n = int(dur * SR)
    t = np.arange(n) / SR
    lock_t = {"g1": 1.05, "g2": 0.98, "g3": 0.78}[kind]
    # the contour: two stages, then the lock
    if kind == "g1":
        f = two_stage(t, 104, 165, 300, 0.16, 0.5, 0.58, lock_t)
        f = np.where(t < 0.16, 104 + (380 - 104) * np.exp(-t / 0.035), f)          # the beacon's dip kept
    elif kind == "g2":
        f = two_stage(t, 96, 150, 290, 0.12, 0.45, 0.53, lock_t)
        f = np.where(t < 0.12, 96 + (220 - 96) * np.exp(-t / 0.03), f)
    else:
        f = two_stage(t, 90, 140, 270, 0.08, 0.34, 0.41, lock_t)
        f = np.where(t < 0.08, 90 + (140 - 90) * np.exp(-t / 0.025), f)
    f = np.where(t > lock_t, f[int(lock_t * SR) - 1], f)
    a_v = curve_at(t, [(0, 0.5), (0.1, 0.35), (0.3, 0.7), (lock_t * 0.55, 0.85), (lock_t * 0.62, 0.7), (lock_t, 1.0),
                       (lock_t + 0.12, 0.45), (lock_t + 0.35, 0.12), (dur, 0.0)])
    # the voice
    if kind == "g2":
        vowel = np.clip((f - 96) / (290 - 96), 0, 1)
        voice = formant_voice(f, vowel, 12)
    else:
        idx = curve_at(t, [(0, 0.6), (lock_t, 1.6 if kind == "g3" else 1.1), (dur, 0.6)])
        voice = fm(f, idx, 2.0, ((1, 1.0), (2, 0.25)))
        voice = eq(voice, ("lp", 3600 if kind == "g3" else 4500))
    voice = peak1(voice) * a_v
    # the voicing: stacked fifths on the landing note, swelling in under the second climb
    root = f[int(lock_t * SR) - 1]
    a_ch = curve_at(t, [(0, 0.0), (lock_t * 0.5, 0.15), (lock_t, 0.9), (lock_t + 0.15, 0.6), (lock_t + 0.45, 0.15), (dur, 0.0)])
    chords = []
    for cents, ph in ((-5, 0.0), (5, 1.1)):
        d = 2 ** (cents / 1200)
        # (voiced an octave up, ~600-1800 Hz, so the landing has presence over the low voice)
        c = osc(np.full(n, root * 2 * d), ((1, 0.6),), ph) + osc(np.full(n, root * 3 * d), ((1, 0.5),), ph) + \
            osc(np.full(n, root * 4.5 * d), ((1, 0.34),), ph) + osc(np.full(n, root * 6 * d), ((1, 0.18),), ph) + \
            osc(np.full(n, root * d), ((1, 0.3),), ph)
        chords.append(c * a_ch)
    # depth: a warm octave-under shadow of the voice, the sub swell, the lock-in pulse
    shadow = eq(osc(f * 0.5, ((1, 1.0), (3, 0.12))) * a_v, ("lp", 280))
    f_deep = curve_at(t, [(0, 36), (lock_t, 46), (dur, 46)])
    deep = osc(f_deep) * curve_at(t, [(0, 0.0), (0.08, 0.4), (0.3, 0.8), (lock_t * 0.8, 0.5), (lock_t + 0.2, 0.15), (dur, 0.0)])
    # one signature element per take (restraint): G1 the sub lock-in pulse, G2 the reversed swell, G3 the release
    pulse = lock_pulse(lock_t, dur) if kind == "g1" else np.zeros(n)
    mono = voice * 0.6 + shadow * 0.2 + deep * 0.12 + pulse * 0.22
    x = np.vstack([mono + chords[0] * 0.7, mono + chords[1] * 0.7])
    if kind == "g2":
        rs = reverse_swell(0.3)
        x = x + np.vstack([place(dur, [(lock_t - 0.3, rs * np.abs(x).max(), -11)])] * 2)
    if kind == "g3":
        rl = release(0.35)
        x = x + np.vstack([place(dur, [(lock_t + 0.02, peak1(rl) * np.abs(x).max(), -12)])] * 2)
    x = np.vstack([eq(x[0], ("hp", 28), ("lp", 9000)), eq(x[1], ("hp", 28), ("lp", 9000))])
    x = level2(x, r9.LOAD_LEVEL)
    hit = r11.impact() * np.abs(x).max() * r2.db(-5.0)        # the impact felt, not booming
    x = x + np.vstack([place(dur, [(0, hit, 0)])] * 2)
    x = plate2(x, 0.16, decay=0.68, damp=0.72, bw=0.45, pre_ms=14, tail=0.8)
    return trim2(x, -55, 120)


# ---------------------------------------------------------------- the openings, new

def o1(n, seed, dur):
    """online: a warm low two-voice tone under a lowpass opening as the blades fan."""
    t = np.arange(int(dur * SR)) / SR
    t0, t1, t2 = r11.timing(n)
    k = np.clip((t - t0) / (t1 - t0 + 0.08), 0, 1)
    cut = curve_at(t, [(0, 180), (t0, 200), (t1 + 0.08, 3000), (t2 + 0.1, 1400), (t2 + 0.5, 900)])
    out = []
    for cents in (-6, 6):
        d = 2 ** (cents / 1200)
        src = osc(np.full(len(t), 65.4 * d), tuple((h, 1.0 / h) for h in range(1, 24))) + \
            osc(np.full(len(t), 98.0 * d), tuple((h, 0.6 / h) for h in range(1, 16))) + \
            osc(np.full(len(t), 261.6 * d), tuple((h, 0.5 / h) for h in range(1, 10)))
        y = moving(src, pb.LadderFilter(mode=pb.LadderFilter.Mode.LPF24, cutoff_hz=200, resonance=0.25, drive=1.0),
                   "cutoff_hz", cut)
        out.append(y * r11.sweep_env(t, n, rise=0.06))
    ang = r11.fan(t, n)
    pan = r8.PAN_MAX * 0.6 * np.cos(ang)
    a = (pan + 1) * np.pi / 4
    return np.vstack([out[0] * np.cos(a) * np.sqrt(2), out[1] * np.sin(a) * np.sqrt(2)])


def o2(n, seed, dur):
    """pad: one pitch in many detuned voices and its octave, wide, a little breath, blooming and settling."""
    rng = np.random.default_rng(seed)
    t = np.arange(int(dur * SR)) / SR
    t0, t1, t2 = r11.timing(n)
    env = curve_at(t, [(0, 0.0), (t0, 0.0), (t1 + 0.06, 0.85), (t1 + 0.15, 1.0), (t2 + 0.15, 0.55), (t2 + 0.6, 0.0)])
    L = np.zeros(len(t))
    R = np.zeros(len(t))
    for v in range(12):
        f = 220.0 * (2 if v % 3 == 2 else 1) * 2 ** (rng.uniform(-14, 14) / 1200)
        voice = osc(np.full(len(t), f), tuple((h, 1.0 / h ** 1.6) for h in range(1, 10)), rng.uniform(0, 6.28))
        p = rng.uniform(-0.8, 0.8)
        a = (p + 1) * np.pi / 4
        L += voice * np.cos(a)
        R += voice * np.sin(a)
    breath = eq(noise(len(t) / SR, seed)[:len(t)], ("hp", 300), ("lp", 1400), ("lp", 1400)) * 0.15 * np.abs(L).max()
    L, R = L + breath, R + np.roll(breath, 113)
    cut = curve_at(t, [(0, 700), (t1 + 0.1, 2400), (t2 + 0.6, 1200)])
    L = moving(L, pb.LowpassFilter(500), "cutoff_frequency_hz", cut) * env
    R = moving(R, pb.LowpassFilter(500), "cutoff_frequency_hz", cut) * env
    ang = r11.fan(t, n)
    bal = 0.25 * np.cos(ang)                                   # a gentle lean with the fan, the pad staying wide
    return np.vstack([L * (1 - bal), R * (1 + bal)])


def o3(n, seed, dur):
    """pressure: a low sub rising with the fan, a faint clean edge on top."""
    t = np.arange(int(dur * SR)) / SR
    t0, t1, t2 = r11.timing(n)
    f = curve_at(t, [(0, 42), (t1 + 0.06, 66), (t2 + 0.5, 60)])
    env = curve_at(t, [(0, 0.0), (t0, 0.0), (t1 + 0.06, 1.0), (t2 + 0.1, 0.6), (t2 + 0.55, 0.0)])
    sub = osc(f, ((1, 1.0), (2, 0.35), (3, 0.12))) * env
    edge = osc(f * 31.0, ((1, 1.0),)) * curve_at(t, [(0, 0.0), (t0 + 0.02, 0.0), (t1, 1.0), (t2, 0.3), (t2 + 0.2, 0.0)])
    edge = eq(edge, ("lp", 3000)) * r2.db(-30)      # faint: the ear hears it far more than the sub, so well under
    ang = r11.fan(t, n)
    return np.vstack([sub, sub]) + r11.to_stereo(edge, ang)


def opening(kind, n, seed):
    _, _, t2 = r11.timing(n)
    dur = t2 + 0.6
    x = {"o1": o1, "o2": o2, "o3": o3}[kind](n, seed, dur)
    x = np.vstack([eq(x[0], ("hp", 30), ("hs", 3500, -5), ("lp", 6000)), eq(x[1], ("hp", 30), ("hs", 3500, -5), ("lp", 6000))])
    x = plate2(x, 0.18 if kind != "o3" else 0.08, decay=0.6, damp=0.72, bw=0.45, pre_ms=12, tail=0.6)
    target = {"o1": -32.0, "o2": -32.0, "o3": -38.0}[kind]           # O3: felt more than heard (A-weighting barely hears sub)
    return level2(trim2(x, -50, 120), target)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    out = {}
    for kind, seed in (("o1", 7100), ("o2", 7200), ("o3", 7300)):
        for nb in (6, 3):
            x = opening(kind, nb, seed + nb)
            out[f"{kind}_run{nb}"] = x
            o = np.zeros_like(x)
            k = min(len(c_open), x.shape[1])
            o[:, :k] = c_open[:k]
            out[f"{kind}_run{nb}_open"] = trim2(x + o, -50, 100)
    for k in ("g1", "g2", "g3"):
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
              f"  >4k {m['hi4k'] * 100:4.2f}%  shares {sh}  40 dB in {fall:.2f} s  {' '.join(flags)}")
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
