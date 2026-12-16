#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 10 (2026-12-06): depth, for the load and the blade slides.

Kyle on round 9 (ui_render9.py): "need more depth on the load, still dont like the blade slides, they also kind of need
more depth". For him depth has meant: energy over more of the spectrum (a real low body in
80-300 Hz and some sub, not one band 120-500 Hz wide), longer resonance and tails, and space. So:

LOAD (round 9's beacon-inspired shape, all three takes, kept clean: no grit, no snap on the front)
  - a warm low body under the rising voice: its octave below, rounded off over ~300 Hz
  - sub support (~47-55 Hz) swelling in through the rise and blooming as it lands, then dying slowly
  - the chord spread over more octaves: its series an octave down (~181 Hz) and its upper harmonics a little stronger
  - a wider image: the chord's partials a few cents apart left and right
  - a deeper, darker stereo plate (Faust's Dattorro, both outputs) ringing on ~0.7 s after the landing
  D1 deeper L1; D2 deeper L2 (the lock landing heavier: a low housing seat and the sub's bloom under it); D3 deeper L3

SLIDES (round 7's G3 Brush on top, placed round the wheel as in round 9; nothing struck, no scale steps)
  H1 housing   one low warm bed under the whole cascade: the wheel's housing, a hollow cavity (Faust modal: ~90-300 Hz,
               long t60) under felt, set going by a soft swell of felt friction for as long as the blades deploy; a soft
               low settle (the cavity blooming once more) as the run completes; a little stereo room
  H2 hollow    each blade with its own soft hollow body: the brush's friction, low-passed, through a small felt-covered
               cavity (~150-420 Hz), so every blade has low warmth; the settle; the room
  H3 space     the brush blades in a deep dark stereo space (a long, dark plate) over a soft low pressure swell (~55-90 Hz)
               that rises with the run and settles

Each slide as one blade and the six- and three-blade openings, with and without C's open sound. Stereo 48 kHz .ogg.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render10.py          # into review10/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import dawdreamer as daw
import numpy as np

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
import ui_render7 as r7
import ui_render8 as r8
import ui_render9 as r9
from ui_render import SR, eq, fade, follow, loud50, noise, peak1, place
from ui_render4 import CLAMPED_PLATE, modal
from ui_render9 import curve_at, osc

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review10"
C = r5.PALETTES["c"]


# ---------------------------------------------------------------- space

def plate2(x, mix, decay=0.6, damp=0.7, bw=0.5, pre_ms=12, tail=0.8):
    """A stereo Dattorro plate (Faust re.dattorro_rev, both inputs and outputs): x (2, N) or mono; wet mixed at `mix`
    against the dry's peak; returns (2, N + tail)."""
    x = np.vstack([x, x]) if x.ndim == 1 else x
    y = np.hstack([x, np.zeros((2, int(tail * SR)))])
    code = ('import("stdfaust.lib"); process = re.dattorro_rev(%d, %g, 0.75, 0.625, %g, 0.7, 0.5, %g);'
            % (int(pre_ms * SR / 1000), bw, decay, damp))
    eng = daw.RenderEngine(SR, 64)
    play = eng.make_playback_processor("dry", np.asarray(y, np.float32))
    f = eng.make_faust_processor("plate")
    f.set_dsp_string(code)
    if not f.compile():
        raise RuntimeError("faust stereo plate did not compile")
    eng.load_graph([(play, []), (f, ["dry"])])
    eng.render(y.shape[1] / SR)
    wet = np.asarray(eng.get_audio(), np.float64)[:, :y.shape[1]]
    wet = np.pad(wet, ((0, 0), (0, y.shape[1] - wet.shape[1])))
    wet = np.vstack([eq(wet[0], ("hp", 60), ("lp", 5000)), eq(wet[1], ("hp", 60), ("lp", 5000))])
    return y + wet * mix * np.abs(x).max() / (np.abs(wet).max() + 1e-12)


def trim2(x, db=-55.0, fade_ms=80.0):
    e = follow(np.abs(x).max(axis=0), 1.0, 20)
    last = np.nonzero(e > e.max() * r2.db(db))[0][-1] + 1
    return np.vstack([fade(x[0, :last], 3.0, fade_ms), fade(x[1, :last], 3.0, fade_ms)])


def level2(x, target):
    return x * r2.db(target - loud50(x.mean(axis=0)))


# ---------------------------------------------------------------- the load, deeper

def deep_load(kind, dur=1.8):
    n = int(dur * SR)
    t = np.arange(n) / SR
    # round 9's riser and its envelope
    rise = np.exp(np.log(280 / 108) * np.clip((t - 0.15) / 0.97, 0, 1) ** 1.6) * 108
    f_low = np.where(t < 0.15, 108 + (460 - 108) * np.exp(-t / 0.035), rise)
    f_low = np.where(t > 1.12, curve_at(t, [(1.12, 280), (1.22, 430), (1.3, 376), (1.8, 378)]), f_low)
    a_low = curve_at(t, [(0, 0.8), (0.06, 0.6), (0.14, 0.3), (0.45, 0.8), (0.7, 1.0), (1.0, 0.85), (1.12, 0.65),
                         (1.3, 0.12), (1.45, 0.04), (1.62, 0.0)])
    low = osc(f_low, ((1, 1.0), (2, 0.2), (3, 0.06))) * a_low
    # depth 1: the warm low body: the riser's octave below, rounded off over ~300 Hz
    a_body = curve_at(t, [(0, 0.0), (0.15, 0.2), (0.5, 0.7), (0.8, 1.0), (1.1, 0.8), (1.35, 0.25), (1.7, 0.0)])
    body = eq(osc(f_low * 0.5, ((1, 1.0), (2, 0.35), (3, 0.12))) * a_body, ("lp", 320), ("lp", 320))
    # depth 2: the sub (~47 -> ~55 Hz), swelling in through the rise, blooming at the landing, dying slowly
    f_sub = curve_at(t, [(0, 47), (1.2, 50), (1.32, 55), (1.8, 55)])
    a_sub = curve_at(t, [(0, 0.0), (0.4, 0.15), (1.0, 0.45), (1.3, 1.0), (1.55, 0.55), (1.8, 0.2)])
    sub = osc(f_sub, ((1, 1.0), (2, 0.15))) * a_sub
    # the chord, spread over more octaves: round 9's series on ~362 Hz, its octave below, the upper harmonics stronger;
    # left and right a few cents apart (a wider image)
    drift = curve_at(t, [(0, 1.0), (1.75, 1.045)])
    a_ch = curve_at(t, [(0, 0.4), (0.12, 0.3), (0.3, 0.5), (0.6, 0.85), (0.85, 1.0), (1.05, 0.9), (1.2, 0.55),
                        (1.35, 0.3), (1.7, 0.08), (1.8, 0.0)])
    pure = 0.0 if kind == "d2" else 1.0
    series = ((1, 0.35), (2, 0.32), (3, 1.0), (4, 0.05 * pure), (5, 0.18), (6, 0.06 * pure), (7, 0.04 * pure))
    chords = []
    for cents, ph in ((-4, 0.0), (4, 1.3)):
        d = drift * 2 ** (cents / 1200)
        c = osc(362 * d, series, ph) + osc(944 * d, ((1, 0.32),), ph) + osc(181 * d, ((1, 0.45), (2, 0.2)), ph)
        chords.append(c * a_ch)
    if kind == "d3":
        sh = curve_at(t, [(0, 0.0), (0.3, 0.12), (1.0, 0.22), (1.25, 0.0)])
        chords = [c * (1 + sh * np.sin(2 * np.pi * 14 * t)) for c in chords]
    mono = low * 0.62 + body * 0.4 + sub * 0.3
    x = np.vstack([mono + chords[0] * 0.75, mono + chords[1] * 0.75])
    if kind in ("d2", "d3"):
        lock = place(0.25, [(0, r5.latch(9101, C.latch, f0=1000, hard=3000, length=0.12, bar_t=C.latch_bar_t, bar_g=0.5,
                                         carrier_g=1.3), -4), (0.004, r5.button(9102, C.button, f0=560, hard=2600), 0)])
        lock = peak1(lock) * np.abs(x).max()
        g = -9.0
        if kind == "d2":   # heavier: a low housing seat under the lock (its bloom with the sub's)
            seat = r5.housing(9103, C.housing, 120, 1500, 0.3, 0.12)
            lock = place(0.3, [(0, lock, 0), (0.002, peak1(seat) * np.abs(x).max(), -2)])
            g = -7.0
        x = x + np.vstack([place(dur, [(1.27, lock, g)])] * 2)
    if kind == "d3":
        tt = np.arange(int(0.16 * SR)) / SR
        ready = np.sin(2 * np.pi * 3330 * tt) * np.sin(np.pi * np.clip(tt / 0.16, 0, 1)) ** 2
        x = x + np.vstack([place(dur, [(1.28, ready * np.abs(x).max(), -24)])] * 2)
    x = np.vstack([eq(x[0], ("hp", 30), ("lp", 9000)), eq(x[1], ("hp", 30), ("lp", 9000))])
    # depth 3: a deeper, darker stereo plate ringing on after the landing
    x = plate2(x, 0.24, decay=0.78, damp=0.72, bw=0.45, pre_ms=14, tail=1.0)
    return level2(trim2(x, -55, 120), r9.LOAD_LEVEL)


# ---------------------------------------------------------------- the slides, deeper

def cavity(seed, f0, t60, swell_s, length, gains=(1.0, 0.75, 0.5, 0.4, 0.28, 0.2), drive_lp=900):
    """A hollow body under felt: a cavity's low modes (clamped-plate ratios on f0, long t60) set going by a soft swell of
    felt friction lasting swell_s (no impulse anywhere)."""
    n = int(length * SR)
    tt = np.arange(n) / SR
    drv = eq(noise(n / SR, seed), ("lp", drive_lp), ("lp", drive_lp))[:n]
    drv = drv * r7.swell(len(drv), swell_s * 0.35, swell_s * 0.5)
    modes = [(f0 * r, t60 * (1 / r) ** 0.6, g) for r, g in zip(CLAMPED_PLATE, gains)]
    return peak1(modal(drv, modes, length))


def settle(seed, f0=95, length=0.5):
    """The run completing: the cavity blooming once more, swelling in over ~40 ms, low and soft."""
    return cavity(seed, f0, 0.35, 0.09, length, drive_lp=600)


def brush_parts(n, seed):
    """Round 9's R1: round 7's G3 brush per blade, placed round the wheel, +-1.5% pitch, +-1.5 dB (mono parts + pan)."""
    rng = np.random.default_rng(seed)
    base = r9.g3()
    pitches = r9.not_a_sequence(1 + rng.uniform(-0.015, 0.015, n), rng)
    levels = rng.uniform(-1.5, 1.5, n)
    times = r8.BLADE_START + r8.BLADE_STAGGER * np.arange(n)
    return [(float(times[j]), r9.shifted(base, pitches[j]), float(levels[j]), r8.bearing_pan(j, n)[0]) for j in range(n)], rng


def slide_run(kind, n, seed):
    parts, rng = brush_parts(n, seed)
    blade_peak = np.abs(r9.g3()).max()
    end = r8.BLADE_START + r8.BLADE_STAGGER * (n - 1) + 0.12          # when the last blade has mostly settled
    total = end + 0.7
    if kind == "h1":
        dur = end - 0.02
        bed = cavity(seed + 7, 92, 0.45, dur, total) * blade_peak
        x = r8.place2(total, parts + [(0.02, bed, -1.0, 0.0), (end, settle(seed + 8, 88) * blade_peak, -3.0, 0.0)])
        x = plate2(x, 0.12, decay=0.45, damp=0.7, bw=0.5, pre_ms=8, tail=0.4)
    elif kind == "h2":
        hp = []
        for j, (t, b, g, p) in enumerate(parts):
            body = cavity(seed + 20 + j, 150 * rng.uniform(0.94, 1.06), 0.12, 0.05, 0.4, drive_lp=700)
            y = place(0.42, [(0, b, 0), (0.0, body * blade_peak, -3.0)])
            hp.append((t, y, g, p))
        x = r8.place2(total, hp + [(end, settle(seed + 8, 100) * blade_peak, -4.0, 0.0)])
        x = plate2(x, 0.12, decay=0.45, damp=0.7, bw=0.5, pre_ms=8, tail=0.4)
    else:  # h3: a deep dark space over a soft low pressure swell
        m = int(total * SR)
        tt = np.arange(m) / SR
        f = curve_at(tt, [(0, 58), (end, 70), (total, 64)])
        a = curve_at(tt, [(0, 0.0), (0.05, 0.15), (end * 0.8, 0.8), (end + 0.08, 1.0), (end + 0.35, 0.3), (total, 0.0)])
        press = eq(osc(f, ((1, 1.0), (2, 0.3), (3, 0.1))) * a, ("lp", 220)) * blade_peak
        x = r8.place2(total, parts + [(0.0, press, -12.0, 0.0)])
        x = plate2(x, 0.3, decay=0.75, damp=0.78, bw=0.4, pre_ms=16, tail=0.8)
    return x


def one_blade(kind, seed):
    b = r9.g3()
    if kind == "h1":
        x = place(0.6, [(0, b, 0), (0.0, cavity(seed + 7, 92, 0.45, 0.12, 0.6) * np.abs(b).max(), -3.0)])
    elif kind == "h2":
        x = place(0.6, [(0, b, 0), (0.0, cavity(seed + 20, 150, 0.12, 0.05, 0.4, drive_lp=700) * np.abs(b).max(), -3.0)])
    else:
        x = b
    x = plate2(x, 0.12 if kind != "h3" else 0.3, decay=0.45 if kind != "h3" else 0.75, damp=0.7, bw=0.5, pre_ms=8, tail=0.5)
    return level2(x, r7.BLADE_LEVEL)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")
    out = {}
    for kind, seed in (("h1", 5100), ("h2", 5200), ("h3", 5300)):
        out[f"{kind}_blade"] = trim2(one_blade(kind, seed), -50, 80)
        for nb in (6, 3):                            # (the brush is at its level; the depth rides on it)
            x = slide_run(kind, nb, seed + nb)
            out[f"{kind}_run{nb}"] = trim2(x, -50, 100)
            o = np.zeros_like(x)
            k = min(len(c_open), x.shape[1])
            o[:, :k] = c_open[:k]
            out[f"{kind}_run{nb}_open"] = trim2(x + o, -50, 100)
    for k in ("d1", "d2", "d3"):
        out[f"{k}_load"] = deep_load(k)
    return out


def depth(x):
    """Energy shares (%) under 80 Hz, 80-300, 300-1k, 1-4k, over 4k; and the time to fall 40 dB from the loudest moment."""
    m = x.mean(axis=0)
    E = np.abs(np.fft.rfft(m)) ** 2
    f = np.fft.rfftfreq(len(m), 1 / SR)
    sh = [E[(f >= a) & (f < b)].sum() for a, b in ((0, 80), (80, 300), (300, 1000), (1000, 4000), (4000, 24000))]
    e = follow(m, 1.0, 20)
    pk = int(np.argmax(e))
    after = np.nonzero(e[pk:] < e[pk] * r2.db(-40))[0]
    return np.round(100 * np.array(sh) / sum(sh), 1).tolist(), (after[0] / SR if len(after) else len(m) / SR - pk / SR)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    import re
    sounds = build()
    bad = [b for b in (re.sub(r" ?blended\(\d+/\d+\)", "", x) for x in r8.check(
        {k: v for k, v in sounds.items() if not k.endswith("_load")})) if not b.endswith(":")]
    for k, v in sounds.items():
        sh, fall = depth(v)
        flag = ""
        if k.endswith("_load"):
            if 20 * np.log10(np.abs(v).max()) > -3:
                flag = "hot"
                bad.append(f"{k}: hot")
            print(f"  {k:12s} {v.shape[1] / SR * 1000:5.0f} ms  {loud50(v.mean(axis=0)):6.1f} dBA  peak {20 * np.log10(np.abs(v).max()):5.1f}  {flag}")
        print(f"      {k:14s} shares <80 / 80-300 / 300-1k / 1-4k / >4k: {sh}   falls 40 dB in {fall:.2f} s")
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
