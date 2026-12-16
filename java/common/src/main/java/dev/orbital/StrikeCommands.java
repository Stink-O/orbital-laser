package dev.orbital;

/**
 * What the playback reads off a plan's commands, without running them: the chunks a command needs loaded (`readyBox`, which
 * Strike's land waits for), what it costs against the tick's block budget (`blockCost`, strike.rs's `block_cost`), whether one still
 * due leaves the strike's land free to go (`leavesLand`), how many chunks a `forceload` covers, and the patterns for a command's
 * place and a thrown block's motion. Plain string work, no game state: unit-tested in StrikeWeightTest.
 *
 * <p>Callers: Strike (the playback: the block budget, the spare commands), StrikeLand (what a command waits for, the early release,
 * a falling block's flight).
 */
final class StrikeCommands {
	private StrikeCommands() {}

	/**
	 * Whether command `c`, still due, leaves the strike's land free to go: a sound, a particle, a title, a client effect or a
	 * `forceload remove` (nothing of the land), or a command with a place, whose chunks are added to `pinned` (but not a summon or a
	 * fire: a falling block flies over the land, a fire burns on it). Anything else might reach any of the land.
	 */
	static boolean leavesLand(String c, it.unimi.dsi.fastutil.longs.LongOpenHashSet pinned) {
		long[] p = landPins(c);
		if (p == null) {
			return false;
		}
		for (long k : p) {
			pinned.add(k);
		}
		return true;
	}

	static final long[] NO_PINS = {};

	/**
	 * `leavesLand`'s answer for command `c` as a value: null if it might reach any of the land, else the chunks it needs kept (none
	 * for a sound, a particle, a title, a `forceload remove`). The same for the same command every time, so a strike works it out
	 * once a queued command (Strike.doneWithLand asks every second, and a regex a command a second was 40 ms ticks for the Downfall).
	 */
	static long[] landPins(String c) {
		if (c.startsWith("forceload remove ") || c.startsWith("@")) {
			return NO_PINS;
		}
		int r = c.lastIndexOf(" run ");
		String run = r >= 0 ? c.substring(r + 5) : c;
		int[] b;
		try {
			b = readyBox(c);
		} catch (RuntimeException ex) {
			return null;
		}
		if (b[0] == 0) {
			return run.startsWith("playsound ") || run.startsWith("stopsound ") || run.startsWith("particle ") || run.startsWith("title ")
					|| run.startsWith("tellraw ") ? NO_PINS : null;
		}
		if (run.startsWith("summon ") || run.contains("minecraft:fire")) {
			return null;
		}
		switch (b[0]) {
			case 1 -> {
				long[] out = new long[(b[2] - b[1] + 1) * (b[4] - b[3] + 1)];
				int i = 0;
				for (int cx = b[1]; cx <= b[2]; cx++) {
					for (int cz = b[3]; cz <= b[4]; cz++) {
						out[i++] = net.minecraft.world.level.ChunkPos.pack(cx, cz);
					}
				}
				return out;
			}
			case 2 -> {
				return new long[] {net.minecraft.world.level.ChunkPos.pack(b[1], b[2])};
			}
			case 3 -> {
				return new long[] {net.minecraft.world.level.ChunkPos.pack(b[1], b[2]), net.minecraft.world.level.ChunkPos.pack(b[3], b[4])};
			}
			default -> {
				return null;
			}
		}
	}

	/** A plan's thrown block: a summon of a falling block (through any `execute ... run`). */
	static final String THROW = "summon minecraft:falling_block ";

	/**
	 * [rcfix] Thrown-block command `c` as it is run, its falling block tagged `tag` (an entity tag, `Tags:[...]` added first in its
	 * NBT), so the strike knows its own throws from every other falling block (StrikeLand's end-of-strike tidy puts down only its
	 * own: until 2026-12-08 it put down every frozen falling block in its land, the world's too, with terrain off as well). Any other
	 * command, or a summon with no NBT, is given back as it is. Only what is run changes: the plan's command stays as the Rust's.
	 */
	static String tagThrow(String c, String tag) {
		int s = c.indexOf(THROW);
		if (s < 0) {
			return c;
		}
		int b = c.indexOf('{', s + THROW.length());
		if (b < 0) {
			return c;
		}
		boolean empty = b + 1 < c.length() && c.charAt(b + 1) == '}';
		return c.substring(0, b + 1) + "Tags:[\"" + tag + "\"]" + (empty ? "" : ",") + c.substring(b + 1);
	}

	/** `summon minecraft:falling_block` (through any `execute ... run`), and the Motion it is given. */
	static final java.util.regex.Pattern MOTION =
			java.util.regex.Pattern.compile("Motion:\\[\\s*(-?[0-9.eE]+)d?\\s*,\\s*(-?[0-9.eE]+)d?\\s*,\\s*(-?[0-9.eE]+)d?");

	/** How many chunks a `forceload add|remove` covers (0 for any other command). */
	static int forceloadChunks(String cmd) {
		if (!cmd.startsWith("forceload ")) {
			return 0;
		}
		String[] t = cmd.split(" ");
		try {
			if (t.length == 6) {
				int x0 = Integer.parseInt(t[2]), z0 = Integer.parseInt(t[3]), x1 = Integer.parseInt(t[4]), z1 = Integer.parseInt(t[5]);
				return ((Math.abs((x1 >> 4) - (x0 >> 4)) + 1) * (Math.abs((z1 >> 4) - (z0 >> 4)) + 1));
			}
			return t.length == 4 ? 1 : 0;
		} catch (NumberFormatException ex) {
			return 0;
		}
	}

	/** `execute positioned X Y Z ...`: where the command stands. */
	static final java.util.regex.Pattern AT =
			java.util.regex.Pattern.compile("^execute positioned (-?[0-9.]+) (\\S+) (-?[0-9.]+) ");
	/**
	 * How far across (x or z) the command after the last ` run ` reaches from where it stands: its relative coordinates' x and z
	 * (fill, clone, setblock, summon, particle, and anything else whose coordinates follow its name or an entity id).
	 */
	static double relReachXZ(String c) {
		int at = c.lastIndexOf(" run ");
		String[] w = (at < 0 ? c : c.substring(at + 5)).split(" ");
		int start = w.length > 1 && (w[0].equals("summon") || w[0].equals("particle")) ? 2 : 1;
		double reach = 0;
		for (int i = start, k = 0; i < w.length; i++, k++) {
			if (!w[i].startsWith("~")) {
				break;
			}
			if (k % 3 != 1 && w[i].length() > 1) {
				try {
					reach = Math.max(reach, Math.abs(Double.parseDouble(w[i].substring(1))));
				} catch (NumberFormatException ex) {
					return reach;
				}
			}
		}
		return reach;
	}
	/** `fill|setblock|clone|summon` with absolute coordinates: its first corner, and a fill's or clone's second. */
	private static final java.util.regex.Pattern BOX = java.util.regex.Pattern.compile(
			"^(fill|clone) (-?\\d+) (-?\\d+) (-?\\d+) (-?\\d+) (-?\\d+) (-?\\d+)|^(setblock|summon \\S+) (-?[0-9.]+) (-?[0-9.]+) (-?[0-9.]+)");

	/**
	 * What chunks command `c` needs (2026-12-03): {0} none; {1, cx0, cx1, cz0, cz1} every chunk of that box, x outer; {2, cx, cz}
	 * one; {3, cx0, cz0, cx1, cz1} two, in turn (a clone's corners). Worked out once a command, not every tick it waits: the parse
	 * (regular expressions, splits, number parsing) was a fifth of the Downfall's allocation, its commands waiting thousands of
	 * ticks for their land. `ready(box)` then looks for the chunks in exactly the order (and with the same early stop: `missing`
	 * makes the first missing chunk's ticket) as the parse-each-time way did. A command whose numbers do not parse throws, as before.
	 */
	static int[] readyBox(String c) {
		java.util.regex.Matcher m = AT.matcher(c);
		if (m.find()) {
			// (and every chunk its relative box reaches: a Downfall `fill ~-5 ~-4 ~-5 ~4 ~9 ~4` on a column whose chunk was loaded
			// but whose neighbour was still generating stalled a tick 20 s)
			// (x and z only: the first and third of each coordinate triple after `run`; and 2 more, as a fill's neighbour updates and
			// light reach a block past its box: one into a chunk still generating stalled a tick 3.5 s)
			double x = Double.parseDouble(m.group(1)), z = Double.parseDouble(m.group(3));
			double reach = relReachXZ(c) + 2;
			return new int[] {1, ((int) Math.floor(x - reach)) >> 4, ((int) Math.floor(x + reach)) >> 4, ((int) Math.floor(z - reach)) >> 4,
				((int) Math.floor(z + reach)) >> 4};
		}
		m = BOX.matcher(c);
		if (m.find()) {
			if (m.group(1) != null) {
				int x0 = Integer.parseInt(m.group(2)), z0 = Integer.parseInt(m.group(4)), x1 = Integer.parseInt(m.group(5)), z1 = Integer.parseInt(m.group(7));
				if (m.group(1).equals("clone")) {
					// (a clone's source box, then where it goes: its first corner is enough to know the area is there)
					return new int[] {3, x0 >> 4, z0 >> 4, x1 >> 4, z1 >> 4};
				}
				// [server at scale] (and the chunks a block past its box, whose blocks its shape updates read: `edgeReady`)
				int ax = Math.min(x0, x1), bxx = Math.max(x0, x1), az = Math.min(z0, z1), bz = Math.max(z0, z1);
				return new int[] {1, ax >> 4, bxx >> 4, az >> 4, bz >> 4, (ax - 1) >> 4, (bxx + 1) >> 4, (az - 1) >> 4, (bz + 1) >> 4};
			}
			int sx = (int) Math.floor(Double.parseDouble(m.group(9))), sz = (int) Math.floor(Double.parseDouble(m.group(11)));
			if (m.group(8).equals("setblock")) {
				return new int[] {2, sx >> 4, sz >> 4, (sx - 1) >> 4, (sx + 1) >> 4, (sz - 1) >> 4, (sz + 1) >> 4};
			}
			return new int[] {2, sx >> 4, sz >> 4};
		}
		return READY_ALWAYS;
	}

	private static final int[] READY_ALWAYS = {0};

	/**
	 * The blocks a command changes or visits, roughly, when it changes the world (`fill`, `setblock`, `summon`, through any
	 * `execute ... run`); null for one that doesn't (sounds, particles, titles, kills), which runs on time (strike.rs's
	 * `block_cost`). A span from the ground's own height (~) to a fixed one is taken as the 8 blocks it is over flat ground.
	 */
	static Long blockCost(String cmd) {
		int r = cmd.lastIndexOf(" run ");
		String run = r >= 0 ? cmd.substring(r + 5) : cmd;
		String[] w = run.trim().split("\\s+");
		switch (w[0]) {
			case "fill" -> {
				if (w.length < 7) {
					return 1L;
				}
				long[] n = new long[6];
				for (int i = 0; i < 6; i++) {
					String t = w[1 + i].startsWith("~") ? w[1 + i].substring(1) : w[1 + i];
					try {
						n[i] = t.isEmpty() ? 0 : Long.parseLong(t);
					} catch (NumberFormatException ex) {
						n[i] = 0;
					}
				}
				long v = 1;
				for (int i = 0; i < 3; i++) {
					v *= w[1 + i].startsWith("~") != w[4 + i].startsWith("~") ? 8 : Math.abs(n[i + 3] - n[i]) + 1;
				}
				return v;
			}
			case "setblock" -> {
				return 1L;
			}
			case "summon" -> {
				return 20L;
			}
			default -> {
				return null;
			}
		}
	}
}
