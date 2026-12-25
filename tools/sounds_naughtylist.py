#!/usr/bin/env python3
"""The Naughty List's sounds: takes cut, layered and levelled into java/.../sounds/naughtylist/*.ogg (stereo, as they were recorded).

    python3 tools/sounds_naughtylist.py [--takes DIR] [--only name,...] [--out DIR]
    python3 tools/sounds_naughtylist.py --listen CUES...   (a strike's cues mixed as the game does; --seen: with what only one who looks at him hears)

Nothing here is synthesised: every layer is a take from DIR (default ~/.cache/orbital-laser/naughtylist-takes; not in the repo), and all this
file does is cut, fade, filter, place and add them. An event is its hit, its body, what flies off it, and the land answering, each a take of
its own; a take is pitched a few per cent, and slowed far only where it is there for its lows alone.
Times inside a file are the strike's: a cut's file starts CUT_PRE before its beams do, `fall` ends on the burst, `release` starts on the
drop (NlSounds in java/ cues them). Levels are the loudest 0.4 s, set against the other lasers' (docs: the Payload's blast -4.9), less SIDE.
"""
import argparse, os, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
from fractions import Fraction
from functools import lru_cache
from pathlib import Path
import numpy as np
from scipy.signal import butter, resample_poly, sosfilt

SR = 44100
OUT = Path(__file__).resolve().parent.parent / "java/common/src/main/resources/assets/orbitallaser/sounds/naughtylist"
CUT_PRE = 0.95
TAKES = Path.home() / ".cache/orbital-laser/naughtylist-takes"
# the game plays a mono file at 0.596 a side and a stereo one whole (measured on its own OpenAL): the levels below are a mono file's
SIDE = 20 * np.log10(0.596)


@lru_cache(None)
def load(n):
    r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(TAKES / f"{n}.mp3"), "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True)
    x = np.frombuffer(r.stdout, np.float32).astype(float).reshape(-1, 2)
    return x - x.mean(0)


def loud(x, w=0.4):
    n = min(int(w * SR), len(x) - 1)
    p = np.concatenate([[0], np.cumsum((x ** 2).mean(1))])
    return 10 * np.log10((p[n:] - p[:-n]).max() / n + 1e-12)


def layer(n, at=0, lv=-12, a=0, b=None, pitch=1, fi=0.004, fo=0.25, lp=None, hp=None, env=None, pan=0):
    """A take from a to b (its own seconds), played at `pitch`, its loudest 0.4 s at lv, starting `at` seconds in; pan -1 left to 1 right.
    env: (second, gain) after it is levelled."""
    x = load(n)[int(a * SR):int(b * SR) if b else None]
    if pitch != 1:
        f = Fraction(1 / pitch).limit_denominator(40)
        x = resample_poly(x, f.numerator, f.denominator, axis=0)
    if lp:
        x = sosfilt(butter(2, lp, fs=SR, output="sos"), x, axis=0)
    if hp:
        x = sosfilt(butter(2, hp, "high", fs=SR, output="sos"), x, axis=0)
    x = x * 10 ** ((lv - loud(x)) / 20) * np.array([min(1, 1 - pan), min(1, 1 + pan)])
    m = len(x)
    if env:
        x *= np.interp(at + np.arange(m) / SR, *zip(*env))[:, None]
    k = min(int(fi * SR), m)
    x[:k] *= (np.sin(np.linspace(0, np.pi / 2, k)) ** 2)[:, None]
    k = min(int(fo * SR), m)
    x[m - k:] *= (np.cos(np.linspace(0, np.pi / 2, k)) ** 2)[:, None]
    return int(at * SR), x


def mix(*ls, length=None, fo=0.0):
    n = int(length * SR) if length else max(i + len(x) for i, x in ls)
    o = np.zeros((n, 2))
    for i, x in ls:
        e = min(n, i + len(x))
        if e > i:
            o[i:e] += x[:e - i]
    if fo:
        k = int(fo * SR)
        o[-k:] *= (np.cos(np.linspace(0, np.pi / 2, k)) ** 2)[:, None]
    return o


def shape(x, *env):
    """A hit's own shape on it: its punch whole, then the body under it, heaving."""
    return x * np.interp(np.arange(len(x)) / SR, *zip(*env))[:, None]


def valley(x, *taps):
    """The hills giving a call back: itself again, later, duller and quieter, from one side and then the other. taps: (seconds, dB, side)."""
    d = sosfilt(butter(2, 1300, fs=SR, output="sos"), x, axis=0)
    return mix((0, x), *[(int(t * SR), d * 10 ** (g / 20) * np.array([min(1, 1 - p), min(1, 1 + p)])) for t, g, p in taps])


CALLS = ((.62, -15, -.6), (1.35, -20, .6), (2.3, -26, -.3))
HIT = [(0, 1), (.22, 1), (.5, .5), (1.0, .42), (2.2, .3), (7, .22)]


def team(k):
    """Four seconds of the team at the gallop, faded in and out so one runs into the next (NlSounds.TEAM_STEP apart): the hooves, the bells and
    harness, their breath, the sledge's timbers working, the air going past."""
    g, h, p = [("gallop_1", .3, .6), ("gallop_2", 2.6, 3.4), ("gallop_1", 3.4, 5.2), ("gallop_2", .4, 2.0)][k]
    f = dict(fi=1.3, fo=1.3)
    return mix(layer(g, 0, -15, h, h + 4.1, **f), layer("harness_1" if k % 2 == 0 else "tack_1", 0, -19 if k % 2 == 0 else -23, p, p + 4.1, lp=6500, **f),
               layer(f"deer_pant_{1 + k % 2}", 0, -25, (.2, 2.6, 2.4, .3)[k], (4.3, 6.7, 6.5, 4.4)[k], .92, pan=(-.4, .4)[k // 2], lp=3500, **f),
               layer(("runners_2", "runners_1")[k % 2], 0, -26, (1.9, 3.6, 1.6, 4.0)[k], (6.0, 7.7, 5.7, 8.1)[k], .85, pan=(.35, -.35)[k // 2], lp=4500, **f),
               layer(f"rush_{1 + k % 2}", 0, -21, (1.0, 2.0, 2.4, 1.2)[k], (5.1, 6.1, 6.5, 5.3)[k], **f), length=4.0, fo=0.06)


# when the lead's beam passes each pair of roots, after it starts (NlBeams.when)
ROOTS = [2.2 * (210 - q) / 420 for q in (166, 122, -122, -166)]


def cut(k):
    """Each run's beams a voice of their own: a furnace, an arc, a jet of cold that splits what it freezes. Then the ground they open, the roots
    cracking as they are passed, and what they leave: earth coming down and timber burning, or ice."""
    ray, tr, p = (("ray_red_1", "trench_1", .96), ("ray_green_2", "trench_2", .95), ("ray_ice_1", "trench_1", .9))[k]
    ls = [layer("charge_2", 0, -15, .28, 1.25, (.92, 1, .85)[k], fi=.15, fo=.09), layer(f"gale_{1 + k % 2}", 0, -18, .3, 1.24, 1, fi=.5, fo=.06), layer(f"ignite_{1 + k % 2}", CUT_PRE - .01, -9.5, 0, 2.6, (1, .96, .92)[k], fo=.9),
          layer(ray, CUT_PRE, (-12, -11.5, -13)[k], .1, 2.5, p, fi=.05, fo=.6, lp=(None, 8000, 7000)[k]), layer(tr, CUT_PRE + .02, -13.5, .1, 4.4, (1, .96, .92)[k], fi=.05, fo=1.4),
          layer(f"collapse_{1 + k % 2}", CUT_PRE + .5, -16, (1.2, .65)[k % 2], 5, .95, fi=.2, fo=1.8, lp=5000),
          layer(f"debris_{1 + k % 2}", CUT_PRE + 1.2, -19, (.4, 1.4)[k % 2], 6, 1, fi=.3, fo=1.8, pan=(-.3, .3, -.2)[k]),
          layer(("embers_1", "embers_2", "icefall_1")[k], CUT_PRE + 1.9, (-19, -19, -18)[k], (1.2, .8, .9)[k], (4.6, 4.6, 4.4)[k], 1, fi=.6, fo=1.5, pan=(.3, -.3, .3)[k])]
    if k == 1:
        # (the arc is all lows and crackle: the furnace under it gives it a body)
        ls.append(layer("ray_red_2", CUT_PRE, -15, .2, 2.6, 1.05, fi=.05, fo=.6))
    if k == 2:
        ls.append(layer("ray_ice_2", CUT_PRE + .5, -14, .3, 3, .85, fi=.2, fo=1, lp=5000))
    for j, r in enumerate(ROOTS):
        n, on = (("whip_1", .55), ("whip_2", .45))[(j + k) % 2]
        ls.append(layer(n, CUT_PRE + r + .04, -13.5, on, 2.9, (.95, .86, .9, .82)[j], fo=.6, lp=7500, pan=(-.5, .5, -.35, .35)[j]))
    return mix(*ls, length=7.0, fo=1.4)


# what flies off a present, and when its take's own noise starts
BITS = {"wood": ("planks_1", .1), "wood2": ("planks_2", .65), "iron": ("toys_1", .05), "iron2": ("toys_2", 0), "ice": ("icefall_1", .85), "ice2": ("icefall_2", .3), "fire": ("embers_2", .2), "fire2": ("embers_1", 1.1)}


def boom(k, punch, body, bits, p=1.0):
    """A thrown present bursting: its blow over another's body, what was in it flung out and coming down, the earth it threw, the hills after."""
    n, on = BITS[bits]
    side = (-.35, .35)[k % 2]
    hit = shape(mix(layer(punch, 0, -7, pitch=p, fo=1), layer(body, 0, -10.5, pitch=.92 * p, fo=1, lp=3000), layer("slam_1" if k % 2 else "slam_2", 0 if k % 2 else 0, -13, 0 if k % 2 else .1, 2.4, lp=1500)), *HIT)
    return mix((0, hit), layer(n, .28 + .05 * (k % 3), -18.5, on, None, .95, fi=.12, fo=.8, pan=side), layer(f"debris_{1 + k % 2}", .4, -18, (.3, 1.35)[k % 2], 7, .95 + .04 * (k % 3), fi=.25, fo=1.5, pan=-side),
               layer(f"echo_{1 + (k // 2) % 2}", .75, -20, 0, 7, .9 + .05 * (k % 4), fi=.35, fo=3), length=7.6, fo=2)


# the last present's fire after its blow: up out of it, then heaving, never a flat wall
HEAVE = [(0, .15), (.5, .5), (1.1, 1), (1.7, .7), (2.4, .95), (3.1, .6), (3.9, .82), (5.0, .5), (6.0, .6), (8, .34), (11, .18), (14, .08)]


SOUNDS = {
    **{f"team{k + 1}": (lambda k=k: team(k)) for k in range(4)},
    # over the player's head: iron bells, harness and a herd's hooves with the air they push, no jet in it
    "over": lambda: mix(layer("pass_bells_2", 1.1, -11, 0, 6, .93, fi=.5, fo=2, lp=8000), layer("pass_herd_1", 0, -14, .9, 6.5, .94, fi=.8, fo=2, lp=6000), layer("pass_wood_2", 0, -16, 1.7, 6.8, 1, fi=.8, fo=1.6, lp=6000),
                        layer("pass_herd_2", .5, -19, .4, 6.5, .88, fi=1, fo=2, lp=3500), layer("rush_1", 0, -17, 2.2, 8, 1, fi=1.6, fo=3), layer("runners_2", .6, -21, 2, 6, .9, fi=.8, fo=1.5, pan=.3), length=8, fo=1),
    # the reindeer: the two bellows first in every call, no two the same; a breath under them, the hills giving them back
    "bellow1": lambda: valley(mix(layer("bellow_1", 0, -12.5, pitch=.9, fo=.8), layer("beasts_1", 1.7, -23, .2, 2, .9, fi=.3, fo=.6, lp=3000)), *CALLS),
    "bellow2": lambda: valley(mix(layer("bellow_2", 0, -12.5, pitch=.86, fo=.8), layer("herd_deer_1", .5, -24, .1, 3, .9, fi=.5, fo=1, lp=1800, pan=-.5)), *CALLS),
    "bellow3": lambda: valley(mix(layer("bellow_1", 0, -12.5, pitch=.8, fo=.9), layer("roar_deer_1", .12, -19, .3, 2.9, .85, fi=.2, fo=.8, lp=3000)), *CALLS),
    # (all of them, before the drop)
    "bellow4": lambda: valley(mix(layer("bellow_2", 0, -13.5, pitch=.95, fo=.8, pan=-.3), layer("bellow_1", .55, -15.5, pitch=.85, fo=.9, pan=.4), layer("herd_deer_2", .1, -18, .1, 4, .88, fi=.3, fo=1, lp=4000), layer("beasts_2", .8, -20, .8, 2.4, .9, fi=.2, fo=.5)), *CALLS),
    **{f"cut{k + 1}": (lambda k=k: cut(k)) for k in range(3)},
    # his arm: the grunt, the crate hauled off the boards, the air it goes away in
    "throw1": lambda: mix(layer("hurl_3", 0, -14, 1.2, 1.95, .92, fo=.25), layer("arm_3", .02, -15.5, .4, 1.5, .95, fi=.03, fo=.4), layer("heave_1", 0, -17.5, .3, 1.6, .95, fi=.03, fo=.4), layer("runners_2", .25, -22, 2.8, 4, .85, fi=.1, fo=.5)),
    "throw2": lambda: mix(layer("hurl_1", 0, -14, 1.22, 1.85, .86, fo=.25), layer("arm_1", .04, -15.5, .25, 1.4, .92, fi=.03, fo=.4), layer("heave_2", 0, -17.5, .4, 2.0, 1, fi=.03, fo=.4), layer("runners_1", .3, -22, 5.8, 7, .85, fi=.1, fo=.5)),
    # a present coming down end over end: its paper and ribbon beating faster and nearer
    "incoming": lambda: mix(layer("incoming_1", 0, -15, 0, 1.4, .95, fi=.5, fo=.05, lp=7000, env=[(0, .3), (1.4, 1)]), layer("tumble_2", .1, -25, .38, .75, .95, fi=.02, fo=.1, pan=-.2), layer("tumble_1", .55, -23, 1.28, 1.75, 1, fi=.02, fo=.12, pan=.15), layer("tumble_2", .98, -21, 2.5, 2.92, 1.08, fi=.02, fo=.06),
                            layer("incoming_2", 0, -18, 0, 1.5, 1, fi=.8, fo=.05, env=[(0, .2), (1.45, 1)]), length=1.5, fo=.04),
    # every present that bursts its own: what was in it goes with it
    **{f"boom{i + 1}": (lambda i=i, a=a: boom(i, *a)) for i, a in enumerate((
        ("blast_a_1", "gift_wood_2", "wood"), ("blast_c_1", "ignite_1", "fire"), ("blast_b_1", "blast_c_2", "iron2"), ("gift_wood_1", "blast_a_2", "wood2"), ("gift_metal_1", "blast_b_2", "iron"),
        ("gift_ice_1", "blast_b_1", "ice"), ("gift_fire_1", "blast_c_1", "fire2"), ("gift_wood_2", "blast_c_2", "wood", .95), ("gift_metal_2", "blast_a_1", "iron2", .96)))},
    "dud": lambda: mix(layer("dud_1", 0, -9, .92, 3, .88, fo=.6), layer("gifts_1", .01, -13, 0, 2.6, .9, fo=.6), layer("snowhit_1", 0, -13, .27, 2.4, .95, fo=.6), layer("dud_2", .02, -15, .15, 2.6, .95, fo=.6), layer("toys_1", .16, -23, .05, 2, .9, fo=.8, pan=.3)),
    # the last present about to go: iron, rope, the timbers and the team against it
    "strain": lambda: mix(layer("strain_1", 0, -12.5, 0, 3.4, .92, fi=.4, fo=.5), layer("strain_2", .2, -16, 0, 3.3, .85, fi=.6, fo=.5, hp=100), layer("rope_1", .1, -17, .3, 3.7, .85, fi=.5, fo=.4, pan=-.35), layer("beasts_2", .9, -17.5, .8, 2.35, .92, fi=.3, fo=.4, pan=.3),
                          layer("runners_1", .3, -19, 4.6, 8, .85, fi=.6, fo=.5), length=3.9, fo=.3),
    "release": lambda: mix(layer("release_2", 0, -9.5, fo=.8), layer("release_1", 0, -14, fo=.8, lp=3000), layer("lift_2", .08, -13.5, .2, 3.6, .85, fi=.05, fo=1.2, lp=6000), layer("strain_1", .15, -17, 1.2, 3, 1.08, fo=.8, pan=-.3), layer("heave_2", .05, -15, .6, 2, .85, fi=.03, fo=.5),
                           layer("pass_wood_2", .1, -17, 1.6, 6, .95, fi=.4, fo=1.4, lp=5000), layer("beasts_1", .7, -21, 3.4, 4.3, .92, fi=.1, fo=.3, pan=.35)),
    "laugh1": lambda: valley(mix(layer("laugh_1", 0, -12, pitch=.86, fo=.8), layer("laugh_2", .15, -22, pitch=.72, fo=1, lp=700)), *CALLS),
    "laugh2": lambda: valley(mix(layer("laugh_2", 0, -13, pitch=.86, fo=1.2), layer("laugh_1", .2, -23, pitch=.72, fo=1, lp=700)), *CALLS),
    # air and nothing else, rougher and nearer to the last: no pitch in it anywhere
    "fall": lambda: mix(layer("fall_1", .1, -11, 0, 3.07, .93, fi=.5, fo=.02, hp=70), layer("plunge_3", .2, -10.5, .1, 2.8, .85, fi=.4, fo=.03, env=[(0, .3), (3.4, 1)]), layer("gale_3", 1.75, -11, .6, 2.05, .88, fi=.7, fo=.03, pan=.3), layer("plunge_1", 1.2, -12.5, .4, 2.38, .92, fi=.5, fo=.03, pan=-.3),
                        layer("rush_1", 0, -16, 2.5, 5.9, 1, fi=.8, fo=.02, env=[(0, .3), (3.4, 1)]), layer("tack_1", .3, -25, 5.0, 8.05, 1, fi=1, fo=.03, lp=7000, env=[(0, .3), (3.4, 1)]), length=3.4, fo=.02),
    "ground": lambda: mix(layer("rumble_2", 0, -8, 0, 3.4, .85, fi=.05, fo=2, lp=200), layer("collapse_2", .05, -13, .7, 4, .8, fi=.1, fo=1.6, lp=320), layer("lake_1", .1, -18, 2.6, 5.5, 1, fi=.2, fo=1.5), length=4),
    # its blow is several, struck at once; then stone, earth and a forest going, and the hills
    "blast": lambda: mix((0, shape(mix(layer("blast_a_2", 0, -4.5, pitch=.7, fo=1, lp=1800), layer("nuke_2", 0, -4.6, fo=3), layer("slam_2", 0, -7, .1, 3, 1, fo=1), layer("end_b_1", 0, -8.5, 0, 2.6, .92, fo=.8), layer("blast_c_2", 0, -9.5, pitch=.85, fo=1.4), layer("nuke_1", .05, -10, pitch=.88, lp=3000, fo=3)),
                              (0, 1), (.3, 1), (.62, .55), (1.05, .62), (1.7, .42), (2.5, .52), (3.6, .34), (5, .4), (8, .3), (21, .26))),
                         layer("collapse_1", .45, -14, 1.15, 8, .95, fi=.2, fo=2.5, pan=-.35), layer("debris_2", 1.0, -16, 1.4, 8, .95, fi=.3, fo=2, pan=.35), layer("echo_2", 2.6, -15, 0, 9, .9, fi=1, fo=4), layer("echo_1", 6.5, -18, 0, 10, .9, fi=1.5, fo=4), length=20.5, fo=3),
    # its weight, a voice of its own so the game has room for both: the deepest of the takes slowed, one blow and a slower heave
    "blast_low": lambda: shape(mix(layer("blast_a_1", 0, -5, pitch=.5, fo=1, lp=210), layer("blast_b_2", .01, -6, pitch=.5, fo=1, lp=190), layer("nuke_1", 0, -8, pitch=.6, lp=170, fo=3), layer("collapse_1", .4, -11, 1.15, 7, .6, fi=.3, fo=3, lp=200), length=13, fo=5), (0, 1), (.45, 1), (.9, .55), (1.5, .75), (2.4, .4), (4, .5), (7, .3)),
    # what comes after its blow, close and full
    "blast_roar": lambda: shape(mix(layer("end_a_2", 0, -9, 3.15, 10, .9, fi=.12, fo=3.5), layer("end_a_1", 0, -11, .3, 7, .88, fi=.1, fo=3), layer("roar_2", 0, -10, .3, 12, .88, fi=.05, fo=4), layer("firestorm_2", 1.2, -12, 1, 13.5, 1, fi=1.2, fo=4),
                                    layer("collapse_2", .7, -12, .7, 8, .9, fi=.3, fo=3, pan=.3), layer("forest_2", .9, -17, .6, 5, .85, fi=.3, fo=1.5, lp=4500, pan=-.4), length=14.5, fo=3), *HEAVE),
    "blast_far": lambda: mix(layer("nuke_2", 0, -6, fi=.06, fo=3, lp=1100), layer("nuke_1", .1, -9, pitch=.85, lp=900, fi=.1, fo=3), layer("echo_2", 1.2, -12, 0, 10, .9, fi=.6, fo=4), layer("echo_1", 4.5, -13, 0, 10, .9, fi=1, fo=4)),
    # (the front itself is .55 in, its slam the blast's own: the gust, the trees it takes and the snow in it)
    "front": lambda: mix(layer("wind_2", 0, -10, fo=1.5), layer("forest_2", .45, -17, .6, 6, .9, fi=.1, fo=2, lp=6000), layer("wind_1", .7, -15, .2, 6, .92, fi=.4, fo=1.8, pan=.3), length=7, fo=1.5),
    # the snow the front brings, over the player and on
    "snow": lambda: mix(layer("avalanche_2", 0, -12, .1, 9, .92, fi=.5, fo=3, lp=7000), layer("avalanche_1", 1.4, -16, .2, 9, .85, fi=.8, fo=3, lp=5000), layer("cascade_1", 3.0, -18, .5, 4.4, .9, fi=.5, fo=1.5, pan=-.4), layer("cascade_2", 5.2, -19, .3, 4.6, .9, fi=.6, fo=1.5, pan=.4, hp=110)),
    "cloud": lambda: mix(layer("rumble_1", 0, -12, fi=1.6, fo=6), layer("grow_2", 1.2, -20, pitch=.88, fi=1.5, fo=3, lp=3500), layer("grow_1", 6.5, -17, .5, 9, .8, fi=1.5, fo=3, lp=3000), layer("firestorm_1", 2.5, -14, .5, 13, 1, fi=2, fo=4), layer("embers_2", 5.5, -19, .3, 7, .95, fi=1, fo=2.5, pan=-.45), layer("embers_1", 10.5, -20, 1, 6, .95, fi=.8, fo=2.5, pan=.45), length=18.6, fo=4),
    # what went up coming down round about: earth, stone and timber, thinning out
    "sleet": lambda: mix(layer("debris_1", 0, -18, .4, 7.5, .9, fi=.6, fo=2, pan=-.3), layer("debris_2", 2.4, -20, 1.4, 7.8, .85, fi=.6, fo=2.5, lp=5000, pan=.35), layer("planks_1", 1.6, -24, .1, 4.6, .85, fi=.1, fo=1.5, lp=2500, pan=.5), layer("toys_2", 4.4, -26, 0, 4, .85, fo=1.5, lp=2200, pan=-.5), layer("collapse_1", 5.5, -24, 1.2, 8, .85, fi=.8, fo=3, lp=1500), length=13.5, fo=2.5),
    "cane1": lambda: mix(layer("candy_1", 0, -11, .56, 1.6, .9, fo=.5), layer("candy_1", .42, -17, 1.98, 2.9, .95, fo=.5, pan=.3), layer("cane_1", 0, -15, 2.7, 3, .85, fo=.2), layer("snowhit_1", 0, -12, .27, 2.6, .95, fo=.7), layer("icefall_1", .3, -23, 1.2, 4, 1, fi=.05, fo=1, pan=-.3)),
    "cane2": lambda: mix(layer("candy_2", 0, -12, 1.87, 3.4, .88, fo=.5), layer("cane_2", 0, -14, pitch=.8, fo=.6, lp=8000), layer("snowhit_1", 0, -12, .27, 2.6, .85, fo=.7), layer("dud_2", 0, -15, .22, 2, .9), layer("icefall_2", .25, -23, .3, 3.4, 1, fi=.05, fo=1, pan=.3)),
    "crate1": lambda: mix(layer("crate_1", 0, -11, pitch=.85, fo=.4), layer("gifts_2", 0, -13, .37, 2.6, .92, fo=.6, pan=-.2), layer("snowhit_1", 0, -14, .27, 2.6, 1.05, fo=.7), layer("planks_1", .3, -25, .8, 3, .95, fi=.05, fo=.8, pan=.3)),
    "crate2": lambda: mix(layer("crate_2", 0, -11, .12, pitch=.8, fo=.4), layer("gifts_1", 0, -13, 0, 2.6, .85, fo=.6, pan=.2), layer("snowhit_1", 0, -14, .27, 2.6, .9, fo=.7), layer("toys_1", .3, -26, .05, 2, .9, fo=.8, pan=-.3)),
    "fir1": lambda: mix(layer("fir_1", 0, -11, .48, pitch=.9, fo=.7), layer("snowhit_1", .2, -15, .27, 2.6, .9, fo=.7), layer("cascade_1", .35, -18, .9, 4, 1, fi=.1, fo=1.2, pan=-.25), layer("forest_1", .1, -23, 2.4, 3.2, .85, fo=.4, pan=.3)),
    "fir2": lambda: mix(layer("fir_2", 0, -10.5, .5, pitch=.86, fo=.7), layer("snowhit_1", .1, -15, .27, 2.6, 1, fo=.7), layer("cascade_2", .3, -18, .3, 4, .95, fi=.1, fo=1.2, pan=.25, hp=110), layer("forest_2", .05, -22, 1.4, 3, .9, fo=.5, pan=-.3)),
    "bauble": lambda: mix(layer("bauble_2", 0, -9, pitch=.9, fo=.5), layer("bauble_1", .03, -14, pitch=.85, fo=.8, lp=5000), layer("snowhit_1", 0, -12, .27, 2.6, .85, fo=.7), layer("icefall_2", .15, -20, .3, 3.6, .95, fi=.03, fo=1, pan=.25)),
    "after": lambda: mix(layer("fallout_2", 0, -17, 1, 15, fi=3, fo=4), layer("fallout_1", 8, -18, 1, 13.5, fi=3.5, fo=4), layer("nightfire_1", 1, -24, .8, 7.0, fi=2, fo=2, lp=5000), layer("nightfire_1", 6.4, -25, 7.2, 13, .9, fi=.02, fo=2.5, lp=2500, pan=-.5), layer("nightfire_2", 9, -26, 8.8, 13.5, .9, fi=.1, fo=2, lp=2500, pan=.5), layer("lake_1", 12.5, -22, 1, 8, 1, fi=1, fo=3), length=20.5, fo=3.5),
    "home": lambda: mix(layer("pass_bells_1", 1.0, -14, 0, 6.5, .88, fi=.6, fo=2.2, lp=6000), layer("pass_wood_2", .2, -17, .6, 6.6, .85, fi=.8, fo=2.4, lp=5000), layer("gallop_1", .3, -19, .5, 7, .93, fi=1, fo=3.5, lp=3500), layer("rush_1", .4, -19, 1.5, 8, 1, fi=1.5, fo=3.5), layer("farbells_1", 4.4, -24, .1, 5, .95, fi=.8, fo=2.5, pan=.3)),
    # night comes down, and somewhere in it the bells, far off
    "night": lambda: mix(layer("night_1", 0, -19, .6, 9.5, 1, fi=.8, fo=3), layer("night_2", 2.2, -23, .3, 9, .9, fi=1.5, fo=3), layer("lake_1", .6, -23, 1.5, 8, 1, fi=.6, fo=3), layer("rush_2", 2, -25, 1, 9, 1, fi=2, fo=3), layer("farbells_2", 2.4, -30, .2, 6, .95, fi=1.4, fo=2.5, pan=-.3)),
    # he goes, and the smoke comes off the black tree
    "away": lambda: mix(layer("depart_2", 0, -12, 0, 3.95, .92, fi=.35, fo=2.7, lp=8000), layer("rush_1", 0, -15, 3, 7.4, 1.08, fi=.5, fo=2.6), layer("harness_1", 0, -22, .5, 4, 1.08, fi=.4, fo=2.6, lp=5000), layer("gallop_2", 0, -20, 3, 6, 1.05, fi=.3, fo=2.2, lp=3000), length=4.7, fo=1),
    "boughs": lambda: mix(layer("boughs_1", 0, -15, .5, 5.6, .88, fi=.4, fo=1.6, lp=6000), layer("boughs_2", 1.4, -18, .4, 6.6, .85, fi=.6, fo=1.8, lp=5000, pan=-.25), layer("cascade_1", 2.8, -17, .5, 4.4, .88, fi=.5, fo=1.5, pan=.4), layer("cascade_2", 5.4, -18, .3, 4.4, .85, fi=.5, fo=1.6, pan=-.4, hp=110), layer("grow_1", .5, -20, 1, 8, .9, fi=1.2, fo=2.5, lp=1500), length=10.3, fo=1.5),
    # far off, one shake of a strap of old bells as he goes, and a last one, smaller (NlClock.GLINT and AGAIN)
    "twinkle": lambda: mix(layer("sbells_2", 0, -14, .36, 1.05, .92, fo=.4), layer("sbells_1", 0, -19, .3, 1.2, .85, fo=.5, pan=-.25), layer("sbells_2", .62, -20, 1.92, 2.75, .97, fo=.6, pan=.3), layer("farbells_2", 0, -27, .3, 3.5, 1, fi=.05, fo=2)),
    # the ice growing in over the edges of the picture as the snow hits
    "frost": lambda: mix(layer("frost_2", 0, -20, .1, 1.45, .95, fi=.3, fo=.03, lp=8000, hp=150, env=[(0, .25), (1.5, 1)]), layer("frost_1", 0, -23, .2, 1.5, .9, fi=.5, fo=.03, lp=7000, hp=150, env=[(0, .2), (1.5, 1)], pan=.3), length=1.5, fo=.12),
    # the star settles on the top of the tree: soft into its snow, one warm old bell far off, a small choir's breath under it, the snow coming down.
    # (the bell and the choir are turned to the music box's key, which is slowed to .82: music2)
    "star": lambda: mix(layer("ntower_1", .04, -12, 0, 6.6, .87, fo=2.5, lp=7000), layer("nchoir_3", .1, -16.5, .1, 4.6, .87, fi=.7, fo=2.2, lp=6000), layer("nsoft_1", 0, -20, .87, 1.6, .9, fi=.01, fo=.4), layer("starseat_3", 0, -24, 0, 1.6, 1, fo=.7, lp=500),
                        layer("cascade_1", .3, -24, .6, 4.4, .95, fi=.3, fo=1.6, hp=200, pan=-.35), layer("starsnow_3", .6, -25, 1.4, 5.4, 1, fi=.4, fo=1.8, hp=200, pan=.35)),
    # a quiet music box under it all: one tune; out for the breath before the drop, and back a little slower over what is left
    "music1": lambda: mix(layer("mus_box_2", 0, -20, 0, 18.2, .88, fi=.6, fo=2.4, lp=8000, hp=200)),
    "music2": lambda: mix(layer("mus_box_2", 0, -20, 0, 14.6, .82, fi=1.5, fo=4.5, lp=6500, hp=200)),
}


# what each comes to, whole (loudest 0.4 s, as a mono file's: SIDE)
LEVEL = {**{f"team{k}": -15.5 for k in range(1, 5)}, **{f"cut{k}": -11.5 for k in range(1, 4)}, **{f"boom{k}": -7.5 for k in range(1, 10)}, "blast": -4.4, "blast_far": -5.7, "blast_low": -6.5, "blast_roar": -8.5, "front": -10.5, "dud": -9.5, "incoming": -15,
         "strain": -12, "cane1": -13, "cane2": -11.5, "crate1": -11, "crate2": -11, "fir1": -11, "fir2": -11, "bauble": -10.5, "release": -8.5, "ground": -8, "cloud": -11, "snow": -11.5, "away": -11, "star": -12.5, "over": -11.5, "home": -13, "fall": -8, "boughs": -14, "twinkle": -14.5,
         "laugh1": -12, "laugh2": -13, "bellow1": -12.5, "bellow2": -12.5, "bellow3": -12.5, "bellow4": -12, "night": -18.5, "sleet": -18, "after": -17, "throw1": -13.5, "throw2": -13.5, "music1": -20, "music2": -20, "frost": -20}


def tame(x, most=3.5, top=0.96):
    """The blows over `top` held down to it, by `most` dB at the most: looked for 4 ms ahead, let go over 90 ms, so its shape and heave stay."""
    n, need = int(.004 * SR), np.maximum(1, abs(x).max(1) / top)
    if need.max() <= 1:
        return x
    hold = np.lib.stride_tricks.sliding_window_view(np.pad(need, (n, n)), 2 * n + 1).max(1)
    g, k, v = np.empty(len(x)), np.exp(-1 / (.09 * SR)), 1.0
    for i, h in enumerate(hold.tolist()):
        v = h if h > v else h + (v - h) * k
        g[i] = v
    w = np.hanning(2 * n + 1)
    g = np.convolve(np.pad(g, n, "edge"), w / w.sum(), "valid")
    return x / np.minimum(g, 10 ** (most / 20))[:, None]


def build(n):
    x = SOUNDS[n]()
    x = x * 10 ** ((LEVEL[n] + SIDE - loud(x)) / 20)
    pk = abs(x).max()
    x = tame(x)
    after = abs(x).max()
    if after > .97:
        # (turned down whole, never clipped)
        x = x * .97 / after
    OUT.mkdir(parents=True, exist_ok=True)
    tmp = OUT / f".{n}.ogg"
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f64le", "-ar", str(SR), "-ac", "2", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", str(tmp)], input=x.tobytes(), check=True)
    os.replace(tmp, OUT / f"{n}.ogg")
    q = int(.25 * SR)
    r = [int(20 * np.log10(np.sqrt((x[i:i + q] ** 2).mean()) + 1e-6)) for i in range(0, len(x) - q, q)]
    return f"{n:10s} {len(x) / SR:5.2f} s, loudest {loud(x) - SIDE:6.1f} (as mono), highest {pk:.2f}, held {max(0, 20 * np.log10(pk / max(after, 1e-9))):.1f} dB | {' '.join(map(str, r[:32]))}"


LEAD = 3    # (the strike's clock starts this far under 0: NlClock.LEAD; a mix starts there)


# heard only by one who is looking at him go (NlClient.hears): a mix for a film leaves it out unless the film does (--seen)
LOOKING = {"twinkle"}


def listen(f, seen=False):
    """A strike's cues mixed as the game does (a stereo voice whole, a mono one 0.596 a side; then its limiter: the peak held, let go over 200 ms), and its loudness."""
    y = np.zeros(((56 + LEAD) * SR, 2))
    for t, role, vol, pitch in (l.split() for l in open(f)):
        if role in LOOKING and not seen:
            continue
        ch = int(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=channels", "-of", "csv=p=0", str(OUT / f"{role}.ogg")], capture_output=True, check=True, text=True).stdout)
        r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(OUT / f"{role}.ogg"), "-f", "f32le", "-"], capture_output=True, check=True)
        x = np.frombuffer(r.stdout, np.float32).astype(float).reshape(-1, ch) * min(float(vol), 1) * (1 if ch == 2 else .596)
        at = np.arange(0, len(x) - 1, float(pitch))
        x = np.column_stack([np.interp(at, np.arange(len(x)), x[:, c % ch]) for c in (0, 1)])
        i = int((float(t) + LEAD) * SR)
        y[i:i + len(x)] += x[:len(y) - i]
    lp, n = 1.0, 1024
    red, o = [], np.empty_like(y)
    rel = np.exp(-np.arange(n) / (.2 * SR))
    for b in range(0, len(y), n):
        k = y[b:b + n]
        pk = max(1.0, abs(k).max())
        g = np.maximum(max(lp, pk) * rel[:len(k)], pk)
        lp = g[-1]
        o[b:b + n] = k / g[:, None]
        red.append(-20 * np.log10(g.max()))
    db = lambda a, w=.4: 10 * np.log10((o[int(a * SR):int((a + w) * SR)] ** 2).mean() + 1e-9)
    print(f, "limiter at most", round(min(red), 1))
    for s in range(0, 54 + LEAD):
        w = max(db(s + q * .2) for q in range(5))
        print(f"{s - LEAD:3d} s {w:6.1f} limiter {min(red[int(s * SR / n):int((s + 1) * SR / n)]):5.1f} " + "#" * max(0, int(45 + w)))
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f64le", "-ar", str(SR), "-ac", "2", "-i", "-", "-b:a", "192k", str(f).replace(".txt", ".mp3")], input=o.tobytes(), check=True)


if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("--takes")
    a.add_argument("--only")
    a.add_argument("--out")
    a.add_argument("--seen", action="store_true")
    a.add_argument("--listen", nargs="*", help="cue files (NlSoundsTest with NL_CUES=DIR) to mix, instead of building")
    a = a.parse_args()
    if a.listen:
        for f in a.listen:
            listen(f, a.seen)
        sys.exit()
    TAKES = Path(a.takes) if a.takes else TAKES
    OUT = Path(a.out) if a.out else OUT
    with ThreadPoolExecutor(6) as ex:
        for s in ex.map(build, a.only.split(",") if a.only else SOUNDS):
            print(s)
