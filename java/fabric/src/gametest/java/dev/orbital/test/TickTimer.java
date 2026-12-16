package dev.orbital.test;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Times every server tick (from the start event to the last end event) while a run asks for it. */
final class TickTimer {
	private static volatile long t0;
	/** The server thread's CPU time at the tick's start, and the last tick's CPU time (ms: its wall time less what it waited or was
	 *  preempted for, which another job on the machine adds to the wall time; read by the sink). */
	private static long cpu0;
	static volatile double lastCpuMs;
	private static final java.lang.management.ThreadMXBean CPU = java.lang.management.ManagementFactory.getThreadMXBean();
	/** Whether a tick is under way (between its start and end events): the watchdog only looks then. */
	private static volatile boolean inTick;
	private static volatile Thread serverThread;
	private static boolean installed;
	static volatile Sink sink;
	private static final java.util.List<Runnable> TASKS = new java.util.concurrent.CopyOnWriteArrayList<>();

	/** Run `r` at the end of every server tick (GameTestHelper.onEachTick makes an entry per tick up to the timeout: far too many). */
	static void everyTick(Runnable r) {
		TASKS.add(r);
	}

	interface Sink {
		void tick(double ms);
	}

	static synchronized void install() {
		if (installed) {
			return;
		}
		installed = true;
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			serverThread = Thread.currentThread();
			t0 = System.nanoTime();
			cpu0 = CPU.getCurrentThreadCpuTime();
			inTick = true;
		});
		watchdog();
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			inTick = false;
			for (Runnable r : TASKS) {
				try {
					r.run();
				} catch (Throwable t) {
					t.printStackTrace();
				}
			}
			Sink k = sink;
			if (k != null) {
				lastCpuMs = (CPU.getCurrentThreadCpuTime() - cpu0) / 1e6;
				k.tick((System.nanoTime() - t0) / 1e6);
			}
		});
	}

	/**
	 * A tick that runs past WATCH_MS gets the server thread's stack printed (once at WATCH_MS, again every 2 s it goes on), so a
	 * stall says where it is: the strike's own work is timed and logged by the mod, but a stall in the game's own work (chunk
	 * loading, entities, saving) is not.
	 */
	private static final long WATCH_MS = 1500;

	private static void watchdog() {
		Thread w = new Thread(() -> {
			long seen = 0;
			long next = 0;
			while (true) {
				try {
					Thread.sleep(100);
				} catch (InterruptedException e) {
					return;
				}
				Thread st = serverThread;
				if (!inTick || st == null) {
					continue;
				}
				long start = t0;
				long ms = (System.nanoTime() - start) / 1_000_000;
				if (start != seen) {
					seen = start;
					next = WATCH_MS;
				}
				if (ms >= next) {
					next = ms + 2000;
					StringBuilder b = new StringBuilder("[orbital-test] STALL: the server tick has run " + ms + " ms; the server thread is at:\n");
					StackTraceElement[] trace = st.getStackTrace();
					for (int i = 0; i < Math.min(trace.length, 60); i++) {
						b.append("\tat ").append(trace[i]).append('\n');
					}
					System.out.print(b);
				}
			}
		}, "orbital-test stall watchdog");
		w.setDaemon(true);
		w.start();
	}
}
