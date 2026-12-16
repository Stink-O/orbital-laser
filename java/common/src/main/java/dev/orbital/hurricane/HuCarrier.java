package dev.orbital.hurricane;

import dev.orbital.CarryLink;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Plays the Hurricane's carry (`HuCarry`) on the firer each server tick, as lib.rs's `carry_tick` does: the strike's clock, their
 * feet (where the moves already sent will leave them: `CarryLink.feet`) and whether the game has them flying go in, and what
 * comes out goes to their client through `CarryLink` or is run as a command (the sounds, as `playsound ... master @s ~ ~ ~`,
 * which `Strike` plays following the player). A sneak held half a second is a deliberate break-free (the game's decision in the
 * Rust: counted here on the server, which knows the sneak, and on their client, which lets go at once and says so).
 */
public final class HuCarrier {
	/** Sneak held this many ticks (half a second) lets go. */
	private static final int BREAK_FREE_TICKS = 10;

	private final ServerPlayer player;
	private final HuCarry carry;
	private int sneak;
	private boolean carrying;
	private boolean over;
	/** Whether the view turns and sways with them (the Rust's `carry_turn`: `/orbital carryview turn|still`, on by default). */
	private final boolean turn; // [features hook]

	public HuCarrier(ServerPlayer player, double[] middle) {
		this.player = player;
		this.carry = new HuCarry(middle);
		this.turn = dev.orbital.Settings.of(player.getUUID()).carryTurn; // [features hook] /orbital carryview
	}

	/** One tick, the strike `t` seconds in; `run` runs a command as the player. */
	public void tick(double t, Consumer<String> run) {
		if (over || player.isSpectator() || player.isRemoved()) {
			return;
		}
		if (carry.over(t)) {
			over = true;
			return;
		}
		sneak = player.isShiftKeyDown() ? sneak + 1 : 0;
		CarryLink link = CarryLink.of(player);
		HuCarry.Tick o = carry.tick(t, CarryLink.feet(player), sneak < BREAK_FREE_TICKS && !link.clientFree(), player.getAbilities().flying, turn);
		if (o.throwV != null) {
			// (thrown: a push while carried is the throw the game lets them go with as the carry stops)
			end(o.throwV);
		} else if (o.carry != null) {
			link.move(o.carry[0], o.carry[1], o.carry[2], o.turn);
			carrying = true;
		} else if (carrying) {
			// (broken free: a player who may fly goes back into flight)
			link.end(null);
			carrying = false;
		}
		for (String c : o.cmds) {
			run.accept(c);
		}
		for (HuCarry.Sound s : o.sounds) {
			run.accept("playsound " + s.event() + " master @s ~ ~ ~ " + HuUtil.num(Math.min(s.volume(), 1.0f)) + " " + String.format(Locale.ROOT, "%.2f", s.pitch()));
		}
	}

	/** The carry ends with a throw (what the game lets them go with, out of flight). */
	private void end(float[] throwV) {
		CarryLink.of(player).end(throwV);
		carrying = false;
	}

	/** /orbital stop: whatever carries them lets go. */
	public void stop() {
		over = true;
		if (carrying) {
			CarryLink.of(player).end(null);
			carrying = false;
		}
	}
}
