package dev.orbital.client.debris;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The instanced debris' draw: every throw DebrisClient flies, in one instanced draw (as Create's Flywheel draws its instances).
 * Nothing is built per block on the CPU: a texel buffer holds each block model once (DebrisModels), another one each throw's two
 * positions (last tick and this, from an origin near the camera), model, tint and light (7 slots), and the vertex shader
 * (`core/debris.vsh`) puts each quad of each instance together from them, between the two positions by the frame's partial tick.
 * Textures are the game's block atlas, lit through the game's lightmap and shaded by side, fogged, cut out where the block is (the
 * moving block's look: MovingBlockFeatureRenderer).
 *
 * <p>Drawn inside the game's solid pass, after its entities (`mixin/DebrisSolidMixin`, LevelRenderer.executeSolid), the buffers
 * written before the level's render starts (`prepare`, LevelRenderer.render's head: nothing may be written inside a pass). Should
 * that hook be missing (another mod's renderer), it is drawn after the level in a pass of its own (`endMain`).
 */
public final class DebrisRender {
	private DebrisRender() {}

	private static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
			.withUniform("DebrisModels", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.withUniform("DebrisInstances", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
			.build();

	public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(OrbitalMod.id("pipeline/debris"))
			.withVertexShader(OrbitalMod.id("core/debris"))
			.withFragmentShader(OrbitalMod.id("core/debris"))
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
			.withBindGroupLayout(LAYOUT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.withColorTargetState(com.mojang.renderpearl.api.pipeline.ColorTargetState.DEFAULT)
			.build();

	/** Texels an instance takes (prev position and model; position and tint; lights). */
	private static final int INST_TEXELS = 3;

	private static MappableRingBuffer instances;
	private static int capacity;
	private static GpuBuffer models;
	private static int modelsVersion = -1;
	private static int uploadedVersion = -1;
	private static int drawCount;
	private static double ox, oy, oz;
	private static boolean wanted, failed, drewInSolid;
	private static long frames, frameNanos;

	/** Before the level is drawn (outside any pass): this tick's throws and any new models into their buffers. */
	public static void prepare() {
		drewInSolid = false;
		if (failed || DebrisClient.LIVE.isEmpty()) {
			drawCount = 0;
			return;
		}
		try {
			if (!wanted) {
				wanted = true;
				ShaderWarmup.urgent(PIPELINE); // (built in the background like every pass of ours: never compiled on the frame)
			}
			if (DebrisModels.stale()) {
				for (DebrisClient.Inst i : DebrisClient.LIVE) {
					i.model = DebrisModels.of(i.state, i.seed);
				}
			}
			if (modelsVersion != DebrisModels.version || models == null) {
				uploadModels();
			}
			if (uploadedVersion != DebrisClient.version || instances == null) {
				uploadInstances();
			}
			RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(6 * DebrisModels.MAX_QUADS);
		} catch (Throwable t) {
			fail("could not be prepared", t);
		}
	}

	private static void uploadModels() {
		int n = Math.max(1, DebrisModels.count());
		ByteBuffer buf = org.lwjgl.system.MemoryUtil.memAlloc(n * DebrisModels.MODEL_TEXELS * 16).order(ByteOrder.nativeOrder());
		try {
			DebrisModels.write(buf);
			while (buf.hasRemaining()) {
				buf.put((byte) 0);
			}
			buf.flip();
			if (models != null) {
				models.close();
			}
			models = RenderSystem.getDevice().createBuffer(() -> "orbital debris models", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, buf);
			modelsVersion = DebrisModels.version;
		} finally {
			org.lwjgl.system.MemoryUtil.memFree(buf);
		}
	}

	private static void uploadInstances() {
		int n = DebrisClient.LIVE.size();
		if (instances == null || capacity < n) {
			if (instances != null) {
				instances.close();
			}
			capacity = Math.max(1024, Integer.highestOneBit(Math.max(n, 1)) * 2);
			instances = new MappableRingBuffer(() -> "orbital debris instances", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER,
					capacity * INST_TEXELS * 16);
		} else {
			instances.rotate();
		}
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		ox = Math.floor(cam.x);
		oy = Math.floor(cam.y);
		oz = Math.floor(cam.z);
		int k = 0;
		try (GpuBufferSlice.MappedView view = instances.currentBuffer().map(false, true)) {
			ByteBuffer b = view.data();
			for (DebrisClient.Inst i : DebrisClient.LIVE) {
				if (i.hidden) {
					continue;
				}
				// (the block's model from its corner: a falling block is drawn from (x - 0.5, y, z - 0.5), FallingBlockRenderer)
				b.putFloat((float) (i.px - 0.5 - ox)).putFloat((float) (i.py - oy)).putFloat((float) (i.pz - 0.5 - oz)).putInt(i.model);
				b.putFloat((float) (i.x - 0.5 - ox)).putFloat((float) (i.y - oy)).putFloat((float) (i.z - 0.5 - oz)).putInt(i.tint);
				b.putInt(i.light0).putInt(i.light1).putInt(0).putInt(0);
				k++;
			}
		}
		drawCount = k;
		uploadedVersion = DebrisClient.version;
	}

	/** In the game's solid pass, after its entities (the pass's default uniforms bound). */
	public static void drawInSolid(RenderPass pass) {
		if (drawCount == 0 || failed) {
			return;
		}
		if (dev.orbital.client.StrikeShader.shaderPackActive()) {
			return; // (the solid pass is the pack's, whose targets this pipeline knows nothing of: drawLate)
		}
		drewInSolid = true;
		draw(pass);
	}

	/** After the level (LevelRenderEvents.END_MAIN): the throws drawn in a pass of their own if the solid pass's hook never ran. */
	public static void endMain() {
		if (drawCount == 0 || failed || drewInSolid || dev.orbital.client.StrikeShader.shaderPackActive()) {
			return;
		}
		ownPass();
	}

	/**
	 * With an Iris shader pack on: over the pack's finished picture, against the level's depth (StrikeShader.renderLate, before the strike
	 * passes), lit by the game's lightmap and not by the pack.
	 */
	public static void drawLate() {
		if (drawCount == 0 || failed) {
			return;
		}
		ownPass();
	}

	private static void ownPass() {
		try {
			RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Orbital debris", main.getColorTextureView(),
					Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				draw(pass);
			}
		} catch (Throwable t) {
			fail("could not be drawn after the level", t);
		}
	}

	private static void draw(RenderPass pass) {
		try {
			if (!ShaderWarmup.ready(PIPELINE)) {
				return;
			}
			if (ShaderWarmup.failed(PIPELINE)) {
				fail("its shader did not compile (the log says why above)", null);
				return;
			}
			long t0 = System.nanoTime();
			Minecraft mc = Minecraft.getInstance();
			AbstractTexture atlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			// (the instances are from the origin they were written with; the partial tick rides in the texture matrix, unused otherwise)
			GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), new Vector4f(1f, 1f, 1f, 1f),
					new Vector3f((float) (ox - cam.x), (float) (oy - cam.y), (float) (oz - cam.z)), new Matrix4f().m00(partial));
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
			pass.setUniform("DynamicTransforms", transforms);
			pass.setUniform("Sampler0", atlas.getTextureView(), RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
					FilterMode.LINEAR, FilterMode.NEAREST, true));
			pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.setUniform("DebrisModels", models);
			pass.setUniform("DebrisInstances", instances.currentBuffer());
			pass.setIndexBuffer(indices.getBuffer(), indices.type());
			pass.setVertexBuffer(0, null);
			pass.drawIndexed(6 * DebrisModels.MAX_QUADS, drawCount, 0, 0, 0);
			frames++;
			frameNanos += System.nanoTime() - t0;
		} catch (Throwable t) {
			fail("could not be drawn", t);
		}
	}

	private static void fail(String what, Throwable t) {
		if (!failed) {
			failed = true;
			OrbitalMod.LOGGER.error("orbital debris: the instanced debris {}: it is not drawn from now on (the throws still land)", what, t);
		}
	}
}
