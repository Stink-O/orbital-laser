"""Build the world warps (the fork's render.set-warp) for Minecraft's terrain shaders.

    python tools/build_warp.py [fold|worldeater ...] --orbital-laser PATH [--converter PATH] [--out DIR] [--work DIR]

NAME is fold, worldeater, earthquake or orrery (all of them by default). PATH is a checkout of https://github.com/Stink-O/orbital-laser (the original
mod: mod/shaders/fold_warp.wgsl and worldeater_warp.wgsl). The converter is tools/wgsl2glsl, built as for build_shader.py.

The fork gives a warp's WGSL to its terrain shader (gfx/warp.rs): `world_warp` in place of the vertex shader's, `world_fragment`
(after the line `// [fragments]`) for every pixel. Minecraft's terrain shaders are GLSL the game compiles itself, so the warp is
translated ahead of time and `client/warp/WarpShaders` joins it to them when the game builds the warp's pipelines. For each warp
this writes two files into common/src/client/resources/assets/orbitallaser/shaders/warp:

  NAME_vertex.glsl    `Warped world_warp(vec3 pos, uint copy)` and what it needs (the part of the source before `// [fragments]`)
  NAME_fragment.glsl  `Painted world_fragment(Fragment f)` and what it needs (all of the source)

Steps, for each of the two:
  0. The World Eater's warp has the original's `[warp too]` part of worldeater_path.wgsl before it (as its build.rs does).
  1. Wraps the WGSL: the fork's `globals` (only `warp`, `fog`, `sky_color` and `sun`, the fields the warps read), `warp_section`, `Warped`, and for the
     fragment `Fragment`, `Painted` and a stand-in `sprite` (gfx/warp_fragment.wgsl, terrain.wgsl); a one-line entry point that
     calls the function so the converter keeps it (its stage is chosen with the converter's last argument).
  2. Converts with naga, then keeps what lies before its `main`: types, constants, globals and functions; the converter's own
     header, input/output declarations and uniform block go. `globals.warp` becomes `orbWarp` (the OrbitalWarp uniform block
     the game's terrain pipelines get, which WorldWarp fills), `globals.fog` becomes `orbFog` (WarpShaders defines it from the
     fog the shader already has), `globals.sky_color` and `globals.sun` become `orbSky` and `orbSun` (the same block), and the stand-in `sprite` goes (WarpShaders defines the real one).
  3. The Fold's only: FOLD_RINGS and fold_sheet_now, its chain of rings, its pattern's nodes and the land's motion under the camera read
     from warp_data, worked out once a frame by the port (client/warp/FoldRings), not once a vertex.
     The Earthquake's only: EQ_AO, the faces a falling tree's crown hid lifted out of its shade (a port change, not yet in the original).
     The Orrery's only: ORR_DARK, the islands' undersides lit as rock in the open (a port change, not yet in the original).
  4. The fragments' `dFdy` is turned over (`orbDdy`): WGSL's `dpdy` runs down the picture, OpenGL's `dFdy` up it (Minecraft draws
     its land with the picture's first row at the bottom, as build_shader.py's vertical flip says), so a normal worked out from the
     two derivatives pointed the other way and the Fold painted the land's top, seen from above, as its underside's rock.
Do not edit the generated files by hand: change this script and regenerate.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

NL = chr(10)
WARPS = {"fold": "fold_warp.wgsl", "worldeater": "worldeater_warp.wgsl", "earthquake": "earthquake_warp.wgsl", "orrery": "orrery_warp.wgsl"}
HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent

# What each warp does about the BACKS of faces (the game's and Sodium's pipelines cull them; the fork's warp pipelines draw every face
# from both sides, "since what the warp turns over stays drawn"). The game's meshes lay a crossed plant (short grass, flowers, crops,
# sugar cane), two leaf blocks' shared faces and water's surface as two quads in one plane facing opposite ways, and rely on the culling
# to leave one of each pair out: drawn both they sit at the same depth within a rounding or two and fight for every pixel, each with its
# texture the other way round (the grass "z-fights with itself", on the land a warp moves and on the land it leaves alone). So a warp
# either "culls" (client/warp/WarpShaders.culls: its pipelines keep the terrain's own culling, for a warp that turns no face over; its
# fragments need not look at which side they paint), or "drops" (its world_fragment looks at `Fragment.front` and leaves out the backs
# it has no use for), or "splice" (the Fold: it turns land over and keeps the backs of the land's top as the sheet's underside, and its
# own pixels leave out other backs in the sheet's seconds only, so the joined terrain shader drops the rest in the layers that draw faces
# in pairs: WarpShaders.dropsBacks). A new warp must say which: the build refuses one that does none of them, and WarpBacksTest checks the
# Java side.
BACKS = {"fold": "splice", "worldeater": "drops", "earthquake": "drops", "orrery": "culls"}

PRELUDE = """struct Globals {
    warp: array<vec4<f32>, 6>,
    fog: vec4<f32>,
    sky_color: vec4<f32>,
    sun: vec4<f32>,
    view_proj: mat4x4<f32>,
    warp_data: array<vec4<f32>, 64>,
}
@group(0) @binding(0) var<uniform> globals: Globals;
var<private> warp_section: vec3<f32>;
struct Warped {
    pos: vec3<f32>,
    tint: vec3<f32>,
}
"""

FRAGMENT_TYPES = """struct Fragment {
    home: vec3<f32>,
    at: vec3<f32>,
    uv: vec2<f32>,
    layer: u32,
    color: vec4<f32>,
    light: vec2<f32>,
    cut: f32,
    copy: u32,
    front: bool,
}
struct Painted {
    color: vec4<f32>,
    fog: f32,
}
fn sprite(uv: vec2<f32>, layer: u32) -> vec4<f32> { return vec4<f32>(uv, f32(layer), 1.0); }
"""

LIGHTMAP = """fn orb_light_curve(l: f32) -> f32 {
    let b = clamp(l / 15.0, 0.0, 1.0);
    return b / (4.0 - 3.0 * b);
}
fn sample_lightmap(sky: f32, block: f32) -> vec4<f32> {
    let s = orb_light_curve(sky);
    let k = orb_light_curve(block);
    let c = max(vec3<f32>(s), vec3<f32>(k, k * 0.9, k * 0.75));
    return vec4<f32>(0.05 + 0.95 * c, 1.0);
}
"""

# WGSL's dpdy: the change down the picture. OpenGL's dFdy is the change up it.
DDY = """float orbDdy(float v) { return -dFdy(v); }
vec2 orbDdy(vec2 v) { return -dFdy(v); }
vec3 orbDdy(vec3 v) { return -dFdy(v); }
vec4 orbDdy(vec4 v) { return -dFdy(v); }
"""

VERTEX_ENTRY = """@vertex fn orb_vs(@location(0) p: vec3<f32>, @location(1) @interpolate(flat) c: u32) -> @builtin(position) vec4<f32> {
    let w = world_warp(p, c);
    return vec4<f32>(w.pos + w.tint, 1.0);
}
"""

FRAGMENT_ENTRY = """@fragment fn orb_fs(@location(0) home: vec3<f32>, @location(1) at: vec3<f32>, @location(2) uv: vec2<f32>,
        @location(3) @interpolate(flat) layer: u32, @location(4) color: vec4<f32>, @location(5) light: vec2<f32>,
        @location(6) cut: f32, @location(7) @interpolate(flat) copy: u32, @builtin(front_facing) front: bool) -> @location(0) vec4<f32> {
    let p = world_fragment(Fragment(home, at, uv, layer, color, light, cut, copy, front));
    return vec4<f32>(p.color.rgb * p.fog, p.color.a);
}
"""


def marked(src, mark):
    """What lies between the lines starting `// [MARK]` and `// [end MARK]` (the original's passbuild::marked)."""
    out, on = [], False
    for line in src.splitlines():
        if line.startswith("// [end " + mark + "]"):
            on = False
        if on:
            out.append(line)
        if line.startswith("// [" + mark + "]"):
            on = True
    return NL.join(out) + NL


def convert(converter, work, name, stage, wgsl):
    entry = "orb_vs" if stage == "vertex" else "orb_fs"
    src = work / (name + "_" + stage + ".wgsl")
    out = work / (name + "_" + stage + ".glsl")
    src.write_text(wgsl, encoding="utf-8", newline=NL)
    r = subprocess.run([str(converter), str(src), str(out), entry, "330", stage], capture_output=True, text=True)
    print(r.stderr.strip())
    if r.returncode != 0:
        sys.exit(1)
    return out.read_text(encoding="utf-8")


def keep_functions(glsl, stage):
    """What lies before naga's `main`, less its header, its inputs and outputs, its uniform block and the stand-in sprite."""
    at = glsl.index(NL + "void main()")
    body = glsl[:at]
    lines = []
    for line in body.splitlines():
        s = line.strip()
        if s.startswith(("#version", "#extension", "precision ")):
            continue
        if re.match(r"(layout\(location\s*=\s*\d+\)\s*)?(flat\s+|smooth\s+)?(in|out)\s", s):
            continue
        lines.append(line)
    body = NL.join(lines)
    # (the uniform block, and the struct only it used)
    blocks = re.findall(r"layout\(std140\) uniform \w+ \{\s*Globals (\w+);\s*\};", body)
    body = re.sub(r"layout\(std140\) uniform \w+ \{\s*Globals \w+;\s*\};", "", body)
    body = re.sub(r"struct Globals \{.*?\};", "", body, flags=re.S)
    for inst in blocks:
        body = body.replace(inst + ".warp_data", "orbWarpData").replace(inst + ".view_proj", "orbViewProj")
        body = body.replace(inst + ".warp", "orbWarp").replace(inst + ".fog", "orbFog").replace(inst + ".sky_color", "orbSky").replace(inst + ".sun", "orbSun")
    assert "Globals" not in body and "_group_0_binding_0" not in body, "a use of the globals was left (" + stage + ")"
    if stage == "fragment":
        # (4) the derivative down the picture, as the WGSL means it
        n = len(re.findall(r"\bdFdy\(", body))
        if n:
            body = re.sub(r"\bdFdy\(", "orbDdy(", body)
            body = DDY + body
        n = len(re.findall(r"vec4 sprite\(vec2 \w+, uint \w+\) \{", body))
        assert n == 1, "the stand-in sprite is not as expected"
        body = re.sub(r"vec4 sprite\(vec2 \w+, uint \w+\) \{.*?" + NL + r"\}" + NL, "", body, flags=re.S)
    if stage == "vertex" and "warp_section" not in body:
        # (the section's corner the glue sets for the warp to read: a warp that does not read it leaves the converter's declaration out)
        body = "vec3 warp_section = vec3(0.0);" + NL + body
    body = re.sub(NL + r"{3,}", NL + NL, body).strip() + NL
    return body


# The Earthquake's falling trees, for the port (java/docs/round-2026-11-23-cleanup/looks.md): a face of another tree whose leaves grew
# into a falling tree's crown (the cell in front of it is in that tree's box) is drawn as the game lit it, with the shade of the crown
# that hid it in its corners (the game's ambient occlusion, baked into the vertex colour: a fifth of the light at a corner with a block
# on every side). eq_tree_lit lifts only its sky light, so once the crown fell away it stood there nearly black until the land at rest
# came in, ~20 s later. Here it is lifted out of that shade as the tree comes down. Not yet in the shared WGSL (Horizon draws the same
# faces the same way): each pair is replaced once.
EQ_AO = [
    ("const EQ_TREE_SKY: f32 = 13.0;",
     "const EQ_TREE_SKY: f32 = 13.0;\n"
     "// How much lighter a face that lay against a falling tree's crown comes out of that crown's shade (the game's ambient\n"
     "// occlusion: a fifth of the light at a corner with blocks on every side, about a third over the whole face).\n"
     "const EQ_TREE_AO: f32 = 3.0;"),
    ("""        if (bared > 0.0) {
            let lit = mix(vec3<f32>(1.0), eq_tree_lit(f.light, EQ_TREE_SKY), bared);
            return Painted(sprite(f.uv, f.layer) * f.color * vec4<f32>(lit, 1.0), 1.0);""",
     """        if (bared > 0.0) {
            var lit = mix(vec3<f32>(1.0), eq_tree_lit(f.light, EQ_TREE_SKY), bared);
            // (a face that lay against a falling tree's crown, the cell in front of it in that tree's box: another tree's leaves
            // grown into it. Its corners kept the shade of the crown that hid them (the game's ambient occlusion, a fifth of the
            // light where a block is on every side), which goes once it lies there as real blocks: lifted out of it as it comes down)
            if (eq_tree_falling(blk + round(out_home), eq_warp_t()) >= 0) {
                lit = lit * mix(1.0, EQ_TREE_AO, bared);
            }
            return Painted(sprite(f.uv, f.layer) * f.color * vec4<f32>(lit, 1.0), 1.0);"""),
]


# The Fold's chain of rings, worked out once a frame by the port (client/warp/FoldRings) instead of once a vertex: `cp_rings` depends only
# on the clock and on how far the player stood from the target, and with Distant Horizons' far land under the warp it was the biggest
# single piece of the warp's vertex work, tens of millions of times a frame (java/docs/round-2026-12-01-port/fold-perf.md). FoldRings
# hands it in warp_data (render.set-warp-data, which the Fold has no other use for) on every frame the warp is on (FoldWarp.frame). No
# fallback to the shader's own: kept in the shader, even behind a branch never taken, it cost a third of what this saves (the driver
# keeps room for it). Keep the layout in step with FoldRings.
FOLD_RINGS = [
    ("fn world_warp(pos: vec3<f32>, copy: u32) -> Warped {",
     "// (the port: cp_rings as worked out once a frame by the CPU and handed in warp_data, client/warp/FoldRings)\n"
     "fn cp_rings_now() -> CpR {\n"
     "    var g: CpR;\n"
     "    for (var i = 0; i < 5; i += 1) {\n"
     "        let a = globals.warp_data[i];\n"
     "        let b = globals.warp_data[5 + i];\n"
     "        g.D[i] = a.xy;\n"
     "        g.kk[i] = a.z;\n"
     "        g.sn[i] = b.x;\n"
     "        g.cs[i] = b.y;\n"
     "        g.ps[i] = b.z;\n"
     "    }\n"
     "    g.ps[5] = 0.0;\n"
     "    g.foot = globals.warp_data[10].xy;\n"
     "    return g;\n"
     "}\n"
     "fn world_warp(pos: vec3<f32>, copy: u32) -> Warped {"),
    ("        g = cp_rings(tau, t, kappa);", "        g = cp_rings_now();"),
    # (and the land's motion where the camera is, which the warp takes off all of it: FoldRings.atCamera, as the terrain is drawn)
    ("    var rip = fw_ripple(r, t) - fw_ripple(length(c.tgt.xz), t) + fw_neck(r, a, t, dropR);",
     "    var rip = fw_ripple(r, t) - globals.warp_data[41].x + fw_neck(r, a, t, dropR);"),
    ("        rip += fw_shock(r, t) - fw_shock(length(c.tgt.xz), t);", "        rip += fw_shock(r, t) - globals.warp_data[41].y;"),
]


# The Fold's pixels' only (in foldripple and foldfar: the whole warp's text is left as the original's): the wedge and cell of the crease pattern are read only nearer than FW_LEN * 1.2 (the creases' lines, the
# damage), and past the pattern's last ring's chords (532.8 blocks at most) the cell is 5 whatever the wedge, so the far land's
# pixels, most of Distant Horizons' picture, need neither worked out: the same colour (jc9-foldripple).
FOLD_FRAGMENT = [
    ("    let wedge = cp_wedge(a, Q.xz, r);\n    let cell = cp_cell(wedge, r);\n",
     "    var wedge: CpW;\n    var cell = 5;\n    if (r < 600.0) {\n        wedge = cp_wedge(a, Q.xz, r);\n        cell = cp_cell(wedge, r);\n    }\n"),
]


# The Fold's warp while the land only ripples (the warp's clock under 18.5 s: FW_FOLD - 0.5, where `cuts`, `folded` and the fragments'
# sheet begin), as `foldripple`: the same functions with every test the clock decides then written as its answer, so the card's compiler
# leaves out the rest (the chain, the roll, the sphere, the slams, the damage, the fire), which was most of the program. A program that
# size makes the card keep room for all of it on every vertex and pixel, whether or not it runs: with Distant Horizons' far land under
# the warp the program alone, its work skipped, cost ~24 ms a frame where a program without it costs 1.5. Each answer is exact for
# t < 18.5 (tau is t till FW_BEAT; fw_join, `gone` are 0 till 32 and 18.6; each test below is false or true throughout), so the
# variant draws what the whole warp draws then; the port draws with it only then (WarpRender.lean, DhWarp). (jc9-foldripple)
FOLD_RIPPLE_VERTEX = [
    ("    let freed = t > 44.0 && fw_real_land() && t >= fw_freed_at(warp_section.xz + vec2<f32>(8.0) - c.tgt.xz, c) + 0.01;",
     "    let freed = false;"),
    ("    } else if (!freed && t > FW_FLAT && t < FW_SLAM4 + 3.0 && r < 310.0) {", "    } else if (false) {"),
    ("    if (t > FW_FLAT && t < FW_ERUPT + FW_WAVE_LIFE + 1.0) {", "    if (false) {"),
    ("    let tau = fw_tau(t);", "    let tau = t;"),
    ("        if (t >= FW_REL) {\n            let lands", "        if (false) {\n            let lands"),
    ("    let join = fw_join(tau, own);", "    let join = 0.0;"),
    ("    if (tau < FW_FOLD - 0.01 || t >= FW_SLAM4) {", "    if (true) {"),
    # (and while the land is still flat (tau under FW_FOLD - 0.01: the flat branch) the creases do nothing past FW_LEN * 1.25: cp_press is
    # applied only nearer, and the pattern's cells end at its last ring's chords (532.8 blocks at most), so cell is 5 and cp_sheet is not
    # called. So the wedge, cell, kite and facet every vertex worked out there, the far land's millions of them, go unused: the same
    # place to a float's last bit or so (cp_squash and cp_groove with nothing to press give the height back through a level and back),
    # and the same tint. From the swell on the far land's cell-5 branch of cp_sheet uses the wedge, so it is kept then.
    # (jc9-foldripple, java/docs/round-2026-12-01-port/foldripple.md)
    ("    let crease = t > FW_SCORE && t < FW_SLAM4 && (tau < FW_FLAT0 || r < FW_LEN * 1.25);",
     "    let crease = t > FW_SCORE && t < FW_SLAM4 && (r < FW_LEN * 1.25 || (tau >= FW_FOLD - 0.01 && tau < FW_FLAT0));"),
]
FOLD_RIPPLE_FRAGMENT = [
    ("    let tau = fw_tau(t);", "    let tau = t;"),
    ("    if (tau > FW_FOLD && length(Q.xz - mq.xz) > FW_END_K * reach) {", "    if (false) {"),
    ("    if (t > FW_FOLD - 0.5 && t < FW_SLAM4) {", "    if (false) {"),
    ("    let gone = fw_ss(FW_FOLD - 0.4, FW_FOLD + 0.2, tau) * (1.0 - fw_ss(FW_SLAM4 - 0.1, FW_SLAM4 + 0.2, t));", "    let gone = 0.0;"),
    ("    if (FW_UNDER > 0.0 && real_n.y > 0.9 * length(real_n) && shown > 0.0 && plain.a > 0.99) {", "    if (false) {"),
    ("    if (t > FW_FLAT && t < FW_ERUPT + FW_WAVE_LIFE + 1.0) {", "    if (false) {"),
    ("    if (t > FW_BEAT && r < FW_LEN * 1.2 && fade > 0.0) {", "    if (false) {"),
    ("    if (fe > 0.0 && fe < FW_FIRE_LEN) {", "    if (false) {"),
]

# And `foldfar`: foldripple for land at least FAR (650) blocks from the target, where the drop's neck (to 9 R, R at most 15) and pull (to
# 14 R), the creases' press and sheet (to FW_LEN 1.25, 600) and the pixels' lines, fractal, crease glow (to FW_LEN 1.2) and the metal's
# film (to 1.3 R + 34) are all nothing: each is written as the nothing it is there. DhWarp draws a far land buffer with it only when the
# buffer lies wholly that far out. (jc9-foldripple)
FOLD_FAR_VERTEX = [
    ("    var rip = fw_ripple(r, t) - globals.warp_data[41].x + fw_neck(r, a, t, dropR);",
     "    var rip = fw_ripple(r, t) - globals.warp_data[41].x + 0.0;"),
    ("    if (t < FW_TOUCH + 4.3) {", "    if (false) {"),
    ("    let crease = t > FW_SCORE && t < FW_SLAM4 && (r < FW_LEN * 1.25 || (tau >= FW_FOLD - 0.01 && tau < FW_FLAT0));",
     "    let crease = false;"),
]
FOLD_FAR_FRAGMENT = [
    ("    let s2 = slope + (fw_neck(r + e, ang, t, R) - fw_neck(r0, ang, t, R)) / (r + e - r0);", "    let s2 = slope + 0.0;"),
    ("    if (film > 0.002) {", "    if (false) {"),
    ("    if (front > 0.0 && r < FW_LEN * 1.2) {", "    if (false) {"),
    ("    if (FW_FRACTAL > 0.0 && zone > 0.01 && dist < 460.0 && r < FW_LEN) {", "    if (false) {"),
    ("    if (r < FW_LEN * 1.2) {", "    if (false) {"),
]


# The Fold's warp in its later phases (jc11-foldphases), as `foldripple` is in its ripples: for each window of the strike's clock (t, the warp's
# clock, globals.warp[0].w; tau the fold's own, fw_tau) the tests the clock decides throughout it written as their answers, so the driver leaves
# out what can't run then. Each window is the port's (client/warp/FoldPhase, which draws with a phase's program only inside it); between them, and
# before and after, the whole warp. Each answer holds for every t in its window (the reason beside it); `0.0 -` / `+ 0.0` keep an expression's
# arithmetic where a term is exactly nothing. Vertices checked on the card against the whole warp's (tools/sweep/foldvert-same.sh).
# Every phase from 19.25 s: the ripple has stopped (fw_ripple 0 past FW_TEAR, 16), the drop's neck (0 from FW_TOUCH + 4.2) and pull (FW_TOUCH + 4.3)
# are over, and cp_lift's rise (before 19) is done.
FOLD_LATE_VERTEX = [
    ("    var rip = fw_ripple(r, t) - globals.warp_data[41].x + fw_neck(r, a, t, dropR);",
     "    var rip = 0.0 - globals.warp_data[41].x + 0.0;"),
    ("    if (t < FW_TOUCH + 4.3) {", "    if (false) {"),
    ("    if (t < 19.0) {\n        big *=", "    if (false) {\n        big *="),
]
FOLD_LATE_FRAGMENT = [
    # (the water's look: t < FW_TEAR)
    ("    if (t > FW_TOUCH + FW_MEET - 0.3 && t < FW_TEAR) {", "    if (false) {"),
]
FREED_OFF = ("    let freed = t > 44.0 && fw_real_land() && t >= fw_freed_at(warp_section.xz + vec2<f32>(8.0) - c.tgt.xz, c) + 0.01;",
             "    let freed = false;")
SAG_OFF = ("    } else if (!freed && t > FW_FLAT && t < FW_SLAM4 + 3.0 && r < 310.0) {", "    } else if (false) {")
SHOCK_OFF = ("    if (t > FW_FLAT && t < FW_ERUPT + FW_WAVE_LIFE + 1.0) {\n        rip +=", "    if (false) {\n        rip +=")
TAU_IS_T = ("    let tau = fw_tau(t);", "    let tau = t;")
FLAT_OFF = ("    if (tau < FW_FOLD - 0.01 || t >= FW_SLAM4) {", "    if (false) {")
BACK_ON = ("        if (t >= FW_REL) {\n            let lands", "        if (true) {\n            let lands")
BACK_OFF = ("        if (t >= FW_REL) {\n            let lands", "        if (false) {\n            let lands")
UNEVEN_OFF = ("fw_bend(tau + fw_uneven(a, t), t,", "fw_bend(tau + 0.0, t,")
CREASE = "    let crease = t > FW_SCORE && t < FW_SLAM4 && (tau < FW_FLAT0 || r < FW_LEN * 1.25);"
PRESS = "    if (crease && r < FW_LEN * 1.25 && (tau < FW_FLAT0 || cell < 5)) {"
LYING = "    let lying = tau >= FW_FLAT0;"
JOIN = "    let join = fw_join(tau, own);"
F_TAU_IS_T = ("    let tau = fw_tau(t);", "    let tau = t;")
F_SHEET_ON = ("    if (t > FW_FOLD - 0.5 && t < FW_SLAM4) {", "    if (true) {")
F_OPENED = ("    let opened = t > FW_SEAL - 0.5 && r < FW_LAND_R;", "    let opened = r < FW_LAND_R;")
F_GONE_ALL = ("    let gone = fw_ss(FW_FOLD - 0.4, FW_FOLD + 0.2, tau) * (1.0 - fw_ss(FW_SLAM4 - 0.1, FW_SLAM4 + 0.2, t));", "    let gone = 1.0;")
F_BANGS_OFF = ("    if (t > FW_FLAT && t < FW_ERUPT + FW_WAVE_LIFE + 1.0) {\n        let e = 4.0;", "    if (false) {\n        let e = 4.0;")
F_DAMAGE_OFF = ("    if (t > FW_BEAT && r < FW_LEN * 1.2 && fade > 0.0) {", "    if (false) {")
F_FIRE_OFF = ("    if (fe > 0.0 && fe < FW_FIRE_LEN) {", "    if (false) {")
# name: (from, to: the window of t, the port's FoldPhase in step), vertex, fragment
FOLD_PHASES = {
    # The swell and the closing (t 19 to 34.5): tau is t (t < FW_BEAT); the flat branch is over (tau >= FW_FOLD - 0.01), the chain runs and the
    # sheet doesn't lie yet (tau < FW_FLAT0), so `crease` (t > FW_SCORE, t < FW_SLAM4, tau < FW_FLAT0) and its press's test (r < FW_LEN 1.25 then)
    # are decided; nothing of the run back (t < FW_REL), the slams (t < FW_FLAT: the freed land, the sag, the shocks), the tube's give (fw_uneven 0
    # before 42.15). In the pixels: the sheet's test on (FW_FOLD - 0.5 < t < FW_SLAM4), nothing opened yet (t <= FW_SEAL - 0.5), no bangs' light,
    # damage (t <= FW_BEAT) or fire.
    "foldswell": ((19.0, 34.5), [
        FREED_OFF, SAG_OFF, SHOCK_OFF, TAU_IS_T,
        (CREASE, "    let crease = true;"),
        (PRESS, "    if (r < FW_LEN * 1.25) {"),
        BACK_OFF, FLAT_OFF,
        (LYING, "    let lying = false;"),
        UNEVEN_OFF,
    ], [
        F_TAU_IS_T, F_SHEET_ON,
        ("    let opened = t > FW_SEAL - 0.5 && r < FW_LAND_R;", "    let opened = false;"),
        F_BANGS_OFF, F_DAMAGE_OFF, F_FIRE_OFF,
    ]),
    # Shut (t 34.55 to 40.5): tau is t, or FW_BEAT from FW_BEAT (fw_tau's first two pieces: min(t, FW_BEAT)); the sheet lies on the sphere (tau
    # >= FW_FLAT0), so no chain (cp_rings, cp_sheet) at all; `crease` is r < FW_LEN 1.25 and its press only the grooves (the select's second, tau >=
    # FW_FLAT0); the land under the player has all gone to the sheet (fw_join 1 from tau 33.8 at most); not yet running back (t < FW_REL). In the
    # pixels: opened (t > FW_SEAL - 0.5), the game's fog none (1 - fw_ss(30, 33, tau) is 0); the damage (from FW_BEAT) left as it is.
    "foldshut": ((34.55, 40.5), [
        FREED_OFF, SAG_OFF, SHOCK_OFF,
        ("    let tau = fw_tau(t);", "    let tau = min(t, FW_BEAT);"),
        (CREASE, "    let crease = r < FW_LEN * 1.25;"),
        (PRESS, "    if (crease && cell < 5) {"),
        ("        let pp = select(cp_press(r, w, t, select(1000.0, tr.e, cell < 5)), vec2<f32>(1.0, 1.0 - 0.9 * (1.0 - fw_ss(1.0, 9.0, tr.e))), tau >= FW_FLAT0);",
         "        let pp = vec2<f32>(1.0, 1.0 - 0.9 * (1.0 - fw_ss(1.0, 9.0, tr.e)));"),
        BACK_OFF,
        (JOIN, "    let join = 1.0;"),
        FLAT_OFF,
        (LYING, "    let lying = true;"),
        UNEVEN_OFF,
    ], [
        ("    let tau = fw_tau(t);", "    let tau = min(t, FW_BEAT);"),
        F_SHEET_ON, F_OPENED, F_GONE_ALL, F_BANGS_OFF, F_FIRE_OFF,
        ("    return Painted(vec4<f32>(col, alpha), fog * (1.0 - fw_ss(30.0, 33.0, tau)));", "    return Painted(vec4<f32>(col, alpha), 0.0);"),
    ]),
    # The run back (t 40.5 to 44): t >= FW_REL; tau from FW_BEAT back to FW_BACK (20), never under FW_FOLD; not yet a slam (t <= 44: nothing freed,
    # no sag, no shocks); the damage on (t > FW_BEAT), no fire.
    "foldback": ((40.5, 44.0), [
        FREED_OFF, SAG_OFF, SHOCK_OFF, BACK_ON, FLAT_OFF,
    ], [
        F_SHEET_ON, F_OPENED, F_GONE_ALL, F_BANGS_OFF, F_FIRE_OFF,
    ]),
    # The slams (t 44 to 48.7): tau is a little over FW_BACK's 20 (fw_tau's last piece), so the chain runs (not flat, not lying), `crease` is true
    # and its press's test r < FW_LEN 1.25; fw_join 0 (tau under 32); the tube's give over (fw_uneven 0 from 43.45). In the pixels the sheet's test
    # on, opened, no fire (t <= FW_ERUPT).
    "foldslam": ((44.0, 48.7), [
        (CREASE, "    let crease = true;"),
        (PRESS, "    if (r < FW_LEN * 1.25) {"),
        BACK_ON,
        (JOIN, "    let join = 0.0;"),
        FLAT_OFF,
        (LYING, "    let lying = false;"),
        UNEVEN_OFF,
    ], [
        F_SHEET_ON, F_OPENED, F_FIRE_OFF,
    ]),
    # After the last slam (t FW_SLAM4 to FW_END): the flat branch again (t >= FW_SLAM4) with no creases (t >= FW_SLAM4), so none of the chain, the
    # roll or the sphere; fw_join 0. In the pixels the sheet's test off (t >= FW_SLAM4).
    # (Fold round 2, `after`: and two tests that leave out work whose answer is nothing there, the same land and pixels: the crater's hold
    # `fw_sunk` (a wedge and a cell worked out for every vertex of the land till 55.3 s) is 0 past the pattern's ring 3, whose farthest node
    # is 297.9 blocks out (u = r cp_ix(w, 3) is 1 or more past it); the eruption's fire changes nothing from 560 out (its `left` is 0 there),
    # yet its three value noises ran for every pixel from 49.9 to 54.3 s)
    "foldafter": ((48.7, 56.7), [
        (CREASE, "    let crease = false;"),
        (JOIN, "    let join = 0.0;"),
        ("    if (tau < FW_FOLD - 0.01 || t >= FW_SLAM4) {", "    if (true) {"),
        ("    if (freed && t < FW_SLAM4 + FW_SUNK) {", "    if (freed && t < FW_SLAM4 + FW_SUNK && r < 320.0) {"),
    ], [
        ("    if (t > FW_FOLD - 0.5 && t < FW_SLAM4) {", "    if (false) {"),
        ("    if (fe > 0.0 && fe < FW_FIRE_LEN) {", "    if (fe > 0.0 && fe < FW_FIRE_LEN && r < 560.0) {"),
    ]),
}


TABLE = re.compile(r"^((?:float|int|uint|vec[234]|ivec[234]|uvec[234]) \w+\[\d+\] = )", re.M)


# The Orrery's islands' sides (a port change, not yet in the original: Horizon draws them the same way). A wall the cracks opened has some of
# the sky's light in it before the island lifts, less and less going down, and the rock under it none. The original lifts them out of that
# by a light curve without the game's floor (a block in the dark is still a twentieth lit) and by seven times at most: what had a little
# light came up half again as bright as the open wall over it and what had none stayed far under it, a pale band round each island's
# middle with nearly black rock below. Here the game's own curve, floor and all: every side comes up to about the open wall's.
#
# And the land the warp leaves where it is (the warp off, or past the disc) is drawn as the game draws it: the original dropped every face
# there with no sky and no block light (`dark`), which in Horizon are faces it never lights, but in the game they are real ground the eye
# can see: the floor of a river or lake deep enough that no light reaches it. While the Orrery's warp was on, the floors of the water all
# round it went (the owner, 0.6.0, 2026-12-14: the water see-through to the sky, mottled where the floor was deep).
ORR_DARK = [
    ("        lift = mix(1.0, min(orr_lm(12.0) / orr_lm(sky), 7.0), 0.85 * step(sky, 12.0));",
     "        let su = clamp(sky / 15.0, 0.0, 1.0);\n"
     "        lift = max(1.0, 0.36 / (0.05 + 0.95 * su / (4.0 - 3.0 * su)));"),
    ("    let dark = f.light.x < 0.5 && f.light.y < 0.5;\n",
     "    // (the land the warp leaves is the game's own, unlit faces and all: a deep river's floor has no light, and is still seen)\n"
     "    let dark = false;\n"),
]

def fold_sheet_now(vertex_part):
    """The Fold's `cp_sheet` with the chain (its `lifts`, the land swelling, rolling up and standing again) as `cp_sheet_now`: the same
    function, its nodes read from warp_data (FoldRings works the 60 of them out once a frame: each sums the rings out along its crease
    and stands off the sheet by cp_lift) instead of summed and lifted again for every vertex. Made from the original's own text, so
    the rest of the function stays as it is; the flat call (`false`) keeps cp_sheet."""
    at = vertex_part.index("fn cp_sheet(")
    end = vertex_part.index(NL + "}" + NL, at) + 3
    fn = vertex_part[at:end]
    i0 = fn.index("    // ---- the nodes it needs:")
    i1 = fn.index("    let B2 = ob + vec2<f32>(sn1, cs1) * zb;")
    i2 = fn.index(NL, fn.index("    let C2 = oc + vec2<f32>(sn1, cs1) * zc;")) + 1
    assert i0 < i1 < i2
    nodes = (
        "    // ---- the nodes it needs, as the port works them out once a frame (FoldRings): out along crease k and crease k1, up from the foot, lifted ----" + NL
        + "    var sn0 = 0.0;" + NL
        + "    var cs0 = 1.0;" + NL
        + "    let sn1 = g.sn[m];" + NL
        + "    let cs1 = g.cs[m];" + NL
        + "    let ik = w.k * 5;" + NL
        + "    if (i > 0) {" + NL
        + "        sn0 = g.sn[in_];" + NL
        + "        cs0 = g.cs[in_];" + NL
        + "    }" + NL
        + "    let B2 = cp_node_now(w.k, m);" + NL
        + "    let C2 = cp_node_now(w.k1, m);" + NL)
    fn = fn[:i0] + nodes + fn[i2:]
    for old, new in [
            ("            let fall0 = select(1.0, g.ps[i], t >= FW_REL && lifts);" + NL, ""),
            ("            let A2 = oa + vec2<f32>(sn0, cs0) * (oa.x * cp_lift(w.k, in_, t, pin) * amount * fall0);",
             "            let A2 = cp_node_now(w.k, in_);"),
            ("            let D2 = od + vec2<f32>(sn0, cs0) * (od.x * cp_lift(w.k1, in_, t, pin) * amount * fall0);",
             "            let D2 = cp_node_now(w.k1, in_);"),
            ("fn cp_sheet(", "fn cp_sheet_now(")]:
        assert fn.count(old) == 1, "fold: cp_sheet's text not found once: " + old[:60]
        fn = fn.replace(old, new, 1)
    for gone in ("oa", "ob", "oc", "od", "zb", "zc", "fall0", "ik1"):
        assert not re.search(r"\b" + gone + r"\b", fn), "fold: cp_sheet_now still uses " + gone
    node = ("// (the port: node (k, n) of the pattern as the sheet has it this frame, from warp_data: FoldRings)" + NL
            + "fn cp_node_now(k: i32, n: i32) -> vec2<f32> {" + NL
            + "    let q = k * 5 + n;" + NL
            + "    let v = globals.warp_data[11 + q / 2];" + NL
            + "    return select(v.xy, v.zw, (q & 1) == 1);" + NL
            + "}" + NL)
    vertex_part = vertex_part[:end] + node + fn + vertex_part[end:]
    call = "        s = cp_sheet(w, cell, kt, tr, r, h, tau, t, span.y, pin, g, true);"
    assert vertex_part.count(call) == 1, "fold: the chain's cp_sheet call not found once"
    return vertex_part.replace(call, call.replace("cp_sheet(", "cp_sheet_now("), 1)


def const_tables(glsl):
    """The warp's lookup tables as constants: written as plain globals, NVIDIA's compiler finds nowhere to keep a big one a
    vertex shader indexes at run time ("cannot locate suitable resource ... Possibly large array"), and the Fold's warp did
    not compile on Sodium's terrain; constant, they go in constant memory."""
    return TABLE.sub(r"const \1", glsl)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("names", nargs="*", help="fold, worldeater, earthquake, orrery (default: all)")
    ap.add_argument("--orbital-laser", required=True, type=Path, help="a checkout of github.com/Stink-O/orbital-laser")
    ap.add_argument("--converter", type=Path, default=None, help="the built tools/wgsl2glsl")
    ap.add_argument("--out", type=Path, default=PROJECT / "common/src/client/resources/assets/orbitallaser/shaders/warp")
    ap.add_argument("--work", type=Path, default=HERE / "work", help="scratch folder (git-ignored)")
    a = ap.parse_args()
    converter = a.converter
    if converter is None:
        for kind in ("release", "debug"):
            p = HERE / "wgsl2glsl" / "target" / kind / "wgsl2glsl"
            if p.exists():
                converter = p
                break
    if converter is None or not converter.exists():
        sys.exit("The converter is not built: run `cargo build --release` in tools/wgsl2glsl, or pass --converter PATH.")
    a.work.mkdir(parents=True, exist_ok=True)
    a.out.mkdir(parents=True, exist_ok=True)
    for name in a.names or sorted(WARPS):
        assert name in WARPS, "unknown warp " + name
        source = (a.orbital_laser / "mod/shaders" / WARPS[name]).read_text(encoding="utf-8")
        if name == "worldeater":
            # (what of the path the warp has too, as the original's build.rs puts it before the warp: its constants and the wormsign's functions;
            # the constants are the file's own `[generated constants]` block, which the original's tests keep in step with we_path.rs)
            source = marked((a.orbital_laser / "mod/shaders/worldeater_path.wgsl").read_text(encoding="utf-8"), "warp too") + source
        if name == "earthquake":
            # (its plates first, as build.rs joins them: earthquake_plates.wgsl + earthquake_warp.wgsl; and the fork's `sample_lightmap`,
            # which only its fragments call (the falling trees' light: a ratio of two of its values), as Minecraft's own light curve:
            # the terrain's fragment shader has no light map to sample)
            source = (a.orbital_laser / "mod/shaders/earthquake_plates.wgsl").read_text(encoding="utf-8") + source
            source = source.replace("// [fragments]", "// [fragments]" + NL + LIGHTMAP, 1)
            for old, new in EQ_AO:
                assert source.count(old) == 1, "earthquake: EQ_AO's text not found once: " + old[:60]
                source = source.replace(old, new, 1)
        if name == "orrery":
            for old, new in ORR_DARK:
                assert source.count(old) == 1, "orrery: ORR_DARK's text not found once: " + old[:60]
                source = source.replace(old, new, 1)
        assert "// [fragments]" in source, name + ": no `// [fragments]` mark"
        vertex_part = source.split("// [fragments]")[0]
        if name == "fold":
            # (the vertex warp's only: the fragments never call world_warp)
            for old, new in FOLD_RINGS:
                assert vertex_part.count(old) == 1, "fold: FOLD_RINGS's text not found once: " + old[:60]
                vertex_part = vertex_part.replace(old, new, 1)
            vertex_part = fold_sheet_now(vertex_part)
        v = convert(converter, a.work, name, "vertex", PRELUDE + vertex_part + VERTEX_ENTRY)
        f = convert(converter, a.work, name, "fragment", PRELUDE + source + FRAGMENT_TYPES + FRAGMENT_ENTRY)
        assert name in BACKS, name + ": say in BACKS whether its pipelines cull or its fragments drop the backs of faces (see the note there)"
        looks = re.search(r"\.front\b", keep_functions(f, "fragment")) is not None
        assert looks == (BACKS[name] != "culls"), (name + ": BACKS says it " + BACKS[name] + ", but its world_fragment " + ("does" if looks else "does not")
                                                   + " look at Fragment.front: a warp that drops backs must say so in its pixels, and one that culls needs not")
        header = "// Generated by tools/build_warp.py from mod/shaders/" + WARPS[name] + " (the original's). Do not edit." + NL
        (a.out / (name + "_vertex.glsl")).write_text(header + const_tables(keep_functions(v, "vertex")), encoding="utf-8", newline=NL)
        (a.out / (name + "_fragment.glsl")).write_text(header + const_tables(keep_functions(f, "fragment")), encoding="utf-8", newline=NL)
        print("wrote " + name + "_vertex.glsl and " + name + "_fragment.glsl")
        if name == "fold":
            rv = vertex_part
            for old, new in FOLD_RIPPLE_VERTEX:
                assert rv.count(old) == 1, "fold: FOLD_RIPPLE_VERTEX's text not found once: " + old[:60]
                rv = rv.replace(old, new, 1)
            head, frag = source.split("// [fragments]", 1)
            for old, new in FOLD_FRAGMENT + FOLD_RIPPLE_FRAGMENT:
                assert frag.count(old) == 1, "fold: FOLD_RIPPLE_FRAGMENT's text not found once: " + old[:60]
                frag = frag.replace(old, new, 1)
            v = convert(converter, a.work, "foldripple", "vertex", PRELUDE + rv + VERTEX_ENTRY)
            f = convert(converter, a.work, "foldripple", "fragment", PRELUDE + head + "// [fragments]" + frag + FRAGMENT_TYPES + FRAGMENT_ENTRY)
            header = ("// Generated by tools/build_warp.py from mod/shaders/" + WARPS[name] + " (the original's): the Fold's warp while the land"
                      " only ripples (FOLD_RIPPLE_*). Do not edit." + NL)
            (a.out / "foldripple_vertex.glsl").write_text(header + const_tables(keep_functions(v, "vertex")), encoding="utf-8", newline=NL)
            (a.out / "foldripple_fragment.glsl").write_text(header + const_tables(keep_functions(f, "fragment")), encoding="utf-8", newline=NL)
            print("wrote foldripple_vertex.glsl and foldripple_fragment.glsl")
            for old, new in FOLD_FAR_VERTEX:
                assert rv.count(old) == 1, "fold: FOLD_FAR_VERTEX's text not found once: " + old[:60]
                rv = rv.replace(old, new, 1)
            for old, new in FOLD_FAR_FRAGMENT:
                assert frag.count(old) == 1, "fold: FOLD_FAR_FRAGMENT's text not found once: " + old[:60]
                frag = frag.replace(old, new, 1)
            v = convert(converter, a.work, "foldfar", "vertex", PRELUDE + rv + VERTEX_ENTRY)
            f = convert(converter, a.work, "foldfar", "fragment", PRELUDE + head + "// [fragments]" + frag + FRAGMENT_TYPES + FRAGMENT_ENTRY)
            header = ("// Generated by tools/build_warp.py from mod/shaders/" + WARPS[name] + " (the original's): the Fold's warp while the land"
                      " only ripples, for land at least 650 blocks from the target (FOLD_RIPPLE_*, FOLD_FAR_*). Do not edit." + NL)
            (a.out / "foldfar_vertex.glsl").write_text(header + const_tables(keep_functions(v, "vertex")), encoding="utf-8", newline=NL)
            (a.out / "foldfar_fragment.glsl").write_text(header + const_tables(keep_functions(f, "fragment")), encoding="utf-8", newline=NL)
            print("wrote foldfar_vertex.glsl and foldfar_fragment.glsl")
            frag0 = source.split("// [fragments]", 1)[1]
            for old, new in FOLD_FRAGMENT:
                frag0 = frag0.replace(old, new, 1)
            for phase, ((t0, t1), vrep, frep) in FOLD_PHASES.items():
                pv = vertex_part
                for old, new in FOLD_LATE_VERTEX + vrep:
                    assert pv.count(old) == 1, "fold: " + phase + "'s vertex text not found once: " + old[:60]
                    pv = pv.replace(old, new, 1)
                pf = frag0
                for old, new in FOLD_LATE_FRAGMENT + frep:
                    assert pf.count(old) == 1, "fold: " + phase + "'s fragment text not found once: " + old[:60]
                    pf = pf.replace(old, new, 1)
                v = convert(converter, a.work, phase, "vertex", PRELUDE + pv + VERTEX_ENTRY)
                f = convert(converter, a.work, phase, "fragment", PRELUDE + head + "// [fragments]" + pf + FRAGMENT_TYPES + FRAGMENT_ENTRY)
                header = ("// Generated by tools/build_warp.py from mod/shaders/" + WARPS[name] + " (the original's): the Fold's warp for its clock"
                          " %g to %g s only (FOLD_PHASES[\"%s\"]). Do not edit.%s" % (t0, t1, phase, NL))
                (a.out / (phase + "_vertex.glsl")).write_text(header + const_tables(keep_functions(v, "vertex")), encoding="utf-8", newline=NL)
                (a.out / (phase + "_fragment.glsl")).write_text(header + const_tables(keep_functions(f, "fragment")), encoding="utf-8", newline=NL)
                print("wrote " + phase + "_vertex.glsl and " + phase + "_fragment.glsl")


if __name__ == "__main__":
    main()
