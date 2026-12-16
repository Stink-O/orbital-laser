package dev.orbital.test.mixin.client;

import dev.orbital.test.ItemShots;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * TEST ONLY. The game leaves the local player out of the picture while the camera is another entity; ItemShots' cameras beside
 * the player (as another player would see them) need them in it. The fourth camera-entity check in extractVisibleEntities is
 * that one (`entity instanceof LocalPlayer && camera.entity() != entity`).
 */
@Mixin(LevelExtractor.class)
public abstract class ShowSelfMixin {
	@Redirect(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;", ordinal = 3))
	private Entity orbital$showSelf(Camera camera) {
		return ItemShots.showSelf ? Minecraft.getInstance().player : camera.entity();
	}
}
