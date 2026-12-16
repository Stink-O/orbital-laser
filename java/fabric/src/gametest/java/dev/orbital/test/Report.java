package dev.orbital.test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The report: build/tests/report.md, every laser that has run so far, written again after each one. */
final class Report {
	private Report() {}

	static final class Result {
		final String key;
		boolean failed;
		final List<String> failures = new ArrayList<>();
		final StringBuilder body = new StringBuilder();
		long wallSeconds;
		int ticks;
		double landSeconds;
		String summary = "";

		Result(String key) {
			this.key = key;
		}

		void fail(String why) {
			failed = true;
			failures.add(why);
		}

		void line(String s) {
			body.append(s).append('\n');
		}
	}

	private static final List<Result> RESULTS = new ArrayList<>();
	private static final long STARTED = System.nanoTime();

	static Path dir() {
		String d = System.getProperty("orbital.report.dir");
		return d != null ? Path.of(d) : Path.of("build", "tests");
	}

	static synchronized void add(Result r) {
		RESULTS.removeIf(o -> o.key.equals(r.key));
		RESULTS.add(r);
		RESULTS.sort((a, b) -> Integer.compare(order(a.key), order(b.key)));
		write();
	}

	private static int order(String key) {
		return OrbitalGameTests.indexOf(key);
	}

	private static void write() {
		StringBuilder sb = new StringBuilder();
		long fail = RESULTS.stream().filter(r -> r.failed).count();
		sb.append("# Orbital Laser (Java) strike tests\n\n");
		sb.append(String.format(Locale.ROOT, "%d lasers run, %d passed, %d failed. Whole run so far: %.0f s.\n\n", RESULTS.size(), RESULTS.size() - fail, fail,
				(System.nanoTime() - STARTED) / 1e9));
		sb.append("| laser | result | strike (game s) | wall s | worst tick ms | ticks > 50 ms | log WARN/ERROR | floating | bad sky light |\n|---|---|---|---|---|---|---|---|---|\n");
		for (Result r : RESULTS) {
			sb.append("| ").append(r.key).append(" | ").append(r.failed ? "**FAIL**" : "pass").append(" | ").append(r.summary).append(" |\n");
		}
		sb.append('\n');
		for (Result r : RESULTS) {
			sb.append("## ").append(r.key).append(r.failed ? " (FAIL)" : " (pass)").append("\n\n");
			if (!r.failures.isEmpty()) {
				sb.append("Failed because:\n\n");
				for (String f : r.failures) {
					sb.append("- ").append(f).append('\n');
				}
				sb.append('\n');
			}
			sb.append(r.body).append('\n');
		}
		try {
			Files.createDirectories(dir());
			Files.writeString(dir().resolve(StrikeRun.PIT ? "report-pit.md" : "report.md"), sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			System.err.println("could not write the report: " + e);
		}
	}
}
