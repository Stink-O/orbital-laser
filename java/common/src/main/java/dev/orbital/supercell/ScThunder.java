package dev.orbital.supercell;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.supercell.ScGeo.Bolt;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/** The bolts' thunder, as the player hears it (storm.rs's `sc_thunder`, `thunder_of`, `Takes`). */
final class ScThunder {
	private ScThunder() {}

	/** The rumble's level (sounds_storm.py's LEVEL). */
	static final double RUMBLE_DB = -25.5;

	/** A bolt's thunder as the player hears it. */
	record Heard(float at, String event, float volume, float pitch, double d, int bolts, double sizeDb) {}

	/** How loud a bolt's thunder is `d` blocks off, as a file's loudest 400 ms in dB. */
	static double thunderDb(double d) {
		return -15.0 - 4.0 * (log2(Math.max(d, 60.0) / 60.0));
	}

	static double log2(double x) {
		return StrictMath.log(x) / StrictMath.log(2.0);
	}

	/** How much quieter a bolt struck at `t` is for its size, as dB. */
	static double sizeDb(float t) {
		double size = 0.45 + 0.55 * RustMath.smooth(ScGeo.SC_STORM0, ScGeo.SC_WAVES, t);
		return 16.0 * StrictMath.log10(size);
	}

	/** The thunder of a bolt `d` blocks off: its sound, how many takes it has and the takes' level. */
	static Object[] thunderOf(double d) {
		if (d < 90.0) {
			return new Object[] {"crack", 6, -14.0};
		} else if (d < 260.0) {
			return new Object[] {"crack_mid", 5, -17.5};
		}
		return new Object[] {"crack_far", 5, -21.0};
	}

	/** The takes played so far, so the next of a kind is never one of its last two. */
	static final class Takes {
		private final List<Object[]> played = new ArrayList<>();

		int pick(String kind, int n, double h) {
			List<Integer> recent = new ArrayList<>();
			for (int i = played.size() - 1; i >= 0 && recent.size() < 2; i--) {
				if (played.get(i)[0].equals(kind)) {
					recent.add((Integer) played.get(i)[1]);
				}
			}
			List<Integer> free = new ArrayList<>();
			for (int v = 1; v <= n; v++) {
				if (!recent.contains(v)) {
					free.add(v);
				}
			}
			int v = free.get(Math.min((int) (h * free.size()), free.size() - 1));
			played.add(new Object[] {kind, v});
			return v;
		}
	}

	private record Order(float at, double d, int i) {}

	private static final class Clap {
		float at;
		double d;
		int i;
		double power;
		int n;

		Clap(float at, double d, int i, double power, int n) {
			this.at = at;
			this.d = d;
			this.i = i;
			this.power = power;
			this.n = n;
		}
	}

	/**
	 * The bolts' thunder at the player `me` (the target's middle at `c`), in the order it reaches them. None heard in `quiet`.
	 * Two never start within 0.15 s of each other (heard as one louder clap); one heard while louder thunder still rolls is let
	 * down a little, never more than 4.4 dB.
	 */
	static List<Heard> thunder(int seed, List<Bolt> bolts, double[] me, double[] c, float quietLo, float quietHi) {
		List<Order> order = new ArrayList<>();
		for (int i = 0; i < bolts.size(); i++) {
			Bolt b = bolts.get(i);
			double[] ld = SoundMath.soundFrom(new double[] {c[0] + b.x(), c[1], c[2] + b.z()}, me);
			float at = b.t() + (float) ld[0];
			if (at < quietLo || at > quietHi) {
				order.add(new Order(at, ld[1], i));
			}
		}
		order.sort((a, b) -> Float.compare(a.at, b.at));
		List<Clap> claps = new ArrayList<>();
		for (Order o : order) {
			double p = StrictMath.pow(10.0, (thunderDb(o.d) + sizeDb(bolts.get(o.i).t())) / 10.0);
			Clap last = claps.isEmpty() ? null : claps.get(claps.size() - 1);
			if (last != null && o.at - last.at < 0.15f) {
				if (o.d < last.d) {
					last.d = o.d;
					last.i = o.i;
				}
				last.power += p;
				last.n++;
			} else {
				claps.add(new Clap(o.at, o.d, o.i, p, 1));
			}
		}
		Takes takes = new Takes();
		List<float[]> rolling = new ArrayList<>();
		List<Heard> out = new ArrayList<>();
		for (Clap cl : claps) {
			Object[] th = thunderOf(cl.d);
			String kind = (String) th[0];
			int k = (Integer) th[1];
			double level = (Double) th[2];
			double db = 10.0 * StrictMath.log10(cl.power);
			float loud = (float) StrictMath.pow(10.0, db / 20.0);
			float busy = -0.0f;
			for (float[] r : rolling) {
				float x = -Math.max(cl.at - r[0], 0.0f) / 1.2f;
				busy += r[1] * (float) StrictMath.exp((double) x);
			}
			float full = (float) StrictMath.pow(10.0, thunderDb(0.0) / 20.0);
			float duck = Math.max(Math.min(1.0f / (1.0f + 0.6f * busy / loud), 1.0f / (1.0f + 0.2f * busy / full)), 0.6f);
			rolling.add(new float[] {cl.at, loud * duck});
			int take = takes.pick(kind, k, mh(cl.i, seed, 0xd2));
			out.add(new Heard(cl.at, kind + take,
					Math.min((float) StrictMath.pow(10.0, (db - level) / 20.0), 1.0f) * duck,
					0.9f + 0.16f * (float) mh(cl.i, seed, 0xd1), cl.d, cl.n, sizeDb(bolts.get(cl.i).t())));
		}
		return out;
	}
}
