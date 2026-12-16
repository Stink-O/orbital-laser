/**
 * The wheel's client side: WheelScreen (the screen and its input; beside it client/StatusPanel, what shows over the game),
 * the player's settings to and from the wheel, the wheel for scripts, the game's own drawing of the wheel's shapes, what the wheel
 * tells the server, and the fired counts.
 * <ul>
 * <li>{@link dev.orbital.client.wheel.WheelChoices}: the wheel's Ctx from what the client keeps ({@code ctx}), and what each of its
 * {@code UplinkState.Act}s changes ({@code act}: ClientState saved, the server told, the clicks played), and a typed field set.
 * Called by WheelScreen (a frame, a click, a key) and WheelCtl.
 * <li>{@link dev.orbital.client.wheel.WheelCtl}: tools/mcctl.py's {@code wheel ...} (through client/OrbitalCtl): open, close, point,
 * click, class, settings, back, state, hits, where, gui.
 * <li>{@link dev.orbital.client.wheel.UplinkPaint}: the Uplink's {@code Shape}s drawn with the game's GUI pipeline (Horizon's
 * {@code ui.paint}): anti-aliased sectors, lines, fans and rounded boxes, text at whole screen pixels a font pixel, pictures.
 * Called by WheelScreen (the wheel) and StatusPanel (the overlay) each frame.
 * <li>{@link dev.orbital.client.wheel.WheelNet}: the wheel's choices told to the server (SettingsNet's packets, where the server
 * takes them), and on joining a world the flying speed and every kept choice.
 * <li>{@link dev.orbital.client.wheel.Fired}: how many strikes each laser has fired ({@code config/orbital-fired.txt}, lib.rs's
 * {@code Fired}): the blades' UNFIRED and the plate's FIRED.
 * </ul>
 * The wheel itself (its layout, motion and drawing as shapes) is plain Java in {@link dev.orbital.uplink}, unit-tested there.
 * Driving it in a running game: tools/uplink/README.md ({@code drive.sh}, {@code input.sh}, {@code tools/mcctl.py wheel ...}
 * through WheelCtl).
 */
package dev.orbital.client.wheel;
