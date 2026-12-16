package dev.orbital.client.warp;

import dev.orbital.OrbitalMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * FOLD SMOOTHING (Fold round 2, `auto`, 2026-12-06): whether the Fold's early grid (FoldNative's `early`: the grid in place of Distant
 * Horizons' land, or of the far land's past the render distance, and Sodium's sections past 128 cut, from the warp's first frame at 5.5 s
 * instead of from the swell at 18.45 s) is used, decided by the mod for each strike. Kyle: "the mod should know when to use it and when
 * not to use it". AUTO by default; ON and OFF force it (the settings page's row, `/orbital foldearly`, kept as `foldearly=`; the
 * property `-Dorbital.fold.native.early=auto|on|off` wins over what is kept, for testing).
 *
 * <p>AUTO, for each Fold, between the warp's start (5.5 s) and the swell (18.45 s, where Option B's grid takes over in every mode):
 * <ol>
 * <li>A first guess as the warp comes on, from what is known: what the last Fold measured on this PC with the same set-up (kept in
 * `orbital-foldauto.txt` beside the client's settings, so the second strike guesses right); else the PC test's factor (PcCheck, read
 * only) times the real land's ripple peak on its reference (36.5 ms; 0.6 of it without Distant Horizons), the grid if over 1.3 budgets;
 * else (no PC test) the card's frame before the warp x9 with Distant Horizons (x3.5 without), the grid only if over 3 budgets (those frames
 * read 3-4x slow while a frame cap lets the card idle at low clocks). The budget is the frame time of the screen's refresh or the game's
 * frame cap, whichever is lower. When unsure, the real land is measured first.</li>
 * <li>Corrected in the strike from the card's own frame times (GpuFrames' timestamps, taken whether or not the driver asks for them)
 * from 5.9 to 7.2 s: on the real land, its peak (the ripples cost ~1.5x more by 12-16 s than at 6-7 s) over the budget hands over to the
 * grid; on the grid, the real land's peak worked out from it (the grid's cost x1.3 to its peak, x the real land's cost over the grid's,
 * kept per set-up, else ~2 far and ~1.2 fired close) under 0.6 budgets hands back. Then, on the real land, any second whose median passes
 * the budget hands over to the grid (until 17 s). After handing over on the measured real land, if the grid turns out no cheaper (fired
 * close, the zone keeping most land real), it goes back: never slower than OFF.</li>
 * <li>Hysteresis: at most two changes a strike, never back to the grid after the measured grid went back to the real land, and back
 * from the grid only on that first correction.</li>
 * </ol>
 * The handover is Distant Horizons' land dithered into the grid over a second outside the zone kept round the target (inside it the zone
 * does as with ON), on the noise the zone's own handover uses: no pop. Sodium's sections past 128 are cut from the warp's start only if the
 * grid is the first guess (the cut's pop then falls on the warp's first frame, as ON's); otherwise they stay until the swell, as OFF, and
 * a hand back keeps them cut (the grid then stands in only between 128 and Distant Horizons' clip). On the real land the swell's switch
 * to the grid is dithered too, over the second before it. Without Distant Horizons (the far land's grid, drawn from 5.5 s in every mode)
 * AUTO decides only the cut, at the warp's start or on the first correction (a pop, as ON's at 5.5 s). With no grid source (neither
 * Distant Horizons nor the far land's grid) it does nothing.
 *
 * <p>One log line a strike says what it chose, why, and whether it changed.
 */
public final class FoldAuto {
	private FoldAuto() {}

	public enum Mode { AUTO, ON, OFF }

	/** Whether `-Dorbital.fold.native.early` was given: it wins over the kept setting (for testing). */
	public static final boolean PROP = System.getProperty("orbital.fold.native.early") != null;
	/** The setting: AUTO by default (kept by ClientState as `foldearly=`). */
	public static volatile Mode mode = parse(System.getProperty("orbital.fold.native.early", "auto"));

	public static Mode parse(String v) {
		return "on".equals(v) ? Mode.ON : "off".equals(v) ? Mode.OFF : Mode.AUTO;
	}

	/** Testing: the frame-rate target taken as N whatever the screen (`-Dorbital.fold.auto.fps=N`, `mcctl foldnative autofps N|0`); 0 the screen's. */
	public static volatile float fpsOverride = Float.parseFloat(System.getProperty("orbital.fold.auto.fps", "0"));
	/** Testing: a change to `forceTo` (grid or not) at the clock `forceAt` (`mcctl foldnative autoat T grid|real|off`), on top of AUTO's own. */
	public static volatile float forceAt = Float.NaN;
	public static volatile boolean forceTo;
	/** Testing: the kept results not read (`-Dorbital.fold.auto.memory=off`, `mcctl foldnative automemory off`): every strike guesses afresh. */
	public static volatile boolean memoryOn = !"off".equals(System.getProperty("orbital.fold.auto.memory"));

	static final float WARP = 5.5f;
	/** The correction's measuring window (the first frames after the warp's own first-use frames) and when the guard stops. */
	static final float M_FROM = 5.9f, M_TO = 7.2f, GUARD_TO = 17.0f;
	/** The handover's length, s (as the zone's own, FoldNative.KEEP_FADE). */
	static final float FADE = Float.parseFloat(System.getProperty("orbital.fold.native.fade", "1.0")); // (`-Dorbital.fold.native.fade=S`, Fold round 2 `after`)
	/** The real land's and the grid's cost at their ripple peak (12-16 s) over theirs at 6-7 s (fd2-early wB0: 24.6 to 36.5; wE0: 14.1 to 18.4). */
	static final float GROW_REAL = 1.5f, GROW_GRID = 1.3f;
	/**
	 * Over (the real land's projected peak against the budget, to hand over), under (the real land worked out from the grid, to hand back),
	 * and clear (the model's guess, to start on the grid without measuring the real land: 3 budgets, as the frames before the warp can read
	 * 3-4x slow while a frame cap lets the card idle at low clocks; a PC that heavy is over it anyway, and one under it is measured).
	 */
	static final float OVER = 1.0f, UNDER = 0.6f, CLEAR = 3.0f, PC_CLEAR = 1.3f;
	/** The real land's ripple peak on the PC test's reference in Kyle's set-up, card ms (early.md `wB0`, 12-16 s). */
	static final float REF_REAL = 36.5f;
	/** The ripples' warp's cost over the frame before it, the real land (with Distant Horizons; without). */
	static final float M_DH = 9f, M_FAR = 3.5f;

	// ---- this strike ----
	private static int gen;
	private static boolean live, decided, dh, source, logged, corrected;
	/** Whether the grid is wanted now (the target state); when the share last started moving, and from what. */
	private static boolean grid;
	private static float fadeAt = -100f, fadeFrom = 1f;
	/** Whether Sodium's sections past 128 are cut before the swell (decided at the warp's start, kept). */
	private static boolean cut;
	private static int changes;
	private static boolean lockReal, backAllowed = true, checkGrid;
	private static float realBefore = Float.NaN, checkFrom;
	private static String why = "", first = "", changed = "";
	private static float budget = 16.7f, fps = 60f, dist;
	private static float lastT = -1f;

	// ---- frames taken in (strike clock, card ms) ----
	private static final int N = 4096;
	private static final float[] FT = new float[N], FMS = new float[N];
	private static int fn;
	/** The first guess and each change's clock and state, to tell which state a frame (taken in a few frames late) was drawn in. */
	private static boolean initGrid;
	private static final float[] CT = new float[4];
	private static final boolean[] CG = new boolean[4];
	private static int cn;
	/** When the medians were last worked out (every quarter second, not every frame). */
	private static float evalAt = -100f;
	private static float realPeak = Float.NaN, gridPeak = Float.NaN, realM = Float.NaN, gridM = Float.NaN;
	private static boolean realProjected;

	/** Whether AUTO is deciding (no forced mode). */
	private static boolean auto() {
		return mode == Mode.AUTO;
	}

	/** The strike announced (FoldWarp.begin). */
	public static void begin() {
		gen++;
		live = true;
		decided = false;
		corrected = false;
		logged = false;
		grid = false;
		cut = false;
		fadeAt = -100f;
		fadeFrom = 1f;
		changes = 0;
		lockReal = false;
		backAllowed = true;
		checkGrid = false;
		realBefore = Float.NaN;
		why = first = changed = "";
		fn = 0;
		cn = 0;
		evalAt = -100f;
		realPeak = gridPeak = realM = gridM = Float.NaN;
		realProjected = false;
		lastT = -1f;
		dev.orbital.client.GpuFrames.want = true;
	}

	/** The strike over (FoldWarp.end): the line said if it wasn't, the results kept. */
	public static void end() {
		if (live && !logged) {
			say();
		}
		live = false;
		dev.orbital.client.GpuFrames.want = false;
	}

	/** GpuFrames' tag for a frame: this strike and its clock. */
	public static long tag() {
		if (!live) {
			return Long.MIN_VALUE;
		}
		return ((long) gen << 32) | (Float.floatToRawIntBits(WorldWarp.params()[3]) & 0xFFFFFFFFL);
	}

	/** GpuFrames: a frame's card time came back (its tag from {@link #tag}). Render thread. */
	public static void gpu(long tag, double ms) {
		if (!live || tag == Long.MIN_VALUE || (int) (tag >>> 32) != gen || !(ms > 0)) {
			return;
		}
		float t = Float.intBitsToFloat((int) tag);
		if (fn < N) {
			FT[fn] = t;
			FMS[fn] = (float) ms;
			fn++;
		}
	}

	/** The state a frame at clock t was drawn in: 1 the grid, 0 the real land, -1 handing over (or just after a change: left out). */
	private static int stateAt(float t) {
		if (!decided) {
			return -1;
		}
		boolean g = initGrid;
		if (initGrid && t < WARP + FADE + 0.3f) {
			return -1; // (the first guess's own handover)
		}
		for (int i = 0; i < cn; i++) {
			if (t >= CT[i]) {
				if (t < CT[i] + FADE + 0.3f) {
					return -1;
				}
				g = CG[i];
			}
		}
		return g ? 1 : 0;
	}

	private static boolean fading(float t) {
		return stateAt(t) < 0;
	}

	/** The median card ms of this strike's frames with clock in [a, b), of the state `g` (null either), outside handovers; NaN if under `least`. */
	private static float median(float a, float b, Boolean g, int least) {
		float[] v = new float[fn];
		int n = 0;
		for (int i = 0; i < fn; i++) {
			if (FT[i] >= a && FT[i] < b && (g == null || stateAt(FT[i]) == (g ? 1 : 0))) {
				v[n++] = FMS[i];
			}
		}
		if (n < least) {
			return Float.NaN;
		}
		Arrays.sort(v, 0, n);
		return v[n / 2];
	}

	/** Each strike frame (FoldWarp.frame, after the warp's params are set). Render thread. */
	public static void frame() {
		if (!live) {
			return;
		}
		float t = WorldWarp.params()[3];
		if (lastT >= 0f && t < lastT - 1f) {
			// (the clock went back: a skip or a held clock; a fresh start of the decision)
			decided = false;
			corrected = false;
			changes = 0;
			cn = 0;
			fadeAt = -100f;
			evalAt = -100f;
		}
		lastT = t;
		if (!auto()) {
			grid = mode == Mode.ON;
			cut = grid;
			fadeAt = -100f;
			if (!decided && t >= WARP - 0.1f) {
				decided = true;
				context();
				why = "forced " + mode.name();
			}
			return;
		}
		if (!decided && t >= WARP - 0.1f) {
			guess(t);
		}
		if (!decided) {
			return;
		}
		if (!Float.isNaN(forceAt) && t >= forceAt && grid != forceTo) {
			change(t, forceTo, "forced at " + forceAt + " s (testing)");
			forceAt = Float.NaN;
		}
		if (!source || t >= FoldNative.nearFrom) {
			if (t >= FoldNative.nearFrom + 0.5f && !logged) {
				say();
			}
			return;
		}
		if (t >= M_TO && changes == 0 && !corrected) {
			corrected = true;
			correct(t);
		}
		if (t - evalAt < 0.25f && t >= evalAt) {
			return;
		}
		evalAt = t;
		peaks(t);
		if (!grid && t >= M_TO + 0.2f && t < GUARD_TO && changes < 2 && !lockReal) {
			float m = median(t - 1f, t, Boolean.FALSE, 12);
			float lim = changes == 0 ? budget : 1.2f * budget;
			if (m > lim) {
				realBefore = m;
				change(t, true, String.format(Locale.ROOT, "the real land's last second %.1f ms > %.1f", m, lim));
				checkGrid = dh;
				checkFrom = t + FADE + 0.3f;
			}
		}
		if (checkGrid && grid && t >= checkFrom + 1f) {
			checkGrid = false;
			float m = median(checkFrom, t, Boolean.TRUE, 12);
			if (m > 0.95f * realBefore) {
				lockReal = true;
				change(t, false, String.format(Locale.ROOT, "the grid %.1f ms no cheaper than the real land %.1f", m, realBefore));
			}
		}
	}

	/** The first guess, as the warp comes on. */
	private static void guess(float t) {
		decided = true;
		context();
		if (!source) {
			grid = false;
			cut = false;
			initGrid = false;
			first = "no grid source (neither Distant Horizons' land read nor the far land's grid): nothing done";
			return;
		}
		float rr = ratio();
		Kept k = memoryOn ? KEPT.get(key()) : null;
		if (k != null && k.real > 0f) {
			// (a measured peak against the budget itself, as the correction and the guard in the strike)
			grid = k.real > budget;
			first = String.format(Locale.ROOT, "kept: the real land's peak %.1f ms %s the budget %.1f (%.0f fps)", k.real, grid ? ">" : "<=", budget, fps);
		} else if (k != null && k.grid > 0f) {
			float est = k.grid * rr;
			grid = est >= UNDER * budget;
			first = String.format(Locale.ROOT, "kept: the grid's peak %.1f ms, the real land's ~%.1f %s %.1f", k.grid, est, grid ? ">=" : "<", UNDER * budget);
		} else {
			// (the PC test first: it times its draws with the card's clocks raised, by design. The real land's ripple peak on the reference
			// (Kyle's set-up: 4070 SUPER, 2560x1366, Distant Horizons 256 chunks, RD 16) is ~36.5 ms (early.md `wB0`, 12-16 s); the PC test's
			// factor scales it (at 1280x720 RD 8 the factor 0.435 gives 15.9, measured 16.0); 0.6 of it without Distant Horizons (14.5 x 1.5
			// against 36.5). The grid if that is over 1.3 budgets; when unsure, the real land is measured first.)
			dev.orbital.uplink.PcFit.Pc pc = dev.orbital.client.PcCheck.pc();
			float f = pc != null && pc.factor() > 0f && Float.isFinite(pc.factor()) ? pc.factor() : Float.NaN;
			if (!Float.isNaN(f)) {
				float est = REF_REAL * f * (dh ? 1f : 0.6f);
				grid = est > PC_CLEAR * budget && gain() >= 0.1f;
				first = String.format(Locale.ROOT, "the PC test: factor %.2f x %.1f = the real land's peak ~%.1f %s %.1f (%.0f fps x %.1f)", f, REF_REAL * (dh ? 1f : 0.6f),
						est, grid ? ">" : "<=", PC_CLEAR * budget, fps, PC_CLEAR);
			} else {
				// (no PC test: the card's frame before the warp x what the ripples' warp makes of the real land, against 3 budgets, as those
				// frames can read 3-4x slow while a frame cap lets the card idle at low clocks (a 4070 SUPER at 480-1155 MHz, `aL2`, `aL4`))
				float base = median(1.5f, WARP - 0.2f, null, 10);
				String from = "the frames before the warp";
				if (Float.isNaN(base)) {
					base = 4f;
					from = "nothing measured: the reference's";
				}
				float est = base * (dh ? M_DH : M_FAR);
				grid = est > CLEAR * budget && gain() >= 0.1f;
				first = String.format(Locale.ROOT, "model: %.1f ms a frame (%s) x %.1f = the real land's ~%.1f %s %.1f (%.0f fps x %.1f)", base, from,
						dh ? M_DH : M_FAR, est, grid ? ">" : "<=", CLEAR * budget, fps, CLEAR);
			}
		}
		cut = grid;
		initGrid = grid;
		cn = 0;
		// (Fold round 2, `after`, Kyle: "it sort of snaps into a less detailed version of the world": the first guess's grid comes in over
		// FADE too, Distant Horizons' land dithered out and Sodium's band swept in from its reach to `near`, as a later handover does)
		fadeAt = grid ? t : -100f;
		fadeFrom = 1f;
		why = (grid ? "grid" : "real land") + " at " + String.format(Locale.ROOT, "%.1f", t) + " s (" + first + ")";
	}

	/** What the decision goes by: Distant Horizons or not, a grid source, the frame budget, the player's distance from the target at the fire. */
	private static void context() {
		dh = dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons");
		source = FoldNative.on && FoldNative.standsIn() && (dh || FoldFar.usable());
		fps = target();
		budget = 1000f / fps;
		float[] p = WorldWarp.params();
		dist = (float) Math.hypot(p[12] - p[0], p[14] - p[2]);
	}

	/** The first correction, from the frames of 5.9 to 7.2 s. */
	private static void correct(float t) {
		if (grid) {
			float m = median(M_FROM, M_TO, Boolean.TRUE, 12);
			gridM = m;
			if (Float.isNaN(m)) {
				return;
			}
			float est = m * GROW_GRID * ratio();
			if (est < UNDER * budget) {
				backAllowed = false;
				lockReal = true;
				change(t, false, String.format(Locale.ROOT, "the grid %.1f ms, the real land's peak ~%.1f < %.1f", m, est, UNDER * budget));
			}
		} else {
			float m = median(M_FROM, M_TO, Boolean.FALSE, 12);
			realM = m;
			if (Float.isNaN(m)) {
				return;
			}
			float est = m * GROW_REAL;
			if (est > OVER * budget && gain() >= 0.1f) {
				realBefore = m;
				change(t, true, String.format(Locale.ROOT, "the real land %.1f ms, its peak ~%.1f > %.1f", m, est, OVER * budget));
				checkGrid = dh;
				checkFrom = t + FADE + 0.3f;
				if (Float.isNaN(realPeak) || realPeak < est) {
					// (what is kept: the peak it would have reached, not the 6-7 s frames it was measured on)
					realPeak = est;
					realProjected = true;
				}
			}
		}
	}

	private static void change(float t, boolean toGrid, String reason) {
		fadeFrom = share(t);
		fadeAt = t;
		grid = toGrid;
		changes++;
		if (cn < CT.length) {
			CT[cn] = t;
			CG[cn] = toGrid;
			cn++;
		}
		if (!dh) {
			// (without Distant Horizons the cut follows the handover: Sodium's band sweeps in or out over FADE (FoldNative.seam))
			cut = toGrid;
		}
		changed += (changed.isEmpty() ? "" : "; ") + "to " + (toGrid ? "grid" : "real land") + String.format(Locale.ROOT, " at %.1f s (", t) + reason + ")";
	}

	/** The largest one-second median of each state, 6-16 s (the zone's end), for what is kept. */
	private static void peaks(float t) {
		if (t < M_FROM + 1f || t > 16f || fading(t)) {
			return;
		}
		float m = median(t - 1f, t, grid, 12);
		if (Float.isNaN(m)) {
			return;
		}
		if (grid) {
			gridPeak = Float.isNaN(gridPeak) ? m : Math.max(gridPeak, m);
		} else {
			if (realProjected) {
				realPeak = m;
				realProjected = false;
			}
			realPeak = Float.isNaN(realPeak) ? m : Math.max(realPeak, m);
		}
	}

	/** The share of the grid's gain left fired close: the zone keeps the land within ~240 of the target real (fd2-early: far ~0.5, ~130 off ~0.18). */
	private static float gain() {
		if (!dh) {
			return 0.3f;
		}
		return 0.18f + 0.32f * Math.min(Math.max((dist - 150f) / 250f, 0f), 1f);
	}

	/** The real land's cost over the grid's: kept for this set-up when both were measured, else from {@link #gain}. */
	private static float ratio() {
		Kept k = memoryOn ? KEPT.get(key()) : null;
		if (k != null && k.real > 0f && k.grid > 0f) {
			return Math.max(1f, k.real / k.grid);
		}
		return 1f / (1f - gain());
	}

	/** The frame-rate target: the screen's refresh, or the game's frame cap (or vsync's refresh) if lower; 60 if neither is known. */
	static float target() {
		if (fpsOverride > 0f) {
			return fpsOverride;
		}
		float hz = 0f;
		try {
			Minecraft mc = Minecraft.getInstance();
			var mon = mc.getWindow().findBestMonitor();
			if (mon != null && mon.currentMode() != null) {
				hz = mon.currentMode().getRefreshRate();
			}
			int cap = mc.options.framerateLimit().get();
			if (cap > 0 && cap < net.minecraft.client.Options.UNLIMITED_FRAMERATE_CUTOFF) {
				hz = hz > 0f ? Math.min(hz, cap) : cap;
			}
		} catch (Throwable ignored) {
			// (no window yet)
		}
		return hz > 10f ? hz : 60f;
	}

	// ---- what FoldNative asks each frame (render thread) ----

	/** Whether the grid is drawn before the swell (on it, handing over, or standing in between the cut and Distant Horizons' clip). */
	static boolean gridEarly(float t) {
		if (!auto()) {
			return mode == Mode.ON || share(t) < 1f;
		}
		if (!decided || !source) {
			return share(t) < 1f;
		}
		return grid || cut || share(t) < 1f;
	}

	/** Whether Sodium's sections past `near` are cut before the swell. */
	static boolean cutEarly() {
		if (!auto()) {
			return mode == Mode.ON;
		}
		return decided && source && cut;
	}

	/** Distant Horizons' share of its land outside the zone kept round the target: 1 all its own, 0 all the grid's. */
	static float share(float t) {
		float s;
		if (!auto()) {
			// (ON: the grid from the warp's start, faded in over FADE (Fold round 2, `after`); OFF: none before the swell)
			s = mode == Mode.ON ? 1f - Math.min(Math.max((t - WARP) / FADE, 0f), 1f) : 1f;
		} else if (!decided || !source) {
			s = 1f;
		} else {
			float to = grid ? 0f : 1f;
			float u = Math.min(Math.max((t - fadeAt) / FADE, 0f), 1f);
			s = fadeFrom + (to - fadeFrom) * u;
			if (t < fadeAt) {
				s = fadeFrom;
			}
		}
		float sw = FoldNative.nearFrom;
		if (t >= sw - FADE) {
			// (the swell's own switch to the grid dithered over the second before it, when on the real land)
			s = Math.min(s, Math.min(Math.max((sw - t) / FADE, 0f), 1f));
		}
		return s;
	}

	/** Whether the zone round the target applies (the grid is the first guess, or handed over to). */
	static boolean zone() {
		return auto() ? decided && source : mode == Mode.ON;
	}

	// ---- the log line, and what is kept ----

	private static void say() {
		logged = true;
		if (!decided) {
			return;
		}
		if (auto() && source) {
			String key = key();
			Kept k = KEPT.getOrDefault(key, new Kept());
			if (!Float.isNaN(realPeak)) {
				k.real = realPeak;
			}
			if (!Float.isNaN(gridPeak)) {
				k.grid = gridPeak;
			}
			if (k.real > 0f || k.grid > 0f) {
				KEPT.put(key, k);
				save();
			}
		}
		OrbitalMod.LOGGER.info("[warp] Fold smoothing {}: {}{}; measured real land {} grid {} (peaks, ms; budget {} ms, {} fps; fired {} off; {})",
				mode.name().toLowerCase(Locale.ROOT), auto() ? why : "forced " + mode.name(), changed.isEmpty() ? ", kept to the swell" : "; then " + changed,
				fmt(realPeak) + (realProjected ? " (projected)" : ""), fmt(gridPeak), fmt(budget), Math.round(fps), Math.round(dist), key());
	}

	private static String fmt(float v) {
		return Float.isNaN(v) ? "-" : String.format(Locale.ROOT, "%.1f", v);
	}

	/** The set-up the kept results are for: Distant Horizons and its reach or not, the render distance, the picture's size, fired close or far. */
	private static String key() {
		Minecraft mc = Minecraft.getInstance();
		var t = mc.gameRenderer.mainRenderTarget();
		int rd = mc.options.getEffectiveRenderDistance();
		String land = dh ? "dh" + Math.round(DhWarp.reachNow() / 16f) : "far";
		return land + "-rd" + rd + "-" + (t == null ? 0 : t.width) + "x" + (t == null ? 0 : t.height) + "-" + (dist < 300f ? "close" : "far");
	}

	private static final class Kept {
		float real, grid;
	}

	private static final Map<String, Kept> KEPT = load();

	private static Path file() {
		return dev.orbital.platform.Services.PLATFORM.configDir().resolve("orbital-foldauto.txt");
	}

	private static Map<String, Kept> load() {
		Map<String, Kept> m = new LinkedHashMap<>();
		try {
			Path f = file();
			if (Files.exists(f)) {
				for (String line : Files.readAllLines(f)) {
					String[] kv = line.split("=", 2);
					if (kv.length == 2 && !line.startsWith("#")) {
						String[] v = kv[1].split(",");
						Kept k = new Kept();
						k.real = Float.parseFloat(v[0]);
						k.grid = v.length > 1 ? Float.parseFloat(v[1]) : 0f;
						m.put(kv[0].trim(), k);
					}
				}
			}
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: the Fold smoothing's kept results could not be read ({}): guessed afresh", t.toString());
		}
		return m;
	}

	private static void save() {
		try {
			List<String> lines = new ArrayList<>();
			lines.add("# The Fold smoothing's last measurements on this PC (FoldAuto): set-up = the real land's peak, the grid's peak (card ms; 0 not measured)");
			for (Map.Entry<String, Kept> e : KEPT.entrySet()) {
				lines.add(e.getKey() + "=" + String.format(Locale.ROOT, "%.2f,%.2f", e.getValue().real, e.getValue().grid));
			}
			Path f = file();
			Path next = f.resolveSibling("orbital-foldauto.txt.new");
			Files.write(next, lines);
			Files.move(next, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: the Fold smoothing's results could not be kept ({})", t.toString());
		}
	}

	/** Forgets what was kept (`mcctl foldnative autoforget`). */
	public static void forget() {
		KEPT.clear();
		save();
	}

	public static String describe() {
		float t = live ? WorldWarp.params()[3] : -1f;
		return "smoothing " + mode.name().toLowerCase(Locale.ROOT) + (PROP ? " (property)" : "") + " live " + live + " decided " + decided + " source " + source
				+ " grid " + grid + " cut " + cut + " share " + (live ? String.format(Locale.ROOT, "%.2f", share(t)) : "-") + " changes " + changes
				+ " budget " + fmt(budget) + " real " + fmt(realPeak) + " gridpeak " + fmt(gridPeak) + " frames " + fn + " key " + (decided ? key() : "-")
				+ " why [" + why + "] changed [" + changed + "]";
	}
}
