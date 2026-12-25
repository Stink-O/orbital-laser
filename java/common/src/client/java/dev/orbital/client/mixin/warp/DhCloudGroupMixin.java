package dev.orbital.client.mixin.warp;

import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBoxGroupShading;
import dev.orbital.client.StrikeClouds;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How much of Distant Horizons' clouds shows, put in their shading before each is drawn ({@link StrikeClouds#west}); its other boxes are left alone. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.renderer.RenderableBoxGroup", remap = false)
public abstract class DhCloudGroupMixin {
	@Shadow
	@Final
	public String resourceLocationPath;
	@Shadow
	public DhApiRenderableBoxGroupShading shading;

	@Inject(method = "preRender", at = @At("HEAD"), require = 0)
	private void orbital$thinned(CallbackInfo ci) {
		if (shading != null && "Clouds".equalsIgnoreCase(resourceLocationPath)) {
			shading.west = StrikeClouds.west(shading.west);
		}
	}
}
