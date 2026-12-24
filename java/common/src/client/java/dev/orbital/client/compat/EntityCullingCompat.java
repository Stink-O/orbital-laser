package dev.orbital.client.compat;

import dev.orbital.OrbitalMod;
import dev.orbital.client.item.OverrideAnim;
import dev.orbital.client.warp.OrEntityWarp;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.platform.Services;
import java.util.function.Function;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * EntityCulling (tr7zw's) beside the strikes. It leaves out entities and block entities that its own thread finds hidden behind blocks, asked
 * at their real place and of the world's real blocks. While a world warp draws the land elsewhere (an Orrery carries what stands on its
 * islands, the Fold bends the land away) both are wrong, and a player behind a hill has a bolt into the sky over it that everyone should see.
 * So it is told, by the lists it keeps for other mods (`addDynamicEntityWhitelist`, `addDynamicBlockEntityWhitelist`; 1.11 and 1.12), to show
 * everything while a warp is on, and a player who charges or fires the Override. Reached by reflection: the mod is not built against it. `-Dorbital.compat.entityculling=off`: not told, for comparing.
 */
public final class EntityCullingCompat {
	private EntityCullingCompat() {}

	private static boolean asked;

	/** Call once from OrbitalClient.init: told at the first world joined, when EntityCulling is up whichever of the two started first. */
	public static void register() {
		if (!Services.PLATFORM.isModLoaded("entityculling") || "off".equals(System.getProperty("orbital.compat.entityculling"))) {
			return;
		}
		ClientEvents.JOIN.register(mc -> {
			if (asked) {
				return;
			}
			asked = true;
			try {
				tell(Class.forName("dev.tr7zw.entityculling.EntityCullingModBase"));
				OrbitalMod.LOGGER.info("[compat] EntityCulling shows everything while a strike moves the land");
			} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
				OrbitalMod.LOGGER.warn("[compat] this EntityCulling could not be told to leave a strike's moved land alone; entities may go missing on "
						+ "it (its own settings can turn the culling off)", e);
			}
		});
	}

	static void tell(Class<?> base) throws ReflectiveOperationException {
		Object instance = base.getField("instance").get(null);
		if (instance == null) {
			throw new IllegalStateException("EntityCulling has not started");
		}
		Function<Object, Boolean> entity = EntityCullingCompat::showEntity, block = b -> landMoved();
		base.getMethod("addDynamicEntityWhitelist", Function.class).invoke(instance, entity);
		base.getMethod("addDynamicBlockEntityWhitelist", Function.class).invoke(instance, block);
	}

	/** (On EntityCulling's thread, as both are.) */
	private static boolean showEntity(Object entity) {
		return landMoved() || entity instanceof Player p && OverrideAnim.beamSoon(((Entity) p).getId());
	}

	private static boolean landMoved() {
		return OrEntityWarp.live || WorldWarp.active();
	}
}
