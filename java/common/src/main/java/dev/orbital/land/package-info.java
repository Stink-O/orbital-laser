/**
 * The shared land engine of the lasers whose land work is rod.rs's (the Rod from God, the Nuke, the Convergence, the Six Stars, the
 * Fold): the land read from the world, the wave of rings its changes go in by, the chain of stages that works it out a tick at a
 * time, and the small helpers round a part's edits. In the Rust these are rod.rs's types, which sixstars.rs and fold_land.rs share
 * and nuke.rs and convergence.rs copy; here all five use one copy.
 *
 * <h2>What lives here</h2>
 * <ul>
 * <li>`Land`: rod.rs's `Kind`, `Column`, `Land`, `ring_columns`, `take_in_grid`, `wet_near`. Each laser's land is a subclass
 * holding only its Rust constants (`RdLand`, `NkLand`, `CvLand`, `SsLand`, `FdLand`: READ, BELOW, ABOVE, PARTS; the Fold with
 * `tall`).</li>
 * <li>`LandRead`: the land's read as a chain does it a stage at a time: the rings asked, the answers taken in, the columns not
 * loaded asked again a ring at a time until they come or the laser gives up; `ready()` for the jobs that wait on it.</li>
 * <li>`Wave`: rod.rs's `Sector` (a part of a ring and its columns) and `sectors`; each laser's wave implements `at(r)`, its own
 * times (`RdWave`, `NkWave`, `CvWave`, `SsWave`, `FdWave`).</li>
 * <li>`Chain`: the chain's loop (the first jobs that can go, in order, within the stage's budget); the jobs, their costs and
 * when they can go are each laser's (`RdWaveWork`, `NkWaveWork`, `CvWaveWork`, `SsWork`; `FdWork` keeps fold_land.rs's own loop,
 * which counts the Rust's fuel meter).</li>
 * <li>`Due`: edits sorted into the ticks they go in at (rod.rs's `Due`).</li>
 * <li>`Hanging`: round a part's tidy: whether it needs one, what each column was made, the tidy's runs cut to what the read saw.</li>
 * </ul>
 *
 * <h2>What stays in each laser</h2>
 * Its shape (`*LandShape`/`SsShape`/`FdShape`: what a column becomes, the bowl, the rim, the char; the Rust keeps one a file),
 * its constants and timings, its wave's times, its blast's edits (`*Blast`) and its jobs, so a change to one laser's Rust file still
 * ports to its own Java files. Where a laser's Rust differs (the Fold's `tall` read and meter, the Nuke's flash read, the
 * Convergence's lava), the difference stays in that laser, or is a parameter here.
 *
 * <h2>Checks</h2>
 * `python3 tools/parity/compare.py LASER --java` for rod, nuke, convergence, sixstars, fold (every scenario); `GoldenPlanTest`
 * (GOLDEN_SET=all); `LandBenchTest` (what the five plans cost to work out); `tools/tests/check.sh LASER` (the server game test).
 */
package dev.orbital.land;
