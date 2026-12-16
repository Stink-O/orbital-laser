/**
 * The Sky Breaks (laser 17, class ORBIT; Rust 0.5.18's {@code skybreak.rs}, {@code sb_lift.rs}, {@code sb_lodge.rs},
 * {@code sb_hand.rs}, {@code sb_sounds.rs}): no beam. A disc of the land tears free and rises into the sky, the sky cracks like a
 * pane struck, its middle falls out, huge panes of sky break free and come down round the target as real blocks, and at the end
 * a hand comes back down through the hole and slams a fist into the land.
 *
 * <h2>Timeline (strike seconds)</h2>
 * <ul>
 * <li>0.08 the ring cracks round the disc ({@code SbLift.LF_RING}); 0.55 the island cut out of the world ({@code LF_CUT}, waits
 *   for its land until {@code LF_CUT + 0.25}); 0.6 it tears free; 2.0 it climbs; 4.2 it touches the sky, 5.15 it is in, 5.3 the
 *   star crack, 5.4 the ripple; 7.0 something presses on the sky from behind, 8.35 it curls, 8.75 it punches through
 *   ({@code SbMesh.SB_LEAD}; the pass's own beats).</li>
 * <li>9.0 the first crack ({@code SB_CRACK}); 9.03 the shattered middle falls out ({@code SB_COLLAPSE}); 10.0 the first shard
 *   the arm drags up falls off it ({@code SbHand.SB_LET_GO}).</li>
 * <li>16.75 the first of the panes ({@code SB_FIRST}), one every 1.45 s, each sagging 1.3 s and falling 5.3 s; they stay as real
 *   land ({@code SbLodge}, {@code SbShard}).</li>
 * <li>35.1 the eye flares, 36.0 the hand comes down, 37.5 it slams the land ({@code SbHand.SB_PRESS}: its crater); 40.0 the sky
 *   heals ({@code SB_HEAL}); 49.5 the end ({@code SB_LEN}).</li>
 * </ul>
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>{@link dev.orbital.skybreak.SbPlan#plan} – the plan, called by {@code Strike} (and the parity and weight tests;
 *   {@code SbPlan.setTints} gives the parity test the biome tints).</li>
 * <li>{@link dev.orbital.skybreak.SbFragBounds#write} – on the client, from {@code client/StrikeShader}: the falling fragments'
 *   balls (the port's own; see its header).</li>
 * </ul>
 *
 * <h2>Files (Java, its Rust)</h2>
 * <ul>
 * <li>{@code SbPlan} – {@code skybreak_plan}, {@code sb_pane_events}, {@code sb_thrown}, {@code sb_hf_*}.</li>
 * <li>{@code SbMesh} – {@code Mesh}, {@code chords}, {@code sb_shards}, {@code sb_fragments}, {@code sb_crushed},
 *   {@code sb_table}, {@code sb_load_rows}, the {@code SB_*} table layout (keep it in step with skybreak.wgsl's).</li>
 * <li>{@code SbShard} – sb_lodge.rs's {@code Shard}, {@code Pose}: a pane's pose, its ground, its blocks.</li>
 * <li>{@code SbLodge} – sb_lodge.rs's {@code Lodge}, {@code sb_tick}, {@code sb_fail}: the panes as the strike goes on.</li>
 * <li>{@code SbCol} – sb_lodge.rs's {@code Col}, {@code column_of}; nuke.rs's {@code kind}, {@code LOG_X}, {@code LEAVES}.</li>
 * <li>{@code SbLift} – sb_lift.rs: the island torn out of the target and into the sky ({@code LF_*}: keep them in step with
 *   skybreak.wgsl's).</li>
 * <li>({@code dev.orbital.util.BlockTable} – hurricane.rs's {@code HU_BLOCKS}, {@code hu_block}, {@code bk_words}: every block by
 *   name and its words, shared with the Tsunami and the Hurricane (the textures' layer words are filled on the client by
 *   {@code client/BlockAtlas}). The Sky Breaks' own reader of it, {@code SbBlocks}, went in 2026-12-04.)</li>
 * <li>{@code SbHand} – sb_hand.rs's {@code Print}, {@code Hand}, {@code sb_hand_plan}, {@code hd_tick}: the fist's crater.</li>
 * <li>{@code SbArm} – sb_hand.rs's {@code Arm}: the arm's poses, handed to the pass a frame each 30th of a second.</li>
 * <li>{@code SbSounds} – sb_sounds.rs (the panes' own sounds are {@code SbPlan.paneEvents}).</li>
 * <li>{@code SbFx} – ground.rs's {@code FxMap}'s iteration order (hashbrown on a 64-bit machine): the Rust sorts a chunk list by
 *   distance with a stable sort, so chunks that tie keep the order the map listed them in; the parity dump compares a read's
 *   columns by hash, so a wrong order shows.</li>
 * <li>{@code SbUtil} – {@code vnoise} on the fuel meter, the meter, Blocks' and Plan's calls with their charges (strike.rs's
 *   {@code pcg}, {@code mh}, Rust's number handling: {@code util/RustMath}; {@code sound_from}: {@code util/SoundMath}).</li>
 * <li>{@code SbFragBounds} – the port's own (client): each falling fragment's ball, for tools/build_shader.py's [sb bound].</li>
 * </ul>
 *
 * <p>Deviations from the Rust: {@code Act::Data} (one float word of the pass's table) is a {@code Plan.Words} of one word, and
 * {@code Act::Cleanup} (a stopped strike finishing a half-built pane) has none: {@code /orbital stop} drops the pane's waiting
 * edits as it does any other's. {@code Blocks.sent} (a counter bumped as an edit goes in) is {@code Blocks.made}, a callback
 * {@code BlockEdits} calls then. The fist's jolt is the Payload's ({@code PayloadPlan.jolt}).
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code tools/parity/compare.py skybreak --java}: near, far, close, noterrain, against fresh 0.5.18 dumps (682d9c71).</li>
 * <li>{@code SkyBreakTest} ({@code SbFx}'s order against Rust's own {@code HashMap}).</li>
 * <li>{@code ./gradlew runGameTest -Plaser=skybreak} ({@code tools/tests/check.sh skybreak}).</li>
 * </ul>
 */
package dev.orbital.skybreak;
