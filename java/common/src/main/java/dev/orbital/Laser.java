package dev.orbital;

import java.util.List;

/**
 * A laser and what its strike does to the land: lasers.rs's `Laser`, and its LASERS in the same order. The crater fields (scorch
 * rings, a bowl, a shaft to bedrock and what lies at its bottom) are what the first three lasers' plan digs, and what the later
 * lasers' own plans read a few numbers of. `color` is the port's own: the laser's colour as the game's chat names one.
 */
public record Laser(String key, int index, String title, String color, int rgb, String blurb, float length, float range,
		Scorch[] scorch, int bowlR, int bowlD, double bowlRough, int shaftR, int shaftMin, double shaftRough,
		Lining[] lining, Floor bowlFloor, Bottom[] bottom, String particleA, String particleB) {

	/** A ring of the ground round the crater, out to `radius`, turned into `block` where it is `replace`; its edge `rough`. */
	public record Scorch(int radius, String block, double rough, String replace) {}

	/** A block the crater's walls fuse into, as likely as `share`: a laser's first is the base, the rest mottle it. */
	public record Lining(String block, float share) {}

	/** What the bowl's floor turns into: `block` where it is `replace`, its edge `rough`. */
	public record Floor(String block, double rough, String replace) {}

	/** A disc of `block` at the bottom of the shaft, from `from` to `to` blocks over the bedrock's top. */
	public record Bottom(int radius, int from, int to, String block) {}

	private static final String M = "minecraft:";

	private static Lining l(String block, float share) {
		return new Lining(M + block, share);
	}

	/**
	 * The sound event of one of the laser's roles (charge, lockon, fire, beam, rumble, accent, collapse, shutdown, and a laser's
	 * own): the collapse is every laser's, the Plasma's are unprefixed and its accent is the crackle (lasers.rs's `sound`).
	 */
	public String sound(String role) {
		if (role.equals("collapse")) {
			return "orbitallaser:collapse";
		}
		if (index == 0 || index == LEGACY) {
			return role.equals("accent") ? "orbitallaser:crackle" : "orbitallaser:" + role;
		}
		return "orbitallaser:" + key + "." + role;
	}

	/** The two lasers that are a ship's (the Mothership and the Downfall). */
	public boolean isShip() {
		return this == MOTHERSHIP || this == DOWNFALL;
	}

	public static final Laser PLASMA = new Laser("plasma", 0, "PLASMA", "aqua", 0x55D8FF,
			"A beam you steer with your crosshair. It melts a trench through the land, which splashes up and freezes into black glass.", 32f, 200f,
			new Scorch[] {new Scorch(46, M + "blackstone", 0.15, M + "grass_block"), new Scorch(42, M + "smooth_basalt", 0.15, M + "sand"), new Scorch(39, M + "coarse_dirt", 0.15, M + "dirt")}, 32, 16, 0.14, 9, 3, 0.06,
			new Lining[] {l("obsidian", 0.35f), l("black_stained_glass", 0.25f), l("tinted_glass", 0.15f), l("magma_block", 0.15f), l("smooth_basalt", 0.1f)}, new Floor(M + "magma_block", 0.2, M + "obsidian"), new Bottom[] {new Bottom(3, 0, 0, M + "magma_block"), new Bottom(2, 1, 3, M + "lava")},
			"particle minecraft:flame {x} {y} {z} {r} 3 {r} 0.25 60 force",
			"particle minecraft:lava {x} {y} {z} {r} 1 {r} 0 25 force");

	/** The original Plasma's index over the wire (its pass is told the Plasma's own, 0). */
	public static final int LEGACY = 100;
	/** The original Plasma (test builds: the wheel's VERSION row, `now`): not in ALL, so on no list of lasers. */
	public static final Laser PLASMA_LEGACY = new Laser("plasmalegacy", LEGACY, "PLASMA", "aqua", 0x55D8FF,
			"A raging plasma beam and forked lightning. Leaves a crater of glass and obsidian ringed in fire.", 26f, 200f,
			new Scorch[] {new Scorch(46, M + "blackstone", 0.15, M + "grass_block"), new Scorch(42, M + "smooth_basalt", 0.15, M + "sand"), new Scorch(39, M + "coarse_dirt", 0.15, M + "dirt")}, 32, 16, 0.14, 9, 3, 0.06,
			new Lining[] {l("obsidian", 0.35f), l("black_stained_glass", 0.25f), l("tinted_glass", 0.15f), l("magma_block", 0.15f), l("smooth_basalt", 0.1f)}, new Floor(M + "magma_block", 0.2, M + "obsidian"), new Bottom[] {new Bottom(3, 0, 0, M + "magma_block"), new Bottom(2, 1, 3, M + "lava")},
			"particle minecraft:flame {x} {y} {z} {r} 3 {r} 0.25 60 force",
			"particle minecraft:lava {x} {y} {z} {r} 1 {r} 0 25 force");

	public static final Laser GODLY = new Laser("godly", 1, "GODLY", "yellow", 0xFFD55A,
			"A pillar of light through parted clouds. Leaves a crater of quartz and gold, with flowers.", 26f, 200f,
			new Scorch[] {new Scorch(42, M + "smooth_quartz", 0.0, M + "grass_block"), new Scorch(38, M + "smooth_quartz", 0.0, M + "sand"), new Scorch(36, M + "calcite", 0.0, M + "dirt")}, 28, 14, 0.0, 6, 6, 0.0,
			new Lining[] {l("smooth_quartz", 0.45f), l("calcite", 0.3f), l("gold_block", 0.12f), l("quartz_bricks", 0.13f)}, new Floor(M + "gold_block", 0.0, M + "smooth_quartz"), new Bottom[] {new Bottom(4, 0, 0, M + "gold_block"), new Bottom(3, 1, 1, M + "sea_lantern"), new Bottom(1, 2, 8, M + "glowstone")},
			"particle minecraft:end_rod {x} {y} {z} {r} 3 {r} 0.15 80 force",
			"particle minecraft:wax_on {x} {y} {z} {r} 2 {r} 0.5 40 force");

	public static final Laser BLACK_HOLE = new Laser("blackhole", 2, "BLACK HOLE", "light_purple", 0xB070FF,
			"A singularity tears open, bores to bedrock and drags the land into spiral arms.", 26f, 200f,
			new Scorch[] {new Scorch(48, M + "sculk", 0.12, M + "grass_block"), new Scorch(44, M + "tuff", 0.12, M + "sand"), new Scorch(41, M + "deepslate", 0.12, M + "dirt")}, 34, 20, 0.05, 8, 8, 0.0,
			new Lining[] {l("obsidian", 0.35f), l("crying_obsidian", 0.25f), l("black_concrete", 0.2f), l("sculk", 0.12f), l("amethyst_block", 0.08f)}, new Floor(M + "crying_obsidian", 0.1, M + "obsidian"), new Bottom[] {new Bottom(4, 0, 0, M + "crying_obsidian"), new Bottom(2, 1, 1, M + "amethyst_block"), new Bottom(1, 2, 3, M + "obsidian")},
			"particle minecraft:portal {x} {y} {z} {r} 3 {r} 3 220 force",
			"particle minecraft:reverse_portal {x} {y} {z} {r} 2 {r} 0.2 60 force");

	public static final Laser METEOR = new Laser("meteor", 3, "METEOR STORM", "red", 0xFF7A3A,
			"A storm of meteors, then one the size of a hill: a crater 125 blocks across.", 38f, 200f,
			new Scorch[] {new Scorch(135, M + "coarse_dirt", 0.1, M + "grass_block"), new Scorch(130, M + "smooth_basalt", 0.1, M + "sand"), new Scorch(110, M + "blackstone", 0.12, M + "coarse_dirt"), new Scorch(110, M + "blackstone", 0.12, M + "dirt"), new Scorch(84, M + "magma_block", 0.15, M + "blackstone")}, 62, 34, 0.08, 11, 8, 0.05,
			new Lining[] {l("blackstone", 0.35f), l("magma_block", 0.25f), l("obsidian", 0.2f), l("basalt", 0.1f), l("tuff", 0.1f)}, new Floor(M + "magma_block", 0.25, M + "blackstone"), new Bottom[] {new Bottom(6, 0, 0, M + "magma_block"), new Bottom(5, 1, 4, M + "lava")},
			"particle minecraft:lava {x} {y} {z} {r} 2 {r} 0 50 force",
			"particle minecraft:flame {x} {y} {z} {r} 2 {r} 0.1 60 force");

	public static final Laser MOTHERSHIP = new Laser("mothership", 4, "MOTHERSHIP", "green", 0x3FE05A,
			"A kilometre-long ship drops in over the target and cuts a molten trench with its beam.", 34f, 1000f,
			new Scorch[] {new Scorch(40, M + "blackstone", 0.12, M + "grass_block"), new Scorch(36, M + "smooth_basalt", 0.12, M + "sand"), new Scorch(34, M + "coarse_dirt", 0.12, M + "dirt")}, 22, 14, 0.08, 7, 5, 0.04,
			new Lining[] {l("obsidian", 0.35f), l("magma_block", 0.22f), l("tinted_glass", 0.18f), l("smooth_basalt", 0.15f), l("cyan_stained_glass", 0.1f)}, new Floor(M + "magma_block", 0.25, M + "obsidian"), new Bottom[] {new Bottom(4, 0, 0, M + "magma_block"), new Bottom(3, 1, 3, M + "lava")},
			"particle minecraft:flame {x} {y} {z} {r} 3 {r} 0.2 50 force",
			"particle minecraft:lava {x} {y} {z} {r} 1 {r} 0 20 force");

	public static final Laser DOWNFALL = new Laser("downfall", 5, "DOWNFALL", "dark_red", 0xE8424F,
			"A meteor brings the mothership down into the land, and a black hole swallows the wreck.", 64f, 1000f,
			new Scorch[] {new Scorch(60, M + "sculk", 0.12, M + "grass_block"), new Scorch(56, M + "tuff", 0.12, M + "sand"), new Scorch(52, M + "deepslate", 0.12, M + "dirt")}, 30, 18, 0.06, 8, 7, 0.03,
			new Lining[] {l("blackstone", 0.3f), l("basalt", 0.2f), l("obsidian", 0.15f), l("tuff", 0.2f), l("magma_block", 0.05f), l("cobbled_deepslate", 0.1f)}, new Floor(M + "crying_obsidian", 0.1, M + "obsidian"), new Bottom[] {new Bottom(4, 0, 0, M + "crying_obsidian"), new Bottom(2, 1, 2, M + "obsidian")},
			"particle minecraft:portal {x} {y} {z} {r} 3 {r} 3 120 force",
			"particle minecraft:reverse_portal {x} {y} {z} {r} 2 {r} 0.2 40 force");

	public static final Laser PLANET_KILLER = new Laser("planetkiller", 6, "PLANET KILLER", "blue", 0x4D7CFF,
			"Seven towers strike a ring in the sky with lightning. Its beam leaves a crater 480 across.", 30.5f, 1000f,
			new Scorch[] {new Scorch(280, M + "coarse_dirt", 0.08, M + "grass_block"), new Scorch(250, M + "smooth_basalt", 0.08, M + "sand"), new Scorch(220, M + "blackstone", 0.1, M + "dirt"), new Scorch(200, M + "blackstone", 0.1, M + "coarse_dirt")}, 240, 80, 0.06, 40, 36, 0.04,
			new Lining[] {l("obsidian", 0.3f), l("blackstone", 0.2f), l("tinted_glass", 0.15f), l("magma_block", 0.15f), l("blue_stained_glass", 0.1f), l("smooth_basalt", 0.1f)}, new Floor(M + "magma_block", 0.2, M + "obsidian"), new Bottom[] {new Bottom(10, 0, 0, M + "magma_block"), new Bottom(9, 1, 5, M + "lava")},
			"particle minecraft:soul_fire_flame {x} {y} {z} {r} 3 {r} 0.2 60 force",
			"particle minecraft:lava {x} {y} {z} {r} 1 {r} 0 25 force");

	public static final Laser CRYSTAL_BLOOM = new Laser("crystalbloom", 7, "CRYSTAL BLOOM", "light_purple", 0xE07BFF,
			"A forest of crystal spires bursts from the land, hums as one and shatters in a flash of colour.", 60f, 1000f,
			new Scorch[] {}, 88, 28, 0.05, 10, 10, 0.0,
			new Lining[] {l("amethyst_block", 0.45f), l("calcite", 0.3f), l("smooth_basalt", 0.25f)}, new Floor(M + "amethyst_block", 0.1, M + "calcite"), new Bottom[] {new Bottom(6, 0, 0, M + "amethyst_block")},
			"particle minecraft:end_rod {x} {y} {z} {r} 3 {r} 0.1 40 force",
			"particle minecraft:glow {x} {y} {z} {r} 2 {r} 0 20 force");

	public static final Laser SINKHOLE = new Laser("sinkhole", 8, "SINKHOLE", "gold", 0xD2A257,
			"The land trembles, cracks and caves in: a pit hundreds of blocks across, down to bedrock.", 40f, 1000f,
			new Scorch[] {}, 112, 124, 0.1, 0, 0, 0.0,
			new Lining[] {l("stone", 1.0f)}, new Floor(M + "cobblestone", 0.0, M + "stone"), new Bottom[] {},
			"particle minecraft:block{block_state:\"minecraft:dirt\"} {x} {y} {z} {r} 3 {r} 0.2 40 force",
			"particle minecraft:block{block_state:\"minecraft:stone\"} {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser PAYLOAD = new Laser("payload", 9, "PAYLOAD", "gold", 0xFF8A2E,
			"A light in the sky drifts, loops and dives. Then a column of smoke and a wall of dust.", 70f, 1000f,
			new Scorch[] {}, 21, 9, 0.1, 0, 0, 0.0,
			new Lining[] {l("coarse_dirt", 1.0f)}, new Floor(M + "coarse_dirt", 0.0, M + "dirt"), new Bottom[] {},
			"particle minecraft:block{block_state:\"minecraft:dirt\"} {x} {y} {z} {r} 3 {r} 0.2 40 force",
			"particle minecraft:campfire_signal_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force");

	public static final Laser NUKE = new Laser("nuke", 10, "NUKE", "yellow", 0xFFE14D,
			"A bomb falls and bursts over the land: a blinding flash, a mushroom cloud and a shockwave.", 90f, 1000f,
			new Scorch[] {}, 50, 18, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "blackstone", 0.0, M + "coarse_dirt"), new Bottom[] {},
			"particle minecraft:block{block_state:\"minecraft:dirt\"} {x} {y} {z} {r} 3 {r} 0.2 40 force",
			"particle minecraft:campfire_signal_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force");

	public static final Laser ROD = new Laser("rod", 11, "ROD FROM GOD", "white", 0xDDE6F0,
			"A golden star falls from the sky and strikes in stark flashes. The rod is left standing.", 60f, 1000f,
			new Scorch[] {}, 30, 25, 0.06, 0, 0, 0.0,
			new Lining[] {l("deepslate", 1.0f)}, new Floor(M + "deepslate", 0.0, M + "tuff"), new Bottom[] {},
			"particle minecraft:block{block_state:\"minecraft:stone\"} {x} {y} {z} {r} 3 {r} 0.2 40 force",
			"particle minecraft:campfire_signal_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force");

	public static final Laser SUPERCELL = new Laser("supercell", 12, "SUPERCELL", "dark_aqua", 0x4FB8C8,
			"A storm called down: lightning all round, funnels wandering, then one colossal strike.", 42f, 1000f,
			new Scorch[] {}, 10, 5, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "blackstone", 0.0, M + "coarse_dirt"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force",
			"particle minecraft:electric_spark {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser HURRICANE = new Laser("hurricane", 13, "HURRICANE", "aqua", 0x8FB4D8,
			"A hurricane spins up: trees and thousands of blocks torn up and whirled round its eye.", 64f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("dirt", 1.0f)}, new Floor(M + "coarse_dirt", 0.0, M + "dirt"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:cloud {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser FOLD = new Laser("fold", 14, "THE FOLD", "light_purple", 0xC060E8,
			"Reality folded like paper: land torn, closed to a globe, crushed, slammed back open.", 59.7f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("magenta_concrete", 1.0f)}, new Floor(M + "magenta_glazed_terracotta", 0.0, M + "purple_concrete"), new Bottom[] {},
			"particle minecraft:end_rod {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:glow {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser CARPET_BOMB = new Laser("carpetbomb", 18, "CARPET BOMB", "gold", 0xD8A048,
			"A stick of ten bombs walks its blasts across the land to you. Leaves a row of craters.", 37.5f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "coarse_dirt", 0.0, M + "blackstone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force",
			"particle minecraft:explosion {x} {y} {z} {r} 2 {r} 0.2 4 force");

	public static final Laser TSUNAMI = new Laser("tsunami", 16, "TSUNAMI", "aqua", 0x2E9FB5,
			"A wave of dark water 320 blocks high crosses the land and sweeps it clean.", 42f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("mud", 1.0f)}, new Floor(M + "mud", 0.0, M + "dirt"), new Bottom[] {},
			"particle minecraft:splash {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:cloud {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser CONVERGENCE = new Laser("convergence", 20, "CONVERGENCE", "gold", 0xE8B860,
			"Nether out of the ground, Aether out of the sky: they meet and blast the land apart.", 60f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("netherrack", 1.0f)}, new Floor(M + "calcite", 0.0, M + "netherrack"), new Bottom[] {},
			"particle minecraft:lava {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:end_rod {x} {y} {z} {r} 2 {r} 0.05 8 force");

	public static final Laser SKYBREAK = new Laser("skybreak", 17, "THE SKY BREAKS", "aqua", 0x8CC8FF,
			"The sky cracks like glass. Huge panes of it fall and wedge into the land.", 49.5f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("packed_ice", 1.0f)}, new Floor(M + "blue_ice", 0.0, M + "packed_ice"), new Bottom[] {},
			"particle minecraft:end_rod {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:snowflake {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser SUPERVOLCANO = new Laser("supervolcano", 15, "SUPERVOLCANO", "red", 0xFF6A1F,
			"The crust breached: a ring of fire, a column that blots out the sun, then the wall of ash.", 88f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "basalt", 0.0, M + "blackstone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:lava {x} {y} {z} {r} 2 {r} 0.2 20 force");

	public static final Laser WORLD_EATER = new Laser("worldeater", 19, "WORLD EATER", "aqua", 0x3FC8B4,
			"A worm the size of a mountain bursts out of the land, arcs over and bites back into it.", 90f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("deepslate", 1.0f)}, new Floor(M + "tuff", 0.0, M + "deepslate"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:sculk_soul {x} {y} {z} {r} 2 {r} 0.05 8 force");

	public static final Laser EARTHQUAKE = new Laser("earthquake", 21, "EARTHQUAKE", "gold", 0xC89A5A,
			"The land splits along a fault and one side is thrust up into a cliff, step by step.", 50f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("stone", 1.0f)}, new Floor(M + "gravel", 0.0, M + "stone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:ash {x} {y} {z} {r} 2 {r} 0.05 8 force");

	public static final Laser SIX_STARS = new Laser("sixstars", 22, "SIX STARS", "light_purple", 0xF0A0D0,
			"Six stars climb. The last one leaves the screen and lands. Leaves a star burnt into the land.", 58f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "basalt", 0.0, M + "blackstone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:flame {x} {y} {z} {r} 2 {r} 0.05 8 force");

	public static final Laser COLOSSI = new Laser("colossi", 23, "COLOSSI", "green", 0x6CE08A,
			"Five stone giants hammer the land until it blows, and are left kneeling as statues.", 34f, 1000f,
			new Scorch[] {}, 26, 10, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "blackstone", 0.0, M + "dirt"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:cloud {x} {y} {z} {r} 2 {r} 0.2 20 force");

	/**
	 * The Unloading (dev.orbital.unloading; the pass unloading.fsh). No beam: the world's chunks switch off in grid squares from the
	 * horizon inward, the sky with them, the void behind; the target's chunk is the last one left, and the chunks round it are really
	 * gone when the world loads back. The crater fields are only what the shared code reads.
	 */
	public static final Laser UNLOADING = new Laser("unloading", 24, "UNLOADING", "light_purple", 0xF000DC,
			"The world unloads, chunk by chunk, from the horizon in. You are left on the last one.", 46.3f, 1000f,
			new Scorch[] {}, 10, 2, 0.1, 0, 0, 0.0,
			new Lining[] {l("stone", 1.0f)}, new Floor(M + "stone", 0.0, M + "stone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:ash {x} {y} {z} {r} 2 {r} 0.05 8 force");

	/**
	 * The Orrery (a working title: the key is in few places, docs/orrery-port/PLAN.md section 4 lists them; dev.orbital.orrery, whose
	 * package-info is the map; the pass orrery.fsh and the world warp orrery): the land within 84 blocks of the target torn into 18
	 * islands that circle the sky on two counter-turning rings round a small sun, spin up, and fall into a crown of leaning slabs
	 * round a deep crater. Horizon's laser 25 (the branch `orrery`); its range is 320. The crater fields are only what the shared
	 * code reads.
	 */
	public static final Laser ORRERY = new Laser("orrery", 25, "ORRERY", "gold", 0xFFC24A,
			"The land is torn into islands that circle the sky like planets, then fall back to earth.", 52.0f, 320.0f,
			new Scorch[] {}, 84, 20, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "magma_block", 0.0, M + "blackstone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:ash {x} {y} {z} {r} 2 {r} 0.05 8 force");

	/** Every laser, in the Rust's order (lasers.rs's LASERS). */
	/**
	 * The Naughty List (dev.orbital.naughtylist; the pass naughtylist.fsh). No beam from orbit: a black sleigh and nine reindeer come over,
	 * burn a snowflake into the land in twenty-seven colours, bomb it with presents and let the last one go: a nuke.
	 */
	public static final Laser NAUGHTY_LIST = new Laser("naughtylist", 26, "NAUGHTY LIST", "red", 0xE03A3A,
			"A black sleigh, nine reindeer with lasers and a sack of bombs. The last present is a nuke.", 52f, 1000f,
			new Scorch[] {}, 100, 40, 0.1, 0, 0, 0.0,
			new Lining[] {l("blackstone", 1.0f)}, new Floor(M + "coal_block", 0.0, M + "blackstone"), new Bottom[] {},
			"particle minecraft:large_smoke {x} {y} {z} {r} 2 {r} 0.02 20 force", "particle minecraft:snowflake {x} {y} {z} {r} 2 {r} 0.05 20 force");

	public static final List<Laser> ALL = List.of(PLASMA, GODLY, BLACK_HOLE, METEOR, MOTHERSHIP, DOWNFALL, PLANET_KILLER,
			CRYSTAL_BLOOM, SINKHOLE, PAYLOAD, NUKE, ROD, SUPERCELL, HURRICANE, TSUNAMI, FOLD, SKYBREAK, CARPET_BOMB, CONVERGENCE, SUPERVOLCANO, WORLD_EATER, EARTHQUAKE, SIX_STARS, COLOSSI, UNLOADING, ORRERY, NAUGHTY_LIST);

	private static final java.util.Map<String, Laser> BY_KEY = java.util.Map.copyOf(
			ALL.stream().collect(java.util.stream.Collectors.toMap(Laser::key, l -> l)));

	/** The laser a strike of `key` is for a player whose Plasma is this version: its original for 2, else the key's own (null for none). */
	public static Laser now(String key, int plasmaVersion) {
		return "plasma".equals(key) && plasmaVersion == 2 ? PLASMA_LEGACY : byKey(key);
	}

	/** The same for this client's own choice. */
	public static Laser now(String key) {
		return now(key, dev.orbital.plasma.PsTable.version);
	}

	/** The laser with this key, or null. */
	public static Laser byKey(String key) {
		return key == null ? null : BY_KEY.get(key);
	}
}
