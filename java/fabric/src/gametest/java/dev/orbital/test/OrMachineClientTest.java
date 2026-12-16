package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Net;
import dev.orbital.client.ClientState;
import dev.orbital.client.GpuSpans;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.orrery.OrFacts;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.orrery.OrGoldenFile;
import dev.orbital.orrery.OrWords;
import dev.orbital.test.client.FrameClock;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

/**
 * TEST ONLY. The Orrery's machine (the clockwork of about 2,500 boxes package B makes, drawn by package E's {@code OrGpuRender}) at four
 * moments of a strike, in the real GL driver (package E, job E2). Run it with {@code tools/ctest.sh ormachine [mods=DIR]} (key
 * {@code laser=ormachine}; {@code ClientStrikeTest} stands aside). The scene, the strike announced to the client alone and the facts of
 * Horizon's golden {@code near} case put in the table are package D's ({@code OrDriverClientTest}), copied; what is added is the machine.
 *
 * <p>At each moment ({@code times}: 5.5, 24, 35.5 and 42 s) the strike's clock is held there and the frame is taken twice, once with the
 * boxes drawn and once with {@code OrGpuRender.off} set: what differs between the two pictures is the machine (how much of the picture, where),
 * and what differs in the card's time is its cost (the frame's GPU time; the boxes' own span, {@code GpuSpans "orrery"}, read a frame or two
 * late). At 42 s, past the swap at 37.78 s, nothing of the machine is drawn.
 *
 * <p>What it checks: all of the machine's boxes reach the card and none is left out (a WARN otherwise), no ERROR or WARN of the mod's, no GL
 * error read back, the machine appears while it should and goes at the swap. What it cannot: that it looks right. The screenshots, with and
 * without the boxes, are in the output folder for eyes.
 */
public class OrMachineClientTest implements FabricClientGameTest {
	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-ormachine] step: " + s);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (!p("laser", "").equals("ormachine")) {
			return;
		}
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		String quality = p("quality", "fast");
		float[] times = parse(p("times", "5.5,24,35.5,42"));
		int frames = Integer.parseInt(p("frames", "30")); // ticks held at each moment (about three frames a tick at 60 fps)
		int dist = Integer.parseInt(p("dist", "170")), aim = Integer.parseInt(p("aim", "45"));
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# The Orrery's islands and sky in a real frame (OrMachineClientTest, job D1)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		Path golden = goldenPath(out);
		OrGoldenFile.Case near;
		try {
			near = OrGoldenFile.read(golden, "near");
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		if (near == null) {
			throw new AssertionError("no near case in " + golden);
		}
		int tx = near.origin[0], tz = near.origin[2];
		int reach = Integer.parseInt(p("land", "130"));
		TestLand.Region region = new TestLand.Region(0, 0, -dist - 60, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, tx, tz);
		int px = -dist, pz = tz, py = TestLand.groundTop(region, px, pz);

		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(Integer.parseInt(p("rd", "12")));
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
			mc.options.cloudStatus().set(p("clouds", "off").equals("on") ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.OFF);
		});
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			step("setting the scene");
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode creative @a");
			server.runCommand("weather clear");
			double ex = px + 0.5, ey = py + 1.62, ez = pz + 0.5;
			double dx = tx + 0.5 - ex, dy = gy + aim - ey, dz = 0.5 - ez + tz;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			server.runOnServer(s2 -> {
				for (int cx = (px - 4) >> 4; cx <= (px + 14) >> 4; cx++) {
					for (int cz = (pz - 7) >> 4; cz <= (pz + 7) >> 4; cz++) {
						s2.overworld().getChunk(cx, cz);
					}
				}
			});
			try {
				sp.getConnection().waitForChunksDownload(600);
			} catch (AssertionError e) {
				rep.append("- not every chunk had arrived after 30 s; went on\n");
			}
			ctx.waitTicks(10);
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", px - 4, py, pz - 7, px + 14, py + 24, pz + 7));
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", px - 4, py - 1, pz - 7, px + 14, py - 1, pz + 7));
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			ctx.runOnClient(mc -> {
				ClientState.qualityFull = quality.equals("full");
				ClientState.qualityLite = false;
				// (the laser picked, as on the wheel: the warm-up builds its passes and the warp's pipelines)
				ClientState.laser = "orrery";
			});
			step("waiting for the chunks");
			try {
				sp.getConnection().waitForChunksRender();
			} catch (Throwable t) {
				ctx.waitTicks(100);
			}
			step("waiting for the passes to be built");
			long wu = System.currentTimeMillis() + 1000L * Long.parseLong(p("warmup", "300"));
			int doneSeen = 0;
			while (doneSeen < 2 && System.currentTimeMillis() < wu) {
				doneSeen = ctx.computeOnClient(mc -> ShaderWarmup.allDone()) ? doneSeen + 1 : 0;
				ctx.waitTicks(doneSeen == 1 ? 20 : 10);
			}
			ctx.waitTicks(20);
			String device = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			rep.append("- device: ").append(device).append('\n');
			rep.append("- mods: ").append(mods()).append("; quality ").append(quality).append("; clouds ").append(p("clouds", "off")).append("; window ").append(w).append('x').append(h)
					.append('\n');
			rep.append(String.format(Locale.ROOT, "- target block (%d, %d, %d) on the test land (ground %d), the eye %d blocks off at y %d looking %d over the ground\n", tx, gy - 1, tz, gy, dist, py,
					aim));
			Path before = shot(ctx, out, "ormachine-before");
			BufferedImage base;
			try {
				base = ImageIO.read(before.toFile());
			} catch (IOException e) {
				throw new java.io.UncheckedIOException(e);
			}

			// ---- the strike, announced to this client alone, and its facts put in its table as a server sends them ----
			step("the strike");
			int id = 4242;
			ctx.runOnClient(mc -> {
				org.lwjgl.opengl.GL11C.glGetError();
				net.minecraft.world.phys.Vec3 me = mc.player.position();
				Net.StrikeFx fx = new Net.StrikeFx(id, Laser.byKey("orrery").index(), tx + 0.5, gy, tz + 0.5, tx, gy - 1, tz, (float) Math.atan2(me.z - tz, me.x - tx), (float) near.seed, 0, 1,
						0, 0f, 52f, (float) me.x, (float) me.y, (float) me.z);
				StrikeShader.begin(fx);
				StrikeShader.putWords(id, OrWords.FACTS_AT, OrFacts.header());
				for (OrFacts.Part part : near.facts()) {
					StrikeShader.putWords(id, OrWords.FACTS_AT + part.at(), part.encode());
				}
				GpuSpans.on = true;
			});
			rep.append("- the strike: seed ").append(near.seed).append(", terrain on, the golden's near case's facts as table words\n");
			// (the boxes given at the strike's start: the renderer is the one OrClient made)
			OrGpuRender gr = ctx.computeOnClient(mc -> OrGpuRender.renderers().get(0));
			long until = System.currentTimeMillis() + 120_000;
			int want = near.boxes.length / 8;
			while (System.currentTimeMillis() < until && ctx.computeOnClient(mc -> gr.onCard()[0] < want || !ShaderWarmup.ready(OrGpuRender.BOX_PIPELINE))) {
				ctx.waitTicks(5);
			}
			int[] card = ctx.computeOnClient(mc -> gr.onCard());
			int[] left = ctx.computeOnClient(mc -> gr.leftOut());
			rep.append("- on the card: ").append(card[0]).append(" boxes (the machine has ").append(want).append("), ").append(left[0]).append(" left out\n\n");
			if (card[0] != want || left[0] != 0) {
				fails.add("the machine's " + want + " boxes: " + card[0] + " on the card, " + left[0] + " left out");
			}

			rep.append("| moment | boxes drawn: frame GPU ms p50 / p95 | without: frame GPU ms p50 / p95 | the boxes' own GPU ms p50 / p95 | frame CPU ms p50 / p95 | pixels the machine changes (rows above 500) | where | GL error |\n|---|---|---|---|---|---|---|---|\n");
			for (float t : times) {
				step("at " + t + " s");
				ctx.runOnClient(mc -> StrikeShader.heldClock = t);
				ctx.waitTicks(20);
				FrameClock.start();
				List<Double> spans = new ArrayList<>();
				for (int i = 0; i < frames; i++) {
					ctx.waitTick();
					String last = ctx.computeOnClient(mc -> GpuSpans.last("orrery")).trim();
					try {
						double v = Double.parseDouble(last);
						if (i >= 5 && !Double.isNaN(v)) {
							spans.add(v);
						}
					} catch (NumberFormatException ignored) {
						// (nan: never read: nothing drawn)
					}
				}
				List<FrameClock.Frame> on = FrameClock.stop();
				int glError = ctx.computeOnClient(mc -> org.lwjgl.opengl.GL11C.glGetError());
				Path withBoxes = shot(ctx, out, String.format(Locale.ROOT, "ormachine-%05.2fs", t));
				ctx.runOnClient(mc -> OrGpuRender.off = true);
				ctx.waitTicks(10);
				FrameClock.start();
				ctx.waitTicks(frames);
				List<FrameClock.Frame> offFrames = FrameClock.stop();
				Path without = shot(ctx, out, String.format(Locale.ROOT, "ormachine-%05.2fs-no-boxes", t));
				ctx.runOnClient(mc -> OrGpuRender.off = false);
				Diff d;
				try {
					d = diff(ImageIO.read(without.toFile()), ImageIO.read(withBoxes.toFile()));
				} catch (IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				double[] gpuOn = on.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray();
				double[] gpuOff = offFrames.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray();
				double[] cpu = on.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray();
				rep.append(String.format(Locale.ROOT, "| %.1f s | %s | %s | %s | %s | %d (%.2f%% of the picture) | %s | %s |\n", t, qs(gpuOn), qs(gpuOff), qs(spans.stream().mapToDouble(Double::doubleValue).toArray()),
						qs(cpu), d.count, 100.0 * d.count / (w * (double) h), d.count == 0 ? "-" : "x " + d.minX + "-" + d.maxX + ", y " + d.minY + "-" + d.maxY,
						glError == 0 ? "none" : String.format("0x%04X", glError)));
				boolean machineShouldBe = t < dev.orbital.orrery.OrGeo.OR_T_SWAP;
				if (machineShouldBe && d.count < 50) {
					fails.add("at " + t + " s the machine changes only " + d.count + " pixels: it is not drawn, or not seen from here");
				}
				if (!machineShouldBe && d.count > 20) {
					fails.add("at " + t + " s, past the swap, the machine still changes " + d.count + " pixels");
				}
				if (glError != 0) {
					fails.add(String.format("at %.1f s the driver read back GL error 0x%04X", t, glError));
				}
			}
			ctx.runOnClient(mc -> {
				StrikeShader.heldClock = Float.NaN;
				StrikeShader.clearAll();
				GpuSpans.on = false;
			});
			ctx.waitTicks(10);
			int[] after = ctx.computeOnClient(mc -> gr.onCard());
			rep.append("\n- after the strike is cleared: ").append(after[0]).append(" boxes and ").append(after[1]).append(" pieces on the card\n");
			if (after[0] != 0 || after[1] != 0) {
				fails.add("StrikeShader.clearAll left " + after[0] + " boxes and " + after[1] + " pieces on the card");
			}
			rep.append("- drawn in the game's solid pass: ").append(gr.solidDraws()).append(" frames; in a pass of its own: ").append(gr.ownDraws()).append("; gave up: ").append(gr.failed()).append('\n');
			if (gr.failed()) {
				fails.add("the renderer gave up (see the log)");
			}
		} catch (Throwable t) {
			fails.add("the test threw: " + t);
			t.printStackTrace();
		}
		StringBuilder logRep = new StringBuilder();
		for (LogCapture.Line l : logs.end()) {
			String all = (l.logger() + " " + l.message() + " " + l.thrown()).toLowerCase(Locale.ROOT);
			boolean ours = l.logger().toLowerCase(Locale.ROOT).contains("orbital") || (all.contains("orbital") && !all.contains("dev.orbital.test"));
			boolean realms = l.logger().startsWith("com.mojang.realmsclient");
			boolean bad = (l.level().equals("ERROR") || l.level().equals("FATAL") || ours) && !realms;
			logRep.append("- ").append(bad ? "**FAIL** " : "").append(l.level()).append(' ').append(l.logger()).append(": ").append(l.message().replace('\n', ' '))
					.append(l.thrown().isEmpty() ? "" : " (" + l.thrown() + ")").append('\n');
			if (bad) {
				fails.add(l.level() + " " + l.logger() + ": " + l.message());
			}
		}
		rep.append("\n## Log (WARN and worse)\n\n").append(logRep.isEmpty() ? "none\n" : logRep);
		rep.append("\n## Result\n\n").append(fails.isEmpty() ? "PASS\n" : "FAIL\n\n- " + String.join("\n- ", fails.subList(0, Math.min(20, fails.size()))) + "\n");
		rep.append("\nNot judged: the look (the screenshots beside this report are for eyes), the shadows, the hold, the rider, entities,"
				+ " Sodium/Iris/Distant Horizons unless the mods line says so.\n");
		try {
			Files.writeString(out.resolve("report.md"), rep.toString());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		System.out.println("[orbital-ormachine] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("ormachine test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	private static float[] parse(String s) {
		String[] a = s.split(",");
		float[] out = new float[a.length];
		for (int i = 0; i < a.length; i++) {
			out[i] = Float.parseFloat(a[i].trim());
		}
		return out;
	}

	/** The golden dump: {@code -Pctest.golden=FILE}, else java/tools/parity/orrery-golden/ found from the output folder (java/build/ctest/NAME). */
	private static Path goldenPath(Path out) {
		String g = p("golden", "");
		if (!g.isEmpty()) {
			return Path.of(g);
		}
		Path java = out.getParent().getParent().getParent();
		return java.resolve("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz");
	}

	private static String qs(double[] v) {
		if (v.length == 0) {
			return "n/a";
		}
		double[] s = v.clone();
		Arrays.sort(s);
		return String.format(Locale.ROOT, "%.2f / %.2f (%d frames)", s[(int) Math.floor(0.5 * (s.length - 1) + 0.5)], s[(int) Math.floor(0.95 * (s.length - 1) + 0.5)], s.length);
	}

	private static Path shot(ClientGameTestContext ctx, Path out, String name) {
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-ormachine] screenshot " + f);
		return f;
	}

	/** How many pixels differ by over 30 (the channels' differences summed) between two pictures, and their bounding box. */
	private record Diff(int count, int minX, int minY, int maxX, int maxY) {}

	/**
	 * The rows from 500 down are left out: the grass and flowers there sway with the game's time, which is not held with the strike's, and
	 * the hand and the hotbar are in them; what is left (the sky, the islands, the machine) is the same picture to the pixel without the boxes.
	 */
	private static final int ROWS = 500;

	private static Diff diff(BufferedImage a, BufferedImage b) {
		int n = 0, minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
		for (int y = 0; y < Math.min(ROWS, b.getHeight()); y++) {
			for (int x = 0; x < b.getWidth(); x++) {
				int p = a.getRGB(x, y), q = b.getRGB(x, y);
				int d = Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
				if (d > 30) {
					n++;
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}
		return new Diff(n, minX, minY, maxX, maxY);
	}

	private static String mods() {
		List<String> l = new ArrayList<>();
		for (String id : new String[] {"sodium", "iris", "distanthorizons", "lithium", "voxy"}) {
			FabricLoader.getInstance().getModContainer(id).ifPresent(m -> l.add(id + " " + m.getMetadata().getVersion().getFriendlyString()));
		}
		return l.isEmpty() ? "none besides Fabric API" : String.join(", ", l);
	}
}
