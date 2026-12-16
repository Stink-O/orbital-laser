package dev.orbital.unloading;

import static dev.orbital.unloading.UlGeo.UL_FAR0;
import static dev.orbital.unloading.UlGeo.UL_LEN;
import static dev.orbital.unloading.UlGeo.UL_RAG;
import static dev.orbital.unloading.UlGeo.UL_RC;
import static dev.orbital.unloading.UlGeo.UL_RELOAD;
import static dev.orbital.unloading.UlGeo.UL_T0;
import static dev.orbital.unloading.UlGeo.UL_T1;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The Unloading's schedule and plan (strike/unloading.rs's tests), and the pass's constants against the Java's. */
class UlScheduleTest {
	private static String pass() throws Exception {
		return Files.readString(Path.of("common/src/client/resources/assets/orbitallaser/shaders/post/unloading.fsh"), StandardCharsets.UTF_8);
	}

	/** A float constant of the generated pass (the converter keeps the WGSL's names, a `_` added to one ending in a digit). */
	private static float num(String src, String name) {
		Matcher m = Pattern.compile("const float " + name + "_? = ([-0-9.e]+);").matcher(src);
		assertTrue(m.find(), name + " in the pass");
		return Float.parseFloat(m.group(1));
	}

	private static long unum(String src, String name) {
		Matcher m = Pattern.compile("const u?int " + name + "_? = ([0-9]+)u?;").matcher(src);
		assertTrue(m.find(), name + " in the pass");
		return Long.parseLong(m.group(1));
	}

	/** The pass's clock, sizes, table layout and anchor words are the Java's (the Rust's ul_pass_in_step, ul_land_in_step, ul_anchor_in_step, ul_the_wall_of_light_is_the_pass_s). */
	@Test
	void thePassIsInStep() throws Exception {
		String src = pass();
		Object[][] f = {{"UL_SCAN", UlGeo.UL_SCAN}, {"UL_GIVE", UlGeo.UL_GIVE}, {"UL_G", UlGeo.UL_G}, {"UL_FALL", UlGeo.UL_FALL}, {"UL_SWEEP0", UlGeo.UL_SWEEP0},
			{"UL_FAR0", UL_FAR0}, {"UL_T0", UL_T0}, {"UL_T1", UL_T1}, {"UL_RELOAD", UL_RELOAD}, {"UL_RELOAD_LEN", UlGeo.UL_RELOAD_LEN}, {"UL_LEN", UL_LEN},
			{"UL_FIN", UlGeo.UL_FIN}, {"UL_FIN_GO", UlGeo.UL_FIN_GO}, {"UL_FIN_RUN", UlGeo.UL_FIN_RUN}, {"UL_BACK0", UlGeo.UL_BACK0},
			{"UL_BACK_MID", UlGeo.UL_BACK_MID}, {"UL_BACK_GAP", UlGeo.UL_BACK_GAP}, {"UL_BACK_D", UlGeo.UL_BACK_D}, {"UL_BACK_LAND", UlGeo.UL_BACK_LAND},
			{"UL_RC", UL_RC}, {"UL_DF", UlGeo.UL_DF}, {"UL_RAG", UL_RAG}, {"UL_P", UlGeo.UL_P}, {"UL_SWP_A", UlSounds.SWP_A}, {"UL_SWP_K", UlSounds.SWP_K},
			{"ULA_EVERY", UlAnchor.ULA_EVERY * 0.05f}};
		for (Object[] c : f) {
			assertEquals((Float) c[1], num(src, (String) c[0]), (String) c[0]);
		}
		Object[][] u = {{"UL_MAGIC", UlGeo.UL_MAGIC}, {"UL_LAND", UlGeo.UL_LAND}, {"ULF_MAGIC", UlLand.ULF_MAGIC}, {"ULF_MAT", UlLand.ULF_MAT},
			{"ULF_D0", UlLand.ULF_D0}, {"ULF_DN", UlLand.ULF_DN}, {"ULF_COLS", UlLand.ULF_COLS}, {"ULF_CHUNK", UlLand.ULF_CHUNK},
			{"ULA_MAGIC", UlAnchor.ULA_MAGIC}, {"ULA_WORD", UlAnchor.ULA_WORD}};
		for (Object[] c : u) {
			assertEquals(Integer.toUnsignedLong((Integer) c[1]), unum(src, (String) c[0]), (String) c[0]);
		}
		assertEquals(UlLand.ULF_R0, (int) unum(src, "ULF_R0"));
		assertEquals(UlLand.ULF_QN, (int) unum(src, "ULF_QN"));
		assertEquals(UL_LEN, Laser.UNLOADING.length());
		assertEquals(UlAnchor.ULA_WORD + 13, UlGeo.UL_LAND, "the anchor's words end where the land's begin");
		assertEquals(0.0f, UlSounds.passAfter(0.0f));
		assertTrue(Math.abs(UlSounds.passAfter(244.0f) - 1.0f) < 0.01f && UlSounds.passAfter(5000.0f) == 2.0f);
	}

	/** The real chunks: a few hundred round the target's, never its own, the eight round the last going one at a time at the end. */
	@Test
	void theRealChunksCloseInOnTheLast() {
		for (int seed : new int[] {1, 37, 500, 997}) {
			List<UlGeo.Chunk> real = UlGeo.ulReal(seed);
			assertTrue(real.size() >= 300 && real.size() <= 460, "seed " + seed + ": " + real.size() + " real chunks");
			List<Float> ring = new ArrayList<>();
			for (UlGeo.Chunk c : real) {
				assertFalse(c.i() == 0 && c.j() == 0, "the last chunk stays");
				assertTrue(Math.hypot(c.i(), c.j()) <= UL_RC + UL_RAG && c.t() >= UL_T0 - 0.7f && c.t() <= UL_T1);
				if (Math.max(Math.abs(c.i()), Math.abs(c.j())) == 1) {
					ring.add(c.t());
				}
			}
			assertEquals(8, ring.size(), "seed " + seed + ": the eight round the last are all real");
			ring.sort(null);
			for (int k = 1; k < 8; k++) {
				assertTrue(ring.get(k) - ring.get(k - 1) > 0.25f, "one at a time");
			}
			for (UlGeo.Chunk c : real) {
				assertTrue(Math.max(Math.abs(c.i()), Math.abs(c.j())) == 1 || c.t() < ring.get(0), "the rest gone before them");
			}
			// (a chunk the player may stand on, within 104 blocks of the last, is always real)
			for (int j = -7; j <= 7; j++) {
				for (int i = -7; i <= 7; i++) {
					if (!(i == 0 && j == 0) && Math.hypot(i, j) * 16.0 <= 104.0 + 16.0) {
						assertTrue(UlGeo.ulWhen(i, j, seed).real(), "seed " + seed + ": chunk " + i + " " + j);
					}
				}
			}
		}
	}

	/** Far land goes in bigger squares, every chunk of a square at once, sooner the further out; all of it back by the end. */
	@Test
	void theFarLandGoesInSquaresAndComesBack() {
		int seed = 37;
		for (int[] c : new int[][] {{40, 3}, {-70, 22}, {16, -20}, {100, 100}, {-300, 5}}) {
			UlGeo.Tile t = UlGeo.ulTile(c[0], c[1], 0);
			assertTrue(t.l() >= 1);
			UlGeo.When w = UlGeo.ulWhen(c[0], c[1], seed);
			for (int dj = 0; dj < 1 << t.l(); dj++) {
				for (int di = 0; di < 1 << t.l(); di++) {
					UlGeo.When o = UlGeo.ulWhen((t.qi() << t.l()) + di, (t.qj() << t.l()) + dj, seed);
					assertTrue(!o.real() && o.out() == w.out() && o.back() == w.back(), "the square goes as one");
				}
			}
			assertTrue(w.out() < UL_T0 + 0.3f && w.back() > UL_RELOAD && w.back() < UL_LEN);
		}
		assertTrue(UlGeo.ulWhen(60, 0, seed).out() < UlGeo.ulWhen(30, 0, seed).out() && UlGeo.ulWhen(30, 0, seed).out() < UlGeo.ulWhen(15, 0, seed).out());
		assertTrue(UlGeo.ulWhen(400, 0, seed).out() < UL_FAR0);
	}

	/** A plan played out: every stage run when it is due (reads never answered), its events gathered. */
	private static List<Plan.Ev> played(boolean terrain) {
		List<Plan.Ev> all = new ArrayList<>(UlPlan.plan(Laser.UNLOADING, 10, 64, -3, terrain, "minecraft:overworld", 37.0f, new double[] {40.5, 65.0, 30.5}, null));
		List<Plan.Ev> out = new ArrayList<>();
		while (!all.isEmpty()) {
			int k = 0;
			for (int i = 1; i < all.size(); i++) {
				if (all.get(i).t() < all.get(k).t()) {
					k = i;
				}
			}
			Plan.Ev e = all.remove(k);
			if (e.job() != null) {
				Plan.clock = e.t();
				all.addAll(e.job().get());
			} else {
				out.add(e);
			}
		}
		Plan.clock = 0f;
		return out;
	}

	/** With the terrain on every real chunk is taken out once, whole, on its tick, the last chunk never touched, what lives on each killed with it, its chunks force-loaded and let go. With it off nothing is changed. */
	@Test
	void everyRealChunkIsTakenOutOnceAndTheLastIsLeft() {
		List<UlGeo.Chunk> real = UlGeo.ulReal(37);
		int ccx = 10 >> 4, ccz = -3 >> 4;
		Set<Long> seen = new HashSet<>();
		int edits = 0, kills = 0, adds = 0, removes = 0;
		for (Plan.Ev e : played(true)) {
			if (e.act() instanceof Plan.Edit ed) {
				edits++;
				var runs = ed.blocks().runs;
				int cx = runs.get(0).x() >> 4, cz = runs.get(0).z() >> 4;
				assertTrue(seen.add((long) cx << 32 ^ (cz & 0xFFFF_FFFFL)), "a chunk edited twice");
				assertFalse(cx == ccx && cz == ccz, "the last chunk is left");
				assertEquals(256, runs.size());
				for (var r : runs) {
					assertTrue(r.x() >> 4 == cx && r.z() >> 4 == cz && r.y() == -63 && r.y() + r.height() - 1 == 319);
				}
				assertEquals("minecraft:air", ed.blocks().palette.get(0));
				float t = 0f;
				for (UlGeo.Chunk c : real) {
					if (c.i() + ccx == cx && c.j() + ccz == cz) {
						t = c.t();
					}
				}
				assertTrue(Math.abs(e.t() - t) < 0.051f, "a chunk due " + e.t() + ", the pass switches it off at " + t);
			} else if (e.cmd() != null && e.cmd().startsWith("kill @e[type=!minecraft:player,x=")) {
				kills++;
			} else if (e.cmd() != null && e.cmd().startsWith("forceload add")) {
				adds++;
				String[] n = e.cmd().split(" ");
				int x0 = Integer.parseInt(n[2]), z0 = Integer.parseInt(n[3]), x1 = Integer.parseInt(n[4]), z1 = Integer.parseInt(n[5]);
				assertTrue(((x1 - x0 + 1) / 16) * ((z1 - z0 + 1) / 16) <= 256, e.cmd());
			} else if (e.act() instanceof Plan.Spare sp && sp.cmd().startsWith("forceload remove")) {
				removes++;
			}
		}
		assertEquals(real.size(), edits);
		assertEquals(real.size(), kills);
		assertTrue(adds > 0 && adds == removes);
		for (Plan.Ev e : played(false)) {
			assertFalse(e.act() instanceof Plan.Edit || e.act() instanceof Plan.Spare, "terrain off: light and sound only");
			assertTrue(e.cmd() == null || e.cmd().startsWith("playsound ") || e.cmd().startsWith("@shake "), "terrain off: " + e.cmd());
		}
	}

	/** Far land is gone from the picture a moment after its time and back by the reload; real chunks and the last are never far land. */
	@Test
	void farLandIsGoneForOneStandingOnIt() {
		UlGeo g = new UlGeo(0, 63, 0, 7.0f, -1);
		double x = 40.0 * 16.0 + 8.0, z = 8.0;
		UlGeo.When w = UlGeo.ulWhen(40, 0, 7);
		assertTrue(!w.real() && !g.farGone(x, z, w.out()) && g.farGone(x, z, w.out() + 2.0));
		assertTrue(g.farGone(x, z, UL_RELOAD) && !g.farGone(x, z, w.back()) && !g.gone(x, z, 20.0));
		assertTrue(!g.farGone(8.0, 8.0, 20.0) && !g.farGone(24.0, 8.0, 30.0));
		assertNotEquals(0.0, g.until());
	}

	private static double[] place(int w) {
		return new double[] {(double) (short) w / 16.0, (double) (short) (w >>> 16) / 16.0};
	}

	/** The anchor never jumps while anything is dodged, whatever the player does (the Rust's ul_anchor_never_jumps). */
	@Test
	void theAnchorNeverJumps() {
		UlAnchor a = new UlAnchor(10, -3);
		double[] p = {3.0, 66.62, 5.0};
		double[] before = null, beforeAhead = null;
		double onWas = 0, lowest = 1.0;
		for (int tick = 0; tick < 2400; tick++) {
			double t = tick * 0.05;
			if (tick <= 199) {
				p[0] += 4.3 * 0.05;
			} else if (tick >= 400 && tick <= 699) {
				p[0] += 5.6 * 0.05 * Math.cos(t * 0.7);
				p[2] += 5.6 * 0.05 * Math.sin(t * 0.7);
			} else if (tick >= 700 && tick <= 899) {
				p[2] -= 10.9 * 0.05;
			} else if (tick >= 900 && tick <= 1199) {
				p[0] += tick % 2 == 0 ? 0.9 : -0.9;
			} else if (tick >= 1200 && tick <= 1246) {
				p[0] -= 3.2;
			}
			int[] w = a.tick(tick, p);
			assertEquals(UlAnchor.ULA_MAGIC, w[0] & ~255);
			assertEquals(tick / UlAnchor.ULA_EVERY, w[1]);
			double on = (w[0] & 255) / 255.0;
			double[] at = place(w[3]), ahead = place(w[4]);
			if (before != null) {
				double moved = Math.hypot(at[0] - before[0], at[1] - before[1]);
				assertTrue(moved <= UlAnchor.ULA_TOP * 0.05 + 0.13 || (on == 0.0 && onWas < 0.02), "tick " + tick + ": the anchor moved " + moved);
				assertTrue(Math.abs(on - onWas) < 0.14, "tick " + tick + ": the dodge went from " + onWas + " to " + on);
			}
			assertTrue(Math.hypot(ahead[0] - at[0], ahead[1] - at[1]) <= UlAnchor.ULA_TOP_SPEED * 3.0 + 0.2);
			if (beforeAhead != null) {
				double moved = Math.hypot(ahead[0] - beforeAhead[0], ahead[1] - beforeAhead[1]);
				assertTrue(moved <= UlAnchor.ULA_AHEAD_TOP * 0.05 + 0.13 || on == 0.0, "tick " + tick + ": where they are heading moved " + moved);
			}
			beforeAhead = ahead;
			if (tick % UlAnchor.ULA_EVERY == 0) {
				assertEquals(w[4], w[5 + (tick / UlAnchor.ULA_EVERY) % 8], "the place kept at tick " + tick);
			}
			if (tick >= 1200 && tick < 1300) {
				lowest = Math.min(lowest, on);
			}
			if (tick == 399 || tick == 2399) {
				double x = p[0] - (10 >> 4) * 16, z = p[2] - (-3 >> 4) * 16;
				assertTrue(Math.hypot(at[0] - x, at[1] - z) < 0.3 && on == 1.0, "tick " + tick);
				assertTrue(Math.hypot(ahead[0] - at[0], ahead[1] - at[1]) < 0.3, "one who stands is going nowhere");
				assertTrue(Math.abs(Float.intBitsToFloat(w[2]) - p[1]) < 0.05);
			}
			if (tick == 199) {
				double x = p[0] - (10 >> 4) * 16;
				assertTrue(x - at[0] < 5.5 && x - at[0] > 2.0 && ahead[0] > x, "a walker is " + (x - at[0]) + " ahead of it");
			}
			before = at;
			onWas = on;
		}
		assertEquals(0.0, lowest, "carried far off, the dodge is let go before the anchor is put where they are");
	}
}
