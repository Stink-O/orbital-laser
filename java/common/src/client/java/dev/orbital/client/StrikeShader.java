package dev.orbital.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.Net;
import dev.orbital.OrbitalMod;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;

/**
 * The strikes' screen passes on the client: each laser's pass (the Horizon version's WGSL, translated to GLSL by
 * tools/build_shader.py: shaders/post/NAME.fsh, and for QUALITY FAST NAME_half/NAME_join) drawn over the world's picture after the
 * level, with the fork's Frame uniform (the camera, the sun, the sixteen params lib.rs sets) and the strike's table (`mod_data`,
 * an integer texture here). The server says when a strike begins (begin), its table (setData, putWords) and its clock (clock, which
 * the picture keeps to). Rust: the fork's mod pass (horizon-client) and lib.rs's `pass_of` and `frame`.
 *
 * <p>This class is the strikes' registry and the frame's loop, and the public face of the rest; each job is a class of its own:
 * <ul>
 * <li>client/fx/Looks: which pass each laser draws and everything else that is a laser's own (one entry a laser; passes.txt);</li>
 * <li>LiveStrike: a strike being drawn, its clock and its table on the card;</li>
 * <li>StrikePasses: the pipelines, their recipe, what is asked of ShaderWarmup and when, what stays built;</li>
 * <li>StrikeDepth: the depth and projection the passes are handed (Distant Horizons' merge, the far ground);</li>
 * <li>StrikeDraw: one strike's draw and the pictures strikes share; StrikeFrame: its Frame block;</li>
 * <li>StrikePrime: each pipeline drawn once ahead of its strike.</li>
 * </ul>
 *
 * <p>Callers: OrbitalClient and NetClient (begin, setData, putWords, clock, clearAll), ClientEvents.LEVEL_END_MAIN (render),
 * GameRendererMixin (renderLate, captureProjection), ShaderWarmup (wantChosen, chosenBuilt), the warps (PRIME, chosenBuilt,
 * heldClock), OrbitalCtl, LaserResidency, and the client game tests (lastTick, farGround, depthTap; StrikePassClockMixin times `run`).
 */
public final class StrikeShader {
	private StrikeShader() {}

	/** A table may not grow past this many words (64 MB): a guard against a corrupt packet. */
	private static final int MAX_WORDS = 1 << 24;

	/** The strikes being drawn, in the order they began (drawn in that order, the newest last). */
	private static final List<LiveStrike> ACTIVE = new ArrayList<>();
	/** The strikes that are on, by the server's id for them (Net.StrikeFx.id): the words of a table name their strike by it. */
	private static final Map<Integer, LiveStrike> BY_ID = new HashMap<>();
	/** The table that came for the coming strike (setData), handed to it as it begins. */
	private static int[] pendingData;

	/** When a strike was last being drawn (System.nanoTime; 0: none yet this game): SectionCatchUp works for a while after it. */
	private static volatile long lastActiveNs;

	public static long lastActiveNs() {
		return lastActiveNs;
	}

	/** Whether a strike is being drawn now (the render thread). */
	public static boolean anyActive() {
		return !ACTIVE.isEmpty();
	}

	static void say(String text) {
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "[shader] {}", text); // (the log only: nothing is written to the player's chat)
	}

	// ---- what the server says (OrbitalClient, NetClient) ------------------------------------------------------------------------

	/** The table for the coming strike (the table-reading passes'), sent just before its StrikeFx. */
	public static void setData(int[] words) {
		pendingData = words != null && words.length > 0 ? words : null;
	}

	/**
	 * Words of strike `id`'s table, from word `index` on (Net.StrikeWords, the server's Plan.Words), the words past them kept;
	 * the table grows to hold them. Re-uploaded before the strike's next draw.
	 */
	public static void putWords(int id, int index, int[] words) {
		LiveStrike a = BY_ID.get(id);
		if (a == null || words == null || index < 0 || (long) index + words.length > MAX_WORDS) {
			return; // (a strike that is over, or one that was never announced here)
		}
		int need = index + words.length;
		if (a.words == null) {
			a.words = new int[need];
		} else if (a.words.length < need) {
			a.words = java.util.Arrays.copyOf(a.words, need);
		}
		System.arraycopy(words, 0, a.words, index, words.length);
		// (the words that name block sprites, which the server leaves 0: BlockAtlas fills them where they lie in what just came)
		int[] packed = BlockAtlas.pack(a.fx.laser(), a.words, index, need);
		a.changed(Math.min(index, packed[0]), Math.max(need, packed[1]));
	}

	/** The server's clock for strike `id` (Net.StrikeClock): `tick` ticks in (under 0 for the Fold's lead), or ENDED when it has ended (its picture goes). */
	public static void clock(int id, int tick) {
		for (var it = ACTIVE.iterator(); it.hasNext();) {
			LiveStrike a = it.next();
			if (a.fx.id() != id) {
				continue;
			}
			if (tick == Net.StrikeClock.ENDED) {
				endWarp(a);
				a.drop();
				it.remove();
				BY_ID.remove(id);
			} else {
				long now = System.nanoTime();
				a.time.server(tick, now);
				StrikeClock.traceTick(now, id, tick);
			}
		}
	}

	/** A strike begins (Net.StrikeFx): its pass draws from the next frame, with the table that came just before it. */
	public static void begin(Net.StrikeFx payload) {
		if (pendingData != null) {
			BlockAtlas.pack(payload.laser(), pendingData, 0, pendingData.length);
		}
		LiveStrike a = new LiveStrike(payload, pendingData);
		LiveStrike old = BY_ID.put(payload.id(), a);
		if (old != null) {
			endWarp(old);
			old.drop();
			ACTIVE.remove(old);
		}
		ACTIVE.add(a);
		if (NlClient.is(payload)) {
			NlClient.begin(payload);
		}
		switch (a.warp()) {
			case FOLD -> FoldWarp.begin(payload.id());
			case EARTHQUAKE -> EqClient.begin(payload);
			case ORRERY -> OrClient.begin(payload);
			case WORLD_EATER -> {
				dev.orbital.client.warp.WorldWarp.set("worldeater");
				a.weWarp = true;
			}
			case NONE -> {
			}
		}
		pendingData = null;
		Prof.mark("strike " + a.passName());
		say("strike " + payload.id() + " (" + a.passName() + ") begins; " + ACTIVE.size() + " on");
	}

	/** Every strike's picture ends now (`/orbital stop`: Net.StopFx), and the worlds' warps with them. */
	public static void clearAll() {
		for (LiveStrike a : ACTIVE) {
			endWarp(a);
			a.drop();
		}
		ACTIVE.clear();
		BY_ID.clear();
		pendingData = null;
		NlClient.clear();
		OrClient.clear(); // (the Orrery's boxes and rubble outlive its strike: leaving the world and /orbital stop end them)
		say("every strike's picture ended");
	}

	/**
	 * The World Eater's world warp on its strike's account: set when the strike begins (lib.rs sets it as it fires), off and cleared when
	 * it ends or is stopped.
	 */
	private static void endWarp(LiveStrike a) {
		if (a.warp() == Look.Warp.WORLD_EATER && a.weWarp) {
			a.weWarp = false;
			dev.orbital.client.warp.WorldWarp.on(false, 0, 0, 0, 0, 0f);
			dev.orbital.client.warp.WorldWarp.set(null);
		}
	}

	/** The newest strike's clock in whole ticks as its pass has it (under 0 in the Fold's lead; Integer.MIN_VALUE with none on): the client test's. */
	public static int lastTick() {
		return ACTIVE.isEmpty() ? Integer.MIN_VALUE : ACTIVE.get(ACTIVE.size() - 1).shownTick();
	}

	/** Whether any strike is being drawn (or a table waits for one): NetClient's leaving a world. */
	static boolean anyOn() {
		return !ACTIVE.isEmpty() || pendingData != null;
	}

	/** The strikes being drawn, as `laser@clock` (OrbitalCtl's state); none: "none". */
	static String describe() {
		if (ACTIVE.isEmpty()) {
			return "none";
		}
		StringBuilder b = new StringBuilder();
		for (LiveStrike a : ACTIVE) {
			b.append(b.isEmpty() ? "" : ",").append(a.fx.laser()).append('@').append(String.format(java.util.Locale.ROOT, "%.2f", a.clock()));
		}
		return b.toString();
	}

	// ---- switches and test hooks --------------------------------------------------------------------------------------------------

	/**
	 * Measuring only (`mcctl foldcull hold T`, `hold off`): every strike's picture and warp drawn at clock T, whatever the server's
	 * clock, so that the same frame can be drawn again and again (the culling and the warp's variants compared on one picture). NaN: off.
	 */
	public static volatile float heldClock = Float.NaN;

	/** TEST ONLY: set, it is handed the next frame's pass depth and its projection, once (a strike must be on). */
	public static volatile java.util.function.BiConsumer<GpuTextureView, Matrix4f> depthTap;

	/**
	 * `-Dorbital.farground=off` (or a test setting it false): the passes read the game's depth past the render distance as it is,
	 * sky, as before 2026-11-24 (StrikeDepth.mergeGround).
	 */
	public static volatile boolean farGround = !"off".equals(System.getProperty("orbital.farground"));

	static final boolean DH_LOADED = dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons");

	/** Whether each pipeline is drawn once ahead of its strike (`-Dorbital.prime=off`: not): StrikePrime. */
	public static final boolean PRIME = StrikePrime.PRIME;

	// ---- the frame ------------------------------------------------------------------------------------------------------------------

	/**
	 * The start of every frame, before the level draws anything (GameRendererMixin, the head of {@code GameRenderer.render}): the
	 * Orrery's frame taken here, once, at the frame's own clock. The game draws its terrain (the islands, moved by the world warp) and
	 * the machine's boxes before the strike passes, so what is handed them at the END of a frame only shows in the next frame's, which
	 * made it a guess at that frame's length. Here the strike's picture clock is moved on for this frame (StrikeClock: smooth, steered to
	 * the server's, once a frame) and the Orrery's warp, boxes and rubble set from it; the passes' loop then keeps that clock and
	 * does not move it on or take the frame again ({@code LiveStrike.passFramed}). The other lasers' clocks stay as they were:
	 * moved on in the passes' loop. {@code -Dorbital.orrery.lead=on} leaves this out (OrClient.startMode).
	 */
	public static void frameStart() {
		LoadScreen.frame(); // (the chosen laser loaded while a world's loading screen is up)
		OrClock.frameHead();
		OrClient.frameEvery(); // (the wreck's gears, strike or none)
		dev.orbital.client.copy.CopyClient.frameStart(); // (the Orrery's saved copy of the land: meshes taken in and shown, strike or none)
		if (!ACTIVE.isEmpty()) {
			lastActiveNs = System.nanoTime();
		}
		dev.orbital.client.warp.SectionCatchUp.frame(); // (the land a strike changed, built again where the game would wait for it to be looked at)
		StrikeClouds.frame(!ACTIVE.isEmpty());
		if (ACTIVE.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		for (int i = 0; i < ACTIVE.size(); i++) {
			LiveStrike a = ACTIVE.get(i);
			if (NlClient.is(a.fx)) {
				// (the Naughty List's sleigh and all that flies: drawn with the world, so posed before it)
				a.frame(now, net.minecraft.client.Minecraft.getInstance().isPaused());
				a.startedFrame = true;
				NlClient.frame(a.fx, a.clock(), a.words());
			}
		}
		boolean start = OrClient.startMode(now);
		OrClock.mode(!start);
		if (!start) {
			return;
		}
		boolean paused = net.minecraft.client.Minecraft.getInstance().isPaused();
		for (int i = 0; i < ACTIVE.size(); i++) {
			LiveStrike a = ACTIVE.get(i);
			if (a.warp() != Look.Warp.ORRERY) {
				continue;
			}
			Object sp = Prof.begin("or.frame");
			a.frame(now, paused);
			a.startedFrame = true;
			OrClient.frameAtStart(a.fx, a.clock(), a);
			Prof.end(sp);
		}
	}

	/** The projection the level is drawn with this frame (GameRendererMixin): StrikeDepth. */
	public static void captureProjection(Matrix4f projection) {
		StrikeDepth.captureProjection(projection);
	}

	/** Iris's API (IrisApi.getInstance().isShaderPackInUse()), found once by reflection: there is no Iris on the class path at build time. */
	private static java.lang.reflect.Method irisInUse;
	private static Object irisApi;
	private static boolean irisChecked;

	/**
	 * Whether an Iris shader pack is drawing the world now. Its picture is laid over the screen after the level, over passes drawn
	 * there, so with one on the passes are drawn after it (renderLate); and the world warps stand aside under it (WorldWarp).
	 */
	public static boolean shaderPackActive() {
		if (!irisChecked) {
			irisChecked = true;
			try {
				Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				irisApi = api.getMethod("getInstance").invoke(null);
				irisInUse = api.getMethod("isShaderPackInUse");
				OrbitalMod.LOGGER.info("orbital: Iris is here: under a shader pack the strike passes are drawn after its picture");
			} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
				irisInUse = null; // (no Iris, or another API: no shader pack as far as the passes know)
			}
		}
		if (irisInUse == null) {
			return false;
		}
		try {
			return (Boolean) irisInUse.invoke(irisApi);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
	}

	/** The passes after the level (ClientEvents.LEVEL_END_MAIN), unless a shader pack is on (then renderLate). */
	public static void render(net.minecraft.client.renderer.GameRenderer gameRenderer, net.minecraft.client.renderer.state.level.LevelRenderState levelState) {
		Object sp = Prof.begin("warmup.frame");
		ShaderWarmup.frame();
		Prof.end(sp);
		// (the world warp's end of frame first: outside every render pass, as it must be; under a shader pack its programs there are built: IrisWarp)
		boolean pack = shaderPackActive();
		dev.orbital.client.warp.WorldWarp.underShaderPack(pack, pack ? StrikePasses.chosenPass() : null);
		sp = Prof.begin("warp.frameEnd");
		dev.orbital.client.warp.WarpRender.frameEnd();
		dev.orbital.client.copy.CopyClient.frameEnd();
		Prof.end(sp);
		if (pack) {
			dev.orbital.client.farland.FarLand.underShaderPack(); // [farland] (none under a pack: gone at once, its fog with it)
			return; // (drawn after the pack's picture instead: renderLate)
		}
		// [farland] (the far land past the render distance, before the passes: client/farland, off by default; the level's projection
		// in the game's own depth range, so that on a Mac too it bobs with the land as the player walks: it was left out there, 2026-12-12)
		dev.orbital.client.farland.FarLand.frame(gameRenderer.mainRenderTarget(), levelState.cameraRenderState,
				StrikeDepth.haveLevelProjection ? new Matrix4f(StrikeDepth.levelProjectionGame) : null);
		run(gameRenderer.mainRenderTarget(), levelState.cameraRenderState);
	}

	/**
	 * Before the game's terrain (mixin/FarFoldEarlyMixin, LevelRenderer.prepareTranslucents, no render pass open): the Fold's grid over the
	 * far land drawn early, for the seam's crossfade (FarLand.beforeTerrain). Nothing under a shader pack.
	 */
	public static void beforeTerrain(net.minecraft.client.renderer.state.level.CameraRenderState cam) {
		if (shaderPackActive()) {
			return;
		}
		dev.orbital.client.farland.FarLand.beforeTerrain(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget(), cam,
				StrikeDepth.haveLevelProjection ? new Matrix4f(StrikeDepth.levelProjectionGame) : null);
	}

	/** With an Iris shader pack on: the passes over its finished picture (GameRendererMixin, at render3dHud). Nothing without one. */
	public static void renderLate(net.minecraft.client.renderer.GameRenderer gameRenderer, CameraRenderState cam) {
		if (!shaderPackActive()) {
			return;
		}
		dev.orbital.client.warp.FoldFar.primeAhead(); // [nodh] (its programs drawn once ahead: FarLand.frame does it without a pack)
		// [farland] (under a pack, only the Fold's grid standing in for the land past the render distance: FarLand.packGrid; else nothing)
		if (dev.orbital.client.warp.FoldFar.underPack && dev.orbital.client.warp.FoldFar.covers()
				&& ("fold".equals(dev.orbital.client.warp.WorldWarp.source()) || dev.orbital.client.warp.FoldFar.inUse())) { // (and once more after the Fold, to let the grid go)
			dev.orbital.client.farland.FarLand.frame(gameRenderer.mainRenderTarget(), cam,
					StrikeDepth.haveLevelProjection ? new Matrix4f(StrikeDepth.levelProjectionGame) : null);
		}
		LateView.with(cam.viewRotationMatrix, dev.orbital.client.render.OrGpuRender::drawLate); // (and the boxes of blocks, the same)
		LateView.with(cam.viewRotationMatrix, dev.orbital.client.debris.DebrisRender::drawLate); // (before the passes: they go over it, as they do without a pack)
		run(gameRenderer.mainRenderTarget(), cam);
	}

	/** The frame's strike work: a pipeline primed, then every strike drawn (timed as a whole by the client test's StrikePassClockMixin). */
	private static void run(RenderTarget main, CameraRenderState cam) {
		int primedBefore = StrikePrime.count();
		StrikePrime.some(main, cam, !ACTIVE.isEmpty());
		LoadBudget.frameEnd(); // (this frame's loading work is done: the next frame's ticks have a hand-over of their own)
		if (ACTIVE.isEmpty()) {
			SafeMode.strikes("");
			LiveStrike.freeUpload();
			StrikeDraw.freeTargetsIdle(StrikePrime.count() != primedBefore);
			return;
		}
		StrikeDraw.lastStrikeNs = System.nanoTime();
		if (SafeMode.strikesDue()) {
			// (the session marker's strikes under way, twice a second: SafeMode)
			StringBuilder sb = new StringBuilder();
			for (LiveStrike a : ACTIVE) {
				sb.append(sb.isEmpty() ? "" : ",").append(a.passName()).append('@').append(String.format(java.util.Locale.ROOT, "%.1f", a.clock()));
			}
			SafeMode.strikes(sb.toString());
		}
		GpuSpans.begin("passes");
		GpuFrames.passStart();
		Object sp = Prof.begin("passes");
		try {
			runPasses(main, cam);
		} finally {
			Prof.end(sp);
			GpuFrames.passEnd();
			GpuSpans.end("passes");
		}
	}

	private static void runPasses(RenderTarget main, CameraRenderState cam) {
		// (each strike's picture clock moved on once for the frame: StrikeClock)
		long now = System.nanoTime();
		boolean paused = net.minecraft.client.Minecraft.getInstance().isPaused();
		for (LiveStrike a : ACTIVE) {
			// (the Orrery's was moved on at the start of the frame, before its terrain was drawn: frameStart)
			a.passFramed = a.startedFrame;
			a.startedFrame = false;
			if (!a.passFramed) {
				a.frame(now, paused);
			}
		}
		// (a strike whose end never came, its clock past its length and some: its picture goes)
		for (int i = ACTIVE.size() - 1; i >= 0; i--) {
			LiveStrike a = ACTIVE.get(i);
			if (a.clock() > a.fx.length() + 6f) {
				endWarp(a);
				a.drop();
				ACTIVE.remove(i);
				BY_ID.remove(a.fx.id(), a);
			}
		}
		Object sp = Prof.begin("atlas");
		StrikeDraw.atlasFrame(ACTIVE);
		Prof.end(sp);
		// the depth and projection the passes are handed this frame: the game's, or with Distant Horizons' far terrain folded in
		StrikeDepth.prepare(main, cam, ACTIVE);
		// (a test asking to see the depth the passes are handed this frame, and the projection it is in: ClientStrikeTest's depth
		// pictures)
		java.util.function.BiConsumer<GpuTextureView, Matrix4f> tap = depthTap;
		if (tap != null) {
			depthTap = null;
			tap.accept(StrikeDepth.passDepth, new Matrix4f(StrikeDepth.projection(cam)));
		}
		int slot = 0;
		for (LiveStrike a : new ArrayList<>(ACTIVE)) {
			if (a.warp() == Look.Warp.FOLD) {
				// (the Fold's world warp is driven by its clock, whether or not its pass draws)
				float ft = a.clock();
				sp = Prof.begin("fold.frame");
				FoldWarp.frame(a.fx, StrikeFrame.foldParams(a, ft), a.shownTick(), ft, a.fx.arrival() == 1);
				Prof.end(sp);
			}
			if (a.warp() == Look.Warp.EARTHQUAKE) {
				// (the Earthquake's world warp, hold and walk are driven by its clock, whether or not its pass draws)
				sp = Prof.begin("eq.frame");
				a.eq = EqClient.frame(a.fx, a.shownTick(), a.clock(), !ClientState.shadow);
				Prof.end(sp);
			}
			if (a.warp() == Look.Warp.ORRERY) {
				// (the Orrery's world warp, hold, boxes and rider are driven by its clock, whether or not its pass draws)
				// (taken already at the start of this frame, unless that hook did not apply or the old way is asked for: OrClient)
				if (!a.passFramed) {
					sp = Prof.begin("or.frame");
					OrClient.frame(a.fx, a.shownTick(), a.clock(), a, cam);
					Prof.end(sp);
				}
			}
			StrikePasses.Pass known = StrikePasses.PASSES.get(a.passName());
			if (known != null && known.failed) {
				continue; // (its pass did not compile: switched off for the session)
			}
			try {
				sp = Prof.begin("draw");
				StrikeDraw.draw(main, cam, a, slot++, false);
				if (GlDiag.ON) {
					GlDiag.after("the " + a.passName() + " pass's first frame drawn");
				}
				Prof.end(sp);
				a.errors = 0;
			} catch (Throwable e) {
				StrikePasses.Pass p = StrikePasses.pass(a.passName());
				if (String.valueOf(e.getMessage()).contains("did not compile")) {
					p.failed = true;
					// (its strikes are not drawn this session: readyOrWait's word for a shader the driver refused)
					OrbitalMod.LOGGER.error("orbital: the {} pass is switched off: {}", p.name, e.getMessage());
					SafeMode.event("the " + p.name + " pass did not compile: switched off");
				} else {
					a.errors++;
					// (the first failure logged with its trace; then counted, and a strike that keeps failing given up)
					if (a.errors == 1) {
						OrbitalMod.LOGGER.error("orbital: the " + p.name + " pass failed to draw a frame", e);
						SafeMode.event("the " + p.name + " pass failed to draw a frame: " + e);
					}
					if (a.errors >= 60) {
						OrbitalMod.LOGGER.error("orbital: the {} strike is not drawn any more: its pass failed {} frames in a row", p.name, a.errors);
						SafeMode.event("gave up drawing a " + p.name + " strike");
						a.drop();
						ACTIVE.remove(a);
						BY_ID.remove(a.fx.id(), a);
					}
				}
			}
		}
	}

	// ---- for LaserResidency: what is on screen and what the tables hold (the pipelines themselves: StrikePasses) ---------------

	/** The passes with a strike on screen now (never let go). Render thread. */
	static java.util.Set<String> passesOnScreen() {
		java.util.Set<String> out = new java.util.HashSet<>();
		for (LiveStrike a : ACTIVE) {
			out.add(a.passName());
		}
		return out;
	}

	/** What each strike on holds on the card for its table (bytes): DATA_WIDTH words a row, 4 bytes a word. */
	static long tableBytes() {
		long b = 0;
		for (LiveStrike a : ACTIVE) {
			b += 4L * LiveStrike.DATA_WIDTH * a.rows;
		}
		return b;
	}
}
