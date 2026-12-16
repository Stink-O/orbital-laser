package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.WorldWarp;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sodium's occlusion culling (its cave culling) is left out while the world warp is on. */
@Pseudo
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererMixin {
	/** setupTerrain's first boolean: `useOcclusionCulling`. */
	@ModifyVariable(method = "setupTerrain", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private boolean orbital$noOcclusion(boolean useOcclusionCulling) {
		orbital$t0 = System.nanoTime();
		return useOcclusionCulling && !WorldWarp.active();
	}

	/** For measuring (`mcctl spans on`): the render thread's time in Sodium's setupTerrain (its graph walk and uploads), a frame. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "setupTerrain", at = @At("RETURN"))
	private void orbital$setupDone(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.orbital.client.GpuSpans.cpuAdd("sodium-setup", System.nanoTime() - orbital$t0);
	}

	@org.spongepowered.asm.mixin.Unique
	private static long orbital$t0;
}
