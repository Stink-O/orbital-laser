package dev.orbital.naughtylist;

import java.util.ArrayList;
import java.util.List;

/**
 * The reindeer's lasers: on each run the lead (deer 0, the one with the red nose, in front in the middle) burns the main line and
 * each of the eight others a side branch, so three runs burn a six-armed snowflake. Every one of the twenty-seven is a colour of its
 * own. Used by the land (what is cut, when), the client's characters (where each looks) and the pass (through the live words).
 */
public final class NlBeams {
	private NlBeams() {}

	public static final int DEER = 9;

	/** A colour a run a deer, 0xRRGGBB; deer 0 is the red nose. No two alike. */
	public static final int[][] COLOUR = {
			{0xFF1A1A, 0x12C24A, 0xFFC02E, 0xF4F8FF, 0x5CC8FF, 0xC01440, 0x9BE83C, 0xFF7A1E, 0xFF8FA8},
			{0xFF3B22, 0xFFE07A, 0x0E9F6E, 0xBFE9FF, 0xE8264E, 0xD7DEE8, 0x2FE0A0, 0xE09A12, 0xB04CFF},
			{0xFF0F3C, 0x3A8CFF, 0xFFF1C9, 0x1F8F2E, 0xFFA83A, 0x7DF5D2, 0xA8122A, 0xFFD400, 0xFF5CC0}};

	/** One straight cut in the land, from (ax, az) at t0 to (bx, bz) at t1, eased ({@link #ease}); `width` its half width. */
	public record Cut(double ax, double az, double bx, double bz, float t0, float t1, float width, int colour, int run, int deer) {}

	/** How far along a branch it is, `u` of its time gone: whipped out hard, slowing into its tip. */
	public static double ease(double u) {
		u = Math.max(0, Math.min(1, u));
		return u * u * u * (u * (u * 6 - 15) + 10) * 0.5 + (1 - (1 - u) * (1 - u)) * 0.5;
	}

	private static final double[] ROOT = {166, 122, -122, -166}, LONG = {40, 62, 62, 40};
	private static final float SLASH = 0.5f;

	/** When run `r`'s line passes `q` along it (from +ARM to -ARM). */
	private static float when(int r, double q) {
		float[] run = NlClock.RUNS[r];
		return run[0] + (run[1] - run[0]) * (float) ((NlClock.ARM - q) / (2 * NlClock.ARM));
	}

	/** Deer `i`'s (1 to 8) branch: 0 to 3 the root, and its side (-1 or 1), the pairs' own side. */
	private static int root(int i) {
		return (i - 1) / 2;
	}

	/** Run `r`'s cut by deer `i`. */
	public static Cut cut(NlGeo g, int r, int i) {
		double a = Math.toRadians(NlClock.RUNS[r][2]), cx = Math.cos(a), cz = Math.sin(a);
		if (i == 0) {
			double[] p = g.world(cx * NlClock.ARM, 0, cz * NlClock.ARM), q = g.world(-cx * NlClock.ARM, 0, -cz * NlClock.ARM);
			return new Cut(p[0], p[2], q[0], q[2], NlClock.RUNS[r][0], NlClock.RUNS[r][1], 6.0f, COLOUR[r][0], r, 0);
		}
		int k = root(i), s = (i & 1) == 0 ? 1 : -1;
		double q = ROOT[k], b = a + (q < 0 ? Math.PI : 0) + s * Math.toRadians(58);
		double x = cx * q, z = cz * q;
		double[] p = g.world(x, 0, z), e = g.world(x + Math.cos(b) * LONG[k], 0, z + Math.sin(b) * LONG[k]);
		float t = when(r, q);
		return new Cut(p[0], p[2], e[0], e[2], t, t + SLASH, 4.0f, COLOUR[r][i], r, i);
	}

	/** Every cut of the strike, in the order they start. */
	public static List<Cut> cuts(NlGeo g) {
		List<Cut> out = new ArrayList<>();
		for (int r = 0; r < 3; r++) {
			for (int i = 0; i < DEER; i++) {
				out.add(cut(g, r, i));
			}
		}
		out.sort((a, b) -> Float.compare(a.t0(), b.t0()));
		return out;
	}

	/**
	 * Where deer `i`'s beam meets the land at `t`: {x, z, power 0 to 1, run}, or null when it isn't firing. Before its branch a side
	 * deer's beam rides beside the lead's for half a second, closing onto it, then whips out.
	 */
	public static double[] at(NlGeo g, int i, double t) {
		for (int r = 0; r < 3; r++) {
			Cut c = cut(g, r, i);
			double before = i == 0 ? 0 : 0.55;
			if (t < c.t0() - before || t > c.t1() + 0.12) {
				continue;
			}
			double x, z;
			if (i == 0) {
				double u = Math.max(0, Math.min(1, (t - c.t0()) / (c.t1() - c.t0())));
				x = c.ax() + (c.bx() - c.ax()) * u;
				z = c.az() + (c.bz() - c.az()) * u;
			} else if (t < c.t0()) {
				Cut main = cut(g, r, 0);
				double u = (t - main.t0()) / (main.t1() - main.t0()), left = (c.t0() - t) / before, s = (i & 1) == 0 ? 1 : -1;
				double dx = main.bx() - main.ax(), dz = main.bz() - main.az(), l = Math.hypot(dx, dz), off = 13 * left * left * (3 - 2 * left) * s;
				x = main.ax() + dx * u + dz / l * off;
				z = main.az() + dz * u - dx / l * off;
			} else {
				double u = ease((t - c.t0()) / (c.t1() - c.t0()));
				x = c.ax() + (c.bx() - c.ax()) * u;
				z = c.az() + (c.bz() - c.az()) * u;
			}
			double on = Math.min(1, (t - c.t0() + before) / 0.07), off = Math.min(1, (c.t1() + 0.12 - t) / 0.12);
			return new double[] {x, z, on * off, r};
		}
		return null;
	}
}
