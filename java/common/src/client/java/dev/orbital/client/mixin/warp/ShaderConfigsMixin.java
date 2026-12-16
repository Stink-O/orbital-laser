package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.orbital.client.warp.WarpRender;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game's shader source: the warp's own shaders (`orbitallaser:warp/...`, which the warp's pipelines name) are the terrain's, from
 * the source itself, with the warp joined to them (WarpRender.shaderSource). Every other shader is asked of the game as before.
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$Configs")
public abstract class ShaderConfigsMixin {
	@Inject(method = "getShader", at = @At("HEAD"), cancellable = true)
	private void orbital$warpShader(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		if (WarpRender.isWarpShader(id)) {
			cir.setReturnValue(WarpRender.shaderSource(id, type, (ShaderSource) (Object) this));
		}
	}
}
