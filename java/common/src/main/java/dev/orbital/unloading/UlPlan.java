package dev.orbital.unloading;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The Unloading (laser 24; strike/unloading.rs's `unloading_plan`): the world stops being a world. Its chunks switch off in grid
 * squares from the horizon inward, the sky comes down in plates, and behind both is the void; the target's chunk is the last one
 * left. Then the world loads back in, less the chunks within `UL_RC` of the target, which are really gone (terrain on): a hole in
 * the world on the chunk grid, down to the bottom layer of bedrock, the last chunk standing in its middle.
 *
 * <p>The pass (unloading.fsh, from the Rust's unloading.wgsl, unloading_void.wgsl and unloading_fall.wgsl) switches every chunk off
 * by `ul_when`, the same schedule this plan takes the real ones out by (`UlGeo.ulWhen`), so the two agree to the tick. What this
 * plan does itself: the pass's table (`UlGeo.ulTable`, `UlLand`), the sounds (`UlSounds`), the camera's shakes, and with the terrain
 * on the forceload and each real chunk's edit and kill on its tick. The void's carry and the anchor the sky's plates keep clear of
 * are not in the plan (lib.rs plays them): `UlHand`, which `Strike` starts beside it.
 */
public final class UlPlan {
	private UlPlan() {}

	private static int skyTop(String dim) {
		return dev.orbital.world.Heights.sky(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	private static int bedrockTop(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	/**
	 * The plan of a strike at block (bx, by, bz): `me` where the firer stood as it fired, `live` where they are now (the sounds'
	 * stages ask it as they come due; null in the tests: where they stood).
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			Supplier<double[]> live) {
		long seedI = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seedI), bx, by, bz);
		int seed = RustMath.u32(shaderSeed);
		int ccx = bx >> 4, ccz = bz >> 4;
		// the pass's table, on the tick after it fires
		p.later(0.05f, q -> q.act(0.05f, new Plan.Table(UlGeo.ulTable(terrain))));

		// ---- the real chunks: each taken out on the tick the pass switches it off, what lives on it going with it ----------
		List<UlGeo.Chunk> real = UlGeo.ulReal(seed);
		// ---- the falling land the pass draws (the real chunks' own colours, read from the world): UlLand
		UlLand.plan(p, ccx, ccz, seed, real, terrain);
		// ---- the sounds: UlSounds
		p.ev.addAll(UlSounds.cues(seed, ccx, ccz, me, real, live));
		int y0 = bedrockTop(dim) - 4, y1 = skyTop(dim);
		int myX = (((int) Math.floor(me[0])) >> 4) - ccx, myZ = (((int) Math.floor(me[2])) >> 4) - ccz;
		TreeMap<Integer, List<int[]>> ticks = new TreeMap<>();
		for (UlGeo.Chunk c : real) {
			ticks.computeIfAbsent((int) RustMath.roundF(c.t() / 0.05f), k -> new ArrayList<>()).add(new int[] {c.i(), c.j()});
			double near = Math.hypot((double) (c.i() - myX), (double) (c.j() - myZ));
			boolean ring = Math.max(Math.abs(c.i()), Math.abs(c.j())) == 1;
			// (the eight round the last, one at a time, are felt; and any that goes close by the player)
			if (ring || (terrain && near < 2.6)) {
				p.shake(c.t(), near < 1.5 ? 0.22f : 0.12f, 0.3f);
			}
		}
		// (the finale: a faint tremor as the horizon lights and the wave leaves it, a jolt as it closes on the aimed block; then the
		// boot (the pass's UL_SWP, a tenth of a second on): a harder jolt as it leaves, two aftershocks as the first pillars come up
		// round the player, and the land humming under its front until that has run out of sight)
		p.shake(UlGeo.UL_FIN, 0.06f, UlGeo.UL_FIN_GO - UlGeo.UL_FIN + 0.5f);
		float seat = UlGeo.UL_FIN_GO + UlGeo.UL_FIN_RUN;
		p.shake(seat, 0.2f, 0.12f);
		p.shake(seat + 0.1f, 0.42f, 0.3f);
		p.shake(seat + 0.3f, 0.2f, 0.16f);
		p.shake(seat + 0.46f, 0.13f, 0.16f);
		p.shake(seat + 0.6f, 0.07f, 1.5f);
		if (terrain) {
			List<int[]> load = UlGeo.loadRows(ccx, ccz);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			for (var e : ticks.entrySet()) {
				float t = (float) (int) e.getKey() * 0.05f;
				List<int[]> chunks = e.getValue();
				p.later(t - 0.05f, q -> {
					for (int[] c : chunks) {
						int cx = ccx + c[0], cz = ccz + c[1];
						q.act(t, new Plan.Edit(UlGeo.ulChunk(cx, cz, y0, y1)));
						q.at(t, "kill @e[type=!minecraft:player,x=" + (cx * 16) + ",y=" + (y0 - 1) + ",z=" + (cz * 16) + ",dx=15,dy=" + (y1 - y0 + 2) + ",dz=15]");
					}
				});
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}
}
