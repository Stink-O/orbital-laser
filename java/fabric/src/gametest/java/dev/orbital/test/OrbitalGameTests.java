package dev.orbital.test;

import java.util.List;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * One game test per ported laser, each firing it with terrain on in a real server world (see docs/TESTING.md). The tests run one
 * after another (a gate), so their strikes never share the server's tick, and a strike's numbers are its own.
 */
public class OrbitalGameTests {
	static final List<Spec> SPECS = List.of(
			new Spec(0, "plasma", -170, 150, -150, 150, -150, 44, 0, 0, 13, "(unsteered, its crater is ~55 to the target's side, so neither its depth nor the flattening is measured at the target) a molten trench, then a crater about 88 across and 19 deep ringed by a crown of black glass up to 50 high, a shaft to bedrock"),
			new Spec(1, "godly", -170, 100, -100, 100, -150, 30, 14, 44, 40, "a crater about 60 across and 14 deep, everything above ground flattened within about 44, a shaft to bedrock"),
			new Spec(2, "blackhole", -170, 110, -110, 110, -150, 30, 0, 52, 40, "a crater about 60 across, everything above ground flattened within about 52, a shaft to bedrock"),
			new Spec(3, "meteor", -170, 170, -170, 170, -150, 62, 0, 100, 130, "craters across 120 round the target, everything above ground flattened to 100, a crater about 125 across, land charred to 135, rubble to 250"),
			new Spec(4, "mothership", -170, 140, -140, 140, -150, 11, 0, 34, 0, "land vaporised to 34, a crater 22 across, a shaft to bedrock, a trench 100 long, 15 wide, 17 deep cut away from the player (+x)"),
			new Spec(5, "planetkiller", -360, 360, -360, 360, -150, 240, 60, 340, 280, "everything above ground flattened to 340, a crater 480 across with terraced walls 60 deep, a shaft 80 across to bedrock, a rim to 340, chasms to ~400"),
			new Spec(6, "downfall", -170, 430, -200, 200, -150, 30, 0, 0, 150, "a kilometre-long wreck at least 360 in front of the player (about 210 past the target, +x), the land under it crushed, then the black hole's crater at the target with arms to 150 and a shaft"),
			new Spec(7, "payload", -170, 130, -130, 130, -150, 21, 9, 85, 90, "a crater about 42 across and 9 deep, a rim up to 4 high to ~35, everything standing swept off to ~85, trees felled, grass charred to ~100, rubble to ~105"),
			new Spec(8, "nuke", -300, 300, -300, 300, -150, 100, 40, 230, 300, "a crater about 200 across and 40 deep, everything standing swept off to ~230, trees felled, crowns stripped to ~300, grass charred to ~290, rubble to ~280"),
			new Spec(9, "crystalbloom", -200, 200, -200, 200, -150, 88, 28, 130, 160, "everything above ground cleared to ~130, a geode crater ~176 across and 28 deep, a well 20 across to bedrock, crystal stumps to ~150, fissures to ~205"),
			new Spec(10, "sinkhole", -200, 200, -200, 200, -150, 112, 50, 0, 140, "a pit ~225 across (rim from ~190 to ~260) down to bedrock, everything over it gone, nothing left hanging"),
			new Spec(11, "rod", -300, 300, -300, 300, -150, 60, 50, 200, 200, "a crater ~120 across and 50 deep with steep walls lined in quartz, calcite and gold, a rim to ~90, the rod standing in its middle, trees felled to ~200, crowns stripped to ~240, grass blessed, rubble to ~250"),
			new Spec(12, "supercell", -160, 160, -160, 160, -150, 35, 24, 0, 80, "a crater about 70 across and 24 deep, fulgurite veins to 55-85, trees blasted to ~70, grass scorched to ~112, a small pit where each bolt struck, the funnels' tracks scoured"),
			new Spec(13, "carpetbomb", -420, 190, -270, 270, -150, 32, 16, 110, 124, "thirteen craters (about 25 across and 8 deep, the last about 65 across and 16 deep) along a line running from the target towards the player, the land round them flattened (the last to ~110), trees felled pointing away, grass charred to ~170, rubble"),
			// (the Tsunami: the wave runs from the target towards the player (-x), 300 upstream to ~310 past the target and 345 either way across; no crater, so no radius checked)
			new Spec(14, "tsunami", -330, 320, -360, 360, -150, 0, 0, 0, 0, "the land under the wave swept (trees, plants, buildings gone but the snapped trunks), the soil scoured to mud, gravel and sand, wreckage and boulders strewn, mobs killed, a little water left in the hollows"),
			// (the Convergence: order 17, so the Hurricane's and the Sky Breaks' orders stay free; found by order, not by place in this list)
			new Spec(17, "convergence", -300, 300, -300, 300, -150, 84, 42, 190, 200, "a crater about 168 across and 42 deep split down the middle (the Nether's half netherrack, blackstone and basalt, the Aether's calcite, diorite and pale moss, a seam of obsidian between), a rim to ~126, the land flattened to ~190 and trees felled, the grass turned out to ~220, rubble to ~250, basalt standing past the rim, mobs killed within 200"),
			// (the Hurricane: it reads and works out to 180 round the target (trees to 150, plants to 175, the ground's top to 105); no crater, so no radius checked)
			new Spec(15, "hurricane", -190, 190, -190, 190, -150, 0, 0, 0, 0, "the land's trees, plants and buildings torn out of the world to 150-175 (a few snapped trunks left), the ground's top one to three blocks torn up round the eyewall, then trees, buildings' pieces and rubble come back down"),
			// (the Fold: order 18; the crater's edge is the crease pattern's fourth ring, 230 to 350 out, 66 deep over a broad floor with plates tilted and dropped, a shaft to bedrock, the land flattened to ~340, rubble to ~404; the player stands in the crater)
			new Spec(18, "fold", -420, 420, -420, 420, -150, 300, 66, 340, 360, "a crater about 530 across (its edge the crease pattern's fourth ring, 230 to 350 out) and 66 deep, its floor the mandala broken into tilted plates split by fissures along the creases, burnt in patches, a shaft to bedrock, a rim heaped to ~340, everything standing flattened to ~340, trees felled pointing away, grass charred to ~400, rubble to ~404, mobs killed within 360"),
			// (the Sky Breaks: the island torn out of the target (~7 across, 14 deep), the panes lie 110 to 380 out all round (about 20 across to ~100 long), the fist's crater (~134 across, 20 deep) at the target)
			new Spec(16, "skybreak", -400, 400, -400, 400, -150, 0, 0, 0, 0, "a hole where the land was lifted into the sky, up to seven huge panes of ice lying low in the land with earth heaped against them, the fist's crater at the target with cracks and heaped earth, trees felled, mobs killed"),
			// (the Supervolcano: the vent is put 1,000 in front of the player, the caldera ~560 across and 90 deep with the ring's rim and plates round it, ash out to 440 and trees graded to 600; mobs killed within 520)
			new Spec(20, "supervolcano", -620, 620, -620, 620, -150, 280, 90, 0, 520, "a caldera about 560 across and 90 deep at the vent with huge plates of the land dropped whole in it, the rim broken and tilted up, ash laid over the land to ~440 and the trees charred, felled and scorched out to ~600, lava bombs' craters, mobs killed"),
			// (the World Eater: order 19; the worm arcs over from W0 past the target and bites back in; no single crater)
			new Spec(19, "worldeater", -400, 400, -400, 400, -150, 0, 0, 0, 0, "a hole where it breaches and one where it bites, the land heaped round them and trees felled, trenches caved in over its tunnels, mobs killed along its line"),
			// (the Earthquake: order 21; no crater: the land within ~250 split into plates, the player's side thrust up to 54, the far side dropped to 38,
			// the main fault a trench down to near bedrock with a lava lake in it; nothing killed; the player 150 off rides the cliff's band)
			new Spec(21, "earthquake", -330, 330, -330, 330, -150, 0, 0, 0, 0, "the land within ~250 split into 21 plates, the player's side thrust up into a cliff (up to 54), the far side dropped (up to 38), the main fault a canyon with lava in it, faces of banded rock, scree at their foot, trees near the player felled, nothing killed"),
			// (the Six Stars: order 22, its laser number; a five-pointed crater, tips 170 out and the land between them in to 60, so the rings
			// lowered 3 or more on average reach about 100; 40 deep in the middle; flattened and trees felled to ~225; mobs killed within 260)
			new Spec(22, "sixstars", -300, 300, -300, 300, -150, 100, 40, 225, 260, "a five-pointed crater about 340 tip to tip, 40 deep in the middle, its trenches shallower to their tips, scorched black with lava in its cracks and fires in its trenches, a white wreck at each trench's end, a black band round the star, a rim heaped, trees felled pointing away to ~225, crowns stripped 40 past it, grass charred in rays to ~255, rubble to ~268, mobs killed within 260"),
			// (the Colossi: order 23 (lasers.rs's index); five giants 300 out round the target, their torn land out to ~415, the crater ~317
			// across and ~62 deep, trees felled ~82 past its edge (~240 out), the field to 384, the statues kneeling round it; mobs killed within 470)
			new Spec(23, "colossi", -440, 440, -440, 440, -150, 158, 62, 240, 470, "five kneeling statues round a terraced crater about 317 across and 62 deep split by glowing fissures, the hammers' wrecks in it, the land torn up round each giant, trees felled round it, the ground scorched, rubble in rays"),
			// (the Unloading: order 24 (lasers.rs's index); about 380 whole chunks within ~11 chunks of the target's deleted down to the bottom
			// layer of bedrock, the target's own chunk left standing in the middle: a hole ~350 across, ~127 deep from sea level's land;
			// what lives in a deleted chunk killed with it; the player 150 off stands over the hole (the test's player is not carried))
			new Spec(24, "unloading", -280, 280, -280, 280, -150, 175, 120, 170, 190, "a hole on the chunk grid about 350 blocks across down to the bottom layer of bedrock, its edge ragged in whole chunks, the target's chunk standing in its middle from bedrock to grass; the neighbours' sides bare, water and lava standing in them as walls; mobs and items in the deleted chunks killed"),
			// (the Orrery: order 25 (lasers.rs's index); the land within 84 of the target torn into 18 islands that fly and come down as real blocks
			// in a crown of leaning slabs out to ~125 round a great crater (34 radius, 18 deep under the old pit's floor) and the pit's wreck; the
			// land is not flattened (the islands bring their trees down with them, so no flatten radius is checked); mobs killed within 140)
			new Spec(25, "orrery", -160, 160, -160, 160, -150, 34, 18, 0, 140, "the land within 84 of the target torn up and flown in 18 islands that come down as real blocks in a crown of leaning slabs out to about 125 round a great crater, the clockwork's wreck in the pit, the ground round it burnt, mobs killed within 140"),
			// (the Naughty List: order 26 (lasers.rs has none: the port's own); three trenches along the deer's lines, nine small craters and a dud
			// where the presents land, then the last present's crater, snow and ash round it, its wreckage lying out to ~300)
			new Spec(26, "naughtylist", -340, 340, -340, 340, -150, 100, 40, 230, 300, "a crater about 200 across and 40 deep, the land flattened to ~230 and trees felled to ~300, three burnt trenches, small craters where the presents landed, presents, candy canes, fir trees and baubles lying round it, snow and ash over the land, mobs killed within 300"));

	static int indexOf(String key) {
		for (Spec s : SPECS) {
			if (s.key().equals(key)) {
				return s.order();
			}
		}
		return 99;
	}

	// ---- the gate: one strike at a time, in order ----
	private static final TreeSet<Integer> WAITING = new TreeSet<>();
	private static volatile boolean running;

	static synchronized void done(String key) {
		running = false;
		WAITING.remove(indexOf(key));
	}

	private static synchronized boolean myTurn(int order) {
		if (!running && !WAITING.isEmpty() && WAITING.first() == order) {
			running = true;
			return true;
		}
		return false;
	}

	private static void run(int order, GameTestHelper h) {
		Spec spec = SPECS.stream().filter(sp -> sp.order() == order).findFirst().orElseThrow();
		synchronized (OrbitalGameTests.class) {
			WAITING.add(order);
		}
		if (spec.key().equals("supervolcano")) {
			dev.orbital.supervolcano.VolcanoPlan.ventShift = false;
		}
		TickTimer.install();
		int[] ticks = {0};
		boolean[] started = {false};
		TickTimer.everyTick(() -> {
			if (!started[0] && ++ticks[0] >= 5 && myTurn(order)) {
				started[0] = true;
				new StrikeRun(spec, h).begin();
			}
		});
	}

	private static final int MAX = 2_000_000_000;

	/**
	 * The Orbital Override is in its creative tab (OrbitalItems.CREATIVE_HOME: the mod's own, or a vanilla one; no strike:
	 * `./gradlew :fabric:runGameTest -Plaser=creativetab`). The tab is built as the creative inventory builds it, from the server's
	 * own registries.
	 */
	@GameTest(setupTicks = 0)
	public void creativetab(GameTestHelper h) {
		var level = h.getLevel();
		var tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getValue(dev.orbital.OrbitalItems.CREATIVE_HOME);
		if (tab == null) {
			h.fail("the creative tab " + dev.orbital.OrbitalItems.CREATIVE_HOME.identifier() + " is not registered");
			return;
		}
		tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), false, level.registryAccess()));
		if (!tab.contains(new net.minecraft.world.item.ItemStack(dev.orbital.OrbitalItems.DESIGNATOR))) {
			h.fail("the Orbital Override is not in its creative tab");
			return;
		}
		dev.orbital.OrbitalMod.LOGGER.info("orbital test: the creative tab '{}' holds {} item(s), the Orbital Override among them",
				tab.getDisplayName().getString(), tab.getDisplayItems().size());
		h.succeed();
	}

	/**
	 * Every laser on the wheel (`Laser.ALL`) has its strike test here: a `Spec` in SPECS and a @GameTest method named by its key
	 * (no strike: `./gradlew :fabric:runGameTest -Plaser=everylaser`). A laser added without them was simply never tested.
	 */
	@GameTest(setupTicks = 0)
	public void everylaser(GameTestHelper h) {
		java.util.Set<Integer> orders = new java.util.HashSet<>();
		for (Spec s : SPECS) {
			if (!orders.add(s.order())) {
				h.fail("two specs share the order " + s.order() + " (each order is a land of its own)");
				return;
			}
		}
		for (dev.orbital.Laser l : dev.orbital.Laser.ALL) {
			if (indexOf(l.key()) == 99) {
				h.fail(l.key() + " has no Spec in OrbitalGameTests.SPECS");
				return;
			}
			boolean method = false;
			for (var m : OrbitalGameTests.class.getDeclaredMethods()) {
				method |= m.getName().equals(l.key()) && m.isAnnotationPresent(GameTest.class);
			}
			if (!method) {
				h.fail(l.key() + " has no @GameTest method in OrbitalGameTests");
				return;
			}
		}
		h.succeed();
	}

	/**
	 * A world saved before the mod id became `orbitallaser` (OldIds), no strike (`./gradlew :fabric:runGameTest -Plaser=oldids`): the
	 * old item ids and a sound find today's in the real registries (as Fabric's check of a world's saved content asks them, the
	 * "Missing content detected" screen), and a Designator saved as `orbital:laser_designator` loads as the Orbital Override.
	 */
	@GameTest(setupTicks = 0)
	public void oldids(GameTestHelper h) {
		var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
		for (String path : new String[] {"laser_designator", "orbital_override"}) {
			var old = net.minecraft.resources.Identifier.fromNamespaceAndPath("orbital", path);
			if (!items.containsKey(old) || items.getValue(old) != dev.orbital.OrbitalItems.DESIGNATOR) {
				h.fail(old + " does not find the Orbital Override");
				return;
			}
		}
		var sounds = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT;
		var charge = net.minecraft.resources.Identifier.fromNamespaceAndPath("orbital", "charge");
		if (!sounds.containsKey(charge) || sounds.getValue(charge) != dev.orbital.OrbitalSounds.get("charge")) {
			h.fail(charge + " does not find orbitallaser:charge");
			return;
		}
		var ops = h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		var saved = new net.minecraft.nbt.CompoundTag();
		saved.putString("id", "orbital:laser_designator");
		saved.putInt("count", 1);
		var stack = net.minecraft.world.item.ItemStack.CODEC.parse(ops, saved).result().orElse(net.minecraft.world.item.ItemStack.EMPTY);
		if (!stack.is(dev.orbital.OrbitalItems.DESIGNATOR)) {
			h.fail("a saved orbital:laser_designator loads as " + stack);
			return;
		}
		dev.orbital.OrbitalMod.LOGGER.info("orbital test: the old ids find today's: {} -> {}", saved, stack);
		h.succeed();
	}

	/**
	 * [pack] The pack rules' kills and the world's heights, no strike (`./gradlew :fabric:runGameTest -Plaser=packrules`): the two
	 * entity type tags are loaded from the mod's data; a strike's kill as ServerRules rewrites it parses and spares the tagged types
	 * (a marker, a text display) while it takes a pig and a dropped item; with kill_mobs=false it takes the item and leaves the pig;
	 * and the overworld's heights as its level says them are vanilla's (world/Heights), so its plans are unchanged.
	 */
	@GameTest(setupTicks = 0)
	public void packrules(GameTestHelper h) {
		var level = h.getLevel();
		var server = level.getServer();
		var spared = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, dev.orbital.OrbitalMod.id("spared"));
		var debris = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, dev.orbital.OrbitalMod.id("strike_debris"));
		if (!net.minecraft.world.entity.EntityTypes.MARKER.builtInRegistryHolder().is(spared) || !net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY.builtInRegistryHolder().is(spared)
				|| net.minecraft.world.entity.EntityTypes.PIG.builtInRegistryHolder().is(spared)) {
			h.fail("the entity type tag orbitallaser:spared is not loaded as the mod's data says");
			return;
		}
		if (!net.minecraft.world.entity.EntityTypes.ITEM.builtInRegistryHolder().is(debris) || !net.minecraft.world.entity.EntityTypes.FALLING_BLOCK.builtInRegistryHolder().is(debris)) {
			h.fail("the entity type tag orbitallaser:strike_debris is not loaded as the mod's data says");
			return;
		}
		String dim = dev.orbital.world.Heights.note(level);
		if (!dim.equals("minecraft:overworld") || !dev.orbital.world.Heights.get(dim).equals(dev.orbital.world.Heights.OVERWORLD)) {
			h.fail("the overworld's heights are not vanilla's: " + dim + " " + dev.orbital.world.Heights.get(dim));
			return;
		}
		var at = h.absolutePos(new net.minecraft.core.BlockPos(1, 4, 1));
		var src = server.createCommandSourceStack().withLevel(level).withSuppressedOutput()
				.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER);
		String[] kills = {"execute positioned " + at.getX() + " " + at.getY() + " " + at.getZ() + " run kill @e[type=!minecraft:player,distance=..4]",
				"execute positioned " + at.getX() + " " + at.getY() + " " + at.getZ() + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..4]"};
		for (boolean killMobs : new boolean[] {true, false}) {
			for (String kill : kills) {
				var pig = spawn(net.minecraft.world.entity.EntityTypes.PIG, level, at);
				var marker = spawn(net.minecraft.world.entity.EntityTypes.MARKER, level, at);
				var text = spawn(net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY, level, at);
				var item = new net.minecraft.world.entity.item.ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
						new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
				item.setNoGravity(true);
				level.addFreshEntity(item);
				String cmd = dev.orbital.ServerRules.strikeCommand(kill, killMobs);
				int n;
				try {
					n = server.getCommands().getDispatcher().execute(cmd, src);
				} catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
					h.fail("the rewritten kill does not parse: " + cmd + ": " + ex.getMessage());
					return;
				}
				String what = "kill_mobs=" + killMobs + ": " + cmd;
				if (marker.isRemoved() || text.isRemoved()) {
					h.fail("a spared entity was killed, " + what);
					return;
				}
				if (item.isAlive()) {
					h.fail("the dropped item was left, " + what);
					return;
				}
				if (pig.isAlive() != !killMobs) {
					h.fail("the pig was " + (pig.isAlive() ? "left" : "killed") + ", " + what);
					return;
				}
				dev.orbital.OrbitalMod.LOGGER.info("orbital test: {} took {} ({}): the pig {}, the marker and the text display left", what, n,
						killMobs ? "mobs and items" : "items only", pig.isAlive() ? "left" : "killed");
				pig.discard();
				marker.discard();
				text.discard();
			}
		}
		h.succeed();
	}

	private static net.minecraft.world.entity.Entity spawn(net.minecraft.world.entity.EntityType<?> type, net.minecraft.server.level.ServerLevel level,
			net.minecraft.core.BlockPos at) {
		var e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		e.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		e.setNoGravity(true);
		level.addFreshEntity(e);
		return e;
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void plasma(GameTestHelper h) {
		run(0, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void godly(GameTestHelper h) {
		run(1, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void blackhole(GameTestHelper h) {
		run(2, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void meteor(GameTestHelper h) {
		run(3, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void mothership(GameTestHelper h) {
		run(4, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void planetkiller(GameTestHelper h) {
		run(5, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void downfall(GameTestHelper h) {
		run(6, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void carpetbomb(GameTestHelper h) {
		run(13, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void payload(GameTestHelper h) {
		run(7, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void nuke(GameTestHelper h) {
		run(8, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void crystalbloom(GameTestHelper h) {
		run(9, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void sinkhole(GameTestHelper h) {
		run(10, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void rod(GameTestHelper h) {
		run(11, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void supercell(GameTestHelper h) {
		run(12, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void tsunami(GameTestHelper h) {
		run(14, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void convergence(GameTestHelper h) {
		run(17, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void hurricane(GameTestHelper h) {
		run(15, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void skybreak(GameTestHelper h) {
		run(16, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void supervolcano(GameTestHelper h) {
		run(20, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void fold(GameTestHelper h) {
		run(18, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void worldeater(GameTestHelper h) {
		run(19, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void sixstars(GameTestHelper h) {
		run(22, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void colossi(GameTestHelper h) {
		run(23, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void earthquake(GameTestHelper h) {
		run(21, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void unloading(GameTestHelper h) {
		run(24, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void orrery(GameTestHelper h) {
		run(25, h);
	}

	@GameTest(maxTicks = MAX, setupTicks = 0)
	public void naughtylist(GameTestHelper h) {
		run(26, h);
	}
}
