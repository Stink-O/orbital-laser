package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.*;

/**
 * Where on the beam its lens flare sits and how much of it shows, kept from one frame to the next so that it is steady. It sits at the beam's foot; as the land comes before
 * that it rides the land's own edge, the lowest of the beam that shows, which moves as smoothly as the beam does; trees never move it, only
 * dim it a little; and behind anything solid it is out before it can be seen lying on it.
 */
public final class PsFlare {
	/** What is on the straight line from the eye to a place (offsets from the target, as the table's) in the world's own blocks. */
	public interface Sight {
		/** CLEAR, THIN (only trees in the way) or SOLID. */
		int at(double x, double y, double z);
	}

	public static final int CLEAR = 0, THIN = 1, SOLID = 2;

	/** How far over the foot it sits, and the highest up the beam it goes, blocks. */
	private static final double RIM = 2.5, HIGHEST = 100;
	/** How often it looks, seconds; how quickly it moves (up, down, and among the growing spikes), and dims behind solid land and else, a second. */
	private static final double LOOK = .05, RISE = 18, FALL = 7, MOVE_LOCKED = 5, HIDE = 14, DIM = 4;
	/** It goes by the middle one of its last looks, so what only passes before it does not move it. */
	private static final int LOOKS = 5;
	/** How much of it shows behind trees. */
	private static final double THROUGH_TREES = .65;

	private final double[] seen = new double[LOOKS];
	private int looks, hidden;
	/** Its height over the foot, how fast that changes, and how much of it shows. */
	private double lift, moving, shown, wantLift, stood;
	/** How far over the foot it sits now: at the trench's rim seen from the side, down in the trench where the beam ends seen from above. */
	private double over = RIM;
	private double looked = -1, last = -1;
	private float[] land;

	/** Forget everything (the table was made anew). */
	void again() {
		last = looked = -1;
		land = null;
	}

	/** The words FLARE (its height over the target) and FLARE + 1 (0 to 1) for time t, the eye at (ex, ey, ez) from the target. */
	void frame(int[] w, float t, double ex, double ey, double ez, Sight sight) {
		if (t < HIT || t > UP + .3) {
			last = -1;
			w[FLARE + 1] = 0;
			return;
		}
		boolean locked = f(w, LOCKED) > 0;
		double x = f(w, locked ? CENTRE : BEAM), foot = locked ? f(w, CENTRE + 1) - 1 : f(w, BEAM + 1), z = f(w, locked ? CENTRE + 2 : BEAM + 2);
		boolean first = last < 0 || t < last || t - last > .5;
		// how far up the spikes have come (the pass's risen()): they are not in the world while they grow
		double u = clamp01((t - LOCK - .6) / (UP + .15 - LOCK - .6)), up = locked ? Math.pow(u, 1.3) : 0;
		double steep = smooth(.45, .8, (ey - foot) / Math.max(1, Math.sqrt((ex - x) * (ex - x) + (ey - foot) * (ey - foot) + (ez - z) * (ez - z))));
		over = RIM - (f(w, TERRAIN) > 0 ? steep : 0) * (TRENCH_D + 6 * clamp01((t - LOCK) / (UP - LOCK)));
		if (first) {
			looks = 0;
		} else if (lift > over + 1) {
			lift += stood - foot; // (riding the land's edge it stays there as the foot drops or climbs behind it)
		}
		stood = foot;
		if (first || t - looked >= LOOK || t < looked) {
			looked = t;
			seen[looks++ % LOOKS] = lowest(w, x, z, foot, ex, ey, ez, up, sight);
			double[] lately = java.util.Arrays.copyOf(seen, Math.min(looks, LOOKS));
			java.util.Arrays.sort(lately);
			wantLift = lately[lately.length / 2];
			if (first) {
				lift = wantLift;
				moving = 0;
			}
			hidden = wantLift >= HIGHEST ? SOLID : cover(w, x, foot + Math.max(lift, 1) + (locked ? .5 : 3), z, foot, ex, ey, ez, up, sight);
		}
		// (a spring that never swings past: solved whole, so it is the same at any frame rate)
		double dt = first ? 0 : t - last, k = locked ? MOVE_LOCKED : wantLift > lift ? RISE : FALL, a = lift - wantLift, b = moving + k * a, e = Math.exp(-k * dt);
		lift = wantLift + (a + b * dt) * e;
		moving = (moving - k * b * dt) * e;
		double want = hidden == SOLID ? 0 : hidden == THIN ? THROUGH_TREES : 1;
		shown = first ? want : shown + (want - shown) * (1 - Math.exp(-(hidden == SOLID ? HIDE : DIM) * dt));
		last = t;
		w[FLARE] = Float.floatToRawIntBits((float) (foot + lift));
		// (a little less from higher up the beam: the foot is the brightest of it)
		w[FLARE + 1] = Float.floatToRawIntBits((float) (shown / (1 + Math.max(0, lift - over) / 60)));
	}

	/** The lowest of the beam over its foot that nothing solid hides (HIGHEST: none of it). */
	private double lowest(int[] w, double x, double z, double foot, double ex, double ey, double ez, double up, Sight sight) {
		if (land == null && f(w, GROUND) != 0) {
			land = new float[GRID * GRID];
			for (int i = 0; i < land.length; i++) {
				land[i] = f(w, GROUND + i);
			}
		}
		double at = over;
		if (cover(w, x, foot + at, z, foot, ex, ey, ez, 0, sight) == SOLID) {
			if (cover(w, x, foot + HIGHEST, z, foot, ex, ey, ez, 0, sight) == SOLID) {
				return HIGHEST;
			}
			// (the land hides all below its edge and nothing over it: halved down to that)
			double lo = over, hi = HIGHEST;
			for (int i = 0; i < 8; i++) {
				double m = (lo + hi) / 2;
				if (cover(w, x, foot + m, z, foot, ex, ey, ez, 0, sight) == SOLID) {
					lo = m;
				} else {
					hi = m;
				}
			}
			at = hi + 1;
		}
		// (and over the spikes growing round it, or between two of them)
		while (up > 0 && at < 70 && spiked(w, x, foot + at, z, foot, ex, ey, ez, up)) {
			at += 3;
		}
		return at;
	}

	private int cover(int[] w, double x, double y, double z, double foot, double ex, double ey, double ez, double up, Sight sight) {
		double dx = ex - x, dy = ey - y, dz = ez - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (d < 1) {
			return CLEAR;
		}
		// the land round the target as the server read it: there however far off it is, loaded here or not
		if (land != null) {
			for (double s = 6; s < Math.min(d - 24, 230); s += 3) {
				double px = x + dx / d * s, pz = z + dz / d * s;
				if (Math.abs(px) > 158 || Math.abs(pz) > 158) {
					break;
				}
				if (ground(land, px, pz) > y + dy / d * s + 1.5) {
					return SOLID;
				}
			}
		}
		return up > 0 && spiked(w, x, y, z, foot, ex, ey, ez, up) ? SOLID : sight.at(x, y, z);
	}

	private static boolean spiked(int[] w, double x, double y, double z, double foot, double ex, double ey, double ez, double up) {
		double dx = ex - x, dy = ey - y, dz = ez - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		for (double s = 3; s < Math.min(d, 120); s += 1.2) {
			if (spike(w, dx / d * s, y + dy / d * s - foot, dz / d * s, up)) {
				return true;
			}
		}
		return false;
	}

	/** Is a block of the crown up at this place from its middle? (The pass's solid() and due(), its low blocks first, without their raggedness.) */
	private static boolean spike(int[] w, double x, double y, double z, double up) {
		int i = (int) Math.floor(x + CROWN_N / 2 + .5), j = (int) Math.floor(y + CROWN_BASE), k = (int) Math.floor(z + CROWN_N / 2 + .5);
		if (i < 0 || j < 0 || k < 0 || i >= CROWN_N || j >= CROWN_H || k >= CROWN_N) {
			return false;
		}
		int at = (j * CROWN_N + k) * CROWN_N + i;
		return (w[CROWN + (at >> 5)] >>> (at & 31) & 1) != 0
				&& (up >= 1 || j / (double) CROWN_H * .62 + .15 + .08 * clamp01(Math.hypot(x, z) / 60) < up);
	}

	private static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}
}
