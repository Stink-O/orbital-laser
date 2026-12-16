package dev.orbital.convergence;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import dev.orbital.util.RustMath;

/**
 * The Convergence's plan: the Java side of convergence.rs's `convergence_plan`. The Nether breaks out of the ground under the target,
 * the Aether out of the sky over it, their columns of energy meet over the target, struggle, and end in one huge blast that leaves a
 * crater split down the middle between the two. The pass draws the columns, the rift and the rest from the table this plan sends; what
 * this plan does itself is the sounds, the camera's jolts, the knockback, the kills, the particles, and (with terrain) the land, which
 * CvWaveWork works out a stage a tick (CvPre before the blast, CvBlast with it).
 *
 * The sounds are plain `csound`s with no listener (`Plan.setListener`), as the Rust's `Act::Sound` with no position; the Rust's one
 * `Act::Data` (render.set-data of one word) is not used by this laser, and its `Act::Words` and `Act::Table` are `Plan.Words` and
 * `Plan.Table`. `/orbital tune` (crater, depth, turn, knock, jolt, islands) has no port: its defaults are used.
 */
public final class CvPlan {
	private CvPlan() {}

	/** Mobs and dropped items within KILL are killed as it strikes. */
	private static final int KILL = 200;
	/** The blast front's knockback (`Plan.Shove`): blocks a tick out from the burst and up, none past KNOCK_REACH. */
	private static final float KNOCK_OUT = 0.7f;
	private static final float KNOCK_UP = 0.5f;
	private static final float KNOCK_REACH = 450.0f;
	/** The camera jolts' and the knockback's strengths (`/orbital tune jolt`, `knock`: their defaults). */
	private static final float JOLT = 1.0f, KNOCK = 1.0f;

	/** The blast front reaching the player at `t`, `fo` as hard: a violent hit, kicked again and again, then a shudder dying away over five or six seconds. */
	static void jolt(Plan p, float t, float fo) {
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

	/** How far from a player at `me` the surge `s`'s ring starts (the meeting point at that moment). */
	private static double surgeDist(Plan p, double[] me, float s) {
		double mx = p.bx + 0.5, my = p.by + 1.0 + CvGeo.meetY((double) s), mz = p.bz + 0.5;
		return Math.sqrt(Math.pow(me[0] - mx, 2) + Math.pow(me[1] - my, 2) + Math.pow(me[2] - mz, 2));
	}

	/** When surge `s`'s ring reaches a player `dist` blocks off (its camera jolt). */
	private static float surgeFelt(float s, double dist) {
		return s + (float) Math.min(dist / CvGeo.RING_V, 4.0);
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, seed, me, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me, IntSupplier newTag,
			IntFunction<int[]> groundOf) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		int sd = RustMath.u32(shaderSeed);
		CvGeo geo = new CvGeo(sd, me, cx, cz);
		double[] burst = {cx, gy + CvGeo.BURST, cz};
		double dist = Math.sqrt((burst[0] - me[0]) * (burst[0] - me[0]) + (burst[1] - me[1]) * (burst[1] - me[1])
				+ (burst[2] - me[2]) * (burst[2] - me[2]));
		float late = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist * 0.4), 0.45f);

		// the pass's table, on the tick after it fires
		p.later(0.05f, q -> q.act(0.05f, new Plan.Table(geo.table(shaderSeed))));

		// (the land's heights along the cracks, asked of the world as it starts)
		{
			int[] columns = CvGeo.crackColumns(sd, bx, bz);
			int tag = newTag.getAsInt();
			p.later(0.1f, q -> q.act(0.1f, new Plan.Survey(tag, columns)));
			p.later(0.4f, q -> crackStep(q, tag, columns, by + 1, 0.4f, groundOf));
		}

		CvSounds.sounds(p, dist, late);
		// ---- the omen: the ground trembling at the target ----
		float ts = CvGeo.OMEN + 0.3f;
		while (ts < CvGeo.BREAK) {
			p.shake(ts, (0.06f + 0.05f * (ts / CvGeo.BREAK)) * fo, 0.5f);
			ts += (float) p.rng.uniform(0.35, 0.7);
		}
		// ---- both breaking in: a harder jolt, embers jetting up the fissures ----
		p.shake(CvGeo.BREAK, 0.35f * fo, 1.2f);
		float te = CvGeo.BREAK;
		while (te < CvGeo.HIT) {
			int n = te < CvGeo.MEET ? 30 : 60;
			p.at(te, "particle minecraft:lava " + f1(cx) + " " + f1(gy + 0.5) + " " + f1(cz) + " 18 1 18 0 " + n + " force");
			p.at(te + 0.1f, "particle minecraft:flame " + f1(cx) + " " + f1(gy + 3.0) + " " + f1(cz) + " 6 4 6 0.08 " + (n / 2) + " force");
			if (te > CvGeo.GOLD0) {
				// (gold motes drifting down out of the rift's light)
				p.at(te + 0.2f, "particle minecraft:end_rod " + f1(cx) + " " + f1(gy + 60.0) + " " + f1(cz) + " 30 20 30 0.02 " + (n / 3) + " force");
			}
			te += 0.5f;
		}
		// ---- the impact in the air: its shell jolting the player as it reaches them ----
		{
			double dm = Math.sqrt((me[0] - cx) * (me[0] - cx) + (me[1] - gy - CvGeo.MEET_Y) * (me[1] - gy - CvGeo.MEET_Y) + (me[2] - cz) * (me[2] - cz));
			float g = (float) Math.min(Math.max(1.8 / (1.0 + dm / 300.0), 0.2), 0.9) * JOLT;
			p.shake(CvGeo.MEET + (float) Math.min(dm / CvGeo.IMPACT_V, 4.0), g, 0.9f);
		}
		// ---- the clash: each surge's ring jolting the player as it reaches them ----
		for (int k = 0; k < CvGeo.SURGES.length; k++) {
			float s = CvGeo.SURGES[k];
			float t = surgeFelt(s, surgeDist(p, me, s));
			float g = (float) Math.min(Math.max(1.6 / (1.0 + dist / 250.0), 0.15), 0.7) * JOLT;
			p.shake(t, g * (0.8f + 0.2f * (float) k / 5.0f), 0.7f);
		}
		// ---- the draw: the ground shaking harder and harder into the blast ----
		ts = CvGeo.DRAW;
		while (ts < CvGeo.HIT) {
			float u = (ts - CvGeo.DRAW) / (CvGeo.HIT - CvGeo.DRAW);
			p.shake(ts, (0.15f + 0.35f * u) * fo, 0.4f);
			ts += 0.25f;
		}
		// ---- the blast: the jolt and the push as its front reaches the player ----
		float arrive = CvGeo.HIT + late;
		float jo = (float) Math.min(Math.max(2.0 / (1.0 + dist / 400.0), 0.3), 1.0) * JOLT;
		jolt(p, arrive, jo);
		// (the hit itself, on its impact frames and its sound, wherever the player stands; the front's jolt follows)
		p.shake(CvGeo.HIT, 0.6f * jo, 0.5f);
		p.act(arrive, new Plan.Shove(cx, gy, cz, KNOCK_OUT * KNOCK, KNOCK_UP * KNOCK, KNOCK_REACH));
		for (float t : new float[] {CvGeo.HIT + 0.1f, CvGeo.HIT + 1.0f, CvGeo.HIT + 3.0f, CvGeo.HIT + 6.0f}) {
			p.at(t, "execute positioned " + f1(cx) + " " + Plan.num(gy) + " " + f1(cz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + KILL + "]");
		}
		p.at(CvGeo.HIT + 0.05f, "particle minecraft:explosion_emitter " + f1(cx) + " " + f1(gy + 2.0) + " " + f1(cz) + " 12 4 12 0 12 force");
		// ---- the aftermath: ash and gold motes falling ----
		float ta = CvGeo.HIT + 2.0f;
		while (ta < CvGeo.END) {
			p.at(ta, "particle minecraft:white_ash " + f1(cx) + " " + f1(gy + 30.0) + " " + f1(cz) + " 50 25 50 0 200 force");
			p.at(ta + 0.25f, "particle minecraft:end_rod " + f1(cx) + " " + f1(gy + 70.0) + " " + f1(cz) + " 40 30 40 0.01 30 force");
			ta += 0.5f;
		}

		if (terrain) {
			// ---- loose ground lifting toward the rift in the clash (real blocks, falling back) ----
			for (int k = 0; k < 36; k++) {
				float t = CvGeo.MEET + 0.5f + 9.0f * (float) k / 36.0f;
				double a = p.rng.uniform(0.0, CvGeo.TAU);
				double r = p.rng.uniform(15.0, 70.0);
				int x = (int) Math.floor(cx + Math.cos(a) * r), z = (int) Math.floor(cz + Math.sin(a) * r);
				double vy = p.rng.uniform(0.7, 1.1);
				String blk = CvLandShape.side(geo.seam, Math.cos(a), Math.sin(a))[0] == 0.0 ? "minecraft:netherrack" : "minecraft:calcite";
				p.at(t, Plan.surf(x, z, "summon minecraft:falling_block ~ ~0.2 ~ {BlockState:" + Plan.fallingState(blk)
						+ ",Time:1,DropItem:0b,CancelDrop:1b,Motion:[0d," + RustMath.fmt(vy, 2) + "d,0d]}"));
			}
			List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, (double) CvLand.READ + 4.0);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			// the land's work, one chain of stages from as it starts: the land before the blast, then the blast's changes going in from the
			// middle out with the wave
			CvLandShape shape = new CvLandShape(cx, cz, new double[] {CvLandShape.TAU * RustMath.mh(1, sd, 0xc1),
					CvLandShape.TAU * RustMath.mh(2, sd, 0xc1), CvLandShape.TAU * RustMath.mh(3, sd, 0xc1)}, sd, geo.seam);
			int by1 = by + 1;
			p.later(0.1f, q -> {
				CvWaveWork work = new CvWaveWork(shape, by1, geo);
				q.later(0.15f, q2 -> CvWaveWork.work(q2, work, 0.15f));
			});
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	private static String f1(double v) {
		return RustMath.fmt(v, 1);
	}

	/**
	 * The land's heights along the cracks into the table once the world has answered (asked again till the blast): the words from CRH, 1.0
	 * then the height over the target's ground of each column read, clamped to 24 either way.
	 */
	private static void crackStep(Plan q, int tag, int[] columns, int gy, float at, IntFunction<int[]> groundOf) {
		int[] g = groundOf.apply(tag);
		if (g == null) {
			if (at < CvGeo.HIT) {
				q.later(at + 0.2f, qq -> crackStep(qq, tag, columns, gy, at + 0.2f, groundOf));
			}
			return;
		}
		int n = columns.length / 2;
		int[] w = new int[1 + n];
		w[0] = Float.floatToRawIntBits(1.0f);
		for (int i = 0; i < n; i++) {
			float h = g[i] == Integer.MIN_VALUE ? 0.0f : (float) Math.min(Math.max(g[i] - gy, -24), 24);
			w[1 + i] = Float.floatToRawIntBits(h);
		}
		q.act(at, new Plan.Words(CvGeo.CRH, w));
	}
}
