package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.Shape.Stroke;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** What the Uplink's tests share: the Rust tests' stand-in font and GUI sizes, and the Rust's own answers (`uplink/*.txt`) read back. */
final class Kit {
	private Kit() {}

	/** The GUI sizes it must lay out cleanly at (width, height, scale), and the smallest the game allows (uplink/tests.rs). */
	static final float[][] SIZES = {{427f, 240f, 6f}, {640f, 360f, 4f}, {853f, 480f, 3f}, {2560f / 3f, 480f, 3f}, {960f, 540f, 2f}, {1280f, 720f, 2f}};
	static final float[] SMALLEST = {320f, 240f, 2f};

	private static float scale = 1f;

	/** The Rust tests' font: every character six font pixels wide, at the nearest whole number of screen pixels. */
	static final Geo.Widths FONT = (text, size) -> {
		float snapped = Math.max(Geo.round(size * scale), 1f) / scale;
		return 6f * snapped * text.codePointCount(0, text.length());
	};

	static Map gui(float[] s) {
		scale = s[2];
		return Map.of(s[0], s[1], s[2]);
	}

	/** The lasers' keys in the Rust's order (lasers.rs's LASERS). */
	static List<String> rustOrder() {
		List<String> out = new ArrayList<>();
		for (String line : lines("catalog.txt")) {
			out.add(line.substring(0, line.indexOf('|')));
		}
		return out;
	}

	/** The wheel as Horizon's branch with the Orrery dumped it (26 lasers: every laser of the port), for the tests against its frames. */
	static void horizonsLasers() {
		List<dev.orbital.Laser> only = new ArrayList<>();
		for (dev.orbital.Laser l : dev.orbital.Laser.ALL) {
			if (rustOrder().contains(l.key())) {
				only.add(l);
			}
		}
		Catalog.listOnly(only);
	}

	static void everyLaser() {
		Catalog.listOnly(null);
	}

	static int key(String k) {
		return Catalog.indexOf(k);
	}

	static Ctx ctx(int loaded) {
		Ctx c = new Ctx();
		c.loaded = loaded;
		c.terrain = true;
		c.panel = true;
		c.fast = true;
		c.fly = 1f;
		c.seed = 201;
		c.knock = true;
		return c;
	}

	static float[] background(Map m) {
		return new float[] {m.right() - 1f, m.top() + 1f};
	}

	static final float[] NONE = {Float.NaN, Float.NaN};

	static List<Shape> settle(Uplink u, Ctx c, Map m, float[] cursor) {
		List<Shape> last = null;
		for (int k = 0; k < 150; k++) {
			last = u.frame(1f / 60f, c, m, cursor[0], cursor[1]);
			validate(last, m, "frame " + k);
		}
		return last;
	}

	/** Where to point at laser `i`'s blade (it must be in the class shown). */
	static float[] atBlade(Uplink u, int i) {
		int n = u.mem.size();
		int j = u.mem.indexOf(i);
		if (j < 0) {
			throw new AssertionError("not in the class shown");
		}
		float[] w = u.wheel();
		float r = u.h.x * u.coreS + w[2] * u.coreS * u.map.l(Geo.GAP + Geo.BW / 2f);
		float a = Geo.rad(UplinkState.mid(j, n));
		return new float[] {w[0] + Geo.cos(a) * r, w[1] + Geo.sin(a) * r};
	}

	static float[] centre(Rect r) {
		return new float[] {r.x() + r.w() / 2f, r.y() + r.h() / 2f};
	}

	/** The region a click on `want` lands on, from the last paint. */
	static Rect hitRect(Uplink u, UplinkState.Hit want) {
		for (UplinkState.HitAt h : u.hits()) {
			if (h.hit().equals(want) && h.back() instanceof Back.Box b) {
				return b.b();
			}
		}
		throw new AssertionError("no " + want);
	}

	static UplinkState.Act clickOn(Uplink u, Ctx c, UplinkState.Hit want) {
		float[] at = centre(hitRect(u, want));
		return u.click(at[0], at[1], c);
	}

	/** The most shapes one frame makes. */
	static final int MAX_SHAPES = 1200;

	/** Every shape sane to draw: numbers finite, sizes positive and of the screen's order, sectors with some width and angle, and not too many. */
	static void validate(List<Shape> shapes, Map m, String what) {
		float big = 4f * Math.max(m.w(), m.h());
		if (shapes.size() > MAX_SHAPES) {
			throw new AssertionError(what + ": " + shapes.size() + " shapes");
		}
		for (Shape sh : shapes) {
			switch (sh) {
				case Shape.Sector s -> {
					fin(big, what, sh, s.cx(), s.cy(), s.inner(), s.outer(), s.start(), s.end());
					check(s.inner() >= 0f && s.outer() > s.inner(), what, "a sector of no width", sh);
					check(s.end() > s.start() && s.end() - s.start() <= Geo.TAU + 1e-3f, what, "a sector of no angle", sh);
					stroke(s.stroke(), what, sh);
				}
				case Shape.Line l -> {
					check(l.pts().length >= 4 && l.pts().length <= 2 * Geo.MAX_POINTS, what, "a line of " + l.pts().length / 2 + " points", sh);
					fin(big, what, sh, l.pts());
					stroke(l.stroke(), what, sh);
				}
				case Shape.Fan f -> {
					check(f.rim().length >= 6 && f.rim().length <= 2 * Geo.MAX_POINTS, what, "a fan of " + f.rim().length / 2 + " points", sh);
					fin(big, what, sh, f.rim());
					fin(big, what, sh, f.cx(), f.cy());
				}
				case Shape.Rounded r -> {
					rect(r.r(), big, what, sh);
					check(r.radius() >= 0f && r.radius() <= Math.min(r.r().w(), r.r().h()) / 2f + 1e-3f, what, "radius", sh);
					stroke(r.stroke(), what, sh);
				}
				case Shape.Image i -> {
					rect(i.r(), big, what, sh);
					check(!i.name().isEmpty() && i.radius() >= 0f, what, "image", sh);
				}
				case Shape.Label l -> {
					fin(big, what, sh, l.x(), l.y());
					check(!l.text().isEmpty() && l.text().length() < 200, what, "label", sh);
					check(l.size() > 0f && l.size() < 64f, what, "label size", sh);
				}
			}
		}
	}

	private static void check(boolean ok, String what, String why, Shape sh) {
		if (!ok) {
			throw new AssertionError(what + ": " + why + " in " + sh);
		}
	}

	private static void fin(float big, String what, Shape sh, float... v) {
		for (float f : v) {
			check(Float.isFinite(f) && Math.abs(f) <= big, what, "a number " + f, sh);
		}
	}

	private static void rect(Rect r, float big, String what, Shape sh) {
		fin(big, what, sh, r.x(), r.y(), r.w(), r.h());
		check(r.w() > 0f && r.h() > 0f, what, "an empty rect", sh);
	}

	private static void stroke(Stroke st, String what, Shape sh) {
		if (st != null) {
			check(st.width() > 0f && Float.isFinite(st.width()), what, "stroke width", sh);
			check((st.on() == 0f && st.off() == 0f) || (st.on() >= 1f && st.off() >= 1f), what, "dashes", sh);
		}
	}

	// ---- the Rust's answers ----

	static List<String> lines(String name) {
		try (InputStream raw = Kit.class.getResourceAsStream("/uplink/" + name)) {
			if (raw == null) {
				throw new AssertionError("no test resource uplink/" + name);
			}
			InputStream in = name.endsWith(".gz") ? new GZIPInputStream(raw) : raw;
			List<String> out = new ArrayList<>();
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String line;
			while ((line = r.readLine()) != null) {
				out.add(line);
			}
			return out;
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/** A frame of the Rust's: its name, its shapes, and what a click lands on. */
	record Frame(float[] gui, String name, List<Shape> shapes, List<String> hits) {}

	static List<Frame> frames(String name) {
		List<Frame> out = new ArrayList<>();
		Frame cur = null;
		for (String line : lines(name)) {
			if (line.startsWith("frame ")) {
				String[] w = line.split(" ", 5);
				cur = new Frame(new float[] {f(w[1]), f(w[2]), f(w[3])}, w[4], new ArrayList<>(), new ArrayList<>());
				out.add(cur);
			} else if (line.startsWith("hit ")) {
				cur.hits.add(line.substring(4));
			} else {
				cur.shapes.add(shape(line));
			}
		}
		return out;
	}

	private static float f(String s) {
		return Float.parseFloat(s);
	}

	private static int hex(String s) {
		return (int) Long.parseLong(s, 16);
	}

	private static int strokeAt(String[] w, int at, Stroke[] out) {
		if (w[at].equals("-")) {
			out[0] = null;
			return at + 1;
		}
		out[0] = new Stroke(f(w[at]), hex(w[at + 1]), f(w[at + 2]), f(w[at + 3]));
		return at + 4;
	}

	/** One of the Rust's shapes, as `java_golden` wrote it. */
	static Shape shape(String line) {
		String[] w = line.split(" ");
		Stroke[] st = new Stroke[1];
		switch (w[0]) {
			case "sector" -> {
				strokeAt(w, 9, st);
				return new Shape.Sector(f(w[1]), f(w[2]), f(w[3]), f(w[4]), f(w[5]), f(w[6]), hex(w[7]), hex(w[8]), st[0]);
			}
			case "line" -> {
				int at = strokeAt(w, 2, st);
				int n = Integer.parseInt(w[at]);
				return new Shape.Line(floats(w, at + 1, 2 * n), st[0], w[1].equals("1"));
			}
			case "fan" -> {
				int n = Integer.parseInt(w[5]);
				return new Shape.Fan(f(w[1]), f(w[2]), floats(w, 6, 2 * n), hex(w[3]), hex(w[4]));
			}
			case "rounded" -> {
				strokeAt(w, 7, st);
				return new Shape.Rounded(new Rect(f(w[1]), f(w[2]), f(w[3]), f(w[4])), f(w[5]), hex(w[6]), st[0]);
			}
			case "image" -> {
				// (Horizon's mod id is `orbital`, the port's `orbitallaser`: the same pictures)
				String name = w[1].startsWith("orbital:") ? dev.orbital.OrbitalMod.MOD_ID + w[1].substring("orbital".length()) : w[1];
				return new Shape.Image(name, new Rect(f(w[2]), f(w[3]), f(w[4]), f(w[5])), hex(w[6]), f(w[7]));
			}
			case "label" -> {
				String[] v = line.split(" ", 7);
				return new Shape.Label(v[6], f(v[1]), f(v[2]), f(v[3]), hex(v[4]), v[5].equals("L") ? Shape.LEFT : v[5].equals("C") ? Shape.CENTER : Shape.RIGHT);
			}
			default -> throw new AssertionError("an unknown shape: " + line);
		}
	}

	private static float[] floats(String[] w, int from, int n) {
		float[] v = new float[n];
		for (int i = 0; i < n; i++) {
			v[i] = f(w[from + i]);
		}
		return v;
	}

	/** How far two of the same numbers may be apart (GUI pixels, radians): the two sides' sines, exponentials and powers differ in their last bits. */
	static final float NEAR = 0.02f;

	private static boolean near(float a, float b) {
		return Math.abs(a - b) <= NEAR || (Float.isNaN(a) && Float.isNaN(b));
	}

	private static boolean near(float[] a, float[] b) {
		if (a.length != b.length) {
			return false;
		}
		for (int i = 0; i < a.length; i++) {
			if (!near(a[i], b[i])) {
				return false;
			}
		}
		return true;
	}

	/** Two colours the same but for a step of rounding in each channel. */
	private static boolean near(int a, int b) {
		for (int s = 0; s < 32; s += 8) {
			if (Math.abs(((a >>> s) & 255) - ((b >>> s) & 255)) > 1) {
				return false;
			}
		}
		// (a colour that is not there at all has no colour to compare)
		return true;
	}

	private static boolean near(Stroke a, Stroke b) {
		return a == null || b == null ? a == b : near(a.width(), b.width()) && near(a.color(), b.color()) && near(a.on(), b.on()) && near(a.off(), b.off());
	}

	private static boolean near(Rect a, Rect b) {
		return near(a.x(), b.x()) && near(a.y(), b.y()) && near(a.w(), b.w()) && near(a.h(), b.h());
	}

	static boolean same(Shape a, Shape b) {
		return switch (a) {
			case Shape.Sector s -> b instanceof Shape.Sector t && near(s.cx(), t.cx()) && near(s.cy(), t.cy()) && near(s.inner(), t.inner()) && near(s.outer(), t.outer())
					&& near(s.start(), t.start()) && near(s.end(), t.end()) && near(s.innerC(), t.innerC()) && near(s.outerC(), t.outerC()) && near(s.stroke(), t.stroke());
			case Shape.Line l -> b instanceof Shape.Line t && l.closed() == t.closed() && near(l.pts(), t.pts()) && near(l.stroke(), t.stroke());
			case Shape.Fan f -> b instanceof Shape.Fan t && near(f.cx(), t.cx()) && near(f.cy(), t.cy()) && near(f.rim(), t.rim()) && near(f.cc(), t.cc()) && near(f.rc(), t.rc());
			case Shape.Rounded r -> b instanceof Shape.Rounded t && near(r.r(), t.r()) && near(r.radius(), t.radius()) && near(r.fill(), t.fill()) && near(r.stroke(), t.stroke());
			case Shape.Image i -> b instanceof Shape.Image t && i.name().equals(t.name()) && near(i.r(), t.r()) && near(i.tint(), t.tint()) && near(i.radius(), t.radius());
			case Shape.Label l -> b instanceof Shape.Label t && l.text().equals(t.text()) && near(l.x(), t.x()) && near(l.y(), t.y()) && near(l.size(), t.size())
					&& near(l.color(), t.color()) && l.align() == t.align();
		};
	}

	static String say(Shape s) {
		return switch (s) {
			case Shape.Line l -> "Line[" + l.pts().length / 2 + " points from " + l.pts()[0] + ", " + l.pts()[1] + " to " + l.pts()[l.pts().length - 2] + ", " + l.pts()[l.pts().length - 1]
					+ ", " + l.stroke() + ", closed " + l.closed() + "]";
			case Shape.Fan f -> "Fan[" + f.cx() + ", " + f.cy() + ", " + f.rim().length / 2 + " points, " + Integer.toHexString(f.cc()) + "]";
			case Shape.Sector t -> "Sector[" + t.cx() + ", " + t.cy() + ", " + t.inner() + ".." + t.outer() + ", " + t.start() + ".." + t.end() + ", " + Integer.toHexString(t.innerC()) + ", "
					+ Integer.toHexString(t.outerC()) + ", " + t.stroke() + "]";
			case Shape.Rounded r -> "Rounded[" + r.r() + ", " + r.radius() + ", " + Integer.toHexString(r.fill()) + ", " + r.stroke() + "]";
			case Shape.Label l -> "Label[" + l.text() + " at " + l.x() + ", " + l.y() + ", size " + l.size() + ", " + Integer.toHexString(l.color()) + ", align " + l.align() + "]";
			default -> s.toString();
		};
	}

	/** The first few places two frames differ, or nothing. */
	static List<String> differ(String what, List<Shape> rust, List<Shape> java) {
		List<String> out = new ArrayList<>();
		int n = Math.min(rust.size(), java.size());
		for (int i = 0; i < n && out.size() < 4; i++) {
			if (!same(java.get(i), rust.get(i))) {
				out.add(what + ": shape " + i + " is " + say(java.get(i)) + ", the Rust's " + say(rust.get(i)));
			}
		}
		if (rust.size() != java.size()) {
			out.add(what + ": " + java.size() + " shapes, the Rust's " + rust.size());
		}
		return out;
	}
}
