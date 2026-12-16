/**
 * The Unloading (laser 24, `unloading`; Rust `strike/unloading.rs`, `ul_land.rs`, `ul_sounds.rs` and `void.rs` on Horizon's own
 * branch at 6fd95b47, not released there): the world stops being a world. Its chunks switch off in grid squares from the horizon
 * inward, the sky comes down in plates, the void behind; the target's chunk is the last left. The world loads back in less the
 * chunks within UL_RC (11) of the target, which are really gone with the terrain on: a hole on the chunk grid ~350 across down to
 * the bottom layer of bedrock, the last chunk standing in its middle.
 *
 * <p>Timeline (strike seconds, UlGeo; UL_LEN 46.3): the scan at 3.2, the sweep from 3.5, the far chunks go from 4.1, the chunks
 * go from 9.2 to 27.2 (each by `ulWhen`, the pass's `ul_when`, so the real ones go on the tick the picture does), the reload from
 * 32.2 over 4.55 s, the finale at 36.75.
 *
 * <p>Entry points: `UlPlan.plan` from `Strike.startTimed`; `UlHand.start` (the void's carry and the plates' anchor, played beside
 * the plan as lib.rs does: a `Plan.HandTick`); `UlGeo` read by `uplink/Catalog`; `UlLand.TEX`/`ULF_MAT` by `client/BlockAtlas`.
 * Files (README.md maps them function by function):
 * <ul>
 * <li>`UlPlan`: the plan: the table, sounds, shakes, the forceload and each real chunk's edit and kill on its tick.</li>
 * <li>`UlGeo`: the clock and schedule (`ulWhen`, `ulReal`, `ulTable`, `ulChunk`, the forceloads).</li>
 * <li>`UlLand`: the falling land the pass draws (when each tile goes, its directories, its materials).</li>
 * <li>`UlSounds`: the sounds' schedule. `UlMath`: glibc's `logf`/`powf` and the Rust's f32 handling the directories lean on.</li>
 * <li>`UlHand`: what it does to the firer each tick; `UlAnchor`: the anchor the plates keep clear of; `UlVoid`: the void's carry.</li>
 * </ul>
 *
 * <p>Checks: `UlLandTest`, `UlMathTest`, `UlScheduleTest`, `UlSoundsTest`, `UlVoidTest`; `python3 tools/parity/compare.py
 * unloading --java` (near, close, on, far, noterrain, farout); `runGameTest -Plaser=unloading`. It deletes whole chunks, chests and
 * all: only in a throwaway world.
 */
package dev.orbital.unloading;
