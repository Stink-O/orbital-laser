package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What the last present throws about, drawn: the big pieces (NlDebris) as boxes, each flying, touching down short of its place, and
 * taking one last heavy hop into the very pose its real blocks are laid in; and the small stuff, thousands of scraps on the card's own
 * clock: wrapping, needles and candy from the bursts, ice off the sleigh's runners, what falls out of the sack when it lurches.
 */
public final class NlLitter {
	/** The small stuff's fall. */
	private static final float FALL = 24f;
	private static final String[] SCRAPS = {"red_wool", "green_wool", "white_wool", "gold_block", "red_concrete", "white_concrete", "spruce_leaves[persistent=true]", "lime_wool", "snow_block",
			"blue_ice", "spruce_planks", "raw_gold_block"};

	public final List<NlDebris.Piece> pieces;
	/** Two sets of boxes: they are more than one renderer takes. Piece i is group i / 2 of set i % 2. */
	private final NlRig[] rig = {new NlRig(), new NlRig()};
	private final float[][] poses = new float[2][];
	private final NlGeo geo;

	public NlLitter(NlGeo g) {
		geo = g;
		pieces = NlDebris.pieces(g);
		for (NlDebris.Piece p : pieces) {
			NlRig r = rig[p.index() & 1];
			r.model(r.group(), p.model());
		}
		for (int k = 0; k < 2; k++) {
			poses[k] = new float[rig[k].groups() * 8];
		}
	}

	public NlRig rig(int k) {
		return rig[k];
	}

	/** A piece's last hop: seconds in the air, the longer the bigger. */
	static double hop(NlDebris.Piece p) {
		return Math.min(0.72, 0.3 + 0.022 * p.model().tall) + 0.12 * mh(p.index(), 3, 0x91);
	}

	/** A pose's last number: from how much it glows and where it is from the eye (the client's: the far land's haze). */
	public interface Last {
		float of(double glow, double x, double y, double z);
	}

	/** How it lies: its turn, and where its middle is from (x1, rest, z1). */
	static Quaternionf turn(NlDebris.Piece p) {
		Quaternionf q = new Quaternionf().rotateY((float) (p.yaw() * Math.PI / 2));
		return p.lies() ? q.rotateX((float) (Math.PI / 2)) : q;
	}

	static Vector3f middle(NlDebris.Piece p) {
		NlModel m = p.model();
		Vector3f v = p.lies() ? new Vector3f(0, NlDebris.depth(m) + 0.5f, (float) (m.middle - 0.5 - m.tall / 2)) : new Vector3f(0, (float) m.middle, 0);
		return new Quaternionf().rotateY((float) (p.yaw() * Math.PI / 2)).transform(v);
	}

	/** Where a piece touches down before its hop, from the target. */
	static double[] touch(NlDebris.Piece p, double[] end) {
		double h = hop(p), t = p.t1() - p.t0() - h, dx = end[0] - p.x0(), dz = end[2] - p.z0(), d = Math.hypot(dx, dz), back = Math.min(0.3 * d / t * h, 9);
		return new double[] {end[0] - dx / d * back, end[1] + 0.12 * p.model().tall, end[2] - dz / d * back};
	}

	/**
	 * Every piece's pose at `t`, by set. `rest`: the ground's height under each (NaN: it comes down out of sight, and goes). `gone[i]`: its real
	 * blocks are in, and it is no longer drawn. `eye`: once down, a piece is drawn a hair nearer the eye, so its faces win over the real
	 * ones it lies in while both are there. `bare`: with no real blocks to come (the terrain is off), they sink away at the strike's end.
	 * `last`: a pose's last number, from its glow and its place from the eye.
	 */
	public float[][] pose(double t, float[] rest, boolean[] gone, double[] eye, boolean bare, Last last) {
		for (NlDebris.Piece p : pieces) {
			int i = p.index(), o = (i >> 1) * 8;
			float[] poses = this.poses[i & 1];
			if (t < p.t0() || gone[i] || Float.isNaN(rest[i]) && t > p.t1() - hop(p)) {
				java.util.Arrays.fill(poses, o, o + 8, 0f);
				continue;
			}
			float ground = Float.isNaN(rest[i]) ? 0 : rest[i];
			Vector3f m = middle(p);
			double[] end = {p.x1() + m.x, ground + m.y, p.z1() + m.z}, on = touch(p, end);
			double h = hop(p), tt = p.t1() - h, x, y, z, left;
			if (t < tt) {
				double u = t - p.t0(), T = tt - p.t0(), vy = (on[1] - p.y0()) / T + NlDebris.G * T / 2;
				x = p.x0() + (on[0] - p.x0()) * u / T;
				y = p.y0() + vy * u - NlDebris.G * u * u / 2;
				z = p.z0() + (on[2] - p.z0()) * u / T;
				left = p.spin() * (tt - t) + 0.42 * p.spin() * h;
			} else if (t < p.t1()) {
				double u = t - tt, vy = (end[1] - on[1]) / h + NlDebris.G * h / 2;
				x = on[0] + (end[0] - on[0]) * u / h;
				y = on[1] + vy * u - NlDebris.G * u * u / 2;
				z = on[2] + (end[2] - on[2]) * u / h;
				left = 0.42 * p.spin() * (h - u);
			} else {
				double sink = bare ? Math.max(0, t - (NlClock.LEN - 5.5) - 1.5 * mh(i, 5, 0x92)) : 0;
				double ex = eye[0] - end[0], ey = eye[1] - end[1], ez = eye[2] - end[2], l = Math.max(1, Math.sqrt(ex * ex + ey * ey + ez * ez)), near = 0.02 + l * 0.00012;
				x = end[0] + ex / l * near;
				y = end[1] + ey / l * near - 1.1 * sink * sink;
				z = end[2] + ez / l * near;
				left = 0;
			}
			double[] a = p.axis();
			Quaternionf q = new Quaternionf().rotateAxis((float) -left, (float) a[0], (float) a[1], (float) a[2]).mul(turn(p));
			poses[o] = (float) x;
			poses[o + 1] = (float) y;
			poses[o + 2] = (float) z;
			poses[o + 3] = q.x;
			poses[o + 4] = q.y;
			poses[o + 5] = q.z;
			poses[o + 6] = q.w;
			// (hot from the burst, cooling as it flies)
			poses[o + 7] = last.of(0.35 * Math.exp(-(t - p.t0()) * 1.1), x - eye[0], y - eye[1], z - eye[2]);
		}
		return poses;
	}

	// ==== the small stuff ====

	public static List<String> scraps() {
		return java.util.Arrays.stream(SCRAPS).map(s -> "minecraft:" + s).toList();
	}

	private static final class Out {
		float[] a = new float[14 * 1024];
		int n;

		void add(double x, double y, double z, double born, double vx, double vy, double vz, double g, double size, double spin, int block, double rest, double life, double drag) {
			if (n + 14 > a.length) {
				a = java.util.Arrays.copyOf(a, a.length * 2);
			}
			for (double v : new double[] {x, y, z, born, vx, vy, vz, g, size, spin, block, rest, life, drag}) {
				a[n++] = (float) v;
			}
		}
	}

	/** Seconds until a scrap from height y with vy comes down to `to`, drag k. */
	private static double fall(double y, double vy, double g, double k, double to) {
		double lo = 0, hi = 30;
		for (int i = 0; i < 26; i++) {
			double t = (lo + hi) / 2, e = (1 - Math.exp(-k * t)) / k;
			boolean up = y + vy * e - g * (t - e) / k > to || t < 0.05;
			lo = up ? t : lo;
			hi = up ? hi : t;
		}
		return hi;
	}

	/** The scraps as OrRender takes them. `land`: the ground's height over the target's, asked once each. `motion`: the sleigh's. */
	public float[] small(NlGeo.Height land, NlMotion motion, float[] throwY) {
		Out o = new Out();
		int s = geo.seed;
		// ---- the last present's: a crown of them, and a slower heart of it going straight up
		for (int i = 0; i < 7000; i++) {
			double a = mh(i, s, 0x21) * Math.PI * 2, u = mh(i, s, 0x22), up = mh(i, s, 0x23), r0 = 6 + 30 * mh(i, s, 0x24), k = 0.12 + 0.5 * mh(i, s, 0x25) * mh(i, s, 0x26);
			double v = 18 + 88 * u * u, vy = 26 + 74 * up * (1.1 - 0.5 * u), born = NlClock.HIT + 0.05 + 0.5 * mh(i, s, 0x27), y = 4 + 14 * mh(i, s, 0x28), x = Math.cos(a) * r0, z = Math.sin(a) * r0;
			burst(o, i, s, x, y, z, born, Math.cos(a) * v, vy, Math.sin(a) * v, k, land, 0.28 + 0.95 * Math.pow(mh(i, s, 0x29), 2.4), 7 + 9 * mh(i, s, 0x2a), true);
		}
		// ---- each thrown one's
		for (int n = 0; n < NlClock.THROWS.length; n++) {
			if (n == NlClock.DUD) {
				continue;
			}
			double[] l = geo.lands(n);
			double y0 = Float.isNaN(throwY[n]) ? 0 : throwY[n], big = NlClock.THROWS[n][4];
			for (int i = 0; i < 170; i++) {
				int j = 9000 + n * 200 + i;
				double a = mh(j, s, 0x21) * Math.PI * 2, u = mh(j, s, 0x22), v = (5 + 27 * u) * big, vy = (10 + 26 * mh(j, s, 0x23)) * big;
				burst(o, j, s, l[0], y0 + 2.5, l[1], NlClock.THROWS[n][1] + 0.02 * mh(j, s, 0x27), Math.cos(a) * v, vy, Math.sin(a) * v, 0.15 + 0.5 * mh(j, s, 0x25), land,
						0.16 + 0.5 * Math.pow(mh(j, s, 0x29), 2), 4 + 5 * mh(j, s, 0x2a), false);
			}
		}
		// ---- ice off the runners and out of the hooves, all along the way
		for (int i = 0; i < 5200; i++) {
			double t = 0.6 + (NlClock.LEN - 6) * (i + mh(i, s, 0x31)) / 5200;
			boolean hoof = mh(i, s, 0x32) < 0.45;
			float[] b = hoof ? motion.deer((int) (mh(i, s, 0x33) * 9), t) : motion.sleigh(t);
			float[] b2 = motion.sleigh(t);
			Quaternionf q = new Quaternionf(b[3], b[4], b[5], b[6]);
			Vector3f p = q.transform(hoof ? new Vector3f((float) (mh(i, s, 0x34) * 2 - 1), 0.4f, (float) (mh(i, s, 0x35) * 7 - 3.5)) : new Vector3f(mh(i, s, 0x34) < 0.5 ? 4.65f : -4.65f, 0.2f,
					(float) (mh(i, s, 0x35) * 20 - 12)));
			double drift = 0.22 + 0.2 * mh(i, s, 0x36);
			o.add(b[0] + p.x, b[1] + p.y, b[2] + p.z, t, b2[9] * drift + 5 * (mh(i, s, 0x37) - 0.5), b2[10] * drift - 1 + 5 * (mh(i, s, 0x38) - 0.5), b2[11] * drift + 5 * (mh(i, s, 0x39) - 0.5), 2.5,
					0.1 + 0.26 * Math.pow(mh(i, s, 0x3a), 2), 1 + 5 * mh(i, s, 0x3b), mh(i, s, 0x3c) < 0.7 ? 8 : 9, -1e9, 1.6 + 2.2 * mh(i, s, 0x3d), 1.1);
		}
		// ---- out of the sack, as the sleigh leaps
		float[] b = motion.sleigh(NlClock.DROP + 0.12);
		Quaternionf q = new Quaternionf(b[3], b[4], b[5], b[6]);
		for (int i = 0; i < 46; i++) {
			int j = 20000 + i;
			Vector3f p = q.transform(new Vector3f((float) (mh(j, s, 0x21) * 5 - 2.5), 12.5f, (float) (-8 + mh(j, s, 0x22) * 4 - 2)));
			double x = b[0] + p.x, y = b[1] + p.y, z = b[2] + p.z, vx = b[9] * 0.55 + 14 * (mh(j, s, 0x23) - 0.5), vy = 9 + 13 * mh(j, s, 0x24), vz = b[11] * 0.55 + 14 * (mh(j, s, 0x25) - 0.5);
			burst(o, j, s, x, y, z, NlClock.DROP + 0.12 + 0.3 * mh(j, s, 0x26), vx, vy, vz, 0.25, land, 0.4 + 0.9 * mh(j, s, 0x27), 6, false);
		}
		return java.util.Arrays.copyOf(o.a, o.n);
	}

	private static void burst(Out o, int i, int s, double x, double y, double z, double born, double vx, double vy, double vz, double k, NlGeo.Height land, double size, double life, boolean crater) {
		// (where it lands: worked out over the target's level, then again over the land there)
		double g = FALL, t = fall(y, vy, g, k, 0), e = (1 - Math.exp(-k * t)) / k, lx = x + vx * e, lz = z + vz * e, h = land.at(lx, lz);
		t = fall(y, vy, g, k, h);
		e = (1 - Math.exp(-k * t)) / k;
		boolean hole = crater && Math.hypot(x + vx * e, z + vz * e) < NlClock.CRATER_R + 8;
		// (over the crater it falls on into the smoke)
		o.add(x, y, z, born, vx, vy, vz, g, size, (2 + 9 * mh(i, s, 0x2b)) * (1.2 - 0.5 * size), (int) (mh(i, s, 0x2c) * SCRAPS.length), hole ? -1e9 : h + 0.01 + 0.03 * mh(i, s, 0x2d),
				hole ? t + 0.6 : t + life, k);
	}
}
