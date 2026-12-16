package dev.orbital.safe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The session marker's text (`.orbital/session`, client/SafeMode keeps it): what risky work the game had under way, written as it
 * changes, and `ended=` once the game closed normally. Plain `key=value` lines, values with tabs between their fields, so a tester
 * can read it and send it. This class only writes and reads the text (no files, no game): the unit tests run it.
 */
public final class Marker {
	private Marker() {}

	public static final String HEAD = "# Orbital Laser session marker: what the game was doing when it last wrote this (see the mod's docs, crash.md)";

	/** One phase under way: its kind ("builder", "load", "compile", "first draw"), the program's or pass's name, and since when (epoch ms). */
	public record Phase(String phase, String what, long since) {}

	/** What the marker says. `ended` is null while the session is on (or it died). */
	public record State(long pid, String mod, String started, String updated, List<Phase> open, String strikes, String heap, String card,
			String memory, Map<String, String> safe, List<String> events, String ended) {}

	/** The marker's text for `s`. */
	public static String write(State s) {
		StringBuilder b = new StringBuilder(512);
		b.append(HEAD).append('\n');
		b.append("version=1\n");
		b.append("pid=").append(s.pid()).append('\n');
		line(b, "mod", s.mod());
		line(b, "started", s.started());
		line(b, "updated", s.updated());
		for (Phase p : s.open()) {
			b.append("open=").append(clean(p.phase())).append('\t').append(clean(p.what())).append('\t').append(p.since()).append('\n');
		}
		line(b, "strikes", s.strikes());
		line(b, "heap", s.heap());
		line(b, "card", s.card());
		line(b, "memory", s.memory());
		for (Map.Entry<String, String> e : s.safe().entrySet()) {
			b.append("safe=").append(clean(e.getKey())).append('\t').append(clean(e.getValue())).append('\n');
		}
		for (String e : s.events()) {
			line(b, "event", e);
		}
		line(b, "ended", s.ended());
		return b.toString();
	}

	private static void line(StringBuilder b, String key, String value) {
		if (value != null && !value.isEmpty()) {
			b.append(key).append('=').append(clean(value)).append('\n');
		}
	}

	private static String clean(String v) {
		return v == null ? "" : v.replace('\n', ' ').replace('\r', ' ');
	}

	/**
	 * What a previous session's marker says about how it ended. `unclean`: it has no `ended=` line (the process died where Java
	 * could not say so, or was ended from outside). `open`, `strikes`, `pid`, `updated`: what it was doing then. `avoid`: the passes
	 * to play safe this session, each with why (the phase it died in, "strike", or carried over from an earlier unclean end).
	 */
	public record Analysis(boolean exists, boolean unclean, long pid, String updated, List<Phase> open, String strikes, String heap, String card,
			String memory, Map<String, String> avoid) {
		public static final Analysis NONE = new Analysis(false, false, -1L, "", List.of(), "", "", "", "", Map.of());

		/** Whether it ended inside a risky phase or a strike (the case said once at the next start). */
		public boolean diedInside() {
			return unclean && (!open.isEmpty() || !strikes.isEmpty());
		}
	}

	/** Reads a previous session's marker (null or empty: none, or one cut off as it was written: unclean, nothing known). */
	public static Analysis read(String text) {
		if (text == null) {
			return Analysis.NONE;
		}
		long pid = -1L;
		String updated = "", strikes = "", heap = "", card = "", memory = "";
		boolean ended = false;
		List<Phase> open = new ArrayList<>();
		Map<String, String> carried = new LinkedHashMap<>();
		for (String raw : text.split("\n")) {
			String line = raw.strip();
			int eq = line.indexOf('=');
			if (line.startsWith("#") || eq <= 0) {
				continue;
			}
			String key = line.substring(0, eq), v = line.substring(eq + 1);
			switch (key) {
				case "pid" -> {
					try {
						pid = Long.parseLong(v.trim());
					} catch (NumberFormatException ignored) {
						// (left unknown)
					}
				}
				case "updated" -> updated = v;
				case "open" -> {
					String[] f = v.split("\t", -1);
					long since = 0L;
					if (f.length > 2) {
						try {
							since = Long.parseLong(f[2].trim());
						} catch (NumberFormatException ignored) {
							// (0)
						}
					}
					open.add(new Phase(f[0], f.length > 1 ? f[1] : "", since));
				}
				case "strikes" -> strikes = v;
				case "heap" -> heap = v;
				case "card" -> card = v;
				case "memory" -> memory = v;
				case "safe" -> {
					String[] f = v.split("\t", -1);
					if (!f[0].isEmpty()) {
						carried.put(f[0], f.length > 1 && !f[1].isEmpty() ? f[1] : "carried");
					}
				}
				case "ended" -> ended = true;
				default -> {
				}
			}
		}
		Map<String, String> avoid = new LinkedHashMap<>();
		if (!ended) {
			for (Phase p : open) {
				String pass = passOf(p.what());
				if (!pass.isEmpty()) {
					avoid.merge(pass, p.phase(), Marker::worse);
				}
			}
			for (String s : strikes.split(",")) {
				int at = s.indexOf('@');
				String pass = (at >= 0 ? s.substring(0, at) : s).trim();
				if (!pass.isEmpty()) {
					avoid.merge(pass, "strike", Marker::worse);
				}
			}
			for (Map.Entry<String, String> e : carried.entrySet()) {
				avoid.merge(e.getKey(), e.getValue(), Marker::worse);
			}
		}
		return new Analysis(true, !ended, pid, updated, open, strikes, heap, card, memory, avoid);
	}

	/** Of two reasons for one pass, the one that asks more of safe mode: any but "builder" means it is built in the game. */
	static String worse(String a, String b) {
		return "builder".equals(a) ? b : a;
	}

	/** Whether a pass played safe for `why` is built in the game's own context (not in the shader builder): every reason but the builder's own death. */
	public static boolean inGame(String why) {
		return why != null && !"builder".equals(why);
	}

	/**
	 * The pass a program or pipeline name belongs to: "orbitallaser:pipeline/worldeater_half_post" and "worldeater_join" are
	 * "worldeater", "orbitallaser:pipeline/warp_fold_lean2/minecraft/terrain" and "orbitallaser:warp_fold/distanthorizons/terrain"
	 * are "fold". No pass name has an underscore (Looks.passOf), so the pass is the part before the first one.
	 */
	public static String passOf(String name) {
		if (name == null) {
			return "";
		}
		String n = name.trim();
		int colon = n.indexOf(':');
		if (colon >= 0) {
			n = n.substring(colon + 1);
		}
		for (String pre : new String[] {"pipeline/", "post/"}) {
			if (n.startsWith(pre)) {
				n = n.substring(pre.length());
			}
		}
		if (n.startsWith("warp_")) {
			n = n.substring(5);
		}
		int slash = n.indexOf('/');
		if (slash >= 0) {
			n = n.substring(0, slash);
		}
		int under = n.indexOf('_');
		if (under >= 0) {
			n = n.substring(0, under);
		}
		return n.toLowerCase(Locale.ROOT);
	}

	/** The plate's note for a laser played safe for `why` (at most 41 characters, as the plate's other notes). */
	public static String noteFor(String why) {
		return switch (why == null ? "" : why) {
			case "first draw" -> "SAFE MODE: THE GAME ENDED AS IT DREW";
			case "strike" -> "SAFE MODE: THE GAME ENDED IN ITS STRIKE";
			case "carried" -> "SAFE MODE: THE GAME ENDED WITH IT ON";
			default -> "SAFE MODE: THE GAME ENDED AS IT LOADED";
		};
	}

	/** The plate's note while a laser's programs wait for the machine's memory (Room). */
	public static final String WAITING_NOTE = "WAITING FOR MEMORY: CLOSE OTHER APPS";

	/** A phase as the log says it: "the shader builder compiling orbitallaser:pipeline/worldeater_half_post". */
	public static String say(Phase p) {
		String what = p.what();
		return switch (p.phase()) {
			case "builder" -> "the shader builder compiling " + what;
			case "load" -> "the driver taking the program binary of " + what;
			case "compile" -> "the driver compiling " + what + " in the game";
			case "first draw" -> "the first draw of " + what;
			default -> p.phase() + " " + what;
		};
	}
}
