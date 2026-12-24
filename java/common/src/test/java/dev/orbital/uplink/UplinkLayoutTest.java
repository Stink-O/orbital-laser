package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.UplinkState.Act;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import dev.orbital.uplink.UplinkState.Row;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The Uplink's layout audit and its controls, at the GUI sizes the game gives (uplink/tests.rs): with the port's own words
 * for the view settings and QUALITY's three choices, every label on its backing, on the screen and clear of the others, the
 * wheel clear of the plate, the arrows and the corner switches; and every setting a click away.
 */
class UplinkLayoutTest {
	private static final Rect POINT = new Rect(0f, 0f, 0f, 0f);

	private static Rect at(float x, float y) {
		return new Rect(x, y, POINT.w(), POINT.h());
	}

	/** Every label on its backing, on the screen, clear of the others and of every other group's solids; no blade under a switch, an arrow or the plate. */
	private static void audit(Uplink u, String state, List<String> out) {
		auditGeometry(u, state, out);
		Map m = u.map;
		Back screen = Geo.box(new Rect(m.left(), m.top(), m.w(), m.h()));
		List<Lab> labs = u.labs;
		for (int k = 0; k < labs.size(); k++) {
			Lab l = labs.get(k);
			if (!l.back().holds(l.rect(), 0.6f)) {
				out.add(state + ": \"" + l.text() + "\" leaves its backing " + l.back() + " at " + l.rect());
			}
			if (!screen.holds(l.rect(), 0f)) {
				out.add(state + ": \"" + l.text() + "\" off the screen");
			}
			for (int q = k + 1; q < labs.size(); q++) {
				if (!Geo.apart(l.rect(), labs.get(q).rect(), 0.3f)) {
					out.add(state + ": \"" + l.text() + "\" and \"" + labs.get(q).text() + "\" overlap");
				}
			}
			for (Pen.Solid s : u.solids) {
				if (s.owner() != l.owner() && s.back().overlaps(l.rect(), 0.5f)) {
					out.add(state + ": \"" + l.text() + "\" under " + s.back());
				}
			}
		}
		for (Back.Wedge w : u.wedges) {
			for (int k = 0; k <= 8; k++) {
				float a = w.a0() + (w.a1() - w.a0()) * k / 8f;
				for (float r : new float[] {w.r0(), w.r1()}) {
					Rect p = at(w.cx() + Geo.cos(a) * r, w.cy() + Geo.sin(a) * r);
					if (!screen.holds(p, 0f)) {
						out.add(state + ": a blade off the screen");
					}
					for (Pen.Solid s : u.solids) {
						if (s.owner() >= 2 && s.owner() <= 4 && s.back().holds(p, -0.5f)) {
							out.add(state + ": a blade under " + s.back());
						}
					}
				}
			}
		}
	}

	/** The least gap between the wheel (its outer line, LOADED and the class's name on its orbit) and anything else, or the screen's edge (stage pixels). */
	private static final float CLEAR = 4f;

	private static void auditGeometry(Uplink u, String state, List<String> out) {
		Map m = u.map;
		float g = m.l(CLEAR);
		Back inner = Geo.box(new Rect(m.left() + g, m.top() + g, m.w() - 2f * g, m.h() - 2f * g));
		List<Rect> others = new ArrayList<>();
		List<String> names = new ArrayList<>();
		for (Pen.Solid s : u.solids) {
			if (s.back() instanceof Back.Box b && s.owner() >= 2 && s.owner() <= 4) {
				others.add(b.b());
				names.add(s.owner() == 2 ? "the plate" : s.owner() == 3 ? "an arrow" : "a corner switch");
			}
		}
		if (u.rim != null) {
			float cx = u.rim[0], cy = u.rim[1], r = u.rim[2];
			if (!inner.holds(new Rect(cx - r, cy - r, 2f * r, 2f * r), 0f)) {
				out.add(state + ": the wheel's outer line within " + CLEAR + " of the screen's edge");
			}
			for (int k = 0; k < others.size(); k++) {
				Rect o = others.get(k);
				float nx = Geo.clamp(cx, o.x(), o.x() + o.w()), ny = Geo.clamp(cy, o.y(), o.y() + o.h());
				if (Geo.hypot(nx - cx, ny - cy) < r + g) {
					out.add(state + ": the wheel's outer line within " + CLEAR + " of " + names.get(k));
				}
			}
		} else if (u.coreO > 0.5f && u.sheetO < 0.01f) {
			out.add(state + ": no outer line drawn");
		}
		for (Rect t : u.onOrbit) {
			if (!inner.holds(t, 0f)) {
				out.add(state + ": a plate on the orbit within " + CLEAR + " of the screen's edge");
			}
			for (int k = 0; k < others.size(); k++) {
				if (!Geo.apart(t, others.get(k), -g)) {
					out.add(state + ": a plate on the orbit within " + CLEAR + " of " + names.get(k));
				}
			}
		}
		for (int k = 0; k < others.size(); k++) {
			if (names.get(k).equals("the plate") && !inner.holds(others.get(k), 0f)) {
				out.add(state + ": the plate not wholly on the screen with room round it (" + others.get(k) + ")");
			}
		}
	}

	/** What the plate's labels say of the player's view settings: one of the two lines, whole, across the labels it was wrapped onto. */
	private static Catalog.Far farSaid(List<Lab> labs) {
		for (Catalog.Far f : Catalog.Far.values()) {
			String want = f.label();
			for (int from = 0; from < labs.size(); from++) {
				StringBuilder said = new StringBuilder();
				for (int k = from; k < labs.size(); k++) {
					if (said.length() > 0) {
						said.append(' ');
					}
					said.append(labs.get(k).text());
					if (said.toString().equals(want)) {
						return f;
					}
					if (!want.startsWith(said.toString())) {
						break;
					}
				}
			}
		}
		return null;
	}

	static List<String> auditSize(float[] s, Catalog.View view) {
		return auditSize(s, view, null);
	}

	/** As above, every context given the port's own settings by `port` too (this PC, the plate's notes), where not null. */
	static List<String> auditSize(float[] s, Catalog.View view, java.util.function.Consumer<Ctx> port) {
		java.util.function.Consumer<Ctx> with = port == null ? c -> {} : port;
		Map m = Kit.gui(s);
		List<String> out = new ArrayList<>();
		String tag = s[0] + "x" + s[1] + "@" + s[2] + (view == null ? "" : " drawn " + view.render() + " far " + view.far());
		int n = Catalog.lasers().size();
		// every class, nothing pointed at; every laser pointed at
		Ctx c = Kit.ctx(Kit.key("nuke"));
		c.view = view;
		with.accept(c);
		Uplink u = Uplink.open(c, m, Kit.FONT);
		float[] bg = Kit.background(m);
		for (int g = 0; g < Catalog.CLASSES.length; g++) {
			u.setGroup(g, 1f);
			Kit.settle(u, c, m, bg);
			audit(u, tag + " " + Catalog.CLASSES[g] + " none pointed", out);
			for (int i : Catalog.members(g)) {
				String key = Catalog.lasers().get(i).key();
				Kit.settle(u, c, m, Kit.atBlade(u, i));
				assertEquals(i, u.focus, tag + ": pointing at " + key);
				audit(u, tag + " " + key + " pointed", out);
				if (port == null && farSaid(u.labs) != UplinkState.plateFar(c, i)) {
					out.add(tag + " " + key + " pointed: the plate says " + farSaid(u.labs) + " of the settings, not " + UplinkState.plateFar(c, i));
				}
			}
			// off the wheel again: the loaded laser's settings back
			Kit.settle(u, c, m, bg);
			audit(u, tag + " " + Catalog.CLASSES[g] + " back off the wheel", out);
		}
		// a strike under way
		c.striking = true;
		Kit.settle(u, c, m, bg);
		audit(u, tag + " striking", out);
		// every laser loaded; and loaded with its effects still being built: LOADING on its blade's plate and the wheel's plate
		for (int i = 0; i < n; i++) {
			String key = Catalog.lasers().get(i).key();
			c = Kit.ctx(i);
			c.view = view;
			with.accept(c);
			u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, bg);
			audit(u, tag + " " + key + " loaded", out);
			c.loading = 5f;
			u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, bg);
			boolean onBlade = false, loaded = false;
			for (Lab l : u.labs) {
				onBlade |= l.text().equals(Overlay.LOADING) && l.owner() == 7;
				loaded |= l.text().equals("LOADED");
			}
			if (!onBlade || loaded) {
				out.add(tag + " " + key + " loading: its blade does not say so");
			}
			audit(u, tag + " " + key + " loading", out);
		}
		// the settings page, a strike under way
		c = Kit.ctx(0);
		c.striking = true;
		with.accept(c);
		u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_SETTINGS));
		Kit.settle(u, c, m, Kit.NONE);
		audit(u, tag + " settings page", out);
		return out;
	}

	private static void clean(List<String> out) {
		List<String> once = out.stream().distinct().toList();
		assertTrue(once.isEmpty(), once.size() + " problems:\n" + String.join("\n", once.subList(0, Math.min(once.size(), 40))));
	}

	@Test
	void theLayoutIsCleanAtEveryGuiSize() {
		List<String> out = new ArrayList<>();
		for (float[] s : Kit.SIZES) {
			out.addAll(auditSize(s, null));
		}
		clean(out);
	}

	/**
	 * The layout with the player's view settings falling short: the game's own default render distance of 12 with no far
	 * terrain, where the Fold's plate says it needs it and sixteen others' that it or a higher render distance is recommended,
	 * and the far terrain on but short of the furthest strikes. The line (the port's own words, longer than Horizon's) on the
	 * plate's backing, wrapped where the plate is narrow, clear of every other label, and the wheel clear of the plate.
	 */
	/** The port's own: a weak PC (its slowest lasers warned of, the rest badged), every plate note at once, the settings page's two more rows. */
	static void weakPc(Ctx c) {
		c.pc = new PcFit.Pc(PcFit.State.DONE, 100f / 25f, false, "UHD GRAPHICS 620 WITH A VERY LONG NAME INDEED", "PERFORMANCE CHOSEN FOR THIS PC", true);
		c.notes = true;
		c.shaderPack = true;
		c.impact = 1;
		c.fast = false;
		// (the port's own settings rows, so its sectioned page (STRIKES, GRAPHICS, THIS PC, YOU) is laid out at every size: the owner's layout A)
		c.foldEarly = 0;
		c.farLand = 0;
		// (FLY SPEED on the wheel's main view, and the clouds note at its widest, both kinds of clouds on: laid out at every size)
		c.flyOnWheel = true;
		c.clouds = Ctx.CLOUDS_GAME | Ctx.CLOUDS_DH;
	}

	@Test
	void theLayoutIsCleanWithThisPcShown() {
		List<String> out = new ArrayList<>();
		for (float[] s : Kit.SIZES) {
			out.addAll(auditSize(s, new Catalog.View(12, 0), UplinkLayoutTest::weakPc));
		}
		out.addAll(auditSize(Kit.SMALLEST, new Catalog.View(12, 0), UplinkLayoutTest::weakPc).stream()
				.filter(t -> t.contains("off the screen") || t.contains("overlap") || t.contains("of the settings")).toList());
		clean(out);
	}

	/** The plate never changes its height from laser to laser with the port's notes on: the room is the most any laser's take. */
	@Test
	void thePlateKeepsItsHeightWithNotes() {
		for (float[] s : new float[][] {Kit.SIZES[0], Kit.SIZES[1], Kit.SIZES[5]}) {
			Map m = Kit.gui(s);
			Ctx c = Kit.ctx(Kit.key("nuke"));
			c.view = new Catalog.View(12, 0);
			weakPc(c);
			Uplink u = Uplink.open(c, m, Kit.FONT);
			float top = Float.NaN;
			for (int g = 0; g < Catalog.CLASSES.length; g++) {
				u.setGroup(g, 1f);
				Kit.settle(u, c, m, Kit.background(m));
				for (int i : Catalog.members(g)) {
					Kit.settle(u, c, m, Kit.atBlade(u, i));
					float y = plateTop(u);
					if (Float.isNaN(top)) {
						top = y;
					}
					assertEquals(top, y, 0.01f, s[0] + "x" + s[1] + ": the plate's height pointing at " + Catalog.lasers().get(i).key());
				}
			}
		}
	}

	private static float plateTop(Uplink u) {
		for (Pen.Solid sd : u.solids) {
			if (sd.owner() == 2 && sd.back() instanceof Back.Box b) {
				return b.b().y();
			}
		}
		return Float.NaN;
	}

	// ---- [warn] the warning card ----

	/** A wheel on laser `i`'s class, pointed at its blade and settled. */
	private static Uplink pointedAt(Ctx c, Map m, int i) {
		Uplink u = Uplink.open(c, m, Kit.FONT);
		u.setGroup(Catalog.entry(Catalog.lasers().get(i).key()).cls(), 1f);
		Kit.settle(u, c, m, Kit.background(m));
		Kit.settle(u, c, m, Kit.atBlade(u, i));
		return u;
	}

	/** Everything the last paint said, its labels' words joined. */
	private static String said(Uplink u) {
		StringBuilder b = new StringBuilder();
		for (Lab l : u.labs) {
			b.append(l.text()).append(' ');
		}
		return b.toString();
	}

	private static boolean hasHit(Uplink u, Hit h) {
		for (HitAt at : u.hits()) {
			if (at.hit().equals(h)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Nothing is locked for being slow: a laser this PC may struggle with says HEAVY on its blade (not greyed), and a click on it
	 * opens the warning card out of its plate, as the settings page opens out of the hub, loading nothing; the card says what to
	 * expect and offers DON'T ASK AGAIN, BACK and LOAD ANYWAY.
	 */
	@Test
	void aSlowLaserOpensTheWarningCard() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		int we = Kit.key("worldeater");
		assertEquals(PcFit.Fit.WARN, c.fit(we));
		assertFalse(UplinkState.refused(c, we));
		Uplink u = pointedAt(c, m, we);
		assertTrue(said(u).contains(Uplink.HEAVY), "the blade says HEAVY");
		assertTrue(said(u).contains(PcFit.STRUGGLE_NOTE), "the plate says it may struggle");
		Rect plate = u.plateRect;
		float[] p = Kit.atBlade(u, we);
		assertEquals(new Act.Warned(we), u.click(p[0], p[1], c));
		assertTrue(u.warnOpen());
		assertEquals(-1, u.picked, "nothing loaded");
		// (its first frame: the backing a fifth of the way from the plate, as the settings page's first is from the hub; then it
		// opens out into the card over the screen's middle)
		u.frame(1f / 60f, c, m, Float.NaN, Float.NaN);
		Rect first = u.sheetRect;
		Kit.settle(u, c, m, Kit.NONE);
		Rect card = u.sheetRect;
		float share = (first.y() - plate.y()) / (card.y() - plate.y());
		assertEquals(0.2f, share, 0.02f, "it opens out of the plate: " + first + " from " + plate + " to " + card);
		assertEquals(0.2f, (first.w() - plate.w()) / (card.w() - plate.w()), 0.02f);
		assertTrue(card.y() < plate.y() - m.l(40f) && card.y() + card.h() > m.centreY(), "the card stands over the screen's middle: " + card);
		String t = said(u);
		assertTrue(t.contains("THIS PC MAY STRUGGLE \u00b7 ABOUT 8 FPS"), t);
		assertFalse(t.contains(Warn.GUESSED), "measured, not guessed");
		assertTrue(t.contains(Warn.LOAD_ANYWAY) && t.contains(Warn.BACK) && t.contains(Warn.DONT_ASK), t);
		assertTrue(hasHit(u, UplinkState.H_WARN_LOAD) && hasHit(u, UplinkState.H_BACK) && hasHit(u, new Hit.WarnAsk(true)));
		// (nothing of the wheel a click lands on under it)
		assertFalse(hasHit(u, UplinkState.H_SETTINGS));
		assertTrue(u.wedges.isEmpty(), "the blades folded away");
	}

	/** LOAD ANYWAY loads it (the wheel closes, the card going back with it); DON'T ASK AGAIN left off says nothing more. */
	@Test
	void loadAnywayLoadsIt() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		float[] p = Kit.atBlade(u, we);
		u.click(p[0], p[1], c);
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.LoadAnyway(we, false), Kit.clickOn(u, c, UplinkState.H_WARN_LOAD));
		assertEquals(we, u.picked);
		assertFalse(u.warnOpen());
		Kit.settle(u, c, m, Kit.NONE);
		assertTrue(u.finished(), "the wheel has gone");
	}

	/** BACK, a click off the card and Escape all take it back: nothing loaded, the wheel as it was, the class still turning. */
	@Test
	void backAndEscapeTakeItBack() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		float[] p = Kit.atBlade(u, we);
		for (int way = 0; way < 3; way++) {
			assertEquals(new Act.Warned(we), u.click(p[0], p[1], c), "way " + way);
			Kit.settle(u, c, m, Kit.NONE);
			switch (way) {
				case 0 -> assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_BACK));
				case 1 -> assertEquals(UplinkState.TURNED, u.click(m.left() + 2f, m.top() + 2f, c), "a click off the card");
				default -> assertTrue(u.escape(), "Escape");
			}
			assertFalse(u.warnOpen());
			assertFalse(u.escape(), "Escape again is the game's: the wheel closes");
			assertEquals(-1, u.picked);
			Kit.settle(u, c, m, p);
			assertFalse(u.wedges.isEmpty(), "the blades out again");
			assertTrue(u.canTurn());
			assertEquals(we, u.focus);
		}
	}

	/**
	 * DON'T ASK AGAIN FOR THIS LASER: taken with LOAD ANYWAY (the client keeps it, Ctx.noWarn), and from then that laser loads at
	 * once; left on with BACK it is not taken. The settings page's ASK AGAIN brings the cards back.
	 */
	@Test
	void dontAskAgainIsTakenWithLoadAnyway() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		float[] p = Kit.atBlade(u, we);
		u.click(p[0], p[1], c);
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.NoAsk(true), Kit.clickOn(u, c, new Hit.WarnAsk(true)));
		assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_BACK));
		Kit.settle(u, c, m, p);
		u.click(p[0], p[1], c);
		assertFalse(u.noAsk, "BACK did not take it");
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.NoAsk(true), Kit.clickOn(u, c, new Hit.WarnAsk(true)));
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.LoadAnyway(we, true), Kit.clickOn(u, c, UplinkState.H_WARN_LOAD));
		// (the client keeps it: the next wheel loads it at once, and still warns of the others)
		c.noWarn = java.util.Set.of("worldeater");
		u = pointedAt(c, m, we);
		p = Kit.atBlade(u, we);
		assertEquals(new Act.Load(we), u.click(p[0], p[1], c));
		assertTrue(UplinkState.warning(c, Kit.key("colossi")) != null);
		// (SLOW-PC WARNINGS says which, and ASK AGAIN brings them back)
		assertTrue(SettingsPage.warningsUnder(c).contains("WORLD EATER"), SettingsPage.warningsUnder(c));
		u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, Kit.NONE);
		Kit.clickOn(u, c, UplinkState.H_SETTINGS);
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.AskAgain(), Kit.clickOn(u, c, UplinkState.H_ASK_AGAIN));
		c.noWarn = java.util.Set.of();
		Kit.settle(u, c, m, Kit.NONE);
		assertFalse(hasHit(u, UplinkState.H_ASK_AGAIN), "none off: ASK AGAIN greyed and dead");
	}

	/**
	 * The keyboard: Enter on a slow laser opens the card (a second Enter before its rows are in does nothing, so a held key never
	 * goes through it); then Enter is LOAD ANYWAY, the arrows move to BACK and DON'T ASK AGAIN, Enter and Space press them.
	 */
	@Test
	void theKeyboardWorksTheCard() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		assertEquals(new Act.Warned(we), u.enter(c));
		assertEquals(UplinkState.NOTHING, u.enter(c), "not yet: its rows are not in");
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(UplinkState.WK_LOAD, u.warnKey);
		assertTrue(u.warnMove(-1));
		assertEquals(UplinkState.WK_BACK, u.warnKey);
		assertTrue(u.warnMove(-1));
		assertEquals(UplinkState.WK_ASK, u.warnKey);
		assertFalse(u.warnMove(-1), "the first already");
		assertEquals(new Act.NoAsk(true), u.warnPress());
		assertTrue(u.warnMove(1));
		assertEquals(UplinkState.TURNED, u.warnPress(), "BACK");
		assertFalse(u.warnOpen());
		Kit.settle(u, c, m, Kit.atBlade(u, we));
		assertEquals(new Act.Warned(we), u.enter(c));
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.LoadAnyway(we, false), u.enter(c));
	}

	/** Where the PC test could not time the card (its score guessed from its name) the card says GUESSED. */
	@Test
	void aGuessedScoreSaysGuessed() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		c.pc = new PcFit.Pc(PcFit.State.DONE, 100f / 15f, true, "APPLE M1", null, false);
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		float[] p = Kit.atBlade(u, we);
		u.click(p[0], p[1], c);
		Kit.settle(u, c, m, Kit.NONE);
		String t = said(u);
		assertTrue(t.contains(Warn.GUESSED), t);
		assertTrue(t.contains("COULD NOT TIME THIS CARD"), t);
	}

	/** The hook for a crash-risk block (Ctx.danger): its own card first, never skipped by DON'T ASK AGAIN; BACK only where it can't load. */
	@Test
	void aCrashRiskBlockShowsItsOwnCard() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		c.noWarn = java.util.Set.of("worldeater");
		c.danger = k -> k.equals("worldeater") ? Warn.danger("HELD BACK: THE GAME ENDED WHILE IT LOADED", "IT PLAYS AGAIN ONCE THE GAME HAS RESTARTED CLEANLY", null, false) : null;
		int we = Kit.key("worldeater");
		Uplink u = pointedAt(c, m, we);
		float[] p = Kit.atBlade(u, we);
		assertEquals(new Act.Warned(we), u.click(p[0], p[1], c));
		Kit.settle(u, c, m, Kit.NONE);
		assertTrue(said(u).contains("HELD BACK"));
		assertTrue(hasHit(u, UplinkState.H_BACK));
		assertFalse(hasHit(u, UplinkState.H_WARN_LOAD), "no LOAD ANYWAY");
		assertFalse(hasHit(u, new Hit.WarnAsk(true)), "no DON'T ASK AGAIN");
		assertEquals(UplinkState.WK_BACK, u.warnKey);
		assertEquals(UplinkState.TURNED, u.enter(c), "Enter is BACK");
	}

	/** The card's layout at every GUI size: measured and guessed, a strike under way (STOP STRIKE over it), and a crash-risk card. */
	@Test
	void theWarningCardIsCleanAtEveryGuiSize() {
		List<String> out = new ArrayList<>();
		List<float[]> sizes = new ArrayList<>(List.of(Kit.SIZES));
		sizes.add(Kit.SMALLEST);
		int we = Kit.key("worldeater");
		for (float[] s : sizes) {
			Map m = Kit.gui(s);
			for (int k = 0; k < 3; k++) {
				Ctx c = Kit.ctx(Kit.key("plasma"));
				weakPc(c);
				c.striking = true;
				if (k == 1) {
					c.pc = new PcFit.Pc(PcFit.State.DONE, 100f / 15f, true, "UHD GRAPHICS 620 WITH A VERY LONG NAME INDEED", null, false);
				} else if (k == 2) {
					c.danger = key -> Warn.danger("HELD BACK: THE GAME ENDED WHILE IT LOADED LAST TIME", "IT PLAYS AGAIN ONCE THE GAME HAS RESTARTED CLEANLY", "SAFE MODE", true);
				}
				Uplink u = pointedAt(c, m, we);
				float[] p = Kit.atBlade(u, we);
				assertEquals(new Act.Warned(we), u.click(p[0], p[1], c));
				Kit.settle(u, c, m, Kit.NONE);
				audit(u, s[0] + "x" + s[1] + "@" + s[2] + " warning " + k, out);
			}
		}
		clean(out);
	}

	/** The settings page's SLOW-PC WARNINGS row (SHOW ALL LASERS' place) with lasers turned off, laid out at every GUI size. */
	@Test
	void theWarningsRowIsCleanAtEveryGuiSize() {
		List<String> out = new ArrayList<>();
		for (float[] s : Kit.SIZES) {
			Map m = Kit.gui(s);
			Ctx c = Kit.ctx(Kit.key("plasma"));
			weakPc(c);
			c.noWarn = java.util.Set.of("worldeater", "colossi", "skybreak", "supervolcano", "fold");
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.NONE);
			Kit.clickOn(u, c, UplinkState.H_SETTINGS);
			Kit.settle(u, c, m, Kit.NONE);
			audit(u, s[0] + "x" + s[1] + "@" + s[2] + " warnings row", out);
		}
		clean(out);
	}

	/** THIS PC's controls: APPLY (the QUALITY recommended), TEST MY PC, [warn] ASK AGAIN (with a laser's card turned off). */
	@Test
	void thisPcsControlsAreAClickAway() {
		Map m = Kit.gui(Kit.SIZES[1]);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		weakPc(c);
		c.pc = new PcFit.Pc(PcFit.State.DONE, 100f / 25f, false, "UHD GRAPHICS 620", null, true);
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_SETTINGS));
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.Apply(PcFit.PERFORMANCE), Kit.clickOn(u, c, new Hit.SheetApply(PcFit.PERFORMANCE)));
		assertEquals(new Act.TestPc(), Kit.clickOn(u, c, UplinkState.H_TEST));
		c.noWarn = java.util.Set.of("worldeater");
		Kit.settle(u, c, m, Kit.NONE);
		assertEquals(new Act.AskAgain(), Kit.clickOn(u, c, UplinkState.H_ASK_AGAIN));
	}

	/**
	 * [auto] The port's sectioned settings page (the owner's layout A): its four headings in order, top to bottom, each over its rows, and every
	 * row's control a click away at every GUI size (the headings take no clicks).
	 */
	@Test
	void theSectionedPageKeepsEveryRowAClickAway() {
		for (float[] s : Kit.SIZES) {
			Map m = Kit.gui(s);
			Ctx c = Kit.ctx(Kit.key("plasma"));
			weakPc(c);
			c.pc = new PcFit.Pc(PcFit.State.DONE, 100f / 25f, false, "UHD GRAPHICS 620", null, true);
			c.noWarn = java.util.Set.of("worldeater");
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.NONE);
			assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_SETTINGS));
			Kit.settle(u, c, m, Kit.NONE);
			String tag = s[0] + "x" + s[1] + "@" + s[2];
			// the headings' first letters, top to bottom: S (STRIKES), G, T (THIS PC), Y
			float[] ys = new float[SettingsPage.SECTIONS.length];
			for (int h = 0; h < ys.length; h++) {
				ys[h] = Float.NaN;
			}
			float[] rowY = new float[3];
			for (int i = 0; i < u.labs.size(); i++) {
				Lab l = u.labs.get(i);
				for (int h = 0; h < ys.length; h++) {
					// (a heading is drawn a letter a label: its letters one after another)
					String w = SettingsPage.SECTIONS[h].replace(" ", "");
					boolean is = Float.isNaN(ys[h]) && i + w.length() <= u.labs.size();
					for (int q = 0; is && q < w.length(); q++) {
						is = u.labs.get(i + q).text().equals(w.substring(q, q + 1));
					}
					if (is) {
						ys[h] = l.rect().y();
						break;
					}
				}
				if (l.text().equals("TERRAIN DAMAGE")) {
					rowY[0] = l.rect().y();
				} else if (l.text().equals("FOLD SMOOTHING")) {
					rowY[1] = l.rect().y();
				} else if (l.text().equals("FLY SPEED")) {
					rowY[2] = l.rect().y();
				}
			}
			for (int h = 1; h < ys.length; h++) {
				assertTrue(ys[h] > ys[h - 1], tag + ": heading " + SettingsPage.SECTIONS[h] + " under " + SettingsPage.SECTIONS[h - 1]);
			}
			assertTrue(rowY[0] > ys[0] && rowY[0] < ys[1], tag + ": TERRAIN DAMAGE under STRIKES");
			assertTrue(rowY[1] > ys[1] && rowY[1] < ys[2], tag + ": FOLD SMOOTHING under GRAPHICS");
			// (FLY SPEED is on the wheel's main view on the port's own wheel, not on the page: the owner 2026-12-08)
			assertTrue(Float.isNaN(rowY[2]) || rowY[2] == 0f, tag + ": no FLY SPEED row on the page");
			assertTrue(u.hits().stream().noneMatch(h -> h.hit() instanceof Hit.FlyBar || h.hit() instanceof Hit.FlyField), tag + ": no fly controls on the page");
			// (the port's page calls Horizon's SHOW LOADED LASER the HUD PANEL; the ORBITAL OVERRIDE row is gone: always the spark gap)
			assertTrue(says(u, SettingsPage.HUD_PANEL) && !says(u, "SHOW LOADED LASER"), tag + ": HUD PANEL");
			assertTrue(!says(u, "ORBITAL OVERRIDE") && !says(u, "SPARK GAP") && !says(u, "REMOTE"), tag + ": no ORBITAL OVERRIDE row");
			assertEquals(new Act.FoldEarly(1), Kit.clickOn(u, c, new Hit.SheetFoldEarly(1)), tag);
			assertEquals(new Act.FarLand(1), Kit.clickOn(u, c, new Hit.SheetFarLand(1)), tag);
			assertEquals(new Act.FarLand(2), Kit.clickOn(u, c, new Hit.SheetFarLand(2)), tag);
			assertEquals(new Act.Apply(PcFit.PERFORMANCE), Kit.clickOn(u, c, new Hit.SheetApply(PcFit.PERFORMANCE)), tag);
			assertEquals(new Act.TestPc(), Kit.clickOn(u, c, UplinkState.H_TEST), tag);
			assertEquals(new Act.AskAgain(), Kit.clickOn(u, c, UplinkState.H_ASK_AGAIN), tag);
		}
	}

	@Test
	void theLayoutIsCleanWithTheFarTerrainWarnedOf() {
		List<String> out = new ArrayList<>();
		for (float[] s : Kit.SIZES) {
			out.addAll(auditSize(s, new Catalog.View(12, 0)));
		}
		out.addAll(auditSize(Kit.SIZES[1], new Catalog.View(12, 32)));
		out.addAll(auditSize(Kit.SIZES[5], new Catalog.View(12, 32)));
		clean(out);
	}

	@Test
	void theSmallestGuiKeepsItsTextWhole() {
		for (Catalog.View view : new Catalog.View[] {null, new Catalog.View(12, 0)}) {
			List<String> bad = auditSize(Kit.SMALLEST, view).stream().filter(s -> s.contains("off the screen") || s.contains("overlap") || s.contains("of the settings")).distinct().toList();
			assertTrue(bad.isEmpty(), String.join("\n", bad));
		}
	}

	/** The wheel keeps clear of the plate, the arrows, the corner switches and the screen's edges at every frame, as it opens and as the hub grows and shrinks. */
	@Test
	void theWheelKeepsClearAsTheHubGrows() {
		List<String> out = new ArrayList<>();
		float[][] sizes = {Kit.SIZES[0], Kit.SIZES[1], Kit.SIZES[5], Kit.SMALLEST};
		for (float[] s : sizes) {
			Map m = Kit.gui(s);
			String tag = s[0] + "x" + s[1] + "@" + s[2];
			float[] bg = Kit.background(m);
			for (String loaded : new String[] {"skybreak", "downfall", "nuke"}) {
				Ctx c = Kit.ctx(Kit.key(loaded));
				Uplink u = Uplink.open(c, m, Kit.FONT);
				for (int k = 0; k < 60; k++) {
					u.frame(1f / 60f, c, m, bg[0], bg[1]);
					auditGeometry(u, tag + " " + loaded + " loaded, opening frame " + k, out);
				}
				for (int g = 0; g < Catalog.CLASSES.length; g++) {
					u.setGroup(g, 1f);
					for (int k = 0; k < 40; k++) {
						u.frame(1f / 60f, c, m, bg[0], bg[1]);
						auditGeometry(u, tag + " " + loaded + " loaded, turning to " + Catalog.CLASSES[g] + " frame " + k, out);
					}
					Kit.settle(u, c, m, bg);
					float z = u.wheel()[2];
					for (int i : Catalog.members(g)) {
						float[] p = Kit.atBlade(u, i);
						for (int k = 0; k < 50; k++) {
							u.frame(1f / 60f, c, m, p[0], p[1]);
							auditGeometry(u, tag + " " + loaded + " loaded, to " + Catalog.lasers().get(i).key() + " frame " + k, out);
						}
						assertEquals(i, u.focus);
						assertTrue(Math.abs(u.wheel()[2] - z) < 1e-3f, tag + ": the blades changed size pointing at " + Catalog.lasers().get(i).key());
						for (int k = 0; k < 30; k++) {
							u.frame(1f / 60f, c, m, bg[0], bg[1]);
							auditGeometry(u, tag + " " + loaded + " loaded, from " + Catalog.lasers().get(i).key() + " frame " + k, out);
						}
					}
				}
			}
		}
		clean(out);
	}

	/**
	 * Every control the old wheel had is a click somewhere on the Uplink: each laser's own settings in the hub's band while its
	 * blade is pointed at (every choice of every row), terrain damage and SETTINGS in the corners, STOP STRIKE while one is
	 * under way, and on the settings page terrain damage, QUALITY (FULL, FAST and PERFORMANCE), the loaded laser's mark, the
	 * flying speed's bar and box, the seed's box and its lock.
	 */
	@Test
	void everySettingIsAClickAway() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		float[] bg = Kit.background(m);
		Ctx c = Kit.ctx(Kit.key("plasma"));
		c.striking = true;
		Uplink u = Uplink.open(c, m, Kit.FONT);
		for (int g = 0; g < Catalog.CLASSES.length; g++) {
			u.setGroup(g, 1f);
			Kit.settle(u, c, m, bg);
			for (int i : Catalog.members(g)) {
				String key = Catalog.lasers().get(i).key();
				Kit.settle(u, c, m, Kit.atBlade(u, i));
				List<Row> rows = UplinkState.rows(i);
				for (Row row : rows) {
					for (int k = 0; k < row.count(); k++) {
						Hit want = new Hit.Opt(row, k, i);
						float[] at = Kit.centre(Kit.hitRect(u, want));
						// (the pointer can go down to it without the laser changing)
						for (int f = 0; f < 20; f++) {
							u.frame(1f / 60f, c, m, at[0], at[1]);
						}
						assertEquals(i, u.focus, key + ": still pointed at with the pointer on its " + row);
						assertEquals(new Act.Opt(row, k, i), u.click(at[0], at[1], c), key + "'s " + row + " " + k);
					}
				}
				// (and only its own rows)
				for (HitAt h : u.hits()) {
					if (h.hit() instanceof Hit.Opt o) {
						assertTrue(o.i() == i && rows.contains(o.row()), key + ": " + o);
					}
				}
			}
		}
		// the rows each laser has, as the old wheel's
		assertEquals(List.of(Row.APPROACH, Row.ARRIVAL, Row.COLOUR), UplinkState.rows(Kit.key("mothership")));
		assertEquals(List.of(Row.APPROACH, Row.ARRIVAL, Row.COLOUR), UplinkState.rows(Kit.key("downfall")));
		assertEquals(List.of(Row.SOUND, Row.KNOCK, Row.FOLLOW), UplinkState.rows(Kit.key("nuke")));
		assertEquals(List.of(Row.SOUND, Row.FOLLOW), UplinkState.rows(Kit.key("payload")));
		assertEquals(List.of(Row.IMPACT, Row.KNOCK), UplinkState.rows(Kit.key("rod")));
		assertEquals(List.of(Row.IMPACT, Row.KNOCK), UplinkState.rows(Kit.key("convergence")));
		assertEquals(List.of(Row.FLASH, Row.KNOCK), UplinkState.rows(Kit.key("sixstars")));
		assertEquals(List.of(Row.FLASH), UplinkState.rows(Kit.key("colossi")));
		assertEquals(List.of(Row.CREASE, Row.KNOCK), UplinkState.rows(Kit.key("fold")));
		assertEquals(List.of(Row.WORM, Row.KNOCK), UplinkState.rows(Kit.key("worldeater")));
		assertEquals(List.of(Row.KNOCK), UplinkState.rows(Kit.key("supercell")));
		assertEquals(List.of(Row.VERSION, Row.STEER), UplinkState.rows(Kit.key("plasma")));
		// the corners
		Kit.settle(u, c, m, bg);
		assertEquals(new Act.Terrain(false), Kit.clickOn(u, c, UplinkState.H_TERRAIN));
		assertEquals(new Act.Stop(), Kit.clickOn(u, c, UplinkState.H_STOP));
		for (int dir : new int[] {-1, 1}) {
			int was = u.group;
			assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, new Hit.Arrow(dir)));
			assertEquals(Math.floorMod(was + dir, 5), u.group);
			Kit.settle(u, c, m, bg);
		}
		// the settings page
		assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_SETTINGS));
		Kit.settle(u, c, m, bg);
		assertTrue(u.sheet);
		assertEquals(new Act.Terrain(true), Kit.clickOn(u, c, new Hit.SheetTerrain(true)));
		assertEquals(new Act.Terrain(false), Kit.clickOn(u, c, new Hit.SheetTerrain(false)));
		assertEquals(new Act.Quality(0), Kit.clickOn(u, c, new Hit.SheetQuality(0)));
		assertEquals(new Act.Quality(1), Kit.clickOn(u, c, new Hit.SheetQuality(1)));
		assertEquals(new Act.Quality(2), Kit.clickOn(u, c, new Hit.SheetQuality(2)));
		assertEquals(3, u.hits().stream().filter(h -> h.hit() instanceof Hit.SheetQuality).count(), "QUALITY's choices: FULL, FAST and PERFORMANCE");
		assertEquals(new Act.Panel(true), Kit.clickOn(u, c, new Hit.SheetPanel(true)));
		assertEquals(new Act.Panel(false), Kit.clickOn(u, c, new Hit.SheetPanel(false)));
		assertEquals(new Act.SeedLock(true), Kit.clickOn(u, c, new Hit.SeedLock(true)));
		assertEquals(new Act.SeedLock(false), Kit.clickOn(u, c, new Hit.SeedLock(false)));
		assertEquals(new Act.Stop(), Kit.clickOn(u, c, UplinkState.H_STOP), "STOP STRIKE stays over the page");
		// (the bar: its left end 1x, its right end 40x)
		Rect bar = null;
		for (HitAt h : u.hits()) {
			if (h.hit() instanceof Hit.FlyBar fb && h.back() instanceof Back.Box b) {
				bar = new Rect(fb.x0(), b.b().y(), fb.w(), b.b().h());
			}
		}
		assertNotNull(bar);
		assertEquals(new Act.Fly(1f), u.click(bar.x(), bar.y() + bar.h() / 2f, c));
		assertEquals(new Act.Fly(40f), u.click(bar.x() + bar.w(), bar.y() + bar.h() / 2f, c));
		// (the fields: a click gives one the keyboard, a click on the other takes it, a click away lets go)
		assertEquals(new Act.Field(), Kit.clickOn(u, c, UplinkState.H_FLYFIELD));
		assertTrue(u.typing != null && !u.seedTyping);
		u.typing = "12";
		assertEquals(new Act.Field(), Kit.clickOn(u, c, UplinkState.H_SEEDFIELD));
		assertTrue(u.typing.isEmpty() && u.seedTyping);
		assertEquals(UplinkState.NOTHING, Kit.clickOn(u, c, UplinkState.H_SHEET));
		assertNull(u.typing);
		// BACK, or a click outside the page, goes back to the wheel
		assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_BACK));
		Kit.settle(u, c, m, bg);
		assertFalse(u.sheet);
		Kit.clickOn(u, c, UplinkState.H_SETTINGS);
		Kit.settle(u, c, m, bg);
		assertEquals(UplinkState.TURNED, u.click(m.left() + 2f, m.bottom() - 2f, c));
		assertFalse(u.sheet);
	}

	/** The wheel opens on the loaded laser's class; the arrows, the scroll wheel and the keys turn it, a key or the scroll wheel at most once every TURN_GAP. */
	@Test
	void theClassTurns() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		float[] bg = Kit.background(m);
		for (String key : new String[] {"plasma", "rod", "nuke", "tsunami", "colossi"}) {
			Ctx c = Kit.ctx(Kit.key(key));
			assertEquals(Catalog.entry(key).cls(), Uplink.open(c, m, Kit.FONT).group, key);
		}
		Ctx c = Kit.ctx(Kit.key("nuke"));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, bg);
		assertEquals(Catalog.BOMBS, u.group);
		assertTrue(u.keyTurn(1));
		assertEquals(Catalog.STORMS, u.group);
		// (a held key's repeats: nothing until the gap is over)
		assertFalse(u.keyTurn(1));
		u.frame(0.1f, c, m, bg[0], bg[1]);
		assertFalse(u.keyTurn(1));
		for (int k = 0; k < 12; k++) {
			u.frame(1f / 60f, c, m, bg[0], bg[1]);
		}
		assertTrue(u.keyTurn(-1));
		assertEquals(Catalog.BOMBS, u.group);
		Kit.settle(u, c, m, bg);
		// (the scroll wheel: away from the player the class before, towards them the next; a part of a notch nothing)
		assertFalse(u.scroll(0.2f));
		assertTrue(u.scroll(1f));
		assertEquals(Catalog.ORBIT, u.group);
		Kit.settle(u, c, m, bg);
		assertTrue(u.scroll(-1f));
		assertEquals(Catalog.BOMBS, u.group);
		Kit.settle(u, c, m, bg);
		// (round the end)
		u.turn(1);
		u.turn(1);
		u.turn(1);
		assertEquals(Catalog.BEAMS, u.group);
		// Enter loads the laser shown: the loaded one with nothing pointed at
		Kit.settle(u, c, m, bg);
		assertEquals(new Act.Load(Kit.key("nuke")), u.enter(c));
		assertTrue(u.isGoing());
		assertFalse(u.keyTurn(1), "no turn as the wheel goes");
		// (under the settings page neither turns nor loads)
		u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, bg);
		Kit.clickOn(u, c, UplinkState.H_SETTINGS);
		assertFalse(u.keyTurn(1));
		assertEquals(UplinkState.NOTHING, u.enter(c));
	}

	/** As far out as a blade lights under the pointer, a click loads it; further, neither. */
	@Test
	void aLitBladeIsOneAClickLoads() {
		for (float[] s : new float[][] {Kit.SIZES[1], Kit.SIZES[5], Kit.SMALLEST}) {
			Map m = Kit.gui(s);
			int nuke = Kit.key("nuke");
			Ctx c = Kit.ctx(nuke);
			for (float out : new float[] {UplinkState.REACH - 4f, UplinkState.REACH + 4f}) {
				boolean lit = out < UplinkState.REACH;
				Uplink u = Uplink.open(c, m, Kit.FONT);
				Kit.settle(u, c, m, Kit.background(m));
				float[] w = u.wheel();
				int j = u.mem.indexOf(nuke);
				float a = Geo.rad(UplinkState.mid(j, u.mem.size()));
				float r = u.h.x * u.coreS + w[2] * m.l(Geo.GAP + Geo.BW) + m.l(out);
				float[] p = {w[0] + Geo.cos(a) * r, w[1] + Geo.sin(a) * r};
				assertNull(u.hit(p[0], p[1]));
				Kit.settle(u, c, m, p);
				assertEquals(lit, u.focus >= 0, "lit " + out + " past the blades");
				assertEquals(lit ? new Act.Load(nuke) : UplinkState.NOTHING, u.click(p[0], p[1], c), "a click " + out + " past the blades");
			}
		}
	}

	/** As the class turns, the pointer and a click go by the class coming in, where its blades will stand. */
	@Test
	void aClickAsTheClassTurnsGoesByTheClassComingIn() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		Ctx c = Kit.ctx(Kit.key("nuke"));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, Kit.background(m));
		int was = u.group;
		u.turn(1);
		List<Integer> coming = Catalog.members(u.group);
		assertFalse(coming.contains(Kit.key("nuke")));
		// three frames in (the old blades still shutting), at the top: where the coming class's first blade will stand
		float[] w = u.wheel();
		float[] top = {w[0], w[1] - (u.h.x + w[2] * m.l(Geo.GAP + Geo.BW / 2f))};
		for (int k = 0; k < 3; k++) {
			u.frame(1f / 60f, c, m, top[0], top[1]);
		}
		assertTrue(!Float.isNaN(u.turningAt) && u.mem.equals(Catalog.members(was)), "the class still turning");
		assertEquals(coming.get(0), u.focus, "the pointer goes by the class coming in");
		assertEquals(new Act.Load(coming.get(0)), u.click(top[0], top[1], c));
		for (int k = 0; k < 60; k++) {
			u.frame(1f / 60f, c, m, top[0], top[1]);
		}
		assertTrue(u.finished());
		for (UplinkState.Blade b : u.blades) {
			assertTrue(b.o < 0.05f, "the wheel goes, no class opening over it");
		}
	}

	/** The backdrop comes in with the opening wheel from none, is whole while it is up, and goes exactly as the wheel does: never a step, never rising again. */
	@Test
	void theVeilGoesWithTheWheel() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		Ctx c = Kit.ctx(0);
		float[] bg = Kit.background(m);
		Object[][] cases = {{150, false, 1f / 60f}, {150, true, 1f / 60f}, {3, false, 1f / 60f}, {0, false, 1f / 60f}, {150, false, 1f / 144f}, {40, true, 0.03f}};
		for (Object[] q : cases) {
			int opened = (int) q[0];
			boolean pick = (boolean) q[1];
			float dt = (float) q[2];
			String what = opened + " frames open, pick " + pick + ", frames of " + dt;
			Uplink u = Uplink.open(c, m, Kit.FONT);
			assertEquals(0f, u.veil(), what + ": as it opens");
			float rise = UplinkState.VEIL_IN + 0.005f + 1e-4f;
			float was = 0f;
			for (int k = 0; k < opened; k++) {
				u.frame(1f / 60f, c, m, bg[0], bg[1]);
				float v = u.veil();
				assertTrue(v >= was && v - was <= rise && v <= 1f, what + ": " + was + " then " + v + ", frame " + k + " of the opening");
				assertTrue(k < 30 || v == 1f, what + ": " + v + " of the backdrop " + k + " frames in");
				was = v;
			}
			if (pick) {
				float[] p = Kit.atBlade(u, u.mem.get(0));
				u.frame(1f / 60f, c, m, p[0], p[1]);
				assertTrue(u.click(p[0], p[1], c) instanceof Act.Load, what);
			}
			u.leave();
			float from = u.veil();
			assertTrue(from >= was, what + ": " + was + " then " + from + " as it went");
			was = from;
			float t = 0f;
			int frames = 0;
			float step = 1f - (float) Math.pow(0.86f, dt * 60f) + 1e-4f;
			while (!u.finished() && frames < 400) {
				u.frame(dt, c, m, Float.NaN, Float.NaN);
				t += dt;
				frames++;
				float v = u.veil();
				assertTrue(v >= 0f && v <= was && was - v <= step, what + ": " + was + " then " + v + ", " + t + " s in");
				if (t < 0.11f) {
					assertEquals(from, v, what + ": " + t + " s in, the wheel itself has not begun to fade");
				}
				was = v;
			}
			assertTrue(u.finished() && was < 0.05f, what + ": " + was + " of the backdrop left as the wheel is gone");
		}
	}

	/** The plate never says what will not happen: no push, carry or swallow with KNOCKBACK off, no swallow without terrain damage. */
	@Test
	void thePlateSaysOnlyWhatWillHappen() {
		Ctx c = Kit.ctx(Kit.key("nuke"));
		assertEquals("PUSHES YOU", UplinkState.plateTag(c, Kit.key("nuke")));
		assertEquals("SWALLOWS YOU, PUSHES YOU, FLASHING LIGHT", UplinkState.plateTag(c, Kit.key("worldeater")));
		assertEquals("", UplinkState.plateTag(c, Kit.key("payload")));
		c.terrain = false;
		assertEquals("PUSHES YOU, FLASHING LIGHT", UplinkState.plateTag(c, Kit.key("worldeater")));
		c.knock = false;
		assertEquals("", UplinkState.plateTag(c, Kit.key("nuke")));
		assertEquals("FLASHING LIGHT", UplinkState.plateTag(c, Kit.key("worldeater")));
		assertEquals("FLASHING LIGHT", UplinkState.plateTag(c, Kit.key("hurricane")));
		assertEquals("", UplinkState.plateTag(c, Kit.key("supercell")));
		assertEquals("MOVES YOU", UplinkState.plateTag(c, Kit.key("earthquake")));
		// (its effects being built for more than a moment: the plate says that of the loaded laser instead)
		c.loading = 2f;
		assertEquals(Overlay.LOADING, UplinkState.plateTag(c, Kit.key("nuke")));
		assertEquals("MOVES YOU", UplinkState.plateTag(c, Kit.key("earthquake")));
		// on the wheel: the words fade over, never cut
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		float[] bg = Kit.background(m);
		c = Kit.ctx(Kit.key("nuke"));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, bg);
		assertTrue(says(u, "PUSHES YOU"));
		c.knock = false;
		u.frame(1f / 60f, c, m, bg[0], bg[1]);
		assertTrue(says(u, "PUSHES YOU"), "the words fade, not cut");
		Kit.settle(u, c, m, bg);
		assertFalse(says(u, "PUSHES YOU"));
		// (the facts, and how often it has been fired)
		// (FLATTENS as the hub's ring draws it: the measured table's since 2026-12-02, Horizon's 230 with -Dorbital.footprints=old)
		String flat = (int) Geo.round(Diagram.footprint("nuke").flattens()) + " blocks out";
		assertTrue(says(u, "200 wide, 40 deep") && says(u, flat) && says(u, "1:30") && says(u, "1000 blocks") && says(u, "never"), flat);
		c.fired = new int[Catalog.lasers().size()];
		c.fired[Kit.key("nuke")] = 7;
		Kit.settle(u, c, m, bg);
		assertTrue(says(u, "7") && !says(u, "never"));
		assertEquals(2, u.labs.stream().filter(l -> l.text().equals(Uplink.UNFIRED)).count(), "the other two bombs still unfired");
	}

	/** The bar's region from the last paint, as {left, top, width, height} of the bar itself. */
	private static Rect flyBar(Uplink u) {
		for (HitAt h : u.hits()) {
			if (h.hit() instanceof Hit.FlyBar fb && h.back() instanceof Back.Box b) {
				return new Rect(fb.x0(), b.b().y(), fb.w(), b.b().h());
			}
		}
		return null;
	}

	/**
	 * The port's own FLY SPEED on the wheel's main view (the owner 2026-12-08): at every GUI size its bar and box are on the main view
	 * under SETTINGS (and not on the settings page); a click on the bar sets the speed, and with the button held the speed follows
	 * the pointer along it (past its ends, 1x and 40x) until it is let go; the box takes the keyboard; greyed and dead without
	 * the server's leave.
	 */
	@Test
	void flySpeedIsOnTheWheelAndDrags() {
		for (float[] s : Kit.SIZES) {
			String tag = s[0] + "x" + s[1] + "@" + s[2];
			Map m = Kit.gui(s);
			Ctx c = Kit.ctx(Kit.key("plasma"));
			c.flyOnWheel = true;
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.background(m));
			assertTrue(says(u, Uplink.FLY_SPEED), tag);
			Rect bar = flyBar(u);
			assertNotNull(bar, tag + ": the bar on the main view");
			Rect settings = Kit.hitRect(u, UplinkState.H_SETTINGS);
			assertTrue(bar.y() > settings.y() + settings.h() && bar.x() + bar.w() <= settings.x() + settings.w() + 0.01f, tag + ": under SETTINGS, at the right");
			float my = bar.y() + bar.h() / 2f;
			// a click sets it, and starts a drag
			assertEquals(new Act.Fly(Wheel.barSpeed(0.25f)), u.click(bar.x() + 0.25f * bar.w(), my, c), tag);
			assertTrue(u.dragging(), tag);
			float last = 0f;
			for (int k = 0; k <= 20; k++) {
				Act a = u.drag(bar.x() + bar.w() * k / 20f);
				float v = ((Act.Fly) a).v();
				assertTrue(v >= last, tag + ": the speed follows the pointer along the bar");
				last = v;
				c.fly = v;
				u.frame(1f / 60f, c, m, bar.x() + bar.w() * k / 20f, my + m.l(30f)); // (the pointer may leave the bar as it goes)
			}
			assertEquals(new Act.Fly(Wheel.BAR_MAX), u.drag(bar.x() + 2f * bar.w()), tag + ": past the end, 40x");
			assertEquals(new Act.Fly(1f), u.drag(bar.x() - bar.w()), tag + ": past the start, 1x");
			u.release();
			assertEquals(UplinkState.NOTHING, u.drag(bar.x() + bar.w() / 2f), tag + ": let go, nothing follows");
			// the box: a click gives it the keyboard
			Kit.settle(u, c, m, Kit.background(m));
			assertEquals(new Act.Field(), Kit.clickOn(u, c, UplinkState.H_FLYFIELD), tag);
			assertTrue(u.typing != null && !u.seedTyping, tag);
			u.typing = "250";
			Kit.settle(u, c, m, Kit.background(m));
			assertTrue(says(u, "250_"), tag + ": what is typed shows");
			// not on the settings page
			u.typing = null;
			assertEquals(UplinkState.TURNED, Kit.clickOn(u, c, UplinkState.H_SETTINGS));
			Kit.settle(u, c, m, Kit.NONE);
			assertFalse(says(u, Uplink.FLY_SPEED) || says(u, "FLY SPEED"), tag + ": not on the settings page");
			assertTrue(u.hits().stream().noneMatch(h -> h.hit() instanceof Hit.FlyBar || h.hit() instanceof Hit.FlyField), tag);
			// ops only on a server: greyed, no hits
			c = Kit.ctx(Kit.key("plasma"));
			c.flyOnWheel = true;
			c.flyOk = false;
			u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.background(m));
			assertTrue(says(u, Uplink.FLY_SPEED), tag);
			assertTrue(u.hits().stream().noneMatch(h -> h.hit() instanceof Hit.FlyBar || h.hit() instanceof Hit.FlyField), tag + ": dead without leave");
		}
	}

	/**
	 * The port's own clouds note (the owner 2026-12-10): with clouds on it says so under TERRAIN DAMAGE, naming the settings for the
	 * clouds that are on, and OK and DON'T SHOW AGAIN put it away; with none on there is no note; laid out clean at every size.
	 */
	@Test
	void theCloudsNoteSaysWhereAndGoes() {
		assertTrue(Uplink.cloudWords(Ctx.CLOUDS_GAME).endsWith("VIDEO SETTINGS > CLOUDS"));
		assertTrue(Uplink.cloudWords(Ctx.CLOUDS_DH).contains("DISTANT HORIZONS") && !Uplink.cloudWords(Ctx.CLOUDS_DH).contains("VIDEO"));
		assertTrue(Uplink.cloudWords(Ctx.CLOUDS_GAME | Ctx.CLOUDS_DH).contains("VIDEO SETTINGS > CLOUDS, AND DISTANT HORIZONS"));
		List<String> out = new ArrayList<>();
		for (float[] s : Kit.SIZES) {
			String tag = s[0] + "x" + s[1] + "@" + s[2];
			Map m = Kit.gui(s);
			for (int bits : new int[] {Ctx.CLOUDS_GAME, Ctx.CLOUDS_DH, Ctx.CLOUDS_GAME | Ctx.CLOUDS_DH}) {
				Ctx c = Kit.ctx(Kit.key("nuke"));
				c.flyOnWheel = true;
				c.clouds = bits;
				c.striking = true;
				Uplink u = Uplink.open(c, m, Kit.FONT);
				Kit.settle(u, c, m, Kit.background(m));
				audit(u, tag + " clouds " + bits, out);
				assertTrue(says(u, Uplink.CLOUDS_ON) && says(u, Uplink.CLOUD_OK) && says(u, Uplink.CLOUD_NEVER), tag);
				Rect note = Kit.hitRect(u, UplinkState.H_CLOUD_OK), terrain = Kit.hitRect(u, UplinkState.H_TERRAIN);
				assertTrue(note.y() > terrain.y() + terrain.h(), tag + ": under TERRAIN DAMAGE");
				assertEquals(new Act.CloudNote(false), Kit.clickOn(u, c, UplinkState.H_CLOUD_OK), tag);
				assertEquals(new Act.CloudNote(true), Kit.clickOn(u, c, UplinkState.H_CLOUD_NEVER), tag);
				// (put away: the client says no clouds to note, and it goes)
				c.clouds = 0;
				Kit.settle(u, c, m, Kit.background(m));
				assertFalse(says(u, Uplink.CLOUDS_ON), tag + ": gone once put away");
			}
			Ctx c = Kit.ctx(Kit.key("nuke"));
			c.flyOnWheel = true;
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.background(m));
			assertFalse(says(u, Uplink.CLOUDS_ON), tag + ": no note with clouds off");
		}
		clean(out);
	}

	private static boolean says(Uplink u, String text) {
		return u.labs.stream().anyMatch(l -> l.text().equals(text));
	}

	/** A blade says UNFIRED until its laser has been fired once, and each arrow how many of its class are still unfired. */
	@Test
	void theWheelSaysWhichLasersWereNeverFired() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		float[] bg = Kit.background(m);
		Ctx c = Kit.ctx(Kit.key("nuke"));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, bg);
		assertEquals(3, u.labs.stream().filter(l -> l.text().equals(Uplink.UNFIRED)).count(), "the three bombs");
		assertTrue(says(u, Uplink.NEW_LASER) && says(u, "3 UNFIRED"), "ORBIT has the newest laser, STORMS three unfired, on the arrows");
		assertEquals(7, c.unfiredIn(Catalog.ORBIT));
		c.fired = new int[Catalog.lasers().size()];
		for (int i : Catalog.members(Catalog.BOMBS)) {
			c.fired[i] = 1;
		}
		c.fired[Kit.key("rod")] = 2;
		c.fired[Kit.key(Catalog.NEWEST)] = 1;
		Kit.settle(u, c, m, bg);
		assertFalse(says(u, Uplink.NEW_LASER), "fired once: no longer marked new");
		assertFalse(says(u, Uplink.UNFIRED));
		assertTrue(says(u, "5 UNFIRED"));
		assertEquals(5, c.unfiredIn(Catalog.ORBIT));
		assertEquals(0, c.unfiredIn(Catalog.BOMBS));
	}

	/** The newest laser's blade says NEW until it has been fired once; the rest of its class say UNFIRED as ever. */
	@Test
	void theNewestLaserSaysNew() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		float[] bg = Kit.background(m);
		assertTrue(Catalog.indexOf(Catalog.NEWEST) >= 0, "the newest laser is one the wheel lists");
		Ctx c = Kit.ctx(Kit.key(Catalog.NEWEST));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		Kit.settle(u, c, m, bg);
		assertEquals(1, u.labs.stream().filter(l -> l.text().equals(Uplink.NEW)).count());
		assertEquals(6, u.labs.stream().filter(l -> l.text().equals(Uplink.UNFIRED)).count());
		c.fired = new int[Catalog.lasers().size()];
		c.fired[Kit.key(Catalog.NEWEST)] = 1;
		Kit.settle(u, c, m, bg);
		assertFalse(says(u, Uplink.NEW));
	}

	/** A laser loaded by a click on one of its settings: the wheel stays, and the loaded marks cross over to its blade. */
	@Test
	void aSettingClickedLoadsItsLaserWithTheWheelOpen() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		Ctx c = Kit.ctx(Kit.key("payload"));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		int nuke = Kit.key("nuke"), payload = Kit.key("payload");
		Kit.settle(u, c, m, Kit.atBlade(u, nuke));
		assertEquals(1f, u.loadedMark(payload, c.loaded));
		assertEquals(0f, u.loadedMark(nuke, c.loaded));
		c.loaded = nuke;
		u.loadedHere(payload, nuke);
		float[] at = Kit.atBlade(u, nuke);
		u.frame(1f / 60f, c, m, at[0], at[1]);
		assertTrue(u.loadedMark(nuke, nuke) < 0.1f && u.loadedMark(payload, nuke) > 0.9f, "the marks begin on the old blade");
		Kit.settle(u, c, m, at);
		assertEquals(1f, u.loadedMark(nuke, nuke));
		assertEquals(0f, u.loadedMark(payload, nuke));
		assertFalse(u.isGoing());
		assertEquals(1, u.labs.stream().filter(l -> l.text().equals("LOADED")).count());
	}

	/** The settings page is the hub opened out: its backing grows without a jump, and going back ends on the wheel again. */
	@Test
	void theSettingsPageOpensOutOfTheHub() {
		for (float[] s : Kit.SIZES) {
			Map m = Kit.gui(s);
			Ctx c = Kit.ctx(0);
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.NONE);
			Kit.clickOn(u, c, UplinkState.H_SETTINGS);
			Rect last = null;
			for (int k = 0; k < 90; k++) {
				u.frame(1f / 60f, c, m, Float.NaN, Float.NaN);
				Rect r = u.sheetRect;
				assertNotNull(r);
				if (last != null) {
					assertTrue(r.w() >= last.w() - 1e-3f && Math.abs(r.w() - last.w()) < m.l(120f), s[0] + ": the page's backing jumped at frame " + k);
				}
				// (nothing of the page outside its backing)
				for (Lab l : u.labs) {
					if (l.owner() == 5) {
						assertTrue(Geo.box(r).holds(l.rect(), 1f), s[0] + " frame " + k + ": \"" + l.text() + "\" outside the page");
					}
				}
				last = r;
			}
			assertTrue(says(u, "SETTINGS") && says(u, "BACK") && says(u, "SHOW LOADED LASER") && says(u, "FLY SPEED") && says(u, "SEED") && says(u, "QUALITY"));
			assertTrue(says(u, "FULL") && says(u, "FAST") && says(u, "PERFORMANCE"));
			Kit.clickOn(u, c, UplinkState.H_BACK);
			Kit.settle(u, c, m, Kit.NONE);
			assertTrue(u.sheetO < 0.01f && !u.wedges.isEmpty(), "the wheel back");
		}
	}

	// ---- the blades' icons and names (BladeLayout, the port's own: the owner 2026-12-12) ----

	/** The GUI sizes of the screens players use (1280 x 720 to 3840 x 2160 at GUI scales 1 to 4), as the game rounds them. */
	static float[][] screens() {
		List<float[]> out = new ArrayList<>();
		for (int[] w : new int[][] {{1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}}) {
			for (int s = 1; s <= Math.min(4, Math.min(w[0] / 320, w[1] / 240)); s++) {
				out.add(new float[] {(float) Math.ceil(w[0] / (double) s), (float) Math.ceil(w[1] / (double) s), s});
			}
		}
		for (float[] s : Kit.SIZES) {
			out.add(s);
		}
		return out.toArray(new float[0][]);
	}

	/**
	 * Every blade's block as BladeLayout's rule has it, every class at every size, nothing pointed at and each blade pointed at:
	 * the icon a whole number of screen pixels a texel and on whole screen pixels, every line of text on whole screen pixels;
	 * nothing nearer the blade's edges than BladeLayout.EDGE (on the smallest screen, at least inside it); the block's middle
	 * near the blade's centroid; every blade of a class at the same sizes; the lines evenly spaced.
	 */
	@Test
	void everyBladeKeepsTheRule() {
		List<String> out = new ArrayList<>();
		for (float[] s : screens()) {
			Map m = Kit.gui(s);
			float sc = m.scale();
			String tag = s[0] + "x" + s[1] + "@" + s[2];
			Ctx c = Kit.ctx(Kit.key("nuke"));
			c.fired = new int[Catalog.lasers().size()];
			for (int i = 0; i < c.fired.length; i++) {
				c.fired[i] = i % 3 == 0 ? 1 : 0;
			}
			Uplink u = Uplink.open(c, m, Kit.FONT);
			// (a screen the game gives at 1280 x 720: its blades may be too small for the room kept from their edges)
			boolean small = Math.min(s[0] * s[2], s[1] * s[2] * 16f / 9f) < 1400f;
			for (int g = 0; g < Catalog.CLASSES.length; g++) {
				u.setGroup(g, 1f);
				List<Shape> shapes = Kit.settle(u, c, m, Kit.background(m));
				bladeRule(u, shapes, tag + " " + Catalog.CLASSES[g], small, out);
				for (int i : Catalog.members(g)) {
					shapes = Kit.settle(u, c, m, Kit.atBlade(u, i));
					bladeRule(u, shapes, tag + " " + Catalog.lasers().get(i).key() + " pointed", small, out);
				}
			}
		}
		clean(out);
	}

	private static boolean whole(float v) {
		return Math.abs(v - Math.round(v)) < 2e-3f;
	}

	private static void bladeRule(Uplink u, List<Shape> shapes, String state, boolean small, List<String> out) {
		Map m = u.map;
		float sc = m.scale();
		float textSize = Float.NaN, iconSize = Float.NaN;
		for (Back.Wedge w : u.wedges) {
			float mid = (w.a0() + w.a1()) / 2f, half = (w.a1() - w.a0()) / 2f;
			float rc = BladeLayout.centroid(w.r0(), w.r1(), half);
			float gx = w.cx() + Geo.cos(mid) * rc, gy = w.cy() + Geo.sin(mid) * rc;
			List<Rect> parts = new ArrayList<>();
			Shape.Image icon = null;
			for (Shape sh : shapes) {
				if (sh instanceof Shape.Image im && im.name().endsWith("_icon")
						&& UplinkShotTest.inWedge(w, im.r().x() + im.r().w() / 2f, im.r().y() + im.r().h() / 2f)) {
					icon = im;
				}
			}
			if (icon == null) {
				out.add(state + ": a blade with no icon");
				continue;
			}
			String who = state + " " + icon.name().substring(icon.name().lastIndexOf('/') + 1);
			Rect ir = icon.r();
			parts.add(ir);
			if (!whole((ir.x() + m.w() / 2f) * sc) || !whole((ir.y() + m.h() / 2f) * sc) || !whole(ir.w() * sc) || !whole(ir.h() * sc)) {
				out.add(who + ": the icon off whole screen pixels " + ir);
			} else if (Math.round(ir.w() * sc) % BladeLayout.ICON_TEXELS != 0) {
				out.add(who + ": the icon " + ir.w() * sc + " screen pixels across, not a whole number a texel");
			}
			if (!Float.isNaN(iconSize) && Math.abs(iconSize - ir.w()) > 1e-3f) {
				out.add(who + ": an icon of another size than the class's others");
			}
			iconSize = ir.w();
			List<Lab> labs = new ArrayList<>();
			for (Lab l : u.labs) {
				if (l.back() == w) {
					labs.add(l);
					parts.add(l.rect());
					if (!whole((l.rect().x() + m.w() / 2f) * sc) || !whole((l.rect().y() + m.h() / 2f) * sc)) {
						out.add(who + ": \"" + l.text() + "\" off whole screen pixels " + l.rect());
					}
				}
			}
			if (labs.isEmpty()) {
				out.add(who + ": no name");
				continue;
			}
			// (the name's size: its first line's height)
			float ts = labs.get(0).rect().h();
			if (!Float.isNaN(textSize) && Math.abs(textSize - ts) > 1e-3f) {
				out.add(who + ": a name of another size than the class's others");
			}
			textSize = ts;
			// (evenly spaced: the gap between each line's foot and the next one's top the same, and the icon's gap over the name)
			float gap = Float.NaN;
			for (int k = 1; k < labs.size(); k++) {
				Rect a = labs.get(k - 1).rect(), b = labs.get(k).rect();
				float gk = b.y() - (a.y() + a.h());
				if (!Float.isNaN(gap) && Math.abs(gk - gap) > 1e-3f) {
					out.add(who + ": lines spaced unevenly (" + gap * sc + " and " + gk * sc + " screen pixels)");
				}
				gap = gk;
				if (Math.abs((a.x() + a.w() / 2f) - (b.x() + b.w() / 2f)) > 1f / sc + 1e-3f) {
					out.add(who + ": lines not centred on each other");
				}
			}
			if (labs.get(0).rect().y() < ir.y() + ir.h()) {
				out.add(who + ": the name not under the icon");
			}
			// (the block: how far inside the blade, and how far its middle is from the centroid)
			float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE, edge = Float.MAX_VALUE;
			for (Rect r : parts) {
				x0 = Math.min(x0, r.x());
				y0 = Math.min(y0, r.y());
				x1 = Math.max(x1, r.x() + r.w());
				y1 = Math.max(y1, r.y() + r.h());
				for (float[] q : new float[][] {{r.x(), r.y()}, {r.x() + r.w(), r.y()}, {r.x(), r.y() + r.h()}, {r.x() + r.w(), r.y() + r.h()}}) {
					edge = Math.min(edge, UplinkShotTest.edgeDist(w, q[0], q[1]));
				}
			}
			// (EDGE less a screen pixel: what is placed on whole pixels moves by up to half of one)
			float want = small ? -0.5f / sc : m.l(BladeLayout.EDGE) - 1f / sc;
			if (edge < want) {
				out.add(who + ": within " + edge * sc + " screen pixels of the blade's edge");
			}
			float off = Geo.hypot((x0 + x1) / 2f - gx, (y0 + y1) / 2f - gy);
			if (off > (small ? 0.5f : 0.4f) * (w.r1() - w.r0())) {
				out.add(who + ": the block's middle " + off * sc + " screen pixels from the blade's centroid");
			}
		}
	}
}
