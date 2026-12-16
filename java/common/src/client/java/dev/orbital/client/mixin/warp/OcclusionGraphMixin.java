package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.WarpGame;
import dev.orbital.client.warp.WorldWarp;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The game's frustum culling of sections under the world warp is WarpGame.cubeInFrustum's (mixin/warp/OctreeBranchMixin, OctreeLeafMixin:
 * as Sodium's under it); here only a recull when the warp's bound changes. And
 * a section the world has emptied while the terrain hold is on it is not told to the graph as empty till the hold lets go (the
 * graph draws no empty section, whatever mesh the hold keeps for it: WarpGame.emptied).
 */
@Mixin(SectionOcclusionGraph.class)
public abstract class OcclusionGraphMixin {
	@org.spongepowered.asm.mixin.Shadow
	@org.spongepowered.asm.mixin.Final
	private java.util.concurrent.atomic.AtomicBoolean needsFrustumUpdate;

	/** (FoldCull's bound changed while the camera stood still: the sections are frustum-culled again, WarpGame.cubeInFrustum) */
	@org.spongepowered.asm.mixin.injection.Inject(method = "consumeFrustumUpdate", at = @At("HEAD"))
	private void orbital$recull(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
		if (WarpGame.takeRecull()) {
			needsFrustumUpdate.set(true);
		}
	}

	@ModifyVariable(method = "updateEmptySections", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private it.unimi.dsi.fastutil.longs.LongOpenHashSet orbital$heldEmpty(it.unimi.dsi.fastutil.longs.LongOpenHashSet added) {
		return WarpGame.emptied(added);
	}

	@ModifyVariable(method = "updateEmptySections", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private it.unimi.dsi.fastutil.longs.LongOpenHashSet orbital$heldFilled(it.unimi.dsi.fastutil.longs.LongOpenHashSet removed) {
		WarpGame.filled(removed);
		return removed;
	}
}
