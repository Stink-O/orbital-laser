package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.IrisWarp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Iris 1.12 and later: every program says which of the pack's targets it draws to as it is made, and none may once the pack is loaded.
 * A warped terrain program is made later, under the name and with the targets of the pack's own, which are known by that name: it need
 * not say it again.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.targets.WorldRenderTargets", remap = false)
public abstract class IrisWorldTargetsMixin {
	@Inject(method = "register", at = @At("HEAD"), cancellable = true, remap = false)
	private void orbital$known(CallbackInfo ci) {
		if (IrisWarp.making()) {
			ci.cancel();
		}
	}
}
