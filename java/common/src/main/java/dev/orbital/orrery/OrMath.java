package dev.orbital.orrery;

/**
 * Package A's f32 sine and cosine as the Rust's {@code f32::sin} and {@code f32::cos} give them: glibc's {@code sinf} and {@code cosf}, which are
 * Arm Limited's optimized-routines (github.com/ARM-software/optimized-routines; Copyright (c) Arm Limited, MIT License): a polynomial in double after one multiply-subtract of range reduction, ported line for line from its MIT sources
 * (math/scalar/ha/sinf.c, cosf.c, math/scalar/sincosf.h, sincosf_data.c), whose constants and steps these match.
 * {@code (float) Math.sin(x)} is the correctly rounded sine and so differs from glibc's by one ulp in about 1.3 in 100 calls (glibc's own error
 * is up to 0.56 ulp); a hundred blocks away from the middle that is a few millionths of a block, which is enough to put one block of a rotated
 * island on the other side of a boundary in the stamp the Rust lays down. This is what makes Horizon's poses and the port's the same to the bit.
 *
 * <p>For {@code |x| >= 120} glibc reduces the argument with a table of 4/pi's bits ({@code reduce_large}); no angle of the Orrery's reaches
 * that (the largest is a few tens of radians), so those fall back to the correctly rounded value. The other functions the Orrery uses
 * ({@code atan2}, {@code hypot}, {@code atan}, {@code acos}) agree with glibc's in float on every input tried (two million each), {@code expf}
 * and {@code powf} differ by an ulp in about 6 in 10,000 and are used only in the middle of a flight (see {@code OrGeoTest}).
 *
 * <p>Owner: package A. Rust: {@code f32::sin}, {@code f32::cos} (optimized-routines' sinf and cosf, which glibc ships as {@code s_sinf.c}, {@code s_cosf.c}).
 */
public final class OrMath {
	private OrMath() {}

	private static final float PIO4 = 0x1.921FB6p-1f;
	private static final double HPI_INV = 0x1.45F306DC9C883p+23;
	private static final double HPI = 0x1.921FB54442D18p0;
	private static final double[] SIGN = {1.0, -1.0, -1.0, 1.0};
	/** The cosine polynomial (c0..c4) of the table's two halves: the second is the first's negated. */
	private static final double[][] C = {
		{0x1p0, -0x1.ffffffd0c621cp-2, 0x1.55553e1068f19p-5, -0x1.6c087e89a359dp-10, 0x1.99343027bf8c3p-16},
		{-0x1p0, 0x1.ffffffd0c621cp-2, -0x1.55553e1068f19p-5, 0x1.6c087e89a359dp-10, -0x1.99343027bf8c3p-16}};
	/** The sine polynomial (s1..s3). */
	private static final double S1 = -0x1.555545995a603p-3, S2 = 0x1.1107605230bc4p-7, S3 = -0x1.994eb3774cf24p-13;

	private static int abstop12(float y) {
		return (Float.floatToRawIntBits(y) >>> 20) & 0x7ff;
	}

	private static float poly(double x, double x2, int half, int n) {
		if ((n & 1) == 0) {
			double x3 = x * x2;
			double s1 = S2 + x2 * S3;
			double x7 = x3 * x2;
			double s = x + x3 * S1;
			return (float) (s + x7 * s1);
		}
		double[] c = C[half];
		double x4 = x2 * x2;
		double c2 = c[3] + x2 * c[4];
		double c1 = c[0] + x2 * c[1];
		double x6 = x2 * x4;
		double cc = c1 + x4 * c[2];
		return (float) (cc + x6 * c2);
	}

	/** The reduction by a multiple of pi/2: {x - n pi/2, n}. */
	private static double reduce(double x, int[] np) {
		double r = x * HPI_INV;
		int n = ((int) r + 0x800000) >> 24;
		np[0] = n;
		return x - n * HPI;
	}

	/** Rust's {@code f32::sin} (optimized-routines' {@code sinf}, as glibc ships it). */
	public static float sin(float y) {
		double x = y;
		if (abstop12(y) < abstop12(PIO4)) {
			if (abstop12(y) < abstop12(0x1p-12f)) {
				return y;
			}
			return poly(x, x * x, 0, 0);
		} else if (abstop12(y) < abstop12(120.0f)) {
			int[] n = new int[1];
			x = reduce(x, n);
			double s = SIGN[n[0] & 3];
			return poly(x * s, x * x, (n[0] & 2) != 0 ? 1 : 0, n[0]);
		} else if (abstop12(y) < 0x7ff) {
			return (float) Math.sin(x);
		}
		return Float.NaN;
	}

	/** Rust's {@code f32::cos} (optimized-routines' {@code cosf}, as glibc ships it). */
	public static float cos(float y) {
		double x = y;
		if (abstop12(y) < abstop12(PIO4)) {
			if (abstop12(y) < abstop12(0x1p-12f)) {
				return 1.0f;
			}
			return poly(x, x * x, 0, 1);
		} else if (abstop12(y) < abstop12(120.0f)) {
			int[] n = new int[1];
			x = reduce(x, n);
			double s = SIGN[n[0] & 3];
			return poly(x * s, x * x, (n[0] & 2) != 0 ? 1 : 0, n[0] ^ 1);
		} else if (abstop12(y) < 0x7ff) {
			return (float) Math.cos(x);
		}
		return Float.NaN;
	}
}
