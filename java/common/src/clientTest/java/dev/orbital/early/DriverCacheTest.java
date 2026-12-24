package dev.orbital.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.early.DriverCache.Folders;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DriverCache's folders through starts, kills and leftovers, with plain files standing in for the driver's. No graphics card. */
class DriverCacheTest {
	private static final String FILE = "GLCache/abc/def/orbitallaser0.bin";
	@TempDir
	Path root;

	private Folders start(String version) throws Exception {
		Folders f = new Folders(root, version);
		f.start();
		assertFalse(Files.exists(f.next), "made only for a primer");
		Folders.copyForPrimer(root);
		return f;
	}

	/** A start whose game then came up. */
	private Folders play(String version) throws Exception {
		Folders f = start(version);
		f.started();
		return f;
	}

	private static void driver(Path folder, String text) throws IOException {
		Path file = folder.resolve(FILE);
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private static String driver(Path folder) throws IOException {
		Path file = folder.resolve(FILE);
		return Files.exists(file) ? Files.readString(file) : "";
	}

	private void prime(Folders f, String key) throws IOException {
		driver(f.next, driver(f.next) + key + ";");
		Folders.add(f.next, key);
	}

	@Test
	void whatWasPrimedIsReadAtTheNextStart() throws Exception {
		Folders f = play("v1");
		driver(f.now, "game;");
		prime(f, "a");
		prime(f, "b");
		assertEquals("game;", driver(f.now), "the running game's folder is not touched");
		f = play("v1");
		assertEquals("a;b;", driver(f.now));
		assertEquals("a;b;", driver(f.next));
		assertEquals(Set.of("a", "b"), Folders.primed(f.next));
		// (the next session primes nothing: what the game finished is kept, and goes into the copy)
		driver(f.now, "a;b;game;");
		f = play("v1");
		assertEquals("a;b;game;", driver(f.now));
		assertEquals("a;b;game;", driver(f.next));
		// (the primer's folder is a copy, not the same file)
		prime(f, "c");
		assertEquals("a;b;game;", driver(f.now));
	}

	@Test
	void whatTheGameFinishedBeforeThePrimerIsKept() throws Exception {
		Folders f = new Folders(root, "v1");
		f.start();
		driver(f.now, "game;pack;");
		f.started();
		Folders.copyForPrimer(root);
		prime(f, "a");
		driver(f.now, "game;pack;late;");
		f = play("v1");
		assertEquals("game;pack;a;", driver(f.now));
		// (a session that primes nothing loses nothing, `next` made or not)
		driver(f.now, "game;pack;a;more;");
		f = new Folders(root, "v1");
		f.start();
		assertEquals("game;pack;a;more;", driver(f.now));
	}

	@Test
	void anotherDriverStartsEmpty() throws Exception {
		Folders f = play("v1");
		driver(f.now, "game;");
		prime(f, "a");
		f = play("v2");
		assertEquals("", driver(f.now));
		assertEquals("", driver(f.next));
		assertTrue(Folders.primed(f.next).isEmpty());
	}

	@Test
	void aHalfWrittenNextIsNeverTaken() throws Exception {
		Folders f = play("v1");
		driver(f.now, "game;");
		prime(f, "a");
		Files.delete(f.next.resolve("ready"));
		f = play("v1");
		assertEquals("game;", driver(f.now));
		assertTrue(Folders.primed(f.next).isEmpty());
	}

	@Test
	void killedBetweenTheTwoMoves() throws Exception {
		Folders f = play("v1");
		driver(f.now, "game;");
		prime(f, "a");
		Files.move(f.now, root.resolve("now.old"));
		Files.createDirectories(root.resolve("next.new/GLCache"));
		f = play("v1");
		assertEquals("a;", driver(f.now));
		assertFalse(Files.exists(root.resolve("now.old")));
		assertFalse(Files.exists(root.resolve("next.new")));
		// (and after the second move, before the copy)
		driver(f.next, "x");
		Files.move(f.next, root.resolve("next.new"));
		f = play("v1");
		assertEquals("a;", driver(f.now));
		assertEquals("a;", driver(f.next));
		assertEquals(Set.of("a"), Folders.primed(f.next));
	}

	@Test
	void aKeyCutShortIsNoKey() throws Exception {
		Folders f = play("v1");
		prime(f, "a");
		Files.writeString(f.next.resolve("primed"), "a\nbcd");
		f = play("v1");
		assertEquals(Set.of("a"), Folders.primed(f.next));
		prime(f, "e");
		assertEquals(Set.of("a", "e"), Folders.primed(f.next));
	}

	@Test
	void aCacheTheGameDiedStartingWithIsDropped() throws Exception {
		Folders f = play("v1");
		prime(f, "a");
		f = start("v1");
		assertEquals("a;", driver(f.now));
		// (never came up)
		f = start("v1");
		assertEquals("", driver(f.now));
		assertTrue(Folders.primed(f.next).isEmpty());
	}

	@Test
	void tooBigStartsAfresh() throws Exception {
		Folders f = play("v1");
		driver(f.now, "x".repeat(2000));
		f = new Folders(root, "v1", 1000L);
		f.start();
		assertEquals("", driver(f.now));
		assertEquals("", driver(f.next));
	}

	/** Stands in for the primer: holds the lock as ShaderProc does, writes at its end as the driver does. */
	static final class Primer {
		public static void main(String[] a) throws Exception {
			FileChannel lock = DriverCacheTest.hold(Path.of(a[1]));
			System.out.println(lock == null ? "no" : "up");
			Thread.sleep(Long.parseLong(a[2]));
			Files.writeString(Path.of(a[3]), "late;", java.nio.file.StandardOpenOption.APPEND);
		}
	}

	private static FileChannel hold(Path file) throws IOException {
		FileChannel c = FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
		return c.tryLock() == null ? null : c;
	}

	private Process primer(Folders f, long ms) throws Exception {
		String classes = Path.of(DriverCacheTest.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
		return process(f.next, Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx32m", "-cp", classes, Primer.class.getName(),
				"dev.orbital.client.ShaderProc", root.resolve("next.lock").toString(), Long.toString(ms), f.next.resolve(FILE).toString());
	}

	/** A process with the driver's cache at `folder`, which says when it is up. */
	private static Process process(Path folder, String... command) throws Exception {
		ProcessBuilder pb = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT);
		pb.environment().put("__GL_SHADER_DISK_CACHE_PATH", folder.toString());
		Process p = pb.start();
		assertEquals("up", new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream())).readLine());
		return p;
	}

	private static Process waiting(Path folder) throws Exception {
		return process(folder, "sh", "-c", "echo up; read x", "a.Browser");
	}

	private static Object inode(Path folder) throws IOException {
		return Files.getAttribute(folder.resolve(FILE), "unix:ino");
	}

	@Test
	void aPrimerStillWritingIsWaitedFor() throws Exception {
		Folders f = play("v1");
		prime(f, "a");
		Process primer = primer(f, 500);
		try {
			f = play("v1");
			assertEquals("a;late;", driver(f.now));
			assertTrue(primer.waitFor(5, TimeUnit.SECONDS));
			assertEquals(0, primer.exitValue(), "it ended by itself");
		} finally {
			primer.destroyForcibly();
		}
	}

	@Test
	void aPrimerThatStaysIsEndedAndNextDropped() throws Exception {
		Assumptions.assumeTrue(Files.isReadable(Path.of("/proc/self/environ")));
		root = root.toRealPath();
		Folders f = play("v1");
		driver(f.now, "game;");
		prime(f, "a");
		Process primer = primer(f, 60_000), other = waiting(f.next);
		try {
			f = play("v1");
			assertTrue(primer.waitFor(5, TimeUnit.SECONDS));
			assertTrue(other.isAlive(), "only a primer is ended");
			assertEquals("game;", driver(f.now));
			assertTrue(Folders.primed(f.next).isEmpty());
			// (and the next primer can have the lock)
			FileChannel free = DriverCache.lock(root.resolve("next.lock"));
			assertNotNull(free);
			free.close();
		} finally {
			primer.destroyForcibly();
			other.destroyForcibly();
		}
	}

	@Test
	void aProgramTheLastGameStartedDoesNotHoldThisGamesFile() throws Exception {
		Assumptions.assumeTrue(Files.isReadable(Path.of("/proc/self/environ")));
		root = root.toRealPath();
		Folders f = play("v1");
		driver(f.now, "game;");
		Object was = inode(f.now);
		f = play("v1");
		assertEquals(was, inode(f.now));
		Process browser = waiting(f.now);
		try {
			f = play("v1");
			assertTrue(browser.isAlive());
			assertEquals("game;", driver(f.now));
			assertFalse(was.equals(inode(f.now)), "still the file the other process has open");
		} finally {
			browser.destroyForcibly();
		}
	}

	@Test
	void oneGameAtATime() throws Exception {
		FileChannel first = DriverCache.lock(root.resolve("lock"));
		assertNotNull(first);
		assertNull(DriverCache.lock(root.resolve("lock")));
		first.close();
		FileChannel again = DriverCache.lock(root.resolve("lock"));
		assertNotNull(again);
		again.close();
	}

	@Test
	void whereTheFoldersGo() {
		Path game = Path.of("/game");
		assertEquals(Path.of("/game/.orbital/driver"), DriverCache.root(game, Map.of(), null));
		assertEquals(Path.of("/test/gl/orbital-driver"), DriverCache.root(game, Map.of("__GL_SHADER_DISK_CACHE_PATH", "/test/gl"), null));
		assertNull(DriverCache.root(game, Map.of(), "off"));
		assertNull(DriverCache.root(game, Map.of("__GL_SHADER_DISK_CACHE", "0"), null));
		assertNull(DriverCache.root(game, Map.of("__GL_SHADER_DISK_CACHE_APP_NAME", "mine"), null));
	}

	@Test
	void notOpenedMeansNotActive() throws Exception {
		assertFalse(DriverCache.active());
		assertTrue(DriverCache.primerEnv().isEmpty());
		assertFalse(DriverCache.primed("a"));
		DriverCache.markPrimed("a");
		assertFalse(DriverCache.primed("a"));
	}
}
