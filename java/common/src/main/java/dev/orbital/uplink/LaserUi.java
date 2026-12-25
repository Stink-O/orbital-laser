package dev.orbital.uplink;

import dev.orbital.uplink.UplinkState.Row;
import java.util.HashMap;
import java.util.List;

/**
 * What the wheel knows of each laser beyond its plate's facts ({@link Catalog}, catalog.rs's data): which of its own settings the
 * hub's band shows under its target view ({@link UplinkState#rows}), and the port's own per-laser facts behind the plate's notes
 * and this PC's fit ({@link PcFit}). One line a laser in {@link #ALL}, in the wheel's order; {@code LaserUiTest} fails when a
 * laser on the wheel has none, so a new laser can't be missed here. Before this table these facts were five separate
 * {@code switch (key)} lists (UplinkState.knocks and rows, Wheel.soundOf, PcFit.refMs, hasHalfStage, bendsLand, the plate's
 * photosensitivity note); those names still answer, from here.
 *
 * <p>Two of its facts are not written here but read from the strike passes' list, passes.txt ({@link PassList}), the one source
 * the client's look descriptor (client/fx/Looks) and tools/build_shader.py read too: {@code halfStage} (the pass's `half` column)
 * and {@code bendsLand} (its `warp` column). {@code PassListTest} holds them to the file.
 *
 * <p>The wheel's half of a laser descriptor: wave 2 of the refactor may fold it into the server's (dev.orbital.Laser's), keyed
 * the same way. Plain Java, no game classes.
 *
 * @param key the laser's key (Laser.key)
 * @param sound which of the two lasers with a choice of blast sound it is (0 the Payload, 1 the Nuke; -1 none): the BLAST SOUND
 *     row, and which of Ctx.blastAlt / ClientState's payloadAlt and nukeAlt it sets
 * @param own its one row of its own after BLAST SOUND (IMPACT FRAMES, FLASHES, PATTERN or TAKE; null: none). IMPACT and FLASH
 *     also mean stark flashes: the plate's photosensitivity note while they are on
 * @param knocks it pushes or carries the player (the plate says PUSHES YOU or CARRIES YOU): a KNOCKBACK row
 * @param follows a FOLLOW CAMERA row (the bombs: client/FollowCam)
 * @param refMs its frame time on the reference PC, ms (PcFit.refMs: the 2026-12-01 re-sweep, QUALITY FAST)
 * @param halfStage QUALITY FAST draws a half-size stage of its pass, so FULL costs more (passes.txt's `half`, by PassList)
 * @param lite QUALITY PERFORMANCE changes it (only the World Eater: lib.rs's `we_tier`)
 * @param bendsLand part of it is the world's own land bent (a world warp, passes.txt's `warp`, by PassList), which stays still
 *     under an Iris shader pack
 */
public record LaserUi(String key, int sound, Row own, boolean knocks, boolean follows, float refMs, boolean halfStage, boolean lite, boolean bendsLand) {
	/** A laser the table does not know (one added to Laser.ALL and not here yet): no rows of its own, MEDIUM to draw. */
	public static final float DEFAULT_MS = 16f;

	/** Every laser the wheel shows, in Laser.ALL's order. */
	public static final List<LaserUi> ALL = List.of(
			ui("plasma", 8.4f).own(Row.VERSION),
			ui("godly", 8.3f),
			ui("blackhole", 14.0f),
			ui("meteor", 16.4f),
			ui("mothership", 8.9f),
			ui("downfall", 16.2f),
			ui("planetkiller", 12.7f),
			ui("crystalbloom", 21.8f),
			ui("sinkhole", 16.2f),
			ui("payload", 15.4f).sound(0).follow(),
			ui("nuke", 10.4f).sound(1).knock().follow(),
			ui("rod", 9.2f).own(Row.IMPACT).knock(),
			ui("supercell", 10.6f).knock(),
			ui("hurricane", 9.9f).knock(),
			ui("tsunami", 11.8f).knock(),
			// (its far land under the world warp, with Distant Horizons at 256 chunks, is most of its cost)
			ui("fold", 150.1f).own(Row.CREASE).knock(),
			ui("skybreak", 36.1f),
			ui("carpetbomb", 9.7f).knock(),
			ui("convergence", 9.7f).own(Row.IMPACT).knock(),
			ui("supervolcano", 29.3f).knock(),
			ui("worldeater", 30.8f).own(Row.WORM).knock().performance(),
			ui("earthquake", 10.9f).knock(),
			ui("sixstars", 18.9f).own(Row.FLASH).knock(),
			// (after its burst's pieces moved to the CPU: colossi-perf.md)
			ui("colossi", 35.4f).own(Row.FLASH),
			ui("unloading", 16.8f).knock(),
			// (2026-12-11, with the world swap in and the pass made cheaper: the owner's set-up, 2560 x 1440, QUALITY FAST, fired from 336 blocks off, the worst
			// 2 s window's mean frame at 35 s: docs/orrery-port/F1-pass-cost.md; no KNOCKBACK row, as Horizon has none: the plate says MOVES YOU, the island under the
			// player carries them; /orbital skysound has no row on the wheel either)
			ui("orrery", 12.9f),
			// (a guess until it is measured in the game)
			ui("naughtylist", 14f).knock());

	private static final HashMap<String, LaserUi> BY_KEY = new HashMap<>();

	static {
		for (LaserUi u : ALL) {
			if (BY_KEY.put(u.key, u) != null) {
				throw new IllegalStateException("two lines for " + u.key);
			}
		}
	}

	/** Laser `key`'s line, or a plain default (no rows of its own, DEFAULT_MS) for a key the table does not know. */
	public static LaserUi of(String key) {
		LaserUi u = BY_KEY.get(key);
		return u != null ? u : ui(key, DEFAULT_MS);
	}

	/** Whether the table has a line of laser `key`'s own. */
	public static boolean known(String key) {
		return BY_KEY.containsKey(key);
	}

	/** Whether its flashes are stark (the plate's photosensitivity note while impact frames are on). */
	public boolean stark() {
		return own == Row.IMPACT || own == Row.FLASH;
	}

	// ---- the table's words ----

	/** Laser `key`'s plain line: no rows of its own; its half stage and bent land from passes.txt (false for a key it lacks). */
	private static LaserUi ui(String key, float refMs) {
		return new LaserUi(key, -1, null, false, false, refMs, PassList.half(key), false, PassList.warp(key) != null);
	}

	private LaserUi sound(int s) {
		return new LaserUi(key, s, own, knocks, follows, refMs, halfStage, lite, bendsLand);
	}

	private LaserUi own(Row r) {
		return new LaserUi(key, sound, r, knocks, follows, refMs, halfStage, lite, bendsLand);
	}

	private LaserUi knock() {
		return new LaserUi(key, sound, own, true, follows, refMs, halfStage, lite, bendsLand);
	}

	private LaserUi follow() {
		return new LaserUi(key, sound, own, knocks, true, refMs, halfStage, lite, bendsLand);
	}

	private LaserUi performance() {
		return new LaserUi(key, sound, own, knocks, follows, refMs, halfStage, true, bendsLand);
	}
}
