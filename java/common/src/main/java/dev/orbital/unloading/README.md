# The Unloading (Horizon's `strike/unloading.rs`, `ul_land.rs`, `ul_sounds.rs`, `src/void.rs`)

The 25th laser, ported from Horizon's branch at 6fd95b47 (signed off there on 2026-11-29, not released on Horizon). No beam: the
world is scanned, lets go and falls into a void from the horizon inward, the sky with it, until the chunk aimed at is the last
one; then it loads back, and with terrain damage on the ~380 chunks round the last one are really gone.

| Rust | Java |
|---|---|
| `unloading.rs`: the clock (`UL_*`), `ul_h`, `ul_tile`, `ul_when`, `ul_real`, `ul_back`, `ul_table`, `ul_chunk`, `ul_load_rows`, `UlGeo` | `UlGeo` |
| `unloading.rs`: `unloading_plan` (the table, the shakes, the forceload, each real chunk's edit and kill on its tick) | `UlPlan` |
| `unloading.rs`: `UlAnchor` (the eased anchor the sky's plates keep clear of) | `UlAnchor` |
| `ul_land.rs`: `ulf_dirs`, `ulf_mats`, `ul_col`, `ul_read`, `ul_land_step` (the falling land's table) | `UlLand` |
| `ul_sounds.rs`: `ul_cues`, `slabs`, `window`, `eight`, `pass_after` | `UlSounds` |
| `void.rs`: `Void` (the carry) | `UlVoid` |
| `lib.rs`: `void_tick`, the anchor's words written each tick, the void's `ground::ask` as it fires | `UlHand` (a `Plan.HandTick` that `Strike` starts beside the plan) |
| `f32::ln`, `f32::powf`, `f32::hypot`, `f32::round` | `UlMath` (glibc's logf and powf, bit for bit) |
| `atlas::block_sprites` for the materials' textures (`ulf_mats`' faces) | `client/BlockAtlas` (`unloading`: fills the two texture words a material on the client; the server leaves them 0) |

The pass is `shaders/post/unloading.fsh`, made by `tools/build_shader.py unloading` from the Rust's `unloading.wgsl`,
`unloading_void.wgsl` and `unloading_fall.wgsl` (joined as its `build.rs` joins them). It has no half-size stage: QUALITY does not
change it. Port changes in the translation, each in the script: the block sprites from the game's atlas (`[atlas]`), a sky pixel's
direction taken from a far point (the walking bob), `dFdy` turned over (WGSL's `dpdy` runs down the picture).

What stands in for each fork call: `world.edit-blocks` is `Plan.Edit` (`world/BlockEdits`), `world.read-columns` `Plan.Read`
(`world/Columns`), `world.surface-height` `Columns.survey`, `world.carry-player` and `world.push-player` `Plan.HandEnv.carry` and
`release` (the Tsunami's carry packet), `render.set-data` each tick `Plan.HandEnv.words`, `game.get-player` in the sounds' stages
the `live` supplier `Strike` hands the plan. The pass's `frame.sky_color` is the game's own sky colour for this laser
(`StrikeShader`: every other pass is handed a plains noon's).

Parity: `python3 tools/parity/compare.py unloading --java` (six scenarios; the Rust dumps are of 6fd95b47). Unit tests:
`./gradlew test --tests 'dev.orbital.unloading.*'` (the Rust's own tests of the schedule, the land's columns and directories, the
sounds' schedule against the files, the void, the anchor; the pass's constants against the Java's; `UlMath` against glibc).

On the wheel (the Uplink) it is in EARTH with a plate of its own: `uplink/Catalog` (its line and marks), the last block of
`assets/orbitallaser/uplink/footprints.txt` (the hole's rim from `UlGeo.ulReal(7)`), the KNOCKBACK row (`UplinkState.knocks`) and
`textures/gui/uplink/unloading.png` (cut from the Java strike at 22 s from the air). Horizon 0.5.19 has none of these.

Checked in the game (docs/round-2026-11-29-catchup/unloading.md): the client test from the ground and from the air at 2560x1440,
with Sodium, Iris and Distant Horizons from far at dusk, terrain off and `/orbital stop` part way, every sound cue found in a
recording of the game's mix. Its GPU time against Horizon's is in that report.
