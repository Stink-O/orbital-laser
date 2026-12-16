package dev.orbital.unloading;

import static dev.orbital.unloading.UlGeo.UL_LEN;
import static dev.orbital.unloading.UlGeo.UL_RELOAD;
import static dev.orbital.unloading.UlGeo.UL_SCAN;
import static dev.orbital.unloading.UlGeo.UL_T0;
import static dev.orbital.unloading.UlGeo.UL_T1;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Plan;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** The sounds' schedule (strike/ul_sounds.rs's tests): every cue to its file, to sounds.json and its subtitle, and to the strike's end. */
class UlSoundsTest {
	private static final int[] SEEDS = {1, 37, 123, 500, 777, 997};
	/** Where the player stands, from the last chunk's low corner (blocks): on it, 60 and 104 off, beside it, askew, and far off. */
	private static final double[][] PLACES = {{8, 8}, {68, 8}, {8, -52}, {112, 8}, {-40, 70}, {30, 30}, {20, 96}, {308, 8}, {-340, 380}, {8, 808}};
	private static final int CCX = 3, CCZ = -7;
	private static final Path ROOT = Path.of("common/src/main/resources/assets/orbitallaser");

	private record Cue(float t, String name, float volume, float pitch) {}

	private static double[] me(double[] p) {
		return new double[] {CCX * 16 + p[0], 65.0, CCZ * 16 + p[1]};
	}

	private static float away(double[] p) {
		return (float) Math.hypot(p[0] - 8.0, p[1] - 8.0);
	}

	/** A strike's cues, every stage worked out in the order it comes due, the player where `at` puts them by then (null: where they stood as it fired). */
	private static List<Cue> cues(int seed, double[] p, Function<Float, double[]> at) {
		double[][] now = {null};
		List<Plan.Ev> ev = new ArrayList<>(UlSounds.cues(seed, CCX, CCZ, me(p), UlGeo.ulReal(seed), () -> now[0]));
		for (int i = 1; i < ev.size(); i++) {
			assertTrue(ev.get(i - 1).t() <= ev.get(i).t(), "the plan in time order");
		}
		List<Cue> out = new ArrayList<>();
		while (!ev.isEmpty()) {
			int k = 0;
			for (int i = 1; i < ev.size(); i++) {
				if (ev.get(i).t() < ev.get(k).t()) {
					k = i;
				}
			}
			Plan.Ev e = ev.remove(k);
			if (e.job() != null) {
				now[0] = at == null ? null : me(at.apply(e.t()));
				for (Plan.Ev g : e.job().get()) {
					assertTrue(g.t() >= e.t() - 1e-3f, "a stage at " + e.t() + " gives a sound before it");
					ev.add(g);
				}
				now[0] = null;
			} else {
				String[] t = e.cmd().split(" ");
				assertTrue(t.length == 9 && t[0].equals("playsound") && t[2].equals("master") && t[3].equals("@s") && t[4].equals("~"), e.cmd() + ": follows the player");
				assertTrue(t[1].startsWith("orbitallaser:unloading."), t[1] + ": another laser's sound");
				out.add(new Cue(e.t(), t[1].substring("orbitallaser:unloading.".length()), Float.parseFloat(t[7]), Float.parseFloat(t[8])));
			}
		}
		out.sort((a, b) -> Float.compare(a.t, b.t));
		return out;
	}

	/** A file's length in seconds, from its last Ogg page's granule position (44.1 kHz). */
	private static float lenOf(String name) throws Exception {
		byte[] b = Files.readAllBytes(ROOT.resolve("sounds/unloading/" + name + ".ogg"));
		for (int i = b.length - 14; i >= 0; i--) {
			if (b[i] == 'O' && b[i + 1] == 'g' && b[i + 2] == 'g' && b[i + 3] == 'S') {
				return ByteBuffer.wrap(b, i + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong() / 44_100.0f;
			}
		}
		throw new IllegalStateException(name + ": no Ogg page");
	}

	private static List<Cue> of(List<Cue> c, String kind) {
		return c.stream().filter(e -> e.name.startsWith(kind)).toList();
	}

	/** Every event is in sounds.json with its file and a subtitle, every file is over by the strike's end as it is cued, nothing in the folder that no cue plays. */
	@Test
	void everyCueHasItsFileAndEndsByTheEnd() throws Exception {
		String events = Files.readString(ROOT.resolve("sounds.json"), StandardCharsets.UTF_8);
		String lang = Files.readString(ROOT.resolve("lang/en_us.json"), StandardCharsets.UTF_8);
		TreeSet<String> played = new TreeSet<>();
		for (int seed : SEEDS) {
			for (double[] p : PLACES) {
				List<Cue> c = cues(seed, p, null);
				for (Cue e : c) {
					assertTrue(e.t >= 0.0f && e.volume >= 0.05f && e.volume <= 1.0f, e.name + " at " + e.t + ": volume " + e.volume);
					assertTrue(e.pitch >= 0.85f && e.pitch <= 1.15f, e.name + ": pitch " + e.pitch);
					assertTrue(events.contains("\"unloading." + e.name + "\"") && events.contains("\"orbitallaser:unloading/" + e.name + "\""), e.name + " not in sounds.json");
					assertTrue(lang.contains("\"subtitles.orbitallaser.unloading." + e.name + "\""), e.name + " has no subtitle");
					float end = e.t + lenOf(e.name) / e.pitch;
					assertTrue(lenOf(e.name) > 0.5f && end <= UL_LEN, "seed " + seed + ": " + e.name + " at " + e.t + " ends at " + end);
					played.add(e.name);
				}
				for (String once : new String[] {"scan", "drop", "drop_sub", "horizon", "land", "hold", "reload", "finale", "chime", "done", "pass"}) {
					assertEquals(1, c.stream().filter(e -> e.name.equals(once)).count(), once);
				}
			}
		}
		// (the void plays the catch at pitch 1, until the reload at the latest)
		assertTrue(events.contains("\"unloading.caught\"") && lang.contains("\"subtitles.orbitallaser.unloading.caught\""));
		assertTrue(UL_RELOAD + lenOf("caught") <= UL_LEN);
		played.add("caught");
		try (var files = Files.list(ROOT.resolve("sounds/unloading"))) {
			for (Path f : files.toList()) {
				String n = f.getFileName().toString();
				assertTrue(played.contains(n.substring(0, n.length() - 4)), n + " is no sound of it");
			}
		}
		assertEquals(40, played.size());
	}

	/** The shape: the scan runs into the drop, the long sounds hand over to each other up to the eighth, the hold is held until the reload breaks it, the finale runs to the seat. */
	@Test
	void itBuildsHoldsAndComesBack() throws Exception {
		for (int seed : SEEDS) {
			for (double[] p : PLACES) {
				List<Cue> c = cues(seed, p, null);
				Function<String, float[]> span = name -> {
					Cue e = c.stream().filter(x -> x.name.equals(name)).findFirst().orElseThrow();
					try {
						return new float[] {e.t, e.t + lenOf(name)};
					} catch (Exception ex) {
						throw new IllegalStateException(ex);
					}
				};
				float[] scan = span.apply("scan"), drop = span.apply("drop"), horizon = span.apply("horizon"), land = span.apply("land"), hold = span.apply("hold"),
						reload = span.apply("reload"), finale = span.apply("finale");
				assertEquals(0.0f, scan[0]);
				assertTrue(scan[1] > UL_SCAN + 0.2f && Math.abs(drop[0] - (UL_SCAN - 0.06f)) < 1e-5f, "the scan runs into the drop");
				assertTrue(horizon[0] + 0.6f < drop[1] && land[0] + 0.6f < horizon[1] && horizon[1] > UL_T0, "the horizon is in under the drop, the land under the horizon's end");
				assertTrue(land[1] > UL_T1 - 2.4f && land[1] < UL_T1 - 0.3f && hold[0] < UL_T1, "the land runs into the eight; the hold is in under the eighth");
				Cue back = c.stream().filter(e -> e.t > UL_T1 + 1.5f + 0.1f).findFirst().orElseThrow();
				assertTrue(back.name.equals("reload") && Math.abs(back.t - (UL_RELOAD - 0.06f)) < 1e-5f, back.name + " at " + back.t + " breaks the hold");
				assertTrue(hold[1] > UL_RELOAD + 0.3f && hold[1] < UL_RELOAD + 1.5f, "the hold ends under the reload");
				assertTrue(reload[1] > UlSounds.FINALE_AT && finale[1] > UlSounds.SEAT_AT && finale[1] < UlSounds.SEAT_AT + 0.5f);
				List<Cue> pass = of(c, "pass");
				assertTrue(Math.abs(pass.get(0).t - (UlSounds.DONE_AT + UlSounds.passAfter(away(p)) - 0.4f)) < 1e-4f && pass.get(0).volume >= 0.4f, "the wall passes them once, when the picture's does");
			}
		}
	}

	/** One carried in from far off (the void) gets what is near them by then: slabs beside them as their land goes, then the tears and the eight's own blows at the last chunk, not their far takes. */
	@Test
	void oneCarriedInHearsWhatIsNearThemByThen() {
		double[] from = {8.0, 808.0};
		List<Cue> c = cues(37, from, t -> new double[] {8.0, 8.0 + 800.0 * (1.0 - Math.max(0.0, Math.min(1.0, (t - 7.0f) / 14.0f)))});
		assertTrue(of(c, "slab_near").size() >= 2);
		assertTrue(of(c, "tear").stream().anyMatch(e -> e.t > 21.0f) && of(c, "ring_far").isEmpty() && of(c, "last_far").isEmpty());
		assertEquals(7, of(c, "ring").size());
		assertTrue(c.stream().anyMatch(e -> e.name.equals("last") && e.volume == 1.0f));
		List<Cue> stay = cues(37, from, null);
		assertTrue(of(stay, "tear").isEmpty() && of(stay, "ring_far").size() == 7 && stay.stream().anyMatch(e -> e.name.equals("last_far")));
		assertFalse(stay.stream().anyMatch(e -> e.name.equals("last")));
	}
}
