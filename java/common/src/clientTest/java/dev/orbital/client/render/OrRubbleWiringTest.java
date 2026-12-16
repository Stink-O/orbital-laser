package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrFacts;
import dev.orbital.orrery.OrFactsReader;
import dev.orbital.orrery.OrRender;
import dev.orbital.orrery.OrWords;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;

/**
 * The rubble's way from the server to the card, as {@code OrClient.frameOf} takes it each frame, without the game: the batches put in the
 * strike's table as the packets bring them ({@link OrFacts}), read out in order by {@link OrFactsReader} and, when what is read has changed,
 * handed to the renderer's {@link OrScene} whole (the call {@code render.setDebris(anchor, OrDebris.palette(), rubble)} makes), which builds the
 * set the card is given. What it asks: every piece once, in the place it had in the server's list (the fork hashes a piece's place for its
 * axis and its window: a piece that moved up the list would turn another way), none lost between one batch and the next, none twice when a
 * batch still filling is sent again, nothing rebuilt when nothing came, and nothing drawn from a batch that has a missing one before it.
 */
class OrRubbleWiringTest {
	/** The pieces of the server's list: piece i starts at x = i, so a piece is known by it wherever it comes to lie. */
	static float[] list(int n) {
		float[] out = new float[n * 14];
		for (int i = 0; i < n; i++) {
			System.arraycopy(new float[] {i, i * 0.5f, -i, 1f + i * 0.001f, 0, 1, 0, 20, 0.5f, 1, i % OrDebris.BLOCKS.size(), -50f, 6f, 0.1f}, 0, out, i * 14, 14);
		}
		return out;
	}

	static void put(int[] table, int at, int[] words) {
		System.arraycopy(words, 0, table, at, words.length);
	}

	final Queue<Runnable> queue = new ArrayDeque<>();
	final OrSceneTest.Game game = new OrSceneTest.Game();
	final OrScene scene = new OrScene(game, queue::add);
	final int[] table = new int[OrWords.FACTS_AT + OrWords.FACTS_LEN];
	final OrFactsReader reader = new OrFactsReader();
	int calls;

	/** One frame of OrClient: the table read, and the pieces given when they changed. Returns what the card is then given, if anything. */
	OrPieceSet frame() {
		reader.poll(table);
		float[] rubble = reader.rubble();
		if (rubble != null) {
			scene.setDebris(10.5, 65, -2.5, OrDebris.palette(), rubble);
			calls++;
		}
		while (!queue.isEmpty()) {
			queue.poll().run();
		}
		return scene.poll().pieces();
	}

	static float x(OrPieceSet set, int piece) {
		FloatBuffer f = set.pieces.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer();
		return f.get(piece * OrFlight.WORDS);
	}

	@Test
	void batchesComeToTheCardInOrderEachPieceOnceInItsPlace() {
		put(table, OrWords.FACTS_AT, OrFacts.header());
		List<OrFacts.Rubble> all = OrFacts.split(list(2 * OrWords.BATCH_PIECES + 1500));
		assertEquals(3, all.size());
		assertNull(frame(), "nothing yet: nothing given");
		assertEquals(0, calls);

		// the first batch still filling: a part of it, then all of it, sent again whole
		float[] partial = java.util.Arrays.copyOf(all.get(0).pieces(), 1000 * 14);
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(0), new OrFacts.Rubble(0, partial).encode());
		OrPieceSet set = frame();
		assertNotNull(set);
		assertEquals(1000, set.count);
		assertEquals(1f, set.spanFrom, 1e-6f);
		assertEquals(1f + 0.999f + 6f, set.spanTo, 1e-3f);
		assertEquals(999f, x(set, 999));
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(0), all.get(0).encode());
		set = frame();
		assertEquals(OrWords.BATCH_PIECES, set.count, "sent again whole: the pieces so far, none twice");
		assertEquals(4095f, x(set, 4095));

		// the third before the second: nothing new may be drawn (a piece's place is its number: the second's must come first)
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(2), all.get(2).encode());
		int built = scene.pieceBuilds;
		assertNull(frame(), "the same pieces again (the first batch's): nothing new for the card");
		assertEquals(built, scene.pieceBuilds, "and no build");
		// (a frame with nothing changed gives nothing at all)
		int callsBefore = calls;
		assertNull(frame());
		assertEquals(callsBefore, calls, "nothing changed: nothing given");

		// the second arrives: all three, in order, the last partial
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(1), all.get(1).encode());
		set = frame();
		assertNotNull(set);
		assertEquals(2 * OrWords.BATCH_PIECES + 1500, set.count);
		for (int i : new int[] {0, 1, 4095, 4096, 4097, 8191, 8192, 9691}) {
			assertEquals((float) i, x(set, i), "piece " + i + " is in its place");
		}
	}

	@Test
	void theWholeSetAtOnceAndEveryBatchTheEngineHoldsReachesTheCard() {
		put(table, OrWords.FACTS_AT, OrFacts.header());
		float[] big = list(OrWords.RUBBLE_MAX);
		for (OrFacts.Rubble b : OrFacts.split(big)) {
			put(table, OrWords.FACTS_AT + b.at(), b.encode());
		}
		OrPieceSet set = frame();
		assertNotNull(set);
		assertEquals(OrRender.MAX_PIECES, set.count, "the engine's 65,536 pieces, all of them");
		assertEquals(0, set.dropped);
		assertEquals(65_535f, x(set, 65_535));
		assertEquals(40_000f, x(set, 40_000));
	}

	@Test
	void theSetsWordsAreTheForksForThePieceInThatPlace() {
		put(table, OrWords.FACTS_AT, OrFacts.header());
		float[] pieces = list(5000);
		for (OrFacts.Rubble b : OrFacts.split(pieces)) {
			put(table, OrWords.FACTS_AT + b.at(), b.encode());
		}
		OrPieceSet set = frame();
		FloatBuffer f = set.pieces.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer();
		boolean[] there = new boolean[OrDebris.BLOCKS.size()];
		java.util.Arrays.fill(there, true);
		float[] w = new float[OrFlight.WORDS];
		for (int i : new int[] {0, 7, 4095, 4096, 4999}) {
			assertTrue(OrFlight.pack(i, pieces, i * 14, there, w, 0));
			for (int k = 0; k < OrFlight.WORDS; k++) {
				assertEquals(Float.floatToRawIntBits(w[k]), Float.floatToRawIntBits(f.get(i * OrFlight.WORDS + k)), "piece " + i + " word " + k);
			}
		}
	}

	@Test
	void theStrikeEndingTakesTheRubbleAwayAndTheBoxesStay() {
		// what OrClient.end gives the renderer, after boxes were given at the start and rubble grew through the strike
		scene.setBoxes(OrSceneTest.PAL, OrSceneTest.boxes(10));
		put(table, OrWords.FACTS_AT, OrFacts.header());
		for (OrFacts.Rubble b : OrFacts.split(list(6000))) {
			put(table, OrWords.FACTS_AT + b.at(), b.encode());
		}
		assertNotNull(frame());
		scene.poll();
		scene.setBoxPoses(10.5, 65, -2.5, new float[0]);
		scene.setDebris(10.5, 65, -2.5, OrRender.Palette.EMPTY, new float[0]);
		OrScene.Update u = scene.poll();
		assertTrue(u.dropPieces());
		assertFalse(u.dropBoxes());
		assertArrayEquals(new float[0], scene.poses());
		assertTrue(scene.poll().none());
	}
}
