package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Rect;

/**
 * What the Uplink draws, in order: the shapes Horizon's `ui.paint` takes (the fork's `shape` variant), in GUI pixels from the
 * middle of the screen, colours 0xAARRGGBB. The client turns them into the game's own GUI drawing (client/wheel/UplinkPaint).
 */
public sealed interface Shape {
	/** A line's look: width in GUI pixels, colour, and its dashes (what is drawn and what is left out; 0 and 0 for solid). */
	record Stroke(float width, int color, float on, float off) {}

	/**
	 * Part of a ring: its centre, inner and outer radius and the bearings it runs between (radians, clockwise on screen from
	 * +x), filled with a colour running from `innerC` at the inner radius to `outerC` at the outer, with an optional outline.
	 */
	record Sector(float cx, float cy, float inner, float outer, float start, float end, int innerC, int outerC, Stroke stroke) implements Shape {}

	/** A line through the points (x, y pairs), with round joins and ends; closed back to the first when `closed`. */
	record Line(float[] pts, Stroke stroke, boolean closed) implements Shape {}

	/** A filled shape given by a centre and the points round its rim in order: `cc` at the centre running to `rc` at the rim. */
	record Fan(float cx, float cy, float[] rim, int cc, int rc) implements Shape {}

	/** A rectangle with rounded corners, filled, with an optional outline. */
	record Rounded(Rect r, float radius, int fill, Stroke stroke) implements Shape {}

	/** A picture scaled to cover the rectangle keeping its shape, tinted (its alpha fades it), clipped to rounded corners. */
	record Image(String name, Rect r, int tint, float radius) implements Shape {}

	/** Text in the game's font: `size` the height of the font's pixel in GUI pixels; (x, y) the anchor on the text's top edge. */
	record Label(String text, float x, float y, float size, int color, int align) implements Shape {}

	int LEFT = 0, CENTER = 1, RIGHT = 2;
}
