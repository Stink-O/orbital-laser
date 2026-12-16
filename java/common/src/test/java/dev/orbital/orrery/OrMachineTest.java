package dev.orbital.orrery;

import static dev.orbital.orrery.OrMachine.ARM_PARTS;
import static dev.orbital.orrery.OrMachine.DRIVE;
import static dev.orbital.orrery.OrMachine.G_ARM;
import static dev.orbital.orrery.OrMachine.G_CROWN;
import static dev.orbital.orrery.OrMachine.G_HUB;
import static dev.orbital.orrery.OrMachine.G_SEC;
import static dev.orbital.orrery.OrMachine.G_SECT;
import static dev.orbital.orrery.OrMachine.GRIP_UP;
import static dev.orbital.orrery.OrMachine.GROUPS;
import static dev.orbital.orrery.OrMachine.COG_UNDER;
import static dev.orbital.orrery.OrMachine.REST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The machine's own properties (or_machine.rs's unit tests, ported): what the golden dumps cannot say, because they hold only 16 moments.
 * Over the whole of the strike, on flat land as the strike leaves it once surveyed, for a strike with nobody riding, with the player riding an
 * outer island, an inner one and the middle one, and with the terrain left alone: the shadows' solids sit where the boxes are drawn; the boxes
 * and groups are as many as the engine takes; every pose is finite and a unit turn; each claw holds its island; the middle island, its cradle
 * and the top cog are one piece while the cog is on; the bones stay whole; nothing jumps from one frame to the next, and what first appears is
 * under the ground; the sun's cage is left empty; the rider's eye is never inside the machine; the events and sparks are sound; everything is
 * still by the time the wreck is laid; the wreck fits the chunks held loaded. {@code OrMachineGoldenTest} holds the machine to the Rust's
 * floats at the 16 moments; these hold it between them.
 */
class OrMachineTest {
	private static OrGeo geo(int seed, int ride, boolean terrain) {
		int[] block = {0, 64, 0};
		double[] me = {900.5, 65.0, 900.5};
		if (ride >= 0) {
			float[] s = OrGeo.of(block, me, seed, terrain).seeds[ride];
			me = new double[] {(double) s[0] + 0.5, 66.0, (double) s[1] + 0.5};
		}
		OrGeo g = OrGeo.of(block, me, seed, terrain);
		assertEquals(terrain ? ride : -1, g.rider, "seed " + seed);
		java.util.Arrays.fill(g.base, -10.0f);
		float[] grounds = new float[OrGeo.OR_N];
		for (int i = 0; i < 7; i++) {
			grounds[i] = g.base[i] - 9.0f;
		}
		g.landings(grounds);
		return g;
	}

	private static List<OrGeo> cases() {
		return List.of(geo(1, -1, true), geo(7, 9, true), geo(3, 2, true), geo(5, 0, true), geo(11, -1, false), geo(4242, -1, true));
	}

	private static OrMachine.Xf poseOf(float[] p, int group) {
		int at = group * 8;
		float[] q = {p[at + 3], p[at + 4], p[at + 5], p[at + 6]};
		return q[0] == 0.0f && q[1] == 0.0f && q[2] == 0.0f && q[3] == 0.0f ? null : new OrMachine.Xf(new float[] {p[at], p[at + 1], p[at + 2]}, q);
	}

	private static float dist(float[] a, float[] b) {
		float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	private static float[] sub(float[] a, float[] b) {
		return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	private static float[] add(float[] a, float[] b) {
		return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
	}

	private static float dot(float[] a, float[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	private static float[] v(float x, float y, float z) {
		return new float[] {x, y, z};
	}

	private static void close(float[] a, float[] b, String what, float t) {
		assertTrue(dist(a, b) < 2e-3f, what + " at " + t + ": " + java.util.Arrays.toString(a) + " against " + java.util.Arrays.toString(b));
	}

	/** The shadows' rods and wheels sit where the boxes are drawn: the spindle's sections, each arm's two bones (the snapped and torn ones too), the great gears (sheared, falling and rolling), at times through all of it. */
	@Test
	void theShadowsSolidsAgreeWithTheBoxesPoses() {
		for (OrGeo g : cases()) {
			for (float t : new float[] {0.5f, 1.5f, 3.0f, 8.0f, 14.0f, 20.0f, 24.5f, 27.0f, 28.0f, 28.7f, 29.3f, 30.5f, 31.7f, 32.6f, 33.5f, 34.5f, 36.0f, 37.5f}) {
				List<OrMachine.Rod> rods = new ArrayList<>();
				List<OrMachine.Disc> discs = new ArrayList<>();
				OrMachine.solids(g, t, rods, discs);
				if (!g.terrain || t < OrGeo.OR_T_WAKE) {
					assertTrue(rods.isEmpty() && discs.isEmpty(), "nothing with the terrain off or before the machine wakes");
					continue;
				}
				float[] p = OrMachine.poses(g, t);
				for (int k = 0; k < 5; k++) {
					OrMachine.Xf x = poseOf(p, G_SEC + k);
					assertTrue(x != null, "a section");
					OrMachine.Rod r = rods.get(k);
					close(v((r.a()[0] + r.b()[0]) * 0.5f, (r.a()[1] + r.b()[1]) * 0.5f, (r.a()[2] + r.b()[2]) * 0.5f), x.p, "section's middle", t);
					float[] up = OrQuat.rot(x.q, v(0, 1, 0));
					assertTrue(dot(sub(r.b(), r.a()), up) > 0.9f * dist(r.a(), r.b()), "section " + k + " runs along its up at " + t);
				}
				int at = 5;
				for (int i = 1; i < OrGeo.OR_N; i++) {
					int first = G_ARM + (i - 1) * ARM_PARTS;
					OrMachine.Xf sh = poseOf(p, first);
					if (sh == null) {
						continue;
					}
					close(rods.get(at).a(), sh.p, "shoulder", t);
					close(rods.get(at).b(), poseOf(p, first + 1).p, "elbow", t);
					close(rods.get(at + 1).a(), poseOf(p, first + 2).p, "fore's end", t);
					close(rods.get(at + 1).b(), poseOf(p, first + 3).p, "wrist", t);
					at += 2;
				}
				assertEquals(at, rods.size(), "a rod for every arm that is drawn, and none for one that is not (t " + t + ")");
				assertEquals(4, discs.size());
				for (int k = 0; k < 4; k++) {
					OrMachine.Disc d = discs.get(k);
					OrMachine.Xf hub = poseOf(p, G_HUB + k);
					assertTrue(hub != null, "a hub");
					close(d.c(), hub.p, "gear's middle", t);
					close(d.axis(), OrQuat.rot(hub.q, v(0, 1, 0)), "gear's axis", t);
					OrMachine.Xf leaf = poseOf(p, G_SECT + OrMachine.leafFirst(k));
					assertTrue(leaf != null, "a leaf");
					float[] out = sub(leaf.p, hub.p);
					float n = dist(out, v(0, 0, 0));
					assertTrue(dot(out, d.x()) / n > 0.999f, "gear " + k + "'s leaf lies along its zero bearing at " + t);
					assertTrue(d.rim() >= d.hub() && d.inner() >= d.hub() && d.rim() >= d.inner(), "gear " + k + " at " + t);
				}
				// (and the words say the same)
				int[] w = OrMachine.solidWords(g, t);
				assertEquals(OrWords.MC_LEN, w.length);
				assertEquals(Math.min(rods.size(), OrWords.MC_RODS), (int) Float.intBitsToFloat(w[0]));
				assertEquals(4, (int) Float.intBitsToFloat(w[1]));
				assertEquals(rods.get(0).a()[0], Float.intBitsToFloat(w[4]));
			}
		}
	}

	@Test
	void countsAndGroups() {
		for (OrGeo g : cases()) {
			float[] b = OrMachine.boxes(g);
			float[] p = OrMachine.poses(g, 20.0f);
			assertEquals(0, b.length % 8);
			int n = b.length / 8, groups = p.length / 8;
			assertTrue(n <= 2500, n + " boxes");
			assertTrue(groups <= OrRender.MAX_GROUPS && groups == GROUPS);
			boolean[] used = new boolean[groups];
			for (int k = 0; k < b.length; k += 8) {
				for (int m = 0; m < 8; m++) {
					assertTrue(Float.isFinite(b[k + m]));
				}
				assertTrue(b[k + 3] > 0.0f && b[k + 4] > 0.0f && b[k + 5] > 0.0f, "half sizes of box " + k / 8);
				assertTrue((int) b[k + 6] < OrMachine.PALETTE.size());
				assertTrue((int) b[k + 7] < groups);
				used[(int) b[k + 7]] = true;
			}
			for (int grp = 0; grp < groups; grp++) {
				assertTrue(used[grp], "a group with no boxes: " + grp);
			}
			System.out.println("machine: " + n + " boxes, " + groups + " groups (rider " + g.rider + ", terrain " + g.terrain + ")");
		}
	}

	@Test
	void posesAreFiniteAndUnit() {
		for (OrGeo g : cases()) {
			for (int k = 0; k <= 520; k++) {
				float t = k * 0.1f;
				float[] p = OrMachine.poses(g, t);
				for (int n = 0; n < GROUPS; n++) {
					int at = n * 8;
					for (int m = 0; m < 8; m++) {
						assertTrue(Float.isFinite(p[at + m]), "t " + t + " group " + n);
					}
					float q = p[at + 3] * p[at + 3] + p[at + 4] * p[at + 4] + p[at + 5] * p[at + 5] + p[at + 6] * p[at + 6];
					assertTrue(q == 0.0f || Math.abs(q - 1.0f) < 0.01f, "t " + t + " group " + n + ": turn " + q);
					assertTrue(p[at + 7] >= 0.0f && p[at + 7] < 4.0f);
					assertTrue(Math.abs(p[at]) < 200.0f && Math.abs(p[at + 2]) < 200.0f && p[at + 1] > -200.0f && p[at + 1] < 180.0f, "t " + t + " group " + n);
				}
			}
		}
	}

	@Test
	void clawsHoldTheirIslands() {
		for (OrGeo g : cases()) {
			for (int i = 1; i < OrGeo.OR_N; i++) {
				float t = g.lift[i] + 1.0f;
				while (t < g.fall[i] - 0.5f) {
					float[] p = OrMachine.poses(g, t);
					// (an arm left out of a rider's view holds on unseen)
					OrMachine.Xf palm = poseOf(p, G_ARM + (i - 1) * ARM_PARTS + 4);
					if (palm != null) {
						float[] tip = palm.at(v(0, GRIP_UP, 0));
						float[] want = g.apply(i, t, add(OrMachine.gripHome(g, i), v(0, GRIP_UP, 0)));
						assertTrue(dist(tip, want) < 3.0f, "island " + i + " at " + t + ": " + java.util.Arrays.toString(tip) + " for " + java.util.Arrays.toString(want));
					}
					t += 0.13f;
				}
			}
		}
	}

	/**
	 * The middle island, its cradle and the top cog are one piece while the cog is on: turned alike, the cog right under the cradle; and
	 * the island comes down square, as it was cut.
	 */
	@Test
	void theMiddleIslandTurnsWithTheTopCog() {
		// (two turns as one, whichever sign the quaternion has)
		for (OrGeo g : cases()) {
			float t = g.lift[0] + 0.2f;
			while (t < OrGeo.OR_GEAR_SHEAR[DRIVE] - 0.95f) {
				float[] p = OrMachine.poses(g, t);
				OrMachine.Xf crown = poseOf(p, G_CROWN), cog = poseOf(p, G_HUB + DRIVE);
				OrGeo.Pose isle = g.pose(0, t);
				assertTrue(Math.abs(dot4(crown.q, cog.q)) > 0.99999f, "cog against cradle at " + t);
				assertTrue(Math.abs(dot4(isle.q(), cog.q)) > 0.9999f, "cog against island at " + t);
				assertTrue(dist(cog.p, crown.at(v(0, -COG_UNDER, 0))) < 0.01f, "cog out from under the cradle at " + t);
				assertTrue(Math.abs(isle.c()[0]) < 1.0f && Math.abs(isle.c()[2]) < 1.0f, "off the spindle at " + t + ": " + java.util.Arrays.toString(isle.c()));
				assertTrue(OrQuat.rot(isle.q(), v(0, 1, 0))[1] > 0.999f, "not flat at " + t);
				t += 0.07f;
			}
			for (float at : new float[] {OrGeo.OR_T_CORE - 0.05f, OrGeo.OR_T_CORE}) {
				assertTrue(Math.abs(dot4(g.pose(0, at).q(), OrQuat.id())) > 0.9999f, "not square as it is let go: " + java.util.Arrays.toString(g.pose(0, at).q()));
			}
		}
		// (still while it is in its socket; no jump in its turning or in its speed, and at rest at the end)
		assertEquals(0.0f, OrMachine.driveTurn(OrMachine.DRIVE_FROM));
		float tau = (float) (2.0 * Math.PI);
		float step = 1.0f / 60.0f;
		float t = 1.0f, was = OrMachine.driveTurn(1.0f), speed = 0.0f, fastest = 0.0f, jerk = 0.0f;
		while (t < OrGeo.OR_T_CORE) {
			t += step;
			float now = OrMachine.driveTurn(t);
			float vel = (now - was) / step;
			fastest = Math.max(fastest, Math.abs(vel));
			jerk = Math.max(jerk, Math.abs(vel - speed));
			was = now;
			speed = vel;
		}
		System.out.println("drive: fastest " + fastest + " rad/s, sharpest change " + jerk + " rad/s a frame, left at " + was / tau + " turns");
		assertTrue(Math.abs(speed) < 0.01f, "still turning as it falls: " + speed);
		assertTrue(Math.abs(was / tau - Math.round(was / tau)) < 1e-3f);
		assertTrue(fastest < 2.5f && jerk < 0.35f);
	}

	private static float dot4(float[] a, float[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
	}

	/** The two halves of each bone overlap, the forearm ends at the claw and the upper arm at the elbow. */
	@Test
	void bonesStayWhole() {
		for (OrGeo g : cases()) {
			for (int k = 0; k < 400; k++) {
				float t = 1.0f + k * 0.1f;
				OrMachine.Frame f = new OrMachine.Frame(g, t);
				for (int i = 1; i < OrGeo.OR_N; i++) {
					OrMachine.ArmDef d = OrMachine.armDef(g, i);
					OrMachine.Arm a = OrMachine.armState(f, i);
					assertTrue(d.sleeve + d.rod >= a.len + 4.0f, "arm " + i + " at " + t + ": " + a.len + " against " + d.sleeve + " + " + d.rod);
					float up = dist(a.shoulder, a.elbow), fore = dist(a.fore.p, a.wrist);
					assertTrue(Math.abs(up - a.len) < 2.0f, "arm " + i + " at " + t + ": upper " + up + " of " + a.len);
					assertTrue(Math.abs(fore - a.len) < 2.0f, "arm " + i + " at " + t + ": fore " + fore + " of " + a.len);
				}
			}
		}
	}

	/** Nothing jumps from one frame to the next, and what first appears is under the ground. */
	@Test
	void nothingPops() {
		for (OrGeo g : cases()) {
			float[] b = OrMachine.boxes(g);
			float[] first = OrMachine.poses(g, OrGeo.OR_T_WAKE);
			for (int k = 0; k < b.length; k += 8) {
				OrMachine.Xf x = poseOf(first, (int) b[k + 7]);
				assertTrue(x != null, "a group not shown as the machine wakes");
				float[] c = x.at(v(b[k], b[k + 1], b[k + 2]));
				assertTrue(c[1] < -1.5f, "group " + (int) b[k + 7] + " shows as it wakes: " + java.util.Arrays.toString(c));
			}
			float[] was = first;
			float step = 1.0f / 60.0f;
			float worstD = 0.0f, worstT = 0.0f, worstDot = 1.0f, worstDotT = 0.0f;
			int worstN = 0, worstDotN = 0;
			float t = OrGeo.OR_T_WAKE + step;
			while (t < 42.0f) {
				float[] now = OrMachine.poses(g, t);
				for (int n = 0; n < GROUPS; n++) {
					OrMachine.Xf a = poseOf(was, n), c = poseOf(now, n);
					if (a == null || c == null) {
						continue;
					}
					float d = dist(a.p, c.p);
					if (d > worstD) {
						worstD = d;
						worstT = t;
						worstN = n;
					}
					float dt = Math.abs(dot4(a.q, c.q));
					if (dt < worstDot) {
						worstDot = dt;
						worstDotT = t;
						worstDotN = n;
					}
				}
				was = now;
				t += step;
			}
			float turn = 2.0f * (float) Math.acos(Math.min(worstDot, 1.0f));
			System.out.println("rider " + g.rider + ": fastest " + worstD + " blocks a frame (t " + worstT + ", group " + worstN + "), sharpest turn " + turn + " rad (t "
					+ worstDotT + ", group " + worstDotN + ")");
			assertTrue(worstD < 4.5f, "a jump of " + worstD + " at " + worstT + " of group " + worstN);
			assertTrue(turn < 0.7f, "a flip at " + worstDotT + " of group " + worstDotN);
		}
	}

	/** How near a box of the machine comes to a point (0 inside it). */
	private static float outside(OrMachine.Xf x, float[] box, int at, float[] point) {
		float[] c = x.at(v(box[at], box[at + 1], box[at + 2]));
		float[] local = OrQuat.rot(OrQuat.conj(x.q), sub(point, c));
		float d2 = 0.0f;
		for (int n = 0; n < 3; n++) {
			float e = Math.max(Math.abs(local[n]) - box[at + 3 + n], 0.0f);
			d2 += e * e;
		}
		return (float) Math.sqrt(d2);
	}

	/** The sun's cage is left empty: nothing within 8 of the sun while the machine stands whole. */
	@Test
	void theSunHasItsRoom() {
		for (OrGeo g : new OrGeo[] {geo(1, -1, true), geo(7, 9, true)}) {
			float[] b = OrMachine.boxes(g);
			float[] sun = v(0, 70, 0);
			for (float t = 11.8f; t < 29.0f; t += 0.37f) {
				float[] p = OrMachine.poses(g, t);
				for (int k = 0; k < b.length; k += 8) {
					OrMachine.Xf x = poseOf(p, (int) b[k + 7]);
					float d = outside(x, b, k, sun);
					assertTrue(d >= 7.5f, "group " + (int) b[k + 7] + " is " + d + " from the sun at " + t);
				}
			}
		}
	}

	/** How near the machine comes to the eye of a player riding island i (standing near its middle), and what and when: {distance, t, group}. */
	private static float[] nearestToRider(int seed, int i) {
		OrGeo g = geo(seed, i, true);
		float[] b = OrMachine.boxes(g);
		float[] eye0 = v(g.seeds[i][0], 2.6f, g.seeds[i][1]);
		float[] worst = {Float.MAX_VALUE, 0.0f, 0.0f};
		for (float t = OrGeo.OR_T_WAKE; t < OrGeo.OR_T_SWAP; t += 0.05f) {
			float[] eye = g.apply(i, t, eye0);
			float[] p = OrMachine.poses(g, t);
			for (int k = 0; k < b.length; k += 8) {
				OrMachine.Xf x = poseOf(p, (int) b[k + 7]);
				if (x == null) {
					continue;
				}
				float d = outside(x, b, k, eye);
				if (d < worst[0]) {
					worst = new float[] {d, t, b[k + 7]};
				}
			}
		}
		return worst;
	}

	@Test
	void theRidersEyeStaysClear() {
		List<String> bad = new ArrayList<>();
		for (int[] c : new int[][] {{7, 9}, {3, 2}, {5, 0}, {1, 7}, {2, 12}, {4, 5}, {6, 15}, {8, 17}, {9, 1}, {10, 0}}) {
			float[] w = nearestToRider(c[0], c[1]);
			System.out.println("riding " + c[1] + " (seed " + c[0] + "): nearest " + w[0] + " blocks, group " + (int) w[2] + " at " + w[1]);
			if (w[0] < 1.0f) {
				bad.add(c[0] + "/" + c[1] + ": " + w[0] + " at " + w[1] + " group " + (int) w[2]);
			}
		}
		assertTrue(bad.isEmpty(), bad.toString());
	}

	@Test
	void eventsAndSparks() {
		for (OrGeo g : cases()) {
			List<OrMachine.Event> e = OrMachine.events(g);
			for (int n = 1; n < e.size(); n++) {
				assertTrue(e.get(n - 1).t() <= e.get(n).t(), "in order");
			}
			for (OrMachine.Event ev : e) {
				assertTrue(Float.isFinite(ev.t()) && ev.t() > 1.0f && ev.t() < 40.0f && ev.kind() >= 0 && ev.kind() <= 6, "event " + ev);
				for (float c : ev.at()) {
					assertTrue(Float.isFinite(c));
				}
			}
			for (int kind = 0; kind <= 6; kind++) {
				final int want = kind;
				assertTrue(e.stream().anyMatch(ev -> ev.kind() == want), "no event of kind " + kind);
			}
			int most = 0;
			for (int k = 0; k < 520; k++) {
				List<float[]> s = OrMachine.sparks(g, k * 0.1f);
				assertTrue(s.size() <= OrWords.SPARKS_MAX);
				for (float[] sp : s) {
					for (float c : sp) {
						assertTrue(Float.isFinite(c));
					}
					assertTrue(sp[3] > 0.0f && sp[3] <= 1.0f);
				}
				for (int n = 1; n < s.size(); n++) {
					assertTrue(s.get(n - 1)[3] >= s.get(n)[3], "the hardest first");
				}
				most = Math.max(most, s.size());
			}
			assertTrue(most >= 8, "at most " + most + " sparks at once");
		}
	}

	@Test
	void everythingComesToRestBeforeTheSwap() {
		for (OrGeo g : cases()) {
			float[] a = OrMachine.poses(g, REST - 0.05f), b = OrMachine.poses(g, REST + 3.0f);
			for (int n = 0; n < GROUPS; n++) {
				OrMachine.Xf x = poseOf(a, n), y = poseOf(b, n);
				if (x == null || y == null) {
					continue;
				}
				assertTrue(dist(x.p, y.p) < 1.0f, "group " + n + " still moving: " + java.util.Arrays.toString(x.p) + " " + java.util.Arrays.toString(y.p));
			}
		}
	}

	/** The wreck: the machine as it lies, as real blocks, within the chunks the strike keeps loaded. */
	@Test
	void theWreck() {
		for (OrGeo g : cases()) {
			int parts = 8;
			int runs = 0;
			long blocks = 0;
			int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
			for (int part = 0; part < parts; part++) {
				Blocks b = OrMachine.wreck(g, part, parts);
				assertTrue(b.clearOfPlayer, "the wreck never goes in where the player is");
				runs += b.runs.size();
				for (Blocks.Run r : b.runs) {
					blocks += r.height();
					int top = r.y() + r.height() - 1;
					lo = new int[] {Math.min(lo[0], r.x()), Math.min(lo[1], r.y()), Math.min(lo[2], r.z())};
					hi = new int[] {Math.max(hi[0], r.x()), Math.max(hi[1], top), Math.max(hi[2], r.z())};
				}
			}
			System.out.println("rider " + g.rider + ": wreck " + runs + " runs, " + blocks + " blocks (with overlaps), from " + java.util.Arrays.toString(lo) + " to "
					+ java.util.Arrays.toString(hi));
			assertTrue(blocks > 8_000);
			int[] o = g.origin;
			assertTrue(lo[0] - o[0] >= -130 && lo[2] - o[2] >= -130 && hi[0] - o[0] <= 130 && hi[2] - o[2] <= 130, "past the chunks held loaded");
		}
	}

	/** A gear lodged in the wreck is the machine's own pose at rest, to the bit, and its cut and its laying are the same runs. */
	@Test
	void aLodgedGearIsTheMachineAtRest() {
		for (OrGeo g : cases()) {
			float[] at = OrMachine.poses(g, REST);
			for (int k = 0; k < OrMachine.GEAR_COUNT; k++) {
				OrMachine.Lodged l = OrMachine.lodged(g, k);
				float[] mine = l.poses(0.0f, 0.0f, 0.0f);
				int groups = 1 + OrMachine.leafFirst(k + 1) - OrMachine.leafFirst(k);
				List<Integer> ids = new ArrayList<>(List.of(G_HUB + k));
				for (int n = OrMachine.leafFirst(k); n < OrMachine.leafFirst(k + 1); n++) {
					ids.add(G_SECT + n);
				}
				assertEquals(groups, ids.size());
				for (int grp : ids) {
					for (int m = 0; m < 7; m++) {
						assertEquals(Float.floatToRawIntBits(at[grp * 8 + m]), Float.floatToRawIntBits(mine[grp * 8 + m]), "gear " + k + " group " + grp + " float " + m);
					}
				}
				assertTrue(l.boxes.length > 0 && l.boxes.length % 8 == 0);
				assertEquals((float) (2.0 * Math.PI) / (float) ((OrMachine.leafFirst(k + 1) - OrMachine.leafFirst(k)) * teethOf(k)), l.pitch(), "a tooth's pitch");
				Blocks out = l.blocks(g.origin, 0.0f, true), in = l.blocks(g.origin, 0.0f, false);
				assertFalse(out.isEmpty());
				assertEquals(out.runs.size(), in.runs.size(), "the same runs cut and laid");
				for (int n = 0; n < out.runs.size(); n++) {
					Blocks.Run a = out.runs.get(n), b = in.runs.get(n);
					assertEquals(a.x(), b.x());
					assertEquals(a.z(), b.z());
					assertEquals(a.y(), b.y());
					assertEquals(a.height(), b.height());
					assertEquals("minecraft:air", out.palette.get(a.block()));
					assertEquals(out.filters.get(a.only()), in.palette.get(b.block()), "a run cuts what the other lays");
					assertEquals("minecraft:air", in.filters.get(b.only()));
				}
			}
		}
	}

	private static int teethOf(int k) {
		return new int[] {4, 4, 5, 3}[k];
	}
}
