package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * The camera's turn for what is drawn after the level is over (under an Iris shader pack, at the head of {@code GameRenderer.render3dHud}).
 * LevelRenderer.render puts it on the model view stack and takes it off again as it ends, the projection stays: without it, blocks
 * drawn there stand still in the picture's axes whichever way the player looks (2026-12-25: the Naughty List's presents, the Orrery's
 * boxes and the thrown blocks, all to the wrong side under a pack).
 */
public final class LateView {
	private LateView() {}

	/** `draw` with the camera's turn on the stack. */
	public static void with(Matrix4f viewRotation, Runnable draw) {
		Matrix4fStack stack = RenderSystem.getModelViewStack();
		stack.pushMatrix();
		try {
			stack.mul(viewRotation);
			draw.run();
		} finally {
			stack.popMatrix();
		}
	}
}
