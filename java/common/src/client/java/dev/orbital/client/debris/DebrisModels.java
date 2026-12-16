package dev.orbital.client.debris;

import dev.orbital.OrbitalMod;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

/**
 * The block models the instanced debris draws, as the moving block renderer gets them (MovingBlockFeatureRenderer): the state's
 * model, its variant picked by the seed of where the block was first seen (a falling block's start position), every quad of every
 * part with nothing culled (a falling block's neighbours are air). Each model is a run of texels in one texel buffer (RGBA32_UINT):
 * a header (its quad count), then six texels a quad: its four corners (x, y, z, u as float bits), its four v's, and its flags (tinted,
 * cut out, which light it takes) with its side's shade (CardinalLighting, as BlockModelLighter's flat path gives it).
 */
final class DebrisModels {
	private DebrisModels() {}

	/** Quads a model may have (a cube 6, a grass block 12); more are left out (logged once). */
	static final int MAX_QUADS = 32;
	static final int MODEL_TEXELS = 1 + MAX_QUADS * 6;
	/** Light slots: the six sides (Direction order) and the block's own place (a quad inside the block). */
	static final int SLOT_SELF = 6;

	private static final Map<BlockState, List<Object[]>> BY_STATE = new IdentityHashMap<>();
	private static final List<int[]> MODELS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.createThreadLocalInstance(0L);
	private static final List<BlockStateModelPart> PARTS = new ArrayList<>();
	private static Object seenModels;
	private static CardinalLighting seenLighting;
	private static boolean warned;
	/** Moves on whenever the models' texels change (DebrisRender uploads them again). */
	static int version;

	/** Whether the game's models (a resource reload) or the level's side shading changed since the models were made: then all are made anew. */
	static boolean stale() {
		Minecraft mc = Minecraft.getInstance();
		Object models = mc.getModelManager().getBlockStateModelSet();
		CardinalLighting l = mc.level == null ? CardinalLighting.DEFAULT : mc.level.cardinalLighting();
		if (models != seenModels || l != seenLighting) {
			seenModels = models;
			seenLighting = l;
			BY_STATE.clear();
			MODELS.clear();
			version++;
			return true;
		}
		return false;
	}

	/** The model a falling block of `state` first seen at `seedPos` draws with. */
	static int of(BlockState state, BlockPos seedPos) {
		Minecraft mc = Minecraft.getInstance();
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
		RANDOM.setSeed(state.getSeed(seedPos));
		PARTS.clear();
		model.collectParts(RANDOM, PARTS);
		List<Object[]> known = BY_STATE.computeIfAbsent(state, s -> new ArrayList<>(1));
		for (Object[] k : known) {
			if (k[0].equals(PARTS)) {
				return (int) k[1];
			}
		}
		int index = MODELS.size();
		MODELS.add(build(state, PARTS));
		known.add(new Object[] {new ArrayList<>(PARTS), index});
		version++;
		return index;
	}

	static int count() {
		return MODELS.size();
	}

	/** Every model's texels into `buf` (MODEL_TEXELS each, in order). */
	static void write(ByteBuffer buf) {
		for (int[] m : MODELS) {
			for (int w : m) {
				buf.putInt(w);
			}
		}
	}

	private static int[] build(BlockState state, List<BlockStateModelPart> parts) {
		Minecraft mc = Minecraft.getInstance();
		boolean opaque = ModelBlockRenderer.forceOpaque(mc.options.cutoutLeaves().get(), state);
		CardinalLighting light = seenLighting == null ? CardinalLighting.DEFAULT : seenLighting;
		int[] w = new int[MODEL_TEXELS * 4];
		int n = 0;
		for (BlockStateModelPart part : parts) {
			for (int d = 0; d <= 6; d++) {
				Direction dir = d < 6 ? Direction.from3DDataValue(d) : null;
				for (BakedQuad q : part.getQuads(dir)) {
					if (n >= MAX_QUADS) {
						if (!warned) {
							warned = true;
							OrbitalMod.LOGGER.warn("orbital debris: {}'s model has more than {} quads: the rest are left out", state, MAX_QUADS);
						}
						break;
					}
					int o = (1 + n * 6) * 4;
					for (int i = 0; i < 4; i++) {
						Vector3fc p = q.position(i);
						long uv = q.packedUV(i);
						w[o + i * 4] = Float.floatToRawIntBits(p.x());
						w[o + i * 4 + 1] = Float.floatToRawIntBits(p.y());
						w[o + i * 4 + 2] = Float.floatToRawIntBits(p.z());
						w[o + i * 4 + 3] = Float.floatToRawIntBits(UVPair.unpackU(uv));
						w[o + 16 + i] = Float.floatToRawIntBits(UVPair.unpackV(uv));
					}
					BakedQuad.MaterialInfo mi = q.materialInfo();
					boolean tinted = mi.tintIndex() >= 0;
					boolean cutout = !opaque && mi.layer() != ChunkSectionLayer.SOLID;
					int slot = cubic(q) ? q.direction().get3DDataValue() : SLOT_SELF;
					Direction shadeDir = mi.shadeDirectionOverride() != null ? mi.shadeDirectionOverride() : q.direction();
					w[o + 20] = (tinted ? 1 : 0) | (cutout ? 2 : 0) | slot << 4;
					w[o + 21] = Float.floatToRawIntBits(light.byFace(shadeDir));
					n++;
				}
			}
		}
		w[0] = n;
		return w;
	}

	/** Whether a quad lies on its side of the block (its light then comes from the block beside that side; BlockModelLighter's `faceCubic`). */
	private static boolean cubic(BakedQuad q) {
		Direction d = q.direction();
		float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1f : 0f;
		for (int i = 0; i < 4; i++) {
			Vector3fc p = q.position(i);
			float c = switch (d.getAxis()) {
				case X -> p.x();
				case Y -> p.y();
				case Z -> p.z();
			};
			if (Math.abs(c - plane) > 1.0e-4f) {
				return false;
			}
		}
		return true;
	}
}
