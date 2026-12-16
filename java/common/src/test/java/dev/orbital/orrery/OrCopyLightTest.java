package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.junit.jupiter.api.Test;

/** OrCopyLight (job W2): a chunk's light as the saved copy of the land reads it, as the game's own client engine reads it. */
class OrCopyLightTest {
	private static final int N = 24, MIN = -4;

	/** A layer whose every nibble is {@code v}. */
	private static byte[] filled(int v) {
		byte[] b = new byte[2048];
		java.util.Arrays.fill(b, (byte) (v | v << 4));
		return b;
	}

	/** Light with sky layers at the given light-section indices (value each), and empty at the others listed. */
	private static OrCopyLight light(int[] skyAt, int[] skyVal, int[] skyEmptyAt, int[] blockAt, int[] blockVal) {
		BitSet sm = new BitSet(), se = new BitSet(), bm = new BitSet(), be = new BitSet();
		List<byte[]> su = new ArrayList<>(), bu = new ArrayList<>();
		for (int k = 0; k < skyAt.length; k++) {
			sm.set(skyAt[k]);
			su.add(filled(skyVal[k]));
		}
		for (int i : skyEmptyAt) {
			se.set(i);
		}
		for (int k = 0; k < blockAt.length; k++) {
			bm.set(blockAt[k]);
			bu.add(filled(blockVal[k]));
		}
		return OrCopyLight.of(new ClientboundLightUpdatePacketData(sm, bm, se, be, su, bu), N, MIN);
	}

	/** The y of a block in light section index i. */
	private static int y(int i, int dy) {
		return ((MIN - 1 + i) << 4) + dy;
	}

	@Test
	void aSectionWithDataGivesItsOwnNibbles() {
		var l = light(new int[] {5, 8}, new int[] {7, 12}, new int[0], new int[] {5}, new int[] {9});
		assertEquals(7, l.sky(3, y(5, 4), 9));
		assertEquals(12, l.sky(0, y(8, 15), 15));
		assertEquals(9, l.block(3, y(5, 4), 9));
	}

	@Test
	void aSectionSentEmptyIsDarkAndOneWithNeitherTakesTheBottomRowOfTheNextAboveThatHasSome() {
		// sections 5 (empty), 6 (nothing), 7 (nothing), 8 (data: 12)
		var l = light(new int[] {8}, new int[] {12}, new int[] {5}, new int[0], new int[0]);
		assertEquals(0, l.sky(1, y(5, 3), 1), "sent empty: dark");
		assertEquals(12, l.sky(1, y(6, 3), 1), "nothing here, so what the section above has at its bottom");
		assertEquals(12, l.sky(1, y(7, 15), 1));
		assertEquals(12, l.sky(1, y(8, 0), 1));
	}

	@Test
	void aSectionWithNothingBelowAnEmptyOneIsDarkAndPastTheTopOneTheSkyIsFull() {
		var l = light(new int[] {5}, new int[] {7}, new int[] {9}, new int[0], new int[0]);
		assertEquals(0, l.sky(0, y(8, 0), 0), "the next section above that has anything is sent empty: dark");
		assertEquals(15, l.sky(0, y(10, 0), 0), "above everything that was stored: full sky light");
		assertEquals(15, l.sky(0, y(N + 1, 0), 0), "the padding section above the world");
	}

	@Test
	void blockLightWithoutDataIsDarkAndThePaddingBelowTheWorldTakesTheFirstDataAbove() {
		var l = light(new int[] {5}, new int[] {7}, new int[0], new int[] {5}, new int[] {3});
		assertEquals(0, l.block(0, y(6, 0), 0));
		assertEquals(7, l.sky(0, y(0, 0), 0), "light section 0, below the world's lowest, has none: the sections above it are looked at, the first with data is section 5");
	}

	@Test
	void aChunkWithNoSkyLightAtAllIsOpenSkyNotBlack() {
		var l = light(new int[0], new int[0], new int[] {3, 4, 5}, new int[0], new int[0]);
		assertEquals(15, l.sky(0, y(4, 0), 0), "layers of nothing everywhere: the engine never lit it");
		assertEquals(15, l.sky(0, y(10, 0), 0));
		var m = light(new int[] {5}, new int[] {7}, new int[] {3, 4}, new int[0], new int[0]);
		assertEquals(0, m.sky(0, y(4, 0), 0), "a chunk with light somewhere keeps its dark sections dark");
	}
}
