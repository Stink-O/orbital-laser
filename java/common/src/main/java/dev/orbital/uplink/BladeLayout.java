package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Fonts;
import dev.orbital.uplink.Geo.Map;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where a blade's icon, name and the line under it (UNFIRED, HEAVY) sit: the port's own (Kyle, 2026-12-12: "sometimes it's
 * skewed and doesn't fit in the blade correctly and pulls away as low quality"). Horizon's {@link Geo#place} took the nearest
 * of a grid of offsets round the blade's mid-radius at which a group fitted, sideways as readily as along the blade, set the
 * icon beside the name where that fitted sooner, shrank the text a screen pixel a step until something fitted (down to one,
 * the ORBIT class's narrow blades), and drew the icon at whatever size the stage gave (4.36 screen pixels a texel at
 * 1920 x 1080). So mirrored blades sat differently, groups slid off the middle, names shrank to specks, and the pixel art
 * was scaled unevenly.
 *
 * <p>The rule here, one for every blade:
 * <ul>
 * <li>One block, always the same order: the icon, under it the name's lines, under those the line under the name; each
 * centred on the block's middle. The block's middle stands on the blade's bisector, at the blade's centroid (of its area,
 * not of its bounding box) when it fits there, else as near it along the bisector as it fits: never sideways, so blades that
 * mirror each other place their blocks as mirrors.
 * <li>The icon is a whole number of screen pixels a texel ({@link #ICON_TEXELS} across), the text a whole number of screen
 * pixels a font pixel (as {@link Map#size}), the gaps between lines whole screen pixels and all the same.
 * <li>The name on one line if it fits, else broken at its spaces (the most even break first, then three lines), and
 * hyphenated only when no break at its spaces fits (before the icon is made smaller for it).
 * <li>Nothing nearer the blade's edges than {@link #EDGE} stage pixels.
 * <li>What does not fit takes a smaller icon first (down to {@link #ICON_LEAST} of its size), then a smaller text (one screen
 * pixel a font pixel a step, at most {@link #TEXT_STEPS} of them), and every blade of a class takes the class's
 * smallest, so a class's blades all show the same sizes ({@link #layClass}).
 * </ul>
 * Uplink puts what this gives on whole screen pixels as it draws it ({@link #snapX}, {@link #snapY}).
 */
public final class BladeLayout {
	private BladeLayout() {}

	/** A blade icon's texture across: drawn at a whole number of screen pixels for each of its texels. */
	public static final int ICON_TEXELS = 16;
	/** The least room between anything in a blade and its edges (stage pixels). */
	public static final float EDGE = 3f;
	/** The gap between the icon and the name, and between lines (stage pixels; each a whole number of screen pixels as drawn). */
	public static final float ICON_GAP = 4f, LINE_GAP = 3f;
	/** The smallest share of its size an icon or the text may shrink to, to fit. */
	public static final float ICON_LEAST = 0.5f;
	/** The most steps (a screen pixel a font pixel each) the text may shrink, to fit. */
	public static final int TEXT_STEPS = 1;

	/**
	 * A blade's block, laid: the icon's middle and size, the name's lines' tops (each line centred on `nx`) and the line height
	 * between their tops, and the line under them (its top, NaN for none, and size); relative to the wheel's middle. `step`
	 * how many steps smaller than its design size the text is, `k` screen pixels a texel of the icon.
	 */
	public record Laid(float ix, float iy, float isz, float nx, float ny, List<String> lines, float size, float lh, float subY, float subS, int step, int k,
			boolean fits) {
		public boolean hasSub() {
			return !Float.isNaN(subY);
		}

		/** The block's middle (along the bisector) from the wheel's middle. */
		public float[] middle() {
			float top = iy - isz / 2f;
			float bottom = hasSub() ? subY + Geo.LINE * subS : ny + (lines.size() - 1) * lh + Geo.LINE * size;
			return new float[] {nx, (top + bottom) / 2f};
		}
	}

	/** The distance from a ring sector's apex to its centroid: radii r0..r1, half-angle `half` (radians). */
	public static float centroid(float r0, float r1, float half) {
		double c = 2.0 / 3.0 * ((double) r1 * r1 * r1 - (double) r0 * r0 * r0) / ((double) r1 * r1 - (double) r0 * r0);
		return (float) (half > 1e-4f ? c * Math.sin(half) / half : c);
	}

	/** A value in GUI pixels from the screen's middle, moved to the nearest whole screen pixel of the screen (whose left edge is `-w/2`). */
	public static float snapX(Map m, float x) {
		float s = m.scale();
		return Math.round((x + m.w() / 2f) * s) / s - m.w() / 2f;
	}

	public static float snapY(Map m, float y) {
		float s = m.scale();
		return Math.round((y + m.h() / 2f) * s) / s - m.h() / 2f;
	}

	/** A length on whole screen pixels, at least `least` of them. */
	static float px(Map m, float v, int least) {
		float s = m.scale();
		return Math.max(Math.round(v * s), least) / s;
	}

	/** Where a long word may break when nothing else fits: only where it reads as two words (Horizon's four and the port's own); no other word is broken. */
	private static final String[] HYPHEN_WORDS = {"SUPERVOLCANO", "MOTHERSHIP", "CONVERGENCE", "EARTHQUAKE", "DOWNFALL", "SUPERCELL", "SINKHOLE", "UNLOADING",
			"HURRICANE"};
	private static final int[] HYPHEN_AT = {5, 6, 6, 5, 4, 5, 4, 2, 5};

	static String[] hyphenate(String word) {
		for (int i = 0; i < HYPHEN_WORDS.length; i++) {
			if (HYPHEN_WORDS[i].equals(word)) {
				return new String[] {word.substring(0, HYPHEN_AT[i]) + "-", word.substring(HYPHEN_AT[i])};
			}
		}
		return null;
	}

	/** The name's ways of being set, best first: whole, at one space (the most even first), at two; or, `hyphens`, with its longest word broken. */
	static List<List<String>> sets(Fonts fonts, String name, float size, boolean hyphens) {
		String[] words = name.split(" ", -1);
		List<List<String>> out = new ArrayList<>();
		if (!hyphens) {
			out.add(List.of(name));
			List<List<String>> two = new ArrayList<>();
			for (int k = 1; k < words.length; k++) {
				two.add(List.of(join(words, 0, k), join(words, k, words.length)));
			}
			two.sort((a, b) -> Float.compare(widest(fonts, a, size), widest(fonts, b, size)));
			out.addAll(two);
			List<List<String>> three = new ArrayList<>();
			for (int a = 1; a < words.length; a++) {
				for (int b = a + 1; b < words.length; b++) {
					three.add(List.of(join(words, 0, a), join(words, a, b), join(words, b, words.length)));
				}
			}
			three.sort((a, b) -> Float.compare(widest(fonts, a, size), widest(fonts, b, size)));
			out.addAll(three);
			return out;
		}
		// (the longest word broken, the rest of the name on lines of its own as evenly as they go: one line before it, one after)
		int longest = 0;
		for (int k = 1; k < words.length; k++) {
			if (fonts.width(words[k], size) > fonts.width(words[longest], size)) {
				longest = k;
			}
		}
		String[] cut = hyphenate(words[longest]);
		if (cut == null) {
			return out;
		}
		List<String> lines = new ArrayList<>();
		if (longest > 0) {
			lines.add(join(words, 0, longest));
		}
		lines.add(cut[0]);
		lines.add(cut[1]);
		if (longest + 1 < words.length) {
			lines.add(join(words, longest + 1, words.length));
		}
		out.add(lines);
		return out;
	}

	private static String join(String[] w, int from, int to) {
		return String.join(" ", Arrays.copyOfRange(w, from, to));
	}

	private static float widest(Fonts fonts, List<String> lines, float size) {
		float w = 0f;
		for (String l : lines) {
			w = Math.max(w, fonts.width(l, size));
		}
		return w;
	}

	/** The blade in its frame: whether a point (GUI pixels from the wheel's middle) is at least `m` inside it. */
	private record Wedge(float r0, float r1, float m, float n0x, float n0y, float n1x, float n1y) {
		static Wedge of(float mid, float half, float r0, float r1, float m) {
			float e0 = mid - half, e1 = mid + half;
			return new Wedge(r0, r1, m, -Geo.sin(e0), Geo.cos(e0), Geo.sin(e1), -Geo.cos(e1));
		}

		boolean inside(float x, float y) {
			float d2 = x * x + y * y;
			return d2 >= (r0 + m) * (r0 + m) && d2 <= (r1 - m) * (r1 - m) && x * n0x + y * n0y >= m && x * n1x + y * n1y >= m;
		}

		/** A rectangle wholly inside: its corners and points along its top and foot (the inner arc bows into a wide one). */
		boolean holds(float x, float y, float w, float h) {
			for (int k = 0; k <= 4; k++) {
				float px = x + w * k / 4f;
				if (!inside(px, y) || !inside(px, y + h)) {
					return false;
				}
			}
			return inside(x, y + h / 2f) && inside(x + w, y + h / 2f);
		}
	}

	/** The design's text sizes a step at a time: `size0`, then a screen pixel a font pixel smaller each, at most TEXT_STEPS of them. */
	static List<Float> textSizes(Map m, float size0) {
		List<Float> out = new ArrayList<>();
		float s = size0;
		int least = Math.max(1, Math.round(size0 * m.scale()) - TEXT_STEPS);
		while (!Float.isNaN(s) && Math.round(s * m.scale()) >= least) {
			out.add(s);
			s = m.smaller(s);
		}
		if (out.isEmpty()) {
			out.add(size0);
		}
		return out;
	}

	/** The icon's design size as whole screen pixels a texel (at least one). */
	static int iconK(Map m, float isz) {
		return Math.max(1, Math.round(isz * m.scale() / ICON_TEXELS));
	}

	/**
	 * A blade's block: the bisector `mid` and half-angle `half` (radians), radii r0..r1 (GUI pixels from the wheel's middle);
	 * `isz` the icon's design size, `size` the name's, `sub` the line under it (null: none) at `subSize` (never larger than the
	 * name). The text no larger than `minStep` steps under `size` allows, the icon no more than `maxK` screen pixels a texel.
	 */
	public static Laid lay(Fonts fonts, Map m, String name, String sub, float mid, float half, float r0, float r1, float isz, float size, float subSize, int minStep,
			int maxK) {
		Laid l = lay(fonts, m, name, sub, mid, half, r0, r1, isz, size, subSize, minStep, maxK, m.l(EDGE));
		// (a blade too small for its block even so, the smallest GUI on a 1280 x 720 screen: up to its edges rather than over them)
		return l.fits() ? l : lay(fonts, m, name, sub, mid, half, r0, r1, isz, size, subSize, minStep, maxK, 0f);
	}

	private static Laid lay(Fonts fonts, Map m, String name, String sub, float mid, float half, float r0, float r1, float isz, float size, float subSize, int minStep,
			int maxK, float margin) {
		float sc = m.scale();
		Wedge wedge = Wedge.of(mid, half, r0, r1, margin);
		float ux = Geo.cos(mid), uy = Geo.sin(mid);
		float rc = centroid(r0, r1, half);
		float iconGap = px(m, m.l(ICON_GAP), 1), lineGap = px(m, m.l(LINE_GAP), 1);
		int k0 = Math.min(iconK(m, isz), maxK);
		int kLeast = Math.max(1, (int) Math.ceil(ICON_LEAST * iconK(m, isz)));
		List<Float> sizes = textSizes(m, size);
		float step1 = 1f / sc;
		int reach = (int) Math.ceil((r1 - r0) / 2f / step1);
		Laid last = null;
		// (first on the bisector alone; only then, for a blade too tight for it, off it as little as it takes)
		int[][][] ways = {along(reach), offsets(reach, (int) Math.ceil((r1 - r0) * 0.45f / step1), ux, uy)};
		for (int t = Math.min(minStep, sizes.size() - 1); t < sizes.size(); t++) {
			float ts = sizes.get(t);
			float lh = Geo.LINE * ts + lineGap;
			float subS = sub == null ? 0f : Math.min(subSize, ts);
			float subW = sub == null ? 0f : fonts.width(sub, subS);
			int kTop = Math.max(k0, 1), kLow = Math.min(kLeast, kTop);
			// (in this order: the name at its spaces on the bisector with the icon at its size or a size smaller, then hyphenated
			// so; then off the bisector at the smaller size; then each smaller icon in turn the same ways: a block is centred
			// before its icon is large, a word whole before the icon is large, and nothing smaller than it must be)
			List<int[]> tries = new ArrayList<>();
			int k1 = Math.max(kTop - 1, kLow);
			for (int h = 0; h < 2; h++) {
				tries.add(new int[] {kTop, 0, h});
				if (k1 < kTop) {
					tries.add(new int[] {k1, 0, h});
				}
			}
			tries.add(new int[] {k1, 1, 0});
			tries.add(new int[] {k1, 1, 1});
			for (int k = k1 - 1; k >= kLow; k--) {
				tries.add(new int[] {k, 0, 0});
				tries.add(new int[] {k, 0, 1});
				tries.add(new int[] {k, 1, 0});
				tries.add(new int[] {k, 1, 1});
			}
			for (int[] tr : tries) {
				int k = tr[0], pass = tr[2];
				int[][] offs = ways[tr[1]];
				{
					float ic = (float) (k * ICON_TEXELS) / sc;
					for (List<String> lines : sets(fonts, name, ts, pass == 1)) {
						float[] widths = new float[lines.size()];
						for (int i = 0; i < widths.length; i++) {
							widths[i] = fonts.width(lines.get(i), ts);
						}
						float namesH = lines.size() * lh - lineGap;
						float bh = ic + iconGap + namesH + (sub == null ? 0f : lineGap + Geo.LINE * subS);
						// (from the centroid, nearest first: along the bisector a screen pixel at a time, or across it too)
						for (int j = 0; j < offs.length; j++) {
							float rho = rc + offs[j][0] * step1, across = offs[j][1] * step1;
							float gx = ux * rho - uy * across, gy = uy * rho + ux * across;
							float top = gy - bh / 2f;
							Laid l = block(gx, top, ic, iconGap, lines, widths, ts, lh, namesH, lineGap, sub, subW, subS, t, k, wedge);
							if (l != null) {
								return l;
							}
							if (last == null && j == 0) {
								last = new Laid(gx, top + ic / 2f, ic, gx, top + ic + iconGap, lines, ts, lh,
										sub == null ? Float.NaN : top + ic + iconGap + namesH + lineGap, subS, t, k, false);
							}
						}
					}
				}
			}
		}
		// (nothing fits even at the least sizes: at the centroid, the first way it was tried)
		return last;
	}

	/** Steps along the bisector from the centroid, nearest first (0, -1, 1, -2, ...): {along, 0}. */
	private static int[][] along(int reach) {
		int[][] out = new int[2 * reach + 1][];
		for (int j = 0; j <= 2 * reach; j++) {
			out[j] = new int[] {j == 0 ? 0 : j % 2 == 1 ? -((j + 1) / 2) : j / 2, 0};
		}
		return out;
	}

	/**
	 * Steps along and across the bisector, two screen pixels apart, nearest first; of two equally near, the one across towards
	 * the wheel's upright middle line first (up, for a blade that lies level), so blades that mirror each other move as mirrors.
	 */
	private static int[][] offsets(int reach, int wide, float ux, float uy) {
		List<int[]> v = new ArrayList<>();
		for (int d = -reach; d <= reach; d += 2) {
			for (int a = -wide; a <= wide; a += 2) {
				v.add(new int[] {d, a});
			}
		}
		// (the across step's own sign that moves a block towards the middle line: its x is -uy a step)
		float ax = -uy, ay = ux;
		int towards = Math.abs(ax) > 1e-4f ? (ax * ux < 0f ? 1 : -1) : (ay < 0f ? 1 : -1);
		v.sort((p, q) -> {
			int c = Integer.compare(p[0] * p[0] + p[1] * p[1], q[0] * q[0] + q[1] * q[1]);
			if (c != 0) {
				return c;
			}
			c = Integer.compare(Math.abs(p[1]), Math.abs(q[1]));
			if (c != 0) {
				return c;
			}
			c = Integer.compare(Integer.signum(q[1]) * towards, Integer.signum(p[1]) * towards);
			return c != 0 ? c : Integer.compare(p[0], q[0]);
		});
		return v.toArray(new int[0][]);
	}

	private static Laid block(float gx, float top, float ic, float iconGap, List<String> lines, float[] widths, float ts, float lh, float namesH, float lineGap, String sub,
			float subW, float subS, int t, int k, Wedge w) {
		if (!w.holds(gx - ic / 2f, top, ic, ic)) {
			return null;
		}
		float ny = top + ic + iconGap;
		for (int i = 0; i < widths.length; i++) {
			if (!w.holds(gx - widths[i] / 2f, ny + i * lh, widths[i], Geo.LINE * ts)) {
				return null;
			}
		}
		float subY = Float.NaN;
		if (sub != null) {
			subY = ny + namesH + lineGap;
			if (!w.holds(gx - subW / 2f, subY, subW, Geo.LINE * subS)) {
				return null;
			}
		}
		return new Laid(gx, top + ic / 2f, ic, gx, ny, lines, ts, lh, subY, subS, t, k, true);
	}

	/** One blade of a class as `layClass` takes it: its name, the line under it (null: none), its bisector. */
	public record Of(String name, String sub, float mid) {}

	/**
	 * Every blade of a class laid with the same sizes: each first as large as it fits, then all at the smallest text and icon
	 * any of them took.
	 */
	public static Laid[] layClass(Fonts fonts, Map m, List<Of> blades, float half, float r0, float r1, float isz, float size, float subSize) {
		Laid[] out = new Laid[blades.size()];
		// (the text's size first: the largest every blade's name fits at, the icons as large as each takes)
		int step = 0;
		for (int round = 0; round < 8; round++) {
			int n = step;
			for (int i = 0; i < out.length; i++) {
				Of b = blades.get(i);
				out[i] = lay(fonts, m, b.name(), b.sub(), b.mid(), half, r0, r1, isz, size, subSize, step, Integer.MAX_VALUE);
				n = Math.max(n, out[i].step());
			}
			if (n == step) {
				break;
			}
			step = n;
		}
		// (then the icon's: the smallest any took, until every blade takes the same; each is smaller than the last, so it ends)
		int k = Integer.MAX_VALUE;
		for (Laid l : out) {
			k = Math.min(k, l.k());
		}
		for (int round = 0; round < 16; round++) {
			int n = k;
			boolean same = true;
			for (int i = 0; i < out.length; i++) {
				Of b = blades.get(i);
				out[i] = lay(fonts, m, b.name(), b.sub(), b.mid(), half, r0, r1, isz, size, subSize, step, k);
				n = Math.min(n, out[i].k());
				same &= out[i].k() == k && out[i].step() == step;
			}
			if (same || n == k) {
				break;
			}
			k = n;
		}
		return out;
	}
}
