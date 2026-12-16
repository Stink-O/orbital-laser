package dev.orbital.unloading;

import static dev.orbital.unloading.UlGeo.UL_FIN;
import static dev.orbital.unloading.UlGeo.UL_FIN_GO;
import static dev.orbital.unloading.UlGeo.UL_FIN_RUN;
import static dev.orbital.unloading.UlGeo.UL_P;
import static dev.orbital.unloading.UlGeo.UL_RC;
import static dev.orbital.unloading.UlGeo.UL_RELOAD;
import static dev.orbital.unloading.UlGeo.UL_SCAN;
import static dev.orbital.unloading.UlGeo.UL_T0;
import static dev.orbital.unloading.UlGeo.UL_T1;

import dev.orbital.Plan;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The Unloading's sounds' schedule (strike/ul_sounds.rs; the Rust's tools/sounds_unloading.py builds the files): the only schedule,
 * every time taken from `UlGeo`'s clock. All of them follow the player (`playsound EVENT master @s ~ ~ ~ VOLUME PITCH`, which the
 * strike sends to the firer's client to play dead centre, as Horizon plays an `Act::Sound` with no point), so a level here is what
 * is heard; what is far off is the far take of its sound, late by the distance.
 *
 * <p>The player may be anywhere up to 1,000 blocks from the last chunk, and may be carried to it (`UlVoid`), so each part is worked
 * out as it comes due (a stage), for wherever they are by then (`live`):
 *
 * <pre>
 *   scan        at 0: the scan, its twelfth pulse on UL_SCAN
 *   drop        with drop_sub, their blow on UL_SCAN: the world lets go
 *   horizon     HORIZON_AT: the far land going, under the slabs
 *   slab_*      (`slabs`) the great squares of far land nearest the player, as each goes: _near beside them, _mid, _far by the
 *               distance, late by it; never two within SLAB_GAP
 *   land        LAND_AT: the real chunks that have no cue of their own, quieter the further off
 *   tear1-5     (`window`, a second of the schedule a stage) a real chunk within REACH of the player, its blow LEAD into the file
 *   thud1-3     the same further off (to THUD_REACH), late by the distance, never two within THUD_GAP
 *   sky1-3      a plate of the sky over the player coming down, SKY_GAP apart
 *   ring1-4     the first seven of the eight round the last, a step lower and louder each time; ring_far far off
 *   last        the eighth, with last_sub; last_far far off
 *   hold        HOLD_LEAD before UL_T1: the last chunk in the void, nothing else until the reload
 *   reload      on UL_RELOAD: the world arriving back
 *   finale      on FINALE_AT (UL_FIN): the wave running in from the horizon, gathered into the seat
 *   seat        with seat_sub, on SEAT_AT: the last hit; seat_far far off, a little late
 *   chime       on SEAT_AT (CHIME_LEAD into its file): the scan's chime answered, at full from anywhere
 *   done        on DONE_AT (as the wall of light leaves): the end's own sound, at full from anywhere
 *   pass        as that wall reaches the player (`passAfter` their distance from the last chunk): its air going by, their land back on
 * </pre>
 * The void's own (`unloading.caught`, a player caught and carried) is `UlVoid`'s.
 */
final class UlSounds {
	private UlSounds() {}

	/** A hit's blow is this far into its file; the finale's wave begins this far into its. */
	private static final float LEAD = 0.06f;
	private static final float FINALE_LEAD = 0.06f;
	/** When the finale's wave plays (the reload's end), and when it seats: the strike's last hit. The seat's far take is late by the distance, but never more than SEAT_LATE. */
	static final float FINALE_AT = UL_FIN;
	static final float SEAT_AT = UL_FIN_GO + UL_FIN_RUN;
	private static final float SEAT_LATE = 0.4f;
	/** When the world checks out (the last scan leaves the seat): its own sound, heard the same from anywhere. */
	static final float DONE_AT = SEAT_AT + 0.1f;
	/** The wall of light that leaves then (the pass's ul_swp_at: SWP_A * (exp(SWP_K * s) - 1) blocks out s seconds on) reaches the player `passAfter` their distance: its own sound, its moment PASS_LEAD into its file. */
	static final float SWP_A = 80.0f;
	static final float SWP_K = 1.4f;
	private static final float PASS_LEAD = 0.4f;
	/** The chime on the seat: its note CHIME_LEAD into its file. */
	private static final float CHIME_LEAD = 0.6f;
	/** When the long ones start. */
	private static final float HORIZON_AT = UL_SCAN + 0.1f;
	private static final float LAND_AT = UL_T0 - 0.4f;
	private static final float HOLD_LEAD = 0.3f;
	/** Sound's speed (blocks a second), and the most a sound is ever late (the picture is not left behind). */
	private static final float SPEED = 343.0f;
	private static final float LATE = 1.5f;
	/** The far take of what happens at the last chunk: none of it within FAR0 blocks, all of it past FAR1. */
	private static final float FAR0 = 250.0f;
	private static final float FAR1 = 600.0f;
	/** Tears: for a chunk within REACH chunks of the player, TEAR_VOL within FULL, FAR_DB under that at the reach; never two within GAP seconds. */
	private static final float REACH = 5.0f;
	private static final float FULL = 1.5f;
	private static final float FAR_DB = -12.0f;
	private static final float TEAR_VOL = 0.72f;
	private static final float GAP = 0.45f;
	/** Thuds: for a chunk past that and within THUD_REACH chunks, THUD_VOL falling to THUD_VOL_FAR; never two within THUD_GAP, none within THUD_CLEAR of a tear. */
	private static final float THUD_REACH = 30.0f;
	private static final float THUD_VOL = 0.5f;
	private static final float THUD_VOL_FAR = 0.25f;
	private static final float THUD_GAP = 0.6f;
	private static final float THUD_CLEAR = 0.2f;
	/** The sky's plates: how near the player (chunks), how far apart (s), the volume at the reach and overhead. */
	private static final float SKY_REACH = 6.5f;
	private static final float SKY_GAP = 1.4f;
	private static final float SKY_VOL0 = 0.5f;
	private static final float SKY_VOL1 = 0.75f;
	/** The slabs: far land's squares within SLAB_REACH blocks of the player (to the square's edge), never two heard within SLAB_GAP, SLAB_MOST at most; beside the player within SLAB_NEAR, the far take past SLAB_FAR. */
	private static final float SLAB_REACH = 1300.0f;
	private static final float SLAB_GAP = 0.55f;
	private static final int SLAB_MOST = 14;
	private static final float SLAB_NEAR = 120.0f;
	private static final float SLAB_FAR = 450.0f;
	/** The first seven of the eight round the last, in the order they go: the take of each, the first's pitch and how much lower each next one is, the first's volume (dB) and how much louder each next one is. */
	private static final int[] RING_TAKES = {1, 2, 3, 4, 1, 2, 3};
	private static final float RING_PITCH0 = 1.12f;
	private static final float RING_PITCH_STEP = 0.035f;
	private static final float RING_DB0 = -3.2f;
	private static final float RING_DB_STEP = 0.5f;
	/** How much of that the far take plays at (seven of them roll into each other). */
	private static final float RING_FAR = 0.8f;

	private static float gain(float db) {
		return UlMath.pow(10.0f, db / 20.0f);
	}

	private static float smooth(float x) {
		x = RustMath.maxMinF(x, 0.0f, 1.0f);
		return x * x * (3.0f - 2.0f * x);
	}

	/** How late a sound from `d` blocks off is. */
	private static float late(float d) {
		return Math.min(d / SPEED, LATE);
	}

	/** How long after it leaves the wall of light is `d` blocks out (no later than the horizon's 2 s). */
	static float passAfter(float d) {
		return Math.min(UlMath.ln(1.0f + d / SWP_A) / SWP_K, 2.0f);
	}

	/** Where `p` is from the last chunk's low corner, in chunks (x, z), and how far from its middle, in blocks. */
	private static float[] place(int ccx, int ccz, double[] p) {
		float x = (float) (p[0] / 16.0 - (double) ccx), z = (float) (p[2] / 16.0 - (double) ccz);
		return new float[] {x, z, UlMath.hypot(x - 0.5f, z - 0.5f) * 16.0f};
	}

	/** How much of the near take and of the far take of what happens at the last chunk is heard `d` blocks from it (they cross by power). */
	private static float[] tiers(float d) {
		float w = smooth((d - FAR0) / (FAR1 - FAR0)) * UlMath.FRAC_PI_2;
		return new float[] {UlMath.cos(w), UlMath.sin(w)};
	}

	private static String exact(float v) {
		return new BigDecimal(v).toPlainString();
	}

	private static void play(List<Plan.Ev> ev, float t, String name, float volume, float pitch) {
		if (volume >= 0.05f) {
			ev.add(new Plan.Ev(Math.max(t, 0.0f), "playsound orbitallaser:unloading." + name + " master @s ~ ~ ~ " + exact(Math.min(volume, 1.0f)) + " " + exact(pitch), null));
		}
	}

	/** Part of the schedule worked out when it is due (at `at`, a little before its first sound). */
	private static Plan.Ev stage(float at, Consumer<List<Plan.Ev>> f) {
		return new Plan.Ev(Math.max(at, 0.0f), null, () -> {
			List<Plan.Ev> ev = new ArrayList<>();
			f.accept(ev);
			ev.sort((a, b) -> Float.compare(a.t(), b.t()));
			return ev;
		});
	}

	/** A plate of the sky over the real chunks: the second it goes, its tile. */
	private record Plate(float t, int qi, int qj) {}

	/** The sky's plates over the real chunks (the pass's ul_sky_when): a plate two chunks a side, in the order they go. */
	private static List<Plate> skyPlates(int seed) {
		int r = (int) Math.ceil(UL_RC) + 2;
		List<Plate> out = new ArrayList<>();
		for (int j = -r; j <= r; j++) {
			for (int i = -r; i <= r; i++) {
				UlGeo.Tile t = UlGeo.ulTile(i, j, 1);
				if (t.l() != 1 || t.d() > UL_RC) {
					continue;
				}
				boolean have = false;
				for (Plate o : out) {
					if (o.qi == t.qi() && o.qj == t.qj()) {
						have = true;
						break;
					}
				}
				if (have) {
					continue;
				}
				float u = 1.0f - UlMath.pow(t.d() / UL_RC, 1.0f / UL_P);
				out.add(new Plate(Math.min(UL_T0 + 0.35f + (UL_T1 - 0.9f - UL_T0) * u + 0.8f * (UlGeo.ulH(t.qi(), t.qj(), seed, 16 + 7) - 0.5f), UL_T1 - 0.4f), t.qi(), t.qj()));
			}
		}
		out.sort((a, b) -> {
			int c = Float.compare(a.t, b.t);
			if (c == 0) {
				c = Integer.compare(a.qi, b.qi);
			}
			return c != 0 ? c : Integer.compare(a.qj, b.qj);
		});
		return out;
	}

	/** A slab to play: when it is heard, how far the square's edge is from the player (blocks), its square. */
	record Slab(float t, float d, int l, int qi, int qj) {}

	/**
	 * The slabs for a player at `p`: the far land's squares (the pass's tiles of 2, 4 and 8 chunks) nearest them, each heard as it
	 * goes (late by the distance), the nearest taken first while there is room (SLAB_GAP, SLAB_MOST); in time order.
	 */
	static List<Slab> slabs(int seed, int ccx, int ccz, double[] p) {
		float[] pl = place(ccx, ccz, p);
		float px = pl[0], pz = pl[1];
		List<Slab> cand = new ArrayList<>();
		for (int l = 1; l <= 3; l++) {
			float side = (float) (1 << l);
			int reach = (int) Math.ceil(SLAB_REACH / 16.0f / side) + 1;
			int ci = (int) Math.floor(px / side), cj = (int) Math.floor(pz / side);
			for (int qj = cj - reach; qj <= cj + reach; qj++) {
				for (int qi = ci - reach; qi <= ci + reach; qi++) {
					int i = qi << l, j = qj << l;
					if (UlGeo.ulTile(i, j, 0).l() != l) {
						continue;
					}
					float x0 = (float) i, z0 = (float) j;
					float d = UlMath.hypot(px - RustMath.maxMinF(px, x0, x0 + side), pz - RustMath.maxMinF(pz, z0, z0 + side)) * 16.0f;
					if (d <= SLAB_REACH) {
						cand.add(new Slab(UlGeo.ulWhen(i, j, seed).out() + late(d), d, l, qi, qj));
					}
				}
			}
		}
		cand.sort((a, b) -> {
			int c = Float.compare(a.d, b.d);
			if (c == 0) {
				c = Float.compare(a.t, b.t);
			}
			if (c == 0) {
				c = Integer.compare(a.l, b.l);
			}
			if (c == 0) {
				c = Integer.compare(a.qi, b.qi);
			}
			return c != 0 ? c : Integer.compare(a.qj, b.qj);
		});
		List<Slab> took = new ArrayList<>();
		for (Slab c : cand) {
			if (took.size() >= SLAB_MOST) {
				break;
			}
			boolean room = true;
			for (Slab o : took) {
				if (!(Math.abs(c.t - o.t) >= SLAB_GAP)) {
					room = false;
					break;
				}
			}
			if (room) {
				took.add(c);
			}
		}
		took.sort((a, b) -> Float.compare(a.t, b.t));
		return took;
	}

	private static void playSlabs(List<Plan.Ev> ev, int seed, int ccx, int ccz, double[] p) {
		List<Slab> ss = slabs(seed, ccx, ccz, p);
		for (int n = 0; n < ss.size(); n++) {
			Slab s = ss.get(n);
			String tier;
			float volume;
			if (s.d < SLAB_NEAR) {
				tier = "near";
				volume = 1.0f - 0.3f * s.d / SLAB_NEAR;
			} else if (s.d < SLAB_FAR) {
				tier = "mid";
				volume = 0.75f - 0.3f * (s.d - SLAB_NEAR) / (SLAB_FAR - SLAB_NEAR);
			} else {
				tier = "far";
				volume = 0.65f - 0.35f * (s.d - SLAB_FAR) / (SLAB_REACH - SLAB_FAR);
			}
			play(ev, s.t - LEAD, "slab_" + tier + (1 + n % 2), volume, 0.9f + 0.2f * UlGeo.ulH(s.qi, s.qj, seed, 26 + s.l));
		}
	}

	/** What the windows remember of each other: when the last tears, thuds and plates were heard, and their last takes. */
	private static final class Heard {
		final List<Float> tears = new ArrayList<>(), thuds = new ArrayList<>(), sky = new ArrayList<>();
		int tearTake, thudTake, skyN;
	}

	private static boolean allApart(List<Float> heard, float t, float gap) {
		for (float o : heard) {
			if (!(Math.abs(t - o) >= gap)) {
				return false;
			}
		}
		return true;
	}

	/** (how far, when, its chunk or tile) */
	private record Cand(float d, float t, int i, int j) {}

	private static final java.util.Comparator<Cand> NEAREST = (a, b) -> {
		int c = Float.compare(a.d, b.d);
		if (c == 0) {
			c = Float.compare(a.t, b.t);
		}
		if (c == 0) {
			c = Integer.compare(a.i, b.i);
		}
		return c != 0 ? c : Integer.compare(a.j, b.j);
	};

	/**
	 * A second of the real chunks going (from `w`), for a player at `p`: a tear for each chunk near them and a thud for each further
	 * off, the nearest first while there is room, and the sky's plates over them.
	 */
	private static void window(List<Plan.Ev> ev, Heard h, float w, int seed, int ccx, int ccz, double[] p, List<UlGeo.Chunk> real) {
		float[] pl = place(ccx, ccz, p);
		float px = pl[0], pz = pl[1];
		List<Cand> cand = new ArrayList<>();
		for (UlGeo.Chunk c : real) {
			if (c.t() >= w && c.t() < w + 1.0f && Math.max(Math.abs(c.i()), Math.abs(c.j())) > 1) {
				cand.add(new Cand(UlMath.hypot((float) c.i() + 0.5f - px, (float) c.j() + 0.5f - pz), c.t(), c.i(), c.j()));
			}
		}
		cand.sort(NEAREST);
		// (when, how far, its chunk)
		List<Cand> tears = new ArrayList<>(), thuds = new ArrayList<>();
		for (Cand c : cand) {
			if (c.d <= REACH) {
				if (allApart(h.tears, c.t, GAP)) {
					h.tears.add(c.t);
					tears.add(c);
				}
			} else if (c.d <= THUD_REACH) {
				float at = c.t + late(c.d * 16.0f);
				if (allApart(h.thuds, at, THUD_GAP) && allApart(h.tears, at, THUD_CLEAR)) {
					h.thuds.add(at);
					thuds.add(new Cand(c.d, at, c.i, c.j));
				}
			}
		}
		tears.sort((a, b) -> Float.compare(a.t, b.t));
		for (Cand c : tears) {
			int take = 1 + Math.min((int) (UlGeo.ulH(c.i, c.j, seed, 21) * 5.0f), 4);
			if (take == h.tearTake) {
				take = take % 5 + 1;
			}
			h.tearTake = take;
			play(ev, c.t - LEAD, "tear" + take, TEAR_VOL * gain(FAR_DB * RustMath.maxMinF((c.d - FULL) / (REACH - FULL), 0.0f, 1.0f)), 0.9f + 0.2f * UlGeo.ulH(c.i, c.j, seed, 22));
		}
		thuds.sort((a, b) -> Float.compare(a.t, b.t));
		for (Cand c : thuds) {
			int take = 1 + Math.min((int) (UlGeo.ulH(c.i, c.j, seed, 27) * 3.0f), 2);
			if (take == h.thudTake) {
				take = take % 3 + 1;
			}
			h.thudTake = take;
			play(ev, c.t - LEAD, "thud" + take, THUD_VOL + (THUD_VOL_FAR - THUD_VOL) * RustMath.maxMinF((c.d - REACH) / (THUD_REACH - REACH), 0.0f, 1.0f), 0.9f + 0.2f * UlGeo.ulH(c.i, c.j, seed, 28));
		}
		// the sky's plates over the player, the nearest first, well apart
		List<Cand> sk = new ArrayList<>();
		for (Plate s : skyPlates(seed)) {
			if (s.t >= w && s.t < w + 1.0f) {
				sk.add(new Cand(UlMath.hypot((float) (2 * s.qi) + 1.0f - px, (float) (2 * s.qj) + 1.0f - pz), s.t, s.qi, s.qj));
			}
		}
		sk.sort(NEAREST);
		for (Cand c : sk) {
			if (c.d <= SKY_REACH && allApart(h.sky, c.t, SKY_GAP)) {
				h.sky.add(c.t);
				h.skyN++;
				play(ev, c.t - LEAD, "sky" + (1 + h.skyN % 3), SKY_VOL1 + (SKY_VOL0 - SKY_VOL1) * Math.min(c.d / SKY_REACH, 1.0f), 0.9f + 0.22f * UlGeo.ulH(c.i, c.j, seed, 25));
			}
		}
		h.tears.removeIf(o -> !(o > w - 2.0f));
		h.thuds.removeIf(o -> !(o > w - 2.0f));
		h.sky.removeIf(o -> !(o > w - 2.0f));
	}

	/**
	 * The eight round the last, one at a time, and the hold after them, for a player `d` blocks from the last chunk: near, the blows
	 * themselves; far off, their far takes, late.
	 */
	private static void eight(List<Plan.Ev> ev, int seed, float d, List<UlGeo.Chunk> real) {
		float[] nf = tiers(d);
		float near = nf[0], far = nf[1];
		int k = 0;
		for (UlGeo.Chunk c : real) {
			if (Math.max(Math.abs(c.i()), Math.abs(c.j())) != 1) {
				continue;
			}
			if (k >= 8) {
				break;
			}
			float t = c.t();
			if (k == 7) {
				play(ev, t - LEAD, "last", near, 1.0f);
				play(ev, t - LEAD, "last_sub", near, 1.0f);
				play(ev, t - LEAD + late(d), "last_far", far, 1.0f);
			} else {
				float pitch = RING_PITCH0 - RING_PITCH_STEP * (float) k + 0.02f * (UlGeo.ulH(c.i(), c.j(), seed, 23) - 0.5f);
				float v = gain(RING_DB0 + RING_DB_STEP * (float) k);
				play(ev, t - LEAD, "ring" + RING_TAKES[k], v * near, pitch);
				play(ev, t - LEAD + late(d), "ring_far", RING_FAR * v * far, pitch);
			}
			k++;
		}
		play(ev, UL_T1 - HOLD_LEAD, "hold", 1.0f, 1.0f);
	}

	/**
	 * Every sound of a strike: `real` its real chunks in the order they go, (`ccx`, `ccz`) the last chunk's index, `me` where the
	 * player stood as it fired, `live` where they are now (null, or answering null: where they stood). Sorted by time; most of it
	 * stages, each worked out as it comes due for wherever the player is then.
	 */
	static List<Plan.Ev> cues(int seed, int ccx, int ccz, double[] me, List<UlGeo.Chunk> real, Supplier<double[]> live) {
		Supplier<double[]> now = () -> {
			double[] p = live == null ? null : live.get();
			return p == null ? me : p;
		};
		List<Plan.Ev> ev = new ArrayList<>();
		float d = place(ccx, ccz, me)[2];
		// the scan (quieter a long way from the target), the world letting go (heard everywhere: all of it goes), the horizon
		play(ev, 0.0f, "scan", 1.0f - 0.3f * smooth((d - 300.0f) / 700.0f), 1.0f);
		play(ev, UL_SCAN - LEAD, "drop", 1.0f, 1.0f);
		play(ev, UL_SCAN - LEAD, "drop_sub", 1.0f, 1.0f);
		play(ev, HORIZON_AT, "horizon", 1.0f, 1.0f);
		ev.add(stage(UL_SCAN + 0.05f, e -> playSlabs(e, seed, ccx, ccz, now.get())));
		ev.add(stage(LAND_AT - 0.2f, e -> play(e, LAND_AT, "land", 1.0f - 0.15f * smooth((place(ccx, ccz, now.get())[2] - 200.0f) / 600.0f), 1.0f)));
		// the real chunks, a second a stage
		Heard heard = new Heard();
		float w = UL_T0 - 0.7f;
		while (w < UL_T1 - 2.8f + 0.01f) {
			float ww = w;
			ev.add(stage(w - 0.3f, e -> window(e, heard, ww, seed, ccx, ccz, now.get(), real)));
			w += 1.0f;
		}
		ev.add(stage(UL_T1 - 2.4f - 0.3f, e -> eight(e, seed, place(ccx, ccz, now.get())[2], real)));
		// the world back, and seated
		play(ev, UL_RELOAD - LEAD, "reload", 1.0f, 1.0f);
		play(ev, FINALE_AT - FINALE_LEAD, "finale", 1.0f, 1.0f);
		ev.add(stage(SEAT_AT - 0.5f, e -> {
			float dd = place(ccx, ccz, now.get())[2];
			float[] nf = tiers(dd);
			play(e, SEAT_AT - LEAD, "seat", nf[0], 1.0f);
			play(e, SEAT_AT - LEAD, "seat_sub", nf[0], 1.0f);
			play(e, SEAT_AT - LEAD + Math.min(late(dd), SEAT_LATE), "seat_far", nf[1], 1.0f);
			// (beside the aimed block the burst itself is the wall: less of its passing there)
			play(e, DONE_AT + passAfter(dd) - PASS_LEAD, "pass", 0.4f + 0.6f * smooth((dd - 8.0f) / 50.0f), 1.0f);
		}));
		play(ev, SEAT_AT - CHIME_LEAD, "chime", 1.0f, 1.0f);
		play(ev, DONE_AT - LEAD, "done", 1.0f, 1.0f);
		ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return ev;
	}
}
