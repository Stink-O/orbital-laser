package dev.orbital.client;

import dev.orbital.CarryFollow;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.CarryNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/**
 * A carry on the player's own client (the fork's `world.carry-player`, as Horizon's `MotionWorld::carry_step` makes it): the
 * Tsunami's surge, the Hurricane's wind, the World Eater's swallow, the Unloading's void, the Earthquake's walk.
 *
 * <p>Each tick the carry's move is made in the player's own tick in place of their own movement (`PlayerTravelMixin`: the game's
 * `travel` left out, so no walking, gravity, drag, water's push or glide is added), through the game's collision move, before the
 * tick's position goes to the server, and the frames draw it smoothly between ticks as any movement; their view turned by the
 * tick's turn (the game's own view is drawn between ticks too, so the turn is spread over the frames). Out of creative flight and
 * any glide, not swimming, their fall distance kept at nothing. The moves come from the server one a server tick and are made one
 * a client tick in order (`CarryFollow`: a guess for one late, the difference when it comes), and the client answers each tick
 * with where they left the player (`CarryNet.Ack`), which the server works the next move out from.
 *
 * <p>Only a deliberate break-free lets go: sneak held half a second (ten ticks running), as Horizon has it. It lets go at once,
 * with a little of the carry's motion, a creative player back into flight, and the server is told. Let go by the carry (END_FLY)
 * the same; thrown (END, or a push while carried: Horizon's `CarryState::throw`), with exactly the throw, out of flight. A spectator
 * is never carried.
 */
public final class CarryClient {
	private CarryClient() {}

	/** Sneak held this many ticks running breaks free (Horizon's CARRY_BREAK_TICKS), and the most of the motion kept across (CARRY_KEEP). */
	private static final int BREAK_TICKS = 10;
	private static final double KEEP = 0.45;

	private static final CarryFollow FOLLOW = new CarryFollow();
	/** Pushes while carried: the throw to let go with (Horizon's CarryState::throw). */
	private static Vec3 thrown;
	private static int sneak;
	/** Whether this tick's travel made the carry (else the end of the tick checks it is not stuck). */
	private static boolean steppedThisTick;
	private static int stuck;
	/** The last step, for the trace (`tools/mcctl.py carrytrace`). */
	static CarryFollow.Step lastStep;

	static void register() {
		ClientPlatform.CLIENT.receive(CarryNet.Carry.TYPE, payload -> {
			LocalPlayer p = Minecraft.getInstance().player;
			if (p == null) {
				return;
			}
			CarryFollow.Entry e = new CarryFollow.Entry(payload.seq(), payload.x(), payload.y(), payload.z(), payload.turn(), payload.mode());
			boolean free = FOLLOW.free();
			if (!FOLLOW.receive(e)) {
				if (e.mode() == CarryFollow.MOVE && free) {
					// (broken free: the server told again, at once)
					ack(p, payload.seq(), p.getX(), p.getY(), p.getZ(), true);
				} else if (e.mode() == CarryFollow.END && !free) {
					// (a throw with no carry on: a push, as Horizon's push-player is when no carry holds them)
					push(p, payload.x(), payload.y(), payload.z());
				}
			}
		});
		ClientEvents.TICK_START.register(mc -> steppedThisTick = false);
		ClientEvents.TICK_END.register(mc -> {
			LocalPlayer p = mc.player;
			if (p == null) {
				clear();
				return;
			}
			FOLLOW.tickFree();
			if (FOLLOW.carrying() && !steppedThisTick) {
				// (no travel this tick: riding, the world not in yet; the moves keep, up to the time the carry is taken as lost)
				if (++stuck > CarryFollow.LOST) {
					letGo(p, null);
				}
			} else {
				stuck = 0;
			}
		});
		ClientEvents.DISCONNECT.register(mc -> clear());
		CarryTrace.register();
	}

	/** Everything forgotten (left the world). */
	private static void clear() {
		FOLLOW.clear();
		thrown = null;
		sneak = 0;
		stuck = 0;
	}

	/** Whether a carry holds the player now (the follow camera and the trace ask). */
	public static boolean carrying() {
		return FOLLOW.carrying();
	}

	/**
	 * A push from the server (`Net.Push`, the fork's push-player): while a carry holds them it is kept as the throw they are let
	 * go with (Horizon: a push while carried is its throw). True if taken here.
	 */
	public static boolean absorb(float x, float y, float z) {
		if (!FOLLOW.carrying()) {
			return false;
		}
		thrown = (thrown == null ? Vec3.ZERO : thrown).add(x, y, z);
		return true;
	}

	/**
	 * The player's travel this tick (`PlayerTravelMixin`, before the game's own): true when a carry made their move in its place.
	 */
	public static boolean travel(LocalPlayer p) {
		if (!FOLLOW.carrying()) {
			sneak = 0;
			return false;
		}
		steppedThisTick = true;
		if (p.isSpectator()) {
			FOLLOW.breakFree();
			ack(p, FOLLOW.ackSeq(), p.getX(), p.getY(), p.getZ(), true);
			thrown = null;
			return false;
		}
		// (a deliberate break-free: sneak held half a second; a tap, a jump or a double jump does nothing while carried)
		sneak = p.input.keyPresses.shift() ? sneak + 1 : 0;
		if (sneak >= BREAK_TICKS) {
			sneak = 0;
			int seq = FOLLOW.ackSeq();
			FOLLOW.breakFree();
			release(p, null);
			ack(p, seq, p.getX(), p.getY(), p.getZ(), true);
			return false;
		}
		CarryFollow.Step s = FOLLOW.tick();
		lastStep = s;
		if (s.end != null) {
			// (let go: and their own movement this tick, as Horizon's tick runs the normal one once no carry is asked)
			if (s.x != 0.0 || s.y != 0.0 || s.z != 0.0) {
				p.move(MoverType.SELF, new Vec3(s.x, s.y, s.z));
			}
			letGo(p, s.end);
			return false;
		}
		if (FOLLOW.lost()) {
			letGo(p, null);
			return false;
		}
		// (held: out of creative flight and any glide, whatever the keys or the server said; not swimming, stood up)
		if (p.getAbilities().flying) {
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
		}
		if (p.isFallFlying()) {
			p.stopFallFlying();
		}
		p.setSwimming(false);
		Vec3 v = new Vec3(s.x, s.y, s.z);
		p.fallDistance = 0.0;
		// (held still while waiting: no gravity, no drift)
		p.setDeltaMovement(v);
		if (s.x != 0.0 || s.y != 0.0 || s.z != 0.0) {
			p.move(MoverType.SELF, v);
		}
		p.fallDistance = 0.0;
		if (s.turn != 0.0) {
			// (the view's own turn is drawn between ticks, so this turn is spread over the tick's frames as Horizon spreads it)
			p.setYRot(p.getYRot() + (float) s.turn);
		}
		double[] g = FOLLOW.guessed();
		ack(p, FOLLOW.ackSeq(), p.getX() - g[0], p.getY() - g[1], p.getZ() - g[2], false);
		return true;
	}

	private static void letGo(LocalPlayer p, CarryFollow.Entry end) {
		FOLLOW.reset();
		sneak = 0;
		Vec3 t = thrown;
		thrown = null;
		if (end != null && end.mode() == CarryFollow.END) {
			t = (t == null ? Vec3.ZERO : t).add(end.x(), end.y(), end.z());
		}
		release(p, t);
	}

	/**
	 * Let go (Horizon's `carry_step` with no carry asked): thrown with exactly `t` out of flight; with none, a little of the carry's
	 * motion kept (`carry_release`: at most KEEP blocks a tick across, a gentle drift up or down), back into creative flight when
	 * they may fly and are off the ground. Their fall distance nothing either way.
	 */
	private static void release(LocalPlayer p, Vec3 t) {
		p.fallDistance = 0.0;
		if (t != null) {
			p.setDeltaMovement(t);
			if (p.getAbilities().flying) {
				p.getAbilities().flying = false;
				p.onUpdateAbilities();
			}
			p.setOnGround(false);
			return;
		}
		Vec3 v = p.getDeltaMovement();
		double across = Math.hypot(v.x, v.z);
		double k = across * 0.35 > KEEP ? KEEP / across : 0.35;
		p.setDeltaMovement(v.x * k, Math.max(-0.3, Math.min(0.1, v.y * 0.3)), v.z * k);
		if (p.getAbilities().mayfly && !p.onGround() && !p.isSpectator() && !p.getAbilities().flying) {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		}
	}

	private static void push(LocalPlayer p, float x, float y, float z) {
		if (p.isSpectator()) {
			return;
		}
		p.setDeltaMovement(p.getDeltaMovement().add(x, y, z));
		if (y > 0f) {
			p.setOnGround(false);
		}
	}

	private static void ack(LocalPlayer p, int seq, double x, double y, double z, boolean free) {
		if (ClientPlatform.CLIENT.canSend(CarryNet.Ack.TYPE)) {
			ClientPlatform.CLIENT.send(new CarryNet.Ack(seq, x, y, z, free));
		}
	}
}
