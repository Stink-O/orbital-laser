/**
 * The World Eater (laser 19, class EARTH; Horizon 0.5.19's {@code worldeater.rs}, {@code we_*.rs} and {@code fallgov.rs}): a
 * mountain-sized worm. Its wormsign ploughs through the land to the target, it bursts out there, arcs over, bites back into the
 * land and pours through; in the default take (HUNT) it then hunts the player, surfacing and diving again, and can swallow them.
 *
 * <h2>Timeline (strike seconds; {@code WePath}'s {@code WE_*})</h2>
 * <ul>
 * <li>SCRIPTED ({@code /orbital worldeater scripted}, 46 s, {@code WE_LEN_S}): the wormsign from 0 at 30 blocks a second
 *   ({@code WE_V_SIGN}), the dome over it from 1.5 s before the breach, the breach at 9.0 ({@code WE_BREACH}), its bellow 12.5-14.5, the bite at 19.0
 *   ({@code WE_BITE}), the tail out at 27 and in at 31, the tunnels sinking 31-40.</li>
 * <li>HUNT (the default, 90 s, {@code WeHunt.WE_HUNT_LEN}): the same first breach, then each next arch decided 1.6 s before the dive
 *   from where the player is ({@code WeHunting}, {@code WeHunt}), appended to the path and sent as table words; a dive is back in
 *   the land by 52 s at the latest ({@code LAST_T_IN}; 58 s for the one that spits a swallowed player out).</li>
 * <li>The land goes in as each hole and trench is due ({@code WeLand}, through {@code WeWorld}'s pump, a stage a tick).</li>
 * </ul>
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>{@link dev.orbital.worldeater.WePlan#plan} – the plan, called by {@code Strike} ({@code Settings.weOption}: its take and
 *   KNOCKBACK) and by the parity and weight tests; {@code WePlan.weLength} the strike's length for a take.</li>
 * <li>{@code WeHand} – the per-tick hand ({@code Plan.Hand}): the knockback as each front reaches the player, the carry of a
 *   swallowed one ({@code WeCatch}).</li>
 * <li>{@link dev.orbital.worldeater.WeQuality} – QUALITY on the server ({@code Strike} sets the tier each tick; the falling-block
 *   cap, {@code FallGov}); the client's {@code FramePace} tells it when frames run long.</li>
 * <li>On the client, from {@code client/StrikeShader}: {@link dev.orbital.worldeater.WePieces#tick} (the pieces, once a tick, into
 *   its own copy of the table) and {@link dev.orbital.worldeater.WeWarp#params} (the world warp's params).</li>
 * </ul>
 *
 * <h2>Files (Java, its Rust)</h2>
 * <ul>
 * <li>{@code WePlan} – worldeater.rs's {@code worldeater_plan}: the sign's way, the jolts, the plan's events.</li>
 * <li>{@code WePath} – we_path.rs (contract v2): the shared {@code WE_*} numbers (kept whole even where Java reads one only through
 *   the table: they are the pass's contract), the path as data ({@code words}, {@code fromWords}), {@code WeGeo}, {@code WeEye}.</li>
 * <li>{@code WeWorld} – worldeater.rs's {@code World}, {@code Live}, the holes' and runs' records and the land's pump.</li>
 * <li>{@code WeHunting} – worldeater.rs's decisions as it goes: scout, decide, plan the next arch, refine guessed heights, the
 *   catch.</li>
 * <li>{@code WeHunt} – we_land_hunt.rs: where it breaks out and dives next (pure). {@code WeUtil.selectNth} is Rust's
 *   {@code select_nth_unstable_by}, step for step (ties land as the Rust's).</li>
 * <li>{@code WeCatch} – we_land_catch.rs: a swallowed player carried inside the body and spat out (pure).</li>
 * <li>{@code WeHand} – worldeater.rs's {@code WeHand} ({@code Act::Hand}); the hand light, off in the Rust, is not ported.</li>
 * <li>{@code WeLand} – we_land.rs: sites, holes, trenches and the wormsign's buck as real blocks.</li>
 * <li>{@code WeLandBase} – what the land takes from payload.rs and strike.rs: a read column, {@code vnoise}, {@code ejecta},
 *   number formatting, {@code by_chunk}. A block's kind is the land engine's ({@code land/Land.kind}); {@code tidy_bare} is
 *   {@code dev.orbital.Tidy} with the snow left out and this laser's meter ({@code WeLand.tidyRows}).</li>
 * <li>{@code WeSounds} – we_sounds.rs: every cue, worked out from the path.</li>
 * <li>{@code WeBody}, {@code WeFx} – we_body.rs, we_fx.rs's first part: the block types the passes draw (packed as the Hurricane's,
 *   through {@code hurricane/HuBridge}; textures filled in on the client by {@code client/BlockAtlas}).</li>
 * <li>{@code WePieces} – we_fx.rs from "the pieces" on: every thrown piece, worked out on the client each tick.</li>
 * <li>{@code WeWarp} – worldeater.rs's {@code we_warp_params}, {@code we_quiet}.</li>
 * <li>{@code WeQuality} – lib.rs's {@code we_tier} and fallgov.rs: QUALITY's server side.</li>
 * <li>{@code WeUtil} – Rust's {@code as i32}, {@code hypot}, clamp as this port writes it, strike.rs's {@code bedrock_top}, the fuel
 *   meter, {@code Blocks::put}'s and {@code split_by}'s meter charge ({@code pcg}, {@code mh}, rounding: {@code util/RustMath};
 *   {@code falloff}: {@code util/SoundMath}).</li>
 * </ul>
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code tools/parity/compare.py worldeater --java}: near, far, close, noterrain, against Horizon 0.5.19 (431579c3).</li>
 * <li>{@code WePiecesTest}, {@code WeQualityTest} (fallgov.rs's own test), {@code WeSelectTest} (Rust's own
 *   {@code select_nth_unstable_by} output), {@code WeSoundsTest}.</li>
 * <li>{@code ./gradlew runGameTest -Plaser=worldeater} ({@code tools/tests/check.sh worldeater}).</li>
 * </ul>
 */
package dev.orbital.worldeater;
