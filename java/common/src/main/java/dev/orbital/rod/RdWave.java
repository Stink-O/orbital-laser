package dev.orbital.rod;

import dev.orbital.land.Wave;

/**
 * The waves: when the blast's changes go into the world, from the middle out, a ring at a time (rod.rs's `Wave`; its rings and their parts, `Sector`
 * and `sectors`, are the shared `dev.orbital.land.Wave`).
 * Two of them: the carve digs the crater out as it strikes (every block over each column's finished floor turned to air, out with the
 * shockwave as fast as the world takes the air: RD_CARVE_RATE a second, by `carveCost`), so the pit opens at once; the lining follows
 * once the whole pit is open (LINE_GAP after it): from the rod out, the rod and the heaved slabs round its foot first, then the
 * floor, then on out over the rim, the flattened land and its felled trees, as soon as the world takes the blocks the rings before
 * it change (`cost`, at RATE a second).
 */
final class RdWave implements Wave {
	static final double TAU = RdLandShape.TAU;
	/** How fast the world is taken to take the blocks (blocks a second). */
	static final double RATE = 350_000.0;
	/** The carve's pace: air is cheap to set, so it runs at more than twice the lining's. */
	static final double CARVE_RATE = 900_000.0;
	/** How long the pit stands open, dug to its floor, before the lining begins at its middle. */
	static final double LINE_GAP = 0.1;
	/** How far out the carve reaches: just past the crater's edge however its edge wanders. */
	static final int CAVE = 72;
	/** How far its wave runs: to the middle of the farthest chunk holding any of the crater (CAVE and the half diagonal of a chunk). */
	static final int CARVE_TO = CAVE + 12;
	/** The rings (RING wide) are worked out in parts of about ITEM columns, split by angle, never by rows. */
	static final double RING = 4.0;
	static final double ITEM = 250.0;

	private final float[] carve;
	private final float[] line;

	/** What the carve is expected to turn to air in a column at radius r (blocks): the crater's depth there, spread over a chunk's width. */
	static double carveCost(double r) {
		double d = 0.0;
		for (int k = -8; k <= 8; k++) {
			double u = Math.max(r + (double) k, 0.0) / RdLandShape.CRATER_R;
			d += RdLandShape.bowl(u) / 17.0;
		}
		// (and a chunk sent again a share of each of its columns, as in the pace's count: a chunk as much as 2,048 blocks)
		return d + 8.0;
	}

	/** What the lining is expected to change in a column at radius r (blocks), for its pace. */
	static double cost(double r) {
		double u = r / RdLandShape.CRATER_R;
		if (r < 8.0) {
			// (the rod stands there: all of its height)
			return 8.0 + (double) (RdRod.ROD_UP + RdRod.ROD_DOWN);
		} else if (r < RdRod.HEAVE_R) {
			// (the floor heaved up round its foot)
			return 8.0 + 6.0;
		} else if (u < 1.0) {
			return 8.0;
		} else if (u < RdLandShape.RIM) {
			return RdLandShape.heap(u, 0.5) + 8.0;
		} else if (r < RdLandShape.FLAT) {
			// (the trees swept off and their crowns tidied: a lot of light for the game to work out again)
			return 10.0;
		}
		return 6.0;
	}

	RdWave() {
		carve = new float[CARVE_TO];
		double work = 0.0;
		for (int r = 0; r < CARVE_TO; r++) {
			double rf = (double) r;
			double shock = Math.sqrt(rf * rf + RdLandShape.BURST * RdLandShape.BURST) / 343.0;
			// (the carve: out with the shock, or as soon after it as the air goes in)
			carve[r] = (RdLandShape.HIT + 0.05f) + (float) Math.max(shock, work / CARVE_RATE);
			work += TAU * (rf + 0.5) * carveCost(rf + 0.5);
		}
		// (the lining: from the middle once the whole pit is open)
		double start = (double) (carve[CARVE_TO - 1] - RdLandShape.HIT) + LINE_GAP;
		int n = RdLand.READ + 16;
		line = new float[n + 1];
		work = 0.0;
		for (int r = 0; r < line.length; r++) {
			double rf = (double) r;
			double shock = Math.sqrt(rf * rf + RdLandShape.BURST * RdLandShape.BURST) / 343.0;
			line[r] = RdLandShape.HIT + (float) Math.max(start + work / RATE, 0.05 + shock);
			work += TAU * (rf + 0.5) * cost(rf + 0.5);
		}
	}

	/** When the lining reaches radius r. */
	@Override
	public float at(double r) {
		return line[Math.min((int) Math.max(r, 0.0), line.length - 1)];
	}

	/** When the carve reaches radius r (its last ring's past the crater). */
	float carveAt(double r) {
		return carve[Math.min((int) Math.max(r, 0.0), CARVE_TO - 1)];
	}

	/**
	 * When the lining has swept the whole of the chunk column holding block column (x, z) (`cx`, `cz` the target's middle): the
	 * later of its nearest and its farthest point. Every edit to a chunk goes in on the one tick (in the crater one tick to dig it,
	 * one to line it), so the game redraws each of its sections once a wave, not once a ring.
	 */
	float chunk(double cx, double cz, int x, int z) {
		double d = Wave.chunkD(cx, cz, x, z);
		return Math.max(at(d - 11.4), at(d + 11.4));
	}

	/** The carve's for that chunk: as it reaches the chunk's middle. */
	float carveChunk(double cx, double cz, int x, int z) {
		return carveAt(Wave.chunkD(cx, cz, x, z));
	}
}
