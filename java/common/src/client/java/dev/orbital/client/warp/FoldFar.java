package dev.orbital.client.warp;

import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.farland.FarField;
import dev.orbital.fold.FdGeo;
import java.nio.FloatBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

/**
 * FoldNative's grid without Distant Horizons (Fold round 2, `nodh`, 2026-12-06): for a player without it, the Fold's land past the real
 * chunks is FoldNative's grid through the same warp, its field (heights and colours) filled from the far land's (client/farland, the
 * server's coarse field out to 2,048 blocks) in place of Distant Horizons' land, so the land folds out to the horizon (coarser than with
 * Distant Horizons: the far land's cells are 4 blocks near and 32 at its edge). Before, the Fold bent only the loaded chunks and past
 * them was sky: the far land stood aside under the Fold's warp, since it can't bend.
 *
 * <p>What differs from the grid with Distant Horizons (DhWarp, FoldNative):
 * <ul>
 * <li>Its programs are the grid's vertex shader (FoldNative.vertex, the warp's own GLSL on the grid's plain vertex layout) with a fragment
 * shader of its own ({@link #fragment}): the field's colour lit by the far land's daylight (the far land has no light values), through
 * `world_fragment`, fogged as the far land is, into the far land's own picture and depth (FarLandDraw), which is laid over the game's
 * sky pixels and handed to the strike passes as ever. Built in the background (ShaderWarmup.Extra) when the Fold is chosen, and drawn
 * once each into one pixel of a picture like the far land's while LOADING shows (the firer's strike waits for it, as for DhWarp's).</li>
 * <li>The field: the far land's four levels (FarLandDraw's texture arrays) written into FoldNative's two by one draw ({@link #RESOLVE}),
 * 512 texels a side (4 blocks a texel: the far land's finest), then mipmapped; again whenever a new far land field comes (the far land
 * asks again at the Fold's reveal for its craters: FarLand). The far land is asked for with land from 112 blocks of the player for this
 * (FarLand.askRd), where Sodium's land is cut at 128 (Option B).</li>
 * <li>It stands in for the far land from the warp's start (5.5 s) to its end (56.7 s), whatever FoldNative's `grid` window says: there is
 * no other land to hand the far land to under a warp. Before and after it the far land is drawn as ever. FoldNative's `near` cut and its
 * window, and `early` with its zone (kept for Sodium's sections only), are as with Distant Horizons.</li>
 * </ul>
 * `-Dorbital.fold.native.far=off` (`mcctl foldnative far off`): as before, the far land stands aside under the Fold. With Distant Horizons
 * installed none of this runs (FoldNative reads Distant Horizons as ever) but under a shader pack ({@link #overDh}), nor with FoldNative off or the far land off.
 */
public final class FoldFar {
	private FoldFar() {}

	/** The switch (on by default: `-Dorbital.fold.native.far=off`, `mcctl foldnative far on|off`). */
	public static volatile boolean on = !"off".equals(System.getProperty("orbital.fold.native.far"));
	/**
	 * Under an Iris shader pack too (2026-12-20): the grid drawn after the pack's picture (StrikeShader.renderLate, FarLand.frame), laid on
	 * its sky pixels as without a pack, lit and fogged as the far land is (not by the pack). Without it the Fold under a pack bent only the
	 * loaded chunks, and past them was the pack's sky and the void. `-Dorbital.fold.packfar=off`: as before.
	 */
	public static volatile boolean underPack = !"off".equals(System.getProperty("orbital.fold.packfar"));

	/** Whether the grid may be drawn now as far as a shader pack goes: none on, or one on and {@link #underPack}. */
	public static boolean packAllows() {
		return !WorldWarp.inShaderPack() || underPack;
	}
	/** Whether Distant Horizons is installed (asked once; not at class load, so the shaders' text can be made without the game). */
	private static Boolean dh;

	private static boolean dh() {
		Boolean d = dh;
		if (d == null) {
			dh = d = dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons");
		}
		return d;
	}
	/**
	 * Distant Horizons installed and an Iris shader pack on: its land is then drawn with programs no warp is joined to (WorldWarp.activeFar),
	 * so the Fold's far land is the grid over the mod's own field, as without Distant Horizons, and Distant Horizons' land is left out
	 * while the grid stands in (DhWarpCull). Without it the Fold's void stood where that land was (2026-12-24, 3.4.1 and 3.5.0 alike).
	 */
	public static boolean overDh() {
		return underPack && WorldWarp.inShaderPack() && dh();
	}

	/** The field's textures' size (texels a side, each level). */
	static final int RES_FAR = 512;
	/**
	 * How far the Fold's grid takes the far land's field: its reach, but no more than the 2,048 blocks it reached when the grid was made
	 * (the field reaches 3,072 since 2026-12-13; the grid's coarse level, RES_FAR texels across it, would have been half as coarse again).
	 */
	static final float REACH = Math.min(dev.orbital.farland.FarField.reach(), 2048f);
	/** The programs: the ripples', the phases' and the whole warp's (as DhWarp's grid programs). */
	private static final String RIPPLE = "foldripple";
	/**
	 * The ripples' program for land wholly 650 blocks or more from the target (build_warp.py's FOLD_FAR), which draws it as `foldripple`
	 * does with the drop's and the creases' code left out: the grid's cells that far out are drawn with it (FoldNative.gridNear), as
	 * DhWarp draws Distant Horizons' buffers that far out.
	 */
	private static final String FARP = "foldfar";
	private static final Map<String, Prog> PROGS = new LinkedHashMap<>();

	private static boolean failed;
	private static String why = "";
	/** Set up for this Fold: the field's textures, grid and fill; `step` how far; `resolved` the far land field version filled in. */
	private static boolean setUp, ready;
	private static int step, resolved = -1, cx = Integer.MIN_VALUE, cz;
	private static int[] fbos;
	private static Prog chosen;
	private static float fillMs;

	/** Whether it can run at all: on, FoldNative on, no Distant Horizons (or {@link #overDh}), nothing failed. */
	static boolean usable() {
		return on && FoldNative.on && !failed && (!dh() || overDh());
	}

	/** Whether the grid will stand in for the far land under the Fold's warp (else the far land stands aside under it, as before). */
	public static boolean covers() {
		return usable();
	}

	/** Whether the Fold's warp is on now (the far land, which can't bend, must not be drawn as it is). */
	public static boolean foldWarpOn() {
		return WorldWarp.active() && "fold".equals(WorldWarp.source());
	}

	/** Whether the grid stands in for the far land this frame (FarLand: drawn with {@link #draw} in place of its columns). */
	public static boolean standsIn() {
		return chosen != null;
	}

	/** Whether a Fold's grid is still set up: {@link #frame} must run once more after the Fold, which lets it go (and Distant Horizons' land back). */
	public static boolean inUse() {
		return setUp || chosen != null;
	}

	// ---- the programs ------------------------------------------------------------------------------------------------------------

	/** A grid program for one warp (FoldNative.vertex and {@link #fragment}), built in the background. */
	private static final class Prog implements ShaderWarmup.Extra {
		enum State { QUEUED, READY, FAILED }

		final String warp;
		volatile State state = State.QUEUED;
		int id;
		boolean primed;
		final int[] samplers = new int[FoldNative.SAMPLERS.length];
		int fieldA, fieldB, uCombined, uFrameMod8, uViewW, uViewH, orbWarp, orbSky, orbSun, orbViewProj, orbWarpData, orbCopyNow, orbFogU, orbOwnY,
				orbPlain, farView, farFog, farDay, farClip;

		Prog(String warp) {
			this.warp = warp;
		}

		@Override
		public String name() {
			return "orbitallaser:warp_" + warp + "/farland";
		}

		@Override
		public String[] sources() throws Exception {
			try {
				return new String[] {FoldNative.vertex(WarpRender.glsl(warp, false), WarpShaders.dhUniforms()), fragment(WarpRender.glsl(warp, true))};
			} catch (Throwable t) {
				state = State.FAILED;
				WorldWarp.failed("far:source:" + warp, "the Fold's grid over the far land could not be put together: the far land stands aside under it", t);
				throw t;
			}
		}

		@Override
		public String[] attribs() {
			return new String[] {"gIdx"};
		}

		@Override
		public void built(int program, String log) {
			if (program == 0) {
				state = State.FAILED;
				WorldWarp.failed("far:compile:" + warp, "the Fold's grid over the far land (" + warp + ") did not compile: the far land stands aside under it. "
						+ String.valueOf(log).trim(), null);
				return;
			}
			id = program;
			for (int i = 0; i < samplers.length; i++) {
				samplers[i] = loc(FoldNative.SAMPLERS[i]);
			}
			fieldA = loc("orbFieldA");
			fieldB = loc("orbFieldB");
			uCombined = loc("uCombinedMatrix");
			uFrameMod8 = loc("uFrameMod8");
			uViewW = loc("uViewWidth");
			uViewH = loc("uViewHeight");
			orbWarp = loc("orbWarp");
			orbSky = loc("orbSky");
			orbSun = loc("orbSun");
			orbViewProj = loc("orbViewProj");
			orbWarpData = loc("orbWarpData");
			orbCopyNow = loc("orbCopyNow");
			orbFogU = loc("orbFogU");
			orbOwnY = loc("orbOwnY");
			orbPlain = loc("orbPlain");
			farView = loc("orbFarView");
			farFog = loc("orbFarFog");
			farDay = loc("orbFarDay");
			farClip = loc("orbFarClip");
			state = State.READY;
		}

		private int loc(String n) {
			return GL20C.glGetUniformLocation(id, n);
		}
	}

	private static String[] parts() {
		String[] p = new String[FoldPhase.NAMES.length + 3];
		p[0] = RIPPLE;
		p[1] = FARP;
		System.arraycopy(FoldPhase.NAMES, 0, p, 2, FoldPhase.NAMES.length);
		p[p.length - 1] = "fold";
		return p;
	}

	/** The pass `pass` is wanted (its laser chosen): the Fold's grid programs built ahead. Only without Distant Horizons. Render thread. */
	public static void want(String pass) {
		try {
			if (!usable() || !"fold".equals(pass)) {
				return;
			}
			for (String w : parts()) {
				if (!PROGS.containsKey(w)) {
					Prog p = new Prog(w);
					PROGS.put(w, p);
					ShaderWarmup.extra(p);
				}
			}
		} catch (Throwable t) {
			fail("want", t);
		}
	}

	/** Whether the Fold's grid programs that are built have been drawn once ahead (the firer's strike waits for it, StrikePasses). */
	public static boolean primed(String pass) {
		if (!usable() || !"fold".equals(pass)) {
			return true;
		}
		for (Prog p : PROGS.values()) {
			if (p.state == Prog.State.READY && !p.primed) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Lets the Fold's grid programs go (LaserResidency), never while a Fold's warp is set (from its announcement to its end: rc-fix
	 * 2026-12-08; it was only while the warp was on, and a player watching another's Fold, their own laser another, had them let go
	 * as they were built). Returns how many went. Render thread.
	 */
	public static int release(String pass) {
		if (!"fold".equals(pass) || PROGS.isEmpty() || "fold".equals(WorldWarp.source())) {
			return 0;
		}
		int k = 0;
		for (java.util.Iterator<Prog> it = PROGS.values().iterator(); it.hasNext();) {
			Prog p = it.next();
			if (p.state == Prog.State.READY) {
				GL20C.glDeleteProgram(p.id);
				it.remove();
				k++;
			}
		}
		return k;
	}

	private static Prog ready(String w) {
		Prog p = PROGS.get(w);
		return p != null && p.state == Prog.State.READY ? p : null;
	}

	/** This frame's program, as DhWarp picks Distant Horizons' (the ripples', the phase's, else the whole warp's). */
	private static Prog choose() {
		Prog p = WarpRender.leanNow() ? ready(RIPPLE) : null;
		if (p == null) {
			int ph = FoldPhase.now();
			p = ph >= 0 ? ready(FoldPhase.NAMES[ph]) : null;
		}
		return p != null ? p : ready("fold");
	}

	// ---- each frame --------------------------------------------------------------------------------------------------------------

	/**
	 * Each frame (FarLand.frame, outside the game's render passes, after the far land's field was put on the card): a program primed, the
	 * field set up and filled while the Fold is under way, and whether the grid stands in this frame worked out (FoldNative's cut with
	 * it). `wants` whether the far land is on; `version`, `hArr`, `cArr`, `fx`, `fz` its field on the card (FarLandDraw: 0 none) and its middle.
	 */
	public static void frame(boolean wants, int version, int hArr, int cArr, int fx, int fz) {
		try {
			// (a Fold drawn here, whoever fired it: its grid programs built if they are not (rc-fix 2026-12-08, the multiplayer check: they
			// were built only for the laser loaded on this client, StrikePasses.wantChosen, so a player watching another player's Fold
			// without Distant Horizons saw no land past their render distance under it, then the void))
			if (wants && PROGS.size() < FoldPhase.NAMES.length + 3 && "fold".equals(WorldWarp.source())) {
				want("fold");
			}
			prime();
			float t = WorldWarp.params()[3];
			boolean fold = wants && usable() && "fold".equals(WorldWarp.source()) && t < FdGeo.FD_WARP_END;
			if (!fold) {
				chosen = null;
				if (setUp) {
					FoldNative.farFrame(false, true);
					setUp = ready = false;
					step = 0;
					resolved = -1;
					cx = Integer.MIN_VALUE;
					fbos = null;
				}
				return;
			}
			setUp = true;
			// (from a second in: the warp's numbers, which place the grid's finest cells at the target, are set by then)
			if (hArr != 0 && t >= 1f) {
				step(version, hArr, cArr, fx, fz);
			}
			chosen = (WorldWarp.activeFar() || (underPack && WorldWarp.inShaderPack() && WorldWarp.active())) && ready ? choose() : null;
			FoldNative.farFrame(chosen != null, false);
			if (chosen != null) {
				// (the land under the warp reaches as far as the far land: the warps read it as Horizon's far terrain's fog, as with DH)
				WorldWarp.farLand(REACH);
			}
		} catch (Throwable t) {
			fail("frame", t);
			try {
				FoldNative.farFrame(false, true);
			} catch (Throwable ignored) {
				// (said)
			}
		}
	}

	private static void fail(String where, Throwable t) {
		failed = true;
		chosen = null;
		why = t.toString();
		WorldWarp.failed("far:" + where, "the Fold's grid over the far land failed: the far land stands aside under the Fold, as before", t);
	}

	/** One step a frame: the field's textures and middle, the grid, then the fill (again whenever a new far land field comes). */
	private static void step(int version, int hArr, int cArr, int fx, int fz) {
		if (ready && version == resolved) {
			return;
		}
		if (fx != cx || fz != cz || fbos == null) {
			if (step > 0) {
				ready = false; // (a field round another middle: set up again)
			}
			step = 0;
		} else if (ready) {
			step = 2; // (the same middle: filled again, the land as the strike has left it)
		}
		long t0 = System.nanoTime();
		switch (step) {
			case 0 -> {
				FoldNative.farCentre(fx, fz, REACH);
				fbos = FoldNative.farTextures(RES_FAR);
				resolveProgram();
				horizonProgram();
				cx = fx;
				cz = fz;
				step = 1;
			}
			case 1 -> {
				if (FoldNative.farGrid()) {
					step = 2;
				}
			}
			default -> {
				fill(hArr, cArr);
				resolved = version;
				ready = true;
				fillMs = (System.nanoTime() - t0) / 1e6f;
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldFar: the far land's field (round {} {}) filled into the Fold's grid ({} ms on the render thread)", fx, fz,
						String.format("%.1f", fillMs));
				return;
			}
		}
	}

	// ---- the fill: the far land's levels into the field's ------------------------------------------------------------------------

	private static int resolveProg, resolveVao, ruH, ruC, ruS, ruHole;
	/**
	 * The radius round the field's middle the grid takes no land from (blocks): the render distance it was made for less three chunks,
	 * the hole every field had till 2026-12-12. The far land's fields now have land there too (FarFollow.hole 0: the far land stands in
	 * for chunks not drawn yet), but the Fold's grid and its coverage were tuned on fields without it: filled from that land, its cells
	 * near the player showed as dark specks through Sodium's thinned columns at the handover (farhole, fold-on-34). Set by FarLand.
	 */
	public static volatile float fieldHole;

	/**
	 * The fill's fragment shader: at each texel of a level of the field, the finest of the far land's levels that has land there (its
	 * cells line up with the texels: the field's middle is the far land's), its height (the top of its block) and its colour, water apart.
	 */
	static final String RESOLVE = "#version 330 core\n"
			+ "uniform sampler2DArray fH;\n"
			+ "uniform sampler2DArray fC;\n"
			+ "uniform vec2 fS;\n"
			+ "uniform float fHole;\n"
			+ "layout(location = 0) out vec4 oH;\n"
			+ "layout(location = 1) out vec4 oA;\n"
			+ "layout(location = 2) out vec4 oW;\n"
			+ "void main() {\n"
			+ "    vec2 p = gl_FragCoord.xy * fS.y - fS.x;\n"
			// (none taken within the old hole: FoldFar.fieldHole)
			+ "    int levels = length(p) < fHole ? 0 : " + FarField.LEVELS + ";\n"
			+ "    for (int k = 0; k < levels; k++) {\n"
			+ "        ivec2 g = ivec2(floor(p / float(" + FarField.CELL0 + " << k))) + " + FarField.N / 2 + ";\n"
			+ "        if (g.x >= 0 && g.y >= 0 && g.x < " + FarField.N + " && g.y < " + FarField.N + ") {\n"
			+ "            float h = texelFetch(fH, ivec3(g, k), 0).r;\n"
			+ "            if (h > -30000.0) {\n"
			+ "                vec4 c = texelFetch(fC, ivec3(g, k), 0);\n"
			+ "                int flags = int(c.a * 255.0 + 0.5);\n"
			+ "                oH = vec4(h + 1.0);\n"
			// (water: its colour (already darker with depth) as the field's water, see-through as Distant Horizons' is, no floor under it)
			+ "                if ((flags & " + FarField.WATER + ") != 0) {\n"
			+ "                    oA = vec4(0.0);\n"
			+ "                    oW = vec4(c.rgb * 0.9, 0.9);\n"
			+ "                } else {\n"
			+ "                    oA = vec4(c.rgb, 1.0);\n"
			+ "                    oW = vec4(0.0);\n"
			+ "                }\n"
			+ "                return;\n"
			+ "            }\n"
			+ "        }\n"
			+ "    }\n"
			+ "    oH = vec4(62.0);\n"
			+ "    oA = vec4(0.0);\n"
			+ "    oW = vec4(0.0);\n"
			+ "}\n";
	private static final String RESOLVE_VERT = "#version 330 core\n"
			+ "void main() {\n"
			+ "    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
			+ "    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);\n"
			+ "}\n";

	private static void resolveProgram() {
		if (resolveProg != 0) {
			return;
		}
		int v = shader(GL20C.GL_VERTEX_SHADER, RESOLVE_VERT), f = shader(GL20C.GL_FRAGMENT_SHADER, RESOLVE);
		int p = GL20C.glCreateProgram();
		GL20C.glAttachShader(p, v);
		GL20C.glAttachShader(p, f);
		GL20C.glLinkProgram(p);
		GL20C.glDeleteShader(v);
		GL20C.glDeleteShader(f);
		if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == 0) {
			String log = GL20C.glGetProgramInfoLog(p);
			GL20C.glDeleteProgram(p);
			throw new IllegalStateException("the far land's fill did not link: " + log);
		}
		resolveProg = p;
		ruH = GL20C.glGetUniformLocation(p, "fH");
		ruC = GL20C.glGetUniformLocation(p, "fC");
		ruS = GL20C.glGetUniformLocation(p, "fS");
		ruHole = GL20C.glGetUniformLocation(p, "fHole");
		resolveVao = GL30C.glGenVertexArrays();
	}

	private static int shader(int type, String src) {
		int s = GL20C.glCreateShader(type);
		GL20C.glShaderSource(s, src);
		GL20C.glCompileShader(s);
		if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) {
			String log = GL20C.glGetShaderInfoLog(s);
			GL20C.glDeleteShader(s);
			throw new IllegalStateException("the far land's fill did not compile: " + log);
		}
		return s;
	}

	/** The far land's levels drawn into the field's two (units 7 and 8, their bindings put back, as all the state it changes). */
	private static void fill(int hArr, int cArr) {
		FoldNative.Saved s = FoldNative.Saved.take();
		int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
		int a7 = GL11C.glGetInteger(GL30C.GL_TEXTURE_BINDING_2D_ARRAY);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
		int a8 = GL11C.glGetInteger(GL30C.GL_TEXTURE_BINDING_2D_ARRAY);
		try {
			GL11C.glDisable(GL11C.GL_BLEND);
			GL11C.glDisable(GL11C.GL_DEPTH_TEST);
			GL11C.glDisable(GL11C.GL_CULL_FACE);
			GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			GL11C.glColorMask(true, true, true, true);
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
			GL20C.glUseProgram(resolveProg);
			GL30C.glBindVertexArray(resolveVao);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, hArr);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, cArr);
			GL20C.glUniform1i(ruH, 7);
			GL20C.glUniform1i(ruC, 8);
			GL20C.glUniform1f(ruHole, fieldHole);
			GL11C.glViewport(0, 0, RES_FAR, RES_FAR);
			for (int i = 0; i < fbos.length; i++) {
				float half = FoldNative.levelHalf(i);
				GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbos[i]);
				GL20C.glUniform2f(ruS, half, 2f * half / RES_FAR);
				GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
			}
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			FoldNative.farMipmaps();
			FoldNative.coverage(); // (Fold round 2, `blend`: where it holds land)
		} finally {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, a8);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, a7);
			GL13C.glActiveTexture(act);
			s.put();
		}
	}

	// ---- priming: each program drawn once ahead, into one pixel of a picture like the far land's ---------------------------------

	private static int primeFbo, primeCol, primeDist, primeDepth;

	/**
	 * One program a frame not yet drawn is drawn once, as LOADING shows: three vertices of zeros, into one pixel of a 1 by 1 picture of the
	 * far land's formats (colour, distance, depth), in the state the far land draws in, so the driver finishes it now and not at the warp.
	 */
	/**
	 * Under an Iris shader pack (StrikeShader.renderLate), where FarLand.frame, which primes them otherwise, is not run before a Fold: the
	 * grid's programs built so far drawn once ahead, one a frame. Without it a Fold fired under a pack waited the server's 300 s for them
	 * (FireHold: "fold's effects were not built ... fired without them"), found 2026-12-20 with Complementary Reimagined.
	 */
	public static void primeAhead() {
		if (!usable()) {
			return;
		}
		try {
			prime();
		} catch (Throwable t) {
			fail("prime", t);
		}
	}

	private static void prime() {
		Prog g = null;
		for (Prog p : PROGS.values()) {
			if (p.state == Prog.State.READY && !p.primed) {
				g = p;
				break;
			}
		}
		if (g == null || !dev.orbital.client.LoadBudget.takeForDraw("first draw far grid " + g.warp)) {
			return;
		}
		long t0 = System.nanoTime();
		FoldNative.Saved s = FoldNative.Saved.take();
		int[] box = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
		int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
		int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
		try {
			if (primeFbo == 0) {
				primeCol = tex1(GL11C.GL_RGBA8, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE);
				primeDist = tex1(GL30C.GL_R32F, GL11C.GL_RED, GL11C.GL_FLOAT);
				primeDepth = tex1(GL30C.GL_DEPTH_COMPONENT32F, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT);
				primeFbo = GL30C.glGenFramebuffers();
				GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, primeFbo);
				GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, primeCol, 0);
				GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, primeDist, 0);
				GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, primeDepth, 0);
				GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1});
			}
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, primeFbo);
			GL11C.glViewport(0, 0, 1, 1);
			GL11C.glDisable(GL11C.GL_BLEND);
			GL11C.glDisable(GL11C.GL_CULL_FACE);
			GL11C.glEnable(GL11C.GL_DEPTH_TEST);
			GL11C.glDepthFunc(GL11C.GL_LESS);
			GL11C.glDepthMask(true);
			GL11C.glColorMask(true, true, true, true);
			GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
			GL11C.glScissor(0, 0, 1, 1);
			FoldNative.primeAhead(g.id);
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: drawing the Fold's grid over the far land ahead failed ({}): it is drawn first at the warp", t.toString());
		} finally {
			g.primed = true;
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
			GL13C.glActiveTexture(act);
			GL11C.glScissor(box[0], box[1], box[2], box[3]);
			s.put();
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the Fold's grid over the far land for {} drawn once ahead of its strikes ({} ms on the render thread)", g.warp,
				(System.nanoTime() - t0) / 1_000_000L);
	}

	/** A 1 by 1 texture (made on unit 7, whose binding prime puts back). */
	private static int tex1(int format, int fmt, int type) {
		int t = GL11C.glGenTextures();
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, format, 1, 1, 0, fmt, type, (java.nio.ByteBuffer) null);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		return t;
	}

	// ---- the draw ----------------------------------------------------------------------------------------------------------------

	/**
	 * Draws the grid into the far land's picture (FarLandDraw.draw, its framebuffer bound and its state set, in place of its columns).
	 * `projView` its projection times the view's rotation, `view` the rotation, `fog` the game's fog numbers this frame (render
	 * distance's start and end, environment's start and end), `bright`/`tint` the far land's daylight, `fade` its fade, `clip` the radius
	 * from the player within which the real chunks are drawn.
	 */
	public static void draw(Matrix4f projView, Matrix4f view, float[] fog, float bright, float[] tint, float fade, float clip) {
		Prog p = chosen;
		if (p == null) {
			return;
		}
		Prog f = RIPPLE.equals(p.warp) && farOn ? ready(FARP) : null;
		int near = FoldNative.gridNear(), all = FoldNative.gridCount();
		horizon(projView, view);
		fill(p, projView, view, fog, bright, tint, fade, clip);
		if (f == null || near >= all) {
			FoldNative.draw(p.id, p.samplers, p.fieldA, p.fieldB, clip);
			return;
		}
		// (the ripples: the cells near the target with `foldripple`, the rest, wholly far from it, with `foldfar`)
		FoldNative.draw(p.id, p.samplers, p.fieldA, p.fieldB, clip, 0, near);
		fill(f, projView, view, fog, bright, tint, fade, clip);
		FoldNative.draw(f.id, f.samplers, f.fieldA, f.fieldB, clip, near, all - near);
	}

	// ---- the horizon: the land past the field's end, below the horizon, as land fogged out (rc-fix 2026-12-08) ---------------------

	/**
	 * The strip below the horizon past the field's end, handed to the passes as land (`-Dorbital.fold.native.horizon=off`, `mcctl
	 * foldnative horizon on|off`: as before). The far land's field ends at 2,048 blocks; Distant Horizons' land (Horizon's far terrain) at
	 * its own reach, ~4,096 at the owner's settings. The Fold's pass paints its void (fold.wgsl's `under`) over every pixel of sky below the
	 * horizon from FD_FOLD - 0.5, where its land has left; past the grid's end that is land that was never drawn, so from 18.5 s to ~23 s,
	 * until the swell lifts the land's end over the horizon, a black band with stars ran along it (the release-candidate check's problem
	 * 6; with Distant Horizons the gap is far thinner and its clouds lie over it). Here those pixels, the rays below the horizon down to a
	 * little under where the field's land fades out (`hP.w`; lower down, land that has left shows the void as ever), are given the distance
	 * of the strike's ground along them (from the field's reach to 30,000 blocks) and no colour: the passes see land fogged out to the
	 * sky's own colour, as Distant Horizons' fogged land is there. Drawn before the grid with depth untouched, so every pixel of the
	 * grid's land is the grid's. Only from FD_FOLD - 0.5 to the last slam (the void's own window); never with Distant Horizons.
	 */
	public static volatile boolean horizonOn = !"off".equals(System.getProperty("orbital.fold.native.horizon"));
	private static int horizonProg, hInv, hView, hP, hTop;
	/**
	 * How far ABOVE the horizon the strip reaches (the sine of the angle: 0.03 is 1.7 degrees, ~16 px at 1080p and FOV 90; fold review,
	 * 2026-12-13; `-Dorbital.fold.native.horizontop=0` as before, `mcctl foldnative horizontop V`). The Fold's pass darkens the sky over the
	 * last 0.03 above the horizon (fold.wgsl's `under`: fd_ss(0.03, -0.015, v.y), the void it paints where its land has left), and the strip
	 * began at the horizon itself, so it ran as a dark gradient above a pale band with a hard line between: a line across the whole picture
	 * from 19 s to the reveal. Reaching up to where the pass starts to darken makes the strip's top the sky's own colour and the void's
	 * ramp never shows.
	 */
	public static volatile float horizonTop = Float.parseFloat(System.getProperty("orbital.fold.native.horizontop", "0.03"));

	private static final String HORIZON_VERT = "#version 330 core\n"
			+ "out vec2 hNdc;\n"
			+ "void main() {\n"
			+ "    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
			+ "    hNdc = p * 2.0 - 1.0;\n"
			+ "    gl_Position = vec4(hNdc, 0.0, 1.0);\n"
			+ "}\n";
	/**
	 * The strip's fragment shader. hInv: the far land's projection times the view's turn, inverted; hView: the turn; hP: the camera over
	 * the strike's ground, the field's reach, the farthest put, how far below the horizon (a sine).
	 */
	static final String HORIZON_FRAG = "#version 330 core\n"
			+ "in vec2 hNdc;\n"
			+ "uniform mat4 hInv;\n"
			+ "uniform mat4 hView;\n"
			+ "uniform vec4 hP;\n"
			+ "uniform float hTop;\n"
			+ "layout(location = 0) out vec4 oCol;\n"
			+ "layout(location = 1) out vec4 oDist;\n"
			+ "void main() {\n"
			// (a far point on the pixel's ray, not one near the eye: the walking bob in the projection swings a near one's direction)
			+ "    vec4 q = hInv * vec4(hNdc, 0.999, 1.0);\n"
			+ "    vec3 d = normalize(q.xyz / q.w);\n"
			+ "    if (d.y >= hTop || d.y < -hP.w) {\n"
			+ "        discard;\n"
			+ "    }\n"
			+ "    float s = clamp(hP.x / max(-d.y, 0.0001), hP.y, hP.z);\n"
			+ "    oCol = vec4(0.0);\n"
			+ "    oDist = vec4(-(hView * vec4(d * s, 1.0)).z, 0.0, 0.0, 1.0);\n"
			+ "}\n";

	private static void horizonProgram() {
		if (horizonProg != 0) {
			return;
		}
		int v = shader(GL20C.GL_VERTEX_SHADER, HORIZON_VERT), f = shader(GL20C.GL_FRAGMENT_SHADER, HORIZON_FRAG);
		int p = GL20C.glCreateProgram();
		GL20C.glAttachShader(p, v);
		GL20C.glAttachShader(p, f);
		GL20C.glLinkProgram(p);
		GL20C.glDeleteShader(v);
		GL20C.glDeleteShader(f);
		if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == 0) {
			String log = GL20C.glGetProgramInfoLog(p);
			GL20C.glDeleteProgram(p);
			throw new IllegalStateException("the Fold's horizon past the far land did not link: " + log);
		}
		horizonProg = p;
		hInv = GL20C.glGetUniformLocation(p, "hInv");
		hView = GL20C.glGetUniformLocation(p, "hView");
		hP = GL20C.glGetUniformLocation(p, "hP");
		hTop = GL20C.glGetUniformLocation(p, "hTop");
	}

	/**
	 * With Distant Horizons (fold review, 2026-12-13; `-Dorbital.fold.native.dhhorizon=off`, `mcctl foldnative dhhorizon off`): the same
	 * strip for the sky past Distant Horizons' land, given to the passes by the DH depth merge (dhmerge.fsh) instead of the far land's
	 * picture. Distant Horizons' land ends (its reach, 4,096 blocks at 256 chunks) a little under the horizon, and the Fold's void is
	 * painted over the sky between: a dark band with stars along the whole horizon from 19 s to the reveal.
	 */
	public static volatile boolean dhHorizon = !"off".equals(System.getProperty("orbital.fold.native.dhhorizon"));

	/**
	 * For the DH depth merge (StrikeDepth.mergeDh): {the sine above the horizon, the sine below it, the camera's height over the strike's
	 * ground, the farthest it is put}, or {0, 0, 0, 0} when the strip is not on now (no Fold live, out of its window, switched off).
	 * `reach`: where Distant Horizons' land ends, blocks; `far` the merged projection's far plane.
	 */
	public static float[] horizonForDh(boolean foldLive, double camY, float reach, float far) {
		if (!foldLive || !horizonOn || !dhHorizon) {
			return new float[4];
		}
		float[] w = WorldWarp.params();
		if (!horizonAt(w[3])) {
			return new float[4];
		}
		float h = (float) (camY - (w[1] + 1.0));
		return new float[] {Math.max(0f, horizonTop), horizonLow(h, reach), Math.max(h, 1f), far};
	}

	/** Whether the strip goes in at strike second `t`: FD_FOLD - 0.5 (fold.wgsl's void) to the last slam. */
	static boolean horizonAt(float t) {
		return t >= FdGeo.FD_GENTLE_TO + 0.5f && t < FdGeo.FD_REVEAL;
	}

	/**
	 * How far below the horizon the strip reaches (a sine): to where land of the strike's ground `h` under the camera lies 0.85 of the
	 * field's `reach` off (where the field starts to fade out), and a little more for the land's own rise and fall there.
	 */
	static float horizonLow(float h, float reach) {
		float hh = Math.max(h, 0f), far = 0.85f * reach;
		return (float) (hh / Math.sqrt(hh * hh + far * far)) + 0.02f;
	}

	/** The strip drawn into the far land's picture (its framebuffer bound), before the grid. Leaves depth testing and writing on. */
	private static void horizon(Matrix4f projView, Matrix4f view) {
		float[] w = WorldWarp.params();
		if (!horizonOn || horizonProg == 0 || !horizonAt(w[3])) {
			return;
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		float reach = REACH, h = (float) (cam.y - (w[1] + 1.0));
		GL11C.glDisable(GL11C.GL_DEPTH_TEST);
		GL11C.glDepthMask(false);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			GL20C.glUseProgram(horizonProg);
			GL30C.glBindVertexArray(resolveVao);
			GL20C.glUniformMatrix4fv(hInv, false, new Matrix4f(projView).invert().get(stack.mallocFloat(16)));
			GL20C.glUniformMatrix4fv(hView, false, view.get(stack.mallocFloat(16)));
			GL20C.glUniform4f(hP, Math.max(h, 1f), reach, 30000f, horizonLow(h, reach));
			GL20C.glUniform1f(hTop, Math.max(0f, horizonTop));
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		} finally {
			GL11C.glEnable(GL11C.GL_DEPTH_TEST);
			GL11C.glDepthMask(true);
		}
	}

	/** For measuring (`mcctl foldnative farprog off`): the far cells drawn with `foldripple` too. */
	public static volatile boolean farOn = !"off".equals(System.getProperty("orbital.fold.native.farprog"));

	/** Program `p` bound and its numbers filled. */
	private static void fill(Prog p, Matrix4f projView, Matrix4f view, float[] fog, float bright, float[] tint, float fade, float clip) {
		Minecraft mc = Minecraft.getInstance();
		GL20C.glUseProgram(p.id);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			GL20C.glUniformMatrix4fv(p.uCombined, false, projView.get(stack.mallocFloat(16)));
			GL20C.glUniformMatrix4fv(p.farView, false, view.get(stack.mallocFloat(16)));
			GL20C.glUniform1f(p.uFrameMod8, -1f);
			GL20C.glUniform1f(p.uViewW, (float) mc.gameRenderer.mainRenderTarget().width);
			GL20C.glUniform1f(p.uViewH, (float) mc.gameRenderer.mainRenderTarget().height);
			GL20C.glUniform4f(p.farFog, fog[0], fog[1], fog[2], fog[3]);
			GL20C.glUniform4f(p.farDay, bright * tint[0], bright * tint[1], bright * tint[2], fade);
			GL20C.glUniform1f(p.farClip, clip);
			// ---- the warp's numbers, as Distant Horizons' land is handed them (DhWarpProgram.fillUniformData) ----
			float[] w = WorldWarp.params();
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
			FloatBuffer six = stack.mallocFloat(24);
			six.put(w, 0, 16);
			six.put(cx).put(cy).put(cz).put(0f);
			six.put((float) (cam.x - cx)).put((float) (cam.y - cy)).put((float) (cam.z - cz)).put(1f);
			six.flip();
			GL20C.glUniform4fv(p.orbWarp, six);
			float sunA = WarpRender.sunAngle();
			GL20C.glUniform4f(p.orbSky, 0.47f, 0.65f, 1.0f, 1f);
			GL20C.glUniform4f(p.orbSun, (float) Math.cos(sunA), (float) Math.sin(sunA), 0f, sunA);
			GL20C.glUniformMatrix4fv(p.orbViewProj, false, new Matrix4f().m23(1f).m33(0f).get(stack.mallocFloat(16)));
			if (p.orbWarpData >= 0) {
				float[] d = WorldWarp.dataAt(cam.x, cam.z);
				FloatBuffer data = stack.callocFloat(256);
				data.put(d, 0, Math.min(d.length, 256));
				data.position(0).limit(256);
				GL20C.glUniform4fv(p.orbWarpData, data);
			}
			float reach = REACH;
			GL20C.glUniform4f(p.orbCopyNow, 0f, reach, 0f, 0f);
			GL20C.glUniform4f(p.orbFogU, 0f, reach, 0f, reach);
			GL20C.glUniform1f(p.orbOwnY, 0f);
			GL20C.glUniform4f(p.orbPlain, 0f, 0f, 1f, 0f);
		}
	}

	/**
	 * The grid's fragment shader without Distant Horizons: the warp's `world_fragment` (`warp`, its generated GLSL) on the field's colour
	 * lit by the far land's daylight, its slopes shaded by their facing, the real chunks' cylinder and `early`'s zone left out as with
	 * Distant Horizons, fogged by the game's fog numbers as the far land is, into the far land's picture: colour with its coverage, and
	 * the distance along the view (its depth for the strike passes).
	 */
	static String fragment(String warp) {
		return "#version 330 core\n"
				+ "\n// ---- Orbital Laser: the world warp ----\n"
				+ WarpShaders.dhUniforms()
				+ "in vec3 orbHome;\n"
				+ "in vec3 orbAt;\n"
				+ "in float orbCut;\n"
				+ "in vec3 orbTint;\n"
				+ "vec4 sprite(vec2 uv, uint layer) {\n"
				+ "    return vec4(1.0);\n"
				+ "}\n"
				+ warp
				+ "// ---- end of the world warp ----\n\n"
				+ "uniform sampler2D orbCA0;\nuniform sampler2D orbCW0;\nuniform sampler2D orbCA1;\nuniform sampler2D orbCW1;\n"
				+ "uniform vec4 orbFieldA;\n"
				+ "uniform vec4 orbFieldB;\n"
				+ "uniform float orbShade;\n"
				+ "uniform vec4 orbKeepG;\n"
				+ "uniform vec2 orbKeepH;\n"
				+ "uniform float orbKeepS;\n"
				+ FoldNative.SODIUM_DRAWS
				+ "uniform mat4 orbFarView;\n"
				+ "uniform vec4 orbFarFog;\n"
				+ "uniform vec4 orbFarDay;\n"
				+ "uniform float orbFarClip;\n"
				+ "layout(location = 0) out vec4 oCol;\n"
				+ "layout(location = 1) out vec4 oDist;\n"
				+ "float orbSs(float a, float b, float x) { float u = clamp((x - a) / (b - a), 0.0, 1.0); return u * u * (3.0 - 2.0 * u); }\n"
				+ "float orbLin(float d, float a, float b) { return b <= a ? (d >= b ? 1.0 : 0.0) : clamp((d - a) / (b - a), 0.0, 1.0); }\n"
				+ "void main() {\n"
				// (where the real chunks are drawn: within the cut (`near`) while it is on, else the render distance's cylinder, as the far land)
				// (Fold round 2, `after`: within the band's inner edge, and only where Sodium really draws (up and down too: flying high, it
				// draws nothing under the player); in the band the grid lies under Sodium's land as that thins out)
				+ "    if (orbFieldB.w > 0.0) {\n"
				+ "        if (dot(orbHome.xz, orbHome.xz) < orbFieldB.w * orbFieldB.w && orbSodiumDraws(orbHome)) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "    } else if (max(length(orbHome.xz), abs(orbHome.y)) < orbFarClip) {\n"
				+ "        discard;\n"
				+ "    }\n"
				// (`early`: the zone round the target left to Sodium's sections where they are drawn; past them the grid is the only land)
				+ "    if (orbKeepG.z > 0.0) {\n"
				+ "        vec2 orbKo = orbHome.xz - orbKeepG.xy;\n"
				+ "        float orbE = fract(52.9829189 * fract(dot(gl_FragCoord.xy + vec2(5.588238, 3.137), vec2(0.06711056, 0.00583715))));\n"
				+ "        if (length(orbKo) < orbKeepG.z * (1.0 - 0.08 * orbE) && length(orbHome.xz) < orbKeepH.x && orbSodiumDraws(orbHome) && orbKeepS > 0.999) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "    }\n"
				+ "    vec2 p = orbHome.xz - orbFieldA.xy;\n"
				+ "    float px = max(length(dFdx(p)), length(dFdy(p)));\n"
				+ "    vec4 ca; vec4 cw;\n"
				+ "    if (max(abs(p.x), abs(p.y)) < orbFieldA.w) {\n"
				+ "        vec2 uv = p * (0.5 / orbFieldA.w) + 0.5; float l = clamp(log2(px / orbFieldB.y), 0.0, 2.0);\n"
				+ "        ca = textureLod(orbCA0, uv, l); cw = textureLod(orbCW0, uv, l);\n"
				+ "    } else {\n"
				+ "        vec2 uv = p * (0.5 / orbFieldB.x) + 0.5; float l = clamp(log2(px / orbFieldB.z), 0.0, 2.0);\n"
				+ "        ca = textureLod(orbCA1, uv, l); cw = textureLod(orbCW1, uv, l);\n"
				+ "    }\n"
				+ "    if (ca.a < 0.5 && cw.a < 0.02) {\n"
				+ "        discard;\n"
				+ "    }\n"
				+ "    float t = orbWarp[0].w;\n"
				+ "    vec3 col = ca.rgb / max(ca.a, 1.0e-4);\n"
				+ "    if (orbShade > 0.5) {\n"
				+ "        vec3 n = normalize(cross(dFdx(orbHome), dFdy(orbHome)));\n"
				+ "        col *= n.y * n.y + 0.8 * n.z * n.z + 0.6 * n.x * n.x;\n"
				+ "    }\n"
				+ "    float a = 1.0;\n"
				+ "    if (cw.a >= 0.02) {\n"
				+ "        vec3 wc = cw.rgb / cw.a;\n"
				// (the water made solid as the game's is, from the tear (world_fragment's rule, for the field's one surface))
				+ "        a = cw.a;\n"
				+ "        if (a < 0.98) {\n"
				+ "            a = mix(a, 0.97, orbSs(16.0, 19.0, t) * (1.0 - orbSs(48.5, 49.3, t)));\n"
				+ "        }\n"
				+ "        col = ca.a < 0.5 ? wc : mix(col, wc, a);\n"
				+ "    }\n"
				+ "    Painted orbP = world_fragment(Fragment(orbHome, orbAt, vec2(0.0), 0u, vec4(col * orbFarDay.rgb * orbTint, a), vec2(15.0, 0.0), orbCut, 0u, gl_FrontFacing));\n"
				+ "    if (orbP.color.a < 0.0) {\n"
				+ "        discard;\n"
				+ "    }\n"
				// (fogged as Distant Horizons fogs its land under the warp, by where it is drawn: from 0.8 to 2 of the land's reach (Distant
				// Horizons' own from 0.4 to 1 of its, ~4,096 blocks), and the game's environment's fog (water, blindness); as much as the warp's
				// paint says. The render distance's fog, pushed out to the far land's edge, fogged the land the fold lifts overhead to the sky's
				// colour. The field's edge faded out by where the land really is, so its end isn't a line)
				+ "    float orbR = orbCopyNow.y;\n"
				+ "    float orbD = length(orbAt);\n"
				+ "    float fog = max(orbLin(orbD, 0.8 * orbR, 2.0 * orbR), orbLin(orbD, orbFarFog.z, orbFarFog.w)) * clamp(orbP.fog, 0.0, 1.0);\n"
				+ "    fog = max(fog, orbSs(0.85 * orbR, orbR, length(orbHome.xz)));\n"
				+ "    oCol = vec4(orbP.color.rgb, (1.0 - fog) * orbFarDay.w);\n"
				+ "    oDist = vec4(-(orbFarView * vec4(orbAt, 1.0)).z, 0.0, 0.0, 1.0);\n"
				+ "}\n";
	}

	/**
	 * The far land's picture with this frame's grid in it, drawn before the game's terrain (FarLand.beforeTerrain): the seam's colour the
	 * terrain's warp crossfades the band's real land into (FoldBlend), as Distant Horizons' picture is with it. Null: none this frame.
	 */
	public static void seamPicture(com.mojang.renderpearl.api.textures.GpuTextureView v) {
		FoldBlend.picture(v, v == null ? "far land: none" : "far land");
	}

	public static String describe() {
		return "far " + (on ? "on" : "off") + (dh() ? " (Distant Horizons: not used)" : "") + (failed ? " FAILED (" + why + ")" : "") + " programs "
				+ PROGS.values().stream().map(p -> p.warp + ":" + p.state + (p.primed ? "" : "/unprimed")).toList() + " setup " + setUp + " step " + step
				+ " ready " + ready + " field " + resolved + " fill " + String.format("%.1f", fillMs) + " ms drawing " + (chosen == null ? "none" : chosen.warp) + " horizon " + (horizonOn ? "on" : "off");
	}
}
