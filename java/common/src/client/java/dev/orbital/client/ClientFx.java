package dev.orbital.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix4f;

/**
 * The strike's effects on the player's own screen: the camera shake and colour laid over the whole screen (flashes,
 * glows, dimming). The shake is Horizon's own (`render.shake`, horizon-client's camera.rs `CameraShake`), ported as it
 * is: jolts that fade out, turning the view (not the player) with smooth noise at frame rate, put on top of the view bob
 * (GameRendererMixin) and scaled by the Distortion Effects option.
 *
 * <p>Both come from the server as packets (Net.Shake, Net.Flash) and end at once on /orbital stop or leaving the world.
 */
public final class ClientFx {
	/**
	 * A colour over the whole screen: it rises over `in` seconds to `alpha`, stays `hold` seconds, and fades over `out`. Timed by
	 * the wall clock from when it arrived, so it plays out while the game is paused too.
	 */
	private record Flash(int rgb, float alpha, long startMs, float in, float hold, float out) {
		/** Its opacity `seconds` after it began, 0 to 1 of `alpha`, or -1 once it is over. */
		float level(float seconds) {
			if (seconds < in) {
				return seconds / Math.max(in, 1e-3f);
			}
			if (seconds < in + hold) {
				return 1f;
			}
			if (seconds < in + hold + out) {
				return 1f - (seconds - in - hold) / Math.max(out, 1e-3f);
			}
			return -1f;
		}

		boolean over(long nowMs) {
			return level((nowMs - startMs) / 1000f) < 0f;
		}
	}

	/** A jolt: when it started (seconds of client ticks), how long it fades over, how hard. */
	private record Jolt(double start, float seconds, float strength) {}

	/** The most the view turns at full strength: pitch, yaw and roll, in degrees (camera.rs's SHAKE_DEGREES). */
	private static final float[] SHAKE_DEGREES = {3.2f, 3.6f, 2.4f};

	private static final List<Jolt> JOLTS = new ArrayList<>();
	private static final List<Flash> FLASHES = new ArrayList<>();
	/** Client ticks played (not while paused): the shake's clock, as Horizon's game ticks. */
	private static long ticks;
	/** For the log: the jolts taken, the frames the view was turned and the most it was (of the full turn) since the last quiet. */
	private static int taken, turned;
	private static float peak;

	private ClientFx() {}

	/** A jolt of `strength` (0 to 1) fading out over `seconds`: jolts add up (camera.rs's `add`). */
	public static synchronized void shake(float strength, float seconds) {
		double now = ticks / 20.0;
		JOLTS.removeIf(j -> now - j.start >= j.seconds);
		if (JOLTS.size() < 64 && Float.isFinite(strength) && Float.isFinite(seconds) && strength > 0f) {
			JOLTS.add(new Jolt(now, Math.max(0.05f, Math.min(30f, seconds)), Math.max(0f, Math.min(1f, strength))));
			taken++;
		}
	}

	/** A flash of colour `rgb` (0xRRGGBB) at most `alpha` opaque; the times in seconds (see Flash). */
	public static synchronized void flash(int rgb, float alpha, float in, float hold, float out) {
		FLASHES.add(new Flash(rgb, alpha, System.currentTimeMillis(), in, hold, out));
	}

	/** /orbital stop: the shakes and tints end at once. */
	public static synchronized void clear() {
		JOLTS.clear();
		FLASHES.clear();
		taken = 0;
		turned = 0;
		peak = 0f;
	}

	/** Once a client tick: the shake's clock, and the flashes that are over let go (the layer that draws them may be hidden). */
	public static synchronized void tick(Minecraft mc) {
		if (mc.player == null) {
			clear();
			return;
		}
		if (!mc.isPaused()) {
			ticks++;
		}
		if (!JOLTS.isEmpty()) {
			// (jolts that have faded out let go: they add nothing, and once all have, the spell of shaking is told in the log)
			double now = ticks / 20.0;
			JOLTS.removeIf(j -> now - j.start >= j.seconds);
			if (JOLTS.isEmpty() && taken > 0) {
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orbital: camera shake over: {} jolts, the view turned in {} frames, at most {} of the full turn",
						taken, turned, String.format(java.util.Locale.ROOT, "%.3f", peak));
				taken = 0;
				turned = 0;
				peak = 0f;
			}
		}
		if (!FLASHES.isEmpty()) {
			long now = System.currentTimeMillis();
			FLASHES.removeIf(f -> f.over(now));
		}
	}

	/** The jolts' combined strength at `now`, 0 to 1 (camera.rs's `trauma`). */
	private static float trauma(double now) {
		float sum = 0f;
		for (Jolt j : JOLTS) {
			float u = Math.max(0f, Math.min(1f, (float) (now - j.start) / j.seconds));
			// (a jolt hits at once and dies away smoothly)
			float left = j.strength * (1f - u) * (1f - u);
			if (now >= j.start) {
				sum += left * left;
			}
		}
		return (float) Math.min(Math.sqrt(sum), 1.0);
	}

	/** Smooth 1D gradient noise, about -0.5 to 0.5 (camera.rs's `shake_noise`, in f32 as there). */
	private static float noise(float x) {
		float i = (float) Math.floor(x);
		float f = x - i;
		float u = f * f * (3f - 2f * f);
		float a = grad(i) * f;
		float b = grad(i + 1f) * (f - 1f);
		return a + (b - a) * u;
	}

	private static float grad(float i) {
		float h = (float) Math.sin(i * 127.1f) * 43_758.547f;
		return (h - (float) Math.floor(h)) * 2f - 1f;
	}

	private static float axis(float t, float slow, float k) {
		return (noise(t * 2.1f * slow + k * 17.3f) * 0.55f + noise(t * 6.3f * slow + k * 31.7f) * 0.35f
				+ noise(t * 13.0f + k * 53.1f) * 0.1f) * 1.6f;
	}

	/**
	 * The turn to put on the view this frame (camera.rs's `pose`), or null for none: the jolts' strength squared, each axis
	 * its own noise, a heavy slow sway with a faster tremor on top, slower the harder it shakes.
	 */
	public static synchronized Matrix4f pose(float partialTick, float scale) {
		if (JOLTS.isEmpty()) {
			return null;
		}
		double now = (ticks + (double) partialTick) / 20.0;
		float tr = trauma(now);
		float amount = tr * tr * Math.max(0f, Math.min(1f, scale));
		if (amount <= 0f) {
			return null;
		}
		turned++;
		peak = Math.max(peak, amount);
		float t = (float) now;
		float slow = 1f - 0.35f * amount;
		float deg = (float) (Math.PI / 180.0);
		return new Matrix4f()
				.rotateX(axis(t, slow, 0f) * SHAKE_DEGREES[0] * amount * deg)
				.rotateY(axis(t, slow, 1f) * SHAKE_DEGREES[1] * amount * deg)
				.rotateZ(axis(t, slow, 2f) * SHAKE_DEGREES[2] * amount * deg);
	}

	/**
	 * The HUD layer drawn first, under the rest of the HUD: each flash still on, one over another in the order they came, as a
	 * fill of the whole screen.
	 */
	public static synchronized void render(GuiGraphicsExtractor g, DeltaTracker dt) {
		if (FLASHES.isEmpty()) {
			return;
		}
		var window = Minecraft.getInstance().getWindow();
		int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
		long now = System.currentTimeMillis();
		FLASHES.removeIf(f -> f.over(now));
		for (Flash f : FLASHES) {
			float level = f.level((now - f.startMs) / 1000f);
			int a = Math.max(0, Math.min(255, (int) (level * f.alpha * 255f)));
			g.fill(0, 0, w, h, (a << 24) | (f.rgb & 0xFFFFFF));
		}
	}
}
