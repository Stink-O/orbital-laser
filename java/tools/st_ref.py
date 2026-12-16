#!/usr/bin/env python3
"""The card's own answers for the Black Hole's debris (debris_piece) and the Meteor Storm's meteors (met_where, met_class, met_dir), for
BhDebrisTest and MtRocksTest.

    tools/st_ref.py   (through the card's gate; needs build/passbench)

The committed strike.fsh (naga's translation of strike.wgsl, whose debris_piece and met_* are the original's) is drawn by tools/passbench
with a main of its own, for each of CONFIGS (target, facing, seed, the hit block's y, as the pass's params carry them; the camera put at
the target, so a piece's place comes out from the target, as BhDebris writes it): row y is a clock (4.05 + 0.42 y s: before the fire to
past the evaporation), and for piece i columns 4i to 4i + 3: c and alive, u and k, tide, r and glow (debris_piece with the frame's horizon
and disk worked out as singularity does); from column 640, in row 0, for meteor i from -1 two columns: met_where and met_class (as a
float), met_dir (the big one's with 0.42 and 0, the others' with 0.62 and 1). Read as floats (PB_OUT32).
Written to common/src/test/resources/dev/orbital/blackhole/strike-gpu.bin.gz: "STRF", the configs' count, then for each its six numbers (tx, ty,
tz, wing, seed, by), the rows' count and for each row its clock and 160 pieces' 16 floats, then for each of the 73 meteors its 8 floats
and for each row its flicker and the row's clock; little-endian.
"""
import gzip, os, struct, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
J = HERE.parent
NP = 160
NM = 73
COL_M = 4 * NP
W = COL_M + 3 * NM
ROWS = 32
# (the Black Hole and the Meteor Storm in the played test world as dumped (seeds 606 and 966), and others: far from the origin, other facings,
# the highest seed (Strike.java's are 0 to 999) and the lowest,
# under the sea)
CONFIGS = [
    (-528.378, 85.80673, -1076.0, -2.5132358, 606.0, 85.0),
    (-732.445, 49.0, -1722.8195, 1.884975, 966.0, 48.0),
    (12034.5, 71.0, -8803.5, 0.4, 999.0, 70.0),
    (-150.25, -12.0, 333.75, 3.0, 7.0, -13.0),
]

CHECK_MAIN = """
void main() {
    int x = int(gl_FragCoord.x);
    int y = int(gl_FragCoord.y);
    vec4 o = vec4(0.0);
    vec3 tgt = _group_0_binding_4_fs.mod_params[0].xyz;
    float seed = _group_0_binding_4_fs.mod_params[2].x;
    if (x < %(COL_M)d) {
        float time = 4.05 + 0.42 * float(y);
        float fire_t = time - 4.0;
        bool fired = fire_t > 0.0;
        float ft = max(fire_t, 0.0);
        float left = clamp((10.0 - ft) / 1.6, 0.0, 1.0);
        float life = fired ? smoothstep(0.0, 0.07, ft) * pow(left, 0.4) : 0.0;
        float ring_in = 0.12 * exp(-ft * 6.0);
        float rs = 3.6 * life * (1.0 + ring_in + 0.03 * sin(time * 5.0));
        float a = _group_0_binding_4_fs.mod_params[1].z;
        vec3 n = normalize(vec3(0.0, 1.0, 0.0) + 0.32 * vec3(cos(a), 0.0, sin(a)));
        vec3 H = vec3(0.0, 28.0, 0.0);
        Piece pc = debris_piece(x / 4, ft, seed, tgt, tgt, H, n, rs);
        int k = x %% 4;
        if (k == 0) { o = vec4(pc.c, pc.alive); }
        else if (k == 1) { o = vec4(pc.u, pc.k); }
        else if (k == 2) { o = pc.tide; }
        else { o = vec4(pc.r, pc.glow, time, 0.0); }
    } else {
        float fi = float((x - %(COL_M)d) / 3 - 1);
        int k = (x - %(COL_M)d) %% 3;
        if (k == 0) {
            o = fi < 0.0 ? vec4(0.0) : vec4(met_where(fi, seed), float(met_class(fi, seed)));
        } else if (k == 1) {
            o = vec4(fi < 0.0 ? met_dir(-1.0, seed, 0.42, 0.0) : met_dir(fi, seed, 0.62, 1.0), 0.0);
        } else {
            float time = 4.05 + 0.42 * float(y);
            o = vec4(0.7 + 0.6 * fvnoise(vec2(time * 13.0, fi * 7.0)), time, 0.0, 0.0);
        }
    }
    _fs2p_location0 = o;
}
""" % {"COL_M": COL_M}


def main():
    src = (J / "common/src/client/resources/assets/orbitallaser/shaders/post/strike.fsh").read_text()
    frag = src[:src.index("\nvoid main() {")] + CHECK_MAIN
    work = Path(tempfile.mkdtemp(prefix="stref-"))
    (work / "check.fsh").write_text(frag)
    out = bytearray(b"STRF" + struct.pack("<i", len(CONFIGS)))
    h = ROWS
    for ci, (tx, ty, tz, wing, seed, by) in enumerate(CONFIGS):
        d = work / ("in%d" % ci)
        d.mkdir()
        (d / "00.size").write_text("%d %d\n" % (W, h))
        (d / "00.color").write_bytes(bytes(W * h * 4))
        (d / "00.depth").write_bytes(bytes(W * h * 4))
        frame = bytearray(592)
        struct.pack_into("<4f", frame, 256, tx, ty, tz, 0.0)  # (camera_position: at the target)
        struct.pack_into("<4f", frame, 272, W, h, 1.0 / W, 1.0 / h)  # (resolution)
        struct.pack_into("<16f", frame, 368, tx, ty, tz, 0.0, 0.0, 0.0, wing, 2.0, seed, 1.0, 0.0, by, 0.0, 0.0, 0.0, 0.0)
        (d / "00.frame").write_bytes(bytes(frame))
        (d / "00.words").write_bytes(bytes(16))
        r = subprocess.run([str(J / "build/passbench"), str(d), "00", "1", str(d / "o.ppm"), "full=" + str(work / "check.fsh")],
                           env=dict(os.environ, PB_OUT32="1"), capture_output=True, text=True)
        if r.returncode != 0 or "rror" in r.stdout + r.stderr:
            sys.exit(r.stdout + r.stderr)
        px = (d / "o.ppm.f32").read_bytes()  # (rows from the top: row y of the picture is gl_FragCoord.y = h - 1 - y)

        def at(y, x):
            return struct.unpack_from("<4f", px, (((h - 1 - y) * W) + x) * 16)
        # (the numbers as the pass has them: f32)
        out += struct.pack("<6f", tx, ty, tz, wing, seed, by)
        out += struct.pack("<i", h)
        for y in range(h):
            out += struct.pack("<f", at(y, 3)[2])
            for i in range(NP):
                v = at(y, 4 * i) + at(y, 4 * i + 1) + at(y, 4 * i + 2) + at(y, 4 * i + 3)
                out += struct.pack("<16f", v[0], v[1], v[2], v[4], v[5], v[6], v[7], v[13], v[3], v[8], v[9], v[10], v[11], v[12], 0.0, 0.0)
        for m in range(NM):
            a = at(0, COL_M + 3 * m)
            b = at(0, COL_M + 3 * m + 1)
            out += struct.pack("<8f", a[0], a[1], a[2], a[3], b[0], b[1], b[2], 0.0)
            for y in range(h):
                out += struct.pack("<2f", *at(y, COL_M + 3 * m + 2)[:2])
    dst = J / "common/src/test/resources/dev/orbital/blackhole/strike-gpu.bin.gz"
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_bytes(gzip.compress(bytes(out), 9, mtime=0))
    print("wrote", dst, len(out), "bytes,", dst.stat().st_size, "gzipped")


if __name__ == "__main__":
    main()
