package dev.orbital.nuke;

import dev.orbital.land.Wave;

/**
 * The wave: when the blast's changes go into the world, from the middle out, a ring at a time (nuke.rs's `Wave`; its rings and their parts, `Sector`
 * and `sectors`, are the shared `dev.orbital.land.Wave`):
 * each ring as the shockwave reaches it, or as soon after as the world takes the blocks the rings inside it change (RATE a second,
 * of what each ring is expected to change: `NkLandShape.cost`).
 */
public final class NkWave implements Wave {
	static final double TAU = NkLandShape.TAU;
	/** How fast the world is taken to take the blocks (blocks a second). */
	static final double RATE = 350_000.0;
	/** The rings (RING wide) are worked out in parts of about ITEM columns, split by angle, never by rows. */
	public static final double RING = 4.0;
	public static final double ITEM = 250.0;
	/** The flash's rings: wider, in bigger parts (most of its columns change nothing). */
	public static final double FL_RING = 8.0;
	public static final double FL_ITEM = 3000.0;
	/** How far the flash reaches (nuke.rs's NK_FLASH). */
	public static final int FLASH = 480;

	private final float[] times;

	/** When the wave reaches radius r (a block at a time out to past FLASH). */
	NkWave() {
		this(NkLandShape.HIT);
	}

	/** The same wave for a blast of this size at strike second `hit` (the Naughty List's last present). */
	public NkWave(float hit) {
		this(hit, RATE, NkLandShape::cost);
	}

	/** At its own pace: `rate` blocks a second, a column at a radius counted as `cost` of them. */
	public NkWave(float hit, double rate, java.util.function.DoubleUnaryOperator cost) {
		times = new float[FLASH + 16 + 1];
		double work = 0.0;
		for (int r = 0; r <= FLASH + 16; r++) {
			double rf = (double) r;
			double shock = Math.sqrt(rf * rf + NkLandShape.BURST * NkLandShape.BURST) / 343.0;
			// (from the moment the shock touches the ground under the burst)
			times[r] = (hit + 0.05f) + (float) Math.max(shock, NkLandShape.BURST / 343.0 + work / rate);
			work += TAU * (rf + 0.5) * cost.applyAsDouble(rf + 0.5);
		}
	}

	@Override
	public float at(double r) {
		return times[Math.min((int) Math.max(r, 0.0), times.length - 1)];
	}

	/**
	 * When the wave has swept the whole of the chunk column holding block column (x, z) (`cx`, `cz` the target's middle): every
	 * edit to a chunk goes in on the one tick, so the game redraws each of its sections once, not once a ring.
	 */
	public float chunk(double cx, double cz, int x, int z) {
		return at(Wave.chunkD(cx, cz, x, z) + 11.4);
	}
}
