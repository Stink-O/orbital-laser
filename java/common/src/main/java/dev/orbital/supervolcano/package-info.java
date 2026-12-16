/**
 * The Supervolcano (laser 15, class EARTH; Rust 0.5.18's {@code volcano.rs}, {@code vc_*.rs}): a small satellite's beam melts a
 * hole through the crust, the land splits in a ring and a mount ~800 across swells, then it erupts (a column to 1,800 blocks, lava
 * bombs, lightning, a darkened sky) and collapses: a wall of ash rolls out over the land and leaves a caldera ~560 across. The vent
 * is moved to at least {@code VC_NEAR} (1,000 blocks) in front of the player ({@code VolcanoPlan.vent}, from {@code Strike}).
 *
 * <h2>Timeline (strike seconds, {@code VolcanoPlan}'s {@code VC_*})</h2>
 * <ul>
 * <li>4.5 the beam hits ({@code VC_HIT}); 6.0 the ring cracks; 7.0 the mount swells ({@code VC_SWELL}; drawn only:
 *   {@code VcMount}); 17.0 the hush; 18.0 the eruption ({@code VC_ERUPT}).</li>
 * <li>19.0-36.0 the lava bombs and their craters; from 19.5 the ten biggest plates' ground asked, landing as real blocks
 *   ({@code VcLodge}, {@code VcSlab}); 26 the lightning; 36 the sky dark.</li>
 * <li>50.0 the collapse ({@code VC_COLLAPSE}): the wall of ash goes out ({@code vcFront}) and the land goes in behind it
 *   ({@code VcLand}); 66 {@code VC_LIFT} and 80 {@code VC_RED} (the pass's and the sounds' late beats); 88 the end
 *   ({@code VC_LEN}).</li>
 * </ul>
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>{@link dev.orbital.supervolcano.VolcanoPlan#plan} – the plan, called by {@code Strike} after {@code VolcanoPlan.vent} has
 *   moved the target (and by the parity and weight tests; {@code ventShift} is the game test's hook to leave it).</li>
 * <li>{@link dev.orbital.supervolcano.VmBalls#write} – on the client, once a frame, from {@code client/StrikeShader}: balls round
 *   the mount's objects for the pass's skip (the port's own; see its header).</li>
 * </ul>
 *
 * <h2>Files (Java, its Rust)</h2>
 * <ul>
 * <li>{@code VolcanoPlan} – volcano.rs's {@code volcano_plan}: the beats, the vent, the shaking, the knockback, the bombs' craters,
 *   the height field's stage ({@code VcHf}).</li>
 * <li>{@code VcHf} – volcano.rs's {@code Hf}: the land's heights round the vent as the world last gave them.</li>
 * <li>{@code VcMount} – vc_mount.rs: the mount the pass draws over the real land (from {@code VM_BASE}: keep it in step with
 *   volcano_mount.wgsl's {@code VM_*}).</li>
 * <li>{@code VcLodge} – vc_lodge.rs's {@code Lodge}, {@code vl_plan}, {@code vl_tick}: the plates as the strike goes on;
 *   {@code VcSlab} – vc_lodge.rs's {@code Site}, {@code Pose}, {@code Rock}, {@code Slab}: a plate and the blocks it makes.</li>
 * <li>{@code VcLand} – vc_land.rs: the read of the land, the chunks' order and the stages; {@code VcLandShape} – vc_land.rs's
 *   {@code Shape}, {@code Grid}, {@code Ctx}: the caldera, walls, rim, ash, dust and trees column by column.</li>
 * <li>({@code sinkhole/ShMats} – sh_land.rs's {@code Class}, {@code MATS}, {@code material}: the mount reads the Sinkhole's table;
 *   the package's own copy of it, {@code VcMats}, went in 2026-12-04.)</li>
 * <li>{@code VcSound} – vc_sound.rs: every cue, late by its distance.</li>
 * <li>{@code VcUtil} – a float as text, the fuel meter (strike.rs's {@code pcg}, {@code mh}, clamp, smoothstep and number
 *   formatting: {@code util/RustMath}; {@code sound_from}: {@code util/SoundMath}).</li>
 * <li>{@code VmBalls} – the port's own (client): balls round the mount's shards, fountains and boulders, read by
 *   tools/build_shader.py's [vm balls].</li>
 * </ul>
 * Not ported: {@code vc_hand.rs} (the light on the player's own hand: off in the Rust, {@code HAND_TINT} false) and
 * {@code vc_land_view.rs} (the Rust's offscreen pictures, a test tool).
 *
 * <p>Deviations: the Rust's {@code Act::Hand} is left out (the parity dump's one {@code hand} line); {@code Act::Data} is a
 * {@code Plan.Words} of one word; {@code Act::Cleanup} (a stopped strike finishing a half-built plate) has none; a stage's clock is
 * the time it was due (the Rust takes the later of that and the strike's clock). The land is loaded without simulation
 * ({@code Strike}'s land ticket).
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code tools/parity/compare.py supervolcano --java}: near, far, close, noterrain, against fresh 0.5.18 dumps. It differs, as
 *   explained in PARITY.md: the {@code hand} line, the order of the columns in some surveys and of two chunks in three reads
 *   (chunks at an equal distance in a Rust hash map's order).</li>
 * <li>{@code VmBallsTest} (the balls against the card's own output of the original code, {@code tools/vm_ref.py}).</li>
 * <li>{@code ./gradlew runGameTest -Plaser=supervolcano} ({@code tools/tests/check.sh supervolcano}).</li>
 * </ul>
 */
package dev.orbital.supervolcano;
