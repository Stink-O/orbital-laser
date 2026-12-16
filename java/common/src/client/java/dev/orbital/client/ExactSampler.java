package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import java.util.OptionalDouble;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL33C;

/**
 * A sampler that reads each texel as it is, for the textures the passes read with texelFetch: the strike's data table (R32_UINT),
 * the warp's sprite table (RG32_UINT) and the block sprite rects.
 *
 * The game's FilterMode.NEAREST sampler sets the GL min filter to GL_NEAREST_MIPMAP_LINEAR (GlSampler). The GL spec calls an
 * integer texture incomplete under any min filter but NEAREST and NEAREST_MIPMAP_NEAREST, and an incomplete texture reads 0. NVIDIA's
 * driver reads the texel anyway; a strict one doesn't: Apple's (0.6.0-test2 on an M3: every laser that reads its table drew wrong or
 * nothing, the Crystal Bloom's growing pieces, the Six Stars, Sky Breaks, Payload, Rod, Sinkhole, Unloading...) and Mesa's
 * (tools/maccheck/intfetch.c reads 0 through the game's sampler, the texel through this one). So this one is the game's
 * FilterMode.NEAREST sampler with GL_NEAREST as its min filter. texelFetch takes no filter and these textures have one level, so
 * where the driver read them before (NVIDIA) it reads the same.
 */
public final class ExactSampler {
	private ExactSampler() {}

	private static GpuSampler sampler;
	private static GpuDevice made;

	/** Clamped to the edge, nearest, no mipmaps between levels. Render thread. */
	public static GpuSampler get() {
		GpuDevice d = RenderSystem.getDevice();
		GpuSampler s = sampler;
		if (s != null && !s.isClosed() && made == d) {
			return s;
		}
		s = d.createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, 1, OptionalDouble.empty());
		if (s instanceof GlSampler gl) {
			GL33C.glSamplerParameteri(gl.getId(), GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		}
		sampler = s;
		made = d;
		return s;
	}
}
