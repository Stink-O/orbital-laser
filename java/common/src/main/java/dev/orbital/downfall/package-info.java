/**
 * The Downfall (laser 5, `downfall`; Rust `mod/src/strike.rs`'s `downfall_plan` and `df_*`): the mothership drops in and charges,
 * a meteor comes down on it, its pieces hit it anyway, it falls out of the sky and ploughs a kilometre-long wreck into the land at
 * least 360 in front of the player; then its black hole engine ruptures, swallows the wreck and the land round it and collapses.
 *
 * <p>Timeline (strike seconds, DfGeo): it arrives at 3, the meteor's cut at 6.8 and its batteries fire 8.4-10.8, the meteor splits
 * at 11, the ship rocks at 15.4 and falls 17-30, slides 2.6 s and settles (rest at 38.1); the black hole opens at 40 and lives 15 s.
 * The land goes in as commands as each part happens; the crushing under the hull carries on for up to a minute after.
 *
 * <p>Entry points: `DfPlan.plan` from `Strike.startTimed`; `DfPlan.reach` (how far downrange the stern rests, the pass's
 * params[14]). Files:
 * <ul>
 * <li>`DfPlan`: the plan: sounds (those at a point through `StrikeViewers.followingSound`), shakes, kills, forceloads, the land's stages.</li>
 * <li>`DfGeo`: where everything is (`DfGeo`, DF_*: the ship's `pose`, the meteor's hits, the shed chunks, the keel's slot).</li>
 * <li>`DfLand`: the land (`if terrain` and the df_* stages): craters, the gouge, the berms, the crushing, the wreck, the hole.</li>
 * <li>`DfUtil`: `ms_half_w` (`mh`, `vnoise` and Rust's number handling: `util/RustMath`).</li>
 * </ul>
 * The pass reads no table (the Rust sends none).
 *
 * <p>Checks: `python3 tools/parity/compare.py downfall --java` (main, behind, left, right, overhead, far, noterrain);
 * `runGameTest -Plaser=downfall`. No unit tests of its own.
 */
package dev.orbital.downfall;
