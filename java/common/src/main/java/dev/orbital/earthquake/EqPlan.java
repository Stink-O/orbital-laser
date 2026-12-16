package dev.orbital.earthquake;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.SoundMath;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's plan (strike/earthquake.rs's `earthquake_plan`): no beam, the land moves. Its beats (strike seconds): 0 a deep
 * blow; 0.8 the crack, the faults cut open for real as it reaches them, all by 5.5, the land beside each crack thrown up and falling
 * back as the crack passes it (the world warp on from EQ_LIPS, 0.6); 5.6 the plates drawn moved; 6 the first heave; lurches
 * at 8.5, 11 and 13.5; 14 to 18.5 the plates shudder harder; 18.5 the climax; 18.9 (terrain on) the rift erupts along its lake
 * (EqErupt); 21 every plate on its final place; from 21.8 blocks of the low side go into the lake; 25.5 the aftershock; 31 the real
 * land swapped in; 50 the end. The pass's table (`table`), the dust's ground grid (EqGround), the sounds (EqSounds), the camera's jolts
 * and the knocks here; the land (terrain on) is EqLand's; the walk on a moving plate is EqRide's, run by the strike's hand (EqHand).
 */
public final class EqPlan {
	private EqPlan() {}

	static final float EQ_MAGIC = 5151.0f;
	static final int EQ_T_EV = 17;
	static final int EQ_EV_MAX = 16;
	static final float EQ_KNOCK_OUT = 0.32f;
	static final float EQ_KNOCK_UP = 0.5f;
	private static final float[] JOLT_SIZE = {0.85f, 0.45f, 0.4f, 0.3f, 1.0f, 0.35f, 0.25f};

	/** The plan as the Rust has it (the parity dump's). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me) {
		return plan(laser, bx, by, bz, terrain, dim, shaderSeed, me, false);
	}

	/**
	 * The plan; `live`: with the strike's hand (EqHand: the walk on the plates, the dust's ground grid given to the pass, the trees'
	 * and slabs' sounds), which in the Rust is lib.rs's and so not in its plan.
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me, boolean live) {
		EqLand.reset();
		EqPlates.Tune k = EqPlates.Tune.DEFAULT;
		int[] block = {bx, by, bz};
		EqPlates pl = EqPlates.of(block, me, shaderSeed, terrain);
		long seed = ((long) bx * 73_856_093L) ^ ((long) bz * 19_349_663L) ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		double[] ground = {(double) bx + 0.5, (double) by + 1.0, (double) bz + 0.5};
		double dist = SoundMath.soundFrom(ground, me)[1];
		float late = (float) (dist / 1700.0);
		p.act(0.05f, new Plan.Table(table(pl, me, k.jolt())));
		EqGround.ground(p, pl);
		EqSounds.sounds(p, pl, dist);
		float fo = joltGain(pl, me, k.jolt());
		if (fo > 0.0f) {
			for (float[] j : jolts(pl, me)) {
				jolt(p, j[0], fo, j[1]);
			}
		}
		if (pl.rider() < 0) {
			float reach = pl.reach * 2.5f;
			int n = pl.near();
			int[] kk = {0, 1, 2, EqPlates.EQ_K_CLIMAX};
			float[] xs = {1.0f, 0.45f, 0.5f, 1.15f};
			for (int i = 0; i < kk.length; i++) {
				float t = pl.lurch(n, kk[i]).t() + 0.08f + late;
				p.act(t, new Plan.Shove(ground[0], ground[1], ground[2], EQ_KNOCK_OUT * xs[i] * k.knock(), EQ_KNOCK_UP * xs[i] * k.knock(), reach));
			}
		}
		if (terrain) {
			EqLand.land(p, pl, me);
			EqErupt.land(p, pl, me);
		}
		if (live) {
			p.act(0.0f, new Plan.Hand(new EqHand(pl, terrain, me)));
		}
		p.ev.sort((a, b) -> EqUtil.cmp(a.t(), b.t()));
		return p.ev;
	}

	/** How far the player is from the nearest moving plate (0 standing on one), blocks. */
	static double joltDist(EqPlates pl, double[] me) {
		float x = (float) (me[0] - pl.block[0]), z = (float) (me[2] - pl.block[2]);
		EqPlates.Where w = pl.whereAt(x, z);
		return w.plate() >= 0 ? 0.0 : (double) w.edge();
	}

	/** How hard the jolts are where the player stands, 0 to 1. */
	static float joltGain(EqPlates pl, double[] me, float jolt) {
		double d = joltDist(pl, me);
		float g = (float) Math.min(1.6 / (1.0 + d / 250.0), 1.0);
		return g * (pl.rider() >= 0 ? 0.5f : 1.0f) * jolt;
	}

	/** The jolts the player feels: {second, size} in time order. */
	static List<float[]> jolts(EqPlates pl, double[] me) {
		float late = (float) (joltDist(pl, me) / 1700.0);
		int n = pl.near();
		List<float[]> out = new ArrayList<>();
		out.add(new float[] {0.05f + late, 0.3f});
		for (int k = 0; k < pl.lurchN(); k++) {
			out.add(new float[] {pl.lurch(n, k).t() + 0.05f + late, JOLT_SIZE[k]});
		}
		// (the aftershock, with the land moved for real: the plates stay still, the rift surges and the lip's last blocks go)
		if (pl.lake() != Integer.MIN_VALUE) {
			out.add(new float[] {EqPlates.EQ_AFTER + 0.05f + late, 0.6f});
		}
		while (out.size() > EQ_EV_MAX) {
			out.remove(out.size() - 1);
		}
		out.sort((a, b) -> EqUtil.cmp(a[0], b[0]));
		return out;
	}

	/** One jolt of the camera (`eq_jolt`): a hard hit, kicks ringing out, a quick shudder. */
	static void jolt(Plan p, float t, float fo, float s) {
		float f = fo * (0.35f + 0.65f * s);
		if (f <= 1.0e-4f) {
			return;
		}
		p.shake(t, f, 0.6f + 0.6f * s);
		p.shake(t + 0.05f, 0.45f * f, 1.2f + 1.8f * s);
		int kicks = 3 + (int) RustMath.roundF(4.0f * s);
		for (int n = 0; n < kicks; n++) {
			p.shake(t + 0.1f * (float) (n + 1), (1.0f - 0.08f * (float) n) * f, 0.14f);
		}
		float longer = 1.0f + 1.5f * s;
		int shud = (int) RustMath.roundF(longer / 0.12f);
		for (int n = 0; n < shud; n++) {
			float u = (float) n / (float) shud;
			p.shake(t + 0.1f * (float) (kicks + 1) + 0.12f * (float) n, (0.55f * (float) Math.pow(1.0f - u, 1.3f) + 0.06f) * f, 0.1f);
		}
	}

	/** The post pass's table (shaders/earthquake.wgsl's `[eq shared]` head), then the dust's words (EqFx). */
	static int[] table(EqPlates pl, double[] me, float jolt) {
		List<float[]> js = jolts(pl, me);
		float g = joltGain(pl, me, jolt);
		float[] head = {EQ_MAGIC, pl.fi[0], pl.fi[1], pl.reach, pl.pace, pl.slipQ, pl.heaveQ, pl.rest ? 1.0f : 0.0f, pl.ride, (float) me[0], (float) me[1],
			(float) me[2], g, js.size(), pl.shift[0], pl.shift[1], pl.crackEnd};
		float[] w = new float[EQ_T_EV + 2 * js.size()];
		System.arraycopy(head, 0, w, 0, EQ_T_EV);
		for (int i = 0; i < js.size(); i++) {
			w[EQ_T_EV + 2 * i] = js.get(i)[0];
			w[EQ_T_EV + 2 * i + 1] = js.get(i)[1];
		}
		// (the dust's words, EqFx; then the eruption's, EqErupt)
		float[] all = EqErupt.extend(EqFx.extend(w, pl), pl, me);
		int[] out = new int[all.length];
		for (int i = 0; i < all.length; i++) {
			out[i] = Float.floatToRawIntBits(all[i]);
		}
		return out;
	}
}
