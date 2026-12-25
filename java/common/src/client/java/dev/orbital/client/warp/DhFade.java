package dev.orbital.client.warp;

import dev.orbital.client.NlClient;
import dev.orbital.client.OrClient;

/**
 * Distant Horizons' own fade of the game's picture into its far land, left out while an Orrery is up (job Q1, 2026-12-11). Its default (Quality > Vanilla
 * Fade, DOUBLE_PASS) runs after the game's solid and translucent passes and, for every pixel the game drew beyond about 1.5 times its overdraw radius (its
 * near clip plus 16 blocks), mixes the pixel toward Distant Horizons' own picture at that pixel, as far as entirely a little farther out (1.9 times), and
 * keeps the game's pixel where it drew nothing. In play with no warp the far land under such a pixel is the same land, so the mix is the seam between the game's
 * chunks and its LODs. Under the Orrery it is not: the islands are the game's chunks drawn somewhere else, and the machine's boxes and the rubble are drawn
 * into the same picture as the solid pass's last thing, so a far pixel of an island, of an arm of the machine or of the pit's floor is mixed toward whatever
 * far land lies behind it in Distant Horizons' picture (a pale haze), and it goes: the machine missing but for what is near, an island drawn as a dotted pattern
 * (the dither of its clip, a hole in the far land it mixes in, leaves the pixel as it was). The radius is measured by its overdraw prevention, which shrinks to a
 * fifth while the camera moves fast ({@code Culling.reduceOverdrawWithFastMovement}, on by default: the camera of a rider carried on an island, or one that
 * has just been moved), so the zone of the fade came to 54 blocks from the camera and the machine beyond it went. Measured in a real client: the same frame,
 * the camera put through the same moves, the machine gone with its fade as it is and whole with the fade's value NONE; whole with a camera at rest, and whole
 * with the overdraw reduction forced off (docs/orrery-port/Q1-distant-horizons.md).
 *
 * <p>The fade is left out by {@code mixin/warp/DhFadeMixin} (its two entry points cancelled while {@link #suppress} says so), not by its setting: Distant
 * Horizons has no API entry for it, and its config entry's API value, which {@link FoldLite} puts a value in for the horizontal quality, was reset every
 * frame here by something inside it (found by reading it back: the write took, and was null again before its render ended), while a value put into the entry
 * itself would be saved to the player's config file by any change made meanwhile. {@code OrClient.holdsFadeOff} says an Orrery's machine or warp is up, and
 * for {@code -Dorbital.orrery.dhfade.tail} (30) seconds after, while its far land takes in the land the swap changed (under a crater it is the old land for a
 * while, and the fade would mix that in). Nothing else is touched; with another laser or none this is two tests a frame.
 *
 * <p>The Naughty List's sleigh and presents are the same boxes, and went the same way (pale cut-outs before the land): {@code NlClient.holdsFadeOff}.
 *
 * <p>{@code -Dorbital.orrery.dhfade=}: {@code auto} (the default), {@code keep} (Distant Horizons' own fade always, as before), {@code off} (always left out,
 * for the tests).
 */
public final class DhFade {
	private DhFade() {}

	/** auto, keep or off (see the class comment). */
	public static volatile String mode = System.getProperty("orbital.orrery.dhfade", "auto");
	/** How many times its fade was left out (for the tests and the control channel). */
	private static volatile long left;

	/** Whether Distant Horizons' fade is left out now (render thread, from its two fade hooks). */
	public static boolean suppress() {
		String m = mode;
		boolean s = "off".equals(m) || !"keep".equals(m) && (OrClient.holdsFadeOff() || NlClient.holdsFadeOff());
		if (s) {
			left++;
		}
		return s;
	}

	/** What it is doing now, for the tests. */
	public static String describe() {
		return "mode " + mode + ", its fade left out " + left + " times";
	}

	/** How many times its fade was left out so far. */
	public static long left() {
		return left;
	}
}
