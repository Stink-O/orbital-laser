package dev.orbital.sinkhole;

import static dev.orbital.sinkhole.ShGeo.SH_C0;
import static dev.orbital.sinkhole.ShGeo.SH_GIVE;
import static dev.orbital.sinkhole.ShGeo.SH_R;
import static dev.orbital.sinkhole.ShGeo.SH_SAG;
import static dev.orbital.sinkhole.ShGeo.TAU;
import static dev.orbital.sinkhole.ShLand.READ_ABOVE;
import static dev.orbital.sinkhole.ShLand.READ_BELOW;
import static dev.orbital.sinkhole.ShLand.READ_ROWS;
import static dev.orbital.sinkhole.ShLand.SH_GRID;
import static dev.orbital.sinkhole.ShLand.SH_GW;
import static dev.orbital.sinkhole.ShTable.SH_NWF;
import static dev.orbital.sinkhole.ShTable.SH_SB;
import static dev.orbital.sinkhole.ShTable.SH_SPURT;
import static dev.orbital.sinkhole.ShTable.SH_SW;
import static dev.orbital.sinkhole.ShTable.SH_WF;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.sinkhole.ShUtil.num;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.sinkhole.ShLand.Land;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import dev.orbital.util.RustMath;

/**
 * The Sinkhole's plan: the Java side of sinkhole.rs's `sinkhole_plan`. No beam and nothing from the sky. The land round the target
 * trembles, birds go up, hairline cracks race out over it; a patch in the middle gives a few blocks with a crack (real blocks, moved
 * down whole with what stands on them); then the ground caves in from the middle out, ring by ring, each ring broken into slabs that
 * strain, tilt and drop into a pit down to bedrock, the dust boiling up out of it and rolling out over the land.
 *
 * What it leaves is real blocks: a pit about 225 across (its edge wandering) down to bedrock, its walls sheer and jagged in strata
 * bands, a heap of rubble at its foot, the water and lava the walls cut through sealed in. The pass draws the same slabs from the
 * table this plan sends (`ShTable`) and the land it reads (`ShLand`, three words a column from SH_GRID).
 *
 * Where it differs from the Rust: the sounds are plain `csound`s with no listener set (the Rust plays them in the player's ears
 * too; its cracks, groans and the give at their points are `playsound EVENT block @s X Y Z VOLUME PITCH`, which the strike sends to the
 * firer at that point to fade over the volume x the sound's own distance, as Horizon's: `StrikeViewers.followingSound`); the Rust's `Act::Data` (one word of the pass's data) is a one-word `Plan.Words`. The biome tints come with the read's answer
 * (`Columns.Answer.tintsAt`, as `world.read-columns`' `tints`) and the waterfalls' water depth with the survey (`Columns.water`),
 * through the `tints` and `water` hooks a test can replace.
 */
public final class ShPlan {
	private ShPlan() {}

	/** The chunks out to SH_LOAD are kept loaded while it works. */
	private static final double SH_LOAD = SH_R * 1.2 + 18.0;
	/** Mobs and dropped items within SH_KILL are killed as it goes. */
	private static final int SH_KILL = 140;
	/** The land is dug on down to bedrock from SH_DEEP0, at SH_DEEP_RATE blocks a second. */
	private static final float SH_DEEP0 = 16.0f;
	private static final double SH_DEEP_RATE = 1_000_000.0;

	/**
	 * Where the biome tints of a read's columns come from: for column `i` of the answer, {grass, foliage, water} as 0xRRGGBB (0: not
	 * known, the pass then uses its own plains colours and the water's vanilla blue), as the Rust mod's read answers carry them
	 * (`world.read-columns`' `tints`, three a column).
	 */
	@FunctionalInterface
	public interface Tints {
		int[] at(Columns.Answer a, int i);
	}

	/** Where the biome tints of a read come from: the answer's own (a test sets others with `setTints`). */
	static volatile Tints tints = (a, i) -> a.tintsAt(i);

	/**
	 * How deep the water standing over each surveyed column's ground is, by the survey's tag (null: not known, the columns then count as
	 * dry): one number a column of the survey, in its order, 0 where dry or not loaded: `Columns.water`, the difference of the
	 * survey's two heights (a test sets its own).
	 */
	static volatile IntFunction<int[]> water = Columns::water;

	/** TEST HOOK: set where the tints come from (the parity test gives the Rust test's); null: none known. */
	public static void setTints(Tints t) {
		tints = t == null ? ShLand.NO_TINTS : t;
	}

	/**
	 * The Sinkhole's plan. `variant`: the wheel's choice the Rust plan takes (none for the Sinkhole), 0 if none. `me`: where the player
	 * is.
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me, int variant) {
		return plan(laser, bx, by, bz, terrain, dim, seed, me, Columns::newTag, Columns::ground, Columns::get);
	}

	/** As `plan`, with where the query tags come from and where the surveys' and reads' answers are taken (the tests give their own). */
	static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			IntSupplier newTag, IntFunction<int[]> groundOf, IntFunction<Columns.Answer> answerOf) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		ShGeo geo = ShGeo.shared(shaderSeed);
		// the land as it really is, read from the world as it starts (whether or not the terrain goes: the pass draws the slabs with it
		// either way), and worked out a few thousand columns a tick
		Land land = new Land(geo.slabs.size(), terrain ? 7 : 0);
		{
			int parts = (SH_GW + READ_ROWS - 1) / READ_ROWS;
			int[] tags = new int[parts];
			for (int i = 0; i < parts; i++) {
				tags[i] = newTag.getAsInt();
			}
			for (int part = 0; part < parts; part++) {
				int pt = part;
				float t = 0.1f + 0.05f * (float) part;
				p.later(t, q -> {
					int[] columns = ShLand.readColumns(geo, q.bx, q.bz, pt * READ_ROWS, (pt + 1) * READ_ROWS);
					q.act(t, new Plan.Read(tags[pt], columns, READ_BELOW, READ_ABOVE));
				});
			}
			p.later(0.3f, q -> landStep(q, geo, land, tags, 0, 0, 0.3f, 0, newTag, answerOf));
		}
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		double gy = (double) by + 1.0;
		double[] at = {cx, gy, cz};
		float lt = ShUtil.soundDelay(at, me);
		double dist = ShUtil.dist(at, me);
		float fo = Math.max(Plan.falloff(dist), 0.35f);

		// ---- unease: a rumble felt more than heard, tremors that come and go, ground groaning and cracking round it ----
		p.csound(lt, "rumble", 10.0f, 1.0f);
		float tk = 0.3f;
		while (tk < SH_C0) {
			float u = tk / SH_C0;
			float s = (0.025f + 0.09f * u * u) * (float) p.rng.uniform(0.5, 1.4);
			float d = (float) p.rng.uniform(0.4, 1.1);
			p.shake(tk + lt, s * fo, d);
			tk += (float) p.rng.uniform(0.25, 0.9) * (1.2f - 0.6f * u);
		}
		// (groans and cracks out over the land, each heard from where it is, late by how far that is)
		record Snd(float t, String name, double a, double r, float pitch) {}
		List<Snd> sounds = new ArrayList<>();
		float tg = 1.1f;
		int take = 0;
		String[] groans = {"groan1", "groan2", "groan3"};
		while (tg < 8.2f) {
			double a = p.rng.uniform(0.0, TAU), r = p.rng.uniform(20.0, SH_R * 1.1);
			take = (take + 1 + p.rng.integer(0, 1)) % 3;
			sounds.add(new Snd(tg, groans[take], a, r, (float) p.rng.uniform(0.85, 1.12)));
			tg += (float) p.rng.uniform(0.7, 1.6);
		}
		// (the cracks racing out in spurts, a crack heard for each, where its front got to; and one more as it stalls)
		double[][] spurts = ShTable.spurts(geo.seed);
		String[] cracksA = {"crack1", "crack2", "crack3"}, cracksB = {"crack2", "crack3", "crack1"};
		for (int i = 0; i < spurts.length; i++) {
			float t = (float) spurts[i][0];
			double a = mh(i, geo.seed, 0x7c1) * TAU;
			double r = Math.min(spurts[i][1], SH_R * 1.05);
			sounds.add(new Snd(t, cracksA[i % 3], a, r, (float) (0.85 + 0.3 * mh(i, geo.seed, 0x7c2))));
			if (i % 2 == 1) {
				sounds.add(new Snd(t + SH_SPURT, cracksB[i % 3], a + 1.9, r * 0.8, 1.1f));
			}
		}
		for (Snd s : sounds) {
			double x = cx + Math.cos(s.a()) * s.r(), z = cz + Math.sin(s.a()) * s.r();
			float late = ShUtil.soundDelay(new double[] {x, gy, z}, me);
			p.at(s.t() + late, "playsound orbitallaser:sinkhole." + s.name() + " block @s " + fmt(x, 1) + " " + num(gy) + " " + fmt(z, 1)
					+ " 4 " + fmt((double) s.pitch(), 2));
		}
		// (each spurt of the cracks puffing dust up out of them where it ran, and loose bits crumbling in)
		for (int i = 0; i < spurts.length; i++) {
			int ii = i;
			float t = (float) spurts[i][0];
			double r0 = i == 0 ? 0.0 : spurts[i - 1][1], r1 = spurts[i][1];
			p.later(t - 0.1f, q -> spurtFx(q, geo, land, ii, t, r0, r1));
		}

		// ---- the first give: a crack, the middle drops, dust puffs up; then it sags further ----
		String cxs = fmt(cx, 1), czs = fmt(cz, 1), gys = num(gy);
		p.at(SH_GIVE + lt - 0.02f, "playsound orbitallaser:sinkhole.give block @s " + cxs + " " + gys + " " + czs + " 6 1.0");
		p.shake(SH_GIVE + lt, 0.42f * fo, 1.2f);
		p.at(SH_SAG + lt, "playsound orbitallaser:sinkhole.crack2 block @s " + cxs + " " + gys + " " + czs + " 6 0.8");
		p.shake(SH_SAG + lt, 0.3f * fo, 1.0f);
		float[] gt = {SH_GIVE, SH_SAG};
		int[] gn = {260, 180};
		for (int i = 0; i < 2; i++) {
			float t = gt[i];
			int n = gn[i];
			p.at(t + 0.05f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + cxs + " " + fmt(gy - 3.0, 1) + " " + czs + " 9 1 9 0.3 " + n + " force");
			p.at(t + 0.1f, "particle minecraft:campfire_cosy_smoke " + cxs + " " + fmt(gy - 2.0, 1) + " " + czs + " 10 0.5 10 0.01 " + (n / 4) + " force");
		}

		// ---- the collapse: a deep boom as the middle goes, the grinding roar of the rest going, the rim's slabs heard cracking off one by
		// one; the land shaking under it ----
		// (the boom 0.6 s into its sound: the strain before it)
		p.csound(SH_C0 - 0.6f + lt, "collapse", 10.0f, 1.0f);
		p.csound(SH_C0 + 1.2f + lt, "rockfall", 10.0f, 1.0f);
		p.shake(SH_C0 + lt, 0.9f * fo, 2.5f);
		float ts = SH_C0 + 0.6f;
		while (ts < 16.0f) {
			float s = (float) p.rng.uniform(0.12, 0.3), d = (float) p.rng.uniform(0.5, 1.2);
			p.shake(ts + lt, s * fo, d);
			ts += (float) p.rng.uniform(0.3, 0.8);
		}
		// (each slab's crack as it lets go and the dirt it throws up: worked out with the slab, on a stage of its own)
		// the pass's table, worked out on the tick after it fires (too much for the tick it fires in, with the plan)
		p.later(0.05f, q -> q.act(0.05f, new Plan.Table(ShTable.table(shaderSeed))));
		int ns = geo.slabs.size();
		Integer[] order = new Integer[ns];
		for (int i = 0; i < ns; i++) {
			order[i] = i;
		}
		java.util.Arrays.sort(order, (a, b) -> Float.compare(geo.slabs.get(a).t(), geo.slabs.get(b).t()));
		float[] atT = new float[ns];
		for (int i = 0; i < ns; i++) {
			atT[i] = geo.slabs.get(order[i]).t() - ShDig.SH_DIG_AHEAD - 2.2f;
		}
		for (int i = ns - 2; i >= 0; i--) {
			atT[i] = Math.min(atT[i], atT[i + 1] - 0.05f);
		}
		// the slabs, a stage each, well ahead (spaced a tick apart, the latest first): with the terrain on, the land under each dug as it
		// lets go
		int sky = skyTop(dim);
		for (int i = 0; i < ns; i++) {
			int k = order[i];
			p.later(Math.max(atT[i], 0.5f), q -> {
				slabFx(q, geo, land, k, me);
				if (terrain) {
					ShDig.top(q, geo, land, k, sky);
				}
			});
		}
		// ---- the roar dying into an echoing near-silence: pebbles trickling down the walls ----
		p.csound(17.5f + lt, "trickle", 10.0f, 1.0f);
		float ta = 16.5f;
		for (int i = 0; i < 10; i++) {
			// (aftershocks: the walls settling)
			float s = (float) p.rng.uniform(0.03, 0.09);
			p.shake(ta + lt, s * fo, 0.8f);
			ta += (float) p.rng.uniform(0.9, 1.6);
		}
		for (int i = 0; i < 30; i++) {
			// (grit and pebbles running off the rim)
			float t = 17.0f + (float) i * 0.5f;
			double a = p.rng.uniform(0.0, TAU);
			double r = geo.rim(a) - 1.0;
			double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r;
			p.at(t, "particle minecraft:falling_dust{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + fmt(gy - 2.0, 1) + " " + fmt(z, 1) + " 3 2 3 0 25 force");
		}
		for (float k : new float[] {SH_C0 + 0.5f, 11.0f, 13.5f, 16.0f, 20.0f}) {
			p.at(k, "execute positioned " + cxs + " " + gys + " " + czs + " run kill @e[type=!minecraft:player,distance=.." + SH_KILL + "]");
		}

		// the ground under the slabs and round the rim, asked of the world, and given to the pass
		{
			int tag = newTag.getAsInt();
			p.later(0.25f, q -> q.act(0.25f, new Plan.Survey(tag, surveyColumns(geo, q.bx, q.bz))));
			p.later(0.8f, q -> heights(q, geo, tag, 0.8f, terrain, groundOf));
		}
		if (terrain) {
			int floorY = bedrockTop(dim);
			List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, SH_LOAD);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			// the first give and the sag: the middle moved down whole, with what stands on it
			int[][] gives = {{by - 12, by + 30, 4}, {by - 16, by + 26, 3}};
			for (int i = 0; i < 2; i++) {
				float t = gt[i];
				int y0 = gives[i][0], y1 = gives[i][1], drop = gives[i][2];
				p.later(t - 1.0f, q -> {
					for (String c : ShDig.give(geo, bx, bz, y0, y1, drop)) {
						q.at(t, c);
					}
				});
			}
			// the rest of it down to bedrock, the walls' ledges and roots, the rubble at its foot, a chunk column at a time from the middle out
			List<int[]> cells = ShUtil.cells(cx, cz, SH_R * 1.17 + ShGeo.SH_OUT + 1.0);
			float t = SH_DEEP0;
			List<Object[]> items = new ArrayList<>();
			for (int[] c : cells) {
				items.add(new Object[] {t, c[0], c[1]});
				t += (float) (256.0 * (double) (by - floorY - ShDig.SH_TOP_D) / SH_DEEP_RATE);
			}
			for (int i = 0; i < items.size(); i += 2) {
				List<Object[]> pair = items.subList(i, Math.min(i + 2, items.size()));
				p.later((float) pair.get(0)[0] - 1.5f, q -> {
					for (Object[] it : pair) {
						ShDig.deep(q, geo, land, (int) it[1], (int) it[2], (float) it[0], floorY);
					}
				});
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The highest block a strike clears up to: the build limit, under the Nether's bedrock roof. */
	static int skyTop(String dim) {
		return dev.orbital.world.Heights.sky(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	/** The top of the bedrock floor in a dimension. */
	static int bedrockTop(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	/** One word of the pass's data (the Rust's `Act::Data`): `v` as an f32. */
	private static void data(Plan q, float t, int index, double v) {
		q.act(t, new Plan.Words(index, new int[] {Float.floatToRawIntBits((float) v)}));
	}

	// ---- the cracks, the slabs' own sounds and dust ----

	/**
	 * Spurt i of the cracks (running from r0 out to r at `t`): dust puffing up out of the new cracks, along the slabs' edges it opened,
	 * and loose bits crumbling into them.
	 */
	private static void spurtFx(Plan p, ShGeo g, Land l, int i, float t, double r0, double r) {
		double cx = (double) p.bx + 0.5, cz = (double) p.bz + 0.5;
		int gy = p.by + 1;
		for (int j = 0; j < 8; j++) {
			int hi = i * 8 + j;
			double a = mh(hi, g.seed, 0x7c3) * TAU;
			double rr = r0 + (r - r0) * mh(hi, g.seed, 0x7c4);
			int k = g.slabAt(rr * Math.cos(a), rr * Math.sin(a));
			if (k < 0) {
				continue;
			}
			// (on its edge: the corner of the slab nearest)
			double px = rr * Math.cos(a), pz = rr * Math.sin(a);
			double[][] c = g.slabs.get(k).corners();
			double ex = px, ez = pz;
			double best = Double.MAX_VALUE;
			boolean first = true;
			for (double[] u : c) {
				double d = Math.hypot(u[0] - px, u[1] - pz);
				if (first || Double.compare(d, best) < 0) {
					best = d;
					ex = u[0];
					ez = u[1];
					first = false;
				}
			}
			double x = cx + 0.5 * (ex + px), z = cz + 0.5 * (ez + pz);
			int gnd = l.groundAt(p.bx, p.bz, (int) Math.floor(x), (int) Math.floor(z), gy);
			int y = gnd == Integer.MIN_VALUE ? gy : gnd;
			float at = t + SH_SPURT * (float) ((rr - r0) / Math.max(r - r0, 1.0));
			p.at(at, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + y + ".2 " + fmt(z, 1) + " 1.2 0.1 1.2 0.15 14 force");
			p.at(at + 0.05f, "particle minecraft:campfire_cosy_smoke " + fmt(x, 1) + " " + y + ".1 " + fmt(z, 1) + " 1.0 0.1 1.0 0.004 2 force");
			p.at(at + 0.3f, "particle minecraft:falling_dust{block_state:\"minecraft:coarse_dirt\"} " + fmt(x, 1) + " " + y + ".4 " + fmt(z, 1) + " 1.0 0.1 1.0 0 6 force");
		}
	}

	/**
	 * Slab k's crack as it lets go (every few slabs', more of the rim's: those are near enough to pick out), the dirt it throws up, and
	 * the bits crumbling off its edges into the widening cracks round it the second before.
	 */
	private static void slabFx(Plan p, ShGeo g, Land l, int k, double[] me) {
		ShGeo.Slab s = g.slabs.get(k);
		double[] cen = s.centroid();
		double x = (double) p.bx + 0.5 + cen[0], z = (double) p.bz + 0.5 + cen[1];
		int gy0 = p.by + 1;
		int bx = p.bx, bz = p.bz;
		double gy = ground(l, bx, bz, x, z, gy0);
		boolean rim = s.ring() + 1 >= g.rings.size();
		if (mh(k, g.seed, 0x7a0) < (rim ? 0.22 : 0.08)) {
			String name = new String[] {"crack1", "crack2", "crack3"}[k % 3];
			double pitch = 0.7 + 0.35 * mh(k, g.seed, 0x7a1);
			float late = ShUtil.soundDelay(new double[] {x, gy, z}, me);
			p.at(s.t() + late, "playsound orbitallaser:sinkhole." + name + " block @s " + fmt(x, 1) + " " + num(gy) + " " + fmt(z, 1) + " 5 " + fmt(pitch, 2));
		}
		if (k % 2 == 0) {
			p.at(s.t() + 0.25f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + fmt(gy - 1.0, 1) + " " + fmt(z, 1) + " 5 1 5 0.25 40 force");
		}
		if (k % 3 == 0 || rim) {
			double[][] c = s.corners();
			double ex = (double) bx + 0.5 + 0.5 * (c[2][0] + c[3][0]), ez = (double) bz + 0.5 + 0.5 * (c[2][1] + c[3][1]);
			p.at(s.t() - 0.9f, "particle minecraft:falling_dust{block_state:\"minecraft:dirt\"} " + fmt(ex, 1) + " " + fmt(ground(l, bx, bz, ex, ez, gy0) + 0.3, 1) + " " + fmt(ez, 1)
					+ " 2.5 0.2 2.5 0 10 force");
		}
	}

	private static double ground(Land l, int bx, int bz, double x, double z, int gy0) {
		int g = l.groundAt(bx, bz, (int) Math.floor(x), (int) Math.floor(z), gy0);
		return (double) (g == Integer.MIN_VALUE ? gy0 : g);
	}

	// ---- the land's answers worked through ----

	/**
	 * The land's answers worked through, a part (a query) at a time and PER_TICK columns a tick, waiting for each to come in; given to the
	 * pass once it is all in (or as far as it got, if the world has not answered by the time the collapse is near). Columns whose chunks
	 * were not loaded yet (a strike far off, the chunks round it only now forced loaded) are asked again, a few times, until 6 s: the pass
	 * is given the land after each round (`retry` the round).
	 */
	private static void landStep(Plan q, ShGeo g, Land land, int[] tags, int part, int start, float at, int retry, IntSupplier newTag,
			IntFunction<Columns.Answer> answerOf) {
		if (part >= tags.length) {
			landDone(q, g, land, at);
			List<int[]> missing = land.missing;
			land.missing = new ArrayList<>();
			if (!missing.isEmpty() && retry < 4 && at < 5.5f) {
				// (asked again a little later, as one query)
				int tag = newTag.getAsInt();
				float t = at + 0.6f;
				int[] xz = new int[missing.size() * 2];
				for (int i = 0; i < missing.size(); i++) {
					xz[2 * i] = missing.get(i)[0];
					xz[2 * i + 1] = missing.get(i)[1];
				}
				q.later(t, qq -> {
					qq.act(t, new Plan.Read(tag, xz, READ_BELOW, READ_ABOVE));
					landStep(qq, g, land, new int[] {tag}, 0, 0, t, retry + 1, newTag, answerOf);
				});
			}
			return;
		}
		Columns.Answer a = answerOf.apply(tags[part]);
		if (a == null) {
			if (at < SH_C0 - 0.6f) {
				next(q, g, land, tags, part, start, at, retry, newTag, answerOf);
			} else {
				landDone(q, g, land, at);
			}
			return;
		}
		int end = ShLand.work(land, g, a, ShLand.mats(a.palette()), q.bx, q.by + 1, q.bz, start, retry > 0, tints);
		if (end >= a.count()) {
			next(q, g, land, tags, part + 1, 0, at, retry, newTag, answerOf);
		} else {
			next(q, g, land, tags, part, end, at, retry, newTag, answerOf);
		}
	}

	private static void next(Plan q, ShGeo g, Land land, int[] tags, int part, int start, float at, int retry, IntSupplier newTag,
			IntFunction<Columns.Answer> answerOf) {
		float t = at + 0.05f;
		q.later(t, qq -> landStep(qq, g, land, tags, part, start, t, retry, newTag, answerOf));
	}

	/**
	 * The land handed to the pass: its columns, and each slab's bounds in them (its words 15 and 18 to 23). A slab is drawn as its land
	 * only once every column of it is in (one with holes in it would show the pit through them); until then, and if never, as a block of
	 * ground.
	 */
	private static void landDone(Plan q, ShGeo g, Land l, float at) {
		q.act(at, new Plan.Words(SH_GRID, l.words.clone()));
		// (the water's tint, for the waterfalls)
		q.act(at, new Plan.Words(SH_WF + 1, new int[] {l.waterTint()}));
		for (int k = 0; k < g.slabs.size(); k++) {
			ShGeo.Slab s = g.slabs.get(k);
			int[] b = l.bounds[k];
			if (b[0] > b[2] || l.missingN[k] > 0) {
				continue;
			}
			int under = l.lowest[k] - 1 - (int) RustMath.round(s.thick());
			int base = SH_SB + k * SH_SW;
			int[][] kv = {{15, 1}, {18, b[0]}, {19, b[1]}, {20, b[2]}, {21, b[3]}, {22, under}, {23, b[5]}};
			for (int[] e : kv) {
				data(q, at, base + e[0], (double) e[1]);
			}
		}
	}

	// ---- the ground under the slabs and round the rim ----

	/** The columns asked about as it starts: under each slab (its middle and towards each corner) and round the rim. */
	static int[] surveyColumns(ShGeo g, int bx, int bz) {
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		List<int[]> out = new ArrayList<>();
		for (ShGeo.Slab s : g.slabs) {
			for (double[] pt : samples(s)) {
				out.add(new int[] {(int) Math.floor(cx + pt[0]), (int) Math.floor(cz + pt[1])});
			}
		}
		for (double[] pt : rimSamples(g)) {
			out.add(new int[] {(int) Math.floor(cx + pt[0]), (int) Math.floor(cz + pt[1])});
		}
		int[] xz = new int[out.size() * 2];
		for (int i = 0; i < out.size(); i++) {
			xz[2 * i] = out.get(i)[0];
			xz[2 * i + 1] = out.get(i)[1];
		}
		return xz;
	}

	/** Where a slab's ground is asked: its middle, and three quarters of the way out to each corner. */
	private static double[][] samples(ShGeo.Slab s) {
		double[] m = s.centroid();
		double[][] c = s.corners();
		double[][] out = new double[5][];
		out[0] = m;
		for (int i = 0; i < 4; i++) {
			out[i + 1] = new double[] {m[0] + 0.75 * (c[i][0] - m[0]), m[1] + 0.75 * (c[i][1] - m[1])};
		}
		return out;
	}

	/** Round the rim, a block and a half out, about a block apart. */
	static List<double[]> rimSamples(ShGeo g) {
		int n = (int) Math.ceil(TAU * SH_R);
		List<double[]> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			double a = (double) i / (double) n * TAU;
			double r = g.rim(a) + 1.5;
			out.add(new double[] {Math.cos(a) * r, Math.sin(a) * r});
		}
		return out;
	}

	/**
	 * The world's answer read once it is in (tried again a little later until then, and done without after the give): each slab's ground
	 * (how high it lies over the target's, and how it slopes), and where water meets the rim (the waterfalls the pass pours over it),
	 * given to the pass.
	 */
	private static void heights(Plan q, ShGeo g, int tag, float at, boolean terrain, IntFunction<int[]> groundOf) {
		int[] gr = groundOf.apply(tag);
		if (gr == null) {
			if (at < SH_GIVE - 0.5f) {
				q.later(at + 0.2f, qq -> heights(qq, g, tag, at + 0.2f, terrain, groundOf));
			}
			return;
		}
		// (the answer by column: the same columns the survey asked, in its order)
		int[] xz = surveyColumns(g, q.bx, q.bz);
		int[] wt = water.apply(tag);
		Map<Long, Integer> height = new HashMap<>(), wet = new HashMap<>();
		for (int i = 0; i < xz.length / 2 && i < gr.length; i++) {
			long key = RustMath.key(xz[2 * i], xz[2 * i + 1]);
			if (gr[i] != Integer.MIN_VALUE) {
				height.put(key, gr[i]);
			} else {
				height.remove(key);
			}
			if (wt != null && i < wt.length && wt[i] > 0) {
				wet.put(key, wt[i]);
			}
		}
		double cx = (double) q.bx + 0.5, cz = (double) q.bz + 0.5;
		int gy = q.by + 1;
		for (int k = 0; k < g.slabs.size(); k++) {
			ShGeo.Slab s = g.slabs.get(k);
			double[][] pts = samples(s);
			Double[] hs = new Double[5];
			for (int i = 0; i < 5; i++) {
				Integer h = height.get(RustMath.key((int) Math.floor(cx + pts[i][0]), (int) Math.floor(cz + pts[i][1])));
				hs[i] = h == null ? null : Double.valueOf((double) (h - gy));
			}
			double[] fit = fit(pts, hs);
			if (fit == null) {
				continue;
			}
			// (the middle's slabs went down with the give and the sag)
			double top = s.ring() == 0 && terrain ? fit[0] - 7.0 : fit[0];
			int b = SH_SB + k * SH_SW;
			data(q, at, b + 7, top);
			data(q, at, b + 8, fit[1]);
			data(q, at, b + 9, fit[2]);
		}
		// the waterfalls: where the rim's columns stand under water, in runs at least three blocks long, the widest first
		List<double[]> rim = rimSamples(g);
		int n = rim.size();
		Integer[] wetTop = new Integer[n];
		for (int i = 0; i < n; i++) {
			long key = RustMath.key((int) Math.floor(cx + rim.get(i)[0]), (int) Math.floor(cz + rim.get(i)[1]));
			Integer d = wet.get(key), h = height.get(key);
			wetTop[i] = d != null && h != null ? Integer.valueOf(h + d - gy) : null;
		}
		List<int[]> runs = new ArrayList<>();
		int dry = -1;
		for (int i = 0; i < n && dry < 0; i++) {
			if (wetTop[i] == null) {
				dry = i;
			}
		}
		if (dry >= 0) {
			int i = 0;
			while (i < n) {
				int k = (dry + i) % n;
				if (wetTop[k] == null) {
					i++;
					continue;
				}
				int start = k, len = 0, top = Integer.MIN_VALUE;
				while (i < n && wetTop[(dry + i) % n] != null) {
					top = Math.max(top, wetTop[(dry + i) % n]);
					len++;
					i++;
				}
				if (len >= 3) {
					runs.add(new int[] {start, len, top});
				}
			}
		}
		runs.sort((a, b) -> Integer.compare(b[1], a[1]));
		if (runs.size() > SH_NWF) {
			runs = runs.subList(0, SH_NWF);
		}
		data(q, at, SH_WF, (double) runs.size());
		for (int w = 0; w < runs.size(); w++) {
			int[] run = runs.get(w);
			double a = ((double) run[0] + 0.5 * (double) run[1]) / (double) n * TAU;
			double half = 0.5 * (double) run[1] / (double) n * TAU;
			// (it pours once the rim's slab there has gone)
			double r = g.rim(a) - 3.0;
			int sk = g.slabAt(Math.cos(a) * r, Math.sin(a) * r);
			float on = sk < 0 ? SH_C0 + 6.0f : g.slabs.get(sk).t() + 0.3f;
			int b = SH_WF + 4 + w * 4;
			double[] vals = {a, half, (double) run[2], (double) on};
			for (int i = 0; i < 4; i++) {
				data(q, at, b + i, vals[i]);
			}
		}
	}

	/**
	 * A plane through a slab's ground: its height at the middle (the samples' median, so a trunk or a hollow under one doesn't throw it)
	 * and its slope along x and z, from the samples near enough to it. null: no ground known.
	 */
	private static double[] fit(double[][] pts, Double[] hs) {
		List<Double> known = new ArrayList<>();
		for (Double h : hs) {
			if (h != null) {
				known.add(h);
			}
		}
		if (known.isEmpty()) {
			return null;
		}
		known.sort(Double::compare);
		double med = known.get(known.size() / 2);
		double top = hs[0] != null && Math.abs(hs[0] - med) <= 3.0 ? hs[0] : med;
		double sxx = 0.0, sxz = 0.0, szz = 0.0, sxh = 0.0, szh = 0.0;
		for (int i = 1; i < 5; i++) {
			if (hs[i] == null || Math.abs(hs[i] - med) > 6.0) {
				continue;
			}
			double dx = pts[i][0] - pts[0][0], dz = pts[i][1] - pts[0][1], dh = hs[i] - top;
			sxx += dx * dx;
			sxz += dx * dz;
			szz += dz * dz;
			sxh += dx * dh;
			szh += dz * dh;
		}
		double det = sxx * szz - sxz * sxz;
		double sx = 0.0, sz = 0.0;
		if (Math.abs(det) > 1e-6) {
			sx = (sxh * szz - szh * sxz) / det;
			sz = (szh * sxx - sxh * sxz) / det;
		}
		return new double[] {top, Math.min(Math.max(sx, -1.2), 1.2), Math.min(Math.max(sz, -1.2), 1.2)};
	}
}
