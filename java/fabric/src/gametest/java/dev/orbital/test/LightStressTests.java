package dev.orbital.test;

import dev.orbital.Blocks;
import dev.orbital.world.BlockEdits;
import dev.orbital.world.edit.ActiveEdit;
import dev.orbital.world.edit.FinishBatch;
import dev.orbital.world.edit.LightGuard;
import dev.orbital.world.edit.Oracle;
import dev.orbital.world.edit.Tuning;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * [lightcrash] The light thread's crash (`NullPointerException: "layer" is null` at `LayerLightSectionStorage.getStoredLevel`), made to happen
 * and shown gone (docs/light-crash.md). Each run is its own `-Porbital.test.lightstress=MODE` (without it this test passes at once, so the laser
 * suite is unchanged); a crash of the light thread ends the game, so a run that does not pass is read from the game's crash report, not from here:
 *
 * <ul>
 * <li>`race`: the order that does it, made on purpose and the same each time. The light thread is held inside a batch by a task of the test's
 * (so the batch's tasks are fixed), an edit of the port's puts a glowstone into a chunk and is finished (its light sources queued), then another
 * edit puts a glowstone into a section the engine has no light for (high over the land, with no section beside it), is finished, and the thread
 * is let go. The light sources of the first finish run over the second's glowstone before the engine is told its section is not empty. Passes if the light thread lives
 * and the glowstone's light ends 15 round it (what skipped it and what the port's task does both end that way). Switches: `-Porbital.edit.propagate=vanilla` (the
 * game's task, as the port queued before), `-Porbital.lightguard=off` (no guard: the crash, as 0.5.x had it).</li>
 * <li>`stress`: the port's own edits (`BlockEdits`, FinishBatch, the wide mode of the Orrery's swap) over a region of 8 x 8 chunks, `-Porbital.test.lightstress.rounds`
 * ticks of several random edits each (floating blobs holding light blocks, whole sections filled and emptied, pits to the world's bottom, light
 * blocks put and taken away, a swap's worth of all of them over most of the chunks at once), chunks at the edge of the loaded land unloaded and loaded again
 * meanwhile (`-Porbital.test.lightstress.churn=all`: the region's own too), and now and then a plain `setBlock` of the game's into a section an edit has
 * not finished. Every 100 rounds the edits are let finish and the light of six chunks is compared with a full relight (the oracle; only the four
 * by four chunks in the middle of the region, whose neighbours are never unloaded: light a chunk next to an unloaded one spilled over its edge is
 * the game's own to leave stale, so with `churn=all` a mismatch is told and not failed). `-Porbital.test.lightstress.seed=N`, `.rounds=N`, `.pause=MS`, `.lag=MS` (a task of the test's now and then keeps the light thread busy for up to that long, as the swap's thousands of checks do).</li>
 * <li>`plain`: the same block changes made by the game's own `setBlock`, none of the port's edit or light code: does the game do it alone.</li>
 * </ul>
 */
public class LightStressTests {
	private static final String MODE = System.getProperty("orbital.test.lightstress", "");
	private static final int MAX = 2_000_000_000;
	private static final int ROUNDS = Integer.getInteger("orbital.test.lightstress.rounds", 600);
	private static final long SEED = Long.getLong("orbital.test.lightstress.seed", 1L);
	/** Milliseconds of wall time a round takes at least (the server's ticks run as fast as it can, and chunks load and the light thread works in wall time). */
	/** A light thread that falls behind (the Orrery's swap: thousands of checks a tick): up to this many milliseconds a task of the test's keeps it busy, queued now and then. */
	private static final long LAG_MS = Long.getLong("orbital.test.lightstress.lag", 0L);
	/** `-Porbital.test.lightstress.poke=off`: no plain `setBlock` of the game's between the edits' blocks and their finish. */
	private static final boolean POKE = !"off".equals(System.getProperty("orbital.test.lightstress.poke"));
	private static final boolean CHURN_ALL = "all".equals(System.getProperty("orbital.test.lightstress.churn", "ring"));
	private static final long PAUSE_MS = Long.getLong("orbital.test.lightstress.pause", 15L);
	/** The region's first chunk, and its size. */
	private static final int BX = 120, BZ = 120, SIZE = 8;

	private static void say(String s) {
		System.out.println("[orbital-test] lightstress: " + s);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void run(GameTestHelper h) {
		switch (MODE) {
			case "race" -> new Race(h).start();
			case "stress" -> new Stress(h, true).start();
			case "plain" -> new Stress(h, false).start();
			default -> h.succeed();
		}
	}

	// ---- the light thread, held ----

	private static final MethodHandle ADD_TASK;
	private static final Object PRE_UPDATE;

	static {
		MethodHandle add = null;
		Object pre = null;
		try {
			Class<?> type = Class.forName("net.minecraft.server.level.ThreadedLevelLightEngine$TaskType");
			for (Object c : type.getEnumConstants()) {
				if (((Enum<?>) c).name().equals("PRE_UPDATE")) {
					pre = c;
				}
			}
			add = MethodHandles.privateLookupIn(ThreadedLevelLightEngine.class, MethodHandles.lookup()).findVirtual(ThreadedLevelLightEngine.class, "addTask",
				MethodType.methodType(void.class, int.class, int.class, type, Runnable.class));
		} catch (ReflectiveOperationException | RuntimeException e) {
			// (a light engine of another mod has none of this: the race and the lag are left out, the rest runs)
			add = null;
		}
		ADD_TASK = add;
		PRE_UPDATE = pre;
	}

	/** A task of the light thread's (a PRE_UPDATE task of chunk (cx, cz), run in its batch in the order it was queued). */
	private static void lightTask(ThreadedLevelLightEngine light, int cx, int cz, Runnable r) {
		if (ADD_TASK == null) {
			return;
		}
		try {
			ADD_TASK.invoke(light, cx, cz, PRE_UPDATE, r);
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	/** The light thread's crash, if the log has it (`Util.onThreadException` logs the exception; the game then goes on with a light thread that is gone). */
	private static String crashed(LogCapture log) {
		for (LogCapture.Line l : log.lines()) {
			if (l.thrown().contains("NullPointerException") && l.thrown().contains("\"layer\" is null")) {
				return l.thrown();
			}
		}
		return null;
	}

	/** The game ends here: with the light thread gone it would not stop by itself (its save waits for the light engine), and the log it spins out is not a result. */
	private static void halt() {
		System.out.flush();
		System.err.flush();
		try {
			Thread.sleep(700); // (the log's own writers)
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		Runtime.getRuntime().halt(3);
	}

	/** A failed run ends the game too: the test framework keeps a server with a failed test running (its progress lines fill the log). */
	private static void fail(GameTestHelper h, String why) {
		say("RESULT: FAILED: " + why);
		halt();
		h.fail(why);
	}

	private static void edit(ServerLevel level, Blocks b) {
		new ActiveEdit(level, b).runAll();
		FinishBatch.flush();
	}

	private static void load(ServerLevel level, int cx, int cz, int radius) {
		level.getChunkSource().addTicketWithRadius(TestTickets.LAND, new ChunkPos(cx, cz), radius);
	}

	// ---- race ----

	private static final class Race {
		final GameTestHelper h;
		final ServerLevel level;
		final ThreadedLevelLightEngine light;
		final int cx = BX, cz = BZ;
		int tick;
		CompletableFuture<?> drained;
		BlockPos glow;
		final LogCapture log = LogCapture.install();

		Race(GameTestHelper h) {
			this.h = h;
			this.level = h.getLevel();
			this.light = level.getChunkSource().getLightEngine();
		}

		void start() {
			TickTimer.install();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					load(level, cx + dx, cz + dz, 0);
				}
			}
			log.begin();
			say("race: propagate " + (Tuning.propagateSynced ? "synced" : "vanilla") + ", guard " + (LightGuard.ON ? "on" : "off"));
			TickTimer.everyTick(this::step);
		}

		long t0 = System.nanoTime(), calmSince = -1, lastSay;
		boolean failed;

		/** Nanoseconds since the test began (the server's ticks run as fast as it can: a count of ticks is no measure of the light thread's time). */
		long since() {
			return System.nanoTime() - t0;
		}

		/** True once `ok` has held for `ms` of wall time. */
		boolean held(boolean ok, long ms) {
			if (!ok) {
				calmSince = -1;
				return false;
			}
			if (calmSince < 0) {
				calmSince = System.nanoTime();
			}
			return System.nanoTime() - calmSince > ms * 1_000_000L;
		}

		void step() {
			tick++;
			// (the edit engine's tick: the mod runs it from its strikes' tick, and there is no strike here)
			BlockEdits.tick(level.getServer());
			if (failed) {
				return;
			}
			String crash = crashed(log);
			if (crash != null) {
				failed = true;
				say("race: THE LIGHT THREAD CRASHED: " + crash);
				halt();
				fail(h, "the light thread crashed: " + crash);
				return;
			}
			if (drained == null) {
				boolean loaded = level.getChunkSource().getChunkNow(cx, cz) != null;
				if (!held(loaded && !light.hasLightWork() && BlockEdits.waiting() == 0, 1500)) {
					if (since() > 120_000_000_000L) {
						failed = true;
						fail(h, "the chunk did not load or the light did not settle: loaded " + loaded + ", light work " + light.hasLightWork() + ", edits waiting " + BlockEdits.waiting());
					}
					return;
				}
				try {
					go();
				} catch (Exception e) {
					failed = true;
					fail(h, e.toString());
					return;
				}
				drained = light.waitForPendingTasks(cx, cz);
				calmSince = -1;
				return;
			}
			if (!oracleAsked && !held(drained.isDone() && !light.hasLightWork() && BlockEdits.waiting() == 0, 1500)) {
				if (System.nanoTime() - lastSay > 3_000_000_000L) {
					lastSay = System.nanoTime();
					say("race: waiting: drained " + drained.isDone() + ", light work " + light.hasLightWork() + ", edits waiting " + BlockEdits.waiting() + " (in flight "
						+ dev.orbital.world.edit.Resend.inFlight() + ", finishes due " + FinishBatch.due() + "); skipped " + LightGuard.skipped());
				}
				if (since() > 120_000_000_000L) {
					failed = true;
					fail(h, "the light thread did not finish its work");
				}
				return;
			}
			if (!oracleAsked) {
				int got = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(glow);
				int beside = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(glow.east());
				say("race: the light thread lives; the glowstone's light " + got + ", beside it " + beside + "; increases skipped " + LightGuard.skipped() + "; " + LightGuard.stats());
				if (got != 15 || beside != 14) {
					failed = true;
					fail(h, "the glowstone's light ended " + got + " with " + beside + " beside it, not 15 and 14");
					return;
				}
				// (and the chunk's light, and a block round it, against a full relight: the skip and its repair leave it as the game works it out)
				oracleAsked = true;
				Tuning.oracle = true;
				Oracle.clear();
				Oracle.record(level, cx, cz, 1_000_000);
				calmSince = -1;
				return;
			}
			if (!held(Oracle.pending() == 0 && !light.hasLightWork() && BlockEdits.waiting() == 0, 1000)) {
				if (since() > 300_000_000_000L) {
					failed = true;
					fail(h, "the light oracle did not finish");
				}
				return;
			}
			int mismatches = 0;
			for (LogCapture.Line l : log.lines()) {
				if (l.message().contains("MISMATCH")) {
					mismatches++;
					say("race: " + l.message());
				}
			}
			say("race: the light round the glowstone matches a full relight: " + (mismatches == 0) + "; " + Oracle.stats());
			failed = true;
			if (mismatches > 0) {
				fail(h, "the light differs from a full relight after the race");
				return;
			}
			h.succeed();
		}

		boolean oracleAsked;

		/** The order, made on the server thread with the light thread held in a batch. */
		void go() throws Exception {
			int gy = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx * 16 + 3, cz * 16 + 3) + 2;
			// (a task of ours first in the chunk's queue: the batch the thread then works holds it, then what is queued behind it)
			CountDownLatch inside = new CountDownLatch(1), let = new CountDownLatch(1);
			lightTask(light, cx, cz, () -> {
				inside.countDown();
				try {
					let.await(60, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});
			// (the first edit: a light put in, the chunk finished: its light sources are queued, after our task)
			Blocks one = new Blocks();
			one.run(cx * 16 + 3, cz * 16 + 3, gy, gy, "minecraft:glowstone");
			edit(level, one);
			Thread.sleep(300); // (the engine's dispatcher hands the tasks over off the server thread)
			long deadline = System.nanoTime() + 20_000_000_000L;
			while (!inside.await(20, TimeUnit.MILLISECONDS)) {
				light.tryScheduleUpdate();
				if (System.nanoTime() > deadline) {
					throw new IllegalStateException("the light thread did not take our task");
				}
			}
			// (the thread is inside its batch. The second edit: a light into a section with none beside it, high over the land)
			glow = new BlockPos(cx * 16 + 8, 200, cz * 16 + 8);
			Blocks two = new Blocks();
			two.run(glow.getX(), glow.getZ(), glow.getY(), glow.getY(), "minecraft:glowstone");
			edit(level, two);
			say("race: the light thread held in its batch, both edits made; letting it go");
			let.countDown();
		}
	}

	// ---- stress and plain ----

	private static final String[] LIGHTS = {"minecraft:glowstone", "minecraft:sea_lantern", "minecraft:shroomlight", "minecraft:lava", "minecraft:magma_block", "minecraft:torch",
		"minecraft:lantern", "minecraft:jack_o_lantern", "minecraft:redstone_lamp[lit=true]"};

	private static final class Stress {
		final GameTestHelper h;
		final ServerLevel level;
		final MinecraftServer server;
		final ThreadedLevelLightEngine light;
		final boolean port;
		final Random meta = new Random(SEED);
		final LogCapture log = LogCapture.install();
		final List<int[]> lights = new ArrayList<>();
		final LongOpenHashSet held = new LongOpenHashSet();
		final Object owner = new Object();
		int round;
		long poked, edits, churned, audits;
		int minY, maxY;
		CompletableFuture<?> alive;

		Stress(GameTestHelper h, boolean port) {
			this.h = h;
			this.port = port;
			this.level = h.getLevel();
			this.server = level.getServer();
			this.light = level.getChunkSource().getLightEngine();
		}

		void start() {
			TickTimer.install();
			minY = level.getMinY();
			maxY = level.getMaxY();
			// (the region and a ring round it, loaded; the ring's chunks come and go during the run)
			for (int dx = -1; dx <= SIZE; dx++) {
				for (int dz = -1; dz <= SIZE; dz++) {
					long k = ChunkPos.pack(BX + dx, BZ + dz);
					load(level, BX + dx, BZ + dz, 0);
					held.add(k);
				}
			}
			if (System.getProperty("orbital.test.realtime") == null) {
				server.tickRateManager().requestGameToSprint(Integer.MAX_VALUE / 4);
			}
			Tuning.oracle = false; // (on only while an audit runs: the oracle looks at what it is told of, the region's edge among it)
			log.begin();
			say((port ? "stress" : "plain") + ": " + ROUNDS + " rounds, seed " + SEED + "; propagate " + (Tuning.propagateSynced ? "synced" : "vanilla") + ", guard " + (LightGuard.ON ? "on" : "off")
				+ "; finish batch " + FinishBatch.ON + "; world " + minY + ".." + maxY);
			TickTimer.everyTick(this::step);
		}

		int tick;
		/** 0 the rounds, 1 letting the edits and the light settle, 2 the oracle's turn, 3 the end. */
		int phase = -1;
		long waitedFrom = System.nanoTime();

		void step() {
			tick++;
			// (the edit engine's tick: the mod runs it from its strikes' tick, and there is no strike here)
			BlockEdits.tick(server);
			if (phase == 3) {
				return;
			}
			if (phase == -1) {
				// (the region loaded, and the light settled, before the first round: an edit of a chunk not loaded is left out)
				int loaded = 0;
				for (int dx = 0; dx < SIZE; dx++) {
					for (int dz = 0; dz < SIZE; dz++) {
						if (level.getChunkSource().getChunkNow(BX + dx, BZ + dz) != null) {
							loaded++;
						}
					}
				}
				if (loaded < SIZE * SIZE * 9 / 10 || !quietNow()) {
					if (System.nanoTime() - waitedFrom > 180_000_000_000L) {
						phase = 3;
						fail(h, "the region did not load: " + loaded + " of " + SIZE * SIZE + " chunks");
					}
					return;
				}
				say("the region is loaded (" + loaded + " of " + SIZE * SIZE + " chunks)");
				phase = 0;
			}
			String crash = tick % 4 == 0 ? crashed(log) : null;
			if (crash != null) {
				phase = 3;
				say("THE LIGHT THREAD CRASHED in round " + round + ": " + crash);
				halt();
				fail(h, "the light thread crashed in round " + round + ": " + crash);
				return;
			}
			switch (phase) {
				case 0 -> {
					if (round % 50 == 0) {
						say("round " + round + " of " + ROUNDS + "; skipped " + LightGuard.skipped() + ", edits " + edits + ", chunks finished " + dev.orbital.world.edit.ActiveEdit.finishes + ", churned " + churned + ", poked " + poked + ", in flight "
							+ dev.orbital.world.edit.Resend.inFlight());
					}
					round(new Random(SEED * 1_000_003L + round));
					round++;
					if (PAUSE_MS > 0) {
						try {
							Thread.sleep(PAUSE_MS);
						} catch (InterruptedException e) {
							Thread.currentThread().interrupt();
						}
					}
					if (round % 100 == 0 || round >= ROUNDS) {
						phase = 1;
						waitedFrom = System.nanoTime();
					}
				}
				case 1 -> {
					if (quietNow()) {
						audit();
						phase = 2;
						waitedFrom = System.nanoTime();
					} else if (System.nanoTime() - waitedFrom > 300_000_000_000L) {
						phase = 3;
						fail(h, "the light thread did not finish its work (a crash would have ended the game)");
					}
				}
				case 2 -> {
					if (quietNow()) {
						Tuning.oracle = false;
						phase = round >= ROUNDS ? 3 : 0;
						if (phase == 3) {
							finish();
						}
					} else if (System.nanoTime() - waitedFrom > 600_000_000_000L) {
						phase = 3;
						fail(h, "the oracle did not finish");
					}
				}
				default -> {}
			}
		}

		/** Nothing waiting in the edits or the light engine for 30 ticks and half a second. */
		int calm;
		long calmSince = -1;

		boolean quietNow() {
			if (alive == null) {
				try {
					alive = light.waitForPendingTasks(BX, BZ);
				} catch (RuntimeException e) {
					// (an engine that cannot be waited on, Moonrise's: its work and the calm of the log are what is looked at)
					alive = CompletableFuture.completedFuture(null);
				}
			}
			boolean quiet = alive.isDone() && !light.hasLightWork() && BlockEdits.waiting() == 0 && Oracle.pending() == 0;
			if (quiet) {
				calm++;
				if (calmSince < 0) {
					calmSince = System.nanoTime();
				}
			} else {
				calm = 0;
				calmSince = -1;
				if (alive.isDone()) {
					alive = null;
				}
			}
			if (calm >= 30 && System.nanoTime() - calmSince > 500_000_000L) {
				calm = 0;
				calmSince = -1;
				alive = null;
				return true;
			}
			return false;
		}

		void audit() {
			audits++;
			// (the oracle: six chunks of the region compared with a full relight, once the edits have settled)
			if (port) {
				// (only these six: every chunk an edit finished is a candidate, the region's edge and the ring's among them, which unloaded neighbours leave stale)
				Tuning.oracle = true;
				Oracle.clear();
				for (int i = 0; i < 6; i++) {
					int in = CHURN_ALL ? 0 : 2, span = SIZE - 2 * in;
					int cx = BX + in + meta.nextInt(span), cz = BZ + in + meta.nextInt(span);
					if (level.getChunkSource().getChunkNow(cx, cz) != null) {
						Oracle.record(level, cx, cz, 1_000_000 + i);
					}
				}
			}
		}

		void finish() {
			List<LogCapture.Line> lines = log.end();
			int bad = 0;
			for (LogCapture.Line l : lines) {
				if (l.message().contains("MISMATCH") && CHURN_ALL) {
					say("(told, not failed: the region's own chunks were unloaded) " + l.message());
				} else if (l.message().contains("MISMATCH") || l.level().equals("ERROR") || l.thrown().contains("NullPointer")) {
					bad++;
					if (bad < 10) {
						say("LINE " + l.level() + " " + l.logger() + ": " + l.message() + " " + l.thrown());
					}
				}
			}
			server.tickRateManager().stopSprinting();
			say("done: " + round + " rounds, " + edits + " edits, " + churned + " chunk unloads and loads, " + poked + " plain pokes, " + audits + " audits; the light thread lives; skipped " + LightGuard.skipped() + "; "
				+ LightGuard.stats() + "; " + dev.orbital.world.edit.ColumnFix.ways() + "; " + FinishBatch.stats() + "; " + Oracle.stats() + "; bad log lines " + bad);
			if (bad > 0) {
				fail(h, bad + " bad log lines (a light mismatch, an error or an exception)");
				return;
			}
			h.succeed();
		}

		// ---- one round ----

		void round(Random rng) {
			BlockEdits.frame(0.012f);
			BlockEdits.hidden(true, 300);
			int n = 1 + rng.nextInt(4);
			for (int i = 0; i < n; i++) {
				Blocks b = make(rng);
				if (b == null || b.runs.isEmpty()) {
					continue;
				}
				edits++;
				if (port) {
					b.urgent = rng.nextInt(3) != 0;
					BlockEdits.submit(level, b, owner);
				} else {
					plain(b);
				}
			}
			if (LAG_MS > 0 && rng.nextInt(3) == 0) {
				int[] c = anyChunk(rng);
				long ms = 1 + rng.nextInt((int) LAG_MS);
				lightTask(light, c[0], c[1], () -> {
					try {
						Thread.sleep(ms);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				});
			}
			if (rng.nextInt(5) == 0) {
				churn(rng);
			}
			if (POKE && rng.nextInt(7) == 0) {
				poke(rng);
			}
		}

		/** A chunk of the region or its ring, anywhere in it (the ring more often than its share). */
		int[] anyChunk(Random rng) {
			if (rng.nextInt(4) == 0) {
				// (the edge: the ring's inner row, and the region's outer row)
				int side = rng.nextInt(4), t = rng.nextInt(SIZE);
				return switch (side) {
					case 0 -> new int[] {BX - 1, BZ + t};
					case 1 -> new int[] {BX + SIZE, BZ + t};
					case 2 -> new int[] {BX + t, BZ - 1};
					default -> new int[] {BX + t, BZ + SIZE};
				};
			}
			return new int[] {BX + rng.nextInt(SIZE), BZ + rng.nextInt(SIZE)};
		}

		Blocks make(Random rng) {
			Blocks b = new Blocks();
			int[] c = anyChunk(rng);
			int x0 = c[0] * 16, z0 = c[1] * 16;
			switch (rng.nextInt(10)) {
				case 0, 1, 2 -> { // a floating blob with light blocks in it, high over the land (a section with none beside it)
					int y = 90 + rng.nextInt(190);
					int r = 2 + rng.nextInt(6);
					int bx = x0 + 4 + rng.nextInt(8), bz = z0 + 4 + rng.nextInt(8);
					for (int dx = -r; dx <= r; dx++) {
						for (int dz = -r; dz <= r; dz++) {
							if (dx * dx + dz * dz <= r * r) {
								b.run(bx + dx, bz + dz, y - 1 + rng.nextInt(2), y + 1 + rng.nextInt(3), "minecraft:stone");
							}
						}
					}
					for (int k = 1 + rng.nextInt(4); k > 0; k--) {
						int lx = bx + rng.nextInt(2 * r + 1) - r, lz = bz + rng.nextInt(2 * r + 1) - r;
						if ((lx - bx) * (lx - bx) + (lz - bz) * (lz - bz) <= r * r) {
							String l = LIGHTS[rng.nextInt(LIGHTS.length)];
							b.run(lx, lz, y, y, l);
							lights.add(new int[] {lx, y, lz});
						}
					}
				}
				case 3 -> { // a whole section filled, light blocks in it
					int sy = -4 + rng.nextInt(24);
					fillSection(b, rng, x0, z0, sy, "minecraft:stone", 1 + rng.nextInt(3));
				}
				case 4 -> { // a whole section emptied
					int sy = -4 + rng.nextInt(24);
					fillSection(b, rng, x0, z0, sy, "minecraft:air", 0);
				}
				case 5 -> { // a pit down to the world's bottom
					int r = 3 + rng.nextInt(8);
					int bx = x0 + 8, bz = z0 + 8;
					int top = -50 + rng.nextInt(120);
					for (int dx = -r; dx <= r; dx++) {
						for (int dz = -r; dz <= r; dz++) {
							if (dx * dx + dz * dz <= r * r) {
								b.run(bx + dx, bz + dz, minY, top, "minecraft:air");
							}
						}
					}
				}
				case 6, 7 -> { // light blocks put in, and taken away
					for (int k = 4 + rng.nextInt(24); k > 0; k--) {
						int x = x0 + rng.nextInt(16), z = z0 + rng.nextInt(16);
						int y = rng.nextBoolean() ? minY + 1 + rng.nextInt(8) : -60 + rng.nextInt(310);
						b.run(x, z, y, y, LIGHTS[rng.nextInt(LIGHTS.length)]);
						lights.add(new int[] {x, y, z});
					}
					for (int k = Math.min(lights.size(), rng.nextInt(20)); k > 0; k--) {
						int[] l = lights.remove(rng.nextInt(lights.size()));
						b.run(l[0], l[2], l[1], l[1], "minecraft:air");
					}
				}
				default -> { // a swap's worth: most of a few chunks' land turned over and islands laid in the air, all in one edit
					for (int i = 0; i < 3 + rng.nextInt(5); i++) {
						int[] cc = anyChunk(rng);
						int sx = cc[0] * 16, sz = cc[1] * 16;
						int y = -58 + rng.nextInt(60);
						String block = rng.nextBoolean() ? "minecraft:stone" : "minecraft:air";
						for (int x = 0; x < 16; x++) {
							for (int z = 0; z < 16; z++) {
								b.run(sx + x, sz + z, y, y + 6 + rng.nextInt(10), block);
							}
						}
						int iy = 120 + rng.nextInt(120);
						for (int x = 4; x < 12; x++) {
							for (int z = 4; z < 12; z++) {
								b.run(sx + x, sz + z, iy, iy + 2, "minecraft:stone");
							}
						}
						b.run(sx + 8, sz + 8, iy + 3, iy + 3, LIGHTS[rng.nextInt(LIGHTS.length)]);
						lights.add(new int[] {sx + 8, iy + 3, sz + 8});
					}
				}
			}
			return b;
		}

		void fillSection(Blocks b, Random rng, int x0, int z0, int sy, String block, int lit) {
			int y0 = sy * 16;
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					b.run(x0 + x, z0 + z, y0, y0 + 15, block);
				}
			}
			for (int k = 0; k < lit; k++) {
				int x = x0 + rng.nextInt(16), z = z0 + rng.nextInt(16), y = y0 + rng.nextInt(16);
				b.run(x, z, y, y, LIGHTS[rng.nextInt(LIGHTS.length)]);
				lights.add(new int[] {x, y, z});
			}
		}

		/** The same runs made by the game's own `setBlock` (what a mod without the edit engine does), on the server thread. */
		void plain(Blocks b) {
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			for (Blocks.Run r : b.runs) {
				BlockState st = parse(b.palette.get(r.block()));
				for (int y = Math.max(r.y(), minY + 1); y < r.y() + r.height() && y <= maxY; y++) {
					if (level.getChunkSource().getChunkNow(r.x() >> 4, r.z() >> 4) != null) {
						level.setBlock(pos.set(r.x(), y, r.z()), st, 2);
					}
				}
			}
		}

		BlockState parse(String s) {
			try {
				return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), s, false).blockState();
			} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
				throw new IllegalStateException(e);
			}
		}

		/** Chunks unloaded and loaded again: the ring's, and now and then one inside. */
		void churn(Random rng) {
			for (int i = 1 + rng.nextInt(3); i > 0; i--) {
				int[] c = anyChunk(rng);
				if (!CHURN_ALL && c[0] >= BX && c[0] < BX + SIZE && c[1] >= BZ && c[1] < BZ + SIZE) {
					continue;
				}
				long k = ChunkPos.pack(c[0], c[1]);
				ChunkPos p = new ChunkPos(c[0], c[1]);
				if (held.remove(k)) {
					level.getChunkSource().removeTicketWithRadius(TestTickets.LAND, p, 0);
				} else {
					held.add(k);
					level.getChunkSource().addTicketWithRadius(TestTickets.LAND, p, 0);
				}
				churned++;
			}
		}

		/** A plain `setBlock` of the game's into a section: a block put in an empty one and taken out, or the other way round. */
		void poke(Random rng) {
			int[] c = new int[] {BX + rng.nextInt(SIZE), BZ + rng.nextInt(SIZE)};
			if (level.getChunkSource().getChunkNow(c[0], c[1]) == null) {
				return;
			}
			BlockPos p = new BlockPos(c[0] * 16 + rng.nextInt(16), (-4 + rng.nextInt(24)) * 16 + rng.nextInt(16), c[1] * 16 + rng.nextInt(16));
			if (p.getY() <= minY) {
				return;
			}
			BlockState old = level.getBlockState(p);
			level.setBlock(p, old.isAir() ? net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
			if (rng.nextBoolean()) {
				level.setBlock(p, old, 2);
			}
			poked++;
		}
	}
}
