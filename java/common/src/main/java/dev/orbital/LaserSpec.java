package dev.orbital;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * How the server plays each laser: one entry a laser, read in one place (the port's own descriptor; Horizon's lib.rs decides these
 * by laser inside its playback). `Laser` is lasers.rs's list (crater numbers, words, sounds, the pass number); this is the rest:
 * which plan to call and with which of the player's choices, how much land it holds (strikes.max_weight), how that land is held
 * (simulated or load-only), what its pass is first sent, and the laser's own work beside its plan (a carry, the Fold's level, the
 * World Eater's QUALITY cap).
 *
 * <p>Read by: `Strike` (start, playback, land), `Settings.length`, `Strikes`'s weight, and the tests that call a plan
 * (LaserParityTest and so GoldenPlanTest and PlanBenchTest, StrikeWeightTest). None of them keeps a list of lasers of its own.
 * `LaserSpecTest` fails while a laser has no entry here (or one entry too many).
 *
 * <p>A new laser: its constant in `Laser` (and `Laser.ALL`), and one `b(...)` entry below. Nothing else on the server side.
 */
public final class LaserSpec {
	/**
	 * A plan asked for: the target block (bx, by, bz) and the point hit (px, py, pz), terrain damage, the dimension's id
	 * (world/Heights), the shader seed, where the firer stands (`me`), the laser's own option (`variant`: its approach, blast,
	 * crease pattern or take; 0 for a laser with none), `live` (true in the game: a plan that has parts lib.rs plays beside the
	 * Rust's plan makes them too, the Earthquake's hand; false for the parity dumps, which are the Rust's plan alone), and where
	 * the firer is now (`playerNow`: never null; it may answer null, "where they stood"), whether the player has the Orrery's sky sound on
	 * (`skySound`) and the world's clock in ticks (`dayTime`; -1: none, as in the dumps).
	 */
	public record Shot(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim, float seed,
			double[] me, int variant, boolean live, Supplier<double[]> playerNow, boolean skySound, long dayTime) {
		/** A shot with no sky sound and no clock (the parity dumps': the Rust's plan alone; the Orrery's sky sound is lib.rs's, beside its plan). */
		public Shot(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim, float seed,
				double[] me, int variant, boolean live, Supplier<double[]> playerNow) {
			this(laser, bx, by, bz, px, py, pz, terrain, dim, seed, me, variant, live, playerNow, false, -1L);
		}
	}

	/** A laser's plan: every event of its strike (lib.rs's `strike::plan` for it). */
	@FunctionalInterface
	public interface Planner {
		List<Plan.Ev> plan(Shot s);
	}

	/** Where a laser really strikes, given the point aimed at and where the firer stands; null: where it was aimed. */
	@FunctionalInterface
	public interface Aim {
		double[] aim(double[] point, double[] me);
	}

	/**
	 * The laser's own work beside its plan, set up as its strike starts (after `/orbital skip`, before the strike is announced):
	 * a StrikeBeside (Strike.beside), a hand (Strike.hand), table words (Strike.view), the clock started early (Strike.leadClock).
	 */
	@FunctionalInterface
	public interface Starter {
		void start(Strike s);
	}

	private final Laser laser;
	private final Planner planner;
	private final ToIntFunction<Settings.Player> variant;
	private final int weight;
	private final int simRadius;
	private final boolean simAlways;
	private final int landRadius;
	private final int ownLand;
	private final int landFirst;
	private final boolean clearsTable;
	private final boolean terrainInArrival;
	private final boolean landedClock;
	private final dev.orbital.world.Leftovers.Policy pieces;
	private final Aim aim;
	private final Starter starter;
	private final java.util.function.ToDoubleFunction<Settings.Player> length;

	private LaserSpec(B b) {
		this.laser = b.laser;
		this.planner = b.planner;
		this.variant = b.variant;
		this.weight = b.weight;
		this.simRadius = b.simRadius;
		this.simAlways = b.simAlways;
		this.landRadius = b.landRadius;
		this.ownLand = b.ownLand;
		this.landFirst = b.landFirst;
		this.clearsTable = b.clearsTable;
		this.pieces = b.pieces;
		this.terrainInArrival = b.terrainInArrival;
		this.landedClock = b.landedClock;
		this.aim = b.aim;
		this.starter = b.starter;
		this.length = b.length;
	}

	public Laser laser() {
		return laser;
	}

	/** Its plan for this shot. */
	public List<Plan.Ev> plan(Shot s) {
		return planner.plan(s);
	}

	/** Its own option from the player's choices (`Shot.variant`): 0 for a laser with none. */
	public int variant(Settings.Player opts) {
		return variant.applyAsInt(opts);
	}

	/**
	 * Its weight with terrain on: the chunks its plan force-loads for a target far from the firer (its `forceload add` boxes, every
	 * chunk once; the World Eater's are made as it goes, so its figure is its game test's peak). strikes.max_weight's measure before
	 * a strike is planned; kept in step with the plans by StrikeWeightTest.
	 */
	public int weight() {
		return weight;
	}

	/**
	 * Blocks round the target simulated from the start, the rest of its force-loaded land loaded only (StrikeLand.LAND_TICKET); -1: its
	 * forceloads hold vanilla-forced-like, simulated chunks (StrikeLand.FORCED_TICKET). StrikeLand's SIM_RADIUS note says why each.
	 */
	public int simRadius() {
		return simRadius;
	}

	/** Its land is load-only even under `-Dorbital.landsim=off` (the Supervolcano: its ~4,000 chunks did not fit otherwise). */
	public boolean simAlways() {
		return simAlways;
	}

	/** The radius of its load-only tickets: 2, the forced ticket's, or 0 (the Supervolcano). */
	public int landRadius() {
		return landRadius;
	}

	/**
	 * Blocks round a far target the strike force-loads itself (Strike.ownLand: the near lasers, whose plans load nothing); 0 none.
	 */
	public int ownLand() {
		return ownLand;
	}

	/**
	 * Blocks round the target whose chunks a shot of this laser waits for, loaded to FULL on the server, before its strike begins
	 * (FireHold, StrikeLand.Early); 0: it does not wait, as every laser but the Orrery. The Orrery's islands' undersides are cuts made
	 * in the first seconds and a chunk not loaded then was left out for good (and its heights, land read and shadow map with it).
	 */
	public int landFirst() {
		return landFirst;
	}

	/**
	 * Whether its viewers are sent an empty table before the strike, as lib.rs sends every strike's data at its start (the passes
	 * from the Crystal Bloom on build theirs as it plays). Not for the first seven lasers (`keepsTable`): their passes read no
	 * table, or the Black Hole's and the Meteor Storm's one the client writes itself.
	 */
	public boolean clearsTable() {
		return clearsTable;
	}

	/**
	 * How the sweep after the strike (world/Leftovers) treats what it leaves hanging: SWEEP (the default: pieces through their faces
	 * taken away), DIAGONAL (through edges and corners between solid blocks too, for pieces built in steps or lying on an edge) or
	 * KEEP (not swept: the laser leaves pieces in the air by design). A new laser that leaves pieces in the air on purpose says KEEP.
	 */
	public dev.orbital.world.Leftovers.Policy pieces() {
		return pieces;
	}

	/** Whether Net.StrikeFx's `arrival` carries terrain damage (1/0) for its pass instead of the ship's ARRIVAL. */
	public boolean terrainInArrival() {
		return terrainInArrival;
	}

	/** Whether its pass keeps a landed-pieces clock at table word StrikeViewers.CB_LANDED (the Crystal Bloom's params[14]). */
	public boolean landedClock() {
		return landedClock;
	}

	/** Where it really strikes (null: where it was aimed). */
	double[] aim(double[] point, double[] me) {
		return aim == null ? null : aim.aim(point, me);
	}

	/** Its own work beside the plan, set up on `s` (nothing for most lasers). */
	void start(Strike s) {
		if (starter != null) {
			starter.start(s);
		}
	}

	/** How long its strike lasts for this player (seconds): the laser's own length but where a choice changes it. */
	public float length(Settings.Player opts) {
		return length == null ? laser.length() : (float) length.applyAsDouble(opts);
	}

	// ---- the table ----

	private static final Map<String, LaserSpec> BY_KEY = new LinkedHashMap<>();
	/** Every entry, in Laser.ALL's order. */
	public static final List<LaserSpec> ALL;

	/** The entry for this laser, or null if it has none (LaserSpecTest makes sure every laser has one). */
	public static LaserSpec of(Laser laser) {
		return laser == null ? null : BY_KEY.get(laser.key());
	}

	/** The entry for this laser key, or null. */
	public static LaserSpec of(String key) {
		return key == null ? null : BY_KEY.get(key);
	}

	/** The entry for this laser, or an error naming it: a laser with no entry here is a mistake (LaserSpecTest). */
	public static LaserSpec require(Laser laser) {
		LaserSpec s = of(laser);
		if (s == null) {
			throw new IllegalStateException("no LaserSpec entry for the laser " + (laser == null ? null : laser.key()));
		}
		return s;
	}

	/** One entry's builder. */
	private static final class B {
		final Laser laser;
		Planner planner;
		ToIntFunction<Settings.Player> variant = o -> 0;
		int weight;
		int simRadius = -1;
		boolean simAlways;
		int landRadius = 2;
		int ownLand;
		int landFirst;
		boolean clearsTable = true;
		dev.orbital.world.Leftovers.Policy pieces = dev.orbital.world.Leftovers.Policy.SWEEP;
		boolean terrainInArrival;
		boolean landedClock;
		Aim aim;
		Starter starter;
		java.util.function.ToDoubleFunction<Settings.Player> length;

		B(Laser laser, int weight, Planner planner) {
			this.laser = laser;
			this.weight = weight;
			this.planner = planner;
		}

		B variant(ToIntFunction<Settings.Player> v) {
			variant = v;
			return this;
		}

		B sim(int radius) {
			simRadius = radius;
			return this;
		}

		B ownLand(int radius) {
			ownLand = radius;
			return this;
		}

		/** Its shot waits for the land within `radius` blocks of the target to be loaded before its strike begins (see `landFirst()`). */
		B landFirst(int radius) {
			landFirst = radius;
			return this;
		}

		/** Its viewers are not sent an empty table first (see `clearsTable`). */
		B keepsTable() {
			clearsTable = false;
			return this;
		}

		/** What it leaves hanging, for the sweep (see `pieces()`). */
		B pieces(dev.orbital.world.Leftovers.Policy p) {
			pieces = p;
			return this;
		}

		B terrainInArrival() {
			terrainInArrival = true;
			return this;
		}

		B start(Starter s) {
			starter = s;
			return this;
		}

		void add() {
			if (planner == null || BY_KEY.put(laser.key(), new LaserSpec(this)) != null) {
				throw new IllegalStateException("LaserSpec: " + laser.key() + " entered twice or without a plan");
			}
		}
	}

	private static B b(Laser laser, int weight, Planner planner) {
		return new B(laser, weight, planner);
	}

	static {
		// The Godly and the Black Hole: StandardPlan; far targets' land kept loaded by the strike itself (ownLand)
		// (the Plasma: remade, the Java version's own plan; its forceloads hold the 21 x 21 chunks round the target)
		b(Laser.PLASMA, 961, s -> dev.orbital.plasma.PsPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant()))
				.variant(o -> o.plasmaVersion | (o.plasmaSteer ? 0 : dev.orbital.plasma.PsPlan.STAYS)).sim(0).pieces(dev.orbital.world.Leftovers.Policy.DIAGONAL).add();
		// (the original Plasma, as 0.6.1 has it: the VERSION row, Laser.now)
		b(Laser.PLASMA_LEGACY, 100, s -> StandardPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.ownLand(70).keepsTable().add();
		b(Laser.GODLY, 100, s -> StandardPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				// "chunks of the ground left hanging in the air above the crater" (StandardPlan.godlyAftermath)
				.ownLand(70).keepsTable().pieces(dev.orbital.world.Leftovers.Policy.KEEP).add();
		b(Laser.BLACK_HOLE, 100, s -> StandardPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				// what it had not yet swallowed when it evaporated, left hanging in a ring; the streams of rock left standing
				.ownLand(70).keepsTable().pieces(dev.orbital.world.Leftovers.Policy.KEEP).add();
		b(Laser.METEOR, 1130, s -> MeteorPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.sim(135).ownLand(260).keepsTable().add();
		// (the ship lasers' variant is the APPROACH)
		b(Laser.MOTHERSHIP, 100, s -> MothershipPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.me(), s.variant()))
				.variant(o -> o.approach).keepsTable().add();
		b(Laser.DOWNFALL, 900, s -> dev.orbital.downfall.DfPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant()))
				.variant(o -> o.approach).keepsTable().add();
		b(Laser.PLANET_KILLER, 1930, s -> dev.orbital.planetkiller.PkPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), 0))
				.sim(250).keepsTable().add();
		B cb = b(Laser.CRYSTAL_BLOOM, 780, s -> dev.orbital.crystalbloom.CbPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), 0))
				.sim(92);
		cb.landedClock = true;
		cb.add();
		b(Laser.SINKHOLE, 330, s -> dev.orbital.sinkhole.ShPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), 0))
				.sim(0).add();
		// (the BLAST SOUND: variant 1 the alternative)
		b(Laser.PAYLOAD, 230, s -> dev.orbital.payload.PayloadPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant() == 1))
				.variant(o -> o.payloadAlt ? 1 : 0).sim(40).add();
		b(Laser.NUKE, 1220, s -> dev.orbital.nuke.NukePlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant() == 1))
				.variant(o -> o.nukeAlt ? 1 : 0).sim(108).add();
		b(Laser.ROD, 900, s -> dev.orbital.rod.RodPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.sim(66).add();
		b(Laser.SUPERCELL, 340, s -> dev.orbital.supercell.ScPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.add();
		// (the wind carries the firer once it reaches them, with KNOCKBACK on; its middle is the target block's top, as the Rust has it)
		b(Laser.HURRICANE, 470, s -> dev.orbital.hurricane.HuPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.sim(0).start(StrikeBeside::hurricane).add();
		// (the crease pattern is its variant; its clock starts FD_LEAD early and its level is asked of the world as it fires)
		b(Laser.FOLD, 2210, s -> dev.orbital.fold.FdPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant()))
				.variant(o -> o.foldPattern).sim(0).terrainInArrival().start(StrikeBeside::fold).add();
		// (the water carries the firer once it has them, with KNOCKBACK on)
		b(Laser.TSUNAMI, 2970, s -> dev.orbital.tsunami.TsPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.sim(0).start(StrikeBeside::tsunami).add();
		b(Laser.SKYBREAK, 1370, s -> dev.orbital.skybreak.SbPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.playerNow()))
				// the panes of sky lodge leaning in the land (SbLodge, SbShard)
				.sim(0).pieces(dev.orbital.world.Leftovers.Policy.DIAGONAL).add();
		b(Laser.CARPET_BOMB, 510, s -> dev.orbital.carpetbomb.CpPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.sim(0).add();
		b(Laser.CONVERGENCE, 900, s -> dev.orbital.convergence.CvPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				// "the island left hanging in the sky over the crater" (CvPre.islandsPart)
				.sim(0).terrainInArrival().pieces(dev.orbital.world.Leftovers.Policy.KEEP).add();
		// (the vent at least so far in front of the player, along the way they aimed: volcano.rs's vc_vent, lib.rs's fire; all its land
		// load-only, at radius 0, whatever -Dorbital.landsim says)
		B sv = b(Laser.SUPERVOLCANO, 6280, s -> dev.orbital.supervolcano.VolcanoPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.playerNow()))
				.sim(0);
		sv.simAlways = true;
		sv.landRadius = 0;
		// its ten plates lie tilted on the land (VcSlab); through faces alone its sweep also took seabed under its far ocean (pieces of
		// 800-1,300 blocks at y 18-31, 500-700 out) that the game test does not count as hanging. With edges it keeps ~200 clumps of
		// roots and leaves hovering over the grass where its land took their trunks; its two plates that hang (407 and 385 blocks, ~470
		// from the vent) still go.
		sv.pieces = dev.orbital.world.Leftovers.Policy.DIAGONAL;
		sv.aim = (point, me) -> {
			if (!dev.orbital.supervolcano.VolcanoPlan.ventShift) {
				return null;
			}
			double[] d = dev.orbital.supervolcano.VolcanoPlan.vent(point, me);
			return new double[] {point[0] + d[0], point[1], point[2] + d[1]};
		};
		sv.add();
		// (its take and KNOCKBACK are its option, WePlan.WE_OPT_*; the scripted take lasts its own length; its falling blocks are capped
		// at QUALITY PERFORMANCE beside the plan)
		B we = b(Laser.WORLD_EATER, 1500, s -> dev.orbital.worldeater.WePlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me(), s.variant(), s.playerNow()))
				.variant(Settings::weOption).sim(0).start(StrikeBeside::worldEater);
		we.length = o -> o.weScripted ? dev.orbital.worldeater.WePlan.weLength(Settings.weOption(o)) : Laser.WORLD_EATER.length();
		we.add();
		// (`live`: with its hand, EqHand, which in the Rust is lib.rs's and so not in the parity dump's plan)
		b(Laser.EARTHQUAKE, 1110, s -> dev.orbital.earthquake.EqPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me(), s.live()))
				.terrainInArrival().add();
		b(Laser.SIX_STARS, 1010, s -> dev.orbital.sixstars.SixStarsPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				.add();
		b(Laser.COLOSSI, 2610, s -> dev.orbital.colossi.ClPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.px(), s.py(), s.pz(), s.terrain(), s.dim(), s.seed(), s.me()))
				// the statues are built in steps (the game test counts its pieces the same way: Spec.diagonal)
				.pieces(dev.orbital.world.Leftovers.Policy.DIAGONAL).add();
		// (the void's carry and the sky's anchor run beside the plan, as lib.rs plays them: UlHand)
		b(Laser.UNLOADING, 841, s -> dev.orbital.unloading.UlPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me(), s.playerNow()))
				.sim(0).start(StrikeBeside::unloading).add();
		// (the Orrery: 361 chunks, the 19 x 19 round the target (OrGeo.LOAD_R 144) every one forced-like, as lib.rs's forceloads (StrikeWeightTest
		// holds the figure to the plan's own); its client rebuilds the islands from the strike's announcement (target, firer, seed, and in
		// `arrival` whether the land is cut), so it says so; its crown of leaning slabs and what the strike lays down are real blocks, so the
		// sweep is told they touch by an edge; the sky's own sound is added beside the plan, as lib.rs does: the player's setting and the world's clock)
		// (and its hand on the firer, which in the game keeps the wreck the swap lays: the plan's `link`, taken by the strike's start)
		b(Laser.ORRERY, 361, s -> dev.orbital.orrery.OrPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me(), s.playerNow(),
				s.skySound(), s.dayTime(), s.live() ? dev.orbital.orrery.OrHand.Link.make() : null))
				// (and its shot waits for the land its early stages touch: the disc and its rim (94), the islands' landing places and the gears' (to ~118 and their
				// surveys' 7 more), so no island is cut, read or shaded from land not there yet: OrPlanFirstTest holds the 128 to those)
				.landFirst(128).terrainInArrival().pieces(dev.orbital.world.Leftovers.Policy.DIAGONAL).start(StrikeBeside::orrery).add();
		b(Laser.NAUGHTY_LIST, 1360, s -> dev.orbital.naughtylist.NlPlan.plan(s.laser(), s.bx(), s.by(), s.bz(), s.terrain(), s.dim(), s.seed(), s.me()))
				// (its crater is the Nuke's size: the water it cuts into; the presents' bows and the canes' hooks hold on by their edges)
				.sim(108).pieces(dev.orbital.world.Leftovers.Policy.DIAGONAL).start(s -> s.leadClock(dev.orbital.naughtylist.NlClock.LEAD)).add();

		List<LaserSpec> all = new ArrayList<>();
		for (Laser l : Laser.ALL) {
			LaserSpec s = BY_KEY.get(l.key());
			if (s != null) {
				all.add(s);
			}
		}
		ALL = Collections.unmodifiableList(all);
	}
}
