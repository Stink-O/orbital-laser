package dev.orbital.client;

import dev.orbital.orrery.OrGeo;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;

/**
 * TEST ONLY (off unless a system property asks): measures that every part of one frame of the Orrery is drawn at the same strike clock
 * ({@link OrClient}'s "Order and the frame's one clock"), and makes the frame lengths uneven on purpose to see it.
 *
 * <ul>
 * <li>{@code -Dorbital.orrery.clocklog=FILE}: one CSV line a frame (written when the strike's pass is drawn, the last of a frame's parts),
 * with the wall time of the pass ({@code ms}) and of the frame's head ({@code head}, ms): the clock the frame's work was taken at ({@code start}), the clock the world warp's numbers were written to the terrain with at
 * each draw ({@code tv}: the game's own terrain and Sodium's, WarpRender.write; {@code td}: Distant Horizons', its programs'; the least
 * and the greatest of the frame's draws), the clock the boxes' poses on the card were made at ({@code box}), the clock the rubble was
 * drawn at ({@code rub}), the clock the pass's Frame block and table were written with ({@code pass}, {@code tab}), and how far the
 * islands (their middles and the rim of one) stand from where the pass has them, in blocks, for the terrain and for the boxes
 * ({@code sTc, sTr, sBc, sBr}), and the fastest island's speed at the pass's clock ({@code v}, blocks a second).</li>
 * <li>{@code -Dorbital.orrery.jitter=MS}: a sleep of a random 0 to MS milliseconds at the head of every frame (a fixed seed), so frame
 * lengths alternate as they do under load.</li>
 * <li>{@code -Dorbital.orrery.lead=alt}: with the clock log, the frame's mode alternates every {@link #ALT_SECONDS} s of wall time
 * between the old way ({@code lead=on}) and the new, so one strike measures both under the same frames ({@link OrClient#startMode}).</li>
 * </ul>
 * {@code tools/sweep/orrery-clock-log.py FILE} reads the log. Render thread only (the probes are called from the frame's draws).
 */
public final class OrClock {
	private OrClock() {}

	static final String LOG = System.getProperty("orbital.orrery.clocklog");
	/** Whether the clock is logged. */
	public static final boolean ON = LOG != null && !LOG.isBlank();
	static final int JITTER_MS = Integer.getInteger("orbital.orrery.jitter", 0);
	/** How long each mode lasts under {@code lead=alt} (s). */
	static final float ALT_SECONDS = 2.0f;

	private static final Random RNG = new Random(20261210L);
	private static PrintWriter out;
	private static long t0 = System.nanoTime();
	private static long frames;

	/** This frame's readings (NaN: not drawn this frame). */
	private static float start = Float.NaN, box = Float.NaN, rub = Float.NaN, tab = Float.NaN;
	private static float tvMin = Float.NaN, tvMax = Float.NaN, tdMin = Float.NaN, tdMax = Float.NaN;
	/** The clock the boxes' poses were last made at ({@link OrClient} sets them each frame). */
	private static float posed = Float.NaN;
	private static boolean modeLead;
	/** When this frame's head ran (after the test's sleep), ns. */
	private static long headNs;

	/** At the head of every frame: the readings of the frame before cleared, and the uneven frame lengths (a test's). */
	static void frameHead() {
		start = box = rub = tab = tvMin = tvMax = tdMin = tdMax = Float.NaN;
		if (JITTER_MS > 0) {
			try {
				Thread.sleep(RNG.nextInt(JITTER_MS + 1));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		headNs = System.nanoTime();
	}

	/** Frame start: the old way ({@code lead}) or the new this frame, as logged. */
	static void mode(boolean lead) {
		modeLead = lead;
	}

	/** {@link OrClient} took the frame's clock {@code t}. */
	static void started(float t) {
		if (ON) {
			start = t;
		}
	}

	/** {@link OrClient} handed the renderer the boxes' poses made at {@code at}. */
	static void posed(float at) {
		posed = at;
	}

	/** {@code WorldWarp.params()} was read by {@code caller} (class and method) with the strike's clock {@code t} in it. */
	public static void read(float t) {
		int site = site(StackWalker.getInstance().walk(s -> s.skip(2).findFirst().map(f -> f.getClassName() + "." + f.getMethodName()).orElse("")));
		if (site == 0) {
			tvMin = Float.isNaN(tvMin) ? t : Math.min(tvMin, t);
			tvMax = Float.isNaN(tvMax) ? t : Math.max(tvMax, t);
		} else if (site == 1) {
			tdMin = Float.isNaN(tdMin) ? t : Math.min(tdMin, t);
			tdMax = Float.isNaN(tdMax) ? t : Math.max(tdMax, t);
		}
	}

	/** Which draw wrote the warp's numbers: 0 the game's terrain and Sodium's (the OrbitalWarp block), 1 Distant Horizons', else -1. */
	private static int site(String caller) {
		if (caller.endsWith("warp.WarpRender.write")) {
			return 0;
		}
		if (caller.contains("warp.DhWarpProgram.") || caller.endsWith("warp.DhBlazeWarp.write")) {
			return 1;
		}
		return -1;
	}

	/** The boxes' poses written to the card (OrGpuRender): made at the clock {@link #posed} says. */
	public static void boxes() {
		if (ON) {
			box = posed;
		}
	}

	/** The rubble drawn at {@code clock} (OrGpuRender). */
	public static void rubble(float clock) {
		if (ON) {
			rub = clock;
		}
	}

	/** The Orrery's pass words written with {@code t} (OrClient.table). */
	static void table(float t) {
		if (ON) {
			tab = t;
		}
	}

	/** The strike's pass drawn with the clock {@code t} (StrikeDraw): the frame's last part, its line written. */
	static void pass(float t) {
		if (!ON) {
			return;
		}
		long now = System.nanoTime();
		frames++;
		try {
			if (out == null) {
				out = new PrintWriter(Files.newBufferedWriter(Path.of(LOG)));
				out.println("frame,ms,head,mode,start,tvMin,tvMax,tdMin,tdMax,box,rub,pass,tab,sTc,sTr,sBc,sBr,v");
			}
			OrGeo g = OrClient.geoNow();
			float[] sT = {Float.NaN, Float.NaN}, sB = {Float.NaN, Float.NaN};
			float v = Float.NaN;
			if (g != null) {
				// (the terrain's place: the game's own or, failing it, Distant Horizons': the greatest distance from the pass's, of the two ends)
				float a = !Float.isNaN(tvMin) ? tvMin : tdMin, b = !Float.isNaN(tvMax) ? tvMax : tdMax;
				if (!Float.isNaN(a)) {
					float[] s1 = shift(g, a, t), s2 = shift(g, b, t);
					sT = new float[] {Math.max(s1[0], s2[0]), Math.max(s1[1], s2[1])};
				}
				if (!Float.isNaN(box)) {
					sB = shift(g, box, t);
				}
				v = speed(g, t);
			}
			out.println(String.format(Locale.ROOT, "%d,%.3f,%.3f,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s", frames, (now - t0) / 1e6, (headNs - t0) / 1e6, modeLead ? "lead" : "exact", f(start),
					f(tvMin), f(tvMax), f(tdMin), f(tdMax), f(box), f(rub), f(t), f(tab), f(sT[0]), f(sT[1]), f(sB[0]), f(sB[1]), f(v)));
			out.flush();
		} catch (IOException | RuntimeException e) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's clock log failed: {}", String.valueOf(e));
		}
		start = box = rub = tab = tvMin = tvMax = tdMin = tdMax = Float.NaN;
	}

	private static String f(float x) {
		return Float.isNaN(x) ? "" : String.format(Locale.ROOT, "%.5f", x);
	}

	/** How far the islands drawn at clock {@code a} stand from where they are at {@code b}: the greatest of their middles', and of a rim point's (17 blocks out), blocks. */
	private static float[] shift(OrGeo g, float a, float b) {
		float c = 0f, r = 0f;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float[] pa = g.pose(i, a).c(), pb = g.pose(i, b).c();
			c = Math.max(c, dist(pa, pb));
			float[] p = g.pivot(i);
			float[] x = {p[0] + 17f, p[1], p[2]};
			r = Math.max(r, dist(g.apply(i, a, x), g.apply(i, b, x)));
		}
		return new float[] {c, r};
	}

	/** The fastest island's speed at {@code t}, blocks a second (a central difference over 0.1 s). */
	private static float speed(OrGeo g, float t) {
		float v = 0f;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			v = Math.max(v, dist(g.pose(i, t - 0.05f).c(), g.pose(i, t + 0.05f).c()) * 10f);
		}
		return v;
	}

	private static float dist(float[] a, float[] b) {
		float dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
		return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
