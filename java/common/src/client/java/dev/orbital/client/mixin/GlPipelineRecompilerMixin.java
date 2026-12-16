package dev.orbital.client.mixin;

import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import dev.orbital.client.ShaderWarmup;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ShaderWarmup's two hooks in the game's OpenGL pipeline building: the driver's GLSL of a pipeline it builds, caught as the
 * builder's thread makes it, and the program it had the driver compile in the background, taken in place of compiling there
 * and then on the render thread. Every other pipeline goes on as the game builds it.
 */
@Mixin(GlPipelineRecompiler.class)
public abstract class GlPipelineRecompilerMixin {
	@Inject(method = "decompileShaders", at = @At("RETURN"))
	private void orbital$translated(BackendRenderPipeline.CreateInfo info,
			CallbackInfoReturnable<Map<BackendRenderPipeline.CreateInfo.Shader, String>> cir) {
		ShaderWarmup.translated(info, cir.getReturnValue());
	}

	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
	private void orbital$compiled(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> src,
			CallbackInfoReturnable<GlProgram> cir) {
		GlProgram p = ShaderWarmup.take(info);
		if (p != null) {
			cir.setReturnValue(p);
		}
	}
}
