package dev.orbital.client;

import dev.orbital.client.platform.ClientPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * The chosen laser loaded and drawn once while a world's loading screen is up and there is no world to draw yet. In single player the
 * game sits in a loop of its own then ({@code Minecraft.doWorldLoad}: frames, but no client ticks) until the integrated server is ready,
 * so ShaderWarmup stood still, and the first draws (StrikePrime), which came with the world's first frames, held the picture as the
 * player began to move. Here both go on in that wait, one hand-over a frame (LoadBudget), and what they hold the render thread is
 * behind the loading screen. The main picture and its depth exist then, only the camera doesn't: StrikePrime.ahead makes one up.
 *
 * <p>Once there is a level it is drawn behind the screen, and StrikeShader.run does the rest; if that is not done when the world is ready,
 * the screen stays up for it ({@link #hold}, LevelLoadTrackerMixin), {@link #HOLD_NS} at most, and only while every program comes off the
 * disk: one that has to be compiled (up to a minute) goes on in the world, as before. A hand-over under way holds the game's own loop
 * up, so without a level no other is begun once {@link #LIMIT_NS} has gone on them. `-Dorbital.loadscreen=off` leaves all this out.
 *
 * <p>{@link #frame} is called at the head of every frame, before the game clears its picture (StrikeShader.frameStart). Render thread.
 */
public final class LoadScreen {
	private LoadScreen() {}

	private static final boolean ON = !"off".equals(System.getProperty("orbital.loadscreen"));
	/** Hand-overs may hold one loading screen up this long before no other is begun (a first draw with the driver's cache cold is up to 7.5 s). */
	static final long LIMIT_NS = 8_000_000_000L;

	/** What the hand-overs under one loading screen have cost: from each to the next frame, since the driver finishes a program after its draw. */
	static final class Spent {
		private Object screen;
		private long spent, from;
		private boolean worked;

		/** A frame of `of` begins: whether another hand-over may be made in it. */
		boolean may(Object of, long now) {
			if (of != screen) {
				screen = of;
				spent = 0L;
			} else if (worked) {
				spent += now - from;
			}
			worked = false;
			return spent < LIMIT_NS;
		}

		/** The frame that began at `since` made one. */
		void worked(long since) {
			from = since;
			worked = true;
		}

		/** No loading screen is up (the last one is not kept hold of). */
		void none() {
			screen = null;
			worked = false;
		}
	}

	private static final Spent SPENT = new Spent();

	/** The longest the loading screen stays up once the world is ready. */
	static final long HOLD_NS = 5_000_000_000L;

	/** One world's hold: begun when it is ready, and once let go never taken up again. */
	static final class Hold {
		private Object of;
		private long since;
		private boolean over;

		/** World `world` is ready: whether to wait on, while `wanted`. */
		boolean on(Object world, boolean wanted, long now) {
			if (world != of) {
				of = world;
				since = now;
				over = false;
			}
			over |= !wanted || now - since >= HOLD_NS;
			return !over;
		}
	}

	private static final Hold HOLD = new Hold();

	/** The world that `tracker` waits for is ready: whether the loading screen stays up a moment for the chosen laser (LevelLoadTrackerMixin). */
	public static boolean hold(Object tracker) {
		boolean wanted = false;
		try {
			// (not where the server hasn't the mod: nothing can be fired there)
			wanted = ON && Minecraft.getInstance().level != null && ClientPlatform.CLIENT.canSend(dev.orbital.FireHold.Built.TYPE)
					&& ShaderWarmup.offDisk() && !StrikePasses.chosenDrawn();
		} catch (Throwable t) {
			// (never a world kept from the player by a fault here)
		}
		return HOLD.on(tracker, wanted, System.nanoTime());
	}

	static void frame() {
		Minecraft mc = Minecraft.getInstance();
		Screen up = mc.gui.screen();
		if (!(up instanceof LevelLoadingScreen)) {
			SPENT.none();
			return;
		}
		if (!ON || mc.level != null || mc.gui.overlay() != null || StrikePasses.chosenPass() == null) {
			return;
		}
		long now = System.nanoTime();
		if (!SPENT.may(up, now)) {
			return;
		}
		ShaderWarmup.loadingFrame();
		StrikePrime.ahead(mc.gameRenderer.mainRenderTarget());
		if (!LoadBudget.free()) {
			SPENT.worked(now);
		}
		LoadBudget.frameEnd(); // (a frame like the world's: the next has a hand-over of its own)
	}
}
