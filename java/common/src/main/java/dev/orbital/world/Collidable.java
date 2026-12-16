package dev.orbital.world;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The entities a moving entity can bump into, found without looking at every entity near it (perf loop, 2026-12-01: the
 * Downfall's long server ticks, docs/round-2026-12-01-port/downfall-tick.md). The same answer as vanilla's, faster.
 *
 * Every move of an entity (Entity.collide) asks the level for the entities it would collide with along the way
 * (`getEntityCollisions`): vanilla walks every entity in the sections round the move and keeps those that `canCollideWith` it.
 * An entity can be collided with only if its class overrides `Entity.canBeCollidedWith` (in 26.3: boats, shulkers, happy ghasts;
 * the default answers no), so for a mover that keeps Entity's own `canCollideWith` (falling blocks, items, mobs, players; not
 * boats or minecarts, which bump into what can be pushed too) those few are the only ones that could be in the answer. A strike
 * that sets thousands of sand and gravel blocks falling at once (the Downfall: up to ~10,000 falling block entities, a thousand
 * in one section) made that walk quadratic: 40% of its longest ticks.
 *
 * Here each server level keeps its loaded entities whose class overrides `canBeCollidedWith` (from Fabric's ENTITY_LOAD/UNLOAD,
 * which follow the sections' tracking, as the level's entity lookup does), and such a mover's question is answered from them
 * with vanilla's own tests in vanilla's order of rules: the same sections round the box (2 blocks out sideways, 4 down), the box
 * grown by 1e-7, the entity's box meeting it, not a spectator, `mover.canCollideWith(it)`. The shapes come out in another order,
 * which the collision maths does not depend on (each shape only shortens the move; Entity.collideWithShapes). Movers whose class
 * overrides `canCollideWith`, client levels, and anything this can't read the classes of are asked vanilla's way.
 * `-Dorbital.collide=vanilla`: every mover vanilla's way (for measuring).
 *
 * The port's own (Horizon has no entity collisions to speed up). Callers: `mixin/EntityCollideMixin`, `OrbitalMod.init` (`register`).
 */
public final class Collidable {
	private Collidable() {}

	public static final boolean ON = !"vanilla".equals(System.getProperty("orbital.collide"));
	/** `-Dorbital.collide=check`: each answer also asked vanilla's way and compared (a WARN for each of the first few that differ). */
	private static final boolean CHECK = "check".equals(System.getProperty("orbital.collide"));
	private static long checked, differed, nonEmpty;

	/** Per level: its loaded entities whose class overrides canBeCollidedWith. Server thread only. */
	private static final Map<ServerLevel, ReferenceOpenHashSet<Entity>> BY_LEVEL = new WeakHashMap<>();
	private static final Map<Class<?>, Boolean> BE_COLLIDED = new ConcurrentHashMap<>(), COLLIDES = new ConcurrentHashMap<>();

	/** OrbitalMod.init. */
	public static void register() {
		if (!ON) {
			return;
		}
		dev.orbital.platform.Events.ENTITY_LOAD.register((e, level) -> {
			if (overrides(BE_COLLIDED, e.getClass(), "canBeCollidedWith")) {
				BY_LEVEL.computeIfAbsent(level, l -> new ReferenceOpenHashSet<>()).add(e);
			}
		});
		dev.orbital.platform.Events.ENTITY_UNLOAD.register((e, level) -> {
			ReferenceOpenHashSet<Entity> s = BY_LEVEL.get(level);
			if (s != null) {
				s.remove(e);
			}
		});
	}

	/** Whether `c` (or a class between it and Entity) declares its own `name(Entity)`; yes if it can't be told. */
	private static boolean overrides(Map<Class<?>, Boolean> cache, Class<?> c, String name) {
		Boolean b = cache.get(c);
		if (b == null) {
			try {
				b = c.getMethod(name, Entity.class).getDeclaringClass() != Entity.class;
			} catch (Throwable t) {
				b = true;
			}
			cache.put(c, b);
		}
		return b;
	}

	/** Entity.collide's `level.getEntityCollisions(self, box)` (mixin/EntityCollideMixin). */
	public static List<VoxelShape> collisions(Level level, Entity self, AABB box) {
		if (!CHECK) {
			return answer(level, self, box);
		}
		List<VoxelShape> mine = answer(level, self, box), theirs = level.getEntityCollisions(self, box);
		java.util.List<AABB> a = new ArrayList<>(), b = new ArrayList<>();
		mine.forEach(v -> a.add(v.bounds()));
		theirs.forEach(v -> b.add(v.bounds()));
		java.util.Comparator<AABB> by = java.util.Comparator.<AABB>comparingDouble(x -> x.minX).thenComparingDouble(x -> x.minY).thenComparingDouble(x -> x.minZ)
				.thenComparingDouble(x -> x.maxX).thenComparingDouble(x -> x.maxY).thenComparingDouble(x -> x.maxZ);
		a.sort(by);
		b.sort(by);
		checked++;
		nonEmpty += b.isEmpty() ? 0 : 1;
		if (!a.equals(b) && ++differed <= 5) {
			dev.orbital.OrbitalMod.LOGGER.warn("collide check: {} at {} got {} where vanilla got {} ({} of {} differ)", self, box, a, b, differed, checked);
		}
		if ((checked & 0x3FFF) == 0) {
			dev.orbital.OrbitalMod.LOGGER.info("collide check: {} answers ({} not empty), {} differ", checked, nonEmpty, differed);
		}
		return theirs;
	}

	private static List<VoxelShape> answer(Level level, Entity self, AABB box) {
		if (!ON || !(level instanceof ServerLevel sl) || self == null || !level.getServer().isSameThread()
				|| overrides(COLLIDES, self.getClass(), "canCollideWith")) {
			return level.getEntityCollisions(self, box);
		}
		if (box.getSize() < 1.0E-7) {
			return List.of();
		}
		ReferenceOpenHashSet<Entity> s = BY_LEVEL.get(sl);
		if (s == null || s.isEmpty()) {
			return List.of();
		}
		AABB area = box.inflate(1.0E-7);
		// (the sections vanilla's lookup walks for this box: EntitySectionStorage.forEachAccessibleNonEmptySection)
		int x0 = SectionPos.posToSectionCoord(area.minX - 2.0), y0 = SectionPos.posToSectionCoord(area.minY - 4.0),
				z0 = SectionPos.posToSectionCoord(area.minZ - 2.0), x1 = SectionPos.posToSectionCoord(area.maxX + 2.0),
				y1 = SectionPos.posToSectionCoord(area.maxY), z1 = SectionPos.posToSectionCoord(area.maxZ + 2.0);
		List<VoxelShape> out = null;
		for (Entity e : s) {
			if (e == self) {
				continue;
			}
			int sx = SectionPos.blockToSectionCoord(e.getBlockX()), sy = SectionPos.blockToSectionCoord(e.getBlockY()),
					sz = SectionPos.blockToSectionCoord(e.getBlockZ());
			if (sx < x0 || sx > x1 || sy < y0 || sy > y1 || sz < z0 || sz > z1) {
				continue;
			}
			if (!e.getBoundingBox().intersects(area) || !EntitySelector.NO_SPECTATORS.test(e) || !self.canCollideWith(e)) {
				continue;
			}
			if (out == null) {
				out = new ArrayList<>(2);
			}
			out.add(Shapes.create(e.getBoundingBox()));
		}
		return out == null ? List.of() : out;
	}
}
