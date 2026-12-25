package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** No two parts of the cast show faces in one plane over one place, posed as they are drawn (NlRig sees to the boxes of one part). */
class NlFightsTest {
	private record Face(int box, int group, int kind, Vector3f n, Vector3f mid, Vector3f u, Vector3f v, float hu, float hv) {}

	/** Nearer than this two faces are one to the eye, and they are parallel within this. */
	private static final double GAP = 0.012, ALONG = 0.99999;

	@Test
	void partsNeverShareAFace() {
		NlCast c = new NlCast(new NlMotion(new NlGeo(37f, new double[] {0, 0, 240}, null)));
		float[] b = c.rig().boxes();
		List<String> names = c.rig().palette();
		// (how long each pair of parts fights, over the whole strike: a pair crossing for one instant is not seen)
		Map<String, Integer> found = new LinkedHashMap<>();
		int times = 0;
		for (double t = 1; t < 43; t += 1.37, times++) {
			float[] p = c.pose(t, new float[10]);
			Map<Long, List<Face>> cells = new LinkedHashMap<>();
			for (int i = 0; i * 8 < b.length; i++) {
				int g = (int) b[i * 8 + 7], o = g * 8;
				Quaternionf q = new Quaternionf(p[o + 3], p[o + 4], p[o + 5], p[o + 6]);
				if (q.lengthSquared() < 0.5) {
					continue;
				}
				Vector3f mid = q.transform(new Vector3f(b[i * 8], b[i * 8 + 1], b[i * 8 + 2])).add(p[o], p[o + 1], p[o + 2]);
				for (int f = 0; f < 6; f++) {
					int a = f % 3, u = (a + 1) % 3, v = (a + 2) % 3;
					float s = f < 3 ? -1 : 1, h = b[i * 8 + 3 + a];
					Vector3f n = q.transform(axis(a)).mul(s);
					Face face = new Face(i, g, (int) b[i * 8 + 6], n, new Vector3f(n).mul(h).add(mid), q.transform(axis(u)), q.transform(axis(v)), b[i * 8 + 3 + u], b[i * 8 + 3 + v]);
					double off = n.dot(face.mid);
					long key = key(n, off, 0);
					for (int k = -1; k <= 1; k++) {
						for (Face e : cells.getOrDefault(key(n, off, k), List.of())) {
							if (e.group != g && e.n.dot(n) > ALONG && Math.abs(new Vector3f(e.mid).sub(face.mid).dot(n)) < GAP && over(e, face)) {
								found.merge(e.group + "/" + g + " " + names.get(e.kind) + "/" + names.get(face.kind), 1, Integer::sum);
							}
						}
					}
					cells.computeIfAbsent(key, x -> new ArrayList<>()).add(face);
				}
			}
		}
		int most = times / 3;
		found.values().removeIf(n -> n < most);
		assertTrue(found.isEmpty(), "faces that flicker (parts, blocks, how often of " + times + "): " + found);
	}

	private static Vector3f axis(int a) {
		return new Vector3f(a == 0 ? 1 : 0, a == 1 ? 1 : 0, a == 2 ? 1 : 0);
	}

	private static long key(Vector3f n, double off, int k) {
		return Math.round(off * 4) + k + 100_000L * (Math.round(n.x * 20) + 50) + 100_000_000L * (Math.round(n.y * 20) + 50) + 100_000_000_000L * (Math.round(n.z * 20) + 50);
	}

	/** Whether they share more than a sliver. */
	private static boolean over(Face a, Face b) {
		Vector3f d = new Vector3f(b.mid).sub(a.mid);
		double ru = Math.abs(b.u.dot(a.u)) * b.hu + Math.abs(b.v.dot(a.u)) * b.hv, rv = Math.abs(b.u.dot(a.v)) * b.hu + Math.abs(b.v.dot(a.v)) * b.hv;
		return a.hu + ru - Math.abs(d.dot(a.u)) > 0.05 && a.hv + rv - Math.abs(d.dot(a.v)) > 0.05;
	}
}
