package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.WarpGame;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The game's octree's frustum test under the world warp: WarpGame's, as Sodium's (SodiumViewportMixin); unchanged with no warp. Another mod's @Redirect of it wins. */
@Mixin(targets = "net.minecraft.client.renderer.Octree$Branch", priority = 900)
public abstract class OctreeBranchMixin {
	@Redirect(method = "visitNodes", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;cubeInFrustum(Lnet/minecraft/world/level/levelgen/structure/BoundingBox;)I"))
	private int orbital$cube(Frustum f, net.minecraft.world.level.levelgen.structure.BoundingBox b) {
		return WarpGame.cubeInFrustum(f, b);
	}
}
