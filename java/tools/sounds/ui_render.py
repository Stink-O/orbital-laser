#!/usr/bin/env python3
"""The Uplink's own interface sounds, round 2 (2026-12-06): three candidate sets built with a real toolchain.

Round 1 (ui_synth.py: plain numpy) was "all slop" to Kyle: hand-made synthesis read as gamey and synthetic, and it sat
very dark (centroids 160-690 Hz, nothing over 2 kHz) and quiet. This round builds the same twelve sounds from Surge XT
voices played through DawDreamer, layered, with studio effects (Spotify Pedalboard's compressor, filters, saturation
and freeverb rooms; a Dattorro plate compiled by DawDreamer's Faust), and every sound measured with librosa against the
targets below. No notes stepping a scale, no chimes, no clicks or taps on their own: each sound is a body with weight
(a knock, a thud, a lock), the top eased in, a short room or plate behind it.

  A  servo    a precise machine: knocks with body, latches seating, a small motor spinning up into a lock
  B  signal   glitched data over weight: grains repeated, the sample rate dropped, hard gates, a low thump under
  C  bulkhead heavy and cinematic: deep thuds of a big metal structure, air moving, a dark plate

The twelve and the calls they replace are listed in ui_synth.py's docstring (round 1's inventory, unchanged).

Patches: ui_patches.json beside this file (Surge parameters as data; no Surge factory preset or wavetable is used or
even installed). Toolchain (local, never shipped; only the rendered audio is): $ORBITAL_AUDIO_TOOLS, see its
README.md. Run with that venv's Python, under the port's memory cap:

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_render.py            # all sets into review2/
    ... ui_render.py --check                 # measure only
    ... ui_render.py --sheet out.png         # also a spectrogram contact sheet (for looking at, not committed)

Levels: each sound's loudest 50 ms, A-weighted, sits at LEVEL (the game's click as the wheel plays it today measures
about -22 dBA the same way): round 1 sat 3-12 dB under it, these sit at it or up to 2 dB over for the big moments,
hover 7 dB under. 48 kHz mono .ogg, faded at both ends, no DC, peaks under -1 dBFS. Deterministic: Surge's random
sources are left out, noise comes from fixed numpy seeds, ffmpeg encodes bitexact.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

for _v in ("OMP_NUM_THREADS", "OPENBLAS_NUM_THREADS", "MKL_NUM_THREADS", "NUMBA_NUM_THREADS"):
    os.environ.setdefault(_v, "1")
import numpy as np  # noqa: E402
from scipy.io import wavfile  # noqa: E402
from scipy.signal import bilinear, butter, fftconvolve, lfilter, sosfilt  # noqa: E402

try:
    import dawdreamer as daw  # noqa: E402
    import librosa  # noqa: E402
    import pedalboard as pb  # noqa: E402
except ImportError as e:
    sys.exit(f"ui_render: {e}: run it with $ORBITAL_AUDIO_TOOLS/venv/bin/python (see the docstring)")

SR = 48000
NAMES = ["open", "close", "hover", "turn", "select", "on", "off", "confirm", "load", "deny", "warn", "stop"]
TOOLS = Path(os.environ.get("ORBITAL_AUDIO_TOOLS", "audio-tools")).expanduser()
SURGE = TOOLS / "surge-xt-1.3.4" / "Surge XT.vst3"
HERE = Path(__file__).resolve().parent
PATCHES = json.loads((HERE / "ui_patches.json").read_text())
REPO = HERE.parents[1]
OUT = REPO / "docs/round-2026-12-06-uisound/review2"
CACHE = TOOLS / "cache" / "ui_render"

# loudest 50 ms, A-weighted dB; the same for every set so they compare fairly
LEVEL = {"hover": -29.0, "turn": -24.5, "select": -23.5, "on": -23.0, "off": -24.0, "confirm": -22.5, "load": -20.5,
         "deny": -22.5, "warn": -21.5, "stop": -21.0, "open": -22.5, "close": -23.5}
MAX_LEN = {"hover": 0.22, "turn": 0.42, "select": 0.48, "on": 0.52, "off": 0.52, "confirm": 0.66, "load": 1.05,
           "deny": 0.48, "warn": 0.75, "stop": 1.05, "open": 0.78, "close": 0.72}
# what the checks hold every sound to (round 1 for comparison: centroid 160-690 Hz, >2 kHz 0.0-0.2%)
CENTROID = (480.0, 2000.0)   # Hz, energy-weighted: present, not dark, not bright; lower floors where weight is the point
CENTROID_LOW = {"load": 340.0, "stop": 340.0, "warn": 340.0, "deny": 340.0, "open": 440.0, "close": 440.0}
MAX_HI4K = 0.06              # energy share over 4 kHz
MAX_HI8K = 0.006             # over 8 kHz: no sizzle
MIN_TOP_RISE_MS = 0.8        # 2-8 kHz band, 10->90% rise: no snap or snare on a front (a knock's 2-3 ms is fine)
MAX_TAIL_TOP_DB = -24.0      # over 2 kHz in the tail (the last 40%, 150 ms past the peak at least), against the whole sound: no hiss left in a tail
PEAK_MAX = -1.0              # dBFS
EASE_MS = 10.0               # ease_top on every sound's front
TRIM_DB = -46.0              # a tail ends where it falls this far under the peak


# ---------------------------------------------------------------- Surge XT through DawDreamer

def cutoff_n(hz):
    """Surge's filter cutoff, Hz to its normalised value (-60..+70 semitones round A440)."""
    return float(np.clip((12 * np.log2(hz / 440.0) + 60) / 130, 0, 1))


def pitch_n(semis):
    """'A Pitch' (+-7 semitones) to its normalised value."""
    return float(np.clip(0.5 + semis / 14.0, 0, 1))


def _parse(text):
    """Surge's display text to (number in base units, unit family), or None for a name."""
    t = text.strip()
    parts = t.split()
    if not parts:
        return None
    try:
        v = float("-inf") if parts[0] == "-inf" else float(parts[0])
    except ValueError:
        return None
    unit = parts[1] if len(parts) > 1 else ""
    scale = {"kHz": 1000.0, "ms": 0.001, "s": 1.0}.get(unit, 1.0)
    fam = {"kHz": "Hz", "ms": "s"}.get(unit, unit)
    return v * scale, fam


class Surge:
    """Renders patches from ui_patches.json; resolves display texts to normalised values (cached on disk)."""

    def __init__(self):
        if not SURGE.exists():
            sys.exit(f"ui_render: no Surge XT at {SURGE} (see $ORBITAL_AUDIO_TOOLS/README.md)")
        CACHE.mkdir(parents=True, exist_ok=True)
        self.norm_file = CACHE / "norms.json"
        self.norms = json.loads(self.norm_file.read_text()) if self.norm_file.exists() else {}
        self._res = None
        self.idx = None

    def _resolver(self):
        if self._res is None:
            self._res_eng = daw.RenderEngine(SR, 64)
            self._res = self._res_eng.make_plugin_processor("resolve", str(SURGE))
            self.idx = {d["name"]: d["index"] for d in self._res.get_parameters_description()}
        return self._res

    def norm(self, name, value):
        if isinstance(value, dict):
            return float(value["n"])
        key = f"{name}={value}"
        if key in self.norms:
            return self.norms[key]
        syn = self._resolver()
        i = self.idx[name]
        want = _parse(value)

        def text(v):
            syn.set_parameter(i, v)
            return syn.get_parameter_text(i)
        lo_t, hi_t = _parse(text(0.0)), _parse(text(1.0))
        if want is None or lo_t is None or hi_t is None or want[1] != lo_t[1]:
            found = None                      # a name: scan
            for k in range(1001):
                if text(k / 1000) == value:
                    found = k / 1000
                    break
            if found is None:
                raise KeyError(f"Surge: {name} has no value {value!r}")
            n = found
        else:                                 # a number: bisect (every continuous control rises with its value)
            target = want[0]
            lo, hi = 0.0, 1.0
            for _ in range(40):
                mid = (lo + hi) / 2
                if _parse(text(mid))[0] < target:
                    lo = mid
                else:
                    hi = mid
            n = min((lo, hi), key=lambda v: abs(_parse(text(v))[0] - target))
            got = _parse(text(n))[0]
            tol = max(abs(target) * 0.03, 0.02 if want[1] in ("dB", "%", "semitones", "") else 0.0005)
            if abs(got - target) > tol and not (np.isinf(target) and np.isinf(got)):
                raise ValueError(f"Surge: {name} can't be {value!r} (closest {text(n)})")
        self.norms[key] = n
        self.norm_file.write_text(json.dumps(self.norms, indent=0, sort_keys=True))
        return n

    def render(self, patch, note, hold, length, vel=100, over=None, auto=None):
        """One MIDI note of `patch` (held `hold` s) rendered for `length` s, mono. `over`: parameters over the patch;
        `auto`: {parameter: per-sample normalised values} from the note's start."""
        params = {k: v for k, v in PATCHES[patch].items() if not k.startswith("_")}
        params.update(over or {})
        key = json.dumps([str(SURGE.parent.name), patch, params, note, hold, length, vel,
                          {k: hashlib.sha1(np.asarray(v, np.float32).tobytes()).hexdigest() for k, v in (auto or {}).items()}],
                         sort_keys=True)
        h = hashlib.sha1(key.encode()).hexdigest()[:20]
        cf = CACHE / f"{patch}-{h}.npy"
        if cf.exists():
            return np.load(cf)
        norms = {k: self.norm(k, v) for k, v in params.items()}
        names = list((auto or {}).keys())
        with tempfile.TemporaryDirectory() as tmp:     # rendered alone in a fresh process: see surge_worker.py
            job, res = Path(tmp) / "job.npz", Path(tmp) / "out.npy"
            meta = {"surge": str(SURGE), "norms": norms, "note": note, "vel": vel, "hold": hold, "length": length,
                    "auto": names}
            np.savez(job, meta=json.dumps(meta), **{f"auto{i}": np.asarray(auto[k], np.float64) for i, k in enumerate(names)})
            subprocess.run([sys.executable, str(HERE / "surge_worker.py"), str(job), str(res)], check=True,
                           stdout=subprocess.DEVNULL)
            out = np.load(res)
        np.save(cf, out)
        return out


S = Surge()


# ---------------------------------------------------------------- building blocks

def t_of(dur):
    return np.arange(int(round(dur * SR))) / SR


def peak1(x):
    return x / (np.abs(x).max() + 1e-12)


def db(g):
    return 10 ** (g / 20)


def fx(x, *plugins):
    return pb.Pedalboard(list(plugins))(np.asarray(x, np.float32)[None, :], SR)[0].astype(np.float64)


def lp(x, hz):
    return fx(x, pb.LowpassFilter(hz))


def hp(x, hz):
    return fx(x, pb.HighpassFilter(hz))


def moving(x, plugin, attr, values, block=64):
    """Run x through a Pedalboard plugin whose `attr` follows `values` (one per sample) block by block."""
    board = pb.Pedalboard([plugin])
    out = np.zeros(len(x))
    for s in range(0, len(x), block):
        setattr(plugin, attr, float(values[min(s, len(values) - 1)]))
        out[s:s + block] = board.process(np.asarray(x[s:s + block], np.float32)[None, :], SR, reset=(s == 0))[0]
    return out


def curve(n, a, b, shape=1.0, log=False):
    """n values eased from a to b (raised cosine on t**shape); geometric when log."""
    k = np.linspace(0, 1, max(n, 1)) ** shape
    k = 0.5 - 0.5 * np.cos(np.pi * k)
    return a * (b / a) ** k if log else a + (b - a) * k


def drop(semis, ms, length):
    """'A Pitch' falling from +semis to 0 over ~ms (exponential), as normalised automation."""
    t = t_of(length)
    return np.array([pitch_n(s) for s in semis * np.exp(-t / (ms / 1000 / 3))])


def noise(dur, seed):
    return np.random.default_rng(seed).standard_normal(int(round(dur * SR)))


def place(total, parts):
    """Sum (time s, signal, gain dB) into one buffer `total` s long."""
    out = np.zeros(int(round(total * SR)))
    for t, x, g in parts:
        i = int(round(t * SR))
        n = min(len(x), len(out) - i)
        if n > 0:
            out[i:i + n] += x[:n] * db(g)
    return out


def fade(x, a_ms=0.0, r_ms=10.0):
    x = x.copy()
    a, r = int(a_ms * SR / 1000), int(r_ms * SR / 1000)
    if a > 1:
        x[:a] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(a) / a)
    if r > 1:
        x[-r:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(r) / r)
    return x


def follow(x, att_ms, rel_ms):
    """Peak envelope follower."""
    a, r = np.exp(-1 / (att_ms * SR / 1000)), np.exp(-1 / (rel_ms * SR / 1000))
    env = np.zeros(len(x))
    e = 0.0
    ax = np.abs(x)
    for i in range(len(x)):
        c = a if ax[i] > e else r
        e = c * e + (1 - c) * ax[i]
        env[i] = e
    return env


def comp(x, thr=-18, ratio=2.5, att=4, rel=70, makeup=0):
    return fx(x, pb.Compressor(threshold_db=thr, ratio=ratio, attack_ms=att, release_ms=rel), pb.Gain(makeup))


def sat(x, drive):
    """Tape-ish saturation: tanh at `drive` dB, the level put back."""
    y = fx(peak1(x) * 0.5, pb.Distortion(drive_db=drive))
    return peak1(y) * np.abs(x).max()


def eq(x, *bands):
    """bands: ('hp', hz) ('lp', hz) ('ls', hz, dB) ('hs', hz, dB) ('pk', hz, dB, q)."""
    ps = []
    for b in bands:
        if b[0] == "hp":
            ps.append(pb.HighpassFilter(b[1]))
        elif b[0] == "lp":
            ps.append(pb.LowpassFilter(b[1]))
        elif b[0] == "ls":
            ps.append(pb.LowShelfFilter(cutoff_frequency_hz=b[1], gain_db=b[2]))
        elif b[0] == "hs":
            ps.append(pb.HighShelfFilter(cutoff_frequency_hz=b[1], gain_db=b[2]))
        elif b[0] == "pk":
            ps.append(pb.PeakFilter(cutoff_frequency_hz=b[1], gain_db=b[2], q=b[3]))
    return fx(x, *ps)


def plate(x, mix, decay=0.55, damp=0.65, bw=0.55, pre_ms=6.0, tail=0.6):
    """A Dattorro plate (Faust's re.dattorro_rev, compiled by DawDreamer), mixed in at `mix` (wet against dry peak)."""
    code = ('import("stdfaust.lib"); process = _ <: re.dattorro_rev(%d, %g, 0.75, 0.625, %g, 0.7, 0.5, %g) :> *(0.5);'
            % (int(pre_ms * SR / 1000), bw, decay, damp))
    y = np.concatenate([x, np.zeros(int(tail * SR))])
    eng = daw.RenderEngine(SR, 64)
    play = eng.make_playback_processor("dry", np.asarray(y, np.float32)[None, :])
    f = eng.make_faust_processor("plate")
    f.set_dsp_string(code)
    if not f.compile():
        raise RuntimeError("faust plate did not compile")
    eng.load_graph([(play, []), (f, ["dry"])])
    eng.render(len(y) / SR)
    wet = eng.get_audio()
    wet = wet.mean(axis=0) if wet.ndim == 2 else wet
    wet = np.asarray(wet, np.float64)[:len(y)]
    wet = np.pad(wet, (0, len(y) - len(wet)))
    wet = hp(wet, 120)
    return y + wet * mix * np.abs(x).max() / (np.abs(wet).max() + 1e-12)


_IRS = {}


def room_ir(rt60, seed, early=((0.0031, 0.5), (0.0057, 0.38), (0.0089, 0.3), (0.0123, 0.22))):
    """A small room's impulse response: a few early reflections, then seeded noise falling by 60 dB over rt60 s and
    darkening as it goes (the walls take the top first)."""
    key = (rt60, seed)
    if key not in _IRS:
        n = int(rt60 * 1.1 * SR)
        t = np.arange(n) / SR
        late = noise(n / SR, seed) * np.exp(-t * 6.91 / rt60) * np.clip(t / 0.006, 0, 1)
        late = moving(late, pb.LowpassFilter(6000), "cutoff_frequency_hz", np.geomspace(5500, 900, n))
        ir = late * 0.35
        for d, g in early:
            ir[int(d * SR)] += g
        _IRS[key] = hp(ir, 140)
    return _IRS[key]


def room(x, mix, rt60=0.16, seed=7, tail=None):
    """A small, dark room (convolution with room_ir), mixed in at `mix` (wet against dry peak)."""
    ir = room_ir(rt60, seed)
    y = np.concatenate([x, np.zeros(len(ir))])
    wet = fftconvolve(y, ir)[:len(y)]
    return y + wet * mix * np.abs(x).max() / (np.abs(wet).max() + 1e-12)


# ---------------------------------------------------------------- the voices (Surge patches, played)

def soft(x, ms):
    """Ease a voice's front in over `ms` (Surge's envelopes jump from 0 to ~4 ms; this is the part between)."""
    return fade(x, ms, 0.0)


def thock(note, decay=70, cut=650, feg=34, drop_ms=12, semis=7.0, length=0.2, vel=100, soft_ms=1.2):
    over = {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{cut} Hz", "A Filter 1 FEG Mod Amount": f"{feg} semitones"}
    return soft(peak1(S.render("thock", note, 0.01, length, vel, over, {"A Pitch": drop(semis, drop_ms, length)})), soft_ms)


def sub(note, decay=180, drop_ms=40, semis=7.0, length=0.5):
    return peak1(S.render("sub", note, 0.01, length, 100, {"A Amp EG Decay": f"{decay} ms"},
                          {"A Pitch": drop(semis, drop_ms, length)}))


def latch(note=76, decay=16, cut=1200, length=0.06, top=2200):
    x = S.render("latch", note, 0.005, length, 100, {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{cut} Hz"})
    return soft(peak1(lp(lp(x, top), top * 1.6)), 2.5)


def servo(note, dur, semis_from, semis_to, cut_from, cut_to, length=None, top=2400):
    length = length or dur + 0.06
    n = int(round(length * SR))
    k = int(round(dur * SR))
    p = np.concatenate([curve(k, semis_from, semis_to, 0.8), np.full(n - k, semis_to)])
    c = np.concatenate([curve(k, cut_from, cut_to, 0.8, log=True), np.full(n - k, cut_to)])
    x = S.render("servo", note, dur, length, 100, None,
                 {"A Pitch": [pitch_n(s) for s in p], "A Filter 1 Cutoff": [cutoff_n(h) for h in c]})
    return peak1(eq(x, ("lp", top), ("lp", top * 1.5)))


def buzz(note, dur, cut=520, top=1500):
    x = S.render("buzz", note, dur, dur + 0.04, 100, {"A Filter 1 Cutoff": f"{cut} Hz"})
    return peak1(eq(x, ("lp", top), ("lp", top * 1.5)))


def data(note, dur, cut=1400):
    return peak1(S.render("data", note, dur, dur + 0.01, 100, {"A Filter 1 Cutoff": f"{cut} Hz"}))


def grit(note, dur, sync_from=8, sync_to=30):
    n = int(round((dur + 0.01) * SR))
    s = curve(n, sync_from, sync_to)
    return peak1(S.render("grit", note, dur, dur + 0.01, 100, None, {"A Osc 1 Sync": np.clip(s / 60, 0, 1)}))


def body(note, decay=140, cut=380, feg=30, length=0.45, semis=5.0, drop_ms=25):
    over = {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{cut} Hz", "A Filter 1 FEG Mod Amount": f"{feg} semitones"}
    return soft(peak1(S.render("body", note, 0.01, length, 100, over, {"A Pitch": drop(semis, drop_ms, length)})), 3.0)


def ring(note, decay=400, cut=500, length=0.7):
    x = S.render("ring", note, 0.01, length, 100, {"A Amp EG Decay": f"{decay} ms", "A Filter 1 Cutoff": f"{cut} Hz"})
    return peak1(eq(x, ("lp", 2800), ("lp", 4000)))


def air(dur, seed, lo_hz, hi_hz, rise=0.5, res=0.15, shape="swell", fall=0.5):
    """Air moving: seeded noise through a 24 dB ladder lowpass sweeping lo->hi (or back), under a swell."""
    x = noise(dur, seed)
    n = len(x)
    k = int(n * rise)
    if shape == "swell":
        cut = np.concatenate([curve(k, lo_hz, hi_hz, 1.0, log=True), curve(n - k, hi_hz, lo_hz, 1.0, log=True)])
        env = np.concatenate([curve(k, 0.0, 1.0, 1.4), curve(n - k, 1.0, 0.0, fall)])
    else:  # "fall": starts open, closes
        cut = curve(n, hi_hz, lo_hz, 0.7, log=True)
        env = np.concatenate([curve(int(n * 0.08), 0.0, 1.0), curve(n - int(n * 0.08), 1.0, 0.0, 0.6)])
    y = moving(x, pb.LadderFilter(mode=pb.LadderFilter.Mode.LPF24, cutoff_hz=lo_hz, resonance=res, drive=1.0),
               "cutoff_hz", cut)
    return peak1(hp(y * env, 90))


# ---------------------------------------------------------------- glitch operations (set B)

def grains(src, starts_ms, len_ms, times_ms, gains_db=None, rates=None, rev=None, total=None):
    """Repeat slices of `src`: slice i starts at starts_ms[i] (or one start for all), is len_ms long (gated with 1 ms
    ramps), lands at times_ms[i], at gains_db[i], its sample rate dropped to rates[i] (Hz, zero-order hold)."""
    m = len(times_ms)
    starts = starts_ms if np.ndim(starts_ms) else [starts_ms] * m
    lens = len_ms if np.ndim(len_ms) else [len_ms] * m
    gains = gains_db if gains_db is not None else [0.0] * m
    total = total or (max(times_ms) + max(lens)) / 1000 + 0.01
    out = np.zeros(int(round(total * SR)))
    for i in range(m):
        a = int(starts[i] * SR / 1000)
        g = src[a:a + int(lens[i] * SR / 1000)].copy()
        if rev is not None and rev[i]:
            g = g[::-1]
        if rates is not None and rates[i]:
            g = srdrop(g, rates[i])
        g = fade(g, 1.6, 1.6)
        j = int(times_ms[i] * SR / 1000)
        n = min(len(g), len(out) - j)
        out[j:j + n] += g[:n] * db(gains[i])
    return out


def srdrop(x, rate):
    """The sample rate dropped to `rate` (zero-order hold: the steps alias), then brought back."""
    y = fx(x, pb.Resample(target_sample_rate=float(rate), quality=pb.Resample.Quality.ZeroOrderHold))
    return y


def crush(x, bits):
    return fx(x, pb.Bitcrush(bit_depth=float(bits)))


def gate(x, pattern_ms):
    """Hard gates: (on ms, off ms) pairs from the start, 0.8 ms ramps."""
    g = np.zeros(len(x))
    t = 0
    r = int(0.0008 * SR)
    for on, off in pattern_ms:
        a, b = int(t * SR / 1000), int((t + on) * SR / 1000)
        seg = np.ones(max(b - a, 0))
        if len(seg) > 2 * r:
            seg[:r] = np.linspace(0, 1, r)
            seg[-r:] = np.linspace(1, 0, r)
        g[a:a + len(seg)] = seg[:max(0, len(g) - a)]
        t += on + off
    return x * g


def tame(x, top=4800):
    """What every glitched part goes through: the aliasing's sizzle off, the 2.5-5 kHz edge softened."""
    return eq(x, ("lp", top), ("lp", top * 1.3), ("hs", 2400, -7), ("hp", 160))


# ---------------------------------------------------------------- set A: servo

def a_set():
    def bus(x, rmix=0.18, pmix=0.0, pdecay=0.5, tail=0.25):
        x = comp(x, -20, 2.5, 3, 60)
        x = eq(x, ("hp", 45), ("pk", 2800, -2, 1.0), ("lp", 7000))
        if pmix:
            x = plate(x, pmix, decay=pdecay, damp=0.7, tail=tail)
        return room(x, rmix, 0.14, 7)

    s = {}
    s["hover"] = bus(place(0.08, [(0, thock(71, 28, 1400, 26, 8, 5, 0.08, soft_ms=3.0), 0), (0.0015, latch(80, 8, 1400, 0.03), -16)]), 0.12)
    s["turn"] = bus(place(0.16, [(0, latch(78, 10), -7), (0.004, thock(65, 40, 1260, 30, 8, 6, 0.1), 0),
                                 (0.042, latch(75, 8), -12), (0.045, thock(67, 30, 1120, 26, 8, 5, 0.1), -6)]), 0.16)
    s["select"] = bus(place(0.2, [(0, latch(77, 12), -9), (0.002, thock(60, 60, 1330, 32, 10, 7, 0.16), 0),
                                  (0.002, sub(40, 70, 18, 5, 0.18), -17)]), 0.18)
    s["on"] = bus(place(0.22, [(0, latch(79, 10, 1500), -6), (0.016, thock(60, 60, 1540, 34, 10, 7, 0.17), 0),
                               (0.016, sub(41, 60, 15, 5, 0.17), -18)]), 0.18)
    s["off"] = bus(place(0.22, [(0, thock(58, 55, 980, 26, 10, 7, 0.16, soft_ms=2.5), 0), (0.0, sub(38, 50, 15, 5, 0.15), -19),
                                (0.026, latch(72, 12, 900, 0.06, 1800), -8)]), 0.15)
    s["confirm"] = bus(place(0.32, [(0, latch(77, 12), -9), (0.002, thock(61, 50, 1330, 30, 10, 7, 0.14), -2),
                                    (0.012, servo(40, 0.06, -4, 3, 500, 1100), -15),
                                    (0.085, latch(74, 14, 1100), -8), (0.088, thock(55, 75, 1260, 32, 12, 7, 0.2), 0),
                                    (0.088, sub(36, 110, 25, 6, 0.22), -14)]), 0.18, 0.10, 0.45)
    s["load"] = bus(place(0.62, [(0, servo(43, 0.22, -7, 6, 380, 1300, top=1500), -12),
                                 (0.226, latch(76, 16, 1300), -2), (0.23, thock(53, 95, 1260, 34, 14, 7, 0.3), 0),
                                 (0.23, sub(33, 230, 45, 7, 0.4), -8), (0.235, ring(52, 140, 900, 0.3), -17)]),
                    0.15, 0.16, 0.6, 0.45)
    s["deny"] = bus(place(0.3, [(0, thock(53, 50, 840, 24, 10, 6, 0.15), 0), (0.0, latch(70, 14, 900, 0.06, 1800), -8),
                                (0.01, gate(buzz(36, 0.12, 420, 900), [(38, 14), (40, 30)]), -13),
                                (0.075, thock(51, 60, 730, 22, 10, 6, 0.15), -2)]), 0.12)
    s["warn"] = bus(place(0.48, [(0, latch(74, 14, 1000), -4), (0.002, thock(53, 70, 1050, 28, 10, 7, 0.2), 0),
                                 (0.002, sub(36, 90, 20, 6, 0.2), -15),
                                 (0.05, gate(buzz(38, 0.11, 420, 900), [(90, 0)]), -14),
                                 (0.19, thock(53, 60, 980, 26, 10, 7, 0.18), -4),
                                 (0.2, gate(buzz(38, 0.11, 420, 900), [(90, 0)]), -15)]), 0.14, 0.08, 0.5)
    s["stop"] = bus(place(0.6, [(0, latch(73, 18, 1100), 0), (0.002, thock(48, 110, 1120, 32, 14, 7, 0.3), 0),
                                (0.002, sub(31, 300, 50, 7, 0.5), -9), (0.004, ring(47, 160, 800, 0.35), -14),
                                (0.02, servo(47, 0.3, 4, -7, 1100, 300, top=1400), -15)]), 0.14, 0.15, 0.6, 0.45)
    s["open"] = bus(place(0.42, [(0, latch(76, 12, 1200), -7), (0.002, thock(62, 40, 1260, 28, 8, 6, 0.12), -5),
                                 (0.02, servo(47, 0.15, -6, 3, 450, 1100, top=1600), -13),
                                 (0.035, air(0.17, 11, 300, 1600, 0.25, 0.2), -15),
                                 (0.19, latch(74, 12, 1000), -10), (0.192, thock(57, 60, 1190, 30, 10, 7, 0.18), -2)]),
                    0.15, 0.06, 0.45)
    s["close"] = bus(place(0.38, [(0, air(0.16, 12, 250, 1100, 0.7, 0.2), -14),
                                  (0.0, servo(45, 0.13, 3, -5, 1000, 400, top=1600), -14),
                                  (0.14, latch(73, 12, 1000), -9), (0.142, thock(56, 65, 1050, 30, 10, 7, 0.2), 0),
                                  (0.142, sub(36, 80, 20, 6, 0.2), -16)]), 0.15, 0.06, 0.45)
    return s


# ---------------------------------------------------------------- set B: signal

def b_set():
    m1 = data(62, 0.30, 1100)          # the material the grains are cut from
    m2 = data(55, 0.30, 800)
    g1 = grit(50, 0.30)
    lowm = data(43, 0.30, 600)

    def bus(x, pmix=0.0, pdecay=0.45, rmix=0.1):
        x = comp(x, -20, 3, 2, 50)
        x = eq(x, ("hp", 45), ("lp", 7500))
        if pmix:
            x = plate(x, pmix, decay=pdecay, damp=0.72, tail=0.4)
        return room(x, rmix, 0.10, 8)

    s = {}
    s["hover"] = bus(place(0.06, [(0, tame(crush(grains(m1, 40, 11, [0], rates=[12000]), 10)), 0),
                                  (0.001, thock(67, 25, 1260, 20, 6, 4, 0.05), -10)]))
    s["turn"] = bus(place(0.12, [(0, tame(crush(grains(m1, [30, 60, 90], 9, [0, 22, 40], [0, -3, -6],
                                                       rates=[11000, 11000, 11000]), 10)), 0),
                                 (0.0, thock(62, 35, 980, 22, 8, 5, 0.1), -8)]))
    s["select"] = bus(place(0.14, [(0, tame(crush(srdrop(gate(m2, [(34, 0)]), 16000), 9)), 0),
                                   (0.001, sub(40, 60, 14, 6, 0.14), -15), (0.001, thock(57, 40, 1120, 24, 8, 6, 0.1), -8)]))
    s["on"] = bus(place(0.2, [(0, tame(crush(grains(m1, [20, 50, 80, 110, 140], [8, 8, 8, 8, 42], [0, 24, 43, 58, 69],
                                                    [-9, -7, -5, -3, 0], rates=[8000, 9500, 11000, 13000, 16000]), 9)), 0),
                              (0.069, thock(60, 50, 1330, 28, 8, 6, 0.13), -5), (0.069, sub(41, 60, 14, 5, 0.13), -18)]))
    s["off"] = bus(place(0.2, [(0, tame(crush(grains(m2, [140, 110, 80, 50, 20], [40, 8, 8, 8, 8], [0, 44, 57, 74, 96],
                                                     [0, -3, -5, -8, -11], rates=[16000, 12000, 9000, 7000, 5500]), 9), 5500), 0),
                               (0.0, thock(55, 50, 980, 24, 8, 6, 0.13), -5), (0.0, sub(38, 50, 14, 5, 0.12), -19)]))
    s["confirm"] = bus(place(0.24, [(0, tame(crush(srdrop(gate(m1, [(24, 0)]), 16000), 9)), -2),
                                    (0.044, tame(crush(srdrop(gate(m2[2400:], [(46, 0)]), 14000), 9)), 0),
                                    (0.044, sub(38, 110, 20, 6, 0.2), -13), (0.044, thock(55, 50, 1190, 26, 8, 6, 0.12), -8)]),
                       0.08)
    times = [0, 38, 70, 97, 120, 139, 155, 168, 179, 188, 196, 203, 209, 214, 219, 223]
    build = tame(crush(grains(g1, [20 + 9 * i for i in range(16)], 7, times, list(np.linspace(-16, -3, 16)),
                              rates=list(np.geomspace(6000, 20000, 16))), 9), 6000)
    hit = tame(crush(srdrop(gate(m2, [(60, 0)]), 15000), 8))
    echo = tame(crush(grains(m2, 40, 14, [0, 32, 64], [-6, -11, -16], rates=[11000, 8000, 6000]), 8), 5000)
    s["load"] = bus(place(0.62, [(0, build, -4), (0.232, sub(31, 240, 40, 7, 0.4), -10), (0.232, thock(50, 80, 1190, 30, 10, 7, 0.25), -4),
                                 (0.232, hit, -2), (0.30, echo, -2)]), 0.12, 0.55)
    stuck = srdrop(crush(grains(lowm, 50, 18, [0, 30, 60, 90], [0, 0, 0, 0]), 8), 9000)
    s["deny"] = bus(place(0.16, [(0, tame(stuck, 5000), 0), (0.0, thock(48, 45, 840, 22, 8, 5, 0.12), -4),
                                 (0.09, thock(46, 40, 700, 20, 8, 5, 0.06), -7)]))
    pulse = gate(srdrop(crush(buzz(40, 0.08, 900) * 0.6 + lowm[:int(0.08 * SR) + 1920] * 0.4, 8), 8000), [(18, 9)] * 4)
    s["warn"] = bus(place(0.4, [(0, tame(pulse, 5000), 0), (0.0, sub(36, 100, 20, 6, 0.2), -15),
                                (0.15, tame(pulse, 5000), -2), (0.15, sub(36, 90, 20, 6, 0.2), -18)]), 0.07)
    freeze = tame(crush(grains(m1, 70, 12, [0, 16, 31, 45, 58, 70], [0, -2, -4, -7, -10, -14],
                               rates=[16000, 11000, 8000, 6000, 4500, 3500]), 7), 5000)
    s["stop"] = bus(place(0.6, [(0, tame(crush(srdrop(gate(m2, [(45, 0)]), 15000), 7)), 0),
                                (0.0, sub(31, 300, 45, 7, 0.5), -9), (0.0, thock(45, 90, 1050, 30, 12, 7, 0.25), -4),
                                (0.05, freeze, -3)]), 0.12, 0.55)
    mat = tame(crush(grains(m1, [150, 120, 90, 60, 30], 10, [0, 70, 120, 155, 180], [-15, -11, -8, -5, -3],
                            rates=[7000, 8500, 10000, 12000, 14000], rev=[1, 1, 1, 1, 1]), 9))
    s["open"] = bus(place(0.36, [(0, mat, 0), (0.195, tame(crush(srdrop(gate(m1[4800:], [(40, 0)]), 16000), 9)), 0),
                                 (0.195, thock(60, 45, 1260, 26, 8, 6, 0.12), -6), (0.195, sub(40, 60, 14, 5, 0.14), -19)]), 0.07)
    dis = tame(crush(grains(m2, [20, 60, 100, 140, 180], [36, 10, 10, 10, 10], [0, 50, 85, 128, 180],
                            [0, -5, -10, -15, -20], rates=[15000, 11000, 8000, 6000, 4500]), 9), 3600)
    s["close"] = bus(place(0.3, [(0, dis, 0), (0.0, thock(52, 55, 910, 24, 8, 6, 0.14), -5),
                                 (0.0, sub(36, 70, 16, 5, 0.15), -18)]), 0.07)
    return s


# ---------------------------------------------------------------- set C: bulkhead

def c_set():
    def bus(x, pmix=0.22, pdecay=0.6, tail=0.5, drive=6):
        x = sat(x, drive)
        x = comp(x, -22, 3, 6, 90)
        x = eq(x, ("hp", 40), ("ls", 160, -3), ("pk", 1300, 3.5, 0.8), ("pk", 2300, 3.0, 1.0), ("lp", 5500))
        return plate(x, pmix, decay=pdecay, damp=0.74, bw=0.62, pre_ms=10, tail=tail)

    def face(note, decay=24, g=0.08):
        """the struck face of the panel: a low latch, kept under 1.8 kHz"""
        return latch(note, decay, 1000, g, 2400)

    s = {}
    s["hover"] = bus(place(0.09, [(0, body(61, 40, 1820, 26, 0.09, 4, 12), 0), (0.001, face(66, 14), -6),
                                  (0, air(0.05, 21, 500, 1800, 0.3), -16)]), 0.12, 0.45, 0.12, 4)
    s["turn"] = bus(place(0.2, [(0, air(0.09, 22, 350, 1400, 0.65, 0.2), -8), (0.06, body(57, 70, 1640, 30, 0.14), 0),
                                (0.061, face(62, 18), -2)]), 0.16, 0.5, 0.2)
    s["select"] = bus(place(0.2, [(0, body(54, 70, 1820, 32, 0.2), 0), (0.006, face(65, 22), -1),
                                  (0, sub(36, 90, 20, 6, 0.2), -16)]), 0.18, 0.5, 0.25)
    s["on"] = bus(place(0.24, [(0, body(61, 35, 2000, 26, 0.1, 4, 12), -6), (0.001, face(67, 14), -8),
                               (0.045, body(52, 80, 2000, 32, 0.2), 0), (0.046, face(63, 22), -4),
                               (0.045, sub(36, 90, 20, 6, 0.2), -16)]), 0.18, 0.5, 0.25)
    s["off"] = bus(place(0.26, [(0, body(50, 70, 1540, 28, 0.2), 0), (0.001, face(60, 22), -6),
                                (0, sub(34, 80, 20, 6, 0.2), -16),
                                (0.04, air(0.14, 24, 300, 1500, 0.15, 0.15, "fall"), -12)]), 0.16, 0.5, 0.25)
    s["confirm"] = bus(place(0.36, [(0, body(52, 80, 2000, 32, 0.25), 0), (0.001, face(63, 26), -4),
                                    (0, sub(34, 120, 25, 6, 0.3), -14), (0.003, ring(45, 220, 1100, 0.35), -10)]),
                       0.24, 0.58, 0.35)
    s["load"] = bus(place(0.6, [(0, air(0.24, 26, 200, 1300, 0.9, 0.25), -6), (0.0, sub(29, 300, 220, 7, 0.24), -18),
                                (0.235, body(44, 160, 2000, 34, 0.45, 6, 30), 0), (0.236, face(58, 30), -2),
                                (0.235, sub(28, 380, 60, 7, 0.36), -8), (0.238, ring(40, 350, 1200, 0.36), -8)]),
                    0.28, 0.7, 0.45, 8)
    s["deny"] = bus(place(0.24, [(0, body(46, 60, 1370, 24, 0.15), 0), (0.001, face(57, 18), -6),
                                 (0.065, body(43, 70, 1180, 22, 0.15), -2), (0.066, face(55, 18), -8),
                                 (0, sub(33, 70, 15, 5, 0.15), -16)]), 0.14, 0.45, 0.2)
    s["warn"] = bus(place(0.42, [(0, body(46, 90, 1260, 28, 0.25), 0), (0.001, face(58, 24), -5),
                                 (0, sub(31, 140, 30, 6, 0.3), -10), (0.004, ring(43, 260, 1000, 0.4), -12),
                                 (0.16, body(46, 80, 1190, 26, 0.25), -3), (0.161, face(58, 22), -7),
                                 (0.16, sub(31, 120, 30, 6, 0.3), -13)]), 0.2, 0.55, 0.3)
    s["stop"] = bus(place(0.5, [(0, body(42, 200, 2000, 34, 0.5, 6, 30), 0), (0.006, face(55, 34), -2),
                                (0, sub(26, 450, 70, 7, 0.5), -7), (0.003, ring(38, 380, 1100, 0.5), -7),
                                (0.01, air(0.3, 27, 220, 1200, 0.1, 0.2, "fall"), -11)]), 0.3, 0.72, 0.45, 9)
    s["open"] = bus(place(0.42, [(0, air(0.2, 28, 240, 1400, 0.85, 0.25), -5), (0.18, body(54, 70, 1820, 30, 0.2), -2),
                                 (0.181, face(62, 20), -5), (0.18, sub(36, 90, 20, 6, 0.2), -16),
                                 (0.182, ring(47, 160, 1100, 0.25), -14)]), 0.2, 0.55, 0.35)
    s["close"] = bus(place(0.36, [(0, air(0.16, 29, 280, 1300, 0.1, 0.2, "fall"), -6), (0.12, body(49, 80, 1640, 30, 0.22), 0),
                                  (0.121, face(60, 22), -5), (0.12, sub(33, 100, 20, 6, 0.22), -15)]), 0.2, 0.55, 0.3)
    return s


SETS = {"a": ("Servo", a_set), "b": ("Signal", b_set), "c": ("Bulkhead", c_set)}


# ---------------------------------------------------------------- finishing, measuring, checking

def a_weight(x):
    """IEC 61672 A-weighting (the analogue filter through the bilinear transform); the same as round 1's."""
    f1, f2, f3, f4 = 20.598997, 107.65265, 737.86223, 12194.217
    num = [(2 * np.pi * f4) ** 2 * 10 ** (1.9997 / 20), 0, 0, 0, 0]
    den = np.polymul([1, 4 * np.pi * f4, (2 * np.pi * f4) ** 2], [1, 4 * np.pi * f1, (2 * np.pi * f1) ** 2])
    den = np.polymul(np.polymul(den, [1, 2 * np.pi * f3]), [1, 2 * np.pi * f2])
    b, a = bilinear(num, den, SR)
    return lfilter(b, a, x)


def loud50(x):
    x = a_weight(x)
    w = int(0.05 * SR)
    if len(x) <= w:
        return 10 * np.log10(np.mean(x ** 2) + 1e-20)
    c = np.concatenate([[0], np.cumsum(x ** 2)])
    return 10 * np.log10(((c[w:] - c[:-w]) / w).max() + 1e-20)


def ease_top(x, ms):
    """The top eased in at the front: a lowpass opening from 1.2 kHz to 18 kHz over the first `ms` (no snap)."""
    n = int(ms * SR / 1000)
    cut = np.concatenate([np.geomspace(1200, 18000, n), np.full(max(len(x) - n, 1), 18000.0)])
    return moving(x, pb.LowpassFilter(1200), "cutoff_frequency_hz", cut, block=16)


def finish(x, name):
    """Trim the tail where it falls under TRIM_DB, fade both ends, take out DC and subsonics, set the level."""
    x = sosfilt(butter(2, 25, "hp", fs=SR, output="sos"), x)
    x = ease_top(x, EASE_MS)
    env = follow(x, 0.5, 5)
    last = np.nonzero(env > env.max() * db(TRIM_DB))[0][-1]
    x = x[:min(len(x), last + int(0.005 * SR))]
    x = fade(x, 0.7, min(60.0, len(x) / SR * 1000 * 0.3))
    x = x - x.mean() * np.hanning(len(x)) / np.hanning(len(x)).mean()
    x = fade(x, 0.7, 2.0)
    return x * db(LEVEL[name] - loud50(x))


def measure(x):
    E = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    tot = E.sum() + 1e-20
    # librosa: centroid weighted by frame energy, the RMS envelope's attack and decay
    hop = 48
    rms = librosa.feature.rms(y=x.astype(np.float32), frame_length=256, hop_length=hop, center=True)[0]
    spec = np.abs(librosa.stft(x.astype(np.float32), n_fft=1024, hop_length=hop)) ** 2   # power: brightness by energy
    cen = librosa.feature.spectral_centroid(S=spec, sr=SR, n_fft=1024, hop_length=hop)[0]
    m = min(len(rms), len(cen))
    w = rms[:m] ** 2
    centroid = float((cen[:m] * w).sum() / (w.sum() + 1e-20))
    pk = int(np.argmax(rms))
    on = int(np.nonzero(rms > rms[pk] * db(-30))[0][0])
    after = np.nonzero(rms[pk:] < rms[pk] * db(-20))[0]
    decay = (after[0] * hop / SR * 1000) if len(after) else float("nan")
    top = fx(x, pb.HighpassFilter(2000), pb.LowpassFilter(8000))
    te = follow(top, 0.2, 30)
    tp = int(np.argmax(te))
    t10 = np.nonzero(te[:tp + 1] >= te[tp] * 0.1)[0][0]
    t90 = np.nonzero(te[:tp + 1] >= te[tp] * 0.9)[0][0]
    c = max(int(np.argmax(follow(x, 0.5, 20))) + int(0.15 * SR), int(len(x) * 0.6))   # the tail: its last 40%, past the peak
    tail_top = float("-inf")
    if len(x) > c + 480:
        hi = fx(x, pb.HighpassFilter(2000))
        tail_top = 10 * np.log10((hi[c:] ** 2).sum() / ((x ** 2).sum() + 1e-20) + 1e-20)
    return {
        "len_ms": len(x) / SR * 1000,
        "peak_db": 20 * np.log10(np.abs(x).max() + 1e-20),
        "loud50": loud50(x),
        "centroid": centroid,
        "hi2k": E[f > 2000].sum() / tot,
        "hi4k": E[f > 4000].sum() / tot,
        "hi8k": E[f > 8000].sum() / tot,
        "presence_db": 10 * np.log10(E[(f > 1000) & (f < 4000)].sum() / (E[(f > 100) & (f < 500)].sum() + 1e-20) + 1e-20),
        "attack_ms": (pk - on) * hop / SR * 1000,
        "decay20_ms": decay,
        "top_rise_ms": (t90 - t10) / SR * 1000,
        "tail_top_db": tail_top,
        "dc": abs(x.mean()),
        "ends": max(abs(x[0]), abs(x[-1])),
    }


def check(key, sounds):
    bad, table = [], {}
    for n in NAMES:
        m = measure(sounds[n])
        table[n] = {k: (round(v, 4) if isinstance(v, float) and np.isfinite(v) else (None if isinstance(v, float) else v))
                    for k, v in m.items()}
        flags = []
        if m["len_ms"] > MAX_LEN[n] * 1000 + 1e-6:
            flags.append(f"long>{MAX_LEN[n]}")
        if not CENTROID_LOW.get(n, CENTROID[0]) <= m["centroid"] <= CENTROID[1]:
            flags.append("dark" if m["centroid"] < CENTROID[1] else "bright")
        if m["hi4k"] > MAX_HI4K:
            flags.append("hi4k")
        if m["hi8k"] > MAX_HI8K:
            flags.append("hi8k")
        if m["top_rise_ms"] < MIN_TOP_RISE_MS:
            flags.append("snap")
        if m["tail_top_db"] > MAX_TAIL_TOP_DB:
            flags.append("hissy-tail")
        if m["peak_db"] > PEAK_MAX:
            flags.append("hot")
        if m["dc"] > 1e-4:
            flags.append("dc")
        if m["ends"] > 1e-3:
            flags.append("ends")
        print(f"  {key}/{n:8s} {m['len_ms']:4.0f} ms  peak {m['peak_db']:5.1f}  {m['loud50']:6.1f} dBA  centroid {m['centroid']:5.0f}"
              f"  pres {m['presence_db']:5.1f}  >2k {m['hi2k']*100:4.1f}%  >4k {m['hi4k']*100:4.2f}%  >8k {m['hi8k']*100:5.3f}%  attack {m['attack_ms']:4.1f}"
              f"  decay {m['decay20_ms']:5.0f}  top rise {m['top_rise_ms']:4.1f}  tail top {m['tail_top_db']:6.1f}  {' '.join(flags)}")
        if flags:
            bad.append(f"{key}/{n}: {' '.join(flags)}")
    return bad, table


SEQUENCE = [(0.00, "open"), (0.55, "hover"), (0.80, "hover"), (1.06, "hover"), (1.45, "turn"), (1.95, "hover"),
            (2.35, "on"), (2.85, "select"), (3.35, "load"),
            (4.75, "open"), (5.25, "deny"), (5.80, "hover"), (6.15, "off"), (6.75, "close")]


def sequence(sounds):
    end = SEQUENCE[-1][0] + 0.7
    return place(end, [(t, sounds[n], 0.0) for t, n in SEQUENCE])


def write_ogg(x, path):
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        wavfile.write(f.name, SR, (np.clip(x, -1, 1) * 32767).round().astype(np.int16))
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f.name, "-c:a", "libvorbis", "-q:a", "6", "-ac", "1",
                        "-ar", str(SR), "-fflags", "+bitexact", "-flags:a", "+bitexact", "-map_metadata", "-1", str(path)],
                       check=True)


def sheet(built, path):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    fig, axs = plt.subplots(len(NAMES), len(built), figsize=(5 * len(built), 1.6 * len(NAMES)), squeeze=False)
    for j, (key, sounds) in enumerate(built.items()):
        for i, n in enumerate(NAMES):
            x = sounds[n]
            D = librosa.amplitude_to_db(np.abs(librosa.stft(x.astype(np.float32), n_fft=1024, hop_length=96)), ref=np.max)
            ax = axs[i, j]
            ax.imshow(D, origin="lower", aspect="auto", vmin=-75, vmax=0, cmap="magma",
                      extent=[0, len(x) / SR * 1000, 0, SR / 2])
            ax.set_ylim(0, 8000)
            ax.set_xlim(0, 950)
            ax.set_title(f"{key}/{n}", fontsize=8, loc="left")
            ax.tick_params(labelsize=6)
    fig.tight_layout()
    fig.savefig(path, dpi=70)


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
        built[key] = {n: finish(raw[n], n) for n in NAMES}
        b, tables[key] = check(key, built[key])
        bad += b
    if args.sheet:
        sheet(built, args.sheet)
    if bad:
        print("FAILED: " + "; ".join(bad))
        sys.exit(1)
    if args.check:
        return
    with tempfile.TemporaryDirectory() as tmp:     # built whole, then moved in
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
