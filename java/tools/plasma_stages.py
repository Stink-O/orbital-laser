#!/usr/bin/env python3
"""Writes the Plasma's QUALITY FAST programs from its whole one.

plasma.fsh is hand-written, one source for all three: `#define STAGE 0` is the whole pass; plasma_half.fsh is the same text with
STAGE 1 (the smoke and the dust alone, at half the width and height), plasma_join.fsh with STAGE 2 (the rest, with those laid over
it). Run after any change to plasma.fsh; PlasmaStagesTest fails while the two are not up to date.
"""
import pathlib

POST = pathlib.Path(__file__).resolve().parent.parent / "common/src/client/resources/assets/orbitallaser/shaders/post"
MARK = "#define STAGE 0\n"

src = (POST / "plasma.fsh").read_text()
assert src.count(MARK) == 1, "plasma.fsh: no single `#define STAGE 0`"
for n, name in ((1, "half"), (2, "join")):
    out = POST / f"plasma_{name}.fsh"
    text = src.replace(MARK, f"#define STAGE {n}\n")
    if not out.exists() or out.read_text() != text:
        out.write_text(text)
        print("wrote", out.name)
