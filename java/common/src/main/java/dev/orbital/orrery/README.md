# The Orrery (laser 25)

Working title; the key `orrery` is in few places (`docs/orrery-port/PLAN.md` section 4 lists them). Port of Horizon's branch `orrery`
(86835718, `mod/src/strike/orrery.rs` and its `or_*.rs`, `mod/shaders/orrery.wgsl`, `orrery_warp.wgsl`). **This is stage 0**: the
skeleton and the frozen interfaces five packages of work are written against in parallel. [`package-info.java`](package-info.java) is
the map (ownership, the dataflow server to client, who calls whom, the rules); this page is the Rust to Java table and the state of each
file.

## Who owns what

| pkg | file | state in stage 0 | Rust |
|---|---|---|---|
| A | `OrGeo` | **frozen** shape; **written** (A1): the islands, cells, undersides, poses, landings, `warpData`, `passWords`, the sky, the facts both ways (`part`, `apply`), `setCracks`, `noteEvents`, the blows; `machine` is a package-private seam for tests; golden-tested to the bit | `orrery.rs`: `OrGeo`, its consts, `or_h`, `or_vn`, `or_warped`, `or_phi`, `or_heave`, `ring`, `or_sky_at`, `or_sky_turn` |
| A | `OrQuat` | **frozen**, written; its sines and cosines are `OrMath`'s | `Q`, `q_axis`, `q_mul`, `q_rot`, `q_conj`, `q_slerp` |
| A | `OrMath` | glibc's `sinf` and `cosf` ported (the correctly rounded sine differs from them by an ulp in 1.3 calls in 100; that is enough to move a block of a stamped island) | `f32::sin`, `f32::cos` |
| A | `OrPlan` | **written** (A2): every beat of the plan (the landing simulation is `OrSim`'s, A3): the forceloads, the surveys, the cracks' walk, the land read, the cuts, the shade, the stamps, the swap, the craters, the burnt ring, the wreck's calls, the shakes, the cues, the sky's sound, and the facts sent as each is done (`OrSend`); to the dump's lines run for run in every scenario but for B3's single blocks (`tools/parity/compare.py orrery --java`, `OrPlanFactsTest` for the facts) | `orrery_plan`, `crack_parts`, `cut_parts`, `shade_parts`, `seat_gears`, `wait_survey`, `take_columns`, `stamp_part`, `carve_turns` |
| A | `OrLand`, `OrLandSwap`, `OrSend`, `OrSim` | **written** (A2): `OrLand` the land read and its cuts (`Land`, `Col`, `eroded`, `split_depth`, `turn_of`, `disc_columns`), `OrLandSwap` what the swap lays (`stamp`, `scorch`, `crater`), `OrSend` where the facts go out; **`OrSim` is job A3's** (A3a: `contacts`, `take_stand`, `OrStand`, `OrHull`; A3b: `walk` and its stages over `OrLanding` (the Rust's `Sim`) and `OrPlough`; the parity dump's lines match run for run) | `Land`, `Col`, `Carve`, `stamp`, `scorch`, `crater`; `Sim`, `Stand`, `Hull`, `Contacts`, `walk` (A3) |
| A | `OrFacts` (with D's reading) | **frozen**, written: the parts, their words, the stamp | (new: the Rust has no server and client) |
| B | `OrMachine` | **written** (B1): the boxes, poses, arms, gears, pinions, governor, sparks, events, the shadows' solids, `driveTurn`, `gearLooks`/`gearSeats`, the wreck's blocks; to the bit against Horizon's golden dumps (`OrMachineGoldenTest`), its properties between the frames in `OrMachineTest` | `or_machine.rs` |
| B | `OrMachineMath` | glibc's `expf`, `powf` and the large-argument `sinf`/`cosf` the machine needs beyond `OrMath` | (libm) |
| B | `OrShadow` | **written** (B2): the grid baked a part at a time, the pass's pose block; to the bit against the golden dumps (`OrShadowGoldenTest`: the map baked from the geo and the parity land, every pass word from `SH_POSE_AT` on) | `or_shadow.rs` |
| B | `OrWreck` | the star (B2): its geometry, blocks and causeway laid at the swap, its cooling `Wreck` and what a tick of it asks (`Out`); `stages` takes the water (`Wet`) and the keeper (`Keeper`) besides the stage 0 call; to the dump's lines run for run (`OrWreckTest`: the causeway's edit now ends in the star's 14 fittings, the dump's header counts them). B3a: the fittings and the wreck's run (`OrWreckRunTest`), `clearOver` and `safeY`, `Gears`/`GearRun`/`poses` for the client | `or_wreck.rs` |
| B | `OrWrecks` | **written** (B3a): what keeps a wreck running after its strike: one a world, ticked on the server's tick (`Strike.tickAll`), ended on another Orrery in that world, `/orbital stop` (an op's ends every one, a player's their own), the server stopping and by itself; nothing saved; `OrWrecksTest` | lib.rs's `wreck_tick`, `or_wreck::{live, clear}` |
| B | `OrHand`, `OrNet` | **written** (B3a): the firer's hand (`StrikeBeside.orrery`: the rider's hold, the handover at the swap and over an edge, the effects) and its packets `Ride`, `Gears`, `Turn` (sent to a client that takes them; D handles them); `OrHandTest`, `PacketCodecTest` | lib.rs's `orrery_tick`, the swap's handover from `frame`, `wreck_tick`'s `set_boxes` |
| C | `OrSounds` | **written** (package C): `cues` (and an added `cues(..., live)`), `skySound`; the 152 files, events and subtitles are in; `/orbital skysound` is `Settings.Player.skySound` | `or_sounds.rs` |
| C | `OrCracks` | **written** (package C): `Walk`, `Cracks` (`arrive`, `cutAt`, `lip`), bit-exact to the golden's cracks map and splits | `or_cracks.rs` |
| C | `OrDebris`, `OrPow` | **written** (package C): `lips`, `island`, `waterfalls`, `all` and the helpers `kindOf`, `matBlock`, `woodBlock`, `blockOf`, `skinBlock`, `Dice` the plan's rubble is made with; bit-exact to the golden's every 97th piece (package-info says what the plan calls) | `or_debris.rs` |
| C | wheel, sounds, icon, plate | wheel pieces **done** (job C3: `LaserUi` line, plate, icon, measured footprint, the 26-laser goldens adopted) | `catalog.rs`, `tools/sounds_orrery.py` |
| D | `OrTable` | **frozen** signature; a stub | the pass's `pass_data` as lib.rs gives it |
| D | `client/OrClient` | **frozen** hooks, placed in `StrikeShader`, `LiveStrike`, `NetClient`, `CameraMixin`, `TableWriters`; empty | lib.rs's `frame` for the Orrery |
| D | `OrWords` | **frozen**, written; `OrWordsTest` holds it to the generated pass | `orrery.wgsl`'s `OP_*` |
| E | `client/render/OrGpuRender` | **frozen** `OrRender` contract; no-ops | the fork's `gfx/boxes.rs`, `gfx/debris.rs` |
| shared | `OrRender`, `FakeOrRender`, `OrBuf`, `OrFloats` | **frozen**, written | the fork's `render.set-boxes`, `set-box-poses`, `set-debris`, `set-debris-clock` |

## Rust to Java, by function

| Rust | Java |
|---|---|
| `OrGeo::new` | `OrGeo.of(block, me, seed, terrain)` (the server's plan and every client, the same numbers) |
| `OrGeo::rel`, `cell`, `cell2`, `bottom`, `pivot`, `released` | the same names |
| `OrGeo::landings`, `rest_grounds` | `landings`, `restGrounds` (server only: the client is sent LAND) |
| `OrGeo::flight`, `path` (private), `pose`, `hit`, `apply` | `pose`, `hit`, `apply` |
| `OrGeo::warp_data` | `warpData(t)`: 216 floats |
| `OrGeo::pass_data` | `passWords(t)` (`OrTable.write` puts it in the table) |
| `OrGeo::set_cracks`, `note_events` | `setCracks`, `noteEvents` |
| `thread_local GEO` / `or_geo()` | none: the plan's `OrGeo`, and the client's own |
| `thread_local EVENTS` | `OrGeo.blows`, `addContacts`, `contacts` |
| `thread_local DEBRIS`, `or_take_debris` | the plan's rubble, sent as RUBBLE batches (`OrFacts.split`) |
| `or_sky_at`, `or_sky_turn` | `OrGeo.skyAt`, `skyTurn` |
| `or_machine::{boxes, poses, events, sparks, solid_words, drive_turn, gear_looks, gear_seats, wreck}` | the same on `OrMachine` |
| `or_shadow::{Shade, unpack}` | `OrShadow.Shade`, `OrShadow.unpack` |
| `or_cracks::{Walk, Cracks}` | `OrCracks.Walk`, `OrCracks.Cracks` |
| `or_debris::{PALETTE, piece, lips, island, waterfalls, all}` | the same on `OrDebris` |
| `or_sounds::{or_cues, or_sky_sound}` | `OrSounds.cues`, `skySound` |
| `or_wreck::{stages, safe_y, clear, tick}` | `OrWreck.stages`, `Wreck.safeY`, `OrWrecks.begin`/`stopAll`, `OrWrecks.tick` |
| `render::set_boxes`, `set_box_poses`, `set_debris`, `set_debris_clock` | `OrRender.setBoxes`, `setBoxPoses`, `setDebris`, `setDebrisClock` (and `clear`) |
| `render::set_data(&pass_data)` | `OrTable.write` |
| `render::set_warp_data`, `set_params`, `warp_on`, `hold_world`, `set_view_offset` | `WorldWarp.data`, `params`, `on`, `holdWorld`; `OrClient.viewOffset` |

## Checks

`OrWordsTest` (the layout against `shaders/post/orrery.fsh`), `OrFactsTest`, `OrGeoTest`, `OrGeoFactsTest`, `OrGoldenTest` (OrGeo against Horizon's per-frame
golden dumps of two seeds, `tools/parity/orrery-golden`: the cells grid, the noise, the sky, every fact of a fresh geo, and 16 frames of four cases of each
seed: `warpData`, `apply` and the pass's words, to the bit; island 0's turn and the machine's words wait for package B), `OrRenderTest`; the client tests
`WarpNamesTest`, `PassListsTest`, `LooksTest`, `DhBlazeShadersTest`. Not yet: plan parity (`tools/parity/compare.py orrery --java`), a golden test of
`OrMachine.poses` against Horizon's, the game test (`./gradlew runGameTest -Plaser=orrery`; its spec is in and checks nothing until the plan plays).

## Regenerating the pass

```sh
python3 tools/build_shader.py orrery --orbital-laser PATH   # shaders/post/orrery.fsh, orrery_half.fsh, orrery_join.fsh
python3 tools/build_warp.py orrery --orbital-laser PATH      # shaders/warp/orrery_vertex.glsl, orrery_fragment.glsl
```

`PATH` is a checkout of Horizon's branch `orrery` (or later) with at least `mod/shaders` and `tools/wgslcheck`:
`git archive orrery mod/shaders tools/wgslcheck | tar -x -C DIR` from the main repository makes one without touching its branches.
