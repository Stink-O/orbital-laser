package dev.orbital.orrery;

import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * The land under the islands (orrery.rs's {@code Land}, {@code Col}, {@code eroded}, {@code split_depth}, {@code turn_of}, {@code disc_columns}):
 * the columns read round the target with their block states, cut into islands and cracks as the fracture runs, the islands' blocks kept
 * to be laid down where they land ({@link OrLandSwap#stamp}), and what the landing simulation (A3's, {@link OrSim}) reads and changes
 * of it. All server side; what the clients need of it travels as {@code OrFacts}. One {@link Land} a strike, made by {@code OrPlan}.
 *
 * <p>The numbers here are f32 and the casts are Rust's (saturating, rounding half away from zero), so that the cuts and the blocks they
 * make are the Rust's to the block: {@code tools/parity/compare.py orrery --java}.
 *
 * <p><b>Owner: package A</b> (A2: the plan's land stages; A3 takes the simulation's side of {@link Land} and {@link Contacts}).
 */
public final class OrLand {
	private OrLand() {}

	/** How far from the origin the strike keeps chunks loaded ({@code LOAD_R}). */
	static final int LOAD_R = OrGeo.LOAD_R;
	/** How far under each column's top the land is read ({@code READ_BELOW}). */
	static final int READ_BELOW = 44;
	/** The most blocks one read may hold ({@code columns::MAX_BLOCKS}, the fork's limit); the Java world's reads have no such limit but the plan asks the same sizes. */
	static final int MAX_BLOCKS = 1 << 20;
	/** The cracks go into the world in this many turns after the first, spread from {@code OrCracks.CUT_FROM} to {@code CUT_TO}, as many at a stage. */
	static final int CUT_TURNS = 14, TURNS_A_STAGE = 3;
	static final float TURN = (OrCracks.CUT_TO - OrCracks.CUT_FROM) / (float) CUT_TURNS;
	/** A column whose turn is not worked out yet. */
	static final int NOT_YET = 255;

	/** A flag one stage sets and another reads (the Rust's {@code Rc<Cell<bool>>}). */
	static final class Flag {
		boolean on;
	}

	/** Block names read from the world, as small numbers; 0 is air ({@code NAMES}, {@code id_of}, {@code name_of}). One a strike. */
	static final class Names {
		private final List<String> names = new ArrayList<>();
		private final HashMap<String, Integer> ids = new HashMap<>();

		/** A block's number (0 is air: {@code air}, {@code cave_air} and {@code void_air}). */
		int idOf(String name) {
			if (name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air")) {
				return 0;
			}
			Integer id = ids.get(name);
			if (id == null) {
				names.add(name);
				id = names.size();
				ids.put(name, id);
			}
			return id;
		}

		String nameOf(int id) {
			return names.get(id - 1);
		}

		/** How many names are numbered so far (ids 1 to this). */
		int size() {
			return names.size();
		}
	}

	/**
	 * A column of the disc as the cells cut it: from the origin, whether it is a crack's, the top of the gap under its island (one over it
	 * the island begins), in which turn it is cut ({@link #NOT_YET}: not worked out), and how much further down than the gap a crack's is
	 * split open.
	 */
	static final class Col {
		final short x, z;
		final boolean crack;
		final short bc;
		final float edge;
		final int turn;
		final int split;

		Col(short x, short z, boolean crack, short bc, float edge, int turn, int split) {
			this.x = x;
			this.z = z;
			this.crack = crack;
			this.bc = bc;
			this.edge = edge;
			this.turn = turn;
			this.split = split;
		}

		/** The first air over what is left of it (from the origin). */
		int floor() {
			return bc - 3 - split;
		}
	}

	/** One column of the land read: the island it is of, the first block's y over the origin's, and the blocks from there up (as {@link Names} numbers). */
	static final class LCol {
		final int island;
		final int start;
		final short[] blocks;

		LCol(int island, int start, short[] blocks) {
			this.island = island;
			this.start = start;
			this.blocks = blocks;
		}
	}

	/** The land read for the islands: each column of the disc's, from its island's bottom up. */
	static final class Land {
		/** (x, z) from the origin ({@link RustMath#key}) to its column. */
		final HashMap<Long, LCol> cols = new HashMap<>();
		/** Water standing on an island near its edge (island, the top block of it), for what pours off. */
		final List<OrDebris.Water> water = new ArrayList<>();
		/** Reads not yet taken in, and whether the disc's columns have all been cut. */
		int pending;
		boolean cut;
		/** Columns the islands ploughed out, and down to where (y from the origin; the Rust's i16): what the swap lays there goes in at their bottom, not over the air left. */
		final HashMap<Long, Short> ploughed = new HashMap<>();
		final Names names = new Names();

		LCol col(int x, int z) {
			return cols.get(RustMath.key(x, z));
		}

		/** Where column (x, z) was ploughed down to, or null. */
		Short ploughedAt(int x, int z) {
			return ploughed.get(RustMath.key(x, z));
		}
	}

	/**
	 * What the plan hands the landing simulation ({@code Contacts}): the strike's islands, the land read, the columns cut, the rubble so far
	 * (the sim appends to it and has it sent), the flag it sets when its walk is done (the stamps wait for it), where the firer stood, the
	 * lowest and highest the world may be changed at, and where the facts go out ({@code out}).
	 */
	static final class Contacts {
		final OrGeo geo;
		final Land land;
		final List<Col> cuts;
		final OrFloats rubble;
		final Flag done;
		final double[] me;
		final int floor, sky;
		final OrSend out;

		Contacts(OrGeo geo, Land land, List<Col> cuts, OrFloats rubble, Flag done, double[] me, int floor, int sky, OrSend out) {
			this.geo = geo;
			this.land = land;
			this.cuts = cuts;
			this.rubble = rubble;
			this.done = done;
			this.me = me;
			this.floor = floor;
			this.sky = sky;
			this.out = out;
		}
	}

	/**
	 * Whether the block at (x, y, z) (from the origin) is knocked out of an island's wall {@code edge} from its boundary: so the cliffs are
	 * ledged and pocked, not drawn down in straight lines.
	 */
	static boolean eroded(OrGeo g, int x, int y, int z, float edge) {
		if (edge >= 5.0f) {
			return false;
		}
		float fx = (float) x, fy = (float) y, fz = (float) z;
		float n = OrGeo.vn(g.seed, fx * 0.38f + fy * 0.29f, fz * 0.38f - fy * 0.23f, 60) * 0.65f
				+ OrGeo.vn(g.seed, fx * 0.9f - fy * 0.5f, fz * 0.9f + fy * 0.55f, 61) * 0.35f;
		return n > 0.56f + (edge - OrGeo.OR_CRACK) * 0.09f;
	}

	/**
	 * How far a crack's column {@code edge} from the bound is split down below the gap's own depth: deepest along its middle, here a good
	 * way and there hardly, so it is a ragged fissure and no ridge is left standing between two grooves.
	 */
	static int splitDepth(OrGeo g, int x, int z, float edge) {
		float fx = (float) x, fz = (float) z;
		float middle = Math.max(1.0f - edge / 1.9f, 0.0f);
		float deep = middle * (2.0f + 7.0f * OrGeo.vn(g.seed, fx / 5.5f, fz / 5.5f, 91)) + (OrGeo.vn(g.seed, fx / 1.8f, fz / 1.8f, 92) - 0.5f) * 3.0f;
		return (int) RustMath.clampF(RustMath.roundF(deep), 0.0f, 8.0f);
	}

	/** The turn column (x, z) is cut in, once the fracture is worked out ({@code turn_of}: {@code as u8} saturates, then {@code min(CUT_TURNS)}). */
	static int turnOf(OrGeo g, int x, int z) {
		if (g.cracks == null) {
			return NOT_YET;
		}
		float turn = (g.cracks.cutAt(x, z) - OrCracks.CUT_FROM) / TURN;
		int u8 = !(turn > 0.0f) ? 0 : turn >= 255.0f ? 255 : (int) turn;
		return Math.min(u8, CUT_TURNS);
	}

	/** The disc's columns (and the rim round it), from the origin, row by row ({@code disc_columns}): {x, z}. */
	static List<int[]> discColumns() {
		int r = (int) (OrGeo.OR_R + 10.0f);
		List<int[]> out = new ArrayList<>(28_000);
		for (int z = -r; z <= r; z++) {
			for (int x = -r; x <= r; x++) {
				if (x * x + z * z <= r * r) {
					out.add(new int[] {x, z});
				}
			}
		}
		return out;
	}
}
