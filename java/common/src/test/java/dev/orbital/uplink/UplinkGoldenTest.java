package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.UplinkState.Hit;
import dev.orbital.uplink.UplinkState.HitAt;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The port against the Rust itself: the wheel and the overlay played through the same states with the same stand-in font,
 * every shape of every frame held to what Horizon 0.5.19's own code gave (`uplink/frames.txt.gz`, `overlay.txt.gz`, written by
 * the Rust test tools/uplink/java_golden.rs.txt). With Horizon's words for the view settings, which the port says
 * differently (Catalog.FAR_WORDS), its hand-modelled target views (Diagram.OLD) and its placement of the blades' icons and
 * names (Uplink.HORIZON_BLADES: the port lays them out by BladeLayout's rule, the owner 2026-12-12).
 */
class UplinkGoldenTest {
	// (Horizon's frames are of its 26 lasers, the Unloading and the Orrery with them: every laser of the port)
	@org.junit.jupiter.api.BeforeAll
	static void horizons() {
		Kit.horizonsLasers();
		// (Horizon's frames draw Horizon's own hand-modelled target views: the port's measured ones, its default since
		// 2026-12-02, would differ in every frame that shows a laser's view, by design)
		Diagram.use(Diagram.OLD);
		// (and Horizon's placement of each blade's icon and name: the port's own, BladeLayout since 2026-12-12, puts them
		// elsewhere by design; UplinkLayoutTest holds it to its rule)
		Uplink.HORIZON_BLADES = true;
	}

	@org.junit.jupiter.api.AfterAll
	static void every() {
		Kit.everyLaser();
		Diagram.use(null);
		Uplink.HORIZON_BLADES = false;
	}

	private static String[] farWords;

	@BeforeAll
	static void asHorizon() {
		farWords = Catalog.FAR_WORDS;
		Catalog.FAR_WORDS = Catalog.HORIZON_FAR_WORDS;
	}

	@AfterAll
	static void asThePort() {
		Catalog.FAR_WORDS = farWords;
	}

	private record Got(String name, List<Shape> shapes, List<HitAt> hits) {}

	private static void frame(List<Got> out, String name, Uplink u, Ctx c, Map m, float[] cur) {
		Kit.settle(u, c, m, cur);
		List<Shape> shapes = u.frame(1f / 60f, c, m, cur[0], cur[1]);
		out.add(new Got(name, shapes, new ArrayList<>(u.hits())));
	}

	private static String rowName(UplinkState.Row r, int laser) {
		return switch (r) {
			case SOUND -> "Sound(" + Wheel.soundOf(Catalog.lasers().get(laser).key()) + ")";
			case KNOCK -> "Knock";
			case FOLLOW -> "Follow";
			case IMPACT -> "Impact";
			case FLASH -> "Flash";
			case CREASE -> "Crease";
			case WORM -> "Worm";
			case VERSION -> "Version";
			case STEER -> "Steer";
			case APPROACH -> "Approach";
			case ARRIVAL -> "Arrival";
			case COLOUR -> "Colour";
		};
	}

	/** A hit as the Rust's Debug says it (the bar without its numbers). */
	private static String hitName(Hit h) {
		return switch (h) {
			case Hit.Terrain t -> "Terrain";
			case Hit.Settings t -> "Settings";
			case Hit.Stop t -> "Stop";
			case Hit.Arrow a -> "Arrow(" + a.dir() + ")";
			case Hit.Opt o -> "Opt(" + rowName(o.row(), o.i()) + ", " + o.k() + ", " + Catalog.lasers().get(o.i()).key() + ")";
			case Hit.Back t -> "Back";
			case Hit.Sheet t -> "Sheet";
			case Hit.SheetTerrain t -> "SheetTerrain(" + t.on() + ")";
			case Hit.SheetQuality t -> "SheetQuality(" + t.q() + ")";
			case Hit.SheetPanel t -> "SheetPanel(" + t.on() + ")";
			case Hit.FlyBar t -> "FlyBar";
			case Hit.FlyField t -> "FlyField";
			case Hit.SeedField t -> "SeedField";
			case Hit.SeedLock t -> "SeedLock(" + t.on() + ")";
			case Hit.Plate t -> "Plate";
			// (the port's own THIS PC rows: never on Horizon's wheel, whose context has no PC)
			case Hit.SheetApply t -> "SheetApply(" + t.q() + ")";
			case Hit.SheetTest t -> "SheetTest";
			case Hit.SheetAskAgain t -> "SheetAskAgain"; // [warn] (the port's own; not in Horizon's frames)
			case Hit.WarnLoad t -> "WarnLoad";
			case Hit.WarnAsk t -> "WarnAsk(" + t.on() + ")";
			case Hit.SheetFarLand t -> "SheetFarLand(" + t.k() + ")"; // (the port's own; not in Horizon's frames)
			case Hit.SheetFoldEarly t -> "SheetFoldEarly(" + t.k() + ")"; // [auto] (the port's own; not in Horizon's frames)
			case Hit.Cloud t -> "Cloud(" + t.forGood() + ")"; // (the port's own clouds note; not in Horizon's frames)
			case Hit.Panel t -> "Panel"; // (the port's own panels on the main view; not in Horizon's frames)
		};
	}

	private static List<Got> play(float[] s) {
		Map m = Kit.gui(s);
		boolean full = s[0] == 640f;
		List<Got> out = new ArrayList<>();
		Ctx c = Kit.ctx(Kit.key("nuke"));
		c.fired = new int[Catalog.lasers().size()];
		c.fired[Kit.key("nuke")] = 3;
		c.fired[Kit.key("plasma")] = 12;
		Uplink u = Uplink.open(c, m, Kit.FONT);
		float[] bg = Kit.background(m);
		frame(out, "open nuke", u, c, m, bg);
		for (int g = 0; g < Catalog.CLASSES.length; g++) {
			u.setGroup(g, 1f);
			frame(out, "class " + Catalog.CLASSES[g], u, c, m, bg);
			if (full || g == 1) {
				for (int i : Catalog.members(g)) {
					frame(out, "pointed " + Catalog.lasers().get(i).key(), u, c, m, Kit.atBlade(u, i));
				}
				frame(out, "class " + Catalog.CLASSES[g] + " again", u, c, m, bg);
			}
		}
		c.striking = true;
		c.terrain = false;
		frame(out, "striking", u, c, m, bg);
		Kit.clickOn(u, c, UplinkState.H_SETTINGS);
		frame(out, "settings", u, c, m, bg);
		// (a laser with three rows loaded, its effects being built, the settings short)
		c = Kit.ctx(Kit.key("mothership"));
		c.loading = 5f;
		c.view = new Catalog.View(12, 0);
		c.knock = false;
		c.approach = 2;
		c.arrival = 1;
		c.colour = 3;
		u = Uplink.open(c, m, Kit.FONT);
		frame(out, "mothership loading", u, c, m, bg);
		Ctx c2 = Kit.ctx(Kit.key("fold"));
		c2.view = new Catalog.View(12, 0);
		c2.pattern = 1;
		c2.impact = 2;
		u = Uplink.open(c2, m, Kit.FONT);
		frame(out, "fold far", u, c2, m, bg);
		// (the wheel a quarter of a second in: the motion itself)
		Ctx c3 = Kit.ctx(Kit.key("rod"));
		u = Uplink.open(c3, m, Kit.FONT);
		for (int k = 0; k < 14; k++) {
			u.frame(1f / 60f, c3, m, bg[0], bg[1]);
		}
		out.add(new Got("opening rod", u.frame(1f / 60f, c3, m, bg[0], bg[1]), null));
		return out;
	}

	@Test
	void theWheelsFramesAreTheRusts() {
		List<Kit.Frame> rust = Kit.frames("frames.txt.gz");
		List<String> bad = new ArrayList<>();
		int at = 0, shapes = 0;
		for (float[] s : new float[][] {{640f, 360f, 4f}, {1280f, 720f, 2f}, Kit.SMALLEST}) {
			for (Got g : play(s)) {
				Kit.Frame r = rust.get(at++);
				String what = (int) s[0] + "x" + (int) s[1] + "@" + (int) s[2] + " " + g.name();
				assertEquals(r.name(), g.name(), what);
				assertEquals(r.gui()[0], s[0]);
				bad.addAll(Kit.differ(what, r.shapes(), g.shapes()));
				shapes += g.shapes().size();
				if (g.hits() == null) {
					continue;
				}
				List<String> mine = new ArrayList<>();
				for (HitAt h : g.hits()) {
					if (h.back() instanceof Back.Box b) {
						mine.add(b.b().x() + " " + b.b().y() + " " + b.b().w() + " " + b.b().h() + " " + hitName(h.hit()));
					}
				}
				if (mine.size() != r.hits().size()) {
					bad.add(what + ": " + mine.size() + " places to click, the Rust's " + r.hits().size());
					continue;
				}
				for (int k = 0; k < mine.size(); k++) {
					String[] a = mine.get(k).split(" ", 5), b = r.hits().get(k).split(" ", 5);
					// (a laser by its key: the Rust says its place in its own list)
					if (b[4].startsWith("Opt(")) {
						int cut = b[4].lastIndexOf(' ') + 1;
						b[4] = b[4].substring(0, cut) + Kit.rustOrder().get(Integer.parseInt(b[4].substring(cut, b[4].length() - 1))) + ")";
					}
					boolean ok = b[4].startsWith(a[4].equals("FlyBar") ? "FlyBar(" : a[4]) && (a[4].equals("FlyBar") || a[4].equals(b[4]));
					for (int q = 0; q < 4; q++) {
						ok &= Math.abs(Float.parseFloat(a[q]) - Float.parseFloat(b[q])) <= Kit.NEAR;
					}
					if (!ok) {
						bad.add(what + ": a click lands on " + mine.get(k) + ", the Rust's " + r.hits().get(k));
						break;
					}
				}
			}
		}
		assertEquals(rust.size(), at, "frames played");
		assertTrue(shapes > 20000, shapes + " shapes compared");
		// (the Plasma was remade for Java alone: its crater and its length on the plate are its own)
		// (and in test builds it has a VERSION row Horizon's has not)
		bad.removeIf(b -> b.contains("pointed plasma"));
		assertTrue(bad.isEmpty(), bad.size() + " differences:\n" + String.join("\n", bad.subList(0, Math.min(bad.size(), 40))));
	}

	private static List<Shape> run(Overlay o, int n, int mark, boolean terrain, Overlay.Load load, Map m) {
		List<Shape> last = null;
		for (int k = 0; k < n; k++) {
			last = o.frame(1f / 60f, mark, terrain, load, m);
		}
		return last;
	}

	@Test
	void theOverlaysFramesAreTheRusts() {
		List<Kit.Frame> rust = Kit.frames("overlay.txt.gz");
		List<String> bad = new ArrayList<>();
		int at = 0;
		for (float[] s : new float[][] {{640f, 360f, 4f}, {1280f, 720f, 2f}, Kit.SMALLEST}) {
			Map m = Kit.gui(s);
			int nuke = Kit.key("nuke"), fold = Kit.key("fold");
			Overlay o = new Overlay(Kit.FONT);
			List<Got> got = new ArrayList<>();
			got.add(new Got("mark", run(o, 90, nuke, true, null, m), null));
			o.aim(9f / 14f, "DESIGNATING ...", Catalog.lasers().get(nuke).rgb());
			got.add(new Got("charge", run(o, 60, nuke, true, null, m), null));
			o.fired();
			got.add(new Got("fired", run(o, 12, nuke, true, null, m), null));
			run(o, 90, nuke, true, null, m);
			o.say("NO TARGET IN RANGE", 0xC9CED8);
			got.add(new Got("said", run(o, 40, nuke, false, null, m), null));
			run(o, 200, nuke, false, null, m);
			float t = 0f;
			List<Shape> last = null;
			for (int k = 0; k < 120; k++) {
				t += 1f / 60f;
				last = o.frame(1f / 60f, nuke, false, new Overlay.Load(nuke, t, false), m);
			}
			got.add(new Got("loading", last, null));
			run(o, 200, nuke, false, null, m);
			o.far(Catalog.Far.RECOMMENDED);
			got.add(new Got("far", run(o, 120, fold, true, null, m), null));
			o.aim(0.5f, "ATTUNING ..", Catalog.lasers().get(fold).rgb());
			got.add(new Got("charge far", run(o, 60, fold, true, null, m), null));
			for (Got g : got) {
				Kit.Frame r = rust.get(at++);
				String what = (int) s[0] + "x" + (int) s[1] + "@" + (int) s[2] + " " + g.name();
				assertEquals(r.name(), g.name(), what);
				Kit.validate(g.shapes(), m, what);
				bad.addAll(Kit.differ(what, r.shapes(), g.shapes()));
			}
		}
		assertEquals(rust.size(), at, "frames played");
		assertTrue(bad.isEmpty(), bad.size() + " differences:\n" + String.join("\n", bad));
	}
}
