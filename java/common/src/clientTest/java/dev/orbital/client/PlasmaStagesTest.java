package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The Plasma's half-size stage and join are plasma.fsh with another STAGE, as tools/plasma_stages.py writes them: run it after a change. */
class PlasmaStagesTest {
	private static String shader(String name) throws IOException {
		try (InputStream in = PlasmaStagesTest.class.getResourceAsStream("/assets/orbitallaser/shaders/post/" + name + ".fsh")) {
			assertNotNull(in, name + ".fsh is missing");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	void theStagesAreTheWholePassWithTheirNumber() throws IOException {
		String whole = shader("plasma"), mark = "#define STAGE 0\n";
		assertEquals(whole.indexOf(mark), whole.lastIndexOf(mark));
		assertEquals(whole.replace(mark, "#define STAGE 1\n"), shader("plasma_half"), "run tools/plasma_stages.py");
		assertEquals(whole.replace(mark, "#define STAGE 2\n"), shader("plasma_join"), "run tools/plasma_stages.py");
	}
}
