#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 18 (2026-12-07): the laser pick, five different ways to the beacon's gesture.

Kyle's brief this round: "i want you do deploy an agent thatll explore 5 different approaches, see what it can do i
want it to know that it should sound like the minecraft one currently but should compliment the existing sounds already
used for the ui"; "the last best picking laser sound was relay, but dont use it as a checkpoint, just letting you know".
Standing: "i dont want any minecraft soudns in the ui. i want it to be sublte, but fitting"; "no i want you to make
synthetic audio just not using those synth notes". Rejected before: round 15 "too clean", round 16 "the riser and synth
soundns just sound cheap" (clean oscillator risers, pads, tape wobble and chorus on a synth voice), round 17 "sloppy"
(its P1 Relay the best pick so far), and fussy extras on the blades ("sloppy").

"The minecraft one" is WheelChoices.beacon(): the game's beacon activate through SimpleSoundInstance.forUI(event, 1.6f,
0.5f). forUI's arguments are (sound, PITCH, VOLUME) (checked in the 26.3 client: it hands the third to the constructor's
volume and the second to its pitch), so the game plays it at pitch 1.6 and volume 0.5, not pitch 0.5: 1.85 s long.
(At pitch 0.5 it would be 5.9 s.) Analysed locally as the game plays it, never copied, resampled, layered or put on the
page; only these numbers come from it:
  - a dive: a voice falling ~490 -> ~108 Hz in ~0.15 s, the level -4 dB of the peak at the start, dipping to -14 at 0.16 s
  - a climb: a low voice rising faster and faster, 111 Hz at 0.2 s, 128 at 0.5, 152 at 0.7, 187 at 0.85, 246 at 1.0,
    281 at 1.1, then rushing up (~800 Hz by 1.28 s) and thinning away; it carries most of the energy
  - over it a held, near-still chord ~363 / 720 / 950 / 1090 Hz drifting up ~3% (375 / 750 / 984 / 1136 at the end),
    10-20 dB under the climb, left ringing alone after it (-20 dB at 1.28 s, -40 at 1.6 s)
  - the loudest 0.6-1.0 s; 74% of the energy 80-320 Hz, 20% 640-1280, nothing over 2.5 kHz (centroid ~370 Hz); its
    level moves ~1 dB from moment to moment (5 ms frames against a 60 ms smoothing); -30.9 dBA (loudest 50 ms)
So the gesture: a soft drop at the start, a weighty swell whose pitch climbs, accelerating, peaking at 0.6-1.0 s, an
arrival at ~1.1-1.25 s where the climb rushes up and is gone, and a short quiet ring to ~1.6 s.

Five approaches to that gesture, each a different method, all from scratch (our own contour formula fitted to those
numbers, our own chord), at the beacon's level, dark like the C Padded set (nothing bright on a front, little over 2 kHz):
  S1  spool     physical model of a machine: a heavy rotor engaged (the idle motor dragged down as the clutch bites: the
                dive), spinning up; its blade passes, uneven blade to blade, ring a steel housing whose modes are the held
                chord; at speed the drive lets go and the housing rings out. A soft padded clunk as it engages.
  S2  breath    resynthesis from noise bands: every line of the gesture (the dive, the climb and its overtones, the chord)
                drawn as a narrow band of noise, not a tone, each band's level moving chaotically (~1 dB): the gesture
                made of air, nothing struck
  S3  purr      granular from the set's own material: hundreds of tiny C Padded objects (its button and housing, the
                same Faust models and materials as the set) a second, their rate following the climb, so they fuse into
                a soft purr that rises; it lands on a padded seat built like the set's own sounds
  S4  wire      a digital waveguide: a stiff steel wire in the housing, bowed (stick-slip friction at the bow, as STK's
                Bowed, with allpass dispersion for the steel's stiffness) as it is tensioned, so it sings up; the bow
                hair's roughness and a little rosin noise for grain; the housing it is anchored to rings the chord
  S5  seat      charge then seat, the C Padded family: a big felt-covered drum whose skin tightens as a soft pressure
                swells it (rising ~4 semitones, not an octave), the set's housing breathing with it, then one heavy
                padded seat (the set's housing, button and latch, a size up, with the drum's deep thump), ringing out
Self-check (printed by the script), against the gesture's numbers: median level error over 0-1.6 s 1.7-3.7 dB for
S1-S4 (4-7 for S5, which seats instead of climbing out), the climb's pitch within 0.1-0.9 semitones for S1-S4 (S5 rises
~4 semitones only, by design), 64-83% of the energy 80-320 Hz (S5 86%, with 5% under 80), nothing measurable over
2.6 kHz, level wobble 1.3-1.9 dB (S5 ~3: a noise-driven drum), loudest 400 ms -32.4 to -34.1 dBA (the beacon -33.2).
Round 18's first tries that failed it: S3 with 7% grain scatter and twelve grain takes smeared into noise with no
pitch; S1 and S4 as full harmonic stacks looked (and would sound) like a saw-wave riser, so their rising voices are
now low-passed to two or three partials and the chord carries the shimmer, as in the beacon; S4 driven by noise lost
its fundamental at random, so it is bowed properly; S2's bands faded in and out by 10 dB until steadied.

Each: the main take (_main), two more (_b, _c: reseeded, modes +-2%, pitch +-1%, level +-0.5 dB, the climb's timing
+-2%: as the game would pick at random), and the main take in context (_ctx: the wheel opening as it plays today: C
Padded's open, six K1 blade clicks from the real files at the real stagger, 0.04 + 0.026 j s plus the HALF placement's
0.062 s, tuned to a random harmony as UiSounds.harmony does, centred (mono, no left/right: UiSounds.PAN 0 since
075c7946), then a C Padded hover, then the
pick). Stereo 48 kHz .ogg; the pick's loudest 50 ms at -30.9 dBA, the beacon's in the wheel today, the context files
at their own levels.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render18.py          # into review18/
    ... ui_render18.py --check            # measure only
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import butter, lfilter, sosfilt

import ui_render as r2
import ui_render5 as r5
import ui_render8 as r8
import ui_render9 as r9
from ui_render import SR, eq, loud50, noise, peak1
from ui_render4 import CLAMPED_PLATE
from ui_render10 import level2, plate2, trim2

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review18"
UI = r2.REPO / "common/src/main/resources/assets/orbitallaser/sounds/ui"
C = r5.PALETTES["c"]
LEVEL = -30.9
L = 1.75                                  # every pick rendered this long before its room and trim
MEMBRANE = [1.0, 1.594, 2.136, 2.296, 2.653, 2.918, 3.156, 3.501]

# the target gesture (as the game plays the beacon today), for the self-check: (time s, dB under the loudest 20 ms)
ENV_REF = [(0.0, -4), (0.04, -5), (0.08, -9), (0.12, -12), (0.16, -14), (0.2, -13), (0.24, -11), (0.28, -10), (0.32, -9),
           (0.36, -7), (0.4, -6), (0.48, -5), (0.52, -4), (0.56, -3), (0.6, -2), (0.68, -1), (0.8, 0), (0.88, -2),
           (0.96, -1), (1.0, -2), (1.04, -3), (1.08, -5), (1.12, -8), (1.2, -11), (1.24, -15), (1.28, -20), (1.36, -21),
           (1.4, -24), (1.44, -31), (1.52, -34), (1.6, -41)]
CLIMB_REF = [(0.2, 111), (0.35, 117), (0.5, 128), (0.6, 140), (0.7, 152), (0.8, 175), (0.85, 187), (0.9, 205),
             (0.95, 222), (1.0, 246), (1.05, 275), (1.1, 281)]


# ---------------------------------------------------------------- shared shapes (ours, fitted to the gesture's numbers)

def curve_db(t, pts):
    """A smooth curve through (time, dB) points, as a gain (raised-cosine between points)."""
    out = r9.curve_at(t, pts)
    return 10 ** (out / 20)


def contour(t, s=1.0, f0=108.0, dive=470.0):
    """The rate/pitch line: a dive from `dive` to f0 (tau 50 ms), then a climb 108 -> ~280 Hz by 1.1 s, accelerating
    (exp(0.96 u^1.8)), then a rush up (~2.8x in 0.18 s) as it leaves. s stretches its timing (the takes: +-2%)."""
    t = np.asarray(t) / s
    u = np.clip((t - 0.15) / 0.95, 0, 1)
    w = np.clip((t - 1.1) / 0.18, 0, 1.4)
    return f0 * np.exp(0.96 * u ** 1.8 + 1.05 * w ** 1.5) + (dive - f0) * np.exp(-t / 0.05)


def swell(t, s=1.0):
    """Our level line for the climb (dB under its loudest): soft from the dive's dip, up to the loudest at 0.7-0.95 s,
    falling away from 1.05 s as the climb leaves (-20 dB by 1.27 s)."""
    t = np.asarray(t) / s
    return curve_db(t, [(0.0, -16), (0.12, -13), (0.22, -11), (0.4, -6.5), (0.55, -3.5), (0.72, -1), (0.85, 0), (0.95, -0.5),
                        (1.04, -2.5), (1.12, -7), (1.2, -12), (1.27, -20), (1.36, -32), (1.45, -60)])


def dive_env(t, s=1.0):
    t = np.asarray(t) / s
    return curve_db(t, [(0.0, -60), (0.006, 0), (0.05, -3), (0.1, -8), (0.16, -16), (0.24, -60)])


def lfnoise(n, hz, seed):
    """A smooth random line (unit RMS), its movement under ~hz."""
    x = np.random.default_rng(seed).standard_normal(n + 4000)
    sos = butter(2, hz / (SR / 2), output="sos")
    y = sosfilt(sos, x)[4000:]
    return y / (np.std(y) + 1e-12)


def chord(f=368.0):
    """Our held chord: a root, its octave, the fourth and the fifth above that ({0, 5, 7}: one of the blades' sets)."""
    return [f, 2 * f, 8 / 3 * f, 3 * f]


def res_bank(x, modes):
    """Two-pole resonators in parallel (numpy; the same filter as Faust's pm.modeFilter up to its gain): (f, t60, gain)."""
    y = np.zeros(len(x))
    for f, t60, g in modes:
        if f >= SR / 2 - 2000:
            continue
        r = np.exp(-6.91 / (t60 * SR))
        w = 2 * np.pi * f / SR
        y += lfilter([g * (1 - r * r) * np.sin(w)], [1, -2 * r * np.cos(w), r * r], x)
    return y


def res_moving(x, f_of_t, t60, gain=1.0, block=128):
    """One resonator whose frequency follows f_of_t (an array a sample), its coefficients updated every `block`."""
    y = np.zeros(len(x))
    zi = np.zeros(2)
    r = np.exp(-6.91 / (t60 * SR))
    for i in range(0, len(x), block):
        f = float(f_of_t[min(i + block // 2, len(x) - 1)])
        w = 2 * np.pi * f / SR
        b = [gain * (1 - r * r) * np.sin(w)]
        a = [1, -2 * r * np.cos(w), r * r]
        y[i:i + block], zi = lfilter(b, a, x[i:i + block], zi=zi)
    return y


def lp_moving(x, fc_of_t, block=128):
    """A 2-pole lowpass whose cutoff follows fc_of_t (an array a sample), its coefficients updated every `block`."""
    y = np.zeros(len(x))
    zi = np.zeros(2)
    for i in range(0, len(x), block):
        fc = float(np.clip(fc_of_t[min(i + block // 2, len(x) - 1)], 20, SR / 2 - 1000))
        b, a = butter(2, fc / (SR / 2))
        y[i:i + block], zi = lfilter(b, a, x[i:i + block], zi=zi)
    return y


def pulses(rate, n, width_ms, gains, seed, jitter=0.0):
    """An impulse at every turn of the phase sum(rate)/SR (a blade pass, a grain), Hann pulses width_ms wide; pulse k
    gets gains[k % len(gains)] x (1 +- 3%); its time moved by up to `jitter` of a period. Returns (signal, times)."""
    rng = np.random.default_rng(seed)
    ph = np.cumsum(rate) / SR
    idx = np.nonzero(np.diff(np.floor(ph)) > 0)[0]
    k = max(int(width_ms / 1000 * SR), 3)
    p = np.hanning(k)
    x = np.zeros(n + k)
    for j, i in enumerate(idx):
        i2 = int(i + rng.uniform(-jitter, jitter) * SR / rate[i])
        if 0 <= i2 < n:
            x[i2:i2 + k] += p * gains[j % len(gains)] * (1 + rng.uniform(-0.03, 0.03))
    return x[:n], idx


def mallet(seed, dur=0.03, lp=160.0):
    """A broad soft mallet's contact (no click): low-passed noise under a Hann pulse dur long."""
    m = int(dur * SR)
    x = eq(noise(dur + 0.02, seed)[:m + 960], ("lp", lp), ("lp", lp))[:m]
    return x * np.hanning(m)


def struck(exc, modes, length):
    """A resonator bank struck by `exc`, rendered `length` s (the excitation padded, so the modes ring out)."""
    y = np.zeros(int(length * SR))
    y[:len(exc)] = exc[:len(y)]
    return res_bank(y, modes)


def at(n, t, x, g_db=0.0):
    y = np.zeros(n)
    i = int(round(t * SR))
    k = min(len(x), n - i)
    if k > 0:
        y[i:i + k] = x[:k] * r2.db(g_db)
    return y


# ---------------------------------------------------------------- S1 spool: a rotor spun up in a steel housing

def s1(v, rng, s):
    n = int(L * SR)
    t = np.arange(n) / SR
    j = lambda: 1 + rng.uniform(-0.02, 0.02)  # noqa: E731
    f = contour(t, s) * j()
    blades = [1.0, 0.93, 0.97, 0.9, 1.0, 0.95]                    # six blades, unevenly balanced (the shaft's roughness)
    drive = swell(t, s) * (0.92 + 0.08 * lfnoise(n, 25, 18100 + v))
    pt, _ = pulses(f, n, 1.1, blades, 18110 + v)
    dv, _ = pulses(f, n, 1.1, blades, 18120 + v)
    ex = pt * drive + dv * dive_env(t, s) * 0.6
    whirr = eq(lp_moving(lp_moving(ex, 1.7 * f), 1.7 * f), ("lp", 900), ("hp", 70))   # the rotor, through the casing
    ch = chord(368 * j())
    housing = [(ch[0], 0.9, 1.0), (ch[1], 0.7, 0.75), (ch[2], 0.6, 0.55), (ch[3], 0.5, 0.5),
               (124 * j(), 0.22, 0.6), (183 * j(), 0.2, 0.5), (252 * j(), 0.18, 0.4)]
    housing += [(f0 * j(), 0.08, g) for f0, g in ((1420, 0.25), (1780, 0.15), (2230, 0.08))]
    ring = res_bank(eq(ex, ("lp", 2400)), housing)
    rumble = eq(noise(L, 18130 + v)[:n], ("lp", 220), ("hp", 50)) * (1 + 0.5 * np.sin(np.cumsum(2 * np.pi * f / 6) / SR))
    rumble *= swell(t, s)
    clunk = peak1(r5.housing(18140 + v, C.housing, f0=150 * j(), hard=1600, length=0.3, t60=0.09))
    x = peak1(whirr) * 1.0 + peak1(ring) * r2.db(-4) + peak1(rumble) * r2.db(-20) + at(n, 0.0, clunk, -7)
    return x


# ---------------------------------------------------------------- S2 breath: the gesture as narrow bands of noise

def band(f_of_t, bw, n, seed, steady=0.0):
    """A narrow band of noise centred on f_of_t, bw Hz wide: complex noise low-passed to bw/2, turned up to f(t).
    steady (0-1) evens out its level (a narrow band of noise fades in and out deeply at random): its magnitude divided
    by itself smoothed over ~40 ms to that power, so it breathes without dropping out."""
    rng = np.random.default_rng(seed)
    z = rng.standard_normal(n + 2000) + 1j * rng.standard_normal(n + 2000)
    sos = butter(2, max(bw / 2, 1.0) / (SR / 2), output="sos")
    z = (sosfilt(sos, z.real) + 1j * sosfilt(sos, z.imag))[2000:]
    if steady:
        mag = sosfilt(butter(1, 25 / (SR / 2), output="sos"), np.abs(z))
        z = z / (mag / mag.mean() + 0.05) ** steady
    ph = 2 * np.pi * np.cumsum(f_of_t) / SR
    y = (z * np.exp(1j * ph)).real
    return y / (np.std(y) + 1e-12)


def s2(v, rng, s):
    n = int(L * SR)
    t = np.arange(n) / SR
    j = lambda: 1 + rng.uniform(-0.02, 0.02)  # noqa: E731
    f = contour(t, s) * j()
    sw = swell(t, s)
    lines = []
    seed = 18200 + 31 * v

    def chaos(k):
        return 10 ** (1.1 * lfnoise(n, rng.uniform(9, 28), seed + 500 + k) / 20)

    # the climb and its overtones (the dive is its start: one line)
    climb_env = np.maximum(sw, dive_env(t, s) * 0.8)
    for k, (h, bw, g) in enumerate(((1, 14, 0), (2, 20, -7), (3, 28, -15), (4, 36, -22))):
        cap = np.clip((2000 - f * h) / 800, 0, 1) ** 2         # an overtone fades out as it climbs past ~1.2-2 kHz
        lines.append(band(f * h, bw, n, seed + k, steady=0.85) * climb_env * cap * chaos(k) * r2.db(g))
    # the held chord: very narrow, swelling with the climb and ringing on after it
    held = curve_db(t / s, [(0.0, -40), (0.1, -22), (0.5, -15), (0.85, -12), (1.1, -11), (1.25, -13), (1.4, -22),
                            (1.6, -38), (1.72, -70)])
    drift = 1 + 0.03 * np.clip(t / (1.6 * s), 0, 1)
    for k, (fc, g) in enumerate(zip(chord(366 * j()), (0, -4, -8, -9))):
        lines.append(band(fc * drift, 5.0, n, seed + 20 + k, steady=0.6) * held * chaos(20 + k) * r2.db(g))
    # a breath under it: a broad low band following the climb, softer
    lines.append(band(f * 0.995, 70, n, seed + 40, steady=0.5) * sw * r2.db(-14))
    puff = mallet(seed + 41, 0.05, 220)
    x = sum(lines) + at(n, 0.0, peak1(puff), -12)
    return eq(x, ("hp", 60))


# ---------------------------------------------------------------- S3 purr: the set's tiny objects, fused into a rising purr

_POOL = {}


def grain_pool(seed0, k=3):
    """k tiny C Padded objects (the set's button over its housing, its materials: r5's Faust models), 30 ms each, one
    take a grain with its f0 moved up to +-3% (so the stream keeps a pitch, each grain a little different)."""
    if seed0 not in _POOL:
        rng = np.random.default_rng(seed0)
        pool = []
        for i in range(k):
            b = r5.button(seed0, C.button, f0=500 * rng.uniform(0.97, 1.03), hard=1500, length=0.03)
            h = r5.housing(seed0 + 1, C.housing, f0=150 * rng.uniform(0.97, 1.03), hard=1300, length=0.03, t60=0.035)
            g = peak1(b[:int(0.03 * SR)] * 0.6 + h[:int(0.03 * SR)])
            pool.append(g * np.hanning(int(0.06 * SR))[int(0.03 * SR):])
        _POOL[seed0] = pool
    return _POOL[seed0]


def s3(v, rng, s):
    n = int(L * SR)
    t = np.arange(n) / SR
    j = lambda: 1 + rng.uniform(-0.02, 0.02)  # noqa: E731
    f = contour(t, s) * j()
    pool = grain_pool(18300 + 7 * v)
    _, idx = pulses(f, n, 1.0, [1.0], 18310 + v)
    env = np.maximum(swell(t, s), dive_env(t, s) * 0.7)
    x = np.zeros(n + int(0.04 * SR))
    for i in idx:
        i2 = int(i + rng.uniform(-0.02, 0.02) * SR / f[i])           # granular scatter: 2% of a period
        if not 0 <= i2 < n or env[i] < 1e-3:
            continue
        g = pool[int(rng.integers(len(pool)))]
        x[i2:i2 + len(g)] += g * env[i] * r2.db(rng.uniform(-1.0, 1.0))
    x = eq(lp_moving(x[:n], 4.0 * f), ("lp", 1600), ("hp", 60))
    # the seat it lands on, built like the set's sounds (its housing, button and latch, a size up)
    seat_t = 1.1 * s
    hs = peak1(r5.housing(18320 + v, C.housing, f0=118 * j(), hard=1500, length=0.5, t60=0.16))
    bt = peak1(r5.button(18321 + v, C.button, f0=430 * j(), hard=2200, length=0.18))
    lt = peak1(r5.latch(18322 + v, C.latch, f0=900 * j(), hard=2400, length=0.12))
    body = peak1(struck(mallet(18323 + v, 0.03, 150), [(m * 62 * j(), 0.5 * (1 / m) ** 0.9, g) for m, g in
                                                         zip(MEMBRANE, (1, 0.7, 0.5, 0.45, 0.35, 0.3, 0.22, 0.18))], 0.7))
    seat = at(n, seat_t, hs, -4) + at(n, seat_t + 0.002, bt, -9) + at(n, seat_t + 0.003, lt, -17) + at(n, seat_t, body, -5)
    return peak1(x) + seat * 0.9


# ---------------------------------------------------------------- S4 wire: a bowed steel wire tensioned, in a housing

def bowed(f_of_t, bow_v, beta=0.127, pressure=0.6, disp=-0.35, stages=2, seed=0):
    """A bowed string as a digital waveguide (two delay lines either side of the bow, as STK's Bowed): the bow's
    stick-slip friction (STK's bow table) sets the wire going in Helmholtz motion, so its harmonics keep a steady
    balance; the bridge side has a one-pole loss filter and `stages` allpasses for a stiff steel wire's dispersion
    (their low-frequency delay taken out, so it stays in tune). bow_v: the bow's speed, a sample. Returns the bridge."""
    rng = np.random.default_rng(seed)
    n = len(bow_v)
    N = 4096
    neck = np.zeros(N)
    bridge = np.zeros(N)
    y = np.zeros(n)
    w = 0
    apx = [0.0] * stages
    apy = [0.0] * stages
    lp = 0.0
    pole = 0.75 - 0.2 * 22050.0 / SR
    slope = 5.0 - 4.0 * pressure
    comp = 1.0 + stages * (1 - disp) / (1 + disp) + pole / (1 - pole)
    grain = rng.standard_normal(n) * 0.0015                # the bow hair's own roughness
    nb = nn = 0.0

    def read(buf, d):
        rp = w - d
        i0 = int(rp // 1)
        fr = rp - i0
        s0 = buf[i0 % N]
        return s0 + (buf[(i0 + 1) % N] - s0) * fr

    for i in range(n):
        base = max(SR / f_of_t[i] - comp, 4.0)
        nb = read(bridge, base * beta)
        nn = read(neck, base * (1 - beta))
        lp = 0.95 * (1 - pole) * nb + pole * lp            # the bridge's loss
        v = -lp
        for k in range(stages):                            # stiffness
            o = disp * v + apx[k] - disp * apy[k]
            apx[k], apy[k] = v, o
            v = o
        bridge_ref = v
        nut_ref = -nn
        dv = bow_v[i] + grain[i] - (bridge_ref + nut_ref)
        tbl = min((abs(dv * slope) + 0.75) ** -4, 1.0)
        new_v = dv * tbl
        neck[w % N] = bridge_ref + new_v
        bridge[w % N] = nut_ref + new_v
        y[i] = nb
        w += 1
    return y


def s4(v, rng, s):
    n = int(L * SR)
    t = np.arange(n) / SR
    j = lambda: 1 + rng.uniform(-0.02, 0.02)  # noqa: E731
    f = contour(t, s, dive=330.0) * j()                        # a shorter dive: the wire drops as the bow takes it
    f = np.minimum(f, 900.0)
    bow_env = np.maximum(swell(t, s), dive_env(t, s) * 0.9) * (1 + 0.12 * lfnoise(n, 20, 18400 + v))
    wire = bowed(f, 0.2 * bow_env, seed=18410 + v)
    wire = eq(lp_moving(lp_moving(wire, 3.0 * f), 3.0 * f), ("hp", 70), ("lp", 1400))
    fade_out = curve_db(t / s, [(0.0, 0), (1.12, 0), (1.3, -14), (1.45, -50)])
    wire *= fade_out
    ch = chord(368 * j())
    housing = [(ch[0], 0.5, 1.0), (ch[1], 0.42, 0.7), (ch[2], 0.34, 0.55), (ch[3], 0.3, 0.45)]
    ring = res_bank(wire, housing)
    rosin = eq(noise(L, 18440 + v)[:n], ("hp", 300), ("lp", 1100)) * bow_env * fade_out
    thump = struck(mallet(18430 + v, 0.03, 150), [(m * 58 * j(), 0.45 * (1 / m) ** 0.9, g) for m, g in
                                                    zip(MEMBRANE, (1, 0.7, 0.5, 0.45, 0.35, 0.3, 0.22, 0.18))], L)
    return peak1(wire) + peak1(ring) * r2.db(-3) + peak1(thump) * r2.db(-9) + peak1(rosin) * r2.db(-30)


# ---------------------------------------------------------------- S5 seat: a felt drum tightening, then a padded seat

def s5(v, rng, s):
    n = int(L * SR)
    t = np.arange(n) / SR
    j = lambda: 1 + rng.uniform(-0.02, 0.02)  # noqa: E731
    seat_t = 1.02 * s
    # the drum: its skin tightening as the pressure swells it, 56 -> 70 Hz (about 4 semitones), held once it seats
    f0 = 92 * j() * (1 + 0.25 * np.clip(t / seat_t, 0, 1) ** 1.6)
    press = curve_db(t / s, [(0.0, -30), (0.1, -18), (0.4, -9), (0.75, -3), (0.98, 0), (1.03, -30), (1.1, -80)])
    press = press * (1 + 0.3 * np.tanh(lfnoise(n, 14, 18500 + v) / 1.5))
    air = eq(noise(L, 18510 + v)[:n], ("lp", 260), ("lp", 400), ("hp", 30)) * press
    drum = sum(res_moving(air, f0 * m, 0.55 * (1 / m) ** 0.8, g) for m, g in
               zip(MEMBRANE, (1, 0.8, 0.6, 0.5, 0.4, 0.33, 0.25, 0.2)))
    # the set's housing breathing with it (a big padded panel driven by the same pressure, its modes fixed)
    panel = res_bank(eq(noise(L, 18520 + v)[:n], ("lp", 900)) * press,
                     [(150 * j() * r, 0.12 * (1 / r) ** 0.8, g) for r, g in zip(CLAMPED_PLATE, (1, 0.8, 0.55, 0.45, 0.3, 0.2))])
    # the seat: the set's housing, button and latch a size up, the drum struck by a soft mallet under them
    hs = peak1(r5.housing(18530 + v, C.housing, f0=128 * j(), hard=1500, length=0.6, t60=0.18))
    bt = peak1(r5.button(18531 + v, C.button, f0=450 * j(), hard=2300, length=0.2))
    lt = peak1(r5.latch(18532 + v, C.latch, f0=920 * j(), hard=2400, length=0.14))
    hit = peak1(struck(mallet(18533 + v, 0.03, 140), [(m * 115 * j(), 0.5 * (1 / m) ** 0.9, g) for m, g in
                                                        zip(MEMBRANE, (1, 0.7, 0.5, 0.45, 0.35, 0.3, 0.22, 0.18))], 0.7))
    ch = chord(368 * j())
    ring = peak1(struck(mallet(18534 + v, 0.02, 1400), [(ch[0], 0.45, 1.0), (ch[1], 0.35, 0.6), (ch[2], 0.3, 0.4),
                                                          (ch[3], 0.26, 0.35)], 0.7))
    open_hit = peak1(struck(mallet(18535 + v, 0.03, 150), [(m * 92 * j(), 0.35 * (1 / m) ** 0.9, g) for m, g in
                                                             zip(MEMBRANE, (1, 0.7, 0.5, 0.45, 0.35, 0.3, 0.22, 0.18))], 0.7))
    x = (peak1(drum) * r2.db(0) + peak1(panel) * r2.db(-10) + at(n, 0.0, open_hit, -8)
         + at(n, seat_t, hs, -3) + at(n, seat_t + 0.002, bt, -11) + at(n, seat_t + 0.003, lt, -24) + at(n, seat_t, hit, -4)
         + at(n, seat_t + 0.004, ring, -14))
    return x


# ---------------------------------------------------------------- takes, bus, context

KINDS = {"s1": s1, "s2": s2, "s3": s3, "s4": s4, "s5": s5}


def take(kind, v):
    rng = np.random.default_rng(1800 + 10 * list(KINDS).index(kind) + v)
    s = 1.0 if v == 0 else 1 + rng.uniform(-0.02, 0.02)
    x = KINDS[kind](v, rng, s)
    x = eq(x, ("hp", 34), ("hs", 3000, -4), ("lp", 7000))
    st = plate2(np.vstack([x, x]), 0.12, decay=0.55, damp=0.75, bw=0.45, pre_ms=14, tail=0.5)
    st = trim2(st, -55, 90)
    st = level2(st, LEVEL)
    if v:                                                              # the variance rule: pitch +-1%, level +-0.5 dB
        p = 1 + rng.uniform(-0.01, 0.01)
        st = np.vstack([r9.shifted(st[0], p), r9.shifted(st[1], p)]) * r2.db(rng.uniform(-0.5, 0.5))
    return st


SETS = [[0, 2, 7], [0, 5, 7], [0, 4, 7, 14], [0, 4, 7, 11], [0, 3, 7, 10, 14], [0, 7, 14, 21], [0, 4, 7, 11, 14],
        [0, 4, 7, 9, 14], [0, 3, 7, 10], [0, 5, 10, 15]]


def harmony(n, rng):
    """UiSounds.harmony: a set on a random root, notes within -4..+5 semitones, shuffled until no three climb or fall."""
    st = SETS[rng.integers(len(SETS))]
    root = int(rng.integers(12))
    window = [x for x in range(-4, 6) if any((x - root - iv) % 12 == 0 for iv in st)]
    out = [window[rng.integers(len(window))] for _ in range(n)]

    def ok(v):
        return all(not (np.sign(v[i + 1] - v[i]) != 0 and np.sign(v[i + 1] - v[i]) == np.sign(v[i + 2] - v[i + 1]))
                   for i in range(len(v) - 2))
    for _ in range(200):
        if ok(out):
            break
        rng.shuffle(out)
    return out


def ui(name):
    x, sr = sf.read(UI / f"{name}.ogg")
    assert sr == SR
    return x.mean(axis=1) if x.ndim > 1 else x


PICK_AT = 1.55


def context(pick, seed):
    """The wheel opening as it plays today, then a hover, then the pick (stereo)."""
    rng = np.random.default_rng(seed)
    parts = [(0.0, ui(f"open_{rng.integers(4)}"), rng.uniform(-0.8, 0.8), 0.0)]
    tune = harmony(6, rng)
    for k in range(6):
        b = r9.shifted(ui(f"blade_{rng.integers(5)}"), 2 ** (tune[k] / 12))
        parts.append((0.04 + 0.026 * k + 0.062, b, rng.uniform(-1, 1), 0.0))   # centred (UiSounds.PAN = 0)
    parts.append((0.95, ui(f"hover_{rng.integers(6)}"), rng.uniform(-1, 1), 0.0))
    total = PICK_AT + pick.shape[1] / SR + 0.1
    out = r8.place2(total, parts)
    i = int(PICK_AT * SR)
    out[:, i:i + pick.shape[1]] += pick
    return out


def build():
    out = {}
    for kind in KINDS:
        takes = [take(kind, v) for v in range(3)]
        out[f"{kind}_main"], out[f"{kind}_b"], out[f"{kind}_c"] = takes
        out[f"{kind}_ctx"] = context(takes[0], 1870 + list(KINDS).index(kind))
    return out


# ---------------------------------------------------------------- the self-check (against the gesture's numbers and the set)

def env20(x):
    w = int(0.02 * SR)
    e = np.array([np.sqrt(np.mean(x[i:i + w] ** 2)) for i in range(0, len(x) - w, w)])
    return 20 * np.log10(e / e.max() + 1e-9)


def gesture_error(x):
    """Median |dB| between this sound's 20 ms level line and the gesture's (ENV_REF), over 0-1.6 s, where either is
    within 30 dB of its loudest."""
    e = env20(x)
    tt = np.arange(len(e)) * 0.02
    ref = r9.curve_at(tt, ENV_REF)
    k = (tt < 1.6) & ((e > -30) | (ref > -30))
    return float(np.median(np.abs(np.maximum(e[k], -40) - np.maximum(ref[k], -40))))


def climb_error(x):
    """Median semitones between the strongest peak 80-450 Hz and the climb's numbers (CLIMB_REF) at those times."""
    import librosa
    S = np.abs(librosa.stft(x.astype(np.float32), n_fft=8192, hop_length=480))
    fr = librosa.fft_frequencies(sr=SR, n_fft=8192)
    band = (fr > 80) & (fr < 450)
    errs = []
    for tt, fref in CLIMB_REF:
        i = int(tt * SR / 480)
        if i >= S.shape[1]:
            continue
        fp = fr[band][np.argmax(S[band, i])]
        errs.append(abs(12 * np.log2(fp / fref)))
    return float(np.median(errs))


def wobble(x):
    from scipy.ndimage import uniform_filter1d
    w = int(0.005 * SR)
    e = np.array([np.sqrt(np.mean(x[i:i + w] ** 2)) for i in range(0, len(x) - w, w)])
    d = 20 * np.log10(e + 1e-9)
    sm = uniform_filter1d(d, 12)
    m = d > d.max() - 25
    return float(np.std((d - sm)[m]))


def shares(x):
    E = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    tot = E.sum()
    return [100 * E[(f >= a) & (f < b)].sum() / tot for a, b in ((20, 80), (80, 320), (320, 640), (640, 1280), (1280, 2560),
                                                                  (2560, 24000))]


def loud400(x):
    """The loudest 400 ms, A-weighted (a long sound's loudness felt)."""
    y = r2.a_weight(x)
    w = int(0.4 * SR)
    c = np.concatenate([[0], np.cumsum(y ** 2)])
    return 10 * np.log10(((c[w:] - c[:-w]) / w).max() + 1e-20)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--only", default="")
    args = ap.parse_args()
    if args.only:
        for k in list(KINDS):
            if k not in args.only.split(","):
                del KINDS[k]
    sounds = build()
    bad = []
    print("  (the gesture as the game plays the beacon: 1.85 s, loud50 -30.9, loud400 ~-33, centroid ~370, 80-320 Hz 74%,"
          " 640-1280 20%, >2.5k 0%, wobble 1.05 dB)")
    for k, v in sounds.items():
        mono = v.mean(axis=0)
        m = r2.measure(mono)
        peak = 20 * np.log10(np.abs(v).max())
        sh = shares(mono)
        line = (f"  {k:8s} {v.shape[1] / SR:4.2f} s  peak {peak:5.1f}  loud50 {loud50(mono):6.1f}  loud400 {loud400(mono):6.1f}"
                f"  centroid {m['centroid']:4.0f}  bands <80 {sh[0]:4.1f} 80-320 {sh[1]:4.1f} 320-640 {sh[2]:4.1f}"
                f" 640-1k3 {sh[3]:4.1f} 1k3-2k6 {sh[4]:4.1f} >2k6 {sh[5]:4.2f}")
        flags = []
        if not k.endswith("_ctx"):
            ge, ce, wb = gesture_error(mono), climb_error(mono), wobble(mono)
            line += f"  gesture {ge:4.1f} dB  climb {ce:4.1f} st  wobble {wb:4.2f}  top rise {m['top_rise_ms']:4.1f} ms"
            if peak > -3:
                flags.append("hot")
            if sh[5] > 1.0:
                flags.append("bright")
            if m["top_rise_ms"] < 0.8:
                flags.append("snap")
        print(line + ("  " + " ".join(flags) if flags else ""))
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
        if dst.exists() and not args.only:
            shutil.rmtree(dst)
        dst.mkdir(parents=True, exist_ok=True)
        for p in tmp.glob("*.ogg"):
            shutil.copy(p, dst / p.name)
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
