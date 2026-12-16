package dev.orbital.uplink;

import java.util.Locale;

/**
 * The wheel's helpers (wheel.rs): the flying speed's bar and field, the seed's field, the blast sounds, and the names of the
 * choices the lasers' own rows offer (strike.rs's APPROACHES, ARRIVALS, COLOURS and FD_PATTERNS, their buttons).
 */
public final class Wheel {
	private Wheel() {}

	/** The bar's top speed and the highest a typed one may be, in times vanilla's. */
	public static final float BAR_MAX = 40f, FLY_MAX = 1000f;
	/** Characters the speed's field holds, and the seed's (the port's seeds run 0 to 999). */
	public static final int FIELD_CHARS = 6, SEED_CHARS = 3;

	/** The blast sound's choices. */
	public static final String[] SOUNDS = {"MAIN", "ALT"};

	/** Which of the two lasers with a choice of blast sound (payload, nuke) laser `key` is, or -1 (LaserUi.sound). */
	public static int soundOf(String key) {
		return LaserUi.of(key).sound();
	}

	/** strike::APPROACHES, ARRIVALS, COLOURS: each choice's button and how the game says it; and COLOUR_RGB. */
	public static final String[][] APPROACHES = {{"AHEAD", "from ahead, towards you"}, {"BEHIND", "from behind you"}, {"LEFT", "from your left"},
			{"RIGHT", "from your right"}, {"ABOVE", "from overhead"}};
	public static final String[][] ARRIVALS = {{"SNAP", "snaps into place"}, {"UNFOLD", "unfolds out of a point"}, {"WARP", "pulls out of a warp streak"}};
	public static final String[][] COLOURS = {{"GREEN", "green"}, {"RED", "red"}, {"AMBER", "amber"}, {"BLUE", "blue"}, {"VIOLET", "violet"},
			{"WHITE", "white"}};
	public static final int[] COLOUR_RGB = {0x4CE06A, 0xE0402C, 0xF2A42A, 0x48A0F5, 0xB060F0, 0xE6EAF0};
	/** The Fold's crease patterns' buttons (OrbitalCommands.FOLD_PATTERNS). */
	public static final String[] FD_PATTERNS = {"UMBRELLA", "WATERBOMB", "DIAGONAL"};
	/** The impact frames' looks in the row's order (the setting's own: 0 Black Flash, 1 Kanada, 2 cinematic): lib.rs's IMPACT_ORDER. */
	public static final int[] IMPACT_ORDER = {1, 0, 2};

	static String[] buttons(String[][] choices) {
		String[] b = new String[choices.length];
		for (int i = 0; i < b.length; i++) {
			b[i] = choices[i][0];
		}
		return b;
	}

	/** The speed `t` of the way along the bar gives: 1x to 40x in even ratios, rounded to a half under 10x and to whole ones over it. */
	public static float barSpeed(float t) {
		float m = (float) Math.pow(BAR_MAX, Geo.clamp(t, 0f, 1f));
		return m < 10f ? Geo.round(m * 2f) / 2f : Geo.round(m);
	}

	/** How far along the bar speed `m` sits (a typed speed past its end at the end). */
	public static float barPlace(float m) {
		return (float) Math.min(1.0, Math.log(Math.max(m, 1f)) / Math.log(BAR_MAX));
	}

	/** A typed speed: any number over 0 (an x after it is fine), up to 1000x; null if it is not one. */
	public static Float parseSpeed(String s) {
		String t = s.trim();
		while (t.endsWith("x") || t.endsWith("X")) {
			t = t.substring(0, t.length() - 1);
		}
		if (t.isEmpty() || !t.matches("[0-9.]+")) {
			return null;
		}
		try {
			float v = Float.parseFloat(t);
			return Float.isFinite(v) && v > 0f ? Math.min(v, FLY_MAX) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** A speed as the wheel shows it: 12x, 2.5x, 0.25x. */
	public static String speedLabel(float m) {
		String s = String.format(Locale.ROOT, "%.2f", m);
		if (s.contains(".")) {
			s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		}
		return s + "x";
	}

	/** What typing adds to the seed's field: digits, up to its length. */
	public static String typeSeed(String field, String text) {
		StringBuilder b = new StringBuilder(field);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c >= '0' && c <= '9' && b.length() < SEED_CHARS) {
				b.append(c);
			}
		}
		return b.toString();
	}

	/** What typing adds to the speed's field: digits and a point, up to its length. */
	public static String typeInto(String field, String text) {
		StringBuilder b = new StringBuilder(field);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (((c >= '0' && c <= '9') || c == '.') && b.length() < FIELD_CHARS) {
				b.append(c);
			}
		}
		return b.toString();
	}
}
