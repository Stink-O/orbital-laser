package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.IrisWarp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where Iris looks up the shader pack's program for a draw: the terrain's with the world warp in it while the warp is on (IrisWarp). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.ShaderMap", remap = false)
public abstract class IrisShaderMapMixin {
	@Inject(method = "getShader", at = @At("RETURN"), cancellable = true, remap = false)
	private void orbital$warped(@Coerce Object key, CallbackInfoReturnable<Object> cir) {
		Object own = cir.getReturnValue();
		Object p = IrisWarp.program(this, key, own);
		if (p != own) {
			cir.setReturnValue(p);
		}
	}
}
