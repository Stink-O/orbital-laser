package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.world.BlockEdits;
import dev.orbital.world.LegacyForceloads;
import dev.orbital.world.TickLoad;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * [forceload] A strike's chunk loading never outlives it (docs/TESTING.md, "Force-loads and stopping"). Three runs, each its own
 * `-Porbital.test.forceload=MODE` (without it this test passes at once, so the laser suite is unchanged):
 *
 * - `save`: a player's own `/forceload` (one rectangle over the Downfall's land, one far off) and an old build's leftovers (a
 *   Downfall's `forceload add` boxes made vanilla forced chunks, as builds before 2026-12-04 made them) are put in; a Downfall and a
 *   Planet Killer are fired; 3 s in, the force-loaded chunks must be only the player's and the old ones, and the level's saved
 *   tickets (TicketStorage as the world writes it) none of the strikes'; the world is saved and the test ends with both strikes on,
 *   so the server stops mid-strike.
 * - `load` (the same world: `-Pkeepworld=1`): as the world loaded, the old Downfall's force-loads were let go (LegacyForceloads),
 *   the player's both kept, nothing of the strikes left loading or running.
 * - `slow`: every server tick made SLOW_MS longer (a sleep at its start: a server far behind, as a tester's Mac ran), a Downfall
 *   fired, the wheel's STOP sent at strike tick 100 as it arrives over the network (StopLatch.arrived, then its handler through the
 *   server's task queue as the loader runs it): the strike must be gone within 2 ticks, its tickets and edits with it. The mod's own
 *   tick work before the stop is printed (compare `-Porbital.tickload=off`), and the queued handler's own delay.
 */
public class ForceloadTests {
	private static final String MODE = System.getProperty("orbital.test.forceload", "");
	private static final int MAX = 2_000_000_000;
	private static final long SLOW_MS = Long.getLong("orbital.test.slowms", 150L);
	/** The strike tick STOP is pressed at (`-Porbital.test.stoptick`: 900 is the Downfall's crushing, its heaviest work). */
	private static final int STOP_TICK = Integer.getInteger("orbital.test.stoptick", 100);
	private static final String EXPECT = "orbital-forceload-test.txt";

	private static void say(String s) {
		System.out.println("[orbital-test] forceload: " + s);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void run(GameTestHelper h) {
		switch (MODE) {
			case "save" -> save(h);
			case "load" -> load(h);
			case "slow" -> slow(h);
			default -> h.succeed();
		}
	}

	// ---- the world's tickets ----

	/** The level's tickets as the world writes them (TicketStorage's own codec), by type. */
	private static Map<String, Integer> savedTickets(ServerLevel level) {
		Map<String, Integer> out = new TreeMap<>();
		TicketStorage ts = level.getDataStorage().get(TicketStorage.TYPE);
		if (ts == null) {
			return out;
		}
		Tag t = TicketStorage.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), ts).getOrThrow();
		if (t instanceof CompoundTag c && c.get("tickets") instanceof ListTag l) {
			for (Tag e : l) {
				if (e instanceof CompoundTag et) {
					out.merge(et.getStringOr("type", "?"), 1, Integer::sum);
				}
			}
		}
		return out;
	}

	private static LongOpenHashSet forcedNow(ServerLevel level) {
		return new LongOpenHashSet(level.getForceLoadedChunks());
	}

	private static LongOpenHashSet rectChunks(int x0, int z0, int x1, int z1) {
		LongOpenHashSet out = new LongOpenHashSet();
		for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
			for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
				out.add(ChunkPos.pack(cx, cz));
			}
		}
		return out;
	}

	private static int groundY(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
	}

	private static ServerPlayer fire(GameTestHelper h, String key, int tx, int tz) {
		ServerLevel level = h.getLevel();
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		int gy = groundY(level, tx, tz);
		p.setPos(tx - 150 + 0.5, groundY(level, tx - 150, tz) + 1.0, tz + 0.5);
		Settings.Player st = Settings.of(p.getUUID());
		st.laser = key;
		st.terrain = true;
		if (!Strike.start(p, new Vec3(tx + 0.5, gy, tz + 0.5), tx, gy - 1, tz, true)) {
			throw new IllegalStateException(key + ": Strike.start returned false");
		}
		say(key + " fired at " + tx + " " + tz);
		return p;
	}

	private static void command(MinecraftServer server, ServerLevel level, String c) {
		var src = server.createCommandSourceStack().withLevel(level).withSuppressedOutput()
				.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER);
		server.getCommands().performPrefixedCommand(src, c);
	}

	// ---- save: fire, save mid-strike, stop ----

	private static void save(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		MinecraftServer server = level.getServer();
		TickTimer.install();
		// (a player's own: one rectangle over the Downfall's land round its target, one far off)
		LongOpenHashSet player = rectChunks(0, 0, 47, 47);
		player.addAll(rectChunks(5000, 5000, 5100, 5100));
		command(server, level, "forceload add 0 0 47 47");
		command(server, level, "forceload add 5000 5000 5100 5100");
		// (an old build's: a Downfall at 20000 0 whose `forceload add` boxes were made forced chunks, as before 2026-12-04)
		LongOpenHashSet legacy = new LongOpenHashSet();
		List<Plan.Ev> old = dev.orbital.downfall.DfPlan.plan(Laser.byKey("downfall"), 20000, -61, 0, 20000.5, -60, 0.5, true, "minecraft:overworld", 37f,
				new double[] {19850.5, -60, 0.5}, 0);
		for (Plan.Ev e : old) {
			if (e.cmd() != null && e.cmd().startsWith("forceload add ")) {
				String[] t = e.cmd().split(" ");
				legacy.addAll(rectChunks(Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5])));
			}
		}
		for (long k : legacy) {
			level.getChunkSource().updateChunkForced(ChunkPos.unpack(k), true);
		}
		LongOpenHashSet before = forcedNow(level);
		say("force-loaded before: " + before.size() + " (the player's " + player.size() + ", the old Downfall's " + legacy.size() + ")");
		fire(h, "downfall", 0, 0);
		fire(h, "planetkiller", 3000, 0);
		int[] ticks = {0};
		boolean[] done = {false};
		TickTimer.everyTick(() -> {
			if (done[0] || ++ticks[0] < 60) {
				return;
			}
			done[0] = true;
			List<String> fails = new ArrayList<>();
			LongOpenHashSet now = forcedNow(level);
			Map<String, Integer> saved = savedTickets(level);
			say("3 s in: " + Strike.count() + " strikes on, holding " + Strike.heldChunks() + " chunks; force-loaded " + now.size() + "; the tickets the world would save: " + saved);
			if (!now.equals(before)) {
				fails.add("force-loaded chunks changed mid-strike: " + before.size() + " before, " + now.size() + " now");
			}
			for (String type : saved.keySet()) {
				if (type.startsWith("orbitallaser:")) {
					fails.add("a strike's ticket would be saved: " + type + " x" + saved.get(type));
				}
			}
			if (saved.getOrDefault("minecraft:forced", 0) != before.size()) {
				fails.add("saved forced tickets " + saved.getOrDefault("minecraft:forced", 0) + ", not " + before.size());
			}
			if (Strike.count() != 2 || Strike.heldChunks() == 0) {
				fails.add("the strikes are not on and holding land: " + Strike.count() + " on, " + Strike.heldChunks() + " held");
			}
			try {
				StringBuilder b = new StringBuilder();
				for (long k : player) {
					b.append("player ").append(k).append('\n');
				}
				for (long k : legacy) {
					b.append("legacy ").append(k).append('\n');
				}
				// (and what the game test itself had force-loaded, round its structure)
				for (long k : before) {
					if (!player.contains(k) && !legacy.contains(k)) {
						b.append("pre ").append(k).append('\n');
					}
				}
				Files.writeString(server.getWorldPath(LevelResource.ROOT).resolve(EXPECT), b);
			} catch (java.io.IOException ex) {
				fails.add("could not write " + EXPECT + ": " + ex);
			}
			// (saved mid-strike, both strikes on; the test ends here, and the server stops with them on)
			server.saveEverything(false, true, true);
			say("saved mid-strike; the server stops with " + Strike.count() + " strikes on");
			if (fails.isEmpty()) {
				h.succeed();
			} else {
				h.fail(String.join("; ", fails));
			}
		});
	}

	// ---- load: the same world opened again ----

	private static void load(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		MinecraftServer server = level.getServer();
		List<String> fails = new ArrayList<>();
		LongOpenHashSet legacySet = new LongOpenHashSet();
		LongOpenHashSet player = new LongOpenHashSet();
		LongOpenHashSet pre = new LongOpenHashSet();
		try {
			for (String line : Files.readAllLines(server.getWorldPath(LevelResource.ROOT).resolve(EXPECT))) {
				String[] w = line.split(" ");
				if (w[0].equals("legacy")) {
					legacySet.add(Long.parseLong(w[1]));
				} else if (w[0].equals("pre")) {
					pre.add(Long.parseLong(w[1]));
				} else if (w[0].equals("player")) {
					player.add(Long.parseLong(w[1]));
				}
			}
		} catch (java.io.IOException ex) {
			h.fail("no " + EXPECT + " in the world: run -Porbital.test.forceload=save first, then this with -Pkeepworld=1");
			return;
		}
		int legacy = legacySet.size();
		int[] res = LegacyForceloads.RESULTS.getOrDefault("minecraft:overworld", new int[] {-1, -1});
		LongOpenHashSet now = forcedNow(level);
		Map<String, Integer> saved = savedTickets(level);
		say("as the world loaded, LegacyForceloads let go of " + res[0] + " and kept " + res[1] + " (the old Downfall's were " + legacy + ", the player's "
				+ player.size() + "); force-loaded now " + now.size() + "; strikes on " + Strike.count() + ", chunks held " + Strike.heldChunks() + "; tickets saved: " + saved);
		LongOpenHashSet lost = new LongOpenHashSet(player);
		lost.removeAll(now);
		LongOpenHashSet oldLeft = new LongOpenHashSet(now);
		oldLeft.retainAll(legacySet);
		LongOpenHashSet others = new LongOpenHashSet(now);
		others.removeAll(player);
		others.removeAll(legacySet);
		others.removeAll(pre);
		// (the game test's own structure this run forces the chunks round it)
		var o = h.absolutePos(net.minecraft.core.BlockPos.ZERO);
		others.removeIf(k -> Math.abs(ChunkPos.getX(k) - (o.getX() >> 4)) <= 3 && Math.abs(ChunkPos.getZ(k) - (o.getZ() >> 4)) <= 3);
		// (the old Downfall's few small spots where its pieces land, apart from its band, are not told from a player's: left, as
		// LegacyForceloads says; the game test's own structures force a chunk or two of their own each run)
		say("force-loaded now: the player's " + (player.size() - lost.size()) + " of " + player.size() + ", the old Downfall's " + oldLeft.size() + " of " + legacy
				+ " (its small spots), others " + others.size());
		if (!lost.isEmpty()) {
			fails.add(lost.size() + " of the player's force-loads gone");
		}
		if (legacy == 0 || oldLeft.size() > legacy * 0.1) {
			fails.add(oldLeft.size() + " of the old Downfall's " + legacy + " force-loads left");
		}
		if (!others.isEmpty()) {
			fails.add(others.size() + " other chunks force-loaded");
		}
		if (Strike.count() != 0 || Strike.heldChunks() != 0) {
			fails.add("a strike from before is still on: " + Strike.count() + " on, " + Strike.heldChunks() + " held");
		}
		if (BlockEdits.waiting() != 0) {
			fails.add(BlockEdits.waiting() + " block edits waiting from before");
		}
		for (String type : saved.keySet()) {
			if (type.startsWith("orbitallaser:")) {
				fails.add("a strike's ticket came back: " + type);
			}
		}
		if (fails.isEmpty()) {
			h.succeed();
		} else {
			h.fail(String.join("; ", fails));
		}
	}

	// ---- slow: a server far behind, STOP pressed ----

	private static volatile boolean slowOn;

	private static void slow(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		MinecraftServer server = level.getServer();
		TickTimer.install();
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			if (slowOn) {
				try {
					Thread.sleep(SLOW_MS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		});
		slowOn = true;
		ServerPlayer p = fire(h, "downfall", 0, 0);
		LongOpenHashSet forcedBefore = forcedNow(level);
		int[] ticks = {0};
		int[] asked = {-1}, gone = {-1}, queued = {-1};
		long[] askedNs = {0};
		List<Double> ours = new ArrayList<>(), share = new ArrayList<>(), tickMs = new ArrayList<>();
		TickTimer.sink = ms -> {
			if (asked[0] < 0 && ticks[0] > 20) {
				tickMs.add(ms);
				ours.add((double) TickLoad.lastMs());
				share.add((double) TickLoad.share());
			}
		};
		boolean[] done = {false};
		TickTimer.everyTick(() -> {
			if (done[0]) {
				return;
			}
			ticks[0]++;
			if (ticks[0] == STOP_TICK) {
				asked[0] = server.getTickCount();
				askedNs[0] = System.nanoTime();
				say("STOP at strike tick " + STOP_TICK + " (server tick " + asked[0] + "), " + BlockEdits.waiting() + " edits waiting, " + Strike.heldChunks() + " chunks held");
				// (as it arrives over the network, then its handler through the task queue, as the loader runs it)
				dev.orbital.StopLatch.arrived(p);
				server.execute(() -> {
					queued[0] = server.getTickCount();
					dev.orbital.StopLatch.handled(p);
				});
				return;
			}
			if (asked[0] >= 0 && gone[0] < 0 && Strike.count() == 0) {
				gone[0] = server.getTickCount();
				say("strike gone at server tick " + gone[0] + " (" + (gone[0] - asked[0]) + " ticks, " + (System.nanoTime() - askedNs[0]) / 1_000_000 + " ms after the STOP), "
						+ BlockEdits.waiting() + " edits waiting, " + Strike.heldChunks() + " chunks held");
			}
			if (asked[0] >= 0 && (queued[0] >= 0 || server.getTickCount() - asked[0] > 40) && (gone[0] >= 0 || server.getTickCount() - asked[0] > 40)) {
				done[0] = true;
				slowOn = false;
				double sum = 0, sumT = 0, minShare = 1;
				for (int i = 0; i < ours.size(); i++) {
					sum += ours.get(i);
					sumT += tickMs.get(i);
					minShare = Math.min(minShare, share.get(i));
				}
				int n = Math.max(1, ours.size());
				List<Double> sorted = new ArrayList<>(ours);
				java.util.Collections.sort(sorted);
				java.util.function.DoubleFunction<Double> q = f -> sorted.isEmpty() ? 0.0 : sorted.get(Math.min(sorted.size() - 1, (int) (f * sorted.size())));
				int over = 0;
				for (double v : ours) {
					over += v > 20 ? 1 : 0;
				}
				say(String.format(java.util.Locale.ROOT, "before the STOP (%d ticks, %d ms sleep each): server tick mean %.1f ms; the mod's own work a tick mean %.1f ms, p50 %.1f, p95 %.1f, p99 %.1f, max %.1f ms, %d ticks over 20 ms; its caps' share down to %.2f (tickload %s)",
						ours.size(), SLOW_MS, sumT / n, sum / n, q.apply(0.5), q.apply(0.95), q.apply(0.99), sorted.isEmpty() ? 0 : sorted.get(sorted.size() - 1), over, minShare,
						System.getProperty("orbital.tickload", "on")));
				say("the queued handler ran at server tick " + queued[0] + " (" + (queued[0] < 0 ? "never" : (queued[0] - asked[0]) + " ticks after the STOP") + ")");
				List<String> fails = new ArrayList<>();
				int limit = "off".equals(System.getProperty("orbital.stop.early")) ? 99 : 2;
				if (gone[0] < 0 || gone[0] - asked[0] > limit) {
					fails.add("the strike was not gone within " + limit + " ticks of the STOP: " + (gone[0] < 0 ? "never" : (gone[0] - asked[0]) + " ticks"));
				}
				// ([stop pacing] what it held is let go FORCE_A_TICK chunks a tick after the stop: held still, but by no strike on)
				if (Strike.holdsNotReleasing() != 0) {
					fails.add(Strike.holdsNotReleasing() + " holds still kept after the stop (" + Strike.heldChunks() + " chunks held, " + Strike.releasingChunks() + " being let go)");
				}
				if (!forcedNow(level).equals(forcedBefore)) {
					fails.add("force-loaded chunks changed");
				}
				if (fails.isEmpty()) {
					h.succeed();
				} else {
					h.fail(String.join("; ", fails));
				}
			}
		});
	}
}
