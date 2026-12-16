#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 14 (2026-12-06): round 13's chord across the blades, an octave lower.

Kyle on round 13 (ui_render13.py): "too high pitched". So the blade voice's range comes down about an octave: base
takes on G2, D3, A3 and E4 (round 13: G3, D4, A4, E5), every chord voiced within that lower register (within ~17
semitones, a little more for a three-note chord on seven blades). Its root's pitch class is drawn evenly from all
twelve (round 13 leaned on F). The voice is re-balanced for the lower notes: high-passed at 75 Hz (not 140, which would
gut it), so some low warmth is back, still far less bass than round 12's O1. Its filter opening is softened so it never
gets bright (~180 Hz -> ~800 Hz, then easing back to ~400). The same random-chord logic (the palette, voiced to the
blade count, dealt shuffled, never three climbing or falling), the same subtle level (-38 dBA a blade). The variation
rows (C Padded's hover, select and turn, five takes each) are round 13's: their centroids are ~500-650 Hz, not high.

In the game, as round 13: four base takes ship (now G2, D3, A3, E4); WheelScreen picks the chord when a page opens and
plays each blade's nearest take at a pitch of 2^(semitones/12) from it.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render14.py          # into review14/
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
import ui_render13 as r13
from ui_render import SR, eq, fade, loud50, moving
from ui_render9 import curve_at, osc
from ui_render10 import trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review14"
C = r5.PALETTES["c"]
TAKES = {43: "g2", 50: "d3", 57: "a3", 64: "e4"}
LO, HI = 40, 67                    # the notes the takes reach (each +-3.5 semitones)
r13.TAKES = TAKES                  # (round 13's run() picks the nearest take from this)


def voice(f, dur=0.38):
    """Round 13's blade voice for a lower register: two slightly detuned warm tones under a 24 dB ladder lowpass whose
    opening is softened (~180 Hz -> ~800 Hz in ~50 ms, easing back to ~400), a 12 ms swell, a short tail, high-passed
    at 75 Hz."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    cut = curve_at(t, [(0, 180), (0.05, 800), (0.26, 420), (dur, 340)])
    out = np.zeros(n)
    for cents, ph in ((-5, 0.0), (5, 1.7)):
        src = osc(np.full(n, f * 2 ** (cents / 1200)), tuple((h, 1.0 / h) for h in range(1, 16)), ph)
        out += moving(src, pb.LadderFilter(mode=pb.LadderFilter.Mode.LPF24, cutoff_hz=180, resonance=0.12, drive=1.0),
                      "cutoff_hz", cut)
    env = r9.r7.swell(n, 0.012, 0.1)
    x = eq(out * env, ("hp", 75), ("hp", 75), ("hs", 1800, -6), ("lp", 3000))
    return fade(x, 0.0, 40)


def takes():
    out = {}
    for m in TAKES:
        x = voice(r13.midi_hz(m))
        out[m] = x * r2.db(r13.BLADE_LEVEL - loud50(x))
    return out


def chord_for(n, rng):
    """A random chord from round 13's palette, voiced to n notes within ~17 semitones (more only if it runs short), its
    root's pitch class drawn evenly from the twelve and placed in the lower register; dealt shuffled."""
    name, ints = r13.CHORDS[rng.integers(len(r13.CHORDS))]
    win = 17
    cands = sorted({i + 12 * k for i in ints for k in range(4) if i + 12 * k <= win})
    while len(cands) < n:
        win += 2
        cands = sorted({i + 12 * k for i in ints for k in range(4) if i + 12 * k <= win})
    idx = np.unique(np.round(np.linspace(0, len(cands) - 1, n)).astype(int))
    tones = [cands[i] for i in idx]
    for c in cands:
        if len(tones) >= n:
            break
        if c not in tones:
            tones.append(c)
    tones = sorted(tones)[:n]
    pc = int(rng.integers(12))
    root = LO + (pc - LO) % 12                     # the lowest note of that pitch class from LO up
    while root + max(tones) > HI and root - 12 >= LO - 3:
        root -= 12
    notes = [root + s for s in tones]
    order = r9.not_a_sequence(np.array(notes, dtype=float), rng).astype(int).tolist()
    return name, root, order


def build():
    base = takes()
    out, meta = {}, {}
    for m, name in TAKES.items():
        out[f"voice_{name}"] = np.vstack([base[m], base[m]])
    rng = np.random.default_rng(14014)
    used_pc, used = set(), set()
    for key, n in r13.EXAMPLES:
        for _ in range(200):                     # a different chord, and a different root, for each example
            name, root, notes = chord_for(n, rng)
            if (name, root % 12) not in used and root % 12 not in used_pc:
                break
        used.add((name, root % 12))
        used_pc.add(root % 12)
        out[key] = r13.run(notes, base)
        meta[key] = {"blades": n, "chord": f"{r13.NOTE[root % 12]} {name}",
                     "notes_in_blade_order": [f"{r13.NOTE[x % 12]}{x // 12 - 1}" for x in notes]}
    out.update(r13.variant_rows())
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
        sh, _ = r10.depth(v)
        peak = 20 * np.log10(np.abs(v).max())
        flags = []
        if peak > -3:
            flags.append("hot")
        if m["hi8k"] > 0.004:
            flags.append("hi8k")
        if sh[0] > 15.0:
            flags.append("bass")              # some low warmth, still far less than O1's third under 80 Hz
        print(f"  {k:10s} {v.shape[1] / SR * 1000:5.0f} ms  peak {peak:5.1f}  {loud50(v.mean(axis=0)):6.1f} dBA"
              f"  centroid {m['centroid']:5.0f}  shares {sh}  {meta.get(k, {}).get('chord', '')} {' '.join(flags)}")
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
        # for the page: round 12's three laser-pick takes, byte for byte (Kyle asked where the laser sound had gone)
        for n in ("g1_load", "g2_load", "g3_load"):
            shutil.copyfile(r2.REPO / "docs/round-2026-12-06-uisound/review12/sounds" / f"{n}.ogg", tmp / f"r12_{n}.ogg")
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
