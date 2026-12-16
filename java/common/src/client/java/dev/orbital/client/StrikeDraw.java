package dev.orbital.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.OrbitalMod;
import dev.orbital.client.StrikePasses.Pass;
import dev.orbital.client.fx.Look;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * One strike's draw: the words its client writes (its Look's TableWriter), its table up to the card (LiveStrike.upload), the world's
 * picture copied out (the pass samples it and draws over the same target), the Frame block (StrikeFrame), then its pass: QUALITY
 * FAST's half-size stage into two half pictures and the join over the world, or the full-size pass. Also the pictures every strike
 * shares (the scene's copy, the half pictures), the Frame block's rings and the block atlas's rectangles a frame. Called by
 * StrikeShader.runPasses for each strike, and by StrikePrime with `prime` (one corner pixel, ahead of the strike). Rust: the fork's
 * mod pass draw (horizon-client), lib.rs's `frame`.
 */
final class StrikeDraw {
	private StrikeDraw() {}

	// the half-size stage's pictures (RGBA16F, the picture's size halved and rounded up), shared by the strikes drawn in turn
	private static TextureTarget halfPicture;
	private static TextureTarget halfExtra;
	/**
	 * The Frame uniform's buffers, one ring for each strike drawn in a frame (by its place in the frame: two strikes on use two),
	 * so a strike's block is never written while the card may still read another's; and the copy of the world's picture the
	 * passes sample while they draw over it.
	 */
	private static final List<MappableRingBuffer> RINGS = new ArrayList<>();
	static TextureTarget scratch;

	private static MappableRingBuffer ring(int slot) {
		while (RINGS.size() <= slot) {
			RINGS.add(new MappableRingBuffer(() -> "orbital strike frame", 130, StrikeFrame.SIZE));
		}
		return RINGS.get(slot);
	}

	// ---- the block atlas for the passes that draw blocks (BlockAtlas; tools/build_shader.py's [atlas]) ----

	/** The atlas's resources the strikes' words were last packed for (BlockAtlas.version). */
	private static int atlasVersion;
	/** This frame's sprite rectangles (null when no strike drawing blocks is on). */
	static GpuTextureView atlasRects;

	/**
	 * Once a frame, outside every render pass: with a strike that draws blocks on, the sprites' rectangles up to date, and if the
	 * game's textures changed (a resource pack turned on or off) every such strike's words packed again for them.
	 */
	static void atlasFrame(List<LiveStrike> strikes) {
		atlasRects = null;
		boolean any = false;
		for (LiveStrike a : strikes) {
			any |= BlockAtlas.uses(a.fx.laser());
		}
		if (!any) {
			return;
		}
		try {
			BlockAtlas.refresh();
			if (BlockAtlas.version() != atlasVersion) {
				atlasVersion = BlockAtlas.version();
				for (LiveStrike a : strikes) {
					if (a.words != null && BlockAtlas.uses(a.fx.laser())) {
						BlockAtlas.pack(a.fx.laser(), a.words, 0, a.words.length);
						a.changed(0, a.words.length);
					}
				}
			}
			atlasRects = BlockAtlas.rects();
		} catch (Throwable e) {
			OrbitalMod.LOGGER.error("orbital: the block atlas could not be handed to the strike passes", e);
		}
	}

	// ---- the shared pictures ---------------------------------------------------------------------------------------------------

	/** When a strike was last drawn (System.nanoTime). */
	static long lastStrikeNs = System.nanoTime();
	/** How long with no strike on before the full-size pictures are given back to the card (`-Dorbital.targets.idleSeconds`). */
	private static final long TARGETS_IDLE_NS = (long) (Double.parseDouble(System.getProperty("orbital.targets.idleSeconds", "20")) * 1e9);
	/** How many times the shared pictures were given back (LaserResidency's log line). */
	static int targetsFreed;

	/**
	 * The pictures every strike shares (the scene's copy, the merged depth, the half-size stage's two), each the screen's size or a
	 * quarter of it: 14 + 14 + 7 + 7 MB at 2560 x 1366, 8 + 8 + 4 + 4 at 1920 x 1080, until 2026-12-03 kept on the card for the
	 * rest of the session after the first strike. Given back after TARGETS_IDLE_NS with no strike on (and not in a frame that drew
	 * a pass ahead of its strike, which uses them); made again, empty, by the next strike's first frame, as at the first strike.
	 */
	static void freeTargetsIdle(boolean primedNow) {
		if (primedNow) {
			lastStrikeNs = System.nanoTime();
			return;
		}
		if (System.nanoTime() - lastStrikeNs < TARGETS_IDLE_NS || (scratch == null && StrikeDepth.mergedDepth == null && halfPicture == null)) {
			return;
		}
		long bytes = targetBytes();
		if (scratch != null) {
			scratch.destroyBuffers();
			scratch = null;
		}
		if (halfPicture != null) {
			halfPicture.destroyBuffers();
			halfExtra.destroyBuffers();
			halfPicture = null;
			halfExtra = null;
		}
		StrikeDepth.freeMerged();
		targetsFreed++;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: no strike for {} s: the strikes' shared pictures given back ({} MiB of video memory)",
				TARGETS_IDLE_NS / 1_000_000_000L, String.format(java.util.Locale.ROOT, "%.1f", bytes / 1048576.0));
	}

	/** What the strikes' shared pictures hold on the card now (bytes): the scene copy (RGBA8), the merged depth (R32F), the half pair (RGBA16F). */
	static long targetBytes() {
		long b = 0;
		if (scratch != null) {
			b += 4L * scratch.width * scratch.height;
		}
		if (StrikeDepth.mergedDepth != null) {
			b += 4L * StrikeDepth.mergedDepth.width * StrikeDepth.mergedDepth.height;
		}
		if (halfPicture != null) {
			b += 2 * 8L * halfPicture.width * halfPicture.height;
		}
		return b;
	}

	/** The half-size stage's pictures for a picture of this size: half the width and height, rounded up. */
	private static void ensureHalf(int width, int height) {
		int w = (width + 1) / 2, h = (height + 1) / 2;
		if (halfPicture == null || halfPicture.width != w || halfPicture.height != h) {
			if (halfPicture != null) {
				halfPicture.destroyBuffers();
				halfExtra.destroyBuffers();
			}
			halfPicture = new TextureTarget("orbital half picture", w, h, GpuFormat.RGBA16_FLOAT, null);
			GlDiag.texture("the half-size stage's pictures", GpuFormat.RGBA16_FLOAT, w, h);
			halfExtra = new TextureTarget("orbital half extra", w, h, GpuFormat.RGBA16_FLOAT, null);
		}
	}

	// ---- the draw ----------------------------------------------------------------------------------------------------------------

	private static void bind(RenderPass rp, RenderPipeline pipeline, MappableRingBuffer frameUbo, RenderTarget main, LiveStrike a, Pass pass) {
		rp.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
		RenderSystem.bindDefaultUniforms(rp);
		rp.setUniform(StrikePasses.FRAME, frameUbo.currentBuffer());
		rp.setUniform(StrikePasses.SCENE, scratch.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		rp.setUniform(StrikePasses.DEPTH, StrikeDepth.passDepth != null ? StrikeDepth.passDepth : main.getDepthTextureView(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		if (StrikePasses.ATLAS_PIPES.containsKey(pipeline)) {
			GpuTextureView atlas = BlockAtlas.atlasView();
			if (atlas == null || atlasRects == null) {
				throw new IllegalStateException("the block atlas is not ready");
			}
			rp.setUniform(BlockAtlas.ATLAS, atlas, BlockAtlas.sampler());
			rp.setUniform(BlockAtlas.RECTS, atlasRects, ExactSampler.get());
		}
		if (pass.data) {
			rp.setUniform(StrikePasses.DATA, a.view, ExactSampler.get());
		}
	}

	/** For measuring (Prof): the pipelines drawn at least once, so a recording names each one's first draw. */
	private static final java.util.Set<RenderPipeline> DRAWN = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

	private static boolean firstDraw(RenderPipeline pipe) {
		return pipe != null && DRAWN.add(pipe);
	}

	/**
	 * Draws strike `a` over the world's picture, its Frame block in ring `slot` (its place among this frame's strikes); `prime`: drawn
	 * ahead into the corner pixel (StrikePrime). Nothing is drawn while its table or its pipelines are not there yet.
	 */
	static void draw(RenderTarget main, CameraRenderState cam, LiveStrike a, int slot, boolean prime) {
		draw(main, cam, a, slot, prime, null);
	}

	/**
	 * As above; `only` (with `prime`): of the pass's pipelines only that one is drawn, so that a laser's are primed one a frame
	 * (StrikePrime): each pipeline's first draw is where the driver finishes it, and two in one frame were one frame as long as both.
	 */
	static void draw(RenderTarget main, CameraRenderState cam, LiveStrike a, int slot, boolean prime, RenderPipeline only) {
		MappableRingBuffer frameUbo = prime ? StrikePrime.ring() : ring(slot);
		Pass pass = StrikePasses.ofLaser(a.fx.laser());
		float t = a.clock();
		Look look = a.look;
		if (look != null && look.writer() != null) {
			// (the words the client works out itself, once a frame instead of at every pixel: client/fx/TableWriters)
			look.writer().frame(a, a.fx, t, prime);
		}
		if (pass.data) {
			if (a.dirty && a.words != null) {
				Object sp = Prof.begin("upload");
				a.upload();
				Prof.end(sp);
			}
			// no table for this strike yet, or one with no path in it yet (word 0 is the samples' count: nothing to draw; Look.waitsForPath)
			if (a.view == null || a.words.length == 0 || (!prime && look != null && look.waitsForPath() && a.words[0] == 0)) {
				return;
			}
		}

		// the world's picture copied out first: the pass samples it (frame's scene_color) and draws over the same target
		if (scratch == null || scratch.width != main.width || scratch.height != main.height) {
			if (scratch != null) {
				scratch.destroyBuffers();
			}
			scratch = new TextureTarget("orbital strike scene", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
		}
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		GpuSpans.begin("copy"); // (for measuring: mcctl spans)
		Object sp = Prof.begin("copy");
		scratch.copyColorFrom(main);
		Prof.end(sp);
		GpuSpans.end("copy");

		StrikeFrame.write(frameUbo, main, cam, a, pass, prime, t);
		if (OrClock.ON && !prime && a.warp() == Look.Warp.ORRERY) {
			OrClock.pass(t); // (TEST ONLY: the frame's clocks logged, the pass's the last)
		}

		// the pass itself: FAST's half-size stage and join where wanted and built, else the full-size pass
		boolean wantFast = StrikePasses.fastWanted(pass);
		boolean fast = wantFast && StrikePasses.fastReady(pass);
		if (!fast) {
			if (wantFast && !pass.fastFailed) {
				// (QUALITY FAST wanted and its half-size stage not built yet: the full-size pass draws meanwhile only if it is built
				// already; it is not built for this, which would be a second compile of the whole pass)
				ShaderWarmup.urgent(pass.join);
				ShaderWarmup.urgent(pass.half);
				if (pass.halfIn != null) {
					ShaderWarmup.urgent(pass.halfIn);
				}
				if (pass.pipeline == null || !ShaderWarmup.ready(pass.pipeline) || ShaderWarmup.failed(pass.pipeline)) {
					return;
				}
			} else if (StrikePasses.readyOrWait(StrikePasses.full(pass)) == null) {
				// (its pass is still being built in the background: nothing drawn this frame, rather than the game stopping to compile it)
				return;
			}
		}
		// (a strike's first frame drawn: as risky as a prime, which may be off or not have come yet; the prime itself is marked by StrikePrime)
		boolean mark = !prime && !a.logged;
		if (mark) {
			SafeMode.enter("first draw", pass.name);
		}
		try {
			drawStages(main, a, pass, enc, frameUbo, fast, prime, t, prime ? only : null);
		} finally {
			if (mark) {
				SafeMode.leave();
			}
		}
	}

	/** The draw's render passes: FAST's half-size stage and join, or the full-size pass. */
	private static void drawStages(RenderTarget main, LiveStrike a, Pass pass, CommandEncoder enc, MappableRingBuffer frameUbo, boolean fast, boolean prime, float t,
			RenderPipeline only) {
		Object sp;
		if (fast && (only == null || only == pass.half || only == pass.halfIn)) {
			// QUALITY FAST: the smoke at half size into two pictures, then the rest at full size with those laid over the world
			ensureHalf(main.width, main.height);
			RenderPassDescriptor halfPass = RenderPassDescriptor.builder(() -> "Orbital strike (half size)")
					.withColorAttachment(halfPicture.getColorTextureView())
					.withColorAttachment(halfExtra.getColorTextureView())
					.build();
			GpuSpans.begin("half"); // (for measuring: the half-size stage, mcctl spans)
			sp = Prof.begin(prime ? "prime.half:" + pass.name : firstDraw(pass.half) ? "half.first:" + pass.name : "half");
			try (RenderPass rp = enc.createRenderPass(halfPass)) {
				if (prime) {
					rp.enableScissor(0, 0, 1, 1); // (primed: one pixel of the pictures, which the next draw writes whole)
				}
				if (only == null || only == pass.half) {
					bind(rp, pass.half, frameUbo, main, a, pass);
					rp.draw(3, 1, 0, 0);
				}
				if (pass.halfIn != null && (only == null || only == pass.halfIn)) {
					// (the stage's other side, drawn over the first where it holds: tools/build_shader.py 4f)
					bind(rp, pass.halfIn, frameUbo, main, a, pass);
					rp.draw(3, 1, 0, 0);
				}
			}
			Prof.end(sp);
			GpuSpans.end("half");
		}
		if (only != null && only != (fast ? pass.join : pass.pipeline)) {
			frameUbo.rotate();
			return; // (primed one a frame: this frame's was the half-size stage)
		}
		GpuSpans.begin(fast ? "join" : "full"); // (for measuring: the full-size pass, or FAST's join, mcctl spans)
		sp = Prof.begin((prime ? "prime." : firstDraw(fast ? pass.join : pass.pipeline) ? "first:" : "") + (fast ? "join" : "full") + ":" + pass.name);
		try (RenderPass rp = enc.createRenderPass(() -> "Orbital strike", main.getColorTextureView(), Optional.empty(), null,
				OptionalDouble.empty())) {
			if (prime) {
				rp.enableScissor(0, 0, 1, 1); // (primed: the corner pixel, for this one frame)
			}
			bind(rp, fast ? pass.join : pass.pipeline, frameUbo, main, a, pass);
			if (fast) {
				rp.setUniform(StrikePasses.HALF_PICTURE, halfPicture.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				rp.setUniform(StrikePasses.HALF_EXTRA, halfExtra.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			}
			rp.draw(3, 1, 0, 0);
		}
		Prof.end(sp);
		GpuSpans.end(fast ? "join" : "full");
		frameUbo.rotate();

		if (!a.logged && !prime) {
			a.logged = true;
			StrikeShader.say("the " + pass.name + " shader drew its first frame (" + (fast ? "QUALITY FAST, half-size stage" : "full size") + "; clock " + String.format("%.1f", t) + " s; "
					+ (StrikeDepth.haveLevelProjection ? "the level's projection" : "the camera's projection") + (StrikeShader.shaderPackActive() ? ", after a shader pack's picture" : "") + ")");
		}
	}
}
