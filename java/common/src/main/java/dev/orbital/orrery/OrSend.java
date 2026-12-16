package dev.orbital.orrery;

import dev.orbital.Plan;
import java.util.List;

/**
 * Where a strike's facts go out ({@code OrFacts}): the header first, then each part as its stage is done, as table words at
 * {@code OrWords.FACTS_AT + part.at()} ({@code Plan.Words}). One a strike (made by {@code OrPlan}); the rubble's batches are sent as the
 * rubble grows, a batch still filling whole again, a full one never twice. The Rust has no counterpart: its one process hands the geo and
 * the rubble to the frame straight ({@code or_geo()}, {@code or_take_debris()}); a Java server tells the clients what only it can work out.
 *
 * <p><b>Owner: package A.</b>
 */
public final class OrSend {
	/** How many pieces of the rubble the batches sent so far cover (the last batch possibly part full). */
	private int sentPieces;

	/** The block's header, the first thing sent. */
	public void header(Plan p, float t) {
		p.act(t, new Plan.Words(OrWords.FACTS_AT + OrWords.HEADER, OrFacts.header()));
	}

	/** One part, when it is made (nothing for null: not worked out yet). */
	public void part(Plan p, float t, OrFacts.Part part) {
		if (part != null) {
			p.act(t, new Plan.Words(OrWords.FACTS_AT + part.at(), part.encode()));
		}
	}

	/** The geo's part of this kind, if it has it. */
	public void geo(Plan p, float t, OrGeo g, OrFacts.Kind kind) {
		part(p, t, g.part(kind));
	}

	/**
	 * The rubble made so far, sent: every batch that is new or has grown since the last send ({@code or_take_debris}'s set, given to the
	 * game again as it grows). The engine draws no more than {@code OrWords.RUBBLE_MAX} pieces; the rest are left off.
	 */
	public void rubble(Plan p, float t, OrFloats rubble) {
		int total = Math.min(rubble.size() / OrDebris.STRIDE, OrWords.RUBBLE_MAX);
		if (total <= sentPieces) {
			return;
		}
		List<OrFacts.Rubble> batches = OrFacts.split(java.util.Arrays.copyOf(rubble.toArray(), total * OrDebris.STRIDE));
		for (int k = sentPieces / OrWords.BATCH_PIECES; k < batches.size(); k++) {
			part(p, t, batches.get(k));
		}
		sentPieces = total;
	}
}
