package dev.orbital.client.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The shader source the game's pipeline cache compiles from (ShaderWarmup builds with the same). */
@Mixin(PipelineCache.class)
public interface PipelineCacheAccessor {
	@Accessor("shaderSource")
	ShaderSource orbital$shaderSource();

	/** The compiled pipelines (ShaderWarmup.release takes a laser's out and closes them, LaserResidency). */
	@Accessor("cache")
	java.util.Map<com.mojang.renderpearl.api.pipeline.RenderPipeline, com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline> orbital$cache();
}
