package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The plate's key hint (the port's own, not in Horizon's overlay): the key that opens the wheel on a keycap with LASERS under
 * it, at the plate's right end while the mark shows; gone while the Override charges; none when the key is unbound, the plate
 * then exactly as Horizon's (UplinkGoldenTest holds that one to the Rust).
 */
class OverlayKeyHintTest {
	private static final float[][] SIZES = {{640f, 360f, 4f}, {1280f, 720f, 2f}, Kit.SMALLEST, {2560f, 1366f, 4f}};

	private static List<Shape> run(Overlay o, int n, int mark, boolean terrain, Overlay.Load load, Map m) {
		List<Shape> last = null;
		for (int k = 0; k < n; k++) {
			last = o.frame(1f / 60f, mark, terrain, load, m);
		}
		return last;
	}

	private static Lab lab(Overlay o, String text) {
		for (Lab l : o.labs) {
			if (l.text().equals(text)) {
				return l;
			}
		}
		return null;
	}

	private static boolean inside(Rect r, Rect in) {
		return r.x() >= in.x() - 0.01f && r.y() >= in.y() - 0.01f && r.x() + r.w() <= in.x() + in.w() + 0.01f && r.y() + r.h() <= in.y() + in.h() + 0.01f;
	}

	private static boolean apart(Rect a, Rect b) {
		return a.x() + a.w() <= b.x() + 0.01f || b.x() + b.w() <= a.x() + 0.01f || a.y() + a.h() <= b.y() + 0.01f || b.y() + b.h() <= a.y() + 0.01f;
	}

	@Test
	void noKeyLeavesThePlateAsHorizons() {
		for (float[] s : SIZES) {
			Map m = Kit.gui(s);
			int nuke = Kit.key("nuke");
			Overlay a = new Overlay(Kit.FONT), b = new Overlay(Kit.FONT);
			b.keyHint(null);
			assertEquals(run(a, 90, nuke, true, null, m), run(b, 90, nuke, true, null, m));
			b.keyHint("  ");
			assertEquals(run(a, 5, nuke, true, null, m), run(b, 5, nuke, true, null, m));
		}
	}

	@Test
	void theHintSitsOnThePlateClearOfEverythingElse() {
		for (String key : new String[] {"R", "G", "LEFT ALT", "MOUSE BUTTON 4"}) {
			for (float[] s : SIZES) {
				Map m = Kit.gui(s);
				String what = key + " at " + (int) s[0] + "x" + (int) s[1] + "@" + (int) s[2];
				int nuke = Kit.key("nuke"), fold = Kit.key("fold");
				Overlay bare = new Overlay(Kit.FONT);
				run(bare, 90, nuke, true, null, m);
				Overlay o = new Overlay(Kit.FONT);
				o.keyHint(key);
				List<Shape> shapes = run(o, 90, nuke, true, null, m);
				Kit.validate(shapes, m, what);
				Lab k = lab(o, key), h = lab(o, Overlay.HINT), name = lab(o, Catalog.lasers().get(nuke).title()), terr = lab(o, "TERRAIN DAMAGE"), on = lab(o, "ON");
				assertNotNull(k, what);
				assertNotNull(h, what);
				assertTrue(o.plate.w() > bare.plate.w(), what + ": the plate makes room for it");
				assertEquals(bare.plate.h(), o.plate.h(), 1e-4f, what + ": and keeps its height");
				for (Lab l : new Lab[] {k, h, name, terr, on}) {
					assertTrue(inside(l.rect(), o.plate), what + ": " + l.text() + " on the plate");
				}
				for (Lab l : new Lab[] {name, terr, on}) {
					assertTrue(apart(l.rect(), k.rect()) && apart(l.rect(), h.rect()), what + ": " + l.text() + " clear of the hint");
				}
				assertTrue(k.rect().y() + k.rect().h() <= h.rect().y() + 0.01f, what + ": the key over its word");
				// (the keycap round the key, on the plate)
				Shape.Rounded cap = null;
				for (Shape sh : shapes) {
					if (sh instanceof Shape.Rounded r && r.r().w() < o.plate.w() / 2f) {
						cap = r;
					}
				}
				assertNotNull(cap, what + ": a keycap");
				assertTrue(inside(k.rect(), cap.r()) && inside(cap.r(), o.plate), what + ": the key in its cap, the cap on the plate");
				// while it charges: gone (the countdown says what it does), and nothing moves
				Rect plate = o.plate;
				o.aim(0.5f, "DESIGNATING ..", Catalog.lasers().get(nuke).rgb());
				run(o, 60, nuke, true, null, m);
				assertNull(lab(o, key), what + ": no hint while charging");
				assertNull(lab(o, Overlay.HINT), what);
				assertEquals(plate, o.plate, what + ": the plate stands still for the charge");
				o.aimOff();
				run(o, 60, nuke, true, null, m);
				assertNotNull(lab(o, key), what + ": back once let go");
				// the far terrain's line: clear of it, the plate widening for both
				o.far(Catalog.Far.RECOMMENDED);
				run(o, 120, fold, true, null, m);
				Lab far = lab(o, Catalog.Far.RECOMMENDED.label());
				assertNotNull(far, what);
				assertTrue(inside(far.rect(), o.plate) && apart(far.rect(), lab(o, key).rect()) && apart(far.rect(), lab(o, Overlay.HINT).rect()), what + ": the far line clear of the hint");
				// LOADING: the hint stays (the wheel opens while it loads), clear of it
				o.far(null);
				run(o, 400, fold, true, null, m);
				float t = 0f;
				for (int n = 0; n < 120; n++) {
					t += 1f / 60f;
					o.frame(1f / 60f, fold, true, new Overlay.Load(fold, t, false), m);
				}
				Lab ld = lab(o, Overlay.LOADING);
				assertNotNull(ld, what);
				assertTrue(apart(ld.rect(), lab(o, key).rect()) && apart(ld.rect(), lab(o, Overlay.HINT).rect()), what + ": LOADING clear of the hint");
			}
		}
	}

	@Test
	void noHintWithoutTheMark() {
		// (LOADING for a laser picked while something else is in hand: the key does nothing then, so no hint)
		Map m = Kit.gui(new float[] {1280f, 720f, 2f});
		int nuke = Kit.key("nuke");
		Overlay o = new Overlay(Kit.FONT);
		o.keyHint("R");
		float t = 0f;
		for (int n = 0; n < 120; n++) {
			t += 1f / 60f;
			o.frame(1f / 60f, -1, true, new Overlay.Load(nuke, t, false), m);
		}
		assertNotNull(lab(o, Overlay.LOADING));
		assertNull(lab(o, "R"));
		assertNull(lab(o, Overlay.HINT));
	}
}
