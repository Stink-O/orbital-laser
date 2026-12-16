package dev.orbital.platform;

import com.mojang.brigadier.CommandDispatcher;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * The server-side events the mod listens to. The common code adds its listeners here; each loader's layer fires them from its
 * own events (Fabric: `dev.orbital.fabric.OrbitalFabric`; NeoForge: `dev.orbital.neoforge.OrbitalNeoForge`).
 */
public final class Events {
	private Events() {}

	/** At the start of every server tick (Fabric's ServerTickEvents.START_SERVER_TICK). */
	public static final Hook<Consumer<MinecraftServer>> SERVER_TICK_START = new Hook<>();
	/** At the end of every server tick (END_SERVER_TICK). */
	public static final Hook<Consumer<MinecraftServer>> SERVER_TICK_END = new Hook<>();
	/** The server has stopped (ServerLifecycleEvents.SERVER_STOPPED). */
	public static final Hook<Consumer<MinecraftServer>> SERVER_STOPPED = new Hook<>();
	/** [forceload] The server is stopping, before it saves (ServerLifecycleEvents.SERVER_STOPPING). */
	public static final Hook<Consumer<MinecraftServer>> SERVER_STOPPING = new Hook<>();
	/** [forceload] A server level was loaded, before its saved chunk tickets are put back (ServerLevelEvents.LOAD). */
	public static final Hook<Consumer<ServerLevel>> LEVEL_LOAD = new Hook<>();
	/** An entity was loaded into a server level (ServerEntityEvents.ENTITY_LOAD). */
	public static final Hook<BiConsumer<Entity, ServerLevel>> ENTITY_LOAD = new Hook<>();
	/** An entity left a server level (ENTITY_UNLOAD). */
	public static final Hook<BiConsumer<Entity, ServerLevel>> ENTITY_UNLOAD = new Hook<>();
	/** A player left the server (ServerPlayConnectionEvents.DISCONNECT). */
	public static final Hook<Consumer<ServerPlayer>> PLAYER_LEFT = new Hook<>();
	/** The server's commands are being registered (CommandRegistrationCallback). */
	public static final Hook<CommandsListener> COMMANDS = new Hook<>();

	@FunctionalInterface
	public interface CommandsListener {
		void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection);
	}
}
