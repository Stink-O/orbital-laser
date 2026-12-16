package dev.orbital.test;

import dev.orbital.client.GpuSpans;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrMachine;
import dev.orbital.orrery.OrRender;
import dev.orbital.test.client.FrameClock;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

/**
 * TEST ONLY. Package E's feasibility spike for the Orrery's boxes and rubble ({@code OrGpuRender}), in a real frame: the real client on a
 * generated world, offscreen, run with {@code tools/ctest.sh orrender} (key {@code laser=orrender}; {@code ClientStrikeTest} stands aside).
 * <ol>
 * <li><b>The spike:</b> one copper box turned 35 degrees, then one dirt piece beside it, given to a renderer; a screenshot before, after
 *   the box and after the piece. What changed between them is found by comparing pixels: where it is on the screen, how big, what colour
 *   (copper's, dirt's). That the box and the piece are drawn, in the solid pass or the fallback, and where they are: not how they look.</li>
 * <li><b>The load</b> ({@code load}, 1 by default): the engine's own limits, synthetic: 2,600 boxes in 186 groups of the machine's palette,
 *   posed afresh every tick, and 50,000 pieces of the rubble's palette in flight on a clock; four phases of 100 ticks (nothing, the boxes,
 *   the pieces, both), each with the frame's GPU time (the card's timestamps, FrameClock) and the renderer's own draw span.</li>
 * </ol>
 * Everything is in {@code build/ctest/NAME/report.md}; any ERROR in the log, or a WARN of the mod's, fails the run.
 */
public class OrRenderClientTest implements FabricClientGameTest {
	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static volatile String step = "starting";

	private static void step(String s) {
		step = s;
		System.out.println("[orbital-orrender] step: " + s);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (!p("laser", "").equals("orrender")) {
			return;
		}
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		boolean load = p("load", "0").equals("1");
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# Orrery boxes and rubble in a real frame (OrRenderClientTest)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(Integer.parseInt(p("rd", "12")));
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
		});
		OrGpuRender[] render = new OrGpuRender[1];
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			step("setting the scene");
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode creative @a");
			server.runCommand("weather clear");
			// the player on a small stone platform high over the land, looking along +z at the sky: nothing but sky behind what is drawn
			int py = 120;
			server.runCommand("tp @a 0.5 " + py + " 0.5 0 0");
			server.runOnServer(s -> {
				for (int cx = -2; cx <= 2; cx++) {
					for (int cz = -2; cz <= 2; cz++) {
						s.overworld().getChunk(cx, cz);
					}
				}
			});
			try {
				sp.getConnection().waitForChunksDownload(600);
			} catch (AssertionError e) {
				rep.append("- not every chunk had arrived after 30 s; went on\n");
			}
			ctx.waitTicks(10);
			// (3 by 3 under the player: a wider one hides what is drawn below the horizon, 3 blocks under the eye, out to 8 blocks and more)
			server.runCommand("fill -1 " + (py - 1) + " -1 1 " + (py - 1) + " 1 minecraft:stone");
			server.runCommand("tp @a 0.5 " + py + " 0.5 0 0");
			ctx.waitTicks(20);
			double ax = 0.5, ay = py + 1.62, az = 8.5;

			step("the renderer");
			ctx.runOnClient(mc -> {
				render[0] = new OrGpuRender();
				GpuSpans.on = true;
			});
			OrGpuRender r = render[0];
			String device = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			rep.append("- device: ").append(device).append('\n');
			rep.append("- mods: ").append(mods()).append('\n');
			rep.append("- eye (0.5, ").append(String.format(Locale.ROOT, "%.2f", ay)).append(", 0.5) looking along +z; the anchor 8 blocks ahead; window ")
					.append(w).append('x').append(h).append("\n\n");
			Path shot0 = shot(ctx, out, "orrender-0-before");

			// ---- the spike: one box, then one piece ----
			step("one box");
			float s = (float) Math.sin(Math.toRadians(17.5)), c = (float) Math.cos(Math.toRadians(17.5));
			ctx.runOnClient(mc -> {
				r.setBoxes(OrRender.Palette.plain(List.of("minecraft:copper_block")), new float[] {0, 0, 0, 1, 1, 1, 0, 0});
				// (given every frame in the game; the renderer draws the last it was given)
				r.setBoxPoses(ax, ay, az, new float[] {0, 0, 0, 0, s, 0, c, 0});
			});
			waitOnCard(ctx, r, 1, 0, fails);
			ctx.waitTicks(10);
			Path shot1 = shot(ctx, out, "orrender-1-box");

			step("one piece");
			ctx.runOnClient(mc -> {
				// a dirt piece 3 blocks to the left of the box's middle (+x is the player's left facing +z), a block across, turning slowly, still
				r.setDebris(ax, ay, az, OrDebris.palette(), new float[] {3, 0, 0, 0, 0, 0, 0, 0, 1f, 0.3f, 0, -1.0e9f, 100f, 0f});
				r.setDebrisClock(1.0f);
			});
			waitOnCard(ctx, r, 1, 1, fails);
			ctx.waitTicks(10);
			Path shot2 = shot(ctx, out, "orrender-2-piece");

			Diff box = diff(shot0, shot1);
			Diff piece = diff(shot1, shot2);
			rep.append("## The spike (one box, one piece)\n\n");
			rep.append("- the box: ").append(box).append('\n');
			rep.append("- the piece: ").append(piece).append("\n\n");
			double cx = w / 2.0, cy = h / 2.0;
			if (box.count < 1500 || box.count > 60000) {
				fails.add("the box changed " + box.count + " pixels (1,500 to 60,000 expected)");
			} else {
				if (Math.abs(box.centreX() - cx) > 60 || Math.abs(box.centreY() - cy) > 60) {
					fails.add("the box is not where it should be: centre " + box.centreX() + ", " + box.centreY() + " against " + cx + ", " + cy);
				}
				// (copper: red over green over blue, in daylight)
				if (!(box.meanR > box.meanG + 10 && box.meanG > box.meanB + 5)) {
					fails.add("the box is not copper-coloured: mean rgb " + box.meanR + ", " + box.meanG + ", " + box.meanB);
				}
			}
			if (piece.count < 300 || piece.count > 20000) {
				fails.add("the piece changed " + piece.count + " pixels (300 to 20,000 expected)");
			} else {
				// 3 blocks to the left at 8 blocks, a focal length of 514 px: about 190 px left of the middle
				if (Math.abs(piece.centreX() - (cx - 193)) > 60 || Math.abs(piece.centreY() - cy) > 60) {
					fails.add("the piece is not where it should be: centre " + piece.centreX() + ", " + piece.centreY() + " against " + (cx - 193) + ", " + cy);
				}
				// (dirt: brown, red over green over blue)
				if (!(piece.meanR > piece.meanB + 15)) {
					fails.add("the piece is not dirt-coloured: mean rgb " + piece.meanR + ", " + piece.meanG + ", " + piece.meanB);
				}
			}

			// ---- the box renderer's behaviours, scene by scene (job E2) ----
			if (!p("checks", "1").equals("0")) {
				step("the checks");
				ctx.runOnClient(mc -> r.clear());
				ctx.waitTicks(5);
				OrBoxChecks.run(ctx, server, r, out, ax, ay, az, rep, fails);
				ctx.runOnClient(mc -> r.clear());
				ctx.waitTicks(5);
			}

			// ---- the load ----
			if (load) {
				step("the load: baseline");
				ctx.runOnClient(mc -> r.clear());
				ctx.waitTicks(10);
				rep.append("## What it costs (the engine's limits, synthetic; ").append(100).append(" ticks a phase)\n\n");
				rep.append("| phase | what | n | p50 | p95 | max |\n|---|---|---|---|---|---|\n");
				phase(ctx, r, rep, "nothing", ax, ay, az, false, false, fails);
				phase(ctx, r, rep, "2,600 boxes", ax, ay, az, true, false, fails);
				phase(ctx, r, rep, "50,000 pieces", ax, ay, az, false, true, fails);
				phase(ctx, r, rep, "both", ax, ay, az, true, true, fails);
				shot(ctx, out, "orrender-3-load");
			}
			rep.append("\n- drawn in the game's solid pass: ").append(r.solidDraws()).append(" frames; in a pass of its own (fallback / shader pack): ")
					.append(r.ownDraws()).append(" frames; the renderer gave up: ").append(r.failed()).append('\n');
			if (r.failed()) {
				fails.add("the renderer gave up (see the log)");
			}
			if (r.solidDraws() + r.ownDraws() == 0) {
				fails.add("nothing was drawn");
			}
			ctx.runOnClient(mc -> {
				r.clear();
				GpuSpans.on = false;
			});
			ctx.waitTicks(5);
			int[] left = ctx.computeOnClient(mc -> r.onCard());
			if (left[0] != 0 || left[1] != 0) {
				fails.add("clear() left " + left[0] + " boxes and " + left[1] + " pieces on the card");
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
		try {
			Files.writeString(out.resolve("report.md"), rep.toString());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		System.out.println("[orbital-orrender] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("orrender test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	/** Waits (ticks, 120 s at most) for the renderer to hold this many boxes and pieces on the card and for their pipelines to be built. */
	private static void waitOnCard(ClientGameTestContext ctx, OrGpuRender r, int boxes, int pieces, List<String> fails) {
		long until = System.currentTimeMillis() + 120_000;
		while (System.currentTimeMillis() < until) {
			ctx.waitTicks(5);
			boolean ok = ctx.computeOnClient(mc -> {
				int[] n = r.onCard();
				return n[0] >= boxes && n[1] >= pieces && (boxes == 0 || ShaderWarmup.ready(OrGpuRender.BOX_PIPELINE))
						&& (pieces == 0 || ShaderWarmup.ready(OrGpuRender.PIECE_PIPELINE));
			});
			if (ok) {
				return;
			}
		}
		fails.add("the renderer did not get " + boxes + " boxes and " + pieces + " pieces on the card (and their pipelines built) in 120 s");
	}

	/** One phase of the load: 100 ticks with this much given, posed or clocked afresh every tick, the frames timed. */
	private static void phase(ClientGameTestContext ctx, OrGpuRender r, StringBuilder rep, String what, double ax, double ay, double az, boolean boxes, boolean pieces,
			List<String> fails) {
		step("the load: " + what);
		Random rnd = new Random(7);
		int groups = OrMachine.GROUPS;
		ctx.runOnClient(mc -> {
			r.clear();
			if (boxes) {
				float[] b = new float[2600 * 8];
				for (int i = 0; i < 2600; i++) {
					int g = i % groups;
					b[i * 8] = (rnd.nextFloat() - 0.5f) * 20f;
					b[i * 8 + 1] = (rnd.nextFloat() - 0.5f) * 20f;
					b[i * 8 + 2] = (rnd.nextFloat() - 0.5f) * 20f;
					b[i * 8 + 3] = 0.3f + rnd.nextFloat() * 1.7f;
					b[i * 8 + 4] = 0.3f + rnd.nextFloat() * 1.7f;
					b[i * 8 + 5] = 0.3f + rnd.nextFloat() * 1.7f;
					b[i * 8 + 6] = rnd.nextInt(OrMachine.PALETTE.size());
					b[i * 8 + 7] = g;
				}
				r.setBoxes(OrMachine.palette(), b);
			}
			if (pieces) {
				float[] pc = new float[50_000 * 14];
				for (int i = 0; i < 50_000; i++) {
					int o = i * 14;
					pc[o] = (rnd.nextFloat() - 0.5f) * 30f;
					pc[o + 1] = (rnd.nextFloat() - 0.5f) * 6f;
					pc[o + 2] = (rnd.nextFloat() - 0.5f) * 30f;
					pc[o + 3] = rnd.nextFloat() * 2f; // born
					pc[o + 4] = (rnd.nextFloat() - 0.5f) * 16f;
					pc[o + 5] = 6f + rnd.nextFloat() * 14f;
					pc[o + 6] = (rnd.nextFloat() - 0.5f) * 16f;
					pc[o + 7] = 20f;
					pc[o + 8] = 0.3f + rnd.nextFloat() * 0.9f;
					pc[o + 9] = (rnd.nextFloat() - 0.5f) * 6f;
					pc[o + 10] = rnd.nextInt(OrDebris.BLOCKS.size());
					pc[o + 11] = -1.62f; // the platform's top, from the anchor
					pc[o + 12] = 12f;
					pc[o + 13] = (i & 1) == 0 ? 0f : 0.15f;
				}
				r.setDebris(ax, ay, az, OrDebris.palette(), pc);
				r.setDebrisClock(2.0f);
			}
		});
		if (boxes || pieces) {
			waitOnCard(ctx, r, boxes ? 1 : 0, pieces ? 1 : 0, fails);
		}
		ctx.waitTicks(10);
		FrameClock.start();
		List<Double> spans = new ArrayList<>();
		for (int t = 0; t < 100; t++) {
			int tick = t;
			ctx.runOnClient(mc -> {
				if (boxes) {
					r.setBoxPoses(ax, ay, az, poses(groups, tick));
				}
				if (pieces) {
					// (the clock goes round the window where most are in the air: 1.5 to 3.5 s)
					r.setDebrisClock(1.5f + (tick * 0.05f) % 2.0f);
				}
			});
			ctx.waitTick();
			String last = ctx.computeOnClient(mc -> GpuSpans.last("orrery")).trim();
			try {
				double v = Double.parseDouble(last);
				if (!Double.isNaN(v) && tick >= 5) {
					spans.add(v);
				}
			} catch (NumberFormatException ignored) {
				// (nan: never read)
			}
		}
		List<FrameClock.Frame> frames = FrameClock.stop();
		rep.append(row(what, "frame GPU ms", frames.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray()));
		rep.append(row(what, "the draw's GPU ms (GpuSpans orrery)", spans.stream().mapToDouble(Double::doubleValue).toArray()));
		rep.append(row(what, "frame CPU ms", frames.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray()));
	}

	/** Every group turning about the vertical at its own rate, on a ring of radius 25 round the anchor. */
	private static float[] poses(int groups, int tick) {
		float[] p = new float[groups * 8];
		for (int g = 0; g < groups; g++) {
			double a = g * 0.31 + tick * 0.02;
			double turn = tick * 0.03 * (1 + g % 5);
			p[g * 8] = (float) (Math.cos(a) * 25.0);
			p[g * 8 + 1] = (float) (Math.sin(g * 1.7) * 8.0);
			p[g * 8 + 2] = (float) (Math.sin(a) * 25.0);
			p[g * 8 + 4] = (float) Math.sin(turn / 2);
			p[g * 8 + 6] = (float) Math.cos(turn / 2);
			p[g * 8 + 7] = (g % 7 == 0) ? 0.5f : 0f;
		}
		return p;
	}

	private static String row(String phase, String what, double[] v) {
		if (v.length == 0) {
			return "| " + phase + " | " + what + " | 0 | | | |\n";
		}
		double[] s = v.clone();
		Arrays.sort(s);
		return String.format(Locale.ROOT, "| %s | %s | %d | %.3f | %.3f | %.3f |\n", phase, what, s.length, q(s, 0.5), q(s, 0.95), s[s.length - 1]);
	}

	private static double q(double[] s, double f) {
		return s[Math.min(s.length - 1, (int) Math.floor(f * (s.length - 1) + 0.5))];
	}

	private static Path shot(ClientGameTestContext ctx, Path out, String name) {
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-orrender] screenshot " + f);
		return f;
	}

	/** The pixels that changed between two pictures (a sum of the channels' differences over 30): how many, their bounding box and their mean colour in the second. */
	private record Diff(int count, int minX, int minY, int maxX, int maxY, double meanR, double meanG, double meanB) {
		double centreX() {
			return (minX + maxX) / 2.0;
		}

		double centreY() {
			return (minY + maxY) / 2.0;
		}

		@Override
		public String toString() {
			return count == 0 ? "nothing changed" : String.format(Locale.ROOT, "%d pixels changed, in x %d-%d y %d-%d (centre %.0f, %.0f), mean colour rgb %.0f, %.0f, %.0f", count, minX, maxX,
					minY, maxY, centreX(), centreY(), meanR, meanG, meanB);
		}
	}

	private static Diff diff(Path a, Path b) throws IOException {
		BufferedImage x = ImageIO.read(a.toFile()), y = ImageIO.read(b.toFile());
		int n = 0, minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
		double r = 0, g = 0, bl = 0;
		for (int j = 0; j < y.getHeight(); j++) {
			for (int i = 0; i < y.getWidth(); i++) {
				int p = x.getRGB(i, j), q = y.getRGB(i, j);
				int d = Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
				if (d > 30) {
					n++;
					minX = Math.min(minX, i);
					minY = Math.min(minY, j);
					maxX = Math.max(maxX, i);
					maxY = Math.max(maxY, j);
					r += (q >> 16) & 255;
					g += (q >> 8) & 255;
					bl += q & 255;
				}
			}
		}
		return new Diff(n, minX, minY, maxX, maxY, n == 0 ? 0 : r / n, n == 0 ? 0 : g / n, n == 0 ? 0 : bl / n);
	}

	private static String mods() {
		List<String> l = new ArrayList<>();
		for (String id : new String[] {"sodium", "iris", "distanthorizons", "lithium", "voxy"}) {
			FabricLoader.getInstance().getModContainer(id).ifPresent(m -> l.add(id + " " + m.getMetadata().getVersion().getFriendlyString()));
		}
		return l.isEmpty() ? "none besides Fabric API" : String.join(", ", l);
	}
}
