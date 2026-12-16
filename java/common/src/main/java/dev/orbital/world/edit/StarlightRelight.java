package dev.orbital.world.edit;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Moonrise (and the Starlight it carries) replaces the game's light engine: `waitForPendingTasks` and `lightChunk` throw,
 * `propagateLightSources` does nothing. What it offers in their place is `starlight$serverRelightChunks(chunks, perChunk,
 * whenDone)`, which relights whole chunks and tells us as each is done. There is no compile dependency on it: the method is
 * found on the light engine object by name and called by reflection, so a game without Moonrise never loads anything of it.
 * Plain Java (no game classes), so it can be checked without a world.
 *
 * Callers: `ActiveEdit`, `Resend`, `ColumnFix`, `Oracle` (`of`: is this Moonrise's engine?); `tools/EditCheck.java`.
 */
public final class StarlightRelight {
	private static final String NAME = "starlight$serverRelightChunks";

	private static final ClassValue<StarlightRelight> BY_CLASS = new ClassValue<>() {
		@Override
		protected StarlightRelight computeValue(Class<?> type) {
			return resolve(type);
		}
	};

	private final Method method;

	private StarlightRelight(Method method) {
		this.method = method;
	}

	/** The relight call of this light engine, or null when it has none (the vanilla engine). */
	public static StarlightRelight of(Object engine) {
		return engine == null ? null : BY_CLASS.get(engine.getClass());
	}

	static StarlightRelight resolve(Class<?> type) {
		for (Method m : type.getMethods()) {
			if (!m.getName().equals(NAME) || m.getParameterCount() != 3) {
				continue;
			}
			Class<?>[] p = m.getParameterTypes();
			if (p[0].isAssignableFrom(HashSet.class) && p[1].isAssignableFrom(Consumer.class) && p[2] == IntConsumer.class) {
				try {
					m.setAccessible(true);
				} catch (RuntimeException e) {
					// (a public method of a public type needs no more)
				}
				return new StarlightRelight(m);
			}
		}
		return null;
	}

	/**
	 * Relight `chunks` (ChunkPos objects); `each` is told of every chunk as it is done and `done` of how many were. False when
	 * the call could not be made (the caller then goes on without it); the callbacks are not called then.
	 */
	public boolean relight(Object engine, Collection<?> chunks, Consumer<?> each, IntConsumer done) {
		try {
			method.invoke(engine, new HashSet<>(chunks), each, done);
			return true;
		} catch (InvocationTargetException e) {
			return false;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
	}
}
