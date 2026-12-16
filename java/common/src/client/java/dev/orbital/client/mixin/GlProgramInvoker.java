package dev.orbital.client.mixin;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** GlProgram's private constructor, for a program ShaderWarmup had the driver compile in the background. */
@Mixin(GlProgram.class)
public interface GlProgramInvoker {
	@Invoker("<init>")
	static GlProgram orbital$create(int programId, String debugLabel) {
		throw new AssertionError();
	}
}
