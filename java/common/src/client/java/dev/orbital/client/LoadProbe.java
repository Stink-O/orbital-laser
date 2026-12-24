package dev.orbital.client;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * For measuring only (`-Dorbital.loadprobe=FILE`; nothing at all without it): what the game does while a laser loads. Written to FILE,
 * a line each, tab between fields, times in ms since the probe began:
 *
 *   F  END LENGTH WHAT     every frame; WHAT, for one over SLOW_MS, what the render thread was in (sampled every 2 ms from SLOW_MS on):
 *                          `deepest call<the mod's own call*samples`, commonest first
 *   S  AT  CPU POOL FREE   every 250 ms: cores busy by thread group of the game and by the shader builder's processes, the shared
 *                          background pool (threads active and tasks waiting), the machine's free memory (MB)
 *   M  AT  TEXT            what the driver script did (`mcctl loadmark TEXT`)
 *
 * tools/sweep/load-table.py reads it. Linux (it reads /proc).
 */
final class LoadProbe {
	private LoadProbe() {}

	private static final String OUT = System.getProperty("orbital.loadprobe");
	private static final long SLOW_NS = 30_000_000L;
	private static volatile Thread render;
	private static volatile long began;
	private static final Map<String, Integer> SEEN = new HashMap<>();
	private static BufferedWriter out;
	private static final long T0 = System.nanoTime();

	/** A frame ended (FramePace, render thread). */
	static void frame(long now, long length) {
		if (OUT == null) {
			return;
		}
		try {
			if (render == null) {
				out = Files.newBufferedWriter(Path.of(OUT));
				render = Thread.currentThread();
				start("Orbital load probe", LoadProbe::watch);
				start("Orbital load probe 2", LoadProbe::sample);
			}
			String what = "";
			synchronized (SEEN) {
				if (!SEEN.isEmpty()) {
					what = SEEN.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3).map(e -> e.getKey() + "*" + e.getValue())
							.collect(java.util.stream.Collectors.joining(" | "));
					SEEN.clear();
				}
				began = now;
			}
			write(String.format(Locale.ROOT, "F\t%.1f\t%.2f\t%s", (now - T0) / 1e6, length / 1e6, what));
		} catch (Exception e) {
			// (measuring only)
		}
	}

	/** The control channel's `loadmark`. */
	static String mark(String text) throws java.io.IOException {
		if (out == null) {
			return "error no probe (-Dorbital.loadprobe=FILE)";
		}
		write(String.format(Locale.ROOT, "M\t%.1f\t%s", (System.nanoTime() - T0) / 1e6, text));
		return "ok";
	}

	private static void start(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		t.start();
	}

	private static synchronized void write(String line) throws java.io.IOException {
		out.write(line);
		out.newLine();
		if (line.charAt(0) == 'S') {
			out.flush();
		}
	}

	private static void watch() {
		while (true) {
			try {
				Thread.sleep(2L);
				long b = began;
				if (System.nanoTime() - b < SLOW_NS) {
					continue;
				}
				String at = where(render.getStackTrace());
				synchronized (SEEN) {
					if (began == b) {
						SEEN.merge(at, 1, Integer::sum);
					}
				}
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	private static String where(StackTraceElement[] s) {
		String deep = s.length > 0 ? name(s[0]) : "?", ours = "";
		for (StackTraceElement e : s) {
			if (e.getClassName().startsWith("dev.orbital.")) {
				ours = name(e);
				break;
			}
		}
		return deep + "<" + ours;
	}

	private static String name(StackTraceElement e) {
		return e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName();
	}

	private static void sample() {
		Map<String, long[]> last = new HashMap<>();
		long at = System.nanoTime();
		while (true) {
			try {
				Thread.sleep(250L);
				long now = System.nanoTime();
				double jiffies = (now - at) / 1e7;
				at = now;
				Map<String, Double> cpu = new LinkedHashMap<>();
				read(Path.of("/proc/self/task"), "", last, cpu, jiffies);
				ProcessHandle.current().descendants().forEach(p -> read(Path.of("/proc/" + p.pid() + "/task"), "builder", last, cpu, jiffies));
				StringBuilder b = new StringBuilder();
				double[] all = {0};
				cpu.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).forEach(e -> {
					all[0] += e.getValue();
					if (e.getValue() >= 0.05) {
						b.append(String.format(Locale.ROOT, " %s=%.2f", e.getKey().replace(' ', '_'), e.getValue()));
					}
				});
				write(String.format(Locale.ROOT, "S\t%.1f\tall=%.2f%s\t%s\t%d", (now - T0) / 1e6, all[0], b, dev.orbital.world.WorkerCap.describePool(),
						ShaderWarmup.available() >> 20));
			} catch (InterruptedException e) {
				return;
			} catch (Exception e) {
				// (a thread or a process that ended meanwhile)
			}
		}
	}

	/** The CPU each thread of a process has used since last asked, in cores, added up by its name without its number. */
	private static void read(Path tasks, String as, Map<String, long[]> last, Map<String, Double> cpu, double jiffies) {
		try (java.util.stream.Stream<Path> all = Files.list(tasks)) {
			for (Path t : (Iterable<Path>) all::iterator) {
				try {
					String s = Files.readString(t.resolve("stat"));
					int close = s.lastIndexOf(')');
					String[] f = s.substring(close + 2).split(" ");
					long used = Long.parseLong(f[11]) + Long.parseLong(f[12]);
					long[] was = last.put(t.toString(), new long[] {used});
					if (was != null && used > was[0]) {
						String n = as.isEmpty() ? s.substring(s.indexOf('(') + 1, close).replaceAll("[-#0-9 ]+$", "") : as;
						cpu.merge(n, (used - was[0]) / jiffies, Double::sum);
					}
				} catch (Exception e) {
					// (ended)
				}
			}
		} catch (Exception e) {
			// (ended)
		}
	}
}
