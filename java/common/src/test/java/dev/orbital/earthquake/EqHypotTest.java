package dev.orbital.earthquake;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * EqUtil.hypot64 (written from Borges' paper) on fixed pairs, each with the bits the earlier version gave (and the Rust's
 * f64::hypot on Linux): pairs where Java's Math.hypot rounds otherwise, both kernels' branches, the wide-gap cut, the rescaling
 * near 2^-511 and 2^511, subnormals, zeros and infinities. The two together were compared on 240 million random pairs as well.
 */
class EqHypotTest {
	private static final double[][] PAIRS = {
		{-0x1.88p6, 0x1.6cp6},
		{0x1.cp3, -0x1.0ap7},
		{0x1.8p1, 0x1.0p2},
		{0x1.0fe28d6b6e5dep8, 0x1.2034e8564abcdp6},
		{-0x1.be4p9, 0x1.d1p7},
		{-0x1.714p9, 0x1.1ep6},
		{0x1.77p7, 0x1.73cp9},
		{-0x1.7d2c74673dae6p-511, -0x1.17051e0a6ff52p-511},
		{-0x1.6bdfe792d6ee9p-511, -0x1.0p-511},
		{0x1.b661071e1522ap-508, 0x1.aa7e21bc87e5ap-511},
		{0x1.2ac2ce17a5794p309, -0x1.e263183773ef6p279},
		{0x1.7e43c8800759cp996, 0x1.7e43c8800759cp996},
		{0x1.56e1fc2f8f359p-997, 0x1.56e1fc2f8f359p-997},
		{0x1.fffffffffffffp1023, 0x1.fffffffffffffp1023},
		{0x0.0000000000001p-1022, 0x0.0000000000001p-1022},
		{0x0.0000000000003p-1022, 0x0.0000000000004p-1022},
		{0.0, -0.0},
		{-0x1.4p2, 0.0},
		{Double.POSITIVE_INFINITY, Double.NaN},
		{Double.NaN, Double.NEGATIVE_INFINITY},
		{0x1.0p0, 0x1.0p-27},
		{0x1.0p0, 0x1.6a09e667f3bcdp-27},
		{-0x1.b4acddfaba948p7, -0x1.4c895d3dad876p8},
		{-0x1.b9360fee01b89p7, -0x1.42976320c7c11p8},
		{-0x1.486cb3aa32d15p8, -0x1.33cc16e1642fep8},
		{-0x1.94276b5e73105p7, -0x1.525011a9d57e8p7},
		{0x1.f92fde2692b3cp5, 0x1.341289929c493p6},
		{-0x1.459a5452866aep9, -0x1.2ddb950cdc6cfp8},
		{0x1.870f84bd3de2ep8, 0x1.6d8bcb758ba3ep9},
		{-0x1.29342b8bb33dap8, -0x1.31a93ac95e91ep8},
		{-0x1.dad082be8e78dp5, 0x1.8c81885383f06p6},
		{-0x1.f4a566f8a8f92p8, -0x1.23e8727a6f4dap8},
		{-0x1.171decf6749aap9, 0x1.6e2a727a284ddp7},
		{-0x1.85f575a9719cfp7, -0x1.20b5327e9e6fap6},
		{-0x1.85c1791d59db3p5, -0x1.da912b2e79787p5},
		{0x1.d36951e04704p6, 0x1.6db772876c368p6},
		{-0x1.480c751e2a948p1, 0x1.c0d14be9941bdp7},
		{-0x1.17cbf07c31401p1, -0x1.bc7d24f556737p7},
		{-0x1.2141ab58cf435p8, 0x1.424b1a4f74aap7},
		{-0x1.d8a23ca4eb5f6p6, -0x1.cee16fb3f24fp6},
		{-0x1.cb80369ba2e8cp7, -0x1.fd92c09c1a4d9p4},
		{0x1.076f20ea7a004p9, 0x1.4f171a6f64b85p7},
		{-0x1.e9d0d52344e33p8, 0x1.088833c5dadf8p7},
		{0x1.45d8911e25bf1p7, -0x1.99189b29c71acp8},
		{0x1.261e4dc5dcb02p8, 0x1.5fc30114d7f65p7},
		{0x1.9e2d163a9f7a8p8, -0x1.2cdd624116107p6},
		{0x1.e0b7d01bdf76ep6, -0x1.4854df6aa3245p5},
		{-0x1.7f61f90898958p8, -0x1.526135b1aa9bfp7},
		{0x1.66d22cb2b0b8p7, 0x1.94e1814670051p5},
		{0x1.dad7c8f5e6a82p6, 0x1.7bd7d2822bd73p8},
		{-0x1.4da3c6b9d7bfap6, -0x1.381ed846ba494p4},
		{0x1.75c249ecf7712p7, -0x1.b0da0fb8556abp6},
		{-0x1.b8b0a8a1e74d1p7, -0x1.d7b2b1b5b8a68p8},
		{0x1.580111f25ee5ap7, 0x1.10fe71a1327b4p7},
		{0x1.05fa845244247p5, 0x1.2f3c165d5fb5p8},
		{0x1.033de82c486ddp9, -0x1.f1bf971977a5ap7},
		{0x1.066e1434ba6b5p8, -0x1.7e84fbafc1e64p7},
		{-0x1.0dd400fa8f8bbp8, -0x1.91e33b1311cf2p8},
		{0x1.36e8df2520783p9, 0x1.21b8d368cfbf2p6},
		{-0x1.045c59fa0774p8, -0x1.1e75f89b53c3dp8},
	};
	private static final long[] BITS = {
		0x4060b78394ebaa92L, 0x4060b78394ebaa93L, 0x4014000000000000L, 0x407194526872c0b1L,
		0x408cd24ae0529b83L, 0x40872fa0154e5146L, 0x4087f63957a001f0L, 0x200d861fefd14aaeL,
		0x200bce7c318cc82bL, 0x203b99bd6e3e091eL, 0x5342ac2ce17a5794L, 0x7e40e4d50f99b211L,
		0x01ae4e8d12762225L, 0x7ff0000000000000L, 0x0000000000000001L, 0x0000000000000005L,
		0x0000000000000000L, 0x4014000000000000L, 0x7ff0000000000000L, 0x7ff0000000000000L,
		0x3ff0000000000000L, 0x3ff0000000000000L, 0x4078dcf1224611b3L, 0x40786cf36b9d36c5L,
		0x407c21cf8471e78aL, 0x407078821f4b31ddL, 0x4058e6308a81240eL, 0x40866e1f3d05c4ecL,
		0x4089e8e23276946dL, 0x407aa54ee67acaeeL, 0x405ce25739f0913eL, 0x40821c4094b8d4afL,
		0x40825beb343519a2L, 0x4069fd1d0f1c5efaL, 0x405330d4885c3bd0L, 0x40628bdd247ac28bL,
		0x406c0d8ca0fee203L, 0x406bc82a5ef32ef7L, 0x4074b1d9cbfdebc9L, 0x4064ac5b1ca6d6feL,
		0x406cfe50a2618984L, 0x408146eec3d1fc27L, 0x407fb5c0f3a38dbcL, 0x407b85843f82c1e8L,
		0x40756b1dbb5074c2L, 0x407a4f354d8f9ce9L, 0x405fbfa019d77b88L, 0x407a30e350371354L,
		0x40674d30c628b6ecL, 0x4078df60644eb206L, 0x40556a497a0d8c1fL, 0x406afe5e5e6b0761L,
		0x408045011f40308eL, 0x406b729d970f244aL, 0x40730ff7237017f0L, 0x4081f8f6e8fe0524L,
		0x40744baf6fde9e63L, 0x407e4112886b3badL, 0x40839030241e41a5L, 0x4078319f7d3de2dcL,
	};

	@Test
	void sameBitsAsBefore() {
		for (int i = 0; i < PAIRS.length; i++) {
			double[] p = PAIRS[i];
			long want = BITS[i];
			assertEquals(Double.longBitsToDouble(want) != Double.longBitsToDouble(want) ? 0x7ff8000000000000L : want,
					canon(EqUtil.hypot64(p[0], p[1])), "hypot64(" + p[0] + ", " + p[1] + ")");
		}
	}

	@Test
	void notCorrectlyRounded() {
		// same true distance, sqrt(17,885), one ulp apart: the Earthquake sorts its chunks by such distances
		assertEquals(Math.nextUp(EqUtil.hypot64(-98, 91)), EqUtil.hypot64(14, -133));
	}

	private static long canon(double d) {
		return d != d ? 0x7ff8000000000000L : Double.doubleToRawLongBits(d);
	}
}
