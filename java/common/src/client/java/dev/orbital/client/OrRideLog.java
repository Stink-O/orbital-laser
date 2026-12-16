package dev.orbital.client;

import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrQuat;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * TEST ONLY (off unless a system property asks): a line a frame of the rider's view, for measuring that the picture follows the
 * island without a jump and that the camera is never in the rock ({@link OrClient}'s {@code rideFrame}).
 *
 * <p>{@code -Dorbital.orrery.ridelog=FILE}: one CSV line a frame while the view is moved: the strike's clock {@code t}, the frame's
 * clock {@code at}, the island, the player's feet {@code fx fy fz} (lerped to the frame), the eye height, the offset {@code ox oy oz},
 * the camera as drawn {@code cx cy cz} (feet, eye, offset), the camera in the island's own space {@code lx ly lz} (the feet, plus the eye
 * as the island's turn gives it: the offset keeps the camera still against the island but for its tilt, which turns the eye's height
 * about the feet), whether the block there is solid in the land as it is (before the land is laid, at about 35 s, that is the land the
 * island is made of) {@code solid}, how far over that column's top the camera is {@code above}, then the wall clock and partial tick, the
 * camera's turn {@code turn} (degrees, the island's: {@code OrRide.turn}), the player's own heading {@code yaw} and the camera's as drawn
 * {@code cyaw} (their sum).
 * {@code tools/sweep/orrery-ride-log.py FILE} reads it. Render thread only.
 */
public final class OrRideLog {
	private OrRideLog() {}

	static final String LOG = System.getProperty("orbital.orrery.ridelog");
	/** Whether the ride is logged. */
	public static final boolean ON = LOG != null && !LOG.isBlank();

	private static PrintWriter out;
	private static long frames;
	/** The wall clock of the first line (nanoTime): each line says how many milliseconds on it was written, for the frame-to-frame jerk against real time. */
	private static long wall0;

	static void flush() {
		if (out != null) {
			out.flush();
		}
	}

	static void frame(OrGeo g, int island, float t, float at, double[] feet, float eye, double[] off, float turn, float yaw) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		try {
			if (out == null) {
				out = new PrintWriter(Files.newBufferedWriter(Path.of(LOG)));
				out.println("frame,t,at,island,fx,fy,fz,eye,ox,oy,oz,cx,cy,cz,lx,ly,lz,solid,above,wall_ms,partial,turn,yaw,cyaw");
			}
			float[] rel = g.rel(feet);
			float lx = rel[0], ly = rel[1] + eye, lz = rel[2];
			if (island >= 0) {
				float[] q = g.pose(island, at).q();
				float[] e = OrQuat.rot(OrQuat.conj(q), new float[] {0.0f, eye, 0.0f});
				lx = rel[0] + e[0];
				ly = rel[1] + e[1];
				lz = rel[2] + e[2];
			}
			int[] o = g.origin;
			double wx = lx + o[0] + 0.5, wy = ly + o[1], wz = lz + o[2] + 0.5;
			BlockPos bp = BlockPos.containing(wx, wy, wz);
			boolean solid = mc.level.getBlockState(bp).isSolidRender();
			int top = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
			frames++;
			if (frames == 1) {
				wall0 = System.nanoTime();
			}
			out.println(String.format(Locale.ROOT, "%d,%.4f,%.4f,%d,%.4f,%.4f,%.4f,%.3f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%.3f,%.3f,%.4f,%.4f,%.4f,%.4f", frames, t, at, island, feet[0],
					feet[1], feet[2], eye, off[0], off[1], off[2], feet[0] + off[0], feet[1] + eye + off[1], feet[2] + off[2], wx, wy, wz, solid ? 1 : 0, wy - top,
					(System.nanoTime() - wall0) / 1e6, mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), turn, yaw, yaw + turn));
			if (frames % 30 == 0) {
				out.flush();
			}
		} catch (IOException | RuntimeException e) {
			dev.orbital.OrbitalMod.LOGGER.warn("orrery: the ride's log: {}", e.toString());
		}
	}
}
