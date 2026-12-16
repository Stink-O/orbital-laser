package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.TAU;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.fade;
import static dev.orbital.uplink.Geo.mix;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.CENTER;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.Shape.Stroke;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

/**
 * The controls the band, the settings page and the warning card share (draw.rs's `segs`, `field`, `button`): a row of choices
 * as a segmented control with a pill that slides to the one chosen, a page's button, a field a number is typed in, and the
 * motion helpers the pages use (their rows coming in one after another). Each control's hover and press are eased in
 * UplinkState ({@code fx}, {@code pill}); a control adds the region a click lands on to the frame's hits while it is live.
 */
final class Controls {
	private final Uplink u;

	Controls(Uplink u) {
		this.u = u;
	}

	private static boolean same(Rect a, Rect b) {
		return Math.abs(a.y() - b.y()) < 0.01f;
	}

	/** How much of a cell the pill covers: across it, and down it where the row has two lines. */
	private static float cov(Rect pill, Rect r) {
		return Math.max(Math.min(pill.x() + pill.w(), r.x() + r.w()) - Math.max(pill.x(), r.x()), 0f) / Math.max(r.w(), 0.1f)
				* Geo.clamp((Math.min(pill.y() + pill.h(), r.y() + r.h()) - Math.max(pill.y(), r.y())) / Math.max(pill.h(), 0.1f), 0f, 1f);
	}

	/**
	 * A row of choices as a segmented control: a track (a little lighter than what it lies on, a thin outline), a cell a
	 * choice with a faint divider between, the chosen one under a pill that slides to it (its colour `pillOf` the choice,
	 * blended as it slides), each cell lifting as the cursor comes over it and flashing as it is clicked. Colour swatches in
	 * place of words: the pill a light frame round the chosen one.
	 */
	void segs(Pen p, int key, List<Rect> cells, String[] texts, int[] swatches, float size, float pady, int picked, IntUnaryOperator pillOf, float ao,
			Hit hover, IntFunction<Hit> hit, List<HitAt> hits, boolean live) {
		Map m = u.map;
		if (cells.isEmpty() || ao < 0.004f) {
			return;
		}
		// (a track a line of cells: one, or two where a long row is set on two lines)
		float t = m.l(2f);
		int from = 0;
		for (int k = 1; k <= cells.size(); k++) {
			if (k == cells.size() || !same(cells.get(k), cells.get(from))) {
				Rect first = cells.get(from), last = cells.get(k - 1);
				Rect tr = rect(first.x() - t, first.y() - t, last.x() + last.w() - first.x() + 2f * t, first.h() + 2f * t);
				p.rounded(tr, m.l(4f), argb(0.07f * ao, 0xFFFFFF), edge(m.l(1f), 0.18f * ao));
				from = k;
			}
		}
		int nc = cells.size();
		Rect sel = cells.get(Math.min(picked, nc - 1));
		float[] pl = u.pill(key, sel.x(), sel.w(), sel.y() - cells.get(0).y());
		Rect pill = rect(pl[0] + m.l(1f), cells.get(0).y() + pl[2] + m.l(1f), Math.max(pl[1] - m.l(2f), 0.1f), sel.h() - m.l(2f));
		// (the pill's colour: between the two choices it lies between)
		float pc = pl[0] + pl[1] / 2f;
		int j = 0;
		for (int k = nc - 1; k >= 0; k--) {
			if (cells.get(k).x() + cells.get(k).w() / 2f <= pc) {
				j = k;
				break;
			}
		}
		j = Math.min(j, nc - 1);
		int k2 = Math.min(j + 1, nc - 1);
		float cj = cells.get(j).x() + cells.get(j).w() / 2f, ck = cells.get(k2).x() + cells.get(k2).w() / 2f;
		float f = k2 > j ? Geo.clamp((pc - cj) / (ck - cj), 0f, 1f) : 0f;
		float[][] fxs = new float[nc][];
		for (int k = 0; k < nc; k++) {
			fxs[k] = u.fx(hit.apply(k), hover, false);
		}
		// the cells' lift under the cursor and their flash as clicked
		for (int k = 0; k < nc; k++) {
			Rect r = cells.get(k);
			float a = (0.11f * fxs[k][0] + 0.2f * fxs[k][1]) * ao;
			if (a > 0.004f) {
				p.rounded(rect(r.x() + m.l(1f), r.y() + m.l(1f), r.w() - m.l(2f), r.h() - m.l(2f)), m.l(3f), argb(a, 0xFFFFFF), null);
			}
		}
		// the dividers, fading where the pill or a lifted cell meets them
		for (int k = 1; k < nc; k++) {
			if (!same(cells.get(k), cells.get(k - 1))) {
				continue;
			}
			Rect r = cells.get(k);
			float near = Math.max(Math.max(cov(pill, cells.get(k - 1)), cov(pill, r)), Math.max(fxs[k - 1][0], fxs[k][0]));
			p.line(new float[] {r.x(), r.y() + r.h() * 0.24f, r.x(), r.y() + r.h() * 0.76f}, m.l(1f), argb(0.16f * ao * (1f - near), 0xFFFFFF), false);
		}
		float flash = fxs[Math.min(picked, nc - 1)][1];
		if (swatches.length == 0) {
			int col = mix(0xFF000000 | pillOf.applyAsInt(j), 0xFF000000 | pillOf.applyAsInt(k2), f);
			p.rounded(pill, m.l(3f), fade(mix(col, 0xFFFFFFFF, 0.3f * flash), ao), null);
		} else {
			p.rounded(rect(pill.x() - m.l(0.5f), pill.y() - m.l(0.5f), pill.w() + m.l(1f), pill.h() + m.l(1f)), m.l(3f), 0,
					stroke(m.l(2f), argb(ao, mix(0xFFE9ECF1, 0xFFFFFFFF, flash))));
		}
		for (int k = 0; k < nc; k++) {
			Rect r = cells.get(k);
			float hv = fxs[k][0];
			if (k < swatches.length) {
				int sw = swatches[k];
				float sq = Math.min(r.w() - 2f * m.l(5f), r.h() - 2f * m.l(4f)) * (1f + 0.1f * hv);
				Rect b = rect(r.x() + r.w() / 2f - sq / 2f, r.y() + r.h() / 2f - sq / 2f, sq, sq);
				p.rounded(b, m.l(2.5f), argb(ao, mix(0xFF000000 | sw, 0xFF000000 | lighten(sw), hv)), edge(m.l(1f), 0.25f * ao));
			} else if (k < texts.length) {
				int rest = mix(0xFFB6BCC8, 0xFFFFFFFF, hv);
				int col = mix(rest, 0xFF0B0D10, cov(pill, r));
				p.label(texts[k], r.x() + r.w() / 2f, r.y() + pady, size, fade(col, ao), CENTER, box(r));
			}
			if (live) {
				hits.add(new HitAt(box(r), hit.apply(k)));
			}
		}
	}

	float segW(Pen p, String[] opts, float s, float padx) {
		float w = 0f;
		for (String t : opts) {
			w += p.width(t, s) + 2f * padx;
		}
		return w + u.map.l(4f);
	}

	float boxW(Pen p, String t, float s) {
		return Math.max(Math.max(p.width(t, s) + u.map.l(20f), u.map.l(54f)), p.width("1000x_", s) + u.map.l(20f));
	}

	/** A segmented control of the settings page: its cells from `x`, as wide as their words. */
	void seg(Pen p, List<HitAt> hits, float x, float by, float bh, float s, float padx, float pady, int key, String[] opts, int sel, IntUnaryOperator pill,
			IntFunction<Hit> hit, float ao, Hit hover, boolean live) {
		List<Rect> cells = new ArrayList<>();
		for (String t : opts) {
			float w = p.width(t, s) + 2f * padx;
			cells.add(rect(x, by, w, bh));
			x += w;
		}
		segs(p, key, cells, opts, new int[0], s, pady, sel, pill, ao, hover, hit, hits, live);
	}

	/**
	 * A field a number is typed in: a well with an outline, lifting under the cursor; with the keyboard (`typing`, eased) its
	 * outline lit in the sky's colour, its well lighter, the text white with its caret.
	 */
	void field(Pen p, Rect b, Hit h, String text, boolean typing, int rest, float s, float pady, float ao, Hit hover, List<HitAt> hits, boolean live) {
		Map m = u.map;
		float[] f = u.fx(h, hover, typing);
		float hv = f[0], pr = f[1], fo = f[2];
		int fill = argb((0.06f + 0.06f * hv + 0.1f * fo + 0.15f * pr) * ao, 0xFFFFFF);
		int line = mix(argb(0.2f + 0.15f * hv, 0xFFFFFF), 0xFF000000 | SKY, fo);
		p.rounded(b, m.l(3f), fill, new Stroke(m.l(1f) + m.l(0.5f) * fo, fade(line, ao), 0f, 0f));
		p.label(text, b.x() + b.w() / 2f, b.y() + pady, s, fade(mix(0xFF000000 | rest, 0xFFFFFFFF, fo), ao), CENTER, box(b));
		if (live) {
			hits.add(new HitAt(box(b), h));
		}
	}

	/**
	 * The flying speed's bar from `x` (1x to 40x), `w` long, about `midY`: its track and fill easing to the speed (keeping to the
	 * pointer while dragged), the speed a click would give marked under the cursor, and the knob. The settings page's FLY SPEED
	 * row (draw.rs's), and the port's own FLY SPEED panel on the wheel.
	 */
	void flyBar(Pen p, Ctx c, List<HitAt> hits, float x, float midY, float w, float flyAo, Hit hover, boolean live) {
		Map m = u.map;
		Rect bar = rect(x, midY - m.l(8f), w, m.l(16f));
		float fill = u.flyFill(frac(c.fly));
		float[] bf = u.fx(H_FLYBAR, hover, false);
		float hv = bf[0], pr = bf[1];
		if (u.dragging != null) {
			hv = 1f;
		}
		float th = m.l(4f) + m.l(2f) * hv;
		p.rounded(rect(bar.x(), midY - th / 2f, bar.w(), th), th / 2f, argb(flyAo, mix(0xFF2A3038, 0xFF3A424D, hv)), null);
		if (fill * bar.w() > 0.2f) {
			p.rounded(rect(bar.x(), midY - th / 2f, fill * bar.w(), th), th / 2f, argb(flyAo, 0xE9ECF1), null);
		}
		if (c.flyOk && u.dragging == null && u.hasCursor && inside(bar, u.cursorX, u.cursorY)) {
			float v = Wheel.barSpeed((u.cursorX - bar.x()) / bar.w());
			u.barHover = v;
			float at = bar.x() + bar.w() * frac(v);
			p.rounded(rect(at - m.l(1f), midY - m.l(7f), m.l(2f), m.l(14f)), m.l(1f), argb(0.7f * hv * flyAo, SKY), null);
		} else {
			u.barHover = Float.NaN;
		}
		float kx = bar.x() + bar.w() * fill;
		float kr = m.l(7f) + m.l(1.5f) * hv;
		p.sector(kx, midY, 0f, kr + m.l(4f) * pr, 0f, TAU, argb(0.25f * pr * flyAo, 0xFFFFFF), argb(0f, 0xFFFFFF), null);
		p.sector(kx, midY, 0f, kr, 0f, TAU, argb(flyAo, 0xFFFFFF), argb(flyAo, 0xFFFFFF), null);
		if (live) {
			hits.add(new HitAt(box(rect(bar.x() - m.l(6f), bar.y(), bar.w() + m.l(12f), bar.h())), new Hit.FlyBar(bar.x(), bar.w())));
		}
	}

	/** A button of the settings page (as BACK): lighter under the cursor, a flash as it is clicked; `lit` outlined in the sky's colour. */
	void sheetButton(Pen p, Rect b, String text, Hit h, float ao, float s, float padx, float pady, Hit hover, List<HitAt> hits, boolean live, boolean lit) {
		Map m = u.map;
		float[] f = u.fx(h, hover, false);
		int line = lit ? argb((0.55f + 0.3f * f[0]) * ao, SKY) : argb((0.16f + 0.2f * f[0]) * ao, 0xFFFFFF);
		p.rounded(b, m.l(4f), argb((0.1f + 0.1f * f[0] + 0.18f * f[1]) * ao, 0xFFFFFF), new Stroke(m.l(1f), line, 0f, 0f));
		p.label(text, b.x() + padx, b.y() + pady, s, fade(mix(0xFFD6DAE2, 0xFFFFFFFF, f[0]), ao), LEFT, box(b));
		if (live) {
			hits.add(new HitAt(box(b), h));
		}
	}

	private static int lighten(int rgb) {
		int out = 0;
		for (int s = 16; s >= 0; s -= 8) {
			float v = (rgb >> s) & 0xFF;
			out |= ((int) (v + (255f - v) * 0.25f)) << s;
		}
		return out;
	}

	// ---- the pages' motion ----

	/** From `a` to `b` by `g`. */
	static float lerp(float a, float b, float g) {
		return a + (b - a) * g;
	}

	/** Row `k` of a page coming in, `since` seconds after the page was whole: one after another as it opens, all at once as it goes. */
	static float stagger(boolean opening, float since, int k) {
		return opening ? soft((since - k * 0.04f) / 0.24f) : 1f;
	}

	/** How far along the flying speed's bar (1x to BAR_MAX, in even ratios) speed `v` stands, 0 to 1. */
	static float frac(float v) {
		return Geo.clamp((float) Math.log(Math.max(v, 1f)) / (float) Math.log(Wheel.BAR_MAX), 0f, 1f);
	}
}
