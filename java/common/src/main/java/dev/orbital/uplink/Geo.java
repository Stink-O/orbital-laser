package dev.orbital.uplink;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * The Uplink's measures (uplink/geo.rs): the design's 1280 x 720 stage mapped onto the game's GUI ({@link Map}), text sizes
 * snapped to whole screen pixels a font pixel, what a label must stay inside ({@link Back}), and where a blade's icon and
 * name sit ({@link #place}). The same numbers and layout maths as the Rust; nothing here knows the game.
 */
public final class Geo {
	private Geo() {}

	/** The stage's size, and the wheel's middle on it. */
	public static final float STAGE_W = 1280f, STAGE_H = 720f, WHEEL_Y = 308f;
	/** A blade's depth, the gap between the hub and the blades, and the hub's radius with no settings rows. */
	public static final float BW = 92f, GAP = 10f, BASE = 134f;
	/** A label's height at size 1 (the game's font: 8 pixels a line). */
	public static final float LINE = 8f;
	public static final float TAU = (float) (Math.PI * 2.0), PI = (float) Math.PI;

	/** Rust's `f32::round`: halves away from zero. */
	public static float round(float v) {
		return v < 0f ? -(float) Math.floor(-(double) v + 0.5) : (float) Math.floor((double) v + 0.5);
	}

	public static float clamp(float v, float lo, float hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	public static float hypot(float x, float y) {
		return (float) Math.sqrt((double) x * x + (double) y * y);
	}

	/** Rust's `rem_euclid`. */
	public static float rem(float a, float m) {
		float r = a % m;
		return r < 0f ? r + m : r;
	}

	public static float sin(float a) {
		return (float) Math.sin(a);
	}

	public static float cos(float a) {
		return (float) Math.cos(a);
	}

	public static float rad(float deg) {
		return (float) Math.toRadians(deg);
	}

	/**
	 * The design's stage on the game's GUI: `u` GUI pixels a stage pixel (the stage fitted whole), `scale` screen pixels a GUI
	 * pixel. Coordinates are GUI pixels from the middle of the screen.
	 */
	public record Map(float w, float h, float scale, float u) {
		public static Map of(float w, float h, float scale) {
			w = Math.max(w, 64f);
			h = Math.max(h, 64f);
			scale = Math.max(scale, 0.25f);
			return new Map(w, h, scale, Math.min(w / STAGE_W, h / STAGE_H));
		}

		/** A length on the stage, in GUI pixels. */
		public float l(float x) {
			return x * u;
		}

		/** A label's size for text whose font pixel is `f` stage pixels: the nearest whole number of screen pixels, at least one. */
		public float size(float f) {
			return Math.max(round(f * u * scale), 1f) / scale;
		}

		/** The next size down, or NaN if there is none. */
		public float smaller(float size) {
			float k = round(size * scale);
			return k > 1f ? (k - 1f) / scale : Float.NaN;
		}

		/** The wheel's middle (x is 0). */
		public float centreY() {
			return (WHEEL_Y - STAGE_H / 2f) * u;
		}

		public float top() {
			return -h / 2f;
		}

		public float bottom() {
			return h / 2f;
		}

		public float left() {
			return -w / 2f;
		}

		public float right() {
			return w / 2f;
		}
	}

	/** Text sizes, as the stage's font pixel of each kind of text (from the design's type sizes). */
	public static final class Font {
		private Font() {}

		public static final float BLADE = 1.5f, PLATE_NAME = 2.67f, PLATE_TAG = 1.45f, STAT_LABEL = 1.17f, STAT_VALUE = 1.6f, CLASS = 1.33f,
				RING = 1.17f, ROW_LABEL = 1.17f, ROW_BUTTON = 1.39f, ARROW = 1.33f, CORNER = 1.5f, LOADED = 1.17f, SHEET_TITLE = 3.33f,
				SHEET = 1.67f, CHIP = 1.9f, SAY = 1.6f;
	}

	/** How wide the game draws a text at a size (GUI pixels). */
	public interface Widths {
		float width(String text, float size);
	}

	/** Widths of labels as drawn, asked of the game once each. */
	public static final class Fonts {
		private final Widths game;
		private final HashMap<String, Float> widths = new HashMap<>();
		private Map map;

		public Fonts(Widths game) {
			this.game = game;
		}

		public float width(String text, float size) {
			String key = Float.floatToIntBits(size) + ":" + text;
			Float w = widths.get(key);
			if (w == null) {
				w = game.width(text, size);
				if (widths.size() > 4000) {
					widths.clear();
				}
				widths.put(key, w);
			}
			return w;
		}

		/** Forget the widths when the GUI's scale changes. */
		public void at(Map m) {
			if (map == null || map.scale() != m.scale()) {
				widths.clear();
			}
			map = m;
		}
	}

	public record Rect(float x, float y, float w, float h) {}

	/** What a label must stay inside. */
	public sealed interface Back {
		boolean holds(Rect r, float slack);

		boolean overlaps(Rect r, float slack);

		record Box(Rect b) implements Back {
			@Override
			public boolean holds(Rect r, float slack) {
				return r.x >= b.x - slack && r.y >= b.y - slack && r.x + r.w <= b.x + b.w + slack && r.y + r.h <= b.y + b.h + slack;
			}

			@Override
			public boolean overlaps(Rect r, float slack) {
				return !apart(b, r, slack);
			}
		}

		record Circle(float cx, float cy, float rad) implements Back {
			@Override
			public boolean holds(Rect r, float slack) {
				float[] c = {r.x, r.y, r.x + r.w, r.y, r.x, r.y + r.h, r.x + r.w, r.y + r.h};
				for (int i = 0; i < 8; i += 2) {
					if (hypot(c[i] - cx, c[i + 1] - cy) > rad + slack) {
						return false;
					}
				}
				return true;
			}

			@Override
			public boolean overlaps(Rect r, float slack) {
				float nx = clamp(cx, r.x, r.x + r.w), ny = clamp(cy, r.y, r.y + r.h);
				return hypot(nx - cx, ny - cy) < rad - slack;
			}
		}

		/** A blade: its centre, radii and bearings (radians, clockwise from +x). */
		record Wedge(float cx, float cy, float r0, float r1, float a0, float a1) implements Back {
			@Override
			public boolean holds(Rect r, float slack) {
				float[] c = {r.x, r.y, r.x + r.w, r.y, r.x, r.y + r.h, r.x + r.w, r.y + r.h, r.x + r.w / 2f, r.y, r.x + r.w / 2f, r.y + r.h};
				for (int i = 0; i < 12; i += 2) {
					float dx = c[i] - cx, dy = c[i + 1] - cy;
					float d = hypot(dx, dy);
					float a = (float) Math.atan2(dy, dx);
					float off = rem(a - (a0 + a1) / 2f + TAU * 1.5f, TAU) - TAU / 2f;
					if (!(d >= r0 - slack && d <= r1 + slack && Math.abs(off) <= (a1 - a0) / 2f + slack / Math.max(d, 1f))) {
						return false;
					}
				}
				return true;
			}

			@Override
			public boolean overlaps(Rect r, float slack) {
				return false;
			}
		}
	}

	public static Back box(Rect r) {
		return new Back.Box(r);
	}

	public static boolean apart(Rect a, Rect b, float slack) {
		return a.x + a.w <= b.x + slack || b.x + b.w <= a.x + slack || a.y + a.h <= b.y + slack || b.y + b.h <= a.y + slack;
	}

	/** A label drawn: its text, its box, the backing it must stay on, and the group it belongs to. */
	public record Lab(String text, Rect rect, Back back, int owner) {}

	/** 0xAARRGGBB from an opacity and 0xRRGGBB. */
	public static int argb(float a, int rgb) {
		return ((int) round(clamp(a, 0f, 1f) * 255f)) << 24 | (rgb & 0xFFFFFF);
	}

	/** An 0xAARRGGBB colour's opacity scaled. */
	public static int fade(int c, float k) {
		int a = (int) round((c >>> 24) * clamp(k, 0f, 1f));
		return a << 24 | (c & 0xFFFFFF);
	}

	/** A colour 0xAARRGGBB between `a` and `b`. */
	public static int mix(int a, int b, float t) {
		t = clamp(t, 0f, 1f);
		int out = 0;
		for (int s = 24; s >= 0; s -= 8) {
			float x = (a >>> s) & 255, y = (b >>> s) & 255;
			out |= ((int) round(x + (y - x) * t)) << s;
		}
		return out;
	}

	public static Rect rect(float x, float y, float w, float h) {
		return new Rect(x, y, w, h);
	}

	/** A rectangle the game can draw: finite, of some size. */
	public static boolean okRect(Rect r) {
		return Float.isFinite(r.x) && Float.isFinite(r.y) && Float.isFinite(r.w) && Float.isFinite(r.h) && r.w > 0.05f && r.h > 0.05f;
	}

	/** A circle of radius 1 in `n` points (at most 128), from +x round towards +y: each one's cosine and sine, made once. */
	public static float[] unitCircle(int n) {
		n = Math.max(1, Math.min(128, n));
		float[] c = ROUND[n];
		if (c == null) {
			c = new float[2 * n];
			for (int k = 0; k < n; k++) {
				float a = (float) k / (float) n * TAU;
				c[2 * k] = cos(a);
				c[2 * k + 1] = sin(a);
			}
			ROUND[n] = c;
		}
		return c;
	}

	private static final float[][] ROUND = new float[129][];

	/** The most points a line or a fan is sent with. */
	public static final int MAX_POINTS = 512;

	// ---- where a blade's icon and name go ----

	/**
	 * A blade's icon and name, placed: the icon's middle and the name's lines' tops (each centred on `nx`), relative to the
	 * wheel's middle for a blade whose inner radius is `r0`; `size` the name's. `subY` (NaN: none) and `subS`: the line under
	 * the name, its top and size (centred on `nx`).
	 */
	public record Placed(float ix, float iy, float nx, float ny, List<String> lines, float size, float[] widths, float subY, float subS) {
		public boolean hasSub() {
			return !Float.isNaN(subY);
		}
	}

	/** The name's ways of being set: whole, or split at its best space. */
	public static List<List<String>> nameLines(String name) {
		List<List<String>> out = new ArrayList<>();
		out.add(List.of(name));
		String[] words = name.split(" ", -1);
		int bestM = Integer.MAX_VALUE;
		List<String> best = null;
		for (int k = 1; k < words.length; k++) {
			String a = String.join(" ", java.util.Arrays.copyOfRange(words, 0, k)), b = String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length));
			int m = Math.max(a.length(), b.length());
			if (m < bestM) {
				bestM = m;
				best = List.of(a, b);
			}
		}
		if (best != null) {
			out.add(best);
		}
		return out;
	}

	/** One long word broken in two, as a last resort. */
	static List<String> hyphenated(String name) {
		String[] names = {"SUPERVOLCANO", "MOTHERSHIP", "CONVERGENCE", "EARTHQUAKE"};
		int[] cuts = {5, 6, 6, 5};
		for (int i = 0; i < names.length; i++) {
			if (names[i].equals(name)) {
				return List.of(name.substring(0, cuts[i]) + "-", name.substring(cuts[i]));
			}
		}
		return null;
	}

	/** The offsets tried round a blade's middle: OFF_R each way along the radius, 3 stage pixels apart, OFF_T each way across it, 4 apart. */
	static final int OFF_R = 14, OFF_T = 24;
	/** What `Reach` leaves to spare (GUI pixels). */
	private static final double SLACK = 0.02;
	private static final float[] KIND_PEN = {0f, 22f, 22f};

	/** A blade as `place` tests against it. */
	private static final class Blade {
		final float r0, r1, m, n0x, n0y, n1x, n1y;

		Blade(float mid, float half, float r0, float r1, float m) {
			this.r0 = r0;
			this.r1 = r1;
			this.m = m;
			float e0 = mid - half, e1 = mid + half;
			n0x = -sin(e0);
			n0y = cos(e0);
			n1x = sin(e1);
			n1y = -cos(e1);
		}

		boolean inside(float x, float y) {
			float d2 = x * x + y * y;
			return d2 >= (r0 + m) * (r0 + m) && d2 <= (r1 - m) * (r1 - m) && x * n0x + y * n0y >= m && x * n1x + y * n1y >= m;
		}
	}

	/** One arrangement of an icon and a name's lines, tried at an offset: `place`'s `at`. */
	private static final class Group {
		final Map map;
		final Blade blade;
		final int kind;
		final List<String> lines;
		final float[] widths;
		final float isz, hi, gap, nw, nh, namesH, lh, size, c0x, c0y, urx, ury, utx, uty;
		final boolean hasSub;
		final float subW, subS;

		Group(Map map, Blade blade, int kind, List<String> lines, float[] widths, float isz, float gap, float nw, float nh, float namesH, float lh,
				float size, float c0x, float c0y, float urx, float ury, float utx, float uty, boolean hasSub, float subW, float subS) {
			this.map = map;
			this.blade = blade;
			this.kind = kind;
			this.lines = lines;
			this.widths = widths;
			this.isz = isz;
			this.hi = isz / 2f;
			this.gap = gap;
			this.nw = nw;
			this.nh = nh;
			this.namesH = namesH;
			this.lh = lh;
			this.size = size;
			this.c0x = c0x;
			this.c0y = c0y;
			this.urx = urx;
			this.ury = ury;
			this.utx = utx;
			this.uty = uty;
			this.hasSub = hasSub;
			this.subW = subW;
			this.subS = subS;
		}

		private boolean fits(float nx, float w, float y, float h) {
			float ww = w / 2f + map.l(1f), y1 = y + h;
			return blade.inside(nx - ww, y) && blade.inside(nx + ww, y) && blade.inside(nx - ww, y1) && blade.inside(nx + ww, y1) && blade.inside(nx, y)
					&& blade.inside(nx, y1);
		}

		/** Everything at the offset (dr, dt), if it all lies inside the blade. */
		Placed at(float dr, float dt) {
			float gx = c0x + urx * map.l(dr) + utx * map.l(dt), gy = c0y + ury * map.l(dr) + uty * map.l(dt);
			float ix, iy, nx, ny;
			if (kind == 0) {
				float th = isz + gap + nh;
				ix = gx;
				iy = gy - th / 2f + hi;
				nx = gx;
				ny = gy - th / 2f + isz + gap;
			} else if (kind == 1) {
				float tw = isz + gap + nw;
				ix = gx - tw / 2f + hi;
				iy = gy;
				nx = gx - tw / 2f + isz + gap + nw / 2f;
				ny = gy - nh / 2f;
			} else {
				float tw = isz + gap + nw;
				ix = gx + tw / 2f - hi;
				iy = gy;
				nx = gx - tw / 2f + nw / 2f;
				ny = gy - nh / 2f;
			}
			boolean ok = blade.inside(ix - hi, iy - hi) && blade.inside(ix + hi, iy - hi) && blade.inside(ix - hi, iy + hi) && blade.inside(ix + hi, iy + hi);
			for (int k = 0; ok && k < lines.size(); k++) {
				ok = fits(nx, widths[k], ny + k * lh, LINE * size);
			}
			float subY = hasSub ? ny + namesH + map.l(2f) : Float.NaN;
			if (ok && hasSub) {
				ok = fits(nx, subW, subY, LINE * subS);
			}
			return ok ? new Placed(ix, iy, nx, ny, lines, size, widths, subY, subS) : null;
		}
	}

	/**
	 * Where a blade's icon (`isz` across) and name go: wholly inside the blade (`mid` its bearing, `half` its half-angle, radii
	 * r0..r1), icon over name where they stack, one beside the other where it leans, as near its middle as fits; at a smaller
	 * size if they don't fit at `size`. `sub` (null: none): a line under the name (never larger than the name's, `subSize`),
	 * placed with it, as wholly inside.
	 *
	 * Of the offsets round the blade's middle it takes the nearest at which everything fits, the earliest of those equally
	 * near (along the radius first, then across it), for each way of setting the name and each of the three arrangements, and
	 * of those the cheapest. A row of offsets is first cut to where the blade's two edges and its arcs can hold the group at
	 * all (`Reach`); `placeSlow` tries every one, and the tests hold this to it.
	 */
	public static Placed place(Fonts fonts, Map map, String name, float mid, float half, float r0, float r1, float isz, float size, String sub, float subSize) {
		return place(fonts, map, name, mid, half, r0, r1, isz, size, sub, subSize, false);
	}

	/** `place` trying every offset in turn (geo.rs's `place_slow`): what `place` must answer, for the tests. */
	public static Placed placeSlow(Fonts fonts, Map map, String name, float mid, float half, float r0, float r1, float isz, float size, String sub, float subSize) {
		return place(fonts, map, name, mid, half, r0, r1, isz, size, sub, subSize, true);
	}

	private static float[][] offsets;

	/** The offsets tried round a blade's middle, nearest first (stage pixels: along the radius, across it). */
	private static float[][] offsets() {
		if (offsets == null) {
			List<float[]> v = new ArrayList<>();
			for (int i = -14; i <= 14; i++) {
				for (int j = -24; j <= 24; j++) {
					v.add(new float[] {i * 3f, j * 4f});
				}
			}
			v.sort((a, b) -> Float.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
			offsets = v.toArray(new float[0][]);
		}
		return offsets;
	}

	private static Placed place(Fonts fonts, Map map, String name, float mid, float half, float r0, float r1, float isz, float size, String sub, float subSize,
			boolean slow) {
		float m = map.l(2.5f);
		float urx = cos(mid), ury = sin(mid), utx = -sin(mid), uty = cos(mid);
		Blade blade = new Blade(mid, half, r0, r1, m);
		float rm = (r0 + r1) / 2f;
		float c0x = urx * rm, c0y = ury * rm;
		float gap = map.l(4f);
		List<List<String>> sets = nameLines(name);
		List<String> hy = hyphenated(name);
		if (hy != null) {
			sets.add(hy);
		}
		Frame frame = new Frame(urx, ury, utx, uty, Math.sin((double) half), Math.cos((double) half), rm, map.u(), m, r0 + m, r1 - m);
		while (true) {
			float lh = LINE * size + map.l(3f);
			float bestCost = Float.NaN;
			Placed best = null;
			boolean hasSub = sub != null;
			float subS = hasSub ? Math.min(subSize, size) : 0f;
			float subW = hasSub ? fonts.width(sub, subS) : 0f;
			// (the sub line's gap over it and its height)
			float subH = hasSub ? map.l(2f) + LINE * subS : 0f;
			for (int si = 0; si < sets.size(); si++) {
				List<String> lines = sets.get(si);
				float[] widths = new float[lines.size()];
				float nw = 0f;
				for (int k = 0; k < widths.length; k++) {
					widths[k] = fonts.width(lines.get(k), size);
					nw = Math.max(nw, widths[k]);
				}
				nw = Math.max(nw, subW);
				float namesH = lines.size() * lh - map.l(3f);
				float nh = namesH + subH;
				float hi = isz / 2f;
				// (0 stacked, 1 the name right of the icon, 2 left of it)
				for (int kind = 0; kind < 3; kind++) {
					float pen = si * 6f + KIND_PEN[kind];
					if (best != null && bestCost <= pen) {
						continue;
					}
					Group g = new Group(map, blade, kind, lines, widths, isz, gap, nw, nh, namesH, lh, size, c0x, c0y, urx, ury, utx, uty, hasSub, subW, subS);
					if (slow) {
						for (float[] o : offsets()) {
							float cost = (float) Math.sqrt(o[0] * o[0] + o[1] * o[1]) + pen;
							if (best != null && bestCost <= cost) {
								break;
							}
							Placed p = g.at(o[0], o[1]);
							if (p != null) {
								best = p;
								bestCost = cost;
								break;
							}
						}
						continue;
					}
					// the group's points from its middle (as `at` lays them out), for how far it reaches
					float icx, icy, nxo, nyo;
					if (kind == 0) {
						float th = isz + gap + nh;
						icx = 0f;
						icy = -th / 2f + hi;
						nxo = 0f;
						nyo = -th / 2f + isz + gap;
					} else if (kind == 1) {
						float tw = isz + gap + nw;
						icx = -tw / 2f + hi;
						icy = 0f;
						nxo = -tw / 2f + isz + gap + nw / 2f;
						nyo = -nh / 2f;
					} else {
						float tw = isz + gap + nw;
						icx = tw / 2f - hi;
						icy = 0f;
						nxo = -tw / 2f + nw / 2f;
						nyo = -nh / 2f;
					}
					Reach reach = new Reach(frame);
					reach.rect(icx - hi, icy - hi, icx + hi, icy + hi, false);
					for (int k = 0; k < widths.length; k++) {
						float w = widths[k] / 2f + map.l(1f), y = nyo + k * lh;
						reach.rect(nxo - w, y, nxo + w, y + LINE * size, true);
					}
					if (hasSub) {
						float w = subW / 2f + map.l(1f), y = nyo + namesH + map.l(2f);
						reach.rect(nxo - w, y, nxo + w, y + LINE * subS, true);
					}
					// (nothing dearer than the best so far is of use: only offsets nearer than that)
					double within = best == null ? Double.POSITIVE_INFINITY : (double) (bestCost - pen) + SLACK;
					Found f = reach.nearest(within, g);
					if (f != null) {
						float cost = (float) Math.sqrt(f.dr * f.dr + f.dt * f.dt) + pen;
						if (!(best != null && bestCost <= cost)) {
							best = f.p;
							bestCost = cost;
						}
					}
				}
			}
			if (best != null) {
				return best;
			}
			float s = map.smaller(size);
			if (Float.isNaN(s)) {
				return new Placed(c0x, c0y - isz / 2f, c0x, c0y + isz / 2f, List.of(name), size, new float[] {fonts.width(name, size)}, Float.NaN, 0f);
			}
			size = s;
		}
	}

	/** A blade in its own frame: the unit vectors along its middle and across it, its half-angle's sine and cosine, and so on. */
	private record Frame(double urx, double ury, double utx, double uty, double sh, double ch, double rm, double u, double m, double rin, double rout) {}

	private record Found(float dr, float dt, Placed p) {}

	/** The leanings the furthest points are picked by (their cosine and sine). */
	private static final double[][] LEAN = {{1.0, 0.0}, {0.8253356149096783, 0.5646424733950354}, {0.8253356149096783, -0.5646424733950354}};

	/** How far a group of points reaches towards each bound of its blade: enough to say, for a row of offsets, which could hold it at all. */
	private static final class Reach {
		final Frame f;
		double h0 = Double.POSITIVE_INFINITY, h1 = Double.POSITIVE_INFINITY, out = Double.NEGATIVE_INFINITY;
		final double[][] far = new double[3][2], near = new double[3][2];
		final double[] farAt = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
		final double[] nearAt = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};

		Reach(Frame f) {
			this.f = f;
		}

		void point(double x, double y) {
			double a = x * f.urx + y * f.ury, b = x * f.utx + y * f.uty;
			h0 = Math.min(h0, a * f.sh + b * f.ch);
			h1 = Math.min(h1, a * f.sh - b * f.ch);
			out = Math.max(out, a);
			for (int k = 0; k < 3; k++) {
				double v = a * LEAN[k][0] + b * LEAN[k][1];
				if (v > farAt[k]) {
					farAt[k] = v;
					far[k][0] = a;
					far[k][1] = b;
				}
				if (v < nearAt[k]) {
					nearAt[k] = v;
					near[k][0] = a;
					near[k][1] = b;
				}
			}
		}

		/** A rectangle's corners (and, for a line of text, the middles of its top and foot, as `place` tests them). */
		void rect(float x0, float y0, float x1, float y1, boolean text) {
			point(x0, y0);
			point(x1, y0);
			point(x0, y1);
			point(x1, y1);
			if (text) {
				double xm = ((double) x0 + (double) x1) / 2.0;
				point(xm, y0);
				point(xm, y1);
			}
		}

		/** The nearest offset within `within` stage pixels at which the group fits, the earliest of those equally near. */
		Found nearest(double within, Group g) {
			long lim = Double.isInfinite(within) ? Long.MAX_VALUE : (long) Math.floor(Math.max(within, 0.0) * Math.max(within, 0.0));
			long foundD2 = 0;
			int foundOrder = 0;
			Found found = null;
			rows:
			for (int step = 0; step <= 2 * OFF_R; step++) {
				// (rows nearest first: 0, -1, 1, -2, 2, ...)
				int i = step == 0 ? 0 : step % 2 == 1 ? -((step + 1) / 2) : step / 2;
				long di = 9L * i * i;
				if (di > lim) {
					break;
				}
				// the group's middle along the blade at this row
				double x = f.rm + f.u * (3 * i);
				if (x + out > f.rout + SLACK) {
					continue;
				}
				// across it (GUI pixels): between the two edges
				double lo = Double.NEGATIVE_INFINITY, hi = Double.POSITIVE_INFINITY;
				if (f.ch > 1e-6) {
					lo = (f.m - SLACK - h0 - x * f.sh) / f.ch;
					hi = (x * f.sh + h1 - f.m + SLACK) / f.ch;
				}
				// inside the outer arc
				for (double[] ab : far) {
					double q = (f.rout + SLACK) * (f.rout + SLACK) - (x + ab[0]) * (x + ab[0]);
					if (q < 0.0) {
						continue rows;
					}
					double r = Math.sqrt(q);
					lo = Math.max(lo, -r - ab[1]);
					hi = Math.min(hi, r - ab[1]);
				}
				if (lo > hi) {
					continue;
				}
				// outside the inner arc: what it shuts out
				double[][] shut = new double[3][2];
				for (int k = 0; k < 3; k++) {
					double q = (f.rin - SLACK) * (f.rin - SLACK) - (x + near[k][0]) * (x + near[k][0]);
					if (q > 0.0) {
						double r = Math.sqrt(q);
						shut[k][0] = -r - near[k][1];
						shut[k][1] = r - near[k][1];
					}
				}
				double stepT = 4.0 * f.u;
				int j0 = (int) Math.max(Math.ceil(lo / stepT), -OFF_T), j1 = (int) Math.min(Math.floor(hi / stepT), OFF_T);
				// (across, nearest first: 0, -1, 1, ...)
				for (int across = 0; across <= 2 * OFF_T; across++) {
					int j = across == 0 ? 0 : across % 2 == 1 ? -((across + 1) / 2) : across / 2;
					long d2 = di + 16L * j * j;
					if (d2 > lim) {
						break;
					}
					if (j < j0 || j > j1) {
						continue;
					}
					double t = stepT * j;
					if ((t > shut[0][0] && t < shut[0][1]) || (t > shut[1][0] && t < shut[1][1]) || (t > shut[2][0] && t < shut[2][1])) {
						continue;
					}
					int order = (i + OFF_R) * (2 * OFF_T + 1) + (j + OFF_T);
					if (found != null && d2 == foundD2 && order > foundOrder) {
						continue;
					}
					float dr = i * 3f, dt = j * 4f;
					Placed p = g.at(dr, dt);
					if (p != null) {
						found = new Found(dr, dt, p);
						foundD2 = d2;
						foundOrder = order;
						lim = d2;
					}
				}
			}
			return found;
		}
	}

	/** The most lines `wrap` gives. */
	public static final int WRAP_LINES = 3;

	/** A text wrapped at its spaces at one size, on as few lines as `maxW` allows: never more than WRAP_LINES (the last takes what is left). */
	public static List<String> wrap(Fonts fonts, String text, float maxW, float size) {
		List<String> lines = new ArrayList<>();
		// (where the line being filled starts, and where it ends so far)
		int from = 0, to = 0, at = 0;
		for (String w : text.split(" ", -1)) {
			int end = at + w.length();
			if (to > from && lines.size() + 1 < WRAP_LINES && fonts.width(text.substring(from, end), size) > maxW) {
				lines.add(text.substring(from, to));
				from = at;
			}
			to = end;
			at = end + 1;
		}
		if (to > from) {
			lines.add(text.substring(from, to));
		}
		return lines;
	}

	/** Text fitted to a width: its lines and the size (`fit`'s answer). */
	public record Fit(List<String> lines, float size) {}

	/**
	 * Text fitted to a width: the largest size from `size` down at which it fits on one line, else wrapped at its spaces onto
	 * as few lines as fit at the smallest size.
	 */
	public static Fit fit(Fonts fonts, Map map, String text, float maxW, float size) {
		while (true) {
			if (fonts.width(text, size) <= maxW) {
				return new Fit(List.of(text), size);
			}
			float s = map.smaller(size);
			if (Float.isNaN(s)) {
				break;
			}
			size = s;
		}
		List<String> lines = new ArrayList<>();
		for (String w : text.split(" ", -1)) {
			int last = lines.size() - 1;
			if (last >= 0 && fonts.width(lines.get(last) + " " + w, size) <= maxW) {
				lines.set(last, lines.get(last) + " " + w);
			} else {
				lines.add(w);
			}
		}
		return new Fit(lines, size);
	}
}
