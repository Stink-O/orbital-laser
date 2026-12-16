package dev.orbital.platform;

import java.util.ServiceLoader;
import java.util.function.Supplier;

/**
 * The loader's implementations of the common interfaces, found with Java's ServiceLoader (each loader's jar names its own in
 * META-INF/services), as MultiLoader-Template does. Where none is found (the unit tests, which run without a loader) a stand-in.
 */
public final class Services {
	private Services() {}

	public static final Platform PLATFORM = load(Platform.class, NoLoader::new);

	public static <T> T load(Class<T> c, Supplier<? extends T> fallback) {
		return ServiceLoader.load(c, Services.class.getClassLoader()).findFirst().orElseGet(() -> {
			if (fallback == null) {
				throw new IllegalStateException("no " + c.getName() + " for this loader");
			}
			return fallback.get();
		});
	}
}
