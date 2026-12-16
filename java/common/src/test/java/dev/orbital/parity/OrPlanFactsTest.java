package dev.orbital.parity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.orrery.OrFacts;
import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrPlan;
import dev.orbital.orrery.OrWords;
import dev.orbital.world.Columns;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's plan played (package A, job A2): its stages run when due over the synthetic land (as the parity dump plays them), and the
 * facts it sends as table words ({@code Plan.Words} from {@code OrWords.FACTS_AT}) are read back as a client reads them
 * ({@code OrFacts.decode}), given to a fresh {@code OrGeo} built from the strike's numbers alone ({@code apply}), and held to the server's own
 * geo: the pass's words at several strike seconds equal to the word (so the land, the landings, the gears, the cracks and the shade a client
 * is sent are what the server worked out), and the rubble's batches equal to the rubble the plan made. The landing
 * simulation's knocks and blows are held to Horizon's golden in {@code tools/parity} (job A3b: the KNOCKS words equal the golden's knocks bit for bit).
 */
class OrPlanFactsTest {
	private static final int BX = 10, BY = 64, BZ = -3;
	private static final double[] ME = {10.5, 66.0, 300.0};

	private record Played(OrPlan.Made made, int[] table, int words) {}

	/** Plays the plan to its end over the land, collecting its table words. */
	private static Played play(boolean terrain) throws Exception {
		Path file = Path.of(System.getProperty("parity.land", "tools/parity/land.txt.gz"));
		Assumptions.assumeTrue(Files.exists(file), "the parity land " + file);
		ParityLand land = ParityLand.load(file);
		Columns.clear();
		OrPlan.Made made = OrPlan.planned(Laser.ORRERY, BX, BY, BZ, terrain, "minecraft:overworld", 37.0f, ME, () -> null, false, -1L);
		record Node(float t, long seq, Plan.Ev ev) {}
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> a.t != b.t ? Float.compare(a.t, b.t) : Long.compare(a.seq, b.seq));
		long[] seq = {0};
		for (Plan.Ev e : made.events()) {
			q.add(new Node(e.t(), seq[0]++, e));
		}
		int[] table = new int[OrWords.FACTS_AT + OrWords.FACTS_LEN];
		int words = 0;
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			if (e.job() != null) {
				List<Plan.Ev> more = new ArrayList<>(e.job().get());
				more.sort(Plan.BY_TIME);
				for (Plan.Ev m : more) {
					q.add(new Node(m.t(), seq[0]++, m));
				}
			} else if (e.act() instanceof Plan.Read r) {
				Columns.testAnswer(r.tag(), land.answer(r.xz(), r.below(), r.above()));
			} else if (e.act() instanceof Plan.Survey sv) {
				int[] h = new int[sv.xz().length / 2];
				for (int i = 0; i < h.length; i++) {
					h[i] = land.ground(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
				}
				Columns.testGround(sv.tag(), h);
			} else if (e.act() instanceof Plan.Words w) {
				System.arraycopy(w.words(), 0, table, w.index(), w.words().length);
				words++;
			}
		}
		return new Played(made, table, words);
	}

	private static OrGeo client(Played p, boolean terrain) {
		OrGeo geo = OrGeo.of(new int[] {BX, BY, BZ}, ME, 37.0f, terrain);
		assertTrue(OrFacts.headerOk(p.table, OrWords.FACTS_AT), "the header comes first");
		for (OrFacts.Kind kind : OrFacts.Kind.values()) {
			if (kind == OrFacts.Kind.RUBBLE) {
				continue;
			}
			OrFacts.Part part = OrFacts.decode(p.table, OrWords.FACTS_AT, kind, 0);
			if (part != null) {
				geo.apply(part);
			}
		}
		geo.noteEvents();
		return geo;
	}

	@Test
	void theFactsAClientIsSentAreTheServersLand() throws Exception {
		Played p = play(true);
		OrGeo server = p.made.geo();
		OrGeo client = client(p, true);
		for (OrFacts.Kind kind : new OrFacts.Kind[] {OrFacts.Kind.LAND, OrFacts.Kind.GEARS, OrFacts.Kind.CRACKS, OrFacts.Kind.SHADE}) {
			assertNotNull(OrFacts.decode(p.table, OrWords.FACTS_AT, kind, 0), kind + " was sent");
		}
		// (the pass's words, from the machine's rise to the strike's end: the islands, their landings, the cracks, the shade and the machine's gear)
		for (float t : new float[] {0.4f, 1.5f, 3.0f, 6.0f, 12.0f, 23.0f, 28.0f, 33.0f, 36.0f, 37.7f, 38.0f, 45.0f}) {
			assertArrayEquals(server.passWords(t), client.passWords(t), "the pass's words at " + t + " s");
		}
		assertArrayEquals(server.warpData(30.0f), client.warpData(30.0f), "the warp's data");
	}

	@Test
	void theRubbleSentIsTheRubbleMade() throws Exception {
		Played p = play(true);
		List<OrFacts.Rubble> got = new ArrayList<>();
		for (int k = 0; k < OrWords.RUBBLE_BATCHES; k++) {
			OrFacts.Part part = OrFacts.decode(p.table, OrWords.FACTS_AT, OrFacts.Kind.RUBBLE, k);
			if (part == null) {
				break;
			}
			got.add((OrFacts.Rubble) part);
		}
		float[] made = p.made.rubble().toArray();
		assertTrue(made.length > 0, "the plan made rubble");
		assertArrayEquals(made, OrFacts.pieces(got), "every piece, in the order made");
	}

	@Test
	void withTheTerrainOffOnlyTheSkyAndTheLandsNumbersGoOut() throws Exception {
		Played p = play(false);
		assertNotNull(OrFacts.decode(p.table, OrWords.FACTS_AT, OrFacts.Kind.LAND, 0));
		assertNotNull(OrFacts.decode(p.table, OrWords.FACTS_AT, OrFacts.Kind.CRACKS, 0));
		assertNull(OrFacts.decode(p.table, OrWords.FACTS_AT, OrFacts.Kind.SHADE, 0), "no land read, no shade");
		assertNull(OrFacts.decode(p.table, OrWords.FACTS_AT, OrFacts.Kind.GEARS, 0), "no gears seated");
		OrGeo client = client(p, false);
		for (float t : new float[] {1.0f, 10.0f, 30.0f, 40.0f}) {
			assertArrayEquals(p.made.geo().passWords(t), client.passWords(t), "the pass's words at " + t + " s");
		}
		assertEquals(OrWords.FACTS_AT, 16_384);
	}
}
