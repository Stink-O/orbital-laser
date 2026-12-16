#!/usr/bin/env python3
"""What of a strike's sounds reached the player's ears: the game's own sound output against the sounds the mod handed it.

Start the game with OpenAL Soft writing what it mixes to a file instead of a sound card, and with the mod's sound log on:

    ALSOFT_DRIVERS=wave ALSOFT_CONF=FILE   # FILE: "[wave]\\nfile = /path/sound.wav"
    -Dorbital.sounds.log=true              # the game's log then has "[sound] EVENT volume V at strike clock T s: started"

then  tools/sounds/heard.py LOG sound.wav [--laser fold] [--expect tools/parity/rust-fold-near.txt.gz]

For every sound the log says was handed to the game's sound engine in the player's ears, it looks for that sound's file in the
recording where the strike's clock puts it, and prints how loud it found it (1.00: the file at full volume; "of it": against the
volume it was played at) and how late.
Sounds sent to play at a point ("sent from ..., D blocks off" in the log) are looked for at the volume the game fades them to at that
distance. A sound the engine was handed but that is not in the recording is the fault this looks for (the engine has few channels for
streamed sounds, and gives no word when it drops one). --expect adds the Rust plan's sounds that were never handed over.
Only sounds played in the ears are measured (a log made before the pitch was written has each pitch from 0.8 to 1.2 tried).
"""
import argparse
import gzip
import json
import os
import re
import subprocess
import sys

import numpy as np
from scipy.signal import fftconvolve

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "..", "common", "src", "main", "resources", "assets", "orbitallaser")
if not os.path.isdir(ASSETS):  # (before the sources moved into common/)
    ASSETS = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "orbitallaser")


def read_wav(path):
    # (OpenAL Soft writes 32-bit float samples in a WAVE_FORMAT_EXTENSIBLE file, which Python's wave module does not read)
    rate = int(subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries", "stream=sample_rate", "-of", "csv=p=0", path],
                              capture_output=True, check=True, text=True).stdout.strip())
    return rate, decode(path, rate)


CACHE = {}


def decode(path, rate, pitch=1.0):
    # (a sound played at pitch p runs p times as fast: the file made at rate / p samples a second, read at rate)
    key = (path, rate, round(pitch, 3))
    if key not in CACHE:
        out = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "f32le", "-ac", "1", "-ar", str(int(round(rate / pitch))), "-"],
                             capture_output=True, check=True).stdout
        CACHE[key] = np.frombuffer(out, dtype=np.float32)
    return CACHE[key]


# (a log made before the pitch was written: the pitches tried, the best kept)
PITCHES = [round(0.80 + 0.01 * k, 2) for k in range(41)]


def files_of(event, sounds):
    e = sounds.get(event.split(":", 1)[1])
    if not e:
        return []
    out = []
    for s in e["sounds"]:
        name = s["name"] if isinstance(s, dict) else s
        out.append(os.path.join(ASSETS, "sounds", name.split(":", 1)[1] + ".ogg"))
    return out


def reach(event, vol, dist, path, sounds):
    """How much of a sound played at a point `dist` blocks off the game lets through: 1 at the point, 0 at its distance."""
    e = sounds.get(event.split(":", 1)[1]) or {}
    att = max([(s.get("attenuation_distance", 16) if isinstance(s, dict) else 16) for s in e.get("sounds", [])] or [16])
    ch = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries", "stream=channels", "-of", "csv=p=0", path],
                        capture_output=True, text=True).stdout.strip()
    if ch == "2":
        return 1.0
    return max(0.0, 1.0 - dist / (att * max(vol, 1.0)))


def secs(hms):
    h, m, s = hms.split(":")
    return int(h) * 3600 + int(m) * 60 + int(s)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("log")
    ap.add_argument("wav")
    ap.add_argument("--laser", help="only sounds of this laser (orbitallaser:LASER.*)")
    ap.add_argument("--expect", help="a Rust parity dump: its sounds that the log lacks are listed too")
    ap.add_argument("--strike", type=int, default=0, help="which strike of the laser in the log (0: the first)")
    a = ap.parse_args()
    sounds = json.load(open(os.path.join(ASSETS, "sounds.json")))
    rate, rec = read_wav(a.wav)
    opened = None
    played = []  # (wall seconds, clock, event, volume, started)
    for line in open(a.log, errors="replace"):
        m = re.match(r"\[(\d\d:\d\d:\d\d)\]", line)
        if not m:
            continue
        t = secs(m.group(1))
        if "OpenAL initialized" in line and opened is None:
            opened = t
        m2 = re.search(r"\[sound\] (\S+) volume (\S+)(?: pitch (\S+))? at strike clock (\S+) s: (.*)$", line)
        if m2 and (not a.laser or m2.group(1).startswith("orbitallaser:" + a.laser + ".")):
            clock = None if m2.group(4) == "-" else float(m2.group(4))
            pitch = float(m2.group(3)) if m2.group(3) else None
            how = m2.group(5).strip()
            # (a sound sent to play at a point: "sent from X Y Z, D blocks off"; the game fades it to nothing at the sound's own
            # distance, unless its file is stereo, which OpenAL plays as it is)
            far = re.search(r"sent from .*, (\S+) blocks off", how)
            played.append((t, clock, m2.group(1), float(m2.group(2)), how.startswith("started") or far is not None, pitch,
                           float(far.group(1)) if far else None))
    if opened is None or not played:
        sys.exit("no '[sound]' lines (start the game with -Dorbital.sounds.log=true) or no 'OpenAL initialized' line in the log")
    # (the strikes of the laser: a new one where the clock goes back)
    strikes, cur = [], []
    for p in played:
        if cur and p[1] is not None and cur[-1][1] is not None and p[1] < cur[-1][1] - 1.0:
            strikes.append(cur)
            cur = []
        cur.append(p)
    strikes.append(cur)
    played = strikes[min(a.strike, len(strikes) - 1)]
    print(f"recording: {len(rec) / rate:.1f} s at {rate} Hz, peak {np.abs(rec).max():.3f}; {len(played)} sounds handed to the engine in this strike")

    def find(ref, around, reach):
        lo = max(0, int((around - reach) * rate))
        hi = min(len(rec), int((around + reach) * rate) + len(ref))
        seg = rec[lo:hi]
        if len(seg) < len(ref):
            return None
        c = fftconvolve(seg, ref[::-1], mode="valid")
        e = np.cumsum(np.concatenate(([0.0], seg.astype(np.float64) ** 2)))
        en = np.sqrt(np.maximum(e[len(ref):] - e[: len(e) - len(ref)], 1e-12))
        rn = float(np.sqrt(np.sum(ref.astype(np.float64) ** 2)))
        k = int(np.argmax(c))
        return (lo + k) / rate, float(c[k] / (rn * rn)), float(c[k] / (rn * en[k]))

    # the strike's clock 0 in the recording: from the best-matched sounds, searched wide (the log's times are whole seconds)
    zero = []
    for (wall, clock, event, vol, started, pitch, dist) in played:
        fs = files_of(event, sounds)
        if not fs or clock is None or dist is not None:
            continue
        best = None
        for f in fs:
            r = find(decode(f, rate, pitch or 1.0), wall - opened, 4.0)
            if r and (best is None or r[2] > best[2]):
                best = r
        if best and best[2] > 0.5:
            zero.append(best[0] - clock)
    if not zero:
        print("no sound of this strike was found in the recording at all")
        z = played[0][0] - opened - (played[0][1] or 0.0)
    else:
        z = float(np.median(zero))
    print(f"the strike's clock 0 is at {z:.2f} s of the recording ({len(zero)} sounds agree within {np.ptp(zero) if zero else 0:.2f} s)\n")
    print(f"{'clock':>7}  {'sound':<34} {'volume':>6} {'pitch':>5} {'handed':<14} {'heard':<6} {'loudness':>8} {'of it':>6} {'match':>6} {'late':>7}")
    missing = 0
    for (wall, clock, event, vol, started, pitch, dist) in played:
        fs = files_of(event, sounds)
        if clock is None or not fs:
            print(f"{'-':>7}  {event:<34} {'started' if started else 'NOT STARTED':<12} (not measured)")
            continue
        sent = vol
        if dist is not None:
            # (a volume over 1 is no louder, it only carries further: the game's engine clamps the gain to 1 and fades it to nothing
            # at the volume x the sound's distance, `reach`)
            vol = min(vol, 1.0) * reach(event, vol, dist, fs[0], sounds)
        best = None
        found = pitch
        for f in fs:
            for pt in ([pitch] if pitch else PITCHES):
                r = find(decode(f, rate, pt), z + clock, 0.25)
                if r and (best is None or r[1] > best[1]):
                    best = r
                    found = pt
        # (heard: found within a quarter second of its place at half its volume or more. A file that is not there comes out at a
        # few hundredths; the match, how much of what sounds there is this file, is low for a quiet sound under louder ones)
        quiet = vol < 0.12
        ok = best is not None and vol > 0 and best[1] >= 0.5 * vol
        missing += 0 if ok or quiet else 1
        handed = "NOT STARTED" if not started else "started" if dist is None else f"at {dist:.0f} blocks"
        print(f"{clock:7.2f}  {event:<34} {vol:6.2f} {found or 1.0:5.2f} {handed:<14} {'quiet' if quiet else 'yes' if ok else 'NO':<6} "
              + (f"{best[1]:8.2f} {best[1] / vol if vol > 0 else 0:6.2f} {best[2]:6.2f} {best[0] - z - clock:+7.2f}" if best else ""))
    if a.expect:
        want = []
        op = gzip.open if a.expect.endswith(".gz") else open
        for line in op(a.expect, "rt"):
            t = line.split()
            if t and t[0] == "sound" and (not a.laser or t[2].startswith("orbitallaser:" + a.laser + ".")):
                want.append((float(t[1]), t[2]))
        have = {}
        for p in played:
            have[p[2]] = have.get(p[2], 0) + 1
        print(f"\nthe Rust plan ({os.path.basename(a.expect)}): {len(want)} sounds")
        for (t, ev) in want:
            if have.get(ev, 0) > 0:
                have[ev] -= 1
            else:
                missing += 1
                print(f"{t:7.2f}  {ev:<34} never handed to the engine")
    print(f"\n{missing} missing")
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
