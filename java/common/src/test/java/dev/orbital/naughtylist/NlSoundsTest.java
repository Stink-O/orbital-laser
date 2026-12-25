package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.*;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NlSoundsTest {
	private static final Path ROOT = Path.of("common/src/main/resources/assets/orbitallaser");
	private static final double[][] PLACES = {{0, 1, 0}, {30, 1, 90}, {0, 1, 240}, {-300, 40, 200}, {0, 1, 990}};

	private static float lenOf(String name) throws Exception {
		byte[] b = Files.readAllBytes(ROOT.resolve("sounds/naughtylist/" + name + ".ogg"));
		for (int i = b.length - 14; i >= 0; i--) {
			if (b[i] == 'O' && b[i + 1] == 'g' && b[i + 2] == 'g' && b[i + 3] == 'S') {
				return ByteBuffer.wrap(b, i + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong() / 44_100f;
			}
		}
		throw new IllegalStateException(name);
	}

	@Test
	void everyCueHasItsFileAndEndsWithTheStrike() throws Exception {
		String json = Files.readString(ROOT.resolve("sounds.json"));
		Set<String> played = new HashSet<>();
		for (double[] me : PLACES) {
			for (float seed : new float[] {1, 37, 500, 997}) {
				for (NlSounds.Cue c : NlSounds.cues(new NlGeo(seed, me, null))) {
					played.add(c.role());
					assertTrue(json.contains("\"naughtylist." + c.role() + "\""), c.role());
					assertTrue(c.t() >= -NlClock.LEAD && c.vol() <= 10.001f && c.pitch() >= 0.5f && c.pitch() <= 2, c.toString());
					assertTrue(c.t() + lenOf(c.role()) / c.pitch() < NlClock.LEN + 1.5f, c + " runs past the end");
				}
			}
		}
		try (var f = Files.list(ROOT.resolve("sounds/naughtylist"))) {
			for (Path p : f.toList()) {
				String n = p.getFileName().toString().replace(".ogg", "");
				assertTrue(played.contains(n), n + " is never played");
			}
		}
	}

	@Test
	void neverMoreAtOnceThanTheGameMixes() throws Exception {
		List<NlSounds.Cue> c = NlSounds.cues(new NlGeo(37, new double[] {0, 1, 240}, null));
		for (NlSounds.Cue a : c) {
			int n = 0;
			for (NlSounds.Cue b : c) {
				n += b.t() <= a.t() && b.t() + lenOf(b.role()) / b.pitch() > a.t() ? 1 : 0;
			}
			assertTrue(n <= 24, n + " at " + a.t());
		}
	}

	@Test
	void thePlanTellsTheLandsHeights() {
		for (boolean terrain : new boolean[] {false, true}) {
			int[] asked = {0};
			List<Plan.Ev> ev = NlPlan.plan(Laser.NAUGHTY_LIST, 10, 63, -20, terrain, 37, new double[] {10.5, 64, 220}, () -> 7, tag -> {
				int[] h = new int[asked[0]];
				java.util.Arrays.fill(h, 70);
				return h;
			});
			for (Plan.Ev e : ev) {
				if (e.act() instanceof Plan.Survey s) {
					asked[0] = s.xz().length / 2;
				}
			}
			boolean told = false;
			for (Plan.Ev e : ev) {
				if (e.job() == null || e.t() != 0.15f - NlClock.LEAD) {
					continue;
				}
				for (Plan.Ev f : e.job().get()) {
					if (f.act() instanceof Plan.Words w) {
						told |= w.index() == NlWords.TOLD;
						if (w.index() == NlWords.THROW_Y) {
							assertEquals(6f, Float.intBitsToFloat(w.words()[0]));
						}
					}
				}
			}
			assertTrue(told);
		}
	}

	/** NL_CUES=DIR: strikes' cues, for tools/sounds_naughtylist.py --listen. */
	@Test
	void writeCues() throws Exception {
		String dir = System.getenv("NL_CUES");
		org.junit.jupiter.api.Assumptions.assumeTrue(dir != null);
		for (int off : new int[] {60, 240, 600}) {
			StringBuilder b = new StringBuilder();
			for (NlSounds.Cue c : NlSounds.cues(new NlGeo(37, new double[] {0, 1, off}, null))) {
				b.append(c.t()).append(' ').append(c.role()).append(' ').append(c.vol() / 10).append(' ').append(c.pitch()).append('\n');
			}
			Files.writeString(Path.of(dir, "cues-" + off + ".txt"), b);
			// (and where the sleigh is, from the target's middle, for a camera that watches it)
			StringBuilder w = new StringBuilder();
			NlGeo g = new NlGeo(37, new double[] {0, 1, off}, null);
			for (int i = 0; i <= NlClock.LEN * 20; i++) {
				double[] q = g.at(i / 20.0);
				w.append(i / 20.0).append(' ').append(q[0]).append(' ').append(q[1]).append(' ').append(q[2]).append('\n');
			}
			Files.writeString(Path.of(dir, "way-" + off + ".txt"), w);
		}
	}
}
