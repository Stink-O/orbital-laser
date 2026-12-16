package dev.orbital.fold;

import static dev.orbital.fold.FdShape.FD_R;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.land.Wave;

/**
 * The land's wave (fold_land.rs's `Wave`, `fd_tick`; rod.rs's `Sector` and
 * `sectors`, which it shares, are `dev.orbital.land.Wave`): from the middle out, under the fold, paced to the changes,
 * FD_LAND0 at the middle to FD_LAND1 at the end of the land read. Every chunk is edited once, on one tick.
 */
final class FdWave implements Wave {
	static final double TAU = FdShape.TAU;
	/** The land's wave: from when to when, behind the hold. */
	static final float FD_LAND0 = FdGeo.FD_HIDDEN_FROM + 0.2f;
	static final float FD_LAND1 = FdGeo.FD_SLAM[0] - 1.6f;
	/** The chunks the player's island stands on go in just before the reveal. */
	static final float FD_ISLE_AT = FdGeo.FD_REVEAL - 0.5f;
	/** What a column counts for in the wave's pace, past its blocks: what its chunk costs the frame. */
	static final double FD_PER_CHUNK = 30.0;
	/** The rings (RING wide in the crater, twice that past it) are worked out in parts of about ITEM columns. */
	static final double RING = 4.0;
	static final double ITEM = 250.0;

	private final float[] v;

	/** What is expected to change in a column at radius r (blocks), for the wave's pace. */
	static double cost(double r) {
		double u = r / FD_R;
		double extra;
		if (r < FdShape.FD_SHAFT) {
			extra = 120.0;
		} else if (u < 1.0) {
			double e = Math.max(1.0 - (r - FdShape.FD_SHAFT) / FdShape.FD_FUNNEL_R, 0.0);
			extra = FdShape.bowl(u) + FdShape.FD_TERR * 9.0 + FdShape.FD_FUNNEL * e * e + 8.0;
		} else if (u < FdShape.FD_RIM) {
			extra = 12.0;
		} else {
			extra = 6.0;
		}
		return FD_PER_CHUNK + extra;
	}

	FdWave() {
		int n = FdLand.READ + 40;
		double[] w = new double[n + 1];
		double work = 0.0;
		for (int r = 0; r < w.length; r++) {
			w[r] = work;
			work += TAU * ((double) r + 0.5) * cost((double) r + 0.5);
		}
		v = new float[w.length];
		for (int r = 0; r < w.length; r++) {
			v[r] = FD_LAND0 + (FD_LAND1 - FD_LAND0) * (float) (w[r] / work);
		}
	}

	@Override
	public float at(double r) {
		return v[Math.min((int) Math.max(r, 0.0), v.length - 1)];
	}

	/** When it has swept the whole of the chunk column holding (x, z), its furthest column's ring part included. */
	float chunk(double cx, double cz, int x, int z) {
		double d = Wave.chunkD(cx, cz, x, z);
		// (a chunk's neighbours at the same distance a tick or two apart)
		return at(d + 11.4 + 3.0 * RING) + 0.2f * (float) mh((x >> 4) * 8191 + (z >> 4), 7, 0xd5);
	}

	/** When everything that goes in chunk (x, z) does: the one tick, whatever it is (the player's island goes last). */
	static float tick(FdShape s, FdWave wave, int x, int z) {
		if (Wave.chunkD(s.me[0], s.me[1], x, z) < FdShape.FD_ISLE + 11.4) {
			return FD_ISLE_AT;
		}
		return Math.min(wave.chunk(s.cx, s.cz, x, z), FD_LAND1 + 0.2f);
	}
}
