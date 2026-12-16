/**
 * Orbital Laser's API for other mods, the same on Fabric and NeoForge: plain Java listeners, registered from a mod's own
 * initialiser (any time; they are kept in registration order and called on the server thread).
 *
 * <ul>
 * <li>{@link dev.orbital.api.OrbitalLaserApi#allowFire} – asked before every strike (the Designator, {@code /orbital fire}), after
 * the mod's own rules: a claim or protection mod can refuse it ({@link dev.orbital.api.AllowFire.Result#DENY}) or let it fire with
 * light and sound only ({@link dev.orbital.api.AllowFire.Result#NO_TERRAIN}).</li>
 * <li>{@link dev.orbital.api.OrbitalLaserApi#onFired} – a strike has started.</li>
 * <li>{@link dev.orbital.api.OrbitalLaserApi#onFinished} – a strike is over: run its course, or stopped.</li>
 * </ul>
 *
 * <p>Laser keys are those of {@code /orbital <key>}: {@code plasma}, {@code nuke}, {@code rod}, ... A strike changes the land
 * round its target, often far out (a Planet Killer flattens 340 blocks round it, a Downfall's wreck lies a kilometre long), so a
 * protection check should look at the area round the target, not the one block. A listener that throws is logged and passed over.
 *
 * <pre>{@code
 * OrbitalLaserApi.allowFire((player, laser, target, terrain) ->
 *         MyClaims.protectedNear(player.level(), target, 400) ? AllowFire.Result.NO_TERRAIN : AllowFire.Result.ALLOW);
 * }</pre>
 */
package dev.orbital.api;
