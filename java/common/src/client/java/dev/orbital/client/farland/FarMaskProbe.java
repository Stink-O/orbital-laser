package dev.orbital.client.farland;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Whether the game draws its own land at a chunk (FarMask's probe): the client holds the chunk, it is within the game's circle of chunks
 * (ChunkTrackingView.isInViewDistance, as the game's section graph has it), and every section from the lowest to the highest of its
 * surface (the tops of five of its columns, WORLD_SURFACE, and under water the floor: FLOOR) has a mesh: the game's (`SectionRenderDispatcher.RenderSection`, not
 * UNCOMPILED) or, with Sodium, Sodium's (`SodiumWorldRenderer.isSectionReady`: built). A chunk the client holds with nothing in it (the
 * void, a strike's shaft) counts as drawn: the far land must not stand where the world has nothing. Render thread.
 */
final class FarMaskProbe implements FarMask.Probe {
	/** The columns of a chunk whose tops are read (block offsets in it): the middle and four near the corners. */
	private static final int[][] SPOTS = {{8, 8}, {2, 2}, {13, 2}, {2, 13}, {13, 13}};
	/** At most this many sections a chunk asked about (a cliff's top to its foot: the lowest, the highest and some between). */
	private static final int MAX_SECTIONS = 6;

	private static Boolean sodium;
	private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
	private ClientLevel level;
	private ViewArea view;
	private boolean useSodium;
	private int camCX, camCZ, rd, minY;

	/** Ready for this frame; false if neither the game's sections nor Sodium's can be asked (FarMask then falls back to a guess). */
	boolean begin(int camCX, int camCZ, int rd) {
		Minecraft mc = Minecraft.getInstance();
		level = mc.level;
		if (level == null) {
			return false;
		}
		if (sodium == null) {
			sodium = dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium");
		}
		this.camCX = camCX;
		this.camCZ = camCZ;
		this.rd = rd;
		this.minY = level.getMinY();
		useSodium = sodium && SodiumReady.ok();
		if (useSodium) {
			return true;
		}
		if (sodium) {
			return false; // (Sodium draws the land and can't be asked: the vanilla sections say nothing then)
		}
		view = mc.levelRenderer.viewArea();
		return view != null;
	}

	@Override
	public boolean stillDrawn(int cx, int cz) {
		return ChunkTrackingView.isInViewDistance(camCX, camCZ, rd, cx, cz) && level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) != null;
	}

	/**
	 * The lowest floor under a chunk's water (its five columns' first block that holds no fluid, under their tops), kept for a while: the
	 * sea's surface is meshed before its floor, and over the floor not meshed yet the game drew the sea alone, see-through to the sky, a
	 * pale band round the real chunks over the ocean (farhole, tp-2s/tp-10s): such a chunk is the far land's till its floor is meshed too.
	 * Keyed by chunk; {chunk's identity hash, floor y, when read (ms, low bits)}. Read again after FLOOR_MS or for another chunk object.
	 */
	private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<int[]> floors = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
	private static final int FLOOR_MS = 4000, FLOOR_DEPTH = 96;

	private int floor(LevelChunk c, int cx, int cz, int lo) {
		long key = FarMask.key(cx, cz);
		int id = System.identityHashCode(c), now = (int) System.currentTimeMillis();
		int[] f = floors.get(key);
		if (f != null && f[0] == id && now - f[2] < FLOOR_MS) {
			return Math.min(lo, f[1]);
		}
		if (floors.size() > 20_000) {
			floors.clear();
		}
		int floor = Integer.MAX_VALUE;
		for (int[] s : SPOTS) {
			int y = c.getHeight(Heightmap.Types.WORLD_SURFACE, s[0], s[1]);
			int stop = Math.max(minY, y - FLOOR_DEPTH);
			m.set((cx << 4) + s[0], y, (cz << 4) + s[1]);
			while (y > stop && !c.getFluidState(m).isEmpty()) {
				m.setY(--y);
			}
			floor = Math.min(floor, y);
		}
		floors.put(key, new int[] {id, floor, now});
		return Math.min(lo, floor);
	}

	/** Each held chunk's lowest column top, kept for a while ({chunk's identity hash, lowest top, when read (ms, low bits)}); read again after FLOOR_MS. */
	private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<int[]> lows = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

	/**
	 * The lowest top of a drawn chunk's 256 columns (WORLD_SURFACE: leaves and water count), and under water the floor of its five spots
	 * ({@link #floor}): the far land is sunk to there under it (FarMask.low), so it is behind every block the game drew there and shows only
	 * through a hole in them. FarMask.NO_LOW for a chunk with nothing in it.
	 */
	@Override
	public float low(int cx, int cz) {
		LevelChunk c = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
		if (c == null) {
			return FarMask.NO_LOW;
		}
		long key = FarMask.key(cx, cz);
		int id = System.identityHashCode(c), now = (int) System.currentTimeMillis();
		int[] f = lows.get(key);
		if (f != null && f[0] == id && now - f[2] < FLOOR_MS) {
			return f[1] == Integer.MIN_VALUE ? FarMask.NO_LOW : f[1];
		}
		if (lows.size() > 20_000) {
			lows.clear();
		}
		int lo = Integer.MAX_VALUE;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int top = c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				if (top >= minY) {
					lo = Math.min(lo, top);
				}
			}
		}
		int v = lo == Integer.MAX_VALUE ? Integer.MIN_VALUE : Math.max(minY, floor(c, cx, cz, lo));
		lows.put(key, new int[] {id, v, now});
		return v == Integer.MIN_VALUE ? FarMask.NO_LOW : v;
	}

	@Override
	public boolean drawn(int cx, int cz) {
		if (!ChunkTrackingView.isInViewDistance(camCX, camCZ, rd, cx, cz)) {
			return false;
		}
		LevelChunk c = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
		if (c == null) {
			return false;
		}
		int lo = Integer.MAX_VALUE, next = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (int[] s : SPOTS) {
			int top = c.getHeight(Heightmap.Types.WORLD_SURFACE, s[0], s[1]); // (the top block's y (ChunkAccess's: first air less one); below the floor where there is none)
			if (top >= minY) {
				next = top < lo ? lo : Math.min(next, top);
				lo = Math.min(lo, top);
				hi = Math.max(hi, top);
			}
		}
		if (hi == Integer.MIN_VALUE) {
			return true; // (nothing in it)
		}
		// (one spot down a laser's shaft: its sections are never built while nothing sees into them, and the chunk was taken for one not drawn,
		// the far land over the crater's middle; the others' lowest is asked then)
		lo = next != Integer.MAX_VALUE && next - lo > 40 ? next : Math.max(minY, floor(c, cx, cz, lo));
		int s0 = SectionPos.blockToSectionCoord(lo), s1 = SectionPos.blockToSectionCoord(hi);
		int n = s1 - s0 + 1;
		int step = n <= MAX_SECTIONS ? 1 : (n + MAX_SECTIONS - 2) / (MAX_SECTIONS - 1);
		for (int sy = s0;; sy = Math.min(s1, sy + step)) {
			if (!sectionReady(cx, sy, cz)) {
				return false;
			}
			if (sy >= s1) {
				return true;
			}
		}
	}

	private boolean sectionReady(int cx, int sy, int cz) {
		if (useSodium) {
			return SodiumReady.ready(cx, sy, cz);
		}
		SectionRenderDispatcher.RenderSection s = view.getRenderSectionAt(m.set((cx << 4) + 8, (sy << 4) + 8, (cz << 4) + 8));
		return s != null && s.getSectionNode() == SectionPos.asLong(cx, sy, cz) && s.sectionMesh.get() != CompiledSectionMesh.UNCOMPILED;
	}

	/** For `mcctl farland probe`: what the probe sees at chunk (cx, cz): held, in view, the tops and floor, each section's state. */
	String explain(int cx, int cz) {
		StringBuilder b = new StringBuilder(cx + "," + cz + ":");
		b.append(ChunkTrackingView.isInViewDistance(camCX, camCZ, rd, cx, cz) ? " in" : " out");
		LevelChunk c = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
		if (c == null) {
			return b.append(" not held").toString();
		}
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (int[] s : SPOTS) {
			int top = c.getHeight(Heightmap.Types.WORLD_SURFACE, s[0], s[1]);
			lo = Math.min(lo, top);
			hi = Math.max(hi, top);
		}
		int fl = floor(c, cx, cz, lo);
		b.append(" tops ").append(lo).append("..").append(hi).append(" floor ").append(fl).append(" sections");
		for (int sy = SectionPos.blockToSectionCoord(fl); sy <= SectionPos.blockToSectionCoord(hi); sy++) {
			b.append(' ').append(sy).append(sectionReady(cx, sy, cz) ? "+" : "-");
		}
		return b.append(" drawn ").append(drawn(cx, cz)).toString();
	}
}
