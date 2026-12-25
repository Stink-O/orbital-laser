package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.payload.PlTable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The pass's own words of the table (NlWords.HEAD, NlWords.OWN), worked out once by the server. shaders/naughtylist.wgsl reads them
 * at the same offsets (NlTableTest holds the two together).
 */
public final class NlTable {
	private NlTable() {}

	/** The land's heights (PlTable.hfPack's words, 96 by 96 and a header of 8): given once the world has answered. */
	public static final int HF = NlWords.OWN;
	/** The sleigh's way, x y z a sample; the last present's fall, the same. */
	public static final int WAY = HF + 8 + PlTable.PL_HN * PlTable.PL_HN, WAYS = 288, FALL = WAY + 3 * WAYS, FALLS = 48;
	/** The cuts in the order they start: ax az bx bz t0 t1 half width, colour. */
	public static final int CUT = FALL + 3 * FALLS, CUT_W = 8, CUTS = 3 * NlBeams.DEER;
	/** The baubles in the smoke: which way round it (cosine, sine), its tier and how far up that tier's slope, when it lights (seconds after HIT). */
	public static final int ORN = CUT + CUT_W * CUTS, ORN_W = 4, ORNS = 32;
	/** The small debris: way out (x z), start radius, speeds out and up, delay, size plus 4 times its
	 * kind (0 coal, 1 paper, 2 ribbon, 3 spark), turning; in clumps of CLUMP that fly much the same way, coal first, then paper and
	 * ribbon, then sparks. */
	public static final int DB = ORN + ORN_W * ORNS, DB_W = 8, DEBRIS = 165, CLUMP = 5;
	/** A ball round each clump: its middle's speed x y z, delay, how far that is out, the drag and the fall; the ball's size and
	 * how fast it grows. */
	public static final int DC = DB + DB_W * DEBRIS, DC_W = 9, CLUMPS = DEBRIS / CLUMP;
	private static final int COAL = 40, PAPER = 75;
	/** The header: the way's samples, start and step; the wind x z; the fall's samples, start and step; the moon's direction and size. */
	public static final int H_WAY = 0, H_WIND = 3, H_FALL = 5, H_MOON = 9;
	/** In the header, five words a thrown present: thrown at, lands at, x z (world axes), size. */
	public static final int THR = 13, THR_W = 5;
	/** The way's first sample and the time between two. */
	public static final double WAY_T0 = -2.4, WAY_DT = 0.196;
	/** The moon's half size, a share of its distance (about ten degrees). */
	public static final double MOON_R = 0.175;
	/** How far under the sleigh the last present hangs. */
	private static final double HANGS = 17.0;

	/** The whole table as the strike starts (NlWords.SIZE words; the live ones 0). */
	public static int[] table(NlGeo g, float seed) {
		float[] w = new float[NlWords.SIZE];
		double dt = (NlClock.HIT - NlClock.DROP) / (FALLS - 1.0);
		w[H_WAY] = WAYS;
		w[H_WAY + 1] = (float) WAY_T0;
		w[H_WAY + 2] = (float) WAY_DT;
		double wa = mh(1, g.seed, 0x501) * Math.PI * 2, ws = 1.3 + 0.8 * mh(2, g.seed, 0x501);
		w[H_WIND] = (float) (Math.cos(wa) * ws);
		w[H_WIND + 1] = (float) (Math.sin(wa) * ws);
		w[H_FALL] = FALLS;
		w[H_FALL + 1] = NlClock.DROP;
		w[H_FALL + 2] = (float) dt;
		// (the moon stands behind the team as they cross it, from where the player stands)
		double[] s = g.at(NlClock.MOON);
		double mx = s[0] - g.me[0], my = s[1] - g.me[1] - 1.6, mz = s[2] - g.me[2], ml = Math.sqrt(mx * mx + my * my + mz * mz);
		w[H_MOON] = (float) (mx / ml);
		w[H_MOON + 1] = (float) (my / ml);
		w[H_MOON + 2] = (float) (mz / ml);
		w[H_MOON + 3] = (float) MOON_R;
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			float[] h = NlClock.THROWS[i];
			double[] at = g.lands(i);
			put(w, THR + i * THR_W, h[0], h[1], at[0], at[1], h[4]);
		}
		way(w, WAY, g);
		fall(w, FALL, g);
		int k = CUT;
		List<Integer> colours = new ArrayList<>();
		for (NlBeams.Cut c : NlBeams.cuts(g)) {
			put(w, k, c.ax(), c.az(), c.bx(), c.bz(), c.t0(), c.t1(), c.width());
			colours.add(c.colour());
			k += CUT_W;
		}
		baubles(w, g.seed);
		debris(w, g.seed);
		int[] out = new int[w.length];
		for (int i = 0; i < w.length; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		for (int i = 0; i < colours.size(); i++) {
			out[CUT + i * CUT_W + 7] = colours.get(i);
		}
		System.arraycopy(trails(g), 0, out, NlWords.TRAIL, NlWords.TRAIL_W * NlWords.TRAILS);
		System.arraycopy(NlFrost.words(g.seed), 0, out, NlWords.FROST, NlFrost.WORDS);
		return out;
	}

	private static void put(float[] w, int at, double... v) {
		for (int i = 0; i < v.length; i++) {
			w[at + i] = (float) v[i];
		}
	}

	/** The sleigh's way again, for a flight lifted over the land (NlGeo with its lifts): 3 * WAYS words, for WAY. */
	public static int[] way(NlGeo g) {
		float[] w = new float[3 * WAYS];
		way(w, 0, g);
		int[] out = new int[w.length];
		for (int i = 0; i < w.length; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}

	/** The last present's fall again, for the same: 3 * FALLS words, for FALL. */
	public static int[] fall(NlGeo g) {
		float[] w = new float[3 * FALLS];
		fall(w, 0, g);
		int[] out = new int[w.length];
		for (int i = 0; i < w.length; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}

	private static void way(float[] w, int at, NlGeo g) {
		for (int i = 0; i < WAYS; i++) {
			double t = WAY_T0 + WAY_DT * i;
			put(w, at + 3 * i, g.at(t));
		}
	}

	/** A steady speed come on over the first third of a second. */
	static double eased(double u) {
		return u - 0.3 * (1 - Math.exp(-u / 0.3));
	}

	/** As NlCast lets it go: the speed it had blown out of it, down onto the burst. */
	private static void fall(float[] w, int at, NlGeo g) {
		double t0 = NlClock.DROP, T = NlClock.HIT - t0, h = 0.02;
		double[] a = g.at(t0), b = g.at(t0 - h), v = {(a[0] - b[0]) / h, (a[1] - b[1]) / h, (a[2] - b[2]) / h};
		a[1] -= HANGS;
		double k = NlGeo.lastDrag(a[0], a[2], v[0], v[2], T), eT = (1 - Math.exp(-k * T)) / k;
		double pull = 2 * (a[1] + v[1] * T - NlClock.BURST) / (T * T);
		for (int i = 0; i < FALLS; i++) {
			double u = T * i / (FALLS - 1), e = (1 - Math.exp(-k * u)) / k, s = eased(u) / eased(T);
			put(w, at + 3 * i, a[0] + v[0] * e - (a[0] + v[0] * eT) * s, a[1] + v[1] * u - pull * u * u / 2, a[2] + v[2] * e - (a[2] + v[2] * eT) * s);
		}
	}

	/** Most on the lowest and widest tier, spread round each and up its slope, lit one after another from the first to come to rest. */
	private static void baubles(float[] w, int seed) {
		int[] many = {11, 9, 7, 5};
		double[] from = {3.2, 3.6, 4.1, 4.7};
		int k = 0;
		for (int tier = 0; tier < 4; tier++) {
			double turn = mh(tier, seed, 0x511) * Math.PI * 2;
			for (int i = 0; i < many[tier]; i++, k++) {
				double a = turn + (i + 0.5 * mh(k, seed, 0x512)) * Math.PI * 2 / many[tier];
				double up = (i & 1) == 0 ? 0.03 + 0.12 * mh(k, seed, 0x513) : 0.34 + 0.4 * mh(k, seed, 0x513);
				put(w, ORN + k * ORN_W, Math.cos(a), Math.sin(a), tier + up, from[tier] + 2.2 * mh(k, seed, 0x514));
			}
		}
	}

	/** Sorted into clumps, so a ray need only look at the pieces of the few it passes near. */
	private static void debris(float[] w, int seed) {
		float[][] d = new float[DEBRIS][DB_W];
		for (int i = 0; i < DEBRIS; i++) {
			double u = mh(i, seed, 0x521), v = mh(i, seed, 0x522), z = mh(i, seed, 0x523), a = Math.PI * 2 * mh(i, seed, 0x524);
			int kind = i < COAL ? 0 : i < COAL + PAPER ? (i % 3 < 2 ? 1 : 2) : 3;
			double out, up, size;
			switch (kind) {
				case 0 -> {
					out = 9 + 46 * u;
					up = 38 + 62 * v;
					size = 0.3 + 1.9 * z * z * z;
				}
				case 1, 2 -> {
					out = 60 + 190 * u;
					up = 60 + 120 * v;
					size = 0.55 + 0.75 * z;
				}
				default -> {
					out = 30 + 110 * u;
					up = 30 + 80 * v;
					size = 0.35 + 0.5 * z;
				}
			}
			put(d[i], 0, Math.cos(a), Math.sin(a), 6 + 26 * mh(i, seed, 0x525), out, up, 0.05 + 0.5 * mh(i, seed, 0x526), size + 4 * kind,
					(2.5 + 5 * mh(i, seed, 0x527)) * (mh(i, seed, 0x528) < 0.5 ? -1 : 1));
		}
		clump(d, 0, COAL);
		clump(d, COAL, COAL + PAPER);
		clump(d, COAL + PAPER, DEBRIS);
		for (int i = 0; i < DEBRIS; i++) {
			System.arraycopy(d[i], 0, w, DB + i * DB_W, DB_W);
		}
		for (int c = 0; c < CLUMPS; c++) {
			ball(w, d, c);
		}
	}

	private static double speed(float[] p, int axis) {
		return axis == 0 ? p[0] * p[3] : axis == 1 ? p[4] : p[1] * p[3];
	}

	/** Pieces from a to b (their number a multiple of CLUMP) sorted by halving them along the way their speeds differ most. */
	private static void clump(float[][] d, int a, int b) {
		if (b - a <= CLUMP) {
			return;
		}
		int axis = 0;
		double most = -1;
		for (int k = 0; k < 3; k++) {
			double lo = 1e9, hi = -1e9;
			for (int i = a; i < b; i++) {
				lo = Math.min(lo, speed(d[i], k));
				hi = Math.max(hi, speed(d[i], k));
			}
			if (hi - lo > most) {
				most = hi - lo;
				axis = k;
			}
		}
		int by = axis, mid = a + (b - a) / CLUMP / 2 * CLUMP;
		Arrays.sort(d, a, b, java.util.Comparator.comparingDouble(p -> speed(p, by)));
		clump(d, a, mid);
		clump(d, mid, b);
	}

	private static void ball(float[] w, float[][] d, int c) {
		int i0 = c * CLUMP, kind = (int) (d[i0][6] / 4);
		double k = kind == 0 ? 0.08 : kind == 3 ? 0.4 : 1.05, g = kind == 1 || kind == 2 ? 6.5 : 14.0;
		double[] v = new double[3];
		double t0 = 9, t1 = 0, off = 0, grow = 0;
		for (int i = i0; i < i0 + CLUMP; i++) {
			for (int a = 0; a < 3; a++) {
				v[a] += speed(d[i], a) / CLUMP;
			}
			t0 = Math.min(t0, d[i][5]);
			t1 = Math.max(t1, d[i][5]);
			off = Math.max(off, d[i][2]);
		}
		for (int i = i0; i < i0 + CLUMP; i++) {
			double dx = speed(d[i], 0) - v[0], dy = speed(d[i], 1) - v[1], dz = speed(d[i], 2) - v[2];
			grow = Math.max(grow, Math.sqrt(dx * dx + dy * dy + dz * dz));
		}
		// (where the pieces start round the burst, how they swing, their own size)
		put(w, DC + c * DC_W, v[0], v[1], v[2], (t0 + t1) / 2, (t1 - t0) / 2, k, g, off + (kind == 1 || kind == 2 ? 5 : 0) + 4, grow);
	}

	/** The big pieces that trail smoke (NlWords.TRAIL), each on the very way NlLitter flies it over level land. */
	public static int[] trails(NlGeo g) {
		int[] out = new int[NlWords.TRAIL_W * NlWords.TRAILS];
		List<NlDebris.Piece> all = NlDebris.pieces(g);
		for (int i = 0; i < NlWords.TRAILS; i++) {
			NlDebris.Piece p = all.get(i * all.size() / NlWords.TRAILS);
			org.joml.Vector3f m = NlLitter.middle(p);
			double[] on = NlLitter.touch(p, new double[] {p.x1() + m.x, m.y, p.z1() + m.z});
			double T = p.t1() - NlLitter.hop(p) - p.t0();
			double[] v = {p.x0(), p.y0(), p.z0(), p.t0(), (on[0] - p.x0()) / T, (on[1] - p.y0()) / T + NlDebris.G * T / 2, (on[2] - p.z0()) / T, p.t0() + T};
			for (int k = 0; k < v.length; k++) {
				out[i * NlWords.TRAIL_W + k] = Float.floatToRawIntBits((float) v[k]);
			}
		}
		return out;
	}

	/** How far the heightfield reaches round the target, for a player `dme` off (the Nuke's). */
	public static double hfReach(double dme) {
		return dev.orbital.nuke.NkTable.hfReach(dme);
	}
}
