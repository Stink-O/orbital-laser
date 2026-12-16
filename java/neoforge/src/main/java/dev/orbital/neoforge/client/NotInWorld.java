package dev.orbital.neoforge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The Mods list's Config button outside a world: the settings are on the laser wheel, in a world. */
final class NotInWorld extends Screen {
	private final Screen parent;

	NotInWorld(Screen parent) {
		super(Component.literal("Orbital Laser"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 100, height / 2 + 30, 200, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
		super.extractRenderState(g, mx, my, a);
		g.centeredText(font, title, width / 2, height / 2 - 30, 0xFFFFFFFF);
		g.centeredText(font, Component.literal("Every setting is on the laser wheel: in a world, hold the Orbital Override and press R"),
				width / 2, height / 2 - 10, 0xFFB0B0B0);
		g.centeredText(font, Component.literal("(/orbital give gives it; the key is under Options > Controls)"), width / 2, height / 2 + 4, 0xFFB0B0B0);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}
}
