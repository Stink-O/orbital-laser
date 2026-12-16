package dev.orbital.client.platform;

import dev.orbital.platform.Hook;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The client-side events the mod listens to. The common client code adds its listeners here; each loader's layer fires them
 * from its own events (Fabric: `dev.orbital.fabric.client.OrbitalFabricClient`; NeoForge: `dev.orbital.neoforge.client.NeoClient`).
 */
public final class ClientEvents {
	private ClientEvents() {}

	/** At the start of every client tick (Fabric's ClientTickEvents.START_CLIENT_TICK). */
	public static final Hook<Consumer<Minecraft>> TICK_START = new Hook<>();
	/** At the end of every client tick (END_CLIENT_TICK). */
	public static final Hook<Consumer<Minecraft>> TICK_END = new Hook<>();
	/** The client joined a world and can send packets (ClientPlayConnectionEvents.JOIN). */
	public static final Hook<Consumer<Minecraft>> JOIN = new Hook<>();
	/** The client left a world (ClientPlayConnectionEvents.DISCONNECT). */
	public static final Hook<Consumer<Minecraft>> DISCONNECT = new Hook<>();
	/** At the end of the level's main rendering, before the hand (Fabric's LevelRenderEvents.END_MAIN). */
	public static final Hook<BiConsumer<GameRenderer, LevelRenderState>> LEVEL_END_MAIN = new Hook<>();
	/** An item is used (right-click), on either side: the first answer that is not PASS wins (Fabric's UseItemCallback). */
	public static final Hook<UseItem> USE_ITEM = new Hook<>();
	/** Drawn under everything else over the game (Fabric's HudElementRegistry.addFirst). */
	public static final Hook<HudLayer> HUD_FIRST = new Hook<>();
	/** Drawn over everything else over the game (HudElementRegistry.addLast). */
	public static final Hook<HudLayer> HUD_LAST = new Hook<>();

	@FunctionalInterface
	public interface UseItem {
		InteractionResult use(Player player, Level level, InteractionHand hand);
	}

	/** A layer of what is drawn over the game. */
	public record HudLayer(Identifier id, Draw draw) {}

	@FunctionalInterface
	public interface Draw {
		void draw(GuiGraphicsExtractor g, DeltaTracker tracker);
	}

	/** The first USE_ITEM answer that is not PASS (PASS if none). */
	public static InteractionResult useItem(Player player, Level level, InteractionHand hand) {
		for (UseItem l : USE_ITEM.listeners()) {
			InteractionResult r = l.use(player, level, hand);
			if (r != InteractionResult.PASS) {
				return r;
			}
		}
		return InteractionResult.PASS;
	}
}
