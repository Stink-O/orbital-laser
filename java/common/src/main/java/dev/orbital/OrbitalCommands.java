package dev.orbital;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import dev.orbital.platform.Services;
import java.util.function.ObjIntConsumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * `/orbital`: every subcommand, built as the server registers its commands (OrbitalMod.init hands `register` to Events.COMMANDS).
 * Most set one of the player's choices (Settings.Player) and tell their client, which keeps it (SettingsNet.apply); `fire`, `stop`,
 * `give`, `skip`, `ticks` and `flyspeed` are for ops (ServerRules.mayOpCommand). The Rust's counterpart is lib.rs's command
 * handler (`/orbital` there is Horizon's own command API); the port adds `fire`, `ticks`, `debris`, `dhdepth`, `dhwarp`, `farfog`,
 * `lite` and the multiplayer rules. `stop` is also the wheel's STOP STRIKE (StopLatch).
 */
public final class OrbitalCommands {
	private OrbitalCommands() {}

	/** The `/orbital` tree, read afresh with the server's rules (config/orbital-server.properties) each time commands are built. */
	static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, Commands.CommandSelection environment) {
		// [multiplayer] who may fire on a server, and [pack] the pack rules (config/orbital-server.properties; ServerRules), read as
		// the server starts and on /reload; the file is written with its defaults (single player too). `/orbital` itself is open to
		// every player (as Create's and AE2's commands are); give, fire, stop, flyspeed, skip and ticks ask for an op (ServerRules.mayOpCommand)
		ServerRules.load();
		var root = Commands.literal("orbital")
			.then(Commands.literal("give").requires(ServerRules::mayOpCommand).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				p.getInventory().add(new ItemStack(OrbitalItems.DESIGNATOR));
				say(p, "Orbital Override added to your inventory");
				return 1;
			}))
			.then(Commands.literal("terrain")
				.then(Commands.literal("on").executes(ctx -> terrain(ctx.getSource().getPlayerOrException(), true)))
				.then(Commands.literal("off").executes(ctx -> terrain(ctx.getSource().getPlayerOrException(), false))))
			// (fires the loaded laser at what the player looks at, as holding the designator does: for scripts, tools/mcctl.py)
			.then(Commands.literal("fire").requires(ServerRules::mayOpCommand).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				if (!mayFire(ctx.getSource(), p)) {
					return 0;
				}
				FarTarget.Hit hit = FarTarget.pick(p, DesignatorItem.RANGE);
				if (hit == null) {
					ctx.getSource().sendFailure(Component.literal("No target in range"));
					return 0;
				}
				return DesignatorItem.fire(p, hit) ? 1 : 0;
			}))
			// (for ops: anyone else stops their own strikes with the wheel's STOP STRIKE, SettingsNet.StopStrike)
			.then(Commands.literal("stop").requires(ServerRules::mayOpCommand).executes(ctx -> {
				ServerPlayer sp = ctx.getSource().getPlayer();
				String failed = stop(ctx.getSource().getServer(), sp);
				if (failed != null) {
					ctx.getSource().sendFailure(Component.literal(failed));
					return 0;
				}
				// (the reply to the command typed: in chat for a player, as any command's; the console's not broadcast to every op's chat)
				if (sp == null) {
					ctx.getSource().sendSuccess(() -> Component.literal("Strike stopped"), false);
				} else {
					say(sp, "Strike stopped");
				}
				return 1;
			}))
			// [multiplayer] the server's ticks, the strikes' own work in them (world/TickClock), for an op or the console:
			// `/orbital ticks` the last 100, `/orbital ticks reset` then `/orbital ticks stats` every tick since
			.then(Commands.literal("ticks")
				.requires(ServerRules::mayOpCommand)
				.executes(ctx -> {
					String t = dev.orbital.world.TickClock.ticks();
					ctx.getSource().sendSuccess(() -> Component.literal("ticks " + t), false);
					return 1;
				})
				.then(Commands.literal("reset").executes(ctx -> {
					dev.orbital.world.TickClock.reset();
					ctx.getSource().sendSuccess(() -> Component.literal("ticks reset"), false);
					return 1;
				}))
				.then(Commands.literal("stats").executes(ctx -> {
					String t = dev.orbital.world.TickClock.stats();
					ctx.getSource().sendSuccess(() -> Component.literal("tickstats " + t), false);
					return 1;
				})));
		for (Laser laser : Laser.ALL) {
			var node = Commands.literal(laser.key()).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				if (ServerRules.laserDisabled(laser.key())) { // [pack]
					ctx.getSource().sendFailure(Component.literal(laser.title() + " is switched off here (config/orbital-server.properties)"));
					return 0;
				}
				if (!Season.open(laser.key(), Settings.of(p.getUUID()))) {
					ctx.getSource().sendFailure(Component.literal(Season.closed(laser)));
					return 0;
				}
				Settings.of(p.getUUID()).laser = laser.key();
				SettingsNet.apply(p, "laser", laser.key());
				FireHold.loaded(p, laser.key());
				say(p, "Loaded " + laser.title());
				return 1;
			});
			if (laser == Laser.WORLD_EATER) {
				// `/orbital worldeater hunt|scripted`: its take (the next strike's), as the wheel's TAKE row
				for (String v : new String[] {"hunt", "scripted"}) {
					node = node.then(Commands.literal(v).executes(ctx -> {
						ServerPlayer p = ctx.getSource().getPlayerOrException();
						Settings.of(p.getUUID()).weScripted = v.equals("scripted");
						SettingsNet.apply(p, "worldeater", v);
						say(p, "World Eater: " + (v.equals("scripted") ? "SCRIPTED, the one-arch show" : "HUNT, it comes after you") + " (the next strike)");
						return 1;
					}));
				}
			}
			root = root.then(node);
		}
		root
			.then(Commands.literal("wheel").executes(ctx -> {
				Services.PLATFORM.send(ctx.getSource().getPlayerOrException(), new Net.OpenWheel());
				return 1;
			}))
			.then(choice("approach", new String[] {"ahead", "behind", "left", "right", "overhead"}, (s, i) -> s.approach = i))
			.then(choice("arrival", new String[] {"snap", "unfold", "warp"}, (s, i) -> s.arrival = i))
			.then(choice("colour", new String[] {"green", "red", "amber", "blue", "violet", "white"}, (s, i) -> s.colour = i))
			.then(Commands.literal("quality")
				.executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					Settings.Player s = Settings.of(p.getUUID());
					say(p, "Quality: " + (s.quality ? "full" : s.lite ? "performance" : "fast") + " (/orbital quality full, fast or performance)");
					return 1;
				})
				.then(Commands.literal("full").executes(ctx -> quality(ctx.getSource().getPlayerOrException(), true)))
				.then(Commands.literal("fast").executes(ctx -> quality(ctx.getSource().getPlayerOrException(), false)))
				.then(Commands.literal("performance").executes(ctx -> qualityPerformance(ctx.getSource().getPlayerOrException())))
				.then(Commands.literal("perf").executes(ctx -> qualityPerformance(ctx.getSource().getPlayerOrException()))))
			.then(Commands.literal("plasmafollow")
				.then(Commands.literal("on").executes(ctx -> plasmaFollow(ctx.getSource().getPlayerOrException(), true)))
				.then(Commands.literal("off").executes(ctx -> plasmaFollow(ctx.getSource().getPlayerOrException(), false))))
			.then(Commands.literal("plasmaversion")
				.then(Commands.literal("default").executes(ctx -> plasmaVersion(ctx.getSource().getPlayerOrException(), "default")))
				.then(Commands.literal("alternate").executes(ctx -> plasmaVersion(ctx.getSource().getPlayerOrException(), "alternate")))
				.then(Commands.literal("legacy").executes(ctx -> plasmaVersion(ctx.getSource().getPlayerOrException(), "legacy"))))
			.then(Commands.literal("shadow")
				.then(Commands.literal("on").executes(ctx -> shadow(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> shadow(ctx.getSource().getPlayerOrException(), "off"))))
			.then(lite())
			.then(Commands.literal("dhdepth")
				.then(Commands.literal("on").executes(ctx -> dhDepth(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> dhDepth(ctx.getSource().getPlayerOrException(), "off"))))
			// [farfog] the strike passes fogged by the strike's own distance (on without Distant Horizons by default): ClientState.farFog
			// [farland] the far land without Distant Horizons (auto by default, kept by the client): client/farland/FarLand.mode
			.then(Commands.literal("farland")
				.then(Commands.literal("on").executes(ctx -> farLand(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> farLand(ctx.getSource().getPlayerOrException(), "off")))
				.then(Commands.literal("auto").executes(ctx -> farLand(ctx.getSource().getPlayerOrException(), "auto")))
				.then(Commands.literal("always").executes(ctx -> farLand(ctx.getSource().getPlayerOrException(), "always"))))
			// [auto] FOLD SMOOTHING: the Fold's early grid, decided by the mod each strike (auto, the default) or forced; kept by the client
			.then(Commands.literal("foldearly")
				.then(Commands.literal("auto").executes(ctx -> foldEarly(ctx.getSource().getPlayerOrException(), "auto")))
				.then(Commands.literal("on").executes(ctx -> foldEarly(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> foldEarly(ctx.getSource().getPlayerOrException(), "off"))))
			.then(Commands.literal("farfog")
				.then(Commands.literal("on").executes(ctx -> farFog(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> farFog(ctx.getSource().getPlayerOrException(), "off")))
				.then(Commands.literal("auto").executes(ctx -> farFog(ctx.getSource().getPlayerOrException(), "auto"))))
			.then(Commands.literal("dhwarp")
				.then(Commands.literal("on").executes(ctx -> dhWarp(ctx.getSource().getPlayerOrException(), "on")))
				.then(Commands.literal("off").executes(ctx -> dhWarp(ctx.getSource().getPlayerOrException(), "off")))
				.then(Commands.literal("all").executes(ctx -> dhWarp(ctx.getSource().getPlayerOrException(), "all"))))
			.then(impactFrames())
			.then(blast("payloadsound", "Payload", (s, alt) -> s.payloadAlt = alt, s -> s.payloadAlt))
			.then(blast("nukesound", "Nuke", (s, alt) -> s.nukeAlt = alt, s -> s.nukeAlt))
			.then(choice("hud", new String[] {"on", "off"}, (s, i) -> s.hud = i == 0))
			.then(choice("messages", new String[] {"on", "off"}, (s, i) -> s.messages = i == 0))
			.then(knockback())
			.then(skySound())
			// [debris] the blocks this player's strikes throw: falling block entities (as ever) or instanced (dev.orbital.debris)
			.then(choice("debris", new String[] {"entities", "instanced"}, (s, i) -> s.debrisInstanced = i == 1))
			// SEASONAL EVENTS: the Naughty List any day; off, only on the game's own Christmas (Season)
			.then(choice("seasonal", new String[] {"on", "off"}, (s, i) -> s.seasonal = i == 0))
			.then(follow())
			.then(seed())
			.then(foldPattern())
			.then(choice("carryview", new String[] {"turn", "still"}, (s, i) -> s.carryTurn = i == 0))
			.then(Commands.literal("flyspeed").requires(ServerRules::mayOpCommand)
				.then(Commands.literal("reset").executes(ctx -> flySpeed(ctx.getSource().getPlayerOrException(), 1f)))
				.then(Commands.argument("times", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(SettingsNet.FLY_MIN, SettingsNet.FLY_MAX))
					.executes(ctx -> flySpeed(ctx.getSource().getPlayerOrException(),
							FloatArgumentType.getFloat(ctx, "times")))))
			.then(Commands.literal("skip").requires(ServerRules::mayOpCommand)
				.then(Commands.argument("seconds", FloatArgumentType.floatArg(0f, 120f))
					.executes(ctx -> {
						ServerPlayer p = ctx.getSource().getPlayerOrException();
						float t = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "seconds");
						if (Settings.of(p.getUUID()).terrain && t > 0f) {
							ctx.getSource().sendFailure(Component.literal(
									"Skipping leaves out what the strike does to the land before then: /orbital terrain off first"));
							return 0;
						}
						Settings.of(p.getUUID()).skip = t;
						say(p, "The next strike starts " + (t == Math.rint(t) ? String.valueOf((long) t) : String.valueOf(t)) + " s in");
						return 1;
					})));
		dispatcher.register(root);
	}

	/**
	 * `/orbital NAME option`: one literal per option, each storing its index in the player's settings and telling the player's
	 * client, which keeps it (SettingsNet.apply: the option's name, or for approach, arrival and colour its index).
	 */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> choice(String name, String[] options,
			ObjIntConsumer<Settings.Player> set) {
		var node = Commands.literal(name);
		boolean indexed = name.equals("approach") || name.equals("arrival") || name.equals("colour");
		for (int i = 0; i < options.length; i++) {
			int idx = i;
			node = node.then(Commands.literal(options[idx]).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				set.accept(Settings.of(p.getUUID()), idx);
				SettingsNet.apply(p, name, indexed ? String.valueOf(idx) : options[idx]);
				say(p, Character.toUpperCase(name.charAt(0)) + name.substring(1) + ": " + options[idx]);
				return 1;
			}));
		}
		return node;
	}

	/** `/orbital knockback on|off`: the Nuke's and the Rod's push, the Hurricane's and the Tsunami's carry, the World Eater's knock and swallow. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> knockback() {
		var node = Commands.literal("knockback").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			say(p, "Knockback: " + (Settings.of(p.getUUID()).knock ? "on" : "off") + " (/orbital knockback on or off)");
			return 1;
		});
		for (String v : new String[] {"on", "off"}) {
			node = node.then(Commands.literal(v).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				Settings.of(p.getUUID()).knock = v.equals("on");
				SettingsNet.apply(p, "knockback", v);
				say(p, "Knockback " + v + " (the Nuke's and the Rod's push on you, the Hurricane's and the Tsunami's carry, the World Eater's swallow)");
				return 1;
			}));
		}
		return node;
	}

	/**
	 * `/orbital skysound on|off`: the Orrery's sky sound, the sky's own under its strike (four far voices and the sun's and moon's
	 * whooshes), from the next strike (on unless set; kept by the client).
	 */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> skySound() {
		var node = Commands.literal("skysound").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			say(p, "Sky sound: " + (Settings.of(p.getUUID()).skySound ? "on" : "off") + " (/orbital skysound on or off)");
			return 1;
		});
		for (String v : new String[] {"on", "off"}) {
			node = node.then(Commands.literal(v).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				Settings.of(p.getUUID()).skySound = v.equals("on");
				SettingsNet.apply(p, "skysound", v);
				say(p, "Sky sound: " + v + " (the sky's own sound, from far off, under the ORRERY's strike, from the next one)");
				return 1;
			}));
		}
		return node;
	}

	/** `/orbital follow on|off`, `/orbital follow distance N`: the follow camera round the Nuke's or the Payload's bomb (the client runs it). */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> follow() {
		var node = Commands.literal("follow").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			Settings.Player s = Settings.of(p.getUUID());
			say(p, "Follow camera: " + (s.follow ? "on" : "off") + ", " + blocks(s.followDistance) + " blocks out (/orbital follow on|off, /orbital follow distance N)");
			return 1;
		});
		for (String v : new String[] {"on", "off"}) {
			node = node.then(Commands.literal(v).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				Settings.of(p.getUUID()).follow = v.equals("on");
				SettingsNet.apply(p, "follow", v);
				say(p, "Follow camera " + v + " (an orbit round the Nuke's or the Payload's bomb as it comes in, the mouse turning it; then the fireball and the cloud)");
				return 1;
			}));
		}
		return node.then(Commands.literal("distance")
				.executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					say(p, "Follow camera distance: " + blocks(Settings.of(p.getUUID()).followDistance) + " blocks (/orbital follow distance N, "
							+ blocks(Settings.FOLLOW_MIN) + " to " + blocks(Settings.FOLLOW_MAX) + ")");
					return 1;
				})
				.then(Commands.argument("blocks", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg())
						.executes(ctx -> {
							ServerPlayer p = ctx.getSource().getPlayerOrException();
							double d = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(ctx, "blocks");
							if (!Double.isFinite(d)) {
								ctx.getSource().sendFailure(Component.literal("/orbital follow distance N (" + blocks(Settings.FOLLOW_MIN) + " to " + blocks(Settings.FOLLOW_MAX) + " blocks)"));
								return 0;
							}
							d = Math.max(Settings.FOLLOW_MIN, Math.min(Settings.FOLLOW_MAX, d));
							Settings.of(p.getUUID()).followDistance = d;
							SettingsNet.apply(p, "followdistance", String.valueOf(d));
							say(p, "Follow camera orbits " + blocks(d) + " blocks from the bomb");
							return 1;
						})));
	}

	private static String blocks(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
	}

	/** `/orbital seed N|lock|random`: LOCK SEED, every strike the same look (the trail, the cloud), or a fresh one each strike. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> seed() {
		String range = Settings.SEED_MIN + "-" + Settings.SEED_MAX;
		return Commands.literal("seed")
				.executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					Settings.Player s = Settings.of(p.getUUID());
					say(p, s.seedLock >= 0 ? "Seed: held at " + s.seedLock + " (/orbital seed random | lock | N)"
							: s.lastSeed >= 0 ? "Seed: random, the last strike's was " + s.lastSeed + " (/orbital seed lock to keep it)"
							: "Seed: random, a fresh look every strike (/orbital seed N to hold one, " + range + ")");
					return 1;
				})
				.then(Commands.literal("random").executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					setSeed(p, -1);
					say(p, "Seed: random (a fresh look every strike)");
					return 1;
				}))
				.then(Commands.literal("lock").executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					Settings.Player s = Settings.of(p.getUUID());
					if (s.lastSeed < 0) {
						ctx.getSource().sendFailure(Component.literal("No strike yet to take the seed of: /orbital seed N (" + range + ")"));
						return 0;
					}
					setSeed(p, s.lastSeed);
					say(p, "Seed: held at " + s.lastSeed + " (the last strike's look, every strike; /orbital seed random to free it)");
					return 1;
				}))
				.then(Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(Settings.SEED_MIN, Settings.SEED_MAX))
						.executes(ctx -> {
							ServerPlayer p = ctx.getSource().getPlayerOrException();
							int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n");
							setSeed(p, n);
							say(p, "Seed: held at " + n + " (the same look every strike; /orbital seed random to free it)");
							return 1;
						}));
	}

	private static void setSeed(ServerPlayer p, int n) {
		Settings.of(p.getUUID()).seedLock = n;
		SettingsNet.apply(p, "seed", n < 0 ? "random" : String.valueOf(n));
	}

	/** The Fold's crease patterns (fold.rs's FD_PATTERNS): the command's letter, the wheel's name, what it looks like. */
	public static final String[][] FOLD_PATTERNS = {{"a", "UMBRELLA", "Umbrella: creases and rings, flat panels, the clearest"},
			{"b", "WATERBOMB", "Waterbomb: an X across every panel, its middle up or down"},
			{"c", "DIAGONAL", "Diagonal: a fold across every panel, in diamonds"}};

	/** `/orbital foldpattern a|b|c` (or its name): the Fold's crease pattern, the next strike's. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> foldPattern() {
		var node = Commands.literal("foldpattern").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			say(p, "Fold pattern: " + FOLD_PATTERNS[Settings.of(p.getUUID()).foldPattern][1].toLowerCase(java.util.Locale.ROOT)
					+ " (/orbital foldpattern a, b or c)");
			return 1;
		});
		for (int k = 0; k < FOLD_PATTERNS.length; k++) {
			final int idx = k;
			for (String v : new String[] {FOLD_PATTERNS[k][0], FOLD_PATTERNS[k][1].toLowerCase(java.util.Locale.ROOT)}) {
				node = node.then(Commands.literal(v).executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					Settings.of(p.getUUID()).foldPattern = idx;
					SettingsNet.apply(p, "foldpattern", String.valueOf(idx));
					say(p, "Fold pattern: " + FOLD_PATTERNS[idx][1].toLowerCase(java.util.Locale.ROOT) + " (the next strike's)");
					return 1;
				}));
			}
		}
		return node;
	}

	private static int quality(ServerPlayer p, boolean full) {
		Settings.of(p.getUUID()).quality = full;
		Settings.of(p.getUUID()).lite = false;
		SettingsNet.apply(p, "quality", full ? "full" : "fast");
		say(p, "Quality " + (full ? "full: every pixel" : "fast: the Payload's, the Nuke's and the Rod's smoke at half size"));
		return 1;
	}

	/** `/orbital quality performance` (or `perf`): FAST's passes, and the World Eater at its lightest (lib.rs's `set_quality_tier(true, true)`). */
	private static int qualityPerformance(ServerPlayer p) {
		Settings.of(p.getUUID()).quality = false;
		Settings.of(p.getUUID()).lite = true;
		SettingsNet.apply(p, "quality", "performance");
		say(p, "Quality performance: as fast, and the World Eater drawn at its lightest");
		return 1;
	}

	/** `/orbital impactframes on|off|blackflash|kanada|cinematic`: the Rod from God's stark frames as it strikes; kept by the player's client. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> impactFrames() {
		var node = Commands.literal("impactframes").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			say(p, "Impact frames: " + Settings.of(p.getUUID()).impact + " (/orbital impactframes kanada, blackflash, cinematic or off)");
			return 1;
		});
		for (String v : new String[] {"on", "off", "blackflash", "kanada", "cinematic"}) {
			node = node.then(Commands.literal(v).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				Settings.Player s = Settings.of(p.getUUID());
				s.impact = v.equals("on") ? (s.impact.equals("off") ? "kanada" : s.impact) : v;
				SettingsNet.apply(p, "impactframes", v);
				say(p, v.equals("on") || v.equals("off") ? "Impact frames " + v + " (the Rod from God's stark flash frames as it strikes)" : "Impact frames: " + v);
				return 1;
			}));
		}
		return node;
	}

	/**
	 * `/orbital dhwarp on|off|all` (not kept): whether Distant Horizons' far land moves with a strike's world warp (client/warp/DhWarp);
	 * `all` also under a warp that leaves far land where it is (the Earthquake's), for looking at.
	 */
	private static int dhWarp(ServerPlayer p, String v) {
		SettingsNet.apply(p, "dhwarp", v);
		say(p, "Distant Horizons' far land under a world warp: " + v);
		return 1;
	}

	/**
	 * [farland] `/orbital farland on|off|auto|always` (kept by the client; auto by default): the far land, a coarse land past the render
	 * distance (client/farland); auto draws it under strikes, only without Distant Horizons or Voxy, on even beside them; always all the
	 * time, following the player, only without Distant Horizons or Voxy (beside them as auto).
	 */
	/**
	 * [auto] `/orbital foldearly auto|on|off` (kept by the client; auto by default): FOLD SMOOTHING, the Fold's early grid (its far land
	 * as a grid and the real land past 128 blocks cut from the ripples on, client/warp/FoldAuto): auto decides each strike from this PC's
	 * frame times, on and off force it.
	 */
	private static int foldEarly(ServerPlayer p, String v) {
		SettingsNet.apply(p, "foldearly", v);
		say(p, "Fold smoothing: " + v + (v.equals("auto") ? " (decided each strike from this PC's frame times)" : ""));
		return 1;
	}

	private static int farLand(ServerPlayer p, String v) {
		SettingsNet.apply(p, "farland", v);
		say(p, "Far land: " + v + switch (v) {
			case "auto" -> " (under strikes, only without Distant Horizons or Voxy)";
			case "always" -> " (all the time and following you, only without Distant Horizons or Voxy: beside them it acts as auto, which draws none)";
			default -> "";
		});
		return 1;
	}

	/**
	 * [farfog] `/orbital farfog on|off|auto` (kept by the client; auto by default): the strike passes' fog taken from how far off the
	 * strike lies, not the render distance, so a strike past it is not lost in fog; auto is on without Distant Horizons.
	 */
	private static int farFog(ServerPlayer p, String v) {
		SettingsNet.apply(p, "farfog", v);
		say(p, "Far fog: " + v + (v.equals("auto") ? " (on without Distant Horizons, off with it)" : "")
				+ " (strikes past the render distance fogged by their own distance)");
		return 1;
	}

	/** `/orbital dhdepth on|off` (not kept): whether the strike passes fold Distant Horizons' far terrain into their depth. */
	private static int dhDepth(ServerPlayer p, String v) {
		SettingsNet.apply(p, "dhdepth", v);
		say(p, "Distant Horizons' depth in the strike effects " + v);
		return 1;
	}

	/**
	 * [lite] `/orbital lite LASER on|off` (not kept; off by default): that laser's look-similar lighter version at QUALITY FAST, for
	 * the owner to judge side by side (client/fx/Looks.LITE_FILES; java/docs/round-2026-12-01-port/lite.md). `all`: every one.
	 */
	private static final String[] LITE = {"crystalbloom", "all"};

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> lite() {
		var root = Commands.literal("lite");
		for (String l : LITE) {
			root = root.then(Commands.literal(l)
					.then(Commands.literal("on").executes(ctx -> lite(ctx.getSource().getPlayerOrException(), l, "on")))
					.then(Commands.literal("off").executes(ctx -> lite(ctx.getSource().getPlayerOrException(), l, "off"))));
		}
		return root;
	}

	private static int lite(ServerPlayer p, String laser, String v) {
		SettingsNet.apply(p, "lite", laser + " " + v);
		say(p, "Lite " + laser + ": " + v + " (QUALITY FAST only)");
		return 1;
	}

	/** `/orbital plasmaversion default|alternate|legacy`: which Plasma fires, as the wheel's VERSION row. */
	private static int plasmaVersion(ServerPlayer p, String v) {
		Settings.of(p.getUUID()).plasmaVersion = dev.orbital.plasma.PsTable.versionOf(v);
		SettingsNet.apply(p, "plasmaversion", v);
		say(p, "Plasma version: " + v);
		return 1;
	}

	/** `/orbital plasmafollow on|off`: whether the Plasma goes where its firer looks, as the wheel's FOLLOW CURSOR row (the next strike). */
	private static int plasmaFollow(ServerPlayer p, boolean on) {
		Settings.of(p.getUUID()).plasmaSteer = on;
		SettingsNet.apply(p, "plasmafollow", on ? "on" : "off");
		say(p, on ? "The Plasma follows your cursor" : "The Plasma stays where you fire it");
		return 1;
	}

	private static int shadow(ServerPlayer p, String v) {
		SettingsNet.apply(p, "shadow", v);
		say(p, "Cloud shadows " + v);
		return 1;
	}

	/** `/orbital payloadsound|nukesound [main|alt]`: which blast the strike plays; kept by the player's client. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> blast(
			String cmd, String name, java.util.function.BiConsumer<Settings.Player, Boolean> set,
			java.util.function.Predicate<Settings.Player> get) {
		java.util.function.Function<Boolean, String> said = alt -> alt ? "alternative" : "main";
		var node = Commands.literal(cmd).executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			say(p, name + " blast: " + said.apply(get.test(Settings.of(p.getUUID()))) + " (/orbital " + cmd + " main or alt)");
			return 1;
		});
		for (String v : new String[] {"main", "alt"}) {
			node = node.then(Commands.literal(v).executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				set.accept(Settings.of(p.getUUID()), v.equals("alt"));
				SettingsNet.apply(p, cmd, v);
				say(p, name + " blast: " + said.apply(v.equals("alt")));
				return 1;
			}));
		}
		return node;
	}

	private static int flySpeed(ServerPlayer p, float times) {
		SettingsNet.setFly(p, times);
		SettingsNet.apply(p, "flyspeed", String.valueOf(times)); // (the wheel's bar shows it)
		say(p, times == 1f ? "Flying speed back to vanilla's (1x)" : "Flying speed " + (times == Math.rint(times) ? String.valueOf((long) times) : String.valueOf(times)) + "x");
		return 1;
	}

	private static int terrain(ServerPlayer p, boolean on) {
		Settings.of(p.getUUID()).terrain = on;
		SettingsNet.apply(p, "terrain", on ? "on" : "off");
		say(p, on ? "Terrain damage on" : "Terrain damage off");
		return 1;
	}

	/**
	 * [multiplayer] `/orbital stop` and the wheel's STOP STRIKE (SettingsNet.StopStrike): an op (or the console, `sp` null) stops
	 * every strike, anyone else only their own (ServerRules.mayStopAll); a fire still waiting for its effects is dropped too. Null
	 * when something stopped, else what to tell them; the caller tells them (the command in chat, as a reply to what was typed; the
	 * wheel over the hotbar, never in chat).
	 */
	static String stop(net.minecraft.server.MinecraftServer server, ServerPlayer sp) {
		boolean waited = sp != null && FireHold.cancel(sp);
		boolean all = ServerRules.mayStopAll(sp);
		int on = all ? Strike.count() : Strike.countOf(sp);
		if (on == 0 && !waited) {
			return all || Strike.count() == 0 ? "No strike under way" : "No strike of yours under way";
		}
		if (on > 0) {
			if (all) {
				Strike.stopAll(server);
			} else {
				Strike.stopOf(server, sp);
			}
		}
		return null;
	}

	/** [multiplayer] Whether `p` may fire here (ServerRules); if not, they are told so. */
	private static boolean mayFire(CommandSourceStack src, ServerPlayer p) {
		if (ServerRules.mayFire(p)) {
			return true;
		}
		src.sendFailure(Component.literal("Only operators may fire Orbital Laser strikes on this server"));
		return false;
	}

	/** A reply in the player's chat, as a command's. */
	static void say(ServerPlayer p, String text) {
		p.sendSystemMessage(Component.literal(text).withStyle(net.minecraft.ChatFormatting.AQUA), false);
	}
}
