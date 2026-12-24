package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.*;

import java.util.ArrayList;
import java.util.List;

/**
 * The Plasma's lightning and sparks, worked out each frame from the strike's clock and seed alone, so the server times its cracks to the
 * same strokes (`strokes`). A bolt is a trunk of 32 pieces with up to four branches: it feels its way down, strikes, then strikes again
 * twice along the same way, dimmer, and is gone; its ends stay where they struck. Small arcs snap round the beam's foot, and sparks fly
 * from wherever anything lands. Once the beam is gone the crown's arcs take over (`crownTimes`): tip to tip round the spikes in the smoke,
 * quicker and quicker, then the discharge through every tip at once at REVEAL, then a few more.
 *
 * In the table: from BOLTS the totals (groups, light), GROUPS of 12 words (middle x y z, reach, first chunk, chunks, light, kind, where it
 * struck x y z, the light there), then chunks of 36 (middle x y z, reach, light, width at its start and end, kind, 9 points, 1 spare): kind 0
 * a run of 8 pieces, 1 four sparks, each a pair of points. BOLTS + 2 and + 3: the crown's tips' mean distance from the crater's middle and
 * their mean height (0 before the crown is made), where the pass puts the discharge's light. The pass (plasma.fsh) reads them so: keep it in step.
 */
public final class PsBolts {
	static final int GROUPS = 12, GROUP = 12, CHUNK = 36, FIRST = BOLTS + 4 + GROUPS * GROUP, MOST = (CROWN - FIRST) / CHUNK;
	private static final int SLOTS = 4, SKY = 3;
	private static final double[] PERIOD = {.66, .87, 1.13, 1.9};
	private static final double LIFE = .40, LANDS = .055, SPARKS = .95;
	/** How long the discharge lasts (plasma.fsh's `discharge` has the same light). */
	static final double DISCHARGE = .35;

	private int[] w;
	private float[] g;
	private int groups, chunks, seed;
	private double light;
	/** The crown's highest ends, sector by sector, from the crater's middle (null until the crown is made). */
	private volatile double[][] tips;
	private volatile double ringR, ringY;
	private double[] crownAt;
	/** What `crownTimes` is asked for: one set of times, whatever the strike's seed. */
	private static final int ARC_TIMES = 63;

	void tips(PsCrown c) {
		double[][] out = new double[26][];
		for (int y = CROWN_H - CROWN_BASE - 1; y > 8; y--) {
			for (int z = -CROWN_N / 2; z < CROWN_N / 2; z++) {
				for (int x = -CROWN_N / 2; x < CROWN_N / 2; x++) {
					int s = (int) ((Math.atan2(z, x) / (2 * Math.PI) + .5) * 25.99);
					if (out[s] == null && c.at(x, y, z) != 0) {
						out[s] = new double[] {x, y, z};
					}
				}
			}
		}
		List<double[]> all = new ArrayList<>();
		for (double[] t : out) {
			if (t != null) {
				all.add(t);
			}
		}
		double r = 0, y = 0;
		for (double[] t : all) {
			r += Math.hypot(t[0], t[2]) / all.size();
			y += t[1] / all.size();
		}
		ringR = r;
		ringY = y;
		tips = all.toArray(new double[0][]);
	}

	/**
	 * When each of the crown's arcs starts (strike seconds), in order, from the seed alone: from UP + .4 about one every half second, coming
	 * quicker and quicker (the rate growing as 2 * 3.75^u a second, u going 0 to 1 by the discharge: about seven and a half a second at the
	 * end, each gap jittered by .65 to 1.35), none in the last .14 s before REVEAL; REVEAL itself (exactly PsGeo.REVEAL: the discharge
	 * through every tip at once, DISCHARGE long); then a few sparse ones, further and further apart, the last before REVEAL + 4.
	 */
	public static double[] crownTimes(int seed) {
		List<Double> l = new ArrayList<>();
		double t = UP + .4;
		int k = 0;
		while (t < REVEAL - .14) {
			l.add(t);
			double u = clamp01((t - UP - .4) / (REVEAL - UP - .4));
			t += (.65 + .7 * hash(k++, 11, seed)) / (2 * Math.pow(3.75, u));
		}
		l.add((double) REVEAL);
		double gap = .55;
		for (t = REVEAL + .7 + .3 * hash(k, 12, seed); t < REVEAL + 4; t += gap * (.75 + .5 * hash(k++, 13, seed)), gap *= 1.35) {
			l.add(t);
		}
		double[] o = new double[l.size()];
		for (int i = 0; i < o.length; i++) {
			o[i] = l.get(i);
		}
		return o;
	}

	/** The discharge's light `a` seconds into it: three strokes through the same ways, gone by DISCHARGE (plasma.fsh's `discharge`). */
	static double discharge(double a) {
		if (a < 0 || a >= DISCHARGE) {
			return 0;
		}
		double s = Math.exp(-a / .05) + (a > .10 ? .85 * Math.exp(-(a - .10) / .05) : 0) + (a > .19 ? .7 * Math.exp(-(a - .19) / .06) : 0);
		return 1.25 * s * smooth(DISCHARGE, DISCHARGE - .08, a);
	}

	// ---- when ----------------------------------------------------------------------------------------------------------------------

	private static double birth(int slot, int turn, int seed) {
		return (turn + .38 * hash(turn, slot + 40, seed) + slot * .29) * PERIOD[slot];
	}

	private static boolean strikes(int slot, int turn, int seed) {
		double b = birth(slot, turn, seed), q = hash(turn, slot + 50, seed);
		return slot == SKY ? b > HIT + .4 && b < UP + 1.5 && (b < UP - .5 || b > UP + .1) : b > HIT + .2 && b < UP - .2 && q > .12; // (after UP the crown's arcs are crownTimes')
	}

	/** Every bolt that will strike the land below the beam (not the crown): when it set out, its slot and turn. The server scars the land
	 * where each lands (PsPlan), by `landing`, as the pass draws it. */
	static List<int[]> landers(float seed, List<double[]> born) {
		List<int[]> all = new ArrayList<>();
		for (int s = 0; s < SLOTS; s++) {
			for (int k = 0; k * PERIOD[s] < END; k++) {
				double b = birth(s, k, (int) seed);
				if (strikes(s, k, (int) seed) && (s == SKY || b <= UP)) {
					all.add(new int[] {s, k});
					born.add(new double[] {b + LANDS});
				}
			}
		}
		return all;
	}

	/** Every bolt heard as it lands (client/fx/PlasmaCracks), in order: when, its slot and its turn. */
	public static List<double[]> cracks(float seed) {
		List<double[]> born = new ArrayList<>(), all = new ArrayList<>();
		List<int[]> which = landers(seed, born);
		for (int i = 0; i < which.size(); i++) {
			all.add(new double[] {born.get(i)[0], which.get(i)[0], which.get(i)[1]});
		}
		all.sort((a, b) -> Double.compare(a[0], b[0]));
		return all;
	}

	/** Where one of `cracks` lands, from the target: x, y (the beam's foot's), z, by the path in the table `w`. */
	public static double[] crackAt(double[] crack, int seed, int[] w) {
		int slot = (int) crack[1], turn = (int) crack[2];
		double[] b = foot(w, birth(slot, turn, seed)), l = landing(slot, turn, seed, b);
		return new double[] {l[0], b[1], l[1]};
	}

	/** A number from 0 to 1 for `n` and `k`, always the same. */
	public static double unit(int n, int k) {
		return hash(n, k, 91);
	}

	static double birthOf(int slot, int turn, float seed) {
		return birth(slot, turn, (int) seed);
	}

	/** Where a bolt from the beam's foot `b` (x, y, z, speed x, z) lands, x and z from the target. */
	static double[] landing(int slot, int turn, int seed, double[] b) {
		int k = turn * 8 + slot;
		double way = Math.hypot(b[3], b[4]) > 2 ? Math.atan2(b[4], b[3]) + (hash(k, 3, seed) - .5) * 3 : hash(k, 3, seed) * 6.283;
		double far = slot == SKY ? 48 + 60 * hash(k, 4, seed) : 20 + 34 * hash(k, 4, seed);
		return new double[] {b[0] + Math.cos(way) * far, b[2] + Math.sin(way) * far, way};
	}

	/** Its light `a` seconds after it set out: feeling its way, the stroke, two more along the same way. */
	private double lum(int slot, int turn, double a) {
		if (a < LANDS) {
			return .30;
		}
		double second = LANDS + .09 + .04 * hash(turn, slot, 61), third = second + .08 + .05 * hash(turn, slot, 62);
		double s = Math.exp(-(a - LANDS) / .045) + (a > second ? .75 * Math.exp(-(a - second) / .04) : 0) + (a > third ? .5 * Math.exp(-(a - third) / .05) : 0);
		return s * smooth(LIFE, LIFE - .08, a);
	}

	// ---- where ---------------------------------------------------------------------------------------------------------------------

	private double f(int i) {
		return Float.intBitsToFloat(w[i]);
	}

	private void f(int i, double v) {
		w[i] = Float.floatToRawIntBits((float) v);
	}

	/** Where the beam's foot is drawn at strike time t: x, y, z, and its speed x, z. */
	static double[] foot(int[] w, double t) {
		int n = Math.max(0, Math.min(Math.round(Float.intBitsToFloat(w[COUNT])), SAMPLES));
		double[] o = new double[5];
		if (n == 0) {
			return o;
		}
		double u = Math.max(0, Math.min((t - PsTable.LAG - HIT) / STEP, n - 1));
		int i = (int) u, j = Math.min(i + 1, n - 1);
		for (int c = 0; c < 3; c++) {
			double a = Float.intBitsToFloat(w[PATH + 3 * i + c]), b = Float.intBitsToFloat(w[PATH + 3 * j + c]);
			o[c] = a + (b - a) * (u - i);
			if (c != 1) {
				o[3 + c / 2] = (b - a) / STEP;
			}
		}
		return o;
	}

	/** A bolt's two ends, and whether it struck the land. */
	private double[][] ends(int slot, int turn, double birth, double[] now) {
		int k = turn * 8 + slot;
		double[] b = foot(w, birth);
		double[] l = landing(slot, turn, seed, b);
		double way = l[2];
		if (slot == SKY) {
			double ex = l[0], ez = l[1], off = 30 + 45 * hash(k, 5, seed), turnd = hash(k, 6, seed) * 6.283;
			return new double[][] {{ex + Math.cos(turnd) * off, 200, ez + Math.sin(turnd) * off}, {ex, PsGeo.ground(g, ex, ez) + .3, ez}, {1}};
		}
		double ex = l[0], ez = l[1];
		// (it leaves the beam where the beam is now, and lands where it landed)
		return new double[][] {{now[0] + Math.cos(way) * 2, now[1] + 16 + 50 * hash(k, 5, seed), now[2] + Math.sin(way) * 2}, {ex, PsGeo.ground(g, ex, ez) + .3, ez}, {1}};
	}

	// ---- laid into the table -------------------------------------------------------------------------------------------------------

	/** A jagged way from a to b, n = 2^m pieces: halved again and again, each middle thrown off by less. */
	private double[][] way(double[] a, double[] b, int n, double rough, int k) {
		double[][] p = new double[n + 1][];
		p[0] = a;
		p[n] = b;
		double len = Math.sqrt(Math.pow(b[0] - a[0], 2) + Math.pow(b[1] - a[1], 2) + Math.pow(b[2] - a[2], 2)), off = len * rough;
		for (int s = n; s > 1; s /= 2, off *= .56) {
			for (int i = s / 2; i < n; i += s) {
				double[] u = p[i - s / 2], v = p[i + s / 2], m = new double[3];
				double at = .5 + .22 * (hash(k, i, 70 + seed) - .5);
				for (int c = 0; c < 3; c++) {
					m[c] = u[c] + (v[c] - u[c]) * at + off * 2 * (hash(k, i, 71 + c + seed) - .5);
				}
				p[i] = m;
			}
		}
		return p;
	}

	/** Pieces from..from + 8 of a way as a chunk, none drawn past `front` (pieces). */
	private void run(double[][] p, int from, double front, double lum, double w0, double w1) {
		if (chunks >= MOST || front <= from) {
			return;
		}
		double[][] q = new double[9][];
		for (int i = 0; i < 9; i++) {
			double u = Math.min(from + i, front);
			int a = Math.min((int) u, p.length - 2);
			double e = u - a;
			q[i] = new double[] {p[a][0] + (p[a + 1][0] - p[a][0]) * e, p[a][1] + (p[a + 1][1] - p[a][1]) * e, p[a][2] + (p[a + 1][2] - p[a][2]) * e};
		}
		chunk(q, lum, w0, w1, 0);
	}

	private void chunk(double[][] q, double lum, double w0, double w1, int kind) {
		if (chunks >= MOST) {
			return;
		}
		int at = FIRST + chunks++ * CHUNK;
		double[] m = middle(q);
		for (int c = 0; c < 4; c++) {
			f(at + c, m[c]);
		}
		f(at + 4, lum);
		f(at + 5, w0);
		f(at + 6, w1);
		f(at + 7, kind);
		for (int i = 0; i < 9; i++) {
			for (int c = 0; c < 3; c++) {
				f(at + 8 + 3 * i + c, q[Math.min(i, q.length - 1)][c]);
			}
		}
	}

	private static double[] middle(double[][] q) {
		double[] lo = q[0].clone(), hi = q[0].clone();
		for (double[] p : q) {
			for (int c = 0; c < 3; c++) {
				lo[c] = Math.min(lo[c], p[c]);
				hi[c] = Math.max(hi[c], p[c]);
			}
		}
		double[] m = {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2, 0};
		for (double[] p : q) {
			m[3] = Math.max(m[3], Math.sqrt(Math.pow(p[0] - m[0], 2) + Math.pow(p[1] - m[1], 2) + Math.pow(p[2] - m[2], 2)));
		}
		return m;
	}

	/** The chunks from `first` on made a group. */
	private void group(int first, double lum, int kind, double[] hit, double hitLum) {
		if (groups >= GROUPS || chunks == first) {
			chunks = first;
			return;
		}
		double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
		for (int i = first; i < chunks; i++) {
			int at = FIRST + i * CHUNK;
			for (int c = 0; c < 3; c++) {
				lo[c] = Math.min(lo[c], f(at + c) - f(at + 3));
				hi[c] = Math.max(hi[c], f(at + c) + f(at + 3));
			}
		}
		double[] m = {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2};
		double r = 0;
		for (int i = first; i < chunks; i++) {
			int at = FIRST + i * CHUNK;
			r = Math.max(r, Math.sqrt(Math.pow(f(at) - m[0], 2) + Math.pow(f(at + 1) - m[1], 2) + Math.pow(f(at + 2) - m[2], 2)) + f(at + 3));
		}
		int at = BOLTS + 4 + groups++ * GROUP;
		for (int c = 0; c < 3; c++) {
			f(at + c, m[c]);
			f(at + 8 + c, hit[c]);
		}
		f(at + 3, r);
		f(at + 4, first);
		f(at + 5, chunks - first);
		f(at + 6, lum);
		f(at + 7, kind);
		f(at + 11, hitLum);
	}

	/** Four sparks a chunk, thrown from `o`, `a` seconds ago. */
	private void sparks(double[] o, double a, int n, double speed, double ring, int k, double life) {
		for (int c = 0; c < n; c++) {
			double last = life * (.55 + .45 * hash(k, c, 80));
			if (a >= last) {
				continue;
			}
			double[][] q = new double[9][];
			for (int i = 0; i < 4; i++) {
				int s = c * 4 + i;
				double way = hash(k, s, 81) * 6.283, out = speed * (.25 + .75 * hash(k, s, 82)), up = speed * (.45 + .9 * hash(k, s, 83));
				for (int e = 0; e < 2; e++) {
					double u = Math.max(0, a - e * (.07 + .05 * hash(k, s, 84))), far = ring + out * (1 - Math.exp(-u * 1.3)) / 1.3;
					q[2 * i + e] = new double[] {o[0] + Math.cos(way) * far, o[1] + up * u - 15 * u * u, o[2] + Math.sin(way) * far};
				}
			}
			q[8] = q[7];
			double cool = a / last;
			chunk(q, (1 - cool * cool) * 1.0, cool, .075 + .075 * hash(k, c, 85), 1);
		}
	}

	/** The lightning and sparks at strike time t, written from BOLTS on. */
	void frame(int[] words, double t, float strikeSeed) {
		w = words;
		seed = (int) strikeSeed;
		groups = chunks = 0;
		light = 0;
		if (t > HIT && t < UP + 10) {
			if (g == null || t < HIT + 1 || (int) (t * 20) % 20 == 0) {
				g = g == null ? new float[GRID * GRID] : g;
				for (int i = 0; i < g.length; i++) {
					g[i] = (float) f(GROUND + i);
				}
			}
			double[] now = foot(w, t);
			for (int s = 0; s < SLOTS; s++) {
				bolt(s, t, now);
			}
			if (t < UP) {
				arcs(t, now);
				flung(t);
			} else if (t < REVEAL + 4.5) {
				crown(t);
			}
		}
		f(BOLTS, groups);
		f(BOLTS + 1, Math.min(light, 1.4));
		f(BOLTS + 2, tips == null ? 0 : ringR);
		f(BOLTS + 3, tips == null ? 0 : ringY);
	}

	// ---- the crown's arcs ----------------------------------------------------------------------------------------------------------

	private double[] tip(int i) {
		double[] q = tips[(i % tips.length + tips.length) % tips.length];
		return new double[] {f(CENTRE) + q[0], f(CENTRE + 1) + q[1], f(CENTRE + 2) + q[2]};
	}

	private static double[] mid(double[] a, double[] b, double up) {
		return new double[] {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2 + up, (a[2] + b[2]) / 2};
	}

	/** The middle of the crown's arc `i` (not counting the discharge), from the target, or null before the crown is made. */
	double[] arcAt(int i) {
		if (tips == null || tips.length < 6 || crownAt == null) {
			return null;
		}
		int n = tips.length, at = i;
		for (int k = 0; k <= at && k < crownAt.length; k++) {
			if (crownAt[k] == REVEAL) {
				at++;
				break;
			}
		}
		int ti = (int) (hash(at, 1, seed + 300) * n), tj = ti + 1 + (int) (hash(at, 2, seed + 300) * 4);
		return mid(tip(ti), tip(tj), 0);
	}

	/** The arcs between the crown's tips at t (after UP): the discharge first (it needs the most room), then the rest, each as a bolt is. */
	private void crown(double t) {
		double[][] tp = tips;
		if (tp == null || tp.length < 6) {
			return;
		}
		if (crownAt == null) {
			crownAt = crownTimes(ARC_TIMES); // (always the same times: each arc has its own sound, client/fx/PlasmaWorld.ARCS)
		}
		if (t >= REVEAL && t < REVEAL + DISCHARGE) {
			discharge(t, tp.length);
		}
		for (int i = 0; i < crownAt.length && crownAt[i] <= t; i++) {
			double a = t - crownAt[i];
			if (a >= LIFE || crownAt[i] == REVEAL) {
				continue;
			}
			int n = tp.length, k = 100000 + i * 8;
			int ti = (int) (hash(i, 1, seed + 300) * n), tj = ti + 1 + (int) (hash(i, 2, seed + 300) * 4);
			double[] e0 = tip(ti), e1 = tip(tj);
			// (dim at first, brighter as they crowd towards the discharge)
			double lum = lum(7, i, a) * (crownAt[i] < REVEAL ? .5 + .4 * clamp01((crownAt[i] - UP) / (REVEAL - UP)) : .6);
			double front = a < LANDS ? 32 * Math.pow(a / LANDS, .8) : 32, first = a < LANDS + .08 ? 1 : .22;
			double[][] p = way(e0, e1, 32, .16, k);
			int from = chunks;
			for (int r = 0; r < 4; r++) {
				run(p, r * 8, front, lum, 1.5, 1.5);
			}
			for (int f = 0; f < 2; f++) {
				int at = 6 + (int) (20.0 * (f + hash(k, f, 90)) / 2);
				double[] o = p[at], end = new double[3];
				double len = 4 + 6 * hash(k, f, 91), turnd = hash(k, f, 92) * 6.283;
				double[] side = {Math.cos(turnd), -.6 - .4 * hash(k, f, 93), Math.sin(turnd)};
				for (int c = 0; c < 3; c++) {
					end[c] = o[c] + side[c] * len;
				}
				run(way(o, end, 8, .2, k * 16 + f + 1), 0, a < LANDS ? (front - at) * .5 : 8, lum * first * .6, .65, .2);
			}
			double struck = a >= LANDS ? lum : 0;
			light += .3 * struck;
			group(from, lum, 0, mid(e0, e1, 0), struck);
		}
	}

	/** The discharge `a` seconds in: a chain round every tip (in five groups, each lighting round its middle tip) and three across the crater. */
	private void discharge(double t, int n) {
		double a = t - REVEAL, lum = discharge(a);
		light += 1.1 * lum;
		int per = (n + 4) / 5;
		for (int g0 = 0; g0 < n; g0 += per) {
			int from = chunks;
			for (int i = g0; i < Math.min(n, g0 + per); i++) {
				double ai = a - .035 * hash(i, 20, seed); // (all at once, near enough: a ripple too quick to follow)
				if (ai < 0) {
					continue;
				}
				double front = ai < .03 ? 16 * Math.pow(ai / .03, .8) : 16;
				double[][] p = way(tip(i), tip(i + 1), 16, .22, 200000 + i * 31);
				run(p, 0, front, lum, 1.25, 1.25);
				run(p, 8, front, lum, 1.25, 1.25);
			}
			group(from, lum, 0, mid(tip(g0 + per / 2), tip(g0 + per / 2), 2), lum * .9);
		}
		for (int c = 0; c < 3; c++) {
			double ai = a - .02 - .05 * hash(c, 23, seed);
			if (ai < 0) {
				continue;
			}
			int i = (int) (hash(c, 21, seed) * n), j = i + n / 2 + (int) ((hash(c, 22, seed) - .5) * n / 4);
			double[] e0 = tip(i), e1 = tip(j);
			double front = ai < .045 ? 32 * Math.pow(ai / .045, .8) : 32;
			double[][] p = way(e0, e1, 32, .13, 210000 + c * 17);
			int from = chunks;
			for (int r = 0; r < 4; r++) {
				run(p, r * 8, front, lum, 1.4, 1.4);
			}
			for (int f = 0; f < 2; f++) {
				int at = 8 + 16 * f + (int) (6 * hash(c, f, 24));
				double[] o = p[at], end = {o[0] + 8 * (hash(c, f, 25) - .5), o[1] - 6 - 10 * hash(c, f, 26), o[2] + 8 * (hash(c, f, 27) - .5)};
				run(way(o, end, 8, .2, 220000 + c * 4 + f), 0, ai < .045 ? 0 : 8, lum * .6, .8, .2);
			}
			group(from, lum * 1.2, 0, mid(e0, e1, -6), lum * 1.1);
		}
	}

	private void bolt(int slot, double t, double[] now) {
		int turn = (int) Math.floor(t / PERIOD[slot] - slot * .29);
		double a = t - birth(slot, turn, seed);
		if (a < 0) {
			a = t - birth(slot, --turn, seed);
		}
		if (turn < 0 || a >= SPARKS + LANDS || !strikes(slot, turn, seed)) {
			return;
		}
		double[][] e = ends(slot, turn, t - a, now);
		if (e == null) {
			return;
		}
		int k = turn * 8 + slot;
		boolean sky = slot == SKY, crown = e[2][0] == 0;
		if (a < LIFE) {
			double lum = lum(slot, turn, a) * (crown ? .7 : 1), front = a < LANDS ? 32 * Math.pow(a / LANDS, .8) : 32, first = a < LANDS + .08 ? 1 : .22;
			double[][] p = way(e[0], e[1], 32, sky ? .11 : crown ? .16 : .13, k);
			int from = chunks;
			for (int i = 0; i < 4; i++) {
				run(p, i * 8, front, lum, sky ? 1.7 : 1, sky ? 1.7 : 1);
			}
			int forks = sky ? 5 : crown ? 2 : 4;
			for (int i = 0; i < forks; i++) {
				int at = 3 + (int) (24.0 * (i + hash(k, i, 90)) / forks);
				double[] o = p[at];
				double left = Math.sqrt(Math.pow(e[1][0] - o[0], 2) + Math.pow(e[1][1] - o[1], 2) + Math.pow(e[1][2] - o[2], 2)), len = left * (.35 + .35 * hash(k, i, 91)), turnd = hash(k, i, 92) * 6.283;
				double[] end = new double[3];
				double[] side = {Math.cos(turnd), -.25 - .5 * hash(k, i, 93), Math.sin(turnd)};
				for (int c = 0; c < 3; c++) {
					end[c] = o[c] + ((e[1][c] - o[c]) / Math.max(left, 1) * .75 + side[c] * .7) * len;
				}
				end[1] = Math.max(end[1], PsGeo.ground(g, end[0], end[2]) + .3);
				run(way(o, end, 8, .16, k * 16 + i + 1), 0, a < LANDS ? (front - at) * .5 : 8, lum * first * .6, sky ? 1 : .65, .2);
			}
			double struck = a >= LANDS ? lum : 0;
			light += (sky ? .8 : .3) * struck;
			group(from, lum * (sky ? 1.5 : 1), 0, e[1], struck * (sky ? 2.2 : 1));
		}
		if (a > LANDS && !crown) {
			int from = chunks;
			sparks(e[1], a - LANDS, sky ? 6 : 4, sky ? 23 : 16, 0, k, SPARKS);
			group(from, 1, 1, e[1], 0);
		}
	}

	/** The arcs round the beam's foot: short, quick, from its side to the land or to itself. */
	private void arcs(double t, double[] now) {
		int from = chunks;
		double most = 0;
		for (int s = 0; s < 5; s++) {
			double life = .11 + .025 * s;
			int turn = (int) Math.floor(t / life + s * .37), k = turn * 8 + s;
			double a = t / life + s * .37 - turn;
			if (hash(k, 1, 100 + seed) < .34) {
				continue;
			}
			double way = hash(k, 2, 100 + seed) * 6.283, to = way + (hash(k, 3, 100 + seed) - .5) * 1.5, far = 9 + 11 * hash(k, 4, 100 + seed), top = 3 + 12 * hash(k, 5, 100 + seed);
			double[] p = {now[0] + Math.cos(way) * 4.5, now[1] + top, now[2] + Math.sin(way) * 4.5}, e = {now[0] + Math.cos(to) * far, 0, now[2] + Math.sin(to) * far};
			e[1] = PsGeo.ground(g, e[0], e[2]) + .3;
			double lum = .75 * (1 - a * .8);
			run(way(p, e, 8, .2, k + 5000), 0, 8, lum, .6, .4);
			most = Math.max(most, lum);
		}
		group(from, most, 0, now, .25 * most);
	}

	/** Sparks flung from where the beam ploughs the land. */
	private void flung(double t) {
		int from = chunks;
		double[] o = foot(w, t);
		for (int s = 0; s < 7; s++) {
			double period = .84, q = t / period + s / 7.0;
			int turn = (int) Math.floor(q);
			double a = (q - turn) * period, born = t - a;
			if (born < HIT) {
				continue;
			}
			double[] b = foot(w, born);
			sparks(b, a, 4, t > LOCK ? 30 : 23, 5, turn * 8 + s + 9000, period);
		}
		group(from, 1, 1, o, 0);
	}
}
