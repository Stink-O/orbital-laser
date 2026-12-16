/**
 * The Planet Killer (laser 6, `planetkiller`; Rust `mod/src/strike.rs`'s `planetkiller_plan` and `pk_*`): seven towers grind up
 * round the horizon and strike a ring of light over the target; a beam comes down it and the land burns, then the nexus drops into
 * the crater and bursts. Flattened to 340, a crater 480 across (terraced walls 60 deep, floor 80, an open shaft 80 across to
 * bedrock), a rim to 340, chasms to ~400, charred land and rubble to 380.
 *
 * <p>Timeline (strike seconds, PkGeo): the towers rise 0.7-2.25, ignite 3.05-5.45, the ring merges at 7.6, the bolt drops at 8.4,
 * the beam hits at 8.5 and the land bursts at 9; it cuts out at 17.65 and the nexus pops at 18.55. The crater, rim and charred land
 * go in through block edits, done about 25 s in; the fissures' commands soon after.
 *
 * <p>Entry point: `PkPlan.plan` from `Strike.startTimed`. Files (README.md maps them function by function):
 * <ul>
 * <li>`PkPlan`: the plan: sounds (the towers' through `StrikeViewers.followingSound`), shakes, particles, kills, forceloads, the land.</li>
 * <li>`PkGeo`: the PK_* numbers and shapes (emitters, cracks, depth, the land's times, the forceloads).</li>
 * <li>`PkStone`: the rock and the walls', floor's and shaft's shapes. `PkDig`: the crater and the land blown flat.</li>
 * <li>`PkRim`: the rim, charred land, rubble, fissures and ejecta.</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise`/`pk_load_rows` and Rust's number handling are `util/RustMath`'s.</li>
 * </ul>
 * The pass reads no table.
 *
 * <p>Checks: `python3 tools/parity/compare.py planetkiller --java` (near with terrain, 3.2 million runs; far, close, noterrain);
 * `PkStageTimes` (parity tag) prints the stages' work per tick; `runGameTest -Plaser=planetkiller`.
 */
package dev.orbital.planetkiller;
