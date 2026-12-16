package dev.orbital.client.warp;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.client.mixin.warp.TextureAtlasAccessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * Where each sprite lies in the block atlas, for the warp's pixels (the fork's sprites are an array texture, a face's uv 0 to
 * 1 over its sprite; here the shader needs the sprite's rectangle to give the warp that uv and to repeat a texture inside it).
 * One texel for each 4 by 4 texels of the atlas, two unsigned words: x0 | y0 &lt;&lt; 16 and x1 | y1 &lt;&lt; 16, the sprite's
 * rectangle in texels (0 where no sprite lies: the shader then takes the whole atlas for it). A sprite not a multiple of 4
 * wide or high is taken a cell wider; the game's own atlas stitches to multiples of 16 at its default mipmaps.
 * Built the first time the warp draws, and again when the atlas is.
 */
final class WarpSprites {
	private WarpSprites() {}

	static final int CELL = 4;
	private static GpuTexture texture;
	private static GpuTextureView view;
	private static List<TextureAtlasSprite> builtFor;
	private static GpuTexture builtAtlas;

	/**
	 * The table's view as last built (null before the first `prepare`). Only read here: building it writes a texture, which
	 * Minecraft refuses while a render pass is open, and the terrain's bind is inside Sodium's pass (that crashed the game).
	 */
	static GpuTextureView view() {
		return view;
	}

	/** Builds the table, or again if the atlas changed; outside any render pass (WarpRender.frameEnd). A one-texel empty table if the atlas cannot be read (the warp then sees every sprite as the whole atlas). */
	static GpuTextureView prepare() {
		try {
			AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
			if (t instanceof TextureAtlas atlas) {
				List<TextureAtlasSprite> sprites = ((TextureAtlasAccessor) atlas).orbital$sprites();
				GpuTexture atlasTexture = atlas.getTexture();
				if (view == null || sprites != builtFor || atlasTexture != builtAtlas) {
					build(sprites, atlasTexture);
					builtFor = sprites;
					builtAtlas = atlasTexture;
				}
			}
		} catch (Throwable e) {
			WorldWarp.failed("sprites", "the block atlas's sprite table could not be built (the warp sees each sprite as the whole atlas)", e);
		}
		if (view == null) {
			build(List.of(), null);
		}
		return view;
	}

	private static void build(List<TextureAtlasSprite> sprites, GpuTexture atlas) {
		int atlasW = atlas == null ? CELL : atlas.getWidth(0);
		int atlasH = atlas == null ? CELL : atlas.getHeight(0);
		int w = (atlasW + CELL - 1) / CELL;
		int h = (atlasH + CELL - 1) / CELL;
		ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 8).order(ByteOrder.nativeOrder());
		for (TextureAtlasSprite s : sprites) {
			int x0 = Math.round(s.getU0() * atlasW);
			int x1 = Math.round(s.getU1() * atlasW);
			int y0 = Math.round(s.getV0() * atlasH);
			int y1 = Math.round(s.getV1() * atlasH);
			int a = x0 | y0 << 16;
			int b = x1 | y1 << 16;
			for (int cy = y0 / CELL; cy < Math.min(h, (y1 + CELL - 1) / CELL); cy++) {
				for (int cx = x0 / CELL; cx < Math.min(w, (x1 + CELL - 1) / CELL); cx++) {
					int at = (cy * w + cx) * 8;
					buf.putInt(at, a);
					buf.putInt(at + 4, b);
				}
			}
		}
		if (view != null) {
			view.close();
		}
		if (texture != null) {
			texture.close();
		}
		texture = RenderSystem.getDevice().createTexture("orbital warp sprites", 1 | 4, GpuFormat.RG32_UINT, w, h, 1, 1);
		dev.orbital.client.GlDiag.texture("the warp's sprite table", GpuFormat.RG32_UINT, w, h);
		view = RenderSystem.getDevice().createTextureView(texture);
		buf.position(0);
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, buf, 0, 0, 0, 0, w, h);
	}
}
