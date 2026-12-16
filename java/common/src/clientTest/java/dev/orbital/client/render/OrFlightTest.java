package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * The rubble's flight ({@link OrFlight}: what a piece is packed into, and the shader's arithmetic written out) against the fork's own
 * maths, on real pieces and made-up ones. {@code tools/OrFlightDump.rs.txt} cuts {@code piece}, {@code hashes}, {@code stop} and {@code fallen}
 * verbatim out of the fork's {@code gfx/debris.rs} (its {@code orrery-engine} branch), writes {@code mod_blocks.wgsl}'s {@code vs_debris}
 * arithmetic out in f32, and runs both on 1,140 of Horizon's golden pieces (every 97th of the {@code near} case of both seeds, with their
 * real places in the list: the hash is of the place) and 1,500 made-up ones for the edges (drag 0, tiny, at the series' bound, huge; never
 * at rest; a gravity that lifts or none; rest above the start; lives of a day and of the largest float; sizes over a block; blocks that are not
 * there, NaN, infinities); {@code tools/parity/orrery-golden/rust-orrery-flight.txt.gz} has its answers, to the bit.
 *
 * <p>Held to the fork's: which pieces are left out (all of them); the twenty words of each piece (exactly, but the spin axis's two sines and
 * cosines, which come from libm in the fork and from {@code Math} here, and the rest height's root, found by bisection in doubles with
 * {@code log1p} and {@code expm1}: those to a couple of ulps, and the log says how many were exact); and, at up to seventeen ages of each
 * piece's life (before it is born, at birth, in flight, just before and after it lands, lying, in its last 0.6 s, at the end of its life, after
 * it), whether it is there and where, how big and how turned (the card's f32 against the doubles here: to 2 cm, which the arithmetic of the
 * fork's own shader allows itself, and a few millionths of a turn). Then the flight's meanings, worked by hand: what the interface says.
 */
class OrFlightTest {
	static final Path DUMP = Path.of("tools/parity/orrery-golden/rust-orrery-flight.txt.gz");

	/** One piece of the dump: its place in the list, its fourteen floats, the fork's twenty words (null: left out) and the ages it was run at. */
	record Entry(int index, float[] in, float[] words, List<Age> ages) {}

	/** A clock and what the fork's shader makes of a piece at it: null for not there, else x, y, z, half, then the rotation's nine. */
	record Age(float clock, float[] state) {}

	static float f(String hex) {
		return Float.intBitsToFloat((int) Long.parseLong(hex, 16));
	}

	static boolean[] there;

	static List<Entry> dump() throws IOException {
		List<Entry> out = new ArrayList<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(DUMP), 1 << 16), StandardCharsets.UTF_8), 1 << 16)) {
			for (String line; (line = r.readLine()) != null;) {
				String[] t = line.split(" ");
				switch (t[0]) {
					case "there" -> {
						there = new boolean[t.length - 1];
						for (int i = 1; i < t.length; i++) {
							there[i - 1] = t[i].equals("1");
						}
					}
					case "p" -> {
						float[] in = new float[14];
						for (int k = 0; k < 14; k++) {
							in[k] = f(t[2 + k]);
						}
						float[] w = null;
						if (!t[17].equals("-")) {
							w = new float[20];
							for (int k = 0; k < 20; k++) {
								w[k] = f(t[17 + k]);
							}
						}
						out.add(new Entry((int) Long.parseLong(t[1]), in, w, new ArrayList<>()));
					}
					case "s" -> {
						float[] s = null;
						if (!t[4].equals("-")) {
							s = new float[13];
							for (int k = 0; k < 13; k++) {
								s[k] = f(t[4 + k]);
							}
						}
						out.get(out.size() - 1).ages().add(new Age(f(t[2]), s));
					}
					default -> {
					}
				}
			}
		}
		return out;
	}

	/** Distance in f32 steps (huge between a sign change). */
	static long ulps(float a, float b) {
		if (a == b || (Float.isNaN(a) && Float.isNaN(b))) {
			return 0;
		}
		long x = Float.floatToIntBits(a), y = Float.floatToIntBits(b);
		if ((x < 0) != (y < 0)) {
			return Math.abs(a) < 1e-30f && Math.abs(b) < 1e-30f ? 0 : Long.MAX_VALUE;
		}
		return Math.abs((x & 0x7fffffffL) - (y & 0x7fffffffL));
	}

	@Test
	void theForkLeavesOutExactlyTheSamePieces() throws IOException {
		List<Entry> d = dump();
		assertNotNull(there);
		float[] w = new float[OrFlight.WORDS];
		int left = 0, kept = 0;
		for (Entry e : d) {
			boolean ok = OrFlight.pack(e.index(), e.in(), 0, there, w, 0);
			assertEquals(e.words() != null, ok, "piece " + e.index() + " " + java.util.Arrays.toString(e.in()));
			if (ok) {
				kept++;
			} else {
				left++;
			}
		}
		assertTrue(left > 50 && kept > 2000, left + " left out, " + kept + " kept: the dump should hold both kinds");
		System.out.printf("flight: %d pieces kept, %d left out, the same as the fork's%n", kept, left);
	}

	@Test
	void theTwentyWordsAreTheForksForEveryPiece() throws IOException {
		float[] w = new float[OrFlight.WORDS];
		int pieces = 0, exact = 0, near = 0;
		long[] worst = new long[OrFlight.WORDS];
		int[] inexact = new int[OrFlight.WORDS];
		for (Entry e : dump()) {
			if (e.words() == null) {
				continue;
			}
			pieces++;
			assertTrue(OrFlight.pack(e.index(), e.in(), 0, there, w, 0));
			boolean all = true;
			for (int k = 0; k < OrFlight.WORDS; k++) {
				long u = ulps(w[k], e.words()[k]);
				boolean libm = k == 8 || k == 10 || k == 14;
				// (the two libm words and the root: a couple of ulps; everything else is the same bits: the inputs, the splitmix hashes, a floor, a sqrt, a product)
				if (libm) {
					assertTrue(u <= 2 || Math.abs(w[k] - e.words()[k]) < 2e-7f, "piece " + e.index() + " word " + k + ": " + w[k] + " against the fork's " + e.words()[k] + " (" + u + " ulps)");
				} else {
					assertEquals(Float.floatToRawIntBits(e.words()[k]), Float.floatToRawIntBits(w[k]), "piece " + e.index() + " word " + k + ": " + w[k] + " against " + e.words()[k]);
				}
				if (u != 0) {
					inexact[k]++;
					all = false;
				}
				worst[k] = Math.max(worst[k], u);
			}
			if (all) {
				exact++;
			} else {
				near++;
			}
		}
		assertTrue(pieces > 2000);
		System.out.printf("flight: %d pieces' twenty words held to the fork's: %d exactly, %d within a couple of ulps (axis x: %d off by up to %d ulps, axis z: %d / %d, rest age: %d / %d)%n",
				pieces, exact, near, inexact[8], worst[8], inexact[10], worst[10], inexact[14], worst[14]);
	}

	@Test
	void theFlightIsTheShadersAtEveryAge() throws IOException {
		float[] w = new float[OrFlight.WORDS], at = new float[4], turned = new float[9];
		int pieces = 0, ages = 0, present = 0;
		double worstPos = 0, worstRot = 0, worstHalf = 0;
		for (Entry e : dump()) {
			if (e.words() == null) {
				continue;
			}
			assertTrue(OrFlight.pack(e.index(), e.in(), 0, there, w, 0));
			// (the fork's words are what the shader reads: held to this by the test above; the shader's arithmetic here runs on its own words)
			pieces++;
			for (Age a : e.ages()) {
				ages++;
				boolean in = OrFlight.state(e.words(), 0, a.clock(), at, turned);
				assertEquals(a.state() != null, in, "piece " + e.index() + " at clock " + a.clock());
				if (!in) {
					continue;
				}
				present++;
				for (int k = 0; k < 3; k++) {
					double err = Math.abs(at[k] - a.state()[k]);
					// (f32's own error in the card's `(t - e) / k`: scaled by how far the piece is; 2 cm and a hundred-thousandth of its place)
					assertTrue(err <= 0.02 + 1e-5 * Math.abs(a.state()[k]), "piece " + e.index() + " at " + a.clock() + ": axis " + k + " is " + at[k] + ", the fork's shader has " + a.state()[k]);
					if (Math.abs(a.state()[k]) < 1000) {
						worstPos = Math.max(worstPos, err);
					}
				}
				double eh = Math.abs(at[3] - a.state()[3]);
				assertTrue(eh <= 1e-5 + 1e-5 * a.state()[3], "piece " + e.index() + " at " + a.clock() + ": half edge " + at[3] + " against " + a.state()[3]);
				worstHalf = Math.max(worstHalf, eh);
				for (int k = 0; k < 9; k++) {
					double err = Math.abs(turned[k] - a.state()[4 + k]);
					assertTrue(err <= 5e-6, "piece " + e.index() + " at " + a.clock() + ": rotation " + k + " is " + turned[k] + ", the fork's shader has " + a.state()[4 + k]);
					worstRot = Math.max(worstRot, err);
				}
			}
		}
		assertTrue(ages > 20_000 && present > 8_000, ages + " ages, " + present + " present");
		System.out.printf("flight: %d pieces at %d ages (%d with the piece there): the worst position (within 1,000 blocks) off by %.5f blocks, a half edge by %.2e, a rotation entry by %.2e%n", pieces, ages,
				present, worstPos, worstHalf, worstRot);
	}

	// ---- the meanings, worked by hand ----

	private static float[] thrown(float vy, float gravity, float drag, float rest, float life) {
		// at the anchor's height 20, a block across, born at 1 s
		return new float[] {0f, 20f, 0f, 1f, 0f, vy, 0f, gravity, 1f, 2f, 0f, rest, life, drag};
	}

	private static float[] pack(float... p) {
		float[] w = new float[OrFlight.WORDS];
		boolean[] all = new boolean[21];
		java.util.Arrays.fill(all, true);
		assertTrue(OrFlight.pack(5, p, 0, all, w, 0));
		return w;
	}

	@Test
	void aPieceFallsAtItsGravityAndLiesOnItsRestHeight() {
		// dropped 5 blocks to where its underside (half a block under its middle) is at 14.5: at 10 a second squared that is one second
		float[] w = pack(thrown(0f, 10f, 0f, 14.5f, 8f));
		assertEquals(1f, w[14], 1e-5f, "the age it comes to rest at");
		float[] at = new float[4];
		assertTrue(OrFlight.state(w, 0, 1f + 0.5f, at, null));
		assertEquals(20f - 0.5f * 10f * 0.25f, at[1], 1e-5f, "half a second down: 1.25 blocks");
		assertTrue(OrFlight.state(w, 0, 1f + 1f, at, null));
		assertEquals(15f, at[1], 1e-4f, "its middle half a block over its rest height: the underside is on it");
		assertEquals(0.5f, at[3], 0f, "a half edge is half its size");
		for (float age : new float[] {1.0f, 2.0f, 3.5f, 7.39f}) {
			assertTrue(OrFlight.state(w, 0, 1f + age, at, null));
			assertEquals(15f, at[1], 1e-4f, "lying still at " + age + " s");
		}
		// over the last 0.6 s it shrinks onto what it lies on: its underside stays at 14.5 as its middle comes down
		for (float age : new float[] {7.5f, 7.7f, 7.9f, 7.99f}) {
			assertTrue(OrFlight.state(w, 0, 1f + age, at, null));
			float half = 0.5f * (8f - age) / 0.6f;
			assertEquals(half, at[3], 1e-5f, "shrinking at " + age);
			assertEquals(14.5f, at[1] - at[3], 1e-4f, "its underside is still on the rest height at " + age);
		}
		assertFalse(OrFlight.state(w, 0, 1f + 8f, at, null), "not there at the end of its life");
		assertFalse(OrFlight.state(w, 0, 0.999f, at, null), "nor before it is born");
		assertTrue(OrFlight.state(w, 0, 1f, at, null), "there from the moment it is born");
		assertEquals(20f, at[1], 1e-6f);
	}

	@Test
	void aThrowRisesAndComesBackToItsRest() {
		// up at 10 under 20: the top is 2.5 up at half a second; back at the start's height after a second
		float[] w = pack(thrown(10f, 20f, 0f, 19.5f, 9f));
		// the underside is at 19.5 when the middle is at 20: the start's height, after a second
		assertEquals(1f, w[14], 1e-5f);
		float[] at = new float[4];
		assertTrue(OrFlight.state(w, 0, 1.5f, at, null));
		assertEquals(22.5f, at[1], 1e-5f, "the top of the throw");
		// started under its rest height (its middle 1.6 over the start's, at 21.1 + 0.5) and thrown over it: it lands on the way down, not the way up
		float[] low = pack(thrown(10f, 20f, 0f, 21.1f, 9f));
		assertEquals(0.8f, low[14], 1e-4f);
		// never gets over it (the middle would have to reach 23): stops at the top of the throw
		float[] never = pack(thrown(10f, 20f, 0f, 22.5f, 9f));
		assertEquals(0.5f, never[14], 1e-4f);
		// no rest height: never stops, flies its whole life
		float[] free = pack(thrown(10f, 20f, 0f, -1.0e9f, 9f));
		assertEquals(Float.MAX_VALUE, free[14]);
		assertTrue(OrFlight.state(free, 0, 1f + 5f, at, null));
		assertEquals(20f + 10f * 5f - 10f * 25f, at[1], 1e-3f, "p0 + v t - g t^2 / 2 with no drag");
	}

	@Test
	void dragSlowsTheFlightAsTheInterfaceSays() {
		// p0 + v0 e + a (t - e) / k, e = (1 - exp(-k t)) / k
		float k = 0.7f, g = 20f, vy = 15f, vx = 6f;
		float[] w = pack(0f, 20f, 0f, 1f, vx, vy, 0f, g, 1f, 2f, 0f, -1.0e9f, 30f, k);
		float[] at = new float[4];
		for (float t : new float[] {0.1f, 0.5f, 1f, 3f, 8f}) {
			assertTrue(OrFlight.state(w, 0, 1f + t, at, null));
			double e = (1 - Math.exp(-k * t)) / k, f = (t - e) / k;
			assertEquals(vx * e, at[0], 1e-4, "x at " + t);
			assertEquals(20 + vy * e - g * f, at[1], 1e-3, "y at " + t);
		}
		// the series (under 0.1 of drag times time) and the closed form meet: the flight is smooth across the bound
		double[] last = null;
		for (int n = 0; n < 60; n++) {
			float t = 0.1f / 0.7f - 0.003f + n * 0.0001f;
			float[] s = new float[4];
			assertTrue(OrFlight.state(w, 0, 1f + t, s, null));
			double[] now = {s[0], s[1]};
			if (last != null) {
				assertTrue(Math.abs(now[0] - last[0]) < 0.01 && Math.abs(now[1] - last[1]) < 0.01, "a jump across the bound at " + t + ": " + java.util.Arrays.toString(last) + " to " + java.util.Arrays.toString(now));
			}
			last = now;
		}
	}

	@Test
	void theFlightOfAStoppedClockAndABackwardsOneFollows() {
		float[] w = pack(thrown(10f, 20f, 0f, -1.0e9f, 9f));
		float[] a = new float[4], b = new float[4];
		assertTrue(OrFlight.state(w, 0, 1.8f, a, null));
		assertTrue(OrFlight.state(w, 0, 2.4f, b, null));
		assertTrue(OrFlight.state(w, 0, 1.8f, b, null), "the same clock, the same place: a pure function of the clock");
		assertEquals(a[1], b[1], 0f);
		assertFalse(OrFlight.state(w, 0, 0.5f, b, null), "run backwards past its birth: it is not there");
	}

	@Test
	void aPieceSmallerThanABlockShowsAWindowOfTheTextureItsSize() {
		for (int i = 0; i < 2000; i++) {
			float size = 0.05f + (i % 50) * 0.02f;
			float[] w = new float[OrFlight.WORDS];
			boolean[] all = {true};
			assertTrue(OrFlight.pack(i * 37, new float[] {0, 0, 0, 0, 0, 0, 0, 10, size, 1, 0, -1e9f, 5, 0}, 0, all, w, 0));
			float texels = (float) Math.ceil(Math.min(size, 1f) * 16f);
			for (int k : new int[] {17, 18}) {
				// (on sixteenths: a window of `texels` of the sprite's sixteen, wherever it fits)
				assertEquals(0f, (w[k] * 16f) % 1f, 0f, "a window on texel boundaries");
				assertTrue(w[k] >= 0f && w[k] * 16f + texels <= 16.0001f, "size " + size + " window " + w[k] * 16f + " of 16, " + texels + " wide");
			}
			float len = (float) Math.sqrt(w[8] * w[8] + w[9] * w[9] + w[10] * w[10]);
			assertEquals(1f, len, 2e-6f, "the spin axis is a unit vector");
		}
		// a piece over a block shows the whole texture, repeated: its window is at the corner
		float[] big = new float[OrFlight.WORDS];
		assertTrue(OrFlight.pack(9, new float[] {0, 0, 0, 0, 0, 0, 0, 10, 2.3f, 1, 0, -1e9f, 5, 0}, 0, new boolean[] {true}, big, 0));
		assertEquals(0f, big[17], 0f);
		assertEquals(0f, big[18], 0f);
	}

	@Test
	void theRestHeightIsFoundWithinALifeOrNotAtAll() {
		// not within its life, and never without a way down
		assertEquals(-1.0, OrFlight.stop(0.0, 10.0, 0.0, -5.0, 0.9), 0.0);
		assertEquals(-1.0, OrFlight.stop(3.0, 0.0, 0.0, -5.0, 100.0), 0.0);
		assertEquals(-1.0, OrFlight.stop(3.0, -1.0, 0.0, -5.0, 100.0), 0.0);
		// the fork's own cases
		assertEquals(1.0, OrFlight.stop(10.0, 20.0, 0.0, 0.0, 9.0), 1e-4);
		assertEquals(1.0, OrFlight.stop(0.0, 10.0, 0.0, -5.0, 9.0), 1e-4);
		assertEquals(0.8, OrFlight.stop(10.0, 20.0, 0.0, 1.6, 9.0), 1e-4);
		assertEquals(0.5, OrFlight.stop(10.0, 20.0, 0.0, 3.0, 9.0), 1e-4);
		assertEquals(0.0, OrFlight.stop(-1.0, 20.0, 0.0, 3.0, 9.0), 1e-4);
		assertEquals(2.5, OrFlight.stop(-2.0, 0.0, 0.0, -5.0, 100.0), 1e-4);
		assertEquals(1.0, OrFlight.stop(0.0, 10.0, 0.0, -5.0, (double) Float.MAX_VALUE), 1e-4);
		double t = OrFlight.stop(15.0, 20.0, 0.7, -8.0, 30.0);
		assertTrue(t > 0);
		assertEquals(-8.0, OrFlight.fallen(15.0, 20.0, 0.7, t), 2e-3);
		assertTrue(OrFlight.fallen(15.0, 20.0, 0.7, t - 0.01) > -8.0);
	}

	@Test
	void theClosedFormAndItsSeriesAreTheFlightByStepping() {
		for (double drag : new double[] {0.0, 1.0e-4, 0.03, 0.0999, 0.1001, 0.8, 5.0}) {
			for (double t : new double[] {0.2, 1.0, 3.5}) {
				double steps = 200_000, dt = t / steps, y = 0, v = 12;
				for (int i = 0; i < steps; i++) {
					double next = v + (-drag * v - 20.0) * dt;
					y += 0.5 * (v + next) * dt;
					v = next;
				}
				assertEquals(y, OrFlight.fallen(12.0, 20.0, drag, t), 1e-3, "drag " + drag + " t " + t);
			}
		}
	}

	@Test
	void aSetKeepsTheTwentyWordsInTheOrderTheShaderReadsThem() {
		java.util.List<OrFaces.Block> blocks = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			blocks.add(i == 1 ? null : new OrFaces.Block(new OrFaces.Face[12], false, 0));
		}
		float[] in = new float[14 * 4];
		float[][] p = {
			{1, 2, 3, 4, 5, 6, 7, 10, 0.5f, 2, 0, 15, 8, 0.2f},
			{0, 0, 0, 0, 0, 0, 0, 10, 0.5f, 2, 1, 15, 8, 0f}, // (a block that is not there)
			{9, 8, 7, 6, 5, 4, 3, 24, 1.5f, -3, 2, -1e9f, 3, 0f},
			{Float.NaN, 0, 0, 0, 0, 0, 0, 10, 0.5f, 2, 0, 15, 8, 0f},
		};
		for (int i = 0; i < 4; i++) {
			System.arraycopy(p[i], 0, in, 14 * i, 14);
		}
		OrPieceSet set = OrPieceSet.build(blocks, in);
		assertEquals(2, set.count);
		assertEquals(2, set.dropped);
		assertEquals(4f, set.spanFrom);
		assertEquals(12f, set.spanTo, 0f);
		assertEquals(2 * OrPieceSet.TEXELS * 16, set.pieces.limit());
		java.nio.FloatBuffer fb = set.pieces.duplicate().order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
		assertEquals(1f, fb.get(0));
		assertEquals(4f, fb.get(3));
		assertEquals(10f, fb.get(7), "gravity next to the velocity");
		assertEquals(0.5f, fb.get(12), "the size starts the fourth texel");
		assertEquals(8f, fb.get(15), "and its life ends it");
		assertEquals(0.2f, fb.get(16), "the drag starts the fifth");
		assertEquals(0f, fb.get(19), "and the palette index ends it");
		assertEquals(9f, fb.get(20), "the second piece kept is the third given");
		assertEquals(2f, fb.get(39));
		assertEquals(Float.MAX_VALUE, fb.get(34), "never at rest");
		assertTrue(set.spans(5f) && set.spans(11.9f) && !set.spans(3.9f) && !set.spans(12f));
		// the palette's faces: a block each, the null block as faces that are not there
		assertEquals(3 * OrFaces.BLOCK_TEXELS * 16, set.faces.limit());
	}

	@Test
	void aSetHoldsAtMostTheEnginesPiecesAndSaysWhatItLeftOut() {
		java.util.List<OrFaces.Block> blocks = java.util.List.of(new OrFaces.Block(new OrFaces.Face[12], false, 0));
		int n = OrPieceSet.MOST + 100;
		float[] in = new float[14 * n];
		for (int i = 0; i < n; i++) {
			System.arraycopy(new float[] {i, 0, 0, i * 0.001f, 0, 0, 0, 10, 0.5f, 2, 0, 15, 8, 0f}, 0, in, 14 * i, 14);
		}
		OrPieceSet set = OrPieceSet.build(blocks, in);
		assertEquals(OrPieceSet.MOST, set.count);
		assertEquals(100, set.dropped);
	}
}
