#!/usr/bin/env python3
"""The card's own answers for the Earthquake's plates in its waterfalls (eq_fall_plate), for EqFallPlatesTest.

    tools/eqfall_ref.py --orbital-laser RUST_CHECKOUT [--converter PATH]      (through the card's gate)

The pass's original GLSL (tools/build_shader.py's earthquake pass with its [eq plates] step left out, so eq_fall_plate is naga's
translation of earthquake.wgsl's own) is drawn by tools/passbench with a main of its own: pixel (2 i + j, y) works out plate i at
the clock of row y and writes mo and the clock (j 0) or tl (j 1), as floats (PB_OUT32). Each of CONFIGS is a table's words 1-8 and
a seed param, as eq_cfg reads them. Written to common/src/test/resources/dev/orbital/earthquake/eqfallplates-gpu.bin.gz: "EQFP", the
configs' count, then for each its seed, its eight words (as floats), its rows' count and every row's 21 plates' eight floats (t,
mo.x, mo.y, mo.z, tl.x, tl.y, tl.z, tl.w), little-endian.
"""
import argparse, gzip, os, struct, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
J = HERE.parent
sys.path.insert(0, str(HERE))
import build_shader  # noqa: E402

# (seed param; words 1-8: fault direction x, z (integers about 256 long), reach, pace, slip and heave (hundredths), rest, rider)
CONFIGS = [
    (294.0, [242.0, 84.0, 250.0, 1.0, 100.0, 100.0, 1.0, -1.0]),      # as the played world's strike (the dumps' table): terrain on
    (7777.0, [-91.0, 239.0, 210.0, 1.3, 140.0, 80.0, 0.0, 1.0]),     # terrain off (the plates ease back home), riding plate 1
    (123456.0, [0.0, -256.0, 320.0, 0.7, 60.0, 150.0, 1.0, 0.0]),    # another seed, pace and knobs, riding plate 0
]
ROWS = 160
CHECK_MAIN = """
void main() {
    uint _l = md_len_read();
    md_len_v = _l;
    int x = int(gl_FragCoord.x);
    int y = int(gl_FragCoord.y);
    int plate = x / 2;
    float t = y < 10 ? float(y) * 0.55 : (y < 130 ? 5.45 + float(y - 10) * 0.13 : 21.1 + float(y - 130) * 0.85);
    EqFallPlate f = eq_fall_plate(eq_cfg(), plate, t);
    _fs2p_location0 = (x % 2 == 0) ? vec4(f.mo, t) : f.tl;
}
"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--orbital-laser", required=True, type=Path)
    ap.add_argument("--converter", type=Path, default=build_shader.default_converter())
    a = ap.parse_args()
    work = Path(tempfile.mkdtemp(prefix="eqfall-"))
    build_shader.eq_plates = lambda s: s  # (the original's eq_falls and eq_fall_plate)
    sys.argv = ["build_shader.py", "earthquake", "--orbital-laser", str(a.orbital_laser), "--converter", str(a.converter), "--out", str(work),
                "--work", str(work / "w")]
    build_shader.main()
    src = (work / "earthquake.fsh").read_text()
    frag = src[:src.index("\nvoid main() {")] + CHECK_MAIN
    (work / "check.fsh").write_text(frag)
    w, h = 42, ROWS
    out = bytearray(b"EQFP" + struct.pack("<i", len(CONFIGS)))
    for k, (seed, cfg) in enumerate(CONFIGS):
        d = work / ("in%d" % k)
        d.mkdir()
        (d / "00.size").write_text("%d %d\n" % (w, h))
        (d / "00.color").write_bytes(bytes(w * h * 4))
        (d / "00.depth").write_bytes(bytes(w * h * 4))
        frame = bytearray(592)
        struct.pack_into("<4f", frame, 272, w, h, 1.0 / w, 1.0 / h)  # (resolution)
        struct.pack_into("<f", frame, 400, seed)  # (mod_params[2].x: seed_v)
        (d / "00.frame").write_bytes(bytes(frame))
        words = [5151.0] + cfg
        (d / "00.words").write_bytes(struct.pack("<%df" % len(words), *words))
        r = subprocess.run([str(J / "build/passbench"), str(d), "00", "1", str(d / "o.ppm"), "full=" + str(work / "check.fsh")],
                           env=dict(os.environ, PB_OUT32="1"), capture_output=True, text=True)
        if r.returncode != 0 or "rror" in r.stdout + r.stderr:
            sys.exit(r.stdout + r.stderr)
        px = (d / "o.ppm.f32").read_bytes()  # (rows from the top: row y of the picture is gl_FragCoord.y = h - 1 - y)
        out += struct.pack("<f8fi", seed, *cfg, h)
        for y in range(h):
            row = h - 1 - y
            for i in range(21):
                p0 = struct.unpack_from("<4f", px, ((row * w) + 2 * i) * 16)
                p1 = struct.unpack_from("<4f", px, ((row * w) + 2 * i + 1) * 16)
                out += struct.pack("<8f", p0[3], p0[0], p0[1], p0[2], *p1)
    dst = J / "common/src/test/resources/dev/orbital/earthquake/eqfallplates-gpu.bin.gz"
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_bytes(gzip.compress(bytes(out), 9, mtime=0))
    print("wrote", dst, len(out), "bytes,", dst.stat().st_size, "gzipped")


if __name__ == "__main__":
    main()
