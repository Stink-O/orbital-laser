package dev.orbital.test.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.client.StrikeShader;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import org.joml.Matrix4f;

/**
 * TEST ONLY. The depth the strike passes read, as a picture: each pixel's distance from the eye along the view (from the pass's
 * own projection, 26.3's reversed depth: d = m32 / (depth + m22)) on a log scale, white near (1 block) to black far (10,000);
 * sky (depth 0) pure blue. What a pass treats as in front of it is what this shows.
 */
public final class DepthShot {
	private DepthShot() {}

	/**
	 * OpenGL: reading a depth texture back leaves "no color buffer" in GL's error flag when the copy runs, which the next
	 * screenshot's copy then takes for its own failure; ClientStrikeTest clears it (render thread) before each screenshot. Not on
	 * Vulkan, where there is no GL context to ask.
	 */
	public static void clearGlErrors() {
		try {
			org.lwjgl.opengl.GL.getCapabilities();
			for (int i = 0; i < 64 && org.lwjgl.opengl.GL11.glGetError() != 0; i++) {
				// (drained)
			}
		} catch (IllegalStateException noGl) {
			// (no GL context: another backend)
		}
	}

	/** Asks for the next frame's pass depth; the future completes with a summary once the PNG is written (or a failure). */
	public static CompletableFuture<String> request(Path png) {
		CompletableFuture<String> done = new CompletableFuture<>();
		StrikeShader.depthTap = (view, proj) -> {
			try {
				GpuTexture tex = view.texture();
				int w = tex.getWidth(0), h = tex.getHeight(0), bs = tex.getFormat().blockSize();
				GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "orbital test depth", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) w * h * bs);
				float m22 = proj.m22(), m32 = proj.m32();
				RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(tex, buf, 0L, () -> {
					int sky = 0;
					try (GpuBufferSlice.MappedView read = buf.map(true, false); NativeImage img = new NativeImage(w, h, false)) {
						for (int y = 0; y < h; y++) {
							for (int x = 0; x < w; x++) {
								float d = read.data().getFloat((x + y * w) * bs);
								int abgr;
								if (d <= 0f) {
									sky++;
									abgr = 0xFFFF4000; // (blue: sky)
								} else {
									double dist = m32 / (d + m22);
									double k = 1.0 - Math.log10(Math.max(1.0, Math.min(1e4, dist))) / 4.0;
									int g = (int) Math.round(255 * Math.max(0, Math.min(1, k)));
									abgr = 0xFF000000 | (g << 16) | (g << 8) | g;
								}
								img.setPixelABGR(x, h - y - 1, abgr);
							}
						}
						img.writeToFile(png);
						done.complete(png + " (" + w + "x" + h + ", " + tex.getFormat() + ", sky " + (100L * sky / ((long) w * h)) + "%)");
					} catch (Exception e) {
						done.complete("failed: " + e);
					} finally {
						buf.close();
					}
				}, 0);
			} catch (Throwable t) {
				done.complete("failed: " + t);
			}
		};
		return done;
	}
}
