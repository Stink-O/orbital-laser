package dev.orbital.test;

import dev.orbital.orrery.OrGeo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * TEST ONLY (job D3): what stands on the land before the Orrery tears it into islands, for {@code OrEntitiesRun} to look at: a pad on one island with a
 * mix of what the game draws that is not terrain (cows, a villager, an armour stand, an item frame on a wall, a chest, a sign, a bed, a banner, a dropped
 * item, a mob with a rider, a minecart on its rail, a burning golem, a named cow), and any number of mobs spread over the whole disc (the cost run).
 * Everything stands still ({@code NoAI}) so how it holds against its ground is the carry's, not the mob's.
 */
final class OrEntityProps {
	private OrEntityProps() {}

	/** The pad: its middle on the ground, the island it is on and the one it is of. */
	record Site(int island, int x, int y, int z, int half) {
		String describe() {
			return String.format(Locale.ROOT, "the pad at (%d, %d, %d), %d wide, %.1f from the target, on island %d", x, y, z, 2 * half + 1, Math.hypot(x, z), island);
		}
	}

	static float seedOf(int gy) {
		return Math.abs((long) (gy - 1)) % 1000;
	}

	/** The island of the land at (x, y, z) as the strike will tear it ({@code OrGeo.of(...).rider}, the target at (0, gy - 1, 0)), -1 for none. */
	static int islandAt(int gy, int x, int y, int z) {
		return OrGeo.of(new int[] {0, gy - 1, 0}, new double[] {x + 0.5, y, z + 0.5}, seedOf(gy), true).rider;
	}

	/**
	 * A pad of {@code 2 * half + 1} blocks square wholly on one island (not the middle one) {@code from} to {@code to} blocks out from the target: the first
	 * found, going round. Null if there is none.
	 */
	static Site find(TestLand.Region region, int gy, int from, int to, int half, int wantIsland) {
		for (int r = from; r <= to; r += 2) {
			for (int a = 0; a < 360; a += 10) {
				int x = (int) Math.round(r * Math.cos(Math.toRadians(a))), z = (int) Math.round(r * Math.sin(Math.toRadians(a)));
				int y = TestLand.groundTop(region, x, z);
				int island = islandAt(gy, x, y, z);
				if (island < 1 || (wantIsland >= 0 && island != wantIsland)) {
					continue;
				}
				boolean whole = true;
				for (int dx = -half - 1; dx <= half + 1 && whole; dx += half + 1) {
					for (int dz = -half - 1; dz <= half + 1 && whole; dz += half + 1) {
						whole = islandAt(gy, x + dx, y, z + dz) == island;
					}
				}
				if (whole) {
					return new Site(island, x, y, z, half);
				}
			}
		}
		return null;
	}

	/** Lays the pad flat and puts the mix on it. Returns what was put, one line each. */
	static List<String> pad(TestServerContext server, Site s) {
		List<String> said = new ArrayList<>();
		int x = s.x(), y = s.y(), z = s.z(), h = s.half();
		server.runOnServer(srv -> {
			ServerLevel level = srv.overworld();
			for (int cx = (x - h - 2) >> 4; cx <= (x + h + 2) >> 4; cx++) {
				for (int cz = (z - h - 2) >> 4; cz <= (z + h + 2) >> 4; cz++) {
					level.getChunk(cx, cz);
				}
			}
		});
		// (flat, grass over dirt, the air over it clear)
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dirt", x - h, y - 4, z - h, x + h, y - 2, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - h, y - 1, z - h, x + h, y - 1, z + h));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - h, y, z - h, x + h, y + 10, z + h));
		// (the blocks that have block entities, and the wall the item frame hangs on: the pad's x east, z south)
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:chest[facing=south]", x - 4, y, z - 4));
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:oak_sign[rotation=0]", x - 2, y, z - 4));
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:red_bed[facing=east,part=foot]", x, y, z - 4));
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:red_bed[facing=east,part=head]", x + 1, y, z - 4));
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:white_banner[rotation=4]", x + 3, y, z - 4));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 2, y, z + 4, x + 2, y + 2, z + 4));
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:rail[shape=east_west]", x - 3, y, z + 2));
		said.add("a chest, a sign, a bed and a banner on the pad's north side, a wall of stone bricks on its south");
		server.runOnServer(srv -> {
			ServerLevel level = srv.overworld();
			double gx = x + 0.5, gz = z + 0.5;
			// (animals standing still, a villager, a cow with a name over it)
			put(level, EntityTypes.COW, gx + 1.5, y, gz - 1.5, null);
			put(level, EntityTypes.COW, gx + 2.5, y, gz + 0.5, null);
			Mob named = put(level, EntityTypes.COW, gx + 3.5, y, gz - 0.5, null);
			if (named != null) {
				named.setCustomName(Component.literal("Orrery cow"));
				named.setCustomNameVisible(true);
			}
			put(level, EntityTypes.VILLAGER, gx - 1.5, y, gz + 1.5, null);
			// (a pig with a villager on its back)
			Mob pig = put(level, EntityTypes.PIG, gx + 3.5, y, gz + 2.5, null);
			Mob rider = put(level, EntityTypes.VILLAGER, gx + 3.5, y, gz + 2.5, null);
			if (pig != null && rider != null) {
				rider.startRiding(pig, true, false);
			}
			// (an iron golem, set alight just before the strike: the flame is part of what is drawn with it, see ignite)
			Mob golem = put(level, EntityTypes.IRON_GOLEM, gx - 3.5, y, gz - 0.5, null);
			ArmorStand stand = new ArmorStand(level, gx - 3.0, y, gz + 2.0);
			stand.setYRot(40.0f);
			level.addFreshEntity(stand);
			// (an item frame on the wall's face, holding a diamond; the wall's block is at z + 4, the frame in front of it)
			ItemFrame frame = new ItemFrame(level, new BlockPos(x, y + 1, z + 3), Direction.NORTH);
			frame.setItem(new ItemStack(Items.DIAMOND));
			level.addFreshEntity(frame);
			// (a dropped item, kept; a minecart on its rail)
			ItemEntity item = new ItemEntity(level, gx + 1.5, y + 0.4, gz + 3.0, new ItemStack(Items.DIAMOND));
			item.setNeverPickUp();
			item.setUnlimitedLifetime();
			level.addFreshEntity(item);
			Entity cart = EntityTypes.MINECART.create(level, EntitySpawnReason.COMMAND);
			if (cart != null) {
				cart.setPos(gx - 2.5, y + 0.0625, gz + 2.5);
				level.addFreshEntity(cart);
			}
		});
		said.add("three cows (one named), a villager, a pig with a villager on it, a burning iron golem, an armour stand, an item frame, a dropped diamond and a minecart on a rail");
		String found = server.computeOnServer(srv -> {
			java.util.Map<String, Integer> n = new java.util.TreeMap<>();
			ServerLevel level = srv.overworld();
			for (Entity e : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(x - h, y - 2, z - h, x + h + 1, y + 12, z + h + 1), e -> true)) {
				n.merge(e.getType().toShortString() + (e.isOnFire() ? " (on fire)" : ""), 1, Integer::sum);
			}
			return n.toString();
		});
		said.add("in the pad's box on the server: " + found);
		return said;
	}

	/** The iron golem on the pad alight for a minute (put out by the time it is the strike's turn: a cow would burn to death before the strike began). */
	static void ignite(TestServerContext server, Site s) {
		server.runOnServer(srv -> {
			ServerLevel level = srv.overworld();
			for (Entity e : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(s.x() - s.half(), s.y() - 2, s.z() - s.half(), s.x() + s.half() + 1, s.y() + 12, s.z() + s.half() + 1),
					e -> e.getType() == EntityTypes.IRON_GOLEM)) {
				e.setRemainingFireTicks(1400);
			}
		});
	}

	/** {@code n} mobs standing still, spread over the disc (14 to 84 blocks from the target) on its surface: the cost run's crowd. */
	static String crowd(TestServerContext server, int n, int gy) {
		int[] count = {0};
		server.runOnServer(srv -> {
			ServerLevel level = srv.overworld();
			EntityType<?>[] kinds = {EntityTypes.SHEEP, EntityTypes.COW, EntityTypes.PIG, EntityTypes.CHICKEN, EntityTypes.VILLAGER};
			double golden = Math.PI * (3.0 - Math.sqrt(5.0));
			for (int k = 0; k < n; k++) {
				double r = 14.0 + 70.0 * Math.sqrt((k + 0.5) / n), a = k * golden;
				int x = (int) Math.round(r * Math.cos(a)), z = (int) Math.round(r * Math.sin(a));
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (put(level, kinds[k % kinds.length], x + 0.5, y, z + 0.5, null) != null) {
					count[0]++;
				}
			}
		});
		return count[0] + " of " + n + " mobs put on the land of the disc";
	}

	private static Mob put(ServerLevel level, EntityType<?> type, double x, double y, double z, Component name) {
		Entity e = type.create(level, EntitySpawnReason.COMMAND);
		if (!(e instanceof Mob m)) {
			return null;
		}
		m.setPos(x, y, z);
		m.setNoAi(true);
		m.setSilent(true);
		m.setPersistenceRequired();
		if (name != null) {
			m.setCustomName(name);
		}
		level.addFreshEntity(m);
		return m;
	}

	/** The pad's middle as a point. */
	static Vec3 middle(Site s) {
		return new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5);
	}
}
