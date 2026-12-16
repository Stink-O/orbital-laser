package dev.orbital.client.mixin;

import dev.orbital.client.item.OverrideAnim;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a holder's line into the sky shows, they are drawn even when only the sky over them is in view (OverrideBeamMixin). */
@Mixin(EntityRenderer.class)
public abstract class OverrideCullMixin {
	@Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z", at = @At("HEAD"), cancellable = true)
	private void orbital$overrideBeam(Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof Player && OverrideAnim.beamActive(entity.getId()) && entity.shouldRender(camX, camY, camZ)) {
			cir.setReturnValue(true);
		}
	}
}
