import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;

/**
 * Where a run allocated, from a flight recording made with heap-gametest.sh's settings (build/lowspec/alloc.jfc) (docs/round-2026-12-03-lowspec/lowspec.md):
 *
 *   java tools/sweep/AllocJfr.java FILE.jfr [--top N] [--from S] [--to S] [--humongous KB] [--depth D]
 *
 * Prints (1) the sampled allocation weight (jdk.ObjectAllocationSample: the JVM's estimate of every byte allocated) by the
 * first frame of the mod (dev.orbital) on the stack, and by the allocating frame for the rest; (2) the objects allocated
 * outside a TLAB of HUMONGOUS KB or more (default 512: half a G1 region at a 2 GB heap, so G1 makes each one a humongous object
 * of whole regions) by site, with their count, sizes and type; (3) the full collections and the longest pauses. Times are
 * seconds from the recording's start.
 */
public class AllocJfr {
	record Agg(long[] v) {}

	public static void main(String[] a) throws Exception {
		Path file = null;
		int top = 30, depth = 3;
		double from = 0, to = 1e9;
		long humo = 512 << 10;
		for (int i = 0; i < a.length; i++) {
			switch (a[i]) {
				case "--top" -> top = Integer.parseInt(a[++i]);
				case "--from" -> from = Double.parseDouble(a[++i]);
				case "--to" -> to = Double.parseDouble(a[++i]);
				case "--humongous" -> humo = Long.parseLong(a[++i]) << 10;
				case "--depth" -> depth = Integer.parseInt(a[++i]);
				default -> file = Path.of(a[i]);
			}
		}
		List<RecordedEvent> all = RecordingFile.readAllEvents(file);
		Instant t0 = all.stream().map(RecordedEvent::getStartTime).min(Instant::compareTo).orElseThrow();
		Map<String, long[]> sampled = new HashMap<>(), sampledMod = new HashMap<>(), outside = new HashMap<>();
		long total = 0, mod = 0, lightW = 0, lightN = 0, lightB = 0;
		List<String> pauses = new ArrayList<>();
		for (RecordedEvent e : all) {
			double t = (e.getStartTime().toEpochMilli() - t0.toEpochMilli()) / 1000.0;
			String name = e.getEventType().getName();
			if (name.equals("jdk.GarbageCollection")) {
				double ms = e.getDuration().toNanos() / 1e6;
				String gc = e.getString("name");
				if (gc.contains("Full") || gc.contains("Serial Old") || ms > 50) {
					pauses.add(String.format("%7.1f s  %-22s %-28s %7.1f ms (longest pause %.1f ms)", t, gc, e.getString("cause"), ms, e.getDuration("longestPause").toNanos() / 1e6));
				}
				continue;
			}
			if (t < from || t > to) {
				continue;
			}
			if (name.equals("jdk.ObjectAllocationSample")) {
				long w = e.getLong("weight");
				total += w;
				String site = site(e.getStackTrace(), depth);
				String cls = e.getClass("objectClass").getName();
				boolean ours = site.startsWith("dev.orbital");
				if (ours) {
					mod += w;
				}
				add(ours ? sampledMod : sampled, site + "  [" + cls + "]", w, 0);
				if (light(e.getStackTrace())) {
					lightW += w;
				}
			} else if (name.equals("jdk.ObjectAllocationOutsideTLAB")) {
				long size = e.getLong("allocationSize");
				if (light(e.getStackTrace())) {
					lightN++;
					lightB += size;
				}
				if (size >= humo) {
					add(outside, site(e.getStackTrace(), depth) + "  [" + e.getClass("objectClass").getName() + "]", size, size);
				}
			}
		}
		System.out.printf("sampled allocation %.1f GB in the window, %.1f GB (%.0f%%) with the mod on the stack%n", total / 1e9, mod / 1e9, 100.0 * mod / Math.max(1, total));
		System.out.printf("the light engine's copies (its section maps and their layers, DataLayerStorageMap.copy / DataLayer.copy): %.1f GB sampled (%.0f%%); %d arrays outside a TLAB, %.1f GB%n",
			lightW / 1e9, 100.0 * lightW / Math.max(1, total), lightN, lightB / 1e9);
		print("the mod's allocation sites (sampled weight)", sampledMod, top, total);
		print("everything else (sampled weight, by allocating frame)", sampled, top, total);
		System.out.println("\n== objects of " + (humo >> 10) + " KB or more allocated outside a TLAB (humongous at a 2 GB G1 heap), by site: MB, count, largest KB");
		outside.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0])).limit(top)
			.forEach(en -> System.out.printf("%9.1f MB %6d x  max %7d KB  %s%n", en.getValue()[0] / 1e6, en.getValue()[1], en.getValue()[2] >> 10, en.getKey()));
		System.out.println("\n== full collections and pauses over 50 ms (whole recording)");
		pauses.forEach(System.out::println);
	}

	/** Whether an allocation is the light engine copying its section maps or a section's layer (LayerLightSectionStorage). */
	private static boolean light(RecordedStackTrace st) {
		if (st == null) {
			return false;
		}
		List<RecordedFrame> fr = st.getFrames();
		for (int i = 0; i < Math.min(4, fr.size()); i++) {
			String n = fr.get(i).getMethod().getType().getName();
			if (n.contains("DataLayerStorageMap") || n.endsWith(".DataLayer")) {
				return true;
			}
		}
		return false;
	}

	private static void add(Map<String, long[]> m, String k, long w, long size) {
		long[] v = m.computeIfAbsent(k, kk -> new long[3]);
		v[0] += w;
		v[1]++;
		v[2] = Math.max(v[2], size);
	}

	private static void print(String title, Map<String, long[]> m, int top, long total) {
		System.out.println("\n== " + title + ": MB, share");
		m.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0])).limit(top)
			.forEach(en -> System.out.printf("%9.1f MB %5.1f%%  %s%n", en.getValue()[0] / 1e6, 100.0 * en.getValue()[0] / Math.max(1, total), en.getKey()));
	}

	/** The first `depth` frames from the first of the mod's (dev.orbital) down, or the allocating frames when the mod is not on the stack. */
	private static String site(RecordedStackTrace st, int depth) {
		if (st == null) {
			return "?";
		}
		List<RecordedFrame> fr = st.getFrames();
		int at = -1;
		for (int i = 0; i < fr.size(); i++) {
			if (fr.get(i).getMethod().getType().getName().startsWith("dev.orbital")) {
				at = i;
				break;
			}
		}
		int s = at < 0 ? 0 : at;
		StringBuilder sb = new StringBuilder();
		for (int i = s; i < Math.min(fr.size(), s + depth); i++) {
			RecordedFrame f = fr.get(i);
			if (i > s) {
				sb.append(" < ");
			}
			String c = f.getMethod().getType().getName();
			sb.append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(f.getMethod().getName()).append(':').append(f.getLineNumber());
		}
		return (at >= 0 ? "dev.orbital " : "") + sb;
	}
}
