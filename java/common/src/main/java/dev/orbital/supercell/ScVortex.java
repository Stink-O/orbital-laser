package dev.orbital.supercell;

import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The funnels a storm lets down onto the land (strike/vortex.rs): a funnel's life and track (`wander`), what the pass
 * reads of it (`vxWords`), the land it scours (`scour`) and its roar (`roar`). Keep VX_* in step with supercell.wgsl's.
 */
final class ScVortex {
	private ScVortex() {}

	/** Seconds between a funnel's track samples, the most samples a funnel has, and the pass's words for one. */
	static final double VX_DT = 0.5;
	static final int VX_S = 48;
	static final int VX_W = 4 + 3 * VX_S;
	/** Seconds a funnel takes to come down out of the cloud, and before it is gone that it lifts off the land. */
	static final double VX_DOWN = 3.5;
	static final double VX_LIFT = 1.6;

	/** Where the land is asked round each sample of a track: the sample's own column and eight round it. */
	static final int[][] VX_PROBE = {{0, 0}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}, {3, 3}, {-3, -3}, {3, -3}, {-3, 3}};

	/** The ground off a storm's middle at (x, z), or null where it is not known. */
	interface Dy {
		Double at(double x, double z);
	}

	/** A funnel: when it comes down and goes back up, its foot every VX_DT from t0 (off the middle) and how far it scours. */
	static final class Funnel {
		final double t0, t1;
		final double[][] path;
		final double touchR;

		Funnel(double t0, double t1, double[][] path, double touchR) {
			this.t0 = t0;
			this.t1 = t1;
			this.path = path;
			this.touchR = touchR;
		}

		/** Where its foot is at `t` (off the storm's middle). */
		double[] at(double t) {
			double u = RustMath.clamp((t - t0) / VX_DT, 0.0, (double) (path.length - 1));
			int i = Math.min((int) Math.floor(u), Math.max(path.length - 2, 0));
			double f = u - i;
			double[] a = path[i], b = path[Math.min(i + 1, path.length - 1)];
			return new double[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f};
		}

		/** How much it is on the land at `t`: 0 aloft, 1 touching. */
		double touch(double t) {
			return RustMath.smooth(t0 + 0.8 * VX_DOWN, t0 + VX_DOWN, t) * (1.0 - RustMath.smooth(t1 - VX_LIFT - 0.2, t1 - VX_LIFT + 0.4, t));
		}
	}

	/** A smooth random wander for funnel `k` of `seed` (vortex.rs's `wander`). */
	static Funnel wander(int seed, int k, double[] start, double h0, double speed, double t0, double t1, double keep, double touchR) {
		int n = Math.min((int) Math.ceil((t1 - t0) / VX_DT) + 1, VX_S);
		java.util.function.IntToDoubleFunction r = j -> mh(k * 31 + j, seed, 0x7a11);
		double w1 = 0.25 + 0.2 * r.applyAsDouble(1), w2 = 0.6 + 0.4 * r.applyAsDouble(2);
		double p1 = 2.0 * Math.PI * r.applyAsDouble(3), p2 = 2.0 * Math.PI * r.applyAsDouble(4);
		double a1 = 0.9 + 0.5 * r.applyAsDouble(5), a2 = 0.35 * r.applyAsDouble(6);
		double[] p = start;
		double[][] path = new double[n][];
		for (int i = 0; i < n; i++) {
			path[i] = p;
			double t = i * VX_DT;
			double h = h0 + a1 * StrictMath.sin(w1 * t + p1) + a2 * StrictMath.sin(w2 * t + p2);
			double rr = StrictMath.hypot(p[0], p[1]);
			if (rr > keep) {
				double home = StrictMath.atan2(-p[1], -p[0]);
				double pull = Math.min((rr - keep) / 30.0, 1.0);
				double d = RustMath.remEuclid(home - h + Math.PI, 2.0 * Math.PI) - Math.PI;
				h += d * pull;
			}
			double v = speed * (1.0 + 0.3 * StrictMath.sin(0.7 * t + p2));
			p = new double[] {p[0] + StrictMath.cos(h) * v * VX_DT, p[1] + StrictMath.sin(h) * v * VX_DT};
		}
		return new Funnel(t0, t0 + (n - 1) * VX_DT, path, touchR);
	}

	/** The land under a funnel's track, as its foot glides over it (vortex.rs's `ground_track`). */
	static double[] groundTrack(double[][] path, Dy ground) {
		int n = path.length;
		Double[] raw = new Double[n];
		for (int i = 0; i < n; i++) {
			Double m = null;
			for (int[] d : VX_PROBE) {
				Double g = ground.at(path[i][0] + d[0], path[i][1] + d[1]);
				if (g != null) {
					m = m == null ? g : Math.min(m, g);
				}
			}
			raw[i] = m;
		}
		List<Integer> known = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			if (raw[i] != null) {
				known.add(i);
			}
		}
		double[] h = new double[n];
		for (int i = 0; i < n; i++) {
			if (raw[i] != null) {
				h[i] = raw[i];
			} else {
				int best = -1, bd = Integer.MAX_VALUE;
				for (int j : known) {
					int dd = Math.abs(j - i);
					if (dd < bd) {
						bd = dd;
						best = j;
					}
				}
				h[i] = best < 0 ? 0.0 : raw[best];
			}
		}
		for (int pass = 0; pass < 2; pass++) {
			double[] o = new double[n];
			for (int i = 0; i < n; i++) {
				int a = Math.max(i - 2, 0), b = Math.min(i + 2, n - 1);
				double sum = -0.0;
				for (int k = a; k <= b; k++) {
					sum += h[k];
				}
				o[i] = sum / (b - a + 1);
			}
			h = o;
		}
		return h;
	}

	/** The pass's words for a funnel (VX_W): t0, t1, how many samples, its touch radius, then each sample's x, z and ground. */
	static int[] vxWords(Funnel f, double[] dy) {
		int[] w = new int[VX_W];
		w[0] = Float.floatToRawIntBits((float) f.t0);
		w[1] = Float.floatToRawIntBits((float) f.t1);
		w[2] = Float.floatToRawIntBits((float) f.path.length);
		w[3] = Float.floatToRawIntBits((float) f.touchR);
		for (int i = 0; i < f.path.length; i++) {
			w[4 + 3 * i] = Float.floatToRawIntBits((float) f.path[i][0]);
			w[5 + 3 * i] = Float.floatToRawIntBits((float) f.path[i][1]);
			w[6 + 3 * i] = Float.floatToRawIntBits((float) (i < dy.length ? dy[i] : 0.0));
		}
		return w;
	}

	/** What the funnel scours where it touches, over its track's samples k0..k1 (vortex.rs's `scour`). */
	static void scour(Plan q, Funnel f, int k0, int k1, int cx, int cz, int seed, Set<Long> seen) {
		Blocks b = new Blocks();
		Map<Long, Float> when = new HashMap<>();
		double r = f.touchR;
		int ri = (int) Math.ceil(r) + 1;
		for (int k = k0; k < Math.min(k1, f.path.length); k++) {
			double t = f.t0 + k * VX_DT;
			if (f.touch(t) < 0.5) {
				continue;
			}
			double px = f.path[k][0], pz = f.path[k][1];
			double fx = cx + 0.5 + px, fz = cz + 0.5 + pz;
			int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
			for (int dz = -ri; dz <= ri; dz++) {
				for (int dx = -ri; dx <= ri; dx++) {
					int x = ix + dx, z = iz + dz;
					double d = StrictMath.hypot(x + 0.5 - fx, z + 0.5 - fz);
					if (d > r * (0.8 + 0.35 * vnoise(x, z, 3.0, seed ^ 0x51)) || !seen.add(RustMath.key(x, z))) {
						continue;
					}
					when.put(RustMath.key(x, z), (float) t);
					b.put(x, z, 0, 3, "minecraft:air", Tidy.LOOSE, true);
					b.put(x, z, 0, 2, "minecraft:air", Tidy.FLOWERS, true);
					b.put(x, z, 0, 24, "minecraft:air", "#minecraft:leaves", true);
					if (mh(x * 73_856_093 ^ z * 19_349_663, seed, 0x5c) < 0.55 + 0.4 * (1.0 - d / r)) {
						String to = mh(x ^ Integer.rotateLeft(z, 13), seed, 0x5d) < 0.6 ? "minecraft:coarse_dirt" : "minecraft:dirt";
						b.put(x, z, -1, -1, to, "minecraft:grass_block", true);
					}
				}
			}
			// (a block of the ground thrown up and out every so often, spun round the funnel)
			if (k % 3 == 0) {
				double a = 2.0 * Math.PI * mh(k, seed, 0x5e);
				double ox = StrictMath.cos(a) * r * 0.8, oz = StrictMath.sin(a) * r * 0.8;
				double vx = -StrictMath.sin(a) * 0.55 + StrictMath.cos(a) * 0.25, vz = StrictMath.cos(a) * 0.55 + StrictMath.sin(a) * 0.25;
				double vy = 0.7 + 0.4 * mh(k, seed, 0x5f);
				String blk = new String[] {"minecraft:dirt", "minecraft:coarse_dirt", "minecraft:oak_leaves", "minecraft:gravel"}[(int) (mh(k, seed, 0x60) * 4.0) % 4];
				int x = (int) Math.floor(fx + ox), z = (int) Math.floor(fz + oz);
				q.at((float) t, "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves run summon minecraft:falling_block ~ ~0.5 ~ {BlockState:"
						+ Plan.fallingState(blk) + ",Time:1,DropItem:0b,CancelDrop:1b,Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
			}
		}
		for (Blocks.Timed e : b.splitBy((x, z) -> when.getOrDefault(RustMath.key(x, z), 0.0f))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
	}

	/**
	 * The funnel's roar, played where it is every second of its life (vortex.rs's `roar`). `block @s` at a point is sent as a sound
	 * packet (StrikeViewers.followingSound) and fades over the sound's own 320 blocks, as Horizon's; through the `playsound` command, as
	 * `@a` at volume 1 or under, only a player within 16 blocks of the funnel was sent it.
	 */
	static void roar(Plan q, Funnel f, String event, double[] c, double[] track) {
		double t = f.t0;
		while (t < f.t1 - 0.5) {
			double[] p = f.at(t + 0.8);
			int k = Math.min((int) RustMath.round((t + 0.8 - f.t0) / VX_DT), Math.max(track.length - 1, 0));
			double[] at = {c[0] + p[0], c[1] + (k < track.length ? track[k] : 0.0) + 6.0, c[2] + p[1]};
			float v = (float) (0.45 + 0.55 * f.touch(t + 0.8));
			q.at((float) t, "playsound " + event + " block @s " + Plan.num(at[0]) + " " + Plan.num(at[1]) + " " + Plan.num(at[2]) + " " + Plan.num(v) + " 1.00");
			t += 1.0;
		}
	}
}
