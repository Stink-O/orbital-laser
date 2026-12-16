/**
 * The block edit engine's work: a `Blocks` edit made straight into the chunk sections, and what the world must do after (light,
 * heightmaps, the client's copy). The port's own: Horizon's fork did this inside the game. {@code dev.orbital.world.BlockEdits}
 * decides what goes in a tick; everything here does it.
 *
 * <p><b>The life of an edit</b> (each step one class):
 * <ol>
 * <li>{@link dev.orbital.world.edit.ActiveEdit}: the runs set block by block into the sections, in slices that stop at the tick's
 * deadline (no neighbour updates, drops or fluid ticks: `fill ... strict` without the rest); each chunk's changes gathered in a
 * {@link dev.orbital.world.edit.ChunkWork}. Once a chunk's last run is in it is finished; {@link dev.orbital.world.edit.FinishBatch}
 * holds that till the tick's edits are all in, so a chunk several edits change on one tick is finished once
 * (`-Dorbital.finish.batch=off`: each edit finishes its own, as before):</li>
 * <li>{@link dev.orbital.world.edit.ColumnFix}: the changed columns' heightmaps and sky-light sources worked out again in one pass
 * down each (handed back through `setRawData`, which Moonrise needs), and a chunk's light checks queued as one task;</li>
 * <li>{@link dev.orbital.world.edit.LightChecks}: which blocks the light engine is told about (the skin of each changed region;
 * every changed block under a light engine of a mod's own, which keeps no sky-light sources);</li>
 * <li>{@link dev.orbital.world.edit.Resend}: the chunk sent whole to the players who see it once its light is in, a few a tick, in
 * clusters; its own light packets dropped. Under Moonrise the light is a whole-chunk relight
 * ({@link dev.orbital.world.edit.StarlightRelight}).</li>
 * </ol>
 * {@link dev.orbital.world.edit.LightGuard} is what the light thread does when the game's engine is handed light to spread from a section it keeps no light
 * for (`mixin/LightStorageGuardMixin`; docs/light-crash.md), and the repair after it; the finish's own light sources go through
 * `ColumnFix.propagate`, which tells the engine every section's emptiness as it is as the task runs.
 * {@link dev.orbital.world.edit.CmdLight} does the same batching for the light checks of the strikes' own commands
 * (`mixin/LightCheckMixin`). {@link dev.orbital.world.edit.Tuning} holds the engine's switches, {@link dev.orbital.world.edit.Spans}
 * its plain-Java arithmetic. {@link dev.orbital.world.edit.Oracle} (`-Dorbital.edit.oracle=true`, a test hook) checks a few
 * finished chunks' light against a full relight.
 *
 * <p><b>Light engines.</b> The game's own: the skin of checks, `propagateLightSources`, batched tasks. Moonrise: no checks, a
 * relight per chunk as it is sent. ScalableLux, Starlight, Phosphor: every changed block checked, one task each (`ColumnFix.canBatch`
 * is false). `tools/compat/server.sh moonrise-opt scalablelux` plays the strikes under each.
 *
 * <p><b>Tests.</b> The server game tests check every column's heightmaps and sky-light source and the sky light over the land after
 * each laser (`Analysis.derived`), against the blocks; `-Dorbital.edit.columnsCheck=true` compares every ColumnFix with the
 * whole-chunk way as it is made.
 */
package dev.orbital.world.edit;
