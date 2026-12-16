/**
 * The Carpet Bomb (laser 18, `carpetbomb`; Rust `mod/src/strike/carpet.rs`): a bomber high overhead lets go a stick of thirteen
 * bombs that walk a line of blasts across the land towards the player, the last the biggest, at least 100 blocks short of them.
 *
 * <p>Timeline (strike seconds): the bomber out of the haze at 0.3, the stick let go from 4.4 over 1.8 s, the first blast at 7.0,
 * then one every 0.6 s (the last 1.0 s after the one before). Each blast's land goes in as it strikes.
 *
 * <p>Entry point: `CpPlan.plan`, from `Strike.startTimed`. Files (README.md maps them function by function):
 * <ul>
 * <li>`CpPlan`: the plan (carpet_plan): sounds, jolts, knockback, kills, particles, forceloads, the table, the land's stages.</li>
 * <li>`CpGeo`: the stick (where and when each bomb strikes), the bomber, the wind, the pass's words (CP_*; carpetbomb.wgsl).</li>
 * <li>`CpBlast`: one blast's shapes (carpet.rs's `Blast`; payload.rs's `scorched` and `ejecta` are `payload/PlShape`'s).</li>
 * <li>`CpLand`: the land along the line, as read and as the blasts before left it (carpet.rs's `Land`).</li>
 * <li>`CpStages`: one blast's edits, a band of rows a stage (cp_blast_rows, cp_tidy, cp_felled, cp_rubble_and_thrown).</li>
 * <li>(`payload/PlLand`: the columns read from the world, payload.rs's `Column` and take_in_each, as carpet.rs uses payload.rs's;
 *   the package's own copy, `CpColumns`, went in 2026-12-04.)</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `pcg`/`mh`/`vnoise` and Rust's number handling are `util/RustMath`'s.</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py carpetbomb --java` (near, far, close, behind, noterrain); the server game test
 * `tools/capped.sh ./gradlew runGameTest -Plaser=carpetbomb`. No unit tests of its own.
 */
package dev.orbital.carpetbomb;
