package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.mix;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.Shape.RIGHT;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.Laser;
import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.UplinkState.HitAt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * The plate under the wheel (draw.rs's `plate`, catalog.rs's facts): the shown laser's picture (crossfading), its name (sliding
 * as it changes), what it does to the player, its facts (CRATER, FLATTENS, RUNS, RANGE, and FIRED where it fits) in four, two
 * or one columns, and at its foot the notes: Horizon's line about the player's view settings and the port's own (PcFit.notes),
 * as many as fit two lines. Laid out the same for every laser on a GUI ({@code PlateFit}), so it never changes height as the
 * laser changes; the wheel keeps clear of its top. Drawn first by {@link Uplink#paint}, and measured once as the wheel opens.
 */
final class LaserPlate {
	private final Uplink u;

	LaserPlate(Uplink u) {
		this.u = u;
	}

	/** The plate's facts for every laser, as it says them (said once: they never change). */
	private static final HashMap<String, String[][]> FACTS = new HashMap<>();

	/** Forget the facts said (Diagram.use: the other table's flattened land). */
	static synchronized void forgetFacts() {
		FACTS.clear();
	}

	private static synchronized String[][] facts(int i) {
		Laser l = lasers().get(i);
		return FACTS.computeIfAbsent(l.key(), k -> {
			Catalog.Entry e = Catalog.entry(k);
			// (what it flattens as the target view draws it: the measured table's, so the plate and the ring agree; the
			// catalog's, Horizon's, with the old table, where they are the same)
			float fl = Diagram.footprint(k).flattens();
			return new String[][] {{"CRATER", e.crater()}, {"FLATTENS", fl > 0f ? (int) Geo.round(fl) + " blocks out" : "nothing"},
					{"RUNS", clock(l.length())}, {"RANGE", (int) Geo.round(l.range()) + " blocks"}};
		});
	}

	/**
	 * How the plate's facts are set on a GUI, the same for every laser so the plate keeps its height and its columns as the
	 * laser changes: how many a row (as many as every laser's fit in), each column's widest over every laser, whether FIRED
	 * fits as a fifth beside every laser's four, and what the plate says of the player's view settings wrapped to the plate's
	 * text width, and to its whole width.
	 */
	private record PlateFit(int perRow, float[] wide, boolean firedRow, List<List<String>> far, List<List<String>> farAcross) {
		static PlateFit of(Pen p, float tw, float across, float sl, float sv, float gap, float firedW) {
			int n = lasers().size();
			float[][] cols = new float[n][4];
			int perRow = 4;
			float[] wide = new float[4];
			boolean firedRow = true;
			for (int i = 0; i < n; i++) {
				String[][] st = facts(i);
				float[] c = cols[i];
				for (int k = 0; k < 4; k++) {
					c[k] = Math.max(p.width(st[k][0], sl), p.width(st[k][1], sv));
					wide[k] = Math.max(wide[k], c[k]);
				}
				float all = c[0] + c[1] + c[2] + c[3];
				int fits = all + 3f * gap <= tw ? 4 : Math.max(c[0], c[2]) + Math.max(c[1], c[3]) + gap <= tw ? 2 : 1;
				perRow = Math.min(perRow, fits);
				firedRow &= all + 4f * gap + firedW <= tw;
			}
			List<List<String>> far = new ArrayList<>(), farAcross = new ArrayList<>();
			for (Catalog.Far f : Catalog.Far.values()) {
				far.add(Geo.wrap(p.fonts, f.label(), tw, sl));
				farAcross.add(Geo.wrap(p.fonts, f.label(), across, sl));
			}
			return new PlateFit(perRow, wide, firedRow, far, farAcross);
		}
	}

	/** The plate: the laser's picture, its name, what it does to the player, and its facts. */
	void plate(Pen p, Ctx c, int shown, float o, List<HitAt> hits, boolean open) {
		Map m = u.map;
		Laser l = lasers().get(shown);
		float pw = Math.min(m.l(700f), m.w() - m.l(20f));
		float x0 = -pw / 2f;
		float pad = m.l(12f);
		boolean art = m.u() * m.scale() >= 0.45f;
		float tx = x0 + (art ? m.l(156f) : m.l(22f));
		float tw = x0 + pw - m.l(22f) - tx;
		// what is said, and how big
		float ns = m.size(Font.PLATE_NAME);
		float ts = m.size(Font.PLATE_TAG);
		// (what it does to the player, as the settings stand; fading over with the facts)
		String tag = u.plate.tag;
		int si = u.plate.stats >= 0 ? u.plate.stats : shown;
		String[][] stats = facts(si);
		float sl = m.size(Font.STAT_LABEL), sv = m.size(Font.STAT_VALUE);
		float nameW = p.width(l.title(), ns);
		if (nameW > tw) {
			ns = Geo.fit(p.fonts, m, l.title(), tw, ns).size();
			nameW = p.width(l.title(), ns);
		}
		// (the longest, the World Eater's three, a size smaller rather than on a line of its own: the plate keeps its height
		// as the laser changes, and nothing under it jumps)
		float row1 = LINE * Math.max(ns, ts) + m.l(6f);
		// (the tag is laid out beside the name it belongs to: as the laser changes the old tag fades out beside the new name,
		// and the plate never changes its height for that moment)
		if (si != shown) {
			String t = lasers().get(si).title();
			float w = p.width(t, m.size(Font.PLATE_NAME));
			nameW = w > tw ? p.width(t, Geo.fit(p.fonts, m, t, tw, m.size(Font.PLATE_NAME)).size()) : w;
		}
		while (nameW + m.l(18f) + p.width(tag, ts) > tw) {
			float s = m.smaller(ts);
			if (!Float.isNaN(s) && s >= m.size(Font.STAT_LABEL)) {
				ts = s;
			} else {
				break;
			}
		}
		float tagW = p.width(tag, ts);
		boolean tagBelow = !tag.isEmpty() && nameW + m.l(18f) + tagW > tw;
		List<String> tagLines = List.of(tag);
		if (tagBelow) {
			Geo.Fit f = Geo.fit(p.fonts, m, tag, tw, ts);
			tagLines = f.lines();
			ts = f.size();
		}
		float tagH = tagBelow ? tagLines.size() * (LINE * ts + m.l(3f)) : 0f;
		// the facts: four columns, or two, or one under another
		float[] cols = new float[4];
		for (int k = 0; k < 4; k++) {
			cols[k] = Math.max(p.width(stats[k][0], sl), p.width(stats[k][1], sv));
		}
		float gap = m.l(30f);
		float firedW = Math.max(Math.max(p.width("FIRED", sl), p.width("never", sv)), p.width("9999", sv));
		// (as many columns as every laser's facts fit in, so the plate keeps its height as the laser changes: worked out once a GUI)
		if (!m.equals(u.plateFitMap) || u.plateFit == null) {
			u.plateFit = PlateFit.of(p, tw, pw - 2f * pad, sl, sv, gap, firedW);
			u.plateFitMap = m;
		}
		PlateFit fit = (PlateFit) u.plateFit;
		int perRow = fit.perRow;
		float statH = LINE * sl + m.l(3f) + LINE * sv;
		int nrows = 4 / perRow;
		// (the line that says the player's view settings won't show a strike: the plate's last, in the small labels' size,
		// wrapped at a space where the plate is narrow. While the settings fall short of any laser the plate keeps the
		// longest's room whichever laser it shows, so it never changes height from laser to laser; with settings that show
		// every strike there is no line and no room)
		boolean farRoom = false;
		if (c.view != null) {
			if (!c.view.equals(u.farAnyFor)) {
				u.farAny = Catalog.anyFarNote(c.view);
				u.farAnyFor = c.view;
			}
			farRoom = u.farAny;
		}
		// (the settings made good with the wheel open: the room stays until the line has faded out)
		farRoom = farRoom || u.plate.note != null;
		float farStep = LINE * sl + m.l(3f);
		// (where the text's column is too narrow for it on one line and the facts run on below the picture, the line is set
		// across the plate's foot, under the picture too: one line where the column would take two. Only the smallest GUI is
		// so narrow)
		int longest = Catalog.FAR_LONGEST.ordinal();
		float factsH = row1 + m.l(8f) + nrows * statH + (nrows - 1f) * m.l(8f);
		boolean farAcross = art && fit.farAcross.get(longest).size() < fit.far.get(longest).size() && factsH + FAR_GAP * m.u() >= m.l(72f + 3f);
		List<List<String>> farFit = farAcross ? fit.farAcross : fit.far;
		float farX = farAcross ? x0 + pad : tx;
		// (the port's notes with it: the room is the most lines any laser's take, so the plate keeps its height from laser to
		// laser as before; none of them on Horizon's plate)
		float noteW = farAcross ? pw - 2f * pad : tw;
		int portLines = noteRoom(c, noteW, sl);
		farRoom = farRoom || portLines > 0;
		int roomLines = !farRoom ? 0 : Math.max(Math.max(farFit.get(longest).size(), portLines), u.plate.note == null ? 0 : wrapNote(u.plate.note, noteW, sl).size());
		float farH = farRoom ? m.l(FAR_GAP) + farLines(roomLines, farStep) : 0f;
		// (a fifth fact, how often it has been fired, where it fits without making the plate taller: a fifth column in the
		// one row, or a third beside the two; never in one column)
		String fired = c.fired(si) == 0 ? "never" : String.valueOf(c.fired(si));
		float body = row1 + tagH + m.l(8f) + nrows * statH + (nrows - 1f) * m.l(8f) + farH;
		float ph = Math.max(body + 2f * pad, art ? m.l(96f) : 0f);
		float y0 = m.bottom() - m.l(10f) - ph;
		Rect plateR = rect(x0, y0, pw, ph);
		u.plateRect = plateR; // [warn] (the warning card opens out of it)
		// (the tallest it has stood on this GUI: the wheel moves out of its way once and stays)
		u.plateY = m.equals(u.plateYMap) ? Math.min(u.plateY, y0) : y0;
		u.plateYMap = m;
		p.rounded(plateR, m.l(5f), argb(INK_A * o, INK), edge(m.l(1f), 0.08f * o));
		p.solid(box(plateR));
		if (open) {
			hits.add(new HitAt(box(plateR), H_PLATE));
		}
		Back inner = box(rect(x0 + m.l(4f), y0 + m.l(4f), pw - m.l(8f), ph - m.l(8f)));
		// the picture, crossfading
		if (art) {
			Rect ar = rect(x0 + pad, y0 + pad, m.l(128f), m.l(72f));
			p.rounded(ar, m.l(3f), argb(o, 0x000000), null);
			for (int slot = 0; slot < 2; slot++) {
				int i = u.plate.art[slot];
				float a = u.plate.artA[slot];
				if (i >= 0 && a > 0f) {
					int lc = lasers().get(i).rgb();
					p.rounded(ar, m.l(3f), argb(0.22f * a * o, lc), null);
					p.image(artName(lasers().get(i).key()), ar, argb(a * o, 0xFFFFFF), m.l(3f));
					// (its effects still being built: its picture veiled, the loading ring turning over it)
					float lo = i == c.loaded ? u.loadO * a * o : 0f;
					if (lo > 0.01f) {
						p.rounded(ar, m.l(3f), argb(0.6f * lo, 0x000000), null);
						Overlay.ringSign(p, ar.x() + ar.w() / 2f, ar.y() + ar.h() / 2f, m.l(13f), Math.max(m.l(2f), 1f), u.now, lc, lo);
					}
				}
			}
			p.rounded(ar, m.l(3f), 0, edge(m.l(1f), 0.16f * o));
			p.solid(box(ar));
		}
		// the name, sliding in as the laser changes; the old one sliding out
		float ny = y0 + pad + (row1 - LINE * ns) / 2f;
		float t = Geo.clamp((u.now - u.plate.nameT) / 0.35f, 0f, 1f);
		float k = soft(t);
		float fadeIn = Geo.clamp((u.now - u.plate.nameT) / 0.2f, 0f, 1f);
		if (u.plate.old >= 0 && u.plate.old != shown && fadeIn < 1f) {
			String ot = lasers().get(u.plate.old).title();
			float s = p.width(ot, ns) > tw ? Geo.fit(p.fonts, m, ot, tw, ns).size() : ns;
			p.label(ot, tx, ny - m.l(8f) * k, s, argb((1f - fadeIn) * o, 0xFFFFFF), LEFT, inner);
		}
		p.label(l.title(), tx, ny + m.l(8f) * (1f - k), ns, argb(fadeIn * o, 0xFFFFFF), LEFT, inner);
		// (a click on a laser this game can't play lights its note for a moment)
		int tagCol = unavailable(lasers().get(si).key()) != null ? mix(0xFF000000 | WARN, 0xFFFFFFFF, u.nudge) & 0xFFFFFF : 0xD5D9E0;
		float so = u.plate.statsO * o;
		if (!tag.isEmpty()) {
			if (tagBelow) {
				for (int q = 0; q < tagLines.size(); q++) {
					p.label(tagLines.get(q), tx, y0 + pad + row1 + q * (LINE * ts + m.l(3f)), ts, argb(so, tagCol), LEFT, inner);
				}
			} else {
				p.label(tag, x0 + pw - m.l(22f), y0 + pad + (row1 - LINE * ts) / 2f, ts, argb(so, tagCol), RIGHT, inner);
			}
		}
		float sy = y0 + pad + row1 + tagH + m.l(8f);
		float[] wide = fit.wide;
		float colW0 = colW(0, perRow, cols, wide, tw);
		float firedX = Float.NaN;
		int firedRy = 0;
		if (perRow == 4 && fit.firedRow) {
			float sx = 0f;
			for (float w : cols) {
				sx += w + gap;
			}
			firedX = tx + sx;
		} else if (perRow == 2 && colW0 + wide[3] + 2f * gap + firedW <= tw) {
			// (in the two columns' lower row, set to the plate's right as the tag over it is: past RANGE, the shortest)
			firedX = tx + tw;
			firedRy = 1;
		}
		if (!Float.isNaN(firedX)) {
			float yy = sy + firedRy * (statH + m.l(8f));
			int al = perRow == 2 ? RIGHT : LEFT;
			p.label("FIRED", firedX, yy, sl, argb(so, 0x9AA2B0), al, inner);
			p.label(fired, firedX, yy + LINE * sl + m.l(3f), sv, argb(so, 0xF0F2F5), al, inner);
		}
		for (int q = 0; q < 4; q++) {
			float cx;
			int ry;
			if (perRow == 4) {
				float sx = 0f;
				for (int v = 0; v < q; v++) {
					sx += cols[v] + gap;
				}
				cx = tx + sx;
				ry = 0;
			} else if (perRow == 2) {
				cx = tx + (q % 2 == 1 ? colW0 + gap : 0f);
				ry = q / 2;
			} else {
				cx = tx;
				ry = q;
			}
			float yy = sy + ry * (statH + m.l(8f));
			p.label(stats[q][0], cx, yy, sl, argb(so, 0x9AA2B0), LEFT, inner);
			String value = stats[q][1];
			float vs = sv;
			float cw = colW(q, perRow, cols, wide, tw);
			if (p.width(value, sv) > Math.max(cw, Math.min(tw, cw)) && perRow == 1) {
				Geo.Fit f = Geo.fit(p.fonts, m, value, tw, sv);
				value = f.lines().get(0);
				vs = f.size();
			}
			p.label(value, cx, yy + LINE * sl + m.l(3f), vs, argb(so, 0xF0F2F5), LEFT, inner);
		}
		// what the player's view settings won't show of it, in amber: set on the plate's foot, level with the picture's
		if (farRoom && u.plate.note != null) {
			List<String> lines = wrapNote(u.plate.note, noteW, sl);
			float fy = y0 + ph - pad - farLines(lines.size(), farStep);
			int noteCol = WARN;
			for (int q = 0; q < lines.size(); q++) {
				p.label(lines.get(q), farX, fy + q * farStep, sl, argb(so, noteCol), LEFT, inner);
			}
		}
	}

	/** The plate's notes wrapped, at most this many lines (Horizon's own line may take Geo.WRAP_LINES). */
	public static final int NOTE_LINES = 2;

	/** Between two notes on the plate's line. */
	public static final String NOTE_GAP = " \u00b7 ";

	private final HashMap<String, List<String>> wrapped = new HashMap<>();

	private Map wrappedMap;

	/**
	 * A note wrapped at `w` (kept, per GUI): Horizon's line as Geo.wrap sets it; the port's notes whole where they fit, each line
	 * ending at a note's end, a note wider than the line wrapped at its spaces.
	 */
	List<String> wrapNote(String note, float w, float size) {
		if (!u.map.equals(wrappedMap) || wrapped.size() > 2000) {
			wrapped.clear();
			wrappedMap = u.map;
		}
		return wrapped.computeIfAbsent(note + "|" + Float.floatToIntBits(w) + "|" + Float.floatToIntBits(size), k -> {
			if (!note.contains(NOTE_GAP)) {
				return Geo.wrap(u.fonts, note, w, size);
			}
			List<String> lines = new ArrayList<>();
			String cur = "";
			for (String said : note.split(java.util.regex.Pattern.quote(NOTE_GAP))) {
				String more = cur.isEmpty() ? said : cur + NOTE_GAP + said;
				if (u.fonts.width(more, size) <= w) {
					cur = more;
					continue;
				}
				if (!cur.isEmpty()) {
					lines.add(cur);
				}
				if (u.fonts.width(said, size) <= w) {
					cur = said;
				} else {
					List<String> part = Geo.wrap(u.fonts, said, w, size);
					lines.addAll(part.subList(0, part.size() - 1));
					cur = part.get(part.size() - 1);
				}
			}
			if (!cur.isEmpty()) {
				lines.add(cur);
			}
			return lines;
		});
	}

	/** Whether a note set at `w` takes at most NOTE_LINES lines, each within it. */
	private boolean fitsNote(String note, float w, float size) {
		List<String> lines = wrapNote(note, w, size);
		if (lines.size() > NOTE_LINES) {
			return false;
		}
		for (String l : lines) {
			if (u.fonts.width(l, size) > w + 0.01f) {
				return false;
			}
		}
		return true;
	}

	/** The plate's text column's width on this GUI (as `plate` lays it out). */
	private float plateTextWidth() {
		Map m = u.map;
		float pw = Math.min(m.l(700f), m.w() - m.l(20f));
		boolean art = m.u() * m.scale() >= 0.45f;
		return pw - (art ? m.l(156f) : m.l(22f)) - m.l(22f);
	}

	String plateNote(Ctx c, int i) {
		Catalog.Far far = plateFar(c, i);
		if (c.pc == null && !c.notes) {
			return far == null ? null : far.label();
		}
		List<String> said = PcFit.notes(c, lasers().get(i).key(), far);
		if (said.isEmpty()) {
			return null;
		}
		// (the most important first, then each that still fits the plate's two lines at its text column's width)
		float w = plateTextWidth(), size = u.map.size(Font.STAT_LABEL);
		String note = said.get(0);
		for (int k = 1; k < said.size(); k++) {
			String more = note + NOTE_GAP + said.get(k);
			if (fitsNote(more, w, size)) {
				note = more;
			}
		}
		return note;
	}

	/** The most lines any laser's notes take at `w` (0: none has one, or the port's notes are off: Horizon's plate). */
	private int noteRoom(Ctx c, float w, float size) {
		if (c.pc == null && !c.notes) {
			return 0;
		}
		int most = 0;
		for (int i = 0; i < lasers().size(); i++) {
			String n = plateNote(c, i);
			if (n != null) {
				most = Math.max(most, wrapNote(n, w, size).size());
			}
		}
		return most;
	}

	private float farLines(int n, float farStep) {
		return n == 0 ? 0f : n * farStep - u.map.l(3f);
	}

	private static float colW(int k, int perRow, float[] cols, float[] wide, float tw) {
		return perRow == 4 ? cols[k] : perRow == 2 ? Math.max(wide[k % 2], wide[k % 2 + 2]) : tw;
	}
}
