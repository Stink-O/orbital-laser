/**
 * The Hurricane (laser 13, `hurricane`; Rust `mod/src/strike/hurricane.rs`, `hu_blocks.rs`, `carry.rs`): a hurricane spun up over
 * the target tears the land's trees, plants, buildings and loose top blocks out of the world from the eyewall out, flies them round
 * it (the pass draws them as voxels in the game's own textures), carries mobs and the firer, then flings everything out to land as
 * real blocks.
 *
 * <p>Timeline (strike seconds, HuGeo; HU_LEN 64): the cloud gathers 0-10, the wind spins up to 26, the eye clear by 14; the front
 * tears at the land from 15 (HU_F0) out to its reach by 35 (HU_F1); at 46 (HU_FLING) everything is flung out and down by ~52; the
 * cloud breaks up from 54.
 *
 * <p>Entry points: `HuPlan.plan` from `Strike.startTimed`; `HuCarrier` (made by `Strike` with KNOCKBACK on, ticked each server
 * tick); `HuBridge.words` (the block words, for the World Eater's tables). Files (README.md maps them function by function):
 * <ul>
 * <li>`HuPlan`: the plan (hurricane_plan): sounds, the reads, the table, the work's stages.</li>
 * <li>`HuGeo`: the storm's model the plan, the carry and the pass share (HU_*, spin, omega, front_t, the trees' records).</li>
 * <li>`HuBlocks`: every block by name and what the wind does to it (HU_BLOCKS: `data/tsunami_blocks.txt`, shared with the
 * Tsunami).</li>
 * <li>`HuLand`: the columns read, what the wind takes, the rings; `HuColumn`: one column's share (hu_column, house_piece, land_it).</li>
 * <li>`HuWork`: the land's work a stage at a time, and where everything lands (`Work`, hu_work, hu_landings, table_words).</li>
 * <li>`HuThunder`: the eyewall's lightning and thunder (hu_flash_list, hu_thunder).</li>
 * <li>`HuCarry` (carry.rs, the logic) and `HuCarrier` (plays it on the firer through `CarryLink`).</li>
 * <li>`HuUtil`: `vnoise` on the fuel meter, `hash01`, the meter (`Meter`: a stage works as many columns as the Rust's); `pcg`, `mh`, `pk_load_rows`: `util/RustMath`.</li>
 * </ul>
 *
 * <p>Checks: `HurricaneTest`; `CarryFeelTest` (the carry's jolt against Horizon's); `python3 tools/parity/compare.py hurricane
 * --java` (near, far, close, noterrain on the village land; run its scenarios together: the meter counts a block's first sprite
 * once a JVM); `runGameTest -Plaser=hurricane`.
 */
package dev.orbital.hurricane;
