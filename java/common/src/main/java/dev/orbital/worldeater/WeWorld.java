package dev.orbital.worldeater;

import static dev.orbital.util.RustMath.key;
import static dev.orbital.worldeater.WePath.WE_FX_T;
import static dev.orbital.worldeater.WePath.WE_LAND_T;
import static dev.orbital.worldeater.WePath.WE_LEN;

import dev.orbital.Plan;
import dev.orbital.world.Columns;
import dev.orbital.worldeater.WeCatch.Catch;
import dev.orbital.worldeater.WeLand.Hole;
import dev.orbital.worldeater.WeLand.Site;
import dev.orbital.worldeater.WeLand.Trench;
import dev.orbital.worldeater.WePath.WeGeo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/** The World Eater's strike state (the Rust's `World`, `Live`, the holes' and runs' records) and the land's pump (worldeater.rs). */
final class WeWorld {
	// ---- the land's words (mod_data from WE_LAND_T, f32) ----
	static final int WL_CAUGHT = 4, WL_HOLES_N = 12, WL_RUNS_N = 13, WL_HOLE = 16, WL_HW = 16, WL_RUN = 224, WL_RW = 16, WL_FURROW = 320, WL_END = 328;

	static final double R_BREACH = 40.0, R_BITE = 45.0, RF_BITE = 60.0;
	static final float DIG_T = 2.6f;
	static final double KILL = 110.0, LOAD_KNOT = 130.0, LOAD_LINE = 64.0;

	/** A knockback due: when its front reaches the player, from (world), out and up (blocks a tick), how far it reaches. */
	record Shove(double t, double[] from, double out, double up, double reach) {}

	/** A catch decided ahead: made at `catch.tClose` if the player is still within `within` (level) of the axis, else called off. */
	static final class Pending {
		Catch catchh;
		double within;
		double[] at;
	}

	static final class Live {
		/** Where the player has been (strike time, feet), the last second: t, x, y, z. */
		final ArrayDeque<double[]> samples = new ArrayDeque<>();
		final List<Shove> shoves = new ArrayList<>();
		Pending pending;
		Catch catchh;
		boolean calledOff;
		boolean knock;
		boolean held = true;
		/** Where a catch let go of them: t, x, y, z (null: not yet). */
		double[] released;
		/** This strike's holes: their middles (world, the ground's height) and how far out they reach (level): cx, gy, cz, reach. */
		final List<double[]> holes = new ArrayList<>();
	}

	/** A hole: arch i's breach A_i (2 i) or its dive D_i (2 i + 1). */
	static final class HoleRec {
		Hole hole;
		Site site;
		boolean breach;
		double tOpen, tOpenEnd;
		double[] cave = new double[2];
		float jobsEnd;
		final AtomicInteger digMade = new AtomicInteger(), digIn = new AtomicInteger();
	}

	/** A tunnel: the underground run into arch i. */
	static final class RunRec {
		Site site;
		Trench trench;
		double tailIn = -1.0, tailOut = -1.0;
	}

	/** A scouted set of picks for the arch after arch k: k, the survey's tag and columns, the picks. */
	static final class Scout {
		int k;
		int tag;
		List<WeHunt.Pick> picks;
	}

	/** A piece of the land's work, done by the pump once due. */
	static final class Queued {
		float due;
		boolean optional;
		Consumer<Plan> job;
	}

	final WeGeo geo;
	final double[] origin;
	final int seed;
	final boolean terrain, hunt;
	final int floor;
	final double length;
	final int hops;
	WePath path;
	final List<HoleRec> holes = new ArrayList<>();
	final List<RunRec> runs = new ArrayList<>();
	boolean done;
	Scout scout;
	int rings;
	boolean settled;
	final Set<Long> loaded = new HashSet<>();
	final Live live;
	final double[] me0;
	final Supplier<double[]> player;
	/** The caught words: t_close, t_spit, t_free, kind, hole, depth (-1: none). */
	double[] caught = {-1.0, -1.0, -1.0, -1.0, -1.0, -1.0};
	/** fx's Caught words: the jaws' time and the spit's; 0 none. */
	double[] fxCaught = new double[2];
	double[] furrow = {-1.0, -1.0, -1.0, -1.0};
	final List<Queued> pump = new ArrayList<>();
	/** What the world has said of columns' heights (ground.rs's global map): key -> {ground, water}. */
	private final Map<Long, int[]> ground = new HashMap<>();
	private final List<int[]> pendingCols = new ArrayList<>();
	private final List<Integer> pendingTagIds = new ArrayList<>();

	WeWorld(WeGeo geo, double[] origin, int seed, boolean terrain, boolean hunt, int floor, double length, int hops, Live live, double[] me0,
			Supplier<double[]> player) {
		this.geo = geo;
		this.origin = origin;
		this.seed = seed;
		this.terrain = terrain;
		this.hunt = hunt;
		this.floor = floor;
		this.length = length;
		this.hops = hops;
		this.live = live;
		this.me0 = me0;
		this.player = player;
		this.path = new WePath(geo.dir);
	}

	// ---- the world's heights (ground.rs) ----

	/** Ask for the ground under these columns (a survey): its tag. The answers are kept as they come in (`absorb`). */
	int survey(Plan q, float t, List<int[]> cols) {
		int tag = Columns.newTag();
		int[] xz = new int[cols.size() * 2];
		for (int i = 0; i < cols.size(); i++) {
			xz[2 * i] = cols.get(i)[0];
			xz[2 * i + 1] = cols.get(i)[1];
		}
		q.act(t, new Plan.Survey(tag, xz));
		pendingTagIds.add(tag);
		pendingCols.add(xz);
		return tag;
	}

	/** Whether survey `tag` is answered. */
	boolean ready(int tag) {
		return Columns.ground(tag) != null;
	}

	/** Takes in every survey answered by now. */
	private void absorb() {
		for (int i = 0; i < pendingTagIds.size(); i++) {
			int[] g = Columns.ground(pendingTagIds.get(i));
			if (g == null) {
				continue;
			}
			int[] w = Columns.water(pendingTagIds.get(i));
			int[] xz = pendingCols.get(i);
			for (int k = 0; k < xz.length / 2 && k < g.length; k++) {
				if (g[k] != Integer.MIN_VALUE) {
					ground.put(key(xz[2 * k], xz[2 * k + 1]), new int[] {g[k], w != null && k < w.length ? w[k] : 0});
				}
			}
			pendingTagIds.remove(i);
			pendingCols.remove(i);
			i--;
		}
	}

	/** The ground's height at a column (ground.rs's `at`), or null. */
	Integer groundAt(int x, int z) {
		absorb();
		int[] g = ground.get(key(x, z));
		return g == null ? null : g[0];
	}

	/** The water standing over it (0 when none or not known). */
	int waterAt(int x, int z) {
		absorb();
		int[] g = ground.get(key(x, z));
		return g == null ? 0 : g[1];
	}

	// ---- positions ----

	double[] world(double[] p) {
		return new double[] {origin[0] + p[0], origin[1] + p[1], origin[2] + p[2]};
	}

	/** Where the player is now (in the world): the last sample, or as it fired. */
	double[] me() {
		double[] s = live.samples.peekLast();
		if (s != null) {
			return new double[] {s[1], s[2], s[3]};
		}
		double[] p = player == null ? null : player.get();
		return p != null ? p : me0;
	}

	/** How fast the player has been moving (level, blocks a second) over the last second. */
	double[] meV() {
		double[] a = live.samples.peekFirst(), b = live.samples.peekLast();
		if (a != null && b != null && b[0] - a[0] > 0.2) {
			return new double[] {(b[1] - a[1]) / (b[0] - a[0]), (b[3] - a[3]) / (b[0] - a[0])};
		}
		return new double[2];
	}

	boolean catching() {
		return live.pending != null || (live.catchh != null && !live.catchh.done);
	}

	double[] holeAt(int h) {
		WePath.WeArch a = path.arches.get(h / 2);
		return h % 2 == 0 ? a.from : a.to;
	}

	Hole holeOf(int h) {
		double[] w = world(holeAt(h));
		double r = h % 2 == 0 ? R_BREACH : R_BITE, rf = h % 2 == 0 ? R_BREACH : RF_BITE;
		return new Hole(w[0], w[2], (int) Math.floor(w[1]) - 1, r, rf, seed ^ (0x9e37 * (h + 1)));
	}

	/** Whether column (x, z) is in any hole but `h` (or its wall), `pad` further out. */
	boolean inOther(int h, int x, int z, double pad) {
		for (int j = 0; j < holes.size(); j++) {
			if (j != h && holes.get(j).hole.holds(x, z, pad)) {
				return true;
			}
		}
		return false;
	}

	/** The strike's end for fx (its dust faded by then). */
	double fxEnd() {
		if (path.arches.isEmpty()) {
			return length - 0.5;
		}
		WePath.WeArch last = path.arches.get(path.arches.size() - 1);
		double tail = WeHunt.timeAt(path.knots(), last.s1() + WE_LEN);
		double rings = 0.0;
		for (RunRec r : runs) {
			if (r.trench != null) {
				rings = Math.max(rings, (double) r.trench.t1 + 4.0);
			}
		}
		return Math.min(Math.max(tail + 15.0, rings), length - 0.5);
	}

	/** The land's words (WE_LAND_T on), as they stand. */
	int[] words() {
		float[] w = new float[WL_END];
		java.util.Arrays.fill(w, -1.0f);
		w[0] = 1.0f;
		w[1] = hunt ? 1.0f : 0.0f;
		w[2] = terrain ? 1.0f : 0.0f;
		w[3] = 2.0f;
		for (int i = 0; i < 6; i++) {
			w[WL_CAUGHT + i] = (float) caught[i];
		}
		w[WL_HOLES_N] = holes.size();
		w[WL_RUNS_N] = runs.size();
		for (int h = 0; h < holes.size() && h < (WL_RUN - WL_HOLE) / WL_HW; h++) {
			HoleRec r = holes.get(h);
			WePath.WeArch a = path.arches.get(h / 2);
			double[] at = r.breach ? a.from : a.to;
			int o = WL_HOLE + h * WL_HW;
			double[] row = {at[0], at[1], at[2], r.hole.r, r.hole.rf, r.tOpen, r.tOpenEnd, r.cave[0], r.cave[1], h / 2, r.hole.rim, r.hole.fell, r.breach ? 1.0 : 2.0};
			for (int j = 0; j < row.length; j++) {
				w[o + j] = (float) row[j];
			}
		}
		for (int k = 0; k < runs.size() && k < (WL_FURROW - WL_RUN) / WL_RW; k++) {
			RunRec r = runs.get(k);
			WePath.WeArch a = path.arches.get(k);
			int o = WL_RUN + k * WL_RW;
			double t0 = -1.0, t1 = -1.0, rings = 0.0;
			if (r.trench != null) {
				t0 = r.trench.t0;
				t1 = r.trench.t1;
				rings = r.trench.rings;
			}
			double[] row = {a.runFrom[0], a.runFrom[1], a.runFrom[2], a.from[0], a.from[1], a.from[2], t0, t1, WeLand.TR_W, WeLand.TR_D, rings, r.tailIn, r.tailOut};
			for (int j = 0; j < row.length; j++) {
				w[o + j] = (float) row[j];
			}
		}
		for (int i = 0; i < 4; i++) {
			w[WL_FURROW + i] = (float) furrow[i];
		}
		int[] out = new int[WL_END];
		for (int i = 0; i < WL_END; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}

	/** The land's words and fx's, given at `t`. */
	void giveWords(Plan q, float t) {
		q.act(t, new Plan.Words(WE_LAND_T, words()));
		int[] fx = {Float.floatToRawIntBits((float) fxCaught[0]), Float.floatToRawIntBits((float) fxCaught[1]), Float.floatToRawIntBits((float) fxEnd())};
		q.act(t, new Plan.Words(WE_FX_T, fx));
	}

	// ---- the pump ----

	private static final float SHED = 1.0f;
	private static final long PUMP_FILL = 2_500_000;

	/** A hole's work: its jobs due from `start`, `dt` apart; those from `optFrom` on optional. */
	void seq(float start, float dt, List<Consumer<Plan>> jobs, int optFrom) {
		for (int i = 0; i < jobs.size(); i++) {
			float due = start + dt * i;
			int at = 0;
			while (at < pump.size() && pump.get(at).due <= due) {
				at++;
			}
			Queued x = new Queued();
			x.due = due;
			x.optional = i >= optFrom;
			x.job = jobs.get(i);
			pump.add(at, x);
		}
	}

	/** The land's own stage, every tick it has work due: as many due jobs as fit (the earliest first), optional ones more than SHED late dropped. */
	void pump(Plan q, float at, float until) {
		float now = Math.max(WeUtil.clock(), at);
		int shed = 0;
		while (true) {
			Queued j = null;
			if (!pump.isEmpty() && pump.get(0).due <= now) {
				j = pump.remove(0);
			}
			if (j == null) {
				break;
			}
			if (j.optional && (now - j.due > SHED || WeQuality.tier() == 0)) {
				shed++;
				continue;
			}
			int from = q.ev.size();
			j.job.accept(q);
			if (j.optional) {
				for (int i = from; i < q.ev.size(); i++) {
					if (q.ev.get(i).act() instanceof Plan.Edit e) {
						e.blocks().shed = true;
					}
				}
			}
			if (WeUtil.Meter.spent() >= PUMP_FILL) {
				break;
			}
		}
		if (shed > 0) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "worldeater: {} pieces of dressing shed at {} s (behind)", shed, now);
		}
		boolean busy = !pump.isEmpty() && pump.get(0).due <= now + 0.05f;
		if (at < until) {
			float t = at + (busy ? 0.1f : 0.2f);
			WeUtil.later(q, t, q2 -> pump(q2, t, until));
		}
	}

	// ---- forceloads ----

	/** The chunks within `reach` of the segments (from the origin, level), as forceload boxes a row of chunks each, less those already held. */
	static List<int[]> loadBoxes(double[] origin, List<double[][]> segs, double reach, Set<Long> held) {
		TreeSet<int[]> set = new TreeSet<>((p, r) -> p[0] != r[0] ? Integer.compare(p[0], r[0]) : Integer.compare(p[1], r[1]));
		for (double[][] s : segs) {
			double[] a = s[0], b = s[1];
			double ax = origin[0] + a[0], az = origin[2] + a[2];
			double bx = origin[0] + b[0], bz = origin[2] + b[2];
			int c0 = WeUtil.i32(Math.floor((Math.min(ax, bx) - reach) / 16.0)), c1 = WeUtil.i32(Math.floor((Math.max(ax, bx) + reach) / 16.0));
			int k0 = WeUtil.i32(Math.floor((Math.min(az, bz) - reach) / 16.0)), k1 = WeUtil.i32(Math.floor((Math.max(az, bz) + reach) / 16.0));
			double dx = bx - ax, dz = bz - az;
			double l2 = Math.max(dx * dx + dz * dz, 1e-9);
			for (int k = k0; k <= k1; k++) {
				for (int c = c0; c <= c1; c++) {
					double mx = c * 16 + 8.0, mz = k * 16 + 8.0;
					double u = RustMath.maxMin(((mx - ax) * dx + (mz - az) * dz) / l2, 0.0, 1.0);
					if (Math.hypot(mx - ax - u * dx, mz - az - u * dz) <= reach + 11.4 && held.add(key(k, c))) {
						set.add(new int[] {k, c});
					}
				}
			}
		}
		WeUtil.Meter.spend(2_000L * set.size());
		List<int[]> out = new ArrayList<>();
		for (int[] kc : set) {
			int k = kc[0], c = kc[1];
			int[] l = out.isEmpty() ? null : out.get(out.size() - 1);
			if (l != null && l[1] == k * 16 && l[2] == c * 16 - 1 && (l[2] - l[0] + 1) / 16 < 32) {
				l[2] = c * 16 + 15;
			} else {
				out.add(new int[] {c * 16, k * 16, c * 16 + 15, k * 16 + 15});
			}
		}
		return out;
	}

	void forceload(Plan q, float t, List<double[][]> segs, double reach) {
		if (!terrain) {
			return;
		}
		for (int[] b : loadBoxes(origin, segs, reach, loaded)) {
			WePlan.at(q, t, "forceload add " + b[0] + " " + b[1] + " " + b[2] + " " + b[3]);
			q.act((float) (length - 1.0), new Plan.Spare("forceload remove " + b[0] + " " + b[1] + " " + b[2] + " " + b[3]));
		}
	}
}
