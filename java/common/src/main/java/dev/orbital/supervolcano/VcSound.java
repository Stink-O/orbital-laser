package dev.orbital.supervolcano;

import static dev.orbital.util.RustMath.clamp;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.pcg;
import static dev.orbital.util.RustMath.smooth;
import static dev.orbital.util.SoundMath.soundFrom;
import static dev.orbital.supervolcano.VolcanoPlan.VC_COLLAPSE;
import static dev.orbital.supervolcano.VolcanoPlan.VC_CRACK;
import static dev.orbital.supervolcano.VolcanoPlan.VC_DARK;
import static dev.orbital.supervolcano.VolcanoPlan.VC_ERUPT;
import static dev.orbital.supervolcano.VolcanoPlan.VC_HIT;
import static dev.orbital.supervolcano.VolcanoPlan.VC_HUSH;
import static dev.orbital.supervolcano.VolcanoPlan.VC_LEN;
import static dev.orbital.supervolcano.VolcanoPlan.VC_LIFT;
import static dev.orbital.supervolcano.VolcanoPlan.VC_LIGHT;
import static dev.orbital.supervolcano.VolcanoPlan.VC_RED;
import static dev.orbital.supervolcano.VolcanoPlan.VC_RING;
import static dev.orbital.supervolcano.VolcanoPlan.VC_SWELL;

import dev.orbital.Plan;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The Supervolcano's sounds (vc_sound.rs): what plays when, as tools/sounds_volcano.py builds them. Everything from the vent is
 * late by the distance (343 blocks a second); what comes through the ground, five times sooner. The mount (4.5 to 17 s) is the
 * exception: all of it stops dead at the hush with the picture. The plan asks where the player is as each part comes due
 * (`live`: the Rust's `get_player()`, `me` when there is none).
 *
 * Deviation: the Rust's `Act::Sound` (a point or none) is a `playsound` command, at the player or at the point; `Act::Cmd` of
 * a `stopsound` is the same command.
 */
public final class VcSound {
	private VcSound() {}

	private static final float VC_FOOT = 56.0f;
	private static final double VC_WALL = 300.0;
	private static final double VC_SPREAD = 28.0;
	private static final double VC_HU = 1500.0;

	private static final float[] VC_RISES = {6.0f, 11.0f, 17.0f};
	private static final float[] VC_INS = {14.0f, 9.0f, 5.0f};
	private static final float VC_FAR = 22.0f;
	private static final float VC_LEAD = 0.02f;
	private static final float VC_CUT = 0.05f;
	private static final float[] VC_FRONTS = {1.6f, 2.3f, 3.2f, 4.5f};
	private static final float VC_DROP = 3.0f;
	private static final float VC_AFTER_AT = 66.3f;
	private static final float VC_PATTER_AT = 70.3f;
	private static final float VC_ROLL = 8.0f;
	private static final float[] VC_WHISTLES = {3.2f, 4.2f, 2.6f};
	private static final float[] VC_ROCKFALLS = {3.2f, 4.0f, 4.8f};
	private static final float VC_CRACK_LEN = 2.2f;
	private static final float SAT_LAND_LEN = 6.0f;
	private static final float VC_CREAK_LEN = 2.4f;

	private static final double GROUND_V = 1715.0;
	private static final double NEAR = 230.0;
	private static final double NEAR_STONES = 120.0;
	private static final double NEAR_FRONT = 140.0;

	public static final double FLASH_DT = 0.13;

	private static String ev(String name) {
		return "orbitallaser:supervolcano." + name;
	}

	private static String numF(float v) {
		return new BigDecimal(Float.toString(v)).toPlainString();
	}

	/** A sound at the player's ears. */
	private static void play(Plan p, float t, String name, double volume, float pitch) {
		float v = (float) clamp(volume, 0.0, 1.0);
		if (v > 0.0f) {
			p.at(t, "playsound " + ev(name) + " master @s ~ ~ ~ " + numF(v) + " " + Plan.f2(pitch));
		}
	}

	/** A sound at a place, fading with the distance as the game's own do (256 blocks: sounds.json); in the block category so the parity dump reads it as a positioned sound. */
	private static void playAt(Plan p, float t, String name, double[] at, double volume, float pitch) {
		float v = (float) clamp(volume, 0.0, 1.0);
		if (v > 0.0f) {
			p.at(t, "playsound " + ev(name) + " block @s " + Plan.num(at[0]) + " " + Plan.num(at[1]) + " " + Plan.num(at[2]) + " "
					+ numF(v) + " " + Plan.f2(pitch));
		}
	}

	/** Where the player is now, or was if the game can't say. */
	public static double[] live(double[] me, Supplier<double[]> live) {
		if (live == null) {
			return me;
		}
		double[] p = live.get();
		return p == null ? me : p;
	}

	private static double farShare(double d) {
		double u = clamp((d - 500.0) / 1200.0, 0.0, 1.0);
		return u * u * (3.0 - 2.0 * u);
	}

	private static double air(double d) {
		return StrictMath.pow(1000.0 / Math.max(d, 1000.0), 0.4);
	}

	private static void nearFar(Plan p, float t, String name, double d) {
		double f = farShare(d);
		if (f < 1.0) {
			play(p, t, name, air(d) * Math.sqrt(1.0 - f), 1.0f);
		}
		if (f > 0.0) {
			play(p, t, name + "_far", air(d) * Math.sqrt(f), 1.0f);
		}
	}

	/** One of the big plates comes down at `t`, `at` in the world: one heavy blow, late by the distance. */
	public static void plateDown(Plan p, float t, double[] at, double[] me, double size, Supplier<double[]> live) {
		double[] m = liveRel(me, at, live);
		double[] sf = soundFrom(at, m);
		float late = (float) sf[0];
		double d = sf[1];
		double big = clamp(size / 22_000.0, 0.4, 1.0);
		double k = clamp(1.0 - d / 1800.0, 0.15, 1.0);
		play(p, t + late, "plate_sub", 0.6 * big * k, 0.6f + 0.12f * (1.0f - (float) big));
		play(p, t + late, "thud_far1", 0.9 * k, 0.55f + 0.15f * (1.0f - (float) big));
		p.shake(t + late, (float) clamp(0.75 * big * (1.0 - d / 1100.0), 0.0, 0.8), 1.5f);
	}

	private static double[] liveRel(double[] me, double[] at, Supplier<double[]> live) {
		double[] p = live == null ? null : live.get();
		return p != null ? p : new double[] {at[0] + me[0], at[1] + me[1], at[2] + me[2]};
	}

	/** How far the wall of ash has come from the middle at time `t` (volcano.wgsl's vc_front). */
	public static double frontR(float t) {
		double c = Math.max((double) (t - VC_COLLAPSE), 0.0);
		return VC_RING + 25.0 * c + 490.0 * (1.0 - StrictMath.exp(-c / 14.0));
	}

	private static double n1(double x, int per, int k) {
		double i = Math.floor(x);
		double f = x - i;
		double u = f * f * (3.0 - 2.0 * f);
		int n = Integer.remainderUnsigned((int) i, per);
		double a = (double) (pcg(n ^ k) & 0xffff) / 65535.0;
		double b = (double) (pcg(Integer.remainderUnsigned(n + 1, per) ^ k) & 0xffff) / 65535.0;
		return a + (b - a) * u;
	}

	/** volcano.wgsl's vc_lobes: the wall's fingers and clefts. */
	public static double lobes(double ang, double rho) {
		double u = (ang + Math.PI + 0.00022 * rho + 0.2 * StrictMath.sin(rho * 0.0031)) / (2.0 * Math.PI) + 1.0;
		double n = 0.6 * n1(u * 9.0, 9, 0x71) + 0.28 * n1(u * 23.0, 23, 0x72) + 0.12 * n1(u * 61.0, 61, 0x73);
		double cl = n1(u * 17.0, 17, 0x74);
		double c = clamp(Math.abs(cl - 0.5) / 0.16, 0.0, 1.0);
		return n - 0.5 - 0.3 * (1.0 - c * c * (3.0 - 2.0 * c));
	}

	/** When the wall reaches a place at `rho` from the vent, bearing `ang`, the land there `land` over the vent's ground (null: never in time). */
	public static Float frontAt(double rho, double ang, double land) {
		double lob = lobes(ang, rho);
		float t = VC_COLLAPSE + 0.05f;
		while (t <= VC_LEN - VC_INS[2] - 0.2f) {
			double rf = frontR(t);
			if (rf - rho - Math.min(4.0 * (rf - VC_RING) + 30.0, 520.0) * lob - 2.6 * Math.max(land, 0.0) > 0.0) {
				return t;
			}
			t += 0.05f;
		}
		return null;
	}

	/** A take of `count` that isn't the last one played. */
	private static int take(int[] last, int count, double h) {
		int k = (int) (h * count) % count + 1;
		if (k == last[0]) {
			k = k % count + 1;
		}
		last[0] = k;
		return k;
	}

	/** One flash: when, where off the vent, how bright, in the cloud's sheet. */
	private record Flash(float t, double[] p, double k, boolean cloud) {}

	private static List<Flash> flashes(int s, float from, float to) {
		List<Flash> out = new ArrayList<>();
		int slot = RustMath.u32(Math.ceil((double) from / FLASH_DT));
		while ((double) slot * FLASH_DT < (double) to) {
			Flash f = flash(s, slot);
			if (f != null) {
				out.add(f);
			}
			slot++;
		}
		return out;
	}

	private static Flash flash(int s, int k) {
		double light = VC_LIGHT, dark = VC_DARK, collapse = VC_COLLAPSE;
		double t = (double) Integer.toUnsignedLong(k) * FLASH_DT;
		double on = smooth(light - 2.0, light + 8.0, t) * (1.0 - smooth(collapse + 10.0, (double) VC_RED, t));
		if (mh(k, s, 0x901) > 0.62 * on + (t >= light ? 0.03 * on : 0.0)) {
			return null;
		}
		double th = 2.0 * Math.PI * mh(k, s, 0x902);
		boolean cloud = mh(k, s, 0x903) < smooth(dark - 4.0, dark + 4.0, t);
		double[] p;
		if (cloud) {
			double u = Math.max(t - VC_SPREAD, 0.0);
			double ru = 620.0 * smooth(0.0, 3.0, u) + 130.0 * StrictMath.pow(u, 1.28);
			double r = (0.3 + 0.28 * Math.floor(mh(k, s, 0x904) * 3.0)) * Math.min(ru, 5200.0);
			p = new double[] {StrictMath.cos(th) * r, VC_HU - 90.0, StrictMath.sin(th) * r};
		} else {
			double hy = 380.0 + 1100.0 * mh(k, s, 0x905);
			double rr = VC_RING - 155.0 * smooth(0.0, 190.0, hy);
			double ww = 76.0 + 0.52 * Math.min(hy, 190.0) + 0.13 * clamp(hy - 190.0, 0.0, 330.0) + 0.24 * Math.max(hy - 520.0, 0.0);
			double r = (rr + ww) * (0.75 + 0.2 * mh(k, s, 0x906));
			double a = Math.max(t - (double) VC_ERUPT, 0.0);
			double h = 130.0 + 270.0 * (1.0 - StrictMath.exp(-a / 3.0)) + 1560.0 * (1.0 - StrictMath.exp(-Math.max(a - 4.0, 0.0) / 7.5));
			double c = Math.max(t - collapse, 0.0);
			p = new double[] {StrictMath.cos(th) * r, Math.min(hy, Math.max(h - 13.0 * c * c - 8.0 * c, 60.0)), StrictMath.sin(th) * r};
		}
		return new Flash((float) t, p, 0.5 + 0.8 * mh(k, s, 0x908), cloud);
	}

	/** A bolt's thunder `d` blocks off as a file's loudest 400 ms in dB: 2.5 dB down each time the distance doubles. */
	private static double thunderDb(double d) {
		return -2.5 * (StrictMath.log(Math.max(d, 60.0) / 60.0) / StrictMath.log(2.0));
	}

	private record Heard(float at, double d, boolean cloud, double k, int i) {}

	private static final class Clap {
		float at;
		double d;
		boolean cloud;
		int i;
		double sum, best;
	}

	private record Recent(String kind, int take) {}

	private record Rolling(float t, double l) {}

	/**
	 * The lightning from `from` s up to `to` as heard at `me` (the Hurricane's thunder made louder): late by the distance; two
	 * within 0.2 s are one clap; one while louder still rolls is let down a little; a kind's take is never one of its last two.
	 * Only what's heard in `when` plays, and none of it between `mute`'s two times; `quiet` lets all of it down.
	 */
	private static void thunder(Plan p, int s, double[] vent, double[] me, float from, float to, float when0, float when1,
			float mute0, float mute1, double quiet) {
		List<Flash> fl = flashes(s, from, to);
		List<Heard> heard = new ArrayList<>();
		for (int i = 0; i < fl.size(); i++) {
			Flash f = fl.get(i);
			if (f.cloud() && !(mh(i, s, 0xc1) >= 0.25)) {
				continue;
			}
			double[] sf = soundFrom(new double[] {vent[0] + f.p()[0], vent[1] + f.p()[1], vent[2] + f.p()[2]}, me);
			float at = f.t() + (float) sf[0];
			if (at >= when0 && at < Math.min(when1, VC_LEN - VC_ROLL / 0.9f) && (at < mute0 || at > mute1)) {
				heard.add(new Heard(at, sf[1], f.cloud(), f.k(), i));
			}
		}
		heard.sort((a, b) -> Float.compare(a.at(), b.at()));
		List<Clap> claps = new ArrayList<>();
		for (Heard h : heard) {
			double pw = StrictMath.pow(10.0, (thunderDb(h.d()) - (h.cloud() ? 3.0 : 0.0)) / 10.0)
					* ((quiet * Math.min(h.k(), 1.0)) * (quiet * Math.min(h.k(), 1.0)));
			Clap l = claps.isEmpty() ? null : claps.get(claps.size() - 1);
			if (l != null && h.at() - l.at < 0.2f) {
				if (pw > l.best) {
					l.d = h.d();
					l.cloud = h.cloud();
					l.i = h.i();
					l.best = pw;
				}
				l.sum += pw;
			} else {
				Clap c = new Clap();
				c.at = h.at();
				c.d = h.d();
				c.cloud = h.cloud();
				c.i = h.i();
				c.sum = pw;
				c.best = pw;
				claps.add(c);
			}
		}
		List<Recent> recent = new ArrayList<>();
		List<Rolling> rolling = new ArrayList<>();
		for (Clap c : claps) {
			String kind;
			double level;
			if (c.cloud) {
				kind = "lt_rumble";
				level = -12.5;
			} else if (c.d < 500.0) {
				kind = "lt_crack";
				level = -9.0;
			} else if (c.d < 1800.0) {
				kind = "lt_clap";
				level = -10.5;
			} else {
				kind = "lt_roll";
				level = -12.5;
			}
			double db = 10.0 * StrictMath.log10(c.sum);
			double loud = StrictMath.pow(10.0, db / 20.0);
			double busy = 0.0;
			for (Rolling r : rolling) {
				busy += r.l() * StrictMath.exp(-Math.max((double) (c.at - r.t()), 0.0) / 1.2);
			}
			double duck = Math.max(1.0 / (1.0 + 0.6 * busy / loud), 0.6);
			rolling.add(new Rolling(c.at, loud * duck));
			List<Integer> last2 = new ArrayList<>();
			for (int j = recent.size() - 1; j >= 0 && last2.size() < 2; j--) {
				if (recent.get(j).kind().equals(kind)) {
					last2.add(recent.get(j).take());
				}
			}
			List<Integer> free = new ArrayList<>();
			for (int v = 1; v <= 4; v++) {
				if (!last2.contains(v)) {
					free.add(v);
				}
			}
			int take = free.get(Math.min((int) (mh(c.i, s, 0xc9) * free.size()), free.size() - 1));
			recent.add(new Recent(kind, take));
			float volume = (float) (Math.min(StrictMath.pow(10.0, (db - level) / 20.0), 1.0) * duck);
			play(p, c.at, kind + take, volume, 0.9f + 0.16f * (float) mh(c.i, s, 0xc7));
		}
	}

	/** The mount, from the shot to the hush (4.5 to 17 s); all of it over by the hush. */
	private static void mount(Plan p, int s, double d) {
		play(p, VC_HIT, "tremor", Math.sqrt(1500.0 / Math.max(d, 1500.0)), 1.0f);
		play(p, VC_SWELL, "fountain", StrictMath.pow(1000.0 / Math.max(d, 1000.0), 1.2), 1.0f);
		double steam = smooth(900.0, 520.0, d);
		if (steam > 0.0) {
			play(p, VC_CRACK, "steam", steam, 1.0f);
		}
		double ground = 1.0 - 0.75 * smooth(1500.0, 2600.0, d), close = 1.0 - smooth(500.0, 900.0, d);
		float t = VC_CRACK + 0.2f;
		int n = 0;
		int[] c = {0}, k = {0};
		while (t < VC_HUSH) {
			double u = (double) ((t - VC_CRACK) / (VC_HUSH - VC_CRACK));
			float pitch = 0.85f + 0.25f * (float) mh(n, s, 0xa4);
			if (mh(n, s, 0xa1) < 0.55 + 0.3 * u) {
				if (t + VC_CRACK_LEN / pitch < VC_HUSH - 0.05f) {
					int v = take(c, 4, mh(n, s, 0xa2));
					play(p, t, "crack" + v, ground * (0.2 + 0.8 * u) * (0.6 + 0.4 * mh(n, s, 0xa3)), pitch);
				}
			} else if (close > 0.0 && t + VC_CREAK_LEN / (0.8f * pitch) < VC_HUSH - 0.05f) {
				int v = take(k, 4, mh(n, s, 0xa5));
				play(p, t, "creak" + v, close * (0.35 + 0.65 * u) * (0.6 + 0.4 * mh(n, s, 0xa6)), 0.8f * pitch);
			}
			t += (float) (1.3 - 0.8 * Math.sqrt(u)) * (0.6f + 0.8f * (float) mh(n, s, 0xa8));
			n++;
		}
		t = VC_SWELL + 1.5f;
		n = 0;
		int[] last = {0};
		double gain = StrictMath.pow(1000.0 / Math.max(d, 1000.0), 0.8);
		while (t < VC_HUSH) {
			double u = (double) ((t - VC_SWELL) / (VC_HUSH - VC_SWELL));
			int v = take(last, 3, mh(n, s, 0xaa));
			float pitch = 0.85f + 0.2f * (float) mh(n, s, 0xab);
			if (t + VC_ROCKFALLS[v - 1] / pitch < VC_HUSH - 0.05f) {
				play(p, t, "rockfall" + v, gain * (0.45 + 0.55 * u) * (0.7 + 0.3 * mh(n, s, 0xac)), pitch);
			}
			t += (2.3f - 1.2f * (float) u) * (0.7f + 0.6f * (float) mh(n, s, 0xad));
			n++;
		}
	}

	/**
	 * Bombs landing (`bombs`: {when, x, z off the vent}), each worked out as it comes due, for wherever the player is by then:
	 * within NEAR a whistle, an impact and, closer, the stones; past that a dull thump, the bigger ones the further off.
	 */
	private static void landBombs(Plan p, int s, double[] vent, double[] me0, float report, List<double[]> bombs, Supplier<double[]> liveP) {
		float[] prev = {-Float.MAX_VALUE};
		int[] wh = {0}, th = {0}, sp = {0}, far = {0};
		Integer[] order = new Integer[bombs.size()];
		for (int i = 0; i < order.length; i++) {
			order[i] = i;
		}
		java.util.Arrays.sort(order, (a, b) -> Float.compare((float) bombs.get(a)[0], (float) bombs.get(b)[0]));
		for (int idx : order) {
			double[] b = bombs.get(idx);
			float t = (float) b[0];
			int i = idx;
			double[] at = {vent[0] + b[1], vent[1], vent[2] + b[2]};
			int w = take(wh, 3, mh(i, s, 0xb6)), h = take(th, 4, mh(i, s, 0xb7)), st = take(sp, 3, mh(i, s, 0xbb)), f = take(far, 3, mh(i, s, 0xb8));
			float flight = VC_WHISTLES[w - 1];
			p.later(Math.max(t - flight - 0.2f, VC_ERUPT), q -> {
				double[] sf = soundFrom(at, live(me0, liveP));
				float late = (float) sf[0];
				double d = sf[1];
				float pitch = 0.85f + 0.3f * (float) mh(i, s, 0xb5);
				if (d < NEAR) {
					if (t + late - flight > report + 1.0f) {
						playAt(q, t + late - flight, "whistle" + w, at, 1.0, 1.0f);
					}
					playAt(q, t + late, "thud" + h, at, 1.0, pitch);
					if (d < NEAR_STONES) {
						playAt(q, t + late, "spatter" + st, at, 1.0 - d / NEAR_STONES, 0.9f + 0.2f * (float) mh(i, s, 0xbc));
					}
				} else if (t < VC_COLLAPSE) {
					float when = t + late;
					double v = (0.4 + 0.6 * mh(i, s, 0xb4)) * (1.0 - (d - NEAR) / 1000.0);
					if (v > 0.2 && when - prev[0] > 0.3f) {
						prev[0] = when;
						play(q, when, "thud_far" + f, v, pitch);
					}
				}
			});
		}
	}

	/**
	 * The flow, for the player `me`: when it hits them if it does, else the rush of it past where it stops, or below them
	 * (null). The later it comes, the less of a blow.
	 */
	private static Float flow(Plan p, int s, double[] vent, double[] me, float drop, double land) {
		double dx = me[0] - vent[0], dz = me[2] - vent[2];
		double d = StrictMath.hypot(dx, dz);
		Float hitF = me[1] - vent[1] < VC_WALL ? frontAt(d, StrictMath.atan2(dz, dx), land) : null;
		if (hitF == null) {
			float at = Math.min(VC_FOOT + (float) (Math.max(d - 1000.0, 0.0) / 343.0), VC_LEN - VC_FAR);
			play(p, at, "flow_far", StrictMath.pow(1200.0 / Math.max(d, 1200.0), 0.7), 1.0f);
			return null;
		}
		float hit = hitF;
		double spent = 1.0 - 0.6 * smooth(68.0, 82.0, (double) hit);
		float heard = Math.min(VC_COLLAPSE + (float) (Math.max(d - VC_RING, 0.0) / 343.0), VC_FOOT);
		for (int k = VC_RISES.length - 1; k >= 0; k--) {
			if (hit - VC_RISES[k] >= heard) {
				play(p, hit - VC_RISES[k], "flow_rise" + (k + 1), Math.sqrt(spent), 1.0f);
				break;
			}
		}
		double ux = dx / Math.max(d, 1.0), uz = dz / Math.max(d, 1.0);
		float t = Math.max(hit - 12.0f, VC_COLLAPSE + 0.5f);
		int n = 0;
		int[] sp = {0}, gr = {0};
		while (t < hit - 0.1f) {
			double gap = frontR(hit) - frontR(t), side = 170.0 * (mh(n, s, 0xd1) - 0.5);
			if (gap < NEAR_FRONT) {
				double r = d - gap;
				double[] at = {vent[0] + ux * r - uz * side, vent[1], vent[2] + uz * r + ux * side};
				float hd = t + (float) (StrictMath.hypot(gap, side) / 343.0);
				double v = spent * Math.sqrt(1.0 - gap / NEAR_FRONT);
				if (mh(n, s, 0xd2) < 0.72) {
					int k = take(sp, 3, mh(n, s, 0xd3));
					playAt(p, hd, "splinter" + k, at, v, 0.85f + 0.3f * (float) mh(n, s, 0xd4));
				} else {
					int k = take(gr, 2, mh(n, s, 0xd5));
					playAt(p, hd, "grind" + k, at, v, 0.85f + 0.3f * (float) mh(n, s, 0xd6));
				}
			}
			t += 0.3f + 0.5f * (float) mh(n, s, 0xd7);
			n++;
		}
		play(p, hit - VC_LEAD, "flow_hit", spent * (0.85 + 0.15 * smooth(6.0, 14.0, (double) (hit - drop))), 1.0f);
		p.at(hit - VC_LEAD - 0.05f, "stopsound @s * " + ev("report_sub"));
		for (String name : new String[] {"column", "column_far"}) {
			p.at(hit + 0.05f, "stopsound @s * " + ev(name));
		}
		for (int k = 0; k < VC_INS.length; k++) {
			if (hit + 0.1f + VC_INS[k] <= VC_LEN) {
				play(p, hit + 0.1f, "flow_in" + (k + 1), 1.0, 1.0f);
				break;
			}
		}
		return hit;
	}

	/** Which of front1-4 runs from the ground's answer at `ground` to the report at `report` (null: none). */
	private static Integer frontTake(float ground, float report) {
		for (int k = VC_FRONTS.length - 1; k >= 0; k--) {
			if (report - VC_FRONTS[k] >= ground - 0.01f) {
				return k;
			}
		}
		return report - VC_FRONTS[0] >= VC_HUSH + 0.05f ? Integer.valueOf(0) : null;
	}

	/**
	 * The Supervolcano's sounds, on plan `p`: the vent at `vent`, the player at `me` as it fires, `s` the pass's seed (the
	 * lightning is the pass's own), `bombs` {when, x, z off the vent} where the pass's lava bombs land.
	 */
	public static void sounds(Plan p, int s, double[] vent, double[] me, List<double[]> bombs, VcHf hf, Supplier<double[]> liveP) {
		play(p, 0.0f, "sat_sky", 1.0, 1.0f);
		p.later(VC_HIT - 0.1f, q -> {
			double[] sf = soundFrom(vent, live(me, liveP));
			float late = (float) sf[0];
			double d = sf[1];
			float at = VC_HIT + late;
			if (at + SAT_LAND_LEN < VC_HUSH - 0.05f) {
				play(q, at, "sat_land", StrictMath.pow(1000.0 / Math.max(d, 1000.0), 0.7), 1.0f);
			}
			mount(q, s, d);
		});
		p.later(VC_HUSH - 0.1f, q -> {
			q.at(VC_HUSH - 0.05f, "stopsound @s music");
			double d = soundFrom(vent, live(me, liveP))[1];
			play(q, VC_HUSH, "hush", Math.sqrt(1500.0 / Math.max(d, 1500.0)), 1.0f);
		});
		p.later(VC_ERUPT - 0.1f, q -> {
			double[] m = live(me, liveP);
			double[] sf = soundFrom(vent, m);
			float late = (float) sf[0];
			double d = sf[1];
			float ground = VC_ERUPT + (float) (d / GROUND_V);
			play(q, ground, "seism", StrictMath.pow(1500.0 / Math.max(d, 1500.0), 0.7), 1.0f);
			float report = VC_ERUPT + late;
			Integer k = frontTake(ground, report);
			if (k != null) {
				play(q, report - VC_FRONTS[k], "front" + (k + 1), Math.sqrt(1000.0 / Math.max(d, 1000.0)), 1.0f);
			}
			for (String name : new String[] {"hush", "seism"}) {
				q.at(report + VC_CUT, "stopsound @s * " + ev(name));
			}
			nearFar(q, report - VC_LEAD, "report", d);
			nearFar(q, report - VC_LEAD, "boom", d);
			play(q, report - VC_LEAD, "report_sub", 0.55 * air(d), 1.0f);
			nearFar(q, report, "column", d);
			landBombs(q, s, vent, m, report, bombs, liveP);
			thunder(q, s, vent, m, VC_LIGHT - 2.0f, VC_COLLAPSE, 0.0f, VC_COLLAPSE, 0.0f, 0.0f, 1.0);
		});
		Float[] heard = {null};
		p.later(VC_COLLAPSE - 0.6f, q -> {
			VcUtil.Meter.spend(8_000_000);
			double[] m = live(me, liveP);
			double[] sf = soundFrom(vent, m);
			float late = (float) sf[0];
			double d = sf[1];
			nearFar(q, VC_COLLAPSE + late, "collapse", d);
			float drop = VC_COLLAPSE + late + VC_DROP - VC_LEAD;
			double land = hf.at(m[0] - vent[0], m[2] - vent[2]);
			Float hit = flow(q, s, vent, m, drop, land);
			heard[0] = hit;
			if (hit == null || Math.abs(hit - drop) > 0.8f) {
				play(q, drop, "report_sub", 0.5 * air(d), 0.8f);
			}
		});
		p.later(VC_COLLAPSE - 0.4f, q -> {
			VcUtil.Meter.spend(8_000_000);
			float m0 = heard[0] == null ? 0.0f : heard[0], m1 = heard[0] == null ? 0.0f : heard[0] + 8.0f;
			thunder(q, s, vent, live(me, liveP), VC_LIGHT - 2.0f, VC_LIFT, VC_COLLAPSE, VC_LEN, m0, m1, 0.95);
		});
		p.later(VC_COLLAPSE - 0.2f, q -> {
			VcUtil.Meter.spend(8_000_000);
			double[] m = live(me, liveP);
			double d = soundFrom(vent, m)[1];
			float m0 = heard[0] == null ? 0.0f : heard[0], m1 = heard[0] == null ? 0.0f : heard[0] + 8.0f;
			thunder(q, s, vent, m, VC_LIFT, VC_LEN, VC_COLLAPSE, VC_LEN, m0, m1, 0.7);
			play(q, VC_AFTER_AT, "after", 0.75 + 0.25 * air(d), 1.0f);
			play(q, VC_PATTER_AT, "patter", StrictMath.pow(1800.0 / Math.max(d, 1800.0), 2.0), 1.0f);
		});
	}
}
