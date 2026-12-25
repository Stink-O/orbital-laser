package dev.orbital.client;

import net.minecraft.client.Minecraft;

/**
 * The clouds while a laser strikes: they thin away as it starts, so nothing of it is seen through them or behind them, and gather
 * again once the last strike has gone. The game's own by the colour they are drawn with this frame, Distant Horizons' in its
 * shaders (shader, DhCloudGroupMixin). On the wall clock, not a strike's: a strike that is stopped, or two that overlap, never make them jump.
 */
public final class StrikeClouds {
	private StrikeClouds() {}

	/** How long they take to go, and to come back (seconds). */
	private static final double OUT = 1.1, IN = 5;

	private static double there = 1;
	private static long last;
	private static volatile float shown = 1;

	/** Every frame, strike or none, once the frame's cloud colour is read (StrikeShader.frameStart). */
	static void frame(boolean striking) {
		Minecraft mc = Minecraft.getInstance();
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - last) / 1e9);
		last = now;
		if (mc.level == null) {
			there = 1;
		} else if (!mc.isPaused()) {
			there = striking ? Math.max(0, there - dt / OUT) : Math.min(1, there + dt / IN);
		}
		float a = (float) (there * there * (3 - 2 * there));
		shown = a;
		pack = StrikeShader.shaderPackActive();
		if (a < 1 && mc.level != null) {
			var level = mc.gameRenderer.gameRenderState().levelRenderState;
			level.cloudColor = Math.round((level.cloudColor >>> 24) * a) << 24 | level.cloudColor & 0xFFFFFF;
		}
	}

	/** Whether there are none at all just now: Distant Horizons need not draw its own. */
	public static boolean clear() {
		return shown < 0.004f;
	}

	/** Whether Distant Horizons' boxes are drawn with the shaders below, each half of them. */
	private static volatile boolean vertex, fragment;
	/** Whether an Iris shader pack draws the world, its own shaders the clouds. */
	private static volatile boolean pack;
	/** Its shading of a box's west side (about 1) carries how much is gone as well: this times the thousandths of it, on top. */
	private static final float CARRY = 8;

	/**
	 * Distant Horizons' shaders for its boxes (either renderer's: the lines looked for are the same), a cloud's thinned by what its west
	 * side's shading carries (none for any other box): that share of its pixels is left out, others every frame, so it goes as evenly as
	 * mist. Its alpha can't do it: Distant Horizons draws its clouds over its own fog, the same colour, and lays the two over the
	 * game's picture as solid, so they stood whole and then went at once. And a pixel left out has no depth: the pass sees the sky there.
	 * Other shaders than the ones known are left as they are.
	 */
	public static String shader(String source) {
		if (source.contains("uWestShading")) {
			String lit = "(fColor = lightColor \\* [au]Color;)", west = "fColor\\.rgb \\*= uWestShading;";
			vertex = count(source, lit) == 1 && count(source, west) == 1;
			return !vertex ? source : source.replaceFirst(lit, "$1\n    if (uWestShading >= 8.0) { fColor.a = -floor(uWestShading / 8.0); }")
					.replaceFirst(west, "fColor.rgb *= mod(uWestShading, 8.0);");
		}
		String out = "fragColor = fColor;";
		fragment = count(source, out) == 1;
		return !fragment ? source : source.replace(out, """
				fragColor = fColor;
				    if (fColor.a < 0.0) {
				        float gone = floor(0.5 - fColor.a);
				        vec2 at = floor(gl_FragCoord.xy) + 5.588238 * mod(gone, 64.0);
				        if (fract(52.9829189 * fract(dot(at, vec2(0.06711056, 0.00583715)))) < gone / 1000.0) { discard; }
				        fragColor.a = 1.0;
				    }""");
	}

	private static int count(String s, String pattern) {
		return (int) java.util.regex.Pattern.compile(pattern.equals("fragColor = fColor;") ? java.util.regex.Pattern.quote(pattern) : pattern).matcher(s).results().count();
	}

	/** The west shading of Distant Horizons' clouds this frame, given what it was the last (as it is under a shader pack, whose own shader draws them). */
	public static float west(float was) {
		return was % CARRY + (vertex && fragment && !pack ? CARRY * Math.round((1 - shown) * 1000) : 0);
	}
}
