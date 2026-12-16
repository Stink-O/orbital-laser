package dev.orbital.platform;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * One event's listeners. A loader's layer either fires them itself (`fire`, in the order they were added: NeoForge's), or
 * forwards each one to its own event as it is added (`forward`: Fabric's, so each listener is registered with Fabric API at the
 * moment the common code adds it, exactly as when it called Fabric API itself). Added to from any thread.
 */
public final class Hook<T> {
	private final List<T> listeners = new CopyOnWriteArrayList<>();
	private volatile Consumer<T> forward;

	public synchronized void register(T listener) {
		if (forward != null) {
			forward.accept(listener);
		} else {
			listeners.add(listener);
		}
	}

	/** The loader's layer: from now on every listener goes straight to `to` (those already added first, in order). */
	public synchronized void forward(Consumer<T> to) {
		forward = to;
		for (T l : listeners) {
			to.accept(l);
		}
		listeners.clear();
	}

	/** The loader's layer: calls every listener (not forwarded ones). */
	public void fire(Consumer<? super T> call) {
		for (T l : listeners) {
			call.accept(l);
		}
	}

	public boolean isEmpty() {
		return listeners.isEmpty();
	}

	public List<T> listeners() {
		return listeners;
	}
}
