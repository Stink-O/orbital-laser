"""Builds the port's screen passes (shaders/post/*.fsh) from the original mod's WGSL, as Horizon's own build joins them, and
translates each to the GLSL Minecraft's post pipeline takes.

    python3 tools/build_shader.py NAME... --orbital-laser PATH [--converter BIN] [--glsl-version 330] [--out DIR] [--work DIR]

NAME is one or more of the passes in passes.txt (PASSES below: a laser's pass; `strike` is the one the Plasma, the Godly and the Mothership
share), or `all`. PATH is a checkout of the original mod (https://github.com/Stink-O/orbital-laser) at the version the port
follows: its mod/shaders/*.wgsl and tools/wgslcheck/prelude.wgsl are read, nothing is written there (the Unloading's files are
on its own branch until a release has them). BIN is tools/wgsl2glsl, built with `cargo build --release` in that folder and
found there by default. Each program's WGSL as it was converted, and naga's GLSL, are kept in --work (default tools/work).

What is done, in order (the numbers are the ones the comments below and the rounds' reports use):
  1. The source, as mod/build.rs (src/passbuild.rs) joins it: the prelude, strike.wgsl up to its fs_main less the other lasers'
     regions (`[lasers pass only]`), then the laser's own file or files. `strike`, `blackhole` and `meteor` are strike.wgsl whole.
     A laser in HALF is built twice: without its `[half stage]` (QUALITY FULL: NAME.fsh from fs_main) and with it (QUALITY
     FAST: NAME_half.fsh from fs_half, NAME_join.fsh from fs_join).
  2. A pixel's viewing direction taken from a far point: the passes take it as the direction to the point at depth 0.5, a tenth
     of a block off in Horizon's projection; the port's projection carries the walking bob, which swings a point that near, so
     the point is taken at RAY_DEPTH instead, far out along the same ray.
  3. Changes for OpenGL and the port, each pass's own (each checks the text it changes is what it was written against):
  3a. [atlas] The passes that draw blocks (the Hurricane's and the Tsunami's debris, the Sky Breaks' island, the Convergence's islands,
      the World Eater's body and what it throws) sample the fork's block sprite arrays (bindings 8 and 9, a texture a layer). The port
      hands them Minecraft's own block atlas (binding 8, with the terrain's nearest-and-mipmaps sampling) and a table of each sprite's
      rectangle in it (binding 10, client/BlockAtlas): every sample reads its sprite's rectangle and samples the atlas inside it
      (bs_sample), and the mip count comes from the table. BlockAtlas fills the words that name sprites on the client, from the game's
      baked models. The average colour stays the far fallback, as in the original. (ORBITAL_NO_ATLAS=1: steps 3b, 3c, 3e and 3g's
      first half instead, the way they were built before: average colours only.)
  3b. Without the atlas, the Tsunami's `ts_face` returns each block's average colour and the two bindings go.
  3c. The Hurricane: without the atlas `hu_face` and `hu_see` leave the sprite arrays out (average colours, every face solid); and
      its cells' ids, packed into two half-floats, are packed as two 16-bit integers (they are whole numbers: `hu_pk`, `hu_unpk`).
  3e. Without the atlas the Sky Breaks' `lf_face` returns each face's average colour (a plant its tuft of it).
  3f. Sky Breaks only: `gl` renamed (GLSL reserves `gl_` names), an integer select made on floats (an integer `mix` needs an extension).
  4. The table: Horizon hands mod_data as a storage buffer, the port as a 32-bit integer texture 4096 words wide with the words'
     count in the first texel of one last row (client/LiveStrike.upload): each `mod_data[i]` reads md_at(i), arrayLength md_len().
  4a. The Payload's and the Six Stars' smoke column keeps its billows' places as plain floats (GLSL 3.30 has no half-float packing).
  4b. For a pass that reads its table, the table's length (which every read of it checks: two texture reads a word) is read once, at
      the start of the stage, into a private variable: the same answer, half the texture reads, and far less for the driver's
      compiler, which inlines every read (the World Eater's ~4,500 of them). See java/docs/round-2026-11-22/perf-client.md.
  4c. Sky Breaks only: the hand's grids as tables (one hb_grid call), and its occlusion taps and shadow steps folded into its
      march's loop (SB_FOLD), so the pass holds its distance function once: lighter and faster on OpenGL, kept out of the shared
      WGSL (slower on Horizon's Vulkan build).
  4d. A smoke pass's stage made a constant in each of its entry points (specialise_stage): each stage's code is then only the code
      it runs, as far as the driver's compiler is concerned.
  4f. [split] A half-size stage that branches on something the same over the whole picture (the World Eater's caught view) is built
      as two programs: NAME_half.fsh without that branch (drawn everywhere), and NAME_halfin.fsh with only it (drawn over the first
      where it holds, discarding elsewhere); StrikeShader draws them in that order into the same pictures, so every pixel ends with
      what the whole stage wrote. NVIDIA's
      OpenGL compiler goes through its assembly (NV_gpu_program5), which holds at most ~64K instructions: a stage bigger than that
      inlined has its commonest small pieces (the table read, smoothstep, the hash) made subroutines, and runs ~3x slower than the
      same code on Vulkan; each half of a split one fits whole (ShaderWarmup asks for it inlined: INLINE_ALL).
      java/docs/round-2026-12-01-port/passes.md.
  3j. [downfall gl] The Downfall only: its main function from the wreck's traces to the lens rearranged (downfall_gl) so df_trace is
      called from one place (a loop of jobs: the shutter's looks, the sections torn off it, what is left of it round the lens) and
      df_shade from one place (a loop of its two shadings, the colour laid down after them in the original's order): with three
      traces and two shadings inlined the pass is too big for NVIDIA's OpenGL assembly and is outlined into subroutines (~3x slower);
      so arranged it fits whole (ShaderWarmup's INLINE_ALL). java/docs/round-2026-12-01-port/passes3.md.
  3l. [sb bound] The Sky Breaks only: each falling fragment of its shattered middle tested against its ball (its reach, which the client
      writes into an unused part of the table: dev.orbital.skybreak.SbFragBounds) before its prism; the same picture, ~half the join's
      time while they fall. java/docs/round-2026-12-01-port/lite.md.
  3k. [eq plates] The Earthquake only (all three stages): its waterfalls (eq_falls) read each plate's motion from the table (eq_fall_now,
      word 9216 on, eight a plate), where the client writes it each frame (dev.orbital.earthquake.EqFallPlates, from the same words and
      the same arithmetic), instead of working it out at every pixel and caching eight plates a pixel (eq_fall_plate; pid, pls, two). In
      the game's own GLSL (shaderc, then SPIRV-Cross) that cache made the falls ~2.5x slower than naga's, and 39 falls in a real world
      took the join from ~1 ms to ~8.7. eq_falls and eq_fall_plate must hash to what the step was written against.
      java/docs/round-2026-12-01-port/eqplates.md.
  3m. [cl pieces] The Colossi only (all three stages): its burst's rubble (cl_debris) reads each piece's flight (cl_pc, cl_pc_r) and
      cl_bsmoke and cl_flash each giant's hammer and arms (cl_bsrc) from the table (word 258048 on: 32 words a giant, then 32 a piece),
      where the client writes them each frame (dev.orbital.colossi.ClPieces, from the same words and the same arithmetic), instead of
      working them out at every pixel; and a giant's pieces are skipped where the ray misses the ball they, their dust trails and
      puffs lie in (ClPieces writes it beside the giant's words). The functions copied and rewritten must hash to what the step was
      written against. java/docs/round-2026-12-01-port/colossi-perf.md.
  3n. [or puffs] The Orrery only (every program that holds the great blow's mass): its 14 puffs (`op_pf`, an array of structs the
      mass's loop reads at a dynamic index) kept as 14 sets of module variables, each written by its own case of a switch and read
      by `op_mass` written out once a puff: NVIDIA's OpenGL compiler kept the array in local memory (42 of the half stage's 145
      vec4s), and the half stage ran 25-40% slower for it in the crash, before the blow's first frame, and 2-3x slower in the blow.
      The same arithmetic in the same order; step 5e takes `op_big`'s own small arrays (turn, pa, ph, pr, pw, ba, bw) out of local
      memory too. java/docs/orrery-port/F1-pass-cost.md.
  3o. [or lists] The Orrery only (every program): the pass walks the 18 islands' landings in five loops (the clouds each makes, the
      ground's dust, what is thrown, the flash, and the grinding places' sparks), reading each one's time from the table (a texture
      read a word) at every pixel to find that most are not on. The client writes, once a frame past the pass's words (OrActive:
      word 13,824 on), a bit an island to skip in each loop, as supersets of what the pass tests, and each loop reads its word
      first; the tests it makes of each one stay, so the picture is the same whatever the words (zeros skip nothing). The join in
      the blow 20-35% quicker. java/docs/orrery-port/F1-pass-cost.md.
  3i. The Unloading only: its `gl` renamed; in step 5 its dFdy turned over (WGSL's dpdy runs down the picture, OpenGL's up it), since
      it tells a block's top from its sides by the derivatives' normal. Its pass is assembled as the original's build.rs does: its own
      file up to `[ul stages]`, unloading_void.wgsl, unloading_fall.wgsl, then its stages. No half-size stage.
  3p. [ul far] The Unloading only (blocky-far, 2026-12-13): past the game's render distance, where the land is the far land's (cells of
      4 to 32 blocks stepping by whole blocks), its missing texture is drawn on the ground's two axes alone, in cells as wide as the far land's own
      (UL_FAR_CHECK): each top one square of one grid, not a different grid on each top and each riser (jagged streaks seen low), and its horizon glow at the
      scan's end softer (UL_GLOW: a white bar in the port's saturated sky). The render distance reaches the pass in `camera_rest.w`
      (StrikeFrame), 0 where not given (the pass then draws as it did). java/docs/round-2026-12-13-blocky-far/NOTES.md.
  4e. The Earthquake only: its dust fogged over the game's own render-distance fog band (EQ_DUST_FOG: Horizon tells the pass its far
      terrain's distance, a vanilla game only the render distance; a port change, java/docs/round-2026-11-23-cleanup/looks.md).
  5. naga's GLSL (tools/wgsl2glsl) made Minecraft's (minecraft_format): 5a. GLSL 330 with its inputs at explicit locations, as the
     game's own shaders are, and the depth a plain texture; 5b. the picture's rows the right way up: Minecraft's textures start at
     the bottom row and the passes count from the top, so every read of the colour and the depth turns v over (orbTopDown), and
     the stage's position is the uv times the target's size. Then, for some passes:
  5c. [tables] In the passes of TABLES, every constant table indexed as the pass runs (a WGSL `const` array, and a function's own array
      filled with constants and only read) made a function with a switch (tools/glsl_tables.py): NVIDIA's OpenGL compiler keeps such an
      array in local memory, copying the whole of it there at every pixel's start and loading each read from there (the Sky Breaks'
      hand: 131 values a pixel); the same values come back. java/docs/round-2026-12-01-port/passes.md.
  5d. [loops] In the passes of LOOPS, naga's loops (a `while(true)` with a first-time flag guarding its step) written as GLSL `for`
      loops with that step (tools/glsl_loops.py): the same statements in the same order, 8-11% faster on NVIDIA's OpenGL for the
      Colossi's half-size stage and the Crystal Bloom. java/docs/round-2026-12-01-port/passes2.md.
  5e. [regs] In the passes of REGS, the named function arrays (written and read as the pass runs) held as a variable an element, each
      access by index a `switch` over them (tools/glsl_regs.py): NVIDIA's OpenGL compiler keeps a function's array indexed as the pass
      runs in local memory, a load or store an access. The same values are read and written.
The output is written to common/src/client/resources/assets/orbitallaser/shaders/post/NAME.fsh. Those files are generated: do not edit them."""
import argparse, re, subprocess, sys  # (the standard library only, besides the three GLSL rewriters beside this file)
from pathlib import Path  # (every path below is one)
import glsl_loops
import glsl_regs
import glsl_tables
NL = "\n"
HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent
# (2) where on a pixel's ray its direction is taken: a reversed depth, so a small one is far out. The passes were made and judged
# with this one: half of it moves a few hundred pixels a picture by up to a few levels (the Mothership's hull edges by more), so it
# stays as it is.
RAY_DEPTH = "2.0e-5"
# ([sky rays]) Three passes take a pixel's direction from the point under it, and for a pixel of the sky, which has none, from the point at
# depth 0.5: a tenth of a block off, which the walking bob swings, so all they drew over the sky (the Orrery's sun, its painted sky, its
# beam above the skyline) swayed with the hand while walking (the owner, 2026-12-11; the Unloading had the same: 3i). The direction alone is taken
# from RAY_DEPTH there; the point itself stays where it was, as each pass uses it for more than the direction. With no bob both lie on one
# ray: the picture is the same. By pass: the text, what takes its place, and how often it is there where that is not once.
SKY_RAYS = {
    "orrery": [
        ("let rd = normalize(rel);", "let rd = normalize(select(rel, world_offset(uv, RAY_DEPTH), sky));", {}),
        ("return OpRay(rel, normalize(rel), ", "return OpRay(rel, normalize(select(rel, world_offset(uv, RAY_DEPTH), sky)), ", {}),
    ],
    "earthquake": [
        ("let rd = normalize(v.rel);", "let rd = normalize(select(v.rel, world_offset(in.uv, RAY_DEPTH), v.sky));", {"earthquake_half": 2, "earthquake_join": 2}),
        (", normalize(rel), len0, ", ", normalize(select(rel, world_offset(in.uv, RAY_DEPTH), v.sky)), len0, ", {"earthquake": 0, "earthquake_half": 2, "earthquake_join": 2}),
    ],
    "fold": [
        ("let v = normalize(off);", "let v = normalize(select(off, world_offset(uv, RAY_DEPTH), sky0));", {}),
    ],
}
# The passes, which read their strike's table and which have a QUALITY FAST half-size stage: read from the one list of them,
# common/src/main/resources/assets/orbitallaser/data/passes.txt, which the client (client/fx/Looks) and the wheel
# (uplink/PassList) read too. Its fifth column, the world warp a pass's lasers drive, is not used here.
#   PASSES  every pass, in the order `all` builds them
#   TABLE   the passes that read their strike's table (the texture is bound for these only)
#   HALF    the passes whose QUALITY FAST half-size stage is built too
PASS_LIST = PROJECT / "common/src/main/resources/assets/orbitallaser/data/passes.txt"
WARPS = ("fold", "earthquake", "worldeater", "orrery", "-")
def read_passes(path=PASS_LIST):
    """passes.txt's rows (pass, lasers, table, half, warp), its `#` lines and blank lines left out."""
    rows = [line.split() for line in path.read_text().splitlines() if line.strip() and not line.startswith("#")]
    for r in rows:
        if len(r) != 5 or r[2] not in ("table", "-") or r[3] not in ("half", "-") or r[4] not in WARPS:
            sys.exit(f"{path}: a row is not `pass lasers table|- half|- {'|'.join(WARPS)}`: {' '.join(r)}")
    return rows
_ROWS = read_passes()
# (the Plasma's is hand-written GLSL, plasma.fsh, with no WGSL source: never generated here)
PASSES = [r[0] for r in _ROWS if r[0] != "plasma"]
TABLE = {r[0] for r in _ROWS if r[2] == "table"}
HALF = {r[0] for r in _ROWS if r[3] == "half"}
# the passes whose table length stays read at each read (4b leaves them): the World Eater's join took the driver 1.2 GB with it
# read once and 0.45 without (every other pass measured the same or lighter with it read once; the Sky Breaks' join 2.5 against 5.2)
LEN_AT_EACH_READ = {"worldeater_join"}
# (4c) the Sky Breaks' hand, for the port only: hb_piece's switch of 18 hb_grid calls (648 copies of the grid's sampling for the
# compiler) as tables with one call, and hd_trace's occlusion taps and shadow steps folded into its march's loop (phase 4), so the
# pass holds the hand's distance function once, not four times. On OpenGL (NVIDIA) its join compiles in 2.5 GB instead of 5.4 and
# the client test drew it ~40% faster; Horizon's own build (Vulkan) drew the tables 2-10% slower away from the hand and the fold ~14%
# slower at FAST, so the shared WGSL keeps both as they are (java/docs/round-2026-11-22/perf-client.md). Each pair is replaced once.
SB_FOLD = [
    ('    // (one loop, one place it is measured, so the pass holds its long distance function once: marching to it, closing\n    // in on where the ray entered, its normal, how thick it is along the ray)\n    var s = t0;',
     '    // (one loop, one place it is measured, so the pass holds its long distance function once: marching to it, closing\n    // in on where the ray entered, its normal, how thick it is along the ray; then, on it, how dark its creases are\n    // (k -2), its hollows (k -1), and its shadow on itself, firm-edged (k from 0): phase 4)\n    var Ls = L;\n    if (HD_CLAY) {\n        let cs = normalize(cross(rd, vec3<f32>(0.0, 1.0, 0.0)));\n        Ls = normalize(-rd * 0.55 - cs * 0.62 + cross(cs, rd) * 0.56);\n    }\n    var nn = vec3<f32>(0.0, 1.0, 0.0);\n    var ao = 1.0;\n    var ao2 = 1.0;\n    var shd = 1.0;\n    var st = 2.5 * h.sc;\n    var s = t0;'),
    ('        } else if (phase == 3) {\n            q = p + rd * (din + tr);\n        }\n        let d = hd_map(q);',
     '        } else if (phase == 3) {\n            q = p + rd * (din + tr);\n        } else if (phase == 4) {\n            let k = j - 2;\n            q = p + nn * 1.2 * h.sc + Ls * st;\n            if (k == -2) {\n                q = p + nn * 2.4 * h.sc;\n            } else if (k == -1) {\n                q = p + nn * 6.0 * h.sc;\n            }\n        }\n        let d = hd_map(q);'),
    ('        } else {\n            if (d > 0.0) {\n                if (t_in >= 0.0) {\n                    tr = max(tr - d, t_in + 0.3);\n                    out_of_it = true;\n                    break;\n                }\n                tr = tr + max(d * 1.5, 0.4);\n            } else {\n                if (t_in < 0.0) {\n                    t_in = tr;\n                }\n                tr = tr + max(-d * 1.2, 1.5 * h.sc + (tr - t_in) * 0.5);\n            }\n            j = j + 1;\n            if (j == 4) {\n                break;\n            }\n        }\n    }',
     '        } else if (phase == 3) {\n            if (d > 0.0) {\n                if (t_in >= 0.0) {\n                    tr = max(tr - d, t_in + 0.3);\n                    out_of_it = true;\n                    nn = normalize(nacc + vec3<f32>(0.0, 1e-6, 0.0));\n                    phase = 4;\n                    j = 0;\n                    continue;\n                }\n                tr = tr + max(d * 1.5, 0.4);\n            } else {\n                if (t_in < 0.0) {\n                    t_in = tr;\n                }\n                tr = tr + max(-d * 1.2, 1.5 * h.sc + (tr - t_in) * 0.5);\n            }\n            j = j + 1;\n            if (j == 4) {\n                nn = normalize(nacc + vec3<f32>(0.0, 1e-6, 0.0));\n                phase = 4;\n                j = 0;\n            }\n        } else {\n            let k = j - 2;\n            if (k == -2) {\n                ao = mix(0.16, 1.0, pow(saturate(d / (2.4 * h.sc)), 1.4));\n            } else if (k == -1) {\n                ao2 = mix(0.35, 1.0, saturate(d / (6.0 * h.sc)));\n            } else {\n                shd = min(shd, saturate(d / (0.07 * st) + 0.35));\n                st = st + max(d, 0.8 * h.sc);\n            }\n            j = j + 1;\n            if (j - 2 >= HD_SHADOW) {\n                break;\n            }\n        }\n    }'),
    ("    // (dark where its parts lie against each other: the creases between fingers, under the thumb)\n    let ao = mix(0.16, 1.0, pow(saturate(hd_map(p + n * 2.4 * h.sc) / (2.4 * h.sc)), 1.4));\n    // (and wider: its palm's hollow, its fist's inside; then its shadow on itself, firm-edged)\n    let ao2 = mix(0.35, 1.0, saturate(hd_map(p + n * 6.0 * h.sc) / (6.0 * h.sc)));\n    var Ls = L;\n    if (HD_CLAY) {\n        let cs = normalize(cross(rd, vec3<f32>(0.0, 1.0, 0.0)));\n        Ls = normalize(-rd * 0.55 - cs * 0.62 + cross(cs, rd) * 0.56);\n    }\n    var shd = 1.0;\n    var st = 2.5 * h.sc;\n    for (var k = 0; k < HD_SHADOW; k = k + 1) {\n        let dd = hd_map(p + n * 1.2 * h.sc + Ls * st);\n        shd = min(shd, saturate(dd / (0.07 * st) + 0.35));\n        st = st + max(dd, 0.8 * h.sc);\n    }\n",
     ''),
]
# (3l) [sb bound] the Sky Breaks' falling fragments: each one's ball (its reach, which the client writes into the table: SbFragBounds)
# tested before its prism (sb_poly: nine table reads a fragment, forty fragments, at every pixel: ~20 of the join's ~30 ms at 10 s in
# the playtest set-up). The ball holds the whole prism: the same picture (java/docs/round-2026-12-01-port/lite.md)
SB_BOUND = ("""            let ps = sb_frag_pose(f, a);
            if (dot(ps.c - ro, rd) - 70.0 > near_t) {
                continue;
            }
""", """            // ([sb bound] its ball first: the ray far off it cannot meet its prism; 0, not written yet, skips nothing)
            let fbr = sb_w(SB_FBND + u32(f));
            if (fbr > 0.0 && length(cross(ps.c - ro, rd)) > fbr * max(ps.u, 0.02)) {
                continue;
            }
""")
# (the Earthquake's dust fogged as the game fogs the land: Minecraft's render-distance fog, its last tenth (4 to 64 blocks))
EQ_DUST_FOG = ("    let fog = smoothstep(0.55 * rdist, 1.05 * rdist, dist);",
               "    let fog = smoothstep(rdist - clamp(0.1 * rdist, 4.0, 64.0), rdist, dist);")
# (3p) [ul far] the Unloading's far land: its missing texture (stage 3) on the ground's two axes alone past the render distance, and its
# horizon glow (the scan's end, 2.6-4.2 s) softer. `frame.camera_rest.w` is the game's render distance in blocks (StrikeFrame; 0: not given)
UL_FAR_CHECK = ("                o = ul_missing(fpin, fnrm, cell) * shade;\n",
"""                // (past the game's render distance the land is the far land's: whole cells of 4, 8, 16 or 32 blocks (level k reaches
                // 96 cells each way: 384, 768, 1,536 blocks), stepping by whole blocks. Seen low, a cell's top and the riser to the next
                // are a pixel or two each, and the missing texture drawn on every face by its own two axes, in cells of its own, was
                // another square on each: streaks. Drawn there by the ground's two axes alone, a cell wide as the far land's own, every
                // top is one square of it and the risers wear their upper cell's. `camera_rest.w`: the render distance, StrikeFrame)
                let rdb = frame.camera_rest.w;
                let dinf = max(abs(rel.x), abs(rel.z));
                if (rdb > 0.0 && dinf > rdb + 4.0) {
                    let fcell = 4.0 * exp2(clamp(ceil(log2(max(dinf, 1.0) / 384.0)), 0.0, 3.0));
                    o = ul_missing(pin, vec3<f32>(0.0, 1.0, 0.0), fcell) * shade;
                } else {
                    o = ul_missing(fpin, fnrm, cell) * shade;
                }
""")
UL_GLOW = ("        let a = k * smoothstep(150.0, 700.0, reach) * (0.9 * exp(-y * y) + 0.3 * exp(-abs(dir.y) / 0.06));\n",
           "        // (softer than Horizon's, whose sky near the horizon is pale haze the glow melts into: the port's is the game's, saturated\n"
           "        // blue, on which the same 0.9 was a white bar; over land (a pixel with a distance) a little under the sky's)\n"
           "        let a = k * smoothstep(150.0, 700.0, reach) * (0.45 * exp(-y * y) + 0.2 * exp(-abs(dir.y) / 0.06)) * select(0.6, 1.0, reach > 1.0e8);\n")
# (4f) [split] the half-size stages built as two programs on a branch that is the same for the whole picture: the pass, the line that
# decides it (replaced in each program by a discard on the other side and the branch made a constant), the decision, the name
SPLIT = {"worldeater": ("    if (wef_inside(t)) {\n", "wef_inside(t)", None)}
# (5c) [tables] the passes whose constant tables are made switches (tools/glsl_tables.py), measured faster so on NVIDIA's OpenGL
# (the Supervolcano: its satellites' path, VC_SAT_TAB, 41 vec4s copied to local memory a pixel in its join: the join 4-17% faster,
# passes3.md; its half-size stage compiles to the same program either way)
# (a name with its stage, e.g. crystalbloom_join, takes only that file: the Crystal Bloom's lite join ([lite], cb_half) kept its
# CB_DIRS and hue tables in local memory once through the game's shaderc and SPIRV-Cross round trip: 12.6-14.6 ms against 9.1-10.5
# as switches, on the dumps of the playtest set-up; its full pass is left as it was)
TABLES = {"skybreak", "unloading", "volcano", "crystalbloom_join"}
# (5d) [loops] the passes whose loops are written as GLSL `for` loops (tools/glsl_loops.py), measured faster so on NVIDIA's OpenGL (the
# Colossi's half-size stage 8-9%, the Crystal Bloom 11%; the Convergence's inlined FULL pass and the Downfall not, so they keep naga's)
LOOPS = {"colossi_half", "crystalbloom", "crystalbloom_half",
         # (the Orrery's three programs, 2026-12-11: its half-size stage 7-19% faster, its join 4-6%, the same pixels: java/docs/orrery-port/F1-pass-cost.md)
         "orrery", "orrery_half", "orrery_join",
         # (the Nuke's QUALITY FAST stages and the Payload's join, 2-11% faster on their moments, the same pixels; the Payload's
         # half stage 1-38% slower so, the Nuke's FULL pass 0-2%: measured 2026-12-04 on Horizon preview inputs at 2560x1366)
         "nuke_half", "nuke_join", "payload_join",
         # (the Naughty List's, the Nuke's smoke marched the same way)
         "naughtylist_half", "naughtylist_join"}
# (5e) [regs] function arrays indexed as the pass runs held as a variable an element (tools/glsl_regs.py): NVIDIA's OpenGL compiler keeps
# such an array in local memory. Only where measured faster: the Crystal Bloom's lights' places and colours (lp, lc: naga's names; its
# march reads them at every step): on Horizon's preview's inputs
# 1.8-2.2x faster; the World Eater half stage's dust sources' marched colours and starts (wef_sc, wef_st: module arrays, "" here) 8-18%; its other
# arrays so made it slower or too big to inline
REGS = {"crystalbloom": {"crystal_bloom": ["lp_1", "lc_1"]}, "worldeater_half": {"": ["wef_sc", "wef_st"]}}
# (the Orrery's great blow's own small tables, filled and read in `op_big`: with its puffs (3n) the half stage's local memory 145 -> ~96 vec4s)
REGS.update({n: {"op_big": ["turn", "pa", "ph", "pr", "pw", "ba", "bw"]} for n in ("orrery", "orrery_half")})
# (4) the passes whose `mod_data[i]` indices are signed integers (WGSL has no implicit conversion to md_at's u32): each index is wrapped in u32()
U32_INDEX = {"orrery"}
# (the smoke passes' march: its three segments and their step counts (seg, ns, order), out of local memory in every stage: the Nuke's
# 6 vec4s to none, the Payload's 33 to 27 in its half stage; the same pixels, the time the same or up to 2% less)
REGS.update({n: {f: ["seg", "ns", "order"]} for f in ("payload", "nuke") for n in (f, f + "_half", f + "_join")})
# ---- (1) the source, as Horizon's build joins it (mod/build.rs, src/passbuild.rs) ----
def _keep(text, opens, closes, stop=None):
    """The rows of `text` outside its regions, each begun by a row starting with one of `opens` and ended by one starting with one
    of `closes` (both rows going with it), up to the first row starting with `stop`: passbuild.rs's loops, row for row."""
    kept, inside = [], False
    for row in text.splitlines():
        if stop is not None and row.startswith(stop):
            break
        inside = inside or row.startswith(opens)
        if not inside:
            kept.append(row)
        if row.startswith(closes):
            inside = False
    return kept
def own_pass(shader, own, drop_ship=False):
    """(1) strike.wgsl up to its fs_main, less the regions marked `[lasers pass only]` (and, with `drop_ship`, the Mothership's ship,
    `[mothership]`, as passbuild.rs drops it from every own pass that does not say `// [uses the mothership]`: only the Fold's is
    built so here), then the laser's own file."""
    ship = ("// [mothership]",) if drop_ship else ()
    end_ship = ("// [end mothership]",) if drop_ship else ()
    return NL.join(_keep(shader, ("// [lasers pass only]",) + ship, ("// [end lasers pass only]",) + end_ship, "@fragment")) + NL + own
def without_half_stage(own):
    """(1) A laser's own file at QUALITY FULL, its `[half stage]` region left out (passbuild.rs's split_pass_full)."""
    return NL.join(_keep(own, ("// [half stage]",), ("// [end half stage]",))) + NL
def warp_shared(warp):
    """What of the Fold's world warp its post pass has too: what lies between fold_warp.wgsl's `[post pass too]` marks (passbuild.rs)."""
    out, on = [], False
    for line in warp.splitlines():
        if line.startswith("// [end post pass too]"):
            on = False
        if on:
            out.append(line)
        if line.startswith("// [post pass too]"):
            on = True
    return NL.join(out) + NL


# (3p) [st own] the Plasma's and the Godly's pass (`beams`) and the Mothership's (`mothership`), each strike.wgsl with its fs_main
# reduced to that laser's path: strike.fsh holds all five of the lasers it was written for, and NVIDIA's compiler sizes the whole
# program for its heaviest path (the Black Hole's and the Meteor Storm's, which have passes of their own now: [st tables]); each
# laser's branch on its id is the same for the whole picture, so the pixels are the same. `beams` also leaves out the other
# lasers' regions (`[lasers pass only]`, `[mothership]`), as an own pass does. Drawn when a laser's look names them (client/fx/Looks.passOf, Look.passNow).
ST_OWN = {"beams", "mothership"}
ST_OWN_IFS = """    if (th_is(2.0) > 0.5) {
        return singularity(in);
    }
    if (th_is(3.0) > 0.5) {
        return meteor_storm(in);
    }
    if (th_is(4.0) > 0.5) {
        return mothership(in);
    }
"""
def st_own(name, prelude, strike):
    entry = "@fragment" + NL + "fn fs_main(in: StageIn) -> @location(0) vec4<f32> {" + NL
    assert strike.count(entry) == 1 and strike.count(ST_OWN_IFS) == 1, "strike.wgsl's fs_main is not as [st own] expects"
    main = strike[strike.index(entry):]
    if name == "beams":
        # (the Plasma's and the Godly's: fs_main past its three other lasers, which leave it at once)
        return prelude + NL + own_pass(strike, main.replace(ST_OWN_IFS, ""), drop_ship=True)
    # (the Mothership's: fs_main is its third branch alone)
    return prelude + NL + strike[:strike.index(entry)] + entry + "    return mothership(in);" + NL + "}" + NL
def assemble(name, original, fast=False):
    """(1) The pass's WGSL as Horizon's build joins it, the prelude first; `fast` keeps the laser's half-size stage."""
    shaders = original / "mod/shaders"
    prelude, strike = (p.read_text(encoding="utf-8") for p in (original / "tools/wgslcheck/prelude.wgsl", shaders / "strike.wgsl"))
    if name in ("strike", "blackhole", "meteor"):
        # (([st tables]) the Black Hole's and the Meteor Storm's own passes are strike.wgsl too: st_tables makes them their own)
        return NL.join((prelude, strike))
    if name in ST_OWN:
        return st_own(name, prelude, strike)
    own = (shaders / (name + ".wgsl")).read_text(encoding="utf-8")
    if name == "volcano":
        # (the Supervolcano's pass and its mount's, joined as the original's build.rs does)
        own += (original / "mod/shaders/volcano_mount.wgsl").read_text(encoding="utf-8")
    if name == "fold":
        # (the warp's shared part, then its own file, as build.rs joins them: warp_shared(fold_warp.wgsl) + fold.wgsl)
        warp = (original / "mod/shaders/fold_warp.wgsl").read_text(encoding="utf-8")
        return prelude + NL + own_pass(strike, warp_shared(warp) + own, drop_ship=True)
    if name == "convergence":
        # (its own file up to `[cv stages]`, then its sky side, its ground side, its cracks, then the rest of its own: the stages;
        # as the original's build.rs joins them)
        at = own.index("// ==== [cv stages]")
        parts = [(original / ("mod/shaders/convergence_" + side + ".wgsl")).read_text(encoding="utf-8") for side in ("sky", "ground", "cracks")]
        own = own[:at] + "".join(parts) + own[at:]
    if name == "worldeater":
        # (as build.rs: its path (the constants of we_path.rs are already in the file's generated block), its body, its own; the
        # fx's stand-in mound is for the preview, which has no world warp: in the game the warp lifts the land itself)
        standin = "const WE_STANDIN_MOUND: bool = true;"
        assert standin in own, "worldeater.wgsl's stand-in mound line"
        own = "".join((original / ("mod/shaders/" + f)).read_text(encoding="utf-8") for f in ("worldeater_path.wgsl", "worldeater_body.wgsl")) \
            + own.replace(standin, "const WE_STANDIN_MOUND: bool = false;")
    if name == "earthquake":
        # (as build.rs: its plates (earthquake_plates.wgsl, shared with its world warp) first, then its own file up to `[eq stages]`,
        # its dust, then the rest of its own)
        at = own.index("// ==== [eq stages]")
        own = (original / "mod/shaders/earthquake_plates.wgsl").read_text(encoding="utf-8") + own[:at] \
            + (original / "mod/shaders/earthquake_dust.wgsl").read_text(encoding="utf-8") + own[at:]
        # (the port's fog on its dust: the game's own render-distance fog, as the land behind it has it. The original fogs the dust from
        # 0.55 to 1.05 of `view_params.z`, which Horizon sets to how far its land is drawn, its far terrain included: past any strike. A
        # vanilla game hands the render distance, 192-256 blocks, so the fault's dust 120 blocks off and more went to the sky's pale blue
        # over land the game had not fogged at all. java/docs/round-2026-11-23-cleanup/looks.md)
        assert own.count(EQ_DUST_FOG[0]) == 1, "earthquake_dust.wgsl's fog line is not as expected"
        own = own.replace(*EQ_DUST_FOG)
    if name == "unloading":
        # ([unloading] as build.rs: its own file up to `[ul stages]`, its void, its falling land, then the rest of its own: the stages)
        at = own.index("// ==== [ul stages]")
        own = own[:at] + "".join((original / ("mod/shaders/unloading_" + side + ".wgsl")).read_text(encoding="utf-8") for side in ("void", "fall")) + own[at:]
        # (its entry point's `@fragment` on a line of its own, as every other pass has it: step 4b looks for it so)
        assert own.count("@fragment fn fs_main(") == 1, "unloading.wgsl's entry point is not as expected"
        own = own.replace("@fragment fn fs_main(", "@fragment" + NL + "fn fs_main(")
        # (3p) [ul far] the far land's missing texture on the ground's two axes, and the softer horizon glow
        for patch in (UL_FAR_CHECK, UL_GLOW):
            assert own.count(patch[0]) == 1, "unloading.wgsl's line to change is not as expected: " + patch[0].strip()
            own = own.replace(*patch)
    return prelude + NL + own_pass(strike, own if fast else without_half_stage(own))
# ==== [colossi gl] the Colossi's pass for the OpenGL path (one block: the Colossi agent's) ====
def colossi_gl(s, shadow=True, ground=True, mtrace=True, scan=True):
    """The Colossi's pass rearranged for the OpenGL path so each heavy function is called from one place: NVIDIA's OpenGL compiler
    inlines every call, and with the giants' shadow ray called from three places (each a rig, a pose and a mesh trace) it held 7.1 GB
    for 24 s building fs_main (and as much again for fs_half); so arranged, 0.7 GB in 11 s. The picture is the same: the same
    arithmetic, the shadow asked for where it was and the shading done again with the answer (see the comments in the pass)."""
    def rep(a, b, n=1):
        nonlocal s
        assert s.count(a) == n, (a[:80], s.count(a))
        s = s.replace(a, b)
    if mtrace:
        rep("""        var mh = vec4<f32>(0.0, 1.0, 0.0, CL_BIG);
        if (md.real < 0.5 || length(md.o) - r1 < CL_CRATER + 2.0) {
            mh = cl_mtrace(md, md.o, r1, ro, rd, best - 0.3);
        }
        if (mh.w < best) {
            best = mh.w;
            hit_k = 98u;
            mn = mh.xyz;
        }
        var mh2 = vec4<f32>(0.0, 1.0, 0.0, CL_BIG);
        if (md.real < 0.5 || length(md.o2) - md.r2 < CL_CRATER + 2.0) {
            mh2 = cl_mtrace(md, md.o2, md.r2, ro, rd, best - 0.3);
        }
        if (mh2.w < best) {
            best = mh2.w;
            hit_k = 98u;
            mn = mh2.xyz;
        }
""", """        for (var mc = 0u; mc < cl_dyn(2u); mc = mc + 1u) {
            let mo = select(md.o, md.o2, mc == 1u);
            let mr = select(r1, md.r2, mc == 1u);
            var mh = vec4<f32>(0.0, 1.0, 0.0, CL_BIG);
            if (md.real < 0.5 || length(mo) - mr < CL_CRATER + 2.0) {
                mh = cl_mtrace(md, mo, mr, ro, rd, best - 0.3);
            }
            if (mh.w < best) {
                best = mh.w;
                hit_k = 98u;
                mn = mh.xyz;
            }
        }
""")
    head = "    if (hit_k == 98u) {\n        // the heaved earth: torn soil and stone, a block at a time\n"
    tail = "    // the land's light (dust, the blast) and the beam over what they are in front of (not over a giant)\n"
    pre, post = "", ""
    if ground:
        pre += """    // (the land's glow at the hit, worked out once: the heaved earth's and the bare land's are the same point)
    var cl_grd = vec3<f32>(0.0);
    let cl_gwp = ro + rd * best;
    if (hit_k == 98u || (hit_k >= 99u && !sky && t < 34.0 && length(cl_gwp.xz) < 260.0 * CL_K)) {
        cl_grd = cl_ground(cl_gwp, t);
    }
"""
        rep("+ cl_ground(wp, t) * 0.35 * exp(", "+ cl_grd * 0.35 * exp(")
        rep("            out.c = vec4<f32>(out.c.rgb + cl_ground(wp, t), out.c.a);", "            out.c = vec4<f32>(out.c.rgb + cl_grd, out.c.a);")
    if shadow:
        # (the three shadow rays (the heaved earth's, a giant's, the land's: one of them a pixel) from one place: the shading runs, and
        # where it wants its shadow it asks and starts again with the answer; what it did before asking is worked out again, the same)
        pre += """    var cl_sh_o = vec3<f32>(0.0);
    var cl_sh_v = -1.0;
    var cl_sh_go = false;
    loop {
    if (cl_sh_go) {
        cl_sh_v = cl_shadow(cl_sh_o, L, t, flags);
        cl_sh_go = false;
    }
"""
        post = "    break;\n    }\n"
        rep("            lit = lit * (1.0 - cl_shadow(wp + mn * 0.3, L, t, flags));",
            "            if (cl_sh_v < 0.0) {\n                cl_sh_o = wp + mn * 0.3;\n                cl_sh_go = true;\n                continue;\n            }\n            lit = lit * (1.0 - cl_sh_v);")
        rep("            lit = lit * (1.0 - cl_shadow(wp + ngw * 0.45 + L * 0.2, L, t, flags));",
            "            if (cl_sh_v < 0.0) {\n                cl_sh_o = wp + ngw * 0.45 + L * 0.2;\n                cl_sh_go = true;\n                continue;\n            }\n            lit = lit * (1.0 - cl_sh_v);")
        rep("            let sh = cl_shadow(wp + L * 0.1, L, t, flags);",
            "            if (cl_sh_v < 0.0) {\n                cl_sh_o = wp + L * 0.1;\n                cl_sh_go = true;\n                continue;\n            }\n            let sh = cl_sh_v;")
    if scan and shadow:
        # (the giants' scan, the eye's ray and the shadow's, from one place: the trampoline's top does the eye's first, then each
        # shadow asked for; the light's set-up, which reads nothing of the scan, ahead of it)
        setup = """    let sun = frame.sun.xyz;
    let L = normalize(select(-sun, sun, sun.y > -0.04) + vec3<f32>(0.0, 0.03, 0.0));
    var glow = vec3<f32>(0.0);
    let day = saturate(sun.y * 2.5 + 0.35);
    let skyc = mix(vec3<f32>(0.02, 0.025, 0.035), srgb_to_linear(frame.sky_color.rgb) * 0.7 + vec3<f32>(0.03), day);
    let sunc = vec3<f32>(1.3, 1.22, 1.08) * smoothstep(-0.12, 0.06, sun.y);
    // (the night's own light, about what the game leaves on its land: without it the heaved earth is a black hole in it)
    let nightc = vec3<f32>(0.075, 0.09, 0.13) * (1.0 - smoothstep(-0.2, 0.1, sun.y));
    // (the day's light as the game's lightmap gives it: full by mid-morning, dimming through dusk)
    let dl = smoothstep(-0.2, 0.25, sun.y);
"""
        scan_old = """    for (var g = 0u; g < CL_NG; g = g + 1u) {
        if (!cl_coarse(g, t, ro, rd, best)) {
            continue;
        }
        cl_rig(g, t, &pieces);
        for (var k = 0u; k < CL_NP; k = k + 1u) {
            if (cl_gone(g, k, t)) {
                continue;
            }
            let ins = pieces[k];
            let oc = ro - ins.c;
            let b = dot(oc, rd);
            let disc = b * b - (dot(oc, oc) - ins.rad * ins.rad);
            if (disc < 0.0) {
                continue;
            }
            let sq = sqrt(disc);
            if (-b + sq < 0.0 || -b - sq > best) {
                continue;
            }
            let h = cl_trace(ins, ro, rd, best, false, t, flags);
            if (h.tri != 0u) {
                best = h.t;
                hit_k = k;
                hit_tri = h.tri;
                hit_uv = h.uv;
                hit_ins = ins;
            }
        }
        if (t < 24.0) {
            falls[g] = cl_falls(g, t, &pieces, ro, rd, best);
        }
    }
    let db = cl_debris(ro, rd, t, best);
    if (db.t < best) {
        best = db.t;
        hit_k = 97u;
    }
""" + setup
        ground_part = """            let cl_gwp = ro + rd * best;
            if (hit_k == 98u || (hit_k >= 99u && !sky && t < 34.0 && length(cl_gwp.xz) < 260.0 * CL_K)) {
                cl_grd = cl_ground(cl_gwp, t);
            }
""" if ground else ""
        scan_new = setup + """    var db: ClDb;
    var cl_grd = vec3<f32>(0.0);
    var cl_ph = 0u;
    var cl_sh_o = vec3<f32>(0.0);
    var cl_sh_v = -1.0;
    var cl_sh_go = false;
    loop {
    if (cl_ph == 0u || cl_sh_go) {
        let sp = cl_ph != 0u;
        let sro = select(ro, cl_sh_o, sp);
        let srd = select(rd, L, sp);
        var stm = select(best, 400.0 * CL_K, sp);
        var shit = false;
        for (var g = 0u; g < CL_NG; g = g + 1u) {
            if (!cl_coarse(g, t, sro, srd, stm)) {
                continue;
            }
            cl_rig(g, t, &pieces);
            for (var k = 0u; k < CL_NP; k = k + 1u) {
                if (cl_gone(g, k, t)) {
                    continue;
                }
                let ins = pieces[k];
                let oc = sro - ins.c;
                let b = dot(oc, srd);
                let disc = b * b - (dot(oc, oc) - ins.rad * ins.rad);
                if (disc < 0.0) {
                    continue;
                }
                let sq = sqrt(disc);
                if (-b + sq < 0.0 || (!sp && -b - sq > stm)) {
                    continue;
                }
                let h = cl_trace(ins, sro, srd, stm, sp, t, flags);
                if (h.tri != 0u) {
                    if (sp) {
                        shit = true;
                        break;
                    }
                    best = h.t;
                    stm = best;
                    hit_k = k;
                    hit_tri = h.tri;
                    hit_uv = h.uv;
                    hit_ins = ins;
                }
            }
            if (shit) {
                break;
            }
            if (!sp && t < 24.0) {
                falls[g] = cl_falls(g, t, &pieces, ro, rd, best);
            }
        }
        if (sp) {
            cl_sh_v = select(0.0, 1.0, shit);
            cl_sh_go = false;
        } else {
            cl_ph = 1u;
            db = cl_debris(ro, rd, t, best);
            if (db.t < best) {
                best = db.t;
                hit_k = 97u;
            }
""" + ground_part + """        }
    }
"""
        rep(scan_old, scan_new)
        pre = pre.replace("""    var cl_sh_o = vec3<f32>(0.0);
    var cl_sh_v = -1.0;
    var cl_sh_go = false;
    loop {
    if (cl_sh_go) {
        cl_sh_v = cl_shadow(cl_sh_o, L, t, flags);
        cl_sh_go = false;
    }
""", "")
        if ground:
            i = pre.index("    // (the land's glow at the hit")
            pre = pre[:i]
    rep(head, pre + head)
    rep(tail, post + tail)
    if "cl_dyn(" in s and "fn cl_dyn(" not in s:
        rep("fn cl_f(i: u32) -> f32 {", "fn cl_dyn(n: u32) -> u32 { return min(n, mod_data[2] * 4096u); }\nfn cl_f(i: u32) -> f32 {")
    return s
# ==== [end colossi gl] ====


# ==== [downfall gl] the Downfall's wreck traced and shaded from one place each, for the OpenGL path ====
# (the original's main from where the ship is traced to the end of the lens is replaced; the region must be the text it was
# written against: the first 8 hex digits of its sha256)
DF_GL_FROM = "    var ship_t = 1.0e9;\n    var dhit: MsHit;\n"
DF_GL_TO = "    // everything drawn after the wreck is hidden where it is in front: its distance is the scene's depth\n"
DF_GL_SHA = "579c1337"
DF_GL_NEW = """    var ship_t = 1.0e9;
    var dhit: MsHit;
    dhit.kind = -1;
    var dP = P;
    var dvis = 0.0;
    var dover = false;
    var dsec = false;
    // (downfall_gl: the wreck's traces from one place, a job a turn of one loop: the shutter's looks, then the sections torn off
    // it, then what is left of it seen round the lens; and its two shadings from one place after that loop. Each job does what
    // the original does there, in its order; the black hole's set-up, which reads nothing of the wreck, comes first, the rig's
    // and the lens's working out with the last job, and the colour is laid down after the shadings in the original's order)
    // ---- the black hole: how big, its disk filling from the wreck as it goes in ----------
    let wd = wing_dirs();
    let nd = normalize(vec3<f32>(0.0, 1.0, 0.0) + 0.32 * vec3<f32>(wd.x, 0.0, wd.y));
    let e1 = vec3<f32>(wd.z, 0.0, wd.w);
    let e2 = cross(nd, e1);
    let rs = DF_RS * life * (1.0 + 0.15 * exp(-bt * 5.0) + 0.03 * sin(time * 5.0));
    // (and flaring as the last of the wreck goes through, its last section's far end there 1.25 its fall's time after
    // it is torn off: df_section)
    let gulp = exp(-pow((bt - DF_SWALLOW - 1.25 * 2.1) / 0.4, 2.0)) * f32(opened);
    let disk_env = smoothstep(0.0, 0.4, bt) * pow(left, 0.5) * f32(opened) * (0.2 + 0.8 * smoothstep(0.05, 0.85, sw)) * (1.0 + 0.8 * gulp);
    let hot = 1.0 + 1.6 * (1.0 - left) + 2.2 * exp(-max(bt, 0.0) * 2.0) + 0.8 * sw + 2.0 * gulp;
    var dust_c = vec3<f32>(0.0);
    var dust_a = 0.0;
    var df_best: MsHit;
    df_best.kind = -1;
    var df_bestP = P;
    // (the shutter's looks: averaged over the shutter while it moves fast as it arrives, as the Mothership)
    let df_n = select(0, select(1, 12, arriving), wreck_on);
    let df_jit = select(0.0, ign(in.position.xy), arriving);
    let df_film = arriving && style == 0;
    let df_tfilm = MS_ARRIVE + floor(ta / MS_SHUTTER) * MS_SHUTTER;
    var df_acc = vec3<f32>(0.0);
    var df_cover = 0.0;
    // (the sections torn off it, falling in: the nearest of them drawn, a stream of grit and dust off each)
    let df_secs = select(0, 4, opened && bt < DF_LIFE);
    var df_rg: DfRig;
    var df_rgon = false;
    var df_L: BhLens;
    var df_Lon = false;
    var hb: MsHit;
    hb.kind = -1;
    for (var j = 0; j <= df_n + df_secs + 1; j = j + 1) {
        var t_go = false;
        var t_P = P;
        var t_ro = vec3<f32>(0.0);
        var t_rd = rd;
        var ts = 0.0;
        var Pi = P;
        var kx = 0;
        var t_k = 0.0;
        var dur = 0.0;
        var Pk = P;
        var C = vec3<f32>(0.0);
        if (j < df_n) {
            let fr = (f32(j) + df_jit) / f32(df_n);
            ts = select(time - select(0.0, MS_SHUTTER * fr, arriving), df_tfilm + MS_SHUTTER * 0.5 * fr, df_film);
            if (ts < MS_ARRIVE) {
                continue;
            }
            if (arriving) {
                Pi = df_from_ms(ms_frame(base, ts, mode, style), cam);
            }
            t_P = Pi;
            t_go = true;
        } else if (j == df_n) {
            if (wreck_on && arriving) {
                let a = df_cover / f32(df_n);
                col = col * (1.0 - a) + df_acc / f32(df_n);
                add = add * (1.0 - a);
                // (a smear of it, while it moves fast, hides what is behind it only where it covers most of the shutter)
                ship_t = select(1.0e9, ship_t, a > 0.5);
            }
            df_best.t = min(ship_t, scene_len);
            continue;
        } else if (j <= df_n + df_secs) {
            kx = kc - (j - df_n);
            if (kx < 0) {
                continue;
            }
            t_k = DF_SWALLOW * pow(f32(kx + 1) / f32(DF_SEC), 1.0 / 1.8);
            dur = 2.6 - 0.5 * f32(kx) / f32(DF_SEC - 1);
            Pk = df_section(P, kx, bt - t_k, dur, H, nd, rs);
            if (Pk.pull >= 1.0) {
                continue;
            }
            // (its near end, and its middle)
            C = df_world(Pk, vec3<f32>(Pk.px, 75.0 * Pk.s.y, 0.0));
            let M = df_world(Pk, vec3<f32>(Pk.px + 0.5 * (Pk.x1 - Pk.x0) * Pk.s.x, 75.0 * Pk.s.y, 0.0));
            let tc = dot(M, rd);
            if (tc > -300.0 && length(M - rd * max(tc, 0.0)) < 300.0 * Pk.s.z + 60.0 * Pk.s.x + 80.0) {
                t_P = Pk;
                t_go = true;
            }
        } else {
            // the wreck, or the nearer of the sections torn off it
            if (df_best.kind >= 0) {
                dhit = df_best;
                dP = df_bestP;
                dvis = 1.0;
                dover = false;
                dsec = true;
                ship_t = df_best.t;
            }
            // ---- its batteries' barrels and the masts along its roof's edges: too thin to trace, drawn as lines ----------------
            if (wreck_on && !arriving && present) {
                df_rg = df_rig(P, rd, min(ship_t, select(scene_len, 1.0e9, sky)), time, boost, haze, day, sun);
                df_rgon = true;
                ship_t = select(ship_t, df_rg.t, df_rg.w > 0.5);
            }
            // ---- the lens: the land and the wreck bent round it, its disk ------------------
            if (rs > 0.02 && ship_t > dot(H, rd) - LENS_R * rs * 0.5) {
                df_L = bh_lens(H, rs, rd, uv2, scene_len, sky, nd, e1, e2, disk_env, hot, seed, time, sky_env, dim);
                df_Lon = true;
                if (df_L.on && !df_L.captured && !df_L.hit && df_L.w > 0.01 && wreck_on) {
                    // what is left of the wreck, seen round it
                    t_ro = df_L.p;
                    t_rd = df_L.v;
                    t_go = true;
                }
            }
        }
        var hit: MsHit;
        hit.kind = -1;
        if (t_go) {
            hit = df_trace(t_P, t_ro, t_rd);
        }
        if (j < df_n) {
            if (hit.kind < 0) {
                continue;
            }
            // behind a cloud: faint through it from under the clouds; solid under its tint from over them
            let over = cloud && cam.y > CLOUD_Y + 8.0;
            let vis = select(select(0.0, 0.3, cloud), 1.0, sky || hit.t < scene_len || over) * (1.0 - smoothstep(4000.0, 20000.0, hit.t));
            if (vis > 0.0 && !arriving) {
                dhit = hit;
                dvis = vis;
                dover = over;
                ship_t = hit.t;
            } else if (vis > 0.0) {
                // (as it arrives, unhurt: the Mothership's own shading, lighter for the shutter's twelve looks)
                var f0: MsFrame;
                f0.ax = vec2<f32>(1.0, 0.0);
                f0.sd = vec2<f32>(0.0, 1.0);
                let vl = vec3<f32>(dot(rd, Pi.a), dot(rd, Pi.u), dot(rd, Pi.d));
                let fl = vec3<f32>(dot(focus, Pi.a), dot(focus, Pi.u), dot(focus, Pi.d));
                let sl = vec3<f32>(dot(sun, Pi.a), dot(sun, Pi.u), dot(sun, Pi.d));
                var hc = ms_hull(hit, f0, vl, ts, lit, chase_on, core_env, 0.0, fl, haze, day, sl, 3.0, ts - MS_ARRIVE - stop, eng);
                if (over && hit.t > scene_len) {
                    hc = mix(hc, vec3<f32>(luminance(col)), 0.3);
                }
                var a = vis;
                if (style == 2 && arriving) {
                    let w = saturate((max(Pi.s.x, Pi.s.y) - 1.0) / 8.0);
                    let az = abs(hit.q.y) / max(ms_half_w(hit.q.x), 1.0);
                    let smear = (exp(-pow(az / 0.05, 2.0)) * 2.0 + pow(0.5 + 0.5 * cos(az * 40.0), 12.0) * 0.6 + 0.15)
                        * (0.4 + 0.6 * saturate((hit.q.x + MS_HL) / (2.0 * MS_HL)));
                    a = vis * (1.0 - 0.9 * w);
                    hc = hc * (1.0 - 0.9 * w) + ship_tint(vec3<f32>(1.2, 2.6, 1.5)) * smear * w;
                }
                // far off, the air between veils it
                df_acc = df_acc + hc * vis;
                df_cover = df_cover + a;
                ship_t = min(ship_t, hit.t);
            }
        } else if (j <= df_n + df_secs) {
            if (hit.kind >= 0 && hit.t < df_best.t) {
                df_best = hit;
                df_bestP = Pk;
            }
            // grit and dust streaming off it, back along its near end's path, hot nearer the hole
            let A0 = df_world(P, vec3<f32>(Pk.px, 75.0, 0.0));
            let sp = max(bt - t_k - 0.3, 0.0) * pow(length(df_world(P, vec3<f32>(Pk.x1, 75.0, 0.0)) - H) / length(A0 - H), 0.6) / (1.25 * dur);
            let Cp = df_fall_pt(A0, H, nd, sp, df_sec_spin(kx));
            let q = ray_seg(rd, C, Cp);
            let w = max(25.0 + 50.0 * q.z, q.y * 0.002);
            if (q.x < w * 2.0 && q.y < min(scene_len, df_best.t) && length(rd * q.y - H) > rs) {
                let sn = gfbm2(vec2<f32>(q.z * 5.0 - bt * 2.0, q.x / w * 2.0 + f32(kx)));
                let dens = exp(-pow(q.x / w, 2.0)) * (0.25 + 0.7 * sn) * (1.0 - q.z) * 0.6 * saturate(1.0 - Pk.pull);
                let ai = saturate(dens);
                let ci = (vec3<f32>(0.13, 0.1, 0.09) * dim + lava_ramp(0.6) * exp(-length(C - H) / 120.0) * 0.8) * bh_redshift(length(rd * q.y - H), rs);
                let na = dust_a + ai - dust_a * ai;
                dust_c = (dust_c * dust_a * (1.0 - ai) + ci * ai) / max(na, 1.0e-4);
                dust_a = na;
            }
        } else {
            hb = hit;
        }
    }
    // (the shadings: the wreck's, or the nearer section's, then what is left of it seen round the lens)
    var hc_w = vec3<f32>(0.0);
    var hc_l = vec3<f32>(0.0);
    for (var s = select(0, 1, dhit.kind < 0); s < select(1, 2, hb.kind >= 0); s = s + 1) {
        var sh = dhit;
        var sP = dP;
        var srd = rd;
        var sX = rd * dhit.t;
        var s_lit = select(lit, 0.0, dsec);
        var s_chase = select(chase_on, 0.0, dsec);
        var s_core = select(core_env, 0.0, dsec);
        var s_boost = select(boost, 0.0, dsec);
        var s_wake = select(time - MS_ARRIVE - stop, 9.0, dsec);
        var s_eng = select(eng, 0.0, dsec);
        var s_groan = select(groan, 0.0, dsec);
        if (s == 1) {
            sh = hb;
            sP = P;
            srd = df_L.v;
            sX = df_L.p + df_L.v * hb.t;
            s_lit = 0.0;
            s_chase = 0.0;
            s_core = 0.0;
            s_boost = 0.0;
            s_wake = 9.0;
            s_eng = 0.0;
            s_groan = 0.0;
        }
        let c = df_shade(sh, sP, g, srd, sX, time, s_lit, s_chase, s_core, focus, haze, day, sun, s_boost, s_wake, s_eng, s_groan,
                         vec3<f32>(hits[0].w, hits[1].w, hits[2].w), vec3<f32>(hits[3].w, hits[4].w, hits[5].w));
        if (s == 0) {
            hc_w = c;
        } else {
            hc_l = c;
        }
    }
    // the wreck, or the nearer of the sections torn off it
    if (dhit.kind >= 0) {
        var hc = hc_w;
        if (dover && dhit.t > scene_len) {
            hc = mix(hc, vec3<f32>(luminance(col)), 0.3);
        }
        col = mix(col, hc, dvis);
        add = add * (1.0 - dvis);
    }
    if (dust_a > 0.0) {
        col = mix(col, dust_c, dust_a);
    }
    // its batteries' barrels and masts
    if (df_rgon) {
        col = mix(col, df_rg.c, df_rg.w);
        add = add * (1.0 - df_rg.w) + df_rg.glow * k;
    }
    // the lens
    var swallowed = false;
    if (df_Lon) {
        let L = df_L;
        if (L.on) {
            var bent = mix(col, L.bent, smoothstep(0.0, 0.25, L.w));
            if (hb.kind >= 0) {
                bent = mix(col, hc_l * dim, smoothstep(0.0, 0.25, L.w));
            }
            col = bent * L.trans + L.acc * k;
            swallowed = L.captured;
            add = add * L.trans + vec3<f32>(2.6, 1.7, 1.0) * exp(-pow((L.rmin - 1.52) / 0.05, 2.0)) * disk_env * select(1.0, 0.0, L.captured) * 1.4 * k;
        }
    }

"""


def downfall_gl(s):
    """The Downfall's pass rearranged for the OpenGL path so its wreck is traced from one place and shaded from one place:
    NVIDIA's OpenGL compiler inlines every call, and with df_trace called from three places and df_shade from two the pass is too
    big for its assembly inlined (~64K instructions), so it outlines its commonest small pieces into subroutines and runs ~3x
    slower than on Vulkan (java/docs/round-2026-12-01-port/passes.md, passes2.md). Here every trace the main function asks for (the
    shutter's looks as it arrives, the sections torn off it, what is left of it round the lens) is a job of one loop with one
    call, and the two shadings a loop of their own with one call; the arithmetic of each is the original's, in its order, and the
    colour is laid down after them in the original's order (passes3.md)."""
    import hashlib
    assert s.count(DF_GL_FROM) == 1, "the Downfall's main is not as downfall_gl expects"
    a = s.index(DF_GL_FROM)
    b = s.index(DF_GL_TO, a)
    h = hashlib.sha256(s[a:b].encode()).hexdigest()[:8]
    assert h == DF_GL_SHA, "the Downfall's main is not as downfall_gl expects (" + h + ")"
    return s[:a] + DF_GL_NEW + s[b:]
# ==== [end downfall gl] ====


# ==== [eq plates] the Earthquake's waterfalls read their plates' motion from the table, worked out once a frame on the CPU ====
# (eq_falls and eq_fall_plate must be the text this was written against: the first 8 hex digits of each one's sha256)
EQ_FP_SHA = {"fn eq_falls(col0": "9615c7db", "fn eq_fall_plate(c": "5e1fe30d"}
EQ_FP_REPLACE = [
    ("    let c = eq_cfg();\n    let sy = frame.sun.y;\n", "    let sy = frame.sun.y;\n"),
    ("    // (the plates whose falls this ray comes near: each one's motion worked out once)\n"
     "    var pid = array<i32, 8>(-2, -2, -2, -2, -2, -2, -2, -2);\n"
     "    var pls: array<EqFallPlate, 8>;\n"
     "    var pn = 0;\n", ""),
    ("""        // (its own plate, and the one what it lands on goes with)
        var two: array<EqFallPlate, 2>;
        for (var w = 0; w < 2; w = w + 1) {
            let plate = select(i32(round(eq_w(b + 6u))), i32(round(eq_w(b + 14u))) - 1, w == 1);
            if (plate < 0) {
                continue;
            }
            var k = 0;
            while (k < pn && pid[k] != plate) {
                k = k + 1;
            }
            if (k == pn) {
                two[w] = eq_fall_plate(c, plate, t);
                if (pn < 8) {
                    pid[pn] = plate;
                    pls[pn] = two[w];
                    pn = pn + 1;
                }
            } else {
                two[w] = pls[k];
            }
        }
        let mo = two[0].mo;
        let tl = two[0].tl;
""", """        // (its own plate, and the one what it lands on goes with: their motion at this frame's clock, worked out once on the CPU)
        let two0 = eq_fall_now(i32(round(eq_w(b + 6u))));
        let two1 = eq_fall_now(i32(round(eq_w(b + 14u))) - 1);
        let mo = two0.mo;
        let tl = two0.tl;
"""),
    ("        let foot = O.y + eq_w(b + 5u) + two[1].mo.y + dot(0.5 * (wa + wb) - two[1].tl.zw, two[1].tl.xy);\n",
     "        let foot = O.y + eq_w(b + 5u) + two1.mo.y + dot(0.5 * (wa + wb) - two1.tl.zw, two1.tl.xy);\n"),
]
EQ_FP_NOW = """// (the port: plate `plate`'s eq_fall_plate at this frame's clock, from the table (dev.orbital.earthquake.EqFallPlates writes it each
// frame from word EQ_FP_PORT, eight words a plate: mo, 0, tl); none for no plate, as the original's falls leave it)
const EQ_FP_PORT: u32 = 9216u;
fn eq_fall_now(plate: i32) -> EqFallPlate {
    if (plate < 0) {
        return EqFallPlate(vec3<f32>(0.0), vec4<f32>(0.0));
    }
    let b = EQ_FP_PORT + u32(plate) * 8u;
    return EqFallPlate(vec3<f32>(eq_w(b), eq_w(b + 1u), eq_w(b + 2u)), vec4<f32>(eq_w(b + 4u), eq_w(b + 5u), eq_w(b + 6u), eq_w(b + 7u)));
}
"""


def eq_plates(s):
    """The Earthquake's waterfalls (eq_falls) made to read each plate's motion from the table, where EqFallPlates writes it each frame,
    instead of working it out at every pixel (eq_fall_plate: up to seven lurches of eq_motion, each two hashes, then eq_offset,
    eq_rock_dir and eq_mid) and keeping it in a cache of eight plates a pixel (pid, pls, two: local memory on NVIDIA's OpenGL; and the
    game's own GLSL, through shaderc and SPIRV-Cross, drew these falls ~2.5x slower than naga's). The same values, from the same
    words; the falls' own arithmetic as it was (java/docs/round-2026-12-01-port/eqplates.md)."""
    import hashlib
    for head, sha in EQ_FP_SHA.items():
        assert s.count(head) == 1, "the Earthquake's " + head + " is not as eq_plates expects"
        a = s.index(head)
        b = s.index("\n}\n", a) + 3
        h = hashlib.sha256(s[a:b].encode()).hexdigest()[:8]
        assert h == sha, "the Earthquake's " + head + " is not as eq_plates expects (" + h + ")"
    for old, new in EQ_FP_REPLACE:
        assert s.count(old) == 1, "eq_plates: a piece of eq_falls is not as expected"
        s = s.replace(old, new)
    a = s.index("fn eq_fall_plate(c")
    b = s.index("\n}\n", a) + 3
    s = s[:b] + EQ_FP_NOW + s[b:]
    assert "two[" not in s and "pls[" not in s and "eq_fall_plate(c, plate" not in s
    return s
# ==== [end eq plates] ====


# ==== [cl pieces] the Colossi's burst read from the table, worked out once a frame on the CPU ====
# (every function the client's dev.orbital.colossi.ClPieces copies, and the ones this step rewrites, must be the text it was written
# against: the first 8 hex digits of each one's sha256)
CL_PC_SHA = {
    "fn cl_debris(": "2cb243ef", "fn cl_pc(": "bd5b4e04", "fn cl_bsrc(": "d4444fa0", "fn cl_dbland(": "53c65f16", "fn cl_pc_r(": "de848efe",
    "fn cl_dbh(": "9dae8b3e", "fn cl_hground(": "0045d8e1", "fn cl_a(": "d271a5c7", "fn cl_j(": "046537b5", "fn cl_arc(": "fcbd1f31",
    "fn cl_about(": "736b6777", "fn cl_pos(": "c698c5ab", "fn cl_xf_id(": "cf7e0d30", "fn cl_rx(": "3e73ea95", "fn cl_ry(": "39d88e82",
    "fn cl_tb(": "1370bc2f", "fn cl_mask(": "7eaec0c9", "fn cl_flags(": "1c612b50", "fn cl_bsmoke(": "547b0e47", "fn cl_flash(": "ee2fd0f9",
    "fn rot_axis(": "e94adedd", "fn pcg3d(": "6205064c", "struct ClPc {": "50625c4f", "struct ClBs {": "15237921",
}
# (and the constants they use, as ClPieces has them)
CL_PC_CONSTS = ["const CL_MESH: u32 = 16u;", "const CL_RIG: u32 = 448u;", "const CL_RIGS: u32 = 96u;", "const CL_INST: u32 = 640u;",
                "const CL_REC: u32 = 64u;", "const CL_NG: u32 = 5u;", "const CL_NB: u32 = 13u;", "const CL_K: f32 = 4.4;",
                "const CL_BURST: f32 = 22.4;", "const CL_CRATER: f32 = 36.0 * CL_K;", "const CL_BURY: f32 = 9.0;", "const CL_HL: f32 = 25.0;",
                "const CL_DBN: u32 = 40u;", "const CL_DBG: f32 = 28.0;"]
CL_PC_OLD = """        let bs = cl_bsrc(g);
        for (var i = 0u; i < CL_DBN; i = i + 1u) {
            let pc = cl_pc(g, i, tg, bs, gy);
            if (pc.age <= 0.0) {
                continue;
            }
            let oc = ro - pc.p;
            let bb = dot(oc, rd);
            // (its dust: a thin trail behind what is flying, a low puff where a big or mid one comes down)
            if (pc.age < pc.tl) {
                let back = min(pc.age, 0.45);
                let pa = pc.p - pc.vel * back - vec3<f32>(0.0, 0.5 * CL_DBG * back * back, 0.0);
                let rs = ray_seg(rd, pa - ro, pc.p - ro);
                let w = 0.3 * pc.L + 0.8 + 2.5 * (1.0 - rs.z);
                if (rs.x < 2.5 * w && rs.y < tmax) {
                    tr = tr * (1.0 - 0.3 * exp(-rs.x * rs.x / (w * w)) * rs.z * smoothstep(0.0, 0.3, pc.age));
                }
            } else if (i < 16u && pc.age - pc.tl < 4.0) {
                let la = pc.age - pc.tl;
                let env = smoothstep(0.0, 0.08, la) * exp(-la * 0.9) * select(0.45, 0.75, i < 4u);
                let R = pc.L * (0.7 + 1.3 * (1.0 - exp(-la * 2.2)));
                tr = tr * (1.0 - cl_puff(ro, rd, tmax, pc.p + vec3<f32>(0.0, 0.25 * R, 0.0), R, 0.42, env, f32(i) * 1.7 + f32(g) * 9.1, t));
            }
            let rad = length(pc.e) + pc.v;
            let q = bb * bb - dot(oc, oc) + rad * rad;
            if (q < 0.0 || -bb - sqrt(q) > o.t || -bb + sqrt(q) < 0.0 || walks >= CL_DBV) {
                continue;
            }
            walks = walks + 1;
            let r = cl_pc_r(pc);
            let cu = cl_pc_cuts(g, i, pc.e);
            let vx = cl_vox(oc * r, rd * r, pc.e, pc.v, cu, o.t);
            if (vx.t < o.t) {
                o.t = vx.t;
                hp = pc;
                hv = vx;
                hr = r;
                ho = cu.out;
                hcu = cu;
                found = true;
            }
        }
"""
# (the same loop, each piece's words read from the table where they are wanted: the hit piece's all of them once, after the loop)
CL_PC_NEW = """        // ([cl pieces] and the ball all its pieces, their dust trails and puffs lie in now, which ClPieces works out: a ray that misses it
        // meets none of them)
        let pb = CL_PC_PORT + 32u * g + 16u;
        let pbc = ro - cl_v3(pb);
        let pbr = cl_f(pb + 3u);
        let pbb = dot(pbc, rd);
        let pbq = pbb * pbb - dot(pbc, pbc) + pbr * pbr;
        if (pbq < 0.0 || -pbb + sqrt(pbq) < 0.0 || -pbb - sqrt(pbq) > tmax) {
            continue;
        }
        for (var i = 0u; i < CL_DBN; i = i + 1u) {
            // ([cl pieces] piece i's cl_pc at this frame's clock, from the table: ClPieces; its words the loop always wants read at once)
            let pq = CL_PC_PORT + CL_NG * 32u + (CL_DBN * g + i) * 32u;
            let pc_age = cl_f(pq + 3u);
            let pc_p = cl_v3(pq);
            let pc_tl = cl_f(pq + 4u);
            let pc_L = cl_f(pq + 5u);
            let pc_rad = cl_f(pq + 6u);
            if (pc_age <= 0.0) {
                continue;
            }
            let oc = ro - pc_p;
            let bb = dot(oc, rd);
            // (its dust: a thin trail behind what is flying, a low puff where a big or mid one comes down)
            if (pc_age < pc_tl) {
                let back = min(pc_age, 0.45);
                let pa = pc_p - cl_v3(pq + 8u) * back - vec3<f32>(0.0, 0.5 * CL_DBG * back * back, 0.0);
                let rs = ray_seg(rd, pa - ro, pc_p - ro);
                let w = 0.3 * pc_L + 0.8 + 2.5 * (1.0 - rs.z);
                if (rs.x < 2.5 * w && rs.y < tmax) {
                    tr = tr * (1.0 - 0.3 * exp(-rs.x * rs.x / (w * w)) * rs.z * smoothstep(0.0, 0.3, pc_age));
                }
            } else if (i < 16u && pc_age - pc_tl < 4.0) {
                let la = pc_age - pc_tl;
                let env = smoothstep(0.0, 0.08, la) * exp(-la * 0.9) * select(0.45, 0.75, i < 4u);
                let R = pc_L * (0.7 + 1.3 * (1.0 - exp(-la * 2.2)));
                tr = tr * (1.0 - cl_puff(ro, rd, tmax, pc_p + vec3<f32>(0.0, 0.25 * R, 0.0), R, 0.42, env, f32(i) * 1.7 + f32(g) * 9.1, t));
            }
            let rad = pc_rad;
            let q = bb * bb - dot(oc, oc) + rad * rad;
            if (q < 0.0 || -bb - sqrt(q) > o.t || -bb + sqrt(q) < 0.0 || walks >= CL_DBV) {
                continue;
            }
            walks = walks + 1;
            let pc_e = cl_v3(pq + 12u);
            let r = mat3x3<f32>(cl_v3(pq + 16u), cl_v3(pq + 20u), cl_v3(pq + 24u));
            let cu = cl_pc_cuts(g, i, pc_e);
            let vx = cl_vox(oc * r, rd * r, pc_e, cl_f(pq + 11u), cu, o.t);
            if (vx.t < o.t) {
                o.t = vx.t;
                hq = pq;
                hv = vx;
                hr = r;
                ho = cu.out;
                hcu = cu;
                found = true;
            }
        }
"""
CL_PC_REPLACE = [
    ("    var found = false;\n    var walks = 0;\n", "    var found = false;\n    var hq = 0u;\n    var walks = 0;\n"),
    ("    o.dust = 1.0 - tr;\n    if (found) {\n", "    o.dust = 1.0 - tr;\n    if (found) {\n        hp = cl_pc_at(hq);\n"),
]
CL_PC_NOW = """// (the port: cl_bsrc and cl_pc at this frame's clock, from the table, where dev.orbital.colossi.ClPieces writes them each frame: from
// word CL_PC_PORT 32 words a giant (hp, hs; hr's middle column; the shoulders; the ball its pieces lie in), then 32 a piece (p, age,
// tl, L, rad; vel, v; e, mesh; cl_pc_r's three columns))
const CL_PC_PORT: u32 = 258048u;
fn cl_bs_now(g: u32) -> ClBs {
    var o: ClBs;
    let q = CL_PC_PORT + 32u * g;
    o.hp = cl_v3(q);
    o.hs = cl_f(q + 3u);
    o.hr = mat3x3<f32>(vec3<f32>(0.0), cl_v3(q + 4u), vec3<f32>(0.0));
    o.s[0] = cl_v3(q + 8u);
    o.s[1] = cl_v3(q + 12u);
    return o;
}
fn cl_pc_at(q: u32) -> ClPc {
    var o: ClPc;
    o.p = cl_v3(q);
    o.age = cl_f(q + 3u);
    o.tl = cl_f(q + 4u);
    o.L = cl_f(q + 5u);
    o.vel = cl_v3(q + 8u);
    o.v = cl_f(q + 11u);
    o.e = cl_v3(q + 12u);
    o.mesh = mod_data[q + 15u];
    o.r0 = mat3x3<f32>(cl_v3(q + 16u), cl_v3(q + 20u), cl_v3(q + 24u));
    return o;
}
"""


def _span(s, head):
    """The text of the function (or struct) that starts at `head`: its one line, or up to its closing brace at a line's start."""
    a = s.index(head)
    line = s[a:s.index("\n", a) + 1]
    if line.rstrip().endswith("}"):
        return a, a + len(line)
    return a, s.index("\n}\n", a) + 3


def cl_pieces(s):
    """The Colossi's burst made to read each giant's hammer and arms (cl_bsrc) and each piece's flight (cl_pc, cl_pc_r) from the table,
    where ClPieces writes them each frame, instead of working them out at every pixel: cl_debris called cl_pc for every one of the 5
    giants' 40 pieces (three hashes, a ballistic solve, the land it comes down on) and cl_bsrc for each giant, and cl_bsmoke and cl_flash
    called cl_bsrc again; none of it depends on the pixel (~23 of the half-size stage's 43 ms at 26 s in the playtest set-up). The same values,
    from the same words; the rest of cl_debris as it was (java/docs/round-2026-12-01-port/colossi-perf.md)."""
    import hashlib
    for head, sha in CL_PC_SHA.items():
        assert s.count(head) == 1, "the Colossi's " + head + " is not as cl_pieces expects"
        a, b = _span(s, head)
        h = hashlib.sha256(s[a:b].encode()).hexdigest()[:8]
        assert h == sha, "the Colossi's " + head + " is not as cl_pieces expects (" + h + ")"
    for c in CL_PC_CONSTS:
        assert ("\n" + c) in s, "the Colossi's " + c + " is not as cl_pieces expects"
    a, b = _span(s, "fn cl_debris(")
    body = s[a:b]
    assert body.count(CL_PC_OLD) == 1, "cl_pieces: cl_debris's loop is not as expected"
    body = body.replace(CL_PC_OLD, CL_PC_NEW)
    for old, new in CL_PC_REPLACE:
        assert body.count(old) == 1, "cl_pieces: a piece of cl_debris is not as expected"
        body = body.replace(old, new)
    s = s[:a] + CL_PC_NOW + body + s[b:]
    # (cl_bsmoke's and cl_flash's: they read the hammer's head (hp, hr's middle column, hs) and the shoulders only)
    for head in ("fn cl_bsmoke(", "fn cl_flash("):
        a, b = _span(s, head)
        body = s[a:b]
        assert body.count("let bs = cl_bsrc(g);") == 1
        body = body.replace("let bs = cl_bsrc(g);", "let bs = cl_bs_now(g);")
        used = set(re.findall(r"\bbs\.(\w+(?:\[\d\])?)", body))
        assert used <= {"hp", "hr[1]", "hs", "s[0]", "s[1]"}, "cl_pieces: " + head + " reads more of cl_bsrc: " + str(used)
        s = s[:a] + body + s[b:]
    assert "= cl_bsrc(" not in s and "cl_pc(g, i" not in s
    return s
# ==== [end cl pieces] ====


# ==== [st tables] the Black Hole's and the Meteor Storm's own passes, their pieces and meteors read from a table of the client's ====
# The five lasers of strike.wgsl share one pass (fs_main picks by the laser); the Black Hole and the Meteor Storm get a pass each here,
# its fs_main calling only its own function (the same code: what fs_main runs for that laser), and a table the client writes (they
# have no table of the server's): the Black Hole's 160 pieces of debris (debris_piece: two hashes, a fall, a slingshot, its tides, at
# every pixel for every piece) worked out once a frame (dev.orbital.blackhole.BhDebris) in ten groups of sixteen, each group with the
# ball its live pieces' own balls lie in (a ray that misses it meets none of them); the Meteor Storm's 72 meteors' where, when, kind and
# way in (met_where, met_class, met_dir: up to a dozen hashes, sines and a square root each, three or four times a meteor at every
# pixel) once a strike, and its flicker (a value noise of the clock: four hashes) once a frame (dev.orbital.meteor.MtRocks). The
# functions copied or replaced must hash to what this was written against.
# (java/docs/round-2026-12-01-port/perframe.md)
ST_SHA = {"fn debris_piece(i": "ea52a1a4", "fn debris_angle(": "9f99d685", "fn debris_r0(": "a9aa6fc3", "fn debris_t(": "5d304405",
          "fn debris_big(": "b81211c9", "fn bh_fall(": "4e5731c9", "fn bh_tide_max(": "ce55e318", "fn met_where(": "bf2b0173",
          "fn met_class(": "f60b1406", "fn met_dir(": "87eeca5f", "fn mh(": "eca08fdd", "fn fh21(": "045e5db8", "fn pcg(x": "e79b35d5", "fn fvnoise(": "d809cc09"}
ST_FS = "@fragment\nfn fs_main(in: StageIn) -> @location(0) vec4<f32> {\n    if (th_is(2.0) > 0.5) {\n        return singularity(in);\n    }\n"
BH_LOOP_OLD = """        for (var i = 0; i < DEBRIS; i = i + 1) {
            let pc = debris_piece(i, ft, seed, cam, tgt, H, n, rs);
            if (pc.alive < 0.01) {
                continue;
            }
"""
BH_LOOP_NEW = """        // ([st tables] the pieces where BhDebris put them this frame, in ten groups of sixteen: a group whose ball this ray misses has
        // none it meets; in each the live ones, in order)
        for (var g = 0u; g < BH_NG; g = g + 1u) {
        let gb = BH_G + BH_GW * g;
        let gn = mod_data[gb];
        if (gn == 0u) {
            continue;
        }
        let gc = crel + vec3<f32>(bh_w(gb + 1u), bh_w(gb + 2u), bh_w(gb + 3u));
        if (length(gc - rd * dot(gc, rd)) > bh_w(gb + 4u)) {
            continue;
        }
        for (var j = 0u; j < gn; j = j + 1u) {
            let i = i32(mod_data[gb + 5u + j]);
            let pc = bh_piece_at(i, crel);
            if (pc.alive < 0.01) {
                continue;
            }
"""
BH_LOOP_END = ("            dcol = cc;\n        }\n        if (found) {", "            dcol = cc;\n        }\n        }\n        if (found) {")
BH_NOW = """// ([st tables] the Black Hole's pieces this frame, as BhDebris wrote them from word BH_PC, sixteen words a piece: c from the target
// (the pass adds the target's offset from the camera), u, k, glow, alive, tide, r; the groups from BH_G, BH_GW words each: the live
// count, the ball's middle from the target and its radius, the live pieces' numbers)
const BH_NG: u32 = 10u;
const BH_G: u32 = 16u;
const BH_GW: u32 = 24u;
const BH_PC: u32 = 256u;
fn bh_w(i: u32) -> f32 {
    return bitcast<f32>(mod_data[i]);
}
fn bh_piece_at(i: i32, crel: vec3<f32>) -> Piece {
    let b = BH_PC + 16u * u32(i);
    var pc: Piece;
    pc.c = crel + vec3<f32>(bh_w(b), bh_w(b + 1u), bh_w(b + 2u));
    pc.u = vec3<f32>(bh_w(b + 3u), bh_w(b + 4u), bh_w(b + 5u));
    pc.k = bh_w(b + 6u);
    pc.glow = bh_w(b + 7u);
    pc.alive = bh_w(b + 8u);
    pc.tide = vec4<f32>(bh_w(b + 9u), bh_w(b + 10u), bh_w(b + 11u), bh_w(b + 12u));
    pc.r = bh_w(b + 13u);
    return pc;
}
"""
MT_NOW = """// ([st tables] the Meteor Storm's meteors, as MtRocks wrote them once a strike from word MT_ROCKS, eight words a meteor (meteor i,
// i from 0; the big one's way in at -1, its eight words first): x, z off the target and when (met_where), its kind (met_class, as a
// float), its way in (met_dir with the storm's elevation and spread: 0.62 and 1; the big one's 0.42 and 0), and its flicker at this
// frame's clock (0.7 + 0.6 fvnoise(time 13, i 7): MtRocks.frame writes it each frame)
const MT_ROCKS: u32 = 16u;
fn mt_w(i: u32) -> f32 {
    return bitcast<f32>(mod_data[i]);
}
fn mt_at(fi: f32) -> u32 {
    return MT_ROCKS + 8u * u32(fi + 1.0);
}
"""
MT_REPLACE = [
    # (the air blasts' haze and the storm: each meteor's when, kind, where and way in from the table)
    ("            let dtm = fire_t - met_t(fi, seed);\n            if (dtm < 0.0 || dtm > 1.1) {\n                continue;\n            }\n"
     "            let fc = f32(met_class(fi, seed));\n            let off = met_off(fi, seed);\n",
     "            let dtm = fire_t - mt_w(mt_at(fi) + 2u);\n            if (dtm < 0.0 || dtm > 1.1) {\n                continue;\n            }\n"
     "            let fc = mt_w(mt_at(fi) + 3u);\n            let off = vec2<f32>(mt_w(mt_at(fi)), mt_w(mt_at(fi) + 1u));\n"),
    ("        let dtm = fire_t - met_t(fi, seed);                     // 0 at its impact\n",
     "        let dtm = fire_t - mt_w(mt_at(fi) + 2u);                // 0 at its impact\n"),
    ("        let cls = met_class(fi, seed);\n        let fc = f32(cls);\n        let off = met_off(fi, seed);\n",
     "        let cls = i32(mt_w(mt_at(fi) + 3u));\n        let fc = f32(cls);\n        let off = vec2<f32>(mt_w(mt_at(fi)), mt_w(mt_at(fi) + 1u));\n"),
    ("        let u = met_dir(fi, seed, 0.62, 1.0);\n", "        let u = vec3<f32>(mt_w(mt_at(fi) + 4u), mt_w(mt_at(fi) + 5u), mt_w(mt_at(fi) + 6u));\n"),
    ("    let ub = met_dir(-1.0, seed, 0.42, 0.0);\n", "    let ub = vec3<f32>(mt_w(mt_at(-1.0) + 4u), mt_w(mt_at(-1.0) + 5u), mt_w(mt_at(-1.0) + 6u));\n"),
    # (and its flicker this frame: a value noise of the clock, four hashes a meteor at every pixel)
    ("        let flick = 0.7 + 0.6 * fvnoise(vec2<f32>(time * 13.0, fi * 7.0));\n", "        let flick = mt_w(mt_at(fi) + 7u);\n"),
]


def st_tables(s, name):
    """The Black Hole's or the Meteor Storm's own pass (name "blackhole" or "meteor"): strike.wgsl's fs_main calling only that laser's
    function, its pieces or meteors read from the table the client writes (BhDebris, MtRocks) instead of worked out at every pixel."""
    import hashlib
    for head, sha in ST_SHA.items():
        assert s.count(head) == 1, "strike.wgsl's " + head + " is not as st_tables expects"
        a, b = _span(s, head)
        h = hashlib.sha256(s[a:b].encode()).hexdigest()[:8]
        assert h == sha, "strike.wgsl's " + head + " is not as st_tables expects (" + h + ")"
    assert s.count(ST_FS) == 1, "strike.wgsl's fs_main is not as st_tables expects"
    own = "singularity" if name == "blackhole" else "meteor_storm"
    a, b = _span(s, "fn fs_main(")
    s = s[:a] + "fn fs_main(in: StageIn) -> @location(0) vec4<f32> {\n    // ([st tables] this laser's own pass: what strike.wgsl's fs_main runs for it)\n    return " + own + "(in);\n}\n" + s[b:]
    if name == "blackhole":
        a, b = _span(s, "fn singularity(")
        body = s[a:b]
        for old, new in ((BH_LOOP_OLD, BH_LOOP_NEW), BH_LOOP_END):
            assert body.count(old) == 1, "st_tables: the Black Hole's debris loop is not as expected"
            body = body.replace(old, new)
        s = s[:a] + BH_NOW + body + s[b:]
    else:
        a, b = _span(s, "fn meteor_storm(")
        body = s[a:b]
        for old, new in MT_REPLACE:
            assert body.count(old) == 1, "st_tables: a piece of meteor_storm is not as expected: " + old[:60]
            body = body.replace(old, new)
        assert "met_t(" not in body and "met_class(" not in body and "met_off(" not in body and "met_dir(" not in body
        s = s[:a] + MT_NOW + body + s[b:]
    return s
# ==== [end st tables] ====


# ==== [vm balls] the Supervolcano's mount: its shards, fountains and boulders looked for only where a ball round them meets the ray ====
# vm_shards, vm_founts and vm_rocks went through every one of their 56, 44 and 40 objects at every pixel, reading eight to sixteen table
# words each and working out where it is, before the test that finds the ray nowhere near it, though where each is does not depend on the
# pixel. The client (dev.orbital.supervolcano.VmBalls, once a frame) puts each kind's live objects in groups by bearing from the vent and
# writes, past the strike's table, a ball round each kind and round each group (every object's own reach in it: a shard's sphere, a
# fountain's sheet, a boulder and its dust's trail out to four widths) and which objects each group holds. A pixel whose ray misses a
# group's ball looks at none of that group's objects: the loops run as before, in the same order, over the objects of the groups it meets
# (the original's own tests then pass or fail exactly as before). Where the client cannot bound them (the shards once thrown, the table not
# written) every object is looked at, as before. The functions changed must hash to what this was written against.
# (java/docs/round-2026-12-01-port/last.md)
VMB_SHA = {"fn vm_shards(": "96f1293c", "fn vm_founts(": "e04a0158", "fn vm_rocks(": "158d638c", "fn vm_rock_at(": "cc51a1ef",
           "fn vm_hgt(": "a338ed99", "fn vm_set(": "cd4caa32"}
VMB_NOW = """// ([vm balls] the mount's objects' balls this frame, as VmBalls wrote them past the table: from word VMB its mark, then for the shards, the
// fountains and the boulders in turn VMB_KW words: the ball round all of that kind's live ones (from the vent; a radius under 0: look at
// every one), then VMB_NG groups of six words: its ball and which objects it holds (two words, a bit an object))
const VMB: u32 = 249856u;
const VMB_NG: u32 = 12u;
const VMB_KW: u32 = 76u;
const VMB_SH: u32 = 249860u;
const VMB_FO: u32 = 249936u;
const VMB_BO: u32 = 250012u;
const VMB_END: u32 = 250088u;
fn vm_balls(k: u32, o: vec3<f32>, rd: vec3<f32>) -> vec2<u32> {
    if (arrayLength(&mod_data) < VMB_END || mod_data[VMB] != 0x564d4231u) {
        return vec2<u32>(0xffffffffu);
    }
    let r0 = vm_w(k + 3u);
    if (r0 < 0.0) {
        return vec2<u32>(0xffffffffu);
    }
    let oc0 = vec3<f32>(vm_w(k), vm_w(k + 1u), vm_w(k + 2u)) - o;
    let tc0 = dot(oc0, rd);
    if (dot(oc0, oc0) - tc0 * tc0 > r0 * r0 || tc0 + r0 < 0.0) {
        return vec2<u32>(0u);
    }
    var m = vec2<u32>(0u);
    for (var g = 0u; g < VMB_NG; g = g + 1u) {
        let b = k + 4u + 6u * g;
        let mk = vec2<u32>(mod_data[b + 4u], mod_data[b + 5u]);
        if (mk.x == 0u && mk.y == 0u) {
            continue;
        }
        let r = vm_w(b + 3u);
        let oc = vec3<f32>(vm_w(b), vm_w(b + 1u), vm_w(b + 2u)) - o;
        let tc = dot(oc, rd);
        if (dot(oc, oc) - tc * tc <= r * r && tc + r >= 0.0) {
            m = m | mk;
        }
    }
    return m;
}
fn vm_bit(m: vec2<u32>, i: u32) -> bool {
    return ((select(m.x, m.y, i >= 32u) >> (i & 31u)) & 1u) != 0u;
}
"""
VMB_REPLACE = {
    "fn vm_shards(": [
        ("    var best = tmax;\n    for (var i = 0u; i < VM_SHARDS; i = i + 1u) {\n",
         "    var best = tmax;\n    let vmb = vm_balls(VMB_SH, o, rd);\n    if (vmb.x == 0u && vmb.y == 0u) {\n        return r;\n    }\n"
         "    for (var i = 0u; i < VM_SHARDS; i = i + 1u) {\n        if (!vm_bit(vmb, i)) {\n            continue;\n        }\n")],
    "fn vm_founts(": [
        ("    for (var i = 0u; i < VM_FOUNTS; i = i + 1u) {\n",
         "    let vmb = vm_balls(VMB_FO, -C, rd);\n    if (vmb.x == 0u && vmb.y == 0u) {\n        return sum;\n    }\n"
         "    for (var i = 0u; i < VM_FOUNTS; i = i + 1u) {\n        if (!vm_bit(vmb, i)) {\n            continue;\n        }\n")],
    "fn vm_rocks(": [
        ("    for (var i = 0u; i < VM_BOULDS; i = i + 1u) {\n",
         "    let vmb = vm_balls(VMB_BO, -C, rd);\n    if (vmb.x == 0u && vmb.y == 0u) {\n        return col;\n    }\n"
         "    for (var i = 0u; i < VM_BOULDS; i = i + 1u) {\n        if (!vm_bit(vmb, i)) {\n            continue;\n        }\n")],
}


def vm_balls(s):
    """The Supervolcano's passes: vm_shards, vm_founts and vm_rocks look only at the objects of the groups whose ball the ray meets."""
    import hashlib
    for head, sha in VMB_SHA.items():
        assert s.count(head) == 1, "the mount's " + head + " is not as vm_balls expects"
        a, b = _span(s, head)
        h = hashlib.sha256(s[a:b].encode()).hexdigest()[:8]
        assert h == sha, "the mount's " + head + " is not as vm_balls expects (" + h + ")"
    for head, reps in VMB_REPLACE.items():
        a, b = _span(s, head)
        body = s[a:b]
        for old, new in reps:
            assert body.count(old) == 1, "vm_balls: " + head + "'s loop is not as expected"
            body = body.replace(old, new)
        s = s[:a] + body + s[b:]
    a, _ = _span(s, "fn vm_shards(")
    return s[:a] + VMB_NOW + s[a:]
# ==== [end vm balls] ====





# ==== [lite] look-similar stages behind `/orbital lite LASER on` (off by default: the passes above are untouched by it) ====
# The owner (2026-12-01): a change to the laser itself is allowed if it still looks similar, each behind its own switch, off until he has
# seen it side by side. Each makes extra files (NAME_lite*.fsh or a new half-size stage); StrikeShader draws them only while that
# laser's lite switch is on. java/docs/round-2026-12-01-port/lite.md.
def _between(s, a, b, start=0):
    """The text of s from anchor a (included) to anchor b (excluded), each found once from `start` on."""
    i = s.index(a, start)
    j = s.index(b, i)
    return s[i:j]


CB_A = {
    "fn": "fn crystal_bloom(in: StageIn) -> vec4<f32> {\n    let uv = in.uv;\n",
    "scene": "    // ---- the scene ------------------------------------------------------------\n    let d = depth_at(uv2);\n",
    "spires": "    // ---- the spires: solid,",
    "shade": "    if (best >= 0) {\n        var c = cb_crystal(best, seed, time, crel);\n",
    "glint": "    add = add + near_glint * vec3<f32>(0.7, 0.6, 1.0) * k;\n",
    "prism": "    // ---- prism light: the spires splitting",
    "aurora": "    // an aurora over it as the hum builds",
    "rocks": "    // ---- what the first shards throw up as they break the ground",
    "dust": "    // ---- the dust they throw up as they come up",
    "mix": "        if (sum_a > 1.0e-4) {\n            let dc = sum_c / sum_a * (1.0 - Tall);\n            col = col * Tall + dc * k + col * (1.0 - k) * (1.0 - Tall);\n            add = add * mix(1.0, Tall, 0.85);\n        }\n",
    "shards": "    // ---- shards breaking off them as they resonate",
    "main": "@fragment\nfn fs_main(in: StageIn) -> @location(0) vec4<f32> {\n    return crystal_bloom(in);\n}\n",
}
CB_HALF_TAIL = """
// [half stage] (the port's, behind `/orbital lite crystalbloom on`: tools/build_shader.py's cb_half; Horizon's pass has none)
@group(0) @binding(6) var half_picture: texture_2d<f32>;
@group(0) @binding(7) var half_extra: texture_2d<f32>;

struct CbHalf {
    @location(0) c: vec4<f32>,
    @location(1) e: vec4<f32>,
}
struct CbUp {
    c: vec4<f32>,
    e: vec4<f32>,
}
// The half-size stage at this pixel (whose ray goes `len` blocks, to the land or a spire): the four nearest of its pixels, each weighed
// by how near it is and by how near the depth it was marched to is to this pixel's (a joint bilateral upsample, as the Payload's
// pl_up); if none is, the nearest in depth of the four by four round it. c: the dust (premultiplied colour, transmittance); e.yzw the
// prism light.
fn cb_up(pos: vec2<f32>, len: f32) -> CbUp {
    let hs = vec2<i32>(textureDimensions(half_picture));
    let h = floor(pos) * 0.5 - 0.25;
    let i0 = vec2<i32>(floor(h));
    let f = h - floor(h);
    let lp = min(len, 6.0e4);
    var acc = vec4<f32>(0.0);
    var acce = vec3<f32>(0.0);
    var sw = 0.0;
    var near_dz = 1.0e9;
    var near_c = vec4<f32>(0.0, 0.0, 0.0, 1.0);
    var near_e = vec3<f32>(0.0);
    for (var k = 0; k < 4; k = k + 1) {
        let o = vec2<i32>(k & 1, k >> 1u);
        let q = clamp(i0 + o, vec2<i32>(0), hs - vec2<i32>(1));
        let c = textureLoad(half_picture, q, 0);
        let e = textureLoad(half_extra, q, 0);
        let bw = select(1.0 - f.x, f.x, o.x == 1) * select(1.0 - f.y, f.y, o.y == 1);
        let dz = abs(e.x - lp) / max(lp, 1.0);
        let w = bw * exp(-dz * 24.0);
        acc = acc + c * w;
        acce = acce + e.yzw * w;
        sw = sw + w;
        if (dz < near_dz) {
            near_dz = dz;
            near_c = c;
            near_e = e.yzw;
        }
    }
    if (sw < 1.0e-3) {
        for (var k = 0; k < 16; k = k + 1) {
            let q = clamp(i0 + vec2<i32>((k & 3) - 1, (k >> 2u) - 1), vec2<i32>(0), hs - vec2<i32>(1));
            let e = textureLoad(half_extra, q, 0);
            let dz = abs(e.x - lp) / max(lp, 1.0);
            if (dz < near_dz) {
                near_dz = dz;
                near_c = textureLoad(half_picture, q, 0);
                near_e = e.yzw;
            }
        }
        return CbUp(near_c, vec4<f32>(lp, near_e));
    }
    return CbUp(acc / sw, vec4<f32>(lp, acce / sw));
}

@fragment
fn fs_half(in: StageIn) -> CbHalf {
    return cb_half_stage(in);
}

@fragment
fn fs_join(in: StageIn) -> @location(0) vec4<f32> {
    return crystal_bloom(in);
}
// [end half stage]
"""


# The smoke lasers' lite stages: fewer march steps in their smoke and dust (each march already starts at a jittered point, new each
# frame, so fewer steps show as a little more grain, not as bands). Each entry: the stages made again with these replacements of the
# laser's own WGSL (each found exactly once), as NAME_lite_half(.fsh, NAME_lite_halfin with a split stage) and/or NAME_lite_join;
# the other stage is the laser's usual one. The numbers and what they change: java/docs/round-2026-12-01-port/lite.md.
LITE = {
    # (none kept so far. Tried in the round of 2026-12-01: the Colossi's smoke at ~0.6 of its steps (cl_gc, cl_plumes, cl_blast,
    # cl_bsmoke) bought 1.5-2 ms of its 20-43 ms half-size stage, which goes mostly to its burst's debris (cl_debris: every piece's
    # flight worked out at every pixel, ~23 ms at 26 s) and the giants; the World Eater's dust at 0.6 and 0.4 of its detail bought
    # 1-1.6 ms of ~12.5. Neither worth a change to the look: java/docs/round-2026-12-01-port/lite.md)
}


def lite_source(name, src):
    """The laser's WGSL with its [lite] replacements (LITE), each found exactly once."""
    for old, new in LITE[name]["reps"]:
        assert src.count(old) == 1, "[lite] " + name + ": not found once: " + old[:80]
        src = src.replace(old, new)
    return src


def cb_half(s, stage):
    """[lite] The Crystal Bloom with a QUALITY FAST half-size stage (Horizon's has none; the port's, look-similar, behind its switch):
    fs_half (cb_half_stage) draws at half the width and height the soft parts that cost most: the spires' prism light across the sky
    and the dust they throw up (each up to the land or the nearest spire: the stage finds the spires' depth too, without
    shading them), marched to alternately the nearest and the farthest depth of each two by two pixels, as the Payload's. fs_join is
    crystal_bloom itself with those two parts read from the half-size pictures (cb_up, a joint bilateral upsample against its own
    distance, the land or the spire it hit) and laid in where each was: the same order, the same blend. The sharp parts (the spires,
    the land's cracks and light, the shards, the pieces, the glitter, the flash) stay at full size in the join, as they were, and so
    does the aurora: marched in ten jittered steps, at half size its dither showed coarse in the sky."""
    a = s.index(CB_A["fn"])
    b = s.index("\n}\n", a) + 3
    body = s[a:b]
    for key, anchor in CB_A.items():
        if key != "main":
            assert body.count(anchor) == 1, "cb_half: the Crystal Bloom's " + key + " is not as expected"
    assert s.count(CB_A["main"]) == 1, "cb_half: the Crystal Bloom's fs_main is not as expected"
    # -- the half-size stage: the set-up and the scene (at the middle of its two by two pixels, their depth alternately the nearest
    # and the farthest), the heave and the spires' hit (their depth: whatever is nearer than the land), then the three soft parts
    pre = body[len(CB_A["fn"]):body.index(CB_A["scene"])]
    depth = """    // ---- the scene ------------------------------------------------------------
    // (the two by two of the picture's pixels this one stands for, at its middle, their depth alternately the nearest and the
    // farthest (shifted as the pass shifts them), so at an edge both sides are marched and the join finds the one it matches)
    let cb_o = uv2 - uv;
    let cb_q1 = min(cb_q + vec2<i32>(1), vec2<i32>(frame.resolution.xy) - vec2<i32>(1));
    let cb_d0 = depth_at((vec2<f32>(cb_q) + 0.5) * frame.resolution.zw + cb_o);
    let cb_d1 = depth_at((vec2<f32>(f32(cb_q1.x), f32(cb_q.y)) + 0.5) * frame.resolution.zw + cb_o);
    let cb_d2 = depth_at((vec2<f32>(f32(cb_q.x), f32(cb_q1.y)) + 0.5) * frame.resolution.zw + cb_o);
    let cb_d3 = depth_at((vec2<f32>(cb_q1) + 0.5) * frame.resolution.zw + cb_o);
    let cb_hq = vec2<i32>(floor(in.position.xy));
    let d = select(min(min(cb_d0, cb_d1), min(cb_d2, cb_d3)), max(max(cb_d0, cb_d1), max(cb_d2, cb_d3)), ((cb_hq.x + cb_hq.y) & 1) == 0);
"""
    scene = body[body.index(CB_A["scene"]) + len(CB_A["scene"]):body.index(CB_A["shade"])]
    hit = "    if (best >= 0) {\n        scene_len = best_t;\n        sky = false;\n        cloud = false;\n        solid = true;\n    }\n    var soft = vec3<f32>(0.0);\n"
    prism = _between(body, CB_A["prism"], CB_A["aurora"])
    n_soft = prism.count("add = add + ")
    assert n_soft == 2, "cb_half: the prism light's adds are not as expected"
    prism = prism.replace("add = add + ", "soft = soft + ")
    dust = _between(body, CB_A["dust"], CB_A["shards"])
    dust = dust.replace(CB_A["mix"], "        if (sum_a > 1.0e-4) {\n            dust = vec4<f32>(sum_c / sum_a * (1.0 - Tall), Tall);\n        }\n")
    half = "fn cb_half_stage(in: StageIn) -> CbHalf {\n" \
        + "    let cb_q = vec2<i32>(floor(in.position.xy)) * 2;\n" \
        + "    let uv = (vec2<f32>(cb_q) + 1.0) * frame.resolution.zw;\n" \
        + pre + depth + scene + hit + prism \
        + "    var dust = vec4<f32>(0.0, 0.0, 0.0, 1.0);\n" + dust \
        + "    return CbHalf(dust, vec4<f32>(min(select(scene_len, 1.0e9, sky), 6.0e4), soft));\n}\n"
    # -- the join: crystal_bloom with the two parts read from the half-size stage, laid in where they were
    join = body.replace(CB_A["glint"], CB_A["glint"] + "    // ([lite] the half-size stage here: up to the land or the spire this pixel's ray met)\n"
                        + "    let cbu = cb_up(in.position.xy, min(select(scene_len, 1.0e9, sky), 6.0e4));\n")
    join = join.replace(_between(join, CB_A["prism"], CB_A["aurora"]),
                        "    // ---- prism light: from the half-size stage ([lite])\n    add = add + cbu.e.yzw;\n\n")
    join = join.replace(_between(join, CB_A["dust"], CB_A["shards"]),
                        "    // ---- the dust: from the half-size stage ([lite]), over the picture as it was laid there\n"
                        + "    col = col * cbu.c.a + cbu.c.rgb * k + col * (1.0 - k) * (1.0 - cbu.c.a);\n"
                        + "    add = add * mix(1.0, cbu.c.a, 0.85);\n\n")
    # (each stage's source holds only its own function: the half-size stage's, or the join's crystal_bloom)
    tail = CB_HALF_TAIL
    if stage == "half":
        s = s[:a] + half + s[b:]
        tail = tail.replace("\n@fragment\nfn fs_join(in: StageIn) -> @location(0) vec4<f32> {\n    return crystal_bloom(in);\n}\n", "")
    else:
        s = s[:a] + join + s[b:]
        tail = tail.replace("\n@fragment\nfn fs_half(in: StageIn) -> CbHalf {\n    return cb_half_stage(in);\n}\n", "")
    assert tail != CB_HALF_TAIL
    return s.replace(CB_A["main"], "") + tail


# ==== [atlas] the game's block textures for the passes that draw blocks (one block: the atlas agent's) ====
# The passes that sample the fork's block sprite arrays (bindings 8 and 9: every texture a whole layer of a texture array). The port
# hands them Minecraft's own block atlas instead (one 2D texture, its sprites at rectangles in it) and a table of those rectangles:
# binding 8 is the atlas (sampled with the atlas's own sampler, as the terrain is), binding 10 a 1024-wide RGBA32F texture whose texel
# `layer` (from 1) is that sprite's (u0, v0, u1 - u0, v1 - v0) in the atlas and whose texel 0 holds the atlas's mip levels in x.
# client/BlockAtlas numbers the sprites and fills the words that name them (bk_words' faces, the Convergence's CV_SPR) on the client.
# ORBITAL_NO_ATLAS=1 in the environment builds them as before (average colours only), for comparing.
ATLAS = set() if __import__("os").environ.get("ORBITAL_NO_ATLAS") else {"hurricane", "tsunami", "skybreak", "convergence", "worldeater", "unloading"}
ATLAS_DECLS = NL.join([
    "@group(0) @binding(8) var block_sprites: texture_2d<f32>;",
    "@group(0) @binding(9) var block_sampler: sampler;",
    "@group(0) @binding(10) var block_rects: texture_2d<f32>;",
    "fn bs_levels() -> u32 { return u32(textureLoad(block_rects, vec2<i32>(0, 0), 0).x); }",
    "fn bs_sample(st: vec2<f32>, layer: i32, lv: f32) -> vec4<f32> {",
    "    let r = textureLoad(block_rects, vec2<i32>(layer & 1023, layer >> 10u), 0);",
    "    return textureSampleLevel(block_sprites, block_sampler, r.xy + st * r.zw, lv);",
    "}",
]) + NL


def atlas_on(name):
    return re.sub(r"_(lite_)?(half|halfin|join)$", "", name) in ATLAS


def call_args(s, at):
    """The arguments of the call whose opening parenthesis is at `at`, split at its top-level commas, and where it closes."""
    depth, args, start = 0, [], at + 1
    for i in range(at, len(s)):
        c = s[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                args.append(s[start:i].strip())
                return args, i + 1
        elif c == "," and depth == 1:
            args.append(s[start:i].strip())
            start = i + 1
    raise AssertionError("unclosed call")


def atlas_wgsl(name, wgsl):
    """The sprite arrays as the atlas: their two bindings become the atlas, its sampler and the sprites' rectangles; each
    `textureSampleLevel(block_sprites, block_sampler, st, layer, lv)` samples `st` within that sprite's rectangle (bs_sample), and
    `textureNumLevels(block_sprites)` is the atlas's mip levels from the table (textureQueryLevels is past GLSL 3.30)."""
    if not atlas_on(name):
        return wgsl
    wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
    assert n_sp == 2, "the block sprite bindings are not as expected"
    n = 0
    while True:
        at = wgsl.find("textureSampleLevel(block_sprites,")
        if at < 0:
            break
        args, end = call_args(wgsl, at + len("textureSampleLevel"))
        assert len(args) == 5 and args[:2] == ["block_sprites", "block_sampler"], args
        wgsl = wgsl[:at] + "bs_sample(" + ", ".join(args[2:]) + ")" + wgsl[end:]
        n += 1
    n_lv = wgsl.count("textureNumLevels(block_sprites)")
    wgsl = wgsl.replace("textureNumLevels(block_sprites)", "bs_levels()")
    assert n >= 1 and "fn bs_" not in wgsl
    assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
    # (before the first function: after the prelude's own bindings)
    at = wgsl.index(NL + "fn ")
    wgsl = wgsl[:at + 1] + ATLAS_DECLS + wgsl[at + 1:]
    print(name + ": the block atlas for " + str(n) + " sprite samples and " + str(n_lv) + " mip counts")
    return atlas_lighter(name, wgsl)


def atlas_lighter(name, w):
    """The textured faces cost the driver's compiler for every place they are inlined (it inlines every call): where a pass looks up
    the same face's texture in several places, it is looked up in one (the same arithmetic, the same picture)."""
    base = re.sub(r"_(lite_)?(half|halfin|join)$", "", name)

    def rep(a, b):
        nonlocal w
        assert w.count(a) == 1, (name, a[:80], w.count(a))
        w = w.replace(a, b)
    if base == "worldeater" and "fn we_body_colour(" in w:
        # (the body's colour looked its block's texture up three times: once for the outside, once in each of the two calls of the
        # inside's colour; all three the same face at the same mip level, so it is looked up once and handed to the inside's)
        rep("fn wb_inside_colour(h: WeHit, rd: vec3<f32>, t: f32) -> vec3<f32> {\n    let tx = wb_tex(h.blk, h.face, h.uv, wb_lod(h.d));\n",
            "fn wb_inside_colour(h: WeHit, rd: vec3<f32>, t: f32, tx: vec4<f32>) -> vec3<f32> {\n")
        rep("fn we_body_colour(hit: WeHit, rd: vec3<f32>, sun: vec3<f32>, t: f32) -> vec3<f32> {\n    if (hit.inside > 0.999) {\n        return wb_inside_colour(hit, rd, t);\n    }\n",
            "fn we_body_colour(hit: WeHit, rd: vec3<f32>, sun: vec3<f32>, t: f32) -> vec3<f32> {\n    let tx = wb_tex(hit.blk, hit.face, hit.uv, wb_lod(hit.d));\n"
            "    var ins = vec3<f32>(0.0);\n    if (hit.inside > 0.001) {\n        ins = wb_inside_colour(hit, rd, t, tx);\n    }\n"
            "    if (hit.inside > 0.999) {\n        return ins;\n    }\n")
        rep("    let lod = wb_lod(hit.d);\n    let tx = wb_tex(hit.blk, hit.face, hit.uv, lod);\n", "")
        rep("        return mix(co, wb_inside_colour(hit, rd, t), hit.inside);", "        return mix(co, ins, hit.inside);")
        assert "wb_inside_colour(hit, rd, t)" not in w
        print(name + ": the body's texture looked up once in we_body_colour")
    if base == "worldeater" and "fn wep_draw(" in w:
        # (a thrown lump's block (wef_vox_col) and a clod's or slab's (wef_face) were each looked up in their own call, both in
        # wep_draw, which the pieces' search builds in three times: now each branch picks its block, uv and mip level from those
        # functions' own code, the texture is looked up once, and each branch's stand-in is drawn where there is none)
        def body(fn):
            a = w.index(fn)
            return w[a:w.index("\n}\n", a) + 3]
        vox, face = body("fn wef_vox_col("), body("fn wef_face(")
        cut = "    return wef_block_col(bk, fract(lp) - 0.5, n, vec3<f32>(1.0), t, select(k, 4, k == 6), f32(id % 37u));\n}\n"
        assert vox.endswith(cut)
        vox_b = vox.replace("fn wef_vox_col(", "fn wef_vox_b(", 1).replace(") -> vec3<f32> {", ") -> u32 {", 1)[:-len(cut)] + "    return bk;\n}\n"
        mid = "    // (a clod is one block, its texture across the whole of it; a slab is blocks, one a unit)\n"
        tail = "    if (c.x >= 0.0) {\n        return c;\n    }\n"
        assert face.count(mid) == 1 and face.count(tail) == 1
        head = face[:face.index(mid)]
        face_b = head.replace("fn wef_face(", "fn wef_face_b(", 1).replace(") -> vec3<f32> {", ") -> u32 {", 1) + "    return b;\n}\n"
        face_fb = head.replace("fn wef_face(", "fn wef_face_fb(", 1) + face[face.index(tail) + len(tail):]
        rep("fn wef_vox_col(", vox_b + face_b + face_fb + "fn wef_vox_col(")
        rep("""    var tex = vec3<f32>(0.0);
    if (lump) {
        tex = wef_vox_col(wef_ok, hty, lp + vec3<f32>(4.5), bh.yzw, bh.x, id);
    } else {
        tex = wef_face(k2, lp + vec3<f32>(64.0), bh.yzw, e.y + 64.0, fseed, bh.x, e);
    }
""", """    var tex = vec3<f32>(0.0);
    let vlp = fract(lp + vec3<f32>(4.5)) - 0.5;
    let flp = lp + vec3<f32>(64.0);
    var tb = 0u;
    var tf = vec3<f32>(0.0);
    var tl = 0.0;
    if (lump) {
        tb = wef_vox_b(wef_ok, hty, lp + vec3<f32>(4.5), bh.yzw, bh.x, id);
        tf = wef_fuv(vlp, bh.yzw, vec3<f32>(1.0));
        tl = wef_lod(bh.x, 1.0);
    } else {
        tb = wef_face_b(k2, flp, bh.yzw, e.y + 64.0, fseed, bh.x, e);
        tf = select(wef_fuv(fract(flp) - 0.5, bh.yzw, vec3<f32>(1.0)), wef_fuv(flp - 64.0, bh.yzw, 2.0 * e), k2 < 10);
        tl = wef_lod(bh.x, select(1.0, 2.0 * max(e.x, e.z), k2 < 10));
    }
    let tc = wef_btex(tb, u32(tf.x), tf.yz, tl);
    if (tc.x >= 0.0) {
        tex = tc;
    } else if (lump) {
        tex = srgb_to_linear(debris_tex(select(wef_ok, 4, wef_ok == 6), floor(tf.yz * 16.0), bh.y > 0.5, 0.0, f32(id % 37u)));
    } else {
        tex = wef_face_fb(k2, flp, bh.yzw, e.y + 64.0, fseed, bh.x, e);
    }
""")
        print(name + ": a thrown piece's texture looked up once in wep_draw")
    if base == "convergence" and not name.endswith("_join") and "fn cvs_island_col(" in w:
        # (an island's block face: its sprite and uv chosen in each branch, then looked up once, then each branch's own colour; not
        # in the join, which draws no islands and measured heavier with it: 1.41 GB against 1.40)
        rep("""    if (h.part == 4) {
        // (leaves: the cut-out's holes show the crown's shaded inside)
        let lt = cvs_tex(3u, uv, cell, lod);
        let tint = select(CVS_LEAF_MINT, CVS_LEAF_GOLD, (h.isl & 1) == 1);
        alb = lt.rgb * tint * select(0.45, 1.0, lt.a > 0.5);
    } else if ((h.part == 0 && n.y > 0.5) || top_band) {
        // (the Aether's pale mint grass, on the top and as a band down the slab's sides)
        alb = cvs_tex(0u, select(uv, uvw.xz, n.y > 0.5), cell, lod).rgb * CVS_MINT;
    } else {
        // (pale stone, with sand the more toward the bottom, and the odd block of glowing yellow)
        let deep = f32(h.part) / 3.0;
        let quick = hb > 1.0 - (0.18 + 0.5 * deep) || (n.y < -0.5 && h.part == 3 && hb > 0.25);
        let k = select(select(1u, 4u, hb < 0.3), 2u, quick);
        alb = cvs_tex(k, uv, cell, lod).rgb;
        if (k != 2u""", """    let grass = (h.part == 0 && n.y > 0.5) || top_band;
    let deep = f32(h.part) / 3.0;
    let quick = hb > 1.0 - (0.18 + 0.5 * deep) || (n.y < -0.5 && h.part == 3 && hb > 0.25);
    let k = select(select(select(1u, 4u, hb < 0.3), 2u, quick), select(0u, 3u, h.part == 4), h.part == 4 || grass);
    let lt = cvs_tex(k, select(uv, select(uv, uvw.xz, n.y > 0.5), h.part != 4 && grass), cell, lod);
    if (h.part == 4) {
        // (leaves: the cut-out's holes show the crown's shaded inside)
        let tint = select(CVS_LEAF_MINT, CVS_LEAF_GOLD, (h.isl & 1) == 1);
        alb = lt.rgb * tint * select(0.45, 1.0, lt.a > 0.5);
    } else if (grass) {
        // (the Aether's pale mint grass, on the top and as a band down the slab's sides)
        alb = lt.rgb * CVS_MINT;
    } else {
        // (pale stone, with sand the more toward the bottom, and the odd block of glowing yellow)
        alb = lt.rgb;
        if (k != 2u""")
        print(name + ": an island face's texture looked up once in cvs_island_col")
    if base == "hurricane":
        # (a cell's block and, one cell in six, a second one: the same function called once in a loop of one or two turns, so the
        # block's test (its texture's cut-out seen through, hu_see) is built into the pass half as many times)
        rep("""    hu_block_one(rd, C, k, iu, iv, t, St, Sf, seed, h, best);
    if (((h >> 16u) & 255u) < 45u) {
        hu_block_one(rd, C, k, iu, iv, t, St, Sf, seed, pcg(h ^ 0xA511E9B3u), best);
    }
""", """    let n_one = select(1u, 2u, ((h >> 16u) & 255u) < 45u);
    for (var j_one = 0u; j_one < n_one; j_one = j_one + 1u) {
        hu_block_one(rd, C, k, iu, iv, t, St, Sf, seed, select(h, pcg(h ^ 0xA511E9B3u), j_one == 1u), best);
    }
""")
        print(name + ": hu_block's two blocks from one call")
    if name == "skybreak" and "fn lf_block(" in w:
        # (the whole pass only (FULL: 2.92 GB against 2.99 without; its half stage and join measured a little heavier with it)
        # (a block falling off the island or circling it was coloured in its hit test, called from two loops; every hit it returns is
        # the nearest so far (it is handed the nearest as its limit), so it keeps what the colour needs and the nearest is coloured
        # once, after both loops)
        rep("fn lf_block(ro: vec3<f32>,", """var<private> lf_pk: u32;
var<private> lf_pf: u32;
var<private> lf_puv: vec2<f32>;
var<private> lf_plod: f32;
var<private> lf_pnw: vec3<f32>;
fn lf_block(ro: vec3<f32>,""")
        rep("""    let fc = lf_face(k, face, clamp(uv, vec2<f32>(0.0), vec2<f32>(1.0)), lf_lod(tnear / (2.0 * hs)));
    out = LfHit(tnear, lf_lit(fc.rgb, sb_qrot(q, nl), L, sunc, amb), (ro + rd * tnear).y);
    return out;
}""", """    lf_pk = k;
    lf_pf = face;
    lf_puv = clamp(uv, vec2<f32>(0.0), vec2<f32>(1.0));
    lf_plod = lf_lod(tnear / (2.0 * hs));
    lf_pnw = sb_qrot(q, nl);
    out = LfHit(tnear, vec3<f32>(0.0), (ro + rd * tnear).y);
    return out;
}""")
        a = w.index("fn lf_bits(")
        end = "    }\n    return out;\n}\n"
        b = w.index(end, a)
        w = w[:b] + "    }\n    if (out.t < best0) {\n        out.c = lf_lit(lf_face(lf_pk, lf_pf, lf_puv, lf_plod).rgb, lf_pnw, L, sunc, amb);\n    }\n    return out;\n}\n" + w[b + len(end):]
        print(name + ": the falling and circling blocks coloured once (lf_bits)")
    return w
# ==== [end atlas] ====


# (4a) the smoke column's billows (payload.wgsl's PlCol, and the Six Stars' copy of it): their places relative to the column kept as
# floats, where the original packs each into two half-floats (pack2x16float: not in GLSL 3.30)
PACKED_BILLOWS = [
    ("    q: array<vec2<u32>, 18>,", "    q: array<vec4<f32>, 18>,"),
    ("        o.q[i] = vec2<u32>(pack2x16float(q.xy - C.xy), pack2x16float(vec2<f32>(q.z - C.z, q.w)));",
     "        o.q[i] = vec4<f32>(q.xy - C.xy, q.z - C.z, q.w);"),
    ("        let qp = (*col).q[i];\n        let qa = unpack2x16float(qp.x);\n        let qb = unpack2x16float(qp.y);\n"
     "        let q = vec4<f32>(qa, qb);", "        let q = (*col).q[i];"),
]



# (3n) [or puffs] the Orrery's puffs (see the docstring): the three pieces of its WGSL that hold `op_pf`, and what they become
OR_PF_DECL = "var<private> op_pf: array<OpPuff, 14>;"
OR_PF_SET = "    op_pf[i] = OpPuff(vec4<f32>(c, r), vec4<f32>(foot, stalk), sq);\n"
OR_PF_MASS = """fn op_mass(p: vec3<f32>) -> f32 {
    var d = 1.0e5;
    for (var i = 0; i < OP_PUFFS; i++) {
        let c = op_pf[i].c;
        if (c.w < 0.5) {
            continue;
        }
        let sq = op_pf[i].sq;
        var e = (length((p - c.xyz) * vec3<f32>(1.0, 1.0 / sq, 1.0)) - c.w) * sq;
        let f = op_pf[i].f;
        if (f.w > 0.0) {
            // (the stalk: broad at its foot, bowed over the way it leans)
            let u = saturate((p.y - f.y) / max(c.y - f.y, 1.0));
            let ax = f.xz + (c.xz - f.xz) * (u * u);
            e = op_smin(e, max(length(p.xz - ax) - f.w * mix(1.7, 0.8, sqrt(u)), max(f.y - p.y, p.y - c.y)), f.w * 0.6);
        }
        if (i >= OP_BITS) {
            d = min(d, e);
        } else {
            d = op_smin(d, e, 4.5);
        }
    }
    return d;
}"""
def or_puffs(name, wgsl):
    """(3n) The Orrery's puffs as module variables (each program that has them), the same statements for each in the same order."""
    if OR_PF_DECL not in wgsl:
        assert name.endswith("_join"), name + ": the Orrery's puffs are not as expected"
        return wgsl
    for text in (OR_PF_DECL, OR_PF_SET, OR_PF_MASS, "const OP_PUFFS: i32 = 14;", "const OP_BITS: i32 = 11;"):
        assert wgsl.count(text) == 1, name + ": the Orrery's puffs are not as expected: " + text[:50]
    n, bits = 14, 11
    decl = "".join(f"var<private> op_pc{k}: vec4<f32>;\nvar<private> op_pf{k}: vec4<f32>;\nvar<private> op_ps{k}: f32;\n" for k in range(n))
    sset = "    switch (i) {\n" + "".join(f"        case {k}: {{\n            op_pc{k} = vec4<f32>(c, r);\n            op_pf{k} = vec4<f32>(foot, stalk);\n            op_ps{k} = sq;\n        }}\n"
                                          for k in range(n)) + "        default: {}\n    }\n"
    mass = "fn op_mass(p: vec3<f32>) -> f32 {\n    var d = 1.0e5;\n"
    for k in range(n):
        mass += f"""    {{
        let c = op_pc{k};
        if (!(c.w < 0.5)) {{
            let sq = op_ps{k};
            var e = (length((p - c.xyz) * vec3<f32>(1.0, 1.0 / sq, 1.0)) - c.w) * sq;
            let f = op_pf{k};
            if (f.w > 0.0) {{
                let u = saturate((p.y - f.y) / max(c.y - f.y, 1.0));
                let ax = f.xz + (c.xz - f.xz) * (u * u);
                e = op_smin(e, max(length(p.xz - ax) - f.w * mix(1.7, 0.8, sqrt(u)), max(f.y - p.y, p.y - c.y)), f.w * 0.6);
            }}
            {"d = min(d, e);" if k >= bits else "d = op_smin(d, e, 4.5);"}
        }}
    }}
"""
    mass += "    return d;\n}"
    wgsl = wgsl.replace(OR_PF_DECL, decl).replace(OR_PF_SET, sset).replace(OR_PF_MASS, mass)
    print(name + ": the great blow's puffs kept as " + str(n) + " sets of variables")
    return wgsl

# (3o) [or lists] the Orrery's loops over the islands, each given the words OrActive writes to skip what is not on: the old text and
# the new of each (each found once), and the words the shader reads them from
OR_LISTS = [
    ("const OP_N: i32 = 18;\n",
     "const OP_N: i32 = 18;\n// ([or lists]) what the client says the loops below may skip (OrActive: the table past the pass's words; zeros skip nothing)\n"
     "const OP_DER: i32 = 13824;\nfn op_skip(k: i32) -> u32 {\n    return mod_data[OP_DER + k];\n}\n"),
    # the clouds of each landing (the pass's gather)
    ("        for (var i = 1; i < OP_N; i++) {\n            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            if (tau <= 0.0 || tau > 8.5) {\n",
     "        let skip_g = op_skip(0);\n        for (var i = 1; i < OP_N; i++) {\n            if (((skip_g >> u32(i)) & 1u) != 0u) {\n                continue;\n            }\n"
     "            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            if (tau <= 0.0 || tau > 8.5) {\n"),
    # the picture: the ground's dust and light, the burning pieces each landing throws, the flash of each, the sparks
    ("        for (var i = 0; i < OP_N; i++) {\n            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            let big = i == 0;\n            if (tau <= 0.0 || tau > select(9.0, 14.2, big)) {\n",
     "        let skip_d = op_skip(2);\n        for (var i = 0; i < OP_N; i++) {\n            if (((skip_d >> u32(i)) & 1u) != 0u) {\n                continue;\n            }\n"
     "            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            let big = i == 0;\n            if (tau <= 0.0 || tau > select(9.0, 14.2, big)) {\n"),
    ("        for (var i = 0; i < OP_N; i++) {\n            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            let big = i == 0;\n            if (tau <= 0.0 || tau > select(2.5, 4.8, big)) {\n",
     "        let skip_t = op_skip(3);\n        for (var i = 0; i < OP_N; i++) {\n            if (((skip_t >> u32(i)) & 1u) != 0u) {\n                continue;\n            }\n"
     "            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            let big = i == 0;\n            if (tau <= 0.0 || tau > select(2.5, 4.8, big)) {\n"),
    ("        for (var i = 0; i < OP_N; i++) {\n            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            if (tau <= 0.0 || tau > 2.0) {\n",
     "        let skip_f = op_skip(1);\n        for (var i = 0; i < OP_N; i++) {\n            if (((skip_f >> u32(i)) & 1u) != 0u) {\n                continue;\n            }\n"
     "            let l = op_v(148 + 4 * i);\n            let tau = time - l.w;\n            if (tau <= 0.0 || tau > 2.0) {\n"),
    ("    for (var j = 0; j < 12; j++) {\n        let src = op_v(460 + 4 * j);\n        if (src.w <= 0.01) {\n",
     "    let skip_s = op_skip(4);\n    for (var j = 0; j < 12; j++) {\n        if (((skip_s >> u32(j)) & 1u) != 0u) {\n            continue;\n        }\n        let src = op_v(460 + 4 * j);\n        if (src.w <= 0.01) {\n"),
]
def or_lists(name, wgsl):
    """(3o) The Orrery's loops over the islands made to read what OrActive writes first (the tests in them stay)."""
    for old, new in OR_LISTS:
        assert wgsl.count(old) == 1, name + ": the Orrery's loops are not as expected: " + old[:70].replace(NL, " ")
        wgsl = wgsl.replace(old, new)
    print(name + ": " + str(len(OR_LISTS) - 1) + " loops over the islands made to skip what is not on")
    return wgsl

def patch_wgsl(name: str, wgsl: str) -> str:
    """Steps 2 to 4f on one program's WGSL; `name` is the file it becomes (NAME, NAME_half, NAME_join, ...)."""
    wgsl = atlas_wgsl(name, wgsl)  # ([atlas])
    # ([debris bounds]) the Nuke's and the Rod's join stage loop over the debris between two numbers the half stage wrote to its
    # second picture (half_extra); a stale or garbled picture there (the far land's GL state once left it unset, 2026-12-05) ran
    # that loop over billions of pieces and hung the card (Xid 109). Clamped to the table: one wrong frame at worst. Equal output
    # whenever the numbers are sound.
    # ([orrery night]) the Orrery paints the hour itself, the world's own time left as it is, so the haze the game has washed into
    # its picture is the real hour's: by the painted night it stood as a pale strip along the horizon and turned the far islands
    # white (the game's fog ends at the render distance; Horizon's, whose far land is drawn, far past it). Here that haze is taken
    # out of each pixel and the painted air laid in as thickly. How thick: the game's own fog at that distance (its four numbers
    # and its colour come in spare words of the frame, StrikeFrame), and never more than the pixel's darkest colour allows (what
    # Distant Horizons draws is under a fog of its own). And Distant Horizons' own clouds (at the world's top + 100: 420 in the
    # overworld) are painted as clouds, as the game's are, not lit as land.
    if name.split("_")[0] == "orrery":
        for lo, hi in (
            ("            col = os_relight(col, n, wound);\n",
             "            let fog_c = max(frame.fog_color.rgb, vec3<f32>(0.004));\n"
             "            let seen = linear_to_srgb(col);\n"
             "            let flat_len = max(length(rel.xz), abs(rel.y));\n"
             "            let thick_e = saturate((scene_len - frame.camera_position.w) / max(frame.fog_color.w - frame.camera_position.w, 1.0));\n"
             "            let thick_r = saturate((flat_len - frame.time.z) / max(frame.sky_color.w - frame.time.z, 1.0));\n"
             "            let most = min(seen.r / fog_c.r, min(seen.g / fog_c.g, seen.b / fog_c.b));\n"
             "            let hazed = saturate(min(max(thick_e, thick_r), most));\n"
             "            let bare = srgb_to_linear(saturate((seen - fog_c * hazed) / max(1.0 - hazed, 0.04)));\n"
             "            let painted = mix(srgb_to_linear(saturate(fog_c)), os_air(vec3<f32>(rd.x, 0.02, rd.z), wound), wound.take);\n"
             "            col = srgb_to_linear(mix(linear_to_srgb(os_relight(bare, n, wound)), linear_to_srgb(painted), hazed));\n"),
            ("if (wy > CLOUD_Y - 0.3 && wy < CLOUD_Y + 4.7 && os_is_cloud(",
             "if (wy > 400.0 || frame.sun.z < 0.5 && wy > CLOUD_Y - 0.3 && wy < CLOUD_Y + 4.7 && os_is_cloud("),
            # (a chunk's pale stone at the clouds' height was taken for a cloud by day, and anything there past 420 blocks: a level white
            # band round the islands. A chunk's land is known by the chunks' own map by day too, however far; and with the game's
            # clouds off (frame.sun.z, StrikeFrame) nothing at that height is a cloud)
            ("    if (far > 420.0) {\n        return true;\n    }\n    let grey = vec3<f32>(0.3, 0.6, 0.1);\n",
             "    let grey = vec3<f32>(0.3, 0.6, 0.1);\n"),
            ("    if (lit > 0.3) {\n        return min(col.r, min(col.g, col.b)) > 0.21 * lit && max(col.r, col.g) - col.b < 0.3 * dot(col, grey);\n    }\n",
             "    if (lit > 0.3 && far <= 420.0 && !(min(col.r, min(col.g, col.b)) > 0.21 * lit && max(col.r, col.g) - col.b < 0.3 * dot(col, grey))) {\n        return false;\n    }\n"),
        ):
            if lo in wgsl:
                assert wgsl.count(lo) == 1, name + ": the Orrery's far land is not as expected"
                wgsl = wgsl.replace(lo, hi)
            else:
                assert name.endswith("_half"), name + ": the Orrery's far land is not as expected"
    if name.split("_")[0] == "orrery":
        wgsl = or_puffs(name, wgsl)  # (3n)
        wgsl = or_lists(name, wgsl)  # (3o)
    if name.split("_")[0] in ("nuke", "rod"):
        lo = "let i_lo = select(0, i32(up_e.y + 0.5) - 1, stage == 2u);"
        hi = "let i_hi = select(PL_DEBRIS, i32(up_e.z + 0.5), stage == 2u);"
        if lo in wgsl or hi in wgsl:
            assert wgsl.count(lo) == 1 and wgsl.count(hi) == 1, name + ": the debris loop's bounds are not as expected"
            wgsl = wgsl.replace(lo, "let i_lo = clamp(select(0, i32(up_e.y + 0.5) - 1, stage == 2u), 0, PL_DEBRIS);")
            wgsl = wgsl.replace(hi, "let i_hi = clamp(select(PL_DEBRIS, i32(up_e.z + 0.5), stage == 2u), 0, PL_DEBRIS);")
            print(name + ": the debris loop's bounds clamped to the table")
    # (2) each viewing direction from a far point on the pixel's ray
    wgsl, n_rays = re.subn(r"\bworld_offset\(([\w.]+), 0\.5\)", r"world_offset(\1, RAY_DEPTH)", wgsl)
    wgsl = "const RAY_DEPTH: f32 = " + RAY_DEPTH + ";" + NL + wgsl
    print(name + ": " + str(n_rays) + " viewing directions taken from a far point")
    # ([sky rays]) the same for the passes that take a pixel's direction as its point's, made unit length
    for old, new, where in SKY_RAYS.get(name.split("_")[0], ()):
        n = wgsl.count(old)
        assert n == where.get(name, 1), name + ": a sky pixel's direction is not as expected (" + str(n) + " of): " + old
        wgsl = wgsl.replace(old, new)
    if name.split("_")[0] in SKY_RAYS:
        print(name + ": a sky pixel's direction taken from a far point")
    # (and no pass may be left with one: a direction made from a point that is a tenth of a block off for the sky)
    for near in set(re.findall(r"([\w.]+) = world_offset\([^;]*select\([^;]*\b0\.5\b[^;]*;", wgsl)):
        if name != "unloading": # (its point is moved whole, below: 3i)
            assert "normalize(" + near + ")" not in wgsl, name + ": " + near + " is the near point for a sky pixel and a direction is made from it: add it to SKY_RAYS"
    # (4a)
    if "pack2x16float(q.xy - C.xy)" in wgsl:
        for old, new in PACKED_BILLOWS:
            assert wgsl.count(old) == 1, name + ": the column's packed billows are not as expected: " + old.strip()[:60]
            wgsl = wgsl.replace(old, new)
        print(name + ": the column's billows kept as floats")
    # (3b) the Tsunami's block textures: average colours only (without the atlas, [atlas] above)
    if name == "tsunami" and not atlas_on(name):
        wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
        assert n_sp == 2, "the block sprite bindings are not as expected"
        head = wgsl.index("fn ts_face(bk")
        end = wgsl.index(NL + "}" + NL, head) + 2
        body = wgsl[head:end]
        cut = body.index("    let f0 = ts_ud(o + 2u + 3u * face);")
        wgsl = wgsl[:head] + body[:cut] + "    return avg;" + NL + wgsl[end - 1:]
        assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
        print(name + ": block textures left out (average colours)")

    # (3c) the Convergence's islands are textured with the game's block sprites (bindings 8 and 9); the port has no atlas to hand the
    # pass, so the table says no sprites (word CVS_TEX stays 0) and cvs_tex answers with its look-alikes
    if name.startswith("convergence") and not atlas_on(name):
        wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
        assert n_sp == 2, "the block sprite bindings are not as expected"
        head = wgsl.index("fn cvs_tex(")
        a = wgsl.index("    if (abs(cv_w(CVS_TEX) - 1.0) < 1.0e-3) {", head)
        b = wgsl.index("    var avg = ", a)
        wgsl = wgsl[:a] + wgsl[b:]
        assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
        print(name + ": block textures left out (look-alikes)")
    if name.startswith("convergence"):
        # (a local called `gl`: the converter makes it `gl_1`, and GLSL reserves the prefix)
        wgsl = re.sub(r"\bgl\b", "glow_l", wgsl)
    # (3d) the Hurricane's block textures: average colours only (hu_face and hu_see leave the sprite arrays out, its table's words say no
    # sprite), and its cells' ids, packed as two half-floats (not in OpenGL 3.3), as two 16-bit integers (whole numbers, as they are)
    if name.startswith("hurricane") and not atlas_on(name):
        wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
        assert n_sp == 2, "the block sprite bindings are not as expected"
        head = wgsl.index("fn hu_face(bk")
        end = wgsl.index(NL + "}" + NL, head) + 2
        body = wgsl[head:end]
        cut = body.index("    let f0 = hu_u(o + 2u + 3u * face);")
        wgsl = wgsl[:head] + body[:cut] + "    return avg;" + NL + wgsl[end - 1:]
        head = wgsl.index("fn hu_see(bk")
        end = wgsl.index(NL + "}" + NL, head) + 2
        body = wgsl[head:end]
        cut = body.index("    let lod = hu_lod(t);")
        wgsl = wgsl[:head] + body[:cut] + "    return vec2<f32>(1.0, kind);" + NL + wgsl[end - 1:]
        assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
        print(name + ": block textures left out (average colours)")
    if name.startswith("hurricane"):
        wgsl, n_pk = re.subn(r"\bpack2x16float\(", "hu_pk(", wgsl)
        wgsl, n_up = re.subn(r"\bunpack2x16float\(", "hu_unpk(", wgsl)
        wgsl = NL.join([
            "fn hu_pk(v: vec2<f32>) -> u32 { return (u32(i32(v.x)) & 0xFFFFu) | ((u32(i32(v.y)) & 0xFFFFu) << 16u); }",
            "fn hu_unpk(w: u32) -> vec2<f32> { return vec2<f32>(f32(i32(w << 16u) >> 16u), f32(i32(w) >> 16u)); }",
        ]) + NL + wgsl
        print(name + ": " + str(n_pk + n_up) + " half-float id packs made 16-bit integers")

    # (3g) the World Eater: block textures left out (average colours; its table says no sprite), and its packed half-floats and
    # snorms (not in OpenGL 3.3) unpacked by hand
    if name.startswith("worldeater") and not atlas_on(name):
        wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
        assert n_sp == 2, "the block sprite bindings are not as expected"
        for fn, cut, ret in (("fn wb_tex(", "    let st = wb_face_st(", "    return vec4<f32>(avg, 1.0);"), ("fn wef_btex(", "    let st = wef_face_st(", "    return avg;")):
            head = wgsl.index(fn)
            end = wgsl.index(NL + "}" + NL, head) + 2
            body = wgsl[head:end]
            at = body.index(cut)
            wgsl = wgsl[:head] + body[:at] + ret + NL + wgsl[end - 1:]
        assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
        print(name + ": block textures left out (average colours)")
    if name.startswith("worldeater"):
        wgsl = re.sub(r"\bunpack2x16float\(", "we_unpackh(", wgsl)
        wgsl = re.sub(r"\bunpack2x16snorm\(", "we_unpacks(", wgsl)
        wgsl = NL.join([
            "fn we_h2f(h: u32) -> f32 {",
            "    let sg = select(1.0, -1.0, (h & 0x8000u) != 0u);",
            "    let e = (h >> 10u) & 31u;",
            "    let m = f32(h & 1023u);",
            "    if (e == 0u) { return sg * m * 5.9604645e-8; }",
            "    if (e == 31u) { return sg * 65504.0; }",
            "    return sg * (1.0 + m / 1024.0) * exp2(f32(e) - 15.0);",
            "}",
            "fn we_unpackh(w: u32) -> vec2<f32> { return vec2<f32>(we_h2f(w & 0xFFFFu), we_h2f(w >> 16u)); }",
            "fn we_unpacks(w: u32) -> vec2<f32> { return clamp(vec2<f32>(f32(i32(w << 16u) >> 16u), f32(i32(w) >> 16u)) / 32767.0, vec2<f32>(-1.0), vec2<f32>(1.0)); }",
        ]) + NL + wgsl
        print(name + ": half-float and snorm unpacks by hand")

    assert "pack2x16float" not in wgsl and "unpack2x16float" not in wgsl, "a half-float pack is left"
    # (3e) the Sky Breaks' island: average colours only
    if name.startswith("skybreak") and not atlas_on(name):
        wgsl, n_sp = re.subn(r"^@group\(0\) @binding\([89]\) var block_(?:sprites|sampler): [^;]+;\n", "", wgsl, flags=re.M)
        assert n_sp == 2, "the block sprite bindings are not as expected"
        head = wgsl.index("fn lf_face(k")
        end = wgsl.index(NL + "}" + NL, head) + 2
        body = wgsl[head:end]
        cut = body.index("    let st = lf_st(sb_u(o + 4u + 3u * face), uv);")
        wgsl = wgsl[:head] + body[:cut] + "    return vec4<f32>(avg, 1.0);" + NL + wgsl[end - 1:]
        assert not any(("block_sprites" in l or "block_sampler" in l) and not l.lstrip().startswith("//") for l in wgsl.splitlines()), "a block sprite use was left"
        print(name + ": block textures left out (average colours)")

    # (3f) the Sky Breaks: GLSL reserves names starting with `gl_` (the glass glint's `gl` comes out `gl_1`), and a select between two
    # integer vectors becomes `mix` on integers, which needs an extension; the same select on floats, cast, gives the same signs
    if name.startswith("skybreak"):
        wgsl, n_gl = re.subn(r"\bgl\b", "glint", wgsl)
        old = "vec3<i32>(select(vec3<i32>(-1), vec3<i32>(1), d >= vec3<f32>(0.0)))"
        assert old in wgsl, "the integer select is not as expected"
        wgsl = wgsl.replace(old, "vec3<i32>(select(vec3<f32>(-1.0), vec3<f32>(1.0), d >= vec3<f32>(0.0)))")
        print(name + ": " + str(n_gl) + " `gl` renamed, the integer select made on floats")

    # (3h) the Colossi: locals called `gl` (a giant's left hand, the join's glow) come out `gl_1`, and GLSL reserves the prefix
    if name in ("blackhole", "meteor"):
        # ((3n) [st tables])
        wgsl = st_tables(wgsl, name)
        print(name + ": its own pass, its " + ("pieces" if name == "blackhole" else "meteors") + " read from the client's table (st_tables)")
    if name.startswith("volcano"):
        # ((3o) [vm balls])
        wgsl = vm_balls(wgsl)
        print(name + ": the mount's shards, fountains and boulders looked for only where their groups' balls meet the ray (vm_balls)")
    if name.startswith("earthquake"):
        # ((3k) [eq plates])
        wgsl = eq_plates(wgsl)
        print(name + ": the waterfalls' plates read from the table (eq_plates)")
    if name == "downfall":
        wgsl = downfall_gl(wgsl)
        print(name + ": the wreck's traces and shadings each called from one place (downfall_gl)")
    if name.startswith("colossi"):
        # ((3m) [cl pieces])
        wgsl = cl_pieces(wgsl)
        print(name + ": the burst's pieces and each giant's hammer and arms read from the table (cl_pieces)")
        wgsl = colossi_gl(wgsl)
        print(name + ": the giants' scan, shadow, ground glow and heaved-earth traces each called from one place (colossi_gl)")
        wgsl, n_gl = re.subn(r"\bgl\b", "glow_l", wgsl)
        print(name + ": " + str(n_gl) + " `gl` renamed")
        # (and an integer vector select, which becomes `mix` on integers (an extension): the same select on floats, cast)
        old = "select(vec2<i32>(-1), vec2<i32>(1), pos)"
        assert old in wgsl, "the integer select is not as expected"
        wgsl = wgsl.replace(old, "vec2<i32>(select(vec2<f32>(-1.0), vec2<f32>(1.0), pos))")
        # (its marches' jitter is new each frame by the frames drawn, frame.time.y in the fork; the port's time.y is the time of day,
        # so the frame count is the seconds' at 60 a second)
        old = "fh31(vec3<f32>(cl_px, frame.time.y - 1024.0 * floor(frame.time.y / 1024.0)))"
        assert old in wgsl, "the jitter's frame count is not as expected"
        wgsl = wgsl.replace(old, "fh31(vec3<f32>(cl_px, floor(frame.time.x * 60.0) - 1024.0 * floor(floor(frame.time.x * 60.0) / 1024.0)))")
    # (3i) [unloading] the Unloading: a local called `gl` (a glyph of its pixel font) comes out `gl_1`, and GLSL reserves the prefix
    if name == "unloading":
        wgsl, n_gl = re.subn(r"\bgl\b", "glyph", wgsl)
        assert n_gl >= 1, "the Unloading's `gl` is not as expected"
        print(name + ": " + str(n_gl) + " `gl` renamed")
        # (a sky pixel's direction from a far point, as step 2 does for the other passes: the pass takes it from a point half way down
        # the depth, a tenth of a block off, which the walking bob in the port's projection swings; of a sky pixel's point the pass
        # uses the direction only: its distance is set to 1e9 wherever it is read)
        old = "let rel = world_offset(uv, select(depth, 0.5, sky));"
        assert wgsl.count(old) == 1, "the Unloading's sky pixel point is not as expected"
        wgsl = wgsl.replace(old, "let rel = world_offset(uv, select(depth, RAY_DEPTH, sky));")
    # (4c) the Sky Breaks' hand: hb_piece's grids as tables with one hb_grid call, then its occlusion and shadow in its march's loop
    if name.startswith("skybreak"):
        head = wgsl.index("fn hb_piece(id: i32, p: vec3<f32>) -> f32 {")
        end = wgsl.index("// [end bake table]", head)
        body = wgsl[head:end]
        cases = re.findall(r"^        case (\d+) \{ return hb_grid\(p, (\d+u), (vec3<i32>\([^)]*\)), (vec3<f32>\([^)]*\)), (vec3<f32>\([^)]*\)), ([0-9.]+)\); \}$", body, re.M)
        assert [int(c[0]) for c in cases] == list(range(len(cases))) and len(cases) >= 2 and body.count("case ") == len(cases), "hb_piece's cases are not as expected"
        assert "        default { return 1.0e9; }" in body, "hb_piece's default is not as expected"
        k = len(cases)
        tab = lambda nm, i, ty: "const %s: array<%s, %d> = array<%s, %d>(%s);" % (nm, ty, k, ty, k, ", ".join(c[i] for c in cases))
        wgsl = wgsl[:head] + NL.join([
            tab("HB_OFF", 1, "u32"), tab("HB_N", 2, "vec3<i32>"), tab("HB_MIN", 3, "vec3<f32>"), tab("HB_INV", 4, "vec3<f32>"), tab("HB_MRG", 5, "f32"),
            "fn hb_piece(id: i32, p: vec3<f32>) -> f32 {",
            "    if (id < 0 || id >= %d) {" % k,
            "        return 1.0e9;",
            "    }",
            "    return hb_grid(p, HB_OFF[id], HB_N[id], HB_MIN[id], HB_INV[id], HB_MRG[id]);",
            "}",
        ]) + NL + wgsl[end:]
        for old, new in SB_FOLD:
            assert wgsl.count(old) == 1, "hd_trace is not as expected: " + old[:70]
            wgsl = wgsl.replace(old, new)
        # ((3l) [sb bound])
        assert wgsl.count(SB_BOUND[0]) == 1, "the Sky Breaks' fragments' loop is not as expected"
        wgsl = wgsl.replace(SB_BOUND[0], SB_BOUND[0] + SB_BOUND[1])
        assert "const SB_FR: u32 = 2472u;" in wgsl and "SB_FBND: u32" not in wgsl.split("[sb bound]")[0]
        wgsl = wgsl.replace("const SB_FR: u32 = 2472u;", "const SB_FR: u32 = 2472u;\nconst SB_FBND: u32 = 5504u; // ([sb bound] the fragments' reach: SbFragBounds)", 1)
        print(name + ": the hand's occlusion and shadow folded into its march's loop")

    # (4) the table as the port binds it: an integer texture, 4096 words a row
    buffer = "@group(0) @binding(5) var<storage, read> mod_data: array<u32>;"
    assert wgsl.count(buffer) == 1, name + ": the prelude's mod_data binding is not as expected"
    table = [
        "@group(0) @binding(5) var mod_data_tex: texture_2d<u32>;  // (client/LiveStrike.upload's R32UI texture)",
        # (the table's real length, as the original's arrayLength gives it, sits in the first texel of the texture's last row, which
        # client/LiveStrike.upload writes: the table arrives in pieces, and a pass that checks its length before reading a block of
        # words (the Nuke's heightfield) must see the pieces that are in, not the rows the texture was rounded up to)
        "fn md_len() -> u32 { let d = textureDimensions(mod_data_tex); return textureLoad(mod_data_tex, vec2<i32>(0, i32(d.y) - 1), 0).r; }",
        "fn md_at(i: u32) -> u32 { return textureLoad(mod_data_tex, vec2<i32>(vec2<u32>(i & 4095u, i >> 12u)), 0).x; }",
    ]
    wgsl, n_len = re.subn(r"arrayLength\(&mod_data\)", "md_len()", wgsl.replace(buffer, NL.join(table)))
    # (innermost first, so an index that itself reads mod_data, as the Colossi's meshes do, comes out whole)
    # (the Orrery only: its `op_f(i: i32)` and every other read of its table index with an i32, which md_at (a u32) does not take in
    # WGSL; the index is made a u32 there. Left alone for every other pass, whose indices are u32 already and whose output stays as it
    # was: u32(u32) would be a conversion naga writes out.)
    u32_index = re.sub(r"_(lite_)?(half|halfin|join)$", "", name) in U32_INDEX
    n_at = 0
    while True:
        if u32_index:
            wgsl, n = re.subn(r"mod_data\[([^\[\]]+)\]", lambda m: "md_at(u32(" + m.group(1) + "))", wgsl)
        else:
            wgsl, n = re.subn(r"mod_data\[([^\[\]]+)\]", lambda m: "md_at(" + m.group(1) + ")", wgsl)
        if n == 0:
            break
        n_at += n
    left = [l for l in wgsl.splitlines() if re.search(r"\bmod_data\b", l) and not l.lstrip().startswith("//")]
    assert not left, name + ": a use of mod_data step 4 does not know: " + left[0].strip()
    # (a texel of the depth read where it is sampled, through depth_at, which knows the port's row order: none of the passes has
    # one today; one written later is caught here rather than read upside down)
    assert "textureLoad(scene_depth" not in wgsl and "textureLoad(scene_color" not in wgsl, \
        name + ": a texel load of the picture or its depth: read it through depth_at or textureSampleLevel instead"
    print(name + ": the table read from its texture (" + str(n_len) + " lengths, " + str(n_at) + " words)")
    # (4b) the table's length read once a stage, where the table is bound
    base = re.sub(r"_(lite_)?(half|halfin|join)$", "", name)
    if base in TABLE and name not in LEN_AT_EACH_READ:
        old_len = "fn md_len() -> u32 { let d = textureDimensions(mod_data_tex); return textureLoad(mod_data_tex, vec2<i32>(0, i32(d.y) - 1), 0).r; }"
        assert old_len in wgsl
        wgsl = wgsl.replace(old_len, NL.join([
            "var<private> md_len_v: u32;",
            "fn md_len_read() -> u32 { let d = textureDimensions(mod_data_tex); return textureLoad(mod_data_tex, vec2<i32>(0, i32(d.y) - 1), 0).r; }",
            "fn md_len() -> u32 { return md_len_v; }",
        ]))
        lines, out, n_entry, armed = wgsl.split(NL), [], 0, False
        for line in lines:
            out.append(line)
            if line.startswith("@fragment"):
                armed = True
            elif armed and line.startswith("fn "):
                assert line.rstrip().endswith("{"), "an entry point's signature is not on one line: " + line
                out.append("    md_len_v = md_len_read();")
                n_entry += 1
                armed = False
        assert n_entry >= 1, "no entry point found"
        wgsl = NL.join(out)
        print(name + ": the table's length read once at " + str(n_entry) + " entry points")
    if re.search(r"^@group\(0\) @binding\(6\) var half_picture", wgsl, re.M):
        # (the half-size pictures are Minecraft's textures, whose first row is the bottom of the picture; the pass counts rows
        # from the top, as in WGSL, so a load flips the row. minecraft_format gives every stage that orientation for its position.)
        wgsl, n_hl = re.subn(r"textureLoad\((half_picture|half_extra), (.+?), 0\)",
                             lambda m: "half_px_" + m.group(1)[5:] + "(" + m.group(2) + ")", wgsl)
        wgsl += NL.join([
            "",
            "fn half_px_picture(q: vec2<i32>) -> vec4<f32> {",
            "    return textureLoad(half_picture, vec2<i32>(q.x, i32(textureDimensions(half_picture).y) - 1 - q.y), 0);",
            "}",
            "fn half_px_extra(q: vec2<i32>) -> vec4<f32> {",
            "    return textureLoad(half_extra, vec2<i32>(q.x, i32(textureDimensions(half_extra).y) - 1 - q.y), 0);",
            "}", ""])
        print(name + ": " + str(n_hl) + " half-picture loads flipped to the top-down row order")
    return wgsl  # (then specialise_stage, and the converter)
# ---- (4f), (4d) ----
def split_stage(wgsl, base, side):
    """(4f) One side of a split half-size stage: `side` True keeps the branch's own side (the caught view), discarding where it does
    not hold; False the rest, drawn everywhere first. Drawn in that order (no blending), every pixel ends as the whole stage wrote it."""
    line, cond, var = SPLIT[base]
    head = wgsl.index("fn fs_half(")
    a, b = fn_span(wgsl, head)
    body = wgsl[a:b]
    assert body.count(line) == 1, base + "'s split line in fs_half is not as expected"
    if var is None:
        # (the line opens the branch's own block (which returns): its condition made true or false, the other side discarded)
        # (the other program draws the rest unconditionally: drawn first, then this side's program over it where it holds, so the
        # big program needs no test (the World Eater's: whether the camera is inside the body, its whole distance function))
        keep = ("    if (!(" + cond + ")) {\n        discard;\n    }\n    if (true) {\n") if side else "    if (false) {\n"
    else:
        keep = ("    if (!(" + cond + ")) {\n        discard;\n    }\n    let " + var + " = true;\n") if side else \
            ("    if (" + cond + ") {\n        discard;\n    }\n    let " + var + " = false;\n")
    return wgsl[:a] + body.replace(line, keep) + wgsl[b:]


def fn_span(wgsl, head):
    """The text of the function that starts at `head`, up to and including its closing brace (at the start of a line)."""
    return head, wgsl.index(NL + "}" + NL, head) + 2


def specialise_stage(name, entry, wgsl):
    """(4d) The smoke passes draw all three of their stages with one function, `NAME(in, stage, ...)`, its stage a parameter (0 the
    whole pass, 1 the half-size stage, 2 the join): each entry point passes a constant, but the driver's compiler sees a parameter and
    builds every stage's code into each before it can drop what is dead. Here the stage this entry passes is made a constant in the
    function itself (`stage` read as ORBITAL_STAGE), so the driver drops the other stages' code at once. The same code runs."""
    head = wgsl.find("fn " + entry + "(")
    assert head >= 0, "entry point " + entry + " not found"
    body = wgsl[slice(*fn_span(wgsl, head))]
    done = []
    for f, k in sorted(set(re.findall(r"\b(\w+)\(in0?, ([0-9])u[,)]", body))):
        sig = "fn " + f + "(in: StageIn, stage: u32"
        at = wgsl.find(sig)
        if at < 0:
            continue
        ks = set(re.findall(r"\b" + f + r"\(in0?, ([0-9])u[,)]", body))
        assert len(ks) == 1, f + " is called with more than one stage from " + entry
        a, b = fn_span(wgsl, at)
        fn = wgsl[a:b].replace(sig, "fn " + f + "(in: StageIn, stage_given: u32", 1)
        fn, n = re.subn(r"(?<![.\w])stage(?!\w)", "ORBITAL_STAGE", fn)
        wgsl = wgsl[:a] + fn + wgsl[b:]
        wgsl = "const ORBITAL_STAGE: u32 = " + k + "u;" + NL + wgsl
        done.append(f + " stage " + k + " (" + str(n) + " uses)")
        assert len(done) == 1, "more than one function's stage to make constant"
    if done:
        print(name + ": " + ", ".join(done) + " made constant for " + entry)
    return wgsl


ORB_TOP_DOWN = "vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }"


def minecraft_format(name, glsl, entry="fs_main"):
    """(5) naga's GLSL made the GLSL Minecraft's post pipeline takes (5a), the right way up (5b)."""
    def swap(old, new, what):
        nonlocal glsl
        assert glsl.count(old) == 1, name + ": " + what + " is not as naga writes it: " + old
        glsl = glsl.replace(old, new)

    # (5a) the header and inputs as the game's own shaders have them (the uv from strike.vsh at location 0), and the depth sampled
    # as a plain texture (the game's has no compare mode: its red is the depth)
    swap("#version 330 core" + NL, "#version 330" + NL + "#extension GL_ARB_separate_shader_objects : require" + NL, "the version")
    swap("smooth in vec2 _vs2fs_location0;", "layout(location = 0) in vec2 _vs2fs_location0;", "the uv's input")
    depth = "uniform sampler2D _group_0_binding_1_fs;"
    swap("uniform sampler2DShadow _group_0_binding_1_fs;", depth + NL + NL + ORB_TOP_DOWN, "the depth's sampler")
    # (5b) every read of the depth and the colour turned over in v: the pass's uv runs down the picture, Minecraft's textures up it.
    # depth_at is the only read of the depth (naga names its parameter `uv`, or `uv_1` where the pass has another `uv` in its way: the
    # Earthquake's from 0.5.19)
    glsl, n_depth = re.subn(r"float _e4 = textureLod\(_group_0_binding_1_fs, vec2\((uv(?:_\d+)?)\), 0\);",
                            r"float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(\1), 0.0).r;", glsl)
    assert n_depth == 1 and glsl.count("textureLod(_group_0_binding_1_fs") == 1, name + ": depth_at's read of the depth is not as naga writes it"
    reads, at = [], 0
    while True:
        at = glsl.find("textureLod(_group_0_binding_0_fs, ", at)
        if at < 0:
            break
        args, end = call_args(glsl, at + len("textureLod"))
        assert len(args) == 3, name + ": a read of the picture with " + str(len(args)) + " arguments"
        reads.append((at, end, "textureLod(_group_0_binding_0_fs, orbTopDown(" + args[1] + "), " + args[2] + ")"))
        at = end
    for a, b, text in reversed(reads):
        glsl = glsl[:a] + text + glsl[b:]
    for binding in ("_group_0_binding_0_fs", "_group_0_binding_1_fs"):
        other = re.findall(r"\b(?!textureLod\b|textureSize\b)\w+\(" + binding, glsl)
        assert not other, name + ": " + other[0] + " is a read of the picture or its depth that step 5b does not turn over"
    print(name + ": " + str(len(reads)) + " reads of the picture and 1 of its depth turned over")
    # The stage stands for pixel positions counted from the top left, as WGSL's @builtin(position) does; gl_FragCoord counts from
    # the bottom. The vertex shader's uv is top-down and linear over the target, so position = uv * the target's size (the half
    # stage's target is the picture's size halved and rounded up, as the fork draws it).
    res = "_group_0_binding_4_fs.resolution"
    size = "vec2(float(int(" + res + ".x + 1.0) / 2), float(int(" + res + ".y + 1.0) / 2))" if entry == "fs_half" else res + ".xy"
    swap("StageIn(gl_FragCoord, _vs2fs_location0)", "StageIn(vec4(_vs2fs_location0 * " + size + ", gl_FragCoord.zw), _vs2fs_location0)",
         "the stage's input")
    if name == "unloading":
        # ([unloading] WGSL's dpdy is the change down the picture, OpenGL's dFdy the change up it (the pass is drawn with the picture's
        # first row at the bottom: the flips above). The Unloading tells a block's top from its underside and its sides by the normal
        # worked out from the two derivatives of the pixel's point (fs_main's `nrm`), so its dFdy is turned over, as build_warp.py's is.)
        n = len(re.findall(r"\bdFdy\(", glsl))
        assert n >= 1, "the Unloading's dFdy is not as expected"
        glsl = re.sub(r"\bdFdy\(", "orbDdy(", glsl)
        glsl = glsl.replace(ORB_TOP_DOWN, ORB_TOP_DOWN + NL + "vec3 orbDdy(vec3 v) { return -dFdy(v); }", 1)
        print(name + ": " + str(n) + " dFdy turned over (down the picture, as WGSL's dpdy)")
    return glsl  # (then the OpenGL-only rewrites, glsl_steps)
# ---- the build ----
def programs(name, original):
    """(1) Every program a laser's pass is drawn with: (file name, entry point, WGSL). FULL (and every laser without a half-size
    stage): the pass without its half-size stage. FAST (HALF): fs_half and fs_join from the source that keeps it."""
    jobs = [(name, "fs_main", assemble(name, original))]
    if name in HALF:
        fast = assemble(name, original, fast=True)
        if name in SPLIT:
            # ((4f) the half-size stage as two programs)
            jobs += [(name + "_half", "fs_half", split_stage(fast, name, False)), (name + "_join", "fs_join", fast),
                     (name + "_halfin", "fs_half", split_stage(fast, name, True))]
        else:
            jobs += [(name + "_half", "fs_half", fast), (name + "_join", "fs_join", fast)]
    if name == "crystalbloom":
        # ([lite] a half-size stage of the port's own, drawn only while `/orbital lite crystalbloom on`: cb_half)
        cb = assemble(name, original, fast=True)
        jobs += [(name + "_half", "fs_half", cb_half(cb, "half")), (name + "_join", "fs_join", cb_half(cb, "join"))]
    if name in LITE:
        # ([lite] the laser's lighter stages, drawn only while `/orbital lite LASER on`)
        lite = lite_source(name, assemble(name, original, fast=True))
        if "half" in LITE[name]["stages"]:
            if name in SPLIT:
                jobs += [(name + "_lite_half", "fs_half", split_stage(lite, name, False)), (name + "_lite_halfin", "fs_half", split_stage(lite, name, True))]
            else:
                jobs += [(name + "_lite_half", "fs_half", lite)]
        if "join" in LITE[name]["stages"]:
            jobs += [(name + "_lite_join", "fs_join", lite)]
    return jobs


def glsl_steps(out_name, glsl):
    """(5c-5e) The OpenGL-only rewrites of the generated GLSL, for the passes measured faster with them."""
    if out_name in TABLES or re.sub(r"_(lite_)?(half|halfin|join)$", "", out_name) in TABLES:
        # ((5c) [tables])
        glsl, done = glsl_tables.switch_tables(glsl)
        glsl, more = glsl_tables.switch_locals(glsl)
        print(out_name + ": " + str(len(done + more)) + " constant tables made switches (" + ", ".join(d[0] for d in done + more) + ")")
    if out_name in REGS:
        # ((5e) [regs])
        glsl, done = glsl_regs.switch_arrays(glsl, REGS[out_name])
        print(out_name + ": " + str(len(done)) + " arrays held as variables (" + ", ".join(d[0] for d in done) + ")")
    if out_name in LOOPS:
        # ((5d) [loops])
        glsl, n_loops = glsl_loops.switch_loops(glsl)
        print(out_name + ": " + str(n_loops) + " loops made GLSL for loops")
    return glsl


def default_converter():
    """tools/wgsl2glsl's build: the release one, else the debug one (the release path when neither is built)."""
    built = [HERE / "wgsl2glsl/target" / kind / "wgsl2glsl" for kind in ("release", "debug")]
    return next((p for p in built if p.exists()), built[0])


def convert(converter, work, out_name, entry, wgsl, version):
    """(5) One program through naga; its WGSL and naga's GLSL are kept in `work`. Stops the build with naga's message on an error."""
    src, dst = work / (out_name + ".wgsl"), work / (out_name + version + ".glsl")
    src.write_text(wgsl, encoding="utf-8", newline=NL)
    r = subprocess.run([str(converter), str(src), str(dst), entry, version], capture_output=True, text=True)
    if r.returncode != 0:
        sys.exit(out_name + ": the converter failed on " + str(src) + ":" + NL + (r.stderr or r.stdout).rstrip())
    return dst.read_text(encoding="utf-8")


def main():
    ap = argparse.ArgumentParser(description="The port's screen passes from the original's WGSL (see the top of this file).")
    ap.add_argument("names", nargs="+", metavar="NAME", choices=PASSES + ["all"], help="a pass (" + ", ".join(PASSES) + ") or all")
    ap.add_argument("--orbital-laser", required=True, type=Path, help="a checkout of the original mod")
    ap.add_argument("--converter", type=Path, default=default_converter(), help="the built tools/wgsl2glsl")
    ap.add_argument("--glsl-version", default="330")
    ap.add_argument("--out", type=Path, default=PROJECT / "common/src/client/resources/assets/orbitallaser/shaders/post")
    ap.add_argument("--work", type=Path, default=HERE / "work", help="where each program's WGSL and naga's GLSL are kept")
    a = ap.parse_args()
    if not a.converter.exists():
        sys.exit("The converter is not built: run `cargo build --release` in tools/wgsl2glsl, or pass --converter PATH.")
    if not (a.orbital_laser / "mod/shaders/strike.wgsl").exists():
        sys.exit(str(a.orbital_laser) + " is not a checkout of the original mod (no mod/shaders/strike.wgsl)")
    names = PASSES if "all" in a.names else list(dict.fromkeys(a.names))
    a.work.mkdir(parents=True, exist_ok=True)
    a.out.mkdir(parents=True, exist_ok=True)
    for name in names:
        if name not in ("strike", "blackhole", "meteor", *ST_OWN) and not (a.orbital_laser / "mod/shaders" / (name + ".wgsl")).exists():
            if "all" not in a.names:
                sys.exit(str(a.orbital_laser) + " has no mod/shaders/" + name + ".wgsl (is it the version with that laser?)")
            print("skipped " + name + ": " + str(a.orbital_laser) + " has no mod/shaders/" + name + ".wgsl")
            continue
        for out_name, entry, source in programs(name, a.orbital_laser):
            wgsl = specialise_stage(out_name, entry, patch_wgsl(out_name, source))
            glsl = convert(a.converter, a.work, out_name, entry, wgsl, a.glsl_version)
            glsl = glsl_steps(out_name, minecraft_format(out_name, glsl, entry))
            target = a.out / (out_name + ".fsh")
            data = glsl.encode("utf-8")
            target.write_bytes(data)
            print("wrote " + str(target) + " (" + str(len(data)) + " bytes)")
if __name__ == "__main__":  # (tools/eqfall_ref.py and tools/clpieces_ref.py import it and call main themselves)
    sys.exit(main())
