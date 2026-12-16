package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrMachine;
import dev.orbital.orrery.OrPlan;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

/**
 * The land a shot waits for before its strike begins (FireHold, StrikeLand.Early; java/docs/orrery-port/W1-land-first.md): only the Orrery
 * asks for it, the chunks are the ones within the radius and cover every place its early stages read, and the edits that keep a cut for a
 * chunk not loaded are the Orrery's cuts only.
 */
class LandFirstTest {
	@Test
	void onlyTheOrreryWaitsForItsLand() {
		for (Laser l : Laser.ALL) {
			LaserSpec s = LaserSpec.of(l);
			assertEquals(l == Laser.ORRERY ? 128 : 0, s.landFirst(), l.key() + "'s land first");
			if (s.landFirst() > 0) {
				assertTrue(StrikeLand.forcedLand(s), l.key() + " holds its land with the forced-like ticket, which is what the shot's land is made of");
			}
		}
	}

	@Test
	void theChunksAreThoseWithinTheRadiusNearestFirst() {
		for (int[] at : new int[][] {{0, 0}, {5, -3}, {-17, 250}, {1000, -1000}, {15, 16}}) {
			long[] set = StrikeLand.chunksWithin(at[0], at[1], 128);
			assertEquals(set.length, new LongOpenHashSet(set).size(), "every chunk once");
			assertEquals(ChunkPos.pack(at[0] >> 4, at[1] >> 4), set[0], "the target's own chunk first");
			double last = -1;
			for (long k : set) {
				double dx = ChunkPos.getX(k) - (at[0] >> 4), dz = ChunkPos.getZ(k) - (at[1] >> 4);
				assertTrue(dx * dx + dz * dz >= last, "nearest the target's chunk first");
				last = dx * dx + dz * dz;
			}
			// (every block within the radius is in a chunk of the set, and no chunk of the set is further from the target than the radius)
			LongOpenHashSet in = new LongOpenHashSet(set);
			for (int x = at[0] - 128; x <= at[0] + 128; x += 3) {
				for (int z = at[1] - 128; z <= at[1] + 128; z += 3) {
					if ((x - at[0]) * (x - at[0]) + (z - at[1]) * (z - at[1]) <= 128 * 128) {
						assertTrue(in.contains(ChunkPos.pack(x >> 4, z >> 4)), "block " + x + " " + z + " is in the set");
					}
				}
			}
			for (long k : set) {
				int x0 = ChunkPos.getX(k) * 16, z0 = ChunkPos.getZ(k) * 16;
				double dx = Math.max(Math.max(x0 - at[0], at[0] - (x0 + 15)), 0), dz = Math.max(Math.max(z0 - at[1], at[1] - (z0 + 15)), 0);
				assertTrue(dx * dx + dz * dz <= 128.0 * 128.0, "chunk " + ChunkPos.getX(k) + " " + ChunkPos.getZ(k) + " is within the radius");
			}
		}
		// (the Orrery's: 128 blocks is some 240 chunks; its own tickets are the 361 of the 19 x 19 round it)
		long n = StrikeLand.chunksWithin(0, 0, 128).length;
		assertTrue(n > 200 && n < 300, "chunks: " + n);
		assertTrue(n < 361);
	}

	/** Every place the Orrery's plan surveys and reads in its first moments is in a chunk the shot waits for. */
	@Test
	void everyPlaceTheEarlyStagesReadIsInTheSet() {
		int worst = 0;
		for (int seed = 0; seed < 400; seed += 7) {
			for (int[] at : new int[][] {{0, 0}, {123, -77}, {-4096, 4000}}) {
				// (as the firer stood: on land the islands lift, so the rider's island stays: both)
				for (double[] me : new double[][] {{at[0] + 200.5, 70, at[1]}, {at[0] + 10.5, 70, at[1] + 3.5}}) {
					OrPlan.Made m = OrPlan.planned(Laser.ORRERY, at[0], 64, at[1], true, "minecraft:overworld", seed, me, () -> null, false, -1L);
					LongOpenHashSet in = new LongOpenHashSet(StrikeLand.chunksWithin(at[0], at[1], 128));
					List<int[]> places = new ArrayList<>();
					for (Plan.Ev e : m.events()) {
						if (e.act() instanceof Plan.Survey sv) {
							for (int i = 0; i < sv.xz().length; i += 2) {
								places.add(new int[] {sv.xz()[i], sv.xz()[i + 1]});
							}
						}
						if (e.act() instanceof Plan.Read r) {
							for (int i = 0; i < r.xz().length; i += 2) {
								places.add(new int[] {r.xz()[i], r.xz()[i + 1]});
							}
						}
					}
					// (the gears' places, read once the heights are in: from the geo the plan made)
					for (int[] look : OrMachine.gearLooks(m.geo())) {
						places.add(new int[] {m.geo().origin[0] + look[0], m.geo().origin[2] + look[1]});
					}
					for (int[] p : places) {
						assertTrue(in.contains(ChunkPos.pack(p[0] >> 4, p[1] >> 4)), "seed " + seed + ": a place read at " + (p[0] - at[0]) + " " + (p[1] - at[1]) + " is in a chunk of the set");
						worst = Math.max(worst, (int) Math.ceil(Math.hypot(p[0] - at[0], p[1] - at[1])));
					}
					assertFalse(places.isEmpty());
				}
			}
		}
		System.out.println("[orbital-test] land first: the farthest place the Orrery's early stages read is " + worst + " blocks from its target (the shot waits for 128)");
		assertTrue(worst <= 128);
	}

	@Test
	void anEditKeepsItsLateFlagsThroughLike() {
		Blocks b = new Blocks();
		assertFalse(b.keepLate, "an edit does not ask to be kept unless it says so");
		b.keepLate = true;
		b.lateUntil = 35.0f;
		Blocks c = b.like();
		assertTrue(c.keepLate);
		assertEquals(35.0f, c.lateUntil);
		assertFalse(new Blocks().like().keepLate);
	}
}
