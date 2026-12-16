package dev.orbital.orrery;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Who is owed which chunk of the saved copy, and in what order (job W2): the server's bookkeeping, as plain Java so that a viewer who walks,
 * who joins late, a chunk changed twice and the sending budget are tested without a game ({@code OrCopySchedTest}).
 *
 * <p>Every chunk of the copy ({@link OrCopyPlan#initial}, and any chunk further out that changes) has a <i>version</i>: 1 at the start, one
 * more for each change ({@link #changed}). A viewer is owed a chunk when it is not one they have for real ({@code tracked}: it is in their
 * view and sent) and the version they were last sent is older than the chunk's. {@link #review} works that out (the server asks every few
 * ticks), {@link #take} hands out at most a budget of keys a tick in the order they were owed, the nearest to the viewer first, and
 * {@link #sent} records what went. A chunk that comes into a viewer's view is forgotten for them (the real one replaces the copy, and
 * what the copy held is stale by the time it leaves their view again), so when it leaves, it is owed again.
 *
 * <p>One a strike, server thread only.
 */
public final class OrCopySched<V> {
	private final long[] initial;
	private final Long2IntOpenHashMap version = new Long2IntOpenHashMap();
	/** The chunks beyond the initial set that have changed, which the copy now covers. */
	private final LongOpenHashSet extra = new LongOpenHashSet();
	private final Map<V, State> states = new HashMap<>();

	private static final class State {
		/** Chunk -> the version of it the viewer was last sent (absent: none, or they have it for real). */
		final Long2IntOpenHashMap sent = new Long2IntOpenHashMap();
		/** The tick each chunk was last sent at (see {@link #review}'s `minGap`). */
		final Long2IntOpenHashMap sentTick = new Long2IntOpenHashMap();
		/** What is owed, in order, and the same as a set. */
		final LongArrayList queue = new LongArrayList();
		int head;
		final LongOpenHashSet queued = new LongOpenHashSet();
		boolean reviewed;
	}

	private final LongOpenHashSet inInitial = new LongOpenHashSet();

	public OrCopySched(long[] initial) {
		this.initial = initial;
		inInitial.addAll(java.util.Arrays.stream(initial).boxed().toList());
		this.version.defaultReturnValue(1);
	}

	/** A chunk of the strike's land changed (it went out to the players who see it, whole). Chunks the copy does not cover are left out. */
	public void changed(long key, double px, double pz) {
		if (!OrCopyPlan.covers(OrCopyPlan.keyX(key), OrCopyPlan.keyZ(key), px, pz)) {
			return;
		}
		version.put(key, version.get(key) + 1);
		extra.add(key);
	}

	public int version(long key) {
		return version.get(key);
	}

	/** The viewers' states are dropped (a viewer who left, or whose connection is another one). */
	public void forget(V viewer) {
		states.remove(viewer);
	}

	/**
	 * What {@code viewer} is owed now: the chunks they do not have for real whose copy they were not sent, or were sent at an older version.
	 * The first review of a viewer orders them nearest to (vx, vz) first; later ones append.
	 */
	public void review(V viewer, java.util.function.LongPredicate tracked, double vx, double vz) {
		review(viewer, tracked, vx, vz, 0, 0);
	}

	/**
	 * As {@link #review(Object, java.util.function.LongPredicate, double, double)}; a chunk the viewer already holds a copy of, changed again, is owed
	 * only {@code minGap} ticks after it was last sent (at tick {@code now}): a strike changes the land of its disc all the time (rubble landing, trees
	 * falling) and a copy sent for each change was seven times what the viewer needs, who sees the copy only as it is when they look. 0: at once.
	 */
	public void review(V viewer, java.util.function.LongPredicate tracked, double vx, double vz, int now, int minGap) {
		State st = states.computeIfAbsent(viewer, v -> new State());
		LongArrayList fresh = new LongArrayList();
		for (long key : initial) {
			consider(st, key, tracked, fresh, now, minGap);
		}
		for (long key : extra) {
			if (!inInitial.contains(key)) {
				consider(st, key, tracked, fresh, now, minGap);
			}
		}
		if (!st.reviewed && fresh.size() > 1) {
			List<Long> sorted = new ArrayList<>(fresh.size());
			for (long k : fresh) {
				sorted.add(k);
			}
			sorted.sort((a, b) -> Double.compare(centre(a, vx, vz), centre(b, vx, vz)));
			fresh.clear();
			for (long k : sorted) {
				fresh.add(k);
			}
		}
		st.reviewed = true;
		for (long k : fresh) {
			st.queue.add(k);
			st.queued.add(k);
		}
	}

	private void consider(State st, long key, java.util.function.LongPredicate tracked, LongArrayList fresh, int now, int minGap) {
		if (tracked.test(key)) {
			st.sent.remove(key);
			st.sentTick.remove(key);
			return;
		}
		if (st.queued.contains(key)) {
			return;
		}
		int had = st.sent.getOrDefault(key, 0);
		if (had < version.get(key)) {
			if (had > 0 && minGap > 0 && now - st.sentTick.get(key) < minGap) {
				return; // (held for a moment: it is looked at again at the next review)
			}
			fresh.add(key);
		}
	}

	private static double centre(long k, double vx, double vz) {
		return Math.hypot(OrCopyPlan.keyX(k) * 16.0 + 8.0 - vx, OrCopyPlan.keyZ(k) * 16.0 + 8.0 - vz);
	}

	/** Up to {@code max} keys the viewer is owed, taken off their queue (put back with {@link #retry} when they cannot be built yet). */
	public long[] take(V viewer, int max) {
		State st = states.get(viewer);
		if (st == null) {
			return new long[0];
		}
		int n = Math.min(max, st.queue.size() - st.head);
		long[] out = new long[Math.max(n, 0)];
		for (int i = 0; i < out.length; i++) {
			long k = st.queue.getLong(st.head++);
			st.queued.remove(k);
			out[i] = k;
		}
		if (st.head > 512 && st.head * 2 > st.queue.size()) {
			st.queue.removeElements(0, st.head);
			st.head = 0;
		}
		return out;
	}

	/** {@code key} could not be sent now (its chunk is not loaded): owed again, last. */
	public void retry(V viewer, long key) {
		State st = states.get(viewer);
		if (st != null && st.queued.add(key)) {
			st.queue.add(key);
		}
	}

	/** {@code key} went out to the viewer at {@code ver}. */
	public void sent(V viewer, long key, int ver) {
		sent(viewer, key, ver, 0);
	}

	/** {@code key} went out to the viewer at {@code ver}, at tick {@code now}. */
	public void sent(V viewer, long key, int ver, int now) {
		State st = states.get(viewer);
		if (st != null) {
			st.sent.put(key, ver);
			st.sentTick.put(key, now);
		}
	}

	/** How many chunks the viewer is owed and not yet sent. */
	public int owed(V viewer) {
		State st = states.get(viewer);
		return st == null ? 0 : st.queue.size() - st.head;
	}

	/** How many chunks are owed to anyone. */
	public int owedAll() {
		int n = 0;
		for (State st : states.values()) {
			n += st.queue.size() - st.head;
		}
		return n;
	}

	/** How many chunks the viewer holds a copy of (sent, and not since taken into their view). */
	public int held(V viewer) {
		State st = states.get(viewer);
		return st == null ? 0 : st.sent.size();
	}

	/** For the tests: the version the viewer was last sent of a chunk (0: none). */
	public int sentVersion(V viewer, long key) {
		State st = states.get(viewer);
		return st == null ? 0 : st.sent.getOrDefault(key, 0);
	}
}
