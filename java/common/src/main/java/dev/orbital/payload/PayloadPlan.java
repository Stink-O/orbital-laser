package dev.orbital.payload;

import dev.orbital.util.RustMath;
import static dev.orbital.payload.PlGeo.PL_DIVE_SND;
import static dev.orbital.payload.PlGeo.PL_GROUND_V;
import static dev.orbital.payload.PlGeo.PL_HIT;
import static dev.orbital.payload.PlGeo.PL_SEEN;
import static dev.orbital.payload.PlTable.PL_DB;
import static dev.orbital.payload.PlTable.PL_HF;
import static dev.orbital.payload.PlTable.PL_HN;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * The Payload's plan: the Java side of payload.rs's `payload_plan` (everything but its land, which is PayloadLand's). No
 * beam: something bright drifts down high in the sky, dives, strikes; the pass draws all of it from the table this plan
 * sends. What this plan does itself is the sounds, the camera's jolts, the debris round the player, the kills and the
 * particles, and the table and the land heightfield the pass reads.
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`): the Rust plays them in the player's ears
 * (`Act::Sound` with no position) at the time the plan gives, already late by how far the strike is, so they are not
 * placed or thinned by distance here either.
 */
public final class PayloadPlan {
	private PayloadPlan() {}

	/** The Payload's own kill radius: mobs and dropped items within it die as it strikes. */
	private static final int PL_KILL = 90;

	/** The shockwave's jolt reaching the player at `t`, `fo` as hard: a hard hit, quick swings, a shudder fading, a faint rumble. */
	public static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 0.8f);
		p.shake(t + 0.05f, 0.45f * fo, 3.5f);
		for (int n = 0; n < 6; n++) {
			p.shake(t + 0.1f * (n + 1), (1.0f - 0.05f * n) * fo, 0.14f);
		}
		for (int n = 0; n < 17; n++) {
			float u = n / 17.0f;
			p.shake(t + 0.7f + 0.1f * n, (0.62f * (float) StrictMath.pow(1.0f - u, 1.2f) + 0.08f) * fo, 0.1f);
		}
	}

	/** How much of the blast is heard through a long stretch of air (`blast_far`): none within 500 blocks, all past 1,500. */
	public static float far(double dist) {
		double u = Math.max(0.0, Math.min(1.0, (dist - 500.0) / 1000.0));
		return (float) (u * u * (3.0 - 2.0 * u));
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me, boolean alt) {
		return plan(laser, bx, by, bz, terrain, seed, me, alt, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me,
			boolean blastAlt, IntSupplier newTag, IntFunction<int[]> groundOf) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		double[] rel = {me[0] - cx, me[1] - gy, me[2] - cz};
		PlGeo geo = new PlGeo(shaderSeed, rel);
		double dist = soundDist(cx, gy, cz, me);
		float late = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist), 0.3f);

		// the pass's table, on the tick after it fires
		{
			p.later(0.05f, q -> {
				q.act(0.05f, new Plan.Table(PlTable.table(shaderSeed, rel)));
				q.act(0.05f, new Plan.Words(PL_DB, PlTable.debrisWords(RustMath.u32(shaderSeed))));
			});
		}
		// (and the land's shape round it, asked of the world as it starts, the heightfield on a later tick)
		{
			double reach = PlTable.hfReach(Math.hypot(rel[0], rel[2]));
			int[] xz = PlTable.hfColumns(bx, bz, reach);
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			p.later(0.4f, q -> hfStep(q, tag, xz, reach, by + 1, 0.4f, groundOf));
		}

		// ---- calm, then something up there ----
		// (its whine and rumble, heard faintly from up there: late by how far it is)
		double[] up = PlGeo.add(new double[] {cx, gy, cz}, geo.pos((double) PL_SEEN), 1.0);
		float dl = (float) (soundDist(up[0], up[1], up[2], me) / 343.0);
		p.csound(PL_SEEN - 0.3f + Math.min(dl, 1.6f), "drift", 10.0f, 1.0f);
		// ---- the dive: its roar and whistle, cut off dead as it strikes ----
		p.csound(PL_HIT - PL_DIVE_SND, "dive", 10.0f, 1.0f);
		// ---- the land's answer through the ground, long before the air's: a deep thump and a rumble, and a faint early jolt ----
		float tg = PL_HIT + (float) (dist / PL_GROUND_V);
		float gap = PL_HIT + late - tg;
		float gv = (float) (Math.max(0.3, Math.min(1.0, 1.0 / (1.0 + dist / 900.0)))
				* StrictMath.pow(Math.max(0.25, Math.min(1.0, (double) (gap - 0.05f) / 0.9)), 1.5));
		p.csound(tg - 0.02f, blastAlt ? "ground_alt" : "ground", 10.0f * gv, 1.0f);
		if (gap > 0.08f) {
			p.shake(tg, 0.45f * (float) Math.max(0.35, Math.min(1.0, 1.6 / (1.0 + dist / 400.0))), 0.35f);
		}
		// ---- the strike: the blast reaching the player late by how far it is, the rush, the jolt, the debris, the tail ----
		float arrive = PL_HIT + late;
		float far = far(dist);
		String bn = blastAlt ? "blast_alt" : "blast", bf = blastAlt ? "blast_alt_far" : "blast_far";
		if (far < 1.0f) {
			p.csound(arrive - 0.02f, bn, 10.0f * (1.0f - far), 1.0f);
		}
		if (far > 0.0f) {
			p.csound(arrive - 0.02f, bf, 10.0f * far, 1.0f);
		}
		p.csound(arrive - 0.15f, "rush", 10.0f, 1.0f);
		p.csound(arrive + 2.4f, "tail", 10.0f, 1.0f);
		// (the jolt as the front hits, felt far out: as hard as in the clip a few hundred blocks off, still there a kilometre away)
		jolt(p, arrive, (float) Math.max(0.35, Math.min(1.0, 1.6 / (1.0 + dist / 400.0))));
		float ts = arrive + 2.6f;
		while (ts < arrive + 7.0f) {
			float s = (float) p.rng.uniform(0.04, 0.1) * fo;
			float d = (float) p.rng.uniform(0.3, 0.6);
			p.shake(ts, s, d);
			ts += (float) p.rng.uniform(0.5, 1.2);
		}
		// (debris thudding and pattering down round the player if they are near enough to be under it)
		if (dist < 420.0) {
			float near = (float) (1.0 - dist / 420.0);
			p.csound(PL_HIT + 3.2f + (float) (dist / 160.0), "debris", 10.0f * (0.45f + 0.55f * near), 1.0f);
			float td = PL_HIT + 3.4f + (float) (dist / 160.0);
			int count = (int) (6.0f + 10.0f * near);
			for (int i = 0; i < count; i++) {
				int n = (int) (10.0f + 50.0f * near * (float) p.rng.next());
				p.at(td, "execute at @s run particle minecraft:block{block_state:\"minecraft:coarse_dirt\"} ~ ~14 ~ 18 6 18 0.6 " + n + " force @s");
				p.at(td + 0.1f, "execute at @s run particle minecraft:falling_dust{block_state:\"minecraft:sand\"} ~ ~10 ~ 16 6 16 0 " + (n * 2) + " force @s");
				td += (float) p.rng.uniform(0.25, 0.9);
			}
		}
		for (float t : new float[] {PL_HIT + 0.1f, PL_HIT + 1.5f, PL_HIT + 4.0f}) {
			p.at(t, "execute positioned " + Plan.f1(cx) + " " + Plan.num(gy) + " " + Plan.f1(cz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + PL_KILL + "]");
		}
		// (real smoke and grit round the crater, for anyone close)
		p.at(PL_HIT + 0.1f, "particle minecraft:explosion_emitter " + Plan.f1(cx) + " " + Plan.f1(gy + 2.0) + " " + Plan.f1(cz) + " 6 3 6 0 6 force");
		p.at(PL_HIT + 0.2f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + Plan.f1(cx) + " " + Plan.f1(gy + 4.0) + " " + Plan.f1(cz) + " 14 6 14 0.8 400 force");
		for (int i = 0; i < 8; i++) {
			float t = PL_HIT + 1.0f + i * 1.4f;
			p.at(t, "particle minecraft:campfire_signal_smoke " + Plan.f1(cx) + " " + Plan.f1(gy + 1.0) + " " + Plan.f1(cz) + " 10 2 10 0.02 30 force");
		}

		if (terrain) {
			PayloadLand.schedule(p, laser, geo.seed);
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	private static double soundDist(double x, double y, double z, double[] me) {
		return Math.sqrt((x - me[0]) * (x - me[0]) + (y - me[1]) * (y - me[1]) + (z - me[2]) * (z - me[2]));
	}

	/**
	 * The heightfield, once the world has answered (asking again a little later until it has, while there is time): its ground
	 * on one stage, its shelter on three more (each well under a tick's fuel), then sent.
	 */
	private static void hfStep(Plan q, int tag, int[] xz, double reach, int gy, float at, IntFunction<int[]> groundOf) {
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (at < PL_HIT) {
				q.later(at + 0.2f, qq -> hfStep(qq, tag, xz, reach, gy, at + 0.2f, groundOf));
			}
			return;
		}
		// (the ground plus the water over it is the height without leaves, which is what the survey gives)
		Double[] heights = new Double[g.length];
		for (int i = 0; i < g.length; i++) {
			heights[i] = g[i] == Integer.MIN_VALUE ? null : Double.valueOf((double) (g[i] - gy));
		}
		double[] h = PlTable.hfGround(heights);
		int parts = 3;
		List<Double> shelter = new ArrayList<>();
		for (int j = 0; j < parts; j++) {
			final int jj = j;
			float t = at + 0.05f * (j + 1);
			q.later(t, qq -> {
				int k0 = jj * PL_HN / parts, k1 = (jj + 1) * PL_HN / parts;
				for (double s : PlTable.hfShelter(h, reach, k0, k1)) {
					shelter.add(s);
				}
				if (jj + 1 == parts) {
					qq.act(t, new Plan.Words(PL_HF, PlTable.hfPack(h, shelter, reach)));
				}
			});
		}
	}
}
