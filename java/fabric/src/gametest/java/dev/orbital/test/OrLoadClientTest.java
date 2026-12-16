package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Net;
import dev.orbital.client.ClientState;
import dev.orbital.client.GpuSpans;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.orrery.OrCracks;
import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrFacts;
import dev.orbital.orrery.OrFloats;
import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrGoldenFile;
import dev.orbital.orrery.OrStandIn;
import dev.orbital.orrery.OrWords;
import dev.orbital.test.client.FrameClock;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

/**
 * TEST ONLY. The real load of the Orrery's machine and rubble together in a real strike (package E, job E3): the strike announced to the
 * client with the golden's {@code near} facts (as {@code OrMachineClientTest}), the machine's 2,480 boxes posed by {@code OrClient} every frame,
 * and the rubble delivered through the strike's table in batches, the way the server sends it, handed to the renderer by {@code OrClient} itself.
 * Run it with {@code tools/ctest.sh orload [dist=170|50] [mods=DIR]} (key {@code laser=orload}).
 *
 * <p><b>The rubble.</b> Horizon's golden has 44,286 pieces in a case but keeps only every 97th. What is made here: the lips and the eighteen
 * islands' pieces by {@code OrDebris} from the case's own facts (all of the golden's knocks given), which is the real list's first part; then,
 * where the golden's count is not reached ({@code pad}, 1 by default), the rest are the golden's own sampled pieces ({@code near}'s 457: real
 * pieces with their real births, speeds and lives, many of the landing simulation's, which package A makes and this package does not have) repeated, each
 * with its start moved sideways by up to 8 blocks, so the pieces alive at a moment are the golden's mix. The first part is delivered with the
 * strike's start; the rest with the batches that carry the landing simulation's, from 27.5 s.
 *
 * <p>At each moment ({@code times}: 5.5, 24, 31.5, 35.5 s) the strike's clock is held there; what is measured, for the frames of a second or
 * two each: the draw's own GPU span ({@code GpuSpans "orrery"}) with both kinds drawn, with only the rubble, with only the machine; and the
 * frame's GPU time with everything drawn and with nothing ({@code OrGpuRender.off}).
 */
public class OrLoadClientTest implements FabricClientGameTest {
	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-orload] step: " + s);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (!p("laser", "").equals("orload")) {
			return;
		}
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		String quality = p("quality", "fast");
		float[] times = parse(p("times", "5.5,24,31.5,35.5"));
		int frames = Integer.parseInt(p("frames", "40"));
		int dist = Integer.parseInt(p("dist", "170")), aim = Integer.parseInt(p("aim", "45"));
		boolean pad = !p("pad", "1").equals("0");
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# The machine and the rubble together in a strike (OrLoadClientTest, job E3)\n\n");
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
		// ---- the rubble ----
		long made0 = System.nanoTime();
		float[] real = generated(near);
		int goldenCount = 44_286;
		float[] sampled = sampledPieces(golden);
		float[] all = real;
		int padFrom = real.length / 14;
		if (pad && real.length / 14 < goldenCount) {
			all = padded(real, sampled, goldenCount);
		}
		double madeMs = (System.nanoTime() - made0) / 1e6;
		rep.append(String.format(Locale.ROOT, "- the rubble: %d pieces by OrDebris (the lips and the eighteen islands, in %.0f ms), %d of the golden's own sampled pieces repeated to bring it to %d (the golden's count)%s\n",
				real.length / 14, madeMs, (all.length - real.length) / 14, all.length / 14, pad ? "" : " [padding off: only the real part]"));
		for (float t : times) {
			rep.append(String.format(Locale.ROOT, "  - alive at %.1f s: %d of the first %d, %d of all %d\n", t, alive(real, t), real.length / 14, alive(all, t), all.length / 14));
		}
		rep.append('\n');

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
			mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		});
		float[] allF = all;
		int firstBatchPieces = padFrom;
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
			rep.append("- mods: ").append(mods()).append("; quality ").append(quality).append("; window ").append(w).append('x').append(h).append('\n');
			rep.append(String.format(Locale.ROOT, "- target block (%d, %d, %d) on the test land (ground %d), the eye %d blocks off at y %d looking %d over the ground\n", tx, gy - 1, tz, gy, dist, py, aim));
			boolean pipes = ctx.computeOnClient(mc -> OrGpuRender.pipelinesReady());
			rep.append("- the boxes' and the rubble's pipelines built before the strike, by picking the laser: ").append(pipes).append('\n');
			if (!pipes) {
				fails.add("the pipelines were not built by picking the laser");
			}

			step("the strike");
			int id = 4343;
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
			OrGpuRender gr = ctx.computeOnClient(mc -> OrGpuRender.renderers().get(0));
			int boxes = near.boxes.length / 8;
			long until = System.currentTimeMillis() + 120_000;
			while (System.currentTimeMillis() < until && ctx.computeOnClient(mc -> gr.onCard()[0] < boxes)) {
				ctx.waitTicks(5);
			}
			// (the generated part of the rubble goes with the strike's first batches: all at once, as the plan makes the islands' in its first seconds)
			List<OrFacts.Rubble> batches = OrFacts.split(allF);
			int delivered = 0;
			rep.append("| moment | on the card | alive | the draw's GPU ms p50 / p95 | rubble only | machine only | frame GPU ms: all drawn | none drawn | frame CPU ms p50 / p95 | pixels the machine and rubble change (rows above 500) | GL error |\n|---|---|---|---|---|---|---|---|---|---|---|\n");
			for (float t : times) {
				step("at " + t + " s");
				ctx.runOnClient(mc -> StrikeShader.heldClock = t);
				// the batches due: the generated part now, the rest with the landing simulation's, from 27.5 s
				int due = batchesDue(allF, batches, t, firstBatchPieces);
				for (int k = delivered; k < due; k++) {
					OrFacts.Rubble b = batches.get(k);
					ctx.runOnClient(mc -> StrikeShader.putWords(id, OrWords.FACTS_AT + b.at(), b.encode()));
				}
				delivered = Math.max(delivered, due);
				int want = due == batches.size() ? allF.length / 14 : Math.min(allF.length / 14, due * OrWords.BATCH_PIECES);
				long wait = System.currentTimeMillis() + 90_000;
				while (System.currentTimeMillis() < wait && ctx.computeOnClient(mc -> gr.onCard()[1]) < want) {
					ctx.waitTicks(5);
				}
				int onCard = ctx.computeOnClient(mc -> gr.onCard()[1]);
				if (onCard != want) {
					fails.add(String.format(Locale.ROOT, "at %.1f s the card holds %d pieces, not the %d delivered", t, onCard, want));
				}
				ctx.waitTicks(20);
				// the rubble's clock is the strike's own (the clock held), past the swap too
				float drawnAt = ctx.computeOnClient(mc -> gr.debrisClock());
				if (Math.abs(drawnAt - t) > 0.02f) {
					fails.add(String.format(Locale.ROOT, "at %.2f s the rubble's clock is %.3f", t, drawnAt));
				}
				double[] both = measure(ctx, frames, false, false, false);
				double[] pieces = measure(ctx, frames, true, false, false);
				double[] machine = measure(ctx, frames, false, true, false);
				List<FrameClock.Frame> onFrames = lastFrames;
				int glError = ctx.computeOnClient(mc -> org.lwjgl.opengl.GL11C.glGetError());
				ctx.runOnClient(mc -> OrGpuRender.noBoxes = OrGpuRender.noPieces = false);
				Path shot = shot(ctx, out, String.format(Locale.ROOT, "orload-%05.2fs", t));
				double[] none = measure(ctx, frames, false, false, true);
				Path shotNone = shot(ctx, out, String.format(Locale.ROOT, "orload-%05.2fs-none", t));
				ctx.runOnClient(mc -> OrGpuRender.off = false);
				Diff d;
				try {
					d = diff(ImageIO.read(shotNone.toFile()), ImageIO.read(shot.toFile()));
				} catch (IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				rep.append(String.format(Locale.ROOT, "| %.1f s | %d pieces, %d boxes | %d | %s | %s | %s | %s | %s | %s | %s | %s |\n", t, onCard, boxes, alive(Arrays.copyOf(allF, want * 14), t),
						q(both, 0, 1), q(pieces, 0, 1), q(machine, 0, 1), q(both, 2, 3), q(none, 2, 3), q(both, 4, 5),
						d.count == 0 ? "nothing changed" : d.count + " px changed, x " + d.minX + "-" + d.maxX + ", y " + d.minY + "-" + d.maxY, glError == 0 ? "none" : String.format("0x%04X", glError)));
				if (glError != 0) {
					fails.add(String.format(Locale.ROOT, "at %.1f s the driver read back GL error 0x%04X", t, glError));
				}
				if (onFrames.isEmpty()) {
					fails.add("no frames timed at " + t);
				}
			}
			ctx.runOnClient(mc -> {
				StrikeShader.heldClock = Float.NaN;
				StrikeShader.clearAll();
				GpuSpans.on = false;
				OrGpuRender.off = false;
			});
			ctx.waitTicks(10);
			int[] after = ctx.computeOnClient(mc -> gr.onCard());
			int alive = ctx.computeOnClient(mc -> OrGpuRender.buffersAlive());
			rep.append("\n- after the strike is cleared: ").append(after[0]).append(" boxes and ").append(after[1]).append(" pieces on the card; the renderer's texel buffers: ")
					.append(alive).append('\n');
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
			String all2 = (l.logger() + " " + l.message() + " " + l.thrown()).toLowerCase(Locale.ROOT);
			boolean ours = l.logger().toLowerCase(Locale.ROOT).contains("orbital") || (all2.contains("orbital") && !all2.contains("dev.orbital.test"));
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
		rep.append("\nNot judged: the look (the screenshots beside this report are for eyes).\n");
		try {
			Files.writeString(out.resolve("report.md"), rep.toString());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		System.out.println("[orbital-orload] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("orload test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	private List<FrameClock.Frame> lastFrames = List.of();

	/**
	 * Frames timed with the kinds drawn as asked ({@code onlyPieces}: the machine left undrawn; {@code onlyMachine}: the rubble; {@code none}:
	 * neither, {@code OrGpuRender.off}): the draw's span p50 / p95, the frame's GPU p50 / p95 and its CPU p50 / p95, in ms.
	 */
	private double[] measure(ClientGameTestContext ctx, int frames, boolean onlyPieces, boolean onlyMachine, boolean none) {
		ctx.runOnClient(mc -> {
			OrGpuRender.noBoxes = onlyPieces;
			OrGpuRender.noPieces = onlyMachine;
			OrGpuRender.off = none;
		});
		ctx.waitTicks(10);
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
		lastFrames = on;
		double[] gpu = on.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray();
		double[] cpu = on.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray();
		double[] sp = spans.stream().mapToDouble(Double::doubleValue).toArray();
		return new double[] {quantile(sp, 0.5), quantile(sp, 0.95), quantile(gpu, 0.5), quantile(gpu, 0.95), quantile(cpu, 0.5), quantile(cpu, 0.95), sp.length, gpu.length};
	}

	private static double quantile(double[] v, double f) {
		if (v.length == 0) {
			return Double.NaN;
		}
		double[] s = v.clone();
		Arrays.sort(s);
		return s[(int) Math.floor(f * (s.length - 1) + 0.5)];
	}

	private static String q(double[] m, int a, int b) {
		return Double.isNaN(m[a]) ? "n/a" : String.format(Locale.ROOT, "%.2f / %.2f", m[a], m[b]);
	}

	/** How many batches of {@code all} the strike has sent by {@code t}: the generated part's from the start, the rest as the landing simulation's, from 27.5 s. */
	private static int batchesDue(float[] all, List<OrFacts.Rubble> batches, float t, int generated) {
		int first = (generated + OrWords.BATCH_PIECES - 1) / OrWords.BATCH_PIECES;
		if (t >= 27.5f) {
			return batches.size();
		}
		// (the batch that holds the generated part's last pieces holds the first of the rest: sent with it, in whole, at the start)
		return Math.min(first, batches.size());
	}

	// ---- the rubble ----

	/** The lips and the eighteen islands' pieces from the golden case's facts, as {@code OrDebrisTest} makes them (its knocks all given). */
	private static float[] generated(OrGoldenFile.Case c) {
		int[] origin = {c.origin[0], c.origin[1] - 1, c.origin[2]};
		OrGeo walkGeo = OrGeo.of(origin, c.player, (float) c.seed, c.terrain);
		for (OrFacts.Part part : c.facts()) {
			if (!(part instanceof OrFacts.Cracks)) {
				walkGeo.apply(part);
			}
		}
		OrCracks.Walk walk = new OrCracks.Walk();
		for (int part = 0; part < OrCracks.PARTS; part++) {
			walk.part(walkGeo, part);
		}
		OrCracks.Cracks cracks = walk.finish(walkGeo);
		OrGeo fresh = OrGeo.of(origin, c.player, (float) c.seed, c.terrain);
		fresh.setCracks(cracks);
		OrFloats out = new OrFloats();
		OrDebris.lips(fresh, out);
		OrGeo g = OrGeo.of(origin, c.player, (float) c.seed, c.terrain);
		for (OrFacts.Part part : c.facts()) {
			if (part instanceof OrFacts.Land || part instanceof OrFacts.Gears) {
				g.apply(part);
			}
		}
		OrStandIn.install(g);
		g.setCracks(cracks);
		for (float[] k : c.knocks) {
			g.addKnock((int) k[0], new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
		}
		for (int i = 0; i < OrGeo.OR_N; i++) {
			OrDebris.island(g, i, out);
		}
		return out.toArray();
	}

	/** The golden's sampled pieces of the {@code near} case (every 97th, 14 floats each). */
	private static float[] sampledPieces(Path golden) {
		TreeMap<Integer, float[]> m = new TreeMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(golden), 1 << 16), StandardCharsets.UTF_8), 1 << 16)) {
			boolean in = false;
			for (String line; (line = r.readLine()) != null;) {
				if (line.startsWith("case ")) {
					if (in) {
						break;
					}
					in = line.split(" ")[1].equals("near");
				} else if (in && line.startsWith("d ")) {
					String[] t = line.split(" ");
					m.computeIfAbsent(Integer.parseInt(t[1]), k -> new float[14])[Integer.parseInt(t[2])] = Float.intBitsToFloat((int) Long.parseLong(t[3], 16));
				}
			}
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		float[] out = new float[m.size() * 14];
		int i = 0;
		for (float[] p : m.values()) {
			System.arraycopy(p, 0, out, i++ * 14, 14);
		}
		return out;
	}

	/** {@code real} and, after it, the sampled pieces repeated (starts moved sideways by up to 8 blocks) up to {@code total} pieces. */
	private static float[] padded(float[] real, float[] sampled, int total) {
		int have = real.length / 14, ns = sampled.length / 14;
		float[] out = Arrays.copyOf(real, total * 14);
		Random rnd = new Random(97);
		for (int i = have; i < total; i++) {
			int s = (i - have) % ns;
			System.arraycopy(sampled, s * 14, out, i * 14, 14);
			out[i * 14] += (rnd.nextFloat() - 0.5f) * 16f;
			out[i * 14 + 2] += (rnd.nextFloat() - 0.5f) * 16f;
		}
		return out;
	}

	private static int alive(float[] pieces, float t) {
		int n = 0;
		for (int i = 0; i + 14 <= pieces.length; i += 14) {
			if (pieces[i + 3] <= t && t < pieces[i + 3] + pieces[i + 12]) {
				n++;
			}
		}
		return n;
	}

	// ---- shared ----

	private static float[] parse(String s) {
		String[] a = s.split(",");
		float[] out = new float[a.length];
		for (int i = 0; i < a.length; i++) {
			out[i] = Float.parseFloat(a[i].trim());
		}
		return out;
	}

	private static Path goldenPath(Path out) {
		String g = p("golden", "");
		if (!g.isEmpty()) {
			return Path.of(g);
		}
		Path java = out.getParent().getParent().getParent();
		return java.resolve("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz");
	}

	private static Path shot(ClientGameTestContext ctx, Path out, String name) {
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-orload] screenshot " + f);
		return f;
	}

	/** How many pixels differ by over 30 (the channels' differences summed) between two pictures, and their bounding box. */
	private record Diff(int count, int minX, int minY, int maxX, int maxY) {}

	private static Diff diff(BufferedImage a, BufferedImage b) {
		int n = 0, minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
		for (int y = 0; y < Math.min(500, b.getHeight()); y++) {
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
