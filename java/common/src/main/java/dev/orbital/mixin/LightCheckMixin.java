package dev.orbital.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A strike command's light checks held to go to the light thread as one task a chunk (world/edit/CmdLight): the same checks, far
 * fewer of the light engine's batches, each of which copies its whole section maps.
 */
@Mixin(ThreadedLevelLightEngine.class)
abstract class LightCheckMixin {
	@Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true, require = 0)
	private void orbital$hold(BlockPos pos, CallbackInfo ci) {
		if (dev.orbital.world.edit.CmdLight.hold((ThreadedLevelLightEngine) (Object) this, pos)) {
			ci.cancel();
		}
	}
}
