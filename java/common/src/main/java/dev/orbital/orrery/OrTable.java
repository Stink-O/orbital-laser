package dev.orbital.orrery;

/**
 * The client's writer of the pass's table (Look.TableWriter's arithmetic, pure: {@code ClPieces.write} is its model): once a frame,
 * from the islands as the client has them. In Horizon this is {@code render::set_data(&g.pass_data(t))} on the same process's
 * geometry; here the table that arrives holds the server's facts past the pass's words ({@code OrWords.FACTS_AT}), and
 * {@code OrClient} (which remembers the stamps it has seen) reads them with {@code OrFacts.decode}, hands each new part to
 * {@code OrGeo.apply} and then calls this.
 *
 * <h2>The length trap, and how it is settled (package D)</h2>
 * The pass guards its parts by the table's length ({@code arrayLength(&mod_data)}: here {@code md_len()}, which reads the first
 * texel of the table texture's last row, written by {@code LiveStrike.upload}), and the Rust's {@code pass_data} has rules for its
 * length (it ends at {@code SH_POSE_AT} until the shade is baked, and the cracks' words stop at 6.2 s). The facts lie past
 * {@code PASS_LEN}, in the same array, so the table's own length is not the pass's. Cutting the array each frame was the first idea
 * ({@code package-info}), but the server sends the facts as table words that may arrive in several packets, and putWords grows
 * the array again from the cut one: a part that was half in when the array was cut could never be completed. And a build step
 * that makes the pass read {@code OrWords.LEN_AT} would regenerate three generated shaders and add a read to every pixel.
 * <b>What is done instead:</b> the table keeps everything (the pass's words in {@code [0, PASS_LEN)}, the facts where they were
 * sent), and the length the pass reads is told to the table's texture separately: {@link #write} reports the length of
 * {@code OrGeo.passWords(t)} in {@code changed[2]} and {@code OrClient.table} hands it to {@code Look.Table.length}, which
 * {@code LiveStrike.upload} writes into the length texel in place of the words' own count. The pass therefore sees exactly the
 * Rust's length, and reads past it as the Rust's reads past the end of its buffer: 0 (this class zeroes the pass's region past the
 * length, so a table that shrank (the cracks' words at 6.2 s) reads 0 there too, and never the stale words of the frame before).
 * {@code OrWords.LEN_AT} stays reserved and unused.
 *
 * <p><b>Owner: package D.</b> Called by {@code OrClient.table} (the client's {@code TableWriters} entry).
 */
public final class OrTable {
	private OrTable() {}

	/** Where {@link #write} reports the pass's length: {@code changed[LENGTH]}, when {@code changed} has room for it. */
	public static final int LENGTH = 2;

	/** The pass's words at {@code t}: {@code OrGeo.passWords}, or anything with its rules (a test's golden). */
	@FunctionalInterface
	public interface Source {
		int[] passWords(float t);
	}

	/**
	 * The table to draw this frame: {@code words} what the table holds now (the server's facts included, or null before any came),
	 * {@code t} the strike's clock; {@code changed[0]} and {@code changed[1]} are set to the words {@code [lo, hi)} that differ from
	 * the last call's (the rows that go up to the card; {@code lo == hi} for none), and {@code changed[2]}, if {@code changed} is
	 * that long, to the length the pass is to read as the table's ({@link #LENGTH}: {@code passWords(t).length}). The pass's words
	 * are written from word 0 into {@code words} itself and the rest of {@code [0, PASS_LEN)} zeroed; nothing past
	 * {@code PASS_LEN} is touched. Returns {@code words} itself, or a copy grown to hold the pass's words when it was null or
	 * shorter.
	 */
	public static int[] write(OrGeo geo, int[] words, float t, int[] changed) {
		return write(geo::passWords, words, t, changed);
	}

	/** {@link #write(OrGeo, int[], float, int[])} for any source of the pass's words. */
	public static int[] write(Source source, int[] words, float t, int[] changed) {
		int[] pass = source.passWords(t);
		if (pass.length > OrWords.PASS_LEN) {
			throw new IllegalStateException("the pass's words are " + pass.length + " long, at most " + OrWords.PASS_LEN);
		}
		int[] table = words;
		if (table == null || table.length < OrWords.PASS_LEN) {
			table = table == null ? new int[OrWords.PASS_LEN] : java.util.Arrays.copyOf(table, OrWords.PASS_LEN);
		}
		int lo = Integer.MAX_VALUE, hi = 0;
		int n = pass.length;
		for (int i = 0; i < n; i++) {
			if (table[i] != pass[i]) {
				table[i] = pass[i];
				if (i < lo) {
					lo = i;
				}
				hi = i + 1;
			}
		}
		// (the words the pass no longer has, from the frame before: 0, as a read past the end of the Rust's shorter buffer)
		for (int i = n; i < OrWords.PASS_LEN; i++) {
			if (table[i] != 0) {
				table[i] = 0;
				if (i < lo) {
					lo = i;
				}
				hi = i + 1;
			}
		}
		if (changed != null && changed.length >= 2) {
			changed[0] = hi == 0 ? 0 : lo;
			changed[1] = hi;
			if (changed.length > LENGTH) {
				changed[LENGTH] = n;
			}
		}
		return table;
	}
}
