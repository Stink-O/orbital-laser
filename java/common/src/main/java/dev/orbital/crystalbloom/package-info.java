/**
 * The Crystal Bloom (laser 7, `crystalbloom`; Rust `mod/src/strike/crystal.rs`): five shards punch up out of the land, then the
 * heart; the bloom runs out over the land, resonates and detonates. With terrain the land is cleared out to ~130, a geode crater
 * ~176 across and 28 deep is dug round a well to bedrock, crystal stumps stand in it, the spires' pieces come down where they were
 * thrown, nine fissures open out to ~205 and the land is frosted and strewn with shards out to 235.
 *
 * <p>Timeline (strike seconds, CbGeo): the first punch at 3.5 (one every 0.62), the bloom from 7.6, the resonance at 14, the
 * detonation at 22; the land goes in through block edits from 22, done by about 28.
 *
 * <p>Entry point: `CbPlan.plan`, from `Strike.startTimed`; `Strike` also writes the pieces' landing word (`CB_LANDED`). Files
 * (README.md maps them function by function):
 * <ul>
 * <li>`CbPlan`: the plan (crystalbloom_plan, all but `if terrain`): sounds, shakes, particles, kills, the table at 0 s.</li>
 * <li>`CbLandPlan`: everything in `if terrain { ... }`: forceloads, punches, crater, fissures, pieces, frost.</li>
 * <li>`CbGeo`: the spires, their breaks, the pieces' throws, the crater's shape (cb_*; crystalbloom.wgsl keeps them).</li>
 * <li>`CbTable`: what the pass reads from CB_TAB (cb_table), worked out once a strike.</li>
 * <li>`CbChunk`, `CbSolid`: a spire's piece as it breaks off, and a crystal as blocks (a convex solid by its planes).</li>
 * <li>`CbDig`: the land a stage at a time (cb_punch, cb_dig_cell, cb_fissure, cb_strew).</li>
 * <li>`CbRest`, `CbLanded`, `CbGround`: where the pieces come down on the ground the world gave (ground.rs's answers kept).</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared). `CbUtil`: `pcg3d`, the vector bits (`mh`, `vnoise`, `pk_cells`, `pk_load_rows`: `util/RustMath`).</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py crystalbloom --java` (near, far, noterrain; one accepted difference, a piece's landing
 * word -7.1e-15 in the Rust, 0.0 here: PARITY.md); `runGameTest -Plaser=crystalbloom`. No unit tests of its own.
 */
package dev.orbital.crystalbloom;
