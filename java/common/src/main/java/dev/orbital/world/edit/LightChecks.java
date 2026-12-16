package dev.orbital.world.edit;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;

/**
 * Which blocks of a finished chunk the light engine is told about (`checkBlock`), for one `ActiveEdit`: the skin of each changed
 * region, not its inside, and not the blocks opened under the open sky where no light source is in reach (`propagateLightSources`
 * lights those). The port's own (Horizon's fork relights in the game's Rust engine); split out of ActiveEdit on 2026-12-04.
 * Caller: `ActiveEdit.finish`. The server game test's light oracle (`Oracle`, `-Dorbital.edit.oracle=true`) checks the result
 * against a full relight.
 */
final class LightChecks {
	/** Numbers for the engine's log: the checks queued, over every edit. */
	static long queued;

	private final ServerLevel level;
	/** The edit's chunks' changes (a neighbour's tell whether a block on the edge changed the same way). */
	private final Long2ObjectOpenHashMap<ChunkWork> work;
	/** Each chunk's brightest light in its sections' palettes, as `emitters` found it in this slice (-1: not looked at). */
	private final Long2IntOpenHashMap emitLevel = new Long2IntOpenHashMap();

	LightChecks(ServerLevel level, Long2ObjectOpenHashMap<ChunkWork> work) {
		this.level = level;
		this.work = work;
		emitLevel.defaultReturnValue(-1);
	}

	/** A new slice of the edit: what the world round a chunk holds may have changed since the last. */
	void newSlice() {
		emitLevel.clear();
	}

	/** A block giving light was set in chunk `key`: the emitters round it are looked for again. */
	void newLight(long key) {
		emitLevel.remove(key);
	}

	/**
	 * Queue the light checks: every block that changed in a way mixed (shape, emission, no change of dampening), and of the
	 * rest only those with a neighbour that did not change the same way: light only has to be worked out again from where a
	 * changed region meets what did not change, and the engine carries it through the inside. That keeps a crater's thousands
	 * of blocks to a skin of checks (each `checkBlock` is a task for the light thread).
	 */
	void queue(ChunkWork w, ThreadedLevelLightEngine light, int cx, int cz) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		LongArrayList batch = Tuning.columns ? new LongArrayList(w.always) : null;
		if (batch == null) {
			for (int k = 0; k < w.always.size(); k++) {
				light.checkBlock(pos.set(w.always.getLong(k)));
			}
		}
		queued += w.always.size();
		// (a block opened in a column that is open to the sky needs no check: `propagateLightSources` fills the column with sky
		// light and seeds its walls; but block light flows in from lit neighbours, so only where no emitter is within reach. A chunk
		// with no sky-light sources is lit by a mod's own light engine (ScalableLux nulls them; it crashed the server here until
		// 2026-12-04): it is told of every changed block, as `setBlock` tells it, not only the skin the game's engine needs)
		ChunkSkyLightSources sky = w.chunk.getSkyLightSources();
		boolean everyBlock = sky == null;
		Emitters em = Tuning.legacyLight || everyBlock ? null : emitters(cx, cz);
		boolean skipOpen = em != null;
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		for (int dir = 0; dir < 2; dir++) {
			long[] a = dir == 0 ? w.up : w.down;
			if (a == null) {
				continue;
			}
			for (int word = 0; word < a.length; word++) {
				long bits = a[word];
				while (bits != 0) {
					int b = Long.numberOfTrailingZeros(bits);
					bits &= bits - 1;
					int index = (word << 6) | b;
					int idx = index >> 12;
					int ly = (index >> 8) & 15, lz = (index >> 4) & 15, lx = index & 15;
					int y = (w.chunk.getSectionYFromSectionIndex(idx) << 4) + ly;
					boolean inside = !everyBlock && neighbour(a, w, idx, lx - 1, ly, lz, cx, cz, dir) && neighbour(a, w, idx, lx + 1, ly, lz, cx, cz, dir)
						&& neighbour(a, w, idx, lx, ly, lz - 1, cx, cz, dir) && neighbour(a, w, idx, lx, ly, lz + 1, cx, cz, dir)
						&& y > minY && y < maxY && neighbour(a, w, idx, lx, ly - 1, lz, cx, cz, dir) && neighbour(a, w, idx, lx, ly + 1, lz, cx, cz, dir);
					if (!inside && dir == 1 && skipOpen && (Tuning.openEdges || (lx > 0 && lx < 15 && lz > 0 && lz < 15)) && y >= sky.getLowestSourceY(lx, lz)
						&& !em.reach((cx << 4) + lx, y, (cz << 4) + lz)) {
						inside = true;
					}
					if (!inside) {
						if (batch != null) {
							batch.add(BlockPos.asLong((cx << 4) + lx, y, (cz << 4) + lz));
						} else {
							light.checkBlock(pos.set((cx << 4) + lx, y, (cz << 4) + lz));
						}
						queued++;
					}
				}
			}
		}
		if (batch != null && !batch.isEmpty() && !ColumnFix.checkAll(light, cx, cz, batch)) {
			// (one by one, as before, when the light engine cannot take them as one task)
			for (int k = 0; k < batch.size(); k++) {
				light.checkBlock(pos.set(batch.getLong(k)));
			}
		}
	}

	private static final Predicate<BlockState> EMITS = st -> st.getLightEmission() > 0;
	/** EMITS_AT_LEAST[n]: a state that gives light of n or more. */
	@SuppressWarnings("unchecked")
	private static final Predicate<BlockState>[] EMITS_AT_LEAST = new Predicate[16];

	static {
		for (int n = 0; n < 16; n++) {
			int at = n;
			EMITS_AT_LEAST[n] = st -> st.getLightEmission() >= at;
		}
	}
	/** Emitters of more than this reach (light level - 1) are not mapped: the chunk's open blocks are checked as before. */
	private static final int MAX_REACH = 6;
	private static final int MAX_EMITTERS = 400;

	/** The light emitters that can reach a chunk's blocks (their positions and how far their light goes). */
	private static final class Emitters {
		int n;
		int[] x = new int[16], y = new int[16], z = new int[16], r = new int[16];

		void add(int px, int py, int pz, int reach) {
			if (n == x.length) {
				x = java.util.Arrays.copyOf(x, n * 2);
				y = java.util.Arrays.copyOf(y, n * 2);
				z = java.util.Arrays.copyOf(z, n * 2);
				r = java.util.Arrays.copyOf(r, n * 2);
			}
			x[n] = px;
			y[n] = py;
			z[n] = pz;
			r[n++] = reach;
		}

		/** Whether an emitter's light can reach block (px, py, pz): light loses a level a step, so it goes at most its level - 1 blocks (Manhattan). */
		boolean reach(int px, int py, int pz) {
			for (int i = 0; i < n; i++) {
				if (Math.abs(x[i] - px) + Math.abs(y[i] - py) + Math.abs(z[i] - pz) <= r[i]) {
					return true;
				}
			}
			return false;
		}
	}

	/**
	 * The emitters in the loaded sections of the 3 x 3 chunks round (cx, cz) that can reach a block of chunk (cx, cz), or null when
	 * that cannot be told cheaply (an emitter that reaches far, or very many): block light flows into a block that opens next to a
	 * lit one, so a block opened under the sky needs its check only when an emitter is in reach. Sections that hold none (a
	 * palette check) cost nothing; the chunk's own are read whole, the neighbours' only along the edge their light can cross.
	 */
	private Emitters emitters(int cx, int cz) {
		int maxLevel = 0;
		LevelChunk[] near = new LevelChunk[9];
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				LevelChunk c = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
				near[(dx + 1) * 3 + dz + 1] = c;
				if (c == null) {
					continue;
				}
				// (each chunk's brightest palette entry once a slice: its neighbours' finishes ask again; a light this edit sets drops it)
				long key = ChunkPos.pack(cx + dx, cz + dz);
				int known = Tuning.columns ? emitLevel.get(key) : -1;
				if (known >= 0) {
					maxLevel = Math.max(maxLevel, known);
					continue;
				}
				int own = 0;
				for (LevelChunkSection sec : c.getSections()) {
					if (!sec.hasOnlyAir() && sec.maybeHas(EMITS)) {
						// (the brightest state in the section's palette, from the top down: a look at the palette a level, never the
						// 4,096 blocks (counting them was a tenth of the Fold's server tick); the palette may still hold a state no
						// block has any more, which only widens the search below, never narrows it)
						for (int lv = 15; lv > own; lv--) {
							if (sec.maybeHas(EMITS_AT_LEAST[lv])) {
								own = lv;
								break;
							}
						}
					}
				}
				if (Tuning.columns) {
					emitLevel.put(key, own);
				}
				maxLevel = Math.max(maxLevel, own);
			}
		}
		Emitters out = new Emitters();
		if (maxLevel == 0) {
			return out;
		}
		int reachMax = maxLevel - 1;
		if (reachMax > MAX_REACH) {
			return null;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				LevelChunk c = near[(dx + 1) * 3 + dz + 1];
				if (c == null) {
					continue;
				}
				int x0 = dx < 0 ? 16 - reachMax : 0, x1 = dx > 0 ? reachMax - 1 : 15;
				int z0 = dz < 0 ? 16 - reachMax : 0, z1 = dz > 0 ? reachMax - 1 : 15;
				LevelChunkSection[] secs = c.getSections();
				for (int i = 0; i < secs.length; i++) {
					LevelChunkSection sec = secs[i];
					if (sec.hasOnlyAir() || !sec.maybeHas(EMITS)) {
						continue;
					}
					int by = c.getSectionYFromSectionIndex(i) << 4;
					for (int ly = 0; ly < 16; ly++) {
						for (int lz = z0; lz <= z1; lz++) {
							for (int lx = x0; lx <= x1; lx++) {
								int e = sec.getBlockState(lx, ly, lz).getLightEmission();
								if (e > 0) {
									if (out.n >= MAX_EMITTERS) {
										return null;
									}
									out.add(((cx + dx) << 4) + lx, by + ly, ((cz + dz) << 4) + lz, e - 1);
								}
							}
						}
					}
				}
			}
		}
		return out;
	}

	/** Whether the block at local (lx, ly, lz) of section `idx` (maybe over the edge of the chunk or section) changed the same way. */
	private boolean neighbour(long[] own, ChunkWork w, int idx, int lx, int ly, int lz, int cx, int cz, int dir) {
		int i = idx;
		if (ly < 0) {
			ly = 15;
			i--;
		} else if (ly > 15) {
			ly = 0;
			i++;
		}
		if (i < 0 || i >= w.sections) {
			return false;
		}
		long[] a = own;
		if (lx < 0 || lx > 15 || lz < 0 || lz > 15) {
			int ncx = cx + (lx < 0 ? -1 : lx > 15 ? 1 : 0);
			int ncz = cz + (lz < 0 ? -1 : lz > 15 ? 1 : 0);
			ChunkWork o = work.get(ChunkPos.pack(ncx, ncz));
			if (o == null) {
				return false;
			}
			a = dir == 0 ? o.up : o.down;
			lx &= 15;
			lz &= 15;
		}
		return ChunkWork.has(a, (i << 12) | (ly << 8) | (lz << 4) | lx);
	}
}
