package dev.orbital.fold;

import dev.orbital.world.Columns;
import net.minecraft.server.level.ServerLevel;

/**
 * What lib.rs does for the Fold outside its plan: the columns asked of the world at the strike's start for how low the land lies round
 * the target (`fd_survey`), and params[10], the land's level and the player's panel (`fd_lie`), handed to the pass. The pass reads it
 * from word 0 of the strike's table (the Fold's pass reads no other): `lie(0)` as it fires, `lie(level)` once the survey is answered.
 */
public final class FdLevel {
	private final int tag;
	private final int targetY;
	private final int[] xz;
	private final int pin, pattern;
	private boolean done;

	/** Asks the world (`ground` of every column of `FdGeo.survey`); `me`, `point`: where the firer stood and the target point. */
	public FdLevel(ServerLevel level, int bx, int by, int bz, double[] point, double[] me, float seed, int pattern) {
		this.targetY = by;
		this.pattern = pattern;
		this.pin = FdGeo.pin(point, me, seed);
		this.xz = FdGeo.survey(new int[] {bx, by, bz});
		this.tag = Columns.newTag();
		Columns.survey(level, tag, xz);
	}

	/** params[10] before the survey is answered. */
	public float first() {
		return FdGeo.lie(0.0f, pin, pattern);
	}

	/** params[10] once the survey is answered (null: not yet, or already given). */
	public Float poll() {
		if (done) {
			return null;
		}
		int[] g = Columns.ground(tag);
		int[] w = Columns.water(tag);
		if (g == null) {
			return null;
		}
		done = true;
		Integer[] tops = new Integer[g.length];
		for (int i = 0; i < g.length; i++) {
			tops[i] = g[i] == Integer.MIN_VALUE ? null : Integer.valueOf(g[i] + (w == null ? 0 : w[i]));
		}
		return FdGeo.lie(FdGeo.level(targetY, tops), pin, pattern);
	}
}
