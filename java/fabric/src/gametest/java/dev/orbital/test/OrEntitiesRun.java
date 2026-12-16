package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.client.ClientState;
import dev.orbital.client.OrClient;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.warp.OrEntityWarp;
import dev.orbital.orrery.OrFrame;
import dev.orbital.orrery.OrGeo;
import dev.orbital.test.client.FrameClock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * TEST ONLY (job D3): the Orrery's entities and block entities carried with their islands, in the real client. Run with
 * {@code tools/ctest.sh orentities [mods=DIR] [orbital.orrery.entities=off] ...} ({@code ClientStrikeTest} hands the run to this class for the laser key
 * {@code orentities}); the strike is the Orrery with the terrain on, in a throwaway world.
 *
 * <p>Keys ({@code -Pctest.x}): {@code view} (look): {@code look} (a spectator's eye, the clock held at each of {@code times} (12,20,30) while it takes
 * its pictures from beside the pad, near ({@code near}, 16 blocks) and far ({@code far}, 70), both placed on the island as the picture has it), {@code rider} (the firer
 * stands on the pad, third person, then first, the strike in real time: the player's own model and the hand), {@code timing} (a spectator's eye far
 * out, the strike in real time with {@code mobs} mobs on the islands, the frames timed); {@code mobs} (0), {@code island} (any: the island the pad is on),
 * {@code from}/{@code to} (30, 70: how far from the target the pad is looked for), {@code rd} (12), {@code land} (300), {@code w}, {@code h},
 * {@code end} (timing: the strike second to play to, 36), {@code out}.
 *
 * <p>Writes the pictures, {@code report.md} (what was put where, what the mod says it carried, the frames' times) and, with
 * {@code orbital.orrery.entities.log=FILE}, the mod's own line a carried thing a frame ({@code tools/sweep/orrery-entities-log.py} reads it).
 */
final class OrEntitiesRun {
	private OrEntitiesRun() {}

	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-orentities] step: " + s);
	}

	static void run(ClientGameTestContext ctx) {
		Laser laser = Laser.byKey("orrery");
		String view = p("view", "look");
		float[] times = parseTimes(p("times", "12,20,30"));
		int mobs = Integer.parseInt(p("mobs", "0"));
		int rd = Integer.parseInt(p("rd", "12"));
		double near = Double.parseDouble(p("near", "16")), far = Double.parseDouble(p("far", "70"));
		float endAt = Float.parseFloat(p("end", "36"));
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# The Orrery's entities carried with their islands in a real client (OrEntitiesRun, job D3)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		int reach = Integer.parseInt(p("land", "300"));
		TestLand.Region region = new TestLand.Region(0, 0, -reach - 60, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, 0, 0);
		OrEntityProps.Site site = OrEntityProps.find(region, gy, Integer.parseInt(p("from", "30")), Integer.parseInt(p("to", "70")), 5, Integer.parseInt(p("island", "-1")));
		if (site == null) {
			throw new AssertionError("no pad on one island from " + p("from", "30") + " to " + p("to", "70") + " blocks out");
		}
		notes.add(site.describe() + " (seed " + (int) OrEntityProps.seedOf(gy) + ")");
		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(rd);
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
		});
		step("creating the world");
		String info = "";
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode " + (view.equals("rider") ? "survival" : "spectator") + " @a");
			server.runCommand("weather clear");
			// (the player somewhere safe on the pad's ground first, so the chunks the pad is built in load)
			server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", site.x(), site.y() + 2, site.z() - 8));
			ctx.waitTicks(20);
			step("building the pad");
			notes.addAll(OrEntityProps.pad(server, site));
			if (mobs > 0) {
				notes.add(OrEntityProps.crowd(server, mobs, gy));
			}
			ctx.waitTicks(20);
			if (view.equals("rider")) {
				// (the firer on the pad, a few blocks from its middle, looking across it)
				server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f 20 12", site.x() + 0.5, site.y(), site.z() - 1.5));
			} else if (view.equals("timing")) {
				// (an eye out where the disc is in view: eyeout (110) blocks from the target on the far side from the pad, eyeup (60) up, looking at the target's air)
				double bx = -site.x(), bz = -site.z(), bl = Math.max(1.0, Math.hypot(bx, bz));
				double eyeOut = Double.parseDouble(p("eyeout", "110")), eyeUp = Double.parseDouble(p("eyeup", "60"));
				double ex = bx / bl * eyeOut, ez = bz / bl * eyeOut, ey = gy + eyeUp;
				double dx = 0.5 - ex, dy = gy + 30.0 - ey, dz = 0.5 - ez;
				float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
				float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
				server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", ex, ey, ez, yaw, pitch));
			}
			ctx.runOnClient(mc -> {
				ClientState.qualityFull = false;
				ClientState.qualityLite = false;
				ClientState.laser = "orrery";
				ClientState.dhDepth = true;
			});
			if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.limit(Integer.parseInt(p("dhchunks", "32")), Integer.parseInt(p("dhthreads", "2")))));
				notes.add(ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.fade(p("dhfade", "own"))));
			}
			step("waiting for the chunks");
			try {
				sp.getConnection().waitForChunksDownload(1200);
			} catch (AssertionError e) {
				notes.add("not every chunk in view had arrived after 60 s; went on without them");
			}
			try {
				sp.getConnection().waitForChunksRender();
			} catch (Throwable t) {
				ctx.waitTicks(100);
			}
			step("waiting for the strike passes to be built");
			long wu = System.currentTimeMillis() + 1000L * Long.parseLong(p("warmup", "300"));
			int doneSeen = 0;
			while (doneSeen < 2 && System.currentTimeMillis() < wu) {
				doneSeen = ctx.computeOnClient(mc -> dev.orbital.client.ShaderWarmup.allDone()) ? doneSeen + 1 : 0;
				ctx.waitTicks(doneSeen == 1 ? 20 : 10);
			}
			for (long until = System.currentTimeMillis() + Integer.parseInt(p("settle", "0")) * 1000L; System.currentTimeMillis() < until;) {
				ctx.waitTicks(20);
			}
			ctx.waitTicks(20);
			info = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			// (what the client has of the pad: its entities by kind, and whether the golem is burning there too)
			notes.add("in the pad's box on the client: " + ctx.computeOnClient(mc -> {
				java.util.Map<String, Integer> n = new java.util.TreeMap<>();
				for (var e : mc.level.entitiesForRendering()) {
					if (Math.abs(e.getX() - site.x()) < 8 && Math.abs(e.getZ() - site.z()) < 8) {
						n.merge(e.getType().toShortString() + (e.isOnFire() ? " (on fire)" : ""), 1, Integer::sum);
					}
				}
				return n.toString();
			}));
			// (before the strike: the mix as the game draws it on still land, from beside the pad)
			if (view.equals("look")) {
				placeEye(ctx, server, null, site, 0f, near, 0);
				ctx.waitTicks(8);
				shot(ctx, out, "ent-before-near");
				// (the firer stands outside the disc, so none of the islands carries them: they are a spectator, and ride nothing)
				server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", -170, gy + 60, 0));
				ctx.waitTicks(10);
			}

			step("firing");
			OrEntityProps.ignite(server, site);
			boolean[] ok = {false};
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
			List<String> carried = new ArrayList<>();
			float last = view.equals("timing") ? endAt : times[times.length - 1] + 1f;
			while (tick < last * 20f && safety++ < 20 * 400) {
				FrameClock.strikeSeconds = tick / 20f;
				ctx.waitTick();
				tick++;
				int st = ctx.computeOnClient(mc -> StrikeShader.lastTick());
				if (st != Integer.MIN_VALUE) {
					tick = st;
				}
				if (view.equals("timing")) {
					if (tick % 100 == 0) {
						step("strike tick " + tick);
						carried.add(String.format(Locale.ROOT, "at %.1f s: %s", tick / 20f, ctx.computeOnClient(mc -> OrEntityWarp.describe())));
					}
					continue;
				}
				while (ti < times.length && tick >= Math.round(times[ti] * 20f) - (view.equals("look") ? 6 : 0)) {
					float t0 = times[ti];
					if (view.equals("look")) {
						ctx.runOnClient(mc -> StrikeShader.heldClock = t0);
						ctx.waitTicks(6);
						String[] where = {"near", "far"};
						double[] dist = {near, far};
						for (int k = 0; k < 2; k++) {
							placeEye(ctx, server, ctx.computeOnClient(mc -> geoNow()), site, t0, dist[k], k);
							ctx.waitTicks(8);
							shot(ctx, out, String.format(Locale.ROOT, "ent-%05.2fs-%s", t0, where[k]));
						}
						notes.add(String.format(Locale.ROOT, "at %.1f s: %s", t0, ctx.computeOnClient(mc -> OrEntityWarp.describe())));
						ctx.runOnClient(mc -> StrikeShader.heldClock = Float.NaN);
					} else {
						// (rider: the third-person picture, then the first-person one, a few ticks apart)
						ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
						ctx.waitTicks(4);
						shot(ctx, out, String.format(Locale.ROOT, "ent-rider-%05.2fs-third", t0));
						ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
						ctx.waitTicks(4);
						shot(ctx, out, String.format(Locale.ROOT, "ent-rider-%05.2fs-first", t0));
						notes.add(String.format(Locale.ROOT, "at %.1f s: %s; %s", t0, ctx.computeOnClient(mc -> OrEntityWarp.describe()), ctx.computeOnClient(mc -> OrClient.describe())));
					}
					ti++;
				}
			}
			List<FrameClock.Frame> frames = FrameClock.stop();
			step("stopping the strike");
			server.runOnServer(Strike::stopAll);
			ctx.waitTicks(40);
			notes.addAll(carried);
			rep.append("- settings: ").append(String.join(" ", props())).append('\n');
			rep.append("- mods: ").append(mods()).append("; the carry is ").append(OrEntityWarp.SWITCH ? "on" : "OFF (-Dorbital.orrery.entities=off)").append('\n');
			rep.append("- device: ").append(info).append('\n');
			for (String n : notes) {
				rep.append("- ").append(n).append('\n');
			}
			rep.append("\n| frames of the strike | n | p50 | p95 | p99 | max |\n|---|---|---|---|---|---|\n");
			// (the strike's second 10 to 32: the islands are up and the mobs are carried; the first seconds and the swap are other costs)
			List<FrameClock.Frame> win = frames.stream().filter(f -> f.strikeSeconds() >= 10f && f.strikeSeconds() <= 32f).toList();
			rep.append(row("CPU ms (10 to 32 s)", win.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray()));
			rep.append(row("GPU ms (10 to 32 s)", win.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray()));
			rep.append(row("CPU ms (all)", frames.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray()));
			write(out.resolve("frames.csv"), framesCsv(frames));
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
			throw new AssertionError("the entities test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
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

	/**
	 * The spectator's eye {@code dist} blocks from the pad's middle, north-west and above it in the pad's own frame, looking at its middle: where the picture has
	 * that (the island's place at clock {@code t0} through {@code OrGeo.apply}; before the strike ({@code geo} null) where it is on the still land).
	 */
	private static void placeEye(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, OrGeo geo, OrEntityProps.Site s, float t0,
			double dist, int k) {
		double[] eyeLocal = {s.x() + 0.5 - 0.35 * dist, s.y() + 0.30 * dist + 1.8, s.z() + 0.5 - 0.88 * dist};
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

	private static void shot(ClientGameTestContext ctx, Path out, String name) {
		ctx.runOnClient(mc -> dev.orbital.test.client.DepthShot.clearGlErrors());
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-ctest] screenshot " + f);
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

	private static String framesCsv(List<FrameClock.Frame> fr) {
		StringBuilder b = new StringBuilder("strike_s,cpu_ms,gpu_ms,pass_gpu_ms\n");
		for (FrameClock.Frame f : fr) {
			b.append(String.format(Locale.ROOT, "%.2f,%.3f,%.3f,%.3f\n", f.strikeSeconds(), f.cpuMs(), f.gpuMs(), f.passGpuMs()));
		}
		return b.toString();
	}

	private static void write(Path f, String s) {
		try {
			Files.writeString(f, s);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
