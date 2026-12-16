package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Over the game (uplink/tests.rs's overlay tests): the loaded laser's mark, the charge ring and the countdown, a line said,
 * LOADING, and the line about the player's view settings, with the port's own words for it.
 */
class OverlayTest {
	private static float[][] sizes() {
		float[][] s = new float[Kit.SIZES.length + 1][];
		System.arraycopy(Kit.SIZES, 0, s, 0, Kit.SIZES.length);
		s[Kit.SIZES.length] = Kit.SMALLEST;
		return s;
	}

	/** A label's opacity (0 to 255) in what was drawn (the strongest, if it is there twice), or -1 if it is not there. */
	private static int says(List<Shape> shapes, String text) {
		int most = -1;
		for (Shape s : shapes) {
			if (s instanceof Shape.Label l && l.text().equals(text)) {
				most = Math.max(most, l.color() >>> 24);
			}
		}
		return most;
	}

	private static void check(Overlay o, Map m, String what) {
		Back screen = Geo.box(new Rect(m.left(), m.top(), m.w(), m.h()));
		List<Lab> labs = o.labs;
		for (int k = 0; k < labs.size(); k++) {
			Lab l = labs.get(k);
			assertTrue(l.back().holds(l.rect(), 0.6f), what + ": \"" + l.text() + "\" leaves its backing");
			assertTrue(screen.holds(l.rect(), 0f), what + ": \"" + l.text() + "\" off the screen");
			for (int q = k + 1; q < labs.size(); q++) {
				assertTrue(Geo.apart(l.rect(), labs.get(q).rect(), 0.3f), what + ": \"" + l.text() + "\" and \"" + labs.get(q).text() + "\" overlap");
			}
		}
	}

	/** The mark, the charge from nothing to full, the fire and NO TARGET IN RANGE: every frame sane, every label on its backing, for every laser's name, at every GUI size. */
	@Test
	void theOverlayIsCleanAtEveryGuiSize() {
		for (float[] s : sizes()) {
			Map m = Kit.gui(s);
			String tag = s[0] + "x" + s[1];
			for (int i = 0; i < Catalog.lasers().size(); i++) {
				Overlay o = new Overlay(Kit.FONT);
				o.far(Catalog.farNote(i, new Catalog.View(12, 0)));
				List<Shape> last = null;
				for (int k = 0; k < 40; k++) {
					last = o.frame(1f / 60f, i, true, null, m);
					Kit.validate(last, m, tag + " mark " + k);
					check(o, m, tag + " " + Catalog.lasers().get(i).key() + " mark " + k);
				}
				assertTrue(says(last, Catalog.lasers().get(i).title()) > 240);
				// (the countdown's words stand still as its dots count up: one box, the words' left where it was)
				float stood = Float.NaN;
				for (int n = 0; n <= 14; n++) {
					o.aim(n / 14f, "DESIGNATING " + ".".repeat(Math.min(1 + n / 4, Overlay.DOTS)), 0xFFE14D);
					for (int k = 0; k < 3; k++) {
						last = o.frame(1f / 60f, i, true, null, m);
						Kit.validate(last, m, tag + " charge");
						check(o, m, tag + " " + Catalog.lasers().get(i).key() + " charge " + n);
					}
					for (Shape sh : last) {
						if (sh instanceof Shape.Label l && l.text().startsWith("DESIGNATING")) {
							if (Float.isNaN(stood)) {
								stood = l.x();
							}
							assertEquals(stood, l.x(), tag + " charge " + n + ": the countdown's words moved");
						}
					}
					assertTrue(says(last, "TERRAIN DAMAGE") > 200 && says(last, "ON") > 200, "the land's state under the countdown");
				}
				o.fired();
				for (int k = 0; k < 50; k++) {
					Kit.validate(o.frame(1f / 60f, i, true, null, m), m, tag + " fired");
				}
				o.say("NO TARGET IN RANGE", 0xC9CED8);
				for (int k = 0; k < 160; k++) {
					last = o.frame(1f / 60f, i, false, null, m);
					Kit.validate(last, m, tag + " said");
					check(o, m, tag + " said " + k);
					if (k == 30) {
						assertTrue(says(last, "NO TARGET IN RANGE") > 240, "the line said");
						// (under the mark's name the land's state, unless the line about the view settings has its place for now)
						assertTrue(says(last, "OFF") > 150 || Catalog.farNote(i, new Catalog.View(12, 0)) != null, "the land's state under the mark");
					}
				}
				assertNull(o.said(), "the line gone after its seconds");
				for (int k = 0; k < 60; k++) {
					last = o.frame(1f / 60f, -1, false, null, m);
				}
				assertTrue(last.isEmpty(), tag + ": nothing left over the game with the designator put away (" + last.size() + " shapes)");
			}
		}
	}

	private static List<List<Shape>> loadFrames(Overlay o, Map m, int mark, int loading, float[] t, float seconds, boolean now) {
		List<List<Shape>> out = new ArrayList<>();
		for (int k = 0; k < Math.round(seconds * 60f); k++) {
			t[0] += 1f / 60f;
			List<Shape> sh = o.frame(1f / 60f, mark, true, loading >= 0 ? new Overlay.Load(loading, t[0], now) : null, m);
			Kit.validate(sh, m, "loading");
			out.add(sh);
		}
		return out;
	}

	/** A load of under a moment is never said; one of seconds names the laser with LOADING and a turning arc until the effects are ready, then gives the line back. */
	@Test
	void loadingIsSaidOnlyOfALoadThatLasts() {
		int nuke = Kit.key("nuke");
		for (float[] s : sizes()) {
			Map m = Kit.gui(s);
			for (int frames : new int[] {1, 5, 15, 20}) {
				Overlay o = new Overlay(Kit.FONT);
				float[] t = {0f};
				loadFrames(o, m, nuke, -1, t, 0.5f, false);
				t[0] = 0f;
				for (List<Shape> f : loadFrames(o, m, nuke, nuke, t, frames / 60f, false)) {
					assertEquals(-1, says(f, Overlay.LOADING), "a load of " + frames + " frames said LOADING");
				}
				for (List<Shape> f : loadFrames(o, m, nuke, -1, t, 0.5f, false)) {
					assertEquals(-1, says(f, Overlay.LOADING));
				}
			}
			for (int mark : new int[] {nuke, -1}) {
				Overlay o = new Overlay(Kit.FONT);
				float[] t = {0f};
				List<List<Shape>> sent = loadFrames(o, m, mark, nuke, t, 3f, false);
				List<Shape> last = sent.get(sent.size() - 1);
				assertEquals(255, says(last, Overlay.LOADING), "LOADING over the game, the mark " + (mark >= 0 ? "on" : "off"));
				assertTrue(says(last, "NUKE") >= 250, "the laser named");
				assertEquals(-1, says(last, "TERRAIN DAMAGE"), "one line at a time");
				check(o, m, "loading");
				// (the arc turns: its start moves from frame to frame)
				float a0 = arcStart(sent.get(100)), a1 = arcStart(sent.get(110));
				assertTrue(!Float.isNaN(a0) && !Float.isNaN(a1) && a0 != a1, "the ring's arc turns");
				// ready: LOADING out, and with the mark on the terrain line back
				t[0] = 0f;
				sent = loadFrames(o, m, mark, -1, t, 3f, false);
				last = sent.get(sent.size() - 1);
				assertEquals(-1, says(last, Overlay.LOADING), "LOADING left over");
				assertEquals(0f, o.loadO());
				if (mark >= 0) {
					assertTrue(says(last, "TERRAIN DAMAGE") > 190, "the mark back");
				} else {
					assertTrue(last.isEmpty(), "nothing left over the game");
				}
			}
			// the designator pressed: said at once
			Overlay o = new Overlay(Kit.FONT);
			float[] t = {0f};
			loadFrames(o, m, nuke, -1, t, 0.5f, false);
			t[0] = 0f;
			List<List<Shape>> sent = loadFrames(o, m, nuke, nuke, t, 0.2f, true);
			assertTrue(o.loadO() > 0.9f && says(sent.get(sent.size() - 1), Overlay.LOADING) > 200, "LOADING a fifth of a second after the press");
		}
	}

	/** Where the loading ring's arc starts (the sector that is not a whole ring), or NaN. */
	private static float arcStart(List<Shape> shapes) {
		for (Shape s : shapes) {
			if (s instanceof Shape.Sector sec && sec.end() - sec.start() < Geo.TAU - 0.01f) {
				return sec.start();
			}
		}
		return Float.NaN;
	}

	/**
	 * The mark says what the player's view settings won't show of a laser newly loaded, in the terrain line's place, for
	 * FAR_SECS and then gives the line back; the countdown says it under its words while the designator is held; and nothing
	 * with settings that show the strike.
	 */
	@Test
	void theMarkSaysWhatTheSettingsWontShowForAFewSeconds() {
		int fold = Kit.key("fold"), plasma = Kit.key("plasma");
		for (float[] s : sizes()) {
			Map m = Kit.gui(s);
			Overlay o = new Overlay(Kit.FONT);
			Catalog.Far far = Catalog.farNote(fold, new Catalog.View(12, 0));
			assertEquals(Catalog.Far.NEEDED, far);
			o.far(far);
			int shown = 0;
			List<Shape> last = null;
			for (int k = 0; k < 60 * (Overlay.FAR_SECS + 4f); k++) {
				last = o.frame(1f / 60f, fold, true, null, m);
				Kit.validate(last, m, "far");
				check(o, m, s[0] + " far " + k);
				int said = says(last, far.label()), terrain = says(last, "TERRAIN DAMAGE");
				assertTrue(said < 8 || terrain < 8, "frame " + k + ": the words over the terrain line");
				if (said > 200) {
					shown++;
				}
			}
			float secs = shown / 60f;
			assertTrue(secs >= Overlay.FAR_SECS - 0.4f && secs <= Overlay.FAR_SECS + 0.4f, "shown for " + secs + " s after the load");
			assertTrue(says(last, "TERRAIN DAMAGE") > 150, "the terrain line not back");
			assertEquals(-1, says(last, far.label()));
			// (held: under the countdown's words, for as long as it is)
			o.aim(0.5f, "ATTUNING ..", 0xC060E8);
			for (int k = 0; k < 40; k++) {
				last = o.frame(1f / 60f, fold, true, null, m);
				check(o, m, s[0] + " far charge " + k);
			}
			assertTrue(says(last, far.label()) > 240 && says(last, "ATTUNING ..") > 240);
			o.aimOff();
			// a laser the settings show: nothing said
			o.far(Catalog.farNote(plasma, new Catalog.View(12, 0)));
			for (int k = 0; k < 120; k++) {
				last = o.frame(1f / 60f, plasma, true, null, m);
				assertEquals(-1, says(last, far.label()) > 8 && k > 60 ? 0 : -1, "frame " + k);
			}
			assertNotNull(last);
		}
	}
}
