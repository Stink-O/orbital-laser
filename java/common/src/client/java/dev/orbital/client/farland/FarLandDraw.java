package dev.orbital.client.farland;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import dev.orbital.client.mixin.GlTextureInvoker;
import dev.orbital.client.mixin.GlTextureViewInvoker;
import dev.orbital.farland.FarField;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL45C;

/**
 * The far land drawn (plain OpenGL, on the render thread, outside the game's render passes, every state it changes put back):
 * <ol>
 * <li>the field's four levels as two texture arrays (heights, R32F; colour and flags, RGBA8), a coarser level's middle filled from the
 * finer level's 2 by 2 cells (the Fold's grid reads them: FoldFar);</li>
 * <li>the field drawn as blocky columns, as Distant Horizons draws its far land and the game builds its own: each cell a flat top at a whole
 * block's height and straight walls down to its lower neighbours (the finest level's height at two points along each edge, so the levels
 * meet with no gap), from no vertex buffer
 * at all (`gl_VertexID`: 4 levels x 128 x 128 cells x 5 faces), into a picture of its own (colour, the fog's coverage, and the distance
 * along the view, with a depth of its own) in a projection reaching 8,192 blocks; nothing where the game has drawn its own land
 * (FarMask, a byte a chunk round the camera: the far land fills every chunk the game has not got or not meshed yet, and fades out
 * as the game's comes);</li>
 * <li>laid onto the game's picture where the game's depth is sky (its land, clouds and all else stay in front), by its fog: the game's
 * fog numbers this frame (FarFogMixin has pushed its render distance's fog out while the far land shows), the sky's own colour as the fog's;
 * and over what the game drew under the far land's own surface in a chunk it has not drawn whole ({@link #under}).</li>
 * </ol>
 * The distance picture is handed to the strike passes' ground merge ({@link #distView}), so their dust and land lie on this land.
 */
final class FarLandDraw {
	private FarLandDraw() {}

	private static final int N = FarField.N, LEVELS = FarField.LEVELS;
	static final float FAR = 8192f, NEAR = 1f;

	private static int hTex, cTex;
	/** The field before the last one came (a refresh: the strike's land as it ended), morphed from over MORPH seconds. */
	private static int hPrev, cPrev;
	private static long morphFrom;
	static final float MORPH = 2.5f;
	private static int gridProg, compProg, vao;
	private static int uHP, uCP, uMorph;
	private static int uSmooth, uLight, uLit, uPlanes, uT, uSunk;
	/** The corners' pass (PREP_FRAG): its program, uniforms, texture array and framebuffer, and what it was last made for. */
	private static int prepProg, puH, puC, puHP, puCP, puMorph, puSmooth, puLevel, tTex, prepFbo, prepVersion = -1;
	private static boolean prepSmooth, prepMorph;
	private static int uH, uC, uProjView, uView, uOrigin, uBright, uTint, uFog, uFade, uCH, uCC;
	/** Where the game has drawn its own land (FarMask: a byte a chunk round the camera), on the card, its size, and its uniforms. */
	private static int mTex, mSide, uM, uMaskO, uMaskN;
	private static FarMask maskNext;
	private static float maskOX, maskOZ;
	private static int cuZc, cuZk, cuZkr, cuNzc, cuNzk, cuDist, cuUnder, cuView, cuFar, cuDepth, cuH, cuC, cuM, cuMaskO, cuMaskN, cuOrigin, cuInv, cuSea, cuEdge, cuRes, cuZ01, cuBright, cuTint, cuFog, cuFade, cuDbg;
	/** The sea's top (blocks from the camera), the game's projection and view inverted, for the sea's edge (COMP_FRAG); `seaEdge` off: none. */
	private static float seaY;
	private static final Matrix4f INV = new Matrix4f();
	private static boolean seaEdge;
	/**
	 * What the game drew under the far land's surface in a chunk it has not drawn whole, hidden (COMP_FRAG's `under`; `mcctl farland under
	 * off`: as before). A chunk still loading has its lower sections meshed before its surface's (the game meshes what it has, and a strike
	 * that holds back the game's chunk generation while its own land loads, world/WorkerCap, leaves chunks so for seconds): the caves and
	 * stone faces under the land, which the game draws and the sky shows round, stayed in front of the far land standing in for that chunk,
	 * dark holes in it (Kyle, the Earthquake on NeoForge with FAR LAND: ALWAYS, 2026-12-13: "the world generation stops in certain areas").
	 * The far land now stays in front of what the game drew farther than it along the eye's ray there, by the mask (`1 - mask`, as it fades).
	 */
	private static boolean under;
	private static final Matrix4f VIEW = new Matrix4f();
	private static int fbo, colTex, distTex, depthTex, fbW, fbH;
	private static int compFbo, compFor;
	private static GpuTextureView distView;
	private static int distViewId;
	static long drawNs;
	/** How many fields have been put on the card (FoldFar fills the Fold's grid again from each new one). */
	static int version;

	/** The field's heights and colours on the card (texture arrays, the newest), or 0 (FoldFar). */
	static int heights() {
		return hTex;
	}

	static int colours() {
		return cTex;
	}

	/** The field's levels uploaded (once a field arrives); `morph`: the one drawn till now kept, and morphed from (a refresh of the same place). */
	static void upload(byte[] raw, boolean morph) {
		float[][] h = new float[LEVELS][N * N];
		int[][] c = new int[LEVELS][N * N];
		int[][] order = FarField.order();
		for (int k = 0; k < LEVELS; k++) {
			java.util.Arrays.fill(h[k], FarField.NONE);
		}
		for (int n = 0; n < order.length; n++) {
			int k = order[n][0], i = order[n][1], j = order[n][2];
			h[k][j * N + i] = FarField.height(raw, n);
			c[k][j * N + i] = FarField.rgb(raw, n) << 8 | FarField.flags(raw, n);
		}
		// (a coarser level's middle from the finer level's 2 by 2 cells: their mean height (what the Fold's grid reads, and what a coarse cell
		// beside it smooths its corners to when `smooth` is on; the blocky grid draws none of these cells), and the highest one's colour and flags)
		for (int k = 1; k < LEVELS; k++) {
			for (int j = FarField.INNER_LO; j < FarField.INNER_HI; j++) {
				for (int i = FarField.INNER_LO; i < FarField.INNER_HI; i++) {
					float best = FarField.NONE, sum = 0f;
					int col = 0, got = 0;
					for (int d = 0; d < 4; d++) {
						int fi = (i - FarField.INNER_LO) * 2 + (d & 1), fj = (j - FarField.INNER_LO) * 2 + (d >> 1);
						float v = h[k - 1][fj * N + fi];
						if (v > FarField.NONE) {
							sum += v;
							got++;
						}
						if (v > best) {
							best = v;
							col = c[k - 1][fj * N + fi];
						}
					}
					h[k][j * N + i] = got == 0 ? FarField.NONE : sum / got;
					c[k][j * N + i] = col;
				}
			}
		}
		FloatBuffer hb = BufferUtils.createFloatBuffer(N * N * LEVELS);
		ByteBuffer cb = BufferUtils.createByteBuffer(N * N * LEVELS * 4);
		for (int k = 0; k < LEVELS; k++) {
			for (int n = 0; n < N * N; n++) {
				hb.put(h[k][n]);
				int v = c[k][n];
				cb.put((byte) (v >>> 24)).put((byte) (v >>> 16)).put((byte) (v >>> 8)).put((byte) v);
			}
		}
		hb.flip();
		cb.flip();
		Saved s = Saved.take();
		try {
			if (morph && hTex != 0) {
				int h0 = hPrev, c0 = cPrev;
				hPrev = hTex;
				cPrev = cTex;
				hTex = h0;
				cTex = c0;
				morphFrom = System.nanoTime();
			} else {
				morphFrom = 0L;
			}
			if (hTex == 0) {
				hTex = GL11C.glGenTextures();
				cTex = GL11C.glGenTextures();
			}
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, hTex);
			GL12C.glTexImage3D(GL30C.GL_TEXTURE_2D_ARRAY, 0, GL30C.GL_R32F, N, N, LEVELS, 0, GL11C.GL_RED, GL11C.GL_FLOAT, hb);
			params();
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, cTex);
			GL12C.glTexImage3D(GL30C.GL_TEXTURE_2D_ARRAY, 0, GL11C.GL_RGBA8, N, N, LEVELS, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, cb);
			params();
			version++;
		} finally {
			s.put();
		}
	}

	private static void params() {
		GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
	}

	/**
	 * The mask of where the game has drawn its own land for the next draw (FarMask, made this frame), its corner (chunk {@code m.x0},
	 * {@code m.z0}) at (`ox`, `oz`) blocks from the camera. Put on the card by the draw when it changed.
	 */
	static void sea(boolean on, float seaRel, Matrix4f invGamePV) {
		seaEdge = on;
		seaY = seaRel;
		if (invGamePV != null) {
			INV.set(invGamePV);
		}
	}

	/** At most this many of a warp's circles and capsules are kept out of {@link #under} (more: it is left off). */
	static final int ZONES = 4;
	/** A warp's circles (x, z less the camera's, r) and capsules (x0, z0, x1, z1 less the camera's; r), for COMP_FRAG's `moved`. */
	private static final float[] ZC = new float[ZONES * 3], ZK = new float[ZONES * 4], ZKR = new float[ZONES];
	private static int nzc, nzk;

	/**
	 * The far land over what the game drew under it in chunks not drawn whole ({@link #under}): `view` the view's rotation; `moving` where
	 * a world warp may have moved the game's land (WarpCull.moving: null none, else its circles and capsules), left as the game drew it;
	 * `camX`/`camZ` the camera's place.
	 */
	static void under(boolean on, Matrix4f view, double[][] moving, double camX, double camZ) {
		nzc = nzk = 0;
		if (on && moving != null) {
			double[] c = moving[0], k = moving[1];
			if (c.length / 3 > ZONES || k.length / 5 > ZONES) {
				on = false;
			} else {
				for (int i = 0; i + 2 < c.length; i += 3, nzc++) {
					ZC[nzc * 3] = (float) (c[i] - camX);
					ZC[nzc * 3 + 1] = (float) (c[i + 1] - camZ);
					ZC[nzc * 3 + 2] = (float) c[i + 2];
				}
				for (int i = 0; i + 4 < k.length; i += 5, nzk++) {
					ZK[nzk * 4] = (float) (k[i] - camX);
					ZK[nzk * 4 + 1] = (float) (k[i + 1] - camZ);
					ZK[nzk * 4 + 2] = (float) (k[i + 2] - camX);
					ZK[nzk * 4 + 3] = (float) (k[i + 3] - camZ);
					ZKR[nzk] = (float) k[i + 4];
				}
			}
		}
		under = on;
		if (view != null) {
			VIEW.set(view);
		}
	}

	static void mask(FarMask m, float ox, float oz) {
		maskNext = m;
		maskOX = ox;
		maskOZ = oz;
	}

	/**
	 * Draws the far land this frame and lays it onto the game's picture. `originX/Z` the field's middle less the camera, `camY` the
	 * camera's height, `clip` the render distance's radius (for the Fold's grid only: the far land itself is left out where the game
	 * has drawn its own land, {@link #mask}), `fade` 0..1, `fog` the game's fog numbers this
	 * frame (render distance's start and end, environment's start and end), `bright`/`tint` the daylight.
	 */
	static boolean draw(RenderTarget main, Matrix4f proj, Matrix4f viewRot, float originX, float originZ, float camY, float clip, float fade,
			float[] fog, float bright, float[] tint) {
		return draw(main, proj, viewRot, originX, originZ, camY, clip, fade, fog, bright, tint, false);
	}

	/**
	 * As above; `foldGrid`: the Fold's grid (client/warp/FoldFar: its land through the Fold's warp, its field filled from this one) drawn into
	 * the far land's picture in place of its columns (Fold round 2, `nodh`), laid onto the game's picture and handed to the passes the same.
	 */
	static boolean draw(RenderTarget main, Matrix4f proj, Matrix4f viewRot, float originX, float originZ, float camY, float clip, float fade,
			float[] fog, float bright, float[] tint, boolean foldGrid) {
		if (hTex == 0 || !(main.getColorTexture() instanceof GlTexture col) || !(main.getDepthTexture() instanceof GlTexture dep)) {
			return false;
		}
		long t0 = System.nanoTime();
		Saved s = Saved.take();
		try {
			programs();
			target(main.width, main.height);
			// (1) the field into its own picture (the Fold's grid: already, before the game's terrain, when gridEarly drew it this frame)
			boolean early = foldGrid && earlyDrawn;
			if (!early) {
				clearTarget();
			}
			if (foldGrid) {
				if (!early) {
					dev.orbital.client.warp.FoldFar.draw(new Matrix4f(proj).mul(viewRot), viewRot, fog, bright, tint, fade, clip);
				}
			} else {
				float morph = morphFrom == 0L || hPrev == 0 ? 1f : Math.min(1f, (System.nanoTime() - morphFrom) / 1e9f / MORPH);
				float eased = morph * morph * (3f - 2f * morph);
				corners(morph < 1f, eased);
				GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
				GL11C.glViewport(0, 0, fbW, fbH);
				GL11C.glEnable(GL11C.GL_DEPTH_TEST);
				GL20C.glUseProgram(gridProg);
				GL30C.glBindVertexArray(vao);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, hTex);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 1);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, cTex);
				GL20C.glUniform1i(uH, Saved.UNIT);
				GL20C.glUniform1i(uC, Saved.UNIT + 1);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 2);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, morph < 1f ? hPrev : hTex);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 3);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, morph < 1f ? cPrev : cTex);
				GL20C.glUniform1i(uHP, Saved.UNIT + 2);
				GL20C.glUniform1i(uCP, Saved.UNIT + 3);
				// (eased: the land settles into its new shape)
				GL20C.glUniform1f(uMorph, eased);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 6);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, tTex);
				GL20C.glUniform1i(uT, Saved.UNIT + 6);
				FloatBuffer m = BufferUtils.createFloatBuffer(16);
				GL20C.glUniformMatrix4fv(uProjView, false, new Matrix4f(proj).mul(viewRot).get(m));
				GL20C.glUniformMatrix4fv(uView, false, new Matrix4f(viewRot).get(m));
				GL20C.glUniform3f(uOrigin, originX, -camY, originZ);
				uploadMask();
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 4);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, mTex);
				GL20C.glUniform1i(uM, Saved.UNIT + 4);
				GL20C.glUniform2f(uMaskO, maskOX, maskOZ);
				GL20C.glUniform1f(uMaskN, mSide);
				GL20C.glUniform1f(uBright, bright);
				GL20C.glUniform3f(uTint, tint[0], tint[1], tint[2]);
				GL20C.glUniform4f(uFog, fog[0], fog[1], fog[2], fog[3]);
				GL20C.glUniform1f(uFade, fade);
				GL20C.glUniform1i(uSmooth, smooth ? 1 : 0);
				GL20C.glUniform1i(uSunk, sunk ? 1 : 0);
				// (the view's four sides, for the grid's culling; `mcctl farland cull off`: planes that cull nothing)
				Matrix4f pv = new Matrix4f(proj).mul(viewRot);
				float[] pl = new float[16];
				org.joml.Vector4f v4 = new org.joml.Vector4f();
				for (int q = 0; q < 4; q++) {
					if (cull) {
						pv.frustumPlane(q, v4);
					} else {
						v4.set(0f, 0f, 0f, 1f);
					}
					pl[q * 4] = v4.x;
					pl[q * 4 + 1] = v4.y;
					pl[q * 4 + 2] = v4.z;
					pl[q * 4 + 3] = v4.w;
				}
				GL20C.glUniform4fv(uPlanes, pl);
				int lm = lit ? lightmapId() : 0;
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 5);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, lm);
				GL20C.glUniform1i(uLight, Saved.UNIT + 5);
				GL20C.glUniform1i(uLit, lm != 0 ? 1 : 0);
				GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, LEVELS * N * N * 30);
			}
			// (2) laid onto the game's picture where it shows sky
			if (compFor != col.glId()) {
				if (compFbo == 0) {
					compFbo = GL30C.glGenFramebuffers();
				}
				GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, compFbo);
				GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, col.glId(), 0);
				GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0});
				compFor = col.glId();
			}
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, compFbo);
			GL11C.glViewport(0, 0, main.width, main.height);
			GL11C.glDisable(GL11C.GL_DEPTH_TEST);
			GL11C.glDepthMask(false);
			GL11C.glEnable(GL11C.GL_BLEND);
			GL14C.glBlendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ZERO, GL11C.GL_ONE);
			GL20C.glUseProgram(compProg);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, colTex);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 1);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, dep.glId());
			int cmp = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE);
			if (cmp != GL11C.GL_NONE) {
				GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE, GL11C.GL_NONE);
			}
			GL20C.glUniform1i(cuFar, Saved.UNIT);
			GL20C.glUniform1i(cuDepth, Saved.UNIT + 1);
			// (the sea's edge: the field's colours and heights, the mask)
			boolean edge = seaEdge && !foldGrid && mTex != 0;
			boolean low = under && !foldGrid && mTex != 0;
			GL20C.glUniform1i(cuEdge, edge ? 1 : 0);
			GL20C.glUniform1i(cuDbg, paint ? 1 : 0);
			GL20C.glUniform1i(cuUnder, low ? 1 : 0);
			if (edge || low) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 2);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, hTex);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 3);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, cTex);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 4);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, mTex);
				GL20C.glUniform1i(cuH, Saved.UNIT + 2);
				GL20C.glUniform1i(cuC, Saved.UNIT + 3);
				GL20C.glUniform1i(cuM, Saved.UNIT + 4);
				GL20C.glUniform2f(cuMaskO, maskOX, maskOZ);
				GL20C.glUniform1f(cuMaskN, mSide);
				GL20C.glUniform3f(cuOrigin, originX, -camY, originZ);
				FloatBuffer im = BufferUtils.createFloatBuffer(16);
				GL20C.glUniformMatrix4fv(cuInv, false, INV.get(im));
				GL20C.glUniform1f(cuSea, seaY);
				GL20C.glUniform2f(cuRes, main.width, main.height);
				GL20C.glUniform1i(cuZ01, zeroToOne() ? 1 : 0);
				GL20C.glUniform1f(cuBright, bright);
				GL20C.glUniform3f(cuTint, tint[0], tint[1], tint[2]);
				GL20C.glUniform4f(cuFog, fog[0], fog[1], fog[2], fog[3]);
				GL20C.glUniform1f(cuFade, fade);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 5);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, distTex);
				GL20C.glUniform1i(cuDist, Saved.UNIT + 5);
				GL20C.glUniformMatrix4fv(cuView, false, VIEW.get(BufferUtils.createFloatBuffer(16)));
				GL20C.glUniform1i(cuNzc, nzc);
				GL20C.glUniform1i(cuNzk, nzk);
				GL20C.glUniform3fv(cuZc, ZC);
				GL20C.glUniform4fv(cuZk, ZK);
				GL20C.glUniform1fv(cuZkr, ZKR);
			}
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
			if (cmp != GL11C.GL_NONE) {
				GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE, cmp);
			}
		} finally {
			earlyDrawn = false;
			s.put();
		}
		drawNs = System.nanoTime() - t0 + earlyNs;
		earlyNs = 0L;
		return true;
	}

	/** The far land's picture bound and cleared for step (1) of {@link #draw} (state set as the field's draw wants it). */
	private static void clearTarget() {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
		GL11C.glViewport(0, 0, fbW, fbH);
		GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
		GL11C.glDisable(GL11C.GL_BLEND);
		GL11C.glDisable(GL11C.GL_CULL_FACE);
		GL11C.glEnable(GL11C.GL_DEPTH_TEST);
		GL11C.glDepthFunc(GL11C.GL_LESS);
		GL11C.glDepthMask(true);
		GL11C.glColorMask(true, true, true, true);
		GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
		GL11C.glClearColor(0f, 0f, 0f, 0f);
		GL11C.glClearDepth(1.0);
		GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
	}

	/**
	 * Whether the Fold's grid was drawn into the far land's picture this frame before the game's terrain ({@link #gridEarly}): {@link #draw}
	 * then only lays it on. Cleared by each draw.
	 */
	private static boolean earlyDrawn;
	private static long earlyNs;

	/**
	 * The Fold's grid (client/warp/FoldFar) drawn into the far land's picture before the game's terrain (polish-far, 2026-12-13: FarLand.beforeTerrain,
	 * LevelRenderer.prepareTranslucents), so the terrain's warp crossfades the seam's band of real land into it pixel by pixel (FoldBlend),
	 * as it does into Distant Horizons' picture, in place of dropping whole block columns (the black specks: through a column dropped
	 * from the sea's water the eye met the sea floor and the dark undersides of the columns round it, which the grid, laid only on the
	 * game's sky, could never cover). `w`, `h` the game's picture's size; the rest as {@link #draw}'s. True if drawn.
	 */
	static boolean gridEarly(int w, int h, Matrix4f proj, Matrix4f viewRot, float clip, float fade, float[] fog, float bright, float[] tint) {
		if (hTex == 0) {
			return false;
		}
		long t0 = System.nanoTime();
		Saved s = Saved.take();
		try {
			programs();
			target(w, h);
			clearTarget();
			dev.orbital.client.warp.FoldFar.draw(new Matrix4f(proj).mul(viewRot), viewRot, fog, bright, tint, fade, clip);
			earlyDrawn = true;
		} finally {
			s.put();
		}
		earlyNs = System.nanoTime() - t0;
		return true;
	}

	private static GpuTextureView colView;
	private static int colViewId;

	/** The far land's colour picture (the Fold's grid's, after {@link #gridEarly}) as the game's texture class, for FoldBlend; or null. */
	static GpuTextureView colView() {
		if (colTex == 0 || !(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture() instanceof GlTexture ours)) {
			return null;
		}
		if (colView == null || colViewId != colTex) {
			FrameBufferCache cache = ((GlTextureInvoker) (Object) ours).orbital$frameBufferCache();
			GlTexture tex = GlTextureInvoker.orbital$create(GpuTexture.USAGE_TEXTURE_BINDING, "Orbital far land colour", GpuFormat.RGBA8_UNORM, fbW, fbH, 1, 1,
					colTex, cache);
			colView = GlTextureViewInvoker.orbital$create(tex, 0, 1, cache);
			colViewId = colTex;
		}
		return colView;
	}

	/**
	 * Smoothed slopes and skirts (GRID_VERT; the look of 2026-12-13 before blocky-far, for measuring: `-Dorbital.farland.smooth=on`, `mcctl farland
	 * smooth on`). Off by default: every cell a flat top at a whole block's height and walls straight down to its lower neighbours, as the game's
	 * own land is built (Kyle, 2026-12-13: "Badlands should look stepped, all terrain should look blocky, it's Minecraft"); the seam's skirt kept.
	 */
	static volatile boolean smooth = "on".equals(System.getProperty("orbital.farland.smooth"));
	/**
	 * The far land under the chunks the game has drawn, sunk under its land (GRID_VERT's `vSunk`; `-Dorbital.farland.sunk=off`, `mcctl
	 * farland sunk off`: none there, as before): it shows through wherever the game's land there has a hole (polish-far, 2026-12-13).
	 */
	static volatile boolean sunk = !"off".equals(System.getProperty("orbital.farland.sunk"));
	/** The grid's cells outside the view's sides left out in its vertex shader (`mcctl farland cull off`: none, for measuring). */
	static volatile boolean cull = !"off".equals(System.getProperty("orbital.farland.cull"));
	/** Lit by the game's lightmap (`mcctl farland lit off`: by the sky's darkening, FarLand.daylight, as before). */
	static volatile boolean lit = !"off".equals(System.getProperty("orbital.farland.lit"));

	/** The game's lightmap's texture (its colour at full sky light lights the far land), or 0. */
	private static int lightmapId() {
		try {
			var v = net.minecraft.client.Minecraft.getInstance().gameRenderer.levelLightmap();
			return v instanceof com.mojang.renderpearl.backend.opengl.GlTextureView g && g.texture() instanceof GlTexture t ? t.glId() : 0;
		} catch (Throwable t) {
			return 0;
		}
	}

	/**
	 * The corners' pass (PREP_FRAG) run again when needed: a new field, a morph under way, `smooth` changed. Inside the draw's Saved; leaves
	 * its own framebuffer bound (the draw binds its own again).
	 */
	private static void corners(boolean morphing, float eased) {
		if (!smooth) {
			return; // (blocky: every top is its cell's own height + 1, GRID_VERT reads no corners)
		}
		if (!morphing && !prepMorph && prepVersion == version && prepSmooth == smooth && tTex != 0) {
			return;
		}
		if (tTex == 0) {
			tTex = GL11C.glGenTextures();
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 6);
			GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, tTex);
			GL12C.glTexImage3D(GL30C.GL_TEXTURE_2D_ARRAY, 0, GL30C.GL_RGBA32F, N, N, LEVELS, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, (FloatBuffer) null);
			params();
			prepFbo = GL30C.glGenFramebuffers();
		}
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, prepFbo);
		GL11C.glViewport(0, 0, N, N);
		GL11C.glDisable(GL11C.GL_DEPTH_TEST);
		GL11C.glDisable(GL11C.GL_BLEND);
		GL20C.glUseProgram(prepProg);
		GL30C.glBindVertexArray(vao);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT);
		GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, hTex);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 1);
		GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, cTex);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 2);
		GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, morphing ? hPrev : hTex);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 3);
		GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, morphing ? cPrev : cTex);
		GL20C.glUniform1i(puH, Saved.UNIT);
		GL20C.glUniform1i(puC, Saved.UNIT + 1);
		GL20C.glUniform1i(puHP, Saved.UNIT + 2);
		GL20C.glUniform1i(puCP, Saved.UNIT + 3);
		GL20C.glUniform1f(puMorph, morphing ? eased : 1f);
		GL20C.glUniform1i(puSmooth, smooth ? 1 : 0);
		for (int k = 0; k < LEVELS; k++) {
			GL30C.glFramebufferTextureLayer(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, tTex, 0, k);
			GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0});
			GL20C.glUniform1i(puLevel, k);
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		}
		prepVersion = version;
		prepSmooth = smooth;
		prepMorph = morphing;
	}

	/** The mask on the card (a 1 by 1 of nothing before the first: the far land drawn everywhere). Inside the draw's Saved. */
	private static void uploadMask() {
		FarMask m = maskNext;
		boolean fresh = mTex == 0;
		if (fresh) {
			mTex = GL11C.glGenTextures();
		}
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT + 4);
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, mTex);
		// (two floats a chunk: the far land's share given up to the game's (0..1), and the chunk's lowest column top (FarMask.low))
		if (m == null || m.side == 0) {
			if (fresh || mSide != 0) {
				FloatBuffer b = BufferUtils.createFloatBuffer(2);
				b.put(0, 0f).put(1, FarMask.NO_LOW);
				GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_RG32F, 1, 1, 0, GL30C.GL_RG, GL11C.GL_FLOAT, b);
				texParams();
				mSide = 0;
			}
		} else if (fresh || m.changed || m.side != mSide) {
			int n = m.side * m.side;
			FloatBuffer b = BufferUtils.createFloatBuffer(n * 2);
			for (int i = 0; i < n; i++) {
				b.put((m.bytes[i] & 0xFF) / 255f).put(m.low[i]);
			}
			b.flip();
			if (fresh || m.side != mSide) {
				GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_RG32F, m.side, m.side, 0, GL30C.GL_RG, GL11C.GL_FLOAT, b);
				texParams();
				mSide = m.side;
			} else {
				GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, m.side, m.side, GL30C.GL_RG, GL11C.GL_FLOAT, b);
			}
			m.changed = false;
		}
	}

	private static void texParams() {
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
	}

	/** This frame's distance picture (view-space distance in front of the camera, 0 where no far land), as the game's texture class. */
	static GpuTextureView distView() {
		if (distTex == 0 || !(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture() instanceof GlTexture ours)) {
			return null;
		}
		if (distView == null || distViewId != distTex) {
			FrameBufferCache cache = ((GlTextureInvoker) (Object) ours).orbital$frameBufferCache();
			GlTexture tex = GlTextureInvoker.orbital$create(GpuTexture.USAGE_TEXTURE_BINDING, "Orbital far land distance", GpuFormat.R32_FLOAT, fbW, fbH, 1, 1,
					distTex, cache);
			distView = GlTextureViewInvoker.orbital$create(tex, 0, 1, cache);
			distViewId = distTex;
		}
		return distView;
	}

	/** Everything given back to the card (no far land for a while, or the switch off). */
	static void free() {
		Saved s = Saved.take();
		try {
			freeTarget();
			if (hTex != 0) {
				GL11C.glDeleteTextures(new int[] {hTex, cTex});
				hTex = cTex = 0;
			}
			if (hPrev != 0) {
				GL11C.glDeleteTextures(new int[] {hPrev, cPrev});
				hPrev = cPrev = 0;
			}
			if (tTex != 0) {
				GL11C.glDeleteTextures(tTex);
				GL30C.glDeleteFramebuffers(prepFbo);
				tTex = prepFbo = 0;
				prepVersion = -1;
			}
			if (mTex != 0) {
				GL11C.glDeleteTextures(mTex);
				mTex = 0;
				mSide = 0;
			}
			if (compFbo != 0) {
				GL30C.glDeleteFramebuffers(compFbo);
				compFbo = 0;
				compFor = 0;
			}
		} finally {
			s.put();
		}
	}

	/** The programs built ahead (as the field comes, not on a strike's first frame, when the strike's own programs are being handed over). */
	static void prepare() {
		Saved s = Saved.take();
		try {
			programs();
		} finally {
			s.put();
		}
	}

	static boolean uploaded() {
		return hTex != 0;
	}

	private static void freeTarget() {
		if (fbo != 0) {
			GL30C.glDeleteFramebuffers(fbo);
			GL11C.glDeleteTextures(new int[] {colTex, distTex, depthTex});
			fbo = colTex = distTex = depthTex = 0;
			distView = null; // (never closed: it would delete the texture again; a new one is made with the next)
			colView = null;
		}
	}

	private static void target(int w, int h) {
		if (fbo != 0 && w == fbW && h == fbH) {
			return;
		}
		freeTarget();
		// (made on the far land's own unit, which Saved puts back: made on whatever unit the game had active, its binding there was left
		// as the depth texture behind the game's back, and the game's next draws sampled that: the real chunks black, 2026-12-05)
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + Saved.UNIT);
		colTex = tex2d(GL11C.GL_RGBA8, w, h, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE);
		distTex = tex2d(GL30C.GL_R32F, w, h, GL11C.GL_RED, GL11C.GL_FLOAT);
		depthTex = tex2d(GL30C.GL_DEPTH_COMPONENT32F, w, h, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT);
		fbo = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, colTex, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, distTex, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depthTex, 0);
		GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1});
		int st = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
		if (st != GL30C.GL_FRAMEBUFFER_COMPLETE) {
			throw new IllegalStateException("the far land's framebuffer is not complete: " + st);
		}
		fbW = w;
		fbH = h;
	}

	private static int tex2d(int format, int w, int h, int fmt, int type) {
		int t = GL11C.glGenTextures();
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, format, w, h, 0, fmt, type, (ByteBuffer) null);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		if (format == GL30C.GL_DEPTH_COMPONENT32F) {
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE, GL11C.GL_NONE);
		}
		return t;
	}

	/** Whether the game draws with a 0 to 1 depth range (glClipControl), as 26.3 does where it can. */
	static boolean zeroToOne() {
		return (GL.getCapabilities().OpenGL45 || GL.getCapabilities().GL_ARB_clip_control)
				&& GL11C.glGetInteger(GL45C.GL_CLIP_DEPTH_MODE) == GL45C.GL_ZERO_TO_ONE;
	}

	// ---- the programs -----------------------------------------------------------------------------------------------------------

	/**
	 * The mask's lookup, in both stages: the chunk under a point (blocks from the camera) from the mask's corner `uMaskO` (blocks from the
	 * camera), `uMaskN` chunks a side; 0 (the far land) outside it.
	 */
	static final String MASK_GLSL = "uniform sampler2D uM;\n"
			+ "uniform vec2 uMaskO;\n"
			+ "uniform float uMaskN;\n"
			+ "float maskAt(vec2 rel) {\n"
			+ "    vec2 q = floor((rel - uMaskO) / 16.0);\n"
			+ "    if (q.x < 0.0 || q.y < 0.0 || q.x >= uMaskN || q.y >= uMaskN) { return 0.0; }\n"
			+ "    return texelFetch(uM, ivec2(q), 0).r;\n"
			+ "}\n"
			// (a drawn chunk's lowest column top (a block's y; -30000: none), FarMask.low)
			+ "float lowAt(vec2 rel) {\n"
			+ "    vec2 q = floor((rel - uMaskO) / 16.0);\n"
			+ "    if (q.x < 0.0 || q.y < 0.0 || q.x >= uMaskN || q.y >= uMaskN) { return -30000.0; }\n"
			+ "    return texelFetch(uM, ivec2(q), 0).g;\n"
			+ "}\n";

	/**
	 * How the field's cells are drawn. Each cell is a top and four walls, from no vertex buffer (`gl_VertexID`: 4 levels x N x N cells x 5
	 * faces x 6 corners). Blocky, the default since blocky-far (2026-12-13, Kyle: "Badlands should look stepped, all terrain should look
	 * blocky, it's Minecraft"): a cell's top is flat at its height + 1, a whole number of blocks (the morph between two fields moves in
	 * whole blocks too: `hAt`), shaded as the game shades a block's top (1; its walls 0.6 east and west, 0.8 north and south, as its faces
	 * are), its walls straight down to the lower neighbour's top and a quarter block past it; a coarse level's cell is the same block, wider,
	 * so a hill is terraces whose risers are as high as the land drops between two cells, and a badlands slope the same in smaller steps.
	 * The look of farland-quality (2026-12-13; `smooth` on: `mcctl farland smooth on`, `-Dorbital.farland.smooth=on`, kept to compare and
	 * to measure what it cost) was, over the same cells:
	 * <ul>
	 * <li>the top's corners are smoothed (cells of {@link #SMOOTH_FROM} blocks and wider) where the land is a slope, not a cliff (the four cells round a corner within {@link #SLOPE} of a
	 * cell's width of each other, none of them water, all or none of them trees): their mean, the same for every cell round it, so hills and
	 * mountains read as slopes from afar and not as steps of 8 to 32 blocks; cliffs, forest edges, builds, statues and the sea stay blocky;</li>
	 * <li>a top is shaded by its slope as the game shades a block's faces (up 1, north/south 0.8, east/west 0.6, by the normal's squares),
	 * so the land's relief shows; and the whole lit by the game's own lightmap at full sky light (its time of day, gamma and night vision),
	 * as the real chunks next to it are;</li>
	 * <li>each wall hangs from the top's own edge down past its neighbour's top by a skirt: half a cell (no slits where a slope meets a step
	 * or one level meets the next; blocky, a quarter block, nothing slopes), and {@link #SEAM_SKIRT} blocks (both looks) where the neighbour is a chunk the game has drawn (the seam: the far land
	 * at the real chunks' edge stood on its neighbour's height in the field, the canopy over a forest, and the sky showed under it between
	 * the real trees: a white line round the real chunks, Kyle 2026-12-13).</li>
	 * </ul>
	 */
	static final float SLOPE = 1.25f, SEAM_SKIRT = 48f;
	/**
	 * The narrowest cells smoothed (blocks): the 4-block cells next to the real chunks stay blocky steps, as the game's land beside them is
	 * (smoothed, the badlands' terraces and the dunes went to plastic, 2026-12-13); from 8 on, where a step is a cliff no block makes.
	 */
	static final float SMOOTH_FROM = 8f;

	/** What the grid and its corners' pass share: the field's heights and colours (morphed), a cell's neighbours, a corner's top. */
	static final String FIELD_GLSL = ""
			+ "const int N = " + N + ";\n"
			+ "const int LEVELS = " + LEVELS + ";\n"
			+ "const float NONE = -30000.0;\n"
			+ "float cellOf(int k) { return float(" + FarField.CELL0 + " << k); }\n"
			// (the height of level k's cell c, morphed from the field before while a refresh comes in: land gone sinks, land new rises;
			// blocky, the morph goes in whole blocks: a cell's top is never between two block heights)
			+ "float hAt(int k, ivec2 c) {\n"
			+ "    float h = texelFetch(uH, ivec3(c, k), 0).r;\n"
			+ "    if (uMorph >= 1.0) { return h; }\n"
			+ "    float o = texelFetch(uHP, ivec3(c, k), 0).r;\n"
			+ "    if (h <= NONE || o <= NONE) { return h; }\n"
			+ "    float m = mix(o, h, uMorph);\n"
			+ "    return uSmooth == 0 ? floor(m + 0.5) : m;\n"
			+ "}\n"
			+ "vec4 cAt(int k, ivec2 c) {\n"
			+ "    vec4 v = texelFetch(uC, ivec3(c, k), 0);\n"
			+ "    return uMorph >= 1.0 ? v : vec4(mix(texelFetch(uCP, ivec3(c, k), 0).rgb, v.rgb, uMorph), v.a);\n"
			+ "}\n"
			// (the finest level's height at p (blocks from the field's middle) that has one)
			+ "float hFine(vec2 p) {\n"
			+ "    for (int k = 0; k < LEVELS; k++) {\n"
			+ "        ivec2 g = ivec2(floor(p / cellOf(k))) + N / 2;\n"
			+ "        if (g.x >= 0 && g.y >= 0 && g.x < N && g.y < N) {\n"
			+ "            float h = hAt(k, g);\n"
			+ "            if (h > NONE) { return h; }\n"
			+ "        }\n"
			+ "    }\n"
			+ "    return NONE;\n"
			+ "}\n"
			// (a neighbour of level k's cell: (height, flags); past the level's edge, the coarser level's cell there)
			+ "vec2 nb(int k, ivec2 c) {\n"
			+ "    for (int l = k; l < LEVELS; l++) {\n"
			+ "        if (c.x >= 0 && c.y >= 0 && c.x < N && c.y < N) {\n"
			+ "            float h = hAt(l, c);\n"
			+ "            return vec2(h, h <= NONE ? 0.0 : floor(texelFetch(uC, ivec3(c, l), 0).a * 255.0 + 0.5));\n"
			+ "        }\n"
			+ "        c = (c + N / 2) >> 1;\n"
			+ "    }\n"
			+ "    return vec2(NONE, 0.0);\n"
			+ "}\n"
			+ "bool isWater(float f) { return (int(f) & " + FarField.WATER + ") != 0; }\n"
			+ "bool isTree(float f) { return (int(f) & " + FarField.TREES + ") != 0; }\n"
			// (a corner's height (its top, h + 1): the four cells round it (own, beside in x, beside in z, across) smoothed to their mean where
			// they are a slope: the same for each of them, so their tops meet; else the cell's own)
			+ "float cornerTop(vec2 o, vec2 x, vec2 z, vec2 d, float c) {\n"
			+ "    if (uSmooth == 0 || c < " + SMOOTH_FROM + " || isWater(o.y) || x.x <= NONE || z.x <= NONE || d.x <= NONE) { return o.x + 1.0; }\n"
			+ "    float lo = min(min(o.x, x.x), min(z.x, d.x)), hi = max(max(o.x, x.x), max(z.x, d.x));\n"
			+ "    if (hi - lo > c * " + SLOPE + " + 1.0) { return o.x + 1.0; }\n"
			+ "    if (isWater(x.y) || isWater(z.y) || isWater(d.y)) { return o.x + 1.0; }\n"
			+ "    bool t = isTree(o.y);\n"
			+ "    if (isTree(x.y) != t || isTree(z.y) != t || isTree(d.y) != t) { return o.x + 1.0; }\n"
			+ "    return (o.x + x.x + z.x + d.x) * 0.25 + 1.0;\n"
			+ "}\n";

	/**
	 * The corners' pass: each cell's four corners' tops (GRID_VERT's `cornerTop`) worked out once into a texture array (RGBA32F, a level a
	 * layer: 00, 10, 01, 11), when a field is put on the card, while it morphs, or when `smooth` changes, not by each of a cell's 30 corners
	 * every frame (the grid's vertex shader read 9 cells for each, three times the card time of the flat tops; 2026-12-13).
	 */
	static final String PREP_FRAG = "#version 330 core\n"
			+ "uniform sampler2DArray uH;\n"
			+ "uniform sampler2DArray uC;\n"
			+ "uniform sampler2DArray uHP;\n"
			+ "uniform sampler2DArray uCP;\n"
			+ "uniform float uMorph;\n"
			+ "uniform int uSmooth;\n"
			+ "uniform int uLevel;\n"
			+ FIELD_GLSL
			+ "out vec4 oT;\n"
			+ "void main() {\n"
			+ "    int k = uLevel;\n"
			+ "    ivec2 g = ivec2(gl_FragCoord.xy);\n"
			+ "    float h = hAt(k, g);\n"
			+ "    if (h <= NONE) { oT = vec4(NONE); return; }\n"
			+ "    float c = cellOf(k);\n"
			+ "    vec2 o = vec2(h, floor(texelFetch(uC, ivec3(g, k), 0).a * 255.0 + 0.5));\n"
			+ "    vec2 w = nb(k, g + ivec2(-1, 0)), e = nb(k, g + ivec2(1, 0)), s = nb(k, g + ivec2(0, -1)), n = nb(k, g + ivec2(0, 1));\n"
			+ "    oT = vec4(cornerTop(o, w, s, nb(k, g + ivec2(-1, -1)), c), cornerTop(o, e, s, nb(k, g + ivec2(1, -1)), c),\n"
			+ "            cornerTop(o, w, n, nb(k, g + ivec2(-1, 1)), c), cornerTop(o, e, n, nb(k, g + ivec2(1, 1)), c));\n"
			+ "}\n";

	static final String GRID_VERT = "#version 330 core\n"
			+ "uniform sampler2DArray uH;\n"
			+ "uniform sampler2DArray uC;\n"
			+ "uniform sampler2DArray uHP;\n"
			+ "uniform sampler2DArray uCP;\n"
			+ "uniform float uMorph;\n"
			+ "uniform mat4 uProjView;\n"
			+ "uniform mat4 uView;\n"
			+ "uniform vec3 uOrigin;\n"
			+ "uniform int uSmooth;\n"
			+ "uniform vec4 uPlanes[4];\n"
			+ MASK_GLSL
			+ "out vec3 vRel;\n"
			+ "out float vViewZ;\n"
			+ "out vec3 vCol;\n"
			+ "flat out vec2 vCen;\n"
			+ "flat out float vSunk;\n"
			+ "uniform int uSunk;\n"
			+ FIELD_GLSL
			+ "uniform sampler2DArray uT;\n"
			+ "const int CORNER[6] = int[6](0, 1, 2, 2, 1, 3);\n"
			+ "void off() { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); vRel = vec3(0.0); vViewZ = 0.0; vCol = vec3(0.0); vCen = vec2(0.0); vSunk = 0.0; }\n"
			+ "void main() {\n"
			+ "    int id = gl_VertexID;\n"
			+ "    int cell = id / 30, v = id % 30, face = v / 6, corner = CORNER[v % 6];\n"
			+ "    int k = cell / (N * N), rem = cell % (N * N), i = rem % N, j = rem / N;\n"
			+ "    if (k > 0 && i >= N / 4 && i < 3 * N / 4 && j >= N / 4 && j < 3 * N / 4) { off(); return; }\n"
			+ "    float h = hAt(k, ivec2(i, j));\n"
			+ "    if (h <= NONE) { off(); return; }\n"
			+ "    float c = cellOf(k);\n"
			+ "    vec2 lo = vec2(float(i - N / 2), float(j - N / 2)) * c, hi = lo + c;\n"
			// (a cell wholly outside the view's four sides (a sphere round it holding its smoothed corners and its walls' skirts) is left out
			// before anything else is read: most of the field is behind or beside the camera)
			+ "    vec2 mxz = (lo + hi) * 0.5 + uOrigin.xz;\n"
			+ "    vec3 mid = vec3(mxz.x, h + uOrigin.y, mxz.y);\n"
			+ "    float rad = c * 2.0 + " + SEAM_SKIRT + " + 2.0;\n"
			+ "    for (int q = 0; q < 4; q++) { if (dot(uPlanes[q].xyz, mid) + uPlanes[q].w < -rad) { off(); return; } }\n"
			// (a cell whose every chunk the game has drawn (FarMask: one chunk, or two by two for the 32-block cells, which lie on chunk lines)
			// is left out here, not discarded pixel by pixel; one the game has not got, or not meshed yet, is drawn wherever it is)
			+ "    vec2 rlo = lo + uOrigin.xz + 0.5, rhi = hi + uOrigin.xz - 0.5;\n"
			// (polish-far: unless sunk under the game's land, to its lowest column top there less a block, its top alone, and only where it lies
			// under the eye: every ray to it from the eye then goes through the game's own blocks first, so it shows only through a hole in them,
			// a section not built yet, where the sky showed; never in front of them (the lay-on: only the game's sky pixels), never over the
			// sky past them (a ray down to it can't come back up), never seen from under (the eye in a wood under the leaves, in a cave))
			+ "    vSunk = 0.0;\n"
			+ "    if (min(min(maskAt(rlo), maskAt(rhi)), min(maskAt(vec2(rlo.x, rhi.y)), maskAt(vec2(rhi.x, rlo.y)))) >= 0.999) {\n"
			// (one top a chunk: drawn by the chunk's first cell, as wide as the chunk; the rest left out)
			+ "        if (uSunk == 0 || face > 0) { off(); return; }\n"
			+ "        if (c < 16.0) {\n"
			+ "            int g = int(16.0 / c);\n"
			+ "            if (i % g != 0 || j % g != 0) { off(); return; }\n"
			+ "            hi = lo + 16.0;\n"
			+ "        }\n"
			+ "        float lw = min(min(lowAt(rlo), lowAt(rhi)), min(lowAt(vec2(rlo.x, rhi.y)), lowAt(vec2(rhi.x, rlo.y))));\n"
			+ "        if (lw <= NONE) { off(); return; }\n"
			+ "        h = min(h, lw - 1.0);\n"
			+ "        if (h + 1.0 + uOrigin.y > -0.5) { off(); return; }\n"
			+ "        vSunk = 1.0;\n"
			+ "    }\n"
			// (a wall whose neighbour is a cell of this level drawn as far land and at least as high: nothing of it shows (that neighbour's
			// own wall, or the corners they share, cover it), left out before its corners are worked out: most walls are)
			+ "    if (face > 0) {\n"
			+ "        ivec2 off4 = face == 1 ? ivec2(-1, 0) : face == 2 ? ivec2(1, 0) : face == 3 ? ivec2(0, -1) : ivec2(0, 1);\n"
			+ "        ivec2 q2 = ivec2(i, j) + off4;\n"
			+ "        bool same = q2.x >= 0 && q2.y >= 0 && q2.x < N && q2.y < N && (k == 0 || q2.x < N / 4 || q2.x >= 3 * N / 4 || q2.y < N / 4 || q2.y >= 3 * N / 4);\n"
			+ "        if (same) {\n"
			+ "            vec2 qc = (vec2(q2 - N / 2) + 0.5) * c + uOrigin.xz;\n"
			+ "            float qh = hAt(k, q2);\n"
			+ "            if (qh >= h && maskAt(qc) <= 0.0) { off(); return; }\n"
			+ "        }\n"
			+ "    }\n"
			+ "    vec4 cf = cAt(k, ivec2(i, j));\n"
			+ "    int flags = int(cf.a * 255.0 + 0.5);\n"
			+ "    vec3 col = cf.rgb;\n"
			// (the tops of its four corners: 00 (lo, lo), 10 (hi, lo), 01 (lo, hi), 11 (hi, hi), from the corners' pass)
			+ "    vec4 tt = uSmooth == 1 ? texelFetch(uT, ivec3(i, j, k), 0) : vec4(h + 1.0);\n"
			+ "    float t00 = tt.x, t10 = tt.y, t01 = tt.z, t11 = tt.w;\n"
			+ "    if (vSunk > 0.5) { t00 = t10 = t01 = t11 = h + 1.0; }\n"
			+ "    vec3 p;\n"
			+ "    float shade = 1.0;\n"
			+ "    float u = float(corner & 1), wv = float(corner >> 1);\n"
			+ "    if (face == 0) {\n"
			// (the top: wound so either side is drawn; no culling; shaded by its slope as the game shades a block's faces)
			+ "        float t = mix(mix(t00, t10, u), mix(t01, t11, u), wv);\n"
			+ "        p = vec3(mix(lo.x, hi.x, u), t, mix(lo.y, hi.y, wv));\n"
			+ "        vec3 nn = normalize(vec3(-((t10 - t00) + (t11 - t01)) * 0.5, c, -((t01 - t00) + (t11 - t10)) * 0.5));\n"
			+ "        shade = dot(nn * nn, vec3(0.6, 1.0, 0.8));\n"
			+ "    } else {\n"
			// (a wall: from the top's own edge down past the lower of the finest heights just past it (at a quarter and three quarters
			// along it) by a skirt: half a cell, or SEAM_SKIRT where that is a chunk the game has drawn, whose land stands in for the far land's)
			+ "        vec2 a, b, e0, e1;\n"
			+ "        float eps = 0.5, top0, top1;\n"
			+ "        if (face == 1) { e0 = vec2(lo.x, lo.y); e1 = vec2(lo.x, hi.y); top0 = t00; top1 = t01; a = vec2(lo.x - eps, lo.y + c * 0.25); b = vec2(lo.x - eps, lo.y + c * 0.75); shade = 0.6; }\n"
			+ "        else if (face == 2) { e0 = vec2(hi.x, lo.y); e1 = vec2(hi.x, hi.y); top0 = t10; top1 = t11; a = vec2(hi.x + eps, lo.y + c * 0.25); b = vec2(hi.x + eps, lo.y + c * 0.75); shade = 0.6; }\n"
			+ "        else if (face == 3) { e0 = vec2(lo.x, lo.y); e1 = vec2(hi.x, lo.y); top0 = t00; top1 = t10; a = vec2(lo.x + c * 0.25, lo.y - eps); b = vec2(lo.x + c * 0.75, lo.y - eps); shade = 0.8; }\n"
			+ "        else { e0 = vec2(lo.x, hi.y); e1 = vec2(hi.x, hi.y); top0 = t01; top1 = t11; a = vec2(lo.x + c * 0.25, hi.y + eps); b = vec2(lo.x + c * 0.75, hi.y + eps); shade = 0.8; }\n"
			+ "        bool seam = max(maskAt(a + uOrigin.xz), maskAt(b + uOrigin.xz)) > 0.0;\n"
			+ "        float na = hFine(a), nb2 = hFine(b);\n"
			+ "        float low = min(na, nb2);\n"
			+ "        if (low <= NONE) { low = h - 24.0; seam = true; }\n"
			+ "        float ntop = low + 1.0;\n"
			// (nothing of it stands over its neighbour, which is far land too: the neighbour's own wall or top covers it)
			// (polish-far: never on a level's edge, where a coarser cell's edge meets two finer cells' (a T-junction): flat land or water there
			// let the sky through in a dotted line of single pixels along it; the wall, half a cell down, closes it)
			+ "        ivec2 qn = ivec2(i, j) + (face == 1 ? ivec2(-1, 0) : face == 2 ? ivec2(1, 0) : face == 3 ? ivec2(0, -1) : ivec2(0, 1));\n"
			+ "        bool lvEdge = qn.x < 0 || qn.y < 0 || qn.x >= N || qn.y >= N || (k > 0 && qn.x >= N / 4 && qn.x < 3 * N / 4 && qn.y >= N / 4 && qn.y < 3 * N / 4);\n"
			+ "        if (!seam && !lvEdge && max(top0, top1) <= ntop + 0.01 && uSmooth == 1) { off(); return; }\n"
			+ "        if (!seam && !lvEdge && uSmooth == 0 && low >= h) { off(); return; }\n"
			+ "        float bottom = min(ntop, min(top0, top1)) - (seam ? " + SEAM_SKIRT + " : uSmooth == 1 ? c * 0.5 + 0.25 : 0.25);\n"
			+ "        float wtop = u < 0.5 ? top0 : top1;\n"
			+ "        p = vec3(mix(e0, e1, u).x, mix(wtop, bottom, wv), mix(e0, e1, u).y);\n"
			// (a cliff's face: dirt under a short drop, stone under a tall one; trees, water and snow keep their own colour)
			// (blocky: only grass has a dirt side; sand, terracotta, gravel and stone keep their own colour down a short riser, as the game's
			// blocks do, and go towards stone under a tall one: brown lines across every dune and terrace of sand were not Minecraft)
			+ "        if ((flags & 7) == 0) {\n"
			+ "            float tall = clamp((h - low) / 10.0, 0.0, 1.0);\n"
			+ "            bool grassy = uSmooth == 1 || (col.g > col.r * 1.04 && col.g > col.b * 1.1);\n"
			+ "            vec3 side = grassy ? mix(vec3(0.45, 0.34, 0.24), vec3(0.44, 0.44, 0.44), tall) : mix(col, vec3(0.44, 0.44, 0.44), tall * 0.5);\n"
			+ "            col = mix(col, side, clamp((wtop - p.y) / max(1.0, wtop - bottom), 0.0, 1.0) * 0.85 + 0.1);\n"
			+ "        }\n"
			+ "    }\n"
			+ "    vec3 rel = p + uOrigin;\n"
			+ "    vRel = rel;\n"
			+ "    vViewZ = -(uView * vec4(rel, 1.0)).z;\n"
			+ "    vCol = col * shade;\n"
			+ "    vCen = (lo + hi) * 0.5 + uOrigin.xz;\n"
			+ "    gl_Position = uProjView * vec4(rel, 1.0);\n"
			+ "}\n";

	static final String GRID_FRAG = "#version 330 core\n"
			+ "in vec3 vRel;\n"
			+ "in float vViewZ;\n"
			+ "in vec3 vCol;\n"
			+ "flat in vec2 vCen;\n"
			+ "flat in float vSunk;\n"
			+ MASK_GLSL
			+ "uniform float uBright;\n"
			+ "uniform vec3 uTint;\n"
			+ "uniform vec4 uFog;\n"
			+ "uniform float uFade;\n"
			// (the game's lightmap (uLit 1): its colour at full sky light and no block light, what the real chunks' open land is lit by)
			+ "uniform sampler2D uLight;\n"
			+ "uniform int uLit;\n"
			+ "layout(location = 0) out vec4 oCol;\n"
			+ "layout(location = 1) out vec4 oDist;\n"
			+ "float lin(float d, float a, float b) { return b <= a ? (d >= b ? 1.0 : 0.0) : clamp((d - a) / (b - a), 0.0, 1.0); }\n"
			+ "void main() {\n"
			// (left out where the game has drawn its own land (FarMask), fading out as it comes; read a quarter block in from the cell's edge,
			// so a wall on a chunk line goes with the cell it hangs from)
			+ "    float m = vSunk > 0.5 ? 0.0 : maskAt(vRel.xz + sign(vCen - vRel.xz) * 0.25);\n"
			+ "    if (m >= 0.999) { discard; }\n"
			+ "    float cyl = max(length(vRel.xz), abs(vRel.y));\n"
			// (the game's own fog: its render distance's by the cylinder's distance, its environment's by the sphere's: fog.glsl)
			+ "    float fog = max(lin(length(vRel), uFog.z, uFog.w), lin(cyl, uFog.x, uFog.y));\n"
			+ "    vec3 light = uLit == 1 ? texelFetch(uLight, ivec2(0, 15), 0).rgb : uBright * uTint;\n"
			+ "    oCol = vec4(vCol * light, (1.0 - fog) * uFade * (1.0 - m));\n"
			+ "    oDist = vec4(vViewZ, 0.0, 0.0, 1.0);\n"
			+ "}\n";

	static final String COMP_VERT = "#version 330 core\n"
			+ "void main() {\n"
			+ "    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
			+ "    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);\n"
			+ "}\n";

	/**
	 * The lay-on. Where the game drew nothing (its depth is sky) the far land's picture; where it drew the sea's surface over a floor it
	 * has not drawn (the real chunks' edge over the ocean: the floor further on, along the eye's ray under the water, is in chunks the game
	 * has not meshed yet, so its see-through water showed the sky behind, a pale band round the real chunks, farhole tp-2s/tp-10s), the
	 * far land's water there instead, as the sea goes on past them: the field's colour where the ray, a third, two thirds or all of UNDER blocks down, is first over a chunk not drawn.
	 */
	/** Measuring only (`mcctl farland paint on`): the lay-on's three outputs painted flat (the far land blue, what is laid over the game's own land red, the sea's edge green), alpha as it is. */
	static volatile boolean paint;

	static final String COMP_FRAG = "#version 330 core\n"
			+ "uniform sampler2D uFar;\n"
			+ "uniform sampler2D uDepth;\n"
			+ "uniform sampler2D uDist;\n"
			+ "uniform int uUnder;\n"
			+ "uniform mat4 uView;\n"
			+ "uniform vec3 uZc[" + ZONES + "];\n"
			+ "uniform vec4 uZk[" + ZONES + "];\n"
			+ "uniform float uZkr[" + ZONES + "];\n"
			+ "uniform int uNzc;\n"
			+ "uniform int uNzk;\n"
			+ "uniform sampler2DArray uH;\n"
			+ "uniform sampler2DArray uC;\n"
			+ MASK_GLSL
			+ "uniform vec3 uOrigin;\n"
			+ "uniform mat4 uInv;\n"
			+ "uniform float uSea;\n"
			+ "uniform int uEdge;\n"
			+ "uniform int uDbg;\n"
			+ "uniform vec2 uRes;\n"
			+ "uniform int uZ01;\n"
			+ "uniform float uBright;\n"
			+ "uniform vec3 uTint;\n"
			+ "uniform vec4 uFog;\n"
			+ "uniform float uFade;\n"
			+ "out vec4 o;\n"
			+ "const int N = " + N + ";\n"
			+ "const float UNDER = 32.0;\n"
			+ "float lin(float d, float a, float b) { return b <= a ? (d >= b ? 1.0 : 0.0) : clamp((d - a) / (b - a), 0.0, 1.0); }\n"
			+ "vec3 gamePoint(ivec2 p, float d) {\n"
			+ "    vec2 ndc = (vec2(p) + 0.5) / uRes * 2.0 - 1.0;\n"
			+ "    vec4 w = uInv * vec4(ndc, uZ01 == 1 ? d : d * 2.0 - 1.0, 1.0);\n"
			+ "    return w.xyz / w.w;\n"
			+ "}\n"
			// (what the game drew under the far land's surface in a chunk it has not drawn whole: the far land in front of it, as it fades)
			// (where a world warp may have moved the game's land: left as the game drew it)
			+ "bool moved(vec2 q) {\n"
			+ "    for (int i = 0; i < uNzc; i++) { if (length(q - uZc[i].xy) <= uZc[i].z) { return true; } }\n"
			+ "    for (int i = 0; i < uNzk; i++) {\n"
			+ "        vec2 a = uZk[i].xy, v = uZk[i].zw - a;\n"
			+ "        float t = dot(v, v) > 0.0 ? clamp(dot(q - a, v) / dot(v, v), 0.0, 1.0) : 0.0;\n"
			+ "        if (length(q - a - v * t) <= uZkr[i]) { return true; }\n"
			+ "    }\n"
			+ "    return false;\n"
			+ "}\n"
			+ "vec4 under(ivec2 p, float d) {\n"
			+ "    vec4 f = texelFetch(uFar, p, 0);\n"
			+ "    if (f.a <= 0.0) { return vec4(0.0); }\n"
			+ "    vec3 P = gamePoint(p, d);\n"
			+ "    float m = maskAt(P.xz);\n"
			+ "    if (m >= 0.999 || moved(P.xz)) { return vec4(0.0); }\n"
			+ "    float gz = -(uView * vec4(P, 1.0)).z;\n"
			+ "    float fz = texelFetch(uDist, p, 0).r;\n"
			+ "    if (fz <= 0.0 || fz > gz - 1.0) { return vec4(0.0); }\n"
			// (the far land there must stand in for a chunk not drawn whole: not the land sunk under one the game has drawn)
			+ "    if (maskAt(P.xz * (fz / gz)) >= 0.999) { return vec4(0.0); }\n"
			+ "    return vec4(f.rgb, f.a * (1.0 - m));\n"
			+ "}\n"
			// (the field's water round a point (blocks from the camera): the mean colour of the water cells, three by three at the finest level that
			// holds it, so the depth's tint, a step from one cell to the next, is not a bar across the sea; none where the cell under the point is no water)
			+ "vec4 waterAt(vec2 rel) {\n"
			+ "    vec2 f = rel - uOrigin.xz;\n"
			+ "    for (int k = 0; k < " + LEVELS + "; k++) {\n"
			+ "        ivec2 g = ivec2(floor(f / float(" + FarField.CELL0 + " << k))) + N / 2;\n"
			+ "        if (g.x < 1 || g.y < 1 || g.x >= N - 1 || g.y >= N - 1) { continue; }\n"
			+ "        if (texelFetch(uH, ivec3(g, k), 0).r <= -30000.0) { continue; }\n"
			+ "        if ((int(texelFetch(uC, ivec3(g, k), 0).a * 255.0 + 0.5) & " + FarField.WATER + ") == 0) { return vec4(0.0); }\n"
			+ "        vec3 sum = vec3(0.0);\n"
			+ "        float n = 0.0;\n"
			+ "        for (int dj = -1; dj <= 1; dj++) {\n"
			+ "            for (int di = -1; di <= 1; di++) {\n"
			+ "                ivec3 gg = ivec3(g + ivec2(di, dj), k);\n"
			+ "                if (texelFetch(uH, gg, 0).r <= -30000.0) { continue; }\n"
			+ "                vec4 c = texelFetch(uC, gg, 0);\n"
			+ "                if ((int(c.a * 255.0 + 0.5) & " + FarField.WATER + ") == 0) { continue; }\n"
			+ "                sum += c.rgb;\n"
			+ "                n += 1.0;\n"
			+ "            }\n"
			+ "        }\n"
			+ "        return vec4(sum / n, 1.0);\n"
			+ "    }\n"
			+ "    return vec4(0.0);\n"
			+ "}\n"
			// (far-gaps, 2026-12-13: the sea's surface the game drew over a floor it has not drawn (the game's see-through water showed the sky behind it:
			// a pale band, a pale chunk in a lake), the field's water over it instead: the mask over the surface itself too (a chunk not drawn whole
			// has its water meshed before its floor: the guard that left that chunk out is gone) and 10 to 32 blocks under it along the eye's ray; the
			// colour that of the water cell under the surface point (not under the ray's far point, which was land past a shore: a gap in the paint),
			// averaged over its neighbours)
			+ "vec4 seaEdge(ivec2 p, float d) {\n"
			+ "    vec3 P = gamePoint(p, d);\n"
			// (the surface, or from an eye above the sea the water's side where its neighbour is no chunk the game holds: the game draws a wall
			// there, down to the floor, a pale translucent band along the edge of the drawn water, a pixel high where it is seen edge on)
			+ "    float dy = P.y - uSea;\n"
			+ "    if (dy > 0.6 || (dy < -0.6 && (uSea > -1.0 || dy < -" + SEAM_SKIRT + "))) { return vec4(0.0); }\n"
			+ "    vec3 dir = normalize(P);\n"
			+ "    if (dir.y > -0.02) { return vec4(0.0); }\n"
			+ "    float mq = maskAt(P.xz);\n"
			+ "    for (int i = 1; i <= 3; i++) {\n"
			+ "        vec3 q = P + dir * (UNDER * float(i) / 3.0 / -dir.y);\n"
			+ "        mq = min(mq, maskAt(q.xz));\n"
			+ "    }\n"
			+ "    if (mq >= 0.999) { return vec4(0.0); }\n"
			+ "    vec4 w = waterAt(P.xz);\n"
			+ "    if (w.a <= 0.0) { return vec4(0.0); }\n"
			+ "    float cyl = max(length(P.xz), abs(P.y));\n"
			+ "    float fog = max(lin(length(P), uFog.z, uFog.w), lin(cyl, uFog.x, uFog.y));\n"
			+ "    return vec4(w.rgb * uBright * uTint, (1.0 - fog) * uFade * (1.0 - mq));\n"
			+ "}\n"
			+ "void main() {\n"
			+ "    ivec2 p = ivec2(gl_FragCoord.xy);\n"
			// (the game's depth is reversed: sky is 0; anything it drew stays in front, but the sea's edge)
			+ "    float d = texelFetch(uDepth, p, 0).r;\n"
			+ "    if (d > 0.0) {\n"
			+ "        if (uUnder == 1) {\n"
			+ "            vec4 u = under(p, d);\n"
			+ "            if (u.a > 0.0) { o = uDbg == 1 ? vec4(1.0, 0.0, 0.0, u.a) : u; return; }\n"
			+ "        }\n"
			+ "        if (uEdge == 0) { discard; }\n"
			+ "        vec4 s = seaEdge(p, d);\n"
			+ "        if (s.a <= 0.0) { discard; }\n"
			+ "        o = uDbg == 1 ? vec4(0.0, 1.0, 0.0, s.a) : s;\n"
			+ "        return;\n"
			+ "    }\n"
			+ "    vec4 f = texelFetch(uFar, p, 0);\n"
			+ "    if (f.a <= 0.0) { discard; }\n"
			+ "    o = uDbg == 1 ? vec4(0.0, 0.0, 1.0, f.a) : f;\n"
			+ "}\n";

	private static void programs() {
		if (gridProg != 0) {
			return;
		}
		gridProg = link(GRID_VERT, GRID_FRAG);
		uH = GL20C.glGetUniformLocation(gridProg, "uH");
		uC = GL20C.glGetUniformLocation(gridProg, "uC");
		uHP = GL20C.glGetUniformLocation(gridProg, "uHP");
		uCP = GL20C.glGetUniformLocation(gridProg, "uCP");
		uMorph = GL20C.glGetUniformLocation(gridProg, "uMorph");
		uM = GL20C.glGetUniformLocation(gridProg, "uM");
		uMaskO = GL20C.glGetUniformLocation(gridProg, "uMaskO");
		uMaskN = GL20C.glGetUniformLocation(gridProg, "uMaskN");
		uSunk = GL20C.glGetUniformLocation(gridProg, "uSunk");
		uProjView = GL20C.glGetUniformLocation(gridProg, "uProjView");
		uView = GL20C.glGetUniformLocation(gridProg, "uView");
		uOrigin = GL20C.glGetUniformLocation(gridProg, "uOrigin");
		uBright = GL20C.glGetUniformLocation(gridProg, "uBright");
		uTint = GL20C.glGetUniformLocation(gridProg, "uTint");
		uFog = GL20C.glGetUniformLocation(gridProg, "uFog");
		uFade = GL20C.glGetUniformLocation(gridProg, "uFade");
		uSmooth = GL20C.glGetUniformLocation(gridProg, "uSmooth");
		uPlanes = GL20C.glGetUniformLocation(gridProg, "uPlanes");
		uT = GL20C.glGetUniformLocation(gridProg, "uT");
		prepProg = link(COMP_VERT, PREP_FRAG);
		puH = GL20C.glGetUniformLocation(prepProg, "uH");
		puC = GL20C.glGetUniformLocation(prepProg, "uC");
		puHP = GL20C.glGetUniformLocation(prepProg, "uHP");
		puCP = GL20C.glGetUniformLocation(prepProg, "uCP");
		puMorph = GL20C.glGetUniformLocation(prepProg, "uMorph");
		puSmooth = GL20C.glGetUniformLocation(prepProg, "uSmooth");
		puLevel = GL20C.glGetUniformLocation(prepProg, "uLevel");
		uLight = GL20C.glGetUniformLocation(gridProg, "uLight");
		uLit = GL20C.glGetUniformLocation(gridProg, "uLit");
		compProg = link(COMP_VERT, COMP_FRAG);
		cuFar = GL20C.glGetUniformLocation(compProg, "uFar");
		cuDist = GL20C.glGetUniformLocation(compProg, "uDist");
		cuUnder = GL20C.glGetUniformLocation(compProg, "uUnder");
		cuView = GL20C.glGetUniformLocation(compProg, "uView");
		cuZc = GL20C.glGetUniformLocation(compProg, "uZc");
		cuZk = GL20C.glGetUniformLocation(compProg, "uZk");
		cuZkr = GL20C.glGetUniformLocation(compProg, "uZkr");
		cuNzc = GL20C.glGetUniformLocation(compProg, "uNzc");
		cuNzk = GL20C.glGetUniformLocation(compProg, "uNzk");
		cuDepth = GL20C.glGetUniformLocation(compProg, "uDepth");
		cuH = GL20C.glGetUniformLocation(compProg, "uH");
		cuC = GL20C.glGetUniformLocation(compProg, "uC");
		cuM = GL20C.glGetUniformLocation(compProg, "uM");
		cuMaskO = GL20C.glGetUniformLocation(compProg, "uMaskO");
		cuMaskN = GL20C.glGetUniformLocation(compProg, "uMaskN");
		cuOrigin = GL20C.glGetUniformLocation(compProg, "uOrigin");
		cuInv = GL20C.glGetUniformLocation(compProg, "uInv");
		cuSea = GL20C.glGetUniformLocation(compProg, "uSea");
		cuEdge = GL20C.glGetUniformLocation(compProg, "uEdge");
		cuDbg = GL20C.glGetUniformLocation(compProg, "uDbg");
		cuRes = GL20C.glGetUniformLocation(compProg, "uRes");
		cuZ01 = GL20C.glGetUniformLocation(compProg, "uZ01");
		cuBright = GL20C.glGetUniformLocation(compProg, "uBright");
		cuTint = GL20C.glGetUniformLocation(compProg, "uTint");
		cuFog = GL20C.glGetUniformLocation(compProg, "uFog");
		cuFade = GL20C.glGetUniformLocation(compProg, "uFade");
		vao = GL30C.glGenVertexArrays();
	}

	private static int link(String vs, String fs) {
		int v = compile(GL20C.GL_VERTEX_SHADER, vs);
		int f = compile(GL20C.GL_FRAGMENT_SHADER, fs);
		int p = GL20C.glCreateProgram();
		GL20C.glAttachShader(p, v);
		GL20C.glAttachShader(p, f);
		GL20C.glLinkProgram(p);
		GL20C.glDeleteShader(v);
		GL20C.glDeleteShader(f);
		if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == 0) {
			String log = GL20C.glGetProgramInfoLog(p);
			GL20C.glDeleteProgram(p);
			throw new IllegalStateException("the far land's program did not link: " + log);
		}
		return p;
	}

	private static int compile(int type, String src) {
		int s = GL20C.glCreateShader(type);
		GL20C.glShaderSource(s, src);
		GL20C.glCompileShader(s);
		if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) {
			String log = GL20C.glGetShaderInfoLog(s);
			GL20C.glDeleteShader(s);
			throw new IllegalStateException("the far land's shader did not compile: " + log);
		}
		return s;
	}

	/** The GL state the far land changes, put back after (the game's OpenGL backend keeps its own idea of it). */
	private record Saved(int unpackBuf, int[] unpack, int drawFb, int readFb, int[] vp, int prog, int vao, int arrayBuf, int act, int[] tex2d, int[] texArr, boolean depth,
			int depthFunc, boolean depthMask, boolean[] blend, int[] blendFn, boolean cull, boolean scissor, int[] poly, float[] clear, double clearDepth,
			boolean[] mask) {
		/** The texture units the far land binds (seven: the field's four, the mask, its distance picture or the lightmap, the corners), high enough that the game's draws rarely use them. */
		static final int UNIT = 12, UNITS = 7;
		/** Whether each draw buffer has its own blend function (OpenGL 4.0, ARB_draw_buffers_blend). */
		static final boolean INDEXED_BLEND = GL.getCapabilities().OpenGL40;

		static Saved take() {
			int[] vp = new int[4];
			GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, vp);
			int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
			int[] t2 = new int[UNITS], ta = new int[UNITS];
			for (int i = 0; i < UNITS; i++) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + UNIT + i);
				t2[i] = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
				ta[i] = GL11C.glGetInteger(GL30C.GL_TEXTURE_BINDING_2D_ARRAY);
			}
			GL13C.glActiveTexture(act);
			int[] poly = new int[2];
			GL11C.glGetIntegerv(GL11C.GL_POLYGON_MODE, poly);
			float[] clear = new float[4];
			GL11C.glGetFloatv(GL11C.GL_COLOR_CLEAR_VALUE, clear);
			// (per draw buffer: blend on or off, its function, its colour mask)
			int bufs = Math.max(1, Math.min(16, GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS)));
			boolean[] bl = new boolean[bufs];
			int[] bf = new int[bufs * 4];
			boolean[] mk = new boolean[bufs * 4];
			ByteBuffer m = BufferUtils.createByteBuffer(16);
			for (int i = 0; i < bufs; i++) {
				bl[i] = GL30C.glIsEnabledi(GL11C.GL_BLEND, i);
				// (a function per buffer from OpenGL 4.0; before it one for all)
				boolean each = INDEXED_BLEND;
				bf[i * 4] = each ? GL30C.glGetIntegeri(GL14C.GL_BLEND_SRC_RGB, i) : GL11C.glGetInteger(GL14C.GL_BLEND_SRC_RGB);
				bf[i * 4 + 1] = each ? GL30C.glGetIntegeri(GL14C.GL_BLEND_DST_RGB, i) : GL11C.glGetInteger(GL14C.GL_BLEND_DST_RGB);
				bf[i * 4 + 2] = each ? GL30C.glGetIntegeri(GL14C.GL_BLEND_SRC_ALPHA, i) : GL11C.glGetInteger(GL14C.GL_BLEND_SRC_ALPHA);
				bf[i * 4 + 3] = each ? GL30C.glGetIntegeri(GL14C.GL_BLEND_DST_ALPHA, i) : GL11C.glGetInteger(GL14C.GL_BLEND_DST_ALPHA);
				m.clear();
				GL30C.glGetBooleani_v(GL11C.GL_COLOR_WRITEMASK, i, m);
				for (int c = 0; c < 4; c++) {
					mk[i * 4 + c] = m.get(c) != 0;
				}
			}
			// (the pixel unpack state: a buffer the game left bound there would make an upload's pointer an offset into it)
			int ub = GL11C.glGetInteger(GL21C.GL_PIXEL_UNPACK_BUFFER_BINDING);
			int[] up = {GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT), GL11C.glGetInteger(GL11C.GL_UNPACK_ROW_LENGTH), GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_ROWS),
					GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_PIXELS), GL11C.glGetInteger(GL12C.GL_UNPACK_IMAGE_HEIGHT), GL11C.glGetInteger(GL12C.GL_UNPACK_SKIP_IMAGES)};
			GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
			GL11C.glPixelStorei(GL12C.GL_UNPACK_IMAGE_HEIGHT, 0);
			GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_IMAGES, 0);
			return new Saved(ub, up, GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), vp,
					GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING),
					GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING), act, t2, ta, GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST),
					GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC), GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK), bl, bf,
					GL11C.glIsEnabled(GL11C.GL_CULL_FACE), GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST), poly, clear,
					GL11C.glGetDouble(GL11C.GL_DEPTH_CLEAR_VALUE), mk);
		}

		void put() {
			GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, unpackBuf);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, unpack[0]);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, unpack[1]);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, unpack[2]);
			GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, unpack[3]);
			GL11C.glPixelStorei(GL12C.GL_UNPACK_IMAGE_HEIGHT, unpack[4]);
			GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_IMAGES, unpack[5]);
			GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawFb);
			GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, readFb);
			GL11C.glViewport(vp[0], vp[1], vp[2], vp[3]);
			GL20C.glUseProgram(prog);
			GL30C.glBindVertexArray(vao);
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuf);
			for (int i = UNITS - 1; i >= 0; i--) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + UNIT + i);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex2d[i]);
				GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, texArr[i]);
			}
			GL13C.glActiveTexture(act);
			set(GL11C.GL_DEPTH_TEST, depth);
			GL11C.glDepthFunc(depthFunc);
			GL11C.glDepthMask(depthMask);
			// (blend and colour mask are each draw buffer's own: put back buffer by buffer. Put back with the plain calls, every buffer
			// took buffer 0's, and the game's backend, which keeps its own copy of them, did not set them again: the Nuke's half-size stage
			// then left its second picture unwritten, and its join read the debris numbers from what was there. See below)
			for (int i = 0; i < blend.length; i++) {
				if (blend[i]) {
					GL30C.glEnablei(GL11C.GL_BLEND, i);
				} else {
					GL30C.glDisablei(GL11C.GL_BLEND, i);
				}
				if (INDEXED_BLEND) {
					GL40C.glBlendFuncSeparatei(i, blendFn[i * 4], blendFn[i * 4 + 1], blendFn[i * 4 + 2], blendFn[i * 4 + 3]);
				} else if (i == 0) {
					GL14C.glBlendFuncSeparate(blendFn[0], blendFn[1], blendFn[2], blendFn[3]);
				}
				GL30C.glColorMaski(i, mask[i * 4], mask[i * 4 + 1], mask[i * 4 + 2], mask[i * 4 + 3]);
			}
			set(GL11C.GL_CULL_FACE, cull);
			set(GL11C.GL_SCISSOR_TEST, scissor);
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, poly[0]);
			GL11C.glClearColor(clear[0], clear[1], clear[2], clear[3]);
			GL11C.glClearDepth(clearDepth);
		}

		private static void set(int cap, boolean on) {
			if (on) {
				GL11C.glEnable(cap);
			} else {
				GL11C.glDisable(cap);
			}
		}
	}
}
