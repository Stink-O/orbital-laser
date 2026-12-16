package dev.orbital.orrery;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the server's facts out of the strike's table as they arrive ({@code OrFacts}: the parts are table words from
 * {@code OrWords.FACTS_AT}, which come in packets, a part in several, and a part that grows is sent again whole). Asked once a frame,
 * it costs two reads a part: a part is decoded (its stamp checked over its whole payload, which is the expensive step) only when its
 * length word or its stamp word is not what it was when last looked, and what does not decode (not all of it in yet) is looked at
 * again when either changes. Never reads before the block's header says it is this build's. Pure; one reader a strike.
 *
 * <p><b>Owner: package D</b> ({@code OrClient.table} asks it; the parts go to {@code OrGeo.apply} and the rubble to {@code OrRender}).
 */
public final class OrFactsReader {
	private static final int SLOTS = OrFacts.Kind.values().length - 1 + OrWords.RUBBLE_BATCHES;
	private final int[] lens = new int[SLOTS], stamps = new int[SLOTS];
	private final boolean[] seen = new boolean[SLOTS];
	private final OrFacts.Rubble[] batches = new OrFacts.Rubble[OrWords.RUBBLE_BATCHES];
	/** How many of the rubble's batches have come, from the first, none missing before them. */
	private int rubbleRun;
	private boolean rubbleChanged;

	private static int slot(OrFacts.Kind kind, int index) {
		return kind == OrFacts.Kind.RUBBLE ? OrFacts.Kind.values().length - 1 + index : kind.ordinal();
	}

	/**
	 * The parts that are new or changed since the last call, in the order of {@link OrFacts.Kind} (the rubble's batches not among
	 * them: {@link #rubble}). {@code words} is the table as the client holds it.
	 */
	public List<OrFacts.Part> poll(int[] words) {
		List<OrFacts.Part> out = new ArrayList<>(2);
		if (!OrFacts.headerOk(words, OrWords.FACTS_AT)) {
			return out;
		}
		for (OrFacts.Kind kind : OrFacts.Kind.values()) {
			int n = kind == OrFacts.Kind.RUBBLE ? OrWords.RUBBLE_BATCHES : 1;
			for (int k = 0; k < n; k++) {
				OrFacts.Part p = look(words, kind, k);
				if (p == null) {
					continue;
				}
				if (p instanceof OrFacts.Rubble r) {
					batches[r.batch()] = r;
					rubbleChanged = true;
				} else {
					out.add(p);
				}
			}
		}
		if (rubbleChanged) {
			int run = 0;
			while (run < batches.length && batches[run] != null) {
				run++;
			}
			rubbleRun = run;
		}
		return out;
	}

	private OrFacts.Part look(int[] words, OrFacts.Kind kind, int index) {
		int at = OrWords.FACTS_AT + (kind == OrFacts.Kind.RUBBLE ? OrWords.rubbleAt(index) : kind.at);
		if (at >= words.length) {
			return null;
		}
		int len = words[at];
		int stamp = len > 0 && at + 1 + len < words.length ? words[at + 1 + len] : 0;
		int s = slot(kind, index);
		if (seen[s] && lens[s] == len && stamps[s] == stamp) {
			return null;
		}
		seen[s] = true;
		lens[s] = len;
		stamps[s] = stamp;
		return OrFacts.decode(words, OrWords.FACTS_AT, kind, index);
	}

	/**
	 * The rubble as it has come, if it changed since the last call (every piece of the batches from the first, none missing before
	 * one), else null. Batch k is always the same pieces (a batch still filling is sent again, whole), so what is drawn only grows.
	 */
	public float[] rubble() {
		if (!rubbleChanged) {
			return null;
		}
		rubbleChanged = false;
		List<OrFacts.Rubble> run = new ArrayList<>();
		for (int k = 0; k < rubbleRun; k++) {
			run.add(batches[k]);
		}
		return OrFacts.pieces(run);
	}
}
