package dev.orbital.orrery;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Log;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.util.RustMath;
import dev.orbital.world.Columns;
import dev.orbital.world.Heights;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Orrery's plan (orrery.rs's {@code orrery_plan} and the stages it chains): every event of its strike, as {@code LaserSpec}'s entry
 * calls it. It makes the strike's {@code OrGeo}, works the land-dependent facts out stage by stage (the surveys, the cracks' walk, the
 * land read, the shadow map, the cuts, the stamps, the swap, the craters, the wreck) and sends each as it is done
 * ({@code Plan.Words(FACTS_AT + part.at(), part.encode())}: {@link OrSend}), adds the cues ({@code OrSounds.cues}, the sky's sound) and
 * the shakes, and sorts. With the terrain off only the light, the sky and the sound play.
 *
 * <p>Its beats (strike seconds; {@code OrGeo}'s constants): 0 the forceloads, the heights asked, the fracture's walk; 0.1 the land read
 * (the disc's columns, 44 under their tops); 0.15 the heights taken in (each island's depth, where it lands), the gears' ground asked;
 * 0.55 to 2.5 the cracks cut into the world, turn by turn, 2.9 to 3.2 the walls ledged and pocked; 0.6 on the islands' rubble, an island a
 * stage; 14 on the islands' blocks worked out where they will rest; 35.28 (the swap, {@code OR_T_SWAP - SWAP_LEAD}) the old land out,
 * the craters, the stamps, the burnt ring, the clockwork's wreck, the star; 37.68 the mobs killed. The landing simulation that runs
 * between (0.9 s on) is {@link OrSim}, job A3's.
 *
 * <p><b>Owner: package A</b> (A2).
 */
public final class OrPlan {
	private OrPlan() {}

	private static final Logger LOG = LoggerFactory.getLogger("orbital");

	/**
	 * The plan for a strike at block (bx, by, bz): {@code terrain} damage on or off, the dimension's id, the shader seed and where
	 * the firer stands (the Rust's plan alone: no sky sound, the cues' live answers as the firer stood).
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, dim, seed, me, () -> null, false, -1L);
	}

	/**
	 * The plan as the game plays it: {@code playerNow} where the firer is now (the cues that ask: whether a rider is still aboard, where
	 * the player is as the last blow is worked out; it may answer null), and the sky's own sound ({@code OrSounds.skySound}, lib.rs adds it
	 * outside the strike's plan) when {@code skySound} is on and {@code dayTime} (the world's clock ticks; -1: none known) is given.
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			Supplier<double[]> playerNow, boolean skySound, long dayTime) {
		return planned(laser, bx, by, bz, terrain, dim, shaderSeed, me, playerNow, skySound, dayTime, null).events();
	}

	/**
	 * The plan as a strike in the game plays it: as above, with the strike's {@code link} (null: none, as in the dumps and the tests), which
	 * is given the islands and told of the wreck as the swap lays it ({@link OrHand.Link}); the strike's start takes it for its hand.
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			Supplier<double[]> playerNow, boolean skySound, long dayTime, OrHand.Link link) {
		return planned(laser, bx, by, bz, terrain, dim, shaderSeed, me, playerNow, skySound, dayTime, link).events();
	}

	/**
	 * A plan with what it works on: the strike's {@code geo} (its land, cracks, shade, gears and knocks fill in as the stages run) and the
	 * {@code rubble} (as the stages append to it). For the tests that hold the facts the plan sends to them.
	 */
	public record Made(List<Plan.Ev> events, OrGeo geo, OrFloats rubble) {}

	/** {@link #plan} with the geo and the rubble it makes. */
	public static Made planned(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			Supplier<double[]> playerNow, boolean skySound, long dayTime) {
		return planned(laser, bx, by, bz, terrain, dim, shaderSeed, me, playerNow, skySound, dayTime, null);
	}

	/** {@link #planned} with the strike's link (null: none). */
	public static Made planned(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float shaderSeed, double[] me,
			Supplier<double[]> playerNow, boolean skySound, long dayTime, OrHand.Link link) {
		long seedI = Plan.seedAt(bx, by, bz);
		Plan p = new Plan(laser, new Rng(seedI), bx, by, bz);
		OrGeo geo = OrGeo.of(new int[] {bx, by, bz}, me, shaderSeed, terrain);
		geo.noteEvents();
		if (link != null) {
			link.geo(geo);
		}
		Run s = new Run(geo, terrain, me, dim, link);
		s.out.header(p, 0.0f);
		s.plan(p, laser, playerNow);
		if (dayTime >= 0L) {
			// (lib.rs: the sky's own sound, four far voices round the player, from the second the sky is taken over; none in a world with no sky to wind)
			p.ev.addAll(OrSounds.skySound(laser, skySound, OrGeo.skyAt(dayTime, dim), me));
			p.ev.sort(Plan.BY_TIME);
		}
		return new Made(p.ev, geo, s.rubble);
	}

	/** The heights and water the surveys found at world columns, for the stages that ask (the Rust's {@code ground::at} and {@code ground::water}: one store for every survey). */
	private static final class Ground {
		final HashMap<Long, Integer> height = new HashMap<>();
		final HashSet<Long> wet = new HashSet<>();

		void take(int[] xz, int[] heights, int[] water) {
			for (int i = 0; heights != null && i < heights.length; i++) {
				if (heights[i] != Integer.MIN_VALUE) {
					height.put(RustMath.key(xz[2 * i], xz[2 * i + 1]), heights[i]);
				}
			}
			for (int i = 0; water != null && i < water.length; i++) {
				if (water[i] > 0) {
					wet.add(RustMath.key(xz[2 * i], xz[2 * i + 1]));
				}
			}
		}
	}

	/** Rust's f32::hypot on Linux (glibc's hypotf: the squares summed in double, one square root, rounded once). */
	private static float hypot(float a, float b) {
		return (float) Math.sqrt((double) a * (double) a + (double) b * (double) b);
	}

	private interface ThenAt {
		void run(Plan q, float t);
	}

	/** One strike's plan: its islands, the land read and cut, the rubble, where the facts go. One object a strike. */
	private static final class Run {
		final OrGeo geo;
		final boolean terrain;
		final double[] me;
		final String dim;
		final int sky;
		final OrLand.Land land = new OrLand.Land();
		final List<OrLand.Col> cuts = new ArrayList<>();
		final OrFloats rubble = new OrFloats();
		final OrSend out = new OrSend();
		final OrLand.Flag struck = new OrLand.Flag();
		final List<Blocks> stamps = new ArrayList<>();
		final Ground ground = new Ground();
		/** Who keeps the wreck the swap lays (null: none is kept). */
		final OrWreck.Keeper keeper;

		Run(OrGeo geo, boolean terrain, double[] me, String dim, OrWreck.Keeper keeper) {
			this.keeper = keeper;
			this.geo = geo;
			this.terrain = terrain;
			this.me = me;
			this.dim = dim;
			this.sky = Heights.sky(dim);
		}

		void plan(Plan p, Laser laser, Supplier<double[]> playerNow) {
			int bx = p.bx, bz = p.bz;

			if (terrain) {
				// (the chunks the islands and their landings take, held loaded to the end)
				for (int z = bz - OrLand.LOAD_R; z < bz + OrLand.LOAD_R; z += 64) {
					p.at(0.0f, "forceload add " + (bx - OrLand.LOAD_R) + " " + z + " " + (bx + OrLand.LOAD_R - 1) + " " + Math.min(z + 63, bz + OrLand.LOAD_R));
				}
				for (int z = bz - OrLand.LOAD_R; z < bz + OrLand.LOAD_R; z += 64) {
					p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + (bx - OrLand.LOAD_R) + " " + z + " " + (bx + OrLand.LOAD_R - 1) + " "
							+ Math.min(z + 63, bz + OrLand.LOAD_R)));
				}
			}

			// ---- the fracture running out from the middle along itself, and (once for all) when it is where ------------------------
			crackParts(p, new OrCracks.Walk(), 0);

			// ---- the land under the islands and where they land ----------------------------------------------------------------------
			// (the heights: a sample of the disc, and round each landing place)
			int heights = Columns.newTag();
			List<int[]> samples = new ArrayList<>();
			for (int[] c : OrLand.discColumns()) {
				if (c[0] % 4 == 0 && c[1] % 4 == 0) {
					samples.add(c);
				}
			}
			List<int[]> places = new ArrayList<>();
			for (float[][] set : new float[][][] {geo.land, geo.rest}) {
				for (float[] q : set) {
					int x = (int) RustMath.roundF(q[0]), z = (int) RustMath.roundF(q[2]);
					places.add(new int[] {x, z});
					places.add(new int[] {x - 7, z});
					places.add(new int[] {x + 7, z});
					places.add(new int[] {x, z - 7});
					places.add(new int[] {x, z + 7});
				}
			}
			int[] cols = new int[2 * (samples.size() + places.size())];
			int at = 0;
			for (List<int[]> set : List.of(samples, places)) {
				for (int[] c : set) {
					cols[at++] = bx + c[0];
					cols[at++] = bz + c[1];
				}
			}
			p.act(0.0f, new Plan.Survey(heights, cols));
			waitSurvey(p, 0.15f, heights, (q, t) -> takeHeights(q, t, heights, cols, samples.size()));

			// ---- the blocks, for laying the islands down where they land -------------------------------------------------------------
			if (terrain) {
				List<int[]> all = OrLand.discColumns();
				int perRead = Math.min(OrLand.MAX_BLOCKS / (OrLand.READ_BELOW + 1), Columns.MAX_COLUMNS);
				land.pending = (all.size() + perRead - 1) / perRead;
				for (int k = 0, from = 0; from < all.size(); k++, from += perRead) {
					List<int[]> part = all.subList(from, Math.min(from + perRead, all.size()));
					int tag = Columns.newTag();
					Columns.withStates(tag, new String[] {"#minecraft:logs", "#minecraft:stairs", "#minecraft:slabs", "#minecraft:fences"});
					int[] asked = new int[2 * part.size()];
					for (int j = 0; j < part.size(); j++) {
						asked[2 * j] = bx + part.get(j)[0];
						asked[2 * j + 1] = bz + part.get(j)[1];
					}
					// (before the first crack goes in, so the land read is the land as it stood)
					p.act(0.1f + 0.05f * (float) k, new Plan.Read(tag, asked, OrLand.READ_BELOW, 1));
					takeColumns(p, 0.5f + 0.05f * (float) k, tag, part, 0);
				}
			}

			// ---- the islands' shadows' map: baked once the land is read and the fracture worked out, a part a stage ---------------------
			if (terrain) {
				shadeParts(p, 0.7f, new OrShadow.Shade(), 0);
			}

			// ---- the cracks cut as the fracture runs along them; the gap under each island creeping in from them ---------------------
			if (terrain) {
				// (a stage for a few turns at a time, worked out well before the first of them: a stage may have to wait its turn behind
				// others, and the first island must be cut round before it is struck)
				float[] due = {0.55f, 0.6f, 0.9f, 1.2f, 1.6f};
				int[] from = {0, 3, 6, 9, 12};
				cutStagesAll = due.length;
				for (int n = 0; n < due.length; n++) {
					carveTurns(p, due[n], from[n]);
				}
				// (then the walls ledged and pocked, a part a stage, well before they tear free)
				int parts = 12;
				for (int part = 0; part < parts; part++) {
					final int pt = part;
					float t = OrGeo.OR_T_CRACKED + 0.02f * (float) part - 0.25f;
					p.later(t, q -> pock(q, t, pt, parts));
				}
			}

			// ---- what the islands strike as they go: the land that stays and the pit's floor ------------------------------------------
			// (worked out well ahead of the strike's clock, so what is knocked off an island is out of its blocks before it is laid down)
			if (terrain) {
				OrSim.start(p, new OrLand.Contacts(geo, land, cuts, rubble, struck, me, Heights.floor(dim), sky, out));
			}

			// ---- the islands laid down where they will land, worked out while they fly ----------------------------------------------------
			if (terrain) {
				for (int i = 0; i < OrGeo.OR_N; i++) {
					for (int part = 0; part < 6; part++) {
						float t = 14.0f + (float) (i * 6 + part) * 0.13f;
						stampPart(p, t, i, part);
					}
				}
			}

			// ---- the swap: the old land out, the craters dug, the islands in, all at one stroke ---------------------------------------------
			if (terrain) {
				swap(p);
			}

			// ---- the rubble, worked out an island a stage once the islands' depths and landings are known ----------------------------------
			// (what pours off the islands that carry water: once the land has been read, a part a stage, then given the game again with it)
			for (int part = 0; part < 4; part++) {
				final int pt = part;
				float t = 3.0f + 0.06f * (float) part;
				p.later(t, q -> {
					List<OrDebris.Water> water = new ArrayList<>();
					for (int k = pt; k < land.water.size(); k += 4) {
						water.add(land.water.get(k));
					}
					OrDebris.waterfalls(geo, water, rubble);
					if (pt == 3) {
						out.rubble(q, t, rubble);
					}
				});
			}
			for (int i = 0; i < OrGeo.OR_N; i++) {
				final int is = i;
				float t = 0.6f + 0.08f * (float) i;
				p.later(t, q -> {
					OrDebris.island(geo, is, rubble);
					if (is + 1 == OrGeo.OR_N) {
						out.rubble(q, t, rubble);
					}
				});
			}

			shakes(p);

			// ---- sounds (OrSounds) and the camera ------------------------------------------------------------------------------------------
			p.ev.addAll(OrSounds.cues(laser, geo, me, playerNow));
			p.shake(0.5f, 0.18f, 2.6f);
			p.shake(OrGeo.OR_T_LIFT, 0.3f, 1.5f);
			for (int i = 0; i < OrGeo.OR_N; i++) {
				int k = OrGeo.ring(i);
				float strength = k == 0 ? 0.9f : k == 1 ? 0.45f : 0.35f;
				p.shake(geo.hit(i), strength, k == 0 ? 2.5f : 0.8f);
			}
			p.ev.sort(Plan.BY_TIME);
		}

		// ---- the clockwork's blows and the heaves' thuds jolting the camera ---------------------------------------------------------------

		void shakes(Plan p) {
			// (the clockwork's blows jolting the camera, nearer ones harder)
			float[] ear = geo.rel(me);
			for (OrMachine.Event e : OrMachine.events(geo)) {
				float d = hypot(e.at()[0] - ear[0], e.at()[2] - ear[2]);
				float near = Math.min(1.2f / (1.0f + d / 90.0f), 1.0f);
				float strength, seconds;
				switch (e.kind()) {
					case 0 -> {
						strength = 0.55f;
						seconds = 1.4f;
					}
					case 1 -> {
						strength = 0.16f;
						seconds = 0.35f;
					}
					case 3 -> {
						strength = 0.3f;
						seconds = 0.7f;
					}
					case 4, 6 -> {
						strength = 0.45f;
						seconds = 0.9f;
					}
					case 5 -> {
						strength = 0.35f;
						seconds = 0.8f;
					}
					default -> {
						strength = 0.1f;
						seconds = 0.3f;
					}
				}
				p.shake(e.t(), strength * near, seconds);
			}
			// ---- each heave's thud as the islands break free, jolting the camera: those close together as one ----------------------------
			if (!terrain) {
				return;
			}
			List<float[]> thuds = new ArrayList<>();
			for (int i = 0; i < OrGeo.OR_N; i++) {
				float near = Math.min(1.2f / (1.0f + hypot(geo.seeds[i][0] - ear[0], geo.seeds[i][1] - ear[2]) / 90.0f), 1.0f);
				for (OrGeo.Heave h : geo.heaves[i]) {
					float own = geo.rider == i ? 2.2f : near;
					thuds.add(new float[] {h.t() + OrGeo.HEAVE_THUD, (0.05f + 0.045f * h.up()) * own});
				}
			}
			thuds.sort((a, b) -> Float.compare(a[0], b[0]));
			int k = 0;
			while (k < thuds.size()) {
				float at = thuds.get(k)[0], strength = thuds.get(k)[1];
				k++;
				while (k < thuds.size() && thuds.get(k)[0] - at < 0.17f) {
					strength = Math.max(strength, thuds.get(k)[1]);
					k++;
				}
				p.shake(at, strength, 0.28f);
			}
		}

		// ---- the fracture ---------------------------------------------------------------------------------------------------------------

		/** The fracture worked out, a part a stage (OrCracks), then the chunks that jump from its lips. */
		void crackParts(Plan p, OrCracks.Walk walk, int part) {
			p.later(0.0f, q -> {
				if (part < OrCracks.PARTS) {
					walk.part(geo, part);
					crackParts(q, walk, part + 1);
				} else {
					geo.setCracks(walk.finish(geo));
					OrDebris.lips(geo, rubble);
					out.geo(q, 0.0f, geo, OrFacts.Kind.CRACKS);
					out.rubble(q, 0.0f, rubble);
				}
			});
		}

		/** {@code then} once survey {@code tag} is in (asked again a tick later till it is, to 3 s: what is not in by then is done without). */
		void waitSurvey(Plan p, float t, int tag, ThenAt then) {
			p.later(t, q -> {
				if (Columns.ground(tag) != null || t > 3.0f) {
					then.run(q, t);
				} else {
					waitSurvey(q, t + 0.05f, tag, then);
				}
			});
		}

		/**
		 * The heights taken in: each island's depth and where it lands and rests; then the land where the great gears will lie, and the
		 * columns cut. {@code ns}: how many of the survey's places are the disc's samples (the landing places' five each come after).
		 */
		void takeHeights(Plan q, float t, int tag, int[] cols, int ns) {
			int[] gr = Columns.ground(tag);
			ground.take(cols, gr, Columns.water(tag));
			int oy = geo.origin[1];
			float[] low = new float[OrGeo.OR_N];
			Arrays.fill(low, Float.MAX_VALUE);
			for (int k = 0; k < ns; k++) {
				OrGeo.Cell cell = geo.cell((float) (cols[2 * k] - geo.origin[0]), (float) (cols[2 * k + 1] - geo.origin[2]));
				float h = heightAt(gr, k, oy);
				if (cell != null && !Float.isNaN(h)) {
					low[cell.island()] = Math.min(low[cell.island()], h);
				}
			}
			float[] grounds = new float[OrGeo.OR_N];
			float[] rests = new float[OrGeo.OR_N];
			for (int i = 0; i < OrGeo.OR_N; i++) {
				grounds[i] = mean(gr, ns + 5 * i, oy);
				rests[i] = mean(gr, ns + 5 * (OrGeo.OR_N + i), oy);
			}
			for (int i = 0; i < OrGeo.OR_N; i++) {
				if (low[i] < Float.MAX_VALUE) {
					geo.base[i] = RustMath.roundF(RustMath.clampF(low[i], -24.0f, 30.0f) - OrGeo.OR_THICK);
				}
			}
			// (the inner ring and the middle come down into the pit the islands left, not onto the old land)
			for (int i = 0; i < 7; i++) {
				grounds[i] = geo.base[i] - 9.0f;
				rests[i] = grounds[i];
			}
			geo.landings(grounds);
			geo.restGrounds(rests);
			geo.noteEvents();
			out.geo(q, t, geo, OrFacts.Kind.LAND);
			// (then the land where the great gears will lie, which turns on where the islands land)
			if (terrain) {
				seatGears(q);
			}
			// (the cracks' columns cut once, now the islands' depths are known; a part a stage)
			if (terrain) {
				cutParts(q, 0.0f, 0);
			}
		}

		/** Place {@code idx} of the survey as a height over the origin, NaN where not loaded (or not answered). */
		private static float heightAt(int[] gr, int idx, int oy) {
			return gr == null || idx >= gr.length || gr[idx] == Integer.MIN_VALUE ? Float.NaN : (float) (gr[idx] - oy);
		}

		/** The mean of the five places from {@code from} that were loaded (0 where none was). */
		private static float mean(int[] gr, int from, int oy) {
			float sum = 0.0f;
			int n = 0;
			for (int k = from; k < from + 5; k++) {
				float h = heightAt(gr, k, oy);
				if (!Float.isNaN(h)) {
					sum += h;
					n++;
				}
			}
			return n == 0 ? 0.0f : sum / (float) n;
		}

		/** The land under the great gears' resting places read, and the gears seated on it. */
		void seatGears(Plan q) {
			int tag = Columns.newTag();
			List<int[]> looks = OrMachine.gearLooks(geo);
			int[] xz = new int[2 * looks.size()];
			for (int k = 0; k < looks.size(); k++) {
				xz[2 * k] = geo.origin[0] + looks.get(k)[0];
				xz[2 * k + 1] = geo.origin[2] + looks.get(k)[1];
			}
			q.act(0.2f, new Plan.Survey(tag, xz));
			waitSurvey(q, 0.4f, tag, (q2, t) -> {
				ground.take(xz, Columns.ground(tag), Columns.water(tag));
				int ox = geo.origin[0], oy = geo.origin[1], oz = geo.origin[2];
				OrMachine.gearSeats(geo, (x, z) -> {
					Integer h = ground.height.get(RustMath.key(ox + x, oz + z));
					return h == null ? Float.NaN : (float) (h - oy);
				});
				geo.noteEvents();
				out.geo(q2, t, geo, OrFacts.Kind.GEARS);
			});
		}

		/** Part {@code part} of the six the disc's columns are cut in, then the next a stage on. */
		void cutParts(Plan p, float t, int part) {
			if (part >= 6) {
				land.cut = true;
				return;
			}
			p.later(t, q -> {
				int r = (int) (OrGeo.OR_R + 10.0f);
				for (int z = -r; z <= r; z++) {
					if ((z + r) % 6 != part) {
						continue;
					}
					for (int x = -r; x <= r; x++) {
						if (x * x + z * z > r * r) {
							continue;
						}
						OrGeo.Cell cell = geo.cell((float) x, (float) z);
						if (cell == null) {
							continue;
						}
						int i = cell.island();
						float edge = cell.edge();
						int bc = (int) Math.floor(geo.bottom(i, (float) x, (float) z, edge) + 0.5f);
						boolean crack = edge < OrGeo.OR_CRACK;
						int split = crack ? OrLand.splitDepth(geo, x, z, edge) : 0;
						cuts.add(new OrLand.Col((short) x, (short) z, crack, (short) bc, edge, OrLand.turnOf(geo, x, z), split));
					}
				}
				cutParts(q, t, part + 1);
			});
		}

		/**
		 * The read's answer taken into {@code land}, a part a tick: each column's blocks from its island's bottom up. {@code part}: the columns
		 * the read asked, from the origin, in order.
		 */
		void takeColumns(Plan p, float t, int tag, List<int[]> part, int from) {
			p.later(t, q -> {
				Columns.Answer a = Columns.get(tag);
				if (a == null) {
					if (t < 6.0f) {
						takeColumns(q, t + 0.05f, tag, part, from);
					} else {
						land.pending--;
					}
					return;
				}
				int[] ids = new int[a.palette().size()];
				for (int k = 0; k < ids.length; k++) {
					ids[k] = land.names.idOf(a.palette().get(k));
				}
				int to = Math.min(from + 1800, part.size());
				for (int k = from; k < to; k++) {
					int x = part.get(k)[0], z = part.get(k)[1];
					OrGeo.Cell cell = geo.cell((float) x, (float) z);
					if (cell == null || cell.edge() < OrGeo.OR_CRACK || k >= a.count() || !a.known(k)) {
						continue;
					}
					int i = cell.island();
					float edge = cell.edge();
					int top = a.surface(k);
					int bc = (int) Math.floor(geo.bottom(i, (float) x, (float) z, edge) + 0.5f);
					// (the first block read is at `top - below`; the island's first is just over its bottom)
					int first = top - a.below() - geo.origin[1];
					int start = Math.max(bc + 1, first);
					int skip = Math.max(start - first, 0);
					int len = Math.max(a.per() - skip, 0);
					short[] col = new short[len];
					for (int j = 0; j < len; j++) {
						col[j] = (short) ids[a.block(k, skip + j)];
					}
					if (edge < 5.0f) {
						for (int j = 0; j < len; j++) {
							if (OrLand.eroded(geo, x, start + j, z, edge)) {
								col[j] = 0;
							}
						}
					}
					while (len > 0 && col[len - 1] == 0) {
						len--;
					}
					if (len > 0) {
						int topBlock = col[len - 1];
						if (edge < 9.0f && Math.floorMod(x * 7 + z * 3, 3) == 0 && land.water.size() < 360 && land.names.nameOf(topBlock).equals("minecraft:water")) {
							land.water.add(new OrDebris.Water(i, x, start + len - 1, z));
						}
						land.cols.put(RustMath.key(x, z), new OrLand.LCol(i, start, Arrays.copyOf(col, len)));
					}
				}
				if (to < part.size()) {
					takeColumns(q, t + 0.05f, tag, part, to);
				} else {
					Columns.forget(tag);
					land.pending--;
				}
			});
		}

		/**
		 * Part {@code part} of the islands' shadows' map baked (OrShadow), then the next a stage on; waits for the land to be read and the
		 * fracture worked out (the map is made from both), and does without what has not come in by 5 s.
		 */
		void shadeParts(Plan p, float t, OrShadow.Shade shade, int part) {
			p.later(t, q -> {
				boolean ready = geo.cracks != null && land.pending == 0 && land.cut;
				if (!ready && t < 5.0f) {
					shadeParts(q, t + 0.1f, shade, part);
					return;
				}
				OrCracks.Cracks cracks = geo.cracks;
				if (cracks == null) {
					return;
				}
				shade.part(geo, cracks, (x, z) -> {
					OrLand.LCol c = land.col(x, z);
					return c == null ? Float.NaN : (float) (c.start + c.blocks.length);
				}, part);
				if (part + 1 < OrShadow.PARTS) {
					shadeParts(q, t + 0.05f, shade, part + 1);
				} else {
					Log.detail(LOG, "orrery shadows: baked at {} s; {}", Plan.f2(t), shade.summary(geo));
					geo.shade = shade;
					out.geo(q, t, geo, OrFacts.Kind.SHADE);
				}
			});
		}

		// ---- the cuts ------------------------------------------------------------------------------------------------------------------

		/**
		 * A cut into a chunk not loaded when it comes due is kept for that chunk (world/LateEdits) and made as it loads, until the swap
		 * writes the land again: an island's underside and walls are these cuts, and one left out flew with its grass skin alone. The
		 * plan's events are the Rust's as before (the flag is the port's own, not in the dumps).
		 */
		static void keepLate(Blocks b) {
			b.keepLate = true;
			b.lateUntil = OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD;
		}

		/**
		 * The edits of the turns from {@code from} on (a stage's share), each due in its turn: once every column has been cut out of its cell
		 * (looked for again a little on, till then).
		 */
		void carveTurns(Plan p, float t, int from) {
			p.later(t, q -> {
				if (!land.cut && t < 3.0f) {
					carveTurns(q, t + 0.1f, from);
					return;
				}
				Blocks[] turns = new Blocks[OrLand.TURNS_A_STAGE];
				for (int n = 0; n < turns.length; n++) {
					turns[n] = new Blocks();
					keepLate(turns[n]);
				}
				for (OrLand.Col c : cuts) {
					int x = c.x, z = c.z;
					int turn = c.turn == OrLand.NOT_YET ? OrLand.turnOf(geo, x, z) : c.turn;
					// (the last stage's takes what is left over too)
					int n = (Math.min(turn, OrLand.CUT_TURNS) - from) & 0xFF;
					if (n >= OrLand.TURNS_A_STAGE) {
						continue;
					}
					Blocks b = turns[n];
					int wx = geo.origin[0] + x, wz = geo.origin[2] + z;
					int y = geo.origin[1] + c.bc;
					int down = y - c.split;
					b.run(wx, wz, down - 3, y, "minecraft:air");
					if (c.crack) {
						b.run(wx, wz, y + 1, Math.min(geo.origin[1] + 100, sky), "minecraft:air");
					}
					// (the floor of the gap: raw broken ground, deepslate and tuff showing through, not a pattern of fire)
					float v = OrGeo.vn(geo.seed, (float) x / 6.5f, (float) z / 6.5f, 30) + (OrGeo.h(geo.seed, x, z, 31) - 0.5f) * 0.22f;
					String floor = v < 0.3f ? "minecraft:cobbled_deepslate" : v < 0.44f ? "minecraft:tuff" : v > 0.78f ? "minecraft:coarse_dirt"
							: v > 0.68f ? "minecraft:gravel" : null;
					if (floor != null) {
						b.run(wx, wz, down - 4, down - 4, floor);
					}
				}
				for (int n = 0; n < turns.length; n++) {
					float when = OrCracks.CUT_FROM + OrLand.TURN * (float) (from + n);
					if (!turns[n].runs.isEmpty()) {
						final float due = when;
						cutEdits++;
						turns[n].made = () -> cutMade(due);
						q.act(when, new Plan.Edit(turns[n]));
					}
				}
				cutStages++;
			});
		}

		/** The cuts' turns' edits made, those asked for, the stages that asked, and when the last went in and how late the worst was (strike seconds), for the log. */
		int cutEdits, cutIn, cutStages, cutStagesAll;
		float cutLastAt, cutWorstLate;

		/**
		 * A turn's edit has gone into the world, due at {@code due}: said once the last has, with how late (the engine paces the edits by the
		 * frames: java/docs/orrery-port/W1-land-first.md), against the second the first island lifts. The clock is the strike's as it was
		 * stepped last.
		 */
		void cutMade(float due) {
			float now = Plan.clock;
			cutIn++;
			cutLastAt = Math.max(cutLastAt, now);
			cutWorstLate = Math.max(cutWorstLate, now - due);
			if (cutStages == cutStagesAll && cutIn == cutEdits) {
				Log.detail(LOG, "orrery: the cuts under the islands are all in at {} s (the last turn was due at {} s, the worst went in {} s after its turn; the first island lifts at {} s, the ring's from {} s)",
						Plan.f2(cutLastAt), Plan.f2(OrCracks.CUT_TO), Plan.f2(cutWorstLate), Plan.f2(OrGeo.OR_T_SHUDDER), Plan.f2(OrGeo.OR_T_LIFT));
			}
		}

		/** The walls of part {@code part} of {@code parts} ledged and pocked. */
		void pock(Plan q, float t, int part, int parts) {
			Blocks b = new Blocks();
			keepLate(b);
			for (int k = part; k < cuts.size(); k += parts) {
				OrLand.Col c = cuts.get(k);
				if (c.crack || c.edge >= 5.0f) {
					continue;
				}
				int x = c.x, z = c.z;
				for (int yy = c.bc + 1; yy < c.bc + 36; yy++) {
					if (OrLand.eroded(geo, x, yy, z, c.edge)) {
						b.run(geo.origin[0] + x, geo.origin[2] + z, geo.origin[1] + yy, geo.origin[1] + yy, "minecraft:air");
					}
				}
			}
			q.act(t + 0.05f, new Plan.Edit(b));
		}

		/** A part of an island laid down (into {@code stamps}), once what it loses on the way is known. */
		void stampPart(Plan p, float t, int i, int part) {
			p.later(t, q -> {
				// (not for ever: laid down whole rather than not at all)
				if (!struck.on && t < 27.0f) {
					stampPart(q, t + 0.5f, i, part);
					return;
				}
				stamps.add(OrLandSwap.stamp(geo, land, i, part, 6));
			});
		}

		// ---- the swap ------------------------------------------------------------------------------------------------------------------

		/** The swap: the old land out, the craters dug, the islands in, all at one stroke. */
		void swap(Plan p) {
			final float t0 = OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD;
			int[] origin = geo.origin;
			// (the islands as they stood go, a part a stage)
			for (int part = 0; part < 4; part++) {
				final int pt = part;
				p.later(t0 - 0.05f + 0.05f * (float) part, q -> {
					Blocks b = new Blocks();
					for (int k = pt; k < cuts.size(); k += 4) {
						OrLand.Col c = cuts.get(k);
						int x = c.x, z = c.z;
						int wx = origin[0] + x, wz = origin[2] + z;
						int floor = origin[1] + c.floor();
						b.run(wx, wz, origin[1] + c.bc + 1, Math.min(origin[1] + 100, sky), "minecraft:air");
						// (rubble heaped on the floor they left)
						float n = OrGeo.vn(geo.seed, (float) x / 4.0f, (float) z / 4.0f, 62);
						if (n > 0.56f) {
							int high = (int) ((n - 0.56f) * 11.0f);
							String what;
							switch ((int) (OrGeo.h(geo.seed, x, z, 63) * 6.0f)) {
								case 0 -> what = "minecraft:cobblestone";
								case 1 -> what = "minecraft:coarse_dirt";
								case 2 -> what = "minecraft:tuff";
								case 3 -> what = "minecraft:gravel";
								case 4 -> what = "minecraft:cobbled_deepslate";
								default -> what = "minecraft:stone";
							}
							// (down in a furrow, where one was ploughed here)
							Short to = land.ploughedAt(x, z);
							int fl = to == null ? floor : Math.min(floor, origin[1] + to);
							b.run(wx, wz, fl, fl + high, what);
						}
					}
					q.act(t0 + 0.05f * (float) pt, new Plan.Edit(b));
				});
			}
			// (the craters where they strike, and the great one in the middle, a stage each few)
			p.later(t0 + 0.2f, q -> {
				Blocks b = new Blocks();
				OrLandSwap.crater(b, geo, new float[] {geo.land[0][0], geo.land[0][2]}, 34.0f, 18.0f, geo.base[0] - 8.0f, true, land.ploughed);
				q.act(t0 + 0.25f, new Plan.Edit(b));
			});
			for (int part = 0; part < 4; part++) {
				final int pt = part;
				p.later(t0 + 0.24f + 0.02f * (float) part, q -> {
					Blocks b = new Blocks();
					for (int i = 7 + pt; i < OrGeo.OR_N; i += 4) {
						OrLandSwap.crater(b, geo, new float[] {geo.rest[i][0], geo.rest[i][2]}, 15.0f, 6.0f, geo.rest[i][1] - OrGeo.SIT[2], false, land.ploughed);
					}
					q.act(t0 + 0.3f, new Plan.Edit(b));
				});
			}
			// (the land round the pit burnt and strewn, thinning out)
			for (int part = 0; part < 4; part++) {
				final int pt = part;
				p.later(t0 + 0.32f + 0.02f * (float) part, q -> q.act(t0 + 0.36f + 0.02f * (float) pt, new Plan.Edit(OrLandSwap.scorch(geo, pt, 4))));
			}
			p.later(t0 + 0.4f, q -> {
				int k = 0;
				for (Blocks b : stamps) {
					q.act(t0 + 0.45f + 0.004f * (float) k, new Plan.Edit(b));
					k++;
				}
				stamps.clear();
			});
			// (and what is left of the clockwork)
			for (int part = 0; part < 12; part++) {
				final int pt = part;
				p.later(t0 + 0.95f + 0.03f * (float) part, q -> q.act(t0 + 1.0f + 0.03f * (float) pt, new Plan.Edit(OrMachine.wreck(geo, pt, 12))));
			}
			// (the fallen star in the middle: OrWreck, which a keeper takes on as it is laid, to run on after the strike)
			OrWreck.stages(p, t0 + 1.45f, geo, me, dim, (x, z) -> ground.wet.contains(RustMath.key(x, z)), keeper);
			// (nothing living or lying is left among them)
			p.at(OrGeo.OR_T_SWAP - 0.1f, "execute positioned " + Plan.f1((double) origin[0] + 0.5) + " " + Plan.num((double) origin[1]) + " "
					+ Plan.f1((double) origin[2] + 0.5) + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..140]");
		}
	}
}
