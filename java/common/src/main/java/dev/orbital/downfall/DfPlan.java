package dev.orbital.downfall;

import static dev.orbital.Plan.surf;
import static dev.orbital.downfall.DfGeo.BERM_END;
import static dev.orbital.downfall.DfGeo.BERM_STRETCH;
import static dev.orbital.downfall.DfGeo.BOW;
import static dev.orbital.downfall.DfGeo.CHUNKS;
import static dev.orbital.downfall.DfGeo.CRUSH_STRETCH;
import static dev.orbital.downfall.DfGeo.CUT;
import static dev.orbital.downfall.DfGeo.FALL0;
import static dev.orbital.downfall.DfGeo.FALL1;
import static dev.orbital.downfall.DfGeo.FIRE0;
import static dev.orbital.downfall.DfGeo.FIRE1;
import static dev.orbital.downfall.DfGeo.HITS;
import static dev.orbital.downfall.DfGeo.HOLE_H;
import static dev.orbital.downfall.DfGeo.LIFE;
import static dev.orbital.downfall.DfGeo.MS_ARRIVE;
import static dev.orbital.downfall.DfGeo.OPEN;
import static dev.orbital.downfall.DfGeo.PERIOD;
import static dev.orbital.downfall.DfGeo.REAL_A;
import static dev.orbital.downfall.DfGeo.SHED;
import static dev.orbital.downfall.DfGeo.SLIDE;
import static dev.orbital.downfall.DfGeo.SPLIT;
import static dev.orbital.downfall.DfGeo.XP;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.downfall.DfUtil.halfW;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * The Downfall's plan: the Java side of strike.rs's `downfall_plan` (the Downfall's whole plan and its land; its screen pass
 * is the pass agent's). The mothership drops in and charges, diverts its power to its roof batteries as a meteor comes
 * down on it, breaks the meteor up, is hit by the pieces anyway, falls out of the sky and ploughs into the land; then its
 * black hole engine ruptures and swallows the wreck and the land round it, and collapses.
 *
 * The sounds are plain `csound`s with no listener set, as the Payload's: the Rust plays them in the player's ears at the
 * time the plan gives, already late by how far each is; those at a point (`here`) are sent to the firer there, as Horizon's.
 * `DfGeo` has the ship's flight, `DfLand` the land's stages. The pass reads no table (the Rust sends none); it reads how far downrange the stern rests as `params[14]`, which is `reach`.
 */
public final class DfPlan {
	private DfPlan() {}

	/** How far downrange of the target the stern comes to rest (strike.rs's `df_reach`): the pass's `params[14]`. */
	public static float reach(double px, double pz, double[] me) {
		return DfGeo.reach(new double[] {px, 0.0, pz}, me);
	}

	private static int skyTop(String dim) {
		return dev.orbital.world.Heights.sky(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	private static int bedrockTop(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	private static double dist(double[] q, double[] me) {
		double dx = q[0] - me[0], dy = q[1] - me[1], dz = q[2] - me[2];
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static float late(double[] q, double[] me) {
		return (float) (dist(q, me) / 343.0);
	}

	/** A sound of the mothership's own for its arrival. */
	private static void ms(Plan p, float t, String name, float vol) {
		p.at(t, "playsound orbitallaser:mothership." + name + " master @s ~ ~ ~ " + Plan.num(vol / 10.0f) + " 1.00");
	}

	/**
	 * One of this laser's, heard from where it happens, as the Rust's `Act::Sound` at a point: sent to the firer at that point
	 * (`StrikeViewers.followingSound`), fading to nothing at `vol` x the sound's own distance (sounds.json: 256), as Horizon's.
	 */
	private static void here(Plan p, float t, String name, double[] q, String vol) {
		p.at(t, "playsound orbitallaser:downfall." + name + " block @s " + fmt(q[0], 1) + " " + fmt(q[1], 1) + " " + fmt(q[2], 1) + " " + vol + " 1");
	}

	/** `variant`: the wheel's approach (0 ahead, 1 behind, 2 left, 3 right, 4 overhead). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float shaderSeed, double[] me, int variant) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double[] point = {px, py, pz};
		int mode = Math.min(variant, 4);
		float wing = (float) StrictMath.atan2(me[2] - point[2], me[0] - point[0]);
		DfGeo g = new DfGeo(point, by, wing, mode, DfGeo.reach(point, me), shaderSeed);
		double fby = by;

		// 1. it drops in exactly as the mothership does, and charges
		double[] mid = g.pose(5.0f).world(0.0, 0.0, 0.0);
		float ship = late(mid, me);
		ms(p, MS_ARRIVE - 0.02f, "arrival", 10.0f);
		ms(p, MS_ARRIVE + ship, "boom", 10.0f);
		p.shake(MS_ARRIVE + 0.2f, 0.35f, 1.0f);
		p.shake(MS_ARRIVE + ship, 0.85f, 3.5f);
		p.csound(MS_ARRIVE + ship + 0.3f, "hum", 8.0f, 1.0f);
		// 2. the charge, cut short: its power slammed over to the roof batteries as the meteor is seen
		p.csound(4.0f, "divert", 10.0f, 1.0f);
		p.shake(4.0f + 2.0f, 0.15f, 1.5f);
		p.shake(CUT + 0.05f, 0.3f, 1.4f);
		// 3. the meteor coming in (its roar ends as it breaks up), the batteries firing on it, heard from up on the roof
		double[] splitAt = g.meteor()[1];
		p.csound(SPLIT - 7.6f, "approach", 10.0f, 1.0f);
		float tf = FIRE0;
		int n = 0;
		while (tf < FIRE1) {
			for (double side : new double[] {-1.0, 1.0}) {
				double[] q = g.pose(tf).world(-75.0 + 60.0 * side, 160.0, side * (halfW(-75.0) - 3.0));
				here(p, tf + late(q, me), "battery" + (1 + (n + (side > 0.0 ? 1 : 0)) % 2), q, "8");
			}
			p.shake(tf + ship, 0.08f, 0.6f);
			tf += PERIOD;
			n++;
		}
		// it breaks up high over the ship, and the pieces strike it
		float heard = SPLIT + late(splitAt, me);
		p.csound(heard, "split", 10.0f, 1.0f);
		p.shake(heard, 0.45f * Math.max(Plan.falloff(dist(splitAt, me)), 0.5f), 3.0f);
		for (int j = 0; j < HITS.length; j++) {
			DfGeo.Hit h = g.hit(j);
			float tl = h.t() + late(h.p(), me);
			here(p, tl, "hit" + (1 + j % 3), h.p(), "10");
			p.shake(tl, 0.55f * Math.max(Plan.falloff(dist(h.p(), me)), 0.55f), 2.2f);
		}
		// 4. it falls: the roar of it coming down all round, the ground shaking more and more as it nears
		double[] c0 = {g.c0[0], fby, g.c0[1]};
		p.csound(FALL0 + late(c0, me), "fall", 10.0f, 1.0f);
		for (int k = 0; k < 13; k++) {
			float u = (float) k / 12.0f;
			p.shake(FALL0 + 0.6f + (float) k, 0.1f + 0.32f * u * u, 1.6f);
		}
		// (each lurch as its lift gives way)
		p.shake(FALL0 + late(c0, me) * 0.5f, 0.55f, 1.4f);
		p.shake(FALL0 + 3.2f + late(c0, me) * 0.5f, 0.5f, 1.4f);
		// the crash: its stern strikes, it ploughs on, its bow slams down (the hardest jolt of all, the loudest moment)
		float crash = FALL1 + late(c0, me);
		float fo = (float) Math.max(0.9, Math.min(1.0, 1.25 - dist(c0, me) / 2000.0));
		p.csound(crash, "crash", 10.0f, 1.0f);
		p.shake(crash, fo, 7.0f);
		p.shake(crash + 0.05f, 0.95f * fo, 1.2f);
		double[] bow = g.pose(FALL1 + (float) BOW).world(560.0, 0.0, 0.0);
		float slam = FALL1 + (float) BOW + late(bow, me);
		p.shake(slam, 0.9f * fo, 4.5f);
		p.shake(crash + 4.0f, 0.45f * fo, 4.0f);
		p.shake(crash + 8.0f, 0.25f * fo, 4.0f);
		for (int k = 0; k < 5; k++) {
			// the ground rolling as it sinks on in, burying itself
			p.shake(crash + SLIDE + 0.6f + (float) k * 0.9f, (0.32f - 0.04f * (float) k) * fo, 1.4f);
		}
		// 5. the engine groaning, rupturing into a black hole, the land pulled into it, and its collapse
		double[] hole = {g.ps[0], fby + HOLE_H, g.ps[1]};
		float lh = late(hole, me);
		float fh = Math.max(Plan.falloff(dist(hole, me)), 0.4f);
		here(p, 34.2f + lh, "groan1", hole, "8");
		here(p, 37.3f + lh, "groan2", hole, "8");
		p.shake(34.6f + lh, 0.15f * fh, 2.5f);
		p.shake(37.8f + lh, 0.22f * fh, 2.5f);
		p.csound(OPEN + lh, "rupture", 10.0f, 1.0f);
		p.shake(OPEN + lh, 0.75f * fh, 4.0f);
		// (it is drawn to nothing the instant it collapses)
		p.csound(OPEN + 0.4f + lh, "vortex", 9.0f, 1.0f);
		p.csound(OPEN + 6.0f + lh, "vortex", 8.0f, 0.9f);
		for (int k = 1; k < 14; k++) {
			p.shake(OPEN + lh + (float) k, 0.17f * fh, 1.3f);
		}
		float te = OPEN + LIFE + lh;
		p.csound(te, "evaporate", 10.0f, 1.0f);
		p.shake(te, 0.65f * fh, 4.0f);
		p.csound(te + 3.5f, "after", 8.0f, 1.0f);

		// ---- particles in the world ----
		for (int i = 0; i < 6; i++) {
			// the ground under it stirring while it charges
			float tk = 4.0f + 0.3f + (float) i * 0.45f;
			p.at(tk, "particle minecraft:white_ash " + fmt(px, 1) + " " + fmt(py + 1.0, 1) + " " + fmt(pz, 1) + " 9 1 9 0 70 force");
		}
		for (int j = 0; j < HITS.length; j++) {
			DfGeo.Hit h = g.hit(j);
			p.at(h.t(), "particle minecraft:explosion_emitter " + fmt(h.p()[0], 1) + " " + fmt(h.p()[1] + 4.0, 1) + " " + fmt(h.p()[2], 1) + " 6 4 6 0 3 force");
		}
		for (int i = 0; i < CHUNKS; i++) {
			DfGeo.ChunkLand cl = g.chunkLand(i);
			if (cl != null) {
				int x = (int) Math.floor(cl.x()), z = (int) Math.floor(cl.z());
				float tl = cl.t();
				p.at(tl, surf(x, z, "particle minecraft:explosion_emitter ~ ~1 ~ 0 0 0 0 1 force"));
				p.at(tl, surf(x, z, "particle minecraft:campfire_signal_smoke ~ ~1 ~ 3 1 3 0.03 30 force"));
				p.at(tl + 0.05f, surf(x, z, "kill @e[type=!minecraft:player,distance=..12]"));
				double dx = (double) x - me[0], dz = (double) z - me[2];
				double d = Math.sqrt(dx * dx + dz * dz);
				double min = Math.max(Math.max(0.3, Math.min(1.0, 1.25 - d / 320.0)) * 0.8, 0.2);
				String hit = d > 90.0 ? "hit_far2" : "hit2";
				p.at(tl + (float) (d / 343.0), surf(x, z, "playsound orbitallaser:meteor." + hit + " block @a ~ ~ ~ 4 1 " + fmt(min, 2)));
			}
		}
		DfGeo.Pose rest = g.pose(FALL1 + SLIDE);
		for (int k = 0; k < 8; k++) {
			// the wreck burning, along it
			double[] q = rest.world(-480.0 + 140.0 * (double) k, 60.0, 0.0);
			float tk = FALL1 + SLIDE * 0.3f * (float) (1.0 + (double) k / 7.0);
			p.at(tk, "particle minecraft:explosion_emitter " + fmt(q[0], 1) + " " + fmt(fby + 4.0, 1) + " " + fmt(q[2], 1) + " 30 6 30 0 6 force");
			for (int i = 0; i < 6; i++) {
				p.at(tk + 1.0f + (float) i * 1.2f, "particle minecraft:campfire_signal_smoke " + fmt(q[0], 1) + " " + fmt(fby + 6.0, 1) + " " + fmt(q[2], 1) + " 40 4 40 0.04 40 force");
			}
		}
		for (int i = 0; i < 20; i++) {
			// matter streaming into the hole
			float tk = OPEN + 0.3f + (float) i * 0.5f;
			p.at(tk, "particle minecraft:portal " + fmt(hole[0], 1) + " " + fmt(hole[1], 1) + " " + fmt(hole[2], 1) + " 0 0 0 18 220 force");
			p.at(tk, "particle minecraft:squid_ink " + fmt(hole[0], 1) + " " + fmt(fby + 1.5, 1) + " " + fmt(hole[2], 1) + " 30 1 30 0.06 60 force");
		}
		float tc = OPEN + LIFE;
		p.at(tc, "particle minecraft:flash " + fmt(hole[0], 1) + " " + fmt(hole[1], 1) + " " + fmt(hole[2], 1) + " 0 0 0 0 1 force");
		p.at(tc, "particle minecraft:explosion_emitter " + fmt(hole[0], 1) + " " + fmt(hole[1], 1) + " " + fmt(hole[2], 1) + " 4 4 4 0 4 force");
		p.at(tc + 0.05f, "particle minecraft:reverse_portal " + fmt(hole[0], 1) + " " + fmt(hole[1], 1) + " " + fmt(hole[2], 1) + " 2 2 2 3 800 force");

		// ---- what dies: everything under it, and round where it comes down ----
		p.at(FALL1 + 0.1f, "execute positioned " + fmt(c0[0], 1) + " " + by + " " + fmt(c0[2], 1) + " run kill @e[type=!minecraft:player,distance=..130]");
		for (int k = 0; k < 8; k++) {
			double[] q = rest.world(-480.0 + 140.0 * (double) k, 0.0, 0.0);
			float tk = FALL1 + SLIDE * (0.5f + 0.07f * (float) k);
			p.at(tk, "execute positioned " + fmt(q[0], 1) + " " + by + " " + fmt(q[2], 1) + " run kill @e[type=!minecraft:player,distance=..270]");
		}
		for (float tk : new float[] {0.2f, 2.0f, 5.0f, 8.0f, 11.2f}) {
			p.at(OPEN + tk, "execute positioned " + fmt(hole[0], 1) + " " + by + " " + fmt(hole[2], 1) + " run kill @e[type=!minecraft:player,distance=..140]");
		}

		if (terrain) {
			schedule(p, g, laser, dim, me);
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The land: every stage of it, each worked out when it is due. The `later` calls are in the Rust's order (each draws a seed from the plan's random numbers). */
	private static void schedule(Plan p, DfGeo g, Laser laser, String dim, double[] me) {
		int floorY = bedrockTop(dim), sky = skyTop(dim);
		// a crash site out past what the game keeps loaded round the player stays loaded until it is done
		for (int[] r : forceload(g, me)) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			p.act(laser.length() - 0.2f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// the chunks: each a crater where it lands, the chunk lying in it, burning
		for (int i = 0; i < CHUNKS; i++) {
			DfGeo.ChunkLand cl = g.chunkLand(i);
			if (cl != null) {
				int x = (int) Math.floor(cl.x()), z = (int) Math.floor(cl.z());
				float tl = cl.t();
				p.later(tl - 0.4f, q -> {
					DfLand.meteorCrater(q, x, z, 1, tl);
					DfLand.pile(q, x, z, tl + 0.25f, 1);
				});
			}
		}
		// the crash: the stern's crater, the land round where it comes to rest levelled, and the gouge it ploughs
		p.later(FALL1 - 0.3f, q -> DfLand.impact(q, g, sky));
		p.later(FALL1 + 0.6f, q -> DfLand.level(q, g, sky));
		double skid = Math.sqrt((g.ps[0] - g.c0[0]) * (g.ps[0] - g.c0[0]) + (g.ps[1] - g.c0[1]) * (g.ps[1] - g.c0[1]));
		if (skid > 2.0) {
			double[] dir = {(g.ps[0] - g.c0[0]) / skid, (g.ps[1] - g.c0[1]) / skid};
			double d0 = 0.0;
			while (d0 < skid) {
				double e0 = d0, d1 = Math.min(d0 + 15.0, skid);
				float t0 = DfGeo.skidT(d0 / skid);
				p.later(t0 - 0.3f, q -> DfLand.cut(q, g.c0, dir, e0, d1, null, DfLand.skid(skid)));
				d0 = d1;
			}
		}
		// it buries itself: the ground it displaced heaped up along its sides, spilling back against it, and (on the spare
		// budget, first the heaps you see, then the slot under its keel, then the hills it swallowed) the ground it sank into
		// carved out from under it; the heaps a stretch at a time, a tick apart
		double a0 = -80.0;
		int i = 0;
		while (a0 < BERM_END) {
			double a1 = Math.min(a0 + BERM_STRETCH, BERM_END), b0 = a0;
			p.later(FALL1 - 0.4f + (float) i * 0.1f, q -> DfLand.berms(q, g, b0, a1));
			a0 = a1;
			i++;
		}
		p.later(FALL1 + SLIDE, q -> DfLand.spills(q, g, 70));
		p.later(FALL1 + SLIDE + 0.1f, q -> DfLand.spills(q, g, 70));
		double x0 = -80.0;
		while (x0 < REAL_A) {
			double x1 = Math.min(x0 + 16.0, REAL_A), xa = x0;
			// (carved once the keel over it is down past it: under the hull, out of sight)
			float ts = Math.max(g.sunkBy(x0 + XP, 0.55), g.sunkBy(x1 + XP, 0.55));
			p.later(FALL1 - 0.35f, q -> DfLand.cut(q, g.ps, g.hf, xa, x1, ts, DfLand::keel));
			x0 = x1;
		}
		// (in stretches along it, a stage each: each is a few thousand commands)
		double s0 = -80.0;
		while (s0 < 1040.0) {
			double s1 = s0 + CRUSH_STRETCH, sa = s0;
			p.later(FALL1 - 0.3f + ((float) s0 + 80.0f) / 1000.0f, q -> DfLand.swallowed(q, g, sa, s1));
			s0 = s1;
		}
		// the pieces it shed as it fell, where they came down near the crash
		for (int k = 0; k < SHED; k++) {
			DfGeo.ShedLand sl = g.shedLand(k);
			if (sl.big() && Math.hypot(sl.x() - me[0], sl.z() - me[2]) > 80.0 && Math.hypot(sl.x() - g.ps[0], sl.z() - g.ps[1]) < 700.0) {
				int x = (int) Math.floor(sl.x()), z = (int) Math.floor(sl.z());
				float tl = sl.t();
				p.later(tl - 0.4f, q -> {
					DfLand.meteorCrater(q, x, z, 0, tl);
					DfLand.pile(q, x, z, tl + 0.2f, 1);
				});
			}
		}
		// the wreckage lying round it, some of it where the black hole will tear it up
		p.later(FALL1 + SLIDE + 0.2f, q -> DfLand.wreck(q, g));
		// the black hole: its crater and the land dragged into spiral arms round it, the blocks it tears up, the shaft its collapse bores to bedrock
		p.later(OPEN - 0.3f, q -> DfLand.hole(q, g, floorY, 0));
		p.later(OPEN + 0.2f, q -> DfLand.hole(q, g, floorY, 1));
		p.later(OPEN + 5.0f, q -> DfLand.hole(q, g, floorY, 2));
		p.later(OPEN + 5.05f, q -> DfLand.hole(q, g, floorY, 6));
		p.later(OPEN + 5.1f, q -> DfLand.hole(q, g, floorY, 7));
		p.later(OPEN + 5.15f, q -> DfLand.hole(q, g, floorY, 8));
		for (int k = 0; k < 3; k++) {
			int kk = k;
			p.later(OPEN + LIFE - 0.3f + 0.05f * (float) k, q -> DfLand.hole(q, g, floorY, 3 + kk));
		}
	}

	/**
	 * The chunks of the world a downfall changes that may be out past what the game keeps loaded round the player: where the
	 * stern strikes and ploughs, the gouge, the black hole's reach, and where the chunks come down. As rectangles of chunks,
	 * one per row (`forceload add` takes 256 chunks at most): x0, z0, x1, z1.
	 */
	static List<int[]> forceload(DfGeo g, double[] me) {
		TreeSet<int[]> set = new TreeSet<>(Comparator.<int[]>comparingInt(a -> a[0]).thenComparingInt(a -> a[1]));
		double hw = 282.0 + 64.0;
		double ca = (REAL_A - 80.0) / 2.0, cb = (REAL_A + 80.0) / 2.0;
		double mx0 = g.ps[0] + g.hf[0] * ca, mz0 = g.ps[1] + g.hf[1] * ca;
		double reach = Math.hypot(cb, hw);
		for (int cz = (int) Math.floor((mz0 - reach) / 16.0); cz <= (int) Math.floor((mz0 + reach) / 16.0); cz++) {
			for (int cx = (int) Math.floor((mx0 - reach) / 16.0); cx <= (int) Math.floor((mx0 + reach) / 16.0); cx++) {
				double mx = (double) cx * 16.0 + 8.0 - mx0, mz = (double) cz * 16.0 + 8.0 - mz0;
				double a = mx * g.hf[0] + mz * g.hf[1], b = mz * g.hf[0] - mx * g.hf[1];
				if (Math.abs(a) <= cb + 12.0 && Math.abs(b) <= hw + 12.0 && Math.hypot(mx + mx0 - me[0], mz + mz0 - me[2]) > 150.0) {
					set.add(new int[] {cz, cx});
				}
			}
		}
		addChunks(set, g.ps[0], g.ps[1], 150.0, me);
		addChunks(set, g.c0[0], g.c0[1], 55.0, me);
		for (int i = 0; i < SHED; i++) {
			DfGeo.ShedLand sl = g.shedLand(i);
			if (sl.big() && Math.hypot(sl.x() - me[0], sl.z() - me[2]) > 80.0 && Math.hypot(sl.x() - g.ps[0], sl.z() - g.ps[1]) < 700.0) {
				addChunks(set, sl.x(), sl.z(), 6.0, me);
			}
		}
		for (int i = 0; i < CHUNKS; i++) {
			DfGeo.ChunkLand cl = g.chunkLand(i);
			if (cl != null) {
				addChunks(set, cl.x(), cl.z(), 12.0, me);
			}
		}
		List<int[]> out = new ArrayList<>();
		for (int[] c : set) {
			int cz = c[0], cx = c[1];
			int[] last = out.isEmpty() ? null : out.get(out.size() - 1);
			if (last != null && last[1] == cz * 16 && last[2] == cx * 16 - 1) {
				last[2] = cx * 16 + 15;
			} else {
				out.add(new int[] {cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15});
			}
		}
		return out;
	}

	private static void addChunks(TreeSet<int[]> set, double x, double z, double r, double[] me) {
		for (int cz = (int) Math.floor((z - r) / 16.0); cz <= (int) Math.floor((z + r) / 16.0); cz++) {
			for (int cx = (int) Math.floor((x - r) / 16.0); cx <= (int) Math.floor((x + r) / 16.0); cx++) {
				double mx = (double) cx * 16.0 + 8.0, mz = (double) cz * 16.0 + 8.0;
				if (Math.hypot(mx - x, mz - z) <= r + 12.0 && Math.hypot(mx - me[0], mz - me[2]) > 150.0) {
					set.add(new int[] {cz, cx});
				}
			}
		}
	}
}
