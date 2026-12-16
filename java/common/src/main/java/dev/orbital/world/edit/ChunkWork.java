package dev.orbital.world.edit;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * One chunk's changes in an `ActiveEdit`, gathered as its runs go in (`ActiveEdit.setRun`) and read when the chunk is finished:
 * which sections were touched, which blocks changed their light and which way, which columns' tops changed, whether its heightmaps
 * are rebuilt whole. Split out of ActiveEdit on 2026-12-04; `LightChecks` reads the light marks. With `FinishBatch` on (the default)
 * one is shared by every edit that changes the chunk until it is finished, so it holds all their changes.
 */
final class ChunkWork {
	/** The four heightmaps an edit keeps right (a finished chunk's: the `_WG` ones are generation's own). */
	static final Heightmap.Types[] MAPS = {
		Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE,
	};

	final LevelChunk chunk;
	final int sections;
	final byte[] touched;
	/** Blocks that became more opaque, and less, as one bit each (section index * 4096 + y << 8 | z << 4 | x). */
	long[] up, down;
	final LongArrayList always = new LongArrayList();
	final Heightmap[] maps = new Heightmap[4];
	boolean lit;
	long changed;
	/** The heightmaps are rebuilt at the end (too many blocks changed to keep them one by one). */
	boolean reprime;
	/**
	 * A block changed since the heightmaps were last right (set with `reprime`, and by every change after it): the finish rebuilds
	 * them. A later edit of the same tick that reads the surface here first puts them right (`FinishBatch.fresh`) and clears it.
	 */
	boolean stale;
	/** The columns changed (x + z * 16; ColumnFix.NONE: not changed): their highest block changed. */
	final int[] top = ColumnFix.columns();

	ChunkWork(LevelChunk chunk) {
		this.chunk = chunk;
		this.sections = chunk.getSectionsCount();
		this.touched = new byte[sections];
		// (marked unsaved as soon as an edit is in it, not only at its finish: a chunk unloaded between the two is then saved with its
		// blocks, not dropped as unchanged)
		chunk.markUnsaved();
		for (int i = 0; i < 4; i++) {
			maps[i] = chunk.getOrCreateHeightmapUnprimed(MAPS[i]);
		}
	}

	void mark(boolean upward, int index) {
		long[] a = upward ? up : down;
		if (a == null) {
			a = new long[sections * 64];
			if (upward) {
				up = a;
			} else {
				down = a;
			}
		}
		a[index >> 6] |= 1L << (index & 63);
		long[] other = upward ? down : up;
		if (other != null) {
			// (a block that changed back the other way is no longer changed the way it was)
			other[index >> 6] &= ~(1L << (index & 63));
		}
	}

	static boolean has(long[] a, int index) {
		return a != null && (a[index >> 6] & (1L << (index & 63))) != 0;
	}
}
