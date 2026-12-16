package dev.orbital.hurricane;

import dev.orbital.util.BlockTable;
import static dev.orbital.hurricane.HuGeo.HU_BK;
import static dev.orbital.hurricane.HuGeo.HU_BKW;
import static dev.orbital.hurricane.HuGeo.HU_FLING;
import static dev.orbital.hurricane.HuGeo.HU_F0;
import static dev.orbital.hurricane.HuGeo.HU_GA;
import static dev.orbital.hurricane.HuGeo.HU_GR;
import static dev.orbital.hurricane.HuGeo.HU_G;
import static dev.orbital.hurricane.HuGeo.HU_LEN;
import static dev.orbital.hurricane.HuGeo.HU_NR;
import static dev.orbital.hurricane.HuGeo.HU_PAL;
import static dev.orbital.hurricane.HuGeo.HU_PN;
import static dev.orbital.hurricane.HuGeo.HU_R_IN;
import static dev.orbital.hurricane.HuGeo.HU_T;
import static dev.orbital.hurricane.HuGeo.HU_TW;
import static dev.orbital.hurricane.HuGeo.TAU;
import static dev.orbital.hurricane.HuLand.HU_ABOVE;
import static dev.orbital.hurricane.HuLand.HU_BELOW;
import static dev.orbital.hurricane.HuLand.HU_LAND_BY;
import static dev.orbital.hurricane.HuLand.HU_PARTS;
import static dev.orbital.hurricane.HuLand.put;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.Blocks;
import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import dev.orbital.hurricane.HuGeo.Landing;
import dev.orbital.hurricane.HuGeo.TreeRec;
import dev.orbital.hurricane.HuLand.Kinds;
import dev.orbital.hurricane.HuLand.Land;
import dev.orbital.hurricane.HuLand.Pal;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.orbital.util.RustMath;

/**
 * The land's work, a stage at a time (hurricane.rs's `Work`, `hu_work`, `hu_landings`, `table_words`): the reads, their answers,
 * then the edits, the trees and the colours a part of a ring at a time from the middle out; then where everything the storm
 * flings comes down.
 */
final class HuWork {
	/** What a stage of the land's work stops taking on more at (the meter): it then waits for the next. */
	static final long HU_STAGE = 7_000_000L;
	/** How many of the flung blocks come down as real rubble, and the most of a tree's (or a piece's) blocks laid where it lands. */
	static final int HU_RUBBLE = 2400;
	static final int HU_TREE_CAP = 160;

	final Land land = new Land();
	final int[] tags = new int[HU_PARTS];
	int asked, taken;
	/** The part read again (its tag, which part, since when), if one is. */
	boolean retryOn;
	int retryTag, retryPart;
	double retrySince;
	int rnext;
	double rat;
	final ArrayDeque<double[]> sectors = HuLand.sectors();
	final List<TreeRec> trees = new ArrayList<>();
	/** How many trees the pass has been told of, and whether the ring colours have changed since. */
	int told;
	final Pal[] pal = new Pal[HU_NR];
	boolean palDirty;
	/** The block types the pass is told of. */
	final Kinds kinds = HuLand.defaultKinds();
	/** The land's height round the middle, summed with how many, for the pass. */
	final double[] gridSum = new double[HU_GR * HU_GA];
	final int[] gridN = new int[HU_GR * HU_GA];
	boolean gridDirty;
	/** The middle's ground last told the pass. */
	Integer gdyTold;
	double crackLast = -Double.MAX_VALUE;
	int crackTake;
	/** The trees torn up near enough to the player to be heard: (when, x, y, z). */
	List<double[]> cracks = new ArrayList<>();
	/** The columns the flung rubble has come down on (one a column), and how many blocks have landed (for the tests and the log). */
	final Set<Long> rubbleAt = new HashSet<>();
	final long[] landed = new long[2];
	/** The blocks the edits have taken out of the world, by class (for the tests and the log). */
	final long[] gone = new long[8];
	/** How many trees are uprooted whole (at most HU_WHOLE: the special few). */
	int whole;
	/** How many of the rigid groups are pieces of buildings (the rest are trees). */
	int pieces;
	final int gy;
	final boolean terrain;
	final int seed;
	final double[] me;
	boolean done;

	HuWork(int gy, boolean terrain, int seed, double[] me) {
		for (int i = 0; i < HU_NR; i++) {
			pal[i] = new Pal();
		}
		for (int i = 0; i < HU_PARTS; i++) {
			tags[i] = Columns.newTag();
		}
		this.gy = gy;
		this.terrain = terrain;
		this.seed = seed;
		this.me = me;
	}

	/** How far out every column has been read and taken in (short of the first part with columns still missing). */
	double ready() {
		if (taken == tags.length && unloaded() == 0 && !retryOn) {
			return Double.POSITIVE_INFINITY;
		}
		double r = taken == 0 ? 0.0 : HuLand.readReach(taken - 1);
		int first = Integer.MAX_VALUE;
		for (int i = 0; i < land.missing.size(); i++) {
			if (!land.missing.get(i).isEmpty()) {
				first = i;
				break;
			}
		}
		if (retryOn) {
			first = Math.min(first, retryPart);
		}
		if (first == Integer.MAX_VALUE) {
			return r;
		}
		return Math.min(r, first == 0 ? 0.0 : HuLand.readReach(first - 1) - 1.0);
	}

	int unloaded() {
		int n = 0;
		for (List<int[]> m : land.missing) {
			n += m.size();
		}
		return n;
	}

	/** One stage of the land's work. */
	static void work(Plan q, HuWork wk, double now) {
		HuUtil.Meter.reset();
		boolean more;
		{
			int bx = q.bx, bz = q.bz;
			// the reads: two parts a stage, from the middle out
			for (int k = 0; k < 2; k++) {
				if (wk.asked < wk.tags.length) {
					int part = wk.asked;
					q.act((float) now, new Plan.Read(wk.tags[part], HuLand.readColumns(bx, bz, part), HU_BELOW, HU_ABOVE));
					wk.asked++;
				}
			}
			// their answers, as they come
			for (int k = 0; k < 2; k++) {
				if (wk.taken < wk.asked && !HuUtil.Meter.full()) {
					Columns.Answer a = Columns.take(wk.tags[wk.taken]);
					if (a != null) {
						HuLand.takeIn(wk.land, a, bx, bz, wk.taken, wk.gy, false);
						wk.taken++;
					}
				}
			}
			// (the columns not loaded yet, as at a target far off whose chunks were only forceloaded as it fired: asked again a part at a
			// time until they are, or until HU_LAND_BY; their edits go in late as they come)
			if (wk.taken == wk.tags.length) {
				if (wk.retryOn) {
					Columns.Answer a = Columns.take(wk.retryTag);
					if (a != null) {
						HuLand.takeIn(wk.land, a, bx, bz, wk.retryPart, wk.gy, true);
						wk.retryOn = false;
					} else if (now > wk.retrySince + 3.0) {
						wk.retryOn = false;
					}
				}
				int left = wk.unloaded();
				if (left > 0 && now > HU_LAND_BY) {
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "hurricane: {} columns of the land never loaded; left alone there", left);
					for (List<int[]> m : wk.land.missing) {
						m.clear();
					}
				} else if (left > 0 && !wk.retryOn && now >= wk.rat) {
					int n = wk.land.missing.size();
					int part = -1;
					for (int j = 0; j < n; j++) {
						int cand = (wk.rnext + j) % n;
						if (!wk.land.missing.get(cand).isEmpty()) {
							part = cand;
							break;
						}
					}
					if (part >= 0) {
						List<int[]> cols = new ArrayList<>(wk.land.missing.get(part));
						wk.land.missing.get(part).clear();
						HuUtil.Meter.spend(40L * cols.size());
						int tag = Columns.newTag();
						int[] xz = new int[2 * cols.size()];
						for (int i = 0; i < cols.size(); i++) {
							xz[2 * i] = cols.get(i)[0];
							xz[2 * i + 1] = cols.get(i)[1];
						}
						q.act((float) now, new Plan.Read(tag, xz, HU_BELOW, HU_ABOVE));
						wk.retryOn = true;
						wk.retryTag = tag;
						wk.retryPart = part;
						wk.retrySince = now;
						wk.rnext = part + 1;
						wk.rat = now + 0.25;
					}
				}
			}
			// the land's parts, in order from the middle out, as far as it is read (or, once its front is near, with what is known of
			// it); the columns that came in late after them
			// (some 900 columns a stage, and none once the stage has done well over a third of a tick's work)
			double budget = 900.0;
			double ready = wk.ready();
			while (budget > 0.0 && HuUtil.Meter.spent() < HU_STAGE) {
				double[] sec = wk.sectors.peekFirst();
				if (sec == null) {
					break;
				}
				double f = HuGeo.frontT(Math.max(sec[0], HU_R_IN));
				double due = (Double.isNaN(f) ? HU_F0 : f) - 1.5;
				if (ready < sec[1] + 4.0 && !(wk.taken == wk.tags.length && now >= due)) {
					break;
				}
				wk.sectors.pollFirst();
				int[] cells = HuLand.sectorCells(bx, bz, sec);
				budget -= (double) (cells.length / 2);
				Blocks b = new Blocks();
				// (the buildings' walls, a little after their roofs)
				Blocks b2 = new Blocks();
				Map<Long, Double> at = new HashMap<>();
				for (int i = 0; i < cells.length; i += 2) {
					int x = cells[i], z = cells[i + 1];
					double t0 = HuLand.chunkT(bx, bz, x, z);
					if (Double.isNaN(t0)) {
						continue;
					}
					double t = Math.max(t0, now + 0.1);
					int before = b.runs.size(), before2 = b2.runs.size();
					HuColumn.column(wk, b, b2, bx, bz, x, z, t);
					int k = Land.idx(bx, bz, x, z);
					if (k >= 0) {
						wk.land.done[k] = true;
					}
					if (b.runs.size() > before || b2.runs.size() > before2) {
						at.put(RustMath.key(x, z), t);
					}
				}
				HuUtil.Meter.spend(200L * b.runs.size());
				for (Blocks.Timed e : b.splitBy((x, z) -> (float) (double) at.getOrDefault(RustMath.key(x, z), now + 0.1))) {
					q.blocks(e.t(), e.blocks());
				}
				if (!b2.runs.isEmpty()) {
					HuUtil.Meter.spend(200L * b2.runs.size());
					for (Blocks.Timed e : b2.splitBy((x, z) -> (float) (at.getOrDefault(RustMath.key(x, z), now + 0.1) + HuLand.wallDelay(bx, bz, x, z)))) {
						q.blocks(e.t(), e.blocks());
					}
				}
			}
			if (!wk.land.late.isEmpty() && HuUtil.Meter.spent() < HU_STAGE) {
				int n = Math.min(wk.land.late.size(), 1500);
				List<int[]> cols = new ArrayList<>(wk.land.late.subList(0, n));
				wk.land.late.subList(0, n).clear();
				Blocks b = new Blocks();
				Blocks b2 = new Blocks();
				for (int[] c : cols) {
					HuColumn.column(wk, b, b2, bx, bz, c[0], c[1], now + 0.1);
				}
				if (!b.runs.isEmpty()) {
					q.blocks((float) (now + 0.1), b);
				}
				if (!b2.runs.isEmpty()) {
					q.blocks((float) (now + 1.1), b2);
				}
			}
			tableWords(q, wk, (float) now);
			// (the trees' cracks heard where they are torn up near the player, no two within 0.7 s, never the same take twice running:
			// the game fades each with its distance)
			if (!wk.cracks.isEmpty()) {
				List<double[]> ts = wk.cracks;
				wk.cracks = new ArrayList<>();
				ts.sort((a, c) -> Double.compare(a[0], c[0]));
				for (double[] e : ts) {
					double t = e[0];
					if (t - wk.crackLast > 0.7) {
						int k = (int) (Integer.toUnsignedLong(RustMath.u32(mh(RustMath.u32(t * 100.0), wk.seed, 0x5a) * 4.0)) % 4) + 1;
						if (k == wk.crackTake) {
							k = k % 4 + 1;
						}
						wk.crackTake = k;
						float pitch = 0.9f + 0.2f * (float) mh(RustMath.u32(t * 10.0), wk.seed, 0x5b);
						q.at((float) t, "playsound orbitallaser:hurricane.crack" + k + " block @s " + Plan.num(e[1]) + " " + Plan.num(e[2]) + " " + Plan.num(e[3])
								+ " 0.8 " + HuUtil.num(pitch));
						wk.crackLast = t;
					}
				}
			}
			if (wk.sectors.isEmpty() && wk.taken == wk.tags.length && wk.unloaded() == 0 && !wk.retryOn && wk.land.late.isEmpty() && !wk.done) {
				wk.done = true;
			}
			more = !wk.done && now < HU_LAND_BY + 8.0;
		}
		if (more) {
			q.later((float) (now + 0.05), q2 -> work(q2, wk, now + 0.05));
		} else {
			// where everything it flings comes down: the trees and the pieces of buildings, and the rubble
			q.later((float) (now + 0.05), q2 -> landings(q2, wk, 0, 0, now + 0.05));
		}
	}

	/** The pass's words for the trees from `told` on (and how many there are), the rings' colours and the land's height. */
	static void tableWords(Plan q, HuWork w, float now) {
		// (the middle's ground, as read: the designator may have hit a treetop)
		if (w.gdyTold == null || w.gdyTold != w.land.gdy0) {
			q.act(now, new Plan.Words(1, new int[] {Float.floatToRawIntBits((float) w.land.gdy0)}));
			w.gdyTold = w.land.gdy0;
		}
		if (w.trees.size() > w.told) {
			int[] words = new int[HU_TW * (w.trees.size() - w.told)];
			for (int i = w.told; i < w.trees.size(); i++) {
				System.arraycopy(w.trees.get(i).words(), 0, words, HU_TW * (i - w.told), HU_TW);
			}
			HuUtil.Meter.spend(200L * words.length);
			q.act(now, new Plan.Words(HU_T + HU_TW * w.told, words));
			q.act(now, new Plan.Words(0, new int[] {Float.floatToRawIntBits((float) w.trees.size())}));
			w.told = w.trees.size();
		}
		if (w.palDirty) {
			int[] words = new int[HU_NR * HU_PN];
			for (int k = 0; k < HU_NR; k++) {
				Pal p = w.pal[k];
				for (int j = 0; j < HU_PN; j++) {
					// (a ring with few blocks of its own sampled borrows its inner neighbour's)
					int e = -1;
					if (!p.keep.isEmpty()) {
						e = (int) p.keep.get(j % p.keep.size())[1];
					} else {
						for (int kk = k - 1; kk >= 0; kk--) {
							Pal pk = w.pal[kk];
							if (!pk.keep.isEmpty()) {
								e = (int) pk.keep.get(j % pk.keep.size())[1];
								break;
							}
						}
					}
					words[k * HU_PN + j] = Math.max(e, 0);
				}
			}
			HuUtil.Meter.spend(100L * words.length);
			q.act(now, new Plan.Words(HU_PAL, words));
			w.palDirty = false;
		}
		if (w.kinds.list.size() > w.kinds.told) {
			int from = w.kinds.told;
			int[] words = new int[HU_BKW * (w.kinds.list.size() - from)];
			for (int i = from; i < w.kinds.list.size(); i++) {
				int[] e = w.kinds.list.get(i);
				System.arraycopy(HuBlocks.words(e[0], e[1], e[2]), 0, words, HU_BKW * (i - from), HU_BKW);
			}
			q.act(now, new Plan.Words(HU_BK + HU_BKW * from, words));
			w.kinds.told = w.kinds.list.size();
			q.act(now, new Plan.Words(3, new int[] {w.kinds.told}));
		}
		if (w.gridDirty) {
			int[] words = new int[w.gridSum.length];
			for (int i = 0; i < words.length; i++) {
				words[i] = w.gridN[i] == 0 ? Float.floatToRawIntBits(Float.NaN) : Float.floatToRawIntBits((float) (w.gridSum[i] / (double) w.gridN[i]));
			}
			q.act(now, new Plan.Words(HU_G, words));
			w.gridDirty = false;
		}
	}

	// ---- where it all comes down ----

	/** A trunk's block lying along x or z (a log's, wood's, stem's or hyphae's axis; as it is otherwise). */
	static String lying(int b, boolean alongX) {
		String n = BlockTable.BLOCKS.get(b).name();
		boolean axis = n.endsWith("_log") || n.endsWith("_wood") || (n.endsWith("_stem") && !n.contains("mushroom")) || n.endsWith("_hyphae")
				|| n.endsWith("bamboo_block");
		return axis ? n + "[axis=" + (alongX ? "x" : "z") + "]" : n;
	}

	/** A block as it is laid down: leaves that don't decay. */
	static String laid(int b) {
		String n = BlockTable.BLOCKS.get(b).name();
		return n.endsWith("_leaves") ? n + "[persistent=true]" : n;
	}

	/** Whether a block torn up can come back down as rubble: the land's own ground, wood, leaves, a building's whole blocks. */
	static boolean rubbleOk(int b) {
		BlockTable.Block k = HuBlocks.get(b);
		return k != null && ((k.cls() >= 2 && k.cls() <= 4) || HuBlocks.whole(b));
	}

	/** How far out the pass's flung blocks have come down from their ring's middle, those that were `y0` up as they were flung, `s` seconds after. */
	static double flungOut(double y0, double s) {
		return (0.08 * y0 + 0.00045 * y0 * y0) * 1.2 + 9.0 * s;
	}

	/** How long a flung block `y0` up takes to come down to its ground (y0 + 4 s - 7 s^2 = 0, as the pass's hu_flung). */
	static double flungDown(double y0) {
		return (4.0 + StrictMath.sqrt(16.0 + 28.0 * Math.max(y0, 0.0))) / 14.0;
	}

	/**
	 * Where everything the storm flings comes down, a stage at a time (from tree `i`, then rubble `k`): each tree and piece of a
	 * building lands as real blocks lying where the pass lays it (`tree_landing`, `tree_cells`; the pass told again where its landing
	 * has changed since it was torn up), and HU_RUBBLE blocks from the rings' samples come down one a column where the pass's flung
	 * blocks come down (`flung_out`), on the real ground as the strike leaves it, never into water. Each only into air, and never
	 * where the player stands.
	 */
	static void landings(Plan q, HuWork wk, int i, int k, double now) {
		HuUtil.Meter.reset();
		int bx = q.bx, bz = q.bz;
		int gy = wk.gy;
		int seed = wk.seed;
		// (what it gives counts as the stage's work too, a thousand a run)
		long made = 0;
		while (i < wk.trees.size() && HuUtil.Meter.spent() + made < HU_STAGE) {
			TreeRec tr = wk.trees.get(i).copy();
			double g0 = tr.gdy;
			Landing l = HuGeo.treeLanding(tr, i, seed, (x, z) -> {
				HuLand.Top v = HuLand.leftTop(wk, bx, bz, x, z);
				return v == null ? g0 : v.y();
			});
			if (l != null) {
				if (Math.abs(l.t - tr.tLand) > 1e-6 || Math.abs(l.yl - tr.yl) > 1e-6 || Math.abs(l.yaw - tr.yaw) > 1e-6) {
					tr.tLand = l.t;
					tr.yl = l.yl;
					tr.yaw = l.yaw;
					int[] words = tr.words();
					q.act((float) now, new Plan.Words(HU_T + HU_TW * i + 25, new int[] {words[25], words[26], words[27]}));
					wk.trees.set(i, tr.copy());
				}
				if (wk.terrain && HuBlocks.get(tr.wood) != null && HuBlocks.get(tr.leaf) != null) {
					boolean alongX = Math.abs(l.d[0]) >= Math.abs(l.d[1]);
					String log = lying(tr.wood, alongX), leaf = laid(tr.leaf);
					Blocks b = new Blocks();
					b.clearOfPlayer = true;
					for (HuGeo.Cell p : HuGeo.treeCells(tr, l, HU_TREE_CAP)) {
						put(b, bx + p.x(), bz + p.z(), gy + p.y(), gy + p.y(), p.trunk() ? log : leaf, "minecraft:air");
					}
					wk.landed[0] += b.runs.size();
					made += 1_000L * b.runs.size();
					if (!b.runs.isEmpty()) {
						q.blocks((float) Math.max(l.t, now + 0.05), b);
					}
				}
			}
			i++;
		}
		if (i >= wk.trees.size() && wk.terrain && k < HU_RUBBLE) {
			// (each ring's share by how many blocks fly round in it)
			double[] wt = new double[HU_NR];
			double sum = 0.0;
			for (int n = 0; n < HU_NR; n++) {
				double r = HuGeo.ringR(n);
				wt[n] = wk.pal[n].keep.isEmpty() ? 0.0 : Math.floor(TAU * r / HuGeo.HU_CELL) * HuGeo.ringH(r) / HuGeo.HU_CELL * HuGeo.ringDens(r);
				sum += wt[n];
			}
			if (sum <= 0.0) {
				// (nothing was torn up to come down)
				k = HU_RUBBLE;
			}
			Blocks b = new Blocks();
			b.clearOfPlayer = true;
			Map<Long, Double> when = new HashMap<>();
			while (k < HU_RUBBLE && sum > 0.0 && HuUtil.Meter.spent() + made < HU_STAGE) {
				int n = k;
				k++;
				HuUtil.Meter.spend(1_500);
				double u = mh(n, seed, 0x81) * sum;
				int ring = -1;
				for (int j = 0; j < HU_NR; j++) {
					u -= wt[j];
					if (u < 0.0) {
						ring = j;
						break;
					}
				}
				if (ring < 0) {
					continue;
				}
				double y0 = HuGeo.ringH(HuGeo.ringR(ring)) * mh(n, seed, 0x82);
				double a = TAU * mh(n, seed, 0x83);
				double s = flungDown(y0);
				double r = HuGeo.ringR(ring) + flungOut(y0, s);
				double xo = r * StrictMath.cos(a), zo = r * StrictMath.sin(a);
				HuLand.Top top = HuLand.leftTop(wk, bx, bz, xo, zo);
				if (top == null) {
					continue;
				}
				int x = (int) Math.floor((double) bx + 0.5 + xo), z = (int) Math.floor((double) bz + 0.5 + zo);
				if (top.water() || wk.rubbleAt.contains(RustMath.key(x, z))) {
					continue;
				}
				List<double[]> keep = wk.pal[ring].keep;
				int j0 = (int) (mh(n, seed, 0x84) * (double) keep.size());
				int blk = -1;
				for (int j = 0; j < keep.size(); j++) {
					int cand = (int) keep.get((j0 + j) % keep.size())[2];
					if (rubbleOk(cand)) {
						blk = cand;
						break;
					}
				}
				if (blk < 0) {
					continue;
				}
				wk.rubbleAt.add(RustMath.key(x, z));
				int y = gy + (int) RustMath.round(top.y());
				put(b, x, z, y, y, laid(blk), "minecraft:air");
				when.put(RustMath.key(x, z), HU_FLING + s);
				wk.landed[1]++;
				made += 1_000;
			}
			HuUtil.Meter.spend(200L * b.runs.size());
			final double nowF = now;
			for (Blocks.Timed e : b.splitBy((x, z) -> (float) Math.max(when.getOrDefault(RustMath.key(x, z), HU_FLING), nowF + 0.05))) {
				q.blocks(e.t(), e.blocks());
			}
		}
		boolean doneNow = (i >= wk.trees.size() && (k >= HU_RUBBLE || !wk.terrain)) || now > (double) HU_LEN;
		if (doneNow) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "hurricane: {} blocks of trees and buildings and {} of rubble land", wk.landed[0], wk.landed[1]);
		} else {
			int fi = i, fk = k;
			q.later((float) (now + 0.05), q2 -> landings(q2, wk, fi, fk, now + 0.05));
		}
	}
}
