package dev.orbital.world.edit;

/** Plain-Java helpers for splitting runs and for the player check (no game classes: checked by tools/EditCheck.java). */
public final class Spans {
	private Spans() {}

	/** The block a run's first block is at: `surface` counts from the column's height (one above its highest block). */
	public static int start(int y, boolean surface, int firstFree) {
		return surface ? firstFree + y : y;
	}

	/** The lowest y of the part of y0..=y1 inside the world (minY..=maxY), or Integer.MAX_VALUE when none is. */
	public static int clampLow(int y0, int y1, int minY, int maxY) {
		return y1 < minY || y0 > maxY || y1 < y0 ? Integer.MAX_VALUE : Math.max(y0, minY);
	}

	/**
	 * [rcfix] The lowest y a strike's edit may change in a world from minY to maxY: one over its lowest layer (the bedrock floor,
	 * which no strike takes away, whatever its plan asks), or minY itself in a world one block high.
	 */
	public static int floorKept(int minY, int maxY) {
		return maxY > minY ? minY + 1 : minY;
	}

	/** The highest y of that part. */
	public static int clampHigh(int y0, int y1, int minY, int maxY) {
		return Math.min(y1, maxY);
	}

	/** The last y of the section holding y, capped at `y1`. */
	public static int sectionEnd(int y, int y1) {
		return Math.min(y1, (y | 15));
	}

	/** Whether blocks y0..=y1 of column (x, z) are in a player's body (feet at fx, fy, fz) or the block over their head. */
	public static boolean inPlayer(int x, int z, int y0, int y1, double fx, double fy, double fz) {
		int feet = (int) Math.floor(fy);
		return over(x, fx) && over(z, fz) && y1 >= feet && y0 <= feet + 2;
	}

	/**
	 * [clear_to_air] Where a run of blocks y0..=y1 of column (x, z) that fills a player is air instead: the blocks of each player's body
	 * and the one over their head that lie in the run (a player is x, y, z of {@code feet}, three numbers each; a NaN x is no one: a
	 * spectator), the ranges that touch put together. {a0, b0, a1, b1, ...} in rising order, empty where no one is in the run.
	 */
	public static int[] airSpans(int x, int z, int y0, int y1, double[] feet) {
		int n = 0;
		int[] found = new int[feet.length / 3 * 2];
		for (int k = 0; k + 2 < feet.length; k += 3) {
			if (!Double.isNaN(feet[k]) && inPlayer(x, z, y0, y1, feet[k], feet[k + 1], feet[k + 2])) {
				int at = (int) Math.floor(feet[k + 1]);
				found[n++] = Math.max(y0, at);
				found[n++] = Math.min(y1, at + 2);
			}
		}
		// (sorted by their first block, then the ones that touch or overlap as one)
		int count = n / 2;
		for (int i = 1; i < count; i++) {
			int a = found[2 * i], b = found[2 * i + 1], j = i - 1;
			while (j >= 0 && found[2 * j] > a) {
				found[2 * j + 2] = found[2 * j];
				found[2 * j + 3] = found[2 * j + 1];
				j--;
			}
			found[2 * j + 2] = a;
			found[2 * j + 3] = b;
		}
		int[] out = new int[n];
		int m = 0;
		for (int i = 0; i < count; i++) {
			int a = found[2 * i], b = found[2 * i + 1];
			if (m > 0 && a <= out[m - 1] + 1) {
				out[m - 1] = Math.max(out[m - 1], b);
			} else {
				out[m++] = a;
				out[m++] = b;
			}
		}
		return java.util.Arrays.copyOf(out, m);
	}

	private static boolean over(int c, double f) {
		return c < f + 0.3 && c + 1 > f - 0.3;
	}
}
