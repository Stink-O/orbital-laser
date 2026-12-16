#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 8 (2026-12-06): the blade slide, variations on round 7's G3 Brush.

Kyle on round 7 (ui_render7.py): "the brush is probably the best out of the three, but you cant discern when there
multiple at all, maybe some variance in each blade that plays? iterate on bush, try be creative". So the brush stays
(soft, swelling in, no strike, no hard seat, its level) and each blade becomes audibly its own:

  - stereo, following the blade round the wheel: blade j of n stands at -90 + 360 j / n degrees (UplinkState, the first
    at the top, then clockwise), so a run travels top, right, bottom, left; each blade is placed left-right by where it
    stands (equal-power, at most 70% to a side). The game plays a stereo UI sound in stereo (its own click is stereo).
  - a soft articulation at each blade's start or end, never struck: a bristle catch (a 5 ms swell of fine bristle
    texture), a felt touch (a felt pad's low mode set going by a smooth swell), or a lift (the stroke's band rising a
    little as it leaves the surface).
  - real per-blade differences: each blade its own brush (stiffness: its band and how fast it swells; its felt's colour;
    its length and level), shuffled so nothing steps up or down a scale.
  - a clearer gap: shorter tails than round 7, and each blade ducked a little as the next begins.
  - a run with a shape: the first and the last blade special, the middle ones lighter.

  B1  catch      the brush with a bristle catch on each blade, colours shuffled, shorter tails, ducking, round the wheel
  B2  fan        a fan of different brushes: the first a full stroke, the middle light flicks, the last a felt touch
                 that settles; round the wheel
  B3  lift       short strokes that lift off at their ends (an audible end to each), the bottom of the wheel darker than
                 the top, round the wheel

Each as one blade, and as the six- and three-blade openings at the real stagger, without C's open sound (and the
six-blade one with it). Stereo .ogg (48 kHz); one blade is centred.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render8.py          # into review8/
"""
import argparse
import hashlib
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
import pedalboard as pb
from scipy.io import wavfile

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
import ui_render7 as r7
from ui_render import SR, eq, fade, follow, loud50, moving, noise, peak1
from ui_render4 import CLAMPED_PLATE, modal

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review8"
C = r5.PALETTES["c"]
BLADE_START, BLADE_STAGGER = 0.04, 0.026
BLADE_LEVEL = -36.0          # one blade alone (mono sum), as round 7's brush
PAN_MAX = 0.7


# ---------------------------------------------------------------- the brush and its articulations

def stroke(seed, lo, hi, rise, tau, tex=0.3, tex_hz=40.0, skin_f0=700.0, skin_mix=0.4, air=0.08, lift=0.0, dur=0.4,
           hump=0.65, hump_tau=0.018):
    """Round 7's brush stroke, opened up: the band lo..hi (soft slopes), a swell over `rise` s and a tail of `tau` s, the
    felt's unevenness (depth, rate), a thin felt skin's colour, a hint of air; `lift` raises the band by that share as
    the stroke leaves (an end you can hear)."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    # a soft swell, then a quick fall (hump: its share, hump_tau) onto the long gentle tail: each blade a breath you can
    # hear inside a run at 26 ms apart, never a strike
    env = hump * r7.swell(n, rise, hump_tau) + (1 - hump) * r7.swell(n, rise, tau)
    w = eq(noise(dur, seed + 5), ("lp", tex_hz), ("lp", tex_hz))
    env = env * (1 + tex * w / (np.abs(w).max() + 1e-9))
    fr = eq(noise(dur, seed), ("hp", lo), ("lp", hi))
    k = np.clip((t - rise) / (tau * 2.5), 0, 1)
    cut = hi * (0.9 + 0.1 * np.exp(-t / tau)) * (1 + lift * k ** 1.5)
    fr = peak1(moving(fr, pb.LowpassFilter(hi), "cutoff_frequency_hz", cut) * env)
    skin = peak1(modal(fr * 0.5, r5.shape(r5.damped(skin_f0, CLAMPED_PLATE, 0.012, [1.0, 0.6, 0.4, 0.3, 0.2, 0.1], 1.0), C.button), dur))
    a = eq(noise(dur, seed + 9), ("hp", lo * 2.2), ("hp", lo * 2.2), ("lp", hi * 1.5), ("lp", hi * 1.5))
    a = peak1(a * r7.swell(n, rise * 1.3, tau * 0.8))
    x = fr * (1 - skin_mix) + skin * skin_mix + a * air
    x = eq(x, ("hp", 150), ("hs", 4500, -4), ("lp", 7000))
    e = follow(x, 1.0, 10)
    last = np.nonzero(e > e.max() * r2.db(-45))[0][-1]
    return fade(x[:last + 1], 0.0, 30)


def catch(seed, centre=2600.0, ms=5.0):
    """A bristle catch: fine bristle texture swelling in over `ms` and gone in ~15 ms (a raised cosine in, never an
    edge): the moment the brush takes the surface."""
    n = int(0.03 * SR)
    t = np.arange(n) / SR * 1000
    x = eq(noise(0.03, seed), ("hp", centre * 0.6), ("hp", centre * 0.6), ("lp", centre * 1.7), ("lp", centre * 1.7))
    up = np.where(t < ms, (0.5 - 0.5 * np.cos(np.pi * t / ms)) ** 2, 1.0)
    return fade(peak1(x * up * np.exp(-np.clip(t - ms, 0, None) / 5.0)), 0.0, 5)


def touch(seed, f0=320.0, ms=8.0):
    """A felt touch: a felt pad's low modes set going by a smooth swell of noise (no impulse), ~40 ms."""
    n = int(0.05 * SR)
    t = np.arange(n) / SR * 1000
    exc = eq(noise(0.05, seed), ("lp", 1500)) * np.where(t < ms, (0.5 - 0.5 * np.cos(np.pi * t / ms)) ** 2, np.exp(-(t - ms) / 4))
    modes = r5.shape(r5.damped(f0, CLAMPED_PLATE, 0.03, [1.0, 0.7, 0.4, 0.3, 0.2, 0.1], 0.9), C.housing)
    return fade(peak1(modal(exc, modes, 0.06)), 0.0, 10)


def place2(total, parts):
    """Stereo place: (time, mono signal, gain dB, pan -1..1), equal-power, scaled so a centred sound is the mono signal in
    both channels (its loudness, measured on the channels' mean, unchanged)."""
    out = np.zeros((2, int(round(total * SR))))
    for t, x, g, p in parts:
        i = int(round(t * SR))
        n = min(len(x), out.shape[1] - i)
        if n <= 0:
            continue
        a = (np.clip(p, -1, 1) + 1) * np.pi / 4
        out[0, i:i + n] += x[:n] * r2.db(g) * np.cos(a) * np.sqrt(2)
        out[1, i:i + n] += x[:n] * r2.db(g) * np.sin(a) * np.sqrt(2)
    return out


def duck(parts, depth_db=-6.0, ramp=0.015):
    """Each blade turned down by depth_db (over `ramp` s) from where the next one begins: the gaps stay clear."""
    out = []
    for j, (t, x, g, p) in enumerate(parts):
        if j + 1 < len(parts):
            k = int((parts[j + 1][0] - t) * SR)
            gain = np.ones(len(x))
            if 0 <= k < len(x):
                r = min(int(ramp * SR), len(x) - k)
                gain[k:k + r] = np.linspace(1, r2.db(depth_db), r)
                gain[k + r:] = r2.db(depth_db)
            x = x * gain
        out.append((t, x, g, p))
    return out


def bearing_pan(j, n):
    """Blade j of n: its left-right place on the wheel (UplinkState: -90 + 360 j / n degrees, the first at the top)."""
    a = np.radians(-90.0 + 360.0 * j / max(n, 1))
    return PAN_MAX * float(np.cos(a)), float(np.sin(a))       # (pan, down: +1 at the bottom of the wheel)


# ---------------------------------------------------------------- the three variations

def blade(kind, j, n, rng, seed):
    """Blade j of a run of n: (sound, gain dB). j = -1: one blade alone, as the run's first."""
    pan, down = bearing_pan(max(j, 0), n)
    first, last = j <= 0, j == n - 1 and n > 1
    if kind == "b1":
        # each blade its own brush colour (shuffled factors, not a sequence), a bristle catch, shorter tails
        f = rng.choice([0.82, 0.9, 1.0, 1.1, 1.22, 0.95])
        x = stroke(seed, 300 * f, 1500 * f, rng.uniform(0.012, 0.016), rng.uniform(0.07, 0.10), skin_f0=700 * f)
        c = catch(seed + 3, 2400 * rng.uniform(0.85, 1.2))
        y = r7.place(len(x) / SR, [(0, x, 0), (0.002, c, -9)])
        g = 0.0 if first or last else rng.uniform(-3.0, -1.0)
    elif kind == "b2":
        if first:     # a full stroke
            y = stroke(seed, 280, 1450, 0.020, 0.13, skin_f0=650, air=0.1, hump=0.5, hump_tau=0.03)
            g = 0.0
        elif last:    # it settles: a stroke ending in a felt touch, swelling in under its end
            x = stroke(seed, 300, 1300, 0.016, 0.08, skin_f0=600)
            y = r7.place(len(x) / SR + 0.05, [(0, x, 0), (0.055, touch(seed + 4, 300), -6)])
            g = -1.0
        else:         # light flicks: shorter, stiffer or softer bristles each
            stiff = rng.uniform(0.85, 1.35)
            y = stroke(seed, 380 * stiff, 1900 * stiff, rng.uniform(0.012, 0.015), rng.uniform(0.045, 0.065), tex=0.4,
                       tex_hz=rng.uniform(30, 60), skin_f0=760 * stiff, skin_mix=0.3, hump=0.78, hump_tau=0.014)
            g = rng.uniform(-5.0, -3.0)
    else:  # b3: lifts, the bottom of the wheel darker than the top
        dark = 1 - 0.18 * (down + 1) / 2
        y = stroke(seed, 320 * dark, 1600 * dark, rng.uniform(0.013, 0.016), rng.uniform(0.045, 0.06), lift=0.45,
                   skin_f0=720 * dark, hump=0.75, hump_tau=0.014)
        g = 0.0 if first or last else -3.0
    return y, g, (0.0 if j < 0 else pan)


def run(kind, n, seed0):
    rng = np.random.default_rng(seed0)
    one, _, _ = blade(kind, -1, n, np.random.default_rng(seed0), seed0)
    gl = BLADE_LEVEL - loud50(one)
    times = BLADE_START + BLADE_STAGGER * np.arange(n) + rng.uniform(-0.003, 0.003, n)
    parts = []
    for j in range(n):
        y, g, p = blade(kind, j, n, rng, seed0 + 17 * j)
        parts.append((float(times[j]), y * r2.db(gl), g, p))
    parts = duck(parts, -6.0)
    return np.vstack([one * r2.db(gl)] * 2), place2(0.7, parts)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    out = {}
    for kind, seed0 in (("b1", 2100), ("b2", 2200), ("b3", 2300)):
        one, six = run(kind, 6, seed0)
        _, three = run(kind, 3, seed0 + 50)
        out[f"{kind}_blade"] = one
        out[f"{kind}_run6"] = six
        out[f"{kind}_run3"] = three
        o = np.zeros_like(six)
        n = min(len(c_open), six.shape[1])
        o[:, :n] = c_open[:n]
        out[f"{kind}_run6_open"] = six + o
    return out


# ---------------------------------------------------------------- checks and output

def heard(x, n, rise_db=3.0, fall_db=3.0):
    """How many of the run's n blades stand out as their own hump: in the 2 ms level (smoothed over 6 ms), a peak within
    26 ms of the blade's start at least rise_db over the dip before it, and a fall of at least fall_db after it before
    the next blade's own rise. Calibrated on round 7's brush (Kyle: "you cant discern when there multiple at all"),
    which this rates 1/6 and 0/3 (a looser count rated it 6/6: a figure must tell apart what he did)."""
    mono = x.mean(axis=0)
    h = int(0.002 * SR)
    lv = np.array([np.sqrt(np.mean(mono[i:i + h] ** 2)) + 1e-9 for i in range(0, len(mono) - h, h)])
    lv = 20 * np.log10(np.convolve(lv, np.ones(3) / 3, "same"))
    count = 0
    for j in range(n):
        a = int((BLADE_START + BLADE_STAGGER * j - 0.004) / 0.002)
        seg = lv[a:a + 15]
        if len(seg) < 4:
            continue
        pk = int(np.argmax(seg))
        after = lv[a + pk:a + pk + 20]
        if pk > 0 and seg[pk] - seg[:pk + 1].min() >= rise_db and seg[pk] - after.min() >= fall_db:
            count += 1
    return count


def check(sounds):
    bad = []
    for name, x in sounds.items():
        mono = x.mean(axis=0)
        m = r2.measure(mono)
        flags = []
        if "open" not in name:
            if m["attack_ms"] < 12:
                flags.append("sudden")
            if m["top_rise_ms"] < 4 and m["hi2k"] > 0.005:
                flags.append("snap")
        if 20 * np.log10(np.abs(x).max()) > -3:
            flags.append("hot")
        if m["hi8k"] > 0.004:
            flags.append("hi8k")
        if np.abs(x[:, [0, -1]]).max() > 1e-3:
            flags.append("ends")
        sep = 10 * np.log10((x[0] ** 2).sum() / ((x[1] ** 2).sum() + 1e-20) + 1e-20)
        runs = {"run6": 6, "run3": 3}
        nb = next((v for k, v in runs.items() if k in name and "open" not in name), 0)
        if nb:
            hb = heard(x, nb)
            if hb < (nb + 1) // 2:            # (reported for every run; fails only under half: round 7's brush was 1/6, 0/3)
                flags.append(f"blended({hb}/{nb})")
            name = f"{name} [{hb}/{nb}]"
        print(f"  {name:12s} {x.shape[1] / SR * 1000:4.0f} ms  peak {20 * np.log10(np.abs(x).max()):5.1f}  {loud50(mono):6.1f} dBA"
              f"  centroid {m['centroid']:5.0f}  >2k {m['hi2k'] * 100:4.1f}%  attack {m['attack_ms']:5.1f}  top rise {m['top_rise_ms']:5.1f}"
              f"  L/R {sep:+5.1f} dB  {' '.join(flags)}")
        if flags:
            bad.append(f"{name}: {' '.join(flags)}")
    return bad


def write_ogg2(x, path):
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        wavfile.write(f.name, SR, (np.clip(x.T, -1, 1) * 32767).round().astype(np.int16))
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f.name, "-c:a", "libvorbis", "-q:a", "6", "-ac", "2",
                        "-ar", str(SR), "-fflags", "+bitexact", "-flags:a", "+bitexact", "-map_metadata", "-1", str(path)],
                       check=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds = {}
    for k, v in build().items():
        v = np.vstack([fade(v[0], 0.0, 3.0), fade(v[1], 0.0, 3.0)])
        sounds[k] = v
    bad = check(sounds)
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for n, x in sounds.items():
            write_ogg2(x, tmp / f"{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
