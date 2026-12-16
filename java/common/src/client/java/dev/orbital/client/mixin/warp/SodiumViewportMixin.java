package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.FoldCull;
import dev.orbital.client.warp.FoldNative;
import dev.orbital.client.warp.WarpCull;
import dev.orbital.client.warp.WorldWarp;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sodium's frustum culling is left out while the world warp is on, for every box the warp may move land in (WarpCull.mayMove: all of
 * them, unless the laser has said where its warp moves land): such a box is in view. Its culling threads read this too.
 */
@Pseudo
@Mixin(value = Viewport.class, remap = false)
public abstract class SodiumViewportMixin {
	@Shadow
	@Final
	private CameraTransform transform;

	@Shadow
	@Final
	private Frustum frustum;

	/**
	 * While FoldCull's bound holds (the Fold's warp only ripples): the box (its middle from the camera, its half size) grown by how far
	 * the warp can move any land in it, tested against the frustum as Sodium tests it ({@link Frustum#intersectAab}: -2 inside, -1
	 * partly, 0 and up outside); null when no bound is given for it (near the drop, or none now).
	 */
	@org.spongepowered.asm.mixin.Unique
	private Integer orbital$grown(float x, float y, float z, float half) {
		double wx = x + transform.intX + transform.fracX, wy = y + transform.intY + transform.fracY, wz = z + transform.intZ + transform.fracZ;
		double h = FoldCull.padH(wx - half, wz - half, wx + half, wz + half);
		double v = FoldCull.padV(wx - half, wz - half, wx + half, wz + half, wy + half);
		if (!(h < 1.0e6) || !(v < 1.0e6)) {
			return null;
		}
		float hx = half + (float) h, hy = half + (float) v;
		return frustum.intersectAab(x - hx, y - hy, z - hx, x + hx, y + hy, z + hx);
	}

	/** (a section's middle, world, as Sodium's isBoxVisible takes it) */
	@org.spongepowered.asm.mixin.Unique
	private Boolean orbital$sectionGrown(int x, int y, int z, float radius) {
		if (!FoldCull.bounded()) {
			return null;
		}
		Integer r = orbital$grown(x - transform.intX - transform.fracX, y - transform.intY - transform.fracY, z - transform.intZ - transform.fracZ, radius);
		return r == null ? Boolean.TRUE : r < 0;
	}

	/** A box's middle (world x, z) and how far it reaches each way. */
	@org.spongepowered.asm.mixin.Unique
	private static boolean orbital$moves(double x, double z, double half) {
		return WarpCull.mayMove(x - half, z - half, x + half, z + half);
	}

	/**
	 * A box the zone touches (WarpCull.mayMove, middle camera-relative x, y, z, half): drawn whatever the frustum says, unless the laser has a
	 * finer rule (the Orrery's: whether an island that takes its land is in view), which then decides; what it leaves out is answered by
	 * the frustum as ever, by where the box is.
	 */
	@org.spongepowered.asm.mixin.Unique
	private boolean orbital$shows(double x, double y, double z, double half) {
		if (!WarpCull.hasFiner()) {
			return true;
		}
		double tx = (double) transform.intX + transform.fracX, ty = (double) transform.intY + transform.fracY, tz = (double) transform.intZ + transform.fracZ;
		double wx = x + tx, wy = y + ty, wz = z + tz;
		return WarpCull.mayShow(wx - half, wy - half, wz - half, wx + half, wy + half, wz + half, this::orbital$sees);
	}

	/** A ball in the world against Sodium's frustum, grown by the culling's slack (OrCull.SLACK). */
	@org.spongepowered.asm.mixin.Unique
	private boolean orbital$sees(double x, double y, double z, double r) {
		double rr = r + dev.orbital.client.warp.OrCull.SLACK;
		double cx = x - ((double) transform.intX + transform.fracX), cy = y - ((double) transform.intY + transform.fracY), cz = z - ((double) transform.intZ + transform.fracZ);
		return frustum.intersectAab((float) (cx - rr), (float) (cy - rr), (float) (cz - rr), (float) (cx + rr), (float) (cy + rr), (float) (cz + rr)) < 0;
	}

	/**
	 * FoldNative's `near` (look-similar, 128 by default: Option B): while it is on, a box wholly past its cut across the ground is not drawn (the
	 * grid stands in for that land). 2 past, 1 across, 0 within or no cut. (its middle from the camera, its half width)
	 */
	@org.spongepowered.asm.mixin.Unique
	private static int orbital$past(double dx, double dz, double half) {
		return WorldWarp.active() ? FoldNative.pastCut(dx, dz, half) : 0;
	}

	/** (a section's middle, world; Sodium pads its box to 9.125, its looser test 10.125) */
	@Inject(method = "isBoxVisible", at = @At("HEAD"), cancellable = true)
	private void orbital$visible(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
		if (orbital$past(x - transform.intX - transform.fracX, z - transform.intZ - transform.fracZ, 8.0) == 2) {
			cir.setReturnValue(false);
			return;
		}
		if (WorldWarp.active() && FoldCull.bounded()) {
			cir.setReturnValue(orbital$sectionGrown(x, y, z, 9.125f));
			return;
		}
		if (WorldWarp.active() && orbital$moves(x, z, 10.125) && orbital$shows(x - transform.intX - transform.fracX, y - transform.intY - transform.fracY,
				z - transform.intZ - transform.fracZ, 10.125)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "isBoxVisibleLooser", at = @At("HEAD"), cancellable = true)
	private void orbital$looser(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
		if (orbital$past(x - transform.intX - transform.fracX, z - transform.intZ - transform.fracZ, 8.0) == 2) {
			cir.setReturnValue(false);
			return;
		}
		if (WorldWarp.active() && FoldCull.bounded()) {
			cir.setReturnValue(orbital$sectionGrown(x, y, z, 10.125f));
			return;
		}
		if (WorldWarp.active() && orbital$moves(x, z, 10.125) && orbital$shows(x - transform.intX - transform.fracX, y - transform.intY - transform.fracY,
				z - transform.intZ - transform.fracZ, 10.125)) {
			cir.setReturnValue(true);
		}
	}

	/** (the box's middle from the camera, as Sodium's trees ask it) */
	@Inject(method = "isBoxVisibleDirect", at = @At("HEAD"), cancellable = true)
	private void orbital$direct(float x, float y, float z, float size, CallbackInfoReturnable<Boolean> cir) {
		if (orbital$past(x, z, size) == 2) {
			cir.setReturnValue(false);
			return;
		}
		if (WorldWarp.active() && FoldCull.bounded()) {
			Integer r = orbital$grown(x, y, z, size);
			cir.setReturnValue(r == null || r < 0);
			return;
		}
		if (WorldWarp.active() && orbital$moves(x + transform.intX + transform.fracX, z + transform.intZ + transform.fracZ, size) && orbital$shows(x, y, z, size)) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * (JOML's answers: -2 the box wholly inside, -1 partly, 0 and up wholly outside.) A box the warp may move land in is never outside.
	 * With a zone, one not wholly inside is "partly", so each of its children is asked again (those the zone does not touch then culled
	 * as ever); without one, everything is inside, as before.
	 */
	@Inject(method = "getBoxIntersectionDirect", at = @At("RETURN"), cancellable = true)
	private void orbital$inside(float x, float y, float z, float size, CallbackInfoReturnable<Integer> cir) {
		if (!WorldWarp.active()) {
			return;
		}
		int past = orbital$past(x, z, size);
		if (past == 2) {
			cir.setReturnValue(0); // (FoldNative's `near`: wholly past its cut)
			return;
		}
		if (FoldCull.bounded()) {
			// (the box grown by how far the warp can move its land: inside, partly or outside as that box is; no bound, partly, so its
			// children are asked again)
			Integer r = orbital$grown(x, y, z, size);
			cir.setReturnValue(r == null ? -1 : r);
		} else if (!WarpCull.zoned()) {
			cir.setReturnValue(-2);
		} else if (cir.getReturnValueI() != -2 && orbital$moves(x + transform.intX + transform.fracX, z + transform.intZ + transform.fracZ, size)
				&& orbital$shows(x, y, z, size)) {
			cir.setReturnValue(-1);
		}
		if (past == 1 && cir.getReturnValueI() == -2) {
			cir.setReturnValue(-1); // (across FoldNative's cut: wholly inside no more, its children asked again)
		}
	}
}
