package dev.orbital.client.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.orbital.client.mixin.ItemStackRenderStateAccessor;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * The Orbital Override in the hand: an item model type of its own ("orbitallaser:override" in items/orbital_override.json).
 * Each moving part is an ordinary cuboid model (models/item/override/*.json, written by tools/item/override_fork.py), baked by
 * the game as any item model is; every frame each part gets its own transform from the holder's OverrideAnim state: the
 * rails spread and lean, the clamps ride the arc up them, the collar turns, the pommel draws out, the shutters open, the
 * lights step on, the ember breathes. Sizes here are in model pixels and follow the generator's (RAIL_*, the part names).
 */
public final class OverrideModel implements ItemModel {
	/** Pixels: the rails' feet (where they lean from), the clamps' run up them, the rails' top, the gap between the linings. */
	static final float FOOT_Y = 8f, RUN_Y0 = 9f, RUN = 8f, TOP_Y = 19f, LINE_TOP = 18.5f, GAP = 3.5f;
	/** How far the bulb sinks (pixels), and the charge from which the arc shows. tools/item/zfight_check.py moves the parts as this class does: keep its pose() in step. */
	static final float BULB_SINK = 0.5f, ARC_FROM = 0.06f;
	private static final float PX = 1f / 16f;

	private final Map<String, ItemModel> parts;

	private OverrideModel(Map<String, ItemModel> parts) {
		this.parts = parts;
	}

	private final Matrix4f m = new Matrix4f(), railL = new Matrix4f(), railR = new Matrix4f();

	/** The charge at which light i (0..3) starts to come on (OverrideAnim calls OverrideSounds.chargeStep there: silent, a hook). */
	static float lightAt(int i) {
		return (i + 0.6f) / 4.6f;
	}

	@Override
	public void update(ItemStackRenderState out, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext ctx, ClientLevel level,
			ItemOwner owner, int seed) {
		Minecraft mc = Minecraft.getInstance();
		LivingEntity e = owner == null ? null : owner.asLivingEntity();
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		OverrideAnim.Pose a = e == null ? OverrideAnim.sample(Integer.MIN_VALUE, pt) : OverrideAnim.sample(e.getId(), pt);
		double time = level == null ? 0 : (level.getGameTime() % 24000L) + pt;
		long ms = System.currentTimeMillis();
		out.ensureCapacity(parts.size());
		Frame f = new Frame(out, stack, resolver, ctx, level, owner, seed);

		float hot = Math.max(a.heat, 0f);
		float lit = Math.max(a.charge, hot);
		// the loaded laser changed in the hand: the swap's part of this frame (not over a hold or a fire's cooling)
		float span = LINE_TOP - RUN_Y0;
		OverrideSwap.Out sw = a.swap >= 0f && a.swap < OverrideSwap.TICKS && !a.using && hot < 0.03f && a.charge < 0.01f
				? OverrideSwap.at(a.swap) : null;
		int from = a.rgbFrom & 0xFFFFFF, to = a.rgb & 0xFFFFFF;
		// the body, and the small things on it
		f.add("body", m.identity(), 1f);
		f.add("pommel", m.identity().translate(0, -1.6f * Math.max(0f, a.plunger) * PX, 0), 1f);
		f.add("collar", m.identity().translate(8 * PX, 0, 8 * PX).rotateY((float) Math.toRadians(a.spin)).translate(-8 * PX, 0, -8 * PX), 1f);
		f.add("trigger", m.identity().translate(0, 0, 0.4f * Math.max(0f, Math.min(1f, a.press)) * PX), 1f);
		// the shutters on the block slide apart, out past its sides, and open on the light inside as it charges; they stay open
		// while it is hot (each is a whole box, all six faces: its back and inner side show while it is out)
		float shut = 0.95f * Math.max(OverrideAnim.smooth(a.charge * 1.15f), OverrideAnim.smooth(hot * 2.2f));
		if (sw != null) {
			shut = Math.max(shut, sw.shut);
		}
		f.add("core", m.identity(), sw != null && sw.core >= 0f ? sw.core : 0.35f + 0.65f * Math.min(1f, lit * 1.2f), sw == null ? -1 : sw.landed ? to : from);
		f.add("shutter_l", m.identity().translate(-shut * PX, 0, 0), 1f);
		f.add("shutter_r", m.identity().translate(shut * PX, 0, 0), 1f);
		// four small lights step on with the hold, all on at the fire, then go out one by one as it cools
		for (int i = 0; i < 4; i++) {
			float on = a.charging ? (a.charge - lightAt(i)) * 9f : hot > 0.02f ? (hot - 0.12f - 0.11f * (3 - i)) * 10f : 0f;
			if (on > 0.05f) {
				f.add("light" + i, m.identity(), Math.min(1f, on));
			}
		}
		// the rails: they spread and lean out from their feet
		float open = a.open;
		float lean = (float) Math.toRadians(open * 4.2f);
		railL.identity().translate(-0.55f * open * PX, 0, 0).translate(5.5f * PX, FOOT_Y * PX, 0).rotateZ(lean).translate(-5.5f * PX, -FOOT_Y * PX, 0);
		railR.identity().translate(0.55f * open * PX, 0, 0).translate(10.5f * PX, FOOT_Y * PX, 0).rotateZ(-lean).translate(-10.5f * PX, -FOOT_Y * PX, 0);
		f.add("rail_l", railL, 1f);
		f.add("rail_r", railR, 1f);
		float capUp = Math.max(0f, a.cap) * 1.4f + (sw == null ? 0f : sw.cap);
		f.add("cap_l", m.set(railL).translate(0, capUp * PX, 0), 1f);
		f.add("cap_r", m.set(railR).translate(0, capUp * PX, 0), 1f);
		float slide = Math.max(Math.max(0f, a.slider) * RUN, sw == null ? 0f : sw.slide);
		f.add("clamp_l", m.set(railL).translate(0, slide * PX, 0), 1f);
		f.add("clamp_r", m.set(railR).translate(0, slide * PX, 0), 1f);
		// the linings: lit under the arc as it climbs (whole, and fading, after the fire), dark above; the two are stretched to
		// meet, never to overlap
		float fill = hot > 0.03f ? span : a.charge > 0.01f ? Math.min(span, slide) : 0f;   // (they meet inside the clamp)
		float glow = hot > 0.03f ? Math.min(1f, 0.25f + hot * 1.5f) : 0.85f;
		int lineRgb = -1;
		if (sw != null) {
			fill = Math.max(0f, Math.min(span, sw.fill));
			glow = OverrideSwap.FILL_GLOW;
			lineRgb = from;
		}
		if (fill > 0.02f) {
			f.add("lit_l", m.set(railL).translate(0, RUN_Y0 * PX, 0).scale(1, fill, 1).translate(0, -RUN_Y0 * PX, 0), glow, lineRgb);
			f.add("lit_r", m.set(railR).translate(0, RUN_Y0 * PX, 0).scale(1, fill, 1).translate(0, -RUN_Y0 * PX, 0), glow, lineRgb);
		}
		if (span - fill > 0.02f) {
			f.add("lining_l", m.set(railL).translate(0, LINE_TOP * PX, 0).scale(1, span - fill, 1).translate(0, -LINE_TOP * PX, 0), 1f);
			f.add("lining_r", m.set(railR).translate(0, LINE_TOP * PX, 0).scale(1, span - fill, 1).translate(0, -LINE_TOP * PX, 0), 1f);
		}
		// the terminal's bulb: a steady light; it sinks into its riser while the arc is up the rails and comes back as it cools
		// (it is down inside the riser before the arc shows, so the two never meet)
		float sunk = Math.max(OverrideAnim.smooth(a.charge * 12f), OverrideAnim.smooth(hot * 2.5f));
		if (sw != null) {
			sunk = Math.max(0f, Math.min(1f, sw.sunk));
			f.add("bulb", m.identity().translate(0, -BULB_SINK * sunk * PX, 0), sw.bulb, sw.landed ? to : from);
		} else {
			f.add("bulb", m.identity().translate(0, -BULB_SINK * sunk * PX, 0), 0.9f - 0.5f * sunk);
		}
		// the arc between the clamps: one of four shapes, changing many times a second, stretched as the rails spread
		float arcY = RUN_Y0 + slide;
		float wide = (GAP + 1.1f * open) / GAP;
		if (a.charging && a.charge > ARC_FROM) {
			int shape = (int) ((ms / 55L + (e == null ? 0 : e.getId())) & 3L);
			float grow = 0.3f + 0.7f * OverrideAnim.smooth(a.charge * 4f);
			f.add("arc" + shape, m.identity().translate(8 * PX, arcY * PX, 8 * PX).scale(wide, grow, 1).translate(-8 * PX, 0, -8 * PX), 1f);
		}
		// the lens between the tips: dim at rest, brighter as the arc nears it, white as it fires, then cooling
		boolean flash = a.fireAge >= 0f && a.fireAge < 2.4f;
		if (flash) {
			float k = 1f + 0.22f * OverrideAnim.easeOut(1f - a.fireAge / 2.4f);
			f.add("lens_hot", m.identity().translate(8 * PX, TOP_Y * PX, 8 * PX).scale(k).translate(-8 * PX, -TOP_Y * PX, -8 * PX), 1f);
		} else if (sw != null) {
			// (its swell about its own centre as the new colour lands)
			f.add("lens", m.identity().translate(8 * PX, TOP_Y * PX, 8 * PX).scale(sw.lensSwell).translate(-8 * PX, -TOP_Y * PX, -8 * PX),
					sw.lens, sw.landed ? to : from);
		} else {
			f.add("lens", m.identity(), Math.min(1f, 0.5f + 0.5f * Math.max(OverrideAnim.smooth(a.charge), Math.min(1f, hot * 1.6f))));
		}
		// the fire: a bolt leaves the lens and is gone up out of the picture, its tail lifting off the item (first person; the
		// world's own bolt is drawn over the holder for everyone else: OverrideBeamMixin)
		if (ctx.firstPerson() && a.fireAge >= 0f && a.fireAge < OverrideAnim.BEAM_TICKS) {
			for (int n = 0; n < OverrideAnim.bolts(); n++) {
				float[] b = OverrideAnim.bolt(a.fireAge, n);
				if (b == null) {
					continue;
				}
				float y0 = TOP_Y + 1f + b[0] * 1000f, len = (b[1] - b[0]) * 1000f, w = b[2];
				f.add("beam", m.identity().translate(8 * PX, y0 * PX, 8 * PX).scale(w, len, w).translate(-8 * PX, 0, -8 * PX), 1f);
				f.add("beam_glow", m.identity().translate(8 * PX, y0 * PX, 8 * PX).scale(w * 1.5f, len, w * 1.5f).translate(-8 * PX, 0, -8 * PX), 1f);
			}
		}
	}

	/** One frame's layers: each part drawn by its own model, then given its transform and its light's strength. */
	private final class Frame {
		final ItemStackRenderState out;
		final ItemStack stack;
		final ItemModelResolver resolver;
		final ItemDisplayContext ctx;
		final ClientLevel level;
		final ItemOwner owner;
		final int seed;

		Frame(ItemStackRenderState out, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext ctx, ClientLevel level, ItemOwner owner, int seed) {
			this.out = out;
			this.stack = stack;
			this.resolver = resolver;
			this.ctx = ctx;
			this.level = level;
			this.owner = owner;
			this.seed = seed;
		}

		void add(String name, Matrix4fc transform, float light) {
			add(name, transform, light, -1);
		}

		/** `rgb`: the colour its tinted faces take in place of the stack's own sweep (a swap sets it), or -1. */
		void add(String name, Matrix4fc transform, float light, int rgb) {
			ItemModel part = parts.get(name);
			if (part == null) {
				return;
			}
			ItemStackRenderStateAccessor acc = (ItemStackRenderStateAccessor) out;
			int before = acc.orbital$activeLayerCount();
			part.update(out, stack, resolver, ctx, level, owner, seed);
			ItemStackRenderState.LayerRenderState[] layers = acc.orbital$layers();
			for (int i = before; i < acc.orbital$activeLayerCount(); i++) {
				layers[i].setLocalTransform(transform);
				if (light < 0.999f || rgb >= 0) {
					IntList tints = layers[i].tintLayers();
					for (int k = 0; k < tints.size(); k++) {
						int c = rgb >= 0 ? (tints.getInt(k) & 0xFF000000) | rgb : tints.getInt(k);
						int r = (int) (((c >> 16) & 255) * light), g = (int) (((c >> 8) & 255) * light), b = (int) ((c & 255) * light);
						tints.set(k, (c & 0xFF000000) | (r << 16) | (g << 8) | b);
					}
				}
			}
		}
	}

	public record Unbaked(Map<String, ItemModel.Unbaked> parts) implements ItemModel.Unbaked {
		public static final MapCodec<Unbaked> MAP_CODEC = Codec.unboundedMap(Codec.STRING, ItemModels.CODEC).fieldOf("parts").xmap(Unbaked::new, Unbaked::parts);

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public void resolveDependencies(ResolvableModel.Resolver resolver) {
			for (ItemModel.Unbaked p : parts.values()) {
				p.resolveDependencies(resolver);
			}
		}

		@Override
		public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
			Map<String, ItemModel> baked = new HashMap<>();
			parts.forEach((k, v) -> baked.put(k, v.bake(context, transformation)));
			return new OverrideModel(baked);
		}
	}
}
