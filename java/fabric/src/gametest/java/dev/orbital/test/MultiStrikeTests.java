package dev.orbital.test;

import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.world.BlockEdits;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * [server at scale] Several heavy strikes at once, and fire / stop / re-fire in their first seconds (docs/TESTING.md, "Many strikes
 * at once"). The Java tests otherwise play strictly one strike at a time (OrbitalGameTests' gate); the Rust had
 * `stress::thousands_of_strikes`. One run each `-Porbital.test.multi=MODE` (without it the test passes at once, so the laser suite is
 * unchanged):
 *
 * - `refire`: a fixed sequence of fires and stops in the first seconds (a stop one tick after the fire, a player's own stop while
 *   another's strike plays on, the same laser fired again in the tick it was stopped, all four at once stopped at 3 s...). After every
 *   stop that leaves nothing playing, no strike's ticket may be held two ticks later; at the end nothing is left.
 * - `heavy`: the lasers of `-Porbital.test.multi.lasers` (default the Supervolcano, the Planet Killer, the Nuke and the Meteor Storm)
 *   fired in the same tick, each on its own far land that nothing has loaded (the land is generated as their force-loads ask for it),
 *   the Nuke's firer 1,000 blocks off; run to their ends and every edit in, then 10 s more.
 * - `all`: `refire`, then `heavy`.
 *
 * Measured over the run (written to build/tests/multi-MODE.md and ticks-multi-MODE.csv, and printed): the server tick's p50/p95/p99/max
 * (`-Prealtime=1`: 50 ms ticks, as a real server's, else sprinting), full collections and their time (the collector's own count), the
 * heap's peak after a collection, the peak of the chunks the strikes hold tickets on (Strike.heldChunks: every kind, so a chunk both
 * loaded and simulated counts twice) and of the level's loaded chunks; and the leftovers: strikes, held chunks, waiting edits,
 * force-loaded chunks against before, falling blocks, failed strike commands and failing log lines. Meant for a small server:
 * `-Pgamejvm="-Xmx2G -XX:+UseG1GC -XX:ActiveProcessorCount=8"`.
 */
public class MultiStrikeTests {
	private static final String MODE = System.getProperty("orbital.test.multi", "");
	private static final String LASERS = System.getProperty("orbital.test.multi.lasers", "supervolcano,planetkiller,nuke,meteor");
	private static final boolean REALTIME = System.getProperty("orbital.test.realtime") != null;
	private static final int MAX = 2_000_000_000;
	/** Each laser's land well apart from the others' and from the laser suite's (x = 4,000 x (order + 1)). */
	private static final int BASE_X = 400_000, SPACING = 8_000;
	/** How long the heavy run may take, wall time, before it is called stuck. */
	private static final double HEAVY_WALL_S = 1800;

	private static void say(String s) {
		System.out.println("[orbital-test] multi: " + s);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void run(GameTestHelper h) {
		if (MODE.isEmpty()) {
			h.succeed();
			return;
		}
		new Run(h).start();
	}

	/** One laser's far spot: its land (not loaded), where its strike is aimed, and its firer. */
	private static final class Spot {
		final String key;
		final int cx, cz;
		final TestLand.Region region;
		final double fireDx;
		ServerPlayer player;

		Spot(String key, int i, double fireDx) {
			this.key = key;
			this.cx = BASE_X + SPACING * i;
			this.cz = 0;
			Spec sp = OrbitalGameTests.SPECS.stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow();
			this.region = new TestLand.Region(cx, cz, cx + sp.x0(), cz + sp.z0(), cx + sp.x1(), cz + sp.z1(), 700 + i * 31);
			this.fireDx = fireDx;
		}
	}

	private enum Kind { FIRE, STOP_ALL, STOP_OF, EXPECT_NONE }

	private record Step(int at, Kind kind, String key) {}

	private static final class Run {
		final GameTestHelper h;
		final ServerLevel level;
		final MinecraftServer server;
		final Map<String, Spot> spots = new LinkedHashMap<>();
		final List<String> fails = new ArrayList<>();
		final LogCapture logs = LogCapture.install();
		final List<Double> tickMs = new ArrayList<>();
		final List<int[]> held = new ArrayList<>();
		final boolean doRefire = MODE.equals("refire") || MODE.equals("all");
		final boolean doHeavy = MODE.equals("heavy") || MODE.equals("all");
		String phase = "";
		int tick;
		long wall0;
		int cmdFailBefore;
		LongOpenHashSet forcedBefore;
		// the collector
		long fullBefore, fullMsBefore, gcBefore, gcMsBefore;
		long peakAfterGc;
		long peakUsed;
		int peakHeld, peakLoaded, peakStrikes, peakWeight;
		/** What the weight cap said to one more Nuke with all of them on (heavy). */
		String capSaid = "-";
		// refire
		List<Step> steps;
		int stepAt;
		int refireChecks, refireBad;
		// heavy
		int heavyStart = -1, heavyEnd = -1, settle;
		int fired;
		final StringBuilder out = new StringBuilder();

		Run(GameTestHelper h) {
			this.h = h;
			this.level = h.getLevel();
			this.server = level.getServer();
		}

		void start() {
			TickTimer.install();
			dev.orbital.supervolcano.VolcanoPlan.ventShift = false;
			String[] keys = LASERS.split(",");
			for (int i = 0; i < keys.length; i++) {
				String k = keys[i].trim();
				// (the Nuke's firer 1,000 blocks off, the far terrain's distance; every other 150, as the laser suite's)
				Spot s = new Spot(k, i, k.equals("nuke") ? -1000 : -150);
				spots.put(k, s);
				TestLand.REGIONS.add(s.region);
			}
			forcedBefore = new LongOpenHashSet(level.getForceLoadedChunks());
			cmdFailBefore = Strike.failedCommands();
			logs.begin();
			steps = doRefire ? refireSteps() : List.of();
			gcMark();
			wall0 = System.nanoTime();
			say("mode " + MODE + ", lasers " + spots.keySet() + ", heap max " + Runtime.getRuntime().maxMemory() / 1048576 + " MB, "
					+ Runtime.getRuntime().availableProcessors() + " processors, " + (REALTIME ? "50 ms ticks" : "sprinting") + "; force-loaded before " + forcedBefore.size());
			if (!REALTIME) {
				server.tickRateManager().requestGameToSprint(Integer.MAX_VALUE / 4);
			}
			TickTimer.sink = ms -> {
				if (REALTIME && ms < 50) {
					try {
						Thread.sleep((long) (50 - ms));
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
				if (tick > 1) {
					tickMs.add(ms);
				}
			};
			phase = doRefire ? "refire" : "heavy";
			TickTimer.everyTick(this::step);
		}

		/**
		 * The fire / stop / re-fire sequence (strike ticks from its start). Every stop comes in the first seconds of what it stops, where
		 * the land's tickets are still being made and the first stages and reads are in flight.
		 */
		List<Step> refireSteps() {
			List<Step> s = new ArrayList<>();
			String[] k = spots.keySet().toArray(new String[0]);
			String a = k[0], b = k[Math.min(1, k.length - 1)], c = k[Math.min(2, k.length - 1)], d = k[Math.min(3, k.length - 1)];
			int t = 5;
			// (1) two fired, stopped the next tick
			s.add(new Step(t, Kind.FIRE, c));
			s.add(new Step(t, Kind.FIRE, b));
			s.add(new Step(t + 1, Kind.STOP_ALL, null));
			s.add(new Step(t + 3, Kind.EXPECT_NONE, null));
			t += 10;
			// (2) one stopped 3 ticks in, then fired again in the tick it was stopped, and that stopped 20 ticks in
			s.add(new Step(t, Kind.FIRE, a));
			s.add(new Step(t + 3, Kind.STOP_ALL, null));
			s.add(new Step(t + 3, Kind.FIRE, a));
			s.add(new Step(t + 23, Kind.STOP_ALL, null));
			s.add(new Step(t + 25, Kind.EXPECT_NONE, null));
			t += 35;
			// (3) a player's own stop while another's strike plays on, then the rest stopped
			s.add(new Step(t, Kind.FIRE, d));
			s.add(new Step(t, Kind.FIRE, c));
			s.add(new Step(t + 10, Kind.STOP_OF, d));
			s.add(new Step(t + 15, Kind.FIRE, d));
			s.add(new Step(t + 40, Kind.STOP_ALL, null));
			s.add(new Step(t + 42, Kind.EXPECT_NONE, null));
			t += 50;
			// (4) all of them at once, stopped at 3 s (the land's tickets in, the first reads and stages under way)
			for (String x : k) {
				s.add(new Step(t, Kind.FIRE, x));
			}
			s.add(new Step(t + 60, Kind.STOP_ALL, null));
			s.add(new Step(t + 62, Kind.EXPECT_NONE, null));
			t += 70;
			// (5) one stopped at 5 s, fired again the same tick and stopped at 1 s
			s.add(new Step(t, Kind.FIRE, b));
			s.add(new Step(t + 100, Kind.STOP_ALL, null));
			s.add(new Step(t + 100, Kind.FIRE, b));
			s.add(new Step(t + 120, Kind.STOP_ALL, null));
			s.add(new Step(t + 122, Kind.EXPECT_NONE, null));
			t += 130;
			// (6) each fired a tick after the last, all stopped two ticks after the last
			for (int i = 0; i < k.length; i++) {
				s.add(new Step(t + i, Kind.FIRE, k[i]));
			}
			s.add(new Step(t + k.length + 1, Kind.STOP_ALL, null));
			s.add(new Step(t + k.length + 3, Kind.EXPECT_NONE, null));
			return s;
		}

		void step() {
			if (phase.equals("done")) {
				return;
			}
			try {
				tick++;
				sample();
				switch (phase) {
					case "refire" -> refire();
					case "drain" -> drain();
					case "heavy" -> heavy();
					case "settle" -> settle();
					default -> {}
				}
			} catch (Throwable t) {
				t.printStackTrace();
				fails.add("the test itself threw: " + t);
				end();
			}
		}

		void refire() {
			while (stepAt < steps.size() && steps.get(stepAt).at() <= tick) {
				Step s = steps.get(stepAt++);
				switch (s.kind()) {
					case FIRE -> fire(spots.get(s.key()));
					case STOP_ALL -> Strike.stopAll(server);
					case STOP_OF -> Strike.stopOf(server, spots.get(s.key()).player);
					case EXPECT_NONE -> {
						refireChecks++;
						// ([stop pacing] what the stopped strikes held is let go FORCE_A_TICK chunks a tick: held still, but by none on)
						if (Strike.count() != 0 || Strike.holdsNotReleasing() != 0) {
							refireBad++;
							fails.add("refire: 2 ticks after a stop at tick " + (s.at() - 2) + ": " + Strike.count() + " strikes on, " + Strike.holdsNotReleasing() + " holds kept ("
									+ Strike.heldChunks() + " chunks held, " + Strike.releasingChunks() + " being let go)");
						}
					}
				}
			}
			if (stepAt >= steps.size()) {
				say(String.format(Locale.ROOT, "refire: %d fires and stops played over %d ticks; %d checks after a stop, %d with something left; draining the edits", fired, tick, refireChecks, refireBad));
				phase = "drain";
				settle = 0;
			}
		}

		/** After the refire sequence: the edits that must go in whatever happens (part-made ones) finish. */
		void drain() {
			settle++;
			if ((BlockEdits.waiting() == 0 && settle >= 40) || settle > 2400) {
				if (BlockEdits.waiting() != 0) {
					fails.add("refire: " + BlockEdits.waiting() + " block edits still waiting 120 s after the last stop");
				}
				if (doHeavy) {
					phase = "heavy";
				} else {
					phase = "settle";
					settle = 0;
				}
			}
		}

		void heavy() {
			if (heavyStart < 0) {
				heavyStart = tick;
				for (Spot s : spots.values()) {
					fire(s);
				}
				say("heavy: " + spots.keySet() + " fired at tick " + tick + ", weighing " + Strike.weightInUse() + " chunks (strikes.max_weight " + dev.orbital.ServerRules.maxWeight() + ")");
				// (the fires above go straight to Strike.start; a player's next fire asks the caps first, as the designator does)
				ServerPlayer next = h.makeMockServerPlayerInLevel();
				Settings.of(next.getUUID()).laser = "nuke";
				Settings.of(next.getUUID()).terrain = true;
				String no = dev.orbital.ServerRules.capRefusal(next);
				capSaid = no == null ? "allowed" : no;
				say("heavy: one more Nuke now: " + capSaid);
				return;
			}
			if (Strike.count() == 0 && BlockEdits.waiting() == 0) {
				heavyEnd = tick;
				say(String.format(Locale.ROOT, "heavy: every strike over and its edits in at tick %d (%.1f s of strike)", tick, (tick - heavyStart) / 20.0));
				phase = "settle";
				settle = 0;
			} else if ((System.nanoTime() - wall0) / 1e9 > HEAVY_WALL_S) {
				fails.add("heavy: not over after " + HEAVY_WALL_S + " s of wall time: " + Strike.count() + " strikes on, " + BlockEdits.waiting() + " edits waiting");
				Strike.stopAll(server);
				phase = "settle";
				settle = 0;
			}
		}

		/** 10 s more for falling blocks to land and the strikes' last work to show, then the leftovers. */
		void settle() {
			if (++settle >= 200) {
				end();
			}
		}

		void fire(Spot s) {
			int gy = TestLand.groundTop(s.region, s.cx, s.cz);
			if (s.player == null || s.player.isRemoved()) {
				s.player = h.makeMockServerPlayerInLevel();
			}
			double px = s.cx + s.fireDx + 0.5, pz = s.cz + 0.5;
			int pg = s.region.has((int) Math.floor(px), (int) Math.floor(pz)) ? TestLand.groundTop(s.region, (int) Math.floor(px), (int) Math.floor(pz)) : 100;
			s.player.setPos(px, pg + 1.0, pz);
			Settings.Player st = Settings.of(s.player.getUUID());
			st.laser = s.key;
			st.terrain = true;
			if (!Strike.start(s.player, new Vec3(s.cx + 0.5, gy, s.cz + 0.5), s.cx, gy - 1, s.cz, true)) {
				fails.add(s.key + ": Strike.start returned false");
				return;
			}
			fired++;
		}

		void gcMark() {
			long[] g = gc();
			fullBefore = g[0];
			fullMsBefore = g[1];
			gcBefore = g[2];
			gcMsBefore = g[3];
		}

		/** {full collections, their ms, every collection, their ms} so far. */
		static long[] gc() {
			long[] r = new long[4];
			for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) {
				long n = Math.max(0, b.getCollectionCount()), ms = Math.max(0, b.getCollectionTime());
				String name = b.getName();
				// (G1's full collections; the concurrent cycle's bean counts its pauses only, not whole collections)
				if (name.contains("Old Generation") || name.contains("MarkSweep") || name.contains("Full")) {
					r[0] += n;
					r[1] += ms;
				}
				r[2] += n;
				r[3] += ms;
			}
			return r;
		}

		void sample() {
			for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
				MemoryUsage u = p.getCollectionUsage();
				if (u != null && p.getName().contains("Old Gen")) {
					peakAfterGc = Math.max(peakAfterGc, u.getUsed());
				}
			}
			Runtime rt = Runtime.getRuntime();
			peakUsed = Math.max(peakUsed, rt.totalMemory() - rt.freeMemory());
			int hc = Strike.heldChunks();
			int lc = level.getChunkSource().getLoadedChunksCount();
			peakHeld = Math.max(peakHeld, hc);
			peakLoaded = Math.max(peakLoaded, lc);
			peakStrikes = Math.max(peakStrikes, Strike.count());
			peakWeight = Math.max(peakWeight, Strike.weightInUse());
			held.add(new int[] {hc, lc, Strike.count(), BlockEdits.waiting()});
		}

		void end() {
			phase = "done";
			TickTimer.sink = null;
			server.tickRateManager().stopSprinting();
			List<LogCapture.Line> lines = logs.end();
			long[] g = gc();
			double wall = (System.nanoTime() - wall0) / 1e9;
			int falling = 0;
			for (Entity e : level.getAllEntities()) {
				if (e.getType() == net.minecraft.world.entity.EntityTypes.FALLING_BLOCK) {
					falling++;
				}
			}
			LongOpenHashSet forcedNow = new LongOpenHashSet(level.getForceLoadedChunks());
			int cmdFails = Strike.failedCommands() - cmdFailBefore;
			int bad = 0;
			Map<String, Integer> kinds = new HashMap<>();
			for (LogCapture.Line l : lines) {
				String m = l.message();
				if (l.level().equals("ERROR") || l.level().equals("FATAL") || m.contains("strike command failed") || m.contains("Serialization errors")
						|| m.contains("took too long") || m.contains("Exception") || !l.thrown().isEmpty()) {
					bad++;
					kinds.merge(l.level() + " " + l.logger() + ": " + (m.length() > 140 ? m.substring(0, 140) : m), 1, Integer::sum);
				}
			}
			double[] s = tickMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
			int over50 = 0, over100 = 0, over1000 = 0;
			double sum = 0;
			for (double v : s) {
				sum += v;
				over50 += v > 50 ? 1 : 0;
				over100 += v > 100 ? 1 : 0;
				over1000 += v > 1000 ? 1 : 0;
			}
			String line = String.format(Locale.ROOT,
					"RESULT mode=%s lasers=%s heap=%dMB cpus=%d %s | %d strikes fired, %d at most at once | %d ticks in %.0f s: mean %.1f p50 %.1f p95 %.1f p99 %.1f max %.0f ms, "
							+ "%d over 50 ms, %d over 100 ms, %d over 1 s | full GCs %d (%d ms), all collections %d (%d ms) | heap peak after a collection %d MB, peak used %d MB "
							+ "| chunks held by strikes, peak %d; loaded, peak %d | leftovers: strikes %d, held chunks %d, edits waiting %d, force-loaded %d (before %d), falling blocks %d, "
							+ "failed commands %d, failing log lines %d | weight peak %d (cap %d), one more Nuke: %s | worker pool held %d times, %d ms (cap %d threads)",
					MODE, LASERS, Runtime.getRuntime().maxMemory() / 1048576, Runtime.getRuntime().availableProcessors(), REALTIME ? "realtime" : "sprint", fired, peakStrikes,
					s.length, wall, s.length == 0 ? 0 : sum / s.length, q(s, 0.5), q(s, 0.95), q(s, 0.99), s.length == 0 ? 0 : s[s.length - 1], over50, over100, over1000,
					g[0] - fullBefore, g[1] - fullMsBefore, g[2] - gcBefore, g[3] - gcMsBefore, peakAfterGc / 1048576, peakUsed / 1048576, peakHeld, peakLoaded,
					Strike.count(), Strike.heldChunks(), BlockEdits.waiting(), forcedNow.size(), forcedBefore.size(), falling, cmdFails, bad, peakWeight,
					dev.orbital.ServerRules.maxWeight(), capSaid, dev.orbital.world.WorkerCap.holds(), dev.orbital.world.WorkerCap.heldMs(), dev.orbital.world.WorkerCap.capThreads());
			say(line);
			out.append("# Many strikes at once: ").append(MODE).append("\n\n").append(line).append("\n\n");
			if (Strike.count() != 0 || Strike.heldChunks() != 0) {
				fails.add("left on: " + Strike.count() + " strikes, " + Strike.heldChunks() + " chunks held");
			}
			if (BlockEdits.waiting() != 0) {
				fails.add(BlockEdits.waiting() + " block edits waiting at the end");
			}
			if (!forcedNow.equals(forcedBefore)) {
				fails.add("force-loaded chunks changed: " + forcedBefore.size() + " before, " + forcedNow.size() + " after");
			}
			if (cmdFails > 0) {
				fails.add(cmdFails + " strike commands threw");
			}
			// (a strike's land let go early must never leave a command still due without its chunks)
			if (Strike.lostAfterRelease() > 0) {
				fails.add(Strike.lostAfterRelease() + " strike commands left out for want of land let go early");
			}
			if (bad > 0) {
				fails.add(bad + " failing log lines");
				for (var e : kinds.entrySet()) {
					out.append("- ").append(e.getValue()).append(" x `").append(e.getKey().replace('`', '\'')).append("`\n");
				}
			}
			// (falling blocks left are reported, not failed: the laser suite's own check holds that, strike by strike)
			if (heavyStart >= 0 && heavyEnd < 0) {
				fails.add("heavy: the strikes did not finish");
			}
			out.append("\nFailures: ").append(fails.isEmpty() ? "none" : String.join("; ", fails)).append('\n');
			try {
				Files.createDirectories(Report.dir());
				Files.writeString(Report.dir().resolve("multi-" + MODE + ".md"), out);
				StringBuilder t = new StringBuilder("tick,ms,held,loaded,strikes,edits\n");
				for (int i = 0; i < held.size(); i++) {
					int[] x = held.get(i);
					t.append(i).append(',').append(i < tickMs.size() ? String.format(Locale.ROOT, "%.2f", tickMs.get(i)) : "").append(',').append(x[0]).append(',').append(x[1])
							.append(',').append(x[2]).append(',').append(x[3]).append('\n');
				}
				Files.writeString(Report.dir().resolve("ticks-multi-" + MODE + ".csv"), t);
			} catch (java.io.IOException e) {
				System.err.println("could not write the multi report: " + e);
			}
			if (fails.isEmpty()) {
				say("PASSED");
				h.succeed();
			} else {
				say("FAILED: " + String.join("; ", fails));
				h.fail(String.join("; ", fails));
			}
		}

		static double q(double[] s, double f) {
			return s.length == 0 ? 0 : s[Math.min(s.length - 1, (int) (f * s.length))];
		}
	}
}
