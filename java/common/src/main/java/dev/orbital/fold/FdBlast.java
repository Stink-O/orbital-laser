package dev.orbital.fold;

import static dev.orbital.fold.FdShape.AIR;
import static dev.orbital.fold.FdShape.BURNT;
import static dev.orbital.fold.FdShape.CRACK;
import static dev.orbital.fold.FdShape.CRYING;
import static dev.orbital.fold.FdShape.FD_BLOWN;
import static dev.orbital.fold.FdShape.FD_FLAT;
import static dev.orbital.fold.FdShape.FD_R;
import static dev.orbital.fold.FdShape.FD_RIM;
import static dev.orbital.fold.FdShape.FD_RUBBLE;
import static dev.orbital.fold.FdShape.FD_SHAFT;
import static dev.orbital.fold.FdShape.FLAT;
import static dev.orbital.fold.FdShape.FLOOR;
import static dev.orbital.fold.FdShape.KEEP;
import static dev.orbital.fold.FdShape.MAGMA;
import static dev.orbital.fold.FdShape.NETHERRACK;
import static dev.orbital.fold.FdShape.OBSIDIAN;
import static dev.orbital.fold.FdShape.PAL;
import static dev.orbital.fold.FdShape.RIM;
import static dev.orbital.fold.FdShape.SHAFT;
import static dev.orbital.fold.FdShape.TAU;
import static dev.orbital.fold.FdShape.UNSET;
import static dev.orbital.fold.FdShape.cell;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.key;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.fold.FdGeo.Wedge;
import dev.orbital.land.Due;
import dev.orbital.land.Hanging;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The stages that work out the scar's edits (fold_land.rs, the middle): a column's blocks (`col`), a part of a ring (`part`: its edits,
 * what they leave hanging tidied, the trees standing in it felled), the rubble, the heaps, the falling blocks thrown and the blocks
 * that peel off along the creases, the fires.
 */
final class FdBlast {
	private FdBlast() {}

	private static final int READ = FdLand.READ, GW = FdLand.GW;
	static final int FD_RUBBLE_N = 8000;
	static final int FD_RUBBLE_JOBS = 14;
	static final int FD_HEAPS = 260;
	static final int FD_HEAP_JOBS = 16;
	static final int[] FD_THROWN = {120, 180, 240, 160};
	/** The blocks that peel off the land along the creases and fall upward into the fold, a batch as each stage of it opens. */
	static final int[] FD_PEEL = {100, 140, 160, 120};
	static final int FD_EMBERS = 3200;
	static final int FD_EMBER_JOBS = 12;
	static final double FD_ISLE = FdShape.FD_ISLE;
	/** When each batch of `peel` starts. */
	static final float[] PEEL_AT = {FdGeo.FD_TEAR + 0.4f, FdGeo.FD_FOLD, FdGeo.FD_FOLD + 4.0f, FdGeo.FD_FOLD + 8.0f};

	// ---- the cuts, worked out once and kept ----
	/** Every column's cut, worked out once and kept (each column's neighbours ask for it, and the rubble and fires after). */
	static final class Cuts {
		final byte[] zone = new byte[GW * GW];
		final short[] top = new short[GW * GW];
		final byte[] a = new byte[GW * GW], b = new byte[GW * GW];

		FdShape.Cut get(int i) {
			return new FdShape.Cut(zone[i], top[i], a[i], b[i]);
		}
	}

	static int idx(int bx, int bz, int x, int z) {
		int i = x - bx + READ, k = z - bz + READ;
		return i >= 0 && i < GW && k >= 0 && k < GW ? k * GW + i : -1;
	}

	static Land.Column at(FdLand land, int bx, int bz, int x, int z) {
		int i = idx(bx, bz, x, z);
		return i < 0 ? null : land.cols[i];
	}

	/** Column (x, z)'s cut, worked out once and kept (null: the column is not known). */
	static FdShape.Cut cutOf(Cuts cuts, FdLand land, FdShape s, int bx, int bz, int x, int z) {
		int i = idx(bx, bz, x, z);
		if (i < 0) {
			return null;
		}
		if (cuts.zone[i] != UNSET) {
			return cuts.get(i);
		}
		Land.Column c = land.cols[i];
		if (c == null) {
			return null;
		}
		FdShape.Cut v = s.cut(c, x, z);
		cuts.zone[i] = v.zone();
		cuts.top[i] = v.top();
		cuts.a[i] = v.a();
		cuts.b[i] = v.b();
		return v;
	}

	/** The lowest of a column's four neighbours' new tops, where they are lower than `top`: how far down its wall is bared. */
	static int bared(Cuts cuts, FdLand land, FdShape s, int bx, int bz, int x, int z, int top) {
		int lo = top;
		int[][] ds = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : ds) {
			FdShape.Cut n = cutOf(cuts, land, s, bx, bz, x + d[0], z + d[1]);
			if (n != null) {
				lo = Math.min(lo, (int) n.top());
			}
		}
		return lo;
	}

	/** A wall bared by what was cut: y0..=y1 of column (x, z) laid in dark rock, in bands (so few runs), the odd seam glowing. */
	static void wall(Blocks b, int x, int z, int y0, int y1, int seed) {
		int y = y0;
		while (y <= y1) {
			// (bands 2 to 5 high, in step along the wall, near enough)
			int band = Math.floorDiv(y + (int) (cell(x >> 3, z >> 3, seed, 0x41) * 4.0), 4);
			double f = mh(band ^ (x >> 3) * 9_973 ^ (z >> 3) * 7_919, seed, 0x42);
			int m;
			if (f < 0.05) {
				m = MAGMA;
			} else if (f < 0.08) {
				m = OBSIDIAN;
			} else if (f < 0.1) {
				m = CRYING;
			} else {
				m = BURNT + (int) ((f - 0.1) / 0.9 * 7.0);
			}
			int e = Math.min(y + 3, y1);
			b.run(x, z, y, e, PAL[m]);
			y = e + 1;
		}
	}

	/**
	 * One column's edits: into `air` what is cleared, into `b` what is laid. `grid[gi]`: whether nothing is left standing on it
	 * (gi < 0: nowhere to note it).
	 */
	static void col(Blocks b, Blocks air, FdLand land, Cuts cuts, FdShape s, int bx, int bz, int x, int z, boolean[] grid, int gi) {
		Land.Column c = at(land, bx, bz, x, z);
		if (c == null) {
			return;
		}
		FdShape.Cut cut = cutOf(cuts, land, s, bx, bz, x, z);
		if (cut == null) {
			return;
		}
		int top = cut.top();
		byte zone = cut.zone();
		if (gi >= 0) {
			grid[gi] = zone != KEEP && !(c.fluid && (zone == FLAT || zone == RIM));
		}
		if (zone == SHAFT || zone == FLOOR || zone == CRACK) {
			// everything over it gone (water like any other block: what is left of it flows in), its face laid, the walls it bares to its neighbours lined; a hollow under it filled
			int high = Math.max(c.top, c.g);
			if (high > top) {
				air.run(x, z, top + 1, high, AIR);
			}
			int lo = Math.min(bared(cuts, land, s, bx, bz, x, z, top), Math.min(c.g, top + 1) - 1);
			if (zone == SHAFT) {
				b.run(x, z, top, top, "minecraft:blackstone");
				return;
			}
			if (lo <= top - 3) {
				wall(b, x, z, lo, top - 3, s.seed);
			}
			if (lo <= top - 1) {
				b.run(x, z, Math.max(top - 2, lo), top - 1, PAL[cut.b()]);
			}
			b.run(x, z, top, top, PAL[cut.a()]);
		} else if (zone == RIM && !c.fluid) {
			// the heap, what stood there swept off, the wall of the crater under it lined
			int lo = bared(cuts, land, s, bx, bz, x, z, c.g);
			if (lo < c.g) {
				wall(b, x, z, lo, c.g - 1, s.seed);
			}
			double hk = (double) Math.max(top - c.g, 1);
			for (int y = c.g + (top == c.g ? 1 : 0); y <= top; y++) {
				b.run(x, z, y, y, FdShape.ejecta(x, y, z, (double) (y - c.g) / hk, s.seed));
			}
			if (top == c.g) {
				b.run(x, z, c.g, c.g, FdShape.ejecta(x, c.g, z, 0.3, s.seed));
			}
			if (c.top > top) {
				air.run(x, z, top + 1, c.top, AIR);
			}
		} else if ((zone == FLAT || zone == KEEP) && !c.fluid) {
			double dx = (double) x + 0.5 - s.cx, dz = (double) z + 0.5 - s.cz;
			double r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
			int lo = bared(cuts, land, s, bx, bz, x, z, c.g);
			if (lo < c.g) {
				wall(b, x, z, lo, c.g - 1, s.seed);
			}
			if (zone == FLAT) {
				// flattened: everything standing on the land swept off (a felled tree's stump left), the land blackened
				int stump = c.trunk > 0 ? 1 + (int) (mh(x * 31 + z * 17, s.seed, 0x81) * 2.0) : 0;
				if (c.top > c.g + stump) {
					air.run(x, z, c.g + 1 + stump, c.top, AIR);
				}
				String m = s.charred(x, z, r, a);
				if (m != null) {
					b.run(x, z, c.g, c.g, m);
				}
			} else {
				if (c.ground != 0) {
					String m = s.charred(x, z, r, a);
					if (m != null) {
						b.run(x, z, c.g, c.g, m);
					}
				}
				// in the band past it: the crowns stripped, in patches, wholly near it and their tops further out
				double p;
				if (c.leaves != Land.NO_LEAVES && (p = s.band(r, a)) >= 0.0
						&& vnoise((double) x, (double) z, 5.0, s.seed ^ 0x93) < 0.25 + 0.75 * p) {
					int keep = (int) Math.floor((double) (c.top - c.g) * (1.0 - Math.min(0.35 + 0.8 * p, 1.0)));
					b.put(x, z, c.g + 1 + keep, c.top, AIR, Land.LEAF_NAMES[c.leaves], false);
				}
			}
		}
	}

	/**
	 * One part of a ring: its edits, what they leave hanging tidied, the trees standing in it felled. Returns (how much more than its
	 * estimate it cost (1 for land of the usual height), how many runs it made).
	 */
	static double[] part(Plan q, FdLand land, FdShape s, Set<Long> used, Cuts cuts, byte[] made, Due late, FdWave wave, Sector sec) {
		int bx = q.bx, bz = q.bz;
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int x0 = cs.x0(), z0 = cs.z0(), x1 = cs.x1(), z1 = cs.z1();
		int[] xz = cs.xz();
		int n = cs.count();
		// (what is laid keeps clear of the player; what is cleared does not, or they would be left on a pillar)
		Blocks b = new Blocks(), air = new Blocks();
		b.clearOfPlayer = true;
		int gw = x1 - x0 + 1;
		boolean[] grid = new boolean[gw * (z1 - z0 + 1)];
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int gi = (z - z0) * gw + (x - x0);
			col(b, air, land, cuts, s, bx, bz, x, z, grid, gi >= 0 && gi < grid.length ? gi : -1);
		}
		int runs = b.runs.size() + air.runs.size();
		dev.orbital.Blocks.When when = (x, z) -> FdWave.tick(s, wave, x, z);
		for (Blocks.Timed e : air.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		for (Blocks.Timed e : b.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		// (what is left hanging round what changed: leaves of a tree whose trunk went, plants whose ground went; none well within the
		// flattened land, where every column is cleared through, but by water or a column not read)
		boolean inner = sec.r1() + (double) Tidy.BORDER + 1.0 < 0.86 * FD_FLAT;
		boolean past = sec.r0() > FD_BLOWN + (double) Tidy.BORDER + 1.0;
		boolean need = !past && (!inner || Hanging.anyUncleared(grid, gw, x0, z0, s.cx, s.cz, sec)
				|| Hanging.anyOpen(land, bx, bz, x0, z0, x1, z1, Tidy.BORDER));
		Hanging.note(made, land, bx, bz, xz, grid, gw, x0, z0);
		Blocks tb;
		if (!need) {
			tb = new Blocks();
		} else {
			tb = Tidy.tidy(x0, z0, x1, z1, 40, -1, (x, z) -> {
				int ix = idx(bx, bz, x, z);
				if (ix < 0) {
					return Tidy.Col.KEPT;
				}
				if (made[ix] == 0) {
					double dx = (double) x + 0.5 - s.cx, dz = (double) z + 0.5 - s.cz;
					Land.Column c = land.cols[ix];
					boolean cleared;
					if (c != null && c.fluid) {
						cleared = false;
					} else if (c != null && dx * dx + dz * dz < (0.86 * FD_FLAT) * (0.86 * FD_FLAT)) {
						cleared = true;
					} else if (c != null && dx * dx + dz * dz > (1.14 * FD_FLAT) * (1.14 * FD_FLAT) && c.trunk < 3) {
						cleared = false;
					} else if (c != null) {
						double r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
						cleared = r < s.flat(a) || s.knocked(c, x, z, r, a);
					} else {
						cleared = false;
					}
					// (3, 4: what the wave will make of it, not reached yet)
					made[ix] = (byte) (cleared ? 3 : 4);
				}
				return made[ix] == 1 || made[ix] == 3 ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			});
		}
		// (what hangs over a column left as it was reaches no higher than what the read saw on it)
		Hanging.cutToRead(tb, land, bx, bz, made);
		for (Blocks.Timed e : tb.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		fell(late, land, s, used, wave, bx, bz, xz);
		long tall = 0;
		int cnt = 0;
		for (int i = 0; i < n; i++) {
			Land.Column c = at(land, bx, bz, xz[2 * i], xz[2 * i + 1]);
			if (c != null && !c.fluid) {
				tall += Math.max(c.top - c.g, 0);
			}
			cnt++;
		}
		return new double[] {1.0 + (double) tall / (double) Math.max(cnt, 1) / 35.0, runs};
	}

	/** A column a log may lie on: past the rim's reach, dry, its ground near the last one's (Integer.MIN_VALUE: none). */
	private static int lie(FdLand land, FdShape s, int bx, int bz, double rim, int x, int z, int gy) {
		Land.Column c = at(land, bx, bz, x, z);
		if (c == null) {
			return Integer.MIN_VALUE;
		}
		double dx = (double) x + 0.5 - s.cx, dz = (double) z + 0.5 - s.cz;
		double r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
		if (c.fluid || r < rim || Math.abs(c.g - gy) > 1 || s.fissure(r, a, s.wedge(a)) != null) {
			return Integer.MIN_VALUE;
		}
		// (past the flattened land: only on open ground)
		if (r > s.flat(a) - 1.0 && (s.band(r, a) < 0.0 || c.trunk > 0 || c.top > c.g + 1)) {
			return Integer.MIN_VALUE;
		}
		return c.g;
	}

	/** The trees standing on `cells` felled, lying on the land pointing away (crowns crushed round their ends, stripped off nearer in), each log and leaf in `due` on its own chunk's tick. */
	static void fell(Due due, FdLand land, FdShape s, Set<Long> used, FdWave wave, int bx, int bz, int[] cells) {
		double rim = FD_R * FD_RIM * 1.1;
		for (int ci = 0; ci < cells.length / 2; ci++) {
			int x = cells[2 * ci], z = cells[2 * ci + 1];
			Land.Column c = at(land, bx, bz, x, z);
			if (c == null || c.trunk < 3 || c.fluid) {
				continue;
			}
			double ox = (double) x + 0.5 - s.cx, oz = (double) z + 0.5 - s.cz;
			double r = Math.hypot(ox, oz), a = Math.atan2(oz, ox);
			if (r < rim || (r > s.flat(a) - 1.0 && !s.knocked(c, x, z, r, a))) {
				continue;
			}
			double dx = Math.cos(a), dz = Math.sin(a);
			int sx, sz;
			String log;
			if (Math.abs(dx) > Math.abs(dz)) {
				sx = RustMath.sign(dx);
				sz = 0;
				log = Land.LOG_X[c.wood];
			} else {
				sx = 0;
				sz = RustMath.sign(dz);
				log = Land.LOG_Z[c.wood];
			}
			int want = Math.min(Math.max(c.trunk - 1, 2), 4 + (int) (cell(x, z, s.seed, 1) * 4.0));
			boolean any = false;
			int lastX = 0, lastZ = 0;
			int gy = c.g;
			// (lx, lz, y, block of each log or leaf laid)
			List<Object[]> put = new ArrayList<>();
			for (int n = 1; n <= want; n++) {
				int lx = x + sx * n, lz = z + sz * n;
				if (used.contains(key(lx, lz))) {
					break;
				}
				int g2 = lie(land, s, bx, bz, rim, lx, lz, gy);
				if (g2 == Integer.MIN_VALUE) {
					break;
				}
				put.add(new Object[] {lx, lz, g2 + 1, log});
				used.add(key(lx, lz));
				gy = g2;
				any = true;
				lastX = lx;
				lastZ = lz;
			}
			// (the crown crushed round its end, out where the blast has not stripped it)
			if (any && r > FD_FLAT * 0.9 && c.leaves != Land.NO_LEAVES) {
				String leaves = Land.LEAVES[c.leaves];
				int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}, {sx - sz, sz - sx}};
				for (int[] o : offs) {
					int fx = lastX + o[0], fz = lastZ + o[1];
					if (used.contains(key(fx, fz))) {
						continue;
					}
					int g2 = lie(land, s, bx, bz, rim, fx, fz, gy);
					if (g2 != Integer.MIN_VALUE) {
						put.add(new Object[] {fx, fz, g2 + 1, leaves});
						used.add(key(fx, fz));
					}
				}
			}
			if (put.isEmpty()) {
				continue;
			}
			for (Object[] p : put) {
				int px = (int) p[0], pz = (int) p[1], y = (int) p[2];
				due.get(FdWave.tick(s, wave, px, pz)).run(px, pz, y, y, (String) p[3]);
			}
		}
	}

	private static final String[] ROCKS = {"minecraft:blackstone", "minecraft:basalt", "minecraft:cobbled_deepslate", "minecraft:tuff",
		"minecraft:coarse_dirt", "minecraft:cobblestone", "minecraft:stone", "minecraft:coal_block", "minecraft:deepslate"};

	/** What rubble is made of: the burnt ground, shards of the pattern, the land's soil. */
	static String rubbleBlock(Rng rng, int seed, double r) {
		double k = rng.next();
		if (k < 0.2) {
			// (a shard of the pattern; more of them nearer in)
			int base = rng.next() < 0.7 ? 12 : 0;
			return PAL[base + (int) ((seed & 0xFFFFFFFFL) + (long) (r / 30.0) + (long) rng.integer(0, 5)) % 12];
		}
		return rng.pick(ROCKS);
	}

	/** The rubble: chunks of the ground and the pattern, strewn on the crater's floor and out past the rim along the rays, on their chunks' ticks. */
	static void rubble(Due due, int bx, int bz, FdLand land, FdShape s, FdWave wave, Cuts cuts, Set<Long> used, int part) {
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7e57L ^ ((long) part << 24));
		int n = FD_RUBBLE_N / FD_RUBBLE_JOBS;
		for (int it = 0; it < n; it++) {
			double r = FD_SHAFT * 1.5 + (FD_RUBBLE - FD_SHAFT * 1.5) * Math.pow(rng.next(), 1.25);
			double a = rng.uniform(0.0, TAU);
			// (past the rim only along the rays, the longest out to FD_RUBBLE)
			if (r > FD_R * FD_RIM) {
				double ray = s.ray(a);
				if (r > FD_R * FD_RIM + 30.0 + (FD_RUBBLE - FD_R * FD_RIM - 30.0) * ray || rng.next() > 0.12 + 0.88 * ray) {
					continue;
				}
			}
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			Land.Column c = at(land, bx, bz, x, z);
			if (c == null) {
				continue;
			}
			FdShape.Cut cut = cutOf(cuts, land, s, bx, bz, x, z);
			if (cut == null) {
				continue;
			}
			if (used.contains(key(x, z)) || (c.fluid && !(cut.zone() == FLOOR || cut.zone() == CRACK)) || cut.zone() == SHAFT) {
				continue;
			}
			if (cut.zone() == KEEP && (c.top > c.g + 1 || c.trunk > 0)) {
				continue;
			}
			int y = cut.top() + 1;
			String m = rubbleBlock(rng, s.seed, r);
			float t = FdWave.tick(s, wave, x, z);
			due.get(t).run(x, z, y, y, m);
			used.add(key(x, z));
			// (now and then a bigger chunk: two or three side by side, and a second block on it)
			if (rng.next() < 0.3) {
				int x2 = x + rng.integer(-1, 1), z2 = z + rng.integer(-1, 1);
				if (!used.contains(key(x2, z2))) {
					FdShape.Cut c2 = cutOf(cuts, land, s, bx, bz, x2, z2);
					if (c2 != null && c2.top() + 1 == y) {
						due.get(FdWave.tick(s, wave, x2, z2)).run(x2, z2, y, y, m);
						used.add(key(x2, z2));
					}
				}
				if (rng.next() < 0.5) {
					due.get(t).run(x, z, y + 1, y + 1, m);
				}
			}
		}
	}

	/** Heaps of rubble on the crater's floor, some of them (a job's share of FD_HEAPS). */
	static void heaps(Due due, int bx, int bz, FdLand land, FdShape s, FdWave wave, Cuts cuts, int part) {
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x4ea9L ^ ((long) part << 24));
		for (int it = 0; it < FD_HEAPS / FD_HEAP_JOBS; it++) {
			double r = FD_SHAFT * 2.0 + (FD_R * 0.98 - FD_SHAFT * 2.0) * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			int rad = rng.integer(3, 8);
			double tall = 0.6 + 0.5 * rng.next();
			String m = rubbleBlock(rng, s.seed, r);
			String m2 = rubbleBlock(rng, s.seed, r);
			for (int dz = -rad; dz <= rad; dz++) {
				for (int dx = -rad; dx <= rad; dx++) {
					double d = Math.sqrt((double) (dx * dx + dz * dz)) + 1.4 * vnoise((double) (x + dx), (double) (z + dz), 3.0, s.seed ^ 0x65);
					if (d >= (double) rad) {
						continue;
					}
					FdShape.Cut c = cutOf(cuts, land, s, bx, bz, x + dx, z + dz);
					if (c == null || !(c.zone() == FLOOR || c.zone() == CRACK)) {
						continue;
					}
					int h = (int) Math.ceil(tall * ((double) rad - d));
					int y = c.top();
					Blocks b = due.get(FdWave.tick(s, wave, x + dx, z + dz));
					b.run(x + dx, z + dz, y + 1, y + h, Math.floorMod(dx + 2 * dz + h, 3) == 0 ? m2 : m);
				}
			}
		}
	}

	/**
	 * Real blocks thrown by the slam (band `k` of the four, from the middle, the shock reaching each a little after the one inside it): out of
	 * its plates, outward and up, at all speeds, some landing as blocks, the rest breaking up where they land (CancelDrop).
	 */
	static void thrown(Plan q, FdLand land, FdShape s, Cuts cuts, int k) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7410L ^ ((long) k << 20));
		int wood = land.woods[land.commonWood()] > 0 ? land.commonWood() : -1;
		double[][] bands = {{FD_SHAFT * 1.6, FdGeo.FD_RINGS[0]}, {FdGeo.FD_RINGS[0], FdGeo.FD_RINGS[1]}, {FdGeo.FD_RINGS[1], FD_R * 0.95},
				{FD_R * 0.95, FD_R * FD_RIM}};
		double r0 = bands[k][0], r1 = bands[k][1];
		// (each ring's as it lands, the middle's with the eruption)
		float t0 = new float[] {FdGeo.FD_ERUPT, FdGeo.FD_SLAM[3], FdGeo.FD_SLAM[1], FdGeo.FD_SLAM[0]}[k] + 0.08f;
		int want = FD_THROWN[k];
		int n = 0;
		for (int it = 0; it < want * 2; it++) {
			if (n >= want) {
				break;
			}
			double r = r0 + (r1 - r0) * rng.next();
			double a = rng.uniform(0.0, TAU);
			double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
			int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
			Land.Column c = at(land, bx, bz, ix, iz);
			if (c == null) {
				continue;
			}
			FdShape.Cut cut = cutOf(cuts, land, s, bx, bz, ix, iz);
			if (cut == null) {
				continue;
			}
			if (c.fluid || cut.zone() == SHAFT) {
				continue;
			}
			double d = rng.next();
			String blk;
			if (d < 0.08 && wood >= 0) {
				blk = Land.LOG_Y[wood];
			} else if (cut.zone() == FLOOR && d < 0.7) {
				blk = PAL[cut.a()];
			} else {
				blk = rubbleBlock(rng, s.seed, r);
			}
			// (a lob that lands by the rim to a hard throw that comes down a hundred blocks off; blocks a tick)
			double h = 0.35 + 1.5 * Math.pow(rng.next(), 1.3);
			double vy = 1.4 + 2.3 * rng.next();
			double vx = Math.cos(a) * h, vz = Math.sin(a) * h;
			double y = (double) cut.top() + 1.6 + 2.0 * rng.next();
			float t = t0 + 0.05f + 0.75f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
			n++;
		}
	}

	/** The land's own blocks peeling off along the creases and falling upward: each from a crease of the pattern, of what the land is there, drifting up towards the fold. */
	static void peel(Plan q, FdLand land, FdShape s, int k) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x9ee1L ^ ((long) k << 20));
		int want = FD_PEEL[k];
		double reach = new double[] {FdGeo.FD_RINGS[1], FdGeo.FD_RINGS[2], FdGeo.FD_RINGS[3], FdGeo.FD_RINGS[3]}[k];
		int n = 0;
		for (int it = 0; it < want * 2; it++) {
			if (n >= want) {
				break;
			}
			// (on a radial crease, or a ring's edge)
			boolean onRing = rng.next() < 0.4;
			double r, a;
			if (onRing) {
				int i = (int) (rng.next() * (double) Math.min(k + 2, 4));
				a = rng.uniform(0.0, TAU);
				r = 1.0 / s.wedge(a).ix(i);
			} else {
				r = (0.15 + 0.85 * rng.next()) * reach;
				a = Wedge.bearing((int) (rng.next() * (double) FdGeo.FD_N) % FdGeo.FD_N, s.turn) + rng.uniform(-0.006, 0.006);
			}
			double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
			Land.Column c = at(land, bx, bz, (int) Math.floor(x), (int) Math.floor(z));
			if (c == null || c.fluid) {
				continue;
			}
			double d = rng.next();
			String blk;
			if (c.trunk > 0 && d < 0.5) {
				blk = Land.LOG_Y[c.wood];
			} else if (c.leaves != Land.NO_LEAVES && d < 0.8) {
				blk = Land.LEAVES[c.leaves];
			} else if (c.ground == 1 && d < 0.92) {
				blk = "minecraft:grass_block";
			} else if (c.ground == 1 || c.ground == 2) {
				blk = "minecraft:dirt";
			} else {
				blk = "minecraft:stone";
			}
			double vy = 0.12 + 0.3 * rng.next(), h = 0.04 + 0.1 * rng.next();
			double vx = -Math.cos(a) * h, vz = -Math.sin(a) * h;
			double y = (double) c.top + 1.2;
			float t = PEEL_AT[k] + 3.5f * (float) rng.next();
			// (a falling block gives up at 600 ticks, and `kill` doesn't reach them: each is old enough to go at the crush's end)
			int age = 600 - (int) ((FdGeo.FD_BEAT - t) * 20.0f);
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:" + age + ",DropItem:0b,CancelDrop:1b,NoGravity:1b,Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
			n++;
		}
	}

	/** Fires left burning in clumps over the wound: on the burnt plates and the blackened land round it, a block of netherrack under each so it keeps burning, on their chunks' ticks. */
	static void embers(Due due, int bx, int bz, FdLand land, FdShape s, FdWave wave, Cuts cuts, Set<Long> used, int part) {
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0xe3b3L ^ ((long) part << 24));
		int n = FD_EMBERS / FD_EMBER_JOBS;
		for (int it = 0; it < n; it++) {
			double r = FD_SHAFT * 2.0 + (FD_FLAT * 0.98 - FD_SHAFT * 2.0) * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			// (in clumps)
			if (vnoise((double) x, (double) z, 22.0, s.seed ^ 0xe1) < 0.56 || used.contains(key(x, z))) {
				continue;
			}
			Land.Column c = at(land, bx, bz, x, z);
			if (c == null) {
				continue;
			}
			FdShape.Cut cut = cutOf(cuts, land, s, bx, bz, x, z);
			if (cut == null) {
				continue;
			}
			if (c.fluid || !(cut.zone() == CRACK || cut.zone() == FLAT || cut.zone() == RIM) || cut.a() == MAGMA) {
				continue;
			}
			int y = cut.top();
			Blocks b = due.get(FdWave.tick(s, wave, x, z));
			b.run(x, z, y, y, PAL[NETHERRACK]);
			b.put(x, z, y + 1, y + 1, "minecraft:fire", AIR, false);
			used.add(key(x, z));
		}
	}
}
