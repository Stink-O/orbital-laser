package dev.orbital.skybreak;

import dev.orbital.Plan;
import java.math.BigDecimal;
import java.util.List;
import dev.orbital.util.SoundMath;
import dev.orbital.util.RustMath;

/**
 * The Sky Breaks' sounds but the panes' (sb_sounds.rs; the panes' own are `SbPlan.paneEvents`): what plays when, as
 * tools/sounds_skybreak.py builds them. Everything in the sky is heard on the picture wherever the player is; what happens on
 * the land, the slam, comes late by the distance (343 blocks a second), the ground's thump sooner (five times), its `_far` file
 * cross-faded in from a few hundred blocks. The sounds follow the player (the Rust's `Act::Sound` with no point).
 */
final class SbSounds {
	private SbSounds() {}

	private static final float LEAD = SbMesh.SB_LEAD;
	private static final float TOP = SbLift.LF_TOUCH;
	private static final float IN = SbLift.LF_RIPPLE;
	private static final float CRACK = SbMesh.SB_CRACK;
	private static final float LOCK_HIT = SbMesh.SB_LOCK + 0.45f;
	private static final float COLLAPSE = SbMesh.SB_COLLAPSE;
	private static final float VOID = 9.5f + LEAD;
	private static final float FLARE = SbHand.SB_FLARE;
	private static final float DOWN = SbHand.SB_DOWN;
	private static final float SLAM = SbHand.SB_PRESS;
	private static final float KNOCK = SbHand.SB_KNOCK;
	private static final float HEAL = SbMesh.SB_HEAL;
	private static final double SKY = SbMesh.SB_H;

	private static final float SINK_AT = 0.3f;
	private static final float RIPPLE_AT = 0.05f;
	private static final float CRACK_AT = 0.02f;
	private static final float WITHDRAW_AFTER = 0.3f;
	private static final float GAZE_HIT = 7.6f;
	private static final float FLARE_AT = 4.0f;
	private static final float SMASH_AT = 0.02f;
	private static final float SHUDDER_AT = 0.1f;
	private static final double GROUND_V = 1715.0;

	private static double farShare(double d, double near, double all) {
		double u = RustMath.maxMin((d - near) / (all - near), 0.0, 1.0);
		return u * u * (3.0 - 2.0 * u);
	}

	private static String num(float v) {
		return new BigDecimal(Float.toString(v)).toPlainString();
	}

	private static void play(Plan p, float t, String name, double volume) {
		if (volume > 0.001) {
			String event = name.startsWith("@") ? "orbitallaser:" + name.substring(1) : "orbitallaser:skybreak." + name;
			float v = (float) RustMath.maxMin(volume, 0.0, 1.0);
			p.at(Math.max(t, 0.0f), "playsound " + event + " master @s ~ ~ ~ " + num(v) + " 1.00");
		}
	}

	/** A pane's hit: when, where (from the target's ground), how long. */
	record Hit(float t, double[] at, double size) {}

	/** The strike's sounds but the panes', for the player at `me` (in the world) and the target's ground point `at`. */
	static void cues(Plan p, double[] at, double[] me, List<Hit> hits) {
		double[] sf = SoundMath.soundFrom(at, me);
		float late = (float) sf[0];
		double d = sf[1];
		float skyLate = Math.min((float) SoundMath.soundFrom(new double[] {at[0], at[1] + SKY, at[2]}, me)[0], 1.2f);
		double far = farShare(d, 200.0, 800.0);
		double v = Math.min(1.25 / (1.0 + d / 400.0), 1.0);
		play(p, 0.0f, "tear", v * Math.sqrt(1.0 - far));
		play(p, 0.0f, "tear_far", v * Math.sqrt(far));
		play(p, 0.0f, "rise", 0.75 + 0.25 / (1.0 + d / 300.0));
		play(p, TOP - SINK_AT, "sink", 1.0);
		play(p, IN - RIPPLE_AT, "ripple", 1.0);
		play(p, IN, "pressure", 1.0);
		play(p, CRACK - CRACK_AT, "crack", 1.0);
		play(p, CRACK + WITHDRAW_AFTER, "withdraw", 1.0);
		play(p, CRACK + 0.6f, "strain", 1.0);
		play(p, LOCK_HIT - GAZE_HIT, "gaze", 1.0);
		play(p, COLLAPSE - 0.15f + skyLate * 0.5f, "collapse", 1.0);
		play(p, VOID, "void", 1.0);
		float last = COLLAPSE;
		for (Hit h : hits) {
			if (h.t() < FLARE - 3.0f) {
				last = Math.max(last, h.t());
			}
		}
		play(p, last + 2.0f, "rumble", 1.0);
		play(p, FLARE - FLARE_AT, "flare", 1.0);
		play(p, DOWN + late, "descend", 1.0);
		float tg = SLAM + (float) (d / GROUND_V);
		double gap = (double) (SLAM + late - tg);
		play(p, tg - 0.02f, "@payload.ground_alt",
				RustMath.maxMin(1.0 / (1.0 + d / 900.0), 0.3, 1.0) * Math.pow(RustMath.maxMin((gap - 0.05) / 0.9, 0.25, 1.0), 1.5));
		far = farShare(d, 500.0, 1500.0);
		play(p, SLAM + late - SMASH_AT, "@payload.blast_alt", 1.0 - far);
		play(p, SLAM + late - SMASH_AT, "@payload.blast_alt_far", far);
		play(p, SLAM + late - 0.15f, "@payload.rush", 1.0);
		play(p, SLAM + late + 2.4f, "@payload.tail", 1.0);
		play(p, Math.max(KNOCK + skyLate * 0.5f, SLAM + late + 0.3f) - SHUDDER_AT, "shudder", 1.0);
		play(p, HEAL - 1.0f, "heal", 1.0);
	}

}
