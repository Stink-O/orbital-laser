package dev.orbital.rod;

import static dev.orbital.rod.RdGeo.RD_GROUND_V;
import static dev.orbital.rod.RdGeo.RD_HISS;
import static dev.orbital.rod.RdGeo.RD_HIT;
import static dev.orbital.rod.RdTable.RD_DB;
import static dev.orbital.rod.RdTable.RD_HF;
import static dev.orbital.rod.RdTable.RD_HN;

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
 * The Rod from God's plan: the Java side of rod.rs's `rod_plan` (everything but its land, which is RodLand's). A tungsten rod
 * comes plumb out of the sky onto the target; the pass draws all of it from the table this plan sends. What this plan does itself is
 * the sounds, the camera's jolts, the knockback, the debris round the player, the kills and the particles, and the table and the
 * land heightfield the pass reads.
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`): the Rust plays them in the player's ears
 * (`Act::Sound` with no position) at the time the plan gives, already late by how far the impact is (the speed of sound, 343 blocks
 * a second, from the impact over the ground). The one with a position, the rod humming as it cools, is a `playsound` at that point.
 */
public final class RodPlan {
	private RodPlan() {}

	/** Mobs and dropped items within RD_KILL are killed as it strikes. */
	private static final int RD_KILL = 200;
	/** The front's knockback close in (`Plan.Shove`): blocks a tick out from the impact and up, and past how far none. */
	private static final float RD_KNOCK_OUT = 0.65f;
	private static final float RD_KNOCK_UP = 0.5f;
	private static final float RD_KNOCK_REACH = 450.0f;

	/**
	 * The shockwave's jolt reaching the player at `t`, `fo` as hard: a violent, sharp hit (the camera at the game's hardest for a second
	 * and a half, kicked again and again), then a shudder dying away over five or six seconds (rd_jolt).
	 */
	public static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 1.8f);
		for (int n = 0; n < 12; n++) {
			float u = n / 12.0f;
			p.shake(t + 0.05f + 0.08f * n, (1.0f - 0.4f * u) * fo, 0.2f);
		}
		p.shake(t + 0.3f, 0.65f * fo, 6.0f);
		float ts = t + 1.2f;
		while (ts < t + 6.0f) {
			float u = (ts - t - 1.2f) / 4.8f;
			p.shake(ts, (0.6f * (float) StrictMath.pow(1.0f - u, 1.4f) + 0.08f) * fo, 0.28f);
			ts += 0.13f + 0.1f * u;
		}
	}

	/** How much of the blast is heard as the far one (`blast_far`), `dist` blocks off: none within 250, all of it past 800. */
	public static float far(double dist) {
		double u = Math.max(0.0, Math.min(1.0, (dist - 250.0) / 550.0));
		return (float) (u * u * (3.0 - 2.0 * u));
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
		RdGeo geo = new RdGeo(shaderSeed, rel);
		// (heard from the impact, over the ground)
		double dist = Math.sqrt((cx - me[0]) * (cx - me[0]) + (gy - me[1]) * (gy - me[1]) + (cz - me[2]) * (cz - me[2]));
		float late = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist * 0.4), 0.45f);

		// the pass's table, on the tick after it fires
		{
			p.later(0.05f, q -> {
				q.act(0.05f, new Plan.Table(RdTable.table(shaderSeed, rel)));
				q.act(0.05f, new Plan.Words(RD_DB, RdTable.debrisWords(RustMath.u32(shaderSeed))));
			});
		}
		// (and the land's shape round it, asked of the world as it starts, the heightfield on a later tick)
		{
			double reach = RdTable.hfReach(Math.hypot(rel[0], rel[2]));
			int[] xz = PlTable.hfColumns(bx, bz, reach);
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			p.later(0.4f, q -> hfStep(q, tag, xz, reach, by + 1, 0.4f, groundOf));
		}

		// ---- the fall: silent, but for a faint hiss right at the end, cut dead on the impact ----
		p.csound(RD_HIT - RD_HISS, "hiss", 10.0f, 1.0f);
		// ---- the impact: the flash is silent; the ground's answer first, felt more than heard ----
		float tg = RD_HIT + (float) (dist / RD_GROUND_V);
		float gap = RD_HIT + late - tg;
		float gv = (float) (Math.max(0.35, Math.min(1.0, 1.0 / (1.0 + dist / 1200.0)))
				* StrictMath.pow(Math.max(0.3, Math.min(1.0, (double) (gap - 0.05f) / 0.9)), 1.2));
		p.csound(tg - 0.02f, "ground", 10.0f * gv, 1.0f);
		if (gap > 0.08f) {
			p.shake(tg, 0.45f * (float) Math.max(0.35, Math.min(1.0, 2.0 / (1.0 + dist / 400.0))), 0.5f);
		}
		// ---- the air's: the crack-boom, the jolt and the push as the front passes, the rumble after ----
		float arrive = RD_HIT + late;
		float far = far(dist);
		if (far < 1.0f) {
			p.csound(arrive - 0.02f, "blast", 10.0f * (1.0f - far), 1.0f);
		}
		if (far > 0.0f) {
			p.csound(arrive - 0.02f, "blast_far", 10.0f * far * (float) Math.min(1.25 / (1.0 + dist / 2000.0), 1.0), 1.0f);
		}
		p.csound(arrive + 1.0f, "rumble", 10.0f, 1.0f);
		// (the rod left standing in the crater humming as it cools: heard round it, where it stands, not in the ears; `block @s` at a
		// point is sent as a sound packet (StrikeViewers.followingSound) and fades over the sound's own 160 blocks, as Horizon's: through the
		// `playsound` command, as `@a`, nobody more than 16 blocks from that point, 20 under the ground, was sent it at all)
		p.at(arrive + 1.0f, "playsound " + laser.sound("hum") + " block @s " + Plan.num(cx) + " " + Plan.num(gy - 20.0) + " " + Plan.num(cz)
				+ " 1 1.00");
		jolt(p, arrive, (float) Math.max(0.3, Math.min(1.0, 2.0 / (1.0 + dist / 400.0))));
		p.act(arrive, new Plan.Shove(cx, gy, cz, RD_KNOCK_OUT, RD_KNOCK_UP, RD_KNOCK_REACH));
		float ts = arrive + 6.0f;
		while (ts < arrive + 12.0f) {
			float s = (float) p.rng.uniform(0.04, 0.11) * fo;
			float d = (float) p.rng.uniform(0.4, 0.9);
			p.shake(ts, s, d);
			ts += (float) p.rng.uniform(0.5, 1.2);
		}
		// (debris thudding and pattering down round the player if they are near enough to be under it)
		if (dist < 500.0) {
			float near = (float) (1.0 - dist / 500.0);
			p.csound(arrive + 2.5f, "debris", 10.0f * (0.5f + 0.5f * near), 1.0f);
			if (near > 0.3f) {
				p.csound(arrive + 7.0f, "debris", 10.0f * (0.25f + 0.4f * near), 0.9f);
			}
			float td = arrive + 2.7f;
			int count = (int) (6.0f + 12.0f * near);
			for (int i = 0; i < count; i++) {
				int n = (int) (12.0f + 50.0f * near * (float) p.rng.next());
				p.at(td, "execute at @s run particle minecraft:block{block_state:\"minecraft:cobblestone\"} ~ ~14 ~ 16 6 16 0.6 " + n + " force @s");
				p.at(td + 0.1f, "execute at @s run particle minecraft:falling_dust{block_state:\"minecraft:gravel\"} ~ ~10 ~ 14 6 14 0 " + (n * 2) + " force @s");
				td += (float) p.rng.uniform(0.25, 0.9);
			}
		}
		for (float t : new float[] {RD_HIT + 0.1f, RD_HIT + 1.0f, RD_HIT + 3.0f, RD_HIT + 6.0f}) {
			p.at(t, "execute positioned " + Plan.f1(cx) + " " + Plan.num(gy) + " " + Plan.f1(cz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + RD_KILL + "]");
		}
		// (real dust and grit round the crater, for anyone close)
		p.at(RD_HIT + 0.05f, "particle minecraft:explosion_emitter " + Plan.f1(cx) + " " + Plan.f1(gy + 2.0) + " " + Plan.f1(cz) + " 12 4 12 0 12 force");
		p.at(RD_HIT + 0.1f, "particle minecraft:block{block_state:\"minecraft:stone\"} " + Plan.f1(cx) + " " + Plan.f1(gy + 4.0) + " " + Plan.f1(cz) + " 25 10 25 1.2 800 force");
		for (int i = 0; i < 8; i++) {
			float t = RD_HIT + 1.0f + i * 1.5f;
			p.at(t, "particle minecraft:campfire_signal_smoke " + Plan.f1(cx) + " " + Plan.f1(gy + 1.0) + " " + Plan.f1(cz) + " 25 3 25 0.03 50 force");
		}

		if (terrain) {
			RodLand.schedule(p, laser, geo);
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/**
	 * The heightfield, once the world has answered (asking again a little later until it has, while there is time): its ground
	 * on one stage, its shelter on three more (each well under a tick's fuel), then sent.
	 */
	private static void hfStep(Plan q, int tag, int[] xz, double reach, int gy, float at, IntFunction<int[]> groundOf) {
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (at < RD_HIT) {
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
				int k0 = jj * RD_HN / parts, k1 = (jj + 1) * RD_HN / parts;
				for (double s : PlTable.hfShelter(h, reach, k0, k1)) {
					shelter.add(s);
				}
				if (jj + 1 == parts) {
					qq.act(t, new Plan.Words(RD_HF, PlTable.hfPack(h, shelter, reach)));
				}
			});
		}
	}
}
