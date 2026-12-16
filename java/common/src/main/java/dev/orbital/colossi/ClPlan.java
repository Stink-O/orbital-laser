package dev.orbital.colossi;

import static dev.orbital.colossi.ClGeo.BURST;
import static dev.orbital.colossi.ClGeo.BURST_STEP;
import static dev.orbital.colossi.ClGeo.BURY;
import static dev.orbital.colossi.ClGeo.CHARGE;
import static dev.orbital.colossi.ClGeo.CL_HIT;
import static dev.orbital.colossi.ClGeo.CL_LEN;
import static dev.orbital.colossi.ClGeo.KILL_R;
import static dev.orbital.colossi.ClGeo.REC;
import static dev.orbital.colossi.ClGeo.REC0;
import static dev.orbital.colossi.ClGeo.SLAM2;
import static dev.orbital.colossi.ClGeo.T_BEAM0;
import static dev.orbital.colossi.ClGeo.T_RISE0;
import static dev.orbital.colossi.ClGeo.T_RISE_STEP;
import static dev.orbital.colossi.ClGeo.T_SWEEP0;
import static dev.orbital.colossi.ClGeo.T_SWEEP_STEP;
import static dev.orbital.colossi.ClUtil.hash;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.colossi.ClData.Statue;
import dev.orbital.colossi.ClUtil.Meter;
import dev.orbital.world.Columns;
import java.math.BigDecimal;
import java.util.List;
import dev.orbital.util.SoundMath;
import dev.orbital.util.RustMath;

/**
 * The Colossi's plan (strike/colossi.rs's `colossi_plan`): five stone giants rise out of the earth in a ring 300 out round the
 * target, each slams a hammer into the ground in front of it, one after another, then all five at once; the green cracks their blows
 * opened run to the middle, meet there and it all goes up; the giants are left broken, kneeling, and converted into blocks.
 *
 * The pass (colossi.fsh, from the Rust's colossi.wgsl) draws the giants from the table this plan sends (the packed meshes, then a
 * record a giant); what this plan does itself is the sounds, the camera's jolts and the land: the land torn up round each giant as it
 * rises (`ClLand`), the crater and the blast field (`ClCrater`), the hammers' wrecks (`ClWreck`) and the statues (`placeStatue`).
 *
 * The Rust's positioned sounds (`Act::Sound` with a point) are `playsound EVENT block @s X Y Z VOLUME PITCH`, which the strike plays
 * at that point with the sound's own attenuation (StrikeViewers.followingSound).
 */
public final class ClPlan {
	private ClPlan() {}


	static float statueReadAt(int g) {
		return 21.6f + 0.3f * (float) g;
	}

	static final float STATUE_STEP = 0.1f;
	static final long STATUE_STAGE = 2_500_000L;

	/** A statue's blocks, a chunk column's at a time, one edit each (colossi.rs's `place_statue`). */
	static void placeStatue(Plan q, int bx, int bz, int g, int gy, ClData.Cols cols, int k0, float at) {
		Statue st = ClData.statues().get(g);
		int[] o = ClGeo.corner(bx, bz, g, st);
		int ox = o[0] + st.pshift[0], oz = o[1] + st.pshift[2], oy = gy + st.pshift[1];
		int xs = st.pgrid[0];
		long start = Meter.spent();
		int k = k0;
		while (k < cols.groups().length) {
			int a = cols.groups()[k][0], z = cols.groups()[k][1];
			Blocks b = ClUtil.clearBlocks();
			int i = a;
			while (i < z) {
				int col = cols.col()[i], y = cols.y()[i] & 0xFFFF, id = cols.id()[i] & 0xFF;
				int j = i + 1;
				while (j < z && cols.col()[j] == col && (cols.y()[j] & 0xFFFF) == (cols.y()[j - 1] & 0xFFFF) + 1 && (cols.id()[j] & 0xFF) == id) {
					j++;
				}
				ClUtil.run(b, ox + col % xs, oz + col / xs, oy + y, oy + (cols.y()[j - 1] & 0xFFFF), st.palette[id]);
				i = j;
			}
			Meter.spend(20L * (z - a));
			if (!b.runs.isEmpty()) {
				q.act(ClWreck.STATUE_AT + STATUE_STEP * (float) g, new Plan.Edit(b));
			}
			k++;
			if (Meter.spent() - start > STATUE_STAGE && k < cols.groups().length) {
				int kk = k;
				ClUtil.soon(q, at + 0.05f, p -> placeStatue(p, bx, bz, g, gy, cols, kk, at + 0.05f));
				return;
			}
		}
	}

	/** The ground under each giant and its blow, from the survey: written into the table (colossi.rs's `survey`). */
	static void survey(Plan q, int tag, int[] xz, int bx, int by, int bz, int[] grounds, float at, int tries) {
		survey(q, tag, xz, bx, by, bz, grounds, new boolean[5], true, at, tries);
	}

	/**
	 * The survey's answer taken in. A giant whose middle column was not loaded yet (Java loads the forceloaded chunks slower
	 * than Horizon) keeps the target's height for now and is asked again, every half second, until its chunk answers or its
	 * statue is about to go in (statueReadAt): read once, a good share of the statues stood at the target's height, floating
	 * over lower ground. `known`: the giants whose ground is in; `first`: the first answer (every giant written, known or not).
	 */
	private static void survey(Plan q, int tag, int[] xz, int bx, int by, int bz, int[] grounds, boolean[] known, boolean first,
			float at, int tries) {
		int[] gs = Columns.ground(tag);
		if (gs == null && tries < 40) {
			ClUtil.soon(q, at + 0.1f, p -> survey(p, tag, xz, bx, by, bz, grounds, known, first, at + 0.1f, tries + 1));
			return;
		}
		boolean missing = false;
		for (int g = 0; g < 5; g++) {
			Integer h = groundAt(gs, 2 * g);
			if (h == null && (known[g] || !first)) {
				missing |= !known[g];
				continue;
			}
			int y = h != null ? h : by + 1;
			known[g] = h != null;
			missing |= h == null;
			grounds[g] = y;
			q.act(at, new Plan.Words(REC0 + REC * g + 5, new int[] {Float.floatToRawIntBits((float) (y - BURY))}));
			Integer sh = groundAt(gs, 2 * g + 1);
			int sy = sh != null ? sh : y;
			q.act(at, new Plan.Words(REC0 + REC * g + 45, new int[] {Float.floatToRawIntBits((float) sy)}));
		}
		float next = at + 0.5f;
		if (missing && next < statueReadAt(0) - 0.3f) {
			int again = Columns.newTag();
			q.act(at, new Plan.Survey(again, xz));
			ClUtil.soon(q, next, p -> survey(p, again, xz, bx, by, bz, grounds, known, false, next, 0));
		}
	}

	private static Integer groundAt(int[] gs, int i) {
		if (gs == null || i >= gs.length || gs[i] == Integer.MIN_VALUE) {
			return null;
		}
		return gs[i];
	}

	/** A number as Rust holds an f32 (its exact value), so the sound's volume and pitch print as the Rust's do. */
	private static String exact(float v) {
		return new BigDecimal(v).toPlainString();
	}

	/** A sound at a place, heard there (the Rust's Act::Sound with a point). */
	private static void sound(Plan p, float t, String event, double[] at, float vol, float pitch) {
		p.at(t, "playsound " + event + " block @s " + Plan.num(at[0]) + " " + Plan.num(at[1]) + " " + Plan.num(at[2]) + " " + exact(Math.min(vol, 1.0f)) + " " + exact(pitch));
	}

	/** colossi.rs's `placed`: from where it is, late by the distance. */
	private static void placed(Plan p, float t, String role, double[] at, double[] me, float vol, float pitch) {
		if (vol > 0.003f) {
			float late = (float) SoundMath.soundFrom(at, me)[0];
			sound(p, t + late, p.laser.sound(role), at, vol, pitch);
		}
	}

	/** colossi.rs's `now`: from where it is, heard with the picture. */
	private static void now(Plan p, float t, String role, double[] at, float vol, float pitch) {
		if (vol > 0.003f) {
			sound(p, t, p.laser.sound(role), at, vol, pitch);
		}
	}

	private static float farMix(double d) {
		double u = RustMath.clamp((d - 250.0) / 550.0, 0.0, 1.0);
		return (float) (u * u * (3.0 - 2.0 * u));
	}

	static final double CS_GROUND_V = 5.0 * 343.0;
	static final float CS_QUAKE_LEAD = 0.05f;
	static final float CS_STAMP_LEAD = 0.05f;
	static final float CS_HEAVE_AHEAD = 3.4f;
	static final float CS_HEAVE_CATCH = 2.32f;
	static final float[] CS_SLAM_PITCH = {1.04f, 1.0f, 0.97f, 0.93f, 1.01f};
	static final float CS_KNEE_F = 0.74f;
	static final float CS_KNEE_LEAD = 0.9f;
	static final float CS_KNEE_VOL = 0.3f;
	static final float CS_SLAM_LEAD = 1.25f;
	static final float CS_SLAM2_LEAD = 0.05f;
	static final float CS_SLAM_VOL = 0.65f;
	static final float CS_MOVE_VOL = 0.75f;
	static final float CS_SLAM2_VOL = 0.85f;
	static final float CS_BLAST_LEAD = 0.02f;
	static final float CS_GROUND_LEAD = 0.02f;
	static final float CS_RUMBLE_AFTER = 1.0f;
	static final float CS_BURST_LEAD = 0.03f;
	static final float CS_BURST_VOL = 0.3f;

	/** The Colossi. */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float shaderSeed, double[] me) {
		long seed = ((long) bx * 73_856_093L) ^ ((long) bz * 19_349_663L) ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double[] centre = {bx + 0.5, by + 1.0, bz + 0.5};
		double dist = SoundMath.soundFrom(centre, me)[1];
		float fo = SoundMath.falloff(dist);
		List<Statue> sts = ClData.statues();

		// ---- the pass's table: the meshes and the five giants (their ground a moment later, from the survey) ----
		ClUtil.later(p, 0.04f, q -> q.act(0.05f, new Plan.Table(ClGeo.tableWords(bx, by, bz, new int[] {by + 1, by + 1, by + 1, by + 1, by + 1}))));
		int[] grounds = {by + 1, by + 1, by + 1, by + 1, by + 1};
		{
			int tag = Columns.newTag();
			int[] xz = new int[20];
			for (int g = 0; g < 5; g++) {
				int[] m = ClGeo.middle(bx, bz, g, sts.get(g));
				int[] s = ClGeo.slamColumn(bx, bz, g, sts.get(g));
				xz[4 * g] = m[0];
				xz[4 * g + 1] = m[1];
				xz[4 * g + 2] = s[0];
				xz[4 * g + 3] = s[1];
			}
			ClUtil.later(p, 0.1f, q -> q.act(0.1f, new Plan.Survey(tag, xz)));
			ClUtil.soon(p, 0.5f, q -> survey(q, tag, xz, bx, by, bz, grounds, 0.5f, 0));
		}

		// ---- sounds and the camera ----
		for (int i = 0; i < 9; i++) {
			p.shake(0.3f + (float) i * 0.85f, 0.05f * Math.max(fo, 0.4f), 1.2f);
		}
		double gy = centre[1];
		java.util.function.BiFunction<Integer, Double, double[]> giant = (g, up) -> {
			int[] m = ClGeo.middle(bx, bz, g, sts.get(g));
			return new double[] {m[0] + 0.5, gy + up, m[1] + 0.5};
		};
		java.util.function.IntFunction<double[]> slamAt = g -> {
			double[] s = ClGeo.slamPoint(bx, bz, g, sts.get(g));
			return new double[] {centre[0] + s[0], gy, centre[2] + s[1]};
		};
		int s3 = Integer.remainderUnsigned((int) seed, 3);
		int deal = (int) (hash(bx, bz, 41) * 5.0f);
		double nearG = Double.MAX_VALUE;
		for (int g = 0; g < 5; g++) {
			nearG = Math.min(nearG, SoundMath.soundFrom(giant.apply(g, 0.0), me)[1]);
		}
		p.csound(T_RISE0 + (float) (nearG / CS_GROUND_V) - CS_QUAKE_LEAD, "quake", 10.0f, 1.0f);
		for (int g = 0; g < 5; g++) {
			int k = take(g, s3);
			placed(p, T_RISE0 + T_RISE_STEP * (float) g, "rise" + k, giant.apply(g, 0.0), me, 0.75f, takePitch(g, s3));
		}
		for (int g = 0; g < 5; g++) {
			float ti = ClGeo.slam1(g);
			int k = take(g, s3);
			float pitch = takePitch(g, s3);
			double[] sp = slamAt.apply(g);
			float fm = farMix(SoundMath.soundFrom(sp, me)[1]);
			float[] ld = ClGeo.leads(bx, bz, g);
			int c = (g + deal) % 5 + 1;
			float spP = CS_SLAM_PITCH[(g + deal) % 5] * (0.985f + 0.03f * hash(g, 11, s3));
			float hp = pitch / (float) Math.sqrt(ld[0]);
			now(p, ti - CS_HEAVE_CATCH * ld[0] - (CS_HEAVE_AHEAD - CS_HEAVE_CATCH) / hp, "heave" + k, giant.apply(g, 150.0), CS_MOVE_VOL, hp);
			now(p, ti - CS_SLAM_LEAD / spP, "slam" + c, sp, CS_SLAM_VOL * (1.0f - fm), spP);
			now(p, ti - CS_SLAM_LEAD / spP, "slam_far" + c, sp, CS_SLAM_VOL * fm, spP);
			now(p, ti - 3.2f * ld[0] - CS_STAMP_LEAD / pitch, "stamp" + k, giant.apply(g, 0.0), CS_MOVE_VOL, pitch);
			p.shake(ti - 3.2f * ld[0], 0.22f * Math.max(fo, 0.3f), 0.7f);
			p.shake(ti, 0.55f * Math.max(fo, 0.3f), 1.1f);
		}
		for (int g = 0; g < 5; g++) {
			int k = take(g + 1, s3);
			float pitch = takePitch(g + 1, s3);
			double[] sp = slamAt.apply(g);
			float fm = farMix(SoundMath.soundFrom(sp, me)[1]);
			float[] ld = ClGeo.leads(bx, bz, g);
			float t2 = ClGeo.slam2(bx, bz, g);
			int c = (g + deal) % 5 + 1;
			float spP = CS_SLAM_PITCH[(g + deal) % 5] * (0.985f + 0.03f * hash(g, 11, s3));
			float hp = pitch / (float) Math.sqrt(ld[1]);
			now(p, t2 - CS_HEAVE_CATCH * ld[1] - (CS_HEAVE_AHEAD - CS_HEAVE_CATCH) / hp, "heave" + k, giant.apply(g, 150.0), CS_MOVE_VOL * CS_SLAM2_VOL, hp);
			now(p, t2 - 3.2f * ld[1] - CS_STAMP_LEAD / pitch, "stamp" + k, giant.apply(g, 0.0), CS_MOVE_VOL * CS_SLAM2_VOL, pitch);
			now(p, t2 - CS_SLAM_LEAD / spP, "slam" + c, sp, CS_SLAM_VOL * CS_SLAM2_VOL * (1.0f - fm), spP);
			now(p, t2 - CS_SLAM_LEAD / spP, "slam_far" + c, sp, CS_SLAM_VOL * CS_SLAM2_VOL * fm, spP);
			p.shake(t2, 0.3f * Math.max(fo, 0.3f), 0.6f);
		}
		p.csound(SLAM2 - CS_SLAM2_LEAD, "slam_all", 10.0f, 1.0f);
		p.shake(SLAM2, 0.7f * Math.max(fo, 0.3f), 1.6f);
		sound(p, T_BEAM0, laser.sound("beam"), new double[] {centre[0], gy + 2.0, centre[2]}, 1.0f, 1.0f);
		for (int i = 0; i < 5; i++) {
			p.shake(T_BEAM0 + (float) i * (CL_HIT - T_BEAM0) / 4.35f, (0.14f + 0.06f * (float) i) * Math.max(fo, 0.4f), 0.4f);
		}
		double gap = dist / 343.0 - dist / CS_GROUND_V;
		float gv = (float) (RustMath.clamp(1.0 / (1.0 + dist / 1200.0), 0.35, 1.0) * Math.pow(RustMath.clamp((gap - 0.05) / 0.9, 0.3, 1.0), 1.2));
		p.csound(CL_HIT - CS_GROUND_LEAD, "ground", 10.0f * gv, 1.0f);
		float fm = farMix(dist);
		p.csound(CL_HIT - CS_BLAST_LEAD, "blast", 10.0f * (float) Math.sqrt(1.0f - fm), 1.0f);
		p.csound(CL_HIT - CS_BLAST_LEAD, "blast_far", 10.0f * (float) Math.sqrt(fm) * (float) Math.min(1.25 / (1.0 + dist / 2000.0), 1.0), 1.0f);
		p.csound(CL_HIT + CS_RUMBLE_AFTER, "rumble", 10.0f, 1.0f);
		for (int g = 0; g < 5; g++) {
			int k = take(g, s3);
			float pitch = takePitch(g, s3);
			float tb = BURST + BURST_STEP * (float) g;
			double[] arms = giant.apply(g, 130.0);
			float fa = farMix(SoundMath.soundFrom(arms, me)[1]);
			placed(p, tb - (BURST - CHARGE) / pitch, "charge" + k, arms, me, 0.42f, pitch);
			placed(p, tb - CS_BURST_LEAD / pitch, "burst" + k, arms, me, CS_BURST_VOL * (1.0f - fa), pitch);
			placed(p, tb - CS_BURST_LEAD / pitch, "burst_far" + k, arms, me, CS_BURST_VOL * fa, pitch);
			float tk = tb + 0.2f + CS_KNEE_F * (24.3f - tb - 0.2f);
			placed(p, tk - CS_KNEE_LEAD / pitch, "kneel" + k, giant.apply(g, 20.0), me, CS_KNEE_VOL, pitch);
		}
		p.shake(CL_HIT, 0.95f * fo, 3.5f);
		for (int i = 0; i < 6; i++) {
			p.shake(CL_HIT + 1.5f + (float) i * 0.9f, Math.max(0.3f - 0.04f * (float) i, 0.05f) * fo, 1.2f);
		}
		for (int g = 0; g < 5; g++) {
			float ts = T_SWEEP0 + T_SWEEP_STEP * (float) g;
			placed(p, ts, "settle" + take(g, s3), giant.apply(g, 100.0), me, 1.0f, takePitch(g, s3));
		}

		// ---- the land ----
		if (terrain) {
			for (int[] r : ClGeo.loadRows(bx, bz)) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
				p.act(CL_LEN - 0.5f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			for (int g = 0; g < 5; g++) {
				int gg = g;
				float at = 0.06f + 0.03f * (float) g;
				ClUtil.later(p, at, q -> {
					if (gg == 0) {
						q.act(at, new Plan.Words(3, new int[] {3 | 8}));
					}
					ClLand.hvSetup(q, new ClHeave(bx, bz, gg), at);
				});
			}
			p.at(CL_HIT, "execute positioned " + Plan.f1(centre[0]) + " " + (by + 1) + " " + Plan.f1(centre[2])
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + KILL_R + "]");
			ClUtil.soon(p, ClCrater.BD_SETUP - 0.2f, q -> ClCrater.crSetup(q, bx, by, bz, ClCrater.BD_SETUP - 0.15f));
			for (int g = 0; g < 5; g++) {
				int gg = g;
				float at = statueReadAt(g);
				ClUtil.soon(p, at, q -> {
					int sgy = grounds[gg] - BURY;
					ClData.Cells cells = sts.get(gg).cells();
					ClUtil.soon(q, at + 0.05f, q2 -> {
						Statue st = sts.get(gg);
						int[] o = ClGeo.corner(bx, bz, gg, st);
						ClData.Cols cols = cells.byChunk(o[0] + st.pshift[0], o[1] + st.pshift[2], st.pgrid[0], st.pgrid[2]);
						ClUtil.soon(q2, at + 0.1f, q3 -> placeStatue(q3, bx, bz, gg, sgy, cols, 0, at + 0.1f));
					});
				});
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** Giant g's take of its sounds (1-3; no two giants in a row the same). */
	private static int take(int g, int s3) {
		return (g + s3) % 3 + 1;
	}

	private static float takePitch(int g, int s3) {
		return 0.97f + 0.06f * hash(g, 11, s3);
	}
}
