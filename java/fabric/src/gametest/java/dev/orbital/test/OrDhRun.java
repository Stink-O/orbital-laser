package dev.orbital.test;

import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.client.ClientState;
import dev.orbital.client.OrClient;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.warp.DhWarp;
import dev.orbital.orrery.OrFrame;
import dev.orbital.orrery.OrGeo;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.client.warp.DhFade;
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
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * TEST ONLY (job Q1): the Orrery as the owner plays it, with and without Distant Horizons, from five kinds of eye, at many moments. Run with
 * {@code tools/ctest.sh ordh [mods=DIR] [keys...]} ({@code ClientStrikeTest} hands the run to this class for the laser key {@code ordh}); the strike
 * is the Orrery with the terrain on, in a throwaway world, fired at (0, gy, 0) by a spectator who then moves from eye to eye at each moment
 * with the strike's clock held there. (The rider's eye is {@code orentities view=rider}: the firer has to ride.)
 *
 * <p>Keys ({@code -Pctest.x}): {@code eyes} (ground,high,far,edge: the eye standing on the ground {@code groundd} (60) blocks west of the target,
 * high above the land {@code highd} (170) west and 80 up, {@code fard} (330) west and 60 up, and at the edge of the render distance, {@code rd * 16 - 6} west
 * and 30 up), {@code times} (3,6,9,12,16,20,24,28,31,34,36.5,38.5,42,46,50), {@code rd} (12), {@code eyewait} (ticks the eye rests before a picture, 10;
 * Distant Horizons shrinks its overdraw zone while the camera is fast, so a quick eye is the worst case), {@code clouds} (off, fast or fancy),
 * {@code dhclouds} (own, on or off), {@code time} (the world's time of day, 6000), {@code dhfade} (own, none, single, double: forced for the run, by the test, as
 * {@code DhTest.fade}), {@code check} (1: the machine check instead of the sweep), {@code land} (400), {@code settle} (seconds, 20), {@code w}, {@code h},
 * {@code out}.
 *
 * <p>Diagnosis ({@code diag=1}, with eyes {@code padnear} and {@code padfar}: the entities run's pad eyes, 16 and 70 blocks from a pad on an island): at each moment the
 * same frame is taken as the mod draws it and again with, one at a time, Distant Horizons' own fade ({@code keep}), its depth not handed to the passes
 * ({@code nodepth}), its far land not warped ({@code nowarp}), its rendering off ({@code dhoff}), the boxes off, to tell what does what.
 *
 * <p>The check ({@code check=1}): at {@code times} (12) from {@code eyes} (padfar: one eye, as the strike goes on in real time while the pictures are taken), the camera sent away and put back as in the diagnosis (so Distant Horizons'
 * fade is widest), the frame is taken with the boxes drawn and with {@code OrGpuRender.off}, with Distant Horizons' fade as the mod leaves it ({@code auto}), as the game
 * has it ({@code keep}: its own) and left out always ({@code off}); the machine is the pixels that differ. The mod's own must show at least 90% of what the always-out
 * picture shows (the fade of Distant Horizons has not taken the machine out), and the report says how much the fade of its own takes.
 */
final class OrDhRun {
	private OrDhRun() {}

	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-ordh] step: " + s);
	}

	/** An eye: where it stands (feet) and what it looks at, both in the world. */
	private record Eye(String name, double x, double y, double z, double ax, double ay, double az, Double pad) {}

	static void run(ClientGameTestContext ctx) {
		boolean check = p("check", "0").equals("1");
		boolean diag = p("diag", "0").equals("1");
		boolean cloudMatrix = p("cloudmatrix", "0").equals("1");
		float[] times = parseTimes(p("times", check ? "12" : cloudMatrix ? "12,24,34" : diag ? "12" : "3,6,9,12,16,20,24,28,31,34,36.5,38.5,42,46,50"));
		String[] eyeNames = p("eyes", check ? "padfar" : cloudMatrix ? "ground,high" : diag ? "padfar,ground" : "ground,high,far,edge").split(",");
		int rd = Integer.parseInt(p("rd", "12"));
		int wait = Integer.parseInt(p("eyewait", "10"));
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		boolean dh = FabricLoader.getInstance().isModLoaded("distanthorizons");
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# The Orrery with and without Distant Horizons, eye by eye (OrDhRun, job Q1)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		int reach = Integer.parseInt(p("land", "400"));
		TestLand.Region region = new TestLand.Region(0, 0, -reach - 60, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, 0, 0);
		OrEntityProps.Site pad = null;
		if (Arrays.stream(eyeNames).anyMatch(n -> n.trim().startsWith("pad"))) {
			pad = OrEntityProps.find(region, gy, Integer.parseInt(p("from", "30")), Integer.parseInt(p("to", "70")), 5, Integer.parseInt(p("island", "-1")));
			if (pad == null) {
				throw new AssertionError("no pad on one island");
			}
		}
		final OrEntityProps.Site padSite = pad;
		List<Eye> eyes = new ArrayList<>();
		for (String n : eyeNames) {
			Eye e = eyeOf(n.trim(), region, gy, rd, pad);
			if (e != null) {
				eyes.add(e);
			}
		}
		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(rd);
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
			String c = p("clouds", "off");
			mc.options.cloudStatus().set(c.equals("fancy") ? net.minecraft.client.CloudStatus.FANCY : c.equals("fast") ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.OFF);
		});
		step("creating the world");
		String info = "";
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set " + p("time", "6000"));
			server.runCommand("gamemode spectator @a");
			server.runCommand("weather clear");
			Eye first = eyes.get(0);
			place(server, first);
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> {
				ClientState.qualityFull = false;
				ClientState.qualityLite = false;
				ClientState.laser = "orrery";
				ClientState.dhDepth = true;
			});
			if (dh) {
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.limit(Integer.parseInt(p("dhchunks", "32")), Integer.parseInt(p("dhthreads", "2")))));
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.fade(p("dhfade", "own"))));
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.clouds(p("dhclouds", "own"))));
			}
			if (padSite != null && p("padprops", "1").equals("1")) {
				// (the entities run's pad and what stands on it, so the pictures are those of that run's)
				server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", padSite.x(), padSite.y() + 2, padSite.z() - 8));
				ctx.waitTicks(20);
				notes.addAll(OrEntityProps.pad(server, padSite));
				ctx.waitTicks(20);
			}
			// (every eye visited once, so the land and Distant Horizons' far land under each are there before the strike)
			for (Eye e : eyes) {
				step("visiting the eye " + e.name());
				place(server, e);
				try {
					sp.getConnection().waitForChunksDownload(1200);
				} catch (AssertionError ex) {
					notes.add("not every chunk in view had arrived at the eye " + e.name() + " after 60 s; went on without them");
				}
				ctx.waitTicks(40);
			}
			step("waiting for the strike passes to be built");
			long wu = System.currentTimeMillis() + 1000L * Long.parseLong(p("warmup", "300"));
			int doneSeen = 0;
			while (doneSeen < 2 && System.currentTimeMillis() < wu) {
				doneSeen = ctx.computeOnClient(mc -> dev.orbital.client.ShaderWarmup.allDone()) ? doneSeen + 1 : 0;
				ctx.waitTicks(doneSeen == 1 ? 20 : 10);
			}
			for (long until = System.currentTimeMillis() + Integer.parseInt(p("settle", "20")) * 1000L; System.currentTimeMillis() < until;) {
				ctx.waitTicks(20);
			}
			info = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			// (the firer stands outside the disc, so none of the islands carries them (no ride): the entities run's way)
			server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", -170, gy + 60, 0));
			ctx.waitTicks(20);
			step("firing");
			if (padSite != null && p("padprops", "1").equals("1")) {
				OrEntityProps.ignite(server, padSite);
			}
			boolean[] ok = {false};
			// (the firer is the spectator at the first eye: outside the disc, as it is in the entities' look run)
			server.runOnServer(s -> {
				ServerPlayer pl = s.getPlayerList().getPlayers().get(0);
				Settings.Player o = Settings.of(pl.getUUID());
				o.laser = "orrery";
				o.terrain = true;
				o.quality = false;
				o.lite = false;
				o.skip = 0f;
				ok[0] = Strike.start(pl, new Vec3(0.5, gy, 0.5), 0, gy - 1, 0, true);
			});
			if (!ok[0]) {
				fails.add("Strike.start returned false");
			}
			FrameClock.start();
			int ti = 0, tick = 0, safety = 0;
			float last = times[times.length - 1] + 1f;
			List<String> sheet = new ArrayList<>();
			List<String> machine = new ArrayList<>();
			List<String> copyLines = new ArrayList<>();
			while (tick < last * 20f && safety++ < 20 * 500) {
				FrameClock.strikeSeconds = tick / 20f;
				ctx.waitTick();
				tick++;
				int st = ctx.computeOnClient(mc -> StrikeShader.lastTick());
				if (st != Integer.MIN_VALUE) {
					tick = st;
				}
				while (ti < times.length && tick >= Math.round(times[ti] * 20f) - 6) {
					float t0 = times[ti];
					ctx.runOnClient(mc -> StrikeShader.heldClock = t0);
					ctx.waitTicks(6);
					for (Eye e : eyes) {
						if (e.pad() != null) {
							placePad(server, ctx.computeOnClient(mc -> geoNow()), padSite, t0, e);
						} else {
							place(server, e);
						}
						ctx.waitTicks(wait);
						if (cloudMatrix) {
							cloudsAt(ctx, out, e, t0, dh, sheet);
						} else if (diag) {
							diagAt(ctx, server, out, e, t0, sheet, padSite, gy, wait);
						} else if (check) {
							machine.add(checkAt(ctx, server, out, e, t0, dh, fails, padSite, gy, wait));
						} else {
							if (p("dhprobe", "0").equals("1") && dh && e == eyes.get(0)) {
								// (job W2: Distant Horizons' data at some columns of the disc after the cut: does it keep the gap under an island?)
								for (int[] c : new int[][] {{0, 0}, {30, 0}, {-30, 20}, {50, 50}, {-60, -40}, {20, -70}}) {
									// (off the render thread, with a limit: its data is read from its database, which may wait for work the render thread would be holding up)
									String col;
									try {
										col = java.util.concurrent.CompletableFuture.supplyAsync(() -> dev.orbital.test.client.DhTest.column(c[0], c[1])).get(8, java.util.concurrent.TimeUnit.SECONDS);
									} catch (Exception ex) {
										col = "(no answer in 8 s: " + ex + ")";
									}
									copyLines.add(String.format(Locale.ROOT, "DH column %d,%d at %05.2f s: %s", c[0], c[1], t0, col));
								}
							}
							// (job W2: what the Orrery's saved copy of the land holds at each picture)
							String cp = ctx.computeOnClient(mc -> dev.orbital.client.copy.CopyClient.describe() + " | " + dev.orbital.client.OrClient.describe());
							copyLines.add(String.format(Locale.ROOT, "dh-%s-%05.2fs: %s", e.name(), t0, cp));
							Path shotA = shot(ctx, out, String.format(Locale.ROOT, "dh-%s-%05.2fs", e.name(), t0));
							sheet.add(String.format(Locale.ROOT, "dh-%s-%05.2fs.png", e.name(), t0));
							if (p("twin", "0").equals("1")) {
								// (job W2: the same view two ticks later, the clock held: the pixels that differ are flicker, from the copy's fade, its swaps and its culling)
								ctx.waitTicks(2);
								Path shotB = shot(ctx, out, String.format(Locale.ROOT, "dh-%s-%05.2fs-b", e.name(), t0));
								copyLines.add(String.format(Locale.ROOT, "dh-%s-%05.2fs twin: %d of %d pixels differ two ticks later", e.name(), t0, diffPixels(shotA, shotB), w * h));
							}
							if (p("w3clip", "0").equals("1")) {
								// (job W3, the dark ellipse: the same view with the far land's clip left out, with the copy's own drawing left out, and with both, and a map of what the
								// clip covers: if the ellipse goes with the clip left out, the clip cut away land the copy does not draw)
								copyLines.add(String.format(Locale.ROOT, "dh-%s-%05.2fs map:%n%s", e.name(), t0, ctx.computeOnClient(mc -> dev.orbital.client.copy.CopyClient.chunkGrid())));
								boolean[][] modes = {{true, false}, {false, true}, {true, true}};
								String[] names = {"noclip", "nodraw", "neither"};
								for (int m = 0; m < modes.length; m++) {
									final boolean[] md = modes[m];
									ctx.runOnClient(mc -> {
										dev.orbital.client.copy.CopyClient.dbgNoClip = md[0];
										dev.orbital.client.copy.CopyClient.dbgNoDraw = md[1];
									});
									ctx.waitTicks(3);
									shot(ctx, out, String.format(Locale.ROOT, "dh-%s-%05.2fs-%s", e.name(), t0, names[m]));
								}
								ctx.runOnClient(mc -> {
									dev.orbital.client.copy.CopyClient.dbgNoClip = false;
									dev.orbital.client.copy.CopyClient.dbgNoDraw = false;
								});
								ctx.waitTicks(3);
							}
							if (ti == 0 && !p("w3scan", "0").equals("0")) {
								{
									// (the dark ellipse's source: the copy drawn by layer, then one column of chunks at a time, then one row; each picture's very dark pixels in the ellipse's box
									// are counted, so that the chunks that make it are the ones whose picture has them)
									int nl = net.minecraft.client.renderer.chunk.ChunkSectionLayer.values().length;
									copyLines.add("dark pixels (box 480..800 x 470..580) with the whole copy: " + dark(shotA));
									for (int l = 0; l < nl; l++) {
										final int mask = 1 << l;
										ctx.runOnClient(mc -> dev.orbital.client.copy.CopyClient.dbgLayers = mask);
										ctx.waitTicks(3);
										copyLines.add("dark pixels, layer " + net.minecraft.client.renderer.chunk.ChunkSectionLayer.values()[l] + " only: " + dark(shot(ctx, out, "scan-layer" + l)));
									}
									ctx.runOnClient(mc -> dev.orbital.client.copy.CopyClient.dbgLayers = -1);
									for (int axis = 0; axis < (p("w3scan", "0").equals("1") ? 2 : 0); axis++) {
										StringBuilder row = new StringBuilder(axis == 0 ? "dark pixels by chunk column cx -9..8:" : "dark pixels by chunk row cz -9..8:");
										for (int c = -9; c <= 8; c++) {
											final int cc = c, ax = axis;
											ctx.runOnClient(mc -> {
												dev.orbital.client.copy.CopyClient.dbgCx0 = ax == 0 ? cc : -99;
												dev.orbital.client.copy.CopyClient.dbgCx1 = ax == 0 ? cc : 99;
												dev.orbital.client.copy.CopyClient.dbgCz0 = ax == 0 ? -99 : cc;
												dev.orbital.client.copy.CopyClient.dbgCz1 = ax == 0 ? 99 : cc;
											});
											ctx.waitTicks(2);
											row.append(' ').append(c).append('=').append(dark(shot(ctx, out, "scan-" + (ax == 0 ? "col" : "row") + c)));
										}
										copyLines.add(row.toString());
									}
									// (then the solid layer of the chunks of the east side one section height at a time, and the ground's own sections, to see which faces are black)
									StringBuilder ys = new StringBuilder("dark pixels by section height, columns 3..6 only:");
									ctx.runOnClient(mc -> {
										dev.orbital.client.copy.CopyClient.dbgCx0 = 3;
										dev.orbital.client.copy.CopyClient.dbgCx1 = 6;
										dev.orbital.client.copy.CopyClient.dbgCz0 = -99;
										dev.orbital.client.copy.CopyClient.dbgCz1 = 99;
									});
									for (int sy = -4; sy <= 8; sy++) {
										final int yy = sy;
										ctx.runOnClient(mc -> {
											dev.orbital.client.copy.CopyClient.dbgSy0 = yy;
											dev.orbital.client.copy.CopyClient.dbgSy1 = yy;
										});
										ctx.waitTicks(2);
										ys.append(' ').append(sy).append('=').append(dark(shot(ctx, out, "scan-sy" + sy)));
									}
									copyLines.add(ys.toString());
									ctx.runOnClient(mc -> {
										dev.orbital.client.copy.CopyClient.dbgSy0 = -99;
										dev.orbital.client.copy.CopyClient.dbgSy1 = 99;
										dev.orbital.client.copy.CopyClient.dbgCx0 = 0;
										dev.orbital.client.copy.CopyClient.dbgCx1 = -1;
									});
									ctx.waitTicks(3);
								}
							}
						}
					}
					ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
					ti++;
				}
			}
			List<FrameClock.Frame> frames = FrameClock.stop();
			step("stopping the strike");
			server.runOnServer(Strike::stopAll);
			ctx.waitTicks(40);
			rep.append("- settings: ").append(String.join(" ", props())).append('\n');
			rep.append("- mods: ").append(mods()).append("; DhFade mode ").append(DhFade.mode).append('\n');
			rep.append("- device: ").append(info).append('\n');
			for (String n : notes) {
				rep.append("- ").append(n).append('\n');
			}
			if (check) {
				rep.append("\n## The machine's pixels (boxes drawn against boxes off), by Distant Horizons' fade\n\n| eye | s | as the mod has it | keep (its own fade) | left out always | mod / always | keep / always |\n|---|---|---|---|---|---|---|\n");
				for (String m : machine) {
					rep.append(m);
				}
			} else {
				rep.append("\nPictures: ").append(sheet.size()).append(" (dh-EYE-SSs.png)\n");
				rep.append("\n## The saved copy of the land at each picture (job W2)\n\n");
				for (String c : copyLines) {
					rep.append("- ").append(c).append('\n');
				}
			}
			List<FrameClock.Frame> win = frames.stream().filter(f -> f.strikeSeconds() >= 3f).toList();
			rep.append("\n| frames of the strike | n | p50 | p95 | p99 | max |\n|---|---|---|---|---|---|\n");
			rep.append(row("CPU ms", win.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray()));
			rep.append(row("GPU ms", win.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray()));
		} catch (Throwable t) {
			fails.add("the test threw: " + t);
			t.printStackTrace();
		} finally {
			TestLand.REGIONS.remove(region);
		}
		List<LogCapture.Line> lines = logs.end();
		StringBuilder logRep = new StringBuilder();
		for (LogCapture.Line l : lines) {
			String all = (l.logger() + " " + l.message() + " " + l.thrown()).toLowerCase(Locale.ROOT);
			boolean ours = l.logger().toLowerCase(Locale.ROOT).contains("orbital") || (all.contains("orbital") && !all.contains("dev.orbital.test"));
			boolean dhClosing = l.logger().startsWith("DistantHorizons") && (l.message() + " " + l.thrown()).contains("stmt pointer is closed");
			boolean realms = l.logger().startsWith("com.mojang.realmsclient");
			boolean bad = (l.level().equals("ERROR") || l.level().equals("FATAL") || ours) && !dhClosing && !realms;
			logRep.append("- ").append(bad ? "**FAIL** " : "").append(l.level()).append(' ').append(l.logger()).append(": ").append(l.message().replace('\n', ' ')).append('\n');
			if (bad) {
				fails.add(l.level() + " " + l.logger() + ": " + l.message());
			}
		}
		rep.append("\n## Log (WARN and worse)\n\n").append(logRep.isEmpty() ? "none\n" : logRep);
		rep.append("\n## Result\n\n").append(fails.isEmpty() ? "PASS\n" : "FAIL\n\n- " + String.join("\n- ", fails.subList(0, Math.min(20, fails.size()))) + "\n");
		write(out.resolve("report.md"), rep.toString());
		System.out.println("[orbital-ctest] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("the Distant Horizons test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	/**
	 * The machine check at one eye and moment: its row of the table (and a FAIL if the mod's own picture lost the machine). Each picture is taken after the
	 * camera was sent away and put back (diagAt's history), the state in which Distant Horizons' fade is widest: its overdraw radius shrinks to a fifth
	 * while the camera is fast.
	 */
	private static String checkAt(ClientGameTestContext ctx, TestServerContext server, Path out, Eye e, float t0, boolean dh, List<String> fails,
			OrEntityProps.Site padSite, int gy, int wait) {
		String[] modes = {System.getProperty("orbital.orrery.dhfade", "auto"), "keep", "off"};
		long[] n = new long[3];
		for (int m = 0; m < 3; m++) {
			String mode = modes[m];
			ctx.runOnClient(mc -> DhFade.mode = mode);
			BufferedImage[] two = new BufferedImage[2];
			for (int k = 0; k < 2; k++) {
				boolean boxes = k == 0;
				server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", -170, gy + 60, 0));
				ctx.waitTicks(30);
				if (e.pad() != null) {
					placePad(server, ctx.computeOnClient(mc -> geoNow()), padSite, t0, e);
				} else {
					place(server, e);
				}
				ctx.runOnClient(mc -> OrGpuRender.off = !boxes);
				ctx.waitTicks(wait);
				two[k] = read(shot(ctx, out, String.format(Locale.ROOT, "chk-%s-%05.2fs-%s-%s", e.name(), t0, mode, boxes ? "boxes" : "noboxes")));
			}
			ctx.runOnClient(mc -> OrGpuRender.off = false);
			n[m] = differing(two[0], two[1]);
		}
		ctx.runOnClient(mc -> DhFade.mode = System.getProperty("orbital.orrery.dhfade", "auto"));
		double auto = n[0], keep = n[1], off = Math.max(1, n[2]);
		if (n[2] < 2000) {
			fails.add(String.format(Locale.ROOT, "the machine is hardly in the picture at %s, %.1f s even with the fade left out always (%d pixels): the check says nothing here", e.name(), t0, n[2]));
		} else if (dh && auto < 0.9 * off) {
			fails.add(String.format(Locale.ROOT, "the machine is out of the picture at %s, %.1f s: %d pixels as the mod leaves Distant Horizons' fade, %d with it left out always", e.name(), t0, n[0], n[2]));
		}
		return String.format(Locale.ROOT, "| %s | %.1f | %d | %d | %d | %.2f | %.2f |\n", e.name(), t0, n[0], n[1], n[2], auto / off, keep / off);
	}

	/** The very dark pixels in the box of the dark ellipse (job W3). */
	private static int dark(Path f) {
		BufferedImage im = read(f);
		int n = 0;
		for (int y = 470; y < Math.min(580, im.getHeight()); y++) {
			for (int x = 480; x < Math.min(800, im.getWidth()); x++) {
				int c = im.getRGB(x, y);
				if (Math.max(Math.max((c >> 16) & 255, (c >> 8) & 255), c & 255) < 30) {
					n++;
				}
			}
		}
		return n;
	}

	private static long differing(BufferedImage a, BufferedImage b) {
		long n = 0;
		int w = Math.min(a.getWidth(), b.getWidth()), h = Math.min(a.getHeight(), b.getHeight());
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = a.getRGB(x, y), q = b.getRGB(x, y);
				int d = Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
				if (d > 24) {
					n++;
				}
			}
		}
		return n;
	}

	private static BufferedImage read(Path f) {
		try {
			return ImageIO.read(f.toFile());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static Eye eyeOf(String name, TestLand.Region region, int gy, int rd, OrEntityProps.Site pad) {
		double aimY = gy + 25;
		switch (name) {
			case "ground": {
				double d = Double.parseDouble(p("groundd", "60"));
				int g = TestLand.groundTop(region, (int) -d, 0);
				return new Eye(name, -d, g, 0.5, 0.5, gy + 30, 0.5, null);
			}
			case "high": {
				double d = Double.parseDouble(p("highd", "170"));
				return new Eye(name, -d, gy + 80, 0.5, 0.5, aimY, 0.5, null);
			}
			case "far": {
				double d = Double.parseDouble(p("fard", "330"));
				return new Eye(name, -d, gy + 60, 0.5, 0.5, aimY, 0.5, null);
			}
			case "edge": {
				double d = rd * 16 - 6;
				return new Eye(name, -d, gy + 30, 0.5, 0.5, aimY, 0.5, null);
			}
			case "padnear":
			case "padfar": {
				// (the entities run's eyes, near 16 and far 70 blocks from the pad: placed on the island as the picture has it, placePad; at first where the pad is on the still land)
				double d = name.equals("padnear") ? Double.parseDouble(p("near", "16")) : Double.parseDouble(p("far", "70"));
				return new Eye(name, pad.x() + 0.5 - 0.35 * d, pad.y() + 0.30 * d + 1.8 - 1.62, pad.z() + 0.5 - 0.88 * d, pad.x() + 1.0, pad.y() + 1.0, pad.z() + 0.5, d);
			}
			default:
				throw new AssertionError("no eye " + name);
		}
	}

	private static void place(TestServerContext server, Eye e) {
		double dx = e.ax() - e.x(), dy = e.ay() - (e.y() + 1.62), dz = e.az() - e.z();
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f", e.x(), e.y(), e.z(), yaw, pitch));
	}


	/** The client's Orrery islands now ({@code OrClient.geoNow}, package-private). */
	private static OrGeo geoNow() {
		try {
			var m = OrClient.class.getDeclaredMethod("geoNow");
			m.setAccessible(true);
			return (OrGeo) m.invoke(null);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A pad eye placed on its island as the picture has it at clock {@code t0} (as OrEntitiesRun's placeEye). */
	private static void placePad(TestServerContext server, OrGeo geo, OrEntityProps.Site s, float t0, Eye e) {
		double d = e.pad();
		double[] eyeLocal = {s.x() + 0.5 - 0.35 * d, s.y() + 0.30 * d + 1.8, s.z() + 0.5 - 0.88 * d};
		double[] aimLocal = {s.x() + 0.5 + 0.5, s.y() + 1.0, s.z() + 0.5};
		double[] eye = eyeLocal, aim = aimLocal;
		if (geo != null) {
			float at = OrFrame.of(t0, true, false, false, false).at();
			eye = drawn(geo, s.island(), at, eyeLocal);
			aim = drawn(geo, s.island(), at, aimLocal);
		}
		double dx = aim[0] - eye[0], dy = aim[1] - eye[1], dz = aim[2] - eye[2];
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f", eye[0], eye[1] - 1.62, eye[2], yaw, pitch));
	}

	private static double[] drawn(OrGeo geo, int island, float at, double[] p) {
		float[] a = geo.apply(island, at, geo.rel(p));
		return new double[] {a[0] + geo.origin[0] + 0.5, a[1] + geo.origin[1], a[2] + geo.origin[2] + 0.5};
	}


	/**
	 * The game's clouds (off, fast, fancy) and Distant Horizons' (off, on) in each combination, the same frame: islands and dust must not be painted as cloud or the
	 * reverse (the pass paints Distant Horizons' clouds, which float at the world's top plus 100, as clouds). Without Distant Horizons only the game's three.
	 */
	private static void cloudsAt(ClientGameTestContext ctx, Path out, Eye e, float t0, boolean dh, List<String> sheet) {
		String[] mc = {"off", "fast", "fancy"};
		String[] dhc = dh ? new String[] {"off", "on"} : new String[] {"none"};
		for (String c : mc) {
			for (String d : dhc) {
				ctx.runOnClient(m -> {
					m.options.cloudStatus().set(c.equals("fancy") ? net.minecraft.client.CloudStatus.FANCY : c.equals("fast") ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.OFF);
					if (dh) {
						dev.orbital.test.client.DhTest.clouds(d);
					}
				});
				ctx.waitTicks(8);
				String name = String.format(Locale.ROOT, "cl-%s-%05.2fs-mc%s-dh%s", e.name(), t0, c, d);
				shot(ctx, out, name);
				sheet.add(name + ".png");
			}
		}
	}

	/**
	 * The same frame as the mod draws it and then with one thing changed at a time (the class comment's diagnosis). Each picture is taken the same way: the
	 * camera sent away to where the firer stands, rested there, and put back at the eye {@code wait} ticks before it is taken, so that Distant Horizons'
	 * measure of how fast the camera is (it shrinks its overdraw radius while the camera is fast) is the same for every variant; {@code slow...} ones rest
	 * {@code slowwait} ticks (a hundred: the measure is a two second average) at the eye first.
	 */
	private static void diagAt(ClientGameTestContext ctx, TestServerContext server, Path out, Eye e, float t0, List<String> sheet, OrEntityProps.Site padSite, int gy, int wait) {
		String[] variants = p("variants", "base,keep,fadeset,noreduce,nodepth,nowarp,dhoff,noboxes,slowbase,slowkeep").split(",");
		String tag = String.format(Locale.ROOT, "dg-%s-%05.2fs-", e.name(), t0);
		for (String v : variants) {
			// (the same history for each: away, then back)
			server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", -170, gy + 60, 0));
			ctx.waitTicks(30);
			if (e.pad() != null) {
				placePad(server, ctx.computeOnClient(mc -> geoNow()), padSite, t0, e);
			} else {
				place(server, e);
			}
			ctx.runOnClient(mc -> vary(v, true));
			ctx.waitTicks(v.startsWith("slow") ? 100 : wait);
			if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
				System.out.println("[orbital-ordh] " + tag + v + ": its fade reads " + ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.fadeNow()) + "; " + ctx.computeOnClient(mc -> DhFade.describe()));
			}
			shot(ctx, out, tag + v);
			sheet.add(tag + v + ".png");
			if (p("depth", "1").equals("1")) {
				// (what the strike passes read as depth in the next frame: sky blue, the rest grey by distance)
				var done = dev.orbital.test.client.DepthShot.request(out.resolve(tag + v + "-depth.png"));
				ctx.waitTicks(4);
				try {
					System.out.println("[orbital-ordh] " + tag + v + " depth: " + done.getNow("not yet"));
				} catch (Throwable t) {
					System.out.println("[orbital-ordh] " + tag + v + " depth: " + t);
				}
			}
			ctx.runOnClient(mc -> vary(v, false));
		}
		ctx.waitTicks(4);
	}

	private static void vary(String v, boolean on) {
		switch (v) {
			case "keep" -> DhFade.mode = on ? "keep" : System.getProperty("orbital.orrery.dhfade", "auto");
			case "fadeset" -> {
				if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
					// (our own hook left out, Distant Horizons' own fade put to NONE in memory instead)
					DhFade.mode = on ? "keep" : System.getProperty("orbital.orrery.dhfade", "auto");
					System.out.println("[orbital-ordh] fade value in memory: " + dev.orbital.test.client.DhTest.fadeValue(on ? "NONE" : "DOUBLE_PASS"));
				}
			}
			case "noreduce" -> {
				if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
					System.out.println("[orbital-ordh] " + dev.orbital.test.client.DhTest.reduceOverdraw(on ? Boolean.FALSE : null));
				}
			}
			case "slowbase" -> { }
			case "slowkeep" -> DhFade.mode = on ? "keep" : System.getProperty("orbital.orrery.dhfade", "auto");
			case "nodepth" -> ClientState.dhDepth = !on;
			case "nowarp" -> DhWarp.mode = on ? "off" : System.getProperty("orbital.dhwarp", "on");
			case "dhoff" -> {
				if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
					dev.orbital.test.client.DhTest.rendering(!on);
				}
			}
			case "noboxes" -> OrGpuRender.off = on;
			case "mcclouds" -> {
				// (the game's own clouds off, and back to what the run asked for)
				var mc = net.minecraft.client.Minecraft.getInstance();
				String c = p("clouds", "off");
				mc.options.cloudStatus().set(on ? net.minecraft.client.CloudStatus.OFF : c.equals("fancy") ? net.minecraft.client.CloudStatus.FANCY
						: c.equals("fast") ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.OFF);
			}
			case "dhclouds" -> {
				if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
					dev.orbital.test.client.DhTest.clouds(on ? "off" : p("dhclouds", "on").equals("own") ? "on" : p("dhclouds", "on"));
				}
			}
			default -> {
			}
		}
	}

	private static Path shot(ClientGameTestContext ctx, Path out, String name) {
		ctx.runOnClient(mc -> dev.orbital.test.client.DepthShot.clearGlErrors());
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-ctest] screenshot " + f);
		return f;
	}

	/** How many pixels differ (by more than 6 in any channel) between two pictures of one size; -1 when they cannot be read. */
	private static int diffPixels(Path a, Path b) {
		try {
			BufferedImage x = ImageIO.read(a.toFile()), y = ImageIO.read(b.toFile());
			if (x == null || y == null || x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) {
				return -1;
			}
			int n = 0;
			for (int j = 0; j < x.getHeight(); j++) {
				for (int i = 0; i < x.getWidth(); i++) {
					int p = x.getRGB(i, j), q = y.getRGB(i, j);
					if (Math.abs((p >> 16 & 255) - (q >> 16 & 255)) > 6 || Math.abs((p >> 8 & 255) - (q >> 8 & 255)) > 6 || Math.abs((p & 255) - (q & 255)) > 6) {
						n++;
					}
				}
			}
			return n;
		} catch (IOException e) {
			return -1;
		}
	}

	private static float[] parseTimes(String s) {
		String[] t = s.split(",");
		float[] f = new float[t.length];
		for (int i = 0; i < t.length; i++) {
			f[i] = Float.parseFloat(t[i].trim());
		}
		Arrays.sort(f);
		return f;
	}

	private static List<String> props() {
		List<String> l = new ArrayList<>();
		for (String k : System.getProperties().stringPropertyNames()) {
			if (k.startsWith("orbital.ctest.") || k.startsWith("orbital.orrery.")) {
				l.add(k.substring("orbital.".length()) + "=" + System.getProperty(k));
			}
		}
		l.sort(null);
		return l;
	}

	private static String mods() {
		List<String> l = new ArrayList<>();
		for (String id : new String[] {"sodium", "iris", "distanthorizons", "spark", "lithium", "voxy"}) {
			FabricLoader.getInstance().getModContainer(id).ifPresent(m -> l.add(id + " " + m.getMetadata().getVersion().getFriendlyString()));
		}
		return l.isEmpty() ? "none besides Fabric API" : String.join(", ", l);
	}

	private static String row(String name, double[] v) {
		if (v.length == 0) {
			return "| " + name + " | 0 | | | | |\n";
		}
		double[] s = v.clone();
		Arrays.sort(s);
		return String.format(Locale.ROOT, "| %s | %d | %.2f | %.2f | %.2f | %.2f |\n", name, s.length, q(s, 0.5), q(s, 0.95), q(s, 0.99), s[s.length - 1]);
	}

	private static double q(double[] s, double f) {
		return s[Math.min(s.length - 1, (int) Math.floor(f * (s.length - 1) + 0.5))];
	}

	private static void write(Path f, String s) {
		try {
			Files.writeString(f, s);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
