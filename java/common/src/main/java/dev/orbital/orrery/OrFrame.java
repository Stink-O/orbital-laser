package dev.orbital.orrery;

/**
 * What the client's frame decides from the strike's clock alone (lib.rs's {@code frame} for the Orrery, as pure arithmetic so it is
 * tested without a game): whether the world warp is on, whether the terrain is held, and at what moment of the strike the warp and the
 * machine are drawn.
 *
 * <p>The Rust's windows: with the terrain cut the warp is on from {@link OrGeo#OR_T_SHUDDER} (the first island moves) to
 * {@link OrGeo#OR_T_SWAP}, the terrain held for the last {@link #HOLD_LEAD} seconds of it (the real blocks go in behind the held
 * picture and show on the one frame the warp lets go), and the machine drawn until the swap. With the terrain left alone the land
 * never moves: nothing here is on.
 *
 * <p>The Earthquake's open item (PARITY.md: fired from farther the land is not all in by rest and swaps in half made) has the same
 * shape here, so the port adds what the Rust has no need of: when the server says the land is not all in at the swap
 * ({@code told && !landIn}, from the packet package B defines: {@code OrClient.landIn}) the hold and the warp stay, drawn as at the
 * swap, until it is, for at most {@link #LATE_MAX} seconds; while nothing is told they end at the swap as the Rust's do.
 *
 * <p><b>Owner: package D.</b>
 */
public final class OrFrame {
	private OrFrame() {}

	/** How long before the swap the terrain is held (the Rust's {@code OR_T_SWAP - 2.7}). */
	public static final float HOLD_LEAD = 2.7f;
	/** The longest a land not yet all in keeps the picture on past the swap, seconds. */
	public static final float LATE_MAX = 10.0f;

	/**
	 * The frame at strike second {@code t}: {@code warp} the world warp on, {@code hold} the terrain held (and the block edits not
	 * judged by the frames: {@code BlockEdits.hidden}), {@code at} the moment the warp's data and the machine's poses are asked at,
	 * {@code machine} whether the clockwork is drawn.
	 */
	public record Out(boolean warp, boolean hold, float at, boolean machine) {}

	/**
	 * @param terrain whether the strike cuts the land
	 * @param told whether the server has said how the land stands (a packet of B's); {@code landIn}: it says the land is all in
	 * @param holdLost the hold ended by itself (its memory limit or its 30 s): the warp is then off with it, so nothing is drawn moved twice
	 */
	public static Out of(float t, boolean terrain, boolean told, boolean landIn, boolean holdLost) {
		if (!terrain) {
			return new Out(false, false, t, false);
		}
		float swap = OrGeo.OR_T_SWAP;
		boolean before = t < swap;
		boolean late = !before && told && !landIn && !holdLost && t < swap + LATE_MAX;
		boolean warp = t >= OrGeo.OR_T_SHUDDER && (before || late) && !holdLost;
		boolean hold = ((t >= swap - HOLD_LEAD && before) || late) && !holdLost;
		return new Out(warp, hold, Math.min(t, swap), before || late);
	}
}
