/**
 * Instanced debris, the client half (see `dev.orbital.debris`): the throws the server tells this player of, flown each client
 * tick and drawn in one instanced draw.
 *
 * <p>Files: `DebrisClient` (the throws as told: flown as a falling block's client half flies, the server's motion taken every
 * second, the end taken as it comes; `init` from the client's set-up); `DebrisModels` (each block state's model once in a texel
 * buffer, as the moving block renderer gets it); `DebrisRender` (the draw: `prepare` before the level, `drawInSolid` from
 * `mixin/DebrisSolidMixin` inside the game's solid pass, `endMain` after the level if that hook never ran; shaders
 * `core/debris.vsh`/`.fsh`).
 *
 * <p>Checks: none of its own (it needs a card); the client test with `orbital.debris=instanced`.
 */
package dev.orbital.client.debris;
