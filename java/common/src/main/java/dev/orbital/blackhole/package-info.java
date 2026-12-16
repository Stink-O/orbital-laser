/**
 * The Black Hole's own code (laser 2, `blackhole`): only what its pass needs worked out on the client. Its plan is the Plasma's and
 * the Godly's, `dev.orbital.StandardPlan` (the core's); its pass is `blackhole.fsh`, strike.wgsl's `singularity` built alone
 * (`tools/build_shader.py` 3n [st tables]).
 *
 * <p>`BhDebris`: the 160 pieces of debris the hole pulls in and throws out (strike.wgsl's `debris_piece`), worked out once a frame
 * instead of at every pixel and written into the client's copy of the strike's table, ten groups with a ball each that a ray
 * skips. Called by `client/StrikeShader` each frame the Black Hole draws. `-Dorbital.sttables=off` draws as before, for measuring.
 *
 * <p>Checks: `BhDebrisTest` (the pieces against the card's own output of the original function, from the resources under
 * `test/resources/dev/orbital/blackhole`); the plan's `compare.py blackhole --java` (near, far, noterrain) and the server game test
 * `runGameTest -Plaser=blackhole` cover StandardPlan, not this class.
 */
package dev.orbital.blackhole;
