package dev.orbital.client.warp;

import dev.orbital.OrbitalMod;
import java.util.Arrays;

/**
 * The fork's world warp and terrain hold (horizon.wit's render.set-warp, warp-on, hold-world, hold-world-within), on the client:
 * the entry point the lasers that bend the land call (client/FoldWarp, client/EqClient, the World Eater's frame in StrikeFrame);
 * the rest of this package carries it out in the game's terrain drawing, Sodium's and Distant Horizons'. Every call is safe from
 * the render thread at any time, before any world, and with no warp source set (it then does nothing).
 *
 * How it works, in one place:
 * <ul>
 * <li>The warp's GLSL is translated ahead of time (tools/build_warp.py) and joined to the terrain shaders when the game builds the
 * warp's pipelines ({@link WarpShaders}, {@link WarpRender}): the terrain's own pipelines with that shader, no culling of faces,
 * and a uniform block {@code OrbitalWarp} ({@link #params}) and a sprite table ({@link WarpSprites}). Nothing is built, bound or
 * checked while the warp is off.</li>
 * <li>While on, nothing is culled by where it was: the game's frustum and cave culling and Sodium's frustum, occlusion and
 * block-face culling are left out (mixin/warp).</li>
 * <li>The hold keeps the sections' new meshes from taking their place ({@link WorldHold}).</li>
 * <li>Distant Horizons' far land, past the render distance, takes the same warp through its API ({@link DhWarp}).</li>
 * </ul>
 * Everything is off by default. A failure (a shader that did not compile, text of a shader that was not as expected, a mixin
 * target that is not there) is logged once and the game draws as normal.
 *
 * `copies`: the Earthquake's (its falling trees and the slabs of its lip) are drawn as a second draw of the opaque layers
 * (WarpRender.wantsCopy, copyPass; mixin/warp ChunkSectionsToRenderMixin and SodiumDefaultChunkRendererMixin). The Fold asks for
 * none (its FD_COPIES is 0).
 */
public final class WorldWarp {
	private WorldWarp() {}

	/** How many copies are asked for now (0 while off, or after one failed to draw). */
	public static int copies() {
		return noCopies ? 0 : copies;
	}

	static void noCopies() {
		noCopies = true;
	}

	/** The warps there are (tools/build_warp.py). */
	static final String[] NAMES = {"fold", "worldeater", "earthquake", "orrery"};

	private static volatile String source;
	private static volatile boolean on;
	private static volatile boolean refused;
	private static volatile float[] params = new float[16];
	private static volatile float clock;
	private static volatile int copies;
	private static volatile float radius;
	/** A copy that failed to draw: no more are drawn until the game restarts. */
	private static volatile boolean noCopies;
	private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Logs a failure once (by its `key`) and carries on without the feature it was for. */
	static void failed(String key, String what, Throwable cause) {
		if (LOGGED.add(key)) {
			if (cause != null) {
				OrbitalMod.LOGGER.warn("[warp] {}", what, cause);
			} else {
				OrbitalMod.LOGGER.warn("[warp] {}", what);
			}
		}
	}

	/**
	 * render.set-warp: the warp's source by name, "fold" (mod/shaders/fold_warp.wgsl) or "worldeater" (worldeater_warp.wgsl),
	 * translated ahead of time into the terrain shaders' GLSL by the warp's own build step. Null clears it (and turns it off).
	 */
	public static void set(String name) {
		try {
			gentle = false;
			WarpCull.clear(); // (a laser's zone is its own: the next says its own, or nothing is culled)
			if (name == null) {
				source = null;
				setOn(false);
				// (the mod clearing its pass ends a hold too, showing what waited)
				WorldHold.hold(false);
				return;
			}
			if (!Arrays.asList(NAMES).contains(name)) {
				failed("name:" + name, "no world warp called " + name, null);
				source = null;
				setOn(false);
				return;
			}
			source = name;
		} catch (Throwable t) {
			failed("set", "WorldWarp.set failed", t);
		}
	}

	/**
	 * render.warp-on: on or off. While on, nothing is culled by where it was; `copies` (at most 8) draws the solid sections within
	 * `radius` blocks of (x, y, z) that many more times, each with its number (1 up) as the warp's `copy`.
	 *
	 * The copies are drawn as the opaque layers drawn once more (WarpRender.wantsCopy): with Sodium only its regions the copy's circle
	 * touches (WarpCull.copyTouches, the circle the laser gives WarpCull), with the game's own renderer whole (its indirect draws can't be
	 * cut down here), so the anchor and radius here are kept but not used; the copy's shader leaves out what is not in it. Only the first
	 * copy is drawn (the Earthquake asks for 1).
	 */
	public static void on(boolean on, double x, double y, double z, int copies, float radius) {
		try {
			WorldWarp.copies = Math.max(0, Math.min(8, copies));
			WorldWarp.radius = radius;
			setOn(on);
		} catch (Throwable t) {
			failed("on", "WorldWarp.on failed", t);
		}
	}

	/**
	 * The numbers the warp reads (the post pass's Frame as the fork hands it to the warp: mod_params[0..3] and the clock), for
	 * the strike that set it; the laser's port hands them in each frame, as StrikeShader builds them for its post pass.
	 *
	 * `modParams16` is the warp's `globals.warp[0..3]` (the sixteen floats of render.set-params); its [3] is the strike's clock.
	 * `clock` is kept ({@link #clock}); the warp's `globals.warp[4].w`, the partial tick the fork adds to that clock (times a
	 * tick), is 0 here: the port's clock is continuous each frame already.
	 */
	public static void params(float[] modParams16, float clock) {
		try {
			float[] p = new float[16];
			if (modParams16 != null) {
				System.arraycopy(modParams16, 0, p, 0, Math.min(16, modParams16.length));
			}
			params = p;
			WorldWarp.clock = clock;
		} catch (Throwable t) {
			failed("params", "WorldWarp.params failed", t);
		}
	}

	private static volatile float[] data = new float[0];

	/**
	 * render.set-warp-data: the floats the warp reads as `globals.warp_data` (64 vec4s at most; the rest read 0). The Earthquake's
	 * falling trees and slabs go here in the Rust; the port draws no copies, so it hands none (see EqClient).
	 */
	public static void data(float[] words) {
		data = words == null ? new float[0] : words.clone();
	}

	static float[] data() {
		return data;
	}

	/**
	 * warp_data as a draw from the camera at (camX, camZ) is handed it: the Fold's, with what it works out where the camera is
	 * (FoldRings.atCamera: the land's motion there, which the warp takes off all of it); any other warp's as it was set.
	 */
	static float[] dataAt(double camX, double camZ) {
		float[] d = data;
		if ("fold".equals(source) && d.length >= FoldRings.FLOATS) {
			d = d.clone();
			FoldRings.atCamera(d, params, camX, camZ);
		}
		return d;
	}

	/** render.hold-world: hold the terrain as it is drawn, changed sections shown all at once when it is turned off. */
	public static void holdWorld(boolean on) {
		try {
			WorldHold.hold(on);
		} catch (Throwable t) {
			failed("hold", "WorldWarp.holdWorld failed", t);
		}
	}

	/** Whether meshes that waited for the hold are still to be taken back by the terrain renderer (Sodium's: a frame after the hold lets go). */
	public static boolean holdStillWaiting() {
		return WorldHold.stashPending();
	}

	/** Whether the terrain is held now (false once the hold has ended by itself: its time or memory limit, or the world changed). */
	public static boolean holding() {
		return WorldHold.on();
	}

	/**
	 * TEST ONLY (the tests' per-frame record): the terrain hold's numbers as a frame ends, from the render thread: [0] section meshes the game
	 * took or Sodium was handed to upload since the last call, [1] Sodium's queued build jobs (0 without it), [2] its busy build threads,
	 * [3] the sections whose new mesh waits for the hold, [4] the bytes that wait.
	 */
	public static long[] holdProbe() {
		try {
			return WorldHold.probe();
		} catch (Throwable t) {
			return new long[5];
		}
	}

	/** render.hold-world-within: while held, hold only the sections whose middles lie in these circles: x, z, radius each. */
	public static void holdWorldWithin(double[] xzr) {
		try {
			WorldHold.within(xzr);
		} catch (Throwable t) {
			failed("within", "WorldWarp.holdWorldWithin failed", t);
		}
	}

	// ---- what the game's drawing asks (render thread, and Sodium's culling threads) ----------------------------------------------

	/** True while a warp is set and on (and its shaders have not failed, and no shader pack is in use): the one cheap test every
	 *  hook starts with. */
	public static boolean active() {
		String s = source;
		return on && s != null && !refused && (!shaderPack || s.equals(packReady));
	}

	/**
	 * As {@link #active}, for the far land past the render distance (Distant Horizons', the mod's own): never under a shader pack, which
	 * draws that land with programs no warp is joined to (IrisWarp does the game's chunks only).
	 */
	static boolean activeFar() {
		return !shaderPack && active();
	}

	/** The warp whose programs for the shader pack in use are built (IrisWarp), null when none's are. */
	private static volatile String packReady;

	/** Told each frame under a pack, after IrisWarp's step: the warp that can be drawn under it now, or null. */
	private static void packReady(String name) {
		if (java.util.Objects.equals(name, packReady)) {
			return;
		}
		boolean was = active();
		packReady = name;
		if (was != active()) {
			cullingChanged();
		}
	}

	/** An Iris shader pack is drawing the world (StrikeShader.shaderPackActive, refreshed each frame by {@link #underShaderPack}). */
	private static volatile boolean shaderPack;

	/**
	 * Whether an Iris shader pack is in use, told each frame from the render thread (StrikeShader.render), before the terrain of
	 * the next frame is drawn. While one is, Iris draws the terrain with the pack's own programs, looked up by the pipeline drawn, and has
	 * none for the warp's pipelines (the land came out white and untextured), so the game's are drawn and the warp is joined to the
	 * pack's programs instead (IrisWarp: the Earthquake, the Fold, the World Eater). Until those are built, or where they can't be, the
	 * land stands still, as with the warp off; the hold still holds it. `chosen`: the chosen laser's pass, whose warp is built ahead.
	 */
	public static void underShaderPack(boolean pack, String chosen) {
		if (pack != shaderPack) {
			boolean was = active();
			shaderPack = pack;
			if (was != active()) {
				cullingChanged();
			}
		}
		IrisWarp.frame(pack, chosen);
		String s = source;
		packReady(pack && IrisWarp.ready(s) ? s : null);
		if (pack && on && s != null && !refused && packReady == null && IrisWarp.settled(s) && LOGGED.add("shaderpack:" + s)) {
			OrbitalMod.LOGGER.info("[warp] the {} world warp is left off under this shader pack: the land stands still", s);
		}
	}

	/**
	 * Whether an Iris shader pack is drawing the world now (as last told by {@link #underShaderPack}): the warp's own pipelines are never
	 * drawn then (IrisWarp's programs are), and the Orrery's warp is off, so nothing that moves with its land (a rider's camera, an
	 * entity carried on an island) is of any use while it is.
	 */
	public static boolean inShaderPack() {
		return shaderPack;
	}

	/** How far from where it is any land may be drawn on a frame the laser calls {@link #gentle}. */
	public static final float GENTLE = 64f;
	private static volatile boolean gentle;

	/**
	 * A hint from the laser whose warp is on, each frame: true while no land is drawn more than {@link #GENTLE} blocks from where
	 * it is and none of it is turned over (the Fold before it tears and after its last slam). Far land past the render distance,
	 * which is drawn section by section over thousands of blocks, is then culled as ever, with that much room, and its faces'
	 * backs left out (DhWarp); the game's own chunks are not culled either way. Never set, nothing is assumed.
	 */
	public static void gentle(boolean now) {
		gentle = now;
	}

	static boolean gentle() {
		return gentle;
	}

	private static volatile float farReach;
	private static volatile long farNs;

	/** Far land past the render distance takes the warp this frame (Distant Horizons': DhWarp), reaching `blocks` from the player. */
	static void farLand(float blocks) {
		farReach = blocks;
		farNs = System.nanoTime();
	}

	/**
	 * How far the land under the warp reaches while far land past the render distance takes it too, blocks; 0 when none does (the
	 * land then ends at the game's own render distance). The warps read it as the fork's fog (the Fold: where the land's end comes
	 * round the tube), and the Fold's pass is told the same (StrikeShader), as Horizon tells both its far terrain's reach.
	 */
	public static float farReach() {
		return active() && System.nanoTime() - farNs < 250_000_000L ? farReach : 0f;
	}

	/** The warp's name, or null. */
	public static String source() {
		return source;
	}

	/** The warp's parameters (callers only read). */
	static float[] params() {
		if (dev.orbital.client.OrClock.ON) {
			dev.orbital.client.OrClock.read(params[3]); // (TEST ONLY: which clock each draw read)
		}
		return params;
	}

	/** For measuring (GpuFrames' trace): the strike's clock as the warp was last handed it (params[3]). */
	public static float paramsClock() {
		return params[3];
	}

	/** The clock `params` was given. */
	static float clock() {
		return clock;
	}

	static float radius() {
		return radius;
	}

	/** The warp's shaders cannot be built (logged once by the caller): the game draws as normal from here on. */
	/** Whether the warp gave up (a failure): its pipelines are then not built ahead either. */
	static boolean refused() {
		return refused;
	}

	/** Every warp there is, by name (as `set` takes them). */
	static String[] names() {
		return NAMES.clone();
	}

	static void refuse() {
		boolean was = active();
		refused = true;
		if (was) {
			cullingChanged();
		}
	}

	private static void setOn(boolean now) {
		boolean was = active();
		on = now;
		if (was != active()) {
			cullingChanged();
		}
	}

	/** For measuring (`mcctl warpcull zone on|off`): the zone switched on or off. */
	public static void zoneSwitched() {
		zoneChanged();
	}

	/** The laser's zone changed (WarpCull): what Sodium culls and its cached draw lists change with it while the warp is on. */
	static void zoneChanged() {
		if (active()) {
			cullingChanged();
		}
	}

	/**
	 * Sodium's frustum culling answers differently now (FoldCull's bound changed): it culls again at the next frame. Its cached draw
	 * lists (which faces of a section are drawn) stay as they are. Render thread.
	 */
	public static void recull() {
		try {
			if (active()) {
				WarpGame.recull();
			}
			if (active() && dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
				WarpSodium.recull();
			}
		} catch (Throwable t) {
			failed("recull", "the terrain's culling could not be told the warp's bound changed", t);
		}
	}

	/** The game's and Sodium's culling answer differently now: make them look again. */
	private static void cullingChanged() {
		try {
			WarpGame.cullingChanged();
			if (dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
				WarpSodium.cullingChanged();
			}
		} catch (Throwable t) {
			failed("culling", "the terrain's culling could not be told the warp changed", t);
		}
	}
}
