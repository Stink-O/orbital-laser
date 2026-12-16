// SpikesJfr.java: what each long frame of a strike's first seconds was spent on, from a flight recording taken with
// tools/sweep/spikes.jfc (perf-driver.sh JFR=SECONDS) and the port's own events (client/Prof: orbital.Frame, orbital.Span,
// orbital.Mark). Run with the JDK's source launcher:
//   java tools/sweep/SpikesJfr.java [--over MS] [--from S] [--to S] [--depth N] build/playtest/RUN/LASER.jfr ...
// For each recording: the strike's announcement (time 0), then every frame longer than --over (default 25 ms) between --from and
// --to seconds of it (default -1 to 6.5), and for each: the port's spans on the render thread inside it (summed by name), the
// render thread's method samples (Java and native, grouped by their top frames), its parks, class loads, the collector's pauses
// and safepoints over it. Other views of the same window (docs/TESTING.md):
//   --timeline              every 0.25 s: the longest frame and the CPU samples of the worker pool, Distant Horizons, server, render
//   --threads [--of NAME]   CPU samples by thread (and what the threads named NAME... ran)
//   --agg [--native] [--mark TEXT]...   the render thread's samples in the long frames against the short ones, by part of the game
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import jdk.jfr.consumer.*;

public class SpikesJfr {
	record Frame(long end, double ms) {}
	record Ev(long start, long end, String thread, String name, RecordedStackTrace stack, String type) {}

	static long ns(Instant t) {
		return t.getEpochSecond() * 1_000_000_000L + t.getNano();
	}

	static String top(RecordedStackTrace st, int depth) {
		if (st == null) {
			return "(no stack)";
		}
		StringBuilder b = new StringBuilder();
		int n = 0;
		for (RecordedFrame f : st.getFrames()) {
			if (n++ >= depth) {
				break;
			}
			String cls = f.getMethod().getType().getName();
			cls = cls.substring(cls.lastIndexOf('.') + 1);
			if (b.length() > 0) {
				b.append(" < ");
			}
			b.append(cls).append('.').append(f.getMethod().getName());
		}
		return b.toString();
	}

	/** The first frame from the mod or a recognisable caller, for grouping a sample by who asked. */
	static String owner(RecordedStackTrace st) {
		if (st == null) {
			return "?";
		}
		for (RecordedFrame f : st.getFrames()) {
			String cls = f.getMethod().getType().getName();
			if (cls.startsWith("dev.orbital.")) {
				return cls.substring(cls.lastIndexOf('.') + 1) + "." + f.getMethod().getName();
			}
		}
		for (RecordedFrame f : st.getFrames()) {
			String cls = f.getMethod().getType().getName();
			if (cls.contains("sodium") || cls.contains("distanthorizons") || cls.contains("seibel") || cls.contains("iris")) {
				return cls.substring(cls.lastIndexOf('.') + 1) + "." + f.getMethod().getName();
			}
		}
		return "-";
	}

	static boolean AGG, THREADS, TIMELINE;
	static String THREAD_OF;

	/** A sample's few most telling frames: the first of the game's or the mod's above the pool's own. */
	static String sig(RecordedStackTrace st) {
		if (st == null) return "?";
		List<String> out = new ArrayList<>();
		for (RecordedFrame f : st.getFrames()) {
			String c = f.getMethod().getType().getName();
			if (c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("it.unimi") || c.startsWith("com.google")) continue;
			out.add(c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethod().getName());
			if (out.size() >= 5) break;
		}
		return String.join(" < ", out);
	}
	static String AGG_TYPE = "jdk.CPUTimeSample";

	/** Which part of the game a sample is in: the first frame (from the top) of a known family, the rest by their outermost caller. */
	static List<String> MARKS = new ArrayList<>();

	static String family(RecordedStackTrace st) {
		if (st == null) return "?";
		for (String mk : MARKS) {
			for (RecordedFrame f : st.getFrames()) {
				if ((f.getMethod().getType().getName() + "." + f.getMethod().getName()).contains(mk)) return "~" + mk;
			}
		}
		String fam = null;
		for (RecordedFrame f : st.getFrames()) {
			String c = f.getMethod().getType().getName();
			String m = f.getMethod().getName();
			if (c.contains("seibel.distanthorizons")) return "distanthorizons";
			if (c.contains("caffeinemc")) return "sodium";
			if (c.startsWith("dev.orbital")) return "orbital:" + c.substring(c.lastIndexOf('.') + 1);
			if (c.contains("irisshaders")) return "iris";
			if (c.endsWith("ClientPacketListener") || c.contains(".network.protocol.")) return "packets";
			if (c.endsWith("ClientLevel") && m.startsWith("tick")) return "level tick";
			if (c.endsWith("LevelRenderer") || c.endsWith("FeatureRenderDispatcher")) fam = fam == null ? "vanilla level render" : fam;
			if (c.endsWith("GlCommandEncoder") && m.equals("submit")) fam = fam == null ? "submit/wait" : fam;
			if (c.endsWith("Gui") || c.contains(".gui.")) fam = fam == null ? "gui" : fam;
		}
		return fam != null ? fam : "other";
	}

	public static void main(String[] args) throws Exception {
		double over = 25, from = -1, to = 6.5;
		int depth = 10;
		List<Path> files = new ArrayList<>();
		for (int i = 0; i < args.length; i++) {
			switch (args[i]) {
				case "--over" -> over = Double.parseDouble(args[++i]);
				case "--from" -> from = Double.parseDouble(args[++i]);
				case "--to" -> to = Double.parseDouble(args[++i]);
				case "--depth" -> depth = Integer.parseInt(args[++i]);
				case "--agg" -> AGG = true;
				case "--threads" -> THREADS = true;
				case "--timeline" -> TIMELINE = true;
				case "--of" -> THREAD_OF = args[++i];
				case "--native" -> AGG_TYPE = "jdk.NativeMethodSample";
				case "--java" -> AGG_TYPE = "jdk.ExecutionSample";
				case "--mark" -> MARKS.add(args[++i]);
				default -> files.add(Path.of(args[i]));
			}
		}
		for (Path p : files) {
			run(p, over, from, to, depth);
		}
	}

	static void run(Path p, double over, double from, double to, int depth) throws Exception {
		List<Frame> frames = new ArrayList<>();
		List<Ev> evs = new ArrayList<>();
		long t0 = 0;
		String what = "";
		try (RecordingFile rf = new RecordingFile(p)) {
			while (rf.hasMoreEvents()) {
				RecordedEvent e = rf.readEvent();
				String type = e.getEventType().getName();
				long s = ns(e.getStartTime()), en = ns(e.getEndTime());
				RecordedThread th = null;
				try {
					th = e.getThread();
				} catch (Exception ignored) {
				}
				if (th == null && e.hasField("sampledThread")) {
					th = e.getValue("sampledThread");
				}
				String tn = th == null ? "" : th.getJavaName() == null ? String.valueOf(th.getOSName()) : th.getJavaName();
				switch (type) {
					case "orbital.Frame" -> frames.add(new Frame(en, e.getDouble("ms")));
					case "orbital.Mark" -> {
						if (t0 == 0 && e.getString("what").startsWith("strike")) {
							t0 = s;
							what = e.getString("what");
						}
					}
					case "orbital.Span" -> evs.add(new Ev(s, en, tn, e.getString("name"), null, type));
					case "jdk.ExecutionSample", "jdk.NativeMethodSample", "jdk.CPUTimeSample" -> evs.add(new Ev(s, s, tn, "", e.getStackTrace(), type));
					case "jdk.ThreadPark", "jdk.JavaMonitorEnter", "jdk.ClassLoad", "jdk.Compilation" ->
						evs.add(new Ev(s, en, tn, type.equals("jdk.ClassLoad") ? ((RecordedClass) e.getValue("loadedClass")).getName() : "", e.getStackTrace(), type));
					case "jdk.GarbageCollection", "jdk.SafepointBegin", "jdk.GCPhasePause", "jdk.ZAllocationStall" ->
						evs.add(new Ev(s, en, tn, e.hasField("name") ? String.valueOf((Object) e.getValue("name")) : "", null, type));
					default -> {}
				}
			}
		}
		System.out.println("== " + p + ": " + (t0 == 0 ? "no strike announced in it" : what));
		if (t0 == 0) {
			return;
		}
		frames.sort(Comparator.comparingLong(Frame::end));
		evs.sort(Comparator.comparingLong(Ev::start));
		// (the frames of the window: their spread)
		List<Double> in = new ArrayList<>();
		for (Frame f : frames) {
			double at = (f.end - t0) / 1e9;
			if (at >= Math.max(0, from) && at <= to) {
				in.add(f.ms);
			}
		}
		Collections.sort(in);
		if (!in.isEmpty()) {
			System.out.printf(Locale.ROOT, "frames %.1f-%.1f s: %d, p50 %.1f p95 %.1f max %.1f ms%n", Math.max(0, from), to, in.size(),
					in.get(in.size() / 2), in.get(Math.min(in.size() - 1, (int) (in.size() * 0.95))), in.get(in.size() - 1));
		}
		// (--timeline: every 0.25 s of the window, the longest frame and the CPU samples of the worker pool, Distant Horizons and the server)
		if (TIMELINE) {
			System.out.println("   at s   longest  frames   Worker-Main  DH-*  Server  Render");
			for (double w = from; w < to; w += 0.25) {
				long a = t0 + (long) (w * 1e9), b = a + 250_000_000L;
				double mx = 0;
				int nf = 0;
				for (Frame f : frames) {
					if (f.end >= a && f.end < b) { mx = Math.max(mx, f.ms); nf++; }
				}
				int wm = 0, dh = 0, sv = 0, rt = 0;
				for (Ev e : evs) {
					if (e.start < a || e.start >= b || !e.type.equals("jdk.CPUTimeSample")) continue;
					if (e.thread.startsWith("Worker-Main")) wm++;
					else if (e.thread.startsWith("DH-")) dh++;
					else if (e.thread.equals("Server thread")) sv++;
					else if (e.thread.equals("Render thread")) rt++;
				}
				System.out.printf(Locale.ROOT, "  %+5.2f   %6.1f   %4d   %9d   %5d  %6d  %6d%n", w, mx, nf, wm, dh, sv, rt);
			}
			return;
		}
		// (--threads: CPU samples by thread over the window, every thread: who was busy)
		if (THREADS) {
			Map<String, Integer> by = new HashMap<>();
			long a = t0 + (long) (from * 1e9), b = t0 + (long) (to * 1e9);
			for (Ev e : evs) {
				if (e.start < a || e.start > b || !e.type.equals("jdk.CPUTimeSample")) continue;
				String tn = e.thread.replaceAll("[0-9]+", "#");
				by.merge(tn, 1, Integer::sum);
			}
			System.out.printf(Locale.ROOT, "threads %.1f-%.1f s (CPU samples, 2 ms each):%n", from, to);
			by.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(14)
					.forEach(x -> System.out.printf("  %-44s %d%n", x.getKey(), x.getValue()));
			if (THREAD_OF != null) {
				Map<String, Integer> st = new HashMap<>();
				for (Ev e : evs) {
					if (e.start < a || e.start > b || !e.type.equals("jdk.CPUTimeSample") || !e.thread.startsWith(THREAD_OF)) continue;
					st.merge(sig(e.stack), 1, Integer::sum);
				}
				System.out.println("  " + THREAD_OF + " by what it ran:");
				st.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12)
						.forEach(x -> System.out.printf("    %5d  %s%n", x.getValue(), x.getKey()));
			}
			return;
		}
		// (--agg: the render thread's samples in every long frame of the window together, by who asked, and the same over the short ones)
		if (AGG) {
			Map<String, Integer> lng = new HashMap<>(), sht = new HashMap<>();
			int nl = 0, ns = 0;
			double ml = 0, msum = 0;
			for (Frame f : frames) {
				double at = (f.end - t0) / 1e9;
				if (at < Math.max(0, from) || at > to) {
					continue;
				}
				long a = f.end - (long) (f.ms * 1e6), b = f.end;
				boolean isLong = f.ms >= over;
				if (isLong) { nl++; ml += f.ms; } else { ns++; msum += f.ms; }
				for (Ev e : evs) {
					if (e.start > b) break;
					if (e.start < a || !e.thread.equals("Render thread") || !e.type.equals(AGG_TYPE)) continue;
					(isLong ? lng : sht).merge(family(e.stack), 1, Integer::sum);
				}
			}
			System.out.printf(Locale.ROOT, "agg: %d long frames (%.0f ms), %d short (%.0f ms); CPU samples of the render thread by family:%n", nl, ml, ns, msum);
			Set<String> keys = new TreeSet<>(lng.keySet());
			keys.addAll(sht.keySet());
			for (String k : keys) {
				System.out.printf(Locale.ROOT, "  %-28s long %5d   short %5d%n", k, lng.getOrDefault(k, 0), sht.getOrDefault(k, 0));
			}
			return;
		}
		for (Frame f : frames) {
			double at = (f.end - t0) / 1e9;
			if (at < from || at > to || f.ms < over) {
				continue;
			}
			long a = f.end - (long) (f.ms * 1e6), b = f.end;
			System.out.printf(Locale.ROOT, "%n-- frame %.1f ms ending at %+.3f s%n", f.ms, at);
			Map<String, Double> spans = new LinkedHashMap<>();
			Map<String, Integer> samples = new HashMap<>();
			Map<String, Integer> owners = new HashMap<>();
			int nSamples = 0;
			List<String> other = new ArrayList<>();
			for (Ev e : evs) {
				if (e.start > b) {
					break;
				}
				if (e.end < a) {
					continue;
				}
				double ovl = (Math.min(b, e.end) - Math.max(a, e.start)) / 1e6;
				boolean render = e.thread.equals("Render thread");
				switch (e.type) {
					case "orbital.Span" -> {
						if (render) {
							spans.merge(e.name, ovl, Double::sum);
						}
					}
					case "jdk.ExecutionSample", "jdk.NativeMethodSample", "jdk.CPUTimeSample" -> {
						if (render) {
							nSamples++;
							samples.merge((e.type.endsWith("NativeMethodSample") ? "[n] " : e.type.endsWith("CPUTimeSample") ? "[c] " : "[j] ") + top(e.stack, depth), 1, Integer::sum);
							owners.merge(owner(e.stack), 1, Integer::sum);
						}
					}
					case "jdk.ThreadPark", "jdk.JavaMonitorEnter" -> {
						if (render) {
							other.add(String.format(Locale.ROOT, "%s %.1f ms: %s", e.type.substring(4), ovl, top(e.stack, depth)));
						}
					}
					case "jdk.ClassLoad" -> {
						if (render) {
							other.add(String.format(Locale.ROOT, "ClassLoad %.2f ms %s", (e.end - e.start) / 1e6, e.name));
						}
					}
					case "jdk.Compilation" -> {}
					default -> other.add(String.format(Locale.ROOT, "%s %s %.1f ms (on %s)", e.type.substring(4), e.name, ovl, e.thread));
				}
			}
			spans.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(12)
					.forEach(x -> System.out.printf(Locale.ROOT, "  span %-40s %7.2f ms%n", x.getKey(), x.getValue()));
			System.out.printf("  render thread samples: %d%n", nSamples);
			owners.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6)
					.forEach(x -> System.out.printf("    by %-50s %d%n", x.getKey(), x.getValue()));
			samples.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6)
					.forEach(x -> System.out.printf("    %3d  %s%n", x.getValue(), x.getKey()));
			Map<String, Integer> oc = new LinkedHashMap<>();
			for (String o : other) {
				oc.merge(o.length() > 220 ? o.substring(0, 220) : o, 1, Integer::sum);
			}
			int k = 0;
			for (var x : oc.entrySet()) {
				if (k++ >= 14) {
					System.out.println("    ... " + (oc.size() - 14) + " more");
					break;
				}
				System.out.println("    " + (x.getValue() > 1 ? x.getValue() + "x " : "") + x.getKey());
			}
		}
	}
}
