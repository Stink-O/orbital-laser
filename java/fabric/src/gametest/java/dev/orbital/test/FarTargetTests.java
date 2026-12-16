package dev.orbital.test;

import dev.orbital.FarTarget;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the designator picks (`FarTarget.pick`), looked at from a spot on natural land far from anything loaded: from the ground,
 * from a hill's height and from high up, every way round and at every angle down, near land (loaded) and far (not), and up into the
 * sky (nothing). Each pick's point and block, and how many chunks the server holds after it, a line each, to
 * `-Dorbital.test.fartarget=FILE` (passed as -Pgamejvm="-Dorbital.test.fartarget=FILE"); without it the test passes at once. Two runs'
 * files (before and after a change to the pick) must be the same, or differ only where the change means them to. The file's last line
 * (and the log's `[orbital-test] far target:` line) adds them up: picks, misses, the time they took and the chunks they loaded.
 * `-Dorbital.fartarget=clip` is the pick before 2026-12-04 (vanilla's clip over the whole line), to compare with. The land's
 * generator answers `getBaseHeight` with the test land's own ground (FlatLevelSourceMixin), as a noise generator would.
 * <pre>
 * ./gradlew runGameTest -Pgametest=orbital-test:far_target_tests_picks -Pgamejvm="-Dorbital.test.fartarget=/tmp/picks.txt"
 * </pre>
 */
public class FarTargetTests {
	private static final String OUT = System.getProperty("orbital.test.fartarget", "");

	@GameTest(maxTicks = 2_000_000_000, setupTicks = 0)
	public void picks(GameTestHelper h) {
		if (OUT.isEmpty()) {
			h.succeed();
			return;
		}
		ServerLevel level = h.getLevel();
		int cx = 300_000, cz = 300_000;
		TestLand.Region region = new TestLand.Region(cx, cz, cx - 1200, cz - 1200, cx + 1200, cz + 1200, 77);
		TestLand.REGIONS.add(region);
		StringBuilder out = new StringBuilder();
		try {
			// the land round the player loaded, as round a real one (5 x 5 chunks)
			for (int i = -2; i <= 2; i++) {
				for (int j = -2; j <= 2; j++) {
					level.getChunk((cx >> 4) + i, (cz >> 4) + j);
				}
			}
			int ground = TestLand.groundTop(region, cx, cz);
			ServerPlayer p = h.makeMockServerPlayerInLevel();
			double[] heights = {ground + 1.0, ground + 60.0, ground + 250.0};
			float[] yaws = {0f, 37f, 90f, 143f, 200f, 271f, 333f};
			float[] pitches = {-10f, 0.5f, 1.5f, 4f, 8f, 15f, 30f, 60f, 89f};
			int n = 0, misses = 0, loadedAll = 0;
			double msAll = 0, msWorst = 0;
			for (double y : heights) {
				for (float yaw : yaws) {
					for (float pitch : pitches) {
						p.setPos(cx + 0.5, y, cz + 0.5);
						p.setYRot(yaw);
						p.setYHeadRot(yaw);
						p.setXRot(pitch);
						int before = level.getChunkSource().getLoadedChunksCount();
						long t0 = System.nanoTime();
						FarTarget.Hit hit = FarTarget.pick(p, 1000.0);
						long ns = System.nanoTime() - t0;
						int after = level.getChunkSource().getLoadedChunksCount();
						misses += hit == null ? 1 : 0;
						loadedAll += after - before;
						msAll += ns / 1e6;
						msWorst = Math.max(msWorst, ns / 1e6);
						String what = hit == null ? "none" : hit.point().x + " " + hit.point().y + " " + hit.point().z + " block " + hit.block().getX() + " "
								+ hit.block().getY() + " " + hit.block().getZ() + " " + level.getBlockState(hit.block()).getBlock().getDescriptionId();
						out.append(String.format(Locale.ROOT, "%d y %.1f yaw %.0f pitch %.1f -> %s | chunks %d -> %d | %.2f ms%n", n++, y - ground, yaw, pitch, what,
								before, after, ns / 1e6));
					}
				}
			}
			// aimed at what tells the ways of picking apart: the pond and the lava pool (fluids), a plant (an outline, no collider),
			// leaves; each beside what each vanilla clip would give
			java.util.List<double[]> aims = new java.util.ArrayList<>();
			aims.add(new double[] {cx + 30.5, 62.0, cz + 25.5});
			aims.add(new double[] {cx + 27.5, 62.0, cz + 22.5});
			aims.add(new double[] {cx - 34.5, 63.0, cz + 20.5});
			int found = 0;
			for (int dx = -40; dx <= 40 && found < 6; dx++) {
				for (int dz = -40; dz <= 40 && found < 6; dz++) {
					int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, cx + dx, cz + dz);
					var st = level.getBlockState(new net.minecraft.core.BlockPos(cx + dx, top - 1, cz + dz));
					if (!st.isCollisionShapeFullBlock(level, new net.minecraft.core.BlockPos(cx + dx, top - 1, cz + dz)) && !st.isAir()) {
						aims.add(new double[] {cx + dx + 0.5, top - 0.8, cz + dz + 0.5});
						found++;
					}
				}
			}
			for (double[] a : aims) {
				for (double[] from : new double[][] {{a[0] - 4.0, a[1] + 3.0, a[2] - 3.0}, {a[0] + 6.0, a[1] + 12.0, a[2] + 2.0}}) {
					double dx = a[0] - from[0], dy = a[1] - from[1], dz = a[2] - from[2];
					float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
					p.setPos(from[0], from[1] - p.getEyeHeight(), from[2]);
					p.setYRot(yaw);
					p.setYHeadRot(yaw);
					p.setXRot(pitch);
					FarTarget.Hit hit = FarTarget.pick(p, 1000.0);
					StringBuilder v = new StringBuilder();
					var eye = p.getEyePosition();
					var end = eye.add(p.getViewVector(1f).scale(1000.0));
					for (var b : net.minecraft.world.level.ClipContext.Block.values()) {
						for (var f : net.minecraft.world.level.ClipContext.Fluid.values()) {
							var r = level.clip(new net.minecraft.world.level.ClipContext(eye, end, b, f, p));
							v.append(' ').append(b).append('/').append(f).append('=').append(r.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? "miss"
									: r.getLocation().x + "," + r.getLocation().y + "," + r.getLocation().z);
						}
					}
					String what = hit == null ? "none" : hit.point().x + "," + hit.point().y + "," + hit.point().z + " " + level.getBlockState(hit.block()).getBlock().getDescriptionId();
					out.append(String.format(Locale.ROOT, "aim %s at %s -> %s |%s%n", java.util.Arrays.toString(from), java.util.Arrays.toString(a), what, v));
				}
			}
			String total = String.format(Locale.ROOT, "far target: %d picks, %d misses, %.1f ms in all, worst %.1f ms, %d chunks loaded (%s)", n, misses, msAll,
					msWorst, loadedAll, System.getProperty("orbital.fartarget", "sight"));
			out.append("total ").append(total).append('\n');
			Files.writeString(Path.of(OUT), out);
			System.out.println("[orbital-test] " + total + "; written to " + OUT);
			h.succeed();
		} catch (Exception e) {
			throw new IllegalStateException("far target picks: " + e, e);
		} finally {
			TestLand.REGIONS.remove(region);
		}
	}
}
