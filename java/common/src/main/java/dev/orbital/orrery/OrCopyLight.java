package dev.orbital.orrery;

import java.util.BitSet;
import java.util.Iterator;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.chunk.DataLayer;

/**
 * One chunk's light as the saved copy of the land holds it (job W2): the server's light engine's layers as the game's light packet carries
 * them, read as the game's client engine reads them ({@code SkyLightSectionStorage.getLightValue}). Light sections run from one below the
 * world's lowest section to one above its highest. A section with data gives its value, a section sent as empty is dark, a section with
 * neither takes the bottom row of the next one above that has some (a column of sky light through sections the engine did not store), and
 * past the highest of them the sky is full; block light without data is 0. Plain Java and the game's {@code DataLayer}, tested by
 * {@code OrCopyLightTest}.
 */
public final class OrCopyLight {
	private final DataLayer[] sky, block;
	private final BitSet skyEmpty, blockEmpty;
	private final int minSection;
	/** Whether the chunk has no sky light at all (every layer absent or sent empty): a chunk the server's light engine has not lit, not a cave under the whole chunk. */
	private final boolean skyUnlit;

	public OrCopyLight(DataLayer[] sky, DataLayer[] block, BitSet skyEmpty, BitSet blockEmpty, int minSection) {
		this.sky = sky;
		this.block = block;
		this.skyEmpty = skyEmpty;
		this.blockEmpty = blockEmpty;
		this.minSection = minSection;
		boolean unlit = true;
		for (DataLayer d : sky) {
			unlit &= d == null;
		}
		this.skyUnlit = unlit;
	}

	/** Reads the light of a chunk from its packet data; {@code sections} the world's section count, {@code minSection} its lowest section's y. */
	public static OrCopyLight of(ClientboundLightUpdatePacketData l, int sections, int minSection) {
		DataLayer[] sky = new DataLayer[sections + 2], block = new DataLayer[sections + 2];
		read(l.skyYMask(), l.skyUpdates().iterator(), sky);
		read(l.blockYMask(), l.blockUpdates().iterator(), block);
		return new OrCopyLight(sky, block, (BitSet) l.emptySkyYMask().clone(), (BitSet) l.emptyBlockYMask().clone(), minSection);
	}

	private static void read(BitSet mask, Iterator<byte[]> updates, DataLayer[] into) {
		for (int i = 0; i < into.length; i++) {
			if (mask.get(i) && updates.hasNext()) {
				into[i] = new DataLayer(updates.next().clone());
			}
		}
	}

	public int sky(int x, int y, int z) {
		if (skyUnlit) {
			return 15; // (no sky light was ever worked out for this chunk, which the server sends as layers of nothing: black land; open sky is what a far view wants)
		}
		int i = (y >> 4) - minSection + 1;
		if (i < 0) {
			return 0;
		}
		if (i >= sky.length) {
			return 15;
		}
		if (sky[i] != null) {
			return sky[i].get(x & 15, y & 15, z & 15);
		}
		if (skyEmpty.get(i)) {
			return 0;
		}
		for (int j = i + 1; j < sky.length; j++) {
			if (sky[j] != null) {
				return sky[j].get(x & 15, 0, z & 15);
			}
			if (skyEmpty.get(j)) {
				return 0;
			}
		}
		return 15;
	}

	public int block(int x, int y, int z) {
		int i = (y >> 4) - minSection + 1;
		if (i < 0 || i >= block.length || block[i] == null) {
			return 0;
		}
		return block[i].get(x & 15, y & 15, z & 15);
	}

	/** The memory the layers hold, roughly, bytes. */
	public long approxBytes() {
		long b = 0;
		for (DataLayer d : sky) {
			b += d == null ? 0 : 2048;
		}
		for (DataLayer d : block) {
			b += d == null ? 0 : 2048;
		}
		return b;
	}
}
