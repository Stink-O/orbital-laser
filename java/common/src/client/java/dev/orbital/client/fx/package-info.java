/**
 * The strikes' looks on the client: one descriptor a laser of how its strike is drawn, read in one place.
 *
 * <ul>
 * <li>{@link dev.orbital.client.fx.Looks}: every laser's {@link dev.orbital.client.fx.Look} (its pass, what its Frame block's params
 * hold, its flags, the world warp it drives, where its table names block sprites, its look-similar files, the table words its client
 * writes), joined to its row of the strike passes' list, {@code assets/orbitallaser/data/passes.txt} in the main resources (read by
 * {@code dev.orbital.uplink.PassList}): which pass each laser draws, which passes read a table, which have a QUALITY FAST half-size
 * stage, which world warp each drives. tools/build_shader.py reads the same file (its PASSES, TABLE and HALF), and the wheel
 * (uplink/LaserUi's halfStage and bendsLand).</li>
 * <li>{@link dev.orbital.client.fx.TableWriters}: the words of a strike's table the client works out itself once a frame (the Black
 * Hole's debris, the Meteor Storm's meteors, the Earthquake's falls' plates, the Colossi's pieces, the Supervolcano's balls, the Sky
 * Breaks' fragments' reach, the World Eater's pieces), each a laser package's arithmetic, called before the table goes up.</li>
 * </ul>
 *
 * <p>Entry points: {@code Looks.of(laserIndex)} (a strike's Net.StrikeFx.laser), {@code Looks.byKey(key)}, {@code Looks.passOf(index)},
 * {@code Looks.readsTable(pass)}, {@code Looks.hasHalf(pass)}. Read by client/StrikeShader and the classes it is split into
 * (LiveStrike, StrikePasses, StrikeFrame, StrikeDraw, StrikePrime), client/BakeAhead, client/SafeMode, client/ClientState,
 * client/BlockAtlas.
 *
 * <p>Rust: lib.rs's {@code pass_of} (which pass a laser draws) and the per-laser branches of its {@code frame} (each laser's sixteen mod
 * params); mod/build.rs and src/passbuild.rs build every pass, which tools/build_shader.py mirrors.
 *
 * <p>Tests (src/clientTest, in {@code ./gradlew check}): LooksTest (every laser has one look and one row, and each look agrees with
 * its pass, each warp is its row's), PassListsTest (the list, the jar's programs and build_shader.py's own lists agree),
 * BlockAtlasTest (the looks that name sprites are build_shader.py's ATLAS, at the plans' own offsets), InlineAllTest; in src/test,
 * PassListTest (the wheel's half stage and bent land are the list's).
 *
 * <p>A new laser: a row in passes.txt naming its key (and its warp, if any), and an entry in {@code Looks.entries()} (with
 * {@code .atlas(...)} if its pass samples the block atlas, and a layout in Look.Atlas and BlockAtlas.pack); then build its pass with
 * {@code python3 tools/build_shader.py PASS --orbital-laser PATH}.
 */
package dev.orbital.client.fx;
