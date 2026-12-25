/**
 * The Orrery's boxes and rubble as the game draws them (package E of the Orrery port, docs/orrery-port; the fork's {@code render.set-boxes},
 * {@code set-box-poses}, {@code set-debris} and {@code set-debris-clock}, as {@code dev.orbital.orrery.OrRender}).
 *
 * <p>Files: {@code OrGpuRender} (the implementation of {@code OrRender}: the pipelines, the card's buffers, the frame, the hooks the
 * mixins call), {@code OrScene} (what was given and for how long: the lifetimes, with no card in it), {@code OrBoxSet} and
 * {@code OrPieceSet} (a set as the card reads it, made ready on a thread of its own), {@code OrShading} (the boxes' smooth ambient
 * occlusion and block light, gfx/boxes/shading.rs), {@code OrFlight} (a piece's flight and its rest, gfx/debris.rs), {@code OrFaces}
 * (the palette's blocks as the game's models draw them: the faces, their sprites' places in the block atlas, tints, holes, light);
 * shaders {@code core/orblocks.vsh} and {@code .fsh} (one pair, {@code ORBOX} and {@code ORPIECE}); the mixins {@code OrRenderSolidMixin}
 * and, under a shader pack, {@code StrikeShader.renderLate}.
 *
 * <p>Checks: the client unit tests ({@code OrShadingTest}, {@code OrShadingGoldenTest}: bit for bit against the fork's code on the machine's real
 * boxes, {@code OrBoxSetTest}; {@code OrFlightTest}: the rubble's twenty words and flight against the fork's own functions, run on 2,444 real and
 * made-up pieces by {@code tools/OrFlightDump.rs.txt}; {@code OrSceneTest}: every way a set comes and goes, with no card; {@code OrRubbleWiringTest}:
 * the rubble from the strike's table to the set the card is given), the Mesa link check ({@code tools/maccheck/run.sh}: {@code orbox} and
 * {@code orpiece}), and the client tests {@code tools/ctest.sh orrender} ({@code OrRenderClientTest} with {@code OrBoxChecks}: the boxes' behaviours scene
 * by scene in a real frame), {@code tools/ctest.sh ormachine} ({@code OrMachineClientTest}: the machine in a strike), {@code tools/ctest.sh orrubble}
 * ({@code OrRubbleClientTest}: the pipelines asked for with the laser, the flight against the fork's, every palette block as a piece beside the
 * same block in the world, every lifetime counted in the card's buffers) and {@code tools/ctest.sh orload} ({@code OrLoadClientTest}: the machine and
 * the real rubble in a strike, timed).
 */
package dev.orbital.client.render;
