package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.OrbitalMod;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

/**
 * The game's block textures for the passes that draw blocks (the Hurricane's and the Tsunami's debris, the Sky Breaks' island, the
 * Convergence's islands, the World Eater's body and what it throws), as the Horizon version's `atlas` capability gives them
 * (`atlas.block-sprites`, the fork's block_sprites.rs): what a block's baked model draws on each side, its faces' sprites, how their
 * textures run across the side, their tints and whether they are cut out or translucent.
 *
 * <p>The fork hands the pass every texture as a layer of an array; here the pass gets the game's own block atlas (binding 8) and a
 * table of the sprites' rectangles in it (binding 10: texel `id` the sprite's u0, v0, u1 - u0, v1 - v0; texel 0 the atlas's mip
 * levels), and the "layer" in a face's word is the sprite's place in that table (tools/build_shader.py, [atlas]). The words that name
 * sprites are written here, on the client, into the strike's table as it arrives (the server has no textures: its plans leave them
 * 0, as the Rust's tests' do without an atlas): each block type's three faces (hurricane.rs's bk_words and face_words, from the block
 * and the tints in the type's own words, as its hu_repack does), a Sky Breaks plant's crossed planes (sb_lift.rs's cross_of), and
 * the Convergence's island sprites (convergence.rs's cv_sprites). When the resources load anew (a resource pack turned on or off),
 * the sprites are numbered again and every strike's words packed again.
 */
public final class BlockAtlas {
	private BlockAtlas() {}

	/** The table's width (texels); its rows hold up to MAX_SPRITES. */
	private static final int RECT_W = 1024;
	/** The face words' layer is 13 bits. */
	private static final int MAX_SPRITES = 1 << 13;

	// the uniforms' names (naga's for the pass's bindings 8 and 10)
	public static final String ATLAS = "_group_0_binding_8_fs";
	public static final String RECTS = "_group_0_binding_10_fs";

	// ---- the game's resources as last seen ----
	private static Object seenModels;
	private static GpuTexture seenAtlasTexture;
	private static List<TextureAtlasSprite> seenSprites;
	private static int version;

	private static final Map<TextureAtlasSprite, Integer> IDS = new IdentityHashMap<>();
	private static final List<TextureAtlasSprite> SPRITES = new ArrayList<>();
	private static boolean rectsDirty = true;
	private static GpuTexture rectTexture;
	private static GpuTextureView rectView;
	/** Each block's sides as last worked out (by its place in the block list), null for one with none. */
	private static final Map<Integer, Side[]> SIDES = new HashMap<>();

	// ---- the block list the tables name blocks by (tsunami_blocks.txt: the Rust's HU_BLOCKS, a block's place its line) ----
	private static final List<String> NAMES = new ArrayList<>();
	private static final List<Integer> CLASSES = new ArrayList<>();
	private static final List<Integer> TINTS = new ArrayList<>();

	static {
		try (BufferedReader r = new BufferedReader(new InputStreamReader(
				BlockAtlas.class.getResourceAsStream("/assets/orbitallaser/data/tsunami_blocks.txt"), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("#") || line.isBlank()) {
					continue;
				}
				String[] t = line.split(" ");
				NAMES.add("minecraft:" + t[0]);
				CLASSES.add(Integer.parseInt(t[1]));
				TINTS.add(Integer.parseInt(t[2]));
			}
		} catch (Exception e) {
			OrbitalMod.LOGGER.error("orbital: the block list could not be read: the passes draw blocks in their average colours", e);
		}
	}

	/** One face of a block's model on a side (the fork's FaceSprite): its sprite's place, how its texture runs, its tint and kind. */
	private record Face(int id, boolean cutout, boolean translucent, float inset, float[] uv, int tint, int fixed) {}

	/** A side's faces in the order drawn (a grass block's side, then its overlay). */
	private record Side(List<Face> faces) {}

	// tint kinds (the fork's TintSource)
	private static final int T_NONE = 0, T_GRASS = 1, T_FOLIAGE = 2, T_WATER = 3, T_FIXED = 4;
	private static Map<Class<?>, Integer> tintKinds;

	/**
	 * Whether the game's resources changed since the sprites were numbered (a resource reload: the block models and the atlas are
	 * made anew); if so they are numbered again and `version` moves on. Cheap: three identity checks.
	 */
	static boolean refresh() {
		Minecraft mc = Minecraft.getInstance();
		TextureAtlas atlas = atlas();
		Object models = mc.getModelManager().getBlockStateModelSet();
		GpuTexture tex = atlas == null ? null : atlas.getTexture();
		List<TextureAtlasSprite> sprites = atlas == null ? null : ((dev.orbital.client.mixin.warp.TextureAtlasAccessor) atlas).orbital$sprites();
		if (models == seenModels && tex == seenAtlasTexture && sprites == seenSprites) {
			return false;
		}
		boolean first = seenModels == null;
		seenModels = models;
		seenAtlasTexture = tex;
		seenSprites = sprites;
		IDS.clear();
		SPRITES.clear();
		SIDES.clear();
		rectsDirty = true;
		version++;
		if (!first) {
			OrbitalMod.LOGGER.info("orbital: the block textures changed (resources reloaded): the strike passes' block sprites packed again");
		}
		return !first;
	}

	static int version() {
		return version;
	}

	private static TextureAtlas atlas() {
		AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		return t instanceof TextureAtlas a ? a : null;
	}

	/** The sprite's place in the table (from 1), given one if it has none; 0 if the table is full. */
	private static int id(TextureAtlasSprite s) {
		Integer i = IDS.get(s);
		if (i != null) {
			return i;
		}
		if (SPRITES.size() + 1 >= MAX_SPRITES) {
			return 0;
		}
		SPRITES.add(s);
		IDS.put(s, SPRITES.size());
		rectsDirty = true;
		return SPRITES.size();
	}

	// ---- binding them to a pass ----

	/** The atlas's view (binding 8), null if the game has no block atlas. */
	static GpuTextureView atlasView() {
		TextureAtlas a = atlas();
		return a == null ? null : a.getTextureView();
	}

	/** The terrain's way of sampling it: nearest, its mip levels (the nearest, blended between two as the game's terrain is). */
	static GpuSampler sampler() {
		return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true);
	}

	/**
	 * The sprites' rectangles (binding 10), uploaded again if sprites were numbered since. Outside any render pass (it writes a
	 * texture).
	 */
	static GpuTextureView rects() {
		if (rectView == null || rectsDirty) {
			rectsDirty = false;
			int rows = Math.max(1, (SPRITES.size() + 1 + RECT_W - 1) / RECT_W);
			if (rectTexture == null || rectTexture.getHeight(0) != rows) {
				if (rectView != null) {
					rectView.close();
					rectTexture.close();
				}
				rectTexture = RenderSystem.getDevice().createTexture("orbital block sprite rects", 1 | 4, GpuFormat.RGBA32_FLOAT, RECT_W, rows, 1, 1);
				GlDiag.texture("the block sprite rects", GpuFormat.RGBA32_FLOAT, RECT_W, rows);
				rectView = RenderSystem.getDevice().createTextureView(rectTexture);
			}
			ByteBuffer buf = org.lwjgl.system.MemoryUtil.memCalloc(RECT_W * rows * 16).order(ByteOrder.nativeOrder());
			try {
				GpuTexture at = seenAtlasTexture;
				buf.putFloat(0, at == null ? 1f : at.getMipLevels());
				buf.putFloat(4, at == null ? 0f : at.getWidth(0));
				buf.putFloat(8, at == null ? 0f : at.getHeight(0));
				buf.putFloat(12, SPRITES.size());
				for (int i = 0; i < SPRITES.size(); i++) {
					TextureAtlasSprite s = SPRITES.get(i);
					int o = (i + 1) * 16;
					buf.putFloat(o, s.getU0());
					buf.putFloat(o + 4, s.getV0());
					buf.putFloat(o + 8, s.getU1() - s.getU0());
					buf.putFloat(o + 12, s.getV1() - s.getV0());
				}
				CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
				enc.writeToTexture(rectTexture, buf, 0, 0, 0, 0, RECT_W, rows);
			} finally {
				org.lwjgl.system.MemoryUtil.memFree(buf);
			}
		}
		return rectView;
	}

	// ---- what a block draws on its sides (the fork's block_sprites.rs) ----

	/** Block `b`'s six sides (down, up, north, south, west, east), worked out once per resources; null for a block the game lacks. */
	private static Side[] sides(int b) {
		if (b < 0 || b >= NAMES.size()) {
			return null;
		}
		if (SIDES.containsKey(b)) {
			return SIDES.get(b);
		}
		Side[] s = null;
		try {
			s = blockSides(NAMES.get(b));
		} catch (Throwable e) {
			OrbitalMod.LOGGER.warn("orbital: {}'s textures could not be read: it is drawn in its average colour", NAMES.get(b), e);
		}
		SIDES.put(b, s);
		return s;
	}

	private static Side[] blockSides(String name) {
		Block block = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(name)).orElse(null);
		if (block == null || block == Blocks.AIR) {
			return null;
		}
		BlockState state = block.defaultBlockState();
		List<List<Face>> sides = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			sides.add(new ArrayList<>());
		}
		TextureAtlas atlas = atlas();
		// (a fluid: its still texture on all six, as the fork's)
		String fluid = name.equals("minecraft:water") || name.equals("minecraft:bubble_column") ? "block/water_still"
				: name.equals("minecraft:lava") ? "block/lava_still" : null;
		if (fluid != null) {
			if (atlas == null) {
				return null;
			}
			TextureAtlasSprite sp = atlas.getSprite(Identifier.withDefaultNamespace(fluid));
			boolean water = fluid.startsWith("block/water");
			for (List<Face> side : sides) {
				side.add(new Face(id(sp), sp.transparency().hasTransparent(), water, 0f, new float[] {0, 0, 1, 0, 0, 1}, water ? T_WATER : T_NONE, 0));
			}
			return wrap(sides);
		}
		BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
		List<BlockStateModelPart> parts = new ArrayList<>();
		// (the state's variant: a fixed one, as the fork takes the first)
		model.collectParts(RandomSource.create(0L), parts);
		Direction[] cull = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};
		for (BlockStateModelPart part : parts) {
			for (Direction d : cull) {
				for (BakedQuad q : part.getQuads(d)) {
					Face f = face(state, q);
					if (f != null) {
						sides.get(q.direction().get3DDataValue()).add(f);
					}
				}
			}
		}
		return wrap(sides);
	}

	private static Side[] wrap(List<List<Face>> sides) {
		Side[] out = new Side[6];
		for (int i = 0; i < 6; i++) {
			out[i] = new Side(sides.get(i));
		}
		return out;
	}

	/** The two axes (x 0, y 1, z 2) a side's points run along: x then z for down and up, x then y for north and south, z then y for west and east. */
	private static int[] sideAxes(Direction d) {
		return switch (d) {
			case DOWN, UP -> new int[] {0, 2};
			case NORTH, SOUTH -> new int[] {0, 1};
			case WEST, EAST -> new int[] {2, 1};
		};
	}

	private static float comp(Vector3fc v, int axis) {
		return axis == 0 ? v.x() : axis == 1 ? v.y() : v.z();
	}

	/** A quad as it lies on its side (block_sprites.rs's `face`); null when it does not lie flat on one. */
	private static Face face(BlockState state, BakedQuad q) {
		Direction side = q.direction();
		int normal = side.getAxis().ordinal(); // (X 0, Y 1, Z 2)
		float plane = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1f : 0f;
		float depth = comp(q.position(0), normal);
		for (int i = 1; i < 4; i++) {
			if (Math.abs(comp(q.position(i), normal) - depth) > 1e-4f) {
				return null;
			}
		}
		TextureAtlasSprite sp = q.materialInfo().sprite();
		float u0 = sp.getU0(), v0 = sp.getV0(), du = sp.getU1() - u0, dv = sp.getV1() - v0;
		if (du == 0f || dv == 0f) {
			return null;
		}
		int[] ax = sideAxes(side);
		float[][] ab = new float[4][2];
		float[][] uv = new float[4][2];
		for (int i = 0; i < 4; i++) {
			ab[i][0] = comp(q.position(i), ax[0]);
			ab[i][1] = comp(q.position(i), ax[1]);
			long p = q.packedUV(i);
			uv[i][0] = (UVPair.unpackU(p) - u0) / du;
			uv[i][1] = (UVPair.unpackV(p) - v0) / dv;
		}
		float[] m = affine(ab, uv);
		if (m == null) {
			return null;
		}
		int tint = T_NONE, fixed = 0;
		int ti = q.materialInfo().tintIndex();
		if (ti >= 0) {
			BlockTintSource src = Minecraft.getInstance().getBlockColors().getTintSource(state, ti);
			if (src != null) {
				tint = tintKind(src);
				if (tint == T_FIXED) {
					fixed = src.color(state) & 0xFFFFFF;
				}
			}
		}
		for (int i = 0; i < 6; i++) {
			m[i] = snap(m[i]);
		}
		return new Face(id(sp), sp.transparency().hasTransparent(), q.materialInfo().layer() == ChunkSectionLayer.TRANSLUCENT,
				snap(Math.abs(depth - plane)), m, tint, fixed);
	}

	private static float snap(float v) {
		float r = Math.round(v * 4096f) / 4096f;
		return r == 0f ? 0f : r;
	}

	/** The affine map from a face's points on its side to its uvs, (u0, v0, du-u, du-v, dv-u, dv-v), from three corners not in a line. */
	private static float[] affine(float[][] ab, float[][] uv) {
		int[][] tri = {{0, 1, 2}, {0, 1, 3}, {0, 2, 3}, {1, 2, 3}};
		for (int[] t : tri) {
			int i = t[0], j = t[1], k = t[2];
			float d1a = ab[j][0] - ab[i][0], d1b = ab[j][1] - ab[i][1];
			float d2a = ab[k][0] - ab[i][0], d2b = ab[k][1] - ab[i][1];
			float det = d1a * d2b - d1b * d2a;
			if (Math.abs(det) < 1e-6f) {
				continue;
			}
			float e1u = uv[j][0] - uv[i][0], e1v = uv[j][1] - uv[i][1];
			float e2u = uv[k][0] - uv[i][0], e2v = uv[k][1] - uv[i][1];
			float duu = (e1u * d2b - e2u * d1b) / det, duv = (e1v * d2b - e2v * d1b) / det;
			float dvu = (e2u * d1a - e1u * d2a) / det, dvv = (e2v * d1a - e1v * d2a) / det;
			float ou = uv[i][0] - ab[i][0] * duu - ab[i][1] * dvu;
			float ov = uv[i][1] - ab[i][0] * duv - ab[i][1] * dvv;
			return new float[] {ou, ov, duu, duv, dvu, dvv};
		}
		return null;
	}

	/** What a tint source is: the biome's grass, foliage (dry foliage too) or water, or a fixed colour (spruce and birch leaves). */
	private static int tintKind(BlockTintSource src) {
		if (tintKinds == null) {
			Map<Class<?>, Integer> m = new HashMap<>();
			for (BlockTintSource s : new BlockTintSource[] {BlockTintSources.grass(), BlockTintSources.grassBlock(), BlockTintSources.doubleTallGrass(), BlockTintSources.sugarCane()}) {
				m.put(s.getClass(), T_GRASS);
			}
			m.put(BlockTintSources.foliage().getClass(), T_FOLIAGE);
			m.put(BlockTintSources.dryFoliage().getClass(), T_FOLIAGE);
			m.put(BlockTintSources.water().getClass(), T_WATER);
			m.put(BlockTintSources.waterParticles().getClass(), T_WATER);
			tintKinds = m;
		}
		return tintKinds.getOrDefault(src.getClass(), T_FIXED);
	}

	// ---- the words the passes read (hurricane.rs's face_words, bk_words' faces; sb_lift.rs's cross_of; convergence.rs's cv_sprites) ----

	private static int c565(int c) {
		return ((c >> 19) & 31) << 11 | ((c >> 10) & 63) << 5 | ((c >> 3) & 31);
	}

	/** A 5-6-5 colour back to 0xRRGGBB (0 stays 0: the default's), as hu_repack reads a type's tints. */
	private static int back(int c) {
		if (c == 0) {
			return 0;
		}
		int r = (c >> 11) & 31, g = (c >> 5) & 63, b = c & 31;
		return (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
	}

	private static int tint565(Face f, int grass, int foliage) {
		int c = switch (f.tint) {
			case T_GRASS -> grass == 0 ? 0x91BD59 : grass;
			case T_FOLIAGE -> foliage == 0 ? 0x77AB2F : foliage;
			case T_WATER -> 0x3F76E4;
			case T_FIXED -> f.fixed;
			default -> -1;
		};
		return c < 0 ? 0xFFFF : c565(c);
	}

	private static int word(Face f, int grass, int foliage) {
		if (f.id <= 0 || f.id >= MAX_SPRITES) {
			return 0;
		}
		return 1 | (f.cutout ? 1 : 0) << 1 | f.id << 2 | (f.translucent ? 1 : 0) << 15 | tint565(f, grass, foliage) << 16;
	}

	/** A side's three words (face_words): its first flat face, the one laid over it, then how the texture runs across the side. */
	private static void faceWords(Side side, int grass, int foliage, int[] w, int at) {
		w[at] = 0;
		w[at + 1] = 0;
		w[at + 2] = 0;
		List<Face> flat = new ArrayList<>();
		for (Face f : side.faces) {
			if (f.inset < 0.01f) {
				flat.add(f);
			}
		}
		if (flat.isEmpty()) {
			return;
		}
		Face f = flat.get(0);
		w[at] = word(f, grass, foliage);
		if (flat.size() > 1) {
			w[at + 1] = word(flat.get(1), grass, foliage);
		}
		int q = 0;
		for (int i = 0; i < 6; i++) {
			q |= (Math.max(-1, Math.min(1, Math.round(f.uv[i]))) + 1) << (2 * i);
		}
		w[at + 2] = q;
	}

	/**
	 * Block type words at `o` (12: bk_words' layout) given their faces: words 2..10 for its top, bottom and sides (the game's up, down
	 * and north), from the block it names (word 1's top half; a Sky Breaks plant's has bit 31 set and is its crossed planes' texture)
	 * and its tints (word 11), as hu_repack packs a type again. False if the block has no textures here (its words stay as they are:
	 * no sprite, its average colour).
	 */
	private static boolean packType(int[] w, int o) {
		int b = (w[o + 1] >>> 16) & 0x7FFF;
		boolean cross = (w[o + 1] >>> 31) != 0;
		int t = w[o + 11];
		int grass = back(t & 0xFFFF), foliage = back(t >>> 16);
		if (cross) {
			int c = crossWord(b, grass, foliage);
			if (c != 0) {
				w[o + 2] = c;
				return true;
			}
			return false;
		}
		Side[] s = sides(b);
		if (s == null) {
			return false;
		}
		int[] order = {1, 0, 2};
		for (int k = 0; k < 3; k++) {
			faceWords(s[order[k]], grass, foliage, w, o + 2 + 3 * k);
		}
		return true;
	}

	/** A plant's crossed planes (cross_of): its particle sprite, cut out, tinted as its block (the list's tint: 1 grass, 2 foliage). */
	private static int crossWord(int b, int grass, int foliage) {
		if (b < 0 || b >= NAMES.size()) {
			return 0;
		}
		Block block = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(NAMES.get(b))).orElse(null);
		if (block == null) {
			return 0;
		}
		TextureAtlasSprite sp = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(block.defaultBlockState()).sprite();
		int id = id(sp);
		if (id <= 0) {
			return 0;
		}
		int tk = TINTS.get(b);
		int tint = tk == 1 ? c565(grass == 0 ? 0x91BD59 : grass) : tk == 2 ? c565(foliage == 0 ? 0x77AB2F : foliage) : 0xFFFF;
		return 1 | 1 << 1 | id << 2 | tint << 16;
	}

	/** The Convergence's island sprites (CV_SPRITES: the top face of each, in order) or null if any is missing. */
	private static final String[] CV_SPRITES = {"minecraft:grass_block", "minecraft:calcite", "minecraft:sand", "minecraft:oak_leaves", "minecraft:diorite"};

	private static int[] cvSprites() {
		int[] out = new int[CV_SPRITES.length];
		for (int i = 0; i < out.length; i++) {
			int b = NAMES.indexOf(CV_SPRITES[i]);
			Side[] s = sides(b);
			if (s == null) {
				return null;
			}
			Face top = null;
			for (Face f : s[1].faces) {
				if (f.inset < 0.01f) {
					top = f;
					break;
				}
			}
			if (top == null || top.id <= 0) {
				return null;
			}
			out[i] = top.id;
		}
		return out;
	}

	// ---- where each laser's table names sprites (its look's Look.Atlas), read from the plans' own constants; package-private
	// compile-time constants here, so BlockAtlasTest reads them without loading this class ----

	// A block type's words in every table below (HuGeo.HU_BKW, TsTable.TSBW, SbLift.LF_KW: BlockAtlasTest holds them to it).
	static final int BKW = dev.orbital.util.BlockTable.BKW;
	// Atlas.HURRICANE: HuGeo.HU_BK + BKW * i, HU_NBK of them; Atlas.TSUNAMI: TsTable.TSB + BKW * i, one a TsTable.KINDS;
	// Atlas.SKYBREAK: the island's SbLift.LF_PAL + BKW * i, LF_NK of them (see pack)
	// Atlas.WORLD_EATER: its body's types at WE_BODY_T + 4, its fx's at WE_FX_T + WEF_BK + 4 (WePath, WeBody, WeFx), how many four words before
	static final int WE_BODY = dev.orbital.worldeater.WePath.WE_BODY_T + 4,
			WE_FX = dev.orbital.worldeater.WePath.WE_FX_T + dev.orbital.worldeater.WeFx.WEF_BK + 4, WE_MAXK = 64;
	// Atlas.CONVERGENCE: CV_SPR: 1.0 once the sprites are in, then their layers
	static final int CV_SPR = dev.orbital.convergence.CvGeo.SPR;

	/** What was last said in the log (once per laser and resources). */
	private static int told = -1, warned = -1;

	// ---- [unloading] the Unloading's falling land: its materials' faces (ul_land.rs's ulf_mats) ----

	/** Each of the Unloading's materials' block's sides as last worked out (by its place in UlLand.TEX), null for one with none. */
	private static final Map<Integer, Side[]> UL_SIDES = new HashMap<>();
	private static int ulVersion = -1;

	/**
	 * A material's face as the Unloading's pass reads it (ulf_mats' `face`): the side's first flat face, 1, cut out << 1, its sprite
	 * << 2; 0 (its middling colour) where the game has none, or it is translucent or animated.
	 */
	private static int ulFace(Side side) {
		for (Face f : side.faces) {
			if (f.inset < 0.01f) {
				if (f.id <= 0 || f.id >= MAX_SPRITES || f.translucent || SPRITES.get(f.id - 1).contents().isAnimated()) {
					return 0;
				}
				return 1 | (f.cutout ? 1 : 0) << 1 | f.id << 2;
			}
		}
		return 0;
	}

	/**
	 * The Unloading's materials (UlLand.ULF_MAT, four words each: two of colours, then the top's and the side's texture), where
	 * [lo, hi) touches them and they are all in: each material's stand-in block's top (the game's up) and side (north).
	 */
	private static void unloading(int[] w, int lo, int hi, int[] ch) {
		int base = dev.orbital.unloading.UlLand.ULF_MAT;
		String[] tex = dev.orbital.unloading.UlLand.TEX;
		int end = base + 4 * tex.length;
		if (hi <= base || lo >= end || w.length < end) {
			return;
		}
		if (ulVersion != version) {
			ulVersion = version;
			UL_SIDES.clear();
		}
		for (int m = 0; m < tex.length; m++) {
			int top = 0, side = 0;
			if (!tex[m].isEmpty()) {
				if (!UL_SIDES.containsKey(m)) {
					Side[] s = null;
					try {
						s = blockSides("minecraft:" + tex[m]);
					} catch (Throwable e) {
						OrbitalMod.LOGGER.warn("orbital: {}'s textures could not be read: the Unloading draws it in its middling colour", tex[m], e);
					}
					UL_SIDES.put(m, s);
				}
				Side[] s = UL_SIDES.get(m);
				if (s != null) {
					top = ulFace(s[1]);
					side = ulFace(s[2]);
				}
			}
			w[base + 4 * m + 2] = top;
			w[base + 4 * m + 3] = side;
		}
		ch[0] = Math.min(ch[0], base);
		ch[1] = Math.max(ch[1], end);
	}

	/** `-Dorbital.atlas=off`: the words left as the server sends them (no sprite), so the passes draw every block in its average colour, as before the atlas (for comparing). */
	private static final boolean OFF = "off".equals(System.getProperty("orbital.atlas"));

	/** Where laser `laser`'s table names block sprites (its look's), NONE for a laser whose pass draws no block textures. */
	static Look.Atlas atlasOf(int laser) {
		Look l = Looks.of(laser);
		return l == null ? Look.Atlas.NONE : l.atlas();
	}

	/** Whether laser `laser`'s pass draws block textures (its table's words are packed here). */
	static boolean uses(int laser) {
		return atlasOf(laser) != Look.Atlas.NONE;
	}

	/**
	 * Fills the sprite words in laser `laser`'s table `w` where words [lo, hi) just arrived (or all of them: 0, w.length). Returns
	 * the range of words it changed ({lo, hi}; lo >= hi for none).
	 */
	static int[] pack(int laser, int[] w, int lo, int hi) {
		int[] ch = {Integer.MAX_VALUE, 0};
		Look.Atlas atlas = atlasOf(laser);
		if (w == null || atlas == Look.Atlas.NONE || (NAMES.isEmpty() && atlas != Look.Atlas.UNLOADING) || OFF) {
			return ch;
		}
		try {
			// (the sprites numbered for the resources as they are now: StrikeShader packs every strike again when they change)
			refresh();
			switch (atlas) {
				case HURRICANE -> types(w, lo, hi, dev.orbital.hurricane.HuGeo.HU_BK, dev.orbital.hurricane.HuGeo.HU_NBK, ch);
				case TSUNAMI -> types(w, lo, hi, dev.orbital.tsunami.TsTable.TSB, dev.orbital.tsunami.TsTable.KINDS.length, ch);
				case SKYBREAK -> types(w, lo, hi, dev.orbital.skybreak.SbLift.LF_PAL, dev.orbital.skybreak.SbLift.LF_NK, ch);
				case WORLD_EATER -> {
					types(w, lo, hi, WE_BODY, Math.min(WE_MAXK, WE_BODY - 4 < w.length ? w[WE_BODY - 4] : 0), ch);
					types(w, lo, hi, WE_FX, Math.min(WE_MAXK, WE_FX - 4 < w.length ? w[WE_FX - 4] : 0), ch);
				}
				case CONVERGENCE -> {
					if (lo < CV_SPR + 1 + CV_SPRITES.length && hi > CV_SPR && w.length >= CV_SPR + 1 + CV_SPRITES.length) {
						int[] l = cvSprites();
						if (l != null) {
							System.arraycopy(l, 0, w, CV_SPR + 1, l.length);
							w[CV_SPR] = Float.floatToRawIntBits(1.0f);
							ch[0] = CV_SPR;
							ch[1] = CV_SPR + 1 + l.length;
						} else if (warned != version) {
							warned = version;
							OrbitalMod.LOGGER.warn("orbital: the Convergence's island textures are not all in the block atlas: its islands are drawn as look-alikes");
						}
					}
				}
				case UNLOADING -> unloading(w, lo, hi, ch);
				case NONE -> {}
			}
		} catch (Throwable e) {
			OrbitalMod.LOGGER.error("orbital: the block textures could not be packed for laser {}: its blocks are drawn in their average colours", laser, e);
		}
		if (ch[0] < ch[1] && told != (version << 8 | laser)) {
			told = version << 8 | laser;
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: block textures packed for laser {} ({} sprites in the table)", laser, SPRITES.size());
		}
		return ch;
	}

	/**
	 * The block types from `base` (up to `n`, BKW words each) that [lo, hi) touches, are whole in the table and are there (not all
	 * zero), packed. (A type the server's packets split is packed again when its second part comes, which also overwrites the faces.)
	 */
	private static void types(int[] w, int lo, int hi, int base, int n, int[] ch) {
		int i0 = Math.max(0, (lo - base) / BKW);
		for (int i = i0; i < n; i++) {
			int o = base + BKW * i;
			if (o >= hi || o + BKW > w.length) {
				break;
			}
			if (o + BKW <= lo) {
				continue;
			}
			if (w[o] == 0 && w[o + 1] == 0) {
				continue;
			}
			if (packType(w, o)) {
				ch[0] = Math.min(ch[0], o);
				ch[1] = Math.max(ch[1], o + BKW);
			}
		}
	}
}
