package dev.orbital.client.warp;

import java.lang.reflect.Field;
import java.nio.IntBuffer;
import java.util.Iterator;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;

/**
 * The sections Sodium draws this frame, for FoldNative's grid (Fold round 2, `blend`, from Kyle: "fold is still broken, circle under me
 * when the world starts folkng"): the grid leaves out what Sodium's real land covers, and guessing that from Sodium's search distance
 * (its culler's cylinder, `after`'s fix) left a round hole of sky where the guess said Sodium draws and it did not. Now the grid asks
 * Sodium's own render lists, made for this frame before Distant Horizons draws (LevelRenderer.prepareChunkRenders, before the main pass):
 * every section with geometry Sodium will draw, as a bit per section in a column, whatever left the rest out (distance, frustum, occlusion,
 * the cut, the fog, the camera above the world). Loaded only with Sodium; its manager read by reflection (a private field of its world
 * renderer), so a Sodium without it leaves FoldNative on the old guess.
 */
final class SodiumDrawn {
	private SodiumDrawn() {}

	/** Columns a side round the camera's section (the mask's size), and the camera's column in it. */
	static final int SIDE = 64, MID = 32;

	private static Field managerField;
	private static boolean failed;

	/**
	 * Fills `mask` (SIDE x SIDE words, row z, column x: bit y set where Sodium draws the section at the camera's section + (x - MID,
	 * y + minSY - camSY, z - MID)). False if Sodium's lists can't be read (the mask then says nothing).
	 */
	static boolean fill(IntBuffer mask, int camSX, int camSZ, int minSY) {
		if (failed) {
			return false;
		}
		try {
			SodiumWorldRenderer r = SodiumWorldRenderer.instanceNullable();
			if (r == null) {
				return false;
			}
			if (managerField == null) {
				managerField = SodiumWorldRenderer.class.getDeclaredField("renderSectionManager");
				managerField.setAccessible(true);
			}
			RenderSectionManager m = (RenderSectionManager) managerField.get(r);
			if (m == null) {
				return false;
			}
			SortedRenderLists lists = m.getRenderLists();
			for (int i = 0; i < SIDE * SIDE; i++) {
				mask.put(i, 0);
			}
			if (lists == null) {
				return true;
			}
			Iterator<ChunkRenderList> it = lists.iterator(false);
			while (it.hasNext()) {
				ChunkRenderList l = it.next();
				RenderRegion g = l.getRegion();
				ByteIterator b = l.sectionsWithGeometryIterator(false);
				if (g == null || b == null) {
					continue;
				}
				int rx = g.getChunkX(), ry = g.getChunkY(), rz = g.getChunkZ();
				while (b.hasNext()) {
					int idx = b.nextByteAsInt();
					// (Sodium's LocalSectionIndex: x in bits 5-7, z in 2-4, y in 0-1)
					int cx = rx + ((idx >> 5) & 7) - camSX + MID, cz = rz + ((idx >> 2) & 7) - camSZ + MID, y = ry + (idx & 3) - minSY;
					if (cx >= 0 && cx < SIDE && cz >= 0 && cz < SIDE && y >= 0 && y < 32) {
						int k = cz * SIDE + cx;
						mask.put(k, mask.get(k) | (1 << y));
					}
				}
			}
			return true;
		} catch (Throwable t) {
			failed = true;
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: Sodium's drawn sections could not be read for the Fold's grid ({}): it guesses them from Sodium's reach as before", t.toString());
			return false;
		}
	}
}
