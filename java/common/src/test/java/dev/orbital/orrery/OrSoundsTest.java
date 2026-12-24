package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.orbital.Laser;
import dev.orbital.Plan;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's sounds (OrSounds): the 152 events, subtitles and files agree with what the code can play; the sky's sound
 * ({@code skySound}) is Horizon's own dump line for line ({@code tools/parity/rust-orrery-skysound.txt}, 13 skies); the escapement and the
 * cues that need no island (the beam, the cracks, the machine's waking, the orbit, the spin-up, the spindle) are the plan dumps' sound
 * lines of the near, far, close and noterrain strikes, line for line; Horizon's own tests of the sky's whooshes and the escapement are
 * ported. What needs the islands ({@code OrGeo} poses, landings, {@code OrMachine.events}: packages A and B) waits for them: the cue
 * sheet test is skipped (and says why) until {@code OrGeo.of} and the machine are written, and Horizon's full dump is compared as the
 * plan is by {@code tools/parity/compare.py orrery --java}.
 *
 * <p>The sky's turn the whooshes are timed from is {@code OrGeo.skyTurn} (package A); until it is written the test takes its own port
 * of {@code or_sky_turn} (and {@code or_sky_at}) below, and checks it against the dump's own sky bits, so the sound's code is held to
 * the Rust now; {@link #orGeosSkyIsTheReference} holds package A's to the same once it is there.
 */
class OrSoundsTest {
	private static final Path ASSETS = Path.of("common/src/main/resources/assets/orbitallaser");
	private static final Path PARITY = Path.of("tools/parity");
	private static final Laser LASER = Laser.ORRERY;

	// ---- the registry ----------------------------------------------------------------------------------------------------------

	/** Every event the schedule can play (the cues, 70 of them, and the sky's, 82). */
	private static TreeSet<String> playable() {
		TreeSet<String> n = new TreeSet<>(List.of("strike", "cracks", "tear_outer", "tear_inner", "tear_core", "orbit", "spinup", "wake", "breach", "gears",
				"gears_spin", "chuff1", "chuff2", "clamp_core", "snap1", "snap2", "snap3", "shear1", "shear2", "gearslam1", "gearslam2", "gearroll",
				"geartopple", "spindle", "tick_slip", "tock_last", "corefall", "core", "core_brass", "core_sub", "core_far", "core_ground", "settle",
				"ride_tear", "ride_dive", "ride_hit"));
		for (int i = 1; i <= 4; i++) {
			n.add("pass" + i);
			n.add("clamp" + i);
		}
		for (int i = 1; i <= 17; i++) {
			n.add("hit" + i);
		}
		for (int i = 1; i <= 3; i++) {
			n.add("tick" + i);
			n.add("tock" + i);
			n.add("ride_rush" + i);
		}
		for (int k = 0; k < OrSounds.SKY_PIECES; k++) {
			for (int v = 1; v <= 4; v++) {
				n.add("sky_far" + v + "_" + k);
			}
		}
		for (String kind : new String[] {"sun", "moon"}) {
			for (String tier : OrSounds.SKP_TIERS) {
				for (int v = 0; v < OrSounds.SKP_VARIANTS; v++) {
					for (int seg = 0; seg < 3; seg++) {
						n.add("sky_pass_" + kind + "_" + tier + v + "_" + seg);
					}
				}
			}
		}
		return n;
	}

	@Test
	void everyEventHasItsFileItsSubtitleAndIsPlayedBySomething() throws IOException {
		JsonObject sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		TreeSet<String> events = new TreeSet<>(), files = new TreeSet<>();
		for (String k : sounds.keySet()) {
			if (k.startsWith("orrery.")) {
				String name = k.substring("orrery.".length());
				events.add(name);
				JsonObject ev = sounds.getAsJsonObject(k);
				var list = ev.getAsJsonArray("sounds");
				assertEquals(1, list.size(), k);
				assertEquals("orbitallaser:orrery/" + name, list.get(0).getAsJsonObject().get("name").getAsString(), k);
				assertEquals(2048, list.get(0).getAsJsonObject().get("attenuation_distance").getAsInt(), k + " carries as far as Horizon's");
				assertEquals("subtitles.orbitallaser.orrery." + name, ev.get("subtitle").getAsString(), k);
				assertTrue(lang.has("subtitles.orbitallaser.orrery." + name) && !lang.get("subtitles.orbitallaser.orrery." + name).getAsString().isBlank(), k + " has no subtitle");
				assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/orrery/" + name + ".ogg")), k + ": no file");
			}
		}
		try (var list = Files.list(ASSETS.resolve("sounds/orrery"))) {
			list.forEach(p -> files.add(p.getFileName().toString().replace(".ogg", "")));
		}
		long subtitles = lang.keySet().stream().filter(s -> s.startsWith("subtitles.orbitallaser.orrery.")).count();
		assertEquals(152, events.size());
		assertEquals(events, files, "the files and the events differ");
		assertEquals(152, subtitles, "a subtitle left over or missing");
		assertEquals(events, playable(), "an event nothing plays, or one the schedule names that is not registered");
		// (and each is a sound of this laser as Laser.sound names it)
		for (String n : events) {
			assertEquals("orbitallaser:orrery." + n, LASER.sound(n));
		}
	}

	// ---- the sky's turn, as the Rust has it (until OrGeo's is written) ---------------------------------------------------------------

	private static final float TAU = (float) (2.0 * Math.PI);

	/** or_sky_at. */
	static float[] refSkyAt(long dayTime, String dim) {
		float f = (float) (dayTime % 24_000L) / 24_000.0f - 0.25f;
		// (rem_euclid(1.0))
		float r = f % 1.0f;
		f = r < 0.0f ? r + 1.0f : r;
		float eased = 0.5f - (float) Math.cos((double) (f * (float) Math.PI)) * 0.5f;
		float wind = dim.equals("minecraft:overworld") ? 1.0f : -1.0f;
		return new float[] {(f * 2.0f + eased) / 3.0f * TAU, (float) ((dayTime / 24_000L) % 8L), wind};
	}

	private static float rise(float t, float a, float b) {
		float d = b - a;
		float u = Math.max(0.0f, Math.min((t - a) / d, 1.0f));
		return d * u * u * u * (1.0f - 0.5f * u) + Math.max(t - b, 0.0f);
	}

	private static float step(float u) {
		float u2 = u * u;
		return u - u2 * u2 * (u2 - 3.0f * u + 2.5f);
	}

	/** or_sky_turn. */
	static float[] refSkyTurn(float t, float a0) {
		float tau = TAU;
		float go = OrGeo.OS_GO, spin = OrGeo.OS_SPIN, fast = OrGeo.OS_FAST, jamAt = OrGeo.OS_JAM, peak = OrGeo.OS_PEAK, burst = OrGeo.OS_BURST,
				down = OrGeo.OS_DOWN, keep = OrGeo.OS_KEEP, stuck = OrGeo.OS_STUCK;
		float d = stuck - a0 - 2.4f;
		float slow = 2.4f + d - tau * (float) Math.floor(d / tau);
		float jam = slow + 3.0f * tau;
		float ta = burst - jamAt;
		float first = 0.5f * peak * ta;
		float both = 0.5f * peak * (ta + down);
		float rest = tau - (jam + first - tau * (float) Math.floor((jam + first) / tau));
		float width = tau / both;
		float k = rest / both + width * (float) Math.ceil((keep - 0.5f * width - rest / both) / width);
		float turn;
		if (t < jamAt) {
			float w1 = slow / 16.0f;
			turn = w1 * rise(t, go, 12.0f) + (peak - w1) * rise(t, spin, fast);
		} else {
			float ua = Math.max(0.0f, Math.min((t - jamAt) / ta, 1.0f));
			float ub = Math.max(0.0f, Math.min((t - burst) / down, 1.0f));
			turn = jam + peak * ta * (ua - (1.0f - k) * (ua * ua * ua * ua * (ua * ua - 3.0f * ua + 2.5f))) + k * peak * down * step(ub);
		}
		return new float[] {turn, burst + down, k};
	}

	// ---- Horizon's dump lines --------------------------------------------------------------------------------------------------------

	private static String ft(float t) {
		return new BigDecimal((double) t).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
	}

	/** Rust's {@code {:.N}}: the exact decimal of the value, ties to even, a rounded-off negative zero kept. */
	private static String dec(double v, int digits) {
		String r = new BigDecimal(v).setScale(digits, RoundingMode.HALF_EVEN).toPlainString();
		if (Double.doubleToRawLongBits(v) < 0 && !r.startsWith("-")) {
			r = "-" + r;
		}
		return r;
	}

	/** The event as the dump writes it (rust/parity.rs, ParityDump): a sound, or a sound along a line. */
	static String line(Plan.Ev e) {
		String ts = ft(e.t());
		if (e.cmd() != null) {
			String[] t = e.cmd().split(" ");
			assertEquals("playsound", t[0], e.cmd());
			if (t[4].equals("~")) {
				return "sound " + ts + " " + t[1] + " " + dec(Double.parseDouble(t[7]), 3) + " " + dec(Double.parseDouble(t[8]), 2) + " -";
			}
			assertEquals("block", t[2], e.cmd());
			return "sound " + ts + " " + t[1] + " " + dec(Double.parseDouble(t[7]), 3) + " " + dec(Double.parseDouble(t[8]), 2) + " "
					+ dec(Double.parseDouble(t[4]), 2) + "," + dec(Double.parseDouble(t[5]), 2) + "," + dec(Double.parseDouble(t[6]), 2);
		}
		Plan.SoundFrom f = (Plan.SoundFrom) e.act();
		return "soundfrom " + ts + " " + f.event() + " " + dec(f.from()[0], 2) + "," + dec(f.from()[1], 2) + "," + dec(f.from()[2], 2) + " "
				+ dec(f.to()[0], 2) + "," + dec(f.to()[1], 2) + "," + dec(f.to()[2], 2) + " " + dec(f.volume(), 3) + " " + dec(f.pitch(), 2) + " "
				+ dec(f.band()[0], 1) + "," + dec(f.band()[1], 1) + "," + dec(f.band()[2], 1) + "," + dec(f.band()[3], 1);
	}

	/** Horizon's side of the dump's lines, the namespace as the port has it. */
	private static String ours(String rustLine) {
		return rustLine.replace("orbital:orrery.", "orbitallaser:orrery.");
	}

	private static List<String> read(Path file) throws IOException {
		List<String> out = new ArrayList<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(file.toString().endsWith(".gz") ? new GZIPInputStream(Files.newInputStream(file)) : Files.newInputStream(file), StandardCharsets.UTF_8))) {
			for (String l; (l = r.readLine()) != null;) {
				out.add(l);
			}
		}
		return out;
	}

	private static long bits(float f) {
		return Float.floatToRawIntBits(f) & 0xFFFFFFFFL;
	}

	// ---- the sky's sound against Horizon's dump ----------------------------------------------------------------------------------------

	/** The player the sky's dump was made for. */
	private static final double[] SKY_ME = {10.5, 66.0, 300.0};

	@Test
	void theSkySoundIsHorizonsDumpLineForLine() throws IOException {
		List<String> all = read(PARITY.resolve("rust-orrery-skysound.txt"));
		int cases = 0, lines = 0, sounds = 0;
		for (int i = 0; i < all.size();) {
			if (!all.get(i).startsWith("day ")) {
				i++;
				continue;
			}
			String[] d = all.get(i).split(" ");
			i++;
			List<String> want = new ArrayList<>();
			for (; i < all.size() && !all.get(i).startsWith("day "); i++) {
				want.add(all.get(i));
			}
			// (the sky as Horizon had it: its bits are the dump's own, so a reference port that is off shows here)
			float[] sky = {Float.intBitsToFloat((int) Long.parseLong(d[2], 16)), Float.intBitsToFloat((int) Long.parseLong(d[3], 16)),
					Float.intBitsToFloat((int) Long.parseLong(d[4], 16))};
			boolean nether = d[1].equals("nether");
			long dayTime = nether ? 0 : Long.parseLong(d[1]);
			float[] mine = refSkyAt(dayTime, nether ? "minecraft:the_nether" : "minecraft:overworld");
			for (int k = 0; k < 3; k++) {
				assertTrue(Math.abs(bits(mine[k]) - bits(sky[k])) <= 1, "day " + d[1] + ": or_sky_at[" + k + "] is " + Integer.toHexString(Float.floatToRawIntBits(mine[k]))
						+ ", Horizon's " + d[k + 2]);
			}
			List<String> got = new ArrayList<>();
			for (Plan.Ev e : OrSounds.skySound(LASER, true, sky, SKY_ME, OrSoundsTest::refSkyTurn)) {
				assertNull(e.act());
				got.add(line(e));
			}
			assertEquals(want.size(), got.size(), "day " + d[1] + ": " + got.size() + " sounds against Horizon's " + want.size());
			for (int k = 0; k < want.size(); k++) {
				assertEquals(ours(want.get(k)), got.get(k), "day " + d[1] + ", sound " + k);
			}
			cases++;
			lines += want.size();
			sounds += got.size();
			assertTrue(OrSounds.skySound(LASER, false, sky, SKY_ME, OrSoundsTest::refSkyTurn).isEmpty(), "off plays none");
		}
		assertEquals(13, cases);
		assertTrue(lines > 1400 && lines == sounds, lines + " lines");
	}

	private static void assertNull(Object o) {
		org.junit.jupiter.api.Assertions.assertNull(o);
	}

	/** Horizon's own checks of the sky layer ported: four voices a piece, on the same second, far, high and round the player, none when off or with no sky. */
	@Test
	void theSkyLayerIsFourFarVoicesInStep() {
		double[] me = {100.0, 70.0, -50.0};
		float[] day = refSkyAt(6_000, "minecraft:overworld");
		List<Plan.Ev> all = OrSounds.skySound(LASER, true, day, me, OrSoundsTest::refSkyTurn);
		List<Plan.Ev> far = all.stream().filter(e -> e.cmd().contains("sky_far")).toList();
		assertEquals(OrSounds.SKY_PIECES * 4, far.size());
		boolean[] sides = new boolean[4];
		for (int i = 0; i < far.size(); i++) {
			Plan.Ev e = far.get(i);
			int k = i / 4, v = i % 4;
			assertEquals(k * OrSounds.SKY_PIECE, e.t(), "voice " + v + " of piece " + k + " is not on the grid with its piece");
			assertTrue(e.t() < LASER.length());
			String[] t = e.cmd().split(" ");
			assertEquals("orbitallaser:orrery.sky_far" + (v + 1) + "_" + k, t[1]);
			assertEquals("1", t[7]);
			assertEquals("1", t[8]);
			double dx = Double.parseDouble(t[4]) - me[0], dy = Double.parseDouble(t[5]) - me[1], dz = Double.parseDouble(t[6]) - me[2];
			double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
			assertTrue(d >= 600.0 && d <= 900.0, "a voice " + d + " blocks away");
			assertTrue(dy > 300.0 && Math.toDegrees(Math.asin(dy / d)) > 25.0, "a voice is not high");
			sides[(int) (((Math.toDegrees(Math.atan2(dz, dx)) + 360.0) % 360.0) / 90.0) % 4] = true;
		}
		for (boolean s : sides) {
			assertTrue(s, "the voices do not surround the player");
		}
		// (off, and no sky to wind: none)
		assertTrue(OrSounds.skySound(LASER, false, day, me, OrSoundsTest::refSkyTurn).isEmpty());
		assertTrue(OrSounds.skySound(LASER, true, refSkyAt(6_000, "minecraft:the_nether"), me, OrSoundsTest::refSkyTurn).isEmpty());
	}

	/**
	 * Horizon's check of the whooshes ported: for many hours they go strictly sun, moon, sun, moon; the loudest moment of each (its
	 * piece's start plus the time to the peak, at its pitch) is on the second the sky's own turn has that body overhead; three pieces to a
	 * pass, placed east, over the player and west, in step; none outside the takeover and 47 s, none for a world with no sky, a different
	 * file from the last of its kind; close together at a day a second and far apart in the slow turn.
	 */
	@Test
	void theWhooshesPeakOnTheCrossingsSunThenMoon() {
		float pi = (float) Math.PI;
		String[] tiers = OrSounds.SKP_TIERS;
		float worst = 0.0f;
		List<Integer> counts = new ArrayList<>();
		List<Long> hours = new ArrayList<>();
		for (long dt = 0; dt < 24_000; dt += 500) {
			hours.add(dt);
		}
		hours.addAll(List.of(6_000L, 11_002L, 18_000L));
		double[] me = {10.0, 70.0, 20.0};
		for (long dayTime : hours) {
			float[] sky = refSkyAt(dayTime, "minecraft:overworld");
			List<Plan.Ev> cues = OrSounds.skyPasses(LASER, sky, me, OrSoundsTest::refSkyTurn);
			assertEquals(0, cues.size() % 3);
			counts.add(cues.size() / 3);
			long prevK = Long.MIN_VALUE;
			float prevPeak = 0.0f;
			String prevKind = "", prevVariant = "";
			boolean sawFast = false, sawSlow = false;
			for (int c = 0; c < cues.size(); c += 3) {
				String[] n = new String[3];
				float[] start = new float[3];
				double[][] at = new double[3][];
				float pitch = 0.0f;
				for (int p = 0; p < 3; p++) {
					Plan.Ev e = cues.get(c + p);
					String[] t = e.cmd().split(" ");
					assertEquals("1", t[7]);
					assertTrue(t[1].startsWith("orbitallaser:orrery.sky_pass_"), t[1]);
					n[p] = t[1].substring("orbitallaser:orrery.sky_pass_".length());
					start[p] = e.t();
					at[p] = new double[] {Double.parseDouble(t[4]), Double.parseDouble(t[5]), Double.parseDouble(t[6])};
					float pp = Float.parseFloat(t[8]);
					if (p == 0) {
						pitch = pp;
					}
					assertEquals(pitch, pp, 0.0f, "a pass's pieces are not at one pitch");
				}
				String stem = n[0].substring(0, n[0].length() - 2);
				for (int p = 0; p < 3; p++) {
					assertEquals(stem + "_" + p, n[p]);
				}
				String kind = stem.substring(0, stem.indexOf('_')), tierVariant = stem.substring(stem.indexOf('_') + 1);
				int tier = -1;
				for (int q = 0; q < 3; q++) {
					if (tierVariant.startsWith(tiers[q])) {
						tier = q;
					}
				}
				assertTrue(tier >= 0, tierVariant);
				String variant = tierVariant.substring(tiers[tier].length());
				int ki = kind.equals("moon") ? 1 : 0;
				float lead = OrSounds.SKP_L[ki][tier];
				float[][] pieces = OrSounds.skpPieces(ki, tier);
				// (the loudest moment: the middle piece's start, plus the time into its file it is at, over the pitch)
				float peak = start[1] + OrSounds.SKP_EARLY + (lead - pieces[1][0]) / pitch;
				float half = (sky[0] + refSkyTurn(peak, sky[0])[0]) / pi;
				float kk = Math.round(half);
				worst = Math.max(worst, Math.abs(half - kk));
				assertTrue(Math.abs(half - kk) < 0.01f, dayTime + ": at " + peak + " the sky is " + half + " half turns on");
				long kl = (long) kk;
				assertEquals(kind.equals("moon"), Math.floorMod(kl, 2L) != 0, dayTime + ": half turn " + kl + " is the " + kind + "'s");
				if (prevK != Long.MIN_VALUE) {
					assertEquals(prevK + 1, kl, dayTime + ": a half turn skipped or doubled");
					assertTrue(peak > prevPeak);
					if (prevPeak > 12.0f && peak < 22.0f) {
						assertTrue(peak - prevPeak > 3.0f, dayTime + ": whooshes " + (peak - prevPeak) + " s apart in the slow turn");
					}
					if (prevPeak > 27.7f && peak < 37.6f) {
						assertTrue(peak - prevPeak < 0.8f && peak - prevPeak > 0.45f, dayTime + ": whooshes " + (peak - prevPeak) + " s apart at a day a second");
					}
					assertTrue(!prevKind.equals(kind) || !prevVariant.equals(variant), dayTime + ": the same file twice in a row: " + kind + variant);
				}
				prevK = kl;
				prevPeak = peak;
				prevKind = kind;
				prevVariant = variant;
				assertTrue(peak >= 5.0f && peak <= 47.0f, dayTime + ": a whoosh at " + peak);
				// (placed 600 blocks out: east or west of overhead, over the player in the middle; in step in time)
				for (int p = 0; p < 3; p++) {
					double dx = at[p][0] - me[0], dy = at[p][1] - me[1], dz = at[p][2] - me[2];
					double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
					assertTrue(d >= 590.0 && d <= 610.0, "a piece " + d + " blocks out");
				}
				assertTrue(Math.abs(at[1][0] - me[0]) < 1.0 && at[1][1] - me[1] > 599.0, "the middle piece is not overhead");
				assertNotEquals(n[0], n[2]);
				assertTrue(start[0] <= start[1] && start[1] <= start[2]);
				// (before is east when the body is rising, so the first piece is east and the last west)
				assertTrue(at[0][0] - me[0] >= at[1][0] - me[0] - 1.0 && at[2][0] - me[0] <= at[1][0] - me[0] + 1.0, "the pass does not go east to west");
				// (the speed's tier and pitch)
				float speed = (refSkyTurn(peak + 0.03f, sky[0])[0] - refSkyTurn(peak - 0.03f, sky[0])[0]) / 0.06f / TAU;
				assertEquals(tier, OrSounds.skpTier(speed), dayTime + ": " + speed + " days a second is the " + tiers[tier] + " file's");
				assertTrue(Math.abs(pitch - OrSounds.skpPitch(speed, tier, (int) kk)) < 0.01f && pitch >= 0.8f && pitch <= 1.3f);
				sawFast |= tierVariant.startsWith("fast");
				sawSlow |= tierVariant.startsWith("slow");
			}
			assertTrue(sawFast, dayTime + ": none at full speed");
			assertTrue(sawSlow, dayTime + ": none in the slow turn");
		}
		int low = counts.stream().min(Integer::compare).get(), high = counts.stream().max(Integer::compare).get();
		assertTrue(low >= 28 && low <= 34 && high >= 28 && high <= 34, "whooshes to a strike: " + low + " to " + high);
		System.out.printf("whoosh peaks are within %.4f half turns of the crossings (worst of many hours), %d to %d whooshes to a strike%n", worst, low, high);
		// (no sky to wind)
		assertTrue(OrSounds.skyPasses(LASER, refSkyAt(6_000, "minecraft:the_nether"), new double[3], OrSoundsTest::refSkyTurn).isEmpty());
	}

	// ---- the escapement, and the cues that need no island ----------------------------------------------------------------------------------

	/** Horizon's check of the escapement ported: from the breach, evenly but not to the dot while it carries the islands, quickening with the spin-up, stumbling, and its last beat the great one as the machine comes apart. */
	@Test
	void theEscapementBeatsAsHorizonsTestHasThem() {
		for (int seed : new int[] {1, 37, 9001}) {
			List<OrSounds.Beat> b = OrSounds.beats(seed);
			for (int i = 0; i + 1 < b.size(); i++) {
				assertTrue(b.get(i).t() < b.get(i + 1).t(), "out of order at " + i + " (" + b.get(i).t() + " " + b.get(i).name() + ", " + b.get(i + 1).t() + " " + b.get(i + 1).name() + ")");
			}
			assertTrue(b.get(0).t() >= OrGeo.OR_T_BREACH && b.get(0).t() < OrGeo.OR_T_BREACH + 0.5f, "starts at " + b.get(0).t());
			List<Float> slow = gaps(b, 10.0f, OrGeo.OR_T_SPIN), up = gaps(b, OrGeo.OR_T_SPIN, OrGeo.OR_T_FALL), over = gaps(b, OrGeo.OR_T_FALL, OrSounds.SPINDLE_BREAK + 0.1f);
			float beatSlow = 4.0f * ((float) Math.PI / 32.0f / 0.34f);
			assertTrue(slow.size() >= 9 && slow.stream().allMatch(g -> Math.abs(g - beatSlow) < 0.08f), "the slow beat: " + slow);
			assertTrue(up.size() >= 5 && up.get(up.size() - 1) < 0.45f, "the spin-up: " + up);
			assertTrue(over.stream().anyMatch(g -> g < 0.3f) && over.stream().anyMatch(g -> g > 0.9f), "no stumble: " + over);
			OrSounds.Beat last = b.get(b.size() - 1);
			assertTrue(last.name().equals("tock_last") && last.t() == OrSounds.SPINDLE_BREAK && b.stream().filter(x -> x.name().equals("tock_last")).count() == 1);
		}
	}

	private static List<Float> gaps(List<OrSounds.Beat> b, float from, float to) {
		List<Float> out = new ArrayList<>();
		for (int i = 0; i + 1 < b.size(); i++) {
			if (b.get(i).t() >= from && b.get(i + 1).t() < to) {
				out.add(b.get(i + 1).t() - b.get(i).t());
			}
		}
		return out;
	}

	/** One of Horizon's plan dumps: where the player stood and the seed (its header), and its sound lines (the Rust's namespace changed to the port's). */
	private record Dump(String name, double[] me, int[] block, int seed, boolean terrain, List<String> sounds) {}

	private static Dump dump(String name, String file) throws IOException {
		List<String> all = read(PARITY.resolve(file));
		String[] h = all.get(0).split(" ");
		double[] me = null;
		int[] block = null;
		int seed = 37;
		boolean terrain = true;
		for (int i = 0; i < h.length; i++) {
			if (h[i].equals("terrain")) {
				terrain = h[i + 1].equals("1");
			} else if (h[i].equals("player")) {
				me = new double[] {Double.parseDouble(h[i + 1]), Double.parseDouble(h[i + 2]), Double.parseDouble(h[i + 3])};
			} else if (h[i].equals("block") && block == null) {
				block = new int[] {Integer.parseInt(h[i + 1]), Integer.parseInt(h[i + 2]), Integer.parseInt(h[i + 3])};
			} else if (h[i].equals("seed")) {
				seed = Integer.parseInt(h[i + 1]);
			}
		}
		List<String> sounds = new ArrayList<>();
		for (String l : all) {
			if ((l.startsWith("sound ") || l.startsWith("soundfrom ")) && l.contains("orbital:orrery.")) {
				sounds.add(ours(l));
			}
		}
		assertTrue(me != null && block != null, file);
		return new Dump(name, me, block, seed, terrain, sounds);
	}

	private static final String[][] SCENARIOS = {{"near", "rust-orrery-near.txt.gz"}, {"far", "rust-orrery-far.txt.gz"}, {"close", "rust-orrery-close.txt.gz"},
		{"noterrain", "rust-orrery-noterrain.txt"}};

	/**
	 * Every sound of the escapement and of the cues that need no island, as Horizon's plan dump has it for a player who rides nothing:
	 * the dump's lines for those events are the same lines, as many of each (the near, far, close and noterrain strikes).
	 */
	@Test
	void theEscapementAndTheFixedCuesAreHorizonsDumpLineForLine() throws IOException {
		for (String[] sc : SCENARIOS) {
			Dump d = dump(sc[0], sc[1]);
			int[] origin = {d.block()[0], d.block()[1] + 1, d.block()[2]};
			OrSounds.Heard h = new OrSounds.Heard(LASER, origin, d.me());
			List<Plan.Ev> ev = new ArrayList<>();
			OrSounds.opening(h, null, ev);
			OrSounds.waking(h, null, ev);
			OrSounds.sunNotes(h, null, ev);
			OrSounds.escapement(h, null, d.seed(), ev);
			OrSounds.spindle(h, null, ev);
			List<String> got = new ArrayList<>();
			for (Plan.Ev e : ev) {
				got.add(line(e));
			}
			java.util.function.Predicate<String> mine = l -> {
				String e = l.split(" ")[2].substring("orbitallaser:orrery.".length());
				return e.equals("strike") || e.equals("cracks") || e.equals("wake") || e.equals("breach") || e.equals("gears") || e.equals("gears_spin")
						|| e.startsWith("chuff") || e.equals("orbit") || e.equals("spinup") || e.equals("spindle") || e.startsWith("tick") || e.startsWith("tock");
			};
			List<String> want = d.sounds().stream().filter(mine).sorted().toList();
			List<String> have = got.stream().sorted().toList();
			assertEquals(want.size(), have.size(), sc[0] + ": " + have.size() + " lines against Horizon's " + want.size());
			assertEquals(want, have, sc[0]);
			assertTrue(want.size() > 40, sc[0] + " has " + want.size());
		}
	}

	/** What of a strike's sounds is played by a stage (worked out when it is due, from the islands as they are then): not in the first schedule. */
	private static boolean stageEvent(String e) {
		return e.startsWith("pass") || e.startsWith("core") && !e.equals("corefall") || e.startsWith("ride_rush") || e.equals("ride_dive") || e.equals("ride_hit")
				|| e.startsWith("shear") || e.startsWith("gearslam") || e.equals("gearroll") || e.equals("geartopple");
	}

	private static boolean gearEvent(String e) {
		return e.startsWith("shear") || e.startsWith("gearslam") || e.equals("gearroll") || e.equals("geartopple");
	}

	private static String eventOf(String line) {
		return line.split(" ")[2].substring("orbitallaser:orrery.".length());
	}

	/** Every stage of a schedule run (a stage is a job that gives the events it plays; those may hold stages). */
	private static List<Plan.Ev> stages(List<Plan.Ev> todo) {
		List<Plan.Ev> out = new ArrayList<>(), work = new ArrayList<>(todo);
		while (!work.isEmpty()) {
			Plan.Ev e = work.remove(0);
			if (e.job() != null) {
				work.addAll(e.job().get());
			} else {
				out.add(e);
			}
		}
		return out;
	}

	/**
	 * The strike's cues against Horizon's plan dumps (the near, far, close, noterrain, rider and core strikes), over the real
	 * {@code OrGeo}: the first schedule {@code cues} makes (what is played without a stage: the beam, the cracks, the rings tearing, the
	 * orbit, every island's blow, the claws and arms, the escapement, the spindle, the settling, the rider's tearing) is the dump's own lines
	 * for those events, line for line, as many of each. The stages' (the islands going by, the great gears, the middle blow, a rider's
	 * air) are worked out when due, from the islands as they are then: for the three strikes the golden dumps also have (near, rider, core) they
	 * are run on the geo with the golden's land and knocks put in after the first schedule, as the Rust's stage meets it, and held to the
	 * dump's lines too (the great gears' only once package B's machine says where they are: its events are what they are placed by).
	 */
	@Test
	void theCuesAreHorizonsPlanDumps() throws IOException {
		String[][] scenarios = {{"near", "rust-orrery-near.txt.gz", "near"}, {"far", "rust-orrery-far.txt.gz", null}, {"close", "rust-orrery-close.txt.gz", null},
			{"noterrain", "rust-orrery-noterrain.txt", null}, {"rider", "rust-orrery-rider.txt.gz", "rider"}, {"core", "rust-orrery-core.txt.gz", "core"}};
		int immediate = 0, staged = 0;
		for (String[] sc : scenarios) {
			Dump d = dump(sc[0], sc[1]);
			OrGeo g = OrGeo.of(d.block(), d.me(), (float) d.seed(), d.terrain());
			boolean standIn = OrStandIn.install(g);
			List<Plan.Ev> first = OrSounds.cues(LASER, g, d.me());
			List<String> mine = new ArrayList<>();
			for (Plan.Ev e : first) {
				if (e.job() == null) {
					mine.add(line(e));
				}
			}
			boolean withStages = sc[2] != null;
			if (withStages) {
				OrGoldenFile.Case c = OrGoldenFile.read(Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz"), sc[2]);
				assertEquals(c.rider, g.rider, sc[0] + ": the island the player rides, as the golden has it");
				for (OrFacts.Part p : c.facts()) {
					if (!(p instanceof OrFacts.Cracks)) {
						g.apply(p);
					}
				}
				for (Plan.Ev e : stages(first.stream().filter(x -> x.job() != null).toList())) {
					mine.add(line(e));
				}
			}
			// (the rider's island goes round the machine in the port, where Horizon hangs it (the owner's decision, 2026-12-12; PARITY.md): what the
			// stages work out from the islands as they are then (the islands going by the rider, the rider's own blow) is the port's own there,
			// so only the first schedule's lines are held to the dump in that strike; and the machine's own sounds there (its arm holds that island and
			// drags after it, which times the escapement's snaps and the arms' blows) only as many of each as the dump's, not to the moment)
			boolean departs = sc[0].equals("rider");
			java.util.function.Predicate<String> compared = l -> {
				String e = eventOf(l);
				return withStages && !departs ? !(standIn && gearEvent(e)) : !stageEvent(e);
			};
			List<String> want = d.sounds().stream().filter(compared).sorted().toList(), have = mine.stream().filter(compared).sorted().toList();
			// (a rider's own blow is a stage's: with no stages run, the dump's hit lines are the other seventeen minus theirs, and ride_hit is not here)
			if ((!withStages || departs) && g.rider >= 0) {
				want = want.stream().filter(l -> !eventOf(l).equals("ride_hit")).toList();
				have = have.stream().filter(l -> !eventOf(l).equals("ride_hit")).toList();
			}
			assertEquals(want.size(), have.size(), sc[0] + ": " + have.size() + " lines against Horizon's " + want.size());
			if (departs) {
				java.util.Map<String, Long> wantN = new java.util.TreeMap<>(), haveN = new java.util.TreeMap<>();
				want.forEach(l -> wantN.merge(eventOf(l), 1L, Long::sum));
				have.forEach(l -> haveN.merge(eventOf(l), 1L, Long::sum));
				assertEquals(wantN, haveN, sc[0] + ": as many of each sound");
			} else {
				assertEquals(want, have, sc[0]);
			}
			immediate += have.size();
			staged += withStages ? 1 : 0;
		}
		assertTrue(immediate > 600, "lines compared: " + immediate);
		assertEquals(3, staged);
	}

	// ---- what needs the islands (A and B): skipped until they are written ---------------------------------------------------------------

	/** package A's {@code skyAt} and {@code skyTurn}, held to the reference (the dump's own bits) once written. */
	@Test
	void orGeosSkyIsTheReference() {
		float[] probe;
		try {
			probe = OrGeo.skyAt(6_000, "minecraft:overworld");
		} catch (UnsupportedOperationException e) {
			Assumptions.abort("OrGeo.skyAt is package A's and not written yet: " + e.getMessage());
			return;
		}
		for (long dt : new long[] {0, 1000, 3000, 6000, 9000, 12000, 13000, 15000, 18000, 21000, 23000, 77000}) {
			float[] a = OrGeo.skyAt(dt, "minecraft:overworld"), r = refSkyAt(dt, "minecraft:overworld");
			for (int k = 0; k < 3; k++) {
				assertEquals(bits(r[k]), bits(a[k]), "skyAt " + dt + "[" + k + "]");
			}
			for (float t = 0.0f; t < 52.0f; t += 0.37f) {
				float[] x = OrGeo.skyTurn(t, a[0]), y = refSkyTurn(t, a[0]);
				for (int k = 0; k < 3; k++) {
					assertTrue(Math.abs(bits(x[k]) - bits(y[k])) <= 4, "skyTurn " + dt + " at " + t + "[" + k + "]: " + x[k] + " against " + y[k]);
				}
			}
		}
		assertEquals(-1.0f, OrGeo.skyAt(0, "minecraft:the_nether")[2]);
		assertEquals(1.0f, probe[2]);
		// (and the sound made over it is the dump's)
		List<Plan.Ev> mine = OrSounds.skySound(LASER, true, probe, SKY_ME), ref = OrSounds.skySound(LASER, true, probe, SKY_ME, OrSoundsTest::refSkyTurn);
		assertEquals(ref.size(), mine.size());
		for (int i = 0; i < ref.size(); i++) {
			assertEquals(line(ref.get(i)), line(mine.get(i)), "sound " + i);
		}
	}

	/** Horizon's cue-sheet check ported (or_cue_sheet): every file named is registered, each of the 17 islands has its own blow and the last blow comes after the rest. */
	@Test
	void theCueSheetOnFlatLand() {
		Map<String, Float> names = new LinkedHashMap<>();
		TreeSet<String> known = playable();
		double[][] players = {{0.5, 65.0, 170.5}, {70.5, 65.0, 0.5}, {900.5, 65.0, 0.5}, {0.5, 65.0, 0.5}};
		for (double[] me : players) {
			for (boolean terrain : new boolean[] {true, false}) {
				List<Plan.Ev> cues;
				try {
					OrGeo g = OrGeo.of(new int[] {0, 64, 0}, me, 37.0f, terrain);
					OrStandIn.install(g);
					java.util.Arrays.fill(g.base, -1.0f - OrGeo.OR_THICK);
					float[] grounds = new float[OrGeo.OR_N];
					for (int i = 0; i < 7; i++) {
						grounds[i] = -1.0f - OrGeo.OR_THICK - 9.0f;
					}
					g.landings(grounds);
					cues = played(OrSounds.cues(LASER, g, me), 60.0f);
				} catch (UnsupportedOperationException e) {
					Assumptions.abort("the islands (package A) or the machine (package B) are not written yet: " + e.getMessage());
					return;
				}
				names.clear();
				for (Plan.Ev e : cues) {
					String[] t = line(e).split(" ");
					String event = t[2].substring("orbitallaser:orrery.".length());
					assertTrue(known.contains(event), event);
					float when = Float.parseFloat(t[1]);
					assertTrue(when >= 0.0f && when < 48.0f, event + " at " + when);
					names.merge(event + "@" + t[1], 1.0f, Float::sum);
				}
				float last = Float.MAX_VALUE;
				for (String n : names.keySet()) {
					if (n.startsWith("core@") || n.startsWith("core_far@")) {
						last = Math.min(last, Float.parseFloat(n.substring(n.indexOf('@') + 1)));
					}
				}
				assertTrue(last < Float.MAX_VALUE, "the last blow");
				for (int k = 1; k <= 17; k++) {
					String n = "hit" + k;
					long mine = names.keySet().stream().filter(x -> x.startsWith(n + "@")).count();
					boolean own = names.keySet().stream().anyMatch(x -> x.startsWith("ride_hit@")) && mine == 0;
					assertTrue(mine == 1 || own, n + " played " + mine + " times");
				}
				final float lastBlow = last;
				assertTrue(names.keySet().stream().filter(x -> x.startsWith("hit")).allMatch(x -> Float.parseFloat(x.substring(x.indexOf('@') + 1)) < lastBlow));
			}
		}
		assertFalse(names.isEmpty());
	}

	/** The cues with every stage worked out, as the playback meets them (a stage is a job that gives the events it plays). */
	private static List<Plan.Ev> played(List<Plan.Ev> todo, float length) {
		List<Plan.Ev> work = new ArrayList<>(todo), out = new ArrayList<>();
		while (!work.isEmpty()) {
			int first = 0;
			for (int i = 1; i < work.size(); i++) {
				if (work.get(i).t() < work.get(first).t()) {
					first = i;
				}
			}
			Plan.Ev e = work.remove(first);
			if (e.job() != null) {
				work.addAll(e.job().get());
			} else {
				out.add(e);
			}
		}
		return out;
	}
}
