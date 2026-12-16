package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Net;
import dev.orbital.client.ClientState;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.render.OrFlight;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrFacts;
import dev.orbital.orrery.OrGoldenFile;
import dev.orbital.orrery.OrRender;
import dev.orbital.orrery.OrWords;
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
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

/**
 * TEST ONLY. The Orrery's rubble and the lifetimes of everything the renderer holds, in a real frame (package E, job E3). Run it with
 * {@code tools/ctest.sh orrubble [phases=warm,flight,blocks,life] [mods=DIR]} (key {@code laser=orrubble}; {@code ClientStrikeTest} stands
 * aside). The renderer is the game's own ({@code OrGpuRender.renderers().get(0)}, the one {@code OrClient} gives the strike's calls to).
 *
 * <ul>
 * <li><b>warm:</b> before the laser is picked the boxes' and the rubble's pipelines are not built; picking the Orrery builds them (the wheel's
 *   path: {@code ClientState.laser}); then a set given is drawn from the first frame it is on the card, and the first draw takes no longer than
 *   any other (the driver has finished the programs).</li>
 * <li><b>flight:</b> three pieces in a sky with nothing behind them, a screenshot at each of a dozen moments of their flights (not yet
 *   there, just born, in flight, landing, lying, shrinking, gone), each compared with the fork's own flight ({@code OrFlight.state}, held to
 *   the fork's shader in {@code OrFlightTest}): where the piece's cube is on the screen (its eight corners projected, so its place, size and
 *   turn at once) and nothing drawn anywhere else.</li>
 * <li><b>blocks:</b> each of the rubble's palette blocks as a piece a block across and not turned, beside the same block really in the world
 *   in the same place: the same picture, pixel for pixel but the edges (the atlas face each side shows, the way up, the tint, the shade, the
 *   light); water and leaves, which the world draws otherwise, by their colour.</li>
 * <li><b>life:</b> every way a held set goes, counted in the card's buffers: a second strike, {@code /orbital stop}, the strike's end (the boxes
 *   stay, hidden until the wreck poses them again), leaving the world, another dimension.</li>
 * </ul>
 * What it cannot say: whether any of it looks right to a player; the screenshots are for eyes.
 */
public class OrRubbleClientTest implements FabricClientGameTest {
	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-orrubble] step: " + s);
	}

	private ClientGameTestContext ctx;
	private Path out;
	private StringBuilder rep;
	private List<String> fails;
	private OrGpuRender r;
	private int w, h;

	@Override
	public void runTest(ClientGameTestContext c) {
		if (!p("laser", "").equals("orrubble")) {
			return;
		}
		ctx = c;
		out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		w = Integer.parseInt(p("w", "1280"));
		h = Integer.parseInt(p("h", "720"));
		List<String> phases = Arrays.asList(p("phases", "warm,flight,blocks,life").split(","));
		LogCapture logs = LogCapture.install();
		logs.begin();
		fails = new ArrayList<>();
		rep = new StringBuilder("# The Orrery's rubble and lifetimes in a real frame (OrRubbleClientTest, job E3)\n\n");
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
			mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		});
		try {
			Path golden = goldenPath(out);
			OrGoldenFile.Case near = OrGoldenFile.read(golden, "near");
			if (near == null) {
				throw new AssertionError("no near case in " + golden);
			}
			boolean lifeLeaves = false;
			try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
				TestServerContext server = sp.getServer();
				scene(sp, server);
				r = ctx.computeOnClient(mc -> OrGpuRender.renderers().get(0));
				String device = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
				rep.append("- device: ").append(device).append('\n');
				rep.append("- mods: ").append(mods()).append("; window ").append(w).append('x').append(h).append("; the renderer is the game's own (OrClient's)\n\n");
				if (phases.contains("warm")) {
					warm();
				}
				if (phases.contains("flight") || phases.contains("blocks")) {
					server.runCommand("tick freeze");
					server.runCommand("time set 6000");
					ctx.waitTicks(20);
					baseline = image(shot("orrubble-sky"));
				}
				if (phases.contains("flight")) {
					flight();
				}
				if (phases.contains("blocks")) {
					blocks(server);
				}
				if (phases.contains("life")) {
					lifeInWorld(near, server);
					lifeLeaves = true;
				}
			}
			if (lifeLeaves) {
				afterLeaving();
				if (!p("dimension", "1").equals("0")) {
					try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
						lifeDimension(sp, near);
					}
				}
			}
			int alive = ctx.computeOnClient(mc -> OrGpuRender.buffersAlive());
			rep.append("\n- at the end of the run the renderers hold ").append(alive).append(" texel buffers on the card; the renderer drew ").append(r.solidDraws())
					.append(" frames in the game's solid pass and ").append(r.ownDraws()).append(" in a pass of its own; gave up: ").append(r.failed()).append('\n');
			if (alive != 0) {
				fails.add("the run ended with " + alive + " texel buffers still held");
			}
			if (r.failed()) {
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
		rep.append("\n## Result\n\n").append(fails.isEmpty() ? "PASS\n" : "FAIL\n\n- " + String.join("\n- ", fails.subList(0, Math.min(25, fails.size()))) + "\n");
		rep.append("\nNot judged: how it looks (the screenshots beside this report are for eyes).\n");
		try {
			Files.writeString(out.resolve("report.md"), rep.toString());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		System.out.println("[orbital-orrubble] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("orrubble test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	// ---- the scene: the player high over the land on a small platform looking along +z at the sky ----

	/** The eye and the anchor: as OrBoxChecks's, so its {@code px} projects a point of the scene (from the anchor) to the picture. */
	static final int PY = 120;
	static final double AX = 0.5, AY = PY + 1.62, AZ = 8.5;
	private BufferedImage baseline;

	private void scene(TestSingleplayerContext sp, TestServerContext server) {
		step("setting the scene");
		server.runCommand("time set 6000");
		server.runCommand("gamemode creative @a");
		server.runCommand("weather clear");
		server.runCommand("tp @a 0.5 " + PY + " 0.5 0 0");
		server.runOnServer(s -> {
			for (int cx = -3; cx <= 3; cx++) {
				for (int cz = -3; cz <= 3; cz++) {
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
		server.runCommand("fill -1 " + (PY - 1) + " -1 1 " + (PY - 1) + " 1 minecraft:stone");
		server.runCommand("tp @a 0.5 " + PY + " 0.5 0 0");
		ctx.waitTicks(20);
	}

	// ---- warm ----

	private void warm() {
		step("warm: before the laser is picked");
		rep.append("## Warm-up\n\n");
		boolean before = ctx.computeOnClient(mc -> OrGpuRender.pipelinesReady());
		rep.append("- before the Orrery is picked on the wheel, nothing has asked for the boxes' and the rubble's pipelines: built ").append(before).append('\n');
		if (before) {
			fails.add("warm: the pipelines were built before anything asked for them (the test cannot tell the pick's doing from the first set's)");
		}
		step("warm: the Orrery picked");
		long t0 = System.currentTimeMillis();
		ctx.runOnClient(mc -> ClientState.laser = "orrery");
		long until = t0 + 180_000;
		boolean ready = false;
		while (System.currentTimeMillis() < until) {
			ctx.waitTicks(5);
			ready = ctx.computeOnClient(mc -> OrGpuRender.pipelinesReady());
			if (ready) {
				break;
			}
		}
		double secs = (System.currentTimeMillis() - t0) / 1000.0;
		rep.append(String.format(Locale.ROOT, "- the Orrery picked (ClientState.laser, as the wheel does): both pipelines built after %.1f s, with nothing held\n", secs));
		if (!ready) {
			fails.add("warm: the pipelines were not built 180 s after the Orrery was picked");
			return;
		}
		boolean failed = ctx.computeOnClient(mc -> ShaderWarmup.failed(OrGpuRender.BOX_PIPELINE) || ShaderWarmup.failed(OrGpuRender.PIECE_PIPELINE));
		if (failed) {
			fails.add("warm: a pipeline failed to build");
		}
		// (every other pass asked for built too, so the strike's own numbers are not in the way)
		long wu = System.currentTimeMillis() + 240_000;
		int done = 0;
		while (done < 2 && System.currentTimeMillis() < wu) {
			done = ctx.computeOnClient(mc -> ShaderWarmup.allDone()) ? done + 1 : 0;
			ctx.waitTicks(10);
		}
		ctx.waitTicks(20);

		// a set given now is drawn from the first frame it is on the card
		step("warm: a set given");
		long drawn0 = ctx.computeOnClient(mc -> r.framesDrawn());
		float[] box = {0, 0, 0, 1, 1, 1, 0, 0};
		float[] piece = {3, 0, 0, 0, 0, 0, 0, 0, 1f, 0.3f, 0, -1.0e9f, 100f, 0f};
		ctx.runOnClient(mc -> {
			r.setBoxes(OrRender.Palette.plain(List.of("minecraft:copper_block")), box);
			r.setBoxPoses(AX, AY, AZ, new float[] {0, 0, 0, 0, 0, 0, 1, 0});
			r.setDebris(AX, AY, AZ, OrDebris.palette(), piece);
			r.setDebrisClock(1.0f);
		});
		// (a tick at a time: how many frames pass between the set's reaching the card and its first drawn frame)
		long onCardAt = -1, firstDrawn = -1;
		for (int i = 0; i < 400 && firstDrawn < 0; i++) {
			ctx.waitTick();
			long[] st = ctx.computeOnClient(mc -> new long[] {r.onCard()[0] > 0 && r.onCard()[1] > 0 ? 1 : 0, r.framesDrawn()});
			if (st[0] == 1 && onCardAt < 0) {
				onCardAt = st[1];
			}
			if (onCardAt >= 0 && st[1] > onCardAt) {
				firstDrawn = st[1];
			}
		}
		long first = ctx.computeOnClient(mc -> r.firstDrawNanos());
		rep.append(String.format(Locale.ROOT, "- the set (a box and a piece) reached the card with %d frames drawn so far, and the next tick drew it (%d); the first draw took the render thread %.2f ms\n", onCardAt,
				firstDrawn, first / 1e6));
		if (firstDrawn < 0) {
			fails.add("warm: the set was not drawn in the 400 ticks after it was on the card");
		} else if (first > 25_000_000L) {
			fails.add(String.format(Locale.ROOT, "warm: the first draw took the render thread %.1f ms (the driver was still finishing a program?)", first / 1e6));
		}
		ctx.waitTicks(3);
		int[] on = ctx.computeOnClient(mc -> r.onCard());
		rep.append("- on the card: ").append(on[0]).append(" box, ").append(on[1]).append(" piece; drawn before: ").append(drawn0).append(" frames\n\n");
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(5);
	}

	// ---- flight ----

	private static final boolean[] ALL = new boolean[OrDebris.BLOCKS.size()];

	static {
		Arrays.fill(ALL, true);
	}

	private void flight() {
		step("flight");
		rep.append("## The flight in a real frame\n\n");
		// A thrown up and over, landing on a rest height; B drifting, no gravity, spinning, shrinking away; C lying where it is, turning slowly
		float[] pieces = {
			4f, -2f, 0f, 1.0f, -1f, 6f, 0.5f, 12f, 1.2f, 2.5f, OrDebris.STONE, -3.5f, 5.5f, 0.1f,
			-3f, 2f, 1f, 2.0f, 1f, 0f, 0f, 0f, 0.7f, -1.5f, OrDebris.DIRT, -1.0e9f, 5.0f, 0f,
			0f, -3f, 2f, 1.5f, 0f, 0f, 0f, 0f, 1.0f, 0.4f, OrDebris.COBBLE, -1.0e9f, 5.5f, 0f};
		ctx.runOnClient(mc -> {
			r.clear();
		});
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> {
			r.setDebris(AX, AY, AZ, OrDebris.palette(), pieces);
			r.setDebrisClock(0.5f);
		});
		waitPieces(3);
		float[][] packed = new float[3][OrFlight.WORDS];
		for (int i = 0; i < 3; i++) {
			if (!OrFlight.pack(i, pieces, i * 14, ALL, packed[i], 0)) {
				fails.add("flight: the test's own piece " + i + " is not valid");
			}
		}
		rep.append("| clock | predicted: pieces there, their boxes on the picture | measured | worst edge off (px) | stray pixels | result |\n|---|---|---|---|---|---|\n");
		float[] clocks = {0.5f, 1.0f, 1.3f, 2.1f, 2.9f, 3.6f, 4.8f, 6.0f, 6.3f, 6.45f, 6.9f, 7.2f};
		int checked = 0;
		for (float clock : clocks) {
			ctx.runOnClient(mc -> r.setDebrisClock(clock));
			ctx.waitTicks(5);
			Path f = shot(String.format(Locale.ROOT, "orrubble-flight-%04.2f", clock));
			BufferedImage img = image(f);
			List<double[]> boxes = new ArrayList<>();
			List<Integer> which = new ArrayList<>();
			float[] at = new float[4], turned = new float[9];
			for (int i = 0; i < 3; i++) {
				if (OrFlight.state(packed[i], 0, clock, at, turned)) {
					boxes.add(projectCube(at, turned));
					which.add(i);
				}
			}
			// the diff pixels, to each predicted box (6 px more all round), the rest stray
			int[] count = new int[boxes.size()];
			int[][] mm = new int[boxes.size()][];
			int stray = 0;
			for (int j = 0; j < img.getHeight(); j++) {
				for (int i = 0; i < img.getWidth(); i++) {
					if (!differs(baseline.getRGB(i, j), img.getRGB(i, j))) {
						continue;
					}
					int owner = -1;
					for (int k = 0; k < boxes.size() && owner < 0; k++) {
						double[] b = boxes.get(k);
						if (i >= b[0] - 6 && i <= b[2] + 6 && j >= b[1] - 6 && j <= b[3] + 6) {
							owner = k;
						}
					}
					if (owner < 0) {
						stray++;
						continue;
					}
					count[owner]++;
					if (mm[owner] == null) {
						mm[owner] = new int[] {i, j, i, j};
					} else {
						mm[owner][0] = Math.min(mm[owner][0], i);
						mm[owner][1] = Math.min(mm[owner][1], j);
						mm[owner][2] = Math.max(mm[owner][2], i);
						mm[owner][3] = Math.max(mm[owner][3], j);
					}
				}
			}
			double worst = 0;
			StringBuilder pred = new StringBuilder(), meas = new StringBuilder();
			boolean ok = stray <= 20;
			for (int k = 0; k < boxes.size(); k++) {
				double[] b = boxes.get(k);
				pred.append(String.format(Locale.ROOT, "%c x %.0f-%.0f y %.0f-%.0f; ", 'A' + which.get(k), b[0], b[2], b[1], b[3]));
				if (mm[k] == null) {
					meas.append("nothing; ");
					ok = false;
					continue;
				}
				meas.append(String.format(Locale.ROOT, "%c x %d-%d y %d-%d (%d px); ", 'A' + which.get(k), mm[k][0], mm[k][2], mm[k][1], mm[k][3], count[k]));
				double e = Math.max(Math.max(Math.abs(mm[k][0] - b[0]), Math.abs(mm[k][2] - b[2])), Math.max(Math.abs(mm[k][1] - b[1]), Math.abs(mm[k][3] - b[3])));
				// (a cube too small to take more than a few dozen pixels is held to its middle, not its edges)
				double area = (b[2] - b[0]) * (b[3] - b[1]);
				if (area >= 400) {
					worst = Math.max(worst, e);
					ok &= e <= 3.5;
				} else {
					double cx = (mm[k][0] + mm[k][2]) / 2.0 - (b[0] + b[2]) / 2.0, cy = (mm[k][1] + mm[k][3]) / 2.0 - (b[1] + b[3]) / 2.0;
					ok &= Math.hypot(cx, cy) <= 3.0;
				}
				checked++;
			}
			if (boxes.isEmpty()) {
				pred.append("none there");
				meas.append(stray == 0 ? "nothing drawn" : stray + " pixels");
			}
			rep.append(String.format(Locale.ROOT, "| %.2f s | %s | %s | %.1f | %d | %s |\n", clock, pred, meas, worst, stray, ok ? "ok" : "**FAIL**"));
			if (!ok) {
				fails.add(String.format(Locale.ROOT, "flight at %.2f s: predicted %s measured %s, %d stray pixels", clock, pred, meas, stray));
			}
		}
		rep.append("\n").append(checked).append(" piece-moments held to where the fork's flight puts the cube's eight corners on the picture.\n\n");
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(3);
	}

	/** The bounding box (x0, y0, x1, y1) on the picture of the cube at {@code at} (x, y, z, half edge) from the anchor, turned by {@code m}. */
	private static double[] projectCube(float[] at, float[] m) {
		double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
		for (int a = -1; a <= 1; a += 2) {
			for (int b = -1; b <= 1; b += 2) {
				for (int c = -1; c <= 1; c += 2) {
					double x = at[0] + at[3] * (a * m[0] + b * m[3] + c * m[6]);
					double y = at[1] + at[3] * (a * m[1] + b * m[4] + c * m[7]);
					double z = at[2] + at[3] * (a * m[2] + b * m[5] + c * m[8]);
					double[] q = OrBoxChecks.px(x, y, z);
					x0 = Math.min(x0, q[0]);
					x1 = Math.max(x1, q[0]);
					y0 = Math.min(y0, q[1]);
					y1 = Math.max(y1, q[1]);
				}
			}
		}
		return new double[] {x0, y0, x1, y1};
	}

	private void waitPieces(int n) {
		long until = System.currentTimeMillis() + 120_000;
		while (System.currentTimeMillis() < until) {
			ctx.waitTicks(3);
			if (ctx.computeOnClient(mc -> r.onCard()[1] >= n && ShaderWarmup.ready(OrGpuRender.PIECE_PIPELINE))) {
				return;
			}
		}
		fails.add("the renderer did not get " + n + " pieces on the card in 120 s");
	}

	// ---- blocks: pieces against the world's own blocks ----

	private static final String[] REAL = {"dirt", "stone", "grass_block", "cobblestone", "coarse_dirt", "deepslate", "magma_block", "blackstone", "oak_log", "sand", "sandstone", "snow_block",
		"gravel", "andesite", "terracotta", "spruce_log", "birch_log"};
	private static final String[] OTHER = {"oak_leaves", "spruce_leaves", "birch_leaves", "water"};

	/** Where the blocks stand (block coordinates): six to a row, two apart, rows three apart, 14 blocks ahead. */
	private static int[] spot(int i) {
		return new int[] {-5 + 2 * (i % 6), 118 + 3 * (i / 6), 14};
	}

	private void blocks(TestServerContext server) {
		step("blocks");
		rep.append("## The palette's blocks as pieces, beside the same blocks in the world\n\n");
		int n = REAL.length + OTHER.length;
		// a piece's place in the list is what the fork hashes for its turn: the places whose turn is least (the angle it starts from) hold these,
		// so each is a cube standing square (its axis is anywhere, the angle under a thousandth of a radian)
		int[] places = squarest(n);
		float[] pieces = new float[(Arrays.stream(places).max().getAsInt() + 1) * 14];
		// (every place has a piece, or the renderer would log the empty ones it leaves out: those not ours are born long after the clock, a thumbnail of a block)
		for (int i = 0; i < pieces.length / 14; i++) {
			System.arraycopy(new float[] {0, 0, 0, 1000f, 0, 0, 0, 0, 0.1f, 0, 0, -1.0e9f, 1f, 0f}, 0, pieces, i * 14, 14);
		}
		for (int i = 0; i < n; i++) {
			int[] s = spot(i);
			String name = "minecraft:" + (i < REAL.length ? REAL[i] : OTHER[i - REAL.length]);
			int block = OrDebris.BLOCKS.indexOf(name);
			if (block < 0) {
				fails.add("blocks: " + name + " is not in the rubble's palette");
				continue;
			}
			float[] one = {(float) (s[0] + 0.5 - AX), (float) (s[1] + 0.5 - AY), (float) (s[2] + 0.5 - AZ), 0f, 0f, 0f, 0f, 0f, 1.0f, 0f, block, -1.0e9f, 100f, 0f};
			System.arraycopy(one, 0, pieces, places[i] * 14, 14);
		}
		// the world's own blocks first (plains biome about them, so the grass is the colour the piece takes)
		server.runCommand("fillbiome -20 112 4 20 127 24 minecraft:plains");
		for (int i = 0; i < REAL.length; i++) {
			int[] s = spot(i);
			server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:%s", s[0], s[1], s[2], REAL[i]));
		}
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(40);
		BufferedImage withBlocks = image(shot("orrubble-blocks-world"));
		for (int i = 0; i < REAL.length; i++) {
			int[] s = spot(i);
			server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:air", s[0], s[1], s[2]));
		}
		ctx.waitTicks(40);
		BufferedImage empty = image(shot("orrubble-blocks-empty"));
		ctx.runOnClient(mc -> {
			r.setDebris(AX, AY, AZ, OrDebris.palette(), pieces);
			r.setDebrisClock(1.0f);
		});
		waitPieces(n);
		ctx.waitTicks(6);
		BufferedImage withPieces = image(shot("orrubble-blocks-pieces"));
		rep.append("| block | the world's block: pixels | the piece: pixels | pixels in both | mean difference (per channel, 0-255) | difference of the mean colours | differing by over 24 | result |\n|---|---|---|---|---|---|---|---|\n");
		for (int i = 0; i < REAL.length; i++) {
			int[] s = spot(i);
			double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
			for (int a = 0; a <= 1; a++) {
				for (int b = 0; b <= 1; b++) {
					for (int c = 0; c <= 1; c++) {
						double[] q = OrBoxChecks.px(s[0] + a - AX, s[1] + b - AY, s[2] + c - AZ);
						x0 = Math.min(x0, q[0]);
						x1 = Math.max(x1, q[0]);
						y0 = Math.min(y0, q[1]);
						y1 = Math.max(y1, q[1]);
					}
				}
			}
			int nw = 0, np = 0, both = 0, big = 0;
			double sum = 0;
			double[] meanW = new double[3], meanP = new double[3];
			for (int j = (int) Math.floor(y0) - 3; j <= Math.ceil(y1) + 3; j++) {
				for (int k = (int) Math.floor(x0) - 3; k <= Math.ceil(x1) + 3; k++) {
					boolean a = differs(empty.getRGB(k, j), withBlocks.getRGB(k, j)), b = differs(empty.getRGB(k, j), withPieces.getRGB(k, j));
					nw += a ? 1 : 0;
					np += b ? 1 : 0;
					if (a && b) {
						both++;
						int p = withBlocks.getRGB(k, j), q = withPieces.getRGB(k, j);
						int d = Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
						sum += d / 3.0;
						big += d / 3.0 > 24 ? 1 : 0;
						for (int ch = 0; ch < 3; ch++) {
							meanW[ch] += (p >> (16 - 8 * ch)) & 255;
							meanP[ch] += (q >> (16 - 8 * ch)) & 255;
						}
					}
				}
			}
			double mean = both == 0 ? 255 : sum / both;
			double colour = 0;
			for (int ch = 0; ch < 3; ch++) {
				colour = Math.max(colour, both == 0 ? 255 : Math.abs(meanW[ch] - meanP[ch]) / both);
			}
			double sil = nw == 0 ? 1 : Math.abs(nw - np) / (double) nw;
			// (snow against the sky differs by little more than the threshold at the edge; the silhouette is the edge's pixels, a pixel or two all round.
			// Stone and deepslate have blockstates that turn the model by a quarter or half turn from the block's place: the world picked one, the piece
			// is the first, the same sprite turned: so the same colours, not the same pixels)
			boolean random = REAL[i].equals("stone") || REAL[i].equals("deepslate");
			boolean ok = nw > 300 && sil < 0.04 && colour < 4.0 && (random || (mean < 6.0 && big < 0.05 * Math.max(both, 1)));
			rep.append(String.format(Locale.ROOT, "| %s%s | %d | %d | %d | %.2f | %.2f | %d (%.1f%%) | %s |\n", REAL[i], random ? " (random turn)" : "", nw, np, both, mean, colour, big, 100.0 * big / Math.max(both, 1),
					ok ? "ok" : "**FAIL**"));
			if (!ok) {
				fails.add(String.format(Locale.ROOT, "blocks: the piece of %s is not the world's block: %d / %d pixels, %d in both, mean difference %.2f, mean colours %.2f apart, %d differing by over 24", REAL[i], nw, np,
						both, mean, colour, big));
			}
		}
		// (what the world draws differently: leaves with their inside, water translucent)
		rep.append("\n| piece | pixels | mean colour (rgb) | result |\n|---|---|---|---|\n");
		for (int i = REAL.length; i < n; i++) {
			int[] s = spot(i);
			double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
			for (int a = 0; a <= 1; a++) {
				for (int b = 0; b <= 1; b++) {
					for (int c = 0; c <= 1; c++) {
						double[] q = OrBoxChecks.px(s[0] + a - AX, s[1] + b - AY, s[2] + c - AZ);
						x0 = Math.min(x0, q[0]);
						x1 = Math.max(x1, q[0]);
						y0 = Math.min(y0, q[1]);
						y1 = Math.max(y1, q[1]);
					}
				}
			}
			int np = 0;
			double r0 = 0, g0 = 0, b0 = 0;
			for (int j = (int) Math.floor(y0); j <= Math.ceil(y1); j++) {
				for (int k = (int) Math.floor(x0); k <= Math.ceil(x1); k++) {
					if (differs(empty.getRGB(k, j), withPieces.getRGB(k, j))) {
						np++;
						int c = withPieces.getRGB(k, j);
						r0 += (c >> 16) & 255;
						g0 += (c >> 8) & 255;
						b0 += c & 255;
					}
				}
			}
			String name = OTHER[i - REAL.length];
			boolean ok = np > 300;
			if (np > 0) {
				r0 /= np;
				g0 /= np;
				b0 /= np;
				if (name.equals("water")) {
					ok &= b0 > r0 + 30 && b0 > g0 + 5;
				} else {
					ok &= g0 > r0 + 5 && g0 > b0 + 15;
				}
			}
			rep.append(String.format(Locale.ROOT, "| %s | %d | %.0f, %.0f, %.0f | %s |\n", name, np, r0, g0, b0, ok ? "ok" : "**FAIL**"));
			if (!ok) {
				fails.add(String.format(Locale.ROOT, "blocks: the piece of %s: %d pixels, mean colour %.0f, %.0f, %.0f (water blue, leaves green expected)", name, np, r0, g0, b0));
			}
		}
		rep.append('\n');
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(3);
	}

	/** The {@code n} places in the list (under 65,536) whose pieces start turned the least: the angle is 2 pi times the third hash. */
	private static int[] squarest(int n) {
		long[] best = new long[n];
		int[] at = new int[n];
		Arrays.fill(best, Long.MAX_VALUE);
		for (int i = 0; i < 65_536; i++) {
			float h = OrFlight.hashes(i)[2];
			long key = Float.floatToIntBits(Math.min(h, 1f - h));
			int worst = 0;
			for (int k = 1; k < n; k++) {
				if (best[k] > best[worst]) {
					worst = k;
				}
			}
			if (key < best[worst]) {
				best[worst] = key;
				at[worst] = i;
			}
		}
		return at;
	}

	// ---- life ----

	private int id = 5100;

	/** A strike of the Orrery announced to this client alone, its facts (and rubble, if given) in its table as a server sends them. */
	private int strike(OrGoldenFile.Case near, float[] rubble) {
		int me = ++id;
		ctx.runOnClient(mc -> {
			net.minecraft.world.phys.Vec3 pos = mc.player.position();
			int tx = near.origin[0], tz = near.origin[2], gy = near.origin[1];
			Net.StrikeFx fx = new Net.StrikeFx(me, Laser.byKey("orrery").index(), tx + 0.5, gy, tz + 0.5, tx, gy - 1, tz, (float) Math.atan2(pos.z - tz, pos.x - tx), (float) near.seed, 0, 1, 0, 0f,
					52f, (float) pos.x, (float) pos.y, (float) pos.z);
			StrikeShader.begin(fx);
			StrikeShader.putWords(me, OrWords.FACTS_AT, OrFacts.header());
			for (OrFacts.Part part : near.facts()) {
				StrikeShader.putWords(me, OrWords.FACTS_AT + part.at(), part.encode());
			}
			if (rubble != null) {
				for (OrFacts.Rubble b : OrFacts.split(rubble)) {
					StrikeShader.putWords(me, OrWords.FACTS_AT + b.at(), b.encode());
				}
			}
			StrikeShader.heldClock = 20f;
		});
		return me;
	}

	private static float[] rubble(int n) {
		float[] out = new float[n * 14];
		for (int i = 0; i < n; i++) {
			System.arraycopy(new float[] {(i % 50) - 25, 5 + (i % 7), ((i / 50) % 50) - 25, 1f + (i % 100) * 0.01f, 0, 3, 0, 20, 0.5f, 1, i % OrDebris.BLOCKS.size(), -1.0e9f, 40f, 0.1f}, 0, out,
					i * 14, 14);
		}
		return out;
	}

	/** How many boxes and pieces the card holds, and the texel buffers behind them. */
	private int[] held() {
		return ctx.computeOnClient(mc -> new int[] {r.onCard()[0], r.onCard()[1], OrGpuRender.buffersAlive()});
	}

	private boolean waitHeld(int boxes, int pieces, long ms) {
		long until = System.currentTimeMillis() + ms;
		int[] h = held();
		while (System.currentTimeMillis() < until) {
			if (h[0] == boxes && h[1] == pieces) {
				return true;
			}
			ctx.waitTicks(5);
			h = held();
		}
		return h[0] == boxes && h[1] == pieces;
	}

	private void expectHeld(String what, int boxes, int pieces, int buffers) {
		ctx.waitTicks(6);
		int[] h = held();
		boolean ok = h[0] == boxes && h[1] == pieces && h[2] == buffers;
		rep.append(String.format(Locale.ROOT, "| %s | %d boxes, %d pieces, %d buffers | %d, %d, %d | %s |\n", what, boxes, pieces, buffers, h[0], h[1], h[2], ok ? "ok" : "**FAIL**"));
		if (!ok) {
			fails.add(String.format(Locale.ROOT, "life, %s: expected %d boxes, %d pieces, %d buffers on the card, got %d, %d, %d", what, boxes, pieces, buffers, h[0], h[1], h[2]));
		}
	}

	private void lifeInWorld(OrGoldenFile.Case near, TestServerContext server) {
		step("life");
		rep.append("## Lifetimes\n\n| what happened | expected on the card | got | |\n|---|---|---|---|\n");
		int want = near.boxes.length / 8;
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(5);
		expectHeld("nothing given", 0, 0, 0);
		// a strike with the machine and its rubble arriving: batch by batch, as the packets bring them
		float[] rub = rubble(9000);
		int first = strike(near, null);
		if (!waitHeld(want, 0, 60_000)) {
			fails.add("life: the machine's boxes (" + want + ") were not on the card in 60 s: " + Arrays.toString(held()));
		}
		expectHeld("an Orrery's strike begins (terrain on): its machine", want, 0, 3);
		List<OrFacts.Rubble> batches = OrFacts.split(rub);
		for (int k = 0; k < batches.size(); k++) {
			int k2 = k;
			int pieces = Math.min(rub.length / 14, (k + 1) * OrWords.BATCH_PIECES);
			ctx.runOnClient(mc -> StrikeShader.putWords(first, OrWords.FACTS_AT + batches.get(k2).at(), batches.get(k2).encode()));
			if (!waitHeld(want, pieces, 60_000)) {
				fails.add("life: after batch " + k + " the card holds " + Arrays.toString(held()) + ", not " + pieces + " pieces");
			}
			expectHeld("rubble batch " + k + " arrives", want, pieces, 5);
		}
		// fired again: the first's sets go, the second's come, no more buffers than one strike's
		int second = strike(near, rubble(3000));
		if (!waitHeld(want, 3000, 60_000)) {
			fails.add("life: the second strike's sets were not on the card in 60 s: " + Arrays.toString(held()));
		}
		expectHeld("fired again: the first's let go, the second's held", want, 3000, 5);
		// (and again, three times more, quickly)
		for (int i = 0; i < 3; i++) {
			strike(near, rubble(500 + 100 * i));
			ctx.waitTicks(3);
		}
		waitHeld(want, 700, 60_000);
		expectHeld("fired three times more, the last with 700 pieces", want, 700, 5);

		// the strike's end: the rubble goes, the boxes stay (hidden until the wreck poses them), and are drawn again when posed
		step("life: the strike's end");
		ctx.runOnClient(mc -> {
			StrikeShader.heldClock = Float.NaN;
			endOrrery(id);
		});
		ctx.waitTicks(10);
		expectHeld("the strike ends (OrClient.end): the rubble goes, the boxes outlive it", want, 0, 3);
		// (the picture: with the boxes held but unposed nothing is drawn; posed again by the wreck's own call, they are)
		ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
		server.runCommand("tick freeze");
		server.runCommand("time set 6000");
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(5);
		BufferedImage sky = image(shot("orrubble-life-sky"));
		ctx.runOnClient(mc -> {
			r.setBoxes(OrRender.Palette.plain(List.of("minecraft:copper_block")), new float[] {0, 0, 0, 1, 1, 1, 0, 0});
			r.setBoxPoses(AX, AY, AZ, new float[0]);
		});
		waitHeld(1, 0, 60_000);
		ctx.waitTicks(8);
		BufferedImage hidden = image(shot("orrubble-life-hidden"));
		int hiddenPx = diffCount(sky, hidden);
		ctx.runOnClient(mc -> r.setBoxPoses(AX, AY, AZ, new float[] {0, 0, 0, 0, 0, 0, 1, 0}));
		ctx.waitTicks(8);
		BufferedImage posed = image(shot("orrubble-life-posed"));
		int posedPx = diffCount(sky, posed);
		rep.append(String.format(Locale.ROOT, "| the boxes held after the strike, not posed: pixels changed | 0 | %d | %s |\n| posed again by the wreck: pixels changed | thousands | %d | %s |\n", hiddenPx,
				hiddenPx == 0 ? "ok" : "**FAIL**", posedPx, posedPx > 2000 ? "ok" : "**FAIL**"));
		if (hiddenPx != 0) {
			fails.add("life: a box held and not posed changed " + hiddenPx + " pixels");
		}
		if (posedPx < 2000) {
			fails.add("life: a box posed again after the strike changed only " + posedPx + " pixels");
		}

		// /orbital stop (NetClient.endAll -> StrikeShader.clearAll): everything
		step("life: /orbital stop");
		strike(near, rubble(2000));
		waitHeld(want, 2000, 60_000);
		expectHeld("a strike on, with rubble", want, 2000, 5);
		ctx.runOnClient(mc -> StrikeShader.clearAll());
		ctx.waitTicks(5);
		expectHeld("/orbital stop (StrikeShader.clearAll)", 0, 0, 0);

		// a strike still on when the player leaves the world: next
		strike(near, rubble(2500));
		waitHeld(want, 2500, 60_000);
		expectHeld("a strike on, with rubble, as the player leaves the world", want, 2500, 5);
		ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
	}

	/** {@code OrClient.end(id)} as the strike's drop calls it (LiveStrike.drop): package-private, so by reflection. */
	private static void endOrrery(int id) {
		try {
			var m = Class.forName("dev.orbital.client.OrClient").getDeclaredMethod("end", int.class);
			m.setAccessible(true);
			m.invoke(null, id);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private void afterLeaving() {
		step("life: after leaving the world");
		// (the game's disconnect event is not told on every way out of a world, so what is held goes at the next client tick: asked for up to 10 s)
		long t0 = System.currentTimeMillis();
		int[] h = held();
		while ((h[0] != 0 || h[1] != 0 || h[2] != 0) && System.currentTimeMillis() < t0 + 10_000) {
			ctx.waitTicks(1);
			h = held();
		}
		long ms = System.currentTimeMillis() - t0;
		boolean ok = h[0] == 0 && h[1] == 0 && h[2] == 0;
		rep.append(String.format(Locale.ROOT, "| the world left (the title screen), a strike on: boxes, pieces, buffers, %d ms after the test saw the title screen | 0, 0, 0 | %d, %d, %d | %s |\n", ms, h[0], h[1], h[2],
				ok ? "ok" : "**FAIL**"));
		if (!ok) {
			fails.add("life: after leaving the world the card holds " + Arrays.toString(h));
		}
	}

	private void lifeDimension(TestSingleplayerContext sp, OrGoldenFile.Case near) {
		step("life: another dimension");
		TestServerContext server = sp.getServer();
		server.runCommand("gamemode creative @a");
		ctx.waitTicks(20);
		int want = near.boxes.length / 8;
		strike(near, rubble(2500));
		if (!waitHeld(want, 2500, 60_000)) {
			fails.add("life: in the second world the strike's sets were not on the card: " + Arrays.toString(held()));
		}
		expectHeld("a strike on, in the overworld again", want, 2500, 5);
		ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
		server.runCommand("execute in minecraft:the_nether run tp @a 0 100 0");
		long until = System.currentTimeMillis() + 120_000;
		boolean there = false;
		while (System.currentTimeMillis() < until && !there) {
			ctx.waitTicks(10);
			there = ctx.computeOnClient(mc -> mc.level != null && mc.level.dimension().identifier().toString().contains("the_nether"));
		}
		if (!there) {
			fails.add("life: the client was not in the Nether 120 s after the teleport");
		}
		ctx.waitTicks(20);
		int[] h = held();
		boolean ok = there && h[0] == 0 && h[1] == 0 && h[2] == 0;
		rep.append(String.format(Locale.ROOT, "| the dimension changed (the Nether), a strike on: boxes, pieces, buffers | 0, 0, 0 | %d, %d, %d | %s |\n", h[0], h[1], h[2], ok ? "ok" : "**FAIL**"));
		if (!ok) {
			fails.add("life: after the dimension changed the card holds " + Arrays.toString(h));
		}
		ctx.runOnClient(mc -> StrikeShader.clearAll());
	}

	// ---- shared ----

	private Path shot(String name) {
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-orrubble] screenshot " + f);
		return f;
	}

	private static BufferedImage image(Path f) {
		try {
			return ImageIO.read(f.toFile());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static boolean differs(int p, int q) {
		return Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255)) > 30;
	}

	private static int diffCount(BufferedImage a, BufferedImage b) {
		int n = 0;
		for (int j = 0; j < Math.min(500, b.getHeight()); j++) {
			for (int i = 0; i < b.getWidth(); i++) {
				if (differs(a.getRGB(i, j), b.getRGB(i, j))) {
					n++;
				}
			}
		}
		return n;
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

	private static String mods() {
		List<String> l = new ArrayList<>();
		for (String id : new String[] {"sodium", "iris", "distanthorizons", "lithium", "voxy"}) {
			FabricLoader.getInstance().getModContainer(id).ifPresent(m -> l.add(id + " " + m.getMetadata().getVersion().getFriendlyString()));
		}
		return l.isEmpty() ? "none besides Fabric API" : String.join(", ", l);
	}
}
