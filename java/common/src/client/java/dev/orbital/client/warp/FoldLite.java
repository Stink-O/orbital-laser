package dev.orbital.client.warp;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiHorizontalQuality;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import dev.orbital.OrbitalMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * The Fold drawing less of Distant Horizons' far land (perf loop, `jc14-foldlite`, 2026-12-01): options that LOOK SIMILAR, not the same,
 * each behind its own switch, OFF by default except dhq=low, ON since 2026-12-01 at the owner's word after the side-by-side pictures
 * (`-Dorbital.fold.lite.dhq=off` for the old picture). With every switch off nothing here does anything.
 * Only while the Fold's warp is on and Distant Horizons draws its land through it (DhWarp).
 * <ul>
 * <li>{@link #dhq} (`-Dorbital.fold.lite.dhq=low|lowest`, `mcctl foldlite dhq ...`): Distant Horizons' own Horizontal Quality lowered
 * while the Fold's warp is on, through its API (an API value, never written to its config file; cleared the moment the warp is off).
 * Its detail then falls off nearer the player (MEDIUM halves its land's cells every 192 blocks, LOW every 128, LOWEST every 64): fewer,
 * bigger triangles for the same land. Distant Horizons rebuilds the sections whose level changes in the background.</li>
 * <li>{@link #reach} (`-Dorbital.fold.lite.reach=BLOCKS`): the Fold told its far land ends nearer while the sphere is shut (eased in as
 * it closes, out as it gives way). The warp is built for any reach (Horizon's far terrain is the player's setting: "wherever that
 * is, the land's end comes as far round the tube"), so the sphere still closes; it is made of less land, stretched further round.</li>
 * <li>{@link #cut} (`-Dorbital.fold.lite.cut=on`): from the swell on, Distant Horizons' sections lying wholly past the warp's own end
 * of the land (FW_END_K of the reach from the player) are not drawn: the warp's pixels drop every one of them anyway (fold_warp.wgsl's
 * "the far land's end"), so this alone changes nothing on screen; it is what makes a nearer {@link #reach} pay.</li>
 * </ul>
 */
public final class FoldLite {
	private FoldLite() {}

	/** "off", "low" or "lowest". */
	public static volatile String dhq = System.getProperty("orbital.fold.lite.dhq", "low");
	/** Blocks; 0: off (the far land's own reach, as ever). */
	public static volatile float reach = Float.parseFloat(System.getProperty("orbital.fold.lite.reach", "0"));
	public static volatile boolean cut = "on".equals(System.getProperty("orbital.fold.lite.cut"));
	/** For measuring only (`mcctl foldlite force low|lowest|off`): the quality set now, strike or not, so held frames can wait for it. */
	public static volatile String force = "off";

	/** {@link #dhq} also while FoldNative's grid is on (outside its window), as before Fold round 2. */
	static final boolean WITH_NATIVE = "on".equals(System.getProperty("orbital.fold.lite.native"));
	/** The clock from which {@link #dhq} applies: where the ripples' programs end (WarpRender.leanNow, 18.45 s). */
	static final float Q_FROM = 18.45f;
	/** fold_warp.wgsl's FW_FOLD (the land's end drops land from tau over it) and FW_END (fw_live), FW_END_K. */
	private static final float FW_FOLD = 19.0f, FW_END = 56.7f, FW_END_K = 0.97f;
	/** Room for where the warp has the player against the camera (the server's place, a tick or two behind), blocks. */
	private static final double ROOM = 48.0;

	private static boolean qSet;
	private static String qWas = "off";
	private static boolean saidQ;
	private static double camX, camZ, cutR2;
	private static boolean cutting;
	private static int culled;
	private static int lastCulled;

	/** The Fold's warp is on now (DhWarp draws its far land through it). */
	private static boolean foldOn() {
		return "fold".equals(WorldWarp.source()) && WorldWarp.active();
	}

	private static float clock() {
		return WorldWarp.params()[3];
	}

	/**
	 * The reach the far land is told now, given its own `own` (DhWarp.reach): `own` but while the sphere is shut, where it eases to
	 * {@link #reach} as the sphere closes ({@link #IN0} to {@link #IN1}) and back as the tube gives way ({@link #OUT0} to {@link #OUT1}):
	 * the land then slides round the walls with everything else moving. Outside that the land's end shows (the swell's rising rim, the
	 * slams' horizon), and a nearer one would show there.
	 */
	static float reach(float own) {
		float r = reach;
		if (r <= 0f || !foldOn()) {
			return own;
		}
		float k = ss(IN0, IN1, clock()) * (1f - ss(OUT0, OUT1, clock()));
		return own + (Math.min(own, Math.max(r, 480f)) - own) * k;
	}

	/** fold_warp.wgsl's fw_shut closes the hole from 32.5 to 36.4 s; the tube lets go at FW_LETGO, 40.95, and runs back to 42.3. */
	static final float IN0 = 33.5f, IN1 = 36.0f, OUT0 = 40.5f, OUT1 = 42.3f;

	private static float ss(float a, float b, float x) {
		float u = Math.min(Math.max((x - a) / (b - a), 0f), 1f);
		return u * u * (3f - 2f * u);
	}

	/** Each frame Distant Horizons draws, before it (render thread), with the reach it is told now. */
	static void frame(float told) {
		lastCulled = culled;
		culled = 0;
		boolean on = foldOn();
		// ---- the quality ----
		// (from just before the swell to the warp's end: in the ripples it bought nothing, and its bigger sections lie wholly far out
		// less often, so fewer took the ripples' lighter far program (DhWarp.far): 2 ms more a frame there. Coarser is at once (its
		// coarser levels are kept), finer again takes it ~6 s, the old drawn till the new is in)
		// (not while FoldNative's grid stands in for its land: none of its sections are drawn then; and not at all while FoldNative is on
		// (Fold round 2, fd2-early, from the `carve` agent): under Option B it was lowered only from the grid's end, 47.5 s, to the warp's,
		// 56.7 s, and putting it back then made Distant Horizons rebuild its land with the crater on screen, which held the carve-out
		// back. `-Dorbital.fold.lite.native=on`: lowered then as before)
		boolean fold = on && clock() >= Q_FROM && !FoldNative.replacing() && (WITH_NATIVE || !FoldNative.standsIn());
		String want = !"off".equals(force) ? force : fold ? dhq : "off";
		if (!want.equals(qWas)) {
			setQuality(want);
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] FoldLite: Distant Horizons' quality {} (the warp's clock {})", "off".equals(want) ? "its own again" : want, clock());
			qWas = want;
		}
		// ---- the cut ----
		float t = on ? clock() : 0f;
		cutting = on && cut && told > 0f && t >= FW_FOLD + 0.1f && t < FW_END - 0.1f;
		if (cutting) {
			Vec3 c = Minecraft.getInstance().gameRenderer.mainCamera().position();
			camX = c.x;
			camZ = c.z;
			double r = FW_END_K * told + ROOM;
			cutR2 = r * r;
		}
	}

	/** Whether a section of far land (its least corner and width, blocks) lies wholly past the warp's end of the land: not drawn. */
	static boolean cuts(int minX, int minZ, int width) {
		if (!cutting) {
			return false;
		}
		double dx = Math.max(Math.max(minX - camX, camX - (minX + width)), 0.0);
		double dz = Math.max(Math.max(minZ - camZ, camZ - (minZ + width)), 0.0);
		if (dx * dx + dz * dz > cutR2) {
			culled++;
			return true;
		}
		return false;
	}

	/**
	 * Set through Distant Horizons' API its quality fires its "reload the LODs" listener: all of its far land is dropped and built again,
	 * none drawn for a second or two. So by default the value is put where its API puts it (the config entry's `apiValue`, which its quad
	 * tree reads every tick) without that listener: the tree then swaps each section's level as it does when the player moves, the old
	 * drawn until the new is in. `-Dorbital.fold.lite.dhqreload=on`: through the API, the reload with it (for comparing).
	 */
	public static volatile boolean viaApi = "on".equals(System.getProperty("orbital.fold.lite.dhqreload"));
	private static java.lang.reflect.Field apiField;
	private static Object entry;

	/** Its value put in quietly; false if that can't be done here (another Distant Horizons). */
	private static boolean quiet(EDhApiHorizontalQuality e) {
		try {
			if (entry == null) {
				entry = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Quality").getField("horizontalQuality").get(null);
				apiField = entry.getClass().getDeclaredField("apiValue");
				apiField.setAccessible(true);
			}
			apiField.set(entry, e);
			return true;
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: Distant Horizons' quality can't be set without its reload here ({}): through its API", t.toString());
			viaApi = true;
			return false;
		}
	}

	private static void setQuality(String q) {
		try {
			IDhApiConfigValue<EDhApiHorizontalQuality> v = DhApi.Delayed.configs.graphics().horizontalQuality();
			if ("off".equals(q)) {
				if (qSet) {
					if (viaApi || !quiet(null)) {
						v.clearValue();
					}
					qSet = false;
				}
				return;
			}
			EDhApiHorizontalQuality e = "lowest".equals(q) ? EDhApiHorizontalQuality.LOWEST : EDhApiHorizontalQuality.LOW;
			boolean ok = !viaApi && quiet(e) || v.setValue(e);
			qSet = true;
			if (!saidQ) {
				saidQ = true;
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] the Fold's far land drawn at Distant Horizons' {} quality while its warp is on ({})", e, ok ? "set" : "refused");
			}
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: Distant Horizons' quality could not be set for the Fold ({})", t.toString());
			dhq = "off";
		}
	}

	public static String describe() {
		return "dhq " + dhq + (viaApi ? " (api)" : "") + " force " + force + " applied " + qWas + " reach " + (int) reach + " cut " + (cut ? "on" : "off") + " cutting " + cutting + " culled " + lastCulled;
	}
}
