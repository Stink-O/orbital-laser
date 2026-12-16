/**
 * The Supercell (laser 12, `supercell`; Rust `mod/src/strike/storm.rs` and `vortex.rs`): a storm called down on the target. The sky
 * darkens, a wall cloud and an anvil boil up, lightning strikes all over the land (with terrain each bolt digs a small pit and sets
 * its foot alight), funnels wander over the land, then a run of bolts onto the target, a hush and one colossal strike: a crater
 * about 70 across and 24 deep, fulgurite veins to 55-85, the trees round it blasted and burning.
 *
 * <p>Timeline (strike seconds, ScGeo): bolts from 4 to 27.85, the waves from 15, drawn in from 24, the finale at 29.
 *
 * <p>Entry point: `ScPlan.plan` from `Strike.startTimed`. Files:
 * <ul>
 * <li>`ScPlan`: the plan (supercell_plan): sounds, shakes, the bolts' hurts and fires, the table, the land.</li>
 * <li>`ScGeo`: the timeline, the bolts, flickers and funnels, the table (SC_*; supercell.wgsl keeps them).</li>
 * <li>`ScVortex`: the funnels (vortex.rs): their track, their words, the land they scour, their roar (played at its point).</li>
 * <li>`ScThunder`: the bolts' thunder as the player hears it (sc_thunder, thunder_of).</li>
 * <li>`ScLand`: what the storm leaves in the land: the bolts' pits and the finale's crater, veins and rim.</li>
 * <li>`ScUtil`: storm.rs's weighted block lists (`mh`/`vnoise`/`pk_load_rows` and Rust's number handling: `util/RustMath`).</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py supercell --java` (near, far, noterrain); `runGameTest -Plaser=supercell`. No unit
 * tests of its own.
 */
package dev.orbital.supercell;
