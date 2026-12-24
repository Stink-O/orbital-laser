package dev.orbital.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.orbital.OrbitalMod;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * The running game, driven from a script (tools/mcctl.py), as the Rust mod's horizon-ctl drives Horizon. OFF unless the game is
 * started with `-Dorbital.ctl=PORT`; it then listens on 127.0.0.1 only (never another machine) and takes one line a request:
 * <pre>
 * state                      the player's place, view and dimension, the strikes on and their clocks, the frame rate
 * command TEXT               runs a command as the player (without the slash): "orbital nuke", "orbital skip 20", "time set 6000"
 * look YAW PITCH             turns the player's view
 * screenshot PATH            the finished picture (the strike's effects included, the hand and HUD as shown) as a PNG at PATH
 * hud on|off                 shows or hides the HUD (F1)
 * leave / join HOST:PORT     leaves the world (as the pause menu's Save and Quit or Disconnect) / joins a server by its address
 * wheel [REQUEST]            the laser wheel: `wheel` opens it, `wheel close` closes whatever screen is open, `wheel point LASER`
 *                            turns to the laser's class and points at its blade, `wheel click LASER` loads it, `wheel class NAME`,
 *                            `wheel settings` and `wheel back` (client/wheel/WheelCtl)
 * pc [test|score N|off]     this PC's test (client/PcCheck): where it stands, the card, its time a pixel, the score; `pc test` runs it,
 *                            `pc score N` takes the score as N (pictures of a weak PC; `pc score N guessed` as if guessed from
 *                            the card's name), `pc score off` the test's again
 * use on|off                 holds the use button down (the designator in hand: its countdown, then it fires), or lets go
 * mouse X Y                  moves the cursor to (X, Y) in GUI pixels, through the game's own mouse handler (as a real move)
 * press left|right           a mouse button pressed and let go where the cursor is (the game's own handler: a screen's
 *                            mouseClicked, or in the game the use and attack keys)
 * scroll DY                  the scroll wheel turned DY notches (the game's handler: a screen's mouseScrolled)
 * key NAME                   a key pressed and let go through the game's keyboard handler: escape, enter, left, right, up,
 *                            down, backspace, a letter a-z, or a number (the game's key value)
 * type TEXT                  TEXT typed, character by character (a screen's charTyped)
 * dhwarp on|off|all          Distant Horizons' far land under a world warp (client/warp/DhWarp), as `/orbital dhwarp`; for measuring
 *                            also `dhwarp reach BLOCKS` (the most of its land a warp is told of), `dhwarp cull on|off` (its own
 *                            frustum for the land a warp can't have moved) and `dhwarp plain V F` (1 leaves the warp's vertex
 *                            work, or its pixels', out). Answers what it is doing now
 * gpu on|off|N              for measuring: the card's time over each whole frame and its strike passes (GpuFrames); `gpu N`
 *                            gives the last N seconds' (count, mean, median, p95, longest)
 * chunks [R]                the chunks of the (2R+1) square round the player loaded on the server and the client, the strikes' land loading,
 *                            the game's worker pool (client/ChunkCount; R defaults to the render distance)
 * tune workers|playerwidth N   (measuring) the pool's cap in a strike's first seconds (0 never, -1 as the switches say) and how many of
 *                            the players' chunks the game loads through at once while a strike is on (4 is the game's own, 0 the switch's)
 * aim                        where `/orbital fire` would strike now, its horizontal distance and the eye's height over it
 * quit                       ends a held client test (tools/ctest.sh hold=1), which then closes the game; any other game is
 *                            closed as its own Quit Game does (the world saved)
 * </pre>
 * Each answer is one line, "ok ..." or "error ...". The work is done on the render thread; the answer waits for it (5 s at most).
 */
public final class OrbitalCtl {
	private OrbitalCtl() {}

	/** Asked to quit (the client test's hold mode watches it). */
	public static volatile boolean quit;

	public static void start() {
		Integer port = Integer.getInteger("orbital.ctl");
		if (port == null) {
			return;
		}
		Thread t = new Thread(() -> serve(port), "orbital-ctl");
		t.setDaemon(true);
		t.start();
	}

	private static void serve(int port) {
		// (127.0.0.1 itself, not the loopback address: NeoForge's launcher prefers IPv6, and that is ::1, which tools/mcctl.py does not try)
		try (ServerSocket ss = new ServerSocket(port, 4, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}))) {
			OrbitalMod.LOGGER.info("orbital: control channel on 127.0.0.1:{} (tools/mcctl.py)", port);
			while (true) {
				try (Socket s = ss.accept();
						BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
						PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
					String line;
					while ((line = in.readLine()) != null) {
						out.println(answer(line.trim()));
					}
				} catch (Exception e) {
					OrbitalMod.LOGGER.warn("orbital: control channel: {}", e.toString());
				}
			}
		} catch (Exception e) {
			OrbitalMod.LOGGER.warn("orbital: control channel could not listen on {}: {}", port, e.toString());
		}
	}

	private static String answer(String line) {
		String[] w = line.split(" ", 2);
		String arg = w.length > 1 ? w[1] : "";
		Minecraft mc = Minecraft.getInstance();
		try {
			return switch (w[0]) {
				case "state" -> onRender(() -> {
					if (mc.player == null) {
						return "ok no world";
					}
					return String.format(Locale.ROOT, "ok pos %.2f %.2f %.2f look %.1f %.1f dim %s fps %d strikes %s built %s", mc.player.getX(), mc.player.getY(),
							mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), mc.player.level().dimension().identifier(), mc.getFps(),
							StrikeShader.describe(), ShaderWarmup.builtNow() ? ClientState.laser : "no");
				});
				case "command" -> onRender(() -> {
					if (mc.player == null) {
						return "error no world";
					}
					String cmd = arg.startsWith("/") ? arg.substring(1) : arg;
					var server = mc.getSingleplayerServer();
					if (server == null) {
						mc.player.connection.sendCommand(cmd);
						return "ok";
					}
					// (in single player, run on the integrated server as the player with an owner's rights: a world without cheats,
					// as the client test's, would refuse the client's own command)
					java.util.UUID id = mc.player.getUUID();
					server.execute(() -> {
						var sp = server.getPlayerList().getPlayer(id);
						if (sp != null) {
							server.getCommands().performPrefixedCommand(sp.createCommandSourceStack()
									.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER), cmd);
						}
					});
					return "ok";
				});
				// (the card's time over the strike passes and Distant Horizons' drawing, for measuring: `spans on`, then `spans` for each one's mean since last asked)
				case "loadmark" -> LoadProbe.mark(arg);
				case "spans" -> onRender(() -> {
					if (arg.equals("on") || arg.equals("off")) {
						GpuSpans.on = arg.equals("on");
						return "ok";
					}
					return "ok spans " + GpuSpans.report();
				});
				// (the last N seconds' frames, their lengths: tools/mcctl.py frames 2)
				case "frames" -> "ok " + FramePace.stats(arg.isEmpty() ? 2.0 : Double.parseDouble(arg));
				// (the game's own sections' new meshes since last asked: the bare game's remeshing; 0 with Sodium, whose sections are its own)
				// (which lasers' effects are built now, LaserResidency)
				case "memory" -> onRender(() -> "ok " + LaserResidency.describe());
				case "meshes" -> "ok meshes " + dev.orbital.client.warp.WarpGame.meshesTaken();
				// (the game's section culling, for checking it after a strike: `graph` the sections drawn now and what the hold keeps back,
				// `graph full` the culling worked out again from scratch, `graph reload` every section built again, as F3+A)
				case "graph" -> onRender(() -> {
					if (mc.levelRenderer == null || mc.level == null) {
						return "error no world";
					}
					if (arg.equals("full")) {
						mc.levelRenderer.sectionOcclusionGraph().invalidate();
						return "ok";
					}
					if (arg.equals("reload")) {
						mc.levelExtractor.allChanged();
						return "ok";
					}
					int drawn = -1;
					try {
						java.lang.reflect.Field f = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("visibleSections");
						f.setAccessible(true);
						drawn = ((java.util.List<?>) f.get(mc.levelRenderer)).size();
					} catch (Throwable t) {
						// (the field's name differs: drawn stays -1)
					}
					return "ok graph drawn " + drawn + " " + dev.orbital.client.warp.WarpGame.describeHold() + " catchup " + dev.orbital.client.warp.SectionCatchUp.built();
				});
				// (for measuring, fd2-carve: Distant Horizons' chunk update queues as its F3 lines say them, "none" without it)
				case "dhq" -> {
					String q;
					try {
						Class<?> api = Class.forName("com.seibel.distanthorizons.core.api.internal.SharedApi");
						Object lines = api.getMethod("getDebugMenuString").invoke(api.getField("INSTANCE").get(null));
						q = String.valueOf(lines).replaceAll("\u00a7.", "").replace('\n', ' ');
					} catch (Throwable t) {
						q = "none " + t.getClass().getSimpleName();
					}
					yield "ok dhq " + q;
				}
				// (for measuring: `gpu on|off`, then `gpu N` the card's time over the last N seconds' frames and their strike passes, GpuFrames)
				case "gpu" -> {
					if (arg.equals("on") || arg.equals("off")) {
						GpuFrames.on = arg.equals("on");
						yield "ok";
					}
					// (Fold round 2, `after`: every frame's card time, clock and spans to a file: `gpu trace FILE|off`)
					if (arg.startsWith("trace ")) {
						String f = arg.substring(6).trim();
						yield onRender(() -> GpuFrames.trace(f));
					}
					yield "ok " + GpuFrames.stats(arg.isEmpty() ? 2.0 : Double.parseDouble(arg));
				}
				// (for measuring: where `/orbital fire` would strike now (FarTarget, as the designator), and how far off: horizontal
				// distance and the eye's height over it)
				case "aim" -> {
					var server = mc.getSingleplayerServer();
					if (server == null || mc.player == null) {
						yield "error no integrated server";
					}
					java.util.UUID id = mc.player.getUUID();
					yield server.submit(() -> {
						var sp = server.getPlayerList().getPlayer(id);
						if (sp == null) {
							return "error no player";
						}
						dev.orbital.FarTarget.Hit hit = dev.orbital.FarTarget.pick(sp, 1000.0);
						if (hit == null) {
							return "error no target in range";
						}
						var e = sp.getEyePosition();
						var q = hit.point();
						return String.format(Locale.ROOT, "ok aim %.1f %.1f %.1f dist %.1f above %.1f", q.x, q.y, q.z,
								Math.hypot(q.x - e.x, q.z - e.z), e.y - q.y);
					}).get(10, TimeUnit.SECONDS);
				}
				// (the integrated server's last 100 ticks, 5 s of them: their lengths' median, 99th percentile and longest, ms)
				case "ticks" -> {
					var server = mc.getSingleplayerServer();
					if (server == null) {
						yield "error no integrated server";
					}
					long[] t = server.getTickTimesNanos().clone();
					java.util.Arrays.sort(t);
					// (and the whole tick, the strikes' own END_SERVER_TICK work included, which the server's own times leave out:
					// world/TickClock)
					yield String.format(Locale.ROOT, "ok ticks p50 %.1f p99 %.1f max %.1f %s", t[t.length / 2] / 1e6, t[t.length - 2] / 1e6,
							t[t.length - 1] / 1e6, dev.orbital.world.TickClock.ticks());
				}
				// (the integrated server's entities, counted on its own thread: all, falling blocks, items, and the most in any one
				// 16-block section with the commonest types there)
				case "entities" -> {
					var server = mc.getSingleplayerServer();
					if (server == null) {
						yield "error no integrated server";
					}
					yield server.submit(() -> {
						int all = 0, falling = 0, items = 0;
						java.util.Map<Long, Integer> per = new java.util.HashMap<>();
						java.util.Map<Long, java.util.Map<String, Integer>> kinds = new java.util.HashMap<>();
						for (var level : server.getAllLevels()) {
							for (var en : level.getAllEntities()) {
								all++;
								falling += en instanceof net.minecraft.world.entity.item.FallingBlockEntity ? 1 : 0;
								items += en instanceof net.minecraft.world.entity.item.ItemEntity ? 1 : 0;
								long k = net.minecraft.core.SectionPos.asLong(en.blockPosition());
								per.merge(k, 1, Integer::sum);
								kinds.computeIfAbsent(k, x -> new java.util.HashMap<>()).merge(
										net.minecraft.world.entity.EntityType.getKey(en.getType()).getPath(), 1, Integer::sum);
							}
						}
						long best = 0;
						int most = 0;
						for (var en : per.entrySet()) {
							if (en.getValue() > most) {
								most = en.getValue();
								best = en.getKey();
							}
						}
						StringBuilder sb = new StringBuilder();
						if (most > 0) {
							kinds.get(best).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3)
									.forEach(e -> sb.append(' ').append(e.getKey()).append('=').append(e.getValue()));
						}
						return String.format(Locale.ROOT, "ok entities %d falling %d items %d sections %d most %d at %d %d %d%s", all, falling,
								items, per.size(), most, net.minecraft.core.SectionPos.x(best) * 16, net.minecraft.core.SectionPos.y(best) * 16,
								net.minecraft.core.SectionPos.z(best) * 16, sb);
					}).get(10, TimeUnit.SECONDS);
				}
				// (every tick since `tickstats reset`: world/TickClock.stats)
				// (how much of the land round the player is loaded, server and client, and the game's worker pool: ChunkCount)
				case "chunks" -> ChunkCount.answer(arg);
				// (measuring: `tune workers N` holds the game's worker pool to N threads in a strike's first seconds (0 never, -1 as the switches
				// say), `tune playerwidth N` lets N of the players' chunks load through at once while a strike is on (ChunkLoading); from now on)
				case "tune" -> {
					String[] a = arg.split(" ");
					if (a.length == 2 && a[0].equals("playerwidth")) {
						dev.orbital.world.ChunkLoading.tune(Integer.parseInt(a[1]));
						yield "ok playerwidth " + dev.orbital.world.ChunkLoading.widthNow();
					}
					if (a.length == 2 && a[0].equals("workers")) {
						dev.orbital.world.WorkerCap.tune(Integer.parseInt(a[1]));
						yield "ok workers " + dev.orbital.world.WorkerCap.capThreads();
					}
					yield "error tune workers N | tune playerwidth N";
				}
				case "tickstats" -> {
					if (arg.equals("reset")) {
						dev.orbital.world.TickClock.reset();
						yield "ok";
					}
					yield "ok tickstats " + dev.orbital.world.TickClock.stats();
				}
				case "look" -> onRender(() -> {
					String[] a = arg.split(" ");
					mc.player.setYRot(Float.parseFloat(a[0]));
					mc.player.setXRot(Float.parseFloat(a[1]));
					return "ok";
				});
				case "hud" -> onRender(() -> {
					if (mc.gui.hud.isHidden() != arg.equals("off")) {
						mc.gui.hud.toggle();
					}
					return "ok";
				});
				case "screenshot" -> {
					Path p = Path.of(arg).toAbsolutePath();
					CompletableFuture<String> done = new CompletableFuture<>();
					// (the PNG written off the render thread, as vanilla's own screenshots are: encoding 2560x1366 there held a frame 200-480 ms,
					// which the perf driver's tables counted as a strike's longest frames at each shot)
					mc.execute(() -> Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), (NativeImage img) -> CompletableFuture.runAsync(() -> {
						try (img) {
							img.writeToFile(p);
							done.complete("ok " + p);
						} catch (Exception e) {
							done.complete("error " + e);
						}
					})));
					yield done.get(10, TimeUnit.SECONDS);
				}
				case "wheel" -> onRender(() -> dev.orbital.client.wheel.WheelCtl.ctl(arg));
				case "pc" -> onRender(() -> {
					// [pc test] `pc` where this PC's test stands and what it found; `pc test` runs it again
					if (arg.equals("test")) {
						PcCheck.test();
					} else if (arg.startsWith("score ")) {
						// (`pc score N`: the score taken as N whatever the test said, as -Dorbital.bench.score; `pc score off` the test's again)
						// ([warn] `pc score N guessed`: as if the score were guessed from the card's name, for the card's GUESSED wording)
						String[] v = arg.substring(6).trim().split(" ");
						PcCheck.OVERRIDE = v[0].equals("off") ? Float.NaN : Float.parseFloat(v[0]);
						PcCheck.OVERRIDE_GUESSED = v.length > 1 && v[1].equals("guessed");
					}
					return PcCheck.describe();
				});
				case "use" -> onRender(() -> {
					mc.options.keyUse.setDown(arg.equals("on"));
					return "ok";
				});
				// (real input, through the game's own mouse and keyboard handlers, for testing a screen as a player uses it)
				case "mouse" -> onRender(() -> {
					String[] a = arg.split(" ");
					double s = mc.getWindow().getGuiScale();
					double x = Double.parseDouble(a[0]) * s, y = Double.parseDouble(a[1]) * s;
					// (a move to where it is first: the window system's cursor entering the window, as the warp below makes it, has the
					// game ignore the next move, and a drag would never see this one)
					mc.mouseHandler.onMove(mc.getWindow().handle(), mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), 0.0, 0.0);
					mc.mouseHandler.onMove(mc.getWindow().handle(), x, y, x - mc.mouseHandler.xpos(), y - mc.mouseHandler.ypos());
					// (and taken in at once, as the frame does: the screen's mouseMoved, and its mouseDragged while a button is held)
					mc.mouseHandler.handleAccumulatedMovement();
					// (then the window's own cursor put there too, after the move is counted (a drag sees it): else the next cursor event from the window system puts the game's back)
					com.mojang.blaze3d.platform.InputConstants.releaseMouse(mc.getWindow(), x, y);
					return String.format(Locale.ROOT, "ok at %.1f %.1f", mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow()));
				});
				case "press" -> onRender(() -> {
					// (`press left|right` a click; `press left down` holds the button, `press left up` lets it go: a drag is
					// `press left down`, `mouse X Y`..., `press left up`)
					String[] a = arg.trim().split(" ");
					int b = a[0].equals("right") ? com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT
							: com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
					var info = new net.minecraft.client.input.MouseButtonInfo(b, 0);
					boolean down = a.length < 2 || a[1].equals("down"), up = a.length < 2 || a[1].equals("up");
					if (down) {
						mc.mouseHandler.onButton(mc.getWindow().handle(), info, 1);
					}
					if (up) {
						mc.mouseHandler.onButton(mc.getWindow().handle(), info, 0);
					}
					// (where the game took it, in GUI pixels, and what can keep a press from the screen: an overlay)
					return "ok screen " + screenName(mc) + String.format(Locale.ROOT, " at %.1f %.1f", mc.mouseHandler.getScaledXPos(mc.getWindow()),
							mc.mouseHandler.getScaledYPos(mc.getWindow())) + " overlay " + (mc.gui.overlay() == null ? "none" : mc.gui.overlay().getClass().getSimpleName())
							+ " active " + mc.isWindowActive();
				});
				case "scroll" -> onRender(() -> {
					mc.mouseHandler.onScroll(mc.getWindow().handle(), 0.0, Double.parseDouble(arg));
					return "ok";
				});
				case "hold" -> onRender(() -> {
					// (`hold forward|back|left|right|jump|sneak|sprint on|off`: a movement key held down as a player holds it, for
					// walking (the view's bob) and the carry's sneak break-free in the drivers)
					String[] a = arg.trim().split(" ");
					var o = mc.options;
					net.minecraft.client.KeyMapping k = switch (a[0]) {
						case "forward" -> o.keyUp;
						case "back" -> o.keyDown;
						case "left" -> o.keyLeft;
						case "right" -> o.keyRight;
						case "jump" -> o.keyJump;
						case "sneak" -> o.keyShift;
						case "sprint" -> o.keySprint;
						default -> null;
					};
					if (k == null) return "error key";
					k.setDown(a.length > 1 && a[1].equals("on"));
					return "ok";
				});
				case "key" -> onRender(() -> {
					// (`key c down` and `key c up`: held between the two, as a zoom key is)
					String[] a = arg.trim().toLowerCase(Locale.ROOT).split(" ");
					int[] k = keyOf(a[0]);
					var ev = new net.minecraft.client.input.KeyEvent(k[0], k[1], 0);
					if (a.length < 2 || a[1].equals("down")) {
						mc.keyboardHandler.keyPress(mc.getWindow().handle(), 1, ev);
					}
					if (a.length < 2 || a[1].equals("up")) {
						mc.keyboardHandler.keyPress(mc.getWindow().handle(), 0, ev);
					}
					return "ok screen " + screenName(mc);
				});
				case "window" -> onRender(() -> {
					// (the game's window resized as a player's drag or maximise does: `window 1920 1006`; the size it has after)
					String[] a = arg.trim().split(" ");
					mc.getWindow().setWindowed(Integer.parseInt(a[0]), Integer.parseInt(a[1]));
					return "ok window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight();
				});
				case "type" -> onRender(() -> {
					mc.keyboardHandler.textInput(mc.getWindow().handle(), arg);
					return "ok";
				});
				case "dhwarp" -> onRender(() -> {
					// (the far land's share of a world warp, for measuring: `dhwarp reach BLOCKS`, `dhwarp cull on|off`, `dhwarp on|off|all`)
					if (!StrikeShader.DH_LOADED) {
						return "error Distant Horizons is not loaded";
					}
					String[] a = arg.split(" ");
					switch (a[0]) {
						case "reach" -> dev.orbital.client.warp.DhWarp.reachCap = Float.parseFloat(a[1]);
						case "cull" -> dev.orbital.client.warp.DhWarp.cullFar = a[1].equals("on");
						case "backs" -> dev.orbital.client.warp.DhWarp.backsMode = a[1];
						case "debug" -> dev.orbital.client.warp.DhWarp.debugMode = Integer.parseInt(a[1]);
						case "noclip" -> dev.orbital.client.warp.DhWarp.noClip = a[1].equals("on"); // (measuring: its clip near the real chunks off in our programs)
						case "seal" -> {
							dev.orbital.client.warp.DhWarp.sealWater = Float.parseFloat(a[1]);
							dev.orbital.client.warp.DhWarp.sealLand = a.length > 2 ? Float.parseFloat(a[2]) : 0f;
							if (a.length > 3) {
								dev.orbital.client.warp.DhWarp.sealCells = Float.parseFloat(a[3]);
							}
						}
						case "ssao" -> {
							// (measuring: Distant Horizons' own ambient occlusion on or off for a moment, through its API, never written to its file)
							var v = com.seibel.distanthorizons.api.DhApi.Delayed.configs.graphics().ambientOcclusion().enabled();
							if (a[1].equals("own")) {
								v.clearValue();
							} else {
								v.setValue(a[1].equals("on"));
							}
						}
						case "blaze" -> dev.orbital.client.warp.DhBlazeWarp.on = a[1].equals("on"); // [blaze] its Blaze renderer's warp on or off
						case "plain" -> {
							dev.orbital.client.warp.DhWarp.plainV = Float.parseFloat(a[1]);
							dev.orbital.client.warp.DhWarp.plainF = Float.parseFloat(a[2]);
						}
						default -> dev.orbital.client.warp.DhWarp.mode = a[0];
					}
					return "ok " + dev.orbital.client.warp.DhWarp.describe();
				});
				case "farland" -> onRender(() -> dev.orbital.client.farland.FarLand.ctl(arg)); // [farland]
				case "foldnative" -> onRender(() -> {
					// (the Fold's far land as a grid over a field read from Distant Horizons' land, FoldNative, off by default:
					// `foldnative on|off`, `foldnative k N` (the grid's density), `foldnative lines on|off` (measuring: the grid as lines))
					// ([nodh] without Distant Horizons too: its grid over the far land, FoldFar; `foldnative far on|off`)
					String[] a = arg.split(" ");
					if (a.length >= 2 && a[0].equals("far")) {
						dev.orbital.client.warp.FoldFar.on = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("farprog")) {
						dev.orbital.client.warp.FoldFar.farOn = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("dhhorizon")) {
						dev.orbital.client.warp.FoldFar.dhHorizon = a[1].equals("on"); // [fold review] (the strip with Distant Horizons: StrikeDepth.mergeDh)
					} else if (a.length >= 2 && a[0].equals("horizontop")) {
						dev.orbital.client.warp.FoldFar.horizonTop = Float.parseFloat(a[1]); // [fold review] (the strip's reach above the horizon)
					} else if (a.length >= 2 && a[0].equals("horizon")) {
						// [rc-fix] (the Fold's horizon past the far land's field without Distant Horizons: FoldFar.horizonOn)
						dev.orbital.client.warp.FoldFar.horizonOn = a[1].equals("on");
					} else if (a[0].equals("on") || a[0].equals("off")) {
						dev.orbital.client.warp.FoldNative.on = a[0].equals("on");
					} else if (a.length >= 2 && a[0].equals("k")) {
						dev.orbital.client.warp.FoldNative.k = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("lines")) {
						dev.orbital.client.warp.FoldNative.lines = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("grid")) {
						dev.orbital.client.warp.FoldNative.gridInWindow = a[1].equals("window");
					} else if (a.length >= 2 && a[0].equals("shade")) {
						dev.orbital.client.warp.FoldNative.shade = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("near")) {
						// (pre-release round: Sodium's sections past R handed to the grid, -1 off, 0 all of the land: `foldnative near R`)
						dev.orbital.client.warp.FoldNative.near = Float.parseFloat(a[1]);
					} else if (a.length >= 3 && a[0].equals("window")) {
						dev.orbital.client.warp.FoldNative.nearFrom = Float.parseFloat(a[1]);
						dev.orbital.client.warp.FoldNative.nearTo = Float.parseFloat(a[2]);
					} else if (a.length >= 2 && a[0].equals("early")) {
						// (Fold round 2: the grid and the cut from the ripples, the real land kept round the target: `foldnative early on|off`,
						// `foldnative keep R` (-1 from the drop's size, 0 none), `foldnative keepto T`)
						// ([auto] FOLD SMOOTHING: `foldnative early auto|on|off`, not kept)
						dev.orbital.client.warp.FoldAuto.mode = dev.orbital.client.warp.FoldAuto.parse(a[1]);
					} else if (a.length >= 2 && a[0].equals("autofps")) {
						// ([auto] testing: the frame-rate target taken as N, 0 the screen's)
						dev.orbital.client.warp.FoldAuto.fpsOverride = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("autoat")) {
						// ([auto] testing: `foldnative autoat T grid|real` a change at clock T on top of AUTO's own; `autoat off`)
						dev.orbital.client.warp.FoldAuto.forceAt = a[1].equals("off") ? Float.NaN : Float.parseFloat(a[1]);
						dev.orbital.client.warp.FoldAuto.forceTo = a.length < 3 || a[2].equals("grid");
					} else if (a.length >= 2 && a[0].equals("automemory")) {
						dev.orbital.client.warp.FoldAuto.memoryOn = a[1].equals("on");
					} else if (a[0].equals("autoforget")) {
						dev.orbital.client.warp.FoldAuto.forget();
					} else if (a.length >= 2 && a[0].equals("keep")) {
						dev.orbital.client.warp.FoldNative.keep = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("readahead")) {
						dev.orbital.client.warp.FoldNative.readAheadOn = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("keepto")) {
						dev.orbital.client.warp.FoldNative.keepTo = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("band")) {
						// (Fold round 2, `after`: the seam's band, blocks (0: an edge); the grid's near tiles and blocks; its 1-block cells' reach in K)
						dev.orbital.client.warp.FoldNative.band = Float.parseFloat(a[1]);
						// (Fold round 2, `blend`: `band W OUT`, the band W wide ending OUT past `near`)
						if (a.length >= 3) {
							dev.orbital.client.warp.FoldNative.bandOut = Float.parseFloat(a[2]);
						}
					} else if (a.length >= 2 && a[0].equals("debughole")) {
						dev.orbital.client.warp.FoldNative.debugHole = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("coverage")) {
						dev.orbital.client.warp.FoldNative.coverageOn = a[1].equals("on");
						dev.orbital.client.warp.WorldWarp.recull();
					} else if (a.length >= 2 && a[0].equals("behind")) {
						dev.orbital.client.warp.FoldNative.behind = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("sodiummask")) {
						dev.orbital.client.warp.FoldNative.sodiumMaskOn = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("aftergrid")) {
						// (Fold round 2, `blend`: the grid after the reveal from fresh reads of Distant Horizons' land; `refresh T,T,...` when; `refreshfade S`)
						dev.orbital.client.warp.FoldNative.afterGrid = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("refresh")) {
						dev.orbital.client.warp.FoldNative.refreshAt = dev.orbital.client.warp.FoldNative.times(a[1]);
					} else if (a.length >= 2 && a[0].equals("refreshfade")) {
						dev.orbital.client.warp.FoldNative.refreshFade = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("blend")) {
						// (Fold round 2, `blend`: the band crossfaded into Distant Horizons' picture, or its columns dropped as before)
						dev.orbital.client.warp.FoldBlend.on = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("after")) {
						dev.orbital.client.warp.FoldNative.after = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("gridto")) {
						dev.orbital.client.warp.FoldNative.gridTo = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("fine")) {
						dev.orbital.client.warp.FoldNative.fine(Float.parseFloat(a[1]));
					} else if (a.length >= 2 && a[0].equals("tiles")) {
						dev.orbital.client.warp.FoldNative.tiles = a[1].equals("on");
					}
					return "ok " + dev.orbital.client.warp.FoldNative.describe() + " " + dev.orbital.client.warp.FoldFar.describe() + " " + dev.orbital.client.warp.FoldAuto.describe()
							+ " " + dev.orbital.client.warp.FoldBlend.describe();
				});
				case "foldlite" -> onRender(() -> {
					// (the Fold's look-similar far land options, FoldLite, all off by default: `foldlite dhq off|low|lowest`, `foldlite reach
					// BLOCKS` (0: off), `foldlite cut on|off`)
					if (!StrikeShader.DH_LOADED) {
						return "error Distant Horizons is not loaded";
					}
					String[] a = arg.split(" ");
					if (a.length >= 2 && a[0].equals("dhq")) {
						dev.orbital.client.warp.FoldLite.dhq = a[1];
					} else if (a.length >= 2 && a[0].equals("reach")) {
						dev.orbital.client.warp.FoldLite.reach = Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("cut")) {
						dev.orbital.client.warp.FoldLite.cut = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("reload")) {
						dev.orbital.client.warp.FoldLite.viaApi = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("force")) {
						dev.orbital.client.warp.FoldLite.force = a[1];
					}
					return "ok " + dev.orbital.client.warp.FoldLite.describe() + " dh " + dev.orbital.client.warp.DhWarp.describe();
				});
				// (TEST ONLY: what the game's own terrain renderer holds, for holes in the land: TerrainCtl)
				case "terrain" -> onRender(() -> {
					try {
						return TerrainCtl.ctl(mc, arg);
					} catch (Exception e) {
						return "error " + e;
					}
				});
				case "orrery" -> onRender(() -> "ok " + OrClient.control(arg)); // (the Orrery's driver: what it holds; `lead start|on|off|alt` how its frame's clock is taken)
				// (job W2, the Orrery's saved copy of the land: `copy` what it holds; `copy clear` lets it go; `copy mask` the chunks Distant Horizons' land is left out of)
				case "copy" -> onRender(() -> {
					if (arg.trim().equals("clear")) {
						dev.orbital.client.copy.CopyClient.clear();
					}
					if (arg.trim().equals("mask")) {
						int[] corner = new int[2];
						int[] bits = dev.orbital.client.copy.CopyClient.clipMask(corner);
						return "ok mask " + (bits == null ? "none" : corner[0] + "," + corner[1] + " " + java.util.Arrays.toString(bits));
					}
					String[] ca = arg.trim().split(" ");
					if (ca.length == 2 && ca[0].equals("noclip")) {
						dev.orbital.client.copy.CopyClient.dbgNoClip = ca[1].equals("on"); // (job W3: for a picture's diagnosis)
					} else if (ca.length == 2 && ca[0].equals("nodraw")) {
						dev.orbital.client.copy.CopyClient.dbgNoDraw = ca[1].equals("on");
					} else if (ca[0].equals("grid")) {
						return "ok " + dev.orbital.client.copy.CopyClient.chunkGrid().replace("\n", " / ");
					}
					return "ok " + dev.orbital.client.copy.CopyClient.describe();
				});
				case "warpcull" -> onRender(() -> {
					// (the culling under a world warp, for measuring: `warpcull zone on|off` (off: nothing culled, the old way), `warpcull copy
					// near|all|off` (off leaves the Earthquake's copy out: its falling trees and slabs don't show))
					String[] a = arg.split(" ");
					if (a.length >= 2 && a[0].equals("zone")) {
						dev.orbital.client.warp.WarpCull.zoneOn = a[1].equals("on");
						dev.orbital.client.warp.WorldWarp.zoneSwitched();
					} else if (a.length >= 2 && a[0].equals("game")) {
						// (`warpcull game on|off`: the game's own sections frustum-culled under the warp as Sodium's, or not at all as before)
						dev.orbital.client.warp.WarpGame.gameCull = a[1].equals("on");
						dev.orbital.client.warp.WorldWarp.zoneSwitched();
						return "ok game " + dev.orbital.client.warp.WarpGame.gameCull;
					} else if (a.length >= 2 && a[0].equals("copy")) {
						dev.orbital.client.warp.WarpCull.copyOff = a[1].equals("off");
						dev.orbital.client.warp.WarpCull.copyNear = a[1].equals("near");
					}
					return "ok " + dev.orbital.client.warp.WarpCull.describe();
				});
				case "foldcull" -> onRender(() -> {
					// (the Fold's ripple-phase work, for measuring: `foldcull cull on|off` (FoldCull's bound for Sodium's and Distant Horizons'
					// culling), `foldcull lean 0|3|1|2` (the whole warp as before; its ripple program `foldripple` for all the land; and for
					// Sodium's solid layer without its discard; and with faces turned away left out: WarpRender.lean), `foldcull earlyclip on|off` (Distant Horizons' clip before the warp's paint), `foldcull far on|off` (its far
					// land's own program, DhWarp.far), `foldcull hold T|off` (every
					// strike drawn at clock T: StrikeShader.heldClock))
					String[] a = arg.split(" ");
					if (a.length >= 2 && a[0].equals("cull")) {
						dev.orbital.client.warp.FoldCull.on = a[1].equals("on");
						dev.orbital.client.warp.WorldWarp.recull();
					} else if (a.length >= 2 && a[0].equals("lean")) {
						dev.orbital.client.warp.WarpRender.leanMode = Integer.parseInt(a[1]);
					} else if (a.length >= 2 && a[0].equals("earlyclip")) {
						dev.orbital.client.warp.DhWarp.earlyClip = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("far") && StrikeShader.DH_LOADED) {
						dev.orbital.client.warp.DhWarp.farOn = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("hold")) {
						StrikeShader.heldClock = a[1].equals("off") ? Float.NaN : Float.parseFloat(a[1]);
					} else if (a.length >= 2 && a[0].equals("cullafter")) {
						// (FoldCull's bound after the last slam: off, none then, as before; the next window takes it)
						dev.orbital.client.warp.FoldCull.afterOn = a[1].equals("on");
					} else if (a.length >= 2 && a[0].equals("phases")) {
						// (the later phases' programs, FoldPhase: off, the whole warp from the swell on)
						dev.orbital.client.warp.FoldPhase.on = a[1].equals("on");
					}
					return "ok " + dev.orbital.client.warp.FoldCull.describe() + " " + dev.orbital.client.warp.WarpRender.describeLean()
							+ " phases " + dev.orbital.client.warp.FoldPhase.on
							+ (StrikeShader.DH_LOADED ? " dh " + dev.orbital.client.warp.DhWarp.describe() + " earlyclip " + dev.orbital.client.warp.DhWarp.earlyClip : "");
				});
				// (measuring only: the next strike draw's inputs for tools/passbench, `pbdump DIR NN`: PassDump)
				case "pbdump" -> PassDump.request(arg);
				// (the Tsunami's pass told where the eye really is, the walking bob's shift in it: `eyefix on|off`, StrikeDepth.eyeFix)
				case "eyefix" -> {
					if (arg.equals("on") || arg.equals("off")) {
						StrikeDepth.eyeFix = arg.equals("on");
					}
					yield "ok eyefix " + StrikeDepth.eyeFix;
				}
				// (the game's view bobbing switched, for measuring: `bob on|off`)
				case "bob" -> onRender(() -> {
					mc.options.bobView().set(arg.trim().equals("on"));
					return "ok bob " + mc.options.bobView().get();
				});
				// (the next N frames' pictures and the view bob's shift of the eye, for measuring: `burst DIR N`: Burst)
				case "burst" -> Burst.start(arg);
				// (a carry's frames to a file, for measuring: `carrytrace FILE`, `carrytrace off`)
				case "carrytrace" -> CarryTrace.start(arg);
				// (the strikes' picture clock: `clock smooth|server`, `clock trace FILE|off`: StrikeClock)
				case "clock" -> onRender(() -> {
					String[] a = arg.split(" ");
					if (a[0].equals("smooth") || a[0].equals("server")) {
						StrikeClock.smooth = a[0].equals("smooth");
					} else if (a.length >= 2 && a[0].equals("trace")) {
						return "ok " + StrikeClock.trace(a[1]);
					}
					return "ok clock " + (StrikeClock.smooth ? "smooth" : "server");
				});
				case "leave" -> {
					// (the world left as the pause menu's Save and Quit / Disconnect leaves it: the rc fix's rejoin check on a server)
					mc.execute(() -> {
						if (mc.level != null) {
							mc.disconnectFromWorld(net.minecraft.network.chat.Component.empty());
						}
					});
					yield "ok";
				}
				case "join" -> {
					// (`join HOST:PORT`: a server joined as the multiplayer screen's Direct Connection joins it)
					String addr = arg.trim();
					mc.execute(() -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
							net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(addr),
							new net.minecraft.client.multiplayer.ServerData("orbital test", addr, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null));
					yield "ok";
				}
				case "world" -> {
					// (`world NAME`: a world opened from the title as the world list opens it)
					String world = arg.trim();
					mc.execute(() -> mc.createWorldOpenFlows().openWorld(world, () -> {}));
					yield "ok";
				}
				case "quit" -> {
					quit = true;
					// (a client test ends itself, watching `quit`; a played game (tools/playtest.sh) is asked to stop, as Quit Game does)
					if (System.getProperty("fabric.client.gametest.modid") == null) {
						mc.execute(mc::stop);
					}
					yield "ok";
				}
				default -> "error unknown request (state, command TEXT, look YAW PITCH, screenshot PATH, hud on|off, wheel [open|close|point LASER|click LASER|class NAME|settings|back|where TARGET|hits|state], use on|off, mouse X Y, press left|right, scroll DY, key NAME, type TEXT, dhwarp ..., quit)";
			};
		} catch (Exception e) {
			return "error " + e;
		}
	}

	private static String screenName(Minecraft mc) {
		return mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName();
	}

	/** A key's game value (SDL's scancode, InputConstants.KEY_*) and its key code (SDL's keycode), by name. */
	private static int[] keyOf(String name) {
		return switch (name) {
			case "escape" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 27};
			case "enter" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 13};
			case "backspace" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE, 8};
			case "left" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, 0x40000050};
			case "right" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT, 0x4000004F};
			case "up" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_UP, 0x40000052};
			case "down" -> new int[] {com.mojang.blaze3d.platform.InputConstants.KEY_DOWN, 0x40000051};
			default -> name.length() == 1 && name.charAt(0) >= 'a' && name.charAt(0) <= 'z'
					? new int[] {4 + name.charAt(0) - 'a', name.charAt(0)}
					: new int[] {Integer.parseInt(name), 0};
		};
	}

	private static String onRender(java.util.function.Supplier<String> f) throws Exception {
		CompletableFuture<String> r = new CompletableFuture<>();
		Minecraft.getInstance().execute(() -> {
			try {
				r.complete(f.get());
			} catch (Throwable t) {
				r.complete("error " + t);
			}
		});
		return r.get(5, TimeUnit.SECONDS);
	}
}
