package dev.orbital.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * {@link RustMath} and {@link SoundMath} give, bit for bit, what every laser's own copy of them gave (the twenty-odd `XxUtil`s and
 * the copies inside other classes, as they were on 2026-12-04), and their outputs stay held to digests.
 *
 * <p>{@code copiesAgree} looks each old copy up by name and runs it against the shared one over edge values (zeros of both signs,
 * halves, NaN, infinities, the u32 and i32 limits) and hundreds of thousands of random inputs, comparing every output's bits. It
 * was run with every copy in place before they were taken out (wave 2 of the refactor: docs/round-2026-12-04-refactor/
 * w2-helpers.md); a copy taken out since is skipped (the ones left are delegates or the package's own metered versions, and
 * still checked). {@code digests} holds each shared function's output over the same inputs to the digest it had then, so a
 * change to one fails here before parity.
 */
class RustMathTest {
	// ---- inputs (fixed: the same every run, so the digests hold) ------------------------------------------------------------------

	private static final double[] EDGE_D = {0.0, -0.0, 0.5, -0.5, 1.5, -1.5, 2.5, -2.5, 0.49999999999999994, -0.49999999999999994, 1.0,
		-1.0, 16.0, -16.0, 15.999999, 0.1, -0.1, 1e-300, -1e-300, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE,
		-Double.MAX_VALUE, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 4294967295.0, 4294967296.0, 4294967295.5,
		4294967297.0, 2147483647.0, 2147483648.0, -2147483648.0, -2147483649.0, 1e15, 4503599627370495.5, 4503599627370496.0, 343.0,
		-343.0, 1e9, -1e9, 0.75, 0.25, 3.0, -3.0, 100.0, 1e-9, Math.PI, -Math.PI};

	private static final float[] EDGE_F = {0f, -0f, 0.5f, -0.5f, 1.5f, -1.5f, 2.5f, -2.5f, 0.49999997f, -0.49999997f, 1f, -1f, 16f,
		Float.MIN_VALUE, -Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
		4294967295f, 4294967296f, 4294967040f, 2147483647f, 2147483648f, -2147483648f, 8388607.5f, 8388608f, 0.1f, 3f, -3f, 1e-30f, 1e30f};

	private static final int[] EDGE_I = {0, 1, -1, 2, 7, 15, 16, 17, 77, 255, 256, 65535, 65536, Integer.MAX_VALUE, Integer.MIN_VALUE,
		Integer.MAX_VALUE - 1, Integer.MIN_VALUE + 1, 0x7FFF_FFFF, 0x8000_0000, 0x9E37_79B9, 747_796_405, 277_803_737, -747_796_405};

	private static double[] doubles(int n, long seed) {
		Random r = new Random(seed);
		double[] out = new double[EDGE_D.length + n];
		System.arraycopy(EDGE_D, 0, out, 0, EDGE_D.length);
		for (int i = EDGE_D.length; i < out.length; i++) {
			out[i] = switch (i % 6) {
				case 0 -> Double.longBitsToDouble(r.nextLong());
				case 1 -> (r.nextDouble() - 0.5) * 2000.0;
				case 2 -> Math.floor((r.nextDouble() - 0.5) * 2000.0) + 0.5;
				case 3 -> (r.nextDouble() - 0.5) * 4.0;
				case 4 -> (r.nextDouble() - 0.5) * 2e10;
				default -> (r.nextDouble() - 0.5) * 1e6;
			};
		}
		return out;
	}

	private static float[] floats(int n, long seed) {
		Random r = new Random(seed);
		float[] out = new float[EDGE_F.length + n];
		System.arraycopy(EDGE_F, 0, out, 0, EDGE_F.length);
		for (int i = EDGE_F.length; i < out.length; i++) {
			out[i] = switch (i % 5) {
				case 0 -> Float.intBitsToFloat(r.nextInt());
				case 1 -> (r.nextFloat() - 0.5f) * 2000f;
				case 2 -> (float) Math.floor((r.nextFloat() - 0.5f) * 2000f) + 0.5f;
				case 3 -> (r.nextFloat() - 0.5f) * 1e10f;
				default -> (r.nextFloat() - 0.5f) * 4f;
			};
		}
		return out;
	}

	private static int[] ints(int n, long seed) {
		Random r = new Random(seed);
		int[] out = new int[EDGE_I.length + n];
		System.arraycopy(EDGE_I, 0, out, 0, EDGE_I.length);
		for (int i = EDGE_I.length; i < out.length; i++) {
			out[i] = i % 3 == 0 ? r.nextInt(4000) - 2000 : r.nextInt();
		}
		return out;
	}

	// ---- a function as the test sees it: its argument lists and how an output is written down ------------------------------------

	/** A call of the function under test: its arguments in, its output written as text that holds every bit. */
	interface Fn {
		Object call(Object... args) throws Throwable;
	}

	/** One shared function: the argument lists it is tried on, and its output as bit-exact text. */
	record Probe(String name, List<Object[]> inputs, Function<Object, String> out) {}

	/**
	 * An output written down to its every bit, except that every NaN counts as one: the interpreter and the JIT can quiet a NaN
	 * input's payload differently (the same code gave 7ff6... once and 7ffe... the next), and no plan writes a NaN's payload.
	 */
	private static String bitsOf(Object o) {
		if (o instanceof Double d) {
			return Long.toHexString(Double.doubleToLongBits(d));
		}
		if (o instanceof Float f) {
			return Integer.toHexString(Float.floatToIntBits(f));
		}
		if (o instanceof double[] a) {
			StringBuilder s = new StringBuilder();
			for (double v : a) {
				s.append(Long.toHexString(Double.doubleToLongBits(v))).append(',');
			}
			return s.toString();
		}
		if (o instanceof int[] a) {
			StringBuilder s = new StringBuilder();
			for (int v : a) {
				s.append(v).append(',');
			}
			return s.toString();
		}
		if (o instanceof List<?> l) {
			StringBuilder s = new StringBuilder("[");
			for (Object e : l) {
				s.append(bitsOf(e)).append(';');
			}
			return s.append(']').toString();
		}
		return String.valueOf(o);
	}

	private static List<Object[]> one(double[] a) {
		List<Object[]> l = new ArrayList<>();
		for (double v : a) {
			l.add(new Object[] {v});
		}
		return l;
	}

	private static List<Object[]> one(float[] a) {
		List<Object[]> l = new ArrayList<>();
		for (float v : a) {
			l.add(new Object[] {v});
		}
		return l;
	}

	/** Every probe, by the shared function's name as {@code copiesAgree} and {@code digests} know it. */
	private static Map<String, Probe> probes() {
		Map<String, Probe> p = new LinkedHashMap<>();
		int[] is = ints(100_000, 1);
		List<Object[]> l;

		l = new ArrayList<>();
		for (int v : is) {
			l.add(new Object[] {v});
		}
		p.put("pcg", new Probe("pcg", l, RustMathTest::bitsOf));

		l = new ArrayList<>();
		int[] a = ints(60_000, 2), b = ints(60_000, 3), c = ints(60_000, 4);
		for (int i = 0; i < a.length; i++) {
			l.add(new Object[] {a[i], b[i], c[i]});
		}
		p.put("mh", new Probe("mh", l, RustMathTest::bitsOf));

		l = new ArrayList<>();
		double[] x = doubles(60_000, 5), z = doubles(60_000, 6);
		double[] scales = {1.0, 7.0, 13.5, 24.0, 40.0, 90.0, 0.5, 300.0};
		int[] seeds = ints(60_000, 7);
		for (int i = 0; i < x.length; i++) {
			l.add(new Object[] {x[i], z[i], scales[i % scales.length], seeds[i % seeds.length]});
		}
		p.put("vnoise", new Probe("vnoise", l, RustMathTest::bitsOf));

		p.put("round", new Probe("round", one(doubles(100_000, 8)), RustMathTest::bitsOf));
		p.put("roundF", new Probe("roundF", one(floats(100_000, 9)), RustMathTest::bitsOf));
		double[] signs = doubles(100_000, 10);
		l = new ArrayList<>();
		for (double v : signs) {
			if (!Double.isNaN(v)) {
				l.add(new Object[] {v});
			}
		}
		p.put("sign", new Probe("sign", l, RustMathTest::bitsOf));

		l = new ArrayList<>();
		double[] ra = doubles(100_000, 11), rb = doubles(100_000, 12);
		double[] mods = {1.0, 16.0, 2.0 * Math.PI, Math.PI / 3.0, 0.25, 360.0, -16.0, 7.5};
		for (int i = 0; i < ra.length; i++) {
			l.add(new Object[] {ra[i], i % 4 == 0 ? rb[i] : mods[i % mods.length]});
		}
		p.put("remEuclid", new Probe("remEuclid", l, RustMathTest::bitsOf));

		List<Object[]> cl = new ArrayList<>();
		double[] cv = doubles(100_000, 13), clo = doubles(100_000, 14), chi = doubles(100_000, 15);
		double[][] bounds = {{0.0, 1.0}, {-1.0, 1.0}, {0.0, 16.0}, {-0.0, 0.0}, {0.35, 1.0}, {-5.0, 5.0}};
		for (int i = 0; i < cv.length; i++) {
			double[] bd = bounds[i % bounds.length];
			cl.add(i % 5 == 0 ? new Object[] {cv[i], clo[i], chi[i]} : new Object[] {cv[i], bd[0], bd[1]});
		}
		p.put("clamp", new Probe("clamp", cl, RustMathTest::bitsOf));
		p.put("maxMin", new Probe("maxMin", cl, RustMathTest::bitsOf));

		List<Object[]> cf = new ArrayList<>();
		float[] fv = floats(100_000, 16), flo = floats(100_000, 17), fhi = floats(100_000, 18);
		float[][] fb = {{0f, 1f}, {-1f, 1f}, {0f, 16f}, {-0f, 0f}, {0.35f, 1f}};
		for (int i = 0; i < fv.length; i++) {
			float[] bd = fb[i % fb.length];
			cf.add(i % 5 == 0 ? new Object[] {fv[i], flo[i], fhi[i]} : new Object[] {fv[i], bd[0], bd[1]});
		}
		p.put("clampF", new Probe("clampF", cf, RustMathTest::bitsOf));
		p.put("maxMinF", new Probe("maxMinF", cf, RustMathTest::bitsOf));

		l = new ArrayList<>();
		double[] sx = doubles(100_000, 19), sa = doubles(100_000, 20), sb = doubles(100_000, 21);
		double[][] edges = {{0.0, 1.0}, {0.2, 0.8}, {1.0, 0.0}, {3.0, 5.0}, {-2.0, 2.0}, {0.0, 0.0}};
		for (int i = 0; i < sx.length; i++) {
			double[] e = edges[i % edges.length];
			l.add(i % 7 == 0 ? new Object[] {sa[i], sb[i], sx[i]} : new Object[] {e[0], e[1], i % 2 == 0 ? sx[i] : sx[i] * 1e-3});
		}
		p.put("smooth", new Probe("smooth", l, RustMathTest::bitsOf));
		double[] s01 = doubles(100_000, 22);
		for (int i = 0; i < s01.length; i += 2) {
			s01[i] *= 1e-3;
		}
		p.put("smooth01", new Probe("smooth01", one(s01), RustMathTest::bitsOf));

		p.put("u32", new Probe("u32", one(floats(100_000, 23)), RustMathTest::bitsOf));
		p.put("u32d", new Probe("u32d", one(doubles(100_000, 24)), RustMathTest::bitsOf));
		p.put("bitsD", new Probe("bitsD", one(doubles(100_000, 25)), RustMathTest::bitsOf));
		l = new ArrayList<>();
		float[] fw = floats(20_000, 26);
		for (int i = 0; i + 16 <= fw.length; i += 16) {
			float[] w = new float[16];
			System.arraycopy(fw, i, w, 0, 16);
			l.add(new Object[] {w});
		}
		p.put("bitsA", new Probe("bitsA", l, RustMathTest::bitsOf));

		l = new ArrayList<>();
		double[] fd = doubles(30_000, 27);
		for (int i = 0; i < fd.length; i++) {
			l.add(new Object[] {fd[i], i % 4});
		}
		p.put("fmt", new Probe("fmt", l, RustMathTest::bitsOf));

		l = new ArrayList<>();
		int[] kx = ints(100_000, 28), kz = ints(100_000, 29);
		for (int i = 0; i < kx.length; i++) {
			l.add(new Object[] {kx[i], kz[i]});
		}
		p.put("key", new Probe("key", l, RustMathTest::bitsOf));

		Random r = new Random(30);
		List<Object[]> cells = new ArrayList<>(), rows = new ArrayList<>();
		for (int i = 0; i < 400; i++) {
			double px = Math.floor((r.nextDouble() - 0.5) * 4000.0) + (i % 3 == 0 ? 0.5 : r.nextDouble());
			double pz = Math.floor((r.nextDouble() - 0.5) * 4000.0) + (i % 3 == 0 ? 0.5 : r.nextDouble());
			double r1 = i % 10 == 0 ? 0.0 : r.nextDouble() * (i % 4 == 0 ? 300.0 : 60.0);
			double r0 = i % 2 == 0 ? 0.0 : r1 * r.nextDouble();
			cells.add(new Object[] {px, pz, r1});
			rows.add(new Object[] {px, pz, r0, r1});
		}
		p.put("pkCells", new Probe("pkCells", cells, RustMathTest::bitsOf));
		p.put("pkLoadRows", new Probe("pkLoadRows", rows, RustMathTest::bitsOf));

		// (SoundMath's)
		l = new ArrayList<>();
		double[] q = doubles(60_000, 31);
		for (int i = 0; i + 6 <= q.length; i += 6) {
			l.add(new Object[] {new double[] {q[i], q[i + 1], q[i + 2]}, new double[] {q[i + 3], q[i + 4], q[i + 5]}});
		}
		p.put("soundFrom", new Probe("soundFrom", l, RustMathTest::bitsOf));
		l = new ArrayList<>();
		double[] q2 = doubles(90_000, 32);
		for (int i = 0; i + 9 <= q2.length; i += 9) {
			double[] e = {q2[i], q2[i + 1], q2[i + 2]};
			double[] la = {q2[i + 3], q2[i + 4], q2[i + 5]};
			double[] lb = i % 18 == 0 ? la.clone() : new double[] {q2[i + 6], q2[i + 7], q2[i + 8]};
			l.add(new Object[] {e, la, lb});
		}
		p.put("soundFromLine", new Probe("soundFromLine", l, RustMathTest::bitsOf));
		l = new ArrayList<>();
		double[] bd = doubles(60_000, 33);
		float[][] bands = {{0f, 0f, 200f, 600f}, {50f, 150f, 400f, 900f}, {0f, 100f, 100f, 100f}, {300f, 200f, 50f, 40f}};
		for (int i = 0; i < bd.length; i++) {
			l.add(new Object[] {bands[i % bands.length], i % 2 == 0 ? Math.abs(bd[i]) % 1200.0 : bd[i]});
		}
		p.put("bandWeight", new Probe("bandWeight", l, RustMathTest::bitsOf));
		p.put("falloff", new Probe("falloff", one(doubles(100_000, 34)), RustMathTest::bitsOf));
		return p;
	}

	// ---- the shared ones, and every copy that was ----------------------------------------------------------------------------------

	private static Fn shared(String probe) throws NoSuchMethodException {
		return switch (probe) {
			case "pcg" -> args -> RustMath.pcg((int) args[0]);
			case "mh" -> args -> RustMath.mh((int) args[0], (int) args[1], (int) args[2]);
			case "vnoise" -> args -> RustMath.vnoise((double) args[0], (double) args[1], (double) args[2], (int) args[3]);
			case "round" -> args -> RustMath.round((double) args[0]);
			case "roundF" -> args -> RustMath.roundF((float) args[0]);
			case "sign" -> args -> RustMath.sign((double) args[0]);
			case "remEuclid" -> args -> RustMath.remEuclid((double) args[0], (double) args[1]);
			case "clamp" -> args -> RustMath.clamp((double) args[0], (double) args[1], (double) args[2]);
			case "maxMin" -> args -> RustMath.maxMin((double) args[0], (double) args[1], (double) args[2]);
			case "clampF" -> args -> RustMath.clampF((float) args[0], (float) args[1], (float) args[2]);
			case "maxMinF" -> args -> RustMath.maxMinF((float) args[0], (float) args[1], (float) args[2]);
			case "smooth" -> args -> RustMath.smooth((double) args[0], (double) args[1], (double) args[2]);
			case "smooth01" -> args -> RustMath.smooth01((double) args[0]);
			case "u32" -> args -> RustMath.u32((float) args[0]);
			case "u32d" -> args -> RustMath.u32((double) args[0]);
			case "bitsD" -> args -> RustMath.bits((double) args[0]);
			case "bitsA" -> args -> RustMath.bits((float[]) args[0]);
			case "fmt" -> args -> RustMath.fmt((double) args[0], (int) args[1]);
			case "key" -> args -> RustMath.key((int) args[0], (int) args[1]);
			case "pkCells" -> args -> RustMath.pkCells((double) args[0], (double) args[1], (double) args[2]);
			case "pkLoadRows" -> args -> RustMath.pkLoadRows((double) args[0], (double) args[1], (double) args[2], (double) args[3]);
			case "soundFrom" -> args -> SoundMath.soundFrom((double[]) args[0], (double[]) args[1]);
			case "soundFromLine" -> args -> SoundMath.soundFromLine((double[]) args[0], (double[]) args[1], (double[]) args[2]);
			case "bandWeight" -> args -> SoundMath.bandWeight((float[]) args[0], (double) args[1]);
			case "falloff" -> args -> SoundMath.falloff((double) args[0]);
			default -> throw new NoSuchMethodException(probe);
		};
	}

	private static final Class<?> D = double.class, F = float.class, I = int.class;

	/** An old copy: class, method, parameter types, and which shared function it was a copy of. */
	record Copy(String cls, String method, Class<?>[] params, String probe) {
		static Copy of(String cls, String method, String probe, Class<?>... params) {
			return new Copy("dev.orbital." + cls, method, params, probe);
		}
	}

	private static final String[] UTILS = {"carpetbomb.CpUtil", "convergence.CvUtil", "crystalbloom.CbUtil", "downfall.DfUtil", "fold.FdUtil",
		"hurricane.HuUtil", "nuke.NkUtil", "payload.PlUtil", "planetkiller.PkUtil", "rod.RdUtil", "sinkhole.ShUtil", "sixstars.SsUtil",
		"skybreak.SbUtil", "supercell.ScUtil", "supervolcano.VcUtil", "tsunami.TsUtil", "worldeater.WeUtil", "colossi.ClUtil",
		"earthquake.EqUtil"};

	/** Every copy there was on 2026-12-04 (those of the packages' Utils by name: each is looked for in every Util). */
	private static List<Copy> copies() {
		List<Copy> c = new ArrayList<>();
		for (String u : UTILS) {
			c.add(Copy.of(u, "pcg", "pcg", I));
			c.add(Copy.of(u, "mh", "mh", I, I, I));
			c.add(Copy.of(u, "vnoise", "vnoise", D, D, D, I));
			c.add(Copy.of(u, "round", "round", D));
			c.add(Copy.of(u, "sign", "sign", D));
			c.add(Copy.of(u, "remEuclid", "remEuclid", D, D));
			c.add(Copy.of(u, "fmt", "fmt", D, I));
			c.add(Copy.of(u, "key", "key", I, I));
			c.add(Copy.of(u, "pkLoadRows", "pkLoadRows", D, D, D, D));
			c.add(Copy.of(u, "u32", "u32", F));
			c.add(Copy.of(u, "u32", "u32d", D));
			c.add(Copy.of(u, "smooth", "smooth", D, D, D));
			c.add(Copy.of(u, "smooth01", "smooth01", D));
			c.add(Copy.of(u, "soundFrom", "soundFrom", double[].class, double[].class));
			c.add(Copy.of(u, "falloff", "falloff", D));
			c.add(Copy.of(u, "bits", "bitsD", D));
		}
		// (clamp: two ways of writing Rust's clamp, each kept under its own name)
		for (String u : new String[] {"colossi.ClUtil", "crystalbloom.CbUtil", "earthquake.EqUtil", "hurricane.HuUtil", "supercell.ScUtil",
			"supervolcano.VcUtil"}) {
			c.add(Copy.of(u, "clamp", "clamp", D, D, D));
		}
		for (String u : new String[] {"skybreak.SbUtil", "tsunami.TsUtil", "worldeater.WeUtil", "unloading.UlMath"}) {
			c.add(Copy.of(u, "clamp", "maxMin", D, D, D));
		}
		c.add(Copy.of("earthquake.EqUtil", "clamp", "clampF", F, F, F));
		c.add(Copy.of("colossi.ClUtil", "clampF", "clampF", F, F, F));
		c.add(Copy.of("skybreak.SbUtil", "clamp", "maxMinF", F, F, F));
		c.add(Copy.of("unloading.UlMath", "clamp", "maxMinF", F, F, F));
		c.add(Copy.of("supervolcano.VmBalls", "clamp", "maxMinF", F, F, F));
		c.add(Copy.of("earthquake.EqUtil", "round", "roundF", F));
		c.add(Copy.of("colossi.ClUtil", "roundF", "roundF", F));
		c.add(Copy.of("unloading.UlMath", "round", "roundF", F));
		c.add(Copy.of("unloading.UlMath", "round", "round", D));
		c.add(Copy.of("unloading.UlMath", "u32", "u32", F));
		c.add(Copy.of("crystalbloom.CbUtil", "smoothstep", "smooth", D, D, D));
		// (the copies inside other classes)
		c.add(Copy.of("MeteorPlan", "pcg", "pcg", I));
		c.add(Copy.of("MeteorPlan", "mh", "mh", I, I, I));
		c.add(Copy.of("MeteorPlan", "u32", "u32", F));
		c.add(Copy.of("blackhole.BhDebris", "pcg", "pcg", I));
		c.add(Copy.of("meteor.MtRocks", "pcg", "pcg", I));
		c.add(Copy.of("planetkiller.PkRim", "remEuclid", "remEuclid", D, D));
		c.add(Copy.of("unloading.UlVoid", "remEuclid", "remEuclid", D, D));
		c.add(Copy.of("worldeater.WeLandBase", "vnoise", "vnoise", D, D, D, I));
		c.add(Copy.of("worldeater.WeLandBase", "fmt", "fmt", D, I));
		c.add(Copy.of("worldeater.WeLandBase", "key", "key", I, I));
		c.add(Copy.of("worldeater.WeWorld", "key", "key", I, I));
		c.add(Copy.of("tsunami.TsLand", "key", "key", I, I));
		c.add(Copy.of("earthquake.EqLandGround", "key", "key", I, I));
		for (String g : new String[] {"carpetbomb.CpGeo", "nuke.NkGeo", "payload.PlGeo", "rod.RdGeo", "sixstars.SsGeo"}) {
			c.add(Copy.of(g, "u32", "u32", F));
		}
		for (String g : new String[] {"carpetbomb.CpGeo", "nuke.NkTable", "payload.PlTable", "rod.RdTable", "sixstars.SsGeo"}) {
			c.add(Copy.of(g, "bits", "bitsA", float[].class));
		}
		c.add(Copy.of("supervolcano.VcMount", "bits", "bitsD", D));
		for (String g : new String[] {"convergence.CvGeo", "sixstars.SsShape", "sixstars.SsGeo", "skybreak.SbMesh"}) {
			c.add(Copy.of(g, "smooth01", "smooth01", D));
		}
		c.add(Copy.of("carpetbomb.CpPlan", "soundFrom", "soundFrom", double[].class, double[].class));
		c.add(Copy.of("Plan", "falloff", "falloff", D));
		c.add(Copy.of("earthquake.EqUtil", "soundFromLine", "soundFromLine", double[].class, double[].class, double[].class));
		c.add(Copy.of("earthquake.EqUtil", "bandWeight", "bandWeight", float[].class, D));
		c.add(Copy.of("crystalbloom.CbUtil", "pkCells", "pkCells", D, D, D));
		return c;
	}

	private static Fn reflect(Copy c) {
		try {
			Class<?> k = Class.forName(c.cls(), false, RustMathTest.class.getClassLoader());
			Method m = k.getDeclaredMethod(c.method(), c.params());
			if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
				return null;
			}
			m.setAccessible(true);
			return args -> {
				try {
					return m.invoke(null, args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
			};
		} catch (ClassNotFoundException | NoSuchMethodException e) {
			return null;
		}
	}

	/** Outputs of `f` over the probe's inputs, written down (an exception is written down as its class). */
	private static List<String> run(Fn f, Probe p) {
		List<String> out = new ArrayList<>(p.inputs().size());
		for (Object[] args : p.inputs()) {
			try {
				out.add(p.out().apply(f.call(args)));
			} catch (Throwable t) {
				out.add("threw " + t.getClass().getName());
			}
		}
		return out;
	}

	@Test
	void copiesAgree() throws Exception {
		Map<String, Probe> probes = probes();
		int checked = 0, gone = 0;
		List<String> wrong = new ArrayList<>();
		List<Copy> all = copies();
		for (String probe : probes.keySet()) {
			Probe p = probes.get(probe);
			List<String> w = null;
			for (Copy c : all) {
				if (!c.probe().equals(probe)) {
					continue;
				}
				Fn f = reflect(c);
				if (f == null) {
					gone++;
					continue;
				}
				if (w == null) {
					w = run(shared(probe), p);
				}
				List<String> got = run(f, p);
				checked++;
				for (int i = 0; i < w.size(); i++) {
					if (!w.get(i).equals(got.get(i))) {
						wrong.add(c.cls() + "." + c.method() + " (as " + c.probe() + ") at " + java.util.Arrays.deepToString(p.inputs().get(i))
								+ ": " + got.get(i) + ", shared " + w.get(i));
						break;
					}
				}
			}
		}
		System.out.println("RustMathTest: " + checked + " copies checked against the shared functions, " + gone + " no longer there");
		if (!wrong.isEmpty()) {
			fail(String.join("\n", wrong));
		}
	}

	/** Pieces of `pkCells` as the Sinkhole's and the Planet Killer's copies give them (x0, z0 only; and from a point array). */
	@Test
	void cellsCopiesAgree() throws Exception {
		Probe p = probes().get("pkCells");
		Fn sh = reflect(new Copy("dev.orbital.sinkhole.ShUtil", "cells", new Class<?>[] {D, D, D}, "pkCells"));
		Fn pk = reflect(new Copy("dev.orbital.planetkiller.PkGeo", "cells", new Class<?>[] {double[].class, D}, "pkCells"));
		for (Object[] args : p.inputs()) {
			List<double[]> want = RustMath.pkCells((double) args[0], (double) args[1], (double) args[2]);
			if (sh != null) {
				@SuppressWarnings("unchecked")
				List<int[]> got = (List<int[]>) callUnchecked(sh, args);
				assertEquals(want.size(), got.size());
				for (int i = 0; i < want.size(); i++) {
					assertEquals((int) want.get(i)[0], got.get(i)[0]);
					assertEquals((int) want.get(i)[1], got.get(i)[1]);
				}
			}
			if (pk != null) {
				@SuppressWarnings("unchecked")
				List<double[]> got = (List<double[]>) callUnchecked(pk, new double[] {(double) args[0], 0.0, (double) args[1]}, args[2]);
				assertEquals(bitsOf(want), bitsOf(got));
			}
		}
	}

	private static Object callUnchecked(Fn f, Object... args) {
		try {
			return f.call(args);
		} catch (Throwable t) {
			throw new AssertionError(t);
		}
	}

	/**
	 * Each shared function's outputs over the fixed inputs, digested: the digests they had when the copies were taken out (and
	 * every copy agreed with them, {@code copiesAgree}). A failure here means a shared function no longer gives what it gave.
	 */
	@Test
	void digests() throws Exception {
		Map<String, String> want = Map.ofEntries(DIGESTS);
		Map<String, Probe> probes = probes();
		StringBuilder now = new StringBuilder();
		List<String> wrong = new ArrayList<>();
		for (var e : probes.entrySet()) {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			for (String s : run(shared(e.getKey()), e.getValue())) {
				md.update(s.getBytes(StandardCharsets.UTF_8));
				md.update((byte) '\n');
			}
			String hex = HexFormat.of().formatHex(md.digest()).substring(0, 32);
			now.append("\t\tMap.entry(\"").append(e.getKey()).append("\", \"").append(hex).append("\"),\n");
			if (!hex.equals(want.get(e.getKey()))) {
				wrong.add(e.getKey());
			}
		}
		System.out.println("RustMathTest digests:\n" + now);
		assertTrue(wrong.isEmpty(), "outputs changed: " + wrong + " (digests now:\n" + now + ")");
	}

	@SuppressWarnings("unchecked")
	private static final Map.Entry<String, String>[] DIGESTS = new Map.Entry[] {
		Map.entry("pcg", "97e8ad2eb53ea207c8eb7c0716d932ca"),
		Map.entry("mh", "bca1678e84265da4172ae275772f41b2"),
		Map.entry("vnoise", "39ced3c74c119a612c33b437b3fa1495"),
		Map.entry("round", "de36c0a0497027c7919a3a84ad4cb410"),
		Map.entry("roundF", "b227ab9c896063bbfff559dd6e578802"),
		Map.entry("sign", "04e59649193d4f96974d0426fdb160c1"),
		Map.entry("remEuclid", "04e8775ea26784ee3ec36b21ddc8b130"),
		Map.entry("clamp", "20291a44c1ab34d7704fa73f281b7e6f"),
		Map.entry("maxMin", "7f2d9e38647fec830939717f3169c9da"),
		Map.entry("clampF", "32850901c55a391e93681d4f8852752b"),
		Map.entry("maxMinF", "26575c22b176003018877cc232d6b04e"),
		Map.entry("smooth", "cbb5d32447ff1b1ea129d125e15fe2ac"),
		Map.entry("smooth01", "540077b11150050ed9767715206de8b7"),
		Map.entry("u32", "98407bace20643964980c6384bb575b0"),
		Map.entry("u32d", "3b30f38d05776dbf7d9a9b7ca139de70"),
		Map.entry("bitsD", "b1b1de1b32cf3958d26d2f463e0f433c"),
		Map.entry("bitsA", "acf8b0821ea4b8433eed8b6732a759bb"),
		Map.entry("fmt", "854cbbfd8e40ba838a800a4de442f1ca"),
		Map.entry("key", "5079b26e51314e20c597955caa05b205"),
		Map.entry("pkCells", "79966f6f82256db2ad2e0c990089564f"),
		Map.entry("pkLoadRows", "88a0e1110ca0d1bb91a656339c56c5c7"),
		Map.entry("soundFrom", "155832fd5907f402d2a6f51cb11b85c4"),
		Map.entry("soundFromLine", "9ee5858632171669379bca672341e04a"),
		Map.entry("bandWeight", "32aa824304d18d9fe9c1296f1bade018"),
		Map.entry("falloff", "a834d537b74fc0554e65286c59132c4e"),
	};
}
