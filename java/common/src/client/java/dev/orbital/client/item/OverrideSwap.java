package dev.orbital.client.item;

/**
 * The spark gap's motion as the loaded laser changes in the hand, the re-arm (the owner's pick of three, 2026-12-04): the clamps
 * rack a little way up the rails with the last of the old light under them, hold, and slam home; on the slam the lens and
 * the bulb light in the new colour, the tip caps jump a hair and the shutters blink open on the new light. About half a
 * second. The whole item keeps still: only its own parts move. The switch sound plays on the slam (OverrideAnim).
 * tools/item/zfight_check.py has the same sums (its swap()) and checks every moment: keep the two in step.
 */
final class OverrideSwap {
	private OverrideSwap() {}

	/** How long the swap lasts, and its beat: the slam, where the new colour lands (ticks). */
	static final float TICKS = 11f, BEAT = 6f;

	/** One moment of the swap: what it adds to the parts. Colours: false the old laser's, true the new one's. */
	static final class Out {
		/** The clamps up the rails and the caps up (pixels), the shutters apart (pixels), the bulb sunk (0..1). */
		float slide, cap, shut, sunk;
		/** The linings lit from the foot, in the old colour (pixels, or -1 none); the lens's light and swell; the bulb's and the core's light (the core's -1: as it is). */
		float fill = -1f, lens, lensSwell = 1f, bulb, core = -1f;
		/** Has the new colour landed? */
		boolean landed;
	}

	/** How bright the old light under the racked clamps is. */
	static final float FILL_GLOW = 0.55f;

	private static float bump(float x) {
		return x <= 0f || x >= 1f ? 0f : (float) Math.sin(Math.PI * x);
	}

	/** The swap at `t` ticks in. */
	static Out at(float t) {
		Out o = new Out();
		float rack = t < 3f ? OverrideAnim.easeOut(t / 3f) : t < 4f ? 1f : t < BEAT ? 1f - (t - 4f) * (t - 4f) / 4f : 0f;
		o.landed = t >= BEAT;
		o.slide = 3f * rack;
		o.fill = o.slide > 0.05f ? o.slide : -1f;
		o.sunk = rack;
		o.bulb = o.landed ? 1f - 0.1f * OverrideAnim.smooth((t - BEAT) / 4f) : 0.9f - 0.6f * rack;
		o.lens = t < 2f ? 0.5f - 0.38f * OverrideAnim.smooth(t / 2f) : o.landed ? 1f - 0.5f * OverrideAnim.smooth((t - BEAT) / 4f) : 0.12f;
		o.lensSwell = o.landed ? 1f + 0.1f * (1f - OverrideAnim.smooth((t - BEAT) / 3f)) : 1f;
		o.cap = 0.35f * bump((t - BEAT) / 3f);
		o.shut = 0.5f * bump((t - BEAT) / 4.5f);
		o.core = o.landed ? 0.35f + 0.65f * bump((t - BEAT) / 4.5f) : -1f;
		return o;
	}
}
