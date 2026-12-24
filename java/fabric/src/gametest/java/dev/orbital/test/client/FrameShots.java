package dev.orbital.test.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.orbital.client.OrClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * TEST ONLY. A screenshot of every frame the Orrery draws from clock {@code from} to {@code to} (seconds of the strike, the clock its
 * frames were worked out at: {@code OrClient.clockNow}), taken as the frame ends on the render thread ({@link FrameClock#afterFrame}),
 * named {@code swap-CLOCK-fNNN.png} in the folder given. The PNGs are written off the render thread, as the game's own are.
 */
public final class FrameShots {
	private FrameShots() {}

	private static volatile float from = Float.NaN, to = Float.NaN;
	private static volatile Path out;
	private static int n;

	/** Starts taking a picture of each frame from {@code a} to {@code b} s of the strike's clock into {@code dir}. */
	public static void arm(Path dir, float a, float b) {
		try {
			Files.createDirectories(dir);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		out = dir;
		from = a;
		to = b;
		n = 0;
		FrameClock.afterFrame = FrameShots::frame;
	}

	public static void disarm() {
		FrameClock.afterFrame = null;
		from = to = Float.NaN;
	}

	private static void frame() {
		float t = OrClient.clockNow();
		if (Float.isNaN(t)) {
			t = FrameClock.strikeSeconds; // (any other laser: the strike's clock by its ticks)
		}
		if (!(t >= from && t <= to)) {
			return;
		}
		Path p = out.resolve(String.format(Locale.ROOT, "swap-%07.3f-f%03d.png", t, n++));
		Minecraft mc = Minecraft.getInstance();
		Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), (NativeImage img) -> CompletableFuture.runAsync(() -> {
			try (img) {
				img.writeToFile(p);
			} catch (Exception e) {
				System.out.println("[orbital-ctest] frame picture " + p + " failed: " + e);
			}
		}));
	}
}
