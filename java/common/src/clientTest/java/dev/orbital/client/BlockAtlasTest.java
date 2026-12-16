package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.orbital.Laser;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Which lasers' tables client/BlockAtlas fills with block sprites, and where, from one place: each laser's look (Look.atlas, in
 * client/fx/Looks) says which table layout it has, and BlockAtlas's offsets for each layout are the plans' own constants. Until
 * 2026-12-04 BlockAtlas kept its own list of laser numbers and its own copies of the offsets, kept in step by hand.
 */
class BlockAtlasTest {
	@Test
	void theLooksThatNameSpritesAreThePassesThatSampleTheAtlas() throws IOException {
		// (a pass in tools/build_shader.py's ATLAS binds the block atlas; its laser's table must have its sprites filled in, and only those)
		Set<String> atlas = PyNames.names(PyNames.source(), "ATLAS");
		for (Look l : Looks.all()) {
			assertEquals(atlas.contains(l.pass()), l.atlas() != Look.Atlas.NONE,
					l.key() + ": its look's atlas (" + l.atlas() + ") against tools/build_shader.py's ATLAS (" + l.pass() + ")");
		}
	}

	@Test
	void theSameLasersAsTheOldNumberList() {
		// (BlockAtlas.uses before the look carried it: laser == 13 || 16 || 17 || 19 || 20 || 24)
		Set<String> old = new TreeSet<>(Set.of("hurricane", "tsunami", "skybreak", "worldeater", "convergence", "unloading"));
		Set<String> now = new TreeSet<>();
		for (Laser l : Laser.ALL) {
			if (BlockAtlas.uses(l.index())) {
				now.add(l.key());
			}
		}
		assertEquals(old, now);
		assertEquals(Look.Atlas.NONE, BlockAtlas.atlasOf(-1));
	}

	@Test
	void theOffsetsAreThePlansOwn() {
		// (BlockAtlas reads the Hurricane's, Tsunami's and Sky Breaks' offsets from their plans; it walks each table's block types
		// BKW words apart, a compile-time constant read here without loading that class)
		assertEquals(dev.orbital.hurricane.HuGeo.HU_BKW, BlockAtlas.BKW);
		assertEquals(dev.orbital.tsunami.TsTable.TSBW, BlockAtlas.BKW);
		assertEquals(dev.orbital.skybreak.SbLift.LF_KW, BlockAtlas.BKW);
		assertEquals(dev.orbital.worldeater.WePath.WE_BODY_T + 4, BlockAtlas.WE_BODY);
		assertEquals(dev.orbital.worldeater.WePath.WE_FX_T + dev.orbital.worldeater.WeFx.WEF_BK + 4, BlockAtlas.WE_FX);
		assertEquals(dev.orbital.convergence.CvGeo.SPR, BlockAtlas.CV_SPR);
	}
}
