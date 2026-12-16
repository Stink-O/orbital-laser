package dev.orbital.tsunami;

import static dev.orbital.util.RustMath.key;
import static dev.orbital.tsunami.TsUtil.fvnoise;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import dev.orbital.util.RustMath;

/**
 * The Tsunami's land (tsunami.rs's `ts_work`, `ts_chunk`, `ts_ponds`, `ponds`): every column of a swath about 700 across is read
 * (`Plan.Read`) in the order the front reaches it; each chunk is changed on one tick (`Plan.Edit`) a second after its water is
 * deep, hidden under it: everything that stood on the land goes (trees, plants, buildings: all but what stays), the soil is
 * scoured to mud, packed mud, gravel, sand and coarse dirt in streaks along the flow, the wreckage of what stood there is laid
 * back down along the flow, a few boulders are left, and every mob and item in the chunk dies. The water it leaves stands in
 * the hollows (`ponds`). One stage a tick: it asks for the reads a few at a time, takes in their answers and works their chunks
 * until the stage's share of the fuel meter (`TS_STAGE`) is spent.
 */
final class TsLand {
	/** How much of each column is read (down from its world-surface top, and up from it), and the chunks in a read (about 25,000 columns). */
	static final int TS_BELOW = 40;
	static final int TS_ABOVE = 1;
	static final int TS_PART = 96;
	/** A stage's work (the meter), and how long the land's work waits for chunks the world has not loaded before it leaves them. */
	static final long TS_STAGE = 5_000_000L;
	static final double TS_LAND_BY = 38.0;
	/** The ponds: how many chunks a tile is across, its columns across, the most water left over a hollow's floor, in all. */
	static final int TS_TILE = 4;
	static final int TS_T_W = 64;
	static final int TS_POND_DEEP = 3;
	static final int TS_PONDS = 26_000;

	/** What a column of a read holds (the Rust's `Col`). */
	private static final class Col {
		int g, top;
		boolean fluid;
		int soil;
		/** Standing on it: the wreck block to lay (a palette index; -1 none) and the logs there. */
		int wreck, logs, stand;
		boolean tree, bld, hole;
		int wtop;
	}

	/** A column as the ponds see it: its height, whether water may stand on it, whether it lets water away whatever its height. */
	private static final short NONE_H = Short.MIN_VALUE;

	/** An answer being worked: its kinds, its chunks, how far it has got. */
	private static final class Cur {
		final Columns.Answer a;
		final TsBlocks.Kind[] kinds;
		final List<TsPlan.Chunk> chunks;
		int k;

		Cur(Columns.Answer a, TsBlocks.Kind[] kinds, List<TsPlan.Chunk> chunks) {
			this.a = a;
			this.kinds = kinds;
			this.chunks = chunks;
		}
	}

	private static final class Land {
		final short[] h = new short[256];
		final boolean[] fill = new boolean[256];
		final boolean[] drains = new boolean[256];

		Land() {
			Arrays.fill(h, NONE_H);
			Arrays.fill(drains, true);
		}
	}

	private final TsGeo geo;
	private final List<TsPlan.Chunk> chunks;
	private final int[] tags;
	private int asked, taken;
	private Cur cur;
	private List<TsPlan.Chunk> retry = new ArrayList<>();
	private int retryTag = -1;
	private List<TsPlan.Chunk> retryChunks;
	private double nextRetry;
	private final int seed;
	/** The map's counts: trees, buildings, the land's height summed, and the columns summed, a cell each. */
	private final int[] mapT = new int[TsTable.TSM_S * TsTable.TSM_U], mapB = new int[mapT.length], mapH = new int[mapT.length], mapN = new int[mapT.length];
	private boolean mapDirty;
	private double mapTold = -1.0;
	private int changed;
	private long swept;
	private boolean done;
	private int boats;
	private final Map<Long, Land> lands = new HashMap<>();
	private List<int[]> tiles;
	private int ponded;
	private final int gy;

	TsLand(TsGeo geo, List<TsPlan.Chunk> chunks, int[] tags, int seed, int gy) {
		this.geo = geo;
		this.chunks = chunks;
		this.tags = tags;
		this.seed = seed;
		this.gy = gy;
	}

	// ---- the numbers ----

	private static double chance(int x, int z, int seed, int k) {
		return mh(x * 73_856_093 ^ z * 19_349_663, seed, k);
	}

	/** A number for the column that varies over the land in patches a tree or two across (0 to 1, mostly middling). */
	private static double coherent(int x, int z, int seed) {
		float fx = (float) x, fz = (float) z;
		float sd = (float) (seed & 0xFFFFFFFFL);
		float n = 0.6f * fvnoise(fx * 0.045f + sd, fz * 0.045f) + 0.3f * fvnoise(fx * 0.12f + 7.0f, fz * 0.12f + sd * 0.5f);
		// (stretched a little so it reaches both ends of 0 to 1 and the edge is a real edge)
		return RustMath.maxMin(((double) n - 0.12) * 1.25 + 0.1 * chance(x, z, seed, 1), 0.0, 1.0);
	}

	/** A log laid on its side along the flow (`alongX`), as its block name with state. */
	private static String lying(String name, boolean alongX) {
		return name + "[axis=" + (alongX ? "x" : "z") + "]";
	}

	/** The block the soil's top turns to in streaks along the flow: mud, packed mud, coarse dirt, gravel, sand, clay. */
	static String scoured(int kind, double n, double h) {
		switch (kind) {
			case 2:
				return n < 0.5 ? "minecraft:sand" : n < 0.72 ? "minecraft:gravel" : h < 0.5 ? "minecraft:coarse_dirt" : "minecraft:mud";
			case 3:
				return n < 0.55 ? "minecraft:gravel" : n < 0.8 ? "minecraft:coarse_dirt" : "minecraft:sand";
			default:
				if (n < 0.30) {
					return "minecraft:mud";
				} else if (n < 0.46) {
					return h < 0.6 ? "minecraft:mud" : "minecraft:packed_mud";
				} else if (n < 0.62) {
					return "minecraft:coarse_dirt";
				} else if (n < 0.80) {
					return h < 0.7 ? "minecraft:gravel" : "minecraft:coarse_dirt";
				}
				return h < 0.5 ? "minecraft:sand" : "minecraft:clay";
		}
	}

	/** `Blocks::put`, with the fuel it spends (60 + 8 for each block type so far, before anything is checked). */
	private static void put(Blocks b, int x, int z, int y0, int y1, String block) {
		TsUtil.Meter.spend(60 + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, null, false);
	}

	private static Blocks newBlocks() {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		return b;
	}

	// ---- the water it leaves ----

	/**
	 * The water that stays on a tile: for each column (`h`, `fill`, `drains`, row by row) the level its water stands at, if any
	 * (index, level pairs). Priority flood: from the edge and whatever drains, lowest first, each column's level the higher of its
	 * own height and the lowest way out of it; then each hollow is let down to `TS_POND_DEEP` over its floor.
	 */
	static List<int[]> ponds(short[] h, boolean[] fill, boolean[] drains, int n) {
		int len = h.length;
		TsUtil.Meter.spend(40L * len);
		short[] level = new short[len];
		Arrays.fill(level, Short.MIN_VALUE);
		boolean[] seen = new boolean[len];
		java.util.PriorityQueue<Long> heap = new java.util.PriorityQueue<>(4 * n);
		for (int i = 0; i < len; i++) {
			int x = i % n, z = i / n;
			if (x == 0 || z == 0 || x == n - 1 || z == n - 1 || drains[i]) {
				seen[i] = true;
				// (what drains takes the water down to its own height, or to nothing if nothing is known of it)
				level[i] = h[i];
				heap.add(((long) h[i] << 32) + i);
			}
		}
		while (!heap.isEmpty()) {
			long e = heap.poll();
			int i = (int) (e & 0xFFFFFFFFL);
			short lv = (short) (e >> 32);
			TsUtil.Meter.spend(700);
			int x = i % n, z = i / n;
			if (x > 0) {
				go(i - 1, lv, h, seen, level, heap);
			}
			if (x + 1 < n) {
				go(i + 1, lv, h, seen, level, heap);
			}
			if (z > 0) {
				go(i - n, lv, h, seen, level, heap);
			}
			if (z + 1 < n) {
				go(i + n, lv, h, seen, level, heap);
			}
		}
		// each hollow (the columns under its level, joined side by side) let down to a few blocks over its floor; a column that may
		// not hold water closes the whole hollow
		boolean[] group = new boolean[len];
		List<int[]> out = new ArrayList<>();
		int[] stack = new int[len];
		int[] members = new int[len];
		for (int i = 0; i < len; i++) {
			TsUtil.Meter.spend(12);
			if (group[i] || level[i] <= h[i]) {
				continue;
			}
			group[i] = true;
			int sp = 0, mn = 0;
			stack[sp++] = i;
			int floor = Short.MAX_VALUE;
			boolean ok = true;
			while (sp > 0) {
				int c = stack[--sp];
				TsUtil.Meter.spend(160);
				members[mn++] = c;
				floor = Math.min(floor, h[c]);
				ok &= fill[c];
				int x = c % n, z = c / n;
				for (int k = 0; k < 4; k++) {
					int d;
					boolean on;
					switch (k) {
						case 0 -> {
							d = c - 1;
							on = x > 0;
						}
						case 1 -> {
							d = c + 1;
							on = x + 1 < n;
						}
						case 2 -> {
							d = c - n;
							on = z > 0;
						}
						default -> {
							d = c + n;
							on = z + 1 < n;
						}
					}
					if (on && !group[d] && level[d] > h[d]) {
						group[d] = true;
						stack[sp++] = d;
					}
				}
			}
			if (!ok || mn < 4) {
				continue;
			}
			int lv = Math.min(level[i], (short) Math.min(floor + TS_POND_DEEP, Short.MAX_VALUE));
			for (int m = 0; m < mn; m++) {
				int c = members[m];
				if (h[c] < lv) {
					out.add(new int[] {c, lv});
				}
			}
		}
		return out;
	}

	private static void go(int j, short lv, short[] h, boolean[] seen, short[] level, java.util.PriorityQueue<Long> heap) {
		if (!seen[j]) {
			seen[j] = true;
			short l = (short) Math.max(lv, h[j]);
			level[j] = l;
			heap.add(((long) l << 32) + j);
		}
	}

	/** One stage of the ponds: a tile at a time, once the land is all read. */
	private void tsPonds(double now, Plan q) {
		int tile = TS_TILE;
		if (tiles == null) {
			java.util.TreeSet<Long> set = new java.util.TreeSet<>();
			List<int[]> t = new ArrayList<>();
			for (TsPlan.Chunk c : chunks) {
				int a = Math.floorDiv(c.cx(), tile), b = Math.floorDiv(c.cz(), tile);
				if (set.add(((long) a << 32) ^ (b & 0xFFFFFFFFL))) {
					t.add(new int[] {a, b});
				}
			}
			t.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
			TsUtil.Meter.spend(100L * t.size());
			tiles = t;
		}
		short[] bh = new short[TS_T_W * TS_T_W];
		boolean[] bfill = new boolean[bh.length], bdrains = new boolean[bh.length];
		while (TsUtil.Meter.spent() < TS_STAGE && ponded < TS_PONDS) {
			if (tiles.isEmpty()) {
				return;
			}
			int[] tz = tiles.remove(tiles.size() - 1);
			int tx0 = tz[0], tz0 = tz[1];
			for (int cz = 0; cz < tile; cz++) {
				for (int cx = 0; cx < tile; cx++) {
					Land l = lands.get(key(tx0 * tile + cx, tz0 * tile + cz));
					for (int i = 0; i < 256; i++) {
						int at = (cz * 16 + i / 16) * TS_T_W + cx * 16 + i % 16;
						if (l != null) {
							bh[at] = l.h[i];
							bfill[at] = l.fill[i];
							bdrains[at] = l.drains[i];
						} else {
							bh[at] = NONE_H;
							bfill[at] = false;
							bdrains[at] = true;
						}
					}
				}
			}
			TsUtil.Meter.spend(3L * TS_T_W * TS_T_W);
			// (a tile with nothing swept on it holds nothing of ours)
			List<int[]> found = ponds(bh, bfill, bdrains, TS_T_W);
			if (found.isEmpty()) {
				continue;
			}
			// (each chunk's water in on one tick, while the falling water still hides it)
			Map<Long, Object[]> byChunk = new LinkedHashMap<>();
			for (int[] f : found) {
				int i = f[0], lv = f[1];
				int lx = i % TS_T_W, lz = i / TS_T_W;
				int x = tx0 * tile * 16 + lx, z = tz0 * tile * 16 + lz;
				Object[] e = byChunk.get(key(x >> 4, z >> 4));
				if (e == null) {
					e = new Object[] {newBlocks(), lv};
					byChunk.put(key(x >> 4, z >> 4), e);
				}
				put((Blocks) e[0], x, z, bh[i] + 1, lv, "minecraft:water");
				e[1] = Math.max((Integer) e[1], lv);
				TsUtil.Meter.spend(200);
				ponded++;
			}
			for (Map.Entry<Long, Object[]> en : byChunk.entrySet()) {
				int cx = (int) (en.getKey() >> 32), cz = (int) (long) en.getKey();
				Blocks b = (Blocks) en.getValue()[0];
				int lv = (Integer) en.getValue()[1];
				double s = geo.sOf((double) (cx * 16) + 8.0, (double) (cz * 16) + 8.0);
				double fp = geo.fallsPast(s, (double) lv - geo.t[1] + 1.5);
				double t = Double.isNaN(fp) ? now + 0.1 : Math.max(fp, now + 0.1);
				q.blocks((float) t, b);
			}
		}
	}

	// ---- one chunk of a read ----

	/** One chunk of a read: its columns swept, scoured and strewn, as one edit. False when a column of it was not loaded. */
	private boolean tsChunk(Cur cur, int k, double now, Plan q) {
		TsPlan.Chunk ch = cur.chunks.get(k);
		int cx = ch.cx(), cz = ch.cz();
		double arr = ch.arr();
		Columns.Answer a = cur.a;
		int x0 = cx * 16, z0 = cz * 16;
		// (the chunk's columns, in the order they were asked: row by row)
		Col[] cols = new Col[256];
		for (int i = 0; i < 256; i++) {
			int idx = k * 256 + i;
			if (idx >= a.count() || !a.known(idx)) {
				return false;
			}
			TsUtil.Meter.spend(260);
			int surface = a.surface(idx);
			int base = surface - a.below();
			int g = Integer.MIN_VALUE, top = Integer.MIN_VALUE;
			boolean haveG = false, haveTop = false, fluid = false;
			int soil = 0, wreck = -1;
			boolean hole = false;
			int wtop = Integer.MIN_VALUE;
			int logs = 0, stand = 0;
			boolean tree = false, bld = false;
			for (int j = a.per() - 1; j >= 0; j--) {
				TsUtil.Meter.spend(24);
				int b = a.block(idx, j);
				TsBlocks.Kind kind = b < cur.kinds.length ? cur.kinds[b] : TsBlocks.Kind.UNKNOWN;
				int y = base + j;
				int cls = kind.cls();
				if (cls == 0) {
					continue;
				}
				if (cls == 1) {
					fluid = true;
					wtop = Math.max(wtop, y);
				} else if (cls == 2 || cls == 8) {
					g = y;
					haveG = true;
					soil = kind.soil();
					hole = cls == 8;
					for (int kk = 1; kk <= 4; kk++) {
						TsUtil.Meter.spend(24);
						if (j >= kk && (a.block(idx, j - kk) >= cur.kinds.length || cur.kinds[a.block(idx, j - kk)].cls() != 2)) {
							hole = true;
						}
					}
					break;
				} else {
					if (!haveTop) {
						top = y;
						haveTop = true;
					}
					stand = Math.min(stand + 1, 255);
					if (cls == 3) {
						logs = Math.min(logs + 1, 255);
					}
					tree |= cls == 3 || cls == 4;
					bld |= cls == 7;
					if (wreck == -1 && (kind.wreck() || cls == 3)) {
						wreck = b;
					}
				}
			}
			if (haveG) {
				Col c = new Col();
				c.g = g;
				c.top = haveTop ? top : g;
				c.fluid = fluid;
				c.soil = soil;
				c.wreck = wreck;
				c.logs = logs;
				c.stand = stand;
				c.tree = tree;
				c.bld = bld;
				c.hole = hole;
				c.wtop = wtop;
				cols[i] = c;
			}
		}
		Blocks b = newBlocks();
		double ty = geo.t[1];
		// (what the wave does is worked out for each 4 by 4 cells' middle: its strength, the water's height)
		double[] cellM = new double[16], cellP = new double[16];
		for (int c = 0; c < 16; c++) {
			double mx = (double) (x0 + (c % 4) * 4) + 2.0, mz = (double) (z0 + (c / 4) * 4) + 2.0;
			double s = geo.sOf(mx, mz), u = geo.uOf(mx, mz);
			double m = TsPlan.mask(geo, s, u);
			if (m > 0.0) {
				cellM[c] = m;
				cellP[c] = geo.peak(s, u);
			}
		}
		// (the wreck to strew: a column's wood or building, laid down in the chunk along the flow)
		List<int[]> wrecks = new ArrayList<>();
		int[] gs = new int[256];
		Arrays.fill(gs, Integer.MIN_VALUE);
		boolean[] reached = new boolean[256];
		// (the land as the ponds will see it: its height after all this, and what they may not lean on or fill)
		Land land = new Land();
		List<Object[]> drift = new ArrayList<>();
		boolean alongX = Math.abs(geo.m[0]) > Math.abs(geo.m[1]);
		for (int i = 0; i < 256; i++) {
			int lx = i % 16, lz = i / 16;
			int x = x0 + lx, z = z0 + lz;
			Col c = cols[i];
			if (c == null) {
				continue;
			}
			gs[i] = c.g;
			land.h[i] = (short) (c.fluid ? Math.max(c.wtop, c.g) : c.g);
			land.fill[i] = false;
			land.drains[i] = c.hole || c.fluid;
			TsUtil.Meter.spend(420);
			// (the pass's map: trees, buildings, the land's height, a column in four for the height)
			if (c.tree || c.bld || (lx % 2 == 0 && lz % 2 == 0)) {
				double s = geo.sOf((double) x + 0.5, (double) z + 0.5), u = geo.uOf((double) x + 0.5, (double) z + 0.5);
				int mc = TsTable.mapCell(s, u);
				if (mc >= 0) {
					mapT[mc] += c.tree ? 1 : 0;
					mapB[mc] += c.bld ? 1 : 0;
					if (lx % 2 == 0 && lz % 2 == 0) {
						mapH[mc] += c.g - (int) ty;
						mapN[mc] += 1;
					}
					mapDirty = true;
				}
			}
			double m = cellM[(lz / 4) * 4 + lx / 4], peak = cellP[(lz / 4) * 4 + lx / 4];
			double over = peak - ((double) c.g - ty);
			boolean take = !c.fluid && m > 0.0 && coherent(x, z, seed) < m && over >= 2.0;
			if (!take) {
				// (a tree the water went through and left: some timber jammed up in its crown)
				if (!c.fluid && c.tree && c.top > c.g + 4 && over > -8.0 && (m > 0.0 || over < 10.0) && chance(x, z, seed, 11) < 0.02) {
					int y = c.g + 1 + (int) ((double) (c.top - c.g) * (0.45 + 0.35 * chance(x, z, seed, 12)));
					String log = lying("minecraft:oak_log", alongX);
					for (int kk = 0; kk < 4; kk++) {
						int ax = alongX ? Math.min(kk, 15 - lx) : 0, az = alongX ? 0 : Math.min(kk, 15 - lz);
						put(b, x + ax, z + az, y, y, log);
					}
				}
				continue;
			}
			reached[i] = true;
			swept++;
			// (what is left of what stood there: snapped trunks, the footings of the walls)
			int keep;
			if (c.bld) {
				int v = (int) (fvnoise((float) x * 0.21f + (float) (seed & 0xFFFFFFFFL), (float) z * 0.21f) * 3.6f) - (chance(x, z, seed, 13) < 0.15 ? 1 : 0);
				keep = Math.max(0, Math.min(v, Math.min(c.stand, 3)));
			} else if (c.logs > 0 && chance(x, z, seed, 9) < 0.6) {
				keep = Math.min(1 + (int) (chance(x, z, seed, 10) * 3.0), c.logs);
			} else {
				keep = 0;
			}
			if (c.top > c.g) {
				put(b, x, z, c.g + 1 + keep, c.top, "minecraft:air");
				if (c.wreck != -1 && chance(x, z, seed, 2) < Math.min(0.04 + 0.014 * (double) Math.min(c.stand, 12), 0.18)) {
					wrecks.add(new int[] {i, c.wreck, c.logs});
				}
			}
			land.h[i] = (short) (c.g + keep);
			land.fill[i] = keep == 0 && !c.hole;
			land.drains[i] = c.hole;
			// (the soil scoured in streaks along the flow, the strongest of them gouged out in channels)
			if (c.soil != 0 && keep == 0) {
				// (each column's own, so a streak's edges wander and fray: a cell's would be a straight-sided patch)
				TsUtil.Meter.spend(160);
				double s = geo.sOf((double) x + 0.5, (double) z + 0.5), u = geo.uOf((double) x + 0.5, (double) z + 0.5);
				double n = (double) fvnoise((float) (s * 0.011) + geo.sd, (float) (u * 0.075));
				double fray = 0.22 * ((double) fvnoise((float) s * 0.09f + 3.0f, (float) u * 0.31f + geo.sd) - 0.5) + 0.13 * (chance(x, z, seed, 18) - 0.5);
				String r = scoured(c.soil, RustMath.maxMin(n + fray, 0.0, 1.0), chance(x, z, seed, 7));
				boolean byWater = side(cols, lz, lx, 0, 1) || side(cols, lz, lx, 1, 0) || (lx > 0 && cols[i - 1] != null && cols[i - 1].fluid)
						|| (lz > 0 && cols[i - 16] != null && cols[i - 16].fluid);
				// (`side(dx, dz)`: the Rust reads the column one over, the row's end running into the next row's start)
				if (c.soil == 1 && n > 0.74 && !byWater && over > 6.0 && chance(x, z, seed, 3) < 0.92) {
					int d = 1 + (int) ((n - 0.74) / 0.26 * 4.0);
					put(b, x, z, c.g - d + 1, c.g, "minecraft:air");
					int ground = c.g - d;
					gs[i] = ground;
					put(b, x, z, ground, ground, chance(x, z, seed, 14) < 0.5 ? "minecraft:gravel" : "minecraft:mud");
					land.h[i] = (short) ground;
				} else {
					put(b, x, z, c.g, c.g, r);
					if (c.soil == 1 && n > 0.7 && chance(x, z, seed, 3) < 0.35) {
						put(b, x, z, c.g - 1, c.g - 1, r.equals("minecraft:gravel") ? "minecraft:gravel" : "minecraft:mud");
					}
				}
			}
			// (the wrack: what it carried dropped at the limit of its reach, in a line along the high water)
			boolean edge = over < 8.0 || m < 0.3;
			if (edge && keep == 0 && chance(x, z, seed, 15) < 0.3) {
				double pick = chance(x, z, seed, 16);
				String block;
				if (pick < 0.42) {
					block = lying(pick < 0.2 ? "minecraft:oak_log" : "minecraft:spruce_log", alongX);
				} else if (pick < 0.7) {
					block = "minecraft:oak_planks";
				} else if (pick < 0.85) {
					block = "minecraft:spruce_planks";
				} else {
					block = "minecraft:gravel";
				}
				drift.add(new Object[] {i, block, pick < 0.7 ? 1 : 1 + (int) (chance(x, z, seed, 17) * 2.0)});
			}
		}
		for (Object[] d : drift) {
			int i = (Integer) d[0], h = (Integer) d[2];
			if (reached[i] && gs[i] != Integer.MIN_VALUE) {
				int x = x0 + i % 16, z = z0 + i / 16;
				put(b, x, z, gs[i] + 1, gs[i] + h, (String) d[1]);
				land.h[i] = (short) (gs[i] + h);
				land.fill[i] = false;
			}
		}
		// the wreckage: laid in the chunk, downstream of where it stood, a log along the flow or a block of what the building was,
		// a stack or two high
		for (int[] w : wrecks) {
			int i = w[0], logs = w[2];
			int x = x0 + i % 16, z = z0 + i / 16;
			String name = a.palette().get(w[1]);
			int dx = (int) round(geo.m[0] * (2.0 + 11.0 * chance(x, z, seed, 4))), dz = (int) round(geo.m[1] * (2.0 + 11.0 * chance(x, z, seed, 5)));
			TsUtil.Meter.spend(1_500);
			boolean log = (logs > 0 && name.contains("log")) || name.contains("wood");
			int len = log ? 3 + (int) (chance(x, z, seed, 6) * 5.0) : 1;
			for (int step = 0; step < len; step++) {
				int ox = log ? (alongX ? step : 0) : 0, oz = log ? (alongX ? 0 : step) : 0;
				int lx = Math.max(0, Math.min(i % 16 + dx + ox, 15)), lz = Math.max(0, Math.min(i / 16 + dz + oz, 15));
				int j = lz * 16 + lx;
				if (!reached[j] || gs[j] == Integer.MIN_VALUE) {
					continue;
				}
				TsUtil.Meter.spend(1_500);
				int br = name.indexOf('[');
				String plain = br < 0 ? name : name.substring(0, br);
				String block = log ? lying(plain, alongX) : plain;
				int h = log ? 1 : 1 + (int) (chance(x, z, seed, 8) * 2.0);
				put(b, x0 + lx, z0 + lz, gs[j] + 1, gs[j] + h, block);
				land.h[j] = (short) Math.min(gs[j] + h, Short.MAX_VALUE);
				land.fill[j] = false;
			}
		}
		// a few boulders: a lump of rock a few blocks across, where the flow dropped it
		String[] rocks = {"minecraft:cobblestone", "minecraft:mossy_cobblestone", "minecraft:andesite", "minecraft:tuff"};
		for (int n = 0; n < 3; n++) {
			if (chance(cx, cz, seed, 20 + n) > 0.18) {
				continue;
			}
			int i = (int) (chance(cx, cz, seed, 30 + n) * 255.0);
			int lx = Math.min(i % 16, 14), lz = Math.min(i / 16, 14);
			String rock = rocks[(int) (chance(cx, cz, seed, 40 + n) * 4.0) % 4];
			for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
				int j = (lz + o[1]) * 16 + lx + o[0];
				if (reached[j] && gs[j] != Integer.MIN_VALUE) {
					int h = 1 + (int) (chance(x0 + lx + o[0], z0 + lz + o[1], seed, 50) * 2.0);
					put(b, x0 + lx + o[0], z0 + lz + o[1], gs[j] + 1, gs[j] + h, rock);
					land.h[j] = (short) Math.min(gs[j] + h, Short.MAX_VALUE);
					land.fill[j] = false;
				}
			}
		}
		lands.put(key(cx, cz), land);
		double rise = TsGeo.riseT(geo.sOf((double) x0 + 8.0, (double) z0 + 8.0));
		float t = (float) Math.max(arr + rise + 0.2, now + 0.1);
		if (!b.runs.isEmpty()) {
			changed++;
			q.blocks(t, b);
		}
		// (every mob and dropped item in the chunk, as the water reaches it)
		q.at(t - 0.4f, "kill @e[type=!minecraft:player,x=" + x0 + ",y=-70,z=" + z0 + ",dx=15,dy=520,dz=15]");
		// (now and then a boat, carried off some lake or river and left far inland, out on the mud)
		if (boats < 36 && chance(cx, cz, seed, 60) < 0.05) {
			int i = 17 * (1 + (int) (chance(cx, cz, seed, 61) * 13.0));
			if (reached[i] && gs[i] != Integer.MIN_VALUE) {
				String kind = chance(cx, cz, seed, 62) < 0.6 ? "oak" : "spruce";
				int yaw = (int) (chance(cx, cz, seed, 63) * 360.0);
				q.at(t + 0.8f, "summon minecraft:" + kind + "_boat " + (x0 + i % 16) + " " + (gs[i] + 1) + " " + (z0 + i / 16) + " {Rotation:[" + yaw + "f,0f]}");
				boats++;
			}
		}
		return true;
	}

	/** The Rust's `side(dx, dz)`: whether the column at `lz + dz`, `lx + dx` (row-major index, so a row's end runs into the next row) holds water. */
	private static boolean side(Col[] cols, int lz, int lx, int dx, int dz) {
		int idx = Math.min(Math.min(lz, 15) + dz, 255) * 16 + lx + dx;
		return idx < cols.length && cols[idx] != null && cols[idx].fluid;
	}

	// ---- the stage ----

	/** The next answer in, worked out for its chunks: a retry's if one is out and in, else the next part's. */
	private Cur nextAnswer() {
		if (retryTag >= 0) {
			Columns.Answer a = Columns.take(retryTag);
			if (a != null) {
				List<TsPlan.Chunk> cs = retryChunks;
				retryTag = -1;
				retryChunks = null;
				TsUtil.Meter.spend(2_000);
				return new Cur(a, kinds(a), cs);
			}
		}
		if (taken < asked) {
			Columns.Answer a = Columns.take(tags[taken]);
			if (a != null) {
				int part = taken;
				taken++;
				TsUtil.Meter.spend(2_000);
				int c0 = part * TsLand.TS_PART, c1 = Math.min((part + 1) * TsLand.TS_PART, chunks.size());
				return new Cur(a, kinds(a), new ArrayList<>(chunks.subList(c0, c1)));
			}
		}
		return null;
	}

	private static TsBlocks.Kind[] kinds(Columns.Answer a) {
		TsBlocks.Kind[] k = new TsBlocks.Kind[a.palette().size()];
		for (int i = 0; i < k.length; i++) {
			k[i] = TsBlocks.kindOf(a.palette().get(i));
		}
		return k;
	}

	private static int[] columnsOf(List<TsPlan.Chunk> cs) {
		int[] xz = new int[cs.size() * 512];
		int o = 0;
		for (TsPlan.Chunk c : cs) {
			for (int i = 0; i < 256; i++) {
				xz[o++] = c.cx() * 16 + i % 16;
				xz[o++] = c.cz() * 16 + i / 16;
			}
		}
		return xz;
	}

	/**
	 * One stage of the land's work: the reads asked a few at a time in the order the front reaches the chunks, their answers taken
	 * in as they come and worked chunk by chunk, the chunks the world had not loaded asked again.
	 */
	static void work(Plan q, TsLand w, double now) {
		TsUtil.Meter.reset();
		boolean more;
		{
			// the reads: up to three out at a time
			while (w.asked < w.tags.length && w.asked < w.taken + 3) {
				int part = w.asked;
				int c0 = part * TS_PART, c1 = Math.min((part + 1) * TS_PART, w.chunks.size());
				int[] xz = columnsOf(w.chunks.subList(c0, c1));
				TsUtil.Meter.spend(40L * (xz.length / 2));
				q.act((float) now, new Plan.Read(w.tags[part], xz, TS_BELOW, TS_ABOVE));
				w.asked++;
			}
			// their answers, as they come: chunk by chunk until the stage has done its share
			while (TsUtil.Meter.spent() < TS_STAGE) {
				if (w.cur == null) {
					w.cur = w.nextAnswer();
				}
				Cur cur = w.cur;
				w.cur = null;
				if (cur == null) {
					break;
				}
				while (cur.k < cur.chunks.size() && TsUtil.Meter.spent() < TS_STAGE) {
					int k = cur.k;
					cur.k++;
					if (!w.tsChunk(cur, k, now, q)) {
						w.retry.add(cur.chunks.get(k));
					}
				}
				if (cur.k < cur.chunks.size()) {
					w.cur = cur;
				}
			}
			// the map told to the pass about once a second
			if (w.mapDirty && now >= w.mapTold + 1.0) {
				w.mapTold = now;
				w.mapDirty = false;
				int[] words = new int[w.mapT.length];
				for (int i = 0; i < words.length; i++) {
					int t = w.mapT[i], b = w.mapB[i], h = w.mapH[i], n = w.mapN[i];
					int g = n > 0 ? (int) Math.max(1, Math.min(h / n + 2048, 0xFFFF)) : 0;
					words[i] = Math.min(t * 255 / 160, 255) | Math.min(b * 255 / 90, 255) << 8 | g << 16;
				}
				TsUtil.Meter.spend(30L * words.length);
				q.act((float) now, new Plan.Words(TsTable.TSM, words));
			}
			// the chunks not loaded yet (a target far off, its chunks only forceloaded as it fired): asked again, a few dozen at a
			// time, until they are or until TS_LAND_BY
			if (w.retryTag < 0 && !w.retry.isEmpty() && now >= w.nextRetry) {
				if (now > TS_LAND_BY) {
					dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "tsunami: {} chunks of the land never loaded; left alone there", w.retry.size());
					w.retry.clear();
				} else {
					int take = Math.min(w.retry.size(), 60);
					List<TsPlan.Chunk> cs = new ArrayList<>(w.retry.subList(0, take));
					w.retry.subList(0, take).clear();
					int tag = Columns.newTag();
					q.act((float) now, new Plan.Read(tag, columnsOf(cs), TS_BELOW, TS_ABOVE));
					w.retryTag = tag;
					w.retryChunks = cs;
					w.nextRetry = now + 0.4;
				}
			}
			// the water it leaves, once all the land is known
			boolean read = w.taken == w.tags.length && w.cur == null && w.retry.isEmpty() && w.retryTag < 0;
			if ((read || now > TS_LAND_BY) && !(w.tiles != null && w.tiles.isEmpty()) && TsUtil.Meter.spent() < TS_STAGE) {
				w.tsPonds(now, q);
			}
			if (read && w.tiles != null && (w.tiles.isEmpty() || w.ponded >= TS_PONDS)) {
				w.done = true;
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "tsunami: {} chunks changed, {} columns swept, {} columns of water left, {} boats", w.changed, w.swept, w.ponded, w.boats);
			}
			more = !w.done && now < TS_LAND_BY + 6.0;
		}
		if (more) {
			double next = now + 0.05;
			q.later((float) next, qq -> work(qq, w, next));
		}
	}
}
