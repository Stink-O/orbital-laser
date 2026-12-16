package dev.orbital.carpetbomb;

import dev.orbital.payload.PlLand;
import static dev.orbital.util.SoundMath.soundFrom;
import static dev.orbital.carpetbomb.CpGeo.CP_DB;
import static dev.orbital.carpetbomb.CpGeo.CP_N;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.nuke.NukePlan;
import dev.orbital.payload.PayloadPlan;
import dev.orbital.payload.PlTable;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import dev.orbital.util.RustMath;

/**
 * The Carpet Bomb's plan: the Java side of carpet.rs's `carpet_plan`. No beam: a bomber high over the land, unseen but for
 * its contrail, lets go a stick of thirteen bombs that walk a line of blasts across the land towards the player, the last
 * the biggest, close in front of them. The pass draws all of it from the table this plan sends; what this plan does itself is
 * the sounds, the camera's jolts, the knockback, the kills and particles, and the land: a row of bomb craters, the land between
 * them flattened, the trees felled lying pointing away, the grass charred, rubble strewn.
 *
 * The sounds are plain `playsound ... @s ~ ~ ~` commands (the Rust's `Act::Sound` with no point): in the player's ears, late by
 * how far each blast is, so they are not placed or thinned by distance here either.
 */
public final class CpPlan {
	private CpPlan() {}

	/** The land read in this many parts (each a query and a stage). */
	static final int CP_READS = 16;
	/** A bomb's land worked out over the stages from this long before it strikes, in a window of its own. */
	private static final float CP_LEAD = 2.0f;
	/** The stages a bomb's blast takes (rows of its square), then its tidy, its felled trees, its rubble and thrown blocks. */
	private static final int CP_PARTS = 6;
	private static final int HN = PlTable.PL_HN;
	/** The ground carries a blow five times as fast as the air. */
	private static final double GROUND_V = 5.0 * 343.0;

	/** How much of a blast is its far take at `d` blocks: none within 220, all past 480. */
	private static double blastFar(double d) {
		double u = Math.max(0.0, Math.min(1.0, (d - 220.0) / 260.0));
		return u * u * (3.0 - 2.0 * u);
	}

	/** A sound of another laser's, following the player, `volume` 0 to 1 (carpet.rs's `cue`). */
	private static void cue(Plan p, float t, String event, double volume, double pitch) {
		if (volume > 0.001) {
			float v = (float) Math.max(0.0, Math.min(1.0, volume));
			p.at(Math.max(t, 0.0f), "playsound orbitallaser:" + event + " master @s ~ ~ ~ " + Plan.num(v) + " " + Plan.f2((float) pitch));
		}
	}

	/**
	 * The bombs' sounds (tools/sounds_carpetbomb.py): the aircraft droning over the first seconds; no falling sound; each bomb heard
	 * through the air (d/343) as a soft-fronted, low, rolling blast whose rumble rolls on for seconds, duller and later from the far
	 * end of the line, louder and nearer as it walks in; more far off from other sticks between them. Only the last, biggest one gets
	 * the Payload's whole alternative blast, its rush and its tail, and the Nuke's alternative blast under it, and the ground's
	 * thump ahead of it.
	 */
	private static void sounds(Plan p, CpGeo geo, double[] at, double[] me) {
		// (its drone following it over: five overlapping, swelling as it passes nearest, a little lower as it goes away)
		float[] dt = {0.1f, 3.3f, 6.2f, 9.1f, 12.0f};
		double[] dv = {0.45, 0.7, 1.0, 0.7, 0.4};
		double[] dp = {1.04, 1.03, 1.0, 0.95, 0.92};
		for (int i = 0; i < 5; i++) {
			cue(p, dt[i], "carpetbomb.drone", dv[i], dp[i]);
		}
		int last = CP_N - 1;
		double dLast = Math.max(soundFrom(new double[] {at[0] + geo.bombs[last].x, at[1], at[2] + geo.bombs[last].z}, me)[1], 1.0);
		for (int b = 0; b < CP_N; b++) {
			CpGeo.Bomb bomb = geo.bombs[b];
			double[] w = {at[0] + bomb.x, at[1], at[2] + bomb.z};
			double[] ld = soundFrom(w, me);
			float late = (float) ld[0];
			double d = ld[1];
			float arrive = bomb.t + late;
			if (b == last) {
				// (the ground's thump ahead of the air's blast; let down where the blast lands on top of it)
				float tg = bomb.t + (float) (d / GROUND_V);
				double gap = (double) (arrive - tg);
				double gv = (0.45 + 0.55 / (1.0 + d / 200.0)) * StrictMath.pow(Math.max(0.3, Math.min(1.0, (gap - 0.05) / 0.9)), 1.2);
				cue(p, tg - 0.02f, "payload.ground_alt", Math.max(gv, 0.7), 0.9);
				double far = (double) PayloadPlan.far(d);
				cue(p, arrive - 0.02f, "payload.blast_alt", 1.0 - far, 0.92);
				cue(p, arrive - 0.02f, "payload.blast_alt_far", far, 0.92);
				// (the Nuke's under it, and the same again lower, for a deeper, longer low end)
				cue(p, arrive - 0.02f, "nuke.blast_alt", 0.8, 1.0);
				cue(p, arrive - 0.02f, "nuke.blast_alt", 0.5, 0.8);
				cue(p, arrive - 0.15f, "payload.rush", 1.0, 1.0);
				cue(p, arrive + 2.4f, "payload.tail", 1.0, 1.0);
			} else {
				// (its blast: its soft front 0.03 s into its file)
				final int bb = b;
				double v = 0.35 + 0.6 * StrictMath.pow(Math.min(dLast / d, 1.0), 1.3);
				double fs = blastFar(d);
				double pitch = 0.94 + 0.1 * RustMath.mh(bb, geo.seed, 0xe10 + 3);
				cue(p, arrive - 0.03f, "carpetbomb.blast" + (1 + b % 4), v * (1.0 - fs), pitch);
				cue(p, arrive - 0.03f, "carpetbomb.blast_far" + (1 + b % 3), v * fs, pitch);
			}
		}
		// (more of the run further off, other sticks coming down out on the land: far blasts between the line's)
		float span = geo.bombs[last - 1].t - geo.bombs[0].t;
		int extra = 9;
		for (int k = 0; k < extra; k++) {
			final int kk = k;
			java.util.function.IntToDoubleFunction h = j -> RustMath.mh(kk, geo.seed, 0xe80 + j);
			float t = geo.bombs[0].t + 0.25f + (span + 0.6f) * (k + 0.3f + 0.4f * (float) h.applyAsDouble(0)) / (float) extra
					+ (float) (650.0 + 250.0 * h.applyAsDouble(1)) / 343.0f - 0.6f;
			cue(p, t, "carpetbomb.blast_far" + (1 + k % 3), 0.22 + 0.15 * h.applyAsDouble(2), 0.9 + 0.08 * h.applyAsDouble(3));
		}
	}

	/** The chunks the land work reaches round the line, as forceload boxes a row of chunks each (x0, z0, x1, z1). */
	static List<int[]> loadBoxes(CpBlast[] blasts) {
		TreeMap<Integer, TreeSet<Integer>> set = new TreeMap<>();
		for (CpBlast b : blasts) {
			double r = b.reach() + 4.0;
			int c0 = (int) Math.floor((b.cx - r) / 16.0), c1 = (int) Math.floor((b.cx + r) / 16.0);
			int k0 = (int) Math.floor((b.cz - r) / 16.0), k1 = (int) Math.floor((b.cz + r) / 16.0);
			for (int k = k0; k <= k1; k++) {
				for (int c = c0; c <= c1; c++) {
					double nx = Math.max(c * 16, Math.min(b.cx, c * 16 + 16));
					double nz = Math.max(k * 16, Math.min(b.cz, k * 16 + 16));
					if (StrictMath.hypot(nx - b.cx, nz - b.cz) <= r) {
						set.computeIfAbsent(k, kk -> new TreeSet<>()).add(c);
					}
				}
			}
		}
		List<int[]> out = new ArrayList<>();
		for (var e : set.entrySet()) {
			int k = e.getKey();
			for (int c : e.getValue()) {
				int[] l = out.isEmpty() ? null : out.get(out.size() - 1);
				if (l != null && l[1] == k * 16 && l[2] == c * 16 - 1 && (l[2] - l[0] + 1) / 16 < 32) {
					l[2] = c * 16 + 15;
				} else {
					out.add(new int[] {c * 16, k * 16, c * 16 + 15, k * 16 + 15});
				}
			}
		}
		return out;
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, seed, me, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me,
			IntSupplier newTag, IntFunction<int[]> groundOf) {
		long rseed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(rseed), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		double[] rel = {me[0] - cx, me[1] - gy, me[2] - cz};
		CpGeo geo = new CpGeo(shaderSeed, rel);
		int last = CP_N - 1;

		// the pass's table and the debris, on the tick after it fires
		p.later(0.05f, q -> {
			q.act(0.05f, new Plan.Table(geo.bombWords(null)));
			q.act(0.05f, new Plan.Words(CP_DB, geo.debrisWords()));
		});
		// the land's shape round the line for the dust to hug, and each bomb's ground, asked of the world as it starts
		{
			double dme = Math.hypot(rel[0], rel[2]);
			double span = -geo.bombs[0].along + 90.0;
			double reach = Math.max(260.0, Math.min(1150.0, Math.max(dme * 1.25 + 150.0, span)));
			int[] hf = PlTable.hfColumns(bx, bz, reach);
			int[] xz = java.util.Arrays.copyOf(hf, hf.length + 2 * CP_N);
			for (int i = 0; i < CP_N; i++) {
				xz[hf.length + 2 * i] = (int) Math.floor(cx + geo.bombs[i].x);
				xz[hf.length + 2 * i + 1] = (int) Math.floor(cz + geo.bombs[i].z);
			}
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			p.later(0.4f, q -> hfStep(q, tag, reach, by + 1, geo, 0.4f, groundOf));
		}

		sounds(p, geo, new double[] {cx, gy, cz}, me);
		for (int b = 0; b < CP_N; b++) {
			CpGeo.Bomb bomb = geo.bombs[b];
			boolean big = b == last;
			double wx = cx + bomb.x, wz = cz + bomb.z;
			int ix = (int) Math.floor(wx), iz = (int) Math.floor(wz);
			double[] ld = soundFrom(new double[] {wx, gy, wz}, me);
			float late = (float) ld[0];
			double d = ld[1];
			float arrive = bomb.t + late;
			// (the jolt as each front reaches them, harder the nearer, the last's the hardest; the ground's faint one first)
			float fo = (float) Math.max(0.15, Math.min(1.0, 1.5 / (1.0 + d / 300.0))) * (big ? 1.0f : 0.6f);
			float tg = bomb.t + (float) (d / GROUND_V);
			if (arrive - tg > 0.08f) {
				p.shake(tg, 0.4f * fo, 0.3f);
			}
			if (big) {
				// (the last's the Nuke's jolt: kicked again and again through the hit, a long heavy shudder after)
				NukePlan.jolt(p, arrive, (float) Math.max(0.35, Math.min(1.0, 2.4 / (1.0 + d / 500.0))));
			} else {
				PayloadPlan.jolt(p, arrive, fo);
			}
			if (big) {
				float ts = arrive + 2.6f;
				while (ts < arrive + 7.0f) {
					float s = (float) p.rng.uniform(0.04, 0.1) * fo;
					float du = (float) p.rng.uniform(0.3, 0.6);
					p.shake(ts, s, du);
					ts += (float) p.rng.uniform(0.5, 1.2);
				}
				// (and the last one's front throws them back a little, if they are near enough)
				p.act(arrive, new Plan.Shove(wx, gy, wz, 0.75f, 0.5f, 320.0f));
			}
			// (what lives there killed, real smoke and grit for anyone close)
			int kill = (int) RustMath.round(new CpBlast(wx, wz, bomb.t, bomb.s, new double[3], 0, big).killR());
			for (float t : big ? new float[] {0.1f, 1.5f, 4.0f} : new float[] {0.1f, 1.5f}) {
				p.at(bomb.t + t, Plan.surf(ix, iz, "kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + kill + "]"));
			}
			int e = big ? 5 : 3;
			p.at(bomb.t + 0.1f, Plan.surf(ix, iz, "particle minecraft:explosion_emitter ~ ~2 ~ " + e + " 2 " + e + " 0 " + (big ? 6 : 3) + " force"));
			int g = big ? 12 : 7;
			p.at(bomb.t + 0.2f, Plan.surf(ix, iz, "particle minecraft:block{block_state:\"minecraft:dirt\"} ~ ~4 ~ " + g + " 4 " + g + " 0.8 " + (big ? 300 : 120) + " force"));
			for (int k = 0; k < (big ? 6 : 2); k++) {
				p.at(bomb.t + 1.0f + 1.6f * k, Plan.surf(ix, iz, "particle minecraft:campfire_signal_smoke ~ ~1 ~ 6 2 6 0.02 16 force"));
			}
		}

		if (terrain) {
			CpBlast[] blasts = new CpBlast[CP_N];
			for (int i = 0; i < CP_N; i++) {
				CpGeo.Bomb b = geo.bombs[i];
				final int bh = b.h;
				java.util.function.IntToDoubleFunction r = k -> RustMath.mh(bh, geo.seed, 0xc10 + k);
				blasts[i] = new CpBlast(cx + b.x, cz + b.z, b.t, b.s,
						new double[] {CpGeo.TAU * r.applyAsDouble(1), CpGeo.TAU * r.applyAsDouble(2), CpGeo.TAU * r.applyAsDouble(3)}, b.h ^ geo.seed, b.s > 1.4);
			}
			for (int[] bx4 : loadBoxes(blasts)) {
				p.at(0.0f, "forceload add " + bx4[0] + " " + bx4[1] + " " + bx4[2] + " " + bx4[3]);
				p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + bx4[0] + " " + bx4[1] + " " + bx4[2] + " " + bx4[3]));
			}
			CpLand land = new CpLand(blasts);
			// the land read as it starts (a query and a stage a part), taken in a stage a part
			int[] tags = new int[CP_READS];
			for (int i = 0; i < CP_READS; i++) {
				tags[i] = Columns.newTag();
			}
			// (asked four parts a stage: working out which columns is cheap, taking the answers in is the work)
			for (int batch = 0; batch < (CP_READS + 3) / 4; batch++) {
				final int bt = batch;
				float t = 0.1f + 0.05f * batch;
				p.later(t, q -> {
					for (int part = bt * 4; part < Math.min(bt * 4 + 4, CP_READS); part++) {
						int[] columns = CpLand.readColumns(blasts, land.x0, land.z0, land.w, land.h, part);
						q.act(t, new Plan.Read(tags[part], columns, PlLand.BELOW, PlLand.ABOVE));
					}
				});
			}
			float until = geo.bombs[last].t - CP_LEAD - 0.5f;
			p.later(0.35f, q -> CpLand.step(q, land, tags, 0, 0.35f, until, 0));
			// each bomb's work in a window of its own before it strikes, in order: its blast a band of rows a stage, what it leaves
			// hanging, its felled trees, its rubble and thrown blocks
			for (int n = 0; n < CP_N; n++) {
				CpBlast b = blasts[n];
				final int nn = n;
				// (the last's work in a longer window of its own, from just after the one before it is done)
				float t0 = b.t - (b.big ? CP_LEAD + 0.6f : CP_LEAD);
				int rows = 2 * (int) Math.ceil(b.reach()) + 1;
				// (the last's land in more, smaller stages: nothing waits after it)
				int parts = b.big ? 40 : CP_PARTS;
				int per = (rows + parts - 1) / parts;
				int k = 0;
				for (int j = 0; j < parts; j++) {
					int k0 = j * per, k1 = Math.min((j + 1) * per, rows);
					p.later(t0 + 0.05f * k, q -> CpStages.blastRows(q, land, b, nn, k0, k1));
					k++;
				}
				int tparts = b.big ? 8 : 1;
				for (int j = 0; j < tparts; j++) {
					int k0 = j * rows / tparts, k1 = (j + 1) * rows / tparts;
					p.later(t0 + 0.05f * k, q -> CpStages.tidy(q, land, b, nn, k0, k1));
					k++;
				}
				int fparts = b.big ? 8 : 1;
				for (int j = 0; j < fparts; j++) {
					int k0 = j * rows / fparts, k1 = (j + 1) * rows / fparts;
					p.later(t0 + 0.05f * k, q -> CpStages.felled(q, land, b, k0, k1));
					k++;
				}
				boolean big = n == last;
				p.later(t0 + 0.05f * k, q -> CpStages.rubbleAndThrown(q, land, b, big));
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The heightfield and each bomb's ground, once the world has answered (asking again a little later until it has). */
	private static void hfStep(Plan q, int tag, double reach, int gy, CpGeo geo, float atT, IntFunction<int[]> groundOf) {
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (atT < geo.bombs[CP_N - 1].t) {
				q.later(atT + 0.2f, qq -> hfStep(qq, tag, reach, gy, geo, atT + 0.2f, groundOf));
			}
			return;
		}
		// (the ground plus the water over it is the height without leaves, which is what the survey gives)
		Double[] heights = new Double[g.length];
		for (int i = 0; i < g.length; i++) {
			heights[i] = g[i] == Integer.MIN_VALUE ? null : Double.valueOf((double) (g[i] - gy));
		}
		int nh = HN * HN;
		double[] h = PlTable.hfGround(java.util.Arrays.copyOf(heights, nh));
		List<Double> flat = new ArrayList<>(h.length);
		for (int i = 0; i < h.length; i++) {
			flat.add(0.0);
		}
		q.act(atT, new Plan.Words(PlTable.PL_HF, PlTable.hfPack(h, flat, reach)));
		// (a bomb's own column not answered: the heightfield's ground there)
		double[] ys = new double[CP_N];
		for (int i = 0; i < CP_N; i++) {
			Double v = heights[nh + i];
			ys[i] = v != null ? v : nearest(h, reach, geo.bombs[i].x, geo.bombs[i].z);
		}
		q.act(atT, new Plan.Words(0, geo.bombWords(ys)));
	}

	/** The heightfield's ground nearest (x, z) (from the target). */
	private static double nearest(double[] h, double reach, double x, double z) {
		int n = HN;
		double step = 2.0 * reach / (double) (n - 1);
		int i = (int) Math.max(0.0, Math.min((double) (n - 1), RustMath.round((x + reach) / step)));
		int k = (int) Math.max(0.0, Math.min((double) (n - 1), RustMath.round((z + reach) / step)));
		return h[k * n + i];
	}
}
