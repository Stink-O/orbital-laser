package dev.orbital.client.warp;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingEngine;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;

/**
 * Distant Horizons' far land under the world warp: while a warp is on, its LODs go through the same `world_warp` and
 * `world_fragment` as the game's own chunks, so the land past the render distance moves with the land inside it (Horizon's far
 * terrain takes the warp the same way). Only touched when Distant Horizons is loaded (its API is compile-only).
 *
 * How, all of it through Distant Horizons' public API (DhApi.overrides, DhApi.events), nothing of its insides:
 * <ul>
 * <li>Its terrain shader program can be overridden (IDhApiShaderProgram). Ours is its own shader, read from its jar, with the
 * warp's translated GLSL joined to it ({@link WarpShaders#dhVertex}, {@link WarpShaders#dhFragment}), drawing its vertex format.
 * It is bound only while a warp is on and its program is built; off, Distant Horizons draws with its own, untouched.</li>
 * <li>Its frustum culling can be overridden (IDhApiCullingFrustum): while the warp is on nothing is culled by where it was, as
 * with the game's chunks, and its faces' backs are drawn (the Fold shows the land from under).</li>
 * <li>Its program's settings (the clip near the real chunks, dithering, noise, anti-aliasing jitter) are read back from its own
 * program while that one draws, so ours draws the same land the same way the moment it takes over.</li>
 * </ul>
 * Only its OpenGL renderer (the one it uses whenever Iris is installed) has a program to override; its Blaze renderer's far land
 * stays where it is. Under a shader pack the warp is off altogether (WorldWarp.underShaderPack), so this is too.
 *
 * The far land's depth, which the strike passes read (DhDepth), is written by the same draw, so it moves with it.
 *
 * <p>This class is the warp's life with Distant Horizons: its events bound, which program draws each frame (the warp's, the Fold's
 * ripple, far and phase programs, FoldNative's grid), priming, measuring, and the settings read back from its own program. The
 * program itself is {@link DhWarpProgram}, the culling {@link DhWarpCull} (split out in the refactor's wave 2, 2026-12-04).
 *
 * `/orbital dhwarp on|off|all` (not kept; `-Dorbital.dhwarp=`): `off` leaves its land still, as before; `all` also moves it under
 * a warp that leaves far land where it is (the Earthquake's, as Horizon's does: its land there is not cut, and moved by the plates
 * its big faces tear along the faults), for looking at.
 */
public final class DhWarp {
	private DhWarp() {}

	/** "on", "off" or "all" (see the class comment). */
	public static volatile String mode = System.getProperty("orbital.dhwarp", "on");
	/**
	 * The most of its land a warp is told of, blocks from the player (`-Dorbital.dhwarp.reach=`). The Fold rolls up all the land it
	 * is told of, and every vertex of it goes through its warp: what the frame costs goes with this.
	 */
	public static volatile float reachCap = Float.parseFloat(System.getProperty("orbital.dhwarp.reach", "4096"));
	/** For measuring (`mcctl dhwarp plain V F`): 1 leaves the warp's vertex work, or its pixels' work, out of its land. */
	public static volatile float plainV, plainF;
	/** Measuring only (`mcctl dhwarp noclip on`): its clip near the real chunks off in the warp's programs (Fold round 2, `blend`: the hole). */
	public static volatile boolean noClip;
	/** This frame binds the Fold's program only to read FoldNative's field ahead: every bit of the warp's work off (`orbPlain` 1, 1). */
	static boolean readAhead;
	/**
	 * Its clip near the real chunks tested before the warp's paint (WarpShaders.dhFragment): the same pixels, those it drops not
	 * painted first. `-Dorbital.dhwarp.earlyclip=off` (or `mcctl foldcull earlyclip off`): after, as before.
	 */
	public static volatile boolean earlyClip = !"off".equals(System.getProperty("orbital.dhwarp.earlyclip"));
	/** For measuring (`mcctl dhwarp backs on|off|auto`): its faces' backs always drawn under a warp, never, or as the warp needs. */
	public static volatile String backsMode = "auto";
	/** Whether its land the warp can't have moved is still culled by its own frustum (`-Dorbital.dhwarp.cull=off`: nothing is). */
	public static volatile boolean cullFar = !"off".equals(System.getProperty("orbital.dhwarp.cull"));
	/**
	 * The seal against the cracks (WarpShaders.dhVertex's orbSeal): its water's quads and the rest's pushed out over their neighbours by
	 * this many blocks for every 1,000 they lie from the player (`-Dorbital.dhwarp.seal=WATER,LAND`, `mcctl dhwarp seal W L`).
	 */
	public static volatile float sealWater = seal(0), sealLand = seal(1);
	/**
	 * And at most this many of the buffer's own cells (its width / 64): the corner of a one-cell quad by the shore pushed out 8 blocks
	 * made it 17 wide, and the water's overlap cost the swell's frame 6 ms (`-Dorbital.dhwarp.seal=W,L,CELLS`, `mcctl dhwarp seal W L CELLS`).
	 */
	public static volatile float sealCells = seal(2);
	/** Its rate now (the Fold's clock: from the swell, where its land starts to bend), set each frame. */
	static float sealNow;
	/** The buffer's widest a cell, blocks, when it isn't known. */
	static final float SEAL_NO_CAP = 1.0e6f;

	private static float seal(int i) {
		// (ON by default, 2026-12-01: the dark lines seen in play over the swell's water; `-Dorbital.dhwarp.seal=0,0` for the old picture)
		String[] a = System.getProperty("orbital.dhwarp.seal", "8,0,1").split(",");
		float[] or = {8f, 0f, 1f};
		return i < a.length ? Float.parseFloat(a[i]) : or[i];
	}

	/** The seal's cap for a buffer at (x, z) (relative to the camera), blocks: `sealCells` of its cells. */
	static float sealCap(float x, float z) {
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Integer w = WIDTHS.get(key(Math.round(x + cam.x), Math.round(z + cam.z)));
		return w == null || sealCells <= 0f ? SEAL_NO_CAP : w / 64f * sealCells;
	}

	/** Measuring only (`-Dorbital.dhwarp.debug=on`, `mcctl dhwarp debug N`): WarpShaders.DEBUG's paints, 6 its land as lines. */
	public static volatile int debugMode;

	static final String VERT = "assets/distanthorizons/shaders/terrain/gl/vert.vert";
	static final String FRAG = "assets/distanthorizons/shaders/terrain/gl/frag.frag";
	/** Above an override another mod bound at the default (10), which stays bound: the highest is the one used. */
	static final int PRIORITY = 12;

	static final Map<String, DhWarpProgram> PROGS = new HashMap<>();
	/** The Fold's grid programs (FoldNative), by the warp program they draw with. */
	private static final Map<String, DhWarpProgram> GRID = new HashMap<>();
	private static boolean gridPrimed;
	/** The Fold's ripple program's name (tools/build_warp.py's `foldripple`), and its program for land wholly FAR from the target. */
	static final String RIPPLE = "foldripple", FARP = "foldfar";
	/** The Fold's smaller programs: the ripples' two and its later phases' (FoldPhase). */
	private static final String[] FOLD_PARTS;
	static {
		FOLD_PARTS = new String[2 + FoldPhase.NAMES.length];
		FOLD_PARTS[0] = RIPPLE;
		FOLD_PARTS[1] = FARP;
		System.arraycopy(FoldPhase.NAMES, 0, FOLD_PARTS, 2, FoldPhase.NAMES.length);
	}
	/** How far from the target a buffer of far land must lie, all of it, for `foldfar` (build_warp.py's FOLD_FAR_*: 650). */
	private static final double FAR = 650.0;
	/**
	 * Fold round 2, `after`: the clip near the real chunks tested before the warp's paint in `foldafter` too (after the reveal), as in the
	 * ripples' programs: the same pixels (the after phase's pixels take no derivative but the land's place, as the ripples'); those under the
	 * real chunks no longer painted first. `-Dorbital.dhwarp.afterclip=off`: as before.
	 */
	public static final boolean AFTER_CLIP = !"off".equals(System.getProperty("orbital.dhwarp.afterclip"));

	/** Whether warp `warp`'s program for its land is built with its clip first (WarpShaders.dhFragment's `clipFirst`, and orbKeep). */
	static boolean clipFirst(String warp) {
		return RIPPLE.equals(warp) || FARP.equals(warp) || (AFTER_CLIP && FoldPhase.NAMES[FoldPhase.AFTER].equals(warp));
	}

	/** The far program for land FAR out while the land ripples (`-Dorbital.dhwarp.far=off`, `mcctl foldcull far off`: not used). */
	public static volatile boolean farOn = !"off".equals(System.getProperty("orbital.dhwarp.far"));

	/**
	 * Each section's width by its least corner, as Distant Horizons' culling asks about them (the widest asked of a corner: a section
	 * and its first child share one): so that as it draws a buffer, which it says only where it starts, the program can tell how far
	 * out all of it lies. Render thread.
	 */
	private static final java.util.HashMap<Long, Integer> WIDTHS = new java.util.HashMap<>();
	static int farBuffers, nearBuffers, lastFar, lastNear;

	private static long key(long x, long z) {
		return (Math.floorDiv(x + 8, 16) << 32) ^ (Math.floorDiv(z + 8, 16) & 0xffffffffL);
	}

	static void widthAt(int x, int z, int w) {
		if (WIDTHS.size() > 50_000) {
			WIDTHS.clear();
		}
		WIDTHS.merge(key(x, z), w, Math::max);
	}
	/** The warps asked for before Distant Horizons said which renderer it draws with. */
	private static final Set<String> WANTED = new LinkedHashSet<>();
	private static DhWarpProgram bound;
	private static boolean registered;
	/** Whether its renderer is the OpenGL one: null until it has said. */
	private static Boolean openGl;
	private static int frame;
	static int jitter;
	private static boolean saidOn;

	/** What Distant Horizons' own program was last drawn with (read back from it: {@link #sample}). */
	private static boolean sampled;
	static int dither = 1, noiseOn = 1, noiseSteps = 4, noiseDropoff = 1024, whiteWorld;
	static float noiseIntensity = 0.05f, earthRadius, micro = 0.01f, frameMod8 = -1f;

	public static void register() {
		try {
			DhApi.events.bind(DhApiBeforeRenderEvent.class, new DhApiBeforeRenderEvent() {
				@Override
				public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> e) {
					frame();
				}
			});
			DhApi.events.bind(DhApiAfterRenderEvent.class, new DhApiAfterRenderEvent() {
				@Override
				public void afterRender(DhApiEventParam<Void> e) {
					counted();
				}
			});
			DhApi.events.bind(DhApiBeforeRenderPassEvent.class, new DhApiBeforeRenderPassEvent() {
				@Override
				public void beforeRender(DhApiEventParam<DhApiRenderParam> e) {
					sample(e.value);
				}
			});
			registered = true;
		} catch (Throwable t) {
			WorldWarp.failed("dh:register", "Distant Horizons found but its API could not be bound: its far land stays still under a world warp", t);
		}
	}

	/**
	 * Lets warp `name`'s built programs for Distant Horizons' land go (dev.orbital.client.LaserResidency; the Fold's parts with it),
	 * never while it is the warp on: `want` builds them again (from the programs kept on disk) when its laser is chosen again.
	 * Returns how many went. Render thread.
	 */
	public static int release(String name) {
		try {
			if (name == null || (name.equals(WorldWarp.source()) && WorldWarp.active())) {
				return 0;
			}
			java.util.List<String> keys = new java.util.ArrayList<>(java.util.List.of(name));
			if ("fold".equals(name)) {
				keys.addAll(java.util.Arrays.asList(FOLD_PARTS));
			}
			int k = 0;
			for (Map<String, DhWarpProgram> m : java.util.List.of(PROGS, GRID)) {
				for (String key : keys) {
					DhWarpProgram p = m.get(key);
					if (p != null && p.state == DhWarpProgram.State.READY) {
						if (p.id != 0) {
							GL33C.glDeleteProgram(p.id);
						}
						if (p.vao != 0) {
							GL33C.glDeleteVertexArrays(p.vao);
						}
						m.remove(key);
						k++;
					}
				}
			}
			return k;
		} catch (Throwable t) {
			WorldWarp.failed("dh:release", "Distant Horizons' warp programs could not be let go", t);
			return 0;
		}
	}

	/** The warp `name`'s program for Distant Horizons' land is wanted (its laser was chosen, or its strike began): built ahead. */
	public static void want(String name) {
		try {
			if (!registered || name == null || "off".equals(mode) || !java.util.Arrays.asList(WorldWarp.NAMES).contains(name)) {
				return;
			}
			if (openGl == null) {
				WANTED.add(name);
				return;
			}
			if (!openGl) {
				DhBlazeWarp.want(name); // (its Blaze renderer)
				return;
			}
			if (openGl && !PROGS.containsKey(name)) {
				DhWarpProgram p = new DhWarpProgram(name);
				PROGS.put(name, p);
				ShaderWarmup.extra(p);
			}
			// (the Fold's program for while its land only ripples, WarpRender.leanNow, and for its later phases, FoldPhase: the same land,
			// a much smaller program)
			for (String part : FOLD_PARTS) {
				if (openGl && "fold".equals(name) && !PROGS.containsKey(part)) {
					DhWarpProgram p = new DhWarpProgram(part);
					PROGS.put(part, p);
					ShaderWarmup.extra(p);
				}
			}
			// (FoldNative, off by default: the grid that stands in for its land, a program for each the land would draw with)
			if (openGl && "fold".equals(name) && FoldNative.on) {
				for (String part : FOLD_PARTS) {
					if (!FARP.equals(part) && !GRID.containsKey(part)) {
						DhWarpProgram g = new DhWarpProgram(part, true);
						GRID.put(part, g);
						ShaderWarmup.extra(g);
					}
				}
				if (!GRID.containsKey(name)) {
					DhWarpProgram g = new DhWarpProgram(name, true);
					GRID.put(name, g);
					ShaderWarmup.extra(g);
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("dh:want", "Distant Horizons' far land could not be given the world warp: it stays still", t);
		}
	}

	// ---- for measuring (`mcctl spans on`, then `mcctl dhwarp`): what Distant Horizons drew in a frame, and how long the card took ----
	private static int qTris;
	private static boolean qOpen, qAsked;
	private static long lastTris;
	static int sectionsAsked, sectionsKept, lastAsked, lastKept, buffers, lastBuffers;

	private static void countBegin() {
		lastAsked = sectionsAsked;
		lastKept = sectionsKept;
		lastBuffers = buffers;
		lastFar = farBuffers;
		lastNear = nearBuffers;
		farBuffers = 0;
		nearBuffers = 0;
		sectionsAsked = 0;
		sectionsKept = 0;
		buffers = 0;
		if (!dev.orbital.client.GpuSpans.on) {
			return;
		}
		dev.orbital.client.GpuSpans.begin("farland");
		if (qTris == 0) {
			qTris = GL33C.glGenQueries();
		}
		if (qAsked) {
			// (the last frame's, which the card has long finished: read without waiting only if it is in)
			if (GL33C.glGetQueryObjecti(qTris, GL33C.GL_QUERY_RESULT_AVAILABLE) == 0) {
				return;
			}
			lastTris = GL33C.glGetQueryObjecti64(qTris, GL33C.GL_QUERY_RESULT);
			qAsked = false;
		}
		GL33C.glBeginQuery(GL30C.GL_PRIMITIVES_GENERATED, qTris);
		qOpen = true;
	}

	/** After Distant Horizons has drawn. */
	private static void counted() {
		try {
			if (Boolean.FALSE.equals(openGl)) {
				DhBlazeWarp.afterFrame();
			} else {
				FoldNative.afterFrame();
			}
		} catch (Throwable t) {
			WorldWarp.failed("dh:native", "the Fold's native far land failed: drawn as ever", t);
			FoldNative.on = false;
		}
		// (Fold round 2, `blend`: its picture to FoldBlend while the Fold's band is on, either renderer)
		DhColor.afterFrame();
		try {
			dev.orbital.client.GpuSpans.end("farland");
			if (qOpen) {
				qOpen = false;
				GL33C.glEndQuery(GL30C.GL_PRIMITIVES_GENERATED);
				qAsked = true;
			}
		} catch (Throwable t) {
			dev.orbital.client.GpuSpans.on = false;
		}
	}

	/** Each frame Distant Horizons draws, before it does (render thread): whether its land takes the warp this frame. */
	private static void frame() {
		try {
			frame++;
			countBegin();
			if (openGl == null) {
				IDhApiRenderProxy proxy = DhApi.Delayed.renderProxy;
				if (proxy == null) {
					return;
				}
				openGl = proxy.getRenderingEngine() == EDhApiRenderingEngine.OPEN_GL;
				if (!openGl) {
					OrbitalMod.LOGGER.info("[warp] Distant Horizons draws with its {} renderer: its far land takes the world warp through its pipelines there "
							+ "(DhBlazeWarp{})", proxy.getRenderingEngine(), DhBlazeWarp.on ? "" : ", switched off: it stays still");
				}
				for (String n : WANTED) {
					want(n);
				}
				WANTED.clear();
			}
			if (!openGl) {
				DhBlazeWarp.frame(); // (its Blaze renderer: the warp joined to its pipelines there)
				return;
			}
			String src = WorldWarp.source();
			DhWarpProgram p = null;
			if (openGl && !"off".equals(mode) && src != null) {
				want(src);
				if (WorldWarp.activeFar()) {
					p = PROGS.get(src);
					if (p != null && p.state != DhWarpProgram.State.READY) {
						p = null;
					}
					DhWarpProgram r = p != null && "fold".equals(src) && WarpRender.leanNow() ? PROGS.get(RIPPLE) : null;
					if (r != null && r.state == DhWarpProgram.State.READY) {
						p = r;
					} else if (p != null && "fold".equals(src)) {
						int ph = FoldPhase.now();
						DhWarpProgram f = ph < 0 ? null : PROGS.get(FoldPhase.NAMES[ph]);
						if (f != null && f.state == DhWarpProgram.State.READY) {
							p = f;
						}
					}
				}
			}
			// (FoldNative's field read ahead, in the drop's quiet second: the ripples' program bound for one frame, its warp switched off)
			readAhead = false;
			if (p == null && Boolean.TRUE.equals(openGl) && !"off".equals(mode) && "fold".equals(src) && !FoldFar.overDh() && FoldNative.readAhead()) {
				DhWarpProgram r = PROGS.get(RIPPLE);
				if (r != null && r.state == DhWarpProgram.State.READY) {
					p = r;
					readAhead = true;
				}
			}
			// (the Orrery's saved copy of the land draws chunks past the render distance after its strike too, for a while: this far land must leave them
			// out then as during it, so the Orrery's program is bound with its warp's work off and only its clip of the copy's chunks working)
			if (p == null && Boolean.TRUE.equals(openGl) && !"off".equals(mode) && dev.orbital.client.copy.CopyClient.clipsAlone()) {
				DhWarpProgram r = PROGS.get("orrery");
				if (r != null && r.state == DhWarpProgram.State.READY) {
					p = r;
					readAhead = true;
				}
			}
			// (the tail's program clips the copy's chunks only: Distant Horizons culls as it does with none of ours bound)
			if (!FoldFar.standsIn()) {
				packCull(false); // (let go before one of ours is bound again)
			}
			set(p, !(p != null && readAhead && p.warp.equals("orrery") && dev.orbital.client.copy.CopyClient.clipsAlone()));
			// (FoldNative: its grid in place of this land, once read, while the grid's program for the same warp is built)
			DhWarpProgram g = p != null ? GRID.get(p.warp) : null;
			if (!("fold".equals(src) && FoldFar.overDh())) { // (the grid's field is the far land's then: FoldFar.frame)
				FoldNative.frame(p != null, "fold".equals(src), g != null && g.state == DhWarpProgram.State.READY);
			}
			if (FoldFar.standsIn()) {
				packCull(true);
			}
			FoldLite.frame(p != null && !readAhead ? reach() : 0f);
			if (p != null && !readAhead) {
				backs = "auto".equals(backsMode) ? moved() > 0f : "on".equals(backsMode);
				if (Float.isNaN(dev.orbital.client.StrikeShader.heldClock)) {
					jitter = (jitter + 1) % 8; // (held still with the strike's clock, `mcctl foldcull hold`: the same picture frame after frame)
				}
				WorldWarp.farLand(reach());
				if (!saidOn) {
					saidOn = true;
					OrbitalMod.LOGGER.info("[warp] Distant Horizons' far land takes the world warp (its reach {} blocks)", (int) reach());
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("dh:frame", "Distant Horizons' far land could not be given the world warp: it stays still", t);
			try {
				set(null);
			} catch (Throwable ignored) {
				// (already said)
			}
		}
	}

	/** Its clip near the real chunks as last handed to a program of ours (blocks; FoldNative's zone round the target). */
	static volatile float clipNow;

	/** Where the player was when the far land last began to take a warp. */
	static double onX, onZ;
	/** Whether the far land's faces' backs are drawn this frame: only while the warp can turn land over. */
	static boolean backs;

	/** Whether Distant Horizons' culling is replaced by ours (everything kept: the land a warp may have moved) while a program of ours is bound. */
	private static boolean boundEverything;

	/** Whether its culling is replaced with none of our programs bound: under a shader pack, while the Fold's grid is in this land's place. */
	private static boolean boundPack;

	private static void packCull(boolean want) {
		if (want != boundPack) {
			if (want) {
				DhApi.overrides.bind(IDhApiCullingFrustum.class, EVERYTHING);
			} else if (!boundEverything) {
				DhApi.overrides.unbind(IDhApiCullingFrustum.class, EVERYTHING);
			}
			boundPack = want;
		}
	}

	private static void set(DhWarpProgram p) {
		set(p, true);
	}

	private static void set(DhWarpProgram p, boolean everything) {
		if (p == bound && (p == null || everything == boundEverything)) {
			return;
		}
		if (bound == null) {
			Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
			onX = cam.x;
			onZ = cam.z;
		}
		if (bound != null) {
			DhApi.overrides.unbind(IDhApiShaderProgram.class, bound);
			if (boundEverything) {
				DhApi.overrides.unbind(IDhApiCullingFrustum.class, EVERYTHING);
			}
		}
		bound = p;
		boundEverything = p != null && everything;
		if (p != null) {
			DhApi.overrides.bind(IDhApiShaderProgram.class, p);
			if (everything) {
				DhApi.overrides.bind(IDhApiCullingFrustum.class, EVERYTHING);
			}
		}
	}

	/** What it is doing now, for the test control channel. */
	public static String describe() {
		return "mode " + mode + " seal " + sealWater + "/" + sealLand + "/" + sealCells + " reach " + (int) reach() + " cull " + (cullFar ? "on" : "off") + " bound " + (bound != null ? bound.warp : "none")
				+ " engine " + (openGl == null ? "?" : openGl ? "opengl" : "other")
				+ " sections " + lastKept + "/" + lastAsked + " buffers " + lastBuffers + " far " + lastFar + "/" + (lastFar + lastNear)
				+ (dev.orbital.client.GpuSpans.on ? " triangles " + lastTris : "")
				+ (Boolean.FALSE.equals(openGl) ? " " + DhBlazeWarp.describe() : "");
	}

	static float reachNow() {
		return reach();
	}

	/** How far its land reaches, blocks: its own setting, or {@link #reachCap} if that is less. */
	static float reach() {
		try {
			Integer chunks = DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
			// (FoldLite.reach: the Fold told its land ends nearer, a look-similar option, off by default)
			return chunks == null ? 0f : FoldLite.reach(Math.min(chunks * 16f, reachCap));
		} catch (Throwable t) {
			return 0f;
		}
	}

	/**
	 * How far from the player the warp on now can have moved its land, blocks: its sections within that are never culled, the rest
	 * by its own frustum as ever. The Fold rolls up all it is told of; the World Eater lifts a dome at its target; the Earthquake
	 * leaves far land where it is (all of its stadium under `/orbital dhwarp all`).
	 */
	static float moved() {
		if (WorldWarp.gentle()) {
			return 0f; // (the laser says it only stirs where it is: culled as ever, with room for that: EVERYTHING)
		}
		String src = WorldWarp.source();
		if ("fold".equals(src)) {
			return reach();
		}
		if ("earthquake".equals(src)) {
			return "all".equals(mode) ? Math.min(reach(), 2048f) : 0f;
		}
		return Math.min(reach(), 1024f);
	}

	/**
	 * Before each of its passes, with its program bound and filled: every so often, while that program is its own, its settings
	 * are read back from it, for ours to draw with. A few glGetUniform a second; none while ours draws.
	 */
	private static void sample(DhApiRenderParam e) {
		try {
			if (bound != null) {
				bound.live = false; // (a pass of its terrain begins: other programs were bound since the last)
				int pass = FoldNative.pass();
				DhWarpProgram g = GRID.get(bound.warp);
				if (FoldNative.drawNow(pass) && g != null && g.state == DhWarpProgram.State.READY && e != null) {
					// (FoldNative: the grid drawn into its picture and depth as its opaque pass begins; none of its own sections are drawn)
					int was = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
					if (!gridPrimed) {
						// (every phase's grid program drawn once now, into one pixel, as the land is read: not as the strike reaches it)
						gridPrimed = true;
						boolean sc = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
						int[] box = new int[4];
						GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
						GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
						GL11C.glScissor(0, 0, 1, 1);
						for (DhWarpProgram q : GRID.values()) {
							if (q != g && q.state == DhWarpProgram.State.READY) {
								FoldNative.prime(q.id);
							}
						}
						if (!sc) {
							GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
						}
						GL11C.glScissor(box[0], box[1], box[2], box[3]);
					}
					g.fillUniformData(e);
					if (FoldNative.ownsClip() && g.uClipDistance >= 0) {
						// (`near`: the grid's own cut stands in for its clip near the real chunks: off, and no dithered band (smoothstep of 0, 0
						// is undefined), so the grid begins where Sodium's drawn sections end)
						GL20C.glUniform1f(g.uClipDistance, 0f);
						if (g.uDitherDhRendering >= 0) {
							GL20C.glUniform1i(g.uDitherDhRendering, 0);
						}
					}
					FoldNative.draw(g.id, g.samplers, g.orbFieldA, g.orbFieldB);
					GL33C.glUseProgram(was);
				}
				return;
			}
			passFrame = frame;
			prime();
			if ((sampled && frame % 40 != 0) || !Boolean.TRUE.equals(openGl) || "off".equals(mode)) {
				return;
			}
			int prog = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
			if (prog == 0 || GL20C.glGetUniformLocation(prog, "uClipDistance") < 0 || GL20C.glGetUniformLocation(prog, "uCombinedMatrix") < 0) {
				return; // (not its terrain program: another mod's override)
			}
			dither = geti(prog, "uDitherDhRendering", dither);
			noiseOn = geti(prog, "uNoiseEnabled", noiseOn);
			noiseSteps = geti(prog, "uNoiseSteps", noiseSteps);
			noiseDropoff = geti(prog, "uNoiseDropoff", noiseDropoff);
			whiteWorld = geti(prog, "uIsWhiteWorld", whiteWorld);
			noiseIntensity = getf(prog, "uNoiseIntensity", noiseIntensity);
			earthRadius = getf(prog, "uEarthRadius", earthRadius);
			micro = getf(prog, "uMircoOffset", micro);
			frameMod8 = getf(prog, "uFrameMod8", frameMod8);
			sampled = true;
		} catch (Throwable t) {
			WorldWarp.failed("dh:sample", "Distant Horizons' terrain settings could not be read: its far land is drawn with its defaults under a warp", t);
		}
	}

	// ---- priming: each warp's program drawn once before its strike ---------------------------------------------------------------

	/** The frame Distant Horizons last began a pass of its terrain with its own program. */
	private static int passFrame = -1000;
	private static int primeVbo;
	private static boolean primeSaid;

	/**
	 * A warp's program for the far land comes from the builder process as a binary, and NVIDIA's driver finishes it for the draw state at
	 * its first draw: with its shader cache cold, a 160 ms frame a second into the Earthquake, as its far land took the warp. So once built
	 * (and the warp off) it draws one triangle with its own vertex layout into the corner pixel of the far land's picture (a scissor), here,
	 * as a pass of Distant Horizons' terrain begins, with that pass's state (its picture, depth and blending), the state put back after.
	 * The firer's client waits for it before saying its effects are built (primed, StrikePasses.chosenBuilt).
	 */
	private static void prime() {
		if (!dev.orbital.client.StrikeShader.PRIME || !Boolean.TRUE.equals(openGl) || "off".equals(mode)) {
			return;
		}
		DhWarpProgram p = null;
		for (DhWarpProgram q : PROGS.values()) {
			if (q.state == DhWarpProgram.State.READY && !q.primed) {
				p = q;
				break;
			}
		}
		if (p == null) {
			primeGrid();
			return;
		}
		if (!dev.orbital.client.LoadBudget.takeForDraw("first draw dh_" + p.warp)) {
			return; // (one hand-over a frame: the next)
		}
		Object sp = dev.orbital.client.Prof.begin("prime:dh_" + p.warp);
		long t0 = System.nanoTime();
		int prog = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
		int vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		int buf = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
		boolean scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
		int[] box = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
		try {
			if (primeVbo == 0) {
				primeVbo = GL15C.glGenBuffers();
				GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, primeVbo);
				GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, org.lwjgl.BufferUtils.createByteBuffer(3 * 16), GL15C.GL_STATIC_DRAW); // (three vertices of zeros)
			}
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, primeVbo);
			boolean keepBacks = backs;
			backs = false; // (the faces' culling left as Distant Horizons has it)
			try {
				p.bind(); // (its program, and its vertex layout as it draws the far land)
			} finally {
				backs = keepBacks;
			}
			p.bindVertexBuffer(primeVbo);
			GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
			GL11C.glScissor(0, 0, 1, 1);
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		} catch (Throwable t) {
			if (!primeSaid) {
				primeSaid = true;
				OrbitalMod.LOGGER.warn("orbital: drawing the far land's warp ahead of its strike failed ({}): it is drawn first at the strike", t.toString());
			}
		} finally {
			p.primed = true;
			p.live = false;
			if (!scissor) {
				GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			}
			GL11C.glScissor(box[0], box[1], box[2], box[3]);
			GL33C.glUseProgram(prog);
			GL33C.glBindVertexArray(vao);
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, buf);
			dev.orbital.client.Prof.end(sp);
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {} warp's far land shader drawn once ahead of its strikes ({} ms on the render thread)", p.warp,
				(System.nanoTime() - t0) / 1_000_000L);
	}

	/**
	 * Whether a buffer of far land starting at (x, z) (blocks, its least corner) lies wholly FAR or more from the Fold's target, so
	 * that `foldfar` draws it as `foldripple` would: its width as its culling was asked about it; not known, no.
	 */
	static boolean far(double x, double z) {
		Integer w = WIDTHS.get(key(Math.round(x), Math.round(z)));
		if (w == null) {
			return false;
		}
		float[] p = WorldWarp.params();
		double x0 = Math.round(x) - 1.0, z0 = Math.round(z) - 1.0, x1 = x0 + w + 2.0, z1 = z0 + w + 2.0;
		double dx = Math.max(Math.max(x0 - p[0], p[0] - x1), 0.0), dz = Math.max(Math.max(z0 - p[2], p[2] - z1), 0.0);
		return dx * dx + dz * dz >= FAR * FAR;
	}

	/**
	 * FoldNative's grid programs drawn once ahead too, one a frame, as Distant Horizons' own are above (Fold round 2, `fd2-early`): they were
	 * drawn first, all of them in one frame, the first time the grid stood in, which under Option B's window is the swell at 18.45 s, the
	 * moment of the switch. With the grid's own vertex layout (one float vec3), into the same corner pixel, in the same pass's state.
	 */
	private static void primeGrid() {
		DhWarpProgram g = null;
		for (DhWarpProgram q : GRID.values()) {
			if (q.state == DhWarpProgram.State.READY && !q.primed) {
				g = q;
				break;
			}
		}
		if (g == null || !dev.orbital.client.LoadBudget.takeForDraw("first draw grid " + g.warp)) {
			return;
		}
		long t0 = System.nanoTime();
		int prog = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
		boolean scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
		int[] box = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
		try {
			GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
			GL11C.glScissor(0, 0, 1, 1);
			FoldNative.primeAhead(g.id);
		} catch (Throwable t) {
			if (!primeSaid) {
				primeSaid = true;
				OrbitalMod.LOGGER.warn("orbital: drawing the Fold's grid ahead of its strike failed ({}): it is drawn first as it stands in", t.toString());
			}
		} finally {
			g.primed = true;
			if (!scissor) {
				GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			}
			GL11C.glScissor(box[0], box[1], box[2], box[3]);
			GL33C.glUseProgram(prog);
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the Fold's grid shader for {} drawn once ahead of its strikes ({} ms on the render thread)", g.warp,
				(System.nanoTime() - t0) / 1_000_000L);
	}

	/**
	 * Whether the far land's program for warp `name` has been drawn once ahead, or can't be now (Distant Horizons has drawn no terrain pass
	 * with its own program for half a second), or need not be.
	 */
	public static boolean primed(String name) {
		if (registered && Boolean.FALSE.equals(openGl)) {
			return DhBlazeWarp.primed(name); // (its Blaze renderer)
		}
		if (!dev.orbital.client.StrikeShader.PRIME || !registered || !Boolean.TRUE.equals(openGl) || "off".equals(mode)) {
			return true;
		}
		DhWarpProgram p = PROGS.get(name);
		for (String part : FOLD_PARTS) {
			DhWarpProgram r = "fold".equals(name) ? PROGS.get(part) : null;
			if (r != null && r.state == DhWarpProgram.State.READY && !r.primed && frame - passFrame <= 30) {
				return false;
			}
		}
		if ("fold".equals(name) && frame - passFrame <= 30) {
			for (DhWarpProgram g : GRID.values()) {
				if (g.state == DhWarpProgram.State.READY && !g.primed) {
					return false;
				}
			}
		}
		return p == null || p.state != DhWarpProgram.State.READY || p.primed || frame - passFrame > 30;
	}

	private static int geti(int prog, String name, int or) {
		int loc = GL20C.glGetUniformLocation(prog, name);
		return loc < 0 ? or : GL20C.glGetUniformi(prog, loc);
	}

	private static float getf(int prog, String name, float or) {
		int loc = GL20C.glGetUniformLocation(prog, name);
		return loc < 0 ? or : GL20C.glGetUniformf(prog, loc);
	}

	/** Its culling while the warp is on (DhWarpCull), bound with the program. */
	private static final IDhApiCullingFrustum EVERYTHING = new DhWarpCull();


	/** A text file of Distant Horizons' own jar. */
	static String read(String path) throws java.io.IOException {
		try (InputStream in = DhApi.class.getClassLoader().getResourceAsStream(path)) {
			if (in == null) {
				throw new java.io.FileNotFoundException(path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
