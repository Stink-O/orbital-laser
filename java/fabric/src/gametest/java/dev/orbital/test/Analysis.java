package dev.orbital.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What the tests measure on the land: column heights, shape rings, sky light, floating pieces. */
final class Analysis {
	private Analysis() {}

	/** The land before or after a strike, column by column over the volume's rectangle. */
	static final class Snap {
		final Vol v;
		final int w, d;
		final int[] surf, terr, gr;

		Snap(Vol v) {
			this.v = v;
			w = v.x1 - v.x0;
			d = v.z1 - v.z0;
			surf = new int[w * d];
			terr = new int[w * d];
			gr = new int[w * d];
			for (int i = 0; i < w; i++) {
				for (int j = 0; j < d; j++) {
					int x = v.x0 + i, z = v.z0 + j;
					int k = i + j * w;
					int s = v.surface(x, z);
					surf[k] = s;
					gr[k] = v.ground(x, z);
					int y = s - 1;
					// the terrain: the first solid block down from the top that is not a log, leaves or something standing in the grass
					while (y > v.minY) {
						BlockState b = v.get(x, y, z);
						if (b.isSolid() && !(b.getBlock() instanceof LeavesBlock) && !b.is(net.minecraft.tags.BlockTags.LOGS)) {
							break;
						}
						y--;
					}
					terr[k] = y + 1;
				}
			}
		}

		int idx(int x, int z) {
			return (x - v.x0) + (z - v.z0) * w;
		}
	}

	record LightResult(int columns, int bad, int badNear, List<String> samples) {}

	/** Columns whose sky light, one above the highest block, is not 15. `near` is the radius (from cx, cz) counted apart. */
	static LightResult light(Vol v, int cx, int cz, int near) {
		int cols = 0, bad = 0, badNear = 0;
		List<String> samples = new ArrayList<>();
		for (int x = v.x0; x < v.x1; x++) {
			for (int z = v.z0; z < v.z1; z++) {
				if (!v.loaded(x, z)) {
					continue;
				}
				int s = v.surface(x, z);
				if (s > v.maxY) {
					continue;
				}
				cols++;
				int l = v.sky(x, s, z);
				if (l != 15) {
					bad++;
					boolean n = Math.hypot(x - cx, z - cz) <= near;
					if (n) {
						badNear++;
					}
					if (samples.size() < 6 && (n || samples.isEmpty())) {
						samples.add("(" + x + ", " + s + ", " + z + ") sky " + l);
					}
				}
			}
		}
		return new LightResult(cols, bad, badNear, samples);
	}

	record Derived(int columns, int badHeights, int badSky, List<String> samples) {}

	private static final net.minecraft.world.level.levelgen.Heightmap.Types[] MAPS = {
		net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
		net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
	};

	/**
	 * What the world keeps worked out from the blocks, against the blocks, over every loaded chunk of the land: each column's four
	 * heightmaps (the highest block each counts, scanned down from the top) and its sky-light source height (a fresh
	 * ChunkSkyLightSources filled from the chunk, as the game fills one when a chunk loads). The block edits keep both up to date
	 * themselves (ActiveEdit), so this is what says they kept them right.
	 */
	static Derived derived(Vol v) {
		int cols = 0, badH = 0, badS = 0;
		List<String> samples = new ArrayList<>();
		net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
		for (int i = 0; i < v.cw; i++) {
			for (int j = 0; j < v.cd; j++) {
				net.minecraft.world.level.chunk.LevelChunk c = v.chunks[i + j * v.cw];
				if (c == null) {
					continue;
				}
				net.minecraft.world.level.lighting.ChunkSkyLightSources fresh = new net.minecraft.world.level.lighting.ChunkSkyLightSources(c);
				fresh.fillFrom(c);
				net.minecraft.world.level.lighting.ChunkSkyLightSources kept = c.getSkyLightSources();
				int top = c.getHighestSectionPosition() + 16;
				for (int lx = 0; lx < 16; lx++) {
					for (int lz = 0; lz < 16; lz++) {
						cols++;
						for (var t : MAPS) {
							int want = c.getMinY();
							for (int y = top - 1; y >= c.getMinY(); y--) {
								if (t.isOpaque().test(c.getBlockState(pos.set(lx, y, lz)))) {
									want = y + 1;
									break;
								}
							}
							int have = c.getHeight(t, lx, lz) + 1;
							if (have != want) {
								badH++;
								if (samples.size() < 6) {
									samples.add("heightmap " + t + " at (" + ((c.getPos().x() << 4) + lx) + ", " + ((c.getPos().z() << 4) + lz) + "): " + have + " kept, " + want + " from the blocks");
								}
							}
						}
						if (kept != null && kept.getLowestSourceY(lx, lz) != fresh.getLowestSourceY(lx, lz)) {
							badS++;
							if (samples.size() < 6) {
								samples.add("sky-light source at (" + ((c.getPos().x() << 4) + lx) + ", " + ((c.getPos().z() << 4) + lz) + "): " + kept.getLowestSourceY(lx, lz)
										+ " kept, " + fresh.getLowestSourceY(lx, lz) + " from the blocks");
							}
						}
					}
				}
			}
		}
		return new Derived(cols, badH, badS, samples);
	}

	/**
	 * A hash of each column's blocks, bottom to top (x fastest), to tell two runs' land apart column by column
	 * (tools/land-diff.py). Block state ids, so a changed property counts.
	 */
	static int[] columnHashes(Vol v) {
		int w = v.x1 - v.x0, d = v.z1 - v.z0;
		int[] out = new int[w * d];
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < d; j++) {
				int x = v.x0 + i, z = v.z0 + j;
				net.minecraft.world.level.chunk.LevelChunk c = v.chunk(x, z);
				if (c == null) {
					out[i + j * w] = 0;
					continue;
				}
				int h = 1;
				net.minecraft.world.level.chunk.LevelChunkSection[] secs = c.getSections();
				for (int s = 0; s < secs.length; s++) {
					net.minecraft.world.level.chunk.LevelChunkSection sec = secs[s];
					if (sec.hasOnlyAir()) {
						h = h * 31 + 7;
						continue;
					}
					for (int ly = 0; ly < 16; ly++) {
						h = h * 31 + net.minecraft.world.level.block.Block.getId(sec.getBlockState(x & 15, ly, z & 15));
					}
				}
				out[i + j * w] = h;
			}
		}
		return out;
	}

	/**
	 * Pieces hanging in the air. `components`, `blocks`... are the real ones: what fails the test. Leaves alone (`leafPieces`) are
	 * left as they are (block edits send no neighbour updates, so the leaves of a tree whose logs went stay up, and decay only if
	 * something updates them), and pieces resting on lava (`rafts`) are there by design where the laser says so (the Earthquake's
	 * crust): both are counted apart and never fail.
	 */
	record Floating(int components, int blocks, int logs, int leaves, int other, List<String> samples, int orphanLeaves, boolean capped,
			int leafPieces, int leafBlocks, int rafts, int raftBlocks) {}

	/**
	 * Pieces hanging in the air: blocks standing over the solid mass of the ground (a column's `gr`) that connect to nothing on it.
	 * What connects: every block that is not air, water or lava (a stone on a flower or a snow layer stands on it; a waterlogged
	 * block counts as itself), through the six faces,
	 * or (`diagonal`, the Colossi's statues, built in steps) the 26 round it; a piece that reaches the edge of the land looked at, or a
	 * column not loaded, is not counted (what it hangs from is not known). A piece counts by its solid blocks; one of leaves only is
	 * told apart, and (`rafts`) one lying on lava. Also the leaves with no log near (they would decay; told apart, not a failure).
	 */
	static Floating floating(Snap s, boolean diagonal, boolean rafts) {
		Vol v = s.v;
		it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap idx = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
		idx.defaultReturnValue(-1);
		it.unimi.dsi.fastutil.longs.LongArrayList cand = new it.unimi.dsi.fastutil.longs.LongArrayList();
		boolean capped = false;
		for (int x = v.x0; x < v.x1 && !capped; x++) {
			for (int z = v.z0; z < v.z1; z++) {
				if (!v.loaded(x, z)) {
					continue;
				}
				int k = s.idx(x, z);
				for (int y = s.gr[k]; y < s.surf[k]; y++) {
					BlockState b = v.get(x, y, z);
					if (!b.isAir() && !(b.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)
							&& !(b.getBlock() instanceof net.minecraft.world.level.block.BubbleColumnBlock)) {
						idx.put(pack(x, y, z), cand.size());
						cand.add(pack(x, y, z));
					}
				}
				if (cand.size() > 8_000_000) {
					capped = true;
					break;
				}
			}
		}
		int n = cand.size();
		int[] parent = new int[n];
		boolean[] touch = new boolean[n];
		boolean[] onLava = new boolean[n];
		for (int i = 0; i < n; i++) {
			parent[i] = i;
		}
		List<int[]> dirs = new ArrayList<>();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					int m = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
					if (m == 1 || (diagonal && m > 1)) {
						dirs.add(new int[] {dx, dy, dz});
					}
				}
			}
		}
		for (int i = 0; i < n; i++) {
			long c = cand.getLong(i);
			int x = unX(c), y = unY(c), z = unZ(c);
			for (int[] dd : dirs) {
				int nx = x + dd[0], ny = y + dd[1], nz = z + dd[2];
				if (nx < v.x0 || nx >= v.x1 || nz < v.z0 || nz >= v.z1 || !v.loaded(nx, nz)) {
					// (past the land looked at: what is there is not known)
					touch[i] = true;
					continue;
				}
				int j = idx.get(pack(nx, ny, nz));
				if (j >= 0) {
					union(parent, i, j);
				} else if (ny < s.gr[s.idx(nx, nz)]) {
					touch[i] = true;
				}
			}
			if (rafts && v.get(x, y - 1, z).getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) {
				onLava[i] = true;
			}
		}
		Map<Integer, int[]> comp = new HashMap<>(); // root -> {touch, solid, logs, leaves, firstIndex, onLava}
		for (int i = 0; i < n; i++) {
			int r = find(parent, i);
			final int fi = i;
			int[] cc = comp.computeIfAbsent(r, q -> new int[] {0, 0, 0, 0, fi, 0});
			if (touch[i]) {
				cc[0] = 1;
			}
			if (onLava[i]) {
				cc[5] = 1;
			}
			long c = cand.getLong(i);
			BlockState b = v.get(unX(c), unY(c), unZ(c));
			if (!b.isSolid()) {
				continue;
			}
			if (cc[1] == 0) {
				cc[4] = i;
			}
			cc[1]++;
			if (b.is(net.minecraft.tags.BlockTags.LOGS)) {
				cc[2]++;
			} else if (b.getBlock() instanceof LeavesBlock) {
				cc[3]++;
			}
		}
		int comps = 0, blocks = 0, logs = 0, leaves = 0, leafPieces = 0, leafBlocks = 0, raftN = 0, raftBlocks = 0;
		List<int[]> floats = new ArrayList<>();
		for (int[] cc : comp.values()) {
			if (cc[0] != 0 || cc[1] == 0) {
				continue;
			}
			if (cc[3] == cc[1]) {
				leafPieces++;
				leafBlocks += cc[1];
			} else if (cc[5] != 0) {
				raftN++;
				raftBlocks += cc[1];
			} else {
				comps++;
				blocks += cc[1];
				logs += cc[2];
				leaves += cc[3];
				floats.add(cc);
			}
		}
		floats.sort((a, b) -> b[1] - a[1]);
		List<String> samples = new ArrayList<>();
		for (int i = 0; i < Math.min(12, floats.size()); i++) {
			int[] cc = floats.get(i);
			long c = cand.getLong(cc[4]);
			BlockState b = v.get(unX(c), unY(c), unZ(c));
			// (and what is under its first block, six down: why it counts as hanging)
			StringBuilder under = new StringBuilder();
			for (int dy = 1; dy <= 6; dy++) {
				BlockState u = v.get(unX(c), unY(c) - dy, unZ(c));
				under.append(dy > 1 ? ", " : "").append(u.getBlock().builtInRegistryHolder().key().identifier().getPath());
			}
			samples.add(cc[1] + " blocks at (" + unX(c) + ", " + unY(c) + ", " + unZ(c) + ") e.g. " + b.getBlock().builtInRegistryHolder().key().identifier().getPath()
					+ " (" + cc[2] + " logs, " + cc[3] + " leaves; under it " + under + ")");
		}
		int orphan = 0;
		for (int i = 0; i < n; i++) {
			long c = cand.getLong(i);
			int x = unX(c), y = unY(c), z = unZ(c);
			if (!(v.get(x, y, z).getBlock() instanceof LeavesBlock)) {
				continue;
			}
			boolean log = false;
			for (int dx = -4; dx <= 4 && !log; dx++) {
				for (int dz = -4; dz <= 4 && !log; dz++) {
					for (int dy = -6; dy <= 3; dy++) {
						if (v.get(x + dx, y + dy, z + dz).is(net.minecraft.tags.BlockTags.LOGS)) {
							log = true;
							break;
						}
					}
				}
			}
			if (!log) {
				orphan++;
			}
		}
		return new Floating(comps, blocks, logs, leaves, blocks - logs - leaves, samples, orphan, capped, leafPieces, leafBlocks, raftN, raftBlocks);
	}

	private static int unX(long p) {
		return (int) (p >>> 40) - 2_000_000;
	}

	private static int unY(long p) {
		return (int) ((p >>> 24) & 0xffff) - 1024;
	}

	private static int unZ(long p) {
		return (int) (p & 0xffffff) - 2_000_000;
	}

	private static long pack(int x, int y, int z) {
		return ((long) (x + 2_000_000) << 40) | ((long) (y + 1024) << 24) | (z + 2_000_000L);
	}

	private static int find(int[] p, int a) {
		while (p[a] != a) {
			p[a] = p[p[a]];
			a = p[a];
		}
		return a;
	}

	private static void union(int[] p, int a, int b) {
		int ra = find(p, a), rb = find(p, b);
		if (ra != rb) {
			p[ra] = rb;
		}
	}

	/** The shape of the damage in rings of 10 blocks round (cx, cz). */
	record Shape(int rings, double[] meanDrop, int[] changed, int[] cols, int[] trees, int[] treesGone, int craterR, int flattenR,
			double bowlMedian, int maxDrop, int maxRise) {}

	static Shape shape(Snap before, Snap after, int cx, int cz, int docR, int maxR) {
		Vol v = before.v;
		int rings = maxR / 10 + 1;
		double[] sum = new double[rings];
		int[] cols = new int[rings], changed = new int[rings], trees = new int[rings], gone = new int[rings];
		List<Integer> annulus = new ArrayList<>();
		int maxDrop = 0, maxRise = 0;
		for (int x = v.x0; x < v.x1; x++) {
			for (int z = v.z0; z < v.z1; z++) {
				if (!v.loaded(x, z)) {
					continue;
				}
				double dist = Math.hypot(x + 0.5 - cx - 0.5, z - cz);
				int b = (int) (dist / 10);
				if (b >= rings) {
					continue;
				}
				int k = before.idx(x, z);
				int drop = before.terr[k] - after.terr[k];
				sum[b] += drop;
				cols[b]++;
				if (drop != 0 || before.surf[k] != after.surf[k]) {
					changed[b]++;
				}
				maxDrop = Math.max(maxDrop, drop);
				maxRise = Math.max(maxRise, -drop);
				if (docR > 0 && dist >= 0.25 * docR && dist <= 0.6 * docR) {
					annulus.add(drop);
				}
				if (before.surf[k] - before.terr[k] >= 4) {
					trees[b]++;
					if (after.surf[k] - after.terr[k] <= 2) {
						gone[b]++;
					}
				}
			}
		}
		double[] mean = new double[rings];
		int craterR = 0, flattenR = 0;
		for (int b = 0; b < rings; b++) {
			mean[b] = cols[b] == 0 ? 0 : sum[b] / cols[b];
			if (mean[b] >= 3) {
				craterR = (b + 1) * 10;
			}
			if (trees[b] >= 5 && gone[b] >= 0.9 * trees[b]) {
				flattenR = (b + 1) * 10;
			}
		}
		double median = 0;
		if (!annulus.isEmpty()) {
			int[] a = annulus.stream().mapToInt(Integer::intValue).toArray();
			Arrays.sort(a);
			median = a[a.length / 2];
		}
		return new Shape(rings, mean, changed, cols, trees, gone, craterR, flattenR, median, maxDrop, maxRise);
	}
}
