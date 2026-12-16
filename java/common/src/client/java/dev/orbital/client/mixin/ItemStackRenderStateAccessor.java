package dev.orbital.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An item's layers as they are added, so the Orbital Override's parts can each be given their own transform (OverrideModel). */
@Mixin(ItemStackRenderState.class)
public interface ItemStackRenderStateAccessor {
	@Accessor("layers")
	ItemStackRenderState.LayerRenderState[] orbital$layers();

	@Accessor("activeLayerCount")
	int orbital$activeLayerCount();
}
