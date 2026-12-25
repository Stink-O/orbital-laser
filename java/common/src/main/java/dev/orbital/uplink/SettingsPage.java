package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.TAU;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.fade;
import static dev.orbital.uplink.Geo.mix;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.Shape.RIGHT;
import static dev.orbital.uplink.Uplink.*;

import dev.orbital.Laser;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * The settings page (draw.rs's `sheet_page`): the hub opened out into a panel (its backing grows from the hub's circle, round at
 * first and squaring off as it comes to rest), then its rows in one after another: TERRAIN DAMAGE, QUALITY, SHOW LOADED LASER,
 * FLY SPEED (a bar and a typed field; not on the port's own wheel, which has it on its main view: Ctx.flyOnWheel), SEED (a field
 * and LOCKED/RANDOM); and the port's own THIS PC (the PC test's score, the
 * QUALITY recommended, APPLY, TEST MY PC), SLOW-PC WARNINGS (ASK AGAIN), FAR LAND (without Distant Horizons or Voxy: a coarse land
 * past the render distance under strikes) and FOLD SMOOTHING (the Fold's early grid: AUTO, ON, OFF). On the port's own page (in
 * sections) SHOW LOADED LASER is called HUD PANEL: what it shows or hides is the panel over the hotbar (the loaded laser's name,
 * TERRAIN DAMAGE, the wheel's key), as `/orbital hud` and the kept `hud=` call it. What a click
 * on each does is UplinkState.click's (Hit to Act); the client applies the Act (client/wheel/WheelChoices). Called by
 * {@link Uplink#paint} while the page is open and not the warning card.
 */
final class SettingsPage {
	private final Uplink u;

	SettingsPage(Uplink u) {
		this.u = u;
	}

	static final String[] ON_OFF = {"ON", "OFF"}, LOCKED_RANDOM = {"LOCKED", "RANDOM"};
	/** [auto] The port's page's section headings (the owner's layout A), and what FAR LAND's row says under its name there. */
	static final String[] SECTIONS = {"STRIKES", "GRAPHICS", "THIS PC", "YOU"};
	static final String FAR_UNDER = "ALWAYS: ALL THE TIME. NEEDS NO DISTANT HORIZONS";

	/** A label with its letters spaced out (a seventh of its size between them), as the page's section headings: one label a letter. */
	private static void spaced(Pen p, String t, float x, float y, float size, int col, Geo.Back back) {
		float gap = size / 7f * LINE;
		for (int i = 0; i < t.length(); i++) {
			String ch = t.substring(i, i + 1);
			if (!ch.equals(" ")) {
				p.label(ch, x, y, size, col, LEFT, back);
			}
			x += p.width(ch, size) + gap;
		}
	}

	/** The port's page's name for Horizon's SHOW LOADED LASER row (the owner 2026-12-06: that wording didn't make sense). */
	public static final String HUD_PANEL = "HUD PANEL";

	/** [auto] The FOLD SMOOTHING row's choices (Ctx.foldEarly). */
	static final String[] AUTO_ON_OFF = {"AUTO", "ON", "OFF"};

	/** The port's own SEASONAL EVENTS row, ON or OFF (Ctx.seasonal). */
	static final String SEASONAL = "SEASONAL EVENTS";

	/** The port's own FAR LAND row's choices (Ctx.farLand): under strikes only (the default), all the time, none. */
	static final String[] FAR_LAND = {"STRIKES", "ALWAYS", "OFF"};

	/**
	 * The settings page: terrain damage, quality, the loaded laser's mark while playing, the flying speed, the seed. It is the
	 * hub opened out: its backing grows from the hub's circle into the page's panel, and only once that is whole do its rows
	 * come in, one after another; going back they go first and it draws back into the hub.
	 */
	void sheetPage(Pen p, Ctx c, Hit hover, List<HitAt> hits) {
		Map m = u.map;
		float g = Geo.clamp(u.sheetO, 0f, 1f);
		float o = Geo.clamp(u.rowsO, 0f, 1f);
		float s = m.size(Font.SHEET);
		float ts = m.size(Font.SHEET_TITLE);
		float bs = m.size(Font.CORNER);
		float padx = m.l(13f), pady = m.l(8f);
		String seedText = u.typing != null && u.seedTyping ? u.typing + "_" : c.seed < 0 ? "-" : String.valueOf(c.seed);
		String flyText = u.typing != null && !u.seedTyping ? u.typing + "_" : Wheel.speedLabel(c.fly);
		float barW = m.l(210f);
		// (Horizon's page, as the golden frames have it: the port's own two rows, THIS PC and SLOW-PC WARNINGS, after QUALITY, while this PC is known to the wheel: c.pc)
		boolean pcRows = c.pc != null;
		int[] ids = pcRows ? new int[] {0, 1, 5, 6, 2, 3, 4} : new int[] {0, 1, 2, 3, 4};
		// (the port's own FAR LAND row, after QUALITY, while no far-terrain mod draws the far land: c.farLand)
		if (c.farLand >= 0) {
			int[] w = new int[ids.length + 1];
			for (int i = 0, j = 0; i < ids.length; i++) {
				w[j++] = ids[i];
				if (ids[i] == 1) {
					w[j++] = 8;
				}
			}
			ids = w;
		}
		// [auto] (the port's own FOLD SMOOTHING row, after FAR LAND (else QUALITY), while the wheel is told it: c.foldEarly)
		if (c.foldEarly >= 0) {
			int after = c.farLand >= 0 ? 8 : 1;
			int[] w = new int[ids.length + 1];
			for (int i = 0, j = 0; i < ids.length; i++) {
				w[j++] = ids[i];
				if (ids[i] == after) {
					w[j++] = 9;
				}
			}
			ids = w;
		}
		// [auto] (the port's own page, with its own rows (c.foldEarly set): the same rows grouped under four headings, the owner's layout A
		// (2026-12-06): STRIKES (TERRAIN DAMAGE, SEED), GRAPHICS (QUALITY, FOLD SMOOTHING, FAR LAND), THIS PC (its test, SLOW-PC WARNINGS),
		// YOU (FLY SPEED, HUD PANEL); a heading only with a row under it. (Id 7 was the ORBITAL OVERRIDE row, gone 2026-12-06: the
		// Override is always the spark gap.) A heading is -1 - its index in SECTIONS.)
		boolean sections = c.foldEarly >= 0;
		int nheads = 0;
		if (sections) {
			List<Integer> e = new ArrayList<>();
			e.add(-1);
			e.add(0);
			e.add(4);
			if (c.seasonal >= 0) {
				e.add(10);
			}
			e.add(-2);
			e.add(1);
			e.add(9);
			if (c.farLand >= 0) {
				e.add(8);
			}
			if (pcRows) {
				e.add(-3);
				e.add(5);
				e.add(6);
			}
			e.add(-4);
			e.add(3);
			e.add(2);
			ids = e.stream().mapToInt(Integer::intValue).toArray();
			for (int k : ids) {
				nheads += k < 0 ? 1 : 0;
			}
		}
		// (the port's own: FLY SPEED on the wheel's main view instead, the owner 2026-12-08: c.flyOnWheel)
		if (c.flyOnWheel) {
			ids = java.util.Arrays.stream(ids).filter(k -> k != 3).toArray();
		}
		String[] labels = {"TERRAIN DAMAGE", "QUALITY", sections ? HUD_PANEL : "SHOW LOADED LASER", "FLY SPEED", "SEED", sections ? "TEST" : "THIS PC", WARNINGS, "", "FAR LAND", "FOLD SMOOTHING", SEASONAL};
		float[] widths = {u.controls.segW(p, ON_OFF, s, padx), u.controls.segW(p, QUALITY, s, padx), u.controls.segW(p, ON_OFF, s, padx), barW + m.l(12f) + u.controls.boxW(p, flyText, s),
				u.controls.boxW(p, seedText, s) + m.l(12f) + u.controls.segW(p, LOCKED_RANDOM, s, padx), pcRows ? pcRowW(p, s, padx) : 0f, p.width(ASK_AGAIN, s) + 2f * padx, 0f,
				u.controls.segW(p, FAR_LAND, s, padx), u.controls.segW(p, AUTO_ON_OFF, s, padx), u.controls.segW(p, ON_OFF, s, padx)};
		float need = 0f;
		for (int k : ids) {
			if (k >= 0) {
				need = Math.max(need, p.width(labels[k], s) + m.l(16f) + widths[k]);
			}
		}
		need += m.l(56f);
		float sw = Math.max(m.l(520f), need);
		float cx = 0f, wy = m.centreY();
		// (the hub it opens out of stands where the wheel is now)
		float hy = u.wheel()[1];
		float rowH = Math.max(m.l(54f), LINE * s + 2f * pady + m.l(14f));
		float headH = Math.max(LINE * ts, LINE * bs + m.l(14f));
		int nrows = ids.length - nheads;
		// (a section's heading: the plate's small labels' size, spaced out, with a little room over it)
		float hs = m.size(Font.STAT_LABEL);
		float secH = LINE * hs + m.l(12f);
		if (nrows > 5) {
			// (seven rows or more: as tall as the screen allows, never shorter than a control and its row's two lines; the headings
			// take their room first)
			float least = Math.max(LINE * s + 2f * pady + m.l(6f), LINE * s + LINE * hs + m.l(10f));
			float room = m.h() - m.l(16f) - (m.l(22f) + headH + m.l(28f)) - nheads * secH;
			rowH = Math.max(least, Math.min(rowH, room / nrows));
		}
		float sh = m.l(22f) + headH + m.l(14f) + nrows * rowH + nheads * secH + m.l(14f);
		// (Horizon's page hangs a fixed way over the wheel's middle; the port's sectioned page, taller, stands in the screen's middle:
		// since 2026-12-06; before, it sat on the bottom edge at 1920x1006)
		float y0 = sections ? Math.min(Math.max((m.top() + m.bottom()) / 2f - sh / 2f, m.top() + m.l(8f)), m.bottom() - sh - m.l(8f))
				: Math.min(Math.max(wy - m.l(204f), m.top() + m.l(8f)), m.bottom() - sh - m.l(8f));
		float x0 = cx - sw / 2f;
		Rect panel = rect(x0, y0, sw, sh);
		// the backing: the hub's circle opening out into the panel
		float hr = u.h.x * u.coreS + m.l(5f);
		Rect nowR = rect(Controls.lerp(cx - hr, x0, g), Controls.lerp(hy - hr, y0, g), Controls.lerp(2f * hr, sw, g), Controls.lerp(2f * hr, sh, g));
		// (round as the hub while it opens, squaring off only as it comes to rest)
		float least = Math.min(nowR.w(), nowR.h());
		float rad = Math.max(least / 2f + (m.l(6f) - least / 2f) * g * g * g, 0f);
		float core = Geo.clamp(u.coreO, 0f, 1f);
		float backA = Controls.lerp(1f, 0.94f, g) * core;
		p.rounded(nowR, rad, argb(backA, g < 0.5f ? DISC : INK), edge(m.l(1f), 0.08f * g * core));
		p.solid(box(nowR));
		u.sheetRect = nowR;
		if (o < 0.004f) {
			return;
		}
		boolean live = u.sheet && o > 0.5f;
		if (live) {
			hits.add(new HitAt(box(panel), H_SHEET));
		}
		// the rows in one after another as the page is whole; out together as it goes back
		boolean opening = u.sheet;
		float since = u.now - u.sheetT;
		float lx = x0 + m.l(28f), rx = x0 + sw - m.l(28f);
		float ty = y0 + m.l(22f);
		float ho = o * Controls.stagger(opening, since, 0);
		p.label("SETTINGS", lx, ty + (headH - LINE * ts) / 2f, ts, argb(ho, 0xFFFFFF), LEFT, box(panel));
		float bw = p.width("BACK", bs) + m.l(24f);
		Rect back = rect(rx - bw, ty + (headH - (LINE * bs + m.l(14f))) / 2f, bw, LINE * bs + m.l(14f));
		float[] f = u.fx(H_BACK, hover, false);
		p.rounded(back, m.l(4f), argb((0.1f + 0.1f * f[0] + 0.18f * f[1]) * ho, 0xFFFFFF), edge(m.l(1f), (0.16f + 0.2f * f[0]) * ho));
		p.label("BACK", back.x() + m.l(12f), back.y() + m.l(7f), bs, fade(mix(0xFFD6DAE2, 0xFFFFFFFF, f[0]), ho), LEFT, box(back));
		if (live) {
			hits.add(new HitAt(box(back), H_BACK));
		}
		int quality = c.lite ? 2 : c.fast ? 1 : 0;
		float y = ty + headH + m.l(14f);
		IntUnaryOperator tf = k -> k == 0 ? ON : OFF;
		IntUnaryOperator pale = k -> 0xE9ECF1;
		for (int ri = 0; ri < ids.length; ri++) {
			int id = ids[ri];
			float ro = Controls.stagger(opening, since, ri + 1);
			float ao = o * ro;
			float yy = y + m.l(10f) * (1f - ro);
			if (id < 0) {
				// a section's heading (not a control): dim and spaced out, as the plate's stat labels, its foot just over the row's line
				spaced(p, SECTIONS[-1 - id], lx, yy + secH - LINE * hs - m.l(4f), hs, argb(ao, 0x6F7887), box(panel));
				y += secH;
				continue;
			}
			Rect row = rect(lx, yy, rx - lx, rowH);
			p.line(new float[] {lx, yy, rx, yy}, m.l(1f), argb(0.1f * ao, 0xFFFFFF), false);
			float midY = yy + rowH / 2f;
			// (FLY SPEED greyed out and dead when the server keeps it for ops: c.flyOk)
			boolean dead = id == 3 && !c.flyOk;
			// (the port's rows say a little more under their name: the card and its score, and the lasers not warned of)
			String under = id == 5 ? pcUnder(c) : id == 6 ? warningsUnder(c) : id == 8 && sections ? FAR_UNDER : null;
			if (under != null) {
				float ss = m.size(Font.STAT_LABEL);
				float lh = LINE * s + m.l(3f) + LINE * ss;
				float top = midY - lh / 2f;
				p.label(labels[id], lx, top, s, argb(ao, 0xE6E9EF), LEFT, box(row));
				float room = rx - (id == 5 ? pcRowUsed(p, c, s, padx) : widths[id]) - m.l(16f) - lx;
				p.label(clip(p, under, room, ss), lx, top + LINE * s + m.l(3f), ss, argb(ao, 0x9AA2B0), LEFT, box(row));
			} else {
				p.label(labels[id], lx, midY - LINE * s / 2f, s, argb(dead ? 0.35f * ao : ao, 0xE6E9EF), LEFT, box(row));
			}
			float bh = LINE * s + 2f * pady;
			float by = midY - bh / 2f;
			float x = rx - widths[id] + m.l(2f);
			switch (id) {
				case 0 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 100, ON_OFF, c.terrain ? 0 : 1, tf, k -> new Hit.SheetTerrain(k == 0), ao, hover, live);
				case 1 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 101, QUALITY, Math.min(quality, QUALITY.length - 1), pale, Hit.SheetQuality::new, ao, hover, live);
				case 2 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 102, ON_OFF, c.panel ? 0 : 1, tf, k -> new Hit.SheetPanel(k == 0), ao, hover, live);
				case 3 -> {
					// the bar (1x to 40x; a click along it, or dragged), and the box a speed is typed in (greyed, without hits, when
					// the player may not set it)
					float flyAo = c.flyOk ? ao : 0.35f * ao;
					boolean flyLive = live && c.flyOk;
					u.controls.flyBar(p, c, hits, x, midY, barW, flyAo, hover, flyLive);
					float fw = u.controls.boxW(p, flyText, s);
					Rect b = rect(rx - fw, by, fw, bh);
					u.controls.field(p, b, H_FLYFIELD, flyText, u.typing != null && !u.seedTyping, SKY, s, pady, flyAo, hover, hits, flyLive);
				}
				case 5 -> pcRow(p, c, hits, rx, by, bh, s, padx, pady, ao, hover, live);
				case 6 -> {
					// [warn] ASK AGAIN: every laser's warning card back (greyed, and dead, while none is off)
					boolean any = !c.noWarn.isEmpty();
					u.controls.sheetButton(p, rect(rx - widths[6], by, widths[6], bh), ASK_AGAIN, H_ASK_AGAIN, any ? ao : 0.4f * ao, s, padx, pady, hover, hits, live && any, false);
				}
				case 8 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 107, FAR_LAND, Math.min(c.farLand, 2), k -> k == 2 ? OFF : ON, Hit.SheetFarLand::new, ao, hover, live);
				case 9 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 108, AUTO_ON_OFF, Math.min(c.foldEarly, 2), k -> k == 0 ? 0xE9ECF1 : tf.applyAsInt(k - 1),
						Hit.SheetFoldEarly::new, ao, hover, live); // [auto]
				case 10 -> u.controls.seg(p, hits, x, by, bh, s, padx, pady, 109, ON_OFF, c.seasonal > 0 ? 0 : 1, tf, k -> new Hit.SheetSeasonal(k == 0 ? 1 : 0), ao, hover, live);
				default -> {
					float fw = u.controls.boxW(p, seedText, s);
					Rect b = rect(x, by, fw, bh);
					u.controls.field(p, b, H_SEEDFIELD, seedText, u.typing != null && u.seedTyping, c.locked ? WARN : SKY, s, pady, ao, hover, hits, live);
					x += fw + m.l(12f);
					u.controls.seg(p, hits, x, by, bh, s, padx, pady, 103, LOCKED_RANDOM, c.locked ? 0 : 1, pale, k -> new Hit.SeedLock(k == 0), ao, hover, live);
				}
			}
			y += rowH;
		}
	}

	private static final String TEST = "TEST MY PC", APPLY = "APPLY";

	/** What THIS PC's row says, right of its name: the test under way, the QUALITY recommended, or the one chosen for this PC. */
	private static String pcStatus(Ctx c) {
		PcFit.Pc pc = c.pc;
		if (pc.state() == PcFit.State.TESTING) {
			return "TESTING...";
		}
		if (!pc.known()) {
			return "NOT TESTED YET";
		}
		int want = pc.recommend();
		if (pc.said() != null && want == current(c)) {
			return pc.said();
		}
		return want == current(c) ? PcFit.TIERS[want] + " RECOMMENDED" : "RECOMMENDED: " + PcFit.TIERS[want];
	}

	private static int current(Ctx c) {
		return c.lite ? PcFit.PERFORMANCE : c.fast ? PcFit.FAST : PcFit.FULL;
	}

	/** Whether THIS PC's row offers APPLY: the QUALITY recommended is not the one chosen. */
	private static boolean offersApply(Ctx c) {
		PcFit.Pc pc = c.pc;
		return pc.state() != PcFit.State.TESTING && pc.known() && pc.recommend() != current(c);
	}

	/** THIS PC's controls' width, the same whatever it says, so the page never changes its width as the test runs. */
	private float pcRowW(Pen p, float s, float padx) {
		float most = 0f;
		for (String t : new String[] {"RECOMMENDED: PERFORMANCE", "PERFORMANCE RECOMMENDED", "PERFORMANCE CHOSEN FOR THIS PC", "NOT TESTED YET"}) {
			most = Math.max(most, p.width(t, s));
		}
		float apply = p.width(APPLY, s) + 2f * padx;
		return most + u.map.l(10f) + apply + u.map.l(10f) + p.width(TEST, s) + 2f * padx;
	}

	/** THIS PC's controls' width as they stand now (what it says, APPLY, TEST MY PC). */
	private float pcRowUsed(Pen p, Ctx c, float s, float padx) {
		float w = p.width(pcStatus(c), s) + u.map.l(10f) + p.width(TEST, s) + 2f * padx;
		return offersApply(c) ? w + p.width(APPLY, s) + 2f * padx + u.map.l(10f) : w;
	}

	/** Under THIS PC: the card, its score (the reference, an RTX 4070 SUPER at 2560 x 1366, scores 100), and whether that is a guess from its name. */
	private static String pcUnder(Ctx c) {
		PcFit.Pc pc = c.pc;
		String card = pc.gpu() == null ? "UNKNOWN CARD" : pc.gpu();
		if (!pc.known()) {
			return card;
		}
		// (the score first: where the row is narrow the card's name is what is cut)
		return "SCORE " + Math.round(pc.score()) + (pc.guessed() ? " (GUESSED)" : "") + LaserPlate.NOTE_GAP + card;
	}

	/** [warn] The settings page's row of the warning cards, and its button. */
	public static final String WARNINGS = "SLOW-PC WARNINGS", ASK_AGAIN = "ASK AGAIN";

	/** [warn] Under SLOW-PC WARNINGS: that a card asks first, or the lasers it was turned off for (DON'T ASK AGAIN), by name. */
	static String warningsUnder(Ctx c) {
		List<String> off = new ArrayList<>();
		for (Laser l : lasers()) {
			if (c.noWarn.contains(l.key())) {
				off.add(l.title());
			}
		}
		if (off.isEmpty()) {
			return "ASKS FIRST WHERE THIS PC MAY STRUGGLE";
		}
		return "OFF FOR " + String.join(", ", off);
	}

	/** Text cut to a width, ending in an ellipsis where it was cut. */
	private static String clip(Pen p, String t, float w, float size) {
		if (p.width(t, size) <= w) {
			return t;
		}
		String e = "...";
		int n = t.length();
		while (n > 0 && p.width(t.substring(0, n).trim() + e, size) > w) {
			n--;
		}
		return n == 0 ? "" : t.substring(0, n).trim() + e;
	}

	/** THIS PC's controls, from the right: TEST MY PC, APPLY (while the QUALITY recommended is not the one chosen), and what it says. */
	private void pcRow(Pen p, Ctx c, List<HitAt> hits, float rx, float by, float bh, float s, float padx, float pady, float ao, Hit hover, boolean live) {
		Map m = u.map;
		boolean testing = c.pc.state() == PcFit.State.TESTING;
		float tw = p.width(TEST, s) + 2f * padx;
		Rect test = rect(rx - tw, by, tw, bh);
		u.controls.sheetButton(p, test, TEST, H_TEST, testing ? 0.4f * ao : ao, s, padx, pady, hover, hits, live && !testing, false);
		float x = test.x() - m.l(10f);
		if (offersApply(c)) {
			float aw = p.width(APPLY, s) + 2f * padx;
			Rect apply = rect(x - aw, by, aw, bh);
			u.controls.sheetButton(p, apply, APPLY, new Hit.SheetApply(c.pc.recommend()), ao, s, padx, pady, hover, hits, live, true);
			x = apply.x() - m.l(10f);
		}
		String said = pcStatus(c);
		int col = testing ? SKY : offersApply(c) ? 0xE9ECF1 : c.pc.known() ? ON : 0x9AA2B0;
		Rect at = rect(x - p.width(said, s), by + pady, p.width(said, s), LINE * s);
		p.label(said, x, by + pady, s, argb(ao, col), RIGHT, box(rect(at.x() - m.l(2f), by, at.w() + m.l(4f), bh)));
	}
}
