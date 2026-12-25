package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.uplink.Catalog.Effect;
import dev.orbital.uplink.Catalog.Far;
import dev.orbital.uplink.Catalog.View;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** catalog.rs's and diagram.rs's tests, and the table held to the Rust's own (`uplink/catalog.txt`). */
class CatalogTest {
	private static List<String> names(int cls) {
		List<String> out = new ArrayList<>();
		for (int i : Catalog.members(cls)) {
			out.add(Catalog.lasers().get(i).key());
		}
		return out;
	}

	/** Every laser's class, crater, flattened land, effects, footprint's reach, sight, length, range and name are Horizon 0.5.19's. */
	@Test
	void theTableIsTheRusts() {
		List<String> rust = Kit.lines("catalog.txt");
		int n = 0;
		for (String line : rust) {
			String[] w = line.split("\\|", -1);
			Laser l = Laser.byKey(w[0]);
			assertTrue(l != null && Catalog.indexOf(w[0]) >= 0, w[0] + " is on the wheel's list");
			Catalog.Entry e = Catalog.entry(w[0]);
			assertEquals(Integer.parseInt(w[1]), e.cls(), w[0] + "'s class");
			assertEquals(w[2], e.crater(), w[0] + "'s crater");
			assertEquals(Float.parseFloat(w[3]), e.flattens(), w[0] + " flattens");
			List<String> fx = new ArrayList<>();
			for (Effect f : e.effects()) {
				fx.add(f.label);
			}
			assertEquals(w[4], String.join(",", fx), w[0] + "'s effects");
			assertEquals(Float.parseFloat(w[5]), Catalog.marks(w[0]), w[0] + " marks");
			assertEquals(Float.parseFloat(w[6]), Catalog.sight(w[0]), w[0] + "'s sight");
			assertEquals(Float.parseFloat(w[7]), l.length(), w[0] + "'s length");
			assertEquals(Float.parseFloat(w[8]), l.range(), w[0] + "'s range");
			assertEquals(w[9], l.title(), w[0] + "'s name");
			// (Horizon's hand-modelled views were worked out from the catalog's numbers; the measured ones, the default, from the land)
			Diagram.use(Diagram.OLD);
			assertEquals(e.flattens(), Diagram.footprint(w[0]).flattens(), w[0] + ": the old diagram's flattened land is the catalog's");
			Diagram.use(null);
			n++;
		}
		assertEquals(26, n);
	}

	/** The Unloading (the port's 25th laser, in Horizon's branch with the Orrery since): its line, footprint and KNOCKBACK row, in EARTH. */
	@Test
	void theUnloadingHasItsOwnPlate() {
		Catalog.Entry e = Catalog.entry("unloading");
		assertEquals(Catalog.EARTH, e.cls());
		assertEquals("350 wide, to bedrock", e.crater());
		assertEquals(176f, e.flattens());
		assertEquals(List.of(Effect.CARRIES), List.of(e.effects()));
		// (both views draw the hole on the chunk grid as a region: Horizon's own, its furthest corner at 193.66 (catalog.rs's 193.7), and the measured one, the default)
		Diagram.use(Diagram.OLD);
		Diagram.Footprint f = Diagram.footprint("unloading");
		assertEquals(e.flattens(), f.flattens());
		assertEquals(Catalog.marks("unloading"), f.reach(), 0.1f);
		assertTrue(f.extras().stream().anyMatch(x -> x instanceof Diagram.Extra.Region), "the old table's hole is a region");
		Diagram.use(null);
		Diagram.Footprint m = Diagram.footprint("unloading");
		assertTrue(m.extras().stream().anyMatch(x -> x instanceof Diagram.Extra.Region), "the measured hole is a region");
		assertEquals(Catalog.marks("unloading"), m.reach(), 2f);
		assertTrue(UplinkState.knocks("unloading"));
		assertTrue(UplinkState.rows(Kit.key("unloading")).contains(UplinkState.Row.KNOCK));
		assertTrue(Catalog.members(Catalog.EARTH).contains(Kit.key("unloading")));
	}

	@Test
	void everyLaserHasItsOwnEntry() {
		for (Laser l : Catalog.lasers()) {
			// (a laser added after this round may fall to the default until it is given a line: only the lasers Horizon's dump has are held (all 26 now))
			if (Kit.lines("catalog.txt").stream().anyMatch(s -> s.startsWith(l.key() + "|"))) {
				assertNotEquals("?", Catalog.entry(l.key()).crater(), l.key() + " falls to the default");
			}
		}
		Catalog.Entry d = Catalog.entry("no-such-laser");
		assertEquals(Catalog.EARTH, d.cls());
		assertEquals("?", d.crater());
		assertEquals(0f, d.flattens());
		assertEquals(0, d.effects().length);
		assertEquals(0f, Catalog.marks("no-such-laser"));
		// (its target view: a plain disc, no extras)
		Diagram.Footprint f = Diagram.footprint("no-such-laser");
		assertTrue(f.extras().isEmpty());
		for (float r : f.rim()) {
			assertEquals(0f, r);
		}
		assertEquals(400f, Diagram.extent("no-such-laser"));
	}

	@Test
	void theClassesCoverEveryLaserOnce() {
		int[] seen = new int[Catalog.lasers().size()];
		for (int c = 0; c < Catalog.CLASSES.length; c++) {
			assertFalse(Catalog.members(c).isEmpty(), Catalog.CLASSES[c] + " is empty");
			for (int i : Catalog.members(c)) {
				seen[i]++;
			}
		}
		for (int s : seen) {
			assertEquals(1, s);
		}
		assertEquals(List.of("plasma", "godly", "blackhole", "planetkiller", "crystalbloom", "convergence"), names(Catalog.BEAMS));
		assertEquals(List.of("meteor", "mothership", "downfall", "rod", "skybreak", "sixstars", "orrery"), names(Catalog.ORBIT));
		assertEquals(List.of("payload", "nuke", "carpetbomb", "naughtylist"), names(Catalog.BOMBS));
		assertEquals(List.of("supercell", "hurricane", "tsunami"), names(Catalog.STORMS));
		// (a laser added later with no line of its own comes last in EARTH)
		assertEquals(List.of("sinkhole", "fold", "supervolcano", "worldeater", "earthquake", "colossi"), names(Catalog.EARTH).subList(0, 6));
	}

	/** The lasers noted, in the Rust's order of lasers (the port's list has a few the other way round; the classes come out the same). */
	private static List<String> noted(int render, int far, Far what) {
		List<String> out = new ArrayList<>();
		for (String key : Kit.rustOrder()) {
			if (Catalog.farNote(Kit.key(key), new View(render, far)) == what) {
				out.add(key);
			}
		}
		return out;
	}

	/** Which lasers the wheel says need the far terrain, and which it recommends it or a higher render distance for, with none, at render distances of 8, 12, 16 and 32 chunks. */
	@Test
	void theFarTerrainNotesAtEachRenderDistance() {
		for (int render : new int[] {2, 8, 12, 16, 32, 64}) {
			assertEquals(List.of("fold"), noted(render, 0, Far.NEEDED), "render distance " + render);
		}
		assertEquals(List.of("meteor", "downfall", "planetkiller", "crystalbloom", "sinkhole", "payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "supervolcano",
				"skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi", "unloading", "orrery"), noted(8, 0, Far.RECOMMENDED));
		assertEquals(List.of("meteor", "downfall", "planetkiller", "crystalbloom", "nuke", "rod", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater",
				"convergence", "earthquake", "sixstars", "colossi", "unloading"), noted(12, 0, Far.RECOMMENDED));
		assertEquals(List.of("downfall", "planetkiller", "nuke", "rod", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater", "earthquake", "sixstars",
				"colossi"), noted(16, 0, Far.RECOMMENDED));
		assertEquals(List.of("downfall", "hurricane", "tsunami", "supervolcano"), noted(32, 0, Far.RECOMMENDED));
		for (String key : new String[] {"plasma", "godly", "blackhole", "mothership"}) {
			assertNull(Catalog.farNote(Kit.key(key), new View(8, 0)), key);
		}
	}

	/** With the far terrain on and far enough nothing is said of any laser; with it on but short, only of the lasers it is short of. */
	@Test
	void goodSettingsSayNothing() {
		for (int render : new int[] {2, 8, 12, 32}) {
			View view = new View(render, 64);
			for (int i = 0; i < Catalog.lasers().size(); i++) {
				assertNull(Catalog.farNote(i, view), Catalog.lasers().get(i).key());
			}
		}
		assertEquals(List.of("downfall", "hurricane", "tsunami", "supervolcano"), noted(12, 32, Far.RECOMMENDED));
		assertTrue(noted(12, 32, Far.NEEDED).isEmpty());
		assertTrue(Catalog.anyFarNote(new View(12, 32)));
		int fold = Kit.key("fold");
		assertEquals(Far.NEEDED, Catalog.farNote(fold, new View(32, 16)));
		assertNull(Catalog.farNote(fold, new View(32, 26)));
		assertNull(Catalog.farNote(fold, null));
	}

	@Test
	void sightKeepsWithinTheRange() {
		for (Laser l : Catalog.lasers()) {
			float s = Catalog.sight(l.key());
			assertTrue(s >= 0f && s <= l.range(), l.key() + ": " + s);
		}
		assertTrue(Far.NEEDED.label().length() <= Catalog.FAR_LONGEST.label().length());
	}

	@Test
	void theEffectsFollowTheCode() {
		for (Laser l : Catalog.lasers()) {
			List<Effect> e = List.of(Catalog.entry(l.key()).effects());
			// (the lasers the wheel gives a KNOCKBACK switch: each pushes or carries the player)
			if (UplinkState.knocks(l.key())) {
				assertTrue(e.contains(Effect.PUSHES) || e.contains(Effect.CARRIES), l.key() + " has a KNOCKBACK switch");
			}
		}
		assertTrue(List.of(Catalog.entry("worldeater").effects()).contains(Effect.SWALLOWS));
		assertTrue(List.of(Catalog.entry("earthquake").effects()).contains(Effect.MOVES));
		assertEquals(0, Catalog.entry("payload").effects().length);
	}

	/** diagram.rs: the scale, the labelled rings, and everything of a footprint inside its view. */
	@Test
	void theTargetViewsAreToScale() {
		assertEquals(0.92f, Diagram.scale(400f), 1e-6f);
		assertEquals(0f, Diagram.scale(0f));
		float last = -1f;
		for (int b = 0; b <= 2000; b++) {
			float s = Diagram.scale(b);
			assertTrue(s > last, "" + b);
			last = s;
		}
		for (Laser l : Catalog.lasers()) {
			float e = Diagram.extent(l.key());
			assertEquals(0.92f, Diagram.scaleIn(e, e), 1e-6f);
			float[] m = Diagram.marks(e);
			assertEquals(e, m[m.length - 1], l.key());
			Diagram.Footprint f = Diagram.footprint(l.key());
			assertEquals(Diagram.RIM, f.rim().length);
			float far = Math.max(Math.max(f.reach(), f.flattens()), f.you());
			for (float r : f.rim()) {
				assertTrue(Float.isFinite(r) && r >= 0f, l.key() + ": rim " + r);
				far = Math.max(far, r);
			}
			assertTrue(f.reach() >= f.flattens() && f.you() > 0f, l.key());
			for (Diagram.Extra x : f.extras()) {
				switch (x) {
					case Diagram.Extra.Fill v -> far = Math.max(far, furthest(v.pts()));
					case Diagram.Extra.Line v -> far = Math.max(far, furthest(v.pts()));
					case Diagram.Extra.Region v -> {
						for (float[] lp : v.loops()) {
							far = Math.max(far, furthest(lp));
						}
					}
					case Diagram.Extra.Ring v -> far = Math.max(far, Geo.hypot(v.cx(), v.cy()) + v.r());
					case Diagram.Extra.Band v -> far = Math.max(far, v.b());
					case Diagram.Extra.Word v -> far = Math.max(far, Geo.hypot(v.x(), v.y()));
				}
			}
			assertTrue(far <= e + 0.5f, l.key() + ": " + far + " past " + e);
		}
		// (the strikes with a target view of their own, as the Rust draws them)
		assertEquals(72 + 1, Diagram.footprint("meteor").extras().size(), "the Meteor Storm's meteors and their ring");
		assertEquals(1200f, Diagram.extent("downfall"));
		assertEquals(500f, Diagram.extent("nuke"));
		assertEquals(600f, Diagram.extent("tsunami"));
		assertTrue(Diagram.footprint("plasma").shaft() && !Diagram.footprint("nuke").shaft());
	}

	private static float furthest(float[] pts) {
		float far = 0f;
		for (int i = 0; i < pts.length; i += 2) {
			far = Math.max(far, Geo.hypot(pts[i], pts[i + 1]));
		}
		return far;
	}
}
