package dev.orbital.client.warp;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;

/**
 * The Fold's seam blended (Fold round 2, `blend`, 2026-12-06), from Kyle: "keep blending band but actuqlly make it look blended", then
 * "maybe more gradual". Before, the band past `near` dropped whole real block columns one by one (WarpShaders' column hash) over the grid:
 * close up a ragged edge of missing columns, not a blend.
 *
 * <p>Now the band's real land is crossfaded into the grid pixel by pixel, in screen space. Distant Horizons draws its land (FoldNative's
 * grid, while it stands in) before the game's own terrain each frame (LevelRenderer.prepareTranslucents, before executeSolid), into a
 * picture of its own, and the grid lies under the real land across the band (it is left out only within the band's inner edge). So when
 * Sodium draws a pixel of the band, Distant Horizons' picture at the same pixel already holds the grid's land there, lit, textured and
 * fogged as Distant Horizons draws it: the terrain shader mixes its own fogged colour with it by the band's eased share
 * (WarpShaders.orbBlend; where Distant Horizons drew nothing, the sky behind as the fog's colour). The translucent layers fade by their
 * alpha. Nothing is discarded, nothing dithered: no ragged columns, no crawl as the camera moves, and at the outer edge the pixel is
 * exactly the grid's, so no line where Sodium's sections are cut.
 *
 * <p>The picture is Distant Horizons' own texture (its OpenGL renderer's, wrapped as the game's texture class as DhDepth wraps its depth;
 * its Blaze renderer's as it hands it out), bound to the warp's terrain pipelines as `OrbitalSeamColor` (WarpRender.bind); a 1-texel
 * texture in its place whenever there is none this frame, and then the band drops columns as before (`orbSeam.z` 0), as with the switch off.
 * Without Distant Horizons (polish-far, 2026-12-13) the picture is the far land's: FoldFar's grid drawn into it before the terrain
 * (FarLand.beforeTerrain), handed here by FoldFar.seamPicture; there a pixel where it holds nothing keeps the real land (`orbSeam.w` 1).
 * Before, the band dropped columns there, and through a column dropped from the sea's water the eye met the sea floor and the dark
 * undersides round it, which the grid (laid only on the game's sky) never covered: the Fold's black specks.
 *
 * <p>`-Dorbital.fold.native.blend=off` (`mcctl foldnative blend off`): the columns as before. The band's width and reach are FoldNative's
 * `band` and `bandout`.
 */
public final class FoldBlend {
	private FoldBlend() {}

	/** The switch (`-Dorbital.fold.native.blend=on|off`, `mcctl foldnative blend on|off`). */
	public static volatile boolean on = !"off".equals(System.getProperty("orbital.fold.native.blend"));

	/** Distant Horizons' picture as handed this frame (DhWarp.counted, through DhColor), and when. */
	private static volatile GpuTextureView dh;
	private static volatile long dhNs;
	private static GpuTexture blankTex;
	private static GpuTextureView blank;
	private static String last = "none";

	/** Whether this frame's picture is the far land's (FoldFar's grid, drawn before the terrain), not Distant Horizons'. */
	private static volatile boolean far;

	static boolean farLand() {
		return far;
	}

	/** Distant Horizons has drawn this frame: its picture (null: none to be had), `how` for describe. Render thread. */
	static void picture(GpuTextureView v, String how) {
		far = how.startsWith("far land");
		dh = v;
		dhNs = v != null ? System.nanoTime() : 0L;
		last = how;
	}

	/** Whether the band is blended this frame: on, and Distant Horizons' picture handed this frame at the game's picture's size. */
	static boolean ready() {
		GpuTextureView v = dh;
		if (!on || v == null || System.nanoTime() - dhNs > 100_000_000L) {
			return false;
		}
		try {
			GpuTextureView main = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView();
			return main != null && main.getWidth(0) == v.getWidth(0) && main.getHeight(0) == v.getHeight(0);
		} catch (Throwable t) {
			return false;
		}
	}

	/** What the terrain's warp pipelines are given as `OrbitalSeamColor` (WarpRender.bind): the picture, or a blank texel. */
	static GpuTextureView view() {
		if (ready()) {
			return dh;
		}
		if (blank == null) {
			blankTex = RenderSystem.getDevice().createTexture("orbital seam blank", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
					GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
			blank = RenderSystem.getDevice().createTextureView(blankTex);
		}
		return blank;
	}

	public static String describe() {
		return "blend " + (on ? "on" : "off") + " ready " + ready() + " picture " + last;
	}
}
