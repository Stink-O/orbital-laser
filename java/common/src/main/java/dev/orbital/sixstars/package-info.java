/**
 * The Six Stars (laser 22, `sixstars`; Rust `mod/src/strike/sixstars.rs`, its land rod.rs's): a wanted level climbs to six stars on
 * the screen, the last one tears out, hangs over the target as a star of white blocks and falls on it, burning a five-pointed
 * crater about 340 tip to tip and 40 deep into the land, its points ploughed as trenches.
 *
 * <p>Timeline (strike seconds, SsGeo): the stars from 1.2 to 6.95, the last peels off at 8.2, stations at 11.2, drops at 11.8,
 * strikes at 17 (SS_HIT) and its points plough for 2.4 s; the land goes in from the strike as two waves (the carve, the lining).
 *
 * <p>Entry point: `SixStarsPlan.plan` from `Strike.startTimed`. Files (README.md maps them function by function):
 * <ul>
 * <li>`SixStarsPlan`: the plan: sounds, jolts, knockback, kills, particles, the table, the land's chain.</li>
 * <li>`SsGeo`: the clock (SS_*), the star, the table (ss_table, puffs, fragments, debris) and heightfield (the Payload's `PlTable`
 * steps, its own shelter).</li>
 * <li>`SsShape`: the star-shaped crater and what the blast makes of each column.</li>
 * <li>`SsLand`: the columns read (rod.rs's, `dev.orbital.land.Land`, over its own square: 272 round in 52 rings).</li>
 * <li>`SsWave`, `SsWork`: the waves, and the chain of stages (on `dev.orbital.land`'s `Wave`, `LandRead`, `Chain`). `SsBlast`: the edits, felled trees, rubble, thrown blocks.</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise`/`pk_load_rows` and Rust's numbers are `util/RustMath`'s.</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py sixstars --java` (near, far, close, behind, noterrain against 0.5.18; fewer stage ticks
 * accepted); `runGameTest -Plaser=sixstars`. No unit tests of its own.
 */
package dev.orbital.sixstars;
