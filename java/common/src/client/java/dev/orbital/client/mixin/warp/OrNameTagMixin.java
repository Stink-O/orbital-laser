package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.OrEntityWarp;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A name tag is a billboard: the game turns it by the camera's orientation inside the entity's pose. An entity the Orrery carries has the island's turn in
 * that pose already, so it is taken off the tag's turn and the tag still faces the camera (OrEntityWarp.billboard).
 */
@Mixin(SubmitNodeCollection.class)
public abstract class OrNameTagMixin {
	@ModifyArg(method = "submitNameTag", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lorg/joml/Quaternionfc;)V"), index = 0)
	private Quaternionfc orbital$billboard(Quaternionfc orientation) {
		return OrEntityWarp.billboard(orientation);
	}
}
