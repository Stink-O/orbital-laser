package dev.orbital.mixin;

import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An entity's move asks for the entities in its way through world/Collidable: the same answer, without walking every entity near it. */
@Mixin(Entity.class)
abstract class EntityCollideMixin {
	@Redirect(method = "collide", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private List<VoxelShape> orbital$collisions(Level level, Entity self, AABB box) {
		return dev.orbital.world.Collidable.collisions(level, self, box);
	}
}
