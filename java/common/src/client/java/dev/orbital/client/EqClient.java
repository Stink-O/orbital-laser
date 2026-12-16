package dev.orbital.client;

import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.Net;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.earthquake.EqLand;
import dev.orbital.earthquake.EqNet;
import dev.orbital.earthquake.EqPlates;
import dev.orbital.earthquake.EqRide;

/**
 * What lib.rs does each frame for the Earthquake (its `frame`), on the client: the world warp (shaders/earthquake_warp.wgsl, its
 * params from the plates, `EqPlates.warpParams`) on from EQ_LIPS (0.6 s: the land beside each crack heaves as the crack passes it) and
 * from just before the first heave to rest, the terrain held from just before the
 * first edit at rest and let go once the land is all in (`EqLand.frame`: the land swapped in on one frame), and the walk: the camera
 * drawn from the plate under the player's real feet (`EqRide.frame`, from the walk's state the server sends each tick: EqNet.Ride) and
 * that plate kept from rocking (params 13 and 14). One Earthquake at a time, as the Rust's.
 *
 * The trees that fall and the slabs of the lip: once the land's work has found them (EqTrees.publish, publishSlabs) their table goes to
 * the warp (`render.set-warp-data`, EqTrees.data) and the opaque terrain is drawn once more as the warp's copy (render.warp-on's
 * copies, EqTrees.copy), in which the warp turns each tree over and drops each slab's pieces; the land itself leaves them out as they
 * go. The land's work runs on the server: in single player its trees are seen here (one JVM); a client of a dedicated server has
 * none, and its trees stand until the land is swapped in, as before.
 */
public final class EqClient {
	private EqClient() {}

	private static int owner = -1;
	private static EqPlates pl;
	private static Net.StrikeFx fx;
	private static double[] me = new double[3];
	private static boolean real;
	private static volatile EqRide.View view = EqRide.View.NONE;
	private static volatile boolean landIn;
	/** The server has said how the land stands in this strike (EqNet.Ride: it tells the firer each tick, and when the land is all in). */
	private static volatile boolean told;
	private static boolean held;
	private static int lag;
	private static float heldSecs;
	private static boolean holdLost;
	private static long lastNs;
	/** The trees' and slabs' publication last given to the warp (EqTrees.now().count()), and their copy's anchor and radius. */
	private static int treesSent;
	private static dev.orbital.earthquake.EqTrees.Copy copy;
	/** The view's offset this frame (CameraMixin adds it to the camera's position). */
	private static volatile double ox, oy, oz;

	static void register() {
		ClientPlatform.CLIENT.receive(EqNet.Ride.TYPE, payload -> {
			view = payload.over() ? EqRide.View.NONE : payload.view();
			landIn = payload.landIn();
			told = true;
			// (the plates from exactly where the firer stood, as the server has them: the strike's announcement carries it as floats)
			double[] m = payload.me();
			if (fx != null && (m[0] != me[0] || m[1] != me[1] || m[2] != me[2])) {
				me = m.clone();
				pl = EqPlates.of(new int[] {fx.bx(), fx.by(), fx.bz()}, me, fx.seed(), fx.arrival() == 1);
			}
		});
	}

	/** The view's offset (the fork's render.set-view-offset), read as the camera is placed. */
	public static double[] viewOffset() {
		return owner < 0 ? null : new double[] {ox, oy, oz};
	}

	/** The Earthquake announced (StrikeShader.begin): its plates, as the server worked them out. */
	static void begin(Net.StrikeFx fx) {
		owner = fx.id();
		real = fx.arrival() == 1 && EqPlates.EQ_REAL_LAND;
		EqClient.fx = fx;
		me = new double[] {fx.meX(), fx.meY(), fx.meZ()};
		pl = EqPlates.of(new int[] {fx.bx(), fx.by(), fx.bz()}, me, fx.seed(), fx.arrival() == 1);
		view = EqRide.View.NONE;
		landIn = false;
		told = false;
		held = false;
		lag = 0;
		heldSecs = 0f;
		holdLost = false;
		lastNs = System.nanoTime();
		ox = oy = oz = 0.0;
		treesSent = -1;
		copy = null;
		WorldWarp.set("earthquake");
		WorldWarp.data(null);
		WorldWarp.on(false, 0, 0, 0, 0, 0f);
	}

	/**
	 * One frame of the strike: the sixteen params its pass and its warp read (lib.rs's, with the plates' over them), the warp, the hold
	 * and the view's offset set. `tick` the server's last tick (the Rust's params[3]); `t` the continuous clock.
	 */
	static float[] frame(Net.StrikeFx s, int tick, float t, boolean shadowOff) {
		if (owner != s.id() || pl == null) {
			return null;
		}
		long now = System.nanoTime();
		float seconds = Math.min((now - lastNs) / 1e9f, 0.25f);
		lastNs = now;
		float[] p = {(float) s.tx(), (float) s.ty(), (float) s.tz(), t, s.bx() + 0.5f, s.bz() + 0.5f, s.wing(), s.laser(), s.seed(), 1.0f, 0.0f, s.by(),
			s.meX(), s.meY(), s.meZ(), 0.0f};
		for (float[] iv : pl.warpParams()) {
			p[(int) iv[0]] = iv[1];
		}
		p[15] = (shadowOff ? 1.0f : 0.0f) + (real ? 0.25f : 0.0f);
		float tt = tick * 0.05f;
		// (as lib.rs: the old land held, the warp showing it at rest, until the server says the land is all in, or the hold has
		// lasted EQ_HOLD_MAX (EqLand.frame). A client the server tells nothing (not the firer's, on a server) gives it 2 s past rest.
		// Until 2026-11-28 every client gave up 2 s past rest, the firer's too: on land whose work ran late the half-made land showed)
		boolean in = landIn || (!told && tt >= EqPlates.EQ_REST + 2.0f);
		// (the hold ended by itself while asked for: the port's hold has a memory limit far under the fork's, past which it shows what
		// waited; from then on as the Rust when its hold runs out of time: the warp goes too, so nothing is drawn moved twice)
		if (held && !WorldWarp.holding()) {
			heldSecs = Math.max(heldSecs, EqLand.EQ_HOLD_MAX);
			if (!holdLost) {
				holdLost = true;
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(java.util.Locale.ROOT, "earthquake: the hold ended by itself at %.2f s: the warp off with it", tt));
			}
		}
		EqLand.Frame f = EqLand.frame(tt, real, in, heldSecs, held, lag);
		boolean warp = f.warp() || (!real && tt >= EqPlates.EQ_WARP_START && tt < EqPlates.EQ_BACK_END);
		EqRide.Frame v = EqRide.frame(pl, view, t, warp);
		p[13] = v.p13();
		p[14] = v.p14();
		ox = v.offset()[0];
		oy = v.offset()[1];
		oz = v.offset()[2];
		if (f.hold()) {
			heldSecs += seconds;
		}
		if (held && !f.hold()) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(java.util.Locale.ROOT, "earthquake: the land swapped in at %.2f s, held %.1f s%s", tt, heldSecs,
					landIn ? "" : ", some of it not in"));
		}
		held = f.hold();
		lag = f.lag();
		// (the land at rest goes in unseen behind the hold: its edits not paced by the frames, as lib.rs's `self.pace.hidden = hold`)
		dev.orbital.world.BlockEdits.hidden(held);
		WorldWarp.params(p, t);
		trees(s);
		// (and before the plates move, while the land beside each crack heaves as the crack passes it: the warp's `eq_lip`)
		boolean lips = tt >= EqPlates.EQ_LIPS && tt < EqPlates.EQ_WARP_START;
		if (copy != null && warp) {
			WorldWarp.on(true, copy.mid()[0], copy.mid()[1], copy.mid()[2], 1, copy.r());
		} else {
			WorldWarp.on(warp || lips, 0, 0, 0, 0, 0f);
		}
		zone(t);
		WorldWarp.holdWorld(f.hold());
		if (f.hold()) {
			WorldWarp.holdWorldWithin(EqPlates.holdWithin(p));
		}
		return p;
	}

	/**
	 * Where the warp can move land (WarpCull): the plates' zone (EqPlates.zone: the stadium the warp's `world_warp` moves, its rim and
	 * the plates' slip), the band of the crack's lips (`eq_lip`) and the copy's circle round its trees
	 * and slabs; each with room. The rest of the land is culled as with no warp: its vertices leave the warp where they were.
	 */
	private static void zone(float t) {
		double[] z = pl.zone();
		// (the lips heave only before EQ_HEAVE, but their band is kept the whole strike: each change of the zone has Sodium cull and list
		// its draws again, and the band lies toward the player, mostly in view anyway)
		double[] l = pl.lipsLine();
		double[] lips = {l[0], l[1], l[2], l[3], 27.2 + ZONE_ROOM};
		double[] c = copy == null ? null : new double[] {copy.mid()[0], copy.mid()[2], copy.r() + ZONE_ROOM};
		dev.orbital.client.warp.WarpCull.zone(new double[] {z[0], z[1], z[2] + ZONE_ROOM}, lips, c);
	}

	/** Room round each of the zone's shapes, blocks (beyond what WarpCull and Sodium pad a box by). */
	private static final double ZONE_ROOM = 8.0;

	/**
	 * The trees that fall and the slabs of the lip, once the land's work has published them for this strike (their origin its target's):
	 * their table to the warp and the copy's anchor, given again only when they change (lib.rs's `eq_trees_now` in `frame`).
	 */
	private static void trees(Net.StrikeFx s) {
		dev.orbital.earthquake.EqTrees.Published pub = dev.orbital.earthquake.EqTrees.now();
		if (pub.count() == treesSent) {
			return;
		}
		treesSent = pub.count();
		int[] o = pub.origin();
		java.util.List<dev.orbital.earthquake.EqTrees.EqSlab> slabs = dev.orbital.earthquake.EqTrees.slabsNow();
		// (another strike's, or none yet: nothing for the warp)
		if (o[0] != s.bx() || o[2] != s.bz() || (pub.trees().isEmpty() && slabs.isEmpty())) {
			WorldWarp.data(null);
			copy = null;
			return;
		}
		WorldWarp.data(dev.orbital.earthquake.EqTrees.data(pub.trees(), slabs, o));
		copy = dev.orbital.earthquake.EqTrees.copy(pub.trees(), slabs, pl);
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(java.util.Locale.ROOT, "earthquake: %d trees and %d slabs given the warp, the copy round %.0f %.0f %.0f, %.0f",
				pub.trees().size(), slabs.size(), copy.mid()[0], copy.mid()[1], copy.mid()[2], copy.r()));
	}

	/** The strike over, stopped or replaced: the warp off and cleared, the hold let go, the view back. */
	static void end(int id) {
		if (owner != id) {
			return;
		}
		owner = -1;
		pl = null;
		fx = null;
		ox = oy = oz = 0.0;
		view = EqRide.View.NONE;
		WorldWarp.on(false, 0, 0, 0, 0, 0f);
		WorldWarp.holdWorld(false);
		WorldWarp.holdWorldWithin(new double[0]);
		dev.orbital.world.BlockEdits.hidden(false);
		WorldWarp.data(null);
		WorldWarp.set(null);
	}
}
