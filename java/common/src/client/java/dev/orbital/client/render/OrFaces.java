package dev.orbital.client.render;

import dev.orbital.OrbitalMod;
import dev.orbital.orrery.OrRender;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

/**
 * What the Orrery's palettes' blocks look like, for the box and rubble shaders (package E; the fork's gfx/debris.rs
 * {@code palette_blocks}, {@code faces} and {@code holes}, with block_sprites.rs under them): for each block name as a command writes it,
 * what the block's baked model draws on each of its six sides (down, up, north, south, west, east), the sprite's place in the block atlas,
 * how its texture runs across the side, its tint, and whether it is cut out or translucent; whether it has holes, is solid to look at,
 * and what light it gives. The shader tiles that texture once a block across a side ({@code core/orblocks.fsh}).
 *
 * <p>The fork gives its shaders a texture array of sprites; here they get the game's own block atlas, so each face carries its
 * sprite's rectangle in it ({@code u0, v0, width, height}, atlas coordinates) and samples inside it. The game's block atlas is also
 * the one the terrain uses, so animated textures (water) move as they do in the world.
 *
 * <p>Leaves and other cut-out blocks are cut out always (the fork's), whatever the game's Fast graphics does to its own leaves. A
 * translucent block (water, stained glass) is drawn solid. Resolving needs the game's models, so it is the render thread's, and again
 * whenever the game's resources change ({@link #stamp}).
 */
public final class OrFaces {
	private OrFaces() {}

	/** The colours of the plains' biome (what the fork gives a tinted face with no tint of the mod's: Horizon's {@code Plains}). */
	public static final int PLAINS_GRASS = 0x91BD59, PLAINS_FOLIAGE = 0x77AB2F, PLAINS_DRY_FOLIAGE = 0xA37546, PLAINS_WATER = 0x3F76E4;

	/** Tint kinds of a face (the fork's {@code TintSource}). */
	public static final int T_NONE = 0, T_GRASS = 1, T_FOLIAGE = 2, T_DRY_FOLIAGE = 3, T_WATER = 4, T_FIXED = 5;

	/** A sprite's rectangle in the block atlas (atlas coordinates, 0 to 1) and whether it has clear pixels. */
	public record Sprite(float u0, float v0, float du, float dv, boolean cutout) {}

	/**
	 * One face of a block's model as it lies on a side: its sprite, where it is on the side ({@code rect}: from, to along the side's two
	 * axes, in blocks), how far in from the side's plane ({@code inset}), the map from the side's points to the sprite's ({@code uv}:
	 * origin u, v then the u and v of a step along the first axis, then along the second), its tint (kind and, for a fixed one, the colour)
	 * and whether it is translucent.
	 */
	public record Drawn(Sprite sprite, float[] rect, float inset, float[] uv, int tintKind, int fixed, boolean translucent) {}

	/** What a block draws: on each side the faces in the order drawn, and the sprite of its particle (where a side draws nothing flat). */
	public record Sprites(List<List<Drawn>> sides, Sprite particle, int particleTintKind, int particleFixed) {}

	/** A face of the palette block as the shader reads it (three texels of four words, {@link #TEXELS}). */
	public record Face(float[] map, float originU, float originV, float[] rect, int tint, boolean translucent) {}

	/**
	 * A palette block: twelve faces, each side's face and the one laid over it (a grass block's side) in the sides' order, {@code null}
	 * where there is none; whether it has holes (a cut-out texture on a side), and the light it gives, 0 to 15.
	 */
	public record Block(Face[] faces, boolean holes, int light) {
		/** Solid to look at: no holes and no side seen through. */
		public boolean solid() {
			if (holes) {
				return false;
			}
			for (Face f : faces) {
				if (f != null && f.translucent()) {
					return false;
				}
			}
			return true;
		}
	}

	/** Texels a face takes in the faces' texel buffer: map; origin, tint, flags; rectangle. */
	public static final int TEXELS = 3;
	/** Texels a block takes: twelve faces. */
	public static final int BLOCK_TEXELS = 12 * TEXELS;
	/** A face's flags word. */
	public static final int FLAG_TRANSLUCENT = 1, FLAG_NONE = 2;

	// ---- the pure part: faces from what the model draws ----

	/** Whether a block's name is one of the airs: their models have a particle picture, but there is nothing to draw. */
	public static boolean air(String name) {
		String n = name.trim();
		int b = n.indexOf('[');
		if (b >= 0) {
			n = n.substring(0, b);
		}
		if (n.startsWith("minecraft:")) {
			n = n.substring("minecraft:".length());
		}
		return n.equals("air") || n.equals("cave_air") || n.equals("void_air");
	}

	/**
	 * A block's faces for a box or a cube of it: on each side what its model draws there first, with what lies over that, or its
	 * particle sprite where it draws nothing flat (a flower, a chest), coloured as the block is. {@code tint} is the mod's own for the
	 * block (0xRRGGBB, 0: none); it goes where the block has a tint source, in place of the plains' colour or the block's own fixed one.
	 * Null for a block with neither faces nor a particle.
	 */
	public static Face[] faces(Sprites block, int tint) {
		Face[] out = new Face[12];
		for (int side = 0; side < 6; side++) {
			List<Drawn> drawn = block.sides().get(side);
			if (!drawn.isEmpty()) {
				Drawn first = drawn.get(0);
				out[2 * side] = face(first, colour(first.tintKind(), first.fixed(), tint), first.translucent());
				if (drawn.size() > 1) {
					Drawn over = drawn.get(1);
					if (java.util.Arrays.equals(over.rect(), first.rect()) && over.inset() == first.inset()) {
						out[2 * side + 1] = face(over, colour(over.tintKind(), over.fixed(), tint), over.translucent());
					}
				}
			} else {
				if (block.particle() == null) {
					return null;
				}
				// the particle picture the way up it is: v runs down a side's y, and with z on the top and bottom
				float[] map = side < 2 ? new float[] {1f, 0f, 0f, 1f} : new float[] {1f, 0f, 0f, -1f};
				float ov = side < 2 ? 0f : 1f;
				Sprite s = block.particle();
				out[2 * side] = new Face(map, 0f, ov, new float[] {s.u0(), s.v0(), s.du(), s.dv()}, colour(block.particleTintKind(), block.particleFixed(), tint), false);
			}
		}
		return out;
	}

	private static Face face(Drawn d, int colour, boolean translucent) {
		Sprite s = d.sprite();
		return new Face(new float[] {d.uv()[2], d.uv()[3], d.uv()[4], d.uv()[5]}, d.uv()[0], d.uv()[1],
				new float[] {s.u0(), s.v0(), s.du(), s.dv()}, colour, translucent);
	}

	private static int colour(int kind, int fixed, int tint) {
		if (kind == T_NONE) {
			return 0xFFFFFF;
		}
		if (tint != 0) {
			return tint;
		}
		return switch (kind) {
			case T_GRASS -> PLAINS_GRASS;
			case T_FOLIAGE -> PLAINS_FOLIAGE;
			case T_DRY_FOLIAGE -> PLAINS_DRY_FOLIAGE;
			case T_WATER -> PLAINS_WATER;
			default -> fixed;
		};
	}

	/** Whether what {@link #faces} takes for any side has clear pixels (a translucent face is drawn solid: not counted). */
	public static boolean holes(Sprites block) {
		for (List<Drawn> side : block.sides()) {
			if (!side.isEmpty()) {
				Drawn first = side.get(0);
				if (first.sprite().cutout() && !first.translucent()) {
					return true;
				}
			} else if (block.particle() != null && block.particle().cutout()) {
				return true;
			}
		}
		return false;
	}

	/** Writes a block's twelve faces as {@link #BLOCK_TEXELS} texels of four words: map; origin, tint, flags; rectangle. A block that is not there writes twelve faces that are none. */
	public static void put(Block b, ByteBuffer out) {
		for (int i = 0; i < 12; i++) {
			Face f = b == null ? null : b.faces()[i];
			if (f == null) {
				for (int k = 0; k < 12; k++) {
					out.putInt(k == 7 ? FLAG_NONE : 0);
				}
				continue;
			}
			for (float m : f.map()) {
				out.putFloat(m);
			}
			out.putFloat(f.originU()).putFloat(f.originV()).putInt(f.tint()).putInt(f.translucent() ? FLAG_TRANSLUCENT : 0);
			for (float r : f.rect()) {
				out.putFloat(r);
			}
		}
	}

	// ---- the game's models ----

	private static Map<Class<?>, Integer> tintKinds;

	/**
	 * What the game's resources are, for telling that they changed (a resource pack on or off, a reload: the models and the atlas are
	 * made anew and every face resolved before is out of date).
	 */
	public static Object[] stamp() {
		Minecraft mc = Minecraft.getInstance();
		AbstractTexture t = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		return new Object[] {mc.getModelManager().getBlockStateModelSet(), t instanceof TextureAtlas a ? a.getTexture() : null, t};
	}

	/**
	 * The palette's blocks with the game's models and textures (render thread). A null entry for a block the game does not know or that
	 * draws nothing (air); those are logged once for this palette, as {@code what} gave them.
	 */
	public static List<Block> resolve(OrRender.Palette palette, String what) {
		List<Block> out = new ArrayList<>(palette.blocks().size());
		List<String> unknown = new ArrayList<>();
		for (int i = 0; i < palette.blocks().size(); i++) {
			String name = palette.blocks().get(i);
			Block b = null;
			String why = "nothing to draw";
			try {
				b = block(name, palette.tints()[i]);
			} catch (RuntimeException | com.mojang.brigadier.exceptions.CommandSyntaxException e) {
				why = e.toString();
			}
			if (b == null) {
				unknown.add(name + " (" + why + ")");
			}
			out.add(b);
		}
		if (!unknown.isEmpty()) {
			OrbitalMod.LOGGER.warn("orbital orrery: the {}'s palette has blocks with nothing to draw, left out: {}", what, String.join(", ", unknown));
		}
		return out;
	}

	private static Block block(String name, int tint) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		if (air(name)) {
			return null;
		}
		BlockState state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, name.trim(), false).blockState();
		if (state.isAir()) {
			return null;
		}
		Sprites sprites = sprites(state);
		if (sprites == null) {
			return null;
		}
		Face[] faces = faces(sprites, tint);
		if (faces == null) {
			return null;
		}
		return new Block(faces, holes(sprites), Math.min(15, Math.max(0, state.getLightEmission())));
	}

	/** What a state's model draws (block_sprites.rs's {@code Lookup::state}); null if there is no atlas yet. */
	static Sprites sprites(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		AbstractTexture t = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		if (!(t instanceof TextureAtlas atlas)) {
			return null;
		}
		List<List<Drawn>> sides = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			sides.add(new ArrayList<>());
		}
		// (a fluid: its still texture on all six sides, as the fork's)
		String fluid = state.getBlock() == Blocks.WATER || state.getBlock() == Blocks.BUBBLE_COLUMN ? "block/water_still"
				: state.getBlock() == Blocks.LAVA ? "block/lava_still" : null;
		if (fluid != null) {
			TextureAtlasSprite sp = atlas.getSprite(Identifier.withDefaultNamespace(fluid));
			boolean water = !fluid.startsWith("block/lava");
			Sprite s = sprite(sp);
			for (List<Drawn> side : sides) {
				side.add(new Drawn(s, new float[] {0f, 0f, 1f, 1f}, 0f, new float[] {0f, 0f, 1f, 0f, 0f, 1f}, water ? T_WATER : T_NONE, 0, water));
			}
			return new Sprites(sides, s, water ? T_WATER : T_NONE, 0);
		}
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
		List<BlockStateModelPart> parts = new ArrayList<>();
		// (the state's variant: a fixed one, as the fork takes the first)
		model.collectParts(RandomSource.create(0L), parts);
		Direction[] cull = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};
		for (BlockStateModelPart part : parts) {
			for (Direction d : cull) {
				for (BakedQuad q : part.getQuads(d)) {
					Drawn f = drawn(state, q);
					if (f != null) {
						sides.get(q.direction().get3DDataValue()).add(f);
					}
				}
			}
		}
		TextureAtlasSprite pm = model.particleMaterial().sprite();
		int kind = T_NONE, fixed = 0;
		BlockTintSource src = mc.getBlockColors().getTintSource(state, 0);
		if (src != null) {
			kind = tintKind(src);
			if (kind == T_FIXED) {
				fixed = src.color(state) & 0xFFFFFF;
			}
		}
		return new Sprites(sides, pm == null ? null : sprite(pm), kind, fixed);
	}

	private static Sprite sprite(TextureAtlasSprite s) {
		return new Sprite(s.getU0(), s.getV0(), s.getU1() - s.getU0(), s.getV1() - s.getV0(), s.transparency().hasTransparent());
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

	/** A quad as it lies on its side (block_sprites.rs's {@code face}); null when it does not lie flat on one. */
	private static Drawn drawn(BlockState state, BakedQuad q) {
		Direction side = q.direction();
		int normal = side.getAxis().ordinal();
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
		float[] rect = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int i = 0; i < 4; i++) {
			ab[i][0] = comp(q.position(i), ax[0]);
			ab[i][1] = comp(q.position(i), ax[1]);
			rect[0] = Math.min(rect[0], ab[i][0]);
			rect[1] = Math.min(rect[1], ab[i][1]);
			rect[2] = Math.max(rect[2], ab[i][0]);
			rect[3] = Math.max(rect[3], ab[i][1]);
			long p = q.packedUV(i);
			uv[i][0] = (UVPair.unpackU(p) - u0) / du;
			uv[i][1] = (UVPair.unpackV(p) - v0) / dv;
		}
		float[] m = affine(ab, uv);
		if (m == null) {
			return null;
		}
		int kind = T_NONE, fixed = 0;
		int ti = q.materialInfo().tintIndex();
		if (ti >= 0) {
			BlockTintSource src = Minecraft.getInstance().getBlockColors().getTintSource(state, ti);
			if (src != null) {
				kind = tintKind(src);
				if (kind == T_FIXED) {
					fixed = src.color(state) & 0xFFFFFF;
				}
			}
		}
		for (int i = 0; i < 6; i++) {
			m[i] = snap(m[i]);
		}
		for (int i = 0; i < 4; i++) {
			rect[i] = snap(rect[i]);
		}
		return new Drawn(sprite(sp), rect, snap(Math.abs(depth - plane)), m, kind, fixed, q.materialInfo().layer() == ChunkSectionLayer.TRANSLUCENT);
	}

	private static float snap(float v) {
		float r = Math.round(v * 4096f) / 4096f;
		return r == 0f ? 0f : r;
	}

	/** The affine map from a face's points on its side to its uvs, (u0, v0, du-u, du-v, dv-u, dv-v), from three corners not in a line. */
	static float[] affine(float[][] ab, float[][] uv) {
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

	/** What a tint source is: the biome's grass, foliage, dry foliage or water, or a fixed colour (spruce and birch leaves). */
	private static int tintKind(BlockTintSource src) {
		if (tintKinds == null) {
			Map<Class<?>, Integer> m = new HashMap<>();
			for (BlockTintSource s : new BlockTintSource[] {BlockTintSources.grass(), BlockTintSources.grassBlock(), BlockTintSources.doubleTallGrass(), BlockTintSources.sugarCane()}) {
				m.put(s.getClass(), T_GRASS);
			}
			m.put(BlockTintSources.foliage().getClass(), T_FOLIAGE);
			m.put(BlockTintSources.dryFoliage().getClass(), T_DRY_FOLIAGE);
			m.put(BlockTintSources.water().getClass(), T_WATER);
			m.put(BlockTintSources.waterParticles().getClass(), T_WATER);
			tintKinds = m;
		}
		return tintKinds.getOrDefault(src.getClass(), T_FIXED);
	}
}
