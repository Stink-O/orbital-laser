package dev.orbital.api;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where other mods register their listeners (see the package's documentation). */
public final class OrbitalLaserApi {
	private OrbitalLaserApi() {}

	private static final Logger LOG = LoggerFactory.getLogger("orbitallaser");
	private static final List<AllowFire> ALLOW = new CopyOnWriteArrayList<>();
	private static final List<Consumer<Fired>> FIRED = new CopyOnWriteArrayList<>();
	private static final List<Consumer<Finished>> FINISHED = new CopyOnWriteArrayList<>();

	/** A strike that has started: its firer, laser key, target block (in `level`), whether it changes the land, and its id. */
	public record Fired(ServerPlayer player, ServerLevel level, String laser, BlockPos target, boolean terrain, int strike) {}

	/**
	 * A strike that is over: who fired it (their id: they may have left), its laser, target and id, and whether it was stopped
	 * ({@code /orbital stop}, STOP STRIKE) rather than run its course (the land it changed all in).
	 */
	public record Finished(UUID player, ServerLevel level, String laser, BlockPos target, int strike, boolean stopped) {}

	/** Asked before every strike: DENY from any listener refuses it, else NO_TERRAIN from any makes it light and sound only. */
	public static void allowFire(AllowFire listener) {
		ALLOW.add(listener);
	}

	/** Told when a strike starts. */
	public static void onFired(Consumer<Fired> listener) {
		FIRED.add(listener);
	}

	/** Told when a strike is over. */
	public static void onFinished(Consumer<Finished> listener) {
		FINISHED.add(listener);
	}

	// ---- called by Orbital Laser itself, not for other mods ----

	/** The listeners' answer: DENY if any denies, else NO_TERRAIN if any asks for it (only asked when `terrain`), else ALLOW. */
	public static AllowFire.Result ask(ServerPlayer player, String laser, BlockPos target, boolean terrain) {
		AllowFire.Result out = AllowFire.Result.ALLOW;
		for (AllowFire l : ALLOW) {
			AllowFire.Result r;
			try {
				r = l.allowFire(player, laser, target, terrain);
			} catch (RuntimeException ex) {
				LOG.warn("orbital: an AllowFire listener threw: passed over", ex);
				continue;
			}
			if (r == AllowFire.Result.DENY) {
				return r;
			}
			if (r == AllowFire.Result.NO_TERRAIN && terrain) {
				out = r;
			}
		}
		return out;
	}

	public static void fired(Fired e) {
		tell(FIRED, e);
	}

	public static void finished(Finished e) {
		tell(FINISHED, e);
	}

	private static <T> void tell(List<Consumer<T>> to, T e) {
		for (Consumer<T> l : to) {
			try {
				l.accept(e);
			} catch (RuntimeException ex) {
				LOG.warn("orbital: a listener threw: passed over", ex);
			}
		}
	}
}
