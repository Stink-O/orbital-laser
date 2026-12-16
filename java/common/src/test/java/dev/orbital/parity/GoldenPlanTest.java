package dev.orbital.parity;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Java against Java: every event a plan makes, exactly as Strike gets it (a command's whole text, every field of an action, the
 * times as floats to the last bit), played as ParityDump plays them (a stage when it is due, reads and surveys answered from the
 * synthetic land). Its digest for each laser, scenario and shader seed goes to `GOLDEN_OUT/digests.txt`, and with GOLDEN_FULL=1
 * the whole stream to `GOLDEN_OUT/LASER-SCENARIO-SEED.txt.gz`: two runs (before and after a change to how a plan is worked out)
 * must give the same digests. Off unless GOLDEN_OUT is set:
 * <pre>
 * GOLDEN_OUT=DIR GOLDEN_SET=plans|all|plasma,meteor ./gradlew :common:parityDump --tests dev.orbital.parity.GoldenPlanTest
 * </pre>
 * `plans` is the first five lasers (the standard three, the Meteor Storm, the Mothership) with every compare.py scenario at four seeds
 * and one moved off the world's origin; `all` adds one scenario with terrain and the light run of every other laser (they share
 * Plan, Rng and Laser).
 */
@Tag("parity")
class GoldenPlanTest {
	private record Scen(String name, boolean terrain, int variant, double z, int ox, int oz) {}

	private static final String SMALL = "land.txt.gz", BIG = "land-big.txt.gz", VILLAGE = "land-village.txt.gz";

	/** compare.py's LASERS: land and scenarios. */
	private static final Map<String, Object[]> LASERS = new LinkedHashMap<>();

	private static void laser(String key, String land, Scen... s) {
		LASERS.put(key, new Object[] {land, s});
	}

	private static Scen s(String name, int terrain, int variant, double z) {
		return new Scen(name, terrain == 1, variant, z, 0, 0);
	}

	static {
		laser("plasma", SMALL, s("near", 1, 0, 300), s("far", 1, 0, 2500), s("noterrain", 0, 0, 300));
		laser("godly", SMALL, s("near", 1, 0, 300), s("far", 1, 0, 2500), s("noterrain", 0, 0, 300));
		laser("blackhole", SMALL, s("near", 1, 0, 300), s("far", 1, 0, 2500), s("noterrain", 0, 0, 300));
		laser("meteor", SMALL, s("near", 1, 0, 300), s("far", 1, 0, 2000), s("noterrain", 0, 0, 300));
		laser("mothership", SMALL, s("main", 1, 0, 300), s("behind", 1, 1, -300), s("left", 1, 2, 300), s("right", 1, 3, -2000),
				s("above", 1, 4, 2000), s("noterrain", 0, 0, 300));
		laser("payload", SMALL, s("main", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("planetkiller", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("downfall", SMALL, s("main", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("nuke", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("sinkhole", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("rod", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("tsunami", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("hurricane", VILLAGE, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("crystalbloom", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("supercell", SMALL, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("carpetbomb", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("convergence", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("fold", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("skybreak", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("supervolcano", BIG, s("near", 1, 0, 1500), s("noterrain", 0, 0, 1500));
		laser("sixstars", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("worldeater", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("earthquake", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("colossi", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
		laser("unloading", BIG, s("near", 1, 0, 300), s("noterrain", 0, 0, 300));
	}

	private static final List<String> PLANS = List.of("plasma", "godly", "blackhole", "meteor", "mothership");
	private static final float[] SEEDS = {37.0f, 0.0f, 418.0f, 999.0f};

	@Test
	void golden() throws Exception {
		String outDir = System.getenv("GOLDEN_OUT");
		Assumptions.assumeTrue(outDir != null && !outDir.isEmpty(), "GOLDEN_OUT not set");
		Path out = Path.of(outDir);
		Files.createDirectories(out);
		boolean full = "1".equals(System.getenv("GOLDEN_FULL"));
		String set = System.getenv().getOrDefault("GOLDEN_SET", "plans");
		List<String> keys = set.equals("plans") ? PLANS : set.equals("all") ? new ArrayList<>(LASERS.keySet()) : List.of(set.split(","));
		Path parity = Path.of(System.getProperty("user.dir")).resolve("tools/parity");
		if (!Files.isDirectory(parity)) {
			parity = Path.of(System.getProperty("user.dir")).getParent().resolve("tools/parity");
		}
		Map<String, ParityLand> lands = new LinkedHashMap<>();
		StringBuilder digests = new StringBuilder();
		for (String key : keys) {
			Laser laser = Laser.byKey(key);
			Object[] spec = LASERS.get(key);
			String landFile = (String) spec[0];
			ParityLand land = lands.get(landFile);
			if (land == null) {
				lands.clear(); // (one land held at a time)
				land = ParityLand.load(parity.resolve(landFile));
				lands.put(landFile, land);
			}
			List<Scen> scens = new ArrayList<>(List.of((Scen[]) spec[1]));
			float[] seeds = {37.0f};
			if (PLANS.contains(key)) {
				seeds = SEEDS;
				// (moved off the world's origin: the standard lasers' and the Mothership's own seeds come from the target block)
				scens.add(new Scen("moved", true, key.equals("mothership") ? 2 : 0, 300, 137, -61));
			}
			for (Scen sc : scens) {
				for (float seed : seeds) {
					String tag = key + "-" + sc.name + "-" + (int) seed;
					MessageDigest md = MessageDigest.getInstance("SHA-256");
					long[] n = {0};
					BufferedWriter w = full ? new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(out.resolve(tag + ".txt.gz"))),
							StandardCharsets.UTF_8)) : null;
					play(land, laser, sc, seed, line -> {
						byte[] b = (line + "\n").getBytes(StandardCharsets.UTF_8);
						md.update(b);
						n[0]++;
						if (w != null) {
							try {
								w.write(line);
								w.write('\n');
							} catch (java.io.IOException e) {
								throw new java.io.UncheckedIOException(e);
							}
						}
					});
					if (w != null) {
						w.close();
					}
					if (PLANS.contains(key) && !sc.name.equals("moved")) {
						// (and the parity dump of it, for tools/parity/compare.py --java-dir build/parity-golden/seed-N)
						Path pd = Path.of(System.getProperty("user.dir")).resolve("build/parity-golden/seed-" + (int) seed);
						Files.createDirectories(pd);
						String file = sc.name.equals("main") ? "java-" + key + ".txt" : "java-" + key + "-" + sc.name + ".txt";
						List<String> problems = new ArrayList<>();
						try (java.io.Writer pw = Files.newBufferedWriter(pd.resolve(file))) {
							ParityDump.play(setup(land, laser, sc, seed), land, problems, pw, ParityDump.Limits.of(laser.length()));
						}
						if (!problems.isEmpty()) {
							throw new AssertionError(tag + ": " + problems.get(0));
						}
					}
					String d = tag + " " + n[0] + " " + HexFormat.of().formatHex(md.digest());
					System.out.println("golden " + d);
					digests.append(d).append('\n');
				}
			}
		}
		Files.writeString(out.resolve("digests-" + set.replace(',', '_') + ".txt"), digests);
	}

	private static String ft(float t) {
		return Float.toString(t);
	}

	private record Node(float t, long seq, Plan.Ev ev) {}

	/** The scenario's land set and its plan made, as LaserParityTest.scenario does. */
	private static List<Plan.Ev> setup(ParityLand land, Laser laser, Scen sc, float seed) {
		Columns.clear();
		land.offset(sc.ox, sc.oz);
		land.water = laser.key().equals("earthquake");
		land.lake = land.water && sc.variant == 1;
		land.tx = 10 + sc.ox;
		land.tz = -3 + sc.oz;
		return LaserParityTest.plan(laser, sc.terrain, new double[] {10.5 + sc.ox, 66.0, sc.z + sc.oz}, sc.variant, sc.ox, sc.oz, seed);
	}

	/** Plays the scenario's plan: one line a thing, exact. */
	private static void play(ParityLand land, Laser laser, Scen sc, float seed, java.util.function.Consumer<String> out) {
		List<Plan.Ev> ev = setup(land, laser, sc, seed);
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(a.t, b.t);
			return c != 0 ? c : Long.compare(a.seq, b.seq);
		});
		long[] seq = {0};
		out.accept("plan " + ev.size());
		for (Plan.Ev e : ev) {
			q.add(new Node(e.t(), seq[0]++, e));
		}
		float stop = laser.length() + 120f;
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			if (e.t() > stop && e.t() < 1.0e8f) {
				out.accept("cut " + ft(e.t()) + " " + q.size());
				break;
			}
			String ts = ft(e.t());
			if (e.job() != null) {
				List<Plan.Ev> more = e.job().get();
				out.accept("job " + ts + " " + more.size());
				for (Plan.Ev m : more) {
					q.add(new Node(m.t(), seq[0]++, m));
				}
			} else if (e.cmd() != null) {
				out.accept("cmd " + ts + " " + e.cmd());
			} else {
				switch (e.act()) {
					case Plan.Edit ed -> {
						Blocks b = ed.blocks();
						out.accept("edit " + ts + " " + b.runs.size() + " landing=" + b.landing + " cleanup=" + b.cleanup + " clear=" + b.clearOfPlayer
								+ " urgent=" + b.urgent + " yields=" + b.yields + " shed=" + b.shed + " later=" + (b.later != null) + " made=" + (b.made != null)
								+ " palette=" + b.palette + " filters=" + b.filters);
						StringBuilder r = new StringBuilder();
						for (Blocks.Run run : b.runs) {
							r.setLength(0);
							r.append("run ").append(run.x()).append(' ').append(run.z()).append(' ').append(run.y()).append(' ').append(run.height())
									.append(' ').append(run.surface()).append(' ').append(run.block()).append(' ').append(run.only());
							out.accept(r.toString());
						}
						if (b.made != null) {
							b.made.run();
						}
					}
					case Plan.Hand h -> out.accept("hand " + ts);
					case Plan.Shove sh -> out.accept("shove " + ts + " " + sh.fx() + " " + sh.fy() + " " + sh.fz() + " " + sh.out() + " " + sh.up() + " " + sh.reach());
					case Plan.Read r -> {
						out.accept("read " + ts + " tag=" + r.tag() + " n=" + r.xz().length / 2 + " " + r.below() + "+" + r.above() + " " + ParityDump.fnv(r.xz()));
						Columns.testAnswer(r.tag(), land.answer(r.xz(), r.below(), r.above()));
					}
					case Plan.Survey sv -> {
						out.accept("survey " + ts + " tag=" + sv.tag() + " n=" + sv.xz().length / 2 + " " + ParityDump.fnv(sv.xz()));
						int[] h = new int[sv.xz().length / 2];
						for (int i = 0; i < h.length; i++) {
							h[i] = land.ground(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
						}
						Columns.testGround(sv.tag(), h);
						if (land.water) {
							int[] w = new int[h.length];
							for (int i = 0; i < w.length; i++) {
								w[i] = h[i] == Integer.MIN_VALUE ? 0 : land.water(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
							}
							Columns.testWater(sv.tag(), w);
						}
					}
					case Plan.Words w -> out.accept("words " + ts + " " + w.index() + " n=" + w.words().length + " " + ParityDump.fnv(w.words()));
					case Plan.Table tb -> out.accept("table " + ts + " n=" + tb.words().length + " " + ParityDump.fnv(tb.words()));
					case Plan.Spare sp -> out.accept("spare " + ts + " " + sp.cmd());
					case Plan.SoundFrom f -> out.accept(String.format(Locale.ROOT, "soundfrom %s %s %s %s %s %s %s", ts, f.event(), java.util.Arrays.toString(f.from()),
							java.util.Arrays.toString(f.to()), f.volume(), f.pitch(), java.util.Arrays.toString(f.band())));
				}
			}
		}
	}
}
