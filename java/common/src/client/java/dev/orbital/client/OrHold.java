package dev.orbital.client;

import dev.orbital.client.warp.WorldWarp;
import dev.orbital.orrery.OrFrame;
import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrLandGate;
import java.util.Locale;

/**
 * The Orrery's hold on the old land (job D2b; lib.rs's {@code render::hold_world(hold)} and {@code pace.hidden = hold} in {@code frame},
 * and what the Earthquake's {@code EqClient.frame} adds for a land that is late). From {@link OrFrame#HOLD_LEAD} before the swap the
 * sections of the disc whose meshes change keep showing the mesh they had, the world warp drawing them as the islands, while the real
 * land is changed under them (the swap's old land out, craters, scorch, the islands' stamps, the star) and its meshes are built
 * behind; they all take their place on the one frame the hold lets go, with the warp, at the swap. The block edits are paced as hidden
 * while it lasts ({@code BlockEdits.hidden}: the frames are not judged, the land is not seen going in).
 *
 * <p><b>Where.</b> The hold is on the sections whose middles lie in a circle round the disc, wide enough for everything the swap changes
 * (the burnt ring to 124 out, the craters and the islands' stamps where they come to rest), not the whole world as Horizon's is: a
 * section outside it (another player's building, the far land) is not kept from showing its change. The bites the islands plough into land
 * that stays go in until {@link OrFrame#HOLD_LEAD} before the swap, as Horizon's do (its hold begins then, and what would come later is
 * bunched just before it, {@code OrLanding}); they show as they go.
 *
 * <p><b>When it lets go.</b> At the swap ({@link OrGeo#OR_T_SWAP}), and then only if the server has said the land is all in
 * ({@link OrLandGate}): while it says it is not, the hold and the warp stay, drawn as at the swap, for {@link OrFrame#LATE_MAX} seconds at
 * most; a client the server told nothing lets go at the swap, as the Rust's does. The hold ends by itself when the port's limits end it
 * (30 s, its memory, the world changing: {@code WorldHold}); the warp goes with it ({@link OrFrame}: nothing is drawn moved twice).
 * {@link #end} (the strike over, stopped or replaced, the world left) lets go of everything.
 *
 * <p>One a strike, used on the render thread only.
 */
final class OrHold {
	/** Blocks beyond the farthest change the swap makes that a section's middle may lie (a section's half diagonal, and a little over). */
	private static final double ROOM = 12.0;
	/** The farthest the swap changes from the target's column when the islands come to rest nearer: the burnt ring's ({@code OrLandSwap.scorch}) edge. */
	private static final double SCORCH_R = 124.0;

	/** {@code -Dorbital.orrery.hold=off}: no hold, as before job D2b (the old land is not held, the edits are paced by the frames): for comparing. */
	static final boolean ON = OrLandGate.ON;

	private final OrGeo geo;
	/** What the server has said of the land ({@link OrLandGate}): 0 nothing, 1 not all in, 2 all in. */
	private volatile int land = OrLandGate.NOT_TOLD;
	private boolean held, lost, wasHeld;
	/** The frames the warp has been kept on past the hold's letting go, while Sodium still has to take back what waited. */
	private int lingered;
	/** The most of them. */
	private static final int LINGER_MAX = 4;
	/** The seconds the hold has lasted (the frames' lengths), for the log. */
	private float heldSecs;
	private long lastNs = System.nanoTime();

	OrHold(OrGeo geo) {
		this.geo = geo;
	}

	/** The word the server gives the land's state in, as the client's table holds it ({@code OrClient.frameOf}). */
	void land(int state) {
		if (state != land) {
			land = state;
		}
	}

	/** Whether the server has said the land is all in. */
	boolean landIn() {
		return land == OrLandGate.IN;
	}

	/** Whether the hold is on now (what the last frame asked for; false once it has ended by itself). */
	boolean on() {
		return held && WorldWarp.holding();
	}

	/**
	 * What this frame does about the warp, the hold and the machine at the strike's clock {@code t}: {@link OrFrame#of}, told what the server
	 * has said of the land and whether the hold ended by itself.
	 */
	OrFrame.Out of(float t, boolean terrain) {
		// (the hold ended by itself while asked for: its limits, or the world changed. From then on the warp is off with it, so nothing is drawn moved twice)
		if (held && !WorldWarp.holding() && !lost) {
			lost = true;
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT, "orrery: the hold ended by itself at %.2f s: the warp off with it", t));
		}
		// (the land is in once the server says so and the saved copy of it has been meshed, so that it shows on the same frame: job W2)
		OrFrame.Out f = OrFrame.of(t, terrain, ON && land != OrLandGate.NOT_TOLD, land == OrLandGate.IN && dev.orbital.client.copy.CopyClient.swapReady(), lost);
		// (Sodium takes back the meshes that waited a frame after the hold lets go, early in the frame, before this hook: the frame that lets go
		// still draws the old meshes, and with the warp off they would be drawn where they lay. The warp stays on for that frame, and for as long as
		// meshes still wait, at most LINGER_MAX frames: the frame after it draws the new meshes with the warp off, both on the one frame)
		if (ON && !lost && !f.warp() && terrain) {
			boolean releasing = held && !f.hold();
			if (releasing && WorldWarp.holdStillWaiting()) {
				lingered = 1;
			} else if (lingered > 0 && lingered < LINGER_MAX && WorldWarp.holdStillWaiting()) {
				lingered++;
			} else {
				lingered = 0;
			}
			if (lingered > 0) {
				f = new OrFrame.Out(true, false, f.at(), f.machine());
			}
		}
		return f;
	}

	/** This frame's hold put in force or let go, at the strike's clock {@code t}: the sections held, the block edits paced as hidden while it lasts. */
	void apply(OrFrame.Out f, float t) {
		if (!ON) {
			return;
		}
		long now = System.nanoTime();
		float seconds = Math.min((now - lastNs) / 1e9f, 0.25f);
		lastNs = now;
		if (f.hold()) {
			if (!held) {
				held = true;
				heldSecs = 0f;
				WorldWarp.holdWorld(true);
				WorldWarp.holdWorldWithin(circle());
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT, "orrery: the old land held at %.2f s", t));
			}
			heldSecs += seconds;
			// (the land behind the hold goes in unseen: the edits not judged by the frames, as lib.rs's `self.pace.hidden = hold`)
			dev.orbital.world.BlockEdits.hidden(true, OrLandGate.HIDDEN_UNITS);
		} else if (held) {
			letGo(t, true);
		}
		wasHeld = held;
	}

	/** The hold let go: every section changed under it takes its place on this frame, and the edits are paced by the frames again. */
	private void letGo(float t, boolean log) {
		held = false;
		WorldWarp.holdWorld(false);
		WorldWarp.holdWorldWithin(new double[0]);
		dev.orbital.world.BlockEdits.hidden(false);
		if (log) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT, "orrery: the land swapped in at %.2f s, held %.1f s%s", t, heldSecs,
					land == OrLandGate.IN || land == OrLandGate.NOT_TOLD ? "" : ", some of it not in"));
		}
	}

	/** The strike over, stopped or replaced, the world left: nothing is left held. */
	void end() {
		if (held || wasHeld) {
			letGo(Float.NaN, false);
		}
		wasHeld = false;
		lost = false;
	}

	/**
	 * The circle (x, z, radius) whose sections are held: round the target's column, as far as the swap changes anything: the burnt ring
	 * ({@link #SCORCH_R}) or the farthest an island comes to rest from the middle (a crater of 15 round the outer ones, the stamp's grid of
	 * 36 half-width), and a section's room.
	 */
	double[] circle() {
		double far = SCORCH_R;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			far = Math.max(far, Math.hypot(geo.rest[i][0], geo.rest[i][2]) + 36.0 + 3.0);
		}
		return new double[] {geo.origin[0] + 0.5, geo.origin[2] + 0.5, far + ROOM};
	}

	/** For the log and `mcctl orrery`: what the hold holds now. */
	String describe() {
		return String.format(Locale.ROOT, "hold %s%s land %s", held ? "on" : "off", lost ? " (ended by itself)" : "",
				land == OrLandGate.IN ? "in" : land == OrLandGate.OUT ? "not in" : "not told");
	}
}
