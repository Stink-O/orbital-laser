package dev.orbital.sixstars;

import static dev.orbital.sixstars.SsGeo.SS_DB;
import static dev.orbital.sixstars.SsGeo.SS_DROP;
import static dev.orbital.sixstars.SsGeo.SS_HF;
import static dev.orbital.sixstars.SsGeo.SS_HIT;
import static dev.orbital.sixstars.SsGeo.SS_HN;
import static dev.orbital.sixstars.SsGeo.SS_PEEL;
import static dev.orbital.sixstars.SsGeo.SS_STARS;
import static dev.orbital.sixstars.SsGeo.SS_STATION;
import static dev.orbital.util.RustMath.mh;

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
 * The Six Stars' plan: the Java side of sixstars.rs's `sixstars_plan`. A wanted level climbs to six stars on the screen, the last
 * one tears out of it, hangs over the target as a star of white blocks and falls on it. The pass draws all of that from the table
 * this plan sends; the plan itself does the sounds, the camera's jolts, the knockback, the kills and the particles, the table and the
 * land's heightfield, and with the terrain on the land (the star burnt into it: SsWork and the rest of this package).
 *
 * The sounds are plain `csound`s with no listener set: the Rust plays them in the player's ears (`Act::Sound` with no position) at the
 * time the plan gives, the blast already late by how far the impact is (343 blocks a second), the ground's blow by the rock's 5000.
 */
public final class SixStarsPlan {
	private SixStarsPlan() {}

	/** Mobs and dropped items within SS_KILL are killed as it strikes. */
	private static final int SS_KILL = 260;
	/** The front's knockback close in (`Plan.Shove`). */
	private static final float SS_KNOCK_OUT = 0.75f;
	private static final float SS_KNOCK_UP = 0.55f;
	private static final float SS_KNOCK_REACH = 500.0f;
	/** How fast the shock goes through the ground to the player (blocks a second). */
	private static final double SS_ROCK_V = 5000.0;
	/** The pop of the star tearing out of the screen lands on SS_PEEL: its file starts this long before; how loud it plays. */
	private static final float SS_POP_LEAD = 0.04f;
	private static final float SS_POP_VOL = 0.45f;
	/** When the star's flight sound starts, and the far sirens. */
	private static final float SS_FLIGHT = 8.25f;
	private static final float SS_SIRENS = 1.2f;
	/** The land read reaches SS_READ round the target (the forceloads a little past it). */
	static final int SS_READ = SsLand.READ;

	/** The blast's jolt reaching the player at `t`, `fo` as hard (rod.rs's rd_jolt, a little longer). */
	static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 2.0f);
		for (int n = 0; n < 12; n++) {
			float u = (float) n / 12.0f;
			p.shake(t + 0.05f + 0.09f * (float) n, (1.0f - 0.4f * u) * fo, 0.2f);
		}
		p.shake(t + 0.3f, 0.7f * fo, 6.5f);
		float ts = t + 1.2f;
		while (ts < t + 7.0f) {
			float u = (ts - t - 1.2f) / 5.8f;
			p.shake(ts, (0.6f * (float) StrictMath.pow(1.0f - u, 1.4f) + 0.08f) * fo, 0.28f);
			ts += 0.13f + 0.1f * u;
		}
	}

	/** How much of the blast is heard through each tier, `dist` blocks off: near alone to 500, near to mid to 800, mid to far to 1,400. */
	static float[] tiers(double dist) {
		double m = RustMath.smooth01((dist - 500.0) / 300.0);
		double f = RustMath.smooth01((dist - 800.0) / 600.0);
		float mf = (float) m, ff = (float) f;
		return new float[] {1.0f - mf, mf * (1.0f - ff), ff};
	}

	/** One of its sounds at `v` (over 1: more voices of the same file). */
	static void play(Plan p, float t, String role, float v) {
		float left = v;
		while (left > 0.004f) {
			p.csound(t, role, 10.0f * Math.min(left, 1.0f), 1.0f);
			left -= 1.0f;
		}
	}

	/** The sounds (tools/sounds_sixstars.py builds them): the climb, each star's beat, the sirens, the peel, the fall, the blast in tiers. */
	static void sounds(Plan p, float late, double dist) {
		play(p, 0.0f, "climb", 1.0f);
		for (int k = 0; k < SS_STARS.length; k++) {
			play(p, SS_STARS[k], "star" + (k + 1), 1.0f);
		}
		play(p, SS_SIRENS, "sirens", 1.0f);
		play(p, SS_PEEL - SS_POP_LEAD, "peel", SS_POP_VOL);
		play(p, SS_FLIGHT, "flight", 1.0f);
		play(p, SS_STATION, "fall", 1.2f);
		float tg = SS_HIT + (float) (dist / SS_ROCK_V) - 0.03f;
		play(p, tg, "ground", (float) Math.max(0.4, Math.min(1.0, 1.0 / (1.0 + dist / 1500.0))));
		float arrive = SS_HIT + late;
		float[] w = tiers(dist);
		String[] names = {"blast_near", "blast_mid", "blast_far"};
		for (int k = 0; k < 3; k++) {
			if (w[k] > 0.01f) {
				play(p, arrive - 0.02f, names[k], 1.5f * w[k]);
			}
		}
		play(p, arrive, "plough", 0.7f * (float) Math.max(0.35, Math.min(1.0, 1.0 / (1.0 + dist / 900.0))));
		play(p, SS_HIT + 1.0f + late, "after", 1.0f);
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, seed, me, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me,
			IntSupplier newTag, IntFunction<int[]> groundOf) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		double[] rel = {me[0] - cx, me[1] - gy, me[2] - cz};
		SsGeo geo = new SsGeo(shaderSeed, rel);
		// (strike.rs's sound_from: heard from the impact on the target's ground)
		double dist = Math.sqrt((cx - me[0]) * (cx - me[0]) + (gy - me[1]) * (gy - me[1]) + (cz - me[2]) * (cz - me[2]));
		float late = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist * 0.4), 0.45f);

		// the pass's table, on the tick after it fires
		p.later(0.05f, q -> {
			q.act(0.05f, new Plan.Table(SsGeo.table(shaderSeed, rel)));
			q.act(0.05f, new Plan.Words(SS_DB, SsGeo.debrisWords(RustMath.u32(shaderSeed))));
		});
		// (and the land's shape round it, asked as it starts, the heightfield on a later tick)
		{
			double reach = SsGeo.hfReach(Math.hypot(rel[0], rel[2]));
			int[] xz = SsGeo.hfColumns(bx, bz, reach);
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			p.later(0.4f, q -> hfStep(q, tag, xz, reach, by + 1, 0.4f, groundOf));
		}

		sounds(p, late, dist);
		// ---- the climb: each star's beat felt; the peel's tug; the fall's rumble building ----
		for (int k = 0; k < SS_STARS.length; k++) {
			p.shake(SS_STARS[k], 0.12f + 0.035f * (float) k, 0.45f);
		}
		// (the star snapping out of its slot: a short, sharp kick on the whump)
		p.shake(SS_PEEL, 0.42f, 0.32f);
		float ts = SS_DROP + 1.5f;
		while (ts < SS_HIT - 0.1f) {
			float u = (ts - SS_DROP) / (SS_HIT - SS_DROP);
			p.shake(ts, 0.05f + 0.25f * u * u, 0.35f);
			ts += 0.3f;
		}
		// ---- the impact: through the ground first, then the air: the jolt and the push as the front passes ----
		float tg = SS_HIT + (float) (dist / SS_ROCK_V);
		if (late > tg - SS_HIT + 0.08f) {
			p.shake(tg, 0.45f * (float) Math.max(0.35, Math.min(1.0, 2.0 / (1.0 + dist / 400.0))), 0.5f);
		}
		float arrive = SS_HIT + late;
		jolt(p, arrive, (float) Math.max(0.3, Math.min(1.0, 2.0 / (1.0 + dist / 450.0))));
		p.act(arrive, new Plan.Shove(cx, gy, cz, SS_KNOCK_OUT, SS_KNOCK_UP, SS_KNOCK_REACH));
		ts = arrive + 7.0f;
		while (ts < arrive + 14.0f) {
			float s = (float) p.rng.uniform(0.04, 0.1) * fo;
			float d = (float) p.rng.uniform(0.4, 0.9);
			p.shake(ts, s, d);
			ts += (float) p.rng.uniform(0.5, 1.2);
		}
		for (float t : new float[] {SS_HIT + 0.1f, SS_HIT + 1.0f, SS_HIT + 3.0f, SS_HIT + 6.0f}) {
			p.at(t, "execute positioned " + Plan.f1(cx) + " " + Plan.num(gy) + " " + Plan.f1(cz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + SS_KILL + "]");
		}
		p.at(SS_HIT + 0.05f, "particle minecraft:explosion_emitter " + Plan.f1(cx) + " " + Plan.f1(gy + 3.0) + " " + Plan.f1(cz) + " 20 5 20 0 16 force");
		p.at(SS_HIT + 0.1f, "particle minecraft:block{block_state:\"minecraft:blackstone\"} " + Plan.f1(cx) + " " + Plan.f1(gy + 4.0) + " " + Plan.f1(cz)
				+ " 40 10 40 1.2 900 force");
		for (int i = 0; i < 10; i++) {
			float t = SS_HIT + 1.0f + (float) i * 1.6f;
			p.at(t, "particle minecraft:campfire_signal_smoke " + Plan.f1(cx) + " " + Plan.f1(gy + 1.0) + " " + Plan.f1(cz) + " 40 3 40 0.03 60 force");
		}

		if (terrain) {
			List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, (double) SS_READ + 4.0);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			int sd = geo.seed;
			SsShape shape = new SsShape(cx, cz, geo.yaw, new double[] {SsShape.TAU * mh(1, sd, 0xc1), SsShape.TAU * mh(2, sd, 0xc1),
				SsShape.TAU * mh(3, sd, 0xc1)}, sd);
			int by1 = by + 1;
			// (its state made on a stage of its own, not as it fires: the land's square of columns is some megabytes)
			p.later(0.15f, q -> {
				SsWork work = new SsWork(shape, by1);
				q.later(0.2f, q2 -> SsWork.work(q2, work, 0.2f));
			});
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The heightfield, once the world has answered (asking again a little later until it has): its ground, its shelter on three more stages. */
	private static void hfStep(Plan q, int tag, int[] xz, double reach, int gy, float at, IntFunction<int[]> groundOf) {
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (at < SS_HIT) {
				q.later(at + 0.2f, qq -> hfStep(qq, tag, xz, reach, gy, at + 0.2f, groundOf));
			}
			return;
		}
		// (the ground plus the water over it, which is what the survey gives)
		Double[] heights = new Double[g.length];
		for (int i = 0; i < g.length; i++) {
			heights[i] = g[i] == Integer.MIN_VALUE ? null : Double.valueOf((double) (g[i] - gy));
		}
		double[] h = PlTable.hfGround(heights);
		int parts = 3;
		List<Double> shelter = new ArrayList<>();
		for (int j = 0; j < parts; j++) {
			final int jj = j;
			float t = at + 0.05f * (float) (j + 1);
			q.later(t, qq -> {
				int k0 = jj * SS_HN / parts, k1 = (jj + 1) * SS_HN / parts;
				for (double s : SsGeo.hfShelter(h, reach, k0, k1)) {
					shelter.add(s);
				}
				if (jj + 1 == parts) {
					qq.act(t, new Plan.Words(SS_HF, SsGeo.hfPack(h, shelter, reach)));
				}
			});
		}
	}
}
