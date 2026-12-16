package dev.orbital.test.mixin;

import dev.orbital.test.TestLand;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TEST ONLY. The test world is a flat world; where a test has registered a land (TestLand.REGIONS), the chunk is built as natural
 * terrain instead (hills, trees, a pond, a lava pool) by the ordinary world generation, so the game lights and heightmaps it as it
 * would any generated land.
 */
@Mixin(FlatLevelSource.class)
public abstract class FlatLevelSourceMixin {
	@Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
	private void orbital$land(ChunkAccess chunk, Blender blender, RandomState randomState, StructureManager structureManager,
			BiomeManager biomeManager, @Nullable WorldGenRegion carverBiomeRegion, Set<Holder<Biome>> possibleBiomes,
			CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
		if (TestLand.fill(chunk)) {
			cir.setReturnValue(CompletableFuture.completedFuture(chunk));
		}
	}

	/** The generator's guess at the ground (what `FarTarget` reads over land not loaded): the test land's own, where there is one. */
	@Inject(method = "getBaseHeight", at = @At("HEAD"), cancellable = true)
	private void orbital$baseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor, RandomState randomState,
			CallbackInfoReturnable<Integer> cir) {
		Integer h = TestLand.baseHeight(x, z);
		if (h != null) {
			cir.setReturnValue(h);
		}
	}
}
