package dev.orbital.client.copy;

import dev.orbital.orrery.OrCopyLight;
import dev.orbital.orrery.OrCopyNet;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * One chunk of the saved copy of the land, as the client holds it (job W2): the chunk's sections (blocks and biomes), and its light as the
 * server's light engine had it when the chunk was sent. Immutable once {@link #decode}d, so the meshing threads read it freely. It is
 * what the game's own chunk and light packets make of a chunk, without the chunk's block entities and without the game's chunk cache or
 * light engine: it is never part of the world, only of what is drawn.
 *
 * <p>Light reads as the game's client engine reads it ({@code SkyLightSectionStorage.getLightValue}): a section with data gives it, a section
 * sent as empty is dark, a section with neither takes the bottom row of the next one above that has some, and past the top one it is full
 * sky light; block light without data is 0.
 */
public final class CopyChunk {
	public final int cx, cz, flags, version;
	final LevelChunkSection[] sections;
	private final OrCopyLight light;
	final int minSection;
	/** When the chunk came in (System.nanoTime), for the meshing's settling. */
	public volatile long arrivedNs = System.nanoTime();

	private CopyChunk(OrCopyNet.Chunk c, LevelChunkSection[] sections, OrCopyLight light, int minSection) {
		this.cx = c.cx();
		this.cz = c.cz();
		this.flags = c.flags();
		this.version = c.version();
		this.sections = sections;
		this.light = light;
		this.minSection = minSection;
	}

	/** Reads a chunk of the copy from the payload, on any thread; {@code level} gives the world's height and its palettes' makers. */
	public static CopyChunk decode(Level level, OrCopyNet.Chunk c) {
		int n = level.getSectionsCount();
		int min = level.getMinSectionY();
		var factory = level.palettedContainerFactory();
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(c.sections()));
		LevelChunkSection[] sections = new LevelChunkSection[n];
		for (int i = 0; i < n; i++) {
			sections[i] = new LevelChunkSection(factory);
			sections[i].read(buf);
		}
		return new CopyChunk(c, sections, OrCopyLight.of(c.light(), n, min), min);
	}

	public int sectionCount() {
		return sections.length;
	}

	/** Whether the section at index i holds only air (nothing to mesh). */
	public boolean emptySection(int i) {
		return i < 0 || i >= sections.length || sections[i].hasOnlyAir();
	}

	public BlockState state(int x, int y, int z) {
		int i = (y >> 4) - minSection;
		if (i < 0 || i >= sections.length) {
			return Blocks.AIR.defaultBlockState();
		}
		return sections[i].getBlockState(x & 15, y & 15, z & 15);
	}

	public Holder<Biome> biome(int x, int y, int z) {
		int i = Math.max(0, Math.min(sections.length - 1, (y >> 4) - minSection));
		int yy = Math.max(0, Math.min(15, y - ((minSection + i) << 4)));
		return sections[i].getNoiseBiome((x & 15) >> 2, yy >> 2, (z & 15) >> 2);
	}

	public int skyLight(int x, int y, int z) {
		return light.sky(x, y, z);
	}

	public int blockLight(int x, int y, int z) {
		return light.block(x, y, z);
	}

	/** For the log: the memory the chunk holds, roughly, bytes. */
	public long approxBytes() {
		long b = light.approxBytes();
		for (LevelChunkSection s : sections) {
			b += s.getSerializedSize();
		}
		return b;
	}
}
