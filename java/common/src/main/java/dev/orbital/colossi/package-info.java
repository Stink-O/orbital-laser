/**
 * The Colossi (laser 23, class EARTH; Rust 0.5.18's {@code mod/src/strike/colossi.rs}): five stone giants rise out of the earth
 * in a ring 300 out round the target, each slams its hammer into the ground in front of it, then all five at once; the green
 * cracks run to the middle, meet, and it all goes up. The giants are left kneeling and broken, as real blocks.
 *
 * <h2>Timeline (strike seconds, {@code ClGeo})</h2>
 * <ul>
 * <li>0.2: the first giant starts to rise ({@code T_RISE0}), the next every 0.2 s, each rising over {@code CL_RISE_S} (6.5 s);
 *   the land round its feet is torn up as it rises ({@code ClLand}).</li>
 * <li>11.0: the first slam ({@code SLAM0}), one every 0.6 s; 18.0 the combined slam ({@code SLAM2}, rolled by {@code ROLL}) and
 *   the beams ({@code T_BEAM0}).</li>
 * <li>20.0: the cracks meet ({@code CL_HIT}); 20.9 the charge; 22.4 the burst ({@code BURST}, a giant every 0.15 s): the crater
 *   and the blast field ({@code ClCrater}), the hammers' wrecks ({@code ClWreck}).</li>
 * <li>21.6 + 0.3 g: giant g's statue read and set down ({@code ClPlan.placeStatue}); 25.0 the sweep; 34.0 the end
 *   ({@code CL_LEN}).</li>
 * </ul>
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>{@link dev.orbital.colossi.ClPlan#plan} – the plan, called by {@code Strike} (and the parity, weight and forceload tests).</li>
 * <li>{@link dev.orbital.colossi.ClPieces#write} – on the client, once a frame, from {@code client/StrikeShader}: the burst's
 *   pieces and hammers into the table copy the pass reads (the port's own; see its header).</li>
 * </ul>
 *
 * <h2>Files (Java, its Rust in {@code colossi.rs})</h2>
 * <ul>
 * <li>{@code ClPlan} – {@code colossi_plan}, {@code survey}, {@code place_statue}, the sounds' cues ({@code CS_*}).</li>
 * <li>{@code ClGeo} – the constants and timeline, {@code corner}, {@code middle}, {@code slam1}, {@code slam2},
 *   {@code character}, {@code leads}, {@code slam_point}, {@code slam_column}, {@code table_words}, {@code pose_words},
 *   {@code load_rows}. Keep the {@code CL_*} times in step with the pass.</li>
 * <li>{@code ClData} – {@code VIEW}, {@code STATUES}, {@code Statue}, {@code Cells}, {@code Cols}, {@code pose::Rig}: reads
 *   {@code assets/orbitallaser/data/colossi_view.bin} and {@code colossi_statues.bin} (the Rust's {@code mod/colossi/view.bin}
 *   and {@code statues.bin} as they are).</li>
 * <li>{@code ClHeave} – {@code Frac}, {@code frac}, {@code Heave}, {@code Terms}: a giant's heave.</li>
 * <li>{@code ClLand} – {@code hv_*}: the land torn up round each giant as it rises.</li>
 * <li>{@code ClCrater} – {@code Crater}, {@code cr_*}, {@code bd_*}: the crater and the blast field.</li>
 * <li>{@code ClWreck} – {@code hm_*}: the hammers' wrecks.</li>
 * <li>{@code ClUtil} – {@code hash}, {@code unit}, {@code ss}, {@code n2}, {@code vs}, {@code boxd}, {@code wrap}, {@code ex};
 *   the fuel meter ({@code meter.rs}) and {@code Blocks::put}'s charge (strike.rs's {@code sound_from}, {@code falloff}:
 *   {@code util/SoundMath}; rounding and clamping: {@code util/RustMath}).</li>
 * <li>{@code ClPieces} – the port's own (client): {@code colossi.wgsl}'s {@code cl_pc} and {@code cl_bsrc} worked out once a
 *   frame, read by {@code tools/build_shader.py}'s [cl pieces] step.</li>
 * </ul>
 *
 * <p>The pass is {@code shaders/post/colossi.fsh} (and {@code _half}, {@code _join} for QUALITY FAST), made by
 * {@code tools/build_shader.py colossi} from the Rust's {@code colossi.wgsl}; its table is the meshes (view.bin) and a record a
 * giant, sent whole at 0.05 s as a {@code Plan.Table}. The Rust's positioned sounds ({@code Act::Sound} with a point) are
 * {@code playsound EVENT block @s X Y Z VOLUME PITCH}, volume and pitch written as the f32's exact value;
 * {@code StrikeViewers.followingSound} plays them at that point with the sound's own attenuation (sounds.json: 2048 blocks). The Sinkhole's
 * {@code ShMats} gives the torn land its colours ({@code ClLand}).
 *
 * <h2>Checks</h2>
 * <ul>
 * <li>{@code tools/parity/compare.py colossi --java}: near, far, close, noterrain, against dumps of 0.5.18 (682d9c71).</li>
 * <li>{@code ClPiecesTest} (ClPieces against the card's own output of the original WGSL functions).</li>
 * <li>{@code ./gradlew runGameTest -Plaser=colossi} (the land, ticks, leftovers: {@code tools/tests/check.sh colossi}).</li>
 * </ul>
 */
package dev.orbital.colossi;
