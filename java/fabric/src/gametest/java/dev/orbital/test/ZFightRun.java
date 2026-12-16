package dev.orbital.test;

import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.client.ClientState;
import dev.orbital.client.OrClient;
import dev.orbital.client.StrikeShader;
import dev.orbital.orrery.OrFrame;
import dev.orbital.orrery.OrGeo;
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
 * TEST ONLY (2026-12-12, the grass that "z-fights with itself" under a world warp). Run with {@code tools/ctest.sh zfight [mods=DIR] [keys...]}
 * ({@code ClientStrikeTest} hands the run to this class for the laser key {@code zfight}). Two gardens of crossed plants (short grass, flowers, ferns,
 * wheat) and two leaf blocks side by side are made in a throwaway world: one on the still land 130 blocks west of the target (outside every disc of
 * the Orrery's), and one on an island of the Orrery's (a pad {@code OrEntityProps.find} finds on one island). Then, for each laser of {@code lasers}
 * (orrery, fold, earthquake, worldeater), the strike is fired at (0, gy, 0) and at each of its moments (the strike's clock held there, as the other client
 * runs do) a spectator's eye looks at each garden from 8 blocks, once, and again from an eye {@code shift} (0.002) of a block along: z-fighting is a pattern
 * of depth rounding, which an eye that does not move repeats picture for picture and one that moves does not, so the pixels the pair differs in are the
 * flicker. The same pair is taken before the strike (the land as the game draws it) and after it.
 *
 * <p>Keys ({@code -Pctest.x}): {@code lasers}, {@code t.LASER} (the moments, seconds after firing; the Fold's clock runs 4 s behind: its default 12,16,24 are its 8, 12, 20),
 * {@code shift}, {@code freezetick} (1: the game's ticks frozen while a pair is taken), {@code rd} (12), {@code gardens} (still,island), {@code w}, {@code h}, {@code out}, {@code terrain} (the Orrery's islands need it: 1 for it, 0 for the others).
 * The report lists, for each picture pair, how many pixels of the garden's window differ by more than 24 of 765 summed over the channels ({@code flicker}).
 */
final class ZFightRun {
	private ZFightRun() {}

	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-zfight] step: " + s);
	}

	/** A garden: its middle (on the ground), the island it is on (-1: the still land) and half its side. */
	private record Garden(String name, int x, int y, int z, int island, int half) {}

	static void run(ClientGameTestContext ctx) {
		String[] lasers = p("lasers", "orrery,fold,earthquake,worldeater").split(",");
		String[] garden = p("gardens", "still,island").split(",");
		int rd = Integer.parseInt(p("rd", "12"));
		double shift = Double.parseDouble(p("shift", "0.002"));
		int wait = Integer.parseInt(p("eyewait", "8"));
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# Plants under the world warps: flicker between two eyes (ZFightRun)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		int reach = Integer.parseInt(p("land", "300"));
		TestLand.Region region = new TestLand.Region(0, 0, -reach - 60, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, 0, 0);
		List<Garden> gardens = new ArrayList<>();
		int sx = Integer.parseInt(p("still", "-130"));
		gardens.add(new Garden("still", sx, TestLand.groundTop(region, sx, 0), 0, -1, 8));
		OrEntityProps.Site pad = OrEntityProps.find(region, gy, 30, 70, 8, -1);
		if (pad != null) {
			gardens.add(new Garden("island", pad.x(), pad.y(), pad.z(), pad.island(), 8));
		} else {
			notes.add("no pad on one island: the island garden is left out");
		}
		gardens.removeIf(g -> !Arrays.asList(garden).contains(g.name()));
		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(rd);
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
			mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		});
		String info = "";
		step("creating the world");
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode spectator @a");
			server.runCommand("weather clear");
			for (Garden g : gardens) {
				step("building the " + g.name() + " garden");
				server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", g.x(), g.y() + 6, g.z() - 10));
				try {
					sp.getConnection().waitForChunksDownload(1200);
				} catch (AssertionError ex) {
					notes.add("not every chunk in view had arrived at the " + g.name() + " garden after 60 s; went on without them");
				}
				ctx.waitTicks(20);
				build(server, g);
				ctx.waitTicks(30);
			}
			step("waiting for the chunks to be drawn");
			ctx.waitTicks(60);
			if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
				// (its far land kept small: dhchunks (32) chunks, dhthreads (2) threads, as the other client runs; then time to build it, settle (20) seconds)
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.limit(Integer.parseInt(p("dhchunks", "32")), Integer.parseInt(p("dhthreads", "2")))));
				for (long until = System.currentTimeMillis() + Integer.parseInt(p("settle", "20")) * 1000L; System.currentTimeMillis() < until;) {
					ctx.waitTicks(20);
				}
			}
			info = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			// ---- before any strike: the land as the game draws it ----
			for (Garden g : gardens) {
				if (g.island() < 0) {
					pair(ctx, server, out, "before", g, null, 0f, shift, wait, notes, w, h);
				}
			}
			for (String laser : lasers) {
				boolean orrery = laser.equals("orrery");
				ctx.runOnClient(mc -> {
					ClientState.qualityFull = false;
					ClientState.qualityLite = false;
					ClientState.laser = laser;
					ClientState.dhDepth = true;
				});
				step("waiting for the strike passes of " + laser);
				long wu = System.currentTimeMillis() + 1000L * Long.parseLong(p("warmup", "400"));
				int doneSeen = 0;
				while (doneSeen < 2 && System.currentTimeMillis() < wu) {
					doneSeen = ctx.computeOnClient(mc -> dev.orbital.client.ShaderWarmup.allDone()) ? doneSeen + 1 : 0;
					ctx.waitTicks(doneSeen == 1 ? 20 : 10);
				}
				float[] times = parseTimes(p("t." + laser, switch (laser) {
					case "orrery" -> "8,14,22";
					case "fold" -> "12,16,24";
					case "earthquake" -> "8,14,20";
					default -> "14,24";
				}));
				server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", -170, gy + 60, 0));
				ctx.waitTicks(20);
				step("firing " + laser);
				boolean terrain = p("terrain", orrery ? "1" : "0").equals("1");
				boolean[] ok = {false};
				server.runOnServer(s -> {
					ServerPlayer pl = s.getPlayerList().getPlayers().get(0);
					Settings.Player o = Settings.of(pl.getUUID());
					o.laser = laser;
					o.terrain = terrain;
					o.quality = false;
					o.lite = false;
					o.skip = 0f;
					ok[0] = Strike.start(pl, new Vec3(0.5, gy, 0.5), 0, gy - 1, 0, terrain);
				});
				if (!ok[0]) {
					fails.add(laser + ": Strike.start returned false");
					continue;
				}
				int lead = laser.equals("fold") ? Math.round(dev.orbital.fold.FdGeo.FD_LEAD * 20f) : 0;
				int ti = 0, tick = 0, safety = 0;
				float last = times[times.length - 1] + 1f;
				while (ti < times.length && tick < (last + 40f) * 20f && safety++ < 20 * 600) {
					ctx.waitTick();
					tick++;
					int st = ctx.computeOnClient(mc -> StrikeShader.lastTick());
					if (st != Integer.MIN_VALUE) {
						tick = st + lead;
					}
					while (ti < times.length && tick >= Math.round(times[ti] * 20f) - 6) {
						float t0 = times[ti];
						ctx.runOnClient(mc -> StrikeShader.heldClock = t0);
						ctx.waitTicks(6);
						// (the game's ticks frozen, so the partial tick the warps add to their clock is the same in both pictures of a pair: the Earthquake's and the
						// World Eater's land moves within a tick, and the pair would differ by that, not by the plants)
						boolean freezeTicks = p("freezetick", "1").equals("1");
						if (freezeTicks) {
							server.runCommand("tick freeze");
							ctx.waitTicks(4);
						}
						for (Garden g : gardens) {
							if (g.island() >= 0 && !orrery) {
								continue;
							}
							pair(ctx, server, out, laser + "-" + String.format(Locale.ROOT, "%05.2fs", t0), g, orrery ? ctx.computeOnClient(mc -> geoNow()) : null, t0, shift, wait, notes, w, h);
						}
						if (p("wide", "1").equals("1")) {
							// (and a wide picture of the land from 90 blocks west, 30 up, for comparing two runs of one moment: what else the change to the backs changes)
							put(server, new double[][] {{-90.0, gy + 30.0, 0.5}, {0.5, gy + 8.0, 0.5}});
							ctx.waitTicks(wait);
							shot(ctx, out, laser + "-" + String.format(Locale.ROOT, "%05.2fs", t0) + "-wide");
						}
						if (freezeTicks) {
							server.runCommand("tick unfreeze");
							ctx.waitTicks(2);
						}
						ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
						ti++;
					}
				}
				step("stopping " + laser);
				server.runOnServer(Strike::stopAll);
				ctx.waitTicks(80);
				for (Garden g : gardens) {
					if (g.island() < 0) {
						pair(ctx, server, out, laser + "-after", g, null, 0f, shift, wait, notes, w, h);
					}
				}
			}
			rep.append("- mods: ").append(mods()).append('\n');
			rep.append("- device: ").append(info).append('\n');
			rep.append("- settings: ").append(String.join(" ", props())).append('\n');
			rep.append("\n## Pairs (the pixels of the garden's window that differ by more than 24 summed over the channels between an eye and one ").append(shift).append(" of a block along)\n\n");
			for (String n : notes) {
				rep.append("- ").append(n).append('\n');
			}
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
			throw new AssertionError("the plants test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	/** The garden: flat, grass over dirt, plants in rows, wheat on farmland, two leaf blocks side by side, the air over it clear. */
	private static void build(TestServerContext server, Garden g) {
		int x = g.x(), y = g.y(), z = g.z(), h = g.half();
		server.runOnServer(srv -> {
			for (int cx = (x - h - 2) >> 4; cx <= (x + h + 2) >> 4; cx++) {
				for (int cz = (z - h - 2) >> 4; cz <= (z + h + 2) >> 4; cz++) {
					srv.overworld().getChunk(cx, cz);
				}
			}
		});
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dirt", x - h, y - 4, z - h, x + h, y - 2, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - h, y - 1, z - h, x + h, y - 1, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - h, y, z - h, x + h, y + 12, z + h));
		String[] rows = {"short_grass", "short_grass", "poppy", "short_grass", "fern", "dandelion", "short_grass", "azure_bluet", "short_grass"};
		for (int i = 0; i < 2 * h + 1; i++) {
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", x - h + i, y, z - h, x - h + i, y, z + h - 4, rows[i % rows.length]));
		}
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:farmland", x - h, y - 1, z + h - 3, x + h, y - 1, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:wheat[age=7]", x - h, y, z + h - 3, x + h, y, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_leaves[persistent=true]", x + 3, y, z - 2, x + 4, y + 1, z));
	}

	/** The eye of a garden at clock {@code t0} (local: eight blocks west of its middle, three up, looking at its middle), moved with its island, {@code dx} along. */
	private static double[][] eye(Garden g, OrGeo geo, float t0, double dx) {
		double[] eyeLocal = {g.x() + 0.5 - 8.0 + dx, g.y() + 3.0, g.z() + 0.5 + dx * 0.37};
		double[] aimLocal = {g.x() + 0.5 + 1.0, g.y() + 0.6, g.z() + 0.5};
		if (geo != null && g.island() >= 0) {
			float at = OrFrame.of(t0, true, false, false, false).at();
			return new double[][] {drawn(geo, g.island(), at, eyeLocal), drawn(geo, g.island(), at, aimLocal)};
		}
		return new double[][] {eyeLocal, aimLocal};
	}

	private static void put(TestServerContext server, double[][] e) {
		double[] eye = e[0], aim = e[1];
		double dx = aim[0] - eye[0], dy = aim[1] - eye[1], dz = aim[2] - eye[2];
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.5f %.5f %.5f %.3f %.3f", eye[0], eye[1] - 1.62, eye[2], yaw, pitch));
	}

	/** Two pictures of garden {@code g} an eye's {@code shift} of a block apart; notes how many pixels of its window differ. */
	private static void pair(ClientGameTestContext ctx, TestServerContext server, Path out, String tag, Garden g, OrGeo geo, float t0, double shift, int wait, List<String> notes,
			int w, int h) {
		String base = tag + "-" + g.name();
		put(server, eye(g, geo, t0, 0.0));
		ctx.waitTicks(wait);
		Path a = shot(ctx, out, base + "-a");
		put(server, eye(g, geo, t0, shift));
		ctx.waitTicks(wait);
		Path b = shot(ctx, out, base + "-b");
		int[] d = differing(a, b, (int) (w * 0.10), (int) (h * 0.35), (int) (w * 0.80), (int) (h * 0.60));
		notes.add(String.format(Locale.ROOT, "%s: flicker %d of %d pixels (%.2f%%)", base, d[0], d[1], d[1] == 0 ? 0.0 : 100.0 * d[0] / d[1]));
		System.out.println("[orbital-zfight] " + notes.get(notes.size() - 1));
	}

	private static Path shot(ClientGameTestContext ctx, Path out, String name) {
		ctx.runOnClient(mc -> dev.orbital.test.client.DepthShot.clearGlErrors());
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-ctest] screenshot " + f);
		return f;
	}

	/** Pixels of the window (x, y, width, height) that differ by more than 24 summed over the channels, and the window's size; {-1, 0} when unreadable. */
	private static int[] differing(Path a, Path b, int x0, int y0, int ww, int wh) {
		try {
			BufferedImage x = ImageIO.read(a.toFile()), y = ImageIO.read(b.toFile());
			if (x == null || y == null || x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) {
				return new int[] {-1, 0};
			}
			int n = 0, all = 0;
			for (int j = y0; j < Math.min(y0 + wh, x.getHeight()); j++) {
				for (int i = x0; i < Math.min(x0 + ww, x.getWidth()); i++) {
					int p = x.getRGB(i, j), q = y.getRGB(i, j);
					all++;
					if (Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255)) > 24) {
						n++;
					}
				}
			}
			return new int[] {n, all};
		} catch (IOException e) {
			return new int[] {-1, 0};
		}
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

	private static double[] drawn(OrGeo geo, int island, float at, double[] p) {
		float[] a = geo.apply(island, at, geo.rel(p));
		return new double[] {a[0] + geo.origin[0] + 0.5, a[1] + geo.origin[1], a[2] + geo.origin[2] + 0.5};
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
			if (k.startsWith("orbital.ctest.") || k.startsWith("orbital.warp.") || k.startsWith("orbital.orrery.")) {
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

	private static void write(Path f, String s) {
		try {
			Files.writeString(f, s);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
