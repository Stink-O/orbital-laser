#!/usr/bin/env python3
"""The Unloading's sounds (laser 24), made of real sound: the land (rock cracking, stone grinding and sliding, trees
going, a long low rumble) and the designed voice over it (the scan's beats, the switch-off on everything that goes, the
switch-on on everything that comes back, the finale's run-in) are both cut from the CC0 recordings in
tools/sound_sources/ (credited in NOTICE; README.md there says which seconds of each). What is synthesised is the boom
under the drop and the eighth (`BOOM_TRIM` says where else and how far down; none from the reload on), the catch's
soft low, the chime the scan opens with (`CHIME`) and its answer on the seat (`FULCRUM`: the same notes an octave
up, short). No oscillator plays anywhere else. No other laser's built sound or builder is used.

The designed voice (`VOICE`, "the designed voice" below) is one of three built on the same beats and cues: 1 struck
(real bodies struck, slowed and dark, the ring cut dead), 2 glitch (the land's own sound failing as an audio buffer
does: the one in the mod), 3 pressure (a deep thump and a puff of real air, no pitch). `--listen` builds all three side by
side.

The strike, as strike/ul_sounds.rs plays it (strike seconds; that file's schedule is the only one: `--listen` mixes
the cues its `ul_write_cues` writes). The clock is read from strike/unloading.rs and strike/ul_sounds.rs, never kept
here: a longer strike is a rebuild.

  scan        0: the charge at the target and the chime as the front leaves (`opening`, `CHIME`), then twelve beats
              from 0.74 s as the front runs out, each sooner after the last (a strict accelerando, every gap 0.88 of
              the one before), nearer and heavier, each its own gesture of the voice (`SCAN_GEST`), light and without lows
              until the last three (`HEAVY_FROM`), the twelfth on `UL_SCAN` exactly.
  drop        on `UL_SCAN`, with `drop_sub`: the world lets go. The switch-off at its largest (`off`), the land cracks
              and tears loose under it, a deep boom falls in pitch.
  horizon     3.3 to 10 s: the far land going, a low rumble rolling in.
  slab_*      a great square of far land going: `_near1-2` beside the player, `_mid1-2` and `_far1-2` the same heard
              through 300 and 900 blocks of air (dark, soft, rolling; late by the distance).
  land        from `UL_T0`: the chunks going that have no cue of their own, building as they close in; in it, subtly,
              the world's sound failing (`glitches`: dropouts, a stretch caught and repeated, small light glitches).
  tear1-5     a chunk beside the player: its switch-off (`off`: one of the voice's gestures, each time another, on a
              real break or the land's rumble), then the land's weight: rock breaking, the mass tearing loose, falling
              away. Five materials: rock, crumbling rock, a stone slab, earth, a tree.
  thud1-3     the same heard small and late: a chunk going 100 to 500 blocks off.
  sky1-3      a plate of the sky overhead swinging loose and falling past: a great thin sheet.
  ring1-4     the first seven of the eight round the last, each a step lower and louder (`ring_far` past 500 blocks).
  last        the eighth, with `last_sub` (`last_far` past 500 blocks): the heaviest, its tail ringing out in the void.
  hold        the last chunk in the void: almost nothing, a room with scale, two other worlds going out far off.
  reload      from `UL_RELOAD`: the turn, then the wave from the middle outward: the first plates up from right under
              (a sheet of air swelling, the fall's sound turned round) and seated hard overhead at `UL_BACK0`, a beat
              with nothing, then ring after ring on `back_at`, each a switch-on (`on`) and rock seating on rock, sooner
              and further off each time, the world's air coming back under it all.
  finale      at the reload's end (`UL_FIN`): the world seating itself: the wave's air swelling in and the land's
              breaks turned round in it (things arriving), sooner and nearer, gathered into the seating. No beats.
  seat        with `seat_sub`, on `UL_FIN_GO + UL_FIN_RUN`: the last hit, the twelfth beat with its ring let run at
              last (`seat_far` past 500 blocks, a little late).
  chime       on the seat, as the inward wave closes on the aimed block (`CHIME_LEAD` into its file): the scan's chime
              answered (`FULCRUM`: an octave over it, short and exact, its first instant caught three times closing on
              it), then the wall of light leaves.
  done        a moment after the seat, as the wall of light leaves: the end's own sound (`DONE`: the read-out, locked
              to the wall's front: its air racing out, pitch falling as it goes (`moving_air`), a tick for every chunk it passes
              until they are one rising zip, real weight as it leaves, the roll away after it; no note in it), at full
              from anywhere.
  pass        as the wall reaches the player (cued by the front's law for where they stand): its air going by (a real
              Doppler), then their own land slamming back on and its pillar drawn up into the sky, its air rising.
              Those three airs are one: the waterfall whole and the rock-sliding recording slowed, laid together and
              carried by the movement (`moving_air`).
  caught      from src/void.rs: the void catching a falling player.

Horizon decodes every file to mono, plays a sound that follows the player dead centre at 0.596 a side, caps a voice at
volume 1 and limits only above full scale: the levels are set on what that mixer puts out (`game`).

    python3 tools/sounds_unloading.py                 # builds in a scratch folder, checks every file, copies them in,
                                                      # writes the unloading.* events and subtitles
    python3 tools/sounds_unloading.py --only scan     # one (or several)
    python3 tools/sounds_unloading.py --scratch DIR   # build into DIR only, the tree left alone
    python3 tools/sounds_unloading.py --voice 3 --scratch DIR   # the set on another voice (never into the tree)
    python3 tools/sounds_unloading.py --no-build --listen DIR --cues 60=FILE [--cues 300=FILE ...] [--before DIR]
                                                      # the three voices side by side (opening, a near chunk, the
                                                      # eight, the finale), every sound with the voice in it alone, the
                                                      # strike mixed as the game does from each distance, LIST.txt and
                                                      # levels.txt (every file's figures, the mix by the second, beside
                                                      # the set in DIR as it was);
                                                      # FILE: a strike's cues (`ul_write_cues`, strike/ul_sounds.rs)
"""
import argparse
import hashlib
import json
import math
import re
import shutil
import subprocess
import tempfile
import wave
import zlib
from functools import lru_cache
from pathlib import Path

import numpy as np
from scipy.fft import irfft, next_fast_len, rfftfreq
from scipy.signal import butter, fftconvolve, find_peaks, sosfilt

SR = 44100
TH = "unloading"
ROOT = Path(__file__).resolve().parent.parent
SOUNDS = ROOT / "orbital-sounds" / "assets" / "orbital"
LANG = ROOT / "orbital-laser-mod" / "assets" / "orbital" / "lang" / "en_us.json"
SRC = ROOT / "tools" / "sound_sources"
PEAK_DB = -0.5
CENTRE = 0.596


def _consts(path, names):
    text = (ROOT / path).read_text()
    return [float(re.search(rf"const {n}: f32 = ([-0-9.]+);", text).group(1)) for n in names]


# The clock (strike/unloading.rs), the scan's start (the pass) and the cues' leads (strike/ul_sounds.rs).
UL_SCAN, UL_T0, UL_T1, UL_RELOAD, UL_LEN, UL_FIN, UL_FIN_GO, UL_FIN_RUN = _consts("mod/src/strike/unloading.rs", ["UL_SCAN", "UL_T0", "UL_T1", "UL_RELOAD", "UL_LEN", "UL_FIN", "UL_FIN_GO", "UL_FIN_RUN"])
(SCAN_T0,) = _consts("mod/shaders/unloading.wgsl", ["UL_SCAN_T0"])
# The reload: a wave from the middle outward. The plates over the middle are in their place `UL_BACK0` after it
# starts, nothing further out for `UL_BACK_GAP` more, then ring after ring outward (`back_at`), the furthest by its end.
UL_RELOAD_LEN, UL_BACK0, UL_BACK_MID, UL_BACK_GAP, UL_BACK_D = _consts("mod/src/strike/unloading.rs", ["UL_RELOAD_LEN", "UL_BACK0", "UL_BACK_MID", "UL_BACK_GAP", "UL_BACK_D"])


def back_at(d):
    """Seconds into the reload at which the sky `d` chunks out is back in its place (unloading.rs's `ul_back`)."""
    run = UL_RELOAD_LEN - 0.1 - UL_BACK0 - UL_BACK_GAP
    return UL_BACK0 + (UL_BACK_GAP if d > UL_BACK_MID else 0.0) + run * d / (d + UL_BACK_D)


# The last scan's front (the pass's `ul_swp_at`): `SWP_A * (exp(SWP_K * s) - 1)` blocks out, s seconds after it leaves.
SWP_A, SWP_K = _consts("mod/shaders/unloading.wgsl", ["UL_SWP_A", "UL_SWP_K"])
LEAD, FINALE_LEAD, HOLD_LEAD, SEAT_LATE, PASS_LEAD, PASS_LEN, CHIME_LEAD, CHIME_LEN = _consts("mod/src/strike/ul_sounds.rs", ["LEAD", "FINALE_LEAD", "HOLD_LEAD", "SEAT_LATE", "PASS_LEAD", "PASS_LEN", "CHIME_LEAD", "CHIME_LEN"])
FINALE_AT, SEAT_AT = UL_FIN, UL_FIN_GO + UL_FIN_RUN                 # (ul_sounds.rs's FINALE_AT, SEAT_AT, HORIZON_AT and LAND_AT)
HORIZON_AT, LAND_AT = UL_SCAN + 0.1, UL_T0 - 0.4
HORIZON_LEN, LAND_LEN = UL_T0 + 0.9 - HORIZON_AT, UL_T1 - 0.4 - LAND_AT   # each runs on under the next
FINALE_LEN = SEAT_AT - FINALE_AT + FINALE_LEAD + 0.25               # the finale's wave: to just past the seating
SEAT_LEN = min(1.5, UL_LEN - SEAT_AT + LEAD - 0.03)                 # the seating: over by the strike's end
SEAT_FAR_LEN = SEAT_LEN - SEAT_LATE
DONE_AT = SEAT_AT + 0.1                                              # (ul_sounds.rs's DONE_AT) the sweep leaves: the world checks out
DONE_LEN = min(6.6, UL_LEN - DONE_AT + LEAD - 0.03)                                 # (over by the strike's end)
RELOAD_LEN = FINALE_AT - UL_RELOAD + LEAD + 0.35
HOLD_LEN = UL_RELOAD - UL_T1 + HOLD_LEAD + 0.6

NAMES = (["scan", "drop", "drop_sub", "horizon", "land"] + [f"slab_{d}{k}" for d in ("near", "mid", "far") for k in (1, 2)] + [f"tear{k}" for k in range(1, 6)]
         + [f"thud{k}" for k in (1, 2, 3)] + [f"sky{k}" for k in (1, 2, 3)] + [f"ring{k}" for k in range(1, 5)] + ["ring_far", "last", "last_sub", "last_far", "hold", "reload", "finale", "seat", "seat_sub", "seat_far", "chime", "done", "pass", "caught"])
SUB = {"scan": "A scan sweeps the land", "drop": "The world lets go", "drop_sub": "The world lets go", "horizon": "The horizon falls away", "land": "The land falls away",
       "slab": "Far land falls away", "tear": "A chunk unloads", "thud": "Chunks unload", "sky": "The sky comes down", "ring": "The last chunks unload", "last": "The last chunk stands alone",
       "hold": "The void", "reload": "The world loads back", "finale": "A wave runs in over the world", "seat": "The world is seated", "chime": "The scan is answered", "done": "The world switches back on", "pass": "The light passes over you", "caught": "The void catches you"}
# What the files are built to: each one's loudest 0.4 s, dBFS (the game takes 4.5 dB off a voice at volume 1).
LOUD = {"scan": -9.5, "drop": -11.0, "drop_sub": -8.5, "horizon": -17.5, "land": -15.5, "slab_near": -9.5, "slab_mid": -12.5, "slab_far": -13.5, "tear": -10.3, "thud": -14.0,
        "sky": -12.0, "ring": -12.0, "ring_far": -13.0, "last": -10.5, "last_sub": -6.5, "last_far": -12.5, "hold": -19.5, "reload": -10.0, "finale": -10.5, "seat": -9.0, "seat_sub": -9.5, "seat_far": -11.5, "chime": -11.0, "done": -8.5, "pass": -10.5, "caught": -13.0}
PEAK = {"drop": -3.0, "drop_sub": -2.0, "last": -4.0, "last_sub": -2.5, "slab_near": -2.0, "seat": -3.5, "seat_sub": -3.5, "chime": -1.5, "done": -2.0, "pass": -3.0, "tear": -2.0, "ring": -2.0}   # voices that sound together: room for all


def ceil_of(name):
    return PEAK.get(name, PEAK.get(name.rstrip("0123456789"), PEAK_DB))
WHAT = {
    "scan": "0 s. The scan: the charge and the ping at the target, then twelve beats from 0.74 s, each sooner after the last, nearer and heavier, the twelfth on the drop.",
    "drop": f"{UL_SCAN} s. The world lets go: the switch-off at its largest, the land cracks and tears loose (plays with the next).",
    "drop_sub": f"{UL_SCAN} s. The deep boom under it (plays with the one before).",
    "horizon": f"{UL_SCAN + 0.1:.1f} s. The far land going: a low rumble rolling in.",
    "land": f"{UL_T0 - 0.4:.1f} s. The chunks going that are too far for a sound of their own, building as they close in.",
    **{f"slab_near{k}": f"A great square of far land going right beside you, take {k}." for k in (1, 2)},
    **{f"slab_mid{k}": f"The same, heard from some 300 blocks, take {k}." for k in (1, 2)},
    **{f"slab_far{k}": f"The same, heard from some 900 blocks, take {k}." for k in (1, 2)},
    "tear1": "A chunk beside you unloads: its switch-off, then rock breaking and falling away.", "tear2": "A chunk beside you unloads: crumbling rock.",
    "tear3": "A chunk beside you unloads: a stone slab grinding loose.", "tear4": "A chunk beside you unloads: earth sliding away.", "tear5": "A chunk beside you unloads: a tree going with it.",
    **{f"thud{k}": f"A chunk unloading 100 to 500 blocks off, take {k}." for k in (1, 2, 3)},
    **{f"sky{k}": f"A plate of sky overhead swings loose and falls past, take {k}." for k in (1, 2, 3)},
    **{f"ring{k}": f"{UL_T1 - 2.4:.1f} s on. One of the eight round the last chunk, take {k} (each played a step lower and louder)." for k in range(1, 5)},
    "ring_far": "One of the eight, heard from past 500 blocks.",
    "last": f"{UL_T1 - 0.3:.1f} s. The eighth and heaviest, its tail ringing out in the void (plays with the next).", "last_sub": "The boom under the eighth (plays with the one before).",
    "last_far": "The eighth, heard from past 500 blocks.",
    "hold": f"{UL_T1 - HOLD_LEAD:.1f} s. One chunk left in the void: almost nothing, two other worlds going out far off.",
    "reload": f"{UL_RELOAD} s. The world arriving back as a wave from overhead outward: the first plates up and seated hard, a beat, then seatings running out to the horizon, the air returning.",
    "finale": f"{FINALE_AT} s. The wave running in from the horizon: its air swelling and the land's breaks turned round in it, sooner and nearer, gathered into the seating at {SEAT_AT:.1f} s. No beats.",
    "seat": f"{SEAT_AT:.1f} s. The last hit: the world seated on the aimed block, rock seating on rock at its heaviest (plays with the next and with the chime).",
    "seat_sub": "The land's own lows under the seating, quietly (plays with the one before; there is no boom at the end).",
    "seat_far": "The seating, heard from past 500 blocks.",
    "chime": f"{SEAT_AT:.2f} s. The chime as the wave closes on the aimed block: the scan's notes an octave up, short and exact (plays with the seat).",
    "done": f"{DONE_AT:.1f} s. The world switched back on: the air of the wall of light racing out, its pitch falling as it goes, a tick for every chunk it passes, then the roll away.",
    "pass": "As the wall of light reaches you: its air going by, then your own land slamming back on and its pillar drawn up into the sky.",
    "caught": "When your chunk goes: the void catching you and lifting, three slow beats of the scan's voice.",
}


# ================================================================================================  the pieces
def N(d):
    return max(int(round(d * SR)), 1)


def T(n):
    return np.arange(n) / SR


def rng_of(name):
    return np.random.default_rng(zlib.crc32(name.encode()))


def db(x):
    return 10.0 ** (x / 20.0)


def sm(u):
    u = np.clip(u, 0.0, 1.0)
    return u * u * (3.0 - 2.0 * u)


def lp(x, f, order=2):
    return sosfilt(butter(order, min(f, 0.45 * SR), "low", fs=SR, output="sos"), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, f, "high", fs=SR, output="sos"), x)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], "band", fs=SR, output="sos"), x)


def curve(points, n):
    """A line through (seconds, value) points, over n samples."""
    return np.interp(T(n), [p[0] for p in points], [p[1] for p in points])


def put(y, x, t, gain=1.0):
    k = N(t) if t > 0 else 0
    m = min(len(x), len(y) - k)
    if m > 0:
        y[k:k + m] += gain * x[:m]


def fade(x, a=0.0, b=0.05):
    x = x.copy()
    if a > 0:
        k = min(N(a), len(x))
        x[:k] *= sm(np.arange(k) / k)
    if b > 0:
        k = min(N(b), len(x))
        x[-k:] *= sm(np.arange(k)[::-1] / k)
    return x


def loudest(x, w=0.4):
    k = min(N(w), len(x))
    c = np.cumsum(np.concatenate([[0.0], x * x]))
    return math.sqrt(float((c[k:] - c[:-k]).max()) / k)


def unit(x, w=0.1):
    """A layer at one level: its loudest tenth of a second at 1."""
    return x / (loudest(x, w) + 1e-12)


def tame(x, k=2.2, w=0.1):
    """A real layer at one level, its spikes rounded: its loudest tenth of a second at 1, and what stands more than `k`
    over that bent over softly (a layer's own distortion, as a break's crunch is; the mix itself is never clipped)."""
    x = unit(x, w)
    return k * np.tanh(x / k)


def speed(x, r):
    """`x` played `r` times as long (and that much lower)."""
    m = max(int(len(x) * r), 2)
    return np.interp(np.arange(m) / r, np.arange(len(x)), x)


def wander(r, n, rate, depth, lo=None):
    """A slow, uneven level (dB turned to gain): control points `rate` a second, each up to `depth` dB off."""
    k = max(int(n / SR * rate) + 3, 4)
    v = r.uniform(-depth, depth, k)
    if lo is not None:
        v = np.maximum(v, lo)
    return db(np.interp(np.linspace(0, k - 1, n), np.arange(k), v))


def room(r, x, length=2.0, wet=0.3, top=1800.0, pre=0.03):
    """A space round a sound: its echo a dense tail dying over `length` seconds, dark."""
    n = N(length)
    ir = lp(hp(r.standard_normal(n), 60), top, 1) * np.exp(-T(n) / (length / 5.0)) * sm(T(n) / 0.05)
    ir /= math.sqrt(float(np.sum(ir * ir)))
    y = np.zeros(len(x) + n + N(pre))
    y[:len(x)] = x
    put(y, fftconvolve(x, ir)[:len(y) - N(pre)], pre, wet)
    return y


def air(r, x, d):
    """A sound heard through `d` blocks of air: its top gone by a natural skirt, its front softened, rolling on."""
    f = 300000.0 / d + 350.0
    return room(r, lp(x, f, 2), 1.5 + d / 350.0, 0.25 + d / 2500.0, 0.8 * f, 0.02 + d / 20000.0)


def sub(d, f0, f1, fall, dec, rise=0.04, drive=1.6, hold=0.0):
    """A boom: a low tone falling from f0 to f1 over about `fall` s, swelling in over `rise`, dying over `dec`, pushed
    into a soft shape as it gets loud (its body: the harmonics a big thing has)."""
    t = T(N(d))
    ph = 2 * np.pi * np.cumsum(f1 + (f0 - f1) * np.exp(-t / fall)) / SR
    a = sm(t / rise) * np.exp(-np.maximum(t - hold, 0.0) / dec)
    body = 0.6 * np.sin(2 * ph + 0.6) * np.exp(-t / (0.7 * dec)) + 0.45 * np.sin(3 * ph + 1.1) * np.exp(-t / (0.45 * dec)) + 0.15 * np.sin(5 * ph + 0.3) * np.exp(-t / (0.3 * dec))
    return np.tanh(drive * a * (np.sin(ph) + body)) / math.tanh(drive)


def knock(f0=95.0, f1=52.0, d=0.1):
    """A fast low thump: the size under a struck thing."""
    return sub(d, f0, f1, 0.02, 0.03, rise=0.004, drive=1.2)


def cut_dead(x, at, over=0.003):
    """`x` let sound `at` seconds and cut off while it still rings (gone within `over`)."""
    k = max(min(N(at), len(x)), 2)
    y = x[:k].copy()
    m = min(N(over), k)
    y[-m:] *= sm(np.arange(m)[::-1] / m)
    return y


# ----------------------------------------------------------------------------------------------  the recordings
REC = {  # name: (folder, file)
    "crack": ("earthquake", "rockcrack03_489905.mp3"), "destroy": ("earthquake", "rock_destroy_524312.mp3"), "pane": ("skybreak", "glass_pane_675853.mp3"), "windows": ("skybreak", "glass_windows_487138.mp3"),
    "cracking": (TH, "cracking_222521.mp3"), "moved": (TH, "rock_moved_88496.mp3"), "sliding": (TH, "rock_sliding_799521.mp3"), "door": (TH, "slab_door_844329.mp3"),
    "slab": (TH, "stone_slab_593489.mp3"), "tree": (TH, "tree_fall_494071.mp3"), "dead": (TH, "dead_tree_869103.mp3"), "water": (TH, "waterfall_760050.mp3"),
    "rumble": (TH, "long_rumble_483287.mp3"), "quake": (TH, "earth_quake_438690.mp3"),
}


@lru_cache(None)
def rec(name):
    folder, f = REC[name]
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(SRC / folder / f), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
    return x / np.abs(x).max()


# The stone sliding and grinding recordings play this many times as long wherever they slide, grind or pour (a second
# or more of them): deeper and slower, the size of a chunk of land, and this laser's own.
DEEP = {"sliding": 2.1, "door": 2.7, "moved": 2.1, "slab": 2.2, "cracking": 1.8}
# Where each of them has stone moving in it (seconds: from, to), for a stretch taken at random (`stone`).
MOVING = {"door": (5.0, 8.7), "moved": (0.7, 11.0), "sliding": (1.0, 26.0), "cracking": (0.7, 9.8)}


def seg(name, a, b, r=1.0, fi=0.02, fo=0.2):
    """Seconds a to b of a recording, played r times as long; a slide or a grind (`DEEP`) deeper again, over the same
    time (less of the recording is played)."""
    k = DEEP.get(name, 1.0) if b - a >= 0.5 else 1.0
    b = a + (b - a) / k
    return speed(fade(rec(name)[N(a):N(b)], fi / k, min(fo / k, (b - a) / 2)), r * k)


@lru_cache(None)
def grains(name, thr=0.3, length=0.28, gap=0.09):
    """A recording's breaks, each from 4 ms before its onset to `length` on or the next break, at one level."""
    x = rec(name)
    w = N(0.003)
    e = np.sqrt(np.convolve(x * x, np.ones(w) / w, "same"))
    pk, _ = find_peaks(e, height=thr * e.max(), distance=N(gap))
    out = []
    for i, k in enumerate(pk):
        a = max(k - N(0.004) - w, 0)
        b = min(a + N(length), len(x) if i + 1 == len(pk) else max(pk[i + 1] - N(0.004) - w, a + N(0.05)))
        q = fade(x[a:b], 0.001, min(0.04, (b - a) / SR / 3))
        out.append(q / (math.sqrt(float(np.mean(q * q))) + 1e-12))
    return tuple(out)


def grit(y, drive=11.0, mix=0.55):
    """A break's crunch: its mids driven into a soft clip and laid over it, the fizz taken off, no longer than the
    break itself; its lows left whole."""
    pk = np.abs(y).max() + 1e-12
    z = (hp(y, 200) + bp(y, 500, 3200)) / pk * db(drive)
    z = lp(hp(0.65 * np.tanh(z) + 0.35 * np.clip(z + 0.12, -0.7, 1.0), 220), 6500, 2)
    w = N(0.003)
    e = np.sqrt(np.convolve(y * y, np.ones(w) / w, "same"))
    z *= (e / (e.max() + 1e-12)) ** 0.6
    return y + mix * z * math.sqrt(float(np.mean(y * y)) / (float(np.mean(z * z)) + 1e-12))


def breaks(r, pools, k, spread, low=1.0, peak=0.12, top=6000.0, drive=11.0, mix=0.55):
    """Rock breaking: k real breaks over `spread` seconds, the biggest about `peak` in (never the first: nothing
    bright on the front), each a little lower the bigger the thing (`low`), with their crunch."""
    y = np.zeros(N(spread + 0.5 * low + 0.3))
    ts = np.sort(r.uniform(0.0, spread, k))
    ts[0] = 0.0
    pool = [g for p in pools for g in grains(p)]
    for t in ts:
        g = speed(pool[int(r.integers(len(pool)))], low * r.uniform(0.92, 1.12))
        put(y, g, t, (0.3 + 0.7 * math.exp(-((t - peak) / (0.45 * spread + 0.02)) ** 2)) * r.uniform(0.7, 1.0))
    y = grit(y, drive, mix)
    return lp(y, top, 1)


def falling_air(r, d, lo=70.0, hi=700.0):
    """The air of a mass dropping past and away: a real rush (a waterfall's body, far under its hiss), its weight
    sinking from `hi` to `lo` Hz as it goes."""
    w = rec("water")
    a = int(r.integers(0, len(w) - N(d) - 1))
    x = w[a:a + N(d)]
    u = curve([(0, 0), (0.25 * d, 0.45), (d, 1.0)], len(x))
    y = bp(x, hi * 0.5, hi) * (1 - u) + bp(x, lo, 2.5 * lo) * u * 2.0
    return y * curve([(0, 0), (0.18 * d, 1.0), (0.5 * d, 0.6), (d, 0.0)], len(x)) * wander(r, len(x), 3.0, 2.5)


def rumble(r, d, top=220.0):
    """A long low rumble of the land (two real ones laid together, each from its own place)."""
    a, b = rec("rumble"), rec("quake")
    i, j = int(r.integers(0, len(a) - N(d) - 1)), int(r.integers(0, len(b) - N(d) - 1))
    return unit(lp(a[i:i + N(d)], top, 2), 1.0) + 0.8 * unit(lp(b[j:j + N(d)], min(top, 140.0), 2), 1.0)


def fit(name, x, key=None, first=None):
    """A finished sound at its level: lows below hearing off, its loudest 0.4 s (of its first `first` seconds, if
    given) at `LOUD`, its peak under the ceiling (turned down to it if it must be: nothing is clipped)."""
    key = key or name
    x = hp(x, 22.0, 2)
    x = fade(x, 0.0, 0.08)
    x = x * db(LOUD[key]) / loudest(x[:N(first)] if first else x)
    ceil = db(ceil_of(name) - 0.2)
    pk = np.abs(x).max()
    if pk > ceil:
        print(f"    ({name}: its peak holds it {20 * math.log10(pk / ceil):.1f} dB under its level)")
        x *= ceil / pk
    return x


# ================================================================================================  the designed voice
# What is designed (the scan's beats, the switch-off on everything that goes, the switch-on on everything that comes
# back, the finale's run-in, the lift of the catch) has one voice, and it is made of real sound: no oscillator plays a
# note anywhere in it. Three were built on the same beats; the set in the mod is on `VOICE`, the others are built for
# listening only (`--listen`, or `--voice N --scratch DIR`).
#   1  struck    real bodies struck: a stone knocked, a heavy stone landing, a slab's or a pane's short ring, slowed
#                and dark, the ring cut dead while it still sounds. A switch-off is a heavy breaker thrown.
#   2  glitch    the land's own sound failing as an audio buffer does: a grain held and repeated, its rate dropped, a
#                hard gate to nothing. A switch-off is the chunk's own first break frozen, stepped down and cut.
#   3  pressure  no pitch at all: a deep thump and a puff of real air. A switch-off is the air drawn out before the
#                weight lands.
VOICE = 2
PRE = 0.004                                                    # a struck body's blow is this far into it
# The bodies (recording, the second its blow starts, how much of it): each a single real blow, cut before the next.
KNOCKS = (("moved", 8.035, 0.19), ("moved", 7.856, 0.17), ("moved", 8.813, 0.125), ("moved", 3.400, 0.12), ("moved", 3.839, 0.155), ("moved", 6.115, 0.135))   # a stone knocked: sharp, short
THUMPS = (("door", 5.739, 0.11), ("door", 6.100, 0.185), ("door", 6.789, 0.155), ("door", 8.152, 0.135), ("door", 8.292, 0.225), ("destroy", 0.001, 0.12))       # a heavy stone landing: its lows
RINGS_ = (("slab", 0.858, 0.34), ("slab", 5.895, 0.24), ("slab", 7.833, 0.135), ("windows", 10.876, 0.155), ("windows", 11.306, 0.135), ("windows", 10.449, 0.21))  # a slab struck, thick glass: a short real ring
GLASS = (("pane", 0.044, 0.105), ("pane", 5.393, 0.125), ("pane", 5.521, 0.095), ("windows", 9.423, 0.118))                                                    # a pane struck
# The twelve beats as struck bodies, the first far and light, the last near and heavy: each its own bodies and cut
# ((pool, which, played how many times as long, dB), ...): nothing steps up or down a scale.
PULSES = (
    ((KNOCKS, 0, 2.0, 0), (THUMPS, 4, 1.0, -3), (RINGS_, 3, 1.3, -6)),
    ((RINGS_, 1, 1.7, -2), (KNOCKS, 3, 2.2, -1), (THUMPS, 0, 1.0, -4)),
    ((GLASS, 1, 2.6, -1), (KNOCKS, 5, 2.0, -1), (THUMPS, 3, 1.0, -3)),
    ((KNOCKS, 1, 2.3, 0), (RINGS_, 3, 1.3, -4), (THUMPS, 5, 1.0, -3)),
    ((RINGS_, 2, 2.0, -1), (KNOCKS, 2, 2.2, -1), (THUMPS, 0, 1.0, -3)),
    ((THUMPS, 2, 1.1, 0), (KNOCKS, 4, 2.4, -3), (RINGS_, 5, 1.5, -5)),
    ((RINGS_, 4, 1.5, 0), (THUMPS, 5, 1.0, -3), (KNOCKS, 0, 2.4, -4)),
    ((KNOCKS, 2, 2.6, 0), (RINGS_, 0, 2.0, -2), (THUMPS, 3, 1.2, -2)),
    ((GLASS, 0, 4.0, -1), (THUMPS, 1, 1.1, -1), (KNOCKS, 3, 2.6, -4)),
    ((RINGS_, 5, 1.6, 0), (THUMPS, 4, 1.2, -1), (KNOCKS, 5, 2.8, -4)),
    ((THUMPS, 1, 1.3, 0), (RINGS_, 1, 2.3, -2), (GLASS, 2, 4.2, -5)),
    ((RINGS_, 0, 2.5, 0), (THUMPS, 2, 1.4, 0), (KNOCKS, 0, 3.0, -3)),
)


@lru_cache(None)
def body(name, at, length, r=1.0):
    """A real struck body: `length` seconds of a recording from its blow at `at`, played `r` times as long (and that
    much lower), its blow `PRE` into it, its loudest 50 ms at 1."""
    x = rec(name)
    a = max(N(at - 0.004), 0)
    y = speed(fade(x[a:a + N(length + 0.004)], 0.0015, min(0.03, length / 3)), r)
    w = N(0.002)
    e = np.sqrt(np.convolve(y * y, np.ones(w) / w, "same"))
    k = int(np.argmax(e > 0.5 * e.max()))
    y = y[k - N(PRE):] if k >= N(PRE) else np.concatenate([np.zeros(N(PRE) - k), y])
    return unit(fade(y, 0.0015, 0.0), 0.05)


def lay(parts, top):
    """Bodies struck as one: (pool, which, speed, dB) each, on one blow, nothing of them over about `top` Hz."""
    got = [(body(*pool[i], r), g) for pool, i, r, g in parts]
    y = np.zeros(max(len(b) for b, _ in got))
    for b, g in got:
        put(y, b, 0.0, db(g))
    return lp(y, top, 2)


def crush(x, m, bits=0):
    """What a failing buffer does to a sound: its sample rate dropped `m` times (each sample held), its depth to `bits`."""
    m = max(int(m), 1)
    y = np.repeat(x[::m], m)[:len(x)]
    if bits:
        q, pk = 2.0 ** (bits - 1), np.abs(x).max() + 1e-12
        y = np.round(y / pk * q) / q * pk
    return y


def stutter(g, lens, rates, ms, bits=0, top=2000.0):
    """A grain held and repeated: its first `lens[i]` seconds played at `rates[i]`, crushed `ms[i]`, one after another;
    what folds kept under `top` Hz (dark: never fizz)."""
    return lp(np.concatenate([crush(fade(speed(g[:N(L)], 1.0 / rate), 0.001, 0.001), m, bits) for L, rate, m in zip(lens, rates, ms)]), top, 4)


def stone(r, d):
    """`d` seconds of stone moving: a stretch of one of the recordings, each time another, played deep (`DEEP`)."""
    name = ("door", "moved", "sliding", "cracking")[int(r.integers(4))]
    k = DEEP[name] * float(r.uniform(0.9, 1.2))
    a, b = MOVING[name]
    i = N(float(r.uniform(a, b - d / k - 0.05)))
    return speed(rec(name)[i:i + N(d / k) + 8], k)[:N(d)]


def rock_grain(r, d):
    """`d` seconds of rock breaking (a real break's first instants) over the land's rumble: the middle of the voice."""
    pool = grains("crack") + grains("destroy")
    g = speed(pool[int(r.integers(len(pool)))], float(r.uniform(1.0, 1.5)))
    g = np.resize(g, N(d)) if len(g) < N(d) else g[:N(d)]
    return unit(lp(g, 1500.0, 2), d) + 0.6 * unit(rumble(r, d + 0.01, 260.0)[:N(d)], d)


def gesture(r, kind, L, m, bits=5, src="land", top=2000.0):
    """One thing the failing buffer does to the land's sound (`src`: "land" its rumble and stone, "rock" a break),
    its grain `L` seconds, its rate dropped `m` times: "tight" the grain repeated, each repeat shorter; "sag" repeated,
    each slower and lower; "rise" each quicker; "whole" played once and let run on a little; "back" turned round into
    itself played forward; "freeze" one instant held three times as long, its rate dropping as it is held."""
    grain = (rock_grain if src == "rock" else land_grain)(r, 3.2 * L)
    if kind == "tight":
        k = int(r.integers(3, 6))
        y = stutter(grain, [L * 0.78 ** i for i in range(k)], [1.0] * k, [m] * k, bits, top)
    elif kind == "sag":
        k = int(r.integers(2, 5))
        y = stutter(grain, [L] * k, (1.0, 0.84, 0.7, 0.6)[:k], [m + 3 * i for i in range(k)], bits, top)
    elif kind == "rise":
        k = int(r.integers(2, 4))
        y = stutter(grain, [L * 0.9] * k, (0.62, 0.8, 1.0)[3 - k:], [m + 4 - 2 * i for i in range(k)], bits, top)
    elif kind == "back":
        g = fade(grain[:N(1.6 * L)], 0.002, 0.002)
        y = lp(np.concatenate([crush(g[::-1] * (T(len(g)) / (1.6 * L)) ** 1.5, m, bits), crush(g, max(m // 2, 1), bits)]), top, 4)
    elif kind == "freeze":
        y = stutter(grain, [L * 0.5, L * 0.5, L * 0.5, 3.0 * L], (1.0, 1.0, 1.0, 0.45), [m, m + 4, m + 9, max(m // 3, 1)], bits, top)
    else:                                                      # "whole"
        g = grain[:N(2.6 * L)]
        y = lp(crush(fade(g, 0.001, 0.0) * np.exp(-T(len(g)) / (1.1 * L)), max(m // 3, 1), bits + 1), top, 4)
    return unit(y, 0.05)


# The scan's twelve beats: what each does (no two alike running), and what it is made of.
SCAN_GEST = (("tight", "land"), ("sag", "rock"), ("whole", "land"), ("rise", "land"), ("tight", "rock"), ("back", "land"),
             ("sag", "land"), ("whole", "rock"), ("freeze", "land"), ("rise", "rock"), ("tight", "land"), ("whole", "land"))
HEAVY_FROM = 9                                                 # the scan's beats from this one on are low and heavy; before it, light
LOW_VOICE = 0.35                                               # how much of the rumble under the beats is left (the glitch voice)
# The synthesised boom (a sub falling in pitch) is kept for two moments: the drop and the eighth have theirs whole.
# There is none from the reload on (the ending has its own sound). Under everything else it is gone or far down (dB), and a short swell of the real rumble
# stands in for it (`low_swell`), never the same twice.
BOOM_TRIM = {"tear": None, "sky": None, "slab": -10.0, "ring": -9.0}
OFF_GEST = ("sag", "tight", "rise", "back", "freeze", "whole")


def land_grain(r, d):
    """`d` seconds of the land's own sound: a deep real rumble with stone grinding in it."""
    return unit(rumble(r, d + 0.01, 260.0)[:N(d)], d) + 0.9 * unit(lp(stone(r, d), 1200.0, 2), d)


def puff(r, rise, dec, lo, hi):
    """A puff of real air (a waterfall's body, far under its hiss) between `lo` and `hi` Hz: drawn in over `rise`, let go
    over `dec`."""
    n = N(rise + 5.0 * dec)
    w = rec("water")
    i = int(r.integers(N(0.5), len(w) - n - 1))
    t = T(n)
    return unit(bp(w[i:i + n], lo, hi) * np.where(t < rise, (t / rise) ** 2, np.exp(-(t - rise) / dec)), 0.05)


def pulse(k, u, ring):
    """Beat `k` of the twelve (`u` 0 the first, far and light, to 1 the last, near and heavy), let sound `ring` seconds:
    the sound, and how far into it its blow is."""
    if VOICE == 1:
        y = lay(PULSES[k], 1000.0 + 1200.0 * u)
        put(y, knock(92.0 - 20.0 * u, 50.0 - 8.0 * u, 0.12), 0.0, 0.8 + 0.8 * u)
        return cut_dead(tame(y, 2.0, 0.05), PRE + ring), PRE
    r = rng_of(f"pulse{k}")
    if VOICE == 2:
        kind, src = SCAN_GEST[k]
        heavy = k >= HEAVY_FROM                               # (only the last beats carry the low voice)
        y = gesture(r, kind, (0.05 - 0.02 * u) * float(r.uniform(0.85, 1.25)), int(16 - 8 * u), 6, src if heavy else "rock", 2600.0)
        if not heavy:
            y = unit(hp(y, 260.0, 2), 0.05)
        return cut_dead(y, min(max(ring, 0.06), len(y) / SR), 0.002), 0.0015
    d = 0.14 + 0.1 * u
    y = np.zeros(N(0.03 + d + 0.5))
    put(y, sub(d, 80.0 - 12.0 * u, 42.0 - 6.0 * u, 0.022, 0.045 + 0.04 * u, rise=0.006, drive=2.6), 0.03, 1.0)
    put(y, puff(r, 0.03, 0.07 + 0.08 * u, 90.0, 380.0 + 320.0 * u), 0.0, db(-5.0 + 2.0 * u))
    return cut_dead(unit(y, 0.05), 0.03 + max(ring, 0.1), 0.012), 0.03


def off(r, size=1.0, hold=0.1, pools=("crack",), glass=False):
    """Something switched off, `size` 1 a chunk: the sound, and how far into it the moment is.
    Struck: a heavy breaker thrown: its first contact (a stone knocked), 34 ms on the latch (a heavy stone landing, its
    body under 800 Hz) and what rings with it, let ring `hold` seconds and cut dead. `glass`: a sheet's, lighter.
    Glitch: the thing's own first break (`pools`) held and repeated four times, each slower and at a lower sample rate.
    Pressure: the air drawn out: a real thump turned round and a puff of air swelling, cut dead as the weight lands."""
    s = size ** 0.5
    if VOICE == 1:
        kn, th, rg = KNOCKS[int(r.integers(len(KNOCKS)))], THUMPS[int(r.integers(len(THUMPS)))], (GLASS if glass else RINGS_)[int(r.integers(4 if glass else len(RINGS_)))]
        y = np.zeros(N(1.6))
        put(y, lp(body(*kn, round((1.5 if glass else 2.0) * s * r.uniform(0.9, 1.12), 3)), 1800.0, 2), 0.0, db(-5))
        put(y, lp(body(*th, round(1.05 * size * r.uniform(0.94, 1.08), 3)), 800.0, 2), 0.034, db(-8) if glass else 1.0)
        put(y, lp(body(*rg, round((2.6 if glass else 1.7) * s * r.uniform(0.9, 1.15), 3)), 2000.0, 2), 0.034, db(0 if glass else -3))
        return cut_dead(y, PRE + 0.034 + hold), PRE
    if VOICE == 2:
        kind = OFF_GEST[int(r.integers(len(OFF_GEST)))]
        y = unit(hp(gesture(r, kind, 0.026 * s * float(r.uniform(0.8, 1.4)), int(r.integers(5, 12)), 6, "rock", 2400.0), 200.0, 2), 0.05)
        return cut_dead(y, min(len(y) / SR, 0.2 * s), 0.004), 0.0015
    d = LEAD + 0.03
    back = lp(body(*THUMPS[int(r.integers(len(THUMPS)))], round(1.3 * size, 3)), 700.0 if glass else 500.0, 2)[::-1][-N(d):]
    y = np.zeros(N(d))
    put(y, back, d - len(back) / SR, 1.0)
    y += 0.7 * unit(bp(rec("water")[N(3.0):N(3.0) + N(d)], (160.0 if glass else 70.0) / s, (900.0 if glass else 520.0) / s), d)
    return cut_dead(y * (T(N(d)) / d) ** 2, d, 0.002), LEAD


def on(r, which=0):
    """Something switched on: what `off` does, turned round, its moment 0.1 s in.
    Struck: the ring coming up out of nothing (a real ring turned round) into the latch, and let ring: it stays on."""
    y = np.zeros(N(0.9))
    if VOICE == 1:
        ring = lp(body(*RINGS_[(0, 2, 4)[which % 3]], 1.8), 2000.0, 2)
        put(y, fade(ring[N(PRE):N(PRE + 0.09)][::-1], 0.03, 0.002), 0.006, db(-6))
        put(y, lp(body(*THUMPS[int(r.integers(len(THUMPS)))], 1.05), 800.0, 2), 0.1 - PRE, 1.0)
        put(y, fade(ring[:N(0.3)], 0.0, 0.1), 0.1 - PRE, db(-6))
        put(y, lp(body(*KNOCKS[int(r.integers(len(KNOCKS)))], 2.0), 1800.0, 2), 0.134 - PRE, db(-6))
    elif VOICE == 2:
        g = grains("destroy")
        put(y, unit(stutter(g[int(r.integers(len(g)))], [0.02] * 4, (0.48, 0.62, 0.8, 1.0), (24, 16, 10, 6), 6, 1300.0), 0.05), 0.0, 1.0)
    else:
        put(y, knock(100.0, 55.0, 0.12), 0.094, 1.0)
        put(y, puff(r, 0.006, 0.1, 90.0, 600.0), 0.094, db(-6))
    return y


def under(n, times, t_in, r, throb=1.0):
    """Under the beats: a real low rumble of the land that steps up in level on every beat and throbs with it
    (`throb` 0: it swells evenly, no beat in it)."""
    t = T(n)
    a = np.zeros(n)
    for k, tk in enumerate(times):
        nxt = times[k + 1] if k + 1 < len(times) else n / SR
        m = (t >= tk) & (t < nxt)
        a[m] = db(-9.0 + 7.0 * k / (len(times) - 1)) * (1.0 - throb * 0.5 * (1.0 - np.exp(-(t[m] - tk) / 0.11)))
    a[t < times[0]] = db(-13.0) * sm((t[t < times[0]] - t_in) / (times[0] - t_in))
    w = N(0.012 if throb > 0 else 0.3)
    a = np.convolve(a, np.hanning(w) / np.hanning(w).sum(), "same")
    return a * unit(rumble(r, n / SR, 130.0)[:n], 0.4)


# ================================================================================================  the scan
BEATS = 12
SCAN_Q = 0.88                                                  # every gap this much of the one before


def pulse_times():
    """When the twelve beats land: from the front's start (`SCAN_T0`) to `UL_SCAN`, the gaps shrinking evenly."""
    a = (UL_SCAN - SCAN_T0) * (1 - SCAN_Q) / (1 - SCAN_Q ** BEATS)
    out, t = [], SCAN_T0
    for k in range(BEATS):
        t += a * SCAN_Q ** k
        out.append(t)
    return out


# ---- the scan's opening: the charge at the target and the ping as the front leaves. These two are notes, and are
# kept as they were first made (the set's second round, sample for sample: the same notes, the same small room, the
# same level): a soft clean ping, once. What followed it then (a gliding tone, a flutter, an air sweep) is the beats now.
def ss(a, b, t):
    u = np.clip((np.asarray(t, float) - a) / (b - a), 0.0, 1.0)
    return u * u * (3 - 2 * u)


def tone(f, t0, n, attack, decay, droop=0.0, det=0.7):
    """A soft clean note from `t0`: two voices `det` Hz apart, in over `attack`, away over `decay`, its pitch sagging `droop` at first."""
    s = T(n) - t0
    on_ = s >= 0
    u = np.maximum(s, 0.0)
    env = (0.5 - 0.5 * np.cos(np.pi * np.clip(u / attack, 0, 1))) * np.exp(-u / decay) * on_
    fr = f * (1 + droop * np.exp(-u / 0.06))
    y = np.zeros(n)
    for dv in (-det / 2, det / 2):
        y += np.sin(2 * np.pi * np.cumsum((fr + dv) * on_) / SR)
    return y * env * 0.5


def skirt(r, n, lo, hi):
    """Unit noise between `lo` and `hi` Hz, falling away outside at 12 dB an octave."""
    m = next_fast_len(n + N(0.2), real=True)
    f = rfftfreq(m, 1 / SR)
    y = irfft((r.standard_normal(len(f)) + 1j * r.standard_normal(len(f))) / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** 4) / np.sqrt(1 + (f / hi) ** 4), m)[:n]
    return y / (y.std() + 1e-15)


PING_ROOM = (160717450471851920225598910537216036100, 215802597334670345156254111518979744481)   # (the generator's state its room was made from)
PING_GAIN = 0.8380419559015871 * 0.7538339647044319            # (the level it had in its file)


@lru_cache(None)
def ping_room():
    """The ping's own small clean room: an echo whose lows die over 0.5 s, its middle over 0.45, its top over 0.3."""
    r = np.random.Generator(np.random.PCG64())
    r.bit_generator.state = {"bit_generator": "PCG64", "state": {"state": PING_ROOM[0], "inc": PING_ROOM[1]}, "has_uint32": 0, "uinteger": 0}
    m = N(1.1)
    s = T(m)
    ir = (skirt(r, m, 30.0, 180.0) * np.exp(-s / 0.5) + skirt(r, m, 180.0, 700.0) * 0.8 * np.exp(-s / 0.45) + skirt(r, m, 700.0, 2200.0) * 0.4 * np.exp(-s / 0.3)) * (1 - np.exp(-s / 0.01))
    return np.concatenate([np.zeros(N(0.012)), ir / np.sqrt(np.sum(ir ** 2))])


# The chime the scan opens with (and the seat answers with), `CHIME`: 0 as first made (a soft fifth with its octave
# under it); 1 the same an octave down, ringing longer; 2 one clear note with its octaves, no fifth; 3 no oscillator:
# thick glass struck, slowed, in the same room; 4 as first made, its first instant caught and repeated before it lands
# (the glitch voice's hand on it); 5 the octave-down one with that done to it: the one in the mod. The others are built for listening (`--chime N --scratch DIR`).
CHIME = 5
CHIMES = {0: "as first made: a soft fifth with its octave under it", 1: "an octave down, ringing longer", 2: "one clear note with its octaves, no fifth",
          3: "real: thick glass struck, slowed, in the same room", 4: "as first made, its first instant caught and repeated before it lands",
          5: "an octave down, ringing longer, its first instant caught and repeated before it lands"}
CHIME_NOTES = {0: ((392.0, 1.0, 0.75), (587.33, 0.7, 0.6), (196.0, 0.6, 0.45), (784.0, 0.22, 0.4)),
               1: ((196.0, 1.0, 1.0), (293.66, 0.7, 0.8), (98.0, 0.6, 0.6), (392.0, 0.22, 0.55)),
               2: ((440.0, 1.0, 0.85), (880.0, 0.25, 0.45), (220.0, 0.55, 0.55))}
CHIME_NOTES[5] = CHIME_NOTES[1]
CHIME_FROM = {0: 196.0, 1: 98.0, 2: 220.0, 4: 196.0, 5: 98.0}         # the note its charge is drawn up from (an octave under it)


def glass_chime(n, t0):
    """Thick glass struck (two real blows, slowed), a low hum of the same note under it."""
    y = np.zeros(n)
    for (name, at, length), r_, g in ((GLASS[0], 3.4, 0), (RINGS_[3], 2.6, -3), (GLASS[2], 5.0, -7)):
        put(y, lp(body(name, at, length, r_), 3200.0, 2), t0 - PRE * r_, db(g) * 0.5)
    return (y + tone(196.0, t0, n, 0.03, 0.5) * 0.12) * 0.42


def ping(n, t0):
    """The ping from `t0` (`CHIME`): as first made, a soft fifth with its octave under it, sagging a hair as a sonar's does."""
    if CHIME == 3:
        return glass_chime(n, t0)
    y = np.zeros(n)
    for f, g, dec in CHIME_NOTES[CHIME if CHIME in CHIME_NOTES else 0]:
        y += tone(f, t0, n, 0.012, dec, droop=0.012) * g * 0.34
    y = lp(y, 5200.0, 2) * {1: 0.85, 2: 1.3, 5: 0.85}.get(CHIME, 1.0)
    if CHIME in (4, 5):                                             # (its first 40 ms caught three times, closing on it)
        g = y[N(t0):N(t0 + 0.04)]
        for back, m, lv in ((0.15, 14, 0.5), (0.095, 9, 0.65), (0.045, 5, 0.8)):
            if t0 - back > 0:
                put(y, lp(crush(fade(g, 0.001, 0.004), m, 6), 2400.0, 4), t0 - back, lv)
    return y


def in_ping_room(y):
    """`y` in the ping's room, at the ping's level (its tallest instants eased under the ceiling, as they were)."""
    y = y + 0.22 * fftconvolve(y, ping_room())[:len(y)]
    y = hp(y, 30.0, 2) * PING_GAIN
    a, top = np.abs(y), db(PEAK_DB - 0.3)
    k = 0.6 * top
    return np.where(a > k, np.sign(y) * (k + (top - k) * np.tanh((a - k) / (top - k))), y)


def opening(n):
    """The scan's first two sounds, as they were: the charge at the target (0 to 0.33 s: a note drawn up into the
    ping), the ping as the front leaves (0.31 s), and the low fifth that was under them (gone as the beats come in)."""
    t = T(n)
    if CHIME == 3:                                             # (no drawn-up note: the glass's own ring, turned round, swelling into the blow)
        g = glass_chime(N(0.9), 0.02)[N(0.02):N(0.33)][::-1]
        y = ping(n, 0.31)
        put(y, g * (T(len(g)) / 0.31) ** 2 * 0.5, 0.0, 1.0)
    else:
        y = lp(np.sin(2 * np.pi * np.cumsum(CHIME_FROM[CHIME] * 2 ** ss(0.0, 0.33, t)) / SR) * ss(0.0, 0.3, t) ** 2 * (1 - ss(0.3, 0.36, t)) * 0.28, 5200.0, 2) + ping(n, 0.31)
    u = np.clip((t - 0.33) / (UL_SCAN - 0.33), 0.0, 1.0) ** 1.9
    low = (np.sin(2 * np.pi * 49.0 * t) + 0.5 * np.sin(2 * np.pi * 73.5 * t + 1.0)) * (0.1 + 0.9 * u ** 1.3) * ss(0.0, 0.4, t) * 0.4 * (1 - ss(0.6, 1.0, t))
    return in_ping_room((y + low) * (1 - ss(UL_SCAN, UL_SCAN + 0.03, t)))


def scan():
    """The charge and the ping, then the twelve beats from 0.74 s, each sooner after the last, nearer and heavier, the
    twelfth on `UL_SCAN`; each let ring until just before the next and cut dead."""
    r = rng_of("scan")
    times = pulse_times()
    n = N(UL_SCAN + 0.4)
    y = np.zeros(n)
    for k, tk in enumerate(times):
        u = k / (BEATS - 1)
        x, pre = pulse(k, u, min(0.14, 0.72 * (times[k + 1] - tk)) if k + 1 < BEATS else 0.12)
        put(y, x, tk - pre, db(-4.5 + 4.5 * u) if VOICE != 2 else db(-11.0 + 11.0 * u ** 2.5))
    y = room(r, y, 0.5, 0.1, 2500.0)[:n] + (2.2 * LOW_VOICE * under(n, times, 0.45, rng_of("scan:under"), 0.0) if VOICE == 2 else 2.2 * under(n, times, 0.45, rng_of("scan:under")))
    y[N(UL_SCAN + 0.03):] *= np.exp(-T(n - N(UL_SCAN + 0.03)) / 0.07)      # (the drop takes over)
    y = fit("scan", y) + opening(n)
    assert np.abs(y).max() < db(PEAK_DB - 0.1), "the scan's opening and its beats together pass the ceiling"
    return y


# ================================================================================================  the land going
def heavy(r, size=1.0, top=900.0):
    """Something very heavy set down, made only of real sound: three heavy stones landing as one (each slowed, its
    body under `top` Hz), the breaks' own lows, driven a little so it is thick; no oscillator in it."""
    y = np.zeros(N(1.2 * size + 0.4))
    for i in range(3):
        b = lp(body(*THUMPS[int(r.integers(len(THUMPS) - 1))], round(float(r.uniform(1.6, 2.4)) * size, 3)), top, 2)
        put(y, b, 0.004 * i, 1.0 - 0.2 * i)
    pool = grains("destroy") + grains("crack")
    for i in range(4):
        g = lp(speed(pool[int(r.integers(len(pool)))], float(r.uniform(1.8, 2.6)) * size), 700.0, 2)
        put(y, unit(g, 0.05), float(r.uniform(0.0, 0.03)), 0.5)
    y = y / (np.abs(y).max() + 1e-12)
    return unit(0.6 * y + 0.4 * np.tanh(2.6 * y), 0.1)


def roll_away(r, d, far=500.0):
    """What is left in the air after it: the land's rumble and stone sliding far off, rolling away, up a moment after
    the hit (it comes back from the horizon) and dying over `d` seconds."""
    n = N(d)
    x = unit(rumble(r, d + 0.05, 220.0)[:n], 1.0)
    sl = speed(rec("sliding"), DEEP["sliding"])
    i = int(r.integers(0, max(len(sl) - n - 1, 1)))
    x = x + 0.7 * unit(lp(np.resize(sl[i:], n), 500.0, 2), 1.0)
    w = rec("water")
    j = int(r.integers(N(0.5), len(w) - n - 1))
    x = x + 0.25 * unit(bp(w[j:j + n], 200.0, 1100.0), 1.0)
    env = curve([(0, 0.0), (0.5, 0.7), (1.1, 1.0), (0.45 * d, 0.4), (0.8 * d, 0.1), (d, 0.0)], n) * wander(r, n, 0.5, 2.5)
    return air(r, x * env, far)[:n]


def low_swell(r, d):
    """The real lows of something heavy going: a stretch of the land's rumble under 150 Hz, up fast and away over `d`."""
    x = rumble(r, d + 0.05, 150.0)[:N(d)]
    return unit(x * curve([(0, 0.0), (0.06, 1.0), (0.35 * d, 0.5), (d, 0.0)], len(x)), 0.3)


def land_hit(name, d, size, hold, dz, boom, real, tail=None, grind=None, pour=None, air_=None, top=None, k_=1.8):
    """Something of the land switched off and gone, `LEAD` into the file: the switch-off (`off`: `size`, `hold`, at `dz` dB), a boom
    (f0, f1, fall, dec, dB), the real break (pools, how many, over how long, how low, dB, crunch dB), then what tears
    (`grind`: recording, from, to, speed, dB, at), what pours away (`pour`: the same) and the air going after it
    (`air_`: seconds, dB). `top`: a low-pass on the real parts (a heavy hit is dark over about 1.3 kHz). `tail`: the
    space it rings out in (seconds, wet)."""
    r = rng_of(name)
    y = np.zeros(N(d))
    x, pre = off(rng_of(name + ":off"), size, hold, real[0])
    put(y, tame(x, 2.0), LEAD - pre, db(dz))
    f0, f1, fall, dec, g = boom
    trim = BOOM_TRIM.get(name.rstrip("0123456789"), 0.0)
    if trim is not None:
        put(y, unit(sub(min(d - 0.2, 6 * dec), 1.3 * f0, 1.3 * f1, fall, dec, rise=0.05, drive=2.0), 0.4), LEAD + 0.03, db(g + 2 + trim))
    if trim is None or trim < -3.0:
        put(y, low_swell(rng_of(name + ":low"), 0.9 + 2.0 * dec), LEAD + 0.02, db(g - 8))
    pools, k, spread, low, g, drive = real
    put(y, tame(breaks(r, pools, k, spread, low, 0.12 + 0.2 * spread, top or 2600.0, drive), k_), LEAD + 0.07, db(g - 4))
    for part in (grind, pour):
        if part:
            src, a, e, sp, g, at = part
            x = seg(src, a, e, sp, 0.05, 0.4 * (e - a))
            put(y, tame(lp(x, 0.8 * top if top else 1500.0, 2), k_, 0.25), LEAD + at, db(g - 3))
    if air_:
        put(y, unit(falling_air(r, air_[0]), 0.4), LEAD + 0.25, db(air_[1]))
    if tail:
        y = room(r, y, tail[0], tail[1], 1200.0)[:len(y)]
    return y


TEARS = {  # a chunk beside the player: rock, crumbling rock, a stone slab, earth, a tree
    "tear1": dict(size=1.0, hold=0.1, dz=-3, boom=(64, 34, 0.25, 0.5, 0), real=(("crack",), 6, 0.4, 1.05, 0, 11), grind=("moved", 7.35, 8.5, 1.1, -7, 0.15), pour=("sliding", 2.4, 5.4, 1.1, -9, 0.5), air_=(2.6, -11)),
    "tear2": dict(size=1.1, hold=0.11, dz=-3, boom=(58, 31, 0.3, 0.55, 0), real=(("destroy",), 7, 0.6, 1.2, 0, 12), grind=("cracking", 4.2, 5.5, 1.0, -7, 0.2), pour=("sliding", 15.4, 17.9, 1.15, -9, 0.6), air_=(2.6, -11)),
    "tear3": dict(size=0.95, hold=0.09, dz=-3, boom=(70, 38, 0.2, 0.45, -1), real=(("destroy", "crack"), 3, 0.25, 1.0, -3, 9), grind=("door", 5.6, 7.1, 1.05, -2, 0.08), pour=("slab", 7.3, 8.6, 1.2, -5, 1.2), air_=(2.4, -12)),
    "tear4": dict(size=1.2, hold=0.13, dz=-4, boom=(52, 28, 0.35, 0.7, 1), real=(("crack",), 3, 0.5, 1.3, -6, 8), grind=("cracking", 0.6, 2.6, 1.0, -2, 0.1), pour=("sliding", 20.9, 23.2, 1.2, -5, 0.4), air_=(2.8, -9)),
    "tear5": dict(size=1.05, hold=0.1, dz=-3, boom=(60, 33, 0.3, 0.5, 0), real=(("crack", "destroy"), 4, 0.5, 1.1, -3, 10), grind=("dead", 3.9, 5.2, 1.0, -3, 0.1), pour=("tree", 4.55, 5.6, 1.0, -3, 0.9), air_=(2.6, -11)),
}
RINGS = {  # the eight round the last: heavier, darker over 1.3 kHz, each from its own stone
    "ring1": dict(size=1.5, hold=0.16, dz=-2, boom=(60, 31, 0.3, 0.42, 2), real=(("crack",), 9, 0.5, 1.25, 0, 14), grind=("moved", 1.2, 3.3, 1.1, -3, 0.12), pour=("sliding", 9.2, 12.4, 1.2, -8, 0.7), top=1400.0, k_=1.7, tail=(1.6, 0.15)),
    "ring2": dict(size=1.55, hold=0.17, dz=-2, boom=(57, 30, 0.32, 0.42, 2), real=(("destroy",), 9, 0.6, 1.3, 0, 14), grind=("moved", 4.4, 6.5, 1.25, -3, 0.12), pour=("sliding", 21.0, 23.8, 1.2, -8, 0.7), top=1400.0, k_=1.7, tail=(1.6, 0.15)),
    "ring3": dict(size=1.45, hold=0.15, dz=-2, boom=(62, 32, 0.28, 0.4, 2), real=(("destroy", "crack"), 8, 0.45, 1.2, -1, 13), grind=("slab", 0.8, 2.2, 1.3, -1, 0.1), pour=("door", 2.9, 5.0, 1.1, -7, 0.8), top=1400.0, k_=1.7, tail=(1.6, 0.15)),
    "ring4": dict(size=1.6, hold=0.17, dz=-2, boom=(55, 29, 0.35, 0.45, 2), real=(("crack", "destroy"), 10, 0.7, 1.35, 0, 14), grind=("cracking", 0.6, 3.0, 1.0, -1, 0.1), pour=("dead", 6.9, 8.4, 1.15, -3, 0.5), top=1400.0, k_=1.7, tail=(1.6, 0.15)),
}
SLABS = {  # a great square of far land
    1: dict(size=1.9, hold=0.22, dz=-4, boom=(50, 27, 0.45, 0.9, 2), real=(("crack", "destroy"), 12, 0.9, 1.35, 0, 14), grind=("door", 6.4, 8.8, 1.2, -1, 0.15), pour=("sliding", 5.2, 10.7, 1.25, -5, 0.9), air_=(3.6, -10), top=1400.0, k_=1.8),
    2: dict(size=2.0, hold=0.24, dz=-4, boom=(47, 26, 0.5, 0.9, 2), real=(("destroy",), 12, 1.0, 1.4, 0, 14), grind=("moved", 8.6, 11.3, 1.35, -1, 0.15), pour=("sliding", 16.4, 21.8, 1.25, -5, 0.9), air_=(3.6, -10), top=1400.0, k_=1.8),
}


@lru_cache(None)
def raw_hit(name):
    if name in TEARS:
        return land_hit(name, 3.3, **TEARS[name])
    if name in RINGS:
        return land_hit(name, 3.8, **RINGS[name])
    return land_hit(name, 5.2, **SLABS[int(name[-1])])


def tear(name):
    return fit(name, raw_hit(name), "tear")


def ring(name):
    return fit(name, raw_hit(name), "ring")


def slab(name):
    kind, k = name[5:-1], name[-1]
    x = raw_hit(f"slab{k}")
    if kind != "near":
        x = air(rng_of(name), x, 300.0 if kind == "mid" else 900.0)[:N(6.0)]
    return fit(name, x, f"slab_{kind}")


def thud(name):
    """A chunk going 100 to 500 blocks off: a tear through that much air (each from its own material)."""
    src = {"thud1": "tear1", "thud2": "tear4", "thud3": "tear2"}[name]
    return fit(name, air(rng_of(name), raw_hit(src), 260.0)[:N(3.0)], "thud")


def ring_far():
    return fit("ring_far", air(rng_of("ring_far"), raw_hit("ring2"), 500.0)[:N(3.6)])


def drop():
    """The world lets go: the switch-off at its largest (`off`), then the land: a great crack, the mass tearing loose,
    cracking on under it."""
    r = rng_of("drop")
    y = np.zeros(N(6.2))
    x, pre = off(rng_of("drop:off"), 2.3, 0.26, ("crack", "destroy"))
    put(y, tame(x, 2.0), LEAD - pre, db(-1))
    put(y, tame(breaks(r, ("crack", "destroy"), 14, 0.9, 1.3, 0.28, 1400.0, 15.0, 0.6), 1.8), LEAD + 0.08, db(-3))
    put(y, tame(lp(seg("door", 5.4, 8.8, 1.25, 0.08, 1.4), 1200.0, 2), 1.8, 0.25), LEAD + 0.15, db(-2))
    put(y, tame(lp(seg("cracking", 0.5, 6.5, 1.0, 0.1, 3.0), 1100.0, 2), 1.8, 0.25), LEAD + 0.3, db(-3))
    put(y, unit(rumble(r, 5.6, 200.0) * curve([(0, 0), (0.5, 1), (1.5, 0.7), (5.6, 0)], N(5.6)), 0.4), LEAD + 0.1, db(-5))
    return fit("drop", room(r, y, 2.5, 0.16, 1000.0)[:len(y)])


def drop_sub():
    y = np.zeros(N(5.6))
    put(y, sub(5.0, 80.0, 40.0, 0.5, 1.5, rise=0.06, drive=2.2, hold=0.15), LEAD + 0.02, 1.0)
    put(y, sub(4.0, 36.0, 26.0, 0.8, 1.2, rise=0.5, drive=1.2), LEAD + 0.9, 0.5)      # (the world sagging after it)
    return fit("drop_sub", y)


def last():
    """The eighth: the heaviest tear, everything in it, its tail ringing out in the void."""
    r = rng_of("last")
    y = np.zeros(N(6.0))
    x, pre = off(rng_of("last:off"), 2.5, 0.3, ("crack", "destroy"))
    put(y, tame(x, 2.0), LEAD - pre, db(-1))
    put(y, tame(breaks(r, ("crack", "destroy"), 16, 1.0, 1.35, 0.3, 1400.0, 16.0, 0.65), 1.8), LEAD + 0.08, db(-3))
    put(y, tame(lp(seg("cracking", 6.0, 9.4, 1.35, 0.08, 1.4), 1200.0, 2), 1.8, 0.25), LEAD + 0.12, db(-1))
    put(y, tame(lp(seg("moved", 2.6, 5.4, 1.4, 0.1, 1.2), 1200.0, 2), 1.8, 0.25), LEAD + 0.7, db(-5))
    put(y, tame(lp(seg("sliding", 22.4, 27.0, 1.3, 0.3, 2.5), 1000.0, 2), 1.8, 0.25), LEAD + 1.0, db(-7))
    put(y, unit(falling_air(r, 4.0), 0.4), LEAD + 0.4, db(-9))
    return fit("last", room(r, y, 3.2, 0.22, 900.0)[:len(y)] * curve([(0, 1), (2.6, 1), (4.6, 0.25), (6.0, 0.0)], len(y)))


def last_sub():
    y = np.zeros(N(4.8))
    put(y, sub(4.6, 74.0, 37.0, 0.6, 1.05, rise=0.06, drive=2.4, hold=0.25), LEAD + 0.02, 1.0)
    put(y, sub(3.0, 33.0, 24.0, 0.8, 0.8, rise=0.6, drive=1.2), LEAD + 1.2, 0.4)
    return fit("last_sub", y)


def last_far():
    x = last()
    m = min(len(x), N(4.8))
    return fit("last_far", air(rng_of("last_far"), x[:m] + 0.7 * last_sub()[:m], 700.0)[:N(6.4)])


def horizon():
    """The far land going: a low rumble rolling in, far collapses in it, nearer each time."""
    r = rng_of("horizon")
    d = HORIZON_LEN
    n = N(d)
    y = unit(rumble(r, d, 180.0), 1.0) * curve([(0, 0), (1.2, 0.5), (0.7 * d, 1.0), (d - 1.5, 0.9), (d, 0)], n) * wander(r, n, 0.7, 3.0)
    for k, t in enumerate(np.linspace(0.5, d - 2.2, 6) + r.uniform(-0.2, 0.2, 6)):
        a = float(r.uniform(0.3, 20.0))
        x = air(r, seg("sliding", a, a + 2.0, 1.3, 0.3, 1.0), 900.0 - 110.0 * k)
        put(y, unit(x, 0.4), t, db(-7.0 + 1.2 * k))
    if VOICE == 2:
        y = glitches(rng_of("horizon:glitch"), y, curve([(0, 0.2), (d, 0.6)], n), 0.6)
    return fit("horizon", y)


def land():
    """The chunks going that have no cue of their own: the land sliding and breaking a long way off, then nearer and
    nearer: louder, wider, more of it, in surges."""
    r = rng_of("land")
    d = LAND_LEN
    n = N(d)
    up = curve([(0, 0), (1.0, 0.15), (0.7 * d, 1.0), (d - 2.6, 1.0), (d - 1.0, 0.45), (d, 0)], n)
    y = unit(rumble(r, d, 220.0), 1.0) * (0.35 + 0.65 * up) * wander(r, n, 0.5, 3.5) * db(-2)
    s = speed(rec("sliding"), DEEP["sliding"])
    x = np.concatenate([s, s[::-1]])[N(1.0):N(1.0) + n] if len(s) * 2 > n + N(1.0) else np.resize(s, n)
    u = up ** 1.5
    y += tame(lp(x, 500.0, 2) * (1 - u) + lp(x, 1500.0, 2) * u, 2.2, 1.0) * up ** 2 * wander(r, n, 0.6, 4.0) * db(-4)
    m = seg("moved", 0.3, 11.3, 1.15, 0.5, 2.0)
    put(y, tame(lp(m, 1500.0, 2), 2.2, 1.0) * curve([(0, 0), (4, 0.6), (9, 1.0), (len(m) / SR, 0.0)], len(m)) * wander(r, len(m), 0.6, 3.0), max(d - len(m) / SR - 0.4, 0.0), db(-8))
    y = y * (0.12 + 0.88 * up)
    if VOICE == 2:
        y = glitches(rng_of("land:glitch"), y, up)
    return fit("land", y)


def glitches(r, y, up, amount=1.0):
    """The world's sound failing while it falls: the bed itself drops out for an instant or is caught and repeated,
    and light glitches of rock (no lows) cut across it, singly and in quick runs; more of them as it closes in
    (`up`). Plainly there, over the bed, never a beat (`amount`: how much of it)."""
    n = len(y)
    d = n / SR
    lvl = loudest(y, 1.0)
    t = 0.8
    while t < d - 1.2:
        k = float(np.interp(t, T(n)[::2048], up[::2048]))
        pick = r.uniform()
        if pick < 0.28:                                        # (the bed caught: a stretch of it repeated, crushed more each time)
            L = N(float(r.uniform(0.025, 0.06)))
            i, reps = N(t), int(r.integers(3, 7))
            g = fade(y[i:i + L].copy(), 0.002, 0.002)
            for j in range(1, reps + 1):
                seg_ = y[i + j * L:i + (j + 1) * L]
                seg_[:] = 1.4 * crush(g, 4 + 3 * j, 6)[:len(seg_)]
        elif pick < 0.45:                                      # (a dropout: nothing for an instant, hard)
            i, L = N(t), N(float(r.uniform(0.03, 0.07)))
            y[i:i + L] *= np.concatenate([np.linspace(1, 0.0, 24), np.zeros(L - 48), np.linspace(0.0, 1, 24)])
        else:                                                  # (light glitches over it: one, or a quick run of them)
            run = 1 if r.uniform() < 0.5 else int(r.integers(2, 5))
            tt = t
            for _ in range(run):
                g = gesture(r, OFF_GEST[int(r.integers(len(OFF_GEST)))], float(r.uniform(0.014, 0.034)), int(r.integers(3, 10)), 6, "rock", 3200.0)
                put(y, hp(g, 280.0, 2)[:N(0.2)], tt, amount * lvl * db(float(r.uniform(-4.0, 3.0))))
                tt += float(r.uniform(0.06, 0.16))
        t += float(r.uniform(0.14, 0.6)) * (1.5 - 0.9 * k) / amount
    return y


def sky(name):
    """A plate of the sky overhead: a sheet's switch-off (lighter, glass in it), then a great thin sheet cracking across (real panes, two
    octaves down: no tinkle left), sliding (a stone slab's scrape) and falling past, hollow."""
    r = rng_of(name)
    k = int(name[-1])
    y = np.zeros(N(3.2))
    x, pre = off(rng_of(name + ":off"), 0.8, 0.08, ("pane",), glass=True)
    put(y, tame(x, 2.0), LEAD - pre, db(-7))
    pool = grains("pane", 0.5, 0.35)
    b = np.zeros(N(1.6))
    for t in np.sort(r.uniform(0.0, 0.5, 4 + k)):
        put(b, speed(pool[int(r.integers(len(pool)))], r.uniform(3.2, 4.4)), t, r.uniform(0.6, 1.0))
    put(y, tame(lp(b, 1800.0, 2)), LEAD + 0.06, db(-2))
    a = (7.25, 0.75, 2.3)[k - 1]
    put(y, tame(lp(seg("slab", a, a + 1.2, 1.5 + 0.1 * k, 0.05, 0.6), 1500.0, 2), 2.2, 0.25), LEAD + 0.2, db(-4))
    x = falling_air(r, 2.6, 110.0, 900.0)
    dl = N(0.0035 + 0.001 * k)
    x[dl:] += 0.7 * x[:-dl]                                    # (a sheet's hollow)
    put(y, unit(x, 0.4), LEAD + 0.3, db(-4))
    put(y, low_swell(rng_of(name + ":low"), 1.6), LEAD + 0.35, db(-9))
    return fit(name, y, "sky")


# ================================================================================================  the void, and the way back
def hold():
    """One chunk left: almost nothing. A very low room (a real rumble under 70 Hz), its air barely there, and twice, a long way off, another
    world going out; then a breath in before the world comes back."""
    r = rng_of("hold")
    n = N(HOLD_LEN)
    low = rng_of("hold:low")
    y = unit(lp(rumble(low, n / SR, 90.0)[:n], 70.0, 2), 1.0) * wander(low, n, 0.3, 2.0) * 0.77 * db(-4)      # (the room: a real rumble's lowest, barely moving)
    w = rec("water")
    y += unit(bp(w[N(2.0):N(2.0) + n], 70.0, 260.0), 1.0) * wander(r, n, 0.4, 3.0) * db(-12)
    for at, src, g in ((HOLD_LEAD + 1.3, "ring4", -1.0), (HOLD_LEAD + 3.0, "ring1", -3.0)):
        put(y, unit(air(r, raw_hit(src), 1700.0)[:N(3.2)], 0.4), at, db(g))
    back = UL_RELOAD - (UL_T1 - HOLD_LEAD)                     # (the reload, in the file)
    y *= curve([(0, 0), (HOLD_LEAD + 0.4, 1.0), (back - 1.0, 1.0), (back, 2.0), (back + 0.25, 1.2), (n / SR, 0.0)], n)
    return fit("hold", y)


def seat(r, far, heavy_=1.0, rv=None, boom=False):
    """Something arriving: its switch-on (`on`), then rock seating on rock (a real slab coming down, a real break) and a
    thump; `far` 0 beside the player to 1 at the horizon (smaller, darker)."""
    y = np.zeros(N(1.6))
    s = int(r.integers(0, 3))
    put(y, unit(on(rv, s)), 0.0, db(-5))
    a = (0.80, 7.80)[int(r.integers(0, 2))]
    put(y, tame(lp(seg("slab", a, a + 0.5, 1.25 * heavy_, 0.004, 0.3), 2000.0, 1), 1.5), 0.11, db(-4))
    put(y, tame(breaks(r, ("destroy",), 3, 0.12, 1.25 * heavy_, 0.04, 2000.0, 10.0), 1.5), 0.12, db(-8))
    if boom:
        put(y, unit(sub(0.9, 96.0 / heavy_, 52.0 / heavy_, 0.12, 0.22 * heavy_, rise=0.02, drive=2.2, hold=0.05), 0.4), 0.11, db(0))
    else:
        put(y, low_swell(r, 0.9), 0.11, db(0))
        put(y, heavy(r, 0.8 * heavy_, 800.0), 0.105, db(-1))
    return air(r, y, 60.0 + 1100.0 * far)[:N(2.2)] if far > 0.05 else y


def reload():
    """The world coming back as a wave from the middle outward. The turn (something heavy takes hold: it breaks the
    hold); the first plates coming up fast right overhead (one great sheet of air, swelling) and seated hard at
    `UL_BACK0`, the heaviest; a beat with nothing (`UL_BACK_GAP`); then the wave running out: every ring's plates up
    (a shorter sheet of air) and seated on `back_at`, each further off, smaller and darker, sooner after the last, out
    to the horizon by the reload's end; under all of it the world's air coming back (a real rush, opening)."""
    r = rng_of("reload")
    n = N(RELOAD_LEN)
    y = np.zeros(n)
    put(y, heavy(rng_of("reload:turn"), 0.8, 700.0), LEAD - 0.004, db(-2))            # (the turn)
    pool = grains("pane", 0.5, 0.35)

    def rise(i, at, d, g):
        """A ring's plates coming up: a real rush turned round (it swells and is cut by the seat), `d` long, ending `at`."""
        x = falling_air(rng_of(f"reload:rise{i}"), d, 110.0, 900.0)[::-1]
        dl = N(0.004)
        x[dl:] += 0.7 * x[:-dl]                                # (a sheet's hollow)
        put(y, unit(x, min(0.4, d)), at - d, g)
        q = lp(speed(pool[int(r.integers(len(pool)))], float(r.uniform(3.0, 4.2))), 1600.0, 2)[::-1]   # (the sky's own material, turned round)
        put(y, unit(q, 0.1), at - len(q) / SR, 0.5 * g)

    # the middle: up from right under, and home
    rise(0, LEAD + UL_BACK0 - 0.02, UL_BACK0 - 0.12, db(3))
    put(y, unit(seat(r, 0.0, 1.35, rng_of("reload:on0")), 0.2), LEAD + UL_BACK0 - 0.11, db(3))
    # the wave: ring after ring outward
    rings = (2.55, 4.2, 6.5, 9.5, 13.5, 19.0, 27.0, 39.0, 57.0, 85.0, 135.0, 260.0)
    k = len(rings)
    for i, d in enumerate(rings):
        u = i / (k - 1)
        at = LEAD + back_at(d)
        rise(i + 1, at - 0.02, 0.7 - 0.25 * u, db(-1.0 - 9.0 * u))
        put(y, unit(seat(r, 0.06 + 0.84 * u, 1.15 - 0.3 * u, rng_of(f"reload:on{i + 1}")), 0.2), at - 0.11, db(-1.0 - 8.0 * u ** 0.7))
    w = rec("water")[N(1.0):N(1.0) + n]
    u = curve([(0, 0), (LEAD + UL_BACK0, 0.15), (LEAD + UL_RELOAD_LEN, 1.0), (n / SR, 1.0)], n)
    wind = (bp(w, 90.0, 400.0) * (1 - u) + bp(w, 150.0, 1400.0) * u) * (0.2 + 0.8 * u) * wander(r, n, 0.8, 2.5)
    y += unit(wind, 0.4) * db(-9) + unit(rumble(r, n / SR, 200.0), 1.0) * (0.2 + 0.8 * u) * db(-10)
    return fit("reload", tame(y, 1.6, 0.2))                    # (its spikes rounded: the whole of it is heard)


def finale_times():
    """When the finale's twelve beats land: the scan's gaps the other way round (each longer than the last), from
    the wave's start (`UL_FIN_GO`) to the seating (`SEAT_AT`), in the file's own seconds."""
    n = BEATS
    a = UL_FIN_RUN * (1 - SCAN_Q) / (1 - SCAN_Q ** n)
    out, t = [], UL_FIN_GO - FINALE_AT + FINALE_LEAD
    for k in range(n):
        t += a * SCAN_Q ** (n - 1 - k)
        out.append(t)
    return out


def finale():
    """The world seating itself: the wave's air swelling in from the horizon and, in it, the land's breaks turned
    round (each a real break played backwards: things arriving, drawn up out of nothing), sooner and sooner, nearer
    and nearer, all of it gathered into the seating (`seat`) and cut as it hits. The struck and pressure voices keep
    the scan's beats run back in (`pulse`, `under`)."""
    r = rng_of("finale")
    n = N(FINALE_LEN)
    times = finale_times()
    hit = times[-1]
    y = np.zeros(n)
    if VOICE == 2:
        pool = grains("crack") + grains("destroy")
        t0 = times[0]
        k, tk = 0, t0
        while tk < hit - 0.12:                                  # (arrivals, the gaps closing as it comes in)
            u = (tk - t0) / (hit - t0)
            g = speed(pool[int(r.integers(len(pool)))], float(r.uniform(1.6, 2.6)) * (1.0 + 0.6 * u))[::-1]
            g = hp(lp(g * (T(len(g)) / (len(g) / SR)) ** 2, 1200.0 + 1400.0 * u, 2), 150.0, 2)
            put(y, unit(g, 0.05), tk - len(g) / SR, db(-12.0 + 10.0 * u) * float(r.uniform(0.7, 1.0)))
            tk += (0.5 - 0.38 * u) * float(r.uniform(0.8, 1.2))
            k += 1
        pour = lp(seg("sliding", 11.0, 11.0 + (hit - t0) / 1.2, 1.2, 0.05, 0.05)[::-1], 1400.0, 2)
        put(y, tame(pour, 2.0, 0.25) * (T(len(pour)) / (len(pour) / SR)) ** 1.5, hit - len(pour) / SR, db(-4))
        y = room(r, y, 0.6, 0.12, 2500.0)[:n] + 2.2 * LOW_VOICE * under(n, times, 0.0, rng_of("finale:under"), 0.0)
    else:
        for k, tk in enumerate(times[:-1]):                         # (the twelfth beat is the seating itself)
            u = k / (BEATS - 1)
            x, pre = pulse(k, u, min(0.3, 0.7 * (times[k + 1] - tk)))
            put(y, x, tk - pre, db(-5.0 + 5.0 * u))
        y = room(r, y, 0.6, 0.12, 2500.0)[:n] + 2.2 * under(n, times, 0.0, rng_of("finale:under"))
    w = rec("water")[N(4.0):N(4.0) + n]
    u = np.clip(T(n) / hit, 0.0, 1.2)
    wave_ = (bp(w, 300.0, 1700.0) * np.clip(1 - u, 0, 1) + bp(w, 120.0, 600.0) * np.clip(u, 0, 1)) * curve([(0, 0.0), (0.3, 0.3), (hit, 1.0), (hit + 0.2, 0.0)], n)
    y += unit(wave_, 0.3) * loudest(y) * db(-1 if VOICE == 2 else -3)
    y[N(hit - 0.05):] *= np.exp(-T(n - N(hit - 0.05)) / 0.03)      # (the seating takes over)
    return fit("finale", y)


def resolved():
    """The twelfth beat, resolved: what every beat before it was cut short of. The sound, and how far in its blow is.
    Struck: the heaviest bodies, their ring let run. Glitch: the stutter opening out into the land's sound, whole.
    Pressure: the deepest thump and the air let out after it."""
    if VOICE == 1:
        y = np.zeros(N(1.4))
        put(y, lay(PULSES[BEATS - 1], 2200.0), 0.0, 1.0)
        put(y, knock(70.0, 40.0, 0.16), 0.0, 2.2)
        return tame(y, 2.0, 0.05), PRE
    r = rng_of("resolved")
    if VOICE == 2:
        g = hp(rock_grain(r, 0.6), 200.0, 2)
        whole = g[N(0.07):] * np.exp(-T(len(g) - N(0.07)) / 0.2)
        return unit(np.concatenate([stutter(g, (0.03, 0.045, 0.07), (1.0, 1.0, 1.0), (16, 8, 3), 6), lp(whole, 2400.0, 2)]), 0.1), 0.0015
    y = np.zeros(N(1.4))
    put(y, sub(0.5, 76.0, 38.0, 0.03, 0.12, rise=0.006, drive=2.0), 0.03, 1.0)
    put(y, puff(r, 0.03, 0.26, 90.0, 800.0), 0.0, db(-8))
    return unit(y, 0.05), 0.03


def fin_seat_raw():
    r = rng_of("seat")
    y = np.zeros(N(SEAT_LEN))
    put(y, tame(lp(seg("slab", 0.80, 1.6, 1.5, 0.004, 0.4), 1400.0, 2), 1.5), LEAD, db(-3))
    put(y, tame(breaks(r, ("destroy", "crack"), 9, 0.3, 1.4, 0.06, 1400.0, 15.0, 0.6), 1.5), LEAD + 0.01, db(-5))
    put(y, tame(lp(seg("moved", 9.4, 10.55, 1.3, 0.01, 0.6), 1200.0, 2), 1.5, 0.25), LEAD + 0.05, db(-2))
    x, pre = resolved()
    put(y, tame(x, 2.0), LEAD - pre, db(-4))
    put(y, heavy(rng_of("seat:heavy"), 1.15), LEAD - 0.004, db(3))
    return room(r, y, 1.4, 0.14, 1400.0)[:len(y)]




def fin_seat():
    """The last hit: rock seating on rock at its heaviest, the last beat resolved over it (`resolved`); a short clean
    tail. The chime on it is a file of its own (`fulcrum`)."""
    x = fit("seat", fade(fin_seat_raw(), 0, 0.4))
    return x * min(1.0, db(ceil_of("seat") - 0.2) / np.abs(x).max())


# The sound at the very end (`DONE`): 0 the chime clean and whole, an octave over the scan's, ringing long; 1 the same
# blooming upward, its notes coming in one after another; 2 real: thick glass struck; 3 drawn in backwards, then let
# go; 4 and 5 two more with notes; 6 to 10 play no note (`done_real`: the lock, signal restored, the read-out, the
# surge, power returning). The mod's is 8, the read-out; the others are for listening (`--done N --scratch DIR`).
DONE = 8
DONES = {0: "the chime clean and whole, an octave up, ringing long", 1: "the chime blooming upward, its notes one after another",
         2: "real: thick glass struck, slowed", 3: "the chime drawn in backwards, then let go",
         4: "the glitch undone: three catches, each cleaner, then a full chord opening upward and ringing on",
         5: "a deep warm swell and one high clear note over it",
         6: "the lock: the glitch catching three times, each cleaner, then one clean heavy stone set down, its real ring let run",
         7: "the signal restored: the glitch at its busiest for half a second, cut dead, then calm open air",
         8: "the last scan's own sound: the air of the wall racing out (waterfall and stone rushing, its pitch falling as it goes), a read-out ticking once a chunk it passes until it is one rising zip",
         9: "the surge: the burst at the aimed block (real weight, rock, a wall of air let go at once), then the wall's roar racing away to the horizon, darker as it goes",
         10: "power returning: a heavy breaker thrown, then the world's own sound opening from dark and narrow to whole, the glitch catching less and less until it is gone"}


def vary(x, rho, at=0.0):
    """`x` from `at` s played at a speed changing sample by sample (`rho`: 1 as recorded, under 1 slower and lower)."""
    i = N(at) + np.cumsum(rho)
    assert i[-1] < len(x) - 2, "the recording runs out"
    return np.interp(i, np.arange(len(x)), x)


def moving_air(rho, water_at, stone_at, top, top_far=None, low=90.0):
    """The air of the wall of light: the waterfall whole (never a narrow band) and stone rushing (the sliding recording
    at its `DEEP` speed) laid together, both carried by the movement (`rho`: their pitch, a real Doppler), what is
    over `top` Hz gone, darkening to `top_far` as it goes if given."""
    n = len(rho)
    u = np.linspace(0.0, 1.0, n)

    def shape(x):
        x = hp(x, low, 2)
        return lp(x, top, 2) if top_far is None else lp(x, top, 2) * (1 - u) + lp(x, top_far, 2) * u

    w = unit(shape(vary(rec("water"), rho, water_at)), 0.2)
    s = unit(shape(vary(rec("sliding"), rho / DEEP["sliding"], stone_at)), 0.2)
    return w + s


def passing_rho(n, hi, lo):
    """Pitch as the wall passes: `hi` coming, `lo` going, the turn 0.1 s in."""
    return lo + (hi - lo) * 0.5 * (1.0 - np.tanh((T(n) - 0.1) / 0.06))


def tail_of(y, at):
    """The roll away under an end sound (`y`), from `at` seconds into it to its end, at a level set by the sound's own."""
    n = len(y)
    d = n / SR - at - 0.02
    t = np.zeros(n)
    put(t, roll_away(rng_of("done:tail"), d), at, 1.0)
    return t * loudest(y, 0.3) / (loudest(t, 0.4) + 1e-12) * db(-7)


def done_real(r, n):
    """The end's sounds that play no note (`DONE` 6 to 10): made of the land's own sound and the glitch voice."""
    y = np.zeros(n)
    w = rec("water")
    span = math.log(1.0 + 1200.0 / SWP_A) / SWP_K               # the front's time out to 1200 blocks
    if DONE == 9:
        # the surge: the column of light and the burst on the land (real weight, rock breaking low, a wall of air let
        # go at once), then the wall's roar racing away to the horizon, darker and further as it goes
        m = N(span + 1.3)
        x = w[N(8.0):N(8.0) + m]
        u = np.clip(T(m) / span, 0.0, 1.0)
        burst = bp(x, 60.0, 1500.0) * curve([(0, 0.0), (0.012, 1.0), (0.22, 0.5), (0.8, 0.14), (span + 1.3, 0.0)], m)
        put(y, unit(burst, 0.2), LEAD, 2.0)
        put(y, heavy(rng_of("done:heavy"), 1.4), LEAD - 0.004, 1.5)
        put(y, tame(breaks(rng_of("done:breaks"), ("destroy", "crack"), 7, 0.25, 1.7, 0.05, 1500.0, 14.0), 1.5), LEAD + 0.012, 0.8)
        put(y, low_swell(rng_of("done:low"), 1.8), LEAD, 1.8)
        x2 = w[::-1][N(1.0):N(1.0) + m]
        roar = np.zeros(m)
        centres = np.geomspace(1700.0, 170.0, 8)                # (falling: it is going away)
        for k, fc in enumerate(centres):
            roar += bp(x2, fc / 1.4, fc * 1.4) * np.exp(-0.5 * ((u * (len(centres) - 1) - k) / 1.1) ** 2)
        roar *= curve([(0, 0.0), (0.06, 0.8), (0.45 * span, 1.0), (span, 0.5), (span + 1.3, 0.0)], m) * wander(r, m, 1.5, 1.5)
        put(y, unit(roar, 0.3), LEAD, 1.7)
        rm = rumble(rng_of("done:rumble"), m / SR + 0.05, 200.0)[:m] * curve([(0, 0.2), (0.3 * span, 1.0), (span, 0.7), (span + 1.3, 0.0)], m)
        put(y, unit(rm, 0.4), LEAD, 1.4)
        y = tame(room(r, y, 1.8, 0.2, 2400.0)[:n], 1.3, 0.08)   # (its spikes rounded: it is heard at its level)
        return fit("done", fade(y + tail_of(y, LEAD + 0.55 * span), 0.0, 1.5))
    if DONE == 10:
        # power returning: a heavy breaker thrown (real bodies struck), then the world's own sound (its air, its
        # rumble) opening from dark and narrow to whole as the front runs out, the glitch catching less and less
        m = N(span + 1.6)
        put(y, lp(body(*KNOCKS[0], 2.0), 1800.0, 2), LEAD - PRE * 2.0, 0.8)
        put(y, heavy(rng_of("done:heavy"), 1.3), LEAD + 0.03, 1.5)
        put(y, lp(body(*RINGS_[0], 1.7), 2000.0, 2), LEAD + 0.034 - PRE * 1.7, 0.6)
        x = w[N(5.0):N(5.0) + m]
        u = np.clip(T(m) / span, 0.0, 1.0)
        opening_ = np.zeros(m)
        centres = np.geomspace(110.0, 3200.0, 9)
        for k, fc in enumerate(centres):
            opening_ += bp(x, fc / 1.3, fc * 1.3) * sm(np.clip(u * (len(centres) + 1) - k, 0.0, 1.0)) * (1.0 if k < 3 else 0.8)
        opening_ *= curve([(0, 0.12), (span, 1.0), (span + 0.5, 0.75), (span + 1.6, 0.0)], m) * wander(r, m, 0.8, 1.5)
        put(y, unit(opening_, 0.4), LEAD, 1.8)
        rm = rumble(rng_of("done:rumble"), m / SR + 0.05, 220.0)[:m] * curve([(0, 0.3), (span, 1.0), (span + 1.6, 0.0)], m)
        put(y, unit(rm, 0.4), LEAD, 0.8)
        tt, i = LEAD + 0.14, 0
        while tt < LEAD + 0.8 * span:
            uu = (tt - LEAD) / span
            g = gesture(rng_of(f"done:let{i}"), OFF_GEST[i % len(OFF_GEST)], float(r.uniform(0.012, 0.028)), int(14 - 10 * uu), 6, "rock", 3000.0)
            put(y, hp(g, 250.0, 2)[:N(0.08)], tt, 0.9 * (1.0 - uu))
            tt += float(r.uniform(0.04, 0.09)) * (1.0 + 5.0 * uu * uu)
            i += 1
        y = tame(room(r, y, 1.6, 0.18, 2800.0)[:n], 1.3, 0.08)
        return fit("done", fade(y + tail_of(y, LEAD + 0.7 * span), 0.0, 1.5))
    if DONE == 6:
        for i, (at, m, lv) in enumerate(((0.0, 12, 0.4), (0.09, 7, 0.55), (0.17, 3, 0.75))):
            g = gesture(rng_of(f"done:catch{i}"), ("tight", "rise", "whole")[i], 0.022, m, 6, "rock", 3000.0)
            put(y, hp(g, 250.0, 2)[:N(0.08)], LEAD + at, lv)
        hit = LEAD + 0.27
        put(y, heavy(rng_of("done:heavy"), 1.3), hit - 0.004, 2.2)
        put(y, lp(body(*RINGS_[0], 1.5), 2800.0, 2), hit - PRE * 1.5, 1.0)
        put(y, lp(body(*KNOCKS[0], 1.8), 2000.0, 2), hit - PRE * 1.8, 0.7)
        y = room(r, y, 1.6, 0.2, 2200.0)[:n]
        return fit("done", fade(y + tail_of(y, hit + 0.3), 0.0, 1.5))
    if DONE == 7:
        # the signal restored: the glitch at its busiest for half a second, cut dead, and the world's air there, calm
        tt, i = LEAD, 0
        while tt < LEAD + 0.5:
            g = gesture(rng_of(f"done:burst{i}"), OFF_GEST[i % len(OFF_GEST)], float(r.uniform(0.012, 0.03)), int(r.integers(6, 16)), 5, "rock", 3200.0)
            put(y, hp(g, 300.0, 2)[:N(0.07)], tt, 0.5 + 0.9 * (tt - LEAD))
            tt += float(r.uniform(0.02, 0.05))
            i += 1
        cut = N(LEAD + 0.5)
        y[cut:] = 0.0
        m = n - cut - N(0.06)
        x = w[N(6.0):N(6.0) + m]
        calm = bp(x, 250.0, 1800.0) * curve([(0, 0.0), (0.25, 1.0), (1.0, 0.7), (m / SR, 0.0)], m) * wander(r, m, 0.7, 2.0)
        put(y, unit(calm, 0.4), LEAD + 0.56, 0.35)
        put(y, heavy(rng_of("done:heavy"), 1.2), LEAD + 0.5, 1.6)      # (the cut lands on something heavy)
        return fit("done", fade(y + tail_of(y, LEAD + 0.9), 0.0, 1.5))
    # 8: the last scan's own sound, locked to its front (`SWP_A`, `SWP_K`): the air of the wall racing out (`moving_air`,
    # its pitch falling as it goes away), and a read-out ticking once for every chunk the front passes, quicker and
    # quicker until it is one rising zip, going off into the distance; real weight as it leaves, the roll away after it.
    m = N(span + 0.9)
    x = w[N(8.0):N(8.0) + m]
    t = T(m)
    rho = np.interp(t, [0, 0.3 * span, span, span + 0.9], [1.35, 1.05, 0.6, 0.55])
    rush = moving_air(rho, 2.0, 4.0, 1800.0, 620.0)
    rush = rush * curve([(0, 0.0), (0.03, 1.0), (0.6 * span, 0.9), (span, 0.5), (span + 0.9, 0.0)], m) * wander(rng_of("done:air"), m, 2.0, 1.5)
    put(y, unit(rush, 0.2), LEAD, 1.3)
    body_ = bp(x, 70.0, 420.0) * curve([(0, 0.0), (0.05, 1.0), (0.5, 0.6), (span, 0.2), (span + 0.9, 0.0)], m)
    put(y, unit(body_, 0.2), LEAD, 0.8)                            # (the rush's own body, low and wide)
    put(y, heavy(rng_of("done:heavy"), 1.25), LEAD - 0.004, 1.5)   # (it leaves on real weight)
    read = np.zeros(m)
    k, last = 1, -1.0
    tick = hp(gesture(rng_of("done:tick"), "whole", 0.006, 3, 7, "rock", 3600.0), 500.0, 2)[:N(0.022)]
    tick = fade(tick, 0.0005, 0.008)
    while True:                                                  # (one tick a chunk the front passes)
        tk = math.log(1.0 + 16.0 * k / SWP_A) / SWP_K
        if tk > span:
            break
        if tk - last >= 0.004:
            far = tk / span
            put(read, speed(tick, 1.0 / (1.0 + 0.9 * far)), tk, (1.0 - 0.6 * far) * float(r.uniform(0.75, 1.0)))
            last = tk
        k += 1
    put(y, unit(lp(read, 5200.0, 2), 0.2), LEAD, 1.1)
    y = tame(room(r, y, 1.5, 0.18, 3000.0)[:n], 1.7, 0.1)        # (its spikes rounded: it is heard at its level)
    return fit("done", fade(y + tail_of(y, LEAD + span * 0.6), 0.0, 1.5))


def done():
    """The world checks out (`DONE_AT`, `LEAD` into the file): the end's own sound (`DONE`), then the roll away."""
    global CHIME
    r = rng_of("done")
    n = N(DONE_LEN)
    notes = ((392.0, 1.0, 1.1, 0.0), (587.33, 0.6, 0.9, 0.07), (196.0, 0.7, 0.8, 0.0), (784.0, 0.3, 0.7, 0.14), (98.0, 0.35, 0.6, 0.0))
    if DONE in (6, 7, 8, 9, 10):
        return done_real(r, n)
    if DONE == 4:
        # (its own chord, with the third the scan's chime never had: G, B, D, G and a high D, opening upward)
        at = LEAD + 0.24
        chord = ((196.0, 0.8, 1.6, 0.0), (246.94, 0.55, 1.5, 0.05), (293.66, 0.7, 1.5, 0.1), (392.0, 0.9, 1.7, 0.16), (587.33, 0.45, 1.4, 0.24), (98.0, 0.5, 1.2, 0.0))
        y = np.zeros(n)
        for f, g, dec, late_ in chord:
            y += tone(f, at + late_, n, 0.035, dec) * g * 0.3
        y = lp(y, 5200.0, 2)
        g0 = y[N(at):N(at + 0.05)].copy()
        for back, m, lv in ((0.24, 16, 0.45), (0.16, 9, 0.6), (0.08, 4, 0.8)):   # (the catches, each cleaner: the glitch letting go)
            put(y, lp(crush(fade(g0, 0.001, 0.006), m, 6), 2600.0, 4), at - back, lv)
    elif DONE == 5:
        y = np.zeros(n)
        for f, g, dec in ((98.0, 1.0, 1.6), (146.83, 0.6, 1.5), (196.0, 0.5, 1.4)):
            y += tone(f, LEAD, n, 0.25, dec) * g * 0.3
        y += tone(784.0, LEAD + 0.3, n, 0.02, 1.3) * 0.16 + tone(1174.66, LEAD + 0.3, n, 0.02, 0.9) * 0.05
        y = lp(y, 5200.0, 2)
    elif DONE == 2:
        was, CHIME = CHIME, 3
        y = glass_chime(n, LEAD) * 2.2
        CHIME = was
    else:
        y = np.zeros(n)
        for f, g, dec, late_ in notes:
            y += tone(f, LEAD + (late_ if DONE == 1 else 0.0), n, 0.03 if DONE != 1 else 0.02, dec) * g * 0.3
        y = lp(y, 5200.0, 2)
        if DONE == 3:
            back = y[N(LEAD):N(LEAD + 0.5)][::-1] * (T(N(0.5)) / 0.5) ** 2 * 0.6
            y = np.concatenate([np.zeros(N(LEAD)), back, y[N(LEAD):]])[:n]
    y = in_ping_room(y)
    w = rec("water")[N(9.0):N(9.0) + n]
    u = np.clip(T(n) / 0.9, 0.0, 1.0)
    breath = (bp(w, 140.0, 700.0) * (1 - u) + bp(w, 300.0, 1500.0) * u) * curve([(0, 0.0), (LEAD + 0.05, 1.0), (LEAD + 0.5, 0.5), (LEAD + 1.1, 0.0)], n)
    y = y + unit(breath, 0.3) * loudest(y) * db(-7)
    put(y, knock(84.0, 46.0, 0.14), LEAD - 0.005, 0.9 * loudest(y, 0.1))
    return fit("done", fade(y, 0.0, 0.8))


def passing():
    """The wall of light reaching the player (`PASS_LEAD` into the file: cued for where they stand, by the front's
    law): its air drawn up to them and going by; half a second on their own land slams back on (a switch-on, something
    heavy set down, a slab seating) and its pillar is let go, drawn up into the sky. All real air and stone."""
    r = rng_of("pass")
    n = N(PASS_LEN)
    y = np.zeros(n)
    w = rec("water")
    a = falling_air(rng_of("pass:in"), PASS_LEAD + 0.04, 120.0, 1200.0)[::-1]
    put(y, unit(a, 0.2), 0.0, 0.7)
    m = N(0.9)
    x = w[N(12.0):N(12.0) + m]
    by = moving_air(passing_rho(m, 1.4, 0.75), 6.0, 9.0, 1900.0) * curve([(0, 0.0), (0.03, 1.0), (0.2, 0.45), (0.9, 0.0)], m)
    put(y, unit(by, 0.2), PASS_LEAD - 0.03, 1.9)
    put(y, unit(bp(x, 60.0, 300.0) * curve([(0, 0.0), (0.05, 1.0), (0.5, 0.0), (0.9, 0.0)], m), 0.2), PASS_LEAD - 0.03, 0.6)
    slam = PASS_LEAD + 0.5
    put(y, unit(on(rng_of("pass:on"), 1), 0.05), slam - 0.085, 0.55)
    put(y, heavy(rng_of("pass:heavy"), 1.0, 800.0), slam - 0.004, 1.0)
    put(y, tame(lp(seg("slab", 0.80, 1.3, 1.3, 0.004, 0.3), 1800.0, 1), 1.5), slam, 0.5)
    put(y, low_swell(rng_of("pass:low"), 1.0), slam, 0.7)
    m = N(0.85)
    up = moving_air(np.interp(T(m), [0, 0.85], [0.8, 1.6]), 10.0, 14.0, 2000.0, low=110.0) * curve([(0, 0.0), (0.04, 1.0), (0.4, 0.5), (0.85, 0.0)], m)
    put(y, unit(up, 0.2), slam + 0.02, 1.1)
    y = room(r, y, 1.2, 0.15, 2400.0)[:n]
    return fit("pass", fade(tame(y, 1.35, 0.08), 0.0, 0.6))


# The chime on the seat, as the inward wave closes on the aimed block (`FULCRUM`); the others are built for listening
# (`--fulcrum N --scratch DIR`). All in the scan's own room, at its level.
FULCRUM = 4
FULCRUMS = {1: "the scan's own chime again, as it opened: low, its first instant caught three times closing on it",
            2: "the same chime struck clean, then its first instant caught again and again after it, quicker and fainter: echoes running outward",
            3: "resolved: the scan's notes with the third it never had, struck together, the catches closing on it",
            4: "an octave over the scan's, short and exact: a lock",
            5: "no oscillator: thick glass struck, slowed, a catch of it before it lands"}


def fulcrum():
    """The chime on the seat (`CHIME_LEAD` into the file), `FULCRUM`."""
    global CHIME
    n = N(CHIME_LEN)
    t0 = CHIME_LEAD
    was = CHIME

    def catches(y, before=True):
        g = y[N(t0):N(t0 + 0.04)].copy()
        if before:
            for back, m, lv in ((0.15, 14, 0.5), (0.095, 9, 0.65), (0.045, 5, 0.8)):
                put(y, lp(crush(fade(g, 0.001, 0.004), m, 6), 2400.0, 4), t0 - back, lv)
        else:
            at, gap, lv, m = t0 + 0.13, 0.11, 0.7, 5
            while lv > 0.08 and at < CHIME_LEN - 0.3:
                put(y, lp(crush(fade(g, 0.001, 0.004), m, 6), 2400.0, 4), at, lv)
                gap *= 0.84
                at += gap
                lv *= 0.8
                m += 1
        return y

    def notes(ns, attack=0.012):
        y = np.zeros(n)
        for f, g, dec in ns:
            y += tone(f, t0, n, attack, dec, droop=0.012) * g * 0.34
        return lp(y, 5200.0, 2)

    if FULCRUM == 1:
        CHIME = 5
        y = ping(n, t0)
    elif FULCRUM == 2:
        y = catches(notes(CHIME_NOTES[1]) * 0.85, before=False)
    elif FULCRUM == 3:
        y = catches(notes(((196.0, 1.0, 1.0), (246.94, 0.6, 0.9), (293.66, 0.7, 0.85), (98.0, 0.6, 0.6), (392.0, 0.3, 0.6))) * 0.8)
    elif FULCRUM == 4:
        y = catches(notes(((392.0, 1.0, 0.42), (587.33, 0.7, 0.34), (196.0, 0.5, 0.3), (784.0, 0.25, 0.24)), 0.006))
    else:
        CHIME = 3
        y = catches(glass_chime(n, t0) * 2.0)
    CHIME = was
    return fit("chime", fade(in_ping_room(y), 0.0, 0.5))


def seat_sub_raw():
    y = np.zeros(N(SEAT_LEN))
    put(y, low_swell(rng_of("seat_sub"), 1.3), LEAD + 0.01, 1.0)       # (no boom at the end: the land's own lows, in full)
    return y


def seat_sub():
    return fit("seat_sub", fade(seat_sub_raw(), 0, 0.3))


def seat_far():
    x = unit(fin_seat_raw(), 0.4) + 0.4 * unit(seat_sub_raw(), 0.4)
    return fit("seat_far", fade(air(rng_of("seat_far"), x, 600.0)[:N(SEAT_FAR_LEN)], 0, 0.4))


def caught():
    """The void catches a falling player: the rush of the fall easing off, a soft low catch, then three slow beats of
    the scan's voice as it lifts them, each nearer."""
    r = rng_of("caught")
    n = N(4.2)
    y = np.zeros(n)
    w = rec("water")[N(7.0):N(7.0) + N(1.6)]
    put(y, unit(bp(w, 250.0, 1600.0) * curve([(0, 0.5), (0.3, 1.0), (0.9, 0.3), (1.6, 0.0)], len(w)), 0.4), 0.0, db(-6))
    put(y, unit(sub(1.6, 44.0, 58.0, 0.5, 0.5, rise=0.7, drive=1.2), 0.4), 0.1, db(0))
    for i, (k, u) in enumerate(((2, 0.2), (6, 0.5), (10, 0.85))):
        x, pre = pulse(min(k, HEAVY_FROM - 1) if VOICE == 2 else k, u, 0.3)
        put(y, x, 0.85 + 0.55 * i - pre, db(-9 + 2 * i))
    return fit("caught", room(r, y, 2.0, 0.25, 1500.0)[:n])


BUILD = {"scan": scan, "drop": drop, "drop_sub": drop_sub, "horizon": horizon, "land": land, "ring_far": ring_far, "last": last, "last_sub": last_sub, "last_far": last_far,
         "hold": hold, "reload": reload, "finale": finale, "seat": fin_seat, "seat_sub": seat_sub, "seat_far": seat_far, "chime": fulcrum, "done": done, "pass": passing, "caught": caught,
         **{n: (lambda n=n: slab(n)) for n in NAMES if n.startswith("slab_")}, **{n: (lambda n=n: tear(n)) for n in TEARS}, **{n: (lambda n=n: ring(n)) for n in RINGS},
         **{f"thud{k}": (lambda k=k: thud(f"thud{k}")) for k in (1, 2, 3)}, **{f"sky{k}": (lambda k=k: sky(f"sky{k}")) for k in (1, 2, 3)}}


# ================================================================================================  files
def write_wav(path, x):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())


def decoded(path):
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype=np.float32).astype(np.float64)


def write_ogg(path, x, ceil=PEAK_DB):
    """`x` as a mono .ogg whose decoded peak is at most the ceiling (the encoder's own overshoot taken back)."""
    path = Path(path)
    wav = path.with_suffix(".wav")
    for _ in range(6):
        write_wav(wav, x)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "7", str(path)], check=True)
        pk = np.abs(decoded(path)).max()
        if pk <= db(ceil):
            break
        x = x * (db(ceil) / pk) * 0.998
    wav.unlink()


def build(names, out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    for name in names:
        x = np.asarray(BUILD[name](), float)
        assert np.isfinite(x).all(), name
        write_ogg(out / f"{name}.ogg", x, ceil_of(name))
        y = decoded(out / f"{name}.ogg")
        assert abs(len(y) - len(x)) < 64 and np.abs(y).max() <= db(PEAK_DB) + 1e-6, f"{name}: the file is not whole"
        print(f"  {name:10s} {len(y) / SR:6.2f} s  peak {20 * np.log10(np.abs(y).max()):6.2f} dBFS  loudest 0.4 s {20 * np.log10(loudest(y)):6.2f}", flush=True)


def install(names, scratch):
    """The checked files copied in (a build cut off mid-write never leaves half a file in the tree), then the events and subtitles."""
    dst = SOUNDS / "sounds" / TH
    dst.mkdir(parents=True, exist_ok=True)
    for name in names:
        if name not in NAMES:
            continue
        tmp = dst / f".{name}.ogg.part"
        shutil.copyfile(Path(scratch) / f"{name}.ogg", tmp)
        tmp.replace(dst / f"{name}.ogg")
        assert hashlib.sha256((dst / f"{name}.ogg").read_bytes()).digest() == hashlib.sha256((Path(scratch) / f"{name}.ogg").read_bytes()).digest()
    for f in dst.glob("*.ogg"):
        if f.stem not in NAMES:
            f.unlink()
    write_events(SOUNDS / "sounds.json")
    write_subtitles(LANG)


def subtitle(name):
    return next(v for k, v in SUB.items() if name == k or name.rstrip("0123456789").split("_")[0] == k)


def write_events(path):
    """The unloading.* events in sounds.json: the file written back as it was, only the unloading.* entries replaced."""
    sounds = json.loads(path.read_text())
    new = {f"{TH}.{name}": {"sounds": [{"name": f"orbital:{TH}/{name}", "attenuation_distance": 256}], "subtitle": f"subtitles.orbital.{TH}.{name}"} for name in NAMES}
    out, placed = {}, False
    for k, v in sounds.items():
        if k.startswith(f"{TH}."):
            if not placed:
                out.update(new)
                placed = True
        else:
            out[k] = v
    if not placed:
        out.update(new)
    path.write_text(json.dumps(out, indent=2))


def write_subtitles(path):
    lang = json.loads(path.read_text())
    lang = {k: v for k, v in lang.items() if not k.startswith(f"subtitles.orbital.{TH}.")}
    lang.update({f"subtitles.orbital.{TH}.{name}": subtitle(name) for name in NAMES})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


# ================================================================================================  the game's mixer, and measuring
def at_pitch(x, pitch):
    if abs(pitch - 1.0) < 1e-6:
        return x
    return np.interp(np.arange(int(len(x) / pitch)) * pitch, np.arange(len(x)), x)


def game(cues, files, d=None):
    """The strike as the game mixes it: every voice mono and dead centre (0.596 a side), its volume capped at 1, summed;
    limited only above full scale (peak over a 1024-sample buffer, 200 ms release). Returns one side, and the limiter's
    worst reduction in dB (0: it never worked)."""
    n = N((d or UL_LEN) + 1.0)
    y = np.zeros(n)
    for t, name, vol, pitch in cues:
        put(y, at_pitch(files[name], pitch), max(t, 0.0), CENTRE * min(vol, 1.0))
    out = y.copy()
    hold_, rel, worst = 1.0, math.exp(-1024.0 / (0.2 * SR)), 0.0
    for b in range(0, n, 1024):
        hold_ = max(hold_ * rel, 1.0, float(np.abs(y[b:b + 1024]).max()))
        if hold_ > 1.0:
            out[b:b + 1024] = y[b:b + 1024] / hold_
            worst = min(worst, -20 * math.log10(hold_))
    return out, worst


def dbl(x):
    return 10 * math.log10(float(np.mean(x * x)) + 1e-14)


def hit_at(x):
    env = np.sqrt(np.convolve(x * x, np.ones(441) / 441, "same"))
    return int(np.argmax(env > 0.5 * env.max())) / SR


def row(x):
    """A file's figures: length, peak, loudest 0.4 s (and that through the game at volume 1), its share over 2 kHz
    (per cent of its energy), where its weight is in its loudest 0.4 s (25-60, 60-120, 120-300, 300-800, 800-2000 Hz, dB
    against the whole of it), and after a hit (0.15 to 1.3 s on): 2-4, 4-8, 8-16 kHz against the whole (wanted -26,
    -32, -40 or under); its tail: seconds until its 50 ms level is 20 dB under its top."""
    X = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    over = 100 * float(X[f >= 2000].sum() / (X.sum() + 1e-30))
    k = N(0.4)
    c = np.cumsum(np.concatenate([[0.0], x * x]))
    i0 = int((c[k:] - c[:-k]).argmax()) if len(x) > k else 0
    w = x[i0:i0 + k]
    tw = dbl(w)
    wb = [dbl(bp(x, lo, hi, 4)[i0:i0 + k]) - tw for lo, hi in ((25, 60), (60, 120), (120, 300), (300, 800), (800, 2000))]
    h = hit_at(x)
    a, b = N(h + 0.15), min(len(x), N(h + 1.3))
    tot = dbl(x[a:b])
    top = [dbl(bp(x, lo, hi, 4)[a:b]) - tot for lo, hi in ((2000, 4000), (4000, 8000), (8000, 15900))]
    e = 10 * np.log10(np.mean(x[N(h):][:len(x[N(h):]) // N(0.05) * N(0.05)].reshape(-1, N(0.05)) ** 2, axis=1) + 1e-14)
    k0 = int(e.argmax())
    idx = np.where(e[k0:] < e[k0] - 20)[0]
    t20 = idx[0] * 0.05 if len(idx) else float("nan")
    ld = 20 * math.log10(loudest(x))
    return (f"{len(x) / SR:5.2f} s  peak {20 * math.log10(np.abs(x).max()):5.1f}  loud {ld:6.1f} (game {ld + 20 * math.log10(CENTRE):6.1f})  >2k {over:5.2f}%  | weight " + " ".join(f"{v:5.1f}" for v in wb)
            + f" | after the hit {top[0]:6.1f} {top[1]:6.1f} {top[2]:6.1f}{'' if top[0] <= -26 and top[1] <= -32 and top[2] <= -40 else ' !'} tail {t20:4.2f} s")


def seconds(x, d):
    """The mix a second at a time: each second's level and its loudest 0.4 s (dBFS)."""
    out = []
    for s in range(int(math.ceil(d))):
        w = x[N(s):N(s + 1)]
        out.append((dbl(w), 20 * math.log10(loudest(w) + 1e-9)))
    return out


def read_cues(path):
    out = []
    for line in Path(path).read_text().splitlines():
        p = line.split()
        if len(p) == 4 and p[1].startswith(f"orbital:{TH}."):
            out.append((float(p[0]), p[1].split(".", 1)[1], float(p[2]), float(p[3])))
    return out


def ogg_of(path, x):
    write_wav(Path(path).with_suffix(".wav"), x)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(Path(path).with_suffix(".wav")), "-c:a", "libvorbis", "-q:a", "7", str(path)], check=True)
    Path(path).with_suffix(".wav").unlink()


VOICES = {1: "struck: real bodies struck, slowed and dark, the ring cut dead", 2: "glitch: the land's own sound stuttering, its rate dropped, gated",
          3: "pressure: a deep thump and a puff of real air, no pitch"}
SAME = ("drop_sub", "horizon", "land", "last_sub", "seat_sub")   # nothing designed in these: they are the same in every voice


def listen(out, given, src_dir, before):
    """The listening folder: the three voices side by side on the same cues (the opening, a near chunk, the eight, the
    finale), every file that has the designed voice in it alone, and the strike mixed as the game does from each
    distance; `before`: a folder of the set as it was, measured beside it."""
    global VOICE
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    chosen, sets = VOICE, {}
    for v in VOICES:
        d = Path(src_dir)
        if v != chosen:
            d = Path(tempfile.mkdtemp(prefix=f"ul_voice{v}_"))
            VOICE = v
            raw_hit.cache_clear()
            print(f"voice {v} into {d}")
            build(NAMES, d)
        sets[v] = {n: decoded(d / f"{n}.ogg") for n in NAMES}
    VOICE = chosen
    raw_hit.cache_clear()
    was = {n: decoded(Path(before) / f"{n}.ogg") for n in NAMES} if before else None
    bad = []
    lines = [f"The designed sounds in three voices, on the same beats and cues. In the mod: V{chosen}."] + [f"V{v}: {VOICES[v]}." for v in VOICES]
    rep = [f"The Unloading's sounds: {UL_LEN} s. In the mod: voice {chosen} ({VOICES[chosen]}).", "", "Each file (" + " ".join(row.__doc__.split()) + ")"]
    dist0, cues0 = given[0][0], read_cues(given[0][1])
    for v in VOICES:
        y, worst = game(cues0, sets[v])
        note_ = " (in the mod)" if v == chosen else ""
        for name, x, what in ((f"opening_V{v}", fade(y[:N(9.0)], 0, 0.3), f"the first 9 s from {dist0} blocks: the charge and the ping, the beats, the drop"),
                              (f"tear_V{v}", sets[v]["tear1"], "one chunk beside you: its switch-off, then its weight"),
                              (f"eight_V{v}", fade(y[N(UL_T1 - 2.9):N(UL_T1 + 3.6)], 0.05, 0.5), f"the eight round the last chunk, from {dist0} blocks"),
                              (f"finale_V{v}", fade(y[N(35.0):N(UL_LEN + 0.4)], 0.05, 0.05), f"35 s to the end from {dist0} blocks: the reload's last arrivals, the beats running back in, the seat and the ping")):
            ogg_of(out / f"{name}.ogg", x)
            lines.append(f"{name}.ogg: voice {v}{note_}: {what}.")
        sec = seconds(y, UL_LEN)
        rep += ["", f"Voice {v} from {dist0} blocks, as the game mixes it: peak {20 * math.log10(np.abs(y).max()):.1f} dBFS at {int(np.abs(y).argmax()) / SR:.2f} s, the limiter's worst {worst:.1f} dB; second: level / loudest 0.4 s"]
        rep += ["  " + "  ".join(f"{k_:2d}: {sec[k_][0]:5.1f}/{sec[k_][1]:5.1f}" for k_ in range(k, min(k + 6, len(sec)))) for k in range(0, len(sec), 6)]
        for n in ("scan", "tear1", "ring1", "reload", "finale", "seat", "caught"):
            rep.append(f"  V{v} {n:8s} {row(sets[v][n])}")
    rep += ["", f"The files in the mod (voice {chosen}), each with the same file as it was under it (~)"]
    for n in NAMES:
        if n in SAME:
            continue
        shutil.copyfile(Path(src_dir) / f"{n}.ogg", out / f"{n}.ogg")
        lines.append(f"{n}.ogg: {WHAT[n]}")
        rep.append(f"  {n:11s} {row(sets[chosen][n])}")
        if was:
            rep.append(f"  ~{n:10s} {row(was[n])}")
    for dist, path in given:
        cues = read_cues(path)
        y, worst = game(cues, sets[chosen])
        ogg_of(out / f"strike_{dist}_blocks.ogg", y[:N(UL_LEN + 0.5)])
        lines.append(f"strike_{dist}_blocks.ogg: the whole strike mixed as the game does, the player {dist} blocks from the last chunk (voice {chosen}).")
        sec = seconds(y, UL_LEN)
        loud = [q[1] for q in sec]
        rep += ["", f"The strike from {dist} blocks, as the game mixes it: {len(cues)} cues, peak {20 * math.log10(np.abs(y).max()):.1f} dBFS at {int(np.abs(y).argmax()) / SR:.2f} s, the limiter's worst {worst:.1f} dB"]
        if was:
            yb, _ = game(cues, was)
            sb = seconds(yb, UL_LEN)
            rep.append("  second: level now (as it was) / loudest 0.4 s now (as it was), dBFS")
            rep += ["  " + "  ".join(f"{k_:2d}: {sec[k_][0]:5.1f} ({sb[k_][0]:5.1f}) / {sec[k_][1]:5.1f} ({sb[k_][1]:5.1f})" for k_ in range(k, min(k + 3, len(sec)))) for k in range(0, len(sec), 3)]
            worst_ = max(range(int(UL_LEN)), key=lambda k: abs(sec[k][0] - sb[k][0]))
            rep.append(f"  the second that moved most: {worst_} ({sec[worst_][0] - sb[worst_][0]:+.1f} dB)")
        else:
            rep.append("  second: level / loudest 0.4 s (dBFS)")
            rep += ["  " + "  ".join(f"{k_:2d}: {sec[k_][0]:5.1f}/{sec[k_][1]:5.1f}" for k_ in range(k, min(k + 6, len(sec)))) for k in range(0, len(sec), 6)]
        rep.append(f"  loudest second {int(np.argmax(loud))} ({max(loud):.1f}), quietest {int(np.argmin(loud[:int(UL_LEN - 1)]))} ({min(loud[:int(UL_LEN - 1)]):.1f}), range {max(loud) - min(loud[:int(UL_LEN - 1)]):.1f} dB")
        if worst < 0.0:
            bad.append(f"{dist} blocks: the game's limiter works ({worst:.1f} dB, the peak at {int(np.abs(y).argmax()) / SR:.2f} s)")
    (out / "LIST.txt").write_text("\n".join(lines) + "\n")
    (out / "levels.txt").write_text("\n".join(rep) + "\n")
    print("\n".join(rep))
    assert not bad, bad


def main():
    global VOICE, CHIME, DONE, FULCRUM
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--only", nargs="+", choices=NAMES)
    ap.add_argument("--scratch", help="build into this folder only")
    ap.add_argument("--done", type=int, choices=sorted(DONES), default=DONE, help="the sound at the very end to build with (another than the mod's: with --scratch)")
    ap.add_argument("--fulcrum", type=int, choices=sorted(FULCRUMS), default=FULCRUM, help="the chime on the seat to build with (another than the mod's: with --scratch)")
    ap.add_argument("--chime", type=int, choices=sorted(CHIMES), default=CHIME, help="the scan's chime to build with (another than the mod's: with --scratch)")
    ap.add_argument("--voice", type=int, choices=sorted(VOICES), default=VOICE, help="the designed voice to build on (another than the mod's: with --scratch)")
    ap.add_argument("--no-build", action="store_true")
    ap.add_argument("--listen", help="write the three voices side by side, every re-voiced sound, the mixed strikes, LIST.txt and levels.txt here")
    ap.add_argument("--cues", action="append", default=[], help="DISTANCE=FILE: a strike's cues from ul_write_cues")
    ap.add_argument("--before", help="a folder of the set as it was, to measure beside it")
    a = ap.parse_args()
    assert a.voice == VOICE or a.scratch, "only the mod's voice goes into the tree"
    assert a.chime == CHIME or a.scratch, "only the mod's chime goes into the tree"
    assert a.done == DONE or a.scratch, "only the mod's end sound goes into the tree"
    assert a.fulcrum == FULCRUM or a.scratch, "only the mod's chime on the seat goes into the tree"
    VOICE, CHIME, DONE, FULCRUM = a.voice, a.chime, a.done, a.fulcrum
    names = a.only or NAMES
    scratch = Path(a.scratch) if a.scratch else Path(tempfile.mkdtemp(prefix="ul_sounds_"))
    if not a.no_build:
        print(f"building voice {VOICE} into {scratch} (the finale {FINALE_LEN:.2f} s)")
        build(names, scratch)
        if not a.scratch:
            install(names, scratch)
    if a.listen:
        listen(a.listen, [(c.split("=")[0], c.split("=")[1]) for c in a.cues], scratch if a.scratch else SOUNDS / "sounds" / TH, a.before)


if __name__ == "__main__":
    main()
