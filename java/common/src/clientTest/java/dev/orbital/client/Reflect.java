package dev.orbital.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** The client's private helpers the safety net's tests call as the game does (a rename fails the test with the name). */
final class Reflect {
	private Reflect() {}

	static Object call(Class<?> c, String name, Class<?>[] types, Object... args) {
		try {
			Method m = c.getDeclaredMethod(name, types);
			m.setAccessible(true);
			return m.invoke(null, args);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(c.getSimpleName() + "." + name + " is not as this test knows it (renamed? update the test): " + e, e);
		}
	}

	static Object field(Class<?> c, String name) {
		try {
			Field f = c.getDeclaredField(name);
			f.setAccessible(true);
			return f.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(c.getSimpleName() + "." + name + " is not as this test knows it (renamed? update the test): " + e, e);
		}
	}
}
