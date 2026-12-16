package dev.orbital.test;

import dev.orbital.uplink.Diagram;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The measured footprint (`-Pfootprint=1`, tools/uplink/footprint/README.md): each laser fired from due south of its target (+z,
 * so a world (dx, dz) is the target view's (x, y) as diagram.rs draws it), its strike's seed held at the Rust diagram's SEED, the
 * player as far off as the wheel's YOU says, on a land as big as the old footprint claims and more; every column's top-down state
 * taken before the strike and after it has settled, written to `footprint-LASER.bin.gz` for tools/uplink/footprint/measure.py.
 *
 * Per column, five ints: the ground (the first block down from the top that is solid and is not a log or leaves; minY - 1 if
 * none), the top of what stands on it (the highest block that is neither air nor a fluid, else the ground), the top of any
 * fluid over the ground (else minY - 1), the ground block's id (into the palette written after the arrays), and flags: 1 a log
 * stands on the ground, 2 leaves, 4 anything else not solid (a plant, a snow layer, a torch).
 */
final class Footprint {
	private Footprint() {}

	static final boolean ON = System.getProperty("orbital.test.footprint") != null;

	static {
		// (where to stand and how much land to build come from Horizon's hand-modelled table, a fixed reference: the
		// measured one is what this writes)
		if (ON) {
			Diagram.use(Diagram.OLD);
		}
	}
	/** The target in the middle of its chunk (8, 8), as a typical aim is, rather than on a chunk corner (0 unless measuring). */
	static final int MID = ON ? 8 : 0;
	/** The seed the Rust's diagram draws its seeded layouts with (diagram.rs SEED); another (`-Porbital.test.footprint.seed=N`) to see what varies. */
	static final int SEED = Integer.getInteger("orbital.test.footprint.seed", 7);
	/** Blocks past the old footprint's furthest point the land reaches, and the most it reaches from the target either way. */
	private static final int MARGIN = Integer.getInteger("orbital.test.footprint.margin", 40), MAX_SIDE = 1100;
	/**
	 * The most chunks a land may have (the Supervolcano's claimed reach would need ~19,000): bigger ones are shrunk evenly.
	 * `-Porbital.test.footprint.maxchunks=N` for a laser whose marks reach the land's edge.
	 */
	private static final int MAX_CHUNKS = Integer.getInteger("orbital.test.footprint.maxchunks", 7300);

	/** Where the player stands, blocks south (+z) of the target: the old table's YOU for the laser. */
	static int you(String key) {
		return Math.round(Diagram.footprint(key).you());
	}

	/**
	 * The land's rectangle (dx0, dz0, dx1, dz1) round the target: the test's own land turned so the player is south, grown to
	 * hold everything the old footprint draws (rim, fills, lines, rings, its reach) and a margin, at most MAX_SIDE either way.
	 */
	static int[] rect(Spec s) {
		// (the test's land has the player at -x; turned a quarter so -x goes to +z: (x, z) -> (z, -x))
		double x0 = s.z0(), x1 = s.z1(), z0 = -s.x1(), z1 = -s.x0();
		Diagram.Footprint f = Diagram.footprint(s.key());
		double[] b = {x0, z0, x1, z1};
		for (int i = 0; i < f.rim().length; i++) {
			double a = i * Math.PI * 2 / f.rim().length;
			grow(b, f.rim()[i] * Math.cos(a), f.rim()[i] * Math.sin(a));
		}
		double reach = Math.max(f.reach(), f.flattens());
		grow(b, -reach, -reach);
		grow(b, reach, reach);
		for (Diagram.Extra e : f.extras()) {
			switch (e) {
				case Diagram.Extra.Fill fl -> pts(b, fl.pts());
				case Diagram.Extra.Line l -> pts(b, l.pts());
				case Diagram.Extra.Region rg -> rg.loops().forEach(lp -> pts(b, lp));
				case Diagram.Extra.Ring r -> {
					grow(b, r.cx() - r.r(), r.cy() - r.r());
					grow(b, r.cx() + r.r(), r.cy() + r.r());
				}
				case Diagram.Extra.Band bd -> {
					grow(b, -bd.b(), -bd.b());
					grow(b, bd.b(), bd.b());
				}
				case Diagram.Extra.Word w -> grow(b, w.x(), w.y());
			}
		}
		double[] v4 = new double[4];
		for (int i = 0; i < 4; i++) {
			v4[i] = Math.max(-MAX_SIDE, Math.min(MAX_SIDE, b[i] + (i < 2 ? -MARGIN : MARGIN)));
		}
		double area = (v4[2] - v4[0]) * (v4[3] - v4[1]) / 256.0;
		if (area > MAX_CHUNKS) {
			double k = Math.sqrt(MAX_CHUNKS / area);
			for (int i = 0; i < 4; i++) {
				v4[i] *= k;
			}
		}
		int[] r = new int[4];
		for (int i = 0; i < 4; i++) {
			double v = v4[i];
			// (whole chunks round the target's chunk: the land's edge on the chunk grid)
			r[i] = (int) (i < 2 ? Math.floor(v / 16.0) * 16 : Math.ceil(v / 16.0) * 16);
		}
		return r;
	}

	private static void pts(double[] b, float[] p) {
		for (int k = 0; k + 1 < p.length; k += 2) {
			grow(b, p[k], p[k + 1]);
		}
	}

	private static void grow(double[] b, double x, double z) {
		b[0] = Math.min(b[0], x);
		b[1] = Math.min(b[1], z);
		b[2] = Math.max(b[2], x);
		b[3] = Math.max(b[3], z);
	}

	/** The land's columns as they stand. */
	static final class Cols {
		final int w, d;
		final int[] v;

		Cols(Vol vol, Map<Block, Integer> ids, List<String> names) {
			w = vol.x1 - vol.x0;
			d = vol.z1 - vol.z0;
			v = new int[w * d * 5];
			int none = vol.minY - 1;
			for (int j = 0; j < d; j++) {
				for (int i = 0; i < w; i++) {
					int x = vol.x0 + i, z = vol.z0 + j, k = 5 * (i + j * w);
					int ground = none, stand = none, fluid = none, id = 0, flags = 0;
					LevelChunk c = vol.chunk(x, z);
					if (c != null) {
						LevelChunkSection[] secs = c.getSections();
						scan:
						for (int s = secs.length - 1; s >= 0; s--) {
							LevelChunkSection sec = secs[s];
							if (sec.hasOnlyAir()) {
								continue;
							}
							int base = c.getMinY() + s * 16;
							for (int ly = 15; ly >= 0; ly--) {
								BlockState b = sec.getBlockState(x & 15, ly, z & 15);
								if (b.isAir()) {
									continue;
								}
								int y = base + ly;
								boolean leaves = b.getBlock() instanceof LeavesBlock, log = b.is(BlockTags.LOGS);
								if (!b.getFluidState().isEmpty() && (b.isAir() || !b.isSolid())) {
									fluid = Math.max(fluid, y);
									continue;
								}
								if (b.isSolid() && !leaves && !log) {
									ground = y;
									id = ids.computeIfAbsent(b.getBlock(), bl -> {
										names.add(BuiltInRegistries.BLOCK.getKey(bl).toString());
										return names.size() - 1;
									});
									break scan;
								}
								stand = Math.max(stand, y);
								flags |= log ? 1 : leaves ? 2 : 4;
							}
						}
					}
					v[k] = ground;
					v[k + 1] = Math.max(stand, ground);
					v[k + 2] = fluid < ground ? none : fluid;
					v[k + 3] = id;
					v[k + 4] = flags;
				}
			}
		}
	}

	static final Map<Block, Integer> IDS = new HashMap<>();
	static final List<String> NAMES = new ArrayList<>();

	/**
	 * footprint-LASER.bin.gz: "OFP1", then ints (big-endian): w, d, x0 - cx, z0 - cz (the land's corner from the target), the
	 * target's ground y, minY, the player's dx and dz from the target, the seed; the columns before, then after (w * d * 5 ints,
	 * x fastest); then the palette (an int count, then each block's name as UTF).
	 */
	static Path write(Spec spec, Vol vol, int gy, double pdx, double pdz, Cols before, Cols after) throws IOException {
		Files.createDirectories(Report.dir());
		Path p = Report.dir().resolve("footprint-" + spec.key() + ".bin.gz");
		try (OutputStream o = new GZIPOutputStream(Files.newOutputStream(p), 1 << 16); DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(o, 1 << 16))) {
			out.writeBytes("OFP1");
			out.writeInt(before.w);
			out.writeInt(before.d);
			out.writeInt(vol.x0 - spec.cx());
			out.writeInt(vol.z0 - spec.cz());
			out.writeInt(gy);
			out.writeInt(vol.minY);
			out.writeInt((int) Math.round(pdx));
			out.writeInt((int) Math.round(pdz));
			out.writeInt(SEED);
			for (int x : before.v) {
				out.writeInt(x);
			}
			for (int x : after.v) {
				out.writeInt(x);
			}
			out.writeInt(NAMES.size());
			for (String n : NAMES) {
				out.writeUTF(n);
			}
		}
		return p;
	}
}
