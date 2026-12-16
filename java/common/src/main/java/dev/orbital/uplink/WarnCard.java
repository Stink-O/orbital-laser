package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.fade;
import static dev.orbital.uplink.Geo.mix;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.Shape.Stroke;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * [warn] The warning card (the port's own: Horizon has none): the laser's plate opened out into a panel as the settings page
 * opens out of the hub, saying what to expect ({@link Warn}: this PC may struggle, or a laser held back for safety), with DON'T
 * ASK AGAIN FOR THIS LASER, BACK and LOAD ANYWAY; the control the keyboard is on outlined in the sky's colour. Its state and
 * keys are UplinkState's ({@code warn}, {@code card}, {@code warnKey}, {@code warnMove}, {@code warnPress}). Called by
 * {@link Uplink#paint} while the page is the warning card.
 */
final class WarnCard {
	private final Uplink u;

	WarnCard(Uplink u) {
		this.u = u;
	}

	/**
	 * [warn] The warning card: the laser's plate opened out into a panel, as the settings page opens out of the hub (the same
	 * motion: its backing grows from the plate's shape into the panel, round as the plate at first and squaring off as it comes to
	 * rest, then its rows come in one after another; going back they go first and it draws back into the plate). It says what to
	 * expect, offers DON'T ASK AGAIN FOR THIS LASER, BACK and LOAD ANYWAY; the keyboard's control outlined in the sky's colour.
	 */
	void warnPage(Pen p, Hit hover, List<HitAt> hits) {
		Map m = u.map;
		Warn w = u.card;
		if (w == null || u.warn < 0) {
			return;
		}
		float g = Geo.clamp(u.sheetO, 0f, 1f);
		float o = Geo.clamp(u.rowsO, 0f, 1f);
		float s = m.size(Font.SHEET), ts = m.size(Font.SHEET_TITLE), ss = m.size(Font.STAT_LABEL);
		float padx = m.l(13f), pady = m.l(8f);
		int headCol = w.kind() == Warn.Kind.DANGER ? OFF : WARN;
		String title = lasers().get(u.warn).title();
		float bh = LINE * s + 2f * pady;
		float backW = p.width(Warn.BACK, s) + 2f * padx, loadW = w.canLoad() ? p.width(Warn.LOAD_ANYWAY, s) + 2f * padx : 0f;
		float askW = w.askable() ? p.width(Warn.DONT_ASK, s) + m.l(16f) + u.controls.segW(p, SettingsPage.ON_OFF, s, padx) : 0f;
		float need = Math.max(Math.max(p.width(title, ts), p.width(w.head(), s)), Math.max(askW, backW + m.l(10f) + loadW)) + m.l(56f);
		float sw = Math.min(Math.max(m.l(460f), need), m.w() - m.l(16f));
		float inner = sw - m.l(56f);
		float tsz = p.width(title, ts) > inner ? Geo.fit(p.fonts, m, title, inner, ts).size() : ts;
		List<String> head = u.laserPlate.wrapNote(w.head(), inner, s);
		List<String> detail = Geo.wrap(p.fonts, w.detail(), inner, ss);
		List<String> about = w.about() == null ? List.of() : u.laserPlate.wrapNote(w.about(), inner, ss);
		float hs = LINE * s + m.l(3f), ds = LINE * ss + m.l(3f);
		float titleH = LINE * ts;
		float headH = head.size() * hs - m.l(3f);
		float textH = (detail.size() + about.size()) * ds - m.l(3f) + (about.isEmpty() ? 0f : m.l(4f));
		float rowH = w.askable() ? Math.max(m.l(46f), LINE * s + 2f * pady + m.l(14f)) : 0f;
		float sh = m.l(22f) + titleH + m.l(8f) + headH + m.l(10f) + textH + m.l(16f) + rowH + (w.askable() ? m.l(10f) : 0f) + bh + m.l(22f);
		float x0 = -sw / 2f;
		float y0 = Math.min(Math.max(m.centreY() - sh / 2f, m.top() + m.l(8f)), m.bottom() - sh - m.l(8f));
		Rect panel = rect(x0, y0, sw, sh);
		// the backing: the plate opening out into the panel (round as the plate while it opens, squaring off only as it comes to rest)
		Rect from = u.plateRect != null ? u.plateRect : rect(-m.l(60f), u.wheel()[1] - m.l(60f), m.l(120f), m.l(120f));
		float r0 = u.plateRect != null ? m.l(5f) : m.l(60f);
		Rect nowR = rect(Controls.lerp(from.x(), x0, g), Controls.lerp(from.y(), y0, g), Controls.lerp(from.w(), sw, g), Controls.lerp(from.h(), sh, g));
		float rad = Math.max(r0 + (m.l(6f) - r0) * g * g * g, 0f);
		float core = Geo.clamp(u.coreO, 0f, 1f);
		int line = mix(argb(0.08f, 0xFFFFFF), argb(0.4f, headCol), g);
		p.rounded(nowR, rad, argb(Controls.lerp(INK_A, 0.94f, g) * core, INK), new Stroke(m.l(1f), fade(line, core), 0f, 0f));
		p.solid(box(nowR));
		u.sheetRect = nowR;
		if (o < 0.004f) {
			return;
		}
		boolean live = u.sheet && o > 0.5f && !u.isGoing();
		if (live) {
			hits.add(new HitAt(box(panel), H_SHEET));
			// (the cursor on a control puts the keyboard on it too)
			if (hover instanceof Hit.WarnAsk) {
				u.warnKey = WK_ASK;
			} else if (hover instanceof Hit.Back) {
				u.warnKey = WK_BACK;
			} else if (hover instanceof Hit.WarnLoad) {
				u.warnKey = WK_LOAD;
			}
		}
		boolean opening = u.sheet;
		float since = u.now - u.sheetT;
		float lx = x0 + m.l(28f), rx = x0 + sw - m.l(28f);
		Back bk = box(panel);
		float y = y0 + m.l(22f);
		float ro = Controls.stagger(opening, since, 0);
		p.label(title, lx, y + m.l(6f) * (1f - ro) + (titleH - LINE * tsz) / 2f, tsz, argb(o * ro, 0xFFFFFF), LEFT, bk);
		y += titleH + m.l(8f);
		ro = Controls.stagger(opening, since, 1);
		for (int q = 0; q < head.size(); q++) {
			p.label(head.get(q), lx, y + m.l(6f) * (1f - ro) + q * hs, s, argb(o * ro, headCol), LEFT, bk);
		}
		y += headH + m.l(10f);
		ro = Controls.stagger(opening, since, 2);
		for (int q = 0; q < detail.size(); q++) {
			p.label(detail.get(q), lx, y + m.l(6f) * (1f - ro) + q * ds, ss, argb(o * ro, 0xD5D9E0), LEFT, bk);
		}
		float ay = y + detail.size() * ds + m.l(4f);
		for (int q = 0; q < about.size(); q++) {
			p.label(about.get(q), lx, ay + m.l(6f) * (1f - ro) + q * ds, ss, argb(o * ro, 0x9AA2B0), LEFT, bk);
		}
		y += textH + m.l(16f);
		if (w.askable()) {
			// DON'T ASK AGAIN FOR THIS LASER, a row as the settings page's
			ro = Controls.stagger(opening, since, 3);
			float ao = o * ro;
			float yy = y + m.l(10f) * (1f - ro);
			Rect row = rect(lx, yy, rx - lx, rowH);
			p.line(new float[] {lx, yy, rx, yy}, m.l(1f), argb(0.1f * ao, 0xFFFFFF), false);
			p.line(new float[] {lx, yy + rowH, rx, yy + rowH}, m.l(1f), argb(0.1f * ao, 0xFFFFFF), false);
			float midY = yy + rowH / 2f;
			p.label(Warn.DONT_ASK, lx, midY - LINE * s / 2f, s, argb(ao, 0xE6E9EF), LEFT, box(row));
			float segw = u.controls.segW(p, SettingsPage.ON_OFF, s, padx);
			float x = rx - segw + m.l(2f);
			if (u.warnKey == WK_ASK) {
				float t = m.l(4f);
				p.rounded(rect(x - t, midY - bh / 2f - t, segw - m.l(4f) + 2f * t, bh + 2f * t), m.l(5f), 0, stroke(m.l(1f), argb(0.7f * ao, SKY)));
			}
			IntUnaryOperator tf = k -> k == 0 ? ON : OFF;
			u.controls.seg(p, hits, x, midY - bh / 2f, bh, s, padx, pady, 106, SettingsPage.ON_OFF, u.noAsk ? 0 : 1, tf, k -> new Hit.WarnAsk(k == 0), ao, hover, live);
			y += rowH + m.l(10f);
		}
		// BACK and LOAD ANYWAY, at the foot on the right
		ro = Controls.stagger(opening, since, w.askable() ? 4 : 3);
		float ao = o * ro;
		float by = y + m.l(10f) * (1f - ro);
		float x = rx;
		if (w.canLoad()) {
			Rect load = rect(x - loadW, by, loadW, bh);
			u.controls.sheetButton(p, load, Warn.LOAD_ANYWAY, H_WARN_LOAD, ao, s, padx, pady, hover, hits, live, u.warnKey == WK_LOAD);
			x = load.x() - m.l(10f);
		}
		u.controls.sheetButton(p, rect(x - backW, by, backW, bh), Warn.BACK, H_BACK, ao, s, padx, pady, hover, hits, live, u.warnKey == WK_BACK);
	}
}
