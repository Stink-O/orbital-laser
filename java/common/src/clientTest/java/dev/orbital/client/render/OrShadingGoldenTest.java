package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.orbital.orrery.OrGoldenFile;
import dev.orbital.orrery.OrMachine;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * {@link OrShading} against the fork's own {@code shading.rs} run on the machine's real boxes: Horizon's golden dump's {@code near} case
 * has the 2,480 boxes {@code or_machine::boxes} gives; {@code tools/OrShadingDump.rs.txt} shades them with the fork's code
 * ({@code tools/parity/orrery-golden/rust-orrery-shading-near.txt.gz}, 88,376 vec4s of rectangles and lights and 14,880 side words).
 * Every side word and every float of the data must be the Rust's bit for bit: this covers the real machine's sides that reach the
 * limits (16 rectangles, 8 lights), where the fork's selection among equals is unstable and ours is a fixed order.
 */
class OrShadingGoldenTest {
	/** The machine's palette: whether each block is solid to look at, and the light it gives (the dump's {@code SOLID} and {@code LIGHT}). */
	static final boolean[] SOLID = {true, true, true, true, true, true, false, true, true, true, true};
	static final int[] LIGHT = {0, 0, 0, 0, 0, 0, 0, 15, 0, 0, 0};

	static OrShading.Part[] parts(float[] boxes) {
		OrShading.Part[] parts = new OrShading.Part[boxes.length / 8];
		for (int i = 0; i < parts.length; i++) {
			int o = i * 8, block = (int) boxes[o + 6];
			parts[i] = new OrShading.Part(boxes[o], boxes[o + 1], boxes[o + 2], boxes[o + 3], boxes[o + 4], boxes[o + 5], (int) boxes[o + 7], SOLID[block], LIGHT[block]);
		}
		return parts;
	}

	@Test
	void theMachinesPaletteHasTheFlagsTheDumpAssumes() {
		assertEquals(11, OrMachine.PALETTE.size());
		assertEquals("minecraft:copper_grate", OrMachine.PALETTE.get(6));
		assertEquals("minecraft:waxed_copper_bulb[lit=true]", OrMachine.PALETTE.get(7));
		for (int i = 0; i < 11; i++) {
			assertEquals(i != 6, SOLID[i], OrMachine.PALETTE.get(i));
			assertEquals(i == 7 ? 15 : 0, LIGHT[i], OrMachine.PALETTE.get(i));
		}
	}

	@Test
	void theMachinesRealBoxesShadeAsTheForksCodeDoes() throws IOException {
		OrGoldenFile.Case near = OrGoldenFile.read(Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz"), "near");
		assertNotNull(near);
		assertEquals(2480 * 8, near.boxes.length);
		OrShading.Result got = OrShading.shade(parts(near.boxes));

		List<String> lines = new ArrayList<>();
		try (BufferedReader in = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(Path.of("tools/parity/orrery-golden/rust-orrery-shading-near.txt.gz"))),
				StandardCharsets.UTF_8))) {
			String l;
			while ((l = in.readLine()) != null) {
				lines.add(l);
			}
		}
		assertEquals("boxes 2480", lines.get(0));
		assertEquals("words 2480", lines.get(1));
		int words = 0;
		for (int i = 0; i < 2480; i++) {
			String[] w = lines.get(2 + i).split(" ");
			for (int d = 0; d < 6; d++) {
				assertEquals((int) Long.parseLong(w[d], 16), got.words()[i][d], "box " + i + " side " + d + "'s word");
				words++;
			}
		}
		assertEquals(14_880, words);
		assertEquals("data " + got.vec4s(), lines.get(2 + 2480), "how many vec4s of data");
		for (int k = 0; k < got.vec4s(); k++) {
			String[] w = lines.get(3 + 2480 + k).split(" ");
			for (int c = 0; c < 4; c++) {
				assertEquals((int) Long.parseLong(w[c], 16), Float.floatToRawIntBits(got.data()[k * 4 + c]), "vec4 " + k + " float " + c);
			}
		}
	}
}
