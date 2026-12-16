package dev.orbital;

/**
 * A laser's own work beside its plan on the server: what lib.rs plays round the Rust's plan for a few lasers (the Tsunami's surge
 * and the Hurricane's wind carrying the firer, the Fold's level and its tether, the World Eater's QUALITY cap on falling blocks).
 * Set up by the laser's `LaserSpec` starter as its strike starts (the factories below), played by `Strike.step` every tick, stopped
 * once as the strike ends or is stopped (`Strike.endHand`). A plan's own per-tick hook (`Plan.Hand`, the World Eater's and the
 * Unloading's `Plan.HandTick`) is `Strike.hand`, not this.
 */
interface StrikeBeside {
	/** Before the tick's events are played. */
	default void before(Strike s) {}

	/** Whether a block command about to run is left out (its cost already spent; lib.rs's `carve` at QUALITY PERFORMANCE). */
	default boolean drops(String cmd, int tick) {
		return false;
	}

	/** After the tick's events and block commands, before the plan's hand. */
	default void after(Strike s) {}

	/** The strike is over (ended or stopped). */
	default void stop() {}

	/** Whether the strike's land stays held to its end while this runs (Strike's early release waits for it). */
	default boolean keepsLand() {
		return true;
	}

	// ---- each laser's ----

	/** Table word of the Fold's pass's params[10] (the land's lie). */
	int FD_LIE_WORD = 0;

	/** The Tsunami: the surge carries the firer once it has them (KNOCKBACK on). */
	static void tsunami(Strike s) {
		if (!s.opts.knock) {
			return;
		}
		var carrier = new dev.orbital.tsunami.TsCarrier(s.player, new dev.orbital.tsunami.TsGeo(s.bx, s.by, s.bz,
				new double[] {s.target.x, s.target.y, s.target.z}, s.me, s.shaderSeed));
		s.beside(new StrikeBeside() {
			@Override
			public void after(Strike st) {
				carrier.tick(st.tick * 0.05, st::runCommand);
			}

			@Override
			public void stop() {
				// (a stop left them carried until their client gave up waiting, and a creative player out of flight; Horizon lets go
				// at once, back into flight)
				carrier.stop();
			}
		});
	}

	/** The Hurricane: the wind carries the firer once it reaches them (KNOCKBACK on); its sounds follow them, as a plan's own. */
	static void hurricane(Strike s) {
		if (!s.opts.knock) {
			return;
		}
		var carrier = new dev.orbital.hurricane.HuCarrier(s.player, new double[] {s.bx + 0.5, s.by + 1.0, s.bz + 0.5});
		s.beside(new StrikeBeside() {
			@Override
			public void after(Strike st) {
				carrier.tick(st.tick * 0.05, c -> {
					if (!st.view.followingSound(c, false)) {
						st.runCommand(c);
					}
				});
			}

			@Override
			public void stop() {
				carrier.stop();
			}
		});
	}

	/**
	 * The Fold: its clock starts FD_LEAD under 0 (the droplet's fall out of the top of the sky; started part way in, none: lib.rs's
	 * `wait`); the land's level asked of the world as it fires and the pass's params[10] as it is then (table word 0), then again
	 * once the world has answered; and while its sphere is shut round the firer (FD_STAY, from FD_TETHER_ON), if they get further than
	 * FD_TETHER from where they fired, brought back (nothing shows of it: the warp's fw_stay takes all of it off by then), so the land
	 * on its walls stays loaded. (The Rust also holds their flight to vanilla's speed then; the port has no flight speed setting to hold.)
	 */
	static void fold(Strike s) {
		s.leadClock(dev.orbital.fold.FdGeo.FD_LEAD);
		double[] me = s.me;
		var level = new dev.orbital.fold.FdLevel(s.level, s.bx, s.by, s.bz, new double[] {s.target.x, s.target.y, s.target.z},
				me, s.shaderSeed, s.opts.foldPattern); // [features hook] the pattern
		float first = level.first();
		s.beside(new StrikeBeside() {
			@Override
			public void after(Strike st) {
				Float lie = level.poll();
				if (lie != null) {
					st.view.putWords(FD_LIE_WORD, new int[] {Float.floatToRawIntBits(lie)});
				}
				float t = st.tick * 0.05f;
				if (t < dev.orbital.fold.FdGeo.FD_TETHER_ON || t >= dev.orbital.fold.FdGeo.FD_STAY_TO) {
					return;
				}
				var p = st.player;
				double dx = p.getX() - me[0], dy = p.getY() - me[1], dz = p.getZ() - me[2];
				double far = Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (far > dev.orbital.fold.FdGeo.FD_TETHER) {
					double k = (dev.orbital.fold.FdGeo.FD_TETHER - 8.0) / far;
					st.runCommand("tp @s " + Plan.f2(me[0] + dx * k) + " " + Plan.f2(me[1] + dy * k) + " " + Plan.f2(me[2] + dz * k));
				}
			}
		});
		s.view.putWords(FD_LIE_WORD, new int[] {Float.floatToRawIntBits(first)});
	}

	/**
	 * The World Eater: its QUALITY tier, the firer's, each tick (lib.rs's `strike::we_set_tier`: a change takes effect at once), and at
	 * PERFORMANCE the falling blocks it summons capped, halved while the frames run long (lib.rs's `carve`, fallgov.rs). Its land goes
	 * early as any strike's (its plan's hand keeps it held while it carries).
	 */
	static void worldEater(Strike s) {
		var falls = new dev.orbital.worldeater.WeQuality.FallGov();
		s.beside(new StrikeBeside() {
			int[] cap;

			@Override
			public void before(Strike st) {
				int tier = Settings.weTier(st.opts);
				dev.orbital.worldeater.WeQuality.set(tier);
				boolean slow = dev.orbital.worldeater.WeQuality.slow(dev.orbital.world.BlockEdits.pending(st),
						st.level.getServer().getCurrentSmoothedTickTime() / 1000f);
				cap = tier == 0 ? dev.orbital.worldeater.WeQuality.limits(tier, slow) : null;
			}

			@Override
			public boolean drops(String cmd, int tick) {
				// (a falling block over the cap is left out, never delayed, its cost spent: lib.rs's `carve`)
				return cap != null && dev.orbital.worldeater.WeQuality.isFalling(cmd) && !falls.allow(tick, cap);
			}

			@Override
			public void stop() {
				if (falls.made + falls.dropped > 0) {
					Log.detail(OrbitalMod.LOGGER, "falling blocks: {} summoned, {} left out (fallgov)", falls.made, falls.dropped);
					falls.made = 0;
					falls.dropped = 0;
				}
			}

			@Override
			public boolean keepsLand() {
				return false;
			}
		});
	}

	/**
	 * The Orrery: a strike of it ends the last one's wreck in this world (lib.rs's `or_wreck::clear` as it fires), and its hand on the firer
	 * is set up (the rider's carry and handover, the effects it gives: OrHand), bound to this world and the firer so that the wreck it
	 * leaves is kept for them as it is armed (OrWrecks). The plan made the link a moment before, in the same call.
	 */
	static void orrery(Strike s) {
		dev.orbital.orrery.OrHand.Link link = dev.orbital.orrery.OrHand.Link.take();
		if (link == null) {
			return;
		}
		dev.orbital.orrery.OrWrecks.Site site = new dev.orbital.orrery.OrWrecks.LevelSite(s.level);
		dev.orbital.orrery.OrWrecks.SERVER.begin(site);
		link.bind(dev.orbital.orrery.OrWrecks.SERVER, site, s.player.getUUID());
		s.hand(new dev.orbital.orrery.OrHand(link, s.me));
		if (s.terrain) {
			landGate(s);
			landCopy(s);
		}
	}

	/**
	 * The saved copy of the land (job W2, {@code OrCopyServer}): every viewer is sent the chunks of the disc they do not have, once the cuts are
	 * in, and again as the land changes, so that their client draws the islands as the game's own land where it has not loaded it.
	 */
	private static void landCopy(Strike s) {
		if (!dev.orbital.orrery.OrCopyServer.ON) {
			return;
		}
		// (on a dedicated server too, since job W3; -Dorbital.orrery.copy=off turns it off everywhere)
		if (s.level.getServer().isDedicatedServer() && !dev.orbital.orrery.OrCopyServer.ON_SERVERS) {
			return;
		}
		var copy = dev.orbital.orrery.OrCopyServer.begin(s.level, s.id, s.bx + 0.5, s.bz + 0.5);
		s.beside(new StrikeBeside() {
			float last;

			@Override
			public void after(Strike st) {
				var viewers = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
				st.view.forViewers(viewers::add);
				last = st.tick * 0.05f;
				copy.tick(last, viewers, dev.orbital.world.BlockEdits.pending(st) || dev.orbital.world.edit.Resend.inFlight() > 0);
			}

			@Override
			public void stop() {
				// (a strike that ran its course keeps sending the copy what the land goes through after it; a stopped one is let go at once)
				copy.stop(last >= dev.orbital.orrery.OrGeo.OR_T_SWAP + 1.0f);
			}

			@Override
			public boolean keepsLand() {
				return false;
			}
		});
	}

	/**
	 * The Orrery's land gate (job D2b): every viewer is told, in a word of the strike's table, whether the land of the swap is all in
	 * the world ({@code OrLandGate}), which the client's hold of the old land waits for. Told {@code OUT} on the first tick and {@code IN} once every
	 * event due by the swap's last edit has been played and every edit of the strike has gone in and been sent to the clients.
	 */
	private static void landGate(Strike s) {
		var gate = new dev.orbital.orrery.OrLandGate.Gate();
		dev.orbital.orrery.OrLandGate.begin(gate);
		s.beside(new StrikeBeside() {
			@Override
			public void stop() {
				dev.orbital.orrery.OrLandGate.end(gate);
			}

			@Override
			public void after(Strike st) {
				float t = st.tick * 0.05f;
				if (gate.laying(t)) {
					// (the land of the swap laid in wide: a server of its own has no client to say it for it)
					dev.orbital.world.BlockEdits.hidden(true, dev.orbital.orrery.OrLandGate.HIDDEN_UNITS);
				}
				int w = gate.step(t, st.nextDue(), () -> dev.orbital.world.BlockEdits.pending(st) || dev.orbital.world.edit.Resend.inFlight() > 0
						|| dev.orbital.orrery.OrCopyServer.owed());
				if (w >= 0) {
					st.view.putWords(dev.orbital.orrery.OrLandGate.WORD_AT, new int[] {w});
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orrery: told the viewers the land is {} at {} s", w == dev.orbital.orrery.OrLandGate.IN ? "all in" : "not in", String.format(java.util.Locale.ROOT, "%.2f", st.tick * 0.05f));
				}
			}

			@Override
			public boolean keepsLand() {
				return false;
			}
		});
	}

	/**
	 * The Unloading: its anchor, which its sky's plates keep clear of the firer by, and with the terrain and KNOCKBACK on its void,
	 * which catches them when their chunk goes and carries them to the last one (lib.rs plays both beside the plan): a hand.
	 */
	static void unloading(Strike s) {
		s.hand(dev.orbital.unloading.UlHand.start(s.level, s.bx, s.by, s.bz, s.shaderSeed, s.me, s.terrain && s.opts.knock,
				s.opts.carryTurn));
	}
}
