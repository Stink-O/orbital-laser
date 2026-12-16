package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.client.ClientState;
import dev.orbital.client.OrClient;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.orrery.OrGeo;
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
 * TEST ONLY. The rider's view and the ending's gears in the real client (job B3b): a player stands on land that becomes an island, the
 * Orrery is fired with the terrain on, and the strike is played in real time to its end. Run it with
 * {@code tools/ctest.sh orride [mods=DIR] [stop=SECONDS] orbital.orrery.ridelog=FILE ...} (key {@code laser=orride}; {@code ClientStrikeTest}
 * stands aside).
 *
 * <p>Keys ({@code -Pctest.x}): {@code times} (4,8,14,22,30,36,37.7,38,40,50: screenshots from the rider's eye, by the strike's own
 * clock), {@code dist} (the player's distance from the target; the test looks for the nearest spot at or past it that is on an island: the
 * rider scenario of the parity runs puts the player 60 off), {@code stop} (0: the strike plays out; else {@code /orbital stop} at that
 * strike second, mid ride), {@code wreck} (1: after the strike the run goes on, to its end or {@code wreckmax} (170) seconds, to see the
 * gears' boxes shown, moved and put away), {@code mode} (survival), {@code rd}, {@code w}, {@code h}, {@code out}; and, for a rider who does
 * not stand still: {@code walk} (FROM,TO: the strike seconds between which the forward key is held, and then the back key for as long again, as a player
 * walking about on their island), {@code center} (1: the spot of the island furthest from its edge, so that they stay on it), {@code leave} (SECONDS: at that strike second the player is taken 60 blocks further out from the target, off every island: an onlooker), {@code look} (1: before each picture
 * from 12 s to 30 s the player turns to face where the island they stood on is then (it goes round the machine): for the pictures of one who is no longer riding it),
 * {@code fly} (SECONDS: after that many seconds of the strike creative flight is switched on and the jump key held for two seconds, as a
 * player who flew up off the island; the mode is then creative).
 *
 * <p>What it writes: {@code player.csv} (every tick: the strike's tick, the player's feet, motion, whether they stand on the ground or are
 * in a wall, the camera's offset, the warp, the gears and boxes), {@code ride.csv} is the game's own (the log property: every frame the
 * view is moved: {@code tools/sweep/orrery-ride-log.py}), the screenshots, and {@code report.md}. What it says: the player's end state,
 * whether anything is left held after the wreck, the log's errors. The look is for eyes.
 */
public class OrRideClientTest implements FabricClientGameTest {
	private static String p(String k, String d) {
		return System.getProperty("orbital.ctest." + k, d);
	}

	private static void step(String s) {
		System.out.println("[orbital-orride] step: " + s);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (!p("laser", "").equals("orride")) {
			return;
		}
		Laser laser = Laser.byKey("orrery");
		float[] times = parseTimes(p("times", "4,8,14,22,30,36,37.7,38,40,50"));
		int dist = Integer.parseInt(p("dist", "60"));
		float stopAt = Float.parseFloat(p("stop", "0"));
		boolean wreck = p("wreck", "1").equals("1");
		int wreckMax = Integer.parseInt(p("wreckmax", "170"));
		String mode = p("fly", "").isEmpty() ? p("mode", "survival") : "creative";
		float[] walk = p("walk", "").isEmpty() ? null : parseTimes(p("walk", ""));
		float flyAt = p("fly", "").isEmpty() ? -1f : Float.parseFloat(p("fly", ""));
		boolean tookOut = false, walking = false, walkingBack = false, flew = false, flyHeld = false;
		Path out = Path.of(p("out", "build/ctest")).toAbsolutePath();
		int w = Integer.parseInt(p("w", "1280")), h = Integer.parseInt(p("h", "720"));
		LogCapture logs = LogCapture.install();
		logs.begin();
		List<String> fails = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		StringBuilder rep = new StringBuilder("# The rider's view and the gears in a real client (OrRideClientTest, job B3b)\n\n");
		try {
			Files.createDirectories(out);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		int reach = Integer.parseInt(p("land", "320"));
		TestLand.Region region = new TestLand.Region(0, 0, -reach - 60, -reach - 60, reach + 60, reach + 60, 7);
		TestLand.REGIONS.add(region);
		int gy = TestLand.groundTop(region, 0, 0);
		// (the player's spot: the strike's islands are worked out from the target block and where they stand, as the server does, so the
		// test asks the same: the first spot from `dist` on, round the target, that is on an island)
		int by = gy - 1;
		float seed = Math.abs(0 * 31L + by + 0 * 17L) % (Settings.SEED_MAX + 1);
		int px = 0, pz = 0, island = -1;
		search:
		for (int r = dist; r < 80; r += 2) {
			for (int a = 0; a < 360; a += 15) {
				int x = (int) Math.round(-r * Math.cos(Math.toRadians(a))), z = (int) Math.round(r * Math.sin(Math.toRadians(a)));
				int y = TestLand.groundTop(region, x, z);
				OrGeo g = OrGeo.of(new int[] {0, by, 0}, new double[] {x + 0.5, y, z + 0.5}, seed, true);
				if (g.rider >= 0) {
					px = x;
					pz = z;
					island = g.rider;
					break search;
				}
			}
		}
		if (island < 0) {
			throw new AssertionError("no spot on an island from " + dist + " blocks out");
		}
		if (p("center", "0").equals("1")) {
			// (the spot of that island furthest from its edge: a rider who walks about stays on it for a while)
			int by0 = by;
			double bestEdge = -1.0;
			for (int r = 0; r <= 90; r += 2) {
				for (int a = 0; a < 360; a += 6) {
					int x = (int) Math.round(-r * Math.cos(Math.toRadians(a))), z = (int) Math.round(r * Math.sin(Math.toRadians(a)));
					int y = TestLand.groundTop(region, x, z);
					OrGeo g = OrGeo.of(new int[] {0, by0, 0}, new double[] {x + 0.5, y, z + 0.5}, seed, true);
					if (g.rider == island) {
						var c = g.cell((float) (x + 0.5 - 0.5), (float) (z + 0.5 - 0.5));
						if (c != null && c.edge() > bestEdge) {
							bestEdge = c.edge();
							px = x;
							pz = z;
						}
					}
				}
			}
			notes.add(String.format(Locale.ROOT, "the spot furthest from the edge of island %d: %.1f blocks from it", island, bestEdge));
		}
		int py = TestLand.groundTop(region, px, pz);
		final int fpx = px, fpz = pz, fisland = island;
		final OrGeo hang = OrGeo.of(new int[] {0, by, 0}, new double[] {px + 0.5, py, pz + 0.5}, seed, true);
		notes.add(String.format(Locale.ROOT, "the player stands at (%d, %d, %d), %.1f from the target, on island %d (seed %.0f)", px, py, pz, Math.hypot(px, pz), island, seed));

		ctx.getInput().resizeWindow(w, h);
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(Integer.parseInt(p("rd", "12")));
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.enableVsync().set(false);
			mc.options.framerateLimit().set(Integer.parseInt(p("fps", "60")));
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
		});
		step("creating the world");
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set 6000");
			server.runCommand("gamemode " + mode + " @a");
			server.runCommand("weather clear");
			// (looking across the target, a little up: the island's land and the sky)
			double ex = px + 0.5, ey = py + 1.62, ez = pz + 0.5;
			double dx = 0.5 - ex, dy = gy + 30 - ey, dz = 0.5 - ez;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			server.runOnServer(s2 -> {
				for (int cx = (fpx - 4) >> 4; cx <= (fpx + 14) >> 4; cx++) {
					for (int cz = (fpz - 7) >> 4; cz <= (fpz + 7) >> 4; cz++) {
						s2.overworld().getChunk(cx, cz);
					}
				}
			});
			ctx.waitTicks(10);
			// (a stone floor under them and clear air over it, as the strike tests have it)
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", px - 4, py, pz - 7, px + 14, py + 24, pz + 7));
			server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", px - 4, py - 1, pz - 7, px + 14, py - 1, pz + 7));
			server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.2f %.2f", ex, py, ez, yaw, pitch));
			ctx.runOnClient(mc -> {
				ClientState.qualityFull = false;
				ClientState.qualityLite = false;
				ClientState.laser = "orrery";
				ClientState.dhDepth = true;
			});
			if (FabricLoader.getInstance().isModLoaded("distanthorizons")) {
				String dh = ctx.computeOnClient(mc -> dev.orbital.test.client.DhTest.limit(Integer.parseInt(p("dhchunks", "32")), Integer.parseInt(p("dhthreads", "2"))));
				notes.add(dh);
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
			int settle = Integer.parseInt(p("settle", "0"));
			for (long until = System.currentTimeMillis() + settle * 1000L; System.currentTimeMillis() < until;) {
				ctx.waitTicks(20);
			}
			ctx.waitTicks(20);
			String info = ctx.computeOnClient(mc -> String.valueOf(com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo()));
			shot(ctx, out, "ride-before");

			step("firing");
			double[] startPos = ctx.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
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
			StringBuilder pc = new StringBuilder("tick,strike_tick,x,y,z,mx,my,mz,onGround,inWall,flying,offx,offy,offz,warp,onCard,gearsOut,anyOn,effects,landTop,landSolid,gearsClock\n");
			float length = laser.length();
			int ti = 0, tick = 0, ticks = 0, firstStrikeTick = -1;
			boolean stopped = false, sawGears = false, gearsGone = false, runBegun = false;
			int gearsSince = 0;
			float[] gearShots = {2f, 7f, 13f};
			boolean[] gearShot = new boolean[gearShots.length];
			long startedAt = System.currentTimeMillis();
			int afterGears = 0;
			while (true) {
				ctx.waitTick();
				ticks++;
				String[] row = new String[1];
				double[] where = new double[3];
				float[] gclock = {Float.NaN};
				int[] st = new int[1];
				int[] state = new int[4]; // warp, onCard, gearsOut, anyOn
				ctx.runOnClient(mc -> {
					st[0] = StrikeShader.lastTick();
					var pl = mc.player;
					double[] o = OrClient.viewOffset();
					var m = pl.getDeltaMovement();
					where[0] = pl.getX() + (o == null ? 0.0 : o[0]);
					where[1] = pl.getY() + (o == null ? 0.0 : o[1]);
					where[2] = pl.getZ() + (o == null ? 0.0 : o[2]);
					state[0] = WorldWarp.active() ? 1 : 0;
					OrGpuRender g0 = OrGpuRender.renderers().isEmpty() ? null : OrGpuRender.renderers().get(0);
					state[1] = g0 == null ? 0 : g0.onCard()[0];
					state[2] = OrClient.gearsOut();
					state[3] = OrClient.running() ? 1 : 0;
					gclock[0] = OrClient.gearsClock();
					StringBuilder fx = new StringBuilder();
					for (var e : pl.getActiveEffects()) {
						fx.append(e.getEffect().getRegisteredName()).append(':').append(e.getDuration()).append(' ');
					}
					row[0] = String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%d,%d,%.4f,%.4f,%.4f,%d,%d,%d,%d,%s", pl.getX(), pl.getY(), pl.getZ(), m.x, m.y, m.z, pl.onGround() ? 1 : 0,
							pl.isInWall() ? 1 : 0, pl.getAbilities().flying ? 1 : 0, o == null ? 0.0 : o[0], o == null ? 0.0 : o[1], o == null ? 0.0 : o[2], state[0], state[1], state[2], state[3],
							fx.toString().trim().replace(' ', '|'));
				});
				if (st[0] != Integer.MIN_VALUE && firstStrikeTick < 0) {
					firstStrikeTick = ticks;
				}
				if (st[0] != Integer.MIN_VALUE) {
					tick = st[0];
				}
				// (a rider who does not stand still: forward held between the walk's two seconds; flight switched on and the jump key held)
				if (walk != null && st[0] != Integer.MIN_VALUE) {
					boolean want = st[0] >= Math.round(walk[0] * 20f) && st[0] < Math.round(walk[1] * 20f);
					// (forward from the first second to the second, then back the same time: a rider who walks about and stays on their island)
					float span = walk[1] - walk[0];
					boolean back = st[0] >= Math.round(walk[1] * 20f) && st[0] < Math.round((walk[1] + span) * 20f);
					if (want != walking) {
						walking = want;
						step((want ? "holding forward" : "forward let go") + " at " + st[0] / 20f + " s");
						if (want) {
							ctx.getInput().holdKey(o -> o.keyUp);
						} else {
							ctx.getInput().releaseKey(o -> o.keyUp);
						}
					}
					if (back != walkingBack) {
						walkingBack = back;
						step((back ? "holding back" : "back let go") + " at " + st[0] / 20f + " s");
						if (back) {
							ctx.getInput().holdKey(o -> o.keyDown);
						} else {
							ctx.getInput().releaseKey(o -> o.keyDown);
						}
					}
				}
				if (!p("leave", "").isEmpty() && st[0] != Integer.MIN_VALUE && !tookOut && st[0] >= Math.round(Float.parseFloat(p("leave", "")) * 20f)) {
					tookOut = true;
					int ox = fpx + (int) Math.signum(fpx) * 60, oz = fpz;
					int oy = TestLand.groundTop(region, ox, oz);
					step("the player taken out to " + ox + " " + oy + " " + oz + " at " + st[0] / 20f + " s");
					server.runCommand(String.format(Locale.ROOT, "tp @a %d.5 %d %d.5", ox, oy, oz));
				}
				if (flyAt >= 0f && st[0] != Integer.MIN_VALUE && !flew && st[0] >= Math.round(flyAt * 20f)) {
					flew = true;
					step("flying at " + st[0] / 20f + " s");
					server.runOnServer(s2 -> {
						ServerPlayer pl = s2.getPlayerList().getPlayers().get(0);
						pl.getAbilities().flying = true;
						pl.onUpdateAbilities();
					});
					ctx.runOnClient(mc -> mc.player.getAbilities().flying = true);
					ctx.getInput().holdKey(o -> o.keyJump);
					flyHeld = true;
				}
				if (flyHeld && st[0] >= Math.round((flyAt + 2f) * 20f)) {
					flyHeld = false;
					ctx.getInput().releaseKey(o -> o.keyJump);
				}
				// (the land in the world under where the picture has them, from 34 s to 47 s: is it laid when they are handed over?)
				String land = ",,";
				if (st[0] != Integer.MIN_VALUE && st[0] >= 34 * 20 && st[0] <= 47 * 20) {
					int lx = (int) Math.floor(where[0]), ly = (int) Math.floor(where[1] - 0.01), lz = (int) Math.floor(where[2]);
					int[] got = server.computeOnServer(s2 -> {
						var lv = s2.overworld();
						var bp = new net.minecraft.core.BlockPos(lx, ly - 1, lz);
						return new int[] {lv.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lx, lz),
								lv.getBlockState(bp).isSolidRender() ? 1 : 0};
					});
					land = "," + got[0] + "," + got[1];
				}
				pc.append(ticks).append(',').append(st[0] == Integer.MIN_VALUE ? -1 : st[0]).append(',').append(row[0]).append(land.equals(",,") ? ",," : land).append(',').append(String.format(Locale.ROOT, "%.3f", gclock[0])).append('\n');
				if (ticks % 20 == 0) {
					step("tick " + ticks + " (strike " + (st[0] == Integer.MIN_VALUE ? "off" : String.format(Locale.ROOT, "%.1f s", st[0] / 20f)) + "), gears out " + state[2] + ", boxes on the card " + state[1]);
					write(out.resolve("player.csv"), pc.toString());
				}
				if (st[0] != Integer.MIN_VALUE) {
					while (ti < times.length && st[0] >= Math.round(times[ti] * 20f) && (stopAt <= 0f || times[ti] < stopAt + 3f)) {
						float at = times[ti];
						int asked = st[0];
						if (p("look", "0").equals("1") && at >= 12f && at < 30f) {
							// (the island the firer stood on, where OrGeo says it is at that moment (it goes round): faced from where the player stands now)
							float[] c = hang.pose(fisland, at).c();
							server.runCommand(String.format(Locale.ROOT, "execute as @a at @s run tp @s ~ ~ ~ facing %.1f %.1f %.1f", c[0] + 0.5, hang.origin[1] + c[1], c[2] + 0.5));
							ctx.waitTicks(3);
						}
						notes.add(ctx.computeOnClient(mc -> {
							var c = mc.gameRenderer.mainCamera().position();
							var o = OrClient.viewOffset();
							return String.format(Locale.ROOT, "eye at %.2f s: camera (%.2f, %.2f, %.2f), player feet (%.2f, %.2f, %.2f), offset %s, the camera's turn %.1f degrees (heading %.1f, the player's %.1f) (asked for at %.2f s)", at, c.x, c.y, c.z, mc.player.getX(),
									mc.player.getY(), mc.player.getZ(), o == null ? "none" : String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", o[0], o[1], o[2]), OrClient.viewTurn(),
									mc.gameRenderer.mainCamera().yRot(), mc.player.getYRot(), asked / 20f);
						}));
						shot(ctx, out, String.format(Locale.ROOT, "ride-%05.2fs", times[ti]));
						ti++;
					}
				}
				if (stopAt > 0f && !stopped && st[0] != Integer.MIN_VALUE && st[0] >= Math.round(stopAt * 20f)) {
					stopped = true;
					step("/orbital stop at " + stopAt + " s");
					notes.add(ctx.computeOnClient(mc -> String.format(Locale.ROOT, "before the stop at %.1f s: %s, player (%.2f, %.2f, %.2f)", stopAt, OrClient.describe(), mc.player.getX(), mc.player.getY(),
							mc.player.getZ())));
					server.runCommand("orbital stop");
					ctx.waitTicks(10);
					shot(ctx, out, String.format(Locale.ROOT, "ride-after-stop-%05.2fs", stopAt));
					notes.add(ctx.computeOnClient(mc -> String.format(Locale.ROOT, "after the stop: %s, offset %s, warp %s, strike on %s, player (%.2f, %.2f, %.2f)", OrClient.describe(),
							OrClient.viewOffset() == null ? "none" : "SOME", WorldWarp.active(), OrClient.running(), mc.player.getX(), mc.player.getY(), mc.player.getZ())));
					ctx.waitTicks(100);
					break;
				}
				if (wreck && stopAt <= 0f && !runBegun && firstStrikeTick > 0 && st[0] == Integer.MIN_VALUE && ticks - firstStrikeTick >= Math.round((length + Float.parseFloat(p("begin", "8"))) * 20f)) {
					// (what a player does to begin the wreck's run: the wreck's marked block powered in the world, as the host reads it)
					runBegun = true;
					// (where the player stands now, the strike over: what they are left in; then they are taken to look at the gears)
					double overFor = (ticks - firstStrikeTick) / 20.0;
					notes.add(ctx.computeOnClient(mc -> {
						var pl = mc.player;
						return String.format(Locale.ROOT, "the strike over (%.0f s on) the player stands at (%.2f, %.2f, %.2f), %s, in a wall %s", overFor, pl.getX(), pl.getY(), pl.getZ(),
								pl.onGround() ? "on the ground" : "NOT on the ground", pl.isInWall());
					}));
					int[] at = server.computeOnServer(s2 -> {
						int[] m = dev.orbital.orrery.OrWrecks.SERVER.markOfFirst();
						if (m == null) {
							return null;
						}
						var bp = new net.minecraft.core.BlockPos(m[0], m[1], m[2]);
						var bs = s2.overworld().getBlockState(bp);
						if (bs.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)) {
							s2.overworld().setBlock(bp, bs.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, true), 3);
							return m;
						}
						return new int[] {m[0], m[1], m[2], -1};
					});
					notes.add(at == null ? "no wreck was kept: the run could not be begun" : at.length == 4 ? "the marked block was not in the world at " + Arrays.toString(at) : "the wreck's run begun at tick " + ticks + " (the marked block powered at " + Arrays.toString(at) + ")");
				}
				if (state[2] > 0) {
					if (!sawGears) {
						gearsSince = ticks;
						// (a spectator's eye, 22 blocks off the first gear's hub and 8 over it, looking at it)
						double[] f = ctx.computeOnClient(mc -> OrClient.gearsFocus());
						if (f != null) {
							float gpitch = (float) Math.toDegrees(Math.atan2(8.0, 22.0));
							server.runCommand("gamemode spectator @a");
							server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", f[0] - 22.0, f[1] + 8.0, f[2], -90.0f, gpitch));
							notes.add(String.format(Locale.ROOT, "the first gear's hub at (%.1f, %.1f, %.1f): the player taken to look at it", f[0], f[1], f[2]));
						}
					}
					sawGears = true;
					// (the gears turning, seen from where the player stands: 2, 7 and 13 s after they came out)
					for (int g = 0; g < gearShots.length; g++) {
						if (!gearShot[g] && ticks - gearsSince >= Math.round(gearShots[g] * 20f)) {
							gearShot[g] = true;
							shot(ctx, out, String.format(Locale.ROOT, "ride-gears-%02.0fs", gearShots[g]));
						}
					}
				}
				if (sawGears && state[2] == 0) {
					gearsGone = true;
					afterGears++;
				}
				boolean strikeOver = firstStrikeTick > 0 && st[0] == Integer.MIN_VALUE;
				if (strikeOver && (!wreck || gearsGone && afterGears > 60)) {
					break;
				}
				if (System.currentTimeMillis() - startedAt > (wreckMax + 120L) * 1000L || tick > (length + wreckMax) * 20f) {
					notes.add("the run was cut at " + wreckMax + " s of wreck");
					break;
				}
			}
			ctx.waitTicks(40);
			write(out.resolve("player.csv"), pc.toString());

			// where they stand at the end
			String end = ctx.computeOnClient(mc -> {
				var pl = mc.player;
				var m = pl.getDeltaMovement();
				StringBuilder fx = new StringBuilder();
				for (var e : pl.getActiveEffects()) {
					fx.append(e.getEffect().getRegisteredName()).append(" (").append(e.getDuration() / 20).append(" s left) ");
				}
				return String.format(Locale.ROOT, "at the end the player stands at (%.2f, %.2f, %.2f), %s, motion (%.3f, %.3f, %.3f), in a wall %s, flying %s, effects: %s; %s; camera offset %s, warp %s, a strike on %s, boxes on the card %d, gears out %d",
						pl.getX(), pl.getY(), pl.getZ(), pl.onGround() ? "on the ground" : "NOT on the ground", m.x, m.y, m.z, pl.isInWall(), pl.getAbilities().flying, fx.length() == 0 ? "none" : fx,
						OrClient.describe(), OrClient.viewOffset() == null ? "none" : "SOME", WorldWarp.active(), OrClient.running(),
						OrGpuRender.renderers().isEmpty() ? 0 : OrGpuRender.renderers().get(0).onCard()[0], OrClient.gearsOut());
			});
			notes.add(end);
			notes.add(String.format(Locale.ROOT, "the player began at (%.2f, %.2f, %.2f)", startPos[0], startPos[1], startPos[2]));
			notes.add("the wreck's gears " + (!sawGears ? "were never out" : gearsGone ? "were out and then put away" : "were out and were still out at the end"));
			if (stopAt <= 0f && !gearsGone && wreck && sawGears) {
				fails.add("the gears were still out at the end of the run");
			}
			if (stopAt <= 0f && wreck && !sawGears) {
				fails.add("the wreck's gears never came out, though its run was begun");
			}
			boolean left = ctx.computeOnClient(mc -> OrClient.viewOffset() != null || WorldWarp.active() || OrClient.running() || OrClient.gearsOut() > 0);
			if (left && (wreck || stopAt > 0f)) {
				fails.add("something of the strike was left held at the end: " + end);
			}
			server.runOnServer(Strike::stopAll);
			ctx.waitTicks(20);
			rep.append("- settings: ").append(String.join(" ", props())).append('\n');
			rep.append("- device: ").append(info).append('\n');
			rep.append("- mods: ").append(mods()).append('\n');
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
			boolean ours = l.logger().toLowerCase(Locale.ROOT).contains("orbital") || l.logger().equals("BlockEdits") || (all.contains("orbital") && !all.contains("dev.orbital.test"));
			boolean dhClosing = l.logger().startsWith("DistantHorizons") && (l.message() + " " + l.thrown()).contains("stmt pointer is closed");
			boolean realms = l.logger().startsWith("com.mojang.realmsclient");
			boolean bad = (l.level().equals("ERROR") || l.level().equals("FATAL") || ours) && !dhClosing && !realms;
			logRep.append("- ").append(bad ? "**FAIL** " : "").append(l.level()).append(' ').append(l.logger()).append(": ").append(l.message().replace('\n', ' '))
					.append(l.thrown().isEmpty() ? "" : " (" + l.thrown() + ")").append('\n');
			if (bad) {
				fails.add(l.level() + " " + l.logger() + ": " + l.message());
			}
		}
		rep.append("\n## Log (WARN and worse)\n\n").append(logRep.isEmpty() ? "none\n" : logRep);
		rep.append("\n## Result\n\n").append(fails.isEmpty() ? "PASS\n" : "FAIL\n\n- " + String.join("\n- ", fails.subList(0, Math.min(20, fails.size()))) + "\n");
		write(out.resolve("report.md"), rep.toString());
		System.out.println("[orbital-orride] " + (fails.isEmpty() ? "PASS" : "FAIL") + ": " + out.resolve("report.md"));
		if (!fails.isEmpty()) {
			throw new AssertionError("the ride test failed: " + fails.get(0) + " (see " + out.resolve("report.md") + ")");
		}
	}

	private static void shot(ClientGameTestContext ctx, Path out, String name) {
		ctx.runOnClient(mc -> dev.orbital.test.client.DepthShot.clearGlErrors());
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-orride] screenshot " + f);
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

	private static void write(Path f, String s) {
		try {
			Files.writeString(f, s);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
