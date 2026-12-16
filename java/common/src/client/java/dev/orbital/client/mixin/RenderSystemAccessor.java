package dev.orbital.client.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game's fallback pipeline cache (where a mod's pipelines live once compiled): ShaderWarmup puts its finished ones there. */
@Mixin(RenderSystem.class)
public interface RenderSystemAccessor {
	@Accessor("fallbackPipelineCache")
	static PipelineCache orbital$fallbackCache() {
		throw new AssertionError();
	}

	/** The cache the resource loader made (it has every resource pack's shaders, a mod's included); a new one each reload. */
	@Accessor("currentPipelineCache")
	static PipelineCache orbital$currentCache() {
		throw new AssertionError();
	}
}
