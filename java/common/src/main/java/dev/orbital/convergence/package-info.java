/**
 * The Convergence (laser 20, `convergence`; Rust `mod/src/strike/convergence.rs`, its land rod.rs's): the Nether breaks out of the
 * ground under the target and the Aether out of the sky over it, their columns meet, struggle and end in one blast that leaves a
 * crater about 168 across and 42 deep split down the middle between the two.
 *
 * <p>Timeline (strike seconds, CvGeo): the omen at 0, the ground breaks at 5, the red column climbs from 6 and the gold one comes
 * down from 7.5, they meet at 13 and clash (surges 14.4-22.2), draw in at 23, the blast at 26, the rift closes at 31, the end at
 * 40. Before the blast the land takes sides (CvPre); the blast's land goes in from 26 as two waves from the middle out.
 *
 * <p>Entry point: `CvPlan.plan`, from `Strike.startTimed`. Files (README.md maps them function by function):
 * <ul>
 * <li>`CvPlan`: the plan (convergence_plan, cv_jolt, the surges): jolts, knockback, kills, particles, the table, the land's chain.</li>
 * <li>`CvGeo`: the beats and geometry the pass shares (CV_*), the seam, the cracks, pillars and islands, the table (cv_table).</li>
 * <li>`CvSounds`: the sounds in three distance tiers (cv_sounds).</li>
 * <li>`CvLand`: the columns read from the world (its constants; rod.rs's `Kind`, `Column`, `Land`, take_in, read_columns are
 * `dev.orbital.land.Land`).</li>
 * <li>`CvLandShape`: the crater split along the seam and what it makes of each column (convergence.rs's `Shape` and helpers).</li>
 * <li>`CvWave`: when the changes go in, ring by ring (`Wave`, the carve's and lining's costs; `Sector`, sectors: `dev.orbital.land.Wave`).</li>
 * <li>`CvWaveWork`: the chain of stages, a tick each (`Work`, `Job`, cv_work; on `dev.orbital.land`'s `LandRead` and `Chain`).</li>
 * <li>`CvPre`: the land's own changes before the blast (cv_pre_part, cv_islands_part, cv_crack_step).</li>
 * <li>`CvBlast`: the blast's edits (cv_blast_col, cv_blast_part, cv_fell, cv_rubble, cv_after_pillars, cv_thrown, `Due`).</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise`/`pk_load_rows` and Rust's numbers are `util/RustMath`'s.</li>
 * </ul>
 * The islands' block sprites are filled on the client (`client/BlockAtlas`, from word CvGeo.SPR).
 *
 * <p>Checks: `python3 tools/parity/compare.py convergence --java` (near, far, close, noterrain; fewer stage ticks than the Rust's
 * accepted: `FEWER_JOBS`); `runGameTest -Plaser=convergence`. No unit tests of its own.
 */
package dev.orbital.convergence;
