#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 6 (2026-12-06): blade slides and a remade select, on round 5's C Padded.

Kyle picked round 5's C (ui_render5.py, palette "c"). Then: "there should be some sounds for when the blades slide out
and they play for each blade in a satisfying way ... maybe in essence C but more of a slight woosh sound, but not a woosh
sound some thing similar", and of the game's button click the wheel plays today: "i want it to sound pretty much the
same, but different" ("more technical sounding").

1. Blade slides. The wheel opens with its class's blades (3 to 7) sliding out one after another: UplinkState.openBlades()
   starts blade j at 0.04 + 0.026 j s, each eases from -55 degrees to its place (ease rate 0.15 a sixtieth of a second:
   its speed falls as exp(-t / 0.103 s), 90% there after ~0.21 s). So each blade's sound is a padded body set going by
   friction whose strength follows that speed (fast at once, slowing, settling), C's materials resonating it: an object
   gliding, not air. Per blade: its own seed, its body's modes moved by up to +-2.5% at random (never stepping up or down
   a scale), +-3 ms of timing, and a gentle swell then fall in level across the run.
     S1  felt rail       a padded composite slider on a felt rail; a little air from the felt; a tiny damped seat
     S2  drawer          a cushioned drawer: heavier body, almost no air, a soft cushioned stop
     S3  sleeve          a light sleeve gliding on a rod: the most glide, still coloured by the object; no seat
   Each rendered as one blade, and as the run in context: C's open sound and six blades at the real stagger (and a
   three-blade class).

2. Select, remade. Minecraft's ui.button.click (random/click_stereo, read from the local asset cache for analysis only:
   never copied into the repo or shipped) is a bright 2 ms tick (3-8 kHz) and a plastic body ringing at ~1.28 kHz (with
   ~960, ~1.5k, ~2.49k and a weak 266 Hz), down 20 dB in ~19 ms, 64% of its energy in 1-2 kHz, after ~70 ms of silence
   in the file. Built here from scratch as Faust modal models with those anatomies, without the leading silence:
     K1  close           the same anatomy, our own modes and contact: as near as it gets
     K2  machined        a stiffer, slightly inharmonic body that rings shorter, a cleaner tick and a tight second seat
                         3.5 ms after it, a faint electronic edge (a 7 ms partial at ~3.3 kHz, 22 dB down)
     K3  padded          the click's anatomy in C Padded's materials (its button), so it sits with the set
   Rendered at the base pitch (the game varies the pitch per action, as WheelChoices.click does today) and as the wheel
   plays its select (pitch 1.3: the game's playback rate), level-matched to the original as the wheel plays it
   (volume 0.6).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render6.py          # into review6/
    ... ui_render6.py --check | --sheet out.png | --ref PATH_TO_click_stereo.ogg (the reference files, git-ignored)
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
from ui_render import SR, eq, fade, loud50, noise, peak1, place, write_ogg
from ui_render4 import CLAMPED_PLATE, FREE_BAR, THICK_PLATE, modal, strike

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review6"
C = r5.PALETTES["c"]
BLADE_START, BLADE_STAGGER, BLADE_TAU = 0.04, 0.026, 1.0 / (60 * np.log(1 / 0.85))
SELECT_PITCH, SELECT_VOL = 1.3, 0.6
REF_LEVEL = -25.0     # the original click as the wheel plays its select (pitch 1.3, volume 0.6): loudest 50 ms, dBA, measured
BLADE_LEVEL = -32.0                                # one blade alone
RUN_LEVEL = -27.0                                  # six blades together (without the open sound)


# ---------------------------------------------------------------- 1. blade slides

def friction(dur, seed, lo, hi, tau=BLADE_TAU, power=1.5, att_ms=4.0):
    """Felt friction: seeded noise band-limited lo..hi, its strength following the blade's speed (exp(-t/tau), to the
    `power`) after a short soft start; smooth, no stick-slip grit."""
    x = noise(dur, seed)
    x = eq(x, ("hp", lo), ("hp", lo), ("lp", hi), ("lp", hi))
    t = np.arange(len(x)) / SR
    env = np.exp(-t / tau) ** power * np.clip(t / (att_ms / 1000), 0, 1) ** 2
    return x * env


def slide(seed, kind, jitter, dur=0.24):
    """One blade's slide. `jitter`: this blade's mode shift (a ratio near 1). Each is a soft release as the blade leaves
    (a padded strike), a short glide whose friction follows the blade's speed through the object's own resonances (more
    body than air), and a soft seat as it lands: a run is then a cascade of releases and, ~0.13 s later, of seats."""
    if kind == "s1":     # felt rail: padded composite slider, a little air from the felt
        modes = r5.shape(r5.damped(620 * jitter, CLAMPED_PLATE, 0.05, [1.0, 0.7, 0.45, 0.35, 0.22, 0.15], 0.9)
                         + [(240.0 * jitter, 0.06, 0.6)], C.button)
        exc = place(dur, [(0, friction(dur, seed, 400, 2400, power=2.4), 0), (0, strike(seed + 1, 2200 * C.button.hard, sharp=1.5, dur=0.01), -4.4)])
        body = peak1(modal(exc, modes, dur))
        air = peak1(friction(dur, seed + 7, 700, 3000, power=2.6)) * 0.08
        seat = r5.housing(seed + 3, C.housing, 300 * jitter, 1300, 0.1, 0.035)
        x = place(dur + 0.05, [(0, body + air, 0), (0.13, seat, -11)])
    elif kind == "s2":   # cushioned drawer: heavier body, no air, a soft cushioned stop
        modes = r5.shape(r5.damped(230 * jitter, CLAMPED_PLATE, 0.06, [1.0, 0.8, 0.55, 0.45, 0.3, 0.2], 0.8)
                         + r5.damped(520 * jitter, CLAMPED_PLATE, 0.04, [0.6, 0.4, 0.25, 0.15, 0.1, 0.05], 0.9), C.housing)
        exc = place(dur, [(0, friction(dur, seed, 250, 1600, power=2.0), 0), (0, strike(seed + 1, 1600 * C.housing.hard, sharp=1.6, dur=0.012), -6)])
        body = peak1(modal(exc, modes, dur))
        stop = r5.housing(seed + 3, C.housing, 200 * jitter, 1200, 0.12, 0.045)
        x = place(dur + 0.05, [(0, body, 0), (0.12, stop, -8)])
    else:                # sleeve on a rod: the most glide, still the object's ring; no seat
        modes = r5.shape(r5.damped(900 * jitter, THICK_PLATE, 0.03, [1.0, 0.6, 0.4, 0.25, 0.15], 1.0)
                         + r5.damped(1350 * jitter, FREE_BAR, 0.02, [0.4, 0.15, 0.05, 0.02], 0.8), C.latch)
        exc = place(dur, [(0, friction(dur, seed, 500, 3200, power=2.0, att_ms=6), 0), (0, strike(seed + 1, 2600 * C.latch.hard, sharp=1.4, dur=0.01), -8)])
        body = peak1(modal(exc, modes, dur))
        air = peak1(friction(dur, seed + 7, 800, 3500, power=2.2, att_ms=6)) * 0.2
        x = body + air
    x = eq(x, ("hp", 90), ("hs", 5000, -3), ("lp", 8000))
    return fade(x, 0.5, 50)


def blade_set(kind, n, seed0):
    """The run's blades: (time, sound, gain) at the real stagger, varied."""
    rng = np.random.default_rng(seed0)
    shifts = 1 + rng.uniform(-0.025, 0.025, n)
    times = BLADE_START + BLADE_STAGGER * np.arange(n) + rng.uniform(-0.003, 0.003, n)
    k = np.arange(n) / max(n - 1, 1)
    gains = -2.5 * (1 - np.sin(np.pi * np.clip(k * 1.25, 0, 1))) - 2.0 * k     # a swell in, then a gentle fall
    return [(float(times[j]), slide(seed0 + 17 * j, kind, float(shifts[j])), float(gains[j])) for j in range(n)]


def level(x, target):
    return x * r2.db(target - loud50(x))


def slides():
    """{name: signal}: per candidate one blade, a six-blade run with the open sound, a three-blade run with it."""
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")     # round 5's C open, as picked (finished at its level)
    out = {}
    for kind, seed0 in (("s1", 600), ("s2", 700), ("s3", 800)):
        one = level(slide(seed0, kind, 1.0), BLADE_LEVEL)
        six = place(0.6, blade_set(kind, 6, seed0))
        g = RUN_LEVEL - loud50(six)
        three = place(0.5, blade_set(kind, 3, seed0 + 50))
        out[f"{kind}_blade"] = one
        out[f"{kind}_run6"] = place(0.65, [(0, c_open, 0), (0, six * r2.db(g), 0)])
        out[f"{kind}_run3"] = place(0.6, [(0, c_open, 0), (0, three * r2.db(g), 0)])
    return out


# ---------------------------------------------------------------- 2. select

def tick(seed, lo=2500, hi=7500, ms=1.6):
    """The click's front: a band-limited burst, ms long."""
    x = noise(ms / 1000 + 0.004, seed)
    x = eq(x, ("hp", lo), ("hp", lo), ("lp", hi), ("lp", hi))
    n = int(ms * SR / 1000)
    env = np.zeros(len(x))
    env[:n] = np.hanning(n + 2)[1:-1]
    return peak1(x * env)


def selects():
    s = {}
    # K1: the click's anatomy: tick, then the plastic body (~1.28k and its neighbours, a weak low)
    body1 = [(1281, 0.057, 1.0), (958, 0.035, 0.32), (1507, 0.035, 0.4), (1830, 0.022, 0.4), (2487, 0.024, 0.85),
             (3150, 0.012, 0.45), (266, 0.07, 0.15)]
    k1 = place(0.12, [(0, tick(901, 2500, 9000, 3.0), -7), (0.0012, peak1(modal(strike(902, 6000, sharp=0.15, dur=0.004), body1, 0.12)), 0)])
    s["k1"] = k1
    # K2: machined: stiffer and a little inharmonic, shorter ring; a cleaner tick; a tight seat 3.5 ms later; a faint edge
    body2 = [(1302, 0.042, 1.0), (1001, 0.026, 0.28), (1561, 0.028, 0.38), (1947, 0.018, 0.38), (2611, 0.02, 0.8),
             (3370, 0.012, 0.4), (281, 0.05, 0.5)]
    seat2 = [(1302 * 1.01, 0.03, 1.0), (2611, 0.016, 0.4), (281, 0.03, 0.3)]
    t = np.arange(int(0.007 * SR)) / SR
    edge = np.sin(2 * np.pi * 3300 * t) * np.hanning(len(t))
    k2 = place(0.12, [(0, tick(911, 3000, 9000, 2.0), -8), (0.0010, peak1(modal(strike(912, 7000, sharp=0.1, dur=0.004), body2, 0.12)), 0),
                      (0.0045, peak1(modal(strike(913, 5000, sharp=0.15, dur=0.004), seat2, 0.08)), -9), (0.0015, edge, -22)])
    s["k2"] = k2
    # K3: the click's anatomy in C Padded's button (the cap's first mode at ~1.28k), contact a little harder than C's
    padded = r5.shape(r5.damped(1281 / C.button.f, CLAMPED_PLATE, 0.05, [1.0, 0.5, 0.7, 0.7, 0.6, 0.45], 0.7)
                      + [(266 / C.button.f, 0.06, 0.15)], C.button)
    k3 = place(0.12, [(0, tick(921, 2500, 7000, 3.0), -7), (0.0015, peak1(modal(strike(922, 4500, sharp=0.3, dur=0.004), padded, 0.12)), 0)])
    s["k3"] = k3
    out = {}
    for k, x in s.items():
        x = eq(x, ("hp", 120), ("lp", 12000))
        x = fade(x, 0.0, 25)
        played = pitch(x, SELECT_PITCH)
        g = REF_LEVEL - loud50(played)                  # level-matched to the original as the wheel plays its select
        out[f"{k}_base"] = x * r2.db(g)
        out[f"{k}_select"] = played * r2.db(g)
    return out


def pitch(x, p):
    """The game's pitch: the sound played p times faster (and higher), as OpenAL does."""
    up, down = 10, int(round(10 * p))
    return resample_poly(x, up, down)


def reference(path):
    """The original, for the page only (git-ignored): as the file is, and as the wheel plays its select (pitch 1.3,
    volume 0.6), its leading silence trimmed so it lines up with ours."""
    x, sr = sf.read(path)
    m = x.mean(axis=1) if x.ndim == 2 else x
    m = resample_poly(m, SR, sr) if sr != SR else m
    i = int(np.nonzero(np.abs(m) > np.abs(m).max() * 0.05)[0][0] - 0.002 * SR)
    m = m[max(i, 0):]
    return {"original_base": m * SELECT_VOL, "original_select": pitch(m, SELECT_PITCH) * SELECT_VOL}


# ---------------------------------------------------------------- checks and output

def check(sounds):
    bad = []
    for n, x in sounds.items():
        peak = 20 * np.log10(np.abs(x).max() + 1e-12)
        E = np.abs(np.fft.rfft(x)) ** 2
        f = np.fft.rfftfreq(len(x), 1 / SR)
        hi8 = E[f > 8000].sum() / E.sum()
        ends = max(abs(x[0]), abs(x[-1]))
        flags = []
        if peak > -1.0:
            flags.append("hot")
        if hi8 > (0.05 if n.startswith("k") else 0.01):     # (the original click has 3.7% over 8 kHz)
            flags.append("hi8k")
        if ends > 1e-3:
            flags.append("ends")
        print(f"  {n:16s} {len(x) / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(x):6.1f} dBA  >8k {hi8 * 100:5.2f}%  {' '.join(flags)}")
        if flags:
            bad.append(f"{n}: {' '.join(flags)}")
    return bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--ref", type=Path, help="Minecraft's click_stereo.ogg from the local asset cache (reference only)")
    args = ap.parse_args()
    sounds = {**slides(), **selects()}
    sounds = {k: fade(v, 0.3, 3.0) for k, v in sounds.items()}
    bad = check(sounds)
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for n, x in sounds.items():
            write_ogg(x, tmp / f"{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    if args.ref:
        ref = args.out / "reference"
        ref.mkdir(exist_ok=True)
        for n, x in reference(args.ref).items():
            write_ogg(fade(x, 0.0, 3.0), ref / f"{n}.ogg")
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
