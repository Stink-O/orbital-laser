package dev.orbital.sixstars;

import dev.orbital.land.Wave;

/**
 * The waves (sixstars.rs's `Wave`, `ss_carve_cost`, `ss_cost`; rod.rs's
 * `Sector` and `sectors`, which it shares, are `dev.orbital.land.Wave`): the carve digs the middle as it strikes and each
 * trench as its point ploughs it (or as soon after as the air goes in, CARVE_RATE a second); the lining follows from the middle out,
 * each ring once it is dug, as the world takes it (RATE a second).
 */
final class SsWave implements Wave {
	static final double TAU = SsShape.TAU;
	static final double RATE = 350_000.0;
	static final double CARVE_RATE = 900_000.0;
	static final double LINE_GAP = 0.1;
	/** How far out the carve reaches: past the tips however the edge wanders. */
	static final int CAVE = 186;
	static final int CARVE_TO = CAVE + 12;
	static final double RING = 4.0;
	static final double ITEM = 250.0;

	private final float[] carve;
	private final float[] line;

	/** What the carve turns to air in a column at radius r, on the mean round the ring (the share of it the star covers). */
	static double carveCost(double r) {
		double d = 0.0;
		for (int j = 0; j < 12; j++) {
			double dd = (Math.PI / 5.0) * ((double) j + 0.5) / 12.0;
			double e = SsShape.starEdge(dd, SsShape.TIP, SsShape.IN);
			d += SsShape.bowl(r, r / e) / 12.0;
		}
		return d + 8.0;
	}

	static double cost(double r) {
		if (r < SsShape.IN * 1.3) {
			return 8.0;
		} else if (r < SsShape.TIP * 1.1) {
			return 9.0;
		} else if (r < SsShape.FLAT) {
			return 10.0;
		}
		return 6.0;
	}

	SsWave() {
		carve = new float[CARVE_TO];
		double work = 0.0;
		for (int r = 0; r < CARVE_TO; r++) {
			double rf = (double) r;
			double shock = rf / 343.0;
			carve[r] = (SsShape.HIT + 0.05f) + (float) Math.max(Math.max(shock, SsShape.ploughT(rf)), work / CARVE_RATE);
			work += TAU * (rf + 0.5) * carveCost(rf + 0.5);
		}
		int n = SsLand.READ + 16;
		line = new float[n + 1];
		float prev = SsShape.HIT + 0.15f;
		for (int r = 0; r < line.length; r++) {
			double rf = (double) r;
			float dug = r < CARVE_TO ? carve[r] + (float) LINE_GAP : 0.0f;
			float o = Math.max(Math.max(prev, dug), (SsShape.HIT + 0.05f) + (float) (rf / 343.0));
			line[r] = o;
			prev = o + (float) (TAU * (rf + 0.5) * cost(rf + 0.5) / RATE);
		}
	}

	@Override
	public float at(double r) {
		return line[Math.min((int) Math.max(r, 0.0), line.length - 1)];
	}

	float carveAt(double r) {
		return carve[Math.min((int) Math.max(r, 0.0), CARVE_TO - 1)];
	}

	/** When the lining has swept the whole of the chunk holding column (x, z): every edit to a chunk on one tick. */
	float chunk(double cx, double cz, int x, int z) {
		double d = Wave.chunkD(cx, cz, x, z);
		return Math.max(at(d - 11.4), at(d + 11.4));
	}

	float carveChunk(double cx, double cz, int x, int z) {
		return carveAt(Wave.chunkD(cx, cz, x, z));
	}
}
