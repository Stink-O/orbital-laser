/**
 * The world warp and the terrain hold on the client (the Horizon fork's render.set-warp, warp-on, hold-world and
 * hold-world-within, gfx/warp.rs): the world's own land drawn bent by a laser's warp shader (the Fold, the World Eater, the
 * Earthquake), and the picture of the land kept as it was while the real land changes under it. Nothing here is built, bound or
 * checked while no warp is on; a failure is logged once and the game draws as normal.
 *
 * <ul>
 * <li>{@link dev.orbital.client.warp.WorldWarp}: the entry point the lasers call (FoldWarp, EqClient, the World Eater's
 * StrikeFrame params): the warp's source and numbers, on and off, the hold, and how the pieces below fit together.</li>
 * <li>Drawing: {@link dev.orbital.client.warp.WarpShaders} (the warp's GLSL, from tools/build_warp.py, joined to the game's or
 * Sodium's terrain shader: text only, so tools/WarpDump.java runs it too), {@link dev.orbital.client.warp.WarpRender} (the
 * warp's terrain pipelines, their uniforms, the Earthquake's copy pass, priming), {@link dev.orbital.client.warp.WarpSprites}
 * (where each sprite lies in the atlas, for the warp's pixels).</li>
 * <li>Culling and holding the game's own terrain: {@link dev.orbital.client.warp.WarpGame} (its culling under a warp, the meshes
 * the hold keeps), {@link dev.orbital.client.warp.WorldHold} (the hold's state), {@link dev.orbital.client.warp.HeldSection};
 * Sodium's: {@link dev.orbital.client.warp.WarpSodium}, {@link dev.orbital.client.warp.SodiumHold} (one mesh a section, the
 * newest); where a warp can move land: {@link dev.orbital.client.warp.WarpCull} (the Earthquake's zone).</li>
 * <li>Distant Horizons' far land under the warp: {@link dev.orbital.client.warp.DhWarp} (its program overridden, its culling,
 * priming; its OpenGL renderer), {@link dev.orbital.client.warp.DhBlazeWarp} and {@link dev.orbital.client.warp.DhBlazeShaders} (its
 * BLAZE_3D renderer, without Iris: its terrain pipelines copied with the warp joined, FoldNative's grid into its textures).</li>
 * <li>The Orrery's entities and block entities carried with their islands (ORRERY job D3): {@link dev.orbital.client.warp.OrEntityWarp}
 * (which island, the pose put on what the game submits, the culling where it is drawn; off with {@code -Dorbital.orrery.entities=off}),
 * {@link dev.orbital.client.warp.OrCarried} (the render states' island), and in {@code dev.orbital.orrery} the plain-Java rule
 * ({@code OrCarry}, over {@code OrCut}); the mixins are {@code OrEntityDispatcherMixin}, {@code OrBlockEntityDispatcherMixin}, the two states' and
 * {@code OrNameTagMixin} (docs/orrery-port/D3-entities.md). Where the Orrery's land can come from for the culling: {@link dev.orbital.client.warp.OrCull}.</li>
 * <li>The Fold's own speed-ups (each equal-output or behind a switch; docs/round-2026-12-01-port/fold*.md):
 * {@link dev.orbital.client.warp.FoldRings} (its chain of rings once a frame on the CPU), {@link dev.orbital.client.warp.FoldCull}
 * (a bound on how far its land moves, for culling), {@link dev.orbital.client.warp.FoldPhase} (a program for each window of its
 * clock), {@link dev.orbital.client.warp.FoldLite} (look-similar options for its far land, dhq=low on),
 * {@link dev.orbital.client.warp.FoldNative} (its far land as one grid, and with `near` Sodium's land past R too, off by default).</li>
 * </ul>
 *
 * <p>Backs of faces: the game's and Sodium's terrain pipelines cull them and their meshes rely on it (a crossed plant, two leaf blocks'
 * shared faces and water's surface are pairs of quads in one plane facing opposite ways), so a warp's pipelines either keep the culling
 * ({@link dev.orbital.client.warp.WarpShaders#culls}: the Orrery), or its pixels drop the backs (the World Eater, the Earthquake), or the
 * joined shader does ({@link dev.orbital.client.warp.WarpShaders#dropsBacks}: the Fold, which shows the land's top from under); a new
 * warp must be in tools/build_warp.py's BACKS (WarpBacksTest).
 *
 * <p>The mixins that hook these into the game and Sodium are in {@code client.mixin.warp} (mapped in dev.orbital.client's
 * package-info). Rust: the fork's gfx/warp.rs and the lasers' warp shaders (shaders/fold_warp.wgsl, worldeater_warp.wgsl,
 * earthquake_warp.wgsl), translated by tools/build_warp.py.
 *
 * <p>Checks: the mesaCheck (every warp variant linked on Mesa), tools/WarpDump.java, tools/FoldCullCheck.java; in the game,
 * tools/ctest.sh fold / earthquake / worldeater, with and without Sodium and Distant Horizons.
 */
package dev.orbital.client.warp;
