package dev.orbital.earthquake;

import static dev.orbital.earthquake.EqPlates.EQ_AFTER;
import static dev.orbital.earthquake.EqPlates.EQ_BASE;
import static dev.orbital.earthquake.EqPlates.EQ_CAP;
import static dev.orbital.earthquake.EqPlates.EQ_CLIMAX;
import static dev.orbital.earthquake.EqPlates.EQ_CRACK;
import static dev.orbital.earthquake.EqPlates.EQ_REST;
import static dev.orbital.earthquake.EqPlates.EQ_SEG;
import static dev.orbital.earthquake.EqPlates.EQ_STILL;

import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's sounds (strike/eq_sounds.rs): what plays when. The synthesized take only (the Rust's default; its
 * `/orbital quakesound real`, the earlier set shaped from recordings, is not ported). Every file sits at a fixed level against the
 * others, so a cue's volume is its distance only; events heard from more than one distance have `_near`, `_mid` and `_far` files,
 * cross-faded by the player's distance. Through the ground late by the distance over 1700 blocks a second, through the air over 343.
 *
 * With the terrain on the rift erupts after the climax (the lake of lava in the main fault's trench): `erupt` from ERUPT_T (the vents
 * lighting, the curtain's roar, down to spatter), at EQ_AFTER the aftershock's blow through the ground (`aftershock`) and the
 * eruption's `surge`, all over by 30.5 s; the eruption is played along the lake, the blow at the cliff. A big block of the lip going
 * into the lava plays one of three `calve` files (`slabCues`, by the block's size), the small slabs a fall of rock.
 */
public final class EqSounds {
	private EqSounds() {}

	private static final float TEAR_PASS = 1.6f;
	private static final float TEARCLOSE_PASS = 0.35f;
	private static final float HEAVEBLOW_AT = 0.25f;
	private static final float HEAVE_AT = 0.05f;
	private static final float GRIND_AT = 0.04f;
	private static final float KNOCK_AT = 0.15f;
	private static final float BUILD_LEN = 4.5f;
	private static final float CLIMAXBLOW_AT = 0.4f;
	private static final float CLIMAX_AT = 0.05f;
	private static final float SETTLE_AT = 0.2f;
	/** The eruption's first vent lighting, its surge's start, the aftershock's blow (after the ground's lift). */
	private static final float ERUPT_AT = 0.1f;
	private static final float SURGE_AT = 0.1f;
	private static final float AFTERSHOCK_AT = 0.35f;
	/** A big block of the lip breaking away, in its file. */
	private static final float CALVE_AT = 0.05f;
	/** The rift erupts from here (terrain on): the curtain lights along the lake of lava, out from the target. */
	private static final float ERUPT_T = EQ_CLIMAX + 0.4f;
	/**
	 * A block of the lip of this many columns or more is one of the big ones: it plays one of the CALVE_FILES calves, a smaller one a
	 * fall of rock. One that goes while the plates still move plays CALVE_CLIMAX of its calve, one that goes once they are still
	 * CALVE_STILL of it.
	 */
	private static final int CALVE_FROM = 140;
	private static final int CALVE_FILES = 3;
	private static final float CALVE_CLIMAX = 0.7f;
	private static final float CALVE_STILL = 0.5f;
	private static final float FALL1_AFTER = 1.2f;
	private static final float FALL2_BEFORE = 2.2f;
	private static final float[] STAND_AFTER = {3.2f, 6.4f, 9.7f};
	private static final double[] STAND_VOL = {0.95, 0.85, 0.75};
	private static final float[] SLIDE_T = {31.5f, 33.4f, 35.7f, 38.3f};
	private static final float[] SLIDE_VOL = {1.0f, 0.85f, 0.7f, 0.55f};
	private static final float POUR_T = 33.0f;
	private static final double RIP_FROM = 200.0;
	private static final double GROUND_V = 1700.0;
	private static final double AIR_V = 343.0;
	private static final float TREE_SPLIT = 0.04f;
	private static final int TREE_FILES = 3;
	private static final int TREE_HASH = 0x7ee5;

	private static final String[] TIERS = {"near", "mid", "far"};
	private static final String SYN = "syn_";
	/** The synthesized take's events and the tiers each has files for (`syn_{event}_{tier}`): bit 1 near, 2 mid, 4 far. */
	private static final String[] EVENTS = {"bed", "blow", "tear", "tearclose", "rip", "branch", "heaveblow", "heave", "grind1", "grind2", "grind3",
		"knock", "fall1", "fall2", "fall3", "fall4", "fall5", "build", "climaxblow", "climax", "settle", "slide1", "slide2", "slide3", "slide4", "pour",
		"tree1", "tree2", "tree3", "erupt", "surge", "aftershock", "calve1", "calve2", "calve3"};
	private static final int[] TIER_BITS = {7, 7, 7, 7, 6, 3, 7, 7, 3, 3, 3, 7, 3, 3, 3, 3, 3, 7, 7, 7, 7, 3, 3, 3, 3, 3, 3, 3, 3, 7, 7, 7, 7, 7, 7};

	/** Every sound event the take plays (without the namespace): for sounds.json and its check (EqSoundsTest). */
	public static List<String> events() {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < EVENTS.length; i++) {
			for (int k = 0; k < 3; k++) {
				if ((TIER_BITS[i] & (1 << k)) != 0) {
					out.add("earthquake." + SYN + EVENTS[i] + "_" + TIERS[k]);
				}
			}
		}
		return out;
	}

	private static double[] weights(double d) {
		double x = RustMath.smooth01((d - 60.0) / 100.0) * (Math.PI / 2.0);
		double y = RustMath.smooth01((d - 350.0) / 300.0) * (Math.PI / 2.0);
		return new double[] {Math.cos(x), Math.sin(x) * Math.cos(y), Math.sin(x) * Math.sin(y)};
	}

	private static double gain(double d) {
		return RustMath.clamp(1.0 / (1.0 + Math.max(d - 60.0, 0.0) / 500.0), 0.3, 1.0);
	}

	private static final float[][] BANDS = {{0.0f, 0.0f, 60.0f, 160.0f}, {60.0f, 160.0f, 350.0f, 650.0f}, {350.0f, 650.0f, 0.0f, 0.0f}};

	private static int index(String name) {
		for (int i = 0; i < EVENTS.length; i++) {
			if (EVENTS[i].equals(name)) {
				return i;
			}
		}
		return -1;
	}

	/** Event `name` at strike second `t`, `vol` of it, in each tier it has: along the line `from` (two points), or in the ears (null). */
	private static void play(Plan p, float t, String name, double vol, double d, double[][] from) {
		int ix = index(name);
		if (ix < 0) {
			return;
		}
		double[] w = weights(d);
		double g = gain(d);
		for (int k = 0; k < 3; k++) {
			if ((TIER_BITS[ix] & (1 << k)) == 0) {
				continue;
			}
			String event = "orbitallaser:earthquake." + SYN + name + "_" + TIERS[k];
			if (from != null) {
				p.act(Math.max(t, 0.0f), new Plan.SoundFrom(event, from[0], from[1], (float) Math.min(vol, 1.0), 1.0f, BANDS[k].clone()));
			} else {
				double v = vol * w[k] * g;
				if (v > 0.002) {
					p.at(Math.max(t, 0.0f), "playsound " + event + " master @s ~ ~ ~ " + Plan.num((float) Math.min(v, 1.0)) + " 1");
				}
			}
		}
	}

	/** The lines the sounds in the air are made along: the cliff in the zone, the crack toward the player, the target. */
	private static double[][][] sources(EqPlates pl) {
		float u = pl.meUv[0];
		double y = (double) pl.block[1] + 1.0;
		float zone = (EQ_CAP + 1.0f) * pl.reach;
		float back, fore;
		if (u >= 0.0f) {
			back = (EQ_CAP + 1.07f) * pl.reach;
			fore = pl.crackEnd;
		} else {
			back = pl.crackEnd;
			fore = (EQ_CAP + 1.07f) * pl.reach;
		}
		double[] target = {(double) pl.block[0] + 0.5, y, (double) pl.block[2] + 0.5};
		return new double[][][] {{at(pl, -zone, y), at(pl, zone, y)}, {at(pl, -back, y), at(pl, fore, y)}, {target, target.clone()}};
	}

	private static double[] at(EqPlates pl, float u, double y) {
		double[] w = pl.worldOf(u, 0.0f);
		return new double[] {w[0] + 0.5, y, w[1] + 0.5};
	}

	private static int climaxIndex() {
		for (int i = 0; i < EQ_BASE.length; i++) {
			if (Math.abs(EQ_BASE[i] - EQ_CLIMAX) < 1e-3f) {
				return i;
			}
		}
		return EQ_BASE.length - 1;
	}

	private static double dz(EqPlates pl) {
		float u = pl.meUv[0], v = pl.meUv[1];
		return (double) EqUtil.hypot(Math.max(Math.abs(u) - (EQ_CAP + 1.0f) * pl.reach, 0.0f), v);
	}

	/** The strike's sounds for the player where they stood as it fired, `dist` blocks from the target (`eq_sounds`). */
	static void sounds(Plan p, EqPlates pl, double dist) {
		int n = pl.near();
		float u = pl.meUv[0], v = pl.meUv[1];
		double dz = dz(pl);
		float end = u >= 0.0f ? pl.crackEnd : (EQ_CAP + 1.07f) * pl.reach;
		double dc = (double) EqUtil.hypot(Math.max(Math.abs(u) - end, 0.0f), v);
		float gl = (float) (dz / GROUND_V), al = (float) (dz / AIR_V);
		double[][][] src = sources(pl);
		double[][] cliff = src[0], crack = src[1], far = src[2];
		int ci = climaxIndex();
		play(p, gl, "bed", 1.0, dz, null);
		play(p, gl, "blow", 1.0, dz, cliff);
		float heard = pl.arrive(new float[] {RustMath.clampF(u, -pl.crackEnd, pl.crackEnd), 0.0f}, EqPlates.K_MAIN) + (float) (dc / AIR_V);
		double tv = Math.max(1.0 / (1.0 + Math.max((double) (Math.abs(u) - (EQ_CAP + 1.07f) * pl.reach), 0.0) / 250.0), 0.35);
		if (heard - TEAR_PASS >= EQ_CRACK - 0.1f) {
			play(p, heard - TEAR_PASS, "tear", tv, dc, crack);
		} else {
			play(p, Math.max(heard - TEARCLOSE_PASS, EQ_CRACK - 0.05f), "tearclose", tv, dc, crack);
		}
		if (dist > RIP_FROM) {
			play(p, EQ_CRACK + (float) (dist / AIR_V), "rip", 0.8, dist, far);
		}
		play(p, pl.arrive(new float[] {EQ_SEG * pl.reach, 0.0f}, EqPlates.K_SEG) + al, "branch", 0.9, dz, cliff);
		float h = pl.lurch(n, 0).t();
		play(p, h - HEAVEBLOW_AT + gl, "heaveblow", 1.0, dz, cliff);
		play(p, h - HEAVE_AT + al, "heave", 1.0, dz, cliff);
		for (int k = 1; k < ci; k++) {
			EqPlates.Lurch lk = pl.lurch(n, k);
			play(p, lk.t() - GRIND_AT + al, "grind" + ((k - 1) % 3 + 1), 1.0, dz, cliff);
			play(p, lk.t() - KNOCK_AT + gl, "knock", 0.55 + 3.0 * (double) Math.abs(lk.w()), dz, cliff);
		}
		float c = pl.lurch(n, ci).t();
		if (ci > 2) {
			play(p, pl.lurch(n, 2).t() + FALL1_AFTER + al, "fall1", 1.0, dz, cliff);
		}
		play(p, c - FALL2_BEFORE + al, "fall2", 0.8, dz, cliff);
		play(p, c - BUILD_LEN + al, "build", 1.0, dz, cliff);
		play(p, c - CLIMAXBLOW_AT + gl, "climaxblow", 1.0, dz, cliff);
		play(p, c - CLIMAX_AT + al, "climax", 1.0, dz, cliff);
		if (pl.rest) {
			for (int k = 0; k < STAND_AFTER.length; k++) {
				play(p, c + STAND_AFTER[k] + al, "fall" + (k + 3), STAND_VOL[k], dz, cliff);
			}
		}
		// the rift erupting (the lake of lava: terrain on): the curtain along the lake, the aftershock's blow through the ground with its
		// bass on the picture, the eruption's surge with it
		if (pl.lake() != Integer.MIN_VALUE) {
			float lend = pl.faultLakeEnd();
			double ly = (double) pl.block[1] + 1.0;
			double[][] lake = {at(pl, -lend, ly), at(pl, lend, ly)};
			double dl = (double) EqUtil.hypot(Math.max(Math.abs(u) - lend, 0.0f), v);
			float ll = (float) (dl / AIR_V);
			play(p, ERUPT_T - ERUPT_AT + ll, "erupt", 1.0, dl, lake);
			play(p, EQ_AFTER - AFTERSHOCK_AT + gl, "aftershock", 1.0, dz, cliff);
			play(p, EQ_AFTER - SURGE_AT + ll, "surge", 1.0, dl, lake);
		}
		play(p, EQ_REST - SETTLE_AT + gl, "settle", 1.0, dz, null);
		int slides = pl.rest ? 4 : 2;
		for (int k = 0; k < slides; k++) {
			play(p, SLIDE_T[k] + al, "slide" + (k + 1), (double) SLIDE_VOL[k], dz, cliff);
		}
		if (!pl.rest) {
			String[] names = {"grind2", "grind3"};
			int j = 0;
			for (int k = ci + 1; k < pl.lurchN() && j < names.length; k++, j++) {
				play(p, pl.lurch(n, k).t() - GRIND_AT + al, names[j], 0.7, dz, cliff);
			}
		}
	}

	/** Water pouring into the canyon (`eq_pour`), from a stage of the land's once it has found water it sets flowing. */
	public static void pour(Plan p, EqPlates pl) {
		double dz = dz(pl);
		play(p, POUR_T + (float) (dz / AIR_V), "pour", 1.0, dz, sources(pl)[0]);
	}

	private static int treeFile(int[] h) {
		return Integer.remainderUnsigned(EqUtil.h(TREE_HASH, h[0], h[2] ^ (h[1] * 0x27d4_eb2f)), TREE_FILES) + 1;
	}

	/** A sound cue: when, and what. */
	public record Cue(float t, Plan.SoundFrom sound) {}

	/** The sounds of the trees that fall, for a player at `me` (`eq_tree_cues`), in time order. */
	public static List<Cue> treeCues(List<EqTrees.EqTree> trees, double[] me) {
		List<Cue> out = new ArrayList<>();
		for (EqTrees.EqTree tree : trees) {
			double[] at = {(double) tree.h()[0] + 0.5, (double) tree.h()[1] + 1.5, (double) tree.h()[2] + 0.5};
			double d = Math.sqrt(Math.pow(at[0] - me[0], 2) + Math.pow(at[1] - me[1], 2) + Math.pow(at[2] - me[2], 2));
			float t = Math.max(tree.t0() + (float) (d / AIR_V) - TREE_SPLIT, 0.0f);
			int k = treeFile(tree.h());
			for (int i = 0; i < 2; i++) {
				out.add(new Cue(t, new Plan.SoundFrom("orbitallaser:earthquake." + SYN + "tree" + k + "_" + TIERS[i], at, at, 1.0f, 1.0f, BANDS[i].clone())));
			}
		}
		out.sort((a, b) -> EqUtil.cmp(a.t(), b.t()));
		return out;
	}

	private static int columns(EqTrees.EqSlab s) {
		return (s.hi()[0] - s.lo()[0] + 1) * (s.hi()[1] - s.lo()[1] + 1);
	}

	private static int place(EqTrees.EqSlab s) {
		return s.lo()[0] * 31 ^ s.lo()[1] * 17;
	}

	/**
	 * The sounds of the slabs and blocks of the lip that come away, for a player at `me` (`eq_slab_cues`), each placed at its middle,
	 * late by d / 343, each tier by how far it is from the player. A slab: one of the five falls of rock (by its place), 0.15 s after
	 * it begins to go. A big block (CALVE_FROM columns or more): one of the three calves in all three tiers, its break-away (CALVE_AT
	 * in) as it begins to go, louder the bigger it is; the take by its place among the big ones given (in the order they go), so two
	 * that go together never play the same file. In time order.
	 */
	public static List<Cue> slabCues(List<EqTrees.EqSlab> slabs, double[] me) {
		List<Cue> out = new ArrayList<>();
		List<Integer> big = new ArrayList<>();
		for (int i = 0; i < slabs.size(); i++) {
			if (columns(slabs.get(i)) >= CALVE_FROM) {
				big.add(i);
			}
		}
		big.sort((a, b) -> {
			int c = EqUtil.cmp(slabs.get(a).t0(), slabs.get(b).t0());
			return c != 0 ? c : Integer.compare(a, b);
		});
		int first = big.isEmpty() ? 0 : Math.floorMod(place(slabs.get(big.get(0))), CALVE_FILES);
		for (int i = 0; i < slabs.size(); i++) {
			EqTrees.EqSlab s = slabs.get(i);
			double[] at = {(double) (s.lo()[0] + s.hi()[0]) * 0.5 + 0.5, (double) s.yb() + 12.0, (double) (s.lo()[1] + s.hi()[1]) * 0.5 + 0.5};
			double d = Math.sqrt(Math.pow(at[0] - me[0], 2) + Math.pow(at[1] - me[1], 2) + Math.pow(at[2] - me[2], 2));
			int rank = big.indexOf(i);
			if (rank >= 0) {
				float t = Math.max(s.t0() - CALVE_AT + (float) (d / AIR_V), 0.0f);
				int k = 1 + (rank + first) % CALVE_FILES;
				float volume = Math.min(0.75f + 0.25f * (float) (columns(s) - CALVE_FROM) / 260.0f, 1.0f) * (s.t0() < EQ_STILL ? CALVE_CLIMAX : CALVE_STILL);
				for (int j = 0; j < 3; j++) {
					out.add(new Cue(t, new Plan.SoundFrom("orbitallaser:earthquake." + SYN + "calve" + k + "_" + TIERS[j], at, at, volume, 1.0f, BANDS[j].clone())));
				}
				continue;
			}
			float t = s.t0() + 0.15f + (float) (d / AIR_V);
			int k = 1 + Math.floorMod(place(s), 5);
			for (int j = 0; j < 2; j++) {
				out.add(new Cue(t, new Plan.SoundFrom(String.format(Locale.ROOT, "orbitallaser:earthquake.%sfall%d_%s", SYN, k, TIERS[j]), at, at, 1.0f, 0.85f, BANDS[j].clone())));
			}
		}
		out.sort((a, b) -> EqUtil.cmp(a.t(), b.t()));
		return out;
	}
}
