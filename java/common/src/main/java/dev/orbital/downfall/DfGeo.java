package dev.orbital.downfall;

import static dev.orbital.util.RustMath.mh;
import dev.orbital.util.RustMath;

/**
 * Where everything of a Downfall is (strike.rs's `DfGeo` and its constants): the target, the player's side, which way
 * the ship came in, how far downrange its stern rests, and the shader's seed give where the ship is at every moment
 * (`pose`), the meteor's hits, the chunks and pieces it sheds and where they land, and the blocks the black hole tears
 * up. The numbers are strike.wgsl's DF_* and df_*: keep them in step.
 */
final class DfGeo {
	static final double MS_EM_X = 70.0, MS_H = 420.0;
	static final float MS_ARRIVE = 3.0f;
	static final double XP = -480.0;
	static final float CUT = 6.8f, TURN0 = 7.2f, TURN1 = 13.2f, FIRE0 = 8.4f, FIRE1 = 10.8f, PERIOD = 0.75f, SPLIT = 11.0f;
	static final double MV = 260.0, LS = 1150.0, ELEV = 0.3;
	static final float ROCK = 15.4f, FALL0 = 17.0f, FALL1 = 30.0f, SLIDE = 2.6f;
	static final double BOW = 0.65;
	static final float OPEN = 40.0f, LIFE = 15.0f;
	static final double SINK0 = 28.0;
	static final float SETTLE = 5.5f;
	static final double EMBED = 72.0, THC = 0.19, THS = 0.05, THR = 0.03, PHC = 0.12, PHR = 0.035;
	static final double HOLE_H = 40.0, NEAR = 360.0, MIN = 40.0, BETA = 0.111;
	static final int DFD_N = 96, CHUNKS = 10;
	static final double G = 16.0;
	static final int SHED = 48, SHED_PER = 6;
	static final float SHED_T0 = 15.9f, SHED_DT = 1.6f;
	static final double[][] HITS = {{-440.0, 150.0, 40.0}, {-300.0, 150.0, -110.0}, {-520.0, 150.0, -150.0}, {-200.0, 150.0, 120.0},
			{-545.0, 150.0, 60.0}, {-360.0, 150.0, 190.0}};
	/** When it has come to rest, buried. */
	static final float REST = FALL1 + SLIDE + SETTLE;
	static final double KEEL_W = 70.0, SKID_W = 60.0, REAL_A = 170.0, SLOPE = 1.1;
	static final double BERM_STRETCH = 30.0, BERM_END = 990.0;
	static final int SLOT = 32;
	static final double CRATER_R = 115.0;
	static final int CRATER_D = 56;
	static final double CRUSH_STRETCH = 60.0;
	/** The steps of `sunkBy`: every 0.05 s from a second before the stern strikes until it is at rest. */
	static final int SINK_N = 184;

	/** How far downrange of the target the stern comes to rest (strike.rs's `df_reach`; the pass reads it as params[14]). */
	static float reach(double[] point, double[] me) {
		double dx = me[0] - point[0], dz = me[2] - point[2];
		double d = Math.sqrt(dx * dx + dz * dz);
		return (float) Math.max(NEAR - d, MIN);
	}

	/** How far it has dropped `r` seconds after it loses lift, as a share of the way down, and how fast (a share a second). */
	static double[] drop(double r) {
		double[] ja = jerk(r / 0.7), jb = jerk((r - 3.2) / 0.6);
		double c = Math.max(0.0, Math.min(1.0, (r - 0.7) / 2.5));
		double dc = c > 0.0 && c < 1.0 ? 1.0 : 0.0;
		double f = Math.max(r - 4.0, 0.0) / 9.0;
		double pi = Math.PI;
		return new double[] {
				0.07 * ja[0] + 0.05 * jb[0] - 0.012 * StrictMath.sin(pi * c) + 0.88 * f * f,
				0.07 * ja[1] / 0.7 + 0.05 * jb[1] / 0.6 - 0.012 * pi / 2.5 * StrictMath.cos(pi * c) * dc + 0.88 * 2.0 * f / 9.0};
	}

	private static double[] jerk(double x) {
		x = Math.max(0.0, Math.min(1.0, x));
		return new double[] {x * x * (3.0 - 2.0 * x), 6.0 * x * (1.0 - x)};
	}

	private static double sm(double x) {
		x = Math.max(0.0, Math.min(1.0, x));
		return x * x * (3.0 - 2.0 * x);
	}

	/** Its pitch and roll `r` seconds after it loses lift, as shares of those it strikes the ground with. */
	static double[] lurch(double r) {
		double free = sm((r - 4.0) / 9.0);
		double wal = (1.0 - sm((r - 9.0) / 4.0)) * sm(r);
		return new double[] {
				0.35 * sm(r / 0.8) + 0.25 * sm((r - 3.2) / 0.7) + 0.4 * free + 0.16 * StrictMath.sin(r * 1.9) * wal,
				0.3 * sm((r - 0.2) / 0.8) + 0.3 * sm((r - 3.3) / 0.7) + 0.4 * free + 0.17 * StrictMath.sin(r * 2.3 + 1.0) * wal};
	}

	static double smooth(float a, float b, float t) {
		double s = Math.max(0.0f, Math.min(1.0f, (t - a) / (b - a)));
		return s * s * (3.0 - 2.0 * s);
	}

	static double[] rot2(double[] v, double a) {
		return new double[] {v[0] * StrictMath.cos(a) - v[1] * StrictMath.sin(a), v[0] * StrictMath.sin(a) + v[1] * StrictMath.cos(a)};
	}

	/** The ship at a moment: its pivot and its axes in the world (along towards the bow, up out of its roof, across). */
	static final class Pose {
		final double[] s, a, u, d;

		Pose(double[] s, double[] a, double[] u, double[] d) {
			this.s = s;
			this.a = a;
			this.u = u;
			this.d = d;
		}

		/** A point of the hull (x along from its middle, y up from its belly, z across) in the world. */
		double[] world(double lx, double ly, double lz) {
			double x = lx - XP;
			double[] o = new double[3];
			for (int k = 0; k < 3; k++) {
				o[k] = s[k] + a[k] * x + u[k] * ly + d[k] * lz;
			}
			return o;
		}
	}

	record Shed(double[] p, double[] v, float te, int cls, double size) {}

	record Chunk(double[] p, double[] v, float tb) {}

	record Torn(int x, int z, float t, boolean wreck, boolean big) {}

	final double[] ax;
	final int mode;
	final double[] h0, hf, c;
	final double y0, by;
	final double[] ps, c0, s1, side;
	final double roll, mz;
	final int seed;
	/** Its belly's line (the height of its middle, and its rise along it) at each step of `sunkBy`, and at rest. */
	final double[][] sink = new double[SINK_N][];
	double[] rest;

	DfGeo(double[] point, int by, float wing, int mode, float reach, float shaderSeed) {
		double wc = (float) StrictMath.cos(wing), ws = (float) StrictMath.sin(wing);
		this.ax = new double[] {-wc, -ws};
		double[] right = {-ax[1], ax[0]};
		double[] neg = {-right[0], -right[1]};
		this.mode = mode;
		this.h0 = switch (mode) {
			case 1 -> ax;
			case 2 -> right;
			case 3 -> neg;
			default -> new double[] {-ax[0], -ax[1]};
		};
		this.hf = mode == 0 || mode >= 4 ? right : h0;
		this.c = new double[] {point[0] - h0[0] * MS_EM_X, point[2] - h0[1] * MS_EM_X};
		this.s1 = new double[] {c[0] + hf[0] * XP, c[1] + hf[1] * XP};
		double r = reach;
		this.ps = new double[] {point[0] + ax[0] * r, point[2] + ax[1] * r};
		this.c0 = new double[] {ps[0] - (ps[0] - s1[0]) * BETA, ps[1] - (ps[1] - s1[1]) * BETA};
		this.seed = RustMath.u32(shaderSeed);
		int s = this.seed;
		double sg1 = mh(7, s, 1) < 0.5 ? 1.0 : -1.0, sg2 = mh(7, s, 2) < 0.5 ? 1.0 : -1.0, sg3 = mh(7, s, 3) < 0.5 ? 1.0 : -1.0;
		this.side = mode == 1 ? new double[] {right[0] * sg1, right[1] * sg1} : new double[] {-hf[0], -hf[1]};
		double far = -hf[1] * ax[0] + hf[0] * ax[1];
		this.roll = Math.abs(far) > 0.3 ? Math.copySign(1.0, far) : sg2;
		this.mz = sg3;
		this.y0 = point[1] + MS_H;
		this.by = by;
		this.rest = line(pose(REST));
		float t = FALL1 - 1.0f;
		int k = 0;
		while (t < REST && k < SINK_N) {
			sink[k] = line(pose(Math.min(t, REST)));
			t += 0.05f;
			k++;
		}
	}

	private static double[] line(Pose p) {
		return new double[] {p.s[1] - p.a[1] * XP, p.a[1]};
	}

	double[] heading(float t) {
		if (mode == 0 || mode >= 4) {
			return rot2(h0, -0.5 * Math.PI * smooth(TURN0, TURN1, t));
		}
		return h0;
	}

	/**
	 * The ship at `t` (from when it has stopped): hanging there, rocked by the hits, falling stern first and drifting
	 * downrange, ploughing on along the ground as its bow slams down, and at rest.
	 */
	Pose pose(float t) {
		double[] h = heading(t);
		double sx = c[0] + h[0] * XP, sz = c[1] + h[1] * XP;
		double y = y0;
		double th = 0.0, ph = 0.0;
		if (t > ROCK) {
			double r = (double) (t - ROCK);
			ph = 0.07 * StrictMath.exp(-r * 1.1) * StrictMath.sin(r * 4.5);
			th = 0.025 * StrictMath.exp(-r * 1.3) * StrictMath.sin(r * 5.2);
		}
		double yc = by + 6.0;
		double yr = by - EMBED;
		if (t >= FALL0 && t < FALL1) {
			double r = (double) (t - FALL0);
			double u = (double) ((t - FALL0) / (FALL1 - FALL0));
			double k = StrictMath.pow(u, 1.25);
			sx = s1[0] + (c0[0] - s1[0]) * k;
			sz = s1[1] + (c0[1] - s1[1]) * k;
			y = y0 - (y0 - yc) * drop(r)[0];
			double[] pr = lurch(r);
			th = THC * pr[0];
			ph += PHC * pr[1] * roll;
		} else if (t >= FALL1) {
			double tau = Math.min((double) ((t - FALL1) / SLIDE), 1.0);
			double e = 1.0 - (1.0 - tau) * (1.0 - tau);
			double sig = Math.max(0.0, Math.min(1.0, (double) ((t - FALL1 - SLIDE) / SETTLE)));
			double om = 1.0 - sig;
			double f = 1.0 - om * om * om;
			double ys = by - SINK0;
			sx = c0[0] + (ps[0] - c0[0]) * e;
			sz = c0[1] + (ps[1] - c0[1]) * e;
			y = yc + (ys - yc) * e + (yr - ys) * f;
			double b0 = (double) (t - FALL1);
			double tp = Math.min(b0 / BOW, 1.0);
			th = THS + (THC - THS) * (1.0 - tp * tp) + (THR - THS) * f;
			ph += (PHR + (PHC - PHR) * (1.0 - tp) * (1.0 - tp)) * roll;
			double bs = b0 - BOW;
			if (bs > 0.0) {
				th += 0.03 * StrictMath.exp(-bs * 2.8) * StrictMath.sin(bs * 7.5);
				ph += 0.02 * StrictMath.exp(-bs * 3.0) * StrictMath.sin(bs * 8.0) * roll;
			}
			y += 1.5 * StrictMath.exp(-b0 * 1.8) * StrictMath.sin(b0 * 29.0);
			th += 0.004 * StrictMath.exp(-b0 * 1.8) * StrictMath.sin(b0 * 23.0);
			double b = (double) (t - FALL1 - SLIDE);
			if (b > 0.0) {
				th += 0.012 * StrictMath.exp(-b * 2.5) * StrictMath.sin(b * 7.0);
			}
		}
		double[] a3 = {h[0], 0.0, h[1]}, s3 = {-h[1], 0.0, h[0]};
		double ct = StrictMath.cos(th), st = StrictMath.sin(th), cp = StrictMath.cos(ph), sp = StrictMath.sin(ph);
		double[] a = {a3[0] * ct, st, a3[2] * ct};
		double[] u1 = {-a3[0] * st, ct, -a3[2] * st};
		double[] u = new double[3], d = new double[3];
		for (int k = 0; k < 3; k++) {
			u[k] = u1[k] * cp + s3[k] * sp;
			d[k] = s3[k] * cp - u1[k] * sp;
		}
		return new Pose(new double[] {sx, y, sz}, a, u, d);
	}

	/** How fast its pivot is moving at `t` (falling): its spin left out. */
	double[] vel(float t) {
		if (!(t >= FALL0 && t < FALL1)) {
			return new double[3];
		}
		double tf = (double) (FALL1 - FALL0);
		double u = Math.max((double) ((t - FALL0) / (FALL1 - FALL0)), 1e-6);
		double k = 1.25 * StrictMath.pow(u, 0.25) / tf;
		return new double[] {(c0[0] - s1[0]) * k, -(y0 - by - 6.0) * drop((double) (t - FALL0))[1], (c0[1] - s1[1]) * k};
	}

	/**
	 * Piece `i` it sheds: where it comes away (its belly, a side, or the roof's edge, more of them towards the stern where
	 * it was hit), its speed, when, what it is (0 a plate, 1 a girder, 2 a chunk, 3 a burning fragment) and how big.
	 */
	Shed shed(int i) {
		int s = seed, k = i;
		float te = SHED_T0 + SHED_DT * (float) (i / SHED_PER);
		double x = -560.0 + 1120.0 * StrictMath.pow(mh(k, s, 41), 1.7);
		double hw = DfUtil.halfW(x);
		double side = mh(k, s, 43) < 0.5 ? -1.0 : 1.0;
		double[] l, n;
		if (mh(k, s, 42) < 0.5) {
			l = new double[] {x, 0.0, (mh(k, s, 43) - 0.5) * 2.0 * (hw - 10.0)};
			n = new double[] {0.0, -1.0, 0.0};
		} else if (mh(k, s, 42) < 0.8) {
			l = new double[] {x, 20.0 + 120.0 * mh(k, s, 44), side * (hw - 1.0)};
			n = new double[] {0.0, 0.0, side};
		} else {
			l = new double[] {x, 150.0, side * (hw - 5.0)};
			n = new double[] {0.0, 0.6, side * 0.8};
		}
		Pose p = pose(te);
		double[] nw = new double[3];
		for (int c = 0; c < 3; c++) {
			nw[c] = p.a[c] * n[0] + p.u[c] * n[1] + p.d[c] * n[2];
		}
		double[] vh = vel(te);
		double kick = 6.0 + 14.0 * mh(k, s, 45);
		double[] v = {vh[0] + nw[0] * kick, vh[1] + nw[1] * kick + 4.0 * mh(k, s, 44), vh[2] + nw[2] * kick};
		return new Shed(p.world(l[0], l[1], l[2]), v, te, Math.min((int) (mh(k, s, 46) * 4.0), 3), 0.6 + mh(k, s, 47));
	}

	/** Where a shed piece comes down on the ground (the target's level), when, and whether it is big enough to leave a crater. */
	record ShedLand(double x, double z, float t, boolean big) {}

	ShedLand shedLand(int i) {
		Shed sh = shed(i);
		double[] p = sh.p(), v = sh.v();
		double tau = (v[1] + Math.sqrt(v[1] * v[1] + 2.0 * G * Math.max(p[1] - by, 0.0))) / G;
		return new ShedLand(p[0] + v[0] * tau, p[2] + v[2] * tau, sh.te() + (float) tau, sh.cls() == 2 || (sh.cls() == 0 && sh.size() > 1.1));
	}

	/** The meteor: where it comes down on the roof, where it breaks up, and the way it is going. */
	double[][] meteor() {
		double a = side[0] - ax[0] * 0.2, b = side[1] - ax[1] * 0.2;
		double l = Math.sqrt(a * a + b * b);
		double[] v = {a / l * StrictMath.cos(ELEV), -StrictMath.sin(ELEV), b / l * StrictMath.cos(ELEV)};
		double[] aim = pose(TURN1).world(-380.0, 150.0, 0.0);
		double[] from = new double[3];
		for (int k = 0; k < 3; k++) {
			from[k] = aim[k] - v[k] * LS;
		}
		return new double[][] {aim, from, v};
	}

	/** Where piece `j` of it strikes the hull, and when. */
	record Hit(double[] p, float t) {}

	Hit hit(int j) {
		double[] h = HITS[j];
		double[] pt = pose(TURN1).world(h[0], h[1], h[2] * mz);
		double[] b = meteor()[1];
		double dx = pt[0] - b[0], dy = pt[1] - b[1], dz = pt[2] - b[2];
		double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		return new Hit(pt, SPLIT + (float) (d / MV));
	}

	/** Chunk `i` blown off the edge of the roof: where it comes off, its speed, and when; null if it would be thrown back at the player. */
	Chunk chunk(int i) {
		double sd = i < CHUNKS / 2 ? 1.0 : -1.0;
		double x = -500.0 + 80.0 * (double) (i % (CHUNKS / 2));
		float tb = ROCK + 0.2f + 1.8f * (float) mh(i, seed, 31);
		Pose p = pose(tb);
		double nx = p.d[0] * sd, nz = p.d[2] * sd;
		double nl = Math.max(Math.sqrt(nx * nx + nz * nz), 1e-6);
		nx /= nl;
		nz /= nl;
		if (nx * ax[0] + nz * ax[1] < -0.25) {
			return null;
		}
		double vh = 22.0 + 14.0 * mh(i, seed, 32);
		double vy = 8.0 + 10.0 * mh(i, seed, 33);
		return new Chunk(p.world(x, 150.0, sd * (DfUtil.halfW(x) - 2.0)), new double[] {nx * vh, vy, nz * vh}, tb);
	}

	/** Where a chunk comes down on the ground (the target's level), and when: {x, z, t}, or null. */
	record ChunkLand(double x, double z, float t) {}

	ChunkLand chunkLand(int i) {
		Chunk ch = chunk(i);
		if (ch == null) {
			return null;
		}
		double[] p = ch.p(), v = ch.v();
		double tau = (v[1] + Math.sqrt(v[1] * v[1] + 2.0 * G * (p[1] - by))) / G;
		return new ChunkLand(p[0] + v[0] * tau, p[2] + v[2] * tau, ch.tb() + (float) tau);
	}

	/** How far the belly at `x` along the hull has sunk into the ground at `t`, and how far it will have once it is at rest. */
	double[] sunk(double x, float t) {
		double now = pose(Math.min(t, REST)).world(x, 0.0, 0.0)[1];
		double rest = pose(REST).world(x, 0.0, 0.0)[1];
		return new double[] {by - now, by - rest};
	}

	/**
	 * When the belly at `x` along the hull has gone `share` of the way down to where it comes to rest, into the ground: the
	 * ground it shoves aside heaps up beside it as it does, and nothing of that shows before the hull is there.
	 */
	float sunkBy(double x, double share) {
		double rst = by - (rest[0] + rest[1] * x);
		float t = FALL1 - 1.0f;
		int k = 0;
		while (t < REST) {
			double now = k < SINK_N ? by - (sink[k][0] + sink[k][1] * x) : sunk(x, t)[0];
			if (now >= 0.0 && now >= share * rst) {
				return t;
			}
			t += 0.05f;
			k++;
		}
		return REST;
	}

	/** Block `i` the black hole tears up: where (x, z), when (after OPEN), whether it is a piece of the wreck lying there, and whether it is a big one. */
	Torn torn(int i) {
		int s = seed, k = i;
		double a = mh(k, s, 21) * 2.0 * Math.PI;
		double r = 46.0 + 36.0 * mh(k, s, 22);
		float t = 0.5f + 7.0f * (float) i / (float) DFD_N + 0.3f * (float) mh(k, s, 23);
		return new Torn((int) Math.floor(ps[0] + StrictMath.cos(a) * r), (int) Math.floor(ps[1] + StrictMath.sin(a) * r), t,
				mh(k, s, 24) < 0.4, mh(k, s, 25) > 0.7);
	}

	/** The top block of the ground at column (x, z) near where the stern rests, once it has been levelled and the gouges cut. */
	int ground(int x, int z) {
		double px = (double) x + 0.5, pz = (double) z + 0.5;
		int by = (int) this.by;
		int top = by;
		double a = (px - ps[0]) * hf[0] + (pz - ps[1]) * hf[1], b = (pz - ps[1]) * hf[0] - (px - ps[0]) * hf[1];
		if (a >= -80.0 && a < REAL_A) {
			double[] sl = slot(a);
			int j = stepDepth(sl[0], (int) sl[1], b);
			if (j >= 0) {
				top = Math.min(top, by - j - 1);
			}
		}
		double skid = Math.hypot(ps[0] - c0[0], ps[1] - c0[1]);
		if (skid > 2.0) {
			double dx = (ps[0] - c0[0]) / skid, dz = (ps[1] - c0[1]) / skid;
			double a2 = (px - c0[0]) * dx + (pz - c0[1]) * dz, b2 = (pz - c0[1]) * dx - (px - c0[0]) * dz;
			if (a2 >= 0.0 && a2 < skid) {
				int j = stepDepth(SKID_W, skidDepth(a2 / skid), b2);
				if (j >= 0) {
					top = Math.min(top, by - j - 1);
				}
			}
		}
		return top;
	}

	// ---- the gouges' shapes (strike.wgsl's df_ground) ----

	/** When the stern, ploughing along the ground, is `u` of the way from where it struck to where it rests. */
	static float skidT(double u) {
		return FALL1 + SLIDE * (float) (1.0 - Math.sqrt(1.0 - Math.max(0.0, Math.min(1.0, u))));
	}

	static int skidDepth(double u) {
		return (int) Math.floor(12.5 + 8.0 * u + 2.5 * StrictMath.sin(u * 19.0 + 1.0) + 1.5 * StrictMath.sin(u * 41.0));
	}

	static double keelHw(double a) {
		return a < 50.0 ? 170.0 : KEEL_W;
	}

	/** The displaced ground heaped up beside the hull: its height `e` blocks out from the hull's edge, `x` along it from its middle. */
	static double bermH(double x, double e) {
		if (e < 0.0) {
			return 0.0;
		}
		double a = (e - 14.0) / 13.0, b = (e - 52.0) / 6.0;
		return (14.0 * StrictMath.exp(-(a * a)) + 5.0 * StrictMath.exp(-(b * b))) * (1.0 - 0.35 * (x + 560.0) / 1120.0);
	}

	/** The deepest layer a gouge `hw` wide and `depth` deep has dug `b` across from its middle, its walls sloping in: -1 for none. */
	static int stepDepth(double hw, int depth, double b) {
		double m = (hw - Math.abs(b)) / SLOPE;
		if ((double) depth <= m) {
			return depth;
		}
		if (m < 2.0) {
			return -1;
		}
		return 3 * (int) Math.floor((m - 2.0) / 3.0) + 2;
	}

	/** The slot the buried keel lies in, `a` along from the stern's pivot: {its half-width at the top, its depth}. */
	static double[] slot(double a) {
		double wide = sm((62.0 - a) / 32.0);
		double wander = 0.94 + 0.04 * StrictMath.sin(a * 0.11 + 1.3) + 0.02 * StrictMath.sin(a * 0.29);
		double end = StrictMath.pow(Math.max(0.0, Math.min(1.0, (REAL_A - a) / 55.0)), 0.8) * sm((a + 80.0) / 55.0);
		double hw = Math.min((70.0 + 60.0 * wide) * wander * (0.5 + 0.5 * end), keelHw(a));
		return new double[] {hw, Math.floor((double) SLOT * end + 0.5)};
	}
}
