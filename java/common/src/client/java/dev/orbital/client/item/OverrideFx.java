package dev.orbital.client.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.orbital.DesignatorItem;
import dev.orbital.OrbitalItems;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ClientState;
import dev.orbital.client.platform.ClientEvents;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The Orbital Override's life in the hand, all client side and cheap (a few numbers a frame, a particle every few ticks):
 * <ul>
 * <li>its light takes the loaded laser's colour through a tint source of its own ({@link LaserGlow}, "orbitallaser:laser_glow"
 * in items/orbital_override.json) that sweeps to a new colour with a quick pulse when it changes;</li>
 * <li>every holder's motion state is stepped here once a tick ({@link OverrideAnim}); the item's parts ({@link OverrideModel}),
 * the first-person hand ({@link #firstPerson}, called by OverrideHandMixin), the arm others see (OverrideArmMixin) and the line
 * into the sky (OverrideBeamMixin) read it every frame. The item has no use animation of the game's (DesignatorItem);</li>
 * <li>sparse dust in the laser's colour at the rails while charging, and a small burst at the fire, for every player seen
 * charging one. Its sounds are its own, played where OverrideAnim has each thing happen ({@link OverrideSounds}).</li>
 * </ul>
 */
public final class OverrideFx {
	private OverrideFx() {}

	/** The stone's colour until the server has put the laser's on the stack. */
	static final int DEFAULT_RGB = 0x55D8FF;
	/** How long the sweep to a new colour takes, and the pulse with it (ms). */
	static final long SWEEP_MS = 380, PULSE_MS = 520;

	private static String seenLaser;
	private static long laserChangedAt = -1L;

	public static void register() {
		ClientEvents.TICK_END.register(OverrideFx::tick);
		dev.orbital.client.mixin.ItemTintSourcesAccessor.orbital$idMapper().put(OrbitalMod.id("laser_glow"), LaserGlow.MAP_CODEC);
		dev.orbital.client.mixin.ItemModelsAccessor.orbital$idMapper().put(OrbitalMod.id("override"), OverrideModel.Unbaked.MAP_CODEC);
	}

	/** The laser colour a stack carries (DesignatorItem.inventoryTick puts it there). */
	static int rgbOf(ItemStack stack) {
		var d = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		Integer c = d == null ? null : d.getColor(0);
		return c == null ? DEFAULT_RGB : c & 0xFFFFFF;
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			OverrideAnim.clear();
			seenLaser = null;
			return;
		}
		String laser = ClientState.laser;
		if (seenLaser != null && !seenLaser.equals(laser)) {
			laserChangedAt = System.currentTimeMillis();
		}
		seenLaser = laser;
		OverrideAnim.beginTick();
		for (Player p : mc.level.players()) {
			boolean using = p.isUsingItem() && p.getUseItem().is(OrbitalItems.DESIGNATOR);
			boolean main = p.getMainHandItem().is(OrbitalItems.DESIGNATOR);
			boolean holding = using || main || p.getOffhandItem().is(OrbitalItems.DESIGNATOR);
			OverrideAnim.step(p, holding, using, using ? p.getTicksUsingItem() : 0,
					rgbOf(using ? p.getUseItem() : main ? p.getMainHandItem() : p.getOffhandItem()));
			if (!using) {
				continue;
			}
			int t = p.getTicksUsingItem();
			int rgb = rgbOf(p.getUseItem());
			RandomSource r = p.getRandom();
			// (sparse dust in the laser's colour where the light is: at the arc as it climbs the rails, a few motes from the lens as
			// it fires; small in first person, where it is close to the eye)
			boolean near = p == mc.player && mc.options.getCameraType().isFirstPerson();
			float size = near ? 0.16f : 0.4f;
			double spread = near ? 0.03 : 0.08;
			if (t < DesignatorItem.HOLD_TICKS && t > 2 && t % 3 == 0) {
				Vec3 at = arcAt(p, false);
				mc.level.addParticle(new DustParticleOptions(rgb, size), at.x + (r.nextFloat() - 0.5) * spread, at.y + (r.nextFloat() - 0.5) * spread,
						at.z + (r.nextFloat() - 0.5) * spread, 0, 0.006, 0);
			}
			if (t == DesignatorItem.HOLD_TICKS) {
				Vec3 at = arcAt(p, true);
				double v = near ? 0.03 : 0.1;
				for (int i = 0; i < 5; i++) {
					mc.level.addParticle(new DustParticleOptions(i % 2 == 0 ? 0xFFFFFF : rgb, size * 1.3f), at.x, at.y, at.z,
							(r.nextFloat() - 0.5) * v, (r.nextFloat() - 0.2) * v, (r.nextFloat() - 0.5) * v);
				}
			}
		}
	}

	/** The first-person display transforms: rotation (degrees), translation (pixels), scale. models/item/override/base.json's. */
	static final float[] FP_SPARK = {0f, -62f, 14f, 1.13f, 3.4f, 1.13f, 0.44f};

	/**
	 * Where the spark gap's light is, in the world: the arc between the clamps, as far up the rails as it is now, or (`lens`)
	 * the lens between the tips. In first person the very spot the hand's model shows it at ({@link #handPoint}); as others
	 * see the holder, over the raised hand (OverrideArmMixin, as OverrideBeamMixin's foot).
	 */
	static Vec3 arcAt(Player p, boolean lens) {
		Minecraft mc = Minecraft.getInstance();
		OverrideAnim.Pose a = OverrideAnim.sample(p.getId(), 1f);
		float up = lens ? OverrideModel.TOP_Y : OverrideModel.RUN_Y0 + Math.max(0f, a.slider) * OverrideModel.RUN;
		if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
			return handPoint(p, p.getUsedItemHand(), FP_SPARK, 8f, up, 8f);
		}
		boolean leftHand = p.getUsedItemHand() == InteractionHand.OFF_HAND ^ p.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
		double yaw = Math.toRadians(p.yBodyRot);
		double fx = -Math.sin(yaw), fz = Math.cos(yaw), sd = leftHand ? -1 : 1;
		// (the rails stand upright there, 0.72 of a pixel's size: the lens about 1.9 up, the arc under it by its place on the rails)
		double y = 1.9 - (OverrideModel.TOP_Y - up) * 0.72 / 16.0;
		return p.position().add(fx * 0.55 - fz * sd * 0.4, y, fz * 0.55 + fx * sd * 0.4);
	}

	/**
	 * A point of the held model (in its pixels, 16 to the block) where the first-person hand draws it, as a place in the world
	 * that shows at that same spot on the screen: the game's own place for the hand, then this item's motion (the lift, the
	 * kick), then the model's first-person display transform `d` ({rotation x y z, translation x y z,
	 * scale}); the hand is drawn with a 70 degree view and the world with the player's, so the point is spread to match.
	 */
	static Vec3 handPoint(Player p, InteractionHand hand, float[] d, float mx, float my, float mz) {
		Minecraft mc = Minecraft.getInstance();
		float side = (hand == InteractionHand.MAIN_HAND) == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) ? 1f : -1f;
		PoseStack pose = new PoseStack();
		pose.translate(side * 0.56f, -0.52f, -0.72f);
		firstPerson(pose, hand);
		pose.translate(side * d[3] / 16f, d[4] / 16f, d[5] / 16f);
		pose.mulPose(new org.joml.Matrix4f().rotationXYZ((float) Math.toRadians(d[0]), (float) Math.toRadians(side * d[1]), (float) Math.toRadians(side * d[2])));
		pose.scale(d[6], d[6], d[6]);
		pose.translate(-0.5f, -0.5f, -0.5f);
		org.joml.Vector3f v = pose.last().pose().transformPosition(mx / 16f, my / 16f, mz / 16f, new org.joml.Vector3f());
		double k = Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0) / Math.tan(Math.toRadians(70.0) / 2.0);
		Vec3 look = p.getViewVector(1f), up = p.getUpVector(1f), right = look.cross(up);
		return p.getEyePosition().add(right.scale(v.x * k)).add(up.scale(v.y * k)).add(look.scale(-v.z));
	}

	private static float smooth(float x) {
		x = Math.max(0f, Math.min(1f, x));
		return x * x * (3 - 2 * x);
	}

	/**
	 * First person, before the item is drawn in the hand, all from the holder's OverrideAnim state so nothing snaps: it comes up
	 * and stands straighter as the button goes down (a spring: a little past, then settled), shivers near full charge, kicks
	 * down and back at the fire and comes back, sinks away smoothly when the button is let go at any moment, and dips as the
	 * laser changes. In the arm's space, after the game's own.
	 */
	/** How far the hand lifts as it charges (first person, the hand's units): enough to bring the pommel up into view. */
	static final float LIFT = Float.parseFloat(System.getProperty("orbital.override.lift", "0.22"));

	public static void firstPerson(PoseStack pose, InteractionHand hand) {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null) {
			return;
		}
		float side = (hand == InteractionHand.MAIN_HAND) == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) ? 1f : -1f;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		OverrideAnim.Pose a = OverrideAnim.sample(p.getId(), pt);
		// (the owner, 2026-12-03: straight up as it charges, no turn and no push forward, far enough that the pommel comes into view;
		// up on its own eased curve, down on the raise's spring: OverrideAnim's lift)
		pose.translate(0f, LIFT * a.lift, 0f);
		if (a.charging) {
			float tremble = smooth((a.charge - 0.55f) / 0.45f) * 0.0038f;
			double u = (mc.level.getGameTime() % 1000L) + pt;
			pose.translate(Math.sin(u * 2.9) * tremble, Math.sin(u * 3.7 + 1.3) * tremble, 0);
		}
		float k = a.recoil;
		pose.translate(0, -0.05f * k, 0.11f * k);
		pose.rotateDegrees(Axis.XP, 13f * k);
		// (nothing here as the laser changes: the hand keeps still and the parts do it, OverrideSwap)
	}

	/**
	 * The light inside the stone and in the crack: the stack's laser colour, swept to from the colour it showed before over
	 * SWEEP_MS, with a brief brightening (PULSE_MS) as it changes. Per holder, so others' items sweep too.
	 */
	public record LaserGlow() implements ItemTintSource {
		public static final MapCodec<LaserGlow> MAP_CODEC = MapCodec.unit(new LaserGlow());
		private static final Map<Integer, int[]> SEEN = new HashMap<>();   // holder -> {from, to}, and the time below
		private static final Map<Integer, Long> SINCE = new HashMap<>();

		@Override
		public int calculate(ItemStack stack, ClientLevel level, LivingEntity entity) {
			int target = rgbOf(stack);
			int key = entity == null ? Integer.MIN_VALUE : entity.getId();
			int[] s = SEEN.get(key);
			long now = System.currentTimeMillis();
			if (s == null) {
				SEEN.put(key, new int[] {target, target});
				return 0xFF000000 | target;
			}
			if (s[1] != target) {
				s[0] = shown(s, SINCE.getOrDefault(key, 0L), now);
				s[1] = target;
				SINCE.put(key, now);
			}
			int rgb = shown(s, SINCE.getOrDefault(key, 0L), now);
			long ms = now - SINCE.getOrDefault(key, 0L);
			if (ms < PULSE_MS) {
				float q = (float) Math.sin(Math.PI * ms / PULSE_MS) * 0.45f;
				rgb = lerp(rgb, 0xFFFFFF, q);
			}
			return 0xFF000000 | rgb;
		}

		private static int shown(int[] s, long since, long now) {
			float t = Math.min(1f, (now - since) / (float) SWEEP_MS);
			return lerp(s[0], s[1], smooth(t));
		}

		private static int lerp(int a, int b, float t) {
			int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
			int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
			int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
			return (r << 16) | (g << 8) | bl;
		}

		@Override
		public MapCodec<LaserGlow> type() {
			return MAP_CODEC;
		}
	}
}
