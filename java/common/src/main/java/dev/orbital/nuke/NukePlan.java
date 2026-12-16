package dev.orbital.nuke;

import static dev.orbital.nuke.NkGeo.NK_BURST;
import static dev.orbital.nuke.NkGeo.NK_GROUND_V;
import static dev.orbital.nuke.NkGeo.NK_HIT;
import static dev.orbital.nuke.NkTable.NK_DB;
import static dev.orbital.nuke.NkTable.NK_HF;
import static dev.orbital.nuke.NkTable.NK_HN;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.payload.PlTable;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import dev.orbital.util.RustMath;

/**
 * The Nuke's plan: the Java side of nuke.rs's `nuke_plan` (everything but its land, which is NukeLand's). A bomb falls from
 * orbit and bursts over the land; the pass draws all of it from the table this plan sends. What this plan does itself is
 * the sounds, the camera's jolts, the knockback, the debris round the player, the kills and the particles, and the table and
 * the land heightfield the pass reads.
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`): the Rust plays them in the player's ears
 * (`Act::Sound` with no position) at the time the plan gives, already late by how far the burst is (the speed of sound,
 * 343 blocks a second, from the burst point over the ground), so they are not placed or thinned by distance here either.
 */
public final class NukePlan {
	private NukePlan() {}

	/** Mobs and dropped items within NK_KILL are killed as it bursts. */
	private static final int NK_KILL = 300;
	/** The front's knockback close in (`Plan.Shove`): blocks a tick out from the blast and up, and past how far none. */
	private static final float NK_KNOCK_OUT = 0.8f;
	private static final float NK_KNOCK_UP = 0.55f;
	private static final float NK_KNOCK_REACH = 600.0f;

	/** The blast's jolt reaching the player at `t`, `fo` as hard (nk_jolt): kicked again and again, then a long heavy shudder. */
	public static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 2.6f);
		// (kicked again and again through the hit: each short, hard, the camera's swing renewed)
		for (int n = 0; n < 18; n++) {
			float u = n / 18.0f;
			p.shake(t + 0.06f + 0.09f * n, (1.0f - 0.35f * u) * fo, 0.22f);
		}
		// (the shudder: a long heavy one under it, and quick heaves in it, slowing and fading)
		p.shake(t + 0.4f, 0.8f * fo, 9.0f);
		float ts = t + 1.7f;
		while (ts < t + 9.0f) {
			float u = (ts - t - 1.7f) / 7.3f;
			p.shake(ts, (0.75f * (float) StrictMath.pow(1.0f - u, 1.3f) + 0.12f) * fo, 0.3f);
			ts += 0.12f + 0.1f * u;
		}
	}

	/** How loud the shockwave's gust is `dist` blocks off: all of it within ~70 blocks, a half at ~600, a third past ~1,100. */
	public static float shockVol(double dist) {
		return (float) Math.max(0.3, Math.min(1.0, 1.15 / (1.0 + dist / 450.0)));
	}

	/** How much of the blast is heard as the far one (`blast_far`), `dist` blocks off: none within 300, all of it past 900. */
	public static float far(double dist) {
		double u = Math.max(0.0, Math.min(1.0, (dist - 300.0) / 600.0));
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
		NkGeo geo = new NkGeo(shaderSeed, rel);
		// (heard from the burst point, over the ground)
		double dist = soundDist(cx, gy + NK_BURST, cz, me);
		float late = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist * 0.4), 0.45f);

		// the pass's table, on the tick after it fires
		{
			p.later(0.05f, q -> {
				q.act(0.05f, new Plan.Table(NkTable.table(shaderSeed, rel)));
				q.act(0.05f, new Plan.Words(NK_DB, NkTable.debrisWords(RustMath.u32(shaderSeed))));
			});
		}
		// (and the land's shape round it, asked of the world as it starts, the heightfield on a later tick)
		{
			double reach = NkTable.hfReach(Math.hypot(rel[0], rel[2]));
			int[] xz = PlTable.hfColumns(bx, bz, reach);
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			p.later(0.4f, q -> hfStep(q, tag, xz, reach, by + 1, 0.4f, groundOf));
		}

		// ---- the fall ----
		// (its fall, heard from up there: whistling down onto the burst, cut there)
		p.csound(1.5f, "fall", 10.0f, 1.0f);
		// ---- the burst: the flash is silent; the land's answer through the ground first, felt more than heard ----
		float tg = NK_HIT + (float) (dist / NK_GROUND_V);
		float gap = NK_HIT + late - tg;
		float gv = (float) (Math.max(0.35, Math.min(1.0, 1.0 / (1.0 + dist / 1200.0)))
				* StrictMath.pow(Math.max(0.3, Math.min(1.0, (double) (gap - 0.05f) / 0.9)), 1.2));
		p.csound(tg - 0.02f, "ground", 10.0f * gv, 1.0f);
		if (gap > 0.08f) {
			p.shake(tg, 0.5f * (float) Math.max(0.4, Math.min(1.0, 2.0 / (1.0 + dist / 500.0))), 0.6f);
		}
		// ---- the air's: the blast, the shockwave's roar as the front passes, the jolt, the long rumble after ----
		float arrive = NK_HIT + late;
		float far = far(dist);
		// (`/orbital nukesound alt`: the alternative, a slow swelling roar, at the same moments)
		String bn = blastAlt ? "blast_alt" : "blast", bf = blastAlt ? "blast_alt_far" : "blast_far";
		if (far < 1.0f) {
			p.csound(arrive - 0.02f, bn, 10.0f * (1.0f - far), 1.0f);
		}
		if (far > 0.0f) {
			// (and quieter yet the further off it is: a kilometre and a half off, about three quarters as loud)
			p.csound(arrive - 0.02f, bf, 10.0f * far * (float) Math.min(1.25 / (1.0 + dist / 2000.0), 1.0), 1.0f);
		}
		// (the gust of the front going past: violent close by, a third as loud a kilometre and more off)
		p.csound(arrive - 0.2f, "shockwave", 10.0f * shockVol(dist), 1.0f);
		p.csound(arrive + 1.5f, "rumble", 10.0f, 1.0f);
		jolt(p, arrive, (float) Math.max(0.35, Math.min(1.0, 2.4 / (1.0 + dist / 500.0))));
		// (and the front knocks the player back and up: hardest within two hundred, none past six hundred)
		p.act(arrive, new Plan.Shove(cx, gy + NK_BURST, cz, NK_KNOCK_OUT, NK_KNOCK_UP, NK_KNOCK_REACH));
		float ts = arrive + 9.0f;
		while (ts < arrive + 18.0f) {
			float s = (float) p.rng.uniform(0.05, 0.14) * fo;
			float d = (float) p.rng.uniform(0.4, 0.9);
			p.shake(ts, s, d);
			ts += (float) p.rng.uniform(0.5, 1.2);
		}
		// (debris thudding and pattering down round the player if they are near enough to be under it)
		if (dist < 700.0) {
			float near = (float) (1.0 - dist / 700.0);
			p.csound(arrive + 3.0f, "debris", 10.0f * (0.5f + 0.5f * near), 1.0f);
			if (near > 0.3f) {
				p.csound(arrive + 9.0f, "debris", 10.0f * (0.25f + 0.4f * near), 0.9f);
			}
			float td = arrive + 3.2f;
			int count = (int) (8.0f + 14.0f * near);
			for (int i = 0; i < count; i++) {
				int n = (int) (14.0f + 60.0f * near * (float) p.rng.next());
				p.at(td, "execute at @s run particle minecraft:block{block_state:\"minecraft:coarse_dirt\"} ~ ~14 ~ 18 6 18 0.6 " + n + " force @s");
				p.at(td + 0.1f, "execute at @s run particle minecraft:falling_dust{block_state:\"minecraft:sand\"} ~ ~10 ~ 16 6 16 0 " + (n * 2) + " force @s");
				td += (float) p.rng.uniform(0.25, 0.9);
			}
		}
		for (float t : new float[] {NK_HIT + 0.1f, NK_HIT + 1.5f, NK_HIT + 4.0f, NK_HIT + 8.0f}) {
			p.at(t, "execute positioned " + Plan.f1(cx) + " " + Plan.num(gy) + " " + Plan.f1(cz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + NK_KILL + "]");
		}
		// (real smoke and grit round the crater, for anyone close)
		p.at(NK_HIT + 0.1f, "particle minecraft:explosion_emitter " + Plan.f1(cx) + " " + Plan.f1(gy + 3.0) + " " + Plan.f1(cz) + " 20 6 20 0 20 force");
		p.at(NK_HIT + 0.2f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + Plan.f1(cx) + " " + Plan.f1(gy + 4.0) + " " + Plan.f1(cz) + " 40 8 40 1.0 800 force");
		for (int i = 0; i < 10; i++) {
			float t = NK_HIT + 1.0f + i * 1.6f;
			p.at(t, "particle minecraft:campfire_signal_smoke " + Plan.f1(cx) + " " + Plan.f1(gy + 1.0) + " " + Plan.f1(cz) + " 30 3 30 0.03 60 force");
		}

		if (terrain) {
			NukeLand.schedule(p, laser, geo);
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
			if (at < NK_HIT) {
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
				int k0 = jj * NK_HN / parts, k1 = (jj + 1) * NK_HN / parts;
				for (double s : PlTable.hfShelter(h, reach, k0, k1)) {
					shelter.add(s);
				}
				if (jj + 1 == parts) {
					qq.act(t, new Plan.Words(NK_HF, PlTable.hfPack(h, shelter, reach)));
				}
			});
		}
	}
}
