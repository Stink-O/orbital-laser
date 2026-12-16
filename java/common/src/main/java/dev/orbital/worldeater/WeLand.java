package dev.orbital.worldeater;

import static dev.orbital.worldeater.WeLandBase.LEAVES;
import static dev.orbital.worldeater.WeLandBase.LOG_X;
import static dev.orbital.worldeater.WeLandBase.LOG_Y;
import static dev.orbital.worldeater.WeLandBase.LOG_Z;
import static dev.orbital.worldeater.WeLandBase.PL_ABOVE;
import static dev.orbital.worldeater.WeLandBase.PL_BELOW;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.worldeater.WeLandBase.hyp;
import static dev.orbital.worldeater.WeLandBase.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import dev.orbital.Tidy;
import dev.orbital.worldeater.WeLandBase.Column;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The World Eater's land (we_land.rs): what it does to the world, as real blocks, from the path. Sites (the land read round
 * each knot and along each tunnelled stretch), holes (dig, funnel, heap, felled, thrown, sculk, tidy_rows), trenches and the
 * wormsign's buck (crest, scar, trees). Every edit goes in through `Plan.blocks`, split by the tick it is due.
 */
public final class WeLand {
	private WeLand() {}

	static final double TAU = 2.0 * Math.PI;
	/** A column `heap` looks at with `Hole.at` (counted: see the Rust). */
	private static final long AT_COST = 1_100;
	public static final double SITE_R = 124.0;
	private static final int PER_READ = 3300;
	public static final double TR_W = 25.0;
	public static final double TR_D = 25.0;

	static final int DUG = 1, HEAPED = 2, FELLED = 4, FELL_NOW = 8, LAID = 16, CLEARED = 32, TRENCH = 64;

	/** A test of a column (the Rust's `Fn(i32, i32) -> bool`). */
	public interface XZTest {
		boolean test(int x, int z);
	}

	/** What has happened to a column of a site. */
	public static final class Cell {
		public Column c = new Column();
		public int g, top, flag;

		Cell copy() {
			Cell o = new Cell();
			o.c = c;
			o.g = g;
			o.top = top;
			o.flag = flag;
			return o;
		}
	}

	/** A stretch of land as read, and what the worm has made of it (`Site::default()` is `new Site()`). */
	public static final class Site {
		int x0, z0, w, h;
		int[] grid = new int[0];
		/** Its columns (x, z), row by row. */
		public List<int[]> cols = new ArrayList<>();
		public Cell[] cells = new Cell[0];
		List<int[]> missing = new ArrayList<>();

		public Site() {}

		public Site(List<int[]> cols) {
			if (cols.isEmpty()) {
				return;
			}
			int mx0 = Integer.MAX_VALUE, mz0 = Integer.MAX_VALUE, mx1 = Integer.MIN_VALUE, mz1 = Integer.MIN_VALUE;
			for (int[] c : cols) {
				mx0 = Math.min(mx0, c[0]);
				mz0 = Math.min(mz0, c[1]);
				mx1 = Math.max(mx1, c[0]);
				mz1 = Math.max(mz1, c[1]);
			}
			int ww = mx1 - mx0 + 1, hh = mz1 - mz0 + 1;
			WeUtil.Meter.spend(60L * cols.size() + 4L * ww * hh);
			int[] g = new int[ww * hh];
			Arrays.fill(g, -1);
			for (int i = 0; i < cols.size(); i++) {
				g[(cols.get(i)[1] - mz0) * ww + (cols.get(i)[0] - mx0)] = i;
			}
			Cell[] cs = new Cell[cols.size()];
			for (int i = 0; i < cs.length; i++) {
				cs[i] = new Cell();
			}
			this.x0 = mx0;
			this.z0 = mz0;
			this.w = ww;
			this.h = hh;
			this.grid = g;
			this.cols = cols;
			this.cells = cs;
		}

		/** The Rust's `*site.borrow_mut() = Site::new(..)`. */
		public void assign(Site o) {
			x0 = o.x0;
			z0 = o.z0;
			w = o.w;
			h = o.h;
			grid = o.grid;
			cols = o.cols;
			cells = o.cells;
			missing = o.missing;
		}

		/** The column's index into `cells`, or -1. */
		public int idx(int x, int z) {
			int i = x - x0, k = z - z0;
			if (i < 0 || k < 0 || i >= w || k >= h) {
				return -1;
			}
			return grid[k * w + i];
		}

		/** The column's cell index, if it was read, else -1. */
		public int known(int x, int z) {
			int i = idx(x, z);
			return i >= 0 && cells[i].c.known ? i : -1;
		}

		boolean wetNear(int x, int z) {
			int[][] d = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (int[] o : d) {
				int i = known(x + o[0], z + o[1]);
				if (i >= 0 && cells[i].c.fluid) {
					return true;
				}
			}
			return false;
		}

		/** Nothing over its ground and nothing laid on it. */
		boolean open(int i) {
			Cell c = cells[i];
			return c.top == c.g && (c.flag & (LAID | DUG)) == 0 && !c.c.fluid;
		}

		/** The cells of rows z0..=z1: their index range [from, to). */
		public int[] rows(int zlo, int zhi) {
			return new int[] {partition(zlo), partition(zhi + 1)};
		}

		private int partition(int zz) {
			int lo = 0, hi = cols.size();
			while (lo < hi) {
				int m = (lo + hi) >>> 1;
				if (cols.get(m)[1] < zz) {
					lo = m + 1;
				} else {
					hi = m;
				}
			}
			return lo;
		}

		void put(int x, int z, Column c) {
			int i = idx(x, z);
			if (i >= 0) {
				Cell cell = new Cell();
				cell.c = c;
				cell.g = c.g;
				cell.top = Math.max(c.top, c.g);
				cell.flag = 0;
				cells[i] = cell;
			}
		}
	}

	/** The columns within `r` of (cx, cz), row by row. */
	public static List<int[]> disc(double cx, double cz, double r) {
		List<int[]> out = new ArrayList<>();
		int z0 = WeUtil.i32(Math.floor(cz - r)), z1 = WeUtil.i32(Math.ceil(cz + r));
		for (int z = z0; z <= z1; z++) {
			double dz = z + 0.5 - cz;
			if (Math.abs(dz) > r) {
				continue;
			}
			double half = Math.sqrt(r * r - dz * dz);
			int xa = WeUtil.i32(Math.ceil((cx - half) - 0.5)), xb = WeUtil.i32(Math.floor((cx + half) - 0.5));
			for (int x = xa; x <= xb; x++) {
				out.add(new int[] {x, z});
			}
		}
		WeUtil.Meter.spend(30L * out.size());
		return out;
	}

	public static List<int[]> corridor(double[] a, double[] b, double w, XZTest skip) {
		return corridorPart(a, b, w, skip, 0, 1);
	}

	/** The rows of part `p` of `n` of `corridor`'s. */
	public static List<int[]> corridorPart(double[] a, double[] b, double w, XZTest skip, int p, int n) {
		double dx = b[0] - a[0], dz = b[1] - a[1];
		double l2 = dx * dx + dz * dz;
		List<int[]> out = new ArrayList<>();
		int z0 = WeUtil.i32(Math.floor(Math.min(a[1], b[1]) - w)), z1 = WeUtil.i32(Math.ceil(Math.max(a[1], b[1]) + w));
		int rows = z1 - z0 + 1;
		int r0 = rows * p / n, r1 = rows * (p + 1) / n;
		for (int z = z0 + r0; z < z0 + r1; z++) {
			double pz = z + 0.5;
			double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
			for (double[] c : new double[][] {a, b}) {
				double e = pz - c[1];
				if (Math.abs(e) <= w) {
					double h = Math.sqrt(w * w - e * e);
					lo = Math.min(lo, c[0] - h);
					hi = Math.max(hi, c[0] + h);
				}
			}
			if (l2 > 1e-9) {
				double l = Math.sqrt(l2);
				double[] band = {-Double.MAX_VALUE, Double.MAX_VALUE};
				clip(band, dx, (pz - a[1]) * dz - a[0] * dx, 0.0, l2);
				clip(band, -dz, (pz - a[1]) * dx + a[0] * dz, -w * l, w * l);
				if (band[0] <= band[1]) {
					lo = Math.min(lo, band[0]);
					hi = Math.max(hi, band[1]);
				}
			}
			if (lo > hi) {
				continue;
			}
			int xa = WeUtil.i32(Math.ceil(lo - 0.5)), xb = WeUtil.i32(Math.floor(hi - 0.5));
			for (int x = xa; x <= xb; x++) {
				if (!skip.test(x, z)) {
					out.add(new int[] {x, z});
				}
			}
		}
		WeUtil.Meter.spend(300L * out.size() + 400L * (r1 - r0));
		return out;
	}

	private static void clip(double[] band, double k, double c, double loV, double hiV) {
		if (Math.abs(k) < 1e-12) {
			if (c < loV || c > hiV) {
				band[0] = 1.0;
				band[1] = 0.0;
			}
		} else {
			double p = (loV - c) / k, q = (hiV - c) / k;
			band[0] = Math.max(band[0], Math.min(p, q));
			band[1] = Math.min(band[1], Math.max(p, q));
		}
	}

	/** As `read`, the site made at `at` of the columns `cols` gives. */
	public static void readNew(Plan p, float at, Site site, float until, Supplier<List<int[]>> cols) {
		WeUtil.later(p, at, q -> {
			site.assign(new Site(cols.get()));
			read(q, at + 0.05f, site, until);
		});
	}

	/** Read `site`'s columns from `at` (a query each PER_READ), taken in a part a stage as they are answered. */
	public static void read(Plan p, float at, Site site, float until) {
		WeUtil.later(p, at, q -> {
			List<int[]> all = site.cols;
			int parts = (all.size() + PER_READ - 1) / PER_READ;
			int[] tags = new int[parts];
			for (int k = 0; k < parts; k++) {
				tags[k] = Columns.newTag();
				List<int[]> part = all.subList(k * PER_READ, Math.min(all.size(), (k + 1) * PER_READ));
				q.act(at, new Plan.Read(tags[k], flat(part), PL_BELOW, PL_ABOVE));
			}
			float t = at + 0.1f;
			WeUtil.later(q, t, q2 -> takeStep(q2, site, tags, 0, t, until, 0));
		});
	}

	static int[] flat(List<int[]> cols) {
		int[] xz = new int[cols.size() * 2];
		for (int i = 0; i < cols.size(); i++) {
			xz[2 * i] = cols.get(i)[0];
			xz[2 * i + 1] = cols.get(i)[1];
		}
		return xz;
	}

	private static void takeStep(Plan q, Site site, int[] tags, int part, float atT, float until, int retry) {
		if (part >= tags.length) {
			List<int[]> missing = site.missing;
			site.missing = new ArrayList<>();
			if (!missing.isEmpty() && retry < 1 && atT + 1.0f < until) {
				float t = atT + 0.8f;
				WeUtil.later(q, t, q2 -> {
					int n = (missing.size() + PER_READ - 1) / PER_READ;
					int[] tg = new int[n];
					for (int k = 0; k < n; k++) {
						tg[k] = Columns.newTag();
						q2.act(t, new Plan.Read(tg[k], flat(missing.subList(k * PER_READ, Math.min(missing.size(), (k + 1) * PER_READ))), PL_BELOW, PL_ABOVE));
					}
					WeUtil.later(q2, t + 0.15f, q3 -> takeStep(q3, site, tg, 0, t + 0.15f, until, retry + 1));
				});
			}
			return;
		}
		Columns.Answer a = Columns.take(tags[part]);
		if (a == null) {
			if (atT < until) {
				WeUtil.later(q, atT + 0.1f, q2 -> takeStep(q2, site, tags, part, atT + 0.1f, until, retry));
			} else {
				// (the Rust forgets the query: its answer, if one comes, is let go)
				Columns.take(tags[part]);
			}
			return;
		}
		WeUtil.Meter.spend(4_500L * a.count());
		List<Object[]> got = new ArrayList<>();
		List<int[]> miss = new ArrayList<>();
		WeLandBase.takeInEach(a, new WeLandBase.Sink() {
			public void put(int x, int z, Column c) {
				got.add(new Object[] {x, z, c});
			}

			public void missing(int x, int z) {
				miss.add(new int[] {x, z});
			}
		});
		for (Object[] g : got) {
			site.put((Integer) g[0], (Integer) g[1], (Column) g[2]);
		}
		site.missing.addAll(miss);
		WeUtil.later(q, atT + 0.05f, q2 -> takeStep(q2, site, tags, part + 1, atT + 0.05f, until, retry));
	}

	// ---- a hole ----

	/** A hole at a knot: its middle (world), its ground, its radius (wandering), its funnel's outer radius, how far its rim and felled trees reach. */
	public static final class Hole {
		public double cx, cz;
		public int g;
		public double r, rf, rim, fell;
		public int seed;
		public double[] ph;

		public Hole(double cx, double cz, int g, double r, double rf, int seed) {
			this.cx = cx;
			this.cz = cz;
			this.g = g;
			this.r = r;
			this.rf = rf;
			this.rim = 112.0;
			this.fell = 120.0;
			this.seed = seed;
			this.ph = new double[4];
			for (int k = 0; k < 4; k++) {
				ph[k] = TAU * RustMath.mh(k, seed, 0x401);
			}
		}

		public Hole copy() {
			Hole h = new Hole(cx, cz, g, r, rf, seed);
			h.rim = rim;
			h.fell = fell;
			return h;
		}

		private double wob(double a) {
			return 1.0 + 0.08 * Math.sin(3.0 * a + ph[0]) + 0.05 * Math.sin(5.0 * a + ph[1]) + 0.03 * Math.sin(11.0 * a + ph[2]);
		}

		/** Column (x, z): how far from the middle, its bearing, the hole's edge on that bearing. */
		public double[] at(int x, int z) {
			double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
			double a = Math.atan2(dz, dx);
			return new double[] {hyp(dx, dz), a, r * wob(a)};
		}

		/** The funnel's outer edge on bearing `a`. */
		double fedge(double a) {
			double e = r * wob(a);
			return rf <= r ? e : e + (rf - r) * (1.0 + 0.18 * Math.sin(4.0 * a + ph[3]));
		}

		public boolean near(int x, int z, double rr) {
			double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
			return dx * dx + dz * dz <= rr * rr;
		}

		public double reachMax() {
			return Math.max(r * 1.17 + 3.0, r * 1.17 + Math.max(rf - r, 0.0) * 1.18);
		}

		/** Whether column (x, z) is in the hole, its funnel or its dressed wall (`pad` further out). */
		public boolean holds(int x, int z, double pad) {
			double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
			double far = reachMax() + pad, sure = r * 0.83;
			double d2 = dx * dx + dz * dz;
			if (d2 > far * far) {
				return false;
			}
			if (d2 < sure * sure) {
				return true;
			}
			double[] t = at(x, z);
			return t[0] < Math.max(fedge(t[1]), t[2] + 3.0) + pad;
		}
	}

	private static String wallBlock(int x, int y, int z, int g, int floor, int seed) {
		double n = vnoise(x * 0.9 + y * 0.6, z * 0.9 - y * 0.3, 3.5, seed ^ 0x5a);
		double f = (double) (y - floor) / (double) Math.max(g - floor, 1);
		if (f > 0.75) {
			return n < 0.28 ? "minecraft:tuff" : null;
		} else if (f > 0.5) {
			if (n < 0.3) {
				return "minecraft:tuff";
			} else if (n < 0.5) {
				return "minecraft:deepslate";
			}
			return null;
		} else if (f > 0.25) {
			return n < 0.22 ? "minecraft:sculk" : n < 0.45 ? "minecraft:cobbled_deepslate" : n < 0.62 ? "minecraft:tuff" : "minecraft:deepslate";
		}
		return n < 0.35 ? "minecraft:blackstone" : n < 0.5 ? "minecraft:sculk" : n < 0.62 ? "minecraft:basalt" : "minecraft:deepslate";
	}

	private static String rubble(int x, int y, int z, double deep, int seed) {
		double n = vnoise(x * 1.3 + y * 0.7, z * 1.3, 2.5, seed ^ 0x61);
		double m = RustMath.mh(x * 92_821 ^ z * 68_917 ^ y * 1_181, seed, 0x62);
		if (m < 0.05 + 0.1 * deep) {
			return "minecraft:sculk";
		}
		if (deep > 0.5) {
			return n < 0.3 ? "minecraft:cobbled_deepslate" : n < 0.5 ? "minecraft:tuff" : n < 0.7 ? "minecraft:gravel" : "minecraft:deepslate";
		}
		return n < 0.25 ? "minecraft:coarse_dirt" : n < 0.45 ? "minecraft:gravel" : n < 0.65 ? "minecraft:cobblestone" : n < 0.8 ? "minecraft:tuff" : "minecraft:rooted_dirt";
	}

	private static void emit(Plan q, List<Blocks.Timed> list) {
		for (Blocks.Timed t : list) {
			q.act(t.t(), new Plan.Edit(t.blocks()));
		}
	}

	private static float getOr(Map<Long, Float> when, int x, int z, float dflt) {
		Float v = when.get(RustMath.key(x, z));
		return v == null ? dflt : v;
	}

	private static int cellsEnd(Site site, int i1) {
		return Math.min(i1, site.cells.length);
	}

	/**
	 * Dig the hole over cells i0..i1 of its site: open to bedrock, from the middle out from `t0` to `t1`; its wall dressed and
	 * sealed just after. `made` and `sent` (null for none) count the urgent hole edits as they are made and as they go in.
	 */
	public static void dig(Plan q, Site site, Hole h, int floor, float t0, float t1, int i0, int i1, AtomicInteger made, AtomicInteger sent) {
		Blocks hole = new Blocks();
		hole.urgent = true;
		Blocks out = new Blocks();
		Map<Long, Float> when = new HashMap<>();
		WeUtil.Meter.spend(60L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			if (!h.near(x, z, h.r * 1.17 + 3.0)) {
				continue;
			}
			Cell cell = site.cells[i].copy();
			double[] at = h.at(x, z);
			double r = at[0], e = at[2];
			if (r >= e + 3.0) {
				continue;
			}
			WeUtil.Meter.spend(800);
			int g, top;
			if (cell.c.known) {
				g = cell.g;
				top = cell.top;
			} else {
				g = h.g;
				top = h.g + 30;
			}
			if (r < e) {
				int wtop = cell.c.known && cell.c.fluid ? cell.c.wtop : g;
				WeUtil.run(hole, x, z, floor + 1, Math.max(Math.max(top, g), wtop) + 1, "minecraft:air");
				WeUtil.run(hole, x, z, floor, floor, rubble(x, floor, z, 1.0, h.seed));
				WeUtil.put(hole, x, z, floor - 1, floor - 1, "minecraft:magma_block", "minecraft:lava", false);
				WeUtil.put(hole, x, z, floor - 1, floor - 1, "minecraft:tuff", "minecraft:water", false);
				site.cells[i].g = floor;
				site.cells[i].top = floor;
				site.cells[i].flag |= DUG | CLEARED;
				double sq = Math.max(0.0, Math.min(1.0, r / e));
				float w = t0 + (t1 - t0) * (float) (sq * sq);
				when.put(RustMath.key(x, z), w);
			} else {
				int y = floor;
				while (y <= g - 4) {
					int y1 = Math.min(y + 9, g - 4);
					String b = wallBlock(x, y, z, g, floor, h.seed);
					if (b != null) {
						WeUtil.put(out, x, z, y, y1, b, "#minecraft:base_stone_overworld", false);
					}
					y = y1 + 1;
				}
				boolean wet = cell.c.known && cell.c.fluid && !cell.c.lava;
				if (wet) {
					WeUtil.put(hole, x, z, floor, Math.max(cell.c.wtop, g), "minecraft:tuff", "minecraft:water", false);
				} else {
					WeUtil.put(out, x, z, floor, g, "minecraft:tuff", "minecraft:water", false);
				}
				WeUtil.put(out, x, z, floor, Math.min(g, 16), "minecraft:magma_block", "minecraft:lava", false);
				double a = h.at(x, z)[1];
				when.put(RustMath.key(x, z), wet ? t0 : t1 + 0.1f + 0.5f * (float) ((a + Math.PI) / TAU));
			}
		}
		for (Blocks o : new Blocks[] {hole, out}) {
			for (Blocks.Timed t : WeLandBase.byChunk(o, (x, z) -> getOr(when, x, z, t1))) {
				Blocks b = t.blocks();
				if (b.urgent && made != null && sent != null) {
					made.incrementAndGet();
					b.made = sent::incrementAndGet;
				}
				q.act(t.t(), new Plan.Edit(b));
			}
		}
	}

	private static final double DAM = 2.5;

	/** A bite's rim caving in to a funnel over cells i0..i1, from the inside out over `t0`..`t1`. */
	public static void funnel(Plan q, Site site, Hole h, float t0, float t1, int i0, int i1) {
		Blocks out = new Blocks();
		Map<Long, Float> when = new HashMap<>();
		WeUtil.Meter.spend(60L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Cell cell = site.cells[i].copy();
			if (!cell.c.known || (cell.flag & DUG) != 0 || cell.c.lava || !h.near(x, z, h.reachMax() + DAM)) {
				continue;
			}
			double[] at = h.at(x, z);
			double r = at[0], a = at[1], e = at[2];
			double fe = h.fedge(a);
			boolean wet = cell.c.fluid;
			int wtop = Math.max(cell.c.wtop, cell.g);
			if (r < e || r >= fe + DAM || (r >= fe && !wet)) {
				continue;
			}
			WeUtil.Meter.spend(700);
			if (r >= fe) {
				WeUtil.put(out, x, z, cell.g - 2, wtop, "minecraft:tuff", "minecraft:water", false);
				when.put(RustMath.key(x, z), t0 + 0.05f);
				continue;
			}
			double u = (fe - r) / (fe - e);
			int d = WeUtil.i32(RustMath.round(24.0 * Math.pow(u, 1.4) + 2.0 * (vnoise(x, z, 4.0, h.seed ^ 0x77) - 0.5)));
			if (d < 1) {
				if (wet) {
					WeUtil.put(out, x, z, cell.g + 1, wtop + 1, "minecraft:air", "minecraft:water", false);
					when.put(RustMath.key(x, z), t0 + (t1 - t0) * (1.0f - (float) u));
				}
				continue;
			}
			int ng = cell.g - d;
			WeUtil.run(out, x, z, ng + 1, Math.max(cell.top, wtop) + 2, "minecraft:air");
			WeUtil.run(out, x, z, ng - 1, ng, rubble(x, ng, z, 0.6 * u, h.seed));
			WeUtil.put(out, x, z, ng - 4, ng - 2, "minecraft:magma_block", "minecraft:lava", false);
			site.cells[i].g = ng;
			site.cells[i].top = ng;
			site.cells[i].flag |= DUG | CLEARED;
			when.put(RustMath.key(x, z), t0 + (t1 - t0) * (1.0f - (float) u));
		}
		emit(q, WeLandBase.byChunk(out, (x, z) -> getOr(when, x, z, t1)));
	}

	/**
	 * Round a hole over cells i0..i1, from `t0`: a breach's rim heaped, everything standing out to `fell` swept off, never into
	 * another hole (`other`).
	 */
	public static void heap(Plan q, Site site, Hole h, double rimH, double fell, float t0, int i0, int i1, XZTest other) {
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		Map<Long, Float> when = new HashMap<>();
		WeUtil.Meter.spend(60L * Math.max(0, cellsEnd(site, i1) - i0));
		double reach = Math.max(h.rim, fell);
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Cell cell = site.cells[i].copy();
			if (!cell.c.known || cell.c.lava || cell.c.fluid || (cell.flag & DUG) != 0) {
				continue;
			}
			WeUtil.Meter.spend(AT_COST);
			double[] at = h.at(x, z);
			double r = at[0], a = at[1], e = at[2];
			double inner = Math.max(h.fedge(a), e + 3.0);
			if (r < inner || r >= reach || other.test(x, z)) {
				continue;
			}
			WeUtil.Meter.spend(1_200);
			double u = (r - inner) / Math.max(h.rim - inner, 1.0);
			int g = cell.g;
			if (rimH > 0.0 && u < 1.0 && !site.wetNear(x, z)) {
				double n = vnoise(x, z, 5.0, h.seed ^ 0x33);
				int hh = WeUtil.i32(RustMath.round(rimH * Math.pow(1.0 - u, 2.2) + 1.2 * (n - 0.5) * (1.0 - u)));
				if (hh > 0) {
					if (hh > 1) {
						WeUtil.run(out, x, z, g + 1, g + hh - 1, WeLandBase.ejecta(x, g + 1, z, h.seed));
					}
					WeUtil.run(out, x, z, g + hh, g + hh, WeLandBase.ejecta(x, g + hh, z, h.seed));
					g += hh;
					site.cells[i].flag |= HEAPED;
				}
			}
			int top = Math.max(cell.top, g);
			if (r < fell && top > g) {
				int keep = cell.c.trunk >= 3 && g == cell.g ? g + 1 + (int) (RustMath.mh(x * 31 + z * 17, h.seed, 0x81) * 2.0) : g;
				if (top > keep) {
					WeUtil.run(out, x, z, keep + 1, top, "minecraft:air");
				}
				top = keep;
				site.cells[i].flag |= CLEARED;
				if (cell.c.trunk >= 3 && (cell.flag & FELLED) == 0) {
					site.cells[i].flag |= FELLED | FELL_NOW;
				}
			}
			site.cells[i].g = g;
			site.cells[i].top = Math.max(top, g);
			float tw = t0 + (float) ((r - inner) / 150.0);
			when.put(RustMath.key(x, z), g > cell.g ? tw + 0.5f + (float) ((r - inner) / 120.0) : tw);
		}
		emit(q, WeLandBase.byChunk(out, (x, z) -> getOr(when, x, z, t0)));
	}

	/** The trees swept off round a hole (over cells i0..i1), lying on the land pointing away from it. */
	public static void felled(Plan q, Site site, Hole h, float t0, int i0, int i1) {
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		WeUtil.Meter.spend(15L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			if ((site.cells[i].flag & FELL_NOW) == 0) {
				continue;
			}
			site.cells[i].flag &= ~FELL_NOW;
			WeUtil.Meter.spend(2_500);
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Column c = site.cells[i].c;
			double a = h.at(x, z)[1];
			double dx = Math.cos(a), dz = Math.sin(a);
			int sx, sz;
			String log;
			if (Math.abs(dx) > Math.abs(dz)) {
				sx = dx >= 0 ? 1 : -1;
				sz = 0;
				log = LOG_X[c.wood];
			} else {
				sx = 0;
				sz = dz >= 0 ? 1 : -1;
				log = LOG_Z[c.wood];
			}
			int wantMax = 3 + (int) (RustMath.mh(x * 7 + z * 13, h.seed, 0x82) * 4.0);
			int want = Math.min(Math.max(c.trunk - 1, 2), wantMax);
			int gy = site.cells[i].g;
			int[] last = null;
			for (int k = 1; k <= want; k++) {
				int lx = x + sx * k, lz = z + sz * k;
				int j = site.known(lx, lz);
				if (j < 0) {
					break;
				}
				if (!site.open(j) || Math.abs(site.cells[j].g - gy) > 1 || site.wetNear(lx, lz)) {
					break;
				}
				int g2 = site.cells[j].g;
				WeUtil.run(out, lx, lz, g2 + 1, g2 + 1, log);
				site.cells[j].top = g2 + 1;
				site.cells[j].flag |= LAID;
				gy = g2;
				last = new int[] {lx, lz};
			}
			if (last != null && c.leaves != 255) {
				int lx = last[0], lz = last[1];
				int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}};
				for (int[] o : offs) {
					int fx = lx + o[0], fz = lz + o[1];
					int j = site.known(fx, fz);
					if (j < 0) {
						continue;
					}
					if (site.open(j) && Math.abs(site.cells[j].g - gy) <= 1 && !site.wetNear(fx, fz)) {
						int g2 = site.cells[j].g;
						WeUtil.run(out, fx, fz, g2 + 1, g2 + 1, LEAVES[c.leaves]);
						site.cells[j].top = g2 + 1;
						site.cells[j].flag |= LAID;
					}
				}
			}
		}
		emit(q, WeLandBase.byChunkAt(out, (x, z) -> t0 + 0.4f + (float) (h.at(x, z)[0] / 150.0)));
	}

	/** What a hole's work left hanging round rows z0..=z1 of its site's square, `reach` round its middle, at `t`. */
	public static void tidyRows(Plan q, Site site, Hole h, double reach, int z0, int z1, float t) {
		int rr = WeUtil.i32(Math.ceil(reach)) + 2;
		int ix = WeUtil.i32(Math.floor(h.cx));
		Tidy.ColOf col = (x, z) -> {
			int i = site.idx(x, z);
			return i >= 0 && (site.cells[i].flag & (CLEARED | DUG)) != 0 && !site.cells[i].c.fluid ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
		};
		Blocks b = Tidy.tidy(ix - rr, z0, ix + rr, z1, 32, -1, false, WeUtil.Meter::spend, col); // strike.rs's tidy_bare: no snow runs, charged to the meter
		emit(q, WeLandBase.byChunkAt(b, (x, z) -> t + (float) (h.at(x, z)[0] / Math.max(reach, 1.0))));
	}

	/** The blocks a breach throws out of its hole and trees torn apart, from `t0`: `n` blocks, `trees` trees. */
	public static void thrown(Plan q, Site site, Hole h, float t0, int n, int trees) {
		Rng rng = new Rng((h.seed & 0xFFFFFFFFL) ^ 0x7e57_0001L);
		int made = 0;
		for (int it = 0; it < n * 3; it++) {
			if (made >= n) {
				break;
			}
			double r = h.r * 0.95 * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			double x = h.cx + Math.cos(a) * r, z = h.cz + Math.sin(a) * r;
			Column c;
			int g;
			int ci = site.idx(WeUtil.i32(Math.floor(x)), WeUtil.i32(Math.floor(z)));
			if (ci >= 0 && site.cells[ci].c.known) {
				c = site.cells[ci].c;
				g = c.g;
			} else {
				c = new Column();
				c.ground = 2;
				g = h.g;
			}
			if (c.fluid) {
				continue;
			}
			double deep = rng.next();
			String blk;
			if (c.ground == 1 && deep < 0.35) {
				blk = "minecraft:grass_block";
			} else if ((c.ground == 1 || c.ground == 2) && deep < 0.55) {
				blk = "minecraft:dirt";
			} else if (deep < 0.68) {
				blk = "minecraft:coarse_dirt";
			} else if (deep < 0.8) {
				blk = "minecraft:stone";
			} else if (deep < 0.88) {
				blk = "minecraft:deepslate";
			} else if (deep < 0.95) {
				blk = "minecraft:tuff";
			} else {
				blk = "minecraft:sculk";
			}
			boolean far = rng.next() < 0.18;
			double hs = far ? 4.5 + 2.5 * rng.next() : 0.6 + 3.0 * Math.pow(rng.next(), 1.3);
			double vy = far ? 2.4 + 1.0 * rng.next() : 1.0 + 1.8 * rng.next();
			double ang = a + rng.uniform(-0.35, 0.35);
			double y = g + 2.0 + 4.0 * rng.next();
			float t = t0 + 0.05f + 0.7f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(Math.cos(ang) * hs, 3) + "d," + fmt(vy, 3) + "d," + fmt(Math.sin(ang) * hs, 3) + "d]}");
			made++;
		}
		List<int[]> near = disc(h.cx, h.cz, h.r * 1.3 + 6.0);
		WeUtil.Meter.spend(150L * near.size());
		List<Integer> stood = new ArrayList<>();
		for (int[] xz : near) {
			int i = site.known(xz[0], xz[1]);
			if (i < 0) {
				continue;
			}
			Column c = site.cells[i].c;
			if (c.trunk >= 4) {
				double[] at = h.at(site.cols.get(i)[0], site.cols.get(i)[1]);
				if (at[0] < at[2] + 6.0) {
					stood.add(i);
				}
			}
		}
		stood.sort((p1, p2) -> Long.compare((long) (RustMath.mh(p1, h.seed, 0x7a) * 1e6), (long) (RustMath.mh(p2, h.seed, 0x7a) * 1e6)));
		for (int si = 0; si < Math.min(trees, stood.size()); si++) {
			int i = stood.get(si);
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Column c = site.cells[i].c;
			double a = h.at(x, z)[1];
			double hs = 1.6 + 1.6 * rng.next();
			double vy = 1.6 + 0.8 * rng.next();
			double vx = Math.cos(a) * hs, vz = Math.sin(a) * hs;
			float t = t0 + 0.15f + 0.4f * (float) rng.next();
			double fx = x + 0.5, fz = z + 0.5;
			double base = c.g + 3.0;
			int n2 = Math.min(c.trunk, 7);
			for (int k = 0; k < Math.min(n2, 3); k++) {
				putFalling(q, rng, t, fx, base, fz, 0.0, k, 0.0, LOG_Y[c.wood], vx, vy, vz);
			}
			if (c.leaves != 255) {
				String leaf = LEAVES[c.leaves];
				double top = n2;
				for (double[] d : new double[][] {{0.0, 0.0, 0.0}, {1.0, -1.0, 0.0}}) {
					putFalling(q, rng, t, fx, base, fz, d[0], top + d[1], d[2], leaf, vx, vy, vz);
				}
			}
		}
	}

	private static void putFalling(Plan q, Rng rng, float t, double fx, double base, double fz, double dx, double dy, double dz, String blk, double vx,
			double vy, double vz) {
		double jx = rng.uniform(-0.45, 0.45), jy = rng.uniform(-0.35, 0.35), jz = rng.uniform(-0.45, 0.45);
		float tt = t + 0.12f * (float) rng.next();
		q.at(tt, "summon minecraft:falling_block " + fmt(fx + dx, 2) + " " + fmt(base + dy, 2) + " " + fmt(fz + dz, 2) + " {BlockState:" + Plan.fallingState(blk)
				+ ",Time:1,DropItem:0b,CancelDrop:1b,Motion:[" + fmt(vx + jx, 3) + "d," + fmt(vy + jy, 3) + "d," + fmt(vz + jz, 3) + "d]}");
	}

	/** Sculk creeping out from a hole over cells i0..i1, from `t0` over `secs`. */
	public static void sculk(Plan q, Site site, Hole h, float t0, float secs, int i0, int i1) {
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		Map<Long, Float> when = new HashMap<>();
		final double reach = 42.0;
		WeUtil.Meter.spend(60L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Cell cell = site.cells[i].copy();
			if (!cell.c.known || cell.c.fluid || (cell.flag & (LAID | DUG)) != 0 || cell.top != cell.g || !h.near(x, z, h.reachMax() + reach)) {
				continue;
			}
			double[] at = h.at(x, z);
			double r = at[0], a = at[1], e = at[2];
			double inner = Math.max(h.fedge(a), e + 3.0);
			double u = (r - inner) / reach;
			if (!(u >= 0.0 && u < 1.0)) {
				continue;
			}
			WeUtil.Meter.spend(500);
			double n = vnoise(x, z, 4.0, h.seed ^ 0x5c);
			double p = 0.75 * Math.pow(1.0 - u, 1.5);
			if (n < p) {
				WeUtil.run(out, x, z, cell.g, cell.g, "minecraft:sculk");
			} else if (n < p + 0.1) {
				WeUtil.put(out, x, z, cell.g + 1, cell.g + 1, "minecraft:sculk_vein[down=true]", "minecraft:air", false);
			} else {
				continue;
			}
			when.put(RustMath.key(x, z), t0 + secs * (float) RustMath.smooth01(u + 0.15 * (n - 0.5)));
		}
		emit(q, WeLandBase.byChunk(out, (x, z) -> getOr(when, x, z, t0)));
	}

	// ---- a trench ----

	/** A tunnelled stretch: from and to (world, level), the seed, when its rings sink from the first to the last. */
	public static final class Trench {
		public double[] a, b;
		public int seed;
		public float t0, t1;
		public int rings;

		public Trench(double[] a, double[] b, int seed, float t0, float t1, int rings) {
			this.a = a;
			this.b = b;
			this.seed = seed;
			this.t0 = t0;
			this.t1 = t1;
			this.rings = rings;
		}

		public double len() {
			return hyp(b[0] - a[0], b[1] - a[1]);
		}

		/** Column (x, z): how far along (0 to len), how far across (signed). */
		public double[] at(int x, int z) {
			double l = Math.max(len(), 1e-6);
			double dx = (b[0] - a[0]) / l, dz = (b[1] - a[1]) / l;
			double px = x + 0.5 - a[0], pz = z + 0.5 - a[1];
			return new double[] {px * dx + pz * dz, -px * dz + pz * dx};
		}

		double half(double u, int x, int z) {
			return TR_W * (1.0 + 0.12 * Math.sin(u / 23.0 + (double) Integer.remainderUnsigned(seed, 97)) + 0.16 * (vnoise(x, z, 14.0, seed ^ 0x21) - 0.5));
		}

		/** The ring a place `u` along is in, and when it sinks: [k, t]. */
		public float[] ring(double u) {
			int k = WeUtil.i32(Math.max(0.0, Math.min((double) (rings - 1), Math.floor((u / Math.max(len(), 1.0)) * rings))));
			return new float[] {k, t0 + (t1 - t0) * (float) k / (float) Math.max(rings - 1, 1)};
		}

		/** Ring `k`'s middle (world, level). */
		public double[] ringMid(int k) {
			double f = (k + 0.5) / rings;
			return new double[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f};
		}

		public Trench copy() {
			return new Trench(a, b, seed, t0, t1, rings);
		}
	}

	/** How deep the trench goes at column (x, z), 0 outside it. */
	private static int trenchDepth(Trench tr, int x, int z) {
		double[] uo = tr.at(x, z);
		double u = uo[0], o = uo[1];
		double w = tr.half(u, x, z);
		if (Math.abs(o) >= w) {
			return 0;
		}
		double n = vnoise(x, z, 9.0, tr.seed ^ 0x23);
		double d = TR_D * Math.pow(1.0 - (o / w) * (o / w), 0.7) * (0.8 + 0.4 * n) + 1.5 * (RustMath.mh(x * 7 + z * 3, tr.seed, 0x24) - 0.5);
		int di = WeUtil.i32(RustMath.round(d));
		return di >= 1 ? di : 0;
	}

	/** The trench's floor over cells i0..i1 of its corridor. */
	public static void trenchFloors(Site site, Trench tr, int i0, int i1, XZTest other) {
		WeUtil.Meter.spend(900L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			Cell cell = site.cells[i].copy();
			if (!cell.c.known || cell.c.fluid || cell.c.lava || site.wetNear(x, z)) {
				continue;
			}
			int d = trenchDepth(tr, x, z);
			if (d > 0) {
				if (other.test(x, z)) {
					continue;
				}
				site.cells[i].g = cell.g - d;
				site.cells[i].flag |= TRENCH;
			}
		}
	}

	/** The trench's ring edits over cells i0..i1. */
	public static void trenchRings(Plan q, Site site, Trench tr, int i0, int i1) {
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		WeUtil.Meter.spend(900L * Math.max(0, cellsEnd(site, i1) - i0));
		double l = Math.max(tr.len(), 1.0);
		double dx = (tr.b[0] - tr.a[0]) / l, dz = (tr.b[1] - tr.a[1]) / l;
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			Cell cell = site.cells[i].copy();
			if ((cell.flag & TRENCH) == 0) {
				continue;
			}
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			int f = cell.g;
			double deep = (double) (cell.c.g - f) / TR_D;
			WeUtil.run(out, x, z, f + 1, Math.max(cell.top, cell.c.g) + 4, "minecraft:air");
			WeUtil.run(out, x, z, f - 1, f, rubble(x, f, z, deep, tr.seed));
			WeUtil.put(out, x, z, f - 4, f - 2, "minecraft:stone", "minecraft:lava", false);
			site.cells[i].top = f;
			if (cell.c.trunk >= 3 && (cell.flag & FELLED) == 0) {
				site.cells[i].flag |= FELLED;
				int s = RustMath.mh(x * 5 + z * 11, tr.seed, 0x25) < 0.5 ? 1 : -1;
				int sx, sz;
				String log;
				if (Math.abs(dx) > Math.abs(dz)) {
					sx = (dx >= 0 ? 1 : -1) * s;
					sz = 0;
					log = LOG_X[cell.c.wood];
				} else {
					sx = 0;
					sz = (dz >= 0 ? 1 : -1) * s;
					log = LOG_Z[cell.c.wood];
				}
				for (int k = 1; k <= Math.min(cell.c.trunk, 5); k++) {
					int lx = x + sx * k, lz = z + sz * k;
					int j = site.idx(lx, lz);
					if (j < 0) {
						break;
					}
					Cell cj = site.cells[j].copy();
					if ((cj.flag & TRENCH) == 0 || (cj.flag & LAID) != 0 || Math.abs(cj.g - f) > 2) {
						break;
					}
					WeUtil.run(out, lx, lz, cj.g + 1, cj.g + 1, log);
					site.cells[j].flag |= LAID;
					site.cells[j].top = cj.g + 1;
				}
			}
		}
		for (Blocks.Timed t : WeUtil.splitBy(out, (x, z) -> tr.ring(tr.at(x, z)[0])[1])) {
			q.act(t.t(), new Plan.Edit(t.blocks()));
		}
	}

	// ---- the wormsign: the land heaving over the head ----

	public static final double BUCK_W = 11.0, BUCK_NEAR = 150.0, BUCK_SEEN = 450.0, BUCK_HINT = 700.0, BUCK_END = 28.0;
	private static final double BUCK_RAGE = 60.0;
	public static final int BUCK_MOST = 24;
	private static final String[] BUCK_GROUND = {"minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:gravel", "minecraft:coarse_dirt", "minecraft:dirt",
			"minecraft:coarse_dirt"};
	private static final String[] BUCK_THROWN = {"minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:dirt", "minecraft:gravel", "minecraft:cobblestone",
			"minecraft:grass_block"};

	/** The head's place along a run at a tick (`Buck.along`'s item): time, how far along. */
	public record Along(float t, double u) {}

	/** A run under the land: its line (world, level), when the head is how far along it, the seed. */
	public static final class Buck {
		public double[] a, b;
		public Along[] along;
		public int seed;

		public Buck(double[] a, double[] b, Along[] along, int seed) {
			this.a = a;
			this.b = b;
			this.along = along;
			this.seed = seed;
		}

		double len() {
			return hyp(b[0] - a[0], b[1] - a[1]);
		}

		/** The line's way and its side: [dx, dz, nx, nz]. */
		double[] way() {
			double l = Math.max(len(), 1e-6);
			double dx = (b[0] - a[0]) / l, dz = (b[1] - a[1]) / l;
			return new double[] {dx, dz, -dz, dx};
		}

		/** When the head passes under `u` along the line (NaN: never before the breach). */
		Float tAt(double u) {
			int lo = 0, hi = along.length;
			while (lo < hi) {
				int m = (lo + hi) >>> 1;
				if (along[m].u() < u) {
					lo = m + 1;
				} else {
					hi = m;
				}
			}
			return lo < along.length ? along[lo].t() : null;
		}
	}

	/** How many blocks the crest throws a block of its way, `d` from the player and `left` short of its strip's end. */
	public static double buckDensity(double d, double left) {
		double n;
		if (d <= BUCK_NEAR) {
			n = 3.0;
		} else if (d <= BUCK_SEEN) {
			n = 3.0 - 2.4 * (d - BUCK_NEAR) / (BUCK_SEEN - BUCK_NEAR);
		} else if (d <= BUCK_HINT) {
			n = 0.25;
		} else {
			n = 0.0;
		}
		double rage = Math.max(0.0, Math.min(1.0, 1.0 - left / BUCK_RAGE));
		if (rage > 0.0 && d <= BUCK_HINT) {
			n = Math.max(n, 3.0);
		}
		return n * (1.0 + 1.2 * rage);
	}

	/** The crest of earth bursting up just over the head as it passes, ticks `j0..j1` of its run. */
	public static void buckThrow(Plan q, Buck bk, double[] me, int j0, int j1) {
		double[] w = bk.way();
		double[] d = {w[0], w[1]}, n = {w[2], w[3]};
		double stop = bk.len() - BUCK_END;
		Rng rng = new Rng((bk.seed & 0xFFFFFFFFL) ^ 0xb0c4L ^ ((long) j0 << 20));
		double acc = 0.0;
		Double prev = j0 >= 1 && j0 - 1 < bk.along.length ? Double.valueOf(bk.along[j0 - 1].u()) : null;
		for (int j = Math.min(j0, bk.along.length); j < Math.min(j1, bk.along.length); j++) {
			float t = bk.along[j].t();
			double u = bk.along[j].u();
			double du = Math.max(u - (prev == null ? u : prev), 0.0);
			prev = u;
			if (!(u >= 0.0 && u < stop)) {
				continue;
			}
			double hx = bk.a[0] + d[0] * u, hz = bk.a[1] + d[1] * u;
			double swell = 0.65 + 0.7 * vnoise(u / 14.0, 0.0, 1.0, bk.seed ^ 0xb1);
			acc += buckDensity(hyp(hx - me[0], hz - me[2]), stop - u) * swell * du;
			int k = Math.min(WeUtil.i32(Math.floor(acc)), BUCK_MOST);
			acc -= Math.floor(acc);
			WeUtil.Meter.spend(2_500L * k);
			for (int c = 0; c < k; c++) {
				double o = BUCK_W * 0.95 * (rng.uniform(-1.0, 1.0) + rng.uniform(-1.0, 1.0)) * 0.5;
				double jj = rng.uniform(-3.0, 6.0);
				double x = bk.a[0] + d[0] * (u + jj) + n[0] * o, z = bk.a[1] + d[1] * (u + jj) + n[1] * o;
				String blk = rng.pick(BUCK_THROWN);
				double vy = rng.uniform(0.5, 0.8);
				double side = (o / BUCK_W) * rng.uniform(0.08, 0.2);
				double fwd = rng.uniform(-0.02, 0.1);
				double mx = n[0] * side + d[0] * fwd, mz = n[1] * side + d[1] * fwd;
				String keep = rng.next() < 0.3 ? "" : ",CancelDrop:1b";
				WeUtil.Meter.spend(2_500);
				q.at(t + 0.05f * (float) rng.next(), Plan.surf(WeUtil.i32(Math.floor(x)), WeUtil.i32(Math.floor(z)),
						"summon minecraft:falling_block ~0.5 ~0.2 ~0.5 {BlockState:" + Plan.fallingState(blk) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(mx, 3)
								+ "d," + fmt(vy, 3) + "d," + fmt(mz, 3) + "d]}"));
			}
		}
	}

	/** The scar the strip is left as, along `u0..u1` of the line. */
	public static void buckGround(Plan q, Buck bk, double u0, double u1) {
		double[] w = bk.way();
		double[] d = {w[0], w[1]}, n = {w[2], w[3]};
		double stop = bk.len() - BUCK_END;
		Blocks out = new Blocks();
		Set<Long> seen = new HashSet<>();
		double u = Math.max(u0, 0.0);
		while (u < Math.min(u1, stop)) {
			double wob = 1.0 + 0.18 * (vnoise(u / 11.0, 3.0, 1.0, bk.seed ^ 0xb6) - 0.5);
			double half = BUCK_W * wob;
			double o = -half;
			while (o <= half) {
				int x = WeUtil.i32(Math.floor(bk.a[0] + d[0] * u + n[0] * o)), z = WeUtil.i32(Math.floor(bk.a[1] + d[1] * u + n[1] * o));
				double edge = Math.min(Math.abs(o) / half, 1.0);
				o += 0.8;
				if (!seen.add(RustMath.key(x, z))) {
					continue;
				}
				WeUtil.Meter.spend(900);
				double m = vnoise(x, z, 3.0, bk.seed ^ 0xb2);
				double hh = RustMath.mh(x * 92_821 ^ z * 68_917, bk.seed, 0xb3);
				if (m < 0.12 + 0.75 * edge * edge) {
					continue;
				}
				double centre = 1.0 - edge;
				String blk = BUCK_GROUND[(WeUtil.i32(m * 97.0) + WeUtil.i32(hh * 13.0)) % BUCK_GROUND.length];
				if (hh < 0.07 * centre) {
					WeUtil.put(out, x, z, -1, -1, "minecraft:air", "minecraft:grass_block", true);
					WeUtil.put(out, x, z, -2, -2, blk, "minecraft:dirt", true);
				} else {
					WeUtil.put(out, x, z, -1, -1, blk, "minecraft:grass_block", true);
					if (hh > 1.0 - 0.06 * centre) {
						WeUtil.put(out, x, z, 0, 0, BUCK_GROUND[WeUtil.i32(hh * 61.0) % BUCK_GROUND.length], "minecraft:short_grass", true);
					}
				}
				WeUtil.put(out, x, z, 0, 1, "minecraft:air", "#minecraft:replaceable", true);
			}
			u += 0.8;
		}
		emit(q, WeLandBase.byChunk(out, (x, z) -> {
			double along = (x + 0.5 - bk.a[0]) * d[0] + (z + 0.5 - bk.a[1]) * d[1];
			Float t = bk.tAt(along);
			return (t == null ? 0.0f : t) + 0.2f;
		}));
	}

	/** The trees in or beside the strip over cells i0..i1 of its site: toppled as the head passes. */
	public static void buckTrees(Plan q, Site site, Buck bk, int i0, int i1) {
		double[] w = bk.way();
		double[] d = {w[0], w[1]}, n = {w[2], w[3]};
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		Map<Long, Float> when = new HashMap<>();
		WeUtil.Meter.spend(30L * Math.max(0, cellsEnd(site, i1) - i0));
		for (int i = i0; i < cellsEnd(site, i1); i++) {
			Cell c = site.cells[i].copy();
			if (!c.c.known || c.c.trunk < 3 || (c.flag & FELLED) != 0) {
				continue;
			}
			int x = site.cols.get(i)[0], z = site.cols.get(i)[1];
			double px = x + 0.5 - bk.a[0], pz = z + 0.5 - bk.a[1];
			double u = px * d[0] + pz * d[1], o = px * n[0] + pz * n[1];
			if (Math.abs(o) > BUCK_W + 2.0 || u > bk.len() - BUCK_END) {
				continue;
			}
			Float tt = bk.tAt(u);
			if (tt == null) {
				continue;
			}
			float t = tt;
			WeUtil.Meter.spend(4_000);
			site.cells[i].flag |= FELLED;
			WeUtil.run(out, x, z, c.g + 1, Math.max(c.top, c.g + 1), "minecraft:air");
			int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}};
			for (int[] oo : around) {
				WeUtil.put(out, x + oo[0], z + oo[1], c.g + 2, c.g + 14, "minecraft:air", "#minecraft:leaves", false);
				when.putIfAbsent(RustMath.key(x + oo[0], z + oo[1]), t + 0.4f);
			}
			when.put(RustMath.key(x, z), t + 0.4f);
			double[] away = o >= 0.0 ? n : new double[] {-n[0], -n[1]};
			int sx, sz;
			String log;
			if (Math.abs(away[0]) > Math.abs(away[1])) {
				sx = away[0] >= 0 ? 1 : -1;
				sz = 0;
				log = LOG_X[c.c.wood];
			} else {
				sx = 0;
				sz = away[1] >= 0 ? 1 : -1;
				log = LOG_Z[c.c.wood];
			}
			int gy = c.g;
			int[] last = null;
			for (int k = 1; k <= Math.min(c.c.trunk, 6); k++) {
				int lx = x + sx * k, lz = z + sz * k;
				int j = site.known(lx, lz);
				if (j < 0) {
					break;
				}
				if (!site.open(j) || Math.abs(site.cells[j].g - gy) > 1) {
					break;
				}
				int g2 = site.cells[j].g;
				WeUtil.run(out, lx, lz, g2 + 1, g2 + 1, log);
				site.cells[j].top = g2 + 1;
				site.cells[j].flag |= LAID;
				when.put(RustMath.key(lx, lz), t + 0.9f);
				gy = g2;
				last = new int[] {lx, lz};
			}
			if (last != null && c.c.leaves != 255) {
				int lx = last[0], lz = last[1];
				int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}};
				for (int[] oo : offs) {
					int fx = lx + oo[0], fz = lz + oo[1];
					int j = site.known(fx, fz);
					if (j < 0) {
						continue;
					}
					if (site.open(j) && Math.abs(site.cells[j].g - gy) <= 1) {
						int g2 = site.cells[j].g;
						WeUtil.run(out, fx, fz, g2 + 1, g2 + 1, LEAVES[c.c.leaves]);
						site.cells[j].top = g2 + 1;
						site.cells[j].flag |= LAID;
						when.put(RustMath.key(fx, fz), t + 0.9f);
					}
				}
			}
		}
		for (Blocks.Timed t : WeUtil.splitBy(out, (x, z) -> getOr(when, x, z, 1.0e4f))) {
			q.act(t.t(), new Plan.Edit(t.blocks()));
		}
	}
}
