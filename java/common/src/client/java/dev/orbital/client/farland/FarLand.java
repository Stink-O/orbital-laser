package dev.orbital.client.farland;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.orbital.Laser;
import dev.orbital.Net;
import dev.orbital.OrbitalMod;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.farland.FarField;
import dev.orbital.farland.FarFollow;
import dev.orbital.farland.FarLandNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

/**
 * The far land, the client half (the port's own; LOOK: on without Distant Horizons or Voxy by default, the owner 2026-12-05): for a player without Distant
 * Horizons, a coarse land past the render distance while a strike is drawn, made by the server (dev.orbital.farland) and drawn here
 * (FarLandDraw), fading in as it comes and out a while after the last strike.
 *
 * <p>The switch: `-Dorbital.farland=on|off|auto|always` (default `auto`: only under strikes, and only without a far-land mod of its own,
 * Distant Horizons or Voxy; `on` even with one, for comparing, and it then covers that mod's land; `always`: all the time while playing,
 * not only under strikes, again only without Distant Horizons or Voxy, beside them it acts as `auto`), `mcctl farland
 * on|off|auto|always|show|hide`, the wheel's FAR LAND row (STRIKES, ALWAYS, OFF), `/orbital farland on|off|auto|always`. With it on, each
 * strike begun (NetClient's StrikeFx) asks the server for the field round the player, unless the one it has still fits (made round
 * a place within 256 blocks, for this render distance). While the Fold's warp is on it is drawn as FoldNative's grid through that warp,
 * its field filled from this one (client/warp/FoldFar, Fold round 2 `nodh`); with that off (`-Dorbital.fold.native.far=off`) it stands
 * aside through the Fold, as before. Not drawn under an Iris shader pack, or with the camera in fluid.
 */
public final class FarLand {
	private FarLand() {}

	/**
	 * What the far land is for: OFF; ON (under strikes, even beside a far-terrain mod: for measuring); AUTO (under strikes, only without
	 * Distant Horizons or Voxy: the default, the owner 2026-12-05); ALWAYS (all the time while playing, followed as the player moves, only
	 * without Distant Horizons or Voxy: beside them as AUTO, which draws none).
	 */
	public enum Mode { OFF, ON, AUTO, ALWAYS }

	/**
	 * Kept by ClientState (`farland=`); the wheel's FAR LAND row and `/orbital farland on|off|auto|always` set it.
	 * `-Dorbital.farland=` wins over the kept one.
	 */
	public static volatile Mode mode = parse(System.getProperty("orbital.farland", "auto"));
	/** Whether `-Dorbital.farland=` was given (then the kept setting is not read). */
	public static final boolean PROP = System.getProperty("orbital.farland") != null;
	/** Measuring only (`mcctl farland hide`): drawn or not this frame, the rest as ever (the A/B of the stills, a frame apart). */
	public static volatile boolean hidden;
	/** Measuring only (`-Dorbital.farland.merge=off`, `mcctl farland merge off`): drawn, but not handed to the strike passes' depth. */
	public static volatile boolean merge = !"off".equals(System.getProperty("orbital.farland.merge"));
	/** Measuring only (`-Dorbital.farland.fog=off`, `mcctl farland fog off`): the game's own fog left as it is while it shows. */
	public static volatile boolean fogPush = !"off".equals(System.getProperty("orbital.farland.fog"));

	public static Mode parse(String s) {
		return switch (s == null ? "" : s.toLowerCase(java.util.Locale.ROOT)) {
			case "on", "true" -> Mode.ON;
			case "auto" -> Mode.AUTO;
			case "always" -> Mode.ALWAYS;
			default -> Mode.OFF;
		};
	}

	private static final boolean FAR_MOD = dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons")
			|| dev.orbital.platform.Services.PLATFORM.isModLoaded("voxy");

	/** Whether Distant Horizons or Voxy is installed (they draw the far land: the wheel's FAR LAND row is not shown). */
	public static boolean farMod() {
		return FAR_MOD;
	}

	/** Whether this client wants far land under its strikes (and, with {@link #always}, at all times). */
	public static boolean wants() {
		return wants(mode, FAR_MOD) || mode != Mode.OFF && packFold();
	}

	/** With Distant Horizons under a shader pack: wanted for the Fold only (loaded, or under way), whose grid is made from it (FoldFar.overDh). */
	private static boolean packFold() {
		return dev.orbital.client.warp.FoldFar.overDh() && ("fold".equals(dev.orbital.client.ClientState.laser) || System.currentTimeMillis() < foldUntil
				|| "fold".equals(dev.orbital.client.warp.WorldWarp.source()));
	}

	/** Whether the far land is shown all the time and follows the player (FAR LAND: ALWAYS, with no far-terrain mod to draw it). */
	public static boolean always() {
		return always(mode, FAR_MOD);
	}

	/** {@link #wants} for a mode, with or without a far-terrain mod: ON always; AUTO and ALWAYS (which beside a far-terrain mod is AUTO) without one. */
	static boolean wants(Mode m, boolean farMod) {
		return m == Mode.ON || (m == Mode.AUTO || m == Mode.ALWAYS) && !farMod;
	}

	static boolean always(Mode m, boolean farMod) {
		return m == Mode.ALWAYS && !farMod;
	}

	/** The mode as it is kept (ClientState's `farland=`), the word `parse` reads back. */
	public static String key(Mode m) {
		return m.name().toLowerCase(java.util.Locale.ROOT);
	}

	/** How long the far land stays after the last strike's clock ends (s), and how long it takes to fade in and out (s). */
	static final float LINGER = 20f, FADE_IN = 1.5f, FADE_OUT = 3f;
	/**
	 * How soon after a strike begins the land as it will leave it is asked for (s; sent once a field is held): the server makes that
	 * field once the strike's land is done, before it lets it go (FarLandServer.holdLand). A laser index this much over its own marks the
	 * ask (FarLandNet.REFRESH; REFRESH_NOW: the land again at once).
	 */
	static final float REFRESH_AFTER_START = 1f;
	public static final int REFRESH = FarLandNet.REFRESH;
	/** When the Fold's land is asked for again (its clock, s): just after its reveal (FdGeo.FD_REVEAL, 48.67 s). */
	static final float FOLD_REFRESH_AT = 49.2f;

	private static byte[] raw;
	private static boolean dirty, morph;
	/**
	 * When to ask for the land as the last strike will leave it (its craters, past the render distance), and for which strike; when to
	 * ask for the Fold's land again after its reveal (FoldFar's grid).
	 */
	private static long refreshAt, foldRefreshAt;
	private static int refreshStrike, refreshLaser;
	private static int fieldX, fieldZ, fieldRd, fieldStrike, fieldHole, fieldSea = 63;
	/** The dimension the field was made in (asked in), so it is drawn there and nowhere else; the dimension of the last ask. */
	private static ResourceKey<Level> fieldDim, askedDim;
	private static long askedAt;
	private static int askedX = Integer.MIN_VALUE, askedZ, askedRd;
	/** [always] When to ask for a field again as the player moves (FarFollow.Gate), the old field laid on the new one's cells for the morph, and the last reason asked. */
	private static final FarFollow.Gate GATE = new FarFollow.Gate();
	private static byte[] prevShifted;
	/** [always] The server won't follow this player (FAR LAND: ALWAYS off there): the far land shows under strikes only, as STRIKES, till it will. */
	private static boolean followRefused;
	private static String followWhy = "-";
	private static long visibleAt;
	private static int asksSent, fieldsGot;
	private static long showUntil;
	private static long foldUntil;
	private static float fade;
	private static long lastNs;
	private static boolean drewThisFrame;
	/** The Fold's warp is on and its grid isn't drawn this frame: nor is the far land (nor its fog pushed). */
	private static boolean foldSkip;
	private static String state = "idle";
	private static float lastMs, lastUploadMs, lastCarryMs;

	public static void register() {
		ClientPlatform.CLIENT.receive(FarLandNet.Field.TYPE, FarLand::field);
	}

	/**
	 * Asks for a field round the player if none fits (and none was asked for lately). `strike` and `laser` say what for (the log);
	 * false if nothing was sent.
	 */
	private static boolean askIfNeeded(int strike, int laser) {
		Minecraft mc = Minecraft.getInstance();
		long now = System.currentTimeMillis();
		if (mc.player == null) {
			return false;
		}
		int own = mc.options.getEffectiveRenderDistance();
		int rd = askRd(own, laser);
		int cx = FarField.middle(mc.player.getX()), cz = FarField.middle(mc.player.getZ());
		// (the Fold's grid takes a field made for its nearer render distance, or nearer still; every other strike the field for the player's
		// own render distance, as before (a field made for the Fold's was not drawn the same: `nodh`, nodh.md))
		boolean fits = raw != null && fieldDim == mc.level.dimension() && (rd < own ? fieldRd <= rd : fieldRd == rd) && Math.abs(fieldX - cx) <= 256
				&& Math.abs(fieldZ - cz) <= 256;
		boolean asking = askedX != Integer.MIN_VALUE && now - askedAt < 15_000 && (rd < own ? askedRd <= rd : askedRd == rd) && Math.abs(askedX - cx) <= 256
				&& Math.abs(askedZ - cz) <= 256 && askedDim == mc.level.dimension();
		if (fits || asking || !ClientPlatform.CLIENT.canSend(FarLandNet.Ask.TYPE)) {
			return false;
		}
		state = "asked";
		send(new FarLandNet.Ask(rd, strike, laser, always()), now, cx, cz);
		return true;
	}

	/** An ask goes out (the gate is told: one field in flight at a time), from `cx`, `cz` (the middle it will be made round) in this dimension. */
	private static void send(FarLandNet.Ask ask, long now, int cx, int cz) {
		askedAt = now;
		askedX = cx;
		askedZ = cz;
		askedRd = ask.rd();
		var level = Minecraft.getInstance().level;
		askedDim = level == null ? null : level.dimension();
		GATE.asked(now);
		asksSent++;
		ClientPlatform.CLIENT.send(ask);
	}

	/** Whether this dimension can have a far land (sky, no ceiling): the server makes none for the Nether and the End. */
	private static boolean skyDim(ClientLevel level) {
		return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
	}

	/**
	 * [always] FAR LAND: ALWAYS follows the player: a field is asked for as they join a world, change dimension, move far enough from the
	 * field's middle that the land past their chunks would show its hole (FarFollow.Gate: the threshold, the hysteresis, a gap between
	 * asks), or change the render distance. The new field is morphed into (the old one laid on its cells: FarField.carry).
	 */
	private static void follow(long now) {
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		var level = mc.level;
		if (!always() || p == null || level == null || !skyDim(level) || !ClientPlatform.CLIENT.canSend(FarLandNet.Ask.TYPE)) {
			return;
		}
		int rd = mc.options.getEffectiveRenderDistance();
		boolean have = raw != null;
		FarFollow.Why why = GATE.decide(now, have, fieldDim == level.dimension(), p.getX() - fieldX, p.getZ() - fieldZ, fieldRd, fieldHole, rd);
		if (why == null) {
			return;
		}
		followWhy = why.name().toLowerCase(java.util.Locale.ROOT);
		state = "asked to follow (" + followWhy + ")";
		send(new FarLandNet.Ask(rd, 0, FarFollow.FOLLOW, true), now, FarField.middle(p.getX()), FarField.middle(p.getZ()));
	}

	private static long prefetchCheck;

	/**
	 * The render distance to ask the server for land past (it makes none within it, less three chunks): the player's own, but for the Fold
	 * while its grid stands in for the far land (client/warp/FoldFar, `nodh`), whose land begins at FoldNative's cut (128 blocks: Sodium's
	 * sections past it are not drawn from the swell) and needs the far land from a little nearer: 112 blocks. `laser` the strike's, or -1
	 * (the laser loaded now).
	 */
	static int askRd(int rd, int laser) {
		boolean fold = laser >= 0 ? laser % REFRESH == Laser.FOLD.index() : "fold".equals(dev.orbital.client.ClientState.laser);
		if (!fold || !dev.orbital.client.warp.FoldFar.covers()) {
			return rd;
		}
		float near = dev.orbital.client.warp.FoldNative.near;
		return near < 0f ? rd : Math.max(2, Math.min(rd, (int) Math.floor((near + 32f) / 16f)));
	}

	/**
	 * While the player holds the Orbital Override, the field round them is asked for ahead of a strike (at most every 5 s, and only if
	 * the one it has doesn't fit): the server takes a few seconds to make it, and this way it is there as the strike begins.
	 */
	private static void prefetch() {
		long now = System.currentTimeMillis();
		if (now - prefetchCheck < 5_000 || !wants()) {
			return;
		}
		prefetchCheck = now;
		var p = Minecraft.getInstance().player;
		if (p != null && (p.getMainHandItem().getItem() instanceof dev.orbital.DesignatorItem || p.getOffhandItem().getItem() instanceof dev.orbital.DesignatorItem)) {
			askIfNeeded(-1, -1);
		}
	}

	/** A strike begins (NetClient, StrikeFx): ask for a field if this one wants it and the one it has doesn't fit. */
	public static void strikeBegun(Net.StrikeFx fx) {
		long now = System.currentTimeMillis();
		if (fx.laser() == Laser.FOLD.index()) {
			foldUntil = Math.max(foldUntil, now + (long) ((fx.length() - fx.offset() + 2f) * 1000));
		}
		if (!wants()) {
			return;
		}
		showUntil = Math.max(showUntil, now + (long) ((fx.length() - fx.offset() + LINGER) * 1000));
		if (raw != null && !FarLandDraw.uploaded()) {
			dirty = true;
		}
		// (the land as the strike will leave it, its craters, statues and wreckage, asked for now: the server makes it once the strike's
		// land is done, while it still holds it loaded. Asked 3 s before the clock's end until 2026-12-13, which was after the land was let
		// go early, the Colossi's statues read from the generator)
		refreshAt = now + (long) (REFRESH_AFTER_START * 1000);
		foldRefreshAt = 0L;
		if (fx.laser() == Laser.FOLD.index() && dev.orbital.client.warp.FoldFar.covers()) {
			// (the Fold's grid, FoldFar, from the far land's field: its land asked for again just after the reveal (48.67 s), its edits in by
			// then, so the grid shows the crater for the rest of the warp)
			foldRefreshAt = now + (long) (Math.max(1f, FOLD_REFRESH_AT - fx.offset()) * 1000);
		}
		refreshStrike = fx.id();
		refreshLaser = fx.laser();
		askIfNeeded(fx.id(), fx.laser());
	}

	/**
	 * Under an Iris shader pack the far land is drawn only as the Fold's grid (FoldFar.underPack), after the pack's picture
	 * (StrikeShader.renderLate); the plain far land, which would stand unlit by the pack past the pack's own fog, is not.
	 */
	public static boolean packGrid() {
		return dev.orbital.client.warp.FoldFar.underPack && dev.orbital.client.warp.FoldFar.covers() && dev.orbital.client.warp.FoldFar.standsIn();
	}

	/** An Iris shader pack is on (StrikeShader.render: the far land is not drawn under one, but as the Fold's grid): it is gone at once, and so is its fog. */
	public static void underShaderPack() {
		if (packGrid()) {
			return; // (drawn after the pack's picture: StrikeShader.renderLate)
		}
		if (fade > 0f) {
			fade = 0f;
			state = "shader pack";
		}
		drewThisFrame = false;
	}

	/** `/orbital stop`: every strike's picture ends now; the far land fades out. */
	public static void stop() {
		showUntil = Math.min(showUntil, System.currentTimeMillis());
		refreshAt = 0L;
		foldRefreshAt = 0L;
		foldUntil = 0L;
	}

	/**
	 * The client left the world (NetClient.leftWorld): the far land goes at once, and its field with it: it is that world's land (the
	 * next world, at the same place, would have taken it as fitting). Put back on the card's memory by the next frame (FarLandDraw.free).
	 */
	public static void forget() {
		stop();
		showUntil = 0L;
		fade = 0f;
		raw = null;
		dirty = false;
		morph = false;
		askedX = Integer.MIN_VALUE;
		fieldDim = askedDim = null;
		prevShifted = null;
		fieldHole = 0;
		GATE.reset();
		followRefused = false;
		state = "idle";
	}

	/** The player changed dimension (or world) while a field was asked for: a field for the dimension left is not this one's. */
	private static boolean forThisDimension() {
		var level = Minecraft.getInstance().level;
		return level != null && (askedDim == null || askedDim == level.dimension());
	}

	private static void field(FarLandNet.Field f) {
		long t0 = System.nanoTime();
		if (f.data().length == 0) {
			// (the server will make none: FAR LAND: ALWAYS is off there, this dimension has no sky, or it is at its cap: left alone a while)
			GATE.refused(System.currentTimeMillis());
			followRefused = f.hole() != FarLandNet.Field.REFUSED_BUSY;
			state = followRefused ? "refused" : "refused (busy)";
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: the server made none for this ask ({}): left alone for {} s", followRefused ? "it does not follow" : "it is busy",
					FarFollow.Gate.REFUSED_MS / 1000);
			return;
		}
		byte[] r = FarField.inflate(f.data());
		if (r == null) {
			OrbitalMod.LOGGER.warn("orbital: a far land field from the server was not whole: none drawn");
			GATE.arrived();
			return;
		}
		GATE.arrived();
		followRefused = false;
		if (!forThisDimension()) {
			state = "field for another dimension";
			return;
		}
		fieldsGot++;
		// (a field for the same dimension as the one held is morphed into: its cells lie on the same grid wherever it is made, so the old
		// land is laid on the new field's cells (FarField.carry) and the change eases in, a moved field as a refreshed one)
		ResourceKey<Level> dim = askedDim != null ? askedDim : Minecraft.getInstance().level.dimension();
		boolean morphs = raw != null && fieldDim == dim;
		long c0 = System.nanoTime();
		prevShifted = morphs && (f.x() != fieldX || f.z() != fieldZ) ? FarField.carry(raw, fieldX, fieldZ, r, f.x(), f.z()) : null;
		long carryNs = System.nanoTime() - c0;
		lastCarryMs = carryNs / 1e6f;
		raw = r;
		dirty = true;
		morph = morphs;
		fieldX = f.x();
		fieldZ = f.z();
		fieldRd = f.rd();
		fieldHole = f.hole();
		fieldSea = f.sea();
		fieldStrike = f.strike();
		fieldDim = dim;
		askedX = Integer.MIN_VALUE;
		state = "field";
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: field round {} {} for strike {} came ({} bytes, hole {}, unpacked in {} ms, the old land laid on it in {} ms)",
				f.x(), f.z(), f.strike(), f.data().length, f.hole(), String.format("%.1f", (c0 - t0) / 1e6), String.format("%.1f", carryNs / 1e6));
	}

	/** The field put on the card: the old land first (a moved field's, laid on the new one's cells) and then the new, morphed into. */
	private static void uploadNow() {
		long t0 = System.nanoTime();
		boolean m = morph && FarLandDraw.uploaded();
		if (m && prevShifted != null) {
			FarLandDraw.upload(prevShifted, false);
		}
		FarLandDraw.upload(raw, m);
		prevShifted = null;
		dirty = false;
		morph = false;
		lastUploadMs = (System.nanoTime() - t0) / 1e6f;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: field put on the card in {} ms", String.format("%.2f", lastUploadMs));
	}

	/** How far the far land is shown now, 0..1 (FarFogMixin pushes the game's fog out by it). */
	public static float fade() {
		return fade;
	}

	/** The light haze kept far out while the far land shows (blocks, at a clear day's numbers): from here, to here, of the game's own 0 to 1,024. */
	static final float HAZE_START = 640f, HAZE_END = 6144f;

	/**
	 * The game's fog while the far land shows (FarFogMixin, at the end of FogRenderer.setupFog), as Distant Horizons does: out of the way.
	 * Since 2026-12-12: two fogs washed it out: the render distance's, which this pushed from 0.6 of the
	 * render distance to the far land's reach (2,150 blocks: a third of the way into it at the render distance's edge, half at 1,000), and
	 * the game's own atmospheric haze (26.3's `fog_start_distance` 0 to `fog_end_distance` 1,024: half at 512 blocks, which a render
	 * distance's fog hides and the far land showed). Now the render distance's starts at 70% of the far land's reach (the horizon still
	 * goes into the sky), and the atmospheric haze is stretched to a light one ({@link #HAZE_START} to {@link #HAZE_END}, scaled as rain
	 * draws the game's own in). Only in the open air: under water, in lava or powder snow, blind or in the dark, the game's fogs stay as
	 * they are (the far land isn't drawn in a fluid either). By the fade, so it comes and goes with the far land.
	 */
	public static void fog(FogData d, net.minecraft.client.Camera camera) {
		float f = fade;
		if (f <= 0f || d == null || hidden || !fogPush || foldSkip) {
			return;
		}
		if (camera != null && camera.getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
			return;
		}
		float reach = FarField.reach();
		float start = reach * 0.7f, end = reach * 1.05f;
		float band = fogBand(d.renderDistanceStart, d.renderDistanceEnd), s0 = d.renderDistanceStart - band, e0 = d.renderDistanceEnd - band;
		d.renderDistanceStart = band + s0 + (Math.max(s0, start) - s0) * f;
		d.renderDistanceEnd = band + e0 + (Math.max(e0, end) - e0) * f;
		if (camera != null && camera.entity() instanceof net.minecraft.world.entity.LivingEntity e
				&& (e.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || e.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) {
			return;
		}
		// (the haze as thick as the game's own is now against a clear day's 1,024: rain's draws it in, so it still does)
		float k = Math.max(0.25f, Math.min(1f, d.environmentalEnd / 1024f));
		d.environmentalStart = d.environmentalStart + (Math.max(d.environmentalStart, HAZE_START * k) - d.environmentalStart) * f;
		d.environmentalEnd = d.environmentalEnd + (Math.max(d.environmentalEnd, HAZE_END * k) - d.environmentalEnd) * f;
	}

	/**
	 * What to take off the render distance's two fog numbers to have blocks: 0, or what Sodium Extra adds to both to tell its terrain shader
	 * a fog shape the player chose (1, 2 or 3 times 2^20; its own fog code takes it off again for the game's shaders).
	 */
	public static float fogBand(float start, float end) {
		float band = (float) Math.floor(start / 1048576f);
		return band >= 1f && band <= 3f && Math.floor(end / 1048576f) == band ? band * 1048576f : 0f;
	}

	/** The frame's fog numbers as the far land's shaders take them: the render distance's start and end, the haze's. */
	private static float[] fogNumbers(FogData fd) {
		if (fd == null) {
			return new float[] {1e6f, 1e6f, 1e6f, 1e6f};
		}
		float band = fogBand(fd.renderDistanceStart, fd.renderDistanceEnd);
		return new float[] {fd.renderDistanceStart - band, fd.renderDistanceEnd - band, fd.environmentalStart, fd.environmentalEnd};
	}

	/** Whether the Fold's grid stood in for the far land and was drawn last frame (then {@link #beforeTerrain} draws it early this frame). */
	private static boolean gridDrawn;
	/** `-Dorbital.fold.native.farblend=off` (`mcctl farland foldblend off`): the Fold's grid drawn after the terrain as before, the band's columns dropped. */
	public static volatile boolean foldBlend = !"off".equals(System.getProperty("orbital.fold.native.farblend"));

	/**
	 * Before the game's terrain each frame (LevelRenderer.prepareTranslucents, mixin/FarFoldEarlyMixin, through StrikeShader): while the
	 * Fold's grid stands in for the far land (client/warp/FoldFar), it is drawn now into the far land's picture and that picture handed to
	 * the terrain's warp as the seam's colour (FoldBlend), so the band where the real land meets the grid is crossfaded pixel by pixel, as
	 * with Distant Horizons, not thinned out column by column (polish-far, 2026-12-13: the Fold's black specks). {@link #frame} then only
	 * lays it on. Nothing while the grid did not stand in last frame (its first frame drops columns, as before).
	 */
	public static void beforeTerrain(RenderTarget main, CameraRenderState cam, Matrix4f levelProjection) {
		try {
			if (!gridDrawn || !foldBlend || hidden || fade <= 0f || cam == null || !dev.orbital.client.warp.FoldFar.standsIn()) {
				return;
			}
			Matrix4f proj = projection(cam, levelProjection);
			if (proj == null) {
				return;
			}
			float[] fog = fogNumbers(cam.fogData);
			float[] light = daylight();
			float clip = Math.max(0f, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f - 32f);
			if (FarLandDraw.gridEarly(main.width, main.height, proj, cam.viewRotationMatrix, clip, fade, fog, light[0], new float[] {light[1], light[2], light[3]})) {
				dev.orbital.client.warp.FoldFar.seamPicture(FarLandDraw.colView());
			}
		} catch (Throwable t) {
			foldBlend = false;
			OrbitalMod.LOGGER.error("Drawing the Fold's grid before the terrain failed: its seam drops columns as before", t);
		}
	}

	/**
	 * Each frame, before the strike passes (StrikeShader.render, outside the game's render passes): the fade moved on, the field
	 * uploaded once it came, and the far land drawn and laid onto the game's picture while it shows.
	 */
	public static void frame(RenderTarget main, CameraRenderState cam, Matrix4f levelProjection) {
		drewThisFrame = false;
		gridDrawn = false;
		prefetch();
		long ns = System.nanoTime();
		float dt = lastNs == 0L ? 0f : Math.min(0.25f, (ns - lastNs) / 1e9f);
		lastNs = ns;
		long now = System.currentTimeMillis();
		follow(now); // [always] (a field asked for as the player joins and moves)
		// (under the Fold the far land stands aside, unless its grid stands in for it while the warp is on (client/warp/FoldFar, `nodh`):
		// then it is drawn as ever before and after the warp and as the grid while it is on)
		boolean grid = dev.orbital.client.warp.FoldFar.covers();
		var level = Minecraft.getInstance().level;
		// (shown under a strike and for LINGER after it, or all the time with FAR LAND: ALWAYS; only in the dimension it was made for)
		boolean show = wants() && raw != null && (now < showUntil || always() && !followRefused) && level != null && fieldDim == level.dimension() && (now >= foldUntil || grid)
				&& cam != null && cam.fogType == net.minecraft.world.level.material.FogType.NONE
				&& (!dev.orbital.client.StrikeShader.shaderPackActive() || packGrid());
		fade = show ? Math.min(1f, fade + dt / FADE_IN) : Math.max(0f, fade - dt / FADE_OUT);
		if (show || fade > 0f) {
			visibleAt = now;
		}
		if (show && !FarLandDraw.uploaded()) {
			dirty = true; // (freed while it was not shown: put back on the card)
		}
		if (dirty && raw != null && wants()) {
			// (the field put on the card and the programs built as soon as it comes, whether or not it shows yet: never on a strike's
			// first frame, which is busy with the strike's own programs)
			try {
				FarLandDraw.prepare();
				uploadNow();
			} catch (Throwable t) {
				mode = Mode.OFF;
				fade = 0f;
				OrbitalMod.LOGGER.error("Preparing the far land failed: it is off until the game restarts", t);
				return;
			}
		}
		try {
			dev.orbital.client.warp.FoldFar.fieldHole = Math.max(0f, fieldRd * 16f - 48f); // (the Fold's grid keeps the old hole)
			dev.orbital.client.warp.FoldFar.frame(wants(), FarLandDraw.version, FarLandDraw.heights(), FarLandDraw.colours(), fieldX, fieldZ);
		} catch (Throwable t) {
			OrbitalMod.LOGGER.error("The Fold's grid over the far land failed", t);
		}
		boolean foldGrid = dev.orbital.client.warp.FoldFar.standsIn();
		// (the Fold's warp on and no grid this frame (its field or program not ready yet): the far land, which can't bend, not drawn)
		foldSkip = dev.orbital.client.warp.FoldFar.foldWarpOn() && !foldGrid;
		if (!foldGrid && dev.orbital.client.StrikeShader.shaderPackActive()) {
			fade = 0f; // (under a shader pack only the grid is drawn: the plain far land not even for the frame the grid goes in)
		}
		if (fade <= 0f) {
			if (FarLandDraw.uploaded() && (!wants() || now > Math.max(showUntil, visibleAt) + 60_000L)) {
				FarLandDraw.free(); // (a minute after the last: the card's memory back; the field itself kept for the next strike here)
				state = "freed"; // (put back on the card by the next strike: strikeBegun)
			}
			return;
		}
		try {
			if (dirty) {
				uploadNow();
			}
			if (refreshAt != 0L && now >= refreshAt && raw != null) {
				refreshAt = 0L;
				if (ClientPlatform.CLIENT.canSend(FarLandNet.Ask.TYPE)) {
					// (not an ask in flight: its field comes once the strike's land is done, maybe a minute on)
					asksSent++;
					ClientPlatform.CLIENT.send(new FarLandNet.Ask(fieldRd, refreshStrike, refreshLaser + REFRESH, always()));
					state = "the land as the strike leaves it asked";
				}
			}
			if (foldRefreshAt != 0L && now >= foldRefreshAt && raw != null) {
				foldRefreshAt = 0L;
				var p = Minecraft.getInstance().player;
				if (p != null && ClientPlatform.CLIENT.canSend(FarLandNet.Ask.TYPE)) {
					send(new FarLandNet.Ask(fieldRd, refreshStrike, refreshLaser + FarLandNet.REFRESH_NOW, always()), now, FarField.middle(p.getX()),
							FarField.middle(p.getZ()));
					state = "refresh asked";
				}
			}
			if (hidden || foldSkip) {
				return;
			}
			Matrix4f proj = projection(cam, levelProjection);
			if (proj == null) {
				return;
			}
			float[] fog = fogNumbers(cam.fogData);
			float[] light = daylight();
			int rdChunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
			float clip = Math.max(0f, rdChunks * 16f - 32f);
			if (!foldGrid) {
				mask(cam, rdChunks, clip);
			}
			// (the sea's edge: the game's own depth back to the world, through the projection it drew with; the sea's top, a ninth under the block's)
			Matrix4f gp = gameProjection(cam, levelProjection);
			FarLandDraw.sea(seaEdge && !foldGrid && gp != null, fieldSea - 0.11f - (float) cam.pos.y,
					gp == null ? null : new Matrix4f(gp).mul(cam.viewRotationMatrix).invert());
			// (and over what the game drew under the far land in chunks it has not drawn whole: a chunk still loading, its lower sections meshed first)
			// (never where a world warp may have moved the game's land: the Earthquake's plates, lifted or dropped, drawn in chunks still
			// loading, stood behind the far land's still surface; a warp that says nothing of where (the Fold, the World Eater): nowhere)
			double[][] moving = dev.orbital.client.warp.WarpCull.moving();
			FarLandDraw.under(under && !foldGrid && gp != null && (moving == null || moving.length == 2), cam.viewRotationMatrix, moving, cam.pos.x, cam.pos.z);
			drewThisFrame = FarLandDraw.draw(main, proj, cam.viewRotationMatrix, (float) (fieldX - cam.pos.x), (float) (fieldZ - cam.pos.z),
					(float) cam.pos.y, clip, fade, fog, light[0], new float[] {light[1], light[2], light[3]}, foldGrid);
			gridDrawn = drewThisFrame && foldGrid;
			lastMs = FarLandDraw.drawNs / 1e6f;
			state = "drawn";
		} catch (Throwable t) {
			mode = Mode.OFF;
			fade = 0f;
			OrbitalMod.LOGGER.error("Drawing the far land failed: it is off until the game restarts", t);
		}
	}

	/** Where the game has drawn its own land, chunk by chunk (the far land is left out only there), and what asks the game. */
	private static final FarMask MASK = new FarMask();
	private static final FarMaskProbe PROBE = new FarMaskProbe();
	private static boolean maskGuessed;
	private static float lastMaskMs;
	/** Measuring only (`mcctl farland cylinder on`): the far land cut at the render distance's circle, as before 2026-12-12, not by the mask. */
	public static volatile boolean cylinder = "on".equals(System.getProperty("orbital.farland.cylinder"));
	/** Measuring only (`mcctl farland mask off`): the mask all clear (the game taken to have drawn no chunk), the far land over every sky pixel. */
	static volatile boolean noMask;

	/**
	 * The mask made for this frame round the camera (FarMask, FarMaskProbe) and handed to the draw. Where neither the game's sections nor
	 * Sodium's can be asked (or with `cylinder`), a guess: every chunk inside the render distance less two chunks, as it was cut before.
	 */
	private static void mask(CameraRenderState cam, int rd, float clip) {
		long t0 = System.nanoTime();
		int ccx = (int) Math.floor(cam.pos.x / 16.0), ccz = (int) Math.floor(cam.pos.z / 16.0);
		boolean asked = !cylinder && !noMask && PROBE.begin(ccx, ccz, rd);
		maskGuessed = !asked;
		FarMask.Probe p = asked ? PROBE : (cx, cz) -> {
			double dx = cx * 16.0 + 8.0 - cam.pos.x, dz = cz * 16.0 + 8.0 - cam.pos.z;
			return dx * dx + dz * dz < (clip - 8.0) * (clip - 8.0);
		};
		if (noMask) {
			p = (cx, cz) -> false; // (measuring: the game taken to have drawn no chunk at all: the far land everywhere the game's pixels are sky)
		}
		MASK.update(p, ccx, ccz, rd, System.currentTimeMillis());
		FarLandDraw.mask(MASK, (float) (MASK.x0 * 16.0 - cam.pos.x), (float) (MASK.z0 * 16.0 - cam.pos.z));
		lastMaskMs = (System.nanoTime() - t0) / 1e6f;
	}

	/** Whether the far land was drawn this frame (its distance picture then holds this frame's land: StrikeDepth's ground merge). */
	public static boolean drewThisFrame() {
		return drewThisFrame && fade > 0.02f;
	}

	/** This frame's far land distance picture for the strike passes' ground merge, or null. */
	public static com.mojang.renderpearl.api.textures.GpuTextureView distView() {
		return merge && drewThisFrame() ? FarLandDraw.distView() : null;
	}

	/**
	 * The far land's projection: the game's (with the level's walking bob, `level`, when it has one) with its depth range out to
	 * FarLandDraw.FAR in the plain (not reversed) form, in the clip depth range the game draws with.
	 */
	static Matrix4f projection(CameraRenderState cam, Matrix4f level) {
		Matrix4f p = cam.projectionMatrix;
		if (p == null || Math.abs(p.m23() + 1f) > 1e-4f) {
			return null;
		}
		float n = FarLandDraw.NEAR, f = FarLandDraw.FAR;
		boolean z01 = FarLandDraw.zeroToOne();
		Matrix4f mine = new Matrix4f(p).m22(z01 ? f / (n - f) : (f + n) / (n - f)).m32(z01 ? n * f / (n - f) : 2f * f * n / (n - f));
		// (the level's own only while it is a plain perspective too: anything else drawn through it could cover the screen many times)
		boolean plain = level != null && Math.abs(level.m23() + 1f) <= 1e-3f && Float.isFinite(level.m00()) && Float.isFinite(level.m11())
				&& Float.isFinite(level.m30()) && Float.isFinite(level.m31()) && Math.abs(level.m33()) <= 1e-3f;
		return plain ? mine.mul(new Matrix4f(p).invert()).mul(level) : mine;
	}

	/** Measuring only (`mcctl farland seaedge off`): the sea's edge over the game's water left as it is. */
	public static volatile boolean seaEdge = !"off".equals(System.getProperty("orbital.farland.seaedge"));
	/** The far land over what the game drew under it in a chunk it has not drawn whole (FarLandDraw.under); `-Dorbital.farland.under=off`, `mcctl farland under off`: as before. */
	public static volatile boolean under = !"off".equals(System.getProperty("orbital.farland.under"));

	/** The projection the game drew its level (and depth) with: the level's own while it is a plain perspective, else the camera's. */
	static Matrix4f gameProjection(CameraRenderState cam, Matrix4f level) {
		boolean plain = level != null && Math.abs(level.m23() + 1f) <= 1e-3f && Float.isFinite(level.m00()) && Float.isFinite(level.m11())
				&& Float.isFinite(level.m30()) && Float.isFinite(level.m31()) && Math.abs(level.m33()) <= 1e-3f;
		return plain ? level : cam.projectionMatrix;
	}

	/** The daylight: brightness and a tint (bluer at night), from the level's sky darkening. */
	static float[] daylight() {
		var level = Minecraft.getInstance().level;
		int dark = level == null ? 0 : level.getSkyDarken();
		float s = Math.max(0f, Math.min(1f, (11 - dark) / 11f));
		float b = 0.16f + 0.84f * (float) Math.pow(s, 1.5);
		return new float[] {b, 0.78f + 0.22f * s, 0.84f + 0.16f * s, 1f};
	}

	public static String describe() {
		var p = Minecraft.getInstance().player;
		return "farland mode " + mode.name().toLowerCase(java.util.Locale.ROOT) + " wants " + wants() + " always " + always() + (followRefused ? " (refused)" : "") + " state " + state + " field "
				+ (raw == null ? "none" : fieldX + "," + fieldZ + " rd " + fieldRd + " hole " + fieldHole + " strike " + fieldStrike + " dim " + (fieldDim == null ? "?"
						: fieldDim.identifier().getPath())) + (raw != null && p != null ? " away " + Math.round(Math.hypot(p.getX() - fieldX, p.getZ() - fieldZ)) + " (follows past "
						+ FarFollow.threshold(Minecraft.getInstance().options.getEffectiveRenderDistance()) + ")" : "") + " asks " + asksSent + " fields " + fieldsGot + " (carry " + String.format("%.2f", lastCarryMs) + " ms, upload " + String.format("%.2f", lastUploadMs) + " ms)" + " last why "
				+ followWhy + (GATE.inFlight() ? " in flight" : "") + " fade " + String.format("%.2f", fade)
				+ " drawn " + drewThisFrame + " cpu " + String.format("%.2f", lastMs) + " ms mask " + (maskGuessed ? "guessed" : "asked") + " " + MASK.full() + "/" + MASK.side * MASK.side
				+ " chunks " + String.format("%.2f", lastMaskMs) + " ms hidden " + hidden + " merge " + merge + " fog " + fogPush + " smooth " + FarLandDraw.smooth + " lit " + FarLandDraw.lit + " foldblend " + foldBlend + " sunk " + FarLandDraw.sunk;
	}

	/** tools/mcctl.py's `farland on|off|auto|always|show|hide|merge on|merge off|fog on|fog off|under on|under off`. */
	/**
	 * Measuring only (`mcctl farland cells N`): along the way the player looks, every second chunk out to N chunks, the field's finest cell
	 * there (height, colour, flags: `none` where not made), the mask, whether the client holds the chunk, and the sky light the client
	 * has for the air over its surface (a chunk the game draws without light data is drawn black).
	 */
	private static String cells(int n) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return "ok cells: no level";
		}
		double yaw = Math.toRadians(mc.player.getYRot());
		double dx = -Math.sin(yaw), dz = Math.cos(yaw);
		int ccx = (int) Math.floor(mc.player.getX() / 16.0), ccz = (int) Math.floor(mc.player.getZ() / 16.0);
		StringBuilder b = new StringBuilder("ok cells (rd " + mc.options.getEffectiveRenderDistance() + ", field " + (raw == null ? "none" : fieldX + "," + fieldZ + " rd " + fieldRd + " hole " + fieldHole) + ")");
		for (int i = 0; i <= n; i += 2) {
			int cx = ccx + (int) Math.round(dx * i), cz = ccz + (int) Math.round(dz * i);
			int wx = cx * 16 + 8, wz = cz * 16 + 8;
			b.append(" | ").append(i).append(": ");
			if (raw != null) {
				int gi = Math.floorDiv(wx - fieldX, FarField.CELL0) + FarField.N / 2, gj = Math.floorDiv(wz - fieldZ, FarField.CELL0) + FarField.N / 2;
				if (gi < 0 || gj < 0 || gi >= FarField.N || gj >= FarField.N) {
					b.append("field out");
				} else {
					int k = gj * FarField.N + gi;
					short h = FarField.height(raw, k);
					b.append(h == FarField.NONE ? "none" : String.format("h%d #%06x f%d", (int) h, FarField.rgb(raw, k), FarField.flags(raw, k)));
				}
			}
			b.append(" mask ").append(String.format("%.2f", MASK.at(cx, cz)));
			var chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) {
				b.append(" no chunk");
			} else {
				int y = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, wx, wz);
				var pos = new net.minecraft.core.BlockPos(wx, y, wz);
				b.append(" top ").append(y).append(" sky ").append(mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos)).append(" block ")
						.append(mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos));
			}
		}
		if (raw != null) {
			// (level 0's cells with a height and no colour at all: black on screen whatever the light)
			int black = 0, minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE, real = 0, gen = 0;
			for (int gj = 0; gj < FarField.N; gj++) {
				for (int gi = 0; gi < FarField.N; gi++) {
					int k = gj * FarField.N + gi;
					if (FarField.height(raw, k) == FarField.NONE) {
						continue;
					}
					if ((FarField.flags(raw, k) & FarField.REAL) != 0) {
						real++;
					} else {
						gen++;
					}
					if (FarField.rgb(raw, k) == 0) {
						black++;
						int wx = fieldX + (gi - FarField.N / 2) * FarField.CELL0, wz = fieldZ + (gj - FarField.N / 2) * FarField.CELL0;
						minX = Math.min(minX, wx);
						maxX = Math.max(maxX, wx);
						minZ = Math.min(minZ, wz);
						maxZ = Math.max(maxZ, wz);
					}
				}
			}
			b.append(" || level 0: ").append(real).append(" real cells, ").append(gen).append(" made cells, ").append(black).append(" black");
			if (black > 0) {
				b.append(" in x ").append(minX).append("..").append(maxX).append(" z ").append(minZ).append("..").append(maxZ);
			}
		}
		return b.toString();
	}

	public static String ctl(String arg) {
		if (arg.trim().startsWith("probe")) {
			// (`farland probe N`: the probe's view of N chunks from the camera's along the way it looks, one in two)
			var mc = Minecraft.getInstance();
			int n = arg.trim().length() > 5 ? Integer.parseInt(arg.trim().substring(5).trim()) : 30;
			double yaw = Math.toRadians(mc.player.getYRot());
			double dx = -Math.sin(yaw), dz = Math.cos(yaw);
			int ccx = (int) Math.floor(mc.player.getX() / 16.0), ccz = (int) Math.floor(mc.player.getZ() / 16.0);
			if (!PROBE.begin(ccx, ccz, mc.options.getEffectiveRenderDistance())) {
				return "ok probe can't ask";
			}
			StringBuilder b = new StringBuilder("ok");
			for (int i = 0; i <= n; i += 2) {
				int cx = ccx + (int) Math.round(dx * i), cz = ccz + (int) Math.round(dz * i);
				b.append(" | ").append(i).append(": ").append(PROBE.explain(cx, cz)).append(" mask ").append(String.format("%.2f", MASK.at(cx, cz)));
			}
			return b.toString();
		}
		if (arg.trim().startsWith("cells")) {
			return cells(arg.trim().length() > 5 ? Integer.parseInt(arg.trim().substring(5).trim()) : 40);
		}
		switch (arg.trim()) {
			case "on" -> mode = Mode.ON;
			case "off" -> mode = Mode.OFF;
			case "auto" -> mode = Mode.AUTO;
			case "always" -> mode = Mode.ALWAYS;
			case "show" -> hidden = false;
			case "hide" -> hidden = true;
			case "merge on" -> merge = true;
			case "merge off" -> merge = false;
			case "fog on" -> fogPush = true;
			case "fog off" -> fogPush = false;
			case "cylinder on" -> cylinder = true;
			case "seaedge on" -> seaEdge = true;
			case "seaedge off" -> seaEdge = false;
			case "under on" -> under = true;
			case "under off" -> under = false;
			case "cylinder off" -> cylinder = false;
			case "paint on" -> FarLandDraw.paint = true;
			case "paint off" -> FarLandDraw.paint = false;
			case "mask off" -> noMask = true;
			case "mask on" -> noMask = false;
			case "smooth on" -> FarLandDraw.smooth = true;
			case "smooth off" -> FarLandDraw.smooth = false;
			case "lit on" -> FarLandDraw.lit = true;
			case "cull on" -> FarLandDraw.cull = true;
			case "cull off" -> FarLandDraw.cull = false;
			case "lit off" -> FarLandDraw.lit = false;
			case "sunk on" -> FarLandDraw.sunk = true;
			case "sunk off" -> FarLandDraw.sunk = false;
			case "foldblend on" -> foldBlend = true;
			case "foldblend off" -> foldBlend = false;
			default -> {
			}
		}
		return "ok " + describe();
	}
}
