/**
 * The Payload (laser 9, `payload`; Rust `mod/src/strike/payload.rs`): no beam; something bright drifts down high in the sky, dives
 * and strikes. A crater ~42 across and 9 deep, scorched, its rim heaped to ~35; everything standing swept off to ~85 (trees felled
 * pointing away), crowns stripped past that, the grass charred to ~100, rubble strewn and blocks thrown out of the crater.
 *
 * <p>Timeline (strike seconds, PlGeo): seen at 3, its fast final dive from 10.6, the strike at 13.6 (PL_HIT); the land goes in
 * from 13.65 from the middle out with the shockwave, the rubble down by about 17.
 *
 * <p>Entry point: `PayloadPlan.plan` from `Strike.startTimed` (with BLAST SOUND's choice); `PlGeo`'s PL_SEEN/PL_HIT are read by
 * `client/FollowCam`; `PlTable`'s heightfield code is shared by the Nuke, the Rod and the Six Stars. Files (README.md maps them):
 * <ul>
 * <li>`PayloadPlan`: the plan (all but `if terrain`): sounds, jolts, debris round the player, kills, particles, the table.</li>
 * <li>`PayloadLand`: `if terrain { ... }`: the land's stages.</li>
 * <li>`PlGeo`: where the object is (`PlGeo`, PL_*). `PlTable`: the pass's table and the land heightfield (pl_table, pl_hf_*).</li>
 * <li>`PlLand`: the columns read (`Kind`, `Column`, `Land`). `PlShape`: the crater and what the blast makes of each column.</li>
 * <li>`PlBlast`: the blast's edits, felled trees, rubble, thrown blocks.</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `pcg`/`mh`/`vnoise`/`pk_load_rows` and Rust's number handling are `util/RustMath`'s.</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py payload --java` (main, alt, noterrain, far); `java/tools/PlCheck.java` (the table bit
 * for bit); `runGameTest -Plaser=payload`. No unit tests of its own.
 */
package dev.orbital.payload;
