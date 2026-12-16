package dev.orbital.tsunami;

import dev.orbital.CarryLink;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Plays the Tsunami's surge (`TsSurge`) on the firer each server tick, as lib.rs's `surge_tick` does: the strike's clock, their
 * feet (where the moves already sent will leave them: `CarryLink.feet`) and yaw and whether the game has them flying go in, and
 * what comes out goes to their client through `CarryLink` or is run as a command. A sneak held half a second is a deliberate
 * break-free (the game's decision in the Rust: counted here on the server, which knows the sneak, and on their client, which lets
 * go at once and says so).
 */
public final class TsCarrier {
	/** Sneak held this many ticks (half a second) lets go. */
	private static final int BREAK_FREE_TICKS = 10;

	private final ServerPlayer player;
	private final TsSurge surge;
	private int sneak;
	private boolean carrying;
	private boolean over;
	/** Whether the view turns and sways with them (the Rust's `carry_turn`: `/orbital carryview turn|still`, on by default). */
	private final boolean turn; // [features hook]

	public TsCarrier(ServerPlayer player, TsGeo geo) {
		this.player = player;
		this.surge = new TsSurge(geo);
		this.turn = dev.orbital.Settings.of(player.getUUID()).carryTurn; // [features hook] /orbital carryview
	}

	/** One tick, the strike `t` seconds in; `run` runs a command as the player. */
	public void tick(double t, Consumer<String> run) {
		if (over || player.isSpectator() || player.isRemoved()) {
			return;
		}
		if (surge.over(t)) {
			// (still held as the strike ends: set down, as the water does, not left flying)
			float[] v = surge.lifted() ? surge.setDown() : null;
			end(v);
			over = true;
			return;
		}
		sneak = player.isShiftKeyDown() ? sneak + 1 : 0;
		CarryLink link = CarryLink.of(player);
		TsSurge.Tick o = surge.tick(t, CarryLink.feet(player), player.getYRot(), sneak < BREAK_FREE_TICKS && !link.clientFree(),
				player.getAbilities().flying, turn);
		for (String c : o.cmds) {
			run.accept(c);
		}
		if (o.throwV != null) {
			end(o.throwV);
		} else if (o.carry != null) {
			link.move(o.carry[0], o.carry[1], o.carry[2], o.turn);
			carrying = true;
		} else if (carrying) {
			// (broken free, or put down with no throw: a player who may fly goes back into flight)
			link.end(null);
			carrying = false;
		}
	}

	/** The carry ends: with a throw (what the game lets them go with, out of flight), or into flight. */
	private void end(float[] throwV) {
		if (carrying || throwV != null) {
			CarryLink.of(player).end(throwV);
		}
		carrying = false;
	}

	/** /orbital stop: whatever carries them lets go. */
	public void stop() {
		over = true;
		end(null);
	}
}
