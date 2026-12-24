package dev.orbital.client.mixin.warp;

import com.seibel.distanthorizons.common.render.blaze.wrappers.uniform.BlazeLodUniformBufferWrapper;
import com.seibel.distanthorizons.common.render.blaze.wrappers.uniform.BlazeUniformBufferWrapper;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Distant Horizons' Blaze renderer's block for each buffer of its land (its corner, a vec3, uploaded once a buffer): written as a vec4
 * whose w is the buffer's width in blocks, in the padding std140 leaves after the vec3 (the same 16 bytes). Its own shader reads the
 * corner only; the world warp's (DhBlazeShaders, `orbBufW`) caps the seal by the buffer's cells with it, as DhWarp.sealCap does for its
 * OpenGL renderer. One element, not a vec3 and a float: its wrapper starts a new builder at the start of its buffer whenever an upload
 * has more elements than the last (a float put after the corner overwrote it, and its land was drawn far off). Once a buffer.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.blaze.wrappers.uniform.BlazeLodUniformBufferWrapper", remap = false)
public abstract class DhBlazeUniformMixin {
	@Redirect(method = "tryUpload", at = @At(value = "INVOKE",
			target = "Lcom/seibel/distanthorizons/common/render/blaze/wrappers/uniform/BlazeLodUniformBufferWrapper;putVec3f(FFF)Lcom/seibel/distanthorizons/common/render/blaze/wrappers/uniform/BlazeUniformBufferWrapper;"))
	private BlazeUniformBufferWrapper orbital$cornerAndWidth(BlazeLodUniformBufferWrapper self, float x, float y, float z, @Coerce Object container) {
		return self.putVec4f(x, y, z, orbital$width(container));
	}

	/** From 3.4 the corner is an ivec3: the same one element of 16 bytes, its whole numbers' bits handed over as floats (copied, never reckoned with). */
	@Redirect(method = "tryUpload", at = @At(value = "INVOKE",
			target = "Lcom/seibel/distanthorizons/common/render/blaze/wrappers/uniform/BlazeLodUniformBufferWrapper;putVec3i(III)Lcom/seibel/distanthorizons/common/render/blaze/wrappers/uniform/BlazeUniformBufferWrapper;"))
	private BlazeUniformBufferWrapper orbital$wholeCornerAndWidth(BlazeLodUniformBufferWrapper self, int x, int y, int z, @Coerce Object container) {
		return self.putVec4f(Float.intBitsToFloat(x), Float.intBitsToFloat(y), Float.intBitsToFloat(z), orbital$width(container));
	}

	@Unique
	private static float orbital$width(Object container) {
		try {
			return container instanceof LodBufferContainer c ? DhSectionPos.getBlockWidth(c.pos) : 0f;
		} catch (Throwable t) {
			return 0f; // (another Distant Horizons: the warp's seal goes uncapped)
		}
	}
}
