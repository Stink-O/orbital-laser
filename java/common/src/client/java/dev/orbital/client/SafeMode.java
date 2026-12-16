package dev.orbital.client;

import dev.orbital.OrbitalMod;
import dev.orbital.safe.Marker;
import dev.orbital.safe.Room;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * The session marker and safe mode (java/docs/round-2026-12-04-audit/crash.md).
 *
 * <p>The game's process can die where Java sees nothing: inside the graphics driver (a compile, a program binary taken, a first
 * draw) or by the system ending it when its memory runs out. Such a death leaves no exception and no crash report, only perhaps
 * an `hs_err_pid*.log` in the game folder. So the mod keeps a small file, `.orbital/session`, saying what risky work is under way
 * (the builder compiling a program, a binary loaded, a pass drawn the first time, a strike), with the heap, the card's free
 * memory and the machine's, rewritten as each phase begins and ends, and marked as ended when the game closes normally. On the
 * next start, a session that ended inside a phase is said once (a WARN in the log and a note on the laser's plate, never in
 * chat), the old marker is kept beside it (`.orbital/session-ended-DATE.txt`, the newest five), and that laser is played safe
 * for the session: its cached program binaries are not loaded, it draws at QUALITY FAST where it has a half-size stage, it is
 * built in the game's own context (unless it was the shader builder that was compiling it: then it stays in the builder, which
 * keeps the compiler's memory out of the game), and its programs wait for the machine's memory however long that takes.
 *
 * <p>INTERFACE (fixed for the 2026-12-04 round; other packages and the lead call it): {@link #enter}, {@link #leave},
 * {@link #avoid}, {@link #note}. Every method is safe to call from any thread and never throws. `-Dorbital.safemode=off` keeps no
 * marker and plays nothing safe.
 */
public final class SafeMode {
	private SafeMode() {}

	static final boolean OFF = "off".equals(System.getProperty("orbital.safemode"));
	/** How long a program waits for memory before it goes ahead anyway (a pass not played safe: one played safe waits for good). */
	static final long WAIT_NS = Long.getLong("orbital.memguard.waitSeconds", 60L) * 1_000_000_000L;
	private static final int EVENTS = 8, KEEP_ENDED = 5;
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
	private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

	private record Open(Thread thread, String phase, String what, long since) {}

	private static final Object LOCK = new Object();
	private static volatile boolean started;
	private static FileChannel channel;
	private static Path dir;
	private static String startedAt = "";
	private static String ended;
	/** This session's passes played safe, and why (Marker's reasons). Read without the lock (never changed after the start but by `play`). */
	private static final Map<String, String> SAFE = new ConcurrentHashMap<>();
	private static final List<Open> OPEN = new ArrayList<>();
	private static final ThreadLocal<ArrayDeque<Open>> MINE = ThreadLocal.withInitial(ArrayDeque::new);
	private static final ArrayDeque<String> EVENT_LIST = new ArrayDeque<>();
	/** Passes whose programs wait for memory now, and since when (System.nanoTime); program names that have waited, and since when. */
	private static final Map<String, Long> WAITING = new ConcurrentHashMap<>();
	private static final Map<String, Long> WAITED = new ConcurrentHashMap<>();
	private static volatile String strikes = "";
	private static volatile long strikesNs;
	private static volatile boolean dirty;
	private static volatile int cardMiB = -1;

	// ---- the interface ----

	/**
	 * A risky phase begins on this thread: `phase` one of "builder" (a program with the shader builder), "load" (a program binary
	 * handed to the game's driver), "compile" (a program compiled or linked in the game's own context), "first draw" (a pass's
	 * pipeline drawn the first time); `what` the program's or the pass's name. Written to the marker before it returns. Pair
	 * every call with {@link #leave} in a finally on the same thread.
	 */
	public static void enter(String phase, String what) {
		if (OFF) {
			return;
		}
		try {
			start();
			Open o = new Open(Thread.currentThread(), String.valueOf(phase), String.valueOf(what), System.currentTimeMillis());
			MINE.get().push(o);
			synchronized (LOCK) {
				OPEN.add(o);
			}
			card();
			write();
		} catch (Throwable t) {
			// (the marker is only words: never in the way)
		}
	}

	/** The phase this thread entered last is over (written to the marker before it returns). */
	public static void leave() {
		if (OFF) {
			return;
		}
		try {
			Open o = MINE.get().poll();
			if (o == null) {
				return;
			}
			synchronized (LOCK) {
				OPEN.remove(o);
			}
			write();
		} catch (Throwable t) {
			// (as above)
		}
	}

	/**
	 * Whether pass `pass` (a pass's name, "worldeater", or any of its programs' names, "orbitallaser:pipeline/worldeater_half_post")
	 * is played safe this session: its cached program binaries are not loaded (dropped), it is built anew, and it draws at QUALITY
	 * FAST where it has a half-size stage.
	 */
	public static boolean avoid(String pass) {
		if (OFF) {
			return false;
		}
		start();
		return !SAFE.isEmpty() && SAFE.containsKey(Marker.passOf(pass));
	}

	/** The note for laser `laser`'s plate (its key, "worldeater"), or null: why it is played safe, or that it waits for memory. */
	public static String note(String laser) {
		if (OFF) {
			return null;
		}
		try {
			start();
			if (SAFE.isEmpty() && WAITING.isEmpty()) {
				return null;
			}
			dev.orbital.client.fx.Look look = dev.orbital.client.fx.Looks.byKey(laser);
			String pass = look == null ? null : look.passNow();
			if (pass == null) {
				return null;
			}
			if (WAITING.containsKey(pass)) {
				return Marker.WAITING_NOTE;
			}
			String why = SAFE.get(pass);
			return why == null ? null : Marker.noteFor(why);
		} catch (Throwable t) {
			return null;
		}
	}

	/**
	 * The wheel's red card for laser `laser` (its key) as it is picked (Ctx.danger, the warning card's crash-risk hook), or null:
	 * a laser played safe after the last session ended in it, or one whose programs wait for memory. It still loads (LOAD ANYWAY):
	 * the card says what the session does about it. Never skipped by DON'T ASK AGAIN.
	 */
	public static dev.orbital.uplink.Warn card(String laser) {
		String n = note(laser);
		if (n == null) {
			return null;
		}
		if (n.equals(Marker.WAITING_NOTE)) {
			return dev.orbital.uplink.Warn.danger(n, "ITS EFFECTS ARE BUILT ONCE THE MACHINE HAS THE MEMORY FOR THEM", null, true);
		}
		return dev.orbital.uplink.Warn.danger(n, "IT PLAYS SAFE THIS SESSION: ITS EFFECTS ARE BUILT AGAIN, AT QUALITY FAST WHERE IT HAS IT",
				"THE LAST SESSION CLOSED WITHOUT ENDING", true);
	}

	// ---- the port's own, beside the interface ----

	/** Whether program `name` is built in the game's own context this session rather than by the shader builder (GlBuilder). */
	static boolean inGame(String name) {
		if (OFF || SAFE.isEmpty()) {
			return false;
		}
		return Marker.inGame(SAFE.get(Marker.passOf(name)));
	}

	/**
	 * The builder's memory guard (GlBuilder, its own thread): the bytes claimed for compiling program `name` (shaders
	 * `sourceBytes` long) once the machine has room, to be handed back to {@link #done}; -1 while it must wait (asked again in a
	 * moment). A program that has waited WAIT_NS goes ahead anyway, unless its pass is played safe.
	 */
	static long claim(String name, long sourceBytes) {
		long need = Room.need(sourceBytes);
		if (OFF) {
			return 0L;
		}
		try {
			if (Room.claim(need)) {
				waited(name, need, true);
				return need;
			}
			if (waited(name, need, false)) {
				Room.force(need);
				return need;
			}
			return -1L;
		} catch (Throwable t) {
			return 0L;
		}
	}

	/** The builder is done with a program it claimed `claimed` bytes for. */
	static void done(long claimed) {
		if (claimed > 0L) {
			Room.release(claimed);
		}
	}

	/**
	 * The same guard for a program about to be compiled in the game's own context (GlPrograms, render thread; it claims nothing,
	 * as one is compiled there at a time): true when it may start now, false to ask again next tick.
	 */
	public static boolean room(String name, long sourceBytes) {
		if (OFF) {
			return true;
		}
		try {
			long need = Room.need(sourceBytes);
			if (Room.fitsNow(need)) {
				waited(name, need, true);
				return true;
			}
			return waited(name, need, false);
		} catch (Throwable t) {
			return true;
		}
	}

	/** Bookkeeping of a wait for memory: false while `name` should still wait; true once it fits (`fits`) or has waited its time. */
	private static boolean waited(String name, long need, boolean fits) {
		String pass = Marker.passOf(name);
		long now = System.nanoTime();
		if (fits) {
			Long since = WAITED.remove(name);
			WAITING.remove(pass);
			if (since != null) {
				OrbitalMod.LOGGER.info("orbital: shader {}: the machine has the memory now, after {} s", name, (now - since) / 1_000_000_000L);
				event("memory came for " + name);
			}
			return true;
		}
		Long since = WAITED.putIfAbsent(name, now);
		WAITING.put(pass, since == null ? now : since);
		Room.Mem m = Room.now();
		boolean safe = SAFE.containsKey(pass);
		if (since == null) {
			OrbitalMod.LOGGER.warn("orbital: shader {} waits for memory ({}; {} GiB wanted for its compile and {} GiB kept spare){}: close other programs to go on",
					name, m.say(), Room.gib(need), Room.gib(Room.RESERVE),
					safe ? "; played safe, it waits until there is" : ", or it goes ahead in " + WAIT_NS / 1_000_000_000L + " s");
			event("waits for memory: " + name + " (" + m.say() + ")");
			return false;
		}
		if (!safe && now - since >= WAIT_NS) {
			WAITED.remove(name);
			WAITING.remove(pass);
			OrbitalMod.LOGGER.warn("orbital: shader {} goes ahead after waiting {} s for memory ({})", name, (now - since) / 1_000_000_000L, m.say());
			event("went ahead short of memory: " + name + " (" + m.say() + ")");
			return true;
		}
		return false;
	}

	/** The strikes being drawn ("worldeater@12.3,nuke@4.0"; "" none), render thread, each frame: kept, written within a second. */
	static void strikes(String desc) {
		if (OFF) {
			return;
		}
		String d = desc == null ? "" : desc;
		if (!d.equals(strikes)) {
			start();
			boolean onOff = d.isEmpty() != strikes.isEmpty();
			strikes = d;
			dirty = true;
			if (onOff) {
				card();
				write(); // (a strike begun or ended: at once)
			}
		}
	}

	/** Whether the strike words are due for an update (at most twice a second: a clock in each changes every frame). */
	static boolean strikesDue() {
		long now = System.nanoTime();
		if (now - strikesNs < 500_000_000L) {
			return false;
		}
		strikesNs = now;
		return true;
	}

	/** Something worth keeping in the marker (the last few): a pass that failed, a builder that died. Written within a second. */
	static void event(String text) {
		if (OFF) {
			return;
		}
		try {
			start();
			synchronized (LOCK) {
				EVENT_LIST.addLast(STAMP.format(Instant.now()) + " " + text);
				while (EVENT_LIST.size() > EVENTS) {
					EVENT_LIST.removeFirst();
				}
			}
			dirty = true;
		} catch (Throwable ignored) {
			// (only words)
		}
	}

	/** The card's free memory, refreshed on the render thread (a driver query, at most once a second: LaserResidency). */
	private static void card() {
		try {
			if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
				cardMiB = LaserResidency.cardFreeMiB();
			}
		} catch (Throwable ignored) {
			// (not told)
		}
	}

	// ---- the marker ----

	/** Reads the last session's marker, says how it ended if it ended inside a phase, and starts this session's. Once. */
	private static void start() {
		if (started) {
			return;
		}
		synchronized (LOCK) {
			if (started) {
				return;
			}
			started = true;
			try {
				startedAt = STAMP.format(Instant.now());
				Path game = dev.orbital.platform.Services.PLATFORM.gameDir();
				// (`-Dorbital.safemode.dir=DIR`: the marker kept elsewhere, as a test whose game folder is wiped between runs needs)
				String own = System.getProperty("orbital.safemode.dir");
				dir = own != null && !own.isBlank() ? Path.of(own) : game.resolve(".orbital");
				Files.createDirectories(dir);
				Path file = dir.resolve("session");
				String old = Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
				Marker.Analysis a = Marker.read(old);
				if (a.diedInside()) {
					Path kept = dir.resolve("session-ended-" + FILE_STAMP.format(Instant.now()) + ".txt");
					Files.copy(file, kept, StandardCopyOption.REPLACE_EXISTING);
					tidyEnded();
					SAFE.putAll(a.avoid());
					say(a, game, kept);
				} else if (a.unclean() && !a.avoid().isEmpty()) {
					// (an end inside nothing risky, with passes still played safe from before: they stay so, said quietly)
					SAFE.putAll(a.avoid());
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the last session also ended without closing; still played safe: {}", a.avoid().keySet());
				}
				channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.READ);
				Thread hook = new Thread(SafeMode::closing, "Orbital session marker end");
				Runtime.getRuntime().addShutdownHook(hook);
				Thread writer = new Thread(SafeMode::writer, "Orbital session marker");
				writer.setDaemon(true);
				writer.start();
			} catch (Throwable t) {
				OrbitalMod.LOGGER.info("orbital: no session marker ({})", t.toString());
			}
		}
		write();
	}

	/** The one WARN line for a session that ended inside a phase, with what to send. */
	private static void say(Marker.Analysis a, Path game, Path kept) {
		List<String> doing = new ArrayList<>();
		for (Marker.Phase p : a.open()) {
			doing.add(Marker.say(p));
		}
		if (!a.strikes().isEmpty()) {
			doing.add("a strike (" + a.strikes() + ")");
		}
		Path hs = a.pid() > 0 ? game.resolve("hs_err_pid" + a.pid() + ".log") : null;
		boolean haveHs = hs != null && Files.isRegularFile(hs);
		List<String> safe = new ArrayList<>();
		for (Map.Entry<String, String> e : a.avoid().entrySet()) {
			safe.add(e.getKey() + (Marker.inGame(e.getValue()) ? " (built in the game)" : " (in the shader builder, waiting for memory)"));
		}
		OrbitalMod.LOGGER.warn("orbital: the last session ended without closing (the process died outside Java, or was ended from outside) during {}; "
				+ "then: heap {}, card {}, machine {}. Played safe this session (its saved shaders not used, QUALITY FAST): {}. "
				+ "Its marker is kept at {}{}; please send it, with .orbital/programs/builder-*.log",
				String.join(" and ", doing), a.heap().isEmpty() ? "?" : a.heap(), a.card().isEmpty() ? "?" : a.card(), a.memory().isEmpty() ? "?" : a.memory(),
				String.join(", ", safe), shown(game, kept), haveHs ? " and the JVM's crash log " + shown(game, hs) : "");
	}

	/** A path as the log shows it: from the game folder when it is in it. */
	private static String shown(Path game, Path p) {
		Path a = p.toAbsolutePath().normalize(), g = game.toAbsolutePath().normalize();
		return a.startsWith(g) ? g.relativize(a).toString() : a.toString();
	}

	/** The newest KEEP_ENDED of the kept markers stay. */
	private static void tidyEnded() {
		try (Stream<Path> all = Files.list(dir)) {
			List<Path> ended = new ArrayList<>(all.filter(p -> p.getFileName().toString().startsWith("session-ended-")).toList());
			ended.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
			for (int i = KEEP_ENDED; i < ended.size(); i++) {
				Files.deleteIfExists(ended.get(i));
			}
		} catch (IOException ignored) {
			// (tidied next time)
		}
	}

	/** The marker as it stands, written over the file (one write: a process that dies around it leaves this or the last one). */
	private static void write() {
		if (OFF) {
			return;
		}
		synchronized (LOCK) {
			if (channel == null) {
				return;
			}
			dirty = false;
			try {
				List<Marker.Phase> open = new ArrayList<>();
				for (Open o : OPEN) {
					open.add(new Marker.Phase(o.phase(), o.what(), o.since()));
				}
				Runtime r = Runtime.getRuntime();
				String heap = ((r.totalMemory() - r.freeMemory()) >> 20) + " of " + (r.maxMemory() >> 20) + " MiB used";
				String card = cardMiB >= 0 ? cardMiB + " MiB free" : "not told";
				Marker.State s = new Marker.State(ProcessHandle.current().pid(), version(), startedAt, STAMP.format(Instant.now()), open, strikes,
						heap, card, Room.now().say(), new LinkedHashMap<>(SAFE), new ArrayList<>(EVENT_LIST), ended);
				byte[] b = Marker.write(s).getBytes(StandardCharsets.UTF_8);
				channel.write(ByteBuffer.wrap(b), 0L);
				channel.truncate(b.length);
			} catch (Throwable t) {
				// (the marker is only words)
			}
		}
	}

	private static String version() {
		try {
			return OrbitalMod.MOD_ID + " on " + dev.orbital.platform.Services.PLATFORM.name() + ", " + System.getProperty("os.name") + ", Java " + Runtime.version();
		} catch (Throwable t) {
			return OrbitalMod.MOD_ID;
		}
	}

	/** Writes the marker within a second of a change that did not write it at once (a strike's clock, an event). */
	private static void writer() {
		while (true) {
			try {
				Thread.sleep(1000L);
			} catch (InterruptedException e) {
				return;
			}
			if (dirty) {
				write();
			}
		}
	}

	/** The game is closing normally (the JVM's shutdown, which a death in the driver or a kill from outside never reaches). */
	private static void closing() {
		synchronized (LOCK) {
			ended = STAMP.format(Instant.now());
		}
		write();
		synchronized (LOCK) {
			try {
				if (channel != null) {
					channel.close();
				}
			} catch (IOException ignored) {
				// (closing)
			}
		}
	}

	/** For `tools/mcctl.py`: the passes played safe and those waiting for memory. */
	static String describe() {
		synchronized (LOCK) {
			return "safe " + (SAFE.isEmpty() ? "-" : SAFE) + " waiting " + (WAITING.isEmpty() ? "-" : WAITING.keySet()) + " open " + OPEN.size();
		}
	}
}
