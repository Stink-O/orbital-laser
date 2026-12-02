#!/usr/bin/env python3
"""The Uplink's key art: one picture a laser for the wheel's plate, cut from the repo's docs/ pictures.

Each is cropped to 16:9 about its middle (after its `CUT`, if it has one) and scaled to 384 x 216, and written as an item texture
(orbital-laser-mod/assets/orbital/textures/item/uplink/<key>.png) so the game's GUI atlas holds it and the wheel draws it
as `orbital:item/uplink/<key>`. A laser missing here shows a quiet placeholder in its colour.

    python3 tools/uplink_art.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "orbital-laser-mod/assets/orbital/textures/item/uplink"
SIZE = (384, 216)
ART = {
    "plasma": "02-impact",
    "godly": "06-godly",
    "blackhole": "16-downfall-black-hole",
    "meteor": "09-meteor-impact",
    "mothership": "11-mothership",
    "downfall": "15-downfall-crash",
    "planetkiller": "17-planet-killer-lightning",
    "crystalbloom": "22-crystal-bloom-prism",
    "sinkhole": "26-sinkhole-collapse",
    "payload": "32-payload-column",
    "nuke": "35-nuke-cloud",
    "rod": "39-rod-burst",
    "supercell": "43-supercell-strike",
    "hurricane": "branding/hurricane-card",
    "tsunami": "46-tsunami-wall",
    "fold": "50-fold-tube",
    "supervolcano": "55-supervolcano-column",
    "skybreak": "59-skybreak-eye",
    "carpetbomb": "64-carpetbomb-run",
    "worldeater": "68-worldeater-arch",
    "convergence": "73-convergence-clash",
    "earthquake": "78-earthquake-cliff",
    "sixstars": "83-sixstars-impact",
    "colossi": "85-colossi-slam",
    "unloading": "91-unloading-fall",
}
# The part of a source picture to use, as fractions of it (left, top, right, bottom): these two were taken with the
# old status panel in their top right corner, which the wheel's plate must not show.
CUT = {
    "godly": (0.0, 0.14, 0.86, 1.0),
    "meteor": (0.0, 0.14, 0.86, 1.0),
}


def cover(im: Image.Image, cut: tuple[float, float, float, float] | None = None) -> Image.Image:
    if cut:
        w, h = im.size
        im = im.crop((round(cut[0] * w), round(cut[1] * h), round(cut[2] * w), round(cut[3] * h)))
    w, h = im.size
    want = SIZE[0] / SIZE[1]
    if w / h > want:
        nw = round(h * want)
        im = im.crop(((w - nw) // 2, 0, (w - nw) // 2 + nw, h))
    else:
        nh = round(w / want)
        im = im.crop((0, (h - nh) // 2, w, (h - nh) // 2 + nh))
    return im.resize(SIZE, Image.LANCZOS)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for key, name in ART.items():
        src = next((p for p in (ROOT / "docs" / f"{name}{ext}" for ext in (".jpg", ".png")) if p.exists()), None)
        if src is None:
            print(f"{key}: no picture ({name})")
            continue
        cover(Image.open(src).convert("RGB"), CUT.get(key)).save(OUT / f"{key}.png", optimize=True)
        print(f"{key}: {src.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
