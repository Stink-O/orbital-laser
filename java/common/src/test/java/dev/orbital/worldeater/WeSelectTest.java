package dev.orbital.worldeater;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/** The hunt's best 60 picks partitioned as the Rust's (we_land_hunt.rs's `select_nth_unstable_by`). */
class WeSelectTest {
	/**
	 * `WeUtil.selectNth` leaves every element where Rust 1.99's `select_nth_unstable_by` does, on arrays full of ties (the
	 * expectations are the Rust's own output: `src/test/resources/worldeater/select_nth.rs.txt`, built with rustc and run).
	 */
	@Test
	void selectNthAsTheRust() throws Exception {
		int cases = 0;
		try (BufferedReader r = new BufferedReader(new InputStreamReader(
				new GZIPInputStream(getClass().getResourceAsStream("/worldeater/select_nth.txt.gz")), StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null;) {
				String[] w = line.split(" ");
				int k = Integer.parseInt(w[0]);
				String[] sc = w[1].split(",");
				List<long[]> v = new ArrayList<>();
				for (int i = 0; i < sc.length; i++) {
					v.add(new long[] {Long.parseLong(sc[i]), i});
				}
				WeUtil.selectNth(v, k, (a, b) -> Long.compare(a[0], b[0]));
				StringBuilder got = new StringBuilder();
				for (long[] p : v) {
					got.append(got.isEmpty() ? "" : ",").append(p[1]);
				}
				assertEquals(w[2], got.toString(), "case " + cases + " (" + sc.length + " elements, k " + k + ")");
				cases++;
			}
		}
		assertEquals(80, cases);
	}
}
