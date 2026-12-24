package dev.orbital.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.orbital.Net;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;

/**
 * The Frame uniform block a strike's pass reads (binding 4), written once a draw: the fork's prelude's layout (tools/wgslcheck/
 * prelude.wgsl): the view and projection and their inverses, the camera, the picture's size, the time, the sun, the sky and fog
 * colours, the view's planes and the land's reach, and the sixteen mod params lib.rs's `frame` sets for the laser (what each laser's
 * hold is its Look: client/fx/Looks), then camera_rest and the previous frame's view. Called by StrikeDraw.draw.
 */
final class StrikeFrame {
	private StrikeFrame() {}

	/**
	 * The Frame uniform as the fork's prelude lays it out: four matrices, seven vectors, the sixteen params, camera_rest, the previous
	 * frame's view and projection and camera (the passes older than the prelude simply read less of it).
	 */
	static final int SIZE = 4 * 64 + 7 * 16 + 4 * 16 + 16 + 2 * 64 + 16;
	/** The passes' clock's start (frame.time.x: seconds since then). */
	private static final long T0 = System.nanoTime();

	/** Writes strike `a`'s Frame block at clock `t` into the ring's current buffer (`prime`: the draw made ahead, StrikePrime). */
	static void write(MappableRingBuffer frameUbo, RenderTarget main, CameraRenderState cam, LiveStrike a, StrikePasses.Pass pass, boolean prime, float t) {
		Net.StrikeFx s = a.fx;
		Look look = a.look;
		Look.Params kind = look == null ? Look.Params.NONE : look.params();
		Minecraft mc = Minecraft.getInstance();
		// the camera's turn (the view) and the projection the level was drawn with, the walking bob in it (GameRendererMixin)
		// (or, with Distant Horizons' far terrain folded into the depth, the projection that depth is in: StrikeDepth.mergeDh)
		Matrix4f proj = StrikeDepth.projection(cam);
		Matrix4f view = new Matrix4f(cam.viewRotationMatrix);
		Matrix4f invView = new Matrix4f(view).invert();
		Matrix4f invProj = new Matrix4f(proj).invert();
		float fov = 2f * (float) Math.atan(1.0 / cam.projectionMatrix.m11()); // (vertical: the camera's own, a sprint's widening in it)
		// the time of day (0 sunrise, 0.25 noon) and the sun's angle from it, as the world warp is told them (WarpRender.sunAngle)
		float day = 0.25f;
		if (mc.level != null) {
			day = (mc.level.getDefaultClockTime() % 24000L) / 24000f;
		}
		float sunA = (float) (day * Math.PI * 2.0);
		// the World Eater's and the Earthquake's mod_params, all sixteen their own (their warps')
		float[] we = null;
		if (a.warp() == Look.Warp.WORLD_EATER) {
			we = worldEaterParams(a, pass, prime, t);
		}
		if (a.warp() == Look.Warp.EARTHQUAKE && a.eq != null) {
			// (the Earthquake's: lib.rs's params with its plates' over them, as EqClient worked them out this frame)
			we = a.eq.clone();
			we[3] = t;
		}

		// (how far the land reaches: the game's render distance; for the Fold, while Distant Horizons' far land takes its warp, that
		// land's reach, so the pass and the warp end the land at the same place, as Horizon's far terrain's distance does for both)
		float landReach = mc.options.getEffectiveRenderDistance() * 16f;
		boolean fold = a.warp() == Look.Warp.FOLD;
		if (fold && dev.orbital.client.warp.WorldWarp.farReach() > landReach) {
			landReach = dev.orbital.client.warp.WorldWarp.farReach();
		} else if (!fold && ClientState.farFogOn()) {
			landReach = Math.max(landReach, farFogReach(s.laser(), s.tx() - cam.pos.x, s.tz() - cam.pos.z));
		}
		if (!fold && dev.orbital.client.farland.FarLand.fade() > 0f) {
			// (the far land shows: the land reaches as far as it does, and the game's fog is out of the way (FarLand.fog), so the passes that
			// fog by the land's reach don't wall the strike in at the render distance either)
			landReach = Math.max(landReach, dev.orbital.farland.FarField.reach());
		}
		try (GpuBufferSlice.MappedView view2 = frameUbo.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(view2.data());
			b.putMat4f(view).putMat4f(proj).putMat4f(invView).putMat4f(invProj);           // view, projection and their inverses
			// (the Orrery paints the hour over the world's: it takes the game's own haze out of the picture by the game's fog numbers and
			// colour this frame, handed it in words nothing else reads: build_shader.py's [orrery night])
			net.minecraft.client.renderer.fog.FogData gameFog = look != null && "orrery".equals(look.key()) ? cam.fogData : null;
			// (Distant Horizons moves the game's fog numbers out of the way and lays a haze of its own from the render distance on: the
			// game's own numbers there, then, and the pass takes no more out than the pixel has)
			float hazeEnd = gameFog == null ? 0f : gameFog.renderDistanceEnd, hazeStart = gameFog == null ? 0f : gameFog.renderDistanceStart;
			float band = dev.orbital.client.farland.FarLand.fogBand(hazeStart, hazeEnd); // (Sodium Extra's fog shapes)
			hazeEnd -= band;
			hazeStart -= band;
			if (gameFog != null && StrikeShader.DH_LOADED) {
				hazeEnd = Math.min(hazeEnd, mc.options.getEffectiveRenderDistance() * 16f);
				hazeStart = Math.min(hazeStart, hazeEnd * 0.75f);
			}
			b.putVec4((float) cam.pos.x, (float) cam.pos.y, (float) cam.pos.z, gameFog == null ? 0f : gameFog.environmentalStart);                // camera_position
			b.putVec4(main.width, main.height, 1f / main.width, 1f / main.height);                // resolution
			b.putVec4((System.nanoTime() - T0) / 1e9f, day, hazeStart, 0f);                           // time (w, the partial tick: the strike's clock here is continuous)
			if (gameFog == null) {
				b.putVec4((float) Math.cos(sunA), (float) Math.sin(sunA), 0f, sunA);                // sun
			} else {
				// (the Orrery's: the game's own sun angle, 0 at noon, as Horizon hands every pass and as its plan's word 1 has it. The other
				// passes get it counted from sunrise, with which this one took noon for dusk: the land over-lit by its day and its night too
				// light. And whether the game's clouds are off)
				float sun = mc.gameRenderer.gameRenderState().levelRenderState.skyRenderState.sunAngle;
				b.putVec4(0f, (float) Math.cos(sun), mc.options.cloudStatus().get() == net.minecraft.client.CloudStatus.OFF ? 1f : 0f, sun);
			}
			// (sky_color and fog_color: a plains noon's for every pass but those handed the game's sky (the Unloading's, which paints them
			// as the sky itself where it takes the land from in front of it and on its falling plates): the game's own sky colour this
			// frame, and the noon's haze as much darker as that sky is than the noon's)
			float skyR = 0.47f, skyG = 0.65f, skyB = 1.0f, haze = 1f;
			if (look != null && look.gameSky()) {
				org.joml.Vector3fc sky = mc.gameRenderer.gameRenderState().levelRenderState.skyRenderState.skyColor;
				if (sky != null) {
					haze = Math.min(1.25f, (0.2126f * sky.x() + 0.7152f * sky.y() + 0.0722f * sky.z()) / (0.2126f * skyR + 0.7152f * skyG + 0.0722f * skyB));
					skyR = sky.x();
					skyG = sky.y();
					skyB = sky.z();
				}
			}
			b.putVec4(skyR, skyG, skyB, gameFog == null ? 1f : hazeEnd);                                                    // sky_color
			if (gameFog == null) {
				b.putVec4(0.75f * haze, 0.82f * haze, 0.95f * haze, 1f);                        // fog_color
			} else {
				b.putVec4(gameFog.color.x(), gameFog.color.y(), gameFog.color.z(), gameFog.environmentalEnd);
			}
			boolean merged = StrikeDepth.passProj != null;
			b.putVec4(merged ? StrikeDepth.passNear : 0.05f, merged ? StrikeDepth.passFar : cam.depthFar, landReach, fov); // view_params
			// mod_params, as lib.rs sets them as it fires and each frame (the World Eater's and the Earthquake's their own)
			if (we != null) {
				b.putVec4(we[0], we[1], we[2], we[3]).putVec4(we[4], we[5], we[6], we[7]).putVec4(we[8], we[9], we[10], we[11]).putVec4(we[12], we[13], we[14], we[15]);
			} else {
				b.putVec4((float) s.tx(), (float) s.ty(), (float) s.tz(), t);                     // [0] the target point, the strike's clock
				b.putVec4(s.bx() + 0.5f, s.bz() + 0.5f, s.wing(), s.laser() % dev.orbital.Laser.LEGACY);                      // [1] the target block's middle, wing angle, laser
				b.putVec4(s.seed(), 1.0f, kind == Look.Params.FOLD ? foldParams(a, t)[10] : 0f, s.by()); // [2] seed, intensity, capture (the Fold's: the land's level and panel), block y
				float[] p3 = params3(a, kind, t);
				b.putVec4(p3[0], p3[1], p3[2], p3[3]);                                              // [3]
			}
			// camera_rest: what the float camera_position leaves out, and in w (nothing read it) the game's render distance in blocks: where
			// the land stops being the game's own and is the far land's (the Unloading's missing texture is drawn there by the ground's two
			// axes: build_shader.py's UL_FAR_CHECK); then the previous frame's camera (no history here: the same, w 0)
			// (the Tsunami's, where the eye really is: camera_rest says how far camera_position is from it, and the walking bob's shift of the
			// eye, which SteadyEye takes out of the projection, is part of that: the wet ground reads the world's own heights, a block's top
			// at a whole number, and with the eye a tenth of a block off in step with every step it flashed on and off)
			invView.transformDirection(new org.joml.Vector3f(StrikeDepth.eyeShift), StrikeDepth.eyeWorldNow);
			org.joml.Vector3f eye = look != null && "tsunami".equals(look.key()) && StrikeDepth.eyeFix ? new org.joml.Vector3f(StrikeDepth.eyeWorldNow) : null;
			b.putVec4((float) (cam.pos.x - (float) cam.pos.x) + (eye == null ? 0f : eye.x), (float) (cam.pos.y - (float) cam.pos.y) + (eye == null ? 0f : eye.y),
					(float) (cam.pos.z - (float) cam.pos.z) + (eye == null ? 0f : eye.z), mc.options.getEffectiveRenderDistance() * 16f);
			b.putMat4f(view).putMat4f(proj);
			b.putVec4((float) cam.pos.x, (float) cam.pos.y, (float) cam.pos.z, 0f);
			// (measuring only: `mcctl pbdump`, this draw's inputs for tools/passbench)
			if (!prime && PassDump.wanted()) {
				ByteBuffer fd = view2.data();
				byte[] fb = new byte[Math.min(PassDump.FRAME_BYTES, fd.capacity())];
				for (int i = 0; i < fb.length; i++) {
					fb[i] = fd.get(i);
				}
				PassDump.take(fb, a.words == null ? null : a.words.clone(), StrikeDraw.scratch.getColorTexture(),
						(StrikeDepth.passDepth != null ? StrikeDepth.passDepth : main.getDepthTextureView()).texture(), eye);
			}
		}
	}

	/** params[3] for a laser whose params are not all its warp's own (Look.Params). */
	private static float[] params3(LiveStrike a, Look.Params kind, float t) {
		Net.StrikeFx s = a.fx;
		Look look = a.look;
		return switch (kind) {
			// [3] where the player stood, and the Fold's flags (params[15])
			case FOLD -> {
				float[] fp = foldParams(a, t);
				yield new float[] {fp[12], fp[13], fp[14], fp[15]};
			}
			// [3] where the player stood (the dust follows the land to them); w is the original's params[15]: 1 when /orbital shadow off,
			// and for the lasers with impact frames or flashes their flags (Look.impactFlags); the Convergence's pass also digs its cracks'
			// trenches itself only where the land is not cut: 0.25 added with terrain on (the strike sends it in `arrival`: Look.terrainFlag)
			case STOOD -> new float[] {s.meX(), s.meY(), s.meZ(), (ClientState.shadow ? 0f : 1f) + (look.impactFlags() ? ClientState.impactFlags() : 0f)
					+ (look.terrainFlag() && s.arrival() == 1 ? 0.25f : 0f)};
			// [3] the ship lasers' choices (the Downfall also its reach, z)
			case SHIP -> new float[] {s.approach(), s.arrival(), 0f, s.colour()};
			case SHIP_REACH -> new float[] {s.approach(), s.arrival(), downfallReach(s), s.colour()};
			// [3] the Crystal Bloom's landed time (z, from its table's last free word)
			case LANDED -> new float[] {0f, 0f, a.words != null && a.words.length > Looks.CB_LANDED_WORD ? Float.intBitsToFloat(a.words[Looks.CB_LANDED_WORD]) : 0f, 0f};
			case NONE -> new float[] {0f, 0f, 0f, 0f};
		};
	}

	/**
	 * The World Eater's mod_params, as lib.rs's `frame` leaves them: the target's, the strike's, and the warp's five (the mound's x, its
	 * height, its z, the dome's height, the way the head goes under the land) over params 0, 1, 2, 10 and 6; and its world warp on while
	 * a dome is up, near enough to be seen and in front of the camera (not for a draw made ahead).
	 */
	private static float[] worldEaterParams(LiveStrike a, StrikePasses.Pass pass, boolean prime, float t) {
		Net.StrikeFx s = a.fx;
		if (Float.isNaN(a.weX)) {
			a.weX = (float) s.tx();
			a.weZ = (float) s.tz();
			a.weAng = s.wing();
		}
		float[] ww = a.words != null ? dev.orbital.worldeater.WeWarp.params(a.words, t, a.weAng) : null;
		float[] u = ww != null ? ww : new float[] {a.weX, 0f, a.weZ, 0f, a.weAng};
		a.weX = u[0];
		a.weZ = u[2];
		a.weAng = u[4];
		// (the detail tier, params[15]: 2 FULL, 1 FAST, 0 PERFORMANCE, lib.rs's `we_tier`; read each frame, so a change shows at once)
		float[] we = new float[] {u[0], u[1], u[2], t, s.bx() + 0.5f, s.bz() + 0.5f, u[4], s.laser(), s.seed(), 1f, u[3], s.by(), s.meX(), s.meY(), s.meZ(),
				dev.orbital.worldeater.WeQuality.tierOf(ClientState.qualityFull && !SafeMode.avoid(pass.name), ClientState.qualityLite)};
		// (the wormsign and the dome over the target: the land itself lifted, till the breach; the warp on only while a dome is up, near
		// enough to be seen and in front of the camera)
		boolean on = ww != null && ww[3] > 0.01f && weDomeSeen(we[4], we[5], ww[0], ww[2]);
		if (!prime) {
			dev.orbital.client.warp.WorldWarp.params(we, t);
			dev.orbital.client.warp.WorldWarp.on(on, 0, 0, 0, 0, 0f);
		}
		return we;
	}

	/**
	 * The Fold's sixteen mod params, as lib.rs hands them: [10] the land's level and the player's panel (params[10], from word 0 of the
	 * strike's table: the server sends it as it fires and again once the world has answered the survey of the land), [15] the Fold's
	 * droplet stop (4) with 0.25 added when the strike changes the land (`arrival` is that: 1). FoldWarp is handed the same.
	 */
	static float[] foldParams(LiveStrike a, float t) {
		Net.StrikeFx s = a.fx;
		float lie = a.words != null && a.words.length > 0 ? Float.intBitsToFloat(a.words[0]) : 0f;
		return new float[] {(float) s.tx(), (float) s.ty(), (float) s.tz(), t, s.bx() + 0.5f, s.bz() + 0.5f, s.wing(), s.laser() % dev.orbital.Laser.LEGACY,
				s.seed(), 1.0f, lie, s.by(), s.meX(), s.meY(), s.meZ(), 4.0f + (s.arrival() == 1 ? 0.25f : 0f)};
	}

	/** The Downfall's reach (strike.rs's df_reach: how far downrange of the target the stern rests): DF_NEAR less the player's distance, at least DF_MIN. */
	private static float downfallReach(Net.StrikeFx s) {
		double d = Math.hypot(s.meX() - s.tx(), s.meZ() - s.tz());
		return (float) Math.max(360.0 - d, 40.0);
	}

	/**
	 * lib.rs's we_dome_seen: whether the dome over a breach (its middle `at` from the origin) can be on screen: within 420 of the player
	 * and inside their view (generously: the widest view a player has, and the dome's own size), or close enough to stand under. No
	 * player known: yes.
	 */
	private static boolean weDomeSeen(float ox, float oz, float ax, float az) {
		net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) {
			return true;
		}
		double dx = (double) (ox + ax) - p.getX(), dz = (double) (oz + az) - p.getZ();
		double d = Math.hypot(dx, dz);
		if (d < 90.0) {
			return true;
		}
		if (d > 420.0) {
			return false;
		}
		double yaw = Math.toRadians(p.getYRot());
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);
		double cos = (dx * fx + dz * fz) / d;
		// (half the widest horizontal view, ~70 degrees at FOV 110, and the dome's own angle, and a margin)
		double half = Math.toRadians(70.0) + Math.atan(60.0 / d) + Math.toRadians(10.0);
		return cos > Math.cos(Math.min(half, Math.PI));
	}

	/**
	 * [farfog] How far the passes are told the land reaches with FAR FOG on (ClientState.farFog), blocks: far enough that the whole
	 * strike, `dx`, `dz` off the camera and reaching `Catalog.marks` past its target, lies inside the band the passes leave clear (the
	 * World Eater's body takes the game's fog from 0.9 of it, wb_fog; its dust a haze from 0.4 of it, wef_fog; the Earthquake's land
	 * and smoke from 0.55 of it), as Horizon's reach, its far terrain's, lies past any strike. Never under the render distance (the
	 * caller's max). The Fold keeps the render distance's (its pass and its world warp bend the land's end by it).
	 */
	static float farFogReach(int laser, double dx, double dz) {
		Look l = Looks.of(laser);
		float marks = l == null ? 500f : dev.orbital.uplink.Catalog.marks(l.key());
		return (float) ((Math.sqrt(dx * dx + dz * dz) + marks) / 0.55);
	}
}
