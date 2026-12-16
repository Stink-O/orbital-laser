/**
 * The far land, the client half (the port's own, LOOK: auto by default, the wheel's FAR LAND row (STRIKES, ALWAYS, OFF), `/orbital farland on|off|auto|always`,
 * `-Dorbital.farland=on|off|auto|always`, `mcctl farland ...`): a coarse land past the render distance while a strike is drawn
 * (`auto`, the default), or all the time while playing (`always`, which follows the player: `FarLand.follow`, `FarFollow.Gate`), for
 * players without Distant Horizons or Voxy (beside them `always` acts as `auto`, which draws none). Horizon has no counterpart:
 * its own far terrain is always there, and the strike passes were written for it.
 *
 * <p>Entry points: `FarLand.strikeBegun` (NetClient, as a strike begins: asks the server for the field), `FarLand.frame`
 * (StrikeShader.render, each frame before the passes: fades, uploads, draws), `FarLand.distView` (StrikeDepth.mergeGround: the passes'
 * depth with this land in it, farmerge.fsh), `FarLand.fog` (mixin/FarFogMixin: the game's render-distance fog pushed out while it
 * shows), `FarLand.stop` (/orbital stop). Files: `FarLand` (switch, state, fade, fog, projection, daylight), `FarLandDraw` (plain
 * OpenGL: the field's textures, the columns, the lay-on), `FarMask` (where the game has drawn its own land, a byte a chunk round the
 * camera, fading as chunks come), `FarMaskProbe` (asks the game's sections, or Sodium's, `SodiumReady`). The server half is `dev.orbital.farland`.
 *
 * <p>Where it is cut (2026-12-12, Kyle: "the far lands tends to unload earlier than the chunks are loading"): only over the chunks the
 * game has really drawn (the client holds the chunk, it is in the game's circle of chunks, and the sections of its surface have meshes),
 * not at a fixed circle at the render distance; the field has land inside the render distance too (`FarFollow.hole` is 0), so it fills
 * every chunk not yet loaded or meshed (just after joining, flying fast, after a teleport) and fades out over 0.6 s as the game's comes.
 * Real land stays in front (the far land is laid on the game's sky pixels), but for what the game drew under the far land's surface in a
 * chunk it has not drawn whole (a chunk still loading has its caves and lower stone meshed before its surface: dark holes in the far land,
 * Kyle's Earthquake on NeoForge, 2026-12-13; `FarLandDraw.under`, `mcctl farland under off`), and never where a world warp may have moved
 * the game's land (`WarpCull.moving`: the Earthquake's plates; nowhere under a warp that says nothing of where). While it shows the game's render-distance fog
 * is pushed to 70% of its reach and the atmospheric haze stretched to a light one (`FarLand.fog`), as Distant Horizons moves the
 * game's fog out of the way. Under a chunk the game has drawn the far land is drawn too, sunk to that chunk's lowest column top less a
 * block (FarMask.low, top faces only, only under the eye): hidden behind the game's own blocks, it shows only through a hole in them (a
 * section not built yet or left out), where the sky showed before (polish-far, 2026-12-13; `mcctl farland sunk off`). `mcctl farland cylinder on` cuts it at the circle as before, for comparing.
 *
 * <p>ALWAYS: asked for as the player joins a world or changes dimension, as they walk more than half a render distance (96 to 256
 * blocks) from the field's middle, and for a smaller render distance; one in flight, 10 s between (5 s for a new world or dimension);
 * a new field is morphed into with the old one laid on its cells (`FarField.carry`). Not drawn under an Iris shader pack
 * (`FarLand.underShaderPack`: nothing asked for either), in water or lava, or in another dimension than the field's; the Nether and the
 * End have none (no sky). The field is dropped from the card a minute after it was last shown.
 *
 * <p>How it is drawn (2026-12-13, FarLandDraw.GRID_VERT): blocky, as the game's own land is (blocky-far, Kyle: "Badlands should look
 * stepped, all terrain should look blocky, it's Minecraft"): each cell a flat top at a whole block's height, its walls straight down to
 * its lower neighbours (a hill is terraces, a badlands slope small steps, a coarse level's cell the same block wider); shaded by its
 * facing as the game shades faces (tops 1, north/south 0.8, east/west 0.6); lit by the game's lightmap at full sky light; walls skirted
 * past their neighbours (48 blocks at the real chunks' edge: the seam's white line; a quarter block elsewhere); cells outside the view's
 * sides culled first. Until blocky-far the slopes were smoothed (a corner the mean of the four cells round it where they are within 1.25
 * cells' width of each other, no water, all or none trees; cells of 8 blocks and up): `mcctl farland smooth on` (`-Dorbital.farland.smooth=on`)
 * draws that again, for comparing. `mcctl farland lit|cull on|off` too.
 *
 * <p>Not done: bent by a laser's world warp (the Fold's warp bends its land; the far land is left out while it is on: it would need a
 * public hook in client/warp, FoldNative's grid path, to draw an outside field through the warp); under an Iris shader pack.
 */
package dev.orbital.client.farland;
