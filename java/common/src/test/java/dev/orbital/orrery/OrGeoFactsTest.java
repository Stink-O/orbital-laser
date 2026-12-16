package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Package A's side of the facts: what {@code OrGeo.part} gives the server to send comes out of {@code OrFacts.decode} and into a
 * client's {@code OrGeo.apply} as the same islands (the same poses to the bit, on land that is not flat), and a part not worked out is null.
 */
class OrGeoFactsTest {
	private static final int[] BLOCK = {10, 64, -3};
	private static final double[] ME = {10.5, 66.0, 300.0};

	/** What a client does with a part: through the table's words and back. */
	private static OrFacts.Part sent(OrFacts.Part p) {
		int[] w = p.encode();
		int[] table = new int[p.at() + w.length + 4];
		System.arraycopy(w, 0, table, p.at(), w.length);
		OrFacts.Part got = OrFacts.decode(table, 0, p.kind(), p instanceof OrFacts.Rubble r ? r.batch() : 0);
		assertNotNull(got, p.kind() + " decoded");
		return got;
	}

	/** Hilly ground under the landings, as the surveys would give it. */
	private static OrGeo served() {
		OrGeo g = OrGeo.of(BLOCK, ME, 37.0f, true);
		float[] grounds = new float[OrGeo.OR_N], rests = new float[OrGeo.OR_N];
		for (int i = 0; i < OrGeo.OR_N; i++) {
			grounds[i] = 3.0f * (float) Math.sin(i) + (i < 7 ? -9.0f : 2.0f);
			rests[i] = grounds[i] + 1.25f;
			g.base[i] = -12.0f + i * 0.5f;
		}
		g.landings(grounds);
		g.restGrounds(rests);
		return g;
	}

	@Test
	void theLandsFactsMakeTheSameIslands() {
		OrGeo server = served();
		OrGeo client = OrGeo.of(BLOCK, ME, 37.0f, true);
		client.apply(sent(server.part(OrFacts.Kind.LAND)));
		for (int i = 0; i < OrGeo.OR_N; i++) {
			assertEquals(server.base[i], client.base[i]);
			assertArrayEquals(server.land[i], client.land[i]);
			assertArrayEquals(server.landQ[i], client.landQ[i]);
			assertArrayEquals(server.rest[i], client.rest[i]);
		}
		for (int i = 1; i < OrGeo.OR_N; i++) {
			for (float t : new float[] {2.0f, 10.0f, 29.0f, 31.0f, 33.0f, 36.0f, 37.78f, 45.0f}) {
				assertArrayEquals(server.warpDataOf(i, t), client.warpDataOf(i, t), "island " + i + " at " + t);
			}
		}
	}

	@Test
	void theKnocksAndTheContactsAndTheGearsTravel() {
		OrGeo server = served();
		server.addKnock(3, new OrGeo.Knock(6.5f, 2.0f, new float[] {0.6f, 0.0f, -0.8f}, 0.1f));
		server.addKnock(3, new OrGeo.Knock(9.0f, 1.5f, new float[] {0.0f, 0.0f, 1.0f}, 0.07f));
		server.addKnock(12, new OrGeo.Knock(14.0f, 3.1f, new float[] {-1.0f, 0.0f, 0.0f}, 0.15f));
		server.addContacts(new float[] {20.0f, 1.0f, 2.0f, 3.0f, 7.0f, 5.0f, 4.0f, 5.0f, 6.0f, 7.0f});
		server.gearGround[1] = new float[] {-2.5f, 0.3f};
		server.gearGround[3] = new float[] {1.0f, 0.0f};
		OrGeo client = OrGeo.of(BLOCK, ME, 37.0f, true);
		for (OrFacts.Kind k : List.of(OrFacts.Kind.LAND, OrFacts.Kind.KNOCKS, OrFacts.Kind.CONTACTS, OrFacts.Kind.GEARS)) {
			client.apply(sent(server.part(k)));
		}
		assertEquals(2, client.knocks(3).size());
		assertEquals(1, client.knocks(12).size());
		assertEquals(9.0f, client.knocks(3).get(1).t());
		assertArrayEquals(new float[] {0.6f, 0.0f, -0.8f}, client.knocks(3).get(0).axis());
		assertEquals(0.15f, client.knocks(12).get(0).tilt());
		for (int i = 1; i < OrGeo.OR_N; i++) {
			assertArrayEquals(server.warpDataOf(i, 8.0f), client.warpDataOf(i, 8.0f), "island " + i);
			assertArrayEquals(server.warpDataOf(i, 15.0f), client.warpDataOf(i, 15.0f), "island " + i);
		}
		// (sorted by when, the older of the two first)
		assertArrayEquals(new float[] {5.0f, 4.0f, 5.0f, 6.0f, 7.0f, 20.0f, 1.0f, 2.0f, 3.0f, 7.0f}, client.contacts());
		assertNull(client.gearGround[0]);
		assertArrayEquals(new float[] {-2.5f, 0.3f}, client.gearGround[1]);
		assertNull(client.gearGround[2]);
		assertArrayEquals(new float[] {1.0f, 0.0f}, client.gearGround[3]);
		// (a part sent again whole replaces the one before)
		server.addContacts(new float[] {30.0f, 0.0f, 0.0f, 0.0f, 7.0f});
		client.apply(sent(server.part(OrFacts.Kind.CONTACTS)));
		assertEquals(15, client.contacts().length);
	}

	@Test
	void whatIsNotWorkedOutIsNull() {
		OrGeo g = OrGeo.of(BLOCK, ME, 37.0f, true);
		assertNull(g.part(OrFacts.Kind.GEARS), "no gear's ground read yet");
		assertNull(g.part(OrFacts.Kind.CRACKS), "no fracture yet");
		assertNull(g.part(OrFacts.Kind.SHADE), "no shadows baked yet");
		assertNull(g.part(OrFacts.Kind.RUBBLE), "the rubble is the plan's");
		assertNotNull(g.part(OrFacts.Kind.LAND));
		assertEquals(0, ((OrFacts.Contacts) g.part(OrFacts.Kind.CONTACTS)).blows().length);
		int total = 0;
		for (int c : ((OrFacts.Knocks) g.part(OrFacts.Kind.KNOCKS)).counts()) {
			total += c;
		}
		assertEquals(0, total);
	}

	@Test
	void theShadeAndTheCracksFactsRoundTrip() {
		OrGeo server = OrGeo.of(BLOCK, ME, 37.0f, true);
		OrShadow.Shade shade = new OrShadow.Shade();
		shade.words[100] = 7 | (9 << 5) | (40 << 12) | (200 << 20);
		shade.reach[4] = 31.5f;
		server.shade = shade;
		OrGeo client = OrGeo.of(BLOCK, ME, 37.0f, true);
		client.apply(sent(server.part(OrFacts.Kind.SHADE)));
		assertTrue(client.shade != null);
		assertArrayEquals(shade.words, client.shade.words);
		assertArrayEquals(shade.reach, client.shade.reach);
		float[] segs = new float[16];
		segs[3] = 4.5f;
		int[] words = new int[OrWords.MAP_WORDS];
		words[77] = 0x01020304;
		server.cracks = OrCracks.Cracks.ofFacts(segs, words);
		server.puffs = new float[] {4.0f, 3.5f, 1.0f, 2.0f, 0.7f};
		OrGeo c2 = OrGeo.of(BLOCK, ME, 37.0f, true);
		c2.apply(sent(server.part(OrFacts.Kind.CRACKS)));
		assertArrayEquals(segs, c2.cracks.segs);
		assertArrayEquals(words, c2.cracks.words);
		assertArrayEquals(server.puffs, c2.puffs);
	}
}
