/**
 * The Fold (laser 14, `fold`; Rust `mod/src/strike/fold.rs` and `fold_land.rs`): reality folded like paper. A liquid-metal droplet
 * stops over the target and melds into the land; the world itself folds along a crease pattern (the world warp, `client/FoldWarp`
 * and `client/warp`), shuts round the player, slams open and leaves a crater about 530 across, its scar the pattern.
 *
 * <p>Timeline (strike seconds, FdGeo; the clock starts FD_LEAD, 4 s, under 0): the droplet touches at 6, the ripples from 6.6, the
 * scoring at 12, the tear at 16, the fold at 19, the seal at 35, the beat at 40, the release at 40.5, the slams to the reveal
 * (FD_REVEAL, ~48.7), the eruption at 49.9, the warp ends at 56.7, the strike at 59.7. The land behind the hold goes in from 27 to
 * the reveal (FD_HIDDEN), unpaced by the frames.
 *
 * <p>Entry points: `FdPlan.plan` from `Strike.startTimed` (with the wheel's crease pattern); `FdLevel` (the land's level asked at
 * the start and handed to the pass, from `Strike`); `FdGeo`'s public beats and `holdAreas`, read by `Strike` (the tether) and
 * `client/FoldWarp`. Files (README.md maps them function by function):
 * <ul>
 * <li>`FdPlan`: the plan (fold_plan, land_plan, load_rows): sounds, jolts, the eruption's push, the land's chain.</li>
 * <li>`FdGeo`: the beats, the rings and creases, the wedge a bearing lies in, the ground the warp holds up.</li>
 * <li>`FdShape`: the scar: the mandala, the crater, its plates and fissures, `cut` (what each column becomes).</li>
 * <li>`FdWave`, `FdWork`: when the changes go in, and the chain of stages (`Wave`, `Work`, `Job`, fd_work; on
 * `dev.orbital.land`'s `Wave` and `LandRead`).</li>
 * <li>`FdBlast`: the edits (fd_col, fd_part, fd_fell, fd_rubble, fd_heaps, fd_thrown, fd_peel, fd_embers).</li>
 * <li>`FdLand`: the columns read from the world (rod.rs's `Column`, `Land`, ring_columns, take_in_grid with `tall`: `dev.orbital.land.Land`).</li>
 * <li>`FdLevel`: lib.rs's level survey and params[10].</li>
 * <li>strike.rs's `tidy` is `dev.orbital.Tidy` (shared); `mh`/`vnoise` and Rust's numbers are `util/RustMath`'s.</li>
 * </ul>
 *
 * <p>Checks: `python3 tools/parity/compare.py fold --java` (near, waterbomb, diagonal, far, close, noterrain; fewer stage ticks
 * accepted: `FEWER_JOBS`); `runGameTest -Plaser=fold`. No unit tests of its own; the warp's checks are the client's
 * (docs/round-2026-12-01-port/foldripple.md, foldphases.md).
 */
package dev.orbital.fold;
