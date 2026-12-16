package dev.orbital.client.wheel;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbital.client.ClientState;
import dev.orbital.client.LodTip;
import dev.orbital.client.OrbitalClient;
import dev.orbital.client.PcCheck;
import dev.orbital.uplink.Catalog;
import dev.orbital.uplink.Geo;
import dev.orbital.uplink.Shape;
import dev.orbital.uplink.Uplink;
import dev.orbital.uplink.UplinkState.Act;
import dev.orbital.uplink.Wheel;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The laser wheel: Horizon 0.5.19's Uplink (dev.orbital.uplink, ported from the Rust mod's uplink/), on a screen of the game's.
 * This class is lib.rs's part in it that is the screen: the wheel opened on the loaded laser's class, a frame's motion and drawing,
 * what a click, a key and the scroll wheel do, and the wheel's leaving drawn over the game once a pick or Escape has handed the game
 * back.
 *
 * The shapes are drawn by client/wheel/UplinkPaint with the game's own GUI drawing; the world under it is blurred by the game's
 * menu blur (at the player's own Menu Background Blur, coming in with the wheel) and darkened, both by Uplink.veil.
 *
 * <p>In order: drawing (the backdrop, a frame, the leaving over the game: {@code overGame}, from StatusPanel) and input (mouse,
 * scroll, typing, keys, [warn] the warning card's keys). The player's settings to and from the wheel (the Ctx it shows, what each
 * {@code UplinkState.Act} changes) are client/wheel/WheelChoices; tools/mcctl.py's {@code wheel ...} is client/wheel/WheelCtl,
 * which reaches this screen's wheel through {@link #current}, {@link #point} and {@link #act}.
 * A new setting on the wheel: its field in Ctx and in {@code WheelChoices.ctx}, its Hit and Act in UplinkState, its case in
 * {@code WheelChoices.act}.
 */
public class WheelScreen extends Screen {
	/** The world under the open wheel: the game's menu blur at this share of the player's own setting, and darkened this much (lib.rs's WHEEL_BLUR, WHEEL_DIM). */
	private static final float WHEEL_BLUR = 1f, WHEEL_DIM = 0.55f;

	/** The wheel: on its screen, or leaving over the game; null when there is none. */
	private static Uplink wheel;
	private static long lastNs;
	/** A laser the wheel points at whatever the mouse does (tools/mcctl.py's `wheel point LASER`, for pictures), or null. */
	private static String pointed;
	/** This frame's shapes (made in the background's turn, drawn in the screen's), and this screen's own wheel. */
	private List<Shape> shapes = List.of();
	private final Uplink mine;

	public WheelScreen() {
		super(Component.literal("Orbital Laser"));
		// (a wheel still leaving over the game: its blur and dim go on under the new one from what is left of them)
		float lingers = wheel != null && wheel.hasLeft() ? wheel.veil() : 0f;
		LodTip.read();
		PcCheck.wheelOpened(); // (the first time, or on a new card: this PC tested, two or three seconds, offscreen)
		dev.orbital.client.CloudNote.wheelOpened(); // (the clouds note on this wheel: once a session, while clouds are on)
		pointed = null;
		wheel = Uplink.open(WheelChoices.ctx(), UplinkPaint.map(), UplinkPaint.WIDTHS);
		wheel.veilFrom(lingers);
		mine = wheel;
		lastNs = 0L;
		UiSounds.play(UiSounds.Kind.OPEN, 0.5f, 1.4f);
		UiSounds.opened();
	}

	/** Whether there is a wheel at all (on its screen or leaving): the loaded laser's mark stays away. */
	public static boolean showing() {
		return wheel != null;
	}

	/** Whether the wheel is up on its screen (it says LOADING itself, on the blade and the plate). */
	public static boolean onScreen() {
		return wheel != null && !wheel.hasLeft();
	}

	/** The game plays on under the wheel (as Horizon's, drawn over a running game): single player is not paused by it. */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** The wheel on its screen or leaving over the game, or null (client/wheel/WheelCtl). */
	public static Uplink current() {
		return wheel;
	}

	/** Points the wheel at laser `key` whatever the mouse does (tools/mcctl.py's `wheel point`), or lets the mouse have it (null). */
	public static void point(String key) {
		pointed = key;
	}

	/** What `act` asks of the wheel, carried out (client/wheel/WheelChoices.act); a pick closes this screen. */
	public void act(Act act) {
		WheelChoices.act(wheel, act, this::onClose);
	}

	/** The seconds since the wheel's last frame. */
	private static float dt() {
		long now = System.nanoTime();
		float dt = lastNs == 0L ? 0f : Math.min((now - lastNs) / 1e9f, 0.25f);
		lastNs = now;
		return dt;
	}

	// ---- drawing ----

	/** The world under it: blurred as the game's menus blur it, and darkened, by as much as has come in with the opening wheel. */
	private static void backdrop(GuiGraphicsExtractor g, float veil) {
		Minecraft mc = Minecraft.getInstance();
		int radius = Math.round(mc.options.getMenuBackgroundBlurriness() * WHEEL_BLUR * veil);
		if (radius >= 1) {
			// (the game hands its blur the player's setting once a frame, before the GUI is gathered: this frame's is the wheel's share of it)
			mc.gameRenderer.gameRenderState().optionsRenderState.menuBackgroundBlurriness = radius;
			g.blurBeforeThisStratum();
		}
		int dim = Geo.argb(WHEEL_DIM * veil, 0x000000);
		if (dim >>> 24 != 0) {
			g.fill(0, 0, g.guiWidth(), g.guiHeight(), dim);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) {
		if (wheel != mine || mine.hasLeft()) {
			shapes = List.of();
			return;
		}
		// the motion moved on and the shapes made, first: the backdrop goes by what has come of the wheel this frame
		Minecraft mc = Minecraft.getInstance();
		float cx, cy;
		if (pointed != null) {
			float[] at = wheel.bladeMiddle(Catalog.indexOf(pointed));
			cx = at == null ? Float.NaN : at[0];
			cy = at == null ? Float.NaN : at[1];
		} else {
			cx = (float) mc.mouseHandler.getScaledXPos(mc.getWindow()) - this.width / 2f;
			cy = (float) mc.mouseHandler.getScaledYPos(mc.getWindow()) - this.height / 2f;
		}
		shapes = wheel.frame(dt(), WheelChoices.ctx(), UplinkPaint.map(), cx, cy);
		UiSounds.arrived(wheel.takeArrivals()); // (the blades coming in: each one's click as it seats)
		UiSounds.hover(wheel.focus);
		UiSounds.pump();
		backdrop(g, wheel.veil());
		mc.gui.hud.extractDeferredSubtitles(); // (as every screen's background does: the subtitles over it)
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
		UplinkPaint.draw(g, shapes);
	}

	/**
	 * The wheel's leaving, drawn over the game it has handed back (from the HUD, after everything else of it): its blades shut
	 * and it fades out where its screen was, over what is left of the screen's blur and dim, which ease out with it. Gone once
	 * that is over, or at once under another screen.
	 */
	public static void overGame(GuiGraphicsExtractor g) {
		if (wheel == null || !wheel.hasLeft()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null || mc.player == null) {
			wheel = null;
			return;
		}
		List<Shape> shapes = wheel.frame(dt(), WheelChoices.ctx(), UplinkPaint.map(), Float.NaN, Float.NaN);
		UiSounds.arrived(wheel.takeArrivals());
		UiSounds.pump();
		if (wheel.finished()) {
			wheel = null;
			return;
		}
		g.nextStratum();
		backdrop(g, wheel.veil());
		g.nextStratum();
		UplinkPaint.draw(g, shapes);
	}

	/** The game closed the wheel's screen (Escape, another screen, the player dying), or a pick did: the wheel leaves over the game. */
	@Override
	public void removed() {
		if (wheel == mine && !mine.hasLeft()) {
			if (mine.picked < 0) {
				UiSounds.closed(); // (closed without a pick; a pick has its own sound)
			}
			mine.leave();
			dev.orbital.client.CloudNote.wheelClosed();
		}
		super.removed();
	}

	// ---- input ----

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (wheel == null || wheel.hasLeft()) {
			return false;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			// (a right-click: the next class; not under the settings page, nor as a pick closes the wheel)
			if (wheel.canTurn()) {
				wheel.turn(1);
				ClientState.page = wheel.group;
				ClientState.save();
				UiSounds.play(UiSounds.Kind.TURN, 0.5f, 1.2f);
			}
			return true;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		float x = (float) event.x() - this.width / 2f, y = (float) event.y() - this.height / 2f;
		String typed = wheel.typing;
		boolean seed = wheel.seedTyping;
		Act act = wheel.click(x, y, WheelChoices.ctx());
		// (a click away from a field with something typed in it sets it, as Enter does: nothing typed is lost)
		if (typed != null && (wheel.typing == null || wheel.seedTyping != seed)) {
			WheelChoices.setTyped(typed, seed, false);
		}
		act(act);
		return true;
	}

	/**
	 * The pointer moved with a button held: while the press began on the flying speed's bar, the speed follows it (the port's own;
	 * Kyle 2026-12-08: "the value should follow the mouse while the button is held").
	 */
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (wheel == null || wheel.hasLeft() || event.button() != InputConstants.MOUSE_BUTTON_LEFT || !wheel.dragging()) {
			return super.mouseDragged(event, dx, dy);
		}
		if (wheel.drag((float) event.x() - this.width / 2f) instanceof Act.Fly f) {
			WheelChoices.dragFly(f.v());
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (wheel != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			wheel.release();
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (wheel != null && !wheel.hasLeft() && wheel.scroll((float) scrollY)) {
			ClientState.page = wheel.group;
			ClientState.save();
			UiSounds.play(UiSounds.Kind.TURN, 0.5f, 1.2f);
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (wheel == null || wheel.typing == null) {
			return false;
		}
		String s = event.codepointAsString();
		wheel.typing = wheel.seedTyping ? Wheel.typeSeed(wheel.typing, s) : Wheel.typeInto(wheel.typing, s);
		return true;
	}

	private void keyTurn(int dir) {
		if (wheel.keyTurn(dir)) {
			ClientState.page = wheel.group;
			ClientState.save();
			UiSounds.play(UiSounds.Kind.TURN, 0.5f, 1.2f);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (wheel == null || wheel.hasLeft()) {
			return super.keyPressed(event);
		}
		if (wheel.warnOpen()) {
			// [warn] the warning card: Escape is BACK (the wheel stays open); the arrows and Tab move between its controls, Enter and
			// Space press the one the keyboard is on (once its rows are in: a held Enter never goes through it); nothing else
			if (event.isEscape()) {
				wheel.escape();
				UiSounds.play(UiSounds.Kind.TURN, 0.5f, 1.2f);
				return true;
			}
			if (OrbitalClient.wheelKey != null && OrbitalClient.wheelKey.matches(event)) {
				this.onClose(); // (the wheel's key still closes the whole wheel)
				return true;
			}
			if (event.isLeft() || event.isUp() || event.key() == InputConstants.KEY_TAB && event.hasShiftDown()) {
				if (wheel.warnMove(-1)) {
					UiSounds.play(UiSounds.Kind.HOVER, 0.3f, 1.4f);
				}
				return true;
			}
			if (event.isRight() || event.isDown() || event.key() == InputConstants.KEY_TAB) {
				if (wheel.warnMove(1)) {
					UiSounds.play(UiSounds.Kind.HOVER, 0.3f, 1.4f);
				}
				return true;
			}
			if (event.isConfirmation() || event.key() == InputConstants.KEY_SPACE) {
				act(wheel.warnPress());
				return true;
			}
			return true;
		}
		if (wheel.typing != null) {
			// (with a field holding the keyboard a key only types; Escape still closes the wheel)
			if (event.isEscape()) {
				return super.keyPressed(event);
			}
			if (event.key() == InputConstants.KEY_BACKSPACE) {
				if (!wheel.typing.isEmpty()) {
					wheel.typing = wheel.typing.substring(0, wheel.typing.length() - 1);
				}
			} else if (event.isConfirmation()) {
				String typed = wheel.typing;
				boolean seed = wheel.seedTyping;
				wheel.typing = null;
				wheel.seedTyping = false;
				WheelChoices.setTyped(typed, seed, true);
			}
			return true;
		}
		// the wheel's key, whatever it is bound to, closes the wheel as Escape does
		if (OrbitalClient.wheelKey != null && OrbitalClient.wheelKey.matches(event)) {
			this.onClose();
			return true;
		}
		// the arrows left and right turn the class (as its arrows do, at most a turn every TURN_GAP while held) and Enter loads
		// the laser shown (as a click on its blade)
		if (event.isLeft()) {
			keyTurn(-1);
			return true;
		}
		if (event.isRight()) {
			keyTurn(1);
			return true;
		}
		if (event.isConfirmation()) {
			Act act = wheel.enter(WheelChoices.ctx());
			if (act instanceof Act.Load || act instanceof Act.Refused || act instanceof Act.Warned) {
				act(act);
			}
			return true;
		}
		return super.keyPressed(event);
	}
}
