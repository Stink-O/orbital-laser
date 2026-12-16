package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.OrCarried;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** An entity's render state remembers which island of the Orrery carries it this frame (stored as the island plus one: 0, the default, is none). */
@Mixin(EntityRenderState.class)
public abstract class OrEntityStateMixin implements OrCarried {
	@Unique
	private int orbital$orreryIsland;

	@Override
	public int orbital$island() {
		return orbital$orreryIsland - 1;
	}

	@Override
	public void orbital$island(int island) {
		orbital$orreryIsland = island + 1;
	}
}
