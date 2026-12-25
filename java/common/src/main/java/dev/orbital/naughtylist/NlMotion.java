package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How the sleigh and its team move: played out once, as forces, {@link #RATE} steps a second, and kept. Every body is pulled along the way
 * by a spring of its own and turned by another, so a turn runs down the team, everything leans, overshoots and settles, and nothing starts
 * or stops at once. The last present hangs on chains under the sleigh and weighs on all of it: they climb slow and low with it, and as it
 * is let go (NlClock.DROP) the sleigh is thrown up, the traces go slack, the team leaps off one pair after another.
 *
 * <p>Places are from the target's middle at its ground, world axes; a body's own axes are x to its LEFT, y up, z ahead.
 */
public final class NlMotion {
	public static final int RATE = 120, DEER = NlBeams.DEER;
	private static final int SUB = 2, N = (int) ((NlClock.LEN + NlClock.LEAD) * RATE) + 2;
	/** Played out from the clock's start: nothing is still settling once they are seen. */
	private static final double T0 = -NlClock.LEAD;
	/** Floats a deer keeps a step: place 3, turn 4, gait phase, effort, head lag 2, ear and tail lag 2, leap, glide. */
	private static final int DW = 15;
	/** The sleigh's: place 3, turn 4, the slung present's swing 2, velocity 3. */
	private static final int SW = 12;
	/** Santa's joints, in degrees (J_*). */
	public static final int J_LIFT = 0, J_TWIST = 1, J_BEND = 2, J_SIDE = 3, J_HEAD_YAW = 4, J_HEAD_PITCH = 5, J_R_SWING = 6, J_R_OUT = 7, J_R_ELBOW = 8,
			J_L_SWING = 9, J_L_OUT = 10, J_L_ELBOW = 11, J_HAT_FORE = 12, J_HAT_SIDE = 13, J_TIP_FORE = 14, J_TIP_SIDE = 15, J_BEARD = 16, J_TAILS = 17, J_JAW = 18,
			J_SHIFT = 19, J_COUNT = 20;

	/** How far ahead of the sleigh each deer runs, and how far to its left (0 the red-nosed lead, in front in the middle; then the pairs, front first). */
	public static final double[] AHEAD = {107, 88, 88, 69, 69, 50, 50, 31, 31}, ASIDE = {0, -4.7, 4.7, -4.9, 4.9, -5.1, 5.1, -5.3, 5.3};

	public final NlGeo geo;
	private final float[] deer = new float[N * DEER * DW], sleigh = new float[N * SW], santa = new float[N * J_COUNT];

	/** A value on a damped spring towards a mark, which may be moved at any time. */
	private static final class Spring {
		double x, v;
		final double w, z;

		Spring(double w, double z, double x) {
			this.w = w;
			this.z = z;
			this.x = x;
		}

		double to(double mark, double dt) {
			v += (w * w * (mark - x) - 2 * z * w * v) * dt;
			x += v * dt;
			return x;
		}
	}

	private static final class Body {
		final double[] p = new double[3], v = new double[3];
		final Quaternionf q = new Quaternionf();
		final Vector3f spin = new Vector3f();
		double[] last;

		/** Drawn to a mark moving at `mv`: it leads itself by the mark's speed, so only a change of speed or way shows as lag. */
		void pull(double[] mark, double[] mv, double w, double z, double dt) {
			for (int k = 0; k < 3; k++) {
				v[k] += (w * w * (mark[k] - p[k]) + 2 * z * w * (mv[k] - v[k])) * dt;
				p[k] += v[k] * dt;
			}
		}

		/** Turned to an attitude by a spring. */
		void turn(Quaternionf to, double w, double z, double dt) {
			Quaternionf d = new Quaternionf(to).mul(new Quaternionf(q).conjugate());
			if (d.w < 0) {
				d.set(-d.x, -d.y, -d.z, -d.w);
			}
			double s = Math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z), a = 2 * Math.atan2(s, d.w), f = s < 1e-7 ? 2 : a / s;
			spin.x += (float) ((w * w * d.x * f - 2 * z * w * spin.x) * dt);
			spin.y += (float) ((w * w * d.y * f - 2 * z * w * spin.y) * dt);
			spin.z += (float) ((w * w * d.z * f - 2 * z * w * spin.z) * dt);
			double l = spin.length();
			if (l > 1e-7) {
				q.premul(new Quaternionf().rotationAxis((float) (l * dt), (float) (spin.x / l), (float) (spin.y / l), (float) (spin.z / l))).normalize();
			}
		}
	}

	public static double step(double a, double b, double x) {
		double u = Math.max(0, Math.min(1, (x - a) / (b - a))); // (b under a: it falls)
		return u * u * u * (u * (u * 6 - 15) + 10);
	}

	/** A push over `d` seconds from 0, all of it adding up to 1. */
	static double shove(double u, double d) {
		return u <= 0 || u >= d ? 0 : (1 - Math.cos(2 * Math.PI * u / d)) / d;
	}

	/** A slow wander, about -1 to 1, smooth. */
	static double wander(double t, int seed, int k) {
		double s = 0, a = 0.6, f = 1;
		for (int o = 0; o < 3; o++) {
			double x = t * f + 37.0 * k + 11 * o;
			int i = (int) Math.floor(x);
			double u = x - i;
			u = u * u * u * (u * (u * 6 - 15) + 10);
			s += a * (2 * (mh(i, seed, 0x91 + k * 7 + o) * (1 - u) + mh(i + 1, seed, 0x91 + k * 7 + o) * u) - 1);
			a *= 0.5;
			f *= 2.13;
		}
		return s;
	}

	/** An attitude running `way`, leant into the turn the acceleration `a` makes. */
	static Quaternionf attitude(double[] way, double[] a, double lean) {
		double ux = a[0] * lean, uy = 60 + Math.max(-20, Math.min(40, a[1] * lean)), uz = a[2] * lean;
		double along = ux * way[0] + uy * way[1] + uz * way[2];
		Vector3f z = new Vector3f((float) way[0], (float) way[1], (float) way[2]);
		Vector3f y = new Vector3f((float) (ux - along * way[0]), (float) (uy - along * way[1]), (float) (uz - along * way[2])).normalize();
		Vector3f x = new Vector3f(y).cross(z).normalize();
		y.set(z).cross(x);
		return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z));
	}

	/** How much of the last present's weight is on them, and how hard they pull at it. */
	static double load(double t) {
		return t < NlClock.DROP ? 1 : 0;
	}

	public static double effort(double t) {
		if (t >= NlClock.DROP) {
			return 0;
		}
		return 0.34 + 0.66 * step(21.6, NlClock.STRAIN + 0.6, t);
	}

	public NlMotion(NlGeo g) {
		geo = g;
		int seed = g.seed;
		double dt = 1.0 / (RATE * SUB);
		Body sl = new Body();
		Body[] ds = new Body[DEER];
		double[] phase = new double[DEER];
		Spring[] eff = new Spring[DEER], neckP = new Spring[DEER], neckY = new Spring[DEER], ear = new Spring[DEER], tail = new Spring[DEER], leap = new Spring[DEER], glide = new Spring[DEER];
		for (int i = 0; i < DEER; i++) {
			ds[i] = new Body();
			phase[i] = mh(i, seed, 0xa1) * 0.22 + (i == 0 ? 0 : (i + 1) / 2 * 0.13);
			eff[i] = new Spring(5, 0.8, effort(0));
			neckP[i] = new Spring(9, 0.45, 0);
			neckY[i] = new Spring(8, 0.5, 0);
			ear[i] = new Spring(17, 0.25, 0);
			tail[i] = new Spring(10, 0.22, 0);
			leap[i] = new Spring(4.6 + 0.8 * mh(i, seed, 0xa2), 0.34, 0);
			glide[i] = new Spring(4.2, 0.75, 0);
		}
		// the load on the sleigh: how low it hangs, how far back it drags, its nose; and what rocks it
		Spring sag = new Spring(4.0, 0.24, -3.6), drag = new Spring(3.6, 0.36, -2.8), nose = new Spring(4.4, 0.24, 8), roll = new Spring(5.2, 0.2, 0), slip = new Spring(3.1, 0.34, 0);
		double[] swing = new double[2], swingV = new double[2];
		Spring[] js = new Spring[J_COUNT];
		Spring[] lead = new Spring[js.length];
		double[] jw = {7, 8.5, 8, 7.5, 9.5, 9.5, 12, 11, 13, 11, 10, 12, 8, 8, 6, 6, 8, 6.5, 22, 7}, jz = {.3, .6, .55, .6, .7, .7, .62, .6, .55, .7, .7, .65, .28, .28, .2, .2, .3, .25, .5, .7};
		Throwing arm = new Throwing(seed);
		double[] now = new double[J_COUNT], vel = new double[J_COUNT];
		for (int j = 0; j < J_COUNT; j++) {
			js[j] = new Spring(jw[j], jz[j], 0);
			// (what each joint is asked for comes on over a twentieth of a second: a muscle's pull, never a jerk)
			lead[j] = new Spring(34, 1, 0);
		}
		double[] mark = new double[J_COUNT];
		boolean dropped;
		int total = N * SUB;
		double[] lastV = null;
		double[] sa = new double[3];
		double h = 1.0 / 60;
		for (int n = 0; n < total; n++) {
			double t = T0 + n * dt, s = g.lenAt(t), speed = (g.lenAt(t + h) - g.lenAt(t - h)) / (2 * h);
			dropped = t >= NlClock.DROP;
			// (let go: thrown up off the load, tail first, over the tenth of a second the chains and runners take to spring back)
			double free = shove(t - NlClock.DROP, 0.13) * dt;
			sag.v += 21 * free;
			nose.v -= 86 * free;
			roll.v += 52 * free * (mh(1, seed, 0xa7) < 0.5 ? -1 : 1);
			drag.v += 8 * free;
			double load = load(t), pull = effort(t);
			// ---- the sleigh
			double[] at = g.atLen(s), way = g.way(s), ac = accel(g, t);
			sag.to(-3.6 * load * (0.72 + 0.28 * pull) + 0.55 * wander(t * 0.7, seed, 1), dt);
			drag.to(-2.8 * load * (0.6 + 0.4 * pull), dt);
			nose.to(8 * load * (0.55 + 0.55 * pull) + 1.6 * wander(t * 0.8, seed, 2), dt);
			roll.to(2.4 * wander(t * 0.55, seed, 3), dt);
			// (it leans less while it comes down out of the sky at several times its own speed, or the bank would swing right over)
			double lean = 0.4 + 0.6 * step(0.8, 3.4, t);
			Quaternionf aim = attitude(way, ac, 0.30 * lean);
			// (and its runners never bite: in a turn the tail swings out wide, and comes back past straight)
			Vector3f across = new Quaternionf(aim).conjugate().transform(new Vector3f((float) ac[0], (float) ac[1], (float) ac[2]));
			slip.to(Math.max(-17, Math.min(17, 0.07 * lean * across.x)) + 2.2 * wander(t * 0.5, seed, 4), dt);
			double[] mv = {way[0] * speed, way[1] * speed, way[2] * speed};
			if (n == 0) {
				System.arraycopy(at, 0, sl.p, 0, 3);
				System.arraycopy(mv, 0, sl.v, 0, 3);
				sl.q.set(aim);
			}
			sl.pull(at, mv, 7.5, 0.62, dt);
			sl.turn(aim, 6.0, 0.6, dt);
			// ---- the slung present: swung by what the sleigh does
			Quaternionf sq = new Quaternionf(sl.q).rotateY((float) Math.toRadians(slip.x)).rotateX((float) Math.toRadians(-nose.x)).rotateZ((float) Math.toRadians(roll.x));
			if (lastV != null) {
				for (int k = 0; k < 3; k++) {
					sa[k] += ((sl.v[k] - lastV[k]) / dt - sa[k]) * Math.min(1, dt * 14);
				}
			}
			lastV = sl.v.clone();
			Vector3f pa = new Vector3f((float) sa[0], (float) sa[1] + 32, (float) sa[2]);
			new Quaternionf(sq).conjugate().transform(pa);
			for (int k = 0; k < 2; k++) {
				double side = k == 0 ? pa.x : pa.z, down = Math.max(14, pa.y);
				swingV[k] += (-(0.4 * side + down * swing[k]) / 19.0 - 0.8 * swingV[k]) * dt;
				swing[k] = Math.max(-0.34, Math.min(0.34, swing[k] + swingV[k] * dt));
			}
			// ---- the team
			for (int i = 0; i < DEER; i++) {
				Body b = ds[i];
				double late = i == 0 ? 0 : (i + 1) / 2 * 0.085, own = 0.03 * mh(i, seed, 0xa3), td = t - late - own;
				double e = eff[i].to(effort(td), dt);
				double kick = td > NlClock.DROP ? Math.exp(-(td - NlClock.DROP) * 1.1) : 0;
				double[] lw = g.way(s + AHEAD[i]);
				// (the pull in the traces: at full strain they close up on the sleigh; let go, they run out ahead of it)
				double sa2 = s + AHEAD[i] + 1.2 * wander(t * 0.45, seed, 10 + i) - 1.6 * e + 4.6 * kick * step(NlClock.DROP, NlClock.DROP + 0.5, td) * (0.5 + AHEAD[i] / 120);
				double[] m = g.atLen(sa2), da = accelAhead(g, t, AHEAD[i]);
				Quaternionf want = attitude(lw, da, 0.34 * lean);
				// (down a slope it stops driving and stretches out into a glide, one after another; as the way levels it gathers and digs in again)
				double gl = glide[i].to(step(0.10, 0.42, -lw[1] + 0.05 * wander(t * 0.4, seed, 110 + i)) * (1 - 0.5 * e), dt);
				// (each its own line: it never holds dead straight, and noses up and over as it runs)
				double loose = 1 - 0.5 * e;
				want.rotateY((float) Math.toRadians(6.5 * loose * wander(t * 0.55, seed, 80 + i)))
						.rotateX((float) Math.toRadians(5 * loose * wander(t * 0.7, seed, 90 + i) + 3 * gl)).rotateZ((float) Math.toRadians(8 * loose * wander(t * 0.48, seed, 100 + i)));
				double side = ASIDE[i] * (1 + 0.05 * wander(t * 0.6, seed, 20 + i)) + (i == 0 ? 0.9 : 0.4) * wander(t * 0.8, seed, 30 + i);
				double up = -1.9 * e + 0.9 * wander(t * 0.62, seed, 40 + i);
				leap[i].v += (16 + 7 * mh(i, seed, 0xa4)) * shove(td - NlClock.DROP, 0.16) * dt;
				up += leap[i].to(0, dt);
				Vector3f o = want.transform(new Vector3f((float) side, (float) up, 0));
				double[] tm = {m[0] + o.x, m[1] + o.y, m[2] + o.z}, tv = {lw[0] * speed, lw[1] * speed, lw[2] * speed};
				if (n == 0) {
					System.arraycopy(tm, 0, b.p, 0, 3);
					System.arraycopy(tv, 0, b.v, 0, 3);
					b.q.set(want);
				}
				double own2 = 0.88 + 0.24 * mh(i, seed, 0xa5);
				b.pull(tm, tv, 9.5 * own2, 0.55, dt);
				b.turn(want, 7.5 * own2, 0.55, dt);
				// (the gait: slow and deep under the load, quick when it is gone, and never two alike)
				double hz = 1.62 - 0.22 * e + 0.62 * kick + (dropped ? 0.22 : 0) + 0.07 * wander(t * 0.5, seed, 50 + i) + 0.0012 * (speed - 110);
				hz += 0.16 * Math.max(0, lw[1]);
				phase[i] += Math.max(1.1, Math.min(2.7, hz)) * (1 - 0.62 * gl) * dt;
				Vector3f la = new Quaternionf(b.q).conjugate().transform(new Vector3f((float) da[0], (float) da[1], (float) da[2]));
				double beat = Math.sin(2 * Math.PI * phase[i] - 0.9);
				neckP[i].to(-0.05 * la.y + 9 * beat * (0.7 + 0.5 * e) * (1 - 0.7 * gl) + 7 * gl - 0.35 * leap[i].v, dt);
				neckY[i].to(Math.max(-26, Math.min(26, 0.075 * la.x)) + 4 * wander(t * 0.7, seed, 60 + i), dt);
				ear[i].to(11 * Math.sin(2 * Math.PI * phase[i] + 0.7) - 0.8 * leap[i].v + 10 * Math.max(0, wander(t * 1.6, seed, 70 + i)), dt);
				tail[i].to(17 * Math.sin(2 * Math.PI * phase[i] + 2.2) + 0.05 * la.x, dt);
			}
			// ---- Santa
			marks(g, sl, t, mark, seed);
			double up2 = (sag.v * 0.9) + 0;
			mark[J_LIFT] += dropped ? Math.max(0, 0.22 * up2) * Math.exp(-(t - NlClock.DROP) * 1.2) : 0;
			Vector3f ga = new Quaternionf(sq).conjugate().transform(new Vector3f((float) sa[0], (float) sa[1], (float) sa[2]));
			mark[J_SIDE] += Math.max(-16, Math.min(16, -0.06 * ga.x));
			// (he stands to the ground's upright, most of the way, whatever the sleigh under him does)
			double pitch = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, sq.transform(new Vector3f(0, 0, 1)).y))));
			mark[J_BEND] += Math.max(-10, Math.min(14, -0.04 * ga.z)) + Math.max(-30, Math.min(30, 0.62 * pitch));
			double gust = 9 * wander(t * 2.1, seed, 80), wind = Math.min(1.2, speed / 150);
			mark[J_HAT_FORE] = -36 * wind + 0.12 * ga.y + gust - 0.1 * vel[J_BEND];
			mark[J_HAT_SIDE] = -0.12 * ga.x + 7 * wander(t * 1.7, seed, 81) - 0.05 * vel[J_TWIST];
			mark[J_TIP_FORE] = -44 * wind + 0.2 * ga.y + 1.4 * gust - 0.1 * js[J_HAT_FORE].v;
			mark[J_TIP_SIDE] = -0.2 * ga.x + 13 * wander(t * 1.9, seed, 82) - 0.1 * js[J_HAT_SIDE].v;
			mark[J_BEARD] = 10 * wind + 0.6 * gust - 0.12 * vel[J_HEAD_PITCH];
			mark[J_TAILS] = 24 * wind + gust - 0.12 * ga.y;
			for (int j = 0; j < J_COUNT; j++) {
				js[j].to(lead[j].to(mark[j], dt), dt);
			}
			// (while he throws his body is the throw's own; the rest of him, hat to coat tails, still hangs off what it does)
			double on = arm.on(t);
			for (int j = 0; j < J_COUNT; j++) {
				double x = js[j].x;
				if (on > 0 && arm.has(j)) {
					double[] a = {arm.at(j, t)};
					if (j == J_HEAD_YAW) {
						a[0] += arm.looks(t) * Math.max(-60, Math.min(60, side(sl, g.lands(arm.which(t))[0], 0, g.lands(arm.which(t))[1])[0]));
					}
					x += (a[0] - x) * on;
				}
				vel[j] = n == 0 ? 0 : (x - now[j]) / dt;
				now[j] = x;
			}
			// ---- kept
			if (n % SUB == 0) {
				int o = n / SUB * SW;
				Vector3f off = sq.transform(new Vector3f(0, (float) sag.x, (float) drag.x));
				put(sleigh, o, sl.p[0] + off.x, sl.p[1] + off.y, sl.p[2] + off.z, sq.x, sq.y, sq.z, sq.w, swing[0], swing[1], sl.v[0], sl.v[1] + sag.v, sl.v[2]);
				for (int i = 0; i < DEER; i++) {
					Body b = ds[i];
					put(deer, (n / SUB * DEER + i) * DW, b.p[0], b.p[1], b.p[2], b.q.x, b.q.y, b.q.z, b.q.w, phase[i], eff[i].x, neckP[i].x, neckY[i].x, ear[i].x, tail[i].x,
							leap[i].x, glide[i].x);
				}
				for (int j = 0; j < J_COUNT; j++) {
					santa[n / SUB * J_COUNT + j] = (float) now[j];
				}
			}
		}
	}

	/** How each present is thrown: 0 over his head, 1 slung round from the side, 2 heaved up from under; and how far round to his right it goes (degrees). */
	private static final int[] STYLE = {0, 1, 2, 0, 1, 2, 0, 1, 0, 1};
	private static final double[] CRACKS = {4.95, 18.65};
	private static final double[] ROUND = {24, 10, 30, 14, 22, 6, 26, 8, 50, -62};

	/**
	 * Santa's throws, as whole moves: every joint runs one smooth curve (a natural cubic) through the poses of each throw, from the sack
	 * to the follow-through and into the next, the hips ahead of the chest, the chest ahead of the shoulder, then the elbow and the wrist. His hand's speed
	 * as it opens is the present's (NlCast.gift).
	 */
	private static final class Throwing {
		private static final int[] J = {J_TWIST, J_BEND, J_SIDE, J_HEAD_YAW, J_HEAD_PITCH, J_R_SWING, J_R_OUT, J_R_ELBOW, J_L_SWING, J_L_OUT, J_L_ELBOW, J_LIFT, J_SHIFT};
		/** How much sooner (-) or later than the hand each joint gets there. */
		private static final double[] LATE = {-0.045, -0.03, -0.04, -0.10, -0.09, -0.012, -0.01, 0.0, -0.05, -0.04, -0.04, -0.07, -0.07};
		private static final double[] AT = {-0.78, -0.60, -0.38, 0, 0.24};
		/** A throw's poses, the joints as in J: in the sack; coming up with it; wound up; letting go; carried through. */
		private static final double[][][] POSE = {
				{{58, 0, 12, -50, 26, -50, 26, 12, 58, 10, 34, -0.9, -0.5}, {54, -7, 9, -14, 12, 34, 76, 62, 72, 12, 22, -0.4, -0.7},
						{42, -15, 6, 0, 10, 158, 40, 96, 88, 14, 12, 0.25, -1.0}, {0, 6, -5, 0, 16, 158, 14, 44, 46, 10, 52, 0.1, 0.3}, {-26, 27, -10, 0, 24, 84, 4, 14, 24, 8, 68, -0.7, 0.9}},
				{{58, 0, 12, -50, 26, -50, 26, 12, 58, 10, 34, -0.9, -0.5}, {58, 2, 12, -14, 14, -26, 58, 30, 64, 12, 30, -0.8, -0.7},
						{56, 5, 12, 0, 12, -14, 80, 32, 60, 14, 34, -0.9, -0.8}, {4, 7, -3, 0, 14, 16, 92, 12, 34, 10, 62, -0.1, 0.4}, {-30, 12, -13, 0, 18, 40, 68, 34, 18, 8, 74, -0.2, 0.7}},
				{{58, 0, 12, -50, 26, -50, 26, 12, 58, 10, 34, -0.9, -0.5}, {42, 14, 10, -14, 14, -40, 22, 10, 74, 10, 24, -1.1, -0.6},
						{20, 18, 7, 0, 6, -38, 14, 7, 86, 12, 16, -1.4, -0.7}, {-4, 8, -3, 0, 8, 10, 9, 9, 40, 10, 50, -0.3, 0.3}, {-10, -2, -5, 0, 4, 58, 12, 22, 20, 8, 60, 0.4, 0.5}}};
		private final double[] t;
		private final double[][] v = new double[J.length][], m = new double[J.length][];
		private final int[] of = new int[J_COUNT];

		Throwing(int seed) {
			int n = NlClock.THROWS.length, k = AT.length;
			t = new double[n * k];
			for (int i = 0; i < n; i++) {
				for (int e = 0; e < k; e++) {
					t[i * k + e] = NlClock.THROWS[i][0] + AT[e];
				}
			}
			java.util.Arrays.fill(of, -1);
			for (int j = 0; j < J.length; j++) {
				of[J[j]] = j;
				v[j] = new double[t.length];
				for (int i = 0; i < n; i++) {
					for (int e = 0; e < k; e++) {
						double x = POSE[STYLE[i]][e][j];
						if (j == 0) {
							x += ROUND[i] * (e == 2 ? 0.6 : e == 3 ? 1 : e == 4 ? 0.8 : 0);
						}
						v[j][i * k + e] = x;
					}
				}
				m[j] = bends(v[j]);
			}
		}

		/** The natural cubic's second derivatives at the poses. */
		private double[] bends(double[] y) {
			int n = y.length;
			double[] o = new double[n], u = new double[n];
			for (int i = 1; i < n - 1; i++) {
				double h0 = t[i] - t[i - 1], h1 = t[i + 1] - t[i], s = h0 / (h0 + h1), p = s * o[i - 1] + 2;
				o[i] = (s - 1) / p;
				u[i] = (6 * ((y[i + 1] - y[i]) / h1 - (y[i] - y[i - 1]) / h0) / (h0 + h1) - s * u[i - 1]) / p;
			}
			o[n - 1] = 0;
			for (int i = n - 2; i >= 0; i--) {
				o[i] = o[i] * o[i + 1] + u[i];
			}
			return o;
		}

		boolean has(int j) {
			return of[j] >= 0;
		}

		/** The throw nearest to being let go. */
		int which(double at) {
			int b = 0;
			for (int i = 1; i < NlClock.THROWS.length; i++) {
				b = at > NlClock.THROWS[i - 1][0] + 0.25 ? i : b;
			}
			return b;
		}

		/** How much of him is throwing: comes on as he turns to the sack, and goes as he comes back from the last of a run. */
		double on(double at) {
			double o = 0;
			for (float[] th : NlClock.THROWS) {
				double u = at - th[0];
				o = Math.max(o, step(-1.25, -0.82, u) * step(0.85, 0.25, u));
			}
			// (between two of one run he never lets go of it)
			for (int i = 1; i < NlClock.THROWS.length; i++) {
				double a = NlClock.THROWS[i - 1][0], b = NlClock.THROWS[i][0];
				o = b - a < 1.6 && at > a && at < b ? 1 : o;
			}
			return o;
		}

		/** How far his eyes are on where it goes: off the sack as it comes up, till he turns for the next. */
		double looks(double at) {
			double u = at - NlClock.THROWS[which(at)][0];
			return step(-0.7, -0.36, u);
		}

		double at(int joint, double when) {
			int j = of[joint], i = 0;
			double x = Math.max(t[0], Math.min(t[t.length - 1], when - LATE[j]));
			while (i < t.length - 2 && t[i + 1] <= x) {
				i++;
			}
			double h = t[i + 1] - t[i], b = (x - t[i]) / h, a = 1 - b;
			return a * v[j][i] + b * v[j][i + 1] + ((a * a * a - a) * m[j][i] + (b * b * b - b) * m[j][i + 1]) * h * h / 6;
		}
	}

	/** Where Santa's joints are asked to be: what he is doing at `t`. The springs make the moves; each mark is set before the move is seen. */
	private static void marks(NlGeo g, Body sl, double t, double[] m, int seed) {
		// (driving: leant on the reins, looking on ahead, never still)
		m[J_TWIST] = 5 * wander(t * 0.5, seed, 90);
		m[J_BEND] = 7 + 4 * wander(t * 0.6, seed, 91);
		m[J_SIDE] = 4 * wander(t * 0.45, seed, 92);
		m[J_HEAD_YAW] = 14 * wander(t * 0.4, seed, 93);
		m[J_HEAD_PITCH] = 4 + 5 * wander(t * 0.5, seed, 94);
		m[J_R_SWING] = 34 + 6 * wander(t * 0.8, seed, 95);
		m[J_R_OUT] = 14;
		m[J_R_ELBOW] = 62;
		m[J_L_SWING] = 48 + 9 * wander(t * 1.1, seed, 96);
		m[J_L_OUT] = 10;
		m[J_L_ELBOW] = 44 + 9 * wander(t * 1.2, seed, 97);
		m[J_JAW] = 0;
		m[J_LIFT] = 0;
		m[J_SHIFT] = 0;
		// (into the first run and the last: he rises on the reins and cracks them down, low behind it)
		for (double crack : CRACKS) {
			double u = t - crack;
			if (u > 0 && u < 0.62) {
				double up = u < 0.36 ? 1 : 0;
				m[J_L_SWING] = up > 0 ? 128 : 34;
				m[J_L_ELBOW] = up > 0 ? 62 : 16;
				m[J_R_SWING] = up > 0 ? 122 : 34;
				m[J_R_ELBOW] = up > 0 ? 62 : 16;
				m[J_BEND] = up > 0 ? -9 : 25;
				m[J_LIFT] = up > 0 ? 0.35 : -0.9;
				m[J_HEAD_PITCH] = up > 0 ? -6 : 14;
			}
		}
		// (after the first two runs he looks back over his shoulder at what he has done, and it pleases him)
		for (int r = 0; r < 2; r++) {
			double u = t - NlClock.THROWS[r * 3 + 2][0] - 0.75;
			if (u > 0 && u < 1.3) {
				double[] a = side(sl, 0, 0, 0);
				double way = a[0] > 0 ? 1 : -1, laugh = step(0.25, 0.6, u) * step(1.35, 1.0, u) * Math.max(0, Math.sin(u * 16.5));
				m[J_TWIST] = -34 * way;
				m[J_SIDE] = -9 * way;
				m[J_BEND] = 2 - 7 * laugh;
				m[J_HEAD_YAW] = way * Math.min(82, Math.abs(a[0]));
				m[J_HEAD_PITCH] = 12 - 8 * laugh;
				m[J_JAW] = 20 * laugh;
				m[J_LIFT] = 0.35 * laugh;
				if (r == 1) {
					m[J_R_SWING] = u < 0.75 ? 164 : 120;
					m[J_R_OUT] = 22;
					m[J_R_ELBOW] = u < 0.75 ? 34 : 88;
				}
			}
		}
		// (over the player's head: he leans out and looks down at them)
		for (double o : new double[] {NlClock.OVER, NlClock.HOME}) {
			double u = t - o;
			if (u > -1.5 && u < 0.7) {
				double[] a = side(sl, g.me[0], g.me[1], g.me[2]);
				m[J_HEAD_YAW] = Math.max(-95, Math.min(95, a[0]));
				m[J_HEAD_PITCH] = Math.max(-10, Math.min(62, -a[1]));
				m[J_SIDE] = a[0] > 0 ? 17 : -17;
				m[J_BEND] = 8;
				if (o == NlClock.HOME && u > -1.1) {
					// (and a slow wave, going home)
					m[J_R_SWING] = 172;
					m[J_R_OUT] = 26 + 15 * Math.sin(u * 7.5);
					m[J_R_ELBOW] = 26 - 12 * Math.sin(u * 7.5);
				}
			}
		}
		// (the last one: hauling on the reins as they strain, then both fists up over his head, and down on the lever; he laughs as it falls)
		if (t > NlClock.THROWS[NlClock.DUD][0] + 0.3 && t < NlClock.DROP - 0.85) {
			double k = Math.sin(t * 8.2);
			m[J_BEND] = 22 + 5 * k;
			m[J_L_SWING] = 66 + 8 * k;
			m[J_L_ELBOW] = 84;
			m[J_R_SWING] = 66 - 8 * k;
			m[J_R_ELBOW] = 84;
			m[J_HEAD_PITCH] = 8;
			m[J_HEAD_YAW] = 0;
		} else if (t >= NlClock.DROP - 0.85 && t < NlClock.DROP - 0.13) {
			m[J_BEND] = -12;
			m[J_R_SWING] = m[J_L_SWING] = 188;
			m[J_R_OUT] = m[J_L_OUT] = 12;
			m[J_R_ELBOW] = m[J_L_ELBOW] = 26;
			m[J_HEAD_PITCH] = -20;
			m[J_HEAD_YAW] = 0;
		} else if (t >= NlClock.DROP - 0.13 && t < NlClock.DROP + 0.28) {
			m[J_BEND] = 44;
			m[J_R_SWING] = m[J_L_SWING] = 38;
			m[J_R_OUT] = m[J_L_OUT] = 5;
			m[J_R_ELBOW] = m[J_L_ELBOW] = 14;
			m[J_HEAD_PITCH] = 34;
		} else if (t >= NlClock.DROP + 0.28 && t < NlClock.DROP + 3.3) {
			double u = t - NlClock.DROP - 0.28, laugh = Math.max(0, Math.sin(u * 17.5)) * Math.min(1, u * 2);
			double[] a = side(sl, 0, 0, 0);
			m[J_BEND] = -13 + 9 * laugh;
			m[J_R_SWING] = 132 + 12 * laugh;
			m[J_L_SWING] = 118 - 10 * laugh;
			m[J_R_OUT] = 44;
			m[J_L_OUT] = 40;
			m[J_R_ELBOW] = m[J_L_ELBOW] = 30;
			m[J_HEAD_YAW] = Math.max(-70, Math.min(70, a[0]));
			m[J_HEAD_PITCH] = 20 - 26 * step(1.2, 2.0, u) - 7 * laugh;
			m[J_JAW] = 24 * laugh + 6;
		}
	}

	/** Which way a place is from the sleigh, in its own axes: degrees to its left, degrees up. */
	private static double[] side(Body b, double x, double y, double z) {
		Vector3f v = new Quaternionf(b.q).conjugate().transform(new Vector3f((float) (x - b.p[0]), (float) (y - b.p[1]), (float) (z - b.p[2])));
		return new double[] {Math.toDegrees(Math.atan2(v.x, v.z)), Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z)))};
	}

	/** The way's own acceleration at `t`, and where a deer `ahead` is running then. */
	private static double[] accel(NlGeo g, double t) {
		return accelAhead(g, t, 0);
	}

	private static double[] accelAhead(NlGeo g, double t, double ahead) {
		double h = 0.06;
		double[] a = g.atLen(g.lenAt(t - h) + ahead), b = g.atLen(g.lenAt(t) + ahead), c = g.atLen(g.lenAt(t + h) + ahead), o = new double[3];
		for (int k = 0; k < 3; k++) {
			o[k] = (a[k] - 2 * b[k] + c[k]) / (h * h);
		}
		return o;
	}

	private static void put(float[] out, int at, double... v) {
		for (int i = 0; i < v.length; i++) {
			out[at + i] = (float) v[i];
		}
	}

	private static double frame(double t) {
		return Math.max(0, Math.min(N - 1.001, (t - T0) * RATE));
	}

	private static float[] between(float[] all, int stride, int row, int rows, double t, int quat) {
		double f = frame(t);
		int i = (int) f, a = (i * rows + row) * stride, b = a + rows * stride;
		float u = (float) (f - i);
		float[] o = new float[stride];
		for (int k = 0; k < stride; k++) {
			o[k] = all[a + k] + (all[b + k] - all[a + k]) * u;
		}
		if (quat >= 0) {
			float dot = 0;
			for (int k = 0; k < 4; k++) {
				dot += all[a + quat + k] * all[b + quat + k];
			}
			float l = 0;
			for (int k = 0; k < 4; k++) {
				o[quat + k] = all[a + quat + k] * (1 - u) + all[b + quat + k] * (dot < 0 ? -u : u);
				l += o[quat + k] * o[quat + k];
			}
			l = (float) Math.sqrt(l);
			for (int k = 0; k < 4; k++) {
				o[quat + k] /= l;
			}
		}
		return o;
	}

	/** Deer `i` at `t`: place 0-2, turn 3-6, gait phase 7, effort 8, neck pitch and yaw 9-10, ears 11, tail 12, leap 13, glide 14. */
	public float[] deer(int i, double t) {
		return between(deer, DW, i, DEER, t, 3);
	}

	/** The sleigh at `t`: place 0-2, turn 3-6, the slung present's swing to the left and ahead (radians) 7-8, velocity 9-11. */
	public float[] sleigh(double t) {
		return between(sleigh, SW, 0, 1, t, 3);
	}

	/** Santa's joints at `t` (J_*). */
	public float[] santa(double t) {
		return between(santa, J_COUNT, 0, 1, t, -1);
	}
}
