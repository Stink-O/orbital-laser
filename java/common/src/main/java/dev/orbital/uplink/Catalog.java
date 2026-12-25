package dev.orbital.uplink;

import dev.orbital.Laser;
import java.util.ArrayList;
import java.util.List;

/**
 * The wheel's plate for each laser (catalog.rs): its class, what it leaves, how far it flattens the land and what it does to
 * the player. Plain data, the Rust's (which takes the numbers from the strikes' own constants, named here beside each; the
 * unit test holds this table to the Rust's, `uplink/catalog.txt`). A laser the table does not know (one added to
 * {@link Laser#ALL} later) gets a default: class EARTH, a "?" crater, twice its bowl flattened, no effects; so it shows on the
 * wheel with no change here, until it is given its own line.
 */
public final class Catalog {
	private Catalog() {}

	/** The wheel's classes, in the order the arrows turn through them. */
	public static final String[] CLASSES = {"BEAMS", "ORBIT", "BOMBS", "STORMS", "EARTH"};
	public static final int BEAMS = 0, ORBIT = 1, BOMBS = 2, STORMS = 3, EARTH = 4;

	/** The newest laser: its blade and its class's arrow say NEW until it has been fired once. Move it on with each new laser ("": none). */
	public static final String NEWEST = "naughtylist";

	/**
	 * The laser remade last: its blade and its class's arrow say UPDATED until it has been fired once since ("": none). Firing it is
	 * counted under UPDATED_KEY too, as most players had fired the old one: a new name there with each remake.
	 */
	public static final String UPDATED = "plasma", UPDATED_KEY = "plasma.remake";

	/** The lasers the wheel lists, in the Rust's order: every laser this port plays. */
	public static List<Laser> lasers() {
		return listed;
	}

	private static List<Laser> listed = Laser.ALL;

	/**
	 * For the tests that hold the wheel to Horizon 0.5.19's own frames (UplinkGoldenTest, GeoTest): the wheel with only the
	 * lasers Horizon has (the port's own, the Unloading, left out); null puts every laser back.
	 */
	static void listOnly(List<Laser> only) {
		listed = only == null ? Laser.ALL : List.copyOf(only);
		members = null;
	}

	private static volatile java.util.Set<String> hidden = java.util.Set.of();

	/**
	 * The lasers the wheel does not show now (dev.orbital.Season: out of season). They keep their place in {@link #lasers}, so no
	 * index held anywhere moves; they are only in no class ({@link #members}). A wheel that is open is told (UplinkState.relist).
	 */
	public static void hide(java.util.Set<String> keys) {
		hidden = java.util.Set.copyOf(keys);
		members = null;
	}

	/** Whether the wheel does not show laser `key` now: nothing of it is built ahead of a pick either. */
	public static boolean isHidden(String key) {
		return hidden.contains(key);
	}

	public static int indexOf(String key) {
		List<Laser> l = lasers();
		for (int i = 0; i < l.size(); i++) {
			if (l.get(i).key().equals(key)) {
				return i;
			}
		}
		return -1;
	}

	/** What a strike does to the player, shown as plain words on the plate. */
	public enum Effect {
		PUSHES("PUSHES YOU"), CARRIES("CARRIES YOU"), SWALLOWS("SWALLOWS YOU"), MOVES("MOVES YOU"), FLASHING("FLASHING LIGHT");

		public final String label;

		Effect(String label) {
			this.label = label;
		}
	}

	/**
	 * A laser's plate: its class (an index into CLASSES), what it leaves as short plain text, how many blocks out from the
	 * target everything standing is flattened (0: nothing), and what it does to the player.
	 */
	public record Entry(int cls, String crater, float flattens, Effect... effects) {}

	private static final Effect P = Effect.PUSHES, C = Effect.CARRIES, S = Effect.SWALLOWS, M = Effect.MOVES, F = Effect.FLASHING;

	/** A laser's entry by its key. */
	public static Entry entry(String key) {
		return switch (key) {
			// strike.rs's plan: everything above ground blown away within 44 blocks, 52 for the black hole (`blast_r`)
			case "plasma" -> new Entry(BEAMS, "88 wide, to bedrock", 44f);
			case "godly" -> new Entry(BEAMS, "56 wide, to bedrock", 44f);
			case "blackhole" -> new Entry(BEAMS, "68 wide, to bedrock", 52f);
			// the extinction: the land cleared out to 100
			case "meteor" -> new Entry(ORBIT, "124 wide, to bedrock", 100f);
			// the mothership's crater: the blast's discs, 34 round
			case "mothership" -> new Entry(ORBIT, "44 wide, a trench 100 long", 34f);
			// the Downfall flattens nothing round the target itself: its wreck crushes the land under it
			case "downfall" -> new Entry(ORBIT, "a wreck 1,120 long", 0f);
			case "planetkiller" -> new Entry(BEAMS, "480 wide, 80 deep", 340f); // PK_BLAST
			case "crystalbloom" -> new Entry(BEAMS, "176 wide, 28 deep", 130f); // CB_BLAST
			// everything over the pit goes, nothing past it: the pit's mean radius, SH_R
			case "sinkhole" -> new Entry(EARTH, "224 wide, to bedrock", 112f);
			case "payload" -> new Entry(BOMBS, "42 wide, 9 deep", 85f); // PL_FLAT
			case "nuke" -> new Entry(BOMBS, "200 wide, 40 deep", 230f, P); // NK_FLAT
			case "rod" -> new Entry(ORBIT, "120 wide, 50 deep", 200f, P, F); // RD_FLAT
			// the Supercell's finale: the trees round it blasted out to 95
			case "supercell" -> new Entry(STORMS, "70 wide, 24 deep", 95f, P);
			// everything built taken out to HU_R_LIFT, nothing past it
			case "hurricane" -> new Entry(STORMS, "none", 150f, C, F);
			// the swath, TS_HALF each side of the wave's line
			case "tsunami" -> new Entry(STORMS, "none, a swath 690 wide", 345f, C, F);
			case "fold" -> new Entry(EARTH, "530 wide, to bedrock", 340f, P, F); // FD_FLAT
			// the trees felled out to VC_FELLED round the vent
			case "supervolcano" -> new Entry(EARTH, "560 wide, 90 deep", 482f, P, F);
			// the hand's bowl, the earth heaped round it, then SB_BAND more swept off (SB_BOWL[1] * SB_SC * SB_RIM + SB_BAND)
			case "skybreak" -> new Entry(ORBIT, "140 wide, 20 deep", 123.96f, F);
			// the last, biggest blast: 71 a size times CP_BIG
			case "carpetbomb" -> new Entry(BOMBS, "13 craters in a row", 110.05f, P, F);
			// the breach fells the trees out to 120
			case "worldeater" -> new Entry(EARTH, "holes to bedrock, a trench 50 wide", 120f, S, P, F);
			case "convergence" -> new Entry(BEAMS, "168 wide, 42 deep", 190f, P, F); // CV_FLAT
			// nothing flattened: the land is moved, not blown away
			case "earthquake" -> new Entry(EARTH, "a cliff 54 high", 0f, M, P);
			case "sixstars" -> new Entry(ORBIT, "a star 340 wide, 40 deep", 225f, P, F); // SS_FLAT
			// the trees felled lying out to BD_FELL past the crater's edge
			case "colossi" -> new Entry(EARTH, "317 wide, 62 deep", 240.4f, F);
			// the port's own (Horizon 0.5.19 has no Unloading): the land's chunks deleted to bedrock within UL_RC (11) chunks of
			// the last, its rim ragged by UL_RAG; the last chunk stands in the hole. Carried by the void (KNOCKBACK), no flashing
			case "unloading" -> new Entry(EARTH, "350 wide, to bedrock", 176f, C);
			// the port's own too, but Horizon's branch `orrery` has it (catalog.rs, not in Horizon 0.5.19's dump): the land within OR_R (84) torn up
			// and flown, landing as a crown out to about 125 (the islands' rest); the player is moved by the island under them
			case "orrery" -> new Entry(ORBIT, "a crown 250 wide", 125f, M);
			case "naughtylist" -> new Entry(BOMBS, "200 wide, 40 deep", 230f, P, F); // NlClock.FLAT
			default -> {
				Laser l = Laser.byKey(key);
				yield new Entry(EARTH, "?", l == null ? 0f : 2f * l.bowlR());
			}
		};
	}

	private static List<List<Integer>> members;

	/** The lasers of a class, as indices into {@link #lasers}, in its order. */
	public static List<Integer> members(int cls) {
		if (members == null || membersFor != lasers().size()) {
			List<List<Integer>> all = new ArrayList<>();
			for (int c = 0; c < CLASSES.length; c++) {
				List<Integer> m = new ArrayList<>();
				for (int i = 0; i < lasers().size(); i++) {
					if (entry(lasers().get(i).key()).cls() == c && !hidden.contains(lasers().get(i).key())) {
						m.add(i);
					}
				}
				all.add(List.copyOf(m));
			}
			members = all;
			membersFor = lasers().size();
		}
		return cls >= 0 && cls < members.size() ? members.get(cls) : List.of();
	}

	private static int membersFor = -1;

	// ---- the far terrain ----
	// The game draws the world's own blocks out to the render distance, and past it only with a far-terrain mod (Horizon: LOD
	// Distance; here Distant Horizons). The wheel says so, in one line on its plate, of a laser whose strike the player's
	// settings won't show: NEEDED of one drawn on the far terrain itself, RECOMMENDED of one that lies or is seen further off
	// than the render distance draws. Nothing is said while the settings show it.

	/** How far the player's settings draw the world, in chunks: the render distance, and the far terrain's, 0 when there is none. */
	public record View(int render, int far) {
		float near() {
			return render * 16f;
		}

		float farBlocks() {
			return far * 16f;
		}
	}

	/** What the wheel says of a laser the player's view settings fall short of. */
	public enum Far {
		NEEDED, RECOMMENDED;

		public String label() {
			return FAR_WORDS[ordinal()];
		}
	}

	/** Horizon's words for the two: its far terrain is the game's own LOD Distance setting. */
	public static final String[] HORIZON_FAR_WORDS = {"NEEDS LOD DISTANCE ON", "LOD DISTANCE OR A HIGHER RENDER DISTANCE RECOMMENDED"};
	/** The port's: the far terrain here is a mod's, Distant Horizons (the one the strike passes see and the world warp moves). */
	public static String[] FAR_WORDS = {"NEEDS DISTANT HORIZONS", "DISTANT HORIZONS OR A HIGHER RENDER DISTANCE RECOMMENDED"};

	/** The longest thing said (the plate keeps room for it). */
	public static final Far FAR_LONGEST = Far.RECOMMENDED;

	/** The lasers drawn on the far terrain itself, which no render distance stands in for: the Fold (its bending land is mostly the far terrain's). */
	public static final List<String> NEEDS_FAR = List.of("fold");

	/** How far past what a strike flattens the player stands to be clear of it, blocks. */
	private static final float STAND_CLEAR = 60f;

	/**
	 * How far from its target a strike marks the land or lies, blocks: the furthest thing of its footprint (its reach, its
	 * rim, its wreck, panes, arches, faults, statues). A key the table does not know gets what it flattens.
	 */
	public static float marks(String key) {
		return switch (key) {
			case "plasmalegacy" -> 46f;
			case "plasma" -> 100f; // (its crater is where the firer took it, up to 60 off: this for one near the target)
			case "godly" -> 44f;
			case "blackhole" -> 52f;
			case "meteor" -> 250f;
			case "mothership" -> 100f;
			case "downfall" -> 1065f;
			case "planetkiller" -> 391f;
			case "crystalbloom" -> 235f;
			case "sinkhole" -> 125f;
			case "payload" -> 109f;
			case "nuke" -> 480f;
			case "rod" -> 250f;
			case "supercell" -> 120f;
			case "hurricane" -> 175f;
			case "tsunami" -> 575f;
			case "fold" -> 404f;
			case "supervolcano" -> 1050f;
			case "skybreak" -> 333f;
			case "carpetbomb" -> 315f;
			case "worldeater" -> 421f;
			case "convergence" -> 250f;
			case "earthquake" -> 261f;
			case "sixstars" -> 268f;
			case "colossi" -> 419f;
			case "unloading" -> 193.7f; // the hole's furthest corner (catalog.rs's; footprints.txt's hole, the chunks of UlGeo.ulReal(7), reaches 193.66)
			case "orrery" -> 125f; // catalog.rs's: the crown the islands land in
			case "naughtylist" -> 300f; // NlClock.FELL
			default -> entry(key).flattens();
		};
	}

	/**
	 * How far the world must be drawn for a laser's strike to show whole, blocks: as far as the strike lies from its target
	 * (`marks`), or as far off as the player stands to be clear of it, or as far as it is seen from (the Hurricane's storm,
	 * some 3,500 across over land it strips only out to 175: 1000), whichever is furthest; never past the laser's range.
	 */
	public static float sight(String key) {
		float seen = key.equals("hurricane") ? 1000f : 0f;
		float most = Math.max(Math.max(marks(key), entry(key).flattens() + STAND_CLEAR), seen);
		Laser l = Laser.byKey(key);
		return l == null ? most : Math.min(most, l.range());
	}

	/**
	 * What the wheel says of laser `i` with the world drawn as `view` has it, if the settings fall short of it (null: nothing):
	 * NEEDED, for a laser of NEEDS_FAR, with the far terrain off or shorter than its `sight`; RECOMMENDED, for any other whose
	 * `sight` is past the render distance, with the far terrain off or shorter than it.
	 */
	public static Far farNote(int i, View view) {
		if (i < 0 || i >= lasers().size() || view == null) {
			return null;
		}
		String key = lasers().get(i).key();
		float sight = sight(key);
		if (view.farBlocks() >= sight) {
			return null;
		}
		if (NEEDS_FAR.contains(key)) {
			return Far.NEEDED;
		}
		return sight > view.near() ? Far.RECOMMENDED : null;
	}

	/** Whether the settings fall short of any laser (the plate then keeps a line's room, whichever laser it shows). */
	public static boolean anyFarNote(View view) {
		for (int i = 0; i < lasers().size(); i++) {
			if (farNote(i, view) != null) {
				return true;
			}
		}
		return false;
	}
}
