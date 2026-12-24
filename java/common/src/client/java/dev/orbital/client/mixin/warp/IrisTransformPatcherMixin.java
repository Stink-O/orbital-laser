package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.IrisWarp;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris' patching of a shader pack's terrain program for Sodium: the world warp joined to its text, only while IrisWarp asks for such a program. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher", remap = false)
public abstract class IrisTransformPatcherMixin {
	@Inject(method = "patchSodium", at = @At("RETURN"), cancellable = true, remap = false)
	private static void orbital$join(CallbackInfoReturnable<Map<?, String>> cir) {
		if (IrisWarp.making()) {
			cir.setReturnValue(IrisWarp.joined(cir.getReturnValue()));
		}
	}
}
