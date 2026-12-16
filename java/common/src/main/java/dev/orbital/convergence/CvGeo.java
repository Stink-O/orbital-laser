package dev.orbital.convergence;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.remEuclid;
import static dev.orbital.util.RustMath.round;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Convergence's shared clock and geometry (convergence.rs's `CV_*`, which shaders/convergence.wgsl's `cv_*` block mirrors), the seam
 * between the Nether's half and the Aether's, and the table the pass reads (`cv_table`).
 */
public final class CvGeo {
	static final double TAU = 2.0 * Math.PI;

	// ---- the beats, strike seconds ----
	static final float OMEN = 0.0f;
	static final float BREAK = 5.0f;
	/** The red column starts climbing and the gold one coming down (both reach the meeting point at MEET). */
	static final float RED0 = 6.0f;
	static final float GOLD0 = 7.5f;
	static final float CROUCH = 12.33f;
	static final float FIRE = 12.45f;
	static final float MEET = 13.0f;
	static final float DRAW = 23.0f;
	/** The blast. */
	static final float HIT = 26.0f;
	static final float CLOSE = 31.0f;
	static final float END = 40.0f;
	/** The surges of the clash: each shoves the meeting point and jolts the camera as its ring reaches the player. */
	static final float[] SURGES = {14.4f, 16.2f, 17.6f, 19.4f, 20.9f, 22.2f};
	static final double[] SURGE_AMP = {22.0, 34.0, 18.0, 40.0, 28.0, 26.0};
	static final double[] SURGE_ATK = {0.16, 0.12, 0.28, 0.11, 0.22, 0.14};
	static final double RING_V = 160.0;
	/** Heights over the target's ground: where the columns meet, the rift's plane, the burst. */
	static final double MEET_Y = 130.0;
	static final double RIFT_Y = 260.0;
	static final double BURST = 14.0;
	static final double IMPACT_V = 240.0;

	// ---- the table the pass reads (Act::Table, from word 0): FR words ----
	static final int CRACKS = 7;
	static final int CRH_N = 6;
	static final int ISL = 64;
	static final int CRH = ISL + 1 + 5 * 16;
	static final int FR = CRH + 1 + CRH_N * CRACKS;
	static final int CRK = 16;
	public static final int SPR = 48;
	static final float MAGIC = 7171.0f;

	static final double CRACK_R = 50.0;
	static final double VEIN_R = 62.0;
	static final int PILLARS = 16;
	static final double PILLAR_R0 = 14.0;
	static final double PILLAR_R1 = 56.0;
	static final double SIDE_R = 100.0;
	/** The islands left in the sky (`/orbital tune islands`: the port has its default), each grown out of the rift's light from ISLAND_AT on. */
	static final int ISLANDS = 7;
	static final float ISLAND_AT = HIT + 2.5f;
	static final float ISLAND_GAP = 0.8f;
	static final float GROW_STEP = 0.35f;

	/** The seam's bearing: the Nether half lies within PI past it. */
	final double seam;

	/**
	 * `sd`: the shader seed as an integer; `me`: where the player stands; (cx, cz) the target's middle. The seam is laid along the line from
	 * the player to the target, so that from where they fired the land and the sky are split left and right of the columns (which world
	 * takes which side by the seed). Standing on the target, the seed's own bearing (`cv_face_seam`, `cv_seam`).
	 */
	CvGeo(int sd, double[] me, double cx, double cz) {
		double dx = cx - me[0], dz = cz - me[2];
		if (Math.hypot(dx, dz) > 8.0) {
			seam = remEuclid(Math.atan2(dz, dx) + (mh(4, sd, 0xc5) < 0.5 ? 0.0 : Math.PI), TAU);
		} else {
			seam = TAU * mh(4, sd, 0xc5);
		}
	}

	/** How high over the target's ground the meeting point is at strike second `t` (the pass's `cv_meet_y`, step for step). */
	static double meetY(double t) {
		double draw = DRAW, hit = HIT;
		if (t < draw) {
			return clash(t);
		} else if (t < hit) {
			double u = (t - draw) / (hit - draw);
			double c = clash(draw);
			return c + (BURST - c) * u * u * u;
		}
		return BURST;
	}

	/** One of the Nether's surges u seconds after it starts, as a share of its reach: from rest, to rest, no overshoot, nothing given back. */
	private static double shove(double u, double atk) {
		if (u <= 0.0) {
			return 0.0;
		}
		double x = u / atk;
		return 1.0 - (1.0 + x) * Math.exp(-x);
	}

	/** The little drift as they strike (`cv_wander`). */
	private static double wander(double t) {
		double m = MEET;
		return RustMath.smooth01((t - m - 0.2) / 1.4) * (2.0 * Math.sin(0.9 * t + 1.3) + 1.2 * Math.sin(2.3 * t + 4.1) + 0.6 * Math.sin(5.1 * t + 0.7));
	}

	/** The dip as they strike (`cv_recoil`). */
	private static double recoil(double t) {
		double u = t - MEET;
		if (u <= 0.0) {
			return 0.0;
		}
		double x = u / 0.09;
		return -9.0 * (1.0 - (1.0 + x) * Math.exp(-x)) * Math.exp(-u / 0.9);
	}

	/** One way only: the Nether's surges, the even ones, drive it up and keep what they take; the Aether's hold it. */
	private static double clash(double t) {
		double y = MEET_Y + wander(t) + recoil(t);
		for (int i = 0; i < SURGES.length; i += 2) {
			y += 0.75 * SURGE_AMP[i] * shove(t - SURGES[i], 2.5 * SURGE_ATK[i]);
		}
		return y;
	}

	/** Crack k's base bearing (radians) and reach (blocks): the table's words from CRK hold the same. */
	static double[] crackLine(int seed, int k) {
		return new double[] {TAU * ((double) k + 0.6 * mh(k, seed, 0xc6)) / (double) CRACKS, CRACK_R * (0.65 + 0.35 * mh(k, seed, 0xc7))};
	}

	/** The columns the cracks' heights are read at: CRH_N a crack, in the table's order (x, z, x, z, ...). */
	static int[] crackColumns(int seed, int bx, int bz) {
		int[] out = new int[2 * CRH_N * CRACKS];
		int i = 0;
		for (int k = 0; k < CRACKS; k++) {
			double base = crackLine(seed, k)[0];
			double fk = (double) k;
			for (int j = 0; j < CRH_N; j++) {
				double r = CRACK_R * (double) j / (double) (CRH_N - 1);
				// (the crack's wander, as the pass's cvg_crack_phi)
				double phi = base + 0.16 * Math.sin(r * 0.09 + fk * 1.7) + 0.06 * Math.sin(r * 0.31 + fk);
				out[i++] = bx + (int) Math.floor(0.5 + r * Math.cos(phi));
				out[i++] = bz + (int) Math.floor(0.5 + r * Math.sin(phi));
			}
		}
		return out;
	}

	/** How far column (dx, dz) from the target is off the nearest crack (blocks across). */
	static double crack(int seed, double dx, double dz) {
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		double best = Double.MAX_VALUE;
		for (int k = 0; k < CRACKS; k++) {
			double[] line = crackLine(seed, k);
			double base = line[0], reach = line[1];
			double phi = base + 0.16 * Math.sin(r * 0.09 + (double) k * 1.7) + 0.06 * Math.sin(r * 0.31 + (double) k);
			double d = Math.abs(remEuclid(a - phi + Math.PI, TAU) - Math.PI) * r;
			best = Math.min(best, r <= reach ? d : d + (r - reach) * 3.0);
		}
		return best;
	}

	/** A basalt cluster: its middle (dx, dz from the target), radius, height and when it starts to rise. */
	record Pillar(double px, double pz, double pr, int ph, float pt) {}

	List<Pillar> pillars(int seed) {
		List<Pillar> out = new ArrayList<>();
		for (int k = 0; k < PILLARS; k++) {
			double a = seam + 0.15 + (Math.PI - 0.3) * mh(k, seed, 0xd1);
			double r = PILLAR_R0 + (PILLAR_R1 - PILLAR_R0) * Math.sqrt(mh(k, seed, 0xd2));
			out.add(new Pillar(Math.cos(a) * r, Math.sin(a) * r, 1.6 + 1.6 * mh(k, seed, 0xd3), (int) round(5.0 + 10.0 * mh(k, seed, 0xd4)),
					BREAK + 1.0f + 6.0f * (float) mh(k, seed, 0xd5)));
		}
		return out;
	}

	/** An island: its middle (dx, dz from the target), height over the target's ground, radius, and when it starts to grow. */
	record Island(double dx, double dz, double h, double r, float t0) {}

	List<Island> islands(int seed) {
		int n = ISLANDS;
		List<Island> out = new ArrayList<>();
		for (int k = 0; k < n; k++) {
			// (one in four over the Nether's half, torn loose; the rest spread evenly over the Aether's)
			boolean nether = k % 4 == 3;
			int m = n - (n + 1) / 4;
			int j = k - (k + 1) / 4;
			double a = nether ? seam + 0.4 + (Math.PI - 0.8) * mh(k, seed, 0xe1)
					: seam + Math.PI + 0.25 + (Math.PI - 0.5) * ((double) j + 0.2 + 0.6 * mh(k, seed, 0xe1)) / (double) Math.max(m, 1);
			double r = 30.0 + 65.0 * mh(k, seed, 0xe2);
			out.add(new Island(Math.cos(a) * r, Math.sin(a) * r, 55.0 + 55.0 * mh(k, seed, 0xe3), 8.0 + 7.0 * mh(k, seed, 0xe4),
					ISLAND_AT + ISLAND_GAP * (float) k));
		}
		return out;
	}

	/**
	 * The table the pass reads, on the tick after it fires: word 0 MAGIC, 1 the seam's bearing, 2 the seed, from CRK the cracks, from ISL
	 * the islands. The block sprites the islands are textured with (the Rust's `cv_sprites`) need the game's atlas, which the server
	 * does not have: word SPR and those after it stay 0 here, and the client fills them as the table arrives (`client/BlockAtlas`, its
	 * CV_SPR).
	 */
	int[] table(float seed) {
		float[] w = new float[FR];
		int sd = RustMath.u32(seed);
		w[0] = MAGIC;
		w[1] = (float) seam;
		w[2] = seed;
		for (int k = 0; k < CRACKS; k++) {
			double[] line = crackLine(sd, k);
			w[CRK + k] = (float) line[0];
			w[CRK + 7 + k] = (float) line[1];
		}
		w[CRK + 14] = (float) CRACKS;
		List<Island> isl = islands(sd);
		w[ISL] = (float) Math.min(isl.size(), 16);
		for (int k = 0; k < Math.min(isl.size(), 16); k++) {
			Island i = isl.get(k);
			w[ISL + 1 + 5 * k] = (float) i.dx();
			w[ISL + 2 + 5 * k] = (float) i.dz();
			w[ISL + 3 + 5 * k] = (float) i.h();
			w[ISL + 4 + 5 * k] = (float) i.r();
			w[ISL + 5 + 5 * k] = i.t0();
		}
		int[] out = new int[FR];
		for (int i = 0; i < FR; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}
}
