package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Shape.CENTER;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import dev.orbital.uplink.UplinkState.Row;
import java.util.ArrayList;
import java.util.List;

/**
 * The band under the target view in the hub (draw.rs's `band_rows` and `band`): the shown laser's own settings, a row each
 * ({@link UplinkState#rows}: BLAST SOUND, IMPACT FRAMES, KNOCKBACK, a ship's APPROACH...), its name over its choices as a
 * segmented control ({@link Controls#segs}), sized to fit the hub's circle at its height, a long row set on two lines on the
 * smallest GUI. Laid out first each frame (the strike line keeps clear of it), drawn after the target view. Called by
 * {@link Uplink#paint}.
 */
final class HubBand {
	private final Uplink u;

	HubBand(Uplink u) {
		this.u = u;
	}

	/**
	 * The band's rows laid out, at rest: a row a setting, its name over its choices, as wide as their names, at the largest
	 * size at which every row fits the hub at its height.
	 */
	List<BandRow> bandRows(Pen p, Ctx c, int f, float cx, float top, float hub, Hit hover) {
		Map m = u.map;
		float wy = u.wheel()[1];
		List<Row> rows = rows(f);
		float rh = u.rowH();
		float cpad = m.l(4.5f), track = m.l(2f);
		float ls = m.size(Font.ROW_LABEL);
		// (one size for every row's choices: the largest at which each fits the hub at its height)
		float common = m.size(Font.ROW_BUTTON);
		for (int ri = 0; ri < rows.size(); ri++) {
			Row row = rows.get(ri);
			float by = top + m.l(4f) + ri * rh + LINE * ls + m.l(3f);
			while (true) {
				float bh = LINE * common + 2f * cpad;
				float total = sum(widthOf(p, row, common, padOf(common))) + 2f * track;
				if (total <= Math.min(chord(by - track, hub, wy), chord(by + bh + track, hub, wy)) - m.l(4f)) {
					break;
				}
				float s = m.smaller(common);
				if (Float.isNaN(s)) {
					break;
				}
				common = s;
			}
		}
		List<BandRow> out = new ArrayList<>(rows.size());
		float down = 0f;
		for (int ri = 0; ri < rows.size(); ri++) {
			Row row = rows.get(ri);
			float y = top + m.l(4f) + ri * rh + down;
			float by = y + LINE * ls + m.l(3f);
			// the choices, as wide as their names, shrunk till they fit the hub at that height
			float bs = common, pad = padOf(common), more = 0f;
			List<Rect> cells;
			while (true) {
				float bh = LINE * bs + 2f * cpad;
				float[] ws = widthOf(p, row, bs, pad);
				float total = sum(ws);
				float room = Math.min(chord(by - track, hub, wy), chord(by + bh + track, hub, wy)) - m.l(4f) - 2f * track;
				if (total <= room) {
					cells = cellLine(ws, 0, ws.length, cx, by, bh);
					break;
				}
				if (Float.isNaN(m.smaller(bs))) {
					// (the smallest text and still too long for the hub at this height, as on the smallest GUI: on two lines,
					// cut where they come out most alike, the rows under it moved down)
					int cut = -1;
					float bestWorst = 0f;
					for (int a = 1; a < ws.length; a++) {
						float worst = Math.max(sum(ws, 0, a), sum(ws, a, ws.length));
						if (cut < 0 || worst < bestWorst) {
							cut = a;
							bestWorst = worst;
						}
					}
					if (cut < 0) {
						cells = cellLine(ws, 0, ws.length, cx, by, bh);
						break;
					}
					more = bh + 2f * track + m.l(2f);
					cells = cellLine(ws, 0, cut, cx, by, bh);
					cells.addAll(cellLine(ws, cut, ws.length, cx, by + more, bh));
					break;
				}
				bs = m.smaller(bs);
				pad = m.l(5f);
			}
			// (the colours are swatches: the row's name says which one is chosen, or the one under the cursor)
			String label = row.label;
			if (row == Row.COLOUR) {
				int k = hover instanceof Hit.Opt o && o.row() == Row.COLOUR && o.i() == f ? o.k() : row.picked(c, f);
				label = row.label + " " + (k >= 0 && k < Wheel.COLOURS.length ? Wheel.COLOURS[k][0] : "");
			}
			float left = cx, right = cx;
			for (Rect r : cells) {
				left = Math.min(left, r.x());
				right = Math.max(right, r.x() + r.w());
			}
			float halfW = Math.max(Math.max(p.width(label, ls) / 2f, cx - left + track), right - cx + track) + m.l(5f);
			out.add(new BandRow(row, label, y, cells, bs, rect(cx - halfW, y - m.l(2f), 2f * halfW, rh + more)));
			down += more;
		}
		return out;
	}

	private float chord(float y, float hub, float wy) {
		float r = hub - u.map.l(3f);
		float d = Math.abs(y - wy);
		return d >= r ? 0f : 2f * (float) Math.sqrt(r * r - d * d);
	}

	private float padOf(float s) {
		return s < u.map.size(Font.ROW_BUTTON) ? u.map.l(5f) : u.map.l(7f);
	}

	private float[] widthOf(Pen p, Row row, float s, float pad) {
		float[] w = new float[row.count()];
		if (row == Row.COLOUR) {
			java.util.Arrays.fill(w, u.map.l(15f) + 2f * u.map.l(5f));
		} else {
			String[] opts = row.opts();
			for (int k = 0; k < w.length; k++) {
				w[k] = p.width(opts[k], s) + 2f * pad;
			}
		}
		return w;
	}

	private static float sum(float[] v) {
		return sum(v, 0, v.length);
	}

	private static float sum(float[] v, int from, int to) {
		float s = 0f;
		for (int k = from; k < to; k++) {
			s += v[k];
		}
		return s;
	}

	private static List<Rect> cellLine(float[] ws, int from, int to, float cx, float y, float bh) {
		float x = cx - sum(ws, from, to) / 2f;
		List<Rect> out = new ArrayList<>();
		for (int k = from; k < to; k++) {
			out.add(rect(x, y, ws[k], bh));
			x += ws[k];
		}
		return out;
	}

	/**
	 * The band under the diagram drawn: each row's name over its choices, the picked one on a pill in the laser's colour, the
	 * rows coming in one after another.
	 */
	void band(Pen p, Ctx c, int f, List<BandRow> rows, float cx, float top, float o, Hit hover, List<HitAt> hits, boolean open) {
		Map m = u.map;
		float wy = u.wheel()[1];
		int accent = lasers().get(f).rgb();
		// the line over the band
		p.line(new float[] {cx - m.l(75f), top, cx + m.l(75f), top}, m.l(1f), argb(0.14f * o, 0xFFFFFF), false);
		Back within = new Back.Circle(cx, wy, u.h.x * u.coreS - m.l(3f));
		float dtNow = u.now - u.rowsT;
		float cpad = m.l(4.5f);
		float ls = m.size(Font.ROW_LABEL);
		for (int ri = 0; ri < rows.size(); ri++) {
			BandRow br = rows.get(ri);
			float ro = soft((dtNow - 0.08f - ri * 0.045f) / 0.25f);
			float ao = o * ro;
			float off = m.l(8f) * (1f - ro);
			p.label(br.label, cx, br.y + off, ls, argb(ao, 0xA9B0BD), CENTER, within);
			int picked = br.row.picked(c, f);
			List<Rect> rects = new ArrayList<>(br.cells.size());
			for (Rect r : br.cells) {
				rects.add(rect(r.x(), r.y() + off, r.w(), r.h()));
			}
			int[] swatches = br.row == Row.COLOUR ? Wheel.COLOUR_RGB : new int[0];
			boolean live = open && ao > 0.5f;
			Row rowC = br.row;
			u.controls.segs(p, ri, rects, br.row.opts(), swatches, br.size, cpad, picked, k -> accent, ao, hover, k -> new Hit.Opt(rowC, k, f), hits, live);
		}
	}

	/** A row of the band laid out: its name, its top, its choices' cells, their text's size, and the ground it keeps clear of the strike line. */
	record BandRow(Row row, String label, float y, List<Rect> cells, float size, Rect keep) {}
}
