/**
 * The Rod from God (laser 11, `rod`; Rust `mod/src/strike/rod.rs`): a tungsten rod comes plumb out of the sky onto the target. A
 * crater ~120 across and 50 deep with steep walls lined in quartz, calcite and gold, a bleached rim to ~90, the rod left standing
 * in its middle (11 wide, 80 over the floor), trees felled to ~200, the grass blessed, rubble in rays to ~250.
 *
 * <p>Timeline (strike seconds, RdGeo): seen at 1, its hiss from 1.2 (RD_HISS before the hit), the impact at 7 (RD_HIT; the impact frames ~0.17 s from it);
 * the land goes in from 7.05, the crater and the rod by ~9, all by ~14.
 *
 * <p>Entry point: `RodPlan.plan` from `Strike.startTimed`. Files (README.md maps them function by function):
 * <ul>
 * <li>`RodPlan`: the plan (all but `if terrain`): sounds (the hum at its point through `StrikeViewers.followingSound`), jolts, shoves,
 * kills, particles, the table and heightfield.</li>
 * <li>`RodLand`: `if terrain { ... }`: hands the land to the work below.</li>
 * <li>`RdGeo`: the rod's path and the wind. `RdTable`: the pass's table (rd_table, debris; the heightfield's steps are `PlTable`'s).</li>
 * <li>`RdLand`: the columns read (the Rod's constants; the reading is `dev.orbital.land.Land`). `RdLandShape`: the crater and what the blast makes of each column. `RdRod`: the rod and its heave.</li>
 * <li>`RdWave`, `RdWaveWork`: the carve and lining waves, and the chain of stages (`Wave`, `Work`, `Job`, rd_work; on
 * `dev.orbital.land`'s `Wave`, `LandRead` and `Chain`).</li>
 * <li>`RdBlast`: the blast's edits, felled trees, rubble, thrown blocks.</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise`/`pk_load_rows` and Rust's numbers are `util/RustMath`'s.</li>
 * </ul>
 * Its land work's shared parts (rod.rs's `Kind`/`Column`/`Land`, `Sector`, `Due`, the read and the chain) are `dev.orbital.land`, which
 * the Nuke, the Convergence, the Six Stars and the Fold use too.
 *
 * <p>Checks: `python3 tools/parity/compare.py rod --java` (near, far, noterrain); `runGameTest -Plaser=rod`. No unit tests of its own.
 */
package dev.orbital.rod;
