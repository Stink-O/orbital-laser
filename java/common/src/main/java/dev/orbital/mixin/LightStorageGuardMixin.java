package dev.orbital.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The light thread no longer dies when the game's light engine is handed light to spread from a section it keeps no light for
 * (`world/edit/LightGuard` has the whole story; docs/light-crash.md the cause). `LayerLightSectionStorage.getStoredLevel` looked its
 * section's layer up and read it, and a `propagateLightSources` task reaches a chunk's emitters through the chunk's blocks as they are when
 * the light thread gets to it, not through what the engine was told: an emitter in a section the engine had not been told was not empty read
 * a null layer, and the NullPointerException ended the light thread (and, in single player, the game).
 *
 * <p>The one lookup in `getStoredLevel` is handed {@link dev.orbital.world.edit.LightGuard#MISSING} in place of null: a layer at level 16,
 * which makes the increase being taken off the queue stale (its origin brighter than the light it would spread), so the engine drops it
 * as it drops any stale entry, and writes nothing. The chunk is then queued for its light sources again by `LightGuard.repair`. Where the
 * layer is there (every time but the skip) the cost is the comparison against null the method made anyway, as it dereferenced the layer.
 *
 * <p>The lookup's answer is changed, not the call replaced (@ModifyExpressionValue, not @Redirect): another mod's hook on it stays.
 *
 * <p>Left out where the engine is not the game's (`MixinAudit.STAND_DOWN`: ScalableLux, Starlight, Moonrise, Phosphor keep their own
 * light and never ask this class), and `require = 0` as every hook of this mod is: a game that moves the call finds the hook off, which
 * `MixinAudit` says, and the engine as it was. `-Dorbital.lightguard=off` hands it null again (a test hook).
 */
@Mixin(LayerLightSectionStorage.class)
abstract class LightStorageGuardMixin {
	@Shadow
	@Final
	protected LightChunkGetter chunkSource;

	@ModifyExpressionValue(method = "getStoredLevel(J)I", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/lighting/LayerLightSectionStorage;getDataLayer(JZ)Lnet/minecraft/world/level/chunk/DataLayer;"), require = 0)
	private DataLayer orbital$layer(DataLayer layer, long blockNode) {
		return layer != null ? layer : dev.orbital.world.edit.LightGuard.missing(this.chunkSource, SectionPos.blockToSection(blockNode),
			(Object) this instanceof net.minecraft.world.level.lighting.SkyLightSectionStorage);
	}
}
