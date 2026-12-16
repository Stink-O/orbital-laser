package dev.orbital.client;

import dev.orbital.Net;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.fold.FdGeo;

/**
 * What lib.rs does with the fork's world warp for the Fold (`render::set_warp`, `warp_on`, `hold_world`, `hold_world_within`), from the
 * client, by the strike's clock, as StrikeShader draws the strike's frames:
 *   begin   (the strike announced)   set-warp "fold": the world warp is the Fold's, off until FD_WARP_START
 *   frame   (every frame drawn)      warp-on while the clock (whole ticks, params[3]) is in FD_WARP_START..FD_WARP_END, centred on the
 *                                    target, with FD_COPIES copies out to FD_COPY_R while FD_COPY_ON; hold-world while the clock is in
 *                                    FD_HIDDEN and the strike changes the land, and hold-world-within the old land still held then
 *                                    (the crumbling front and the player's island), and the block edits told the land is hidden
 *                                    then (lib.rs's `pace.hidden`: not paced by the frames); the mod params and the clock handed to the warp
 *   end     (the strike over, stopped or replaced)   warp-on off, the hold let go, the warp cleared
 */
final class FoldWarp {
	private FoldWarp() {}

	private static int owner = -1;

	static void begin(int id) {
		owner = id;
		dev.orbital.client.warp.FoldCull.clear();
		dev.orbital.client.warp.FoldAuto.begin(); // [auto] FOLD SMOOTHING decided for this strike
		WorldWarp.set("fold");
		WorldWarp.on(false, 0.0, 0.0, 0.0, 0, 0.0f);
	}

	/**
	 * One frame of the strike. `params`: the sixteen mod params as the pass is handed them; `tick` the server's last tick (the clock in
	 * whole ticks, as the Rust's params[3]); `seconds` the continuous clock; `terrain`: whether the strike changes the land.
	 */
	static void frame(Net.StrikeFx s, float[] params, int tick, float seconds, boolean terrain) {
		if (owner != s.id()) {
			return;
		}
		// (with the clock held for measuring, StrikeShader.heldClock, the warp's switches go by it too)
		float t = Float.isNaN(StrikeShader.heldClock) ? tick * 0.05f : seconds;
		boolean on = t >= FdGeo.FD_WARP_START && t < FdGeo.FD_WARP_END;
		float copiesOn = t >= FdGeo.FD_COPY_ON_FROM && t < FdGeo.FD_COPY_ON_TO ? 1f : 0f;
		int copies = copiesOn > 0f ? FdGeo.FD_COPIES : 0;
		WorldWarp.params(params, seconds);
		dev.orbital.client.warp.FoldAuto.frame(); // [auto]
		// (the warp's chain of rings, the same for every vertex of the frame, worked out once here and read by the warp: FoldRings)
		WorldWarp.data(dev.orbital.client.warp.FoldRings.of(params));
		WorldWarp.on(on, (double) params[0], (double) params[1], (double) params[2], copies, FdGeo.FD_COPY_R);
		// (how far the warp can move the land while it only ripples: what can't come into view is culled as ever, FoldCull; a new
		// bound has Sodium cull again)
		int was = dev.orbital.client.warp.FoldCull.version();
		net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
		dev.orbital.client.warp.FoldCull.frame(params, cam.x, cam.z);
		if (dev.orbital.client.warp.FoldCull.version() != was) {
			WorldWarp.recull();
		}
		// (before the land swells and once its last ring has landed it only ripples, creases, sags and sinks where it lies: FdGeo)
		WorldWarp.gentle(t < FdGeo.FD_GENTLE_TO || t >= FdGeo.FD_GENTLE_FROM);
		// (the crater made behind what is on screen, and all shown on one frame; the terrain off, nothing to hold)
		boolean hidden = t >= FdGeo.FD_HIDDEN_FROM && t < FdGeo.FD_HIDDEN_TO;
		WorldWarp.holdWorld(hidden && terrain);
		if (hidden && terrain) {
			WorldWarp.holdWorldWithin(FdGeo.holdAreas(t, new double[] {params[0], params[2]}, new double[] {params[12], params[14]}));
		}
		// (the land goes in unseen behind the hold: its edits not paced by the frames, as lib.rs's `self.pace.hidden = s.key == "fold"
		// && FD_HIDDEN.contains(clock)`; let go on the frame the hold is, so the edits after the reveal are paced as before)
		if (hidden && terrain) {
			dev.orbital.world.BlockEdits.hidden(true);
			paceHidden = true;
		} else if (paceHidden) {
			dev.orbital.world.BlockEdits.hidden(false);
			paceHidden = false;
		}
	}

	/** Whether this client has told the block edits the land is hidden (`BlockEdits.hidden`), to let go of it once. */
	private static boolean paceHidden;

	static void end(int id) {
		if (owner != id) {
			return;
		}
		owner = -1;
		dev.orbital.client.warp.FoldAuto.end(); // [auto]
		dev.orbital.client.warp.FoldCull.clear();
		WorldWarp.on(false, 0.0, 0.0, 0.0, 0, 0.0f);
		WorldWarp.holdWorld(false);
		WorldWarp.holdWorldWithin(new double[0]);
		WorldWarp.data(null);
		if (paceHidden) {
			dev.orbital.world.BlockEdits.hidden(false);
			paceHidden = false;
		}
		WorldWarp.set(null);
	}
}
