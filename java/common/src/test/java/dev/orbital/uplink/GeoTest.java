package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Fonts;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Placed;
import dev.orbital.uplink.Geo.Rect;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** geo.rs's and wheel.rs's tests: the stage's measures, where a blade's icon and name go, text wrapped and fitted, the line cut. */
class GeoTest {
	// (Horizon's frames are of its 26 lasers, the Unloading and the Orrery with them: every laser of the port)
	@org.junit.jupiter.api.BeforeAll
	static void horizons() {
		Kit.horizonsLasers();
	}

	@org.junit.jupiter.api.AfterAll
	static void every() {
		Kit.everyLaser();
	}

	private static Placed place(Fonts fonts, Map m, int i, int j, int n, boolean unfired, float zp, boolean slow) {
		float r0 = m.l(Geo.BASE) + zp * m.l(Geo.GAP);
		String title = Catalog.lasers().get(i).title();
		float mid = Geo.rad(UplinkState.mid(j, n)), half = Geo.rad(UplinkState.half(n));
		return slow ? Geo.placeSlow(fonts, m, title, mid, half, r0, r0 + zp * m.l(Geo.BW), zp * m.l(48f), m.size(Geo.Font.BLADE), unfired ? Uplink.UNFIRED : null, m.size(Geo.Font.LOADED))
				: Geo.place(fonts, m, title, mid, half, r0, r0 + zp * m.l(Geo.BW), zp * m.l(48f), m.size(Geo.Font.BLADE), unfired ? Uplink.UNFIRED : null, m.size(Geo.Font.LOADED));
	}

	/** Every blade's icon and name where the Rust puts them: every laser, with the UNFIRED line and without, at three shares of the ring, at every GUI size. */
	@Test
	void everyBladeIsPlacedAsTheRusts() {
		List<String> rust = Kit.lines("place.txt.gz");
		int at = 0;
		List<String> bad = new ArrayList<>();
		float[][] sizes = new float[Kit.SIZES.length + 1][];
		System.arraycopy(Kit.SIZES, 0, sizes, 0, Kit.SIZES.length);
		sizes[Kit.SIZES.length] = Kit.SMALLEST;
		for (float[] s : sizes) {
			Map m = Kit.gui(s);
			Fonts fonts = new Fonts(Kit.FONT);
			fonts.at(m);
			for (int g = 0; g < Catalog.CLASSES.length; g++) {
				List<Integer> mem = Catalog.members(g);
				for (int j = 0; j < mem.size(); j++) {
					for (boolean unfired : new boolean[] {false, true}) {
						for (float zp : new float[] {1f, 0.75f, 0.625f}) {
							Placed p = place(fonts, m, mem.get(j), j, mem.size(), unfired, zp, false);
							String[] w = rust.get(at++).split(" \\| ");
							String[] head = w[0].split(" "), v = w[1].split(" ", 6);
							assertEquals(Catalog.lasers().get(mem.get(j)).key(), head[3]);
							boolean ok = String.join("/", p.lines()).equals(w[2]) && p.hasSub() == v[5].startsWith("Some");
							float[] mine = {p.ix(), p.iy(), p.nx(), p.ny(), p.size()};
							for (int k = 0; k < 5; k++) {
								ok &= Math.abs(mine[k] - Float.parseFloat(v[k])) <= 0.01f;
							}
							if (ok && p.hasSub()) {
								String[] sub = v[5].replace("Some((", "").replace("))", "").split(", ");
								ok = Math.abs(p.subY() - Float.parseFloat(sub[0])) <= 0.01f && Math.abs(p.subS() - Float.parseFloat(sub[1])) <= 0.001f;
							}
							if (!ok) {
								bad.add(w[0] + ": " + p + ", the Rust's " + w[1] + " | " + w[2]);
							}
							// (and the quick search answers what trying every offset does)
							Placed q = place(fonts, m, mem.get(j), j, mem.size(), unfired, zp, true);
							if (p.ix() != q.ix() || p.iy() != q.iy() || p.nx() != q.nx() || p.ny() != q.ny() || p.size() != q.size() || !p.lines().equals(q.lines())) {
								bad.add(w[0] + ": place gives " + p + ", trying every offset " + q);
							}
						}
					}
				}
			}
		}
		assertEquals(rust.size(), at);
		assertTrue(bad.isEmpty(), bad.size() + " blades:\n" + String.join("\n", bad.subList(0, Math.min(10, bad.size()))));
	}

	@Test
	void theStageFitsTheGui() {
		Map m = Map.of(640f, 360f, 4f);
		assertEquals(0.5f, m.u());
		assertEquals(50f, m.l(100f));
		// (text at whole screen pixels a font pixel, never under one)
		assertEquals(0.75f, m.size(1.5f));
		assertEquals(0.25f, m.size(0.1f));
		assertEquals(0.5f, m.smaller(0.75f));
		assertTrue(Float.isNaN(m.smaller(0.25f)));
		assertEquals((308f - 360f) * 0.5f, m.centreY());
		// (a tall, narrow GUI: the stage fitted whole by its width)
		assertEquals(0.25f, Map.of(320f, 240f, 2f).u());
		assertEquals(2f, Geo.round(1.5f));
		assertEquals(-2f, Geo.round(-1.5f));
		assertEquals(0xFF112233, Geo.argb(1f, 0x112233));
		assertEquals(0x80112233, Geo.argb(0.5f, 0x112233));
		assertEquals(0x40112233, Geo.fade(0x80112233, 0.5f));
		assertEquals(0xFF808080, Geo.mix(0xFF000000, 0xFFFFFFFF, 0.5f));
	}

	@Test
	void aBackingHoldsWhatLiesOnIt() {
		Back box = Geo.box(new Rect(0f, 0f, 10f, 10f));
		assertTrue(box.holds(new Rect(1f, 1f, 8f, 8f), 0f));
		assertFalse(box.holds(new Rect(5f, 5f, 8f, 8f), 0f));
		assertTrue(box.holds(new Rect(5f, 5f, 5.5f, 5f), 0.6f));
		Back circle = new Back.Circle(0f, 0f, 10f);
		assertTrue(circle.holds(new Rect(-5f, -5f, 10f, 10f), 0f));
		assertFalse(circle.holds(new Rect(-8f, -8f, 16f, 16f), 0f));
		assertTrue(circle.overlaps(new Rect(8f, -1f, 10f, 2f), 0f));
		assertFalse(circle.overlaps(new Rect(11f, -1f, 10f, 2f), 0f));
		// (a blade at the top, 30 degrees either way)
		Back wedge = new Back.Wedge(0f, 0f, 50f, 100f, Geo.rad(-120f), Geo.rad(-60f));
		assertTrue(wedge.holds(new Rect(-10f, -80f, 20f, 8f), 0f));
		assertFalse(wedge.holds(new Rect(-10f, -45f, 20f, 8f), 0f));
		assertFalse(wedge.holds(new Rect(40f, -80f, 20f, 8f), 0f));
		assertTrue(Geo.apart(new Rect(0f, 0f, 5f, 5f), new Rect(5f, 0f, 5f, 5f), 0f));
		assertFalse(Geo.apart(new Rect(0f, 0f, 5f, 5f), new Rect(4f, 0f, 5f, 5f), 0f));
	}

	@Test
	void namesAreSetOnOneLineOrTwo() {
		assertEquals(List.of(List.of("NUKE")), Geo.nameLines("NUKE"));
		// (split where the longer half is shortest, the first such space)
		assertEquals(List.of(List.of("ROD FROM GOD"), List.of("ROD", "FROM GOD")), Geo.nameLines("ROD FROM GOD"));
		assertEquals(List.of(List.of("THE SKY BREAKS"), List.of("THE SKY", "BREAKS")), Geo.nameLines("THE SKY BREAKS"));
		assertEquals(List.of("SUPER-", "VOLCANO"), Geo.hyphenated("SUPERVOLCANO"));
		assertEquals(List.of("EARTH-", "QUAKE"), Geo.hyphenated("EARTHQUAKE"));
		assertNull(Geo.hyphenated("NUKE"));
	}

	@Test
	void textIsWrappedAndFitted() {
		Map m = Kit.gui(new float[] {640f, 360f, 4f});
		Fonts fonts = new Fonts(Kit.FONT);
		fonts.at(m);
		String text = Catalog.HORIZON_FAR_WORDS[1];
		// (wide enough: one line; narrow: at its spaces, never more than three lines, the last taking what is left)
		assertEquals(List.of(text), Geo.wrap(fonts, text, 1000f, 0.5f));
		List<String> two = Geo.wrap(fonts, text, 100f, 0.5f);
		assertEquals(2, two.size());
		assertEquals(text, String.join(" ", two));
		for (String line : two) {
			assertTrue(fonts.width(line, 0.5f) <= 100f, line);
		}
		List<String> three = Geo.wrap(fonts, text, 30f, 0.5f);
		assertEquals(Geo.WRAP_LINES, three.size());
		assertEquals(text, String.join(" ", three));
		// (fitted: the largest size at which it takes one line, else wrapped at the smallest)
		assertEquals(1f, Geo.fit(fonts, m, "WORLD EATER", 100f, 1f).size());
		Geo.Fit f = Geo.fit(fonts, m, "WORLD EATER", 40f, 1f);
		assertEquals(1, f.lines().size());
		assertEquals(0.5f, f.size());
		assertEquals(List.of("WORLD", "EATER"), Geo.fit(fonts, m, "WORLD EATER", 12f, 1f).lines());
	}

	/** The strike line less its parts over the settings' rows. */
	@Test
	void aLineIsCutWhereItCrosses() {
		List<Rect> none = List.of();
		assertEquals(1, TargetView.cut(0f, 0f, 100f, 0f, none, 3f).size());
		List<float[]> two = TargetView.cut(0f, 0f, 100f, 0f, List.of(new Rect(40f, -5f, 20f, 10f)), 3f);
		assertEquals(2, two.size());
		assertEquals(40f, two.get(0)[2], 1e-4f);
		assertEquals(60f, two.get(1)[0], 1e-4f);
		// (a piece shorter than the least is left out; a line wholly over a row leaves nothing)
		assertEquals(1, TargetView.cut(0f, 0f, 100f, 0f, List.of(new Rect(2f, -5f, 58f, 10f)), 3f).size());
		assertTrue(TargetView.cut(10f, 0f, 20f, 0f, List.of(new Rect(0f, -5f, 50f, 10f)), 3f).isEmpty());
		assertTrue(TargetView.cut(0f, 0f, 0f, 0f, none, 3f).isEmpty());
		// (a line that misses the row is left whole)
		assertEquals(1, TargetView.cut(0f, 20f, 100f, 20f, List.of(new Rect(40f, -5f, 20f, 10f)), 3f).size());
	}

	/** wheel.rs's `flying_speed_and_seed_fields`. */
	@Test
	void flyingSpeedAndSeedFields() {
		assertEquals(1f, Wheel.barSpeed(-0.1f));
		assertEquals(Wheel.BAR_MAX, Wheel.barSpeed(1.1f));
		float last = 0f;
		for (int k = 0; k <= 100; k++) {
			float v = Wheel.barSpeed(k / 100f);
			assertTrue(v >= last);
			last = v;
		}
		assertTrue(Wheel.barSpeed(0.25f) <= 3f);
		for (float m : new float[] {1f, 2f, 5f, 10f, 20f, 40f}) {
			assertEquals(m, Wheel.barSpeed(Wheel.barPlace(m)));
		}
		assertEquals(1f, Wheel.barPlace(500f));
		assertEquals(12f, Wheel.parseSpeed("12"));
		assertEquals(2.5f, Wheel.parseSpeed("2.5x"));
		assertEquals(0.25f, Wheel.parseSpeed(" 0.25 "));
		assertEquals(Wheel.FLY_MAX, Wheel.parseSpeed("5000"));
		for (String bad : new String[] {"", ".", "0", "-3", "abc", "NaN", "inf"}) {
			assertNull(Wheel.parseSpeed(bad), bad);
		}
		assertEquals("12x", Wheel.speedLabel(12f));
		assertEquals("2.5x", Wheel.speedLabel(2.5f));
		assertEquals("0.25x", Wheel.speedLabel(0.25f));
		assertEquals("1000x", Wheel.speedLabel(1000f));
		String field = Wheel.typeInto("", "1a2.5x");
		assertEquals("12.5", field);
		assertEquals(Wheel.FIELD_CHARS, Wheel.typeInto(field, "123456").length());
		assertEquals("456", Wheel.typeSeed("", "4a.5678"));
		assertEquals(1, Wheel.soundOf("nuke"));
		assertEquals(-1, Wheel.soundOf("rod"));
	}
}
