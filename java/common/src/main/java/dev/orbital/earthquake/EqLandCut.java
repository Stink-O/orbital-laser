package dev.orbital.earthquake;

import dev.orbital.util.RustMath;
import static dev.orbital.earthquake.EqLand.*;
import static dev.orbital.earthquake.EqLandStrata.F_BARE;
import static dev.orbital.earthquake.EqLandStrata.F_KEEP;
import static dev.orbital.earthquake.EqLandStrata.F_MAIN;
import static dev.orbital.earthquake.EqLandStrata.F_ROOT;
import static dev.orbital.earthquake.EqLandStrata.F_SOIL;
import static dev.orbital.earthquake.EqLandStrata.OVER_SOIL;
import static dev.orbital.earthquake.EqLandStrata.RELIEF;
import static dev.orbital.earthquake.EqLandStrata.RELIEF_SIDE;
import static dev.orbital.earthquake.EqLandStrata.ROOT;
import static dev.orbital.earthquake.EqLandStrata.ROOT_WET;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.earthquake.EqLandStrata.Wall;
import dev.orbital.earthquake.EqTrees.EqSlab;
import dev.orbital.earthquake.EqTrees.EqTree;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * The Earthquake land's work over its disc of columns, first half (strike/eq_land.rs's `Work`): its state, the cut and the read.
 * EqLandWork carries on with the land at rest, the trees that fall and the stage itself. A column's index c is
 * (z - z0) * w + (x - x0); the Rust's u8 and u16 fields are ints here.
 */
abstract class EqLandCut {
	/** A growable list of ints. */
	static final class IntList {
		int[] a = new int[16];
		int n;

		void add(int v) {
			if (n == a.length) {
				a = Arrays.copyOf(a, n * 2);
			}
			a[n++] = v;
		}

		int get(int i) {
			return a[i];
		}

		int size() {
			return n;
		}

		boolean isEmpty() {
			return n == 0;
		}
	}

	/** One column of a cut chunk's edit (eq_land.rs's `Item`); `c` its cell, or FAR for the main crack past the zone. */
	record Item(int c, int x, int z, float at, short floor, boolean wall, int k, int ax, int az, boolean main) {}

	static final int FAR = -1;

	/** A survey of a batch of cut chunks' walls, and the chunks' items waiting for it. */
	static final class Survey {
		final int tag;
		List<List<Item>> chunks;

		Survey(int tag, List<List<Item>> chunks) {
			this.tag = tag;
			this.chunks = chunks;
		}
	}

	/** What comes down at the steps' feet after the swap: a chunk's edit, by how far along the main fault it lies. */
	record Post(float along, Blocks e) {}

	/** The read's runs (a block's id << 8 | how many of it up the column), each column's together, in blocks never grown. */
	static final class Runs {
		static final int BITS = 17;
		static final int BLOCK = 1 << BITS;
		final List<int[]> blocks = new ArrayList<>();
		final IntList lens = new IntList();

		/** Where the next column's runs go (its slot): in a new block when the last has no room for `most` more. */
		int start(int most) {
			if (blocks.isEmpty() || lens.a[lens.n - 1] + most > BLOCK) {
				blocks.add(new int[Math.max(BLOCK, most)]);
				lens.add(0);
			}
			int b = blocks.size() - 1;
			return (b << BITS) | lens.a[b];
		}

		void push(int r) {
			if (!blocks.isEmpty()) {
				int b = blocks.size() - 1;
				blocks.get(b)[lens.a[b]++] = r;
			}
		}

		/** The block of slot's runs (null: none). */
		int[] block(int slot, int n) {
			int b = slot >>> BITS, o = slot & (BLOCK - 1);
			if (b >= blocks.size() || o + n > lens.a[b]) {
				return null;
			}
			return blocks.get(b);
		}

		static int off(int slot) {
			return slot & (BLOCK - 1);
		}
	}

	/** A tree that can fall, with its columns as they read once it has fallen. */
	record Col(int x, int z, int base, int[] ids) {}

	record Cand(EqTree t, List<Col> cols, int hs) {}

	/** How far the trees' finding has got. */
	static final class Trees {
		int row, fix;
		double[] from;
		boolean started;
		/** (hs, c, n) of each trunk found. */
		final IntList sitesH = new IntList(), sitesC = new IntList(), sitesN = new IntList();
		int[][] sites;
		boolean sorted;
		int next;
		List<Cand> cands = new ArrayList<>();
		List<EqTree> taken = new ArrayList<>();
		boolean done;

		int count() {
			return sites != null ? sites.length : sitesH.size();
		}
	}

	final EqPlates pl;
	final int np;
	final int cx, cz, r, x0, z0, w;
	final int[][] offs;
	final boolean[] moved;
	final EqLandStrata strata;
	final double[] walkAt;
	int[] plate;
	final int[] cutk;
	final short[] cutf;
	float[] cat;
	final HashMap<Integer, Wall> walls = new HashMap<>();
	/** The columns of a trunk's ledge not lined yet: how much of their lining's top each is to keep (`ledge`). */
	final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap roots = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
	/**
	 * The faults' own columns a bit each (a row of the square `cbw` words, the last spare): never those cut with them because they
	 * stood thin between two cuts (`closeThin`).
	 */
	int[] cbits = new int[0];
	int cbw;
	// the cut
	final int a0, b0, cn;
	final boolean[] cdone;
	final int[] halfw;
	final int[] ccount;
	IntList later = new IntList();
	int laterDone;
	boolean said0, said1;
	char[] cdist;
	final ArrayDeque<Integer> cq = new ArrayDeque<>();
	int[] corderK;
	float[] corderAt;
	int cnext;
	IntList cpend = new IntList();
	final ArrayDeque<Survey> surveys = new ArrayDeque<>();
	final List<EqPlates.CrackChunk> far;
	int farNext;
	boolean cutBuilt;
	// the read
	final short[] base;
	final int[] hi, gnd, slot, nrun;
	final Runs rle = new Runs();
	/** The read's parts: rows from and to, and whether of the trees' disc (1) or the rest (0). */
	final List<int[]> parts = new ArrayList<>();
	final int treeParts, treeR;
	final int[] tags;
	int asked, taken;
	Columns.Answer taking;
	int takingFrom;
	IntList missing = new IntList();
	Integer retry;
	float retrySince, retryAt;
	boolean readDone;
	// the rest
	int[] win;
	short[] top;
	int[] scree;
	int decided, gaps, screeN, marked;
	boolean canyonDone;
	boolean[] marks;
	int[] chunksA, chunksB;
	float[] chunksT;
	int next;
	List<Fall> falls = new ArrayList<>();
	List<int[]> flows = new ArrayList<>();
	List<int[]> breaches = new ArrayList<>();
	/**
	 * The port's own: every place water was sealed beside a cut with a block that draws nothing ({x, z, y0, y1}: the lining's rims, and
	 * those a moved plate carried; not the lava lake's floor and seals in the trench, which stay as Horizon has them), and every place water stands over a drop ({x, y, z}: what `flows` picks from, all of them). Once
	 * the land is at rest the seals left are turned to rock and the water over a drop set flowing (EqLand.afterwards): left as they
	 * were, they stood after the strike as walls of water (the barrier draws nothing, and a still source draws its face to the air).
	 */
	List<int[]> seals = new ArrayList<>();
	List<int[]> stillEdges = new ArrayList<>();
	List<Post> post = new ArrayList<>();
	long cap = STAGE;
	long chunkCost = 2_500_000;
	final int[] sent = new int[1];
	Trees trees = new Trees();
	final List<Boolean> plainLog = new ArrayList<>();
	final int[] lakek;
	List<EqSlab> slabs = new ArrayList<>();
	List<EqSlab> slabCands = new ArrayList<>();
	/**
	 * Each found block's columns (`bayColumns`; a slab's: none), worked out with the finding, a stage before the cut begins: the stage
	 * that settles them shares its tick with the cut and the world's answer.
	 */
	List<List<int[]>> slabCols = new ArrayList<>();
	Integer slabTag;
	boolean slabsSettled;
	/** Whether the eruption has been told of the blocks (EqErupt.calveWords). */
	boolean calveSaid;
	float slabsAsked;
	/**
	 * The blocks' columns, by chunk: each cut with the main fault's trench though no trench's (`bayMark`): where ({x, z}), and when
	 * the crack reaches its block. And those cut so (none of the trench's own): the walls beside them are lined as a step's are, not
	 * as the main fault's (`cutItems`).
	 */
	final java.util.LinkedHashMap<Long, List<float[]>> bayCols = new java.util.LinkedHashMap<>();
	final it.unimi.dsi.fastutil.longs.LongOpenHashSet baySet = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	/** Where the blocks' columns come to rest with their plate: the canyon there, though it be another fault's cut. */
	final it.unimi.dsi.fastutil.longs.LongOpenHashSet bayRest = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	/** A rubble gap's column under the lower side's water: that water's top block's height at rest. */
	final HashMap<Integer, Short> gapWet = new HashMap<>();
	/** The lip's blocks thrown up as the crack passes: how many so far, and those waiting to be given (when, the commands). */
	int debrisN;
	final List<Object[]> debris = new ArrayList<>();
	/** The falls given to the pass so far, those waiting to be given, and the box they lie in (x0, z0, x1, z1). */
	int fallsN;
	final List<float[]> fallsNew = new ArrayList<>();
	final float[] fallsBox = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
	/**
	 * A column of each new fall's water; and the reads of them asked for their water's tints, not in yet: {the query, the first fall
	 * of it, each fall's ends}.
	 */
	IntList fallsCols = new IntList();
	final List<Object[]> fallsTints = new ArrayList<>();
	/** How many of the answers have been logged. */
	int fallsSaid;
	/** The lake's level (Integer.MIN_VALUE: none). */
	final int lake;
	int biomeNext;
	boolean slabsSaid;

	EqLandCut(EqPlates pl, double[] me) {
		this.pl = pl;
		this.np = EqPlates.EQ_PLATES;
		offs = new int[np][];
		moved = new boolean[np];
		double maxh = 0.0;
		for (int i = 0; i < np; i++) {
			offs[i] = pl.offset(i);
			moved[i] = !EqPlates.isZero(offs[i]);
			maxh = Math.max(maxh, Math.sqrt((double) (offs[i][0] * offs[i][0] + offs[i][2] * offs[i][2])));
		}
		double[] zone = pl.zone();
		cx = pl.block[0];
		cz = pl.block[2];
		r = (int) Math.ceil(zone[2] + EqUtil.hypot64((double) ((int) zone[0] - cx), (double) ((int) zone[1] - cz)) + maxh) + 3;
		w = 2 * r + 1;
		int n = w * w;
		// (first the disc round the target the trees that fall are looked for in, then the rest of the rows from the target's out)
		treeR = Math.min((int) EqTrees.EQ_TREE_REACH + TREE_ROOM, r);
		int from = -treeR, cols = 0;
		for (int dz = -treeR; dz <= treeR; dz++) {
			int row = 2 * half(treeR, dz) + 1;
			if (cols + row > PART) {
				parts.add(new int[] {from, dz - 1, 1});
				from = dz;
				cols = 0;
			}
			cols += row;
		}
		parts.add(new int[] {from, treeR, 1});
		treeParts = parts.size();
		from = -r;
		cols = 0;
		for (int dz = -r; dz <= r; dz++) {
			int row = 2 * half(r, dz) + 1;
			if (cols + row > PART) {
				parts.add(new int[] {from, dz - 1, 0});
				from = dz;
				cols = 0;
			}
			cols += row;
		}
		parts.add(new int[] {from, r, 0});
		parts.subList(treeParts, parts.size()).sort((p, q) -> Integer.compare(partKey(p), partKey(q)));
		tags = new int[parts.size()];
		for (int i = 0; i < tags.length; i++) {
			tags[i] = Columns.newTag();
		}
		walkAt = me == null ? null : new double[] {me[0], me[2]};
		x0 = cx - r;
		z0 = cz - r;
		a0 = x0 >> 4;
		b0 = z0 >> 4;
		cn = ((x0 + w - 1) >> 4) - (x0 >> 4) + 1;
		strata = new EqLandStrata(pl.seed, pl.fdir);
		// (the beds' dip measured from the target, not the world's origin)
		strata.origin = new int[] {pl.block[0], pl.block[2]};
		plate = new int[n];
		Arrays.fill(plate, P_UNSET);
		cutk = new int[n];
		cutf = new short[n];
		Arrays.fill(cutf, NOT);
		cat = new float[n];
		cdone = new boolean[cn * cn];
		halfw = new int[2 * r + 1];
		for (int dz = -r; dz <= r; dz++) {
			halfw[dz + r] = half(r, dz);
		}
		ccount = new int[cn * cn];
		far = pl.crackChunks();
		base = new short[n];
		Arrays.fill(base, NOT);
		hi = new int[n];
		gnd = new int[n];
		slot = new int[n];
		Arrays.fill(slot, -1);
		nrun = new int[n];
		lakek = new int[n];
		lake = pl.lake();
		// (the cut's chunks in the order the crack can first reach them or a chunk beside them)
		float pad = slack() * 8.0f * SQRT_2 + 1.0f;
		float[] soon = new float[cn * cn];
		Arrays.fill(soon, Float.MAX_VALUE);
		for (int k = 0; k < cn * cn; k++) {
			int a = a0 + k % cn, b = b0 + k / cn;
			if (chunkDist(a, b) > (double) r) {
				cdone[k] = true;
				continue;
			}
			EqUtil.Meter.spend(CRACK_NEAR);
			soon[k] = pl.crackSoonest((float) (a * 16 + 8 - pl.block[0]), (float) (b * 16 + 8 - pl.block[2]), pad);
		}
		List<float[]> order = new ArrayList<>();
		for (int k = 0; k < cn * cn; k++) {
			if (soon[k] == Float.MAX_VALUE) {
				continue;
			}
			int i = k % cn, j = k / cn;
			float at = Float.MAX_VALUE;
			for (int dj = -1; dj <= 1; dj++) {
				for (int di = -1; di <= 1; di++) {
					int u = i + di, v = j + dj;
					if (u >= 0 && v >= 0 && u < cn && v < cn) {
						at = Math.min(at, soon[v * cn + u]);
					}
				}
			}
			order.add(new float[] {k, at});
		}
		order.sort((p, q) -> EqUtil.cmp(p[1], q[1]));
		corderK = new int[order.size()];
		corderAt = new float[order.size()];
		for (int i = 0; i < order.size(); i++) {
			corderK[i] = (int) order.get(i)[0];
			corderAt[i] = order.get(i)[1];
		}
	}

	private static int partKey(int[] p) {
		return p[0] <= 0 && p[1] >= 0 ? 0 : Math.min(Math.abs(p[0]), Math.abs(p[1]));
	}

	static float slack() {
		return SLACK;
	}

	static void countedEval() {
		EqUtil.Meter.spend(EVAL);
	}

	/** A row's half width in the disc, `dz` from the middle. */
	static int half(int r, int dz) {
		return (int) Math.floor(Math.sqrt(Math.max((double) (r * r - dz * dz), 0.0)));
	}

	int idx(int x, int z) {
		int i = x - x0, k = z - z0;
		return i >= 0 && k >= 0 && i < w && k < w ? k * w + i : -1;
	}

	int xOf(int c) {
		return x0 + c % w;
	}

	int zOf(int c) {
		return z0 + c / w;
	}

	boolean inDisc(int x, int z) {
		int dz = z - cz;
		return Math.abs(dz) <= r && halfw[dz + r] >= Math.abs(x - cx);
	}

	/** How far chunk (a, b)'s nearest column is from the target. */
	double chunkDist(int a, int b) {
		return EqUtil.hypot64(fd(cx, a * 16, 15), fd(cz, b * 16, 15));
	}

	private static double fd(int c, int lo, int span) {
		return Math.max(Math.max(lo - c, c - (lo + span)), 0);
	}

	int[] partColumns(int p) {
		int a = parts.get(p)[0], b = parts.get(p)[1];
		boolean tr = parts.get(p)[2] != 0;
		IntList out = new IntList();
		for (int dz = a; dz <= b; dz++) {
			int h = half(r, dz);
			// (the row's share of the trees' disc: none past it)
			int k = Math.abs(dz) <= treeR ? Math.min(half(treeR, dz), h) : -1;
			if (tr) {
				for (int dx = -k; dx <= k; dx++) {
					out.add(cx + dx);
					out.add(cz + dz);
				}
			} else if (k < 0) {
				for (int dx = -h; dx <= h; dx++) {
					out.add(cx + dx);
					out.add(cz + dz);
				}
			} else {
				for (int dx = -h; dx < -k; dx++) {
					out.add(cx + dx);
					out.add(cz + dz);
				}
				for (int dx = k + 1; dx <= h; dx++) {
					out.add(cx + dx);
					out.add(cz + dz);
				}
			}
		}
		return Arrays.copyOf(out.a, out.n);
	}

	// ---- the cut ------------------------------------------------------------------------------------------------------------------

	private void count(int x, int z) {
		int k = ((z >> 4) - b0) * cn + ((x >> 4) - a0);
		ccount[k] = Math.min(ccount[k] + 1, 0xFFFF);
	}

	/** The plates over the block of s x s columns from (x0, z0), and its cut columns (a quadtree on `whereAt`'s distance). */
	void eval(int bx0, int bz0, int s) {
		int bx = pl.block[0], bz = pl.block[2];
		if (s == 1) {
			int c = idx(bx0, bz0);
			if (c < 0 || !inDisc(bx0, bz0)) {
				return;
			}
			countedEval();
			EqPlates.Fault f = pl.faultAt(bx0, bz0);
			if (f != null) {
				plate[c] = P_CUT;
				cutk[c] = f.crack() ? 3 : f.main() ? 2 : 1;
				cutf[c] = (short) Math.max(-63, Math.min(300, f.floor()));
				if (!f.crack()) {
					cbitSet(c);
				}
				cat[c] = f.at();
				if (!f.crack() && pl.trenchNear((float) (bx0 - bx) + 0.5f, (float) (bz0 - bz) + 0.5f, 12.0f, 5.0f)) {
					EqUtil.Meter.spend(LAKE_COL);
					lakek[c] = pl.lakeAt(bx0, bz0, f.main());
				}
				if (!f.crack()) {
					count(bx0, bz0);
				}
			} else {
				plate[c] = P_LATER;
				later.add(c);
			}
			return;
		}
		// (a block wholly outside the disc: nothing)
		if (EqUtil.hypot64(fd(cx, bx0, s - 1), fd(cz, bz0, s - 1)) > (double) r) {
			return;
		}
		countedEval();
		float h = (float) s * 0.5f;
		float mx = (float) (bx0 - bx) + h, mz = (float) (bz0 - bz) + h;
		EqPlates.Where wh = pl.whereAt(mx, mz);
		int p = wh.plate();
		float e = wh.edge();
		float pad = slack() * (h - 0.5f) * SQRT_2 + 0.1f;
		boolean crack = false;
		if (p < 0) {
			EqUtil.Meter.spend(CRACK_NEAR);
			crack = pl.crackNear(mx, mz, pad);
		}
		float ht = (h - 0.5f) * SQRT_2 + 0.1f;
		boolean trench = false;
		if (e <= 2.0f * (EqPlates.EQ_WIDE + pad + ht) + 4.0f) {
			EqUtil.Meter.spend(TRENCH_LOOK);
			trench = pl.trenchNear(mx, mz, pad, ht);
		}
		if (trench && s <= 4) {
			float at = pl.trenchInside(mx, mz, ht);
			if (!Float.isNaN(at)) {
				EqUtil.Meter.spend(60L * (s * s));
				short floor = (short) EqPlates.EQ_CUT_MAIN_Y;
				for (int z = bz0; z < bz0 + s; z++) {
					for (int x = bx0; x < bx0 + s; x++) {
						int c = idx(x, z);
						if (inDisc(x, z) && c >= 0) {
							plate[c] = P_CUT;
							cutk[c] = 2;
							cbitSet(c);
							cutf[c] = floor;
							cat[c] = at;
							lakek[c] = 2;
							count(x, z);
						}
					}
				}
				return;
			}
		}
		if (e > EqPlates.EQ_CUT_HALF + pad && !crack && !trench) {
			int pv = p < 0 ? P_FIXED : p;
			for (int z = bz0; z < bz0 + s; z++) {
				for (int x = bx0; x < bx0 + s; x++) {
					int c = idx(x, z);
					if (inDisc(x, z) && c >= 0) {
						plate[c] = pv;
					}
				}
			}
			EqUtil.Meter.spend(80L * (s * s));
			return;
		}
		int q = s / 2;
		eval(bx0, bz0, q);
		eval(bx0 + q, bz0, q);
		eval(bx0, bz0 + q, q);
		eval(bx0 + q, bz0 + q, q);
	}

	/** A fault's own column marked in the bit map. */
	void cbitSet(int c) {
		if (cbits.length == 0) {
			cbw = (w + 31) / 32 + 1;
			cbits = new int[cbw * w];
			EqUtil.Meter.spend((long) cbits.length * 2);
		}
		int i = c % w, k = c / w;
		cbits[k * cbw + (i >> 5)] |= 1 << (i & 31);
	}

	/** The faults' own columns of row z from x on, 32 of them, the lowest bit x's. */
	int cbitsRow(int x, int z) {
		int i = x - x0, k = z - z0;
		if (cbits.length == 0 || k < 0 || k >= w || i <= -32 || i >= w) {
			return 0;
		}
		if (i < 0) {
			return cbits[k * cbw] << -i;
		}
		int at = k * cbw + (i >> 5), sh = i & 31;
		return sh == 0 ? cbits[at] : cbits[at] >>> sh | cbits[at + 1] << (32 - sh);
	}

	/**
	 * Land a column or a few wide left between two cuts (where one fault meets another, or two run side by side) is cut with them
	 * (`close_thin`): it would stand in the open cut as a pillar or a sheet of the wall's rock. Over chunk k and RELIEF round it (what
	 * `cutItems` looks at), each column by the faults' own columns alone, never by one closed here, so every chunk finds the same
	 * whichever is worked out first. It takes the main fault's kind only between two of its columns (else another fault's, a sill
	 * where either side holds the lake), and opens with the sooner side.
	 */
	void closeThin(int k) {
		int i = k % cn, j = k / cn;
		boolean near = false;
		for (int dj = -1; dj <= 1 && !near; dj++) {
			for (int di = -1; di <= 1; di++) {
				int u = i + di, v = j + dj;
				if (u >= 0 && v >= 0 && u < cn && v < cn && ccount[v * cn + u] > 0) {
					near = true;
					break;
				}
			}
		}
		if (!near) {
			return;
		}
		final int M = RELIEF + THIN;
		final int W = 16 + 2 * M;
		int wx0 = (a0 + i) * 16 - M, wz0 = (b0 + j) * 16 - M;
		// (the faults' own columns over the window, a bit each)
		long[] rows = new long[W];
		for (int r = 0; r < W; r++) {
			rows[r] = (cbitsRow(wx0, wz0 + r) & 0xFFFF_FFFFL) | (cbitsRow(wx0 + 32, wz0 + r) & 0xFFFF_FFFFL) << 32;
		}
		// (no column's, with one on each side of it along the line and THIN or less between those two: along x, along z)
		long inner = (-1L << THIN) & (-1L >>> (64 - W + THIN));
		long[] cand = new long[W];
		long any = 0;
		for (int r = THIN; r < W - THIN; r++) {
			long m = rows[r];
			long x = 0, z = 0, right = 0, below = 0;
			// (one `a` before it and one within THIN + 1 - a after it, the nearer ones first)
			for (int a = THIN; a >= 1; a--) {
				int b = THIN + 1 - a;
				right |= m >>> b;
				below |= rows[r + b];
				x |= m << a & right;
				z |= rows[r - a] & below;
			}
			cand[r] = ~m & (x | z) & inner;
			any |= cand[r];
		}
		EqUtil.Meter.spend(6_000);
		if (any == 0) {
			return;
		}
		List<Object[]> found = new ArrayList<>();
		for (int r = THIN; r < W - THIN; r++) {
			long t = cand[r];
			while (t != 0) {
				int q = Long.numberOfTrailingZeros(t);
				t &= t - 1;
				int c = idx(wx0 + q, wz0 + r);
				if (c < 0 || cutk[c] != 0 || plate[c] == P_UNSET) {
					continue;
				}
				int[] sides = {-1, -1, -1, -1};
				int[][] ways = {{1, 0}, {0, 1}};
				for (int sd = 0; sd < 2; sd++) {
					int dx = ways[sd][0], dz = ways[sd][1];
					int n1 = thinSide(rows, r, q, dx, dz), n2 = thinSide(rows, r, q, -dx, -dz);
					if (n1 > 0 && n2 > 0 && n1 + n2 - 1 <= THIN) {
						sides[sd * 2] = (wz0 + r + dz * n1 - z0) * w + wx0 + q + dx * n1 - x0;
						sides[sd * 2 + 1] = (wz0 + r - dz * n2 - z0) * w + wx0 + q - dx * n2 - x0;
					}
				}
				boolean main = true;
				for (int n : sides) {
					if (n >= 0 && cutk[n] != 2) {
						main = false;
					}
				}
				int floor = Integer.MAX_VALUE;
				float at = Float.MAX_VALUE;
				int lakeMin = Integer.MAX_VALUE, lakeMax = Integer.MIN_VALUE;
				for (int n : sides) {
					if (n < 0) {
						continue;
					}
					if (main || cutk[n] == 1) {
						floor = Math.min(floor, cutf[n]);
					}
					at = Math.min(at, cat[n]);
					int lk = lakek[n] & ~LINED;
					lakeMin = Math.min(lakeMin, lk);
					lakeMax = Math.max(lakeMax, lk);
				}
				int lk = main ? (lakeMin == Integer.MAX_VALUE ? 0 : lakeMin) : Math.min(lakeMax == Integer.MIN_VALUE ? 0 : lakeMax, 1);
				found.add(new Object[] {c, main ? 2 : 1, (short) (floor == Integer.MAX_VALUE ? NOT : floor), at, lk});
			}
		}
		EqUtil.Meter.spend(500L * found.size());
		for (Object[] fd : found) {
			int c = (Integer) fd[0];
			plate[c] = P_CUT;
			cutk[c] = (Integer) fd[1];
			cutf[c] = (Short) fd[2];
			cat[c] = (Float) fd[3];
			lakek[c] = (Integer) fd[4];
			int x = xOf(c), z = zOf(c);
			int u = (x >> 4) - a0, v = (z >> 4) - b0;
			if (u >= 0 && v >= 0 && u < cn && v < cn) {
				int n = v * cn + u;
				ccount[n] = Math.min(ccount[n] + 1, 0xFFFF);
			}
		}
	}

	/** How far from window column (q, r) the first of the faults' own columns lies the way (dx, dz), within THIN (0: none). */
	private static int thinSide(long[] rows, int r, int q, int dx, int dz) {
		for (int n = 1; n <= THIN; n++) {
			if ((rows[r + dz * n] >>> (q + dx * n) & 1L) != 0) {
				return n;
			}
		}
		return 0;
	}

	/** Column c's wall: when the crack reaches the first cut column beside it and the lowest floor of those (null: none). */
	float[] wallOf(int c) {
		if (cutk[c] != 0 || plate[c] == P_UNSET) {
			return null;
		}
		int x = xOf(c), z = zOf(c);
		float[] out = null;
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				int n = idx(x + dx, z + dz);
				if (n >= 0 && (cutk[n] == 1 || cutk[n] == 2)) {
					if (out == null) {
						out = new float[] {cat[n], cutf[n]};
					} else {
						out = new float[] {Math.min(out[0], cat[n]), Math.min(out[1], cutf[n])};
					}
				}
			}
		}
		return out;
	}

	/** Cut chunk k's columns: its cut columns and the columns within RELIEF of one. */
	List<Item> cutItems(int k) {
		int i = k % cn, j = k / cn;
		int a = a0 + i, b = b0 + j;
		List<Item> out = new ArrayList<>();
		boolean near = false;
		for (int dj = -1; dj <= 1 && !near; dj++) {
			for (int di = -1; di <= 1; di++) {
				int u = i + di, v = j + dj;
				if (u >= 0 && v >= 0 && u < cn && v < cn && ccount[v * cn + u] > 0) {
					near = true;
					break;
				}
			}
		}
		EqUtil.Meter.spend(2_000);
		if (!near) {
			return out;
		}
		final int W = 16 + 2 * RELIEF;
		final int NONE = Byte.MAX_VALUE;
		int[][][] row = new int[2][W][16];
		for (int[][] m : row) {
			for (int[] l : m) {
				Arrays.fill(l, NONE);
			}
		}
		// (a block of the low side's columns near: no main fault's to the walls beside them)
		boolean bays = bayBy(a, b, RELIEF);
		boolean[] any = new boolean[2];
		int[] line = new int[W];
		int[] left = new int[W], right = new int[W];
		for (int rr = 0; rr < W; rr++) {
			int z = b * 16 - RELIEF + rr;
			for (int q = 0; q < W; q++) {
				int x = a * 16 - RELIEF + q;
				int c = idx(x, z);
				line[q] = c < 0 ? 0 : (cutk[c] == 1 || cutk[c] == 2) ? (bays && baySet.contains(RustMath.key(x, z)) ? 1 : cutk[c]) : 0;
			}
			for (int m = 0; m < 2; m++) {
				int want = m + 1;
				int last = Integer.MIN_VALUE / 2;
				for (int q = 0; q < W; q++) {
					if (line[q] >= want) {
						last = q;
					}
					left[q] = q - last;
				}
				last = Integer.MAX_VALUE / 2;
				for (int q = W - 1; q >= 0; q--) {
					if (line[q] >= want) {
						last = q;
					}
					right[q] = last - q;
				}
				for (int ix = 0; ix < 16; ix++) {
					int q = ix + RELIEF;
					int l = left[q], rt = right[q];
					int d = l <= rt ? -l : rt;
					if (Math.abs(d) <= RELIEF) {
						row[m][rr][ix] = d;
						any[m] = true;
					}
				}
			}
		}
		EqUtil.Meter.spend((long) W * W * (bays ? 130 : 30));
		for (int z = b * 16; z < b * 16 + 16; z++) {
			for (int x = a * 16; x < a * 16 + 16; x++) {
				int c = idx(x, z);
				if (c < 0) {
					continue;
				}
				EqUtil.Meter.spend(4 * PASS_COL);
				if (cutk[c] == 1 || cutk[c] == 2) {
					out.add(new Item(c, x, z, cat[c], cutf[c], false, 0, 0, 0, cutk[c] == 2));
					continue;
				}
				if (cutk[c] != 0 || plate[c] == P_UNSET) {
					continue;
				}
				int ix = x - a * 16, iz = z - b * 16;
				EqUtil.Meter.spend(600);
				int[] best = any[1] ? near(row, 1, ix, iz) : null;
				if (best == null) {
					int[] b0b = near(row, 0, ix, iz);
					if (b0b != null && b0b[0] <= RELIEF_SIDE) {
						best = b0b;
					}
				}
				if (best == null) {
					continue;
				}
				int d = best[0], dx = best[2], dz = best[3];
				int n = idx(x + dx, z + dz);
				float at = cat[n];
				short floor = cutf[n];
				// (beside a cut: lined from the deepest floor round it, in place as soon as the first is opened)
				float[] wo = wallOf(c);
				if (wo != null) {
					at = Math.min(at, wo[0]);
					floor = (short) Math.min(floor, (int) wo[1]);
				}
				boolean main = cutk[n] == 2 && !(bays && baySet.contains(RustMath.key(x + dx, z + dz)));
				out.add(new Item(c, x, z, at, floor, true, d, dx, dz, main));
			}
		}
		return out;
	}

	/** The nearest cut column, Chebyshev, the straighter of equals: {key0, key1, dx, dz} or null. */
	private static int[] near(int[][][] row, int m, int ix, int iz) {
		int[] best = null;
		for (int dz = -RELIEF; dz <= RELIEF; dz++) {
			int dx = row[m][iz + RELIEF + dz][ix];
			if (dx == Byte.MAX_VALUE) {
				continue;
			}
			int k0 = Math.max(Math.abs(dx), Math.abs(dz)), k1 = Math.abs(dx) + Math.abs(dz);
			if (best == null || k0 < best[0] || (k0 == best[0] && k1 < best[1])) {
				best = new int[] {k0, k1, dx, dz};
			}
		}
		return best;
	}

	/** Whether every chunk round cut chunk k is worked out. */
	boolean cutReady(int k) {
		int i = k % cn, j = k / cn;
		for (int dj = -1; dj <= 1; dj++) {
			for (int di = -1; di <= 1; di++) {
				int u = i + di, v = j + dj;
				if (!(u < 0 || v < 0 || u >= cn || v >= cn || cdone[v * cn + u])) {
					return false;
				}
			}
		}
		return true;
	}

	/** A wall's ground, as the world answered it, for its lining: {ground, wet, trunk 0/1}, null for none. */
	int[] wallGround(int x, int z) {
		int g = EqLandGround.at(x, z);
		if (g == Integer.MIN_VALUE) {
			return null;
		}
		int low = Integer.MAX_VALUE;
		for (int[] d : FOUR) {
			int n = idx(x + d[0], z + d[1]);
			if (n >= 0 && cutk[n] == 0) {
				int h = EqLandGround.at(x + d[0], z + d[1]);
				if (h != Integer.MIN_VALUE) {
					low = Math.min(low, h);
				}
			}
		}
		int wt = EqLandGround.water(x, z);
		int wet = Math.max(wt == Integer.MIN_VALUE ? 0 : wt, 0);
		boolean trunk = low < Integer.MAX_VALUE && g > low + 3;
		return new int[] {trunk ? low + 3 : g, wet, trunk ? 1 : 0};
	}

	static final int[][] FOUR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** Under each chunk that sinks BIOME_SINK or more the land's own biome is put (`fillbiome`), a few chunks a tick. */
	void biomeStage(Plan q, float now) {
		int made = 0, seen = 0;
		while (biomeNext < cn * cn && made < BIOME_CHUNKS && seen < 40) {
			int k = biomeNext;
			biomeNext += 1;
			seen += 1;
			EqUtil.Meter.spend(30_000);
			int a = a0 + k % cn, b = b0 + k / cn;
			int sink = 0;
			double lo = Double.MAX_VALUE, hiH = -Double.MAX_VALUE;
			for (int[] d : new int[][] {{8, 8}, {1, 1}, {14, 1}, {1, 14}, {14, 14}}) {
				int x = a * 16 + d[0], z = b * 16 + d[1];
				int i = pl.column(x, z);
				if (i >= 0) {
					sink = Math.max(sink, -offs[i][1]);
				}
				double g = EqGround.height((double) x + 0.5, (double) z + 0.5);
				if (Double.isNaN(g)) {
					// (the land's heights never answered: left as it is)
					biomeNext = Integer.MAX_VALUE;
					return;
				}
				lo = Math.min(lo, g);
				hiH = Math.max(hiH, g);
			}
			if (sink < BIOME_SINK) {
				continue;
			}
			made += 1;
			EqUtil.Meter.spend(4_000L * BIOMES.length);
			int bx = a * 16, bz = b * 16;
			int y0 = Math.max((int) lo - sink - 24, -64), y1 = (int) lo - 6, py = Math.min((int) hiH + 10, 319);
			for (String name : BIOMES) {
				q.at(now, "execute if biome " + (bx + 8) + " " + py + " " + (bz + 8) + " minecraft:" + name + " run fillbiome " + bx + " " + y0 + " " + bz
						+ " " + (bx + 15) + " " + y1 + " " + (bz + 15) + " minecraft:" + name);
			}
		}
	}

	private static boolean dry(int x, int z) {
		int wt = EqLandGround.water(x, z);
		return EqLandGround.at(x, z) != Integer.MIN_VALUE && (wt == Integer.MIN_VALUE ? 0 : wt) <= 0;
	}

	/**
	 * Which of the slabs found come away (`settle_slabs`): only those whose every column stands dry. Water standing over a slab's
	 * land would be turned with it, and drawn stretched between the slab and the water round it. Asked of the world as the strike
	 * fires (`slabTag`); decided once the answer is in, or, `force`, without it (no answer yet: none come away). A block of the low
	 * side comes away only where no water is found round it either (`bayAsked`), its land stands BAY_LEAST over its foot, and the
	 * player did not stand within BAY_ME of it as it fired; those that do go one after another once the plates are still (BAY_GO).
	 * The slabs are given to the warp only then, and the blocks' columns cut with the trench (`bayMark`): no chunk's cut is found
	 * before (`cutReadyItems`).
	 */
	void settleSlabs(boolean force) {
		if (slabsSettled) {
			return;
		}
		boolean ready = slabTag == null || EqLandGround.ready(slabTag);
		if (!ready && !force) {
			return;
		}
		List<EqSlab> cands = slabCands;
		slabCands = new ArrayList<>();
		List<List<int[]>> cols = slabCols;
		slabCols = new ArrayList<>();
		int n = cands.size();
		EqUtil.Meter.spend(2_000L * n);
		int[] me = walkAt == null ? null : new int[] {(int) Math.floor(walkAt[0]), (int) Math.floor(walkAt[1])};
		int bays = 0, small = 0;
		// (the blocks found; those left where the land is wet, low or not loaded, and by the player)
		int[] left = new int[3];
		List<EqSlab> kept = new ArrayList<>();
		for (int k = 0; ready && k < n; k++) {
			EqSlab sl = cands.get(k);
			if (!sl.isBay()) {
				if (small < SLABS_SMALL) {
					boolean dry = true;
					for (int x = sl.lo()[0]; x <= sl.hi()[0] && dry; x++) {
						for (int z = sl.lo()[1]; z <= sl.hi()[1]; z++) {
							if (!dry(x, z)) {
								dry = false;
								break;
							}
						}
					}
					if (dry) {
						small += 1;
						kept.add(sl);
					}
				}
				continue;
			}
			int[] asked = EqLand.bayAsked(sl);
			EqUtil.Meter.spend(400L * (asked.length / 2));
			boolean stands = true;
			for (int q = 0; q < asked.length && stands; q += 2) {
				int x = asked[q], z = asked[q + 1];
				stands = dry(x, z) && (sl.piece(x, z) < 0 || EqLandGround.at(x, z) >= sl.yb() + BAY_LEAST);
			}
			boolean clear = me == null || me[0] < sl.lo()[0] - BAY_ME || me[0] > sl.hi()[0] + BAY_ME || me[1] < sl.lo()[1] - BAY_ME || me[1] > sl.hi()[1] + BAY_ME;
			left[0] += 1;
			left[1] += stands ? 0 : 1;
			left[2] += stands && !clear ? 1 : 0;
			if (bays == EqTrees.EQ_BAYS || !stands || !clear) {
				continue;
			}
			// (when it goes; how far the lava stands over its foot by then, its plate sunk)
			sl = sl.withT0(EqPlates.EQ_STILL + BAY_GO[bays]);
			EqTrees.EqBay bay = sl.bay();
			int lava = (int) RustMath.clampF(RustMath.roundF((-pl.disp(sl.plate(), sl.t0() + 0.5f)[1] - 2.0f) * 0.5f), 0.0f, 31.0f);
			sl = sl.withFall(bay.with(bay.rows(), lava).pack());
			bays += 1;
			kept.add(sl);
			// (its columns: cut with the trench, in the chunks worked out already below, in the rest as each is)
			float at = EqLand.bayTime(pl, sl);
			int[] o = offs[sl.plate()];
			List<int[]> mine = k < cols.size() ? cols.get(k) : List.of();
			EqUtil.Meter.spend(500L * mine.size());
			for (int[] c : mine) {
				bayCols.computeIfAbsent(EqLand.chunkKey(c[0] >> 4, c[1] >> 4), kk -> new ArrayList<>()).add(new float[] {c[0], c[1], at});
				bayRest.add(RustMath.key(c[0] + o[0], c[1] + o[2]));
			}
		}
		// (how many of each one's layers have a seam over them: those wholly under its land, the lowest of it)
		for (int i = 0; i < kept.size(); i++) {
			EqSlab sl = kept.get(i);
			if (sl.isBay()) {
				continue;
			}
			int low = Integer.MAX_VALUE;
			for (int x = sl.lo()[0]; x <= sl.hi()[0]; x++) {
				for (int z = sl.lo()[1]; z <= sl.hi()[1]; z++) {
					int g = EqLandGround.at(x, z);
					if (g != Integer.MIN_VALUE) {
						low = Math.min(low, g);
					}
				}
			}
			if (low == Integer.MAX_VALUE) {
				low = sl.yb();
			}
			kept.set(i, sl.withFall((float) Math.max(0, Math.min(12, (low - 8 - sl.yb()) / EqTrees.EQ_SLAB_LAYER))));
		}
		slabs = kept;
		for (long key : new ArrayList<>(bayCols.keySet())) {
			int a = (int) (key >> 32), b = (int) key;
			int i = a - a0, j = b - b0;
			if (i >= 0 && j >= 0 && i < cn && j < cn && cdone[j * cn + i]) {
				bayMark(a, b);
			}
		}
		slabsSettled = true;
		EqTrees.publishSlabs(slabs, new int[] {pl.block[0], pl.block[1] + 1, pl.block[2]});
		StringBuilder sb = new StringBuilder(), bb = new StringBuilder();
		int smalls = 0;
		for (EqSlab s : slabs) {
			if (s.isBay()) {
				EqTrees.EqBay bay = s.bay();
				bb.append(String.format(Locale.ROOT, " ([%d, %d], [%d, %d], %.2f, %d pieces, rows [%d, %d], shear %d)", s.lo()[0], s.lo()[1], s.hi()[0], s.hi()[1], s.t0(),
						s.pieces(), bay.rows()[0], bay.rows()[1], bay.shear()));
			} else {
				smalls += 1;
				sb.append(String.format(Locale.ROOT, " ([%d, %d], [%d, %d], %.2f, %d, %d)", s.lo()[0], s.lo()[1], s.hi()[0], s.hi()[1], s.t0(), (int) s.amax(), (int) s.fall()));
			}
		}
		dev.orbital.Log.detail(LOG, "earthquake: {} slabs of the lip come away (of {} found, the blocks aside):{}", smalls, n - left[0], sb);
		dev.orbital.Log.detail(LOG, "earthquake: {} blocks of the low side go into the lake ({} found, {} over water or land low or not loaded, {} by the player{}):{}", bays, left[0],
				left[1], left[2], ready ? "" : "; the world had not said", bb);
	}

	/**
	 * The blocks' columns of chunk (a, b) cut with the main fault's trench (`bay_mark`): each that is no fault's own already is one of
	 * the trench's from here on (its floor, its lava), opened as the crack reaches its block. The walls beside them are a step's
	 * (`cutItems`): lined two deep and set back a block at the most, so the cut round a block reads as a crack until it goes, and the
	 * land behind it is left whole.
	 */
	void bayMark(int a, int b) {
		List<float[]> cols = bayCols.remove(EqLand.chunkKey(a, b));
		if (cols == null) {
			return;
		}
		EqUtil.Meter.spend(600L * cols.size());
		for (float[] col : cols) {
			int x = (int) col[0], z = (int) col[1];
			int c = idx(x, z);
			if (c < 0 || cutk[c] != 0 || plate[c] == P_UNSET) {
				continue;
			}
			plate[c] = P_CUT;
			cutk[c] = 2;
			cbitSet(c);
			cutf[c] = (short) EqPlates.EQ_CUT_MAIN_Y;
			cat[c] = col[2];
			lakek[c] = 2;
			baySet.add(RustMath.key(x, z));
			count(x, z);
		}
	}

	/** Whether a column within `d` of chunk (a, b) may be a block's (by the blocks' boxes). */
	boolean bayBy(int a, int b, int d) {
		if (baySet.isEmpty()) {
			return false;
		}
		int m = EqTrees.EQ_BAY_FRONT + 1 + d;
		for (EqSlab s : slabs) {
			if (s.isBay() && a * 16 <= s.hi()[0] + m && a * 16 + 15 >= s.lo()[0] - m && b * 16 <= s.hi()[1] + m && b * 16 + 15 >= s.lo()[1] - m) {
				return true;
			}
		}
		return false;
	}

	boolean slabHolds(int x, int z) {
		for (EqSlab s : slabs) {
			if (s.holds(x, z)) {
				return true;
			}
		}
		return false;
	}

	/** Whether a slab's column (x, z), or a block's with a face at the trench, stands there: lined as the cut is made. */
	boolean slabStands(int x, int z) {
		for (EqSlab s : slabs) {
			if (s.holds(x, z) && (!s.isBay() || s.fronts(x, z))) {
				return true;
			}
		}
		return false;
	}

	/** Whether a slab or a block of the low side stood at column (x, z) (none of its open columns): it has gone into the lake. */
	boolean slabStood(int x, int z) {
		for (EqSlab s : slabs) {
			if (s.holds(x, z) && !s.split(x, z)) {
				return true;
			}
		}
		return false;
	}

	/** A cut chunk's edits (one, or two when the crack crosses it twice), its walls' linings kept for the rest. */
	List<TimedEdit> cutEdits(List<Item> items0) {
		// (which slabs stand is settled before any of the cut is made)
		settleSlabs(true);
		List<Item> items = new ArrayList<>(items0);
		items.sort((p, q) -> EqUtil.cmp(p.at(), q.at()));
		// (split once, at the biggest gap in time, when the crack crosses it twice)
		int cutAt = items.size();
		if (items.size() > 1 && items.get(items.size() - 1).at() - items.get(0).at() > CUT_SPLIT) {
			float gap = 0.0f;
			int at = items.size();
			for (int k = 1; k < items.size(); k++) {
				float g = items.get(k).at() - items.get(k - 1).at();
				if (g > gap) {
					gap = g;
					at = k;
				}
			}
			if (gap > CUT_SPLIT * 0.5f) {
				cutAt = at;
			}
		}
		List<TimedEdit> out = new ArrayList<>();
		strata.perRun = CUT_RUN;
		for (List<Item> group : List.of(items.subList(0, cutAt), items.subList(cutAt, items.size()))) {
			if (group.isEmpty()) {
				continue;
			}
			float due = group.get(group.size() / 2).at();
			Blocks e = new Blocks();
			e.urgent = true;
			// (the port's own: it stops for the tick once the mod's tick, this dear stage with it, has run its time: BlockEdits)
			e.yields = true;
			e.made = () -> sent[0]++;
			// (the port's own: the blocks of the low side's columns, cut under each block and round its pieces, go in behind the rest
			// of the chunk's cut, not urgent, a few ticks later at the most: under the block its land hides them, and round its pieces
			// they read as a crack a block wide; the trench's own columns go in on time. BlockEdits.splitLater)
			if (!baySet.isEmpty()) {
				e.later = (x, z) -> baySet.contains(RustMath.key(x, z));
			}
			// (the crack past the zone: its walls beside one another, for a trunk's ground)
			HashSet<Long> farWalls = new HashSet<>();
			List<Wet> wets = new ArrayList<>();
			List<String> thrown = new ArrayList<>();
			for (Item t : group) {
				if (t.c() == FAR && t.wall()) {
					farWalls.add(RustMath.key(t.x(), t.z()));
				}
			}
			for (Item it : group) {
				int x = it.x(), z = it.z();
				int f = it.floor();
				if (!it.wall()) {
					EqUtil.Meter.spend(CUT_COL);
					// (past the zone, only where the world has the land loaded)
					if (it.c() == FAR && EqLandGround.at(x, z) == Integer.MIN_VALUE) {
						continue;
					}
					put(e, x, z, f, f, "minecraft:deepslate");
					// (the lake in the main fault's trench: lava over a floor that draws nothing; a sill of rock where it ends)
					boolean hasLake = it.c() != FAR && lake != Integer.MIN_VALUE;
					int kind = hasLake ? lakek[it.c()] & ~LINED : -1;
					int l = lake;
					if (hasLake && kind == 2 && l - 3 > f) {
						put(e, x, z, f + 1, l - 3, "minecraft:air");
						put(e, x, z, l - 2, l - 2, "minecraft:barrier");
						put(e, x, z, l - 1, l, "minecraft:lava");
						// (a slab of the lip: its land left standing over one block of air, lined with the strata to under its soil as
						// the lip behind it is: its sides are bare to the trench all round, and plain rock from top to bottom they read as
						// flat sheets)
						// (cut into pieces: the column between its halves open as the trench is, a block of air over each of its
						// layers, so every piece has its own faces all round)
						EqSlab slab = null;
						for (EqSlab sl : slabs) {
							if (sl.holds(x, z) && !sl.split(x, z)) {
								slab = sl;
								break;
							}
						}
						put(e, x, z, l + 1, slab != null ? l + 1 : 319, "minecraft:air");
						// (a block of the low side: its columns with a face lined so; the ones inside it left as the land is over a foot of
						// rock, what they hold of caves and water shut in)
						int sg = slab == null ? Integer.MIN_VALUE : EqLandGround.at(x, z);
						if (slab != null && sg != Integer.MIN_VALUE) {
							int k = strata.shift(x, z);
							if (slab.isBay() && !slab.faced(x, z)) {
								EqUtil.Meter.spend(CUT_COL);
								strata.runs(e, x, z, x, z, l + 2, Math.min(l + 3, sg - 4), k);
							} else if (slab.isBay() && !slab.fronts(x, z)) {
								// (a face onto a seam: the strata in its top BAY_LINED only)
								EqUtil.Meter.spend(WALL_COL / 2);
								int from = Math.max(sg - 4 - BAY_LINED, l + 2);
								rock(e, x, z, l + 2, from - 1);
								strata.runs(e, x, z, x, z, from, sg - 4, k);
							} else {
								EqUtil.Meter.spend(WALL_COL);
								strata.runs(e, x, z, x, z, l + 2, sg - 4, k);
								for (int y = l + 2; y < sg; y++) {
									if (slab.seam(x, y, z)) {
										put(e, x, z, y, y, "minecraft:air");
									}
								}
							}
						}
					} else if (hasLake && kind == 1 && l - 3 > f) {
						put(e, x, z, f + 1, l - 3, "minecraft:air");
						put(e, x, z, l - 2, l + 1, "minecraft:blackstone");
						put(e, x, z, l + 2, 319, "minecraft:air");
					} else {
						put(e, x, z, f + 1, 319, "minecraft:air");
					}
					continue;
				}
				// (a wall of the main fault on a plate that does not rise: lined from a little under the lake only)
				if (lake != Integer.MIN_VALUE && it.main() && it.c() != FAR) {
					EqUtil.Meter.spend(3_000);
					int i = pl.column(x, z);
					if (i < 0 || offs[i][1] <= 0) {
						f = Math.max(f, lake - 8);
					}
				}
				// (beside a block of the low side: its face is the bay's at rest, as far down as the lake)
				boolean bare = false;
				if (it.c() != FAR && bayBy(x >> 4, z >> 4, 0)) {
					EqUtil.Meter.spend(2_500);
					int d = BAY_LEAVES;
					for (int dx = -d; dx <= d && !bare; dx++) {
						for (int dz = -d; dz <= d; dz++) {
							if (baySet.contains(RustMath.key(x + dx, z + dz))) {
								bare = true;
								break;
							}
						}
					}
				}
				if (bare && !it.main() && lake != Integer.MIN_VALUE) {
					f = Math.max(f, lake - 8);
				}
				EqUtil.Meter.spend(WALL_COL);
				int[] ground;
				if (it.c() == FAR) {
					int[] fg = farGround(x, z, farWalls);
					ground = fg == null ? null : new int[] {fg[0], fg[1], 1};
				} else {
					ground = wallGround(x, z);
				}
				if (ground == null) {
					continue;
				}
				int g = ground[0], wet = ground[1];
				boolean trunk = ground[2] != 0;
				int tp = g - 4;
				// (water over a column beside the cut, or beside a dry column, whose face may be set back: a block that draws nothing
				// in its place, so none pours into the cut and the water behind it stands to the edge; the rest of the water is left as
				// it is)
				boolean sealed = false;
				if (wet > 0) {
					EqUtil.Meter.spend(600);
					sealed = it.c() == FAR;
					for (int dz = -1; dz <= 1 && !sealed; dz++) {
						for (int dx = -1; dx <= 1; dx++) {
							if (dx == 0 && dz == 0) {
								continue;
							}
							int n = idx(x + dx, z + dz);
							if (n >= 0 && cutk[n] != 0) {
								sealed = true;
								break;
							}
						}
					}
					for (int[] d : FOUR) {
						if (sealed) {
							break;
						}
						int wt = EqLandGround.water(x + d[0], z + d[1]);
						if ((wt == Integer.MIN_VALUE ? 0 : wt) <= 0) {
							sealed = true;
						}
					}
				}
				int rim0 = sealed ? g : 1, rim1 = sealed ? g + wet - 1 : 0;
				// (past the zone a column is kept whole, and so is one with water over it and over the columns round it: the relief's
				// runs are most of a wall's cost. A trunk stands on a ledge and water at its shore lies on its bed, the top of the lining
				// kept: the face under it is let go as the face beside it is, or it stands a block-wide pillar down the whole wall)
				boolean shore = false;
				if (wet > 0 && it.c() != FAR) {
					EqUtil.Meter.spend(600);
					for (int[] d : FOUR) {
						int n = idx(x + d[0], z + d[1]);
						if (n >= 0 && cutk[n] == 0) {
							int wt = EqLandGround.water(x + d[0], z + d[1]);
							if ((wt == Integer.MIN_VALUE ? 0 : wt) <= 0) {
								shore = true;
								break;
							}
						}
					}
				}
				boolean keep = it.c() == FAR || (wet > 0 && !shore);
				int root = 0;
				if (!keep) {
					long rk = RustMath.key(x, z);
					int rt = roots.containsKey(rk) ? roots.get(rk) : 0;
					root = Math.max(Math.max(rt, trunk ? ROOT : 0), shore ? ROOT_WET : 0);
				}
				int flags = (it.main() ? F_MAIN : 0) | (keep ? F_KEEP : 0) | (bare ? F_BARE : 0) | root << F_ROOT;
				Wall wl = new Wall(tp, rim0, rim1, f, g, g, Math.max(it.k(), 1), it.ax(), it.az(), flags);
				if (tp > f) {
					int[] gs = strata.line(e, x, z, x, z, wl, 0);
					wl.gnd = (short) gs[0];
					if (gs[1] != 0) {
						wl.flags |= F_SOIL;
					}
				}
				// (the land's lip thrown up as the crack passes: a block here and there off the columns beside the cut, up and mostly
				// away from it, some into it; never off a lip under water)
				if (it.k() == 1 && wet == 0 && (it.ax() != 0 || it.az() != 0) && debrisN < DEBRIS) {
					int h = EqUtil.h(pl.seed, (x * 0x9e37_79b9) ^ (z * 0x85eb_ca77), 0xdeb1);
					if (Integer.remainderUnsigned(h, it.main() ? 9 : 26) == 0) {
						EqUtil.Meter.spend(1_500);
						debrisN += 1;
						float l = Math.max(EqUtil.hypot((float) it.ax(), (float) it.az()), 1.0f);
						float away = (h >>> 8) % 5 < 2 ? 0.1f : -(0.1f + 0.16f * (float) ((h >>> 12) % 100) / 100.0f);
						float up = 0.42f + 0.4f * (float) ((h >>> 20) % 100) / 100.0f;
						String name = new String[] {"stone", "cobblestone", "coarse_dirt", "dirt", "andesite", "gravel"}[(h >>> 4) % 6];
						thrown.add("summon minecraft:falling_block " + f2((float) x + 0.5f) + " " + f2((float) g + 0.3f) + " " + f2((float) z + 0.5f)
								+ " {BlockState:" + Plan.fallingState("minecraft:" + name) + ",Time:1,DropItem:0b,Motion:[" + f2((float) it.ax() / l * away) + ","
								+ f2(up) + "," + f2((float) it.az() / l * away) + "]}");
					}
				}
				// (the leaves over it cleared, a crown's that reached across the block's cut)
				if (bare) {
					putOnly(e, x, z, g, g + OVER_SOIL, "minecraft:air", "#minecraft:leaves");
				}
				if (rim1 >= rim0) {
					put(e, x, z, rim0, rim1, "minecraft:barrier");
					seals.add(new int[] {x, z, rim0, rim1}); // [port]
					// (drawn pouring in, where a run of them is found: `fallsOf`)
					if (it.ax() != 0 || it.az() != 0) {
						wets.add(new Wet(x, z, rim1 + 1, it.at(), it.ax(), it.az(), it.main(), it.c() == FAR, it.floor(), wet));
					}
				}
				// (beside the lake: a block that draws nothing in the air there, over the lake's depth)
				if (it.c() != FAR) {
					lakeSeal(e, x, z);
					walls.put(it.c(), wl);
					// (water at its shore as a trunk: its bed joined to the land behind it)
					if (!keep && (trunk || shore)) {
						ledge(e, it);
					}
				}
			}
			if (!e.runs.isEmpty()) {
				out.add(new TimedEdit(due, e));
			}
			if (!thrown.isEmpty()) {
				debris.add(new Object[] {due + 0.1f, thrown});
			}
			fallsOf(wets);
		}
		strata.perRun = 1_500;
		return out;
	}

	/** Beside the lake a block that draws nothing goes where column (x, z)'s face is let go, over the lake's depth (`lake_seal`). */
	void lakeSeal(Blocks e, int x, int z) {
		if (lake == Integer.MIN_VALUE) {
			return;
		}
		for (int[] d : FOUR) {
			int n = idx(x + d[0], z + d[1]);
			if (n >= 0 && (lakek[n] & ~LINED) == 2) {
				EqUtil.Meter.spend(400);
				putOnly(e, x, z, lake - 2, lake, "minecraft:barrier", "minecraft:air");
				return;
			}
		}
	}

	/**
	 * The ledge a trunk on lined column `it` stands on, or water at its shore lies on (`ledge`): the columns beside it and behind it
	 * (away from the cut, three wide, as far as the lining goes) keep the top of their lining and their soil, a block of it beside the
	 * trunk and two more a column further in, so the tree's ground is joined to the land behind it whatever the face is set back by.
	 * A column lined already is lined again (its soil, if let go, stays gone); one not lined yet is noted.
	 */
	void ledge(Blocks e, Item it) {
		int k = Math.max(it.k(), 1);
		int ax = it.ax(), az = it.az();
		int n = Math.max((it.main() ? RELIEF : RELIEF_SIDE) - k, 0);
		int px = Math.abs(ax) >= Math.abs(az) ? 0 : 1, pz = Math.abs(ax) >= Math.abs(az) ? 1 : 0;
		for (int i = 0; i <= n; i++) {
			int bx = (int) RustMath.roundF((float) (ax * i) / (float) k), bz = (int) RustMath.roundF((float) (az * i) / (float) k);
			for (int sd = -1; sd <= 1; sd++) {
				int x = it.x() - bx + sd * px, z = it.z() - bz + sd * pz;
				EqUtil.Meter.spend(300);
				int c = idx(x, z);
				if (c < 0 || cutk[c] != 0 || (x == it.x() && z == it.z())) {
					continue;
				}
				int want = Math.min(1 + 2 * i, 15);
				Wall wl = walls.get(c);
				if (wl != null) {
					if ((wl.flags & F_KEEP) != 0 || wl.flags >> F_ROOT >= want) {
						continue;
					}
					wl.flags = wl.flags & ((1 << F_ROOT) - 1) | want << F_ROOT;
					EqUtil.Meter.spend(1_500);
					// (lined again only where that changes it: an edit more for its chunk if it was another's)
					if (wl.top > wl.floor && strata.topOpen(x, z, wl, want)) {
						EqUtil.Meter.spend(WALL_COL);
						int[] gs = strata.line(e, x, z, x, z, wl, 0);
						if (gs[1] != 0) {
							wl.gnd = (short) gs[0];
						}
						lakeSeal(e, x, z);
					}
				} else {
					long rk = RustMath.key(x, z);
					roots.put(rk, roots.containsKey(rk) ? Math.max(roots.get(rk), want) : want);
				}
			}
		}
	}

	/**
	 * A column of water sealed beside a cut: where, the first air over it, when the crack reaches it, the way to its cut column,
	 * whether the cut is the main fault's and whether it is the crack past the zone, the cut's floor, how deep the water over it stands.
	 */
	record Wet(int x, int z, int top, float at, int ax, int az, boolean main, boolean far, short floor, int deep) {}

	private record WetCol(boolean notMain, int side, float along, float across, Wet w) {}

	/**
	 * The falls the pass draws where these columns of water stand sealed beside a cut (`falls_of`): each side's runs along the fault,
	 * in pieces at most EQ_WF_LEN long, each a straight line just clear of its columns' faces on the cut's side. The main fault's pour
	 * down to the lake's lava or the crack's floor; a step's down onto the lower side, where that comes to rest three or more under the
	 * water. A piece's plates are asked once, at its middle.
	 */
	void fallsOf(List<Wet> wets) {
		if (wets.isEmpty() || fallsN + fallsNew.size() >= EQ_WF_MAX) {
			return;
		}
		EqUtil.Meter.spend(4_000L + 400L * wets.size());
		float[] f = pl.fdir;
		float[] perp = {-f[1], f[0]};
		int bx = pl.block[0], by = pl.block[1], bz = pl.block[2];
		// (at most EQ_WF_CALL pieces of one edit's columns, the main fault's first: each asks which plates it lies on)
		int made = 0;
		List<WetCol> cols = new ArrayList<>();
		for (Wet w : wets) {
			float side = (float) w.ax() * perp[0] + (float) w.az() * perp[1];
			if (Math.abs(side) < 0.3f) {
				continue;
			}
			float c0 = (float) (w.x() - bx) + 0.5f, c1 = (float) (w.z() - bz) + 0.5f;
			int sg = side > 0.0f ? 1 : -1;
			cols.add(new WetCol(!w.main(), sg, c0 * f[0] + c1 * f[1], (c0 * perp[0] + c1 * perp[1]) * (float) sg, w));
		}
		cols.sort((a, b) -> {
			int c = Boolean.compare(a.notMain(), b.notMain());
			if (c == 0) {
				c = Integer.compare(a.side(), b.side());
			}
			return c != 0 ? c : EqUtil.cmp(a.along(), b.along());
		});
		int i = 0;
		while (i < cols.size()) {
			// (a run: the same cut and side and water level, no gap along the fault)
			int j = i + 1;
			while (j < cols.size() && cols.get(j).notMain() == cols.get(i).notMain() && cols.get(j).side() == cols.get(i).side()
					&& cols.get(j).along() - cols.get(j - 1).along() < 2.5f && Math.abs(cols.get(j).w().top() - cols.get(j - 1).w().top()) <= 1) {
				j++;
			}
			if (j - i >= EQ_WF_MIN) {
				float a0 = cols.get(i).along() - 0.5f, a1 = cols.get(j - 1).along() + 0.5f;
				int pieces = (int) Math.max((float) Math.ceil((a1 - a0) / EQ_WF_LEN), 1.0f);
				for (int k = 0; k < pieces; k++) {
					if (fallsN + fallsNew.size() >= EQ_WF_MAX || made >= EQ_WF_CALL) {
						break;
					}
					float p0 = a0 + (a1 - a0) * (float) k / (float) pieces, p1 = a0 + (a1 - a0) * (float) (k + 1) / (float) pieces;
					List<WetCol> of = new ArrayList<>();
					for (WetCol c : cols.subList(i, j)) {
						if (c.along() + 0.5f > p0 && c.along() - 0.5f < p1) {
							of.add(c);
						}
					}
					if (of.isEmpty()) {
						continue;
					}
					WetCol mid = of.get(of.size() / 2);
					Wet w = mid.w();
					float s = (float) mid.side();
					made += 1;
					// (its plate, and where it lands)
					EqUtil.Meter.spend(EVAL);
					int plate = w.far() ? -1 : pl.column(w.x(), w.z());
					int top = Integer.MIN_VALUE;
					for (WetCol c : of) {
						top = Math.max(top, c.w().top());
					}
					int foot, lower;
					if (w.main()) {
						foot = lake != Integer.MIN_VALUE && !w.far() ? lake + 1 : w.floor() + 1;
						lower = -1;
					} else {
						if (plate < 0) {
							continue;
						}
						EqUtil.Meter.spend(EVAL + 2_000);
						// (across the cut: the first column that is not of it)
						int sx = Integer.signum(w.ax()), sz = Integer.signum(w.az());
						int nx = 0, nz = 0;
						boolean over = false;
						for (int qq = 1; qq <= 8; qq++) {
							int ox = w.x() + sx * qq, oz = w.z() + sz * qq;
							int n = idx(ox, oz);
							if (n < 0 || cutk[n] == 0) {
								nx = ox;
								nz = oz;
								over = true;
								break;
							}
						}
						if (!over) {
							continue;
						}
						int lp = pl.column(nx, nz);
						if (lp < 0) {
							continue;
						}
						int lg = EqLandGround.at(nx, nz);
						if (lg == Integer.MIN_VALUE) {
							continue;
						}
						int wt = EqLandGround.water(nx, nz);
						foot = lg + Math.max(wt == Integer.MIN_VALUE ? 0 : wt, 0);
						if (lp == plate || (top + offs[plate][1]) - (foot + offs[lp][1]) < 3) {
							continue;
						}
						lower = lp;
					}
					// (along the face nearest the cut)
					float front = -Float.MAX_VALUE;
					int deep = Integer.MIN_VALUE;
					float t0 = Float.MAX_VALUE;
					for (WetCol c : of) {
						front = Math.max(front, c.across());
						deep = Math.max(deep, c.w().deep());
						t0 = Math.min(t0, c.w().at());
					}
					front += 0.5f;
					t0 += 0.25f;
					float[] pa = {p0 * f[0] + front * s * perp[0], p0 * f[1] + front * s * perp[1]};
					float[] pb = {p1 * f[0] + front * s * perp[0], p1 * f[1] + front * s * perp[1]};
					float[] wa = pl.faultUv(pa), wb = pl.faultUv(pb);
					float ends = (k == 0 ? 1.0f : 0.0f) + (k + 1 == pieces ? 2.0f : 0.0f);
					fallsNew.add(new float[] {
						pa[0], pa[1], pb[0], pb[1], (float) (top - by - 1) - 0.11f, (float) (foot - by - 1) - 0.11f, (float) plate, t0, s, wa[0], wa[1],
						wb[0], wb[1], ends, (float) (lower + 1), (float) deep,
					});
					fallsCols.add(w.x());
					fallsCols.add(w.z());
					float[] b = fallsBox;
					b[0] = Math.min(Math.min(b[0], pa[0]), pb[0]);
					b[1] = Math.min(Math.min(b[1], pa[1]), pb[1]);
					b[2] = Math.max(Math.max(b[2], pa[0]), pb[0]);
					b[3] = Math.max(Math.max(b[3], pa[1]), pb[1]);
				}
			}
			i = j;
		}
	}

	/** The falls found since the last stage, given to the pass (`give_falls`). */
	@SuppressWarnings("unchecked")
	void giveFalls(Plan q, float now) {
		// (the lip's thrown blocks, each lot at its time: as the cut's edits are given, events at their own time, never a stage of
		// their own, which would take a tick's turn from the land's work)
		for (Object[] d : debris) {
			float at = Math.max((Float) d[0], now);
			for (String c : (List<String>) d[1]) {
				q.at(at, c);
			}
		}
		debris.clear();
		// (each fall's water's tint as the world says it: the pass draws it the default blue until then)
		for (int k = 0; k < fallsTints.size();) {
			Object[] ft = fallsTints.get(k);
			Columns.Answer a = Columns.take((Integer) ft[0]);
			if (a == null) {
				k += 1;
				continue;
			}
			// (the Rust's swap_remove: the last takes its place)
			fallsTints.set(k, fallsTints.get(fallsTints.size() - 1));
			fallsTints.remove(fallsTints.size() - 1);
			int first = (Integer) ft[1];
			float[] ends = (float[]) ft[2];
			EqUtil.Meter.spend(2_000);
			int tinted = 0;
			for (int i = 0; i < ends.length; i++) {
				int t = fallTint(a.tintsAt(i)[2]);
				if (t == 0) {
					continue;
				}
				tinted += 1;
				q.act(now, new Plan.Words(EQ_WF + 8 + (first + i) * EQ_WF_STRIDE + 13, new int[] {Float.floatToRawIntBits(ends[i] + 4.0f * (float) t)}));
			}
			// (the first answer, and a few of those with a tint of their own)
			if (fallsSaid < 6 && (fallsSaid == 0 || tinted > 0)) {
				fallsSaid += 1;
				dev.orbital.Log.detail(LOG, "earthquake: {} waterfalls' water answered at {} s, {} with a tint of their own (the first's {}, at {} {})", ends.length,
						String.format(Locale.ROOT, "%.2f", now), tinted, String.format(Locale.ROOT, "%06x", a.tintsAt(0)[2]), a.count() > 0 ? a.x(0) : 0,
						a.count() > 0 ? a.z(0) : 0);
			}
		}
		if (fallsNew.isEmpty()) {
			return;
		}
		int n = fallsNew.size();
		float[] ends = new float[n];
		for (int k = 0; k < n; k++) {
			ends[k] = fallsNew.get(k)[13];
		}
		int[] words = new int[n * EQ_WF_STRIDE];
		for (int k = 0; k < n; k++) {
			for (int j = 0; j < EQ_WF_STRIDE; j++) {
				words[k * EQ_WF_STRIDE + j] = Float.floatToRawIntBits(fallsNew.get(k)[j]);
			}
		}
		fallsNew.clear();
		q.act(now, new Plan.Words(EQ_WF + 8 + fallsN * EQ_WF_STRIDE, words));
		int tag = Columns.newTag();
		q.act(now, new Plan.Read(tag, Arrays.copyOf(fallsCols.a, fallsCols.n), 1, 0));
		fallsCols = new IntList();
		fallsTints.add(new Object[] {tag, fallsN, ends});
		fallsN += n;
		float[] b = fallsBox;
		float cx = (b[0] + b[2]) * 0.5f, cz = (b[1] + b[3]) * 0.5f;
		float r = (float) EqUtil.hypot64((double) (b[2] - b[0]), (double) (b[3] - b[1])) * 0.5f;
		float[] head = {(float) fallsN, 0.0f, 0.0f, 0.0f, cx, cz, r, 0.0f};
		int[] hw = new int[head.length];
		for (int k = 0; k < head.length; k++) {
			hw[k] = Float.floatToRawIntBits(head[k]);
		}
		q.act(now, new Plan.Words(EQ_WF, hw));
	}

	/** A wall of the crack past the zone: its ground as `wallGround` has it, among the walls beside it in its edit: {g, wet}. */
	static int[] farGround(int x, int z, HashSet<Long> walls) {
		int g = EqLandGround.at(x, z);
		if (g == Integer.MIN_VALUE) {
			return null;
		}
		int low = Integer.MAX_VALUE;
		for (int[] d : FOUR) {
			if (walls.contains(RustMath.key(x + d[0], z + d[1]))) {
				int h = EqLandGround.at(x + d[0], z + d[1]);
				if (h != Integer.MIN_VALUE) {
					low = Math.min(low, h);
				}
			}
		}
		int wt = EqLandGround.water(x, z);
		int wet = Math.max(wt == Integer.MIN_VALUE ? 0 : wt, 0);
		return new int[] {low == Integer.MAX_VALUE ? g : Math.min(g, low + 3), wet};
	}

	/** Chunk (a, b)'s columns of the main crack past the zone and their walls, worked out from `faultAt` alone. */
	List<Item> farItems(int a, int b) {
		int bx = pl.block[0], bz = pl.block[2];
		boolean[] has = new boolean[324];
		float[] cAt = new float[324];
		short[] cFloor = new short[324];
		boolean any = false;
		for (int j = 0; j < 18; j++) {
			for (int i = 0; i < 18; i++) {
				int x = a * 16 - 1 + i, z = b * 16 - 1 + j;
				EqUtil.Meter.spend(CRACK_NEAR);
				if (!pl.crackNear((float) (x - bx) + 0.5f, (float) (z - bz) + 0.5f, 0.0f)) {
					continue;
				}
				countedEval();
				countedEval();
				EqPlates.Fault f = pl.faultAt(x, z);
				if (f != null && f.crack()) {
					has[j * 18 + i] = true;
					cAt[j * 18 + i] = f.at();
					cFloor[j * 18 + i] = (short) Math.max(-63, Math.min(300, f.floor()));
					any = true;
				}
			}
		}
		List<Item> out = new ArrayList<>();
		if (!any) {
			return out;
		}
		for (int j = 1; j < 17; j++) {
			for (int i = 1; i < 17; i++) {
				int x = a * 16 - 1 + i, z = b * 16 - 1 + j;
				EqUtil.Meter.spend(4 * PASS_COL);
				if (has[j * 18 + i]) {
					out.add(new Item(FAR, x, z, cAt[j * 18 + i], cFloor[j * 18 + i], false, 0, 0, 0, true));
					continue;
				}
				boolean near = false;
				float nat = 0.0f;
				short nf = 0;
				for (int dj = -1; dj <= 1; dj++) {
					for (int di = -1; di <= 1; di++) {
						int q = (j + dj) * 18 + i + di;
						if (has[q]) {
							if (!near) {
								nat = cAt[q];
								nf = cFloor[q];
								near = true;
							} else {
								nat = Math.min(nat, cAt[q]);
								nf = (short) Math.min(nf, cFloor[q]);
							}
						}
					}
				}
				// (a wall: beside the crack and no fault's own column)
				if (near) {
					countedEval();
					countedEval();
					if (pl.faultAt(x, z) == null) {
						out.add(new Item(FAR, x, z, nat, nf, true, 1, 0, 0, true));
					}
				}
			}
		}
		return out;
	}

	/** The cut's edits whose walls' ground is in, the soonest first, until the stage has spent `upto`. */
	void cutSurveyed(Plan q, float now, long upto) {
		while (!surveys.isEmpty()) {
			Survey s = surveys.peekFirst();
			if (!EqLandGround.ready(s.tag)) {
				break;
			}
			List<List<Item>> left = s.chunks;
			s.chunks = new ArrayList<>();
			while (!left.isEmpty()) {
				List<Item> items = left.remove(left.size() - 1);
				// (a chunk's edits are begun only where about what they cost still fits under the stage's most: a lined column with
				// its relief's runs, a cut column; a stage with little spent takes any chunk) (a slab's columns are lined too)
				long about = 0;
				for (Item t : items) {
					about += t.wall() ? (t.main() ? CUT_MAIN_ABOUT : CUT_WALL_ABOUT) : slabStands(t.x(), t.z()) ? CUT_MAIN_ABOUT : CUT_COL;
				}
				long spent = EqUtil.Meter.spent();
				if (spent + 1_000_000 >= upto || (spent > CUT_FRESH && spent + about > CUT_MOST)) {
					left.add(items);
					break;
				}
				for (TimedEdit te : cutEdits(items)) {
					gateMade(q, Math.max(te.t(), now), te.e());
				}
			}
			if (left.isEmpty()) {
				surveys.pollFirst();
			} else {
				s.chunks = left;
				break;
			}
		}
	}

	/** The chunks with every one round them worked out, the soonest first: their walls' ground asked, in one query. */
	void cutReadyItems(Plan q, float now, long upto) {
		// (not before the blocks of the low side are settled: their columns are cut with the trench)
		if (!slabsSettled) {
			return;
		}
		IntList cols = new IntList();
		List<List<Item>> batch = new ArrayList<>();
		IntList keep = new IntList();
		IntList pend = cpend;
		cpend = new IntList();
		for (int j = 0; j < pend.size(); j++) {
			int k = pend.get(j);
			if (EqUtil.Meter.spent() + 1_000_000 > Math.min(upto, HARD)) {
				for (int jj = j; jj < pend.size(); jj++) {
					keep.add(pend.get(jj));
				}
				break;
			}
			if (!cutReady(k)) {
				keep.add(k);
				continue;
			}
			closeThin(k);
			List<Item> items = cutItems(k);
			if (items.isEmpty()) {
				continue;
			}
			for (Item t : items) {
				if (t.wall()) {
					cols.add(xOf(t.c()));
					cols.add(zOf(t.c()));
				}
			}
			batch.add(items);
		}
		cpend = keep;
		if (!batch.isEmpty()) {
			int[] xz = Arrays.copyOf(cols.a, cols.n);
			EqUtil.Meter.spend(60L * (xz.length / 2));
			int tag = EqLandGround.survey(q, now, xz);
			// (taken from the back: the soonest last)
			java.util.Collections.reverse(batch);
			surveys.addLast(new Survey(tag, batch));
		}
	}

	/** The chunks the crack nears, the soonest first, worked out ahead at a steady pace. */
	void cutAhead(Plan q, float now) {
		while (true) {
			boolean hasG = cnext < corderK.length, hasF = farNext < far.size();
			float at;
			boolean isFar;
			if (hasG && hasF) {
				float g = corderAt[cnext], f = far.get(farNext).at();
				if (f < g) {
					at = f;
					isFar = true;
				} else {
					at = g;
					isFar = false;
				}
			} else if (hasG) {
				at = corderAt[cnext];
				isFar = false;
			} else if (hasF) {
				at = far.get(farNext).at();
				isFar = true;
			} else {
				break;
			}
			if (EqUtil.Meter.spent() >= CUT_STAGE || EqUtil.Meter.spent() + CUT_CHUNK > HARD || at > now + CUT_LOOK) {
				break;
			}
			if (isFar) {
				EqPlates.CrackChunk ch = far.get(farNext);
				farNext += 1;
				List<Item> items = farItems(ch.cx(), ch.cz());
				if (!items.isEmpty()) {
					int[] xz = new int[2 * items.size()];
					for (int i = 0; i < items.size(); i++) {
						xz[2 * i] = items.get(i).x();
						xz[2 * i + 1] = items.get(i).z();
					}
					EqUtil.Meter.spend(60L * items.size());
					int tag = EqLandGround.survey(q, now, xz);
					List<List<Item>> one = new ArrayList<>();
					one.add(items);
					surveys.addLast(new Survey(tag, one));
				}
				continue;
			}
			int k = corderK[cnext];
			int a = a0 + k % cn, b = b0 + k / cn;
			eval(a * 16, b * 16, 16);
			bayMark(a, b);
			cdone[k] = true;
			cpend.add(k);
			cnext += 1;
		}
	}

	/** The cut's work this stage: chunks worked out as the crack nears them, their walls' ground asked, their edits made. */
	void cutStage(Plan q, float now) {
		// (before the crack starts the top-up stops short: those are the cut's dearest ticks, and nothing is due yet)
		long top = now < CUT_EARLY ? CUT_TOP : CUT_STAGE;
		long[][] shares = {{CUT_STAGE * 9 / 20, CUT_STAGE * 3 / 4}, {top, top}};
		for (long[] s : shares) {
			cutSurveyed(q, now, s[0]);
			cutReadyItems(q, now, s[1]);
			if (s[1] < top) {
				cutAhead(q, now);
			}
		}
		if (cnext == corderK.length && cpend.isEmpty() && surveys.isEmpty() && farNext == far.size()) {
			cutBuilt = true;
			cat = null;
		}
	}

	// ---- the read -----------------------------------------------------------------------------------------------------------------

	/** Columns of an answer taken in from `from`, up to what the stage has left: whether it is all in (else `takingFrom` says where). */
	boolean takeIn(Columns.Answer a, int from) {
		// (the answer's names as the ids written for them, which are two high, which stand on the land)
		int pn = a.palette().size();
		int[] ids = new int[pn];
		// (and which people put up)
		boolean[] dbl = new boolean[pn], stand = new boolean[pn], putUp = new boolean[pn];
		for (int i = 0; i < pn; i++) {
			String p = a.palette().get(i);
			ids[i] = names.id(p);
			dbl[i] = twoHigh(p);
			stand[i] = stands(p);
			putUp[i] = putUp(p);
		}
		EqUtil.Meter.spend(3_000L * pn);
		int i = from;
		int count = a.count();
		while (i < count) {
			if (EqUtil.Meter.spent() >= cap) {
				takingFrom = i;
				return false;
			}
			EqUtil.Meter.spend(TAKE_COL);
			int x = a.x(i), z = a.z(i);
			int c = idx(x, z);
			if (c < 0) {
				i += 1;
				continue;
			}
			if (!a.known(i)) {
				missing.add(x);
				missing.add(z);
				i += 1;
				continue;
			}
			int top = a.surface(i);
			short bs = (short) Math.max(-2048, Math.min(2047, top - a.below()));
			base[c] = bs;
			slot[c] = rle.start(PER);
			int h = 0, g = 0, n = 0;
			// (what people put up stands on the land as a tree does, and so does land held between two of theirs within HELD of each
			// other, a wall of terracotta on its floor under its roof: `held` is the ground such land would make, the column's if
			// nothing of theirs comes over it)
			int putAt = -1, held = 0;
			int cur = 0xFFFF, len = 0;
			boolean lower = false;
			int m = Math.min(PER, a.per());
			for (int j = 0; j < m; j++) {
				int b = a.block(i, j);
				int id = b < pn ? ids[b] : 0;
				boolean dbl1 = b < pn && dbl[b];
				boolean st = b >= pn || stand[b];
				boolean pu = b < pn && putUp[b];
				if (id != 0) {
					h = j + 1;
				}
				if (pu) {
					putAt = j;
					held = 0;
				} else if (!st) {
					if (putAt >= 0 && j - putAt <= HELD) {
						held = j + 1;
					} else {
						g = j + 1;
						held = 0;
						putAt = -1;
					}
				}
				// (a two-high block on one of its own: the upper half)
				if (dbl1) {
					if (lower && a.block(i, j - 1) == b) {
						id = names.upperOf(id);
						lower = false;
					} else {
						lower = true;
					}
				} else {
					lower = false;
				}
				if (id == cur) {
					len += 1;
				} else {
					if (len > 0) {
						rle.push(cur << 8 | len);
						n += 1;
					}
					cur = id;
					len = 1;
				}
			}
			if (len > 0) {
				rle.push(cur << 8 | len);
				n += 1;
			}
			hi[c] = h;
			gnd[c] = held > 0 ? held : g;
			nrun[c] = n;
			i += 1;
		}
		takingFrom = i;
		return true;
	}

	boolean readStage(Plan q, float now) {
		if (asked < parts.size() && asked < taken + FLIGHT) {
			int tag = tags[asked];
			int[] columns = partColumns(asked);
			EqUtil.Meter.spend(60L * (columns.length / 2));
			dev.orbital.world.Columns.byGround(tag);
			dev.orbital.world.Columns.withStates(tag, EQ_STATES);
			// (the port's own: what the block entities hold is kept, and set down again where the land comes to rest: `chunk`)
			dev.orbital.world.KeptEntities.keepEntities(tag);
			q.act(now, new Plan.Read(tag, columns, BELOW, ABOVE));
			asked += 1;
		}
		while (true) {
			if (EqUtil.Meter.spent() >= cap) {
				return false;
			}
			Columns.Answer a;
			int from;
			if (taking != null) {
				a = taking;
				from = takingFrom;
				taking = null;
			} else {
				Columns.Answer got = taken < asked ? Columns.take(tags[taken]) : null;
				if (got != null) {
					taken += 1;
					a = got;
					from = 0;
				} else {
					Columns.Answer rt = retry != null ? Columns.take(retry) : null;
					if (rt != null) {
						retry = null;
						a = rt;
						from = 0;
					} else {
						break;
					}
				}
			}
			if (!takeIn(a, from)) {
				taking = a;
				return false;
			}
		}
		// (the columns not loaded, asked again a part at a time until EQ_READ_BY; then left alone)
		if (!readDone && taken == parts.size() && taking == null) {
			if (retry != null && now > retrySince + 2.0f) {
				Columns.take(retry);
				retry = null;
			}
			if (missing.isEmpty() && retry == null) {
				readDone = true;
			} else if (now >= EQ_READ_BY) {
				if (!missing.isEmpty()) {
					dev.orbital.Log.detail(LOG, "earthquake: {} columns of the land never loaded; left alone", missing.size() / 2);
				}
				if (retry != null) {
					Columns.take(retry);
					retry = null;
				}
				missing = new IntList();
				readDone = true;
			} else if (retry == null && now >= retryAt && !missing.isEmpty()) {
				int n = Math.min(missing.size() / 2, PART);
				int[] cols = Arrays.copyOf(missing.a, 2 * n);
				IntList rest = new IntList();
				for (int i = 2 * n; i < missing.size(); i++) {
					rest.add(missing.get(i));
				}
				missing = rest;
				EqUtil.Meter.spend(60L * n);
				int tag = Columns.newTag();
				dev.orbital.world.Columns.byGround(tag);
				// (the port's own: the columns asked again are named with their properties too; the Rust's are read plain)
				dev.orbital.world.Columns.withStates(tag, EQ_STATES);
				dev.orbital.world.KeptEntities.keepEntities(tag);
				q.act(now, new Plan.Read(tag, cols, BELOW, ABOVE));
				retry = tag;
				retrySince = now;
				retryAt = now + 0.25f;
			}
		}
		return readDone;
	}
}
