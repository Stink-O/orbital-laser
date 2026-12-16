package dev.orbital.safe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The session marker's text, the program files' check and the memory guard's sums (client/SafeMode, crash.md). */
class SafeTest {
	private static Marker.State state(List<Marker.Phase> open, String strikes, Map<String, String> safe, String ended) {
		return new Marker.State(4242L, "orbitallaser on fabric", "2026-12-04T03:00:00Z", "2026-12-04T03:05:00Z", open, strikes, "900 of 4096 MiB used",
				"5120 MiB free", "3.1 GiB of 16.0 GiB free; commit 29.5 of 32.0 GiB", safe, List.of("2026-12-04T03:04:00Z something"), ended);
	}

	@Test
	void namesComeToTheirPass() {
		assertEquals("worldeater", Marker.passOf("orbitallaser:pipeline/worldeater_half_post"));
		assertEquals("worldeater", Marker.passOf("orbitallaser:pipeline/worldeater_halfin_post"));
		assertEquals("worldeater", Marker.passOf("worldeater"));
		assertEquals("crystalbloom", Marker.passOf("orbitallaser:pipeline/crystalbloom_join_post"));
		assertEquals("fold", Marker.passOf("orbitallaser:pipeline/warp_fold_lean2/minecraft/pipeline/solid"));
		assertEquals("fold", Marker.passOf("orbitallaser:warp_fold/distanthorizons/terrain"));
		assertEquals("worldeater", Marker.passOf("orbitallaser:warp_worldeater/foldnative"));
		assertEquals("groundmerge", Marker.passOf("orbitallaser:pipeline/groundmerge_post"));
		assertEquals("", Marker.passOf(null));
	}

	@Test
	void aCleanEndPlaysNothingSafe() {
		String text = Marker.write(state(List.of(new Marker.Phase("builder", "orbitallaser:pipeline/worldeater_half_post", 1L)), "", Map.of(),
				"2026-12-04T03:06:00Z"));
		Marker.Analysis a = Marker.read(text);
		assertTrue(a.exists());
		assertFalse(a.unclean());
		assertFalse(a.diedInside());
		assertTrue(a.avoid().isEmpty());
		assertEquals(Marker.Analysis.NONE, Marker.read(null));
	}

	@Test
	void anEndInsideAPhasePlaysItsPassSafe() {
		String text = Marker.write(state(List.of(new Marker.Phase("builder", "orbitallaser:pipeline/worldeater_half_post", 1733281200000L),
				new Marker.Phase("first draw", "skybreak", 1733281201000L)), "nuke@12.5,payload@3.0", Map.of(), null));
		Marker.Analysis a = Marker.read(text);
		assertTrue(a.unclean());
		assertTrue(a.diedInside());
		assertEquals(4242L, a.pid());
		assertEquals(2, a.open().size());
		assertEquals("orbitallaser:pipeline/worldeater_half_post", a.open().get(0).what());
		assertEquals(1733281200000L, a.open().get(0).since());
		assertEquals("builder", a.avoid().get("worldeater"));
		assertEquals("first draw", a.avoid().get("skybreak"));
		assertEquals("strike", a.avoid().get("nuke"));
		assertEquals("strike", a.avoid().get("payload"));
		assertFalse(Marker.inGame(a.avoid().get("worldeater")), "the builder's own death: it stays in the builder");
		assertTrue(Marker.inGame(a.avoid().get("skybreak")));
		assertEquals("900 of 4096 MiB used", a.heap());
		assertTrue(a.memory().contains("commit 29.5"));
	}

	@Test
	void anUncleanEndCarriesTheSafeOnesAndBuilderGivesWay() {
		Map<String, String> safe = new LinkedHashMap<>();
		safe.put("worldeater", "builder");
		safe.put("colossi", "first draw");
		// (died during a worldeater strike, with nothing compiling: still safe, and now built in the game)
		Marker.Analysis a = Marker.read(Marker.write(state(List.of(), "worldeater@40.0", safe, null)));
		assertEquals("strike", a.avoid().get("worldeater"));
		assertEquals("first draw", a.avoid().get("colossi"));
		// (died idle: the earlier ones carried, nothing said)
		a = Marker.read(Marker.write(state(List.of(), "", safe, null)));
		assertFalse(a.diedInside());
		assertEquals(safe, a.avoid());
		// (closed normally: all forgotten)
		assertTrue(Marker.read(Marker.write(state(List.of(), "", safe, "x"))).avoid().isEmpty());
	}

	@Test
	void aCutOffMarkerIsUncleanButSaysNothing() {
		Marker.Analysis a = Marker.read("# Orbital Laser session marker\nversion=1\npid=");
		assertTrue(a.unclean());
		assertFalse(a.diedInside());
		assertTrue(a.avoid().isEmpty());
		a = Marker.read("");
		assertTrue(a.unclean());
		assertFalse(a.diedInside());
	}

	@Test
	void notesFitThePlate() {
		for (String why : new String[] {"builder", "load", "compile", "first draw", "strike", "carried"}) {
			assertTrue(Marker.noteFor(why).length() <= 41, why);
		}
		assertTrue(Marker.WAITING_NOTE.length() <= 41);
	}

	@Test
	void programFilesAreCheckedBeforeTheDriverHasThem() {
		String driver = "NVIDIA Corporation|NVIDIA GeForce RTX 4070 SUPER/PCIe/SSE2|3.3.0 NVIDIA 580.95.05";
		byte[] bin = new byte[5000];
		for (int i = 0; i < bin.length; i++) {
			bin[i] = (byte) (i * 31 + 7);
		}
		byte[] f = ProgramFile.write(0x8E21, bin, bin.length, driver);
		ProgramFile.Parsed p = ProgramFile.parse(f, driver);
		assertNotNull(p);
		assertTrue(p.checked());
		assertEquals(0x8E21, p.format());
		assertEquals(ProgramFile.HEAD2, p.offset());
		assertEquals(bin.length, p.length());
		assertTrue(Arrays.equals(bin, Arrays.copyOfRange(f, p.offset(), p.offset() + p.length())));
		// (cut off, another driver's, damaged, not ours)
		assertNull(ProgramFile.parse(Arrays.copyOf(f, f.length - 1), driver));
		assertTrue(ProgramFile.why(Arrays.copyOf(f, f.length - 1), driver).contains("length"));
		assertEquals("another driver's", ProgramFile.why(f, driver.replace("580", "590")));
		byte[] d = f.clone();
		d[ProgramFile.HEAD2 + 100] ^= 1;
		assertTrue(ProgramFile.why(d, driver).contains("CRC"));
		assertEquals("not a program file", ProgramFile.why(new byte[64], driver));
		assertNull(ProgramFile.parse(new byte[3], driver));
		// (version 1, as written before: read, unchecked)
		byte[] v1 = new byte[8 + bin.length];
		ByteBuffer.wrap(v1).order(ByteOrder.LITTLE_ENDIAN).putInt(ProgramFile.MAGIC1).putInt(0x8E21);
		System.arraycopy(bin, 0, v1, 8, bin.length);
		p = ProgramFile.parse(v1, driver);
		assertNotNull(p);
		assertFalse(p.checked());
		assertEquals(8, p.offset());
		assertEquals(bin.length, p.length());
		ByteBuffer.wrap(v1).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 0);
		assertNull(ProgramFile.parse(v1, driver), "no format");
	}

	@Test
	void theMemoryGuardsSums() {
		assertEquals(Room.LEAST, Room.need(1000));
		assertEquals(Room.MOST, Room.need(10_000_000));
		long we = Room.need(488_475 + 2_000);
		assertTrue(we > (5L << 30) && we <= Room.MOST, "the World Eater's half stage: ~5.6 GB");
		long gib = 1L << 30;
		assertTrue(Room.fits(-1L, 0L, Room.MOST), "not told: never waits");
		assertTrue(Room.fits(8 * gib, 0L, 6 * gib));
		assertFalse(Room.fits(6 * gib, 0L, 6 * gib), "the reserve too");
		assertFalse(Room.fits(10 * gib, 4 * gib, 6 * gib), "what compiles meanwhile counts");
		// (Windows: the commit limit less the charge; elsewhere what is free)
		Room.Mem m = new Room.Mem(10 * gib, 16 * gib, 30 * gib, 32 * gib);
		assertEquals(2 * gib, m.headroom(true));
		assertEquals(10 * gib, m.headroom(false));
		assertEquals(10 * gib, new Room.Mem(10 * gib, 16 * gib, -1L, -1L).headroom(true), "no commit figures: what is free");
		assertTrue(m.say().contains("commit 30.0 of 32.0 GiB"));
	}
}
