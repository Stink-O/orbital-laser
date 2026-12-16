package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.parity.ParityLand;
import dev.orbital.world.Columns;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * The landing simulation's first half (job A3a) against Horizon's oracle ({@code tools/parity/orrery-golden/rust-orrery-stand.txt.gz}: the branch
 * {@code orrery-dump}'s {@code orrery_stand_dump} in {@code strike/parity.rs} and {@code a3a_capture} in {@code orrery.rs}), to the bit. The plan
 * is played over the parity land ({@code tools/parity/land-big.txt.gz}, as {@code compare.py orrery} plays it: target (10, 64, -3), seed 37) for
 * three players: far off ({@code near}, no rider: a stand of half 141), on an outer island ({@code rider}) and on the middle one ({@code core}:
 * both ridden, half 171). At the end of the stand's last stage ({@link OrSim.Probe}) what was built is written out and held to the Rust's, line
 * for line:
 * <ul>
 * <li>the columns asked ({@code asks}: count and a hash of the pairs, in order);</li>
 * <li>the stand: every spot of the read ({@code lat}), the pit's floor ({@code pit}) and the squares' highest ({@code high}) after {@code fill} and
 *   {@code set_pit};</li>
 * <li>every hull's points (in order) and reach ({@code OrHull.all});</li>
 * <li>{@link OrHull.Turn}: five islands at eight strike seconds (the matrix, the shift, the pivot) and where four of each hull's points go;</li>
 * <li>{@code spot}, {@code near}, {@code reach_up} over a grid that runs past the stand's and the pit's edges, {@code highest} at four radii, and
 *   {@code spot} and {@code reach_up} over a window of columns ploughed to depths that vary.</li>
 * </ul>
 * Regenerate the oracle on the branch {@code orrery-dump} (commit 8aa5817d): {@code PARITY_LAND=.../land-big.txt.gz
 * PARITY_OUT=DIR cargo test --release --offline orrery_stand_dump -- --ignored} under a memory cap, then {@code gzip -9 -n}.
 * The floats are compared as their bits (every operation in them is IEEE f32: nothing to give). <b>Not covered</b>: the walk (A3b: held by the plan lines of {@code compare.py orrery}
 * and {@code orrery_swap_check.py}), the stages' times (the plan lines in {@code compare.py orrery}: the read at 0.9 s and the stand's stages), a land that is not the parity land.
 */
class OrStandGoldenTest {
	private static final Path GOLDEN = Path.of("tools/parity/orrery-golden/rust-orrery-stand.txt.gz");
	private static final Path LAND = Path.of("tools/parity/land-big.txt.gz");

	// ---- the dump's text (the Rust's a3a_capture) --------------------------------------------------------------------------------

	private static String hx(float v) {
		return String.format("%08x", Float.floatToRawIntBits(v));
	}

	private static String spot(long s, boolean none) {
		if (none) {
			return "-";
		}
		return String.format("%04x%04x%02x%d%02x%d", OrStand.Spot.ground(s) & 0xFFFF, OrStand.Spot.top(s) & 0xFFFF, OrStand.Spot.mat(s), OrStand.Spot.over(s),
				OrStand.Spot.wood(s), OrStand.Spot.pit(s) ? 1 : 0);
	}

	/** A spot as a query answers: `-` for none. */
	private static String ask(long s) {
		return spot(s, !OrStand.Spot.has(s));
	}

	private static String u16(int v) {
		return String.format("%04x", v & 0xFFFF);
	}

	/** What the Rust's {@code a3a_capture} writes for this stand and these hulls. */
	static List<String> capture(OrGeo g, int[] asked, OrStand stand, OrHull[] hulls) {
		List<String> o = new ArrayList<>();
		long h = 0xcbf29ce484222325L;
		for (int v : asked) {
			for (int b = 0; b < 4; b++) {
				h = (h ^ ((v >>> (8 * b)) & 0xFF)) * 0x100000001b3L;
			}
		}
		int half = stand.half;
		o.add("case half " + half + " n " + stand.n + " rider " + g.rider + " asks " + asked.length / 2 + " fnv " + String.format("%016x", h));
		for (int b = 0; b < stand.n; b++) {
			List<String> row = new ArrayList<>();
			for (int a = 0; a < stand.n; a++) {
				row.add(spot(stand.lat[b * stand.n + a], false));
			}
			o.add("lat " + b + " " + String.join(" ", row));
		}
		int w = 2 * OrStand.PIT_HALF + 1;
		for (int b = 0; b < w; b++) {
			List<String> row = new ArrayList<>();
			for (int a = 0; a < w; a++) {
				row.add(u16(stand.pit[b * w + a]));
			}
			o.add("pit " + b + " " + String.join(" ", row));
		}
		for (int b = 0; b < stand.wide; b++) {
			List<String> row = new ArrayList<>();
			for (int a = 0; a < stand.wide; a++) {
				row.add(u16(stand.high[b * stand.wide + a]));
			}
			o.add("high " + b + " " + String.join(" ", row));
		}
		for (int i = 0; i < hulls.length; i++) {
			OrHull hull = hulls[i];
			o.add("hull " + i + " n " + hull.count + " r " + hx(hull.r));
			List<String> pts = new ArrayList<>();
			for (int k = 0; k < hull.count; k++) {
				pts.add(hx(hull.pts[3 * k]) + hx(hull.pts[3 * k + 1]) + hx(hull.pts[3 * k + 2]));
			}
			o.add("pts " + i + " " + String.join(" ", pts));
		}
		for (int i : new int[] {0, 1, 5, 11, 17}) {
			for (float t : new float[] {3.4f, 5.0f, 10.0f, 20.0f, 27.5f, 29.0f, 31.0f, 36.0f}) {
				OrHull.Turn n = new OrHull.Turn(g, i, t);
				List<String> m = new ArrayList<>();
				for (float[] row : n.m) {
					for (float v : row) {
						m.add(hx(v));
					}
				}
				o.add("turn " + i + " " + hx(t) + " m " + String.join(" ", m) + " c " + hx(n.c[0]) + " " + hx(n.c[1]) + " " + hx(n.c[2]) + " p " + hx(n.p[0]) + " "
						+ hx(n.p[1]) + " " + hx(n.p[2]));
				int len = hulls[i].count;
				if (len > 0) {
					for (int k : new int[] {0, len / 3, len / 2, len - 1}) {
						float[] a = n.at(new float[] {hulls[i].pts[3 * k], hulls[i].pts[3 * k + 1], hulls[i].pts[3 * k + 2]});
						o.add("at " + i + " " + hx(t) + " " + k + " " + hx(a[0]) + " " + hx(a[1]) + " " + hx(a[2]));
					}
				}
			}
		}
		int lo = -(half + 5), hi = half + 6;
		for (int z = lo; z <= hi; z += 7) {
			List<String> sp = new ArrayList<>(), nr = new ArrayList<>(), ru = new ArrayList<>();
			for (int x = lo; x <= hi; x += 7) {
				sp.add(ask(stand.spot(x, z)));
				nr.add(ask(stand.near(x, z)));
				ru.add(u16(stand.reachUp(x, z)));
			}
			o.add("q spot " + z + " " + String.join(" ", sp));
			o.add("q near " + z + " " + String.join(" ", nr));
			o.add("q reach " + z + " " + String.join(" ", ru));
		}
		for (float r : new float[] {0.0f, 9.5f, 40.0f, 300.0f}) {
			for (float z = (float) lo + 0.5f; z <= (float) hi; z += 31.0f) {
				List<String> row = new ArrayList<>();
				for (int k = 0; k < (hi - lo) / 23 + 1; k++) {
					row.add(hx(stand.highest((float) (lo + 23 * k) - 0.25f, z, r)));
				}
				o.add("q high " + hx(r) + " " + hx(z) + " " + String.join(" ", row));
			}
		}
		// (columns ploughed, on a copy: the stand itself is left as the walk will find it)
		OrStand st = new OrStand(half);
		System.arraycopy(stand.lat, 0, st.lat, 0, stand.lat.length);
		System.arraycopy(stand.pit, 0, st.pit, 0, stand.pit.length);
		System.arraycopy(stand.high, 0, st.high, 0, stand.high.length);
		for (int z = -30; z <= 30; z++) {
			for (int x = -30; x <= 30; x++) {
				if ((x + z) % 2 == 0) {
					st.cut.put(x, z, Math.floorMod(x * 3 + z * 7, 30) - 12);
				}
			}
		}
		for (int z = -31; z <= 31; z++) {
			List<String> sp = new ArrayList<>(), ru = new ArrayList<>();
			for (int x = -31; x <= 31; x++) {
				sp.add(ask(st.spot(x, z)));
				ru.add(u16(st.reachUp(x, z)));
			}
			o.add("c spot " + z + " " + String.join(" ", sp));
			o.add("c reach " + z + " " + String.join(" ", ru));
		}
		return o;
	}

	// ---- the plan played over the land -------------------------------------------------------------------------------------------

	private static ParityLand land;

	/** Plays the Orrery's plan to its end for a player at (10.5, 66, z), over the parity land, and returns what the stand's last stage built. */
	private static List<String> played(double z) throws Exception {
		Assumptions.assumeTrue(Files.exists(LAND), "the parity land " + LAND + " (compare.py orrery makes it)");
		if (land == null) {
			land = ParityLand.load(LAND);
		}
		Columns.clear();
		List<List<String>> got = new ArrayList<>();
		OrSim.probe = (geo, asked, stand, hulls) -> got.add(capture(geo, asked, stand, hulls));
		try {
			OrPlan.Made made = OrPlan.planned(Laser.ORRERY, 10, 64, -3, true, "minecraft:overworld", 37.0f, new double[] {10.5, 66.0, z}, () -> null, false, -1L);
			record Node(float t, long seq, Plan.Ev ev) {}
			PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> a.t != b.t ? Float.compare(a.t, b.t) : Long.compare(a.seq, b.seq));
			long[] seq = {0};
			for (Plan.Ev e : made.events()) {
				q.add(new Node(e.t(), seq[0]++, e));
			}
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
				}
			}
		} finally {
			OrSim.probe = null;
		}
		assertEquals(1, got.size(), "the stand was built once");
		return got.get(0);
	}

	/** The golden's cases by name, each its lines from the one after {@code scenario NAME}. */
	private static Map<String, List<String>> golden() throws IOException {
		Assumptions.assumeTrue(Files.exists(GOLDEN), "the oracle " + GOLDEN);
		Map<String, List<String>> out = new LinkedHashMap<>();
		List<String> cur = null;
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(GOLDEN)), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("#")) {
					continue;
				}
				if (line.startsWith("scenario ")) {
					cur = new ArrayList<>();
					out.put(line.substring("scenario ".length()), cur);
				} else if (cur != null) {
					cur.add(line);
				}
			}
		}
		return out;
	}

	private static void same(String name, double z) throws Exception {
		List<String> want = golden().get(name);
		assertNotNull(want, "the oracle has " + name);
		List<String> have = played(z);
		for (int i = 0; i < Math.min(want.size(), have.size()); i++) {
			if (!want.get(i).equals(have.get(i))) {
				String a = want.get(i), b = have.get(i);
				int at = 0;
				while (at < a.length() && at < b.length() && a.charAt(at) == b.charAt(at)) {
					at++;
				}
				throw new AssertionError(name + ": line " + (i + 1) + " differs at column " + at + "\n  rust: ..." + a.substring(Math.max(0, at - 40), Math.min(a.length(), at + 60))
						+ "\n  java: ..." + b.substring(Math.max(0, at - 40), Math.min(b.length(), at + 60)));
			}
		}
		assertEquals(want.size(), have.size(), name + ": the lines");
		assertTrue(want.size() > 700, "a real stand");
	}

	@Test
	void theStandAndHullsAndTurnsOfAPlayerFarOff() throws Exception {
		same("near", 300.0);
	}

	@Test
	void theStandWhenThePlayerRidesAnOuterIsland() throws Exception {
		same("rider", 60.0);
	}

	@Test
	void theStandWhenThePlayerRidesTheMiddleIsland() throws Exception {
		same("core", 0.0);
	}
}
