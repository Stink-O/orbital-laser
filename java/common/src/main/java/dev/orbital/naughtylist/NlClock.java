package dev.orbital.naughtylist;

/**
 * The Naughty List's beats (strike seconds) and sizes (blocks), shared by the server's plan, the client's characters and the pass.
 * The pass keeps its own copy in step: NlClockTest reads both.
 */
public final class NlClock {
	private NlClock() {}

	public static final float LEN = 52.0f;
	/**
	 * The clock starts this far under 0: the clouds thin away, night falls and the moon comes up (NIGHT, MOONRISE), then out of its middle a speck grows
	 * into the team (FROM, over GROWS seconds).
	 */
	public static final float LEAD = 3.0f, FROM = -1.0f, GROWS = 2.2f;
	/** The moon comes in over this (no sooner than the clouds are gone, which would cut holes in it), and goes again over the last seconds. */
	public static final float MOON_IN = -1.75f, MOON_UP = -0.45f;
	/** The team crosses the moon, then comes in low over the player's head. */
	public static final float MOON = 1.0f, OVER = 4.6f;
	/** The three laser runs: from, to, and the bearing (degrees, the strike's own frame) each comes in from. */
	public static final float[][] RUNS = {{6.9f, 9.1f, 60f}, {12.1f, 14.3f, 300f}, {17.1f, 19.3f, 180f}};
	/** Half a run's line: the snowflake is twice this across. */
	public static final float ARM = 210f;
	/** The strain before the drop begins, the last present is let go, and it bursts. */
	public static final float STRAIN = 22.4f, DROP = 23.8f, HIT = 27.4f;
	/** How high over the target's ground it bursts. */
	public static final float BURST = 12f;
	/** Home over the player's head again; the star comes down onto the black tree. */
	public static final float HOME = 37.1f, STAR = 43.9f;
	/** Far off behind the player a star opens over the sleigh as it shoots away, brightest at GLINT; in its light the sleigh is gone; it glints once more. */
	public static final float GLINT = 42.35f, GONE = GLINT + 0.05f, AGAIN = 0.62f;
	/** The crater the last present digs, and how far everything is flat, felled and dead. */
	public static final float CRATER_R = 100f, CRATER_D = 40f, FLAT = 230f, FELL = 300f, KILL = 300f;
	/** The black tree on the crater's floor: how tall, and when it stands (hidden in the cloud). */
	public static final int TREE_H = 114;
	public static final float TREE = 34.0f;
	/** The sound's and the front's speed, blocks a second. */
	public static final double SOUND = 343.0;

	/** How bright the far star is at `t`: a gleam on the sleigh, a quick swell and a slower fade, then a smaller one. */
	public static double glint(double t) {
		double a = 0;
		for (int i = 0; i < 2; i++) {
			double u = t - GLINT - i * AGAIN;
			double rise = i == 0 ? 0.75 : 0.16;
			if (u > -rise) {
				double w = 1 + u / rise;
				a += (i == 0 ? 1 : 0.5) * (u < 0 ? i == 0 ? 0.22 * w * w + 0.78 * Math.pow(w, 7) : w * w : Math.exp(-u / 0.30));
			}
		}
		return a < 0.004 ? 0 : a;
	}

	/**
	 * How big the team is seen as it comes, a share of its size, `u` seconds after it is first drawn: as something flown in from many times further off
	 * is, a point for a while and then faster and faster larger, easing onto its way.
	 */
	public static double comes(double u) {
		double off = 1 - NlMotion.step(0, GROWS, u);
		return NlMotion.step(0, 0.35, u) / (1 + 16 * off);
	}

	/** How much of its size the sleigh is seen at, shooting off into the star: dwindling faster and faster, and lost in the star's full light. */
	public static double away(double t) {
		double u = Math.max(0, Math.min(1, (t - GLINT + 1.1) / 1.1));
		return t >= GONE ? 0 : (1 - 0.72 * u * u * u) * Math.min(1, (GONE - t) / 0.08);
	}

	/**
	 * The thrown presents: thrown at, lands at, what his arm adds to the sleigh's own speed (x, z in the strike's frame, blocks a
	 * second: his hand's own as it opens, so nothing has to steer it), size. The ninth is aimed at the player and the last is the dud near them: for those two the place, x and how far short.
	 */
	public static final float[][] THROWS = {
			{6.80f, 8.05f, -50f, -73f, 1.0f}, {8.00f, 9.50f, -110f, -50f, 1.1f}, {9.15f, 10.50f, -12f, -62f, 1.0f},
			{11.80f, 12.80f, 64f, 74f, 1.0f}, {12.95f, 14.65f, -56f, 122f, 0.9f}, {14.10f, 15.60f, -35f, 45f, 1.1f},
			{17.10f, 18.05f, 65f, -65f, 1.0f}, {18.30f, 20.05f, 52f, -4f, 1.0f}, {21.30f, 23.00f, 20f, -30f, 1.2f},
			{22.50f, 24.80f, 35f, -100f, 0.0f}};
	public static final int AT_PLAYER = 8, DUD = 9;
}
