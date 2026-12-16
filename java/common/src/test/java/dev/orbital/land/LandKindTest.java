package dev.orbital.land;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.orbital.util.BlockTable;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * One block kind for every laser that reads land the rod.rs way (nuke.rs's `kind`/`woodOf`): `Land.kind`. Until 2026-12-05 (the
 * refactor's wave 2b) the Payload (`PlLand`), the Sky Breaks (`SbCol`), the World Eater (`WeLandBase`) and the Supervolcano
 * (`VcLand`, without the wood) each had a copy. While a copy is still there (looked up by name) it must answer as Land does for
 * every block of the game (`BlockTable`'s table) in the forms the reads hand over (with and without "minecraft:", with block
 * state properties) and some names that are not blocks; Land's own answers over those names are held to a digest taken while
 * every copy was there and agreed.
 */
class LandKindTest {
	private static final String[] COPIES = {"dev.orbital.payload.PlLand", "dev.orbital.skybreak.SbCol", "dev.orbital.worldeater.WeLandBase"};

	static List<String> names() {
		List<String> out = new ArrayList<>();
		for (BlockTable.Block b : BlockTable.BLOCKS) {
			String n = b.name();
			out.add(n);
			out.add(n.substring("minecraft:".length()));
			out.add(n + "[axis=x]");
			out.add(n + "[persistent=true]");
		}
		for (String w : Land.WOODS) {
			for (String s : new String[] {"_log", "_wood", "_leaves", "_stem", "_hyphae", "_planks", "_slab", "_stairs", "_sapling"}) {
				out.add("minecraft:" + w + s);
				out.add("minecraft:stripped_" + w + s);
			}
		}
		for (String n : new String[] {"", "air", "cave_air", "void_air", "minecraft:air", "water", "minecraft:lava", "kelp_plant",
			"minecraft:bubble_column", "crimson_stem", "warped_stem", "bamboo_block", "minecraft:sandstone_wall", "red_sandstone_stairs",
			"minecraft:stone_bricks", "minecraft:mossy_cobblestone_wall", "minecraft:packed_ice", "minecraft:snow", "minecraft:dirt",
			"minecraft:modded:thing", "othermod:stone", "othermod:oak_log", "minecraft:oak", "minecraft:_log", "minecraft:_leaves"}) {
			out.add(n);
		}
		return out;
	}

	private static String digestOf(StringBuilder sb) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void everyCopyAnswersAsLand() throws Exception {
		List<String> names = names();
		int checked = 0;
		for (String cls : COPIES) {
			Class<?> k;
			try {
				k = Class.forName(cls, false, LandKindTest.class.getClassLoader());
			} catch (ClassNotFoundException e) {
				continue;
			}
			Method kind;
			try {
				kind = k.getDeclaredMethod("kind", String.class);
			} catch (NoSuchMethodException e) {
				continue;
			}
			kind.setAccessible(true);
			Method wood = k.getDeclaredMethod("woodOf", String.class, String.class);
			wood.setAccessible(true);
			for (String n : names) {
				Land.KindOf want = Land.kind(n);
				Record got = (Record) kind.invoke(null, n);
				Method gk = got.getClass().getDeclaredMethod("kind"), gw = got.getClass().getDeclaredMethod("w");
				gk.setAccessible(true);
				gw.setAccessible(true);
				assertEquals(want.kind().name(), ((Enum<?>) gk.invoke(got)).name(), cls + " " + n);
				assertEquals(want.w(), (int) gw.invoke(got), cls + " " + n);
				for (String s : new String[] {"_log", "_leaves", "_wood"}) {
					assertEquals(Land.woodOf(n, s), (int) wood.invoke(null, n, s), cls + " woodOf " + n + s);
				}
				checked++;
			}
		}
		// the Supervolcano's: the kind, and the ground's sort (no wood)
		try {
			Class<?> v = Class.forName("dev.orbital.supervolcano.VcLand", false, LandKindTest.class.getClassLoader());
			for (Method m : v.getDeclaredMethods()) {
				if (m.getName().equals("kind") && m.getParameterCount() == 2) {
					m.setAccessible(true);
					for (String n : names) {
						int[] w = {-7};
						Land.KindOf want = Land.kind(n);
						Enum<?> got = (Enum<?>) m.invoke(null, n, w);
						assertEquals(want.kind().name(), got.name(), "VcLand " + n);
						assertEquals(want.kind() == Land.Kind.GROUND ? want.w() : 0, w[0], "VcLand w " + n);
						checked++;
					}
				}
			}
		} catch (ClassNotFoundException e) {
			// gone
		}
		System.out.println("LandKindTest: " + names.size() + " names, " + checked + " answers of the copies checked");
	}

	@Test
	void landsAnswersAreAsWhenTheCopiesAgreed() throws Exception {
		StringBuilder sb = new StringBuilder();
		for (String n : names()) {
			Land.KindOf k = Land.kind(n);
			sb.append(n).append(' ').append(k.kind()).append(' ').append(k.w()).append(' ')
					.append(Land.woodOf(n, "_log")).append(' ').append(Land.woodOf(n, "_leaves")).append('\n');
		}
		assertEquals(DIGEST, digestOf(sb));
	}

	private static final String DIGEST = "dae4371950dffac314d50d20dae2fc0b";
}
