package dev.orbital.uplink;

/**
 * [warn] What a warning card says when a laser is picked on the wheel, before it is loaded (the port's own: Horizon has none).
 * The laser's plate morphs up into it as the settings page opens out of the hub ({@link UplinkState#warning}, drawn by
 * {@link WarnCard}).
 *
 * <p>Two kinds. STRUGGLE: this PC is guessed to play the laser badly ({@link PcFit#warns}); the player may load it anyway, and
 * may turn the card off for that laser (DON'T ASK AGAIN, kept in the client's settings). DANGER: a laser held back for the
 * game's own safety (package 1's safe mode or memory guard: a crash or a compile that could run the machine out of memory).
 * Nothing makes one yet; `Ctx.danger` is the hook a crash-risk block sets to show its own card, before any STRUGGLE card,
 * never skipped by DON'T ASK AGAIN, with LOAD ANYWAY only where `canLoad`.
 *
 * @param kind which of the two
 * @param head the line under the laser's name, in the card's colour (amber, or red for DANGER)
 * @param detail what to expect, in plain words (grey; wrapped)
 * @param about the facts behind it (grey, smaller; null: none), such as the PC's score and card
 * @param canLoad whether LOAD ANYWAY is offered (else BACK only)
 * @param askable whether DON'T ASK AGAIN FOR THIS LASER is offered
 */
public record Warn(Kind kind, String head, String detail, String about, boolean canLoad, boolean askable) {
	public enum Kind {
		STRUGGLE, DANGER
	}

	/** A crash-risk block's card (for package 1's SafeMode, through `Ctx.danger`): never skipped, LOAD ANYWAY only if `canLoad`. */
	public static Warn danger(String head, String detail, String about, boolean canLoad) {
		return new Warn(Kind.DANGER, head, detail, about, canLoad, false);
	}

	/** The card's words. */
	public static final String STRUGGLES = "THIS PC MAY STRUGGLE", ABOUT = "ABOUT ", FPS = " FPS", GUESSED = "GUESSED",
			EXPECT = "IT PLAYS IN FULL, BUT THE GAME MAY SLOW DOWN WHILE IT STRIKES",
			LOAD_ANYWAY = "LOAD ANYWAY", BACK = "BACK", DONT_ASK = "DON'T ASK AGAIN FOR THIS LASER";
}
