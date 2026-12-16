package dev.orbital.parity;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * Plays a plan's events in time order, as the Rust mod's tests do (a stage run when it is due, a land read or survey
 * answered at once from the synthetic land), and writes one line a thing that happens, in the format the Rust dump uses
 * (tools/parity/rust/parity.rs):
 * <pre>
 * cmd T text            sound T event vol pitch at|-[ far]     shake T strength seconds     spare T text
 * job T                 edit T runs landing= cleanup= clear= urgent= shed=    run T x z y0 y1 S|A block only|-
 * read T n= depth=b+a hash=     survey T n= depth=- hash=      words T index= n= hash=     table T n= hash=
 * </pre>
 * Times to 4 places; a `playsound` command is written as the sound it makes.
 */
final class ParityDump {
	private ParityDump() {}

	private record Node(float t, long seq, Plan.Ev ev) {}

	/** Rust's `{:.N}`: the exact decimal of the value, ties to even, a rounded-off negative zero kept as -0. */
	static String dec(double v, int digits) {
		String r = new java.math.BigDecimal(v).setScale(digits, java.math.RoundingMode.HALF_EVEN).toPlainString();
		if (Double.doubleToRawLongBits(v) < 0 && !r.startsWith("-")) {
			r = "-" + r;
		}
		return r;
	}

	static String ft(float t) {
		return new BigDecimal((double) t).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
	}

	static String fx(double v, int places) {
		return new BigDecimal(v).setScale(places, RoundingMode.HALF_EVEN).toPlainString();
	}

	/** FNV-1a (64 bits) over the words' bytes, little end first, as the Rust side hashes its u32s. */
	static String fnv(int[] words) {
		long h = 0xcbf29ce484222325L;
		for (int w : words) {
			for (int k = 0; k < 4; k++) {
				h = (h ^ ((w >>> (8 * k)) & 0xFF)) * 0x100000001b3L;
			}
		}
		return String.format(Locale.ROOT, "%016x", h);
	}

	/** A `fill` as `x z y0 y1 S|A block only|-` (S: from the surface), for the Java text (`Blocks.asFills`). */
	static String normFill(String f) {
		String[] t = f.split(" ");
		boolean surface = t[2].startsWith("~");
		String only = t.length > 9 ? t[9] : "-";
		return t[1] + " " + t[3] + " " + t[2].replace("~", "") + " " + t[5].replace("~", "") + " " + (surface ? "S" : "A") + " " + t[7] + " " + only;
	}

	/** A command as its line: `playsound` as the `sound` it stands for, `@shake` as `shake`. */
	static String cmdLine(String ts, String c) {
		String[] t = c.split(" ");
		if (t[0].equals("@shake")) {
			return "shake " + ts + " " + fx(Double.parseDouble(t[1]), 2) + " " + fx(Double.parseDouble(t[2]), 2);
		}
		if (!t[0].equals("playsound")) {
			return "cmd " + ts + " " + c;
		}
		java.util.function.Function<String, String> n = s -> fx(Double.parseDouble(s), 3);
		java.util.function.Function<String, String> p = s -> fx(Double.parseDouble(s), 2);
		if (t[4].equals("~")) {
			return "sound " + ts + " " + t[1] + " " + n.apply(t[7]) + " " + p.apply(t[8]) + " -";
		}
		String at = fx(Double.parseDouble(t[4]), 2) + "," + fx(Double.parseDouble(t[5]), 2) + "," + fx(Double.parseDouble(t[6]), 2);
		if (t[2].equals("block")) {
			return "sound " + ts + " " + t[1] + " " + n.apply(t[7]) + " " + p.apply(t[8]) + " " + at;
		}
		return "sound " + ts + " " + t[1] + " " + n.apply(t[9]) + " " + p.apply(t[8]) + " " + at + " far";
	}

	/**
	 * Where a dump stops, so a plan that keeps scheduling work under the instant answers can't grow without end (an unbounded
	 * Supervolcano dump took the machine down with it, on 2026-11-16): the strike's length plus `cutAfter`
	 * seconds (a Cleanup at 1e9 is "once it's over", so it runs), `maxPending` events waiting, `maxBytes` written or the
	 * wall-clock `deadlineMs`. The Rust side (rust/parity.rs) stops at the same strike time and queue size.
	 */
	record Limits(float length, float cutAfter, int maxPending, long maxBytes, long deadlineMs, java.util.Map<String, Integer> unlisted) {
		Limits(float length, float cutAfter, int maxPending, long maxBytes, long deadlineMs) {
			this(length, cutAfter, maxPending, maxBytes, deadlineMs, java.util.Map.of());
		}

		static Limits of(float length) {
			return new Limits(length, 120f, 3_000_000, Long.getLong("parity.maxBytes", 4L << 30),
					System.currentTimeMillis() + 1000L * Long.getLong("parity.maxSeconds", 900L));
		}

		/**
		 * The same limits, and the edits at these instants (`ft` of their time, such as "37.0100") leave their last n runs out of the dump
		 * as the Rust's dump does: the edit's own line still counts them, and the runs listed are the first ones.
		 */
		Limits unlisting(java.util.Map<String, Integer> unlisted) {
			return new Limits(length, cutAfter, maxPending, maxBytes, deadlineMs, unlisted);
		}
	}

	/** Plays `events`, answering reads and surveys from `land`; returns the dump's text (small dumps only: at most 256 MB). */
	static String play(List<Plan.Ev> events, ParityLand land, List<String> problems) {
		java.io.StringWriter w = new java.io.StringWriter();
		try {
			play(events, land, problems, w, new Limits(1e7f, 0f, 3_000_000, 256L << 20, System.currentTimeMillis() + 900_000L));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		return w.toString();
	}

	/**
	 * Plays `events` into `out` a line at a time (never held whole), counting each kind; returns the counts, with a `cut`
	 * entry when a limit stopped it (the reason printed; the Rust dump prints its own cut the same way).
	 */
	static TreeMap<String, Integer> play(List<Plan.Ev> events, ParityLand land, List<String> problems, java.io.Writer out, Limits lim)
			throws java.io.IOException {
		TreeMap<String, Integer> kinds = new TreeMap<>();
		long[] bytes = {0};
		StringBuilder s = new StringBuilder();
		Runnable flush = () -> {
			if (s.isEmpty()) {
				return;
			}
			for (int i = 0, j; i < s.length(); i = j + 1) {
				j = s.indexOf("\n", i);
				if (j < 0) {
					break;
				}
				int sp = s.indexOf(" ", i);
				kinds.merge(s.substring(i, sp < 0 || sp > j ? j : sp), 1, Integer::sum);
			}
			bytes[0] += s.length();
			try {
				out.write(s.toString());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			s.setLength(0);
		};
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(a.t, b.t);
			return c != 0 ? c : Long.compare(a.seq, b.seq);
		});
		long[] seq = {0};
		List<Plan.Ev> first = new ArrayList<>(events);
		first.sort((a, b) -> Float.compare(a.t(), b.t()));
		for (Plan.Ev e : first) {
			q.add(new Node(e.t(), seq[0]++, e));
		}
		long n = 0;
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			if ((e.t() > lim.length() + lim.cutAfter() && e.t() < 1.0e8f) || q.size() > lim.maxPending() || bytes[0] > lim.maxBytes()
					|| ((++n & 1023) == 0 && System.currentTimeMillis() > lim.deadlineMs())) {
				String why = String.format(Locale.ROOT, "cut at %.2f s (%d events waiting, %d MB written): a limit stopped the dump", e.t(), q.size(), bytes[0] >> 20);
				System.out.println(why);
				kinds.merge("cut", 1, Integer::sum);
				break;
			}
			if (s.length() > (1 << 20)) {
				flush.run();
			}
			String ts = ft(e.t());
			if (e.job() != null) {
				s.append("job ").append(ts).append('\n');
				List<Plan.Ev> more = new ArrayList<>(e.job().get());
				more.sort((a, b) -> Float.compare(a.t(), b.t()));
				for (Plan.Ev m : more) {
					q.add(new Node(m.t(), seq[0]++, m));
				}
			} else if (e.cmd() != null) {
				s.append(cmdLine(ts, e.cmd())).append('\n');
			} else {
				switch (e.act()) {
					case Plan.Edit ed -> {
						Blocks b = ed.blocks();
						List<String> fills = b.asFills();
						s.append("edit ").append(ts).append(' ').append(fills.size())
								.append(" landing=").append(Float.isNaN(b.landing) ? "-" : ft(b.landing))
								.append(" cleanup=").append(b.cleanup ? 1 : 0).append(" clear=").append(b.clearOfPlayer ? 1 : 0)
								.append(" urgent=").append(b.urgent ? 1 : 0).append(" shed=").append(b.shed ? 1 : 0).append('\n');
						int listed = fills.size() - Math.min(lim.unlisted().getOrDefault(ts, 0), fills.size());
						for (int i = 0; i < listed; i++) {
							String line = normFill(fills.get(i));
							Blocks.Run r = b.runs.get(i);
							String direct = r.x() + " " + r.z() + " " + r.y() + " " + (r.y() + r.height() - 1) + " " + (r.surface() ? "S" : "A") + " "
									+ b.palette.get(r.block()) + " " + (r.only() < 0 ? "-" : b.filters.get(r.only()));
							if (!line.equals(direct)) {
								problems.add("asFills text differs from the run at " + ts + ": " + fills.get(i) + " vs " + direct);
							}
							s.append("run ").append(ts).append(' ').append(line).append('\n');
						}
						// (a piece waiting for its edit to go in (the Sky Breaks' panes) sees it in at once)
						if (b.made != null) {
							b.made.run();
						}
					}
					case Plan.Hand h -> s.append("hand ").append(ts).append('\n');
					case Plan.Shove sh -> s.append("shove ").append(ts).append(' ').append(ft((float) sh.fx())).append(' ').append(ft((float) sh.fy()))
							.append(' ').append(ft((float) sh.fz())).append(' ').append(ft(sh.out())).append(' ').append(ft(sh.up()))
							.append(' ').append(ft(sh.reach())).append('\n');
					case Plan.Read r -> {
						s.append("read ").append(ts).append(" n=").append(r.xz().length / 2).append(" depth=").append(r.below()).append('+').append(r.above())
								.append(" hash=").append(fnv(r.xz())).append('\n');
						Columns.testAnswer(r.tag(), land.answer(r.xz(), r.below(), r.above()));
					}
					case Plan.Survey sv -> {
						s.append("survey ").append(ts).append(" n=").append(sv.xz().length / 2).append(" depth=- hash=").append(fnv(sv.xz())).append('\n');
						int[] h = new int[sv.xz().length / 2];
						for (int i = 0; i < h.length; i++) {
							h[i] = land.ground(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
						}
						Columns.testGround(sv.tag(), h);
						if (land.water) {
							int[] w = new int[h.length];
							for (int i = 0; i < w.length; i++) {
								w[i] = h[i] == Integer.MIN_VALUE ? 0 : land.water(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
							}
							Columns.testWater(sv.tag(), w);
						}
					}
					case Plan.Words w -> {
						s.append("words ").append(ts).append(" index=").append(w.index()).append(" n=").append(w.words().length)
								.append(" hash=").append(fnv(w.words())).append('\n');
						wordsFile("java", ts, w.index(), w.words());
					}
					case Plan.Table tb -> s.append("table ").append(ts).append(" n=").append(tb.words().length).append(" hash=").append(fnv(tb.words())).append('\n');
					case Plan.Spare sp -> s.append("spare ").append(ts).append(' ').append(sp.cmd()).append('\n');
					case Plan.SoundFrom f -> s.append("soundfrom ").append(ts).append(' ').append(f.event()).append(' ')
							.append(dec(f.from()[0], 2)).append(',').append(dec(f.from()[1], 2)).append(',').append(dec(f.from()[2], 2)).append(' ')
							.append(dec(f.to()[0], 2)).append(',').append(dec(f.to()[1], 2)).append(',').append(dec(f.to()[2], 2)).append(' ')
							.append(dec(f.volume(), 3)).append(' ').append(dec(f.pitch(), 2)).append(' ')
							.append(dec(f.band()[0], 1)).append(',').append(dec(f.band()[1], 1)).append(',').append(dec(f.band()[2], 1)).append(',')
							.append(dec(f.band()[3], 1)).append('\n');
				}
			}
		}
		flush.run();
		out.flush();
		return kinds;
	}

	/**
	 * With PARITY_WORDS=DIR in the environment, every Words of `PARITY_WORDS_MIN` words or more (default 256) is also written out a
	 * word a line (hex), `DIR/SIDE-words-INDEX-T.txt` (the last scenario played wins), as rust/parity.rs does: two hashes that differ
	 * say nothing of where, and a `diff` of the two files does.
	 */
	static void wordsFile(String side, String ts, int index, int[] words) {
		String dir = System.getenv("PARITY_WORDS");
		String min = System.getenv("PARITY_WORDS_MIN");
		if (dir == null || words.length < (min == null ? 256 : Integer.parseInt(min))) {
			return;
		}
		StringBuilder b = new StringBuilder();
		for (int w : words) {
			b.append(String.format(Locale.ROOT, "%08x\n", w));
		}
		try {
			java.nio.file.Files.writeString(java.nio.file.Path.of(dir, side + "-words-" + index + "-" + ts + ".txt"), b);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	static TreeMap<String, Integer> kinds(String dump) {
		TreeMap<String, Integer> m = new TreeMap<>();
		for (String l : dump.split("\n")) {
			m.merge(l.substring(0, l.indexOf(' ')), 1, Integer::sum);
		}
		return m;
	}
}
