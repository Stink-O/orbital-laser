package dev.orbital.orrery;

/**
 * What the server tells every viewer of an Orrery about its land, so that the client lets go of the old land only when the new is in
 * (job D2b): one word of the strike's table, {@link #WORD_AT}, with {@link #OUT} from the strike's start ("the swap's land is not all in:
 * hold the old") and {@link #IN} once every edit the swap makes has gone into the world and its chunks have been sent. The Earthquake does
 * the same with a packet to the firer ({@code EqNet.Ride}'s {@code landIn}); the table's word reaches every player who draws the strike,
 * including one who comes into range part way (the strike's table is given to them whole), and needs no packet of its own.
 *
 * <p>Horizon's Orrery has no such word: its one process lets the hold go at {@link OrGeo#OR_T_SWAP} whatever the land has done. The port
 * adds it for the same reason it adds the Earthquake's ({@code OrFrame}: a land not all in at the swap shows half made). A client
 * never told (0: a server without it) lets go at the swap as the Rust's does.
 *
 * <p>The word lies in the gap the facts' block leaves between its last part ({@link OrWords#F_END}) and the rubble ({@link OrWords#F_RUBBLE}).
 *
 * <p><b>Owner: package D.</b> The server's half ({@link Gate}) is asked once a tick by {@code StrikeBeside.orrery}.
 */
public final class OrLandGate {
	private OrLandGate() {}

	/** Where the word lies in the strike's table. */
	public static final int WORD_AT = OrWords.FACTS_AT + OrWords.F_END;
	/** {@code -Dorbital.orrery.hold=off}: the swap's land is not laid wide (nor the old land held, {@code OrHold}), as before job D2b: for comparing. */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.orrery.hold"));

	/** The word's values: 0 nothing said (the client lets go at the swap), the land is not all in, the land is all in. */
	public static final int NOT_TOLD = 0, OUT = 1, IN = 2;

	/**
	 * The last moment of the plan an edit of the swap is due at (the star's blocks, at {@code OR_T_SWAP - SWAP_LEAD + 1.45 + 0.28}, about
	 * 37.0 s; the kill of what lives and lies there is at {@code OR_T_SWAP - 0.1}, and is not an edit): the land is in once every event due by
	 * then has been played and its edits have gone in.
	 */
	public static final float SWAP_EDITS_END = OrGeo.OR_T_SWAP - 0.3f;

	/**
	 * The cost units a server tick lets through while the swap's land is laid ({@code BlockEdits.hidden(true, units)}, Pace's units: a chunk an
	 * edit changes, and 2,048 blocks), from {@link OrFrame#HOLD_LEAD} before the swap until the land is in. {@code Pace.HIDDEN}, the 130 the
	 * Earthquake's hold is paced at, let the swap's land in (the whole disc's old land out, the craters, the burnt ring, the islands, the star)
	 * about 4 s late though it is due in 2.5 s. The same call turns on {@code Resend}'s wide mode (more chunks in flight, more sent a tick, each only once settled), which is what
	 * decides whether the land is in by the swap: see {@code Tuning.hiddenSends}. {@code -Dorbital.orrery.hiddenUnits}.
	 */
	public static final int HIDDEN_UNITS = Integer.getInteger("orbital.orrery.hiddenUnits", 300);

	/** The gate of the Orrery strike playing on this server now (one at a time, as the Rust's: a new one ends the last), or null with none. */
	private static volatile Gate current;

	/**
	 * Whether the swap's land of the Orrery playing on this server is all in the world and sent to the clients ({@link Gate#in}), for the server's
	 * own users (the rider's handover at the swap waits for it: put down on land that is not in they fall to where it will be). True with no
	 * Orrery playing, or one that does not cut the land (it has no gate). Server thread.
	 */
	public static boolean landIn() {
		Gate g = current;
		return g == null || g.in();
	}

	/** A strike's gate begins ({@code StrikeBeside}): it is the one {@link #landIn} answers for. */
	public static void begin(Gate g) {
		current = g;
	}

	/** A strike's gate ends (the strike is over): not the one {@link #landIn} answers for any more, unless another has begun. */
	public static void end(Gate g) {
		if (current == g) {
			current = null;
		}
	}

	/** The word in the table as the client holds it: {@link #NOT_TOLD}, {@link #OUT} or {@link #IN}. */
	public static int read(int[] words) {
		if (words == null || words.length <= WORD_AT) {
			return NOT_TOLD;
		}
		int w = words[WORD_AT];
		return w == OUT || w == IN ? w : NOT_TOLD;
	}

	/** The server's side: what to tell the viewers, each tick. One a strike. */
	public static final class Gate {
		private volatile int told = NOT_TOLD;

		/** Whether the land has been told in: every edit of the swap made and every chunk of it sent. */
		public boolean in() {
			return told == IN;
		}

		/**
		 * Whether the swap's land is being laid now, so that the edits go in wide ({@code BlockEdits.hidden(true, HIDDEN_UNITS)}, asked each tick):
		 * from {@link OrFrame#HOLD_LEAD} before the swap until the land is told in, or {@link OrFrame#LATE_MAX} past the swap. The server asks it as
		 * well as the client (a client of a dedicated server cannot say it for the server's own chunk sends).
		 */
		public boolean laying(float t) {
			return ON && told != IN && t >= OrGeo.OR_T_SWAP - OrFrame.HOLD_LEAD && t < OrGeo.OR_T_SWAP + OrFrame.LATE_MAX;
		}

		/**
		 * The word to give the viewers now, or -1 when it stays as it was told. {@link #OUT} on the first tick, {@link #IN} on the first
		 * tick from {@link #SWAP_EDITS_END} on when nothing due by then waits to be played ({@code nextDue}: the time of the plan's next
		 * unplayed event) and no edit of the strike waits to go in or to be sent to the clients. Once in, it stays in.
		 *
		 * @param t the strike's clock this tick
		 * @param nextDue the time of the next event the strike has not played yet ({@code +inf}: none)
		 * @param editsWait asked only when the rest holds: whether any edit of this strike (or chunk of it) still waits
		 */
		public int step(float t, float nextDue, java.util.function.BooleanSupplier editsWait) {
			if (told == IN) {
				return -1;
			}
			int want = t >= SWAP_EDITS_END && nextDue > SWAP_EDITS_END && !editsWait.getAsBoolean() ? IN : OUT;
			if (want == told) {
				return -1;
			}
			told = want;
			return want;
		}
	}
}
