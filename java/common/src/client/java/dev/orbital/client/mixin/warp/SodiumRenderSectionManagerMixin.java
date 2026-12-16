package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.SodiumHold;
import java.util.ArrayList;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The terrain hold on Sodium's sections: the finished meshes it is about to upload this frame (`processChunkBuilds`) lose those the
 * hold keeps back, and gain those it no longer does (SodiumHold.filter). Sodium ignores an output older than the one it has, so a
 * mesh that waited while the section was built again is passed over.
 */
@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class SodiumRenderSectionManagerMixin {
	@ModifyVariable(method = "processChunkBuilds", at = @At("STORE"), ordinal = 0)
	private ArrayList<BuilderTaskOutput> orbital$hold(ArrayList<BuilderTaskOutput> results) {
		try {
			var builder = ((RenderSectionManager) (Object) this).getBuilder();
			SodiumHold.builder(builder.getScheduledJobCount(), builder.getBusyThreadCount());
		} catch (Throwable t) {
			// (a Sodium without them: the numbers stay what they were)
		}
		return SodiumHold.filter(results);
	}

	/**
	 * (Fold round 2, `after`) How far Sodium looks for sections to draw this frame, across the ground and up and down (its culler's
	 * cylinder): FoldNative's grid fills what lies past it (flying high over the land, the land under the player).
	 */
	@Inject(method = "getSearchDistanceForCullType", at = @At("RETURN"), require = 0)
	private void orbital$reach(net.caffeinemc.mods.sodium.client.render.chunk.occlusion.CullType type,
			net.caffeinemc.mods.sodium.client.util.FogParameters fog, CallbackInfoReturnable<Float> cir) {
		dev.orbital.client.warp.FoldNative.sodiumReach = cir.getReturnValueF();
	}
}
