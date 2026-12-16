package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * FoldFar's horizon past the far land's field without Distant Horizons (rc-fix 2026-12-08, the release-candidate check's problem 6):
 * when it goes in (the Fold pass's void below the horizon, FD_FOLD - 0.5, to the last slam), how far below the horizon it reaches,
 * and its fragment shader compiling (glslangValidator, when the machine has it).
 */
class FoldFarHorizonTest {
	@Test
	void onlyInTheVoidsWindow() {
		assertFalse(FoldFar.horizonAt(5.5f));
		assertFalse(FoldFar.horizonAt(18.4f));
		assertTrue(FoldFar.horizonAt(18.5f));
		assertTrue(FoldFar.horizonAt(20f));
		assertTrue(FoldFar.horizonAt(46f));
		assertFalse(FoldFar.horizonAt(48.7f));
		assertFalse(FoldFar.horizonAt(52f));
	}

	@Test
	void reachesJustUnderWhereTheFieldFadesOut() {
		// (110 over the ground, the field's reach 2,048: the field fades out from 1,741 blocks, 3.6 degrees down; and 0.02 more)
		float s = FoldFar.horizonLow(110f, 2048f);
		assertEquals(110.0 / Math.hypot(110.0, 0.85 * 2048.0) + 0.02, s, 1e-5);
		// (at or under the ground: only the margin)
		assertEquals(0.02f, FoldFar.horizonLow(-5f, 2048f), 1e-6f);
		// (higher up, further down)
		assertTrue(FoldFar.horizonLow(600f, 2048f) > s);
	}

	@Test
	void reachesUpToWhereThePassStartsToDarkenTheSky() {
		// (fold.wgsl's void ramps in from v.y 0.03 down to -0.015: the strip reaches up to 0.03 so the ramp never shows over sky pixels; 0 is
		// the old strip, which began at the horizon itself and left a dark gradient over a pale band, a line across the picture)
		assertEquals(0.03f, FoldFar.horizonTop, 1e-6f);
		assertTrue(FoldFar.HORIZON_FRAG.contains("d.y >= hTop"));
	}

	@Test
	void itsShaderCompiles() throws Exception {
		Path v = Path.of("/usr/bin/glslangValidator");
		if (!Files.isExecutable(v)) {
			return;
		}
		Path f = Files.createTempFile("foldfar-horizon", ".frag");
		try {
			Files.writeString(f, FoldFar.HORIZON_FRAG);
			Process p = new ProcessBuilder(v.toString(), f.toString()).redirectErrorStream(true).start();
			assertTrue(p.waitFor(60, TimeUnit.SECONDS));
			String out = new String(p.getInputStream().readAllBytes());
			assertEquals(0, p.exitValue(), out);
		} finally {
			Files.deleteIfExists(f);
		}
	}
}
