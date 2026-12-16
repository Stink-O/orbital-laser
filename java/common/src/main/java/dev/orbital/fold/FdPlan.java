package dev.orbital.fold;

import static dev.orbital.fold.FdGeo.FD_BEAT;
import static dev.orbital.fold.FdGeo.FD_BOIL;
import static dev.orbital.fold.FdGeo.FD_DING_LEAD;
import static dev.orbital.fold.FdGeo.FD_DRIP_LEAD;
import static dev.orbital.fold.FdGeo.FD_ERUPT;
import static dev.orbital.fold.FdGeo.FD_FALL;
import static dev.orbital.fold.FdGeo.FD_FOLD;
import static dev.orbital.fold.FdGeo.FD_HANG;
import static dev.orbital.fold.FdGeo.FD_LEAD;
import static dev.orbital.fold.FdGeo.FD_LEN;
import static dev.orbital.fold.FdGeo.FD_RELEASE;
import static dev.orbital.fold.FdGeo.FD_REVEAL;
import static dev.orbital.fold.FdGeo.FD_SCORE;
import static dev.orbital.fold.FdGeo.FD_SLAM;
import static dev.orbital.fold.FdGeo.FD_STOP;
import static dev.orbital.fold.FdGeo.FD_TOUCH;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.List;

/**
 * The Fold's plan (fold.rs's `fold_plan` and fold_land.rs's `land_plan`): reality folded like paper, the mandala its crease pattern, the
 * crater the scar. There is no beam. A liquid-metal droplet comes down, stops dead over the target and melds into the land; everything
 * after that is the world's own geometry through the world warp (client/warp, fold_warp.wgsl), timed by the strike clock; fold.wgsl draws
 * what is not the world; the plan makes the sounds and the land. The clock starts FD_LEAD under 0 (the Strike plays events from there).
 *
 * The land's level the warp presses the relief to (params[10]) is asked of the world by the strike itself, as lib.rs does, not here:
 * FdLevel.
 */
public final class FdPlan {
	private FdPlan() {}

	/** Mobs and items killed this far from the target. */
	private static final int FD_KILL = 360;
	/** Plumes of smoke over the crater after it. */
	private static final int FD_SMOKE = 20;

	private static int bedrockTop(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	/** `pattern`: 0 umbrella, 1 waterbomb, 2 diagonal (fold.rs's FD_PATTERNS). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dimension, float shaderSeed, double[] me,
			int pattern) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		int s = (int) Math.max(0.0f, Math.min(shaderSeed, 4.294967e9f));
		double cx = bx + 0.5, cz = bz + 0.5;
		double dist = Math.hypot(me[0] - cx, me[2] - cz);

		// ---- sound (tools/sounds_fold.py) ----
		// (the fall, a roar cut dead on the stop; whatever catches it, holding it; the air arriving late by the distance)
		p.csound(-FD_LEAD, "descent", 10.0f, 1.0f);
		p.csound(FD_STOP - 0.6f, "wobble", 10.0f, 1.0f);
		p.csound(FD_STOP + Math.max(0.2f, Math.min((float) dist / 343.0f, 1.0f)), "air", 10.0f, 1.0f);
		// (let go, the air over it as it falls; it lands at full speed, the land shutting over it; then the land like water, then ice)
		p.csound(FD_HANG, "letgo", 10.0f, 1.0f);
		p.csound(FD_TOUCH - 0.4f, "meld", 10.0f, 1.0f);
		p.csound(FD_TOUCH + 1.5f, "ripple", 10.0f, 1.0f);
		p.csound(FD_SCORE, "score", 10.0f, 1.0f);
		p.csound(FD_FOLD, "groan", 10.0f, 1.0f);
		// (the hole shutting and boiling into metal; the one drop's pinch and fall; the touch, its lead-in on the front of its file; everything going back)
		p.csound(FD_BOIL, "boil", 10.0f, 1.0f);
		p.csound(FD_BEAT - FD_DRIP_LEAD, "drip", 10.0f, 1.0f);
		p.csound(FD_BEAT - FD_DING_LEAD, "ding", 10.0f, 1.0f);
		p.csound(FD_RELEASE, "reverse", 10.0f, 1.0f);
		p.shake(FD_RELEASE + 1.5f, 0.3f * Plan.falloff(dist), 1.6f);
		// (each ring its own fall and its own bang, in one file, and a jolt with each; the last's fall and the slam apart)
		for (int k = 0; k < FD_SLAM.length; k++) {
			float t = FD_SLAM[k];
			float f = (float) k / 4.0f;
			if (k < 4) {
				p.csound(t - FD_FALL, "bang" + (k + 1), 10.0f, 1.0f);
			} else {
				p.csound(t - FD_FALL, "fall", 10.0f, 1.0f);
				p.csound(t, "slam", 10.0f, 1.0f);
				p.csound(t, "sink", 10.0f, 1.0f);
			}
			p.shake(t, (0.5f + 0.4f * f) * Plan.falloff(dist * 0.5), 0.6f + 0.9f * f);
		}
		// (the panel under the player lets go on the slam and lands by how deep the crater is there: fw_sunk's fall, a crater 300 in radius)
		if (dist < 295.0) {
			float u = (float) dist / 300.0f;
			float c = 1.0f - u * u * u;
			p.csound(FD_SLAM[4] + (float) Math.sqrt(66.0f * (float) Math.pow(c, 0.75) / 18.0f), "underfoot", 10.0f, 1.0f);
		}
		p.csound(FD_SLAM[4] + 4.6f, "comedown", 10.0f, 1.0f);
		p.csound(FD_ERUPT, "erupt", 10.0f, 1.0f);
		p.shake(FD_ERUPT, 1.0f * Plan.falloff(dist * 0.4), 2.6f);
		p.act(FD_ERUPT + Math.min((float) dist / 700.0f, 0.6f), new Plan.Shove(cx, (double) by, cz, 0.9f, 0.6f, 700.0f));

		if (!terrain) {
			p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
			return p.ev;
		}
		// ---- the land: all of it fold_land.rs ----
		landPlan(p, s, FdGeo.turn(shaderSeed), dimension, me, pattern);
		// (playback goes through the plan in order, and stops at the first not due: one out of order holds up all after it)
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The chunks of the land read, a row of chunks a rectangle (fold_land.rs's `load_rows`). */
	static java.util.List<int[]> loadRows(double cx, double cz) {
		double rr = (double) FdLand.READ + 4.0;
		int z0 = ((int) Math.floor(cz - rr)) >> 4, z1 = ((int) Math.floor(cz + rr)) >> 4;
		java.util.List<int[]> out = new java.util.ArrayList<>();
		for (int c = z0; c <= z1; c++) {
			// (the row's edge nearest the middle: as wide as any of it gets)
			double zl = (double) (c * 16), zh = (double) (c * 16 + 16);
			double d = cz < zl ? zl - cz : cz > zh ? cz - zh : 0.0;
			if (d <= rr) {
				double w = Math.sqrt(rr * rr - d * d);
				out.add(new int[] {(((int) Math.floor(cx - w)) >> 4) * 16, c * 16, (((int) Math.floor(cx + w)) >> 4) * 16 + 15, c * 16 + 15});
			}
		}
		return out;
	}

	/** The land's plan: kept loaded from the fire, read, and the chain of stages that does the rest; mobs and items killed as it goes; smoke after it. */
	private static void landPlan(Plan p, int seed, double turn, String dimension, double[] me, int pattern) {
		int by = p.by;
		double cx = (double) p.bx + 0.5, cz = (double) p.bz + 0.5;
		List<int[]> load = loadRows(cx, cz);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(FD_LEN - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// (the ground goes from under them with the slam, up to a crater's depth: the fall takes nothing from them)
		p.at(FdWave.FD_ISLE_AT - 0.1f, "execute positioned " + fmt(cx, 1) + " " + (by + 1) + " " + fmt(cz, 1)
				+ " run effect give @a[distance=.." + FD_KILL + ",gamemode=!creative,gamemode=!spectator] minecraft:resistance 8 4 true");
		// (as the hold starts too: what stands on the land would fall into a crater that can't be seen yet)
		for (float t : new float[] {FdGeo.FD_HIDDEN_FROM, FD_RELEASE, FD_REVEAL, FD_REVEAL + 2.0f}) {
			p.at(t, "execute positioned " + fmt(cx, 1) + " " + (by + 1) + " " + fmt(cz, 1)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + FD_KILL + "]");
		}
		for (int i = 0; i < FD_SMOKE; i++) {
			double a = mh(i, seed, 0xe5) * FdShape.TAU, r = FdShape.FD_R * 1.15 * Math.sqrt(mh(i, seed, 0xe6));
			double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r;
			float t = FD_REVEAL + 0.5f + (FD_LEN - FD_REVEAL - 2.0f) * (float) i / (float) FD_SMOKE;
			p.at(t, "particle minecraft:campfire_signal_smoke " + fmt(x, 1) + " " + (by - 12) + " " + fmt(z, 1) + " 18 2 18 0.03 80 force");
		}
		FdShape shape = new FdShape(cx, cz, new double[] {FdShape.TAU * mh(1, seed, 0xc0), FdShape.TAU * mh(2, seed, 0xc0),
				FdShape.TAU * mh(3, seed, 0xc0), FdShape.TAU * mh(4, seed, 0xc0)}, seed, turn, by + 1, new double[] {me[0], me[2]}, pattern,
				bedrockTop(dimension));
		// (its state made on a stage of its own, not as it fires: the land's square of columns is some megabytes)
		p.later(0.15f, q -> {
			FdWork work = new FdWork(shape);
			q.later(0.2f, q2 -> FdWork.work(q2, work, 0.2f));
		});
	}
}
