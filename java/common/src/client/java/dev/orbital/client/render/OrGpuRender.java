package dev.orbital.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbital.OrbitalMod;
import dev.orbital.client.FarCover;
import dev.orbital.client.GpuSpans;
import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.orrery.OrRender;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The renderer behind {@link OrRender}: the clockwork's boxes of real block textures in up to 512 groups, each posed and glowing each
 * frame, lit as the world's blocks with smooth ambient occlusion and block light within a group, and up to 65,536 pieces of rubble flown
 * on the graphics card from fourteen floats each and a clock; both drawn with the opaque geometry, in the game's solid pass, depth tested
 * and written, before the translucent terrain and the passes (the fork's {@code gfx/boxes.rs}, {@code gfx/boxes/shading.rs},
 * {@code gfx/mod_blocks.wgsl} and {@code gfx/debris.rs} are the reference, read only, in its {@code orrery-engine} branch).
 *
 * <p><b>Owner: package E.</b> The model is {@code client/debris/DebrisRender}: no vertex buffer, everything in texel buffers read by
 * the vertex shader ({@code core/orblocks.vsh}, its {@code ORBOX} and {@code ORPIECE} halves), the game's block atlas and lightmap,
 * the game's fog, drawn from {@code mixin/OrRenderSolidMixin} at the end of {@code LevelRenderer.executeSolid}. What differs:
 * <ul>
 * <li><b>Boxes</b> ({@link OrBoxSet}): an instance a box (four texels), the groups' poses written each frame into a ring buffer (two
 *   texels a group, 16 KB), what each side takes from the other boxes of its group ({@link OrShading}) read by the fragment shader for
 *   every pixel. The texture is tiled once a block across a side inside the sprite's rectangle of the atlas, sampled at the gradient of
 *   the untiled coordinate so the mip level is right at the tiles' edges.</li>
 * <li><b>Rubble</b> ({@link OrPieceSet}, {@link OrFlight}): written to the card once, in one buffer; the vertex shader works each
 *   piece's place, turn and size out from its words and the clock ({@code setDebrisClock}), and draws nothing for one that is not there.</li>
 * <li><b>Lifetimes</b> ({@link OrScene}): the owner is {@code OrClient}, not the strike's picture: what is given is held until
 *   {@link #clear}, and is also let go when the player leaves the world (the game's disconnect).</li>
 * </ul>
 * Each set is made ready by a thread of its own and written to the card in {@code LevelRenderer.render}'s head (outside any pass); the
 * poses and the clock an {@code OrClient.frame} gives at the end of one frame are drawn in the next, as the world warp's data is, so the
 * boxes and the islands they move with stay in step. Under an Iris shader pack the solid pass is the pack's: see {@link #shaderPack}.
 */
public final class OrGpuRender implements OrRender {
	// ---- the pipelines (built in the background by ShaderWarmup like every pass of ours) ----

	private static final BindGroupLayout BOX_LAYOUT = BindGroupLayout.builder()
			.withUniform("OrFaces", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("OrInstances", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("OrPoses", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("OrShading", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("FarDepth", UniformType.COMBINED_IMAGE_SAMPLER)
			.build();
	private static final BindGroupLayout PIECE_LAYOUT = BindGroupLayout.builder()
			.withUniform("OrFaces", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("OrInstances", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("FarDepth", UniformType.COMBINED_IMAGE_SAMPLER)
			.build();

	/** The boxes' pipeline ({@code core/orblocks} with {@code ORBOX}). */
	public static final RenderPipeline BOX_PIPELINE = pipeline("orbox", "ORBOX", BOX_LAYOUT);
	/** The rubble's pipeline ({@code core/orblocks} with {@code ORPIECE}). */
	public static final RenderPipeline PIECE_PIPELINE = pipeline("orpiece", "ORPIECE", PIECE_LAYOUT);

	/**
	 * Asked for ahead of a strike, with the other passes of the Orrery's laser ({@code StrikePasses.wantChosen}, when it is picked on the
	 * wheel): both pipelines built in the background now, so the machine and the rubble are drawn from a strike's first frame and not
	 * after the seconds a build takes (they are otherwise asked for when the first set is held).
	 */
	public static void want(boolean now) {
		if (now) {
			// (at the front of what waits: the wheel has just picked it)
			ShaderWarmup.urgent(PIECE_PIPELINE);
			ShaderWarmup.urgent(BOX_PIPELINE);
		} else {
			ShaderWarmup.want(BOX_PIPELINE);
			ShaderWarmup.want(PIECE_PIPELINE);
		}
	}

	/** Both pipelines are built (or given up on): a strike of the Orrery may begin without waiting for them. */
	public static boolean pipelinesReady() {
		return ShaderWarmup.ready(BOX_PIPELINE) && ShaderWarmup.ready(PIECE_PIPELINE);
	}

	private static RenderPipeline pipeline(String name, String define, BindGroupLayout layout) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(OrbitalMod.id("pipeline/" + name))
				.withVertexShader(OrbitalMod.id("core/orblocks"))
				.withFragmentShader(OrbitalMod.id("core/orblocks"))
				.withShaderDefine(define)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
				.withBindGroupLayout(layout)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				// (the vertex shader leaves out the sides that face away, but for a block with holes: nothing is culled here)
				.withCull(false)
				.withDepthStencilState(DepthStencilState.DEFAULT)
				.withColorTargetState(ColorTargetState.DEFAULT)
				.build();
	}

	/**
	 * Whether the boxes and rubble are drawn in a pass of their own over a shader pack's picture ({@code GameRenderer.render3dHud}'s head,
	 * with the level's depth still there, as the strike passes are) and not in the game's solid pass. With an Iris pack on the solid pass is
	 * the pack's: Iris wraps the game's {@code executeSolid} in its own phases and draws into its own targets, which a pipeline of ours knows
	 * nothing of. Lit by the game's lightmap and not the pack's, then; not tried with a pack (docs/orrery-port/E-render.md).
	 * {@code -Dorbital.orrery.pack=solid} draws in the solid pass under a pack too, for finding out.
	 */
	static boolean shaderPack() {
		if ("solid".equals(System.getProperty("orbital.orrery.pack"))) {
			return false;
		}
		try {
			return dev.orbital.client.StrikeShader.shaderPackActive();
		} catch (Throwable t) {
			return false;
		}
	}

	// ---- every renderer there is (the mixins and the end of the level reach them through these) ----

	private static final List<OrGpuRender> LIVE = new CopyOnWriteArrayList<>();

	/**
	 * For measuring and the tests: set, nothing is drawn (what is given is still held, built and posed): the same frame with and without
	 * the boxes and rubble. {@code -Dorbital.orrery.render=off} sets it from the start.
	 */
	public static volatile boolean off = "off".equals(System.getProperty("orbital.orrery.render"));

	/** For measuring: each kind left undrawn (still held, built and posed), to tell what the boxes cost from what the rubble does. */
	public static volatile boolean noBoxes, noPieces;

	/** Every renderer made (the game has one: {@code OrClient}'s), for the tests and the control channel. */
	public static List<OrGpuRender> renderers() {
		return List.copyOf(LIVE);
	}
	private static boolean registered;
	private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "orbital-orrery-render");
		t.setDaemon(true);
		return t;
	});

	/** At the client's start ({@code OrbitalClient}): the end of the level draws what the solid pass did not, and leaving a world, or being in another, lets everything go. */
	public static void init() {
		if (registered) {
			return;
		}
		registered = true;
		ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> endMain());
		ClientEvents.DISCONNECT.register(mc -> {
			for (OrGpuRender r : LIVE) {
				r.clear();
			}
		});
		// (every client tick, level or not: what was given in a world goes with it even where no disconnect is told and no level is drawn to ask)
		ClientEvents.TICK_END.register(mc -> {
			for (OrGpuRender r : LIVE) {
				r.watchWorld();
			}
		});
	}

	/** Each client tick: what is held and was given in another world is let go now (the card's buffers with it; render thread). */
	private void watchWorld() {
		if (scene.watchWorld()) {
			applyUpdate(scene.poll());
			drawBoxes = drawPieces = false;
		}
	}

	/** At the head of {@code LevelRenderer.render}, outside any pass (OrRenderSolidMixin): this frame's sets and poses on the card. */
	public static void prepare() {
		for (OrGpuRender r : LIVE) {
			r.prepareFrame();
		}
	}

	/** In the game's solid pass, after its entities (OrRenderSolidMixin). */
	public static void drawInSolid(RenderPass pass) {
		for (OrGpuRender r : LIVE) {
			r.drawSolid(pass);
		}
	}

	/** At the end of the level: what the solid pass did not draw, in a pass of our own (that hook missing: another mod's renderer). */
	public static void endMain() {
		if (shaderPack()) {
			return; // (not yet: the pack's picture is laid over this; drawLate)
		}
		for (OrGpuRender r : LIVE) {
			r.drawAfter();
		}
	}

	/** With a shader pack on, at the start of {@code GameRenderer.render3dHud} (StrikeShader.renderLate, before the strike passes): in a pass of our own over the pack's picture. */
	public static void drawLate() {
		if (!shaderPack()) {
			return;
		}
		for (OrGpuRender r : LIVE) {
			r.drawAfter();
		}
	}

	// ---- one renderer ----

	private final OrScene scene;
	private BoxesOnCard boxes;
	private PiecesOnCard pieces;
	private MappableRingBuffer poseRing;
	private boolean failed, drewInSolid;
	private boolean drawBoxes, drawPieces;
	private double boxAx, boxAy, boxAz, pieceAx, pieceAy, pieceAz;
	private float clock;
	private long frames, frameNanos, solidDraws, ownDraws, firstDrawNanos = -1L;

	public OrGpuRender() {
		this(new OrScene(new GameResolver(), BUILDER));
	}

	OrGpuRender(OrScene scene) {
		this.scene = scene;
		LIVE.add(this);
	}

	/** The game's models and atlas, for {@link OrScene}. */
	private static final class GameResolver implements OrScene.Resolver {
		@Override
		public List<OrFaces.Block> resolve(Palette palette, String what) {
			return OrFaces.resolve(palette, what);
		}

		@Override
		public Object[] stamp() {
			return OrFaces.stamp();
		}

		@Override
		public Object world() {
			return Minecraft.getInstance().level;
		}
	}

	/** A set's buffers on the card. */
	private static final class BoxesOnCard implements AutoCloseable {
		final GpuBuffer faces, instances, shading;
		final int count, groups, dropped;

		BoxesOnCard(OrBoxSet s) {
			GpuBuffer f = null, i = null;
			try {
				f = texels("orbital orrery box faces", s.faces);
				i = texels("orbital orrery boxes", s.instances);
				shading = texels("orbital orrery box shading", s.shading);
			} catch (Throwable t) {
				closeCounted(f);
				closeCounted(i);
				throw t;
			}
			faces = f;
			instances = i;
			count = s.count;
			groups = s.groups;
			dropped = s.dropped;
		}

		@Override
		public void close() {
			closeCounted(faces);
			closeCounted(instances);
			closeCounted(shading);
		}
	}

	private static final class PiecesOnCard implements AutoCloseable {
		final GpuBuffer faces, pieces;
		final int count, dropped;
		final float from, to;

		PiecesOnCard(OrPieceSet s) {
			GpuBuffer f = null;
			try {
				f = texels("orbital orrery rubble faces", s.faces);
				pieces = texels("orbital orrery rubble", s.pieces);
			} catch (Throwable t) {
				closeCounted(f);
				throw t;
			}
			faces = f;
			count = s.count;
			dropped = s.dropped;
			from = s.spanFrom;
			to = s.spanTo;
		}

		@Override
		public void close() {
			closeCounted(faces);
			closeCounted(pieces);
		}
	}

	/** The card's buffers every renderer holds now (the sets' texel buffers, counted as they are made and let go; the pose ring's ring is the game's). */
	private static final java.util.concurrent.atomic.AtomicInteger BUFFERS = new java.util.concurrent.atomic.AtomicInteger();

	/** A texel buffer holding {@code data} (position 0 to limit), made once. */
	private static GpuBuffer texels(String name, ByteBuffer data) {
		ByteBuffer d = data.duplicate().order(data.order());
		d.position(0);
		GpuBuffer b = RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, d);
		BUFFERS.incrementAndGet();
		return b;
	}

	private static void closeCounted(GpuBuffer b) {
		if (b != null) {
			b.close();
			BUFFERS.decrementAndGet();
		}
	}

	/** For the tests and the control channel: the texel buffers all the renderers hold on the card (the pose ring, the game's own kind of buffer, not counted). */
	public static int buffersAlive() {
		return BUFFERS.get();
	}

	// ---- OrRender ----

	@Override
	public void setBoxes(Palette palette, float[] boxes) {
		scene.setBoxes(palette, boxes);
	}

	@Override
	public void setBoxPoses(double anchorX, double anchorY, double anchorZ, float[] poses) {
		scene.setBoxPoses(anchorX, anchorY, anchorZ, poses);
	}

	@Override
	public void setDebris(double anchorX, double anchorY, double anchorZ, Palette palette, float[] pieces) {
		scene.setDebris(anchorX, anchorY, anchorZ, palette, pieces);
	}

	@Override
	public void setDebrisClock(float seconds) {
		scene.setDebrisClock(seconds);
	}

	/** Whether its groups' turns carry their size (OrBoxSet.poses). */
	public boolean sized;
	private float debrisGlow;

	/**
	 * Lights of its own on the boxes, for what flies far over the land (core/orblocks.fsh, own_lights). `much`: how much of them, 0 to 1 (at 0 lit as
	 * the world's blocks are). `day` 0 to 1; `key` the way to the moon or the sun, a unit; `fire` a place from the camera and its strength
	 * (`size`: how big what it lights is drawn, a share of its size);
	 * `burst` the strength of a light 12 over the anchor.
	 */
	public record Lights(float much, float day, Vector3f key, float size, Vector4f fire, float burst) {}

	/** Rubble nearer the eye than this many blocks is drawn smaller, down to nothing (0: none is). */
	public float clearOfEye;

	/**
	 * What it draws stands on the land, past the render distance too: there Distant Horizons' land hides what is behind it (`FarCover`), and a
	 * pose's last number is `FarCover.pack`'s, its glow and the haze over it.
	 */
	public boolean overLand;

	/** Null: lit as the world's blocks are. */
	public Lights lights;

	@Override
	public void setDebrisGlow(float glow) {
		debrisGlow = glow;
	}

	@Override
	public void clear() {
		scene.clear();
		// (the card's buffers go now if this is the render thread's call; else with the next frame's prepare, which sees the drops)
		if (RenderSystem.isOnRenderThread()) {
			applyUpdate(scene.poll());
			drawBoxes = drawPieces = false;
		}
	}

	// ---- the frame ----

	private void applyUpdate(OrScene.Update u) {
		if (u.none()) {
			return;
		}
		try {
			if (u.dropBoxes() || u.boxes() != null) {
				if (boxes != null) {
					boxes.close();
					boxes = null;
				}
			}
			if (u.boxes() != null && u.boxes().count > 0) {
				boxes = new BoxesOnCard(u.boxes());
			}
			if (u.dropPieces() || u.pieces() != null) {
				if (pieces != null) {
					pieces.close();
					pieces = null;
				}
			}
			if (u.pieces() != null && u.pieces().count > 0) {
				pieces = new PiecesOnCard(u.pieces());
			}
			if (boxes == null && poseRing != null) {
				poseRing.close();
				poseRing = null;
			}
		} catch (Throwable t) {
			fail("could not be written to the card", t);
		}
	}

	private void prepareFrame() {
		drawBoxes = drawPieces = false;
		drewInSolid = false;
		if (failed) {
			letGo(); // (what was on the card when it gave up: the next frame's, outside any pass)
			return;
		}
		try {
			applyUpdate(scene.poll());
			if (boxes == null && pieces == null) {
				return;
			}
			if (boxes != null) {
				ShaderWarmup.urgent(BOX_PIPELINE);
			}
			if (pieces != null) {
				ShaderWarmup.urgent(PIECE_PIPELINE);
			}
			if (boxes != null && scene.hasPoses()) {
				writePoses();
			}
			clock = scene.clock();
			dev.orbital.client.OrClock.rubble(clock); // (TEST ONLY)
			pieceAx = scene.pieceAnchor()[0];
			pieceAy = scene.pieceAnchor()[1];
			pieceAz = scene.pieceAnchor()[2];
			drawPieces = pieces != null && clock >= pieces.from && clock < pieces.to;
			// (the index buffer made here, outside any pass: it may grow)
			RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(Math.max(OrBoxSet.INDICES, OrPieceSet.INDICES));
		} catch (Throwable t) {
			fail("could not be prepared", t);
		}
	}

	private void writePoses() {
		if (poseRing == null) {
			poseRing = new MappableRingBuffer(() -> "orbital orrery box poses", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER,
					OrBoxSet.GROUPS * OrBoxSet.POSE_TEXELS * 16);
		} else {
			poseRing.rotate();
		}
		boolean any;
		try (GpuBufferSlice.MappedView view = poseRing.currentBuffer().map(false, true)) {
			ByteBuffer b = view.data();
			any = OrBoxSet.poses(scene.poses(), boxes.groups, b, sized);
		}
		boxAx = scene.poseAnchor()[0];
		boxAy = scene.poseAnchor()[1];
		boxAz = scene.poseAnchor()[2];
		drawBoxes = any;
		dev.orbital.client.OrClock.boxes(); // (TEST ONLY: the clock these poses were made at)
	}

	/** In the game's solid pass: unless a shader pack's, where drawLate does it. */
	private void drawSolid(RenderPass pass) {
		if (off || failed || !(drawBoxes || drawPieces) || shaderPack()) {
			return;
		}
		drewInSolid = true;
		solidDraws++;
		draw(pass);
	}

	/** In a pass of our own, if the solid pass did not draw it. */
	private void drawAfter() {
		if (off || failed || !(drawBoxes || drawPieces) || drewInSolid) {
			return;
		}
		try {
			RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Orbital orrery", main.getColorTextureView(),
					Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				draw(pass);
			}
			drewInSolid = true;
			ownDraws++;
		} catch (Throwable t) {
			fail("could not be drawn in a pass of its own", t);
		}
	}

	private void draw(RenderPass pass) {
		try {
			Minecraft mc = Minecraft.getInstance();
			AbstractTexture atlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			CardinalLighting cl = mc.level == null ? CardinalLighting.DEFAULT : mc.level.cardinalLighting();
			long t0 = System.nanoTime();
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			FarCover.Depth far = overLand || clearOfEye > 0 ? FarCover.depth() : null;
			GpuSpans.begin("orrery");
			if (drawBoxes && !noBoxes && boxes != null && ready(BOX_PIPELINE)) {
				GpuBufferSlice transforms = transforms(boxAx - cam.x, boxAy - cam.y, boxAz - cam.z, overLand ? FarCover.hazeColour() + 1f : 0f, 0f, cl, lights, 0f, overLand ? far : null);
				pass.setPipeline(RenderSystem.getCompiledPipeline(BOX_PIPELINE));
				common(pass, atlas, transforms, boxes.faces, boxes.instances, indices, overLand ? far : null);
				pass.setUniform("OrPoses", poseRing.currentBuffer());
				pass.setUniform("OrShading", boxes.shading);
				pass.drawIndexed(OrBoxSet.INDICES, boxes.count, 0, 0, 0);
			}
			if (drawPieces && !noPieces && pieces != null && ready(PIECE_PIPELINE)) {
				GpuBufferSlice transforms = transforms(pieceAx - cam.x, pieceAy - cam.y, pieceAz - cam.z, clock, debrisGlow, cl, null, clearOfEye, far);
				pass.setPipeline(RenderSystem.getCompiledPipeline(PIECE_PIPELINE));
				common(pass, atlas, transforms, pieces.faces, pieces.pieces, indices, far);
				pass.drawIndexed(OrPieceSet.INDICES, pieces.count, 0, 0, 0);
			}
			GpuSpans.end("orrery");
			if (frames == 0) {
				firstDrawNanos = System.nanoTime() - t0;
			}
			frames++;
			frameNanos += System.nanoTime() - t0;
		} catch (Throwable t) {
			fail("could not be drawn", t);
		}
	}

	private void common(RenderPass pass, AbstractTexture atlas, GpuBufferSlice transforms, GpuBuffer faces, GpuBuffer instances,
			RenderSystem.AutoStorageIndexBuffer indices, FarCover.Depth far) {
		Minecraft mc = Minecraft.getInstance();
		pass.setUniform("DynamicTransforms", transforms);
		pass.setUniform("Sampler0", atlas.getTextureView(), RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
				FilterMode.LINEAR, FilterMode.NEAREST, true));
		pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		// (no far land: any picture in its place, never read)
		pass.setUniform("FarDepth", far == null ? mc.gameRenderer.lightmap() : far.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		pass.setUniform("OrFaces", faces);
		pass.setUniform("OrInstances", instances);
		pass.setIndexBuffer(indices.getBuffer(), indices.type());
		pass.setVertexBuffer(0, null);
	}

	/**
	 * The frame's transforms: {@code ModelOffset} the anchor's place from the camera, {@code TextureMat[0]} the clock and the pieces' glow, and
	 * {@code TextureMat[1]} the level's side shades (down, up, north and south, west and east); the rest, and {@code ColorModulator.x}, the {@link Lights}
	 * ({@code ColorModulator.x} less than 0, -1 less it: under a shader pack, whose fog is not the game's).
	 * The rest of {@code ColorModulator} is the far land's depth ({@code FarCover}): its a and b, and from how far off it counts (0: not at all;
	 * less than 0: its depth is a -1..1 one). For boxes the clock's place holds the haze's colour, and 1 (0: none).
	 */
	private static GpuBufferSlice transforms(double ox, double oy, double oz, float clock, float glow, CardinalLighting cl, Lights l, float near, FarCover.Depth far) {
		Matrix4f tex = new Matrix4f().m00(clock).m01(glow).m10(cl.down()).m11(cl.up()).m12(cl.north()).m13(cl.west()).m02(near);
		if (l != null) {
			tex.m02(l.day).m03(l.much).m20(l.key.x).m21(l.key.y).m22(l.key.z).m23(l.size).m30(l.fire.x).m31(l.fire.y).m32(l.fire.z).m33(l.fire.w);
		}
		float burst = l == null ? 1f : l.burst;
		return RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), 
				new Vector4f(shaderPack() ? -1f - burst : burst, far == null ? 1f : far.a(), far == null ? 1f : far.b(), far == null ? 0f : far.wide() ? -FarCover.from() : FarCover.from()),
				new Vector3f((float) ox, (float) oy, (float) oz), tex);
	}

	private boolean ready(RenderPipeline p) {
		if (!ShaderWarmup.ready(p)) {
			return false;
		}
		if (ShaderWarmup.failed(p)) {
			fail("its shader did not compile (the log says why above)", null);
			return false;
		}
		return true;
	}

	/** Everything this renderer holds on the card goes (render thread, outside a pass). */
	private void letGo() {
		if (boxes == null && pieces == null && poseRing == null) {
			return;
		}
		try {
			if (boxes != null) {
				boxes.close();
			}
			if (pieces != null) {
				pieces.close();
			}
			if (poseRing != null) {
				poseRing.close();
			}
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital orrery: letting go of the boxes' and rubble's buffers failed: {}", String.valueOf(t));
		}
		boxes = null;
		pieces = null;
		poseRing = null;
		drawBoxes = drawPieces = false;
	}

	private void fail(String what, Throwable t) {
		if (!failed) {
			failed = true;
			OrbitalMod.LOGGER.error("orbital orrery: the boxes and rubble {}: they are not drawn from now on", what, t);
		}
	}

	/** For the tests and the measuring: how many frames drew and the render thread's time in them (ns). */
	public long framesDrawn() {
		return frames;
	}

	public long drawNanos() {
		return frameNanos;
	}

	/** The render thread's time in this renderer's first draw (ns; -1 before one): what a pipeline the driver had not finished costs there. */
	public long firstDrawNanos() {
		return firstDrawNanos;
	}

	/** How many frames were drawn in the game's solid pass, and how many in a pass of our own (the fallback, or under a shader pack). */
	public long solidDraws() {
		return solidDraws;
	}

	public long ownDraws() {
		return ownDraws;
	}

	/** The clock the rubble was last drawn at (set at the head of each frame from the last {@code setDebrisClock}): for the tests. */
	public float debrisClock() {
		return clock;
	}

	/** Whether it gave up (a failure was logged). */
	public boolean failed() {
		return failed;
	}

	/** What is on the card now: boxes and pieces. */
	public int[] onCard() {
		return new int[] {boxes == null ? 0 : boxes.count, pieces == null ? 0 : pieces.count};
	}

	/** What is held and was left out of it (boxes and pieces that can never be seen: a value that is not a number, a block with nothing to draw...), as built last. */
	public int[] leftOut() {
		return new int[] {boxes == null ? 0 : boxes.dropped, pieces == null ? 0 : pieces.dropped};
	}
}
