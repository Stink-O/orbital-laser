package dev.orbital;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;

/**
 * The Orbital Override (the class keeps the Horizon version's first name for it, the designator). Hold right-click and, once it
 * has been held for {@link #HOLD_TICKS}, the player's loaded laser strikes where the crosshair is, up to {@link #RANGE} blocks
 * away: past the loaded world too, onto land a far-terrain mod draws (FarTarget). The strike itself is the server's: a client
 * only holds the item.
 */
public class DesignatorItem extends Item {
	/** How long it is held before it fires (lib.rs's LOCK_TICKS: 0.7 s). */
	public static final int HOLD_TICKS = 14;
	/** [land first] The ticks of the hold a laser that waits for its land begins loading it at (and moves it to the target as then aimed). */
	static final int PRIME_AT = 2, PRIME_AGAIN = 9;
	static final double RANGE = 1000.0;
	/** How long a use may last: an hour of ticks, so the game never ends the hold itself (the bow's and the shield's figure). */
	private static final int USE_TICKS = 72_000;

	public DesignatorItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return USE_TICKS;
	}

	/** None of the game's own: the Override has its own motion, in the hand and on the arm (client/item/OverrideAnim). */
	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	/**
	 * The loaded laser's colour (and whether the in-hand model's god rays show) carried on the stack, so the model's orb and
	 * the light in its cracks take it, for the holder and for everyone who sees them (items/orbital_override.json tints by
	 * custom_model_data colour 0; flag 0 turns the rays off: -Dorbital.godrays=off). Set only when it differs (a stack still
	 * carrying the old REMOTE look's second flag is set again, with the one flag).
	 */
	@Override
	public void inventoryTick(ItemStack stack, net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.Entity entity,
			net.minecraft.world.entity.EquipmentSlot slot) {
		if (!(entity instanceof ServerPlayer player)) {
			return;
		}
		Laser l = Laser.byKey(Settings.of(player.getUUID()).laser);
		int rgb = l == null ? 0x40AAFF : l.rgb();
		boolean noRays = "off".equals(System.getProperty("orbital.godrays"));
		var cur = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
		if (cur == null || cur.colors().size() != 1 || cur.colors().get(0) != rgb || cur.flags().size() != 1 || cur.flags().get(0) != noRays) {
			stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
					new net.minecraft.world.item.component.CustomModelData(java.util.List.of(), java.util.List.of(noRays), java.util.List.of(), java.util.List.of(rgb)));
		}
	}

	/** A right-click starts the hold at once, on both sides (the client draws the charge, the server counts the ticks). */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		return ItemUtils.startUsingInstantly(level, player, hand);
	}

	/**
	 * Each tick of the hold. On the server, on the one tick it has been held for exactly HOLD_TICKS, the target is picked and the
	 * laser fired; holding on fires nothing more (another strike is another press).
	 */
	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int ticksRemaining) {
		// (the countdown over the hotbar while it is held is the client's own, with the charge ring: client/StatusPanel)
		if (level.isClientSide() || !(user instanceof ServerPlayer player)) {
			return;
		}
		int held = getUseDuration(stack, user) - ticksRemaining;
		if (held == PRIME_AT || held == PRIME_AGAIN) {
			// [land first] a laser that waits for its land has it loading through the charge, at the target as it is aimed now
			LaserSpec spec = LaserSpec.of(Settings.of(player.getUUID()).laser);
			if (spec != null && spec.landFirst() > 0) {
				FarTarget.Hit aimed = FarTarget.pick(player, RANGE);
				if (aimed != null) {
					FireHold.prime(player, aimed);
				}
			}
		}
		if (held != HOLD_TICKS) {
			return;
		}
		FarTarget.Hit hit = FarTarget.pick(player, RANGE);
		if (hit == null) {
			// (said over the loaded laser's mark, where the countdown stood: client/StatusPanel)
			SettingsNet.apply(player, "say", "NO TARGET IN RANGE");
			return;
		}
		fire(player, hit);
	}

	/** What the countdown says it is doing, laser by laser (lib.rs's; the Sinkhole reads the ground under the crosshair instead). */
	public static String countdown(String key) {
		return switch (key) {
			case "sinkhole" -> "SEISMIC SCAN";
			case "payload", "nuke", "rod" -> "DESIGNATING";
			case "hurricane" -> "TRACKING STORM";
			case "tsunami" -> "READING THE SEA";
			case "fold" -> "ATTUNING";
			case "supervolcano" -> "BREACHING CRUST";
			case "skybreak" -> "STRAINING THE SKY";
			case "carpetbomb" -> "CLEARING THE RUN";
			case "convergence" -> "WORLDS STIRRING";
			case "earthquake" -> "READING FAULTS";
			case "sixstars" -> "HEAT RISING";
			case "colossi" -> "WAKING THE GIANTS";
			case "unloading" -> "SAVING CHUNKS";
			case "worldeater" -> "STIRRING THE DEEP";
			case "naughtylist" -> "CHECKING IT TWICE";
			default -> "ACQUIRING TARGET";
		};
	}

	/**
	 * Fires the player's loaded laser at `hit` (the designator, and `/orbital fire`): at once if their client has the laser's
	 * effects built, else as soon as it has (FireHold: the strike never runs ahead of its picture).
	 */
	public static boolean fire(ServerPlayer player, FarTarget.Hit hit) {
		// [multiplayer] on a server, only those the server's rules let fire (anyone holding a designator by default: ServerRules);
		// [pack] and not a laser the pack rules switch off, nor past their strike caps (said before waiting for the effects)
		String no = refusal(player, Settings.of(player.getUUID()).laser);
		if (no != null) {
			refuse(player, no);
			return false;
		}
		return FireHold.fire(player, hit);
	}

	/**
	 * Whether a shot of this player's would damage terrain, as `fireNow` works it out from their setting and the server's rules (the
	 * API's say can still turn it off at the shot): what a shot waits for land for (FireHold).
	 */
	static boolean terrainWanted(ServerPlayer player) {
		Settings.Player s = Settings.of(player.getUUID());
		return s.terrain && ServerRules.mayDamage(player) && ServerRules.terrainLaser(s.laser);
	}

	/** Why `player` may not fire `laser` now (ServerRules: who may fire, the pack's lasers switched off, the strike caps), or null. */
	private static String refusal(ServerPlayer player, String laser) {
		if (!ServerRules.mayFire(player)) {
			return "Only operators may fire Orbital Laser strikes on this server";
		}
		if (ServerRules.laserDisabled(laser)) {
			return title(laser) + " is switched off here";
		}
		if (!Season.open(laser, Settings.of(player.getUUID()))) {
			return Season.closed(Laser.byKey(laser));
		}
		return ServerRules.capRefusal(player);
	}

	/** A refusal, said to the player alone over the hotbar (never the chat). */
	static void refuse(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY), true);
	}

	private static String title(String key) {
		Laser l = Laser.byKey(key);
		return l != null ? l.title() : key.toUpperCase(java.util.Locale.ROOT);
	}

	/**
	 * Starts the strike now. The player's client is told the strike's seed (the wheel's SEED field; it also starts the follow
	 * camera on the strike it was just told of).
	 */
	static boolean fireNow(ServerPlayer player, FarTarget.Hit hit) {
		Settings.Player s = Settings.of(player.getUUID());
		// (the rules may have changed, the player been deopped, or another strike started, while a fire waited for its effects)
		String no = refusal(player, s.laser);
		if (no != null) {
			refuse(player, no);
			return false;
		}
		// [multiplayer] terrain damage only for those the server's rules allow it (everyone by default); [pack] and only for the
		// lasers the pack rules let change the land; anyone else's strike is light and sound
		boolean terrain = s.terrain;
		String light = null;
		if (terrain && !ServerRules.mayDamage(player)) {
			terrain = false;
			light = "Terrain damage is not allowed for you on this server: light and sound only";
		} else if (terrain && !ServerRules.terrainLaser(s.laser)) {
			terrain = false;
			light = title(s.laser) + " is light and sound only here";
		}
		var target = hit.block();
		// [api] other mods may refuse the strike, or keep the land as it is (claims, protected land: dev.orbital.api)
		switch (dev.orbital.api.OrbitalLaserApi.ask(player, s.laser, target, terrain)) {
			case DENY -> {
				refuse(player, "Strike refused here");
				return false;
			}
			case NO_TERRAIN -> {
				terrain = false;
				light = "No terrain damage here: light and sound only";
			}
			case ALLOW -> {
			}
		}
		if (light != null) {
			refuse(player, light);
		}
		if (!Strike.start(player, hit.point(), target.getX(), target.getY(), target.getZ(), terrain)) {
			player.sendSystemMessage(Component.literal(title(s.laser) + " is not available").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD), true);
			return false;
		}
		if (s.follow) {
			// [multiplayer] the follow camera may put them back here at the end (SettingsNet.FollowBack), nowhere else
			Laser l = Laser.byKey(s.laser);
			SettingsNet.followHome(player, l == null ? 120f : Settings.length(l, s));
		}
		SettingsNet.apply(player, "lastseed", String.valueOf(s.lastSeed));
		return true;
	}
}
