package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.uplink.PcFit.Fit;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** This PC's fit (the port's own): the score to QUALITY, the lasers badged and warned of, the guess from a card's name, the plate's notes. */
class PcFitTest {
	private static List<String> keys() {
		List<String> out = new ArrayList<>();
		for (Laser l : Catalog.lasers()) {
			out.add(l.key());
		}
		return out;
	}

	@Test
	void everyLaserHasAMeasuredCost() {
		for (String k : keys()) {
			assertTrue(PcFit.refMs(k) != 16f || k.equals("__"), k + " has no reference time (the table's default)");
		}
	}

	@Test
	void theScoreGivesTheQualityRecommended() {
		assertEquals(-1, PcFit.recommend(Float.NaN));
		assertEquals(PcFit.FULL, PcFit.recommend(400f));
		assertEquals(PcFit.FULL, PcFit.recommend(200f));
		assertEquals(PcFit.FAST, PcFit.recommend(199.9f));
		// (the reference, an RTX 4070 SUPER at 2560 x 1366, where the owner plays FAST)
		assertEquals(PcFit.FAST, PcFit.recommend(100f));
		assertEquals(PcFit.FAST, PcFit.recommend(40f));
		assertEquals(PcFit.PERFORMANCE, PcFit.recommend(39.9f));
		assertEquals(PcFit.PERFORMANCE, PcFit.recommend(5f));
	}

	@Test
	void qualityIsNeverRaisedOrChangedByItself() {
		// (the first test on a fresh install only lowers QUALITY: a weak PC to PERFORMANCE; a strong one stays on FAST, FULL recommended)
		assertEquals(-1, PcFit.firstPick(PcFit.FULL, PcFit.FAST));
		assertEquals(-1, PcFit.firstPick(PcFit.FAST, PcFit.FAST));
		assertEquals(PcFit.PERFORMANCE, PcFit.firstPick(PcFit.PERFORMANCE, PcFit.FAST));
		assertEquals(-1, PcFit.firstPick(-1, PcFit.FAST));
		// (a file without the qualitytouched line is from before the test: its QUALITY, FAST included, is the player's)
		assertTrue(PcFit.qualityChosen(null));
		assertTrue(PcFit.qualityChosen("1"));
		assertFalse(PcFit.qualityChosen("0"));
		// (FULL, not chosen, a test kept: the 2026-12-07 build's first test raised it; FULL the player chose, or no test, stays)
		assertTrue(PcFit.oldFirstPickToFull(true, "0", true));
		assertFalse(PcFit.oldFirstPickToFull(true, "1", true));
		assertFalse(PcFit.oldFirstPickToFull(true, null, true));
		assertFalse(PcFit.oldFirstPickToFull(true, "0", false));
		assertFalse(PcFit.oldFirstPickToFull(false, "0", true));
	}

	@Test
	void theFactorCarriesTheCardAndTheScreen() {
		assertEquals(1f, PcFit.factor(0.7, PcFit.REF_PIXELS, 0.7), 1e-5f);
		assertEquals(0.5f, PcFit.factor(0.7, PcFit.REF_PIXELS / 2, 0.7), 1e-5f);
		assertEquals(3f, PcFit.factor(2.1, PcFit.REF_PIXELS, 0.7), 1e-5f);
		assertEquals(100f, PcFit.score(1f), 1e-4f);
		assertTrue(Float.isNaN(PcFit.factor(Double.NaN, PcFit.REF_PIXELS, 0.7)));
		assertEquals(2f, PcFit.factorOfSpeed(0.5f, PcFit.REF_PIXELS), 1e-5f);
	}

	@Test
	void theReferenceWarnsOfNothingAndBadgesOnlyTheHeaviest() {
		for (String k : keys()) {
			Fit f = PcFit.fit(k, 1f, false);
			assertTrue(f != Fit.WARN, k + " warned of on the reference");
			boolean heavy = PcFit.refMs(k) >= PcFit.STUTTER_MS;
			assertEquals(heavy ? Fit.STUTTER : Fit.OK, f, k);
		}
		assertEquals(Fit.STUTTER, PcFit.fit("fold", 1f, false));
		assertEquals(Fit.OK, PcFit.fit("nuke", 1f, false));
	}

	@Test
	void aMediumPcBadgesButNeverWarns() {
		// (a GTX 1060 at 1080p is about here: score 50)
		for (String k : keys()) {
			Fit f = PcFit.fit(k, 2f, false);
			assertTrue(f != Fit.WARN, k + " warned of on a medium PC");
			if (PcFit.cost(k) == PcFit.Cost.HEAVY) {
				assertEquals(Fit.STUTTER, f, k);
			}
		}
		assertEquals(Fit.OK, PcFit.fit("plasma", 2f, false));
		assertFalse(PcFit.weak(40f, false));
		// (just weak: a laser guessed under 20 frames a second warns, one over it does not)
		assertEquals(Fit.WARN, PcFit.fit("supervolcano", 100f / 39f, false));
		assertEquals(Fit.STUTTER, PcFit.fit("sixstars", 100f / 39f, false));
	}

	/** [warn] On a weak PC every laser guessed under 20 frames a second warns before it loads, whatever its class; the rest do not. */
	@Test
	void aWeakPcWarnsOfEveryLaserUnderTwentyFrames() {
		float weak = 100f / 20f; // (integrated graphics at 1080p)
		for (String k : keys()) {
			boolean slow = PcFit.guessMs(k, weak) >= PcFit.WARN_MS;
			assertEquals(slow ? Fit.WARN : PcFit.guessMs(k, weak) >= PcFit.STUTTER_MS ? Fit.STUTTER : Fit.OK, PcFit.fit(k, weak, false), k);
			assertEquals(slow, PcFit.warns(k, weak, false), k);
			// (every HEAVY one, the old lock's, among them)
			if (PcFit.cost(k) == PcFit.Cost.HEAVY) {
				assertTrue(slow, k + " is heavy and must warn on a weak PC");
			}
		}
		// (a MEDIUM laser too: the Crystal Bloom at 21.8 ms is ~9 frames a second here)
		assertTrue(PcFit.warns("crystalbloom", weak, false));
		assertFalse(PcFit.warns("plasma", weak, false));
		assertFalse(PcFit.warns("fold", 1f, false), "the reference is not weak: no card, whatever the guess");
	}

	/** [warn] The card's words: the frame rate guessed, rounded as said, GUESSED where the test could not time the card. */
	@Test
	void theWarningSaysWhatToExpect() {
		PcFit.Pc pc = new PcFit.Pc(PcFit.State.DONE, 100f / 25f, false, "UHD GRAPHICS 620", null, false);
		// (the World Eater: 30.8 ms on the reference, 123 ms at score 25, ~8 frames a second)
		assertEquals(8, PcFit.aboutFps("worldeater", pc.factor()));
		// (to the nearest 5 at 10 and over: the Payload's 15.4 ms is 61.6 at score 25, ~16 frames a second, said as 15)
		assertEquals(15, PcFit.aboutFps("payload", 100f / 25f));
		Warn w = PcFit.struggle(pc, "worldeater");
		assertEquals(Warn.Kind.STRUGGLE, w.kind());
		assertEquals("THIS PC MAY STRUGGLE \u00b7 ABOUT 8 FPS", w.head());
		assertEquals("SCORE 25 \u00b7 UHD GRAPHICS 620", w.about());
		assertTrue(w.canLoad() && w.askable());
		assertEquals(null, PcFit.struggle(pc, "plasma"));
		assertEquals(null, PcFit.struggle(null, "worldeater"));
		PcFit.Pc guessed = new PcFit.Pc(PcFit.State.DONE, 100f / 15f, true, "M1", null, false);
		w = PcFit.struggle(guessed, "worldeater");
		assertTrue(w.head().endsWith("\u00b7 GUESSED"), w.head());
		assertTrue(w.about().contains("GUESSED FROM ITS NAME"), w.about());
	}

	@Test
	void aGuessFromTheNameWarnsOnlyWhenClearlyWeak() {
		// (score 30 measured warns of the heavy ones; guessed, it is not weak enough to)
		assertEquals(Fit.WARN, PcFit.fit("worldeater", 100f / 30f, false));
		assertEquals(Fit.STUTTER, PcFit.fit("worldeater", 100f / 30f, true));
		assertEquals(Fit.WARN, PcFit.fit("worldeater", 100f / 15f, true));
		// (nothing known: nothing said)
		assertEquals(Fit.OK, PcFit.fit("fold", Float.NaN, false));
	}

	@Test
	void theCardsNameGivesARoughSpeed() {
		float ref = PcFit.speedOfName("NVIDIA GeForce RTX 4070 SUPER/PCIe/SSE2", false);
		assertTrue(ref > 0.9f && ref < 1.2f, "the reference " + ref);
		assertTrue(PcFit.speedOfName("NVIDIA GeForce RTX 4090/PCIe/SSE2", false) > 1.5f);
		float gtx1060 = PcFit.speedOfName("NVIDIA GeForce GTX 1060 6GB/PCIe/SSE2", false);
		assertTrue(gtx1060 > 0.2f && gtx1060 < 0.4f, "a GTX 1060 " + gtx1060);
		float uhd = PcFit.speedOfName("Mesa Intel(R) UHD Graphics 620 (KBL GT2)", true);
		assertTrue(uhd < 0.1f, "integrated " + uhd);
		assertTrue(PcFit.speedOfName("llvmpipe (LLVM 17.0.6, 256 bits)", false) < 0.05f);
		float rx = PcFit.speedOfName("AMD Radeon RX 6700 XT (radeonsi, navi22, LLVM 17.0.6, DRM 3.54)", false);
		assertTrue(rx > 0.6f && rx < 1.1f, "an RX 6700 XT " + rx);
		// (integrated at 1080p: weak, and its heavy lasers warned of even on the guess)
		float f = PcFit.factorOfSpeed(uhd, 1920.0 * 1080.0);
		assertTrue(PcFit.weak(PcFit.score(f), true));
		assertEquals(Fit.WARN, PcFit.fit("colossi", f, true));
		assertEquals("RTX 4070 SUPER", PcFit.shortName("NVIDIA GeForce RTX 4070 SUPER/PCIe/SSE2"));
		assertEquals("UHD GRAPHICS 620", PcFit.shortName("Mesa Intel(R) UHD Graphics 620 (KBL GT2)"));
	}

	@Test
	void thePlatesNotesComeInOrder() {
		Ctx c = new Ctx();
		// (Horizon's plate: the far terrain's line alone)
		assertEquals(List.of(), PcFit.notes(c, "plasma", null));
		assertEquals(List.of(Catalog.Far.NEEDED.label()), PcFit.notes(c, "fold", Catalog.Far.NEEDED));
		c.terrain = true;
		c.impact = 1;
		c.shaderPack = true;
		assertEquals(List.of(), PcFit.notes(c, "plasma", null), "the port's notes are off");
		c.notes = true;
		c.pc = new PcFit.Pc(PcFit.State.DONE, 5f, false, "X", null, false);
		List<String> n = PcFit.notes(c, "worldeater", null);
		assertEquals(PcFit.STRUGGLE_NOTE + ": ABOUT 6 FPS", n.get(0));
		assertTrue(n.contains("QUALITY PERFORMANCE RECOMMENDED"));
		assertTrue(n.contains(PcFit.PACK_NOTE));
		assertTrue(PcFit.notes(c, "orrery", null).contains(PcFit.PACK_NOTE), "the Orrery's islands stay still under a pack as the Fold's land does");
		assertFalse(PcFit.notes(c, "plasma", null).contains(PcFit.PACK_NOTE), "a laser that bends no land says nothing of packs");
		assertFalse(n.stream().anyMatch(t -> t.contains("FOR GOOD")), "no note that the land changes for good (Kyle 2026-12-12)");
		n = PcFit.notes(c, "rod", null);
		assertTrue(n.stream().anyMatch(t -> t.contains("IMPACT FRAMES OFF")));
		c.fast = false;
		c.pc = new PcFit.Pc(PcFit.State.DONE, 1f, false, "X", null, false);
		assertTrue(PcFit.notes(c, "payload", null).contains("QUALITY FAST RECOMMENDED"));
		assertFalse(PcFit.notes(c, "plasma", null).contains("QUALITY FAST RECOMMENDED"), "no half-size stage: QUALITY changes nothing");
		c.heapMiB = 2048;
		assertTrue(PcFit.notes(c, "worldeater", null).contains(PcFit.LOW_MEMORY_NOTE), "a 2 GB heap: the heavy plates say so");
		assertFalse(PcFit.notes(c, "plasma", null).contains(PcFit.LOW_MEMORY_NOTE), "a light laser: nothing");
		c.heapMiB = 4096;
		assertFalse(PcFit.notes(c, "worldeater", null).contains(PcFit.LOW_MEMORY_NOTE));
		assertFalse(PcFit.notes(c, "worldeater", null).contains(PcFit.SHORT_MEMORY_NOTE));
		c.heapShort = true;
		assertTrue(PcFit.notes(c, "worldeater", null).contains(PcFit.SHORT_MEMORY_NOTE), "a 4 GB heap that ran short lately: the heavy plates say so");
		assertFalse(PcFit.notes(c, "plasma", null).contains(PcFit.SHORT_MEMORY_NOTE));
		c.heapShort = false;
		assertFalse(PcFit.notes(c, "worldeater", null).contains(PcFit.LOW_CARD_NOTE), "the card not told: nothing");
		c.cardFreeMiB = 200;
		assertTrue(PcFit.notes(c, "worldeater", null).contains(PcFit.LOW_CARD_NOTE), "200 MiB free on the card: the heavy plates say so");
		assertFalse(PcFit.notes(c, "plasma", null).contains(PcFit.LOW_CARD_NOTE));
		c.cardFreeMiB = 2000;
		assertFalse(PcFit.notes(c, "worldeater", null).contains(PcFit.LOW_CARD_NOTE));
		// (a laser played safe after the last session ended in it: client/SafeMode's note, first but for the OpenGL note's)
		c.safeNote = k -> k.equals("worldeater") ? dev.orbital.safe.Marker.noteFor("builder") : null;
		assertEquals(dev.orbital.safe.Marker.noteFor("builder"), PcFit.notes(c, "worldeater", null).get(0));
		assertFalse(PcFit.notes(c, "plasma", null).contains(dev.orbital.safe.Marker.noteFor("builder")));
		c.noOpenGl = true;
		assertEquals(List.of(PcFit.OPENGL_NOTE, dev.orbital.safe.Marker.noteFor("builder")), PcFit.notes(c, "worldeater", null).subList(0, 2));
	}
}
