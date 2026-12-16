package dev.orbital.world.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The light thread's crash, at the game's own light engine with no world (docs/light-crash.md): a real `BlockLightEngine` over a chunk with a glowstone in a section
 * the engine was never told holds blocks. `propagateLightSources` enqueues that glowstone as an increase, and the engine's read of the origin's layer throws; given
 * the guard's layer (what `mixin/LightStorageGuardMixin` puts in place of the missing one, in the one lookup of `getStoredLevel`), it drops the increase and writes nothing;
 * told the section is not empty and asked again (what the repair does), it lights the glowstone.
 */
class LightGuardTest {
	@BeforeAll
	static void bootstrap() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
	}

	/** Glowstone at one block; the engine's chunk source for chunk (0, 0) only. */
	private static final class World implements LightChunkGetter {
		final Set<BlockPos> glow;

		World(BlockPos... glow) {
			this.glow = Set.of(glow);
		}

		final LightChunk chunk = new LightChunk() {
			@Override
			public void findBlockLightSources(BiConsumer<BlockPos, BlockState> consumer) {
				for (BlockPos p : glow) {
					consumer.accept(p, Blocks.GLOWSTONE.defaultBlockState());
				}
			}

			@Override
			public ChunkSkyLightSources getSkyLightSources() {
				return null;
			}

			@Override
			public BlockEntity getBlockEntity(BlockPos pos) {
				return null;
			}

			@Override
			public BlockState getBlockState(BlockPos pos) {
				return glow.contains(pos) ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
			}

			@Override
			public FluidState getFluidState(BlockPos pos) {
				return Fluids.EMPTY.defaultFluidState();
			}

			@Override
			public int getHeight() {
				return 384;
			}

			@Override
			public int getMinY() {
				return -64;
			}
		};

		@Override
		public LightChunk getChunkForLighting(int x, int z) {
			return x == 0 && z == 0 ? chunk : null;
		}

		@Override
		public net.minecraft.world.level.BlockGetter getLevel() {
			return chunk;
		}
	}

	/** The game's block-light storage, with `getStoredLevel` as the mixin makes it when `guarded`. */
	private static final class Storage extends BlockLightSectionStorage {
		final boolean guarded;

		Storage(LightChunkGetter source, boolean guarded) {
			super(source);
			this.guarded = guarded;
		}

		@Override
		protected int getStoredLevel(long blockNode) {
			long sectionNode = SectionPos.blockToSection(blockNode);
			DataLayer layer = this.getDataLayer(sectionNode, true);
			if (layer == null && guarded) {
				layer = LightGuard.missing(null, sectionNode, false);
			}
			return layer.get(SectionPos.sectionRelative(BlockPos.getX(blockNode)), SectionPos.sectionRelative(BlockPos.getY(blockNode)),
				SectionPos.sectionRelative(BlockPos.getZ(blockNode)));
		}
	}

	private static final BlockPos GLOW = new BlockPos(8, 200, 8);

	private static BlockLightEngine engine(World w, boolean guarded) {
		BlockLightEngine e = new BlockLightEngine(w, new Storage(w, guarded));
		// (the engine knows the chunk has a section of blocks near the ground, and no other)
		e.updateSectionStatus(SectionPos.of(0, -4, 0), false);
		e.runLightUpdates();
		return e;
	}

	@Test
	void theGamesEngineThrowsOnAnEmitterInASectionItWasNotToldOf() {
		BlockLightEngine e = engine(new World(GLOW), false);
		e.propagateLightSources(new ChunkPos(0, 0));
		assertThrows(NullPointerException.class, e::runLightUpdates);
	}

	@Test
	void withTheGuardsLayerTheIncreaseIsSkippedAndNothingIsWritten() {
		long before = LightGuard.skipped();
		BlockLightEngine e = engine(new World(GLOW), true);
		e.propagateLightSources(new ChunkPos(0, 0));
		e.runLightUpdates();
		assertEquals(before + 1, LightGuard.skipped());
		assertEquals(0, e.getLightValue(GLOW));
		assertEquals(0, e.getLightValue(GLOW.east()));
	}

	@Test
	void toldTheSectionIsNotEmptyAndAskedAgainTheEmitterIsLit() {
		BlockLightEngine e = engine(new World(GLOW), true);
		e.propagateLightSources(new ChunkPos(0, 0));
		e.runLightUpdates();
		assertEquals(0, e.getLightValue(GLOW));
		// (what the repair does: the engine told each section, the light sources asked for again)
		e.updateSectionStatus(SectionPos.of(GLOW), false);
		e.propagateLightSources(new ChunkPos(0, 0));
		e.runLightUpdates();
		assertEquals(15, e.getLightValue(GLOW));
		assertEquals(14, e.getLightValue(GLOW.east()));
		assertEquals(13, e.getLightValue(GLOW.east().east()));
	}

	@Test
	void aSectionTheEngineKnowsIsReadAsItWasAndNothingIsSkipped() {
		long before = LightGuard.skipped();
		BlockLightEngine e = engine(new World(GLOW), true);
		e.updateSectionStatus(SectionPos.of(GLOW), false);
		e.propagateLightSources(new ChunkPos(0, 0));
		e.runLightUpdates();
		assertEquals(before, LightGuard.skipped());
		assertEquals(15, e.getLightValue(GLOW));
	}

	@Test
	void theLayerHandedBackReadsAsMoreThanAnyLight() {
		assertEquals(16, LightGuard.MISSING.get(0, 0, 0));
		assertEquals(16, LightGuard.MISSING.get(15, 15, 15));
		assertSame(LightGuard.MISSING, LightGuard.missing(null, SectionPos.asLong(3, 4, 5), true));
	}
}
