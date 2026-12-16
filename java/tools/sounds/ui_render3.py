#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 3 (2026-12-06): round 2 smoothed and pulled back.

Kyle on round 2 (ui_render.py): "too rought sounding, and not very subtle", "however not very slopp, steps in the right
direction". So this keeps what round 2 got right (Surge XT voices through DawDreamer, real body and weight, clear
presence, no chimes or notes stepping a scale, polish from proper effects) and changes only the roughness and the
loudness: no saturation, waveshapers, bitcrush, sample-rate drops, glitch grains or buzzers (the clean patches tap3,
tick3, body3, low3 in ui_patches.json), soft but defined fronts, short (most 40-130 ms, open/close/load at most 300),
and quiet: 4-8 dB under the game's click (-22 dBA, the same measure as rounds 1 and 2), hover about 10 dB under.

  A  soft      the softest, most minimal: round 2's servo knocks and seats as soft taps, a small room
  B  weighted  soft with a little more body: round 2's bulkhead weight, made clean, a short clean plate
  C  clear     smooth with a touch more presence: round 2's signal clarity without the glitches

Round 2's code and files are untouched (ui_render.py renders them; this imports its building blocks).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render3.py            # into review3/
    ... ui_render3.py --check | --sheet out.png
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
from scipy.signal import butter, sosfilt

import ui_render as r2
from ui_render import (NAMES, S, SR, curve, drop, eq, fade, follow, hp, loud50, moving, noise, peak1, place, plate,
                       room, sequence, sheet, soft, write_ogg)

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review3"

# loudest 50 ms, A-weighted dB; the game's click as the wheel plays it today is about -22
LEVEL = {"hover": -32.0, "turn": -29.5, "select": -28.5, "on": -28.5, "off": -29.5, "confirm": -27.5, "load": -26.0,
         "deny": -28.5, "warn": -27.5, "stop": -26.5, "open": -28.5, "close": -29.5}
MAX_LEN = {"hover": 0.09, "turn": 0.14, "select": 0.13, "on": 0.14, "off": 0.13, "confirm": 0.20, "load": 0.30,
           "deny": 0.20, "warn": 0.26, "stop": 0.27, "open": 0.30, "close": 0.30}
CENTROID = (450.0, 1800.0)   # Hz, energy-weighted: some top kept, smooth
CENTROID_LOW = {"deny": 380.0, "warn": 380.0, "stop": 380.0, "load": 380.0}   # the muted "no" and the low ones
MAX_HI4K = 0.03
MAX_HI8K = 0.002
MAX_HARSH = 0.25             # energy 2-5 kHz against the body (150 Hz-2 kHz): no harsh band
MIN_TOP_RISE_MS = 1.0        # soft front: the 2-8 kHz band's 10->90% rise
MAX_ATTACK_MS = 14.0         # defined onset (not mushy): the loudest 1 ms RMS frame this soon after the start (single-onset sounds)
PEAK_MAX = -6.0
EASE_MS = 4.0
BRIGHT = 1.6                 # every voice's filter cutoff over the number written in the sets
TICK_DB = 5.0                # every tick layer this much over the gain written in the sets
LOW_DB = -3.0                # every low layer this much under the gain written in the sets
MULTI = ("turn", "on", "confirm", "deny", "warn", "open", "close")   # sounds with more than one onset
TRIM_DB = -40.0
TRIM_LONG = {"load": -50.0}   # the load is let settle


# ---------------------------------------------------------------- clean voices

def tap(note, decay=40, cut=900, feg=24, semis=3.0, drop_ms=8, length=0.12, soft_ms=1.5):
    over = {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{round(cut * BRIGHT)} Hz",
            "A Filter 1 FEG Mod Amount": f"{feg + 6} semitones"}
    return soft(peak1(S.render("tap3", note, 0.01, length, 100, over, {"A Pitch": drop(semis, drop_ms, length)})), soft_ms)


def tick(note, decay=14, cut=1500, top=2600, length=0.05, soft_ms=1.5):
    x = S.render("tick3", note, 0.005, length, 100, {"A Amp EG Decay": f"{decay} ms",
                                                      "A Filter 1 Cutoff": f"{round(cut * BRIGHT)} Hz"})
    return tagged(soft(peak1(eq(x, ("lp", top * 1.3), ("lp", top * 2.0))), soft_ms), "tick")


def body(note, decay=60, cut=900, feg=24, semis=3.0, drop_ms=15, length=0.2, soft_ms=2.5):
    over = {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{round(cut * BRIGHT)} Hz",
            "A Filter 1 FEG Mod Amount": f"{feg + 6} semitones"}
    return soft(peak1(S.render("body3", note, 0.01, length, 100, over, {"A Pitch": drop(semis, drop_ms, length)})), soft_ms)


def low(note, decay=110, semis=3.0, drop_ms=30, length=0.3):
    return tagged(peak1(S.render("low3", note, 0.01, length, 100, {"A Amp EG Decay": f"{decay} ms"},
                                 {"A Pitch": drop(semis, drop_ms, length)})), "low")


def whoosh(dur, seed, lo=450, peak=2000, rise=0.55):
    """A smooth, airy breath: seeded noise under a plain lowpass that opens and closes with a smooth swell (no resonance,
    no drive), kept between 250 Hz and ~3 kHz."""
    x = noise(dur, seed)
    n = len(x)
    k = int(n * rise)
    env = np.concatenate([curve(k, 0.0, 1.0, 1.0), curve(n - k, 1.0, 0.0, 1.0)]) ** 1.5
    cut = np.concatenate([curve(k, lo, peak, 1.0, log=True), curve(n - k, peak, lo, 1.0, log=True)])
    y = moving(x * env, pb.LowpassFilter(lo), "cutoff_frequency_hz", cut)
    y = moving(y, pb.LowpassFilter(lo), "cutoff_frequency_hz", cut)
    return peak1(eq(y, ("hp", 250), ("hp", 250), ("lp", 3200)))


def mix(total, parts):
    """place() with the set-wide trims: ticks up by TICK_DB, lows down by LOW_DB (parts tagged by the voice that made them)."""
    return place(total, [(t, x, g + {"tick": TICK_DB, "low": LOW_DB}.get(getattr(x, "voice", ""), 0.0)) for t, x, g in parts])


class Voice(np.ndarray):
    pass


def tagged(x, voice):
    v = np.asarray(x).view(Voice)
    v.voice = voice
    return v


def bus(x, rmix=0.08, pmix=0.0, pdecay=0.3):
    """Clean polish: a gentle EQ, a small room, a short clean plate. No compression, no saturation."""
    x = eq(x, ("hp", 55), ("hs", 4500, -3), ("lp", 8000))
    if pmix:
        x = plate(x, pmix, decay=pdecay, damp=0.65, bw=0.6, pre_ms=4, tail=0.25)
    return room(x, rmix, 0.08, 9)


# ---------------------------------------------------------------- set A: soft (the servo's knocks, softly)

def a_set():
    s = {}
    s["hover"] = bus(mix(0.06, [(0, tap(72, 20, 1400, 20, 2, 6, 0.06), 0), (0.001, tick(84, 8, 1600, 2600, 0.03), -14)]), 0.05)
    s["turn"] = bus(mix(0.1, [(0, tap(67, 25, 850, 8, 2, 6, 0.06), 0), (0.034, tap(69, 20, 800, 6, 2, 6, 0.06), -6)]))
    s["select"] = bus(mix(0.1, [(0, tap(62, 40, 1300), 0), (0.002, tick(79), -11)]))
    s["on"] = bus(mix(0.11, [(0, tick(74, 12, 1300, 2200), -18), (0.012, tap(64, 40, 1100, 16), 0)]))
    s["off"] = bus(mix(0.1, [(0, tap(60, 35, 1000), 0), (0.02, tick(76, 14, 1300, 2000), -12)]))
    s["confirm"] = bus(mix(0.17, [(0, tap(62, 35, 1300), -2), (0.002, tick(79), -11), (0.07, tap(57, 55, 1200, 24, 3, 10, 0.12), 0)]))
    s["load"] = bus(mix(0.4, [(0, tap(55, 100, 1200, 26, 3, 10, 0.22), 0), (0, low(43, 420, 3, 45, 0.4), -6),
                                 (0.002, tick(77, 16), -9)]), 0.1, 0.06)
    s["deny"] = bus(mix(0.16, [(0, tap(52, 35, 700, 18), 0), (0.002, tick(70, 12, 1100, 1900), -14), (0.075, tap(52, 35, 650, 18), -3)]))
    s["warn"] = bus(mix(0.22, [(0, tap(57, 50, 1000), 0), (0, low(45, 70, 3, 25, 0.12), -10),
                                 (0.13, tap(57, 45, 950), -3), (0.13, low(45, 60, 3, 25, 0.1), -13)]))
    s["stop"] = bus(mix(0.24, [(0, tap(50, 80, 1000, 26, 3, 12, 0.18), 0), (0, low(40, 140, 3, 35, 0.24), -6),
                                 (0.002, tick(74, 18, 1300, 2200), -9)]), 0.1, 0.06)
    s["open"] = bus(mix(0.26, [(0, whoosh(0.2, 31, 450, 2000, 0.6), -6), (0.17, tap(64, 35, 1200), -4)]))
    s["close"] = bus(mix(0.24, [(0, whoosh(0.18, 32, 450, 1700, 0.35), -6), (0.13, tap(58, 40, 1100), 0)]))
    return s


# ---------------------------------------------------------------- set B: weighted (the bulkhead's weight, clean)

def b_set():
    p = dict(pmix=0.08, pdecay=0.3)
    s = {}
    s["hover"] = bus(mix(0.07, [(0, body(64, 25, 1200, 20, 2, 8, 0.07), 0), (0.001, tick(82, 8, 1500, 2400, 0.03), -15)]), 0.06)
    s["turn"] = bus(mix(0.11, [(0, body(59, 35, 1100, 22, 2, 10, 0.08), 0), (0.036, body(61, 30, 1000, 20, 2, 10, 0.07), -6)]), **p)
    s["select"] = bus(mix(0.12, [(0, body(55, 50, 1100), 0), (0, low(43, 50, 3, 20, 0.12), -10), (0.002, tick(77), -12)]), **p)
    s["on"] = bus(mix(0.12, [(0, tick(79), -10), (0.012, body(57, 50, 1200), 0), (0.012, low(45, 45, 3, 20, 0.1), -12)]), **p)
    s["off"] = bus(mix(0.11, [(0, body(53, 45, 900), 0), (0, low(41, 45, 3, 20, 0.1), -12), (0.02, tick(74, 14, 1300, 2000), -14)]), **p)
    s["confirm"] = bus(mix(0.18, [(0, body(55, 40, 1485), -2), (0.07, body(50, 70, 1350, 24, 3, 18, 0.12), 0),
                                    (0.07, low(38, 80, 3, 25, 0.12), -12)]), **p)
    s["load"] = bus(mix(0.4, [(0, body(48, 150, 1485, 26, 3, 20, 0.24), 0), (0, low(36, 420, 3, 45, 0.4), -6),
                                 (0.002, tick(75, 16), -7)]), 0.08, 0.1, 0.3)
    s["deny"] = bus(mix(0.17, [(0, body(47, 45, 877, 18), 0), (0.002, tick(70, 12, 1100, 1900), -13), (0.075, body(47, 45, 810, 18), -3),
                                 (0, low(35, 50, 2, 20, 0.1), -17)]), **p)
    s["warn"] = bus(mix(0.23, [(0, body(50, 60, 1350), 0), (0.002, tick(74, 14, 1300, 2200), -12), (0, low(38, 80, 3, 25, 0.12), -10),
                                 (0.13, body(50, 55, 1282), -3), (0.13, low(38, 70, 3, 25, 0.1), -13)]), **p)
    s["stop"] = bus(mix(0.25, [(0, body(48, 120, 1700, 26, 3, 22, 0.22), 0), (0, low(36, 180, 3, 40, 0.25), -10),
                                 (0.002, tick(72, 18, 1300, 2200), -10)]), 0.08, 0.1, 0.38)
    s["open"] = bus(mix(0.27, [(0, whoosh(0.2, 33, 400, 1800, 0.6), -7), (0.17, body(57, 50, 1100), -3),
                                 (0.17, low(45, 50, 3, 20, 0.1), -14)]), **p)
    s["close"] = bus(mix(0.25, [(0, whoosh(0.18, 34, 400, 1600, 0.35), -7), (0.13, body(52, 55, 1000), 0),
                                  (0.13, low(40, 60, 3, 20, 0.1), -12)]), **p)
    return s


# ---------------------------------------------------------------- set C: clear (the signal's presence, smooth)

def c_set():
    p = dict(rmix=0.07, pmix=0.07, pdecay=0.28)
    s = {}
    s["hover"] = bus(mix(0.06, [(0, tick(82, 10, 2000, 2720, 0.04), -5), (0.001, tap(74, 18, 1600, 20, 2, 6, 0.05), -6)]), 0.05)
    s["turn"] = bus(mix(0.1, [(0, tick(78, 12, 1800, 2560), -7), (0.001, tap(69, 25, 1500, 22, 2, 6, 0.06), 0),
                                (0.032, tick(78, 10, 1700, 2400), -13), (0.033, tap(70, 20, 1400, 20, 2, 6, 0.06), -6)]), **p)
    s["select"] = bus(mix(0.11, [(0, tap(65, 35, 1700), 0), (0.002, tick(78, 14, 2000, 2720), -9)]), **p)
    s["on"] = bus(mix(0.12, [(0, tick(80, 12, 2000, 2720), -8), (0.012, tap(67, 35, 1800), 0)]), **p)
    s["off"] = bus(mix(0.11, [(0, tap(62, 35, 1300), 0), (0.02, tick(75, 14, 1500, 2240), -12)]), **p)
    s["confirm"] = bus(mix(0.17, [(0, tap(65, 30, 1600), -2), (0.002, tick(78, 12, 1900, 2560), -11),
                                    (0.07, tap(60, 50, 1500, 24, 3, 10, 0.1), 0), (0.072, tick(73, 16, 1700, 2400), -11)]), **p)
    s["load"] = bus(mix(0.4, [(0, tap(57, 100, 1500, 26, 3, 10, 0.22), 0), (0, low(45, 420, 3, 45, 0.4), -7),
                                 (0.002, tick(77, 18, 2000, 2720), -9)]), 0.07, 0.1, 0.34)
    s["deny"] = bus(mix(0.16, [(0, tap(55, 35, 900, 20), 0), (0.002, tick(68, 12, 1200, 1600), -15),
                                 (0.075, tap(55, 35, 850, 20), -3), (0.077, tick(68, 12, 1200, 1600), -18)]), **p)
    s["warn"] = bus(mix(0.22, [(0, tap(60, 45, 1300), 0), (0.002, tick(73, 14, 1600, 2240), -12), (0, low(48, 70, 3, 25, 0.12), -12),
                                 (0.13, tap(60, 40, 1250), -3), (0.132, tick(73, 14, 1600, 2240), -15)]), **p)
    s["stop"] = bus(mix(0.24, [(0, tap(53, 80, 1300, 26, 3, 12, 0.18), 0), (0, low(43, 140, 3, 35, 0.24), -7),
                                 (0.002, tick(72, 20, 1700, 2400), -10)]), 0.07, 0.1, 0.34)
    s["open"] = bus(mix(0.26, [(0, whoosh(0.2, 35, 500, 2600, 0.6), -6), (0.17, tap(67, 30, 1600), -3),
                                 (0.172, tick(80, 12, 2000, 2720), -12)]), **p)
    s["close"] = bus(mix(0.24, [(0, whoosh(0.18, 36, 500, 2300, 0.35), -6), (0.13, tap(62, 35, 1400), 0),
                                  (0.132, tick(75, 12, 1700, 2400), -13)]), **p)
    return s


SETS = {"a": ("Soft", a_set), "b": ("Weighted", b_set), "c": ("Clear", c_set)}


# ---------------------------------------------------------------- finishing and checking

def finish(x, name):
    x = sosfilt(butter(2, 25, "hp", fs=SR, output="sos"), x)
    x = r2.ease_top(x, EASE_MS)
    env = follow(x, 0.5, 5)
    last = np.nonzero(env > env.max() * r2.db(TRIM_LONG.get(name, TRIM_DB)))[0][-1]
    x = x[:min(len(x), last + int(0.004 * SR))]
    x = fade(x, 0.5, min(40.0, len(x) / SR * 1000 * 0.3))
    x = x - x.mean() * np.hanning(len(x)) / np.hanning(len(x)).mean()
    x = fade(x, 0.5, 2.0)
    return x * r2.db(LEVEL[name] - loud50(x))


def check(key, sounds):
    bad, table = [], {}
    for n in NAMES:
        x = sounds[n]
        m = r2.measure(x)
        E = np.abs(np.fft.rfft(x)) ** 2
        f = np.fft.rfftfreq(len(x), 1 / SR)
        m["harsh"] = float(E[(f > 2000) & (f < 5000)].sum() / (E[(f > 150) & (f < 2000)].sum() + 1e-20))
        table[n] = {k: (round(v, 4) if isinstance(v, float) and np.isfinite(v) else (None if isinstance(v, float) else v))
                    for k, v in m.items()}
        flags = []
        if m["len_ms"] > MAX_LEN[n] * 1000 + 1e-6:
            flags.append(f"long>{MAX_LEN[n]}")
        if not CENTROID_LOW.get(n, CENTROID[0]) <= m["centroid"] <= CENTROID[1]:
            flags.append("dark" if m["centroid"] < CENTROID[1] else "bright")
        if m["hi4k"] > MAX_HI4K:
            flags.append("hi4k")
        if m["hi8k"] > MAX_HI8K:
            flags.append("hi8k")
        if m["harsh"] > MAX_HARSH:
            flags.append("harsh")
        if m["top_rise_ms"] < MIN_TOP_RISE_MS and m["hi2k"] > 0.005:     # (a band with no energy can't snap)
            flags.append("snap")
        if n not in MULTI and m["attack_ms"] > MAX_ATTACK_MS:
            flags.append("mushy")
        if m["peak_db"] > PEAK_MAX:
            flags.append("hot")
        if m["dc"] > 1e-4:
            flags.append("dc")
        if m["ends"] > 1e-3:
            flags.append("ends")
        print(f"  {key}/{n:8s} {m['len_ms']:4.0f} ms  peak {m['peak_db']:5.1f}  {m['loud50']:6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  pres {m['presence_db']:5.1f}  >2k {m['hi2k']*100:4.1f}%  >4k {m['hi4k']*100:4.2f}%  >8k {m['hi8k']*100:5.3f}%"
              f"  harsh {m['harsh']:4.2f}  attack {m['attack_ms']:4.1f}  top rise {m['top_rise_ms']:4.1f}  {' '.join(flags)}")
        if flags:
            bad.append(f"{key}/{n}: {' '.join(flags)}")
    return bad, table


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--sheet", type=Path)
    ap.add_argument("--sets", default="abc")
    args = ap.parse_args()
    built, tables, bad = {}, {}, []
    for key in args.sets:
        raw = SETS[key][1]()
        built[key] = {n: finish(raw[n], n) for n in NAMES}
        b, tables[key] = check(key, built[key])
        bad += b
    if args.sheet:
        sheet(built, args.sheet)
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for key, sounds in built.items():
            (tmp / key).mkdir()
            for n, x in sounds.items():
                write_ogg(x, tmp / key / f"{n}.ogg")
            write_ogg(sequence(sounds), tmp / key / "sequence.ogg")
        for key in built:
            dst = args.out / "sets" / key
            if dst.exists():
                shutil.rmtree(dst)
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copytree(tmp / key, dst)
    (args.out / "measures.json").write_text(json.dumps(tables, indent=1) + "\n")
    for key in built:
        for p in sorted((args.out / "sets" / key).glob("*.ogg")):
            print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
