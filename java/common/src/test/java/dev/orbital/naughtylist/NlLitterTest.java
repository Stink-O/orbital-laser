package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class NlLitterTest {
	private final NlGeo geo = new NlGeo(0.41f, new double[] {30, 1, 240}, null);

	@Test
	void everyPieceComesToRestExactlyWhereItsBlocksAreLaid() {
		NlLitter l = new NlLitter(geo);
		float[] rest = new float[120];
		java.util.Arrays.fill(rest, 3f);
		double[] at = {0, 1e7, 0};
		for (NlDebris.Piece p : l.pieces) {
			float[] a = l.pose(p.t1() - 1e-5, rest, new boolean[120], at, false, GLOW)[p.index() & 1];
			int o = (p.index() >> 1) * 8;
			Quaternionf q = new Quaternionf(a[o + 3], a[o + 4], a[o + 5], a[o + 6]);
			for (NlModel.Vox v : p.model().voxels) {
				Vector3f d = q.transform(new Vector3f(v.x(), (float) (v.y() + 0.5 - p.model().middle), v.z())).add(a[o], a[o + 1], a[o + 2]);
				int[] w = p.laid(v.x(), v.y(), v.z());
				assertEquals(p.x1() + w[0], d.x, 0.01, p.toString());
				assertEquals(3 + w[1] + 0.5, d.y, 0.01, p.kind() + " lies " + p.lies());
				assertEquals(p.z1() + w[2], d.z, 0.01);
			}
		}
	}

	/** With real blocks to come (the terrain is on) nothing moves once it lies, to the strike's end: past the render distance the drawn ones are all there is. */
	@Test
	void whatLiesStaysWhereItLies() {
		NlLitter l = new NlLitter(geo);
		float[] rest = new float[120];
		double[] at = {0, 5, 240};
		float[][] first = l.pose(NlClock.LEN - 6, rest, new boolean[120], at, false, GLOW).clone();
		first[0] = first[0].clone();
		first[1] = first[1].clone();
		float[][] end = l.pose(NlClock.LEN, rest, new boolean[120], at, false, GLOW);
		int n = 0;
		for (NlDebris.Piece p : l.pieces) {
			if (p.t1() > NlClock.LEN - 6) {
				continue;
			}
			n++;
			for (int k = 0; k < 7; k++) {
				assertEquals(first[p.index() & 1][(p.index() >> 1) * 8 + k], end[p.index() & 1][(p.index() >> 1) * 8 + k], 1e-4, p.toString());
			}
		}
		assertTrue(n > 60, "pieces " + n);
	}

	private static final NlLitter.Last GLOW = (glow, x, y, z) -> (float) glow;

	@Test
	void nothingJumpsAndItAllFits() {
		NlLitter l = new NlLitter(geo);
		NlCast c = new NlCast(new NlMotion(geo));
		assertEquals(0, c.rig().fights(), "two faces of one group in one plane");
		for (int k = 0; k < 2; k++) {
			assertTrue(l.rig(k).boxes().length / 8 <= 4096, "litter boxes " + l.rig(k).boxes().length / 8);
		}
		assertTrue(c.rig().boxes().length / 8 <= 4096 && c.rig().groups() <= 512 && c.rig().palette().size() <= 256);
		float[] small = l.small((x, z) -> 0, c.motion, new float[10]);
		assertTrue(small.length / 14 <= 65_536);
		for (float v : small) {
			assertTrue(Float.isFinite(v));
		}
		float[] rest = new float[120];
		float[] last = null, lastC = null;
		java.util.TreeMap<String, String> bad = new java.util.TreeMap<>();
		for (double t = 0; t < NlClock.LEN; t += 1 / 240.0) {
			float[][] both = l.pose(t, rest, new boolean[120], new double[] {0, 5, 240}, true, GLOW);
			float[] a = java.util.Arrays.copyOf(both[0], both[0].length + both[1].length);
			System.arraycopy(both[1], 0, a, both[0].length, both[1].length);
			float[] b = c.pose(t, new float[10]).clone();
			for (int k = 0; k < 2; k++) {
				float[] n = k == 0 ? a : b, w = k == 0 ? last : lastC;
				for (int g = 0; w != null && g < n.length; g += 8) {
					if (n[g + 6] == 0 && n[g + 3] == 0 && n[g + 4] == 0 && n[g + 5] == 0 || w[g + 3] == 0 && w[g + 4] == 0 && w[g + 5] == 0 && w[g + 6] == 0) {
						continue;
					}
					double d = Math.sqrt(Math.pow(n[g] - w[g], 2) + Math.pow(n[g + 1] - w[g + 1], 2) + Math.pow(n[g + 2] - w[g + 2], 2));
					double dot = Math.abs(n[g + 3] * w[g + 3] + n[g + 4] * w[g + 4] + n[g + 5] * w[g + 5] + n[g + 6] * w[g + 6]);
					// (the team comes in from two thousand blocks off: as far as its way goes in the time, and no more)
					if (!(d < Math.max(2.1, k == 0 ? 0 : 1.1 * (geo.lenAt(t) - geo.lenAt(t - 1 / 240.0)) + 0.3) && dot > 0.94)) {
						bad.putIfAbsent((k == 0 ? "litter " : "cast ") + g / 8, String.format("%.3f s: %.2f blocks, dot %.3f", t, d, dot));
					}
				}
			}
			last = a;
			lastC = b;
		}
		assertTrue(bad.isEmpty(), bad.toString());
	}

	/** The sleigh keeps its beats, runs without surges, and what he throws leaves his hand as fast as the hand was going. */
	@Test
	void theFlightIsEvenAndNothingSticksToHisHand() {
		for (double d : new double[] {60, 240, 700}) {
			NlGeo g = new NlGeo(0.41f, new double[] {0, 1, d}, null);
			for (double t : new double[] {8.5, 13.7, 18.7}) {
				double[] p = g.at(t);
				assertTrue(Math.hypot(p[0], p[2]) < 3, "off the target at " + t);
			}
			double h = 0.1;
			for (double t = 5; t < NlClock.LEN - 1; t += 0.05) {
				double a = (g.lenAt(t + h) - 2 * g.lenAt(t) + g.lenAt(t - h)) / (h * h);
				assertTrue(Math.abs(a) < 340, d + " off: a surge of " + a + " at " + t);
			}
			NlCast c = new NlCast(new NlMotion(g));
			for (int i = 0; i < NlClock.THROWS.length; i++) {
				double t = NlClock.THROWS[i][0], e = 0.004;
				double[][] p = new double[4][];
				for (int k = 0; k < 4; k++) {
					c.pose(t + (k < 2 ? k - 2 : k - 1.99) * e, new float[10]);
					p[k] = c.thrownAt(i);
				}
				double jump = 0;
				for (int k = 0; k < 3; k++) {
					jump += Math.pow((p[3][k] - p[2][k] - p[1][k] + p[0][k]) / e, 2);
				}
				assertTrue(Math.sqrt(jump) < 120, "present " + i + " changes speed by " + Math.sqrt(jump) + " as it leaves his hand");
			}
		}
	}
}
