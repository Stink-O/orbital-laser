package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Fonts;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.Shape.Stroke;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns the parts into shapes, and keeps where the labels went (geo.rs's `Pen`). The Rust's pen also leaves standing the
 * shapes of the last frame that have not moved (its fuel limit); here every frame makes them all.
 */
public final class Pen {
	public final List<Shape> out = new ArrayList<>(256);
	public final List<Lab> labs = new ArrayList<>();
	/** Things a label must not lie under (but its own backing): the corner switches, the arrows, the plate, the hub. */
	public final List<Solid> solids = new ArrayList<>();
	/** The blades as drawn, for the audit (none may lie under a solid). */
	public final List<Back.Wedge> wedges = new ArrayList<>();
	public final Fonts fonts;
	public final Map map;
	/** The group the labels drawn now belong to. */
	public int owner;

	public record Solid(Back back, int owner) {}

	public Pen(Fonts fonts, Map map) {
		fonts.at(map);
		this.fonts = fonts;
		this.map = map;
	}

	public float width(String text, float size) {
		return fonts.width(text, size);
	}

	/** A label: `x` the left, middle or right by `align`, `y` its top; kept for the audit unless all but invisible. */
	public void label(String text, float x, float y, float size, int color, int align, Back back) {
		if (color >>> 24 < 6 || text.isEmpty() || !(size > 0f) || !Float.isFinite(x) || !Float.isFinite(y)) {
			return;
		}
		float w = width(text, size);
		float left = align == Shape.LEFT ? x : align == Shape.CENTER ? x - w / 2f : x - w;
		if (color >>> 24 >= 40) {
			labs.add(new Lab(text, Geo.rect(left, y, w, Geo.LINE * size), back, owner));
		}
		out.add(new Shape.Label(text, x, y, size, color, align));
	}

	public void solid(Back b) {
		solids.add(new Solid(b, owner));
	}

	public void sector(float cx, float cy, float inner, float outer, float start, float end, int innerC, int outerC, Stroke stroke) {
		inner = Math.max(inner, 0f);
		// (never a sector of no width or no angle, nor one the game can't draw)
		if ((innerC >>> 24 == 0 && outerC >>> 24 == 0 && stroke == null) || !(outer > inner + 1e-3f) || !(end > start + 1e-4f) || !Float.isFinite(cx)
				|| !Float.isFinite(cy) || !Float.isFinite(inner) || !Float.isFinite(outer) || !Float.isFinite(start) || !Float.isFinite(end)) {
			return;
		}
		out.add(new Shape.Sector(cx, cy, inner, outer, start, Math.min(end, start + Geo.TAU), innerC, outerC, clean(stroke)));
	}

	/** A ring's line: radius `r`, `w` wide. */
	public void ring(float cx, float cy, float r, float w, int c) {
		if (c >>> 24 == 0 || r <= 0f) {
			return;
		}
		sector(cx, cy, r - w / 2f, r + w / 2f, 0f, Geo.TAU, c, c, null);
	}

	/** An arc's line from bearing `a0` to `a1`. */
	public void arc(float cx, float cy, float r, float w, float a0, float a1, int c) {
		if (c >>> 24 == 0) {
			return;
		}
		sector(cx, cy, r - w / 2f, r + w / 2f, a0, a1, c, c, null);
	}

	/** A dashed or solid circle as a line (dashes `on`/`off` GUI pixels; `on` 0 for solid). */
	public void circleLine(float cx, float cy, float r, float w, int c, float on, float off) {
		if (c >>> 24 == 0 || !(r > 0.5f)) {
			return;
		}
		int n = Math.max(24, Math.min(96, (int) (r * 0.6f)));
		float[] round = Geo.unitCircle(n);
		float[] pts = new float[2 * n];
		for (int k = 0; k < n; k++) {
			pts[2 * k] = cx + r * round[2 * k];
			pts[2 * k + 1] = cy + r * round[2 * k + 1];
		}
		dashed(pts, w, c, on, off, true);
	}

	public void line(float[] pts, float w, int c, boolean closed) {
		dashed(pts, w, c, 0f, 0f, closed);
	}

	/** A straight stroke from a to b, its stroke already cleaned (null draws nothing). */
	public void tick(float ax, float ay, float bx, float by, Stroke st) {
		if (st == null || !(Float.isFinite(ax) && Float.isFinite(ay) && Float.isFinite(bx) && Float.isFinite(by))) {
			return;
		}
		out.add(new Shape.Line(new float[] {ax, ay, bx, by}, st, false));
	}

	public void dashed(float[] pts, float w, int c, float on, float off, boolean closed) {
		if (c >>> 24 == 0 || pts.length < 4 || pts.length > 2 * Geo.MAX_POINTS || !finite(pts)) {
			return;
		}
		Stroke st = clean(new Stroke(w, c, on, off));
		if (st != null) {
			out.add(new Shape.Line(pts, st, closed));
		}
	}

	public void rounded(Rect r, float radius, int fill, Stroke stroke) {
		stroke = clean(stroke);
		if ((fill >>> 24 == 0 && stroke == null) || !Geo.okRect(r) || !(radius >= 0f)) {
			return;
		}
		out.add(new Shape.Rounded(r, Math.min(radius, Math.min(r.w(), r.h()) / 2f), fill, stroke));
	}

	public void fan(float cx, float cy, float[] rim, int cc, int rc) {
		if ((cc >>> 24 == 0 && rc >>> 24 == 0) || rim.length < 6 || rim.length > 2 * Geo.MAX_POINTS || !finite(rim) || !Float.isFinite(cx) || !Float.isFinite(cy)) {
			return;
		}
		out.add(new Shape.Fan(cx, cy, rim, cc, rc));
	}

	public void image(String name, Rect r, int tint, float radius) {
		if (tint >>> 24 == 0 || !Geo.okRect(r) || !(radius >= 0f)) {
			return;
		}
		out.add(new Shape.Image(name, r, tint, radius));
	}

	private static boolean finite(float[] v) {
		for (float f : v) {
			if (!Float.isFinite(f)) {
				return false;
			}
		}
		return true;
	}

	/** A stroke the game can draw: some width, finite, its dashes none or each at least a GUI pixel; null if it can't be. */
	public static Stroke clean(Stroke s) {
		if (s == null || !(s.width() > 0.01f && Float.isFinite(s.width()) && Float.isFinite(s.on()) && Float.isFinite(s.off())) || s.color() >>> 24 == 0) {
			return null;
		}
		boolean dashed = s.on() > 0f || s.off() > 0f;
		return new Stroke(s.width(), s.color(), dashed ? Math.max(s.on(), 1f) : 0f, dashed ? Math.max(s.off(), 1f) : 0f);
	}

	/** A thin hairline round a box (the panels' inner edge). */
	public static Stroke edge(float w, float a) {
		return new Stroke(w, Geo.argb(a, 0xFFFFFF), 0f, 0f);
	}
}
