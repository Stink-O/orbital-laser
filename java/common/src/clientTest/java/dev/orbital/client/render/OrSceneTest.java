package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.orrery.OrRender;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;

/**
 * What the Orrery gave the renderer and for how long ({@link OrScene}: the boxes, the rubble, the poses and the clock, with no graphics
 * card in it): each way a set comes and goes. The builds run on a queue this test drains by hand, so "built since the last frame" and "still
 * being built" are things it can say; the game's models and world are a stand-in that can change.
 */
class OrSceneTest {
	static final OrRender.Palette PAL = OrRender.Palette.plain(List.of("minecraft:copper_block", "minecraft:dirt"));
	static final OrRender.Palette OTHER = OrRender.Palette.plain(List.of("minecraft:stone", "minecraft:dirt"));

	/** The game, standing in: a world, resources that can be reloaded, a count of how often it was asked to resolve. */
	static class Game implements OrScene.Resolver {
		Object world = new Object();
		Object[] stamp = {new Object(), new Object()};
		int resolved;

		@Override
		public List<OrFaces.Block> resolve(OrRender.Palette palette, String what) {
			resolved++;
			List<OrFaces.Block> out = new ArrayList<>();
			for (int i = 0; i < palette.blocks().size(); i++) {
				out.add(OrBoxSetTest.block(false, 0));
			}
			return out;
		}

		@Override
		public Object[] stamp() {
			return stamp;
		}

		@Override
		public Object world() {
			return world;
		}

		void reload() {
			stamp = new Object[] {new Object(), stamp[1]};
		}
	}

	final Game game = new Game();
	final Queue<Runnable> queue = new ArrayDeque<>();
	final OrScene scene = new OrScene(game, queue::add);

	void drain() {
		while (!queue.isEmpty()) {
			queue.poll().run();
		}
	}

	static float[] boxes(int n) {
		float[] out = new float[n * 8];
		for (int i = 0; i < n; i++) {
			System.arraycopy(OrBoxSetTest.sound(i, i % 2, i % 3), 0, out, i * 8, 8);
		}
		return out;
	}

	static float[] pieces(int n) {
		float[] out = new float[n * 14];
		for (int i = 0; i < n; i++) {
			System.arraycopy(new float[] {i, 0, 0, i * 0.01f, 0, 0, 0, 10, 0.5f, 2, i % 2, 15, 8, 0f}, 0, out, i * 14, 14);
		}
		return out;
	}

	@Test
	void aSetIsBuiltOnItsOwnThreadAndComesToTheCardOnce() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(1, 2, 3, PAL, pieces(7));
		assertEquals(2, queue.size(), "a build each, not run yet");
		assertTrue(scene.poll().none(), "nothing for the card while they are being built");
		drain();
		OrScene.Update u = scene.poll();
		assertNotNull(u.boxes());
		assertNotNull(u.pieces());
		assertEquals(5, u.boxes().count);
		assertEquals(7, u.pieces().count);
		assertFalse(u.dropBoxes() || u.dropPieces(), "nothing to let go of: they are the first");
		assertTrue(scene.poll().none(), "and they come once");
		assertArrayEquals(new double[] {1, 2, 3}, scene.pieceAnchor());
	}

	@Test
	void theSameSetAgainCostsTheCallAndNoMore() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(1, 2, 3, PAL, pieces(7));
		drain();
		scene.poll();
		int built = scene.boxBuilds + scene.pieceBuilds, resolved = game.resolved;
		for (int i = 0; i < 5; i++) {
			scene.setBoxes(PAL, boxes(5));
			scene.setDebris(1, 2, 3, OrRender.Palette.plain(List.of("minecraft:copper_block", "minecraft:dirt")), pieces(7));
		}
		assertTrue(queue.isEmpty(), "no build");
		assertTrue(scene.poll().none());
		assertEquals(built, scene.boxBuilds + scene.pieceBuilds);
		assertEquals(resolved, game.resolved, "no resolving of the palette either");
	}

	@Test
	void aNewSetReplacesTheOldWhichIsDrawnUntilTheNewIsBuilt() {
		scene.setBoxes(PAL, boxes(5));
		drain();
		assertEquals(5, scene.poll().boxes().count);
		scene.setBoxes(PAL, boxes(9));
		assertTrue(scene.poll().none(), "the old set stays on the card while the new one is built: no drop");
		drain();
		OrScene.Update u = scene.poll();
		assertEquals(9, u.boxes().count);
		assertFalse(u.dropBoxes(), "the card swaps the one for the other when it makes the new");
		// a different palette is a different set too
		scene.setBoxes(OTHER, boxes(9));
		drain();
		assertEquals(9, scene.poll().boxes().count);
	}

	@Test
	void aSetWithNothingInItRemovesTheOldAtOnce() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		scene.setBoxes(PAL, new float[0]);
		OrScene.Update u = scene.poll();
		assertTrue(u.dropBoxes());
		assertFalse(u.dropPieces());
		scene.setDebris(0, 0, 0, OrRender.Palette.EMPTY, pieces(5));
		u = scene.poll();
		assertTrue(u.dropPieces(), "an empty palette is none too");
		assertFalse(scene.hasBoxes() || scene.hasPieces());
		// removing what is not there is no drop
		scene.setBoxes(PAL, new float[0]);
		assertTrue(scene.poll().none());
	}

	@Test
	void clearLetsEverythingGoAtOnceAndAnUnfinishedBuildIsThrownAway() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		scene.setBoxPoses(1, 2, 3, new float[] {1, 2, 3, 0, 0, 0, 1, 0});
		scene.setDebrisClock(4.5f);
		// a bigger set is being built when everything is cleared
		scene.setBoxes(PAL, boxes(8));
		scene.setDebris(0, 0, 0, PAL, pieces(8));
		scene.clear();
		OrScene.Update u = scene.poll();
		assertTrue(u.dropBoxes() && u.dropPieces(), "both let go");
		assertNull(u.boxes());
		assertNull(u.pieces());
		assertFalse(scene.held());
		assertFalse(scene.hasPoses());
		assertEquals(0f, scene.clock(), "the clock is 0 after clear");
		assertEquals(0, scene.poses().length);
		drain();
		assertTrue(scene.poll().none(), "the builds that were under way come out of date and are dropped");
		// and a set given after is built and kept as the first
		scene.setBoxes(PAL, boxes(3));
		drain();
		assertEquals(3, scene.poll().boxes().count);
	}

	@Test
	void clearWithNothingHeldLetsNothingGo() {
		scene.clear();
		assertTrue(scene.poll().none());
		scene.setBoxes(PAL, boxes(2));
		scene.clear();
		drain();
		assertTrue(scene.poll().none(), "a set that was only being built and cleared: nothing was ever on the card to let go of");
	}

	@Test
	void theBoxesOutliveTheStrikeAndComeBackWhenPosed() {
		// what OrClient.end does to the renderer when the strike is over: the poses and the rubble go, the boxes stay held
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		scene.setBoxPoses(0, 0, 0, new float[] {0, 0, 0, 0, 0, 0, 1, 0});
		scene.setBoxPoses(0, 0, 0, new float[0]);
		scene.setDebris(0, 0, 0, OrRender.Palette.EMPTY, new float[0]);
		OrScene.Update u = scene.poll();
		assertTrue(u.dropPieces(), "the rubble is let go");
		assertFalse(u.dropBoxes(), "the boxes are not");
		assertTrue(scene.hasBoxes());
		assertEquals(0, scene.poses().length, "none posed: nothing drawn");
		// (the strike's own frames go on: the wreck gives its poses later)
		for (int frame = 0; frame < 100; frame++) {
			assertTrue(scene.poll().none(), "frame " + frame + ": nothing changes on the card");
		}
		scene.setBoxPoses(5, 6, 7, new float[] {1, 2, 3, 0, 0, 0, 1, 0.5f});
		assertEquals(8, scene.poses().length);
		assertArrayEquals(new double[] {5, 6, 7}, scene.poseAnchor());
		assertTrue(scene.hasBoxes());
		// until the next Orrery begins, or the world goes, or it is stopped
		scene.clear();
		assertTrue(scene.poll().dropBoxes());
		assertFalse(scene.hasBoxes());
	}

	@Test
	void aSecondStrikeAfterTheFirstEverythingFreshAndTheCardTold() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		// (OrClient.begin: clear, then the new strike's boxes)
		scene.clear();
		scene.setBoxes(PAL, boxes(5));
		drain();
		OrScene.Update u = scene.poll();
		assertTrue(u.dropBoxes() && u.dropPieces(), "the first's sets are let go in the same frame the second's come");
		assertEquals(5, u.boxes().count);
		assertNull(u.pieces());
	}

	@Test
	void anotherWorldLetsEverythingGo() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		assertNotNull(scene.poll().boxes());
		scene.setBoxPoses(0, 0, 0, new float[] {0, 0, 0, 0, 0, 0, 1, 0});
		for (int i = 0; i < 10; i++) {
			assertTrue(scene.poll().none(), "the same world: nothing happens");
		}
		// (a dimension changed: the game has another level object)
		game.world = new Object();
		OrScene.Update u = scene.poll();
		assertTrue(u.dropBoxes() && u.dropPieces(), "both let go the first frame in the other world");
		assertFalse(scene.held());
		assertFalse(scene.hasPoses());
		assertEquals(1, scene.worldLetGo);
		assertTrue(scene.poll().none(), "and once");
		// the new world's own strike is held as any
		scene.setBoxes(PAL, boxes(2));
		drain();
		assertEquals(2, scene.poll().boxes().count);
		assertTrue(scene.poll().none());
	}

	@Test
	void leavingTheWorldLetsEverythingGoToo() {
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		game.world = null;
		assertTrue(scene.poll().dropPieces(), "no world at all: it is not this one's either");
	}

	@Test
	void theWorldWatchLetsGoWithoutAFrameToAskInAndOnlyOnce() {
		// (the renderer asks each client tick, title screen or not: no level is drawn there to ask each frame)
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		assertFalse(scene.watchWorld(), "the same world: nothing to let go");
		game.world = null;
		assertTrue(scene.watchWorld(), "no world: let go at once");
		assertFalse(scene.watchWorld(), "and once");
		assertFalse(scene.held());
		OrScene.Update u = scene.poll();
		assertTrue(u.dropBoxes() && u.dropPieces(), "the card is told to let go of both");
		assertEquals(1, scene.worldLetGo);
	}

	@Test
	void aBuildStillUnderWayWhenTheWorldChangesIsNotShownInTheNextWorld() {
		scene.setBoxes(PAL, boxes(5));
		game.world = new Object();
		assertTrue(scene.poll().none(), "nothing on the card to let go of");
		drain();
		assertTrue(scene.poll().none(), "and what was being built for the other world is not shown");
		assertFalse(scene.held());
	}

	@Test
	void posesAndAClockWithNoSetAreNotAWorldsStuff() {
		// OrClient gives poses every frame and a clock; with nothing held they do not make a world change look like a let-go
		scene.setBoxPoses(0, 0, 0, new float[0]);
		scene.setDebrisClock(3f);
		game.world = new Object();
		assertTrue(scene.poll().none());
		assertEquals(0, scene.worldLetGo, "nothing was given in a world");
		assertEquals(3f, scene.clock(), "the clock is left alone");
	}

	@Test
	void whenTheGamesResourcesChangeWhatIsHeldIsResolvedAndBuiltAgainAndTheOldStaysUntilThen() {
		scene.setBoxes(PAL, boxes(5));
		scene.setDebris(0, 0, 0, PAL, pieces(5));
		drain();
		scene.poll();
		int resolved = game.resolved;
		assertTrue(scene.poll().none());
		game.reload();
		assertTrue(scene.poll().none(), "the old sets stay on the card while the new are built");
		assertEquals(2, queue.size());
		assertTrue(game.resolved > resolved, "resolved against the new models");
		drain();
		OrScene.Update u = scene.poll();
		assertEquals(5, u.boxes().count);
		assertEquals(5, u.pieces().count);
		assertTrue(scene.poll().none());
	}

	@Test
	void theRubbleGrowingBatchByBatchBuildsEachTimeAndResolvesOnce() {
		// OrClient hands the pieces to the renderer whole each time a batch comes: the list so far, 4,096 more each time
		scene.setBoxes(PAL, boxes(1));
		for (int batch = 1; batch <= 6; batch++) {
			scene.setDebris(0, 0, 0, PAL, pieces(batch * 4096));
			drain();
			OrScene.Update u = scene.poll();
			assertEquals(batch * 4096, u.pieces().count, "every piece so far, none twice, none lost");
			assertFalse(u.dropPieces());
		}
		assertEquals(6, scene.pieceBuilds);
		assertEquals(2, game.resolved, "the palette resolved once for the boxes and once for the rubble, not once a batch");
	}

	@Test
	void aBuildThatFailsLeavesTheSceneAsItWas() {
		scene.setBoxes(PAL, boxes(5));
		drain();
		assertEquals(5, scene.poll().boxes().count);
		OrScene broken = new OrScene(new Game() {
			@Override
			public List<OrFaces.Block> resolve(OrRender.Palette palette, String what) {
				return null; // (the build trips over it)
			}
		}, queue::add);
		broken.setBoxes(PAL, boxes(5));
		drain();
		assertTrue(broken.poll().none(), "no set, no crash");
		assertEquals(0, broken.boxBuilds);
	}

	@Test
	void anAnchorThatIsNotANumberLeavesTheLastPoses() {
		scene.setBoxes(PAL, boxes(5));
		scene.setBoxPoses(1, 2, 3, new float[] {1, 2, 3, 0, 0, 0, 1, 0});
		scene.setBoxPoses(Double.NaN, 2, 3, new float[0]);
		scene.setBoxPoses(1, Double.POSITIVE_INFINITY, 3, new float[0]);
		assertEquals(8, scene.poses().length);
		assertArrayEquals(new double[] {1, 2, 3}, scene.poseAnchor());
	}

	@Test
	void theClockIsTheLastOneGivenAndPosesAreCopied() {
		scene.setDebrisClock(1f);
		scene.setDebrisClock(2.5f);
		assertEquals(2.5f, scene.clock());
		float[] given = {1, 2, 3, 0, 0, 0, 1, 0};
		scene.setBoxPoses(0, 0, 0, given);
		given[0] = 99;
		assertEquals(1f, scene.poses()[0], "what the caller does with its array afterwards is its own");
		assertNotNull(scene.poses());
		assertSame(scene.poses(), scene.poses());
	}
}
