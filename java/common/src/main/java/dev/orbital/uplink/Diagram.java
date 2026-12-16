package dev.orbital.uplink;

import dev.orbital.Laser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The target view's shapes (diagram.rs): what each strike does to the land, to scale. In blocks, the target at the origin,
 * +y towards where the player stands, +x to the player's right as they face the target.
 *
 * Each footprint is measured once, offline, from what the strike really leaves on a test land, for one fixed seed (7), and
 * kept as a static table, a block of lines a laser: `assets/orbitallaser/uplink/footprints-measured.txt`, written by
 * tools/uplink/footprint/regen.sh (its README says how; some lasers keep the hand-modelled marks drawn over the measured
 * outline). Nothing is measured in the game. Horizon's hand-modelled table, worked out by the Rust from the strikes'
 * functions (`footprints.txt`, tools/uplink/README.md), is still here: `-Dorbital.footprints=old`. A laser the table does not
 * know gets a plain disc from its bowl; one added to the port alone gives its own with {@link #register}.
 */
public final class Diagram {
	private Diagram() {}

	/** Bearings the crater's outline is sampled at. */
	public static final int RIM = 96;
	/** The labelled rings, blocks. */
	private static final float[] MARKS = {50f, 100f, 200f, 400f};

	/**
	 * A strike's footprint: the main crater's rim (its radius in blocks at each of RIM bearings, index 0 at +x, going round
	 * towards +y; all zero for no crater), whether its middle goes to bedrock, how far everything standing is flattened and
	 * the furthest it marks the land at all, where the player typically stands (on +y), and everything else.
	 */
	public record Footprint(float[] rim, boolean shaft, float flattens, float reach, float you, List<Extra> extras) {}

	public sealed interface Extra {
		/** A closed filled shape (a second crater, a wreck, a statue's base): its outline, x and y pairs in blocks. */
		record Fill(float[] pts) implements Extra {}

		/**
		 * A filled shape a fan from its middle would fold (a crater with something standing in it, one on the chunk grid, a
		 * ragged chain): filled piece by piece, each fanned from its own middle, and outlined along each of its closed loops
		 * (diagram.rs's `Extra::Region`). In the files a `region` line (the Rust's dump: `region P L`), then its `piece` and `loop` lines (the Rust's: P `rp` lines and L `rl` lines).
		 */
		record Region(List<float[]> pieces, List<float[]> loops) implements Extra {}

		/** An open or closed line (a trench, a fault, the edge of a swath). */
		record Line(float[] pts, boolean closed) implements Extra {}

		/** A ring about a point (an eye wall, a stripped band's edge), dashed or not. */
		record Ring(float cx, float cy, float r, boolean dashed) implements Extra {}

		/** A band between two radii about the target (a stripped or charred ring). */
		record Band(float a, float b) implements Extra {}

		/** A short word placed at a point ("TRENCH", "WRECK", "EYE", "SWATH", "FAULT"). */
		record Word(float x, float y, String word) implements Extra {}
	}

	/** Where a distance in blocks falls on a target view reaching `extent` blocks, as a share of its radius: a square-root scale with `extent` at 0.92. */
	public static float scaleIn(float blocks, float extent) {
		return 0.92f * (float) Math.sqrt(Math.max(blocks, 0f) / Math.max(extent, 1f));
	}

	public static float scale(float blocks) {
		return scaleIn(blocks, 400f);
	}

	/** How far out the target view reaches for a strike, blocks: 400 for most, further for the few whose land, reach or player lie past it. */
	public static float extent(String key) {
		load();
		Float e = EXTENTS.get(key);
		return e == null ? 400f : e;
	}

	/** The labelled rings for a view reaching `extent`, increasing, the last the extent itself. */
	public static float[] marks(float extent) {
		if (extent <= 400f) {
			return MARKS;
		} else if (extent <= 500f) {
			return M500;
		} else if (extent <= 600f) {
			return M600;
		} else if (extent <= 800f) {
			return M800;
		}
		return M1200;
	}

	private static final float[] M500 = {50f, 100f, 250f, 500f}, M600 = {50f, 150f, 300f, 600f}, M800 = {100f, 200f, 400f, 800f},
			M1200 = {100f, 300f, 600f, 1200f};

	/**
	 * Which table the views come from: the one measured from each strike's real land (`footprints-measured.txt`, written
	 * by tools/uplink/footprint/regen.sh, the default since the owner's approval on 2026-12-02), or Horizon's hand-modelled one
	 * written by the Rust (`footprints.txt`), picked with `-Dorbital.footprints=old` (and by the tests held to the Rust's own frames).
	 */
	public static final String MEASURED = "measured", OLD = "old";

	private static String table = System.getProperty("orbital.footprints", MEASURED);

	/** The table's file name for a choice ("old" for Horizon's; anything else the measured one). */
	static String file(String which) {
		return OLD.equals(which) ? "/assets/orbitallaser/uplink/footprints.txt" : "/assets/orbitallaser/uplink/footprints-measured.txt";
	}

	/** Use the other table from now on (tests): what was loaded and registered is forgotten. */
	public static synchronized void use(String which) {
		table = which == null ? MEASURED : which;
		FOOTPRINTS.clear();
		EXTENTS.clear();
		loaded = false;
		Proj.forget();
		LaserPlate.forgetFacts();
	}

	private static final Map<String, Footprint> FOOTPRINTS = new HashMap<>();
	private static final Map<String, Float> EXTENTS = new HashMap<>();
	private static boolean loaded;

	/** A laser's footprint by its key; an unknown key gets a plain disc from its bowl and no extras. */
	public static Footprint footprint(String key) {
		load();
		Footprint f = FOOTPRINTS.get(key);
		if (f != null) {
			return f;
		}
		Laser l = Laser.byKey(key);
		float r = l == null ? 0f : l.bowlR();
		float flattens = Catalog.entry(key).flattens();
		float[] rim = new float[RIM];
		java.util.Arrays.fill(rim, r);
		return new Footprint(rim, false, flattens, Math.max(flattens, r), 200f, List.of());
	}

	/** A laser's own footprint and its view's reach, for one the table does not have. */
	public static synchronized void register(String key, float extent, Footprint f) {
		load();
		FOOTPRINTS.put(key, f);
		EXTENTS.put(key, extent);
	}

	private static synchronized void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try (InputStream in = Diagram.class.getResourceAsStream(file(table))) {
			if (in == null) {
				return;
			}
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String key = null, line;
			float ext = 400f, flattens = 0f, reach = 0f, you = 200f;
			boolean shaft = false;
			float[] rim = new float[RIM];
			List<Extra> extras = new ArrayList<>();
			Extra.Region region = null;
			while ((line = r.readLine()) != null) {
				String[] w = line.split(" ");
				switch (w[0]) {
					case "laser" -> {
						key = w[1];
						ext = 400f;
						flattens = 0f;
						reach = 0f;
						you = 200f;
						shaft = false;
						rim = new float[RIM];
						extras = new ArrayList<>();
						region = null;
					}
					case "ext" -> ext = Float.parseFloat(w[1]);
					case "flattens" -> flattens = Float.parseFloat(w[1]);
					case "reach" -> reach = Float.parseFloat(w[1]);
					case "you" -> you = Float.parseFloat(w[1]);
					case "shaft" -> shaft = w[1].equals("1");
					case "rim" -> rim = floats(w, 1);
					case "fill" -> extras.add(new Extra.Fill(floats(w, 1)));
					case "line" -> extras.add(new Extra.Line(floats(w, 2), w[1].equals("1")));
					case "ring" -> extras.add(new Extra.Ring(Float.parseFloat(w[1]), Float.parseFloat(w[2]), Float.parseFloat(w[3]), w[4].equals("1")));
					case "band" -> extras.add(new Extra.Band(Float.parseFloat(w[1]), Float.parseFloat(w[2])));
					case "region" -> {
						region = new Extra.Region(new ArrayList<>(), new ArrayList<>());
						extras.add(region);
					}
					case "piece", "rp" -> {
						if (region != null) {
							region.pieces().add(floats(w, 1));
						}
					}
					case "loop", "rl" -> {
						if (region != null) {
							region.loops().add(floats(w, 1));
						}
					}
					case "word" -> extras.add(new Extra.Word(Float.parseFloat(w[1]), Float.parseFloat(w[2]), line.substring(w[0].length() + w[1].length() + w[2].length() + 3)));
					case "end" -> {
						if (key != null) {
							FOOTPRINTS.put(key, new Footprint(rim, shaft, flattens, reach, you, List.copyOf(extras)));
							EXTENTS.put(key, ext);
						}
						key = null;
					}
					default -> {
					}
				}
			}
		} catch (Exception e) {
			// (a wheel without its target views: every laser a plain disc)
		}
	}

	private static float[] floats(String[] w, int from) {
		float[] v = new float[w.length - from];
		for (int i = 0; i < v.length; i++) {
			v[i] = Float.parseFloat(w[from + i]);
		}
		return v;
	}
}
