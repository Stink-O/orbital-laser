package dev.orbital.client.mixin.warp;

import dev.orbital.client.StrikeClouds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Distant Horizons' OpenGL renderer's shaders for its boxes, given how much of its clouds shows ({@link StrikeClouds#shader}); its Blaze renderer's are given it by DhBlazeShaderMixin. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShader", remap = false)
public abstract class DhCloudShaderMixin {
	@Inject(method = "loadFile", at = @At("RETURN"), cancellable = true, require = 0)
	private static void orbital$thinned(String path, boolean absolute, CallbackInfoReturnable<String> ci) {
		if (path != null && path.contains("shaders/generic/gl/") && ci.getReturnValue() != null) {
			ci.setReturnValue(StrikeClouds.shader(ci.getReturnValue()));
		}
	}
}
