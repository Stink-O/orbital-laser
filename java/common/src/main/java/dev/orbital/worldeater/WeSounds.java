package dev.orbital.worldeater;

import dev.orbital.Plan;
import dev.orbital.worldeater.WePath.WeArch;
import dev.orbital.worldeater.WePath.WeGeo;
import dev.orbital.worldeater.WePath.WeMound;
import dev.orbital.worldeater.WePath.WeRun;
import dev.orbital.worldeater.WePath.WeTunnel;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The World Eater's sounds (we_sounds.rs): what plays when, worked out from the path. Every cue follows the player (the Rust's
 * `Act::Sound` with no point: a `playsound ... @s ~ ~ ~` the strike plays following them); the files carry their own distance
 * (near and `_far` takes, cross-faded), the volume the rest. What happens on the land comes late by its distance through the
 * air (343 blocks a second), the ground's quake five times sooner. The files are in orbital-sounds/ (`worldeater/`).
 */
public final class WeSounds {
	private WeSounds() {}

	static final String WE_BELLOW_TAKE = "a";
	static final String WE_BITE_TAKE = "c";
	static final String WE_BREACH_TAKE = "x";
	static final String WE_TAIL_TAKE = "d";
	static final String WE_THROAT_TAKE = "d";
	static final String WE_SINK_SET = "slump";
	static final String WE_SETTLE = "settle_d";
	static final String WE_BURST = "breach_burst";
	private static final String[] BURST_TAKES = {"k1a", "k1b", "k1c", "k1d"};

	private static double burstStep(String take) {
		return switch (take) {
			case "k1a" -> 1.5;
			case "k1b" -> 1.2;
			case "k1c" -> 1.4;
			case "k1d" -> 1.0;
			default -> 0.7;
		};
	}

	private static final double CROAK_AFTER_STEP = 0.45;
	static final boolean WE_CLOSE_TIERS = true;
	static final boolean WE_GRIND = true;
	static final boolean WE_RIM = true;
	static final String WE_GULP = "gulp_d";
	static final boolean WE_VOICE = true;
	private static final String[] VOICE_FAR_TAKES = {"a", "c", "d"};
	private static final String[] VOICE_NEAR_TAKES = {"b", "e"};
	private static final double VOICE_NEAR = 150.0;
	static final double VOICE_TRAVEL_LEN = 8.0;
	private static final double VOICE_RISE_LEAD = 3.0;
	static final double VOICE_CALL_AT = 0.3;
	private static final double VOICE_JAWS_LEAD = 1.4;
	private static final double VOICE_JAWS_MIN = 4.5;
	private static final double VOICE_SPIT_AFTER = 0.3;
	private static final double VOICE_INSIDE_AFTER = 2.5;
	private static final double VOICE_LEAVE_AFTER = 4.5;
	static final double VOICE_BED = 0.45;
	static final double VOICE_RIM_BED = 0.35;
	static final double VOICE_TRAVEL_BED = 0.6;
	private static final double BREACH_BED = 0.4;
	private static final double PRE_HOLE = 0.6;
	private static final double SIGN_HOLE = 1.2;
	private static final double BODY_V = 0.6;
	private static final double HOLE_V = 0.3;
	private static final double HOP_BURST = 0.7;
	static final String WE_GROUND = "real";
	/**
	 * The ground under each run: 0-2 the pass takes a, b, c; 3 the older loop; 4 none. Horizon's developer switch
	 * (`/orbital wormground`) is not in the port, so it stays 0, as Horizon's default.
	 */
	private static final int ground = 0;

	public static int wormground() {
		return ground;
	}

	private static final double PASS_LEN = 12.0;
	private static final double[] PASS_CLOSEST = {5.6, 6.0, 5.2};
	private static final double LEAD_LEN = 8.0;
	private static final double[][] LEAD_V = {{0.56, 0.38, 0.18}, {0.93, 0.40, 0.21}, {0.38, 0.27, 0.17}};
	private static final double VOICE_RISE_BED = 0.4;
	private static final double VOICE_DIVE_BED = 0.6;
	static final String WE_RIDE = "a";

	private static final double SIGN_PEAK = 9.0;
	private static final double SIGN_SHORT_PEAK = 4.5;
	private static final double HIT_AT = 0.10;
	private static final double DIVE_HIT = 5.5;
	private static final double BELLOW_LEAD = 0.45;
	private static final double TAIL_AT = 0.35;
	private static final double GULP_SHUT = 0.85;
	private static final double SPIT_AT = 0.25;
	private static final double RIDE_START = 3.0;
	private static final double RIDE_LOOP = 6.0;
	private static final double RIDE_END_OPEN = 1.1;
	private static final double THROAT_LEN = 8.0;

	private static double breachAt(String take) {
		return switch (take) {
			case "a", "e", "f", "g", "x" -> 0.6;
			case "b" -> 0.25;
			case "c" -> 0.2;
			default -> 0.9;
		};
	}

	private static final double BODY_EVERY = 4.2;
	private static final double V_AIR = 343.0;
	private static final double V_GROUND = 5.0 * 343.0;
	private static final double BIG_APEX = 200.0;
	private static final double WE_LEN = WePath.WE_LEN;

	/** Every file (sounds.json has an event for each). */
	static final String[] WE_FILES = {
		"sign", "sign_short", "move1", "move2", "move3", "breach_a",
		"breach_a_far", "breach_b", "breach_b_far", "breach_c", "breach_c_far", "breach_d",
		"breach_d_far", "breach_e", "breach_e_far", "breach_f", "breach_f_far", "breach_g",
		"breach_g_far", "bite_close", "bite_mid", "slump_close1", "slump_close2", "slump_close3",
		"grind1", "grind2", "grind3", "rim1", "rim2", "rim3",
		"ride_a_start", "ride_a_loop", "ride_a_end", "ride_b_start", "ride_b_loop", "ride_b_end",
		"ride_c_start", "ride_c_loop", "ride_c_end", "tail_d", "settle_d", "gulp_d",
		"throat_d", "sign_rv", "sign_short_rv", "move1_rv", "quake1_rv", "rise_rv",
		"dive_rv", "body1_rv", "tail_in_rv", "spit_rv", "bellow_a_rv", "bite_c_rv",
		"quake1", "quake2", "rise", "body1", "body2", "dive",
		"bellow_a", "bellow_a_far", "bellow_b", "bellow_b_far", "bellow_c", "bellow_c_far",
		"bellow_d", "bellow_d_far", "bite_a", "bite_a_far", "bite_b", "bite_b_far",
		"bite_c", "bite_c_far", "land1", "land2", "tail_a", "tail_b",
		"tail_c", "tail_in", "sink1", "sink2", "sink3", "sink4",
		"sink5", "sink6", "slump1", "slump2", "slump3", "settle",
		"settle_b", "gulp", "gulp_b", "gulp_c", "throat_a", "throat_b",
		"throat_c", "spit", "voice_emerge_a_close", "voice_emerge_a_mid", "voice_emerge_a_far", "voice_emerge_b_close",
		"voice_emerge_b_mid", "voice_emerge_b_far", "voice_emerge_c_close", "voice_emerge_c_mid", "voice_emerge_c_far", "voice_emerge_d_close",
		"voice_emerge_d_mid", "voice_emerge_d_far", "voice_emerge_e_close", "voice_emerge_e_mid", "voice_emerge_e_far", "voice_travel_loop_close",
		"voice_travel_loop_mid", "voice_travel_loop_far", "ground_travel_close", "ground_travel_mid", "ground_travel_far", "ground_hole_close",
		"ground_hole_mid", "ground_thrash_big_a", "ground_thrash_big_b", "ground_thrash_mid_a", "ground_thrash_mid_b", "ground_travel_close_out",
		"ground_travel_mid_out", "ground_travel_far_out", "ground_hole_close_out", "ground_hole_mid_out", "breach_burst_k1a_close_short", "breach_burst_k1a_mid_short",
		"breach_burst_k1a_far_short", "breach_burst_k1b_close_short", "breach_burst_k1b_mid_short", "breach_burst_k1b_far_short", "breach_burst_k1c_close_short", "breach_burst_k1c_mid_short",
		"breach_burst_k1c_far_short", "breach_burst_k1d_close_short", "breach_burst_k1d_mid_short", "breach_burst_k1d_far_short", "ground_pass_a_close_near", "ground_pass_a_close_far",
		"ground_pass_a_mid", "ground_pass_a_far", "ground_pass_b_close_near", "ground_pass_b_close_far", "ground_pass_b_mid", "ground_pass_b_far",
		"ground_pass_c_close_near", "ground_pass_c_close_far", "ground_pass_c_mid", "ground_pass_c_far", "ground_lead_a", "ground_lead_b",
		"ground_lead_c", "voice_pass_a_close", "voice_pass_a_mid", "voice_pass_a_far", "voice_pass_b_close", "voice_pass_b_mid",
		"voice_pass_b_far", "voice_pass_c_close", "voice_pass_c_mid", "voice_pass_c_far", "ground_pass_a_close_near_c1", "ground_pass_a_close_near_c2",
		"ground_pass_a_close_far_c1", "ground_pass_a_close_far_c2", "ground_pass_a_mid_c1", "ground_pass_a_mid_c2", "ground_pass_a_far_c1", "ground_pass_a_far_c2",
		"ground_pass_b_close_near_c1", "ground_pass_b_close_near_c2", "ground_pass_b_close_far_c1", "ground_pass_b_close_far_c2", "ground_pass_b_mid_c1", "ground_pass_b_mid_c2",
		"ground_pass_b_far_c1", "ground_pass_b_far_c2", "ground_pass_c_close_near_c1", "ground_pass_c_close_near_c2", "ground_pass_c_close_far_c1", "ground_pass_c_close_far_c2",
		"ground_pass_c_mid_c1", "ground_pass_c_mid_c2", "ground_pass_c_far_c1", "ground_pass_c_far_c2", "voice_pass_a_close_c1", "voice_pass_a_close_c2",
		"voice_pass_a_mid_c1", "voice_pass_a_mid_c2", "voice_pass_a_far_c1", "voice_pass_a_far_c2", "voice_pass_b_close_c1", "voice_pass_b_close_c2",
		"voice_pass_b_mid_c1", "voice_pass_b_mid_c2", "voice_pass_b_far_c1", "voice_pass_b_far_c2", "voice_pass_c_close_c1", "voice_pass_c_close_c2",
		"voice_pass_c_mid_c1", "voice_pass_c_mid_c2", "voice_pass_c_far_c1", "voice_pass_c_far_c2", "voice_travel_out_close", "voice_travel_out_mid",
		"voice_travel_out_far", "voice_travel_rise_close", "voice_travel_rise_mid", "voice_travel_rise_far", "voice_bellow_close", "voice_bellow_mid",
		"voice_bellow_far", "voice_bite_a_close", "voice_bite_a_mid", "voice_bite_a_far", "voice_bite_b_close", "voice_bite_b_mid",
		"voice_bite_b_far", "voice_swallow_a_close", "voice_swallow_a_mid", "voice_swallow_a_far", "voice_swallow_b_close", "voice_swallow_b_mid",
		"voice_swallow_b_far", "bite_close_dk", "bite_mid_dk", "bite_c_far_dk", "voice_inside", "voice_leave_far",
		"voice_jaws_a_close", "voice_jaws_a_mid", "voice_jaws_a_far", "voice_jaws_b_close", "voice_jaws_b_mid", "voice_jaws_b_far",
		"voice_spit_close", "voice_spit_mid", "voice_spit_far", "breach_burst_k1a_close", "breach_burst_k1a_close_dk", "breach_burst_k1a_mid",
		"breach_burst_k1a_mid_dk", "breach_burst_k1a_far", "breach_burst_k1b_close", "breach_burst_k1b_close_dk", "breach_burst_k1b_mid", "breach_burst_k1b_mid_dk",
		"breach_burst_k1b_far", "breach_burst_k1c_close", "breach_burst_k1c_close_dk", "breach_burst_k1c_mid", "breach_burst_k1c_mid_dk", "breach_burst_k1c_far",
		"breach_burst_k1d_close", "breach_burst_k1d_close_dk", "breach_burst_k1d_mid", "breach_burst_k1d_mid_dk", "breach_burst_k1d_far", "breach_burst_hop_close",
		"breach_burst_hop_close_dk", "breach_burst_hop_mid", "breach_burst_hop_mid_dk", "breach_burst_hop_far"};

	/** The catch's own: never stopped. */
	private static boolean inside(String name) {
		if (name.endsWith("_rv")) {
			name = name.substring(0, name.length() - 3);
		}
		return name.startsWith("gulp") || name.startsWith("throat") || name.startsWith("ride_") || name.equals("spit")
				|| List.of("voice_bite_a_close", "voice_bite_b_close", "voice_inside", "voice_spit_close", "breach_burst_hop_close").contains(name);
	}

	private static List<String> sinkNames() {
		int k = WE_SINK_SET.equals("sink") ? 6 : 3;
		List<String> out = new ArrayList<>();
		for (int i = 1; i <= k; i++) {
			out.add(WE_SINK_SET + i);
		}
		return out;
	}

	// ---- distance ----
	private static double volBig(double d) {
		return Math.min(1.5 / (1.0 + d / 500.0), 1.0);
	}

	private static double volBite(double d) {
		return Math.min(1.9 / (1.0 + d / 500.0), 1.0);
	}

	private static double volSmall(double d) {
		return Math.min(1.3 / (1.0 + d / 350.0), 1.0);
	}

	private static double volQuake(double d) {
		return 0.75 / (1.0 + d / 700.0);
	}

	private static double far(double d) {
		return RustMath.smooth01((d - 250.0) / 450.0);
	}

	private static double[] tiers3(double d) {
		double close = 1.0 - RustMath.smooth01((d - 90.0) / 110.0);
		double farw = RustMath.smooth01((d - 450.0) / 250.0);
		return new double[] {close, Math.max(1.0 - close - farw, 0.0), farw};
	}

	/** The voice's files (round 8). */
	static List<String> voiceFiles() {
		List<String> stems = new ArrayList<>();
		for (String t : new String[] {"a", "b", "c", "d", "e"}) {
			stems.add("voice_emerge_" + t);
		}
		stems.addAll(List.of("voice_travel_loop", "voice_travel_rise", "voice_bellow", "voice_bite_a", "voice_bite_b", "voice_swallow_a",
				"voice_swallow_b", "voice_jaws_a", "voice_jaws_b", "voice_spit"));
		List<String> v = new ArrayList<>();
		for (String s : stems) {
			for (String t : new String[] {"close", "mid", "far"}) {
				v.add(s + "_" + t);
			}
		}
		v.add("voice_inside");
		v.add("voice_leave_far");
		return v;
	}

	private static void voiceTiers(Cues c, double t, String stem, double v, double d, double pitch) {
		double[] w = tiers3(d);
		c.play(t, stem + "_close", v * w[0], pitch);
		c.play(t, stem + "_mid", v * w[1], pitch);
		c.play(t, stem + "_far", v * w[2], pitch);
	}

	private static void voiceStop(Cues c, double t, String stem) {
		for (String tier : new String[] {"close", "mid", "far"}) {
			c.stop(t, stem + "_" + tier);
		}
	}

	private static double emergeCore(String take) {
		return switch (take) {
			case "a" -> 4.9;
			case "b" -> 4.3;
			case "c" -> 3.9;
			case "d" -> 2.6;
			default -> 4.8;
		};
	}

	private static final double CALL_SLIP = 1.5;
	private static final double CALL_CORE = 5.6;
	private static final double BITE_CORE = 2.0;

	/** When arch `k`'s call starts (NaN: it has no hold); `croakEnd` NaN for none. */
	private static double callAt(WeGeo geo, WePath path, int k, double[] me, double croakEnd) {
		WeArch a = path.arches.get(k);
		if (a.hold == null) {
			return Double.NaN;
		}
		double t = a.hold[0] + Math.min(dist(geo, head3(path.point(a.s0 + a.hold[2])), me) / V_AIR, 0.6) - VOICE_CALL_AT;
		return Double.isNaN(croakEnd) ? t : Math.max(t, Math.min(croakEnd + 0.1, t + CALL_SLIP));
	}

	private static double[] head3(double[] p) {
		return new double[] {p[0], p[1], p[2]};
	}

	/** Arch `k`'s croak: its take, when it starts, when its phrase is over. */
	private record Emerge(String take, double start, double end) {}

	private static Emerge emergePlan(WeGeo geo, WePath path, int k, double[] me) {
		if (k >= path.arches.size()) {
			return null;
		}
		WeArch a = path.arches.get(k);
		boolean big = a.hold != null || a.apex >= BIG_APEX;
		if (!(WE_VOICE && big)) {
			return null;
		}
		double dOut = dist(geo, a.from, me);
		double start = a.tOut + dOut / V_AIR + CROAK_AFTER_STEP;
		double next = a.hold != null ? callAt(geo, path, k, me, Double.NaN) + CALL_SLIP : a.tIn + dist(geo, a.to, me) / V_AIR;
		double room = next - start - 0.1;
		String first = voiceEmergeTake(geo.seed, k, dOut < VOICE_NEAR);
		String take;
		if (emergeCore(first) <= room) {
			take = first;
		} else {
			take = "d";
			double best = Double.NEGATIVE_INFINITY;
			for (String t : new String[] {"a", "e", "b", "c", "d"}) {
				if (emergeCore(t) <= room && emergeCore(t) >= best) {
					best = emergeCore(t);
					take = t;
				}
			}
		}
		double coreEnd = start + emergeCore(take);
		return new Emerge(take, start, coreEnd <= next ? Math.min(coreEnd + 0.5, next) : next);
	}

	private static void voiceCut(Cues c, double t, String keep) {
		for (String f : voiceFiles()) {
			if (!f.startsWith(keep)) {
				c.stop(t, f);
			}
		}
	}

	private static String voiceEmergeTake(int seed, int k, boolean near) {
		return near ? VOICE_NEAR_TAKES[Integer.remainderUnsigned(seed + k, 2)] : VOICE_FAR_TAKES[Integer.remainderUnsigned(seed + k, 3)];
	}

	private static double bed(double g) {
		return WE_VOICE ? g : 1.0;
	}

	private static double nearness(double d) {
		return 1.0 - RustMath.smooth01((d - 40.0) / 130.0);
	}

	private static double farSky(double d) {
		return RustMath.smooth01((d - 300.0) / 500.0);
	}

	/** How far `at` (from the origin) is from the player `me` (in the world). */
	private static double dist(WeGeo geo, double[] at, double[] me) {
		double x = geo.origin[0] + at[0] - me[0], y = geo.origin[1] + at[1] - me[1], z = geo.origin[2] + at[2] - me[2];
		return Math.sqrt(Math.pow(x, 2) + Math.pow(y, 2) + Math.pow(z, 2));
	}

	/** The events, built up; a cue too quiet to hear is left out. */
	private static final class Cues {
		final List<Plan.Ev> ev = new ArrayList<>();

		void play(double t, String name, double volume, double pitch) {
			if (volume > 0.003) {
				float vol = (float) RustMath.maxMin(volume, 0.0, 1.0);
				float p = (float) RustMath.maxMin(pitch, 0.5, 2.0);
				ev.add(new Plan.Ev((float) Math.max(t, 0.0), "playsound orbitallaser:worldeater." + name + " master @s ~ ~ ~ " + Plan.num(vol) + " " + Plan.f2(p), null));
			}
		}

		void pair(double t, String name, double volume, double share, double pitch) {
			play(t, name, volume * (1.0 - share), pitch);
			play(t, name + "_far", volume * share, pitch);
		}

		void stop(double t, String name) {
			ev.add(new Plan.Ev((float) Math.max(t, 0.0), "stopsound @s * orbitallaser:worldeater." + name, null));
		}
	}

	private static double h(WeGeo geo, int i, int k) {
		return RustMath.mh(i, geo.seed, 0x3e50 + k);
	}

	// ---- the API ----

	/** Everything the path implies, for every arch it has now. */
	public static List<Plan.Ev> weCues(WeGeo geo, WePath path, double[] me) {
		List<Plan.Ev> ev = new ArrayList<>();
		for (int k = 0; k < path.arches.size(); k++) {
			ev.addAll(weArchCues(geo, path, k, me));
		}
		ev.addAll(weLastTails(geo, path, me));
		return ev;
	}

	/** The tails whose times only the last arch's going-on settles; call it once no more arches will be appended. */
	public static List<Plan.Ev> weLastTails(WeGeo geo, WePath path, double[] me) {
		Cues c = new Cues();
		if (!path.arches.isEmpty()) {
			WeArch last = path.arches.get(path.arches.size() - 1);
			tails(c, geo, path, me, last.s1(), Double.POSITIVE_INFINITY);
			double d = dist(geo, last.to, me);
			c.play(path.timeAt(last.s1() + WE_LEN) - HIT_AT + d / V_AIR + 0.8, WE_SETTLE, 0.7 * volBig(d), 0.92);
			if (WE_VOICE) {
				double t = last.tIn + d / V_AIR + VOICE_LEAVE_AFTER;
				c.play(t, "voice_leave_far", 0.6, 1.0);
			}
		}
		return c.ev;
	}

	private static void tails(Cues c, WeGeo geo, WePath path, double[] me, double lo, double hi) {
		for (int j = 0; j < path.arches.size(); j++) {
			WeArch a = path.arches.get(j);
			double sOut = a.s0 + WE_LEN;
			if (sOut > lo && sOut <= hi) {
				double d = dist(geo, a.from, me);
				c.play(path.timeAt(sOut) - TAIL_AT + d / V_AIR, "tail_" + WE_TAIL_TAKE, 0.85 * volSmall(d), 0.95 + 0.1 * h(geo, j, 3));
			}
			double sIn = a.s1() + WE_LEN;
			if (sIn > lo && sIn <= hi) {
				double d = dist(geo, a.to, me);
				c.play(path.timeAt(sIn) - HIT_AT + d / V_AIR, "tail_in", 1.2 * volSmall(d), 1.0);
			}
		}
	}

	/** Arch `k`'s own sounds (for an arch appended during the strike, call it right after `push`). */
	public static List<Plan.Ev> weArchCues(WeGeo geo, WePath path, int k, double[] me) {
		return weArchCuesAt(geo, path, k, me, Double.NEGATIVE_INFINITY);
	}

	/** As `weArchCues`, for an arch appended at `now`: its run's ground and croak start no earlier. */
	public static List<Plan.Ev> weArchCuesAt(WeGeo geo, WePath path, int k, double[] me, double now) {
		Cues c = new Cues();
		if (k >= path.arches.size()) {
			return c.ev;
		}
		WeArch a = path.arches.get(k);
		WeRun run = path.runs().get(k);
		boolean big = a.hold != null || a.apex >= BIG_APEX;
		int ki = k;
		double hopPitch = big ? 1.0 : 1.06 + 0.09 * h(geo, ki, 1);
		double hopVol = big ? 1.0 : 0.8;

		double dOut = dist(geo, a.from, me);
		double heard = a.tOut + dOut / V_AIR - HIT_AT;
		runCues(c, geo, path, k, heard, me, now);
		c.play(a.tOut + dOut / V_AIR - HIT_AT, "quake" + (1 + k % 2), volQuake(dOut) * hopVol * BREACH_BED, hopPitch);
		double bp = new double[] {1.0, 0.94, 1.06}[k % 3] * hopPitch;
		double tb = a.tOut + dOut / V_AIR - breachAt(WE_BREACH_TAKE) / bp;
		double step = a.tOut + dOut / V_AIR;
		Emerge em = emergePlan(geo, path, k, me);
		boolean croak = em != null;
		if (em != null) {
			voiceTiers(c, em.start, "voice_emerge_" + em.take, volBig(dOut), dOut, 1.0);
			if (em.start + emergeCore(em.take) > em.end + 0.01) {
				voiceStop(c, em.end, "voice_emerge_" + em.take);
			}
		}
		if (WE_BREACH_TAKE.equals("x")) {
			String take = BURST_TAKES[Integer.remainderUnsigned(geo.seed + ki, 4)];
			double[] w = tiers3(dOut);
			double v = volBig(dOut) * (big ? 1.0 : HOP_BURST);
			boolean shortRoll = !croak && a.tIn + dist(geo, a.to, me) / V_AIR - step < 6.0;
			String dk = croak ? "_dk" : shortRoll ? "_short" : "";
			double t0 = step - burstStep(take);
			c.play(t0, WE_BURST + "_" + take + "_close" + dk, v * w[0], 1.0);
			c.play(t0, WE_BURST + "_" + take + "_mid" + dk, v * w[1], 1.0);
			c.play(t0, WE_BURST + "_" + take + "_far" + (shortRoll ? "_short" : ""), v * w[2], 1.0);
		} else {
			c.pair(tb, "breach_" + WE_BREACH_TAKE, volBig(dOut) * hopVol, far(dOut), bp);
		}
		c.play(a.tOut + 0.3 + dOut / V_AIR, "rise", 0.9 * volBig(dOut) * hopVol * VOICE_RISE_BED, hopPitch);

		double callEnd = em == null ? Double.NEGATIVE_INFINITY : em.end;
		if (a.hold != null) {
			double dSky = dist(geo, head3(path.point(a.s0 + a.hold[2])), me);
			c.pair(a.hold[0] - BELLOW_LEAD + Math.min(dSky / V_AIR, 0.6), "bellow_" + WE_BELLOW_TAKE, volBig(dSky) * bed(VOICE_BED), farSky(dSky), 1.0);
			if (WE_VOICE) {
				double tc = callAt(geo, path, k, me, em == null ? Double.NaN : em.start + emergeCore(em.take));
				voiceTiers(c, tc, "voice_bellow", volBig(dSky), dSky, 1.0);
				callEnd = tc + CALL_CORE;
			}
		}

		double dIn = dist(geo, a.to, me);
		double landed = a.tIn + dIn / V_AIR - HIT_AT;
		double room = a.tIn - (a.hold != null ? a.hold[1] - 1.0 : a.tOut + 1.0);
		double divePitch = Math.max(DIVE_HIT / Math.max(room, 0.1), 1.0) * hopPitch;
		if (divePitch <= 1.4 * hopPitch + 1e-9) {
			double diveV = a.hold != null ? bed(VOICE_DIVE_BED) : 1.0;
			c.play(landed + HIT_AT - PRE_HOLE - DIVE_HIT / divePitch, "dive", 0.9 * volBite(dIn) * hopVol * diveV, divePitch);
		}
		c.play(landed, "quake" + (2 - k % 2), volQuake(dIn) * hopVol, hopPitch);
		thud(c, landed + HIT_AT, dIn, (big ? 1.0 : 0.8) * volBite(dIn));
		if (big) {
			double jawT = landed + HIT_AT - VOICE_JAWS_LEAD;
			if (WE_VOICE && a.tIn - a.tOut >= VOICE_JAWS_MIN && jawT >= callEnd + 0.3) {
				voiceTiers(c, jawT, "voice_jaws_" + new String[] {"a", "b"}[Integer.remainderUnsigned(geo.seed + ki, 2)], volBite(dIn), dIn, 1.0);
			}
			if (WE_VOICE) {
				if (callEnd > landed + HIT_AT && a.hold != null) {
					voiceStop(c, landed + HIT_AT, "voice_bellow");
				}
				voiceTiers(c, landed + HIT_AT, "voice_bite_" + new String[] {"a", "b"}[Integer.remainderUnsigned(geo.seed + ki, 2)], volBite(dIn), dIn, 1.0);
			}
			if (WE_CLOSE_TIERS && WE_BITE_TAKE.equals("c")) {
				double[] w = tiers3(dIn);
				double vb = volBite(dIn) * bed(VOICE_BED);
				String dk = WE_VOICE ? "_dk" : "";
				c.play(landed, "bite_close" + dk, vb * w[0], 1.0);
				c.play(landed, "bite_mid" + dk, vb * w[1], 1.0);
				c.play(landed, "bite_c_far" + dk, vb * w[2], 1.0);
			} else {
				c.pair(landed, "bite_" + WE_BITE_TAKE, volBite(dIn), far(dIn), 1.0);
			}
		} else {
			int small = 0;
			for (int j = 0; j < k; j++) {
				WeArch b = path.arches.get(j);
				if (b.hold == null && b.apex < BIG_APEX) {
					small++;
				}
			}
			c.play(landed, "land" + (1 + small % 2), 0.6 * volBite(dIn), 0.95 + 0.12 * h(geo, ki, 2));
		}

		if (!WE_GROUND.isEmpty()) {
			double nearOut = 1.0 - RustMath.smooth01((dOut - 120.0) / 160.0);
			if (nearOut > 0.0) {
				c.play(step - 1.2, "ground_thrash_big_" + new String[] {"a", "b"}[Integer.remainderUnsigned(geo.seed + ki, 2)], 0.8 * nearOut, 1.0);
			}
			groundLoop(c, "ground_hole", step + 1.0, run.tailOut() + dOut / V_AIR, dOut, HOLE_V * volBig(dOut), false);
			double nearIn = 1.0 - RustMath.smooth01((dIn - 120.0) / 160.0);
			if (nearIn > 0.0) {
				c.play(landed + HIT_AT + 0.3, "ground_thrash_mid_" + new String[] {"a", "b"}[Integer.remainderUnsigned(geo.seed + ki + 1, 2)], 0.6 * nearIn, 1.0);
			}
		}

		rim(c, geo, a.from, a.tOut + 0.8, run.tailOut(), 2 * ki, me, a.tOut + 6.0);
		rim(c, geo, a.to, a.tIn + 0.8, run.tailIn(), 2 * ki + 1, me, a.tIn + 4.0);

		double dMid = dist(geo, head3(path.point(a.s0 + 0.5 * a.len)), me);
		List<double[]> bs = bodyStarts(a.tIn + 0.4 + dMid / V_AIR, run.tailIn() - 1.0 + dMid / V_AIR, hits(geo, path, me));
		for (int j = 0; j < bs.size(); j++) {
			double[] tp = bs.get(j);
			c.play(tp[0], "body" + (1 + (j + ki) % 2), BODY_V * volBig(dMid), tp[1] * (1.0 - 0.03 * (j % 3)));
		}

		double lo = k == 0 ? Double.NEGATIVE_INFINITY : path.arches.get(k - 1).s1();
		tails(c, geo, path, me, lo, a.s1());
		return c.ev;
	}

	private static void runCues(Cues c, WeGeo geo, WePath path, int k, double heard, double[] me, double now) {
		WeArch a = path.arches.get(k);
		double dOut = dist(geo, a.from, me);
		WeTunnel tun = path.tunnels().get(k);
		if (WE_VOICE) {
			double from = Math.max(tun.headIn(), 0.0) + (k == 0 ? 0.0 : 0.8);
			if (k > 0) {
				WeArch p = path.arches.get(k - 1);
				Emerge e = emergePlan(geo, path, k - 1, me);
				if (e != null) {
					from = Math.max(from, e.end + 1.0);
				}
				if (p.hold != null || p.apex >= BIG_APEX) {
					from = Math.max(from, p.tIn + dist(geo, p.to, me) / V_AIR + BITE_CORE + 0.5);
				}
			}
			double notBefore = now;
			if (k > 0) {
				WeArch p = path.arches.get(k - 1);
				notBefore = Math.max(now, p.tOut + dist(geo, p.from, me) / V_AIR + 1.0);
			}
			travel(c, geo, path, from, a.tOut + dOut / V_AIR, me, notBefore);
		}
		if (k == 0) {
			double p = RustMath.maxMin(SIGN_PEAK / Math.max(heard - SIGN_HOLE, 0.1), 1.0, 1.2);
			c.play(heard - SIGN_HOLE - SIGN_PEAK / p, "sign", volBig(dOut) * bed(VOICE_TRAVEL_BED), p);
			double t = Math.max(tun.headIn(), 0.0);
			int n = 0;
			while (t + 2.0 < a.tOut) {
				grind(c, geo, path, Math.min(t + 2.0, a.tOut - 0.3), t, n, me);
				t += 3.0;
				n++;
			}
			return;
		}
		double start = tun.headIn() + 1.0;
		double room = heard - SIGN_HOLE - start;
		if (room < SIGN_SHORT_PEAK) {
			double p = Math.min(SIGN_SHORT_PEAK / Math.max(room, 0.1), 1.6);
			c.play(heard - SIGN_HOLE - SIGN_SHORT_PEAK / p, "sign_short", volBig(dOut) * bed(VOICE_TRAVEL_BED), p);
			return;
		}
		double end = heard - SIGN_HOLE - SIGN_SHORT_PEAK + 1.5;
		double t = start;
		int n = 0;
		while (t + 1.0 < end) {
			WeMound m = path.mound(Math.min(t + 2.0, a.tOut));
			double d = dist(geo, m.at(), me);
			c.play(t + d / V_GROUND, "move" + (1 + (n + 3 * k) % 3), 0.9 * volBig(d) * bed(VOICE_TRAVEL_BED), 0.97 + 0.06 * h(geo, n + 16 * k, 4));
			grind(c, geo, path, Math.min(t + 2.0, a.tOut), t, n + 16 * k, me);
			t += 3.0;
			n++;
		}
		c.play(heard - SIGN_HOLE - SIGN_SHORT_PEAK, "sign_short", volBig(dOut) * bed(VOICE_TRAVEL_BED), 1.0);
	}

	private static List<Double> hits(WeGeo geo, WePath path, double[] me) {
		List<Double> out = new ArrayList<>();
		for (WeArch a : path.arches) {
			out.add(a.tOut + dist(geo, a.from, me) / V_AIR);
			out.add(a.tIn + dist(geo, a.to, me) / V_AIR);
		}
		return out;
	}

	private static List<double[]> bodyStarts(double from, double until, List<Double> hits) {
		final double len = 7.0;
		List<double[]> out = new ArrayList<>();
		double t = from;
		while (t < until) {
			double h = Double.POSITIVE_INFINITY;
			for (double x : hits) {
				if (x > t && x < t + len - 0.5) {
					h = Math.min(h, x);
				}
			}
			if (Double.isInfinite(h)) {
				out.add(new double[] {t, 1.0});
				t += BODY_EVERY;
			} else {
				double start = Math.max(h - len, t - 0.3);
				double p = len / (h - start);
				if (p <= 1.25) {
					boolean ok = out.isEmpty();
					if (!ok) {
						double[] l = out.get(out.size() - 1);
						ok = l[0] + len / l[1] < h - 0.5;
					}
					if (ok) {
						out.add(new double[] {start, p});
					}
				}
				t = h + 0.3;
			}
		}
		return out;
	}

	private static void thud(Cues c, double t, double d, double v) {
		double[] w = tiers3(d);
		double t0 = t - burstStep("hop");
		c.play(t0, WE_BURST + "_hop_close", v * w[0], 1.0);
		c.play(t0, WE_BURST + "_hop_mid", v * w[1], 1.0);
		c.play(t0, WE_BURST + "_hop_far", v * w[2], 1.0);
	}

	private static void groundLoop(Cues c, String stem, double from, double until, double d, double v, boolean hasFar) {
		final double len = 10.0;
		double span = until - from;
		if (span < 4.0 || v <= 0.0) {
			return;
		}
		int n = Math.max((int) RustMath.round(span / len), 1);
		double p = RustMath.maxMin(n * len / span, 0.89, 1.12);
		double[] w = tiers3(d);
		double cw = w[0], mw = w[1], fw = w[2];
		if (!hasFar) {
			mw = mw + fw;
			fw = 0.0;
		}
		double t = Math.max(until - n * len / p, from - 0.5);
		for (int i = 0; i < n; i++) {
			String out = i + 1 == n ? "_out" : "";
			c.play(t, stem + "_close" + out, v * cw, p);
			c.play(t, stem + "_mid" + out, v * mw, p);
			if (hasFar) {
				c.play(t, stem + "_far" + out, v * fw, p);
			}
			t += len / p;
		}
	}

	private static void travel(Cues c, WeGeo geo, WePath path, double from, double until, double[] me, double now) {
		double riseAt = until - VOICE_RISE_LEAD;
		from = Math.max(from, now);
		int mode = wormground();
		if (mode <= 2) {
			pass(c, geo, path, from, until, me, mode, now);
		} else {
			croakLoops(c, geo, path, from, until, me, 1.0);
			if (mode == 3 && !WE_GROUND.isEmpty()) {
				double d = dist(geo, path.mound(Math.max(0.5 * (from + until), 0.0)).at(), me);
				groundLoop(c, "ground_travel", from, until + 1.0, d, 0.6 * volBig(d), true);
			}
		}
		if (riseAt >= from - 0.5) {
			double d = dist(geo, path.mound(Math.max(until, 0.0)).at(), me);
			voiceTiers(c, riseAt + d / V_GROUND, "voice_travel_rise", 0.95 * volBig(d), d, 1.0);
		}
	}

	private static void croakLoops(Cues c, WeGeo geo, WePath path, double from, double until, double[] me, double gain) {
		double span = until - from;
		if (span < VOICE_TRAVEL_LEN * 0.8) {
			return;
		}
		int n = Math.max((int) RustMath.round(span / VOICE_TRAVEL_LEN), 1);
		double p = RustMath.maxMin(n * VOICE_TRAVEL_LEN / span, 0.89, 1.12);
		double t = until - n * VOICE_TRAVEL_LEN / p;
		for (int i = 0; i < n; i++) {
			double midT = Math.min(t + VOICE_TRAVEL_LEN / p / 2.0, until);
			double d = dist(geo, path.mound(Math.max(midT, 0.0)).at(), me);
			double[] w = tiers3(d);
			double v = 0.9 * volBig(d) * gain;
			String f = i + 1 == n ? "voice_travel_out" : "voice_travel_loop";
			c.play(t + d / V_GROUND, f + "_close", v * w[0], p);
			c.play(t + d / V_GROUND, f + "_mid", v * w[1], p);
			c.play(t + d / V_GROUND, f + "_far", v * w[2], p);
			t += VOICE_TRAVEL_LEN / p;
		}
	}

	/** Where a run passes nearest the player: [when that is heard, how near]. */
	private static double[] closest(WeGeo geo, WePath path, double from, double until, double[] me) {
		double bt = until, bd = Double.POSITIVE_INFINITY;
		double t = Math.max(from, 0.0);
		while (t <= until) {
			WeMound m = path.mound(t);
			if (m.arch() >= 0) {
				double d = dist(geo, m.at(), me);
				if (d < bd) {
					bt = t + d / V_AIR;
					bd = d;
				}
			}
			t += 0.1;
		}
		if (Double.isInfinite(bd)) {
			bt = until;
			bd = dist(geo, path.mound(Math.max(until, 0.0)).at(), me);
		}
		return new double[] {bt, bd};
	}

	private static void pass(Cues c, WeGeo geo, WePath path, double from, double until, double[] me, int tk, double now) {
		String x = new String[] {"a", "b", "c"}[tk];
		double mark = PASS_CLOSEST[tk];
		double[] hd = closest(geo, path, from, until, me);
		double hc = hd[0], dc = hd[1];
		double dBreach = dist(geo, path.mound(Math.max(until, 0.0)).at(), me);
		String tier;
		int ti;
		if (dc < 150.0) {
			tier = dBreach < 150.0 ? "close_near" : "close_far";
			ti = 2;
		} else if (dc < 400.0) {
			tier = "mid";
			ti = 1;
		} else {
			tier = "far";
			ti = 0;
		}
		double v = volBig(dc);
		double lv = v * LEAD_V[tk][ti];
		if (until - from < 1.0) {
			return;
		}
		double lowest = Math.max(Math.max(now, 0.0), from - 6.0);
		double cStart = 0, cP = 0, cLen = 0;
		String cSfx = null;
		double[] cuts = {0.0, mark - 2.5, mark};
		String[] sfxs = {"", "_c1", "_c2"};
		for (int i = 0; i < 3; i++) {
			double m = mark - cuts[i], len = PASS_LEN - cuts[i];
			double want = (len - m) / Math.max(until - hc, 0.01);
			double p = RustMath.maxMin(want, 0.89, 1.12);
			double start = want >= 0.89 ? until - len / p : hc - m / p;
			if (start < lowest) {
				p = 1.12;
				start = until - len / p;
			}
			if (start >= lowest) {
				cStart = start;
				cP = p;
				cLen = len;
				cSfx = sfxs[i];
				break;
			}
		}
		if (cSfx == null) {
			lead(c, x, from, until, lv, geo, path, me);
			return;
		}
		double vc = 0.9 * volBig(dc);
		double[] w = tiers3(dc);
		c.play(cStart, "ground_pass_" + x + "_" + tier + cSfx, v, cP);
		c.play(cStart, "voice_pass_" + x + "_close" + cSfx, vc * w[0], cP);
		c.play(cStart, "voice_pass_" + x + "_mid" + cSfx, vc * w[1], cP);
		c.play(cStart, "voice_pass_" + x + "_far" + cSfx, vc * w[2], cP);
		if (cStart - from > 1.0 && cSfx.isEmpty()) {
			lead(c, x, from, cStart + 0.5, lv, geo, path, me);
		}
		double end = cStart + cLen / cP;
		if (until - end > 1.0) {
			lead(c, x, end - 0.5, until, lv, geo, path, me);
		}
	}

	private static final double PASS_CROAK_FAR_DB = -12.0;

	private static void lead(Cues c, String x, double from, double until, double v, WeGeo geo, WePath path, double[] me) {
		double span = until - from;
		if (span < 1.0) {
			return;
		}
		int n = Math.max((int) RustMath.round(span / LEAD_LEN), 1);
		double p = RustMath.maxMin(n * LEAD_LEN / span, 0.89, 1.12);
		double t = until - n * LEAD_LEN / p;
		for (int i = 0; i < n; i++) {
			c.play(t, "ground_lead_" + x, v, p);
			t += LEAD_LEN / p;
		}
		croakLoops(c, geo, path, from, until, me, Math.pow(10.0, PASS_CROAK_FAR_DB / 20.0));
	}

	private static void grind(Cues c, WeGeo geo, WePath path, double atT, double t, int n, double[] me) {
		if (!WE_GRIND || WE_VOICE) {
			return;
		}
		double d = dist(geo, path.mound(atT).at(), me);
		c.play(t + d / V_GROUND, "grind" + (1 + Integer.remainderUnsigned(n + geo.seed, 3)), 0.95 * nearness(d), 0.95 + 0.1 * h(geo, n, 7));
	}

	private static void rim(Cues c, WeGeo geo, double[] at, double from, double until, int seed, double[] me, double phraseUntil) {
		if (!WE_RIM) {
			return;
		}
		double d = dist(geo, at, me);
		double near = nearness(d);
		if (near < 0.01) {
			return;
		}
		double t = from;
		int n = 0;
		while (t + 1.5 < until) {
			double ease = 0.45 + 0.55 * Math.exp(-(t - from) / 8.0);
			double duck = WE_VOICE && t < phraseUntil ? 0.5 : 1.0;
			c.play(t + d / V_AIR, "rim" + (1 + (n + seed) % 3), 0.7 * near * ease * bed(VOICE_RIM_BED) * duck, 0.95 + 0.1 * h(geo, n + 32 * seed, 8));
			t += 4.0;
			n++;
		}
	}

	/** One ring of a tunnel giving way at `t`, at `at`; `ring` numbers the rings over the whole strike. */
	public static List<Plan.Ev> weSinkCue(WeGeo geo, double t, double[] at, int ring, double[] me) {
		Cues c = new Cues();
		double d = dist(geo, at, me);
		List<String> names = sinkNames();
		int vi = sinkVariant(geo.seed, ring, names.size());
		double v = (0.85 + 0.2 * h(geo, ring, 5)) * volSmall(d), p = 0.9 + 0.18 * h(geo, ring, 6);
		t = t + d / V_AIR - HIT_AT;
		if (WE_CLOSE_TIERS && WE_SINK_SET.equals("slump")) {
			double cw = tiers3(d)[0];
			c.play(t, "slump_close" + (vi + 1), v * cw, p);
			c.play(t, names.get(vi), v * (1.0 - cw), p);
		} else {
			c.play(t, names.get(vi), v, p);
		}
		return c.ev;
	}

	private static int sinkVariant(int seed, int ring, int count) {
		return Integer.remainderUnsigned(Integer.remainderUnsigned(seed, count) + (count - 1) * (ring % count), count);
	}

	/** After the last ring of the strike: the land settling, the middle of what caved at `at`, from `t`. */
	public static List<Plan.Ev> weSettleCue(WeGeo geo, double t, double[] at, double[] me) {
		Cues c = new Cues();
		double d = dist(geo, at, me);
		c.play(t + d / V_AIR, WE_SETTLE, 0.9 * volBig(d), 1.0);
		return c.ev;
	}

	/** Caught: the jaws shut over the player at `tClose`; spat out at `tSpit`. */
	public static List<Plan.Ev> weCaughtCues(double tClose, double tSpit) {
		Cues c = new Cues();
		c.play(tClose - GULP_SHUT, WE_GULP, bed(VOICE_BED), 1.0);
		c.play(tClose - burstStep("hop"), WE_BURST + "_hop_close", 1.0, 0.92);
		c.play(tSpit - burstStep("k1d"), WE_BURST + "_k1d_close", 1.0, 1.0);
		if (WE_VOICE) {
			String tk = new String[] {"a", "b"}[((int) (tClose * 20.0)) % 2];
			voiceCut(c, tClose, "voice_bite_" + tk);
			c.play(tClose, "voice_bite_" + tk + "_close", 1.0, 1.0);
			if (tSpit - tClose > VOICE_INSIDE_AFTER + 4.0) {
				voiceCut(c, tClose + VOICE_INSIDE_AFTER, "voice_inside");
				c.play(tClose + VOICE_INSIDE_AFTER, "voice_inside", 0.85, 1.0);
			}
			voiceCut(c, tSpit + VOICE_SPIT_AFTER, "voice_spit");
			c.play(tSpit + VOICE_SPIT_AFTER, "voice_spit_close", 1.0, 1.0);
		}
		double t = tClose + 0.5;
		while (t < tSpit - 0.3) {
			c.play(t, "throat_" + WE_THROAT_TAKE, (WE_RIDE.isEmpty() ? 0.9 : 0.45) * bed(VOICE_BED), 1.0);
			t += THROAT_LEN;
		}
		if (!WE_RIDE.isEmpty() && tSpit - RIDE_END_OPEN > tClose + RIDE_START) {
			c.play(tClose, "ride_" + WE_RIDE + "_start", 1.0, 1.0);
			double open = tSpit - RIDE_END_OPEN;
			double tt = tClose + RIDE_START;
			int k = 0;
			while (tt < open) {
				double p = new double[] {0.95, 1.06, 1.12}[Math.min(k, 2)];
				c.play(tt, "ride_" + WE_RIDE + "_loop", 1.0, p);
				tt += RIDE_LOOP / p;
				k++;
			}
			c.play(open, "ride_" + WE_RIDE + "_end", 0.35, 1.0);
		}
		c.play(tSpit - SPIT_AT, "spit", 0.6, 1.0);
		c.stop(tSpit - SPIT_AT + 0.12, "throat_" + WE_THROAT_TAKE);
		if (!WE_RIDE.isEmpty()) {
			c.stop(tSpit - RIDE_END_OPEN, "ride_" + WE_RIDE + "_loop");
		}
		double shut = tClose + 0.02;
		for (String n : WE_FILES) {
			if (!inside(n)) {
				c.stop(shut, n);
			}
		}
		List<String> starting = new ArrayList<>(List.of("body1", "body2", "tail_in", "move1", "move2", "move3", "sign_short"));
		starting.add("tail_" + WE_TAIL_TAKE);
		starting.addAll(sinkNames());
		double ts = tClose + 0.25;
		while (ts < tSpit - SPIT_AT - 0.1) {
			for (String n : starting) {
				c.stop((float) ts, n);
			}
			ts += 0.25;
		}
		return c.ev;
	}
}
