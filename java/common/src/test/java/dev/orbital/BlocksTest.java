package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Blocks' palette and filter lists find a name through a map once they are long (2026-12-05, the refactor's wave 2b): the same
 * palette, filters and runs as a plain ArrayList's `indexOf` gives, through puts and the changes other code makes to the lists
 * straight (BlockEdits' and ClWreck's addAll, ClWreck's clear, a set).
 */
class BlocksTest {
	/** Blocks.put with a plain list's indexOf: the code before the map. */
	private static final class Plain {
		final List<String> palette = new ArrayList<>(), filters = new ArrayList<>();
		final List<Blocks.Run> runs = new ArrayList<>();

		static int index(List<String> list, String name) {
			int i = list.indexOf(name);
			if (i >= 0) {
				return i;
			}
			list.add(name);
			return list.size() - 1;
		}

		void put(int x, int z, int y0, int y1, String block, String only, boolean surface) {
			if (y1 < y0) {
				return;
			}
			int b = index(palette, block);
			int o = only == null ? -1 : index(filters, only);
			if (!runs.isEmpty()) {
				Blocks.Run last = runs.get(runs.size() - 1);
				if (last.x() == x && last.z() == z && last.block() == b && last.only() == o && last.surface() == surface && last.y() + last.height() == y0) {
					runs.set(runs.size() - 1, new Blocks.Run(x, z, last.y(), last.height() + (y1 - y0 + 1), surface, b, o));
					return;
				}
			}
			runs.add(new Blocks.Run(x, z, y0, y1 - y0 + 1, surface, b, o));
		}
	}

	@Test
	void theMappedListsGiveWhatAPlainListGives() {
		SplittableRandom rng = new SplittableRandom(11);
		for (int n = 0; n < 300; n++) {
			Blocks b = new Blocks();
			Plain p = new Plain();
			int names = rng.nextInt(1, 60);
			for (int k = 0; k < 400; k++) {
				int op = rng.nextInt(100);
				String block = "minecraft:b" + rng.nextInt(names);
				String only = rng.nextInt(3) == 0 ? null : "#minecraft:f" + rng.nextInt(names / 2 + 1);
				if (op < 90) {
					int x = rng.nextInt(4), z = rng.nextInt(4), y0 = rng.nextInt(-5, 20);
					int y1 = y0 + rng.nextInt(-1, 6);
					boolean surface = rng.nextBoolean();
					b.put(x, z, y0, y1, block, only, surface);
					p.put(x, z, y0, y1, block, only, surface);
				} else if (op < 94) {
					List<String> more = List.of(block, "minecraft:extra" + k, block);
					b.palette.addAll(more);
					p.palette.addAll(more);
				} else if (op < 96) {
					b.palette.clear();
					p.palette.clear();
					b.filters.clear();
					p.filters.clear();
				} else if (op < 98 && !p.palette.isEmpty()) {
					int i = rng.nextInt(p.palette.size());
					b.palette.set(i, block);
					p.palette.set(i, block);
				} else {
					b.filters.add(only == null ? "#minecraft:none" : only);
					p.filters.add(only == null ? "#minecraft:none" : only);
				}
				assertEquals(p.palette.indexOf(block), b.palette.indexOf(block), "case " + n + " step " + k);
			}
			assertEquals(p.palette, b.palette, "case " + n);
			assertEquals(p.filters, b.filters, "case " + n);
			assertEquals(p.runs, b.runs, "case " + n);
		}
	}
}
