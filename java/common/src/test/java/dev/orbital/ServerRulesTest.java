package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The server's rules as read from `orbital-server.properties`: the defaults, the written file, and an older file; the pack rules
 * (lasers switched off, the lasers that change the land, the strike caps, kill_mobs) and the kills they make of the strikes' own.
 */
class ServerRulesTest {
	private static Properties read(String text) throws IOException {
		Properties p = new Properties();
		p.load(new StringReader(text));
		return p;
	}

	@AfterEach
	void reset() {
		ServerRules.apply(new Properties());
	}

	@Test
	void noFileGivesTheDefaults() {
		ServerRules.apply(new Properties());
		assertEquals(ServerRules.Who.EVERYONE, ServerRules.fire());
		assertEquals(ServerRules.Who.EVERYONE, ServerRules.terrain());
	}

	@Test
	void theWrittenFileSaysTheDefaults() throws IOException {
		ServerRules.apply(read(ServerRules.DEFAULT_FILE));
		assertEquals(ServerRules.FIRE_DEFAULT, ServerRules.fire());
		assertEquals(ServerRules.TERRAIN_DEFAULT, ServerRules.terrain());
	}

	@Test
	void anOlderFileKeepsWhatItSays() throws IOException {
		// (as the first multiplayer build wrote it)
		ServerRules.apply(read("fire=ops\nterrain=ops\n"));
		assertEquals(ServerRules.Who.OPS, ServerRules.fire());
		assertEquals(ServerRules.Who.OPS, ServerRules.terrain());
	}

	@Test
	void eachKeyTakesItsValues() throws IOException {
		ServerRules.apply(read("fire=ops\nterrain=nobody\n"));
		assertEquals(ServerRules.Who.OPS, ServerRules.fire());
		assertEquals(ServerRules.Who.NOBODY, ServerRules.terrain());
		// (nobody is only for terrain; a value not known keeps the default; an old `commands` key is ignored)
		ServerRules.apply(read("fire=nobody\nterrain=sometimes\ncommands=everyone\n"));
		assertEquals(ServerRules.FIRE_DEFAULT, ServerRules.fire());
		assertEquals(ServerRules.TERRAIN_DEFAULT, ServerRules.terrain());
	}

	// ---- the pack rules ----

	@Test
	void thePackRulesDefaults() throws IOException {
		for (Properties p : new Properties[] {new Properties(), read(ServerRules.DEFAULT_FILE)}) {
			ServerRules.apply(p);
			assertTrue(ServerRules.disabledLasers().isEmpty());
			assertNull(ServerRules.terrainLasers());
			assertTrue(ServerRules.terrainLaser("nuke"));
			assertEquals(ServerRules.MAX_PER_PLAYER_DEFAULT, ServerRules.maxPerPlayer());
			assertEquals(ServerRules.MAX_TOTAL_DEFAULT, ServerRules.maxTotal());
			assertTrue(ServerRules.killMobs());
		}
	}

	@Test
	void theWrittenFileHasEveryPackKey() throws IOException {
		Properties p = read(ServerRules.DEFAULT_FILE);
		for (String[] k : ServerRules.PACK_KEYS) {
			assertNotNull(p.getProperty(k[0]), k[0]);
		}
		// (nothing to add to it; an older file gets every pack key, each with its default)
		assertEquals("", ServerRules.packKeys(p));
		Properties old = read("fire=ops\nterrain=ops\n");
		Properties added = read("fire=ops\nterrain=ops\n" + ServerRules.PACK_HEAD + ServerRules.packKeys(old));
		assertEquals("ops", added.getProperty("fire"));
		assertEquals("all", added.getProperty("terrain.lasers"));
		assertEquals("", ServerRules.packKeys(added));
		// (a file that has some keys gets only those it lacks)
		Properties some = read("kill_mobs=false\nlasers.disabled=nuke\n");
		String more = ServerRules.packKeys(some);
		assertFalse(more.contains("kill_mobs="));
		assertFalse(more.contains("lasers.disabled="));
		assertTrue(more.contains("strikes.max_total="));
	}

	@Test
	void lasersSwitchedOff() throws IOException {
		ServerRules.apply(read("lasers.disabled = Nuke, planetkiller,,notalaser , rod\n"));
		assertEquals(java.util.List.of("nuke", "planetkiller", "rod"), java.util.List.copyOf(ServerRules.disabledLasers()));
		assertTrue(ServerRules.laserDisabled("nuke"));
		assertFalse(ServerRules.laserDisabled("plasma"));
	}

	@Test
	void theLasersThatChangeTheLand() throws IOException {
		ServerRules.apply(read("terrain.lasers=plasma, godly\n"));
		assertTrue(ServerRules.terrainLaser("plasma"));
		assertTrue(ServerRules.terrainLaser("godly"));
		assertFalse(ServerRules.terrainLaser("nuke"));
		ServerRules.apply(read("terrain.lasers=none\n"));
		assertFalse(ServerRules.terrainLaser("plasma"));
		ServerRules.apply(read("terrain.lasers=\n"));
		assertFalse(ServerRules.terrainLaser("plasma"));
		ServerRules.apply(read("terrain.lasers=ALL\n"));
		assertTrue(ServerRules.terrainLaser("unloading"));
	}

	@Test
	void theStrikeCaps() throws IOException {
		ServerRules.apply(read("strikes.max_per_player=1\nstrikes.max_total=2\n"));
		assertNull(ServerRules.capRefusal(0, 0));
		assertNotNull(ServerRules.capRefusal(1, 1));
		assertNull(ServerRules.capRefusal(0, 1));
		assertNotNull(ServerRules.capRefusal(0, 2));
		// (0: no cap; a value not a number keeps the default)
		ServerRules.apply(read("strikes.max_per_player=0\nstrikes.max_total=lots\n"));
		assertNull(ServerRules.capRefusal(50, 7));
		assertEquals(ServerRules.MAX_TOTAL_DEFAULT, ServerRules.maxTotal());
		assertNotNull(ServerRules.capRefusal(50, ServerRules.MAX_TOTAL_DEFAULT));
	}

	@Test
	void killMobsTakesTrueOrFalse() throws IOException {
		ServerRules.apply(read("kill_mobs=false\n"));
		assertFalse(ServerRules.killMobs());
		ServerRules.apply(read("kill_mobs=maybe\n"));
		assertTrue(ServerRules.killMobs());
	}

	@Test
	void theFarLandRules() throws IOException {
		// (FAR LAND: ALWAYS is answered by default, two fields at once; the file says so, an older file lacks the keys and takes them, and bad values keep the defaults)
		ServerRules.apply(new Properties());
		assertTrue(ServerRules.farLandAlways());
		assertEquals(2, ServerRules.farLandMaxFields());
		ServerRules.apply(read(ServerRules.DEFAULT_FILE));
		assertTrue(ServerRules.farLandAlways());
		assertEquals(2, ServerRules.farLandMaxFields());
		assertTrue(ServerRules.packKeys(read("fire=ops\n")).contains("farland.always=true"));
		ServerRules.apply(read("farland.always=false\nfarland.max_fields=5\n"));
		assertFalse(ServerRules.farLandAlways());
		assertEquals(5, ServerRules.farLandMaxFields());
		ServerRules.apply(read("farland.always=maybe\nfarland.max_fields=many\n"));
		assertTrue(ServerRules.farLandAlways());
		assertEquals(2, ServerRules.farLandMaxFields());
		ServerRules.apply(read("farland.max_fields=0\n")); // (0: no cap)
		assertEquals(0, ServerRules.farLandMaxFields());
	}

	@Test
	void theKillsSpareTheTaggedTypes() {
		String k = "execute positioned 1.5 64.0 -2.5 run kill @e[type=!minecraft:player,distance=..40]";
		assertEquals("execute positioned 1.5 64.0 -2.5 run kill @e[type=!minecraft:player,type=!#orbitallaser:spared,distance=..40]",
				ServerRules.strikeCommand(k, true));
		// (kill_mobs=false: only the strike's debris; a kill that left falling blocks out still does)
		assertEquals("execute positioned 1.5 64.0 -2.5 run kill @e[type=#orbitallaser:strike_debris,type=!#orbitallaser:spared,distance=..40]",
				ServerRules.strikeCommand(k, false));
		String nf = "execute positioned 0 70 0 run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..300]";
		assertEquals("execute positioned 0 70 0 run kill @e[type=#orbitallaser:strike_debris,type=!#orbitallaser:spared,type=!minecraft:falling_block,distance=..300]",
				ServerRules.strikeCommand(nf, false));
		// (a box, with no execute)
		assertEquals("kill @e[type=!minecraft:player,type=!#orbitallaser:spared,x=16,y=-68,z=32,dx=15,dy=400,dz=15]",
				ServerRules.strikeCommand("kill @e[type=!minecraft:player,x=16,y=-68,z=32,dx=15,dy=400,dz=15]", true));
		// (the Supercell's bolts: a damage through `as`)
		String dmg = "execute positioned 3 0 4 positioned over motion_blocking as @e[type=!minecraft:player,distance=..3.5] run damage @s 5 minecraft:lightning_bolt";
		assertTrue(ServerRules.strikeCommand(dmg, true).contains("as @e[type=!minecraft:player,type=!#orbitallaser:spared,distance=..3.5]"));
		assertTrue(ServerRules.strikeCommand(dmg, false).contains("as @e[type=#orbitallaser:strike_debris,type=!#orbitallaser:spared,distance=..3.5]"));
		// (left as they are: the items-only kills, the Hurricane's flinging, the Earthquake's riders, anything else)
		for (String same : new String[] {"execute positioned 0 64 0 run kill @e[type=minecraft:item,distance=..90]",
				"execute positioned 0 64 0 as @e[type=!minecraft:player,type=!minecraft:falling_block,distance=30..90] run data merge entity @s {Motion:[0.0d,0.0d,0.0d]}",
				"tag @e[type=!minecraft:player,x=0,y=-64,z=0,dx=15,dy=384,dz=15] add orbital_eq_ride3", "fill 0 0 0 1 1 1 minecraft:air"}) {
			assertEquals(same, ServerRules.strikeCommand(same, true));
			assertEquals(same, ServerRules.strikeCommand(same, false));
		}
	}

	@Test
	void theVersionMovesOnEveryRead() {
		int v = ServerRules.version();
		ServerRules.apply(new Properties());
		assertNotEquals(v, ServerRules.version());
	}
}
