package dev.orbital.supervolcano;

import static dev.orbital.supervolcano.VcLandShape.Ctx;
import static dev.orbital.supervolcano.VcLandShape.Grid;
import static dev.orbital.supervolcano.VcLandShape.Rel;
import static dev.orbital.supervolcano.VcLandShape.Shape;
import static dev.orbital.supervolcano.VcLandShape.VC_FAR;
import static dev.orbital.supervolcano.VolcanoPlan.VC_COLLAPSE;

import com.mojang.logging.LogUtils;
import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.land.Land;
import dev.orbital.land.Land.Kind;

/**
 * What the Supervolcano leaves: real blocks, terrain on only, going in behind the wall of ash from VC_COLLAPSE (vc_land.rs).
 * The caldera, its walls, the rim, the sheet of ash, the dust past it and the trees (VcLandShape); this file is the read of the
 * land, the order the chunks go in and the stages that do it.
 *
 * Deviations: the stage's clock is the time it was due (the Rust takes the later of that and the strike's clock); the mod's
 * memory (`mem::live`) is not counted (the Java has no 64 MB limit).
 */
public final class VcLand {
	private VcLand() {}

	private static final org.slf4j.Logger LOG = LogUtils.getLogger();

	static final double TAU = 2.0 * Math.PI;
	static final double VC_READ0 = 236.0;
	static final int VC_READ = 612;
	static final int VC_GW = 2 * VC_READ + 1;
	static final int VC_CHUNKS = 2 * (VC_READ / 16 + 3);
	public static final int VC_BELOW = 34;
	static final int VC_ABOVE = 1;
	static final int VC_PARTS = 248;
	/** The chunks within this are force-loaded from the moment it fires. */
	public static final double VC_LOAD = 576.0;
	static final double VC_RIM = 320.0;
	static final double VC_IN = 262.0;
	static final double VC_RATE = 1_200_000.0;
	static final long VC_TICK = 4_500_000;
	static final float VC_LEAD = 4.0f;
	static final int VC_QUEUE = 200_000;
	static final int VC_A_TICK = 12;
	static final int VC_FLIGHT = 10;
	static final float VC_FAR_ASK = 44.0f;
	/** How long a re-read of the chunks not loaded waits for its answer before they are asked again (0.5.17: a server running
	 *  behind under the forceloads can take seconds). */
	static final float VC_RETRY = 5.0f;
	static final double VC_COL = 118.0;
	static final String CHAR = "minecraft:basalt";

	// ---- the columns as read ----

	/** A column as read, packed into a 32-bit word (0: not read). */
	public static final class Col {
		public int g;
		/** At most 35 over `g`: the read goes no further. */
		public int top;
		/** At most 40. */
		public int trunk;
		public boolean leaves;
		/** 1 grass, 2 dirt. */
		public int ground;
		public boolean fluid;
		/** Water deeper than the read reaches: `g` is no more than how far it read. */
		public boolean deep;

		public Col() {}

		public Col(Col o) {
			g = o.g;
			top = o.top;
			trunk = o.trunk;
			leaves = o.leaves;
			ground = o.ground;
			fluid = o.fluid;
			deep = o.deep;
		}

		/** What ash lies on: the ground, or the water's top. */
		public int base() {
			return fluid ? top : g;
		}

		public int pack() {
			return 1 | (fluid ? 1 : 0) << 1 | (ground & 255) << 2 | (leaves ? 1 : 0) << 4 | (deep ? 1 : 0) << 5 | (trunk & 63) << 6
					| Math.min(Math.max(top - g, 0), 63) << 12 | Math.min(Math.max(g + 2048, 0), 4095) << 18;
		}

		public static Col unpack(int w) {
			if ((w & 1) == 0) {
				return null;
			}
			Col c = new Col();
			c.g = ((w >>> 18) & 4095) - 2048;
			c.fluid = ((w >>> 1) & 1) != 0;
			c.ground = (w >>> 2) & 3;
			c.leaves = ((w >>> 4) & 1) != 0;
			c.deep = ((w >>> 5) & 1) != 0;
			c.trunk = (w >>> 6) & 63;
			c.top = c.g + ((w >>> 12) & 63);
			return c;
		}
	}

	/** nuke.rs's `kind` (`dev.orbital.land.Land.kind`): the kind of a block and its ground sort (1 grass, 2 dirt); the wood is not used here. */
	static Kind kind(String name, int[] w) {
		Land.KindOf k = Land.kind(name);
		w[0] = k.kind() == Kind.GROUND ? k.w() : 0;
		return k.kind();
	}

	/** The per-palette kinds of an answer (opaque). */
	public static final class Kinds {
		final Kind[] kind;
		final int[] w;

		private Kinds(Kind[] kind, int[] w) {
			this.kind = kind;
			this.w = w;
		}

		public static Kinds of(Columns.Answer a) {
			int n = a.palette().size();
			Kind[] k = new Kind[n];
			int[] w = new int[n];
			int[] tmp = new int[1];
			for (int i = 0; i < n; i++) {
				k[i] = kind(a.palette().get(i), tmp);
				w[i] = tmp[0];
			}
			return new Kinds(k, w);
		}
	}

	/** Not loaded (the Rust's `Err`). */
	private static final Col NOT_LOADED = new Col();

	/** Column i of an answer: its ground and what stands on it (null: not a thing to go by; NOT_LOADED: not loaded). */
	private static Col readOne(Columns.Answer a, int i, Kinds kinds) {
		if (!a.known(i)) {
			VcUtil.Meter.spend(60);
			return NOT_LOADED;
		}
		int n = a.per();
		int base = a.surface(i) - a.below();
		VcUtil.Meter.spend(200 + 12L * n);
		Col c = new Col();
		boolean haveTop = false;
		int top = 0;
		int gj = -1;
		for (int j = n - 1; j >= 0; j--) {
			int bi = a.block(i, j);
			Kind k = bi < kinds.kind.length && bi >= 0 ? kinds.kind[bi] : Kind.LOOSE;
			int w = bi < kinds.w.length && bi >= 0 ? kinds.w[bi] : 0;
			if (k == Kind.AIR) {
				continue;
			}
			if (k == Kind.GROUND) {
				if (!haveTop) {
					top = base + j;
					haveTop = true;
				}
				gj = j;
				c.ground = w;
				break;
			}
			if (k == Kind.FLUID) {
				c.fluid = true;
			} else if (k == Kind.LEAVES) {
				c.leaves = true;
			}
			if (!haveTop) {
				top = base + j;
				haveTop = true;
			}
		}
		if (gj < 0) {
			// (the sea, or a lake deeper than it reads)
			if (c.fluid) {
				c.deep = true;
				c.g = base;
				c.top = haveTop ? top : base;
				return c;
			}
			return null;
		}
		c.g = base + gj;
		c.top = haveTop ? top : c.g;
		int t = 0;
		while (gj + 1 + t < n) {
			int bi = a.block(i, gj + 1 + t);
			if (bi >= 0 && bi < kinds.kind.length && kinds.kind[bi] == Kind.LOG) {
				t++;
			} else {
				break;
			}
		}
		c.trunk = Math.min(t, 40);
		return c;
	}

	/** Column i of an answer, as the plates that come down read it (vc_lodge.rs): null when not loaded or nothing to go by. */
	public static Col columnOf(Columns.Answer a, int i, Kinds kinds) {
		Col c = readOne(a, i, kinds);
		return c == NOT_LOADED ? null : c;
	}

	/** One answer taken in: each column's ground and what stands on it; those not loaded kept to be asked again. */
	private static void takeIn(int[] cols, Missing missing, Columns.Answer a, int bx, int bz) {
		Kinds kinds = Kinds.of(a);
		VcUtil.Meter.spend(2_000 + 4_000L * a.palette().size());
		for (int i = 0; i < a.count(); i++) {
			int x = a.x(i), z = a.z(i);
			Col c = readOne(a, i, kinds);
			if (c == NOT_LOADED) {
				missing.add(x, z, bx, bz);
			} else if (c != null) {
				int ii = x - bx + VC_READ, kk = z - bz + VC_READ;
				if (ii >= 0 && ii < VC_GW && kk >= 0 && kk < VC_GW) {
					cols[kk * VC_GW + ii] = c.pack();
				}
			}
		}
	}

	/** The chunks of the read the world had not loaded yet, in the order found. */
	private static final class Missing {
		final boolean[] listed = new boolean[VC_CHUNKS * VC_CHUNKS];
		final ArrayDeque<int[]> list = new ArrayDeque<>();

		static int index(int cx, int cz, int bx, int bz) {
			int i = cx - (bx >> 4) + VC_CHUNKS / 2, k = cz - (bz >> 4) + VC_CHUNKS / 2;
			return i >= 0 && i < VC_CHUNKS && k >= 0 && k < VC_CHUNKS ? k * VC_CHUNKS + i : -1;
		}

		void add(int x, int z, int bx, int bz) {
			int cx = x >> 4, cz = z >> 4;
			int j = index(cx, cz, bx, bz);
			if (j >= 0 && !listed[j]) {
				listed[j] = true;
				list.addLast(new int[] {cx, cz});
			}
		}

		/** The next chunks' columns still to be read, about `n` of them (x0, z0, ... pairs). */
		int[] take(int[] cols, int bx, int bz, int n) {
			List<Integer> out = new ArrayList<>(n + 256);
			double q0 = VC_READ0 * VC_READ0, q1 = (double) (VC_READ * VC_READ);
			while (out.size() < 2 * n) {
				int[] c = list.pollFirst();
				if (c == null) {
					break;
				}
				int j = index(c[0], c[1], bx, bz);
				if (j >= 0) {
					listed[j] = false;
				}
				VcUtil.Meter.spend(40 * 256);
				for (int z = c[1] * 16; z < c[1] * 16 + 16; z++) {
					for (int x = c[0] * 16; x < c[0] * 16 + 16; x++) {
						int dx = x - bx, dz = z - bz;
						double e = (double) (dx * dx + dz * dz);
						int idx = (dz + VC_READ) * VC_GW + dx + VC_READ;
						if (e > q0 && e <= q1 && idx >= 0 && idx < cols.length && cols[idx] == 0) {
							out.add(x);
							out.add(z);
						}
					}
				}
			}
			int[] r = new int[out.size()];
			for (int i = 0; i < r.length; i++) {
				r[i] = out.get(i);
			}
			return r;
		}
	}

	/** How far out part `part` of the read reaches: rings from VC_READ0 out, as many columns in each. */
	static double readReach(int part) {
		double a = VC_READ0 * VC_READ0, b = (double) (VC_READ * VC_READ);
		return Math.sqrt(a + (b - a) * part / VC_PARTS);
	}

	/** The columns of ring `part` (x, z pairs). */
	static int[] readColumns(int bx, int bz, int part) {
		double r0 = readReach(part), r1 = readReach(part + 1);
		double q0 = r0 * r0, q1 = r1 * r1;
		int n = (int) Math.ceil(r1);
		List<Integer> out = new ArrayList<>();
		for (int dz = -n; dz <= n; dz++) {
			double d = (double) (dz * dz);
			if (d > q1) {
				continue;
			}
			int wo = (int) Math.floor(Math.sqrt(q1 - d));
			int wi = q0 >= d ? (int) Math.floor(Math.sqrt(q0 - d)) : -1;
			if (wi < 0) {
				for (int dx = -wo; dx <= wo; dx++) {
					if (keep(d, dx, q0, q1)) {
						out.add(bx + dx);
						out.add(bz + dz);
					}
				}
			} else {
				for (int dx = -wo; dx < -wi; dx++) {
					if (keep(d, dx, q0, q1)) {
						out.add(bx + dx);
						out.add(bz + dz);
					}
				}
				for (int dx = wi + 1; dx <= wo; dx++) {
					if (keep(d, dx, q0, q1)) {
						out.add(bx + dx);
						out.add(bz + dz);
					}
				}
			}
		}
		VcUtil.Meter.spend(60L * (out.size() / 2) + 200L * (2 * n + 1));
		int[] r = new int[out.size()];
		for (int i = 0; i < r.length; i++) {
			r[i] = out.get(i);
		}
		return r;
	}

	private static boolean keep(double d, int dx, double q0, double q1) {
		double e = d + (double) (dx * dx);
		return e > q0 && e <= q1;
	}

	// ---- noise ----

	/** A number from 0 to 1 for `k`, cheaply (a block's pick, thousands of them a stage). */
	public static double pick(int k, int seed) {
		return (RustMath.pcg(k ^ seed) >>> 16) / 65536.0;
	}

	/** Smooth noise from 0 to 1, a cheaper `vnoise` (one hash a corner). */
	public static double qnoise(double x, double z, double scale, int seed) {
		VcUtil.Meter.spend(110);
		double fx = x / scale, fz = z / scale;
		double ix = Math.floor(fx), iz = Math.floor(fz);
		double tx = fx - ix, tz = fz - iz;
		double sx = tx * tx * (3.0 - 2.0 * tx), sz = tz * tz * (3.0 - 2.0 * tz);
		int i = (int) ix, k = (int) iz;
		double a = hq(i, k, seed), b = hq(i + 1, k, seed), c = hq(i, k + 1, seed), d = hq(i + 1, k + 1, seed);
		return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz;
	}

	private static double hq(int i, int k, int seed) {
		return (RustMath.pcg(i * 73_856_093 ^ k * 19_349_663 ^ seed) >>> 16) / 65536.0;
	}

	// ---- when ----

	/** When the wall of ash reaches r, past VC_IN; inside it, when the caldera's chunks there are due. */
	public static float due(double r) {
		if (r >= VC_IN) {
			double c = 0.0;
			for (int i = 0; i < 6; i++) {
				double v = 25.0 + 35.0 * StrictMath.exp(-c / 14.0);
				c = Math.max(c + (r - VolcanoPlan.vcFront(c)) / v, 0.0);
			}
			return VC_COLLAPSE + (float) c + 0.25f;
		}
		double area = Math.PI * (VC_IN * VC_IN - r * r);
		return VC_COLLAPSE + 1.0f + (float) (area * VC_COL / VC_RATE);
	}

	/** `due` for a chunk of many: a table over the land past the ring, every 8 blocks. */
	private static final class DueTable {
		static final double STEP = 8.0;
		final float[] t;

		DueTable() {
			t = new float[(int) ((VC_FAR + 40.0 - VC_IN) / STEP) + 2];
			for (int i = 0; i < t.length; i++) {
				t[i] = due(VC_IN + i * STEP);
			}
		}

		float at(double r) {
			if (r < VC_IN) {
				return due(r);
			}
			double f = (r - VC_IN) / STEP;
			int i = Math.min((int) f, t.length - 2);
			return t[i] + (t[i + 1] - t[i]) * (float) (f - i);
		}
	}

	/** The forceloads (x0, z0, x1, z1) that keep the chunks within `r` of `point` loaded, a row of chunks each. */
	public static List<int[]> loadRows(double[] point, double r) {
		int c0x = ((int) Math.floor(point[0] - r)) >> 4, c1x = ((int) Math.floor(point[0] + r)) >> 4;
		int c0z = ((int) Math.floor(point[2] - r)) >> 4, c1z = ((int) Math.floor(point[2] + r)) >> 4;
		List<int[]> out = new ArrayList<>();
		for (int cz = c0z; cz <= c1z; cz++) {
			int first = Integer.MIN_VALUE, last = Integer.MIN_VALUE;
			boolean any = false;
			for (int cx = c0x; cx <= c1x; cx++) {
				if (reach(point, r, cx, cz)) {
					first = cx;
					any = true;
					break;
				}
			}
			for (int cx = c1x; cx >= c0x; cx--) {
				if (reach(point, r, cx, cz)) {
					last = cx;
					break;
				}
			}
			if (any) {
				out.add(new int[] {first * 16, cz * 16, last * 16 + 15, cz * 16 + 15});
			}
		}
		return out;
	}

	private static boolean reach(double[] point, double r, int cx, int cz) {
		double x0 = cx * 16, z0 = cz * 16;
		double nx = Math.min(Math.max(point[0] - x0, 0.0), 16.0) + x0 - point[0];
		double nz = Math.min(Math.max(point[2] - z0, 0.0), 16.0) + z0 - point[2];
		return nx * nx + nz * nz <= r * r;
	}

	/** The crater a lava bomb leaves where it lands (counted from each column's ground, so it needs no read). */
	public static Blocks bombCrater(int x, int z, int r, int seed) {
		Blocks b = new Blocks();
		for (int dz = -r; dz <= r; dz++) {
			for (int dx = -r; dx <= r; dx++) {
				int q = dx * dx + dz * dz;
				if (q > r * r) {
					continue;
				}
				double u = 1.0 - Math.sqrt((double) q) / (r + 1);
				int d = (int) Math.ceil(u * r * 0.8);
				int px = x + dx, pz = z + dz;
				VcLandShape.put(b, px, pz, -d, 8, "minecraft:air", null, true);
				String m = RustMath.mh(px * 7 + pz * 13, seed, 0xcc) < 0.3 ? "minecraft:magma_block" : "minecraft:basalt";
				VcLandShape.put(b, px, pz, -d - 1, -d - 1, m, null, true);
			}
		}
		return b;
	}

	// ---- the work ----

	private static final class Work {
		final Shape s;
		VcHf hf;
		int[] cols = new int[0];
		final int[] tags = new int[VC_PARTS];
		int asked, taken;
		final Missing missing = new Missing();
		int retryTag;
		float retrySince;
		boolean retryOn;
		/** The chunks the re-read out asked after (cx, cz pairs), put back on the list if it isn't answered in time: the chunks
		 *  a late answer would have brought were otherwise never asked again, left uncarved (0.5.17). */
		int[] retryChunks = new int[0];
		/** The chunks' corners, by when they are due: t, x, z. */
		final List<float[]> chunks = new ArrayList<>();
		int next;
		int farTag;
		int[] farXz;
		List<float[]> far = new ArrayList<>();
		boolean farDone;
		int farNext;
		final ArrayDeque<float[]> queue = new ArrayDeque<>();
		int queued;
		boolean said;
		VcLodge lodge;

		Work(Shape s, int bx, int bz) {
			this.s = s;
			DueTable due = new DueTable();
			int n = (int) (VC_READ + 24.0) / 16 + 1;
			int c0x = bx >> 4, c0z = bz >> 4;
			for (int dz = -n; dz <= n; dz++) {
				for (int dx = -n; dx <= n; dx++) {
					int x = (c0x + dx) * 16, z = (c0z + dz) * 16;
					double mx = x + 8.0 - s.cx, mz = z + 8.0 - s.cz;
					double rm = Math.sqrt(mx * mx + mz * mz);
					if (rm - 12.0 > VC_READ) {
						continue;
					}
					chunks.add(new float[] {due.at(rm + 11.4 >= VC_IN ? rm + 11.4 : rm), x, z});
				}
			}
			chunks.sort((a, b) -> Float.compare(a[0], b[0]));
			// (the chunks round the ring all fall due as the wall sets off: taken in at once they fill a tick with their edits)
			for (int i = VC_A_TICK; i < chunks.size(); i++) {
				chunks.get(i)[0] = Math.max(chunks.get(i)[0], chunks.get(i - VC_A_TICK)[0] + 0.05f);
			}
			VcUtil.Meter.spend(300L * chunks.size());
			for (int i = 0; i < VC_PARTS; i++) {
				tags[i] = Columns.newTag();
			}
		}
	}

	/** One chunk's edits, due at `t`: returns how many runs it made. */
	private static int chunk(Plan q, Work w, float t, int x0, int z0) {
		int bx = q.bx, bz = q.bz;
		Shape s = w.s;
		VcHf hf = w.hf;
		double ox = x0 + 8.0 - s.cx, oz = z0 + 8.0 - s.cz;
		double mid = StrictMath.hypot(ox, oz);
		// (a chunk the world never loaded has nothing to change)
		if (mid > VC_RIM + 120.0 && w.cols.length > 0) {
			VcUtil.Meter.spend(300);
			boolean any = false;
			int[][] pts = {{1, 1}, {14, 1}, {1, 14}, {14, 14}, {8, 8}};
			for (int[] p : pts) {
				int x = x0 + p[0], z = z0 + p[1];
				int i = x - bx + VC_READ, k = z - bz + VC_READ;
				if (i >= 0 && k >= 0 && i < VC_GW && k < VC_GW && w.cols[k * VC_GW + i] != 0) {
					any = true;
					break;
				}
			}
			if (!any) {
				return 0;
			}
		}
		int y1 = mid < VC_RIM + 110.0 ? 318 : (int) Math.min(s.gy + hf.maxNear(ox, oz) + 48.0, 318.0);
		Ctx ctx = new Ctx(s, hf, w.cols, bx, bz, new Grid(s, x0, z0), y1, VcLandShape.dropsNear(s, ox, oz), x0, z0);
		boolean inner = mid < VC_RIM + 110.0;
		if (inner) {
			Rel[][] m = new Rel[18][18];
			for (int j = 0; j < 18; j++) {
				for (int i = 0; i < 18; i++) {
					m[j][i] = ctx.relief(x0 - 1 + i, z0 - 1 + j);
				}
			}
			ctx.rel = m;
		}
		Blocks b = new Blocks();
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				VcLandShape.colEdit(b, ctx, x, z, inner);
			}
		}
		int runs = 0;
		spare(w, b, ox, oz);
		if (!b.runs.isEmpty()) {
			runs += b.runs.size();
			q.act(t, new Plan.Edit(b));
		}
		if (w.cols.length > 0) {
			Blocks f = new Blocks();
			double far = VcLandShape.fell(f, ctx, x0, z0);
			if (!f.runs.isEmpty()) {
				float tf = due(far + 10.0) + 0.4f;
				spare(w, f, ox, oz);
				if (!f.runs.isEmpty()) {
					runs += f.runs.size();
					q.act(tf, new Plan.Edit(f));
				}
			}
		}
		return runs;
	}

	/** A plate that came down here has its own ground: what was read before it landed says nothing of it. */
	private static void spare(Work w, Blocks b, double ox, double oz) {
		VcLodge l = w.lodge;
		if (l != null && l.near(ox, oz)) {
			VcUtil.Meter.spend(120L * b.runs.size());
			double cx = w.s.cx, cz = w.s.cz;
			b.runs.removeIf(r -> l.covers(r.x() + 0.5 - cx, r.z() + 0.5 - cz));
		}
	}

	/** The chunks past the read and within VC_FAR (x, z, how far their middle is, squared), a row at a time. */
	private static List<double[]> farChunks(int bx, int bz, Shape s) {
		int n = (int) VC_FAR / 16 + 1;
		double near = (VC_READ - 12.0) * (VC_READ - 12.0), far = VC_FAR * VC_FAR;
		VcUtil.Meter.spend(20L * (2L * n + 1) * (2L * n + 1));
		List<double[]> out = new ArrayList<>();
		for (int dz = -n; dz <= n; dz++) {
			for (int dx = -n; dx <= n; dx++) {
				int x = ((bx >> 4) + dx) * 16, z = ((bz >> 4) + dz) * 16;
				double ex = x + 8.0 - s.cx, ez = z + 8.0 - s.cz;
				double r = ex * ex + ez * ez;
				if (r > near && r < far) {
					out.add(new double[] {x, z, r});
				}
			}
		}
		return out;
	}

	/** A chunk past what's read, where the world has it loaded: the odd patch of dust, counted from the ground's height. */
	private static void farChunk(Plan q, Shape s, float t, int x0, int z0) {
		double ox = x0 + 8.0 - s.cx, oz = z0 + 8.0 - s.cz;
		double cover = VcLandShape.dustCover(StrictMath.hypot(ox, oz));
		double[] edge = {at(s, x0, z0), at(s, x0 + 16, z0), at(s, x0, z0 + 16), at(s, x0 + 16, z0 + 16)};
		double lo = 9.0;
		for (double e : edge) {
			lo = Math.min(lo, e);
		}
		double need = (cover - 0.5) / 2.7 + 0.5;
		if (lo - 0.16 > need) {
			return;
		}
		Blocks b = new Blocks();
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				VcUtil.Meter.spend(60);
				double u = (x - x0) / 16.0, v = (z - z0) / 16.0;
				double coarse = (edge[0] * (1.0 - u) + edge[1] * u) * (1.0 - v) + (edge[2] * (1.0 - u) + edge[3] * u) * v;
				double n = coarse + 0.24 * qnoise(x, z, 6.5, s.seed ^ 0xa4) + 0.16 * pick(x * 17 + z * 23, s.seed ^ 0xa5);
				if (n < need) {
					String m = VcLandShape.dustBlock(x, z, s.seed);
					VcLandShape.put(b, x, z, -1, -1, m, "#minecraft:azalea_root_replaceable", true);
					VcLandShape.put(b, x, z, -1, -1, m, "minecraft:water", true);
					VcLandShape.put(b, x, z, 0, 0, "minecraft:air", "minecraft:short_grass", true);
				}
			}
		}
		if (!b.runs.isEmpty()) {
			q.act(t, new Plan.Edit(b));
		}
	}

	private static double at(Shape s, int x, int z) {
		return 0.6 * (0.62 * qnoise(x, z, 52.0, s.seed ^ 0xdb) + 0.38 * qnoise(x, z, 21.0, s.seed ^ 0xdc));
	}

	/** One stage of the land's work: the reads, then the chunks coming due. */
	private static void work(Plan q, Work wk, float now) {
		VcUtil.Meter.reset();
		int bx = q.bx, bz = q.bz;
		if (wk.cols.length == 0) {
			wk.cols = new int[VC_GW * VC_GW];
		}
		if (wk.asked < wk.tags.length && wk.asked - wk.taken < VC_FLIGHT) {
			int part = wk.asked;
			q.act(now, new Plan.Read(wk.tags[part], readColumns(bx, bz, part), VC_BELOW, VC_ABOVE));
			wk.asked++;
		}
		for (int k = 0; k < 2; k++) {
			if (wk.taken < wk.asked && !VcUtil.Meter.full()) {
				Columns.Answer a = Columns.take(wk.tags[wk.taken]);
				if (a != null) {
					takeIn(wk.cols, wk.missing, a, bx, bz);
					wk.taken++;
				}
			}
		}
		// (what the world had not loaded asked again, in lots, while there is time)
		if (wk.taken == wk.tags.length && now < VC_COLLAPSE + 2.0f) {
			if (wk.retryOn) {
				Columns.Answer a = Columns.take(wk.retryTag);
				if (a != null) {
					takeIn(wk.cols, wk.missing, a, bx, bz);
					wk.retryOn = false;
				} else if (now > wk.retrySince + VC_RETRY) {
					// (not answered in time: its chunks back on the list, to be asked again)
					wk.retryOn = false;
					int[] ch = wk.retryChunks;
					wk.retryChunks = new int[0];
					VcUtil.Meter.spend(60L * (ch.length / 2));
					for (int i = 0; i + 1 < ch.length; i += 2) {
						wk.missing.add(ch[i] * 16, ch[i + 1] * 16, bx, bz);
					}
				}
			} else if (!wk.missing.list.isEmpty()) {
				int[] cols = wk.missing.take(wk.cols, bx, bz, 6000);
				// (the chunks asked after, each once: the columns come chunk by chunk)
				int[] ch = new int[cols.length];
				int nc = 0;
				for (int i = 0; i + 1 < cols.length; i += 2) {
					int cx = cols[i] >> 4, cz = cols[i + 1] >> 4;
					if (nc == 0 || ch[nc - 2] != cx || ch[nc - 1] != cz) {
						ch[nc++] = cx;
						ch[nc++] = cz;
					}
				}
				wk.retryChunks = java.util.Arrays.copyOf(ch, nc);
				int tag = Columns.newTag();
				q.act(now, new Plan.Read(tag, cols, VC_BELOW, VC_ABOVE));
				wk.retryTag = tag;
				wk.retrySince = now;
				wk.retryOn = true;
			}
		}
		if (now >= VC_COLLAPSE + 2.0f && !wk.said) {
			wk.said = true;
			if (!wk.missing.list.isEmpty()) {
				dev.orbital.Log.detail(LOG, "supervolcano: {} chunks of the land never loaded", wk.missing.list.size());
			}
		}
		// (which chunks past the read are loaded, once the land's near done)
		if (now >= VC_FAR_ASK && wk.farTag == 0) {
			wk.farTag = Columns.newTag();
			List<double[]> cs = farChunks(bx, bz, wk.s);
			int[] xz = new int[cs.size() * 2];
			for (int i = 0; i < cs.size(); i++) {
				xz[2 * i] = (int) cs.get(i)[0] + 8;
				xz[2 * i + 1] = (int) cs.get(i)[1] + 8;
			}
			VcUtil.Meter.spend(200L * cs.size());
			wk.farXz = xz;
			q.act(now, new Plan.Survey(wk.farTag, xz));
		} else if (wk.farTag != 0 && !wk.farDone && Columns.ground(wk.farTag) != null) {
			int[] g = Columns.ground(wk.farTag);
			DueTable due = new DueTable();
			List<double[]> cs = farChunks(bx, bz, wk.s);
			List<float[]> far = new ArrayList<>();
			for (int i = 0; i < cs.size(); i++) {
				if (i < g.length && g[i] != Integer.MIN_VALUE) {
					far.add(new float[] {due.at(Math.sqrt(cs.get(i)[2]) + 12.0), (float) cs.get(i)[0], (float) cs.get(i)[1]});
				}
			}
			far.sort((a, b) -> Float.compare(a[0], b[0]));
			// (none loaded: nothing to wait for)
			wk.far = far;
			wk.farDone = true;
			VcUtil.Meter.spend(400L * Math.max(far.size(), 1));
		}
		while (!wk.queue.isEmpty() && wk.queue.peekFirst()[0] <= now) {
			wk.queued -= (int) wk.queue.pollFirst()[1];
		}
		while (wk.next < wk.chunks.size() && wk.chunks.get(wk.next)[0] <= now + VC_LEAD && VcUtil.Meter.spent() < VC_TICK && wk.queued < VC_QUEUE) {
			float[] c = wk.chunks.get(wk.next);
			int runs = chunk(q, wk, c[0], (int) c[1], (int) c[2]);
			// (it's let go when due: `chunks` is in that order, and a falling tree's edit a moment after is counted with it)
			wk.queue.addLast(new float[] {c[0], runs});
			wk.queued += runs;
			wk.next++;
		}
		while (wk.farNext < wk.far.size() && wk.far.get(wk.farNext)[0] <= now + VC_LEAD && VcUtil.Meter.spent() < VC_TICK) {
			float[] c = wk.far.get(wk.farNext);
			farChunk(q, wk.s, c[0], (int) c[1], (int) c[2]);
			wk.farNext++;
		}
		boolean more = wk.next < wk.chunks.size() || now < VC_FAR_ASK + 6.0f || wk.farNext < wk.far.size();
		if (more) {
			float nn = now + 0.05f;
			q.later(nn, qq -> work(qq, wk, nn));
		}
	}

	/**
	 * The land's work in the plan: the chunks round it force-loaded, its stages from a little after it fires; the land's
	 * height handed over as it comes (`hf`).
	 */
	public static void plan(Plan p, Laser laser, int seed, VcHf hf, VcLodge lodge) {
		int bx = p.bx, by = p.by, bz = p.bz;
		double cx = bx + 0.5, cz = bz + 0.5;
		double[] point = {cx, by + 1.0, cz};
		List<int[]> load = loadRows(point, VC_LOAD);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		Shape s = new Shape(cx, cz, seed, by + 1);
		p.later(0.2f, q -> {
			Work w = new Work(s, q.bx, q.bz);
			w.hf = hf;
			w.lodge = lodge;
			// (the land asked for once its chunks have had a moment to load)
			q.later(3.0f, qq -> work(qq, w, 3.0f));
		});
		// (what lives there dies as the wall goes over)
		for (int r : new int[] {300, 400, 520}) {
			float t = due((double) r);
			p.at(t, "execute positioned " + RustMath.fmt(cx, 1) + " " + (by + 1) + " " + RustMath.fmt(cz, 1)
					+ " run kill @e[type=!minecraft:player,distance=.." + r + "]");
		}
	}
}
