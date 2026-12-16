#!/usr/bin/env python3
"""The Uplink's own interface sounds, synthesised from scratch: candidate sets for Kyle to pick from (2026-12-06).

Kyle: "i dont want any minecraft soudns in the ui. i want it to be sublte, but fitting". Today the wheel plays the game's
button click (SoundEvents.UI_BUTTON_CLICK) at different pitches, the beacon's activate for a load and the dispenser's
fail for LOADING; TODAY below is the whole inventory, sound by sound. This builds three different sets of the same twelve
sounds, nothing sampled, nothing from the game, every number below:

  A  tonal     soft, damped tones in a low register with an airy bed: a console that answers in pitch
  B  latch     a padded switch panel: body resonances struck through felt, detents and seated latches, no bright click
  C  pressure  breath and low pressure: filtered air over soft low pulses, nothing struck

The twelve, and the calls in the Java port (java/common/src/client/...) each would replace (TODAY):

  open      the wheel opens: WheelScreen() click(0.5, 1.4)
  close     the wheel closes without a pick (Escape, its key, another screen): silent today (WheelScreen.removed)
  hover     the pointer onto a blade or control: silent today; the warning card's arrow/Tab moves click(0.3, 1.4)
  turn      a page turn: Act.Turned (arrows, tabs, the settings page opened) click(0.5, 1.2); right-click, scroll and the
            arrow keys in WheelScreen click(0.5, 1.2); the warning card's BACK (Escape) click(0.5, 1.2)
  select    an option picked: Act.Opt (SOUND, KNOCK, FOLLOW, IMPACT, FLASH, CREASE, WORM, APPROACH, ARRIVAL, COLOUR)
            click(0.6, 1.3); FLY SPEED bar click(0.5, 1.2-1.6 by speed); a field focused (FLY SPEED, SEED) click(0.5, 1.4);
            TEST THIS PC click(0.5, 1.4); QUALITY FULL/FAST/PERFORMANCE click(0.6, 1.0/1.6/2.0); FOLD SMOOTHING
            click(0.6, 1.2/1.6)
  on / off  a switch: TERRAIN, PANEL, SEED LOCK, DON'T ASK AGAIN: click(0.6, 1.6 on / 1.0 off); FAR LAND click(0.6,
            1.2 on / 1.6 off)
  confirm   accepted: a typed FLY SPEED or SEED taken (Enter) click(0.6, 1.6); THIS PC's APPLY, ASK AGAIN click(0.6, 1.6)
  load      a laser loaded (a blade clicked, Enter, LOAD ANYWAY, or a setting changed under another laser):
            WheelChoices.beacon() = BEACON_ACTIVATE at pitch 1.6, volume 0.5
  deny      refused: Act.Refused click(0.6, 0.6); a bad typed number click(0.6, 0.6); SEED LOCK with no seed yet
            click(0.6, 0.6); the Override pressed while its laser is LOADING (StatusPanel.heldBack) DISPENSER_FAIL 1.2/0.5
  warn      the warning card opens (Act.Warned) click(0.6, 0.8)
  stop      STOP STRIKE (Act.Stop) click(0.6, 0.8)

Silent today and left so: typing a character or Backspace in a field, NO TARGET IN RANGE (text only), the HUD panel, the
key hints. Not interface (the Orbital Override's own charge/fire/release/switch, already the mod's own sounds shaped from
CC0 recordings: OverrideSounds, positional in the hand) and the strikes' sounds are out of this.

Rules (UI-SOUNDS.md): quiet, short, soft attack, dark (no clinks, dings, chimes, taps or bright
synthetic detail: a check below fails a sound with more than MAX_HI of its energy over 2 kHz), most under 150 ms and
open/close under 400 ms, 48 kHz mono, faded at both ends, no DC. Each sound's loudest 50 ms, A-weighted (quiet sounds
are heard about that way: a low sound needs more level to sound as loud), sits at LEVEL, the files at the level they would
play at volume 1.0. The game's click as the wheel plays it today (volume 0.5-0.6) measures about -22 dBA the same way, so
these sit 3 to 12 dB under it, the same set's sounds matched to each other.

    python3 java/tools/sounds/ui_synth.py                 # every set into java/docs/round-2026-12-06-uisound/review/
    python3 java/tools/sounds/ui_synth.py --out DIR       # elsewhere
    python3 java/tools/sounds/ui_synth.py --check         # the measures only, nothing written

Deterministic: fixed seeds, the same files every run (ffmpeg's vorbis encoder with bitexact flags).
"""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

for _v in ("OMP_NUM_THREADS", "OPENBLAS_NUM_THREADS", "MKL_NUM_THREADS"):
    os.environ.setdefault(_v, "1")
import numpy as np  # noqa: E402
from scipy.io import wavfile  # noqa: E402
from scipy.signal import bilinear, butter, lfilter, sosfilt  # noqa: E402

SR = 48000
NAMES = ["open", "close", "hover", "turn", "select", "on", "off", "confirm", "load", "deny", "warn", "stop"]

# loudest 50 ms, A-weighted dB (see the docstring)
LEVEL = {"hover": -34.0, "turn": -28.5, "select": -27.5, "on": -27.0, "off": -28.0, "confirm": -26.5, "load": -25.0,
         "deny": -27.5, "warn": -27.0, "stop": -27.0, "open": -28.0, "close": -29.0}
MAX_LEN = {"open": 0.40, "close": 0.40, "load": 0.40, "stop": 0.30, "warn": 0.25, "confirm": 0.20}  # the rest 0.15
MAX_HI = 0.03  # energy share over 2 kHz
PEAK_MAX = -8.0  # dBFS
REPO = Path(__file__).resolve().parents[2]
OUT = REPO / "docs/round-2026-12-06-uisound/review"


# ---- building blocks ----

def t_of(dur):
    return np.arange(int(round(dur * SR))) / SR


def env(dur, attack, tau, hold=0.0):
    """A raised-cosine rise over `attack`, `hold` flat, then an exponential fall with time constant `tau`."""
    t = t_of(dur)
    e = np.where(t < attack, 0.5 - 0.5 * np.cos(np.pi * np.clip(t / max(attack, 1e-6), 0, 1)), 1.0)
    d = np.clip(t - attack - hold, 0, None)
    return e * np.exp(-d / tau)


def swell(dur, peak_at, rise_pow=1.6, fall_tau=0.08):
    """Rises smoothly to 1 at `peak_at`, then falls: the shape of an airy swell."""
    t = t_of(dur)
    up = np.clip(t / peak_at, 0, 1)
    up = 0.5 - 0.5 * np.cos(np.pi * up ** (1 / rise_pow))
    return np.where(t < peak_at, up, np.exp(-(t - peak_at) / fall_tau))


def tone(dur, f0, partials=((1, 1.0),), glide=0.0, glide_tau=0.03, vib=0.0, phase=0.0):
    """Harmonic partials (ratio, amplitude) on f0, whose pitch starts `glide` semitones off and eases home."""
    t = t_of(dur)
    semis = glide * np.exp(-t / glide_tau)
    f = f0 * 2 ** (semis / 12) * (1 + vib * np.sin(2 * np.pi * 5.0 * t))
    ph = 2 * np.pi * np.cumsum(f) / SR + phase
    out = np.zeros_like(t)
    for r, a in partials:
        if f0 * r < SR / 2 - 1000:
            out += a * np.sin(r * ph)
    return out


def tone_path(dur, f_from, f_to, shape=1.0, partials=((1, 1.0),)):
    """A tone whose pitch moves from f_from to f_to over the whole length, eased (shape > 1: late, < 1: early)."""
    t = t_of(dur)
    k = (t / dur) ** shape
    f = f_from * (f_to / f_from) ** (0.5 - 0.5 * np.cos(np.pi * k))
    ph = 2 * np.pi * np.cumsum(f) / SR
    return sum(a * np.sin(r * ph) for r, a in partials)


def noise(dur, seed):
    return np.random.default_rng(seed).standard_normal(len(t_of(dur)))


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], "bandpass", fs=SR, output="sos"), x)


def bpn(x, lo, hi):
    """Band-passed noise at a set level (RMS 0.35, a sine of 0.5): the air's level reads off its multiplier."""
    y = bp(x, lo, hi)
    return y * 0.35 / np.sqrt(np.mean(y ** 2))


def lp(x, fc, order=2):
    return sosfilt(butter(order, fc, "lowpass", fs=SR, output="sos"), x)


def hp(x, fc, order=2):
    return sosfilt(butter(order, fc, "highpass", fs=SR, output="sos"), x)


def lp_moving(x, fc_from, fc_to, steps=48):
    """A one-pole-pair lowpass whose corner moves (log) from fc_from to fc_to: a filter opening or closing smoothly."""
    n = len(x)
    out = np.zeros(n)
    edges = np.linspace(0, n, steps + 1).astype(int)
    zi = None
    for k in range(steps):
        fc = fc_from * (fc_to / fc_from) ** (k / max(steps - 1, 1))
        b, a = butter(2, fc, "lowpass", fs=SR)
        if zi is None:
            zi = np.zeros(max(len(a), len(b)) - 1)
        seg, zi = lfilter(b, a, x[edges[k]:edges[k + 1]], zi=zi)
        out[edges[k]:edges[k + 1]] = seg
    return out


def lp_curve(x, fcs):
    """As lp_moving, the corner following the list `fcs` (Hz), spread evenly over the sound."""
    n = len(x)
    out = np.zeros(n)
    edges = np.linspace(0, n, len(fcs) + 1).astype(int)
    zi = None
    for k, fc in enumerate(fcs):
        b, a = butter(2, fc, "lowpass", fs=SR)
        if zi is None:
            zi = np.zeros(max(len(a), len(b)) - 1)
        seg, zi = lfilter(b, a, x[edges[k]:edges[k + 1]], zi=zi)
        out[edges[k]:edges[k + 1]] = seg
    return out


def smooth_curve(points, n=64):
    """(position 0..1, value) pairs to n values, log-interpolated."""
    p = np.array(points, float)
    xs = np.linspace(0, 1, n)
    return np.exp(np.interp(xs, p[:, 0], np.log(p[:, 1])))


def felt(width):
    """A soft strike: a raised-cosine pulse `width` seconds wide (wider is softer and darker)."""
    n = max(3, int(width * SR))
    return 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(n) / (n - 1))


def modes(dur, exc, bank):
    """`exc` through a bank of resonators (freq Hz, decay tau s, gain): a struck body."""
    x = np.zeros(len(t_of(dur)))
    x[:len(exc)] = exc[:len(x)]
    out = np.zeros_like(x)
    for f, tau, g in bank:
        r = np.exp(-1 / (tau * SR))
        w = 2 * np.pi * f / SR
        b = [(1 - r) * 2 * np.sin(w)]  # (about unity at the mode whatever its pitch)
        a = [1, -2 * r * np.cos(w), r * r]
        out += 10 * g * lfilter(b, a, x)  # (a mode of gain 1 struck through felt peaks near 0.75)
    return out


def at(dur, *parts):
    """Lay parts (offset s, signal) on a silent track `dur` long."""
    out = np.zeros(len(t_of(dur)))
    for off, s in parts:
        i = int(round(off * SR))
        m = min(len(s), len(out) - i)
        if m > 0:
            out[i:i + m] += s[:m]
    return out


def finish(x, name):
    """No DC or rumble, nothing bright, faded ends, set to its LEVEL."""
    x = hp(x, 70, 2)  # (nothing under 70 Hz: a UI sound needs no sub, and most speakers have none)
    x = lp(x, 5200, 2)
    n_in = int(0.0015 * SR)
    x[:n_in] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(n_in) / n_in)
    # the tail: from where it has fallen 60 dB under its loudest, or the end, a cosine fade over the last 12 ms
    a = np.abs(x)
    above = np.nonzero(a > a.max() * 1e-3)[0]
    end = min(len(x), above[-1] + int(0.004 * SR)) if len(above) else len(x)
    x = x[:end]
    n_out = min(int(0.012 * SR), len(x) // 3)
    x[-n_out:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(n_out) / n_out)
    x[-1] = 0.0
    x = x - np.mean(x) * np.hanning(len(x)) / np.mean(np.hanning(len(x)))  # (what DC is left, out without touching the ends)
    x = x * 10 ** ((LEVEL[name] - loud50(x)) / 20)
    # a low sound needs a lot of level to reach its A-weighted mark: no peak over PEAK_MAX (it then sits a little under it;
    # with real bass in the headphones it is heard about level again)
    return x * min(1.0, 10 ** ((PEAK_MAX - 20 * np.log10(np.abs(x).max())) / 20))


# ---- measures ----

def a_weight(x):
    """IEC 61672 A-weighting (the analogue filter through the bilinear transform)."""
    f1, f2, f3, f4 = 20.598997, 107.65265, 737.86223, 12194.217
    num = [(2 * np.pi * f4) ** 2 * 10 ** (1.9997 / 20), 0, 0, 0, 0]
    den = np.polymul([1, 4 * np.pi * f4, (2 * np.pi * f4) ** 2], [1, 4 * np.pi * f1, (2 * np.pi * f1) ** 2])
    den = np.polymul(np.polymul(den, [1, 2 * np.pi * f3]), [1, 2 * np.pi * f2])
    b, a = bilinear(num, den, SR)
    return lfilter(b, a, x)


def loud50(x):
    """The loudest 50 ms, A-weighted, dB."""
    x = a_weight(x)
    w = int(0.05 * SR)
    if len(x) <= w:
        return 10 * np.log10(np.mean(x ** 2) + 1e-20)
    c = np.concatenate([[0], np.cumsum(x ** 2)])
    return 10 * np.log10(((c[w:] - c[:-w]) / w).max() + 1e-20)


def measure(x):
    E = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    tot = E.sum() + 1e-20
    pk = np.argmax(np.abs(x))
    return {
        "len": len(x) / SR,
        "peak": 20 * np.log10(np.abs(x).max() + 1e-20),
        "loud50": loud50(x),
        "centroid": (f * E).sum() / tot,
        "hi2k": E[f > 2000].sum() / tot,
        "hi4k": E[f > 4000].sum() / tot,
        "dc": abs(x.mean()) / (np.abs(x).max() + 1e-20) * 1e-3,
        "rise_ms": 1000 * pk / SR,
        "ends": (abs(x[0]), abs(x[-1])),
    }


# ---- set A: tonal ----

def a_set():
    S = {}
    # hover: one soft, damped tone (A4 is too bright: D5 under a lowpass, the second partial faint)
    d = 0.08
    s = tone(d, 587.3, ((1, 1.0), (2, 0.08))) * env(d, 0.005, 0.016)
    S["hover"] = lp(s, 1600)
    # turn: a short tone that leans up a whole tone, over a breath of air
    d = 0.13
    s = tone_path(d, 415.3, 466.2, 0.8, ((1, 1.0), (2, 0.12), (3, 0.03))) * env(d, 0.008, 0.035)
    air = bpn(noise(d, 11), 300, 1400) * swell(d, 0.03, fall_tau=0.03) * 0.25
    S["turn"] = lp(s + air, 2200)
    # select: a soft fifth, damped
    d = 0.12
    s = (tone(d, 523.3, ((1, 1.0), (2, 0.1))) + 0.45 * tone(d, 784.0)) * env(d, 0.006, 0.028)
    S["select"] = lp(s, 1900)
    # on: the tone rises into place (two semitones under, easing up); off: falls into place, darker
    d = 0.13
    s = tone(d, 587.3, ((1, 1.0), (2, 0.12), (3, 0.03)), glide=-2.0, glide_tau=0.018) * env(d, 0.006, 0.032)
    S["on"] = lp(s, 2000)
    s = tone(d, 440.0, ((1, 1.0), (2, 0.06)), glide=2.0, glide_tau=0.02) * env(d, 0.006, 0.03)
    S["off"] = lp(s, 1300)
    # confirm: an open fifth that blooms a touch (slower rise), G4 and D5
    d = 0.19
    e = env(d, 0.012, 0.055)
    s = (tone(d, 392.0, ((1, 1.0), (2, 0.1))) + 0.6 * tone(d, 587.3, ((1, 1.0),))) * e
    S["confirm"] = lp(s, 2000)
    # load: the pick: a low warm chord with a soft weight under it and air that swells and settles
    d = 0.40
    chord = (tone(d, 196.0, ((1, 1.0), (2, 0.25), (3, 0.08))) + 0.7 * tone(d, 293.7, ((1, 1.0), (2, 0.15)))
             + 0.35 * tone(d, 392.0)) * env(d, 0.018, 0.12)
    weight = tone(d, 98.0, glide=3.0, glide_tau=0.025) * env(d, 0.006, 0.05) * 0.4
    air = lp_moving(bpn(noise(d, 12), 200, 2000), 1600, 400) * swell(d, 0.05, fall_tau=0.09) * 0.22
    S["load"] = lp(chord + weight + air, 1800)
    # deny: a low dull tone that sags a semitone, lowpassed: a soft "no"
    d = 0.14
    s = tone_path(d, 233.1, 207.7, 0.7, ((1, 1.0), (2, 0.3), (3, 0.1))) * env(d, 0.008, 0.04)
    S["deny"] = lp(s, 700)
    # warn: two close low tones beating slowly (caution, not alarm)
    d = 0.24
    s = (tone(d, 246.9, ((1, 1.0), (2, 0.15))) + 0.8 * tone(d, 261.6, ((1, 1.0), (2, 0.1)))) * env(d, 0.02, 0.09)
    S["warn"] = lp(s, 1000)
    # stop: a power-down, the tone falling a fifth as it fades
    d = 0.28
    s = tone_path(d, 329.6, 207.7, 0.9, ((1, 1.0), (2, 0.2), (3, 0.05))) * env(d, 0.01, 0.09)
    S["stop"] = lp_moving(s, 1600, 400)
    # open: the low airy swell, a soft fifth fading in under it
    d = 0.40
    sw = swell(d, 0.15, fall_tau=0.09)
    air = lp_curve(bpn(noise(d, 13), 150, 2500), smooth_curve([(0, 300), (0.38, 1400), (1, 420)])) * sw
    pad = (tone(d, 110.0, ((1, 1.0), (2, 0.3))) + 0.6 * tone(d, 164.8, ((1, 1.0), (2, 0.2)))) * swell(d, 0.17, fall_tau=0.1)
    glint = tone(d, 659.3) * swell(d, 0.16, fall_tau=0.05) * 0.12
    S["open"] = air * 0.8 + pad * 0.6 + glint
    # close: the swell turned round: quicker to arrive, falling away with the fifth sinking
    d = 0.34
    sw = swell(d, 0.06, fall_tau=0.075)
    air = lp_curve(bpn(noise(d, 14), 150, 2500), smooth_curve([(0, 1100), (1, 220)])) * sw
    pad = (tone_path(d, 164.8, 110.0, 0.8, ((1, 1.0), (2, 0.25))) + 0.6 * tone_path(d, 246.9, 164.8, 0.8)) * swell(d, 0.05, fall_tau=0.08)
    S["close"] = air * 0.8 + pad * 0.6
    return S


# ---- set B: latch ----

def b_set():
    S = {}
    # hover: a soft detent: a low body touched through felt
    d = 0.06
    s = modes(d, felt(0.0015), [(330, 0.012, 1.0), (740, 0.008, 0.5), (1150, 0.005, 0.2)])
    S["hover"] = lp(s, 1800)
    # turn: a short slide of a padded wheel that drops into its detent
    d = 0.13
    slide = bpn(noise(d, 21), 250, 1100) * swell(d, 0.028, rise_pow=1.2, fall_tau=0.01) * 0.35
    det = modes(d - 0.03, felt(0.0018), [(210, 0.025, 1.0), (480, 0.015, 0.6), (900, 0.008, 0.25)])
    S["turn"] = lp(at(d, (0, slide), (0.03, det)), 2000)
    # select: a firmer detent with more body
    d = 0.11
    s = modes(d, felt(0.0017), [(180, 0.03, 1.0), (420, 0.018, 0.7), (760, 0.01, 0.35), (1250, 0.006, 0.12)])
    S["select"] = lp(s, 2000)
    # on: a latch in two stages, a light catch then the seat; off: the seat lifting, lower and softer
    d = 0.13
    catch = modes(0.05, felt(0.0012), [(620, 0.008, 0.6), (1100, 0.005, 0.25)])
    seat = modes(0.1, felt(0.0021), [(240, 0.028, 1.0), (520, 0.016, 0.6), (930, 0.008, 0.2)])
    S["on"] = lp(at(d, (0, catch * 0.5), (0.028, seat)), 2000)
    lift = modes(0.1, felt(0.0024), [(170, 0.03, 1.0), (390, 0.016, 0.5)])
    rel = modes(0.05, felt(0.0018), [(460, 0.008, 0.5)])
    S["off"] = lp(at(d, (0, lift), (0.034, rel * 0.35)), 1400)
    # confirm: a seat that lands with weight and rings a little in its housing
    d = 0.18
    body = modes(d, felt(0.0021), [(185, 0.04, 0.8), (370, 0.03, 0.85), (640, 0.016, 0.45), (1040, 0.008, 0.15)])
    thud = tone(d, 98.0, glide=4.0, glide_tau=0.012) * env(d, 0.003, 0.03) * 0.15
    S["confirm"] = lp(body + thud, 1900)
    # load: a breech that slides home and locks, a small settle after
    d = 0.40
    slide = lp_moving(bpn(noise(0.16, 22), 180, 1400), 450, 1100) * swell(0.16, 0.14, rise_pow=1.0, fall_tau=0.01) * 0.3
    lock = modes(0.24, felt(0.0024), [(110, 0.05, 0.7), (210, 0.045, 0.8), (380, 0.025, 0.55), (690, 0.012, 0.25)])
    sub = tone(0.24, 82.4, glide=5.0, glide_tau=0.015) * env(0.24, 0.003, 0.05) * 0.25
    settle = modes(0.12, felt(0.0024), [(160, 0.03, 1.0), (360, 0.015, 0.4)])
    S["load"] = lp(at(d, (0, slide), (0.14, lock + sub), (0.215, settle * 0.18)), 1700)
    # deny: a latch that won't go: two dull, padded knocks, the second smaller
    d = 0.15
    k = modes(0.08, felt(0.0030), [(150, 0.025, 0.8), (320, 0.016, 0.7), (560, 0.008, 0.25)])
    S["deny"] = lp(at(d, (0, k), (0.065, k * 0.55)), 700)
    # warn: one heavy knock, its housing humming low a moment after
    d = 0.24
    knock = modes(d, felt(0.0027), [(140, 0.07, 1.0), (300, 0.03, 0.4), (520, 0.012, 0.15)])
    S["warn"] = lp(knock, 1100)
    # stop: a breaker thrown: a slide down, then a deep thunk
    d = 0.28
    slide = lp_moving(bpn(noise(0.12, 23), 150, 1200), 1100, 300) * swell(0.12, 0.03, fall_tau=0.06) * 0.3
    thunk = modes(0.2, felt(0.0030), [(105, 0.05, 0.7), (190, 0.04, 0.7), (350, 0.02, 0.35), (620, 0.01, 0.12)])
    sub = tone(0.2, 77.8, glide=4.0, glide_tau=0.015) * env(0.2, 0.003, 0.05) * 0.2
    S["stop"] = lp(at(d, (0, slide), (0.08, thunk + sub)), 1500)
    # open: a hatch: a soft unlatch, then air let out under a low slide
    d = 0.40
    unlatch = modes(0.08, felt(0.0018), [(260, 0.02, 1.0), (600, 0.01, 0.4)])
    air = lp_curve(bpn(noise(d, 24), 180, 1600), smooth_curve([(0, 400), (0.35, 1200), (1, 300)])) * swell(d, 0.14, fall_tau=0.09)
    rum = bpn(noise(d, 25), 90, 220) * swell(d, 0.12, fall_tau=0.1) * 1.2
    S["open"] = at(d, (0, unlatch * 0.2)) + air * 0.6 + rum * 0.5
    # close: air drawn in, then the hatch seals with a soft thud
    d = 0.34
    air = lp_curve(bpn(noise(d, 26), 180, 1500), smooth_curve([(0, 300), (0.6, 900), (1, 300)])) * swell(d, 0.17, rise_pow=1.2, fall_tau=0.04)
    seal = modes(0.15, felt(0.0027), [(120, 0.04, 1.0), (280, 0.025, 0.55), (520, 0.012, 0.2)])
    S["close"] = at(d, (0, air * 0.8), (0.17, seal * 0.6))
    return S


# ---- set C: pressure ----

def breath(dur, seed, lo=250, hi=1100):
    y = lp(bp(noise(dur, seed), lo, hi), hi * 1.1)
    return y * 0.35 / np.sqrt(np.mean(y ** 2))


def c_set():
    S = {}
    # hover: a small breath of air
    d = 0.08
    S["hover"] = breath(d, 31, 350, 1100) * swell(d, 0.014, fall_tau=0.018)
    # turn: a low "whum": a soft pulse leaning up, with air through it
    d = 0.13
    pulse = tone_path(d, 130.8, 174.6, 0.7, ((1, 1.0), (2, 0.5), (3, 0.15))) * swell(d, 0.03, fall_tau=0.03)
    S["turn"] = pulse + breath(d, 32, 250, 900) * swell(d, 0.035, fall_tau=0.03) * 0.6
    # select: a soft round pulse, a little breath on it
    d = 0.11
    pulse = tone(d, 174.6, ((1, 1.0), (2, 0.45), (3, 0.12))) * swell(d, 0.008, fall_tau=0.026)
    S["select"] = pulse + breath(d, 33, 400, 1200) * swell(d, 0.01, fall_tau=0.02) * 0.4
    # on: the pulse swells upward; off: it sinks, darker
    d = 0.13
    pulse = tone_path(d, 196.0, 261.6, 0.6, ((1, 1.0), (2, 0.45), (3, 0.12))) * swell(d, 0.012, fall_tau=0.032)
    S["on"] = pulse + breath(d, 34, 400, 1300) * swell(d, 0.02, fall_tau=0.025) * 0.4
    pulse = tone_path(d, 220.0, 164.8, 0.6, ((1, 1.0), (2, 0.35))) * swell(d, 0.012, fall_tau=0.032)
    S["off"] = lp(pulse + breath(d, 35, 250, 800) * swell(d, 0.02, fall_tau=0.025) * 0.35, 900)
    # confirm: a fuller pulse that blooms, a fifth inside it
    d = 0.19
    e = swell(d, 0.022, fall_tau=0.05)
    pulse = (tone(d, 196.0, ((1, 1.0), (2, 0.4), (3, 0.1))) + 0.55 * tone(d, 293.7, ((1, 1.0), (2, 0.2)))) * e
    S["confirm"] = pulse + breath(d, 36, 350, 1300) * swell(d, 0.03, fall_tau=0.04) * 0.4
    # load: a deep pressure swell, the low end rising into it, the air opening and closing
    d = 0.40
    sub = tone_path(d, 82.4, 110.0, 0.5, ((1, 0.6), (2, 0.7), (3, 0.35), (4, 0.15))) * swell(d, 0.07, fall_tau=0.11)
    body = tone(d, 220.0, ((1, 1.0), (2, 0.3))) * swell(d, 0.08, fall_tau=0.09) * 0.45
    air = lp_curve(bpn(noise(d, 37), 150, 1800), smooth_curve([(0, 300), (0.22, 1300), (1, 250)])) * swell(d, 0.08, fall_tau=0.1)
    S["load"] = sub + body + air * 0.5
    # deny: a short, low breathy "hm" that drops
    d = 0.14
    hm = tone_path(d, 185.0, 146.8, 0.6, ((1, 1.0), (2, 0.4), (3, 0.12))) * swell(d, 0.014, fall_tau=0.04)
    S["deny"] = lp(hm + breath(d, 38, 200, 600) * swell(d, 0.02, fall_tau=0.035) * 0.5, 650)
    # warn: two slow low throbs
    d = 0.24
    one = tone(0.12, 164.8, ((1, 1.0), (2, 0.5), (3, 0.15))) * swell(0.12, 0.025, fall_tau=0.03)
    air = breath(0.12, 39, 200, 700) * swell(0.12, 0.03, fall_tau=0.03) * 0.4
    S["warn"] = lp(at(d, (0, one + air), (0.105, (one + air) * 0.8)), 1000)
    # stop: the pressure falling away
    d = 0.28
    fall = tone_path(d, 164.8, 82.4, 0.9, ((1, 1.0), (2, 0.4), (3, 0.12))) * swell(d, 0.02, fall_tau=0.09)
    air = lp_moving(breath(d, 40, 200, 1200), 1200, 250) * swell(d, 0.02, fall_tau=0.08) * 0.5
    S["stop"] = fall + air
    # open: air drawn up and a low pad swelling under it
    d = 0.40
    air = lp_curve(bpn(noise(d, 41), 150, 2000), smooth_curve([(0, 200), (0.4, 950), (1, 300)])) * swell(d, 0.16, fall_tau=0.09)
    pad = (tone(d, 98.0, ((1, 1.0), (2, 0.55), (3, 0.2))) + 0.5 * tone(d, 146.8, ((1, 1.0), (2, 0.3)))) * swell(d, 0.17, fall_tau=0.1)
    S["open"] = air * 0.55 + pad * 0.55
    # close: an exhale, the pad sinking
    d = 0.34
    air = lp_curve(bpn(noise(d, 42), 150, 2000), smooth_curve([(0, 950), (1, 200)])) * swell(d, 0.05, fall_tau=0.08)
    pad = (tone_path(d, 146.8, 98.0, 0.8, ((1, 1.0), (2, 0.4))) + 0.5 * tone_path(d, 220.0, 146.8, 0.8)) * swell(d, 0.05, fall_tau=0.085)
    S["close"] = air * 0.55 + pad * 0.55
    return S


SETS = {
    "a": ("Tonal", "soft, damped tones in a low register with an airy bed", a_set),
    "b": ("Latch", "a padded switch panel: body resonances struck through felt, detents and seated latches", b_set),
    "c": ("Pressure", "breath and low pressure: filtered air over soft sub pulses, nothing struck", c_set),
}

# a typical stretch at the wheel: (time s, sound)
SEQUENCE = [(0.00, "open"), (0.62, "hover"), (0.88, "hover"), (1.16, "hover"), (1.55, "turn"), (2.05, "hover"),
            (2.45, "on"), (2.95, "select"), (3.45, "load"),
            (4.55, "open"), (5.05, "deny"), (5.55, "hover"), (5.95, "off"), (6.55, "close")]


def build(key):
    sounds = SETS[key][2]()
    return {n: finish(sounds[n], n) for n in NAMES}


def sequence(sounds):
    end = SEQUENCE[-1][0] + 0.6
    return at(end, *[(t, sounds[n]) for t, n in SEQUENCE])


def check(key, sounds):
    bad = []
    for n in NAMES:
        m = measure(sounds[n])
        lim = MAX_LEN.get(n, 0.15)
        flags = []
        if m["len"] > lim + 1e-9:
            flags.append(f"long>{lim}")
        if m["hi2k"] > MAX_HI:
            flags.append("bright")
        if m["peak"] > PEAK_MAX + 0.01:
            flags.append("hot")
        if m["dc"] > 1e-6:
            flags.append("dc")
        if max(m["ends"]) > 1e-3:
            flags.append("ends")
        if m["rise_ms"] < 2.0:
            flags.append("sharp")
        print(f"  {key}/{n:8s} {m['len']*1000:4.0f} ms  peak {m['peak']:6.1f}  loud50 {m['loud50']:6.1f} dBA  centroid {m['centroid']:5.0f} Hz"
              f"  >2k {m['hi2k']*100:4.1f}%  >4k {m['hi4k']*100:5.2f}%  peak at {m['rise_ms']:5.1f} ms  {' '.join(flags)}")
        if flags:
            bad.append(f"{key}/{n}: {' '.join(flags)}")
    return bad


def write_ogg(x, path):
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        wavfile.write(f.name, SR, (np.clip(x, -1, 1) * 32767).round().astype(np.int16))
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f.name, "-c:a", "libvorbis", "-q:a", "6", "-ac", "1",
                        "-ar", str(SR), "-fflags", "+bitexact", "-flags:a", "+bitexact", "-map_metadata", "-1", str(path)],
                       check=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    bad = []
    built = {}
    for key in SETS:
        built[key] = build(key)
        bad += check(key, built[key])
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    # built whole in a scratch folder, then moved in (a half-written file never lands in the tree)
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
    for key in built:
        for p in sorted((args.out / "sets" / key).glob("*.ogg")):
            print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
