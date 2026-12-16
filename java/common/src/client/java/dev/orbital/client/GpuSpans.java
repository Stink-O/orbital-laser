package dev.orbital.client;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.opengl.GL33C;

/**
 * For measuring only (off unless `tools/mcctl.py spans on`): how long the graphics card takes over a named stretch of a frame's
 * drawing, by two timestamp queries (when the card reaches the stretch's start and its end), read a frame or more later, never
 * waited for. `report` gives the last of each. The strike passes (StrikeShader) and Distant Horizons' drawing (warp/DhWarp) are
 * the stretches; a frame's own length less them is the game's terrain and the rest.
 */
public final class GpuSpans {
	private GpuSpans() {}

	public static volatile boolean on;

	private static final class Span {
		int q0, q1;
		boolean open, asked;
		double lastMs;
		double sumMs;
		int n;
		/** The render thread's own time in the stretch (CPU), summed since the last report, and the frames it was counted over. */
		long cpuStart;
		double cpuSumMs;
		int cpuN;
	}

	private static final Map<String, Span> SPANS = new LinkedHashMap<>();

	/** Render thread: the stretch `name` begins here. */
	public static void begin(String name) {
		if (!on) {
			return;
		}
		try {
			Span s = SPANS.computeIfAbsent(name, k -> new Span());
			s.cpuStart = System.nanoTime();
			if (s.q0 == 0) {
				s.q0 = GL33C.glGenQueries();
				s.q1 = GL33C.glGenQueries();
			}
			if (s.asked) {
				if (GL33C.glGetQueryObjecti(s.q1, GL33C.GL_QUERY_RESULT_AVAILABLE) == 0) {
					return; // (the last one is not in yet: this frame's is not asked)
				}
				s.lastMs = (GL33C.glGetQueryObjecti64(s.q1, GL33C.GL_QUERY_RESULT) - GL33C.glGetQueryObjecti64(s.q0, GL33C.GL_QUERY_RESULT)) / 1e6;
				s.sumMs += s.lastMs;
				s.n++;
				s.asked = false;
			}
			GL33C.glQueryCounter(s.q0, GL33C.GL_TIMESTAMP);
			s.open = true;
		} catch (Throwable t) {
			on = false;
		}
	}

	/** Render thread: the stretch `name` ends here. */
	public static void end(String name) {
		Span s = SPANS.get(name);
		if (s != null && s.cpuStart != 0) {
			s.cpuSumMs += (System.nanoTime() - s.cpuStart) / 1e6;
			s.cpuN++;
			s.cpuStart = 0;
		}
		if (s == null || !s.open) {
			return;
		}
		try {
			s.open = false;
			GL33C.glQueryCounter(s.q1, GL33C.GL_TIMESTAMP);
			s.asked = true;
		} catch (Throwable t) {
			on = false;
		}
	}

	/**
	 * The render thread's time in a stretch that is entered several times a frame (Sodium's terrain passes), CPU only: summed
	 * over the frame by {@link #cpuAdd}, reported as a mean a frame (frames counted by the "frame" stretch).
	 */
	private static final Map<String, double[]> CPU_ONLY = new LinkedHashMap<>();

	public static void cpuAdd(String name, long nanos) {
		if (on) {
			CPU_ONLY.computeIfAbsent(name, k -> new double[1])[0] += nanos / 1e6;
		}
	}

	/**
	 * For GpuFrames' trace (Fold round 2, `after`): each named stretch's last reading (ms; NaN never read), in the order of `names`. The
	 * last reading lags its frame by one or two frames (read when the next one is asked).
	 */
	public static String last(String... names) {
		StringBuilder b = new StringBuilder();
		for (String n : names) {
			Span s = SPANS.get(n);
			b.append(' ').append(s == null ? "nan" : String.format(Locale.ROOT, "%.2f", s.lastMs));
		}
		return b.toString();
	}

	/** Each stretch's mean since the last report, ms (`name 1.2ms name 3.4ms`), and starts the means again. */
	public static String report() {
		StringBuilder b = new StringBuilder();
		Span f = SPANS.get("frame");
		int frames = f == null ? 0 : f.cpuN;
		for (Map.Entry<String, Span> e : SPANS.entrySet()) {
			Span s = e.getValue();
			b.append(b.isEmpty() ? "" : " ").append(e.getKey()).append(' ').append(String.format(Locale.ROOT, "%.1f", s.n > 0 ? s.sumMs / s.n : s.lastMs)).append("ms");
			b.append(String.format(Locale.ROOT, " (cpu %.1fms)", s.cpuN > 0 ? s.cpuSumMs / s.cpuN : 0.0));
			s.sumMs = 0;
			s.n = 0;
			s.cpuSumMs = 0;
			s.cpuN = 0;
		}
		for (Map.Entry<String, double[]> e : CPU_ONLY.entrySet()) {
			b.append(b.isEmpty() ? "" : " ").append(e.getKey()).append(String.format(Locale.ROOT, " cpu %.1fms", frames > 0 ? e.getValue()[0] / frames : 0.0));
			e.getValue()[0] = 0;
		}
		return b.isEmpty() ? "none" : b.toString();
	}
}
