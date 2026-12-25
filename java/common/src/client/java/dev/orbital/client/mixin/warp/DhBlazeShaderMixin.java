package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.orbital.client.warp.DhBlazeWarp;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game's shader source: the world warp's shaders for Distant Horizons' Blaze renderer (`orbitallaser:dhwarp/...`, which its warp
 * pipelines name) are its terrain shader with the warp joined (DhBlazeWarp.shaderSource). Every other shader is asked of the game as
 * before (and WarpRender's own, `orbitallaser:warp/...`, of ShaderConfigsMixin).
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$Configs")
public abstract class DhBlazeShaderMixin {
	@Inject(method = "getShader", at = @At("HEAD"), cancellable = true)
	private void orbital$dhBlazeShader(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		// (the name tested here, not in DhBlazeWarp: that class needs Distant Horizons' API, and this is asked of every shader, with it or not)
		if (dev.orbital.OrbitalMod.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith("dhwarp/")) {
			cir.setReturnValue(DhBlazeWarp.shaderSource(id, type, (ShaderSource) (Object) this));
		}
	}

	/** Distant Horizons' own boxes (its clouds are of them): given how much of them shows (StrikeClouds.shader). */
	@Inject(method = "getShader", at = @At("RETURN"), cancellable = true)
	private void orbital$dhClouds(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		if (id.getNamespace().startsWith("distanthorizons") && id.getPath().contains("generic/blaze/") && cir.getReturnValue() != null) {
			cir.setReturnValue(dev.orbital.client.StrikeClouds.shader(cir.getReturnValue()));
		}
	}
}
