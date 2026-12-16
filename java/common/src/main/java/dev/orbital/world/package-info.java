/**
 * What the strikes do to the world and how they share the server with it: the block edit engine's queue and pacing, the column
 * reads, the dimension's heights, and the guards that keep a strike from taking the server (or the machine) down with it.
 * Everything here is shared by every laser; no laser's own numbers live here.
 *
 * <p><b>Entry points.</b>
 * <ul>
 * <li>{@link dev.orbital.world.BlockEdits}: a plan's block edits (`Plan.Edit` acts, `Blocks`) queued and made into the chunk
 * sections, paced by the frames or the ticks ({@link dev.orbital.world.Pace}); the work itself is in {@code world.edit}. The Rust's
 * `world.edit-blocks` (the fork) with lib.rs's `edit` and pace.rs.</li>
 * <li>{@link dev.orbital.world.Columns}: a plan's column reads and ground surveys (`Plan.Read`, `Plan.Survey`), answered a few ms a
 * tick; columns.rs and ground.rs. {@link dev.orbital.world.KeptEntities}: what a read's chests and signs hold, set down again where
 * the Earthquake moves them (the port's own).</li>
 * <li>{@link dev.orbital.world.Heights}: a dimension's floor and sky for the plans (strike.rs's `bedrock_top`, `sky_top`).</li>
 * <li>{@link dev.orbital.world.Leftovers}: what a strike left hanging (rubble on a felled tree, a canopy whose trunk went, a rim cut
 * under), found over the columns it changed once its last change is in and taken away as one more edit (the port's own; StrikeLand
 * asks it before the strike's land goes; the lasers that leave pieces in the air by design are not swept).</li>
 * </ul>
 *
 * <p><b>Guards</b> (the port's own; Horizon's engine had none of these to need):
 * {@link dev.orbital.world.TickLoad} cuts the mod's time caps while the server's own ticks run long;
 * {@link dev.orbital.world.WorkerCap} holds the game's worker pool to fewer threads while a strike's land is generated;
 * {@link dev.orbital.world.ChunkLoading} widens the game's throttle on the players' own chunk loading while a strike is on;
 * {@link dev.orbital.world.HeapPressure} says when the Java heap is short; {@link dev.orbital.world.StrikeKills} runs the strikes'
 * kills under a time budget a tick, a villager whose places are not read yet waiting for them in the background; {@link dev.orbital.world.Collidable} answers entity
 * collisions among thousands of falling blocks without a quadratic walk; {@link dev.orbital.world.LegacyForceloads} lets go of the
 * force-loads older builds left saved in a world.
 *
 * <p><b>Measuring only:</b> {@link dev.orbital.world.TickClock} (the server's whole tick), {@link dev.orbital.world.TickJfr} (each
 * tick as a flight recorder event), {@link dev.orbital.world.PaceTrace} (`-Dorbital.pace.trace=FILE`).
 *
 * <p>Not here but close: `dev.orbital.FarTarget` (what the designator aims at, past the loaded land too) and `dev.orbital.Strike`
 * (the playback that calls all of this each tick).
 *
 * <p><b>Tests.</b> Unit: `HeightsTest`, `LegacyForceloadsTest`, `LowSpecTest` (Pace, HeapPressure), `WorkerCapTest`, `ChunkLoadingTest`, `LeftoversTest`;
 * `tools/EditCheck.java` (Pace, Spans, StarlightRelight without a world). The server game tests (`./gradlew runGameTest`,
 * docs/TESTING.md) play every laser's land through all of it and check every column's heightmaps, sky light and leftovers after;
 * `ForceloadTests`, `MultiStrikeTests` and `FarTargetTests` take the tickets, many strikes at once and the pick.
 * `tools/compat/server.sh` plays them beside other server mods (Moonrise, ScalableLux, Lithium, C2ME...).
 */
package dev.orbital.world;
