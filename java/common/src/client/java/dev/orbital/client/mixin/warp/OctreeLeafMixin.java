package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.WarpGame;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The game's octree's frustum test under the world warp: WarpGame's, as Sodium's (SodiumViewportMixin); unchanged with no warp. Another mod's @Redirect of it wins. */
@Mixin(targets = "net.minecraft.client.renderer.Octree$Leaf", priority = 900)
public abstract class OctreeLeafMixin {
	@Redirect(method = "visitNodes", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean orbital$visible(Frustum f, net.minecraft.world.phys.AABB a) {
		return WarpGame.isVisible(f, a);
	}
}
