package dev.orbital.orrery;

/**
 * Which of the islands' landings the pass has anything to do with this frame, worked out once a frame here instead of at every pixel
 * there (job F1, 2026-12-11; java/docs/orrery-port/F1-pass-cost.md). The pass walks the 18 islands in five loops (the clouds each
 * landing makes, the ground's dust, what each throws, its flash, and the grinding places' sparks), reading each one's time from the
 * table (a texture read a word, four for an island) to find that most are not on. This class writes what the pass may skip, one block
 * of words past the pass's own ({@code AT}, below its facts), and the pass (a port-only step of {@code tools/build_shader.py}, 3o)
 * reads its word before each loop: the join in the blow (38 to 48 s) is 20 to 35% quicker for it, RTX 4070 SUPER, 2560 x 1440.
 *
 * <p><b>The pass's own tests stay.</b> What is written is a superset: an island is left on when its age ({@code time - landing}) is
 * within {@code MARGIN} seconds of the window the pass tests for that loop, and the pass still makes its own test on each island it
 * walks, with the same arithmetic as before. So the picture is the one the pass drew without these words, to the bit, whatever is
 * in them: a block of zeros (nothing wrote it: the first frames, a test's table, a pass drawn ahead) skips nothing.
 *
 * <h2>The words ({@code AT} on)</h2>
 * <pre>
 *   AT + k    a bit an island (bit i: island i; 1 means the loop may leave it out), k: SKIP_GATHER (the dust clouds each landing makes),
 *             SKIP_FLASH, SKIP_DUST (the ground's dust), SKIP_THROW (what each landing throws); SKIP_SPARKS: the 12 grinding places' bits
 * </pre>
 *
 * <p>Pure arithmetic on the table's words and the clock; called with the table once a frame by {@code TableWriters.orrery}.
 */
public final class OrActive {
	private OrActive() {}

	/** Where the block starts (past the pass's words, before the facts at {@code OrWords.FACTS_AT}), its length and end. */
	public static final int AT = 13_824, LEN = 8, END = AT + LEN;
	public static final int SKIP_GATHER = 0, SKIP_FLASH = 1, SKIP_DUST = 2, SKIP_THROW = 3, SKIP_SPARKS = 4;
	/** Seconds either side of a window an island is left on (the pass makes its own test; this only keeps a rounding from ever mattering). */
	public static final float MARGIN = 0.02f;

	/** The windows the pass tests an island's age ({@code time - landing}) against: more than 0 and at most these (the great island's, island 0, where it has its own). */
	static final float GATHER_HI = 8.5f, FLASH_HI = 2.0f, DUST_HI = 9.0f, DUST_HI_BIG = 14.2f, THROW_HI = 2.5f, THROW_HI_BIG = 4.8f;

	/**
	 * The table `table` with the block's words made for the clock `t`; the range [lo, hi) of words that changed is put in `range`
	 * (lo == hi: none). Returns `table`, or a longer copy if it was too short.
	 */
	public static int[] write(int[] table, float t, int[] range) {
		int[] out = table;
		if (out == null || out.length < END) {
			out = out == null ? new int[END] : java.util.Arrays.copyOf(out, END);
		}
		int[] w = new int[LEN];
		int gather = 0, flash = 0, dust = 0, throwing = 0;
		for (int i = 0; i < OrWords.ISLANDS; i++) {
			float tau = t - Float.intBitsToFloat(out[OrWords.LAND_AT + OrWords.LAND * i + 3]);
			boolean near = tau > -MARGIN;
			if (!(near && tau <= GATHER_HI + MARGIN && i > 0)) {
				gather |= 1 << i;
			}
			if (!(near && tau <= FLASH_HI + MARGIN)) {
				flash |= 1 << i;
			}
			if (!(near && tau <= (i == 0 ? DUST_HI_BIG : DUST_HI) + MARGIN)) {
				dust |= 1 << i;
			}
			if (!(near && tau <= (i == 0 ? THROW_HI_BIG : THROW_HI) + MARGIN)) {
				throwing |= 1 << i;
			}
		}
		w[SKIP_GATHER] = gather;
		w[SKIP_FLASH] = flash;
		w[SKIP_DUST] = dust;
		w[SKIP_THROW] = throwing;
		int sparks = 0;
		for (int j = 0; j < OrWords.SPARKS_MAX; j++) {
			// (the pass skips a place whose strength is at most 0.01: skipped here only when it is at most 0, and not for a NaN)
			float s = Float.intBitsToFloat(out[OrWords.SPARK_AT + OrWords.SPARK * j + 3]);
			if (s <= 0f) {
				sparks |= 1 << j;
			}
		}
		w[SKIP_SPARKS] = sparks;
		int lo = Integer.MAX_VALUE, hi = 0;
		for (int i = 0; i < LEN; i++) {
			if (out[AT + i] != w[i]) {
				out[AT + i] = w[i];
				lo = Math.min(lo, AT + i);
				hi = AT + i + 1;
			}
		}
		if (range != null && range.length >= 2) {
			range[0] = hi == 0 ? 0 : lo;
			range[1] = hi;
		}
		return out;
	}
}
