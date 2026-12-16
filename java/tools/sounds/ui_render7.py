#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 7 (2026-12-06): the blade slides, gentle and light.

Kyle on round 6's slides (ui_render6.py): "dont like any of the blade slides, theyre too sudden and solid". So nothing
struck here: each blade's sound swells in over 25-40 ms, is mostly the glide's own friction drawn through soft, light
material (felt, cloth, a thin padded skin: a few heavily damped modes for colour, not a body), a hint of air, and a long
soft tail-off (no seat). Quiet: one blade about -36 dBA, the run blending into one soft cascade with a hint of each
blade. Still C Padded's family, still at the real stagger (UplinkState.openBlades: 0.04 + 0.026 j s), varied per blade
(its band moved up to +-4% at random, never stepping a scale; +-3 ms; a swell then a fall across the run).

  G1  felt glide    a light slider drawn over felt: the friction through a thin felt-damped skin, a touch of air
  G2  silk          lighter and airier: a cloth-covered edge sliding, higher and softer, the most air (still not a whoosh)
  G3  brush         lower and softest: a felt brush passing, the gentlest swell and the longest tail

Each as one blade, and as the six- and three-blade openings, with C's open sound under them and without.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render7.py          # into review7/
"""
import argparse
import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

import numpy as np
from scipy.signal import resample_poly

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
from ui_render import SR, eq, fade, follow, loud50, moving, noise, peak1, place, write_ogg
from ui_render4 import CLAMPED_PLATE, modal

import pedalboard as pb

OUT = r2.REPO / "docs/round-2026-12-06-uisound/review7"
C = r5.PALETTES["c"]
BLADE_START, BLADE_STAGGER = 0.04, 0.026
BLADE_LEVEL = -36.0
KINDS = {
    #     band lo, hi   rise s  tail tau s  skin f0  skin mix  air mix  air band      texture
    "g1": (450, 2200, 0.030, 0.15, 950, 0.45, 0.12, (900, 3200), 0.25),
    "g2": (800, 3600, 0.025, 0.12, 1500, 0.30, 0.25, (1400, 4500), 0.20),
    "g3": (300, 1500, 0.040, 0.18, 700, 0.40, 0.08, (700, 2400), 0.30),
}


def swell(n, rise, tau):
    """A soft swell in over `rise` s (raised cosine squared: no edge), then a long exponential tail-off (tau)."""
    t = np.arange(n) / SR
    up = np.where(t < rise, (0.5 - 0.5 * np.cos(np.pi * np.clip(t / rise, 0, 1))) ** 2, 1.0)
    return up * np.exp(-np.clip(t - rise * 0.6, 0, None) / tau)


def texture(n, seed, depth):
    """Felt's slow unevenness: a smooth random level wander (~25-60 Hz content, no grit), 1 +- depth."""
    w = noise(n / SR, seed)
    w = eq(w, ("lp", 40), ("lp", 40))
    w = w / (np.abs(w).max() + 1e-9)
    return 1 + depth * w


def glide(seed, kind, shift, dur=0.5):
    lo, hi, rise, tau, f0, skin_mix, air_mix, (alo, ahi), tex = KINDS[kind]
    n = int(dur * SR)
    env = swell(n, rise, tau) * texture(n, seed + 5, tex)
    fr = noise(dur, seed)
    # the band: soft slopes, its centre easing down a little as the blade slows (a glide, not a sweep: ~1/4 octave)
    fr = eq(fr, ("hp", lo * shift), ("lp", hi * shift))
    cut = hi * shift * (0.85 + 0.15 * np.exp(-np.arange(n) / SR / tau))
    fr = moving(fr, pb.LowpassFilter(hi), "cutoff_frequency_hz", cut)
    fr = peak1(fr * env)
    # the thin padded skin it slides over: a few heavily damped modes, light, for colour
    skin_modes = r5.shape(r5.damped(f0 * shift, CLAMPED_PLATE, 0.012, [1.0, 0.6, 0.4, 0.3, 0.2, 0.1], 1.0), C.button)
    skin = peak1(modal(fr * 0.5, skin_modes, dur))
    air = noise(dur, seed + 9)
    air = peak1(eq(air, ("hp", alo), ("hp", alo), ("lp", ahi), ("lp", ahi)) * swell(n, rise * 1.3, tau * 0.8))
    x = fr * (1 - skin_mix) + skin * skin_mix + air * air_mix
    x = eq(x, ("hp", 150), ("hs", 4500, -4), ("lp", 7000))
    # trim at -45 dB and fade the very end
    env2 = follow(x, 1.0, 10)
    last = np.nonzero(env2 > env2.max() * r2.db(-45))[0][-1]
    return fade(x[:last + 1], 0.0, 40)


def run(kind, n, seed0):
    rng = np.random.default_rng(seed0)
    shifts = 1 + rng.uniform(-0.04, 0.04, n)
    times = BLADE_START + BLADE_STAGGER * np.arange(n) + rng.uniform(-0.003, 0.003, n)
    k = np.arange(n) / max(n - 1, 1)
    gains = -2.0 * (1 - np.sin(np.pi * np.clip(k * 1.25, 0, 1))) - 2.0 * k
    one = glide(seed0, kind, 1.0)
    g = BLADE_LEVEL - loud50(one)                    # every blade at the level one blade alone sits at
    parts = [(float(times[j]), glide(seed0 + 17 * j, kind, float(shifts[j])) * r2.db(g), float(gains[j])) for j in range(n)]
    return one * r2.db(g), place(0.75, parts)


def build():
    c_open = r3.finish(r5.build(C, 2000)["open"], "open")     # round 5's C open, as picked
    out = {}
    for kind, seed0 in (("g1", 1100), ("g2", 1200), ("g3", 1300)):
        one, six = run(kind, 6, seed0)
        _, three = run(kind, 3, seed0 + 50)
        out[f"{kind}_blade"] = one
        out[f"{kind}_run6"] = six
        out[f"{kind}_run3"] = three
        out[f"{kind}_run6_open"] = place(0.75, [(0, c_open, 0), (0, six, 0)])
        out[f"{kind}_run3_open"] = place(0.75, [(0, c_open, 0), (0, three, 0)])
    return out


# ---------------------------------------------------------------- the select: inspired by the game's click

# Kyle: "itll be inspired by the sound not the same", "i want the same sort of body as it but inspired". So the body is
# matched to the game's click (analysed from the local asset cache, never copied or shipped; --fit REF re-runs the
# match): a short, dry plastic body near 1.28 kHz, set going by a few milliseconds of noise (so it starts grainy and
# turns tonal, as the click's does, not a struck ring), falling ~10 dB by 8 ms and ~18 dB by 12 ms, at the click's
# balance against its tick. The three differ only in the front and the small details:
#   P1  snap        a grainy tick (a burst of three micro-grains, 3-9 kHz, ~2 ms) into the body: closest in feel
#   P2  latch       a cleaner, shorter tick and a hint of a latch: a tiny second snap 7 ms after, higher and quieter
#   P3  precise     a clean band-limited micro-transient, the latch, and a faint electronic edge (a 5 ms 3.4 kHz glint)
# (Hz, gain): the click's spectral peaks as measured (dB under the strongest, as amplitude); our own modes placed there
BODY = [(266, 0.33), (894, 0.25), (958, 0.34), (1044, 0.22), (1281, 1.0), (1507, 0.25), (1596, 0.17), (1830, 0.19),
        (2414, 0.17), (2487, 0.32)]
# from --fit and a check of the best few: the body's envelope and band balance against the click's (see fit_body)
FIT = {"exc_ms": 3.0, "t60": 0.013, "tick_db": -8.0, "delay_ms": 3.0, "grain_db": -7.0, "direct_db": -12.0, "tail_db": -15.0}
SELECT_PITCH = 1.3
REF_LEVEL = -25.0     # the click as the wheel plays its select (pitch 1.3, volume 0.6): loudest 50 ms, dBA (measured)


def noise_burst(seed, ms, lo, hi, decay_ms=None):
    n = int((ms + 3) / 1000 * SR)
    x = eq(noise(n / SR, seed), ("hp", lo), ("hp", lo), ("lp", hi), ("lp", hi))
    t = np.arange(n) / SR * 1000
    env = np.clip(t / 0.3, 0, 1) * np.exp(-t / (decay_ms or ms / 2.5)) * (t < ms + 2)
    return x * env


def body(seed, exc_ms, t60, length=0.08, tail_db=-60.0):
    """The dry plastic body: a noise burst exc_ms long through the click's modes (Faust pm.modeFilter): a quick fall
    (t60 on the main mode, the others shorter), and under it the same modes ringing on faintly (tail_db, t60 0.08)."""
    exc = noise_burst(seed, exc_ms, 700, 3500)
    modes = [(f, t60 * (1281 / f) ** 0.5 if f > 500 else t60 * 1.2, g) for f, g in BODY]
    x = peak1(modal(exc, modes, length))
    if tail_db > -59:
        tail = peak1(modal(exc, [(f, 0.08, g) for f, g in BODY], length))
        x = peak1(x + tail * r2.db(tail_db) * 3)
    return x


def grain(seed, length=0.025):
    """The plastic's grain: a dry broadband rustle (2-9 kHz) dying over ~20 ms under the body, so it is crisp, not a
    pure ring."""
    n = int(length * SR)
    x = eq(noise(length, seed), ("hp", 2000), ("hp", 2000), ("lp", 9000))
    t = np.arange(n) / SR * 1000
    return peak1(x * np.clip(t / 0.5, 0, 1) * np.exp(-t / 6.0))


def snap(kind, fit=FIT, seed=7000):
    d = fit["delay_ms"] / 1000
    direct = peak1(noise_burst(seed + 11, fit["exc_ms"], 700, 5000))       # the excitation heard as it sets the body going
    b = place(0.08, [(d, body(seed, fit["exc_ms"], fit["t60"], tail_db=fit["tail_db"]), 0), (d * 0.5, grain(seed + 9), fit["grain_db"]),
                     (d, direct, fit["direct_db"])])
    if kind == "p1":
        grains = place(0.006, [(0.0, noise_burst(seed + 1, 0.8, 3000, 9000), 0), (0.0007, noise_burst(seed + 2, 0.7, 3000, 9000), -2),
                               (0.0015, noise_burst(seed + 3, 0.8, 3000, 9000), -4)])
        x = place(0.08, [(0, peak1(grains), fit["tick_db"]), (0, b, 0)])
    elif kind == "p2":
        tick = peak1(noise_burst(seed + 1, 1.1, 3500, 8500, 0.5))
        latch = peak1(modal(noise_burst(seed + 4, 1.5, 1500, 5000), [(1720, 0.012, 1.0), (3150, 0.008, 0.5)], 0.03))
        x = place(0.08, [(0, tick, fit["tick_db"]), (0, b, 0), (0.007 + d, latch, -12)])
    else:
        n = int(0.0012 * SR)
        imp = np.zeros(n + 200)
        imp[:n] = np.hanning(n)
        tick = peak1(eq(imp * np.sign(np.sin(np.linspace(0, 6 * np.pi, n + 200))), ("hp", 3000), ("lp", 9000)))
        latch = peak1(modal(noise_burst(seed + 4, 1.2, 1500, 5000), [(1760, 0.010, 1.0), (3300, 0.007, 0.5)], 0.03))
        t = np.arange(int(0.005 * SR)) / SR
        glint = np.sin(2 * np.pi * 3400 * t + 1.5 * np.sin(2 * np.pi * 850 * t)) * np.hanning(len(t))
        x = place(0.08, [(0, tick, fit["tick_db"] + 1), (0, b, 0), (0.0065 + d, latch, -11), (0.002, glint, -21)])
    x = eq(x, ("hp", 150), ("lp", 12000))
    env = follow(x, 0.3, 5)
    last = np.nonzero(env > env.max() * r2.db(-50))[0][-1]
    return fade(x[:last + 1], 0.0, 6)


def pitch(x, p):
    return resample_poly(x, 10, int(round(10 * p)))


def selects():
    out = {}
    for k in ("p1", "p2", "p3"):
        x = snap(k)
        played = pitch(x, SELECT_PITCH)
        g = REF_LEVEL - loud50(played)
        out[f"{k}_base"] = x * r2.db(g)
        out[f"{k}_select"] = played * r2.db(g)
    return out


def anatomy(x):
    """Per-ms envelopes (dB, peak 0) of the body band (1-2 kHz) and the tick band (3-8 kHz) over 25 ms from the onset,
    and the energy shares of six bands: what fit_body matches."""
    from scipy.signal import butter, hilbert, sosfiltfilt
    i = int(np.nonzero(np.abs(x) > np.abs(x).max() * 0.05)[0][0])
    x = x[max(i - int(0.0005 * SR), 0):][:int(0.03 * SR)]
    out = []
    for lo, hi in ((1000, 2000), (3000, 8000)):
        e = np.abs(hilbert(sosfiltfilt(butter(4, [lo, hi], "bp", fs=SR, output="sos"), x)))
        out.append(np.array([20 * np.log10(e[int(k * SR / 1000):int((k + 1) * SR / 1000)].max() / e.max() + 1e-9) for k in range(25)]))
    E = np.abs(np.fft.rfft(x, 8192)) ** 2
    f = np.fft.rfftfreq(8192, 1 / SR)
    shares = np.array([E[(f >= a) & (f < b)].sum() for a, b in ((0, 500), (500, 1000), (1000, 2000), (2000, 4000), (4000, 8000), (8000, 24000))])
    return out[0], out[1], 100 * shares / shares.sum()


def fit_body(ref_path):
    """Grid-search the body's excitation length and t60 and the tick's level against the reference's anatomy."""
    import soundfile as sf
    r, sr = sf.read(ref_path)
    r = resample_poly(r.mean(axis=1) if r.ndim == 2 else r, SR, sr)
    rb, rt, rs = anatomy(r)
    best = None
    import itertools
    for exc_ms, t60, tick_db, delay_ms, grain_db, direct_db, tail_db in itertools.product(
            (3.0, 4.0), (0.010, 0.013, 0.016, 0.02), (-10.0, -8.0, -5.0), (2.0, 3.0, 4.0), (-10.0, -7.0, -5.0), (-12.0, -6.0),
            (-18.0, -15.0, -12.0)):
            if True:
                fit = {"exc_ms": exc_ms, "t60": t60, "tick_db": tick_db, "delay_ms": delay_ms, "grain_db": grain_db,
                       "direct_db": direct_db, "tail_db": tail_db}
                b, t, sh = anatomy(snap("p1", fit))
                score = np.mean((np.maximum(b, -30) - np.maximum(rb, -30)) ** 2) + 0.5 * np.mean((np.maximum(t, -30) - np.maximum(rt, -30)) ** 2) \
                    + 0.3 * np.sum((sh - rs) ** 2) / 100
                if best is None or score < best[0]:
                    best = (score, fit, b, t, sh)
    print("reference body", np.round(rb).astype(int).tolist(), "tick", np.round(rt).astype(int).tolist(), "shares", np.round(rs, 1).tolist())
    print("best", best[1], "score", round(best[0], 1))
    print("ours      body", np.round(best[2]).astype(int).tolist(), "tick", np.round(best[3]).astype(int).tolist(), "shares", np.round(best[4], 1).tolist())
    return best[1]


def check(sounds):
    bad = []
    for name, x in sounds.items():
        m = r2.measure(x)
        flags = []
        if "open" not in name and not name.startswith("p"):
            if m["attack_ms"] < 15:
                flags.append("sudden")          # its loudest moment must come after a swell, not on a strike
            if m["top_rise_ms"] < 8 and m["hi2k"] > 0.005:
                flags.append("snap")
        if m["peak_db"] > -3:
            flags.append("hot")
        if m["hi8k"] > (0.10 if name.startswith("p") else 0.004):     # (the click as the wheel plays it: 6.2% over 8 kHz)
            flags.append("hi8k")
        if m["ends"] > 1e-3:
            flags.append("ends")
        print(f"  {name:14s} {m['len_ms']:4.0f} ms  peak {m['peak_db']:5.1f}  {m['loud50']:6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  >2k {m['hi2k'] * 100:4.1f}%  >8k {m['hi8k'] * 100:5.3f}%  attack {m['attack_ms']:5.1f}  top rise {m['top_rise_ms']:5.1f}  {' '.join(flags)}")
        if flags:
            bad.append(f"{name}: {' '.join(flags)}")
    return bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--fit", type=Path, help="the game's click_stereo.ogg (local asset cache): match the body, print, exit")
    args = ap.parse_args()
    if args.fit:
        fit_body(args.fit)
        return
    sounds = {k: fade(v, 0.0, 3.0) for k, v in {**build(), **selects()}.items()}
    bad = check(sounds)
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for n, x in sounds.items():
            write_ogg(x, tmp / f"{n}.ogg")
        dst = args.out / "sounds"
        if dst.exists():
            shutil.rmtree(dst)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(tmp, dst)
    for p in sorted((args.out / "sounds").glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.relative_to(args.out)}")


if __name__ == "__main__":
    main()
