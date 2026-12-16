package dev.orbital.test;

import dev.orbital.FarTarget;
import dev.orbital.FireHold;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.Blocks;
import dev.orbital.world.BlockEdits;
import dev.orbital.world.LateEdits;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * [land first] An Orrery fired at land that is not loaded (java/docs/orrery-port/W1-land-first.md): at 6 s of the strike, how many of the
 * cuts under its islands are missing in the world (a cut is a run of air from the island's bottom, 4 blocks down: the run is looked at in
 * the world, as the engine was told it), and how many of those leave an island with no underside face. Without `-Porbital.test.landfirst`
 * this test passes at once.
 *
 * <pre>
 * ./gradlew runGameTest -Pgametest=orbital-test:land_first_tests_run -Porbital.test.landfirst=SCENE [-Porbital.test.landfirst.how=hold|direct]
 *     [-Porbital.test.genms=80] [-Porbital.fire.wait=off] [-Porbital.fire.land=off] [-Porbital.edit.late=off] [-Prealtime=1]
 * </pre>
 * SCENE: {@code fresh} (the land not generated), {@code loaded} (held loaded to FULL before the shot), {@code half} (the western half
 * loaded), {@code disk} (generated, saved, let go and unloaded). HOW: {@code hold} fires through FireHold (the shot waits for its land),
 * {@code direct} through Strike.start (the strike begins at once, as before the hold). The cuts are those the strike submits that ask to be
 * kept ({@code Blocks.keepLate}: BlockEdits.WATCH). The land is the test land (TestLand), each chunk made {@code genms} ms late, as
 * real generation is. The run fails when a cut is missing in a run that is meant to leave none (hold, or direct with the late edits on),
 * unless {@code -Porbital.test.landfirst.expect=any}.
 */
public class LandFirstTests {
	private static final String SCENE = System.getProperty("orbital.test.landfirst", "");
	private static final String HOW = System.getProperty("orbital.test.landfirst.how", "hold");
	private static final String EXPECT = System.getProperty("orbital.test.landfirst.expect", "");
	private static final int MAX = 2_000_000_000;
	/** The strike second the cuts are looked at (6; later for a run whose land arrives late). */
	private static final int AT = Integer.getInteger("orbital.test.landfirst.at", 6);
	/** The target, well away from anything a test has generated or any spawn. */
	private static final int TX = 24_000 + 16, TZ = 24_000 + 16;

	private static void say(String s) {
		System.out.println("[orbital-test] land first: " + s);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void run(GameTestHelper h) {
		if (SCENE.isEmpty()) {
			h.succeed();
			return;
		}
		ServerLevel level = h.getLevel();
		MinecraftServer server = level.getServer();
		TickTimer.install();
		TestLand.Region region = new TestLand.Region(TX, TZ, TX - 400, TZ - 400, TX + 400, TZ + 400, 5);
		TestLand.REGIONS.add(region);
		int tcx = TX >> 4, tcz = TZ >> 4;
		List<Long> box = new ArrayList<>();
		for (int cx = tcx - 9; cx <= tcx + 9; cx++) {
			for (int cz = tcz - 9; cz <= tcz + 9; cz++) {
				box.add(ChunkPos.pack(cx, cz));
			}
		}
		List<Blocks> cuts = new ArrayList<>();
		BlockEdits.WATCH = cuts::add;
		// (the headless server ticks as fast as it can, far ahead of a world's generation, which takes its own time: every tick is padded to a
		// real one's 50 ms, so a chunk is generated, a strike played and a shot held for as long as in a game)
		// (the wait runs the server's queued tasks while it lasts, as the game does between ticks: chunks are promoted on this thread)
		TickTimer.sink = ms -> {
			if (ms < 50) {
				long until = System.nanoTime() + (long) ((50 - ms) * 1e6);
				server.managedBlock(() -> System.nanoTime() >= until);
			}
		};
		int[] phase = {0};
		int[] ticks = {0};
		long[] firedNs = {0};
		int[] fireTick = {0};
		int[] startTick = {-1};
		int[] runTicks = {0};
		int[] loadedAtFire = {0};
		ServerPlayer[] player = {null};
		boolean[] done = {false};
		// (the phases: 0 prepare the land the scene wants, 1 wait for it, 2 fire, 3 wait for the strike to begin, 4 run it to 6 s and look)
		TickTimer.everyTick(() -> {
			if (done[0]) {
				return;
			}
			ticks[0]++;
			switch (phase[0]) {
				case 0 -> {
					if (!SCENE.equals("fresh")) {
						for (long k : box) {
							boolean west = ChunkPos.getX(k) <= tcx;
							if (SCENE.equals("half") && !west) {
								continue;
							}
							level.getChunkSource().addTicketWithRadius(TestTickets.LAND, ChunkPos.unpack(k), 0);
						}
					}
					phase[0] = 1;
					ticks[0] = 0;
				}
				case 1 -> {
					boolean ready = true;
					switch (SCENE) {
						case "loaded" -> ready = loadedCount(level, box) == box.size();
						case "half" -> ready = loadedCount(level, box) >= box.size() / 2;
						case "disk" -> {
							if (ticks[0] == 1) {
								say("disk: waiting for the land to be made");
							}
							int n = loadedCount(level, box);
							if (n == box.size() && !diskLetGo) {
								// (made: saved to disk, then every ticket let go)
								server.saveEverything(false, true, true);
								for (long k : box) {
									level.getChunkSource().removeTicketWithRadius(TestTickets.LAND, ChunkPos.unpack(k), 0);
								}
								diskLetGo = true;
								ticks[0] = 1;
							}
							ready = diskLetGo && (n == 0 || ticks[0] > 400);
							if (diskLetGo && ticks[0] % 100 == 0) {
								say("disk: " + n + " chunks still loaded");
							}
						}
						default -> {
						}
					}
					if (ready || ticks[0] > 2400) {
						phase[0] = 2;
					}
				}
				case 2 -> {
					loadedAtFire[0] = loadedCount(level, box);
					int gy = TestLand.groundTop(region, TX, TZ);
					ServerPlayer p = h.makeMockServerPlayerInLevel();
					p.setPos(TX - 150 + 0.5, TestLand.groundTop(region, TX - 150, TZ) + 1.0, TZ + 0.5);
					Settings.Player st = Settings.of(p.getUUID());
					st.laser = "orrery";
					st.terrain = true;
					player[0] = p;
					say("scene " + SCENE + ", fired " + HOW + ": " + loadedAtFire[0] + " of the 361 chunks of its box loaded at the shot");
					firedNs[0] = System.nanoTime();
					fireTick[0] = server.getTickCount();
					if (HOW.equals("stop") || HOW.equals("prime")) {
						giveBack(h, server, p, new FarTarget.Hit(new Vec3(TX + 0.5, gy, TZ + 0.5), new BlockPos(TX, gy - 1, TZ)));
						done[0] = true;
						return;
					}
					if (HOW.equals("hold")) {
						FireHold.fire(p, new FarTarget.Hit(new Vec3(TX + 0.5, gy, TZ + 0.5), new BlockPos(TX, gy - 1, TZ)));
					} else if (!Strike.start(p, new Vec3(TX + 0.5, gy, TZ + 0.5), TX, gy - 1, TZ, true)) {
						failLater(h, "Strike.start returned false");
						done[0] = true;
						return;
					}
					phase[0] = 3;
				}
				case 3 -> {
					if (Strike.count() > 0) {
						startTick[0] = server.getTickCount();
						say("the strike began " + (startTick[0] - fireTick[0]) + " ticks (" + String.format(Locale.ROOT, "%.2f", (System.nanoTime() - firedNs[0]) / 1e9)
								+ " s of wall time) after the shot; " + loadedCount(level, box) + " of its box loaded then");
						phase[0] = 4;
					} else if (server.getTickCount() - fireTick[0] > 1200) {
						done[0] = true;
						failLater(h, "the strike never began (the shot waited more than a minute)");
					}
				}
				case 4 -> {
					if (runTicks[0] % 20 == 0) {
						say("strike " + runTicks[0] / 20 + " s: " + loadedCount(level, box) + " of the box loaded, " + BlockEdits.waiting() + " edits waiting, " + LateEdits.waiting() + " runs kept late");
					}
					if (++runTicks[0] < AT * 20) {
						return;
					}
					int[] m = measure(level, cuts, box, "at " + AT + " s of the strike", startTick[0] - fireTick[0]);
					boolean holds = HOW.equals("hold") && !"off".equals(System.getProperty("orbital.fire.land"));
					if (m[1] > 0 && !holds && (BlockEdits.waiting() > 0 || LateEdits.waiting() > 0)) {
						// (cuts still on their way in: looked at again once the edits have gone in)
						phase[0] = 5;
						return;
					}
					done[0] = true;
					finish(h, level, m, m);
				}
				case 5 -> {
					if (++runTicks[0] % 20 == 0) {
						say("settling " + runTicks[0] / 20 + " s: " + BlockEdits.waiting() + " edits waiting, " + LateEdits.waiting() + " runs kept late");
					}
					if ((BlockEdits.waiting() == 0 && LateEdits.waiting() == 0) || runTicks[0] > AT * 20 + 400) {
						done[0] = true;
						int[] m2 = measure(level, cuts, box, "settled at " + runTicks[0] / 20.0 + " s of the strike", startTick[0] - fireTick[0]);
						finish(h, level, null, m2);
					}
				}
				default -> {
				}
			}
		});
	}

	private static boolean diskLetGo;

	/**
	 * `how=stop`: the shot waits for its land, and is stopped (as the wheel's STOP STRIKE does: FireHold.cancel) 2 s in; `how=prime`: only the
	 * Designator's charge is begun (FireHold.prime) and the shot never comes. Either way every ticket the shot made is given back: no chunk is
	 * held by a strike's ticket a few seconds after, no strike is on and none begins.
	 */
	private static void giveBack(GameTestHelper h, MinecraftServer server, ServerPlayer p, FarTarget.Hit hit) {
		boolean stop = HOW.equals("stop");
		if (stop) {
			FireHold.fire(p, hit);
		} else {
			FireHold.prime(p, hit);
		}
		int[] t = {0, 0};
		TickTimer.everyTick(() -> {
			if (t[1] != 0) {
				return;
			}
			t[0]++;
			if (t[0] == 40) {
				say(HOW + ": at 2 s: " + Strike.heldChunks() + " chunks held by tickets, the shot waits: " + FireHold.waiting(p.getUUID()) + ", strikes on " + Strike.count());
				if (stop) {
					say(HOW + ": the shot stopped: " + FireHold.cancel(p));
				}
			}
			if (t[0] == 160) {
				t[1] = 1;
				int held = Strike.heldChunks();
				say(HOW + ": at 8 s: " + held + " chunks held by tickets, the shot waits: " + FireHold.waiting(p.getUUID()) + ", strikes on " + Strike.count());
				if (held != 0 || Strike.count() != 0 || FireHold.waiting(p.getUUID())) {
					failLater(h, HOW + ": the shot's land was not given back (" + held + " chunks held, " + Strike.count() + " strikes on)");
				} else {
					h.succeed();
				}
			}
		});
	}

	/**
	 * The test failed: said through the test's own tick (a throw from a server tick callback is only printed by TickTimer, and the test would
	 * go on for ever), and in the log as a line `FAILED:` the runner script reads.
	 */
	private static void failLater(GameTestHelper h, String why) {
		say("FAILED: " + why);
		h.runAfterDelay(1, () -> h.fail(why));
	}

	private static int loadedCount(ServerLevel level, List<Long> box) {
		int n = 0;
		for (long k : box) {
			if (level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)) != null) {
				n++;
			}
		}
		return n;
	}

	/** Every cut the strike submitted, looked for in the world: {runs, missing, faces missing, in chunks not loaded, left as land, chunks with some left}. Said. */
	private static int[] measure(ServerLevel level, List<Blocks> cuts, List<Long> box, String when, int heldTicks) {
		int total = 0, missing = 0, faces = 0, unloaded = 0, notAir = 0;
		java.util.HashSet<Long> chunksMissing = new java.util.HashSet<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (Blocks b : cuts) {
			for (Blocks.Run r : b.runs) {
				if (!b.palette.get(r.block()).equals("minecraft:air") || r.height() < 4) {
					continue;
				}
				total++;
				LevelChunk c = level.getChunkSource().getChunkNow(r.x() >> 4, r.z() >> 4);
				if (c == null) {
					unloaded++;
					missing++;
					continue;
				}
				int y0 = r.y(), y1 = r.y() + r.height() - 1;
				boolean air = c.getBlockState(pos.set(r.x(), y1, r.z())).isAir() && c.getBlockState(pos.set(r.x(), y0, r.z())).isAir();
				if (!air) {
					missing++;
					notAir++;
					if (notAir <= 12) {
						say("a cut missing: column " + (r.x() - TX) + " " + (r.z() - TZ) + " y " + y0 + ".." + y1 + " (chunk " + (r.x() >> 4) + " " + (r.z() >> 4) + "): at y0 "
								+ c.getBlockState(pos.set(r.x(), y0, r.z())).getBlock() + ", at y1 " + c.getBlockState(pos.set(r.x(), y1, r.z())).getBlock() + ", over it "
								+ c.getBlockState(pos.set(r.x(), y1 + 1, r.z())).getBlock());
					}
					chunksMissing.add(ChunkPos.pack(r.x() >> 4, r.z() >> 4));
					// (the island's lowest block is the one over the run: with no cut, it has no face under it)
					if (c.getBlockState(pos.set(r.x(), y1 + 1, r.z())).canOcclude() && c.getBlockState(pos.set(r.x(), y1, r.z())).canOcclude()) {
						faces++;
					}
				}
			}
		}
		long[] late = LateEdits.counts();
		say(String.format(Locale.ROOT, "%s: %d cut runs, %d missing in the world (%d in chunks not loaded, %d left as land, in %d chunks), %d of them leaving an island with no face under it; "
				+ "the shot held the strike back %d ticks (%.2f s); late edits: %d runs kept for chunks not loaded, %d went in as they loaded, %d dropped; %d of the box loaded, %d edits waiting",
				when, total, missing, unloaded, notAir, chunksMissing.size(), faces, heldTicks, heldTicks * 0.05, late[0], late[1], late[2], loadedCount(level, box), BlockEdits.waiting()));
		return new int[] {total, missing, faces, unloaded, notAir, chunksMissing.size()};
	}

	/** The run's verdict: `atTime` the measure at the set second, `last` the one that counts (the settled one where the edits were still going in). */
	private static void finish(GameTestHelper h, ServerLevel level0, int[] atTime, int[] last) {
		Strike.stopAll(h.getLevel().getServer());
		BlockEdits.WATCH = null;
		boolean lateOn = !"off".equals(System.getProperty("orbital.edit.late"));
		boolean holds = HOW.equals("hold") && !"off".equals(System.getProperty("orbital.fire.land"));
		boolean mustBeWhole = !"any".equals(EXPECT) && (holds || lateOn);
		int total = last[0], missing = last[1], faces = last[2];
		if (total == 0) {
			failLater(h, "the strike submitted no cuts (the Orrery's carve turns): nothing was measured");
		} else if (mustBeWhole && missing > 0) {
			failLater(h, missing + " of " + total + " cuts missing (" + faces + " islands' columns with no face under them)");
		} else {
			h.succeed();
		}
	}
}
