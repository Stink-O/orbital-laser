package dev.orbital.client.copy;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.util.ARGB;

/**
 * The biome blend of the copy's grass, foliage and water (job W2): the game's own ({@code ClientLevel.calculateBlockTint}: the average of the
 * resolver's colour over the blend radius's square, at the block's height) with the biomes read from the copy where the copy has the chunk,
 * not from the client's level, which has none there and answers plains. One a meshing job (a chunk), its answers kept for the job.
 */
final class CopyTint {
	private final int radius = Minecraft.getInstance().options.biomeBlendRadius().get();
	private final IdentityHashMap<ColorResolver, Long2IntOpenHashMap> cache = new IdentityHashMap<>();

	/** The biome at a block, as the region has it. */
	interface Biomes {
		Biome at(int x, int y, int z);
	}

	int get(BlockPos pos, ColorResolver resolver, Biomes biomes) {
		Long2IntOpenHashMap m = cache.computeIfAbsent(resolver, r -> {
			Long2IntOpenHashMap h = new Long2IntOpenHashMap();
			h.defaultReturnValue(Integer.MIN_VALUE);
			return h;
		});
		long k = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
		int c = m.get(k);
		if (c != Integer.MIN_VALUE) {
			return c;
		}
		c = blend(pos.getX(), pos.getY(), pos.getZ(), resolver, biomes);
		m.put(k, c);
		return c;
	}

	private int blend(int x, int y, int z, ColorResolver resolver, Biomes biomes) {
		if (radius == 0) {
			return resolver.getColor(biomes.at(x, y, z), x, z);
		}
		int count = (radius * 2 + 1) * (radius * 2 + 1), r = 0, g = 0, b = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int color = resolver.getColor(biomes.at(x + dx, y, z + dz), x + dx, z + dz);
				r += ARGB.red(color);
				g += ARGB.green(color);
				b += ARGB.blue(color);
			}
		}
		return ARGB.color(r / count, g / count, b / count);
	}
}
