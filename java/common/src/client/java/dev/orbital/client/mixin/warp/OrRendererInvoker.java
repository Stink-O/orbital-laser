package dev.orbital.client.mixin.warp;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** An entity renderer's own culling rules, for the Orrery's carried entities (OrEntityWarp.cull): the box it is culled by, and whether culling applies to it. */
@Mixin(EntityRenderer.class)
public interface OrRendererInvoker {
	@Invoker("getBoundingBoxForCulling")
	AABB orbital$boxForCulling(Entity entity, float partialTicks);

	@Invoker("affectedByCulling")
	boolean orbital$affectedByCulling(Entity entity);
}
