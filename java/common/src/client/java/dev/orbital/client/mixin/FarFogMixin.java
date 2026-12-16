package dev.orbital.client.mixin;

import dev.orbital.client.farland.FarLand;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The far land's fog (client/farland): while it shows, the game's render-distance fog is pushed out to near the far land's reach and
 * its atmospheric haze stretched to a light one (by how far it has faded in: FarLand.fog), so neither the real chunks nor a strike's
 * land and effects past them sit in a wall of fog, as with Distant Horizons. Nothing changes while it is not shown, nor in a fluid,
 * blind or in the dark.
 */
// (priority under the default 1000: applied before Sodium's own mixin at the same RETURN, so this runs first and Sodium's copy of
// the fog numbers for its terrain, FogParameters, is taken after the change)
@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FarFogMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void orbital$farFog(Camera camera, int renderDistance, DeltaTracker tracker, float darkness, ClientLevel level,
			CallbackInfoReturnable<FogData> cir) {
		FarLand.fog(cir.getReturnValue(), camera);
	}
}
