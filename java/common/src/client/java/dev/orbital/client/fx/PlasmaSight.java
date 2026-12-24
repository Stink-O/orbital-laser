package dev.orbital.client.fx;

import dev.orbital.plasma.PsFlare;
import dev.orbital.plasma.PsTable;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** What of the Plasma's beam this client's eye can see, for its lens flare (plasma/PsFlare): the blocks in the way, glass and grass seen through. */
final class PlasmaSight {
	private PlasmaSight() {}

	static void flare(PsTable table, int[] w, float t, int bx, int by, int bz) {
		var mc = Minecraft.getInstance();
		var level = mc.level;
		if (level == null) {
			return;
		}
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		double x = bx + .5, y = by + 1, z = bz + .5, most = mc.options.getEffectiveRenderDistance() * 16 + 24;
		table.flare(w, t, eye.x - x, eye.y - y, eye.z - z, (px, py, pz) -> {
			Vec3 at = new Vec3(x + px, y + py, z + pz), way = at.subtract(eye);
			double d = way.length();
			if (d < 4) {
				return PsFlare.CLEAR;
			}
			// (short of the beam itself, and no further than there are chunks)
			Vec3 to = eye.add(way.scale(Math.min(d - 3, most) / d));
			int[] thin = {PsFlare.CLEAR};
			return BlockGetter.traverseBlocks(eye, to, level, (l, pos) -> {
				var state = l.getBlockState(pos);
				if (state.isAir()) {
					return null;
				}
				var shape = state.getVisualShape(l, pos, CollisionContext.empty());
				if (shape.isEmpty() || l.clipWithInteractionOverride(eye, to, pos, shape, state) == null) {
					return null; // (grass, glass, or past the corner of it)
				}
				if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
					thin[0] = PsFlare.THIN;
					return null;
				}
				return PsFlare.SOLID;
			}, l -> thin[0]);
		});
	}
}
