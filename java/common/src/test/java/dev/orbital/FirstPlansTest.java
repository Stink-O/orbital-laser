package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The first five lasers' plans (StandardPlan, MeteorPlan, MothershipPlan), every stage run: what they do is pinned by a digest of
 * every event (`first-plans.sha256`, made from the plans checked against the Rust's parity dumps at several seeds:
 * tools/parity/compare.py), and checked for what a strike must never do: events out of time order, a number a command cannot read,
 * the land touched with terrain off, a sound louder than the game plays.
 */
class FirstPlansTest {
	private record Case(String laser, boolean terrain, int variant, double z, int ox, int oz, float seed) {
		String name() {
			return laser + (terrain ? "" : "-noterrain") + " v" + variant + " z" + (int) z + " at " + ox + "," + oz + " seed " + seed;
		}
	}

	private static List<Case> cases() {
		List<Case> c = new ArrayList<>();
		for (String l : List.of("plasma", "godly", "blackhole", "meteor", "mothership")) {
			for (float seed : new float[] {37f, 418f}) {
				c.add(new Case(l, true, 0, 300, 0, 0, seed));
				c.add(new Case(l, false, 0, 300, 0, 0, seed));
				c.add(new Case(l, true, l.equals("mothership") ? 3 : 0, -2000, 137, -61, seed));
			}
		}
		return c;
	}

	static List<Plan.Ev> plan(Case c) {
		Laser l = Laser.byKey(c.laser);
		int bx = 10 + c.ox, by = 64, bz = -3 + c.oz;
		double px = bx + 0.5, py = 65.0, pz = bz + 0.5;
		double[] me = {px, 66.0, c.z + c.oz};
		String dim = "minecraft:overworld";
		return LaserSpec.require(l).plan(new LaserSpec.Shot(l, bx, by, bz, px, py, pz, c.terrain, dim, c.seed, me, c.variant, true, () -> null));
	}

	private record Node(float t, long seq, Plan.Ev ev) {}

	/** Every event of the plan as Strike plays them (a stage when it is due), as text: its time, then its command or action. */
	static List<String> play(List<Plan.Ev> top) {
		List<String> out = new ArrayList<>();
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int k = Float.compare(a.t, b.t);
			return k != 0 ? k : Long.compare(a.seq, b.seq);
		});
		long seq = 0;
		for (Plan.Ev e : top) {
			q.add(new Node(e.t(), seq++, e));
		}
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			if (e.job() != null) {
				List<Plan.Ev> more = e.job().get();
				out.add(e.t() + " job " + more.size());
				for (Plan.Ev m : more) {
					q.add(new Node(m.t(), seq++, m));
				}
			} else if (e.cmd() != null) {
				out.add(e.t() + " " + e.cmd());
			} else if (e.act() instanceof Plan.Spare s) {
				out.add(e.t() + " spare " + s.cmd());
			} else {
				out.add(e.t() + " " + e.act());
			}
		}
		return out;
	}

	private static String digest(List<String> lines) throws Exception {
		MessageDigest md = MessageDigest.getInstance("SHA-256");
		for (String l : lines) {
			md.update((l + "\n").getBytes(StandardCharsets.UTF_8));
		}
		return HexFormat.of().formatHex(md.digest());
	}

	private static Map<String, String> pinned() throws IOException {
		Map<String, String> m = new LinkedHashMap<>();
		try (InputStream in = FirstPlansTest.class.getResourceAsStream("first-plans.sha256")) {
			assertNotNull(in, "first-plans.sha256");
			for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				if (!l.isBlank() && !l.startsWith("#")) {
					int sp = l.lastIndexOf(' ');
					m.put(l.substring(0, sp), l.substring(sp + 1));
				}
			}
		}
		return m;
	}

	@Test
	void thePlansAreThePinnedOnes() throws Exception {
		Map<String, String> want = pinned();
		StringBuilder now = new StringBuilder();
		List<String> wrong = new ArrayList<>();
		for (Case c : cases()) {
			String d = digest(play(plan(c)));
			now.append(c.name()).append(' ').append(d).append('\n');
			if (!d.equals(want.get(c.name()))) {
				wrong.add(c.name());
			}
		}
		assertTrue(wrong.isEmpty(), "plans changed: " + wrong + "\n(the digests now:\n" + now + ")");
	}

	/** A number written with an exponent (1.0E-7), which a command's coordinates and counts can't read. */
	private static final Pattern EXPONENT = Pattern.compile("\\d[eE][-+]?\\d");
	private static final Pattern PLAYSOUND = Pattern.compile("playsound (\\S+) (master|block) @[as] (\\S+ \\S+ \\S+) (\\S+) (\\S+)( (\\S+))?$");

	@Test
	void whatAStrikeMustNeverDo() {
		for (Case c : cases()) {
			List<Plan.Ev> top = plan(c);
			for (int i = 1; i < top.size(); i++) {
				assertTrue(top.get(i - 1).t() <= top.get(i).t(), c.name() + ": the plan in time order");
			}
			Laser l = Laser.byKey(c.laser);
			Set<String> kinds = new HashSet<>();
			for (String line : play(top)) {
				String cmd = line.substring(line.indexOf(' ') + 1);
				float t = Float.parseFloat(line.substring(0, line.indexOf(' ')));
				assertTrue(t >= 0f && t <= l.length() + 2f, c.name() + ": within the strike: " + line);
				assertFalse(cmd.contains("NaN") || cmd.contains("Infinity"), c.name() + ": " + line);
				assertFalse(EXPONENT.matcher(cmd).find(), c.name() + ": a number a command can't read: " + line);
				String head = cmd.startsWith("spare ") ? "spare" : cmd.split(" ")[0];
				if (cmd.contains(" run ")) {
					head = cmd.substring(cmd.lastIndexOf(" run ") + 5).split(" ")[0];
				}
				kinds.add(head);
				Matcher s = PLAYSOUND.matcher(cmd);
				if (s.find()) {
					double vol = Double.parseDouble(s.group(4));
					assertTrue(s.group(2).equals("master") ? vol <= 1.0 : vol <= 16.0, c.name() + ": too loud: " + line);
					if (s.group(7) != null) {
						assertTrue(Double.parseDouble(s.group(7)) <= 1.0, c.name() + ": the least volume: " + line);
					}
				}
			}
			if (!c.terrain) {
				for (String k : List.of("fill", "setblock", "summon", "spare", "forceload")) {
					assertFalse(kinds.contains(k), c.name() + ": terrain off, but a " + k);
				}
			} else {
				assertTrue(kinds.contains("fill") && kinds.contains("spare"), c.name() + ": the land dug and what stands over it cleared");
			}
			assertTrue(kinds.contains("kill"), c.name() + ": the mobs killed");
		}
	}

	@Test
	void theSameSpotTheSameStrike() {
		Case c = cases().get(0);
		assertEquals(play(plan(c)), play(plan(c)));
	}
}
