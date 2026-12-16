package dev.orbital.land;

import static dev.orbital.util.RustMath.remEuclid;

import java.util.ArrayList;
import java.util.List;

/**
 * When a blast's changes go into the world, from the middle out, a ring at a time: rod.rs's `Wave` (`at`), `Sector` and
 * `sectors`, which sixstars.rs and fold_land.rs share and nuke.rs and convergence.rs copy. Each laser's wave
 * (`rod/RdWave`, `nuke/NkWave`, `convergence/CvWave`, `sixstars/SsWave`, `fold/FdWave`) works out its own times (`at`: when the
 * wave reaches a radius, by its own pace and shock) and implements this; the rings it is cut into and the columns of each part
 * are the same code for all five. A laser's work chain makes one job a `Sector`, worked out as its time comes.
 */
public interface Wave {
	double TAU = 2.0 * Math.PI;

	/** When the wave reaches radius r (blocks from the target's middle). */
	float at(double r);

	/** How far the middle of the chunk column holding block column (x, z) is from (cx, cz). */
	static double chunkD(double cx, double cz, int x, int z) {
		double mx = (double) ((x >> 4) * 16) + 8.0, mz = (double) ((z >> 4) * 16) + 8.0;
		return Math.hypot(mx - cx, mz - cz);
	}

	/** A part of a ring: radii r0..r1 from the target's middle, its angles a0 to a0 + da. */
	record Sector(double r0, double r1, double a0, double da, double frac) {
		/** When its edits go in: that far (`frac`) between the wave reaching the ring's inner edge and its outer. */
		public float when(Wave wave) {
			float t0 = wave.at(r0), t1 = wave.at(r1);
			return t0 + (t1 - t0) * (float) frac;
		}

		public boolean holds(double dx, double dz) {
			double q = dx * dx + dz * dz;
			if (q < r0 * r0 || q >= r1 * r1) {
				return false;
			}
			return da >= TAU - 1e-9 || remEuclid(Math.atan2(dz, dx) - a0, TAU) < da;
		}

		/** The block columns whose middles lie in it, round (cx, cz), x, z, x, z, ...; and the box they lie in (x0, z0, x1, z1). */
		public Cells cells(double cx, double cz) {
			// (its box: the corners and wherever it crosses an axis)
			double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
			int n = 12;
			double dd = Math.min(da, TAU);
			for (int k = 0; k <= n; k++) {
				double a = a0 + dd * (double) k / (double) n;
				double ca = Math.cos(a), sa = Math.sin(a);
				for (int e = 0; e < 2; e++) {
					double r = e == 0 ? r0 : r1;
					double x = cx + ca * r, z = cz + sa * r;
					x0 = Math.min(x0, x);
					z0 = Math.min(z0, z);
					x1 = Math.max(x1, x);
					z1 = Math.max(z1, z);
				}
			}
			int bx0 = (int) Math.floor(x0 - 1.0), bz0 = (int) Math.floor(z0 - 1.0), bx1 = (int) Math.ceil(x1 + 1.0),
					bz1 = (int) Math.ceil(z1 + 1.0);
			Land.IntList out = new Land.IntList();
			double q0 = r0 * r0, q1 = r1 * r1;
			for (int z = bz0; z <= bz1; z++) {
				double dz = (double) z + 0.5 - cz;
				for (int x = bx0; x <= bx1; x++) {
					double dx = (double) x + 0.5 - cx;
					double q = dx * dx + dz * dz;
					if (q >= q0 && q < q1 && holds(dx, dz)) {
						out.add(x);
						out.add(z);
					}
				}
			}
			return new Cells(out.toArray(), bx0, bz0, bx1, bz1);
		}
	}

	/** A sector's columns (x, z pairs) and the box they lie in. */
	record Cells(int[] xz, int x0, int z0, int x1, int z1) {
		public int count() {
			return xz.length / 2;
		}
	}

	/**
	 * The rings from r0 to r1, `w0` wide (twice that from `wide` out: past the crater, or a star's tips), each split by angle into
	 * parts of about `item` columns and no more than `arc` blocks along (their seams turned from ring to ring).
	 */
	static List<Sector> sectors(double r0, double r1, double w0, double item, double arc, double wide) {
		List<Sector> out = new ArrayList<>();
		double r = r0;
		int k = 0;
		while (r < r1) {
			double w = r >= wide ? 2.0 * w0 : w0;
			// (no ring left thinner than half its width at the end)
			double e = r + 1.5 * w >= r1 ? r1 : r + w;
			double n = Math.max(Math.max(Math.ceil(Math.PI * (e * e - r * r) / item), Math.ceil(TAU * e / arc)), 1.0);
			double kk = (double) k * 0.618_034;
			double turn = TAU * (kk - Math.floor(kk));
			int cnt = (int) n;
			for (int j = 0; j < cnt; j++) {
				out.add(new Sector(r, e, turn + TAU * (double) j / n, n <= 1.0 ? TAU : TAU / n, (double) j / n));
			}
			r = e;
			k++;
		}
		return out;
	}
}
