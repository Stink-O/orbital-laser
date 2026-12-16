/**
 * The Orrery (laser 25, class ORBIT; a working title, the key is in few places: docs/orrery-port/PLAN.md section 4 lists them;
 * Horizon branch {@code orrery}, 86835718): the land within 84 blocks of the target is torn into 18 islands that rise as the real
 * blocks they are, circle the sky on two counter-turning rings round a small sun over a clockwork the beam woke under the land, spin
 * up, and fall one after another into a crown of leaning slabs round a deep crater. The game's own terrain is what flies (a world
 * warp moves every vertex of an island with it, entities included), lit and textured as the game draws it.
 *
 * <p><b>This package is stage 0 of the port: the skeleton and the frozen interfaces five packages of work are written against in
 * parallel.</b> Everything marked <i>Frozen</i> here has its final signatures, field layout and Javadoc; a body that says "package X"
 * throws {@code UnsupportedOperationException("stage 0: ...")} until that package writes it. Change a frozen signature only by
 * agreement (the lead): the other four packages are coding against it. A signature that is a guess from the Rust (flagged "guess")
 * may change if its owner finds the Rust asks for more, and then tells whoever calls it.
 *
 * <h2>Timeline (strike seconds, {@code OrGeo})</h2>
 * Beam 0; cracks 0.6 to 2.9; the machine bursts up 1.9; islands lift 3.4; orbit from 5; spin-up 23; arms snap 27.5; gears shear
 * 28.6 / 29.8 / 31.0 / 32.2; middle island falls 35.2; star bursts 37.6; the real blocks swapped in under the flash 37.78; the sky at
 * rest 47.6; end 52 ({@code OR_LEN}). Horizon's docs/HOW-IT-WORKS.md, "The Orrery", says it beat by beat.
 *
 * <h2>Who owns what</h2>
 * <table>
 * <caption>The six packages of work (docs/orrery-port/PLAN.md section 3)</caption>
 * <tr><th>pkg</th><th>scope</th><th>files (in dev.orbital.orrery unless noted)</th><th>Rust</th></tr>
 * <tr><td>A</td><td>plan, geometry, landing</td><td>{@code OrGeo}, {@code OrQuat}, {@code OrPlan}, {@code OrLand} (and any {@code OrLand*}), the
 *   {@code LaserSpec} entry, {@code OrFacts}' producers ({@code OrGeo.part}) and {@code OrGeo.apply}</td><td>orrery.rs</td></tr>
 * <tr><td>B</td><td>machine, boxes, the shadows, the wreck and its ending, the rider, the post-strike tick</td><td>{@code OrMachine},
 *   {@code OrShadow}, {@code OrWreck}, {@code OrHand}, {@code OrNet}</td><td>or_machine.rs, or_shadow.rs, or_wreck.rs, lib.rs's
 *   orrery_tick, wreck_tick and the input hook</td></tr>
 * <tr><td>C</td><td>sounds, cracks, rubble's geometry, the wheel</td><td>{@code OrSounds}, {@code OrCracks}, {@code OrDebris}; the sounds
 *   ({@code assets/orbitallaser/sounds/orrery/}, {@code sounds.json}, {@code lang}), the wheel's {@code LaserUi}, {@code Catalog},
 *   plate, icon and footprint, the {@code /orbital skysound} setting</td><td>or_sounds.rs, or_cracks.rs, or_debris.rs, catalog.rs</td></tr>
 * <tr><td>D</td><td>pass wiring, table, client driver, warp, hold, rider's view, entities</td><td>{@code OrTable}; in {@code dev.orbital.client}:
 *   {@code OrClient}; the mixins that carry entities and block entities with an island; {@code OrWords}' upkeep against the shader;
 *   the pass in {@code Looks}, {@code TableWriters}, {@code StrikeShader}</td><td>shaders/orrery.wgsl, orrery_warp.wgsl, lib.rs's frame</td></tr>
 * <tr><td>E</td><td>box renderer, GPU rubble, their lifetimes</td><td>in {@code dev.orbital.client.render}: {@code OrGpuRender} (and its pipelines,
 *   buffers, shaders under {@code assets/orbitallaser/shaders/core/}, mixins)</td><td>the fork's gfx/boxes.rs, boxes/shading.rs, mod_blocks.wgsl, debris.rs</td></tr>
 * <tr><td>F</td><td>parity, golden frame dumps, game tests, perf, Sodium/Iris/DH/NeoForge QA, a Mac check</td><td>tests and tools</td><td></td></tr>
 * </table>
 * <b>Frozen in stage 0 (by the lead's design; no package changes these alone):</b> {@code OrWords} (every word offset), {@code OrFacts}
 * (the server's facts and their encoding), {@code OrRender} and {@code FakeOrRender} (the renderer's calls), {@code OrGeo}'s constants,
 * fields and method signatures, {@code OrQuat}, {@code OrBuf}, {@code OrFloats}, {@code OrMachine}'s, {@code OrShadow}'s,
 * {@code OrCracks}', {@code OrDebris}' and {@code OrSounds}' public signatures, {@code OrPlan.plan}, {@code OrTable.write}, and
 * {@code OrClient}'s hooks. Everything else a package adds is its own (private, or a new file of its own with its package's letter in
 * its header).
 *
 * <h2>The dataflow: server to client</h2>
 * Horizon is one process: the plan makes the islands, and lib.rs's frame reads them (a thread-local) and gives the game
 * {@code pass_data(t)}, {@code warp_data(t)}, the boxes' poses and the rubble each frame. The port has a server that may be another
 * machine, so:
 * <pre>
 *   SERVER (OrPlan, in the strike's plan)                          CLIENT (OrClient, once a frame; one OrGeo a strike)
 *   OrGeo.of(block, me, seed, terrain)  ......................... OrGeo.of(...) from the announcement (Net.StrikeFx), the same
 *   the surveys, the land read, the cracks' walk, the shade,
 *   the landing simulation work the FACTS out: OrGeo's land,
 *   rest, knocks, cracks, shade; the rubble
 *   each as it is done:  OrGeo.part(kind).encode()  --Plan.Words(FACTS_AT + at)--> table words --> OrFacts.decode --> OrGeo.apply(part)
 *   and the plan's own events: blocks, commands, sounds, shakes     OrGeo.warpData(t)  -> WorldWarp.data, params, zone, on/off, hold
 *                                                                    OrGeo.passWords(t) -> OrTable.write -> the pass's table
 *                                                                    OrMachine.boxes(g) once, poses(g, t) each frame -> OrRender
 *                                                                    the RUBBLE batches -> OrRender.setDebris once each, setDebrisClock(t)
 *                                                                    the rider's view offset, the camera, the entities with an island
 * </pre>
 * <b>The rule: the client never works out anything that depends on the land or runs a simulation or a walk; it only evaluates closed
 * forms ({@code pose}, {@code cell}, the machine's poses...) over the announcement's numbers and the facts.</b> So the server and every
 * client agree to the bit whatever their JVMs' maths, and a client that joins late has the same. {@code OrGeo.of} is a closed form
 * of {@code (block, me, seed, terrain)}: the seed points, when each island lifts and falls, how each heaves, who rides. The facts
 * are {@link dev.orbital.orrery.OrFacts}' parts: LAND (the islands' depths, where each lands and rests), GEARS, KNOCKS and CONTACTS (the
 * landing simulation's), CRACKS (the fracture's splits and map, the dust), SHADE (the shadow map) and RUBBLE (the pieces, in batches
 * of 4,096). Each part is {@code [length, payload, stamp]} at a fixed place of the facts' block ({@code OrWords.FACTS_AT} in the
 * strike's table), so a part is read only whole and read again when its stamp changes; the server sends the block's header first
 * ({@code OrFacts.header()}), each part when its stage is done, and a part that grows (the knocks, the contacts, a rubble batch
 * still filling) whole again. A part that has not come is {@code null} in the client's geo and the picture does without it as the
 * Rust's does before the stage ran.
 *
 * <h3>Two traps in it (package D)</h3>
 * <ol>
 * <li><b>The pass guards its parts by the table's length</b> ({@code arrayLength(&mod_data)}; the length word of the texture's
 *   last row here). The facts lie past {@code PASS_LEN}, so the table's own length is not the pass's, and the pass reads a shade that
 *   is not there if it is handed the table's. <b>Settled (package D, D1): the length is told to the table's texture separately; the
 *   array is never cut.</b> Cutting the array each frame (the first idea) loses a part that is half in when it is cut: the facts
 *   arrive as table words in packets, and {@code StrikeShader.putWords} grows the array again from the cut one. Reading
 *   {@code OrWords.LEN_AT} through a build step would regenerate the three generated shaders and add a read to every pixel. So:
 *   {@code OrTable.write} puts {@code OrGeo.passWords(t)} into {@code [0, PASS_LEN)} of the table (zeroing what it no longer has: the
 *   cracks' words at 6.2 s) and reports the length of those words in {@code changed[OrTable.LENGTH]}; {@code OrClient.table} hands it to
 *   {@code Look.Table.length}, and {@code LiveStrike.upload} writes it into the length texel ({@code md_len()}) in place of the words'
 *   count. The pass therefore sees exactly the Rust's length (ending at the shadow poses until the shade is baked, and so on) and the
 *   facts stay in the table where they were sent, read by {@code OrFactsReader} (two reads a part a frame, decoded only when a part's length or
 *   stamp word changes). {@code OrWords.LEN_AT} stays reserved and unused. Held to the golden by {@code OrTableTest} (the words, the
 *   length, the range that changed) and {@code OrClientPathTest} (the facts through the table to a real geo to the pass's words).</li>
 * <li><b>The facts' transport may be a packet of B's {@code OrNet}</b> instead of table words: the encoding is the same
 *   ({@code OrFacts.Part.encode()}, offsets from the block's start, 0 in a packet), and the table then holds the pass's words only.
 *   Table words are what the lead chose (late joiners, one path with every other laser's words); a packet is the way out if the
 *   table's size (the rubble: up to 920,000 words, 3.7 MB, in 16 batches) is a problem.</li>
 * </ol>
 *
 * <h2>Who calls whom</h2>
 * <pre>
 *   LaserSpec ----------------------------------------------------------------------> OrPlan.plan                       (A)
 *   OrPlan ------> OrGeo.of / landings / setCracks / noteEvents / addKnock / addContacts / part                          (A)
 *          ------> OrCracks.Walk.part, finish  /  OrShadow.Shade.part                                                   (C / B)
 *          ------> OrMachine.gearLooks, gearSeats, wreck, events                                                        (B)
 *          ------> OrWreck.stages                                                                                       (B)
 *          ------> OrDebris.lips, island, waterfalls  (and its own rubble from the landing simulation)                  (C)
 *          ------> OrSounds.cues, skySound                                                                              (C)
 *          ------> OrFacts.header, Part.encode, split  -> Plan.Words                                                    (A)
 *   OrGeo.passWords -> OrMachine.sparks, solidWords  /  OrShadow.Shade.poses  /  OrWords' layout                        (A calls B)
 *   OrGeo.pose (island 0's yaw) -> OrMachine.driveTurn                                                                   (A calls B)
 *   OrGeo.warpData, OrGeo.pose, OrGeo.cell  <- OrClient (warp, rider), OrMachine (the arms follow the islands)           (D, B call A)
 *   TableWriters.orrery -> OrClient.table -> OrFacts.decode -> OrGeo.apply -> OrTable.write -> OrGeo.passWords           (D)
 *   StrikeShader -> OrClient.begin / frame / end;  CameraMixin -> OrClient.viewOffset;  NetClient -> OrClient.register    (D)
 *   OrClient -> OrRender.setBoxes (OrMachine.boxes) / setBoxPoses (OrMachine.poses) / setDebris (RUBBLE) / setDebrisClock    (D calls E)
 *   OrClient -> WorldWarp.set("orrery") / params / data / on / holdWorld, BlockEdits.hidden, WarpCull.zone                  (D)
 *   OrHand (a Plan.Hand), OrWreck's tick and its use hook, OrNet's packets                                                 (B; D takes the packets)
 * </pre>
 *
 * <h2>What each package produces and consumes</h2>
 * <ul>
 * <li><b>A</b> produces the plan ({@code List<Plan.Ev>}), the facts' parts (from a geo it has worked out), {@code OrGeo}'s every
 *   method, {@code warpData(t)} (216 floats, 12 an island) and {@code passWords(t)}; consumes the machine's, shade's, cracks'
 *   and rubble's functions (B, C) to assemble the pass's words and the plan; the facts' sizes are bounded by {@code OrWords}.</li>
 * <li><b>B</b> produces {@code OrMachine.boxes/poses} (boxes within {@code OrRender.MAX_BOXES}, groups within {@code MAX_GROUPS}),
 *   {@code events}, {@code sparks}, {@code solidWords}, the shade, the wreck's blocks and boxes, the rider's state; consumes
 *   {@code OrGeo.pose/apply/cell} and the facts the geo holds.</li>
 * <li><b>C</b> produces the cracks' walk and {@code Cracks} (its pass words and splits), the rubble's pieces, the sound cues, the
 *   wheel's pieces; consumes {@code OrGeo} (the islands, their times, the lands).</li>
 * <li><b>D</b> produces the client's frame (the warp's params and data, the table, the hold, the view's offset, the calls to the
 *   renderer) and the entity transform of an island; consumes {@code OrGeo} (rebuilt from the announcement and the facts),
 *   {@code OrMachine}, {@code OrFacts}, {@code OrWords}.</li>
 * <li><b>E</b> consumes {@code OrRender}'s calls and draws them; produces nothing the others read.</li>
 * </ul>
 *
 * <h2>The rubble and the cracks (package C): what the plan calls</h2>
 * <b>The order of the rubble is the Rust's, and the golden's every 97th piece depends on it.</b> The plan keeps one {@code OrFloats} and appends,
 * in the stages the Rust has: {@code OrDebris.lips(geo, rubble)} once, at the first tick, after {@code geo.setCracks(walk.finish(geo))} and
 * before the survey has set any island's depth ({@code base} still the default: the lips are made with it, as the Rust's are);
 * {@code OrDebris.island(geo, i, rubble)} for each island 0 to 17, a stage each (0.6 + 0.08 i seconds); {@code OrDebris.waterfalls(geo,
 * part, rubble)} in four parts, part p the land read's water blocks {@code skip(p).step_by(4)} (3.0 + 0.06 p); and the landing simulation's
 * own pieces in batches, between those as its progress has it. Each island's pieces are made from the geo <i>as it is when the stage runs</i>
 * (its knocks so far, its landing, its depth): a stage run later may give other pieces, as the Rust's do (the golden's islands saw 0 to
 * all of their knocks, and the simulation's first batch lay before island 13 to 16). {@code OrDebrisTest} holds lips, islands and
 * waterfalls to the golden's samples to the bit. The cracks: {@code Walk w = new Walk(); w.part(geo, 0); w.part(geo, 1);
 * Cracks c = w.finish(geo); geo.setCracks(c);} (two stages; the walk reads {@code geo.cell2} and {@code geo.seeds} only);
 * {@code c.arrive(x, z)} and {@code c.cutAt(x, z)} for the stamps' times, {@code c.lip(from, angle)} for where a crack's edge is,
 * {@code c.owner}/{@code c.edge} for the shadows' map. What the landing simulation's pieces are made with (this is package C's, from
 * {@code or_debris.rs}; the plan has no copy of it):
 * <pre>
 *   OrDebris.kindOf(blockName) -> Kind(kind, what)     K_AIR K_GROUND K_LEAF K_LOG K_WATER K_PLANT; what: SOIL SANDY ROCKY SNOWY CLAY (ROCK: the pit's floor), or a tree's wood 0 oak 1 spruce 2 birch
 *   OrDebris.matBlock(mat, dice)   -> palette index    a piece of ground of that kind, thrown (one dice draw)
 *   OrDebris.woodBlock(wood, leaf) -> palette index    a tree's log or leaves
 *   OrDebris.blockOf(blockName)    -> palette index    a block broken off an island, as itself or the nearest the palette has
 *   OrDebris.skinBlock(mat, n, deep) -> block name     the broken ground left where something ploughed (n 0 to 1 picks, deep under the old ground)
 *   new OrDebris.Dice(seed)        f(), range(a, b)    {@code OrGeo.h(seed, n, 11, 77)}, n counting up from 1: one stream, taken in the Rust's order
 *   OrDebris.piece(out, p, born, v, g, size, spin, block, rest, life, drag)   one piece, appended; OrDebris.BLOCKS the palette, WATER = 10
 * </pre>
 * {@code OrDebris.island} and {@code lips} use {@code OrPow} (glibc's {@code powf}), {@code OrMath}'s sine and cosine and glibc's {@code hypotf}
 * as the Rust does, so the pieces are the Rust's to the bit; a plan that makes its own pieces with {@code Math.pow} or {@code (float) Math.sin}
 * is a few ulps off the golden.
 *
 * <h2>Rules for everyone</h2>
 * <ul>
 * <li><b>One object a strike, never a global</b>: the Rust's thread-locals ({@code GEO}, {@code EVENTS}, {@code DEBRIS}, the wreck's
 *   {@code PENDING} and {@code LIVE}) become fields of an object a strike or a server owns. Two strikes, or a server and a client in one
 *   JVM, never meet in a static.</li>
 * <li>A new file's header names its package letter and its Rust counterpart. The fuel meter (as {@code ClUtil}, {@code UlMath}...)
 *   counts the heavy loops: a stage stays well under a tick ({@code OrLand}'s note).</li>
 * <li>The sound events are {@code orbitallaser:orrery.NAME}; the sound files, subtitles and wheel pieces are C's. Build an id from
 *   {@code OrbitalMod.id(...)}, never a literal.</li>
 * <li>The wreck's fittings and run ({@code OrWreck}) are B's; a change to them goes through the lead.</li>
 * <li>The wheel's goldens ({@code UplinkGoldenTest}, {@code GeoTest}, {@code catalog.txt}) are Horizon's frames of its 26 lasers
 *   (the branch with the Orrery, {@code tools/parity/orrery-wheel/}), the Unloading and the Orrery with them; its wheel pieces are all
 *   made ({@code LaserUi} line, plate, icon, measured footprint), so the tests that hold every laser to them hold it too.</li>
 * </ul>
 *
 * <h2>The pass</h2>
 * {@code shaders/post/orrery.fsh} (FULL) and {@code orrery_half.fsh} + {@code orrery_join.fsh} (QUALITY FAST: the half-size stage) are
 * generated by {@code python3 tools/build_shader.py orrery --orbital-laser PATH} from Horizon's {@code mod/shaders/orrery.wgsl}, its
 * world warp {@code shaders/warp/orrery_{vertex,fragment}.glsl} by {@code python3 tools/build_warp.py orrery --orbital-laser PATH}
 * ({@code PATH} a checkout of the Horizon repository's branch {@code orrery} or later; never edit the output). The one port change
 * in the build is {@code U32_INDEX} (the pass indexes its table with signed integers; {@code md_at} takes an unsigned one). Its row in
 * passes.txt ({@code orrery orrery table half orrery}), its entry in {@code client/fx/Looks} ({@code STOOD} params, the game's own
 * sky colour, {@code TableWriters::orrery}) and its warp ({@code Look.Warp.ORRERY}, {@code WorldWarp.NAMES}) are in.
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code OrWordsTest} (the layout against the generated pass), {@code OrFactsTest} (every part's round trip, its damage, its
 *   room), {@code OrGeoTest} (the numbers shared with the warp), {@code OrRenderTest}, {@code WarpNamesTest} (client tests: the warps'
 *   lists agree).</li>
 * <li>Later: {@code tools/parity/compare.py orrery --java} for the plan's events (Horizon's dumps of 86835718: package F);
 *   a golden test of {@code passWords}/{@code warpData}/the machine's poses and boxes at about 15 times for two seeds (F);
 *   {@code ./gradlew runGameTest -Plaser=orrery} (the game test's spec and method are in: it passes once the plan is).</li>
 * </ul>
 */
package dev.orbital.orrery;
