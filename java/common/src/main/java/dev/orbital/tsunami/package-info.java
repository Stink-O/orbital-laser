/**
 * The Tsunami (laser 16, `tsunami`; Rust `mod/src/strike/tsunami.rs`, `ts_sounds.rs`, `surge.rs`): a wave 320 high and kilometres
 * wide rises beyond the target, crosses the land at ~100 blocks a second, sweeps the target away, washes over the player (and
 * carries them) and drains off, leaving mud, gravel and wreckage over a swath about 700 across.
 *
 * <p>Timeline (strike seconds, TsGeo; TS_LEN 42): the front reaches the target at 9 (TS_T), the player when it has crossed the
 * ground between (about 100 blocks a second); the land is read in the order the front reaches it and each chunk changed a second after its water is deep, all by 38.
 *
 * <p>Entry points: `TsPlan.plan` from `Strike.startTimed`; `TsCarrier` (made by `Strike` with KNOCKBACK on, ticked each server
 * tick); every carry's packets are `dev.orbital.CarryNet` (with `CarryLink`, `client/CarryClient`; registered from `Net`). Files (README.md
 * maps them function by function):
 * <ul>
 * <li>`TsPlan`: the plan (tsunami_plan): sounds, shakes, the table, the land's stages.</li>
 * <li>`TsGeo`: the wave's closed-form model (the pass keeps the same functions).</li>
 * <li>`TsLand`: the land: read, swept, scoured and strewn chunk by chunk (ts_work, ts_chunk, ponds). `TsTable`: the pass's words.</li>
 * <li>`TsBlocks`: every block by name and what the wave does to it (`data/tsunami_blocks.txt`, shared with the Hurricane).</li>
 * <li>`TsSounds`: the sounds on the strike's clock (ts_sounds.rs).</li>
 * <li>`TsSurge` (surge.rs, the carry's logic) and `TsCarrier` (plays it on the firer through `CarryLink`).</li>
 * <li>`TsUtil`: `fvnoise`, the fuel meter (`pcg`, `mh`, `smooth`: `util/RustMath`).</li>
 * </ul>
 *
 * <p>Checks: `TsunamiTest`; `CarryFeelTest` (the surge's jolt against Horizon's); `PacketCodecTest` (CarryNet);
 * `python3 tools/parity/compare.py tsunami --java` (near, far, close, noterrain); `runGameTest -Plaser=tsunami`.
 */
package dev.orbital.tsunami;
