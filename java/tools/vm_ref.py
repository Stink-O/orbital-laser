#!/usr/bin/env python3
"""The card's own answers for where the Supervolcano's mount's shards, fountains and boulders are, for VmBallsTest.

    tools/vm_ref.py --words TABLE.words   (through the card's gate; needs a built passbench: --passbench PATH)

volcano_join.fsh's own vm_set, vm_w, vm_hgt and vm_rock_at (naga's translation of volcano_mount.wgsl, untouched by [vm balls]) are drawn
by passbench with a main of its own: row y is a clock (6 + 0.2 y s: the cracks to past the white-out), and in it, from the vent, the
original's own lines for each object up to its ray test:
  shard i (column i): its sphere's middle and rb; -2 where the loop stops at it (not risen yet);
  fountain i (column 56 + i): its foot B and its height h; -1 where the loop goes on to the next (done), -2 where it stops;
  boulder i (columns 100 + 4 i to 103 + 4 i): its dust's three points (pa, pm, pb as vm_rocks adds its lift), its rock's middle P (with
  its hop) and its size; -1 where the loop goes on (not rolling).
TABLE is the Supervolcano's table as the game dumped it (mcctl pbdump: NN.words).
Written to common/src/test/resources/dev/orbital/supervolcano/vmballs-gpu.bin.gz: "VMBL", the table's words 65536 to 69036, the rows' count;
then for each row its clock and 260 vec4s.
"""
import argparse, gzip, os, struct, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
J = HERE.parent
ROWS = 67
W = 56 + 44 + 4 * 40
LO, HI = 65536, 69036

CHECK_MAIN = """
void main() {
    md_len_v = md_len_read();
    int x = int(gl_FragCoord.x);
    int y = int(gl_FragCoord.y);
    float time = 6.0 + 0.2 * float(y);
    vm_set(time);
    vec4 o = vec4(0.0);
    if (x < 56) {
        uint i = uint(x);
        bool stop = false;
        for (uint j = 0u; j <= i; j++) {
            if (vm_w(66048u + j * 26u + 4u) >= vm.t) { stop = true; }
        }
        uint b = 66048u + i * 26u;
        if (stop) {
            o = vec4(0.0, 0.0, 0.0, -2.0);
        } else {
            float t0 = vm_w(b + 4u);
            float e = clamp((vm.t - t0) / 2.2, 0.0, 1.0);
            float rise = 1.0 - (1.0 - e) * (1.0 - e) * (1.0 - e);
            float h = vm_w(b + 5u);
            float rb = vm_w(b + 25u);
            float y0 = vm_w(b + 2u) + vm_w(b + 3u) * vm.H - 30.0 + (h + 30.0) * rise - h;
            vec3 c = vec3(vm_w(b), y0, vm_w(b + 1u));
            vec3 mid = c + vec3(vm_w(b + 7u) * h, 0.5 * h, vm_w(b + 8u) * h) * 0.5;
            o = vec4(mid, rb);
        }
    } else if (x < 100) {
        uint i = uint(x - 56);
        bool stop = false;
        for (uint j = 0u; j <= i; j++) {
            if (vm_w(67736u + j * 8u + 4u) >= vm.t) { stop = true; }
        }
        uint b = 67736u + i * 8u;
        float t0 = vm_w(b + 4u);
        float a = vm.t - t0;
        float dur = vm_w(b + 5u);
        float h = vm_w(b + 6u);
        float vy = sqrt(2.0 * VM_GF * h);
        float life = 2.0 * vy / VM_GF;
        if (stop) {
            o = vec4(0.0, 0.0, 0.0, -2.0);
        } else if (a > dur + life) {
            o = vec4(0.0, 0.0, 0.0, -1.0);
        } else {
            o = vec4(vm_w(b), vm_w(b + 2u) + vm_w(b + 3u) * vm.H, vm_w(b + 1u), h);
        }
    } else {
        uint i = uint((x - 100) / 4);
        int k = (x - 100) % 4;
        uint b = 68336u + i * 16u;
        float a = vm.t - vm_w(b + 4u);
        float r0 = vm_w(b + 2u);
        float r1 = vm_w(b + 3u);
        float r = r0 + 0.5 * vm_w(b + 5u) * a * a;
        if (a <= 0.0 || r > r1) {
            o = vec4(0.0, 0.0, 0.0, -1.0);
        } else {
            float size = vm_w(b + 6u);
            float hop = size * 0.9 * abs(sin(a * 1.7 + vm_w(b + 7u))) * smoothstep(0.0, 1.0, a);
            float run = r - r0;
            float tl = min(run, 40.0 + 2.4 * sqrt(2.0 * vm_w(b + 5u) * run));
            if (k == 0) { o = vec4(vm_rock_at(b, r - tl, r0, r1) + vec3(0.0, size * 0.8, 0.0), size); }
            else if (k == 1) { o = vec4(vm_rock_at(b, r - 0.5 * tl, r0, r1) + vec3(0.0, size * 0.7, 0.0), size); }
            else if (k == 2) { o = vec4(vm_rock_at(b, r, r0, r1) + vec3(0.0, size * 0.6, 0.0), size); }
            else { o = vec4(vm_rock_at(b, r, r0, r1) + vec3(0.0, size + hop, 0.0), size); }
        }
    }
    _fs2p_location0 = o;
}
"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--words", required=True, type=Path)
    ap.add_argument("--passbench", type=Path, default=J / "build/passbench")
    a = ap.parse_args()
    raw = a.words.read_bytes()
    words = list(struct.unpack("<%dI" % (len(raw) // 4), raw))
    src = (J / "common/src/client/resources/assets/orbitallaser/shaders/post/volcano_join.fsh").read_text()
    frag = src[:src.index("\nvoid main() {")] + CHECK_MAIN
    work = Path(tempfile.mkdtemp(prefix="vmref-"))
    (work / "check.fsh").write_text(frag)
    h = ROWS
    d = work / "in"
    d.mkdir()
    (d / "00.size").write_text("%d %d\n" % (W, h))
    (d / "00.color").write_bytes(bytes(W * h * 4))
    (d / "00.depth").write_bytes(bytes(W * h * 4))
    frame = bytearray(592)
    struct.pack_into("<4f", frame, 272, W, h, 1.0 / W, 1.0 / h)
    (d / "00.frame").write_bytes(bytes(frame))
    (d / "00.words").write_bytes(raw)
    r = subprocess.run([str(a.passbench), str(d), "00", "1", str(d / "o.ppm"), "full=" + str(work / "check.fsh")],
                       env=dict(os.environ, PB_OUT32="1"), capture_output=True, text=True)
    if r.returncode != 0 or "rror" in r.stdout + r.stderr:
        sys.exit(r.stdout + r.stderr)
    px = (d / "o.ppm.f32").read_bytes()
    out = bytearray(b"VMBL" + struct.pack("<%dI" % (HI - LO), *words[LO:HI]) + struct.pack("<i", h))
    for y in range(h):
        out += struct.pack("<f", 6.0 + 0.2 * y)
        for x in range(W):
            out += struct.pack("<4f", *struct.unpack_from("<4f", px, (((h - 1 - y) * W) + x) * 16))
    dst = J / "common/src/test/resources/dev/orbital/supervolcano/vmballs-gpu.bin.gz"
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_bytes(gzip.compress(bytes(out), 9, mtime=0))
    print("wrote", dst, len(out), "bytes,", dst.stat().st_size, "gzipped")


if __name__ == "__main__":
    main()
