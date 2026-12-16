package dev.orbital.unloading;

import dev.orbital.util.RustMath;

/**
 * The Rust's single-precision number handling where the Unloading's schedule leans on it: its directories carry every chunk's
 * times as a float's bits, so a last-place difference in `ln` or `powf` shows in the parity dump's hashes (nothing of the picture
 * depends on it: the pass works the same schedule out again on the card, and allows for the hair's difference).
 */
final class UlMath {
	private UlMath() {}

	static final float FRAC_PI_4 = 0.785_398_163_397_448_3f;
	static final float FRAC_PI_2 = 1.570_796_326_794_896_6f;

	/** Rust's f32::hypot on Linux (glibc's hypotf: the squares summed in double, one square root, rounded once). */
	static float hypot(float a, float b) {
		return (float) Math.sqrt((double) a * (double) a + (double) b * (double) b);
	}

	// ---- Rust's f32::ln and f32::powf on Linux: glibc's logf and powf, which are Arm's optimized-routines (math/scalar/ha/logf.c,
	// powf.c and their data: Copyright (c) Arm Limited, under the MIT License; github.com/ARM-software/optimized-routines). Their tables
	// and steps as published there: a table of 16, a short polynomial, worked in double and rounded once; under one unit in the last
	// place, not correctly rounded. The double function rounded to a
	// float differs from them in the last place for one input in 400 (logf) and one in 1,600 (powf); these are their algorithms, and
	// agree with glibc 2.43's on every float tried (117 million for logf, 200 million for powf: UlMathTest has how). Outside the
	// schedule's own range (zero, negatives, subnormals, infinities, NaN, a power past a float's range) the double function answers.

	private static final double[] LOG_INVC = {
		0x1.661ec79f8f3bep+0, 0x1.571ed4aaf883dp+0, 0x1.49539f0f010bp+0, 0x1.3c995b0b80385p+0, 0x1.30d190c8864a5p+0, 0x1.25e227b0b8eap+0,
		0x1.1bb4a4a1a343fp+0, 0x1.12358f08ae5bap+0, 0x1.0953f419900a7p+0, 0x1p+0, 0x1.e608cfd9a47acp-1, 0x1.ca4b31f026aap-1,
		0x1.b2036576afce6p-1, 0x1.9c2d163a1aa2dp-1, 0x1.886e6037841edp-1, 0x1.767dcf5534862p-1};
	private static final double[] LN_LOGC = {
		-0x1.57bf7808caadep-2, -0x1.2bef0a7c06ddbp-2, -0x1.01eae7f513a67p-2, -0x1.b31d8a68224e9p-3, -0x1.6574f0ac07758p-3, -0x1.1aa2bc79c81p-3,
		-0x1.a4e76ce8c0e5ep-4, -0x1.1973c5a611cccp-4, -0x1.252f438e10c1ep-5, 0x0p+0, 0x1.aa5aa5df25984p-5, 0x1.c5e53aa362eb4p-4,
		0x1.526e57720db08p-3, 0x1.bc2860d22477p-3, 0x1.1058bc8a07ee1p-2, 0x1.4043057b6ee09p-2};
	private static final double LN2 = 0x1.62e42fefa39efp-1;
	private static final double LN_A0 = -0x1.00ea348b88334p-2, LN_A1 = 0x1.5575b0be00b6ap-2, LN_A2 = -0x1.ffffef20a4123p-2;
	private static final int OFF = 0x3f330000;

	/** Whether the float of these bits is positive, finite and normal. */
	private static boolean plain(int ix) {
		return Integer.compareUnsigned(ix - 0x00800000, 0x7f800000 - 0x00800000) < 0;
	}

	/** Rust's f32::ln (optimized-routines' logf, as glibc ships it). */
	static float ln(float x) {
		int ix = Float.floatToRawIntBits(x);
		if (ix == 0x3f800000) {
			return 0.0f;
		}
		if (!plain(ix)) {
			return (float) Math.log((double) x);
		}
		// x = 2^k z, z in [OFF, 2 OFF) and exact; the range in 16 parts, each with a c near its middle: ln x = log1p(z/c - 1) + ln c + k ln 2
		int tmp = ix - OFF;
		int i = (tmp >>> 19) & 15;
		int k = tmp >> 23;
		double z = (double) Float.intBitsToFloat(ix - (tmp & 0xff800000));
		double r = z * LOG_INVC[i] - 1.0;
		double y0 = LN_LOGC[i] + (double) k * LN2;
		double r2 = r * r;
		double y = LN_A1 * r + LN_A2;
		y = LN_A0 * r2 + y;
		y = y * r2 + (y0 + r);
		return (float) y;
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

	/** Rust's f32::powf (optimized-routines' powf, as glibc ships it): 2^(y log2 x), the logarithm and the power each from a table and a polynomial, in double. */
	static float pow(float x, float y) {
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

	/** Rust's f32::atan2. */
	static float atan2(float y, float x) {
		return (float) Math.atan2((double) y, (double) x);
	}

	static float cos(float a) {
		return (float) Math.cos((double) a);
	}

	static float sin(float a) {
		return (float) Math.sin((double) a);
	}

}
