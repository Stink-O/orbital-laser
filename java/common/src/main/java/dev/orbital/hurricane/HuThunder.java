package dev.orbital.hurricane;

import static dev.orbital.hurricane.HuGeo.HU_CLEAR;
import static dev.orbital.hurricane.HuGeo.HU_FLING;
import static dev.orbital.hurricane.HuGeo.HU_LEN;
import static dev.orbital.hurricane.HuGeo.HU_R_EYE;
import static dev.orbital.hurricane.HuGeo.HU_SPIN;
import static dev.orbital.hurricane.HuGeo.TAU;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.pcg;
import static dev.orbital.util.RustMath.smooth;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The eyewall's lightning and its thunder (hurricane.rs's `hu_flash_list`, `hu_thunder`): the pass's flashes (hurricane.fsh's
 * hu_flashes, hu_flash_rate, hu_inten, hu_widen, hu_flare: keep in step) worked out from the same hashes: when each begins, where
 * it is off the middle's ground, and the foot of its bolt if one strikes the land. A fifth of a second a slot, a flash at most in each.
 */
final class HuThunder {
	private HuThunder() {}

	record Flash(double t, double[] p, double[] foot, boolean band) {}

	/** What is heard: when (the strike's clock, as an f32), the sound's role, its volume and pitch. */
	record Heard(float t, String event, float volume, float pitch) {}

	static final double HU_SLOT = 0.2;

	static double flashRate(double t) {
		double[][] k = {{11.0, 0.0}, {15.0, 1.0}, {18.0, 4.0}, {27.0, 3.2}, {32.0, 1.3}, {41.0, 1.5}, {44.5, 3.6}, {47.0, 1.2}, {52.0, 0.4}, {55.0, 0.0}};
		if (t <= k[0][0]) {
			return 0.0;
		}
		for (int i = 0; i + 1 < k.length; i++) {
			if (t <= k[i + 1][0]) {
				return k[i][1] + (k[i + 1][1] - k[i][1]) * (t - k[i][0]) / (k[i + 1][0] - k[i][0]);
			}
		}
		return 0.0;
	}

	static double wallIn(double y, double t) {
		double inten = smooth(9.0, 30.0, t) * (1.0 - 0.45 * smooth(HU_FLING, HU_CLEAR + 4.0, t));
		double widen = (0.55 + 0.45 * inten) * (1.0 + 0.2 * smooth(36.0, 43.0, t) * (1.0 - smooth(HU_FLING, HU_FLING + 6.0, t)));
		double yy = Math.max(y, 0.0);
		return HU_R_EYE + 3.0 + (0.08 * yy + 0.00045 * yy * yy) * widen;
	}

	static double wallOut(double y, double t) {
		return wallIn(y, t) + 46.0 + 0.1 * Math.max(y, 0.0);
	}

	private static double f(int v) {
		return (double) (v & 0xFFFFFFFFL) / 65535.0;
	}

	static List<Flash> flashList(int seed) {
		int sh = pcg(seed ^ 0x7a11);
		List<Flash> out = new ArrayList<>();
		int slots = RustMath.u32((double) HU_LEN / HU_SLOT);
		for (int s = 0; s < slots; s++) {
			double ts = (double) s * HU_SLOT;
			double rate = flashRate(ts);
			if (rate <= 0.0) {
				continue;
			}
			int h = pcg(s * 0x9E3779B1 ^ sh);
			if ((double) (h & 0xFFFF) / 65535.0 >= rate * HU_SLOT) {
				continue;
			}
			int ha = pcg(h), hb = pcg(pcg(h));
			int hc = pcg(hb);
			double[] u = {f(ha & 0xFFFF), f(ha >>> 16), f(hb & 0xFFFF), f(hb >>> 16)};
			double[] w = {f(hc & 0xFFFF), f(hc >>> 16)};
			double t = ts + HU_SLOT * f(h >>> 16);
			double ang = TAU * u[0];
			double[] dir = {StrictMath.cos(ang), StrictMath.sin(ang)};
			if (u[1] < 0.2) {
				double r = 280.0 + 900.0 * u[2];
				out.add(new Flash(t, new double[] {dir[0] * r, 110.0 + 80.0 * u[3], dir[1] * r}, null, true));
			} else if (w[0] < 0.36) {
				double y = 70.0 + 90.0 * u[2];
				double r = wallOut(y, t) - 6.0;
				double fa = ang + HU_SPIN * 0.15 * (w[1] - 0.3);
				double q = w[0] * 2.77 + w[1];
				double fr = wallOut(0.0, t) + 6.0 + 55.0 * (q - (q < 0 ? Math.ceil(q) : Math.floor(q)));
				out.add(new Flash(t, new double[] {dir[0] * r, y, dir[1] * r}, new double[] {StrictMath.cos(fa) * fr, StrictMath.sin(fa) * fr}, false));
			} else {
				double y = 90.0 + 250.0 * u[2];
				double r = wallIn(y, t) + 12.0 + 26.0 * u[3];
				out.add(new Flash(t, new double[] {dir[0] * r, y, dir[1] * r}, null, false));
			}
		}
		return out;
	}

	/** A bolt's thunder `d` blocks off as a file's loudest 400 ms in dB (storm.rs's thunder_db): 4 dB down each time the distance doubles past 60. */
	static double thunderDb(double d) {
		return -15.0 - 4.0 * (log2(Math.max(d, 60.0) / 60.0));
	}

	private static double log2(double x) {
		return StrictMath.log(x) / StrictMath.log(2.0);
	}

	private record Order(double at, double d, boolean bolt, int i) {}

	private static final class Clap {
		double at, d, power;
		boolean bolt;
		int i;

		Clap(double at, double d, boolean bolt, int i, double power) {
			this.at = at;
			this.d = d;
			this.bolt = bolt;
			this.i = i;
			this.power = power;
		}
	}

	private static double power(double d, boolean bolt) {
		return StrictMath.pow(10.0, (thunderDb(d) - (bolt ? 0.0 : 6.0)) / 10.0);
	}

	/**
	 * The thunder of the flashes at the player `me` (the middle at `c`), as tools/sounds_hurricane.py's LEVEL has each kind: a bolt's
	 * by its distance (a crack within 110 blocks, a duller clap to 320, mostly roll past it), a flash deep in the eyewall or out in a
	 * band a roll up in the cloud (most of them: some unheard under the wind). Late by the distance; two within 0.2 s of each other
	 * heard as one clap (their power added, the nearer's take); one while louder still rolls let down a little; a kind's take never
	 * one of its last two.
	 */
	static List<Heard> thunder(int s, double[] c, double[] me) {
		List<Order> order = new ArrayList<>();
		List<Flash> flashes = flashList(s);
		for (int i = 0; i < flashes.size(); i++) {
			Flash f = flashes.get(i);
			boolean bolt = f.foot() != null;
			double[] src = bolt ? new double[] {c[0] + f.foot()[0], c[1], c[2] + f.foot()[1]} : new double[] {c[0] + f.p()[0], c[1] + f.p()[1], c[2] + f.p()[2]};
			// (a third of the eyewall's flashes and half the bands' unheard under the storm)
			if (!bolt && mh(i, s, 0xe1) < (f.band() ? 0.5 : 0.33)) {
				continue;
			}
			double[] ld = SoundMath.soundFrom(src, me);
			order.add(new Order(f.t() + ld[0], ld[1], bolt, i));
		}
		order.sort((a, b) -> Double.compare(a.at(), b.at()));
		List<Clap> claps = new ArrayList<>();
		for (Order o : order) {
			double pw = power(o.d(), o.bolt());
			Clap l = claps.isEmpty() ? null : claps.get(claps.size() - 1);
			if (l != null && o.at() - l.at < 0.2) {
				if (pw > power(l.d, l.bolt)) {
					l.d = o.d();
					l.bolt = o.bolt();
					l.i = o.i();
				}
				l.power += pw;
			} else {
				claps.add(new Clap(o.at(), o.d(), o.bolt(), o.i(), pw));
			}
		}
		List<Object[]> recent = new ArrayList<>();
		List<double[]> rolling = new ArrayList<>();
		List<Heard> out = new ArrayList<>();
		for (Clap cl : claps) {
			String kind;
			double level;
			if (cl.bolt && cl.d < 110.0) {
				kind = "thunder";
				level = -14.0;
			} else if (cl.bolt && cl.d < 320.0) {
				kind = "thunder_mid";
				level = -17.5;
			} else if (cl.bolt) {
				kind = "thunder_far";
				level = -21.0;
			} else {
				kind = "rumble";
				level = -25.5;
			}
			double db = 10.0 * StrictMath.log10(cl.power);
			double loud = StrictMath.pow(10.0, db / 20.0);
			double busy = 0.0;
			for (double[] r : rolling) {
				busy += r[1] * StrictMath.exp(-Math.max(cl.at - r[0], 0.0) / 1.2);
			}
			double duck = Math.max(1.0 / (1.0 + 0.6 * busy / loud), 0.6);
			rolling.add(new double[] {cl.at, loud * duck});
			// (the kind's last two takes)
			List<Integer> last2 = new ArrayList<>();
			for (int k = recent.size() - 1; k >= 0 && last2.size() < 2; k--) {
				if (recent.get(k)[0].equals(kind)) {
					last2.add((Integer) recent.get(k)[1]);
				}
			}
			List<Integer> free = new ArrayList<>();
			for (int v = 1; v <= 4; v++) {
				if (!last2.contains(v)) {
					free.add(v);
				}
			}
			int take = free.get(Math.min((int) (mh(cl.i, s, 0xe2) * (double) free.size()), free.size() - 1));
			recent.add(new Object[] {kind, take});
			float volume = (float) (Math.min(StrictMath.pow(10.0, (db - level) / 20.0), 1.0) * duck);
			out.add(new Heard((float) cl.at, kind + take, volume, 0.9f + 0.16f * (float) mh(cl.i, s, 0xe3)));
		}
		return out;
	}
}
