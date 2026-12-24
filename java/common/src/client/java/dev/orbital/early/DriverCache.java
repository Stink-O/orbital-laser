package dev.orbital.early;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.linux.DynamicLinkLoader;
import org.slf4j.LoggerFactory;

/**
 * NVIDIA on Linux: where the driver keeps the programs it has finished, so that what the primer finishes is there at the next start.
 *
 * <p>The driver finishes a program taken from a binary at its first draw (seconds for a big pass) and keeps the result in its disk
 * cache: a folder read once a process, with one file for each process running at a time. The primer runs beside the game, so its
 * work went to a second file no game reads. Here each has a folder of its own under {@code .orbital/driver}: {@code now}, the
 * game's, and {@code next}, the primer's, copied from {@code now} as the session's first primer starts. It becomes {@code now} at the
 * next start if anything was primed in it. Only whole folders the driver wrote are copied and renamed.
 *
 * <p>The copy is taken from the running game (the driver writes each program to its files as it finishes it, and the primer only
 * starts when the game has been idle a while), so it holds the ordinary game's shaders and a shader pack's too. Only what the game
 * finishes after that is lost when {@code next} is taken over: the two could only be merged by writing the driver's own file format,
 * which is not ours and changes between drivers.
 *
 * <p>Loaded before the game: only the JDK, LWJGL's core and slf4j here (the package's comment says why it has its own). What
 * {@link #open} decided is kept in a system property, not a field, as a loader may load this class once for its early hook and
 * again for the game.
 */
public final class DriverCache {
	private DriverCache() {}

	private static final String PATH = "__GL_SHADER_DISK_CACHE_PATH", APP = "__GL_SHADER_DISK_CACHE_APP_NAME";
	/** The driver's own tidying off in these folders: it would drop programs the list still names. {@link Folders#MAX_BYTES} bounds them instead. */
	private static final String KEEP = "__GL_SHADER_DISK_CACHE_SKIP_CLEANUP";
	private static final String APP_NAME = "orbitallaser";
	/** The folder holding `now` and `next`, set while active. */
	private static final String ROOT = "orbital.drivercache.root";
	/** What is primed, for the next start: read once. */
	private static Set<String> primed;
	/** `next` has been made this session. */
	private static boolean copied;

	/** Before the game makes any OpenGL context, once (each loader's earliest hook): takes over what was primed, and points the driver at it. Never throws. */
	public static void open(Path gameDir) {
		FileChannel lock = null;
		try {
			if (System.getProperty(ROOT) != null || !System.getProperty("os.name", "").equals("Linux")) {
				return;
			}
			Path nvidia = Path.of("/proc/driver/nvidia/version");
			if (!Files.isReadable(nvidia)) {
				return;
			}
			// (reading the environment here also fixes Java's copy of it before ours goes in: a process whose ProcessBuilder.environment()
			// was asked for gets the player's own, any other gets ours, `now`)
			Path root = root(gameDir, System.getenv(), System.getProperty("orbital.drivercache"));
			if (root == null) {
				return;
			}
			String version = Files.readAllLines(nvidia).getFirst().trim();
			Files.createDirectories(root);
			root = root.toRealPath();
			lock = lock(root.resolve("lock"));
			if (lock == null) {
				say("another game uses " + root + ": this one leaves the driver's cache as it is");
				return;
			}
			Folders folders = new Folders(root, version);
			folders.start();
			setenv(KEEP, "1");
			setenv(PATH, folders.now.toString());
			setenv(APP, APP_NAME);
			// (the hook also holds the lock's channel for the life of the process)
			FileChannel held = lock;
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				if (held.isOpen()) {
					folders.started();
				}
			}, "Orbital driver cache"));
			System.setProperty(ROOT, root.toString());
		} catch (Throwable t) {
			say("the driver's cache is left as it is (" + t + ")");
			if (lock != null) {
				try {
					lock.close();
				} catch (IOException ignored) {
					// (let go when the process ends)
				}
			}
		}
	}

	/** Whether the driver keeps its finished programs where the primer can add to them for the next start. */
	public static boolean active() {
		return System.getProperty(ROOT) != null;
	}

	/**
	 * The environment the primer's process is started with (ProcessBuilder.environment().putAll); empty when not active. The first time
	 * in a session it makes the primer's folder, a copy of the game's: called off the render thread, while the game is idle.
	 */
	public static synchronized Map<String, String> primerEnv() throws IOException {
		String root = System.getProperty(ROOT);
		if (root != null && !copied) {
			Folders.copyForPrimer(Path.of(root));
			copied = true;
		}
		return root == null ? Map.of() : Map.of(PATH, Path.of(root, "next").toString(), APP, APP_NAME, KEEP, "1");
	}

	/** Whether program `key` (GlPrograms.key) is finished in what the next start will read. */
	public static synchronized boolean primed(String key) {
		return active() && list().contains(key);
	}

	/** The primer has drawn program `key` and ended normally: the next start may use its cache. */
	public static synchronized void markPrimed(String key) {
		if (!active() || list().contains(key)) {
			return;
		}
		try {
			Folders.add(Path.of(System.getProperty(ROOT), "next"), key);
			list().add(key);
		} catch (IOException e) {
			say("could not note a primed program (" + e + "): it is primed again");
		}
	}

	private static Set<String> list() {
		if (primed == null) {
			Path root = Path.of(System.getProperty(ROOT));
			// (asked for by BakeAhead: the game has started and drawn with this cache)
			Folders.started(root.resolve("now"));
			primed = Folders.primed(root.resolve("now"));
		}
		return primed;
	}

	/** The folder for `now` and `next`, or null where the driver's cache is to be left alone: turned off, or set up by the player. */
	static Path root(Path gameDir, Map<String, String> env, String property) {
		if ("off".equals(property) || env.containsKey(APP) || "0".equals(env.get("__GL_SHADER_DISK_CACHE"))) {
			return null;
		}
		String path = env.get(PATH);
		// (a cache folder already chosen, as the test harness does: inside it)
		return (path != null && !path.isEmpty() ? Path.of(path, "orbital-driver") : gameDir.resolve(".orbital").resolve("driver")).toAbsolutePath();
	}

	/** A lock on `file`, let go when its channel closes or the process ends however it ends; null when another has it. */
	static FileChannel lock(Path file) throws IOException {
		FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
		try {
			FileLock lock = channel.tryLock();
			if (lock != null) {
				return channel;
			}
		} catch (java.nio.channels.OverlappingFileLockException e) {
			// (this very process has it)
		} catch (IOException e) {
			channel.close();
			throw e;
		}
		channel.close();
		return null;
	}

	/** In the process's real environment, where the driver looks (Java's own copy can't be changed). */
	static void setenv(String name, String value) {
		long self = DynamicLinkLoader.ndlopen(0L, DynamicLinkLoader.RTLD_LAZY);
		long setenv = self == 0L ? 0L : DynamicLinkLoader.dlsym(self, "setenv");
		if (setenv == 0L) {
			throw new IllegalStateException("no setenv");
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			if (JNI.invokePPI(MemoryUtil.memAddress(stack.UTF8(name)), MemoryUtil.memAddress(stack.UTF8(value)), 1, setenv) != 0) {
				throw new IllegalStateException("setenv " + name + " failed");
			}
		}
	}

	private static void say(String what) {
		LoggerFactory.getLogger("orbital").info("orbital: {}", what);
	}

	/**
	 * The two folders on disk; no native code, so it is tested on temporary folders. A folder counts only with its `ready` file, which
	 * names the driver version, is written last when the folder is made and removed first when it is deleted. So a process killed
	 * anywhere here leaves either a whole folder or one the next start throws away.
	 */
	static final class Folders {
		/** More than this in `now` and it is started afresh: a laser's program is some 0.3 MB, a shader pack's tens of MB. */
		static final long MAX_BYTES = 512L << 20;
		/** How long a primer left by the last game may still write, and how long an ended one may take to go. */
		private static final long PRIMER_MS = 2000L;
		private static final String READY = "ready", PRIMED = "primed", STARTING = "starting";

		final Path root, now, next;
		private final String version;
		private final long max;

		Folders(Path root, String version) {
			this(root, version, MAX_BYTES);
		}

		Folders(Path root, String version, long max) {
			this.root = root;
			this.version = version;
			this.max = max;
			now = root.resolve("now");
			next = root.resolve("next");
		}

		/** With the lock held, before the driver opens anything: `now` is what the game reads, what was primed taken over; no `next`. */
		void start() throws IOException, InterruptedException {
			// (a primer holds this lock until its process has gone: one the last game left is given a moment to finish writing)
			FileChannel primer = await(PRIMER_MS);
			boolean cut = primer == null;
			if (cut) {
				endPrimers();
				primer = await(PRIMER_MS);
				if (primer == null) {
					throw new IOException("a shader primer of the last game does not end");
				}
			}
			try {
				start(cut);
			} finally {
				primer.close();
			}
		}

		/** `cut`: a primer was ended as it may have been writing to `next`, so that is not taken over. */
		private void start(boolean cut) throws IOException {
			for (String left : List.of("now.new", "next.new", "now.old")) {
				delete(root.resolve(left));
			}
			// (the last start died before the game was up: perhaps of this cache, so not read again)
			boolean died = Files.exists(now.resolve(STARTING));
			if (died || !ready(now)) {
				delete(now);
			}
			if (died || cut || !ready(next)) {
				delete(next);
			}
			// (with `now` gone, a start killed between the two moves below, anything primed is new)
			if (ready(next) && !primed(now).containsAll(primed(next))) {
				if (Files.exists(now)) {
					move(now, root.resolve("now.old"));
				}
				move(next, now);
				delete(root.resolve("now.old"));
			}
			delete(next);
			if (size(now) > max) {
				delete(now);
			}
			if (!Files.exists(now)) {
				make(null, now, version);
			} else if (!users(now).isEmpty()) {
				// (a program the last game opened, a browser, still runs and has the first file here open: the driver would give this game
				// a second, empty one. New files at the same path are free)
				Path fresh = root.resolve("now.new");
				make(now, fresh, version);
				move(now, root.resolve("now.old"));
				move(fresh, now);
				delete(root.resolve("now.old"));
			}
			Files.writeString(now.resolve(STARTING), "");
		}

		/** `next` made as a copy of `now`, which the game has open: taken again if the driver wrote to it meanwhile. */
		static void copyForPrimer(Path root) throws IOException {
			Path now = root.resolve("now"), next = root.resolve("next"), fresh = root.resolve("next.new");
			String version = Files.readString(now.resolve(READY));
			for (int i = 0; i < 3; i++) {
				delete(fresh);
				Map<Path, Long> before = sizes(now);
				make(now, fresh, version);
				if (sizes(now).equals(before)) {
					delete(next);
					move(fresh, next);
					return;
				}
			}
			delete(fresh);
			throw new IOException("the driver keeps writing its cache");
		}

		/** The driver's files in a folder and their sizes: it only adds to them. */
		private static Map<Path, Long> sizes(Path folder) throws IOException {
			Map<Path, Long> all = new java.util.HashMap<>();
			Files.walkFileTree(folder, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes a) {
					if (!file.getParent().equals(folder)) {
						all.put(file, a.size());
					}
					return FileVisitResult.CONTINUE;
				}
			});
			return all;
		}

		void started() {
			started(now);
		}

		/** The game came up with this cache, or ended in good order. */
		static void started(Path now) {
			try {
				Files.deleteIfExists(now.resolve(STARTING));
			} catch (IOException ignored) {
				// (then the next start begins with empty folders)
			}
		}

		private boolean ready(Path folder) {
			try {
				return Files.readString(folder.resolve(READY)).equals(version);
			} catch (IOException e) {
				return false;
			}
		}

		/** The primed programs a folder holds, a key a line. A last line cut short by a kill is no key. */
		static Set<String> primed(Path folder) {
			Set<String> keys = new LinkedHashSet<>();
			try {
				String all = Files.readString(folder.resolve(PRIMED));
				all.substring(0, all.lastIndexOf('\n') + 1).lines().filter(k -> !k.isEmpty()).forEach(keys::add);
			} catch (IOException e) {
				// (none)
			}
			return keys;
		}

		static void add(Path folder, String key) throws IOException {
			// (no CREATE: a list without its folder would be worth nothing)
			Files.writeString(folder.resolve(PRIMED), key + "\n", StandardOpenOption.WRITE, StandardOpenOption.APPEND);
		}

		/** `to` made as a copy of `from`, or empty; whole once its `ready` file is there. */
		private static void make(Path from, Path to, String version) throws IOException {
			Files.createDirectories(to);
			if (from != null) {
				Files.walkFileTree(from, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
						Files.createDirectories(to.resolve(from.relativize(dir)));
						return FileVisitResult.CONTINUE;
					}

					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
						if (!file.getParent().equals(from)) {
							Files.copy(file, to.resolve(from.relativize(file)), StandardCopyOption.COPY_ATTRIBUTES);
						}
						return FileVisitResult.CONTINUE;
					}
				});
			}
			// (our own files are written, not copied: a cut last line is not carried on)
			StringBuilder keys = new StringBuilder();
			if (from != null) {
				primed(from).forEach(k -> keys.append(k).append('\n'));
			}
			Files.writeString(to.resolve(PRIMED), keys);
			Files.writeString(to.resolve(READY), version);
		}

		private static void move(Path from, Path to) throws IOException {
			try {
				Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				throw new IOException("no atomic rename in " + from.getParent(), e);
			}
		}

		private static void delete(Path folder) throws IOException {
			if (!Files.exists(folder)) {
				return;
			}
			Files.deleteIfExists(folder.resolve(READY));
			Files.walkFileTree(folder, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
					Files.deleteIfExists(file);
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path dir, IOException e) throws IOException {
					Files.deleteIfExists(dir);
					return FileVisitResult.CONTINUE;
				}
			});
		}

		private static long size(Path folder) throws IOException {
			long[] total = {0L};
			if (Files.exists(folder)) {
				Files.walkFileTree(folder, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes a) {
						total[0] += a.size();
						return FileVisitResult.CONTINUE;
					}
				});
			}
			return total[0];
		}

		/** The primer's lock (ShaderProc takes it), waited for up to `ms`; null when a primer still has it. */
		private FileChannel await(long ms) throws IOException, InterruptedException {
			long end = System.nanoTime() + ms * 1_000_000L;
			while (true) {
				FileChannel channel = lock(root.resolve("next.lock"));
				if (channel != null || System.nanoTime() > end) {
					return channel;
				}
				Thread.sleep(50);
			}
		}

		/** Ends the primers of a game that has gone (its lock was free). */
		private void endPrimers() {
			for (ProcessHandle p : users(next)) {
				// (only our own: its command line names the builder's class)
				if (proc(p, "cmdline").contains("\0dev.orbital.client.ShaderProc\0")) {
					p.destroyForcibly();
				}
			}
		}

		/** The other processes started with the driver's cache at `folder`. */
		private static List<ProcessHandle> users(Path folder) {
			// (the environment's bytes read one to a char, so the path's the same way)
			String entry = "\0" + PATH + "=" + new String(folder.toString().getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1) + "\0";
			List<ProcessHandle> found = new ArrayList<>();
			ProcessHandle.allProcesses().forEach(p -> {
				if (p.pid() != ProcessHandle.current().pid() && ("\0" + proc(p, "environ")).contains(entry)) {
					found.add(p);
				}
			});
			return found;
		}

		private static String proc(ProcessHandle p, String file) {
			try {
				return Files.readString(Path.of("/proc", Long.toString(p.pid()), file), StandardCharsets.ISO_8859_1);
			} catch (IOException | RuntimeException e) {
				return ""; // (another user's, or gone)
			}
		}
	}
}
