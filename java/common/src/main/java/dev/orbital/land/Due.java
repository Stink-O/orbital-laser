package dev.orbital.land;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Edits sorted into the ticks they go in at (rod.rs's `Due`, which sixstars.rs and fold_land.rs share and nuke.rs and
 * convergence.rs copy): a felled tree's logs, the rubble, what lands once the wave has swept its ground. `get(t)` is the edit of
 * the tick t falls in (rounded up); `push` hands every one to the plan at its tick; the Fold gathers them past a chunk's cut and
 * hands them over a tick at a time (`flush`).
 */
public final class Due {
	private final TreeMap<Integer, Blocks> map = new TreeMap<>();

	/** The edit of the tick strike second `t` falls in. */
	public Blocks get(float t) {
		return map.computeIfAbsent((int) Math.ceil(t / 0.05f), k -> new Blocks());
	}

	/** Every edit with runs handed to the plan at its tick. */
	public void push(Plan q) {
		map.forEach((k, b) -> {
			if (!b.runs.isEmpty()) {
				q.act((float) k * 0.05f, new Plan.Edit(b));
			}
		});
	}

	/** What is gathered for the ticks before `tick`, handed to the plan (clear of the player, as they were made) and let go. */
	public void flush(Plan q, int tick) {
		NavigableMap<Integer, Blocks> ready = map.headMap(tick, false);
		for (Map.Entry<Integer, Blocks> e : ready.entrySet()) {
			e.getValue().clearOfPlayer = true;
			if (!e.getValue().runs.isEmpty()) {
				q.act((float) e.getKey() * 0.05f, new Plan.Edit(e.getValue()));
			}
		}
		ready.clear();
	}
}
