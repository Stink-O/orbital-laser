/**
 * The Plasma, remade from the ground up (2026-12): the Java version's own, with no Horizon counterpart ({@code StandardPlan} keeps the old
 * one's plan for the Godly and the Black Hole). A beam the firer steers with their crosshair ploughs a molten trench, locks, bores to
 * bedrock, and the land it melted comes back up as a crown that freezes into dark glass.
 *
 * <p>{@code PsGeo}: the clock, sizes and the table's layout, shared with the pass (shaders/post/plasma.fsh: keep its constants in step).
 * {@code PsPath}: where the beam goes. {@code PsCrown}: the crown's blocks, worked out from a seed alone, so the server (which lays them)
 * and each client (whose pass draws them rising) have the same ones. {@code PsLand}: the trench, the crater, the shaft. {@code PsTable}:
 * the words the client works out for the pass each frame. {@code PsPlan}: the strike. No class here but PsPlan needs the game.
 */
package dev.orbital.plasma;
