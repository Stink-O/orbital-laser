/**
 * The Nuke (laser 10, `nuke`; Rust `mod/src/strike/nuke.rs`): a bomb comes in from orbit and bursts 12 over the land; a terraced
 * crater ~200 across and 40 deep, everything standing flattened to ~230 (trees felled pointing away), crowns stripped and trees
 * knocked flat to ~300, the grass charred, rubble strewn, and past that, out to 480, the flash scorches what faces the fireball.
 *
 * <p>Timeline (strike seconds, NkGeo): seen at 0.8, its heat shed round 6 (NK_COOL), the fast fall from 8, the burst at 11 (NK_HIT).
 * The land goes in through block edits as one wave from the middle out, each ring as the shockwave reaches it or as soon after as
 * 350,000 blocks a second allows; the player is shoved as the front reaches them.
 *
 * <p>Entry point: `NukePlan.plan` from `Strike.startTimed` (with BLAST SOUND's choice); `NkGeo`'s NK_SEEN/NK_HIT are read by
 * `client/FollowCam`. Files (README.md maps them function by function):
 * <ul>
 * <li>`NukePlan`: the plan (all but `if terrain`): sounds, jolts, shoves, kills, particles, the table and heightfield.</li>
 * <li>`NukeLand`: `if terrain { ... }`: hands the land to the work below.</li>
 * <li>`NkGeo`: the bomb's path and the wind (`NkGeo`, NK_*). `NkTable`: the pass's table (nk_table, puffs, fragments, debris;
 * the heightfield's steps are the Payload's `PlTable`).</li>
 * <li>`NkLand`: the columns read (the Nuke's constants; `Kind`, `Column`, `Land` are `dev.orbital.land.Land`). `NkLandShape`: the crater and what the blast makes of each column.</li>
 * <li>`NkWave`, `NkWaveWork`: when the changes go in, and the chain of stages (`Wave`, `Work`, `Job`, nk_work; on
 * `dev.orbital.land`'s `Wave`, `LandRead` and `Chain`).</li>
 * <li>`NkBlast`: the blast's edits, felled trees, rubble, thrown blocks. `NkBlastFlash`: the flash's scorch past the blast.</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise`/`pk_load_rows` and Rust's numbers are `util/RustMath`'s.</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py nuke --java` (near, far, alt, noterrain; fewer stage ticks accepted);
 * `NukeLandSmokeTest`; `java/tools/NkCheck.java` (bit for bit against the Rust's table); `runGameTest -Plaser=nuke`.
 */
package dev.orbital.nuke;
