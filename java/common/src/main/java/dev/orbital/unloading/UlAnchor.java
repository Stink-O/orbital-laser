package dev.orbital.unloading;

import dev.orbital.util.RustMath;

/**
 * The anchor (strike/unloading.rs's `UlAnchor`; the pass's ULA_*): where the player is, eased, for the sky's falling plates to keep
 * clear of (unloading_void.wgsl's `ulv_dodge`). A plate moved aside from the live camera slides as the player moves; one moved aside
 * from this drifts at most as fast as this does. Words `ULA_WORD` to 15 of the pass's table, written every tick they change:
 * `ULA_MAGIC` with how much of the dodge is on in its low byte (0 to 255); how many places have been kept; the anchor's height (the
 * player's eye, a float's bits); where it is; where they will be `ULA_AHEAD` seconds on at the speed they are going; and the eight
 * places last kept, one every `ULA_EVERY` ticks (where they were heading as tick `ULA_EVERY * k` came, in word `8 + k % 8`): a plate
 * takes the side of it they were on from the place kept just after it let go, and keeps to that. A place is x and z from the last
 * chunk's low corner in sixteenths of a block, 16 bits each.
 */
public final class UlAnchor {
	public static final int ULA_MAGIC = 0x554C_4100;
	public static final int ULA_WORD = 3;
	public static final int ULA_EVERY = 40;
	private static final double ULA_AHEAD = 3.0;
	/**
	 * It follows the player with this time constant and no faster than ULA_TOP blocks a second (a walk or a sprint it keeps up with, a
	 * flight it falls behind), its own speed eased over ULA_EASE; their speed is taken smoothed over ULA_SPEED and no more than
	 * ULA_TOP_SPEED. Further than ULA_FAR from them (they were carried, or flew off) it lets the dodge go over ULA_OFF seconds, is put
	 * where they are while nothing is dodged, and brings the dodge back over ULA_ON: it never jumps with a plate moved by it.
	 */
	private static final double ULA_TAU = 1.0;
	static final double ULA_TOP = 5.8;
	private static final double ULA_EASE = 0.35;
	private static final double ULA_SPEED = 0.8;
	static final double ULA_TOP_SPEED = 6.0;
	private static final double ULA_FAR = 24.0;
	private static final double ULA_BACK = 12.0;
	private static final double ULA_OFF = 1.0;
	private static final double ULA_ON = 1.0;
	/** Where they are heading is itself eased, over ULA_AHEAD_EASE, and moves no faster than ULA_AHEAD_TOP. */
	private static final double ULA_AHEAD_EASE = 0.6;
	static final double ULA_AHEAD_TOP = 7.0;

	private final int ccx, ccz;
	/** Where it is (x, the eye's height, z), how fast it is going, the player's own speed smoothed, where they were last tick. */
	private final double[] at = new double[3];
	private final double[] going = new double[2];
	private final double[] speed = new double[2];
	private final double[] last = new double[3];
	/** Where they are taken to be heading (x, z). */
	private final double[] ahead = new double[2];
	/** How much of the dodge is on (0 to 1), whether it is being let go, and the places kept. */
	private double on = 1.0;
	private boolean lettingGo;
	private final int[] kept = new int[8];
	private boolean begun;

	public UlAnchor(int bx, int bz) {
		this.ccx = bx >> 4;
		this.ccz = bz >> 4;
	}

	private static int f16(double v, int c) {
		double r = RustMath.maxMin(RustMath.round((v - (double) (c * 16)) * 16.0), -32768.0, 32767.0);
		return ((int) r) & 0xFFFF;
	}

	private int place(double x, double z) {
		return f16(x, ccx) | f16(z, ccz) << 16;
	}

	/** A tick (the strike's tick `ticks`, the player's eye at `eye`): the words from `ULA_WORD`. */
	public int[] tick(int ticks, double[] eye) {
		final double dt = 0.05;
		if (!begun) {
			System.arraycopy(eye, 0, at, 0, 3);
			System.arraycopy(eye, 0, last, 0, 3);
			ahead[0] = eye[0];
			ahead[1] = eye[2];
			begun = true;
			java.util.Arrays.fill(kept, place(eye[0], eye[2]));
		}
		// their own speed: a step too long to be a walk or a flight (they were put somewhere else) is none
		double sx = eye[0] - last[0], sz = eye[2] - last[2];
		System.arraycopy(eye, 0, last, 0, 3);
		double rx = 0.0, rz = 0.0;
		if (!(Math.hypot(sx, sz) > 1.5)) {
			rx = sx / dt;
			rz = sz / dt;
		}
		speed[0] += (rx - speed[0]) * dt / ULA_SPEED;
		speed[1] += (rz - speed[1]) * dt / ULA_SPEED;
		double m = Math.hypot(speed[0], speed[1]);
		if (m > ULA_TOP_SPEED) {
			speed[0] = speed[0] / m * ULA_TOP_SPEED;
			speed[1] = speed[1] / m * ULA_TOP_SPEED;
		}
		// too far behind them: the dodge let go, the anchor put where they are, the dodge brought back
		double dx = eye[0] - at[0], dz = eye[2] - at[2];
		double far = Math.hypot(dx, dz);
		lettingGo = far > ULA_FAR || (lettingGo && far > ULA_BACK);
		if (lettingGo) {
			on = Math.max(on - dt / ULA_OFF, 0.0);
			if (on == 0.0) {
				System.arraycopy(eye, 0, at, 0, 3);
				going[0] = 0.0;
				going[1] = 0.0;
				speed[0] = 0.0;
				speed[1] = 0.0;
				lettingGo = false;
				ahead[0] = eye[0];
				ahead[1] = eye[2];
			}
		} else {
			on = Math.min(on + dt / ULA_ON, 1.0);
		}
		// after them, eased
		dx = eye[0] - at[0];
		dz = eye[2] - at[2];
		double wx = dx / ULA_TAU, wz = dz / ULA_TAU;
		m = Math.hypot(wx, wz);
		if (m > ULA_TOP) {
			wx = wx / m * ULA_TOP;
			wz = wz / m * ULA_TOP;
		}
		going[0] += (wx - going[0]) * dt / ULA_EASE;
		going[1] += (wz - going[1]) * dt / ULA_EASE;
		at[0] += going[0] * dt;
		at[2] += going[1] * dt;
		at[1] += RustMath.maxMin((eye[1] - at[1]) / 0.8, -12.0, 12.0) * dt;
		// where they are heading, eased after where their speed would take them
		double tx = at[0] + speed[0] * ULA_AHEAD - ahead[0], tz = at[2] + speed[1] * ULA_AHEAD - ahead[1];
		m = Math.hypot(tx, tz) / ULA_AHEAD_EASE;
		double k = (m > ULA_AHEAD_TOP ? ULA_AHEAD_TOP / m : 1.0) * dt / ULA_AHEAD_EASE;
		ahead[0] += tx * k;
		ahead[1] += tz * k;
		if (Integer.remainderUnsigned(ticks, ULA_EVERY) == 0) {
			kept[Integer.divideUnsigned(ticks, ULA_EVERY) % 8] = place(ahead[0], ahead[1]);
		}
		double o = on * on * (3.0 - 2.0 * on);
		int[] w = new int[13];
		w[0] = ULA_MAGIC | (int) RustMath.round(o * 255.0);
		w[1] = Integer.divideUnsigned(ticks, ULA_EVERY);
		w[2] = Float.floatToRawIntBits((float) at[1]);
		w[3] = place(at[0], at[2]);
		w[4] = place(ahead[0], ahead[1]);
		System.arraycopy(kept, 0, w, 5, 8);
		return w;
	}
}
