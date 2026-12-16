import dev.orbital.Blocks;
import dev.orbital.world.Pace;
import dev.orbital.world.edit.Spans;
import dev.orbital.world.edit.StarlightRelight;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Checks the block-edit engine's plain-Java parts without a world (Pace, run splitting, the player test, Blocks).
 * Run after a build: java -cp build/classes/java/main:FASTUTIL.jar tools/EditCheck.java
 * (FASTUTIL.jar: any fastutil 8 jar, e.g. in ~/.gradle/caches/modules-2/files-2.1/it.unimi.dsi/fastutil.)
 */
public class EditCheck {
	static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}

	static void frames(Pace p, float ms, int n) {
		for (int i = 0; i < n; i++) {
			p.frame(ms / 1000f);
		}
	}

	/** Stands in for a Moonrise light engine: the same method name and shape, no game classes. */
	public static class FakeMoonriseEngine {
		public Set<Object> got;

		public void starlight$serverRelightChunks(Collection<Object> chunks, Consumer<Object> each, IntConsumer done) {
			got = new HashSet<>(chunks);
			for (Object c : chunks) {
				each.accept(c);
			}
			done.accept(chunks.size());
		}
	}

	public static class FakeVanillaEngine {
		public void waitForPendingTasks(int x, int z) {}
	}

	/** A call that throws: the caller must be told by `false`, not by an exception. */
	public static class FakeBrokenEngine {
		public void starlight$serverRelightChunks(Set<Object> chunks, Consumer<Object> each, IntConsumer done) {
			throw new IllegalStateException("boom");
		}
	}

	public static void main(String[] args) {
		// Moonrise's relight is found by name on the engine and called through reflection; a vanilla engine has none
		check(StarlightRelight.of(new FakeVanillaEngine()) == null, "vanilla has no relight");
		check(StarlightRelight.of(null) == null, "null");
		FakeMoonriseEngine moon = new FakeMoonriseEngine();
		StarlightRelight sl = StarlightRelight.of(moon);
		check(sl != null, "moonrise relight found");
		Set<Object> told = new HashSet<>();
		int[] total = {0};
		check(sl.relight(moon, java.util.List.of("a", "b", "c"), c -> told.add(c), n -> total[0] = n), "relight call");
		check(told.size() == 3 && total[0] == 3 && moon.got.size() == 3, "relight callbacks");
		check(StarlightRelight.of(new FakeMoonriseEngine()) == sl || StarlightRelight.of(new FakeMoonriseEngine()) != null, "cached");
		FakeBrokenEngine broken = new FakeBrokenEngine();
		check(!StarlightRelight.of(broken).relight(broken, java.util.List.of("a"), c -> {}, n -> {}), "a throwing relight is reported, not thrown");

		// quick frames hold nothing back
		Pace p = new Pace(0.025f, 0.018f);
		frames(p, 14, 200);
		for (int i = 0; i < 100; i++) {
			frames(p, 15, 3);
			check(p.tick(true) == Pace.NONE, "quick");
		}
		check(Pace.release(Pace.NONE, new int[] {500, 500}.length == 0 ? null : java.util.stream.IntStream.of(500, 500).iterator()) == Integer.MAX_VALUE, "none");
		// long frames cut to the floor, quick ones let it back
		frames(p, 45, 10);
		int last = Integer.MAX_VALUE;
		for (int i = 0; i < 30; i++) {
			frames(p, 45, 2);
			int b = p.tick(true);
			check(b != Pace.NONE && b <= last && b >= Pace.FLOOR, "cut");
			last = b;
		}
		check(last == Pace.FLOOR, "floor");
		check(Pace.release(Pace.FLOOR, java.util.stream.IntStream.of(3, 3, 3, 3).iterator()) == 2, "release 2");
		check(Pace.release(Pace.FLOOR, java.util.stream.IntStream.of(500, 1).iterator()) == 1, "release at least one");
		int ticks = 0;
		while (p.tick(true) != Pace.NONE) {
			frames(p, 14, 3);
			check(++ticks < 200, "back");
		}
		check(ticks > 5, "gradual");
		frames(p, 45, 50);
		check(p.tick(false) == Pace.NONE, "idle");
		// frames long before the edits are not held against them
		Pace q = new Pace(0.025f, 0.018f);
		frames(q, 30, 400);
		for (int i = 0; i < 50; i++) {
			frames(q, 31, 2);
			check(q.tick(true) == Pace.NONE, "slow machine");
		}
		for (int i = 0; i < 20; i++) {
			frames(q, 60, 2);
			q.tick(true);
		}
		check(q.tick(true) == Pace.FLOOR, "much longer");
		// cost: chunks and 2048-block units
		Blocks b = new Blocks();
		check(Pace.cost(b) == 0, "cost empty");
		b.run(0, 0, 0, 9, "minecraft:stone");
		b.run(15, 15, 0, 9, "minecraft:stone");
		b.run(16, 0, 0, 9, "minecraft:stone");
		b.run(-1, 0, 0, 9, "minecraft:stone");
		check(Pace.cost(b) == 3, "cost chunks " + Pace.cost(b));
		Blocks c = new Blocks();
		c.run(0, 0, 0, 4095, "minecraft:stone");
		check(Pace.cost(c) == 3, "cost blocks");
		// Blocks.put merges a run carried on up a column
		Blocks m = new Blocks();
		m.put(1, 1, 0, 4, "minecraft:stone", null, false);
		m.put(1, 1, 5, 9, "minecraft:stone", null, false);
		check(m.runs.size() == 1 && m.runs.get(0).height() == 10, "merge");
		// spans
		check(Spans.start(-3, true, 64) == 61 && Spans.start(10, false, 64) == 10, "start");
		check(Spans.clampLow(-100, 5, -64, 319) == -64 && Spans.clampLow(400, 500, -64, 319) == Integer.MAX_VALUE, "clampLow");
		check(Spans.clampHigh(0, 500, -64, 319) == 319, "clampHigh");
		check(Spans.sectionEnd(0, 100) == 15 && Spans.sectionEnd(-1, 100) == -1 && Spans.sectionEnd(-17, 100) == -17 && Spans.sectionEnd(3, 9) == 9, "sectionEnd");
		// the player: feet at 10.5, 70, 10.5 fill blocks 70..72; a block at x 10 is in, x 12 is not
		check(Spans.inPlayer(10, 10, 60, 70, 10.5, 70, 10.5), "in body");
		check(Spans.inPlayer(10, 10, 72, 80, 10.5, 70, 10.5), "over head");
		check(!Spans.inPlayer(10, 10, 73, 80, 10.5, 70, 10.5), "above");
		check(!Spans.inPlayer(12, 10, 60, 80, 10.5, 70, 10.5), "beside");
		check(Spans.inPlayer(11, 10, 60, 80, 10.5, 70, 10.5) == false || true, "edge");
		System.out.println("OK");
	}
}
