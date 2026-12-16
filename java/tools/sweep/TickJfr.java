// TickJfr.java: what the server thread spent its long ticks on, from a flight recording with the server's tick events
// (world/TickJfr: orbital.Tick, one per whole tick) and the strike's announcement (client/Prof's orbital.Mark, time 0). Take the
// recording with perf-driver.sh JFR=SECONDS (better with playtest.sh jvm="-XX:FlightRecorderOptions:stackdepth=256", so the
// server's deep stacks are not cut short). Run with the JDK's source launcher:
//   java tools/sweep/TickJfr.java [--over MS] [--from S] [--to S] [--top N] [--under METHOD]... [--ticks] build/playtest/RUN/LASER.jfr ...
// For each recording: the ticks between --from and --to s of the strike's clock (default 0 to 80) and those over --over ms
// (default 50); then the server thread's Java samples in those long ticks, against those in the window's other ticks and those
// between ticks (the chunk tasks the server runs while it waits): by part of the game (PARTS: a sample counts towards every part
// whose method is on its stack), by method (inclusive: each method once a sample), and by leaf method. --under Class.method
// (repeatable) also gives what that method's samples went into, by the methods it called directly. --ticks lists every long
// tick with its biggest parts.
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import jdk.jfr.consumer.*;

public class TickJfr {
	record Tick(long s, long e) {
		double ms() { return (e - s) / 1e6; }
	}

	record Sample(long t, List<String> frames, boolean truncated) {}

	static final String[][] PARTS = {
		{"mod: Strike.tickAll", "Strike.tickAll"},
		{"  plan commands (Strike.run)", "Strike.run"},
		{"  spare commands", "Strike.spare"},
		{"  block edits", "BlockEdits.tick"},
		{"  debris", "Debris.step"},
		{"  column reads", "Columns.tick"},
		{"  fill command", "FillCommand.fillBlocks"},
		{"  kill command", "KillCommand.kill"},
		{"  entity selector", "EntitySelector.findEntities"},
		{"vanilla: chunks sim", "ServerChunkCache.tickChunks"},
		{"  block/fluid ticks", "LevelTicks.tick"},
		{"  random ticks", "ServerLevel.tickChunk"},
		{"  spawning", "NaturalSpawner.spawnForChunk"},
		{"entities", "EntityTickList.forEach"},
		{"  falling blocks", "FallingBlockEntity.tick"},
		{"  items", "ItemEntity.tick"},
		{"  mobs", "Mob.tick"},
		{"  entity move", "Entity.move"},
		{"block updates (neighbours)", "CollectingNeighborUpdater.runUpdates"},
		{"shape updates", "BlockBehaviour$BlockStateBase.updateShape"},
		{"fluids", "FlowingFluid.tick"},
		{"falling sand placed", "FallingBlock.tick"},
		{"light engine", "LightEngine"},
		{"chunk map tick", "ChunkMap.tick"},
		{"tickets", "DistanceManager.runAllUpdates"},
		{"broadcast changes", "ChunkHolder.broadcastChanges"},
		{"chunk sends", "PlayerChunkSender.sendNextChunks"},
		{"saving", "ChunkMap.saveAllChunks"},
		{"setBlock", "Level.setBlock"},
		{"chunk tasks (between ticks)", "BlockableEventLoop.pollTask"},
		{"gen/load", "ChunkMap.scheduleChunkLoad"},
		{"entity tracking", "ChunkMap$TrackedEntity"},
		{"entity sections", "PersistentEntitySectionManager"},
		{"block entities", "Level.tickBlockEntities"},
		{"POI", "PoiManager"},
	};

	static long ns(Instant i) {
		return i.getEpochSecond() * 1_000_000_000L + i.getNano();
	}

	static String name(RecordedFrame f) {
		RecordedMethod m = f.getMethod();
		String c = m.getType().getName();
		return c.substring(c.lastIndexOf('.') + 1) + "." + m.getName();
	}

	public static void main(String[] args) throws Exception {
		double over = 50, from = 0, to = 80;
		int top = 40;
		boolean listTicks = false;
		List<String> unders = new ArrayList<>();
		List<Path> files = new ArrayList<>();
		for (int i = 0; i < args.length; i++) {
			switch (args[i]) {
				case "--over" -> over = Double.parseDouble(args[++i]);
				case "--from" -> from = Double.parseDouble(args[++i]);
				case "--to" -> to = Double.parseDouble(args[++i]);
				case "--top" -> top = Integer.parseInt(args[++i]);
				case "--under" -> unders.add(args[++i]);
				case "--ticks" -> listTicks = true;
				default -> files.add(Path.of(args[i]));
			}
		}
		for (Path p : files) {
			run(p, over, from, to, top, unders, listTicks);
		}
	}

	static void run(Path p, double over, double from, double to, int top, List<String> unders, boolean listTicks) throws Exception {
		List<Tick> ticks = new ArrayList<>();
		List<Sample> samples = new ArrayList<>();
		long t0 = 0;
		String what = "";
		try (RecordingFile rf = new RecordingFile(p)) {
			while (rf.hasMoreEvents()) {
				RecordedEvent e = rf.readEvent();
				String type = e.getEventType().getName();
				switch (type) {
					case "orbital.Tick" -> ticks.add(new Tick(ns(e.getStartTime()), ns(e.getEndTime())));
					case "orbital.Mark" -> {
						if (t0 == 0 && e.getString("what").startsWith("strike")) {
							t0 = ns(e.getStartTime());
							what = e.getString("what");
						}
					}
					case "jdk.ExecutionSample" -> {
						RecordedThread th = e.getValue("sampledThread");
						if (th != null && "Server thread".equals(th.getJavaName()) && e.getStackTrace() != null) {
							List<String> fr = new ArrayList<>();
							for (RecordedFrame f : e.getStackTrace().getFrames()) {
								fr.add(name(f));
							}
							samples.add(new Sample(ns(e.getStartTime()), fr, e.getStackTrace().isTruncated()));
						}
					}
					default -> {}
				}
			}
		}
		System.out.println("== " + p + ": " + (t0 == 0 ? "no strike announced in it" : what) + "; " + ticks.size() + " ticks, "
				+ samples.size() + " server samples");
		if (t0 == 0 || ticks.isEmpty()) {
			return;
		}
		ticks.sort(Comparator.comparingLong(Tick::s));
		samples.sort(Comparator.comparingLong(Sample::t));
		long wa = t0 + (long) (from * 1e9), wb = t0 + (long) (to * 1e9);
		List<Tick> win = new ArrayList<>();
		for (Tick t : ticks) {
			if (t.s >= wa && t.s < wb) win.add(t);
		}
		double[] ms = win.stream().mapToDouble(Tick::ms).sorted().toArray();
		int nLong = 0;
		for (double m : ms) nLong += m > over ? 1 : 0;
		if (ms.length > 0) {
			System.out.printf(Locale.ROOT, "ticks %.1f-%.1f s: %d, p50 %.1f p95 %.1f p99 %.1f max %.1f ms; over %.0f ms: %d%n", from, to, ms.length,
					ms[ms.length / 2], ms[(int) (ms.length * 0.95)], ms[(int) (ms.length * 0.99)], ms[ms.length - 1], over, nLong);
		}
		// (each sample in the window: in a long tick, another tick, or between ticks)
		Map<String, List<Sample>> by = new LinkedHashMap<>();
		by.put("long", new ArrayList<>());
		by.put("short", new ArrayList<>());
		by.put("between", new ArrayList<>());
		Map<Tick, List<Sample>> perTick = new LinkedHashMap<>();
		int ti = 0, trunc = 0;
		for (Sample s : samples) {
			if (s.t < wa || s.t >= wb) continue;
			while (ti < ticks.size() && ticks.get(ti).e < s.t) ti++;
			Tick t = ti < ticks.size() && ticks.get(ti).s <= s.t ? ticks.get(ti) : null;
			String k = t == null ? "between" : t.ms() > over ? "long" : "short";
			by.get(k).add(s);
			if (t != null && t.ms() > over) perTick.computeIfAbsent(t, x -> new ArrayList<>()).add(s);
			trunc += s.truncated ? 1 : 0;
		}
		double longMs = 0;
		for (Tick t : win) if (t.ms() > over) longMs += t.ms();
		System.out.printf(Locale.ROOT, "server samples: %d in the long ticks (%.0f ms of them), %d in the other ticks, %d between ticks; %d stacks cut short%n",
				by.get("long").size(), longMs, by.get("short").size(), by.get("between").size(), trunc);
		// parts
		System.out.println("part                              long%   other%  between%");
		for (String[] part : PARTS) {
			System.out.printf(Locale.ROOT, "%-32s %6.1f  %6.1f  %6.1f%n", part[0], pct(by.get("long"), part[1]), pct(by.get("short"), part[1]),
					pct(by.get("between"), part[1]));
		}
		if (listTicks) {
			System.out.println("long ticks (strike clock s, ms, samples, the biggest parts):");
			for (Map.Entry<Tick, List<Sample>> en : perTick.entrySet()) {
				Tick t = en.getKey();
				List<String> bits = new ArrayList<>();
				for (String[] part : PARTS) {
					double v = pct(en.getValue(), part[1]);
					if (v >= 10 && !part[0].startsWith("mod:") && !part[0].startsWith("vanilla")) bits.add(part[0].trim() + " " + Math.round(v));
				}
				System.out.printf(Locale.ROOT, "  %6.2f %6.1f %4d  %s%n", (t.s - t0) / 1e9, t.ms(), en.getValue().size(), String.join(", ", bits));
			}
		}
		// by method, inclusive and leaf, in the long ticks
		List<Sample> lg = by.get("long");
		if (lg.isEmpty()) return;
		System.out.println("by method, inclusive, in the long ticks (% of their samples):");
		inclusive(lg).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(top)
				.forEach(x -> System.out.printf(Locale.ROOT, "  %5.1f  %s%n", 100.0 * x.getValue() / lg.size(), x.getKey()));
		System.out.println("by leaf method, in the long ticks:");
		Map<String, Integer> self = new HashMap<>();
		for (Sample s : lg) if (!s.frames.isEmpty()) self.merge(s.frames.get(0), 1, Integer::sum);
		self.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(Math.min(top, 25))
				.forEach(x -> System.out.printf(Locale.ROOT, "  %5.1f  %s%n", 100.0 * x.getValue() / lg.size(), x.getKey()));
		for (String u : unders) {
			Map<String, Integer> callees = new HashMap<>();
			int n = 0;
			for (Sample s : lg) {
				int i = s.frames.indexOf(u);
				if (i < 0) continue;
				n++;
				// (the outermost call of u: the frame above it toward the leaf is what it called)
				int j = s.frames.lastIndexOf(u);
				callees.merge(j == 0 ? "(itself)" : s.frames.get(j - 1), 1, Integer::sum);
			}
			int nn = n;
			Map<String, Integer> callers = new HashMap<>();
			for (Sample s : lg) {
				int i = s.frames.indexOf(u);
				if (i >= 0) {
					// (the two frames under it toward the root: who asked)
					String who = (i + 1 < s.frames.size() ? s.frames.get(i + 1) : "-") + " < " + (i + 2 < s.frames.size() ? s.frames.get(i + 2) : "-");
					callers.merge(who, 1, Integer::sum);
				}
			}
			System.out.printf(Locale.ROOT, "%s called from:%n", u);
			callers.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
					.forEach(x -> System.out.printf(Locale.ROOT, "  %5.1f  %s%n", 100.0 * x.getValue() / Math.max(1, nn), x.getKey()));
			System.out.printf(Locale.ROOT, "under %s: %d samples (%.1f%% of the long ticks'), by what it called:%n", u, n, 100.0 * n / lg.size());
			callees.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(top)
					.forEach(x -> System.out.printf(Locale.ROOT, "  %5.1f  %s%n", 100.0 * x.getValue() / Math.max(1, nn), x.getKey()));
		}
	}

	static Map<String, Integer> inclusive(List<Sample> ss) {
		Map<String, Integer> inc = new HashMap<>();
		for (Sample s : ss) {
			for (String f : new HashSet<>(s.frames)) inc.merge(f, 1, Integer::sum);
		}
		return inc;
	}

	static double pct(List<Sample> ss, String key) {
		if (ss.isEmpty()) return 0;
		int n = 0;
		for (Sample s : ss) {
			for (String f : s.frames) {
				if (f.startsWith(key) || f.contains(key)) {
					n++;
					break;
				}
			}
		}
		return 100.0 * n / ss.size();
	}
}
