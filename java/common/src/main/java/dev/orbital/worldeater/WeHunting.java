package dev.orbital.worldeater;

import static dev.orbital.worldeater.WePath.WE_EYE_T;
import static dev.orbital.worldeater.WeWorld.R_BITE;
import static dev.orbital.worldeater.WeWorld.R_BREACH;
import static dev.orbital.worldeater.WeWorld.RF_BITE;

import dev.orbital.Plan;
import dev.orbital.worldeater.WeCatch.Catch;
import dev.orbital.worldeater.WeCatch.CatchKind;
import dev.orbital.worldeater.WeHunt.Kind;
import dev.orbital.worldeater.WePath.WeEye;
import dev.orbital.worldeater.WeWorld.Pending;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The World Eater's decisions as it goes (worldeater.rs): the scout and the decision 1.6 s before each dive, the next arch planned and
 * appended, the heights of a guessed arch's holes asked again, and the catch of a player under its jaws or its rising head.
 */
final class WeHunting {
	private WeHunting() {}

	static final double PREFER_LOADED = 60.0, UNLOADED_NEAR = 340.0;
	static final double MOUTH_B = 55.0, FALL_T = 2.7, EYE_BEAT = 0.7, EYE_EASE = 1.5, VMAX = 78.0, PUSH_T = 2.4, EXIT_V = 50.0, FLY_T = 1.6, FLY_FWD = 25.0,
			FLY_SIDE = 65.0, FLY_LIFT = 8.0;
	private static final long SOFT = 16_000_000L;

	/** Where to aim (from the origin, level): the player now, led by half the time to `t_in` and at most 120 blocks. */
	static double[] aimOf(WeWorld s, double tIn) {
		double[] me = s.me();
		double[] v = s.meV();
		double lead = 0.5 * Math.max(tIn - (double) Math.max(WeUtil.clock(), 0.0f), 0.0);
		double lx = v[0] * lead, lz = v[1] * lead;
		double ll = Math.hypot(lx, lz);
		if (ll > 120.0) {
			lx *= 120.0 / ll;
			lz *= 120.0 / ll;
		}
		return new double[] {me[0] + lx - s.origin[0], me[2] + lz - s.origin[2]};
	}

	/** The picks for the arch after arch `k`, of `kind` (a swallowed player in its run: `caught`). */
	static List<WeHunt.Pick> nextPicks(WeWorld s, int k, Kind kind, boolean caught) {
		WePath pa = s.path;
		double r = RustMath.mh(k + 1, s.seed, 0x3a1);
		double runLen = WeHunt.runWant(RustMath.mh(k + 1, s.seed, 0x3a3))[0];
		if (caught) {
			runLen = WePath.WE_RUN_MIN;
		}
		double tIn = pa.arches.get(k).tIn + 8.0;
		Kind next = s.hunt ? WeHunt.kindOf(k + 2, s.hops) : null;
		return WeHunt.picks(pa, aimOf(s, tIn), kind, next, runLen, caught, r);
	}

	/** The picks for the arch after arch `k`, scouted 2.6 s before it comes down: the world asked whether their land is loaded. */
	static void scout(Plan q, WeWorld s, int k) {
		if (s.done) {
			return;
		}
		Kind kind = s.hunt ? WeHunt.kindOf(k + 1, s.hops) : null;
		boolean caught = kind == null;
		if (kind == null) {
			kind = Kind.SPIT;
		}
		List<WeHunt.Pick> all = nextPicks(s, k, kind, caught);
		int step = Math.max(Math.max(all.size() - 8, 0) / 6, 1);
		List<WeHunt.Pick> picks = new ArrayList<>();
		for (int i = 0; i < Math.min(8, all.size()); i++) {
			picks.add(all.get(i));
		}
		int taken = 0;
		for (int i = 8; i < all.size() && taken < 6; i += step) {
			picks.add(all.get(i));
			taken++;
		}
		List<int[]> cols = new ArrayList<>();
		for (WeHunt.Pick c : picks) {
			double[] wa = s.world(c.a), wd = s.world(c.d);
			for (double[] dd : new double[][] {{0.0, 0.0}, {40.0, 0.0}, {-40.0, 0.0}, {0.0, 40.0}, {0.0, -40.0}}) {
				cols.add(new int[] {WeUtil.i32(Math.floor(wa[0] + dd[0])), WeUtil.i32(Math.floor(wa[2] + dd[1]))});
			}
			cols.add(new int[] {WeUtil.i32(Math.floor(wd[0])), WeUtil.i32(Math.floor(wd[2]))});
		}
		float now = Math.max(WeUtil.clock(), 0.0f);
		int tag = s.survey(q, now, cols);
		WeWorld.Scout sc = new WeWorld.Scout();
		sc.k = k;
		sc.tag = tag;
		sc.picks = picks;
		s.scout = sc;
	}

	/**
	 * The jaws coming down at arch `k`'s dive, 1.6 s before: whether they close over the player; then the next arch planned and appended
	 * (a hunt's next, or a small one to spit a swallowed player out).
	 */
	static void decide(Plan q, WeWorld s, int k) {
		float now = Math.max(WeUtil.clock(), 0.0f);
		WePath.WeArch a = s.path.arches.get(k);
		double[] to = s.world(a.to);
		double[] me = s.me();
		boolean knock = s.live.knock;
		boolean over = Math.hypot(me[0] - to[0], me[2] - to[2]) <= R_BITE + 2.0 && me[1] > to[1] - 60.0 && me[1] < to[1] + 70.0;
		boolean caught = knock && s.terrain && s.hunt && over && !s.catching() && s.path.arches.size() == k + 1;
		if (s.hunt || caught) {
			WeHand.catchLog(String.format("the jaws at dive %d come down %.0f from the player (%.0f over its ground): %s", k, Math.hypot(me[0] - to[0], me[2] - to[2]), me[1] - to[1],
					caught ? "caught" : !knock ? "catching is off" : !s.terrain ? "terrain off: no catch" : !over ? "out of reach" : "already caught, or the next arch planned"));
		}
		Kind kind;
		if (s.done || s.path.arches.size() > k + 1) {
			kind = null;
		} else if (s.hunt) {
			Kind kk = WeHunt.kindOf(k + 1, s.hops);
			kind = kk != null ? kk : caught ? Kind.SPIT : null;
		} else {
			kind = caught ? Kind.SPIT : null;
		}
		double tIn = a.tIn;
		boolean planned = kind != null && planNext(q, s, k, kind, caught);
		if (!planned) {
			if (s.path.arches.size() == k + 1 && !s.done) {
				s.done = true;
				if (s.hunt) {
					q.ev.addAll(WeSounds.weLastTails(s.geo, s.path, s.me()));
				}
			}
		}
		if (caught) {
			WeUtil.soon(q, now + 0.05f, q2 -> makeCatch(q2, s, 2 * k + 1, tIn, Math.max(WeUtil.clock(), 0.0f)));
		}
	}

	/** Plan arch `k + 1` after arch `k`'s dive, of `kind` (its run short when it carries a swallowed player). */
	static boolean planNext(Plan q, WeWorld s, int k, Kind kind, boolean caught) {
		float now = Math.max(WeUtil.clock(), 0.0f);
		List<WeHunt.Pick> picks;
		{
			double[] from = s.path.endKnot();
			java.util.function.Predicate<WeHunt.Pick> shortRun = c -> !caught || Math.hypot(c.a[0] - from[0], c.a[2] - from[2]) <= WeHunt.RUN_CAUGHT + 1.0;
			if (s.scout != null && s.scout.k == k && s.scout.picks.stream().anyMatch(shortRun)) {
				picks = s.scout.picks.stream().filter(shortRun).toList();
			} else {
				picks = nextPicks(s, k, kind, caught);
			}
		}
		WePath best = null;
		boolean guessed = false;
		{
			WePath pa = s.path;
			double r = RustMath.mh(k + 1, s.seed, 0x3a2);
			double vRun = WeHunt.runWant(RustMath.mh(k + 1, s.seed, 0x3a3))[1];
			if (caught) {
				vRun = WeHunt.RUN_V_CAUGHT;
			}
			double cap = kind == Kind.SPIT ? (s.hunt ? WeHunt.LAST_T_IN_SPIT : s.length - 9.0) : WeHunt.LAST_T_IN;
			int gy = WeUtil.i32(Math.floor(s.origin[1]));
			double lastY = pa.endKnot()[1];
			double vOut = kind.speeds()[0];
			double[] me = s.me();
			WePath loadedP = null, unloadedP = null;
			double loadedScore = 0.0, unloadedScore = 0.0;
			int tried = 0;
			for (int ci = 0; ci < Math.min(14, picks.size()); ci++) {
				WeHunt.Pick c = picks.get(ci);
				if (loadedP != null && c.score + PREFER_LOADED >= loadedScore) {
					break;
				}
				if (tried >= 10 || ((loadedP != null || unloadedP != null) && (tried >= 6 || WeUtil.Meter.spent() > SOFT / 2))) {
					break;
				}
				double[] wa = s.world(c.a), wd = s.world(c.d);
				double[][] offs = {{0.0, 0.0}, {40.0, 0.0}, {-40.0, 0.0}, {0.0, 40.0}, {0.0, -40.0}};
				Double[] round = new Double[5];
				int known = 0;
				double knownSum = 0.0;
				for (int i = 0; i < 5; i++) {
					round[i] = height(s, wa, offs[i][0], offs[i][1], gy);
					if (round[i] != null) {
						known++;
						knownSum += round[i];
					}
				}
				boolean all = known == round.length;
				Double hd = height(s, wd, 0.0, 0.0, gy);
				double ya = round[0] != null ? round[0] : known == 0 ? (hd != null ? hd : lastY) : knownSum / known;
				double yd = hd != null ? hd : ya;
				boolean full = all && hd != null;
				boolean nearA = Math.hypot(wa[0] - me[0], wa[2] - me[2]) <= UNLOADED_NEAR, nearD = Math.hypot(wd[0] - me[0], wd[2] - me[2]) <= UNLOADED_NEAR;
				if (!full && (unloadedP != null || !nearA || !nearD)) {
					continue;
				}
				WeHunt.Pick p = new WeHunt.Pick(new double[] {c.a[0], ya, c.a[2]}, new double[] {c.d[0], yd, c.d[2]}, c.score);
				tried++;
				WeUtil.Meter.spend(250_000);
				WePath np = WeHunt.withPick(pa, p, kind, vOut, vRun, (double) now + 2.6, r);
				if (np == null) {
					continue;
				}
				if (np.arches.isEmpty() || np.arches.get(np.arches.size() - 1).tIn > cap || !WeHunt.clearOfItself(np)) {
					continue;
				}
				if (full) {
					loadedP = np;
					loadedScore = c.score;
				} else {
					unloadedP = np;
					unloadedScore = c.score;
				}
			}
			if (loadedP == null && unloadedP == null && kind == Kind.SPIT) {
				for (int ci = 0; ci < Math.min(14, picks.size()); ci++) {
					WeHunt.Pick c = picks.get(ci);
					WeHunt.Pick p = new WeHunt.Pick(new double[] {c.a[0], lastY, c.a[2]}, new double[] {c.d[0], lastY, c.d[2]}, c.score);
					WePath np = WeHunt.withPick(pa, p, kind, vOut, vRun, (double) now + 2.6, r);
					if (np != null && !np.arches.isEmpty() && np.arches.get(np.arches.size() - 1).tIn <= cap && WeHunt.clearOfItself(np)) {
						unloadedP = np;
						unloadedScore = c.score;
						break;
					}
				}
			}
			if (loadedP != null && unloadedP != null && unloadedScore + PREFER_LOADED < loadedScore) {
				guessed = true;
				best = unloadedP;
			} else if (loadedP != null) {
				best = loadedP;
			} else if (unloadedP != null) {
				guessed = true;
				best = unloadedP;
			}
		}
		if (best == null) {
			return false;
		}
		s.path = best;
		q.act(now, new Plan.Words(0, s.path.words()));
		double[] me = s.me();
		q.ev.addAll(WeSounds.weArchCuesAt(s.geo, s.path, k + 1, me, now));
		s.scout = null;
		WePlan.archEvents(q, s, k + 1, now);
		if (guessed) {
			WeUtil.soon(q, now + 0.5f, q2 -> refine(q2, s, k + 1, null, now + 0.5f));
		}
		return true;
	}

	private static Double height(WeWorld s, double[] w, double dx, double dz, int gy) {
		int x = WeUtil.i32(Math.floor(w[0] + dx)), z = WeUtil.i32(Math.floor(w[2] + dz));
		Integer g = s.groundAt(x, z);
		return g == null ? null : (double) (g + s.waterAt(x, z) - gy);
	}

	/** The land along a catch's spit arc answered (`tag`): the arc's top lifted to clear it; asked again until it is, up to the spit. */
	static void arcLand(Plan q, WeWorld s, int tag, List<int[]> cols, double tSpit, float at) {
		float now = Math.max(WeUtil.clock(), at);
		if (s.ready(tag)) {
			List<Integer> known = new ArrayList<>();
			for (int[] c : cols) {
				Integer g = s.groundAt(c[0], c[1]);
				if (g != null) {
					known.add(g + s.waterAt(c[0], c[1]));
				}
			}
			boolean all = known.size() == cols.size();
			if (!known.isEmpty()) {
				int hi = java.util.Collections.max(known);
				WeWorld.Live l = s.live;
				Catch c = l.pending != null ? l.pending.catchh : l.catchh;
				if (c != null) {
					c.lift(hi);
					WeHand.catchLog(String.format("the land along the spit's arc as high as %d: its top %.0f", hi, c.top == null ? 0.0 : c.top));
					if (c.eye != null && c.eye.flight != null) {
						double[] f = c.eye.flight;
						f[8] = Math.max(f[8], hi - c.eyeOrigin[1] + FLY_LIFT);
						WeEye e2 = c.eye.copy();
						if (c.start != null) {
							e2.stand = new double[] {c.start[0] - c.eyeOrigin[0], c.start[1] - c.eyeOrigin[1], c.start[2] - c.eyeOrigin[2]};
						}
						q.act(now, new Plan.Words(WE_EYE_T, e2.words()));
					}
				}
				if (!all && (double) now + 1.0 < tSpit) {
					int tag2 = s.survey(q, now, cols);
					WeUtil.later(q, now + 0.5f, q2 -> arcLand(q2, s, tag2, cols, tSpit, now + 0.5f));
				}
				return;
			}
		}
		if ((double) now + 0.5 < tSpit) {
			if (s.ready(tag)) {
				int tag2 = s.survey(q, now, cols);
				WeUtil.later(q, now + 0.5f, q2 -> arcLand(q2, s, tag2, cols, tSpit, now + 0.5f));
			} else {
				WeUtil.later(q, now + 0.2f, q2 -> arcLand(q2, s, tag, cols, tSpit, now + 0.2f));
			}
		}
	}

	/** Arch `k`'s holes' heights, guessed where the world hadn't loaded their land as it was planned: asked again until a second before it breaches. */
	static void refine(Plan q, WeWorld s, int k, Integer asked, float at) {
		float now = Math.max(WeUtil.clock(), at);
		if (k >= s.path.arches.size()) {
			return;
		}
		WePath.WeArch a = s.path.arches.get(k);
		List<int[]> cols = new ArrayList<>();
		for (double[] p : new double[][] {a.from, a.to}) {
			double[] w = s.world(p);
			cols.add(new int[] {WeUtil.i32(Math.floor(w[0])), WeUtil.i32(Math.floor(w[2]))});
		}
		double tOut = a.tOut;
		int gy = WeUtil.i32(Math.floor(s.origin[1]));
		if ((double) now > tOut - 1.0) {
			WeHand.catchLog("arch " + k + "'s land never loaded before it breached: its holes' heights guessed");
			return;
		}
		Integer tag = null;
		if (asked != null && s.ready(asked)) {
			Double ya = hOf(s, cols.get(0), gy), yd = hOf(s, cols.get(1), gy);
			if (s.catching()) {
				WeHand.catchLog("arch " + k + "'s holes' heights left as guessed: a catch is under way");
				return;
			}
			if (ya != null || yd != null) {
				WePath.WeArch ar = s.path.arches.get(k);
				WeHand.catchLog(String.format("arch %d's holes' heights, guessed %.0f and %.0f, now %s and %s", k, ar.from[1], ar.to[1], ya, yd));
				if (ya != null) {
					s.path.setHoleHeight(2 * k, ya);
				}
				if (yd != null) {
					s.path.setHoleHeight(2 * k + 1, yd);
				}
				q.act(now, new Plan.Words(0, s.path.words()));
				for (int i : new int[] {2 * k, 2 * k + 1}) {
					if (i < s.holes.size()) {
						s.holes.get(i).hole.g = s.holeOf(i).g;
					}
				}
			}
			if (ya != null && yd != null) {
				return;
			}
		} else if (asked != null) {
			tag = asked;
		}
		int tg = tag != null ? tag : s.survey(q, now, cols);
		WeUtil.later(q, now + 0.5f, q2 -> refine(q2, s, k, tg, now + 0.5f));
	}

	private static Double hOf(WeWorld s, int[] c, int gy) {
		Integer g = s.groundAt(c[0], c[1]);
		return g == null ? null : (double) (g + s.waterAt(c[0], c[1]) - gy);
	}

	/** The head coming up out of arch `k`'s breach, a second before: whether it comes up under the player. */
	static void breachCatch(Plan q, WeWorld s, int k) {
		float now = Math.max(WeUtil.clock(), 0.0f);
		WePath.WeArch a = s.path.arches.get(k);
		double[] from = s.world(a.from);
		double[] me = s.me();
		boolean over = Math.hypot(me[0] - from[0], me[2] - from[2]) <= R_BREACH + 2.0 && me[1] > s.floor - 2.0 && me[1] < from[1] + 80.0;
		if (!(over && s.terrain && s.live.knock && !s.catching())) {
			return;
		}
		makeCatch(q, s, 2 * k, a.tOut, now);
	}

	/**
	 * A catch at hole `h` (a breach's: the head up under them; a dive's: the jaws down on them) closing at `t_close`, decided at `now`:
	 * its track worked out, its tunnel dug for it, its sounds and words.
	 */
	static void makeCatch(Plan q, WeWorld s, int h, double tClose, float now) {
		WePath pa = s.path;
		double depth = s.terrain ? WeCatch.DEPTH : -1.0;
		WePath.WeArch next = h % 2 == 1 && h / 2 + 1 < pa.arches.size() ? pa.arches.get(h / 2 + 1) : null;
		List<double[]> reachAt = new ArrayList<>();
		double[] exit = null;
		WeEye eye = null;
		CatchKind kind;
		int spitH;
		List<double[]> track = new ArrayList<>();
		if (next != null) {
			int k = h / 2;
			var kn = pa.knots();
			double h0 = next.hold != null ? next.hold[0] : next.tIn - 1.0;
			double tP0 = h0 + 0.2;
			double tX = tP0 + PUSH_T;
			double tFree = tX + FLY_T;
			double tSpit = tX - 0.5;
			double sp = pa.arches.get(k).s1() - 3.0;
			double v = 0.0;
			double t = tClose;
			List<double[]> knots = new ArrayList<>();
			double deepestD = 0.0, deepestT = tClose;
			Double fallB = null;
			while (t <= tP0 + 1e-6 && track.size() < 1200) {
				WeUtil.Meter.spend(3_000);
				double head = WeHunt.headAt(kn, t)[0];
				double hv = WeHunt.headAt(kn, t + 0.05)[0] - head;
				double want, acc, vmax;
				if (t < tClose + FALL_T) {
					double u = RustMath.maxMin((t - tClose - EYE_BEAT) / EYE_EASE, 0.0, 1.0);
					want = WeCatch.CARRY_V * u * u * (3.0 - 2.0 * u);
					acc = 60.0;
					vmax = WeCatch.CARRY_V;
				} else {
					if (fallB == null) {
						fallB = head - sp;
					}
					double b0 = fallB;
					double t0 = tClose + FALL_T;
					double f = RustMath.maxMin((next.tOut - t) / Math.max(next.tOut - t0, 0.1), 0.0, 1.0);
					double goal = head - (MOUTH_B + Math.max(b0 - MOUTH_B, 0.0) * f);
					want = Math.max((goal - sp) / 0.6 + hv / 0.05, 0.0);
					acc = 45.0;
					vmax = VMAX;
				}
				v += RustMath.maxMin(Math.min(want, vmax) - v, -acc * 0.05, acc * 0.05);
				v = Math.max(v, 0.0);
				sp += v * 0.05;
				if (sp > head - WeCatch.IN_MOUTH) {
					sp = Math.max(head - WeCatch.IN_MOUTH, sp - v * 0.05);
				}
				if (head - sp > deepestD) {
					deepestD = head - sp;
					deepestT = t;
				}
				long i = Math.round((t - tClose) / 0.05);
				if (i % 5 == 0) {
					knots.add(new double[] {t, sp, v});
				}
				double[] p = pa.point(sp);
				track.add(s.world(new double[] {p[0], p[1], p[2]}));
				reachAt.add(new double[] {sp, t});
				t += 0.05;
			}
			double tP = t - 0.05;
			final double tPf = tP;
			knots.removeIf(kk -> !(kk[0] < tPf - 0.1));
			knots.add(new double[] {tP, sp, v});
			double sX = WeHunt.headAt(kn, tX)[0];
			knots.add(new double[] {tX, sX, EXIT_V});
			double[] pt = pa.point(sX);
			double[] p0 = {pt[0], pt[1], pt[2]}, tan = {pt[3], pt[4], pt[5]};
			double[] v0 = {tan[0] * EXIT_V, tan[1] * EXIT_V, tan[2] * EXIT_V};
			double ax, az;
			{
				double l = Math.hypot(tan[0], tan[2]);
				if (l > 0.2) {
					ax = tan[0] / l;
					az = tan[2] / l;
				} else {
					double dx = next.to[0] - next.from[0], dz = next.to[2] - next.from[2];
					double ll = Math.max(Math.hypot(dx, dz), 1e-6);
					ax = dx / ll;
					az = dz / ll;
				}
			}
			List<double[]> holes = new ArrayList<>();
			for (WePath.WeArch a : pa.arches) {
				holes.add(a.from);
				holes.add(a.to);
			}
			double clearP = clearOf(holes, p0, ax, az, 1.0), clearM = clearOf(holes, p0, ax, az, -1.0);
			double side = Double.compare(clearP, clearM) > 0 ? 1.0 : -1.0;
			double nx = -az * side, nz = ax * side;
			double ground = Math.max(next.from[1], next.to[1]);
			double[] lp = {p0[0] + ax * FLY_FWD + nx * FLY_SIDE, ground + FLY_LIFT, p0[2] + az * FLY_FWD + nz * FLY_SIDE};
			double[] vl = {ax * 8.0 + nx * 14.0, -22.0, az * 8.0 + nz * 14.0};
			double[] me = s.me();
			eye = new WeEye();
			eye.tClose = tClose;
			eye.tFree = tFree;
			eye.beat = EYE_BEAT;
			eye.blend = EYE_EASE;
			eye.stand = new double[] {me[0] - s.origin[0], me[1] - s.origin[1], me[2] - s.origin[2]};
			eye.flight = new double[] {tX, p0[0], p0[1], p0[2], v0[0], v0[1], v0[2], lp[0], lp[1], lp[2], vl[0], vl[1], vl[2]};
			eye.knots = new ArrayList<>(knots.subList(0, Math.min(knots.size(), WePath.WE_EYE_MAX)));
			double tt = tP + 0.05;
			while (tt <= tFree + 1e-6) {
				double[] p = eye.at(pa, tt);
				track.add(s.world(new double[] {p[0], p[1], p[2]}));
				tt += 0.05;
			}
			double[] thr = {vl[0] * 0.05, vl[1] * 0.05, vl[2] * 0.05};
			exit = new double[] {tFree, tSpit, thr[0], thr[1], thr[2]};
			double closed = -1.0;
			for (double[] r : reachAt) {
				if (r[1] > deepestT && WeHunt.headAt(kn, r[1])[0] - r[0] <= MOUTH_B + 1.0) {
					closed = r[1];
					break;
				}
			}
			WeHand.catchLog(String.format("the carry: shut %.2f, furthest behind the head %.0f at %.2f, closed up to %s behind at %.2f, pushed from %.2f, out of the mouth at %.2f at %s a second, let go %.2f at %.0f %.0f %.0f (from the origin)",
					tClose, deepestD, deepestT, Plan.num(MOUTH_B), closed, tP, tX, Plan.num(EXIT_V), tFree, lp[0], lp[1], lp[2]));
			kind = CatchKind.BITE;
			spitH = h + 1;
		} else {
			double[] w = s.world(s.holeAt(h));
			kind = h % 2 == 1 ? CatchKind.BITE : CatchKind.BREACH;
			spitH = h;
			track = WeCatch.breachTrack(w, depth);
		}
		double[] axis = s.world(s.holeAt(spitH));
		double[] dir = spitDir(pa, spitH);
		if (s.terrain && next != null) {
			double sA = pa.arches.get(h / 2).s1() - 3.0, sB = next.s0 + 40.0;
			double sp = sA;
			List<double[]> cuts = new ArrayList<>();
			while (sp < sB) {
				double[] p0 = s.world(trim(pa.point(sp))), p1 = s.world(trim(pa.point(Math.min(sp + 4.0, sB))));
				int x0 = WeUtil.i32(Math.floor(Math.min(p0[0], p1[0]))) - 1, x1 = WeUtil.i32(Math.floor(Math.max(p0[0], p1[0]))) + 1;
				int y0 = WeUtil.i32(Math.floor(Math.min(p0[1], p1[1]))) - 1, y1 = WeUtil.i32(Math.floor(Math.max(p0[1], p1[1]))) + 2;
				int z0 = WeUtil.i32(Math.floor(Math.min(p0[2], p1[2]))) - 1, z1 = WeUtil.i32(Math.floor(Math.max(p0[2], p1[2]))) + 1;
				y0 = Math.max(y0, s.floor + 1);
				double reach = tClose;
				for (double[] r : reachAt) {
					if (r[0] >= sp) {
						reach = r[1];
						break;
					}
				}
				cuts.add(new double[] {reach, x0, y0, z0, x1, y1, z1});
				sp += 4.0;
			}
			for (double[] c : cuts) {
				WePlan.at(q, at(c[0], 2.2, tClose, now), "fill " + (int) (c[1] - 1) + " " + (int) (c[2] - 1) + " " + (int) (c[3] - 1) + " " + (int) (c[4] + 1) + " " + (int) (c[5] + 1) + " "
						+ (int) (c[6] + 1) + " minecraft:tuff replace minecraft:water");
			}
			for (double[] c : cuts) {
				WePlan.at(q, at(c[0], 1.5, tClose, now), "fill " + (int) c[1] + " " + (int) c[2] + " " + (int) c[3] + " " + (int) c[4] + " " + (int) c[5] + " " + (int) c[6] + " minecraft:air");
			}
			for (double[] c : cuts) {
				WePlan.at(q, at(c[0], 0.4, tClose, now), "fill " + (int) c[1] + " " + (int) c[2] + " " + (int) c[3] + " " + (int) c[4] + " " + (int) c[5] + " " + (int) c[6] + " minecraft:air");
			}
			WeUtil.Meter.spend(3_000L * 3L * cuts.size());
		}
		Catch c = new Catch(kind, axis, tClose, track, dir);
		if (exit != null) {
			c.tSpit = exit[1];
			c.exit = new double[] {exit[0], exit[2], exit[3], exit[4]};
		}
		if (eye != null) {
			q.act(now, new Plan.Words(WE_EYE_T, eye.words()));
			c.eye = eye;
			c.eyePath = pa.copy();
			c.eyeOrigin = s.origin;
		}
		c.clear = s.holeOf(spitH).reachMax() + WeCatch.CLEAR_PAD;
		double tSpit = c.tSpit, tFree = c.tFree();
		double within = (h % 2 == 0 ? R_BREACH : R_BITE) + 14.0;
		List<int[]> arcCols = c.arcColumns();
		int tag = s.survey(q, now, arcCols);
		{
			double tsp = c.tSpit;
			WeUtil.later(q, now + 0.2f, q2 -> arcLand(q2, s, tag, c.arcColumns(), tsp, now + 0.2f));
		}
		Pending pend = new Pending();
		pend.catchh = c;
		pend.within = within;
		pend.at = s.world(s.holeAt(h));
		s.live.pending = pend;
		s.caught = new double[] {tClose, tSpit, tFree, kind == CatchKind.BITE ? 1.0 : 2.0, h, depth};
		s.fxCaught = new double[] {tClose, tSpit};
		WeUtil.later(q, (float) (tFree + 1.6), q2 -> {
			if (s.fxCaught[0] == tClose) {
				s.fxCaught = new double[2];
				s.giveWords(q2, (float) (tFree + 1.6));
			}
		});
		WeHand.catchLog(String.format("decided at %.2f: %s at hole %d, the jaws shut at %.2f, spat at %.2f out of hole %d, let go at %.2f", now, kind == CatchKind.BITE ? "Bite" : "Breach", h, tClose, tSpit, spitH, tFree));
		q.ev.addAll(WeSounds.weCaughtCues(tClose, tSpit));
		s.giveWords(q, Math.max(now, 0.05f));
		WeUtil.soon(q, (float) (tClose + 0.1), q2 -> {
			boolean off = s.live.calledOff;
			s.live.calledOff = false;
			float tt = (float) (tClose + 0.1);
			if (off) {
				s.caught = new double[] {-1.0, -1.0, -1.0, -1.0, -1.0, -1.0};
				s.fxCaught = new double[2];
				s.giveWords(q2, tt);
				q2.act(tt, new Plan.Words(WE_EYE_T, new int[] {0}));
			} else {
				Catch lc = s.live.catchh;
				if (lc != null && lc.eye != null && lc.start != null) {
					WeEye e = lc.eye.copy();
					double[] o = lc.eyeOrigin;
					e.stand = new double[] {lc.start[0] - o[0], lc.start[1] - o[1], lc.start[2] - o[2]};
					q2.act(tt, new Plan.Words(WE_EYE_T, e.words()));
				}
			}
		});
	}

	private static double[] trim(double[] p) {
		return new double[] {p[0], p[1], p[2]};
	}

	private static float at(double r, double lead, double tClose, float now) {
		return (float) Math.max(Math.max(r - lead, tClose + 0.05), (double) now);
	}

	private static double clearOf(List<double[]> holes, double[] p0, double ax, double az, double sg) {
		double lx = p0[0] + ax * FLY_FWD - az * sg * FLY_SIDE, lz = p0[2] + az * FLY_FWD + ax * sg * FLY_SIDE;
		double m = Double.MAX_VALUE;
		for (double[] h : holes) {
			m = Math.min(m, Math.hypot(h[0] - lx, h[2] - lz));
		}
		return m;
	}

	/** The way to spit them out of hole `h`: of twelve, the one whose landing (some 80 out) is furthest from every other hole, arch line and tunnel. */
	static double[] spitDir(WePath pa, int h) {
		double[] at = h % 2 == 0 ? pa.arches.get(h / 2).from : pa.arches.get(h / 2).to;
		List<double[]> holes = new ArrayList<>();
		for (WePath.WeArch a : pa.arches) {
			holes.add(a.from);
			holes.add(a.to);
		}
		double[] best = {1.0, 0.0};
		double bestScore = -Double.MAX_VALUE;
		for (int i = 0; i < 12; i++) {
			double a = 2.0 * Math.PI * i / 12.0;
			double[] d = {Math.cos(a), Math.sin(a)};
			double[] land = {at[0] + d[0] * 82.0, at[2] + d[1] * 82.0};
			double score = 200.0;
			for (int k = 0; k < holes.size(); k++) {
				if (k != h) {
					double[] kk = holes.get(k);
					score = Math.min(score, Math.hypot(kk[0] - land[0], kk[2] - land[1]) - RF_BITE - 12.0);
				}
			}
			for (WePath.WeArch ar : pa.arches) {
				score = Math.min(score, Math.min(seg(land, ar.from, ar.to) - 45.0, seg(land, ar.runFrom, ar.from) - WeLand.TR_W - 10.0));
			}
			if (score > bestScore) {
				best = d;
				bestScore = score;
			}
		}
		return best;
	}

	private static double seg(double[] p, double[] a, double[] b) {
		double dx = b[0] - a[0], dz = b[2] - a[2];
		double l2 = Math.max(dx * dx + dz * dz, 1e-9);
		double u = RustMath.maxMin(((p[0] - a[0]) * dx + (p[1] - a[2]) * dz) / l2, 0.0, 1.0);
		return Math.hypot(p[0] - a[0] - u * dx, p[1] - a[2] - u * dz);
	}
}
