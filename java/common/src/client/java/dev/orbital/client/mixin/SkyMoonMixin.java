package dev.orbital.client.mixin;

import dev.orbital.client.NlClient;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The game's own moon faded out while the Naughty List's hangs in the sky (NlClient.gameMoon), so there are never two. */
@Mixin(SkyRenderer.class)
public abstract class SkyMoonMixin {
	@ModifyVariable(method = "renderMoon", at = @At("HEAD"), argsOnly = true, require = 0)
	private float orbital$oneMoon(float bright) {
		return bright * NlClient.gameMoon();
	}
}
