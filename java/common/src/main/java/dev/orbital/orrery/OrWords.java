package dev.orbital.orrery;

/**
 * Every word offset of the Orrery's table: where the pass's words lie in `mod_data`, and where the server's facts lie in the table
 * the strike's viewers are sent. <b>Frozen</b> (the stage 0 interface of the port; the map is {@code package-info}). One file, so Java
 * and the shader cannot disagree: {@code OrWordsTest} reads the generated pass ({@code shaders/post/orrery.fsh}, made by
 * {@code tools/build_shader.py orrery} from Horizon's {@code mod/shaders/orrery.wgsl}) and fails when a constant here is not the
 * shader's {@code OP_*}, or when a layout number the shader writes as a bare literal ({@code op_f(148)}...) is not found there.
 * Change a layout in the shader first, regenerate it, then change the constant here.
 *
 * <h2>The pass's words: {@code [0, PASS_LEN)}</h2>
 * Written by the client every frame ({@code OrGeo.passWords(t)}: Horizon's {@code pass_data}, word for word; package D's
 * {@code OrClient.table} puts them in the table), read by the pass. A word is an f32's bits unless it says int. The rows:
 * <pre>
 *   word           what                                                                       shader name
 *   0              islands (18.0)                                                              OP_N, op_f(0)
 *   1              the wound sky's start: the real sun's angle as it fired (radians)           op_f(1)
 *   2              terrain on (1.0, 0.0)                                                       op_f(2)
 *   3              the rider's island (-1.0: none)                                             op_f(3)
 *   4 + 8i         island i: its middle now (x, y, z), its radius, its up (x, y, z), when it strikes
 *   148 + 4i       island i: where it lands (x, y - SIT, z), when                              op_f(148 + 4 * i)
 *   220 + 2i       island i: its seed point (x, z)                                             op_f(220 + 2 * i)
 *   256            the clockwork's blows live now (count, at most 40), then 5 floats each     op_f(256)
 *                  from 257: when, x, y, z, kind
 *   457, 458       the moon's phase (0 full, of eight); 1.0 wind the sky, -1.0 leave it        op_f(457), op_f(458)
 *   460            the 12 places grinding now: 4 floats each (where, how hard)
 *   508            the heaves' dust (count, at most 64), then 5 floats each from 509           OP_PUFF_AT
 *                  (when, x, y, z, size)
 *   832            the cracks' splits (count, at most 128), then 8 floats each from 833        OP_SEG_AT
 *                  (the two ends, when each opens, how wide at each); not given from 6.2 s
 *   1857           each island's depth (its base), 18 floats                                   OP_BASE_AT
 *   1880           when the fracture reaches each column, four bytes a word, 95 x 95 columns   OP_MAP_AT .. OP_MAP_END (4137)
 *   4144           each island's shadow pose: 12 floats (its turn, where its pivot lay, ...)   OP_SH_POSE
 *   4360           the islands' shadow map: one word a grid point, 95 x 95                     OP_SH_AT .. OP_SH_END (13385)
 *   13392          the machine's solids: header (rods, wheels), 40 rods of 8, 4 wheels of 16   OP_MC_AT, OP_MC_WHEELS_AT .. OP_MC_END (13780)
 * </pre>
 * The pass guards its parts by the table's length ({@code arrayLength(&mod_data)}, here the length word of the texture's last row):
 * <b>what the pass is handed must be exactly {@code passWords(t)}, length included</b> (the length rules the Rust's {@code pass_data}
 * has: it ends at {@code SH_POSE_AT} until the shade is baked, and the cracks' words stop at 6.2 s). The facts below lie past it, so a
 * client that keeps them in the same table array must cut the array to the pass's length before the pass draws (package D).
 *
 * <h2>The facts: {@code FACTS_AT} and on</h2>
 * What only the server can work out (the land read, the landing simulation, the cracks' walk, the shadow map, the rubble): the
 * server sends them as words of the strike's table ({@code Plan.Words} at {@code FACTS_AT + part's offset}), and the client builds
 * {@code OrGeo} from them ({@code OrFacts}: the parts, their encoding, their checks). Offsets here are relative to the facts' block;
 * a transport that is not the table (a packet of the port's own) uses the same block from 0. Each part is
 * {@code [payload length | payload | stamp]}, the stamp a checksum of the payload ({@code OrFacts.stamp}); a part is present when its
 * length word is not 0 and its stamp matches, so one written in several packets is never read half done, and one sent again (the
 * knocks and the contacts grow as the landing simulation walks) is read again when its stamp changes.
 */
public final class OrWords {
	private OrWords() {}

	// ---- the pass's words ------------------------------------------------------------------------------------------------

	/** The islands (OP_N): 0 the middle one, 1 to 6 the inner ring, 7 to 17 the outer. */
	public static final int ISLANDS = 18;
	/** The pass's words in all ({@code OP_MC_END}); the table the pass reads is never longer than this once the machine is in. */
	public static final int PASS_LEN = 13_780;
	/**
	 * Reserved and unused: a word the client could write with the pass's length for a build step that made the pass's
	 * {@code arrayLength(&mod_data)} read it. Not taken (package-info, "Two traps in it"): the length is told to the table's texture instead
	 * ({@code OrTable}, {@code Look.Table.length}). Past the pass's words, so the pass's own reads never see it.
	 */
	public static final int LEN_AT = 13_781;

	public static final int N_AT = 0, SKY_ANGLE_AT = 1, TERRAIN_AT = 2, RIDER_AT = 3;
	/** Island i's eight words: its middle now (x, y, z), its radius, its up (x, y, z), when it strikes. */
	public static final int ISLAND_AT = 4, ISLAND = 8;
	/** Island i's four words: where it lands (x, y - SIT, z), and when. */
	public static final int LAND_AT = 148, LAND = 4;
	/** Island i's two words: its seed point (x, z). */
	public static final int SEED_AT = 220, SEED = 2;
	/** The clockwork's blows: the count at {@code EVENT_AT}, then {@code EVENT} words each (when, x, y, z, kind) from the next word; the pass takes 40. */
	public static final int EVENT_AT = 256, EVENT = 5, EVENTS_MAX = 40;
	/** The moon's phase and the wind flag, and the one word between that is 0. */
	public static final int MOON_AT = 457, WIND_AT = 458;
	/** The places the clockwork grinds now (where, how hard), {@code SPARK} words each, at most 12. */
	public static final int SPARK_AT = 460, SPARK = 4, SPARKS_MAX = 12;
	/** The heaves' dust: count, then {@code PUFF} words each (when, x, y, z, size). */
	public static final int PUFF_AT = 508, PUFF = 5, PUFFS_MAX = 64;
	/** The cracks' splits: count, then {@code SEG} words each (x0, z0, x1, z1, when each end opens, how wide at each). */
	public static final int SEG_AT = 832, SEG = 8, SEGS_MAX = 128;
	/** Each island's depth. */
	public static final int BASE_AT = 1857;
	/** The cracks' map: when the fracture reaches each of {@code MAP_SIDE} x {@code MAP_SIDE} columns (every second one, from -MAP_HALF), a byte each. */
	public static final int MAP_AT = 1880, MAP_SIDE = 95, MAP_HALF = 94, MAP_GAP = 2;
	/** The words the cracks' map takes ({@code ceil(95 * 95 / 4)}), and where it ends. */
	public static final int MAP_WORDS = 2257, MAP_END = 4137;
	/** The islands' shadows: each island's pose ({@code SH_POSE} floats) and the map of their shapes (one word a grid point). */
	public static final int SH_POSE_AT = 4144, SH_POSE = 12, SH_AT = 4360, SH_CELLS = MAP_SIDE * MAP_SIDE, SH_END = 13_385;
	/** The machine's solids ({@code or_machine::SOLIDS_AT}): [0] rods, [1] wheels (counts), then 40 rods of 8 floats, then 4 wheels of 16. */
	public static final int MC_AT = 13_392, MC_ROD = 8, MC_RODS = 40, MC_WHEEL = 16, MC_WHEELS = 4;
	public static final int MC_RODS_AT = MC_AT + 4, MC_WHEELS_AT = 13_716, MC_END = 13_780;
	/** The solids' words in all ({@code or_machine::SOLIDS_LEN}). */
	public static final int MC_LEN = 4 + MC_RODS * MC_ROD + MC_WHEELS * MC_WHEEL;

	// ---- the server's facts (OrFacts) ------------------------------------------------------------------------------------

	/** Where the facts' block starts in the table (a row of its own: the pass's words end in row 3 of the 4,096-word rows). */
	public static final int FACTS_AT = 16_384;
	/** The block's header: [0] {@code MAGIC}, [1] {@code VERSION}, the rest 0. The first thing the server sends. */
	public static final int HEADER = 0, HEADER_LEN = 16;
	/** The facts' magic ("ORRY") and version: a client that finds another does not read them. */
	public static final int MAGIC = 0x4F52_5259, VERSION = 1;
	/** Each part's offset in the block and the words it may take at most (its length word, payload and stamp). */
	public static final int F_LAND = 16, CAP_LAND = 208;
	public static final int F_GEARS = F_LAND + CAP_LAND, CAP_GEARS = 16;
	public static final int F_KNOCKS = F_GEARS + CAP_GEARS, CAP_KNOCKS = 4_352;
	public static final int F_CONTACTS = F_KNOCKS + CAP_KNOCKS, CAP_CONTACTS = 2_576;
	public static final int F_CRACKS = F_CONTACTS + CAP_CONTACTS, CAP_CRACKS = 3_616;
	public static final int F_SHADE = F_CRACKS + CAP_CRACKS, CAP_SHADE = 9_088;
	/** The end of the facts' block before the rubble. */
	public static final int F_END = F_SHADE + CAP_SHADE;
	/** The rubble: {@code RUBBLE_BATCHES} batches, each its own part of at most {@code BATCH_PIECES} pieces, from this offset, {@code CAP_RUBBLE} words apart. */
	public static final int F_RUBBLE = 49_152, RUBBLE_BATCHES = 16, BATCH_PIECES = 4_096, CAP_RUBBLE = 57_360;
	/** The most pieces of rubble the engine draws ({@code RUBBLE_BATCHES * BATCH_PIECES}: the fork's 65,536). */
	public static final int RUBBLE_MAX = RUBBLE_BATCHES * BATCH_PIECES;
	/** The block's words in all, rubble included. */
	public static final int FACTS_LEN = F_RUBBLE + RUBBLE_BATCHES * CAP_RUBBLE;

	/** The most knocks one island takes, and in all (they are worked out one a 0.9 s at most, over the 35 s from the lift). */
	public static final int KNOCKS_PER_ISLAND = 40, KNOCKS_MAX = ISLANDS * KNOCKS_PER_ISLAND, KNOCK = 6;
	/** The most blows on the land the landing simulation tells of (one every 0.2 s at most over 38 s is 190), and floats each. */
	public static final int CONTACTS_MAX = 512, CONTACT = 5;

	/** Where batch {@code k} of the rubble lies in the facts' block. */
	public static int rubbleAt(int k) {
		if (k < 0 || k >= RUBBLE_BATCHES) {
			throw new IllegalArgumentException("rubble batch " + k);
		}
		return F_RUBBLE + k * CAP_RUBBLE;
	}
}
