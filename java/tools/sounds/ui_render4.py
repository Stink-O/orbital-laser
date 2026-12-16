#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 4 (2026-12-06): three sets, each made a different way.

Kyle on round 3 (ui_render3.py): "those sound more sloppy"; round 2 (ui_render.py) was the closest ("not very slopp,
steps in the right direction") but "too rough" and "not very subtle". "just do another pass, try different sound
approaches". So each set here comes from its own method:

  A  objects   physical modelling: small real objects as banks of Faust's pm.modeFilter resonators (DawDreamer's Faust),
               struck by a pm.strikeModel-style excitation. Mode ratios from plate, bar and spring physics; damping that
               grows with frequency as in plastic, steel and ceramic: a composite button, a steel latch, a ceramic tap,
               a spring detent, a plastic housing.
  B  reworked  round 2's own sounds (what Kyle heard; the Servo and Bulkhead sets, not the glitch set) taken apart and
               put back smoother: harmonic/percussive separation (librosa) with the percussive grit turned down after
               the first milliseconds, a soothe-style spectral resonance suppressor over 1.2-7 kHz, the fronts eased,
               the tails shortened, the motors and air swells cut out (grains spliced from the sounds' own hits).
  C  pings     resonant-filter pings: a band-limited impulse rung through one or two resonant band-passes (Faust's
               fi.resonbp) whose centre glides a little, under a short AR envelope. How polished product interfaces get
               soft, defined "tocks": clean, tunable, nothing to distort; low Q so they read as taps, not notes.

Subtle but present: 2-6 dB under the game's click (-22 dBA, the measure of rounds 1-3), hover ~8 dB under. Short.
No chimes, dings, notes stepping a scale, grit or glitches. Own material only (round 2's files are our own renders).

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render4.py          # into review4/
    ... ui_render4.py --check | --sheet out.png
"""
import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from pathlib import Path

import dawdreamer as daw
import librosa
import numpy as np
import pedalboard as pb
import soundfile as sf

import ui_render as r2
import ui_render3 as r3
from ui_render import NAMES, SR, eq, fade, noise, peak1, place, plate, room, sequence, sheet, write_ogg

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review4"
R2 = r2.REPO / "docs/round-2026-12-06-uisound/review2/sets"

LEVEL = {"hover": -30.0, "turn": -27.0, "select": -26.0, "on": -26.0, "off": -27.0, "confirm": -25.0, "load": -24.0,
         "deny": -26.0, "warn": -25.0, "stop": -24.5, "open": -26.0, "close": -27.0}
MAX_LEN = {"hover": 0.09, "turn": 0.15, "select": 0.14, "on": 0.15, "off": 0.14, "confirm": 0.22, "load": 0.30,
           "deny": 0.22, "warn": 0.28, "stop": 0.30, "open": 0.30, "close": 0.30}
# round 3's finish() and check() with these limits (they read ui_render3's module settings)
r3.LEVEL, r3.MAX_LEN = LEVEL, MAX_LEN
r3.CENTROID, r3.CENTROID_LOW = (480.0, 2200.0), {"deny": 370.0, "warn": 400.0, "stop": 400.0, "load": 400.0}
r3.MAX_HI4K, r3.MAX_HI8K, r3.MAX_HARSH = 0.05, 0.004, 0.30
r3.TRIM_LONG = {"load": -48.0, "stop": -48.0}
r3.PEAK_MAX, r3.EASE_MS = -3.0, 6.0
r3.MULTI = r3.MULTI + ("load", "stop")      # weighty sounds swell to their loudest; their front is checked by top rise


# ---------------------------------------------------------------- A: physical models

def strike(seed, hard=4000.0, soft_hp=80.0, sharp=0.5, dur=0.012):
    """pm.strikeModel's excitation, seeded: noise band-passed HP..LP (the mallet: a higher LP is a harder contact),
    under an attack/release of 2 ms x sharpness each."""
    x = noise(dur, seed)
    x = eq(x, ("hp", soft_hp), ("lp", hard), ("lp", hard))
    a = max(int(0.002 * sharp * SR), 2)
    env = np.zeros(len(x))
    env[:a] = np.linspace(0, 1, a)
    env[a:2 * a] = np.linspace(1, 0, a)
    return x * env


def modal(exc, modes, length):
    """Faust: the excitation through a bank of pm.modeFilter(freq, t60, gain) resonators in parallel."""
    bank = ", ".join(f"pm.modeFilter({f:.2f}, {t:.4f}, {g:.4f})" for f, t, g in modes if f < SR / 2 - 2000)
    code = f'import("stdfaust.lib"); process = _ <: ({bank}) :> _;'
    y = np.zeros(int(length * SR))
    y[:len(exc)] = exc[:len(y)]
    eng = daw.RenderEngine(SR, 64)
    play = eng.make_playback_processor("exc", np.asarray(y, np.float32)[None, :])
    f = eng.make_faust_processor("modes")
    f.set_dsp_string(code)
    if not f.compile():
        raise RuntimeError("faust modal bank did not compile")
    eng.load_graph([(play, []), (f, ["exc"])])
    eng.render(length)
    out = eng.get_audio()
    out = out.mean(axis=0) if out.ndim == 2 else out
    return np.asarray(out, np.float64)[:len(y)]


def damped(f0, ratios, t60_0, gains, loss=0.8):
    """Mode table: f0 x ratio, t60 falling with frequency as (f0/f)**loss (material damping), the given gains."""
    return [(f0 * r, t60_0 * (1.0 / r) ** loss, g) for r, g in zip(ratios, gains)]


CLAMPED_PLATE = [1.0, 2.08, 3.41, 3.89, 5.00, 5.95]     # clamped circular plate (Bessel roots, squared ratio)
FREE_BAR = [1.0, 2.756, 5.404, 8.933]                    # free-free bar (Euler-Bernoulli)
THICK_PLATE = [1.0, 1.94, 2.90, 3.70, 4.50]              # thick ceramic disc, measured-style spacing
SPRING = [1.0, 2.02, 3.05, 4.10]                         # helical spring, nearly harmonic


def button(seed, f0=520, hard=3000, length=0.12):
    """A dense composite push button: its cap's plate modes, heavily damped, and the cap bottoming into the housing."""
    modes = damped(f0, CLAMPED_PLATE, 0.045, [1.0, 0.7, 0.45, 0.35, 0.22, 0.15], 0.9) + [(185.0, 0.05, 0.9)]
    return peak1(modal(strike(seed, hard, sharp=0.6), modes, length))


def latch(seed, f0=1050, hard=5000, length=0.1):
    """A precision steel latch: a small free bar (few, brighter modes, steel's low loss kept short by its mounting)
    and the mounting's own heavier mode."""
    modes = damped(f0, FREE_BAR, 0.022, [0.6, 0.3, 0.12, 0.05], 0.6) + [(330.0, 0.045, 1.0), (760.0, 0.022, 0.5)]
    return peak1(modal(strike(seed, hard, sharp=0.4), modes, length))


def ceramic(seed, f0=1250, hard=3500, length=0.1):
    """A small ceramic tap: a thick disc, its modes close and short."""
    modes = damped(f0, THICK_PLATE, 0.020, [1.0, 0.6, 0.4, 0.25, 0.15], 1.0) + [(420.0, 0.02, 0.6)]
    return peak1(modal(strike(seed, hard, sharp=0.5), modes, length))


def detent(seed, length=0.1):
    """A damped spring detent: a ball snapping into a notch (a small steel body struck twice, in and out, 14 ms apart)
    over the spring's low coil modes, heavily damped so it never boings."""
    body = damped(1400, FREE_BAR, 0.012, [0.5, 0.2, 0.08, 0.03], 0.6) + [(560.0, 0.014, 0.8)]
    coil = damped(240, SPRING, 0.022, [0.5, 0.25, 0.12, 0.06], 0.7)
    exc = place(0.03, [(0, strike(seed, 3200, sharp=0.9), 0), (0.014, strike(seed + 1, 2600, sharp=0.9), -5)])
    return peak1(modal(exc, body + coil, length))


def housing(seed, f0=150, hard=1800, length=0.25, t60=0.06):
    """A plastic housing / panel: a larger clamped plate, low, for weight."""
    modes = damped(f0, CLAMPED_PLATE, t60, [1.0, 0.8, 0.55, 0.45, 0.3, 0.2], 0.8)
    return peak1(modal(strike(seed, hard, soft_hp=40, sharp=0.8, dur=0.02), modes, length))


def a_bus(x, rmix=0.06, pmix=0.0):
    x = eq(x, ("hp", 60), ("hs", 5000, -3), ("lp", 9000))
    if pmix:
        x = plate(x, pmix, decay=0.3, damp=0.65, bw=0.6, pre_ms=4, tail=0.25)
    return room(x, rmix, 0.08, 9)


def a_set():
    s = {}
    s["hover"] = a_bus(button(101, 600, 1800, 0.07), 0.04)
    s["turn"] = a_bus(detent(111), 0.05)
    s["select"] = a_bus(place(0.12, [(0, button(121, 620, 3800), 0), (0.001, latch(122, 1100, 3000), -14)]))
    s["on"] = a_bus(place(0.13, [(0, latch(131, 1050, 4500), -4), (0.01, button(132, 540, 3200), 0)]))
    s["off"] = a_bus(place(0.12, [(0, button(141, 480, 2200), 0), (0.018, latch(142, 950, 3000), -10)]))
    s["confirm"] = a_bus(place(0.2, [(0, button(151, 520, 3000), -2), (0.065, button(152, 460, 2600), 0),
                                     (0.065, housing(153, 170, 1600, 0.13, 0.04), -6)]))
    s["load"] = a_bus(place(0.3, [(0, housing(161, 140, 2000, 0.3, 0.08), 0), (0.002, latch(162, 1000, 4000), -6),
                                  (0.002, button(163, 500, 2500), -5)]), 0.06, 0.06)
    s["deny"] = a_bus(place(0.2, [(0, housing(171, 240, 1400, 0.1, 0.03), 0), (0.001, button(173, 430, 1600), -6),
                                  (0.075, housing(172, 240, 1300, 0.1, 0.03), -3), (0.076, button(174, 430, 1500), -9)]))
    s["warn"] = a_bus(place(0.26, [(0, ceramic(181, 1100, 2500), -3), (0, housing(182, 170, 1400, 0.12, 0.04), 0),
                                   (0.13, ceramic(183, 1100, 2300), -6), (0.13, housing(184, 170, 1300, 0.12, 0.04), -3)]))
    s["stop"] = a_bus(place(0.3, [(0, housing(191, 150, 2200, 0.3, 0.08), -3), (0.002, button(192, 520, 3400), 0),
                                  (0.004, latch(193, 900, 3500), -8)]), 0.06, 0.06)
    s["open"] = a_bus(place(0.28, [(0, latch(201, 1000, 3000), -6), (0.03, detent(202), -6),
                                   (0.15, housing(203, 165, 1700, 0.13, 0.05), 0), (0.152, button(204, 520, 2600), -6)]))
    s["close"] = a_bus(place(0.26, [(0, housing(211, 160, 1800, 0.14, 0.05), 0), (0.002, button(212, 500, 2600), -5),
                                    (0.11, latch(213, 980, 3200), -7)]))
    return s


# ---------------------------------------------------------------- B: round 2 reworked

def r2_sound(key, name, t0=0.0, t1=None):
    x, sr = sf.read(R2 / key / f"{name}.ogg")
    assert sr == SR
    a = int(t0 * SR)
    b = int(t1 * SR) if t1 else len(x)
    return fade(np.asarray(x[a:b], np.float64), 3.0 if t0 else 0.0, 4.0)


def soothe(x, lo=1200, hi=7000, depth=0.5, width_oct=0.33):
    """Spectral smoothing in the manner of a resonance suppressor: in lo..hi Hz, any bin standing over the spectrum's
    own smoothed contour (a 1/3-octave average around it) is pulled toward it by `depth`, frame by frame. Peaks and
    rasp go, the balance stays. Then harmonic/percussive separation: the percussive part (grit, crackle) is kept for the
    first 4 ms of each event and turned down 9 dB after."""
    n_fft, hop = 1024, 128
    D = librosa.stft(x.astype(np.float32), n_fft=n_fft, hop_length=hop)
    H, P = librosa.decompose.hpss(D, margin=1.0)
    M = np.abs(D) + 1e-12
    f = librosa.fft_frequencies(sr=SR, n_fft=n_fft)
    # contour: average of |D| over +-width/2 octaves around each bin
    lo_i = np.searchsorted(f, f * 2 ** (-width_oct / 2))
    hi_i = np.searchsorted(f, f * 2 ** (width_oct / 2))
    c = np.cumsum(np.vstack([np.zeros((1, M.shape[1])), M]), axis=0)
    contour = (c[hi_i] - c[lo_i]) / np.maximum(hi_i - lo_i, 1)[:, None]
    band = ((f >= lo) & (f <= hi))[:, None]
    over = np.maximum(M / (contour + 1e-12), 1.0)
    gain = np.where(band, over ** (-depth), 1.0)
    # percussive grit after the front
    onset = librosa.onset.onset_strength(S=np.abs(D), sr=SR, hop_length=hop)
    keep = np.zeros(D.shape[1])
    for i in np.nonzero(onset > onset.max() * 0.3)[0]:
        keep[i:i + max(1, int(0.004 * SR / hop))] = 1
    pmix = np.where(keep > 0, 1.0, r2.db(-9))
    Y = (H + P * pmix[None, :]) * gain
    y = librosa.istft(Y, hop_length=hop, length=len(x))
    return np.asarray(y, np.float64)


def shorten(x, hold_ms, tau_ms):
    """Tails shortened: after the loudest moment plus hold_ms, an extra exponential fall with time constant tau_ms."""
    pk = int(np.argmax(r2.follow(x, 0.5, 20)))
    t = np.arange(len(x)) - pk - int(hold_ms * SR / 1000)
    return x * np.where(t > 0, np.exp(-np.clip(t, 0, None) / (tau_ms * SR / 1000)), 1.0)


def rework(x, hold=20, tau=35, ease=3.0, top=9000):
    y = soothe(x)
    y = shorten(y, hold, tau)
    y = r2.ease_top(y, ease)
    return eq(y, ("hp", 70), ("ls", 220, -3), ("pk", 2400, 4.0, 0.8), ("hs", 6000, -1.5), ("lp", top))


def b_set():
    A, C = "a", "c"
    s = {}
    s["hover"] = rework(r2_sound(A, "hover"), 10, 18)
    s["turn"] = rework(r2_sound(A, "turn"), 50, 25)
    s["select"] = rework(r2_sound(A, "select"), 20, 30)
    s["on"] = rework(r2_sound(A, "on"), 30, 30)
    s["off"] = rework(r2_sound(A, "off"), 30, 28)
    s["confirm"] = rework(r2_sound(A, "confirm"), 15, 40)          # its second press is the loudest moment
    # the load and stop: the Bulkhead's lock without its air swell (cut 20 ms before the hit), the Servo's latch on it
    s["load"] = rework(place(0.5, [(0, r2_sound(C, "load", 0.228), 0), (0.008, r2_sound(A, "load", 0.222, 0.27), -9)]), 30, 45, top=5000)
    s["deny"] = rework(r2_sound(C, "deny"), 90, 35)
    s["warn"] = rework(r2_sound(C, "warn"), 165, 30, top=5000)
    s["stop"] = rework(place(0.5, [(0, r2_sound(C, "stop", 0.0, 0.5), 0), (0.0, r2_sound(A, "stop", 0.0, 0.04), -8)]), 30, 45, top=5000)
    # open and close: spliced grains of the Servo's own hits, the motor and air between them left out
    s["open"] = rework(place(0.3, [(0, r2_sound(A, "open", 0.0, 0.05), -2), (0.12, r2_sound(A, "open", 0.185), 0)]), 25, 40)
    s["close"] = rework(place(0.3, [(0, r2_sound(C, "close", 0.105, 0.4), 0), (0.0, r2_sound(A, "close", 0.135, 0.2), -6)]), 25, 40)
    return s


# ---------------------------------------------------------------- C: resonant pings

def ping(f_from, f_to, q=4.0, glide_ms=12.0, dec_ms=40.0, att_ms=2.5, width_ms=0.6, length=0.15):
    """Faust: a band-limited impulse (a raised-cosine pulse width_ms wide) rung through fi.resonbp(fc, Q, 1), fc
    gliding f_from -> f_to (exponential, glide_ms), under an attack/decay envelope."""
    n = int(length * SR)
    t = np.arange(n) / SR
    exc = np.zeros(n)
    w = max(int(width_ms * SR / 1000), 3)
    exc[:w] = np.hanning(w + 2)[1:-1]
    fc = f_to + (f_from - f_to) * np.exp(-t / (glide_ms / 1000))
    eng = daw.RenderEngine(SR, 64)
    play = eng.make_playback_processor("in", np.vstack([exc, fc]).astype(np.float32))
    f = eng.make_faust_processor("ping")
    f.set_dsp_string(f'import("stdfaust.lib"); process = _, _ : \\(x, c).(x : fi.resonbp(c, {q:g}, 1));')
    if not f.compile():
        raise RuntimeError("faust ping did not compile")
    eng.load_graph([(play, []), (f, ["in"])])
    eng.render(length)
    y = eng.get_audio()
    y = np.asarray(y.mean(axis=0) if y.ndim == 2 else y, np.float64)[:n]
    env = np.minimum(t / (att_ms / 1000), 1.0) * np.exp(-t / (dec_ms / 1000 / 3))
    return peak1(y * env)


def c_bus(x, rmix=0.06, pmix=0.0):
    x = eq(x, ("hp", 70), ("hs", 5000, -3), ("lp", 9000))
    if pmix:
        x = plate(x, pmix, decay=0.3, damp=0.6, bw=0.6, pre_ms=4, tail=0.25)
    return room(x, rmix, 0.08, 9)


def tock(f, body_f, dec=40, q=3.5, body_db=-4, glide=1.25, att=2.5):
    """The house sound: a ping falling a little into place, and a lower, wider body ping under it."""
    return place(0.16, [(0, ping(f * glide, f, q, 10, dec, att), 0), (0, ping(body_f * 1.3, body_f, 2.0, 14, dec * 1.3, att), body_db)])


def c_set():
    s = {}
    s["hover"] = c_bus(place(0.08, [(0, ping(1700, 1450, 3.0, 6, 18), 0), (0, ping(700, 600, 2.0, 8, 20), -8)]), 0.04)
    s["turn"] = c_bus(place(0.13, [(0, tock(1150, 420, 25, 3.0, -6), 0), (0.032, tock(1150, 420, 20, 3.0, -8), -6)]))
    s["select"] = c_bus(tock(980, 330, 40))
    s["on"] = c_bus(place(0.15, [(0, ping(1900, 1600, 3.0, 6, 16), -9), (0.012, tock(1050, 360, 40, 3.5), 0)]))
    s["off"] = c_bus(place(0.14, [(0, tock(820, 300, 36, 3.0, -3), 0), (0.02, ping(1300, 1150, 2.5, 6, 16), -12)]))
    s["confirm"] = c_bus(place(0.2, [(0, tock(980, 330, 32), -2), (0.065, tock(880, 260, 55, 3.5, -2), 0)]), 0.06, 0.05)
    s["load"] = c_bus(place(0.3, [(0, tock(720, 190, 90, 3.0, -5, 1.35), 0), (0, ping(140, 105, 1.6, 30, 160), -12),
                                  (0.002, ping(1500, 1300, 3.0, 6, 20), -10)]), 0.06, 0.08)
    s["deny"] = c_bus(place(0.2, [(0, tock(600, 220, 32, 2.4, -3, 1.25, 4.5), 0), (0.075, tock(600, 220, 32, 2.4, -3, 1.25, 4.5), -3)]))
    s["warn"] = c_bus(place(0.26, [(0, tock(760, 240, 45, 3.0, -2), 0), (0.13, tock(760, 240, 40, 3.0, -2), -3)]), 0.06, 0.04)
    s["stop"] = c_bus(place(0.3, [(0, tock(620, 170, 100, 2.8, -4, 1.4), 0), (0, ping(120, 90, 1.6, 30, 170), -11),
                                  (0.002, ping(1400, 1200, 3.0, 6, 20), -10)]), 0.06, 0.08)
    s["open"] = c_bus(place(0.28, [(0, ping(1400, 1250, 2.5, 8, 18), -8), (0.05, ping(900, 1000, 2.0, 40, 50), -10),
                                   (0.15, tock(1000, 340, 40), 0)]), 0.06, 0.04)
    s["close"] = c_bus(place(0.26, [(0, ping(1000, 880, 2.0, 40, 50), -10), (0.11, tock(860, 290, 45, 3.2, -3), 0),
                                    (0.112, ping(1300, 1150, 2.5, 6, 16), -12)]), 0.06, 0.04)
    return s


SETS = {"a": ("Objects", a_set), "b": ("Reworked", b_set), "c": ("Pings", c_set)}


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
        built[key] = {n: r3.finish(raw[n], n) for n in NAMES}
        b, tables[key] = r3.check(key, built[key])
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
