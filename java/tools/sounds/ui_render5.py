#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 5 (2026-12-06): three variations on round 4's Objects.

Kyle on round 4 (ui_render4.py): "objects is the best so far. iterate from that. pings had some sloppy sounding stuff".
So every set here is the same method as round 4's A (small real objects as banks of Faust pm.modeFilter resonators,
struck by a pm.strikeModel-style excitation, mode ratios from plate, bar and spring physics) with a different material
palette. What each changes from round 4's Objects:

  A  refined   round 4's materials, its two risks answered: the shortest sounds get a little body under them (a small
               housing mode, so nothing is a bare tick: at least ~55 ms), and the steel latch is damped (a steel tongue
               in a composite carrier: its bar modes shorter and quieter, the carrier's mode louder) so it can't clink.
  B  dense     heavier, denser materials: thicker composite, damped steel, stone in place of ceramic; lower modes (more
               mass), fuller and a little longer low resonances, the highs dying sooner.
  C  padded    softer materials: rubberised button caps, felted contacts (a longer, softer strike), wood-like composite
               for the housing and latch; the top falls away fast, the body stays, the most subtle set.

Levels as round 4: 2-6 dB under the game's click (-22 dBA), hover ~8 dB under.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render5.py          # into review5/
    ... ui_render5.py --check | --sheet out.png
"""
import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path

import numpy as np

import ui_render as r2
import ui_render3 as r3
import ui_render4 as r4
from ui_render import NAMES, SR, eq, peak1, place, plate, room, sequence, sheet, write_ogg
from ui_render4 import CLAMPED_PLATE, FREE_BAR, SPRING, THICK_PLATE, modal, strike

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review5"

LEVEL = dict(r4.LEVEL)
MAX_LEN = {"hover": 0.11, "turn": 0.17, "select": 0.16, "on": 0.17, "off": 0.16, "confirm": 0.24, "load": 0.32,
           "deny": 0.24, "warn": 0.30, "stop": 0.32, "open": 0.32, "close": 0.32}
EASE_MORE = {"deny": 10.0, "close": 10.0}  # their housing knocks eased in a little more than the rest (round 3's 6 ms)
MIN_LEN = {"hover": 0.045}   # every other sound at least 0.055 s: no bare ticks ("tiny taps" are on Kyle's banned list)
r3.LEVEL, r3.MAX_LEN = LEVEL, MAX_LEN
r3.CENTROID, r3.CENTROID_LOW = (380.0, 2200.0), {"deny": 340.0, "warn": 360.0, "stop": 340.0, "load": 340.0, "off": 340.0, "close": 340.0}


# ---------------------------------------------------------------- materials

@dataclass(frozen=True)
class Material:
    f: float = 1.0        # mode frequencies x f (lower = more mass, thicker)
    t: float = 1.0        # every t60 x t
    low_t: float = 1.0    # and modes under 600 Hz x low_t on top (fuller body)
    hiloss: float = 0.0   # modes over 1.5 kHz lose t60 by (1500/f)**hiloss (the highs dying sooner)
    hard: float = 1.0     # the striking contact's lowpass x hard (lower = softer, padded)
    sharp: float = 0.0    # the strike's attack/release at least this (x 2 ms); felt and rubber are slow contacts
    top_db: float = 0.0   # gain tilt per octave over 500 Hz (dB)


def shape(modes, m):
    out = []
    for f, t, g in modes:
        f2 = f * m.f
        t2 = t * m.t * (m.low_t if f2 < 600 else 1.0) * ((1500 / f2) ** m.hiloss if f2 > 1500 else 1.0)
        g2 = g * 10 ** (m.top_db * max(np.log2(f2 / 500), 0) / 20)
        out.append((f2, t2, g2))
    return out


def hit(seed, modes, m, hard, sharp, length, dur=0.012):
    exc = strike(seed, hard * m.hard, sharp=max(sharp, m.sharp), dur=max(dur, 0.004 * max(sharp, m.sharp) + 0.004))
    return peak1(modal(exc, shape(modes, m), length))


def damped(f0, ratios, t60_0, gains, loss):
    return r4.damped(f0, ratios, t60_0, gains, loss)


# the objects (round 4's tables), each with its material
def button(seed, m, f0=520, hard=3000, length=0.14, cap_t=0.045, bottom_t=0.05):
    modes = damped(f0, CLAMPED_PLATE, cap_t, [1.0, 0.7, 0.45, 0.35, 0.22, 0.15], 0.9) + [(185.0, bottom_t, 0.9)]
    return hit(seed, modes, m, hard, 0.8, length)


def latch(seed, m, f0=1050, hard=5000, length=0.12, bar_t=0.022, bar_g=1.0, carrier_g=1.0):
    modes = damped(f0, FREE_BAR, bar_t, [0.6 * bar_g, 0.3 * bar_g, 0.12 * bar_g, 0.05 * bar_g], 0.6) + \
        [(330.0, 0.045, 1.0 * carrier_g), (760.0, 0.022, 0.5 * carrier_g)]
    return hit(seed, modes, m, hard, 0.4, length)


def ceramic(seed, m, f0=1250, hard=3500, length=0.12):
    modes = damped(f0, THICK_PLATE, 0.020, [1.0, 0.6, 0.4, 0.25, 0.15], 1.0) + [(420.0, 0.02, 0.6)]
    return hit(seed, modes, m, hard, 0.5, length)


def detent(seed, m, length=0.12):
    body = damped(1400, FREE_BAR, 0.012, [0.5, 0.2, 0.08, 0.03], 0.6) + [(560.0, 0.014, 0.8)]
    coil = damped(240, SPRING, 0.022, [0.5, 0.25, 0.12, 0.06], 0.7)
    sh = max(0.9, m.sharp)
    exc = place(0.04, [(0, strike(seed, 3200 * m.hard, sharp=sh), 0), (0.014, strike(seed + 1, 2600 * m.hard, sharp=sh), -5)])
    return peak1(modal(exc, shape(body + coil, m), length))


def housing(seed, m, f0=150, hard=1800, length=0.25, t60=0.06):
    modes = damped(f0, CLAMPED_PLATE, t60, [1.0, 0.8, 0.55, 0.45, 0.3, 0.2], 0.8)
    return hit(seed, modes, m, hard, 0.9, length, dur=0.02)


def bus(x, rmix=0.06, pmix=0.0, pdecay=0.3):
    x = eq(x, ("hp", 60), ("hs", 5000, -3), ("lp", 9000))
    if pmix:
        x = plate(x, pmix, decay=pdecay, damp=0.65, bw=0.6, pre_ms=4, tail=0.25)
    return room(x, rmix, 0.08, 9)


# ---------------------------------------------------------------- the twelve, for a palette

@dataclass(frozen=True)
class Palette:
    button: Material
    latch: Material
    ceramic: Material
    detent: Material
    housing: Material
    latch_bar_t: float = 0.022     # the latch's steel tongue
    latch_bar_g: float = 1.0
    latch_carrier_g: float = 1.0
    small_body: float = -99.0      # a small housing mode under the shortest sounds (dB; -99 = none, as round 4)
    small_body_t: float = 0.05
    length: float = 1.0            # every object's render length x this (for longer palettes)
    rmix: float = 0.06
    pmix: float = 0.0


def build(p, seed0):
    L = p.length
    B = lambda s, **k: button(seed0 + s, p.button, length=0.14 * L, **k)            # noqa: E731
    T = lambda s, **k: latch(seed0 + s, p.latch, length=0.12 * L, bar_t=p.latch_bar_t, bar_g=p.latch_bar_g,  # noqa: E731
                             carrier_g=p.latch_carrier_g, **k)
    K = lambda s, **k: ceramic(seed0 + s, p.ceramic, length=0.12 * L, **k)          # noqa: E731
    D = lambda s: detent(seed0 + s, p.detent, length=0.12 * L)                      # noqa: E731
    H = lambda s, **k: housing(seed0 + s, p.housing, **k)                           # noqa: E731

    def small(s, f0=300):
        """the body under a short sound: a small housing mode"""
        return (0.0, housing(seed0 + s, p.housing, f0, 1400, 0.12 * L, p.small_body_t), p.small_body)

    def bx(x, pm=None):
        return bus(x, p.rmix, p.pmix if pm is None else pm)

    s = {}
    s["hover"] = bx(place(0.1, [(0, B(1, f0=600, hard=1800), 0), small(2, 340)]))
    s["turn"] = bx(place(0.14, [(0, D(11), 0), small(12, 320)]))
    s["select"] = bx(place(0.14, [(0, B(21, f0=620, hard=3800), 0), (0.001, T(22, f0=1100, hard=3000), -10), small(23)]))
    s["on"] = bx(place(0.15, [(0, T(31, f0=1050, hard=4500), -4), (0.01, B(32, f0=540, hard=3200), 0), small(33)]))
    s["off"] = bx(place(0.14, [(0, B(41, f0=480, hard=2200), 0), (0.018, T(42, f0=950, hard=3000), -5), small(43, 380)]))
    s["confirm"] = bx(place(0.22, [(0, B(51, f0=520, hard=3000), -2), (0.065, B(52, f0=460, hard=2600), 0),
                                   (0.065, H(53, f0=170, hard=1600, length=0.14 * L, t60=0.04), -6)]))
    s["load"] = bx(place(0.32, [(0, H(61, f0=140, hard=2000, length=0.3 * L, t60=0.08), -3),
                                (0.002, T(62, f0=1000, hard=4000), -3), (0.002, B(63, f0=500, hard=2500), -5)]), p.pmix + 0.06)
    s["deny"] = bx(place(0.22, [(0, H(71, f0=240, hard=1100, length=0.11 * L, t60=0.03), 0), (0.001, B(73, f0=430, hard=1200), -6),
                                (0.075, H(72, f0=240, hard=1000, length=0.11 * L, t60=0.03), -3),
                                (0.076, B(74, f0=430, hard=1100), -9)]))
    s["warn"] = bx(place(0.28, [(0, K(81, f0=1100, hard=2500), -3), (0, H(82, f0=170, hard=1400, length=0.13 * L, t60=0.04), -2),
                                (0.13, K(83, f0=1100, hard=2300), -6),
                                (0.13, H(84, f0=170, hard=1300, length=0.13 * L, t60=0.04), -5)]))
    s["stop"] = bx(place(0.32, [(0, H(91, f0=150, hard=2200, length=0.3 * L, t60=0.08), -3), (0.002, B(92, f0=520, hard=3400), 0),
                                (0.004, T(93, f0=900, hard=3500), -8)]), p.pmix + 0.06)
    s["open"] = bx(place(0.3, [(0, T(101, f0=1000, hard=3000), -6), (0.03, D(102), -6),
                               (0.15, H(103, f0=165, hard=1700, length=0.14 * L, t60=0.05), 0),
                               (0.152, B(104, f0=520, hard=2600), -6)]))
    s["close"] = bx(place(0.28, [(0, H(111, f0=160, hard=1800, length=0.15 * L, t60=0.05), -2), (0.002, B(112, f0=500, hard=2800), -4),
                                 (0.11, T(113, f0=980, hard=2600), -5)]))
    return s


PALETTES = {
    # A: round 4's materials; a body under the short sounds; the latch's steel damped in a composite carrier
    "a": Palette(button=Material(t=1.15), latch=Material(hiloss=0.5), ceramic=Material(), detent=Material(t=1.2),
                 housing=Material(), latch_bar_t=0.011, latch_bar_g=0.55, latch_carrier_g=1.3,
                 small_body=-9.0, small_body_t=0.11),
    # B: denser and heavier: lower modes, fuller lows, the highs gone sooner, a slightly firmer, denser contact
    "b": Palette(button=Material(f=0.85, t=1.3, low_t=1.3, hiloss=0.3, hard=1.1, top_db=1.0),
                 latch=Material(f=0.85, t=1.0, low_t=1.4, hiloss=0.8, hard=0.9, top_db=0.0),
                 ceramic=Material(f=0.7, t=1.2, low_t=1.3, hiloss=0.8, hard=0.9, top_db=0.0),   # stone
                 detent=Material(f=0.85, t=1.3, low_t=1.4, hiloss=0.5, hard=0.95, top_db=0.5),
                 housing=Material(f=0.8, t=1.4, low_t=1.1, hiloss=0.4, hard=1.0, top_db=1.0),
                 latch_bar_t=0.012, latch_bar_g=0.5, latch_carrier_g=1.4, small_body=-8.0, small_body_t=0.13,
                 length=1.2, rmix=0.07, pmix=0.04),
    # C: padded: rubber caps, felt contacts (softer, slower strikes), wood-like composite; the top falls away fast
    "c": Palette(button=Material(f=0.9, t=0.9, low_t=1.1, hiloss=1.1, hard=0.62, sharp=1.5, top_db=0.0),
                 latch=Material(f=0.8, t=0.8, low_t=1.1, hiloss=1.2, hard=0.6, sharp=1.5, top_db=-0.5),  # wood composite
                 ceramic=Material(f=0.8, t=0.8, low_t=1.1, hiloss=1.1, hard=0.62, sharp=1.4, top_db=-0.5),
                 detent=Material(f=0.9, t=1.0, low_t=1.1, hiloss=1.0, hard=0.65, sharp=1.3, top_db=0.0),
                 housing=Material(f=1.0, t=1.0, low_t=1.0, hiloss=0.6, hard=0.8, sharp=1.4, top_db=2.0),
                 latch_bar_t=0.010, latch_bar_g=0.5, latch_carrier_g=1.3, small_body=-7.0, small_body_t=0.12,
                 rmix=0.05),
}
SETS = {"a": ("Refined", 0), "b": ("Dense", 1000), "c": ("Padded", 2000)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--sheet", type=Path)
    ap.add_argument("--sets", default="abc")
    args = ap.parse_args()
    built, tables, bad = {}, {}, []
    for key in args.sets:
        raw = build(PALETTES[key], SETS[key][1])
        built[key] = {n: r3.finish(r2.ease_top(raw[n], EASE_MORE.get(n, 0.0)) if n in EASE_MORE else raw[n], n)
                      for n in NAMES}
        b, tables[key] = r3.check(key, built[key])
        for n in NAMES:
            ms = len(built[key][n]) / SR
            if ms < MIN_LEN.get(n, 0.055):
                b.append(f"{key}/{n}: short<{MIN_LEN.get(n, 0.055)}")
                print(f"  {key}/{n}: {ms * 1000:.0f} ms: short")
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
