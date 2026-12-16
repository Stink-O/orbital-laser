package dev.orbital.orrery;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.util.RustMath;
import java.util.Arrays;

/**
 * <b>The landing simulation's walk</b> (job A3b): orrery.rs's {@code Sim} ({@code new}, {@code room}, {@code threw}, {@code fling}, {@code island},
 * {@code bite}, {@code shove}, {@code flush}, {@code send}) with {@code Hit} and {@code Plough}. Each island's hull is turned to where the island is
 * at a strike second, step by step ({@link #STEP}), and walked against the land that stays ({@link OrStand}) and the pit's floor: where a point
 * is inside the land the land is ploughed out (the runs of {@link #flush}, the stand's and the swap's record of it), rubble is thrown, pieces
 * are bitten off the island's own blocks ({@code Land.cols}, in place), the island is knocked ({@code OrGeo.addKnock}) and the blow told
 * ({@code OrGeo.addContacts}).
 *
 * <p>The work is metered as the Rust meters it ({@link #spend}, the same constants at the same places: island 5,000, a point 170, 100 a hit, a
 * plough cell 130, a bite's column 150 and block 70, a fling 900, a heap 200, a {@code Blocks} run 60 + 8 a palette entry, a send the rubble's
 * floats), because {@link OrSim}'s stages end on {@link #SIM_BUDGET} and where they end sets when the stage's edits are made (the plan's {@code job}
 * lines, which the parity dump compares). Everything is flat arrays and {@code long} spots: the inner loops (a few thousand points an island a
 * step) allocate nothing.
 *
 * <p>Every float is the Rust's f32 in the Rust's order (left to right, no fused multiply-add), every draw of the dice is made in the Rust's
 * order (an array literal's elements and a call's arguments are evaluated left to right), and the casts are the Rust's (saturating).
 *
 * <p><b>Owner: package A (A3).</b>
 */
final class OrLanding {
	/** The walk's step, and where it ends (strike seconds). */
	static final float STEP = 0.1f, SIM_TO = 38.0f;
	/** The work a stage of the walk does at most before it hands on to the next ({@code SIM_BUDGET}). */
	static final long SIM_BUDGET = 3_500_000L;
	/** The most rubble thrown by the walk in each phase (before 9 s, to the fall, after it). */
	static final int[] PIECES = {5_000, 9_000, 12_000};
	/** The most blocks bitten off an island. */
	static final int BITES = 1_100;
	/** The rubble is given to the game when the walk's strike second has passed each of these ({@code [6.0, 12.0, 20.0, OR_T_FALL, 32.0]}). */
	static final float[] MARKS = {6.0f, 12.0f, 20.0f, OrGeo.OR_T_FALL, 32.0f};

	private static final int WATER = OrStand.WATER, TREE = OrStand.TREE;

	final OrStand stand;
	final OrHull[] hulls;
	/** The step and the island next. */
	int k = 0, i = 1;
	private final OrPlough plough = new OrPlough();
	private Blocks bites = new Blocks();
	private Blocks heaps = heapBlocks();
	private final LongSet heaped = new LongSet();
	private OrFloats pieces = new OrFloats();
	private final int[] thrown = new int[3];
	private final OrDebris.Dice dice;
	/** The blows to tell ({@code OrWords.CONTACT} floats each) and the shakes to make (when, strength, seconds). */
	private OrFloats events = new OrFloats(), shakes = new OrFloats();
	private final float[] lastEvent = new float[OrGeo.OR_N], lastKnock = new float[OrGeo.OR_N], lastBite = new float[OrGeo.OR_N];
	private float lastAny = -9.0f;
	private final int[] bitten = new int[OrGeo.OR_N];
	/** The batches of rubble sent so far. */
	int sent;
	/** The player as it fired, from the origin. */
	private final float[] ear;
	private final int floor, sky;
	/** The work counted so far ({@code meter::spent()}). */
	private long spent;
	/** The knocks and blows made so far, and how many of them the clients have been told of. */
	int knocksMade, blowsMade, knocksTold, blowsTold;

	// ---- scratch (the walk allocates nothing a point) ----
	private final float[] atS = new float[3], wasS = new float[3], sv = new float[3], bv = new float[3], fromS = new float[3], flyS = new float[3],
			tmpS = new float[3];
	private int[] hitN, ord;
	private float[] hitAt, hitDepth, wetAt;
	private long[] hitSpot, sortKeys;

	OrLanding(OrGeo g, OrLand.Contacts k, OrStand stand, OrHull[] hulls) {
		this.stand = stand;
		this.hulls = hulls;
		this.dice = new OrDebris.Dice(g.seed ^ 0x0C07AC7);
		Arrays.fill(lastEvent, -9.0f);
		Arrays.fill(lastKnock, -9.0f);
		Arrays.fill(lastBite, -9.0f);
		this.ear = g.rel(k.me);
		this.floor = k.floor - g.origin[1];
		this.sky = k.sky - g.origin[1];
		int most = 0;
		for (OrHull h : hulls) {
			most = Math.max(most, h.count);
		}
		hitN = new int[most];
		ord = new int[most];
		hitAt = new float[3 * most];
		hitDepth = new float[most];
		wetAt = new float[3 * most];
		hitSpot = new long[most];
		sortKeys = new long[most];
	}

	private static Blocks heapBlocks() {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		b.shed = true;
		return b;
	}

	/** {@code meter::spend}. */
	void spend(long n) {
		spent += n;
	}

	/** {@code meter::spent}. */
	long spent() {
		return spent;
	}

	/** Rust's f32::hypot on Linux (glibc's hypotf: the squares summed in double, one square root, rounded once). */
	private static float hypot(float a, float b) {
		return (float) Math.sqrt((double) a * (double) a + (double) b * (double) b);
	}

	/** {@code Blocks::put}: {@code 60 + 8} a palette entry on the meter, counted even when the run is empty. */
	private void put(Blocks b, int x, int z, int y0, int y1, String block, boolean surface) {
		spend(60L + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, null, surface);
	}

	/** {@code Blocks::run}. */
	private void run(Blocks b, int x, int z, int y0, int y1, String block) {
		put(b, x, z, y0, y1, block, false);
	}

	// ---- the rubble ---------------------------------------------------------------------------------------------------------------

	private static int phase(float t) {
		return t < 9.0f ? 0 : t < OrGeo.OR_T_FALL ? 1 : 2;
	}

	/** Room for more rubble at t. */
	private boolean room(float t) {
		int phase = phase(t);
		return thrown[phase] < PIECES[phase];
	}

	/** A piece of {@code block} thrown from {@code from} at {@code v}, to lie where it comes down. */
	private void fling(float t, float[] from, float[] v, int block, float size, float drag, float floorAt) {
		if (!room(t)) {
			return;
		}
		spend(900);
		float g = drag > 0.8f ? 9.0f : 22.0f;
		// (where it comes down, taken twice: the ground it will lie on may not be the ground it left)
		float rest = floorAt;
		if (drag < 0.8f) {
			for (int n = 0; n < 2; n++) {
				float up = v[1] * v[1] + 2.0f * g * (from[1] - rest);
				float air = up > 0.0f ? (v[1] + (float) Math.sqrt((double) up)) / g : 0.3f;
				int x = (int) RustMath.roundF(from[0] + v[0] * air * 0.92f), z = (int) RustMath.roundF(from[2] + v[2] * air * 0.92f);
				long s = stand.spot(x, z);
				rest = OrStand.Spot.has(s) ? (float) OrStand.Spot.ground(s) : floorAt;
			}
		}
		float born = t + dice.range(0.0f, 0.1f), spin = dice.range(1.5f, 9.0f), life = dice.range(3.5f, 8.0f);
		OrDebris.piece(pieces, from, born, v, g, size, spin, block, rest, life, drag);
		thrown[phase(t)]++;
	}

	/** The speed of point {@code n} of the hull at {@code (ax, ay, az)} now: its velocity into {@code v}, capped at 30 (nothing thrown at a diving island's full speed), and the uncapped speed returned. */
	private float speedOf(OrHull.Turn before, OrHull hull, int n, float ax, float ay, float az, float[] v) {
		before.at(hull.pts[3 * n], hull.pts[3 * n + 1], hull.pts[3 * n + 2], wasS);
		float v0 = (ax - wasS[0]) / STEP, v1 = (ay - wasS[1]) / STEP, v2 = (az - wasS[2]) / STEP;
		float l = (float) Math.sqrt((double) (v0 * v0 + v1 * v1 + v2 * v2));
		float s = 30.0f / Math.max(l, 30.0f);
		v[0] = v0 * s;
		v[1] = v1 * s;
		v[2] = v2 * s;
		return l;
	}

	// ---- an island at a step ------------------------------------------------------------------------------------------------------

	/** Island i at strike second t against the land. */
	void island(OrGeo g, OrLand.Land land, int i, float t) {
		int ring = OrGeo.ring(i);
		if (t < g.lift[i] + 0.12f || t > g.hit(i) + OrGeo.SKID_T[ring] + 0.15f) {
			return;
		}
		spend(5_000);
		OrHull.Turn now = new OrHull.Turn(g, i, t);
		OrHull hull = hulls[i];
		float reach = hull.r;
		if (now.c[1] - reach > stand.highest(now.c[0], now.c[2], reach)) {
			return;
		}
		int nh = 0, nw = 0;
		float[] at = atS;
		for (int n = 0; n < hull.count; n++) {
			spend(170);
			now.at(hull.pts[3 * n], hull.pts[3 * n + 1], hull.pts[3 * n + 2], at);
			long spot = stand.spot((int) RustMath.roundF(at[0]), (int) RustMath.roundF(at[2]));
			if (!OrStand.Spot.has(spot)) {
				continue;
			}
			float ground = (float) OrStand.Spot.ground(spot), top = (float) OrStand.Spot.top(spot);
			int over = OrStand.Spot.over(spot);
			if (at[1] < ground - 0.4f) {
				hitN[nh] = n;
				hitAt[3 * nh] = at[0];
				hitAt[3 * nh + 1] = at[1];
				hitAt[3 * nh + 2] = at[2];
				hitDepth[nh] = ground - at[1];
				hitSpot[nh++] = spot;
			} else if (over == TREE && at[1] < top) {
				hitN[nh] = n;
				hitAt[3 * nh] = at[0];
				hitAt[3 * nh + 1] = at[1];
				hitAt[3 * nh + 2] = at[2];
				hitDepth[nh] = Math.min(top - at[1], 2.0f);
				hitSpot[nh++] = spot;
			} else if (over == WATER && at[1] < top) {
				wetAt[3 * nw] = at[0];
				wetAt[3 * nw + 1] = at[1];
				wetAt[3 * nw + 2] = at[2];
				nw++;
			}
		}
		// ---- water struck: thrown up in sheets
		if (nw > 0) {
			int step = Math.max(nw / 8, 1);
			for (int w = 0; w < nw; w += step) {
				fromS[0] = wetAt[3 * w];
				fromS[1] = wetAt[3 * w + 1];
				fromS[2] = wetAt[3 * w + 2];
				for (int rep = 0; rep < 4; rep++) {
					flyS[0] = dice.range(-9.0f, 9.0f);
					flyS[1] = dice.range(8.0f, 22.0f);
					flyS[2] = dice.range(-9.0f, 9.0f);
					float size = dice.range(0.35f, 1.1f);
					fling(t, fromS, flyS, OrDebris.WATER, size, 0.2f, fromS[1] - 1.0f);
				}
			}
		}
		if (ring == 2 && g.rider != i && t >= g.hit(i) && t <= g.hit(i) + OrGeo.SKID_T[ring]) {
			shove(g, i, t, now.c);
		}
		if (nh == 0) {
			return;
		}
		// (stable, deepest first: the key's high half orders the depth, its low half the point's place)
		for (int j = 0; j < nh; j++) {
			sortKeys[j] = ((long) (0x7FFFFFFF - Float.floatToRawIntBits(hitDepth[j])) << 32) | j;
		}
		Arrays.sort(sortKeys, 0, nh);
		for (int j = 0; j < nh; j++) {
			ord[j] = (int) sortKeys[j];
		}
		spend(100L * nh);
		OrHull.Turn before = new OrHull.Turn(g, i, t - STEP);

		// ---- the land ploughed out
		// (the underside's slope, so a leaning island's furrow lies close under it)
		float up0 = now.m[0][1], up1 = Math.max(now.m[1][1], 0.55f), up2 = now.m[2][1];
		for (int j = 0; j < nh; j++) {
			int h = ord[j];
			float hx = hitAt[3 * h], hy = hitAt[3 * h + 1], hz = hitAt[3 * h + 2];
			long hspot = hitSpot[h];
			int cx = (int) RustMath.roundF(hx), cz = (int) RustMath.roundF(hz);
			// (the ground itself, or only what grows on it)
			boolean tree = hy >= (float) OrStand.Spot.ground(hspot) - 0.4f;
			for (int dz = -2; dz <= 2; dz++) {
				for (int dx = -2; dx <= 2; dx++) {
					if (dx * dx + dz * dz > 5) {
						continue;
					}
					spend(130);
					int x = cx + dx, z = cz + dz;
					long spot = stand.spot(x, z);
					if (!OrStand.Spot.has(spot)) {
						continue;
					}
					// (a ragged edge: never a clean stamp of the island)
					int rough = (int) (OrGeo.h(g.seed, x, z, 70) * 3.0f) - 1 + (dx * dx + dz * dz > 2 ? 1 : 0);
					float slope = RustMath.clampF(-(up0 * (float) dx + up2 * (float) dz) / up1, -2.0f, 3.0f);
					int to = (int) Math.floor((double) (hy + slope)) + rough;
					int ground = OrStand.Spot.ground(spot);
					if (tree) {
						to = Math.max(to, ground);
					}
					boolean pit = OrStand.Spot.pit(spot);
					if (pit) {
						if (to >= ground) {
							continue;
						}
						to = Math.max(to, ground - 12);
					}
					short toS = (short) Math.max(to, floor + 1);
					if (toS >= OrStand.Spot.top(spot) || (hypot((float) x - ear[0], (float) z - ear[2]) < 3.5f && Math.abs((float) ground - ear[1]) < 4.0f)) {
						continue;
					}
					int top = pit ? ground - 1 : stand.reachUp(x, z);
					short topS = (short) Math.min(top, sky);
					int e = plough.entry(x, z, toS, topS, spot);
					int lowest = Math.min(plough.to(e), toS);
					plough.setTo(e, lowest);
					stand.cut.put(x, z, lowest);
					land.ploughed.put(RustMath.key(x, z), (short) lowest);
				}
			}
		}

		// ---- the rubble of what was there
		int some = Math.min(nh, 14);
		int stride = Math.max(nh / some, 1);
		float fastest = 0.0f;
		for (int j = 0, taken = 0; j < nh && taken < some; j += stride, taken++) {
			int h = ord[j];
			float hx = hitAt[3 * h], hy = hitAt[3 * h + 1], hz = hitAt[3 * h + 2];
			long hspot = hitSpot[h];
			float speed = speedOf(before, hull, hitN[h], hx, hy, hz, sv);
			fastest = Math.max(fastest, speed);
			float ground = (float) OrStand.Spot.ground(hspot);
			boolean tree = hy >= ground - 0.4f;
			float out0 = hx - now.c[0], out1 = hz - now.c[2];
			float l = Math.max(hypot(out0, out1), 1.0f);
			int n = 2 + (int) Math.min(speed / 14.0f, 3.0f);
			for (int m = 0; m < n; m++) {
				fromS[0] = hx + dice.range(-1.5f, 1.5f);
				fromS[1] = tree ? hy + dice.range(-1.0f, 1.5f) : ground + dice.range(0.0f, 1.0f);
				fromS[2] = hz + dice.range(-1.5f, 1.5f);
				float push = dice.range(2.0f, 13.0f);
				flyS[0] = sv[0] * 0.55f + out0 / l * push + dice.range(-4.0f, 4.0f);
				flyS[1] = Math.max(sv[1], 0.0f) * 0.4f + dice.range(6.0f, 21.0f);
				flyS[2] = sv[2] * 0.55f + out1 / l * push + dice.range(-4.0f, 4.0f);
				if (tree) {
					// (the trunk in chunks, its crown in a cloud)
					boolean leaf = m > 0;
					int block = OrDebris.woodBlock(OrStand.Spot.wood(hspot), leaf);
					float size = leaf ? dice.range(0.3f, 0.65f) : dice.range(0.8f, 1.25f);
					if (leaf) {
						flyS[1] = flyS[1] * 0.6f;
					}
					fling(t, fromS, flyS, block, size, leaf ? 1.2f : 0.1f, ground);
				} else {
					int block = OrDebris.matBlock(OrStand.Spot.mat(hspot), dice);
					float size = dice.f() < 0.08f ? dice.range(1.4f, 2.6f) : dice.range(0.3f, 1.05f);
					fling(t, fromS, flyS, block, size, 0.1f, ground - 2.0f);
				}
			}
		}

		// ---- pieces broken off the island on the side that struck
		// (where it meets the surface, not what is buried: and not once it is down)
		if (g.rider != i && t - lastBite[i] >= 0.22f && bitten[i] < BITES && t < g.hit(i) + 0.35f) {
			lastBite[i] = t;
			// (the first the shallowest to the depth of 2: the first of the equals)
			int first = hitN[ord[0]];
			float best = Math.abs(hitDepth[ord[0]] - 2.0f);
			for (int j = 1; j < nh; j++) {
				float s = Math.abs(hitDepth[ord[j]] - 2.0f);
				if (Float.compare(s, best) < 0) {
					best = s;
					first = hitN[ord[j]];
				}
			}
			float ax = hull.pts[3 * first], az = hull.pts[3 * first + 2];
			int second = -1;
			for (int j = nh - 1; j >= 0; j--) {
				int n = hitN[ord[j]];
				float dx = ax - hull.pts[3 * n], dz = az - hull.pts[3 * n + 2];
				if (dx * dx + dz * dz > 80.0f) {
					second = n;
					break;
				}
			}
			for (int w = 0; w < 2; w++) {
				int n = w == 0 ? first : second;
				if (n < 0) {
					continue;
				}
				float lx = hull.pts[3 * n], ly = hull.pts[3 * n + 1], lz = hull.pts[3 * n + 2];
				now.at(lx, ly, lz, tmpS);
				float speed = speedOf(before, hull, n, tmpS[0], tmpS[1], tmpS[2], bv);
				float r = 1.8f + Math.min(speed * 0.04f, 1.2f) + Math.min(hitDepth[ord[0]] * 0.2f, 1.2f);
				bite(g, land, i, t, lx, ly, lz, r, now, bv);
			}
		}

		// ---- knocked by it
		float hard = Math.min((float) nh / 22.0f, 1.0f) * (0.45f + Math.min(fastest / 25.0f, 1.0f));
		if (hard > 0.12f && t - lastKnock[i] >= 0.9f && t < g.hit(i) - 0.9f) {
			lastKnock[i] = t;
			float mid0 = 0.0f, mid1 = 0.0f;
			for (int j = 0; j < nh; j++) {
				int h = ord[j];
				mid0 += (hitAt[3 * h] - now.c[0]) / (float) nh;
				mid1 += (hitAt[3 * h + 2] - now.c[2]) / (float) nh;
			}
			float l = Math.max(hypot(mid0, mid1), 0.1f);
			boolean rider = g.rider == i;
			float hd = Math.min(hard, 1.0f);
			g.addKnock(i, new OrGeo.Knock(t, (1.2f + 3.8f * hd) * (rider ? 0.35f : 1.0f), new float[] {-mid1 / l, 0.0f, mid0 / l}, rider ? 0.0f : 0.05f + 0.14f * hd));
			knocksMade++;
		}

		// ---- and told of
		if (nh >= 3 && t - lastEvent[i] >= 0.6f && t - lastAny >= 0.2f) {
			lastEvent[i] = t;
			lastAny = t;
			int h = ord[0];
			float ex = hitAt[3 * h], ey = Math.max((float) OrStand.Spot.ground(hitSpot[h]), hitAt[3 * h + 1]), ez = hitAt[3 * h + 2];
			events.add(t, ex, ey, ez, OrGeo.OR_CONTACT);
			blowsMade++;
			float d = hypot(ex - ear[0], ez - ear[2]);
			float near = Math.min(1.2f / (1.0f + d / 90.0f), 1.0f);
			float big = Math.min((float) nh / 30.0f, 1.0f);
			boolean own = g.rider == i;
			shakes.add(t, own ? 0.3f + 0.25f * big : (0.14f + 0.28f * big) * near, 0.45f + 0.45f * big);
		}
	}

	/**
	 * Break off what island i has within {@code r} of {@code local} (as it lay): out of the world and out of what it will be laid down from, some
	 * of it thrown.
	 */
	private void bite(OrGeo g, OrLand.Land land, int i, float t, float lx, float ly, float lz, float r, OrHull.Turn now, float[] v) {
		int ri = (int) Math.ceil((double) r);
		int cx = (int) RustMath.roundF(lx), cy = (int) Math.floor((double) ly), cz = (int) RustMath.roundF(lz);
		for (int z = cz - ri; z <= cz + ri; z++) {
			for (int x = cx - ri; x <= cx + ri; x++) {
				spend(150);
				float flat = (float) ((x - cx) * (x - cx) + (z - cz) * (z - cz));
				OrLand.LCol col = land.cols.get(RustMath.key(x, z));
				if (col == null || flat > r * r || col.island != i) {
					continue;
				}
				int start = col.start;
				short[] blocks = col.blocks;
				boolean running = false;
				int runFrom = 0;
				for (int y = cy - ri; y <= cy + ri + 1; y++) {
					spend(70);
					int kk = y - start;
					boolean gone = false;
					if (y <= cy + ri && kk >= 0 && kk < blocks.length && blocks[kk] != 0) {
						float dy = (float) (y - cy);
						gone = flat + dy * dy <= r * r * (0.6f + 0.8f * OrGeo.h(g.seed, x * 31 + y, z, 72));
					}
					if (gone) {
						String name = land.names.nameOf(blocks[kk]);
						blocks[kk] = 0;
						bitten[i]++;
						if (!running) {
							running = true;
							runFrom = y;
						}
						if (dice.f() < 0.28f) {
							now.at((float) x, (float) y + 0.5f, (float) z, tmpS);
							flyS[0] = v[0] * 0.8f + dice.range(-7.0f, 7.0f);
							flyS[1] = v[1] * 0.5f + dice.range(-2.0f, 11.0f);
							flyS[2] = v[2] * 0.8f + dice.range(-7.0f, 7.0f);
							int block = OrDebris.blockOf(name);
							float size = dice.f() < 0.1f ? dice.range(1.3f, 2.2f) : dice.range(0.5f, 1.0f);
							long s = stand.spot((int) RustMath.roundF(tmpS[0]), (int) RustMath.roundF(tmpS[2]));
							float floorAt = OrStand.Spot.has(s) ? (float) OrStand.Spot.ground(s) : g.base[i] - 11.0f;
							fromS[0] = tmpS[0];
							fromS[1] = tmpS[1];
							fromS[2] = tmpS[2];
							fling(t, fromS, flyS, block, size, 0.1f, floorAt);
						}
					} else if (running) {
						running = false;
						run(bites, g.origin[0] + x, g.origin[2] + z, g.origin[1] + runFrom, g.origin[1] + y - 1, "minecraft:air");
					}
				}
			}
		}
	}

	/** An outer island driving on after it struck: earth banked up along both its sides, and heaped ahead of where it stops. */
	private void shove(OrGeo g, int i, float t, float[] c) {
		float dx = g.rest[i][0] - g.land[i][0], dz = g.rest[i][2] - g.land[i][2];
		float l = hypot(dx, dz);
		if (l < 1.0f) {
			return;
		}
		float fx = dx / l, fz = dz / l;
		float s = (t - g.hit(i)) / OrGeo.SKID_T[2];
		for (int w = 0; w < 2; w++) {
			float side = w == 0 ? -1.0f : 1.0f;
			for (int across = 14; across <= 20; across++) {
				for (int along = -2; along <= 2; along++) {
					float a = (float) across;
					float x = c[0] + fx * (float) along * 1.2f - fz * side * a, z = c[2] + fz * (float) along * 1.2f + fx * side * a;
					heap(g, x, z, 3.4f - Math.abs(a - 16.0f) * 0.8f);
				}
			}
			// (clods thrown off the banks as it goes)
			long spot = stand.spot((int) (c[0] - fz * side * 16.0f), (int) (c[2] + fx * side * 16.0f));
			if (OrStand.Spot.has(spot)) {
				float ground = (float) OrStand.Spot.ground(spot);
				for (int n = 0; n < 14; n++) {
					fromS[0] = c[0] - fz * side * 15.0f + dice.range(-4.0f, 4.0f);
					fromS[1] = ground + 1.0f;
					fromS[2] = c[2] + fx * side * 15.0f + dice.range(-4.0f, 4.0f);
					float out = dice.range(5.0f, 17.0f) * side;
					float on = dice.range(4.0f, 20.0f) * (1.0f - s);
					flyS[0] = -fz * out + fx * on;
					flyS[1] = dice.range(7.0f, 24.0f);
					flyS[2] = fx * out + fz * on;
					int block = OrDebris.matBlock(OrStand.Spot.mat(spot), dice);
					float size = dice.f() < 0.08f ? dice.range(1.4f, 2.4f) : dice.range(0.3f, 1.0f);
					fling(t, fromS, flyS, block, size, 0.1f, ground - 1.0f);
				}
			}
		}
		if (s > 0.7f) {
			float[] at = g.rest[i];
			for (int ahead = 15; ahead <= 23; ahead++) {
				for (int across = -13; across <= 13; across++) {
					float a = (float) ahead, b = (float) across;
					float q = b / 15.0f;
					heap(g, at[0] + fx * a - fz * b, at[2] + fz * a + fx * b, (5.6f - Math.abs(a - 16.0f) * 0.7f) * (1.0f - q * q));
				}
			}
		}
	}

	/** A heap of earth {@code high} tall at (x, z), once a column. */
	private void heap(OrGeo g, float fx, float fz, float high) {
		spend(200);
		int x = (int) RustMath.roundF(fx), z = (int) RustMath.roundF(fz);
		float n = OrGeo.h(g.seed, x, z, 73);
		int height = (int) RustMath.roundF(high + (n - 0.5f) * 2.2f);
		if (height < 1 || heaped.contains(RustMath.key(x, z))) {
			return;
		}
		long spot = stand.spot(x, z);
		if (!OrStand.Spot.has(spot) || OrStand.Spot.pit(spot) || OrStand.Spot.over(spot) == WATER) {
			return;
		}
		heaped.add(RustMath.key(x, z));
		String block = OrDebris.skinBlock(OrStand.Spot.mat(spot), OrGeo.h(g.seed, x, z, 74), 0);
		put(heaps, g.origin[0] + x, g.origin[2] + z, 0, height - 1, block, true);
	}

	// ---- what the step hands to the plan --------------------------------------------------------------------------------------------

	/** The step's edits, blows and jolts handed to the plan. */
	void flush(OrGeo g, Plan q, float t) {
		// (what would come once the picture is held goes in then, all of it before the swap's first edit: a cut after that would take a bite
		// out of an island laid down)
		float editAt = t > OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD - 0.25f ? OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD - 0.12f : t;
		if (!plough.isEmpty()) {
			Blocks out = new Blocks();
			// (the dressing is left out rather than hold up what comes after, if the game falls behind)
			Blocks skin = heapBlocks();
			long[] keys = plough.sort();
			int count = plough.size();
			for (int j = 0; j < count; j++) {
				int x = OrPlough.keyX(keys[j]), z = OrPlough.keyZ(keys[j]);
				int e = plough.find(keys[j]);
				int wx = g.origin[0] + x, wz = g.origin[2] + z;
				int to = g.origin[1] + plough.to(e);
				long spot = plough.spot(e);
				int ground = OrStand.Spot.ground(spot);
				// (under water it is water that fills the cut)
				boolean under = OrStand.Spot.over(spot) == WATER;
				int top = under ? ground - 1 : plough.top(e);
				run(out, wx, wz, to, g.origin[1] + top, under ? "minecraft:water" : "minecraft:air");
				float n = OrGeo.h(g.seed, x, z, 71);
				int deep = ground - plough.to(e);
				if (deep < 0 || under) {
					continue;
				}
				boolean pit = OrStand.Spot.pit(spot);
				if (n < 0.6f) {
					String block = OrDebris.skinBlock(OrStand.Spot.mat(spot), n / 0.6f, deep);
					if (pit) {
						run(skin, wx, wz, to - 1, to - 1, block);
					} else {
						put(skin, wx, wz, -1, -1, block, true);
					}
				} else if (n > 0.93f && !pit) {
					put(skin, wx, wz, 0, 0, OrDebris.skinBlock(OrStand.Spot.mat(spot), OrGeo.h(g.seed, x, z, 75), 6), true);
				}
			}
			plough.clear();
			q.act(editAt, new Plan.Edit(out));
			if (!skin.runs.isEmpty()) {
				q.act(editAt + 0.04f, new Plan.Edit(skin));
			}
		}
		if (!bites.runs.isEmpty()) {
			Blocks b = bites;
			bites = new Blocks();
			q.act(editAt, new Plan.Edit(b));
		}
		if (!heaps.runs.isEmpty()) {
			Blocks b = heaps;
			heaps = heapBlocks();
			q.act(editAt + 0.08f, new Plan.Edit(b));
		}
		float[] sh = shakes.toArray();
		shakes = new OrFloats();
		for (int j = 0; j + 3 <= sh.length; j += 3) {
			q.shake(sh[j], sh[j + 1], sh[j + 2]);
		}
		if (events.size() > 0) {
			g.addContacts(events.toArray());
			events = new OrFloats();
		}
	}

	/** The rubble thrown so far added to the strike's set, and the set given the game again. */
	void send(Plan q, float at, OrLand.Contacts k) {
		if (pieces.size() == 0) {
			return;
		}
		k.rubble.addAll(pieces.toArray());
		pieces = new OrFloats();
		spend(k.rubble.size());
		k.out.rubble(q, at, k.rubble);
	}

	/**
	 * What the clients are told of the knocks and blows made since the last time (the facts KNOCKS and CONTACTS, whole each time, as the geo has
	 * them: a part is sent again when it has more). The Rust's one process shares the geo and the events; a Java server tells its clients.
	 */
	void tell(Plan q, float at, OrGeo g, OrSend out) {
		if (knocksMade != knocksTold) {
			knocksTold = knocksMade;
			out.geo(q, at, g, OrFacts.Kind.KNOCKS);
		}
		if (blowsMade != blowsTold) {
			blowsTold = blowsMade;
			out.geo(q, at, g, OrFacts.Kind.CONTACTS);
		}
	}

	/** A set of columns ({@code RustMath.key}), open addressing on flat arrays: the Rust's {@code FxSet<(i32, i32)>}, never iterated. */
	private static final class LongSet {
		private static final long EMPTY = Long.MIN_VALUE;
		private long[] keys = new long[256];
		private int size;

		LongSet() {
			Arrays.fill(keys, EMPTY);
		}

		private static int slot(long key, int mask) {
			return (int) ((key * 0x9E3779B97F4A7C15L) >>> 40) & mask;
		}

		boolean contains(long key) {
			int mask = keys.length - 1;
			for (int i = slot(key, mask);; i = (i + 1) & mask) {
				if (keys[i] == key) {
					return true;
				}
				if (keys[i] == EMPTY) {
					return false;
				}
			}
		}

		void add(long key) {
			if (2 * (size + 1) > keys.length) {
				long[] old = keys;
				keys = new long[old.length * 2];
				Arrays.fill(keys, EMPTY);
				size = 0;
				for (long o : old) {
					if (o != EMPTY) {
						add(o);
					}
				}
			}
			int mask = keys.length - 1;
			for (int i = slot(key, mask);; i = (i + 1) & mask) {
				if (keys[i] == key) {
					return;
				}
				if (keys[i] == EMPTY) {
					keys[i] = key;
					size++;
					return;
				}
			}
		}
	}
}
