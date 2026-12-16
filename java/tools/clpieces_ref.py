#!/usr/bin/env python3
"""The card's own answers for the Colossi's burst (cl_bsrc, cl_pc, cl_pc_r), for ClPiecesTest.

    tools/clpieces_ref.py --orbital-laser RUST_CHECKOUT --words TABLE.words [--converter PATH]   (through the card's gate)

The pass's original GLSL (tools/build_shader.py's colossi pass with its [cl pieces] step left out, so cl_bsrc, cl_pc and cl_pc_r are
naga's translation of colossi.wgsl's own) is drawn by tools/passbench with a main of its own: row y is a clock (ROWS: dense through
the burst and the flights, then to the end), each column a value: for piece i of giant g, four vec4s from column 4 (40 g + i): its
p and age, vel and tl, e and v, then L, its mesh (as float bits) and t; then five vec4s for each giant's cl_bsrc (from column
COL_BS + 10 g: hp and hs, hr's columns, s[0], s[1], e[0], e[1], w[0], w[1]); and cl_pc_r's three columns for each piece (from
COL_R + 3 (40 g + i)). Read as floats (PB_OUT32).
TABLE is a strike's table as the game dumped it (mcctl pbdump: NN.words); CONFIGS change some of its words (flags, the giants'
ground, the burst's arm pieces, the crater's floor) so more of cl_pc's branches are met.
Written to common/src/test/resources/dev/orbital/colossi/clpieces-gpu.bin.gz: "CLPC", the configs' count, then for each its first 1024 words
(all cl_bsrc and cl_pc read), the five giants' cl_bsrc (31 floats each: hr, hp, hs, w[0], w[1], e[0], e[1], s[0], s[1]), each
piece's e, v, L and mesh (6 floats, the mesh as its bits: none of them depends on the clock), the rows' count and for each row its t
and every piece's p, age, vel, tl and turn (17 floats), little-endian.
"""
import argparse, gzip, os, struct, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
J = HERE.parent
sys.path.insert(0, str(HERE))
import build_shader  # noqa: E402

NG, NP = 5, 40
COL_BS = 4 * NG * NP          # 800
COL_R = COL_BS + 10 * NG      # 850
W = COL_R + 3 * NG * NP       # 1450
ROWS = 30


def rec(g):
    return 640 + 64 * g


def f2u(x):
    return struct.unpack("<I", struct.pack("<f", x))[0]


def u2f(x):
    return struct.unpack("<f", struct.pack("<I", x))[0]


def config(words, k):
    w = list(words)
    if k == 1:
        # (terrain off: cl_dbland gives the giant's own ground; other burst masks, the ground moved)
        w[3] = 3
        for g in range(NG):
            w[rec(g) + 47] = [0x18, 0x60, 0x78, 0x00, 0x7F][g]
            w[rec(g) + 5] = f2u(u2f(w[rec(g) + 5]) + [-12.5, 7.0, 0.0, 23.25, -3.0][g])
    if k == 2:
        # (terrain on, the crater's floor and the slam points elsewhere, other masks)
        w[3] = 11
        w[4] = f2u(u2f(w[4]) - 17.0)
        for g in range(NG):
            w[rec(g) + 47] = [0x78, 0x08, 0x50, 0x28, 0x10][g]
            for c, d in enumerate([9.0, -6.0, 14.0]):
                w[rec(g) + 44 + c] = f2u(u2f(w[rec(g) + 44 + c]) + d * (1 if g % 2 else -1))
    return w


CHECK_MAIN = """
void main() {
    uint _l = md_len_read();
    md_len_v = _l;
    int x = int(gl_FragCoord.x);
    int y = int(gl_FragCoord.y);
    float t = y < 18 ? 22.0 + float(y) * 0.1 : 23.7 + float(y - 17) * 0.9;
    vec4 o = vec4(0.0);
    if (x < %(COL_BS)d) {
        uint gi = uint(x / 4);
        uint g = gi / 40u;
        uint i = gi %% 40u;
        int k = x %% 4;
        uint b = 640u + 64u * g;
        ClPc pc = cl_pc(g, i, t - cl_tb(g), cl_bsrc(g), cl_f(b + 5u) + CL_BURY);
        if (k == 0) { o = vec4(pc.p, pc.age); }
        else if (k == 1) { o = vec4(pc.vel, pc.tl); }
        else if (k == 2) { o = vec4(pc.e, pc.v); }
        else { o = vec4(pc.L, float(pc.mesh), t, 0.0); }
    } else if (x < %(COL_R)d) {
        uint g = uint((x - %(COL_BS)d) / 10);
        int k = (x - %(COL_BS)d) %% 10;
        ClBs bs = cl_bsrc(g);
        if (k == 0) { o = vec4(bs.hp, bs.hs); }
        else if (k < 4) { o = vec4(bs.hr[k - 1], 0.0); }
        else if (k == 4) { o = vec4(bs.s[0], 0.0); }
        else if (k == 5) { o = vec4(bs.s[1], 0.0); }
        else if (k == 6) { o = vec4(bs.e[0], 0.0); }
        else if (k == 7) { o = vec4(bs.e[1], 0.0); }
        else if (k == 8) { o = vec4(bs.w[0], 0.0); }
        else { o = vec4(bs.w[1], 0.0); }
    } else {
        uint gi = uint((x - %(COL_R)d) / 3);
        uint g = gi / 40u;
        uint i = gi %% 40u;
        int k = (x - %(COL_R)d) %% 3;
        uint b = 640u + 64u * g;
        ClPc pc = cl_pc(g, i, t - cl_tb(g), cl_bsrc(g), cl_f(b + 5u) + CL_BURY);
        mat3x3 r = cl_pc_r(pc);
        o = vec4(r[k], 0.0);
    }
    _fs2p_location0 = o;
}
""" % {"COL_BS": COL_BS, "COL_R": COL_R}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--orbital-laser", required=True, type=Path)
    ap.add_argument("--words", required=True, type=Path)
    ap.add_argument("--converter", type=Path, default=build_shader.default_converter())
    a = ap.parse_args()
    work = Path(tempfile.mkdtemp(prefix="clpieces-"))
    build_shader.cl_pieces = lambda s: s  # (the original's cl_debris, cl_bsrc, cl_pc)
    sys.argv = ["build_shader.py", "colossi", "--orbital-laser", str(a.orbital_laser), "--converter", str(a.converter), "--out", str(work),
                "--work", str(work / "w")]
    build_shader.main()
    src = (work / "colossi.fsh").read_text()
    frag = src[:src.index("\nvoid main() {")] + CHECK_MAIN
    (work / "check.fsh").write_text(frag)
    raw = a.words.read_bytes()
    words = list(struct.unpack("<%dI" % (len(raw) // 4), raw))
    assert words[0] == 0xC0105510, "not a Colossi table"
    h = ROWS
    out = bytearray(b"CLPC" + struct.pack("<i", 3))
    for k in range(3):
        w = config(words, k)
        d = work / ("in%d" % k)
        d.mkdir()
        (d / "00.size").write_text("%d %d\n" % (W, h))
        (d / "00.color").write_bytes(bytes(W * h * 4))
        (d / "00.depth").write_bytes(bytes(W * h * 4))
        frame = bytearray(592)
        struct.pack_into("<4f", frame, 272, W, h, 1.0 / W, 1.0 / h)  # (resolution)
        (d / "00.frame").write_bytes(bytes(frame))
        (d / "00.words").write_bytes(struct.pack("<%dI" % len(w), *w))
        r = subprocess.run([str(J / "build/passbench"), str(d), "00", "1", str(d / "o.ppm"), "full=" + str(work / "check.fsh")],
                           env=dict(os.environ, PB_OUT32="1"), capture_output=True, text=True)
        if r.returncode != 0 or "rror" in r.stdout + r.stderr:
            sys.exit(r.stdout + r.stderr)
        px = (d / "o.ppm.f32").read_bytes()  # (rows from the top: row y of the picture is gl_FragCoord.y = h - 1 - y)

        def at(y, x):
            return struct.unpack_from("<4f", px, (((h - 1 - y) * W) + x) * 16)
        out += struct.pack("<1024I", *w[:1024])
        for g in range(NG):
            v = [at(0, COL_BS + 10 * g + j) for j in range(10)]
            hr = list(v[1][:3]) + list(v[2][:3]) + list(v[3][:3])
            out += struct.pack("<31f", *hr, *v[0][:3], v[0][3], *v[8][:3], *v[9][:3], *v[6][:3], *v[7][:3], *v[4][:3], *v[5][:3])
        for gi in range(NG * NP):
            e = at(0, 4 * gi + 2)
            m = at(0, 4 * gi + 3)
            out += struct.pack("<6f", e[0], e[1], e[2], e[3], m[0], m[1])
        out += struct.pack("<i", h)
        for y in range(h):
            out += struct.pack("<f", at(y, 3)[2])
            for gi in range(NG * NP):
                p = at(y, 4 * gi)
                v = at(y, 4 * gi + 1)
                rr = [at(y, COL_R + 3 * gi + c)[:3] for c in range(3)]
                out += struct.pack("<17f", *p, *v, *rr[0], *rr[1], *rr[2])
    dst = J / "common/src/test/resources/dev/orbital/colossi/clpieces-gpu.bin.gz"
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_bytes(gzip.compress(bytes(out), 9, mtime=0))
    print("wrote", dst, len(out), "bytes,", dst.stat().st_size, "gzipped")


if __name__ == "__main__":
    main()
