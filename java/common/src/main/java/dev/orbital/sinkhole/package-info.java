/**
 * The Sinkhole (laser 8, `sinkhole`; Rust `mod/src/strike/sinkhole.rs` and `sh_land.rs`): no beam; the land trembles and cracks, a
 * patch in the middle gives, then the ground caves in from the middle out, ring by ring, slab by slab, into a pit ~225 across (its
 * rim wandering from ~190 to ~260) down to bedrock, the walls cut back, darkening downward, water and lava in them sealed.
 *
 * <p>Timeline (strike seconds, ShGeo): the middle gives 4 blocks at 6 and sags 3 more at 7.3 (`clone`d down whole), the collapse
 * sets out at 8.6; the land goes in slab by slab from 8.6 and on down to bedrock from 16, done by about 23.
 *
 * <p>Entry point: `ShPlan.plan` from `Strike.startTimed`; `ShMats` is also read by the Colossi (`colossi/ClLand`). Files (README.md
 * maps them function by function):
 * <ul>
 * <li>`ShPlan`: the plan: sounds (cracks, groans and the give at their points through `StrikeViewers.followingSound`), shakes, kills,
 * forceloads, the reads, the stages; the `tints` and `water` hooks a test replaces.</li>
 * <li>`ShGeo`: the layout for a seed: rim, rings, slabs, the walls' strata. `ShTable`: the pass's table (sh_table, sh_spurts).</li>
 * <li>`ShLand`: the real land read round each column's top, worked into the pass's three words a column (sh_land.rs).</li>
 * <li>`ShMats`: what a block is to a slab, and its colour (sh_land.rs's `Class`, `MATS`, `material`, `mat_words`).</li>
 * <li>`ShDig`: the land's edits (sh_give, sh_top, sh_deep).</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared). `ShUtil`: `pk_cells` as (x0, z0), a sound's distance and delay, Rust's `{}` (`mh`/`vnoise`/`pk_load_rows` and Rust's number handling: `util/RustMath`).</li>
 * </ul>
 *
 * <p>Checks: `ShPlanTest`; `python3 tools/parity/compare.py sinkhole --java` (near, far, close, noterrain); `runGameTest
 * -Plaser=sinkhole`.
 */
package dev.orbital.sinkhole;
