# Tools

Everything here is for working on the port, none of it is in the mod's jars. Run anything heavy through `tools/capped.sh` and
anything on the graphics card through a card gate if you have one (`ORBITAL_GATE`; `nogate.sh` stands in) ([../docs/TESTING.md](../docs/TESTING.md), "Running anything heavy").

## The screen shaders

The passes are the Horizon version's WGSL (`mod/shaders/` on `main`), turned into the GLSL Minecraft's OpenGL path takes and
checked in under `common/src/client/resources/assets/orbitallaser/shaders/post/`. Regenerate one after its WGSL or the build
script changes; never edit the output.

| Tool | What it does |
|---|---|
| `wgsl2glsl/` | A small Rust program around naga (the WGSL compiler Horizon's renderer uses): WGSL in, GLSL out, one entry point at a time |
| `build_shader.py NAME... --orbital-laser PATH` | Builds passes (one or more of those in `common/src/main/resources/assets/orbitallaser/data/passes.txt`, the one list of passes the client's `client/fx/Looks` and the wheel's `uplink/PassList` read too, or `all`): assembles it as the Rust build does (the fork's prelude, strike.wgsl, the laser's own file), converts it with `wgsl2glsl`, then patches the GLSL for OpenGL 3.3 and NVIDIA's compiler (its header lists every step); writes `NAME.fsh` and, for a laser with a half-size stage, `NAME_half.fsh` and `NAME_join.fsh` (and `NAME_halfin.fsh` for a split one). `--converter BIN` (default the built `wgsl2glsl/`), `--out DIR`, `--work DIR` (each program's WGSL and naga's GLSL, default `tools/work`) |
| `glsl_loops.py`, `glsl_regs.py`, `glsl_tables.py` | Steps of `build_shader.py` that reshape naga's loops, local arrays and constant tables for NVIDIA's OpenGL compiler |
| `build_warp.py` | The same for the world warps (below) |
| `ShaderCheck.java` | Compiles shader files as the game does (shaderc to SPIR-V, and with `--gl` SPIRV-Cross back to GLSL 330) and prints the errors |
| `WarpDump.java` | Writes each variant of the warped terrain shaders as one flat file, for `ShaderCheck.java --gl` |

To regenerate (Python 3 and Rust needed; `ORBITAL` is a checkout of the repository at the Horizon version you port from):

```sh
cargo build --release --manifest-path tools/wgsl2glsl/Cargo.toml
python3 tools/build_shader.py payload nuke --orbital-laser "$ORBITAL"  # NAMEs from passes.txt (build_shader.py's PASSES), or all
python3 tools/build_warp.py --orbital-laser "$ORBITAL"               # fold, worldeater, earthquake, orrery (all by default)
```

Then build, and check the pass in the game or in the client test. `ShaderCheck.java` needs LWJGL's shaderc and spvc jars and
their natives for your system on the class path (Gradle has them in its cache after a build); its header shows the command.

## The world warp's shaders

`build_warp.py` translates the original's Fold and World Eater world warps (`mod/shaders/fold_warp.wgsl`, `worldeater_warp.wgsl`) into
GLSL functions in `common/src/client/resources/assets/orbitallaser/shaders/warp/` (see its header), which `client/warp/WarpShaders` joins to the game's
and Sodium's terrain shaders when the warp's pipelines are built. `WarpDump.java` writes every joined variant as a flat file and
`ShaderCheck.java --gl` compiles them (Vulkan GLSL, then SPIRV-Cross to GLSL 330 as the game's GL backend does); see the header of each.

## Testing and measuring

[../docs/TESTING.md](../docs/TESTING.md) describes each of these in full.

| Tool | What it does |
|---|---|
| `capped.sh` | Runs a command under a memory cap and a time limit, with a watchdog; every Gradle run, test and game goes through it |
| `nogate.sh` | The stand-in for a graphics-card gate (`ORBITAL_GATE`): runs the command as it is |
| `ctest.sh`, `ctest-sweep.sh`, `ctest-table.py` | The client strike test (the real game offscreen: screenshots, frame and tick times, memory), for one laser or many, and its numbers as a table |
| `playtest.sh`, `playtest-lib.sh` | A copy of a real game folder played offscreen as a player plays it, driven by a script (`sweep/example-driver.sh`) |
| `mcctl.py` | Drives a running game started with `-Dorbital.ctl=PORT`: commands, the view, screenshots, the wheel, timings |
| `tests/run.sh` | The headless server strike tests and their summary |
| `land-diff.py` | How two server test runs' land differ, column by column |
| `jfr-server.py`, `sweep/SpikesJfr.java`, `sweep/TickJfr.java` | Where the server's time went, from a Java Flight Recorder profile |
| `parity/` | `compare.py`: a Java plan against the Rust's, event by event, and the Rust dumps it compares with (its README) |
| `PlCheck.java`, `NkCheck.java` (with `PlDump.rs.txt`, `NkDump.rs.txt`) | The first parity checks, for the Payload and the Nuke, from files the Rust tests write |
| `uplink/` | The wheel's goldens from the Rust, and the target views measured from real strikes (its README) |
| `EditCheck.java`, `FoldCullCheck.java` | Checks of the block edit engine's and the Fold's culling's plain-Java parts, without a game |
| `st_ref.py`, `vm_ref.py`, `eqfall_ref.py`, `clpieces_ref.py` | The graphics card's own answers for work a pass hands to the client, for the unit tests that check the Java against them |
| `passbench/`, `warpbench/`, `glcompile/` | A pass (on the inputs Horizon's preview drew the same moment with) or a warp drawn alone offscreen and timed; one pass's cold compile time and memory |
| `maccheck/` | Every pipeline the port builds, made as a Mac's OpenGL 4.1 would be handed it, compiled and linked on Mesa (no card needed) |
| `mp/` | A NeoForge dedicated server and one or two real clients joined to it, driven together (multiplayer) |
| `sounds/` | `heard.py`: which sounds a recording of the game holds and when; `override_samples.py`: the Orbital Override's own sounds |
| `item/` | The Orbital Override (the spark gap) written as model parts, and a check for faces fighting |
