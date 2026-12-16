package dev.orbital.planetkiller;

import static dev.orbital.planetkiller.PkGeo.*;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.round;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Planet Killer's plan: the Java side of strike.rs's `planetkiller_plan` (and its `pk_*` helpers, which are PkGeo, PkStone,
 * PkDig and PkRim). Seven towers grind up out of the land far out round the horizon (each heard from where it stands) and
 * strike a ring of light high over the target with bolts of lightning; the ring fuses, a bolt feels its way down and the
 * beam comes down it: the land bursts and burns for eight and a half seconds, then they cut out and the nexus drops into the
 * crater and bursts there. The land is blown flat for 340 blocks and a crater 480 across is dug from the middle out:
 * terraced walls, a scorched floor glowing with magma, an open shaft to bedrock; a broken rim is thrown up round it, twelve
 * fissures split the land out to about 400 blocks, and the land is charred and strewn with rubble out to 380.
 *
 * The screen pass reads no table (its towers and cracks it works out from the same hashes as `emitter`, `crack` and
 * `crackAt`), so the plan sends none. Its sounds are `csound`s with no listener set, as the Rust's `Act::Sound`s with no
 * position; the towers' risings and bolts are `playsound EVENT block @s X Y Z VOLUME PITCH` at their own points, sent to the
 * firer there to fade over the volume x the sound's own distance, as Horizon's (`StrikeViewers.followingSound`).
 */
public final class PkPlan {
	private PkPlan() {}

	/** `variant`: the wheel's choice the Rust plan takes (approach for the Downfall); the Planet Killer takes none. */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me, int variant) {
		double[] point = {px, py, pz};
		double tx = r2(px), ty = r2(py), tz = r2(pz);
		long rs = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(rs), bx, by, bz);
		int shaderSeed = (int) seed;
		float wing = (float) StrictMath.atan2(me[2] - point[2], me[0] - point[0]);
		double dist = Math.sqrt((point[0] - me[0]) * (point[0] - me[0]) + (point[1] - me[1]) * (point[1] - me[1]) + (point[2] - me[2]) * (point[2] - me[2]));
		float lt = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist), 0.45f);
		float heard = BURST + lt;
		float nexus = late(me, tx, ty + H, tz);

		// the ground groaning under it all from the start, the array's power gathering, swelling to the moment they fuse
		p.csound(0.0f, "charge", 10.0f, 1.0f);
		float[] first = {0.04f, 0.06f, 0.08f};
		for (int k = 0; k < 3; k++) {
			p.shake(0.1f + (float) k * 0.25f, first[k], 0.7f);
		}
		// each tower heard from where it stands, its sound kept to a third of a second behind it; three takes of each
		int[] takes = {1, 2, 3};
		for (int i = 0; i < N; i++) {
			double[] em = emitter(i, shaderSeed, point, wing);
			double x = em[0], z = em[1];
			float t = (float) em[2];
			float lag = Math.min(late(me, x, ty, z), 0.35f);
			double d = Math.hypot(x - me[0], z - me[2]);
			float w = (float) (1.0 / (1.0 + d / 600.0));
			float r0 = t - RAISE;
			if (i % 3 == 0) {
				int k = p.rng.integer(0, 2);
				int tmp = takes[0];
				takes[0] = takes[k];
				takes[k] = tmp;
			}
			int take = takes[i % 3];
			double pitch = p.rng.uniform(0.92, 1.07);
			p.at(r0 - BULGE + lag, "playsound orbitallaser:planetkiller.rise" + take + " block @s " + fmt(x, 1) + " " + Plan.num(ty) + " " + fmt(z, 1) + " 4 " + fmt(pitch, 2));
			p.shake(r0 - BULGE + lag, 0.07f * w + 0.02f, BULGE + 0.3f);
			p.shake(r0 + lag, 0.3f * w + 0.06f, 0.45f);
			for (float c : CATCH) {
				p.shake(r0 + c + lag, 0.22f * w + 0.04f, 0.35f);
			}
			p.shake(r0 + 0.9f + lag, 0.1f * w + 0.03f, 0.3f);
			p.shake(r0 + STRUGGLE + lag, 0.65f * w + 0.12f, 1.6f);
			p.shake(r0 + STRUGGLE + THRUST + lag, 0.22f * w + 0.05f, 0.5f);
			// its bolt: heard from the stretch of it nearest the ring, overhead and out towards the tower
			double bx_ = tx + (x - tx) * 0.3, by_ = ty + H + (TOWER_H - H) * 0.3, bz_ = tz + (z - tz) * 0.3;
			float blag = Math.min(late(me, bx_, by_, bz_), 0.3f);
			int btake = 1 + i % 3;
			double bpitch = p.rng.uniform(0.9, 1.1);
			p.at(t + blag, "playsound orbitallaser:planetkiller.bolt" + btake + " block @s " + fmt(bx_, 1) + " " + fmt(by_, 1) + " " + fmt(bz_, 1) + " 4 " + fmt(bpitch, 2));
			p.shake(t + SHOOT + blag, 0.2f, 0.4f);
		}
		// the bolts' crackle, held while they stay connected, swelling as each strikes the ring
		p.csound(IGN0 + SHOOT, "arcs", 10.0f, 1.0f);
		float[] arcs = {0.12f, 0.18f, 0.3f};
		for (int k = 0; k < 3; k++) {
			p.shake(MERGE - 1.2f + (float) k * 0.4f, arcs[k], 1.0f);
		}
		// they fuse: a blow of light and pressure from overhead, the sky torn, a bolt crackling down out of it
		p.csound(MERGE, "merge", 10.0f, 1.0f);
		p.shake(MERGE + nexus, 0.55f, 2.0f);
		// the beam pours down onto the target: a thunderclap, the land heaving up under it, a breath of near silence, and it
		// bursts: the hardest blow of the strike, then the beam's roar and the ground shaking under it while it burns
		p.csound(DROP + lt, "fire", 10.0f, 1.0f);
		p.shake(DROP + lt, 0.4f * fo, 0.5f);
		p.shake(HIT + lt, 0.2f * fo, 0.5f);
		p.shake(heard, fo, 5.0f);
		p.csound(heard + 0.7f, "beam1", 10.0f, 1.0f);
		p.csound(heard + 5.4f, "beam2", 10.0f, 1.0f);
		p.csound(heard + 1.5f, "rumble", 9.0f, 1.0f);
		p.csound(heard + 6.0f, "rumble", 8.0f, 0.9f);
		float tk = BURST + 1.2f;
		while (tk < CUT) {
			p.shake(tk + lt, 0.24f * fo, 1.3f);
			tk += 1.0f;
		}
		// they cut out, the nexus drops into the crater and bursts there with the land's full explosion, and the land settles
		p.csound(CUT + lt, "cutoff", 10.0f, 1.0f);
		p.shake(POP + lt, 0.7f * fo, 3.0f);
		p.csound(POP + 1.0f, "after", 9.0f, 1.0f);

		// ---- particles in the world ----
		for (int i = 0; i < 10; i++) {
			// the ground under the nexus stirring as it charges, dust lifting, a shimmer of energy coming up off it
			float tt = MERGE - 2.6f + (float) i * 0.3f;
			double s = 24.0 - 1.5 * (double) i;
			p.at(tt, "particle minecraft:white_ash " + Plan.num(tx) + " " + Plan.num(ty + 1.0) + " " + Plan.num(tz) + " " + fmt(s, 1) + " 1 " + fmt(s, 1) + " 0 160 force");
			p.at(tt, "particle minecraft:soul_fire_flame " + Plan.num(tx) + " " + Plan.num(ty + 0.5) + " " + Plan.num(tz) + " " + fmt(s, 1) + " 0.3 " + fmt(s, 1) + " 0.02 40 force");
		}
		String at = Plan.num(tx) + " ";
		String tzs = " " + Plan.num(tz);
		p.at(BURST, "particle minecraft:explosion_emitter " + at + Plan.num(ty + 2.0) + tzs + " 30 6 30 0 30 force");
		p.at(BURST + 0.05f, "particle minecraft:flash " + at + Plan.num(ty + 6.0) + tzs + " 0 0 0 0 1 force");
		p.at(BURST + 0.05f, "particle minecraft:block{block_state:\"minecraft:obsidian\"} " + at + Plan.num(ty + 1.0) + tzs + " 30 4 30 3.0 300 force");
		p.at(BURST + 0.1f, "particle minecraft:block{block_state:\"minecraft:stone\"} " + at + Plan.num(ty + 1.0) + tzs + " 60 4 60 2.4 300 force");
		float tb = BURST + 0.2f;
		int kk = 0;
		while (tb < CUT) {
			// the foot of the beam: blue fire, molten rock thrown up, smoke boiling off
			p.at(tb, "particle minecraft:soul_fire_flame " + at + Plan.num(ty + 1.0) + tzs + " 10 3 10 0.25 80 force");
			p.at(tb, "particle minecraft:lava " + at + Plan.num(ty - 10.0) + tzs + " 20 3 20 0 30 force");
			if (kk % 2 == 0) {
				p.at(tb, "particle minecraft:explosion " + at + Plan.num(ty - 5.0) + tzs + " 20 4 20 0 6 force");
				p.at(tb, "particle minecraft:large_smoke " + at + Plan.num(ty + 4.0) + tzs + " 30 6 30 0.1 60 force");
			}
			tb += 0.35f;
			kk++;
		}
		// the nexus bursting in the crater
		p.at(POP, "particle minecraft:explosion_emitter " + at + Plan.num(ty - 20.0) + tzs + " 20 10 20 0 20 force");
		p.at(POP + 0.05f, "particle minecraft:flash " + at + Plan.num(ty) + tzs + " 0 0 0 0 1 force");
		for (int i = 0; i < 24; i++) {
			// ash coming down over everything once it is over, the crater still smoking
			float ta = POP + (float) i * 0.45f;
			p.at(ta, "particle minecraft:ash " + at + Plan.num(ty + 40.0) + tzs + " 220 30 220 0 180 force");
			p.at(ta, "particle minecraft:campfire_signal_smoke " + at + Plan.num(ty - 60.0) + tzs + " 30 4 30 0.05 14 force");
		}
		for (float tq : new float[] {0.1f, 0.8f, 2.0f, 4.0f, 7.0f, POP - BURST + 0.2f}) {
			p.at(BURST + tq, "execute positioned " + Plan.num(tx) + " " + Plan.num(ty) + " " + Plan.num(tz)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..280]");
		}

		if (terrain) {
			int floorY = bedrock(dim), sky = skyTop(dim);
			// a far target is past what the game keeps loaded round the player: keep the crater and the fissures loaded from
			// the start, and the land round them out to the charred land's edge once the strike is all but over, until every
			// change has been made, let go on the spare budget after everything else
			List<int[]> near = forceload(point, shaderSeed);
			List<int[]> far = RustMath.pkLoadRows(point[0], point[2], LOAD, LOAD_OUT);
			for (List<int[]> rows : List.of(near, far)) {
				for (int[] r : rows) {
					p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
				}
			}
			for (List<int[]> rows : List.of(near, far)) {
				for (int[] r : rows) {
					p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
				}
			}
			PkDig.crater(p, point, floorY, sky, shaderSeed);
			for (int i = 0; i < CRACKS; i++) {
				// each fissure in two stretches, each worked out on its own tick just before it opens
				double len = crack(i, shaderSeed)[1];
				for (int half = 0; half < 2; half++) {
					double u0 = len * (double) half / 2.0, u1 = len * (double) (half + 1) / 2.0;
					float when = BURST + CRACK_T + (float) (u0 / CRACK_V) - 0.4f + (float) (i % 4) * 0.05f;
					int fi = i;
					p.later(when, q -> PkRim.fissure(q, point, fi, shaderSeed, u0, u1));
				}
			}
			p.later(BURST + 0.1f, q -> PkRim.ejecta(q, point));
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** How long a sound takes to reach the player from (x, y, z): about 343 blocks a second. */
	private static float late(double[] me, double x, double y, double z) {
		return (float) (Math.sqrt((x - me[0]) * (x - me[0]) + (y - me[1]) * (y - me[1]) + (z - me[2]) * (z - me[2])) / 343.0);
	}

	private static double r2(double v) {
		return round(v * 100.0) / 100.0;
	}

	private static int bedrock(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	private static int skyTop(String dim) {
		return dev.orbital.world.Heights.sky(dim); // (the level's own, noted as it fired; vanilla's as before)
	}
}
