package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.hurricane.HuCarry;
import dev.orbital.tsunami.TsGeo;
import dev.orbital.tsunami.TsSurge;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * How a carry feels, played three ways over the same plan (the Hurricane's carry.rs and the Tsunami's surge.rs), the client's and
 * the server's ticks not in step, as in the game:
 * <ul>
 * <li>HORIZON: the fork's `world.carry-player`, the plan worked out in the client's own tick from where the player is that tick;</li>
 * <li>OLD: the port before 2026-12-03: the plan on the server from where the server last saw them, the moves made at the end of
 * the client's tick as they came (those that came together added into one, a tick with none still);</li>
 * <li>NEW: `CarryLink` (the plan on the server from where the moves sent will leave them, the client's answers) and `CarryFollow`
 * (made one a tick in order, a guess for one late).</li>
 * </ul>
 * Each over the client's ticks while carried: the jolt (the change of the tick's move from the last: what the eye sees as a
 * shudder; the plan's own is HORIZON's), the ticks held still, and how far the path runs from HORIZON's (its shape: the time it
 * is drawn at may lag a tick or two). Written to build/carryfeel/ (a table, and each run's per-tick positions).
 */
class CarryFeelTest {
	/** A plan: the move for this tick (null: none), from the strike's clock and the feet. */
	interface Carrier {
		double[] tick(double t, double[] feet);
	}

	record Scenario(String name, double frameMs, double phaseMs, double latencyMs, double jitterMs, double tickMs, int hitchEvery, double hitchMs) {}

	static final List<Scenario> SCENARIOS = List.of(
			new Scenario("single player, 144 fps", 1000.0 / 144.0, 21.0, 0.0, 0.0, 9.0, 0, 0.0),
			new Scenario("single player, ticks nearly in step", 1000.0 / 60.0, 47.0, 0.0, 0.0, 2.0, 0, 0.0),
			new Scenario("single player, long server ticks", 1000.0 / 144.0, 21.0, 0.0, 0.0, 9.0, 40, 160.0),
			new Scenario("server, 40 ms away", 1000.0 / 144.0, 13.0, 40.0, 12.0, 9.0, 0, 0.0));

	static final double[] MID = {0.5, 65.0, 0.5};

	static Supplier<Carrier> hurricane() {
		return () -> {
			HuCarry c = new HuCarry(MID.clone());
			return (t, f) -> {
				HuCarry.Tick o = c.tick(t, f, true, false, true);
				return o.carry == null ? null : new double[] {o.carry[0], o.carry[1], o.carry[2]};
			};
		};
	}

	static Supplier<Carrier> tsunami() {
		return () -> {
			TsSurge s = new TsSurge(new TsGeo(0, 64, 0, new double[] {0.5, 65.0, 0.5}, new double[] {0.5, 65.0, 400.0}, 37.0f));
			return (t, f) -> {
				if (s.over(t)) {
					return null;
				}
				TsSurge.Tick o = s.tick(t, f, 180.0, true, false, true);
				return o.carry == null ? null : new double[] {o.carry[0], o.carry[1], o.carry[2]};
			};
		};
	}

	/** The player's positions after each client tick while carried. */
	record Run(List<double[]> ticks, int stalls) {}

	static double[] ground(double[] p) {
		p[1] = Math.max(p[1], 65.0);
		return p;
	}

	static Run horizon(Carrier c, double[] start, double seconds) {
		double[] pos = start.clone();
		List<double[]> out = new ArrayList<>();
		boolean begun = false;
		for (int k = 1; k * 0.05 <= seconds; k++) {
			double[] m = c.tick(k * 0.05, pos);
			if (m != null) {
				begun = true;
				for (int i = 0; i < 3; i++) {
					pos[i] += m[i];
				}
				ground(pos);
				out.add(pos.clone());
			} else if (begun) {
				break;
			}
		}
		return new Run(out, 0);
	}

	/** A packet on its way: when it arrives and what it is. */
	record Pkt(double at, Object what) {}

	record Move(int seq, double[] v, byte mode) {}

	record Ack(int seq, double[] pos) {}

	record Pos(double[] pos) {}

	/** OLD or NEW, over a scenario. */
	static Run java(Carrier c, double[] start, double seconds, Scenario sc, boolean neu) {
		Random rnd = new Random(7);
		ArrayDeque<Pkt> toClient = new ArrayDeque<>(), toServer = new ArrayDeque<>();
		double lastToClient = 0.0, lastToServer = 0.0;
		// client
		double[] pos = start.clone();
		double[] pending = null;
		int carried = 0;
		CarryFollow follow = new CarryFollow();
		// server
		double[] seen = start.clone();
		CarryLink.Book book = new CarryLink.Book();
		boolean serverCarrying = false;
		List<double[]> out = new ArrayList<>();
		int stalls = 0;
		boolean begun = false, ended = false;
		double fNext = 0.0, sNext = sc.phaseMs();
		int k = 0, m = 0;
		double end = seconds * 1000.0;
		while (Math.min(fNext, sNext) < end && !ended) {
			if (fNext <= sNext) {
				double now = fNext;
				while (!toClient.isEmpty() && toClient.peekFirst().at() <= now) {
					Move mv = (Move) toClient.pollFirst().what();
					if (neu) {
						follow.receive(new CarryFollow.Entry(mv.seq(), mv.v()[0], mv.v()[1], mv.v()[2], 0.0, mv.mode()));
					} else if (mv.mode() == CarryFollow.MOVE) {
						pending = pending == null ? mv.v().clone() : new double[] {pending[0] + mv.v()[0], pending[1] + mv.v()[1], pending[2] + mv.v()[2]};
						carried = 4;
					}
				}
				int n = 0;
				while ((k + 1) * 50.0 <= now && n < 10) {
					k++;
					n++;
					boolean moved = false;
					if (neu) {
						// (the travel: the move made, then the answer and the tick's position sent)
						CarryFollow.Step s = follow.tick();
						if (s.held) {
							pos[0] += s.x;
							pos[1] += s.y;
							pos[2] += s.z;
							ground(pos);
							moved = true;
							double[] g = follow.guessed();
							lastToServer = Math.max(lastToServer, now + sc.latencyMs() + rnd.nextDouble() * sc.jitterMs());
							toServer.add(new Pkt(lastToServer, new Ack(follow.ackSeq(), new double[] {pos[0] - g[0], pos[1] - g[1], pos[2] - g[2]})));
						}
						toServer.add(new Pkt(lastToServer = Math.max(lastToServer, now + sc.latencyMs() + rnd.nextDouble() * sc.jitterMs()), new Pos(pos.clone())));
					} else {
						// (the tick's position sent first, the move made at the tick's end)
						toServer.add(new Pkt(lastToServer = Math.max(lastToServer, now + sc.latencyMs() + rnd.nextDouble() * sc.jitterMs()), new Pos(pos.clone())));
						if (carried > 0) {
							moved = true;
							if (pending != null) {
								for (int i = 0; i < 3; i++) {
									pos[i] += pending[i];
								}
								ground(pos);
								pending = null;
							}
							carried--;
						}
					}
					if (begun && !serverCarrying && toClient.isEmpty() && !(neu ? follow.carrying() : carried > 0)) {
						ended = true;
						break;
					}
					if (moved || begun) {
						// (a tick not moved while the server still carries: held still, or let go and left hanging)
						if (begun && !out.isEmpty()) {
							double[] p = out.get(out.size() - 1);
							if (Math.abs(p[0] - pos[0]) + Math.abs(p[1] - pos[1]) + Math.abs(p[2] - pos[2]) < 1e-9) {
								stalls++;
							}
						}
						begun = true;
						out.add(pos.clone());
					}
				}
				fNext += sc.frameMs();
			} else {
				double now = sNext;
				while (!toServer.isEmpty() && toServer.peekFirst().at() <= now) {
					Object w = toServer.pollFirst().what();
					if (w instanceof Pos p) {
						seen = p.pos();
					} else if (w instanceof Ack a && serverCarrying) {
						book.ack(a.seq(), a.pos());
					}
				}
				m++;
				boolean hitch = sc.hitchEvery() > 0 && m % sc.hitchEvery() == 0;
				double done = now + sc.tickMs() + (hitch ? sc.hitchMs() : 0.0);
				double[] feet = neu && serverCarrying ? book.feet(seen) : seen.clone();
				double[] mv = c.tick(m * 0.05, feet);
				if (mv != null) {
					int seq = neu ? book.send(mv[0], mv[1], mv[2]) : 0;
					serverCarrying = true;
					lastToClient = Math.max(lastToClient, done + sc.latencyMs() + rnd.nextDouble() * sc.jitterMs());
					toClient.add(new Pkt(lastToClient, new Move(seq, mv, CarryFollow.MOVE)));
				} else if (serverCarrying) {
					int seq = book.end();
					serverCarrying = false;
					lastToClient = Math.max(lastToClient, done + sc.latencyMs());
					toClient.add(new Pkt(lastToClient, new Move(seq, new double[3], CarryFollow.END_FLY)));
				}
				// (the next tick on its time, or at once while behind)
				sNext = Math.max(m * 50.0 + sc.phaseMs(), done);
			}
		}
		return new Run(out, stalls);
	}

	/** Jolt (blocks a tick, a tick): the change of each tick's move from the last. */
	static double[] jolts(List<double[]> p) {
		if (p.size() < 3) {
			return new double[0];
		}
		double[] j = new double[p.size() - 2];
		for (int i = 2; i < p.size(); i++) {
			double s = 0.0;
			for (int a = 0; a < 3; a++) {
				double d1 = p.get(i)[a] - p.get(i - 1)[a], d0 = p.get(i - 1)[a] - p.get(i - 2)[a];
				s += (d1 - d0) * (d1 - d0);
			}
			j[i - 2] = Math.sqrt(s);
		}
		return j;
	}

	static double rms(double[] v) {
		double s = 0.0;
		for (double x : v) {
			s += x * x;
		}
		return v.length == 0 ? 0.0 : Math.sqrt(s / v.length);
	}

	static double pct(double[] v, double q) {
		if (v.length == 0) {
			return 0.0;
		}
		double[] s = v.clone();
		java.util.Arrays.sort(s);
		return s[Math.min(s.length - 1, (int) Math.floor(q * (s.length - 1)))];
	}

	/** How far each position is from the nearest point of the reference path (its segments), the mean and the most. */
	static double[] offPath(List<double[]> p, List<double[]> ref) {
		double sum = 0.0, max = 0.0;
		int lo = 0;
		for (double[] q : p) {
			double best = 1e18;
			int bestI = lo;
			for (int i = Math.max(0, lo - 40); i < Math.min(ref.size() - 1, lo + 400); i++) {
				double[] a = ref.get(i), b = ref.get(i + 1);
				double[] ab = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
				double l2 = ab[0] * ab[0] + ab[1] * ab[1] + ab[2] * ab[2];
				double t = l2 < 1e-12 ? 0.0 : Math.max(0.0, Math.min(1.0, ((q[0] - a[0]) * ab[0] + (q[1] - a[1]) * ab[1] + (q[2] - a[2]) * ab[2]) / l2));
				double dx = a[0] + ab[0] * t - q[0], dy = a[1] + ab[1] * t - q[1], dz = a[2] + ab[2] * t - q[2];
				double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (d < best) {
					best = d;
					bestI = i;
				}
			}
			lo = bestI;
			sum += best;
			max = Math.max(max, best);
		}
		return new double[] {p.isEmpty() ? 0.0 : sum / p.size(), max};
	}

	static void csv(Path dir, String name, List<double[]> p) throws IOException {
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(dir.resolve(name)))) {
			w.println("tick,x,y,z");
			for (int i = 0; i < p.size(); i++) {
				w.println(String.format(Locale.ROOT, "%d,%.4f,%.4f,%.4f", i, p.get(i)[0], p.get(i)[1], p.get(i)[2]));
			}
		}
	}

	@Test
	void theCarryFollowsItsPathAsSmoothlyAsHorizons() throws IOException {
		Path dir = Path.of("build", "carryfeel");
		Files.createDirectories(dir);
		StringBuilder table = new StringBuilder(
				"| carry | scenario | model | ticks carried | jolt rms | jolt p99 | jolt max | ticks held still | off Horizon's path mean / max |\n|---|---|---|---|---|---|---|---|---|\n");
		record Case(String name, Supplier<Carrier> plan, double[] start, double seconds) {}
		List<Case> cases = List.of(new Case("hurricane", hurricane(), new double[] {0.5, 65.0, 100.5}, 50.0),
				new Case("tsunami", tsunami(), new double[] {0.5, 65.0, 400.0}, 42.0));
		for (Case cs : cases) {
			Run h = horizon(cs.plan().get(), cs.start(), cs.seconds());
			double[] hj = jolts(h.ticks());
			csv(dir, cs.name() + "-horizon.csv", h.ticks());
			table.append(String.format(Locale.ROOT, "| %s | any | HORIZON | %d | %.3f | %.3f | %.3f | 0 | 0 / 0 |\n", cs.name(), h.ticks().size(), rms(hj), pct(hj, 0.99),
					pct(hj, 1.0)));
			for (Scenario sc : SCENARIOS) {
				for (boolean neu : new boolean[] {false, true}) {
					Run r = java(cs.plan().get(), cs.start(), cs.seconds() + 2.0, sc, neu);
					double[] j = jolts(r.ticks());
					double[] off = offPath(r.ticks(), h.ticks());
					String model = neu ? "NEW" : "OLD";
					csv(dir, cs.name() + "-" + model.toLowerCase(Locale.ROOT) + "-" + SCENARIOS.indexOf(sc) + ".csv", r.ticks());
					table.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %.3f | %.3f | %.3f | %d | %.2f / %.2f |\n", cs.name(), sc.name(), model, r.ticks().size(),
							rms(j), pct(j, 0.99), pct(j, 1.0), r.stalls(), off[0], off[1]));
					if (neu) {
						// (the new carry: within a little of Horizon's own shudder, and on its path)
						assertTrue(rms(j) < rms(hj) * 1.6 + 0.02, cs.name() + " " + sc.name() + ": jolt rms " + rms(j) + " against Horizon's " + rms(hj));
						assertTrue(off[0] < 0.35, cs.name() + " " + sc.name() + ": " + off[0] + " off Horizon's path");
					}
				}
			}
		}
		Files.writeString(dir.resolve("table.md"), table.toString());
		System.out.println(table);
	}

	static CarryFollow.Entry mv(int seq, double x) {
		return new CarryFollow.Entry(seq, x, 0.0, 0.0, 0.0, CarryFollow.MOVE);
	}

	@Test
	void aLateMoveIsGuessedAndOnlyItsDifferenceMadeWhenItComes() {
		CarryFollow f = new CarryFollow();
		f.receive(mv(10, 1.0));
		CarryFollow.Step s = f.tick();
		assertTrue(s.held && s.x == 1.0 && !s.guess && f.ackSeq() == 10);
		// (none came: the last again, a guess; the answer leaves it out)
		s = f.tick();
		assertTrue(s.held && s.guess && s.x == 1.0 && f.ackSeq() == 10 && f.guessed()[0] == 1.0);
		// (it comes: only the difference, with the next move)
		f.receive(mv(11, 1.5));
		f.receive(mv(12, 2.0));
		s = f.tick();
		assertTrue(s.held && !s.guess && Math.abs(s.x - 2.5) < 1e-12 && f.ackSeq() == 12 && f.guessed()[0] == 0.0, "made " + s.x);
		// (three guesses at most, then held still)
		for (int i = 0; i < 3; i++) {
			assertTrue(f.tick().guess);
		}
		s = f.tick();
		assertTrue(s.held && !s.guess && s.x == 0.0);
		// (an end inside the guesses: let go from where they took them)
		f.receive(new CarryFollow.Entry(13, 0.0, 0.0, 0.0, 0.0, CarryFollow.END_FLY));
		s = f.tick();
		assertTrue(s.end != null && !f.carrying());
	}

	@Test
	void movesWaitingAreMadeOneATickAndTwoOnlyWhenBehindAndModest() {
		CarryFollow f = new CarryFollow();
		f.receive(mv(0, 1.0));
		f.receive(mv(1, 1.0));
		assertTrue(f.tick().x == 1.0);
		assertTrue(f.tick().x == 1.0);
		for (int i = 2; i < 7; i++) {
			f.receive(mv(i, i < 4 ? 1.0 : 3.0));
		}
		// (five waiting: two together while they stay under 4 an axis, else one)
		assertTrue(f.tick().x == 2.0);
		assertTrue(f.tick().x == 3.0);
		assertTrue(f.tick().x == 3.0);
		f.receive(new CarryFollow.Entry(7, 0.5, 0.5, 0.0, 0.0, CarryFollow.END));
		// (the end after the move before it)
		assertTrue(f.tick().x == 3.0);
		CarryFollow.Step s = f.tick();
		assertTrue(s.end != null && s.end.mode() == CarryFollow.END && s.end.y() == 0.5);
	}

	@Test
	void brokenFreeDropsTheMovesUntilTheServerStopsAsking() {
		CarryFollow f = new CarryFollow();
		f.receive(mv(0, 1.0));
		f.tick();
		f.breakFree();
		assertTrue(!f.carrying() && f.free());
		assertTrue(!f.receive(mv(1, 1.0)));
		f.tickFree();
		assertTrue(f.free());
		for (int i = 0; i < 4; i++) {
			f.tickFree();
		}
		// (no move for a few ticks: the next carry picks them up afresh)
		assertTrue(!f.free() && f.receive(mv(9, 1.0)) && f.carrying());
	}

	@Test
	void theServerWorksTheMoveOutFromTheAnswerAndTheMovesSentSince() {
		CarryLink.Book b = new CarryLink.Book();
		double[] server = {0.0, 64.0, 0.0};
		int a = b.send(1.0, 0.0, 0.0);
		b.send(1.0, 0.0, 0.0);
		// (no answer yet: the server's copy and every move sent)
		assertTrue(b.feet(server)[0] == 2.0);
		b.ack(a, new double[] {1.0, 64.0, 0.0});
		assertTrue(b.feet(server)[0] == 2.0 && b.waiting() == 1);
		// (an answer past belief: the server's copy instead)
		b.ack(a + 1, new double[] {500.0, 64.0, 0.0});
		assertTrue(b.feet(server)[0] == 0.0);
		// (teleported: the answers before it no longer count)
		b.resync();
		b.ack(a + 1, new double[] {3.0, 64.0, 0.0});
		assertTrue(b.feet(server)[0] == 0.0);
	}
}
