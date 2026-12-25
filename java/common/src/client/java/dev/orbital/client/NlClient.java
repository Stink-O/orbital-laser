package dev.orbital.client;

import dev.orbital.Net;
import dev.orbital.client.fx.Look;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.naughtylist.NlBeams;
import dev.orbital.naughtylist.NlCast;
import dev.orbital.naughtylist.NlClock;
import dev.orbital.naughtylist.NlDebris;
import dev.orbital.naughtylist.NlGeo;
import dev.orbital.naughtylist.NlLitter;
import dev.orbital.naughtylist.NlModel;
import dev.orbital.naughtylist.NlMotion;
import dev.orbital.naughtylist.NlNear;
import dev.orbital.naughtylist.NlWords;
import dev.orbital.orrery.OrRender;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The Naughty List's characters and flying things, drawn each frame as boxes of real blocks in the game's own pass (OrGpuRender), and
 * the live words of its table. Everything is worked out from the strike's clock at the start of the frame (StrikeShader.frameStart),
 * so what is drawn is this frame's, not the last one's.
 */
public final class NlClient {
	private NlClient() {}

	/** The cast (and what it throws), and the last present's debris in two sets (they are more than one takes). */
	private static final OrGpuRender CAST = new OrGpuRender();
	private static final OrGpuRender[] LITTER = {new OrGpuRender(), new OrGpuRender()};

	/** What is worked out off the render thread, once the land has answered: the flight, the cast, the debris. */
	private record Ready(NlCast cast, NlLitter litter) {}

	static {
		CAST.sized = true;
		CAST.clearOfEye = 7;
		LITTER[0].overLand = LITTER[1].overLand = true;
	}

	private static final class Run {
		final Net.StrikeFx fx;
		final double ax, ay, az;
		final double[] me;
		CompletableFuture<Ready> coming;
		Ready ready;
		final float[] throwY = new float[NlClock.THROWS.length], rest = new float[256];
		final boolean[] gone = new boolean[256];
		final int[] seen = new int[256];
		/** When Distant Horizons' land was found to hold each piece (nanoTime; 0: not yet), when it was last asked, and when the strike ended with some still drawn. */
		final long[] far = new long[256];
		final FarCover.Ask[] whole = new FarCover.Ask[256];
		long asked, over;
		int told = -1;
		final Object level = Minecraft.getInstance().level;
		/** The terrain is on: every piece that comes down is laid as real blocks. */
		boolean real;
		final NlSnowIn snow;
		boolean small, castOff, failed;
		/** When the team was first drawn. */
		float from = Float.NaN;
		/** How much of its size it has come to (NlClock.comes). */
		float came;
		/** The strike's clock, this frame. */
		float now;

		Run(Net.StrikeFx fx) {
			this.fx = fx;
			ax = fx.bx() + 0.5;
			ay = fx.by() + 1.0;
			az = fx.bz() + 0.5;
			snow = new NlSnowIn(fx.bx(), fx.by(), fx.bz());
			me = new double[] {fx.meX() - ax, fx.meY() - ay, fx.meZ() - az};
		}
	}

	private static Run run;
	/** The last strike, its debris still drawn where the real blocks are not seen yet ({@link #linger}). */
	private static Run left;
	private static boolean ticking;
	/** How long both are there once Distant Horizons' land holds a piece (its picture of it is made a while after), and how long after the strike a loaded chunk may lack one, and the far land (seconds). */
	private static final double BOTH = 6, LATE = 20, NEVER = 150;

	static boolean is(Net.StrikeFx fx) {
		return fx.laser() == dev.orbital.Laser.NAUGHTY_LIST.index();
	}

	static void begin(Net.StrikeFx fx) {
		clear();
		run = new Run(fx);
		NlStandIn.begin(fx, run.me);
	}

	static void end(int id) {
		if (run != null && run.fx.id() == id) {
			NlStandIn.end();
			Run r = run;
			if (r.real && r.ready != null && !r.failed && r.now > NlClock.LEN - 1) {
				run = null;
				CAST.clear();
				r.over = System.nanoTime();
				left = r;
				linger();
			} else {
				cast();
			}
		}
	}

	static void clear() {
		NlStandIn.clear();
		cast();
	}

	/**
	 * Whether Distant Horizons' fade of far pixels into its own picture is left out (DhFade): it paints the far land's haze over the sleigh and all
	 * that flies, wherever land lies behind them. While the strike runs, and while the tree's stand-in or some of the debris is still up after it.
	 */
	public static boolean holdsFadeOff() {
		return run != null || left != null || NlStandIn.up();
	}

	/** The star's own sound (NlSounds): the one that is only for who sees it. */
	private static final String TWINKLE = dev.orbital.Laser.NAUGHTY_LIST.sound("twinkle");

	/** Whether a strike's sound is heard here: the far star's only by a player looking at the sleigh as it goes, the star in their picture with no land before it. */
	static boolean hears(String event) {
		if (!event.equals(TWINKLE)) {
			return true;
		}
		Run r = run;
		Minecraft mc = Minecraft.getInstance();
		if (r == null || r.ready == null || r.failed || mc.level == null || mc.player == null) {
			return false;
		}
		var cam = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		float[] at = r.ready.cast.motion.sleigh(NlClock.GLINT);
		Vec3 to = new Vec3(at[0] + r.ax - eye.x, at[1] + r.ay - eye.y, at[2] + r.az - eye.z);
		if (!inPicture(cam.viewRotationMatrix, cam.projectionMatrix, to.toVector3f())) {
			return false;
		}
		Vec3 end = eye.add(to.normalize().scale(Math.min(256, to.length())));
		return mc.level.clip(new ClipContext(eye, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
	}

	/** Whether what lies `to` from the eye is in the picture. */
	static boolean inPicture(Matrix4fc view, Matrix4fc projection, Vector3f to) {
		Vector3f v = view.transformDirection(to, new Vector3f());
		return v.z < 0 && Math.abs(v.x * projection.m00()) <= -v.z && Math.abs(v.y * projection.m11()) <= -v.z;
	}

	/** How much of the game's own moon shows: none while the strike's hangs in the sky, and it comes back as that one goes. */
	public static float gameMoon() {
		Run r = run;
		if (r == null) {
			return 1;
		}
		float t = r.now;
		return (float) (1 - NlMotion.step(NlClock.MOON_IN, NlClock.MOON_UP, t) * (1 - NlMotion.step(NlClock.LEN - 3.5, NlClock.LEN - 0.3, t)));
	}

	private static void cast() {
		run = null;
		left = null;
		CAST.clear();
		LITTER[0].clear();
		LITTER[1].clear();
	}

	private static float word(int[] w, int i) {
		return i < w.length ? Float.intBitsToFloat(w[i]) : 0f;
	}

	/** This frame's, at its start. */
	static void frame(Net.StrikeFx fx, float t, int[] words) {
		Run r = run;
		if (r == null || r.fx.id() != fx.id()) {
			return;
		}
		r.now = t;
		if (r.failed) {
			return;
		}
		try {
			frameOf(r, t, words);
			NlStandIn.frame(t, words != null && word(words, NlWords.REAL) != 0f);
		} catch (Throwable e) {
			r.failed = true;
			dev.orbital.OrbitalMod.LOGGER.error("orbital: the Naughty List's characters are left out", e);
			CAST.clear();
			LITTER[0].clear();
			LITTER[1].clear();
		}
	}

	private static void frameOf(Run r, float t, int[] words) throws Exception {
		if (r.coming == null) {
			boolean told = words != null && word(words, NlWords.TOLD) != 0f;
			if (!told && t < 0.85f - NlClock.LEAD) {
				return; // (the land's heights are on their way: the flight goes over them)
			}
			float[] lifts = new float[NlGeo.keys()];
			for (int i = 0; told && i < lifts.length; i++) {
				lifts[i] = word(words, NlWords.LIFT + i);
			}
			for (int i = 0; told && i < r.throwY.length; i++) {
				r.throwY[i] = word(words, NlWords.THROW_Y + i);
			}
			r.coming = CompletableFuture.supplyAsync(() -> {
				NlGeo g = new NlGeo(r.fx.seed(), r.me, lifts);
				NlCast c = new NlCast(new NlMotion(g));
				c.pose(0, r.throwY); // (and the deer's aim with it)
				return new Ready(c, new NlLitter(g));
			});
		}
		if (r.ready == null) {
			if (!r.coming.isDone()) {
				return;
			}
			r.ready = r.coming.get();
			CAST.setBoxes(OrRender.Palette.plain(r.ready.cast.rig().palette()), r.ready.cast.rig().boxes());
			for (int k = 0; k < 2; k++) {
				LITTER[k].setBoxes(OrRender.Palette.plain(r.ready.litter.rig(k).palette()), r.ready.litter.rig(k).boxes());
			}
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "naughty list: {}", r.ready.cast.describe());
		}
		Minecraft mc = Minecraft.getInstance();
		NlCast cast = r.ready.cast;
		if (!r.small && mc.level != null) {
			r.small = true;
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			float[] s = r.ready.litter.small((x, z) -> {
				int bx = (int) Math.floor(x + r.ax), bz = (int) Math.floor(z + r.az);
				at.set(bx, 0, bz);
				if (!mc.level.hasChunkAt(at)) {
					return 0;
				}
				return mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - r.ay;
			}, cast.motion, r.throwY);
			CAST.setDebris(r.ax, r.ay, r.az, OrRender.Palette.plain(NlLitter.scraps()), s);
		}
		CAST.setDebrisClock(t);
		float night = mc.level == null ? 0 : Math.min(1, mc.level.getSkyDarken() / 8f), burst = t - NlClock.HIT;
		// (what is thrown out is lit by the burst it leaves, and as the land is once it lies)
		float lit = burst < 0 ? 0 : night * (0.12f + 0.7f * (float) Math.exp(-burst / 1.6)) * (1 - (float) NlMotion.step(5, 9, burst));
		CAST.setDebrisGlow(lit);
		double[] seen = {1, 1};
		if (t < NlClock.GONE + 0.5f) {
			float[] poses = cast.pose(t, r.throwY);
			if (Float.isNaN(r.from)) {
				r.from = Math.max(t, NlClock.FROM);
			}
			r.came = (float) NlClock.comes(t - r.from);
			Vec3 eye = mc.gameRenderer.mainCamera().position();
			seen[1] = NlClock.away(t) * r.came;
			seen[0] = aloft(poses, eye.x - r.ax, eye.y - r.ay, eye.z - r.az, Math.max(256, mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.depthFar * 0.8), cast.motion.sleigh(t), seen[1]);
			CAST.setBoxPoses(r.ax, r.ay, r.az, poses);
		} else if (!r.castOff) {
			r.castOff = true;
			CAST.setBoxPoses(r.ax, r.ay, r.az, new float[0]);
		}
		light(r, t, night, mc, seen);
		if (t >= NlClock.HIT) {
			if (words != null && word(words, NlWords.RESTED) != 0f) {
				for (int i = 0; i < r.ready.litter.pieces.size(); i++) {
					r.rest[i] = word(words, NlWords.REST + i);
				}
			}
			r.real |= words != null && word(words, NlWords.REAL) != 0f;
			lie(r, t, mc);
		}
	}

	/** The debris as it is at `t`: whose real blocks are here is left out; past the render distance under the far land's haze. */
	private static void lie(Run r, float t, Minecraft mc) {
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		settle(r, t, mc);
		float[][] p = r.ready.litter.pose(t, r.rest, r.gone, new double[] {eye.x - r.ax, eye.y - r.ay, eye.z - r.az}, !r.real,
				(glow, x, y, z) -> FarCover.pack(glow, FarCover.haze(x, y, z)));
		LITTER[0].setBoxPoses(r.ax, r.ay, r.az, p[0]);
		LITTER[1].setBoxPoses(r.ax, r.ay, r.az, p[1]);
	}

	/** After the strike, a tick at a time: what lies past the render distance stays drawn till its real blocks are seen (the chunk comes, or Distant Horizons' land has them). */
	private static void linger() {
		if (!ticking) {
			ticking = true;
			dev.orbital.client.platform.ClientEvents.TICK_END.register(mc -> linger());
			dev.orbital.client.platform.ClientEvents.DISCONNECT.register(mc -> left = null);
		}
		Run r = left;
		if (r == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		int n = 0;
		if (mc.level != null && r.level == mc.level) {
			lie(r, NlClock.LEN, mc);
			for (NlDebris.Piece p : r.ready.litter.pieces) {
				n += r.gone[p.index()] || Float.isNaN(r.rest[p.index()]) ? 0 : 1;
			}
		}
		if (n != r.told) {
			r.told = n;
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "naughty list, the debris: {} pieces drawn still, {} s after the strike", n, (System.nanoTime() - r.over) / 1e9);
		}
		if (n == 0) {
			cast();
		}
	}

	/**
	 * The lights on all of it (OrGpuRender.Lights): the strike's moon, or the sun while it is up, drawn a little higher than it stands so backs and
	 * shoulders catch it; the furnace; the last present's burst. What the burst throws out has them too, less and less as it comes to
	 * rest, so it is lit as the land is by the time its real blocks are there.
	 */
	private static void light(Run r, float t, float night, Minecraft mc, double[] seen) {
		NlCast c = r.ready.cast;
		float sun = dev.orbital.client.warp.WarpRender.sunAngle();
		Vector3f key;
		if (Math.sin(sun) > -0.04) {
			key = new Vector3f((float) Math.cos(sun), (float) Math.sin(sun) + 0.25f, 0.15f).normalize();
		} else {
			double[] m = c.motion.geo.at(NlClock.MOON), me = c.motion.geo.me;
			key = new Vector3f((float) (m[0] - me[0]), (float) (m[1] - me[1] - 1.6), (float) (m[2] - me[2])).normalize().add(0, 0.55f, 0).normalize();
		}
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		float burst = t - NlClock.HIT, flash = burst < 0 ? 0 : (float) ((1 - Math.exp(-burst / 0.04)) * Math.exp(-burst / 1.2));
		// (where the furnace is seen: drawn nearer and smaller with the rest of it, `aloft`)
		float[] at = c.motion.sleigh(t);
		double[] f = new double[3];
		for (int j = 0; j < 3; j++) {
			f[j] = (at[j] + (c.furnace[j] - at[j]) * seen[1] + (j == 0 ? r.ax - eye.x : j == 1 ? r.ay - eye.y : r.az - eye.z)) * seen[0];
		}
		Vector4f fire = new Vector4f((float) f[0], (float) f[1], (float) f[2],
				(float) (1.0 + 0.7 * NlMotion.effort(t)));
		CAST.lights = new OrGpuRender.Lights(1, 1 - night, key, (float) Math.max(seen[0] * seen[1], 1e-3), fire, 0.9f * flash);
		OrGpuRender.Lights l = new OrGpuRender.Lights((float) (1 - NlMotion.step(5, 9, burst)), 1 - night, key, 1, new Vector4f(), 1.1f * flash);
		LITTER[0].lights = l;
		LITTER[1].lights = l;
	}

	/**
	 * The team as the sky shows it (orblocks.vsh's `aloft`): clear of the fog at the render distance's end, and what is past the
	 * picture's far plane drawn nearer and as much smaller, which looks the same. `away`: how much of its size it is seen at, about the sleigh,
	 * `at`: out of the moon's middle it comes as a speck (NlClock.comes), and dwindles again into the star it leaves (NlClock.away). Gives how much nearer it is drawn, a share of how far off it is.
	 */
	static double aloft(float[] p, double ex, double ey, double ez, double far, float[] at, double away) {
		double grown = 1;
		if (away < 1) {
			// (shooting off: all of it drawn in toward the sleigh as it dwindles, so it stays whole)
			for (int i = 0; i + 8 <= p.length; i += 8) {
				for (int j = 0; j < 3; j++) {
					p[i + j] = (float) (at[j] + (p[i + j] - at[j]) * away);
				}
			}
			grown = away;
		}
		double most = 0;
		for (int i = 0; i + 8 <= p.length; i += 8) {
			if (p[i + 3] != 0 || p[i + 4] != 0 || p[i + 5] != 0 || p[i + 6] != 0) {
				double x = p[i] - ex, y = p[i + 1] - ey, z = p[i + 2] - ez;
				most = Math.max(most, x * x + y * y + z * z);
			}
		}
		double k = Math.min(1, far / Math.max(Math.sqrt(most), 1));
		float len = (float) (2 + k * grown);
		for (int i = 0; i + 8 <= p.length; i += 8) {
			p[i] = (float) (ex + (p[i] - ex) * k);
			p[i + 1] = (float) (ey + (p[i + 1] - ey) * k);
			p[i + 2] = (float) (ez + (p[i + 2] - ez) * k);
			for (int j = 3; j < 7; j++) {
				p[i + j] *= len;
			}
		}
		return k;
	}

	/**
	 * Which pieces are drawn no longer: whose real blocks this client has now, a few frames on (its chunk's mesh is on its way); whose blocks are in
	 * Distant Horizons' land, a few seconds on.
	 */
	private static void settle(Run r, float t, Minecraft mc) {
		if (mc.level == null) {
			return;
		}
		long now = System.nanoTime();
		boolean ask = r.real && t > NlClock.STAR && now - r.asked > 1_000_000_000L;
		java.util.List<FarCover.Ask> asks = new java.util.ArrayList<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (NlDebris.Piece p : r.ready.litter.pieces) {
			int i = p.index();
			if (r.gone[i] || t < p.t1() || Float.isNaN(r.rest[i])) {
				continue;
			}
			if (r.seen[i] == 0) {
				NlModel.Vox v = p.model().voxels.get(p.model().voxels.size() / 2);
				int[] d = p.laid(v.x(), v.y(), v.z());
				at.set(r.fx.bx() + (int) p.x1() + d[0], r.fx.by() + 1 + Math.round(r.rest[i]) + d[1], r.fx.bz() + (int) p.z1() + d[2]);
				String name = v.block().indexOf('[') < 0 ? v.block() : v.block().substring(0, v.block().indexOf('['));
				// (a piece may lie over the edge of what the game draws: the rest of it is then Distant Horizons' to show)
				FarCover.Ask all = r.whole[i] == null ? r.whole[i] = whole(r, p) : r.whole[i];
				boolean loaded = true;
				for (int[] w : all.at()) {
					loaded &= FarCover.near(mc.level, w[0], w[2]);
				}
				if (!loaded) {
					if (r.far[i] != 0) {
						r.gone[i] = now - r.far[i] > BOTH * 1e9;
					} else if (ask) {
						asks.add(all);
					}
					r.gone[i] |= r.over != 0 && now - r.over > NEVER * 1e9;
					continue;
				}
				if (!BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(at).getBlock()).toString().equals(name)) {
					// (long after the strike it is not coming: not laid, or broken since)
					r.gone[i] = r.over != 0 && now - r.over > LATE * 1e9;
					continue;
				}
			}
			r.gone[i] = ++r.seen[i] > 12;
		}
		if (!asks.isEmpty()) {
			r.asked = now;
			FarCover.ask(mc.level, asks, i -> r.far[i] = System.nanoTime());
		}
	}

	/** What Distant Horizons' land must hold for all of a piece to be seen there: its furthest blocks each way (it may lie over several chunks, each taken in at its own time). */
	private static FarCover.Ask whole(Run r, NlDebris.Piece p) {
		int[][] at = new int[6][];
		String[] names = new String[6];
		for (NlModel.Vox v : p.model().voxels) {
			int[] d = p.laid(v.x(), v.y(), v.z());
			int[] w = {r.fx.bx() + (int) p.x1() + d[0], r.fx.by() + 1 + Math.round(r.rest[p.index()]) + d[1], r.fx.bz() + (int) p.z1() + d[2]};
			for (int k = 0; k < 6; k++) {
				if (at[k] == null || (k % 2 == 0 ? w[k / 2] > at[k][k / 2] : w[k / 2] < at[k][k / 2])) {
					at[k] = w;
					names[k] = v.block().indexOf('[') < 0 ? v.block() : v.block().substring(0, v.block().indexOf('['));
				}
			}
		}
		return new FarCover.Ask(p.index(), at, names);
	}

	/** The live words of the table (NlWords), from the poses this frame was drawn with. */
	public static void table(Look.Table a, Net.StrikeFx s, float t, boolean prime) {
		int[] w = a.words();
		Run r = run;
		if (prime || w == null || w.length < NlWords.THROW_Y) {
			return;
		}
		put(w, NlWords.SOFT, ClientState.impact ? 0 : 1);
		if (r != null && r.ready != null && r.fx.id() == s.id() && !r.failed) {
			live(w, r.ready.cast, t, r.came);
		}
		if (r != null && r.fx.id() == s.id()) {
			r.snow.frame(a, t);
		}
		a.changed(NlWords.SLEIGH, NlWords.TOLD);
		a.changed(NlWords.BEAM, NlWords.THROW_Y);
		// (and from those what the pass would work out at every pixel alike)
		int[] near = NlNear.write(w, t);
		if (near.length >= NlNear.END) {
			a.words(near);
			a.changed(NlNear.AT, NlNear.END);
		}
	}

	private static void put(int[] w, int i, double... v) {
		for (int k = 0; k < v.length; k++) {
			w[i + k] = Float.floatToRawIntBits((float) v[k]);
		}
	}

	private static double linear(int c) {
		double v = c / 255.0;
		return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	/** Where the sleigh, the last present, the star, every beam and every thrown present are now. */
	static void live(int[] w, NlCast c, float t, float came) {
		NlGeo g = c.motion.geo;
		boolean on = t < NlClock.GONE + 0.3f;
		put(w, NlWords.SLEIGH, c.furnace[0], c.furnace[1], c.furnace[2], on ? (0.5 + 0.8 * NlMotion.effort(t)) * NlClock.away(t) * came : 0);
		put(w, NlWords.LAST, c.lastAt[0], c.lastAt[1], c.lastAt[2], t < NlClock.HIT ? 15 : 0);
		float[] sl = c.motion.sleigh(Math.min(t, NlClock.GLINT));
		put(w, NlWords.STARW, sl[0], sl[1], sl[2], NlClock.glint(t));
		for (int i = 0; i < NlBeams.DEER; i++) {
			int o = NlWords.BEAM + i * NlWords.BEAM_W, run = 0;
			double[] to = NlBeams.at(g, i, t);
			for (int k = 1; k < 3; k++) {
				// (its colour changes while it is cold, halfway between two runs)
				run = t > (NlClock.RUNS[k - 1][1] + NlClock.RUNS[k][0]) / 2 + 0.6f ? k : run;
			}
			NlBeams.Cut cut = NlBeams.cut(g, run, i);
			int rgb = NlBeams.COLOUR[run][i];
			double[] f = c.from[i];
			if (to == null) {
				put(w, o, f[0], f[1], f[2], 0, f[0], 0, f[2], cut.width());
			} else {
				put(w, o, f[0], f[1], f[2], to[2], to[0], 0, to[1], cut.width());
			}
			put(w, o + 8, linear(rgb >> 16 & 255), linear(rgb >> 8 & 255), linear(rgb & 255), c.charge[i]);
		}
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			double[] p = c.thrownAt(i);
			boolean there = p != null && t >= NlClock.THROWS[i][0] && t < NlClock.THROWS[i][1];
			put(w, NlWords.THROWN + i * NlWords.THROWN_W, there ? p[0] : 0, there ? p[1] : 0, there ? p[2] : 0, there ? 1 : 0);
		}
	}
}
