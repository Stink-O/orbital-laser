package dev.orbital.client.mixin.warp;

import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The lock a section's mesh is released under (the hold frees meshes the compile threads' way). */
@Mixin(SectionRenderDispatcher.class)
public interface SectionRenderDispatcherAccessor {
	@Accessor("copyLock")
	ReentrantLock orbital$copyLock();
}
