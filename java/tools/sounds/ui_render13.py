#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 13 (2026-12-06): a chord across the blades, built on round 12's O1 Online.

Kyle on round 12 (ui_render12.py): "maybe the online one, but the pitch on them are all randomised, but the randomised
lot are all harmonsise? depending on the amount on the page they all still harmonize? and its a different
harmonisation every time you open an new page? id like the sound to be more subtle though".

So one short sound per blade again (as each blade fans out), each blade an O1 "online" voice made subtler: quieter
(~-38 dBA a blade, a run ~-34), a softer, shorter filter opening, much less bass (O1 had a third of its energy under
80 Hz: these start at ~200 Hz and are high-passed at 140), shorter. Each opening picks a chord at random from a palette
of pleasant voicings, voiced to the number of blades on the page (3-7 notes, its tones over the octaves within 22 semitones), and deals
its notes to the blades in a shuffled order (never three climbing or falling in a row, so it is not an arpeggio run).
A new chord every opening; every note of a run belongs to it.

In the game (not wired here): four short base takes of the voice (on G3, D4, A4 and E5) ship as files; WheelScreen picks
the chord when a page opens and plays each blade's take, the one nearest its note, at the game's pitch (playback rate)
of 2^(semitones/12) from that take (always within +-3.5 semitones: 0.82-1.22, inside the game's 0.5-2 limit). This
script renders the examples exactly that way (the takes resampled by those ratios).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render13.py          # into review13/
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
import ui_render3 as r3
import ui_render5 as r5
import ui_render8 as r8
import ui_render9 as r9
import ui_render10 as r10
from ui_render import SR, eq, fade, loud50, moving
from ui_render9 import curve_at, osc
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review13"
C = r5.PALETTES["c"]
BLADE_LEVEL = -38.0
TAKES = {55: "g3", 62: "d4", 69: "a4", 76: "e5"}   # MIDI note of each base take, and its name
PAN = 0.5                                    # stereo place by the blade's bearing, gentler than round 8

# the palette: (name, semitones over the root)
CHORDS = [("sus2", [0, 2, 7]), ("sus4", [0, 5, 7]), ("add9", [0, 4, 7, 14]), ("major 7", [0, 4, 7, 11]),
          ("minor 9", [0, 3, 7, 10, 14]), ("open fifths", [0, 7, 14, 21]), ("major 9", [0, 4, 7, 11, 14]),
          ("6/9", [0, 4, 7, 9, 14]), ("minor 7", [0, 3, 7, 10]), ("quartal", [0, 5, 10, 15])]
NOTE = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]


def midi_hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def voice(f, dur=0.36):
    """One blade's voice, round 12's O1 made subtler: two slightly detuned warm tones under a 24 dB ladder lowpass that
    opens softly (~250 Hz -> ~1.3 kHz in ~45 ms) and eases back, a 12 ms swell, a short tail; high-passed at 140 Hz."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    cut = curve_at(t, [(0, 250), (0.045, 1300), (0.25, 650), (dur, 500)])
    out = np.zeros(n)
    for cents, ph in ((-5, 0.0), (5, 1.7)):
        src = osc(np.full(n, f * 2 ** (cents / 1200)), tuple((h, 1.0 / h) for h in range(1, 14)), ph)
        out += moving(src, pb.LadderFilter(mode=pb.LadderFilter.Mode.LPF24, cutoff_hz=250, resonance=0.15, drive=1.0),
                      "cutoff_hz", cut)
    env = r9.r7.swell(n, 0.012, 0.09)
    x = eq(out * env, ("hp", 140), ("hp", 140), ("hs", 3000, -4), ("lp", 5000))
    return fade(x, 0.0, 40)


def takes():
    """The shipped base takes, each at the blade level."""
    out = {}
    for m, name in TAKES.items():
        x = voice(midi_hz(m))
        out[m] = x * r2.db(BLADE_LEVEL - loud50(x))
    return out


def chord_for(n, rng):
    """A random chord from the palette, voiced to n notes (its tones over the octaves, within 22 semitones), its root
    placed so every note lies within reach of a take; then dealt in a shuffled order. Returns (name, root, notes in
    blade order)."""
    name, ints = CHORDS[rng.integers(len(CHORDS))]
    # the chord's tones over its octaves within a 22-semitone window, n of them spread evenly from the bottom up
    win = 22
    cands = sorted({i + 12 * k for i in ints for k in range(4) if i + 12 * k <= win})
    while len(cands) < n:                                      # (a three-note chord on seven blades: widen a little)
        win += 2
        cands = sorted({i + 12 * k for i in ints for k in range(4) if i + 12 * k <= win})
    idx = np.unique(np.round(np.linspace(0, len(cands) - 1, n)).astype(int))
    tones = [cands[i] for i in idx]
    for c in cands:                                            # (if rounding merged two, fill from what is left)
        if len(tones) >= n:
            break
        if c not in tones:
            tones.append(c)
    tones = sorted(tones)[:n]
    span = max(tones)
    lo, hi = 52, 79                                            # the notes the takes cover (each take +-3.5 semitones)
    root = int(rng.integers(lo, max(lo, hi - span) + 1))
    notes = [root + s for s in tones]
    order = r9.not_a_sequence(np.array(notes, dtype=float), rng).astype(int).tolist()
    return name, root, order


def run(notes, base):
    """An opening: blade j plays the take nearest its note, pitched by playback rate, at 0.04 + 0.026 j s, placed by
    its bearing."""
    n = len(notes)
    parts = []
    for j, m in enumerate(notes):
        tm = min(TAKES, key=lambda k: abs(k - m))
        ratio = 2 ** ((m - tm) / 12)
        x = r9.shifted(base[tm], ratio)
        pan = PAN * np.cos(np.radians(-90.0 + 360.0 * j / n))
        parts.append((r8.BLADE_START + r8.BLADE_STAGGER * j, x, 0.0, pan))
    total = r8.BLADE_START + r8.BLADE_STAGGER * (n - 1) + 0.45
    x = r8.place2(total, parts)
    return trim2(plate2(x, 0.14, decay=0.5, damp=0.72, bw=0.45, pre_ms=10, tail=0.4), -50, 100)


# ---------------------------------------------------------------- variation for the frequent sounds (C Padded)

# Kyle: "i do want more variance in some of these sound effects so they dont get tiring, these menus will be used
# quite a lot". Each frequent sound gets several takes the game picks between at random (sounds.json lists several
# files per event), each the same object struck slightly differently: new strike seeds (the contact's noise and
# timing), and its materials' modes moved by up to +-1.5%. On top, the game adds a small pitch and level jitter per
# play. The rows below play a sound's takes back to back with that jitter.
VARIANTS = 5
JITTER_PITCH, JITTER_DB = 0.025, 1.0


def c_variant(v):
    """Round 5's C Padded set, take v (v = 0 is the set as picked): new strike seeds, materials shifted slightly."""
    from dataclasses import replace
    if v == 0:
        return r5.build(C, 2000)
    rng = np.random.default_rng(1300 + v)
    pal = replace(C, **{k: replace(getattr(C, k), f=getattr(C, k).f * (1 + rng.uniform(-0.015, 0.015)))
                        for k in ("button", "latch", "ceramic", "detent", "housing")})
    return r5.build(pal, 2000 + 97 * v)


def variant_rows(names=("hover", "select", "turn")):
    takes_ = [c_variant(v) for v in range(VARIANTS)]
    rng = np.random.default_rng(1399)
    out = {}
    for name in names:
        parts = []
        for v in range(VARIANTS):
            x = r3.finish(takes_[v][name], name)
            x = r9.shifted(x, 1 + rng.uniform(-JITTER_PITCH, JITTER_PITCH)) * r2.db(rng.uniform(-JITTER_DB, JITTER_DB))
            parts.append((0.45 * v, x, 0.0))
        y = r2.place(0.45 * VARIANTS + 0.3, parts)
        out[f"var_{name}"] = np.vstack([y, y])
    return out


EXAMPLES = [("ex1", 6), ("ex2", 6), ("ex3", 6), ("ex4", 3), ("ex5", 3), ("ex6", 7), ("ex7", 7), ("ex8", 5)]


def build():
    base = takes()
    out, meta = {}, {}
    for m, name in TAKES.items():
        out[f"voice_{name}"] = np.vstack([base[m], base[m]])
    rng = np.random.default_rng(13013)
    used = set()
    for key, n in EXAMPLES:
        while True:                                            # a different chord for each example
            name, root, notes = chord_for(n, rng)
            if (name, root % 12) not in used:
                used.add((name, root % 12))
                break
        out[key] = run(notes, base)
        meta[key] = {"blades": n, "chord": f"{NOTE[root % 12]} {name}",
                     "notes_in_blade_order": [f"{NOTE[x % 12]}{x // 12 - 1}" for x in notes]}
    out.update(variant_rows())
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    x = out["ex1"]
    o = np.zeros_like(x)
    k = min(len(c_open), x.shape[1])
    o[:, :k] = c_open[:k]
    out["ex1_open"] = trim2(x + o, -50, 100)
    meta["ex1_open"] = dict(meta["ex1"], note="ex1 with C's open sound under it")
    return out, meta


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    sounds, meta = build()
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
        if m["top_rise_ms"] < 3 and m["hi2k"] > 0.005 and "open" not in k:
            flags.append("snap")
        if sh[0] > 5.0:
            flags.append("bass")                               # O1 had a third under 80 Hz: keep it well back
        print(f"  {k:10s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(v.mean(axis=0)):6.1f} dBA  shares {sh}"
              f"  {meta.get(k, {}).get('chord', '')} {' '.join(flags)}")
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
    (args.out / "examples.json").write_text(json.dumps(meta, indent=1) + "\n")
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
