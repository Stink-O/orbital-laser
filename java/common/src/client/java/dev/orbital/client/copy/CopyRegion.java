package dev.orbital.client.copy;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/**
 * What the game's {@code SectionCompiler} reads of the land round one chunk of the copy (job W2): the game's own region class
 * ({@link RenderSectionRegion}), with its blocks, light, biome blend and fluids answered from the copy's chunks (and frozen copies of the
 * client's own chunks beside them) instead of from the client's level, which has none of the copy's chunks. So a copied section is meshed
 * as the game meshes a loaded one: the same models, plants, water, ambient occlusion and light, the same tint.
 *
 * <p>The 3 by 3 chunks round the one being meshed are the region's; a block outside them is air, and its light and tint are the client
 * level's own. One a meshing job (a chunk's whole column of sections); read by one thread.
 */
final class CopyRegion extends RenderSectionRegion {
	private final ClientLevel level;
	private final int minY;
	private final int cx, cz;
	private final CopyChunk[] copies;
	private final RealSnap[] reals;
	private final Lights lights;
	private final CopyTint tint = new CopyTint();
	private final CopyTint.Biomes biomes = this::biomeAt;

	CopyRegion(ClientLevel level, int cx, int cz, CopyChunk[] copies, RealSnap[] reals) {
		super(level, cx - 1, level.getMinSectionY(), cz - 1, new SectionCopy[0]);
		this.level = level;
		this.minY = level.getMinY();
		this.cx = cx;
		this.cz = cz;
		this.copies = copies;
		this.reals = reals;
		this.lights = new Lights(level, this);
	}

	/** The slot of the chunk holding block column (x, z) in the 3 by 3, or -1 outside it. */
	private int slot(int x, int z) {
		int dx = (x >> 4) - cx + 1, dz = (z >> 4) - cz + 1;
		return dx < 0 || dx > 2 || dz < 0 || dz > 2 ? -1 : dx + dz * 3;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		if (pos.getY() < minY) {
			// (under the world: solid, as it is to the eye, so that the bottom of the bedrock has no face. The game's own meshing makes one (the void below is air), and a ray
			// that goes under Distant Horizons' land, which is not in the depth the game's terrain is drawn against, and in at the open side of the copy's last chunks, finds it:
			// job W3, a black ellipse of the flat bottom of the east half of the disc, in front of the disc, 330 blocks off at render distance 8)
			return Blocks.BEDROCK.defaultBlockState();
		}
		int i = slot(pos.getX(), pos.getZ());
		if (i < 0) {
			return Blocks.AIR.defaultBlockState();
		}
		if (copies[i] != null) {
			return copies[i].state(pos.getX(), pos.getY(), pos.getZ());
		}
		return reals[i] != null ? reals[i].state(pos.getX(), pos.getY(), pos.getZ()) : Blocks.AIR.defaultBlockState();
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return lights;
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver resolver) {
		int i = slot(pos.getX(), pos.getZ());
		if (i < 0 || copies[i] == null) {
			return level.getBlockTint(pos, resolver);
		}
		return tint.get(pos, resolver, biomes);
	}

	private Biome biomeAt(int x, int y, int z) {
		int i = slot(x, z);
		if (i >= 0 && copies[i] != null) {
			return copies[i].biome(x, y, z).value();
		}
		return level.getBiome(new BlockPos(x, y, z)).value();
	}

	/** The copy's light: its chunks' own, and the client level's engine for everything else. */
	private static final class Lights extends LevelLightEngine {
		private final ClientLevel level;
		private final CopyRegion region;
		private final LayerLightEventListener sky, block;

		Lights(ClientLevel level, CopyRegion region) {
			super(new LightChunkGetter() {
				@Override
				public @Nullable LightChunk getChunkForLighting(int x, int z) {
					return null;
				}

				@Override
				public BlockGetter getLevel() {
					return level;
				}
			}, false, false);
			this.level = level;
			this.region = region;
			this.sky = new Layer(LightLayer.SKY);
			this.block = new Layer(LightLayer.BLOCK);
		}

		@Override
		public LayerLightEventListener getLayerListener(LightLayer layer) {
			return layer == LightLayer.BLOCK ? block : sky;
		}

		@Override
		public int getRawBrightness(BlockPos pos, int skyDampen) {
			return Math.max(block.getLightValue(pos), sky.getLightValue(pos) - skyDampen);
		}

		private final class Layer implements LayerLightEventListener {
			private final LightLayer layer;

			Layer(LightLayer layer) {
				this.layer = layer;
			}

			@Override
			public int getLightValue(BlockPos pos) {
				int i = region.slot(pos.getX(), pos.getZ());
				if (i >= 0 && region.copies[i] != null) {
					CopyChunk c = region.copies[i];
					return layer == LightLayer.SKY ? c.skyLight(pos.getX(), pos.getY(), pos.getZ()) : c.blockLight(pos.getX(), pos.getY(), pos.getZ());
				}
				return level.getLightEngine().getLayerListener(layer).getLightValue(pos);
			}

			@Override
			public @Nullable DataLayer getDataLayerData(SectionPos pos) {
				return null;
			}

			@Override
			public void checkBlock(BlockPos pos) {}

			@Override
			public boolean hasLightWork() {
				return false;
			}

			@Override
			public int runLightUpdates() {
				return 0;
			}

			@Override
			public void updateSectionStatus(SectionPos pos, boolean sectionEmpty) {}

			@Override
			public void setLightEnabled(ChunkPos pos, boolean enable) {}

			@Override
			public void propagateLightSources(ChunkPos pos) {}
		}
	}
}
