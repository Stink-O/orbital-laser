package dev.orbital.orrery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The facts: what the server works out from the real land that the client's {@link OrGeo} cannot, and how they travel. <b>Frozen</b>
 * (the stage 0 interface; the map and the dataflow are {@code package-info}).
 *
 * <p>The client builds its islands from what the strike's announcement carries ({@code OrGeo.of(block, me, seed, terrain)}: the
 * seed points, when each lifts and falls, how each heaves: closed forms of those). Everything that came from reading the land or
 * from a walk over it comes in the parts below, and the client <i>never works any of it out again</i>: it only evaluates closed
 * forms ({@code pose}, {@code cell}, the machine's poses...) over the facts it was sent. So the server and every client agree to the
 * bit whatever their JVMs' maths, and a client that joins late is told the same.
 *
 * <p>Each part is a record of plain arrays and a codec to words ({@link Part#encode}, {@link #decode}) in the layout of
 * {@link OrWords} (the parts' offsets and capacities, the stamp). The producer is package A's plan: as each stage finishes it takes
 * the part from its geo ({@code OrGeo.part(kind)}), and gives it to the viewers ({@code Plan.Words(FACTS_AT + part.at(), part.encode())});
 * the consumer is package D's {@code OrClient}: it reads each part again when its stamp changes and hands it to {@code OrGeo.apply}.
 * Which stage sends which part, and the moment it is needed by:
 * <pre>
 *   LAND      0.15 s on (the surveys' answers): the islands' depths, where each lands and how it lies, where it rests
 *   GEARS     once the great gears' ground is read (or_machine's gear_seats): where each lodges
 *   KNOCKS    as the landing simulation walks (from about 1.5 s, done by about 12 s), each time it has more; island i's
 *             knocks from 9 s on matter to the picture
 *   CONTACTS  the same walk's blows on the land (kind {@code OrGeo.OR_CONTACT})
 *   CRACKS    0.0 s on (worked out in two stages): the fracture's splits and map, and the dust the heaves knock out of it
 *   SHADE     about 1.5 s (baked in three stages once the land is read): the islands' shadow map and each island's reach
 *   RUBBLE    batches, as the rubble grows (6, 12, 20, 27.5, 32 s of the simulation, and the last): appended, never changed
 * </pre>
 * A part that has not come is {@code null} in the geo and the picture does without it as the Rust's does before its stage ran (no
 * shade: the pass's table ends at the shadow poses).
 */
public final class OrFacts {
	private OrFacts() {}

	/** The parts, in the order they are listed; {@code RUBBLE} has {@code OrWords.RUBBLE_BATCHES} places, the others one. */
	public enum Kind {
		LAND(OrWords.F_LAND, OrWords.CAP_LAND),
		GEARS(OrWords.F_GEARS, OrWords.CAP_GEARS),
		KNOCKS(OrWords.F_KNOCKS, OrWords.CAP_KNOCKS),
		CONTACTS(OrWords.F_CONTACTS, OrWords.CAP_CONTACTS),
		CRACKS(OrWords.F_CRACKS, OrWords.CAP_CRACKS),
		SHADE(OrWords.F_SHADE, OrWords.CAP_SHADE),
		RUBBLE(OrWords.F_RUBBLE, OrWords.CAP_RUBBLE);

		/** Where it lies in the facts' block, and the words it may take at most (a rubble batch's; batch k at {@code OrWords.rubbleAt(k)}). */
		public final int at, cap;

		Kind(int at, int cap) {
			this.at = at;
			this.cap = cap;
		}
	}

	/** One part, as the server has it and the client is sent it. */
	public sealed interface Part permits Land, Gears, Knocks, Contacts, Cracks, Shade, Rubble {
		Kind kind();

		/** Where its words lie in the facts' block ({@code OrWords.FACTS_AT} + this in the table). */
		default int at() {
			return kind().at;
		}

		/** Its payload (without the length word and the stamp). */
		int[] payload();

		/** The whole part as words: [payload length, payload, stamp]. */
		default int[] encode() {
			int[] p = payload();
			if (p.length + 2 > kind().cap) {
				throw new IllegalStateException(kind() + ": " + (p.length + 2) + " words, room for " + kind().cap);
			}
			int[] w = new int[p.length + 2];
			w[0] = p.length;
			System.arraycopy(p, 0, w, 1, p.length);
			w[p.length + 1] = stamp(p, 0, p.length);
			return w;
		}
	}

	// ---- the parts ---------------------------------------------------------------------------------------------------------

	/**
	 * LAND (OrGeo.landings and the survey): each island's depth {@code base[18]}, where each strikes the land {@code land[18 * 3]},
	 * how it lies there {@code landQ[18 * 4]} (a quaternion x, y, z, w) and where it comes to rest {@code rest[18 * 3]} (all from
	 * the origin, as {@code OrGeo}'s fields).
	 */
	public record Land(float[] base, float[] land, float[] landQ, float[] rest) implements Part {
		public Kind kind() {
			return Kind.LAND;
		}

		public int[] payload() {
			return join(floats(base), floats(land), floats(landQ), floats(rest));
		}
	}

	/** GEARS (OrGeo.gearGround): for each of the 4 great gears, whether its ground is known, that ground over the origin's and the radii it hides: {@code [present, ground, hidden]} each. */
	public record Gears(float[] gears) implements Part {
		public Kind kind() {
			return Kind.GEARS;
		}

		public int[] payload() {
			return floats(gears);
		}
	}

	/**
	 * KNOCKS (the landing simulation's, {@code OrGeo.Knock}): {@code counts[18]} and then each island's knocks in order,
	 * {@code OrWords.KNOCK} floats each (when, up, axis x, y, z, tilt): {@code data} holds the sum of the counts times 6 floats.
	 */
	public record Knocks(int[] counts, float[] data) implements Part {
		public Kind kind() {
			return Kind.KNOCKS;
		}

		public int[] payload() {
			return join(counts, floats(data));
		}
	}

	/** CONTACTS (the same walk's blows on the land, {@code OrGeo.OR_CONTACT} kind): {@code OrWords.CONTACT} floats each (when, x, y, z, kind), sorted by when. */
	public record Contacts(float[] blows) implements Part {
		public Kind kind() {
			return Kind.CONTACTS;
		}

		public int[] payload() {
			return join(new int[] {blows.length / OrWords.CONTACT}, floats(blows));
		}
	}

	/**
	 * CRACKS (or_cracks.rs's {@code Cracks}, what the pass reads of it, and {@code OrGeo.set_cracks}'s dust): {@code segs}, {@code SEG}
	 * floats each (at most 128); {@code map}, the words the pass reads of when the fracture reaches each column ({@code OrWords.MAP_WORDS});
	 * {@code puffs}, {@code PUFF} floats each (island, when, x, z, size: at most 64, as the pass reads them newest first).
	 */
	public record Cracks(float[] segs, int[] map, float[] puffs) implements Part {
		public Kind kind() {
			return Kind.CRACKS;
		}

		public int[] payload() {
			return join(new int[] {segs.length / OrWords.SEG}, floats(segs), map, new int[] {puffs.length / 5}, floats(puffs));
		}
	}

	/**
	 * SHADE (or_shadow.rs's {@code Shade}): per island how far its cells reach from its pivot, its lowest and highest point
	 * ({@code reach[18 * 3]}), and the map of the islands' shapes, one packed word a grid point ({@code map[SH_CELLS]}; the word's
	 * bits: {@code OrShadow.unpack}).
	 */
	public record Shade(float[] reach, int[] map) implements Part {
		public Kind kind() {
			return Kind.SHADE;
		}

		public int[] payload() {
			return join(floats(reach), map);
		}
	}

	/**
	 * RUBBLE (or_debris.rs: the pieces, the fork's {@code set-debris} floats, {@code OrRender.Piece.STRIDE} each): batch {@code batch}
	 * of at most {@code OrWords.BATCH_PIECES}. The server's set is the pieces in the order they were made, cut into batches of
	 * 4,096 ({@link #split}); batch k is always the same pieces (a batch still filling is sent again, whole), so a client puts the
	 * batches it has one after another and draws what it has.
	 */
	public record Rubble(int batch, float[] pieces) implements Part {
		public Kind kind() {
			return Kind.RUBBLE;
		}

		@Override
		public int at() {
			return OrWords.rubbleAt(batch);
		}

		public int[] payload() {
			return join(new int[] {pieces.length / OrRender.Piece.STRIDE}, floats(pieces));
		}
	}

	/** The rubble cut into its batches (the last may be partial). */
	public static List<Rubble> split(float[] pieces) {
		List<Rubble> out = new ArrayList<>();
		int per = OrWords.BATCH_PIECES * OrRender.Piece.STRIDE;
		for (int k = 0, at = 0; at < pieces.length; k++, at += per) {
			out.add(new Rubble(k, Arrays.copyOfRange(pieces, at, Math.min(pieces.length, at + per))));
		}
		return out;
	}

	/** All the pieces the batches hold, one after another in the order given (the client gives the batches it has, up to the first missing). */
	public static float[] pieces(List<Rubble> batches) {
		int n = 0;
		for (Rubble r : batches) {
			n += r.pieces().length;
		}
		float[] out = new float[n];
		int at = 0;
		for (Rubble r : batches) {
			System.arraycopy(r.pieces(), 0, out, at, r.pieces().length);
			at += r.pieces().length;
		}
		return out;
	}

	// ---- the words ---------------------------------------------------------------------------------------------------------

	/** The block's header: {@code MAGIC}, {@code VERSION}, then zeros ({@code OrWords.HEADER_LEN}); the first words the server sends. */
	public static int[] header() {
		int[] h = new int[OrWords.HEADER_LEN];
		h[0] = OrWords.MAGIC;
		h[1] = OrWords.VERSION;
		return h;
	}

	/** Whether the block that starts at {@code at} in {@code words} begins with this build's header. */
	public static boolean headerOk(int[] words, int at) {
		return words != null && at >= 0 && at + 2 <= words.length && words[at] == OrWords.MAGIC && words[at + 1] == OrWords.VERSION;
	}

	/** The stamp of {@code payload[from, from + len)}: FNV-1a over the words, xor the magic. */
	public static int stamp(int[] payload, int from, int len) {
		int h = 0x811C9DC5;
		for (int i = from; i < from + len; i++) {
			h = (h ^ payload[i]) * 16_777_619;
		}
		return h ^ OrWords.MAGIC;
	}

	/**
	 * The part of {@code kind} (batch {@code index} for the rubble) in the facts' block that starts at {@code base} in {@code words},
	 * or null when it has not come (its length word 0, a length it cannot have, its stamp not the payload's: not all of it in yet).
	 */
	public static Part decode(int[] words, int base, Kind kind, int index) {
		int at = base + (kind == Kind.RUBBLE ? OrWords.rubbleAt(index) : kind.at);
		if (words == null || at < 0 || at >= words.length) {
			return null;
		}
		int len = words[at];
		if (len <= 0 || len + 2 > kind.cap || at + len + 2 > words.length || words[at + 1 + len] != stamp(words, at + 1, len)) {
			return null;
		}
		Cursor c = new Cursor(words, at + 1);
		return switch (kind) {
			case LAND -> len == 198 ? new Land(c.floats(18), c.floats(54), c.floats(72), c.floats(54)) : null;
			case GEARS -> len == 12 ? new Gears(c.floats(12)) : null;
			case KNOCKS -> {
				int[] counts = c.ints(OrWords.ISLANDS);
				int n = 0;
				for (int k : counts) {
					n += k;
				}
				yield n >= 0 && n <= OrWords.KNOCKS_MAX && len == OrWords.ISLANDS + n * OrWords.KNOCK ? new Knocks(counts, c.floats(n * OrWords.KNOCK)) : null;
			}
			case CONTACTS -> {
				int n = c.ints(1)[0];
				yield n >= 0 && n <= OrWords.CONTACTS_MAX && len == 1 + n * OrWords.CONTACT ? new Contacts(c.floats(n * OrWords.CONTACT)) : null;
			}
			case CRACKS -> {
				int ns = c.ints(1)[0];
				if (ns < 0 || ns > OrWords.SEGS_MAX || len < 1 + ns * OrWords.SEG + OrWords.MAP_WORDS + 1) {
					yield null;
				}
				float[] segs = c.floats(ns * OrWords.SEG);
				int[] map = c.ints(OrWords.MAP_WORDS);
				int np = c.ints(1)[0];
				yield np >= 0 && np <= OrWords.PUFFS_MAX && len == 1 + ns * OrWords.SEG + OrWords.MAP_WORDS + 1 + np * OrWords.PUFF ? new Cracks(segs, map, c.floats(np * OrWords.PUFF)) : null;
			}
			case SHADE -> len == OrWords.ISLANDS * 3 + OrWords.SH_CELLS ? new Shade(c.floats(OrWords.ISLANDS * 3), c.ints(OrWords.SH_CELLS)) : null;
			case RUBBLE -> {
				int n = c.ints(1)[0];
				yield n >= 0 && n <= OrWords.BATCH_PIECES && len == 1 + n * OrRender.Piece.STRIDE ? new Rubble(index, c.floats(n * OrRender.Piece.STRIDE)) : null;
			}
		};
	}

	// ---- helpers -----------------------------------------------------------------------------------------------------------

	private static int[] floats(float[] f) {
		int[] w = new int[f.length];
		for (int i = 0; i < f.length; i++) {
			w[i] = Float.floatToRawIntBits(f[i]);
		}
		return w;
	}

	private static int[] join(int[]... parts) {
		int n = 0;
		for (int[] p : parts) {
			n += p.length;
		}
		int[] out = new int[n];
		int at = 0;
		for (int[] p : parts) {
			System.arraycopy(p, 0, out, at, p.length);
			at += p.length;
		}
		return out;
	}

	/** A read position in a words array. */
	private static final class Cursor {
		final int[] w;
		int at;

		Cursor(int[] w, int at) {
			this.w = w;
			this.at = at;
		}

		int[] ints(int n) {
			int[] out = Arrays.copyOfRange(w, at, at + n);
			at += n;
			return out;
		}

		float[] floats(int n) {
			float[] out = new float[n];
			for (int i = 0; i < n; i++) {
				out[i] = Float.intBitsToFloat(w[at + i]);
			}
			at += n;
			return out;
		}
	}
}
