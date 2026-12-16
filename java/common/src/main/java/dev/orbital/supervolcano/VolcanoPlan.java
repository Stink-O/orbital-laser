package dev.orbital.supervolcano;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The Supervolcano's plan (volcano.rs's `volcano_plan`): a small satellite fires a beam that melts a hole through the crust, the
 * land splits in a ring and a mount rises, then it erupts: a column to 1,800 blocks, lava bombs, lightning, a darkened sky; at
 * the collapse a wall of ash rolls out over the land. The pass (volcano.fsh) draws it from the table this plan sends; what this
 * plan does itself is the sounds (`VcSound`), the ground's shaking, the knockback, the mount (`VcMount`), the plates that come
 * down as real land (`VcLodge`), the land it leaves (`VcLand`) and the lava bombs' craters.
 *
 * Deviations: the Rust's `Act::Hand` (a hand light, off there: `HAND_TINT = false`) is left out; `Act::Data` is a `Plan.Words` of
 * one word; `Act::Cleanup` (a stopped strike finishing a half-built plate) has no Java counterpart.
 */
public final class VolcanoPlan {
	private VolcanoPlan() {}


	public static final float VC_HIT = 4.5f;
	public static final float VC_CRACK = 6.0f;
	public static final float VC_SWELL = 7.0f;
	public static final float VC_HUSH = 17.0f;
	public static final float VC_ERUPT = 18.0f;
	public static final float VC_BOMBS = 19.0f;
	public static final float VC_BOMBS_END = 36.0f;
	public static final float VC_LIGHT = 26.0f;
	public static final float VC_DARK = 36.0f;
	public static final float VC_COLLAPSE = 50.0f;
	public static final float VC_LIFT = 66.0f;
	public static final float VC_RED = 80.0f;
	public static final float VC_LEN = 88.0f;
	public static final double VC_RING = 280.0;
	public static final int VC_BOMB = 16;
	public static final int VC_BW = 8;
	public static final int VC_BOMBS_N = 64;
	public static final double VC_G = 28.0;
	public static final int VC_HF = 1024;
	public static final int VC_HN = 128;

	/** How far the wall of ash has come from the middle `c` seconds after the collapse (volcano.wgsl's `vc_front`). */
	public static double vcFront(double c) {
		return VC_RING + 25.0 * c + 490.0 * (1.0 - StrictMath.exp(-c / 14.0));
	}

	/** TEST HOOK (src/gametest): false leaves the vent where it was aimed (the test land is 1,240 across, too small for a vent moved 1,000 off the player). */
	public static volatile boolean ventShift = true;

	/** The vent is at least this far in front of the player, along the way they aimed. */
	public static final double VC_NEAR = 1000.0;

	/**
	 * How far to move a designated `point` (x and z) so the vent lies at least VC_NEAR in front of the player, along the way
	 * they aimed (volcano.rs's `vc_vent`): {dx, dz}, zeros if it does already.
	 */
	public static double[] vent(double[] point, double[] me) {
		double dx = point[0] - me[0], dz = point[2] - me[2];
		double d = StrictMath.hypot(dx, dz);
		if (d >= VC_NEAR) {
			return new double[] {0.0, 0.0};
		}
		if (d < 1.0) {
			return new double[] {0.0, VC_NEAR};
		}
		return new double[] {dx / d * (VC_NEAR - d), dz / d * (VC_NEAR - d)};
	}

	/** The share of the bombs thrown to come down within 150 blocks of the player, as long as they are within VC_BOMBS_REACH of the vent. */
	private static final double VC_BOMBS_NEAR = 0.46;
	/** (those thrown before this: the player is not left under a veil of old trails as the sky goes dark) */
	private static final double VC_BOMBS_NEAR_END = 31.0;
	private static final double VC_BOMBS_REACH = 2400.0;
	/** The wall's knockback as it reaches the player: blocks a tick out and up, none past VC_KNOCK_REACH. */
	private static final float VC_KNOCK_OUT = 0.7f;
	private static final float VC_KNOCK_UP = 0.4f;
	private static final float VC_KNOCK_REACH = 1500.0f;

	/** The columns the land's height is read from (row by row, z then x): x0, z0, x1, z1, ... */
	static int[] hfColumns(int bx, int bz, double reach) {
		int n = VC_HN;
		double step = 2.0 * reach / (n - 1);
		int[] xz = new int[2 * n * n];
		int j = 0;
		for (int k = 0; k < n; k++) {
			for (int i = 0; i < n; i++) {
				xz[j++] = bx + (int) RustMath.round(-reach + step * i);
				xz[j++] = bz + (int) RustMath.round(-reach + step * k);
			}
		}
		return xz;
	}

	/** How far the land's height reaches round the vent, for a player `dme` off. */
	static double hfReach(double dme) {
		return Math.min(Math.max(dme * 1.3 + 600.0, 1500.0), 2200.0);
	}

	/** The land's words (from VC_HF): its size, its reach, then from VC_HF + 8 a word a cell. */
	static int[] hfPack(Double[] heights, double reach) {
		double sum = 0.0, cnt = 0.0;
		for (Double h : heights) {
			if (h != null) {
				sum += h;
				cnt += 1.0;
			}
		}
		double guess = cnt > 0.0 ? sum / cnt : 0.0;
		int[] w = new int[8 + heights.length];
		w[0] = Float.floatToRawIntBits((float) VC_HN);
		w[1] = Float.floatToRawIntBits((float) reach);
		for (int i = 0; i < heights.length; i++) {
			double v = RustMath.round(((heights[i] == null ? guess : heights[i]) + 512.0) * 8.0);
			w[8 + i] = RustMath.u32(Math.min(Math.max(v, 0.0), 65535.0));
		}
		return w;
	}

	/** One lava bomb: when it is thrown, from where, how fast, and when it meets the land. */
	record Bomb(double t0, double[] p0, double[] v, double tl) {}

	/** The lava bombs (in order of when they are thrown): `land` is the land's height at (x, z) from the vent. */
	static List<Bomb> bombs(float seed, double[] me, java.util.function.DoubleBinaryOperator land) {
		int s = RustMath.u32(seed);
		double reach = StrictMath.hypot(me[0], me[2]);
		List<Bomb> out = new ArrayList<>(VC_BOMBS_N);
		for (int i = 0; i < VC_BOMBS_N; i++) {
			int k = i;
			double u = (i + 0.8 * RustMath.mh(k, s, 0xb1)) / VC_BOMBS_N;
			double t0 = (double) VC_BOMBS + (double) (VC_BOMBS_END - VC_BOMBS) * StrictMath.pow(u, 0.8);
			double th = 2.0 * Math.PI * RustMath.mh(k, s, 0xb2);
			double r0 = VC_RING + 50.0 * (RustMath.mh(k, s, 0xb3) - 0.5);
			double[] p0 = {r0 * StrictMath.cos(th), 40.0 + 80.0 * RustMath.mh(k, s, 0xb4), r0 * StrictMath.sin(th)};
			// (up hard, out at most a little: arcs a few hundred blocks out, the big throws a kilometre)
			double vo = 16.0 + 62.0 * StrictMath.pow(RustMath.mh(k, s, 0xb5), 1.6);
			double vy = 120.0 + 140.0 * RustMath.mh(k, s, 0xb6);
			double sway = th + 0.5 * (RustMath.mh(k, s, 0xb7) - 0.5);
			double[] v = {vo * StrictMath.cos(sway), vy, vo * StrictMath.sin(sway)};
			// (VC_BOMBS_NEAR of them thrown at the player, wherever they stand within reach of it, coming down round them)
			if (RustMath.mh(k, s, 0xb8) < VC_BOMBS_NEAR && t0 < VC_BOMBS_NEAR_END && reach > 1.0 && reach < VC_BOMBS_REACH) {
				double a = 2.0 * Math.PI * RustMath.mh(k, s, 0xb9);
				double r = 35.0 + 115.0 * StrictMath.sqrt(RustMath.mh(k, s, 0xba));
				double x = me[0] + r * StrictMath.cos(a), z = me[2] + r * StrictMath.sin(a);
				double tau = (vy + StrictMath.sqrt(Math.max(vy * vy + 2.0 * VC_G * (p0[1] - land.applyAsDouble(x, z)), 0.0))) / VC_G;
				v = new double[] {(x - p0[0]) / tau, vy, (z - p0[2]) / tau};
			}
			// (down its fall, a step at a time, to where it meets the land)
			double tau = vy / VC_G;
			for (int n = 0; n < 200; n++) {
				double[] p = at(p0, v, tau);
				if (p[1] <= land.applyAsDouble(p[0], p[2])) {
					break;
				}
				tau += 0.1;
			}
			// (the last of the way worked out)
			double[] p = at(p0, v, tau);
			double vf = Math.max(VC_G * tau - vy, 1.0);
			tau -= (land.applyAsDouble(p[0], p[2]) - p[1]) / vf;
			out.add(new Bomb(t0, p0, v, t0 + tau));
		}
		return out;
	}

	private static double[] at(double[] p0, double[] v, double tau) {
		return new double[] {p0[0] + v[0] * tau, p0[1] + v[1] * tau - 0.5 * VC_G * tau * tau, p0[2] + v[2] * tau};
	}

	/** The bombs' words (from VC_BOMB). */
	static int[] bombWords(List<Bomb> bombs) {
		int[] w = new int[bombs.size() * VC_BW];
		int j = 0;
		for (Bomb b : bombs) {
			double[] f = {b.t0, b.p0[0], b.p0[1], b.p0[2], b.v[0], b.v[1], b.v[2], b.tl};
			for (double x : f) {
				w[j++] = Float.floatToRawIntBits((float) x);
			}
		}
		return w;
	}

	/** What the pass reads: the bombs over flat land until the land's height is in; words 2 and 3 the way to the player, level. */
	static int[] table(float seed, double[] me) {
		int[] w = new int[VC_HF];
		w[0] = Float.floatToRawIntBits(1f);
		w[1] = Float.floatToRawIntBits((float) VC_BOMBS_N);
		double d = Math.max(StrictMath.hypot(me[0], me[2]), 1.0e-3);
		w[2] = Float.floatToRawIntBits((float) (me[0] / d));
		w[3] = Float.floatToRawIntBits((float) (me[2] / d));
		int[] b = bombWords(bombs(seed, me, (x, z) -> 0.0));
		System.arraycopy(b, 0, w, VC_BOMB, b.length);
		return w;
	}

	/** When the wall of ash reaches `dist` blocks from the vent. */
	private static float wallAt(double dist) {
		return VcLand.due(Math.max(dist, 280.0));
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float shaderSeed, double[] me, Supplier<double[]> live) {
		return plan(laser, bx, by, bz, terrain, shaderSeed, me, live, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me,
			Supplier<double[]> live, IntSupplier newTag, IntFunction<int[]> groundOf) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		double[] rel = {me[0] - cx, me[1] - gy, me[2] - cz};
		double dist = StrictMath.hypot(rel[0], rel[2]);
		float late = (float) SoundMath.soundFrom(new double[] {cx, gy, cz}, me)[0];
		VcHf hf = new VcHf();
		int s32 = RustMath.u32(shaderSeed);

		// the pass's table, on the tick after it fires
		p.later(0.05f, q -> q.act(0.05f, new Plan.Table(table(shaderSeed, rel))));
		// (and the land's shape round it, asked as it starts and again once the chunks forceloaded have come in; the bombs'
		// landings worked out on it before the first is thrown)
		{
			double reach = hfReach(dist);
			int[] xz = hfColumns(bx, bz, reach);
			float[] times = {0.1f, 9.0f};
			for (int n = 0; n < 2; n++) {
				boolean again = n == 1;
				float t = times[n];
				if (again && !terrain) {
					continue;
				}
				int tag = newTag.getAsInt();
				p.later(t, q -> q.act(t, new Plan.Survey(tag, xz)));
				p.later(t + 0.3f, q -> hfStep(q, tag, xz, reach, by + 1, t + 0.3f, shaderSeed, hf, rel, groundOf));
			}
		}

		// ---- the mount: VcMount, drawn whatever the terrain setting ----
		// (the plates that come down as real land: VcLodge; where, known now, so their chunks can be held from now)
		List<VcSlab.Site> sites = VcLodge.vlSites(s32, rel);
		List<int[]> patches = new ArrayList<>();
		if (terrain) {
			for (VcSlab.Site st : sites) {
				patches.addAll(VcLodge.vlPatch(new double[] {cx, gy, cz}, st));
			}
		}
		VcLodge lodge = new VcLodge(sites, s32, terrain, rel, new double[] {cx, gy, cz}, live);
		VcMount.vmPlan(p, s32, hf, StrictMath.atan2(rel[2], rel[0]), lodge);
		if (terrain) {
			VcLodge.vlPlan(p, lodge);
		}
		for (int[] r : patches) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}

		// ---- the sounds: VcSound ----
		{
			List<double[]> bs = new ArrayList<>();
			for (Bomb b : bombs(shaderSeed, rel, (x, z) -> 0.0)) {
				double c = b.tl - b.t0;
				bs.add(new double[] {(float) b.tl, b.p0[0] + b.v[0] * c, b.p0[2] + b.v[2] * c});
			}
			VcSound.sounds(p, s32, new double[] {cx, gy, cz}, me, bs, hf, live);
		}

		// ---- the ground shaking: a tremor building from the hit, faster and harder, the eruption's jolt late by the distance,
		// the column's roar in the ground, the collapse, the wall arriving ----
		float fo = (float) Math.min(Math.max(1.6 / (1.0 + dist / 500.0), 0.25), 1.0);
		float ts = VC_HIT + 0.5f;
		// (nothing at the hush: one held breath before it goes)
		while (ts < VC_HUSH) {
			float u = (ts - VC_HIT) / (VC_HUSH - VC_HIT);
			p.shake(ts, (0.05f + 0.4f * u * u) * fo, Math.min(0.5f + 0.5f * u, VC_HUSH - ts));
			ts += 0.9f - 0.6f * u;
		}
		// (the burst through the ground first, long before the air's: a hard jolt and a bigger heave after it, as the seism's)
		float seism = VC_ERUPT + (float) (dist / 1715.0);
		p.shake(seism, 0.5f * fo, 0.45f);
		p.shake(seism + 0.4f, 0.65f * fo, 1.4f);
		float arrive = VC_ERUPT + late;
		p.shake(arrive, fo, 2.5f);
		ts = arrive + 1.5f;
		while (ts < VC_COLLAPSE) {
			float sh = (float) p.rng.uniform(0.1, 0.22) * fo;
			p.shake(ts, sh, 1.2f);
			ts += (float) p.rng.uniform(0.8, 1.6);
		}
		p.shake(VC_COLLAPSE + late, 0.8f * fo, 3.5f);
		// (where the wall's lobes bring it to the player, high land holding it back: the picture's and the sound's hit; softer
		// the later it comes. Worked out as the collapse comes, where the player is then, on the land as read, as the sound's)
		p.later(VC_COLLAPSE - 0.5f, q -> {
			double[] m = VcSound.live(me, live);
			double rx = m[0] - cx, rz = m[2] - cz;
			double d = StrictMath.hypot(rx, rz);
			double land = hf.at(rx, rz);
			Float fa = VcSound.frontAt(d, StrictMath.atan2(rz, rx), land);
			float wall = fa != null ? fa : wallAt(d);
			if (d < 1700.0 && m[1] - gy < 300.0) {
				// (the ground going as it comes, building over its last 8 s; then the blow; then inside it the ground and the
				// air never still, hard and ragged at first with heavier gusts in it, easing as it thins over 14 s)
				float t1 = Math.max(wall - 8.0f, VC_COLLAPSE + late + 3.5f);
				while (t1 < wall - 0.3f) {
					float u = 1.0f - (wall - t1) / 8.0f;
					float j = (float) q.rng.uniform(0.8, 1.15);
					q.shake(t1, (0.08f + 0.42f * u * u) * j, 0.9f);
					t1 += 0.55f - 0.25f * u;
				}
				q.shake(wall, Math.min(Math.max(1.0f - (wall - 68.0f) / 14.0f, 0.6f), 1.0f), 2.5f);
				float t2 = wall + 0.8f;
				while (t2 < Math.min(wall + 14.0f, 87.0f)) {
					float u = (t2 - wall) / 14.0f;
					float gust = q.rng.uniform(0.0, 1.0) < 0.18 ? 1.45f : 1.0f;
					float j = (float) q.rng.uniform(0.75, 1.1);
					q.shake(t2, Math.min((0.62f - 0.38f * u) * gust * j, 0.88f), 0.9f);
					t2 += (float) q.rng.uniform(0.3, 0.55);
				}
				q.act(wall, new Plan.Shove(cx, gy, cz, VC_KNOCK_OUT, VC_KNOCK_UP, VC_KNOCK_REACH));
			}
		});

		if (terrain) {
			VcLand.plan(p, laser, s32, hf, lodge);
			// (the bombs' craters, each as it lands, wherever the world has land loaded there)
			p.later(VC_BOMBS - 0.5f, q -> {
				List<Bomb> bs = bombs(shaderSeed, rel, hf::at);
				for (int i = 0; i < bs.size(); i++) {
					Bomb b = bs.get(i);
					int x = (int) Math.floor(cx + b.p0[0] + b.v[0] * (b.tl - b.t0));
					int z = (int) Math.floor(cz + b.p0[2] + b.v[2] * (b.tl - b.t0));
					int r = 2 + (RustMath.mh(i, s32, 0xb8) > 0.5 ? 1 : 0) + (RustMath.mh(i, s32, 0xb9) > 0.8 ? 1 : 0);
					q.act((float) b.tl, new Plan.Edit(VcLand.bombCrater(x, z, r, s32)));
				}
			});
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/**
	 * The land's height, once the world has answered (asking again a little later until it has, while there is time): sent to
	 * the pass with the bombs' landings worked out on it, kept for the land's work.
	 */
	private static void hfStep(Plan q, int tag, int[] xz, double reach, int gy, float atT, float seed, VcHf hf, double[] rel,
			IntFunction<int[]> groundOf) {
		VcUtil.Meter.reset();
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (atT < VC_ERUPT) {
				q.later(atT + 0.2f, qq -> hfStep(qq, tag, xz, reach, gy, atT + 0.2f, seed, hf, rel, groundOf));
			}
			return;
		}
		VcUtil.Meter.spend(800L * g.length);
		// (the ground plus the water over it is the height without leaves, which is what the survey gives)
		Double[] heights = new Double[g.length];
		for (int i = 0; i < g.length; i++) {
			heights[i] = g[i] == Integer.MIN_VALUE ? null : Double.valueOf((double) (g[i] - gy));
		}
		hf.set(heights, reach);
		q.act(atT, new Plan.Words(VC_HF, hfPack(heights, reach)));
		q.act(atT, new Plan.Words(VC_BOMB, bombWords(bombs(seed, rel, hf::at))));
	}
}
