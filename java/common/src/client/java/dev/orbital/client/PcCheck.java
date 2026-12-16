package dev.orbital.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.DeviceType;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.orbital.OrbitalMod;
import dev.orbital.client.wheel.WheelNet;
import dev.orbital.uplink.PcFit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * The PC test (the port's own; uplink/PcFit says what is made of it): two and a half seconds of a smoke march like the strike passes'
 * (`shaders/post/pcbench.fsh`) drawn offscreen, in a target sized so that a draw costs the card ~2 ms whatever the card, as many
 * draws a frame as keep it busy for 60% of the frame (4 to 12 ms: busy enough that it raises its clocks, as a strike makes it),
 * each frame's draws timed by the card's own timestamps and never waited for. Its time a pixel (the tenth fastest frame of the
 * last half), times the player's own pixels, against the reference's (an RTX 4070 SUPER at 2560 x 1366), is how much
 * slower than the reference this PC draws a strike. The frame rate dips for those seconds while the wheel is open.
 *
 * <p>It runs the first time the wheel opens (and again on a new card, and from the settings page's TEST MY PC), never while a
 * strike is under way. Where it can't run (no timestamps, its shader failed) the card's name gives a rough guess
 * (PcFit.speedOfName). The result is kept with the client's settings (ClientState). Only the very first result of a fresh install
 * may set QUALITY, only if the player has never chosen it (a settings file from before the test counts as chosen), and only lower
 * (PcFit.firstPick: PERFORMANCE on a weak PC, never FULL by itself); after that the wheel only recommends (APPLY on the settings page).
 *
 * <p>`-Dorbital.bench.score=N` takes the score as N whatever the test said (for pictures of a weak PC), and sets nothing.
 */
public final class PcCheck {
	private PcCheck() {}

	/**
	 * The reference's time a pixel over pcbench.fsh, ns: an RTX 4070 SUPER (Linux, the game's OpenGL, offscreen under gamescope),
	 * measured with this class at 2560 x 1366 (`tools/mcctl.py pc test`, 2026-12-03: 2.00 to 2.21 over five tests with the wheel
	 * open, 2.81 for the first, 3.11 once with it shut; its draws 2048 wide). Measure it again whenever pcbench.fsh or the way it
	 * is timed changes.
	 */
	static final double REF_NS_PER_PIXEL = 2.05;
	/** A score given on the command line (`-Dorbital.bench.score=N`, or `tools/mcctl.py pc score N|off`), or NaN. */
	static volatile float OVERRIDE = parse(System.getProperty("orbital.bench.score"));
	/** [warn] With OVERRIDE, whether the score is taken as guessed from the card's name (`pc score N guessed`): the wheel's GUESSED wording. */
	static volatile boolean OVERRIDE_GUESSED = Boolean.getBoolean("orbital.bench.guessed");

	/**
	 * What a draw should cost the card (ns); the share of a frame's time the test's draws take (several draws a frame, so the card
	 * is busy enough to raise its clocks: at one short draw a frame an RTX 4070 SUPER stayed at its idle clocks and drew five times
	 * slower), and the least and most of that (ns); how long the test runs once its draws are sized, at most, and for its shader.
	 */
	private static final double DRAW_NS = 2e6, SHARE = 0.6, LEAST_NS = 4e6, MOST_FRAME_NS = 12e6;
	private static final int SAMPLES = 15, RING = 8, MOST_DRAWS = 12;
	private static final long RUN_NS = 2_500_000_000L, MOST_NS = 8_000_000_000L, BUILD_NS = 30_000_000_000L;
	/** The first draws' target (pixels wide, high): small, so even a slow card's first draw is short. */
	private static final int FIRST_W = 512, FIRST_H = 128;

	private enum Phase {
		IDLE, BUILDING, RUNNING
	}

	private static Phase phase = Phase.IDLE;
	private static RenderPipeline pipe;
	private static TextureTarget target;
	private static MappableRingBuffer ubo;
	private static GpuQueryPool pool;
	private static float period = 1f;
	private static final long[] slotFrame = new long[RING];
	private static final int[] slotPixels = new int[RING];
	private static long draws, sizedAt, startNs, runNs, sizedNs, lastFrameNs;
	/** Timings the card gave back as zero or less (Apple's OpenGL gives every timestamp as 0: the Mac tester's "0 timings"), and slots given back at all. */
	private static int zeroes, returned;
	/** With no timing to show for this long, the card gives none: the test stops and guesses from the card's name, rather than drawing on to MOST_NS. */
	private static final long NONE_NS = 1_500_000_000L;
	/** The frames' length, smoothed (ns), and the draws this frame. */
	private static double frameNs = 16.7e6;
	private static final List<Double> samples = new ArrayList<>();
	private static boolean sized;
	/** Whether this test is the first ever (the player has no result kept), and whether one has run this session. */
	private static boolean first, ranThisSession;
	/** What THIS PC's row says after the first test chose QUALITY (null: nothing), and whether the settings page has news not yet seen. */
	private static String said;
	private static boolean unseen;
	private static String lastLog = "not run";

	private static float parse(String v) {
		try {
			return v == null ? Float.NaN : Float.parseFloat(v);
		} catch (NumberFormatException e) {
			return Float.NaN;
		}
	}

	// ---- the card ----

	private static DeviceInfo info() {
		try {
			return RenderSystem.getDevice().getDeviceInfo();
		} catch (Throwable t) {
			return null;
		}
	}

	/** The card's name as the device gives it ("" if not known). */
	public static String gpuName() {
		DeviceInfo d = info();
		return d == null || d.name() == null ? "" : d.name().replace('\n', ' ').trim();
	}

	private static boolean integrated() {
		DeviceInfo d = info();
		return d != null && (d.type() == DeviceType.INTEGRATED || d.type() == DeviceType.CPU);
	}

	/** The card's memory, MB, where its OpenGL driver says (NVX_gpu_memory_info, ATI_meminfo's free texture memory), else -1. Context only. */
	static int vramMb() {
		try {
			// (the game's OpenGL context's own: none on another backend, or off the render thread)
			org.lwjgl.opengl.GLCapabilities caps = org.lwjgl.opengl.GL.getCapabilities();
			if (caps.GL_NVX_gpu_memory_info) {
				return org.lwjgl.opengl.GL11C.glGetInteger(0x9048) / 1024; // GL_GPU_MEMORY_INFO_TOTAL_AVAILABLE_MEMORY_NVX, kB
			}
			if (caps.GL_ATI_meminfo) {
				int[] v = new int[4];
				org.lwjgl.opengl.GL11C.glGetIntegerv(0x87FC, v); // GL_TEXTURE_FREE_MEMORY_ATI: free kB first
				return v[0] / 1024;
			}
		} catch (Throwable t) {
			// (not OpenGL, or the driver said no)
		}
		return -1;
	}

	/** The pixels the game draws the world at now. */
	private static double pixels() {
		var t = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		return t == null ? 0 : (double) t.width * t.height;
	}

	// ---- what the wheel shows ----

	/** This PC as the wheel shows it (Ctx.pc). */
	public static PcFit.Pc pc() {
		String card = PcFit.shortName(gpuName());
		PcFit.State state = phase != Phase.IDLE ? PcFit.State.TESTING : PcFit.State.DONE;
		float factor;
		boolean guessed = false;
		if (!Float.isNaN(OVERRIDE) && OVERRIDE > 0f) {
			factor = 100f / OVERRIDE;
			guessed = OVERRIDE_GUESSED;
		} else if (sameCard() && ClientState.pcNsPerPixel > 0) {
			factor = PcFit.factor(ClientState.pcNsPerPixel, pixels(), REF_NS_PER_PIXEL);
		} else if (sameCard() && ClientState.pcSpeedGuess > 0f) {
			factor = PcFit.factorOfSpeed(ClientState.pcSpeedGuess, pixels());
			guessed = true;
		} else {
			factor = Float.NaN;
			if (state == PcFit.State.DONE) {
				state = PcFit.State.UNTESTED;
			}
		}
		return new PcFit.Pc(state, factor, guessed, card, said, unseen && !Float.isNaN(factor) && phase == Phase.IDLE);
	}

	private static boolean sameCard() {
		return !ClientState.pcGpu.isEmpty() && ClientState.pcGpu.equals(gpuName());
	}

	/** The settings page was opened: its news is seen. */
	public static void seen() {
		unseen = false;
	}

	/** QUALITY was set (by the player, or APPLY): the line about the first test's choice goes, and a new recommendation is news no more. */
	public static void qualityChosen() {
		said = null;
		unseen = false;
	}

	/** The wheel opened: the first test, or a new card's. */
	public static void wheelOpened() {
		if (phase == Phase.IDLE && !ranThisSession && !sameCard()) {
			start();
		}
	}

	/** TEST MY PC (or `tools/mcctl.py pc test`). */
	public static void test() {
		if (phase == Phase.IDLE) {
			start();
		}
	}

	private static void start() {
		first = ClientState.pcGpu.isEmpty() && Double.isNaN(ClientState.pcNsPerPixel) && Float.isNaN(ClientState.pcSpeedGuess);
		ranThisSession = true;
		phase = Phase.BUILDING;
		startNs = System.nanoTime();
		samples.clear();
		sized = false;
		draws = 0;
		sizedAt = 0;
		lastFrameNs = 0L;
		zeroes = 0;
		returned = 0;
		Arrays.fill(slotFrame, -1L);
		try {
			if (pipe == null) {
				BindGroupLayout layout = BindGroupLayout.builder().withUniform("PcBench_block", UniformType.UNIFORM_BUFFER).build();
				pipe = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
						.withVertexShader(OrbitalMod.id("post/strike"))
						.withFragmentShader(OrbitalMod.id("post/pcbench"))
						.withLocation(OrbitalMod.id("pipeline/pcbench_post"))
						.withBindGroupLayout(layout)
						.withColorTargetState(0, new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
						.build();
			}
			ShaderWarmup.urgent(pipe);
		} catch (Throwable t) {
			guess("its pass could not be made: " + t);
		}
	}

	/** Each frame, at the end of the level's main rendering (render thread): a draw of the test, and the card's times taken in. */
	static void frame() {
		if (phase == Phase.IDLE) {
			return;
		}
		try {
			step();
		} catch (Throwable t) {
			guess("it failed: " + t);
		}
	}

	private static void step() {
		long now = System.nanoTime();
		if (phase == Phase.BUILDING) {
			if (ShaderWarmup.failed(pipe)) {
				guess("its shader did not compile");
				return;
			}
			if (!ShaderWarmup.ready(pipe)) {
				if (now - startNs > BUILD_NS) {
					guess("its shader was not built in time");
				}
				return;
			}
			DeviceInfo d = info();
			period = d == null || !(d.timestampPeriod() > 0f) ? 1f : d.timestampPeriod();
			if (pool == null) {
				pool = RenderSystem.getDevice().createTimestampQueryPool(RING * 2);
			}
			phase = Phase.RUNNING;
			runNs = now;
		}
		if (lastFrameNs != 0L) {
			frameNs += (Math.min(now - lastFrameNs, 100e6) - frameNs) * 0.1;
		}
		lastFrameNs = now;
		collect(false);
		if (returned == zeroes && now - runNs >= NONE_NS) {
			// (no timing yet: the driver's timer reads zero, or gives nothing back: a guess from the card's name, at once)
			noTimings();
			return;
		}
		boolean enough = sized && now - sizedNs >= RUN_NS && samples.size() >= SAMPLES;
		if (enough || now - runNs >= MOST_NS) {
			finish();
			return;
		}
		// (never beside a strike: its passes would be timed with the test's)
		if (ClientState.strikeOn()) {
			// (given up, nothing kept: the next wheel opened tests again)
			phase = Phase.IDLE;
			release();
			ranThisSession = false;
			return;
		}
		int slot = (int) (draws % RING);
		if (slotFrame[slot] >= 0) {
			return; // (the card has not given that slot's times back yet: wait a frame)
		}
		size();
		if (ubo == null) {
			ubo = new MappableRingBuffer(() -> "orbital pc test", 130, 16);
		}
		try (GpuBufferSlice.MappedView v = ubo.currentBuffer().map(false, true)) {
			Std140Builder.intoBuffer(v.data()).putVec4((float) (draws % 4096), 0f, 0f, 0f);
		}
		// (once sized, as many draws as keep the card busy for SHARE of a frame: timed together)
		int n = 1;
		if (sized && !samples.isEmpty()) {
			double drawNs = median(samples, 0) * target.width * target.height;
			double budget = Math.max(LEAST_NS, Math.min(MOST_FRAME_NS, SHARE * frameNs));
			n = (int) Math.max(1, Math.min(MOST_DRAWS, Math.round(budget / Math.max(drawNs, 1.0))));
		}
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		enc.writeTimestamp(pool, slot * 2);
		for (int k = 0; k < n; k++) {
			try (RenderPass rp = enc.createRenderPass(() -> "Orbital PC test", target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
				rp.setPipeline(RenderSystem.getCompiledPipeline(pipe));
				RenderSystem.bindDefaultUniforms(rp);
				rp.setUniform("PcBench_block", ubo.currentBuffer());
				rp.draw(3, 1, 0, 0);
			}
		}
		enc.writeTimestamp(pool, slot * 2 + 1);
		ubo.rotate();
		slotFrame[slot] = draws;
		slotPixels[slot] = n * target.width * target.height;
		draws++;
	}

	/** The target for the next draw: small for the first few, then as big as a draw of DRAW_NS on this card (at most the screen). */
	private static void size() {
		int w = FIRST_W, h = FIRST_H;
		if (sized) {
			return;
		}
		if (samples.size() >= 3) {
			double ns = median(samples, 0);
			double want = Math.max(DRAW_NS / Math.max(ns, 1e-4), 128.0 * 64.0);
			want = Math.min(want, Math.max(pixels(), FIRST_W * FIRST_H));
			var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			w = Math.max(64, Math.min(main == null ? 2048 : main.width, 2048));
			h = (int) Math.max(32, Math.min(4096, Math.round(want / w)));
			sized = true;
			sizedAt = draws;
			sizedNs = System.nanoTime();
			samples.clear(); // (the small draws were the card waking up: only the sized ones count)
		}
		if (target == null || target.width != w || target.height != h) {
			if (target != null) {
				target.destroyBuffers();
			}
			target = new TextureTarget("orbital pc test", w, h, GpuFormat.RGBA8_UNORM, null);
		}
	}

	/** The card's times for the draws it has finished (`all`: every pending one, as given; never waited for). */
	private static void collect(boolean all) {
		for (int s = 0; s < RING; s++) {
			if (slotFrame[s] < 0) {
				continue;
			}
			OptionalLong a = pool.getValue(s * 2), b = pool.getValue(s * 2 + 1);
			if (a.isPresent() && b.isPresent()) {
				double ns = (b.getAsLong() - a.getAsLong()) * (double) period;
				returned++;
				if (!(ns > 0)) {
					zeroes++;
				}
				if (ns > 0 && slotPixels[s] > 0 && (!sized || slotFrame[s] >= sizedAt)) {
					samples.add(ns / slotPixels[s]);
				}
				slotFrame[s] = -1L;
			} else if (all) {
				slotFrame[s] = -1L;
			}
		}
	}

	/** The middle of the samples after the first `skip` share of them. */
	private static double median(List<Double> v, double skip) {
		return percentile(v, skip, 0.5);
	}

	/** The `q` quantile of the samples after the first `skip` share of them. */
	private static double percentile(List<Double> v, double skip, double q) {
		int from = (int) (v.size() * skip);
		List<Double> s = new ArrayList<>(v.subList(from, v.size()));
		s.sort(Double::compare);
		return s.isEmpty() ? Double.NaN : s.get(Math.min(s.size() - 1, (int) (s.size() * q)));
	}

	private static void finish() {
		if (samples.size() < 5) {
			if (returned == zeroes) {
				noTimings();
			} else {
				guess("the card gave back " + samples.size() + " timings");
			}
			return;
		}
		// (the card's clocks rise over the first part: the tenth fastest of the last half)
		double ns = percentile(samples, 0.5, 0.1);
		phase = Phase.IDLE;
		release();
		ClientState.pcGpu = gpuName();
		ClientState.pcNsPerPixel = ns;
		ClientState.pcSpeedGuess = PcFit.speedOfName(gpuName(), integrated());
		float factor = PcFit.factor(ns, pixels(), REF_NS_PER_PIXEL);
		lastLog = String.format(Locale.ROOT, "%.4f ns a pixel over %d draws (%d kept), score %.0f at %.0f pixels", ns, draws, samples.size(), PcFit.score(factor), pixels());
		done(factor);
	}

	/**
	 * The card gives no timings (its timer reads zero, as Apple's OpenGL does, or nothing comes back): not a fault, so said at INFO
	 * once, and the card's name gives the guess, as when the test can't run.
	 */
	private static void noTimings() {
		String why = returned > 0 && zeroes == returned ? "its driver's timer reads zero (" + returned + " timings, all 0)"
				: returned == 0 ? "its driver gave no timings back in " + (System.nanoTime() - runNs) / 1_000_000L + " ms" : "its driver gave back no usable timing (" + zeroes + " of " + returned + " zero)";
		guess(why, false);
	}

	/** The test could not run: the card's name gives a rough guess instead. */
	private static void guess(String why) {
		guess(why, true);
	}

	private static void guess(String why, boolean fault) {
		phase = Phase.IDLE;
		release();
		String name = gpuName();
		float speed = PcFit.speedOfName(name, integrated());
		ClientState.pcGpu = name;
		ClientState.pcNsPerPixel = Double.NaN;
		ClientState.pcSpeedGuess = speed;
		if (fault) {
			OrbitalMod.LOGGER.warn("orbital: the PC test could not run ({}); guessing from the card's name ({}): {} of the reference's speed", why, name, speed);
		} else {
			OrbitalMod.LOGGER.info("orbital: the PC test can't time this card ({}); guessed from its name ({}): {} of the reference's speed", why, name, speed);
		}
		lastLog = "guessed: " + why;
		done(PcFit.factorOfSpeed(speed, pixels()));
	}

	/**
	 * A result: kept; on the very first test of a fresh install (QUALITY never chosen), QUALITY lowered to what it recommends if that is
	 * lighter (PcFit.firstPick: never raised); else recommended.
	 */
	private static void done(float factor) {
		int want = PcFit.recommend(PcFit.score(factor));
		int now = ClientState.qualityLite ? PcFit.PERFORMANCE : ClientState.qualityFull ? PcFit.FULL : PcFit.FAST;
		int pick = PcFit.firstPick(want, now);
		if (want >= 0 && (pick >= 0 || want == now) && first && !ClientState.qualityTouched && Float.isNaN(OVERRIDE)) {
			if (pick >= 0) {
				ClientState.qualityFull = pick == PcFit.FULL;
				ClientState.qualityLite = pick == PcFit.PERFORMANCE;
				WheelNet.sync();
			}
			said = PcFit.TIERS[want] + " CHOSEN FOR THIS PC";
			unseen = true;
		} else {
			said = null;
			unseen = want >= 0 && want != now;
		}
		ClientState.save();
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: PC test on {} ({} MB): {}; QUALITY {} recommended{}", gpuName(), vramMb(), lastLog,
				want >= 0 ? PcFit.TIERS[want] : "-", said != null ? " and chosen" : "");
	}

	private static void release() {
		if (target != null) {
			target.destroyBuffers();
			target = null;
		}
		if (pool != null) {
			try {
				pool.close();
			} catch (Throwable ignored) {
				// (gone with the device)
			}
			pool = null;
		}
		Arrays.fill(slotFrame, -1L);
	}

	/** For `tools/mcctl.py pc`: where the test stands and what it found. */
	static String describe() {
		PcFit.Pc p = pc();
		return String.format(Locale.ROOT, "ok phase %s card %s vram %d pixels %.0f ns %s guess %s factor %.3f score %.1f recommend %s guessed %s said %s unseen %s last %s",
				phase, gpuName().replace(' ', '_'), vramMb(), pixels(), ClientState.pcNsPerPixel, ClientState.pcSpeedGuess, p.factor(), p.score(),
				p.recommend() >= 0 ? PcFit.TIERS[p.recommend()] : "-", p.guessed(), said == null ? "-" : said.replace(' ', '_'), p.unseen(), lastLog.replace(' ', '_'));
	}
}
