package dev.orbital.hurricane;

import static dev.orbital.hurricane.HuGeo.HU_BK;
import static dev.orbital.hurricane.HuGeo.HU_BKW;
import static dev.orbital.hurricane.HuGeo.HU_FLING;
import static dev.orbital.hurricane.HuGeo.HU_F0;
import static dev.orbital.hurricane.HuGeo.HU_G;
import static dev.orbital.hurricane.HuGeo.HU_GA;
import static dev.orbital.hurricane.HuGeo.HU_GR;
import static dev.orbital.hurricane.HuGeo.HU_NR;
import static dev.orbital.hurricane.HuGeo.HU_PAL;
import static dev.orbital.hurricane.HuGeo.HU_PN;
import static dev.orbital.hurricane.HuGeo.HU_R_IN;
import static dev.orbital.hurricane.HuGeo.HU_R_W;
import static dev.orbital.hurricane.HuGeo.HU_SPIN;
import static dev.orbital.hurricane.HuGeo.HU_V;
import static dev.orbital.hurricane.HuGeo.HU_WORDS;
import static dev.orbital.hurricane.HuGeo.frontT;
import static dev.orbital.hurricane.HuGeo.spin;
import static dev.orbital.hurricane.HuGeo.windShape;
import static dev.orbital.hurricane.HuLand.HU_READ;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The Hurricane's plan (hurricane.rs's `hurricane_plan`): a hurricane spun up over the target. A spiral cloud deck gathers over it
 * and starts to turn, its bands reaching far out; the eye clears, the eyewall rises round it and the wind spins up; then the wind
 * tears the land up from the eyewall out: the plants and the leaves first, then whole trees, then the ground itself, and it all
 * goes up round the eyewall, thousands of blocks at once spiralling up into the cloud, whole trees tumbling among them. Mobs are
 * carried round with it, and the player too (`HuCarry`) if the wind reaches them; then the winds drop, the storm flings everything
 * out and it rains down, and the cloud breaks up.
 *
 * What it lifts is the real land: every column out to HU_READ is read (`Plan.Read`), and as the wind's front reaches it its trees,
 * plants and loose top blocks are taken out of the world (`Plan.Edit`, a chunk's on one tick) and drawn by the pass
 * (hurricane.fsh) as voxels in the game's own block textures (the client fills the sprites' words from its block atlas,
 * `client/BlockAtlas`; far off, the blocks' average colours, tinted by the biome as the game tints them): the trees whole, as rigid groups (up to HU_NT), the rest as a field of blocks flying round the eyewall in
 * rings, each ring's blocks coloured from what was torn up under it. As the storm flings it all out, it comes down as real blocks
 * where the pass draws it landing (`HuWork.landings`): each tree and piece of a building lying where it lands, rubble from what
 * flew round each ring; the mobs flung with it.
 *
 * Timeline (HU_LEN 64 s): the cloud gathers and starts to turn (0-10 s); the wind spins up (to full by 26 s), the eye clearing by
 * 14 s; the front tears at the land from the eyewall at HU_F0 (15 s) out to HU_R_LIFT by HU_F1 (35 s); the storm at its height to
 * 44 s; at HU_FLING (46 s) the winds drop and everything is flung out, down by about 52 s; the cloud breaks up from HU_CLEAR (54 s).
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`), as the Rust plays them in the player's ears at the
 * time it works out (the beds are written for the whole storm, the thunder late by its distance). Where the Rust counts fuel per
 * command (`Plan::at`), the port counts the same (`at` here), so the stages take the same share of the land.
 */
public final class HuPlan {
	private HuPlan() {}

	/** `Plan.at` with the fuel the Rust's `Plan::at` spends on a command written out. */
	private static void at(Plan p, float t, String cmd) {
		HuUtil.Meter.spend(2_500);
		p.at(t, cmd);
	}

	/** The bands of land the mobs are carried round in (each its own speeds), out to the last. */
	private static final double[][] MOB_BANDS = {{30.0, 50.0}, {50.0, 70.0}, {70.0, 92.0}, {92.0, 118.0}, {118.0, 145.0}, {145.0, 176.0}};

	private static final String SEL = "type=!minecraft:player,type=!minecraft:falling_block";

	/**
	 * One second's carrying of the mobs (and the items lying about) from `t0`: each tick each band's moved round the middle the way the
	 * wind blows, drawn in towards the eyewall and lifted (`tp` along the way they face it from, `^` local steps), their own motion
	 * stopped so the game's gravity doesn't pile up on them; once their band is in the wind's front. (cx, y0, cz): the middle, a
	 * little up so a band's distance is about its own.
	 */
	private static void mobSecond(Plan q, double t0, double cx, double y0, double cz) {
		HuUtil.Meter.reset();
		for (int k = 0; k < 20; k++) {
			double t = t0 + 0.05 * (double) k;
			if (t >= HU_FLING) {
				break;
			}
			double s = spin(t);
			double out = 0.0;
			for (double[] band : MOB_BANDS) {
				double a = band[0], b = band[1];
				double f = frontT(Math.max(a, HU_R_IN));
				if (Double.isNaN(f)) {
					continue;
				}
				if (t < f + 0.5) {
					continue;
				}
				out = Math.max(out, b);
				double m = 0.5 * (a + b);
				double along = HU_V * windShape(m) * s * 0.55 / 20.0;
				double inward = RustMath.clamp((m - 78.0) * 0.004, -0.12, 0.25) * s;
				double up = (0.06 + 0.1 * (1.0 - smooth(60.0, 160.0, m))) * Math.max(s, 0.3);
				// (facing the middle, ^ is to their left: the storm turning the other way round, cyclonically, it is ^-)
				double left = along * HU_SPIN;
				at(q, (float) t, "execute positioned " + fmt(cx, 1) + " " + fmt(y0, 1) + " " + fmt(cz, 1) + " as @e[" + SEL + ",distance=" + fmt(a, 0) + ".."
						+ fmt(b, 0) + "] at @s facing " + fmt(cx, 1) + " ~ " + fmt(cz, 1) + " run tp @s ^" + fmt(left, 3) + " ^" + fmt(up, 3) + " ^" + fmt(inward, 3));
			}
			if (out > 0.0) {
				at(q, (float) t, "execute positioned " + fmt(cx, 1) + " " + fmt(y0, 1) + " " + fmt(cz, 1) + " as @e[" + SEL + ",distance=30.." + fmt(out, 0)
						+ "] run data merge entity @s {Motion:[0.0d,0.0d,0.0d]}");
			}
		}
	}

	/** The table before the land is read: no trees, the rings' colours grass, dirt and leaves. */
	static int[] tableEmpty(boolean terrain) {
		int[] w = new int[HU_WORDS];
		w[2] = Float.floatToRawIntBits(terrain ? 1.0f : 0.0f);
		HuLand.Kinds k0 = HuLand.defaultKinds();
		w[3] = k0.list.size();
		for (int i = 0; i < k0.list.size(); i++) {
			int[] e = k0.list.get(i);
			System.arraycopy(HuBlocks.words(e[0], e[1], e[2]), 0, w, HU_BK + HU_BKW * i, HU_BKW);
		}
		for (int k = 0; k < HU_NR; k++) {
			for (int j = 0; j < HU_PN; j++) {
				w[HU_PAL + k * HU_PN + j] = (j * 7 + k) % k0.list.size();
			}
		}
		for (int i = HU_G; i < HU_G + HU_GR * HU_GA; i++) {
			w[i] = Float.floatToRawIntBits(Float.NaN);
		}
		return w;
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float shaderSeed, double[] me) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		int s = RustMath.u32(shaderSeed);
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		double gy = (double) by + 1.0;
		float len = laser.length();

		// ---- the pass's table (empty of trees and colours until the land is read), and the land's work ----
		p.act(0.05f, new Plan.Table(tableEmpty(terrain)));
		HuWork work = new HuWork(by + 1, terrain, s, me);
		p.later(0.1f, q -> HuWork.work(q, work, 0.1));

		// ---- the sounds: three continuous beds (tools/sounds_hurricane.py), the storm's whole life written into each, played once
		// from the start, each as loud as the distance lets it be; the debris over them now and then ----
		double dist = SoundMath.soundFrom(new double[] {cx, gy, cz}, me)[1];
		// (from the eyewall: all of it within 60 of it, a third at 400 off)
		float near = (float) (1.0 / (1.0 + Math.max(dist - HU_R_W, 0.0) / 170.0));
		p.csound(0.0f, "wind", 10.0f * (0.55f + 0.45f * near), 1.0f);
		p.csound(0.0f, dist > 330.0 ? "roar_far" : "roar", 10.0f * Math.min(0.3f + 0.7f * near, 1.0f), 1.0f);
		p.csound(0.0f, "rain", 10.0f * (0.5f + 0.5f * near), 1.0f);
		double t = HU_F0 + 4.0;
		int n = 0;
		int last = 0;
		while (t < HU_FLING + 1.0) {
			// (a take never the last one again)
			int k = (int) (Integer.toUnsignedLong(RustMath.u32(mh(n, s, 0x71) * 4.0)) % 4) + 1;
			if (k == last) {
				k = k % 4 + 1;
			}
			last = k;
			float vol = (float) (0.25 + 0.45 * spin(t)) * near;
			float pitch = 0.92f + 0.16f * (float) mh(n, s, 0x72);
			p.at((float) t, "playsound orbitallaser:hurricane.debris" + k + " master @s ~ ~ ~ " + HuUtil.num(vol) + " " + HuUtil.num(pitch));
			t += 2.6 + 2.2 * mh(n, s, 0x73);
			n++;
		}
		// (the eyewall's lightning heard: its thunder, in the order it reaches the player)
		for (HuThunder.Heard h : HuThunder.thunder(s, new double[] {cx, gy, cz}, me)) {
			p.csound(h.t(), h.event(), 10.0f * h.volume(), h.pitch());
		}
		// (the ground trembling under it, the more as it strengthens and the nearer)
		float fo = (float) Math.min(1.5 / (1.0 + Math.max(dist - HU_R_W, 0.0) / 120.0), 1.0);
		t = HU_F0 - 3.0;
		while (t < HU_FLING + 2.0) {
			p.shake((float) t, (float) (0.04 + 0.2 * spin(t)) * fo, 0.45f);
			t += 0.35;
		}

		// ---- the mobs carried round, flung out as it drops, coming down where they fall ----
		if (terrain) {
			double y0 = gy + 30.0;
			t = HU_F0 + 2.0;
			while (t < HU_FLING) {
				double t0 = t;
				p.later((float) (t0 - 0.5), q -> mobSecond(q, t0, cx, y0, cz));
				t += 1.0;
			}
			// (flung: given their own motion, out and on along the wind and up, by the 40-block square they are over (each square's way
			// out from the middle); then they fly and fall as the game moves them, and the fall hurts)
			double sq = 40.0;
			for (int i = -5; i < 5; i++) {
				for (int j = -5; j < 5; j++) {
					double mx = ((double) i + 0.5) * sq, mz = ((double) j + 0.5) * sq;
					double r = StrictMath.hypot(mx, mz);
					if (r > 205.0) {
						continue;
					}
					double ox = mx / r, oz = mz / r;
					double tx = -oz * HU_SPIN, tz = ox * HU_SPIN;
					double out = 0.9, on = 0.6 * windShape(Math.max(r, HU_R_IN));
					double vx = ox * out + tx * on, vz = oz * out + tz * on;
					double x0 = cx + (double) i * sq, z0 = cz + (double) j * sq;
					at(p, (float) HU_FLING, "execute positioned " + fmt(x0, 1) + " " + fmt(gy - 40.0, 1) + " " + fmt(z0, 1) + " as @e[" + SEL + ",dx=" + fmt(sq, 0)
							+ ",dy=400,dz=" + fmt(sq, 0) + "] run data merge entity @s {Motion:[" + fmt(vx, 3) + "d,0.9d," + fmt(vz, 3) + "d]}");
				}
			}
			// (the chunks it works in kept loaded while it does, a target far off too)
			List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, (double) HU_READ + 4.0);
			for (int[] r : load) {
				at(p, 0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(len - 0.5f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}
}
