package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The strike's land played whole on four made-up lands and looked over block by block. */
class NlLandTest {
	private static final int BX = 1000, BZ = -2000;
	private static final double[] ME = {150, 0, 200};

	private static NlWorld world(NlWorld.Land kind) {
		NlWorld w = new NlWorld(kind, BX, BZ, 345, new double[] {ME[0], 0, ME[2]});
		w.me[1] = w.top((int) ME[0], (int) ME[2], true) - NlWorld.BY - 1;
		return w;
	}

	/** What hangs in the air: anything not joined to the ground through a face or an edge, and what lies on nothing. */
	static List<String> floating(NlWorld w) {
		int n = w.v.length, h = NlWorld.H, row = w.w * h;
		boolean[] solid = new boolean[w.names.size()];
		for (int i = 0; i < solid.length; i++) {
			solid[i] = NlWorld.solid(w.names.get(i));
		}
		boolean[] held = new boolean[n];
		ArrayDeque<Integer> next = new ArrayDeque<>();
		for (int i = 0; i < n; i += h) {
			held[i] = true;
			next.add(i);
		}
		int[] d = {1, -1, h, -h, row, -row, h + 1, h - 1, -h + 1, -h - 1, row + 1, row - 1, -row + 1, -row - 1, row + h, row - h, -row + h, -row - h};
		while (!next.isEmpty()) {
			int i = next.poll();
			for (int s : d) {
				int j = i + s;
				if (j >= 0 && j < n && !held[j] && solid[w.v[j]]) {
					held[j] = true;
					next.add(j);
				}
			}
		}
		List<String> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			String b = w.names.get(w.v[i]);
			boolean lies = b.contains("carpet") || b.contains("snow[") || b.contains(":fire");
			if (solid[w.v[i]] && !held[i] || lies && (i % h == 0 || !solid[w.v[i - 1]])) {
				out.add(b + " at " + (i / h % w.w - w.half) + " " + (i % h + NlWorld.Y0 - NlWorld.BY) + " " + (i / row - w.half));
			}
		}
		return out;
	}

	/** Water and lava with open air beside or under them where there was none before the strike. */
	static List<String> loose(NlWorld w, short[] before, List<String> names) {
		List<String> out = new ArrayList<>();
		int h = NlWorld.H, row = w.w * h;
		int[] d = {-1, h, -h, row, -row};
		for (int i = row + h; i < w.v.length - row - h; i++) {
			String b = w.names.get(w.v[i]);
			if (!b.contains("water") && !b.contains(":lava")) {
				continue;
			}
			for (int s : d) {
				int j = i + s, x = j / h % w.w - w.half;
				if (Math.abs(x) == w.half) {
					continue;
				}
				String o = w.names.get(w.v[j]), was = names.get(before[j]);
				if (!NlWorld.solid(o) && !o.contains("water") && !o.contains("lava") && (NlWorld.solid(was) || was.contains("water") || was.contains("lava"))) {
					out.add(b + " at " + (i / h % w.w - w.half) + " " + (i % h + NlWorld.Y0 - NlWorld.BY) + " " + (i / row - w.half));
				}
			}
		}
		return out;
	}

	@ParameterizedTest
	@EnumSource(NlWorld.Land.class)
	void nothingIsLeftFloatingOrAbleToFlow(NlWorld.Land kind) {
		NlWorld w = world(kind);
		short[] before = w.v.clone();
		assertEquals(0, floating(w).size(), "the land itself");
		w.start(37);
		for (float t : new float[] {17, 26.5f, 51}) {
			w.play(t);
			List<String> f = floating(w);
			assertTrue(f.isEmpty(), () -> kind + " at " + t + " s, " + f.size() + " float: " + f.subList(0, Math.min(12, f.size())));
			List<String> l = loose(w, before, w.names);
			assertTrue(l.isEmpty(), () -> kind + " at " + t + " s, " + l.size() + " can flow: " + l.subList(0, Math.min(12, l.size())));
		}
		assertTrue(w.problems.isEmpty(), () -> String.join("\n", w.problems));
	}

	@ParameterizedTest
	@EnumSource(NlWorld.Land.class)
	void everyPieceOfDebrisLiesAsItLanded(NlWorld.Land kind) {
		NlWorld w = world(kind);
		w.start(37).play(NlClock.HIT);
		float[] rest = w.words.get(NlWords.REST);
		assertTrue(rest != null && w.words.containsKey(NlWords.RESTED), "the rests are out before the blast");
		List<NlDebris.Piece> pieces = NlDebris.pieces(w.geo);
		Map<Integer, Float> laidAt = new HashMap<>();
		w.watch = (t, b) -> {
			if (!Float.isNaN(b.landing)) {
				for (int i = 0; i < pieces.size(); i++) {
					if (b.landing == pieces.get(i).t1()) {
						laidAt.put(i, t);
					}
				}
			}
		};
		w.play(33.9f + 6);
		int landed = 0;
		for (NlDebris.Piece p : pieces) {
			float r = rest[p.index()];
			if (Float.isNaN(r)) {
				continue;
			}
			landed++;
			assertEquals(p.t1(), laidAt.get(p.index()), 1e-3, "on its tick");
			for (NlModel.Vox v : p.model().voxels) {
				int[] d = p.laid(v.x(), v.y(), v.z());
				assertEquals(v.block(), w.get((int) Math.floor(p.x1()) + d[0], NlWorld.BY + 1 + (int) r + d[1], (int) Math.floor(p.z1()) + d[2]), () -> kind + ", piece " + p.index() + " " + p.kind() + " at " + p.x1() + " " + r + " " + p.z1() + ", block " + v);
			}
		}
		assertTrue(landed > (kind == NlWorld.Land.FLAT || kind == NlWorld.Land.FOREST ? 112 : 55), kind + ": " + landed + " landed");
	}

	@Test
	void theCutsOpenAsTheirBeamsPass() {
		NlWorld w = world(NlWorld.Land.FLAT);
		w.start(37);
		for (float t = 7; t < 19.5f; t += 0.2f) {
			w.play(t);
			for (int i = 0; i < NlBeams.DEER; i++) {
				double[] a = NlBeams.at(w.geo, i, t - 0.12), b = NlBeams.at(w.geo, i, t + 0.15);
				if (i == 0 && a != null && b != null && a[2] > 0.99 && b[2] > 0.99 && Math.hypot(a[0], a[1]) < 195 && Math.hypot(a[0], a[1]) > 20) {
					float at = t;
					assertTrue(w.top((int) Math.floor(a[0] + 0.5), (int) Math.floor(a[1] + 0.5), true) < NlWorld.BY - 2, () -> "open behind the beam at " + at);
				}
			}
		}
		for (NlBeams.Cut c : NlBeams.cuts(w.geo)) {
			int x = (int) Math.round((c.ax() + c.bx()) / 2 + 0.01 * (c.bx() - c.ax())), z = (int) Math.round((c.az() + c.bz()) / 2 + 0.01 * (c.bz() - c.az()));
			assertTrue(w.top(x, z, true) < NlWorld.BY - 2, "cut " + c.run() + "/" + c.deer());
		}
	}

	@Test
	void theCraterOpensWithTheWaveAndNothingIsHeavy() {
		NlWorld w = world(NlWorld.Land.FOREST);
		w.start(37).play(NlClock.HIT);
		assertTrue(w.top(12, 30, true) > NlWorld.BY - 14, "not before the hit");
		w.play(NlClock.HIT + 1.2f);
		assertTrue(w.top(12, 30, true) < NlWorld.BY - 30, "the middle is open");
		w.play(NlClock.HIT + 5.5f);
		assertTrue(w.top(60, 40, true) < NlWorld.BY - 12, "all of it is");
		assertTrue(w.commands.stream().filter(e -> e.cmd().startsWith("forceload add")).count() > 0);
		w.play(51.5f);
		int most = w.blocksAt.values().stream().max(Integer::compare).orElse(0), chunks = w.chunksAt.values().stream().mapToInt(java.util.Set::size).max().orElse(0);
		System.out.printf("naughty list: at most %d blocks and %d chunks a tick; stages %.0f ms in all, the worst %.1f ms at %.2f s%n", most, chunks, w.total, w.worst, w.worstAt);
		assertTrue(most < 140_000, "blocks in a tick: " + most);
	}

	@Test
	void theOneThrownAtThemKeepsClearOfThem() {
		for (NlWorld.Land kind : NlWorld.Land.values()) {
			NlWorld w = world(kind);
			int px = (int) ME[0], pz = (int) ME[2], was = w.top(px, pz, true);
			w.start(37).play(51);
			assertEquals(was, w.top(px, pz, true), 1, kind + ": the ground under them");
			for (int y = was; y < was + 2; y++) {
				assertFalse(NlWorld.solid(w.get(px, y, pz)), kind + ": nothing in them");
			}
		}
	}

	@Test
	void theStarHangsWhereItIsSaidTo() {
		NlWorld w = world(NlWorld.Land.HILLS);
		w.start(37).play(NlClock.STAR - 0.1f);
		double[] s = NlLand.star(w.geo);
		int y = NlWorld.BY + 1 + (int) Math.floor(s[1]);
		assertEquals("minecraft:air", w.get(0, y, 0));
		w.play(NlClock.STAR + 0.1f);
		assertEquals("minecraft:sea_lantern", w.get(0, y, 0));
	}

	@Test
	void theirOwnLandWhereTheyStandFarOff() {
		double[] me = {0, 0, 560};
		NlWorld w = new NlWorld(NlWorld.Land.FOREST, BX, BZ, 345, me);
		w.start(37).play(51);
		assertTrue(w.problems.isEmpty(), () -> String.join("\n", w.problems));
		assertTrue(w.words.containsKey(NlWords.REST));
	}

	/** The tree is whole within two seconds of its time; with the world behind, it waits for its ground, then goes ahead of the rest. */
	@Test
	void theTreeStandsBeforeItsStarHoweverLateTheLandIs() {
		for (boolean late : new boolean[] {false, true}) {
			NlWorld w = world(NlWorld.Land.FOREST);
			w.start(37).play(NlClock.HIT);
			w.stuck = late;
			w.play(NlClock.TREE + (late ? 3 : 2));
			if (late) {
				assertEquals(0, standing(w), 0.35, "not before its ground is dug");
				w.stuck = false;
				w.edit(NlClock.TREE + 3, flush());
				w.play(NlClock.TREE + 5.2f);
			}
			assertEquals(1, standing(w), 0.001, "the tree, late: " + late);
			w.play(51.5f);
			assertEquals(1, standing(w), 0.001, "and to the end, late: " + late);
		}
	}

	private static dev.orbital.Blocks flush() {
		dev.orbital.Blocks b = new dev.orbital.Blocks();
		b.made = () -> {};
		return b;
	}

	/** The share of the tree's blocks that are in. */
	private static double standing(NlWorld w) {
		int n = 0;
		var tree = NlTree.blocks(w.geo);
		for (NlTree.Vox v : tree) {
			n += w.get(v.x(), NlWorld.BY + 1 + NlTree.FLOOR + v.y(), v.z()).equals(v.block()) ? 1 : 0;
		}
		return (double) n / tree.size();
	}
}
