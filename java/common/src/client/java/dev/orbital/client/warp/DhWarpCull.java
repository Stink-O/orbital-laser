package dev.orbital.client.warp;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Distant Horizons' culling while a world warp is on (bound with {@link DhWarpProgram} by {@link DhWarp}): its land the warp can have
 * moved (DhWarp.moved) is not culled by where it was; the rest goes to its own frustum (the one it bound at priority -1), which this
 * hands each frame's matrix on to. The Fold while it only ripples grows each section by how far its land can go (FoldCull);
 * FoldNative and FoldLite have their say first. Each section asked about leaves its width for the far program (DhWarp.widthAt).
 * Split out of DhWarp in the refactor's wave 2 (2026-12-04), code unchanged.
 */
final class DhWarpCull implements IDhApiCullingFrustum {
	private IDhApiCullingFrustum core;
	private double camX, camZ, reach2, drift;
	private int room;
	private boolean fold;

	@Override
	public void update(int worldMinBlockY, int worldMaxBlockY, DhApiMat4f worldViewProjection) {
		core = null;
		if (!DhWarp.cullFar) {
			return;
		}
		IDhApiCullingFrustum own = DhApi.overrides.get(IDhApiCullingFrustum.class, -1);
		if (own == null || own == this) {
			return;
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		camX = cam.x;
		camZ = cam.z;
		// (the player's own way since the warp came on, which a warp may take off the land)
		drift = Math.hypot(cam.x - DhWarp.onX, cam.z - DhWarp.onZ);
		// (the Fold while it only ripples: each section grown by how far its land can go (FoldCull), up and down by the most any can)
		fold = "fold".equals(WorldWarp.source()) && FoldCull.bounded() && !"all".equals(DhWarp.mode);
		int grow = 0;
		if (fold) {
			double v = FoldCull.padVAll(worldMaxBlockY);
			fold = v < 1.0e5;
			grow = fold ? (int) Math.ceil(v) : 0;
		}
		own.update(worldMinBlockY - grow, worldMaxBlockY + grow, worldViewProjection);
		double r = fold ? 0.0 : DhWarp.moved();
		reach2 = r * r;
		// (room for what a gentle warp does, and for the player's way)
		room = (int) Math.ceil(WorldWarp.GENTLE + drift);
		core = own;
	}

	@Override
	public boolean intersects(int lodBlockPosMinX, int lodBlockPosMinZ, int lodBlockWidth, int lodDetailLevel) {
		if (FoldFar.standsIn()) {
			return false; // (under a shader pack: the grid over the mod's own far land in place of all of this land)
		}
		// (FoldNative: every section while its land is read, none while the grid stands in for it)
		Boolean nat = FoldNative.keeps(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth);
		if (nat != null) {
			return nat;
		}
		// (FoldLite.cut: past the warp's own end of the land, which its pixels drop anyway; off by default)
		boolean in = !FoldLite.cuts(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth) && keeps(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, lodDetailLevel);
		if (in) {
			DhWarp.widthAt(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth);
		}
		DhWarp.sectionsAsked++;
		if (in) {
			DhWarp.sectionsKept++;
		}
		return in;
	}

	private boolean keeps(int lodBlockPosMinX, int lodBlockPosMinZ, int lodBlockWidth, int lodDetailLevel) {
		if (core == null) {
			return true;
		}
		// (the section's nearest point to the player)
		double dx = Math.max(Math.max(lodBlockPosMinX - camX, camX - (lodBlockPosMinX + lodBlockWidth)), 0.0);
		double dz = Math.max(Math.max(lodBlockPosMinZ - camZ, camZ - (lodBlockPosMinZ + lodBlockWidth)), 0.0);
		if (fold) {
			double h = FoldCull.padH(lodBlockPosMinX, lodBlockPosMinZ, lodBlockPosMinX + lodBlockWidth, lodBlockPosMinZ + lodBlockWidth);
			if (!(h < 1.0e5)) {
				return true; // (near the drop: no bound, drawn)
			}
			int grow = (int) Math.ceil(h + drift);
			return core.intersects(lodBlockPosMinX - grow, lodBlockPosMinZ - grow, lodBlockWidth + 2 * grow, lodDetailLevel);
		}
		return dx * dx + dz * dz <= reach2
				|| core.intersects(lodBlockPosMinX - room, lodBlockPosMinZ - room, lodBlockWidth + 2 * room, lodDetailLevel);
	}

	@Override
	public int getPriority() {
		return DhWarp.PRIORITY;
	}
}
