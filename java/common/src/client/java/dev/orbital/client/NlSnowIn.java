package dev.orbital.client;

import dev.orbital.client.fx.Look;
import dev.orbital.naughtylist.NlClock;
import dev.orbital.naughtylist.NlSnow;
import dev.orbital.naughtylist.NlWords;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What the pass needs to draw the snow the last present's front leaves on the land until the real blocks are there (naughtylist.wgsl's
 * nl_lay): which chunks this client has the real snow of, looked at a few a frame, and the light under the open sky. What is
 * drawn stays until they come, however far behind the world's changes run (they are held back while the frames run long), or the strike ends.
 */
final class NlSnowIn {
	/** Chunks looked at a frame, columns looked at in each, and how many of those must have snow. */
	private static final int LOOKS = 48, COLUMNS = 20, ENOUGH = 2;

	private final int bx, by, bz;
	private final byte[] came = new byte[NlWords.CHUNKS * NlWords.CHUNKS];
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private int turn, here;
	private double late;
	private float last;
	private boolean told;

	NlSnowIn(int bx, int by, int bz) {
		this.bx = bx;
		this.by = by;
		this.bz = bz;
	}

	/** This frame's words, straight into the table. */
	void frame(Look.Table a, float t) {
		Minecraft mc = Minecraft.getInstance();
		int[] w = a.words();
		if (mc.level == null || w.length < NlWords.CAME + NlWords.CAMES || t < NlClock.HIT) {
			return;
		}
		float[] l = openSky(mc.gameRenderer.gameRenderState().lightmapRenderState);
		for (int i = 0; i < 3; i++) {
			w[NlWords.SNOWLIT + i] = Float.floatToRawIntBits(l[i]);
		}
		float from = FarCover.from();
		w[NlWords.SNOWHAZE] = Float.floatToRawIntBits(FarCover.hazeColour() + 1f);
		w[NlWords.SNOWHAZE + 1] = Float.floatToRawIntBits(from);
		double down = by - mc.gameRenderer.mainCamera().position().y;
		for (int i = 0; i < NlWords.HAZE_AT.length; i++) {
			w[NlWords.SNOWHAZE + 2 + i] = Float.floatToRawIntBits(FarCover.haze(from + NlWords.HAZE_AT[i], down, 0));
		}
		int lo = Integer.MAX_VALUE, hi = -1;
		for (int k = 0; k < LOOKS; k++) {
			int i = turn;
			turn = (turn + 1) % came.length;
			if (came[i] != 0) {
				continue;
			}
			int cx = (bx >> 4) + i % NlWords.CHUNKS - NlWords.CHUNKS / 2, cz = (bz >> 4) + i / NlWords.CHUNKS - NlWords.CHUNKS / 2;
			double due = NlSnow.due(Math.hypot(cx * 16 + 8 - bx, cz * 16 + 8 - bz));
			if (t < due - 0.6 || !mc.level.getChunkSource().hasChunk(cx, cz)) {
				continue;
			}
			if (!real(mc.level, cx, cz)) {
				continue;
			}
			late = Math.max(late, t - due);
			last = t;
			came[i] = (byte) Math.max(1, Math.min(255, Math.round((t - NlWords.CAME_T0) / NlWords.CAME_DT)));
			w[NlWords.CAME + (i >> 2)] |= (came[i] & 255) << 8 * (i & 3);
			lo = Math.min(lo, i >> 2);
			hi = Math.max(hi, i >> 2);
			here++;
		}
		if (hi >= 0) {
			a.changed(NlWords.CAME + lo, NlWords.CAME + hi + 1);
		}
		if (!told && t > NlClock.LEN - 1) {
			told = true;
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "naughty list, the snow: {} chunks have theirs, the last at {} s, at most {} s past its time; {} loaded within its reach without any", here, last, String.format("%.1f", late), without(mc.level));
		}
	}

	/** For the log: the chunks here, whole within the snow's reach, that never had any. */
	private int without(ClientLevel level) {
		int n = 0;
		for (int i = 0; i < came.length; i++) {
			int cx = (bx >> 4) + i % NlWords.CHUNKS - NlWords.CHUNKS / 2, cz = (bz >> 4) + i / NlWords.CHUNKS - NlWords.CHUNKS / 2;
			n += came[i] == 0 && level.getChunkSource().hasChunk(cx, cz) && Math.hypot(cx * 16 + 8 - bx, cz * 16 + 8 - bz) < 280 ? 1 : 0;
		}
		return n;
	}

	private boolean real(ClientLevel level, int cx, int cz) {
		int n = 0;
		for (int k = 0; k < COLUMNS && n < ENOUGH; k++) {
			// (spread over the chunk evenly, no two in a row)
			int x = (k * 7 + 3) % 16, z = (k * 11 + k / 16 + 5) % 16;
			at.set(cx * 16 + x, 0, cz * 16 + z);
			at.setY(level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - 1);
			BlockState b = level.getBlockState(at);
			n += b.is(Blocks.SNOW) || b.is(Blocks.SNOW_BLOCK) || b.is(Blocks.PACKED_ICE) || b.is(Blocks.BLUE_ICE) ? 1 : 0;
		}
		return n >= ENOUGH;
	}

	/** The game's lightmap (core/lightmap.fsh) where the sky's light is full and no block's reaches. */
	static float[] openSky(LightmapRenderState s) {
		float[] c = new float[3];
		if (s.skyLightColor == null || s.ambientColor == null) {
			return c;
		}
		float most = 0;
		for (int i = 0; i < 3; i++) {
			float night = s.nightVisionColor == null ? 0 : s.nightVisionColor.get(i) * s.nightVisionEffectIntensity;
			float v = Math.max(s.ambientColor.get(i), night) + s.skyLightColor.get(i) * s.skyFactor;
			v += (v * (i == 0 ? 0.7f : 0.6f) - v) * s.bossOverlayWorldDarkening;
			c[i] = Math.max(0, Math.min(1, v - s.darknessEffectScale));
			most = Math.max(most, c[i]);
		}
		if (most > 0) {
			float up = (float) (1 - Math.pow(1 - most, 4)) / most;
			for (int i = 0; i < 3; i++) {
				c[i] *= 1 + (up - 1) * s.brightness;
			}
		}
		return c;
	}
}
