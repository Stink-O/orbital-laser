package dev.orbital.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * For measuring (off unless asked; `tools/mcctl.py burst DIR N`): the next N frames' finished pictures (the level's, the strike's pass
 * drawn: taken at the end of the level's main pass, right after it) as DIR/000.png ..., and DIR/burst.txt with a line a frame: the
 * frame's number and time (ns), the camera's place and the player's, the view's turn (yaw, pitch), and the walking bob's shift of the
 * eye the level's projection had (view space: x right, y up; SteadyEye), for a strip of consecutive frames in step with the bob.
 */
final class Burst {
	private Burst() {}

	private static volatile int left;
	private static int index;
	private static Path dir;
	private static PrintWriter log;

	static boolean active() {
		return left > 0;
	}

	static void register() {
		dev.orbital.client.platform.ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> frame());
	}

	static synchronized String start(String arg) {
		String[] a = arg.trim().split("\\s+");
		if (a.length != 2) {
			return "error burst DIR N";
		}
		try {
			dir = Path.of(a[0]).toAbsolutePath();
			Files.createDirectories(dir);
			if (log != null) {
				log.close();
			}
			log = new PrintWriter(Files.newBufferedWriter(dir.resolve("burst.txt"), StandardCharsets.UTF_8));
			log.println("frame ns camx camy camz px py pz yaw pitch eyex eyey eyez");
			index = 0;
			left = Integer.parseInt(a[1]);
			return "ok " + left + " frames to " + dir;
		} catch (IOException | RuntimeException e) {
			return "error " + e;
		}
	}

	private static synchronized void frame() {
		if (left <= 0 || log == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		left--;
		int i = index++;
		var cam = mc.gameRenderer.mainCamera();
		var c = cam.position();
		var e = StrikeDepth.eyeShift;
		log.println(String.format(Locale.ROOT, "%d %d %.4f %.4f %.4f %.4f %.4f %.4f %.3f %.3f %.5f %.5f %.5f", i, System.nanoTime(), c.x, c.y, c.z,
				mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(),
				e.x, e.y, e.z));
		Path p = dir.resolve(String.format("%03d.png", i));
		Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), (NativeImage img) -> CompletableFuture.runAsync(() -> {
			try (img) {
				img.writeToFile(p);
			} catch (Exception ex) {
				dev.orbital.OrbitalMod.LOGGER.info("burst: " + ex);
			}
		}));
		if (left == 0) {
			log.flush();
		}
	}
}
