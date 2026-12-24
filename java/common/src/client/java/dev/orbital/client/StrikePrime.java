package dev.orbital.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.Net;
import dev.orbital.OrbitalMod;
import dev.orbital.client.StrikePasses.Pass;
import dev.orbital.client.fx.Looks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * Each strike pipeline drawn once before a strike needs it (the port's own; java/docs/round-2026-12-01-port/spikes.md). A program that
 * comes from the builder process as a binary (GlPrograms) is finished by NVIDIA's driver for the game's draw state at its first draw:
 * seconds for a big pass with the driver's shader cache cold (a first start after the mod's passes change), 15-90 ms with it warm,
 * and the render thread waits for it at its next call into the driver. That first draw was the strike's first frame, so every strike
 * began with a stalled frame (0.5-1.5 s cold). So each pipeline is drawn once as soon as it is built, the same way the strike draws
 * it (the same programs, pictures, textures and their formats, the frame's block written for a strike just fired: StrikeDraw.draw with
 * `prime`), but into one corner pixel only (a scissor), and the pass's table empty. The firer's client says its effects are built
 * (StrikePasses.chosenBuilt, dev.orbital.FireHold) only once its pipelines are primed, so the wait comes while LOADING shows, before
 * the strike. One pipeline a frame (SPREAD), and never in a frame that took a program (LoadBudget); the chosen laser's first,
 * others only while no strike is on.
 * `-Dorbital.prime=off` leaves it out. Called by StrikeShader.run each frame, and by LoadScreen while a world loads; the warps prime
 * their own (WarpRender, DhWarp), within the same one a frame.
 */
final class StrikePrime {
	private StrikePrime() {}

	static final boolean PRIME = !"off".equals(System.getProperty("orbital.prime"));
	/**
	 * A laser's pipelines primed one a frame (its half-size stage, its other side, its join), not all in one: each first draw is where
	 * the driver finishes a program, so all in one frame made one frame as long as them all (the Sky Breaks' 3.7 s with a cold driver
	 * cache, rc check 2026-12-07). `-Dorbital.prime.spread=off`: all in one frame, as before.
	 */
	static final boolean SPREAD = !"off".equals(System.getProperty("orbital.prime.spread"));
	private static final java.util.Set<RenderPipeline> PRIMED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	/** Frames a merge pipeline has waited to be primed (its inputs not there yet): given up on (taken as primed) after PRIME_PATIENCE. */
	private static final Map<RenderPipeline, Integer> PRIME_WAITED = new java.util.IdentityHashMap<>();
	private static final int PRIME_PATIENCE = 240;
	private static MappableRingBuffer primeRingBuf;

	/** The Frame block's ring for the draws made ahead (apart from the strikes' own, StrikeDraw.ring). */
	static MappableRingBuffer ring() {
		if (primeRingBuf == null) {
			primeRingBuf = new MappableRingBuffer(() -> "orbital strike prime", 130, StrikeFrame.SIZE);
		}
		return primeRingBuf;
	}

	/** How many pipelines have been drawn ahead (StrikeShader.run: a frame that primed one keeps the shared pictures). */
	static int count() {
		return PRIMED.size();
	}

	/** The resources were reloaded: every pipeline gets a new program, to be drawn once ahead again. */
	static void forgetAll() {
		PRIMED.clear();
		PRIME_WAITED.clear();
	}

	/** `pipe`'s program was let go (LaserResidency): drawn ahead again when it is built again. */
	static void forget(RenderPipeline pipe) {
		PRIMED.remove(pipe);
	}

	/** Whether `pipe` has been drawn once ahead (or need not be: priming off, or it failed). */
	static boolean primed(RenderPipeline pipe) {
		return !PRIME || pipe == null || PRIMED.contains(pipe) || ShaderWarmup.failed(pipe);
	}

	private static boolean wantsPrime(RenderPipeline pipe) {
		return pipe != null && !primed(pipe) && ShaderWarmup.ready(pipe);
	}

	/** Render thread, each frame before the strikes are drawn: primes the next pipeline waiting for it, if any. */
	static void some(RenderTarget main, CameraRenderState cam, boolean strikesOn) {
		if (!PRIME || (LoadBudget.BY_FRAME && !LoadBudget.free())) {
			return; // (this frame has taken a program already: LoadBudget, the next frame)
		}
		try {
			// (until Distant Horizons has drawn something its merge can't be, and what comes after it goes on meanwhile)
			if (StrikeShader.DH_LOADED && wantsPrime(StrikeDepth.mergePipe) && primeMerge(main, StrikeDepth.mergePipe, true)) {
				return;
			}
			if (wantsPrime(StrikeDepth.groundPipe)) {
				primeMerge(main, StrikeDepth.groundPipe, false);
				return;
			}
			dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
			Pass chosen = picked != null ? StrikePasses.PASSES.get(Looks.passOf(picked.index())) : null;
			if (chosen != null && wanted(chosen) != null) {
				primePass(main, cam, chosen);
				return;
			}
			if (strikesOn) {
				return; // (another laser's: not while a strike is drawn, which it would stall)
			}
			for (Pass p : StrikePasses.PASSES.values()) {
				if (wanted(p) != null) {
					primePass(main, cam, p);
					return;
				}
			}
		} catch (Throwable e) {
			OrbitalMod.LOGGER.warn("orbital: drawing a strike pass ahead of its strike failed ({}): it is drawn first at the strike", e.toString());
			SafeMode.event("drawing a pass ahead failed: " + e);
		}
	}

	/** Set once a draw with no world failed: the rest are left for the world's frames. */
	private static boolean aheadOff;

	/**
	 * As {@link #some}, with no world yet (LoadScreen): the chosen laser's next pipeline only, seen from a camera made up here, as the game
	 * has none. Distant Horizons' merge and the world warps need their land drawn, so they wait for the world.
	 */
	static void ahead(RenderTarget main) {
		if (!PRIME || aheadOff || (LoadBudget.BY_FRAME && !LoadBudget.free())) {
			return;
		}
		String n = StrikePasses.chosenPass();
		Pass chosen = n == null ? null : StrikePasses.PASSES.get(n);
		List<RenderPipeline> set = chosen == null ? null : wanted(chosen);
		boolean ground = wantsPrime(StrikeDepth.groundPipe);
		if (!ground && set == null) {
			return;
		}
		StrikeDraw.lastStrikeNs = System.nanoTime(); // (the shared pictures it draws with are kept for the next one)
		try {
			if (ground) {
				primeMerge(main, StrikeDepth.groundPipe, false);
			} else {
				primePass(main, noWorld(main), chosen);
			}
		} catch (Throwable e) {
			// (not taken as drawn, as it is in a world: it is tried again there)
			aheadOff = true;
			PRIMED.remove(StrikeDepth.groundPipe);
			if (set != null) {
				set.forEach(PRIMED::remove);
			}
			OrbitalMod.LOGGER.warn("orbital: drawing a strike pass under the loading screen failed ({}): it is drawn ahead in the world instead", e.toString());
		}
	}

	/** A camera as the game's, level, 100 up, for a frame with no world. */
	private static CameraRenderState noWorld(RenderTarget main) {
		CameraRenderState cam = new CameraRenderState();
		cam.pos = new net.minecraft.world.phys.Vec3(0.0, 100.0, 0.0);
		cam.depthFar = 1024f;
		// (the game's own projection: its depth is reversed, so near and far change places)
		cam.projectionMatrix.setPerspective((float) Math.toRadians(70.0), (float) main.width / main.height, cam.depthFar, 0.05f, StrikeDepth.zeroToOne());
		return cam;
	}

	/** The pipelines `p` draws with at the QUALITY chosen, if they are all built and one of them is not primed yet; else null. */
	private static List<RenderPipeline> wanted(Pass p) {
		if (p.failed) {
			return null;
		}
		boolean fast = StrikePasses.fastWanted(p) && !p.fastFailed;
		List<RenderPipeline> set = new ArrayList<>();
		if (fast) {
			if (p.half == null || p.join == null) {
				return null;
			}
			set.add(p.half);
			if (p.halfIn != null) {
				set.add(p.halfIn);
			}
			set.add(p.join);
		} else {
			if (p.pipeline == null) {
				return null;
			}
			set.add(p.pipeline);
		}
		boolean any = false;
		for (RenderPipeline pipe : set) {
			if (!ShaderWarmup.ready(pipe) && !ShaderWarmup.failed(pipe)) {
				return null;
			}
			any |= !primed(pipe);
		}
		return any ? set : null;
	}

	/** Draws pass `p` once, as a strike of it fired just now from where the camera is, into the corner pixel. */
	private static void primePass(RenderTarget main, CameraRenderState cam, Pass p) {
		List<RenderPipeline> set = wanted(p);
		RenderPipeline only = null;
		if (SPREAD) {
			for (RenderPipeline pipe : set) {
				if (!primed(pipe)) {
					only = pipe;
					break;
				}
			}
		}
		int laser = -1;
		for (dev.orbital.Laser l : dev.orbital.Laser.ALL) {
			if (Looks.passOf(l.index()).equals(p.name)) {
				laser = l.index();
				break;
			}
		}
		LoadBudget.takeForDraw("first draw " + p.name);
		Object sp = Prof.begin("prime:" + p.name);
		long t0 = System.nanoTime();
		// (the pass's first draw: where the driver finishes a program it took as a binary; SafeMode's marker says so while it lasts)
		SafeMode.enter("first draw", p.name);
		try {
			if (laser >= 0) {
				// (a strike 300 blocks off and 60 below, fired now: what the frame's block holds at a strike's first frame)
				double x = cam.pos.x + 300.0, y = cam.pos.y - 60.0, z = cam.pos.z;
				Net.StrikeFx fx = new Net.StrikeFx(-1, laser, x, y, z, (int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z), 0f, 0.5f,
						0, 0, 0, 0f, 60f, (float) cam.pos.x, (float) cam.pos.y, (float) cam.pos.z);
				LiveStrike a = new LiveStrike(fx, p.data ? new int[4] : null);
				a.logged = true;
				// (the depth the strike reads: the merged one, as with Distant Horizons or the far ground, else the game's)
				GpuTextureView keepDepth = StrikeDepth.passDepth;
				if ((StrikeShader.DH_LOADED && ClientState.dhDepth) || StrikeShader.farGround) {
					StrikeDepth.mergeTarget(main);
					StrikeDepth.passDepth = StrikeDepth.mergedDepth.getColorTextureView();
				} else {
					StrikeDepth.passDepth = main.getDepthTextureView();
				}
				if (BlockAtlas.uses(laser)) {
					BlockAtlas.refresh();
					StrikeDraw.atlasRects = BlockAtlas.rects();
				}
				try {
					StrikeDraw.draw(main, cam, a, 0, true, only);
				} finally {
					a.release();
					StrikeDepth.passDepth = keepDepth;
					StrikeDraw.atlasRects = null;
				}
			}
		} finally {
			SafeMode.leave();
			if (only != null) {
				PRIMED.add(only);
			} else {
				PRIMED.addAll(set);
			}
			Prof.end(sp);
		}
		long ms = (System.nanoTime() - t0) / 1_000_000L;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {} shader drawn once ahead of its strikes{} ({} ms on the render thread to hand it over; the driver finishes it before the next frame)",
				p.name, only != null ? " (" + only.getLocation().getPath() + ")" : "", ms);
	}

	/** Draws a depth merge once into the corner pixel of its picture (which it writes whole each frame it is used). False: it can't be yet. */
	private static boolean primeMerge(RenderTarget main, RenderPipeline pipe, boolean dh) {
		GpuTextureView dhView = dh ? DhDepth.view() : null;
		if (dh && dhView == null) {
			// (Distant Horizons has drawn nothing yet: tried again next frame, and given up on after a while)
			if (PRIME_WAITED.merge(pipe, 1, Integer::sum) > PRIME_PATIENCE) {
				PRIMED.add(pipe);
			}
			return false;
		}
		LoadBudget.takeForDraw(dh ? "first draw dhmerge" : "first draw groundmerge");
		Object sp = Prof.begin(dh ? "prime:dhmerge" : "prime:groundmerge");
		SafeMode.enter("first draw", dh ? "dhmerge" : "groundmerge");
		try {
			StrikeDepth.mergeTarget(main);
			MappableRingBuffer ring = ring();
			CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
			try (RenderPass rp = enc.createRenderPass(() -> "Orbital prime", StrikeDepth.mergedDepth.getColorTextureView(), Optional.empty(), null,
					OptionalDouble.empty())) {
				rp.enableScissor(0, 0, 1, 1);
				rp.setPipeline(RenderSystem.getCompiledPipeline(pipe));
				RenderSystem.bindDefaultUniforms(rp);
				rp.setUniform(dh ? "DhMerge_block" : "GroundMerge_block", ring.currentBuffer());
				rp.setUniform("McDepth", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				if (dh) {
					rp.setUniform("DhDepth", dhView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				}
				rp.draw(3, 1, 0, 0);
			}
			ring.rotate();
		} finally {
			SafeMode.leave();
			PRIMED.add(pipe);
			Prof.end(sp);
		}
		return true;
	}
}
