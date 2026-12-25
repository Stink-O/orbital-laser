package dev.orbital.client;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiHeightFogDirection;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiHeightFogMixMode;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiFogRenderParam;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * What stands on Distant Horizons' land, past the render distance, and is drawn by the mod as boxes (OrGpuRender): hidden by that land where it
 * lies before it, and in its haze. Its land is drawn into pictures of its own, and the game's depth is sky there, so without this
 * a thing behind a hill shows through it, sharp and dark against pale land, and looks to hang in the air (2026-12-24: the Naughty
 * List's canes and little trees). Also whether its land holds a block by now, so what is drawn can give way to it.
 */
public final class FarCover {
	private FarCover() {}

	/** Its depth picture and how to read it ({@link DhDepth}): a view distance is b / (depth + a), the depth taken from 0..1 to -1..1 first where `wide`. */
	public record Depth(GpuTextureView view, float a, float b, boolean wide) {}

	/** This frame's, or null: no Distant Horizons, or it draws nothing. */
	public static Depth depth() {
		if (!StrikeShader.DH_LOADED) {
			return null;
		}
		GpuTextureView v = DhDepth.view();
		return v == null ? null : new Depth(v, DhDepth.a, DhDepth.b, DhDepth.negOneRange);
	}

	/** From how far off (blocks, level) its land is what is seen, and no longer the game's. */
	public static float from() {
		return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f - 16f;
	}

	private static boolean said;

	static void register() {
		Dh.register();
	}

	/**
	 * Whether the game itself draws the land at (x, z): its chunk is here (asked of the chunks: a client level's own hasChunk says yes to all) and
	 * within the render distance (a client holds a few chunks more than it draws, and there Distant Horizons' land is what is seen).
	 */
	static boolean near(ClientLevel level, int x, int z) {
		var eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		return Math.hypot(x + 0.5 - eye.x, z + 0.5 - eye.z) < from() && level.getChunkSource().hasChunk(x >> 4, z >> 4);
	}

	/** The haze's colour, 0xRRGGBB (-1: there is none now). */
	public static int hazeColour() {
		return StrikeShader.DH_LOADED ? Dh.hazeColour() : -1;
	}

	/** How much of its haze lies over a point (x, y, z) from the eye, 0 to 1: as its own fog shader has it. None short of its land. */
	public static float haze(double x, double y, double z) {
		return StrikeShader.DH_LOADED ? Dh.haze(x, y, z) : 0;
	}

	/** A pose's last number (OrGpuRender's boxes, `overLand`): its glow, and how much haze is over it. */
	public static float pack(double glow, double haze) {
		return (float) (Math.min(3.9, Math.max(0, glow)) + 4 * Math.round(255 * haze));
	}

	/** Some blocks asked after together: their places in the world and their names. */
	public record Ask(int id, int[][] at, String[] names) {}

	private static ExecutorService asker;
	private static volatile boolean asking;

	/**
	 * Whether Distant Horizons' land holds these blocks by now: each lot it holds the whole of is given to `has` (on a thread of its own: its land is read from its
	 * files). Nothing while the last lot is still being asked after.
	 */
	static void ask(ClientLevel level, List<Ask> of, IntConsumer has) {
		if (!StrikeShader.DH_LOADED || asking || of.isEmpty()) {
			return;
		}
		asking = true;
		if (asker == null) {
			asker = Executors.newSingleThreadExecutor(r -> {
				Thread t = new Thread(r, "orbital-far-cover");
				t.setDaemon(true);
				return t;
			});
		}
		List<Ask> all = new ArrayList<>(of);
		asker.execute(() -> {
			try {
				Dh.ask(level, all, has);
			} catch (Throwable t) {
				if (!said) {
					said = true;
					dev.orbital.OrbitalMod.LOGGER.warn("orbital: Distant Horizons could not be asked what its land holds", t);
				}
			} finally {
				asking = false;
			}
		});
	}

	/** Every call into Distant Horizons (loaded only when it is). */
	private static final class Dh {
		/** Its haze as last drawn (its own fog's numbers, a share of its reach each), null while it has none. */
		private record Haze(long at, int rgb, float reach, float high, float eyeY, EDhApiFogFalloff far, float start, float end, float min, float max, float dense, EDhApiFogFalloff tall,
				EDhApiHeightFogMixMode mix, EDhApiHeightFogDirection way, float base, float start2, float end2, float min2, float max2, float dense2) {}

		private static volatile Haze haze;
		static int hazeColour() {
			Haze h = haze;
			return h == null || System.nanoTime() - h.at > 250_000_000L ? -1 : h.rgb;
		}

		static float haze(double x, double y, double z) {
			Haze h = haze;
			if (h == null || hazeColour() < 0) {
				return 0;
			}
			double level = Math.hypot(x, z), near = from(), on = Math.max(0, Math.min(1, (level - near) / 32));
			if (on == 0) {
				return 0;
			}
			double far = fog(h.far, (h.mix == EDhApiHeightFogMixMode.SPHERICAL ? Math.sqrt(level * level + y * y) : level) / h.reach, h.start, h.end, h.min, h.max, h.dense), tall = 0;
			boolean on2 = h.mix != EDhApiHeightFogMixMode.SPHERICAL && h.mix != EDhApiHeightFogMixMode.CYLINDRICAL;
			if (on2) {
				double v = h.way.basedOnCamera ? y : y - (h.base - h.eyeY);
				tall = fog(h.tall, (h.way.fogAppliesUp && h.way.fogAppliesDown ? Math.abs(v) : h.way.fogAppliesDown ? -v : v) / h.high, h.start2, h.end2, h.min2, h.max2, h.dense2);
			}
			return (float) (on * Math.max(0, Math.min(1, mixed(h.mix, far, tall))));
		}

		private static double fog(EDhApiFogFalloff f, double x, double start, double end, double min, double max, double dense) {
			x = (x - start) / (end - start);
			return switch (f) {
				case LINEAR -> min + (max - min) * Math.max(0, Math.min(1, x));
				case EXPONENTIAL -> max - (max - min) / Math.exp(Math.max(0, x) * dense);
				default -> max - (max - min) / Math.exp(Math.max(0, x) * dense * Math.max(0, x) * dense);
			};
		}

		private static double mixed(EDhApiHeightFogMixMode m, double a, double b) {
			return switch (m) {
				case MAX -> Math.max(a, b);
				case ADDITION -> a + b;
				case MULTIPLY -> a * b;
				case INVERSE_MULTIPLY -> 1 - (1 - a) * (1 - b);
				case LIMITED_ADDITION -> a + Math.max(a, b);
				case MULTIPLY_ADDITION -> a + a * b;
				case INVERSE_MULTIPLY_ADDITION -> a + 1 - (1 - a) * (1 - b);
				case AVERAGE -> (a + b) / 2;
				default -> a;
			};
		}

		static void register() {
			try {
				DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhApiBeforeFogRenderEvent() {
					@Override
					public void beforeRender(DhApiCancelableEventParam<DhApiBeforeFogRenderEvent.EventParam> e) {
						DhApiFogRenderParam p = e.value.getFogRenderParam();
						Integer chunks = DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
						Minecraft mc = Minecraft.getInstance();
						if (p == null || chunks == null || mc.level == null) {
							return;
						}
						haze = new Haze(System.nanoTime(), p.getFogColor().getRGB() & 0xffffff, chunks * 16f, mc.level.getHeight(), (float) mc.gameRenderer.mainCamera().position().y, p.getFarFogFalloff(),
								p.getFarFogStartPercent(), p.getFarFogEndPercent(), p.getFarFogMinThickness(), p.getFarFogMaxThickness(), p.getFarFogDensity(), p.getHeightFogFalloff(),
								p.getHeightFogMixingMode(), p.getHeightFogDirection(), p.getHeightFogBaseHeight(), p.getHeightFogStartPercent(), p.getHeightFogEndPercent(),
								p.getHeightFogMinThickness(), p.getHeightFogMaxThickness(), p.getHeightFogDensity());
						if (!logged) {
							logged = true;
							dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "Distant Horizons' haze: {}", haze);
						}
					}
				});
			} catch (Throwable t) {
				dev.orbital.OrbitalMod.LOGGER.warn("orbital: Distant Horizons' haze is not known: what stands on its land is drawn without it", t);
			}
		}

		private static boolean logged;

		static void ask(ClientLevel level, List<Ask> of, IntConsumer has) {
			var repo = DhApi.Delayed.terrainRepo;
			var world = DhApi.Delayed.worldProxy;
			if (repo == null || world == null || !world.worldLoaded()) {
				return;
			}
			IDhApiLevelWrapper on = null;
			String name = level.dimension().identifier().toString();
			for (IDhApiLevelWrapper w : world.getAllLoadedLevelWrappers()) {
				Object o = w.getWrappedMcObject();
				// (the server's own in single player, whose land is the newest; else this client's)
				if (o == level && on == null || o instanceof net.minecraft.server.level.ServerLevel s && s.dimension().identifier().toString().equals(name)) {
					on = w;
				}
			}
			if (on == null) {
				return;
			}
			try (var cache = repo.createSoftCache()) {
				for (Ask a : of) {
					boolean all = true;
					for (int k = 0; all && k < a.at.length; k++) {
						int[] p = a.at[k];
						var r = repo.getSingleDataPointAtBlockPos(on, p[0], p[1], p[2], cache);
						all = r != null && r.success && r.payload != null && r.payload.blockStateWrapper != null && r.payload.blockStateWrapper.getSerialString().startsWith(a.names[k]);
					}
					if (all) {
						has.accept(a.id);
					}
				}
			}
		}
	}
}
