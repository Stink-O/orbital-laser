package dev.orbital.earthquake;

import static dev.orbital.earthquake.EqLand.put;
import static dev.orbital.earthquake.EqLand.run;

import dev.orbital.Blocks;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The rock strata every cut wall and every face at rest is lined with, and the faces' relief: strike/eq_land.rs's `Strata`,
 * `setback`, `depth`, `only_open` and `Strata::line`. Beds by the block's own place in its plate (its column x, z and its height
 * before the move), so they rise with the plate and a wall lined as the crack passes is the same rock as the cliff it becomes.
 */
final class EqLandStrata {
	/** A bed of the strata: its rock and the two it gives way to in patches, and how it weathers (-1 hard, 1 soft). */
	record Bed(String[] rock, int hard) {}

	static final Bed RED = new Bed(new String[] {"minecraft:terracotta", "minecraft:brown_terracotta", "minecraft:granite"}, -1);
	static final Bed PALE = new Bed(new String[] {"minecraft:calcite", "minecraft:diorite", "minecraft:calcite"}, -1);
	static final Bed DARK = new Bed(new String[] {"minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:deepslate"}, 1);
	static final Bed[] BEDS = {
		new Bed(new String[] {"minecraft:stone", "minecraft:andesite", "minecraft:stone"}, 0),
		new Bed(new String[] {"minecraft:andesite", "minecraft:stone", "minecraft:diorite"}, 0),
		new Bed(new String[] {"minecraft:tuff", "minecraft:stone", "minecraft:tuff"}, 1),
		new Bed(new String[] {"minecraft:granite", "minecraft:stone", "minecraft:granite"}, -1),
		new Bed(new String[] {"minecraft:stone", "minecraft:tuff", "minecraft:andesite"}, 0),
		new Bed(new String[] {"minecraft:dripstone_block", "minecraft:tuff", "minecraft:granite"}, 1),
	};
	static final Bed[] DEEP_BEDS = {
		new Bed(new String[] {"minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:deepslate"}, 0),
		new Bed(new String[] {"minecraft:tuff", "minecraft:deepslate", "minecraft:tuff"}, 1),
		new Bed(new String[] {"minecraft:deepslate", "minecraft:tuff", "minecraft:cobbled_deepslate"}, 0),
		new Bed(new String[] {"minecraft:smooth_basalt", "minecraft:deepslate", "minecraft:smooth_basalt"}, -1),
	};
	/** The markers' heights before the move, their beds and thicknesses. */
	private static final int[] MARK_Y = {57, 47, 31, 16, -2, -22, -40};
	private static final Bed[] MARK_BED = {PALE, RED, DARK, PALE, RED, DARK, PALE};
	private static final int[] MARK_T = {2, 4, 2, 3, 3, 2, 2};

	static final int STRATA_Y0 = -160;
	static final int STRATA_N = 720;

	// ---- the faces' relief -------------------------------------------------------------------------------------------------------
	static final int RELIEF = 5;
	static final int DMAX = 4;
	static final int DMAX_SIDE = 1;
	static final int RELIEF_SIDE = 2;
	static final int SIDE_RELIEF = 20;
	static final int SIDE_LINED = 36;
	static final int TAPER = 2;
	/** How far over a column's ground what stands on it is let go with its soil (the read's reach over the ground). */
	static final int OVER_SOIL = EqLand.ABOVE;
	/**
	 * A lined column's flags: on the main fault's face; kept whole (water over it away from its shore, or past the zone); its soil let
	 * go too. From bit F_ROOT up, how many blocks of its lining's top are kept whole with its soil (a trunk's ledge, the bed of water
	 * at its shore: `ledge`).
	 */
	static final int F_MAIN = 1;
	static final int F_KEEP = 2;
	static final int F_SOIL = 4;
	/**
	 * Beside a block of the low side. The leaves over it cleared as it was lined: none of them at rest either, though the land was
	 * read with them. And its face the bay's at rest, in view down to the lake: the strata all the way, where a step's is plain rock
	 * under its top SIDE_LINED.
	 */
	static final int F_BARE = 8;
	static final int F_ROOT = 4;
	/** A trunk's column keeps this much of its lining's top; a column of its ledge 1, and 2 more a column further from the cut. */
	static final int ROOT = 4;
	/** A column with water over it at the water's shore keeps this much of its lining's top: the water's bed. */
	static final int ROOT_WET = 6;

	/**
	 * A column lined as the cut passed (one within RELIEF of it): its lining from over `floor` up to `top`, its ground then, the lake
	 * over it turned to rock from `rim0` to `rim1` (none: rim1 < rim0); how far it is from the cut (`k`) and the cut column its face
	 * backs onto (`ax`, `az` from it); its ground once its face is let go (`gnd`); F_*.
	 */
	static final class Wall {
		short top, rim0, rim1, floor, ground, gnd;
		int k, ax, az, flags;

		Wall(int top, int rim0, int rim1, int floor, int ground, int gnd, int k, int ax, int az, int flags) {
			this.top = (short) top;
			this.rim0 = (short) rim0;
			this.rim1 = (short) rim1;
			this.floor = (short) floor;
			this.ground = (short) ground;
			this.gnd = (short) gnd;
			this.k = k;
			this.ax = ax;
			this.az = az;
			this.flags = flags;
		}
	}

	final int seed;
	final List<Bed> beds = new ArrayList<>();
	final short[] bedAt = new short[STRATA_N];
	final short[] endAt = new short[STRATA_N];
	final float[] dip;
	final float[] fdir;
	/** What the meter counts for each run laid. */
	long perRun = 1_500;
	/**
	 * The column the beds' dip is measured from (the target's): measured from the world's origin, a strike far out had its beds
	 * shifted clean off the table (three blocks in a hundred: 2,900 at 97,000 out), every height the table's last bed, and the faces
	 * one plain rock from top to bottom. Set by the land's work (`Strata { origin: [block x, block z], .. }`).
	 */
	int[] origin = {0, 0};

	EqLandStrata(int seed, float[] fdir) {
		this.seed = seed;
		this.fdir = fdir;
		int[] my = new int[MARK_Y.length];
		for (int i = 0; i < my.length; i++) {
			my[i] = MARK_Y[i] + Integer.remainderUnsigned(EqUtil.h(seed, 0x5159, i), 5) - 2;
		}
		int n = 0;
		int k = 0, last = -1;
		while (n < STRATA_N) {
			int y = STRATA_Y0 + n;
			// (a marker starting at this height: laid whole)
			int mi = -1;
			for (int i = 0; i < my.length; i++) {
				if (my[i] == y) {
					mi = i;
					break;
				}
			}
			if (mi >= 0) {
				beds.add(MARK_BED[mi]);
				for (int j = 0; j < MARK_T[mi]; j++) {
					if (n < STRATA_N) {
						bedAt[n] = (short) (beds.size() - 1);
					}
					n++;
				}
				last = -1;
				continue;
			}
			int h = EqUtil.h(seed, 0x5157 + k, 7);
			k++;
			boolean deep = y < -4;
			int pick = deep ? Integer.remainderUnsigned(h, DEEP_BEDS.length) : Integer.remainderUnsigned(h, BEDS.length);
			if (pick == last) {
				continue;
			}
			last = pick;
			// (thin, middling and thick beds)
			int s = (h >>> 8) % 8;
			int t = s <= 1 ? 1 + (h >>> 12) % 2 : s <= 5 ? 3 + (h >>> 12) % 3 : 6 + (h >>> 12) % 5;
			// (never into a marker's height)
			int room = Integer.MAX_VALUE;
			for (int m : my) {
				if (m > y) {
					room = Math.min(room, m - y);
				}
			}
			if (room == Integer.MAX_VALUE) {
				room = t;
			}
			beds.add(deep ? DEEP_BEDS[pick] : BEDS[pick]);
			for (int j = 0; j < Math.min(t, room); j++) {
				if (n < STRATA_N) {
					bedAt[n] = (short) (beds.size() - 1);
				}
				n++;
			}
		}
		int end = STRATA_N - 1;
		for (int i = STRATA_N - 1; i >= 0; i--) {
			if (i + 1 < STRATA_N && bedAt[i + 1] != bedAt[i]) {
				end = i;
			}
			endAt[i] = (short) end;
		}
		double a = (double) Integer.remainderUnsigned(EqUtil.h(seed, 0x5158, 1), 6283) / 1000.0;
		dip = new float[] {(float) (Math.cos(a) * 0.03), (float) (Math.sin(a) * 0.03)};
	}

	/** How far the beds are shifted at source column (sx, sz): a bed at height y there is the table's at y + this. */
	int shift(int sx, int sz) {
		float fx = sx - origin[0], fz = sz - origin[1];
		float w = (EqUtil.vn(seed, fx / 120.0f, fz / 120.0f, 101) - 0.5f) * 10.0f + (EqUtil.vn(seed, fx / 48.0f, fz / 48.0f, 102) - 0.5f) * 3.0f;
		return (int) RustMath.roundF(w + fx * dip[0] + fz * dip[1]);
	}

	static int idx(int k) {
		return Math.max(0, Math.min(STRATA_N - 1, k - STRATA_Y0));
	}

	/** The bed at table height k, and the last table height of it: {bed, end}. */
	int bedOf(int k) {
		return bedAt[idx(k)];
	}

	int endOf(int k) {
		int i = idx(k);
		if (k - STRATA_Y0 >= STRATA_N - 1) {
			return Integer.MAX_VALUE / 2;
		}
		if (k < STRATA_Y0) {
			return STRATA_Y0;
		}
		return endAt[i] + STRATA_Y0;
	}

	/** Bed b's rock at source column (sx, sz): its own, or one of its two others in patches. */
	String rock(int sx, int sz, int b) {
		int hb = EqUtil.h(seed, 0x5160, b);
		int cx = Math.floorDiv(sx + Integer.remainderUnsigned(hb, 7), 7), cz = Math.floorDiv(sz + Integer.remainderUnsigned(hb >>> 4, 7), 7);
		int h = Integer.remainderUnsigned(EqUtil.h(seed ^ hb, cx * 0x9e37_79b9 ^ cz * 0x85eb_ca77, 0x5161), 100);
		return beds.get(b).rock()[h < 60 ? 0 : h < 86 ? 1 : 2];
	}

	/** The rock at table height k at source column (sx, sz). */
	String at(int sx, int sz, int k) {
		return rock(sx, sz, bedOf(k));
	}

	/** Blocks y0..=y1 of column (x, z) as strata, from source column (sx, sz), `k` the table's height at y = 0: a run a bed. */
	void runs(Blocks e, int x, int z, int sx, int sz, int y0, int y1, int k) {
		y0 = Math.max(y0, -64);
		y1 = Math.min(y1, 319);
		int y = y0;
		while (y <= y1) {
			int b = bedOf(y + k);
			int end = Math.min(endOf(y + k) - k, y1);
			EqUtil.Meter.spend(perRun);
			run(e, x, z, y, end, rock(sx, sz, b));
			y = end + 1;
		}
	}

	/** The face's set back at its column (ax, az), less the beds': {its cells' and joints', where its notch starts (0 none), lip 0/1}. */
	int[] setback(int ax, int az) {
		float fx = ax, fz = az;
		float u = fx * fdir[0] + fz * fdir[1];
		float v = -fx * fdir[1] + fz * fdir[0];
		// (the big cells' edges wander a little; the small cells' sit on the big ones' frame)
		float uu = u + (EqUtil.vn(seed, v / 40.0f, u / 40.0f, 103) - 0.5f) * 8.0f;
		int cu = (int) Math.floor(uu / 13.0f), cv = (int) Math.floor((v + 5.0f) / 13.0f);
		int hc = EqUtil.h(seed, cu * 0x9e37_79b9 ^ cv * 0x85eb_ca77, 0x5162);
		int big = new int[] {0, 1, 1, 2, 2, 1, 0, 2}[hc & 7];
		int fu = (int) Math.floor(uu / 5.0f + 0.37f * (float) cv), fv = (int) Math.floor((v + 1.0f) / 5.0f);
		int hf = EqUtil.h(seed, fu * 0x9e37_79b9 ^ fv * 0x85eb_ca77, 0x5163);
		int small = Integer.remainderUnsigned(hf, 3) == 0 ? 1 : 0;
		// (a joint opened: a block-wide crack at the start of some big cells)
		int joint = uu - (float) cu * 13.0f < 1.0f && (hc >>> 8) % 3 == 0 ? 2 : 0;
		int notch = (hc >>> 12) % 4 == 0 ? 3 + (hc >>> 16) % 7 : 0;
		boolean lip = notch == 0 && (hc >>> 20) % 4 == 0;
		return new int[] {big + small + joint, notch, lip ? 1 : 0};
	}

	/** Whether lined column `w` is lined only where the face in front of it is let go (behind a step's face). */
	static boolean onlyOpen(Wall w) {
		return w.k >= 2 && (w.flags & F_MAIN) == 0;
	}

	/** How deep the face is let go at source height y in bed `hard`: the lined column k from the cut is air when this is k or more. */
	static int depth(int base, int notchFrom, boolean lip, int top, int from, int y, int hard, int dmax) {
		int d = base + hard;
		if (y >= notchFrom) {
			d += 2;
		}
		if (lip && y >= top - 1) {
			d -= 1;
		}
		if (y < from + TAPER * dmax) {
			d = Math.min(d, Math.max(y - from, 0) / TAPER);
		}
		return Math.max(0, Math.min(dmax, d));
	}

	/**
	 * Whether lined column `w` from source column (sx, sz) is let go anywhere in the top `n` of its lining or in its soil (`line`'s
	 * set back there).
	 */
	boolean topOpen(int sx, int sz, Wall w, int n) {
		int k = w.k, top = w.top;
		boolean mainF = (w.flags & F_MAIN) != 0;
		int dmax = mainF ? DMAX : DMAX_SIDE;
		int[] sb = setback(sx + w.ax, sz + w.az);
		int base = mainF ? sb[0] : sb[0] / 2;
		int notchFrom = sb[1] > 0 ? top - sb[1] : Integer.MAX_VALUE;
		int from = mainF ? Integer.MIN_VALUE / 2 : top - SIDE_RELIEF;
		int sh = shift(sx, sz);
		for (int y = top - n + 1; y <= top + 1; y++) {
			if (depth(base, notchFrom, sb[2] != 0, top, from, y, y > top ? 0 : beds.get(bedOf(y + sh)).hard(), dmax) >= k) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Lined column (x, z) from source column (sx, sz) as wall `w`, risen `dy`: from its floor up to its lining's top, strata let go to
	 * air where its face is set back, and its soil let go too where the face is set back there. Returns {the column's ground after,
	 * whether its soil was let go (0/1)}.
	 */
	int[] line(Blocks e, int x, int z, int sx, int sz, Wall w, int dy) {
		int k = w.k;
		int y0 = w.floor + 1, top = w.top;
		int sh = shift(sx, sz);
		boolean mainF = (w.flags & F_MAIN) != 0;
		int dmax = mainF ? DMAX : DMAX_SIDE;
		boolean keep = (w.flags & F_KEEP) != 0;
		boolean only = onlyOpen(w);
		int base = 0, notch = 0;
		boolean lip = false;
		if (!keep) {
			int[] sb = setback(sx + w.ax, sz + w.az);
			base = sb[0];
			notch = sb[1];
			lip = sb[2] != 0;
		}
		// (the steps' faces jog by half as much)
		if (!mainF) {
			base = base / 2;
		}
		int notchFrom = notch > 0 ? top - notch : Integer.MAX_VALUE;
		// (a trunk's ledge: whole from here up)
		int root = w.flags >> F_ROOT;
		int hold = root > 0 ? top - root + 1 : Integer.MAX_VALUE;
		int openBase, openFrom;
		if (only && !keep) {
			int ax = sx + w.ax, az = sz + w.az;
			int b = 0, n = 0;
			for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				int[] sb = setback(ax + d[0], az + d[1]);
				b = Math.max(b, sb[0] / 2);
				n = Math.max(n, sb[1]);
			}
			openBase = b;
			openFrom = n > 0 ? top - n : Integer.MAX_VALUE;
		} else {
			openBase = base;
			openFrom = notchFrom;
		}
		int from = mainF ? Integer.MIN_VALUE / 2 : top - SIDE_RELIEF;
		int y = k >= 2 && !mainF ? Math.max(y0, from) : y0;
		int solidTop = y - 1;
		if ((w.flags & (F_MAIN | F_BARE)) == 0 && y < top - SIDE_LINED) {
			int d = top - SIDE_LINED - 1;
			EqUtil.Meter.spend(2 * perRun);
			if (y < 0) {
				put(e, x, z, y + dy, Math.min(d, -1) + dy, "minecraft:deepslate");
			}
			put(e, x, z, Math.max(y, 0) + dy, d + dy, "minecraft:stone");
			solidTop = d;
			y = d + 1;
		}
		// (runs of the same block merged: a face let go whole is one run of air)
		Run run = null;
		while (y <= top) {
			int b = bedOf(y + sh);
			int end = Math.min(endOf(y + sh) - sh, top);
			if (y < notchFrom && end >= notchFrom) {
				end = notchFrom - 1;
			}
			if (lip && y < top - 1 && end >= top - 1) {
				end = top - 2;
			}
			if (y < hold && end >= hold) {
				end = hold - 1;
			}
			if (y < from) {
				end = Math.min(end, from - 1);
			} else if (y < from + TAPER * dmax) {
				end = Math.min(end, from + TAPER * ((y - from) / TAPER) + TAPER - 1);
			}
			int hard = beds.get(b).hard();
			int d = keep || y >= hold ? 0 : depth(base, notchFrom, lip, top, from, y, hard, dmax);
			// (behind a step's face: only where the face in front is let go; the rest left as it is, out of sight)
			if (only && (keep || depth(openBase, openFrom, false, top, from, y, hard, dmax) < k - 1)) {
				emit(e, x, z, dy, run);
				run = null;
				solidTop = end;
				y = end + 1;
				continue;
			}
			boolean air = d >= k;
			String name = air ? "minecraft:air" : rock(sx, sz, b);
			if (run != null && run.name.equals(name)) {
				run.b = end;
			} else {
				emit(e, x, z, dy, run);
				run = new Run(y, end, name);
			}
			if (!air) {
				solidTop = end;
			}
			y = end + 1;
		}
		// (the soil and what grows on it: let go where the face is set back at the land's top)
		// (a ledge's soil stays; a column made part of a ledge after its soil went stays without it)
		boolean soil = !keep && ((w.flags & F_SOIL) != 0 || (root == 0 && depth(base, notchFrom, lip, top, from, top + 1, 0, dmax) >= k));
		if (soil) {
			// (and what hangs over it: a crown's leaves over a column let go down its whole height would be left in the air, and the
			// land's read, which counts from the column's ground, far below by then, would never see them: neither moved with the plate
			// nor cleared where it was. A trunk's column is kept whole, so only leaves, plants and snow go)
			int g = w.ground + OVER_SOIL;
			if (run != null && EqLand.isAir(run.name)) {
				run.b = g;
			} else {
				emit(e, x, z, dy, run);
				run = new Run(top + 1, g, "minecraft:air");
			}
			emit(e, x, z, dy, run);
			return new int[] {solidTop + 1, 1};
		}
		emit(e, x, z, dy, run);
		return new int[] {w.ground, 0};
	}

	private static final class Run {
		int a, b;
		final String name;

		Run(int a, int b, String name) {
			this.a = a;
			this.b = b;
			this.name = name;
		}
	}

	private void emit(Blocks e, int x, int z, int dy, Run r) {
		if (r != null && r.a + dy <= 319 && r.b + dy >= -64) {
			EqUtil.Meter.spend(perRun);
			run(e, x, z, Math.max(r.a + dy, -64), Math.min(r.b + dy, 319), r.name);
		}
	}
}
