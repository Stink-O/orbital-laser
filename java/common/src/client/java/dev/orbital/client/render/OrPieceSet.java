package dev.orbital.client.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * A set of the Orrery's rubble made ready for the card (package E; the fork's {@code gfx/debris.rs} {@code DebrisSet}): each piece's
 * flight as five texels of four words ({@link OrFlight#pack}) and the palette's faces. Made once when the pieces are given
 * ({@link #build}: plain Java, so the tests and a thread of its own can); nothing is written to the card after that: the vertex shader
 * flies each piece from its words and the clock.
 */
public final class OrPieceSet {
	/** The most pieces of a set ({@code OrRender.MAX_PIECES}). */
	public static final int MOST = 65_536;
	/** Texels a piece takes. */
	public static final int TEXELS = OrFlight.WORDS / 4;
	/** Indices a piece draws: three quads. */
	public static final int INDICES = 18;

	/** How many pieces are drawn: those that can be seen at all. */
	public final int count;
	/** The clock's seconds from the first piece's birth to the last one's end: outside them none is there. */
	public final float spanFrom, spanTo;
	/** {@code count * TEXELS} texels. */
	public final ByteBuffer pieces;
	/** The palette's faces: {@link OrFaces#BLOCK_TEXELS} texels a block. */
	public final ByteBuffer faces;
	/** Pieces left out: values that are not numbers, no size or life, a block that is not there, those past {@link #MOST}. */
	public final int dropped;

	private OrPieceSet(int count, float from, float to, ByteBuffer pieces, ByteBuffer faces, int dropped) {
		this.count = count;
		this.spanFrom = from;
		this.spanTo = to;
		this.pieces = pieces;
		this.faces = faces;
		this.dropped = dropped;
	}

	/** From {@code render.set-debris}'s pieces (fourteen floats each) and the palette resolved ({@link OrFaces#resolve}: null for a block with nothing to draw). */
	public static OrPieceSet build(List<OrFaces.Block> blocks, float[] pieces) {
		boolean[] there = new boolean[blocks.size()];
		for (int i = 0; i < there.length; i++) {
			there[i] = blocks.get(i) != null;
		}
		int n = Math.min(pieces.length / OrFlight.FLOATS, MOST);
		ByteBuffer out = ByteBuffer.allocateDirect(Math.max(n * OrFlight.WORDS * 4, 16)).order(ByteOrder.nativeOrder());
		float[] w = new float[OrFlight.WORDS];
		int k = 0;
		float from = Float.MAX_VALUE, to = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			if (OrFlight.pack(i, pieces, i * OrFlight.FLOATS, there, w, 0)) {
				for (float f : w) {
					out.putFloat(f);
				}
				k++;
				from = Math.min(from, w[3]);
				to = Math.max(to, w[3] + w[15]);
			}
		}
		out.flip();
		ByteBuffer faces = ByteBuffer.allocateDirect(Math.max(blocks.size(), 1) * OrFaces.BLOCK_TEXELS * 16).order(ByteOrder.nativeOrder());
		for (OrFaces.Block b : blocks) {
			OrFaces.put(b, faces);
		}
		if (blocks.isEmpty()) {
			OrFaces.put(null, faces);
		}
		faces.flip();
		return new OrPieceSet(k, from, to, out, faces, pieces.length / OrFlight.FLOATS - k);
	}

	/** Whether any piece could be there at this clock (the card draws nothing outside the span). */
	public boolean spans(float clock) {
		return count > 0 && clock >= spanFrom && clock < spanTo;
	}
}
