package dev.orbital.client;

import dev.orbital.Net;
import dev.orbital.client.fx.Look;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.warp.OrCull;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrFacts;
import dev.orbital.orrery.OrFactsReader;
import dev.orbital.orrery.OrFrame;
import dev.orbital.orrery.OrGearsView;
import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrMachine;
import dev.orbital.orrery.OrNet;
import dev.orbital.orrery.OrRender;
import dev.orbital.orrery.OrRide;
import dev.orbital.orrery.OrStandIn;
import dev.orbital.orrery.OrTable;
import dev.orbital.orrery.OrWords;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * What lib.rs does each frame for the Orrery (its {@code frame}, {@code orrery_tick} and {@code wreck_tick}'s client half), on the
 * client: the islands rebuilt from the strike's announcement and the server's facts ({@code OrGeo.of}, {@code OrFacts}), the pass's
 * table ({@code OrTable.write}), the world warp (shaders/warp/orrery_*.glsl: {@code OrGeo.warpData}, its params), the clockwork's boxes
 * and the rubble given to the renderer ({@link OrRender}). One Orrery at a time, as the Rust's.
 *
 * <p><b>What is in (job D1, 2026-12-10), and what is not.</b> In: the islands, the sky and the pass's table; the world warp on from
 * {@link OrGeo#OR_T_SHUDDER} to {@link OrGeo#OR_T_SWAP} with the terrain cut, fed {@code OrGeo.warpData}; the rubble and the machine's
 * boxes and poses handed to the renderer as they come (not yet exercised: the rubble is package C's, the machine package B's).
 * Entities and block entities on an island are carried with it by {@code client/warp/OrEntityWarp}, given each frame's warp data here. Where {@code OrMachine} or
 * {@code OrShadow} cannot give their words the machine's words in the pass are zero, the middle island does not turn and the shadows' map is not applied
 * ({@link OrStandIn}); it is logged once.
 *
 * <h2>Order and the frame's one clock</h2>
 * The game draws its terrain (the islands, moved by the world warp) and the machine's boxes first, then the strike passes
 * ({@code StrikeShader.render}, at the end of the level's main pass), so work done at the END of a frame can only show in the NEXT
 * frame's terrain, a frame behind the pass, which draws at the clock it is handed at once. The old way guessed that frame's clock as
 * {@code t} plus the last frame's length ({@code -Dorbital.orrery.lead=on}); when frame lengths alternate (16, 33, 50 ms under load)
 * the guess is wrong by the difference, and islands flying at tens of blocks a second wobbled against the pass's light, shadows and
 * dust, which are drawn at the true clock (up to about a block at the spin's fastest).
 *
 * <p>Now the frame's clock is worked out ONCE, at the start of the frame, before the level draws anything ({@link StrikeShader#frameStart},
 * from {@code GameRendererMixin}, the head of {@code GameRenderer.render}): the picture's clock ({@code StrikeClock}: smooth, steered to
 * the server's) moved on to that frame, and the warp's data and params, the boxes' poses, the rubble's clock all set from it
 * ({@link #frameAtStart}); the terrain (vanilla's, Sodium's and Distant Horizons' draws all read the warp's numbers as they draw), the
 * boxes ({@code OrGpuRender.prepare}, the head of {@code LevelRenderer.render}), the rubble and the pass then all use that one clock,
 * and the end of the frame does not move it on again. No lead: the frame's clock is not a guess. If that hook does not apply (another
 * mod changed the method) the end of the frame does it as before, with the lead. {@code -Dorbital.orrery.lead=on} keeps the old way
 * (the end of the frame, the lead), {@code off} the old way without the lead (the pass's own clock, as the Fold's and the
 * Earthquake's drivers do), for comparing; {@link OrClock} measures and can alternate them.
 *
 * <p>The warp's culling (job D2a): {@link dev.orbital.client.warp.OrCull} gives {@code WarpCull} the disc the islands are torn from as its zone, and
 * each frame the islands' posed places against the camera's frustum, so the land of the disc is drawn whenever an island that takes it is in view
 * (and the rest of the world is culled as with no warp). Occlusion culling stays off while the warp is on.
 *
 * <p>The terrain hold (job D2b, {@link OrHold}): from {@link dev.orbital.orrery.OrFrame#HOLD_LEAD} before the swap the disc's sections whose meshes
 * change keep showing the old land (the warp draws it as the islands) while the swap's real blocks go in behind it ({@code BlockEdits.hidden}: paced as
 * hidden), and they all take their place on the one frame the warp lets go, at the swap, once the server has said in a word of the table that the land is
 * all in ({@link dev.orbital.orrery.OrLandGate}); a land late is waited for as the Earthquake's is.
 *
 * <p><b>Owner: package D.</b> The hooks are in {@code StrikeShader.begin}, the frame loop, {@code LiveStrike.drop},
 * {@code StrikeShader.clearAll}, {@code NetClient}, {@code CameraMixin} and {@code TableWriters}. {@code render} is the one
 * {@link OrRender} everything goes through: E's {@code OrGpuRender}, or a {@code FakeOrRender} in a test.
 *
 * <p><b>Job B3b: the ride and the ending's gears.</b> The server's {@link OrNet.Ride} (to the firer only) begins the rider's view
 * ({@link OrRide}: the camera drawn where their island has carried the point under their feet, at the frame's one clock, with no jump at the
 * start or at the handover; {@code viewOffset} is read by {@code CameraMixin}) and its -1 ends it as the server moves the player. The
 * wreck's gears ({@link OrNet.Gears}, {@link OrNet.Turn}) are the boxes that outlive the strike ({@link OrGearsView}): posed every frame
 * ({@link #frameEvery}), put away by the server's word, a world or dimension change, leaving, or another Orrery beginning.
 */
public final class OrClient {
	private OrClient() {}

	/** The renderer the Orrery's boxes and rubble go through (package E's), replaced in tests by a {@code FakeOrRender}. */
	static volatile OrRender render = new dev.orbital.client.render.OrGpuRender();

	/**
	 * {@code -Dorbital.orrery.lead}: unset, the frame's clock is taken once at the start of the frame (the default); {@code on}, the old
	 * way: at the end of the frame, handing the next frame the clock a last-frame's-length ahead; {@code off}, at the end of the frame, at
	 * the pass's own clock; {@code alt} (a test's, with {@link OrClock}): the start of the frame and {@code on} in turn.
	 */
	static volatile String mode = System.getProperty("orbital.orrery.lead", "start");
	private static final long ALT_FROM = System.nanoTime();
	/** The most the lead may be, seconds (a long frame is not a lead). */
	static final float LEAD_MAX = 0.05f;

	/** TEST ONLY: the renderer the boxes and rubble go to (null: package E's). */
	public static void renderer(OrRender r) {
		render = r != null ? r : new dev.orbital.client.render.OrGpuRender();
		gears = new OrGearsView(render);
	}

	/**
	 * The rider's view (job B3b): the firer's camera drawn where the island under their feet has carried them ({@link OrRide}; begun by
	 * the server's {@link OrNet.Ride}, never from the announcement, which every client in range gets: only the firer rides). Its offset
	 * this frame is worked out with the frame's clock ({@link #rideFrame}) and read by {@code CameraMixin} through {@link #viewOffset}.
	 */
	private static final OrRide ride = new OrRide();
	private static volatile double[] viewNow;
	/** The camera's turn this frame, degrees added to the player's heading (read only while {@link #viewNow} is set). */
	private static volatile float viewTurnNow;
	/** The player and level the ride began with: another (they died and came back, or went to another dimension) and the ride is over, its view the player's own. */
	private static Object ridePlayer, rideLevel;
	/** A ride the server began before the strike's announcement was handled (it does not happen in order): taken by the next {@link #begin} within {@link #PENDING_NS}. */
	private static int pendingRide = -1;
	private static long pendingAt;
	private static final long PENDING_NS = 5_000_000_000L;

	/**
	 * The wreck's gears (job B3b): given by the server's {@link OrNet.Gears} once the strike's land is in, they outlive the strike and are
	 * posed each frame from the run's clock ({@link #frameEvery}).
	 */
	private static volatile OrGearsView gears = new OrGearsView(render);
	private static long gearsNs;

	/** The one Orrery on (as the Rust's one geo): its state. */
	private static final class Run {
		final int id;
		final Net.StrikeFx fx;
		final OrGeo geo;
		final OrFactsReader facts = new OrFactsReader();
		/** The old land held from just before the swap (job D2b), and what the server has said of the land. */
		final OrHold hold;
		/** Whether package B's shadows can be taken in (OrStandIn.shadeReady) and whether the machine is the real one. */
		final boolean shadeReady, machineReady;
		boolean failed;
		long lastNs = System.nanoTime();
		float lead;
		boolean boxesGiven, posesCleared;
		boolean warpWasOn;
		/** Whether the land fact (the islands' depths) has come: the culling's pivots wait for it. */
		boolean landKnown;

		Run(Net.StrikeFx fx, OrGeo geo, boolean machineReady, boolean shadeReady) {
			this.id = fx.id();
			this.fx = fx;
			this.geo = geo;
			this.hold = new OrHold(geo);
			this.machineReady = machineReady;
			this.shadeReady = shadeReady;
		}
	}

	private static volatile Run run;

	private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private static void failed(Run r, String what, Throwable t) {
		if (r != null) {
			r.failed = true;
			try {
				// (a driver that has stopped must not leave the old land held)
				r.hold.end();
			} catch (Throwable ignored) {
				// (nothing more to do)
			}
		}
		if (LOGGED.add(what)) {
			dev.orbital.OrbitalMod.LOGGER.error("orbital: the Orrery's {} failed; its picture is left as it is: {}", what, String.valueOf(t), t);
		}
	}

	/**
	 * The client's packets (B's {@code OrNet}), registered once ({@code NetClient}): the ride (the firer's view follows their island, or is
	 * their own again), the wreck's gears (boxes given, taken, and their clock each tick). Each runs on the client's main thread.
	 */
	static void register() {
		ClientPlatform.CLIENT.receive(OrNet.Ride.TYPE, p -> rideTold(p.island()));
		ClientPlatform.CLIENT.receive(OrNet.Gears.TYPE, p -> gearsTold(p));
		ClientPlatform.CLIENT.receive(OrNet.Turn.TYPE, p -> gears.turn(p.since()));
		ClientPlatform.CLIENT.receive(dev.orbital.orrery.OrCopyNet.Chunk.TYPE, dev.orbital.client.copy.CopyClient::receive);
	}

	/** {@link OrNet.Ride}: the firer rides island {@code i}, or (-1) the ride is over and the offset goes with the server's move of them. */
	static void rideTold(int i) {
		if (i < 0) {
			pendingRide = -1;
			// (a log line each way, so a log can say whether the view was carried and until when: it goes on the server's word, wherever the player walked)
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orrery: the ride on island {} is over at {} s (the server's word)", ride.island(), String.format(Locale.ROOT, "%.2f", clockNow));
			ride.over();
			return;
		}
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orrery: the server says they ride island {}", i);
		if (run == null) {
			pendingRide = i;
			pendingAt = System.nanoTime();
			return;
		}
		ridePlayer = rideLevel = null;
		ride.ride(i);
	}

	/** {@link OrNet.Gears}: the gears' boxes given or taken. */
	private static void gearsTold(OrNet.Gears g) {
		if (Minecraft.getInstance().level == null) {
			return; // (not in a world: nothing to draw them in)
		}
		if (g.taken() || !gears.out()) {
			gearsNs = System.nanoTime();
		}
		gears.given(g, Minecraft.getInstance().level);
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orrery: the wreck's gears {} ({} boxes, {} turning)", g.taken() ? "put away" : "given", g.boxes().length / OrRender.Box.STRIDE,
				g.runs().size());
	}

	/**
	 * Every frame (the head of {@code GameRenderer.render}, {@code StrikeShader.frameStart}), strike or none: the wreck's gears posed from
	 * their clock, which the frames count on between the server's turns. They are drawn in this frame's level; the game's own world
	 * change (the level another object) puts them away.
	 */
	static void frameEvery() {
		OrGearsView v = gears;
		if (!v.out()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		long now = System.nanoTime();
		double dt = mc.isPaused() ? 0.0 : Math.min((now - gearsNs) / 1e9, 0.25);
		gearsNs = now;
		v.frame(dt, mc.level);
	}

	/**
	 * The Orrery announced ({@code StrikeShader.begin}): its islands built from the announcement ({@code OrGeo.of}; the sky from this
	 * world's own clock, read and never set), the warp set, the boxes given when the machine is written.
	 */
	static void begin(Net.StrikeFx fx) {
		// (a ride the server told before this announcement was handled: kept over the clear below)
		int told = pendingRide;
		long toldAt = pendingAt;
		clearAll();
		Run r = null;
		try {
			boolean terrain = fx.arrival() == 1;
			OrGeo geo = OrGeo.of(new int[] {fx.bx(), fx.by(), fx.bz()}, new double[] {fx.meX(), fx.meY(), fx.meZ()}, fx.seed(), terrain);
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null) {
				geo.sky = OrGeo.skyAt(mc.level.getOverworldClockTime(), mc.level.dimension().identifier().toString());
			}
			boolean standIn = OrStandIn.install(geo);
			boolean shadeReady = OrStandIn.shadeReady();
			if ((standIn || !shadeReady) && LOGGED.add("pending")) {
				dev.orbital.OrbitalMod.LOGGER.info("orbital: the Orrery draws without package B's {}{}: its words in the pass stay zero and the middle island does not turn",
						standIn ? "machine" : "", !shadeReady ? (standIn ? " and shadows" : "shadows") : "");
			}
			r = new Run(fx, geo, !standIn, shadeReady);
			run = r;
			if (told >= 0 && System.nanoTime() - toldAt < PENDING_NS) {
				ride.ride(told);
			}
			// (the world's own land flies: shaders/warp/orrery_*.glsl, on only while it does: frame)
			WorldWarp.set("orrery");
			WorldWarp.data(null);
			WorldWarp.on(false, 0, 0, 0, 0, 0f);
			// (where the warp moves land from: the disc the islands are torn from; the rest of the land is culled as with no warp, OrCull)
			OrCull.begin(geo);
			if (terrain) {
				// (the saved copy of the land the server sends for the chunks this client has not got: job W2, CopyClient)
				dev.orbital.client.copy.CopyClient.begin(fx.id(), geo);
			}
			if (terrain && r.machineReady) {
				float[] boxes = OrMachine.boxes(geo);
				if (boxes.length > 0) {
					render.setBoxes(OrMachine.palette(), boxes);
					r.boxesGiven = true;
				}
			}
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orrery: begins, terrain {}, riding {}, {} boxes", terrain, geo.rider, r.boxesGiven ? "with" : "no");
		} catch (Throwable t) {
			failed(r, "start", t);
		}
	}

	/** The facts the table holds, read and given to the islands (the shadows only when package B can take them). */
	private static void ingest(Run r, int[] words) {
		if (words == null) {
			return;
		}
		boolean land = false;
		for (OrFacts.Part part : r.facts.poll(words)) {
			if (part instanceof OrFacts.Shade && !r.shadeReady) {
				continue;
			}
			r.geo.apply(part);
			r.landKnown |= part instanceof OrFacts.Land;
			land |= part instanceof OrFacts.Land || part instanceof OrFacts.Gears;
		}
		if (land) {
			// (the clockwork's blows depend on the depths the land fact gives)
			r.geo.noteEvents();
		}
	}

	/**
	 * Whether this frame's work is taken at the start of the frame (the default) rather than at its end (the old ways: {@link #mode});
	 * decided once a frame, at its start ({@link StrikeShader#frameStart}).
	 */
	static boolean startMode(long now) {
		return switch (mode) {
			case "on", "off" -> false;
			case "alt" -> ((long) ((now - ALT_FROM) / (OrClock.ALT_SECONDS * 1e9)) & 1L) == 0L;
			default -> true;
		};
	}

	/**
	 * The start of a frame, before the level draws anything ({@code StrikeShader.frameStart}): the picture's clock {@code t} was just
	 * moved on for this frame; takes in the facts, sets the warp's params, data and whether it is on, the machine's poses and the
	 * rubble and its clock, all at that clock, which the terrain, the boxes, the rubble and the pass of this frame then all use.
	 */
	static void frameAtStart(Net.StrikeFx fx, float t, Look.Table table) {
		Run r = run;
		if (r == null || r.id != fx.id() || r.failed) {
			return;
		}
		try {
			// (the camera the last frame drew with: this one's is not worked out yet. It only says when to cull again, with room to spare
			// (OrCull.SLACK); what is drawn is asked of the live frustum)
			frameOf(r, t, table, true, Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState);
		} catch (Throwable e) {
			failed(r, "frame", e);
		}
	}

	/**
	 * One frame of the strike, at the END of the frame (the old ways; the strike passes' loop), whether or not its pass draws:
	 * {@code tick} the server's last tick, {@code t} the continuous clock, {@code table} the strike's table. Takes in the facts, sets the
	 * warp's params, data and whether it is on, the machine's poses and the rubble and its clock, for the next frame's terrain.
	 */
	static void frame(Net.StrikeFx fx, int tick, float t, Look.Table table) {
		frame(fx, tick, t, table, null);
	}

	/** {@link #frame} with the frame's camera (its frustum: where the islands are in view, for the culling; null: not told). */
	static void frame(Net.StrikeFx fx, int tick, float t, Look.Table table, net.minecraft.client.renderer.state.level.CameraRenderState cam) {
		Run r = run;
		if (r == null || r.id != fx.id() || r.failed) {
			return;
		}
		try {
			frameOf(r, t, table, false, cam);
		} catch (Throwable e) {
			failed(r, "frame", e);
		}
	}

	private static void frameOf(Run r, float t, Look.Table table, boolean atStart, net.minecraft.client.renderer.state.level.CameraRenderState cam) {
		Minecraft mc = Minecraft.getInstance();
		Net.StrikeFx fx = r.fx;
		ingest(r, table.words());
		r.hold.land(dev.orbital.orrery.OrLandGate.read(table.words()));
		long now = System.nanoTime();
		float seconds = Math.min((now - r.lastNs) / 1e9f, 0.25f);
		r.lastNs = now;
		// (at the start of the frame there is nothing to guess: this frame's clock is the one the terrain draws with)
		r.lead = !atStart && !"off".equals(mode) && Float.isNaN(StrikeShader.heldClock) && !mc.isPaused() ? Math.min(seconds, LEAD_MAX) : 0f;
		float tw = t + r.lead;
		clockNow = tw;
		OrClock.started(tw);
		OrFrame.Out f = r.hold.of(tw, r.geo.terrain);
		rideFrame(r, tw, f.at(), seconds);

		if (f.warp()) {
			float[] wd = r.geo.warpData(f.at());
			WorldWarp.data(wd);
			dev.orbital.client.warp.OrEntityWarp.frame(r.geo, wd, f.at()); // (the entities and block entities carried with the islands: the very data the terrain is drawn with)
			if (r.landKnown) {
				// (where the culling may leave land out: the islands' posed places against the camera's frustum, OrCull)
				OrCull.ready(r.geo);
				OrCull.frame(wd, cam == null || cam.cullFrustum == null ? null : (x, y, z, rad) -> cam.cullFrustum.isVisible(new net.minecraft.world.phys.AABB(
						x - rad, y - rad, z - rad, x + rad, y + rad, z + rad)), mc.level == null ? -64 : mc.level.getMinY(), mc.level == null ? 320 : mc.level.getMaxY());
			}
		}
		// (the warp's params: lib.rs's, the target's block middle, the seed, 1 in params[10] while its data is good, the target's y)
		float[] p = {(float) fx.tx(), (float) fx.ty(), (float) fx.tz(), f.at(), fx.bx() + 0.5f, fx.bz() + 0.5f, fx.wing(), fx.laser(), fx.seed(), 1.0f,
			f.warp() ? 1.0f : 0.0f, fx.by(), fx.meX(), fx.meY(), fx.meZ(), 0.0f};
		WorldWarp.params(p, f.at());
		WorldWarp.on(f.warp(), 0, 0, 0, 0, 0f);
		// (the old land held from just before the swap, until the land is in: the real blocks go in behind it, and all show on the frame the warp lets go)
		r.hold.apply(f, tw);
		dev.orbital.client.copy.CopyClient.frame(f.hold(), f.warp()); // (the saved copy of the land lets go with it, on the same frame)
		if (!f.warp()) {
			dev.orbital.client.warp.OrEntityWarp.stop();
		}
		if (f.warp() != r.warpWasOn) {
			r.warpWasOn = f.warp();
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT, "orrery: the world warp %s at %.2f s", f.warp() ? "on" : "off", tw));
		}

		// (the rubble: what has come, from the anchor; its clock every frame; the machine's groups as they are now, none once the wreck is in the world)
		float[] rubble = r.facts.rubble();
		int[] o = r.geo.origin;
		double ax = o[0] + 0.5, ay = o[1], az = o[2] + 0.5;
		if (rubble != null) {
			render.setDebris(ax, ay, az, OrDebris.palette(), rubble);
		}
		// (the rubble's clock is the strike's own and runs on past the swap, as lib.rs's `set_debris_clock(t)`: the pieces made as the land
		// falls into the land live to about 48 s, and the strike lasts 52. It is not `f.at()`, which stops at the swap for the warp and the machine)
		render.setDebrisClock(tw);
		if (r.boxesGiven && !gears.out()) {
			if (f.machine()) {
				render.setBoxPoses(ax, ay, az, OrMachine.poses(r.geo, f.at()));
				OrClock.posed(f.at());
				r.posesCleared = false;
			} else if (!r.posesCleared) {
				render.setBoxPoses(ax, ay, az, new float[0]);
				r.posesCleared = true;
			}
		}
	}

	/**
	 * Whether Distant Horizons' own fade of the game's picture into its far land should be off ({@code DhFade}, job Q1): an Orrery's machine (its boxes
	 * given) or its warp is up, and for {@link #FADE_TAIL_NS} after it ends, while Distant Horizons takes in the land the swap changed (its far land
	 * under a crater is the old land for a while, and the fade would mix it in). Render thread, once a frame.
	 */
	public static boolean holdsFadeOff() {
		Run r = run;
		long now = System.nanoTime();
		if (r != null && !r.failed && (r.boxesGiven || r.warpWasOn)) {
			fadeUpNs = now;
			return true;
		}
		if (fadeUpNs != 0L && dev.orbital.client.warp.WorldWarp.active() && !"orrery".equals(dev.orbital.client.warp.WorldWarp.source())) {
			fadeUpNs = 0L; // (another laser's warp is on: its strike is not ours to leave Distant Horizons' fade out for)
		}
		return fadeUpNs != 0L && now - fadeUpNs < FADE_TAIL_NS;
	}

	private static long fadeUpNs;
	/** How long the fade stays off after the strike (`-Dorbital.orrery.dhfade.tail=SECONDS`, 30). */
	private static final long FADE_TAIL_NS = (long) (Double.parseDouble(System.getProperty("orbital.orrery.dhfade.tail", "30")) * 1e9);

	/** The strike ended, stopped or replaced: the warp off and cleared. What the wreck's gear shows is package B's until {@link #clear}. */
	static void end(int id) {
		Run r = run;
		if (r == null || r.id != id) {
			return;
		}
		run = null;
		// (the view is the player's own again: a ride still on when the strike ends or is stopped)
		ride.reset();
		ridePlayer = rideLevel = null;
		viewNow = null;
		OrRideLog.flush();
		r.hold.end();
		WorldWarp.on(false, 0, 0, 0, 0, 0f);
		WorldWarp.data(null);
		WorldWarp.set(null);
		OrCull.end();
		// (the saved copy of the land stays a while if the strike ran its course, for Distant Horizons and the far land to take the new land in; a strike that was stopped leaves none)
		dev.orbital.client.copy.CopyClient.end(id, clockNow >= OrGeo.OR_T_SWAP);
		dev.orbital.client.warp.OrEntityWarp.end();
		// (the rubble's pieces and the machine's groups are over with the strike, as the Rust's clear-post; the wreck's gears, once out,
		// are not the strike's: they go with the server's word, the world, or leaving)
		int[] o = r.geo.origin;
		if (!gears.out()) {
			render.setBoxPoses(o[0] + 0.5, o[1], o[2] + 0.5, new float[0]);
		}
		render.setDebris(o[0] + 0.5, o[1], o[2] + 0.5, OrRender.Palette.EMPTY, new float[0]);
	}

	/**
	 * What the strike gave goes (the world's end of strikes: {@code /orbital stop}, leaving or joining a world): the run, the ride, the warp, the
	 * rubble and the machine's poses and boxes. The wreck's gears are not the strike's and stay if they are out: they go with the server's word
	 * ({@link OrNet.Gears} with none, which it sends when the wreck ends or is stopped), the world or dimension changing (the gears' own
	 * watch, every frame) and another Orrery beginning.
	 */
	public static void clear() {
		Run r = run;
		if (r != null) {
			// (a strike still on is ended first, as a second one beginning ends the first)
			end(r.id);
		}
		ride.reset();
		ridePlayer = rideLevel = null;
		viewNow = null;
		pendingRide = -1;
		// (a stop, or the world left: the saved copy of the land goes with the strike, and not as after a strike that ran its course)
		dev.orbital.client.copy.CopyClient.clear();
		if (!gears.out()) {
			render.clear();
		}
	}


	/** Everything the Orrery gave goes, the gears too (another Orrery begins). */
	private static void clearAll() {
		clear();
		gears.clear();
		render.clear();
	}

	/**
	 * The camera's offset this frame ({@code CameraMixin} adds it to the camera's position), or null for none: the rider's, worked out at
	 * the start of the frame with the frame's one clock ({@link #rideFrame}).
	 */
	public static double[] viewOffset() {
		return viewNow;
	}

	/**
	 * The camera's turn this frame ({@code CameraMixin} adds it to the camera's heading), degrees: the island the rider stands on has turned
	 * that far as it goes round the machine ({@link OrRide#turn}). 0 when the view is not moved.
	 */
	public static float viewTurn() {
		return viewNow == null ? 0.0f : viewTurnNow;
	}

	/** {@code -Dorbital.orrery.packcam=old}: the view carried on the rider's island under a shader pack too, as before job Q2 (for comparing). */
	private static final boolean PACK_STILL = !"old".equals(System.getProperty("orbital.orrery.packcam"));

	/** The island the firer rides, -1 when none: the entities' carry puts the local player's own model on it ({@code OrEntityWarp}). */
	public static int rideIsland() {
		return ride.island();
	}

	/**
	 * The rider's view for this frame, at the frame's clock ({@code at}, the one the warp's data and the pass are given), from the player's
	 * feet as the camera will lerp them. None when the player is not the camera (spectating another, a spectator, no player): the offset is
	 * only ever the firer's own camera's. Nothing else of the view is touched: block picking and the designator's aim are the game's own,
	 * from where the player really is (as the Earthquake's walk), so what they point at is the real land under the picture.
	 */
	private static void rideFrame(Run r, float t, float at, float dt) {
		if (!ride.active()) {
			viewNow = null;
			return;
		}
		if (PACK_STILL && WorldWarp.inShaderPack() && !WorldWarp.active()) {
			// (the islands not moving under a shader pack (its programs with the warp in them not built yet, or not to be had: IrisWarp): the
			// camera carried to where an island would be would leave the land it is drawn over, so the view stays the player's own and the
			// handover at the swap has nothing to keep. The server's half is unchanged)
			if (LOGGED.add("packride")) {
				dev.orbital.OrbitalMod.LOGGER.info("orrery: a shader pack is on, so the islands stand still and the view stays where the player stands "
						+ "(the swap puts them down on the island where it lands)");
			}
			ride.unmoved();
			viewNow = null;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.level == null) {
			viewNow = null;
			return;
		}
		if (ridePlayer == null) {
			ridePlayer = p;
			rideLevel = mc.level;
		}
		if (p != ridePlayer || mc.level != rideLevel || p.isDeadOrDying()) {
			// (the server lets go of one who is dead or in another world without a word: the view is theirs again, at once)
			ride.reset();
			ridePlayer = rideLevel = null;
			viewNow = null;
			return;
		}
		if (p.isSpectator() || p.isRemoved() || mc.getCameraEntity() != p) {
			viewNow = null;
			return;
		}
		var pos = p.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		double[] feet = {pos.x, pos.y, pos.z};
		double[] o = ride.frame(r.geo, at, feet, dt);
		float turn = (float) ride.turn();
		double given = ride.takeGiven();
		if (given != 0.0) {
			// (the server has put them where they were seen: the turn the camera was given is now their own heading, in the same frame, so the
			// view does not swing as the camera's turn goes)
			float d = (float) given;
			p.setYRot(p.getYRot() + d);
			p.yRotO += d;
			p.setYHeadRot(p.getYHeadRot() + d);
			p.yHeadRotO += d;
			p.yBodyRot += d;
			p.yBodyRotO += d;
		}
		viewTurnNow = turn;
		viewNow = o[0] == 0.0 && o[1] == 0.0 && o[2] == 0.0 && turn == 0.0f ? null : o;
		if (OrRideLog.ON) {
			OrRideLog.frame(r.geo, ride.rode(), t, at, feet, p.getEyeHeight(), o, turn, p.getViewYRot(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)));
		}
	}

	/**
	 * The strike's table writer ({@code TableWriters.orrery}): the pass's words written ({@code OrTable.write}) over the table that
	 * holds the server's facts past them, and the length the pass reads told to the table (OrTable: the facts lie past the pass's words).
	 */
	public static void table(Look.Table table, Net.StrikeFx fx, float t, boolean prime) {
		Run r = run;
		if (prime || r == null || r.id != fx.id()) {
			return;
		}
		if (r.failed) {
			table.length(0); // (the pass reads no islands rather than words that are not its own)
			return;
		}
		try {
			OrClock.table(t);
			int[] words = table.words();
			int[] ch = new int[3];
			int[] nw = OrTable.write(r.geo, words, t, ch);
			if (nw != words) {
				table.words(nw);
				table.changed(0, OrWords.PASS_LEN);
			} else if (ch[0] < ch[1]) {
				table.changed(ch[0], ch[1]);
			}
			table.length(ch[OrTable.LENGTH]);
		} catch (Throwable e) {
			failed(r, "table", e);
			table.length(0);
		}
	}

	/**
	 * `mcctl orrery [lead start|on|off|alt]`: the way the frame's clock is taken, switched while the game runs (for comparing; the
	 * strike's next frame on); what the driver holds.
	 */
	public static String control(String arg) {
		String[] a = arg.trim().split("\\s+");
		if (a.length >= 2 && a[0].equals("lead") && java.util.List.of("start", "on", "off", "alt").contains(a[1])) {
			mode = a[1];
		}
		return describe() + " mode " + mode;
	}

	/** The clock of the frame last worked out (NaN: none yet); for the tests' per-frame records ({@link #probe}). */
	private static volatile float clockNow = Float.NaN;

	/** TEST ONLY: the strike clock the Orrery's last frame was worked out at, or NaN with none on. */
	public static float clockNow() {
		return run == null ? Float.NaN : clockNow;
	}

	/**
	 * TEST ONLY: what the tests' per-frame record keeps of the hold as a frame ends: the clock, whether the warp and the old land's hold are
	 * on, then the terrain hold's numbers ({@link WorldWarp#holdProbe}: meshes taken or uploaded this frame, the builder's queued jobs and
	 * busy threads, the sections and KiB that wait). Commas, no spaces.
	 */
	public static String probe() {
		Run r = run;
		long[] h = WorldWarp.holdProbe();
		return String.format(Locale.ROOT, "%.3f,%d,%d,%d,%d,%d,%d,%d", r == null ? Float.NaN : clockNow, r != null && r.hold.on() ? 1 : 0, r != null && r.warpWasOn ? 1 : 0,
				h[0], h[1], h[2], h[3], h[4] >> 10);
	}

	/** The islands now (OrClock's measuring), or null with none on. */
	static OrGeo geoNow() {
		Run r = run;
		return r == null ? null : r.geo;
	}

	/** Where the first of the wreck's gears has its hub (world), null with none out: the tests. */
	public static double[] gearsFocus() {
		return gears.focus();
	}

	/** The wreck's gears' run clock now, seconds, NaN with none out: the tests. */
	public static float gearsClock() {
		return gears.out() ? gears.since() : Float.NaN;
	}

	/** Whether an Orrery's strike is on (its islands, warp and pass are held): the tests. */
	public static boolean running() {
		return run != null;
	}

	/** How many of the wreck's gears are out (their boxes given and posed), 0 when none: the tests and the control channel. */
	public static int gearsOut() {
		return gears.gears();
	}

	/** For the control channel (`mcctl orrery`): a line of what the driver holds. */
	public static String describe() {
		Run r = run;
		String tail = String.format(Locale.ROOT, "; riding %d%s; gears out %d%s", ride.island(), ride.active() && viewNow != null ? " (view moved)" : "", gears.gears(),
				gears.out() ? String.format(Locale.ROOT, " (run clock %.2f s)", gears.since()) : "");
		return (r == null ? "orrery: none" : String.format(Locale.ROOT, "orrery: strike %d terrain %s rider %d warp %s %s lead %.1f ms machine %s%s", r.id, r.geo.terrain,
				r.geo.rider, r.warpWasOn, r.hold.describe(), r.lead * 1000f, r.machineReady ? "real" : "stand-in", r.failed ? " FAILED" : "")) + tail;
	}
}
