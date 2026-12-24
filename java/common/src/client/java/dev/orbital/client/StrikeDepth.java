package dev.orbital.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.OrbitalMod;
import dev.orbital.client.fx.Look;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;

/**
 * The depth and projection the strike passes are handed each frame. The game's own, in the 0 to 1 range the passes work in
 * (dev.orbital.DepthRange; the level's projection with its walking bob, GameRendererMixin); or a merged depth: Distant Horizons'
 * far land folded in (dhmerge.fsh, `mergeDh`), or, without it, a flat ground past the render distance where Horizon's far terrain
 * would be (groundmerge.fsh, `mergeGround`). Both merges are written by hand (no Rust counterpart: Horizon's far terrain is in its
 * own depth). Called by StrikeShader.runPasses once a frame before the strikes are drawn; StrikePrime draws the merges once ahead.
 */
final class StrikeDepth {
	private StrikeDepth() {}

	/** This frame's depth for the passes (the game's, or the merged one), its projection (null: the world's own) and far plane. */
	static GpuTextureView passDepth;
	static Matrix4f passProj;
	static float passFar;
	static float passNear;
	private static final float MERGE_NEAR = 0.5f;
	/** The merged depth's picture (mergeDh's or mergeGround's: one a frame), the size of the world's picture. */
	static TextureTarget mergedDepth;
	static RenderPipeline mergePipe;
	private static boolean mergeFailed;
	private static MappableRingBuffer mergeRing;

	/** How far the ground past the render distance reaches (blocks along the ray), and the merged projection's far plane with it. */
	private static final float GROUND_FAR = 32768f;
	static RenderPipeline groundPipe;
	private static boolean groundFailed;
	private static MappableRingBuffer groundRing;
	private static boolean groundSaid;

	/** The projection the level was drawn with this frame (the walking bob, hurt tilt and nausea in it: GameRendererMixin), 0 to 1 depth. */
	static final Matrix4f levelProjection = new Matrix4f();
	static boolean haveLevelProjection;
	/** The same in the game's own depth range (-1 to 1 on a Mac): the far land draws in that range, its bob taken from this. */
	static final Matrix4f levelProjectionGame = new Matrix4f();

	/**
	 * Where the walking bob had the eye this frame, in the view's own space (x right, y up, z back; zero without a bob). The passes are
	 * handed the projection with this shift taken out (SteadyEye), so what they rebuild from the depth lies off by it: a pass that needs
	 * the world's own heights (the Tsunami's wet ground, a block's top at a whole number) takes it back (StrikeFrame: camera_rest, `eyeWorldNow`).
	 */
	static final org.joml.Vector3f eyeShift = new org.joml.Vector3f();

	/** The same in the world's axes, for the draw being written (measuring: PassDump). */
	static final org.joml.Vector3f eyeWorldNow = new org.joml.Vector3f();

	/** Whether a pass that wants it is told the eye's real place (`mcctl eyefix off`: for comparing, as it was before). */
	static volatile boolean eyeFix = true;

	static void captureProjection(Matrix4f projection) {
		// (the walking bob's shift of the eye taken out, its tilt kept: every direction the passes take from the depth then comes out
		// right, and nothing they draw rocks with the hand as the player walks: dev.orbital.SteadyEye, 2026-12-12)
		org.joml.Vector3f e = dev.orbital.SteadyEye.eye(projection);
		Matrix4f steady = dev.orbital.SteadyEye.of(projection, e);
		if (e == null) {
			eyeShift.zero();
		} else {
			eyeShift.set(e);
		}
		levelProjection.set(dev.orbital.DepthRange.toZeroToOne(steady, zeroToOne()));
		levelProjectionGame.set(steady);
		haveLevelProjection = true;
	}

	/** Whether the game draws with a 0 to 1 depth range (ARB_clip_control); not on a Mac's OpenGL 4.1 (DepthRange says why). */
	private static Boolean zeroToOne;

	static boolean zeroToOne() {
		Boolean z = zeroToOne;
		if (z == null) {
			com.mojang.renderpearl.api.device.GpuDevice d = RenderSystem.tryGetDevice();
			if (d == null) {
				return true;
			}
			z = zeroToOne = d.getDeviceInfo().isZZeroToOne();
			if (!z) {
				OrbitalMod.LOGGER.info("orbital: the game draws with OpenGL's -1 to 1 depth range (no ARB_clip_control, as on a Mac): the strike passes are handed its projection in the 0 to 1 range they work in");
			}
		}
		return z;
	}

	/** The game's projection this frame (without the walking bob), in the 0 to 1 depth range the passes work in. */
	static Matrix4f camProjection(CameraRenderState cam) {
		return dev.orbital.DepthRange.toZeroToOne(cam.projectionMatrix, zeroToOne());
	}

	/** The projection the passes are handed this frame: the merged depth's, the level's, or the camera's. */
	static Matrix4f projection(CameraRenderState cam) {
		return passProj != null ? new Matrix4f(passProj) : haveLevelProjection ? new Matrix4f(levelProjection) : camProjection(cam);
	}

	/**
	 * This frame's depth for the passes (once a frame, strikes on): the game's, then Distant Horizons' far land folded in if it is
	 * loaded and on, else the ground past the render distance if that is on. A merge that throws is switched off until the game
	 * restarts (logged once as an ERROR), and the frame goes on with the game's depth.
	 */
	static void prepare(RenderTarget main, CameraRenderState cam, List<LiveStrike> strikes) {
		passDepth = main.getDepthTextureView();
		passProj = null;
		passFar = cam.depthFar;
		Object sp;
		if (StrikeShader.DH_LOADED && ClientState.dhDepth && !strikes.isEmpty() && !dev.orbital.client.warp.FoldFar.standsIn()) { // (the Fold's grid in that land's place under a shader pack: mergeGround hands its depth over)
			try {
				GpuSpans.begin("merge"); // (for measuring: the card's time folding DH's depth in, mcctl spans)
				sp = Prof.begin("merge.dh");
				mergeDh(main, cam, strikes);
				Prof.end(sp);
				GpuSpans.end("merge");
			} catch (Throwable e) {
				mergeFailed = true;
				passDepth = main.getDepthTextureView();
				passProj = null;
				passFar = cam.depthFar;
				OrbitalMod.LOGGER.error("Folding Distant Horizons' depth into the strike passes failed: they draw without its far terrain until the game restarts", e);
			}
		}
		// (no far terrain folded in: a ground past the render distance, where Horizon's far terrain would be)
		if (passProj == null && StrikeShader.farGround && !groundFailed) {
			try {
				sp = Prof.begin("merge.ground");
				mergeGround(main, cam, strikes);
				Prof.end(sp);
			} catch (Throwable e) {
				groundFailed = true;
				passDepth = main.getDepthTextureView();
				passProj = null;
				passFar = cam.depthFar;
				OrbitalMod.LOGGER.error("Giving the strike passes a ground past the render distance failed: they draw without it until the game restarts", e);
			}
		}
	}

	/**
	 * Folds Distant Horizons' depth into the passes' (dhmerge.fsh): where the game's depth is sky and Distant Horizons drew land,
	 * its land's depth. Both go into one projection, the game's with its far plane pushed out past Distant Horizons' land, which
	 * the passes are then handed in place of the game's (their positions come from depth through it, so they see that land as
	 * land: the stars, haze and far wrecks stop being drawn over it). Without Distant Horizons drawing, nothing changes.
	 */
	private static void mergeDh(RenderTarget main, CameraRenderState cam, List<LiveStrike> strikes) {
		if (mergeFailed) {
			return;
		}
		GpuTextureView dh = DhDepth.view();
		if (dh == null) {
			return;
		}
		Matrix4f p = camProjection(cam);
		if (Math.abs(p.m23() + 1f) > 1e-4f) {
			return; // (not a plain perspective: leave the game's)
		}
		Matrix4f level = haveLevelProjection ? new Matrix4f(levelProjection) : camProjection(cam);
		// (the game's planes from its matrix. 26.3's depth is reversed, near 1 and far 0: Projection.getMatrix builds JOML's
		// zero-to-one perspective with near and far swapped, so m22 = n/(f-n) and m32 = f*n/(f-n); then its far plane out past
		// Distant Horizons' farthest land)
		float n = p.m32() / (p.m22() + 1f), f = p.m32() / p.m22();
		float dhFarNdc = DhDepth.negOneRange ? DhDepth.farDepth * 2f - 1f : DhDepth.farDepth;
		float dhFar = DhDepth.b / (dhFarNdc + DhDepth.a);
		float far = Math.max(f, Float.isFinite(dhFar) && dhFar > 0f ? Math.min(dhFar * 1.05f, 1e6f) : 1e6f);
		// (and its near plane out to MERGE_NEAR: a depth's precision far off goes as the near plane, and at the game's 0.05 its
		// far land came out in steps of blocks (1 at 1,000 blocks, 5 at 2,000), banding the effects drawn on it; only what is
		// nearer than MERGE_NEAR, a wall the camera is pressed to, reads as at the near plane)
		float nn = Math.max(n, MERGE_NEAR);
		// (the same reversed projection with those planes, times the bob and tilt the level's own matrix has over the plain one)
		Matrix4f out = new Matrix4f(p).m22(nn / (far - nn)).m32(far * nn / (far - nn))
				.mul(new Matrix4f(p).invert()).mul(level);
		if (mergePipeline() == null) {
			return;
		}
		if (ShaderWarmup.failed(mergePipe)) {
			throw new IllegalStateException("the Distant Horizons depth merge did not compile");
		}
		if (!ShaderWarmup.ready(mergePipe)) {
			ShaderWarmup.urgent(mergePipe);
			return; // (being built in the background: the passes see the game's depth till it is)
		}
		if (mergeRing == null) {
			mergeRing = new MappableRingBuffer(() -> "orbital dh depth merge", 130, 3 * 64 + 2 * 16);
			OrbitalMod.LOGGER.info("orbital: the strike passes now see Distant Horizons' far terrain");
		}
		mergeTarget(main);
		// (the Fold's horizon: while its void is on, the sky past Distant Horizons' land just under the horizon is given the strike's ground)
		boolean fold = false;
		for (LiveStrike a : strikes) {
			fold |= a.warp() == Look.Warp.FOLD;
		}
		float[] hz = dev.orbital.client.warp.FoldFar.horizonForDh(fold, cam.pos.y, Float.isFinite(dhFar) && dhFar > 0f ? Math.min(dhFar, 8192f) : 4096f, far);
		try (GpuBufferSlice.MappedView v = mergeRing.currentBuffer().map(false, true)) {
			Std140Builder.intoBuffer(v.data())
					.putMat4f(new Matrix4f(level).invert())
					.putMat4f(out)
					.putVec4(DhDepth.a, DhDepth.b, DhDepth.farDepth, DhDepth.negOneRange ? 1f : 0f)
					.putMat4f(new Matrix4f(cam.viewRotationMatrix).invert())
					.putVec4(hz[0], hz[1], hz[2], hz[3]);
		}
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass rp = enc.createRenderPass(() -> "Orbital Distant Horizons depth", mergedDepth.getColorTextureView(), Optional.empty(),
				null, OptionalDouble.empty())) {
			rp.setPipeline(RenderSystem.getCompiledPipeline(mergePipe));
			RenderSystem.bindDefaultUniforms(rp);
			rp.setUniform("DhMerge_block", mergeRing.currentBuffer());
			rp.setUniform("McDepth", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			rp.setUniform("DhDepth", dh, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			rp.draw(3, 1, 0, 0);
		}
		mergeRing.rotate();
		passDepth = mergedDepth.getColorTextureView();
		passProj = out;
		passFar = far;
		passNear = nn;
	}

	/**
	 * Gives the passes a ground where the game's depth is sky below the horizon (groundmerge.fsh). The passes were written for
	 * Horizon, whose far terrain (its LOD land) fills every pixel below the horizon, so they never meet sky there; here the game
	 * draws nothing past the render distance, and the dust, smoke and land they lay on the ground hung in the sky past it (a flat
	 * sheet of dust across the horizon, a disc of dust floating over the far land, the Supervolcano's land as a plateau). The
	 * ground is the flat plane at the ground of the strike nearest the camera (the top of the block it hit: what the passes take
	 * as the land's level), the nearest honest stand-in for the far terrain the client doesn't have. Where the game drew anything,
	 * its depth is kept (put into the merged projection, as mergeDh does): nothing changes over loaded land. Left out while the
	 * Fold is on (its void below the horizon is the folded world's, not missing land) and when the camera is at or under that
	 * ground (no ray going down meets it).
	 */
	private static void mergeGround(RenderTarget main, CameraRenderState cam, List<LiveStrike> strikes) {
		LiveStrike near = null;
		double best = Double.MAX_VALUE;
		boolean foldGrid = false;
		for (LiveStrike a : strikes) {
			if (a.warp() == Look.Warp.FOLD) {
				// [nodh] (the Fold's grid standing in for the far land without Distant Horizons, client/warp/FoldFar: its land handed to the
				// passes as Distant Horizons' is (mergeDh), no plane past it; else none, as before)
				if (!dev.orbital.client.warp.FoldFar.standsIn()) {
					return;
				}
				foldGrid = true;
			}
			double dx = a.fx.tx() - cam.pos.x, dz = a.fx.tz() - cam.pos.z, dd = dx * dx + dz * dz;
			if (dd < best) {
				best = dd;
				near = a;
			}
		}
		if (near == null) {
			return;
		}
		float h = foldGrid ? 0f : (float) (near.fx.by() + 1 - cam.pos.y);
		// [farland] (the far land drawn this frame: its land where it has some, the plane past it; client/farland, off by default)
		GpuTextureView farView = dev.orbital.client.farland.FarLand.distView();
		if (h >= -0.01f) {
			if (farView == null) {
				return;
			}
			h = 0f; // (no plane below the camera: the far land alone)
		}
		Matrix4f p = camProjection(cam);
		if (Math.abs(p.m23() + 1f) > 1e-4f) {
			return; // (not a plain perspective: leave the game's)
		}
		Matrix4f level = haveLevelProjection ? new Matrix4f(levelProjection) : camProjection(cam);
		// (the game's planes from its matrix, its far plane out past the ground, its near plane out to MERGE_NEAR: as mergeDh)
		float n = p.m32() / (p.m22() + 1f), f = p.m32() / p.m22();
		float far = Math.max(f, GROUND_FAR * 1.05f);
		float nn = Math.max(n, MERGE_NEAR);
		Matrix4f out = new Matrix4f(p).m22(nn / (far - nn)).m32(far * nn / (far - nn))
				.mul(new Matrix4f(p).invert()).mul(level);
		RenderPipeline pipe = groundPipeline();
		if (farView != null && farPipeline() != null && !ShaderWarmup.failed(farPipe)) {
			if (ShaderWarmup.ready(farPipe)) {
				pipe = farPipe;
			} else {
				ShaderWarmup.urgent(farPipe); // (the plane meanwhile, as before)
			}
		}
		if (pipe != farPipe) {
			farView = null;
		}
		if (pipe == null) {
			return;
		}
		if (ShaderWarmup.failed(pipe)) {
			throw new IllegalStateException("the ground merge did not compile");
		}
		if (!ShaderWarmup.ready(pipe)) {
			ShaderWarmup.urgent(pipe);
			return; // (being built in the background: the passes see the game's depth till it is)
		}
		if (groundRing == null) {
			groundRing = new MappableRingBuffer(() -> "orbital ground merge", 130, 3 * 64 + 16);
		}
		if (!groundSaid) {
			groundSaid = true;
			OrbitalMod.LOGGER.info("orbital: the strike passes see a ground past the render distance (no far terrain folded in; -Dorbital.farground=off leaves it out)");
		}
		mergeTarget(main);
		try (GpuBufferSlice.MappedView v = groundRing.currentBuffer().map(false, true)) {
			Std140Builder.intoBuffer(v.data())
					.putMat4f(new Matrix4f(level).invert())
					.putMat4f(out)
					.putMat4f(new Matrix4f(cam.viewRotationMatrix).invert())
					.putVec4(h, GROUND_FAR, 0f, 0f);
		}
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass rp = enc.createRenderPass(() -> "Orbital ground past the render distance", mergedDepth.getColorTextureView(), Optional.empty(),
				null, OptionalDouble.empty())) {
			rp.setPipeline(RenderSystem.getCompiledPipeline(pipe));
			RenderSystem.bindDefaultUniforms(rp);
			rp.setUniform("GroundMerge_block", groundRing.currentBuffer());
			rp.setUniform("McDepth", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			if (farView != null) {
				rp.setUniform("FarDist", farView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)); // [farland]
			}
			rp.draw(3, 1, 0, 0);
		}
		groundRing.rotate();
		passDepth = mergedDepth.getColorTextureView();
		passProj = out;
		passFar = far;
		passNear = nn;
	}

	/** The merged depth's texture, made (or made again at a new size) for the world's picture. */
	static void mergeTarget(RenderTarget main) {
		if (mergedDepth == null || mergedDepth.width != main.width || mergedDepth.height != main.height) {
			if (mergedDepth != null) {
				mergedDepth.destroyBuffers();
			}
			mergedDepth = new TextureTarget("orbital merged depth", main.width, main.height, GpuFormat.R32_FLOAT, null);
			GlDiag.texture("the merged depth", GpuFormat.R32_FLOAT, main.width, main.height);
		}
	}

	/** No strike for a while: the merged depth given back to the card (StrikeDraw.freeTargetsIdle). */
	static void freeMerged() {
		if (mergedDepth != null) {
			mergedDepth.destroyBuffers();
			mergedDepth = null;
		}
		passDepth = null;
	}

	/** The ground merge's pipeline, made (not compiled: ShaderWarmup builds it) the first time it is asked for. */
	static RenderPipeline groundPipeline() {
		if (groundPipe == null) {
			BindGroupLayout layout = BindGroupLayout.builder()
					.withUniform("McDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("GroundMerge_block", UniformType.UNIFORM_BUFFER)
					.build();
			groundPipe = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
					.withVertexShader(OrbitalMod.id("post/strike"))
					.withFragmentShader(OrbitalMod.id("post/groundmerge"))
					.withLocation(OrbitalMod.id("pipeline/groundmerge_post"))
					.withBindGroupLayout(layout)
					.withColorTargetState(0, new ColorTargetState(Optional.empty(), GpuFormat.R32_FLOAT, ColorTargetState.WRITE_ALL))
					.build();
			ShaderWarmup.want(groundPipe);
		}
		return groundPipe;
	}

	/** [farland] The ground merge with the far land's distance (farmerge.fsh), made (not compiled) the first time it is asked for. */
	static RenderPipeline farPipe;

	static RenderPipeline farPipeline() {
		if (farPipe == null) {
			BindGroupLayout layout = BindGroupLayout.builder()
					.withUniform("McDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("FarDist", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("GroundMerge_block", UniformType.UNIFORM_BUFFER)
					.build();
			farPipe = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
					.withVertexShader(OrbitalMod.id("post/strike"))
					.withFragmentShader(OrbitalMod.id("post/farmerge"))
					.withLocation(OrbitalMod.id("pipeline/farmerge_post"))
					.withBindGroupLayout(layout)
					.withColorTargetState(0, new ColorTargetState(Optional.empty(), GpuFormat.R32_FLOAT, ColorTargetState.WRITE_ALL))
					.build();
			ShaderWarmup.want(farPipe);
		}
		return farPipe;
	}

	/** The depth merge's pipeline, made (not compiled: ShaderWarmup builds it) the first time it is asked for. */
	static RenderPipeline mergePipeline() {
		if (mergePipe == null) {
			BindGroupLayout layout = BindGroupLayout.builder()
					.withUniform("McDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("DhDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("DhMerge_block", UniformType.UNIFORM_BUFFER)
					.build();
			mergePipe = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
					.withVertexShader(OrbitalMod.id("post/strike"))
					.withFragmentShader(OrbitalMod.id("post/dhmerge"))
					.withLocation(OrbitalMod.id("pipeline/dhmerge_post"))
					.withBindGroupLayout(layout)
					.withColorTargetState(0, new ColorTargetState(Optional.empty(), GpuFormat.R32_FLOAT, ColorTargetState.WRITE_ALL))
					.build();
			ShaderWarmup.want(mergePipe);
		}
		return mergePipe;
	}
}
