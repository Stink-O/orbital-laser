package dev.orbital.client;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * For measuring a carry (off unless asked): every frame's camera as drawn, the player's tick position, and the carry's state,
 * one line a frame, to a file. Started by `-Dorbital.carrytrace=FILE` or `tools/mcctl.py carrytrace FILE` (`carrytrace off`).
 * Columns: nanoseconds, client tick, camera x y z yaw, player x y z, carried (0/1), the tick's move a guess (0/1), moves waiting.
 */
final class CarryTrace {
	private CarryTrace() {}

	private static PrintWriter out;
	private static long ticks;

	static void register() {
		String f = System.getProperty("orbital.carrytrace");
		if (f != null && !f.isBlank()) {
			start(f);
		}
		dev.orbital.client.platform.ClientEvents.TICK_END.register(mc -> ticks++);
		dev.orbital.client.platform.ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> frame());
	}

	static synchronized String start(String file) {
		stop();
		if (file.equals("off")) {
			return "ok off";
		}
		try {
			out = new PrintWriter(Files.newBufferedWriter(Path.of(file), StandardCharsets.UTF_8));
			out.println("ns tick cx cy cz yaw px py pz carried guess waiting");
			return "ok tracing to " + file;
		} catch (IOException e) {
			return "error " + e;
		}
	}

	private static synchronized void stop() {
		if (out != null) {
			out.close();
			out = null;
		}
	}

	private static synchronized void frame() {
		if (out == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		var cam = mc.gameRenderer.mainCamera();
		var c = cam.position();
		var s = CarryClient.lastStep;
		out.println(String.format(Locale.ROOT, "%d %d %.4f %.4f %.4f %.3f %.4f %.4f %.4f %d %d %d", System.nanoTime(), ticks, c.x, c.y, c.z, cam.yRot(),
				mc.player.getX(), mc.player.getY(), mc.player.getZ(), CarryClient.carrying() ? 1 : 0, s != null && s.guess ? 1 : 0,
				s != null ? s.waiting : 0));
	}
}
