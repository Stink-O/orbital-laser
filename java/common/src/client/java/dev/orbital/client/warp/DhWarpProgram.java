package dev.orbital.client.warp;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.ARBVertexAttribBinding;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;

/**
 * Distant Horizons' terrain program with one warp joined to it (or, for FoldNative, the grid's program for that warp): its sources
 * put together from Distant Horizons' own shader and the warp's GLSL (WarpShaders.dhVertex, dhFragment), built in the background
 * (ShaderWarmup.Extra), and drawn with as Distant Horizons draws its land (IDhApiShaderProgram: bound, its vertex layout, each
 * buffer's offset, its uniforms: Distant Horizons' own settings as its program was last drawn with, and the warp's numbers as the
 * game's terrain gets them). Made, chosen, primed and let go by {@link DhWarp}, whose settings it reads; split out of it in the
 * refactor's wave 2 (2026-12-04), code unchanged.
 */
final class DhWarpProgram implements IDhApiShaderProgram, ShaderWarmup.Extra {
	/** Where a program is in its building. */
	enum State { QUEUED, COMPILING, READY, FAILED }

	final String warp;
	/** FoldNative's grid program for this warp, not Distant Horizons' own land's. */
	final boolean grid;
	int[] samplers = new int[FoldNative.SAMPLERS.length];
	int orbFieldA = -1, orbFieldB = -1, orbKeep = -1;
	State state = State.QUEUED;
	int id;
	int vao;
	boolean modern;
	/** Bound since the pass began (Distant Horizons binds its program again for every buffer of its land). */
	boolean live;
	/** Drawn once ahead (prime). */
	boolean primed;
	long since;
	/** The bytes a vertex of its buffers takes this frame, and whether the vertex array reads the last two attributes. */
	private int stride = DhFormat.PLAIN;
	private boolean vaoOffsets;
	int uHasOffsetData;
	int uCombinedMatrix, uModelOffset, uWorldYOffset, uMircoOffset, uEarthRadius, uFrameMod8, uViewWidth, uViewHeight, uLightMap, uBlockAtlas,
			uClipDistance, uDitherDhRendering, uNoiseEnabled, uNoiseSteps, uNoiseIntensity, uNoiseDropoff, uIsWhiteWorld;
	int orbWarp, orbSky, orbSun, orbViewProj, orbWarpData, orbCopyNow, orbFogU, orbOwnY, orbPlain, orbDebug, orbSeal;
	/** The Orrery's saved copy of the land: the chunks it draws (job W2, CopyClient.clipMask). */
	int orbCopyBits = -1, orbCopyGrid = -1;

	DhWarpProgram(String warp) {
		this(warp, false);
	}

	DhWarpProgram(String warp, boolean grid) {
		this.warp = warp;
		this.grid = grid;
	}

	@Override
	public String name() {
		return "orbitallaser:warp_" + warp + (grid ? "/foldnative" : "/distanthorizons/terrain");
	}

	// ---- built in the background (ShaderWarmup.Extra: off the render thread where the driver allows) ----

	@Override
	public String[] sources() throws Exception {
		since = System.nanoTime();
		state = State.COMPILING;
		try {
			String frag = WarpShaders.dhFragment(DhWarp.read(DhWarp.FRAG), WarpRender.glsl(warp, true), DhWarp.clipFirst(warp));
			if (grid) {
				String v = FoldNative.vertex(WarpRender.glsl(warp, false), WarpShaders.dhUniforms());
				if (DhWarp.read(DhWarp.VERT).contains("uFrameMod8 >= 0")) {
					v = v.replace("uFrameMod8 > 0.0", "uFrameMod8 >= 0.0"); // (3.4 jitters its first frame of eight too)
				}
				return new String[] {v, FoldNative.fragment(frag)};
			}
			return new String[] {WarpShaders.dhVertex(DhWarp.read(DhWarp.VERT), WarpRender.glsl(warp, false)), frag};
		} catch (Throwable t) {
			state = State.FAILED;
			WorldWarp.failed("dh:source:" + warp, "the " + warp + " world warp could not be joined to Distant Horizons' terrain shader (a Distant "
					+ "Horizons of another version?): its far land stays still", t);
			throw t;
		}
	}

	/** Its vertex format's attributes, in its order (the last two from 3.4, where its buffers have them: {@link DhFormat}). */
	@Override
	public String[] attribs() {
		if (grid) {
			return new String[] {"gIdx"};
		}
		return new String[] {"vPosition", "color", "irisData", "offsetData", "uvNormal"};
	}

	@Override
	public void built(int program, String log) {
		if (state == State.FAILED) {
			return; // (its sources could not be put together: said)
		}
		if (program == 0) {
			state = State.FAILED;
			WorldWarp.failed("dh:compile:" + warp, "the " + warp + " world warp on Distant Horizons' terrain shader did not compile: its far "
					+ "land stays still. " + String.valueOf(log).trim(), null);
			return;
		}
		id = program;
		uCombinedMatrix = loc("uCombinedMatrix");
		uModelOffset = loc("uModelOffset");
		uHasOffsetData = loc("uHasOffsetData");
		uWorldYOffset = loc("uWorldYOffset");
		uMircoOffset = loc("uMircoOffset");
		uEarthRadius = loc("uEarthRadius");
		uFrameMod8 = loc("uFrameMod8");
		uViewWidth = loc("uViewWidth");
		uViewHeight = loc("uViewHeight");
		uLightMap = loc("uLightMap");
		uBlockAtlas = loc("uBlockAtlas");
		uClipDistance = loc("uClipDistance");
		uDitherDhRendering = loc("uDitherDhRendering");
		uNoiseEnabled = loc("uNoiseEnabled");
		uNoiseSteps = loc("uNoiseSteps");
		uNoiseIntensity = loc("uNoiseIntensity");
		uNoiseDropoff = loc("uNoiseDropoff");
		uIsWhiteWorld = loc("uIsWhiteWorld");
		orbWarp = loc("orbWarp");
		orbSky = loc("orbSky");
		orbSun = loc("orbSun");
		orbViewProj = loc("orbViewProj");
		orbWarpData = loc("orbWarpData");
		orbCopyNow = loc("orbCopyNow");
		orbFogU = loc("orbFogU");
		orbOwnY = loc("orbOwnY");
		orbPlain = loc("orbPlain");
		orbDebug = loc("orbDebug");
		orbSeal = loc("orbSeal");
		orbCopyBits = loc("orbCopyBits");
		orbCopyGrid = loc("orbCopyGrid");
		for (int i = 0; i < samplers.length; i++) {
			samplers[i] = loc(FoldNative.SAMPLERS[i]);
		}
		orbFieldA = loc("orbFieldA");
		orbFieldB = loc("orbFieldB");
		orbKeep = loc("orbKeep");
		if (uCombinedMatrix < 0 || (uModelOffset < 0 && !grid)) {
			GL33C.glDeleteProgram(id);
			id = 0;
			state = State.FAILED;
			WorldWarp.failed("dh:uniforms:" + warp, "Distant Horizons' terrain shader is not as expected (another version?): its far land stays still", null);
			return;
		}
		state = State.READY;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: shader {} ready in {} s", name(), String.format("%.1f", (System.nanoTime() - since) / 1e9));
	}

	private int loc(String name) {
		return GL33C.glGetUniformLocation(id, name);
	}

	// ---- drawn with (IDhApiShaderProgram: Distant Horizons calls these as it draws its terrain) ----

	@Override
	public int getPriority() {
		return DhWarp.PRIORITY;
	}

	@Override
	public boolean overrideThisFrame() {
		return true;
	}

	@Override
	public int getId() {
		return id;
	}

	@Override
	public void free() {
		// (ours to keep: bound again at the next warp)
	}

	@Override
	public void bind() {
		if (live) {
			return;
		}
		live = true;
		GL33C.glUseProgram(id);
		if (vao == 0) {
			// (its vertices: four unsigned shorts (position and the light and offset bits), four bytes of colour, four of its own data)
			vao = GL33C.glGenVertexArrays();
			GL33C.glBindVertexArray(vao);
			GLCapabilities caps = GL.getCapabilities();
			modern = caps.OpenGL43 || caps.GL_ARB_vertex_attrib_binding;
			for (int i = 0; i < 3; i++) {
				GL33C.glEnableVertexAttribArray(i);
			}
			if (modern) {
				ARBVertexAttribBinding.glVertexAttribIFormat(0, 4, GL11C.GL_UNSIGNED_SHORT, 0);
				ARBVertexAttribBinding.glVertexAttribFormat(1, 4, GL11C.GL_UNSIGNED_BYTE, true, 8);
				ARBVertexAttribBinding.glVertexAttribIFormat(2, 4, GL11C.GL_UNSIGNED_BYTE, 12);
				ARBVertexAttribBinding.glVertexAttribIFormat(3, 4, GL11C.GL_UNSIGNED_BYTE, 16);
				ARBVertexAttribBinding.glVertexAttribIFormat(4, 4, GL11C.GL_UNSIGNED_BYTE, 20);
				for (int i = 0; i < 5; i++) {
					ARBVertexAttribBinding.glVertexAttribBinding(i, 0);
				}
			}
			vaoOffsets = false;
		} else {
			GL33C.glBindVertexArray(vao);
		}
		if (DhWarp.debugMode == 6) {
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_LINE);
		}
		if (DhWarp.backs) {
			// (the backs of its faces too, as the game's chunks are drawn under a warp; told to the game's state as Distant Horizons does)
			GL11C.glDisable(GL11C.GL_CULL_FACE);
			GlStateManager._disableCull();
		}
	}

	@Override
	public void unbind() {
		live = false;
		if (DhWarp.debugMode == 6) {
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
		}
		GL33C.glUseProgram(0);
		GL33C.glBindVertexArray(0);
		GL11C.glEnable(GL11C.GL_CULL_FACE);
		GlStateManager._enableCull();
	}

	@Override
	public void bindVertexBuffer(int vbo) {
		DhWarp.buffers++;
		if (FoldNative.recording()) {
			FoldNative.record(vbo, stride);
		}
		boolean offsets = stride >= DhFormat.OFFSETS;
		if (offsets != vaoOffsets) {
			vaoOffsets = offsets;
			for (int i = 3; i < 5; i++) {
				if (offsets) {
					GL33C.glEnableVertexAttribArray(i);
				} else {
					GL33C.glDisableVertexAttribArray(i);
				}
			}
		}
		if (modern) {
			ARBVertexAttribBinding.glBindVertexBuffer(0, vbo, 0L, stride);
		} else {
			// (Distant Horizons has bound it as the array buffer)
			GL30C.glVertexAttribIPointer(0, 4, GL11C.GL_UNSIGNED_SHORT, stride, 0L);
			GL20C.glVertexAttribPointer(1, 4, GL11C.GL_UNSIGNED_BYTE, true, stride, 8L);
			GL30C.glVertexAttribIPointer(2, 4, GL11C.GL_UNSIGNED_BYTE, stride, 12L);
			if (offsets) {
				GL30C.glVertexAttribIPointer(3, 4, GL11C.GL_UNSIGNED_BYTE, stride, 16L);
				GL30C.glVertexAttribIPointer(4, 4, GL11C.GL_UNSIGNED_BYTE, stride, 20L);
			}
		}
	}

	@Override
	public void setModelOffsetPos(DhApiVec3f at) {
		if (FoldNative.recording()) {
			FoldNative.offset(at.x, at.y, at.z);
		}
		if (DhWarp.sealNow > 0f && orbSeal >= 0) {
			// (the seal's cap by this buffer's cells)
			GL20C.glUniform3f(orbSeal, DhWarp.sealWater * DhWarp.sealNow, DhWarp.sealLand * DhWarp.sealNow, DhWarp.sealCap(at.x, at.z));
		}
		if (DhWarp.RIPPLE.equals(warp) && DhWarp.farOn) {
			// (the ripple program's land: a buffer lying wholly far from the target is drawn with `foldfar`, the same land with
			// the drop's and the creases' code left out, which is nothing out there; its numbers filled as this one's, fillUniformData)
			DhWarpProgram f = DhWarp.PROGS.get(DhWarp.FARP);
			Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
			if (f != null && f.state == State.READY && DhWarp.far(at.x + cam.x, at.z + cam.z)) {
				GL33C.glUseProgram(f.id);
				GL20C.glUniform3f(f.uModelOffset, at.x, at.y, at.z);
				DhWarp.farBuffers++;
				return;
			}
			GL33C.glUseProgram(id);
			DhWarp.nearBuffers++;
		}
		GL20C.glUniform3f(uModelOffset, at.x, at.y, at.z);
	}

	@Override
	public void fillUniformData(DhApiRenderParam p) {
		// (Distant Horizons has bound it, and fills it twice a pass: as the override and as the program of the frame)
		GL33C.glUseProgram(id);
		Minecraft mc = Minecraft.getInstance();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			// (its matrices are named row then column; the driver's and JOML's are column by column)
			Matrix4f proj = joml(p.dhProjectionMatrix);
			Matrix4f combined = proj.mul(joml(p.dhModelViewMatrix));
			GL20C.glUniformMatrix4fv(uCombinedMatrix, false, combined.get(stack.mallocFloat(16)));

			// ---- its own settings, as its own program was last drawn with ----
			stride = DhFormat.stride(p);
			GL20C.glUniform1i(uHasOffsetData, stride >= DhFormat.OFFSETS ? 1 : 0);
			GL20C.glUniform1f(uMircoOffset, DhWarp.micro);
			GL20C.glUniform1i(uLightMap, 0);
			GL20C.glUniform1i(uBlockAtlas, 1);
			GL20C.glUniform1f(uWorldYOffset, (float) p.worldYOffset);
			GL20C.glUniform1i(uDitherDhRendering, DhWarp.dither);
			GL20C.glUniform1f(uEarthRadius, DhWarp.earthRadius);
			GL20C.glUniform1f(uFrameMod8, DhWarp.frameMod8 < 0f ? -1f : (float) DhWarp.jitter);
			GL20C.glUniform1f(uViewWidth, (float) mc.gameRenderer.mainRenderTarget().width);
			GL20C.glUniform1f(uViewHeight, (float) mc.gameRenderer.mainRenderTarget().height);
			GL20C.glUniform1i(uNoiseEnabled, DhWarp.noiseOn);
			GL20C.glUniform1i(uNoiseSteps, DhWarp.noiseSteps);
			GL20C.glUniform1f(uNoiseIntensity, DhWarp.noiseIntensity);
			GL20C.glUniform1i(uNoiseDropoff, DhWarp.noiseDropoff);
			GL20C.glUniform1i(uIsWhiteWorld, DhWarp.whiteWorld);
			float clip = DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(p.partialTicks);
			if (!Boolean.TRUE.equals(DhApi.Delayed.configs.graphics().lodOnlyMode().getValue())) {
				clip += 16f;
			}
			if (DhWarp.noClip) {
				clip = 0f;
				GL20C.glUniform1i(uDitherDhRendering, 0);
			}
			GL20C.glUniform1f(uClipDistance, clip);
			DhWarp.clipNow = clip;
			if (orbKeep >= 0 && !grid) {
				FoldNative.keepUniform(orbKeep);
			}

			// ---- the warp's numbers, as the game's terrain gets them (WarpRender.write) ----
			float[] w = WorldWarp.params();
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
			FloatBuffer six = stack.mallocFloat(24);
			six.put(w, 0, 16);
			six.put(cx).put(cy).put(cz).put(0f);
			six.put((float) (cam.x - cx)).put((float) (cam.y - cy)).put((float) (cam.z - cz)).put(1f);
			six.flip();
			GL20C.glUniform4fv(orbWarp, six);
			float sunA = WarpRender.sunAngle();
			GL20C.glUniform4f(orbSky, 0.47f, 0.65f, 1.0f, 1f);
			GL20C.glUniform4f(orbSun, (float) Math.cos(sunA), (float) Math.sin(sunA), 0f, sunA);
			GL20C.glUniformMatrix4fv(orbViewProj, false, new Matrix4f().m23(1f).m33(0f).get(stack.mallocFloat(16)));
			if (orbWarpData >= 0) {
				float[] d = WorldWarp.dataAt(cam.x, cam.z);
				FloatBuffer data = stack.callocFloat(256);
				data.put(d, 0, Math.min(d.length, 256));
				data.position(0).limit(256);
				GL20C.glUniform4fv(orbWarpData, data);
			}
			float reach = DhWarp.reach();
			GL20C.glUniform4f(orbCopyNow, 0f, reach, 0f, 0f);
			GL20C.glUniform4f(orbFogU, 0f, reach, 0f, reach);
			GL20C.glUniform1f(orbOwnY, "all".equals(DhWarp.mode) ? 1f : 0f);
			// (the clip first only in the programs for the ripples: there it spares the land under the real chunks the warp's paint;
			// held frame by frame in the sphere it bought nothing)
			if (orbSeal >= 0) {
				// (from the swell: the ripples bend the land too little to open its seams)
				float t = WorldWarp.params()[3];
				float k = Math.min(Math.max((t - 18.45f) / 1.0f, 0f), 1f);
				DhWarp.sealNow = "fold".equals(WorldWarp.source()) ? k : 1f;
				if (DhWarp.sealWater <= 0f && DhWarp.sealLand <= 0f) {
					DhWarp.sealNow = 0f;
				}
				GL20C.glUniform3f(orbSeal, DhWarp.sealWater * DhWarp.sealNow, DhWarp.sealLand * DhWarp.sealNow, DhWarp.SEAL_NO_CAP);
			}
			if (orbDebug >= 0) {
				GL20C.glUniform4f(orbDebug, DhWarp.debugMode, 0f, 0f, 0f);
			}
			if (orbCopyGrid >= 0 && orbCopyBits >= 0) {
				// (the chunks the Orrery's saved copy of the land draws: this far land is left out there)
				int[] corner = new int[2];
				int[] bits = grid ? null : dev.orbital.client.copy.CopyClient.clipMask(corner);
				if (bits == null) {
					GL20C.glUniform4f(orbCopyGrid, 0f, 0f, 0f, 0f);
				} else {
					GL20C.glUniform4f(orbCopyGrid, (float) (corner[0] * 16.0 - cam.x), (float) (corner[1] * 16.0 - cam.z), 1f, 0f);
					GL30C.glUniform4uiv(orbCopyBits, bits);
				}
			}
			// (w: FoldNative's later reads after the reveal: its land drawn but hidden, every vertex off the screen, the warp's work off)
			boolean hide = !grid && FoldNative.hidingDh();
			GL20C.glUniform4f(orbPlain, DhWarp.readAhead || hide ? 1f : DhWarp.plainV, DhWarp.readAhead ? 1f : DhWarp.plainF, DhWarp.earlyClip && DhWarp.clipFirst(warp) ? 0f : 1f, hide ? 1f : 0f);
			if (DhWarp.RIPPLE.equals(warp) && !grid) {
				// (its far land's program, which setModelOffsetPos binds for the buffers lying wholly far out, filled the same)
				DhWarpProgram f = DhWarp.PROGS.get(DhWarp.FARP);
				if (f != null && f.state == State.READY) {
					f.fillUniformData(p);
					GL33C.glUseProgram(id);
				}
			}
		} catch (Throwable t) {
			// (nothing of ours may stop Distant Horizons' own drawing: this frame's far land may be wrong, the next is its own again)
			state = State.FAILED;
			WorldWarp.failed("dh:fill:" + warp, "the " + warp + " world warp's numbers could not be handed to Distant Horizons' terrain shader: "
					+ "its far land stays still", t);
		}
	}

	private static Matrix4f joml(DhApiMat4f m) {
		return new Matrix4f(
				m.m00, m.m10, m.m20, m.m30,
				m.m01, m.m11, m.m21, m.m31,
				m.m02, m.m12, m.m22, m.m32,
				m.m03, m.m13, m.m23, m.m33);
	}
}
