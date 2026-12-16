# The Supercell

The Java side of `mod/src/strike/storm.rs` and `vortex.rs` (Orbital Laser 0.5.16), shader `supercell.wgsl` (`tools/build_shader.py supercell`).

- `ScPlan`: the plan (`supercell_plan`): the table and the ground asked of the world (three surveys), the bolts' damage, smoke and pits, their thunder, the flickers', the funnels' roar and scoured tracks, the finale (sounds, jolt, shove, particles, kills, its land) and the forceloads.
- `ScGeo`: the timeline, the bolts, flickers and funnels, and the table the pass reads (keep in step with supercell.wgsl's `SC_*`).
- `ScThunder`: `sc_thunder`, `thunder_of`, `Takes`.
- `ScVortex`: `vortex.rs` (`wander`, `ground_track`, `vx_words`, `scour`, `roar`).
- `ScLand`: the bolts' pit and the finale's land (`pit`, `fc_veins`, `fc_band`, `fc_thrown`).
- `ScUtil`: storm.rs's weighted block lists. `mh`, `vnoise`, `pk_load_rows` and Rust's number handling: `dev.orbital.util.RustMath`.

Proof: `python3 tools/parity/compare.py supercell --rust --java` prints PARITY (near, far, noterrain). Differences from the Rust: the fires the bolts and the finale light go on the ground (`MOTION_BLOCKING_NO_LEAVES`), not on the treetops (`Blocks` has no `MOTION_BLOCKING` run); the roar's `playsound ... block @a` is the Rust's positioned sound.
