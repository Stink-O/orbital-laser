package dev.orbital;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * [server at scale] LaserSpec.weight (each laser's chunks held, strikes.max_weight's measure before a strike is planned) against what
 * each plan force-loads: its `forceload add` boxes (and Strike.ownLand's for the near lasers), every chunk once, for a target 600
 * blocks from the firer. The table may round up, never fall far under: a strike under-counted would let a server take on more land
 * than its cap says.
 */
class StrikeWeightTest {
	private static List<Plan.Ev> plan(Laser laser, double[] me) {
		int bx = 10, by = 64, bz = -3;
		double px = 10.5, py = 65.0, pz = -2.5;
		String dim = "minecraft:overworld";
		float seed = 37.0f;
		boolean t = true;
		return LaserSpec.require(laser).plan(new LaserSpec.Shot(laser, bx, by, bz, px, py, pz, t, dim, seed, me, 0, true, () -> null));
	}

	@Test
	void theTableKeepsUpWithThePlans() {
		double[] me = {10.5, 66.0, 600.0};
		List<String> problems = new ArrayList<>();
		StringBuilder table = new StringBuilder();
		for (Laser laser : Laser.ALL) {
			List<Plan.Ev> ev = new ArrayList<>(plan(laser, me));
			ev.addAll(Strike.ownLand(laser, 10.5, -2.5, 602.5, true));
			int planned = Strike.planWeight(ev);
			int table0 = Strike.weightOf(laser.key(), true);
			table.append(String.format(Locale.ROOT, "%-13s plan %5d  table %5d%n", laser.key(), planned, table0));
			if (table0 <= 0) {
				problems.add(laser.key() + " has no weight in its LaserSpec");
			} else if (planned > 0 && (table0 < planned * 0.95 || table0 > planned * 1.25 + 50)) {
				problems.add(laser.key() + ": the plan force-loads " + planned + " chunks, LaserSpec.weight says " + table0);
			}
			Assertions.assertEquals(0, Strike.weightOf(laser.key(), false), laser.key() + " with terrain off holds nothing");
		}
		System.out.print(table);
		Assertions.assertTrue(problems.isEmpty(), String.join("\n", problems));
	}

	@org.junit.jupiter.api.AfterEach
	void reset() {
		ServerRules.apply(new java.util.Properties());
	}

	@Test
	void theWeightCap() throws java.io.IOException {
		java.util.Properties p = new java.util.Properties();
		p.load(new java.io.StringReader("strikes.max_weight=3000\n"));
		ServerRules.apply(p);
		Assertions.assertEquals(3000, ServerRules.maxWeight());
		// (alone on the server a strike always may, however heavy; beside others, not past the cap)
		Assertions.assertNull(ServerRules.capRefusal(0, 0, 0, Strike.weightOf("supervolcano", true)));
		Assertions.assertNotNull(ServerRules.capRefusal(0, 1, 2000, Strike.weightOf("nuke", true)));
		Assertions.assertNull(ServerRules.capRefusal(0, 1, 1700, Strike.weightOf("nuke", true)));
		// (a strike with terrain off holds no land)
		Assertions.assertNull(ServerRules.capRefusal(0, 1, 2999, Strike.weightOf("supervolcano", false)));
		p.load(new java.io.StringReader("strikes.max_weight=0\n"));
		ServerRules.apply(p);
		Assertions.assertNull(ServerRules.capRefusal(0, 1, 100000, 6000));
		p.load(new java.io.StringReader("strikes.max_weight=auto\n"));
		ServerRules.apply(p);
		Assertions.assertEquals(ServerRules.autoWeight(Runtime.getRuntime().maxMemory()), ServerRules.maxWeight());
		Assertions.assertEquals(2000, ServerRules.autoWeight(2L << 30));
		Assertions.assertEquals(6000, ServerRules.autoWeight(4L << 30));
		Assertions.assertEquals(14000, ServerRules.autoWeight(8L << 30));
		Assertions.assertEquals(ServerRules.AUTO_LEAST, ServerRules.autoWeight(1L << 30));
		// (the written file names it)
		Assertions.assertTrue(ServerRules.DEFAULT_FILE.contains("strikes.max_weight=auto"));
	}

	@Test
	void whatLeavesTheLandFree() {
		it.unimi.dsi.fastutil.longs.LongOpenHashSet pinned = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		Assertions.assertTrue(StrikeCommands.leavesLand("playsound orbitallaser:x master @s ~ ~ ~ 1 1", pinned));
		Assertions.assertTrue(StrikeCommands.leavesLand("@shake 0.5 1", pinned));
		Assertions.assertTrue(StrikeCommands.leavesLand("forceload remove 0 0 31 31", pinned));
		Assertions.assertTrue(pinned.isEmpty());
		// (a command at a place keeps its chunks, and the two past a fill's box its neighbour updates reach)
		Assertions.assertTrue(StrikeCommands.leavesLand("fill 0 60 0 20 70 20 minecraft:air", pinned));
		Assertions.assertEquals(4, pinned.size());
		Assertions.assertTrue(StrikeCommands.leavesLand("execute positioned 100 64 100 run particle minecraft:flame ~ ~ ~ 0 0 0 0 1", pinned));
		Assertions.assertTrue(pinned.contains(net.minecraft.world.level.ChunkPos.pack(6, 6)));
		// (no place, or one that flies or burns: the whole land stays)
		Assertions.assertFalse(StrikeCommands.leavesLand("kill @e[type=!minecraft:player,x=0,y=0,z=0,distance=..40]", pinned));
		Assertions.assertFalse(StrikeCommands.leavesLand("summon minecraft:falling_block 5 70 5 {Motion:[0.1d,0.5d,0.0d]}", pinned));
		Assertions.assertFalse(StrikeCommands.leavesLand("setblock 5 70 5 minecraft:fire", pinned));
		Assertions.assertFalse(StrikeCommands.leavesLand("forceload add 0 0 15 15", pinned));
	}
}
