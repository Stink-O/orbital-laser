package dev.orbital.client.mixin.warp;

import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The atlas's sprites, for the warp's sprite table (WarpSprites). */
@Mixin(TextureAtlas.class)
public interface TextureAtlasAccessor {
	@Accessor("sprites")
	List<TextureAtlasSprite> orbital$sprites();
}
