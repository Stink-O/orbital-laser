package dev.orbital.orrery;

/**
 * Package B (Rust: the standard library's {@code f32} functions the machine and the wreck lean on). Rust's {@code f32::sin} and
 * {@code cos} are glibc's {@code sinf} and {@code cosf}, which package A ported ({@link OrMath}); {@code atan2}, {@code asin} and
 * {@code acos} agree with glibc's in float on every input package A tried when taken from the double function and rounded once;
 * {@code exp} and {@code powf} are glibc's table and polynomial routines, which differ from the correctly rounded value in the last
 * place for one input in a few hundred, so they are written out here as glibc does them (worked in double, rounded once). {@link #pow}
 * is {@code dev.orbital.unloading.UlMath}'s {@code powf} (held to glibc's on 200 million floats there); {@link #exp} is its sibling in
 * the same file of glibc's tables. Inputs outside the plain range (zero, negative, subnormal, infinite, NaN) go to the double
 * function, as glibc's slow paths do not matter to the machine.
 *
 * <p>All of these routines (sinf, cosf, their large-argument reduction, expf, powf) are Arm Limited's optimized-routines (github.com/ARM-software/optimized-routines; Copyright (c) Arm Limited, MIT License),
 * as glibc ships them; tables and steps as in its MIT sources (math/scalar/sincosf.h, sincosf_data.c, math/scalar/ha/expf.c,
 * powf.c, powf_log2_data.c, exp2f_data.c).
 */
final class OrMachineMath {
	private OrMachineMath() {}

	/**
	 * Rust's f32::sin: glibc's sinf, which package A ported ({@link OrMath}: the correctly rounded sine differs from it in 1.3 calls in
	 * 100). {@code OrMath} answers the arguments of 120 and more with the correctly rounded sine, where glibc reduces them with a table of
	 * 2/pi's bits; the machine's judder and its lamps' flicker reach 1,800 radians, so those arguments (positive ones: no angle of the
	 * machine's is negative that large) are reduced here as glibc does.
	 */
	static float sin(float a) {
		if (large(a)) {
			int[] n = new int[1];
			double x = reduceLarge(Float.floatToRawIntBits(a), n);
			return poly(x * SIGN[n[0] & 3], x * x, (n[0] & 2) != 0 ? 1 : 0, n[0]);
		}
		return OrMath.sin(a);
	}

	/** Rust's f32::cos (see {@link #sin}). */
	static float cos(float a) {
		if (large(a)) {
			int[] n = new int[1];
			double x = reduceLarge(Float.floatToRawIntBits(a), n);
			return poly(x * SIGN[n[0] & 3], x * x, (n[0] & 2) != 0 ? 1 : 0, n[0] ^ 1);
		}
		return OrMath.cos(a);
	}

	/** A positive finite argument glibc reduces with the table (|x| of 120 and more). */
	private static boolean large(float a) {
		int top = (Float.floatToRawIntBits(a) >>> 20) & 0x7ff;
		return a > 0.0f && top >= 0x42f && top < 0x7ff;
	}

	/** optimized-routines' {@code __inv_pio4}: 4/pi's bits, 8 new bits a 32-bit word. */
	private static final int[] INV_PIO4 = {0xa2, 0xa2f9, 0xa2f983, 0xa2f9836e, 0xf9836e4e, 0x836e4e44, 0x6e4e4415, 0x4e441529, 0x441529fc, 0x1529fc27,
			0x29fc2757, 0xfc2757d1, 0x2757d1f5, 0x57d1f534, 0xd1f534dd, 0xf534ddc0, 0x34ddc0db, 0xddc0db62, 0xc0db6295, 0xdb629599, 0x6295993c, 0x95993c43,
			0x993c4390, 0x3c439041};
	private static final double PI63 = 0x1.921FB54442D18p-62;
	private static final double[] SIGN = {1.0, -1.0, -1.0, 1.0};
	private static final double[][] C = {
		{0x1p0, -0x1.ffffffd0c621cp-2, 0x1.55553e1068f19p-5, -0x1.6c087e89a359dp-10, 0x1.99343027bf8c3p-16},
		{-0x1p0, 0x1.ffffffd0c621cp-2, -0x1.55553e1068f19p-5, 0x1.6c087e89a359dp-10, -0x1.99343027bf8c3p-16}};
	private static final double S1 = -0x1.555545995a603p-3, S2 = 0x1.1107605230bc4p-7, S3 = -0x1.994eb3774cf24p-13;

	/** optimized-routines' {@code reduce_large}: the argument's remainder after whole quarter turns (in 2 pi / 2^64 units), and the quarter turns mod 4. */
	private static double reduceLarge(int bits, int[] np) {
		int at = (bits >>> 26) & 15;
		int shift = (bits >>> 23) & 7;
		long xi = ((bits & 0xffffff) | 0x800000) & 0xFFFF_FFFFL;
		xi = (xi << shift) & 0xFFFF_FFFFL;
		long res0 = (xi * (INV_PIO4[at] & 0xFFFF_FFFFL)) & 0xFFFF_FFFFL;
		long res1 = xi * (INV_PIO4[at + 4] & 0xFFFF_FFFFL);
		long res2 = xi * (INV_PIO4[at + 8] & 0xFFFF_FFFFL);
		res0 = (res2 >>> 32) | (res0 << 32);
		res0 += res1;
		long n = (res0 + (1L << 61)) >>> 62;
		res0 -= n << 62;
		np[0] = (int) n;
		return (double) res0 * PI63;
	}

	/** optimized-routines' {@code sinf_poly}: the sine's polynomial for an even {@code n}, the cosine's for an odd one. */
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

	/** Rust's f32::atan2, asin and acos: the double function (StrictMath's, the same on every JVM) rounded once; package A held these to glibc's on two million inputs each. */
	static float atan2(float y, float x) {
		return (float) StrictMath.atan2(y, x);
	}

	static float asin(float a) {
		return (float) StrictMath.asin(a);
	}

	static float acos(float a) {
		return (float) StrictMath.acos(a);
	}

	static float sqrt(float a) {
		return (float) Math.sqrt(a);
	}

	private static final double[] LOG_INVC = {
		0x1.661ec79f8f3bep+0, 0x1.571ed4aaf883dp+0, 0x1.49539f0f010bp+0, 0x1.3c995b0b80385p+0, 0x1.30d190c8864a5p+0, 0x1.25e227b0b8eap+0,
		0x1.1bb4a4a1a343fp+0, 0x1.12358f08ae5bap+0, 0x1.0953f419900a7p+0, 0x1p+0, 0x1.e608cfd9a47acp-1, 0x1.ca4b31f026aap-1,
		0x1.b2036576afce6p-1, 0x1.9c2d163a1aa2dp-1, 0x1.886e6037841edp-1, 0x1.767dcf5534862p-1};
	private static final double[] LOG2_LOGC = {
		-0x1.efec65b963019p-2, -0x1.b0b6832d4fca4p-2, -0x1.7418b0a1fb77bp-2, -0x1.39de91a6dcf7bp-2, -0x1.01d9bf3f2b631p-2, -0x1.97c1d1b3b7afp-3,
		-0x1.2f9e393af3c9fp-3, -0x1.960cbbf788d5cp-4, -0x1.a6f9db6475fcep-5, 0x0p+0, 0x1.338ca9f24f53dp-4, 0x1.476a9543891bap-3,
		0x1.e840b4ac4e4d2p-3, 0x1.40645f0c6651cp-2, 0x1.88e9c2c1b9ff8p-2, 0x1.ce0a44eb17bccp-2};
	private static final double P_A0 = 0x1.27616c9496e0bp-2, P_A1 = -0x1.71969a075c67ap-2, P_A2 = 0x1.ec70a6ca7baddp-2,
			P_A3 = -0x1.7154748bef6c8p-1, P_A4 = 0x1.71547652ab82bp0;
	private static final int OFF = 0x3f330000;
	/** 2^(i/32)'s bits less i << 47. */
	private static final long[] EXP2 = {
		0x3ff0000000000000L, 0x3fefd9b0d3158574L, 0x3fefb5586cf9890fL, 0x3fef9301d0125b51L,
		0x3fef72b83c7d517bL, 0x3fef54873168b9aaL, 0x3fef387a6e756238L, 0x3fef1e9df51fdee1L,
		0x3fef06fe0a31b715L, 0x3feef1a7373aa9cbL, 0x3feedea64c123422L, 0x3feece086061892dL,
		0x3feebfdad5362a27L, 0x3feeb42b569d4f82L, 0x3feeab07dd485429L, 0x3feea47eb03a5585L,
		0x3feea09e667f3bcdL, 0x3fee9f75e8ec5f74L, 0x3feea11473eb0187L, 0x3feea589994cce13L,
		0x3feeace5422aa0dbL, 0x3feeb737b0cdc5e5L, 0x3feec49182a3f090L, 0x3feed503b23e255dL,
		0x3feee89f995ad3adL, 0x3feeff76f2fb5e47L, 0x3fef199bdd85529cL, 0x3fef3720dcef9069L,
		0x3fef5818dcfba487L, 0x3fef7c97337b9b5fL, 0x3fefa4afa2a490daL, 0x3fefd0765b6e4540L};
	private static final double E_C0 = 0x1.c6af84b912394p-5, E_C1 = 0x1.ebfce50fac4f3p-3, E_C2 = 0x1.62e42ff0c52d6p-1;
	private static final double E_SHIFT = 0x1.8p+52 / 32.0;
	/** expf's scaled polynomial and constants (the same coefficients, divided by 32 once, twice and three times). */
	private static final double X_INVLN2N = 0x1.71547652b82fep+0 * 32.0;
	private static final double X_SHIFT = 0x1.8p+52;
	private static final double X_C0 = 0x1.c6af84b912394p-5 / 32.0 / 32.0 / 32.0, X_C1 = 0x1.ebfce50fac4f3p-3 / 32.0 / 32.0,
			X_C2 = 0x1.62e42ff0c52d6p-1 / 32.0;

	/** Whether the float of these bits is positive, finite and normal. */
	private static boolean plain(int ix) {
		return Integer.compareUnsigned(ix - 0x00800000, 0x7f800000 - 0x00800000) < 0;
	}

	/** Rust's f32::powf (optimized-routines' powf, as glibc ships it). */
	static float pow(float x, float y) {
		int ix = Float.floatToRawIntBits(x), iy = Float.floatToRawIntBits(y);
		if (!plain(ix) || Integer.compareUnsigned(2 * iy - 1, 2 * 0x7f800000 - 1) >= 0) {
			return (float) StrictMath.pow((double) x, (double) y);
		}
		int tmp = ix - OFF;
		int i = (tmp >>> 19) & 15;
		int top = tmp & 0xff800000;
		int k = top >> 23;
		double z = (double) Float.intBitsToFloat(ix - top);
		double r = z * LOG_INVC[i] - 1.0;
		double y0 = LOG2_LOGC[i] + (double) k;
		double r2 = r * r;
		double q = P_A0 * r + P_A1;
		double p = P_A2 * r + P_A3;
		double r4 = r2 * r2;
		double w = P_A4 * r + y0;
		w = p * r2 + w;
		double logx = q * r4 + w;
		double xd = (double) y * logx;
		if (((Double.doubleToRawLongBits(xd) >>> 47) & 0xffff) >= (Double.doubleToRawLongBits(126.0) >>> 47)) {
			return (float) StrictMath.pow((double) x, (double) y);
		}
		// xd = k/32 + r, r in [-1/64, 1/64]: 2^xd = 2^(k/32) (C0 r^3 + C1 r^2 + C2 r + 1)
		double kd = xd + E_SHIFT;
		long ki = Double.doubleToRawLongBits(kd);
		kd -= E_SHIFT;
		double rr = xd - kd;
		double s = Double.longBitsToDouble(EXP2[(int) (ki & 31)] + (ki << 47));
		double zz = E_C0 * rr + E_C1;
		double v = E_C2 * rr + 1.0;
		v = zz * (rr * rr) + v;
		return (float) (v * s);
	}

	/** Rust's f32::exp (optimized-routines' expf, as glibc ships it: x N/ln 2 = k + r, 2^(k/N) from the table and a cubic in r, worked in double and rounded once). */
	static float exp(float x) {
		int ix = Float.floatToRawIntBits(x);
		int abstop = (ix >>> 20) & 0x7ff;
		if (abstop >= 0x42b) {
			// (|x| >= 88, infinite or NaN: the double function's answer, as glibc's overflow and underflow cases)
			return (float) StrictMath.exp((double) x);
		}
		double xd = (double) x;
		double z = X_INVLN2N * xd;
		double kd = z + X_SHIFT;
		long ki = Double.doubleToRawLongBits(kd);
		kd -= X_SHIFT;
		double r = z - kd;
		long t = EXP2[(int) (ki & 31)];
		t += ki << 47;
		double s = Double.longBitsToDouble(t);
		z = X_C0 * r + X_C1;
		double r2 = r * r;
		double y = X_C2 * r + 1.0;
		y = z * r2 + y;
		y = y * s;
		return (float) y;
	}
}
