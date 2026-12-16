package dev.orbital.orrery;

/**
 * Rust's {@code f32::powf} on Linux, which is glibc's {@code powf}, Arm Limited's optimized-routines (github.com/ARM-software/optimized-routines; Copyright (c) Arm Limited, MIT License): 2^(y log2 x), the logarithm from a table of
 * 16 and a short polynomial, the power from a table of 32 and a short polynomial, worked in double and rounded once; under one unit in the
 * last place but not correctly rounded). The double {@code Math.pow} rounded to a float differs from it in the last place for about one
 * input in 1,600, and the Orrery's rubble raises a few thousand numbers to a power: this is the algorithm itself, ported (as the
 * Unloading's {@code UlMath.pow}, whose tables and code these are, tried against glibc's on 200 million floats). Outside the
 * range the schedule uses (zero, negatives, subnormals, infinities, NaN, a power past a float's range) the double function answers.
 *
 * <p>Owner: package C (the rubble's use of it). Rust: {@code f32::powf} (optimized-routines' math/scalar/ha/powf.c, which glibc ships as {@code e_powf.c}).
 */
final class OrPow {
	private OrPow() {}

	private static final double[] LOG_INVC = {
		0x1.661ec79f8f3bep+0, 0x1.571ed4aaf883dp+0, 0x1.49539f0f010bp+0, 0x1.3c995b0b80385p+0, 0x1.30d190c8864a5p+0, 0x1.25e227b0b8eap+0,
		0x1.1bb4a4a1a343fp+0, 0x1.12358f08ae5bap+0, 0x1.0953f419900a7p+0, 0x1p+0, 0x1.e608cfd9a47acp-1, 0x1.ca4b31f026aap-1,
		0x1.b2036576afce6p-1, 0x1.9c2d163a1aa2dp-1, 0x1.886e6037841edp-1, 0x1.767dcf5534862p-1};
	private static final int OFF = 0x3f330000;

	/** Whether the float of these bits is positive, finite and normal. */
	private static boolean plain(int ix) {
		return Integer.compareUnsigned(ix - 0x00800000, 0x7f800000 - 0x00800000) < 0;
	}

	private static final double[] LOG2_LOGC = {
		-0x1.efec65b963019p-2, -0x1.b0b6832d4fca4p-2, -0x1.7418b0a1fb77bp-2, -0x1.39de91a6dcf7bp-2, -0x1.01d9bf3f2b631p-2, -0x1.97c1d1b3b7afp-3,
		-0x1.2f9e393af3c9fp-3, -0x1.960cbbf788d5cp-4, -0x1.a6f9db6475fcep-5, 0x0p+0, 0x1.338ca9f24f53dp-4, 0x1.476a9543891bap-3,
		0x1.e840b4ac4e4d2p-3, 0x1.40645f0c6651cp-2, 0x1.88e9c2c1b9ff8p-2, 0x1.ce0a44eb17bccp-2};
	private static final double P_A0 = 0x1.27616c9496e0bp-2, P_A1 = -0x1.71969a075c67ap-2, P_A2 = 0x1.ec70a6ca7baddp-2,
			P_A3 = -0x1.7154748bef6c8p-1, P_A4 = 0x1.71547652ab82bp0;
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

	static float powf(float x, float y) {
		int ix = Float.floatToRawIntBits(x), iy = Float.floatToRawIntBits(y);
		if (!plain(ix) || Integer.compareUnsigned(2 * iy - 1, 2 * 0x7f800000 - 1) >= 0) {
			return (float) Math.pow((double) x, (double) y);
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
			return (float) Math.pow((double) x, (double) y);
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

}
