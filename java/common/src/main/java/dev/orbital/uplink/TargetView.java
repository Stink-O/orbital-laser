package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.TAU;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.CENTER;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import java.util.ArrayList;
import java.util.List;

/**
 * The hub's target view (draw.rs's `diagram`): what the laser shown does to the land, to scale. The survey grid drifting under
 * it, the labelled rings of its reach (eased as the laser changes), the flattened land, the crater's rim tweened point by point,
 * what else it leaves crossfading between two lasers ({@link Proj}), where the player stands, and the strike line from the
 * pointed blade, which gives way to the band's rows ({@link #cut}). Every label on a backing of the disc's own dark, clear of
 * the others. Reads the eased state of {@link UplinkState}; called by {@link Uplink#paint}.
 */
final class TargetView {
	private final Uplink u;

	TargetView(Uplink u) {
		this.u = u;
	}

	/** A label of the target view on a backing of the disc's own dark, if it has room: clear of the others, inside the view. */
	private boolean backed(Pen p, List<Rect> taken, Back circ, float o, String text, float x, float y, int col, int align) {
		Map m = u.map;
		float s = m.size(Font.RING), th = LINE * s;
		float w = p.width(text, s);
		float left = align == LEFT ? x : align == CENTER ? x - w / 2f : x - w;
		Rect bk = rect(left - m.l(2f), y - m.l(2f), w + m.l(4f), th + m.l(4f));
		for (Rect t : taken) {
			if (!Geo.apart(t, bk, 0f)) {
				return false;
			}
		}
		if (!circ.holds(bk, 0f)) {
			return false;
		}
		taken.add(bk);
		p.rounded(bk, m.l(2f), argb(Math.min(o, 1f) * 0.96f, DISC), null);
		p.label(text, x, y, s, col, align, circ);
		return true;
	}

	/** The target view: what the laser shown does to the land, to scale. */
	void diagram(Pen p, float dx, float dy, float dr, float o, Strike strike) {
		Map m = u.map;
		int colour = u.colour;
		Back circ = new Back.Circle(dx, dy, dr);
		// the view's reach as eased: every radius by it
		float e = (float) Math.exp(u.ext.x);
		// the survey grid, drifting
		float step = m.l(16f);
		float tx = (u.drift * 1.28f) % 64f, ty = (u.drift * 0.72f) % 64f;
		for (int axis = 0; axis < 2; axis++) {
			float off = m.l(axis == 0 ? tx : ty);
			for (int i = -20; i <= 20; i++) {
				float d = i * step + off - m.l(32f);
				if (Math.abs(d) >= dr - 0.5f) {
					continue;
				}
				float hlen = (float) Math.sqrt(dr * dr - d * d);
				boolean major = Math.floorMod(i, 4) == 0;
				int col = argb((major ? 0.085f : 0.045f) * o, 0xFFFFFF);
				float[] pts = axis == 0 ? new float[] {dx + d, dy - hlen, dx + d, dy + hlen} : new float[] {dx - hlen, dy + d, dx + hlen, dy + d};
				p.line(pts, m.l(1f), col, false);
			}
		}
		p.sector(dx, dy, dr * 0.55f, dr, 0f, TAU, 0, argb(0.55f * o, 0), null);
		// the labelled rings, the reach, the flattened land
		for (float[] mk : u.marks) {
			float r = dr * Diagram.scaleIn(mk[0], e);
			if (r < dr - m.l(1f)) {
				p.circleLine(dx, dy, r, m.l(1f), argb(0.2f * o * mk[1], 0xFFFFFF), m.l(2f), m.l(3f));
			}
		}
		float rr = dr * Math.min(Diagram.scaleIn(u.reach.x, e), 1f);
		if (u.reach.x > u.fl.x + 2f && rr > m.l(2f)) {
			p.circleLine(dx, dy, rr, m.l(1f), argb(0.16f * o, 0xFFFFFF), m.l(1f), m.l(3f));
		}
		float rf = dr * Math.min(Diagram.scaleIn(u.fl.x, e), 1f);
		if (rf > m.l(1f)) {
			p.sector(dx, dy, 0f, rf, 0f, TAU, argb(0.075f * o, colour), argb(0.075f * o, colour), null);
			p.ring(dx, dy, rf, m.l(1.2f), argb(o, colour));
		}
		for (int q = 0; q < 2; q++) {
			float xo = u.xsO[q] * o;
			Proj pr = u.xsI[q] >= 0 ? u.proj.get(u.xsI[q]) : null;
			if (pr != null && xo > 0.01f) {
				float f = Proj.atExtent(pr.ext, e);
				int lc = lasers().get(u.xsI[q]).rgb();
				for (float[] b : pr.bands) {
					p.sector(dx, dy, dr * Math.min(b[0] * f, 1f) * u.xsS[q], dr * Math.min(b[1] * f, 1f) * u.xsS[q], 0f, TAU, argb(0.16f * xo, lc), argb(0.16f * xo, lc), null);
				}
			}
		}
		// the crater, its rim tweened point by point
		float[] round = Geo.unitCircle(Diagram.RIM);
		float[] rim = new float[2 * Diagram.RIM];
		boolean some = false;
		for (int k = 0; k < Diagram.RIM; k++) {
			float r = Math.min(Diagram.scaleIn(u.cr[k].x, e), 1f);
			rim[2 * k] = round[2 * k] * r;
			rim[2 * k + 1] = round[2 * k + 1] * r;
			some |= Geo.hypot(rim[2 * k], rim[2 * k + 1]) * dr > m.l(1f);
		}
		if (some) {
			float[] pts = new float[rim.length];
			for (int k = 0; k < Diagram.RIM; k++) {
				pts[2 * k] = dx + rim[2 * k] * dr;
				pts[2 * k + 1] = dy + rim[2 * k + 1] * dr;
			}
			p.fan(dx, dy, pts, argb(o, DARK), argb(o, DARK));
			p.line(pts, m.l(1.4f), argb(o, colour), true);
			for (float k : new float[] {0.62f, 0.26f}) {
				float[] in = new float[Diagram.RIM];
				for (int i = 0; i < Diagram.RIM; i += 2) {
					float r = Math.min(Diagram.scaleIn(u.cr[i].x * k, e), 1f) * dr;
					in[i] = dx + round[2 * i] * r;
					in[i + 1] = dy + round[2 * i + 1] * r;
				}
				p.line(in, m.l(1f), argb(0.11f * o, 0xFFFFFF), true);
			}
		}
		// what else it leaves, crossfading as the laser changes
		List<Object[]> words = new ArrayList<>();
		// (a Region's outlines, on the screen, with their colour: drawn after the labels, which they stop short of)
		List<Object[]> outlines = new ArrayList<>();
		for (int q = 0; q < 2; q++) {
			int i = u.xsI[q];
			float xo = u.xsO[q] * o, k = u.xsS[q];
			if (i < 0 || xo < 0.01f) {
				continue;
			}
			Proj pr = u.proj.get(i);
			if (pr == null) {
				continue;
			}
			int lc = lasers().get(i).rgb();
			// (projected for its own reach: brought to the view's, kept inside it while a bigger one shrinks away)
			float f = Proj.atExtent(pr.ext, e);
			for (float[] fill : pr.fills) {
				float[] pts = at(fill, f, dx, dy, dr, k);
				int nf = Math.max(fill.length / 2, 1);
				float sx = 0f, sy = 0f;
				for (int v = 0; v < fill.length; v += 2) {
					sx += fill[v];
					sy += fill[v + 1];
				}
				float[] c = at(new float[] {sx / nf, sy / nf}, f, dx, dy, dr, k);
				p.fan(c[0], c[1], pts, argb(xo, DARK), argb(xo, DARK));
				p.line(pts, m.l(1.2f), argb(xo, lc), true);
			}
			for (int g = 0; g < pr.regionPieces.size(); g++) {
				// (each piece fanned from its own middle, then the outlines over them: diagram.rs's Extra::Region)
				for (float[] fill : pr.regionPieces.get(g)) {
					float[] pts = at(fill, f, dx, dy, dr, k);
					int nf = Math.max(fill.length / 2, 1);
					float sx = 0f, sy = 0f;
					for (int v = 0; v < fill.length; v += 2) {
						sx += fill[v];
						sy += fill[v + 1];
					}
					float[] c = at(new float[] {sx / nf, sy / nf}, f, dx, dy, dr, k);
					p.fan(c[0], c[1], pts, argb(xo, DARK), argb(xo, DARK));
				}
				// (the outlines are drawn after the labels, which they stop short of)
				for (float[] lp : pr.regionLoops.get(g)) {
					outlines.add(new Object[] {at(lp, f, dx, dy, dr, k), argb(xo, lc)});
				}
			}
			for (int v = 0; v < pr.lines.size(); v++) {
				p.line(at(pr.lines.get(v), f, dx, dy, dr, k), m.l(1f), argb(0.8f * xo, lc), pr.linesClosed.get(v));
			}
			for (int v = 0; v < pr.rings.size(); v++) {
				if (pr.ringsDashed.get(v)) {
					p.dashed(at(pr.rings.get(v), f, dx, dy, dr, k), m.l(1f), argb(0.8f * xo, lc), m.l(3f), m.l(3f), false);
				} else {
					p.line(at(pr.rings.get(v), f, dx, dy, dr, k), m.l(1f), argb(0.8f * xo, lc), false);
				}
			}
			if (pr.shaft) {
				p.sector(dx, dy, 0f, Math.max(dr * 0.019f, m.l(1.5f)), 0f, TAU, argb(xo, lc), argb(xo, lc), null);
			}
			for (int v = 0; v < pr.words.size(); v++) {
				float[] wp = at(pr.wordsAt.get(v), f, dx, dy, dr, k);
				words.add(new Object[] {wp[0], wp[1], pr.words.get(v), xo});
			}
		}
		// the target's cross, the rims
		float t5 = m.l(5f);
		p.line(new float[] {dx - t5, dy, dx + t5, dy}, m.l(1f), argb(0.75f * o, 0xFFFFFF), false);
		p.line(new float[] {dx, dy - t5, dx, dy + t5}, m.l(1f), argb(0.75f * o, 0xFFFFFF), false);
		p.ring(dx, dy, dr, m.l(1f), argb(0.28f * o, 0xFFFFFF));
		p.ring(dx, dy, dr + m.l(3.5f), m.l(1f), argb(0.09f * o, 0xFFFFFF));
		// the strike line: every label of the view lies over it on its own backing, and it stops for the band's rows
		if (strike != null) {
			for (float[] seg : cut(strike.from[0], strike.from[1], dx, dy, strike.keep, m.l(3f))) {
				p.line(seg, m.l(1f), argb(0.85f * strike.o, colour), false);
			}
			p.sector(dx, dy, 0f, m.l(2.5f), 0f, TAU, argb(strike.o, colour), argb(strike.o, colour), null);
		}
		// the labels, each on a backing of the disc's own dark
		float s = m.size(Font.RING);
		float th = LINE * s;
		List<Rect> taken = new ArrayList<>();
		// where you stand
		float yd = Math.min(dr * Diagram.scaleIn(u.you.x, e), dr - m.l(8f));
		p.sector(dx, dy + yd, 0f, m.l(3.5f) + m.l(2f), 0f, TAU, argb(o, DISC), argb(o, DISC), null);
		p.sector(dx, dy + yd, 0f, m.l(3.5f), 0f, TAU, argb(o, 0xFFFFFF), argb(o, 0xFFFFFF), null);
		String yt = u.you.x > e * 1.36f ? "YOU " + (int) Geo.round(u.you.x / 10f) * 10 : "YOU";
		if (!backed(p, taken, circ, o, yt, dx + m.l(8f), dy + yd - th / 2f, argb(o, 0xE6E9EF), LEFT)) {
			backed(p, taken, circ, o, yt, dx, dy + yd - m.l(8f) - th, argb(o, 0xE6E9EF), CENTER);
		}
		float k = dr * 0.86f;
		// the rings' labels. One says the unit: the outermost that has room for it, on its ring or slid in a little off the
		// view's rim (a small view's top is too narrow for it on the ring), clear of the next ring's label
		float[] want = Diagram.marks(u.extTo);
		float unit = Float.NaN, unitY = 0f;
		for (int wi = want.length - 1; wi >= 0; wi--) {
			float mk = want[wi];
			if (dr * Diagram.scaleIn(mk, e) > dr - m.l(2f) || (wi == 0 && k < m.l(100f))) {
				continue;
			}
			float w = p.width((int) mk + " BLOCKS", s);
			float floor = wi > 0 ? ringY(want[wi - 1], dy, dr, e) - m.l(2f) : Float.POSITIVE_INFINITY;
			boolean room = false;
			float y = 0f;
			for (int d = 0; d <= 5 && !room; d++) {
				y = ringY(mk, dy, dr, e) + d * m.l(2f);
				Rect bk = rect(dx - w / 2f - m.l(2f), y - m.l(2f), w + m.l(4f), th + m.l(4f));
				room = circ.holds(bk, 0f) && bk.y() + bk.h() <= floor;
			}
			if (room) {
				unit = mk;
				unitY = y;
				break;
			}
		}
		// (the strongest first: one arriving takes its place from one leaving as it overtakes it)
		List<float[]> order = new ArrayList<>(u.marks);
		order.sort((a, b) -> Float.compare(b[1], a[1]));
		for (float[] mark : order) {
			float mk = mark[0], mo = mark[1];
			float r = dr * Diagram.scaleIn(mk, e);
			if (r > dr - m.l(2f) || (mk == u.marks.get(0)[0] && k < m.l(100f)) || mo * o < 0.03f) {
				continue;
			}
			String text;
			float y;
			if (unit == mk) {
				text = (int) mk + " BLOCKS";
				y = unitY;
			} else if (!contains(want, mk) && mk >= e * 0.999f && mo < 1f) {
				// (a ring leaving past the view's rim keeps what it said)
				text = (int) mk + " BLOCKS";
				y = ringY(mk, dy, dr, e);
			} else {
				text = String.valueOf((int) mk);
				y = ringY(mk, dy, dr, e);
			}
			backed(p, taken, circ, o, text, dx, y, argb(o * mo, 0x9AA2B0), CENTER);
		}
		for (Object[] w : words) {
			backed(p, taken, circ, o, (String) w[2], (float) w[0], (float) w[1] - th / 2f, argb((float) w[3], 0xE6E9EF), CENTER);
		}
		// a Region's outline over the labels' backings, stopping the same `gap` short of each label and of where you stand on both
		// sides, so it reads as one line with a gap left for each, not one running under it (Horizon 0.5.20's, draw.rs's diagram)
		if (!outlines.isEmpty()) {
			float gap = m.l(2.5f), ydot = m.l(5.5f) + gap;
			List<Rect> keep = new ArrayList<>();
			for (Rect t : taken) {
				keep.add(rect(t.x() - gap, t.y() - gap, t.w() + 2f * gap, t.h() + 2f * gap));
			}
			keep.add(rect(dx - ydot, dy + yd - ydot, 2f * ydot, 2f * ydot));
			// (each edge its own stroke, run on half the stroke's width past each end so the corners close square: as one line the
			// game joins steps this short across their corners, in diagonal slivers)
			float w = m.l(1.2f);
			for (Object[] ol : outlines) {
				float[] l = (float[]) ol[0];
				int col = (Integer) ol[1];
				int n = l.length / 2;
				for (int i = 0; i < n; i++) {
					int j = (i + 1) % n;
					for (float[] sg : cut(l[2 * i], l[2 * i + 1], l[2 * j], l[2 * j + 1], keep, 0f)) {
						float len = Geo.hypot(sg[2] - sg[0], sg[3] - sg[1]);
						float ux = (sg[2] - sg[0]) / len * w / 2f, uy = (sg[3] - sg[1]) / len * w / 2f;
						p.line(new float[] {sg[0] - ux, sg[1] - uy, sg[2] + ux, sg[3] + uy}, w, col, false);
					}
				}
			}
		}
	}

	private float ringY(float mk, float dy, float dr, float e) {
		return dy - dr * Diagram.scaleIn(mk, e) + u.map.l(2f);
	}

	static boolean contains(float[] v, float k) {
		for (float f : v) {
			if (f == k) {
				return true;
			}
		}
		return false;
	}

	/** Points of an extra (shares of its own view's radius) onto the view as it stands: brought to its reach, kept inside it. */
	static float[] at(float[] v, float f, float dx, float dy, float dr, float k) {
		float[] out = new float[v.length];
		for (int i = 0; i < v.length; i += 2) {
			float x = v[i] * f, y = v[i + 1] * f;
			// (kept inside the view: only a point at its rim or past it has its distance worked out)
			if (x * x + y * y > 0.99f) {
				float d = Geo.hypot(x, y);
				if (d > 1f) {
					x /= d;
					y /= d;
				}
			}
			out[i] = dx + x * dr * k;
			out[i + 1] = dy + y * dr * k;
		}
		return out;
	}

	/** The strike line as the diagram draws it: from the blade's inner edge, its strength, and what it gives way to. */
	record Strike(float[] from, float o, List<Rect> keep) {}

	/** The line from a to b less its parts over the rectangles `keep`: the pieces left ({ax, ay, bx, by}), each at least `least` long. */
	public static List<float[]> cut(float ax, float ay, float bx, float by, List<Rect> keep, float least) {
		float dx = bx - ax, dy = by - ay;
		float len = Geo.hypot(dx, dy);
		List<float[]> out = new ArrayList<>();
		if (!(len > 1e-3f)) {
			return out;
		}
		// where the line is inside each rectangle, as shares of its length
		List<float[]> gone = new ArrayList<>();
		for (Rect r : keep) {
			float t0 = 0f, t1 = 1f;
			boolean hit = true;
			float[][] axes = {{ax, dx, r.x(), r.x() + r.w()}, {ay, dy, r.y(), r.y() + r.h()}};
			for (float[] a : axes) {
				float pp = a[0], d = a[1], lo = a[2], hi = a[3];
				if (Math.abs(d) < 1e-6f) {
					hit &= pp >= lo && pp <= hi;
				} else {
					float u = (lo - pp) / d, v = (hi - pp) / d;
					t0 = Math.max(t0, Math.min(u, v));
					t1 = Math.min(t1, Math.max(u, v));
				}
			}
			if (hit && t1 > t0) {
				gone.add(new float[] {t0, t1});
			}
		}
		gone.sort((x, y) -> Float.compare(x[0], y[0]));
		gone.add(new float[] {1f, 1f});
		float from = 0f;
		for (float[] g : gone) {
			if ((g[0] - from) * len >= Math.max(least, 1e-3f)) {
				out.add(new float[] {ax + dx * from, ay + dy * from, ax + dx * g[0], ay + dy * g[0]});
			}
			from = Math.max(from, g[1]);
		}
		return out;
	}
}
