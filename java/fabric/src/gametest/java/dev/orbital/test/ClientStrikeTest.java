package dev.orbital.test;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.orbital.Laser;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.client.ClientState;
import dev.orbital.test.client.FrameClock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * TEST ONLY. The client strike test: the real game (client and integrated server) on a generated world, one laser fired at a
 * fixed target, screenshots at set moments, every frame's CPU and GPU time and every server tick's time, and a failure on a crash
 * or an error in the log. Run it with tools/ctest.sh (docs/TESTING.md, "Client strike tests"); settings come in as system
 * properties `orbital.ctest.*` (build.gradle passes -Pctest.x=y as -Dorbital.ctest.x=y):
 * <ul>
 * <li>laser (payload): a Laser key. times (4,10,18): the moments, in seconds after the strike fires, to take a screenshot at
 * by the strike's own clock (the Fold's runs FD_LEAD = 4 s behind: its times=54 is its 50.0 s; the report gives each moment's eye and clock).</li>
 * <li>land (the laser's range, 200 to 420): the test land's reach round the target, in blocks.</li>
 * <li>height (0): the player's platform raised this many blocks over the land (to see far land over the trees).</li>
 * <li>dist (150): the player's distance from the target, along -x. aim (30): how far over the target's ground they look.
 * floor (14): how far the player's stone floor runs in front of them (small with height, or it hides the land).</li>
 * <li>scene (plain): plain, or occluders (white stained glass over the target, stone and oak leaves either side, a pool of water
 * below, the designator in hand) to see whether the effects draw over what is in front of them.</li>
 * <li>terrain (0): 1 lets the strike change the land. quality (fast): fast, full or performance. dhdepth (1): /orbital dhdepth.</li>
 * <li>rd (12): render distance in chunks. oit (0): 1 turns on the game's improved transparency. w, h (1280, 720): the window.</li>
 * <li>cams (none): the eye's places, one for each moment in order (the last one stays): `ex:ey:ez:ax:ay:az` joined by `;`, the eye at (ex, ground + ey, ez)
 * and aimed at (ax, ground + ay, az), all from the target's column; the player flies there (creative flight) before the picture is taken.
 * freeze (0): 1 holds the client's clock at the first moment and takes a picture from every eye of cams then (the server's land is as it is), with the
 * Orrery's culling off, the disc alone and the posed bounds in turn (OrCull.setMode), and says how many pixels the last two differ from the first in;
 * timing (0): that many ticks of frames timed (CPU and GPU, p50 and p95) in each of the three, two rounds each way, for the first timingcams (2) eyes;
 * shots (1): 0 leaves the pictures out (a timing run); sweep (0): 1 steps the held clock on (sweepsteps 5 steps of sweepstep 2 s) with the eye still, for the eyes from sweepfrom (5) on.
 * (orbital.orrery.cull=off, a mod switch: the Orrery's culling zone left out, for comparing.)</li>
 * <li>framesfrom, framesto (none): a picture of EVERY frame whose strike clock (the Orrery's: OrClient.clockNow) lies in that span of seconds, into
 * frames/ in the output folder (FrameShots; this slows the frames, so the frame times of such a run are not to be quoted). Every run's frames.csv
 * also has each frame's wall time since the one before and, for the Orrery, its probe (OrClient.probe: the clock, whether it holds and the warp is on,
 * the meshes taken, the builder's queued jobs and busy threads, the sections and KiB that wait).</li>
 * <li>mid (none): ACTION@T, a thing done to the world as the strike's clock reaches T (the Orrery's hold: T 36, as it holds the old land), and the
 * client's state written before and after (OrClient.describe, whether the terrain hold is on, the sections whose mesh waits, the wide hidden budget):
 * stop (the strike stopped, as /orbital stop), second (the same strike fired again), dim (the player sent to the Nether), leave (the world left with
 * the strike on; the state written after it is closed). reload (0): 1 compares, once the strike is stopped, the picture the client holds with the
 * picture after every section is built again from the world (levelRenderer.invalidateCompiledGeometry: the game's own F3+A): the pixels that differ are land the hold left stale.</li>
 * <li>camlead (0): with cams, the eye is flown to each moment's place this many seconds earlier (the chunks of a place far from the last are in and meshed by the picture).
 * <li>landfirst (none): hold fires through FireHold as the designator does (an Orrery's shot then waits for the chunks round its target to be loaded: the
 * note says for how long); with dist and rd a chosen part of its land is loaded at the shot (dist 450, rd 12: none of it; 250: the western half), terrain=1.
 * disk (0): 1 visits the target first (visit (240) ticks), saves, goes away and waits (unloadwait (90) s) for its land to unload, so the shot finds it on disk.
 * (orbital.test.genms=N: each chunk of the test land takes N ms more to make; orbital.fire.land=off, orbital.edit.late=off: the switches the hold compares.)</li>
 * <li>skip (0): the strike starts this far in (seconds; terrain off only), as `/orbital skip` does.</li>
 * <li>hold (0): 1 fires nothing and keeps the game running in real time for tools/mcctl.py (the mod's control channel, with
 * orbital.ctl=PORT) until it asks to quit or holdfor (600) seconds pass.</li>
 * <li>items (0): 1 fires nothing and takes the Orbital Override's pictures instead (ItemShots: the hotbar, first and third person,
 * idle and charging, the charging pose with other use animations for comparison). With keyhint=1 instead: the mark's key hint,
 * the wheel's key bound to R, rebound to G and unbound.</li>
 * <li>settle (0): seconds of real time to wait after the land is in (Distant Horizons builds its far land on threads of its
 * own). end (0): 1 plays the strike to its end before stopping it. out (build/ctest): where everything is written.</li>
 * <li>farground: ab also takes each moment's screenshot without the ground past the render distance (NAME-TTs-noground.png;
 * StrikeDepth.mergeGround). The whole run without it: orbital.farground=off.</li>
 * </ul>
 */
public class ClientStrikeTest implements FabricClientGameTest {
	/** Where the test is and when it last moved on: the watchdog dumps every thread's stack when it stops moving. */
	private static volatile String step = "starting";
	private static volatile long stepNs = System.nanoTime();

	private static void step(String s) {
		step = s;
		stepNs = System.nanoTime();
		System.out.println("[orbital-ctest] step: " + s);
	}

	/** Every 10 s: no progress for 60 s writes all threads' stacks to stall-N.txt (and says so), again every 60 s it lasts. */
	private static void watchdog(Path out) {
		Thread t = new Thread(() -> {
			long last = 0;
			int n = 0;
			while (true) {
				try {
					Thread.sleep(10_000);
				} catch (InterruptedException e) {
					return;
				}
				long now = System.nanoTime();
				if (now - stepNs > 60_000_000_000L && now - last > 60_000_000_000L) {
					last = now;
					StringBuilder b = new StringBuilder("stalled at: " + step + "\n\n");
					for (var e : Thread.getAllStackTraces().entrySet()) {
						b.append(e.getKey()).append('\n');
						for (StackTraceElement f : e.getValue()) {
							b.append("    at ").append(f).append('\n');
						}
						b.append('\n');
					}
					Path f = out.resolve("stall-" + (++n) + ".txt");
					write(f, b.toString());
					System.out.println("[orbital-ctest] STALLED at " + step + ": thread stacks in " + f);
				}
			}
		}, "orbital-ctest-watchdog");
		t.setDaemon(true);
		t.start();
	}

	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		String key = p("laser", "payload");
		if (key.equals("orrender") || key.equals("ordriver") || key.equals("ormachine") || key.equals("orrubble") || key.equals("orload") || key.equals("orride")) {
			return; // (not lasers: OrRenderClientTest, the Orrery's boxes and rubble in a real frame; OrDriverClientTest, its islands and sky; OrRideClientTest, the rider's view and the gears)
		}
		if (key.equals("zfight")) {
			ZFightRun.run(ctx); // (plants under a world warp, eye by eye: ZFightRun, 2026-12-12)
			return;
		}
		if (key.equals("ordh")) {
			OrDhRun.run(ctx); // (the Orrery with and without Distant Horizons, eye by eye: OrDhRun, job Q1)
			return;
		}
		if (key.equals("orentities")) {
			OrEntitiesRun.run(ctx); // (the Orrery's entities carried with their islands: OrEntitiesRun, job D3)
			return;
		}
		Laser laser = Laser.byKey(key);
		if (laser == null) {
			throw new AssertionError("no laser " + key);
		}
		float[] times = parseTimes(p("times", "4,10,18"));
		int dist = Integer.parseInt(p("dist", "150"));
		int aim = Integer.parseInt(p("aim", "30"));
		List<double[]> cams = new ArrayList<>();
		if (!p("cams", "").isEmpty()) {
			for (String c : p("cams", "").split(";")) {
				String[] v = c.trim().split(":");
				double[] d = new double[6];
				for (int k = 0; k < 6; k++) {
					d[k] = Double.parseDouble(v[k]);
				}
				cams.add(d);
			}
		}
		boolean freeze = p("freeze", "0").equals("1");
		String scene = p("scene", "plain");
		boolean terrain = p("terrain", "0").equals("1");
		String quality = p("quality", "fast");
		float skip = Float.parseFloat(p("skip", "0"));
		String mid = p("mid", "");
		String midAct = mid.isEmpty() ? "" : mid.substring(0, mid.indexOf('@'));
		float midAt = mid.isEmpty() ? 0f : Float.parseFloat(mid.substring(mid.indexOf('@') + 1));
		boolean midDone = false, midLeave = midAct.equals("leave");
		if (skip > 0f && terrain) {
			throw new AssertionError("skip needs terrain off (as /orbital skip does): the land before then would be left out");
		}
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		watchdog(out);
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		StringBuilder rep = new StringBuilder();
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}

		// the land: TestLand's hills, trees, pond and lava pool round the target (0, 0), wide enough for the view and the strike
		// (land: the test land's reach round the target; by default the laser's own range up to 420)
		int reach = Integer.parseInt(p("land", String.valueOf((int) Math.max(200, laser.range() > 0 ? Math.min(laser.range(), 420) : 200))));
		if (key.equals("supervolcano")) {
			// (its vent where it is aimed, as the server game test has it: on the test land, not 1,000 blocks further on)
			dev.orbital.supervolcano.VolcanoPlan.ventShift = false;
		}
		TestLand.Region region = new TestLand.Region(0, 0, -dist - 160, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, 0, 0);
		int px = -dist, pz = 0;
		// (height: the player's platform that far over the land, to see over the trees to the far land)
		int py = TestLand.groundTop(region, px, pz) + Integer.parseInt(p("height", "0"));

		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(Integer.parseInt(p("rd", "12")));
			String sky = p("clouds", ""); // (the game's own clouds: fancy, fast or off; as they come if not given)
			if (!sky.isEmpty()) {
				mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.valueOf(sky.toUpperCase()));
			}
			mc.options.improvedTransparency().set(p("oit", "0").equals("1"));
			// (silent: tools/ctest.sh also sends the sound to OpenAL's null device)
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(Boolean.getBoolean("orbital.ctest.soundlog") ? 1.0 : 0.0); // (sounds at no volume are never started, so the log of where they are needs some: ctest.sh gives the game no output device)
			// (particles=minimal: the game's own particles off, to tell them from the strike pass's drawing)
			if (p("particles", "all").equals("minimal")) {
				mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
			}
			// (no vsync, and 60 frames a second at most: uncapped, the card renders hundreds a second and its coils whine;
			// fps=260 lifts the cap, as before 2026-11-24, for frame-time numbers comparable with earlier runs)
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			// (and no AFK slow-down: with no one at the keyboard the game drops to 30 frames a second after a minute and 10 after
			// ten, and in lock step the whole test with it)
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			// (no chat over the picture)
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
		});
		step("creating the world");
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			step("setting the scene");
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode creative @a");
			server.runCommand("weather clear");
			if (p("disk", "0").equals("1")) {
				// [land first] the land generated and saved first, then let go: the shot finds it on disk, not loaded (disk=1)
				step("land first: visiting the target so its land is made and saved");
				server.runCommand(String.format(Locale.ROOT, "tp @a 0.5 %d 0.5", gy + 40));
				ctx.waitTicks(Integer.parseInt(p("visit", "240")));
				server.runCommand("save-all flush");
				step("land first: away from it, waiting for its land to unload");
			}
			double ex = px + 0.5, ey = py + 1.62, ez = pz + 0.5;
			double dx = 0.5 - ex, dy = gy + aim - ey, dz = 0.5 - ez;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			// (the scene is built once the player's spot is loaded: a fill into chunks not loaded fails without a word)
			step("waiting for the player's spot");
			// (the chunks the scene is built in loaded here and now, on the server's thread: right after the teleport they may not
			// even be asked for yet, and a fill into chunks not loaded fails without a word)
			server.runOnServer(s2 -> {
				for (int cx = (px - 4) >> 4; cx <= (px + 14) >> 4; cx++) {
					for (int cz = (pz - 7) >> 4; cz <= (pz + 7) >> 4; cz++) {
						s2.overworld().getChunk(cx, cz);
					}
				}
			});
			chunksDownloaded(sp, notes);
			ctx.waitTicks(10);
			step("building the scene");
			// the player's spot, levelled: a stone floor, clear air over it
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", px - 4, py, pz - 7, px + 14, py + 24, pz + 7));
			// (floor: how far the stone floor runs in front of the player, 14 by default; a small one with height= so the floor
			// does not hide the land below the view)
			int floor = Integer.parseInt(p("floor", "14"));
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", px - 4, py - 1, pz - 7, px + floor, py - 1, pz + 7));
			if (scene.equals("occluders")) {
				// 5 blocks out, each tall enough to fill the screen's height there: white stained glass over the middle of the view (the
				// target behind it), a stone pillar left of it, persistent oak leaves (cut-out) right of it; a pool of water across the
				// view's lower part, its far edge 12 out
				server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:white_stained_glass", px + 5, py, pz, px + 5, py + 16, pz));
				server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", px + 5, py, pz - 2, px + 5, py + 16, pz - 1));
				server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_leaves[persistent=true]", px + 5, py, pz + 1, px + 5, py + 16, pz + 2));
				server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:water", px + 2, py - 1, pz - 5, px + 12, py - 1, pz + 5));
				server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", px + 2, py - 2, pz - 5, px + 12, py - 2, pz + 5));
				server.runCommand("item replace entity @a weapon.mainhand with orbitallaser:orbital_override");
			}

			// (and there again, on the floor now built: the player may have fallen while it was)
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			if (!server.computeOnServer(s2 -> s2.overworld().getBlockState(new net.minecraft.core.BlockPos(px, py - 1, pz)).is(net.minecraft.world.level.block.Blocks.STONE))) {
				fails.add("the player's floor was not built (the scene's fill commands did not take)");
			}
			if (scene.equals("occluders")) {
				boolean built = server.computeOnServer(s2 -> s2.overworld().getBlockState(new net.minecraft.core.BlockPos(px + 5, py + 8, pz - 2))
						.is(net.minecraft.world.level.block.Blocks.STONE));
				if (!built) {
					fails.add("the occluders were not built (the scene's fill commands did not take)");
				}
			}
			ctx.runOnClient(mc -> {
				ClientState.qualityFull = quality.equals("full");
				ClientState.qualityLite = quality.equals("performance");
				// (the laser picked, as on the wheel: the warm-up builds its passes before it fires, ShaderWarmup)
				ClientState.laser = key;
				ClientState.dhDepth = !p("dhdepth", "1").equals("0");
			});
			if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
				// (its far land kept small: dhchunks (32) chunks, dhthreads (2) threads)
				String dh = ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.limit(Integer.parseInt(p("dhchunks", "32")),
						Integer.parseInt(p("dhthreads", "2"))));
				notes.add(dh);
			}
			step("waiting for the chunks to arrive");
			chunksDownloaded(sp, notes);
			step("waiting for the chunks to be drawn");
			try {
				sp.getConnection().waitForChunksRender();
			} catch (Throwable t) {
				// (with Sodium the game's own section counts are not the ones drawn: give it time instead)
				ctx.waitTicks(100);
			}
			// (the strike passes' warm-up done first, at most warmup seconds (300): compiling them takes the driver's memory and the
			// frames' time, which are not the strike's)
			step("waiting for the strike passes to be built");
			long wu = System.currentTimeMillis() + 1000L * Long.parseLong(p("warmup", "300"));
			// (done twice, 20 ticks apart: the warm-up takes the laser's pick on a later client tick, and asked before that it said
			// done with only the plain pass built; a World Eater fired so drew without its pass for its first 40 s)
			int doneSeen = 0;
			while (doneSeen < 2 && System.currentTimeMillis() < wu) {
				doneSeen = ctx.computeOnClient(mc -> dev.orbital.client.ShaderWarmup.allDone()) ? doneSeen + 1 : 0;
				ctx.waitTicks(doneSeen == 1 ? 20 : 10);
				stepNs = System.nanoTime();
			}
			int settle = Integer.parseInt(p("settle", "0"));
			if (settle > 0) {
				long until = System.currentTimeMillis() + settle * 1000L;
				while (System.currentTimeMillis() < until) {
					ctx.waitTicks(20);
				}
			}
			if (p("fly", "0").equals("1")) {
				// (fly=1: the player hovering in creative flight where they stand, as one who watches from the air: the Unloading's void
				// leaves a flying player alone, and the land may go from under them)
				ctx.runOnClient(mc -> {
					// (lifted off the floor first: the game ends the flight of a player standing on the ground)
					mc.player.setPos(mc.player.getX(), mc.player.getY() + 1.5, mc.player.getZ());
					mc.player.getAbilities().flying = true;
					mc.player.onUpdateAbilities();
				});
				ctx.waitTicks(5);
			}
			ctx.waitTicks(20);
			step("the first screenshot");
			String info = ctx.computeOnClient(mc -> String.valueOf(RenderSystem.getDevice().getDeviceInfo()) + "; frame limit "
					+ mc.getFramerateLimitTracker().getFramerateLimit() + " (" + mc.getFramerateLimitTracker().getThrottleReason() + ")");
			shot(ctx, out, key + "-before");

			// the strike: the player's settings, then Strike.start as the designator calls it (the shader seed follows the target)
			if (p("items", "0").equals("1")) {
				// items=1: no strike; the Orbital Override in the hotbar, in the hand and charging, from first and third person (ItemShots)
				step("item pictures");
				ItemShots.run(ctx, server, out, ex, py, ez);
				rep.append("# Item pictures (ItemShots)\n\n- mods: ").append(mods()).append('\n');
			} else if (p("hold", "0").equals("1")) {
				// hold: no strike of its own; the game runs on in real time (20 ticks a second) for tools/mcctl.py to drive, until it
				// asks to quit or the hold's time (holdfor, seconds, default 600) is up
				step("holding for tools/mcctl.py (port " + Integer.getInteger("orbital.ctl", 0) + ")");
				long t0 = System.nanoTime(), n = 0, until = Long.parseLong(p("holdfor", "600")) * 1_000_000_000L;
				while (!dev.orbital.client.OrbitalCtl.quit && System.nanoTime() - t0 < until) {
					ctx.waitTick();
					n++;
					long ahead = t0 + n * 50_000_000L - System.nanoTime();
					if (ahead > 0) {
						try {
							Thread.sleep(ahead / 1_000_000L, (int) (ahead % 1_000_000L));
						} catch (InterruptedException e) {
							break;
						}
					}
					if (n % 20 == 0) {
						stepNs = System.nanoTime(); // (held, not stalled)
					}
				}
				server.runOnServer(Strike::stopAll);
				ctx.waitTicks(20);
				rep.append("# Client game held for tools/mcctl.py\n\n- mods: ").append(mods()).append('\n');
			} else {
			if (p("disk", "0").equals("1")) {
				// [land first] (the target's land let go and unloaded before the shot: up to unloadwait (90) seconds, and said how many of the box are loaded)
				long until = System.currentTimeMillis() + 1000L * Long.parseLong(p("unloadwait", "90"));
				int still = -1;
				while (System.currentTimeMillis() < until) {
					still = server.computeOnServer(s -> {
						int n = 0;
						for (int cx = -9; cx <= 9; cx++) {
							for (int cz = -9; cz <= 9; cz++) {
								n += s.overworld().getChunkSource().getChunkNow(cx, cz) != null ? 1 : 0;
							}
						}
						return n;
					});
					if (still == 0) {
						break;
					}
					ctx.waitTicks(20);
					stepNs = System.nanoTime();
				}
				String ul = "land first: " + still + " of the 361 chunks of the target's box still loaded at the shot (on disk, not loaded when 0)";
				notes.add(ul);
				System.out.println("[orbital-ctest] " + ul);
			}
			step("firing");
			boolean[] ok = {false};
			server.runOnServer(s -> {
				ServerPlayer pl = s.getPlayerList().getPlayers().get(0);
				Settings.Player o = Settings.of(pl.getUUID());
				o.laser = key;
				o.terrain = terrain;
				o.quality = quality.equals("full");
				o.lite = quality.equals("performance");
				// (skip: the strike starts that far in, as /orbital skip does; terrain off only)
				o.skip = terrain ? 0f : skip;
				if (p("landfirst", "").equals("hold")) {
					// [land first] (fired as the designator fires it: the shot waits for its land and the strike begins when it is there)
					ok[0] = dev.orbital.FireHold.fire(pl, new dev.orbital.FarTarget.Hit(new Vec3(0.5, gy, 0.5), new net.minecraft.core.BlockPos(0, gy - 1, 0)));
				} else {
					ok[0] = Strike.start(pl, new Vec3(0.5, gy, 0.5), 0, gy - 1, 0, terrain);
				}
			});
			if (!ok[0]) {
				fails.add("Strike.start returned false");
			}
			if (p("landfirst", "").equals("hold")) {
				// [land first] the shot may hold the strike back: how long, by the game's ticks and the wall clock
				long heldNs = System.nanoTime();
				int heldTicks = 0;
				while (heldTicks < 1500 && server.computeOnServer(s -> Strike.count()) == 0) {
					ctx.waitTick();
					heldTicks++;
					stepNs = System.nanoTime();
					if (heldTicks == 24) {
						// (a second in and still held: what the player sees, which should say LOADING)
						notes.add("land first: at 1.2 s of the hold the client says " + ctx.computeOnClient(mc -> "loading " + String.format(Locale.ROOT, "%.2f", dev.orbital.client.StatusPanel.loadingSeconds())
								+ " s, STOP STRIKE shown " + dev.orbital.client.ClientState.strikeOn()));
						shot(ctx, out, key + "-loading");
					}
				}
				String held = String.format(Locale.ROOT, "land first: the shot held the strike back %d ticks (%.2f s of wall time)", heldTicks, (System.nanoTime() - heldNs) / 1e9);
				notes.add(held);
				System.out.println("[orbital-ctest] " + held);
				if (heldTicks >= 1500) {
					fails.add("the strike never began after a shot that waits for its land");
				}
			}
			List<Double> tickMs = new ArrayList<>();
			TickTimer.install();
			TickTimer.sink = tickMs::add;
			// (the falling blocks alive in the world, once a second of the strike: falling.csv, the report's row)
			List<Integer> falling = new java.util.concurrent.CopyOnWriteArrayList<>();
			net.minecraft.server.MinecraftServer srv = server.computeOnServer(s -> s);
			int[] fallTick = {0};
			boolean[] fallOn = {true};
			TickTimer.everyTick(() -> {
				if (fallOn[0] && fallTick[0]++ % 20 == 0) {
					int n = 0;
					for (net.minecraft.server.level.ServerLevel l : srv.getAllLevels()) {
						for (net.minecraft.world.entity.Entity e : l.getAllEntities()) {
							n += e instanceof net.minecraft.world.entity.item.FallingBlockEntity ? 1 : 0;
						}
					}
					falling.add(n);
				}
			});
			FrameClock.start();
			if (key.equals("orrery")) {
				FrameClock.probe = dev.orbital.client.OrClient::probe;
			}
			if (!p("framesfrom", "").isEmpty()) {
				dev.orbital.test.client.FrameShots.arm(out.resolve("frames"), Float.parseFloat(p("framesfrom", "0")), Float.parseFloat(p("framesto", "99")));
			}
			// (the Fold's clock starts FD_LEAD under 0 as it fires: `times` are seconds since firing, its clock that much behind)
			int lead = key.equals("fold") ? Math.round(dev.orbital.fold.FdGeo.FD_LEAD * 20f) : 0;
			int tick = terrain ? 0 : Math.round(skip * 20f);
			float last = p("end", "0").equals("1") ? laser.length() + lead / 20f + 1f : times[times.length - 1];
			int ti = 0;
			// [land first] (camlead: the eye is flown to its place this many seconds before the moment's picture, so the chunks there are in and meshed)
			float camLead = Float.parseFloat(p("camlead", "0"));
			int camMoved = 0;
			while (tick < last * 20f) {
				FrameClock.strikeSeconds = tick / 20f;
				if (tick % 20 == 0) {
					step("strike tick " + tick);
				}
				ctx.waitTick();
				tick++;
				// (the strike's own clock, as its pass has it, whole ticks: not the ticks counted here. Each screenshot waits ticks for its
				// picture (Fabric's takeScreenshot), the depth picture too, and the strike runs on meanwhile: counted, the moments drifted
				// later and later behind the strike's, 0.45 s by the sixth shot. While the strike is on, its clock is the one taken)
				int st = ctx.computeOnClient(mc -> dev.orbital.client.StrikeShader.lastTick());
				if (st != Integer.MIN_VALUE) {
					tick = st + lead;
				}
				if (!midAct.isEmpty() && !midDone && tick >= Math.round(midAt * 20f)) {
					midDone = true;
					midScenario(ctx, server, midAct, notes, gy, terrain);
					if (midLeave || midAct.equals("dim")) {
						// (the world left, or another world: the strike's clock on the client stops there for good, and this loop would wait on it)
						break;
					}
				}
				while (camLead > 0f && !cams.isEmpty() && camMoved < times.length && tick >= Math.round((times[camMoved] - camLead) * 20f)) {
					eye(ctx, server, gy, cams.get(Math.min(camMoved, cams.size() - 1)));
					camMoved++;
				}
				while (ti < times.length && tick >= Math.round(times[ti] * 20f)) {
					if (freeze && !cams.isEmpty()) {
						// (freeze: the client's clock held at this moment while every eye in cams takes its picture, the land on the server as it is)
						float t0 = times[ti];
						ctx.runOnClient(mc -> dev.orbital.client.StrikeShader.heldClock = t0);
						ctx.waitTicks(4);
						// (the client's chunk columns of the disc the Orrery tears up: how many have come, and which have not)
						String missing = ctx.computeOnClient(mc -> {
							StringBuilder m = new StringBuilder();
							int have = 0, all = 0;
							for (int cz = -7; cz <= 6; cz++) {
								for (int cx = -7; cx <= 6; cx++) {
									all++;
									if (mc.level.getChunkSource().hasChunk(cx, cz)) {
										have++;
									} else {
										m.append(cx).append(',').append(cz).append(' ');
									}
								}
							}
							return have + " of " + all + " chunk columns of the disc are on the client; missing: " + m;
						});
						notes.add(missing);
						System.out.println("[orbital-ctest] " + missing);
						int measure = Integer.parseInt(p("timing", "0"));
						// (off2: the zone off again, to tell what differs by itself between two pictures of one frozen moment: the game's animated lava,
						// fire and water, its particles and clouds, from what the culling changes. naive: a control, the zone with nothing in it: the land
						// culled by where it lies, which is what the zone is for. The timing mode list is off, disc, posed.)
						String[] modeName = {"off", "disc", "posed", "off2", "naive"};
						int[] modeId = {0, 1, 2, 0, 3};
						if (!p("shots", "1").equals("0")) {
							int[] picModes = {0, 2, 3, 4};
							for (int k = 0; k < cams.size(); k++) {
								eye(ctx, server, gy, cams.get(k));
								ctx.waitTicks(6);
								Path[] shots = new Path[5];
								for (int m : picModes) {
									int mm = modeId[m];
									ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(mm));
									ctx.waitTicks(5);
									String name = String.format(Locale.ROOT, "%s-%05.2fs-cam%d-%s", key, t0, k, modeName[m]);
									freezeShots(ctx, out, name);
									shots[m] = out.resolve(name + ".png");
								}
								for (int m : picModes) {
									if (m != 0) {
										notes.add("cam " + k + ": culling " + modeName[m] + " against off, " + diff(shots[0], shots[m]));
									}
								}
							}
						}
						if (measure > 0) {
							// (frames timed in each mode, two rounds in opposite orders, so the card's clocks and the warm-up favour none)
							int tc = Math.min(cams.size(), Integer.parseInt(p("timingcams", "2")));
							for (int k = 0; k < tc; k++) {
								eye(ctx, server, gy, cams.get(k));
								ctx.waitTicks(6);
								List<List<FrameClock.Frame>> got = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
								for (int round = 0; round < 2; round++) {
									for (int q = 0; q < 3; q++) {
										int m = round == 0 ? q : 2 - q;
										ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(m));
										ctx.waitTicks(8);
										int n0 = FrameClock.snapshot().size();
										ctx.waitTicks(measure);
										List<FrameClock.Frame> fr = FrameClock.snapshot();
										got.get(m).addAll(fr.subList(Math.min(n0, fr.size()), fr.size()));
									}
								}
								for (int m = 0; m < 3; m++) {
									List<FrameClock.Frame> fr = got.get(m);
									double[] cpu = fr.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray();
									double[] gpu = fr.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray();
									notes.add(String.format(Locale.ROOT, "cam %d culling %s: %d frames; CPU p50 %.2f p95 %.2f ms; GPU p50 %.2f p95 %.2f ms", k, modeName[m], fr.size(),
											pct(cpu, 0.5), pct(cpu, 0.95), pct(gpu, 0.5), pct(gpu, 0.95)));
								}
							}
						}
						if (p("sweep", "0").equals("1")) {
							// (sweep: the eye still and the clock stepped on, the islands flying in and out of its view while the game's and Sodium's culling are
							// not asked again but by the Orrery's own steps (OrCull.frame): each step's picture with the posed rule, then with the culling off)
							for (int k = Integer.parseInt(p("sweepfrom", "5")); k < cams.size(); k++) {
								ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(2));
								eye(ctx, server, gy, cams.get(k));
								ctx.waitTicks(8);
								int asks0 = ctx.computeOnClient(mc -> dev.orbital.client.warp.OrCull.asks());
								for (int sw = 0; sw < Integer.parseInt(p("sweepsteps", "5")); sw++) {
									float ts = t0 + Float.parseFloat(p("sweepstep", "2")) * sw;
									ctx.runOnClient(mc -> dev.orbital.client.StrikeShader.heldClock = ts);
									ctx.waitTicks(6);
									String pa = String.format(Locale.ROOT, "%s-cam%d-sweep%d-posed", key, k, sw), pb = String.format(Locale.ROOT, "%s-cam%d-sweep%d-off", key, k, sw);
									freezeShots(ctx, out, pa);
									ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(0));
									ctx.waitTicks(6);
									freezeShots(ctx, out, pb);
									notes.add(String.format(Locale.ROOT, "cam %d at %.1f s, the eye still: posed against off, %s", k, ts, diff(out.resolve(pa + ".png"), out.resolve(pb + ".png"))));
									ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(2));
									ctx.waitTicks(6);
								}
								notes.add("cam " + k + ": the islands' steps asked the culling to run again " + (ctx.computeOnClient(mc -> dev.orbital.client.warp.OrCull.asks()) - asks0) + " times in the sweep");
							}
						}
						ctx.runOnClient(mc -> dev.orbital.client.warp.OrCull.setMode(2));
						ctx.runOnClient(mc -> dev.orbital.client.StrikeShader.heldClock = Float.NaN);
						ti = times.length;
						tick = Math.round(last * 20f);
						break;
					}
					int asked = tick;
					// (where the eye is, to render the Rust preview from the same place: tools/preview.py's cx cy cz yaw pitch, its yaw 0
					// along +x where the game's is along +z; and the strike's clock as the picture is asked for, the Fold's its own)
					if (!cams.isEmpty() && camLead <= 0f) {
						// (cams: the eye moved to this moment's place, flying there; the chunks are loaded already)
						eye(ctx, server, gy, cams.get(Math.min(ti, cams.size() - 1)));
						ctx.waitTicks(6);
					}
					if (!p("pbdump", "").isEmpty()) {
						// (pbdump=DIR: the pass's inputs of this moment written there for tools/passbench, DIR/NN.*: PassDump)
						int nn = ti;
						ctx.runOnClient(mc -> dev.orbital.client.PassDump.request(p("pbdump", "") + " " + String.format(Locale.ROOT, "%02d", nn)));
						ctx.waitTicks(3);
					}
					float at = times[ti];
					notes.add(ctx.computeOnClient(mc -> {
						var c = mc.gameRenderer.mainCamera().position();
						String clock = lead != 0 ? String.format(Locale.ROOT, ", the Fold's own clock %.2f s (it starts %.0f s under 0)", (asked - lead) / 20f, lead / 20f) : "";
						return String.format(Locale.ROOT, "eye at %.2f s: cx=%.2f cy=%.2f cz=%.2f yaw=%.1f pitch=%.1f (asked for at %.2f s%s)", at, c.x, c.y, c.z,
								mc.player.getYRot() + 90.0f, -mc.player.getXRot(), asked / 20f, clock);
					}));
					shot(ctx, out, String.format(Locale.ROOT, "%s-%05.2fs", key, times[ti]));
					int in = ctx.computeOnClient(mc -> dev.orbital.client.StrikeShader.lastTick());
					if (in != Integer.MIN_VALUE) {
						notes.set(notes.size() - 1, notes.get(notes.size() - 1) + String.format(Locale.ROOT, "; the picture in by %.2f s", (in + lead) / 20f));
					}
					if (p("farground", "").equals("ab")) {
						// (and the same moment without the ground past the render distance: StrikeDepth.mergeGround)
						ctx.runOnClient(mc -> dev.orbital.client.StrikeShader.farGround = false);
						shot(ctx, out, String.format(Locale.ROOT, "%s-%05.2fs-noground", key, times[ti]));
						ctx.runOnClient(mc -> dev.orbital.client.StrikeShader.farGround = true);
					}
					// (the depth picture: by default at the last moment only. On OpenGL reading the game's depth texture back leaves the
					// read state broken, and the next screenshot's copy then fails ("no color buffer"); with Distant Horizons merged the
					// passes read a colour texture and `depth=all` takes one at every moment.)
					String dw = p("depth", "1");
					if (dw.equals("all") || (dw.equals("1") && ti == times.length - 1)) {
						// (and the depth the passes read then, as a picture: test/client/DepthShot)
						var f = dev.orbital.test.client.DepthShot.request(out.resolve(String.format(Locale.ROOT, "%s-%05.2fs-depth.png", key, times[ti])));
						for (int k = 0; k < 10 && !f.isDone(); k++) {
							ctx.waitTick();
							tick++; // (the strike goes on meanwhile)
						}
						notes.add("depth at " + times[ti] + " s: " + (f.isDone() ? f.join() : "not captured"));
					}
					ti++;
				}
			}
			List<FrameClock.Frame> frames = FrameClock.stop();
			dev.orbital.test.client.FrameShots.disarm();
			FrameClock.probe = null;
			TickTimer.sink = null;
			fallOn[0] = false;
			step("stopping the strike");
			if (!midLeave) {
				server.runOnServer(Strike::stopAll);
				ctx.waitTicks(40);
			}
			if (p("reload", "0").equals("1") && !midLeave) {
				reloadCheck(ctx, out, notes);
			}

			// the numbers
			write(out.resolve("frames.csv"), framesCsv(frames));
			write(out.resolve("ticks.csv"), ticksCsv(tickMs));
			StringBuilder fc = new StringBuilder("second,falling_blocks\n");
			for (int i = 0; i < falling.size(); i++) {
				fc.append(i).append(',').append(falling.get(i)).append('\n');
			}
			write(out.resolve("falling.csv"), fc.toString());
			rep.append("# Client strike test: ").append(key).append("\n\n");
			rep.append("- settings: ").append(String.join(" ", props())).append('\n');
			rep.append("- device: ").append(info).append('\n');
			rep.append("- mods: ").append(mods()).append('\n');
			for (String n : notes) {
				rep.append("- ").append(n).append('\n');
			}
			rep.append("- target (0, ").append(gy).append(", 0), player (").append(px).append(", ").append(py).append(", ").append(pz)
					.append("), shader seed ").append((Math.abs((long) (gy - 1)) % 1000)).append("\n\n");
			rep.append("| | n | p50 | p95 | p99 | max |\n|---|---|---|---|---|---|\n");
			rep.append(row("frame CPU ms", frames.stream().mapToDouble(FrameClock.Frame::cpuMs).toArray()));
			rep.append(row("frame GPU ms", frames.stream().mapToDouble(FrameClock.Frame::gpuMs).filter(v -> !Double.isNaN(v)).toArray()));
			rep.append(row("strike passes GPU ms", frames.stream().mapToDouble(FrameClock.Frame::passGpuMs).filter(v -> !Double.isNaN(v)).toArray()));
			rep.append(row("server tick ms", tickMs.stream().mapToDouble(Double::doubleValue).toArray()));
			rep.append(row("falling blocks alive (each second)", falling.stream().mapToDouble(Integer::doubleValue).toArray()));
			rep.append("\nScreenshots: `").append(key).append("-before.png` and one a moment (").append(p("times", "4,10,18")).append(" s).\n");
			}
		} catch (Throwable t) {
			fails.add("the test threw: " + t);
			t.printStackTrace();
		} finally {
			TestLand.REGIONS.remove(region);
		}
		if (midLeave && midDone) {
			rep.append("- after the world was left with the strike on: ").append(holdState(ctx)).append('\n');
		}

		// the log: any ERROR fails; a WARN fails when it is the mod's (its logger, or its name in the line: the game's own warnings,
		// such as its end_of_frame post effect asked for every frame and missing in a dev run, are listed but don't fail)
		List<LogCapture.Line> lines = logs.end();
		StringBuilder logRep = new StringBuilder();
		for (LogCapture.Line l : lines) {
			String all = (l.logger() + " " + l.message() + " " + l.thrown()).toLowerCase(Locale.ROOT);
			// (the mod's loggers, or its name in a line: but not a line naming this test, such as Distant Horizons saying which
			// mod set its range)
			boolean ours = l.logger().toLowerCase(Locale.ROOT).contains("orbital") || l.logger().equals("BlockEdits")
					|| (all.contains("orbital") && !all.contains("dev.orbital.test"));
			// (Distant Horizons' own database error as the test leaves the world: its regen thread queues a job on its database as it
			// closes. Listed, not failing: only that line, only from Distant Horizons)
			boolean dhClosing = l.logger().startsWith("DistantHorizons") && (l.message() + " " + l.thrown()).contains("stmt pointer is closed");
			// (and the game's Realms check, which always fails in a dev client with no account, when it lands after the capture began)
			boolean realms = l.logger().startsWith("com.mojang.realmsclient");
			boolean bad = (l.level().equals("ERROR") || l.level().equals("FATAL") || ours) && !dhClosing && !realms;
			logRep.append("- ").append(bad ? "**FAIL** " : dhClosing ? "(ignored: Distant Horizons closing) " : realms ? "(ignored: Realms, no account) " : "").append(l.level()).append(' ').append(l.logger()).append(": ")
					.append(l.message().replace('\n', ' ')).append(l.thrown().isEmpty() ? "" : " (" + l.thrown() + ")").append('\n');
			if (bad) {
				fails.add(l.level() + " " + l.logger() + ": " + l.message());
			}
		}
		rep.append("\n## Log (WARN and worse)\n\n").append(logRep.isEmpty() ? "none\n" : logRep);
		rep.append("\n## Result\n\n").append(fails.isEmpty() ? "PASS\n" : "FAIL\n\n- " + String.join("\n- ", fails.subList(0, Math.min(20, fails.size()))) + "\n");
		write(out.resolve("report.md"), rep.toString());
		System.out.println("[orbital-ctest] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("client strike test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	/**
	 * Fabric's "every chunk in view downloaded", best effort: 60 s, then on with a note. At render distances of 8 and more it never
	 * came true here (the test sat out its 5 minutes), at 4 and 6 within seconds.
	 */
	private static void chunksDownloaded(TestSingleplayerContext sp, List<String> notes) {
		try {
			sp.getConnection().waitForChunksDownload(1200);
		} catch (AssertionError e) {
			notes.add("not every chunk in view had arrived after 60 s; went on without them");
		}
	}

	/** cams: the player flying at the eye c (ex, ey, ez, ax, ay, az from the target's column; ground `gy`), turned to the aim. */
	private static void eye(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, int gy, double[] c) {
		double cdx = c[3] - c[0], cdy = c[4] - c[1], cdz = c[5] - c[2];
		float cyaw = (float) Math.toDegrees(Math.atan2(-cdx, cdz));
		float cpitch = (float) -Math.toDegrees(Math.atan2(cdy, Math.hypot(cdx, cdz)));
		server.runOnServer(s2 -> {
			ServerPlayer pl = s2.getPlayerList().getPlayers().get(0);
			pl.getAbilities().flying = true;
			pl.onUpdateAbilities();
		});
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", c[0], gy + c[1] - 1.62, c[2], cyaw, cpitch));
	}

	/** The Orrery client's hold as the notes say it (the mid-strike scenarios). */
	private static String holdState(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> dev.orbital.client.OrClient.describe() + "; terrain hold " + (dev.orbital.client.warp.WorldWarp.holding() ? "on" : "off")
				+ ", " + dev.orbital.client.warp.WorldWarp.holdProbe()[3] + " sections' meshes waiting, wide hidden budget " + dev.orbital.world.BlockEdits.hiddenWide());
	}

	/** What a scenario does to the world with the Orrery's hold on (mid=ACTION@T), and what the client says before and after. */
	private static void midScenario(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, String act,
			List<String> notes, int gy, boolean terrain) {
		notes.add("mid " + act + ", before: " + holdState(ctx));
		switch (act) {
			case "stop" -> server.runOnServer(Strike::stopAll);
			case "second" -> server.runOnServer(s2 -> Strike.start(s2.getPlayerList().getPlayers().get(0), new Vec3(0.5, gy, 0.5), 0, gy - 1, 0, terrain));
			case "dim" -> server.runCommand("execute in minecraft:the_nether run tp @a 0 120 0");
			default -> { }
		}
		if (act.equals("leave")) {
			return; // (the world is left at once, with the hold on: the caller closes it)
		}
		ctx.waitTicks(30);
		notes.add("mid " + act + ", 1.5 s after: " + holdState(ctx));
		ctx.waitTicks(100);
		notes.add("mid " + act + ", 6.5 s after: " + holdState(ctx));
		System.out.println("[orbital-ctest] " + notes.get(notes.size() - 3) + " / " + notes.get(notes.size() - 2) + " / " + notes.get(notes.size() - 1));
	}

	/**
	 * The land the client shows against the land built again from the world: a picture, every section built again (levelRenderer.invalidateCompiledGeometry: the game's own F3+A), a
	 * picture of the same place, and how many pixels differ. After a hold that let go, none should (a few: the game's animated water and lava).
	 */
	private static void reloadCheck(ClientGameTestContext ctx, Path out, List<String> notes) {
		step("the reload check");
		shot(ctx, out, "reload-held");
		ctx.runOnClient(mc -> mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors()));
		// (until the game says every section in view is built again, 60 s at the most: a picture before then is of land not drawn yet)
		ctx.waitTicks(20);
		int waited = 20;
		while (waited < 1200 && !ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) {
			ctx.waitTicks(20);
			waited += 20;
		}
		ctx.waitTicks(40);
		notes.add("every section built again after " + waited / 20.0 + " s");
		shot(ctx, out, "reload-built");
		notes.add("the picture the client held against every section built again from the world: " + diff(out.resolve("reload-held.png"), out.resolve("reload-built.png")));
	}

	/** One picture of a freeze (a hook for the Orrery's culling comparison: the same eye, the zone on and then off). */
	static void freezeShots(ClientGameTestContext ctx, Path out, String name) {
		shot(ctx, out, name);
	}

	/** The p-th percentile of v (0 when empty). */
	private static double pct(double[] v, double p) {
		if (v.length == 0) {
			return 0.0;
		}
		double[] c = v.clone();
		Arrays.sort(c);
		return c[(int) Math.min(c.length - 1, Math.floor(p * c.length))];
	}

	/** How many pixels two pictures differ in (a channel by more than 24 of 255: the game's own clouds and particles move on), and where most. */
	private static String diff(Path a, Path b) {
		try {
			java.awt.image.BufferedImage x = javax.imageio.ImageIO.read(a.toFile()), y = javax.imageio.ImageIO.read(b.toFile());
			int n = 0, w = Math.min(x.getWidth(), y.getWidth()), h = Math.min(x.getHeight(), y.getHeight());
			long sx = 0, sy = 0;
			for (int j = 0; j < h; j++) {
				for (int i = 0; i < w; i++) {
					int p = x.getRGB(i, j), q = y.getRGB(i, j);
					if (Math.abs((p >> 16 & 255) - (q >> 16 & 255)) > 24 || Math.abs((p >> 8 & 255) - (q >> 8 & 255)) > 24 || Math.abs((p & 255) - (q & 255)) > 24) {
						n++;
						sx += i;
						sy += j;
					}
				}
			}
			return String.format(Locale.ROOT, "%d of %d pixels differ%s", n, w * h, n > 0 ? String.format(Locale.ROOT, " (their middle at %d, %d)", sx / n, sy / n) : "");
		} catch (IOException e) {
			return "not compared: " + e;
		}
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
			if (k.startsWith("orbital.ctest.")) {
				l.add(k.substring("orbital.ctest.".length()) + "=" + System.getProperty(k));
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
		StringBuilder b = new StringBuilder("strike_s,cpu_ms,gpu_ms,pass_gpu_ms,wall_ms,clock,hold,warp,meshes,jobs,busy,waiting_sections,waiting_kib\n");
		for (FrameClock.Frame f : fr) {
			b.append(String.format(Locale.ROOT, "%.2f,%.3f,%.3f,%.3f,%.3f,%s\n", f.strikeSeconds(), f.cpuMs(), f.gpuMs(), f.passGpuMs(), f.wallMs(),
					f.probe() == null ? ",,,,,,," : f.probe()));
		}
		return b.toString();
	}

	private static String ticksCsv(List<Double> t) {
		StringBuilder b = new StringBuilder("tick,ms\n");
		for (int i = 0; i < t.size(); i++) {
			b.append(i).append(',').append(String.format(Locale.ROOT, "%.3f", t.get(i))).append('\n');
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
