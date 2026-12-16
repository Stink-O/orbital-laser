package dev.orbital.client.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** The far land's programs compile (glslangValidator, when the machine has it): the grid's two stages and the lay-on's. */
class FarLandShaderTest {
	private static void compiles(String name, String ext, String src) throws Exception {
		Path v = Path.of("/usr/bin/glslangValidator");
		if (!Files.isExecutable(v)) {
			return;
		}
		Path f = Files.createTempFile(name, "." + ext);
		try {
			Files.writeString(f, src);
			Process p = new ProcessBuilder(v.toString(), f.toString()).redirectErrorStream(true).start();
			assertTrue(p.waitFor(60, TimeUnit.SECONDS));
			String out = new String(p.getInputStream().readAllBytes());
			assertEquals(0, p.exitValue(), name + ": " + out);
		} finally {
			Files.deleteIfExists(f);
		}
	}

	@Test
	void theGridCompiles() throws Exception {
		compiles("farland-grid", "vert", FarLandDraw.GRID_VERT);
		compiles("farland-grid", "frag", FarLandDraw.GRID_FRAG);
		compiles("farland-corners", "frag", FarLandDraw.PREP_FRAG);
	}

	/**
	 * The far land is blocky unless asked otherwise (blocky-far, 2026-12-13): `-Dorbital.farland.smooth=on` / `mcctl farland smooth on` is the
	 * smoothed look of before, for comparing; the grid's two looks are still one program (a uniform), so both are what the test above compiles.
	 */
	@Test
	void blockyIsTheDefaultLook() {
		assertEquals("on".equals(System.getProperty("orbital.farland.smooth")), FarLandDraw.smooth);
		assertTrue(FarLandDraw.GRID_VERT.contains("uSmooth == 1 ? texelFetch(uT"), "the corners are read only when smoothing");
		assertTrue(FarLandDraw.GRID_VERT.contains("floor(m + 0.5)"), "the morph moves in whole blocks when blocky");
	}

	@Test
	void theLayOnCompiles() throws Exception {
		compiles("farland-comp", "vert", FarLandDraw.COMP_VERT);
		compiles("farland-comp", "frag", FarLandDraw.COMP_FRAG);
	}
}
