package dev.orbital.worldeater;

import static dev.orbital.worldeater.WePath.WE_BODY_T;
import static dev.orbital.worldeater.WePath.WE_BREACH;
import static dev.orbital.worldeater.WePath.WE_FX_T;
import static dev.orbital.worldeater.WePath.WE_LEN;
import static dev.orbital.worldeater.WeWorld.DIG_T;
import static dev.orbital.worldeater.WeWorld.KILL;
import static dev.orbital.worldeater.WeWorld.LOAD_KNOT;
import static dev.orbital.worldeater.WeWorld.LOAD_LINE;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import dev.orbital.worldeater.WeHunt.Kind;
import dev.orbital.worldeater.WeLand.Hole;
import dev.orbital.worldeater.WeLand.Site;
import dev.orbital.worldeater.WeLand.Trench;
import dev.orbital.worldeater.WeWorld.HoleRec;
import dev.orbital.worldeater.WeWorld.RunRec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The World Eater's plan (worldeater.rs; laser 19): a mountain-sized worm. Its wormsign ploughs through the land to the target, it
 * bursts out of it there, arcs over, bites back into the land and pours through, along a path that is data (WePath, the table the
 * pass reads from word 0). Two takes: SCRIPTED (PLAN.md's one-arch show, 46 s) and HUNT (the default, 90 s: the worm decides as it
 * goes, WeHunting). The per-tick part is WeHand (Plan.Hand): the knockback, the carry of a swallowed player.
 */
public final class WePlan {
	private WePlan() {}

	public static final int WE_OPT_SCRIPTED = 1, WE_OPT_NO_KNOCK = 2;

	/** The strike's length for each take. */
	public static float weLength(int option) {
		return (option & WE_OPT_SCRIPTED) != 0 ? (float) WePath.WE_LEN_S : (float) WeHunt.WE_HUNT_LEN;
	}

	static final double SIGN_NEAR = 290.0, SIGN_PASS = 70.0;

	/** A command written out: the meter counts it (strike.rs's Plan::at). */
	static void at(Plan q, float t, String cmd) {
		WeUtil.Meter.spend(2_500);
		q.at(t, cmd);
	}

	/** The first approach's way (`sign_dir`, W0 to the target): turned towards the player so its line passes SIGN_PASS beside them. */
	static double[] signWay(double[] me, int seed) {
		double d = Math.hypot(me[0], me[2]);
		if (d < 1.0) {
			return WePath.weDirRule(me, seed);
		}
		double[] u = {me[0] / d, me[2] / d};
		double l = WePath.WE_SIGN;
		double thNear = Math.acos(RustMath.maxMin((l * l + d * d - SIGN_NEAR * SIGN_NEAR) / (2.0 * l * d), -1.0, 1.0));
		double thPass = d < l ? Math.asin(Math.min(SIGN_PASS / d, 1.0)) : 0.0;
		double th = Math.min(thPass, Math.max(thNear, 0.0));
		double side = Integer.remainderUnsigned(seed, 2) == 1 ? 1.0 : -1.0;
		double sn = Math.sin(th * side), cs = Math.cos(th * side);
		double[] w = {u[0] * cs - u[1] * sn, u[0] * sn + u[1] * cs};
		return new double[] {-w[0], -w[1]};
	}

	/** A heavy jolt for a breach or a bite `d` blocks off, `big` how hard at its heart (0 to 1). */
	static void jolt(Plan q, double t, double d, float big) {
		float fo = SoundMath.falloff(d);
		float tt = (float) t + (float) (d / 1715.0);
		q.shake(tt, big * fo, 1.6f);
		for (int n = 0; n < 6; n++) {
			q.shake(tt + 0.08f + 0.12f * n, (1.0f - 0.12f * n) * big * fo * 0.8f, 0.25f);
		}
		q.shake(tt + 0.6f, 0.5f * big * fo, 4.0f);
	}

	static double dist(double[] a, double[] b) {
		return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
	}

	static void killAlong(Plan q, double t, double[] a, double[] b) {
		int n = (int) Math.max(Math.ceil(Math.hypot(b[0] - a[0], b[2] - a[2]) / 70.0), 1.0);
		for (int j = 0; j <= n; j++) {
			double f = (double) j / n;
			double[] p = {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
			at(q, (float) t + 0.05f * j, "execute positioned " + RustMath.fmt(p[0], 1) + " " + RustMath.fmt(p[1], 1) + " " + RustMath.fmt(p[2], 1)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + Plan.num(KILL) + "]");
		}
	}

	// ---- the plan ----

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim, float shaderSeed,
			double[] me, int option, Supplier<double[]> player) {
		long seedI = ((long) bx * 73_856_093L) ^ ((long) bz * 19_349_663L) ^ (long) by;
		Plan p = new Plan(laser, new Rng(seedI), bx, by, bz);
		double[] origin = {bx + 0.5, by + 1.0, bz + 0.5};
		int seed = RustMath.u32(shaderSeed);
		WePath.WeGeo geo = WePath.weGeo(origin, me, seed);
		boolean hunting = (option & WE_OPT_SCRIPTED) == 0;
		double length = weLength(option);
		int hops = 2 + (RustMath.mh(1, seed, 0x3a0) < 0.5 ? 1 : 0);
		WeWorld.Live live = new WeWorld.Live();
		live.knock = (option & WE_OPT_NO_KNOCK) == 0;
		WeWorld st = new WeWorld(geo, origin, seed, terrain, hunting, WeUtil.bedrockTop(dim), length, hops, live, me, player);
		p.act(0.0f, new Plan.Hand(new WeHand(live, st.floor)));
		// (the ground's tremor building as the head comes in under the land)
		double d = Math.hypot(me[0] - origin[0], me[2] - origin[2]);
		float fo = SoundMath.falloff(d);
		float t = 2.0f;
		while (t < (float) WePath.WE_SIGN_T) {
			p.shake(t, 0.05f + 0.1f * t / (float) WePath.WE_SIGN_T * fo, 0.8f);
			t += 0.7f;
		}
		if (terrain) {
			double[] sw = signWay(geo.me, seed);
			double half = 0.5 * WePath.WE_SIGN;
			at(p, (float) WePath.WE_SIGN_T, "execute positioned " + RustMath.fmt(origin[0] - sw[0] * half, 1) + " " + RustMath.fmt(origin[1], 1) + " "
					+ RustMath.fmt(origin[2] - sw[1] * half, 1) + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + Plan.num(KILL) + "]");
		}
		// (the land's pump: a queue of this strike's own)
		float until = (float) length - 0.5f;
		WeUtil.later(p, 0.1f, q -> st.pump(q, 0.1f, until));
		// the rest on the tick after it fires (the plan's own call kept light: a tick's fuel)
		WeUtil.later(p, 0.05f, q -> start(q, st, hunting, by + 1));
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	// ---- the strike's start ----

	/**
	 * The strike's start, on the tick after it fires: a hunt's first arch (its first hop, aimed at the player), the pass's table and the
	 * body's (tinted once the land at the target is read), the sounds, every arch's events, the furrow, every hole's and W0's land
	 * heights, the watcher.
	 */
	static void start(Plan q, WeWorld s, boolean hunting, int gy) {
		float t0 = 0.05f;
		double[] sign = signWay(s.geo.me, s.seed);
		// (the show's one arch, as we_default_plan has it, its approach from W0 on the sign's way)
		WePath path = new WePath(sign);
		{
			double len = WePath.weArcTable(0.5 * WePath.WE_SPAN, WePath.WE_APEX)[0];
			double pour = len / (WePath.WE_TAIL_IN - WePath.WE_TAIL_OUT);
			String e = path.tryPush(new double[3], s.geo.d, WePath.WE_APEX, WE_BREACH, WePath.WE_V_BREACH, WePath.WE_BITE, pour,
					new double[] {WePath.WE_BELLOW[0], WePath.WE_BELLOW[1], 0.5 * len, WePath.WE_V_HOLD});
			if (e != null) {
				path = WePath.defaultPlan(s.geo);
			}
		}
		if (hunting) {
			WePath empty = new WePath(sign);
			double[] me = s.me();
			double[] aim = {me[0] - s.origin[0], me[2] - s.origin[2]};
			List<WeHunt.Pick> picks = WeHunt.picks(empty, aim, Kind.HOP, WeHunt.kindOf(1, s.hops), 0.0, false, RustMath.mh(0, s.seed, 0x3a1));
			for (int i = 0; i < Math.min(14, picks.size()); i++) {
				WePath np = WeHunt.withPick(empty, picks.get(i), Kind.HOP, Kind.HOP.speeds()[0], 100.0, 0.0, RustMath.mh(0, s.seed, 0x3a2));
				if (np != null) {
					path = np;
					break;
				}
			}
		}
		s.path = path;
		// the pass's table (the path from word 0, the body's words at WE_BODY_T), the sounds of every arch it has now
		q.act(t0, new Plan.Table(path.words()));
		q.act(t0, new Plan.Words(WE_BODY_T, WeBody.weBodyWords()));
		q.act(t0, new Plan.Words(WE_FX_T + WeFx.WEF_BK, WeFx.weFxWords(0, 0)));
		if (s.hunt) {
			q.ev.addAll(WeSounds.weArchCues(s.geo, path, 0, s.me0));
		} else {
			q.ev.addAll(WeSounds.weCues(s.geo, path, s.me0));
		}
		int n = s.path.arches.size();
		for (int k = 0; k < n; k++) {
			archEvents(q, s, k, t0);
		}
		// every hole's land and W0's asked; the heights put on the path (and the table given again) once the world answers;
		// the body's words again with the biome's tints of the land at the target
		List<int[]> cols = new ArrayList<>();
		for (WePath.WeArch a : s.path.arches) {
			for (double[] k : new double[][] {a.from, a.to}) {
				double[] w = s.world(k);
				cols.add(new int[] {WeUtil.i32(Math.floor(w[0])), WeUtil.i32(Math.floor(w[2]))});
			}
		}
		double[] w0w = s.world(s.path.arches.get(0).runFrom);
		int[] w0 = {WeUtil.i32(Math.floor(w0w[0])), WeUtil.i32(Math.floor(w0w[2]))};
		List<int[]> all = new ArrayList<>(cols);
		all.add(w0);
		int tag = s.survey(q, 0.1f, all);
		int tint = Columns.newTag();
		q.act(0.1f, new Plan.Read(tint, new int[] {WeUtil.i32(Math.floor(s.origin[0])), WeUtil.i32(Math.floor(s.origin[2]))}, 1, 1));
		WeUtil.later(q, 0.4f, q2 -> feet(q2, s, tag, tint, cols, w0, gy, 0.4f));
		WeUtil.later(q, 1.0f, q2 -> watch(q2, s, 1.0f));
		s.giveWords(q, t0);
	}

	private static void feet(Plan q, WeWorld s, int tag, int tint, List<int[]> cols, int[] w0, int gy, float at) {
		if (!s.ready(tag)) {
			if (at < (float) WE_BREACH - 1.0f) {
				WeUtil.later(q, at + 0.2f, q2 -> feet(q2, s, tag, tint, cols, w0, gy, at + 0.2f));
			}
			return;
		}
		for (int i = 0; i < cols.size(); i++) {
			Integer g = s.groundAt(cols.get(i)[0], cols.get(i)[1]);
			if (g != null) {
				s.path.setHoleHeight(i, g + s.waterAt(cols.get(i)[0], cols.get(i)[1]) - gy);
			}
		}
		Integer g0 = s.groundAt(w0[0], w0[1]);
		if (g0 != null) {
			s.path.setSignHeight(g0 + s.waterAt(w0[0], w0[1]) - gy);
		}
		q.act(at, new Plan.Words(0, s.path.words()));
		Columns.Answer a = Columns.take(tint);
		if (a != null) {
			int[] gf = a.tintsAt(0);
			q.act(at, new Plan.Words(WE_BODY_T, WeBody.weBodyWordsTinted(gf[0], gf[1])));
			q.act(at, new Plan.Words(WE_FX_T + WeFx.WEF_BK, WeFx.weFxWords(gf[0], gf[1])));
		}
		// (the holes' ground with it)
		for (int i = 0; i < Math.min(s.holes.size(), cols.size()); i++) {
			s.holes.get(i).hole.g = s.holeOf(i).g;
		}
	}

	// ---- an arch ----

	/**
	 * Everything arch `k` brings, as it is planned (at the start for the first, or as it is appended): its tunnel's and its line's
	 * chunks, its two holes (the breach A_k as it comes out, the dive D_k as it goes in) and their land, jolts, knockback and kills, its
	 * tunnel's land, the check whether it closes over the player, and the next arch's planning.
	 */
	static void archEvents(Plan q, WeWorld s, int k, float now) {
		WePath.WeArch a = s.path.arches.get(k).copy();
		double[] aW = s.world(a.from), dW = s.world(a.to), runW = s.world(a.runFrom), me = s.me();
		double len = s.length;
		boolean big = a.hold != null || a.apex >= 200.0;
		s.forceload(q, now, List.of(new double[][] {a.runFrom, a.from}, new double[][] {a.from, a.to}), LOAD_LINE);
		s.forceload(q, now, List.of(new double[][] {a.from, a.from}, new double[][] {a.to, a.to}), LOAD_KNOT);
		// (the wormsign's run worked out on a stage of its own: a point and a head a tick of the run, hundreds)
		WeUtil.soon(q, now + 0.05f, q2 -> buckRun(q2, s, k, Math.max(WeUtil.clock(), now + 0.05f)));
		Hole hb = s.holeOf(2 * k), hd = s.holeOf(2 * k + 1);
		double dig = DIG_T;
		for (Hole h : new Hole[] {hb, hd}) {
			s.live.holes.add(new double[] {h.cx, h.g + 1, h.cz, h.reachMax() + 2.0});
		}
		HoleRec rb = new HoleRec();
		rb.hole = hb;
		rb.breach = true;
		rb.tOpen = a.tOut;
		rb.tOpenEnd = a.tOut + dig;
		rb.cave = new double[] {-1.0, -1.0};
		s.holes.add(rb);
		HoleRec rd = new HoleRec();
		rd.hole = hd;
		rd.breach = false;
		rd.tOpen = a.tIn;
		rd.tOpenEnd = a.tIn + dig;
		rd.cave = new double[] {a.tIn + dig + 0.6, a.tIn + dig + 3.6};
		s.holes.add(rd);
		s.runs.add(new RunRec());
		// ---- each hole's dig, logged as it goes in against when it was due
		if (s.terrain) {
			int[] hs = {2 * k, 2 * k + 1};
			double[] dues = {a.tOut, a.tIn};
			for (int i = 0; i < 2; i++) {
				int h = hs[i];
				float due = (float) dues[i];
				float at = Math.max(due + DIG_T, now + 0.1f);
				WeUtil.later(q, at, q2 -> holeLog(q2, s, h, due, at));
			}
		}
		// ---- out at A_k: the breach
		double dOut = dist(aW, me);
		jolt(q, a.tOut, dOut, k == 0 ? 0.9f : big ? 0.8f : 0.6f);
		double[] oc = k == 0 ? new double[] {0.7, 0.5, 300.0} : new double[] {0.5, 0.4, 220.0};
		s.live.shoves.add(new WeWorld.Shove(a.tOut + dOut / 343.0, aW, oc[0], oc[1], oc[2]));
		if (s.terrain) {
			// (round where it came out, and along the land over its run)
			killAlong(q, a.tOut + 0.1, aW, aW);
			killAlong(q, a.tOut + 0.3, runW, aW);
		}
		WeUtil.later(q, Math.max((float) (a.tOut - 1.0), now + 0.05f), q2 -> WeHunting.breachCatch(q2, s, k));
		breachLand(q, s, k, now);
		// ---- in at D_k: the bite
		double dIn = dist(dW, me);
		jolt(q, a.tIn, dIn, big ? 1.0f : 0.65f);
		double[] ic = big ? new double[] {0.9, 0.6, 420.0} : new double[] {0.55, 0.4, 230.0};
		s.live.shoves.add(new WeWorld.Shove(a.tIn + dIn / 343.0, dW, ic[0], ic[1], ic[2]));
		if (s.terrain) {
			killAlong(q, a.tIn + 0.2, aW, dW);
			at(q, (float) a.tIn + 6.0f, "execute positioned " + RustMath.fmt(dW[0], 1) + " " + RustMath.fmt(dW[1], 1) + " " + RustMath.fmt(dW[2], 1)
					+ " run kill @e[type=minecraft:item,distance=.." + Plan.num(KILL) + "]");
		}
		biteLand(q, s, 2 * k + 1, a.tIn, now);
		// ---- its tunnel's land, read once the breach's hole is in (it caves in behind the tail: `watch`)
		WeUtil.later(q, Math.min(Math.max((float) (a.tOut + 3.0), now + 0.5f), (float) len - 2.0f), q2 -> runRead(q2, s, k));
		// ---- what comes next: the scout and the decision 1.6 s before it comes down
		WeUtil.soon(q, Math.max((float) (a.tIn - 3.0), now + 0.05f), q2 -> WeHunting.scout(q2, s, k));
		WeUtil.soon(q, Math.max((float) (a.tIn - 2.0), now + 0.1f), q2 -> WeHunting.decide(q2, s, k));
		s.giveWords(q, Math.max(now, 0.05f));
	}

	// ---- the land ----

	/** Part `p` of `n` of a site's cells within `r` (rows) of a hole's middle row `cz`. */
	static int[] partRows(Site site, int p, int n, double cz, double r) {
		int[] ab = site.rows(WeUtil.i32(Math.floor(cz - r)), WeUtil.i32(Math.ceil(cz + r)));
		int a = ab[0], b = ab[1];
		int per = Math.max((b - a + n - 1) / n, 1);
		return new int[] {a + p * per, Math.min(a + (p + 1) * per, b)};
	}

	/** Part `p` of `n` of a site's cells (worked out as the job runs: the site is made after the jobs are planned). */
	static int[] part(Site site, int p, int n) {
		int len = site.cells.length;
		int per = Math.max((len + n - 1) / n, 1);
		return new int[] {p * per, (p + 1) * per};
	}

	static final double BITE_SITE_R = 100.0;

	/** What hangs round a hole, in bands of rows (edits at `t`). */
	static void tidyJobs(List<Consumer<Plan>> jobs, Site site, Hole hole0, double reach, float t) {
		Hole hole = hole0.copy();
		int rr = WeUtil.i32(Math.ceil(reach)) + 2;
		int iz = WeUtil.i32(Math.floor(hole.cz));
		int bands = reach < 100.0 ? 2 : 4;
		int per = (2 * rr + 1 + bands - 1) / bands;
		for (int b = 0; b < bands; b++) {
			int z0 = iz - rr + b * per, z1 = Math.min(iz - rr + (b + 1) * per - 1, iz + rr);
			jobs.add(q -> WeLand.tidyRows(q, site, hole, reach, z0, z1, t));
		}
	}

	/**
	 * The land at hole `j` (a dive's) for the head coming down at `t_in`: read now, worked out in the seconds before (each edit timed:
	 * the hole from the middle out as the head goes in, its rim caving after, the trees round it felled, what hangs, the sculk creeping out).
	 */
	static void biteLand(Plan q, WeWorld s, int j, double tInD, float now) {
		if (!s.terrain) {
			return;
		}
		Hole hole = s.holes.get(j).hole.copy();
		int floor = s.floor;
		java.util.concurrent.atomic.AtomicInteger made = s.holes.get(j).digMade, dug = s.holes.get(j).digIn;
		Site site = new Site();
		s.holes.get(j).site = site;
		float tIn = (float) tInD;
		// (after its arch's breach's own work, which comes first)
		float after = s.holes.get(j - 1).jobsEnd;
		float start = Math.min(Math.max(Math.max(now + 1.7f, tIn - 5.0f), after), tIn - 1.0f);
		// (read shortly before its work: its work reaches 82 out, its sculk a little past 100: a disc of 100 read)
		WeLand.readNew(q, Math.max(start - 1.3f, now + 0.05f), site, start, () -> WeLand.disc(hole.cx, hole.cz, BITE_SITE_R));
		List<Consumer<Plan>> jobs = new ArrayList<>();
		for (int pi = 0; pi < 9; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 9, hole.cz, hole.reachMax() + 1.0);
				WeLand.dig(q2, site, hole, floor, tIn + 0.05f, tIn + DIG_T, r[0], r[1], made, dug);
			});
		}
		for (int pi = 0; pi < 4; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 4, hole.cz, hole.reachMax() + 1.0);
				WeLand.funnel(q2, site, hole, tIn + DIG_T + 0.6f, tIn + DIG_T + 3.6f, r[0], r[1]);
			});
		}
		for (int pi = 0; pi < 12; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 12, hole.cz, 82.0);
				WeLand.heap(q2, site, hole, 0.0, 80.0, tIn + 0.4f, r[0], r[1], (x, z) -> s.inOther(j, x, z, 2.0));
			});
		}
		int optFrom = jobs.size();
		jobs.add(q2 -> WeLand.felled(q2, site, hole, tIn + 0.4f, 0, Integer.MAX_VALUE));
		tidyJobs(jobs, site, hole, 82.0, tIn + DIG_T + 3.8f);
		for (int pi = 0; pi < 3; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 3, hole.cz, hole.reachMax() + 44.0);
				WeLand.sculk(q2, site, hole, tIn + DIG_T + 3.0f, 7.0f, r[0], r[1]);
			});
		}
		float dt = Math.max(0.05f, Math.min(0.25f, (tIn - 0.3f - start) / jobs.size()));
		s.seq(start, dt, jobs, optFrom);
	}

	/**
	 * Arch `k`'s breach hole A_k: read as it is planned, worked out before the head breaks out at `t_out` (the hole dug from then, as the
	 * body comes up through it), its rim heaped and the trees round it felled, blocks and trees thrown out, sculk creeping out after.
	 */
	static void breachLand(Plan q, WeWorld s, int k, float now) {
		int h = 2 * k;
		if (!s.terrain) {
			return;
		}
		Hole hole = s.holes.get(h).hole.copy();
		int floor = s.floor;
		double tOut = s.path.arches.get(k).tOut;
		java.util.concurrent.atomic.AtomicInteger made = s.holes.get(h).digMade, dug = s.holes.get(h).digIn;
		Site site = new Site();
		s.holes.get(h).site = site;
		float t = (float) tOut;
		float start = Math.max(now + 1.3f, t - 6.5f);
		WeLand.readNew(q, now + 0.05f, site, start - 0.1f, () -> WeLand.disc(hole.cx, hole.cz, WeLand.SITE_R));
		List<Consumer<Plan>> jobs = new ArrayList<>();
		for (int pi = 0; pi < 9; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 9, hole.cz, hole.reachMax() + 1.0);
				WeLand.dig(q2, site, hole, floor, t, t + DIG_T, r[0], r[1], made, dug);
			});
		}
		double rim = k == 0 ? 6.0 : 4.5;
		int n = k == 0 ? 110 : 80;
		for (int pi = 0; pi < 24; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = part(site, pp, 24);
				WeLand.heap(q2, site, hole, rim, 120.0, t + 0.05f, r[0], r[1], (x, z) -> s.inOther(h, x, z, 2.0));
			});
		}
		int optFrom = jobs.size();
		jobs.add(q2 -> WeLand.thrown(q2, site, hole, t, n, k == 0 ? 5 : 3));
		jobs.add(q2 -> WeLand.felled(q2, site, hole, t + 0.05f, 0, Integer.MAX_VALUE));
		tidyJobs(jobs, site, hole, 122.0, t + DIG_T + 0.6f);
		for (int pi = 0; pi < 3; pi++) {
			int pp = pi;
			jobs.add(q2 -> {
				int[] r = partRows(site, pp, 3, hole.cz, hole.reachMax() + 44.0);
				WeLand.sculk(q2, site, hole, t + DIG_T + 1.0f, 7.0f, r[0], r[1]);
			});
		}
		// (packed: the stages after it, the dive's, get the room)
		float dt = Math.max(0.05f, Math.min(0.1f, (t + 1.5f - start) / jobs.size()));
		s.holes.get(h).jobsEnd = start + dt * jobs.size();
		s.seq(start, dt, jobs, optFrom);
	}

	/** Tunnel `k`'s land (the run into arch k: W0 to A_0, or D_k-1 to A_k), read once its breach's hole is in. */
	static void runRead(Plan q, WeWorld s, int k) {
		if (!s.terrain) {
			return;
		}
		WePath.WeArch ar = s.path.arches.get(k);
		double[] aw = s.world(ar.runFrom), bw = s.world(ar.from);
		double[] a = {aw[0], aw[2]}, b = {bw[0], bw[2]};
		List<Hole> holes = new ArrayList<>();
		for (HoleRec h : s.holes) {
			holes.add(h.hole.copy());
		}
		// (only the holes near its line asked about each of its columns)
		double w = WeLand.TR_W * 1.35;
		double dx = b[0] - a[0], dz = b[1] - a[1];
		double l2 = Math.max(dx * dx + dz * dz, 1e-9);
		List<Hole> near = new ArrayList<>();
		for (Hole h : holes) {
			double u = RustMath.maxMin(((h.cx - a[0]) * dx + (h.cz - a[1]) * dz) / l2, 0.0, 1.0);
			if (Math.hypot(h.cx - a[0] - u * dx, h.cz - a[1] - u * dz) < w + h.reachMax() + 2.0) {
				near.add(h);
			}
		}
		List<int[]> cols = new ArrayList<>();
		float now = Math.max(WeUtil.clock(), 0.0f);
		float len = (float) s.length;
		int parts = (int) Math.max(Math.ceil(Math.sqrt(l2) / 120.0), 1.0);
		for (int p = 0; p < parts; p++) {
			int pp = p;
			WeUtil.later(q, now + 0.05f * p, q2 -> {
				List<int[]> part = WeLand.corridorPart(a, b, w, (x, z) -> {
					for (Hole h : near) {
						if (h.holds(x, z, 0.0)) {
							return true;
						}
					}
					return false;
				}, pp, parts);
				WeUtil.Meter.spend(300L * part.size() * (1 + near.size()));
				cols.addAll(part);
				if (pp + 1 == parts) {
					Site site = new Site(new ArrayList<>(cols));
					cols.clear();
					s.runs.get(k).site = site;
					float t = Math.max(WeUtil.clock(), 0.0f);
					WeLand.read(q2, t + 0.05f, site, len - 3.0f);
				}
			});
		}
	}

	/**
	 * Every half second: the trenches over the tunnels whose tail is about to go through (once that time can no longer change), the
	 * settling after the last.
	 */
	static void watch(Plan q, WeWorld s, float at) {
		float now = Math.max(WeUtil.clock(), at);
		List<double[]> fire = new ArrayList<>();
		{
			var kn = s.path.knots();
			// (the schedule is fixed up to the last arch's landing; past it only once no more arches can come)
			double fixed = s.done ? Double.MAX_VALUE : s.path.arches.isEmpty() ? 0.0 : s.path.arches.get(s.path.arches.size() - 1).tIn;
			for (int k = 0; k < s.runs.size(); k++) {
				if (s.runs.get(k).trench != null) {
					continue;
				}
				WePath.WeArch a = s.path.arches.get(k);
				double tailIn = WeHunt.timeAt(kn, a.runS() + WE_LEN);
				double tailOut = WeHunt.timeAt(kn, a.s0 + WE_LEN);
				if (tailOut <= fixed && tailIn - (double) now <= 2.2) {
					fire.add(new double[] {k, tailIn, tailOut});
				}
			}
		}
		for (double[] f : fire) {
			sink(q, s, (int) f[0], f[1], f[2], now);
		}
		boolean doneAll = s.done && s.runs.stream().allMatch(r -> r.trench != null) && !s.settled;
		if (doneAll) {
			s.settled = true;
			Trench lastT = null;
			for (RunRec r : s.runs) {
				if (r.trench != null && (lastT == null || r.trench.t1 >= lastT.t1)) {
					lastT = r.trench;
				}
			}
			double t = lastT == null ? (double) now + 1.0 : (double) lastT.t1 + 0.6;
			double[] atp = lastT == null ? new double[3] : new double[] {lastT.ringMid(lastT.rings / 2)[0] - s.origin[0], 0.0, lastT.ringMid(lastT.rings / 2)[1] - s.origin[2]};
			double[] me = s.me();
			if (t < s.length - 1.0) {
				q.ev.addAll(WeSounds.weSettleCue(s.geo, t, atp, me));
			}
		}
		float len = (float) s.length;
		if (at + 0.5f < len - 1.0f && !s.settled) {
			WeUtil.later(q, at + 0.5f, q2 -> watch(q2, s, at + 0.5f));
		}
	}

	/** Tunnel `k`'s tail goes through it from `tail_in` (at its start) to `tail_out` (out of the breach): the land over it caves in behind the tail, ring by ring. */
	static void sink(Plan q, WeWorld s, int k, double tailIn, double tailOut, float now) {
		WePath.WeArch ar = s.path.arches.get(k);
		double[] a = s.world(ar.runFrom), b = s.world(ar.from);
		double l = Math.hypot(b[0] - a[0], b[2] - a[2]);
		float t0 = (float) (tailIn + 0.3);
		float t1 = Math.max(Math.min(Math.max((float) (tailOut + 0.3), t0 + 3.0f), (float) s.length - 2.5f), t0 + 1.0f);
		int rings = (int) RustMath.maxMin(RustMath.round(l / 22.0), 6, 18);
		Trench tr = new Trench(new double[] {a[0], a[2]}, new double[] {b[0], b[2]}, s.seed ^ (0x51 * (k + 3)), t0, t1, rings);
		s.runs.get(k).trench = tr;
		s.runs.get(k).tailIn = tailIn;
		s.runs.get(k).tailOut = tailOut;
		int ring0 = s.rings;
		s.rings += rings;
		Site site = s.runs.get(k).site;
		double[] me = s.me();
		s.giveWords(q, Math.max(now, 0.05f));
		// (each ring heard as it gives way, ones closer than half a second apart left out; the player on it spared the fall)
		float last = -1.0f;
		for (int j = 0; j < tr.rings; j++) {
			float t = tr.t0 + (tr.t1 - tr.t0) * (float) j / (float) Math.max(tr.rings - 1, 1);
			double[] m = tr.ringMid(j);
			if (t - last >= 0.5f) {
				q.ev.addAll(WeSounds.weSinkCue(s.geo, t, new double[] {m[0] - s.origin[0], 0.0, m[1] - s.origin[2]}, ring0 + j, me));
				last = t;
			}
			if (s.terrain) {
				at(q, t - 0.1f, "effect give @a[x=" + RustMath.fmt(m[0], 1) + ",y=" + RustMath.fmt(s.origin[1], 1) + ",z=" + RustMath.fmt(m[1], 1) + ",distance=.."
						+ RustMath.fmt(WeLand.TR_W + 30.0, 0) + ",gamemode=!creative,gamemode=!spectator] minecraft:slow_falling 6 0 true");
			}
		}
		if (site == null || !s.terrain) {
			return;
		}
		int n = site.cells.length;
		int parts = Math.max((n + 1799) / 1800, 1);
		int per = (n + parts - 1) / parts;
		// (a part a stage, its floors then its rings, spread over the time before it caves in)
		float t = now + 0.05f;
		float dt = Math.max(0.05f, Math.min(0.15f, (tr.t0 - 0.2f - t) / parts));
		List<Consumer<Plan>> jobs = new ArrayList<>();
		for (int p = 0; p < parts; p++) {
			int i0 = p * per;
			jobs.add(q2 -> {
				// (never in a hole planned since its land was read: a dive come down on the player beside it is dug as the jaws shut)
				List<Hole> holes = new ArrayList<>();
				for (HoleRec h : s.holes) {
					holes.add(h.hole);
				}
				WeLand.trenchFloors(site, tr, i0, i0 + per, (x, z) -> {
					for (Hole h : holes) {
						if (h.holds(x, z, 3.0)) {
							return true;
						}
					}
					return false;
				});
				WeLand.trenchRings(q2, site, tr, i0, i0 + per);
			});
		}
		s.seq(t, dt, jobs, Integer.MAX_VALUE);
	}

	/**
	 * The land bucking over arch `k`'s run as the head passes under it (the first approach from W0 and every run after a dive), from its
	 * first tick right up to its breach's hole: blocks thrown up in clusters (near the player), the ground left disturbed, trees toppled
	 * away from the line. Nothing with the terrain off.
	 */
	static void buckRun(Plan q, WeWorld s, int k, float now) {
		WePath.WeArch ar = s.path.arches.get(k);
		double[] aw = s.world(ar.runFrom), bw = s.world(ar.from);
		double ex = bw[0] - aw[0], ez = bw[2] - aw[2];
		double l = Math.max(Math.hypot(ex, ez), 1.0);
		// (where the head is along the line a tick at a time, from the run's start to the breach)
		int n = (int) Math.max(Math.ceil((ar.tOut - ar.runT) / 0.05), 1.0);
		WeUtil.Meter.spend(3_000L * n);
		WeLand.Along[] along = new WeLand.Along[n + 1];
		for (int i = 0; i <= n; i++) {
			double t = ar.runT + 0.05 * i;
			double[] m = s.world(java.util.Arrays.copyOf(s.path.point(s.path.head(t)[0]), 3));
			along[i] = new WeLand.Along((float) t, ((m[0] - aw[0]) * ex + (m[2] - aw[2]) * ez) / l);
		}
		double[] a = {aw[0], aw[2]}, b = {bw[0], bw[2]};
		int seed = s.seed ^ (0xb5 * (k + 1));
		double[] me = s.me();
		if (k == 0) {
			s.furrow = new double[] {along.length == 0 ? 0.0 : along[0].t(), along.length == 0 ? 0.0 : along[along.length - 1].t(), WeLand.BUCK_W, 0.0};
		}
		if (!s.terrain) {
			return;
		}
		double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
		// (thrown and ground: a stage each part of the line, as early as the run allows)
		int parts = (int) Math.max(Math.ceil(len / 80.0), 1.0);
		int nt = along.length;
		for (int p = 0; p < parts; p++) {
			int pp = p;
			double u0 = len * p / parts, u1 = len * (p + 1) / parts;
			float firstT = now;
			for (WeLand.Along x : along) {
				if (x.u() >= u0) {
					firstT = x.t();
					break;
				}
			}
			Consumer<Plan> throwJob = q2 -> {
				WeLand.Buck bk = new WeLand.Buck(a, b, along, seed);
				int j0 = partitionPoint(along, u0 - 6.0), j1 = partitionPoint(along, u1 - 6.0);
				WeLand.buckThrow(q2, bk, me, j0, pp + 1 == parts ? nt : j1);
			};
			Consumer<Plan> groundJob = q2 -> {
				WeLand.Buck bk = new WeLand.Buck(a, b, along, seed);
				WeLand.buckGround(q2, bk, u0, u1);
			};
			s.seq(Math.max(firstT - 1.5f, now + 0.05f), 0.0f, List.of(throwJob, groundJob), Integer.MAX_VALUE);
		}
		// (the trees: the strip's land read along it, a part a stage)
		Site site = new Site();
		// (only the strip and a block or two beside it, and only where the player can see it fall: the read is most of the work)
		WeLand.readNew(q, now + 0.05f, site, now + 2.0f, () -> WeLand.corridor(a, b, WeLand.BUCK_W + 2.0,
				(x, z) -> Math.hypot(x - me[0], z - me[2]) > WeLand.BUCK_SEEN));
		List<Consumer<Plan>> jobs = new ArrayList<>();
		for (int p = 0; p < 3; p++) {
			int pp = p;
			jobs.add(q2 -> {
				WeLand.Buck bk = new WeLand.Buck(a, b, along, seed);
				int[] r = part(site, pp, 3);
				WeLand.buckTrees(q2, site, bk, r[0], r[1]);
			});
		}
		s.seq(now + 1.0f, 0.1f, jobs, 0);
	}

	/** Rust's `partition_point(|x| x.1 < u)`. */
	private static int partitionPoint(WeLand.Along[] along, double u) {
		int lo = 0, hi = along.length;
		while (lo < hi) {
			int m = (lo + hi) >>> 1;
			if (along[m].u() < u) {
				lo = m + 1;
			} else {
				hi = m;
			}
		}
		return lo;
	}

	/** Hole `h`'s dig (due from `due` to `due + DIG_T`): logged once its edits are all in, how late the last of them went in; or, ten seconds on, how many never did. */
	static void holeLog(Plan q, WeWorld s, int h, float due, float at) {
		float now = Math.max(WeUtil.clock(), at);
		if (h >= s.holes.size()) {
			return;
		}
		int made = s.holes.get(h).digMade.get(), dug = s.holes.get(h).digIn.get();
		float late = now - (due + DIG_T);
		if (made > 0 && dug >= made) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "worldeater land: hole {} dug ({} edits), due {} to {} s, all in by {} s ({} s late at most)", h, made, due, due + DIG_T, now, Math.max(late, 0.0f));
			return;
		}
		if (late > 10.0f || now > (float) s.length - 0.5f) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "worldeater land: hole {} (due {} s): {} of its {} dig edits in by {} s", h, due, dug, made, now);
			return;
		}
		WeUtil.later(q, now + 0.1f, q2 -> holeLog(q2, s, h, due, now + 0.1f));
	}
}
