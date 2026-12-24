package dev.orbital.client.warp;

import dev.orbital.OrbitalMod;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBVertexAttribBinding;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;

/**
 * The Fold's far land drawn the Java way (perf loop, `jc16-foldnative`, 2026-12-01): a LOOK-SIMILAR option, ON by default since 2026-12-05 (Option B)
 * (`-Dorbital.fold.native=on`, `mcctl foldnative on|off`), for the owner to judge side by side.
 *
 * As now, every one of Distant Horizons' triangles (5-11 million) goes through the Fold's whole warp each frame, so what a frame costs
 * goes with how much land Distant Horizons has. Here its land is read ONCE, as the Fold's warp comes on (5.5 s), into a height and colour
 * field seen from above (its own buffers drawn again into two textures: its tops, and its water's tops over them), and from then to the
 * warp's end its land is drawn as one fixed grid (a few hundred thousand triangles, fine near the player and coarser out to its reach)
 * whose every vertex takes its height from that field and goes through the SAME `world_warp` (the same generated GLSL, phase by phase, as
 * Distant Horizons' land), and whose every pixel takes its colour and light from the field and goes through the same `world_fragment` and
 * Distant Horizons' own fragment shader (its clip near the real chunks, its noise; its fog, ambient occlusion and anti-aliasing after,
 * as for its own land: the grid is drawn into its picture and depth, in its opaque pass). Distant Horizons' own buffers are not drawn then.
 * The game's own chunks (Sodium's) are untouched: still the real land, warped.
 *
 * What it costs in look: a height field has no walls, overhangs or caves (cliffs become steep slopes, a tree's crown a hump), its colour
 * is one per block near (1 block a texel out to 1,024 blocks from where the player stood, 4 past that), water lies over its floor by
 * the water's alpha in one surface, and land that changes under Distant Horizons during the strike (the crater, past the real chunks)
 * is not seen until the warp ends. There are no cracks: every edge of the grid is shared.
 *
 * Only with Distant Horizons' OpenGL renderer and ARB_vertex_attrib_binding (DhWarp's own conditions); anything missing and it stays off.
 */
public final class FoldNative {
	private FoldNative() {}

	/** The switch (look-similar; on by default since the owner chose Option B, 2026-12-05: `-Dorbital.fold.native=off` as before). */
	public static volatile boolean on = !"off".equals(System.getProperty("orbital.fold.native"));
	/** The grid's density: a cell is max(2, d / K) blocks d from its middle (`-Dorbital.fold.native.k=`, `mcctl foldnative k N`). */
	public static volatile float k = Float.parseFloat(System.getProperty("orbital.fold.native.k", "48"));
	/** Measuring only (`mcctl foldnative lines on`): the grid drawn as lines over Distant Horizons' own warped land, to see they lie together. */
	public static volatile boolean lines;
	/**
	 * Pre-release round (2026-12-05), look-similar, 128 by default (Option B, the owner's choice; -1 off): while the Fold's clock is in [{@link #nearFrom}, {@link #nearTo})
	 * the game's own chunks (Sodium's sections) more than NEAR blocks from the player (across the ground) are not drawn, and the grid
	 * stands in for them from NEAR out (its clip near the real chunks moved there). 0: the whole folding land is the grid (the
	 * Unloading's way: nothing of the real world drawn under the warp); 96-128: the real land kept round the player only.
	 * `-Dorbital.fold.native.near=R`, `mcctl foldnative near R`. Needs FoldNative on. Sodium only (the game's own renderer: as before).
	 */
	public static volatile float near = Float.parseFloat(System.getProperty("orbital.fold.native.near", "128"));
	/**
	 * Its window on the Fold's clock (`-Dorbital.fold.native.window=FROM,TO`, `mcctl foldnative window FROM TO`): from the swell, and
	 * ended a second before the reveal (48.67 s) so Sodium meshes the sections it skipped while the hold still covers them.
	 */
	public static volatile float nearFrom = window(0, 18.45f), nearTo = window(1, 47.5f);
	/**
	 * The grid's slopes shaded by their facing (pre-release round; `-Dorbital.fold.native.shade=off`, `mcctl foldnative shade off`: as
	 * jc16-foldnative drew them, every slope as bright as a top).
	 */
	public static volatile boolean shade = !"off".equals(System.getProperty("orbital.fold.native.shade"));
	/**
	 * The grid stands in for Distant Horizons' land only within the window too (`-Dorbital.fold.native.grid=window`, `mcctl foldnative
	 * grid window|whole`), Distant Horizons' own land before and after it as now: the ripples' drop at the target and the land after the
	 * reveal are then its own (a height field drew the drop as a spike, and can't show what changed under it). Default `window` (Option
	 * B); `whole`: from the warp's first frame to its end, as jc16-foldnative.
	 */
	public static volatile boolean gridInWindow = !"whole".equals(System.getProperty("orbital.fold.native.grid"));
	/** The cut this frame (-1 none), read by Sodium's culling threads (SodiumViewportMixin). */
	private static volatile float cutNow = -1f;

	/**
	 * Fold round 2 (`fd2-early`, 2026-12-05), look-similar, ON by default (the owner 2026-12-06): the grid and the cut from the warp's first frames (the
	 * ripples, the drop) instead of from the swell, with the real land kept round the target while the drop and the ripples work there
	 * (`keep`), where a height field can't draw them (the spike, fold.md). `-Dorbital.fold.native.early=on`, `mcctl foldnative early on`.
	 */
	// (on by default since 2026-12-06; since Fold round 2's `auto` (2026-12-06) decided by FoldAuto for each
	// strike: FOLD SMOOTHING AUTO|ON|OFF, `-Dorbital.fold.native.early=auto|on|off`; this reads whether it is on for this strike now)
	static boolean early() {
		return FoldAuto.zone();
	}
	/**
	 * The real land kept round the target until {@link #keepTo} with {@link #early}: Distant Horizons' own sections and Sodium's within
	 * KEEP blocks of the target (across the ground), the grid only past it. Negative: worked out from the drop's size, as the warp's
	 * own reach of its pull (14 R, R = clamp(0.05 d, 5, 15), d the player's distance at the fire) and 16 more, at least {@link #KEEP_MIN}
	 * (the ripples' steep middle). 0: none kept.
	 * `-Dorbital.fold.native.keep=R`, `mcctl foldnative keep R`.
	 */
	public static volatile float keep = Float.parseFloat(System.getProperty("orbital.fold.native.keep", "-1"));
	/**
	 * When the kept land hands over to the grid (the warp's clock): by 16 s the ripples have died away (fw_ripple's fade ends at FW_TEAR)
	 * and the neck and pull ended at 10.3, so the land at the target lies as the field has it. Distant Horizons' land is dithered out over
	 * {@link #KEEP_FADE} s before it; Sodium's sections in the zone go at once. `-Dorbital.fold.native.keepto=T`, `mcctl foldnative keepto T`.
	 */
	public static volatile float keepTo = Float.parseFloat(System.getProperty("orbital.fold.native.keepto", "16"));
	static final float KEEP_FADE = 1.0f;
	/**
	 * The zone's least radius: fw_ripple's groups don't scale with the drop (their size is the target's distance alone), and they stand
	 * up steepest within ~200 blocks of it (FoldCull.rip: up to ~50 blocks within 20, ~20 at 100, ~13 at 150), which a field draws as
	 * stretched streaks where Distant Horizons' blocks show their sides.
	 */
	static final float KEEP_MIN = 240f;
	/** The zone this frame (camera-relative target x, z, radius, Distant Horizons' share 0..1; radius 0: none), and whether Sodium's sections in it stay. */
	private static volatile float keepX, keepZ, keepR, keepK;
	/** FoldAuto's share of Distant Horizons' land outside the zone (1 all its own, 0 all the grid's): handing over between the two, else 0. */
	private static volatile float keepO;
	private static volatile boolean keepSodium;

	private static float window(int i, float or) {
		String[] a = System.getProperty("orbital.fold.native.window", "").split(",");
		return i < a.length && !a[i].isBlank() ? Float.parseFloat(a[i].trim()) : or;
	}

	/** How far from the player Sodium's sections are drawn this frame, blocks across the ground; negative: as ever. */
	public static float sodiumCut() {
		return cutNow;
	}

	/**
	 * Whether a box (its middle `dx`, `dz` from the camera, its half width `half`) lies wholly past the cut (2), across it (1) or
	 * within it, or no cut is on (0). Sodium's culling threads.
	 */
	public static int pastCut(double dx, double dz, double half) {
		float c = cutNow;
		if (c < 0f) {
			return 0;
		}
		double ax = Math.max(Math.abs(dx) - half, 0.0), az = Math.max(Math.abs(dz) - half, 0.0);
		double fx = Math.abs(dx) + half, fz = Math.abs(dz) + half;
		int past = ax * ax + az * az > (double) c * c ? 2 : fx * fx + fz * fz > (double) c * c ? 1 : 0;
		if (past != 0 && lacksLand(dx, dz, half)) {
			return 0; // (Fold round 2, `blend`: the field has no land under it (fresh land): the real land is kept there)
		}
		float r = keepR;
		if (past != 0 && r > 0f && keepSodium) {
			// (`early`: the real land kept round the target while the drop works there)
			double ox = dx - keepX, oz = dz - keepZ;
			double nx = Math.max(Math.abs(ox) - half, 0.0), nz = Math.max(Math.abs(oz) - half, 0.0);
			if (nx * nx + nz * nz < (double) r * r) {
				double gx = Math.abs(ox) + half, gz = Math.abs(oz) + half;
				return gx * gx + gz * gz < (double) r * r ? 0 : 1;
			}
		}
		return past;
	}

	private static void setCut(float c) {
		if (c != cutNow) {
			cutNow = c;
			WorldWarp.recull();
		}
	}

	/** The field's size, texels a side, and the fine level's half width, blocks (1 block a texel). */
	static final int RES = 2048;
	static final float FINE_HALF = 1024f;
	/**
	 * The field's textures' size this Fold, texels a side: {@link #RES} for Distant Horizons' land; {@link FoldFar#RES_FAR} for the far
	 * land's (`nodh`, Fold round 2: its finest cells are 4 blocks, so 4 blocks a texel loses nothing and the field is 1/16 the memory).
	 */
	static int res = RES;
	/** The heights the field can hold (world y), and its "nothing there" height. */
	static final float Y_MIN = -128f, Y_RANGE = 640f;

	private enum St { IDLE, RECORD, READY, FAILED }

	private static St st = St.IDLE;
	private static String why = "";
	private static int passIndex;
	/** Whether the grid stands in for Distant Horizons' land this frame (DhWarp's culling then keeps none of its sections). */
	private static boolean drawing;
	/** Whether this frame's sections are all kept and recorded as they draw. */
	private static boolean recording;

	// ---- what Distant Horizons drew in the recorded frame ----
	private static final List<long[]> REC = new ArrayList<>();
	private static double offX, offY, offZ;
	private static int atlas;
	/** The field's middle (world x, z: where the player stood at the capture, on a 16-block grid) and its coarse level's half width. */
	private static double capX, capZ;
	private static float coarseHalf;
	private static long tris;
	private static float capMs;

	/** A level of the field. */
	private static final class Level {
		int fboA, fboW, fboH, cA, lA, dA, cW, lW, dW, h, tA;
		float half;
	}

	private static final Level[] LEVELS = {new Level(), new Level()};
	private static int capProg, resProg, capVao, resVao;
	private static int cuOff, cuScale, cuAtlas, cuWater, ruA, ruW, ruScale;

	// ---- the grid ----
	private static int gridVao, gridVbo, gridIbo, gridIdx;
	/**
	 * The grid's indices in two runs (`nodh`): first the cells within {@link #FAR_SPLIT} blocks of the target, then those wholly past it,
	 * which the ripples' lighter `foldfar` draws the same (FoldFar; DhWarp.far does the same for Distant Horizons' buffers). Without the
	 * split (Distant Horizons' grid: 0) all of them are in the first run.
	 */
	private static int gridNear, gridSplit;
	/** build_warp.py's FOLD_FAR (DhWarp.FAR): land wholly this far from the target is drawn by `foldfar` as by `foldripple`. */
	static final float FAR_SPLIT = 650f;
	private static float gridK = -1f, gridHalf = -1f, gridTx, gridTz;
	/** The Fold's target from the field's middle, blocks, as the land was read (the grid is finest there too). */
	private static float tgtX, tgtZ;

	/**
	 * Each frame Distant Horizons draws, before it (DhWarp.frame): `bound` whether a warp program is bound now, `fold` whether it is the
	 * Fold's, `gridReady` whether the grid's program for the same warp is built (else its own land draws this frame, as ever).
	 */
	static void frame(boolean bound, boolean fold, boolean gridReady) {
		frames++;
		coveragePoll();
		Vec3 camNow = Minecraft.getInstance().gameRenderer.mainCamera().position();
		camX = camNow.x;
		camZ = camNow.z;
		passIndex = 0;
		recording = false;
		drawing = false;
		refreshing = false;
		hideDh = false;
		if (on && fold && readAheadOn && st == St.IDLE && prep < PREP_STEPS) {
			float t = WorldWarp.params()[3];
			if (t >= READ_AT - 1.2f && t < READ_AT) {
				prepare();
			}
		}
		if (on && fold && !bound && st == St.READY) {
			// (read ahead, in the drop's quiet second (readAhead): kept for the warp, which comes on at 5.5 s)
			setCut(-1f);
			keepR = 0f;
			noSeam();
			return;
		}
		if (!on || !fold || !bound) {
			if (st != St.IDLE && st != St.FAILED || (!fold && st == St.FAILED)) {
				st = St.IDLE;
			}
			if (!on || !fold) {
				// (the Fold's warp over: its field goes back to the card, ~277 MB at 2048 texels a side; made again, and captured
				// again, by the next Fold, as after IDLE it always is)
				freeField();
				prep = 0;
				refreshNext = 0;
				afterFrom = Float.NaN;
			}
			setCut(-1f);
			keepR = 0f;
			noSeam();
			return;
		}
		switch (st) {
			case IDLE -> {
				// (the first frame of the warp: every section kept, each recorded as it draws; read into the field after this frame)
				REC.clear();
				atlas = 0;
				recording = true;
				st = St.RECORD;
			}
			case RECORD -> {
				// (the capture didn't happen: Distant Horizons drew no pass)
				st = St.FAILED;
				why = "no pass drawn in the recorded frame";
			}
			case READY -> {
				drawing = gridReady && (!gridInWindow || inWindow());
				float t = WorldWarp.params()[3];
				if (t < dev.orbital.fold.FdGeo.FD_REVEAL) {
					// (an earlier clock, a new strike or `/orbital skip` back: the after-reveal reads start again)
					refreshNext = 0;
					afterFrom = Float.NaN;
				}
				if (gridReady && afterGridAt(t)) {
					boolean standing = !Float.isNaN(afterFrom);
					if (refreshNext < refreshAt.length && t >= refreshAt[refreshNext]) {
						// (a read: every section of Distant Horizons' land kept and recorded as it draws, read into the field after the frame;
						// shown as ever before the grid has taken over, hidden under the grid's last field after)
						while (refreshNext + 1 < refreshAt.length && t >= refreshAt[refreshNext + 1]) {
							refreshNext++;
						}
						refreshNext++;
						REC.clear();
						recording = true;
						refreshing = true;
						hideDh = standing;
						drawing = standing;
					} else {
						drawing = standing;
					}
				}
			}
			default -> {
			}
		}
		zone();
		seam();
	}

	/**
	 * Fold round 2 (`fd2-early`, from the `drop` agent's finding): the field is read ahead, at the Fold's clock {@link #READ_AT} (the drop's
	 * quiet second), with the warp's program bound to Distant Horizons for that one frame and every bit of the warp's work switched off
	 * (DhWarp: `orbPlain` 1, 1: its own land as its own shader draws it), and kept for 5.5 s, when the warp comes on. Read at 5.5 s the
	 * read (~10-21 ms on the render thread) and the warp programs' first real draw fell on the same frames (66-69 ms). Skipped past 3.6 s
	 * (`/orbital skip`), it is read as before, as the warp comes on. `-Dorbital.fold.native.readahead=off`, `mcctl foldnative readahead off`.
	 */
	public static volatile boolean readAheadOn = !"off".equals(System.getProperty("orbital.fold.native.readahead"));
	static final float READ_AT = 3.6f;

	/** Whether this frame is the one to read the field ahead in (DhWarp binds the warp's program, plain, for it). */
	static boolean readAhead() {
		if (!on || !readAheadOn || st != St.IDLE) {
			return false;
		}
		float t = WorldWarp.params()[3];
		return t >= READ_AT && t < 5.4f;
	}

	/**
	 * Fold round 2, `after`: the grid stands in for Distant Horizons' land until the reveal (FdGeo.FD_REVEAL, 48.67 s), not only until the
	 * cut's end (47.5 s, when Sodium's sections past `near` come back to be meshed under the hold). Between the two its land was drawn whole
	 * (the slams move all of it: nothing culled, the backs drawn), 48-49 ms of a 74-76 ms frame; the grid is ~9. What is on screen then is
	 * the hold's old land, which the grid holds too. `-Dorbital.fold.native.gridto=47.5` (or `mcctl foldnative gridto 47.5`): as before.
	 */
	public static volatile float gridTo = Float.parseFloat(System.getProperty("orbital.fold.native.gridto", String.valueOf(dev.orbital.fold.FdGeo.FD_REVEAL)));

	/**
	 * Fold round 2, `after`, look-similar, OFF by default: after the reveal to the warp's end, the grid stands in for Distant Horizons' land
	 * past AFTER blocks from the target (the land the Fold changes ends at ~410: its land's read), its own land within it, dithered at the
	 * edge (the zone's machinery, `early`'s, the other way round). `-Dorbital.fold.native.after=R`, `mcctl foldnative after R` (-1 off).
	 */
	public static volatile float after = Float.parseFloat(System.getProperty("orbital.fold.native.after", "-1"));

	private static boolean afterNow(float t) {
		return !farMode && after > 0f && t >= Math.max(nearTo, gridTo) && t < dev.orbital.fold.FdGeo.FD_WARP_END;
	}

	// ---- the grid after the reveal from a fresh field (Fold round 2, `blend`, part 2) --------------------------------------------
	// After the reveal (48.7 s) to the warp's end (56.7) Distant Horizons' own land drew through the after-reveal warp: 17-37 ms of a
	// 27-54 ms frame (after.md), its worst stretch. Its land then holds the crater (carve's DhLod hands it the carved chunks as they settle),
	// which the field read at 3.6 s does not. So the field is read again from Distant Horizons' land after the reveal: first at
	// REFRESH[0], in a frame it draws all of its land anyway (the slams' last second: nothing culled), its land shown as ever and
	// recorded; from then the grid stands in for it (Distant Horizons' land dithered out over FADE s, as every handover). Then again at
	// each later REFRESH time, in a frame where Distant Horizons' buffers are drawn but hidden (`orbPlain.w`: every vertex sent off the
	// screen, the warp's work off) and the grid shows its last field, so the crater keeps up with what Distant Horizons is given. The field's
	// middle and the grid stay as they were (no grid built again). Sodium's land is not cut after 47.5 s (its sections skipped under the
	// cut are meshed under the hold), so the grid lies past Sodium's land with Distant Horizons' own clip there, as its land did.

	/** The switch (look-similar; `-Dorbital.fold.native.aftergrid=on|off`, `mcctl foldnative aftergrid on|off`). */
	public static volatile boolean afterGrid = !"off".equals(System.getProperty("orbital.fold.native.aftergrid"));
	/** When the field is read again after the reveal (the warp's clock): `-Dorbital.fold.native.refresh=T,T,...`, `mcctl foldnative refresh T,T,...`. */
	public static volatile float[] refreshAt = times(System.getProperty("orbital.fold.native.refresh", "48.8,50.3,51.8,53.3,54.8"));
	/** Distant Horizons' land handed over to the grid over this long after the first read (s; `-Dorbital.fold.native.refreshfade=`). */
	public static volatile float refreshFade = Float.parseFloat(System.getProperty("orbital.fold.native.refreshfade", "0.75"));
	/** The next of {@link #refreshAt} to read at; when the grid took over after the reveal (NaN: not yet); this frame a read's. */
	private static int refreshNext;
	private static float afterFrom = Float.NaN;
	private static boolean refreshing, hideDh;
	private static int refreshes;
	private static float refreshMs;

	public static float[] times(String s) {
		String[] a = s.split(",");
		java.util.List<Float> l = new ArrayList<>();
		for (String x : a) {
			if (!x.isBlank()) {
				l.add(Float.parseFloat(x.trim()));
			}
		}
		float[] f = new float[l.size()];
		for (int i = 0; i < f.length; i++) {
			f[i] = l.get(i);
		}
		java.util.Arrays.sort(f);
		return f;
	}

	/** Whether the after-reveal grid is on for the warp's clock `t` (on, Distant Horizons' field, between the reveal and the warp's end). */
	private static boolean afterGridAt(float t) {
		return afterGrid && !farMode && after <= 0f && t >= dev.orbital.fold.FdGeo.FD_REVEAL && t < dev.orbital.fold.FdGeo.FD_WARP_END;
	}

	/** Whether Distant Horizons' land is drawn but hidden this frame (a later read after the reveal): DhWarpProgram's and DhBlazeWarp's orbPlain.w. */
	static boolean hidingDh() {
		return hideDh;
	}

	/** Whether the grid is drawn now: Option B's window, and before it whatever FoldAuto wants (FOLD SMOOTHING: the early grid, or a handover). */
	private static boolean inWindow() {
		float t = WorldWarp.params()[3];
		return t < Math.max(nearTo, gridTo) && (t >= nearFrom || FoldAuto.gridEarly(t)) || afterNow(t);
	}

	/** Whether Sodium's sections past {@link #near} are cut now: Option B's window, and before it if FoldAuto cuts them early. */
	private static boolean cutWindow() {
		float t = WorldWarp.params()[3];
		return t < nearTo && (t >= nearFrom || FoldAuto.cutEarly());
	}

	// ---- the seam between Sodium's real land and the grid (Fold round 2, `after`, NeoForge, 2026-12-06) ----------
	// The change to the grid was sudden, and flying high left an empty circle under the player. The grid now begins where Sodium's land may thin
	// out (the band's inner edge), and Sodium's land past that thins out column by column (WarpShaders' orbSeam, a hash of the block's
	// column) to nothing at the band's outer edge, so the two meet in a band where both draw, not at an edge; the grid leaves out only what
	// Sodium really draws there, by Sodium's own test (its sections within its search distance across the ground AND up and down: flying
	// higher than that over the land, Sodium draws nothing under the player, and the grid did not either). As the grid comes in (or goes),
	// the band sweeps in from Sodium's reach to `near` with Distant Horizons' own handover (FoldAuto.share), and Sodium's sections past
	// `near` are cut only once it has (no pop).

	/**
	 * The band's width, blocks (`-Dorbital.fold.native.band=`, `mcctl foldnative band N [OUT]`; 0: an edge at `near` + {@link #bandOut}).
	 * Fold round 2, `blend` (more gradual): 56, from 96 to 152 (Sodium's land reaching as far as with `after`'s 24-block band,
	 * 128 to 152), crossfaded (FoldBlend); `after`'s was 24 past `near`.
	 */
	public static volatile float band = Float.parseFloat(System.getProperty("orbital.fold.native.band", "56"));
	/** The band's outer edge past `near`, blocks (`-Dorbital.fold.native.bandout=`): Sodium's sections are cut past it. 24 as with `after`. */
	public static volatile float bandOut = Float.parseFloat(System.getProperty("orbital.fold.native.bandout", "24"));
	/** Sodium's search distance (its render distance, or its fog's cull distance: RenderSectionManager.getSearchDistance), blocks; 0 unknown. */
	public static volatile float sodiumReach;
	/** The band this frame (blocks across the ground from the camera; out 0: none), and Sodium's share of the land past `near` (1 all of it). */
	private static volatile float seamIn, seamOut, seamShare = 1f;

	private static void noSeam() {
		seamIn = 0f;
		seamOut = 0f;
		seamShare = 1f;
	}

	/** Sodium's share of the land past `near` now: none in Option B's window, else as Distant Horizons' (FoldAuto: its handovers, ON's fade in, the swell's). */
	private static float sodiumShare(float t) {
		if (t >= nearTo) {
			return 1f;
		}
		if (t >= nearFrom) {
			return 0f;
		}
		return FoldAuto.share(t);
	}

	/** The band and the cut from this frame's state (after zone()). */
	private static void seam() {
		float t = WorldWarp.params()[3];
		float s = drawing && !lines && near >= 0f ? sodiumShare(t) : 1f;
		if (s >= 1f) {
			noSeam();
			setCut(-1f);
			return;
		}
		float reach = sodiumReach > 0f ? sodiumReach : Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f;
		// (the band lies past `near`: the real land is kept whole to `near` as before, and thins out to nothing over the band past it;
		// Sodium's sections are cut past the band's outer edge)
		float b = Math.max(band, 0f);
		float o = Math.max(bandOut, 0f);
		float out = near + o + (Math.max(reach + 16f + o, near + o) - near - o) * s;
		seamOut = out;
		seamIn = Math.max(out - Math.max(b, 0.01f), 0.001f); // (an edge for band 0: smoothstep of equal edges is undefined)
		seamShare = s;
		setCut(s <= 0f ? near + o : -1f);
	}

	// ---- where the field holds land (Fold round 2, `blend`: the owner's hole, fired on fresh land) ---------------------------------------
	// The owner teleported to fresh land and fired within a minute: Distant Horizons hadn't built its land round him yet when the field was read
	// (3.6 s), so the grid had nothing to draw there (it leaves out what holds no land, as Distant Horizons does), while Sodium's sections
	// past `near` were cut and the band faded what was left: a round hole of sky round the player, as wide as the land missing. Now, as the
	// field is read (and read again), which of its 16-block cells hold land is read back (its first level, from a mip level 16 blocks a
	// texel); Sodium's sections over cells without land are not cut, and the band leaves the real land whole there (OrbitalFieldHas).

	/** Cells a side (16 blocks each, over the field's first level: 2 x FINE_HALF), and the coarser any-missing map (64 blocks a cell). */
	static final int COV = 128, COV4 = 32;
	/** `-Dorbital.fold.native.coverage=off` (`mcctl foldnative coverage off`): cut and faded whatever the field holds, as before. */
	public static volatile boolean coverageOn = !"off".equals(System.getProperty("orbital.fold.native.coverage"));
	private static volatile byte[] cov, cov4;
	private static volatile double covX0, covZ0;
	private static volatile double camX, camZ;
	private static int covMissing;
	private static com.mojang.renderpearl.api.textures.GpuTexture covTex;
	private static com.mojang.renderpearl.api.textures.GpuTextureView covView, covBlankView;

	/** Reads which of the field's cells hold land, after a read. Render thread, outside any pass of the game's. */
	/**
	 * Measuring only (`-Dorbital.fold.native.debughole=R`, `mcctl foldnative debughole R`): after each read the field's land within R blocks
	 * (a square) of where the player stood is cleared, as if Distant Horizons had none there yet (the owner's fresh land), to show what the
	 * player sees then. 0: off.
	 */
	public static volatile float debugHole = Float.parseFloat(System.getProperty("orbital.fold.native.debughole", "0"));

	static void coverage() {
		if (debugHole > 0f && !farMode && (GL.getCapabilities().OpenGL44 || GL.getCapabilities().GL_ARB_clear_texture)) {
			Level l = LEVELS[0];
			int r = Math.round(debugHole * res / (2f * FINE_HALF)), mid = res / 2;
			int x0 = Math.max(0, mid - r), w = Math.min(res, mid + r) - x0;
			for (int t : new int[] {l.cA, l.cW}) {
				org.lwjgl.opengl.GL44C.glClearTexSubImage(t, 0, x0, x0, 0, w, w, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
			}
			int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			for (int t : new int[] {l.cA, l.cW}) {
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t);
				GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
			}
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
		}
		try {
			Level l = LEVELS[0];
			int lvl = Integer.numberOfTrailingZeros(Math.max(1, res / COV));
			int lw = Math.max(1, res >> lvl);
			if (lw != COV || l.cA == 0 || l.cW == 0) {
				throw new IllegalStateException("the field's level " + lvl + " is " + lw + " a side, not " + COV);
			}
			// (read back into a buffer of the card's and taken up a frame or more later (coveragePoll), once the card has done it: a plain
			// read-back made the render thread wait for the card, 20-40 ms on each read after the reveal (wA1))
			if (covPbo == 0) {
				covPbo = GL15C.glGenBuffers();
				int was = GL11C.glGetInteger(0x88ED);
				GL15C.glBindBuffer(0x88EB, covPbo);
				GL15C.glBufferData(0x88EB, 2L * COV * COV * 4, GL15C.GL_STREAM_READ);
				GL15C.glBindBuffer(0x88EB, was);
			}
			int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			int pack = GL11C.glGetInteger(0x88ED); // (GL_PIXEL_PACK_BUFFER_BINDING)
			GL15C.glBindBuffer(0x88EB, covPbo);
			// (every pack setting as a plain read wants it, put back after: a row length left set by the game's own read-back (a screenshot)
			// made the read write past its buffer (kG4: the JVM stopped with "refcount has gone to zero"))
			int align = GL11C.glGetInteger(GL11C.GL_PACK_ALIGNMENT), rowLen = GL11C.glGetInteger(GL11C.GL_PACK_ROW_LENGTH),
					skipR = GL11C.glGetInteger(GL11C.GL_PACK_SKIP_ROWS), skipP = GL11C.glGetInteger(GL11C.GL_PACK_SKIP_PIXELS);
			GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
			GL11C.glPixelStorei(GL11C.GL_PACK_ROW_LENGTH, 0);
			GL11C.glPixelStorei(GL11C.GL_PACK_SKIP_ROWS, 0);
			GL11C.glPixelStorei(GL11C.GL_PACK_SKIP_PIXELS, 0);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, l.cA);
			GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, lvl, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, 0L);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, l.cW);
			GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, lvl, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (long) COV * COV * 4);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
			GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, align);
			GL11C.glPixelStorei(GL11C.GL_PACK_ROW_LENGTH, rowLen);
			GL11C.glPixelStorei(GL11C.GL_PACK_SKIP_ROWS, skipR);
			GL11C.glPixelStorei(GL11C.GL_PACK_SKIP_PIXELS, skipP);
			GL15C.glBindBuffer(0x88EB, pack);
			if (covFence != 0L) {
				org.lwjgl.opengl.GL32C.glDeleteSync(covFence);
			}
			covFence = org.lwjgl.opengl.GL32C.glFenceSync(org.lwjgl.opengl.GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
			covPendX = capX - FINE_HALF;
			covPendZ = capZ - FINE_HALF;
		} catch (Throwable t) {
			cov = null;
			cov4 = null;
			OrbitalMod.LOGGER.warn("orbital: where the Fold's field holds land could not be read back ({}): cut as before", t.toString());
		}
	}

	private static int covPbo;
	private static long covFence;
	private static double covPendX, covPendZ;

	/** Each frame (render thread, outside any pass of the game's): a read-back the card has finished taken up. */
	private static void coveragePoll() {
		if (covFence == 0L) {
			return;
		}
		int st = org.lwjgl.opengl.GL32C.glClientWaitSync(covFence, 0, 0L);
		if (st != org.lwjgl.opengl.GL32C.GL_ALREADY_SIGNALED && st != org.lwjgl.opengl.GL32C.GL_CONDITION_SATISFIED) {
			return;
		}
		org.lwjgl.opengl.GL32C.glDeleteSync(covFence);
		covFence = 0L;
		try {
			int pack = GL11C.glGetInteger(0x88ED);
			GL15C.glBindBuffer(0x88EB, covPbo);
			java.nio.ByteBuffer m = GL30C.glMapBufferRange(0x88EB, 0L, 2L * COV * COV * 4, GL30C.GL_MAP_READ_BIT);
			byte[] c = new byte[COV * COV], c4 = new byte[COV4 * COV4];
			int missing = 0;
			if (m != null) {
				int wo = COV * COV * 4;
				for (int i = 0; i < COV * COV; i++) {
					boolean has = (m.get(i * 4 + 3) & 0xFF) > 64 || (m.get(wo + i * 4 + 3) & 0xFF) > 3;
					c[i] = (byte) (has ? 255 : 0);
					if (!has) {
						missing++;
						int x = (i % COV) / (COV / COV4), z = (i / COV) / (COV / COV4);
						c4[z * COV4 + x] = 1;
					}
				}
				GL15C.glUnmapBuffer(0x88EB);
			}
			GL15C.glBindBuffer(0x88EB, pack);
			if (m == null) {
				return;
			}
			covX0 = covPendX;
			covZ0 = covPendZ;
			// (put on the card now: outside any render pass of the game's (DH's frame begins; never inside one, where the game refuses a
			// write: kG2 "Close the existing render pass"))
			var gd = com.mojang.blaze3d.systems.RenderSystem.getDevice();
			if (covTex == null) {
				covTex = gd.createTexture("orbital fold field cells", 1 | 4, com.mojang.renderpearl.api.GpuFormat.R8_UNORM, COV, COV, 1, 1);
				covView = gd.createTextureView(covTex);
			}
			java.nio.ByteBuffer up = BufferUtils.createByteBuffer(COV * COV);
			up.put(c).flip();
			gd.createCommandEncoder().writeToTexture(covTex, up, 0, 0, 0, 0, COV, COV);
			cov4 = c4;
			cov = c;
			if (missing > 0 && missing != covMissing) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldNative: the field has no land under {} of its {} cells of 16 blocks near the player: the real land is kept there", missing, COV * COV);
			}
			covMissing = missing;
			WorldWarp.recull();
		} catch (Throwable t) {
			cov = null;
			cov4 = null;
			OrbitalMod.LOGGER.warn("orbital: where the Fold's field holds land could not be taken up ({}): cut as before", t.toString());
		}
	}

	/** Whether a box (middle dx, dz from the camera, half width) lies over a cell of the field without land (Sodium's culling threads). */
	static boolean lacksLand(double dx, double dz, double half) {
		byte[] c = cov, c4 = cov4;
		if (c == null || covMissing == 0 || !coverageOn) {
			return false;
		}
		double x0 = camX + dx - half - covX0, x1 = camX + dx + half - covX0, z0 = camZ + dz - half - covZ0, z1 = camZ + dz + half - covZ0;
		double size = 2.0 * FINE_HALF;
		if (x1 < 0 || z1 < 0 || x0 >= size || z0 >= size) {
			return false;
		}
		int cell = half >= 32 ? 64 : 16, n = half >= 32 ? COV4 : COV;
		byte[] m = half >= 32 ? c4 : c;
		int ix0 = (int) Math.max(0, Math.floor(x0 / cell)), ix1 = (int) Math.min(n - 1, Math.floor(x1 / cell));
		int iz0 = (int) Math.max(0, Math.floor(z0 / cell)), iz1 = (int) Math.min(n - 1, Math.floor(z1 / cell));
		for (int z = iz0; z <= iz1; z++) {
			for (int x = ix0; x <= ix1; x++) {
				byte v = m[z * n + x];
				if (half >= 32 ? v != 0 : v == 0) {
					return true;
				}
			}
		}
		return false;
	}

	/** For the terrain's warp block (WarpRender.write): the field's corner from the camera, 1 / its size, 1 when its cells are known. */
	public static float[] fieldHasNow() {
		if (cov == null || covMissing == 0 || !coverageOn || seamOut <= 0f || !"fold".equals(WorldWarp.source())) {
			return new float[4];
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		return new float[] {(float) (covX0 - cam.x), (float) (covZ0 - cam.z), 1f / (2f * FINE_HALF), 1f};
	}

	/** The cells as a texture for the terrain's warp pipelines (OrbitalFieldHas): put on the card when they change; a blank texel before. */
	static com.mojang.renderpearl.api.textures.GpuTextureView fieldHasView() {
		var gd = com.mojang.blaze3d.systems.RenderSystem.getDevice();
		if (covView != null) {
			return covView;
		}
		if (covBlankView == null) {
			covBlankView = gd.createTextureView(gd.createTexture("orbital fold field cells blank", 1 | 4, com.mojang.renderpearl.api.GpuFormat.R8_UNORM, 1, 1, 1, 1));
		}
		return covBlankView;
	}

	/** The band's outer edge this frame (blocks; 0: no band), for DhColor. */
	static float seamOutNow() {
		return seamOut;
	}

	/** Whether the grid's own band edge stands in for Distant Horizons' clip near the real chunks (DhWarp, DhBlazeWarp: its clip off then). */
	static boolean ownsClip() {
		return seamOut > 0f;
	}

	/** For the terrain's warp block (WarpRender.write): the band (in, out; out 0: none) and the zone Sodium keeps (x, z from the camera, radius, its share). */
	public static float[] seamNow() {
		if (seamOut <= 0f || !"fold".equals(WorldWarp.source())) {
			return new float[8];
		}
		boolean z = keepSodium && keepR > 0f;
		// (z: 1 the band crossfaded into Distant Horizons' picture (FoldBlend), 0 its columns dropped as before)
		return new float[] {seamIn, seamOut, FoldBlend.ready() ? 1f : 0f, FoldBlend.ready() && FoldBlend.farLand() ? 1f : 0f, z ? keepX : 0f, z ? keepZ : 0f, z ? keepR : 0f, z ? keepK : 0f};
	}

	/** This frame's zone round the target (`early`, `keep`), read by Sodium's culling threads, Distant Horizons' culling and the programs. */
	private static void zone() {
		float[] p = WorldWarp.params();
		float t = p[3];
		float r = keep;
		if (r < 0f) {
			float d = (float) Math.hypot(p[12] - p[0], p[14] - p[2]);
			r = Math.max(14f * Math.max(5f, Math.min(15f, d * 0.05f)) + 16f, KEEP_MIN);
		}
		boolean in = early() && drawing && !lines && r > 0f && t < keepTo;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		keepX = (float) (p[0] - cam.x);
		keepZ = (float) (p[2] - cam.z);
		keepK = in ? Math.min(Math.max((keepTo - t) / KEEP_FADE, 0f), 1f) : 0f;
		// (FoldAuto: Distant Horizons' share outside the zone while it hands over to the grid or back; 0 under Option B's window and with ON)
		keepO = drawing && !lines && !farMode && t < nearFrom ? FoldAuto.share(t) : 0f;
		if (drawing && !lines && !refreshing && afterGridAt(t) && !Float.isNaN(afterFrom) && refreshFade > 0f && t < afterFrom + refreshFade) {
			// (the after-reveal grid coming in: Distant Horizons' land dithered out over refreshFade s, on the noise its programs share)
			keepO = Math.min(Math.max(1f - (t - afterFrom) / refreshFade, 0f), 1f);
		}
		float endAt = dev.orbital.fold.FdGeo.FD_WARP_END - refreshFade;
		if (drawing && !lines && !refreshing && afterGridAt(t) && !Float.isNaN(afterFrom) && refreshFade > 0f && t >= endAt) {
			// (and handed back over the last refreshFade s before the warp's end, so its land doesn't swap in on one frame (cA1: the picture
			// changed from 55 to 56 s with the grid, not without it))
			keepO = Math.max(keepO, Math.min(Math.max((t - endAt) / refreshFade, 0f), 1f));
		}
		boolean sodium = in && near >= 0f;
		float was = keepR;
		keepR = in ? r : keepO > 0f ? 0.001f : 0f;
		if (afterNow(t) && drawing && !lines) {
			// (`after`: Distant Horizons' own land within the zone, where the crater is (DhLod hands it the carved chunks), the grid past it)
			keepR = after;
			keepK = 1f;
			keepO = 0f;
		}
		if (sodium != keepSodium || sodium && r != was) {
			keepSodium = sodium;
			WorldWarp.recull();
		}
	}

	/** Whether the box (world x, z of its corner, its width) reaches into the zone kept round the target. */
	private static boolean inZone(double x0, double z0, double w) {
		float r = keepR;
		if (r <= 0f) {
			return false;
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double tx = keepX + cam.x, tz = keepZ + cam.z;
		double dx = Math.max(Math.max(x0 - tx, tx - (x0 + w)), 0.0), dz = Math.max(Math.max(z0 - tz, tz - (z0 + w)), 0.0);
		return dx * dx + dz * dz < (double) r * r;
	}

	/** Distant Horizons' own programs (the ripples'): the zone it draws in (camera-relative x, z, radius, its share); radius 0 none. */
	static void keepUniform(int loc) {
		GL20C.glUniform4f(loc, keepX, keepZ, keepR, keepWDh());
	}

	/**
	 * keepW for Distant Horizons' own programs: where the field holds no land (coverage), its land past the zone is not left out for the grid
	 * (there is no grid there to leave it to); only its sections over those cells are drawn then (keeps), so the grid elsewhere is untouched.
	 */
	private static float keepWDh() {
		return keepR > 0f && coverageOn && covMissing > 0 && cov != null && !farMode ? keepK + 2f * 255f : keepW();
	}

	/** keepUniform's four numbers, for the uniform block of Distant Horizons' Blaze renderer's programs (DhBlazeWarp). */
	static float[] keepNow() {
		return new float[] {keepX, keepZ, keepR, keepWDh()};
	}

	/**
	 * The zone's share as the programs take it: inside the zone Distant Horizons' share (0..1), plus twice FoldAuto's share outside it in
	 * 255ths (WarpShaders' `orbKeep.w`, the grid's `orbKeepG.w`: floor(w / 2) / 255 outside, the rest inside); with none outside, as before.
	 */
	private static float keepW() {
		return keepK + 2f * Math.round(keepO * 255f);
	}

	/** Whether Distant Horizons' section (its corner, world x and z, and width) should be drawn: null as ever, or this answer (DhWarp's culling). */
	static Boolean keeps(int x0, int z0, int w) {
		if (recording) {
			return Boolean.TRUE;
		}
		if (drawing && !lines) {
			// (`early`: its own land round the target, while the drop works there; FoldAuto handing over: all of it; Fold round 2, `blend`:
			// and where the field holds no land (it had none there when it was read, fresh land): its own land there if it has some by now)
			return keepO > 0f || inZone(x0, z0, w) || lacksLand(x0 + w * 0.5 - camX, z0 + w * 0.5 - camZ, w * 0.5) ? null : Boolean.FALSE;
		}
		return null;
	}

	/** Whether the grid is on for this Fold (its field read or to be read, not failed): FoldLite then leaves Distant Horizons' quality alone. */
	static boolean standsIn() {
		return on && st != St.FAILED;
	}

	/** While the grid stands in: Distant Horizons' quality need not be lowered (FoldLite). */
	static boolean replacing() {
		return on && st == St.READY && (!gridInWindow || inWindow() || afterGridAt(WorldWarp.params()[3]) && !Float.isNaN(afterFrom));
	}

	static boolean recording() {
		return recording;
	}

	/** DhWarp's program was given a buffer's corner (relative to the camera). */
	static void offset(float x, float y, float z) {
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		offX = x + cam.x;
		offY = y + cam.y;
		offZ = z + cam.z;
	}

	/** DhWarp's program was given a buffer to draw (Distant Horizons has bound it and its index buffer). */
	static void record(int vbo, int stride) {
		int ibo = GL11C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING);
		int bound = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
		if (ibo == 0 || bound != vbo) {
			return;
		}
		int bytes = GL15C.glGetBufferParameteri(GL15C.GL_ARRAY_BUFFER, GL15C.GL_BUFFER_SIZE);
		int verts = bytes / stride;
		int iboBytes = GL15C.glGetBufferParameteri(GL15C.GL_ELEMENT_ARRAY_BUFFER, GL15C.GL_BUFFER_SIZE);
		int idx = Math.min(verts / 4 * 6, iboBytes / 4);
		if (idx <= 0) {
			return;
		}
		REC.add(new long[] {vbo, ibo, idx, Double.doubleToRawLongBits(offX), Double.doubleToRawLongBits(offY), Double.doubleToRawLongBits(offZ),
				passIndex == 0 ? 1 : 0, stride});
	}

	/** As {@link #record}, under Distant Horizons' Blaze renderer (DhBlazeWarp): its buffers' GL names and the indices drawn, as handed. */
	static void recordBuffer(int vbo, int ibo, int idx, int stride) {
		if (vbo != 0 && ibo != 0 && idx > 0) {
			REC.add(new long[] {vbo, ibo, idx, Double.doubleToRawLongBits(offX), Double.doubleToRawLongBits(offY), Double.doubleToRawLongBits(offZ),
					passIndex == 0 ? 1 : 0, stride});
		}
	}

	/** A pass of Distant Horizons' terrain begins (its program bound, its picture, depth and state set). Returns the pass's index. */
	static int pass() {
		int i = passIndex++;
		if (recording && i == 0) {
			int was = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE1);
			atlas = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			GL13C.glActiveTexture(was);
		}
		return i;
	}

	/** Whether to draw the grid now (the first pass of a frame it stands in). */
	static boolean drawNow(int pass) {
		return drawing && pass == 0;
	}

	/** After Distant Horizons has drawn the frame (DhWarp.counted): the recorded frame's buffers read into the field. */
	static void afterFrame() {
		if (refreshing && st == St.READY) {
			refreshing = false;
			long t0 = System.nanoTime();
			try {
				capture(false);
				coverage();
				refreshMs = (System.nanoTime() - t0) / 1e6f;
				refreshes++;
				float t = WorldWarp.params()[3];
				boolean first = Float.isNaN(afterFrom);
				if (first) {
					afterFrom = t;
				}
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldNative: Distant Horizons' land read into the field again at {} s ({} buffers, {} ms on the render thread){}",
						String.format("%.2f", t), REC.size(), String.format("%.1f", refreshMs), first ? ": the grid stands in for it to the warp's end" : "");
			} catch (Throwable e) {
				afterGrid = false;
				OrbitalMod.LOGGER.warn("orbital: the Fold's native far land could not read Distant Horizons' land again after the reveal ({}): its own land drawn", e.toString());
			}
			return;
		}
		if (st != St.RECORD) {
			return;
		}
		if (REC.isEmpty()) {
			// (Distant Horizons from 3.5 draws its land out of textures, with no vertex buffer to read: a grid made of nothing would hide it)
			st = St.FAILED;
			why = "no buffer of its land to read";
			OrbitalMod.LOGGER.info("[warp] FoldNative: Distant Horizons gave no buffer of its land to read (3.5 and later): its own land drawn, warped");
			return;
		}
		long t0 = System.nanoTime();
		try {
			capture();
			st = St.READY;
			coverage();
			capMs = (System.nanoTime() - t0) / 1e6f;
			// (the grid made now too, not on its first draw: done ahead by prepare unless the player has moved since)
			grid();
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldNative: Distant Horizons' land read into the field ({} buffers, {} triangles, {} ms on the render thread), "
					+ "drawn as the grid from now to the warp's end", REC.size(), tris, String.format("%.1f", capMs));
		} catch (Throwable t) {
			st = St.FAILED;
			why = t.toString();
			OrbitalMod.LOGGER.warn("orbital: the Fold's native far land could not read Distant Horizons' land ({}): drawn as ever", t.toString());
		}
	}

	/**
	 * DhWarp's clip switch for describe, or "-" without Distant Horizons: DhWarp implements Distant Horizons' API, so touching it there
	 * throws NoClassDefFoundError (`mcctl foldnative` answered that without DH until 2026-12-08).
	 */
	private static String dhClip() {
		return dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons") ? String.valueOf(DhWarp.clipNow) : "-";
	}

	public static String describe() {
		return "native " + (on ? "on" : "off") + " state " + st + (st == St.FAILED ? " (" + why + ")" : "") + " k " + k + " buffers " + REC.size()
				+ " triangles " + tris + " capture " + String.format("%.1f", capMs) + " ms grid " + gridIdx / 3 + " drawing " + drawing + " lines " + lines
				+ " shade " + shade + " grid " + (gridInWindow ? "window" : "whole") + " near " + near + " window " + nearFrom + "," + nearTo + " cut " + cutNow
				+ " readahead " + readAheadOn + " early " + early() + " out " + String.format("%.2f", keepO) + " keep " + keep + " keepto " + keepTo + " seam " + String.format("%.0f-%.0f", seamIn, seamOut) + " sodium " + sodiumReach + " zone " + keepR + "/" + String.format("%.2f", keepK) + (keepSodium ? " sodium" : "") + (farMode ? " far (the far land's field, " + res + " a side)" : "")
				+ " dhclip " + dhClip() + " keepS " + keepSodium + " missing " + covMissing + " mask " + (sodiumMaskOn ? maskOk ? "read" : "unread" : "off") + " band " + band + "/" + bandOut + " aftergrid " + afterGrid + " refreshes " + refreshes + " last " + String.format("%.1f", refreshMs) + " ms after " + afterFrom;
	}

	// ---- without Distant Horizons (Fold round 2, `nodh`): the field filled from the far land's (FoldFar) -------------------------

	/** Whether the field is set up from the far land's (FoldFar), not read from Distant Horizons'. */
	private static boolean farMode;

	/** The field's middle at the far land's (its cells line up with the texels), its reach, and the target from it (FoldFar). */
	static void farCentre(double x, double z, float reach) {
		farMode = true;
		st = St.IDLE; // (nothing of Distant Horizons' land is held in the field now)
		capX = x;
		capZ = z;
		coarseHalf = Math.max(reach, FINE_HALF * 2f);
		float[] wp = WorldWarp.params();
		tgtX = (float) Math.max(-coarseHalf, Math.min(coarseHalf, wp[0] - capX));
		tgtZ = (float) Math.max(-coarseHalf, Math.min(coarseHalf, wp[2] - capZ));
		LEVELS[0].half = FINE_HALF;
		LEVELS[1].half = coarseHalf;
	}

	/**
	 * The field's textures for the far land's (FoldFar), `size` a side: its heights and its tops' and water's colours only (no light: the
	 * far land has none; no depth: nothing is drawn into it from above), one framebuffer of the three per level. Returns the framebuffers.
	 * Made on the active unit, whose binding is put back.
	 */
	static int[] farTextures(int size) {
		int[] fbos = new int[LEVELS.length];
		int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
		int fb = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int rfb = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		try {
			for (int i = 0; i < LEVELS.length; i++) {
				Level l = LEVELS[i];
				if (l.fboA == 0 || res != size || l.lA != 0) {
					freeLevel(l);
				}
			}
			res = size;
			for (int i = 0; i < LEVELS.length; i++) {
				Level l = LEVELS[i];
				if (l.fboA == 0) {
					int levels = 1 + (int) (Math.log(size) / Math.log(2));
					l.h = tex(GL30C.GL_R32F, levels, GL11C.GL_LINEAR_MIPMAP_NEAREST, GL11C.GL_LINEAR);
					l.cA = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
					l.cW = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
					int f = GL30C.glGenFramebuffers();
					GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
					GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, l.h, 0);
					GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, l.cA, 0);
					GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT2, GL11C.GL_TEXTURE_2D, l.cW, 0);
					GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1, GL30C.GL_COLOR_ATTACHMENT2});
					int status = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
					l.fboA = f;
					if (status != GL30C.GL_FRAMEBUFFER_COMPLETE) {
						throw new IllegalStateException("the field's framebuffer is not complete: " + status);
					}
				}
				fbos[i] = l.fboA;
			}
		} finally {
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
			GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, fb);
			GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, rfb);
		}
		return fbos;
	}

	/** Level `i`'s half width, blocks (FoldFar's fill). */
	static float levelHalf(int i) {
		return LEVELS[i].half;
	}

	/** The far land's field written into the levels (FoldFar): their mipmaps made, on the active unit, whose binding is put back. */
	static void farMipmaps() {
		int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
		for (Level l : LEVELS) {
			for (int tex : new int[] {l.h, l.cA, l.cW}) {
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
				GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
			}
		}
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
	}

	/**
	 * The grid for the far land's field, one step a call (FoldFar): its data worked out on a thread of its own, then put on the card.
	 * True once it is built for the field's middle and the target.
	 */
	static boolean farGrid() {
		float kk = Math.max(8f, k), half = coarseHalf, tx = tgtX, tz = tgtZ;
		int split = (int) FAR_SPLIT;
		if (gridBuilt(kk, half, tx, tz, split)) {
			return true;
		}
		java.util.concurrent.CompletableFuture<GridData> f = pending;
		if (f == null) {
			pending = java.util.concurrent.CompletableFuture.supplyAsync(() -> gridData(kk, half, tx, tz, split), r -> {
				Thread th = new Thread(r, "orbital-foldnative-grid");
				th.setDaemon(true);
				th.start();
			});
			return false;
		}
		if (!f.isDone()) {
			return false;
		}
		pending = null;
		GridData d = f.join();
		if (!gridBuilt(d.kk(), d.half(), d.tx(), d.tz(), d.split())) {
			upload(d);
		}
		return gridBuilt(kk, half, tx, tz, split);
	}

	/**
	 * Each frame without Distant Horizons (FoldFar): whether the grid stands in for the far land this frame (`grid`: the field and a
	 * program ready, the Fold's warp on), the cut and the zone set from it as {@link #frame} sets them. `over`: no Fold now; its field
	 * given back.
	 */
	static void farFrame(boolean grid, boolean over) {
		frames++;
		coveragePoll();
		Vec3 camNow = Minecraft.getInstance().gameRenderer.mainCamera().position();
		camX = camNow.x;
		camZ = camNow.z;
		passIndex = 0;
		recording = false;
		drawing = grid && !over;
		if (over) {
			if (farMode) {
				freeField();
				java.util.concurrent.CompletableFuture<GridData> f = pending;
				if (f != null) {
					f.cancel(false);
					pending = null;
				}
				farMode = false;
				res = RES;
			}
			setCut(-1f);
			keepR = 0f;
			noSeam();
			if (keepSodium) {
				keepSodium = false;
				WorldWarp.recull();
			}
			return;
		}
		zone();
		seam();
	}

	// ---- the capture ----------------------------------------------------------------------------------------------------------

	/** The field's middle (where the player stands, on a 16-block grid), its reach and the target from it. */
	private static void centre() {
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		capX = Math.floor(cam.x / 16.0) * 16.0;
		capZ = Math.floor(cam.z / 16.0) * 16.0;
		coarseHalf = Math.max(DhWarpReach.reach(), FINE_HALF * 2f);
		float[] wp = WorldWarp.params();
		tgtX = (float) Math.max(-coarseHalf, Math.min(coarseHalf, wp[0] - capX));
		tgtZ = (float) Math.max(-coarseHalf, Math.min(coarseHalf, wp[2] - capZ));
		LEVELS[0].half = FINE_HALF;
		LEVELS[1].half = coarseHalf;
	}

	/** How far {@link #prepare} has got this Fold (0 to {@link #PREP_STEPS}). */
	private static int prep;
	private static final int PREP_STEPS = 5;
	/** The grid's data being worked out on a thread of its own (prepare's step 3), taken up in step 4. */
	private static java.util.concurrent.CompletableFuture<GridData> pending;

	/**
	 * The read's own setting-up done ahead, one step a frame in the second before it (fd2-early): its programs, the field's textures
	 * (two levels, ~277 MB, made again each Fold) and the grid's buffers, each of which cost the read's frame its own ms.
	 */
	private static void prepare() {
		long t0 = System.nanoTime();
		int step = prep++;
		String what = "";
		try {
			switch (step) {
				case 0 -> {
					programs();
					what = "programs";
				}
				case 1, 2 -> {
					Saved sv = Saved.take();
					int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
					try {
						textures(LEVELS[step - 1]);
					} finally {
						GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, bound);
						sv.put();
					}
					what = "textures " + (step - 1);
				}
				case 3 -> {
					centre();
					float kk = Math.max(8f, k), half = coarseHalf, tx = tgtX, tz = tgtZ;
					pending = gridBuilt(kk, half, tx, tz) ? null : java.util.concurrent.CompletableFuture.supplyAsync(() -> gridData(kk, half, tx, tz), r -> {
						Thread th = new Thread(r, "orbital-foldnative-grid");
						th.setDaemon(true);
						th.start();
					});
					what = "grid started";
				}
				default -> {
					java.util.concurrent.CompletableFuture<GridData> f = pending;
					if (f != null && !f.isDone()) {
						prep--; // (not yet: asked again next frame)
						return;
					}
					pending = null;
					GridData d = f == null ? null : f.join();
					if (d != null && !gridBuilt(d.kk(), d.half(), d.tx(), d.tz())) {
						upload(d);
					}
					what = "grid";
				}
			}
		} catch (Throwable t) {
			prep = PREP_STEPS; // (left to the read itself, as before)
			OrbitalMod.LOGGER.warn("orbital: setting the Fold's native far land up ahead failed ({}): done as it is read", t.toString());
			return;
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldNative: {} made ahead ({} ms on the render thread)", what,
				String.format("%.1f", (System.nanoTime() - t0) / 1e6f));
	}

	private static void capture() {
		capture(true);
	}

	/** `recentre` false: read again into the same field (its middle, reach and target as they were: the grid stays as built). */
	private static void capture(boolean recentre) {
		if (!GL.getCapabilities().OpenGL43 && !GL.getCapabilities().GL_ARB_vertex_attrib_binding) {
			throw new IllegalStateException("no ARB_vertex_attrib_binding");
		}
		if (recentre) {
			centre();
		}
		programs();
		Saved s = Saved.take();
		try {
			tris = 0;
			GL11C.glDisable(GL11C.GL_BLEND);
			GL11C.glDisable(GL11C.GL_CULL_FACE);
			GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			GL11C.glEnable(GL11C.GL_DEPTH_TEST);
			GL11C.glDepthFunc(GL11C.GL_LESS);
			GL11C.glDepthMask(true);
			GL11C.glColorMask(true, true, true, true);
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
			GL11C.glViewport(0, 0, res, res);
			// (the field's textures made first: making one binds it, and the block atlas must stay bound while the land is drawn)
			for (Level l : LEVELS) {
				textures(l);
			}
			GL20C.glUseProgram(capProg);
			GL30C.glBindVertexArray(capVao);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, atlas);
			GL20C.glUniform1i(cuAtlas, 7);
			// (26.3 draws with a depth of 0 to 1 (glClipControl), not -1 to 1: the field's depth is laid out for whichever is on)
			boolean zeroToOne = (GL.getCapabilities().OpenGL45 || GL.getCapabilities().GL_ARB_clip_control)
					&& GL11C.glGetInteger(GL45C.GL_CLIP_DEPTH_MODE) == GL45C.GL_ZERO_TO_ONE;
			for (Level l : LEVELS) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, atlas);
				GL20C.glUniform4f(cuScale, 1f / l.half, Y_MIN, 1f / Y_RANGE, zeroToOne ? 1f : 0f);
				for (int layer = 0; layer < 2; layer++) {
					GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, layer == 0 ? l.fboA : l.fboW);
					GL11C.glClearColor(0f, 0f, 0f, 0f);
					GL11C.glClearDepth(1.0);
					GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
					GL20C.glUniform1f(cuWater, layer);
					for (long[] r : REC) {
						if ((r[6] == 1) != (layer == 0)) {
							continue;
						}
						int vbo = (int) r[0];
						if (!GL15C.glIsBuffer(vbo) || !GL15C.glIsBuffer((int) r[1])) {
							continue;
						}
						if (r[7] >= DhFormat.OFFSETS) {
							GL20C.glEnableVertexAttribArray(3);
						} else {
							GL20C.glDisableVertexAttribArray(3);
							GL30C.glVertexAttribI4ui(3, 0, 0, 0, 0);
						}
						ARBVertexAttribBinding.glBindVertexBuffer(0, vbo, 0L, (int) r[7]);
						GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, (int) r[1]);
						GL20C.glUniform3f(cuOff, (float) (Double.longBitsToDouble(r[3]) - capX), (float) Double.longBitsToDouble(r[4]),
								(float) (Double.longBitsToDouble(r[5]) - capZ));
						GL11C.glDrawElements(GL11C.GL_TRIANGLES, (int) r[2], GL11C.GL_UNSIGNED_INT, 0L);
						if (l == LEVELS[0]) {
							tris += r[2] / 3;
						}
					}
				}
				// (the heights: the higher of its tops and its water's, read from the two depths)
				GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, l.fboH);
				GL11C.glDisable(GL11C.GL_DEPTH_TEST);
				GL20C.glUseProgram(resProg);
				GL30C.glBindVertexArray(resVao);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, l.dA);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, l.dW);
				GL20C.glUniform1i(ruA, 7);
				GL20C.glUniform1i(ruW, 8);
				GL20C.glUniform4f(ruScale, 1f / l.half, Y_MIN, 1f / Y_RANGE, 0f);
				GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, atlas);
				for (int tex : new int[] {l.h, l.cA, l.lA, l.cW, l.lW}) {
					GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
					GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
				}
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, atlas);
				GL11C.glEnable(GL11C.GL_DEPTH_TEST);
				GL20C.glUseProgram(capProg);
				GL30C.glBindVertexArray(capVao);
			}
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
		} finally {
			s.put();
		}
	}

	private static void textures(Level l) {
		if (l.fboA != 0) {
			return;
		}
		res = RES;
		int levels = 1 + (int) (Math.log(RES) / Math.log(2));
		l.cA = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
		l.lA = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
		l.cW = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
		l.lW = tex(GL11C.GL_RGBA8, levels, GL11C.GL_NEAREST_MIPMAP_LINEAR, GL11C.GL_NEAREST);
		l.h = tex(GL30C.GL_R32F, levels, GL11C.GL_LINEAR_MIPMAP_NEAREST, GL11C.GL_LINEAR);
		l.dA = tex(GL30C.GL_DEPTH_COMPONENT32F, 1, GL11C.GL_NEAREST, GL11C.GL_NEAREST);
		l.dW = tex(GL30C.GL_DEPTH_COMPONENT32F, 1, GL11C.GL_NEAREST, GL11C.GL_NEAREST);
		l.tA = tex(GL11C.GL_RGBA8, 1, GL11C.GL_NEAREST, GL11C.GL_NEAREST);
		l.fboA = fbo(l.cA, l.lA, l.dA, l.tA);
		l.fboW = fbo(l.cW, l.lW, l.dW);
		l.fboH = fbo(l.h, 0, 0);
	}

	/**
	 * The field's textures and framebuffers deleted (2026-12-03): two levels of four RGBA8 and one R32F texture with mipmaps and two
	 * depth textures, 2048 a side, ~277 MB of the card, were kept for the rest of the session after the first Fold with the switch on.
	 */
	private static void freeField() {
		cov = null;
		cov4 = null;
		covMissing = 0;
		for (Level l : LEVELS) {
			freeLevel(l);
		}
	}

	private static void freeLevel(Level l) {
		if (l.fboA == 0) {
			return;
		}
		GL30C.glDeleteFramebuffers(new int[] {l.fboA, l.fboW, l.fboH});
		GL11C.glDeleteTextures(new int[] {l.cA, l.lA, l.dA, l.cW, l.lW, l.dW, l.h});
		if (l.tA != 0) {
			GL11C.glDeleteTextures(l.tA);
		}
		l.fboA = l.fboW = l.fboH = l.cA = l.lA = l.dA = l.cW = l.lW = l.dW = l.h = l.tA = 0;
	}

	private static int tex(int format, int levels, int min, int mag) {
		int t = GL11C.glGenTextures();
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t);
		GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, levels, format, res, res);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, min);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, mag);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_EDGE);
		if (format == GL30C.GL_DEPTH_COMPONENT32F) {
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE, GL11C.GL_NONE);
		}
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
		return t;
	}

	private static int fbo(int c0, int c1, int depth) {
		return fbo(c0, c1, depth, 0);
	}

	private static int fbo(int c0, int c1, int depth, int c2) {
		int f = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, c0, 0);
		if (c2 != 0) {
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, c1, 0);
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT2, GL11C.GL_TEXTURE_2D, c2, 0);
			GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1, GL30C.GL_COLOR_ATTACHMENT2});
		} else if (c1 != 0) {
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, c1, 0);
			GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1});
		} else {
			GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0});
		}
		if (depth != 0) {
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth, 0);
		}
		int status = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
		if (status != GL30C.GL_FRAMEBUFFER_COMPLETE) {
			throw new IllegalStateException("the field's framebuffer is not complete: " + status);
		}
		return f;
	}

	private static final String CAP_VERT = "#version 330 core\n"
			+ "in uvec4 vPosition;\n"
			+ "in vec4 color;\n"
			+ "in uvec4 irisData;\n"
			+ "in uvec4 offsetData;\n"
			+ "uniform vec3 capOff;\n"
			+ "uniform vec4 capScale;\n"
			+ "out vec4 cCol;\n"
			+ "out vec2 cLight;\n"
			+ "flat out uint cTile;\n"
			+ "void main() {\n"
			// (its corner's x and z from the field's middle, its y the world's)
			+ "    vec3 p = vec3(vPosition.xyz) + vec3(offsetData.xyz) / 256.0 + capOff;\n"
			// (Distant Horizons 3.4's models: their places are signed)
			+ "    if ((offsetData.w & 1u) != 0u) {\n"
			+ "        p -= vec3(greaterThan(vPosition.xyz, uvec3(32767u))) * 65536.0;\n"
			+ "    }\n"
			+ "    uint lights = vPosition.a & 0xFFu;\n"
			// (sky, block: LodQuadBuilder packs `sky | block << 4`)
			+ "    cLight = vec2(float(lights % 16u), float(lights / 16u)) / 15.0;\n"
			+ "    cCol = color;\n"
			+ "    cTile = irisData.z | (irisData.w << 8u);\n"
			// (its height as its depth, the highest nearest: 1 - (y - min) / range in the depth buffer, whichever the clip's depth range)
			+ "    float z = capScale.w > 0.5 ? clamp(1.0 - (p.y - capScale.y) * capScale.z, 0.0, 1.0) : clamp(1.0 - 2.0 * (p.y - capScale.y) * capScale.z, -1.0, 1.0);\n"
			// (its faces looking up only: the field is its land seen from above)
			+ "    gl_Position = irisData.y == 1u ? vec4(p.x * capScale.x, p.z * capScale.x, z, 1.0) : vec4(2.0, 2.0, 2.0, 1.0);\n"
			+ "}\n";
	private static final String CAP_FRAG = "#version 330 core\n"
			+ "in vec4 cCol;\n"
			+ "in vec2 cLight;\n"
			+ "flat in uint cTile;\n"
			+ "uniform sampler2D capAtlas;\n"
			+ "uniform float capWater;\n"
			+ "layout(location = 0) out vec4 oCol;\n"
			+ "layout(location = 1) out vec4 oLight;\n"
			+ "layout(location = 2) out vec4 oTile;\n"
			+ "void main() {\n"
			+ "    vec3 c = cCol.rgb;\n"
			// (Fold round 2, `after`: the tile itself, for the grid to lay its texture on near the player as Distant Horizons does)
			+ "    oTile = vec4(float(cTile & 255u) / 255.0, float((cTile >> 8u) & 255u) / 255.0, 0.0, 1.0);\n"
			// (its block's texture as Distant Horizons' fragment shader lays it on, the whole tile's average: a texel is a block or more)
			+ "    if (cTile != 0u) {\n"
			+ "        vec2 sz = vec2(textureSize(capAtlas, 0));\n"
			+ "        vec2 o = vec2(float(cTile % 256u), float(cTile / 256u)) * 16.0 + 8.0;\n"
			+ "        vec4 tile = textureLod(capAtlas, o / sz, 4.0);\n"
			+ "        c = mix(c, clamp(c * (tile.rgb * 2.0), 0.0, 1.0), tile.a);\n"
			+ "    }\n"
			+ "    float a = capWater > 0.5 ? cCol.a : 1.0;\n"
			+ "    oCol = vec4(c * a, a);\n"
			+ "    oLight = vec4(cLight * a, a, 1.0);\n"
			+ "}\n";
	private static final String RES_VERT = "#version 330 core\n"
			+ "void main() {\n"
			+ "    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
			+ "    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);\n"
			+ "}\n";
	private static final String RES_FRAG = "#version 330 core\n"
			+ "uniform sampler2D resA;\n"
			+ "uniform sampler2D resW;\n"
			+ "uniform vec4 resScale;\n"
			+ "out vec4 o;\n"
			+ "void main() {\n"
			+ "    ivec2 p = ivec2(gl_FragCoord.xy);\n"
			+ "    float a = texelFetch(resA, p, 0).r;\n"
			+ "    float w = texelFetch(resW, p, 0).r;\n"
			+ "    float range = 1.0 / resScale.z;\n"
			+ "    float ha = a < 0.999999 ? resScale.y + (1.0 - a) * range : -1.0e9;\n"
			+ "    float hw = w < 0.999999 ? resScale.y + (1.0 - w) * range : -1.0e9;\n"
			+ "    float h = max(ha, hw);\n"
			+ "    o = vec4(h < -1.0e8 ? 62.0 : h);\n"
			+ "}\n";

	private static void programs() {
		if (capProg != 0) {
			return;
		}
		capProg = link(CAP_VERT, CAP_FRAG, new String[] {"vPosition", "color", "irisData", "offsetData"});
		cuOff = GL20C.glGetUniformLocation(capProg, "capOff");
		cuScale = GL20C.glGetUniformLocation(capProg, "capScale");
		cuAtlas = GL20C.glGetUniformLocation(capProg, "capAtlas");
		cuWater = GL20C.glGetUniformLocation(capProg, "capWater");
		resProg = link(RES_VERT, RES_FRAG, null);
		ruA = GL20C.glGetUniformLocation(resProg, "resA");
		ruW = GL20C.glGetUniformLocation(resProg, "resW");
		ruScale = GL20C.glGetUniformLocation(resProg, "resScale");
		int was = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		capVao = GL30C.glGenVertexArrays();
		GL30C.glBindVertexArray(capVao);
		for (int i = 0; i < 3; i++) {
			GL20C.glEnableVertexAttribArray(i);
		}
		ARBVertexAttribBinding.glVertexAttribIFormat(0, 4, GL11C.GL_UNSIGNED_SHORT, 0);
		ARBVertexAttribBinding.glVertexAttribFormat(1, 4, GL11C.GL_UNSIGNED_BYTE, true, 8);
		ARBVertexAttribBinding.glVertexAttribIFormat(2, 4, GL11C.GL_UNSIGNED_BYTE, 12);
		ARBVertexAttribBinding.glVertexAttribIFormat(3, 4, GL11C.GL_UNSIGNED_BYTE, 16);
		for (int i = 0; i < 4; i++) {
			ARBVertexAttribBinding.glVertexAttribBinding(i, 0);
		}
		resVao = GL30C.glGenVertexArrays();
		GL30C.glBindVertexArray(was);
	}

	private static int link(String vs, String fs, String[] attribs) {
		int v = compile(GL20C.GL_VERTEX_SHADER, vs);
		int f = compile(GL20C.GL_FRAGMENT_SHADER, fs);
		int p = GL20C.glCreateProgram();
		GL20C.glAttachShader(p, v);
		GL20C.glAttachShader(p, f);
		if (attribs != null) {
			for (int i = 0; i < attribs.length; i++) {
				GL20C.glBindAttribLocation(p, i, attribs[i]);
			}
		}
		GL20C.glLinkProgram(p);
		GL20C.glDeleteShader(v);
		GL20C.glDeleteShader(f);
		if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == 0) {
			String log = GL20C.glGetProgramInfoLog(p);
			GL20C.glDeleteProgram(p);
			throw new IllegalStateException("the field's program did not link: " + log);
		}
		return p;
	}

	private static int compile(int type, String src) {
		int s = GL20C.glCreateShader(type);
		GL20C.glShaderSource(s, src);
		GL20C.glCompileShader(s);
		if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) {
			String log = GL20C.glGetShaderInfoLog(s);
			GL20C.glDeleteShader(s);
			throw new IllegalStateException("the field's shader did not compile: " + log);
		}
		return s;
	}

	// ---- the grid -------------------------------------------------------------------------------------------------------------

	/**
	 * Where the grid's lines lie along one axis, -`half` to `half`: a cell max(2, d / K) blocks, d the distance to the nearer of the
	 * middle (where the player stood) and `t` (the target's place on this axis), where the Fold bends its land the most.
	 */
	/** Cells of a block within this many K of the middle and the target (`-Dorbital.fold.native.fine=`; 0 as before: 2 at least). */
	public static volatile float fineNear = Float.parseFloat(System.getProperty("orbital.fold.native.fine", "3"));

	/** For measuring (`mcctl foldnative fine N`): the 1-block cells' reach, the grid made again at its next draw. Render thread. */
	public static void fine(float n) {
		fineNear = n;
		gridK = -1f;
	}

	static float[] axis(float half, float kk, float t) {
		List<Float> pos = new ArrayList<>();
		float x = -half;
		pos.add(x);
		while (x < half) {
			float d = Math.min(Math.abs(x), Math.abs(x - t));
			float c = Math.max(d < kk * fineNear ? 1f : 2f, (float) Math.floor(d / kk));
			x = Math.min(x + c, half);
			pos.add(x);
		}
		float[] a = new float[pos.size()];
		for (int i = 0; i < a.length; i++) {
			a[i] = pos.get(i);
		}
		return a;
	}

	/** The grid's vertices and indices, worked out off the render thread where it can be (prepare). */
	private record GridData(float kk, float half, float tx, float tz, int split, int nx, int n, float[] v, int[] ix, int near) {}

	private static boolean gridBuilt(float kk, float half, float tx, float tz) {
		return gridBuilt(kk, half, tx, tz, 0);
	}

	private static boolean gridBuilt(float kk, float half, float tx, float tz, int split) {
		return gridVao != 0 && kk == gridK && half == gridHalf && gridTx == tx && gridTz == tz && gridSplit == split;
	}

	private static void grid() {
		float kk = Math.max(8f, k);
		int split = farMode ? (int) FAR_SPLIT : 0;
		if (gridBuilt(kk, coarseHalf, tgtX, tgtZ, split)) {
			return;
		}
		upload(gridData(kk, coarseHalf, tgtX, tgtZ, split));
	}

	/** The grid's indices within {@link #FAR_SPLIT} of the target (the first run), and all of them (FoldFar). */
	static int gridNear() {
		return gridNear;
	}

	static int gridCount() {
		return gridIdx;
	}

	/**
	 * Plain Java (any thread): the grid's ~0.3 M vertices and ~2 M indices. On the render thread, run once a session with the code still
	 * cold, it took 64 ms of one frame (fd2-early, wB1); prepare runs it on a thread of its own.
	 */
	private static GridData gridData(float kk, float half, float tx, float tz) {
		return gridData(kk, half, tx, tz, 0);
	}

	/** As above; `split` over 0: the cells wholly `split` blocks or more from the target (tx, tz) after the rest ({@link #gridNear}). */
	private static GridData gridData(float kk, float half, float tx, float tz, int split) {
		float[] ax = axis(half, kk, tx);
		float[] az = axis(half, kk, tz);
		int nx = ax.length, n = az.length;
		float[] v = new float[nx * n * 3];
		int o = 0;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < nx; i++) {
				float cx = (i > 0 ? ax[i] - ax[i - 1] : ax[1] - ax[0]);
				float cz = (j > 0 ? az[j] - az[j - 1] : az[1] - az[0]);
				v[o++] = ax[i];
				v[o++] = az[j];
				v[o++] = Math.max(cx, cz);
			}
		}
		int[] ix = new int[(nx - 1) * (n - 1) * 6];
		o = 0;
		int back = ix.length;
		for (int j = 0; j < n - 1; j++) {
			for (int i = 0; i < nx - 1; i++) {
				int a = j * nx + i, b = a + 1, c = a + nx, d = c + 1;
				if (split > 0) {
					// (the cell's box, a block more each side as DhWarp.far takes a buffer's, from the target)
					double dx = Math.max(Math.max(ax[i] - 2.0 - tx, tx - (ax[i + 1] + 2.0)), 0.0);
					double dz = Math.max(Math.max(az[j] - 2.0 - tz, tz - (az[j + 1] + 2.0)), 0.0);
					if (dx * dx + dz * dz >= (double) split * split) {
						ix[--back] = d;
						ix[--back] = c;
						ix[--back] = b;
						ix[--back] = b;
						ix[--back] = c;
						ix[--back] = a;
						continue;
					}
				}
				// (wound to face up: x then z, as a top face of the land)
				ix[o++] = a;
				ix[o++] = c;
				ix[o++] = b;
				ix[o++] = b;
				ix[o++] = c;
				ix[o++] = d;
			}
		}
		return new GridData(kk, half, tx, tz, split, nx, n, v, ix, o);
	}

	/** The grid's buffers filled from `d` (render thread). */
	private static void upload(GridData d) {
		float kk = d.kk();
		int nx = d.nx(), n = d.n();
		int was = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		int wasBuf = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
		if (gridVao == 0) {
			gridVao = GL30C.glGenVertexArrays();
			gridVbo = GL15C.glGenBuffers();
			gridIbo = GL15C.glGenBuffers();
		}
		GL30C.glBindVertexArray(gridVao);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, gridVbo);
		GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, d.v(), GL15C.GL_STATIC_DRAW);
		GL20C.glEnableVertexAttribArray(0);
		GL20C.glVertexAttribPointer(0, 3, GL11C.GL_FLOAT, false, 12, 0L);
		GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, gridIbo);
		GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, d.ix(), GL15C.GL_STATIC_DRAW);
		GL30C.glBindVertexArray(was);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, wasBuf);
		gridIdx = (nx - 1) * (n - 1) * 6;
		gridNear = d.near();
		gridSplit = d.split();
		gridK = kk;
		gridHalf = d.half();
		gridTx = d.tx();
		gridTz = d.tz();
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldNative: the grid {} by {} ({} triangles, K {})", nx, n, gridIdx / 3, kk);
	}

	/**
	 * Each grid program drawn once (one triangle, into one pixel: `scissor` already set by the caller) with the grid's vertices, in the
	 * state the grid draws with, so the driver finishes it now, as its land is read, and not as the strike first reaches its phase
	 * (a 150-200 ms frame at 42.5 and 46 s the first time).
	 */
	static void prime(int prog) {
		grid();
		int vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		GL20C.glUseProgram(prog);
		GL30C.glBindVertexArray(gridVao);
		GL11C.glDrawElements(GL11C.GL_TRIANGLES, 3, GL11C.GL_UNSIGNED_INT, 0L);
		GL30C.glBindVertexArray(vao);
	}

	private static int tinyVao, tinyVbo;

	/**
	 * A grid program drawn once ahead of its strike (DhWarp.primeGrid, `scissor` already set by the caller): three vertices of zeros in
	 * the grid's own layout (one float vec3 at location 0), before any land is read, so the driver finishes it while LOADING shows.
	 */
	static void primeAhead(int prog) {
		int vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		int buf = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
		try {
			if (tinyVao == 0) {
				tinyVao = GL30C.glGenVertexArrays();
				tinyVbo = GL15C.glGenBuffers();
				GL30C.glBindVertexArray(tinyVao);
				GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, tinyVbo);
				GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, BufferUtils.createFloatBuffer(9), GL15C.GL_STATIC_DRAW);
				GL20C.glEnableVertexAttribArray(0);
				GL20C.glVertexAttribPointer(0, 3, GL11C.GL_FLOAT, false, 12, 0L);
			}
			GL20C.glUseProgram(prog);
			GL30C.glBindVertexArray(tinyVao);
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		} finally {
			GL30C.glBindVertexArray(vao);
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, buf);
		}
	}

	/**
	 * The grid's near texture and blocks (Fold round 2, `after`): Distant Horizons' tile laid on the tops as it lays it, sides shaded as a
	 * block's (`-Dorbital.fold.native.tiles=off`, `mcctl foldnative tiles off`: as before, flat colours and slopes).
	 */
	public static volatile boolean tiles = !"off".equals(System.getProperty("orbital.fold.native.tiles"));

	/** The grid's samplers' units: the heights (2), its tops' colour and light and its water's (8). */
	static final int UNIT0 = 3;
	static final String[] SAMPLERS = {"orbH0", "orbH1", "orbCA0", "orbLA0", "orbCW0", "orbLW0", "orbCA1", "orbLA1", "orbCW1", "orbLW1"};

	/**
	 * Draws the grid with `prog` (linked, its own uniforms already filled as Distant Horizons' land's: DhWarp), into Distant Horizons'
	 * picture and depth as its opaque pass begins. `samplers` the program's locations of {@link #SAMPLERS}, `field` of orbFieldA/B.
	 */
	static void draw(int prog, int[] samplers, int fieldA, int fieldB) {
		draw(prog, samplers, fieldA, fieldB, -1f);
	}

	/**
	 * As above; `farClip` 0 or more: drawn without Distant Horizons (FoldFar, `nodh`), the real chunks drawn within `farClip` blocks of the
	 * player (across the ground) and nothing else in the zone kept round the target: the grid leaves the zone to Sodium's sections there
	 * only, and draws the rest of it (no Distant Horizons' land to hand it to).
	 */
	static void draw(int prog, int[] samplers, int fieldA, int fieldB, float farClip) {
		draw(prog, samplers, fieldA, fieldB, farClip, 0, -1);
	}

	/** As above, the grid's indices `first` to `first + count` only (`count` -1: all). */
	static void draw(int prog, int[] samplers, int fieldA, int fieldB, float farClip, int first, int count) {
		boolean far = farClip >= 0f;
		grid();
		int[] was = new int[SAMPLERS.length];
		int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
		int vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		boolean cull = GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
		int[] tex = {LEVELS[0].h, LEVELS[1].h, LEVELS[0].cA, LEVELS[0].lA, LEVELS[0].cW, LEVELS[0].lW, LEVELS[1].cA, LEVELS[1].lA, LEVELS[1].cW, LEVELS[1].lW};
		for (int i = 0; i < tex.length; i++) {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + UNIT0 + i);
			was[i] = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex[i]);
			if (samplers[i] >= 0) {
				GL20C.glUniform1i(samplers[i], UNIT0 + i);
			}
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		GL20C.glUniform4f(fieldA, (float) (capX - cam.x), (float) (capZ - cam.z), (float) -cam.y, FINE_HALF);
		// (w: where the grid begins, the band's inner edge (the real chunks thin out past it to `near`); 0, none)
		GL20C.glUniform4f(fieldB, coarseHalf, 2f * FINE_HALF / res, 2f * coarseHalf / res, seamOut > 0f ? seamIn : 0f);
		// (Sodium's own test of what it draws: its search distance across the ground and up and down, by its 16-block sections, which
		// lie on the world's grid: the camera's place in its section; 0, not known: as across the ground only)
		int sdl = GL20C.glGetUniformLocation(prog, "orbSodium");
		if (sdl >= 0) {
			float r = sodiumReach > 0f ? sodiumReach : Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f;
			GL20C.glUniform4f(sdl, r, (float) (cam.x - Math.floor(cam.x / 16.0) * 16.0), (float) (cam.y - Math.floor(cam.y / 16.0) * 16.0),
					(float) (cam.z - Math.floor(cam.z / 16.0) * 16.0));
		}
		// (Fold round 2, `blend`: the sections Sodium draws this frame, read from its lists; and Distant Horizons' own clip)
		int mml = GL20C.glGetUniformLocation(prog, "orbSodiumM");
		boolean masked = false;
		if (mml >= 0) {
			masked = sodiumMask(cam);
			int mtl = GL20C.glGetUniformLocation(prog, "orbSodiumMask");
			masked = masked && mtl >= 0;
			GL20C.glUniform4f(mml, masked ? 1f : 0f, maskYOff, 0f, 0f);
			if (masked) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + MASK_UNIT);
				maskWas = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, maskTex);
				org.lwjgl.opengl.GL33C.glBindSampler(MASK_UNIT, 0);
				GL20C.glUniform1i(mtl, MASK_UNIT);
			}
		}
		int pgl = GL20C.glGetUniformLocation(prog, "orbPushG");
		if (pgl >= 0) {
			// (Fold round 2, `blend`: the grid behind Distant Horizons' land in the zone and while FoldAuto hands over; nothing to be behind
			// without it, FoldFar)
			GL20C.glUniform4f(pgl, keepX, keepZ, behind && !far && keepR > 1f ? keepR : 0f, !behind ? -1f : !far && keepO > 0f ? PUSH : 0f);
		}
		int ksl = GL20C.glGetUniformLocation(prog, "orbKeepS");
		if (ksl >= 0) {
			GL20C.glUniform1f(ksl, keepK);
		}
		// (Fold round 2, `after`: the tops' tiles and Distant Horizons' block atlas (read as the land was), for the grid's near texture)
		boolean textured = tiles && !far && LEVELS[0].tA != 0 && atlas != 0 && GL11C.glIsTexture(atlas);
		int tl = GL20C.glGetUniformLocation(prog, "orbTex");
		if (tl >= 0) {
			GL20C.glUniform4f(tl, textured ? 1f : 0f, res, 0f, 0f);
		}
		int[] extra = {UNIT0 + SAMPLERS.length, UNIT0 + SAMPLERS.length + 1};
		int[] extraWas = new int[2];
		if (textured) {
			int[] et = {LEVELS[0].tA, atlas};
			String[] en = {"orbTA0", "orbAtlas"};
			for (int i = 0; i < 2; i++) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + extra[i]);
				extraWas[i] = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, et[i]);
				int el = GL20C.glGetUniformLocation(prog, en[i]);
				if (el >= 0) {
					GL20C.glUniform1i(el, extra[i]);
				}
			}
			int hl = GL20C.glGetUniformLocation(prog, "orbH0");
			if (hl >= 0) {
				GL20C.glUniform1i(hl, UNIT0); // (the fine heights, already on the first unit)
			}
			// (Distant Horizons lays no noise on a textured face: nor does the grid where it lays the texture)
			int nl = GL20C.glGetUniformLocation(prog, "uNoiseEnabled");
			if (nl >= 0) {
				GL20C.glUniform1i(nl, 0);
			}
		}
		int sl = GL20C.glGetUniformLocation(prog, "orbShade");
		if (sl >= 0) {
			GL20C.glUniform1f(sl, shade ? 1f : 0f);
		}
		// (`early`: the zone round the target left to the real land; within Distant Horizons' clip, to Sodium's sections while they stay)
		int kl = GL20C.glGetUniformLocation(prog, "orbKeepG");
		if (kl >= 0) {
			GL20C.glUniform4f(kl, keepX, keepZ, keepR, far ? 0f : keepW());
		}
		int kh = GL20C.glGetUniformLocation(prog, "orbKeepH");
		if (kh >= 0) {
			// (y: FoldAuto handing over, the grid dithered out only past Distant Horizons' clip, where its land is: within it, the grid
			// stands in for Sodium's sections past the cut)
			GL20C.glUniform2f(kh, !keepSodium ? 0f : far ? farClip : DhWarp.clipNow, !far && keepO > 0f ? DhWarp.clipNow : 0f);
		}
		int kd = GL20C.glGetUniformLocation(prog, "orbKeep");
		if (kd >= 0) {
			GL20C.glUniform4f(kd, 0f, 0f, 0f, 0f); // (the Distant Horizons part of its shader: not the grid's)
		}
		GL11C.glDisable(GL11C.GL_CULL_FACE);
		if (lines) {
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_LINE);
		}
		GL30C.glBindVertexArray(gridVao);
		GL11C.glDrawElements(GL11C.GL_TRIANGLES, count < 0 ? gridIdx : count, GL11C.GL_UNSIGNED_INT, 4L * first);
		if (lines) {
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
		}
		GL30C.glBindVertexArray(vao);
		if (cull) {
			GL11C.glEnable(GL11C.GL_CULL_FACE);
		}
		for (int i = tex.length - 1; i >= 0; i--) {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + UNIT0 + i);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was[i]);
		}
		if (textured) {
			for (int i = 0; i < 2; i++) {
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + extra[i]);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, extraWas[i]);
			}
		}
		if (masked) {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + MASK_UNIT);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, maskWas);
		}
		GL13C.glActiveTexture(act);
	}

	// ---- the sections Sodium draws (Fold round 2, `blend`: the owner's hole under him, flying high as the land folds) ----------------------
	/** `-Dorbital.fold.native.sodiummask=off` (`mcctl foldnative sodiummask off`): the grid guesses Sodium's land from its reach, as `after` did. */
	/** How far behind Distant Horizons' land the grid is drawn where both may draw (blocks along the eye's ray: orbPushG). */
	static final float PUSH = 48f;
	/**
	 * `-Dorbital.fold.native.behind=on` (`mcctl foldnative behind on`): the grid drawn behind Distant Horizons' land in the zone and handovers
	 * instead of leaving pixels out for it. OFF by default: it cost 3-4 ms a frame there (kF1) and the hole the owner saw was the field's missing
	 * land (coverage), not this; kept for trying.
	 */
	public static volatile boolean behind = "on".equals(System.getProperty("orbital.fold.native.behind"));
	public static volatile boolean sodiumMaskOn = !"off".equals(System.getProperty("orbital.fold.native.sodiummask"));
	private static final int MASK_UNIT = UNIT0 + SAMPLERS.length + 2;
	private static int maskTex, maskWas, maskFrame = -1, frames;
	private static float maskYOff;
	private static boolean maskOk;
	private static final java.nio.IntBuffer MASK = BufferUtils.createIntBuffer(SodiumDrawn.SIDE * SodiumDrawn.SIDE);
	private static Boolean sodiumLoaded;
	private static final int PIXEL_UNPACK_BUFFER = 0x88EC, PIXEL_UNPACK_BUFFER_BINDING = 0x88EF;

	/** The mask of Sodium's drawn sections for this frame, read and put on the card once a frame. Render thread. */
	private static boolean sodiumMask(Vec3 cam) {
		if (!sodiumMaskOn) {
			return false;
		}
		if (sodiumLoaded == null) {
			sodiumLoaded = dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium");
		}
		if (!sodiumLoaded) {
			return false;
		}
		if (frames == maskFrame) {
			return maskOk;
		}
		maskFrame = frames;
		net.minecraft.client.multiplayer.ClientLevel lv = Minecraft.getInstance().level;
		if (lv == null) {
			return maskOk = false;
		}
		int csx = (int) Math.floor(cam.x / 16.0), csy = (int) Math.floor(cam.y / 16.0), csz = (int) Math.floor(cam.z / 16.0);
		int minSy = lv.getMinSectionY();
		if (!SodiumDrawn.fill(MASK, csx, csz, minSy)) {
			return maskOk = false;
		}
		maskYOff = csy - minSy;
		int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + MASK_UNIT);
		int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
		if (maskTex == 0) {
			maskTex = GL11C.glGenTextures();
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, maskTex);
			GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, GL30C.GL_R32UI, SodiumDrawn.SIDE, SodiumDrawn.SIDE);
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		}
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, maskTex);
		int unpack = GL11C.glGetInteger(PIXEL_UNPACK_BUFFER_BINDING);
		int rowLen = GL11C.glGetInteger(GL11C.GL_UNPACK_ROW_LENGTH), skipR = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_ROWS),
				skipP = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_PIXELS), align = GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT);
		GL15C.glBindBuffer(PIXEL_UNPACK_BUFFER, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
		GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, SodiumDrawn.SIDE, SodiumDrawn.SIDE, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, MASK);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, rowLen);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, skipR);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, skipP);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, align);
		GL15C.glBindBuffer(PIXEL_UNPACK_BUFFER, unpack);
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was);
		GL13C.glActiveTexture(act);
		return maskOk = true;
	}

	// ---- the grid's shaders ---------------------------------------------------------------------------------------------------

	/** The grid's vertex shader: Distant Horizons' terrain vertex shader's outputs, each vertex's height from the field, through `warp`. */
	static String vertex(String warp, String dhUniforms) {
		return "#version 330 core\n"
				+ "in vec3 gIdx;\n"
				+ "out vec4 vPos;\n"
				+ "out vec4 vertexColor;\n"
				+ "out vec3 vertexWorldPos;\n"
				+ "out float vertexYPos;\n"
				+ "out vec3 vBlockPos;\n"
				+ "flat out uint vNormalIndex;\n"
				+ "flat out uint vTextureTileId;\n"
				+ "out vec2 vModelUv;\n"
				+ "flat out uint vUsesModelUv;\n"
				+ "out vec3 orbTint;\n"
				+ (WarpShaders.DEBUG ? "flat out uint orbMat;\n" : "")
				+ "uniform mat4 uCombinedMatrix;\n"
				+ "uniform float uFrameMod8;\n"
				+ "uniform float uViewWidth;\n"
				+ "uniform float uViewHeight;\n"
				+ "uniform sampler2D orbH0;\n"
				+ "uniform sampler2D orbH1;\n"
				+ "uniform vec4 orbFieldA;\n"
				+ "uniform vec4 orbFieldB;\n"
				// (Fold round 2, `blend`: the zone round the target (camera-relative x, z, radius; 0 none) and a push for all of the grid (FoldAuto
				// handing over): there the grid is drawn PUSH blocks further along the eye's ray, the same pixels, behind Distant Horizons' land)
				+ "uniform vec4 orbPushG;\n"
				+ "vec2 jitterOffsets[8] = vec2[8](vec2(0.125, -0.375), vec2(-0.125, 0.375), vec2(0.625, 0.125), vec2(0.375, -0.625),\n"
				+ "    vec2(-0.625, 0.625), vec2(-0.875, -0.125), vec2(0.375, -0.875), vec2(0.875, 0.875));\n"
				+ "\n// ---- Orbital Laser: the world warp ----\n"
				+ dhUniforms
				+ "out vec3 orbHome;\n"
				+ "out vec3 orbAt;\n"
				+ "out float orbCut;\n"
				+ warp
				+ "// ---- end of the world warp ----\n\n"
				+ "float orbHeight(vec2 p, float cell) {\n"
				+ "    if (max(abs(p.x), abs(p.y)) < orbFieldA.w - cell) {\n"
				+ "        return textureLod(orbH0, p / (2.0 * orbFieldA.w) + 0.5, max(log2(cell / orbFieldB.y), 0.0)).r;\n"
				+ "    }\n"
				+ "    return textureLod(orbH1, p / (2.0 * orbFieldB.x) + 0.5, max(log2(cell / orbFieldB.z), 0.0)).r;\n"
				+ "}\n"
				+ "void main() {\n"
				+ (WarpShaders.DEBUG ? "    orbMat = 0u;\n" : "")
				+ "    float h = orbHeight(gIdx.xy, gIdx.z);\n"
				// (relative to the camera, as Distant Horizons' land is handed to the warp)
				+ "    vec3 orbPos = vec3(gIdx.x + orbFieldA.x, h + orbFieldA.z, gIdx.y + orbFieldA.y);\n"
				// (the 16-block cell the vertex lies in, as the game's own sections are: the field's middle is on that grid)
				+ "    warp_section = vec3(floor(gIdx.x / 16.0) * 16.0 + orbFieldA.x, orbPos.y, floor(gIdx.y / 16.0) * 16.0 + orbFieldA.y);\n"
				+ "    Warped orbW = world_warp(orbPos, 0u);\n"
				+ "    orbHome = orbPos;\n"
				+ "    orbAt = orbW.pos;\n"
				+ "    orbCut = orbW.tint.r < 0.0 ? 1.0 : 0.0;\n"
				+ "    orbTint = orbW.tint;\n"
				+ "    vPos = vec4(gIdx.x, h, gIdx.y, 0.0);\n"
				+ "    vBlockPos = vPos.xyz;\n"
				+ "    vNormalIndex = 1u;\n"
				+ "    vTextureTileId = 0u;\n"
				+ "    vModelUv = vec2(0.0);\n"
				+ "    vUsesModelUv = 0u;\n"
				+ "    vertexColor = vec4(1.0);\n"
				+ "    vertexWorldPos = orbW.pos;\n"
				+ "    vertexYPos = h;\n"
				+ "    vec3 orbDrawn = orbW.pos;\n"
				+ "    float orbPu = max(orbPushG.w, 0.0);\n"
				+ "    if (orbPushG.z > 0.0 && length(orbPos.xz - orbPushG.xy) < orbPushG.z * 1.1 + gIdx.z) {\n"
				+ "        orbPu = " + PUSH + ";\n"
				+ "    }\n"
				+ "    if (orbPu > 0.0 && dot(orbDrawn, orbDrawn) > 1.0) {\n"
				+ "        orbDrawn += normalize(orbDrawn) * orbPu;\n"
				+ "    }\n"
				+ "    gl_Position = uCombinedMatrix * vec4(orbDrawn, 1.0);\n"
				+ "    if (uFrameMod8 > 0.0) {\n"
				+ "        gl_Position.xy += jitterOffsets[int(uFrameMod8)] * (gl_Position.w / vec2(uViewWidth, uViewHeight));\n"
				+ "    }\n"
				+ "}\n";
	}

	/**
	 * The grid's fragment shader: Distant Horizons' terrain fragment shader with the warp joined as for its own land (`dhFragment`, the
	 * output of WarpShaders.dhFragment), its colour and light read from the field where Distant Horizons reads its vertex's.
	 */
	static String fragment(String dhFragment) {
		String s = dhFragment;
		s = once(s, "in vec2 orbLight;\n", "vec2 orbLight;\n");
		String fn = "uniform sampler2D orbCA0;\nuniform sampler2D orbLA0;\nuniform sampler2D orbCW0;\nuniform sampler2D orbLW0;\n"
				+ "uniform sampler2D orbCA1;\nuniform sampler2D orbLA1;\nuniform sampler2D orbCW1;\nuniform sampler2D orbLW1;\n"
				+ "uniform sampler2D uLightMap;\n"
				+ "uniform vec4 orbFieldA;\n"
				+ "uniform vec4 orbFieldB;\n"
				+ "uniform float orbShade;\n"
				+ "uniform vec4 orbKeepG;\n"
				+ "uniform vec2 orbKeepH;\n"
				+ "uniform vec4 orbPushG;\n"
				+ "uniform float orbKeepS;\n"
				+ "uniform sampler2D orbTA0;\n"
				+ "uniform sampler2D orbAtlas;\n"
				+ "uniform sampler2D orbH0;\n"
				+ "uniform vec4 orbTex;\n"
				+ SODIUM_DRAWS
				+ "in vec3 orbTint;\n"
				+ "float orbSs(float a, float b, float x) { float u = clamp((x - a) / (b - a), 0.0, 1.0); return u * u * (3.0 - 2.0 * u); }\n"
				+ "vec3 orbLit(vec2 l) { return texture(uLightMap, vec2((l.y * 15.0 + 0.5) / 16.0, (l.x * 15.0 + 0.5) / 16.0)).rgb; }\n"
				+ "vec4 orbGrid() {\n"
				// (`near`: the real chunks drawn within the band's inner edge, the grid from it out, under them in the band (Distant Horizons'
				// own clip is off then); left out only where Sodium really draws: within its reach up and down too, so flying high over the land
				// the grid fills what Sodium leaves)
				+ "    if (orbFieldB.w > 0.0 && dot(orbHome.xz, orbHome.xz) < orbFieldB.w * orbFieldB.w && orbSodiumDraws(orbHome)) {\n"
				+ "        discard;\n"
				+ "    }\n"
				// (`early`: the zone round the target left to the real land. Fold round 2, `blend` (the owner's hole flying high): the grid no longer
				// gives way to Distant Horizons' land by leaving pixels out, which left a hole wherever its land wasn't drawn after all (its clip,
				// its culling, a high camera); it lies behind it instead (the vertex shader pushes it back along the eye's ray there: orbPushG), so
				// Distant Horizons' land is in front where it draws, dithered out by its own share as it hands over, and the grid fills the rest.
				// Only Sodium's kept sections in the zone are left out, where Sodium really draws them (its lists))
				// (`-Dorbital.fold.native.behind=off`, orbPushG.w -1: the grid gives way by leaving pixels out, as `after` drew it)
				+ "    if (orbPushG.w < 0.0) {\n"
				+ "        if (orbKeepG.z > 0.0) {\n"
				+ "            vec2 orbKo = orbHome.xz - orbKeepG.xy;\n"
				+ "            float orbE = fract(52.9829189 * fract(dot(gl_FragCoord.xy + vec2(5.588238, 3.137), vec2(0.06711056, 0.00583715))));\n"
				+ "            float orbN = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));\n"
				+ "            float orbO = floor(orbKeepG.w * 0.5);\n"
				+ "            if (length(orbKo) < orbKeepG.z * (1.0 - 0.08 * orbE)) {\n"
				+ "                if (length(orbHome.xz) < orbKeepH.x && orbSodiumDraws(orbHome) ? orbKeepS > 0.999 : orbN < orbKeepG.w - 2.0 * orbO) {\n"
				+ "                    discard;\n"
				+ "                }\n"
				+ "            } else if (orbN < orbO / 255.0 && length(orbHome.xz) >= orbKeepH.y) {\n"
				+ "                discard;\n"
				+ "            }\n"
				+ "        }\n"
				+ "    } else if (orbKeepG.z > 0.0 && orbKeepS > 0.999 && length(orbHome.xz) < orbKeepH.x) {\n"
				+ "        float orbE = fract(52.9829189 * fract(dot(gl_FragCoord.xy + vec2(5.588238, 3.137), vec2(0.06711056, 0.00583715))));\n"
				+ "        if (length(orbHome.xz - orbKeepG.xy) < orbKeepG.z * (1.0 - 0.08 * orbE) && orbSodiumDraws(orbHome)) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "    }\n"
				+ "    vec2 p = orbHome.xz - orbFieldA.xy;\n"
				// (the field's texels a pixel covers, as a mip level, at most 2: where the warp squeezes the land the footprint is huge, and
				// averaging that far mixed water, land and nothing into wrong colours)
				+ "    float px = max(length(dFdx(p)), length(dFdy(p)));\n"
				+ "    vec4 ca; vec4 la; vec4 cw; vec4 lw;\n"
				+ "    if (max(abs(p.x), abs(p.y)) < orbFieldA.w) {\n"
				+ "        float s = 0.5 / orbFieldA.w; vec2 uv = p * s + 0.5; float l = clamp(log2(px / orbFieldB.y), 0.0, 2.0);\n"
				+ "        ca = textureLod(orbCA0, uv, l); la = textureLod(orbLA0, uv, l); cw = textureLod(orbCW0, uv, l); lw = textureLod(orbLW0, uv, l);\n"
				+ "    } else {\n"
				+ "        float s = 0.5 / orbFieldB.x; vec2 uv = p * s + 0.5; float l = clamp(log2(px / orbFieldB.z), 0.0, 2.0);\n"
				+ "        ca = textureLod(orbCA1, uv, l); la = textureLod(orbLA1, uv, l); cw = textureLod(orbCW1, uv, l); lw = textureLod(orbLW1, uv, l);\n"
				+ "    }\n"
				// (no land there: as where Distant Horizons has none)
				+ "    if (ca.a < 0.5 && cw.a < 0.02) {\n"
				+ "        discard;\n"
				+ "    }\n"
				+ "    float t = orbWarp[0].w;\n"
				+ "    vec2 al = la.rg / max(la.b, 1.0e-4);\n"
				+ "    vec3 raw = ca.rgb / max(ca.a, 1.0e-4);\n"
				// (Fold round 2, `after`, the grid looked flat in shape and light. Near (a block or more a pixel) the
				// block's own column: its top, where the grid's surface lies at the block's height, lit and textured as Distant Horizons lays
				// its tile on a top; where the surface runs between two blocks' heights, a side, shaded as a block's side; so the relief reads as
				// blocks, not a smooth sheet)
				+ "    float orbSide = -1.0;\n"
				+ "    if (orbTex.x > 0.5 && max(abs(p.x), abs(p.y)) < orbFieldA.w) {\n"
				+ "        float tw = 1.0 - orbSs(0.7, 1.8, px);\n"
				+ "        if (tw > 0.0) {\n"
				+ "            ivec2 bt = ivec2(floor(p * (0.5 / orbFieldA.w) * orbTex.y + 0.5 * orbTex.y));\n"
				+ "            float hb = texelFetch(orbH0, bt, 0).r;\n"
				+ "            float wy = orbHome.y - orbFieldA.z;\n"
				+ "            orbSide = abs(wy - hb) > 0.55 ? tw : 0.0;\n"
				+ "            vec4 tt = texelFetch(orbTA0, bt, 0);\n"
				+ "            uint id = uint(tt.r * 255.0 + 0.5) | (uint(tt.g * 255.0 + 0.5) << 8u);\n"
				+ "            if (id != 0u && ca.a > 0.5) {\n"
				+ "                vec2 sz = vec2(textureSize(orbAtlas, 0));\n"
				+ "                vec2 o = vec2(float(id % 256u), float(id / 256u)) * 16.0;\n"
				+ "                vec2 wp = orbHome.xz + orbWarp[4].xz + orbWarp[5].xz;\n"
				+ "                vec2 wy2 = vec2(wp.x, wy);\n"
				// (a side: the tile run up the side, as on a block's face; a top: across it)
				+ "                vec2 bu = orbSide > 0.0 ? fract(vec2(wp.x + wp.y, -wy)) : fract(wp);\n"
				+ "                vec4 tile = textureGrad(orbAtlas, (o + bu * 16.0) / sz, dFdx(wp) * 16.0 / sz, dFdy(wp) * 16.0 / sz);\n"
				+ "                vec4 avg = textureLod(orbAtlas, (o + 8.0) / sz, 4.0);\n"
				+ "                vec3 base = raw / max(mix(vec3(1.0), avg.rgb * 2.0, avg.a), vec3(0.05));\n"
				+ "                vec3 tx = mix(base, clamp(base * tile.rgb * 2.0, 0.0, 1.0), tile.a);\n"
				+ "                raw = mix(raw, tx, tw);\n"
				+ "            }\n"
				+ "        }\n"
				+ "    }\n"
				+ "    vec3 col = orbLit(al) * raw;\n"
				// (`shade`, pre-release round: the field holds the land's tops only, so a cliff's slope took its top's full brightness and read
				// as a smear; shaded here by the slope's facing as the game shades a block's sides (up 1, north/south 0.8, east/west 0.6))
				+ "    if (orbShade > 0.5) {\n"
				+ "        vec3 n = normalize(cross(dFdx(orbHome), dFdy(orbHome)));\n"
				+ "        float sl = n.y * n.y + 0.8 * n.z * n.z + 0.6 * n.x * n.x;\n"
				// (near, by block: a top as bright as a top, a side as a block's side facing the way the slope does)
				+ "        if (orbSide >= 0.0) {\n"
				+ "            vec2 hn = normalize(n.xz + vec2(1.0e-5));\n"
				+ "            float side = 0.8 * hn.y * hn.y + 0.6 * hn.x * hn.x;\n"
				+ "            sl = mix(sl, orbSide > 0.0 ? side : 1.0, orbSide > 0.0 ? orbSide : 1.0 - orbSs(0.7, 1.8, px));\n"
				+ "        }\n"
				+ "        col *= sl;\n"
				+ "    }\n"
				+ "    orbLight = vec2(al.x * 15.0, al.y * 15.0);\n"
				+ "    if (cw.a >= 0.02) {\n"
				+ "        vec2 wl = lw.rg / max(lw.b, 1.0e-4);\n"
				+ "        vec3 wc = orbLit(wl) * cw.rgb / cw.a;\n"
				// (the floor under it as the warp paints it: dark where the sky doesn't reach, from the fold; the water made solid as Distant
				// Horizons' is, from the tear: world_fragment's own two rules, for the one surface the field has where it has two)
				+ "        if (al.x * 15.0 < 5.0 && t > 18.5 && t < 48.7) {\n"
				+ "            col = mix(col, vec3(0.03, 0.027, 0.03), orbSs(18.5, 19.5, t));\n"
				+ "        }\n"
				+ "        float a = cw.a;\n"
				+ "        if (a < 0.98) {\n"
				+ "            a = mix(a, 0.97, orbSs(16.0, 19.0, t) * (1.0 - orbSs(48.5, 49.3, t)));\n"
				+ "        }\n"
				+ "        col = ca.a < 0.5 ? wc : mix(col, wc, a);\n"
				+ "        orbLight = vec2(wl.x * 15.0, wl.y * 15.0);\n"
				// (world_fragment told the water's own alpha, as Distant Horizons' water is: its rules tell water by it (no rock paint on
				// its underside, nothing done to see-through water); what is drawn is opaque all the same, the floor already under it)
				+ "        return vec4(col * orbTint, a);\n"
				+ "    }\n"
				+ "    return vec4(col * orbTint, 1.0);\n"
				+ "}\n";
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("^void\\s+main\\s*\\(\\s*\\)\\s*\\{", java.util.regex.Pattern.MULTILINE).matcher(s);
		if (!m.find()) {
			throw new IllegalStateException("no main() in Distant Horizons' fragment shader");
		}
		s = s.substring(0, m.start()) + fn + s.substring(m.start());
		s = once(s, "    fragColor = vertexColor;\n", "    fragColor = orbGrid();\n");
		s = once(s, "        fragColor = orbP.color;\n", "        fragColor = vec4(orbP.color.rgb, 1.0);\n");
		return s;
	}

	/**
	 * GLSL: whether Sodium draws the land at `h` (from the camera): its section (16 blocks on the world's grid; `orbSodium.yzw` the camera's
	 * place in its own) within Sodium's search distance (`orbSodium.x`) across the ground and up and down, as its OcclusionCuller tests a
	 * section's nearest point (a cylinder, not a sphere). Shared with FoldFar's fragment shader.
	 */
	static final String SODIUM_DRAWS = "uniform vec4 orbSodium;\n"
			// (Fold round 2, `blend`: the sections Sodium really draws this frame, read from its render lists (SodiumDrawn): a bit per section
			// up a column, SodiumDrawn.SIDE columns a side round the camera's section; orbSodiumM.x 1 when read, y the camera section's bit)
			+ "uniform usampler2D orbSodiumMask;\n"
			+ "uniform vec4 orbSodiumM;\n"
			+ "float orbNear0(float lo) { return lo > 0.0 ? lo : (lo + 16.0 < 0.0 ? lo + 16.0 : 0.0); }\n"
			+ "bool orbSodiumDraws(vec3 h) {\n"
			+ "    if (orbSodiumM.x > 0.5) {\n"
			+ "        vec3 sc = floor((h + orbSodium.yzw) / 16.0);\n"
			+ "        ivec2 c = ivec2(sc.xz) + " + SodiumDrawn.MID + ";\n"
			+ "        int y = int(sc.y + orbSodiumM.y);\n"
			+ "        if (c.x < 0 || c.y < 0 || c.x >= " + SodiumDrawn.SIDE + " || c.y >= " + SodiumDrawn.SIDE + " || y < 0 || y > 31) {\n"
			+ "            return false;\n"
			+ "        }\n"
			+ "        return ((texelFetch(orbSodiumMask, c, 0).r >> uint(y)) & 1u) != 0u;\n"
			+ "    }\n"
			+ "    if (orbSodium.x <= 0.0) {\n"
			+ "        return true;\n"
			+ "    }\n"
			+ "    vec3 lo = floor((h + orbSodium.yzw) / 16.0) * 16.0 - orbSodium.yzw;\n"
			+ "    vec3 n = vec3(orbNear0(lo.x), orbNear0(lo.y), orbNear0(lo.z));\n"
			+ "    return n.x * n.x + n.z * n.z < orbSodium.x * orbSodium.x && abs(n.y) < orbSodium.x;\n"
			+ "}\n";

	private static String once(String s, String from, String to) {
		int at = s.indexOf(from);
		if (at < 0 || s.indexOf(from, at + 1) >= 0) {
			throw new IllegalStateException("not found once in the shader: " + from.trim());
		}
		return s.substring(0, at) + to + s.substring(at + from.length());
	}

	/** The GL state the capture changes, put back after. */
	record Saved(int fb, int readFb, int[] vp, int prog, int vao, int arrayBuf, int act, int tex7, int tex8, boolean depth, int depthFunc,
			boolean depthMask, boolean[] blend, boolean cull, boolean scissor, int[] poly, float[] clear, double clearDepth, boolean[] mask) {
		static Saved take() {
			int[] vp = new int[4];
			GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, vp);
			int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			int t7 = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
			int t8 = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
			GL13C.glActiveTexture(act);
			int[] poly = new int[2];
			GL11C.glGetIntegerv(GL11C.GL_POLYGON_MODE, poly);
			float[] clear = new float[4];
			GL11C.glGetFloatv(GL11C.GL_COLOR_CLEAR_VALUE, clear);
			// (blend on or off and the colour mask are each draw buffer's own (fd2-early, as the far land's fix of 2026-12-05): put back with
			// the plain calls every buffer took buffer 0's, behind the back of the game's backend, which keeps its own copy per buffer)
			int bufs = Math.max(1, Math.min(16, GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS)));
			boolean[] bl = new boolean[bufs];
			boolean[] mk = new boolean[bufs * 4];
			ByteBuffer m = BufferUtils.createByteBuffer(16);
			for (int i = 0; i < bufs; i++) {
				bl[i] = GL30C.glIsEnabledi(GL11C.GL_BLEND, i);
				m.clear();
				GL30C.glGetBooleani_v(GL11C.GL_COLOR_WRITEMASK, i, m);
				for (int c = 0; c < 4; c++) {
					mk[i * 4 + c] = m.get(c) != 0;
				}
			}
			return new Saved(GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), vp,
					GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING),
					GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING), act, t7, t8, GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST),
					GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC), GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK), bl,
					GL11C.glIsEnabled(GL11C.GL_CULL_FACE), GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST), poly, clear,
					GL11C.glGetDouble(GL11C.GL_DEPTH_CLEAR_VALUE), mk);
		}

		void put() {
			GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, fb);
			GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, readFb);
			GL11C.glViewport(vp[0], vp[1], vp[2], vp[3]);
			GL20C.glUseProgram(prog);
			GL30C.glBindVertexArray(vao);
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuf);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE8);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex8);
			GL13C.glActiveTexture(GL13C.GL_TEXTURE7);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex7);
			GL13C.glActiveTexture(act);
			set(GL11C.GL_DEPTH_TEST, depth);
			GL11C.glDepthFunc(depthFunc);
			GL11C.glDepthMask(depthMask);
			for (int i = 0; i < blend.length; i++) {
				if (blend[i]) {
					GL30C.glEnablei(GL11C.GL_BLEND, i);
				} else {
					GL30C.glDisablei(GL11C.GL_BLEND, i);
				}
				GL30C.glColorMaski(i, mask[i * 4], mask[i * 4 + 1], mask[i * 4 + 2], mask[i * 4 + 3]);
			}
			set(GL11C.GL_CULL_FACE, cull);
			set(GL11C.GL_SCISSOR_TEST, scissor);
			GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, poly[0]);
			GL11C.glClearColor(clear[0], clear[1], clear[2], clear[3]);
			GL11C.glClearDepth(clearDepth);
		}

		private static void set(int cap, boolean on) {
			if (on) {
				GL11C.glEnable(cap);
			} else {
				GL11C.glDisable(cap);
			}
		}
	}

	/** DhWarp's reach, without a dependency loop at class load. */
	private static final class DhWarpReach {
		static float reach() {
			return DhWarp.reachNow();
		}
	}
}
