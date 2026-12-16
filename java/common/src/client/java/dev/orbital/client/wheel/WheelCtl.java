package dev.orbital.client.wheel;

import dev.orbital.client.ClientState;
import dev.orbital.uplink.Catalog;
import dev.orbital.uplink.Geo;
import dev.orbital.uplink.Uplink;
import net.minecraft.client.Minecraft;

/**
 * The wheel for scripts: tools/mcctl.py's {@code wheel ...} commands, through client/OrbitalCtl (on the render thread). Opens and
 * closes the wheel, points it at a laser whatever the mouse does, turns its class, opens its settings page, clicks a blade, and
 * says what it shows and where its controls are (for scripts that drive it with real input: tools/uplink/drive.sh, input.sh).
 *
 * <p>Split out of client/wheel/WheelScreen in the refactor's wave 2 (2026-12-04), code unchanged; it reaches the screen's wheel through
 * {@link WheelScreen#current}, {@link WheelScreen#point} and {@link WheelScreen#act}.
 */
public final class WheelCtl {
	private WheelCtl() {}

	/**
	 * `wheel` (opens it), `wheel close`, `wheel point LASER` (turns to the laser's class and points at its blade whatever the
	 * mouse does), `wheel unpoint`, `wheel class NAME|N`, `wheel settings`, `wheel back`, `wheel click LASER` (a click on its blade:
	 * loads it), `wheel state`, `wheel hits`, `wheel where TARGET`, and `wheel gui N` (the game's GUI scale, without opening the
	 * wheel).
	 */
	public static String ctl(String arg) {
		Minecraft mc = Minecraft.getInstance();
		String[] a = arg.trim().split(" ");
		if (a[0].equals("close")) {
			mc.gui.setScreen(null);
			return "ok";
		}
		if (a[0].equals("gui")) {
			// (the game's GUI scale, for pictures at a player's own: 0 is Auto)
			mc.options.guiScale().set(Integer.parseInt(a[1]));
			mc.resizeGui();
			return "ok gui scale " + mc.getWindow().getGuiScale();
		}
		Uplink wheel = WheelScreen.current();
		if (a[0].equals("state")) {
			// (what the wheel is doing, for a script that drives it with real input)
			String settings = " laser " + ClientState.laser + " terrain " + ClientState.terrain + " quality " + (ClientState.qualityFull ? "full" : ClientState.qualityLite ? "performance" : "fast")
					+ " hud " + ClientState.hud + " fly " + ClientState.fly + " seed " + ClientState.seedLock + "/" + ClientState.lastSeed + " payloadsound "
					+ (ClientState.payloadAlt ? "alt" : "main") + " knock " + ClientState.knock + " gui " + mc.getWindow().getGuiScale()
					+ " cloudnote " + (ClientState.cloudNote ? "on" : "off") + " clouds " + dev.orbital.client.CloudNote.clouds() + " cloudcard "
					+ dev.orbital.client.CloudNote.forWheel() + " dragging " + (wheel != null && wheel.dragging());
			if (wheel == null) {
				return "ok none screen " + (mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName()) + settings;
			}
			return "ok " + (wheel.hasLeft() ? "leaving" : "open") + " class " + Catalog.CLASSES[wheel.group] + " sheet " + wheel.sheet
					+ " warn " + (wheel.warnOpen() ? Catalog.lasers().get(wheel.warn).key() + (wheel.noAsk ? "/noask" : "") : "-")
					+ " typing " + (wheel.typing == null ? "-" : (wheel.seedTyping ? "seed:" : "fly:") + wheel.typing) + " focus "
					+ (wheel.focus < 0 ? "-" : Catalog.lasers().get(wheel.focus).key()) + settings;
		}
		if (a[0].equals("hits") || a[0].equals("where")) {
			// (the places a click lands on, in GUI pixels: `wheel hits` lists them, `wheel where TARGET` gives one's middle, TARGET a
			// laser's key (its blade) or the start of a region's name as `hits` prints it, such as SheetQuality[q=0])
			if (wheel == null || wheel.hasLeft() || !(mc.gui.screen() instanceof WheelScreen s)) {
				return "error the wheel is not open";
			}
			float hw = s.width / 2f, hh = s.height / 2f;
			if (a[0].equals("where") && a.length > 1 && Catalog.indexOf(a[1]) >= 0) {
				float[] at = wheel.bladeMiddle(Catalog.indexOf(a[1]));
				return at == null ? "error its class is not shown" : String.format(java.util.Locale.ROOT, "ok %.1f %.1f", at[0] + hw, at[1] + hh);
			}
			StringBuilder out = new StringBuilder("ok");
			for (var h : wheel.hits()) {
				if (!(h.back() instanceof Geo.Back.Box b)) {
					continue;
				}
				String name = h.hit().toString().replace(" ", "");
				String at = String.format(java.util.Locale.ROOT, "%.1f %.1f", b.b().x() + b.b().w() / 2f + hw, b.b().y() + b.b().h() / 2f + hh);
				if (a[0].equals("where")) {
					if (a.length > 1 && name.startsWith(a[1])) {
						if (h.hit() instanceof dev.orbital.uplink.UplinkState.Hit.FlyBar && a.length > 2) {
							// (the bar at a share of its width: `wheel where FlyBar 0.5`)
							float f = Float.parseFloat(a[2]);
							at = String.format(java.util.Locale.ROOT, "%.1f %.1f", b.b().x() + b.b().w() * f + hw, b.b().y() + b.b().h() / 2f + hh);
						}
						return "ok " + at;
					}
				} else {
					out.append(" | ").append(name).append(" @ ").append(at);
				}
			}
			return a[0].equals("where") ? "error nothing called that on the wheel now" : out.toString();
		}
		if (a[0].equals("unpoint")) {
			WheelScreen.point(null);
			return "ok";
		}
		if (!(mc.gui.screen() instanceof WheelScreen) || wheel == null || wheel.hasLeft()) {
			mc.gui.setScreen(new WheelScreen());
			wheel = WheelScreen.current();
		}
		WheelScreen screen = (WheelScreen) mc.gui.screen();
		switch (a[0]) {
			case "", "open" -> {
			}
			case "point", "click" -> {
				int i = a.length > 1 ? Catalog.indexOf(a[1]) : -1;
				if (i < 0) {
					return "error no such laser";
				}
				int cls = Catalog.entry(a[1]).cls();
				if (wheel.group != cls) {
					wheel.setGroup(cls, 1f);
				}
				WheelScreen.point(a[1]);
				if (a[0].equals("click")) {
					float[] at = wheel.bladeMiddle(i);
					if (at == null) {
						return "error its class is still turning in: point at it first";
					}
					screen.act(wheel.click(at[0], at[1], WheelChoices.ctx()));
				}
			}
			case "class" -> {
				int cls = -1;
				for (int k = 0; k < Catalog.CLASSES.length; k++) {
					if (a.length > 1 && (Catalog.CLASSES[k].equalsIgnoreCase(a[1]) || String.valueOf(k + 1).equals(a[1]))) {
						cls = k;
					}
				}
				if (cls < 0) {
					return "error no such class (BEAMS, ORBIT, BOMBS, STORMS, EARTH, or 1 to 5)";
				}
				WheelScreen.point(null);
				wheel.setGroup(cls, 1f);
			}
			case "settings" -> {
				WheelScreen.point(null);
				float[] at = wheel.middleOf(dev.orbital.uplink.UplinkState.H_SETTINGS);
				if (at != null) {
					screen.act(wheel.click(at[0], at[1], WheelChoices.ctx()));
				}
			}
			case "back" -> wheel.shutSheet(); // (the settings page, or [warn] the warning card: BACK)
			default -> {
				// (the old form, `wheel PAGE [LASER]`: the page is a class now)
				try {
					int cls = Integer.parseInt(a[0]) - 1;
					if (cls >= 0 && cls < Catalog.CLASSES.length) {
						wheel.setGroup(cls, 1f);
					}
				} catch (NumberFormatException e) {
					return "error unknown (wheel [open|close|point LASER|click LASER|class NAME|settings|back])";
				}
				if (a.length > 1 && Catalog.indexOf(a[1]) >= 0) {
					wheel.setGroup(Catalog.entry(a[1]).cls(), 1f);
					WheelScreen.point(a[1]);
				}
			}
		}
		return "ok class " + Catalog.CLASSES[wheel.group];
	}
}
