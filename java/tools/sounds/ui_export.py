#!/usr/bin/env python3
"""The Uplink's interface sounds as the mod ships them (2026-12-06): Kyle's picks, rendered into the mod's assets.

  - the ordinary sounds: round 5's C Padded (ui_render5.py, palette "c"), each in several takes the game picks between
    at random (round 13's variation: the same object struck slightly differently, ui_render13.c_variant), take 0 the
    set as Kyle heard and picked it
  - the blade click: round 15's K1 Soft precise (ui_render15.click), five takes; the game repitches each blade's click to
    a note of a harmony picked per open (round 16, client/wheel/UiSounds.java)
  - the laser pick: round 18's S2 Breath (ui_render18.py, "s2"; Kyle 2026-12-07 "S2 is great!"), its three takes as on
    the page, folded to mono (they are all but mono: L and R correlate 0.999), at the level they were heard at

Files: common/src/main/resources/assets/orbitallaser/sounds/ui/NAME_N.ogg, mono 48 kHz (mono so the game can place the
blade clicks left and right), at the level they were heard at on the review pages (played at volume 1.0); their events
are sounds.json's "ui.*" keys (`--json` prints the entries). Deterministic: the same files every run.

    T=$ORBITAL_AUDIO_TOOLS
    java/tools/capped.sh -m 4G $T/venv/bin/python java/tools/sounds/ui_export.py          # writes the files
    ... ui_export.py --json                                                                # the sounds.json entries
"""
import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from pathlib import Path

import ui_render as r2
import ui_render3 as r3
import ui_render5 as r5
import ui_render13 as r13
import ui_render15 as r15
import ui_render18 as r18
from ui_render import write_ogg

DEST = r2.REPO / "common/src/main/resources/assets/orbitallaser/sounds/ui"
# takes per sound (the plan in round 13's report; the most frequent get the most)
TAKES = {"hover": 6, "select": 5, "turn": 5, "on": 4, "off": 4, "open": 4, "close": 4, "confirm": 3, "deny": 3,
         "warn": 2, "stop": 2}
BLADE_TAKES = r15.TAKES
PICK_TAKES = 3


def render():
    out = {}
    sets = [r13.c_variant(v) for v in range(max(TAKES.values()))]
    for name, k in TAKES.items():
        for v in range(k):
            raw = sets[v][name]
            if name in r5.EASE_MORE:                  # as round 5 finished them (its deny and close eased a little more)
                raw = r2.ease_top(raw, r5.EASE_MORE[name])
            out[f"{name}_{v}"] = r3.finish(raw, name)
    for v in range(BLADE_TAKES):
        out[f"blade_{v}"] = r15.click("k1", v)
    for v in range(PICK_TAKES):
        st = r18.take("s2", v)
        out[f"pick_{v}"] = (st[0] + st[1]) / 2
    return out


def entries():
    ev = {}
    for name, k in list(TAKES.items()) + [("blade", BLADE_TAKES), ("pick", PICK_TAKES)]:
        ev[f"ui.{name}"] = {"sounds": [{"name": f"orbitallaser:ui/{name}_{v}", "preload": True} for v in range(k)]}
    return ev


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--json", action="store_true")
    args = ap.parse_args()
    if args.json:
        print(json.dumps(entries(), indent=2))
        return
    files = render()
    with tempfile.TemporaryDirectory() as tmp:                # whole, then moved in
        tmp = Path(tmp)
        for n, x in files.items():
            write_ogg(x, tmp / f"{n}.ogg")
        if DEST.exists():
            shutil.rmtree(DEST)
        shutil.copytree(tmp, DEST)
    for p in sorted(DEST.glob("*.ogg")):
        print(f"  {hashlib.sha256(p.read_bytes()).hexdigest()[:12]}  {p.name}")


if __name__ == "__main__":
    sys.exit(main())
