/**
 * What every laser shares and the Rust has once: strike.rs's helpers that the port had copied into each laser package.
 *
 * <ul>
 * <li>{@code RustMath} – strike.rs's hashes and noise ({@code pcg}, {@code mh}, {@code vnoise}), its chunks round a point
 *   ({@code pkCells}, {@code pkLoadRows}) and Rust's own number handling ({@code round}, {@code roundF}, {@code sign},
 *   {@code remEuclid}, {@code clamp}, {@code clampF}, {@code maxMin}, {@code smooth}, {@code smooth01}, {@code u32},
 *   {@code bits}, {@code fmt}, {@code key}). Laser code imports these statically.</li>
 * <li>{@code SoundMath} – strike.rs's {@code sound_from}, {@code sound_from_line}, {@code band_weight} and {@code falloff}:
 *   when and how loud a sound reaches the player, how much of a jolt does. {@code StrikeViewers} plays every
 *   {@code Plan.SoundFrom} event with it.</li>
 * <li>{@code BlockTable} – hu_blocks.rs's HU_BLOCKS ({@code assets/orbitallaser/data/tsunami_blocks.txt}), read once, with
 *   {@code stays}, {@code rgb} and {@code words}: the Tsunami's, the Hurricane's (and the World Eater's) and the Sky Breaks'
 *   block tables; {@code tint565}, a tint as the passes' words hold it (also the Sinkhole's and the Unloading's land words).</li>
 * </ul>
 *
 * <p>Rust: {@code mod/src/strike.rs}, {@code mod/src/strike/hu_blocks.rs}. Each laser's fuel {@code Meter} stays in its own
 * package (each is its own static state, as each Rust laser resets meter.rs itself): a laser that counts a helper on its meter
 * (the Hurricane's, the Sky Breaks' and the World Eater's {@code vnoise}) keeps a one-line version that counts and calls the
 * shared one. Checks: {@code RustMathTest} (every old copy run against these, and their outputs held to digests),
 * {@code BlockTableTest}; parity ({@code tools/parity/compare.py LASER --java}) and {@code GoldenPlanTest} for the plans.
 */
package dev.orbital.util;
