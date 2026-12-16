package dev.orbital.convergence;

import static dev.orbital.util.RustMath.smooth01;

import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;

/**
 * The Convergence's sounds (convergence.rs's `cv_sounds` and helpers; orbital-sounds/.../convergence/ has the files): its own layers in
 * three distance tiers, the beats on the picture's clock, each explosion's hit on the picture's frame. Every one is a plain `csound`
 * with no listener set (the Rust's `Act::Sound` with no position): only the ground's quake and the aftermath come late by the burst's
 * distance.
 */
final class CvSounds {
	private CvSounds() {}

	/** When heaven's win (the choir arriving after the blast) starts. */
	static final float WIN0 = 26.9f;
	/** The layers of hell and heaven, each its own event: (event, its file's start on the strike clock, whether it carries as the columns do). */
	private static final String[] LAYER_NAME = {"hell", "furnace", "choir", "thunder"};
	private static final float[] LAYER_AT = {3.0f, 6.0f, 5.0f, 4.8f};
	private static final boolean[] LAYER_COLUMNS = {false, false, false, false};
	/** Where the blast's hit lands in its file, and each surge's (its file from that long before its push peaks). */
	static final float BLAST_HIT = 0.25f;
	static final float SURGE_HIT = 0.45f;
	/** How much louder than its file each explosion plays: the surges as their files, the impact 1.35 times, the eruption 1.2, the land's tear 1.6, the blast 2. */
	private static final String[] BOOST_EV = {"surge", "impact", "erupt", "sunder", "blast"};
	private static final float[] BOOST = {1.0f, 1.35f, 1.2f, 1.6f, 2.0f};

	/** The files' distance tiers and their weights `dist` blocks from the target: the near files alone out to 500, near to mid over 500-900, mid to far over 1100-2000. */
	static List<Object[]> tiers(double dist) {
		double a = smooth01((dist - 500.0) / 400.0);
		double b = smooth01((dist - 1100.0) / 900.0);
		String[] names = {"near", "mid", "far"};
		double[] ws = {1.0 - a, a * (1.0 - b), a * b};
		List<Object[]> out = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			if (ws[i] >= 0.001) {
				out.add(new Object[] {names[i], (float) ws[i]});
			}
		}
		return out;
	}

	/** The volume for distance alone, whole out to 450 blocks: the columns (as tall as the sky, they carry), and everything else. */
	static float gainColumns(double dist) {
		return (float) Math.min(Math.max(1.0 / (1.0 + Math.max(dist - 450.0, 0.0) / 1500.0), 0.6), 1.0);
	}

	static float gain(double dist) {
		return (float) Math.min(Math.max(1.0 / (1.0 + Math.max(dist - 450.0, 0.0) / 700.0), 0.45), 1.0);
	}

	/** The file for event `role` in tier `tier`: `role_tier`, or `role` with no tier. */
	static String file(String role, String tier) {
		return tier.isEmpty() ? role : role + "_" + tier;
	}

	private static float boost(String role) {
		int u = role.indexOf('_');
		String ev = u < 0 ? role : role.substring(0, u);
		for (int i = 0; i < BOOST_EV.length; i++) {
			if (BOOST_EV[i].equals(ev)) {
				return BOOST[i];
			}
		}
		return 1.0f;
	}

	/** Event `role` at `t`, `v` times its file's level in tier `tier` (as many voices as it takes: a voice tops out at 1). */
	private static void play(Plan p, float t, String role, String tier, float v) {
		float left = v * boost(role);
		while (left > 0.004f) {
			p.csound(t, file(role, tier), 10.0f * Math.min(left, 1.0f), 1.0f);
			left -= 1.0f;
		}
	}

	/** The sounds; `dist`: blocks from the burst, `late`: how long the burst's air takes to reach the player. */
	static void sounds(Plan p, double dist, float late) {
		// (where the hit lands in the impact's file (it starts at CROUCH), the thud in the quake's; when the eruption's file starts)
		final float impactAt = 1.0f, quakeHit = 0.02f, eruptFrom = 3.0f;
		float gc = gainColumns(dist), gr = gain(dist);
		for (Object[] tw : tiers(dist)) {
			String tier = (String) tw[0];
			float w = (Float) tw[1];
			p.csound(0.0f, file("nether", tier), 10.0f * w * gc, 1.0f);
			p.csound(0.5f, file("aether", tier), 10.0f * w * gc, 1.0f);
			play(p, eruptFrom, "erupt", tier, w * gr);
			p.csound(CvGeo.BREAK, file("fire", tier), 10.0f * w * gr, 1.0f);
			play(p, CvGeo.MEET - impactAt, "impact", tier, w * gr);
			p.csound(CvGeo.MEET, file("clash", tier), 10.0f * w * gc, 1.0f);
			for (int i = 0; i < CvGeo.SURGES.length; i++) {
				play(p, CvGeo.SURGES[i] + (float) CvGeo.SURGE_ATK[i] - SURGE_HIT, "surge_" + (i + 1), tier, w * gr);
			}
			p.csound(CvGeo.DRAW, file("drive", tier), 10.0f * w * gr, 1.0f);
			play(p, CvGeo.HIT - BLAST_HIT, "blast", tier, w * gr);
			play(p, CvGeo.HIT, "sunder", tier, w * gr);
			p.csound(CvGeo.CLOSE - 0.5f + late, file("after", tier), 10.0f * w * gr, 1.0f);
			p.csound(WIN0, file("win", tier), 10.0f * w * gr, 1.0f);
			for (int i = 0; i < LAYER_NAME.length; i++) {
				p.csound(LAYER_AT[i], file(LAYER_NAME[i], tier), 10.0f * w * (LAYER_COLUMNS[i] ? gc : gr), 1.0f);
			}
		}
		// the quake: 0.15 of it close by (the blast's own hit lands on it there), all of it past 300 blocks
		float share = 0.15f + 0.85f * (float) smooth01((dist - 50.0) / 250.0);
		p.csound(CvGeo.HIT + (float) (dist / (5.0 * 343.0)) - quakeHit, file("quake", ""), 10.0f * gr * share, 1.0f);
	}
}
