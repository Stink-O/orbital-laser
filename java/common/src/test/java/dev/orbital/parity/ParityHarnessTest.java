package dev.orbital.parity;

import dev.orbital.Blocks;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** The parity harness's own pieces (they need no plan): the fill text, the hash, the sound lines, the land. */
class ParityHarnessTest {
	@Test
	void fillTextNormalisesLikeTheRustSide() {
		Blocks b = new Blocks();
		b.put(10, -3, 60, 70, "minecraft:air", null, false);
		b.put(11, -3, -2, 0, "minecraft:stone", "minecraft:grass_block", true);
		List<String> f = b.asFills();
		Assertions.assertEquals("10 -3 60 70 A minecraft:air -", ParityDump.normFill(f.get(0)));
		Assertions.assertEquals("11 -3 -2 0 S minecraft:stone minecraft:grass_block", ParityDump.normFill(f.get(1)));
	}

	@Test
	void hashAndTimesMatchTheRustFormat() {
		// FNV-1a of the bytes 01 00 00 00 (the Rust side hashes u32 words little end first)
		Assertions.assertEquals("ad2aca7747985764", ParityDump.fnv(new int[] {1}));
		Assertions.assertEquals("13.7500", ParityDump.ft(13.75f));
		Assertions.assertEquals("0.0000", ParityDump.ft(-0.00001f));
	}

	@Test
	void soundsAndShakesBecomeTheirLines() {
		Assertions.assertEquals("sound 4.3000 orbitallaser:payload.drift 1.000 1.00 -", ParityDump.cmdLine("4.3000", "playsound orbitallaser:payload.drift master @s ~ ~ ~ 1 1.00"));
		Assertions.assertEquals("sound 1.0000 minecraft:a 0.400 0.80 10.50,65.50,-2.50", ParityDump.cmdLine("1.0000", "playsound minecraft:a block @a 10.5 65.5 -2.5 0.4 0.80"));
		Assertions.assertEquals("shake 2.0000 0.50 3.00", ParityDump.cmdLine("2.0000", "@shake 0.50 3.00"));
	}

	@Test
	void theLandLoadsAndAnswers() throws Exception {
		Path p = Path.of("tools/parity/land.txt.gz");
		if (!Files.exists(p)) {
			return;
		}
		ParityLand land = ParityLand.load(p);
		Assertions.assertTrue(land.size() > 60000);
		int g = land.ground(10, -3);
		Assertions.assertTrue(g > 50 && g < 80, "ground " + g);
		var a = land.answer(new int[] {10, -3, 100000, 0}, 44, 1);
		Assertions.assertTrue(a.known(0));
		Assertions.assertFalse(a.known(1));
		Assertions.assertEquals(45, a.per());
	}
}
