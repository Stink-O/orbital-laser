package dev.orbital.colossi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * ClPieces against the card: clpieces-gpu.bin.gz holds what the pass's original cl_bsrc, cl_pc and cl_pc_r (naga's GLSL of colossi.wgsl,
 * drawn on the RTX 4070 SUPER by tools/clpieces_ref.py) gave for all five giants' 40 pieces at 30 clocks (every 0.1 s through the
 * bursts and the first flights, 22-23.7 s, then every 0.9 s to 34.5 s), in three tables: the one the played world's strike had (terrain on,
 * the giants on ground from 30 to 120), and two with its words changed (terrain off with the ground moved and other burst masks; the
 * crater's floor and the slam points moved). The CPU's values must be the card's to within float rounding: the card fuses some
 * multiply-adds and its sine, cosine, pow and square root are its own, so a few units in the last place, never a different hash, branch
 * or block size. Measured: the hammers and arms within 6e-5 blocks (of ~250), the pieces' sizes and ages within 2e-6; their places
 * within 0.02 blocks, the most where a piece comes down by the crater's rim (cl_dbland's pow(1 - u * u, 0.8) is steep there, so the
 * card's rounding of u moves the landing a little), and their turns within 5e-4.
 */
class ClPiecesTest {
	/** The largest difference seen for each kind of value, in blocks (or units for the turn), and where. */
	private static final java.util.Map<String, double[]> WORST = new java.util.TreeMap<>();
	private static final java.util.Map<String, String> WORST_AT = new java.util.HashMap<>();

	/** cpu against the card: within tol (absolute: positions are hundreds of blocks off the target, so their rounding is too). */
	private static void near(float cpu, float gpu, double tol, String what) {
		double d = Math.abs((double) cpu - gpu);
		String kind = (what.contains("cl_bsrc") ? "cl_bsrc " : "") + what.replaceAll(" \\d$", "").replaceAll(".* ", "");
		double[] w = WORST.computeIfAbsent(kind, k -> new double[1]);
		if (d > w[0]) {
			w[0] = d;
			WORST_AT.put(kind, what + ": cpu " + cpu + " card " + gpu);
		}
		if (System.getenv("CLPIECES_SURVEY") == null) {
			assertTrue(d <= tol, what + ": cpu " + cpu + " card " + gpu + " (tolerance " + tol + ")");
		}
	}

	@Test
	void theCpusPiecesAreTheCards() throws Exception {
		byte[] all;
		try (InputStream in = ClPiecesTest.class.getResourceAsStream("clpieces-gpu.bin.gz")) {
			all = new GZIPInputStream(in).readAllBytes();
		}
		ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(0x4350_4C43, b.getInt(), "magic CLPC");
		int configs = b.getInt();
		int checked = 0, flying = 0, landed = 0, turned = 0, far = 0;
		for (int k = 0; k < configs; k++) {
			int[] w = new int[1024];
			for (int i = 0; i < 1024; i++) {
				w[i] = b.getInt();
			}
			assertEquals(ClPieces.MAGIC, w[0]);
			ClPieces.Bs[] bs = new ClPieces.Bs[ClPieces.CL_NG];
			for (int g = 0; g < ClPieces.CL_NG; g++) {
				bs[g] = ClPieces.bsrc(w, g);
				String at = "config " + k + " giant " + g + " cl_bsrc ";
				for (int j = 0; j < 9; j++) {
					near(bs[g].hr[j], b.getFloat(), 1.0e-5, at + "hr " + j);
				}
				for (int j = 0; j < 3; j++) {
					near(bs[g].hp[j], b.getFloat(), 5.0e-4, at + "hp " + j);
				}
				near(bs[g].hs, b.getFloat(), 5.0e-4, at + "hs");
				float[][][] arms = {bs[g].w, bs[g].e, bs[g].s};
				String[] names = {"w", "e", "s"};
				for (int a = 0; a < 3; a++) {
					for (int side = 0; side < 2; side++) {
						for (int j = 0; j < 3; j++) {
							near(arms[a][side][j], b.getFloat(), 5.0e-4, at + names[a] + "[" + side + "] " + j);
						}
					}
				}
			}
			// (what does not depend on the clock: e, v, L, mesh)
			float[][] fixed = new float[ClPieces.CL_NG * ClPieces.CL_DBN][6];
			for (float[] f : fixed) {
				for (int j = 0; j < 6; j++) {
					f[j] = b.getFloat();
				}
			}
			int rows = b.getInt();
			for (int y = 0; y < rows; y++) {
				float t = b.getFloat();
				for (int g = 0; g < ClPieces.CL_NG; g++) {
					float tg = t - ClPieces.tb(g);
					float gy = ClPieces.f(w, ClPieces.CL_INST + ClPieces.CL_REC * g + 5) + ClPieces.CL_BURY;
					for (int i = 0; i < ClPieces.CL_DBN; i++) {
						ClPieces.Pc pc = ClPieces.pc(w, g, i, tg, bs[g], gy);
						float[] r = ClPieces.pcR(pc);
						String at = "config " + k + " t " + t + " giant " + g + " piece " + i + " ";
						if (y == 0) {
							float[] f = fixed[ClPieces.CL_DBN * g + i];
							for (int j = 0; j < 3; j++) {
								near(pc.e[j], f[j], 1.0e-5, at + "e " + j);
							}
							assertEquals(f[3], pc.v, 0.0f, at + "v");
							near(pc.L, f[4], 1.0e-5, at + "L");
							assertEquals((int) f[5], pc.mesh, at + "mesh");
						}
						float[] pp = {b.getFloat(), b.getFloat(), b.getFloat()};
						for (int j = 0; j < 3; j++) {
							near(pc.p[j], pp[j], 0.05, at + "p " + j);
						}
						float age = b.getFloat();
						near(pc.age, age, 1.0e-5, at + "age");
						for (int j = 0; j < 3; j++) {
							near(pc.vel[j], b.getFloat(), 0.02, at + "vel " + j);
						}
						near(pc.tl, b.getFloat(), 5.0e-4, at + "tl");
						// (its turn: the card's sine and cosine of an angle up to tens of radians)
						for (int j = 0; j < 9; j++) {
							near(r[j], b.getFloat(), 2.0e-3, at + "turn " + j);
						}
						checked++;
						for (int j = 0; j < 3; j++) {
							far += Math.abs(pc.p[j] - pp[j]) > 1.0e-3 ? 1 : 0;
						}
						if (age > 0.0f && age < pc.tl) {
							flying++;
						} else if (age > pc.tl) {
							landed++;
						}
						turned += pc.an != 0.0f ? 1 : 0;
					}
				}
			}
		}
		assertEquals(3 * 30 * 200, checked);
		assertTrue(flying > 1000 && landed > 1000 && turned > 1000, "flying " + flying + " landed " + landed + " turned " + turned);
		System.out.printf("ClPieces against the card: %d pieces and clocks (%d flying, %d landed); %d of their %d coordinates off by more than 0.001 block%n",
				checked, flying, landed, far, 3 * checked);
		WORST.forEach((k, v) -> System.out.printf("  %s: largest difference %.3g (%s)%n", k, v[0], WORST_AT.get(k)));
	}

	/** The rows go where the pass reads them, past the strike's own words, which are left as they were; none before the burst. */
	@Test
	void theRowsGoPastTheTable() {
		int[] words = ClGeo.tableWords(100, 64, -40, new int[] {65, 70, 61, 66, 64});
		int n = words.length;
		int last = words[n - 1];
		int[] ch = new int[2];
		int[] out = ClPieces.write(words, 10.0f, ch);
		assertEquals(ClPieces.CL_PCS_END, out.length);
		assertEquals(last, out[n - 1]);
		for (int i = n; i < ClPieces.CL_PCS; i++) {
			assertEquals(0, out[i]);
		}
		// (before the burst only the giants' rows: no piece is read)
		assertEquals(ClPieces.CL_PCS, ch[0]);
		assertEquals(ClPieces.PC_AT, ch[1]);
		for (int i = ClPieces.PC_AT; i < ClPieces.CL_PCS_END; i++) {
			assertEquals(0, out[i]);
		}
		// (the same frame again: nothing changed)
		assertTrue(ClPieces.write(out, 10.0f, ch) == out);
		assertTrue(ch[0] >= ch[1]);
		// (at 25 s every piece, as cl_pc has it)
		ClPieces.write(out, 25.0f, ch);
		assertTrue(ch[1] == ClPieces.CL_PCS_END);
		ClPieces.Bs bs = ClPieces.bsrc(out, 3);
		ClPieces.Pc pc = ClPieces.pc(out, 3, 17, 25.0f - ClPieces.tb(3), bs, ClPieces.f(out, ClPieces.CL_INST + ClPieces.CL_REC * 3 + 5) + ClPieces.CL_BURY);
		float[] r = new float[ClPieces.PC_STRIDE];
		ClPieces.record(pc, r);
		for (int j = 0; j < ClPieces.PC_STRIDE; j++) {
			assertEquals(Float.floatToRawIntBits(r[j]), out[ClPieces.PC_AT + (ClPieces.CL_DBN * 3 + 17) * ClPieces.PC_STRIDE + j]);
		}
		// (each giant's ball holds every piece's own ball, through the strike; ball() puts the trails' bands and the puffs in the same way)
		for (float tt = 22.45f; tt < 34.0f; tt += 0.25f) {
			ClPieces.write(out, tt, ch);
			for (int g = 0; g < ClPieces.CL_NG; g++) {
				float tg = tt - ClPieces.tb(g);
				if (tg <= 0.0f) {
					continue;
				}
				int bw = ClPieces.CL_PCS + ClPieces.BS_STRIDE * g + 16;
				float[] c = ClPieces.v3(out, bw);
				float br = ClPieces.f(out, bw + 3);
				assertTrue(br >= 0.0f && br < 600.0f, "t " + tt + " giant " + g + " ball " + br);
				for (int i = 0; i < ClPieces.CL_DBN; i++) {
					int q = ClPieces.PC_AT + (ClPieces.CL_DBN * g + i) * ClPieces.PC_STRIDE;
					if (ClPieces.f(out, q + 3) <= 0.0f) {
						continue;
					}
					float dist = ClPieces.length(ClPieces.sub(ClPieces.v3(out, q), c));
					assertTrue(dist + ClPieces.f(out, q + 6) < br, "t " + tt + " giant " + g + " piece " + i + " outside its ball");
				}
			}
		}
		// (the whole table is under CL_PCS)
		assertTrue(ClData.view().length <= ClPieces.CL_PCS);
		// (no table yet: nothing written)
		int[] none = new int[100];
		assertTrue(ClPieces.write(none, 25.0f, ch) == none);
	}
}
