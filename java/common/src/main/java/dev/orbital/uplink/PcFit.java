package dev.orbital.uplink;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How well this PC plays each laser (the port's own: Horizon has none). Plain Java, no game classes, so the unit tests hold
 * every rule here.
 *
 * <p>A short offscreen test (client/PcCheck: a smoke march like the strike passes', drawn at the player's own resolution and
 * timed by the card's own clock) says how much slower than the reference this PC draws: its `factor`, 1 for the reference, an
 * RTX 4070 SUPER at 2560 x 1366, where every laser's frame time was measured in the owner's own set-up (Sodium, Iris without a
 * pack, Distant Horizons, render distance 16, QUALITY FAST, fired from ~400 blocks off and high up: the perf loop's re-sweep,
 * java/docs/round-2026-12-01-port/resweep.md). Its score is 100 / factor: the reference scores 100, a PC twice as fast at the
 * player's resolution 200. A laser's frame time here is guessed as its reference time times the factor (the strike passes are
 * drawn by the card, pixel by pixel: the factor carries the card's speed and the screen's size together).
 *
 * <p>From that: QUALITY recommended ({@link #recommend}), a laser badged MAY STUTTER where its guess is under 30 frames a second,
 * and [warn] a warning card on the wheel before it loads where it is clearly bad (any laser guessed under 20 frames a second on a
 * weak PC: the score under 40, or under 20 when the score is only guessed from the card's name). Nothing is locked for being
 * slow: the card offers LOAD ANYWAY and BACK (Warn, UplinkState.warning).
 */
public final class PcFit {
	private PcFit() {}

	/** How heavy a laser is to draw, from its reference frame time (LIGHT up to 12 ms, MEDIUM up to 25, HEAVY past that). */
	public enum Cost {
		LIGHT, MEDIUM, HEAVY
	}

	/** What the wheel says of a laser on this PC: nothing, MAY STUTTER, or [warn] MAY STRUGGLE (badged, and a warning card before it loads). */
	public enum Fit {
		OK, STUTTER, WARN
	}

	/** Where the test stands. */
	public enum State {
		/** Never tested on this card. */
		UNTESTED,
		/** Being tested now (two or three seconds). */
		TESTING,
		/** Tested (or guessed from the card's name, `estimated`). */
		DONE
	}

	/** QUALITY's three tiers, as the settings page's QUALITY row has them. */
	public static final int FULL = 0, FAST = 1, PERFORMANCE = 2;
	public static final String[] TIERS = {"FULL", "FAST", "PERFORMANCE"};

	/** The score at and over which FULL is recommended (twice the reference's speed at the player's resolution), and under which PERFORMANCE is. */
	public static final float FULL_SCORE = 200f, FAST_SCORE = 40f;
	/** Under this score a PC is weak: its slowest lasers warn before they load. Under WEAK_SCORE_GUESSED when the score is a guess from the card's name. */
	public static final float WEAK_SCORE = 40f, WEAK_SCORE_GUESSED = 20f;
	/** A laser is badged at a guess of this frame time or more (under 30 frames a second), and on a weak PC warns at WARN_MS (under 20). */
	public static final float STUTTER_MS = 1000f / 30f, WARN_MS = 50f;
	/** The reference's pixels (2560 x 1366). */
	public static final float REF_PIXELS = 2560f * 1366f;

	/**
	 * Each laser's frame time on the reference, ms (LaserUi.refMs): the worst 2 s window's mean frame over its strike (the
	 * re-sweep of 2026-12-01, QUALITY FAST, capped at 120 frames a second: 8.3 is the cap, so the lightest are lighter still),
	 * the Colossi's after its burst's pieces moved to the CPU (colossi-perf.md). The Fold's is its far land under the world warp
	 * with Distant Horizons at 256 chunks, which is most of its cost. A key the table does not know is taken as MEDIUM.
	 */
	public static float refMs(String key) {
		return LaserUi.of(key).refMs();
	}

	public static Cost cost(String key) {
		float ms = refMs(key);
		return ms <= 12f ? Cost.LIGHT : ms <= 25f ? Cost.MEDIUM : Cost.HEAVY;
	}

	/**
	 * The lasers whose passes QUALITY FAST draws a half-size stage for (passes.txt's `half` column, by PassList: the same fact the
	 * client draws by, client/fx/Looks.hasHalf): FULL draws their smoke at full size, at a cost.
	 */
	public static boolean hasHalfStage(String key) {
		return LaserUi.of(key).halfStage();
	}

	/**
	 * The lasers drawn partly as the world's own land bent (a world warp: passes.txt's `warp` column, by PassList, as the client's
	 * Look.warp), which stays still under an Iris shader pack (WorldWarp.underShaderPack).
	 */
	public static boolean bendsLand(String key) {
		return LaserUi.of(key).bendsLand();
	}

	/** The score for a factor (100 / factor; NaN when it is not known). */
	public static float score(float factor) {
		return factor > 0f && Float.isFinite(factor) ? 100f / factor : Float.NaN;
	}

	/** The factor from the test: its time a pixel here, the pixels drawn (the player's screen), and the reference's time a pixel. */
	public static float factor(double nsPerPixel, double pixels, double refNsPerPixel) {
		if (!(nsPerPixel > 0) || !(pixels > 0) || !(refNsPerPixel > 0)) {
			return Float.NaN;
		}
		return (float) (nsPerPixel * pixels / (refNsPerPixel * REF_PIXELS));
	}

	/** The factor from a guess of the card's speed against the reference's (1 the same card), at `pixels`. */
	public static float factorOfSpeed(float speed, double pixels) {
		if (!(speed > 0f) || !(pixels > 0)) {
			return Float.NaN;
		}
		return (float) (pixels / REF_PIXELS / speed);
	}

	/** QUALITY recommended for a score: FULL at FULL_SCORE and over, FAST at FAST_SCORE and over, else PERFORMANCE; -1 when unknown. */
	public static int recommend(float score) {
		if (Float.isNaN(score)) {
			return -1;
		}
		return score >= FULL_SCORE ? FULL : score >= FAST_SCORE ? FAST : PERFORMANCE;
	}

	/**
	 * What the very first PC test sets QUALITY to on a fresh install (QUALITY never chosen, no test kept): `want` (recommend's) only
	 * when it is lighter than `now`, so a weak PC starts on PERFORMANCE; never heavier: a strong PC is recommended FULL (APPLY on the
	 * settings page) and stays on the default FAST until the player chooses (the rc check of 2026-12-07 found FAST turned to FULL by
	 * itself). -1: QUALITY left as it is.
	 */
	public static int firstPick(int want, int now) {
		return want >= 0 && want > now ? want : -1;
	}

	/**
	 * Whether a kept settings file counts QUALITY as the player's own choice. `touchedLine` is its `qualitytouched=` value, or null when
	 * it has none: a file written before the PC test (2026-12-03), whose QUALITY, FAST as much as any other, is what the player had and is
	 * never changed by the test. With the line, what it says ("1": chosen).
	 */
	public static boolean qualityChosen(String touchedLine) {
		return touchedLine == null || touchedLine.equals("1");
	}

	/**
	 * Whether a kept file's QUALITY FULL was set by the first PC test of a build before 2026-12-08 and not by the player: FULL, not
	 * chosen (`qualitytouched=0`), a test kept. Those builds' first test raised FAST to FULL by itself; FULL is never picked so now, so
	 * such a file goes back to the FAST it held.
	 */
	public static boolean oldFirstPickToFull(boolean full, String touchedLine, boolean testKept) {
		return full && "0".equals(touchedLine) && testKept;
	}

	/** A laser's frame time guessed on this PC, ms (NaN when the PC is not known). */
	public static float guessMs(String key, float factor) {
		return Float.isFinite(factor) && factor > 0f ? refMs(key) * factor : Float.NaN;
	}

	/** Whether a PC of this score is weak (its slowest lasers warn); `guessed` when the score is a guess from the card's name. */
	public static boolean weak(float score, boolean guessed) {
		return !Float.isNaN(score) && score < (guessed ? WEAK_SCORE_GUESSED : WEAK_SCORE);
	}

	/**
	 * What the wheel says of laser `key` on a PC drawing `factor` times slower than the reference: [warn] WARN for any laser
	 * guessed at WARN_MS or more (under 20 frames a second) on a weak PC ({@link #warns}); STUTTER for any laser guessed at
	 * STUTTER_MS or more; else OK. Nothing (OK) while the PC is not known.
	 */
	public static Fit fit(String key, float factor, boolean guessed) {
		float ms = guessMs(key, factor);
		if (Float.isNaN(ms)) {
			return Fit.OK;
		}
		if (warns(key, factor, guessed)) {
			return Fit.WARN;
		}
		return ms >= STUTTER_MS ? Fit.STUTTER : Fit.OK;
	}

	/**
	 * [warn] Whether picking laser `key` shows the warning card first: its guess is under 20 frames a second (WARN_MS) and the PC
	 * is weak. Any laser, not only the HEAVY ones the old lock took: a card the player can wave through costs little, and what
	 * the player feels is the frame rate, not the class. Never on a PC that is not weak: there the slowest guesses (the Fold's,
	 * measured with Distant Horizons at 256 chunks) are worst cases the owner plays through, and MAY STUTTER says enough.
	 */
	public static boolean warns(String key, float factor, boolean guessed) {
		float ms = guessMs(key, factor);
		return !Float.isNaN(ms) && ms >= WARN_MS && weak(score(factor), guessed);
	}

	/** [warn] Laser `key`'s frame rate guessed on this PC, as said: whole under 10, else to the nearest 5; at least 1 (0: not known). */
	public static int aboutFps(String key, float factor) {
		float ms = guessMs(key, factor);
		if (!(ms > 0f)) {
			return 0;
		}
		float fps = 1000f / ms;
		return Math.max(1, fps < 10f ? Math.round(fps) : 5 * Math.round(fps / 5f));
	}

	/** [warn] The warning card for laser `key` on this PC, where it warns (null: it does not). */
	public static Warn struggle(Pc pc, String key) {
		if (pc == null || !pc.known() || !warns(key, pc.factor(), pc.guessed())) {
			return null;
		}
		String head = Warn.STRUGGLES + " \u00b7 " + Warn.ABOUT + aboutFps(key, pc.factor()) + Warn.FPS + (pc.guessed() ? " \u00b7 " + Warn.GUESSED : "");
		String card = pc.gpu() == null ? "UNKNOWN CARD" : pc.gpu();
		String about = pc.guessed() ? "THE PC TEST COULD NOT TIME THIS CARD: GUESSED FROM ITS NAME \u00b7 " + card : "SCORE " + Math.round(pc.score()) + " \u00b7 " + card;
		return new Warn(Warn.Kind.STRUGGLE, head, Warn.EXPECT, about, true, true);
	}

	/** The wheel's view of this PC (Ctx.pc): null while there is none (Horizon's wheel, the goldens). */
	public record Pc(State state, float factor, boolean guessed, String gpu, String said, boolean unseen) {
		public float score() {
			return PcFit.score(factor);
		}

		public int recommend() {
			return PcFit.recommend(score());
		}

		public boolean known() {
			return Float.isFinite(factor) && factor > 0f;
		}

		public Fit fit(String key) {
			return PcFit.fit(key, factor, guessed);
		}
	}

	// ---- the plate's notes ----

	public static final String STRUGGLE_NOTE = "MAY STRUGGLE ON THIS PC", STUTTER_NOTE = "MAY STUTTER ON THIS PC",
			PACK_NOTE = "WITH A SHADER PACK ON THE LAND STAYS STILL",
			LOW_MEMORY_NOTE = "LOW MEMORY: GIVE MINECRAFT 3 GB OR MORE", SHORT_MEMORY_NOTE = "LOW MEMORY: GIVE MINECRAFT MORE",
			LOW_CARD_NOTE = "LOW VIDEO MEMORY: LOWER RENDER DISTANCE",
			OPENGL_NOTE = "EFFECTS NEED OPENGL: VIDEO SETTINGS > GRAPHICS API";

	/**
	 * Under this much free video memory (MiB, where the driver says) the medium and heavy lasers' plates say so (LOW_CARD_NOTE). A
	 * strike's own pictures, tables and programs hold 25-60 MB of the card (docs/round-2026-12-03-lowspec/lowspec.md); with less
	 * than this free the driver starts moving the game's own buffers out to the PC's memory, which stutters, or fails.
	 */
	public static final int LOW_CARD_MIB = 300;

	/**
	 * Under this much Java heap (MiB) the medium and heavy lasers' plates say so (LOW_MEMORY_NOTE). Measured 2026-12-03
	 * (docs/round-2026-12-03-bare/memory.md): the heavy strikes' live heap after a collection reaches ~1.2 GB in the game alone and
	 * ~2.4 GB with Sodium and Distant Horizons, so a launcher's 2 GB runs out of room.
	 */
	public static final int LOW_HEAP_MIB = 2900;

	/**
	 * What the plate says of laser `key` at its foot, most important first (the plate sets as many as fit on its two lines):
	 * whether this PC plays it, what the view settings won't show (`far`, the existing line), the QUALITY recommended for it where
	 * it differs from the one chosen, what a shader pack changes, its stark flashes while on, and that terrain damage is on.
	 */
	public static List<String> notes(Ctx c, String key, Catalog.Far far) {
		List<String> out = new ArrayList<>();
		if (c.noOpenGl) {
			out.add(OPENGL_NOTE);
		}
		// (played safe after the last session ended in it, or waiting for memory: client/SafeMode)
		String safe = c.safeNote != null ? c.safeNote.apply(key) : null;
		if (safe != null) {
			out.add(safe);
		}
		Pc pc = c.pc;
		if (pc != null && pc.known()) {
			Fit f = pc.fit(key);
			if (f == Fit.WARN) {
				out.add(STRUGGLE_NOTE + ": ABOUT " + aboutFps(key, pc.factor()) + " FPS"); // [warn]
			} else if (f == Fit.STUTTER) {
				out.add(STUTTER_NOTE);
			}
		}
		if (c.notes && cost(key) != Cost.LIGHT) {
			if (c.heapMiB > 0 && c.heapMiB < LOW_HEAP_MIB) {
				out.add(LOW_MEMORY_NOTE);
			} else if (c.heapShort) {
				// (a bigger heap that has still run short lately: its land was paced for it, HeapPressure)
				out.add(SHORT_MEMORY_NOTE);
			}
			if (c.cardFreeMiB >= 0 && c.cardFreeMiB < LOW_CARD_MIB) {
				out.add(LOW_CARD_NOTE);
			}
		}
		if (far != null) {
			out.add(far.label());
		}
		if (pc != null && pc.known()) {
			int want = pc.recommend();
			int now = c.lite ? PERFORMANCE : c.fast ? FAST : FULL;
			// (PERFORMANCE changes only the World Eater; FULL against FAST only the lasers with a half-size stage)
			if (now != PERFORMANCE && want == PERFORMANCE && LaserUi.of(key).lite()) {
				out.add("QUALITY PERFORMANCE RECOMMENDED");
			} else if (now == FULL && want >= FAST && hasHalfStage(key)) {
				out.add("QUALITY FAST RECOMMENDED");
			}
		}
		if (!c.notes) {
			return out;
		}
		if (c.shaderPack && bendsLand(key)) {
			out.add(PACK_NOTE);
		}
		if (c.impact > 0) {
			// (what its own row calls the switch: the Rod's and the Convergence's IMPACT FRAMES, the Six Stars' and the Colossi's FLASHES)
			UplinkState.Row own = LaserUi.of(key).own();
			if (own == UplinkState.Row.IMPACT) {
				out.add("STARK FLASHES: IMPACT FRAMES OFF IF PHOTOSENSITIVE");
			} else if (own == UplinkState.Row.FLASH) {
				out.add("STARK FLASHES: FLASHES SOFT IF PHOTOSENSITIVE");
			}
		}
		// (no note that terrain damage changes the land for good: a player who turned it on expects that; the owner 2026-12-12)
		return out;
	}

	// ---- a guess from the card's name (when the test can't run: no timestamps, the test's shader failed) ----

	private static final Pattern NV = Pattern.compile("(GTX|RTX)\\s*(\\d{2})(\\d{2})"), AMD = Pattern.compile("RX\\s*(\\d)(\\d)(\\d)0"),
			AMD_OLD = Pattern.compile("RX\\s*[45]\\d0\\b"), ARC = Pattern.compile("ARC.*?\\b([AB])(\\d)\\d\\d"), APPLE = Pattern.compile("APPLE M(\\d)");

	/**
	 * A rough guess of a card's speed against the reference's (1: an RTX 4070 SUPER), from its name and whether it is
	 * integrated: the generation and tier read from the model number, a little more for SUPER and Ti. Only a fallback and
	 * context: the test's measurement is what counts.
	 */
	public static float speedOfName(String name, boolean integrated) {
		String n = name == null ? "" : name.toUpperCase(Locale.ROOT);
		if (n.contains("LLVMPIPE") || n.contains("SOFTPIPE") || n.contains("SWIFTSHADER") || n.contains("SOFTWARE")) {
			return 0.01f;
		}
		float plus = n.contains("SUPER") || n.contains(" TI") || n.contains("XT") ? 1.1f : 1f;
		Matcher m = NV.matcher(n);
		if (m.find()) {
			int gen = Integer.parseInt(m.group(2)), tier = Integer.parseInt(m.group(3));
			float g = switch (gen) {
				case 9 -> 0.25f;
				case 10 -> 0.4f;
				case 16 -> 0.45f;
				case 20 -> 0.55f;
				case 30 -> 0.75f;
				case 40 -> 0.95f;
				case 50 -> 1.1f;
				default -> gen > 50 ? 1.3f : 0.3f;
			};
			return g * tierOf(tier / 10) * plus;
		}
		m = AMD.matcher(n);
		if (m.find()) {
			int gen = Integer.parseInt(m.group(1)), tier = Integer.parseInt(m.group(2));
			float g = switch (gen) {
				case 5 -> 0.45f;
				case 6 -> 0.7f;
				case 7 -> 0.95f;
				case 9 -> 1.2f;
				default -> 0.4f;
			};
			return g * tierOf(tier) * plus;
		}
		if (AMD_OLD.matcher(n).find()) {
			return 0.25f;
		}
		m = ARC.matcher(n);
		if (m.find()) {
			int tier = Integer.parseInt(m.group(2));
			float g = m.group(1).equals("B") ? 0.65f : 0.55f;
			return g * tierOf(tier);
		}
		m = APPLE.matcher(n);
		if (m.find()) {
			float g = 0.15f + 0.05f * Integer.parseInt(m.group(1));
			return g * (n.contains("ULTRA") ? 5f : n.contains("MAX") ? 2.5f : n.contains("PRO") ? 1.6f : 1f);
		}
		if (n.contains("780M") || n.contains("890M") || n.contains("880M")) {
			return 0.2f;
		}
		if (integrated || n.contains("INTEL") || n.contains("UHD") || n.contains("IRIS") || n.contains("RADEON(TM) GRAPHICS") || n.contains("RADEON GRAPHICS")
				|| n.contains("VEGA 8") || n.contains("VEGA 6") || n.contains("VEGA 3")) {
			return n.contains("IRIS XE") ? 0.08f : 0.06f;
		}
		if (n.contains("VEGA")) {
			return 0.35f;
		}
		return 0.4f;
	}

	/** A tier's share of its generation's 70 (50, 60, 70, 80, 90; and AMD's 4 to 9). */
	private static float tierOf(int t) {
		return switch (t) {
			case 3 -> 0.25f;
			case 4 -> 0.35f;
			case 5 -> 0.45f;
			case 6 -> 0.7f;
			case 7 -> 1f;
			case 8 -> 1.35f;
			case 9 -> 1.8f;
			default -> 0.5f;
		};
	}

	/** A card's name as the wheel shows it: its maker's words and the driver's suffixes left off, upper case ("RTX 4070 SUPER"). */
	public static String shortName(String name) {
		if (name == null || name.isBlank()) {
			return "UNKNOWN CARD";
		}
		String n = name;
		int slash = n.indexOf('/');
		if (slash > 0) {
			n = n.substring(0, slash);
		}
		n = n.replace("(TM)", "").replace("(R)", "").replace("(tm)", "").replace("(r)", "");
		for (String w : new String[] {"NVIDIA ", "GeForce ", "AMD ", "ATI ", "Mesa ", "Intel(R) ", "Intel "}) {
			n = n.replace(w, "");
		}
		n = n.replaceAll("\\s*\\(.*\\)\\s*$", "").replaceAll("\\s+", " ").trim();
		return n.isEmpty() ? "UNKNOWN CARD" : n.toUpperCase(Locale.ROOT);
	}
}
