/**
 * The Earthquake (laser 21, class EARTH; Horizon 0.5.19's {@code earthquake.rs}, {@code eq_*.rs} and {@code eq_ride.rs}): no
 * beam, the land moves. A crack races out from the target, the land breaks into 21 plates that heave, lurch and settle into a
 * canyon with a cliff ~54 high; with terrain on the rift erupts along its lava lake, and the moved land is swapped in for real.
 *
 * <h2>Timeline (strike seconds; {@code EqPlates}' {@code EQ_*}, {@code EqLand}, {@code EqErupt})</h2>
 * <ul>
 * <li>0 a deep blow; 0.6 the world warp on for the crack's lips ({@code EQ_LIPS}); 0.8 the crack ({@code EQ_CRACK}, 110 blocks a
 *   second): the faults cut open for real as it reaches them ({@code EqLandCut}), all by 5.5.</li>
 * <li>5.6 the plates drawn moved (the warp, {@code EQ_WARP_START}); 6 the first heave; lurches at 8.5, 11 and 13.5; 9.6 the client
 *   holds the terrain ({@code EQ_HOLD_START}); from 10 the land at rest goes in behind the hold, the middle first
 *   ({@code EQ_LAND} to {@code EQ_REST} - 3.5, the chunks under the player last); 14-18.5 the plates shudder harder.</li>
 * <li>18.5 the climax; 18.9 (terrain on) the eruption ({@code EQE_ON}) to 30.5; 21 every plate at its final place
 *   ({@code EQ_STILL}); from 21.8 blocks of the low side go into the lake; 25.5 the aftershock ({@code EQ_AFTER}).</li>
 * <li>29.4 the player on a plate handed over ({@code EQ_RIDER_FROM}); 31 the real land swapped in on one frame ({@code EQ_REST});
 *   then the lake rims breached, waterfalls, rock let go off the cliffs; 50 the end.</li>
 * </ul>
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>{@link dev.orbital.earthquake.EqPlan#plan} – the plan, called by {@code Strike} with {@code live} true (and by the parity,
 *   weight and forceload tests). It starts {@code EqHand}, the strike's per-tick hand (the walk, the land's walker, the dust's
 *   ground grid, the falling trees' sounds).</li>
 * <li>{@code EqNet.register} – the walk's packet (from {@code Net}). (strike.rs's {@code sound_from_line} and {@code band_weight},
 *   which {@code StrikeViewers} plays every laser's sound along a line with, were here; now {@code util/SoundMath}.)</li>
 * <li>On the client: {@code client/EqClient} (lib.rs's {@code frame}: the world warp, the terrain hold, the camera on a moving
 *   plate, the falling trees' copy), and {@link dev.orbital.earthquake.EqFallPlates#write} from {@code client/StrikeShader} (the
 *   waterfalls' plates once a frame: the port's own).</li>
 * </ul>
 *
 * <h2>Files (Java, its Rust)</h2>
 * <ul>
 * <li>{@code EqPlan} – earthquake.rs's {@code earthquake_plan}: the table, jolts, knocks, the parts below put together.</li>
 * <li>{@code EqPlates} – earthquake.rs's {@code EqPlates} (the mirror of earthquake_plates.wgsl's {@code EqCfg}), its beats and
 *   constants; the warp's params.</li>
 * <li>{@code EqLand} – eq_land.rs: the entry and one strike's state, what lib.rs asks of the land ({@code walker},
 *   {@code chunkDue}, {@code landIn}, {@code frame}). The rest of eq_land.rs is split by job: {@code EqLandCut} (its {@code Work}'s
 *   state, the cut and the read), {@code EqLandWork} (the land at rest, the trees that fall, a stage), {@code EqLandStrata}
 *   ({@code Strata}, the faces' relief), {@code EqLandGround} (its view of ground.rs: every survey's answers in one store).</li>
 * <li>{@code EqTrees} – eq_trees.rs: the trees that fall, the lip's slabs and the blocks of the low side ({@code EqBay}).</li>
 * <li>{@code EqErupt} – eq_erupt.rs: the fissure eruption's words and the bombs' blocks.</li>
 * <li>{@code EqGround} – eq_ground.rs: the dust's ground grid. {@code EqFx} – eq_fx.rs: the dust's words.</li>
 * <li>{@code EqSounds} – eq_sounds.rs (the synthesized take only; {@code /orbital quakesound real} is not ported).</li>
 * <li>{@code EqRide} – eq_ride.rs: the walk on a moving plate (ticks on the server, {@code frame} on the client).</li>
 * <li>{@code EqHand} – what lib.rs does each tick for it ({@code Plan.HandTick}: not in the Rust's plan, so not in the parity
 *   dump). {@code EqNet} – the port's packet carrying the walk's state to the firer's client.</li>
 * <li>{@code EqUtil} – the shaders' hashes, Rust's f32 functions, Rust's rounding and clamping under the names Eq's files use
 *   (from {@code util/RustMath}), the fuel meter.</li>
 * <li>{@code EqFallPlates} – the port's own (client): earthquake.wgsl's {@code eq_fall_plate}, read by tools/build_shader.py's
 *   [eq plates].</li>
 * </ul>
 *
 * <p>The statics of {@code EqLand}, {@code EqTrees}, {@code EqGround} are one strike's at a time, as the Rust's thread-locals: one
 * Earthquake at a time. Port's own on the land: what block entities hold goes with them ({@code KeptEntities.keepEntities}), blocks are
 * read with their states ({@code EqLand.EQ_STATES}).
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code tools/parity/compare.py earthquake --java}: near, ride, close, far, noterrain, farout, wet, against Horizon 0.5.19
 *   (431579c3).</li>
 * <li>{@code EqBayTest} (the Rust's own eq_trees.rs and eq_erupt.rs tests), {@code EqFallPlatesTest} (against the card's output),
 *   {@code EqSoundsTest} (every event's file in sounds.json and the folder).</li>
 * <li>{@code ./gradlew runGameTest -Plaser=earthquake} ({@code tools/tests/check.sh earthquake}); {@code EqBuilt} (built things on
 *   moving plates); {@code ORBITAL_TEST_EQSTOP=TICK} stops it part way (docs/TESTING.md).</li>
 * </ul>
 */
package dev.orbital.earthquake;
