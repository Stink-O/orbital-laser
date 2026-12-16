package dev.orbital.earthquake;

import dev.orbital.util.RustMath;
import static dev.orbital.earthquake.EqLand.*;
import static dev.orbital.earthquake.EqLandStrata.F_MAIN;
import static dev.orbital.earthquake.EqLandStrata.F_SOIL;
import static dev.orbital.earthquake.EqLandStrata.SIDE_RELIEF;
import static dev.orbital.earthquake.EqLandStrata.onlyOpen;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.earthquake.EqLandStrata.Wall;
import dev.orbital.earthquake.EqTrees.EqSlab;
import dev.orbital.earthquake.EqTrees.EqTree;
import dev.orbital.earthquake.EqTrees.Kind;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * The Earthquake land's work, second half (strike/eq_land.rs's `Work` and `stage_parts`): the land at rest, the trees that fall, and
 * a stage. EqLandCut holds the state, the cut and the read.
 */
final class EqLandWork extends EqLandCut {
	EqLandWork(EqPlates pl, double[] me) {
		super(pl, me);
	}

	// ---- the land at rest ---------------------------------------------------------------------------------------------------------

	/** A source column's ground (one over its highest block that is the land): a wall lined over a lake, the lake's bed. */
	int srcGround(int s) {
		Wall wl = walls.get(s);
		if (wl != null) {
			if (wl.rim1 >= wl.rim0) {
				return wl.rim0;
			}
			if ((wl.flags & F_SOIL) != 0) {
				return wl.gnd;
			}
		}
		return base[s] + Math.max(gnd[s], 1);
	}

	/** A column's outcome at rest, and its ground there (NOT for a gap): {outcome, ground}. */
	int[] decide(int c) {
		int pc = plate[c];
		if (pc == P_UNSET) {
			return new int[] {W_UNSET, NOT};
		}
		boolean cut = cutk[c] != 0;
		if (base[c] == NOT) {
			return new int[] {W_LEAVE, NOT};
		}
		int x = xOf(c), z = zOf(c);
		int[] best = null;
		if (!cut && (pc == P_FIXED || !moved[pc])) {
			best = take(best, new int[] {srcGround(c), 0, Math.min(pc, np), W_SELF});
		}
		for (int i = 0; i < np; i++) {
			if (!moved[i]) {
				continue;
			}
			int[] o = offs[i];
			int s = idx(x - o[0], z - o[2]);
			if (s < 0) {
				continue;
			}
			if (plate[s] != i) {
				continue;
			}
			if (base[s] == NOT) {
				return new int[] {W_LEAVE, NOT};
			}
			best = take(best, new int[] {srcGround(s) + o[1], o[1], i, i});
		}
		if (best == null) {
			return new int[] {W_GAP, NOT};
		}
		return new int[] {best[3], (short) Math.max(-64, Math.min(400, best[0]))};
	}

	private static int[] take(int[] best, int[] cand) {
		return best == null || beats(cand, best) ? cand : best;
	}

	private static boolean beats(int[] a, int[] b) {
		if (Math.abs(a[0] - b[0]) > 2) {
			return a[0] > b[0];
		} else if (a[1] != b[1]) {
			return a[1] > b[1];
		}
		return a[2] < b[2];
	}

	void canyonSeed(int c) {
		if (cdist == null) {
			cdist = new char[win.length];
			Arrays.fill(cdist, (char) 0xFFFF);
			EqUtil.Meter.spend((long) win.length * 4);
		}
		cdist[c] = 0;
		top[c] = canyonFloor(c);
		cq.addLast(c);
	}

	/** The canyon's spread, so much a stage: whether it is all found. */
	boolean canyon() {
		while (!cq.isEmpty()) {
			int c = cq.pollFirst();
			EqUtil.Meter.spend(GAP_COL);
			win[c] = W_CANYON;
			int x = xOf(c), z = zOf(c);
			for (int[] d : FOUR) {
				int m = idx(x + d[0], z + d[1]);
				// (but where a block of the low side comes to rest with its plate: the bay it leaves is the canyon's all the way to the
				// land behind it, though a step's cut lay there)
				if (m >= 0 && win[m] == W_GAP && (cutk[m] != 1 || bayRest.contains(RustMath.key(x + d[0], z + d[1]))) && cdist[m] == 0xFFFF
						&& cdist[c] < CANYON_REACH) {
					cdist[m] = (char) (cdist[c] + 1);
					top[m] = cutk[m] == 2 ? canyonFloor(m) : top[c];
					cq.addLast(m);
				} else if (m >= 0 && cdist[m] == 0xFFFF) {
					// (beside the canyon and not of it: lined with rock as deep as the lake, so the lava stays in the canyon)
					lakek[m] |= LINED;
				}
			}
			if (EqUtil.Meter.spent() >= cap) {
				return false;
			}
		}
		cdist = null;
		return true;
	}

	/** A canyon column's floor (the lava lies in the two blocks over it). */
	short canyonFloor(int c) {
		if (lake != Integer.MIN_VALUE) {
			return (short) (lake - 2);
		}
		return (short) (cutf[c] + 3 + Integer.remainderUnsigned(EqUtil.h(pl.seed, c, 97), 3));
	}

	/** A rubble gap's top: two to four under the lower of the land beside it, higher toward the higher side. */
	short rubbleTop(int c) {
		int x = xOf(c), z = zOf(c);
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, nlow = 99, nhigh = 99;
		int mlow = -1;
		for (int[] d : FOUR) {
			for (int k = 1; k <= 24; k++) {
				int m = idx(x + d[0] * k, z + d[1] * k);
				if (m < 0) {
					break;
				}
				EqUtil.Meter.spend(40);
				int wm = win[m];
				if (wm == W_GAP || wm == W_RUBBLE || wm == W_CANYON) {
					continue;
				}
				if (wm == W_SELF || wm < np) {
					int t = top[m];
					if (t < low) {
						low = t;
						nlow = k;
						mlow = m;
					}
					if (t > high) {
						high = t;
						nhigh = k;
					}
				}
				break;
			}
		}
		if (low == Integer.MAX_VALUE) {
			int own = base[c] != NOT && cutk[c] == 0 ? base[c] + BELOW - 4 : cutf[c] + 30;
			return (short) own;
		}
		int toward = nhigh < nlow ? 2 : nhigh == nlow ? 1 : 0;
		int h = EqUtil.h(pl.seed, c, 98);
		// (the water over the lower side, where its land came from: the gap is filled with it up to its top once the land is in)
		EqUtil.Meter.spend(300);
		int mx = xOf(mlow), mz = zOf(mlow);
		int wm = win[mlow];
		int sx = wm < np ? mx - offs[wm][0] : mx, sz = wm < np ? mz - offs[wm][2] : mz;
		int wt = EqLandGround.water(sx, sz);
		int wet = Math.max(wt == Integer.MIN_VALUE ? 0 : wt, 0);
		if (wet > 0) {
			gapWet.put(c, (short) (low + wet));
		}
		return (short) Math.min(low - 4 + toward + (h & 1), high - 2);
	}

	private boolean land(int wn) {
		return wn == W_SELF || wn < np || wn == W_RUBBLE;
	}

	/** Scree heaped at the foot of each step down from column c. */
	void screeFrom(int c) {
		int t = top[c];
		if (!land(win[c])) {
			return;
		}
		int x = xOf(c), z = zOf(c);
		for (int[] d : FOUR) {
			int n = idx(x + d[0], z + d[1]);
			if (n < 0) {
				continue;
			}
			if (!land(win[n])) {
				continue;
			}
			int tn = top[n];
			int step = t - tn;
			if (step < 6) {
				continue;
			}
			int h = EqUtil.h(pl.seed, c ^ Integer.rotateLeft(n, 16), 99);
			int h0 = Math.max(2, Math.min(SCREE_MAX, step / 3 + (h & 1)));
			for (int dd = 1; dd <= h0; dd++) {
				int m = idx(x + d[0] * dd, z + d[1] * dd);
				if (m < 0) {
					break;
				}
				if (!land(win[m]) || top[m] > tn + 1) {
					break;
				}
				int s = h0 - dd + 1;
				if (s > scree[m]) {
					scree[m] = s;
				}
			}
		}
	}

	private String atBlock(int x, int z, int y, List<String> nm) {
		int n = idx(x, z);
		if (n < 0 || base[n] == NOT) {
			return null;
		}
		return srcBlock(n, y, nm);
	}

	private static boolean isLog(String b) {
		return b != null && treeKind(b) == Kind.LOG;
	}

	private boolean lone(int x, int z, int y, String name, List<String> nm) {
		return name.equals(atBlock(x, z, y, nm)) && !isLog(atBlock(x, z, y + 1, nm)) && !isLog(atBlock(x, z, y - 1, nm));
	}

	private boolean onLand(int x, int z, int y, List<String> nm) {
		String b = atBlock(x, z, y - 1, nm);
		return b != null && !stands(b);
	}

	/** The log `name` at (sx, y, sz) of the land as read, alone in its column, named with the way it lies if it is a fallen tree's. */
	String lyingLog(int sx, int sz, int y, String name, List<String> nm) {
		boolean bx = name.equals(atBlock(sx + 1, sz, y, nm)) || name.equals(atBlock(sx - 1, sz, y, nm));
		boolean bz = name.equals(atBlock(sx, sz + 1, y, nm)) || name.equals(atBlock(sx, sz - 1, y, nm));
		int dx, dz;
		String way;
		if (bx && !bz) {
			dx = 1;
			dz = 0;
			way = "x";
		} else if (!bx && bz) {
			dx = 0;
			dz = 1;
			way = "z";
		} else {
			return null;
		}
		EqUtil.Meter.spend(3 * LYING_LOG);
		int n = 1, grounded = onLand(sx, sz, y, nm) ? 1 : 0;
		if (!lone(sx, sz, y, name, nm)) {
			return null;
		}
		for (int sgn : new int[] {-1, 1}) {
			for (int k = 1; k <= 12; k++) {
				int x = sx + sgn * k * dx, z = sz + sgn * k * dz;
				if (!lone(x, z, y, name, nm)) {
					break;
				}
				// (none of it beside the row: two rows side by side are no fallen tree)
				if (name.equals(atBlock(x + dz, z + dx, y, nm)) || name.equals(atBlock(x - dz, z - dx, y, nm))) {
					return null;
				}
				n += 1;
				grounded += onLand(x, z, y, nm) ? 1 : 0;
			}
		}
		if (n < 3 || grounded < 2) {
			return null;
		}
		int i = names.id(name + "[axis=" + way + "]");
		return names.list.get(i);
	}

	String srcBlock(int s, int y, List<String> nm) {
		int at = base[s];
		int[] rb = rle.block(slot[s], nrun[s]);
		if (rb != null) {
			int o = Runs.off(slot[s]);
			for (int q = 0; q < nrun[s]; q++) {
				int r = rb[o + q];
				int len = r & 0xff;
				if (y < at + len) {
					int id = r >>> 8;
					return id < nm.size() ? nm.get(id) : "minecraft:air";
				}
				at += len;
			}
		}
		return "minecraft:air";
	}

	/** Column c's blocks as read, an id each from its base up. */
	int[] colIds(int c) {
		IntList v = new IntList();
		int[] rb = rle.block(slot[c], nrun[c]);
		if (rb != null) {
			int o = Runs.off(slot[c]);
			for (int q = 0; q < nrun[c]; q++) {
				int r = rb[o + q];
				for (int k = 0; k < (r & 0xff); k++) {
					v.add(r >>> 8);
				}
			}
		}
		return Arrays.copyOf(v.a, v.n);
	}

	/** Column c's blocks read made `ids` (the trees that fall): its runs again, its highest block kept as high as before. */
	void setCol(int c, int[] ids) {
		slot[c] = rle.start(ids.length);
		int n = 0, h = 0;
		int k = 0;
		while (k < ids.length) {
			int id = ids[k];
			int len = 1;
			while (k + len < ids.length && ids[k + len] == id && len < 255) {
				len += 1;
			}
			rle.push(id << 8 | len);
			n += 1;
			if (id != 0) {
				h = k + len;
			}
			k += len;
		}
		nrun[c] = n;
		hi[c] = Math.max(hi[c], h);
	}

	/** The land as read, for the trees' finding: each column's blocks as they are looked at, kept. */
	final class Looker implements EqTrees.Look {
		final List<String> nm;
		final Kind[] kinds;
		final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Col> cols = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
		private final Col none = new Col(0, 0, 0, null);

		Looker(List<String> nm, Kind[] kinds) {
			this.nm = nm;
			this.kinds = kinds;
		}

		Col col(int x, int z) {
			long key = RustMath.key(x, z);
			Col got = cols.get(key);
			if (got == null) {
				int c = idx(x, z);
				if (c < 0 || base[c] == NOT) {
					got = none;
				} else {
					EqUtil.Meter.spend(TREE_DECODE);
					got = new Col(x, z, base[c], colIds(c));
				}
				cols.put(key, got);
			}
			return got == none ? null : got;
		}

		/** The id at block b (-1: none). */
		int idAt(int x, int y, int z) {
			Col c = col(x, z);
			if (c == null) {
				return -1;
			}
			int k = y - c.base();
			return k >= 0 && k < c.ids().length ? c.ids()[k] : -1;
		}

		@Override
		public Kind kind(int x, int y, int z) {
			EqUtil.Meter.spend(TREE_KIND);
			int id = idAt(x, y, z);
			if (id < 0) {
				return Kind.OTHER;
			}
			if (id < kinds.length) {
				return kinds[id];
			}
			return treeKind(id < nm.size() ? nm.get(id) : "minecraft:air");
		}

		@Override
		public int ground(int x, int z) {
			int c = idx(x, z);
			if (c < 0 || base[c] == NOT) {
				return EqTrees.NO_GROUND;
			}
			return base[c] + Math.max(gnd[c], 1);
		}

		@Override
		public int plate(int x, int z) {
			int c = idx(x, z);
			if (c < 0) {
				return -1;
			}
			int p = plate[c];
			return p < np && cutk[c] == 0 && base[c] != NOT && !walls.containsKey(c) ? p : -1;
		}
	}

	private static double dist(double x, double z, double[] m) {
		return EqUtil.hypot64(x - m[0], z - m[1]);
	}

	private double[] walkerOr() {
		double[] wk = EqLand.walker;
		return wk != null ? wk : walkAt;
	}

	/**
	 * The trees that fall (`tree_stage`): the trunks within EQ_TREE_REACH of the target on plates that move EQ_TREE_MOVE or more, then
	 * each looked at in a seeded order, the ones that can fall kept, then those round one place taken. Whether it is done.
	 */
	boolean treeStage(float now) {
		int reach = (int) EqTrees.EQ_TREE_REACH;
		if (!trees.started) {
			trees = new Trees();
			trees.row = -reach;
			trees.fix = -(reach + TREE_ROOM);
			trees.started = true;
		}
		// (the plates of the columns beside the cut, where the trees are looked for: the rest's are worked out later)
		int farR = reach + TREE_ROOM;
		while (trees.fix <= farR) {
			if (EqUtil.Meter.spent() >= cap) {
				return false;
			}
			int dz = trees.fix;
			trees.fix += 1;
			int h = (int) Math.sqrt((double) (farR * farR - dz * dz));
			EqUtil.Meter.spend(40L * (2 * h + 1));
			for (int dx = -h; dx <= h; dx++) {
				int x = cx + dx, z = cz + dz;
				int c = idx(x, z);
				if (c >= 0 && plate[c] == P_LATER) {
					countedEval();
					int i = pl.column(x, z);
					plate[c] = i < 0 ? P_FIXED : i;
				}
			}
		}
		boolean[] big = new boolean[np];
		for (int i = 0; i < np; i++) {
			int[] o = offs[i];
			big[i] = Math.sqrt((double) (o[0] * o[0] + o[1] * o[1] + o[2] * o[2])) >= (double) EqTrees.EQ_TREE_MOVE;
		}
		List<String> nm = new ArrayList<>(names.list);
		Kind[] kinds = new Kind[nm.size()];
		boolean[] logs = new boolean[nm.size()];
		for (int i = 0; i < kinds.length; i++) {
			kinds[i] = treeKind(nm.get(i));
			logs[i] = kinds[i] == Kind.LOG;
		}
		EqUtil.Meter.spend(1_500L * nm.size());
		while (trees.row <= reach) {
			if (EqUtil.Meter.spent() >= cap) {
				return false;
			}
			int dz = trees.row;
			trees.row += 1;
			int h = (int) Math.sqrt((double) (reach * reach - dz * dz));
			EqUtil.Meter.spend(TREE_COL * (2 * h + 1));
			for (int dx = -h; dx <= h; dx++) {
				int x = cx + dx, z = cz + dz;
				int c = idx(x, z);
				if (c < 0) {
					continue;
				}
				int p = plate[c];
				if (p >= np || !big[p] || base[c] == NOT || cutk[c] != 0) {
					continue;
				}
				// (the logs from the column's ground up)
				int g = Math.max(gnd[c], 1);
				int at = 0, n = 0;
				int[] rb = rle.block(slot[c], nrun[c]);
				if (rb != null) {
					int o = Runs.off(slot[c]);
					for (int q = 0; q < nrun[c]; q++) {
						int r = rb[o + q];
						int len = r & 0xff;
						int end = at + len;
						if (end > g) {
							int id = r >>> 8;
							boolean log = id < logs.length && logs[id];
							if (!log) {
								break;
							}
							n += end - Math.max(at, g);
						}
						at = end;
					}
				}
				if (n >= EqTrees.EQ_TREE_LOGS_MIN && n <= EqTrees.EQ_TREE_LOGS_MAX) {
					int hs = EqUtil.h(pl.seed, x * 0x9e37_79b9 ^ z * 0x85eb_ca77, 410);
					trees.sitesH.add(hs);
					trees.sitesC.add(c);
					trees.sitesN.add(n);
				}
			}
		}
		if (!trees.sorted) {
			int ns = trees.sitesH.size();
			EqUtil.Meter.spend(200L * ns);
			int[][] sites = new int[ns][];
			for (int i = 0; i < ns; i++) {
				sites[i] = new int[] {trees.sitesH.get(i), trees.sitesC.get(i), trees.sitesN.get(i)};
			}
			// (in a seeded order; from the player out when they stand where trees are looked for)
			double[] m = walkerOr();
			if (m != null && EqUtil.hypot64(m[0] - (double) cx, m[1] - (double) cz) <= (double) (EqTrees.EQ_TREE_REACH + EQ_TREE_SEEN)) {
				trees.from = m;
				Arrays.sort(sites, (p, q) -> {
					int dp = distKey(p[1], m), dq = distKey(q[1], m);
					if (dp != dq) {
						return Integer.compareUnsigned(dp, dq);
					}
					return Integer.compareUnsigned(p[0], q[0]);
				});
			} else {
				Arrays.sort(sites, (p, q) -> {
					int c = Integer.compareUnsigned(p[0], q[0]);
					if (c != 0) {
						return c;
					}
					c = Integer.compareUnsigned(p[1], q[1]);
					return c != 0 ? c : Integer.compare(p[2], q[2]);
				});
			}
			trees.sites = sites;
			trees.sorted = true;
		}
		while (trees.next < Math.min(trees.sites.length, EQ_TREE_LOOKS) && trees.cands.size() < EQ_TREE_CANDS) {
			if (EqUtil.Meter.spent() + TREE_EVAL + TREE_EDIT >= cap) {
				return false;
			}
			// (round the player every one found is taken: no more looked for than fall)
			if (trees.from != null && !trees.cands.isEmpty()) {
				EqTree first = trees.cands.get(0).t();
				if (trees.cands.size() >= EqTrees.EQ_TREES && dist((double) first.h()[0] + 0.5, (double) first.h()[2] + 0.5, trees.from) <= (double) EQ_TREE_CLUSTER) {
					break;
				}
			}
			int[] site = trees.sites[trees.next];
			int hs = site[0], c = site[1], n = site[2];
			int x = xOf(c), z = zOf(c);
			// (from the player out: past the reach of the ones taken, none is)
			if (trees.from != null && !trees.cands.isEmpty()) {
				EqTree first = trees.cands.get(0).t();
				double d0 = dist((double) first.h()[0] + 0.5, (double) first.h()[2] + 0.5, trees.from);
				double farD = d0 <= (double) EQ_TREE_CLUSTER ? 0.0 : d0;
				if (d0 <= (double) EQ_TREE_SEEN && dist((double) x + 0.5, (double) z + 0.5, trees.from) > farD + (double) EQ_TREE_CLUSTER + 4.0) {
					break;
				}
			}
			trees.next += 1;
			EqUtil.Meter.spend(TREE_EVAL);
			int p = plate[c];
			int g = base[c] + Math.max(gnd[c], 1);
			Looker look = new Looker(nm, kinds);
			Cand found = null;
			EqTree t = EqTrees.at(look, new int[] {x, g, z}, n, p, EqTrees.ways(offs[p], hs));
			if (t != null) {
				found = candOf(look, t, p, hs, now, nm);
			}
			if (found != null) {
				trees.cands.add(found);
			}
		}
		// (those round one place: the copy the warp turns them in is the land within a circle round them all)
		List<Cand> cands = trees.cands;
		trees.cands = new ArrayList<>();
		EqUtil.Meter.spend(200L * cands.size() * cands.size());
		double[] dense = null;
		int bestCount = -1;
		for (int i = 0; i < cands.size(); i++) {
			double[] ai = centre(cands.get(i).t());
			int cnt = 0;
			for (Cand b : cands) {
				if (near(ai, b.t())) {
					cnt++;
				}
			}
			// (the most, the first of equals)
			if (cnt > bestCount) {
				bestCount = cnt;
				dense = ai;
			}
		}
		double[] me = walkerOr();
		EqTree seen = null;
		double seenD = Double.MAX_VALUE;
		for (Cand cd : cands) {
			double d = fromMe(cd.t(), me);
			if (seen == null || d < seenD) {
				seen = cd.t();
				seenD = d;
			}
		}
		if (seen != null && !(seenD <= (double) EQ_TREE_SEEN)) {
			seen = null;
		}
		double[] mid;
		if (seen != null && me != null && fromMe(seen, me) <= (double) EQ_TREE_CLUSTER) {
			mid = me;
		} else if (seen != null) {
			mid = centre(seen);
		} else {
			mid = dense;
		}
		int found = cands.size();
		for (Cand cd : cands) {
			if (trees.taken.size() >= EqTrees.EQ_TREES || mid == null || !near(mid, cd.t())) {
				continue;
			}
			// (its time again now it is taken: the looking took some ticks, and none starts to fall before it is known)
			float t0 = EqTrees.when(pl, cd.t().plate(), now, cd.hs());
			if (Float.isNaN(t0)) {
				continue;
			}
			EqTree t = cd.t().withT0(t0);
			trees.taken.add(t);
			for (Col col : cd.cols()) {
				int k = idx(col.x(), col.z());
				if (k >= 0) {
					setCol(k, col.ids());
				}
			}
		}
		for (EqTree t : trees.taken) {
			treeLog(t);
		}
		EqTrees.publish(trees.taken, new int[] {pl.block[0], pl.block[1] + 1, pl.block[2]});
		dev.orbital.Log.detail(LOG, "earthquake: {} trees fall (of {} trunks, {} looked at, {} that could; why not {}) at {} s", trees.taken.size(), trees.count(), trees.next, found,
				Arrays.toString(EqTrees.whyTake()), String.format(Locale.ROOT, "%.2f", now));
		trees.sites = new int[0][];
		trees.done = true;
		return true;
	}

	private int distKey(int c, double[] m) {
		int x = x0 + c % w, z = z0 + c / w;
		return RustMath.u32(EqUtil.hypot64((double) x + 0.5 - m[0], (double) z + 0.5 - m[1])) / 4;
	}

	private static double[] centre(EqTree t) {
		return new double[] {(double) t.h()[0] + 0.5, (double) t.h()[2] + 0.5};
	}

	private static boolean near(double[] a, EqTree b) {
		double[] c = centre(b);
		return EqUtil.hypot64(a[0] - c[0], a[1] - c[1]) <= (double) EQ_TREE_CLUSTER;
	}

	private static double fromMe(EqTree t, double[] me) {
		if (me == null) {
			return Double.MAX_VALUE;
		}
		double[] c = centre(t);
		return EqUtil.hypot64(c[0] - me[0], c[1] - me[1]);
	}

	/** A tree found: kept if it is a block apart from the others and off the player, with its time and its columns once fallen. */
	private Cand candOf(Looker look, EqTree t0, int p, int hs, float now, List<String> nm) {
		// (a block apart from every other, standing and lying)
		int[] r = t0.rect();
		for (Cand o : trees.cands) {
			int[] q = o.t().rect();
			if (r[0] <= q[2] + 2 && q[0] <= r[2] + 2 && r[1] <= q[3] + 2 && q[1] <= r[3] + 2) {
				EqTrees.why(11);
				return null;
			}
		}
		// (nor down on the player)
		double[] m = walkerOr();
		if (m != null && (double) (r[0] - 2) <= m[0] && m[0] <= (double) (r[2] + 3) && (double) (r[1] - 2) <= m[1] && m[1] <= (double) (r[3] + 3)) {
			EqTrees.why(11);
			return null;
		}
		float when = EqTrees.when(pl, p, now, hs);
		if (Float.isNaN(when)) {
			EqTrees.why(12);
			return null;
		}
		EqTree t = t0.withT0(when);
		EqUtil.Meter.spend(TREE_EDIT);
		List<EqTrees.Edit> edits = EqTrees.edits(look, t);
		// (what goes where: the ids, a log laid along the way it lies)
		String along = t.e()[0] != 0 ? "x" : "z";
		List<int[]> to = new ArrayList<>(edits.size());
		IntList ids = new IntList();
		for (EqTrees.Edit ed : edits) {
			int id;
			if (ed.from() == null) {
				id = 0;
			} else {
				int[] b = ed.from();
				int got = look.idAt(b[0], b[1], b[2]);
				id = got < 0 ? 0 : got;
				String name = id < nm.size() ? nm.get(id) : "minecraft:air";
				if (treeKind(name) == Kind.LOG) {
					int k = name.indexOf('[');
					String plain = k < 0 ? name : name.substring(0, k);
					id = names.id(plain + "[axis=" + along + "]");
				}
			}
			to.add(ed.to());
			ids.add(id);
		}
		List<Col> cols = new ArrayList<>();
		for (int i = 0; i < to.size(); i++) {
			int[] b = to.get(i);
			int k = -1;
			for (int j = 0; j < cols.size(); j++) {
				if (cols.get(j).x() == b[0] && cols.get(j).z() == b[2]) {
					k = j;
					break;
				}
			}
			if (k < 0) {
				Col col = look.col(b[0], b[2]);
				if (col == null) {
					return null;
				}
				cols.add(new Col(col.x(), col.z(), col.base(), col.ids().clone()));
				k = cols.size() - 1;
			}
			Col col = cols.get(k);
			int j = b[1] - col.base();
			if (j >= 0 && j < col.ids().length) {
				col.ids()[j] = ids.get(i);
			}
		}
		return new Cand(t, cols, hs);
	}

	/** A tree that falls, logged with a place to see it from. */
	void treeLog(EqTree t) {
		int[] e = t.e();
		int[] side = {-e[1], e[0]};
		int bestK = 0, bestS = 1;
		for (int sgn : new int[] {1, -1}) {
			int k = 0;
			while (k < 34) {
				int x = t.h()[0] + sgn * side[0] * (k + 1), z = t.h()[2] + sgn * side[1] * (k + 1);
				int c = idx(x, z);
				if (c < 0 || plate[c] != t.plate() || cutk[c] != 0) {
					break;
				}
				k += 1;
			}
			if (k > bestK) {
				bestK = k;
				bestS = sgn;
			}
		}
		EqUtil.Meter.spend(40_000);
		int k = Math.max(6, Math.min(20, bestK / 2));
		int x = t.h()[0] + bestS * side[0] * k + 3 * e[0], z = t.h()[2] + bestS * side[1] * k + 3 * e[1];
		int c = idx(x, z);
		int g = c >= 0 && base[c] != NOT ? base[c] + Math.max(gnd[c], 1) : t.h()[1];
		String[] ways = {"+x", "-x", "+z", "-z"};
		dev.orbital.Log.detail(LOG, "earthquake: tree {} {} {} falls {} at {} s, plate {}, top {}, seen from {} {} {}", t.h()[0], t.h()[1], t.h()[2], ways[t.dir() & 3],
				String.format(Locale.ROOT, "%.2f", t.t0()), t.plate(), t.top(), x, g, z);
	}

	/**
	 * Whether column (x, z), its ground at rest g, stands four or more over a neighbour by the strike's doing (`bared`): by more than
	 * its source (sx, sz), cell s, stood over its own neighbour that way as the land was read.
	 */
	boolean bared(int x, int z, int s, int sx, int sz, int g) {
		for (int[] d : FOUR) {
			int m = idx(x + d[0], z + d[1]);
			if (m < 0 || top[m] == NOT || top[m] >= g - 3) {
				continue;
			}
			int n = idx(sx + d[0], sz + d[1]);
			if (n < 0 || base[n] == NOT) {
				return true;
			}
			if (g - 1 - top[m] > (base[s] + gnd[s]) - (base[n] + gnd[n])) {
				return true;
			}
		}
		return false;
	}

	/** The lowest top at rest of column (x, z)'s four neighbours, and which way it lies: {top, dx, dz}. */
	int[] exposed(int x, int z) {
		int[] out = {Integer.MAX_VALUE, 0, 0};
		for (int[] d : FOUR) {
			int m = idx(x + d[0], z + d[1]);
			if (m >= 0 && top[m] != NOT && top[m] < out[0]) {
				out = new int[] {top[m], d[0], d[1]};
			}
		}
		return out;
	}

	void mark(int c) {
		int x = xOf(c), z = zOf(c);
		if (marks == null) {
			marks = new boolean[cn * cn];
		}
		marks[((z >> 4) - b0) * cn + ((x >> 4) - a0)] = true;
	}

	/** The chunks with a column to change, each given its tick: the middle first; the walker's last. */
	void listChunks(float now) {
		int nm = marks == null ? 0 : marks.length;
		List<int[]> v = new ArrayList<>();
		for (int k = 0; k < nm; k++) {
			if (marks[k]) {
				v.add(new int[] {a0 + k % cn, b0 + k / cn});
			}
		}
		EqUtil.Meter.spend(20L * nm + 2_000L * v.size());
		double[] at = walkAt != null ? walkerOr() : null;
		List<int[]> lateL = new ArrayList<>(), rest = new ArrayList<>();
		for (int[] ab : v) {
			boolean rides = at != null && EqUtil.hypot64((double) (ab[0] * 16 + 8) - at[0], (double) (ab[1] * 16 + 8) - at[1]) < WALK_R + 11.4;
			(rides ? lateL : rest).add(ab);
		}
		java.util.Comparator<int[]> byD = (p, q) -> Double.compare(chunkD(p), chunkD(q));
		rest.sort(byD);
		lateL.sort(byD);
		float from = Math.min(Math.max(EQ_LAND, now + 0.5f), EQ_LAND_END - 4.0f);
		int total = rest.size() + lateL.size();
		chunksA = new int[total];
		chunksB = new int[total];
		chunksT = new float[total];
		spread(rest, from, EQ_LAND_END, 0);
		spread(lateL, EQ_RIDER_FROM, EQ_RIDER_TO, rest.size());
		EqUtil.Meter.spend(300L * total);
		HashMap<Long, Float> d = new HashMap<>();
		for (int i = 0; i < total; i++) {
			d.put(chunkKey(chunksA[i], chunksB[i]), chunksT[i]);
		}
		EqLand.due = d;
	}

	private double chunkD(int[] ab) {
		return EqUtil.hypot64((double) (ab[0] * 16 + 8 - cx), (double) (ab[1] * 16 + 8 - cz));
	}

	private void spread(List<int[]> list, float t0, float t1, int at) {
		float m = (float) Math.max(list.size(), 1);
		for (int k = 0; k < list.size(); k++) {
			chunksA[at + k] = list.get(k)[0];
			chunksB[at + k] = list.get(k)[1];
			chunksT[at + k] = RustMath.roundF((t0 + (t1 - t0) * (float) k / m) / 0.05f) * 0.05f;
		}
	}

	/** Chunk (a, b)'s edits: at rest, every column of it to change; and after the swap, what comes down at the steps' feet. */
	Blocks[] chunk(int a, int b) {
		Blocks e = new Blocks();
		e.clearOfPlayer = true;
		// (Rust: clear_to_air; the port's Blocks has no such flag yet)
		e.made = () -> sent[0]++;
		Blocks after = new Blocks();
		after.clearOfPlayer = true;
		// (Rust: clear_room 3; the port's Blocks has no such field yet)
		List<String> nm = new ArrayList<>(names.list);
		EqUtil.Meter.spend(200L * nm.size());
		// (which ids are a log with no axis written: told once an id)
		for (int i = Math.min(plainLog.size(), nm.size()); i < nm.size(); i++) {
			String n = nm.get(i);
			plainLog.add(n.indexOf('[') < 0 && treeKind(n) == Kind.LOG);
		}
		for (int z = b * 16; z < b * 16 + 16; z++) {
			for (int x = a * 16; x < a * 16 + 16; x++) {
				int c = idx(x, z);
				if (c < 0) {
					continue;
				}
				int wn = win[c];
				if (wn == W_CANYON) {
					EqUtil.Meter.spend(CHUNK_COL);
					canyonCol(e, c, x, z);
				} else if (wn == W_RUBBLE) {
					EqUtil.Meter.spend(CHUNK_COL);
					rubbleCol(e, after, c, x, z);
				} else if (wn < np) {
					EqUtil.Meter.spend(CHUNK_COL);
					movedCol(e, c, x, z, wn, nm);
				}
				// (beside the canyon: rock from the lake's floor to its lava's top, after the column's own blocks)
				// (never where the land is not loaded: left alone)
				if (wn != W_CANYON && (lakek[c] & LINED) != 0 && base[c] != NOT && lake != Integer.MIN_VALUE) {
					EqUtil.Meter.spend(CHUNK_COL / 4);
					int h = EqUtil.h(pl.seed, x * 0x9e37_79b9 ^ z, 96);
					put(e, x, z, lake - 5, lake, DEEP[h & 3]);
				}
				if ((wn == W_SELF || wn < np) && scree[c] > 0) {
					EqUtil.Meter.spend(CHUNK_COL / 4);
					int g = top[c] + 1;
					screeRuns(after, x, z, g, g + scree[c] - 1);
				}
			}
		}
		// (the port's own: what the block entities of the moved columns held, set down again once this edit is in the world)
		if (!carry.isEmpty()) {
			List<int[]> moved = carry;
			carry = new ArrayList<>();
			Runnable made = e.made;
			e.made = () -> {
				made.run();
				for (int[] m : moved) {
					dev.orbital.world.KeptEntities.restoreKept(m[0], m[1], m[2], m[3], m[4], m[5]);
				}
			};
		}
		return new Blocks[] {e, after};
	}

	/** The block entities of the chunk being made that go with their columns: {from x, y, z, to x, y, z} each (`chunk`). */
	private List<int[]> carry = new ArrayList<>();

	static final String[] SCREE = {"minecraft:cobblestone", "minecraft:gravel", "minecraft:tuff", "minecraft:stone", "minecraft:coarse_dirt",
		"minecraft:andesite", "minecraft:cobblestone", "minecraft:mossy_cobblestone"};
	static final String[] DEEP = {"minecraft:blackstone", "minecraft:basalt", "minecraft:blackstone", "minecraft:smooth_basalt"};
	static final String[] FLOOR = {"minecraft:magma_block", "minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block"};

	void screeRuns(Blocks e, int x, int z, int y0, int y1) {
		for (int y = y0; y <= y1; y++) {
			int h = EqUtil.h(pl.seed, x * 0x9e37_79b9 ^ z * 0x85eb_ca77 ^ y, 93);
			// (no gravel over air: it is laid from the ground up, so only its lowest could; kept to stone there)
			String m = SCREE[h & 7];
			put(e, x, z, y, y, y == y0 && m.equals("minecraft:gravel") ? "minecraft:cobblestone" : m);
		}
	}

	/** A canyon column: its floor of blackstone, basalt and magma under two of lava, open above. */
	void canyonCol(Blocks e, int c, int x, int z) {
		int f = top[c];
		boolean cut = cutk[c] != 0;
		int low = cut ? cutf[c] + 1 : f - 3;
		int h = EqUtil.h(pl.seed, x * 0x9e37_79b9 ^ z, 94);
		put(e, x, z, Math.min(low, f - 3), f - 4, DEEP[h & 3]);
		for (int y = f - 3; y <= f; y++) {
			put(e, x, z, y, y, FLOOR[(h >>> (2 * (y - f + 3))) & 3]);
		}
		// (the lake's crust: rafts of dark rock on the lava, rimmed with magma)
		String tp;
		if (lake != Integer.MIN_VALUE) {
			float v = pl.crust(x, z);
			if (v >= EqPlates.EQ_CRUST) {
				tp = DEEP[(h >>> 12) & 3];
			} else if (v >= EqPlates.EQ_CRUST - EqPlates.EQ_CRUST_RIM) {
				tp = "minecraft:magma_block";
			} else {
				tp = "minecraft:lava";
			}
		} else {
			tp = "minecraft:lava";
		}
		EqUtil.Meter.spend(600);
		put(e, x, z, f + 1, f + 1, "minecraft:lava");
		put(e, x, z, f + 2, f + 2, tp);
		// (a slab's column: what was left standing in the trench has gone into the lake)
		if (cut && slabHolds(x, z)) {
			put(e, x, z, f + 3, 319, "minecraft:air");
		}
		if (!cut) {
			int reach = base[c] + hi[c];
			put(e, x, z, f + 3, Math.max(reach, base[c] + BELOW) - 1, "minecraft:air");
		}
	}

	/** A rubble gap's column: rubble up to HIDE under its top at rest, the rest of it and the scree over it after the swap. */
	void rubbleCol(Blocks e, Blocks after, int c, int x, int z) {
		int t = top[c];
		boolean cut = cutk[c] != 0;
		int low = cut ? cutf[c] + 1 : Math.min(t - 6, base[c]);
		int h = EqUtil.h(pl.seed, x * 0x9e37_79b9 ^ z, 95);
		String fill = new String[] {"minecraft:stone", "minecraft:tuff", "minecraft:andesite", "minecraft:cobblestone"}[h & 3];
		int hide = t - HIDE;
		put(e, x, z, low, Math.min(hide, t - 5), fill);
		if (!cut) {
			int reach = base[c] + hi[c];
			put(e, x, z, Math.max(hide, low - 1) + 1, reach - 1, "minecraft:air");
		} else if (slabStood(x, z)) {
			put(e, x, z, Math.max(hide, low - 1) + 1, 319, "minecraft:air");
		}
		put(after, x, z, Math.max(hide + 1, low), t - 5, fill);
		screeRuns(after, x, z, Math.max(Math.max(t - 4, low), hide + 1), t);
		// (under the lower side's water: the gap filled with it, level with that side's)
		Short wt = gapWet.get(c);
		if (wt != null) {
			put(after, x, z, t + 1, wt, "minecraft:water");
			// (and the column of that side beside it, which was sealed while the gap stood open: its water again)
			for (int[] d : FOUR) {
				int m = idx(x + d[0], z + d[1]);
				if (m < 0) {
					continue;
				}
				int w = win[m];
				if (w != W_SELF && w >= np) {
					continue;
				}
				EqUtil.Meter.spend(300);
				int sx = w < np ? x + d[0] - offs[w][0] : x + d[0], sz = w < np ? z + d[1] - offs[w][2] : z + d[1];
				int ww = EqLandGround.water(sx, sz);
				int wet = Math.max(ww == Integer.MIN_VALUE ? 0 : ww, 0);
				int g = top[m];
				if (wet > 0 && g + wet == wt) {
					put(after, x + d[0], z + d[1], g + 1, g + wet, "minecraft:water");
				}
			}
		}
	}

	/** A column a moved plate comes to rest on (`moved_col`). */
	void movedCol(Blocks e, int c, int x, int z, int i, List<String> nm) {
		int[] o = offs[i];
		int s = idx(x - o[0], z - o[2]);
		if (s < 0) {
			return;
		}
		int sx = x - o[0], sz = z - o[2];
		int[] kept = dev.orbital.world.KeptEntities.keptAt(sx, sz);
		if (kept != null) {
			for (int ky : kept) {
				carry.add(new int[] {sx, ky, sz, x, ky + o[1], z});
			}
		}
		int bottom = base[s] + o[1];
		int g = top[c] + 1;
		boolean cut = cutk[c] != 0;
		int low = cut ? cutf[c] + 1 : base[c];
		int[] ex3 = exposed(x, z);
		int expose = ex3[0], ex = ex3[1], ez = ex3[2];
		// (a face only where the strike bared it: a drop the land had before, a hillside's or a wall's, stays as it was)
		boolean face = expose < g - 3 && bared(x, z, s, sx, sz, g);
		Wall wall = walls.get(s);
		int k;
		if (face || wall != null) {
			EqUtil.Meter.spend(STRATA_COL);
			k = strata.shift(sx, sz) - o[1];
		} else {
			k = 0;
		}
		// (on a face, strata from under what shows; elsewhere rock under what was read)
		int fillLo = face ? Math.min(low, expose - 2) : low;
		int keep0, keep1;
		if (wall != null && onlyOpen(wall)) {
			keep0 = Integer.MAX_VALUE;
			keep1 = Integer.MIN_VALUE;
		} else if (wall != null) {
			int f = wall.floor + 1, tp = wall.top;
			int l0 = wall.k >= 2 && (wall.flags & F_MAIN) == 0 ? Math.max(f, tp - SIDE_RELIEF) : f;
			// (with its soil let go, what stood over it went too: `OVER_SOIL`)
			int l1 = (wall.flags & F_SOIL) != 0 ? wall.ground + EqLandStrata.OVER_SOIL : tp;
			if (tp >= f) {
				keep0 = l0 + o[1];
				keep1 = l1 + o[1];
			} else {
				keep0 = Integer.MAX_VALUE;
				keep1 = Integer.MIN_VALUE;
			}
		} else if (face) {
			keep0 = fillLo;
			keep1 = g - 4;
		} else {
			keep0 = Integer.MAX_VALUE;
			keep1 = Integer.MIN_VALUE;
		}
		int under = Math.min(keep0, bottom) - 1;
		if (fillLo <= under) {
			if (face) {
				strata.runs(e, x, z, sx, sz, fillLo, under, k);
			} else {
				rock(e, x, z, fillLo, under);
			}
		}
		if (wall != null && keep0 <= keep1) {
			strata.line(e, x, z, sx, sz, wall, o[1]);
		} else if (wall == null && keep0 <= keep1) {
			strata.runs(e, x, z, sx, sz, Math.max(keep0, under + 1), keep1, k);
		}
		Wall over = wall != null && onlyOpen(wall) ? wall : null;
		boolean bare = wall != null && (wall.flags & EqLandStrata.F_BARE) != 0;
		int y = bottom;
		int[] rb = rle.block(slot[s], nrun[s]);
		if (rb != null) {
			int off = Runs.off(slot[s]);
			for (int q = 0; q < nrun[s]; q++) {
				int r = rb[off + q];
				int len = r & 0xff;
				int id = r >>> 8;
				String name = id < nm.size() ? nm.get(id) : "minecraft:air";
				if (bare && name.contains("leaves")) {
					name = "minecraft:air";
				}
				// (a log lying on the land whose axis the read did not give: written plain it would stand on end)
				if (len == 1 && id < plainLog.size() && plainLog.get(id)) {
					EqUtil.Meter.spend(LYING_LOG);
					String lying = lyingLog(sx, sz, y - o[1], name, nm);
					if (lying != null) {
						name = lying;
					}
				}
				// (the source's blocks round what the lining wrote)
				if ("minecraft:barrier".equals(name)) {
					seals.add(new int[] {x, z, y, y + len - 1}); // [port] (a seal the plate carried)
				}
				if (keep0 > keep1) {
					put(e, x, z, y, y + len - 1, name);
				} else {
					int a1 = Math.min(y + len - 1, keep0 - 1);
					if (a1 >= y) {
						put(e, x, z, y, a1, name);
					}
					int b0y = Math.max(y, keep1 + 1);
					if (y + len - 1 >= b0y) {
						put(e, x, z, b0y, y + len - 1, name);
					}
				}
				y += len;
			}
		}
		if (keep0 <= keep1) {
			y = Math.max(y, keep1 + 1);
		}
		if (over != null) {
			strata.line(e, x, z, sx, sz, over, o[1]);
		}
		// (a wall's lake rim, kept rock as it was lined)
		if (wall != null && wall.rim1 >= wall.rim0) {
			// (a wall's lake rim, the block that draws nothing as it was cut)
			int r0 = wall.rim0 + o[1], r1 = wall.rim1 + o[1];
			put(e, x, z, r0, r1, "minecraft:barrier");
			seals.add(new int[] {x, z, r0, r1}); // [port]
			if (face && expose < r0 && breaches.size() < 4 * BREACHES) {
				breaches.add(new int[] {x, z, r0, r1});
			}
		}
		// (air over it up to where this column's own blocks reached: nothing of what stood here left hanging)
		if (!cut) {
			int tp = base[c] + hi[c];
			if (tp > y) {
				put(e, x, z, y, tp - 1, "minecraft:air");
			}
		} else if (slabStood(x, z)) {
			// (where a slab or a block of the low side stood: it has gone into the lake)
			put(e, x, z, y, 319, "minecraft:air");
		}
		// (what is done afterwards here: rock let go off a high edge, water over a drop set flowing)
		if (face && expose < g - 10 && scree[c] == 0) {
			String name = srcBlock(s, g - 1 - o[1], nm);
			if (!stands(name) && name.indexOf('[') < 0 && isAir(srcBlock(s, g - o[1], nm)) && falls.size() < 8 * FALLS) {
				falls.add(new Fall(x, g - 1, z, ex, ez, name));
			}
		}
		if (face && expose < g - 1) {
			String ov = srcBlock(s, g - o[1], nm);
			if (isFluid(ov)) {
				if (flows.size() < 4 * FLOWS) {
					flows.add(new int[] {x + ex, g, z + ez});
				}
				stillEdges.add(new int[] {x + ex, g, z + ez}); // [port]
			}
		}
	}

	// ---- a stage ------------------------------------------------------------------------------------------------------------------

	/** A stage (`stage_parts`): whether there is more to do. */
	boolean stage(Plan q, float now) {
		cap = cutBuilt ? REST_STAGE : STAGE;
		// (the slabs of the lip, before any of the cut is made: the cut leaves them standing)
		if (!slabsSaid) {
			// (the blocks of the low side first, then the slabs of the lip clear of them)
			slabCands = EQ_SLABS_ON ? findBays(pl) : new ArrayList<>();
			if (EQ_SLABS_ON) {
				List<EqSlab> small = findSlabs(pl, slabCands);
				slabCands.addAll(small);
			}
			slabCols = new ArrayList<>();
			for (EqSlab s : slabCands) {
				slabCols.add(s.isBay() ? bayColumns(s) : List.of());
			}
			slabsSaid = true;
			slabsAsked = now;
			// (their columns asked of the world: which stand dry, `settleSlabs`; a block's and the land round it)
			List<long[]> cols = new ArrayList<>();
			for (EqSlab s : slabCands) {
				if (s.isBay()) {
					int[] asked = bayAsked(s);
					for (int k = 0; k < asked.length; k += 2) {
						cols.add(new long[] {asked[k], asked[k + 1]});
					}
				} else {
					for (int x = s.lo()[0]; x <= s.hi()[0]; x++) {
						for (int z = s.lo()[1]; z <= s.hi()[1]; z++) {
							cols.add(new long[] {x, z});
						}
					}
				}
			}
			if (!cols.isEmpty()) {
				// (each column once: one asked twice in a query is answered as not loaded)
				cols.sort((p, r) -> p[0] != r[0] ? Long.compare(p[0], r[0]) : Long.compare(p[1], r[1]));
				IntList xz = new IntList();
				for (int k = 0; k < cols.size(); k++) {
					if (k > 0 && cols.get(k)[0] == cols.get(k - 1)[0] && cols.get(k)[1] == cols.get(k - 1)[1]) {
						continue;
					}
					xz.add((int) cols.get(k)[0]);
					xz.add((int) cols.get(k)[1]);
				}
				EqUtil.Meter.spend(200L * (xz.size() / 2));
				slabTag = EqLandGround.survey(q, now, Arrays.copyOf(xz.a, xz.n));
			}
			// (a stage of its own: the cut begins with the next)
			return true;
		}
		settleSlabs(now >= slabsAsked + SLABS_WAIT);
		// (the eruption answers each block as it goes into the lake: its words for the pass, once the blocks are known)
		if (slabsSettled && !calveSaid) {
			calveSaid = true;
			int[] words = EqErupt.calveWords(pl, slabs);
			boolean some = false;
			for (int wd : words) {
				some |= wd != 0;
			}
			if (some) {
				q.act(now, new Plan.Words(EqErupt.EQE_CALVE, words));
			}
		}
		if (pl.rest && now >= BIOME_AT) {
			biomeStage(q, now);
		}
		// the cut first: it keeps pace with the crack
		if (!cutBuilt) {
			cutStage(q, now);
		}
		boolean was = said0;
		said0 = cutBuilt;
		if (was != cutBuilt) {
			dev.orbital.Log.detail(LOG, "earthquake land: the cut made at {} s", String.format(Locale.ROOT, "%.2f", now));
		}
		// the trees that fall, as soon as the cut is made and the land round the target is read
		if (cutBuilt && !trees.done && (taken > treeParts || (taken == treeParts && taking == null))) {
			cap = Math.min(cap, TREE_TICK);
			if (!treeStage(now)) {
				return true;
			}
		}
		// the read, beside it (the trees' disc of it whatever the cut took)
		if (!cutBuilt && (taken < treeParts || (taken == treeParts && taking != null))) {
			cap = Math.max(cap, Math.min(EqUtil.Meter.spent() + TREE_READ, TREE_READ_TOP));
		}
		boolean read = readStage(q, now);
		boolean was1 = said1;
		said1 = read;
		if (was1 != read) {
			dev.orbital.Log.detail(LOG, "earthquake land: the read in at {} s, {} plates' columns to work out", String.format(Locale.ROOT, "%.2f", now), later.size());
		}
		if (!cutBuilt || !read) {
			return true;
		}
		int n = plate.length;
		// the plates of the columns beside the cut, worked out now the crack has passed
		while (laterDone < later.size()) {
			if (EqUtil.Meter.spent() >= cap) {
				return true;
			}
			int c = later.get(laterDone);
			laterDone += 1;
			if (plate[c] != P_LATER) {
				continue;
			}
			countedEval();
			int i = pl.column(xOf(c), zOf(c));
			plate[c] = i < 0 ? P_FIXED : i;
		}
		later = new IntList();
		laterDone = 0;
		// (the trees, if their rows came in last of all)
		if (!trees.done) {
			cap = Math.min(cap, TREE_TICK);
			if (!treeStage(now)) {
				return true;
			}
		}
		// every column's outcome at rest, and its ground there
		cap = Math.min(cap, PASS_STAGE);
		if (win == null) {
			win = new int[n];
			Arrays.fill(win, W_UNSET);
			top = new short[n];
			Arrays.fill(top, NOT);
			scree = new int[n];
			EqUtil.Meter.spend((long) n * 2);
		}
		while (decided < n) {
			if (EqUtil.Meter.spent() >= cap) {
				return true;
			}
			int c = decided;
			decided += 1;
			if (plate[c] == P_UNSET) {
				EqUtil.Meter.spend(70);
				continue;
			}
			EqUtil.Meter.spend(DECIDE_COL + 60L * np);
			int[] og = decide(c);
			int o = og[0];
			short g = (short) og[1];
			// (the crack past the zone: left as it was cut, nothing laid in it at rest)
			if (o == W_GAP && cutk[c] == 3) {
				o = W_LEAVE;
			}
			win[c] = o;
			if (o == W_GAP && cutk[c] == 2) {
				canyonSeed(c);
			}
			if (g != NOT) {
				top[c] = (short) (g - 1);
			}
		}
		// the canyon (one stage of its own), the rubble's tops
		if (!canyonDone) {
			if (!canyon()) {
				return true;
			}
			canyonDone = true;
		}
		while (gaps < n) {
			if (EqUtil.Meter.spent() >= cap) {
				return true;
			}
			int c = gaps;
			gaps += 1;
			if (win[c] == W_GAP) {
				win[c] = W_RUBBLE;
			}
			if (win[c] != W_RUBBLE) {
				EqUtil.Meter.spend(70);
				continue;
			}
			EqUtil.Meter.spend(GAP_COL);
			top[c] = rubbleTop(c);
		}
		// the scree at the steps' feet
		while (screeN < n) {
			if (EqUtil.Meter.spent() >= cap) {
				return true;
			}
			int c = screeN;
			screeN += 1;
			if (top[c] == NOT) {
				EqUtil.Meter.spend(70);
				continue;
			}
			EqUtil.Meter.spend(SCREE_COL);
			screeFrom(c);
		}
		// the chunks to change
		while (marked < n) {
			if (EqUtil.Meter.spent() >= cap) {
				return true;
			}
			int c = marked;
			marked += 1;
			EqUtil.Meter.spend(70);
			int wn = win[c];
			if (wn == W_CANYON || wn == W_RUBBLE || wn < np || (wn == W_SELF && scree[c] > 0) || (lakek[c] & LINED) != 0) {
				mark(c);
			}
		}
		if (chunksA == null) {
			if (EqUtil.Meter.spent() + 2_000_000 >= cap) {
				return true;
			}
			listChunks(now);
			// (what is no longer needed let go now: the plates and the read's bookkeeping)
			plate = new int[0];
			missing = new IntList();
			if (chunksA.length == 0) {
				return false;
			}
			return true;
		}
		// the chunks, each a stage LEAD before it is due, as many as the stage holds
		cap = REST_STAGE;
		while (next < chunksA.length) {
			int a = chunksA[next], b = chunksB[next];
			float due = chunksT[next];
			// (and none while EQ_WAITING runs wait to go in)
			if (due - LEAD > now || EqUtil.Meter.spent() + chunkCost > cap || gateWaiting() > EQ_WAITING) {
				return true;
			}
			long before = EqUtil.Meter.spent();
			Blocks[] ea = chunk(a, b);
			chunkCost = Math.max(chunkCost, EqUtil.Meter.spent() - before);
			next += 1;
			if (!ea[1].runs.isEmpty()) {
				float mx = (float) (a * 16 + 8 - pl.block[0]), mz = (float) (b * 16 + 8 - pl.block[2]);
				float along = Math.abs(mx * pl.fdir[0] + mz * pl.fdir[1]);
				post.add(new Post(along, ea[1]));
			}
			if (ea[0].runs.isEmpty()) {
				continue;
			}
			gateMade(q, Math.max(due, now), ea[0]);
		}
		afterwards(q, this);
		return false;
	}
}
