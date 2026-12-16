package dev.orbital.orrery;

import dev.orbital.Blocks;
import dev.orbital.Log;
import dev.orbital.OrbitalMod;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What keeps the Orrery's wreck running once its strike has ended (lib.rs's {@code wreck_tick}, or_wreck.rs's {@code LIVE} and {@code
 * clear}): the one {@link OrWreck.Wreck} of each world, ticked on the server's own tick ({@code OrbitalMod}: {@code SERVER_TICK_END}), and
 * everything a tick of it asks carried out ({@link OrWreck.Out}: the repaints as block edits, the particles as commands, the sounds,
 * the shake, the gears' boxes to the players of the world).
 *
 * <p>One wreck a world, as the Rust's one wreck: another Orrery strike in the same world replaces it ({@link #begin}), the gears it
 * has out laid down again where they stop. It ends, tidied the same way, on {@code /orbital stop} ({@link #stopAll}, {@link #stoppedBy}: an
 * op's stop ends every wreck, another player's only their own), when the server stops ({@link #clearAll}), and by itself once it has
 * cooled right through and its run, if it had one, is over ({@link OrWreck.Wreck#done}). Nothing is saved: what is kept is in memory
 * only, and the blocks the star is made of are the world's own. With no wreck the tick returns at once.
 *
 * <p>No state is shared between players: a wreck knows the player who fired it (so that player's own stop can end it), and each
 * player of its world is told the gears' state on their own ({@code told}): one who comes into the world is given the gears at once,
 * one who leaves is forgotten.
 *
 * <p><b>Owner: package B.</b> The game's part is {@link LevelSite}; the registry itself takes a {@link Site} so it is tested without a game.
 */
public final class OrWrecks {
	/** The registry of this game's server (a server, or a client's own in single player, never meet in it: a wreck of another server is dropped). */
	public static final OrWrecks SERVER = new OrWrecks();

	/** What the registry asks of a world. */
	public interface Site {
		/** The server it is of (compared by identity). */
		Object server();

		String dimension();

		/** Whether the chunk of the column (x, z) is loaded. */
		boolean loaded(int x, int z);

		/** Whether the block {@code block} (its id) is at (x, y, z) and, if so, whether it is on: only asked of a loaded chunk. */
		OrWreck.Sense sense(int x, int y, int z, String block);

		/** Blocks to go into the world as the strike's edits do, for {@code owner} (its waiting edits are dropped by {@link #flush}). */
		void edit(Blocks blocks, Object owner);

		/** {@code owner}'s edits that wait and need not be made are dropped, those marked {@code cleanup} go in at once. */
		void flush(Object owner);

		void commands(List<String> commands);

		void sound(OrWreck.Snd sound);

		/** The ground shaken: each player of the world feels it less the further they are. */
		void shake(OrWreck.Shake shake);

		/** The players now in this world. */
		List<UUID> players();

		/** A packet to one of them; not sent to a client that does not take it. */
		void send(UUID player, CustomPacketPayload packet);
	}

	private static final class Kept {
		final Site site;
		final UUID owner;
		final OrWreck.Wreck wreck;
		/** The players the gears' state has been told to. */
		final Set<UUID> told = new HashSet<>();

		Kept(Site site, UUID owner, OrWreck.Wreck wreck) {
			this.site = site;
			this.owner = owner;
			this.wreck = wreck;
		}
	}

	private final List<Kept> kept = new ArrayList<>();

	/** How many wrecks are kept. */
	public int count() {
		return kept.size();
	}

	/** Whether the world of {@code site} has a wreck. */
	/** TEST SUPPORT: where the first kept wreck's marked block stands (world x, y, z), or null with none kept: a test that drives the wreck's run reads it. */
	public int[] markOfFirst() {
		return kept.isEmpty() ? null : kept.get(0).wreck.markAt();
	}

	public boolean has(Site site) {
		for (Kept k : kept) {
			if (k.site.equals(site)) {
				return true;
			}
		}
		return false;
	}

	/** The wreck is in the world (armed at the swap): it runs from now. The one this world had goes. */
	public void keep(Site site, UUID owner, OrWreck.Wreck wreck) {
		begin(site);
		kept.add(new Kept(site, owner, wreck));
		Log.detail(OrbitalMod.LOGGER, "orrery: the wreck kept ({} patches, {} gears)", wreck.patches.size(), wreck.spins.size());
	}

	/** Another Orrery begins in this world (or the world's wreck is to go): the wreck there ends, its gears laid down again where they stop. */
	public void begin(Site site) {
		for (Iterator<Kept> it = kept.iterator(); it.hasNext();) {
			Kept k = it.next();
			if (k.site.equals(site)) {
				it.remove();
				end(k, true);
			}
		}
	}

	/** {@code /orbital stop} of an op or the console: every wreck ends. */
	public void stopAll() {
		List<Kept> all = new ArrayList<>(kept);
		kept.clear();
		for (Kept k : all) {
			end(k, true);
		}
	}

	/** {@code /orbital stop} of a player who is not an op: the wrecks of their own strikes end. */
	public void stoppedBy(UUID player) {
		for (Iterator<Kept> it = kept.iterator(); it.hasNext();) {
			Kept k = it.next();
			if (k.owner.equals(player)) {
				it.remove();
				end(k, true);
			}
		}
	}

	/** The server is stopping: every wreck is ended and forgotten. */
	public void clearAll() {
		stopAll();
	}

	/** A wreck ended: what is out is laid down, the gears' boxes put away for the players told of them, what waits for a tick is dropped. */
	private void end(Kept k, boolean tidy) {
		try {
			OrWreck.Wreck w = k.wreck;
			if (tidy) {
				List<Blocks> relays = w.relays();
				for (Blocks b : relays) {
					b.cleanup = true;
					k.site.edit(b, k);
				}
				k.site.flush(k);
				if (w.boxed()) {
					OrNet.Gears none = OrNet.Gears.none(w.gearsAnchor());
					for (UUID p : k.told) {
						k.site.send(p, none);
					}
				}
			}
		} catch (RuntimeException ex) {
			OrbitalMod.LOGGER.warn("orrery: ending the wreck", ex);
		}
		k.told.clear();
	}

	/** The server's tick (Events.SERVER_TICK_END): each wreck of {@code server} a tick on. */
	public void tick(Object server) {
		if (kept.isEmpty()) {
			return;
		}
		for (Iterator<Kept> it = kept.iterator(); it.hasNext();) {
			Kept k = it.next();
			if (k.site.server() != server) {
				// (a world closed and another opened in this game without the stop being seen)
				it.remove();
				continue;
			}
			try {
				if (step(k)) {
					it.remove();
					end(k, false);
				}
			} catch (RuntimeException ex) {
				OrbitalMod.LOGGER.warn("orrery: a tick of the wreck", ex);
				it.remove();
				end(k, true);
			}
		}
	}

	/** One tick of one wreck; true: it has nothing left to do. */
	private boolean step(Kept k) {
		OrWreck.Wreck w = k.wreck;
		Site site = k.site;
		int[] at = w.markAt();
		w.loaded = site.loaded(at[0], at[2]);
		if (w.loaded && w.wantsRead()) {
			w.see(site.sense(at[0], at[1], at[2], OrWreck.MARK_BLOCK));
		}
		OrWreck.Out o = w.tick(site.dimension());
		for (Blocks b : o.edits) {
			site.edit(b, k);
		}
		if (!o.cmds.isEmpty()) {
			site.commands(o.cmds);
		}
		for (OrWreck.Snd s : o.sounds) {
			site.sound(s);
		}
		if (o.shake != null) {
			site.shake(o.shake);
		}
		List<UUID> players = site.players();
		if (o.gears != null) {
			// (every player of the world told: the boxes given, or put away)
			OrNet.Gears g = new OrNet.Gears(o.gears.anchor(), o.gears.boxes(), o.gears.runs(), w.since());
			for (UUID p : players) {
				site.send(p, g);
			}
			k.told.clear();
			k.told.addAll(players);
		} else if (w.boxed()) {
			// (one who has just come into the world is given the gears as they are)
			OrWreck.Gears now = null;
			for (UUID p : players) {
				if (k.told.add(p)) {
					if (now == null) {
						now = w.gears();
					}
					if (now != null) {
						site.send(p, new OrNet.Gears(now.anchor(), now.boxes(), now.runs(), w.since()));
					}
				}
			}
		}
		k.told.retainAll(players);
		if (w.boxed()) {
			OrNet.Turn turn = new OrNet.Turn(w.since());
			for (UUID p : k.told) {
				site.send(p, turn);
			}
		}
		return w.done();
	}

	// ---- the game's world ---------------------------------------------------------------------------------------------------

	/** A server level as the registry's world. */
	public static final class LevelSite implements Site {
		private final net.minecraft.server.level.ServerLevel level;

		public LevelSite(net.minecraft.server.level.ServerLevel level) {
			this.level = level;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof LevelSite s && s.level == level;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(level);
		}

		@Override
		public Object server() {
			return level.getServer();
		}

		@Override
		public String dimension() {
			return level.dimension().identifier().toString();
		}

		@Override
		public boolean loaded(int x, int z) {
			return level.hasChunk(x >> 4, z >> 4);
		}

		@Override
		public OrWreck.Sense sense(int x, int y, int z, String block) {
			net.minecraft.world.level.block.state.BlockState s = level.getBlockState(new net.minecraft.core.BlockPos(x, y, z));
			if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().equals(block)) {
				return OrWreck.Sense.ABSENT;
			}
			return s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)
					&& s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED) ? OrWreck.Sense.ON : OrWreck.Sense.OFF;
		}

		@Override
		public void edit(Blocks blocks, Object owner) {
			dev.orbital.world.BlockEdits.submit(level, blocks, owner);
		}

		@Override
		public void flush(Object owner) {
			dev.orbital.world.BlockEdits.cancel(owner);
		}

		@Override
		public void commands(List<String> commands) {
			net.minecraft.server.MinecraftServer server = level.getServer();
			var src = server.createCommandSourceStack().withLevel(level).withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER)
					.withSuppressedOutput();
			for (String c : commands) {
				try {
					server.getCommands().performPrefixedCommand(src, dev.orbital.ServerRules.strikeCommand(c));
				} catch (RuntimeException ex) {
					OrbitalMod.LOGGER.warn("orrery: a command of the wreck failed: {}", c, ex);
				}
			}
		}

		@Override
		public void sound(OrWreck.Snd s) {
			var ev = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.parse(s.event()));
			if (ev.isEmpty()) {
				return;
			}
			float vol = Math.max(0.0f, Math.min(s.volume(), 16.0f));
			for (net.minecraft.server.level.ServerPlayer p : level.players()) {
				p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(ev.get(), net.minecraft.sounds.SoundSource.BLOCKS, s.at()[0], s.at()[1],
						s.at()[2], vol, s.pitch(), p.getRandom().nextLong()));
			}
		}

		@Override
		public void shake(OrWreck.Shake s) {
			for (net.minecraft.server.level.ServerPlayer p : level.players()) {
				double d = Math.sqrt(p.distanceToSqr(s.at()[0], s.at()[1], s.at()[2]));
				float strength = s.strength() * (float) (1.0 / (1.0 + d / 120.0));
				if (strength > 0.002f) {
					dev.orbital.platform.Services.PLATFORM.send(p, new dev.orbital.Net.Shake(strength, s.seconds()));
				}
			}
		}

		@Override
		public List<UUID> players() {
			List<UUID> out = new ArrayList<>();
			for (net.minecraft.server.level.ServerPlayer p : level.players()) {
				out.add(p.getUUID());
			}
			return out;
		}

		@Override
		public void send(UUID player, CustomPacketPayload packet) {
			net.minecraft.server.level.ServerPlayer p = level.getServer().getPlayerList().getPlayer(player);
			if (OrNet.CLIENT_HANDLES && p != null && dev.orbital.platform.Services.PLATFORM.canSend(p, packet.type())) {
				dev.orbital.platform.Services.PLATFORM.send(p, packet);
			}
		}
	}
}
