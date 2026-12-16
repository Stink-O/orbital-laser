package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The low-spec round's changes (2026-12-03): the short-heap signal, the pace it gives, and a wave's split as before. */
class LowSpecTest {
	@Test
	void heapShortWithHysteresis() {
		HeapPressure.reset();
		assertFalse(HeapPressure.isShort());
		HeapPressure.seen(0.5);
		assertFalse(HeapPressure.isShort());
		HeapPressure.seen(0.8);
		assertTrue(HeapPressure.isShort() || !HeapPressure.ENABLED);
		// (still short between the bounds, over only once it falls under OFF)
		HeapPressure.seen(0.7);
		assertTrue(HeapPressure.isShort() || !HeapPressure.ENABLED);
		HeapPressure.seen(0.55);
		assertFalse(HeapPressure.isShort());
		assertTrue(HeapPressure.shortWithin(60) || !HeapPressure.ENABLED, "short lately");
		assertTrue(HeapPressure.heapPool("G1 Old Gen") && HeapPressure.heapPool("ZGC Old Generation") && !HeapPressure.heapPool("Metaspace")
				&& !HeapPressure.heapPool("CodeHeap 'non-profiled nmethods'"));
		HeapPressure.reset();
	}

	@Test
	void aShortHeapPacesAsLongFrames() {
		Pace p = new Pace(0.025f, 0.018f);
		for (int i = 0; i < 60; i++) {
			p.frame(1f / 60f);
		}
		assertEquals(Pace.NONE, p.tick(true, false, false), "quick frames, heap fine: nothing held back");
		int b = p.tick(true, false, true);
		assertTrue(b != Pace.NONE && b < Pace.MAX, "heap short: cut back");
		int last = b;
		for (int i = 0; i < 40; i++) {
			last = p.tick(true, false, true);
		}
		assertEquals(Pace.FLOOR, last, "down to the floor, never stopped");
		assertEquals(Pace.HIDDEN, p.tick(true, true, true), "the land behind a hold goes in as ever");
		// (the heap fine again: it grows back as after long frames)
		int grown = Pace.FLOOR;
		for (int i = 0; i < 40 && grown != Pace.NONE; i++) {
			grown = p.tick(true, false, false);
		}
		assertEquals(Pace.NONE, grown);
	}

	/** Blocks.splitBy as it was until 2026-12-03 (a boxed function asked for each run, the palette looked up by name). */
	private static List<Blocks.Timed> oldSplit(Blocks src, Blocks.When when) {
		TreeMap<Integer, Blocks> out = new TreeMap<>();
		for (Blocks.Run r : src.runs) {
			int k = (int) Math.ceil(Float.valueOf(when.at(r.x(), r.z())) / 0.05f);
			Blocks b = out.computeIfAbsent(k, kk -> src.like());
			String pal = src.palette.get(r.block());
			int block = b.palette.indexOf(pal);
			if (block < 0) {
				b.palette.add(pal);
				block = b.palette.size() - 1;
			}
			int only = -1;
			if (r.only() >= 0) {
				String f = src.filters.get(r.only());
				only = b.filters.indexOf(f);
				if (only < 0) {
					b.filters.add(f);
					only = b.filters.size() - 1;
				}
			}
			b.runs.add(new Blocks.Run(r.x(), r.z(), r.y(), r.height(), r.surface(), block, only));
		}
		List<Blocks.Timed> list = new ArrayList<>();
		out.forEach((k, b) -> list.add(new Blocks.Timed(k * 0.05f, b)));
		return list;
	}

	@Test
	void splitAsBefore() {
		Random rnd = new Random(7);
		String[] blocks = {"minecraft:air", "minecraft:stone", "minecraft:basalt", "minecraft:oak_log[axis=x]", "minecraft:water"};
		String[] filters = {null, "minecraft:air", "#minecraft:logs"};
		for (int round = 0; round < 20; round++) {
			Blocks b = new Blocks();
			b.urgent = rnd.nextBoolean();
			int cols = 200 + rnd.nextInt(400);
			for (int c = 0; c < cols; c++) {
				int x = rnd.nextInt(200) - 100, z = rnd.nextInt(200) - 100;
				int n = 1 + rnd.nextInt(4);
				int y = rnd.nextInt(60);
				for (int i = 0; i < n; i++) {
					int h = 1 + rnd.nextInt(5);
					b.put(x, z, y, y + h - 1, blocks[rnd.nextInt(blocks.length)], filters[rnd.nextInt(filters.length)], rnd.nextInt(5) == 0);
					y += h + rnd.nextInt(3);
				}
			}
			Blocks.When when = (x, z) -> (float) (Math.hypot(x, z) * 0.013 + ((x * 31 + z) & 3) * 0.02);
			List<Blocks.Timed> a = oldSplit(b, when), n = b.splitBy(when);
			assertEquals(a.size(), n.size());
			for (int i = 0; i < a.size(); i++) {
				assertEquals(a.get(i).t(), n.get(i).t());
				assertEquals(a.get(i).blocks().palette, n.get(i).blocks().palette);
				assertEquals(a.get(i).blocks().filters, n.get(i).blocks().filters);
				assertEquals(a.get(i).blocks().runs, n.get(i).blocks().runs);
				assertEquals(a.get(i).blocks().urgent, n.get(i).blocks().urgent);
			}
		}
	}
}
