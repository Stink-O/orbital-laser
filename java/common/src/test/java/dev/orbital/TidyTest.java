package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.SplittableRandom;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

/**
 * The one shared tidy (Tidy) against the copy every laser package had until 2026-12-04 (rod/RdTidy's body, kept below verbatim as
 * the reference): the same runs, palette and filters for random columns, grids and reaches. The World Eater's tidy_bare (snow left out, its meter charged) is checked against its own copy's numbers.
 */
class TidyTest {
	@Test
	void theSharedTidyIsTheOldCopy() {
		SplittableRandom rng = new SplittableRandom(5);
		for (int n = 0; n < 400; n++) {
			int x0 = rng.nextInt(-300, 300), z0 = rng.nextInt(-300, 300);
			int x1 = x0 + rng.nextInt(-2, 40), z1 = z0 + rng.nextInt(-2, 40);
			int reach = rng.nextInt(4, 48), plants = rng.nextInt(-1, 6);
			long seed = rng.nextLong();
			double pk = rng.nextDouble();
			Tidy.ColOf col = (x, z) -> {
				long h = (x * 73856093L) ^ (z * 19349663L) ^ seed;
				h ^= h >>> 29;
				h *= 0xBF58476D1CE4E5B9L;
				h ^= h >>> 32;
				double u = (h >>> 11) * 0x1.0p-53;
				return u < pk * 0.6 ? Tidy.Col.KEPT : u < pk * 0.8 ? Tidy.Col.CLEARED : u < pk ? Tidy.Col.DUG : Tidy.Col.KEPT;
			};
			Blocks want = Old.tidy(x0, z0, x1, z1, reach, plants, (x, z) -> Old.Col.values()[col.at(x, z).ordinal()]);
			Blocks got = Tidy.tidy(x0, z0, x1, z1, reach, plants, col);
			assertEquals(want.asFills(), got.asFills(), "case " + n);
			assertEquals(want.palette, got.palette, "case " + n);
			assertEquals(want.filters, got.filters, "case " + n);
			// (tidy_bare: the same without the snow's runs, and the meter charged as the World Eater's copy charges it)
			long[] spent = {0};
			Blocks bare = Tidy.tidy(x0, z0, x1, z1, reach, plants, false, v -> spent[0] += v, col);
			long[] want2 = {0};
			Blocks bareWant = Old.bare(x0, z0, x1, z1, reach, plants, col, v -> want2[0] += v);
			assertEquals(bareWant.asFills(), bare.asFills(), "bare case " + n);
			assertEquals(want2[0], spent[0], "bare case " + n + "'s fuel");
		}
	}

	/**
	 * The plan CPU the change could move: the shared tidy against the old copy, on the grids the lasers ask (a wave sector's 24 x 24 to a chunk row's 64 x 16, half the columns changed), median of
	 * many timed runs after a warm-up. Off unless TIDY_BENCH is set (it prints; it asserts nothing).
	 */
	@Test
	void benchmark() {
		org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("TIDY_BENCH") != null);
		int[][] sizes = {{24, 24}, {64, 16}, {40, 40}};
		for (int[] sz : sizes) {
			Tidy.ColOf col = (x, z) -> ((x * 31 + z * 17) & 3) == 0 ? Tidy.Col.DUG : ((x ^ z) & 1) == 0 ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			BiFunction<Integer, Integer, Old.Col> oldCol = (x, z) -> Old.Col.values()[col.at(x, z).ordinal()];
			long[] o = time(() -> Old.tidy(0, 0, sz[0] - 1, sz[1] - 1, 40, -1, oldCol));
			long[] n = time(() -> Tidy.tidy(0, 0, sz[0] - 1, sz[1] - 1, 40, -1, col));
			System.out.printf(java.util.Locale.ROOT, "tidy %dx%d: old copy median %.1f us (p90 %.1f), shared %.1f us (p90 %.1f)%n",
					sz[0], sz[1], o[0] / 1e3, o[1] / 1e3, n[0] / 1e3, n[1] / 1e3);
		}
	}

	private static long[] time(java.util.function.Supplier<Blocks> f) {
		long sink = 0;
		for (int i = 0; i < 3000; i++) {
			sink += f.get().runs.size();
		}
		long[] t = new long[2001];
		for (int i = 0; i < t.length; i++) {
			long a = System.nanoTime();
			sink += f.get().runs.size();
			t[i] = System.nanoTime() - a;
		}
		java.util.Arrays.sort(t);
		if (sink == 42) {
			System.out.println();
		}
		return new long[] {t[t.length / 2], t[t.length * 9 / 10]};
	}

	/** The old copy (rod/RdTidy at jf-integ 5c4b08f6), and the World Eater's tidy_bare (worldeater/WeLandBase.tidyBare) in the same terms. */
	private static final class Old {
		enum Col {
			KEPT, CLEARED, DUG
		}

		static final int BORDER = 3;
		private static final int TRUNK = 10;
		private static final String LOOSE = "#minecraft:replaceable_by_mushrooms";
		private static final String FLOWERS = "#minecraft:flowers";
		private static final String SAPLINGS = "#minecraft:saplings";
		private static final String LOGS = "#minecraft:logs";
		private static final String HANGING = "#minecraft:replaceable_by_trees";
		private static final String SNOW = "minecraft:snow";


		/** `tidy(x0, z0, x1, z1, reach, plants, col)`, snow included. */
		static Blocks tidy(int x0, int z0, int x1, int z1, int reach, int plants, BiFunction<Integer, Integer, Col> col) {
			int b = BORDER;
			Blocks out = new Blocks();
			if (x1 < x0 || z1 < z0) {
				return out;
			}
			int w = x1 - x0 + 1 + 2 * b, h = z1 - z0 + 1 + 2 * b;
			Col[] grid = new Col[w * h];
			boolean any = false;
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					Col c = col.apply(x0 - b + i, z0 - b + j);
					any |= c != Col.KEPT;
					grid[j * w + i] = c;
				}
			}
			if (!any) {
				return out;
			}
			// (whether a changed column lies within the border: along each row, then down each column)
			boolean[] rows = new boolean[w * h];
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					boolean hit = false;
					for (int k = Math.max(i - b, 0); k <= Math.min(i + b, w - 1) && !hit; k++) {
						hit = grid[j * w + k] != Col.KEPT;
					}
					rows[j * w + i] = hit;
				}
			}
			for (int j = b; j < h - b; j++) {
				for (int i = b; i < w - b; i++) {
					int x = x0 + (i - b), z = z0 + (j - b);
					switch (grid[j * w + i]) {
						case CLEARED -> {
						}
						case DUG -> {
							out.put(x, z, 0, reach, "minecraft:air", LOOSE, true);
							out.put(x, z, 0, reach + 1, "minecraft:air", SNOW, true);
							for (String only : new String[] {FLOWERS, SAPLINGS}) {
								out.put(x, z, 0, plants, "minecraft:air", only, true);
							}
							out.put(x, z, -TRUNK, -1, "minecraft:air", LOGS, true);
						}
						case KEPT -> {
							boolean near = false;
							for (int k = j - b; k <= j + b && !near; k++) {
								near = rows[k * w + i];
							}
							if (near) {
								out.put(x, z, 2, reach, "minecraft:air", HANGING, true);
								out.put(x, z, 2, reach + 1, "minecraft:air", SNOW, true);
							}
						}
					}
				}
			}
			return out;
		}

		static Blocks bare(int x0, int z0, int x1, int z1, int reach, int plants, Tidy.ColOf col, java.util.function.LongConsumer meter) {
			int b = BORDER;
			Blocks out = new Blocks();
			if (x1 < x0 || z1 < z0) {
				return out;
			}
			int w = x1 - x0 + 1 + 2 * b, h = z1 - z0 + 1 + 2 * b;
			meter.accept(250L * w * h);
			Tidy.Col[] grid = new Tidy.Col[w * h];
			boolean any = false;
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					Tidy.Col c = col.at(x0 - b + i, z0 - b + j);
					any |= c != Tidy.Col.KEPT;
					grid[j * w + i] = c;
				}
			}
			if (!any) {
				return out;
			}
			boolean[] rows = new boolean[w * h];
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					boolean hit = false;
					for (int k = Math.max(i - b, 0); k <= Math.min(i + b, w - 1) && !hit; k++) {
						hit = grid[j * w + k] != Tidy.Col.KEPT;
					}
					rows[j * w + i] = hit;
				}
			}
			for (int j = b; j < h - b; j++) {
				for (int i = b; i < w - b; i++) {
					int x = x0 + (i - b), z = z0 + (j - b);
					switch (grid[j * w + i]) {
						case CLEARED -> {
						}
						case DUG -> {
							put(out, meter, x, z, 0, reach, LOOSE);
							for (String only : new String[] {FLOWERS, SAPLINGS}) {
								put(out, meter, x, z, 0, plants, only);
							}
							put(out, meter, x, z, -TRUNK, -1, LOGS);
						}
						case KEPT -> {
							boolean near = false;
							for (int k = j - b; k <= j + b && !near; k++) {
								near = rows[k * w + i];
							}
							if (near) {
								put(out, meter, x, z, 2, reach, HANGING);
							}
						}
					}
				}
			}
			return out;
		}

		private static void put(Blocks b, java.util.function.LongConsumer meter, int x, int z, int y0, int y1, String only) {
			meter.accept(60L + 8L * b.palette.size());
			b.put(x, z, y0, y1, "minecraft:air", only, true);
		}
	}
}
