package dev.orbital.tsunami;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Plan;
import java.math.BigDecimal;
import java.util.Locale;
import dev.orbital.util.RustMath;

/**
 * The Tsunami's sounds on the strike's clock (ts_sounds.rs; tools/sounds_tsunami.py makes the files). `tp` is when the water
 * closes over the player's head (the pass's engulf), `tT` when the front reaches the target. `immersed`: the water closes over
 * their head (not on a hill above it).
 *
 * The sounds that follow the player (the Rust's `Act::Sound` with no point) are `playsound ... master @s ~ ~ ~`, which `Strike`
 * sends to the player's client to play without distance; the ones at a point (the trees and walls cracking round them) are
 * `playsound ... block @s x y z`.
 */
final class TsSounds {
	private TsSounds() {}

	// (seconds; tools/sounds_tsunami.py has the same numbers)
	private static final double FAR_AT = 0.9;
	private static final double FAR_AGAIN = 7.4;
	private static final double FAR_IF = 9.0;
	private static final double MID_LEN = 9.0;
	private static final double NEAR_PRE = 4.0;
	private static final double UNDER_AT = 0.2;
	private static final double SURF_AT = 6.5;
	private static final double DRAIN_AT = 9.0;
	private static final double BACK_AT = 9.5;
	private static final double SETTLE_AT = 9.0;
	private static final double TRICKLE_AT = 17.0;
	private static final double TRICKLE_LAST = 31.0;

	/** A number as a plain decimal, a few places (a float's own digits, not a double's). */
	private static String d(float v) {
		return new BigDecimal(Float.toString(v)).toPlainString();
	}

	private static String d(double v) {
		return Plan.num(v);
	}

	/** A sound the player hears wherever they are, `t` seconds in. */
	private static void follow(Plan p, double t, String event, float volume, float pitch) {
		p.at((float) Math.max(t, 0.0), "playsound orbitallaser:tsunami." + event + " master @s ~ ~ ~ " + d(volume) + " " + String.format(Locale.ROOT, "%.2f", pitch));
	}

	private static void sound(Plan p, double t, String name, double volume) {
		if (volume <= 0.001) {
			return;
		}
		follow(p, t, name, (float) Math.min(volume, 1.0), 1.0f);
	}

	static void sounds(Plan p, TsGeo geo, double[] me, int s, double tT, double tp, boolean immersed) {
		double dp = geo.dp;
		double late = dp / 343.0;
		double far = smooth(250.0, 800.0, dp);
		// (past the wave's end it only roars, and dies: no front, nothing pouring off the land round the player)
		double reach = 1.0 - smooth(geo.send, geo.send + 400.0, dp);
		// (a player the front reaches sooner hears the crash on top of the immersion: less of it there)
		double share = RustMath.maxMin(0.2 + 0.001 * (dp - 100.0), 0.2, 0.62);
		double nearV = RustMath.maxMin(0.66 + 0.0018 * (dp - 250.0), 0.66, 0.82);
		double farV = RustMath.maxMin(0.7 + 0.001 * dp, 0.8, 1.0);
		sound(p, 0.0, "rupture", 1.0);
		sound(p, 1.5, "rumble", 1.0);
		sound(p, FAR_AT, "roar_far", farV);
		sound(p, Math.max(tp - MID_LEN, 1.0), "roar_mid", reach);
		// (the far roar is over well before the immersion of a near player; a far one gets it again)
		if (tp - MID_LEN > FAR_IF) {
			follow(p, FAR_AGAIN, "roar_far", (float) (0.6 * farV), 0.94f);
		}
		sound(p, tT + late - 0.06, "crash", share * (1.0 - far));
		sound(p, tT + late - 0.06, "crash_far", share * far * Math.min(1.25 / (1.0 + dp / 2000.0), 1.0));
		if (immersed) {
			sound(p, tp - NEAR_PRE, "roar_near", nearV);
			sound(p, tp, "engulf", 1.0);
			sound(p, tp + UNDER_AT, "under", 1.0);
			sound(p, tp + SURF_AT, "surface", 1.0);
		} else {
			// (on a hill above it: the wall goes by below)
			sound(p, tp - NEAR_PRE, "roar_pass", nearV * reach);
		}
		sound(p, tp + SURF_AT, "torrent", reach);
		sound(p, tp + DRAIN_AT, "drain", reach);
		sound(p, tp + BACK_AT, "roar_back", reach);
		sound(p, tp + SETTLE_AT, "rumble_after", reach);
		sound(p, Math.min(tp + TRICKLE_AT, TRICKLE_LAST), "trickle", reach);
		if (reach <= 0.0) {
			return;
		}
		// (the trees and the walls the front reaches round the player, heard where it is as it gets there)
		double t = tp - 3.5;
		int n = 0;
		int[] last = {0, 0};
		while (t < tp - 0.3) {
			boolean wood = mh(n, s, 0x81) < 0.65;
			double dd = 20.0 + 100.0 * mh(n, s, 0x82);
			double across = (mh(n, s, 0x83) * 2.0 - 1.0) * 90.0;
			// (upstream of the player along the wave's way: where the front is when it gets there)
			double[] at = {me[0] - geo.m[0] * dd + geo.n[0] * across, me[1], me[2] - geo.m[1] * dd + geo.n[1] * across};
			double ta = geo.arr(geo.sOf(at[0], at[2]), geo.uOf(at[0], at[2])) - 0.1;
			int nk = wood ? 4 : 3;
			int k = (int) (Integer.toUnsignedLong((int) (mh(n, s, 0x84) * (double) nk)) % nk) + 1;
			int slot = wood ? 0 : 1;
			if (k == last[slot]) {
				k = k % nk + 1;
			}
			last[slot] = k;
			at(p, Math.max(ta, 0.0), (wood ? "crack" : "slap") + k, at, (float) (0.8 + 0.2 * mh(n, s, 0x85)), 0.9f + 0.2f * (float) mh(n, s, 0x86));
			t += 0.4 + 0.5 * mh(n, s, 0x87);
			n++;
		}
		// a few slaps as the water leaves
		for (int i = 0; i < 4; i++) {
			double[] at = {me[0] + (mh(i, s, 0x91) - 0.5) * 80.0, me[1], me[2] + (mh(i, s, 0x92) - 0.5) * 80.0};
			int k = 1 + (int) (Integer.toUnsignedLong((int) (mh(i, s, 0x93) * 3.0)) % 3);
			at(p, tp + 8.8 + 1.6 * i, "slap" + k, at, 0.55f, 0.95f + 0.1f * (float) mh(i, s, 0x94));
		}
	}

	/** A sound at a point, heard from there. */
	private static void at(Plan p, double t, String event, double[] at, float volume, float pitch) {
		p.at((float) t, "playsound orbitallaser:tsunami." + event + " block @s " + d(at[0]) + " " + d(at[1]) + " " + d(at[2]) + " " + d(volume) + " "
				+ String.format(Locale.ROOT, "%.2f", pitch));
	}
}
