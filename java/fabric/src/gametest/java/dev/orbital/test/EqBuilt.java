package dev.orbital.test;

import dev.orbital.earthquake.EqPlates;
import dev.orbital.earthquake.EqTrees;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The Earthquake's game test over small built things: before it fires, a few of them are put up on plates that move (a stair
 * under a slab, a door on a step, a run of fences with a lantern, a trapdoor, a rail, a pane, a bed, a wall four high with a
 * roof's edge of slabs, a chest with something in it and a sign with a word on it), each on a floor of planks; after the strike
 * every block of each is looked for where its plate came to rest and compared with what stood there before. The report's
 * "Built things" section says what was found. Nothing here fails the test.
 */
final class EqBuilt {
	private EqBuilt() {}

	/** One thing put up: where its floor's corner is, its blocks before (position to state, as commands write it). */
	private record Thing(int x, int y, int z, Map<BlockPos, String> blocks) {}

	private static final List<Thing> THINGS = new ArrayList<>();
	private static EqPlates plates;
	static String report = "";

	private static BlockState state(ServerLevel level, String s) {
		try {
			return BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK), s, false).blockState();
		} catch (Exception e) {
			throw new IllegalStateException(s, e);
		}
	}

	private static void put(ServerLevel level, Thing t, int dx, int dy, int dz, String s) {
		BlockPos p = new BlockPos(t.x + dx, t.y + dy, t.z + dz);
		// (no neighbour updates: the states stay as they are given here)
		level.setBlock(p, state(level, s), 2 | 16);
		t.blocks.put(p, BlockStateParser.serialize(level.getBlockState(p)));
	}

	/**
	 * Put the things up round the target (cx, cy, cz), where the plates of the strike about to fire (the mock player at `me`, the
	 * seed Strike.start will work out) move the land and nothing is cut.
	 */
	static void place(ServerLevel level, int cx, int cy, int cz, double[] me) {
		THINGS.clear();
		report = "";
		float seed = (float) Math.abs(((long) cx * 31 + (long) cz * 17 + cy) % 1000);
		plates = EqPlates.of(new int[] {cx, cy, cz}, me, seed, true);
		for (int dz = -187; dz <= 187 && THINGS.size() < 12; dz += 17) {
			for (int dx = -187; dx <= 187 && THINGS.size() < 12; dx += 51) {
				int x = cx + dx, z = cz + dz;
				// (well inside a plate that moves, the whole floor of it: nine by six)
				boolean ok = true;
				int plate = plates.column(x, z);
				for (int[] c : new int[][] {{0, 0}, {8, 0}, {0, 5}, {8, 5}, {4, 2}}) {
					float fx = (float) (x + c[0] - cx) + 0.5f, fz = (float) (z + c[1] - cz) + 0.5f;
					EqPlates.Where w = plates.whereAt(fx, fz);
					ok &= w.plate() >= 0 && w.plate() == plate && w.edge() > 8.0f && plates.cutClear(fx, fz) > 12.0f;
				}
				if (!ok || plate < 0) {
					continue;
				}
				int[] o = plates.offset(plate);
				if (o[0] == 0 && o[1] == 0 && o[2] == 0) {
					continue;
				}
				// (the floor's height: over the highest ground under it; dry land only)
				int g = Integer.MIN_VALUE;
				boolean dry = true;
				for (int a = 0; a < 9; a++) {
					for (int b = 0; b < 6; b++) {
						int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + a, z + b);
						g = Math.max(g, h);
						dry &= level.getFluidState(new BlockPos(x + a, h - 1, z + b)).isEmpty() && level.getHeight(Heightmap.Types.OCEAN_FLOOR, x + a, z + b) == h;
					}
				}
				if (!dry) {
					continue;
				}
				Thing t = new Thing(x, g, z, new LinkedHashMap<>());
				// (what stood there cleared, the floor laid down to the ground)
				for (int a = -1; a < 10; a++) {
					for (int b = -1; b < 7; b++) {
						for (int y = g + 14; y >= g; y--) {
							level.setBlock(new BlockPos(x + a, y, z + b), Blocks.AIR.defaultBlockState(), 2 | 16);
						}
					}
				}
				for (int a = 0; a < 9; a++) {
					for (int b = 0; b < 6; b++) {
						int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + a, z + b);
						for (int y = Math.min(h, g); y <= g; y++) {
							put(level, t, a, y - g, b, "minecraft:oak_planks");
						}
					}
				}
				// a stair under a slab
				put(level, t, 0, 1, 0, "minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]");
				put(level, t, 0, 2, 0, "minecraft:oak_slab[type=top,waterlogged=false]");
				// a door on a step, open
				put(level, t, 2, 1, 0, "minecraft:stone_brick_stairs[facing=south,half=top,shape=inner_left,waterlogged=false]");
				put(level, t, 2, 2, 0, "minecraft:oak_door[facing=north,half=lower,hinge=right,open=true,powered=false]");
				put(level, t, 2, 3, 0, "minecraft:oak_door[facing=north,half=upper,hinge=right,open=true,powered=false]");
				// a run of fences, a lantern on the middle one
				put(level, t, 0, 1, 2, "minecraft:oak_fence[east=true,north=false,south=false,waterlogged=false,west=false]");
				put(level, t, 1, 1, 2, "minecraft:oak_fence[east=true,north=false,south=false,waterlogged=false,west=true]");
				put(level, t, 2, 1, 2, "minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=true]");
				put(level, t, 1, 2, 2, "minecraft:lantern[hanging=false,waterlogged=false]");
				// a trapdoor, a rail, a pane, a bed, a lying log
				put(level, t, 0, 1, 4, "minecraft:oak_trapdoor[facing=west,half=top,open=true,powered=false,waterlogged=false]");
				put(level, t, 2, 1, 4, "minecraft:rail[shape=east_west,waterlogged=false]");
				put(level, t, 3, 1, 4, "minecraft:glass_pane[east=false,north=true,south=true,waterlogged=false,west=false]");
				put(level, t, 4, 1, 4, "minecraft:red_bed[facing=east,occupied=false,part=foot]");
				put(level, t, 5, 1, 4, "minecraft:red_bed[facing=east,occupied=false,part=head]");
				put(level, t, 4, 1, 2, "minecraft:oak_log[axis=z]");
				// a wall four high, a window in it, a roof's edge of slabs over it
				for (int a = 6; a <= 8; a++) {
					for (int y = 1; y <= 4; y++) {
						put(level, t, a, y, 0, a == 7 && y == 2 ? "minecraft:glass" : "minecraft:stone_bricks");
					}
					put(level, t, a, 5, 0, "minecraft:stone_brick_slab[type=bottom,waterlogged=false]");
					put(level, t, a, 5, 1, "minecraft:stone_brick_slab[type=bottom,waterlogged=false]");
				}
				// a chest with something in it, a sign with a word on it
				put(level, t, 7, 1, 3, "minecraft:chest[facing=south,type=single,waterlogged=false]");
				if (level.getBlockEntity(new BlockPos(x + 7, g + 1, z + 3)) instanceof ChestBlockEntity chest) {
					chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
					chest.setItem(13, new ItemStack(Items.OAK_PLANKS, 33));
				}
				put(level, t, 7, 1, 5, "minecraft:oak_sign[rotation=4,waterlogged=false]");
				if (level.getBlockEntity(new BlockPos(x + 7, g + 1, z + 5)) instanceof SignBlockEntity sign) {
					int k = THINGS.size();
					Component word = Component.literal("quake " + k), none = Component.empty();
					sign.setText(new SignText(List.of(word, none, none, none), List.of(word, none, none, none), net.minecraft.world.item.DyeColor.BLACK, false),
							net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
				}
				THINGS.add(t);
			}
		}
		System.out.println("[orbital-test] earthquake: " + THINGS.size() + " built things put up on the plates");
	}

	/** After the strike: every block of each thing looked for where its plate came to rest. */
	static void check(ServerLevel level) {
		if (plates == null || THINGS.isEmpty()) {
			return;
		}
		StringBuilder sb = new StringBuilder();
		List<EqTrees.EqTree> fallen = EqTrees.now().trees();
		int diamonds = 0, things = 0, all = 0, same = 0, chests = 0, chestsKept = 0, signs = 0, signsKept = 0, skipped = 0;
		Map<String, Integer> lost = new LinkedHashMap<>();
		for (int n = 0; n < THINGS.size(); n++) {
			Thing t = THINGS.get(n);
			// (none where a tree fell across it: the tree's own edit lies there)
			boolean under = false;
			for (EqTrees.EqTree tr : fallen) {
				int[] r = tr.rect();
				under |= t.x + 9 >= r[0] - 3 && t.x <= r[2] + 3 && t.z + 6 >= r[1] - 3 && t.z <= r[3] + 3;
			}
			// (nor by a slab of the lip or a block of the low side: those go into the lake)
			for (EqTrees.EqSlab sl : EqTrees.slabsNow()) {
				under |= t.x + 9 >= sl.lo()[0] - 12 && t.x <= sl.hi()[0] + 12 && t.z + 6 >= sl.lo()[1] - 12 && t.z <= sl.hi()[1] + 12;
			}
			if (under) {
				skipped++;
				continue;
			}
			int plate = plates.column(t.x + 4, t.z + 2);
			int[] o = plates.offset(plate);
			things++;
			int mine = 0, kept = 0;
			for (Map.Entry<BlockPos, String> e : t.blocks.entrySet()) {
				BlockPos p = e.getKey().offset(o[0], o[1], o[2]);
				String now = BlockStateParser.serialize(level.getBlockState(p));
				mine++;
				if (now.equals(e.getValue())) {
					kept++;
				} else {
					lost.merge(e.getValue() + " -> " + now, 1, Integer::sum);
				}
			}
			all += mine;
			same += kept;
			BlockPos cp = new BlockPos(t.x + 7 + o[0], t.y + 1 + o[1], t.z + 3 + o[2]);
			// (the diamonds at the chest's old place and its new: five in all, never more, whatever stopped when)
			for (BlockPos q : new BlockPos[] {new BlockPos(t.x + 7, t.y + 1, t.z + 3), cp}) {
				if (level.getBlockEntity(q) instanceof ChestBlockEntity c) {
					for (int sl = 0; sl < c.getContainerSize(); sl++) {
						if (c.getItem(sl).is(Items.DIAMOND)) {
							diamonds += c.getItem(sl).getCount();
						}
					}
				}
			}
			chests++;
			if (level.getBlockEntity(cp) instanceof ChestBlockEntity chest && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5
					&& chest.getItem(13).is(Items.OAK_PLANKS) && chest.getItem(13).getCount() == 33) {
				chestsKept++;
			}
			BlockPos sp = new BlockPos(t.x + 7 + o[0], t.y + 1 + o[1], t.z + 5 + o[2]);
			signs++;
			if (level.getBlockEntity(sp) instanceof SignBlockEntity sign) {
				SignText tx = sign.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
				if (tx.getMessages(false).get(0).getString().equals("quake " + n)) {
					signsKept++;
				}
			}
			sb.append(String.format(Locale.ROOT, "- at (%d, %d, %d) on plate %d, moved by (%d, %d, %d): %d of %d blocks as they stood%n", t.x, t.y, t.z, plate, o[0], o[1], o[2],
					kept, mine));
		}
		StringBuilder head = new StringBuilder();
		head.append(String.format(Locale.ROOT,
				"%d things put up on plates that move (%d more left out: a tree fell across them, or they stood by a block that went into the lake): **%d of %d** blocks stand where their plate came to rest as they stood before"
						+ " (stairs, slabs, a door's halves, fences, a lantern, a trapdoor, a rail, a pane, a bed, a lying log, a wall with a roof's edge, a chest, a sign, their"
						+ " floor of planks). Chests with what was in them: %d of %d. Signs with their word: %d of %d.%n%n",
				things, skipped, same, all, chestsKept, chests, signsKept, signs));
		// (and those lying on the ground: a chest's contents dropped where its old place was written over and its new one was not, when the
		// strike was stopped)
		int dropped = 0;
		for (net.minecraft.world.entity.Entity en : level.getAllEntities()) {
			if (en instanceof net.minecraft.world.entity.item.ItemEntity it && it.getItem().is(Items.DIAMOND)) {
				dropped += it.getItem().getCount();
			}
		}
		head.append(String.format(Locale.ROOT, "Diamonds in the chests' old places and new together: %d, and %d lying on the ground (%d put in: more is a chest at both places, fewer is lost).%n%n",
				diamonds, dropped, 5 * things));
		head.append(sb);
		if (!lost.isEmpty()) {
			head.append("\nNot as they stood (before -> after, how many):\n\n");
			for (Map.Entry<String, Integer> e : lost.entrySet()) {
				head.append("- ").append(e.getValue()).append(" x `").append(e.getKey()).append("`\n");
			}
		}
		// (the eruption's bombs: a block of magma, blackstone or basalt each, set down on the land where it came down)
		int bombs = 0;
		int cx = plates.block[0], cy = plates.block[1], cz = plates.block[2];
		for (int x = cx - 220; x <= cx + 220; x++) {
			for (int z = cz - 220; z <= cz + 220; z++) {
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
				if (y < cy - 45) {
					continue;
				}
				BlockState top = level.getBlockState(new BlockPos(x, y, z));
				if (top.is(Blocks.MAGMA_BLOCK) || top.is(Blocks.BLACKSTONE) || top.is(Blocks.BASALT)) {
					bombs++;
				}
			}
		}
		head.append(String.format(Locale.ROOT, "%nBlocks of magma, blackstone or basalt lying on top of the land, no lower than 45 under the target (the eruption's bombs' blocks; the lake's crust lies deeper): %d.%n", bombs));
		report = head.toString();
		System.out.println("[orbital-test] earthquake built things: " + same + " of " + all + " blocks as they stood, chests " + chestsKept + "/" + chests + ", signs "
				+ signsKept + "/" + signs + ", diamonds " + diamonds + " of " + (5 * things) + " (and " + dropped + " on the ground)");
		THINGS.clear();
		plates = null;
	}
}
