/**
 * The Meteor Storm's own code (laser 3, `meteor`): only what its pass needs worked out on the client. Its plan is
 * `dev.orbital.MeteorPlan` (the core's); its pass is `meteor.fsh`, strike.wgsl's `meteor_storm` built alone (`tools/build_shader.py`
 * 3n [st tables]).
 *
 * <p>`MtRocks`: the 72 meteors' where, when, kind and way in (strike.wgsl's `met_where`, `met_class`, `met_dir`), worked out once a
 * strike, and their flicker once a frame, written into the client's copy of the strike's table. Called by `client/StrikeShader`.
 * `-Dorbital.sttables=off` draws as before, for measuring.
 *
 * <p>Checks: `blackhole/BhDebrisTest` holds the meteors to the card's own output too. `compare.py meteor --java` (near, far,
 * noterrain) and `runGameTest -Plaser=meteor` cover MeteorPlan, not this class.
 */
package dev.orbital.meteor;
