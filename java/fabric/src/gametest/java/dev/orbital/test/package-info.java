/**
 * The game tests (Fabric API's, mod `orbital-test`; docs/TESTING.md has the commands and what each checks).
 *
 * <p><b>Server, headless</b> (`./gradlew runGameTest`, no graphics card): {@link dev.orbital.test.OrbitalGameTests} fires every laser
 * with terrain on, one at a time, over its own {@link dev.orbital.test.TestLand} (natural land the flat world's generator builds
 * where a test asks: `mixin/FlatLevelSourceMixin`, which also answers `getBaseHeight` with that land's ground);
 * {@link dev.orbital.test.StrikeRun} plays a strike and {@link dev.orbital.test.Analysis} checks what it left (leftovers, sky
 * light, heightmaps, the crater's shape against HOW-IT-WORKS.md) into {@link dev.orbital.test.Report} (build/tests/report.md,
 * judged against `tools/tests/leftovers.tsv` by `tools/tests/check.sh`). Each of these runs only when its switch is given, and
 * passes at once otherwise: {@link dev.orbital.test.ForceloadTests} (`-Porbital.test.forceload`: tickets never saved, an old
 * build's force-loads let go, a stop while the server is far behind), {@link dev.orbital.test.MultiStrikeTests}
 * (`-Porbital.test.multi`: several strikes at once, fires and stops), {@link dev.orbital.test.FarTargetTests}
 * (`-Dorbital.test.fartarget=FILE`: what the designator picks, its time and the chunks it loads), {@link dev.orbital.test.Footprint}
 * (`-Pfootprint=1`). {@link dev.orbital.test.EqBuilt} puts built things on the Earthquake's plates and checks them after.
 *
 * <p><b>Client</b> (`tools/ctest.sh`, needs the card): {@link dev.orbital.test.ClientStrikeTest} and `client/`, `ItemShots`.
 *
 * <p>The main code's test hooks are listed in docs/TESTING.md ("Test hooks in the main code"); nothing else in the mod is changed
 * for the tests.
 */
package dev.orbital.test;
