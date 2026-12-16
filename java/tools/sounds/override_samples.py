#!/usr/bin/env python3
"""The Orbital Override's own sounds (the held item, not a strike), shaped from real recordings.

Round 2 of the item's sounds. Round 1 was synthesised (21 small sounds); this one is cut from CC0 recordings (Freesound
HQ previews and Kenney's Impact Sounds pack; every one is listed in SOURCES with its URL, and in docs/SOUND-CREDITS.md)
and shaped here: trimmed, slowed (varispeed: pitch and time together, as a tape played slower), filtered, layered two or
three to one object, faded and level-matched. Nothing synthesised, nothing from the game.

Four sounds a model, the parts otherwise silent:
  charge   a loop under the hold (OverrideSounds.Bed): its level and pitch follow the charge every tick
  fire     one weighty hit on the kick (the tick the hold reaches DesignatorItem.HOLD_TICKS)
  release  a soft settle when the button is let go before the fire
  switch   one quiet sound when the loaded laser changes
The spark gap is steel rails with an arc between them. (The remote, a rugged handset with a motor-driven mast, was removed
from the mod on 2026-12-06: its takes are still built for listening, its PICK is None so --install writes none of them.)

    python3 java/tools/sounds/override_samples.py --raw DIR --out OUT        # every candidate as WAV in OUT (listening)
    python3 java/tools/sounds/override_samples.py --raw DIR --install         # the picks (PICK) into the assets + sounds.json

DIR holds the downloads (default build/override-samples/raw): freesound/ID_USER.mp3 (the HQ preview of each
sound, https://freesound.org/s/ID/) and kenney-impact/x/ (Kenney's "Impact Sounds" 1.0, https://kenney.nl/assets/impact-sounds).
The recordings are not in the repository.

Levels: every file is normalised to -1 dBFS peak; how loud it plays is its volume in sounds.json, set so its loudest
100 ms sits at TARGET (beside the game's own item sounds, measured in round 1: spyglass -38, crossbow loading -39 to -27,
iron armour -23, crossbow shoot -15 dBFS at their event volumes). The charge's figure is at full charge.
"""
import argparse
import json
import os
import subprocess
import wave
from pathlib import Path

for _v in ("OMP_NUM_THREADS", "OPENBLAS_NUM_THREADS", "MKL_NUM_THREADS"):
    os.environ.setdefault(_v, "1")  # (one core: it shares the machine with the game)
import numpy as np  # noqa: E402
from scipy.signal import butter, fftconvolve, firwin2, minimum_phase, resample_poly, sosfiltfilt  # noqa: E402

SR = 44100
ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "common/src/main/resources/assets/orbitallaser"
OUT = ASSETS / "sounds/override"
RAW = Path(os.environ.get("ORBITAL_SAMPLES", "build/override-samples/raw"))

# id -> (file under RAW, title, author, url). All CC0 1.0 (checked on each sound's page, 2026-12-03).
SOURCES = {
    "bowl": ("freesound/436678_thecoug.mp3", "BowedCymbal.wav", "thecoug", "https://freesound.org/s/436678/"),
    "torch": ("freesound/453408_kyles.mp3", "blowtorch light and run flame good detail on off2.flac", "kyles",
              "https://freesound.org/s/453408/"),
    "motor": ("freesound/139663_Mxsmanic.mp3", "Motor starting up slowly", "Mxsmanic", "https://freesound.org/s/139663/"),
    "scooter": ("freesound/697379_IENBA.mp3", "Electric Scooter", "IENBA", "https://freesound.org/s/697379/"),
    "door": ("freesound/275441_Sandermotions.mp3", "Heavy steal door closing and locking.WAV", "Sandermotions",
             "https://freesound.org/s/275441/"),
    "hull": ("freesound/653294_Osvoldon.mp3", "Big Structure Collision Heard from Inside", "Osvoldon",
             "https://freesound.org/s/653294/"),
    "thud": ("freesound/640204_7of9Designs.mp3", "Heavy Metal Thud on Ground", "7of9Designs", "https://freesound.org/s/640204/"),
    "breaker": ("freesound/131599_EchoCinematics.mp3", "Kill Switch (Large Breaker Switch) .WAV", "EchoCinematics",
                "https://freesound.org/s/131599/"),
    "bigswitch": ("freesound/139970_jessepash.mp3", "Switch.Big.Power.wav", "jessepash", "https://freesound.org/s/139970/"),
    "breaker2": ("freesound/451933_kyles.mp3", "switch big breaker metal click on, off.flac", "kyles",
                 "https://freesound.org/s/451933/"),
    "thuds": ("freesound/397601_Nightflame.mp3", "Small Thuds", "Nightflame", "https://freesound.org/s/397601/"),
    "rotary": ("freesound/113750_xdrav.mp3", "rotary_switches_boiler_room.WAV", "xdrav", "https://freesound.org/s/113750/"),
    "button": ("freesound/839839_TommyListens.mp3", "Heavy Button", "TommyListens", "https://freesound.org/s/839839/"),
    "k_plate1": ("kenney-impact/x/Audio/impactPlate_heavy_001.ogg", "impactPlate_heavy_001", "Kenney", "https://kenney.nl/assets/impact-sounds"),
    "k_metal1": ("kenney-impact/x/Audio/impactMetal_heavy_001.ogg", "impactMetal_heavy_001", "Kenney", "https://kenney.nl/assets/impact-sounds"),
    "k_metal4": ("kenney-impact/x/Audio/impactMetal_heavy_004.ogg", "impactMetal_heavy_004", "Kenney", "https://kenney.nl/assets/impact-sounds"),
    "k_punch0": ("kenney-impact/x/Audio/impactPunch_heavy_000.ogg", "impactPunch_heavy_000", "Kenney", "https://kenney.nl/assets/impact-sounds"),
    "k_punchm1": ("kenney-impact/x/Audio/impactPunch_medium_001.ogg", "impactPunch_medium_001", "Kenney", "https://kenney.nl/assets/impact-sounds"),
    "k_punchm3": ("kenney-impact/x/Audio/impactPunch_medium_003.ogg", "impactPunch_medium_003", "Kenney", "https://kenney.nl/assets/impact-sounds"),
}

_cache = {}


# ---------------------------------------------------------------- tools

def load(key, t0=0.0, t1=None):
    """A source (mono, SR), seconds t0..t1."""
    if key not in _cache:
        path = RAW / SOURCES[key][0]
        if not path.is_file():
            raise SystemExit(f"missing {path}: download {SOURCES[key][3]}")
        b = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                           capture_output=True, check=True).stdout
        _cache[key] = np.frombuffer(b, "<f4").astype(float)
    x = _cache[key]
    return x[int(t0 * SR):None if t1 is None else int(t1 * SR)].copy()


def vari(x, ratio):
    """Played at `ratio` speed (0.5: an octave down and twice as long)."""
    up, down = 1000, int(round(1000 * ratio))
    return resample_poly(x, up, down)


def lp(x, hz, order=2):
    return sosfiltfilt(butter(order, hz, "low", fs=SR, output="sos"), x)


def hp(x, hz, order=2):
    return sosfiltfilt(butter(order, hz, "high", fs=SR, output="sos"), x)


def ramp(n, a, b, t0, t1):
    """a before t0 s, b after t1 s, a raised-cosine between."""
    t = np.arange(n) / SR
    s = np.clip((t - t0) / max(t1 - t0, 1e-6), 0, 1)
    return a + (b - a) * (0.5 - 0.5 * np.cos(np.pi * s))


def soft_front(x, lo, hi, ease=0.06, after=0.15, tail=None):
    """Nothing bright on the front: the top eased in from `lo` Hz to `hi` Hz over `ease` s; from `after` s on, the
    top closed again to `tail` Hz (so no bright ring hangs on after a hit)."""
    a, b = lp(x, lo), lp(x, hi)
    w = ramp(len(x), 0.0, 1.0, 0.0, ease)
    y = a + (b - a) * w
    if tail:
        c = lp(x, tail)
        w2 = ramp(len(x), 0.0, 1.0, after, after + 0.12)
        y = y + (c - y) * w2
    return y


# octave centres and the long-term balance each kind of sound is pulled towards (dB against its loudest octave): the
# weight from 60 to 300 Hz with a body to 800, dark over 1.3 kHz, nothing much under 45 Hz (a sub no speaker in a hand
# makes, and which reads as quiet)
OCT = np.array([31, 63, 125, 250, 500, 1000, 2000, 4000, 8000], float)
TONE = {
    "hit": [-16, -4, 0, -2, -6, -12, -21, -33, -48],
    # round 3's fires ("a bit muffled"): the same weight, with the contact's definition kept from 1.5 to 5 kHz
    "crisp": [-16, -4, 0, -2, -5, -8, -12, -19, -36],
    "soft": [-16, -4, 0, -4, -10, -20, -32, -45, -60],
    "touch": [-22, -9, -2, 0, -4, -12, -24, -38, -55],
    "bed": [-22, -6, 0, -3, -8, -16, -30, -45, -60],
}


def octaves(x):
    X = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.array([10 * np.log10(X[(f >= c / 1.414) & (f < c * 1.414)].sum() + 1e-20) for c in OCT])


def shape(x, tone, amount=0.75, limit=14.0):
    """Pull x's long-term octave balance `amount` of the way to TONE[tone] (each octave's change within +-limit dB),
    with one smooth linear-phase EQ: the recording keeps its own detail, its balance moves."""
    have = octaves(x)
    have -= have.max()
    want = np.array(TONE[tone], float)
    g = np.clip(amount * (want - have), -limit, 6.0)  # (a band lifted 6 dB at most: cut the others instead)
    g[have < -30] = np.minimum(g[have < -30], 0.0)  # (and never one with next to nothing in it: that lifts only hiss)
    freqs = np.concatenate([[0.0], OCT, [SR / 2]])
    gains = 10 ** (np.concatenate([[g[0] - 12], g, [g[-1] - 12]]) / 20)
    h = minimum_phase(firwin2(4097, freqs, gains ** 2, fs=SR), method="homomorphic")  # (no pre-echo before a hit)
    return fftconvolve(x, h)[:len(x)]


def crisp_front(x, top=6000, hold=0.05, tail=2000, over=0.12):
    """A hit's contact kept sharp: open to `top` Hz from the first sample (no ease on the attack) for `hold` s, then
    closing to `tail` Hz over `over` s, so the definition is in the hit and nothing bright hangs on after it."""
    a, b = lp(x, top, 2), lp(x, tail, 2)
    w = ramp(len(x), 0.0, 1.0, hold, hold + over)
    return a + (b - a) * w


def presence(x, db, lo=1500, hi=5000, until=0.09):
    """`db` more of lo..hi Hz on the hit's front only (gone by `until` s): the contact's bite, not a brighter tail."""
    band = sosfiltfilt(butter(2, [lo, hi], "band", fs=SR, output="sos"), x)
    return x + band * (10 ** (db / 20) - 1) * ramp(len(x), 1.0, 0.0, until * 0.5, until)


def fade(x, fin=0.003, fout=0.05):
    x = x.copy()
    i, o = int(fin * SR), int(fout * SR)
    if i:
        x[:i] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(i) / i)
    if o:
        x[-o:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(o) / o)
    return x


def decay(x, start, tau):
    """An exponential fade from `start` s (time constant tau s), for a tail that dies naturally rather than being cut."""
    t = np.arange(len(x)) / SR
    return x * np.where(t < start, 1.0, np.exp(-(t - start) / tau))


def mix(*parts):
    """(signal, gain dB, offset s) ... summed."""
    n = max(int(off * SR) + len(s) for s, _, off in parts)
    y = np.zeros(n)
    for s, g, off in parts:
        i = int(off * SR)
        y[i:i + len(s)] += s * 10 ** (g / 20)
    return y


def onset(x, thresh_db=-30):
    """Index where x first comes within thresh_db of its peak."""
    p = np.abs(x).max()
    return int(np.argmax(np.abs(x) > p * 10 ** (thresh_db / 20)))


def from_onset(x, pre=0.004):
    return x[max(0, onset(x) - int(pre * SR)):]


def loopify(x, length, xf):
    """A seamless loop `length` s long: the end crossfaded (equal power) into the start."""
    n, f = int(length * SR), int(xf * SR)
    assert len(x) >= n + f, (len(x) / SR, length, xf)
    y = x[:n].copy()
    t = np.arange(f) / f
    y[:f] = x[:f] * np.sin(0.5 * np.pi * t) + x[n:n + f] * np.cos(0.5 * np.pi * t)
    return y


def movavg(v, w):
    """Moving average over w samples, centred (O(n))."""
    c = np.concatenate([[0.0], np.cumsum(v)])
    i = np.arange(len(v))
    lo, hi = np.clip(i - w // 2, 0, len(v)), np.clip(i - w // 2 + w, 0, len(v))
    return (c[hi] - c[lo]) / np.maximum(hi - lo, 1)


def even(x, win=0.25):
    """Level evened out over `win` s (a slow gain ride, so a loop holds steady: no swells or dips of its own)."""
    e = np.sqrt(movavg(x ** 2, int(win * SR)) + 1e-12)
    return x / e * np.sqrt(np.mean(x ** 2))


def norm(x, peak_db=-1.0):
    x = x - np.mean(x)
    return x / (np.abs(x).max() + 1e-12) * 10 ** (peak_db / 20)


def rms100(x):
    """The loudest 100 ms (dBFS)."""
    w = int(0.1 * SR)
    if len(x) <= w:
        return 10 * np.log10(np.mean(x ** 2) + 1e-20)
    c = np.concatenate([[0.0], np.cumsum(x ** 2)])
    return 10 * np.log10(((c[w:] - c[:-w]) / w).max() + 1e-20)


# ---------------------------------------------------------------- the spark gap (steel rails, an arc between them)

def spark_charge_a():
    """Bowed steel: the bowed cymbal's long low note an octave down, dark; a steady loop the hold swells."""
    x = vari(load("bowl", 76.0, 84.0), 0.5)
    x = hp(lp(x, 1400, 2), 38)
    return loopify(even(x[int(1.0 * SR):], 0.6), 3.0, 0.6)


def spark_charge_b():
    """The arc as a roar: a blowtorch's steady flame an octave down, low-passed: a smooth pressure, no crackle."""
    x = vari(load("torch", 12.0, 22.0), 0.5)
    x = hp(lp(x, 520, 2), 32)
    return loopify(even(x[int(1.0 * SR):], 0.4), 3.0, 0.6)


def spark_charge_c():
    """Both: the bowed steel over the torch's roar, as one thing (the roar 5 dB under)."""
    a, b = spark_charge_a(), spark_charge_b()
    n = min(len(a), len(b))
    return norm(a[:n]) + norm(b[:n]) * 10 ** (-5 / 20)


def spark_fire_a():
    """A steel door slammed shut, a little slowed, over the body of a structure hit heard from inside (its low weight)."""
    slam = from_onset(load("door", 2.36, 2.86))
    slam = decay(vari(slam, 0.85), 0.25, 0.12)
    body = decay(load("hull", 0.0, 1.6), 0.5, 0.35)
    y = decay(mix((slam, 0, 0), (lp(body, 300), -4, 0.0)), 0.22, 0.22)[:int(1.1 * SR)]
    return fade(soft_front(y, 900, 2600, ease=0.05, after=0.12, tail=1200), 0.002, 0.2)


def spark_fire_b():
    """A heavy steel plate and a heavy metal thud on the ground, both slowed, with the structure hit's low tail."""
    plate = vari(from_onset(load("k_plate1")), 0.78)
    thud = vari(from_onset(load("thud", 0.1, 0.75)), 0.85)
    body = decay(load("hull", 0.0, 1.4), 0.35, 0.3)
    y = decay(mix((plate, 0, 0), (thud, -3, 0.0), (lp(body, 260), -6, 0.0)), 0.2, 0.22)[:int(1.1 * SR)]
    return fade(soft_front(y, 800, 2400, ease=0.05, after=0.12, tail=1100), 0.002, 0.2)


def spark_fire_c():
    """Deepest: the structure hit itself, shortened, with a slowed heavy steel impact on its front for the metal."""
    body = decay(load("hull", 0.0, 2.0), 0.45, 0.4)
    steel = vari(from_onset(load("k_metal1")), 0.62)
    y = decay(mix((body, 0, 0), (steel, -5, 0.0)), 0.25, 0.25)[:int(1.2 * SR)]
    return fade(soft_front(y, 700, 2200, ease=0.06, after=0.12, tail=900), 0.002, 0.2)


def spark_release_a():
    """A soft heavy settle: a padded punch slowed, dark (the rails coming to rest on their stops)."""
    x = vari(from_onset(load("k_punchm1")), 0.8)
    return fade(lp(soft_front(x, 450, 900, ease=0.05), 900, 4), 0.004, 0.15)


def spark_release_b():
    """A small dull thud (a weight set down), slowed, with a touch of the steel door's low body after it."""
    x = vari(from_onset(load("thuds", 5.25, 5.75)), 0.8)
    return fade(soft_front(x, 600, 1300, ease=0.05, after=0.1, tail=800), 0.003, 0.15)


def spark_switch_a():
    """A low steel touch: a heavy metal impact an octave down, softened (no tick on its front)."""
    x = vari(from_onset(load("k_metal4")), 0.5)
    return fade(lp(soft_front(x, 500, 1200, ease=0.04, after=0.08, tail=800), 1100, 4), 0.003, 0.08)


def spark_switch_b():
    """A soft dull knock: the first of the small thuds, slowed, dark."""
    x = vari(from_onset(load("thuds", 0.05, 0.4)), 0.85)
    return fade(soft_front(x, 600, 1200, ease=0.04), 0.002, 0.08)


# ---------------------------------------------------------------- the remote (a rugged handset, a mast on a motor)

def remote_charge_a():
    """The mast's motor: a motor's steady run, slowed, low-passed: a deep hum the hold swells and lifts."""
    x = vari(load("motor", 5.8, 10.8), 0.55)
    x = hp(lp(x, 900, 2), 40)
    return loopify(even(x[int(0.5 * SR):]), 3.0, 0.6)


def remote_charge_b():
    """An electric scooter's motor at speed, an octave down: a smoother, rounder whirr."""
    x = vari(load("scooter", 3.2, 8.0), 0.5)
    x = hp(lp(x, 800, 2), 40)
    return loopify(even(x[int(0.5 * SR):]), 3.0, 0.6)


def remote_charge_c():
    """Both motors together, darker (the scooter's whirr 4 dB under the motor's hum)."""
    a, b = remote_charge_a(), remote_charge_b()
    n = min(len(a), len(b))
    return lp(norm(a[:n]) + norm(b[:n]) * 10 ** (-4 / 20), 700)


def remote_fire_a():
    """A large breaker thrown, slowed, over a heavy padded punch: the handset's key slammed home."""
    brk = vari(from_onset(load("breaker", 0.312, 1.6)), 0.78)
    body = vari(from_onset(load("k_punch0")), 0.8)
    y = decay(mix((brk, 0, 0), (lp(body, 400), -2, 0.0)), 0.15, 0.17)[:int(0.9 * SR)]
    return fade(soft_front(y, 800, 1800, ease=0.06, after=0.1, tail=1000), 0.002, 0.15)


def remote_fire_b():
    """A big power switch, slowed, over a heavy metal thud on the ground."""
    sw = vari(from_onset(load("bigswitch", 1.3, 2.4)), 0.72)
    thud = vari(from_onset(load("thud", 0.1, 0.75)), 0.8)
    y = decay(mix((sw, 0, 0), (thud, -2, 0.0)), 0.15, 0.17)[:int(0.9 * SR)]
    return fade(soft_front(y, 800, 2400, ease=0.05, after=0.12, tail=1100), 0.002, 0.15)


def remote_fire_c():
    """A big breaker's 'on' slowed well down, over the structure hit's low body (the heaviest of the three)."""
    brk = vari(from_onset(load("breaker2", 0.15, 1.0)), 0.66)
    body = decay(load("hull", 0.0, 1.4), 0.3, 0.3)
    y = decay(mix((brk, 0, 0), (lp(body, 260), -5, 0.0)), 0.18, 0.2)[:int(1.0 * SR)]
    return fade(soft_front(y, 700, 2200, ease=0.05, after=0.1, tail=1000), 0.002, 0.15)


def spark_fire_d():
    """Round 3, A made crisp: the same steel door slam and structure body, the slam's contact open from the first sample
    (to 6 kHz, closing to 2 kHz after 50 ms) with its 1.5-5 kHz bite lifted on the front."""
    slam = from_onset(load("door", 2.36, 2.86))
    slam = presence(crisp_front(decay(vari(slam, 0.85), 0.25, 0.12), 6500, 0.05, 2200), 5)
    body = decay(load("hull", 0.0, 1.6), 0.5, 0.35)
    y = decay(mix((slam, 0, 0), (lp(body, 300), -4, 0.0)), 0.22, 0.22)[:int(1.1 * SR)]
    return fade(y, 0.001, 0.2)


spark_fire_d.tone = "crisp"


def spark_fire_e():
    """Round 3, D with steel on its front: a heavy steel impact, barely slowed, laid on the slam's contact for a
    clearer metal edge (the weight still the door's and the structure's)."""
    slam = from_onset(load("door", 2.36, 2.86))
    slam = crisp_front(decay(vari(slam, 0.85), 0.25, 0.12), 6500, 0.05, 2200)
    steel = crisp_front(vari(from_onset(load("k_metal1")), 0.9), 7000, 0.04, 2000, 0.1)
    body = decay(load("hull", 0.0, 1.6), 0.5, 0.35)
    y = decay(mix((slam, 0, 0), (steel, -6, 0.0), (lp(body, 300), -4, 0.0)), 0.22, 0.22)[:int(1.1 * SR)]
    return fade(presence(y, 3), 0.001, 0.2)


spark_fire_e.tone = "crisp"


def spark_fire_f():
    """Round 3, the tightest: D's slam less slowed (0.92, so its contact is quicker and higher) with a heavy steel plate
    under it, the structure's body a little lower and shorter."""
    slam = from_onset(load("door", 2.36, 2.86))
    slam = presence(crisp_front(decay(vari(slam, 0.92), 0.2, 0.1), 6500, 0.04, 2200), 4)
    plate = crisp_front(vari(from_onset(load("k_plate1")), 0.85), 5000, 0.04, 1800)
    body = decay(load("hull", 0.0, 1.4), 0.4, 0.28)
    y = decay(mix((slam, 0, 0), (plate, -5, 0.0), (lp(body, 280), -6, 0.0)), 0.2, 0.2)[:int(1.0 * SR)]
    return fade(y, 0.001, 0.2)


spark_fire_f.tone = "crisp"


def remote_fire_d():
    """Round 3, A made crisp: the same breaker over the padded punch, its contact open from the first sample (to 6 kHz,
    closing to 2 kHz after 50 ms) with its 1.5-5 kHz bite lifted on the front."""
    brk = presence(crisp_front(vari(from_onset(load("breaker", 0.312, 1.6)), 0.78), 6000, 0.05, 2000), 4)
    body = vari(from_onset(load("k_punch0")), 0.8)
    y = decay(mix((brk, 0, 0), (lp(body, 400), -2, 0.0)), 0.15, 0.17)[:int(0.9 * SR)]
    return fade(y, 0.001, 0.15)


remote_fire_d.tone = "crisp"


def remote_fire_e():
    """Round 3, a quicker throw: the breaker less slowed (0.88), so the contact is sharper and the latch higher, over the
    punch and a little of the structure's low body for the weight."""
    brk = presence(crisp_front(vari(from_onset(load("breaker", 0.312, 1.6)), 0.88), 6500, 0.045, 2000), 3)
    body = vari(from_onset(load("k_punch0")), 0.8)
    hull = decay(load("hull", 0.0, 1.0), 0.2, 0.2)
    y = decay(mix((brk, 0, 0), (lp(body, 400), -2, 0.0), (lp(hull, 250), -9, 0.0)), 0.15, 0.17)[:int(0.9 * SR)]
    return fade(y, 0.001, 0.15)


remote_fire_e.tone = "crisp"


def remote_release_a():
    """A padded settle: a padded punch slowed (the mast's foot back on its rubber stop)."""
    x = vari(from_onset(load("k_punchm3")), 0.75)
    return fade(lp(soft_front(x, 450, 1000, ease=0.04), 1000, 4), 0.004, 0.12)


def remote_release_b():
    """A small dull thud, slowed (the handset's weight settling in the hand)."""
    x = vari(from_onset(load("thuds", 2.97, 3.4)), 0.85)
    return fade(soft_front(x, 600, 1500, ease=0.05, after=0.1, tail=900), 0.003, 0.12)


def remote_switch_a():
    """One notch of a boiler-room rotary switch, slowed and darkened: a heavy detent, not a click."""
    x = vari(from_onset(load("rotary", 3.8, 4.25)), 0.6)
    return fade(lp(soft_front(x, 600, 1400, ease=0.03, after=0.07, tail=900), 1300, 4), 0.003, 0.06)


def remote_switch_b():
    """A heavy push button, slowed: a short padded press."""
    x = vari(from_onset(load("button", 0.0, 0.25)), 0.7)
    return fade(lp(soft_front(x, 600, 1300, ease=0.03, after=0.07, tail=900), 1300, 4), 0.003, 0.06)


CANDIDATES = {
    "spark_charge": {"a": spark_charge_a, "b": spark_charge_b, "c": spark_charge_c},
    "spark_fire": {"a": spark_fire_a, "b": spark_fire_b, "c": spark_fire_c, "d": spark_fire_d, "e": spark_fire_e, "f": spark_fire_f},
    "spark_release": {"a": spark_release_a, "b": spark_release_b},
    "spark_switch": {"a": spark_switch_a, "b": spark_switch_b},
    "remote_charge": {"a": remote_charge_a, "b": remote_charge_b, "c": remote_charge_c},
    "remote_fire": {"a": remote_fire_a, "b": remote_fire_b, "c": remote_fire_c, "d": remote_fire_d, "e": remote_fire_e},
    "remote_release": {"a": remote_release_a, "b": remote_release_b},
    "remote_switch": {"a": remote_switch_a, "b": remote_switch_b},
}
# the takes wired into the game (a letter, or None for no sound at all)
PICK = {
    "spark_charge": "c", "spark_fire": "d", "spark_release": "a", "spark_switch": "a",
    "remote_charge": None, "remote_fire": None, "remote_release": None, "remote_switch": None,
}
LOOPS = {"spark_charge", "remote_charge"}
TARGET = {"charge": -31, "fire": -20, "release": -36, "switch": -37}
SUBTITLE = {"charge": "charge", "fire": "fire", "release": "release", "switch": "switch"}


KIND_TONE = {"charge": "bed", "fire": "hit", "release": "soft", "switch": "touch"}


def build(name, take):
    """A take, its balance pulled to its kind's TONE (a loop shaped round its seam), at -1 dBFS peak."""
    x = CANDIDATES[name][take]()
    tone = getattr(CANDIDATES[name][take], "tone", KIND_TONE[name.split("_")[1]])
    if name in LOOPS:
        n = len(x)
        x = shape(np.tile(x, 3), tone)[n:2 * n]
        x = x - np.mean(x)
        z = np.where((x[:-1] < 0) & (x[1:] >= 0))[0]
        x = np.roll(x, -int(z[0] + 1))  # (starts at a rising zero crossing: the game starts a loop at its first sample)
    else:
        x = fade(hp(shape(x, tone), 45), 0.002, 0.01)  # (and clean ends whatever the recipe left)
    return norm(x)


def volume_for(name, x):
    return float(min(1.0, round(10 ** ((TARGET[name.split("_")[1]] - rms100(x)) / 20), 3)))


def write_wav(path, x):
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2")
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())


def write_ogg(path, x):
    tmp = path.with_name("." + path.stem + ".wav")
    write_wav(tmp, x)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(tmp), "-c:a", "libvorbis", "-q:a", "6", "-fflags", "+bitexact",
                    "-flags:a", "+bitexact", "-map_metadata", "-1", str(path)], check=True)
    tmp.unlink()


def install():
    """The picks into the assets (oggs to a scratch name first, then moved), and the override.* events in sounds.json
    replaced in place (the rest of the file byte for byte)."""
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.ogg"):
        old.unlink()
    volumes = {}
    for name, take in PICK.items():
        if take is None:
            continue
        x = build(name, take)
        tmp = OUT / f"{name}.ogg.part.ogg"
        write_ogg(tmp, x)
        tmp.rename(OUT / f"{name}.ogg")
        volumes[name] = volume_for(name, x)
        print(f"{name:16} take {take}  {len(x) / SR:5.2f} s  volume {volumes[name]}")
    path = ASSETS / "sounds.json"
    j = json.loads(path.read_text())
    for k in [k for k in j if k.startswith("override.")]:
        del j[k]
    for name, vol in volumes.items():
        model, what = name.split("_", 1)
        j[f"override.{model}.{what}"] = {
            "sounds": [{"name": f"orbitallaser:override/{name}", "volume": vol, "attenuation_distance": 24 if what == "fire" else 16,
                        "preload": True}],
            "subtitle": f"subtitles.orbitallaser.override.{SUBTITLE[what]}",
        }
    path.write_text(json.dumps(j, indent=2, ensure_ascii=False) + "\n")


def main():
    global RAW
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raw", type=Path, default=RAW, help="the downloaded recordings")
    ap.add_argument("--out", type=Path, help="write every candidate as NAME_TAKE.wav here (with its volume in volumes.json)")
    ap.add_argument("--install", action="store_true", help="write the picks into the assets and sounds.json")
    a = ap.parse_args()
    RAW = a.raw
    if a.out:
        a.out.mkdir(parents=True, exist_ok=True)
        vols = {}
        for name, takes in CANDIDATES.items():
            for take in takes:
                x = build(name, take)
                write_wav(a.out / f"{name}_{take}.wav", x)
                vols[f"{name}_{take}"] = volume_for(name, x)
        (a.out / "volumes.json").write_text(json.dumps(vols, indent=1))
    if a.install:
        install()


if __name__ == "__main__":
    main()
