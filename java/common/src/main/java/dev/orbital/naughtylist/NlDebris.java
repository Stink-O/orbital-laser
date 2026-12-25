package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import java.util.ArrayList;
import java.util.List;

/**
 * The big debris of the last present: presents, candy canes, small Christmas trees and baubles, whole, thrown out of the fireball.
 * Each flies on one parabola (drawn by client/NlClient), tumbling, and comes down turned to one of its landing poses, where the
 * server lays it as the same blocks on the same tick (NlLand). The same list on both sides from the seed and the player.
 */
public final class NlDebris {
	private NlDebris() {}

	public static final double G = 26.0;

	public enum Kind { PRESENT, CANE, TREE, BAUBLE }

	/**
	 * One piece: when it leaves, from where; when and where over the ground it lands (all from the target, world axes); its landing pose:
	 * `yaw` quarter turns about y, then, when `lies`, tipped a quarter turn over x (its y along the ground); its tumble.
	 */
	public record Piece(int index, Kind kind, NlModel model, float t0, float t1, double x0, double y0, double z0, double x1, double z1, int yaw, boolean lies,
			double[] axis, double spin) {
		/** Its start velocity, for the height it comes to rest at. */
		public double[] velocity(double rest) {
			double t = t1 - t0;
			return new double[] {(x1 - x0) / t, (rest - y0) / t + G * t / 2, (z1 - z0) / t};
		}

		/**
		 * A block of its model as it lies, from the block it lands on ({@code floor} of x1, z1 as world blocks) and its resting height:
		 * {dx, dy, dz}. NlDebrisTest holds the drawn pose to it.
		 */
		public int[] laid(int x, int y, int z) {
			int a = x, b = y, c = z;
			if (lies) {
				// (tipped over x: up becomes forward; its lowest side to y = 0)
				b = -z + depth(model);
				c = y - model.tall / 2;
			}
			for (int i = 0; i < yaw; i++) {
				int n = c;
				c = -a;
				a = n;
			}
			return new int[] {a, b, c};
		}
	}

	/** How far a model reaches along z. */
	public static int depth(NlModel m) {
		int d = 0;
		for (NlModel.Vox v : m.voxels) {
			d = Math.max(d, v.z());
		}
		return d;
	}

	public static List<Piece> pieces(NlGeo g) {
		List<Piece> out = new ArrayList<>();
		int s = g.seed;
		int[] many = {46, 34, 22, 18};
		List<double[]> taken = new ArrayList<>();
		for (Kind k : Kind.values()) {
			for (int n = 0; n < many[k.ordinal()]; n++) {
				int i = out.size();
				double big = mh(i, s, 0x71);
				NlModel m = switch (k) {
					case PRESENT -> {
						int w = big < 0.3 ? 3 : big < 0.75 ? 5 : big < 0.95 ? 7 : 9;
						yield NlModel.present(w, w - (mh(i, s, 0x72) < 0.5 && w > 3 ? 1 : 0), (int) (mh(i, s, 0x73) * NlModel.wraps()));
					}
					case CANE -> NlModel.cane(9 + (int) (big * 12), 3.0 + Math.floor(big * 2.99), 1.15 + 0.45 * big, mh(i, s, 0x74) < 0.25 ? 1 : 0);
					case TREE -> NlModel.tree(9 + (int) (big * 7), s + i);
					case BAUBLE -> NlModel.bauble(1.6 + big * 1.9, (int) (mh(i, s, 0x75) * 5));
				};
				// where: clear of the crater, thinning outwards; a share of them round the player, none within 14 of them
				double x = 0, z = 0;
				boolean near = g.dist > 170 && g.dist < 700 && n % 4 == 0;
				for (int tries = 0; tries < 24; tries++) {
					double a = mh(i * 64 + tries, s, 0x76) * Math.PI * 2, u = mh(i * 64 + tries, s, 0x77);
					double r = near ? 14 + 62 * Math.sqrt(u) : NlClock.CRATER_R + 14 + 215 * u;
					x = (near ? g.me[0] : 0) + Math.cos(a) * r;
					z = (near ? g.me[2] : 0) + Math.sin(a) * r;
					boolean clear = Math.hypot(x - g.me[0], z - g.me[2]) > 14 && Math.hypot(x, z) > NlClock.CRATER_R + 12;
					for (double[] o : taken) {
						clear &= Math.hypot(x - o[0], z - o[1]) > 13;
					}
					if (clear) {
						break;
					}
				}
				taken.add(new double[] {x, z});
				double far = Math.hypot(x, z), a = Math.atan2(z, x) + 0.3 * (mh(i, s, 0x78) - 0.5), r0 = 14 + 26 * mh(i, s, 0x79);
				float t0 = NlClock.HIT + 0.12f + 0.75f * (float) mh(i, s, 0x7a);
				float t1 = t0 + 3.4f + (float) (far / 95) + 2.2f * (float) mh(i, s, 0x7b);
				double az = mh(i, s, 0x7c) * Math.PI * 2, ay = 2 * mh(i, s, 0x7d) - 1, ar = Math.sqrt(1 - ay * ay);
				boolean lies = k == Kind.CANE && mh(i, s, 0x7e) < 0.38 || k == Kind.TREE && mh(i, s, 0x7e) < 0.3;
				out.add(new Piece(i, k, m, t0, t1, Math.cos(a) * r0, 8 + 22 * mh(i, s, 0x7f), Math.sin(a) * r0, Math.floor(x) + 0.0, Math.floor(z) + 0.0,
						(int) (mh(i, s, 0x80) * 4), lies, new double[] {Math.cos(az) * ar, ay, Math.sin(az) * ar}, 2.2 + 4.2 * mh(i, s, 0x81)));
			}
		}
		return out;
	}
}
