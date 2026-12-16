package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * MEASURING ONLY (`mcctl pbdump DIR NN`): the next strike draw's inputs written as tools/passbench reads them, so a pass can be timed
 * and compared offscreen on what the game really drew (the preview's synthetic scene leaves out what the world has: its water, its
 * far land, the view from hundreds of blocks off). DIR/NN.color (RGBA8, rows from the top), NN.depth (the pass's depth as handed to
 * it, f32, rows from the top), NN.frame (the Frame block's bytes, std140), NN.words (the strike's table) and NN.size. The pictures are
 * copied back from the card a frame or so later; `pbdump` answers at once.
 */
public final class PassDump {
	private PassDump() {}

	private static volatile Path dir;
	private static volatile String nn;
	/** The Frame block's size (StrikeFrame.write writes it in this order: four matrices, eight vec4s, mod_params, camera_rest, two matrices, one vec4). */
	static final int FRAME_BYTES = 592;

	/** Asks for the next strike draw's inputs. */
	public static String request(String arg) {
		String[] a = arg.trim().split("\\s+");
		if (a.length != 2) {
			return "error pbdump DIR NN";
		}
		dir = Path.of(a[0]);
		nn = a[1];
		return "ok";
	}

	static boolean wanted() {
		return dir != null;
	}

	/** Called by StrikeFrame.write with the frame's inputs (its block's bytes, the table, the scene copy and the depth it binds). */
	static void take(byte[] frame, int[] words, GpuTexture color, GpuTexture depth, org.joml.Vector3f eye) {
		Path d = dir;
		String n = nn;
		dir = null;
		if (d == null) {
			return;
		}
		try {
			Files.createDirectories(d);
			int w = color.getWidth(0), h = color.getHeight(0);
			Files.writeString(d.resolve(n + ".size"), w + " " + h + "\n");
			Files.write(d.resolve(n + ".frame"), frame);
			// (the walking bob's shift of the eye, world space, StrikeFrame: what camera_rest of this frame holds of it, if it was told, and
			// the eyefix switch: `x y z fixed`, so a frame can be drawn as it was before the fix too: tools/sweep/ts-wet-pb.sh)
			Files.writeString(d.resolve(n + ".eye"), String.format(java.util.Locale.ROOT, "%.6f %.6f %.6f %d\n", StrikeDepth.eyeWorldNow.x, StrikeDepth.eyeWorldNow.y,
					StrikeDepth.eyeWorldNow.z, eye != null ? 1 : 0));
			ByteBuffer wb = ByteBuffer.allocate((words == null ? 0 : words.length) * 4).order(ByteOrder.LITTLE_ENDIAN);
			if (words != null) {
				for (int x : words) {
					wb.putInt(x);
				}
			}
			Files.write(d.resolve(n + ".words"), wb.array());
			back(color, d.resolve(n + ".color"));
			back(depth, d.resolve(n + ".depth"));
			dev.orbital.OrbitalMod.LOGGER.info("pbdump " + d.resolve(n) + " " + w + "x" + h + ", " + (words == null ? 0 : words.length) + " words, depth " + depth.getFormat());
		} catch (IOException e) {
			dev.orbital.OrbitalMod.LOGGER.info("pbdump failed: " + e);
		}
	}

	/** A texture copied back from the card, its rows written top first (a GL texture holds them bottom first). */
	private static void back(GpuTexture tex, Path out) {
		int w = tex.getWidth(0), h = tex.getHeight(0), bs = tex.getFormat().blockSize();
		GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "orbital pbdump", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) w * h * bs);
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(tex, buf, 0L, () -> {
			try (GpuBufferSlice.MappedView read = buf.map(true, false)) {
				ByteBuffer src = read.data();
				byte[] all = new byte[w * h * bs];
				int row = w * bs;
				for (int y = 0; y < h; y++) {
					src.get((h - 1 - y) * row, all, y * row, row);
				}
				Files.write(out, all);
			} catch (Exception e) {
				dev.orbital.OrbitalMod.LOGGER.info("pbdump failed: " + e);
			} finally {
				buf.close();
			}
		}, 0);
	}
}
