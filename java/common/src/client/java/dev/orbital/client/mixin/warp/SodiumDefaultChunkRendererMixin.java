package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.orbital.client.warp.WarpRender;
import dev.orbital.client.warp.WarpSodium;
import dev.orbital.client.warp.WorldWarp;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium's terrain drawing, for the world warp: its pass is given the warp's numbers, its pipeline is the warp's while the warp is
 * on, and the faces of a section it leaves out for facing away (block-face culling, a cached draw list a section) are all drawn.
 * `@Pseudo`: with no Sodium these do not apply, and the game's own drawing (ChunkSectionsToRenderMixin) does the work.
 */
@Pseudo
@Mixin(value = DefaultChunkRenderer.class, remap = false)
public abstract class SodiumDefaultChunkRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void orbital$bind(ChunkRenderMatrices matrices, ChunkRenderListIterable renderLists, TerrainRenderPass renderPass, CameraTransform camera,
			FogParameters parameters, boolean indexedRenderingEnabled, RenderPass pass, GpuSampler terrainSampler, GpuBufferSlice uniformData,
			GpuBuffer sectionTimeInfo, @Nullable OitStage stage, CallbackInfo ci) {
		orbital$t0 = System.nanoTime();
		// (its solid layer, with no discard of its own: the Fold's lean variants are for it, WarpRender.lean)
		WarpRender.layer(!renderPass.isTranslucent() && !renderPass.supportsFragmentDiscard());
		WarpRender.bind(pass);
		// (for measuring, `mcctl spans on`: the card's time over each terrain layer, t0-t2, and over the copy's, c0-c1)
		if (!WarpRender.priming()) {
			dev.orbital.client.GpuSpans.begin(orbital$span(renderPass));
		}
	}

	@org.spongepowered.asm.mixin.Unique
	private static final String[] ORBITAL$SPANS = {"t0", "t1", "t2", "t3", "c0", "c1", "c2", "c3"};

	@org.spongepowered.asm.mixin.Unique
	private static String orbital$span(TerrainRenderPass renderPass) {
		int i = Math.min(3, Math.max(0, net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses.getPassIndex(renderPass)));
		return ORBITAL$SPANS[i + (WarpRender.inCopy() ? 4 : 0)];
	}

	/** For measuring (`mcctl spans on`): the render thread's time in Sodium's terrain draws, a frame (GpuSpans "sodium"). */
	@org.spongepowered.asm.mixin.Unique
	private static long orbital$t0;

	@Inject(method = "render", at = @At("RETURN"))
	private void orbital$done(ChunkRenderMatrices matrices, ChunkRenderListIterable renderLists, TerrainRenderPass renderPass, CameraTransform camera,
			FogParameters parameters, boolean indexedRenderingEnabled, RenderPass pass, GpuSampler terrainSampler, GpuBufferSlice uniformData,
			GpuBuffer sectionTimeInfo, @Nullable OitStage stage, CallbackInfo ci) {
		if (!WarpRender.priming()) {
			dev.orbital.client.GpuSpans.end(orbital$span(renderPass));
		}
		// (render.warp-on's copy: the opaque passes drawn once more, the warp given copy 1 by the bind at the head of the second
		// draw: the Earthquake's falling trees and slabs. WarpRender.wantsCopy says no inside the copy, so it is drawn once. Only
		// Sodium's regions the copy's circle touches are drawn again (WarpCull.copyTouches), as the fork draws only the sections
		// within its radius: every vertex of the copy away from its trees and slabs leaves the shader at once, sent to the eye)
		if (WarpRender.wantsCopy(renderPass.isTranslucent()) && !dev.orbital.client.warp.WarpCull.copyOff) {
			DefaultChunkRenderer self = (DefaultChunkRenderer) (Object) this;
			ChunkRenderListIterable near = translucent -> new java.util.Iterator<>() {
				private final java.util.Iterator<ChunkRenderList> all = renderLists.iterator(translucent);
				private ChunkRenderList next = advance();

				private ChunkRenderList advance() {
					while (all.hasNext()) {
						ChunkRenderList l = all.next();
						net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion r = l.getRegion();
						double x0 = r.getOriginX(), z0 = r.getOriginZ();
						if (dev.orbital.client.warp.WarpCull.copyTouches(x0, z0, x0 + 128.0, z0 + 128.0)) {
							return l;
						}
					}
					return null;
				}

				@Override
				public boolean hasNext() {
					return next != null;
				}

				@Override
				public ChunkRenderList next() {
					ChunkRenderList l = next;
					if (l == null) {
						throw new java.util.NoSuchElementException();
					}
					next = advance();
					return l;
				}
			};
			WarpRender.copyPass(() -> self.render(matrices, near, renderPass, camera, parameters, indexedRenderingEnabled, pass, terrainSampler,
					uniformData, sectionTimeInfo, stage));
		}
		// (the Orrery's saved copy of the land (job W2): its pieces of this layer, drawn with the game's own terrain pipeline, which the warp swaps for its
		// own, after Sodium's: Sodium draws a layer on its own and never reaches the game's `renderLayers`, where the copy is drawn without Sodium)
		if (stage == null && !WarpRender.priming() && dev.orbital.client.copy.CopyClient.active()) {
			int layer = net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses.getPassIndex(renderPass);
			if (layer >= 0 && layer < net.minecraft.client.renderer.chunk.ChunkSectionLayer.values().length) {
				dev.orbital.client.copy.CopyClient.drawStandalone(net.minecraft.client.renderer.chunk.ChunkSectionLayer.values()[layer], pass, terrainSampler, renderPass.getAtlas());
			}
		}
		WarpRender.done();
		// (a warp's pipeline for this layer, built and never drawn: drawn once now, into one pixel, so its first real draw does not stall)
		{
			DefaultChunkRenderer self = (DefaultChunkRenderer) (Object) this;
			WarpRender.primeAfter(pass, () -> self.render(matrices, renderLists, renderPass, camera, parameters, indexedRenderingEnabled, pass, terrainSampler,
					uniformData, sectionTimeInfo, stage));
		}
		dev.orbital.client.GpuSpans.cpuAdd("sodium-draw", System.nanoTime() - orbital$t0);
	}

	@ModifyArg(method = "render", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"),
			index = 0)
	private RenderPipeline orbital$pipeline(RenderPipeline pipeline) {
		return WarpRender.swap(pipeline);
	}

	/**
	 * While the warp is on, every face of a section is drawn: Sodium's block-face culling is switched off for its `prepare` and
	 * put back as it ends. (Not a @Redirect of the setting's read: Iris redirects that same read for its shadow pass, Mixin
	 * skips one of two redirects of one instruction, and Iris's is required: with Iris and Sodium the game crashed joining a
	 * world.) The cached lists of draws are made again when the warp turns on or off, since which faces they hold depends on it.
	 */
	@Inject(method = "prepare", at = @At("HEAD"))
	private void orbital$stale(ChunkRenderListIterable renderLists, CameraTransform cameraTransform, boolean indexedRenderingEnabled, CallbackInfo ci) {
		orbital$p0 = System.nanoTime();
		SodiumOptions.PerformanceSettings perf = net.caffeinemc.mods.sodium.client.SodiumClientMod.options().performance;
		if (orbital$culling != null) {
			perf.useBlockFaceCulling = orbital$culling; // (a prepare that threw left it off: the player's own setting back first)
			orbital$culling = null;
		}
		// (with a zone (WarpCull) the setting stays as the player has it: each section's faces are chosen in getVisibleFaces below)
		if (WorldWarp.active() && !dev.orbital.client.warp.WarpCull.zoned()) {
			orbital$culling = perf.useBlockFaceCulling;
			perf.useBlockFaceCulling = false;
		}
		if (WarpSodium.drawListsStale()) {
			for (boolean translucent : new boolean[] {false, true}) {
				for (java.util.Iterator<ChunkRenderList> it = renderLists.iterator(translucent); it.hasNext();) {
					it.next().getRegion().clearAllCachedBatches();
				}
			}
		}
	}

	@Inject(method = "prepare", at = @At("RETURN"))
	private void orbital$facesBack(ChunkRenderListIterable renderLists, CameraTransform cameraTransform, boolean indexedRenderingEnabled, CallbackInfo ci) {
		dev.orbital.client.GpuSpans.cpuAdd("sodium-prepare", System.nanoTime() - orbital$p0);
		if (orbital$culling != null) {
			net.caffeinemc.mods.sodium.client.SodiumClientMod.options().performance.useBlockFaceCulling = orbital$culling;
			orbital$culling = null;
		}
	}

	/**
	 * Under a warp with a zone (WarpCull): every face of a section the warp may move land in is drawn (its land can turn or rise to
	 * show any face), and a section it can't has the faces turned away from the camera left out, as with no warp.
	 */
	@Inject(method = "getVisibleFaces", at = @At("HEAD"), cancellable = true)
	private static void orbital$faces(int originX, int originY, int originZ, int chunkX, int chunkY, int chunkZ,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
		if (WorldWarp.active() && dev.orbital.client.warp.WarpCull.mayMove(chunkX << 4, chunkZ << 4, (chunkX << 4) + 16, (chunkZ << 4) + 16)) {
			cir.setReturnValue(net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing.ALL);
		}
	}

	/** The player's block-face culling setting while `prepare` runs with it off (null: not touched). */
	@org.spongepowered.asm.mixin.Unique
	private static Boolean orbital$culling;
	@org.spongepowered.asm.mixin.Unique
	private static long orbital$p0;
}
